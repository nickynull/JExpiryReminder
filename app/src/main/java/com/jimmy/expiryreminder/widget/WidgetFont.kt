package com.jimmy.expiryreminder.widget

import android.util.TypedValue
import android.widget.RemoteViews
import com.jimmy.expiryreminder.R
import com.jimmy.expiryreminder.core.SettingsStore

/**
 * 桌面小组件字体倍率：把设置里的 [SettingsStore.widgetFontScale] 应用到每一个 TextView，
 * 并按同一倍率放大按钮尺寸与间距（只放大、不缩小，见 [layoutScale]）。
 *
 * 【为什么单独一套】RemoteViews 不经过应用进程 inflater，LocalDensity 那套（应用内字体缩放）
 * 对小组件完全无效；唯一可靠的办法是逐控件写 dp 字号（COMPLEX_UNIT_DIP），这也符合项目
 * 「组件字号一律用 dp 禁 sp，不跟随系统字体缩放」的既定口径。
 *
 * 【基准值】下面的 BASE_* 常量与布局 XML 里写死的 textSize / 尺寸一一对应。改布局时必须同步
 * 改这里，否则倍率 100% 时的观感会和 XML 对不上。两处 Service 里原本写死的 10dp 天数也收拢到
 * [BASE_ROW_DAYS]。
 *
 * 【只放大不缩小】字号用 [dp]（真实倍率，0.8–1.5 双向）；按钮尺寸、间距这类布局量用
 * [layoutDp]（max(1, 倍率)）——放大字体时按钮/边距同步变大协调观感，缩小时按钮保持基准
 * 尺寸不再缩（否则小组件本就局促，按钮再缩会难以点中）。这是用户在放大字体后明确提出的要求。
 *
 * 【刷新链路】倍率变化由设置页主动刷新两类组件：buildViews 里设的静态字号/尺寸（头部 / 日历格 /
 * 按钮）靠 Factory 的签名变化触发 pushViews 直推；列表行字号/色条在 getViewAt 里随列表重绑刷新。
 * 两个 Factory 的签名都必须带上倍率（见 ExpiryWidgetService / CalendarWidgetService）。
 */
object WidgetFont {

    // 头部（small / medium / large / compact 共用）
    private const val BASE_COUNT = 16f
    private const val BASE_LABEL = 10f
    private const val BASE_MODE = 10f
    private const val BASE_ADD = 15f
    private const val BASE_EMPTY = 12f

    // 列表行
    private const val BASE_ROW_NAME = 13f
    private const val BASE_ROW_NAME_COMPACT = 12f
    private const val BASE_ROW_DAYS = 10f

    // 日历组件
    private const val BASE_CAL_DATE = 16f
    private const val BASE_CAL_LUNAR = 10f
    private const val BASE_CAL_MODE = 10f
    private const val BASE_CAL_ADD = 15f
    private const val BASE_CAL_FESTIVAL = 9f
    private const val BASE_CAL_EMPTY = 11f
    private const val BASE_CAL_HEAD = 9f
    private const val BASE_CAL_DAY = 9f
    private const val BASE_CAL_BADGE = 5f
    private const val BASE_CAL_BADGE_H = 8f         // 角标方块高度（widget_calendar.xml）
    private const val BASE_CAL_BADGE_TOP = 11f      // 角标方块距格顶的固定偏移（widget_calendar.xml）
    private const val BASE_LIST_DIVIDER = 6f        // 列表行间隔 dividerHeight（全部列表布局均 6dp）

    // 布局尺寸基准（按钮 / 间距，只放大不缩小）
    private const val BASE_BUTTON = 24f              // 三个圆钮宽高
    private const val BASE_BUTTON_MARGIN = 8f        // 列表 / 日历按钮间距
    private const val BASE_BUTTON_MARGIN_COMPACT = 6f // 紧凑卡按钮间距
    private const val BASE_TITLE_RESERVE = 96f       // 左侧文字块给右侧按钮预留的宽度
    private const val BASE_MODE_GAP = 4f             // 农历 / 标签与主体的间距（marginStart）
    private const val BASE_BAR_HEIGHT = 12f          // 列表行色条高
    private const val BASE_BAR_HEIGHT_COMPACT = 10f
    private const val BASE_BAR_GAP = 4f              // 色条与物品名的间距（marginStart）

    /** 当前倍率（SettingsStore 已在 load/update 里钳制范围）。 */
    fun scale(): Float = SettingsStore.get().widgetFontScale.value

    /** 字号基准 × 真实倍率（可放大也可缩小）。 */
    fun dp(base: Float): Float = base * scale()

    /**
     * 布局倍率：只放大不缩小（max(1, 真实倍率)）。按钮尺寸、间距用它——放大字体时同步放大，
     * 缩小时保持基准。抽成纯函数便于单测。
     */
    internal fun layoutScaleFor(fontScale: Float): Float = maxOf(1f, fontScale)

    /** 当前布局倍率。 */
    fun layoutScale(): Float = layoutScaleFor(scale())

    /** 布局基准 × 布局倍率（只放大）。 */
    fun layoutDp(base: Float): Float = base * layoutScale()

    /** 字号缩放：对单个 TextView 写 dp 字号。 */
    private fun set(views: RemoteViews, id: Int, base: Float) {
        views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp(base))
    }

    /** 尺寸缩放：对单个 view 写 dp 宽 / 高（按钮、色条等）。 */
    private fun setViewSize(views: RemoteViews, id: Int, baseW: Float, baseH: Float) {
        views.setViewLayoutWidth(id, layoutDp(baseW), TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(id, layoutDp(baseH), TypedValue.COMPLEX_UNIT_DIP)
    }

    /** 边距缩放：对单个 view 写某条边的 dp margin。edge 取 RemoteViews.MARGIN_* 常量。 */
    private fun setMargin(views: RemoteViews, id: Int, edge: Int, base: Float) {
        views.setViewLayoutMargin(id, edge, layoutDp(base), TypedValue.COMPLEX_UNIT_DIP)
    }

    /** 列表类组件头部：字号 + 按钮尺寸/间距 + 左侧文字预留宽度。
     *  compact 布局没有「天/日」钮，也没有 96dp 文字预留块，必须跳过否则 ActionException。 */
    fun applyListHeader(views: RemoteViews, compact: Boolean) {
        set(views, R.id.widget_count_total, BASE_COUNT)
        set(views, R.id.widget_label_total, BASE_LABEL)
        set(views, R.id.widget_add, BASE_ADD)
        set(views, R.id.widget_empty, BASE_EMPTY)
        if (!compact) set(views, R.id.widget_mode, BASE_MODE)

        // 按钮与间距：放大字体时同步放大，缩小时保持基准
        setViewSize(views, R.id.widget_camera, BASE_BUTTON, BASE_BUTTON)
        setViewSize(views, R.id.widget_add, BASE_BUTTON, BASE_BUTTON)
        setMargin(
            views, R.id.widget_camera, RemoteViews.MARGIN_END,
            if (compact) BASE_BUTTON_MARGIN_COMPACT else BASE_BUTTON_MARGIN,
        )
        if (!compact) {
            setViewSize(views, R.id.widget_mode, BASE_BUTTON, BASE_BUTTON)
            setMargin(views, R.id.widget_mode, RemoteViews.MARGIN_END, BASE_BUTTON_MARGIN)
            // 右侧按钮变大后给左侧文字留够空间，避免「N 提醒」与按钮重叠
            setMargin(views, R.id.widget_title_reserve, RemoteViews.MARGIN_END, BASE_TITLE_RESERVE)
        }
        setMargin(views, R.id.widget_label_total, RemoteViews.MARGIN_START, BASE_MODE_GAP)
    }

    /** 列表行：字号 + 色条高度/间距 + 行间隔。紧凑行只有物品名，没有天数视图。 */
    fun applyListItem(views: RemoteViews, compact: Boolean) {
        set(views, R.id.widget_item_name, if (compact) BASE_ROW_NAME_COMPACT else BASE_ROW_NAME)
        if (!compact) set(views, R.id.widget_item_days, BASE_ROW_DAYS)
        setViewSize(
            views, R.id.widget_item_bar, 3f,
            if (compact) BASE_BAR_HEIGHT_COMPACT else BASE_BAR_HEIGHT,
        )
        setMargin(views, R.id.widget_item_name, RemoteViews.MARGIN_START, BASE_BAR_GAP)
        // 行间隔放大：作用在行内容器（普通 LinearLayout）的 bottomMargin，
        // 而非对 ListView 反射 setDividerHeight（后者在 ColorOS 会导致整个组件加载失败）。
        // 100%/缩小时为 0，放大时叠加额外间距。
        views.setViewLayoutMargin(
            R.id.widget_item_body, RemoteViews.MARGIN_BOTTOM,
            dividerExtraDp(scale()), TypedValue.COMPLEX_UNIT_DIP,
        )
    }

    /** 日历头部 + 节日行 + 空态 + 星期表头，以及按钮尺寸/间距（表头 7 个 TextView 由 XML 里的 id 逐一赋值）。 */
    fun applyCalendarHeader(views: RemoteViews) {
        set(views, R.id.widget_cal_date, BASE_CAL_DATE)
        set(views, R.id.widget_cal_lunar, BASE_CAL_LUNAR)
        set(views, R.id.widget_cal_mode, BASE_CAL_MODE)
        set(views, R.id.widget_cal_add, BASE_CAL_ADD)
        set(views, R.id.widget_cal_festival, BASE_CAL_FESTIVAL)
        set(views, R.id.widget_cal_empty, BASE_CAL_EMPTY)
        for (id in CAL_HEAD_IDS) set(views, id, BASE_CAL_HEAD)

        setViewSize(views, R.id.widget_cal_mode, BASE_BUTTON, BASE_BUTTON)
        setViewSize(views, R.id.widget_cal_camera, BASE_BUTTON, BASE_BUTTON)
        setViewSize(views, R.id.widget_cal_add, BASE_BUTTON, BASE_BUTTON)
        setMargin(views, R.id.widget_cal_mode, RemoteViews.MARGIN_END, BASE_BUTTON_MARGIN)
        setMargin(views, R.id.widget_cal_camera, RemoteViews.MARGIN_END, BASE_BUTTON_MARGIN)
        setMargin(views, R.id.widget_cal_title_reserve, RemoteViews.MARGIN_END, BASE_TITLE_RESERVE)
        setMargin(views, R.id.widget_cal_lunar, RemoteViews.MARGIN_START, BASE_MODE_GAP)
    }

    /**
     * 角标方块距格顶的偏移：基准 11dp，随「日期数字的字号增量」同步下移，
     * 否则放大字体后数字变大、方块仍在 11dp，会盖住数字下半截。
     *
     * 数字顶 margin 1dp + 数字字号（BASE_CAL_DAY × 真实倍率），再留一点间隙。
     * 这里用布局倍率（只放大不缩小）：100% 时 = 1 + 9×1 + 1 = 11dp，与 XML 完全一致；
     * 放大时随数字同步下移；缩小时保持 11dp 不缩小（数字变小，间隙只会更大，不会重叠）。
     */
    internal fun badgeTopFor(fontScale: Float): Float {
        // 基准偏移 + 日期数字的字号增量（放大多少，方块就往下让多少）
        return BASE_CAL_BADGE_TOP + BASE_CAL_DAY * (layoutScaleFor(fontScale) - 1f)
    }

    /**
     * 角标方块高度：基准 8dp，按布局倍率「只放大不缩小」。
     * 放大字体时方块随之变高、更醒目；缩小时保持 8dp。抽纯函数便于单测。
     */
    internal fun badgeHeightFor(fontScale: Float): Float = layoutDpFor(fontScale, BASE_CAL_BADGE_H)

    /** 布局基准 × 指定倍率对应的布局倍率（只放大）。供纯函数复用，便于单测。 */
    internal fun layoutDpFor(fontScale: Float, base: Float): Float = base * layoutScaleFor(fontScale)

    /**
     * 列表物品间隔的「额外」间距（dp）：基准 6dp ×（布局倍率 − 1）。
     * 100% 与缩小时为 0，放大时随倍率增加，叠加在 ListView 固有 6dp divider 之上。
     *
     * 【为什么不用 setDividerHeight】RemoteViews 对 ListView 做反射调用
     * setInt("setDividerHeight", px) 在 ColorOS 桌面 apply 时会判定非法，直接导致
     * 「载入窗口小部件时出现问题」、整个小组件加载失败（2026-12-19 真机事故）。
     * 改为在 getViewAt 返回的行 RemoteViews 内对「行内容器」设 MARGIN_BOTTOM
     * ——作用在普通 view 上，与同处已有的色条高度/名字 margin 一样实测安全。
     */
    internal fun dividerExtraDp(fontScale: Float): Float =
        BASE_LIST_DIVIDER * (layoutScaleFor(fontScale) - 1f)

    /** 日历格：日期数字 + 角标数字（按格 id 表逐个调用）。 */
    fun applyCalendarCell(views: RemoteViews, dayId: Int, badgeId: Int) {
        set(views, dayId, BASE_CAL_DAY)
        set(views, badgeId, BASE_CAL_BADGE)
        // 方块随数字字号同步下移，避免放大字体后盖住数字。
        views.setViewLayoutMargin(
            badgeId, RemoteViews.MARGIN_TOP, badgeTopFor(scale()), TypedValue.COMPLEX_UNIT_DIP,
        )
        // 方块高度按布局倍率放大（缩小时保持 8dp），满足「放大时小方格也要适当放大」。
        // 行高固定（6 行 weight 均分），放得过大仍可能压到下一行，故用「只放大不缩小」
        // 的布局倍率而非真实倍率：1.5 倍时 8dp→12dp，增量温和。
        views.setViewLayoutHeight(
            badgeId, badgeHeightFor(scale()), TypedValue.COMPLEX_UNIT_DIP,
        )
    }

    /** 供签名拼接：倍率变化即触发 Factory 直推整卡。 */
    fun signature(): String = scale().toString()

    private val CAL_HEAD_IDS = intArrayOf(
        R.id.widget_cal_head_0, R.id.widget_cal_head_1, R.id.widget_cal_head_2,
        R.id.widget_cal_head_3, R.id.widget_cal_head_4, R.id.widget_cal_head_5,
        R.id.widget_cal_head_6,
    )
}
