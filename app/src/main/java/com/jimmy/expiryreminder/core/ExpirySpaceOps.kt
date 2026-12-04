package com.jimmy.expiryreminder.core

import com.jimmy.expiryreminder.core.ImageStore
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

// ------------------------------------------------------------ spaces

/** 新增自定义空间；空名/重名返回 null。 */
suspend fun ExpiryStore.addSpace(context: Context, label: String): SpaceInfo? {
    val name = label.trim()
    if (name.isEmpty()) return null
    if (spaceOptions().hasSpaceNameConflict(name)) return null
    val used = spaceOptions().map { it.color }.toSet()
    val color = Spaces.CUSTOM_COLORS.firstOrNull { it !in used }
        ?: Spaces.CUSTOM_COLORS[_state.value.spaces.size % Spaces.CUSTOM_COLORS.size]
    val space = SpaceInfo(
        id = "sp_${uid()}",
        label = name,
        color = color,
        createdAt = Dates.nowIsoTimestamp(),
    )
    mutex.withLock {
        _state.value = _state.value.copy(spaces = _state.value.spaces + space)
        persistLocked(context)
    }
    return space
}

/** 空间改名：改自身。 */
suspend fun ExpiryStore.renameSpace(context: Context, id: String, label: String): SpaceNameError? {
    val name = label.trim()
    if (name.isEmpty()) return SpaceNameError.empty
    mutex.withLock {
        val current = _state.value
        if (spaceOptions().hasSpaceNameConflict(name, exceptId = id)) {
            return SpaceNameError.duplicate
        }
        val index = current.spaces.indexOfFirst { it.id == id }
        if (index < 0) return null
        val old = current.spaces[index]
        if (old.label == name) return null
        _state.value = current.copy(
            spaces = current.spaces.toMutableList().also { it[index] = old.copy(label = name) },
        )
        persistLocked(context)
    }
    return null
}

/**
 * 换色：「未分配」「全部空间」记进颜色覆盖表，自定义空间改自身颜色。
 * [id] 传空串表示「未分配」。
 */
suspend fun ExpiryStore.setSpaceColor(context: Context, id: String, color: String) {
    if (!isHexColor(color)) return
    val key = Spaces.colorKeyOf(id)
    mutex.withLock {
        val current = _state.value
        val index = current.spaces.indexOfFirst { it.id == id }
        if (index >= 0) {
            val old = current.spaces[index]
            if (old.color == color) return
            _state.value = current.copy(
                spaces = current.spaces.toMutableList().also { it[index] = old.copy(color = color) },
            )
            persistLocked(context)
            return
        }
        val overrideable = key == Spaces.ALL || key == Spaces.UNASSIGNED_KEY
        if (!overrideable) return
        if (current.spaceColors[key] == color) return
        _state.value = current.copy(spaceColors = current.spaceColors + (key to color))
        persistLocked(context)
    }
}

/**
 * 拖动排序：传入完整的空间 id 顺序。
 * 未知 id 丢掉、漏掉的空间按现有顺序补在后面，所以调用方只给「看得见的那些」也不会丢空间。
 * 空间顺序就是 [State.spaces] 的列表顺序（落盘即按此顺序写入），不额外存一份 order 表。
 */
suspend fun ExpiryStore.reorderSpaces(context: Context, ids: List<String>) {
    mutex.withLock {
        val current = _state.value
        val known = current.spaces.map { it.id }
        val kept = ids.filter { it in known }.distinct()
        val merged = kept + known.filter { it !in kept }
        if (merged == known) return
        val byId = current.spaces.associateBy { it.id }
        _state.value = current.copy(spaces = merged.mapNotNull { byId[it] })
        persistLocked(context)
    }
}

/**
 * 删除空间：空间本身移除，空间下的物品一律不删——只把它们的 spaceId 清空，
 * 变成「未分配」（含已归档物品，避免盘里留下指向已删空间的死 id）。
 * 返回被改成「未分配」的物品数；空间不存在时返回 null。
 */
suspend fun ExpiryStore.removeSpace(context: Context, id: String): Int? = mutex.withLock {
    val current = _state.value
    val list = current.spaces.filter { it.id != id }
    if (list.size == current.spaces.size) return@withLock null
    var moved = 0
    val items = current.items.map { item ->
        if (item.spaceId == id) {
            moved++
            item.copy(spaceId = "")
        } else {
            item
        }
    }
    _state.value = current.copy(spaces = list, items = items)
    persistLocked(context)
    moved
}
