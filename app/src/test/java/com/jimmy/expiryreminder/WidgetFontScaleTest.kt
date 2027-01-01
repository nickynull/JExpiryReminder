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
    fun `角标顶部偏移随日期字号同步下移且间隙紧凑`() {
        // 1dp 上边距 + 9dp×倍率日期字号：100% 10dp、150% 14.5dp，字体 descent 自带留白
        assertEquals(10f, WidgetFont.badgeTopFor(1f), 0.0001f)
        assertEquals(11.8f, WidgetFont.badgeTopFor(1.2f), 0.0001f)
        assertEquals(14.5f, WidgetFont.badgeTopFor(1.5f), 0.0001f)
        assertEquals(8.2f, WidgetFont.badgeTopFor(0.8f), 0.0001f)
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
    fun `角标高度按行数与倍率自适应且受最大高度硬封顶`() {
        // 基准取真机两格高卡片最紧凑日历体 120dp：4/5 行月锁 10dp，6 行月按剩余格高收窄不裁切
        assertEquals(10f, WidgetFont.badgeHeightFor(1f, 4), 0.0001f)
        assertEquals(10f, WidgetFont.badgeHeightFor(1f, 5), 0.0001f)
        assertEquals(120f / 7 - 10f, WidgetFont.badgeHeightFor(1f, 6), 0.0001f)
        for (weeks in 4..6) {
            org.junit.Assert.assertTrue(
                "weeks=$weeks", WidgetFont.badgeHeightFor(1.5f, weeks) <= 12f + 1e-4f,
            )
        }
        // 放大/缩小时均随剩余格高收窄（6 行月 1.2 倍 5.34dp、1.5 倍 2.64dp、0.8 倍 8.94dp）
        assertEquals(120f / 7 - 11.8f, WidgetFont.badgeHeightFor(1.2f, 6), 0.0001f)
        assertEquals(120f / 7 - 14.5f, WidgetFont.badgeHeightFor(1.5f, 6), 0.0001f)
        assertEquals(120f / 7 - 8.2f, WidgetFont.badgeHeightFor(0.8f, 6), 0.0001f)
        // 不变量：top + height 不超过两格高卡片的当月行高（角标完整不被 FrameLayout 裁切）
        for (scale in floatArrayOf(0.8f, 1f, 1.2f, 1.5f)) {
            for (weeks in 4..6) {
                val rowH = 120f / (weeks + 1)
                org.junit.Assert.assertTrue(
                    "scale=$scale weeks=$weeks",
                    WidgetFont.badgeTopFor(scale) + WidgetFont.badgeHeightFor(scale, weeks) <= rowH + 1e-4f,
                )
            }
        }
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
