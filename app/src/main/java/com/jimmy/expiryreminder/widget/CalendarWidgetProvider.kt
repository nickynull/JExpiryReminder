package com.jimmy.expiryreminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.os.BundleCompat
import com.jimmy.expiryreminder.MainActivity
import com.jimmy.expiryreminder.R
import com.jimmy.expiryreminder.core.ExpiryStatus
import com.jimmy.expiryreminder.notify.ReminderService
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/**
 * 日历小组件（4×2）：
 * - 头部 =「M月d日 + 农历」单行，与右侧圆钮垂直居中；统计数不再展示（2026-11-29 定稿）。
 * - 左侧 = 当天到期物品列表（复用 widget_item 行布局与 pendingLocate 定位）。
 * - 右侧 = 当月日历 42 格（周日起始；按当月实际周数显示 4/5/6 行，
 *   多余周行整体 GONE，剩余行等分高度，避免 5 行月份底部出现整行空白）+ 第 7 个等高行「今天是节日/
 *   星期x」（与日期行同行高均分，节日主色高亮、非节日灰色回落，恒显；
 *   节日数据来自 LunarHelper）。
 *   日期数字 9dp 顶对齐，正下方紧凑挂满格宽数字圆角方块（白字 5dp，
 *   显当天到期数，≥5 显 5+；2026-11-30 定案：圆 → 圆角 2dp 方块，宽度充满整格；
 *   2027-01-01 终案：高度由 WidgetFont 按当月行数/倍率写确定 dp（上限 10~12dp，
 *   卡片拉高后不再胀高）；
 *   2027-01-02 终案：每格改竖直 LinearLayout，日期在上（确定高度 9dp×倍率×1.25，含字形盒，
 *   覆盖红米 MiSans 字脚不溢出、且与 dayAreaFor 同源，避免 wrap_content 多出不可见行高）、
 *   角标在下自然排布，不靠角标 marginTop 绝对定位，XML 边距 0dp；
 *   角标高度按 AppWidgetOptions 实际高度推算（不加补偿，实测 options 准确），
 *   严格 = min(真实行高 − 日期高度 − 0.5dp 行底余量, 10~12dp 上限)，
 *   字号按高度钳制，保证不贴下一行日期数字、白字不被裁）。
 *   （2026-11-29 压紧版定案；底行改等高行：固定高度底行会挤压 6 行格子
 *   导致圆标被压扁，2026-11-29 晚定案）
 *
 * 农历/节日来自 LunarHelper（lunar-java，全离线）；法定节假日/调休不显示（2026-11-29 定稿）。
 *
 * 【架构定案，勿回退】右侧日历用 42 个静态格（widget_cal_cN/dN/bN），Provider 逐格赋值；
 * 全组件只有一个 collection（左侧 ListView），adapter URI 固定实例级 jexpiry://callist/$id。
 * 2026-11-29 崩溃教训：曾给左侧 ListView + 右侧 GridView 各挂一个 RemoteViewsAdapter，
 * 并按 mode 拆成 callist/calgrid 两条 URI —— ColorOS 上同一 RemoteViews 挂两个 collection
 * 会加载失败（桌面显示「载入窗口小部件时出现问题」），且违反「URI 不按模式拆分」的既定教训。
 * 改静态格后无第二 collection，URI 单一，彻底规避。
 */
class ExpiryWidgetCalendar : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        // 与三个列表组件同一套：30 分钟系统心跳顺手续排零点闹钟（链最多 30 分钟自愈），
        // 再逐实例重渲染；排程带 pending 保护，不会推迟 Doze 延迟中的闹钟。
        ReminderService.scheduleMidnightRefresh(context)
        // 逐实例隔离：跨天批量刷新时，某个实例的 buildViews 若抛异常，
        // 不能让同批次后面的实例全部不刷。
        for (id in appWidgetIds) {
            runCatching { updateOne(context, appWidgetManager, id) }
                .onFailure { android.util.Log.w("CalWidget", "onUpdate id=$id failed", it) }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        updateOne(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        android.util.Log.d("CalWidget", "onReceive action=${intent.action}")
        // 同时认两个 action：App.kt 数据变化走 ExpiryWidgetBase.refreshAll 发 WIDGET_REFRESH
        // （该 refreshAll 的组件列表已含日历），定时重排走本组件 refreshAll 发 CALENDAR_WIDGET_REFRESH。
        // 2026-11-29 教训：只认自己的 action 会导致增删改物品后日历不刷新，只有开机/定时重排才更新。
        if (intent.action == ACTION_REFRESH || intent.action == ExpiryWidgetBase.ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                ?: mgr.getAppWidgetIds(ComponentName(context, this::class.java))
            // 同上：一个实例失败不影响同批次的其它实例。
            for (id in ids) {
                runCatching { updateOne(context, mgr, id) }
                    .onFailure { android.util.Log.w("CalWidget", "refresh id=$id failed", it) }
            }
        } else if (intent.action == ACTION_TOGGLE_DATE_MODE) {
            // 切换钮：翻转全局显示模式（倒计时↔日期）后刷新所有实例。
            // updateOne = updateAppWidget（静态格+按钮字样）+ notifyAppWidgetViewDataChanged
            // （列表重绑）；Factory 签名含模式，重绑后还会走 pushViews 直推兜底。
            WidgetPrefs.toggleCalendarShowDate(context)
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, this::class.java))
            for (id in ids) updateOne(context, mgr, id)
        }
    }

    @Suppress("DEPRECATION")
    private fun updateOne(context: Context, mgr: AppWidgetManager, id: Int) {
        // 两步独立兜底：静态直推抛异常时仍要触发列表重绑，让 Factory 走 pushViews 重试
        runCatching { mgr.updateAppWidget(id, buildViews(context, id)) }
            .onFailure { android.util.Log.w("CalWidget", "updateAppWidget id=$id failed", it) }
        runCatching { mgr.notifyAppWidgetViewDataChanged(id, R.id.widget_cal_list) }
            .onFailure { android.util.Log.w("CalWidget", "notify id=$id failed", it) }
        android.util.Log.d("CalWidget", "updateOne id=$id")
    }

    /** 组装整卡 RemoteViews（头部 + 左列表 adapter + 右侧 42 格静态日历）。 */
    @Suppress("DEPRECATION")
    internal fun buildViews(context: Context, id: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_calendar)
        val dark = WidgetTheme.isDark(context)
        val palette = WidgetTheme.palette(dark)
        val info = LunarHelper.dayInfo(LocalDate.now())
        // 头部/节日/空态/星期表头字号按设置的桌面组件倍率缩放
        WidgetFont.applyCalendarHeader(views)

        // 头部：日期 + 农历单行，与右侧圆钮垂直居中（节日行已移至日历第 7 行）
        views.setTextViewText(R.id.widget_cal_date, info.dateText)
        views.setTextColor(R.id.widget_cal_date, palette.title)
        views.setTextViewText(R.id.widget_cal_lunar, info.lunarText)
        views.setTextColor(R.id.widget_cal_lunar, palette.muted)

        // 第 7 行（与日期行同行高）：今天是节日 → 主色高亮；非节日 → 星期x 灰色回落（恒显）
        val festivalText = info.festival.orEmpty()
        val bottomText = if (festivalText.isNotEmpty()) {
            "今天是$festivalText"
        } else {
            "今天是星期" + WEEKDAY_CN[LocalDate.now().dayOfWeek.value]
        }
        views.setTextViewText(R.id.widget_cal_festival, bottomText)
        views.setTextColor(
            R.id.widget_cal_festival,
            if (festivalText.isNotEmpty()) palette.accent else palette.muted,
        )

        // 头部按钮：与现有三个列表组件同一套（相机圆底主题化，图标白色）
        views.setOnClickPendingIntent(R.id.widget_cal_add, addPendingIntent(context))
        views.setOnClickPendingIntent(R.id.widget_cal_empty, addPendingIntent(context))
        views.setOnClickPendingIntent(R.id.widget_cal_camera, cameraPendingIntent(context))
        views.setOnClickPendingIntent(R.id.widget_cal_header, mainPendingIntent(context))
        views.setInt(R.id.widget_cal_camera, "setBackgroundResource", WidgetTheme.camBg(dark))
        views.setInt(R.id.widget_cal_camera, "setColorFilter", WidgetTheme.camIcon(dark))
        // 显示模式切换钮：字样 = 当前模式（天=倒计时 / 日=日期）；
        // 与相机/加号完全同款：实心品牌黄底（#FFC107，两主题同色）+ 白字
        val showDate = WidgetPrefs.calendarShowDate(context)
        views.setOnClickPendingIntent(R.id.widget_cal_mode, toggleDateModePendingIntent(context))
        views.setTextViewText(R.id.widget_cal_mode, if (showDate) "日" else "天")
        views.setInt(R.id.widget_cal_mode, "setBackgroundResource", WidgetTheme.camBg(dark))
        views.setTextColor(R.id.widget_cal_mode, WidgetTheme.camIcon(dark))
        // 卡片底色跟随深浅色主题
        views.setInt(R.id.widget_cal_scrim, "setBackgroundColor", palette.card)
        views.setTextViewText(R.id.widget_cal_empty, "今天无到期")
        views.setTextColor(R.id.widget_cal_empty, palette.muted)

        // 左侧列表：唯一 collection，adapter URI 固定实例级（勿按模式/内容拆分）
        val listIntent = Intent(context, CalendarWidgetService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            data = Uri.parse("jexpiry://callist/$id")
        }
        views.setRemoteAdapter(R.id.widget_cal_list, listIntent)
        views.setEmptyView(R.id.widget_cal_list, R.id.widget_cal_empty)
        views.setPendingIntentTemplate(R.id.widget_cal_list, mainPendingIntent(context))

        // 右侧日历：静态 42 格逐格赋值（无第二 collection / adapter）
        // 角标高度按组件实际高度自适应（拉高卡片后能涨到上限），读不到再回退两格高基准
        fillCalendar(context, views, dark, palette, calendarBodyHeight(context, id))

        return views
    }

    /** 读取组件实际高度（dp）并推算日历体高度；读不到时回退 WidgetFont 的两格高基准。 */
    private fun calendarBodyHeight(context: Context, id: Int): Float {
        val options = runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetOptions(id)
        }.getOrNull() ?: return WidgetFont.BASE_CAL_BODY_H
        val widgetH = actualWidgetHeightDp(options)
        return if (widgetH > 0f) {
            WidgetFont.calendarBodyHeightFor(widgetH, WidgetFont.scale())
        } else {
            WidgetFont.BASE_CAL_BODY_H
        }
    }

    /** 优先取 OPTION_APPWIDGET_SIZES 中宽度最接近当前宽度的 size 高度，回退 MAX/MIN_HEIGHT。 */
    private fun actualWidgetHeightDp(options: Bundle): Float {
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).toFloat()
        val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).toFloat()
        val curW = (minW + maxW) / 2f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = BundleCompat.getParcelableArrayList(
                options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java,
            )
            if (!sizes.isNullOrEmpty() && curW > 0f) {
                val best = sizes.minByOrNull { abs(it.width - curW) }
                if (best != null && best.height > 0f) return best.height
            }
        }
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).toFloat()
        return if (maxH > 0f) {
            maxH
        } else {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).toFloat()
        }
    }

    /** 逐格填充当月日历：日期数字（9dp 顶对齐）、今天高亮、到期数圆标（数字下方）、点击定位。 */
    private fun fillCalendar(
        context: Context,
        views: RemoteViews,
        dark: Boolean,
        palette: WidgetPalette,
        bodyH: Float,
    ) {
        val snapshot = WidgetData.loadCalendar(context)
        val today = LocalDate.now()
        val month = YearMonth.from(today)
        val leading = month.atDay(1).dayOfWeek.value % 7 // 周日起始：周一=1...周日=0
        // 按当月实际周数隐藏多余周行（4/5/6 行），剩余行 weight=1 自动均分
        val weeksUsed = (leading + month.lengthOfMonth() + 6) / 7
        for (w in 1..6) {
            val rowId = when (w) {
                1 -> R.id.widget_cal_w1
                2 -> R.id.widget_cal_w2
                3 -> R.id.widget_cal_w3
                4 -> R.id.widget_cal_w4
                5 -> R.id.widget_cal_w5
                else -> R.id.widget_cal_w6
            }
            views.setViewVisibility(
                rowId,
                if (w <= weeksUsed) android.view.View.VISIBLE else android.view.View.GONE,
            )
        }
        val rootIds = CAL_ROOT_IDS
        val dayIds = CAL_DAY_IDS
        val badgeIds = CAL_BADGE_IDS

        for (i in 0 until 42) {
            val cellRoot = rootIds[i]
            val dayView = dayIds[i]
            val badgeView = badgeIds[i]
            // 日历格日期数字 / 角标数字按倍率缩放（基准 9dp / 5dp）；角标高度按行数/倍率自适应并硬封顶
            WidgetFont.applyCalendarCell(views, dayView, badgeView, weeksUsed, bodyH)
            val dayNum = i - leading + 1
            if (dayNum < 1 || dayNum > month.lengthOfMonth()) {
                views.setTextViewText(dayView, "")
                views.setViewVisibility(badgeView, android.view.View.GONE)
                views.setInt(cellRoot, "setBackgroundResource", 0)
                views.setOnClickPendingIntent(cellRoot, blankClick(context, i))
                continue
            }
            val date = month.atDay(dayNum)
            val isToday = date == today
            views.setTextViewText(dayView, dayNum.toString())
            views.setTextColor(dayView, if (isToday) palette.accent else palette.title)
            views.setInt(
                cellRoot, "setBackgroundResource",
                if (isToday) {
                    if (dark) R.drawable.widget_cell_today_dark else R.drawable.widget_cell_today
                } else 0,
            )
            val day = snapshot.days[date.toString()]
            if (day != null && day.count > 0) {
                // 数字圆角方块：高度由 WidgetFont 设好，位置由竖直 LinearLayout 自然排在日期下方，这里只补数量与颜色
                views.setViewVisibility(badgeView, android.view.View.VISIBLE)
                views.setTextViewText(badgeView, if (day.count >= 5) "5+" else day.count.toString())
                views.setInt(badgeView, "setBackgroundResource", badgeRes(day.status, dark))
            } else {
                views.setViewVisibility(badgeView, android.view.View.GONE)
            }
            // 有到期物品的格子可点：定位该物品；纯展示格给一个空白点击（占位，不跳应用）
            val clickId = day?.firstItemId
            if (clickId != null) {
                views.setOnClickPendingIntent(cellRoot, locatePendingIntent(context, clickId, i))
            } else {
                views.setOnClickPendingIntent(cellRoot, blankClick(context, i))
            }
        }
    }

    /** 状态 → 数字角标 drawable（圆角 2dp 方块，浅/深两套，见 drawable/widget_badge_*）。 */
    private fun badgeRes(status: ExpiryStatus, dark: Boolean): Int = when (status) {
        ExpiryStatus.expired ->
            if (dark) R.drawable.widget_badge_expired_dark else R.drawable.widget_badge_expired
        ExpiryStatus.soon ->
            if (dark) R.drawable.widget_badge_soon_dark else R.drawable.widget_badge_soon
        ExpiryStatus.month ->
            if (dark) R.drawable.widget_badge_month_dark else R.drawable.widget_badge_month
        else ->
            if (dark) R.drawable.widget_badge_normal_dark else R.drawable.widget_badge_normal
    }

    /** 点头部/列表行：进应用主页；行由 fillInIntent 带物品 id 定位。 */
    private fun mainPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 7004,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )

    /** 点日历格：进应用并定位该物品（格是静态 view，用独立 PendingIntent 带 id）。 */
    private fun locatePendingIntent(context: Context, itemId: String, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context, 7100 + requestCode,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_ITEM_ID, itemId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** 空格/无物品格：给一个不跳页的 PendingIntent 占位（RemoteViews 无「清除点击」API）。 */
    private fun blankClick(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context, 7300 + requestCode,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun addPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 7005,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_ADD, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun cameraPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 7006,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_CAMERA, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** 点模式切换钮：发广播给本 Provider 翻转全局显示模式（request code 独立）。 */
    private fun toggleDateModePendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 7007,
            Intent(context, ExpiryWidgetCalendar::class.java)
                .setAction(ACTION_TOGGLE_DATE_MODE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val ACTION_REFRESH = "com.jimmy.expiryreminder.action.CALENDAR_WIDGET_REFRESH"

        /** 切换钮广播：翻转左侧列表「倒计时↔到期日期」显示模式（全局）。 */
        const val ACTION_TOGGLE_DATE_MODE =
            "com.jimmy.expiryreminder.action.CALENDAR_TOGGLE_DATE_MODE"

        /** 星期中文（DayOfWeek 周一=1 … 周日=7） */
        private val WEEKDAY_CN = arrayOf("", "一", "二", "三", "四", "五", "六", "日")

        // 42 格的 view id 表（与 widget_calendar.xml 的 widget_cal_cN/dN/bN 一一对应）
        private val CAL_ROOT_IDS = intArrayOf(
            R.id.widget_cal_c1, R.id.widget_cal_c2, R.id.widget_cal_c3, R.id.widget_cal_c4, R.id.widget_cal_c5, R.id.widget_cal_c6, R.id.widget_cal_c7, R.id.widget_cal_c8, R.id.widget_cal_c9, R.id.widget_cal_c10, R.id.widget_cal_c11, R.id.widget_cal_c12, R.id.widget_cal_c13, R.id.widget_cal_c14, R.id.widget_cal_c15, R.id.widget_cal_c16, R.id.widget_cal_c17, R.id.widget_cal_c18, R.id.widget_cal_c19, R.id.widget_cal_c20, R.id.widget_cal_c21, R.id.widget_cal_c22, R.id.widget_cal_c23, R.id.widget_cal_c24, R.id.widget_cal_c25, R.id.widget_cal_c26, R.id.widget_cal_c27, R.id.widget_cal_c28, R.id.widget_cal_c29, R.id.widget_cal_c30, R.id.widget_cal_c31, R.id.widget_cal_c32, R.id.widget_cal_c33, R.id.widget_cal_c34, R.id.widget_cal_c35, R.id.widget_cal_c36, R.id.widget_cal_c37, R.id.widget_cal_c38, R.id.widget_cal_c39, R.id.widget_cal_c40, R.id.widget_cal_c41, R.id.widget_cal_c42,
        )
        private val CAL_DAY_IDS = intArrayOf(
            R.id.widget_cal_d1, R.id.widget_cal_d2, R.id.widget_cal_d3, R.id.widget_cal_d4, R.id.widget_cal_d5, R.id.widget_cal_d6, R.id.widget_cal_d7, R.id.widget_cal_d8, R.id.widget_cal_d9, R.id.widget_cal_d10, R.id.widget_cal_d11, R.id.widget_cal_d12, R.id.widget_cal_d13, R.id.widget_cal_d14, R.id.widget_cal_d15, R.id.widget_cal_d16, R.id.widget_cal_d17, R.id.widget_cal_d18, R.id.widget_cal_d19, R.id.widget_cal_d20, R.id.widget_cal_d21, R.id.widget_cal_d22, R.id.widget_cal_d23, R.id.widget_cal_d24, R.id.widget_cal_d25, R.id.widget_cal_d26, R.id.widget_cal_d27, R.id.widget_cal_d28, R.id.widget_cal_d29, R.id.widget_cal_d30, R.id.widget_cal_d31, R.id.widget_cal_d32, R.id.widget_cal_d33, R.id.widget_cal_d34, R.id.widget_cal_d35, R.id.widget_cal_d36, R.id.widget_cal_d37, R.id.widget_cal_d38, R.id.widget_cal_d39, R.id.widget_cal_d40, R.id.widget_cal_d41, R.id.widget_cal_d42,
        )
        private val CAL_BADGE_IDS = intArrayOf(
            R.id.widget_cal_b1, R.id.widget_cal_b2, R.id.widget_cal_b3, R.id.widget_cal_b4, R.id.widget_cal_b5, R.id.widget_cal_b6, R.id.widget_cal_b7, R.id.widget_cal_b8, R.id.widget_cal_b9, R.id.widget_cal_b10, R.id.widget_cal_b11, R.id.widget_cal_b12, R.id.widget_cal_b13, R.id.widget_cal_b14, R.id.widget_cal_b15, R.id.widget_cal_b16, R.id.widget_cal_b17, R.id.widget_cal_b18, R.id.widget_cal_b19, R.id.widget_cal_b20, R.id.widget_cal_b21, R.id.widget_cal_b22, R.id.widget_cal_b23, R.id.widget_cal_b24, R.id.widget_cal_b25, R.id.widget_cal_b26, R.id.widget_cal_b27, R.id.widget_cal_b28, R.id.widget_cal_b29, R.id.widget_cal_b30, R.id.widget_cal_b31, R.id.widget_cal_b32, R.id.widget_cal_b33, R.id.widget_cal_b34, R.id.widget_cal_b35, R.id.widget_cal_b36, R.id.widget_cal_b37, R.id.widget_cal_b38, R.id.widget_cal_b39, R.id.widget_cal_b40, R.id.widget_cal_b41, R.id.widget_cal_b42,
        )

        fun refreshAll(context: Context) {
            // 与列表类同一套隔离：跨天兜底调用点（Receiver 同步段 / onStart / onCreate）
            // 不能被一次 Binder 异常打断，否则日历头部日期与今天高亮停在昨天。
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, ExpiryWidgetCalendar::class.java))
                if (ids.isEmpty()) return@runCatching
                context.sendBroadcast(
                    Intent(context, ExpiryWidgetCalendar::class.java)
                        .setAction(ACTION_REFRESH)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
                )
            }.onFailure { android.util.Log.w("CalWidget", "calendar refresh failed", it) }
        }

        /**
         * 直接推送整卡视图（不走广播）：列表 Factory.onDataSetChanged 时调用。
         * 2026-11-29 教训：广播→updateOne→updateAppWidget 这条链在 ColorOS 上
         * 会「列表刷了（走 notifyAppWidgetViewDataChanged 异步重绑）、静态格不刷
         * （走 updateAppWidget）」——而列表重绑是实测可用的路径，所以圆标改由
         * Factory 在重绑数据时顺手直接推一遍，与列表永远同源刷新。
         */
        /** 返回是否直推成功：Factory 仅在成功后记录签名，失败时下次重绑会重试（防偶发停在旧日期/旧字号）。 */
        internal fun pushViews(context: Context, id: Int): Boolean = runCatching {
            AppWidgetManager.getInstance(context)
                .updateAppWidget(id, ExpiryWidgetCalendar().buildViews(context, id))
            true
        }.onFailure { android.util.Log.w("CalWidget", "pushViews id=$id failed", it) }
            .getOrDefault(false)
    }
}

/** 日历组件的左侧今日列表数据服务：单集合、单 URI、单工厂（勿加模式分流）。 */
class CalendarWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(
            applicationContext,
            intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID,
            ),
        )

    private class Factory(
        private val context: Context,
        private val appWidgetId: Int,
    ) : RemoteViewsService.RemoteViewsFactory {

        private var rows: List<WidgetItem> = emptyList()
        private var lastDaysSig: String? = null
        /** 当前显示模式：false = 剩余倒计时（默认），true = 到期具体日期。 */
        private var showDate = false

        override fun onCreate() = Unit

        override fun onDataSetChanged() {
            val snapshot = WidgetData.loadCalendar(context)
            rows = snapshot.rows
            showDate = WidgetPrefs.calendarShowDate(context)
            val dark = WidgetTheme.isDark(context)
            // 列表重绑是实测可用的刷新路径（见 pushViews 注释）：这里顺手把右侧
            // 静态日历格直接推一遍，圆标与列表同源刷新。签名含今天日期、显示模式
            // 与深浅色：跨天后即使数据未变，重绑时签名也会变并触发一次直推——
            // ColorOS 上广播→updateAppWidget 静态格不刷，头部日期/今天高亮全靠这条；
            // 切模式/切主题后同理（2026-11-30 教训：签名不含主题时切深浅色静态格不刷）。
            // days 是 HashMap：按 key 排序后再拼签名，避免迭代顺序抖动造成无谓的整卡
            // 直推（也避免不同实例因顺序不同而对同一份数据得出不同签名）。
            // 倍率进签名：设置里改字号后，列表重绑时直推整卡刷新头部/日历格静态字号
            val sig = LocalDate.now().toString() + "|" + showDate.toString() + "|" + dark +
                "|" + WidgetFont.signature() + "|" +
                snapshot.days.entries.sortedBy { it.key }
                    .joinToString(",") { "${it.key}:${it.value.count}:${it.value.status}" }
            // 先推成功再记签名：否则 Binder 瞬断/桌面忙碌时签名已更新，后续重绑会跳过，
            // 静态视图（头部日期、今天高亮、「今天是x」、日历格字号）永久停在旧内容。
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && sig != lastDaysSig &&
                ExpiryWidgetCalendar.pushViews(context, appWidgetId)
            ) {
                lastDaysSig = sig
            }
        }

        override fun onDestroy() {
            rows = emptyList()
        }

        override fun getCount(): Int = rows.size

        override fun getViewAt(position: Int): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_item)
            val item = rows.getOrNull(position) ?: return rv
            val palette = WidgetTheme.palette(WidgetTheme.isDark(context))
            rv.setTextViewText(R.id.widget_item_name, item.name)
            rv.setTextColor(R.id.widget_item_name, palette.name)
            // 右侧文字两种模式基准 10dp（保证「12月31日」「已过期N天」完整显示，
            // 放不下时物品名先被 ellipsize 截断）；行内字号统一按设置里的桌面组件倍率缩放
            rv.setTextViewText(
                R.id.widget_item_days,
                if (showDate) item.dateText else item.daysText,
            )
            rv.setTextColor(R.id.widget_item_days, item.statusColor)
            WidgetFont.applyListItem(rv, compact = false)
            rv.setInt(R.id.widget_item_bar, "setColorFilter", item.barColor)
            rv.setInt(R.id.widget_item_root, "setBackgroundResource", item.rowBg)
            rv.setOnClickFillInIntent(
                R.id.widget_item_root,
                Intent().putExtra(MainActivity.EXTRA_OPEN_ITEM_ID, item.id),
            )
            return rv
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount(): Int = 1
        override fun getItemId(position: Int): Long =
            rows.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
        override fun hasStableIds(): Boolean = true
    }
}
