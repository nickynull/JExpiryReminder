package com.jimmy.expiryreminder.core

import com.jimmy.expiryreminder.core.ImageStore
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * 设置分类的默认提前提醒天数；传空列表表示「无默认」，直接把记录删掉而不是存空数组。
 * 档位统一走 [normalizeRemindDays] 清洗（越界丢弃、去重、由远到近）。
 */
suspend fun ExpiryStore.setCategoryRemindDefaults(
    context: Context,
    categoryId: String,
    days: List<Int>,
) {
    if (categoryOf(categoryId) == null) return
    val clean = normalizeRemindDays(days)
    mutex.withLock {
        val current = _state.value.categoryRemindDefaults
        val next = if (clean.isEmpty()) current - categoryId else current + (categoryId to clean)
        if (next == current) return
        _state.value = _state.value.copy(categoryRemindDefaults = next)
        persistLocked(context)
    }
}

// ------------------------------------------------------------ categories

/** 新增自定义分类；重名（含内置）返回 null。 */
suspend fun ExpiryStore.addCategory(context: Context, label: String): CustomCategory? {
    val name = label.trim()
    if (name.isEmpty()) return null
    if (categoryOptions().hasNameConflict(name)) return null
    val used = categoryOptions().map { it.color }.toSet()
    val color = Categories.CUSTOM_COLORS.firstOrNull { it !in used }
        ?: Categories.CUSTOM_COLORS[_state.value.categories.size % Categories.CUSTOM_COLORS.size]
    val category = CustomCategory(
        id = "c_${uid()}",
        label = name,
        color = color,
        createdAt = Dates.nowIsoTimestamp(),
    )
    mutex.withLock {
        _state.value = _state.value.copy(categories = _state.value.categories + category)
        persistLocked(context)
    }
    return category
}

/** 删除自定义分类；内置分类、或分类下还挂着物品（含已归档）时拒绝，返回 false。 */
suspend fun ExpiryStore.removeCategory(context: Context, id: String): Boolean {
    if (isBuiltinCategory(id)) return false
    var ok = false
    mutex.withLock {
        // 锁内二次校验，避免 UI 判断与落盘之间被并发改动
        if (_state.value.items.any { it.category == id }) return false
        val list = _state.value.categories.filter { it.id != id }
        ok = list.size != _state.value.categories.size
        if (ok) {
            // 分类没了，它的默认提醒天数也一并清掉，避免留脏记录
            _state.value = _state.value.copy(
                categories = list,
                categoryRemindDefaults = _state.value.categoryRemindDefaults - id,
            )
            persistLocked(context)
        }
    }
    return ok
}

/** 修改分类颜色。自定义分类直接改自身，内置分类与「全部分类」记进覆盖表。 */
suspend fun ExpiryStore.setCategoryColor(context: Context, id: String, color: String) {
    if (!isHexColor(color)) return
    mutex.withLock {
        val current = _state.value
        val catIndex = current.categories.indexOfFirst { it.id == id }
        if (catIndex >= 0) {
            val old = current.categories[catIndex]
            if (old.color == color) return
            _state.value = current.copy(
                categories = current.categories.toMutableList().also { it[catIndex] = old.copy(color = color) }
            )
        } else if (isBuiltinCategory(id) || id == Categories.ALL) {
            // 与「全部空间」同款：只影响界面显示，保持默认色时不写冗余记录
            if (current.categoryColors[id] == color) return
            val next = if (color == Categories.ALL_COLOR && id == Categories.ALL) {
                current.categoryColors - id
            } else {
                current.categoryColors + (id to color)
            }
            _state.value = current.copy(categoryColors = next)
        } else return
        persistLocked(context)
    }
}

/**
 * 把内置分类的名称恢复为默认值（清掉改名覆盖）。
 * 默认名已被别的分类占用时（用户可能新建了同名自定义分类）返回 duplicate，不做改动。
 */
suspend fun ExpiryStore.resetCategoryLabel(context: Context, id: String): CategoryNameError? {
    val default = defaultLabelOf(id) ?: return null
    mutex.withLock {
        val current = _state.value
        if (!current.categoryLabels.containsKey(id)) return null
        if (categoryOptions().hasNameConflict(default, exceptId = id)) {
            return CategoryNameError.duplicate
        }
        _state.value = current.copy(categoryLabels = current.categoryLabels - id)
        persistLocked(context)
    }
    return null
}

/**
 * 分类改名：自定义分类直接改自身，内置分类记进覆盖表。
 * 名称去空格后不能为空、也不能与其它分类重名（忽略大小写）；失败时返回原因且不落盘。
 */
suspend fun ExpiryStore.renameCategory(context: Context, id: String, label: String): CategoryNameError? {
    val name = label.trim()
    if (name.isEmpty()) return CategoryNameError.empty
    mutex.withLock {
        val current = _state.value
        if (categoryOptions().hasNameConflict(name, exceptId = id)) {
            return CategoryNameError.duplicate
        }
        val catIndex = current.categories.indexOfFirst { it.id == id }
        if (catIndex >= 0) {
            val old = current.categories[catIndex]
            if (old.label == name) return null
            _state.value = current.copy(
                categories = current.categories.toMutableList()
                    .also { it[catIndex] = old.copy(label = name) },
            )
        } else if (isBuiltinCategory(id)) {
            // 改回内置原名就把覆盖删掉，别留冗余记录
            val default = Categories.BUILTIN.firstOrNull { it.id == id }?.label
            val next = if (name == default) current.categoryLabels - id
            else current.categoryLabels + (id to name)
            if (next == current.categoryLabels) return null
            _state.value = current.copy(categoryLabels = next)
        } else return null
        persistLocked(context)
    }
    return null
}

/**
 * 拖动排序：传入完整的分类 id 顺序。
 * 未知 id 丢掉、漏掉的分类按现有顺序补在后面，所以调用方只给「看得见的那些」也不会丢分类。
 */
suspend fun ExpiryStore.reorderCategories(context: Context, ids: List<String>) {
    mutex.withLock {
        val known = categoryOptions().map { it.id }
        val kept = ids.filter { it in known }.distinct()
        val merged = kept + known.filter { it !in kept }
        if (merged == _state.value.order) return
        _state.value = _state.value.copy(order = merged)
        persistLocked(context)
    }
}
