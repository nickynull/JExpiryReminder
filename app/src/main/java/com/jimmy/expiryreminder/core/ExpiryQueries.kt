package com.jimmy.expiryreminder.core

import com.jimmy.expiryreminder.core.ImageStore
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------- 分类

/** 内置 + 自定义，覆盖色在这里统一生效；顺序按用户拖动后的 [State.order]。 */
fun ExpiryStore.categoryOptions(): List<CategoryDef> {
    val labels = _state.value.categoryLabels
    val all = Categories.BUILTIN.map { builtin ->
        CategoryDef(
            builtin.id,
            labels[builtin.id] ?: builtin.label,
            _state.value.categoryColors[builtin.id] ?: builtin.color,
        )
    } + _state.value.categories.map { CategoryDef(it.id, it.label, it.color) }

    val order = _state.value.order
    // sortedBy 是稳定排序：order 里没登记的（新加的分类/脏 id）保持原有相对顺序排在最后
    return all.orderedBy(order)
}

fun ExpiryStore.isBuiltinCategory(id: String): Boolean = Categories.BUILTIN.any { it.id == id }

fun ExpiryStore.categoryOf(id: String): CategoryDef? = categoryOptions().firstOrNull { it.id == id }

fun ExpiryStore.categoryLabelOf(id: String): String = categoryOf(id)?.label ?: id

fun ExpiryStore.categoryColorOf(id: String): String = when {
    // 「全部分类」不是真分类，颜色走覆盖表；没配过就用默认灰
    id == Categories.ALL -> _state.value.categoryColors[id] ?: Categories.ALL_COLOR
    else -> categoryOf(id)?.color ?: Categories.ALL_COLOR
}

/**
 * 该分类在「新增物品」时预填的提前提醒天数；没配置过返回空列表（= 不预选任何档位）。
 * 只读取，不改写：旧数据没有这条记录时行为与历史版本一致。
 */
fun ExpiryStore.defaultRemindDaysOf(categoryId: String): List<Int> =
    _state.value.categoryRemindDefaults[categoryId] ?: emptyList()

// ---------------------------------------------------------------- 空间

/** 自定义空间（按创建先后）。没有用户主动创建的空间时返回空列表。 */
fun ExpiryStore.spaceOptions(): List<SpaceDef> {
    val colors = _state.value.spaceColors
    return _state.value.spaces.map { SpaceDef(it.id, it.label, colors[it.id] ?: it.color) }
}

/** 未分配空间（空串）：物品可以不属于任何空间。 */
fun ExpiryStore.isUnassignedSpace(id: String?): Boolean = id.isNullOrEmpty()

fun ExpiryStore.spaceOf(id: String): SpaceDef? = spaceOptions().firstOrNull { it.id == id }

/**
 * 规整空间 id：空串保留（未分配是合法状态），指向不存在的空间（旧数据/被删空间/他人数据）
 * 也回落到「未分配」，不再有内置默认空间。
 */
fun ExpiryStore.resolveSpaceId(id: String?): String = when {
    id.isNullOrEmpty() -> ""
    spaceOf(id) != null -> id
    else -> ""
}

fun ExpiryStore.spaceLabelOf(id: String): String = when {
    id == Spaces.ALL -> Spaces.ALL_LABEL
    isUnassignedSpace(id) -> Spaces.UNASSIGNED_LABEL
    else -> spaceOf(id)?.label ?: Spaces.UNASSIGNED_LABEL
}

fun ExpiryStore.spaceColorOf(id: String): String {
    val overrides = _state.value.spaceColors
    return when {
        id == Spaces.ALL -> overrides[Spaces.ALL] ?: Spaces.ALL_COLOR
        isUnassignedSpace(id) -> overrides[Spaces.UNASSIGNED_KEY] ?: Spaces.UNASSIGNED_COLOR
        else -> overrides[id] ?: spaceOf(id)?.color ?: "#409EFF"
    }
}

/** 该空间下未归档的物品（按到期日升序），首页列表用；[Spaces.ALL] = 所有空间 + 未分配。
 *  物品的 spaceId 指向未维护的空间（旧数据/被删空间）时视为「未分配」，不写死任何历史 id。 */
fun ExpiryStore.itemsInSpace(spaceId: String): List<ExpiryItem> = when (spaceId) {
    Spaces.ALL -> activeItems()
    else -> items
        .filter { !it.archived && resolveSpaceId(it.spaceId) == spaceId }
        .sortedBy { it.expireAt }
}

/** 该空间下的物品总条数（含归档）：空间管理页的「占用」与删除空间的提示用。 */
fun ExpiryStore.itemCountInSpace(spaceId: String): Int =
    if (spaceId == Spaces.ALL) items.size
    else items.count { resolveSpaceId(it.spaceId) == spaceId }

/**
 * 该空间下「可操作」的物品条数（不含归档），与 [itemsInSpace] 严格同口径。
 * 主页空间下拉、跨设备传输的空间选择都要用这个——归档物品不出现在列表里，
 * 也不参与分享，数字必须与点进去后看到的一致。
 */
fun ExpiryStore.activeCountInSpace(spaceId: String): Int =
    if (spaceId == Spaces.ALL) items.count { !it.archived }
    else items.count { !it.archived && resolveSpaceId(it.spaceId) == spaceId }

// ---------------------------------------------------------------- 物品

/** 未归档物品，按到期日期升序。 */
fun ExpiryStore.activeItems(): List<ExpiryItem> =
    items.filter { !it.archived }.sortedBy { it.expireAt }

/** 已归档物品，按到期日期升序。归档页列表用。 */
fun ExpiryStore.archivedItems(): List<ExpiryItem> =
    items.filter { it.archived }.sortedBy { it.expireAt }

/** 归档模式的空间筛选：与 [itemsInSpace] 同一套空间口径，「全部空间」= 所有归档物品。 */
fun ExpiryStore.archivedItemsInSpace(spaceId: String): List<ExpiryItem> = when (spaceId) {
    Spaces.ALL -> archivedItems()
    else -> archivedItems().filter { resolveSpaceId(it.spaceId) == spaceId }
}

/** 空间下拉里的条数：归档模式按归档物品计数，与列表口径一致。 */
fun ExpiryStore.archivedCountInSpace(spaceId: String): Int = when (spaceId) {
    Spaces.ALL -> items.count { it.archived }
    else -> items.count { it.archived && resolveSpaceId(it.spaceId) == spaceId }
}

fun ExpiryStore.statusOf(item: ExpiryItem): ExpiryStatus {
    val days = Dates.daysUntil(item.expireAt) ?: return ExpiryStatus.normal
    return when {
        days < 0 -> ExpiryStatus.expired
        days <= 7 -> ExpiryStatus.soon
        days <= 30 -> ExpiryStatus.month
        else -> ExpiryStatus.normal
    }
}

/** 30 天内（含已过期）待处理的条数。 */
fun ExpiryStore.alertCount(): Int = activeItems().count { statusOf(it) != ExpiryStatus.normal }

fun ExpiryStore.getItem(id: String): ExpiryItem? = items.firstOrNull { it.id == id }

/** 内置分类的默认名称；自定义分类没有「默认名称」这一说，返回 null。 */
fun ExpiryStore.defaultLabelOf(id: String): String? =
    if (isBuiltinCategory(id)) Categories.BUILTIN.firstOrNull { it.id == id }?.label else null

// ------------------------------------------------------------- reminders
/** 提醒去重标记：同一天同一档位只提醒一次。 */
fun ExpiryStore.reminderKey(item: ExpiryItem, days: Int, date: String): String = "$date:${item.id}:$days"
