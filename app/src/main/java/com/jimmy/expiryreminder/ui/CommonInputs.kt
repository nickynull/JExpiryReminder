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
/**
 * 全站统一的描边输入框：10dp 圆角 + 12dp 内边距（无浮空标签，标签在框外）。
 *
 * 首页搜索、编辑页各字段、分类管理页新增/改名都用它，尺寸天然一致：
 * [fixedHeight] 非空时按单行处理（48dp 是主用法），为空时按多行自增高度；
 * [showClear] 打开且内容非空时右侧出现小圆叉，一键清空；
 * [isError] 打开时描边转红（错误文案由调用方放在框外）；
 * [keyboardType] 决定弹出哪种输入法键盘——纯数字字段传 [KeyboardType.Number]（默认仍是文本键盘，
 * 不影响不传该参数的调用方）。
 */
@Composable
internal fun InputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    fixedHeight: Dp? = null,
    focusRequester: FocusRequester? = null,
    leading: (@Composable () -> Unit)? = null,
    showClear: Boolean = false,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailing: (@Composable () -> Unit)? = null,
) {
    InputBoxShell(
        isEmpty = value.isEmpty(),
        onClear = { onValueChange("") },
        placeholder = placeholder,
        modifier = modifier,
        fixedHeight = fixedHeight,
        leading = leading,
        showClear = showClear,
        isError = isError,
        trailing = trailing,
    ) { textModifier ->
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = fieldTextStyle(),
            cursorBrush = cursorBrush(),
            singleLine = fixedHeight != null,
            minLines = if (fixedHeight != null) 1 else minLines,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = textModifier.then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
            ),
        )
    }
}

/**
 * [TextFieldValue] 版：改名弹窗要「预填原名并全选」，[String] 版带不了选区，
 * 只能走这版（否则重新输入会接在旧名字后面）。
 */
@Composable
internal fun InputBox(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    fixedHeight: Dp? = null,
    focusRequester: FocusRequester? = null,
    leading: (@Composable () -> Unit)? = null,
    showClear: Boolean = false,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailing: (@Composable () -> Unit)? = null,
) {
    InputBoxShell(
        isEmpty = value.text.isEmpty(),
        onClear = { onValueChange(TextFieldValue("")) },
        placeholder = placeholder,
        modifier = modifier,
        fixedHeight = fixedHeight,
        leading = leading,
        showClear = showClear,
        isError = isError,
        trailing = trailing,
    ) { textModifier ->
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = fieldTextStyle(),
            cursorBrush = cursorBrush(),
            singleLine = fixedHeight != null,
            minLines = if (fixedHeight != null) 1 else minLines,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = textModifier.then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
            ),
        )
    }
}

@Composable
private fun fieldTextStyle() = MaterialTheme.typography.bodyMedium.copy(
    color = MaterialTheme.colorScheme.onSurface,
)

@Composable
private fun cursorBrush() = SolidColor(MaterialTheme.colorScheme.primary)

/** 输入框的「壳」：描边、内边距、占位符、清空按钮；中间真正的文本框由调用方塞进来。 */
@Composable
private fun InputBoxShell(
    isEmpty: Boolean,
    onClear: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    fixedHeight: Dp? = null,
    leading: (@Composable () -> Unit)? = null,
    showClear: Boolean = false,
    isError: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    field: @Composable (Modifier) -> Unit,
) {
    val singleLine = fixedHeight != null
    val withClear = showClear && !isEmpty
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (fixedHeight != null) Modifier.height(fixedHeight) else Modifier)
                .padding(
                    start = if (leading != null) 10.dp else 12.dp,
                    // 有清空按钮时右侧留白交给按钮自己，避免 X 贴边
                    end = if (withClear || trailing != null) 4.dp else 12.dp,
                )
                .then(if (singleLine) Modifier else Modifier.padding(vertical = 12.dp)),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
        ) {
            leading?.let {
                it()
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier.weight(1f),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (isEmpty) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                field(Modifier.fillMaxWidth())
            }
            if (withClear) {
                ClearFieldButton(onClick = onClear)
            }
            trailing?.let {
                if (!withClear) Spacer(Modifier.width(4.dp))
                it()
            }
        }
    }
}

/**
 * 全站「浮起面板」底：半透明面板 + 柔投影 + 一条能看清边界的立体描边。
 *
 * 透明度：默认 0.95，按钮背后的内容只剩极淡的轮廓，按钮文字干净可读；
 * 需要承载数字/正文的地方（统计卡）由调用方传更高的 [fillAlpha] 保对比度。
 *
 * 描边为什么用渐变而不是白色亮边：白亮边落在浅色背景上等于没有边界。这里整圈走
 * outlineVariant 灰线（上 0.62 → 中 0.82 → 底 0.95），四边都看得见；靠深浅差异做厚度，
 * 上边略浅、下边最深，面板仍然是「压」在内容上的感觉。再配合 [Modifier.shadow] 起浮。
 *
 * 为什么不直接用 `Surface(color = 半透明, shadowElevation = x)`：
 * M3 的 Surface 会把容器色当作阴影底板一起画，颜色带 alpha 时这块底板就从圆角外
 * 透出一片**白色矩形**（统计卡、分类行、底部控件都中过招）。这里改成
 * `Modifier.shadow` 显式给一组中性阴影色，再单独叠背景层和描边，绕开这个问题。
 *
 * 末尾的 [Modifier.clip] 让水波纹和子内容都收在圆角里，阴影因为 `clip = false` 不被切掉。
 *
 * 阴影强度（2026-11-30 用户反馈「保存按钮难和白色卡片区分」后加重）：
 * elevation 默认 16dp、ambient alpha 11%、spot alpha 24%，比原先 12dp/8%/17% 明显一档；
 * 磨砂按钮常落在同为白色的内容卡上，白底叠白只剩描边+阴影能分界，太淡会融成一片。
 * 全站磨砂按钮（圆钮/下拉/胶囊/主按钮）共用这一处，调这里即可整体生效。
 *
 * 底色（2026-11-30 终案）：fill 默认 surface 纯白。灰白容器色、蓝色淡染、琥珀品牌底三案都被否
 * （「非按钮也被改了」「灰色像禁用」「品牌色是橙黄不是蓝」→ 最后「都改回白色磨砂」）。
 * 全站按钮统一白底磨砂：导航选择类控件直接用本函数，操作按钮（保存/确定/拍照/新增/添加/识别）
 * 走 [frostedButton]/[frostedPill]（同样白底，仅 elevation 20dp 的主按钮阴影更重）。
 * 注意：面板上若放与 fill 同色的子元素会消失，新增面板内子元素时注意。
 */

/** 输入框右侧的「清空」小圆叉：只在有内容时出现，点一下把整段内容清掉。 */
@Composable
private fun ClearFieldButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "清空" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Close,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// 全站内容卡 / 分组标题 / 主按钮胶囊（2026-11-25 以主页风格统一，勿回退）
// ---------------------------------------------------------------------------

/**
 * 全站内容卡：实心白 + 柔影 + 无描边，与主页物品卡同一套浮起语言。
 *
 * 之前三种卡片做法并存：主页/编辑页白卡+柔影、设置页白卡+1dp 描边、传输页
 * surfaceContainerLow 灰卡无装饰；现统一到这里，调用方只选圆角（内容卡一律 18dp）。
 *
 * 注意：只适用于落在「页面底色」上的卡。白色面板内部的嵌套块不要用它
 * （白上叠白只剩阴影一条边），那种场景保留实心主色按钮/Surface。
 */

/**
 * 主页搜索框同款磨砂胶囊输入框：无白底描边框，输入直接嵌在胶囊里。
 * 分类/空间管理页的「新增」行用它 + [FrostedCircleButton]（2026-11-25）。
 * 2026-11-30 起高度与主页底部栏/分类行统一 46dp（原 56dp → 40dp → 46dp），圆角 23dp。
 * [isError] 时文字与占位符转红；inline 错误红字由调用方放在胶囊行下面。
 */
@Composable
internal fun PillInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    Box(
        modifier
            // 必须固定高度：外层 Column 给的是不限高约束，heightIn(min) 会让胶囊撑满整屏
            .height(46.dp)
            .frostedPanel(RoundedCornerShape(23.dp)),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = if (isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                // 与主页搜索框同款清空小叉
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "清空",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

