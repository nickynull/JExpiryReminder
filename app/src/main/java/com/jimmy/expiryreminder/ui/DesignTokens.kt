package com.jimmy.expiryreminder.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jimmy.expiryreminder.core.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
@Composable
internal fun Modifier.frostedPanel(
    shape: Shape = RoundedCornerShape(18.dp),
    elevation: Dp = 16.dp,
    fill: Color = MaterialTheme.colorScheme.surface,
    fillAlpha: Float = 0.95f,
    borderColor: Color? = null,
    borderWidth: Dp = 1.2.dp,
): Modifier {
    val outline = MaterialTheme.colorScheme.outlineVariant
    // 传了 borderColor 就整圈单色（多选态的警示红），否则用上亮下暗的立体渐变。
    // 中段和底部都压得很深：容器全透之后，这条灰线是区分按钮边界的唯一依靠。
    val edge: Brush = borderColor?.let { color ->
        Brush.verticalGradient(
            0f to color.copy(alpha = 0.55f),
            1f to color,
        )
    } ?: Brush.verticalGradient(
        // 上边界也必须是能看见的细线：之前这里用纯白高光，落在浅色背景上等于没有边界，
        // 按钮顶部完全糊在页面里（用户反馈「按钮上边界无法辨认」）。
        // 整圈都用 outlineVariant，只靠深浅做立体：上浅 → 中深 → 底最深。
        0f to outline.copy(alpha = 0.72f),
        0.45f to outline.copy(alpha = 0.90f),
        1f to outline.copy(alpha = 1f),
    )
    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color(0x1C000000),
            // 主阴影略收、方向明确：面板浮起来的同时底缘不会糊成一片灰
            spotColor = Color(0x3D000000),
        )
        .background(fill.copy(alpha = fillAlpha), shape)
        .border(borderWidth, edge, shape)
        .clip(shape)
}

/**
 * 统一开关样式（自绘，不直接用 Material3 的 Switch）。
 *
 * 不用原生 Switch 的两个原因：
 * 1. 关闭态默认 thumb = outline、track = surfaceContainerHighest，而本项目这两个中性色
 *    几乎同色（#E1E6ED / #E3E6EA），圆点会整个融进轨道、看起来只剩一个灰胶囊；
 * 2. 原生 thumb 尺寸随状态变化（选中 24dp / 未选中 16dp），拨动时圆点会「变大变小」，
 *    这里固定 24dp，两态视觉完全一致。
 *
 * 尺寸沿用 M3 的比例：轨道 52×32dp、圆点直径 24dp、圆点四周留 4dp。
 */
@Composable
internal fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val trackWidth = 52.dp
    val trackHeight = 32.dp
    val thumbSize = 24.dp
    // 圆点在轨道内的上下留白，也是左右两端的起始留白
    val thumbPadding = 4.dp
    val animatedOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - thumbSize - thumbPadding else thumbPadding,
        animationSpec = tween(durationMillis = 180),
        label = "switchThumbOffset",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = tween(durationMillis = 180),
        label = "switchTrackColor",
    )

    Box(
        modifier
            .size(trackWidth, trackHeight)
            .clip(CircleShape)
            .background(if (enabled) trackColor else trackColor.copy(alpha = 0.5f))
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = animatedOffset)
                .size(thumbSize)
                // 一点阴影，让白点在浅灰轨道上更「实」
                .shadow(elevation = 1.dp, shape = CircleShape, clip = false)
                .background(Color.White.copy(alpha = if (enabled) 1f else 0.6f), CircleShape),
        )
    }
}


@Composable
internal fun Modifier.contentCard(shape: Shape = RoundedCornerShape(18.dp)): Modifier =
    shadow(
        elevation = 6.dp,
        shape = shape,
        clip = false,
        ambientColor = Color(0x0D000000),
        spotColor = Color(0x1A000000),
    )
        .background(MaterialTheme.colorScheme.surface, shape)
        .clip(shape)

/**
 * 操作按钮磨砂底：与导航选择类一样走白色 [frostedPanel]（2026-11-30 用户终案，品牌琥珀底方案已废）。
 * 只给「操作按钮」用（保存/确定/拍照/新增/添加/识别等），保留 [frostedPill] 作为主操作的加重阴影版。
 * elevation 默认 16dp 与全站磨砂一致；文字/图标按原样用主色或 onSurface（见各调用点）。
 */
@Composable
internal fun Modifier.frostedButton(
    shape: Shape = RoundedCornerShape(18.dp),
    elevation: Dp = 16.dp,
    borderColor: Color? = null,
): Modifier = frostedPanel(
    shape = shape,
    elevation = elevation,
    borderColor = borderColor,
)

/**
 * 主操作磨砂胶囊：[frostedButton] 的加重阴影版（elevation 20dp），编辑页保存栏同款。
 */
@Composable
internal fun Modifier.frostedPill(shape: Shape): Modifier =
    this.frostedPanel(
        shape = shape,
        elevation = 20.dp,
    )

/**
 * 全站页面级标题统一样式：titleLarge（22sp）+ Bold。
 *
 * 2026-11-30 定案：主页 / 归档 / 设置 / 分类管理 / 空间管理 / 跨设备传输 /
 * 新增编辑物品 / 选择照片 八处共用，避免主页/归档用 headlineMedium（28sp）
 * 与其余页面字号不一致。TopAppBar 的 title slot 同样显式套用它。
 */
internal val PageTitleStyle: TextStyle
    @Composable get() = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)

/**
 * 全站分组标题：主色 labelLarge Bold + 细分割线，把长页面切成段。
 * 设置页 / 编辑页 / 传输页共用，之前三种写法并存。
 */
@Composable
internal fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(10.dp))
        HorizontalDivider(
            Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// 触感反馈
// ---------------------------------------------------------------------------

/**
 * 「一档一下」的分段轻触反馈：主页搜索胶囊左/右滑切分类时每换一格发一次。
 *
 * API 34+ 交给系统：[HapticFeedbackType.SegmentTick]，OEM 针对自家马达调过手感，最稳。
 *
 * 更低版本不能依赖 HapticFeedbackType 的回落：Compose 会把 SegmentTick 降级成 CLOCK_TICK，
 * 而不少 ROM 压根没实现这个常量——同一份代码在一加 15T 上震得很好，在红米 K30 Pro 变焦版
 * （API 31）上一点反应都没有。所以这里直接走 Vibrator 单次 12ms：短到只是「轻点一下」，
 * 有振幅控制的马达再压到 70/255，各机型观感一致。VIBRATE 是普通权限，Manifest 已声明。
 *
 * 返回的函数可以直接在手势循环里连调，同一帧多次会被系统合并成一次振动，不会叠成噪音。
 */

/**
 * 浮动圆钮：主页搜索栏「新增」同款磨砂圆钮（磨砂底 + 柔影 + 立体描边 + 圆形裁切）。
 * 无禁用态——主操作需给出错误反馈时由调用方在框外放 inline 红字，而不是灰掉按钮。
 */
@Composable
internal fun FrostedCircleButton(
    size: Dp,
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .semantics { contentDescription = description }
            .frostedButton(shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

