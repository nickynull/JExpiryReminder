@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.jimmy.expiryreminder.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jimmy.expiryreminder.core.Categories
import com.jimmy.expiryreminder.core.Dates
import com.jimmy.expiryreminder.core.ExpiryItem
import com.jimmy.expiryreminder.core.ExpiryStatus
import com.jimmy.expiryreminder.core.ExpiryStore
import com.jimmy.expiryreminder.core.SettingsStore
import com.jimmy.expiryreminder.core.ShelfLifeUnit
import com.jimmy.expiryreminder.core.Spaces
import com.jimmy.expiryreminder.core.remindDaysSummary
import com.jimmy.expiryreminder.notify.ReminderService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt


/**
 * 分类行 Row 的顶部内边距，同时是顶部遮罩淡出带的高度：
 * 淡出必须完全发生在「统计卡底 → 分类行顶」这条空隙里，一点不许侵进分类行容器。
 * 两处共用一个常量，改一处必须同步另一处。
 */
internal val CategoryRowTopPadding = 14.dp

internal fun countOf(
    grouped: List<Pair<ExpiryStatus, List<ExpiryItem>>>,
    status: ExpiryStatus,
): Int = grouped.firstOrNull { it.first == status }?.second?.size ?: 0

/**
 * 列表模式切换器：一条磨砂胶囊里两等分「倒数提醒 / 周期提醒」，各自带当前空间的条数。
 * 选中段用主色淡底 + 主色粗字，未选中段透明；文字在各自半区内水平、垂直双居中，与分类行同一套 frostedPanel 风格。
 *
 * 字号口径（2026-11-25 定案，勿回退）：标题用 titleMedium（16sp）+ 选中 SemiBold，
 * 数字不再是同行的裸小字，而是包成 20dp 高的药丸徽章——选中主色实心 + onPrimary 字，
 * 未选中 surfaceContainerHigh 灰底 + onSurfaceVariant 字。
 * 原方案是标题 bodyMedium(14sp) 紧跟 labelMedium(12sp) 裸数字，用户反馈「标题字太小」：
 * 数字以小字号紧跟标题会把标题的视觉尺寸一起拖小，所以字号和数字形态要一起改。
 * 徽章高度固定 20dp，不与标题行高（24sp）抢高度；整条高 46dp，与下方分类行同高（2026-11-30 定案）。
 */
@Composable
internal fun ListModeSwitcher(
    mode: String,
    countdownCount: Int,
    cycleCount: Int,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            // 与分类行按钮同高：分类行里空间切换/归档按钮都是 46dp，这里对齐避免两行高矮不一。
            // 用 heightIn(min) 而非 height：设置页字体放大到 1.3 倍时标题行高会超过 46dp，硬定高会裁字
            .heightIn(min = 46.dp)
            .frostedPanel()
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tabs = listOf(
            Triple(HomeFilterState.MODE_COUNTDOWN, "倒数提醒", countdownCount),
            Triple(HomeFilterState.MODE_CYCLE, "周期提醒", cycleCount),
        )
        tabs.forEach { (modeKey, label, count) ->
            val active = mode == modeKey
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(15.dp))
                    .background(
                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                        else Color.Transparent,
                    )
                    .clickable { onChange(modeKey) }
                    // 46 - 外圈 3dp×2 = 40dp 可用；标题行高 24dp，上下各留 8dp 正好撑满
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .height(20.dp)
                        .widthIn(min = 20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$count",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 底部浮动操作区：搜索胶囊 + 独立拍照圆钮 + 绿色新增圆钮。
 *
 * 三者各自成块浮在内容之上（不共用一条底板），高度统一 46dp（2026-11-30 定案，
 * 与分类行/切换栏同高）、间距统一 10dp，固定吸底不随列表滚动；搜索占满左侧剩余宽度，拍照夹在中间。
 * 整条背后压一层「透明 → 背景色」的渐隐，列表滚到底时自然化开，不会撞到按钮上。
 * 键盘弹出时被顶到键盘上方，边输边看结果。
 *
 * 搜索胶囊自己就是切分类的手势面（不再有单独的分类指示胶囊），两种状态靠提示文案区分：
 * - 未进入搜索：「滑动切换分类/点击输入文字」，左右滑动切分类，点一下进入搜索模式；
 * - 已进入搜索：「输入文字搜索物品/上滑退出搜索」，上滑清空输入并退出搜索，回到可滑动状态。
 *
 * 搜索模式 = 输入框有焦点，或搜索词还没清空。键盘收起时按有没有字分流：
 * 还有字就留在搜索模式（保留筛选结果）并顺手摘掉焦点，空了才清空并整体退出。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun HomeFloatingBar(
    keyword: String,
    onKeywordChange: (String) -> Unit,
    onOcr: () -> Unit,
    onAdd: () -> Unit,
    /** 左右滑动切分类：step = 1 下一个 / -1 上一个。 */
    onStep: (Int) -> Unit,
    /** 只有一个可切分类时不必接管横滑。 */
    canSwitch: Boolean,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // 手势和退出都跑在协程里，用 rememberUpdatedState 保证读到最新回调
    val latestStep by rememberUpdatedState(onStep)
    val latestChange by rememberUpdatedState(onKeywordChange)
    // 是否处于「输入文字搜索」模式：输入框有焦点，或有未清空的搜索词（键盘收起后仍保留结果）
    var focused by remember { mutableStateOf(false) }
    val searching = focused || keyword.isNotEmpty()
    val swipeThreshold = with(LocalDensity.current) { 40.dp.toPx() }
    val exitSearch = {
        latestChange("")
        focusManager.clearFocus()
        keyboard?.hide()
    }
    // 键盘从「显示」变「收起」时按搜索词分流：系统返回键收键盘时焦点往往还留在输入框上，
    // 只靠 onFocusChanged 收不到。先等键盘真正出现过一次，避免刚聚焦时的那一帧误判；
    // 收起时还有字 → 留在搜索模式并摘掉焦点（keyword 变化也触发，兜住键盘收起后点 × 清空的情况），
    // 空了才整体退出。
    val imeVisible = WindowInsets.isImeVisible
    var imeShown by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible, searching, keyword) {
        when {
            !searching -> imeShown = false
            imeVisible -> imeShown = true
            // 收起时空了 → 整体退出；还有字 → 留在搜索模式，只把焦点摘掉
            imeShown && keyword.isEmpty() -> exitSearch()
            imeShown -> focusManager.clearFocus()
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            // 底板彻底透明：只有三个控件本身浮在内容上，列表内容从它们之间和下面穿过
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 搜索胶囊：半透明磨砂白 + 亮边 + 柔和投影，没有底板也不会糊在内容里。
            // 未聚焦时它是「切分类的手势面」，聚焦后才变输入框：
            // 点图标/留白也要能进搜索，所以胶囊自己带一颗无涟漪的点击（把焦点交给输入框）。
            Box(
                Modifier
                    .weight(1f)
                    // 必须固定高度：外层 Box 给的是不限高约束，heightIn(min) 会让胶囊撑满整屏
                    .height(46.dp)
                    .frostedPanel(RoundedCornerShape(23.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        // 已在搜索模式（键盘收起但仍有词）：先清焦点再要回，才能重新拉起键盘
                        if (searching) focusManager.clearFocus()
                        focusRequester.requestFocus()
                    }
                    .pointerInput(searching, canSwitch) {
                        // 都挂在 Initial 阶段手工判方向：子节点（输入框/点击态）拿不到未消费的位移
                        if (searching) {
                            // 上滑 = 清空输入并退出搜索；横向拖动不接管，交给文字选择
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false, pass = PointerEventPass.Initial,
                                )
                                var dx = 0f
                                var dy = 0f
                                var minDy = 0f
                                var capturing = false
                                var done = false
                                while (!done) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val delta = change.positionChangeIgnoreConsumed()
                                    dx += delta.x
                                    dy += delta.y
                                    // 记下滑得最高的一刻：回拖一点也不影响判定
                                    minDy = minOf(minDy, dy)
                                    if (!capturing &&
                                        -minDy > viewConfiguration.touchSlop &&
                                        -minDy > abs(dx)
                                    ) {
                                        capturing = true
                                    }
                                    if (capturing) change.consume()
                                    if (change.changedToUpIgnoreConsumed()) done = true
                                }
                                if (capturing && -minDy >= swipeThreshold) exitSearch()
                            }
                        } else if (canSwitch) {
                            // 未聚焦：左右滑动按段切分类，一次拖动可以连切多格，走到头绕回
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false, pass = PointerEventPass.Initial,
                                )
                                var acc = 0f
                                var dxSum = 0f
                                var dySum = 0f
                                var decided = false
                                var capturing = false
                                var done = false
                                while (!done) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val delta = change.positionChangeIgnoreConsumed()
                                    dxSum += abs(delta.x)
                                    dySum += abs(delta.y)
                                    // 先判方向：横向意图更明显才接管，否则放手（点击也走别的路）
                                    if (!decided && (dxSum > viewConfiguration.touchSlop ||
                                            dySum > viewConfiguration.touchSlop)
                                    ) {
                                        decided = true
                                        capturing = dxSum > dySum
                                        if (!capturing) done = true
                                    }
                                    if (capturing) {
                                        acc += delta.x
                                        change.consume()
                                        // 手指左滑 = 看下一个分类，右滑 = 看上一个
                                        while (acc <= -swipeThreshold) {
                                            latestStep(1)
                                            acc += swipeThreshold
                                        }
                                        while (acc >= swipeThreshold) {
                                            latestStep(-1)
                                            acc -= swipeThreshold
                                        }
                                    }
                                    if (change.changedToUpIgnoreConsumed()) done = true
                                }
                            }
                        }
                    },
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        // 图标占位收窄：左侧 12dp、图标 17dp、与文字间距 6dp，把宽度留给提示文案
                        .padding(start = 12.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (keyword.isEmpty()) {
                            Text(
                                // 提示文案随模式切换：前半句是当前手势，后半句是下一步
                                if (searching) "输入搜索物品/上滑退出搜索"
                                else "滑动切换分类/点击搜索物品",
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = keyword,
                            onValueChange = onKeywordChange,
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { focused = it.isFocused },
                        )
                    }
                    if (keyword.isNotEmpty()) {
                        IconButton(
                            onClick = { onKeywordChange("") },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "清空搜索",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            // 拍照：从搜索框里独立出来的浮动圆钮，夹在搜索和新增中间
            FrostedCircleButton(
                size = 46.dp,
                description = "拍照识别",
                onClick = onOcr,
            ) {
                CameraGlyph(
                    color = MaterialTheme.colorScheme.primary,
                    holeColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(20.dp),
                )
            }
            // 新增：白底磨砂 + 主色 + 号
            FrostedCircleButton(
                size = 46.dp,
                description = "新增",
                onClick = onAdd,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

// FloatCircleButton 已提取到 Common.kt 的 FrostedCircleButton（管理页新增圆钮共用）

/**
 * 切分类的进场效果：整块内容沿滑动方向滑入并淡入（progress 为 0 时完全归位）。
 * 读的是 [Animatable] 的值，在 draw 阶段才订阅，不会每帧触发重组。
 */
internal fun Modifier.categorySlide(progress: () -> Float, shiftPx: Float): Modifier =
    graphicsLayer {
        val p = progress()
        translationX = p * shiftPx
        alpha = 1f - 0.6f * abs(p)
    }

/**
 * 整页右滑 = 在倒数提醒/周期提醒之间切换；切换分类改为底部的指示胶囊，
 * 左滑不接管，交给列表行自己的左滑归档/删除。
 *
 * 为什么要在 Initial 阶段手工判定：列表行的横向手势归行内 anchoredDraggable（两个方向都会被它
 * 吃掉），普通 drag 检测挂在父亲上抢不过子节点。这里先在 Initial 阶段看一眼方向——向右才
 * consume（行拿到的位移已被消费，不会跟着动），向左/上下直接放手，删除和滚动完全不受影响。
 */
@Composable
internal fun Modifier.swipeRightToToggleListMode(onSwipeRight: () -> Unit): Modifier {
    val latest by rememberUpdatedState(onSwipeRight)
    val threshold = with(LocalDensity.current) { 36.dp.toPx() }
    return pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var dx = 0f
            var dy = 0f
            var decided = false
            var capturing = false
            var done = false
            while (!done) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val delta = change.positionChangeIgnoreConsumed()
                dx += delta.x
                dy += delta.y
                if (!decided && (abs(dx) > slop || abs(dy) > slop)) {
                    decided = true
                    // 只有明确「向右且比上下位移更大」才接管，其余一律放手
                    capturing = dx > 0 && dx > abs(dy)
                    if (!capturing) done = true
                }
                if (capturing) change.consume()
                if (change.changedToUpIgnoreConsumed()) done = true
            }
            if (capturing && dx >= threshold) latest()
        }
    }
}

/**
 * 参考稿统计卡：白底、居中彩色数字 + 灰色标签。
 * 尺寸固定成一套紧凑值（原来 5 张时的规格）——张数变化时行高、字号都不变，
 * 不要再按张数切换大小，否则选卡数量一变整条统计栏就跟着长高/变矮。
 */
@Composable
internal fun StatCardView(
    count: Int,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    // 与搜索框、分类行同一套磨砂浮起效果：半透明面板 + 立体描边 + 柔投影。
    // 统计卡要放大数字，透太多会掉可读性，所以面板压得更实（0.92）
    Box(modifier.frostedPanel(fillAlpha = 0.92f)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                "$count",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

