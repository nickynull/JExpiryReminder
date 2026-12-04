@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jimmy.expiryreminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jimmy.expiryreminder.core.ExpiryStore
import com.jimmy.expiryreminder.core.Spaces
import com.jimmy.expiryreminder.core.categoryOptions
import com.jimmy.expiryreminder.core.itemsInSpace
import com.jimmy.expiryreminder.core.spaceOptions

/**
 * 多选批量改空间。
 * 列表只给「已有空间 + 未分配」，与单据的空间语义一致；要新建空间去「管理空间」。
 */
@Composable
internal fun BatchSpaceDialog(count: Int, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val store = ExpiryStore.get()
    val state by store.state.collectAsStateWithLifecycle()
    val options = remember(state) { store.spaceOptions() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("移动 $count 件到") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                for (space in options) {
                    PickRow(space.label, space.color) { onPick(space.id) }
                }
                PickRow(
                    Spaces.UNASSIGNED_LABEL,
                    Spaces.UNASSIGNED_COLOR,
                ) { onPick("") }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 多选批量改分类。 */
@Composable
internal fun BatchCategoryDialog(count: Int, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val store = ExpiryStore.get()
    val state by store.state.collectAsStateWithLifecycle()
    val options = remember(state) { store.categoryOptions() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("改为分类（$count 件）") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                for (option in options) {
                    PickRow(option.label, option.color) { onPick(option.id) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 按空间分享：选空间 → 把该空间的物品整体带给传输页。 */
@Composable
internal fun ShareSpaceDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val store = ExpiryStore.get()
    val state by store.state.collectAsStateWithLifecycle()
    val options = remember(state) { store.spaceOptions() }
    // 只算未归档的：与「发送」实际带走的条数一致
    val total = store.itemsInSpace(Spaces.ALL).size
    val unassigned = store.itemsInSpace("").size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("按空间分享") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    "选一个空间，把它下面的物品整体发到对方设备",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (total == 0) {
                    Text(
                        "还没有任何物品可以分享",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                for (space in options) {
                    val count = store.itemsInSpace(space.id).size
                    if (count > 0) {
                        PickRow(space.label, space.color, trailing = "$count 件") { onPick(space.id) }
                    }
                }
                if (unassigned > 0) {
                    PickRow(
                        Spaces.UNASSIGNED_LABEL,
                        Spaces.UNASSIGNED_COLOR,
                        trailing = "$unassigned 件",
                    ) { onPick("") }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 弹窗里的可点选行：颜色点 + 名称 + 可选右侧计数。 */
@Composable
private fun PickRow(
    label: String,
    color: String,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).background(hexColor(color), RoundedCornerShape(5.dp)))
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 多选批量归档的确认框；文案与左滑归档一致。 */
@Composable
internal fun BatchArchiveDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("归档 $count 件物品") },
        text = { Text("归档后不再出现在列表与提醒中，可在归档里调回。") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("归档") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 多选批量删除的确认框。 */
@Composable
internal fun BatchDeleteDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除 $count 件物品") },
        text = { Text("相关图片也会一并删除，此操作不可撤销。") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("删除", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 左滑归档/删除的确认框；弹框在页面层，行被回收也不会丢。 */
@Composable
internal fun SwipeAskDialog(ask: SwipeAsk, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val target = ask.item
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ask.delete) "删除物品" else "归档物品") },
        text = {
            Text(
                if (ask.delete) {
                    "确定删除「${target.name}」吗？相关图片也会一并删除。"
                } else {
                    "确定将「${target.name}」归档吗？归档后不再出现在列表与提醒中，可在归档中调回。"
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    if (ask.delete) "删除" else "归档",
                    color = if (ask.delete) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
