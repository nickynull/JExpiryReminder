@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jimmy.expiryreminder.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.jimmy.expiryreminder.core.ExpiryImage
import com.jimmy.expiryreminder.core.ExpiryStore
import com.jimmy.expiryreminder.core.NameSimilarity
import com.jimmy.expiryreminder.core.categoryColorOf
import com.jimmy.expiryreminder.core.categoryLabelOf
import com.jimmy.expiryreminder.core.resolveSpaceId
import com.jimmy.expiryreminder.core.spaceLabelOf
import com.jimmy.expiryreminder.core.statusOf
import com.jimmy.expiryreminder.ocr.DateCandidate
import com.jimmy.expiryreminder.ocr.DateRole
import com.jimmy.expiryreminder.ocr.NameCandidate

/**
 * 相似物品弹窗：按相似度排序的候选列表，点一条直接去编辑它。
 *
 * 保留「继续新增」而不是只给「确定」：同款第二箱牛奶本来就该单独录，
 * 这里只是提醒，不能替用户做决定。
 */
@Composable
internal fun SimilarItemsDialog(
    matches: List<NameSimilarity.Match>,
    store: ExpiryStore,
    onEdit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "已有 ${matches.size} 个相似物品",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "按名称相似度排序，点一条去编辑它",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (match in matches) {
                        SimilarItemRow(
                            match = match,
                            store = store,
                            onClick = { onEdit(match.item.id) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "点选后将打开该物品，本次新增不会保存",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("继续新增") }
                }
            }
        }
    }
}

/** 相似物品列表的一行：名称 + 分类色点 + 空间 + 到期日 + 状态。 */
@Composable
private fun SimilarItemRow(
    match: NameSimilarity.Match,
    store: ExpiryStore,
    onClick: () -> Unit,
) {
    val item = match.item
    val status = store.statusOf(item)
    val spaceId = store.resolveSpaceId(item.spaceId)
    // 未分配空间时整段不提空间，与主页卡片一致（不显示默认态）
    val meta = buildList {
        add(store.categoryLabelOf(item.category))
        if (spaceId.isNotEmpty()) add(store.spaceLabelOf(spaceId))
        add(item.expireAt.ifEmpty { "未设到期日" })
    }.joinToString(" · ")
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (match.sameName) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "同名",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(hexColor(store.categoryColorOf(item.category)), CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    status.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = hexColor(status.color),
                )
            }
        }
    }
}

/**
 * 品名候选：竖排单选。
 *
 * 品名动辄 5–10 个字，用日期的横排 chip 会挤成两行还断在词中间，
 * 所以这里改成整行可点。
 */
@Composable
internal fun NameCandidateList(
    candidates: List<NameCandidate>,
    selectedText: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "检出 ${candidates.size} 个名称，选一个",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for (candidate in candidates) {
            val selected = candidate.text == selectedText
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(candidate.text) },
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        candidate.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (candidate.imageCount >= 2) {
                        Text(
                            "多图一致",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 日期候选：横排 chip。
 *
 * 一张包装常同时印着生产日期、批号、有效期，让用户点一下比让程序猜更可靠。
 * 关键词能定角色的候选点一下直接填对应字段；判不出角色的（[DateRole.unknown]）
 * 点开菜单让用户自己决定填到生产日期还是到期日期。
 * 已被采用的候选会高亮并标出填到了哪个字段。
 */
@Composable
internal fun DateCandidateList(
    candidates: List<DateCandidate>,
    productionDate: String,
    expireAt: String,
    /** 循环模式：到期日由「上次完成日 + 周期」推导，候选不再提供「填为到期」入口。 */
    repeatMode: Boolean = false,
    onFill: (candidate: DateCandidate, asProductionDate: Boolean) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (candidates.size == 1) {
                "照片里检出 1 个日期，点选确认填到哪个字段"
            } else {
                "照片里检出 ${candidates.size} 个日期，点选确认填到哪个字段"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (candidate in candidates) {
                // 同一个日期可能两张图里都被认出来，后缀讲清它现在落在哪个字段
                val filledAs = when (candidate.isoDate) {
                    productionDate -> if (repeatMode) "→ 上次完成日" else "→ 生产日期"
                    expireAt -> if (repeatMode) "→ 本周期到期" else "→ 到期日期"
                    else -> null
                }
                val adopted = filledAs != null
                // 识别阶段判不出角色：把「填到哪」交给用户决定
                val needsChoice = candidate.role == DateRole.unknown
                // 循环模式下到期日是推导值，包装上的到期日期没有可去的字段，置灰不可点
                val expireDisabled = repeatMode && candidate.role == DateRole.expire
                var menuOpen by remember(candidate) { mutableStateOf(false) }
                Box {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            adopted -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f)
                            expireDisabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            if (adopted) 1.5.dp else 1.dp,
                            if (adopted) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.clickable(enabled = !expireDisabled) {
                            when {
                                needsChoice -> menuOpen = true
                                candidate.role == DateRole.produce -> onFill(candidate, true)
                                else -> onFill(candidate, false)
                            }
                        },
                    ) {
                        Row(
                            Modifier.padding(
                                start = 10.dp,
                                end = if (needsChoice) 6.dp else 10.dp,
                                top = 6.dp,
                                bottom = 6.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${candidate.isoDate} ${candidate.role.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (expireDisabled) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            if (filledAs != null) {
                                Text(
                                    filledAs,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            }
                            if (needsChoice) {
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "选择填到哪个字段",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (repeatMode) "填为上次完成日" else "填为生产日期") },
                            onClick = {
                                menuOpen = false
                                onFill(candidate, true)
                            },
                        )
                        if (!repeatMode) {
                            DropdownMenuItem(
                                text = { Text("填为到期日期") },
                                onClick = {
                                    menuOpen = false
                                    onFill(candidate, false)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 图片排序弹窗（由「排序」按钮触发，不占用缩略图的点击/长按手势）。
 *
 * 按住右侧手柄上下拖动，越过半行高就与相邻项交换，松手即生效，不需要再点保存。
 */
@Composable
internal fun ImageSortDialog(
    images: List<ExpiryImage>,
    onMove: (from: Int, to: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    // 拖动回调里要读最新的顺序，不能用 composition 时捕获的旧列表
    val latestImages by rememberUpdatedState(images)
    var draggingId by remember { mutableStateOf<String?>(null) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val rowHeight = 60.dp
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("调整图片顺序") },
        text = {
            Column {
                Text(
                    "按住右侧手柄上下拖动，第 1 张作为封面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                for ((index, image) in images.withIndex()) {
                    key(image.id) {
                        val dragging = draggingId == image.id
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(rowHeight)
                                .zIndex(if (dragging) 1f else 0f)
                                .graphicsLayer { if (dragging) translationY = offsetY }
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (dragging) MaterialTheme.colorScheme.surfaceVariant
                                    else Color.Transparent,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(20.dp),
                            )
                            val file = rememberFileForPath(image.path)
                            if (file != null) {
                                DraftImage(
                                    file = file,
                                    size = 42.dp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(
                                            1.dp, MaterialTheme.colorScheme.outline,
                                            RoundedCornerShape(8.dp),
                                        ),
                                )
                            } else {
                                Box(
                                    Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(
                                            1.dp, MaterialTheme.colorScheme.outline,
                                            RoundedCornerShape(8.dp),
                                        ),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (index == 0) "封面" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .pointerInput(image.id) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingId = image.id
                                                offsetY = 0f
                                            },
                                            onDragEnd = {
                                                draggingId = null
                                                offsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggingId = null
                                                offsetY = 0f
                                            },
                                        ) { change, dragAmount ->
                                            change.consume()
                                            offsetY += dragAmount.y
                                            val from = latestImages.indexOfFirst { it.id == image.id }
                                            if (from < 0) return@detectDragGestures
                                            when {
                                                offsetY > rowPx / 2f && from < latestImages.lastIndex -> {
                                                    onMove(from, from + 1)
                                                    offsetY -= rowPx
                                                }
                                                offsetY < -rowPx / 2f && from > 0 -> {
                                                    onMove(from, from - 1)
                                                    offsetY += rowPx
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Menu,
                                    contentDescription = "拖动排序",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

/**
 * 重新识别弹窗：先选对象，再执行。
 *
 * 默认全选（多数场景是整批重跑），只想补某一张时逐张取消勾选即可。
 */
@Composable
internal fun ReRecognizeDialog(
    images: List<ExpiryImage>,
    onConfirm: (List<ExpiryImage>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(images.map { it.id }.toSet()) }
    val allSelected = images.isNotEmpty() && selected.size == images.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重新识别") },
        text = {
            Column {
                Text(
                    "选择要重新识别的图片。结果只补充空着的字段和候选，不会覆盖已填内容。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            selected = if (allSelected) emptySet() else images.map { it.id }.toSet()
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (allSelected) "取消全选" else "全选",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                for ((index, image) in images.withIndex()) {
                    val checked = image.id in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selected = if (checked) selected - image.id else selected + image.id
                            }
                            .padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { on ->
                                selected = if (on) selected + image.id else selected - image.id
                            },
                        )
                        val file = rememberFileForPath(image.path)
                        if (file != null) {
                            DraftImage(
                                file = file,
                                size = 38.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        1.dp, MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(8.dp),
                                    ),
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(
                                        1.dp, MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(8.dp),
                                    ),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("第 ${index + 1} 张", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty(),
                onClick = { onConfirm(images.filter { it.id in selected }) },
            ) { Text("开始识别") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
