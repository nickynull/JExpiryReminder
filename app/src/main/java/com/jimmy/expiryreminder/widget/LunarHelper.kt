package com.jimmy.expiryreminder.widget

import com.nlf.calendar.Lunar
import com.nlf.calendar.Solar
import java.time.LocalDate

/**
 * 日历小组件的农历/节日封装（全离线）。
 *
 * 数据来源：
 * - 农历、节气、传统节日：lunar-java 算法表；
 * - 固定公历节日与周次节日（母亲节/父亲节/感恩节）：Solar.getFestivals()（含 WEEK_FESTIVAL 表）。
 *
 * 2026-11-29 用户定稿：不显示也不使用法定节假日/调休信息，
 * HolidayUtil、休班角标与 2027 年补录数据一并移除（无需每年跟新数据）。
 */
object LunarHelper {

    /** 一次查询的完整结果：给头部用。 */
    data class DayInfo(
        /** 「11月29日」。 */
        val dateText: String,
        /** 「十月廿五」，恒显；有节日时此行仍保留。 */
        val lunarText: String,
        /** 节日/节气名（传统 > 公历/周次 > 节气），无则 null。 */
        val festival: String?,
    )

    /** 某天的完整信息。 */
    fun dayInfo(date: LocalDate): DayInfo {
        val solar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth)
        val lunar = Lunar.fromDate(java.util.Date.from(
            date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant(),
        ))
        return DayInfo(
            dateText = "${date.monthValue}月${date.dayOfMonth}日",
            // 农历年份恒显：干支+生肖，如「丙午马年十月廿一」（2026-11-29 用户定稿「两者都要」）
            lunarText = lunar.yearInGanZhi + lunar.yearShengXiao + "年" +
                lunar.monthInChinese + "月" + lunar.dayInChinese,
            festival = pickFestival(solar, lunar),
        )
    }

    /**
     * 节日优先级：农历/传统节日 > 固定公历/周次节日 > 节气。
     * 只取一个名字；getOtherFestivals() 的纪念日杂项不引入。
     */
    private fun pickFestival(solar: Solar, lunar: Lunar): String? {
        val lunarFestivals = lunar.festivals
        if (lunarFestivals.isNotEmpty()) return lunarFestivals[0]
        val solarFestivals = solar.festivals
        if (solarFestivals.isNotEmpty()) return solarFestivals[0]
        val jieQi = lunar.jieQi
        if (jieQi.isNotBlank()) return jieQi
        return null
    }
}
