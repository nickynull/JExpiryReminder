package com.jimmy.expiryreminder

import com.jimmy.expiryreminder.core.SettingsStore
import com.jimmy.expiryreminder.widget.WidgetFont
import org.junit.Assert.assertEquals
import org.junit.Test

/** 桌面组件字体倍率：默认值、越界钳制与基准字号缩放。 */
class WidgetFontScaleTest {

    @Test
    fun `默认倍率为 100 百分比`() {
        assertEquals(1.0f, SettingsStore.WIDGET_FONT_SCALE_DEFAULT)
    }

    @Test
    fun `越界倍率被钳到范围内`() {
        assertEquals(SettingsStore.WIDGET_FONT_SCALE_MIN, SettingsStore.clampWidgetFontScale(0.1f))
        assertEquals(SettingsStore.WIDGET_FONT_SCALE_MAX, SettingsStore.clampWidgetFontScale(9f))
        assertEquals(1.15f, SettingsStore.clampWidgetFontScale(1.15f))
    }

    @Test
    fun `基准字号按当前倍率线性缩放`() {
        // 默认单例倍率即 1.0，dp() 应原样返回基准值
        assertEquals(16f, WidgetFont.dp(16f), 0.0001f)
        assertEquals(10f, WidgetFont.dp(10f), 0.0001f)
    }

    @Test
    fun `布局倍率只放大不缩小`() {
        // 缩小时布局保持基准尺寸，放大时跟随字体倍率等比放大
        assertEquals(1f, WidgetFont.layoutScaleFor(0.8f))
        assertEquals(1f, WidgetFont.layoutScaleFor(1f))
        assertEquals(1.15f, WidgetFont.layoutScaleFor(1.15f))
        assertEquals(1.5f, WidgetFont.layoutScaleFor(1.5f))
    }

    @Test
    fun `布局尺寸按布局倍率而非真实倍率缩放`() {
        // 默认单例倍率 1.0，布局尺寸应原样返回基准值
        assertEquals(24f, WidgetFont.layoutDp(24f), 0.0001f)
        assertEquals(8f, WidgetFont.layoutDp(8f), 0.0001f)
    }

    @Test
    fun `日期区高度随日期字号同步增长且含字形盒`() {
        // 9dp×倍率×1.25（含 ascent+descent 字形盒，覆盖红米 MiSans 字脚不溢出）：
        // 100% 11.25dp、138% 15.525dp、150% 16.875dp；
        // 与 applyCalendarCell 写入的日期高度严格同源，不依赖不同 ROM 的 wrap_content 行高
        assertEquals(11.25f, WidgetFont.dayAreaFor(1f), 0.0001f)
        assertEquals(13.5f, WidgetFont.dayAreaFor(1.2f), 0.0001f)
        assertEquals(16.875f, WidgetFont.dayAreaFor(1.5f), 0.0001f)
        assertEquals(9f, WidgetFont.dayAreaFor(0.8f), 0.0001f)
    }

    @Test
    fun `角标最大高度随布局倍率放大并封顶 12dp`() {
        // 基准 10dp，只放大不缩小，硬上限 12dp（避免拉高卡片后过高）
        assertEquals(10f, WidgetFont.badgeMaxHeightFor(1f), 0.0001f)
        assertEquals(12f, WidgetFont.badgeMaxHeightFor(1.2f), 0.0001f)
        assertEquals(12f, WidgetFont.badgeMaxHeightFor(1.5f), 0.0001f)
        assertEquals(10f, WidgetFont.badgeMaxHeightFor(0.8f), 0.0001f)
    }

    @Test
    fun `角标高度严格不超行高且受最大高度硬封顶`() {
        // 基准取真机两格高卡片日历体 120dp：4 行月锁 10dp，5 行月 8.25dp，6 行月 5.39dp
        assertEquals(10f, WidgetFont.badgeHeightFor(1f, 4), 0.0001f)
        assertEquals(8.25f, WidgetFont.badgeHeightFor(1f, 5), 0.0001f)
        assertEquals(120f / 7 - 11.75f, WidgetFont.badgeHeightFor(1f, 6), 0.0001f)
        for (weeks in 4..6) {
            org.junit.Assert.assertTrue(
                "weeks=$weeks", WidgetFont.badgeHeightFor(1.5f, weeks) <= 12f + 1e-4f,
            )
        }
        // 空间不足时只托底 4dp 并由字号同步缩小，绝不硬托底把角标挤到下一行数字上
        assertEquals(4f, WidgetFont.badgeHeightFor(1.2f, 6), 0.0001f)
        assertEquals(4f, WidgetFont.badgeHeightFor(1.5f, 6), 0.0001f)
        assertEquals(120f / 7 - 9.5f, WidgetFont.badgeHeightFor(0.8f, 6), 0.0001f)
        // 不变量：角标高度恒等于 max(4dp, min(上限, 行高 − 日期高度 − 0.5dp 行底余量))
        for (scale in floatArrayOf(0.8f, 1f, 1.2f, 1.38f, 1.5f)) {
            for (weeks in 4..6) {
                val avail = 120f / (weeks + 1) - WidgetFont.dayAreaFor(scale) - 0.5f
                val expected = maxOf(4f, minOf(WidgetFont.badgeMaxHeightFor(scale), avail))
                assertEquals(
                    "scale=$scale weeks=$weeks",
                    expected, WidgetFont.badgeHeightFor(scale, weeks), 0.0001f,
                )
            }
        }
    }

    @Test
    fun `日历体高度按组件实际高度推算，拉高后角标涨到上限`() {
        // 100% 倍率两格高卡片 173dp → 120dp，不加 options 补偿（实测上报准确）
        assertEquals(120f, WidgetFont.calendarBodyHeightFor(173f, 1f), 0.0001f)
        // 极小 options 值钳到下限，避免负行高
        assertEquals(60f, WidgetFont.calendarBodyHeightFor(50f, 1f), 0.0001f)
        // 100% 6 行月：行高 120/7=17.14dp，扣日期区 11.25dp 与 0.5dp 余量后角标 5.39dp
        assertEquals(120f / 7 - 11.75f, WidgetFont.badgeHeightFor(1f, 6, 120f), 0.0001f)
        // 138% 倍率两格高紧凑时，角标托底 4dp、字号同步缩到 2.5dp 防裁（需拉高卡片）
        val compactBody = WidgetFont.calendarBodyHeightFor(173f, 1.38f)
        assertEquals(106.7f, compactBody, 0.0001f)
        assertEquals(4f, WidgetFont.badgeHeightFor(1.38f, 6, compactBody), 0.0001f)
        assertEquals(2.5f, (4f - 1f) / 1.2f, 0.0001f)
        // 拉高到 300dp 后：日历体 233.7dp，6 行月角标达到 12dp 上限，完整容纳 6.9dp 字号
        val tallBody = WidgetFont.calendarBodyHeightFor(300f, 1.38f)
        assertEquals(233.7f, tallBody, 0.0001f)
        assertEquals(12f, WidgetFont.badgeHeightFor(1.38f, 6, tallBody), 0.0001f)
        org.junit.Assert.assertTrue(
            12f >= WidgetFont.badgeTextSizeFor(1.38f),
        )
    }

    @Test
    fun `角标数字字号按真实倍率缩放`() {
        assertEquals(5f, WidgetFont.badgeTextSizeFor(1f), 0.0001f)
        assertEquals(6f, WidgetFont.badgeTextSizeFor(1.2f), 0.0001f)
        assertEquals(7.5f, WidgetFont.badgeTextSizeFor(1.5f), 0.0001f)
        assertEquals(4f, WidgetFont.badgeTextSizeFor(0.8f), 0.0001f)
    }

    @Test
    fun `列表行间隔增量放大时增加且缩小时为零`() {
        // 基准 6dp：100% 增量为 0（保持固有 divider），1.5 倍多 3dp，缩小增量仍为 0
        assertEquals(0f, WidgetFont.dividerExtraDp(1f), 0.0001f)
        assertEquals(3f, WidgetFont.dividerExtraDp(1.5f), 0.0001f)
        assertEquals(0f, WidgetFont.dividerExtraDp(0.8f), 0.0001f)
    }
}
