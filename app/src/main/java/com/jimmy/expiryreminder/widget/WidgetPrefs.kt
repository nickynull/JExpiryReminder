package com.jimmy.expiryreminder.widget

import android.content.Context
import java.io.File

/**
 * 小组件外观完全跟随应用主题，唯一持久化的是日历组件左侧列表的显示模式。
 * （列表切换方案已废弃：改为单列表混排 + 行内标注 + 头部双计数。）
 */
object WidgetPrefs {

    private const val LEGACY_BG_NAME = "widget_bg.jpg"
    private const val PREFS_NAME = "widget_prefs"
    private const val KEY_CAL_SHOW_DATE = "cal_show_date"

    fun clearLegacyBackground(context: Context) {
        runCatching { File(context.filesDir, LEGACY_BG_NAME).delete() }
    }

    /**
     * 日历组件左侧列表右侧文字显示什么：false = 剩余倒计时（默认，维持历史行为），
     * true = 到期具体日期。全局开关：桌面上的多个日历组件实例一起切换。
     */
    fun calendarShowDate(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CAL_SHOW_DATE, false)

    /** 翻转显示模式，返回翻转后的值。 */
    fun toggleCalendarShowDate(context: Context): Boolean {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = !sp.getBoolean(KEY_CAL_SHOW_DATE, false)
        sp.edit().putBoolean(KEY_CAL_SHOW_DATE, next).apply()
        return next
    }
}
