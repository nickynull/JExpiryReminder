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
    fun `角标偏移随数字字号增量下移且缩小时不下移`() {
        // 100% 精确还原 XML 的 11dp，放大时随 9dp 数字同步下移，缩小时不下移（避免压数字但也不缩小）
        assertEquals(11f, WidgetFont.badgeTopFor(1f), 0.0001f)
        assertEquals(15.5f, WidgetFont.badgeTopFor(1.5f), 0.0001f)
        assertEquals(11f, WidgetFont.badgeTopFor(0.8f), 0.0001f)
    }

    @Test
    fun `角标方块高度放大时增大缩小时保持基准`() {
        // 基准 8dp：100% 原样，放大按布局倍率增大（1.5→12dp），缩小时不下探到 8dp 以下
        assertEquals(8f, WidgetFont.badgeHeightFor(1f), 0.0001f)
        assertEquals(12f, WidgetFont.badgeHeightFor(1.5f), 0.0001f)
        assertEquals(8f, WidgetFont.badgeHeightFor(0.8f), 0.0001f)
    }

    @Test
    fun `列表行间隔增量放大时增加且缩小时为零`() {
        // 基准 6dp：100% 增量为 0（保持固有 divider），1.5 倍多 3dp，缩小增量仍为 0
        assertEquals(0f, WidgetFont.dividerExtraDp(1f), 0.0001f)
        assertEquals(3f, WidgetFont.dividerExtraDp(1.5f), 0.0001f)
        assertEquals(0f, WidgetFont.dividerExtraDp(0.8f), 0.0001f)
    }
}
