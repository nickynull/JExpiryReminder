package com.jimmy.expiryreminder

import android.app.Application
import android.content.Context
import android.content.Intent
import com.jimmy.expiryreminder.core.ExpiryStore
import com.jimmy.expiryreminder.core.SettingsStore
import com.jimmy.expiryreminder.core.load
import com.jimmy.expiryreminder.notify.ReminderService
import com.jimmy.expiryreminder.widget.ExpiryWidgetBase
import com.jimmy.expiryreminder.widget.WidgetPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.io.File

class App : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        ReminderService.createChannel(this)
        SettingsStore.get().load(this)
        // 旧版本的自定义小组件背景图已不再使用，顺手清理；同时按当前主题刷新小组件配色
        WidgetPrefs.clearLegacyBackground(this)
        ExpiryWidgetBase.refreshAll(this)
        // 语音输入已移除：旧版本把 66MB 的 Vosk 模型解压到 files/vosk-cn，
        // 升级安装不会自动删文件，这里清一次释放空间（目录不存在时是无操作）
        appScope.launch { File(filesDir, "vosk-cn").deleteRecursively() }
        // 系统深浅色切换时立刻重刷小组件配色（RemoteViews 的颜色是打包进视图
        // 的字面值，启动器不会自己重解析；不监听会出现「系统已切深色、卡片
        // 还是白底」）。ACTION_CONFIGURATION_CHANGED 只能运行时注册；进程
        // 死亡期间切深色则等下次任意刷新（开 App/每日提醒）时纠正。
        registerReceiver(
            object : android.content.BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    com.jimmy.expiryreminder.widget.ExpiryWidgetBase.refreshAll(this@App)
                    com.jimmy.expiryreminder.widget.ExpiryWidgetCalendar.refreshAll(this@App)
                }
            },
            android.content.IntentFilter(android.content.Intent.ACTION_CONFIGURATION_CHANGED),
        )
        // 数据一变就刷新桌面的三个尺寸小组件（只读本地文件，不联网）。
        // debounce 120ms（2026-11-29 教训）：每个写操作会发两次 state（mutator 先发
        // 「未落盘」的中间态，persistLocked 写盘后再发最终态），旧实现两次都会立刻
        // 广播刷新——ColorOS 桌面对毫秒级连续 updateAppWidget 会合并/丢弃后一次，
        // 把第一次「文件还没写」的旧渲染留在桌面上（左侧列表走异步重绑不受影响，
        // 出现「列表新、日历圆标旧」）。防抖后只刷一次，且必然在写盘之后。
        appScope.launch {
            ExpiryStore.get().state
                .debounce(120)
                .collect {
                    android.util.Log.d("CalWidget", "state -> rev=${it.revision} items=${it.items.size}，广播刷新")
                    ExpiryWidgetBase.refreshAll(this@App)
                }
        }
        appScope.launch {
            val store = ExpiryStore.get()
            store.load(this@App)
            // 启动时同步一次排程（补偿开机接收器没跑、数据变更没同步等情况）
            val settings = SettingsStore.get()
            ReminderService.syncScheduled(
                this@App, store,
                settings.notifyEnabled.value, settings.notifyTime.value,
                settings.useAlarmClock.value, settings.liveUpdateEnabled.value,
            )
            // 启动时挂上每天零点的跨天闹钟：日历组件头部日期/今天高亮靠它跨天刷新，
            // 触发后链式重排会再排下一天（见 ReminderService.scheduleMidnightRefresh）
            ReminderService.scheduleMidnightRefresh(this@App)
        }
    }
}
