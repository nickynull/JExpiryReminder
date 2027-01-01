package com.jimmy.expiryreminder.notify

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.jimmy.expiryreminder.core.ExpiryStore
import com.jimmy.expiryreminder.core.SettingsStore
import com.jimmy.expiryreminder.core.load
import com.jimmy.expiryreminder.core.markNotified
import com.jimmy.expiryreminder.widget.ExpiryWidgetBase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 闹钟触发：弹通知 + 记录去重键（同一天同一档位只提醒一次）。 */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_FIRE = "com.jimmy.expiryreminder.ACTION_FIRE"

        /** 链式补排：触发后延迟几分钟整包重排，把后续提醒重新排满。 */
        const val ACTION_REFILL = "com.jimmy.expiryreminder.ACTION_REFILL"

        /** 跨天闹钟（每天零点后由 [ReminderService.scheduleMidnightRefresh] 链式排程）。 */
        const val ACTION_MIDNIGHT = "com.jimmy.expiryreminder.ACTION_MIDNIGHT"

        const val EXTRA_KEY = "key"
        const val EXTRA_ITEM_ID = "itemId"
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FIRE -> handleFire(context, intent)
            ACTION_REFILL -> handleReschedule(context)
            // 这一条已投递（哪怕被 Doze 延迟到现在）：先消费标记，续排才能排下一天。
            // 必须在 handleReschedule 之前——它同步段里的 scheduleMidnightRefresh
            // 会读这个标记，不清就会把「下一天」误判成「已排」而跳过。
            ACTION_MIDNIGHT -> {
                ReminderService.clearMidnightPending(context)
                handleReschedule(context)
            }
        }
    }

    private fun handleFire(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val id = intent.getIntExtra(EXTRA_ID, 0)
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: ""
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "到期提醒"
        val body = intent.getStringExtra(EXTRA_BODY) ?: ""

        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val store = ExpiryStore.get()
                store.load(appContext)
                // 前台补发可能已经推过同一条，这里按去重键拦住，避免重复打扰；
                // 物品已归档/已删除时同样不再弹（归档瞬间正好投递过来的闹钟属于竞态，这里兜住）
                val item = store.items.firstOrNull { it.id == itemId }
                val alreadyNotified = item?.notifiedKeys?.contains(key) == true
                if (item != null && !item.archived && !alreadyNotified) {
                    showNotification(appContext, id, title, body, itemId)
                    store.markNotified(appContext, listOf(key))
                }
                // 链式补排：延迟几分钟再整包重排，别在这里立刻排（会吃掉同一时刻还没投递的闹钟）
                ReminderService.scheduleRefill(appContext)
            } finally {
                pending.finish()
            }
        }
    }

    private fun handleReschedule(context: Context) {
        val appContext = context.applicationContext
        // 统一不变量（2026-12-08 定案 + 复查补强）：凡是要执行 rescheduleAll 的入口，
        // 都在 onReceive 同步阶段先做一次「跨天兜底」= 刷新桌面组件 + 续排零点闹钟。
        // ACTION_MIDNIGHT（零点跨天触发）与 ACTION_REFILL（提醒补排）都走这里。
        // 进程随时可能在 goAsync 协程跑完前被杀（Doze / 国产 ROM 省电 / 划掉后台 /
        // store.load 抛异常）；进程常驻时 Application.onCreate 又不会重跑，若刷新只放在
        // 协程里，当天组件就可能停在昨天。三个动作幂等、重复执行无害：组件刷新只发
        // 广播，续排只读写轻量 SharedPreferences，不做 data.json 解析。
        refreshWidgetsNow(appContext)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                rescheduleAll(appContext)
            } finally {
                pending.finish()
            }
        }
    }

    private fun showNotification(context: Context, id: Int, title: String, body: String, itemId: String) {
        ReminderService.createChannel(context)
        ReminderService.showNotification(context, id, title, body, itemId)
    }
}

/**
 * 跨天兜底的两个核心动作，抽成一个在 onReceive 同步阶段执行的入口
 * （只发广播 + 读写轻量 SharedPreferences，不解析 data.json，几毫秒内完成）：
 * - 刷新四类桌面组件（头部日期/农历、今天高亮、今日列表、剩余天数都按「当天」计算）；
 * - 续排下一天零点（+10s）的精确闹钟，自然跨天时系统不会给后台应用发任何广播。
 *
 * 2026-12-08 复查：原「统一不变量」只把续排提到 onReceive 同步阶段，组件刷新仍留在
 * goAsync 协程里。进程常驻时 Application.onCreate 不会重跑，协程若在调度前被杀，
 * 当天组件就停在昨天。刷新与续排性质完全相同（无 IO、幂等），一并提到同步阶段；
 * rescheduleAll 开头仍再调一次，防御直接调用它的路径。
 *
 * 2026-12-08 二次审查：三个动作的顺序与异常边界同样关键——续排排最前、
 * 且每个动作单独隔离。续排不依赖 AppWidgetManager，若排在两次刷新广播之后，
 * 任一 Binder 异常都会让 onReceive 同步段崩溃、goAsync 协程不启动、零点闹钟链
 * 直接断掉（明天不再自动刷新）；组件刷新按类/按实例分别兜住，
 * 一类失败不影响另一类。刷新与续排本身仍都是幂等、轻量操作。
 *
 * 2027-01-01 加固：改为 refreshAllNow（广播 + 直接 notify 重绑 + 400ms 补发），
 * 静态视图刷新不再只押注后台广播；日历已包含在 refreshAll 的广播与 notifyAll 中，
 * 不再另发 CALENDAR_WIDGET_REFRESH，避免毫秒级双轮广播被 ColorOS 合并丢弃。
 *
 * 2026-12-08 P1 加固：续排已改用 `setAlarmClock`（抗 Doze），并在 ReminderService
 * 内做 pending 保护——队列里已有一条更早、尚未消费的跨天闹钟时直接返回，任何同步
 * 兜底都不会把正在被 Doze 延迟投递的那条覆盖成明天。组件 `onUpdate`（30 分钟系统
 * 心跳）也会调它，闹钟链被 ROM 静默清掉后最多 30 分钟自愈。
 */
internal fun refreshWidgetsNow(context: Context) {
    // 续排是链式跨天刷新的核心，且完全不依赖组件服务，放最前；函数内部已把
    // 所有异常收住，不会再冒泡打断 onReceive / onCreate / onStart / onUpdate。
    ReminderService.scheduleMidnightRefresh(context)
    // 组件刷新逐个隔离：某一类的查询/广播失败不能连累另一类，更不能让
    // AlarmReceiver.onReceive 在同步段崩溃（进程随后可能被杀，组件停在昨天）。
    // refreshAllNow：广播 + 直接重绑（+400ms 补发），不依赖后台广播里的
    // updateAppWidget 刷静态视图；否则跨天时头部日期/农历/「今天是x」可能停在昨天。
    // 其广播列表已含日历类（onReceive 认 WIDGET_REFRESH），不再另发日历广播避免双轮合并。
    runCatching { ExpiryWidgetBase.refreshAllNow(context) }
        .onFailure { Log.w("MidnightRefresh", "widgets refresh failed", it) }
}

/** 按当前数据与设置整包重排提醒（开机 / 授权变化 / 时区变化 / 应用升级共用）。 */
internal suspend fun rescheduleAll(context: Context) {
    // 跨天兜底必须先做、且不能被后面的 IO/排程异常拖累（2026-12-08 审查定案）：
    // 原来放在函数末尾，一旦 store.load / syncScheduled 抛异常，协程直接崩，
    // 组件日期就刷不出来——即使零点闹钟续排已由 onReceive 同步兜住。
    refreshWidgetsNow(context)

    val store = ExpiryStore.get()
    store.load(context)
    val settings = SettingsStore.get()
    settings.load(context)
    ReminderService.createChannel(context)
    ReminderService.syncScheduled(
        context, store,
        settings.notifyEnabled.value, settings.notifyTime.value, settings.useAlarmClock.value,
        settings.liveUpdateEnabled.value,
    )
}

/** 开机重排：系统重启后闹钟全部丢失，按当前数据重新排程。 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val appContext = context.applicationContext
        // 系统重启后所有闹钟都没了：先清掉上次的 pending 标记，否则
        // scheduleMidnightRefresh 会把它当成「已排、等投递」而跳过，链永远接不上。
        ReminderService.clearMidnightPending(appContext)
        // 开机后国产 ROM 常在协程跑完前冻结/杀死后台进程；零点闹钟若只在
        // rescheduleAll 的协程末尾续排，就可能永远排不上，组件停在开机那天。
        // 同步段先做一次完整跨天兜底（刷组件 + 续闹钟），协程里再覆盖成同一时刻。
        refreshWidgetsNow(appContext)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                rescheduleAll(appContext)
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * 其它会让排程失效的系统事件，统一重排：
 * - 精确闹钟权限被授予或撤销（撤销时系统会取消全部精确闹钟）；
 * - 系统时间或时区变更；
 * - 应用被覆盖安装（升级后闹钟会被系统清掉）。
 */
class ReminderSyncReceiver : BroadcastReceiver() {

    companion object {
        private val ACTIONS = setOf(
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            // Manifest 已声明 DATE_CHANGED、注释也写着「收到即整包重排」，但这里
            // 漏了它：onReceive 的白名单会把 DATE_CHANGED 直接过滤掉。手动改日期
            // 的 ROM 有的只发 DATE_CHANGED 不发 TIME_SET，漏掉就续不回零点闹钟。
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ACTIONS) return
        val appContext = context.applicationContext
        // 统一不变量：所有 ACTIONS 都同步续排一次零点闹钟，不再按「是否时间变更」区分。
        // 原因不止时间对齐：
        //  - 手动调日期会连发多个 TIME_SET/DATE_CHANGED，续排若等协程跑到才执行，
        //    进程被杀后闹钟会停在「上一次改时间算出的那天」（调到 8 号续排到 9 号、
        //    调回 7 号却没重排回 8 号，真正到 8 号没有闹钟，组件停在 7 号）；
        //  - 精确闹钟权限被撤销时系统会取消「全部」精确闹钟、应用升级后闹钟也被清掉，
        //    这两个 action 恰恰会抹掉 MIDNIGHT 闹钟，更必须在同步阶段立刻补回。
        // scheduleMidnightRefresh 只读系统时间 + 写 AlarmManager，无 IO，
        // 同 requestCode + FLAG_UPDATE_CURRENT 幂等，重复排无害。
        // 组件刷新同样提到同步阶段（见 refreshWidgetsNow 注释）：进程常驻时
        // Application.onCreate 不重跑，协程若被杀，当天组件就停在昨天。
        // 这些事件都会让已排闹钟失效（时间/时区跳变、精确闹钟权限变化、覆盖安装）：
        // 先清 pending 再续排，否则 keepMidnightPending 会误判成「已排、等投递」跳过。
        ReminderService.clearMidnightPending(appContext)
        refreshWidgetsNow(appContext)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                rescheduleAll(appContext)
            } finally {
                pending.finish()
            }
        }
    }
}
