package com.jimmy.expiryreminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.RemoteViews
import com.jimmy.expiryreminder.MainActivity
import com.jimmy.expiryreminder.R
import com.jimmy.expiryreminder.core.Categories
import com.jimmy.expiryreminder.core.CustomCategory
import com.jimmy.expiryreminder.core.Dates
import com.jimmy.expiryreminder.core.ExpiryItem
import com.jimmy.expiryreminder.core.ExpiryStatus
import com.jimmy.expiryreminder.core.ImageStore
import com.jimmy.expiryreminder.notify.ReminderService
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** 小组件列表的一行数据（只读本地 data.json，不联网、不申请权限）。 */
data class WidgetItem(
    val id: String,
    val name: String,
    val daysText: String,
    /** 到期日期文本（「12月3日」），日历组件的日期模式用；其他组件不读这个字段。 */
    val dateText: String,
    /** 左侧色条：分类色，与软件内列表卡片的色条同一个来源。 */
    val barColor: Int,
    /** 剩余天数字：到期状态色。 */
    val statusColor: Int,
    val rowBg: Int,
)

/** 一次读取 data.json 后的完整快照：混排行数据 + 物品总数。 */
data class WidgetSnapshot(
    /** 全部未归档物品，按到期日升序（混排，不按模式拆分）。 */
    val rows: List<WidgetItem>,
    val itemCount: Int,
)

/** 日历格的一天：到期物品数 + 最紧急状态（角标色用）。 */
data class CalendarDay(
    val iso: String,
    val count: Int,
    val status: ExpiryStatus,
    /** 该天最早到期的物品 id，供格点击定位；无物品为 null。 */
    val firstItemId: String?,
)

/** 日历小组件的完整快照：左侧可滚动的全部物品列表 + 当月每天的计数桶。 */
data class CalendarSnapshot(
    /** 全部未归档物品，按到期排序（与三个列表组件同口径，可滚动）。 */
    val rows: List<WidgetItem>,
    /** key = yyyy-MM-dd，覆盖当月每一天（>= 今天的才有计数）。 */
    val days: Map<String, CalendarDay>,
)

object WidgetData {
    private const val MAX_ROWS = 60

    /**
     * 周期提醒入选上限：防止短周期提醒长期霸占列表顶部。
     *
     * 背景：周期提醒的 expireAt 永远贴着当前周期，按到期日升序时必然排在
     * 一次性倒数提醒物品之前，数量一多就把其他物品挤出可视区。因此倒数提醒
     * 优先占位（最多 MAX_ROWS 条），周期提醒最多补入 REPEAT_MAX_ROWS 条；
     * 合并后再按到期日统一重排，展示顺序仍是紧迫度优先，只是周期提醒的
     * 入选条数有上限。若列表里只有周期提醒，仍最多展示 MAX_ROWS 条。
     */
    private const val REPEAT_MAX_ROWS = 12

    /**
     * 解析结果缓存：data.json 的 (mtime, size)、深浅色、**当天日期** 都没变时直接复用。
     * RemoteViewsFactory.onDataSetChanged 会在每次列表刷新/滚动时被调用，
     * 不缓存的话每条都要重新解析整份 data.json（几千条时明显卡顿）。
     * 日期必须进 stamp（2026-11-29 日历组件教训）：跨天时 data.json 没变，
     * 但农历/节日/今天的列表全变了，缓存不失效就会显示昨天的内容。
     */
    private var cacheStamp: String? = null
    private var cache: RawParsed? = null

    /** data.json 的一次解析结果：未归档物品 + 分类色映射（hex 字符串，供列表与日历两个快照共用）。 */
    private class RawParsed(
        val items: List<ExpiryItem>,
        val colors: Map<String, String>,
    )

    @Synchronized
    private fun parse(context: Context): RawParsed {
        val file = ImageStore.dataFile(context)
        if (!file.exists()) return RawParsed(emptyList(), emptyMap())
        val dark = WidgetTheme.isDark(context)
        val stamp = "${file.lastModified()}|${file.length()}|$dark|${Dates.todayISO()}"
        cache?.let { if (stamp == cacheStamp) return it }
        val root = runCatching { JSONObject(file.readText()) }.getOrNull()
            ?: return RawParsed(emptyList(), emptyMap())
        val arr = root.optJSONArray("items") ?: return RawParsed(emptyList(), emptyMap())

        // 分类色条必须和软件内部一致：内置分类颜色 + 用户改色覆盖 + 自定义分类颜色。
        // 不能用到期状态色代替，状态色只用于行底色与剩余天数。
        val overrides = HashMap<String, String>()
        root.optJSONObject("categoryColors")?.let { obj ->
            for (key in obj.keys()) overrides[key] = obj.optString(key)
        }
        val categoryColors = Categories.BUILTIN
            .associate { it.id to (overrides[it.id] ?: it.color) }
            .toMutableMap()
        root.optJSONArray("categories")?.let { cats ->
            for (i in 0 until cats.length()) {
                CustomCategory.fromJson(cats.opt(i))?.let { categoryColors[it.id] = it.color }
            }
        }

        // 空间信息不再展示在小组件行内（2026-11-26 用户要求去掉「空间 · 添加日期」副标题）

        val items = ArrayList<ExpiryItem>()
        for (i in 0 until arr.length()) {
            ExpiryItem.fromJson(arr.opt(i))?.let { if (!it.archived) items += it }
        }
        val parsed = RawParsed(items, categoryColors)
        cacheStamp = stamp
        cache = parsed
        return parsed
    }

    /** 到期剩余天数 → 状态（与软件内列表口径一致）。 */
    private fun statusFor(days: Int): ExpiryStatus = when {
        days == Int.MAX_VALUE -> ExpiryStatus.normal
        days < 0 -> ExpiryStatus.expired
        days <= 7 -> ExpiryStatus.soon
        days <= 30 -> ExpiryStatus.month
        else -> ExpiryStatus.normal
    }

    private fun barColorOf(colors: Map<String, String>, category: String?): Int = runCatching {
        Color.parseColor(colors[category ?: ""] ?: "#909399")
    }.getOrDefault(Color.GRAY)

    private fun statusColorOf(status: ExpiryStatus, dark: Boolean): Int = runCatching {
        Color.parseColor(WidgetTheme.statusHex(status, dark))
    }.getOrDefault(Color.GRAY)

    @Synchronized
    fun load(context: Context): WidgetSnapshot {
        val parsed = parse(context)
        val dark = WidgetTheme.isDark(context)
        val items = parsed.items
        // 选取：倒数提醒优先占位，周期提醒限量补入（见 REPEAT_MAX_ROWS 注释），
        // 合并后按到期日重排，行序仍按紧迫度展示
        val sorted = items.sortedWith(compareBy({ it.expireAt.ifBlank { "9999-12-31" } }, { it.name }))
        val countdownRows = sorted.filter { !it.repeatEnabled }.take(MAX_ROWS)
        val repeatRows = sorted.filter { it.repeatEnabled }
            .take(minOf(REPEAT_MAX_ROWS, MAX_ROWS - countdownRows.size))
        val selected = (countdownRows + repeatRows)
            .sortedWith(compareBy({ it.expireAt.ifBlank { "9999-12-31" } }, { it.name }))
        val rows = ArrayList<WidgetItem>(selected.size)
        for (item in selected) {
            val days = if (item.expireAt.isBlank()) Int.MAX_VALUE
                else (runCatching { Dates.daysUntil(item.expireAt) }.getOrNull() ?: Int.MAX_VALUE)
            val status = statusFor(days)
            rows += WidgetItem(
                id = item.id,
                name = item.name,
                daysText = if (item.expireAt.isBlank()) "未设置"
                else Dates.describeRemaining(item.expireAt),
                dateText = if (item.expireAt.isBlank()) "未设置"
                else runCatching {
                    LocalDate.parse(item.expireAt).format(java.time.format.DateTimeFormatter.ofPattern("M月d日"))
                }.getOrDefault(item.expireAt),
                barColor = barColorOf(parsed.colors, item.category),
                statusColor = statusColorOf(status, dark),
                rowBg = WidgetTheme.rowBg(status, dark),
            )
        }
        return WidgetSnapshot(
            rows = rows,
            itemCount = items.size,
        )
    }

    /**
     * 日历快照：当天到期列表 + 当月每天的计数桶（含最紧急状态色与首个物品 id）。
     * 当月每一天都统计（含今天之前已过期的日期，红色圆标；仅限当月，上月不渲染）。
     * 归档物品不参与计数。周期提醒按数据里的 expireAt 参与计数。
     */
    @Synchronized
    fun loadCalendar(context: Context): CalendarSnapshot {
        val parsed = parse(context)
        val today = LocalDate.now()

        // 左侧列表 = 全部未归档物品（与三个列表组件同口径，可滚动查看），不再只显示今天到期。
        // 2026-11-29 用户定稿：复用 load() 的选取/排序逻辑（倒数提醒优先 + 周期提醒限量 + 到期日排序），
        // 行内显示真实剩余天数与状态色，避免另写一套造成口径漂移。
        val rows = load(context).rows

        val byDay = HashMap<String, MutableList<ExpiryItem>>()
        for (item in parsed.items) {
            if (item.expireAt.isBlank() || !Dates.isValidISODate(item.expireAt)) continue
            // 历史日期也统计（2026-11-29 用户指出 28 号不显示数量）：过期日同样标角标，
            // 状态按 daysUntil<0 → expired（红色），与列表「已过期 N 天」口径一致
            byDay.getOrPut(item.expireAt) { ArrayList() }.add(item)
        }

        val month = YearMonth.from(today)
        val days = HashMap<String, CalendarDay>()
        for (d in 1..month.lengthOfMonth()) {
            val date = month.atDay(d)
            val iso = date.toString()
            val hits = byDay[iso] ?: continue
            val daysUntil = Dates.daysUntil(iso, today) ?: continue
            days[iso] = CalendarDay(
                iso = iso,
                count = hits.size,
                status = statusFor(daysUntil),
                firstItemId = hits.minByOrNull { it.name }?.id,
            )
        }
        return CalendarSnapshot(rows = rows, days = days)
    }
}

/**
 * 桌面小组件基类：标准 Android AppWidget（ColorOS 万能卡片/原子组件按此协议适配）。
 *
 * 列表用可滚动的 ListView（RemoteViewsService 提供）。历史教训（勿回退）：
 * adapter intent 的 data URI 必须固定为实例级（不按内容/模式拆分），否则部分启动器
 * （ColorOS）不重建连接，会留下残留工厂互相覆盖列表；工厂每次 onDataSetChanged
 * 动态读数据快照，连接复用也总能拿到最新内容。
 *
 * 交互能力边界（勿再尝试）：RemoteViews 只支持点击类交互
 * （setOnClickPendingIntent / setPendingIntentTemplate / 行内 fillInIntent），
 * 没有 setOnLongClickListener 之类的长按 API；且长按手势由启动器保留用于弹出
 * 小组件管理菜单（调整大小/移除等），启动器窗口层级更高，应用收不到该事件。
 * ColorOS 万能卡片同样基于 AppWidget 协议，结论一致：小组件内无法实现
 * 「长按卡片添加任务」，只能用卡片内按钮/区域点击替代。
 */
abstract class ExpiryWidgetBase : AppWidgetProvider() {

    /** 正常尺寸布局。 */
    protected abstract val layoutRes: Int

    /** 拖小后的紧凑布局（三个尺寸共用 widget_compact）。 */
    protected abstract val compactLayoutRes: Int

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        // updatePeriodMillis（30 分钟）是独立于应用闹钟链的系统心跳：顺手续排零点
        // 闹钟，ROM 静默清掉闹钟后最多 30 分钟自愈。scheduleMidnightRefresh 带
        // pending 保护，不会把 Doze 延迟投递中的那条推到明天。
        ReminderService.scheduleMidnightRefresh(context)
        // 逐实例隔离：跨天批量刷新时，某个实例的 buildViews 若抛异常（Binder / 读盘），
        // 不能让同批次后面的实例全部不刷。
        for (id in appWidgetIds) {
            runCatching { updateOne(context, appWidgetManager, id) }
                .onFailure { Log.w("WidgetRefresh", "onUpdate id=$id failed", it) }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        // ColorOS 17 允许自由拖动改尺寸：重渲染以适配新高度，拖小后切换紧凑布局
        updateOne(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                ?: mgr.getAppWidgetIds(ComponentName(context, this::class.java))
            // 同上：一个实例失败不影响同批次的其它实例。
            for (id in ids) {
                runCatching { updateOne(context, mgr, id) }
                    .onFailure { Log.w("WidgetRefresh", "refresh id=$id failed", it) }
            }
        } else if (intent.action == ACTION_TOGGLE_DATE_MODE) {
            // 天/日切换钮：翻转全局显示模式（倒计时↔日期，与日历组件共用同一开关），
            // 再让四类组件一起刷新（含日历：它 onReceive 也认基类 ACTION_REFRESH）。
            WidgetPrefs.toggleCalendarShowDate(context)
            refreshAll(context)
        }
    }

    @Suppress("DEPRECATION")
    private fun updateOne(context: Context, mgr: AppWidgetManager, id: Int) {
        // 两步独立兜底：静态直推抛异常时仍要触发列表重绑，让 Factory 走 pushViews 重试
        runCatching { mgr.updateAppWidget(id, buildViews(context, mgr, id)) }
            .onFailure { Log.w("WidgetRefresh", "updateAppWidget id=$id failed", it) }
        runCatching { mgr.notifyAppWidgetViewDataChanged(id, R.id.widget_list) }
            .onFailure { Log.w("WidgetRefresh", "notify id=$id failed", it) }
    }

    /**
     * 组装整卡 RemoteViews。Provider 与 Factory 直推共用同一函数：
     * ColorOS 上从广播路径 updateAppWidget 刷静态视图（按钮文字/计数）不可靠，
     * 必须借 Factory 重绑这条实测可用路径重建整卡直推，按钮文字才能与列表同源刷新。
     */
    @Suppress("DEPRECATION")
    internal fun buildViews(context: Context, mgr: AppWidgetManager, id: Int): RemoteViews {
        val compact = isCompact(mgr.getAppWidgetOptions(id))
        val views = RemoteViews(context.packageName, if (compact) compactLayoutRes else layoutRes)
        // 头部字号按设置里的桌面组件倍率缩放（compact 布局无「天/日」钮，内部已分流跳过）
        WidgetFont.applyListHeader(views, compact)
        val snapshot = WidgetData.load(context)
        val dark = WidgetTheme.isDark(context)
        val palette = WidgetTheme.palette(dark)

        // 头部单一总数：N 提醒（倒数提醒 + 周期提醒合并计数），标签用主色对齐 ColorOS 待办。
        // 四个布局（含紧凑卡）都有统计视图，直接赋值
        views.setTextViewText(R.id.widget_count_total, snapshot.itemCount.toString())
        views.setTextColor(R.id.widget_count_total, palette.title)
        views.setTextColor(R.id.widget_label_total, palette.accent)

        views.setTextColor(R.id.widget_empty, palette.muted)
        views.setOnClickPendingIntent(R.id.widget_add, addPendingIntent(context))
        // 长按卡片被启动器保留为小组件管理手势（见 ExpiryWidgetBase 类注释），
        // 无法用它触发新增；空态区域整块可点，作为无物品时最直接的添加入口
        views.setOnClickPendingIntent(R.id.widget_empty, addPendingIntent(context))
        views.setOnClickPendingIntent(R.id.widget_camera, cameraPendingIntent(context))
        // 点头部空白区（计数/标签周围）直接进应用主页；相机键与「+」的子控件点击优先于父容器
        views.setOnClickPendingIntent(R.id.widget_header, mainPendingIntent(context))
        // 相机键：圆底与应用图标底色一致（#FFC107），图标白色（colorFilter 着色，不影响底形）
        views.setInt(R.id.widget_camera, "setBackgroundResource", WidgetTheme.camBg(dark))
        views.setInt(R.id.widget_camera, "setColorFilter", WidgetTheme.camIcon(dark))
        // 天/日切换钮：字样 = 当前模式（天=倒计时 / 日=到期日期），与相机/加号同款
        // 实心品牌黄底 + 白字。紧凑布局没有这个视图，必须按 compact 分流跳过——
        // RemoteViews 对不存在的 id 赋值会抛 ActionException，桌面显示「载入窗口小部件时出现问题」。
        if (!compact) {
            val showDate = WidgetPrefs.calendarShowDate(context)
            views.setTextViewText(R.id.widget_mode, if (showDate) "日" else "天")
            views.setTextColor(R.id.widget_mode, WidgetTheme.camIcon(dark))
            views.setInt(R.id.widget_mode, "setBackgroundResource", WidgetTheme.camBg(dark))
            views.setOnClickPendingIntent(R.id.widget_mode, toggleDateModePendingIntent(context))
        }

        // 卡片颜色跟随应用浅色/深色主题
        views.setInt(R.id.widget_scrim, "setBackgroundColor", palette.card)
        views.setViewVisibility(R.id.widget_bg_image, android.view.View.GONE)

        views.setViewVisibility(
            R.id.widget_empty,
            if (snapshot.rows.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE,
        )

        // adapter URI 固定为实例级（不按内容拆分），工厂动态读快照，杜绝残留工厂竞态
        val adapter = Intent(context, ExpiryWidgetService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            data = Uri.parse("jexpiry://widget/$id")
        }
        views.setRemoteAdapter(R.id.widget_list, adapter)
        views.setEmptyView(R.id.widget_list, R.id.widget_empty)
        views.setPendingIntentTemplate(R.id.widget_list, listTemplate(context))

        return views
    }

    /** 行点击模板：fillInIntent 由 Factory 带物品 id，进主页并滚动定位该物品。 */
    private fun listTemplate(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )

    /** 右上角「+」：清空任务栈重开，直接落到新增页。 */
    private fun addPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 7001,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_ADD, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** 「+」左侧相机键：落到与主页相机按钮相同的选图（拍照）页。 */
    private fun cameraPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 7002,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_CAMERA, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** 点模式切换钮：显式广播给本实例对应的 Provider 翻转全局显示模式（request code 独立）。 */
    private fun toggleDateModePendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 7008,
            Intent(context, this::class.java)
                .setAction(ACTION_TOGGLE_DATE_MODE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** 点头部进应用主页：不开新任务栈顶行为，回到正常主页。 */
    private fun mainPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 7003,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        /** 应用内数据变化时发的私有刷新广播，不对外暴露。 */
        const val ACTION_REFRESH = "com.jimmy.expiryreminder.action.WIDGET_REFRESH"

        /** 模式切换钮广播：翻转全局「倒计时↔日期」显示模式（四类组件共用同一开关）。 */
        const val ACTION_TOGGLE_DATE_MODE =
            "com.jimmy.expiryreminder.action.WIDGET_TOGGLE_DATE_MODE"

        /**
         * 紧凑判定：只按宽度判（当前宽 < 250dp，两格宽）。
         * 2026-11-26 教训：原实现还有「MIN_HEIGHT < 100dp」分支，但
         * OPTION_APPWIDGET_MIN_HEIGHT 是横屏下的最小高度（启动器上报的最小边），
         * 竖屏很高的卡片横屏高度可能不足 100dp，导致 Provider 误判紧凑、
         * 套上没有统计视图的 widget_compact 头部——而 Factory 在另一次
         * onDataSetChanged 时判为非紧凑、出正常行，形成「头部无统计数、
         * 行有剩余天数」的混合状态（用户报过「统计数量莫名消失」）。
         * MIN_WIDTH 是竖屏宽度，可靠；高度不再参与判定。
         */
        fun isCompact(options: Bundle?): Boolean {
            if (options == null) return false
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, Int.MAX_VALUE)
            return w in 1..249
        }

        /**
         * 直推整卡（不走广播）：Factory.onDataSetChanged 时调用。
         * ColorOS 上广播路径 updateAppWidget 刷静态视图（按钮文字）不可靠，
         * 借列表重绑这条实测可用路径重建整卡直推。按 appWidgetId 反查所属 Provider 类。
         */
        /** 四类组件统一清单，避免 refreshAll / notifyAll / pushAllViewsNow 漏掉日历类。 */
        private val WIDGET_CLASSES = listOf(
            ExpiryWidgetSmall::class.java,
            ExpiryWidgetMedium::class.java,
            ExpiryWidgetLarge::class.java,
            ExpiryWidgetCalendar::class.java,
        )

        /** 按 appWidgetId 的 provider className 反查实例（无 getComponentName API）。 */
        private fun providerFor(context: Context, id: Int): AppWidgetProvider? {
            val className = AppWidgetManager.getInstance(context)
                .getAppWidgetInfo(id)?.provider?.className
            return when (className) {
                ExpiryWidgetSmall::class.java.name -> ExpiryWidgetSmall()
                ExpiryWidgetMedium::class.java.name -> ExpiryWidgetMedium()
                ExpiryWidgetLarge::class.java.name -> ExpiryWidgetLarge()
                ExpiryWidgetCalendar::class.java.name -> ExpiryWidgetCalendar()
                else -> null
            }
        }

        /** 统一构建整卡 RemoteViews：列表类与日历类 buildViews 签名不同。 */
        private fun buildFor(
            provider: AppWidgetProvider,
            context: Context,
            mgr: AppWidgetManager,
            id: Int,
        ): RemoteViews = when (provider) {
            is ExpiryWidgetCalendar -> provider.buildViews(context, id)
            is ExpiryWidgetBase -> provider.buildViews(context, mgr, id)
            else -> error("unsupported widget provider ${provider.javaClass.name}")
        }

        /** 返回是否直推成功：Factory 仅在成功后记录签名，失败时下次重绑会重试。 */
        internal fun pushViews(context: Context, id: Int): Boolean = runCatching {
            val mgr = AppWidgetManager.getInstance(context)
            val provider = providerFor(context, id) ?: return@runCatching false
            mgr.updateAppWidget(id, buildFor(provider, context, mgr, id))
            true
        }.onFailure { Log.w("WidgetRefresh", "pushViews id=$id failed", it) }
            .getOrDefault(false)

        /**
         * 从 App 进程立即直推四类组件的整卡静态视图（头部/日历格/按钮字样/字号）。
         * 不走广播、不等 Factory 异步重绑：ColorOS 上广播路径 updateAppWidget 不可靠，
         * 而 App 进程直调 AppWidgetManager.updateAppWidget 与 Factory.pushViews 同路径
         * 实测可用。用于调整组件字体倍率/主题、跨天等必须「立即」生效的时机。
         */
        fun pushAllViewsNow(context: Context) {
            val mgr = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
            for (clazz in WIDGET_CLASSES) {
                runCatching {
                    for (id in mgr.getAppWidgetIds(ComponentName(context, clazz))) {
                        runCatching {
                            val provider = providerFor(context, id) ?: return@runCatching
                            mgr.updateAppWidget(id, buildFor(provider, context, mgr, id))
                        }.onFailure {
                            Log.w("WidgetRefresh", "pushViewsNow ${clazz.simpleName} id=$id failed", it)
                        }
                    }
                }.onFailure { Log.w("WidgetRefresh", "pushAllViewsNow ${clazz.simpleName} failed", it) }
            }
        }

        /** App 数据变化时调用：让全部尺寸的列表组件与日历组件一起刷新。 */
        fun refreshAll(context: Context) {
            // 跨天零点会连续调用多次：按组件类逐个隔离，某一类的 getAppWidgetIds /
            // sendBroadcast 抛异常不能连累其它三类，也不能让调用方（App.onCreate、
            // MainActivity.onStart、Receiver 同步段）崩溃——否则当天组件全停在昨天。
            val mgr = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
            for (clazz in WIDGET_CLASSES) {
                runCatching {
                    val ids = mgr.getAppWidgetIds(ComponentName(context, clazz))
                    if (ids.isEmpty()) return@runCatching
                    context.sendBroadcast(
                        Intent(context, clazz)
                            .setAction(ACTION_REFRESH)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
                    )
                }.onFailure { Log.w("WidgetRefresh", "refresh ${clazz.simpleName} failed", it) }
            }
        }

        /**
         * 直接触发四类组件的列表重绑（不走广播）：ColorOS 上「广播→updateAppWidget」
         * 刷静态视图（按钮字样、头部字号、日历日期、「今天是x」）不可靠，真正生效靠
         * Factory.onDataSetChanged 的签名比对 → pushViews 直推整卡。从 App 进程直接
         * notify 绕开广播送达/合并这一环，保证重绑一定发生。
         */
        @Suppress("DEPRECATION")
        fun notifyAll(context: Context) {
            val mgr = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
            for (clazz in WIDGET_CLASSES) {
                runCatching {
                    val ids = mgr.getAppWidgetIds(ComponentName(context, clazz))
                    val listId = if (clazz == ExpiryWidgetCalendar::class.java) {
                        R.id.widget_cal_list
                    } else {
                        R.id.widget_list
                    }
                    for (id in ids) {
                        runCatching { mgr.notifyAppWidgetViewDataChanged(id, listId) }
                            .onFailure {
                                Log.w("WidgetRefresh", "notify ${clazz.simpleName} id=$id failed", it)
                            }
                    }
                }.onFailure { Log.w("WidgetRefresh", "notifyAll ${clazz.simpleName} failed", it) }
            }
        }

        /**
         * 强刷新：广播（刷列表数据）+ 立即直推整卡静态视图 + 立即通知列表重绑，
         * 并在 400ms 后补发一轮（防第一次被桌面节流；Factory 签名相同自动跳过，重复无害）。
         * 用于改组件字体倍率/主题、跨天补刷、回到前台等「静态视图必须立刻更新」的时机。
         * refreshAll 的广播列表已含日历类（日历 onReceive 认 WIDGET_REFRESH），
         * 不再另发 CALENDAR_WIDGET_REFRESH，避免毫秒级双轮广播被 ColorOS 合并/丢弃。
         */
        fun refreshAllNow(context: Context) {
            refreshAll(context)
            pushAllViewsNow(context)
            notifyAll(context)
            Handler(Looper.getMainLooper()).postDelayed({
                pushAllViewsNow(context)
                notifyAll(context)
            }, 400L)
        }
    }
}

/** 2×2 紧凑：只显示最紧急的几条，列表可滚动。 */
class ExpiryWidgetSmall : ExpiryWidgetBase() {
    override val layoutRes: Int = R.layout.widget_small
    override val compactLayoutRes: Int = R.layout.widget_compact
}

/** 4×2 中等：一屏能看更多条目。 */
class ExpiryWidgetMedium : ExpiryWidgetBase() {
    override val layoutRes: Int = R.layout.widget_medium
    override val compactLayoutRes: Int = R.layout.widget_compact
}

/** 4×4 大：完整清单 + 状态说明。 */
class ExpiryWidgetLarge : ExpiryWidgetBase() {
    override val layoutRes: Int = R.layout.widget_large
    override val compactLayoutRes: Int = R.layout.widget_compact
}
