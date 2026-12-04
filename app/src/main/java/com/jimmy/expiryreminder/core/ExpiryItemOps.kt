package com.jimmy.expiryreminder.core

import com.jimmy.expiryreminder.core.ImageStore
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------- items

suspend fun ExpiryStore.createItem(context: Context, draft: ExpiryItem) {
    val now = Dates.nowIsoTimestamp()
    val item = draft.copy(
        id = uid(),
        syncId = "s_" + uid(),
        notifiedKeys = emptyList(),
        archived = false,
        createdAt = now,
        updatedAt = now,
    )
    mutex.withLock {
        _state.value = _state.value.copy(items = _state.value.items + item)
        persistLocked(context)
    }
}

/**
 * 循环物品「完成本次」：以实际完成日为新起点推进周期，并清空本周期提醒记录。
 * 返回新的到期日；非循环物品、周期不合法或 id 不存在时返回 null（不写盘）。
 */
suspend fun ExpiryStore.completeCycle(
    context: Context,
    id: String,
    today: java.time.LocalDate = java.time.LocalDate.now(),
): String? {
    var nextExpire: String? = null
    mutex.withLock {
        val list = _state.value.items.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return@withLock
        val current = list[index]
        if (!current.repeatEnabled || current.shelfLife <= 0) return@withLock
        val advanced = ExpiryCalc.advanceCycle(
            current, today, Dates.nowIsoTimestamp(),
        )
        // 新周期到期日 = 完成日 + 周期，必然晚于完成日，正常情况下一定变化。
        // 只有同一天重复点「完成本次」时两个字段都不变，视为无变化直接返回。
        if (advanced.expireAt == current.expireAt &&
            advanced.productionDate == current.productionDate
        ) {
            return@withLock
        }
        nextExpire = advanced.expireAt
        list[index] = advanced
        _state.value = _state.value.copy(items = list)
        persistLocked(context)
    }
    return nextExpire
}

suspend fun ExpiryStore.updateItem(context: Context, id: String, patch: ExpiryItem) {
    mutex.withLock {
        val list = _state.value.items.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return
        val current = list[index]
        val expireChanged = patch.expireAt != current.expireAt
        // 日期变了就重置提醒记录，让新周期的提醒能正常触发
        list[index] = patch.copy(
            id = id,
            updatedAt = Dates.nowIsoTimestamp(),
            notifiedKeys = if (expireChanged) emptyList() else current.notifiedKeys,
        )
        _state.value = _state.value.copy(items = list)
        persistLocked(context)
    }
}

/**
 * 整体替换已有物品（跨设备「覆盖同名」用）：保留 id 与创建时间，其余字段全用 [patch]，
 * 并删除被替换掉的旧图片文件。物品不存在时原样新增。
 */
suspend fun ExpiryStore.replaceItem(context: Context, id: String, patch: ExpiryItem) {
    var stalePaths: List<String> = emptyList()
    var missing = false
    mutex.withLock {
        val list = _state.value.items.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) {
            missing = true
            return@withLock
        }
        val current = list[index]
        val keep = patch.images.map { it.path }.toSet()
        stalePaths = current.images.map { it.path }.filterNot { it in keep }
        list[index] = patch.copy(
            id = id,
            createdAt = current.createdAt,
            updatedAt = Dates.nowIsoTimestamp(),
        )
        _state.value = _state.value.copy(items = list)
        persistLocked(context)
    }
    if (missing) {
        createItem(context, patch)
        return
    }
    if (stalePaths.isNotEmpty()) ImageStore.removeImages(context, stalePaths)
}

suspend fun ExpiryStore.removeItem(context: Context, id: String) {
    var removed: ExpiryItem? = null
    mutex.withLock {
        removed = _state.value.items.firstOrNull { it.id == id }
        _state.value = _state.value.copy(items = _state.value.items.filter { it.id != id })
        persistLocked(context)
    }
    removed?.let { ImageStore.removeImages(context, it.images.map { img -> img.path }) }
}

/** 批量删除：只写一次存储，避免逐条删除时反复落盘。 */
suspend fun ExpiryStore.removeItems(context: Context, ids: List<String>): Int {
    val drop = ids.toSet()
    if (drop.isEmpty()) return 0
    var removedItems: List<ExpiryItem> = emptyList()
    mutex.withLock {
        removedItems = _state.value.items.filter { it.id in drop }
        _state.value = _state.value.copy(items = _state.value.items.filterNot { it.id in drop })
        persistLocked(context)
    }
    if (removedItems.isNotEmpty()) {
        ImageStore.removeImages(context, removedItems.flatMap { it.images.map { img -> img.path } })
    }
    return removedItems.size
}

/**
 * 批量改归属空间：多选态下整体切换空间用。
 * [toSpaceId] 为空串表示移到「未分配」；返回真正发生变化的条数。
 */
suspend fun ExpiryStore.moveItemsToSpace(context: Context, ids: Collection<String>, toSpaceId: String): Int {
    if (ids.isEmpty()) return 0
    val target = resolveSpaceId(toSpaceId)
    val pick = ids.toSet()
    var moved = 0
    mutex.withLock {
        val now = Dates.nowIsoTimestamp()
        val list = _state.value.items.map { item ->
            if (item.id !in pick || item.spaceId == target) item
            else {
                moved += 1
                item.copy(spaceId = target, updatedAt = now)
            }
        }
        if (moved > 0) {
            _state.value = _state.value.copy(items = list)
            persistLocked(context)
        }
    }
    return moved
}

/**
 * 批量改分类：多选态下整体切换分类用。
 * 分类不存在（被删/脏 id）时降级到默认分类，避免物品在分类筛选里消失。
 */
suspend fun ExpiryStore.setItemsCategory(context: Context, ids: Collection<String>, categoryId: String): Int {
    if (ids.isEmpty()) return 0
    val target = categoryId.takeIf { categoryOf(it) != null } ?: Categories.DEFAULT
    val pick = ids.toSet()
    var changed = 0
    mutex.withLock {
        val now = Dates.nowIsoTimestamp()
        val list = _state.value.items.map { item ->
            if (item.id !in pick || item.category == target) item
            else {
                changed += 1
                item.copy(category = target, updatedAt = now)
            }
        }
        if (changed > 0) {
            _state.value = _state.value.copy(items = list)
            persistLocked(context)
        }
    }
    return changed
}

/**
 * 批量归档 / 调回：只改 [ExpiryItem.archived] 标记，不动图片与提醒记录。
 * 归档变化会刷新 updatedAt（是一次真实的本机修改），经统一入口分配 rev。
 * 返回真正发生变化的条数。
 */
suspend fun ExpiryStore.setItemsArchived(
    context: Context,
    ids: Collection<String>,
    archived: Boolean,
): Int {
    if (ids.isEmpty()) return 0
    val pick = ids.toSet()
    var changed = 0
    mutex.withLock {
        val now = Dates.nowIsoTimestamp()
        val list = _state.value.items.map { item ->
            if (item.id !in pick || item.archived == archived) item
            else {
                changed += 1
                item.copy(archived = archived, updatedAt = now)
            }
        }
        if (changed > 0) {
            _state.value = _state.value.copy(items = list)
            persistLocked(context)
        }
    }
    return changed
}

suspend fun ExpiryStore.clearItems(context: Context) {
    val paths = items.flatMap { it.images.map { img -> img.path } }
    mutex.withLock {
        _state.value = _state.value.copy(items = emptyList())
        persistLocked(context)
    }
    ImageStore.removeImages(context, paths)
}

/**
 * 批量入库：跨设备接收时用。
 * id 与图片路径由调用方重写好（避免与本地数据撞车），这里只负责追加 + 落盘。
 */
suspend fun ExpiryStore.addItems(context: Context, additions: List<ExpiryItem>): Int {
    if (additions.isEmpty()) return 0
    mutex.withLock {
        _state.value = _state.value.copy(items = _state.value.items + additions)
        persistLocked(context)
    }
    return additions.size
}

suspend fun ExpiryStore.markNotified(context: Context, keys: List<String>) {
    if (keys.isEmpty()) return
    val set = keys.toSet()
    var changed = false
    mutex.withLock {
        val list = _state.value.items.toMutableList()
        for (i in list.indices) {
            val item = list[i]
            val mine = set.filter { key ->
                key.contains(":${item.id}:") && key !in item.notifiedKeys
            }
            if (mine.isNotEmpty()) {
                list[i] = item.copy(notifiedKeys = item.notifiedKeys + mine)
                changed = true
            }
        }
        if (changed) {
            _state.value = _state.value.copy(items = list)
            persistLocked(context)
        }
    }
}
