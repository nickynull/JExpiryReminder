package com.jimmy.expiryreminder.core

import com.jimmy.expiryreminder.core.ImageStore
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------- load/save

suspend fun ExpiryStore.load(context: Context) {
    mutex.withLock {
        if (_state.value.loaded) return
        val file = ImageStore.dataFile(context)
        // 主文件损坏（写一半、被外部改坏）时退回上一次成功写入的 .bak，并把它扶正
        var stored: JSONObject? = null
        for (candidate in listOf(file, AtomicFiles.backupOf(file))) {
            if (!candidate.exists()) continue
            val parsed = runCatching { JSONObject(candidate.readText()) }.getOrNull() ?: continue
            stored = parsed
            if (candidate != file) {
                runCatching { candidate.copyTo(file, overwrite = true) }
            }
            break
        }
        val rawItems = stored?.optJSONArray("items")
        val normalized = if (rawItems != null) {
            (0 until rawItems.length()).mapNotNull { ExpiryItem.fromJson(rawItems.opt(it)) }
        } else emptyList()

        // v3 的内联 base64 图片迁移成文件，同时丢掉读不出内容的脏图片
        var migrated = false
        val migratedItems = normalized.map { item ->
            val kept = mutableListOf<ExpiryImage>()
            for (image in item.images) {
                if (image.path.isNotEmpty()) {
                    kept.add(image)
                    continue
                }
                val data = image.data
                if (data == null) {
                    migrated = true
                    continue
                }
                try {
                    val path = ImageStore.saveDataUrl(context, data, image.id)
                    kept.add(ExpiryImage(image.id, path, image.addedAt))
                    migrated = true
                } catch (_: Exception) {
                    migrated = true
                }
            }
            if (kept.size != item.images.size) migrated = true
            if (kept.size != item.images.size || kept != item.images) {
                item.copy(images = kept)
            } else item
        }

        val rawCategories = stored?.optJSONArray("categories")
        val categories = if (rawCategories != null) {
            (0 until rawCategories.length()).mapNotNull { CustomCategory.fromJson(rawCategories.opt(it)) }
        } else emptyList()

        // 内置分类的颜色覆盖：只留内置 id（+「全部分类」）+ 合法色值
        val colors = LinkedHashMap<String, String>()
        val storedColors = stored?.optJSONObject("categoryColors")
        if (storedColors != null) {
            for (key in storedColors.keys()) {
                val value = storedColors.optStringOrNull(key)
                val known = isBuiltinCategory(key) || key == Categories.ALL
                if (known && value != null && isHexColor(value)) {
                    colors[key] = value
                }
            }
        }

        // 内置分类的改名覆盖：只留内置 id + 非空名称
        val labels = LinkedHashMap<String, String>()
        val storedLabels = stored?.optJSONObject("categoryLabels")
        if (storedLabels != null) {
            for (key in storedLabels.keys()) {
                val value = storedLabels.optStringOrNull(key)?.trim()
                if (isBuiltinCategory(key) && !value.isNullOrEmpty()) {
                    labels[key] = value
                }
            }
        }

        // 分类顺序：只留已知分类 id，去重后保序（脏数据不会把顺序弄乱）
        val knownIds = Categories.BUILTIN.map { it.id }.toSet() + categories.map { it.id }
        val order = LinkedHashSet<String>()
        stored?.optJSONArray("categoryOrder")?.let { arr ->
            for (i in 0 until arr.length()) {
                val id = arr.opt(i) as? String ?: continue
                if (id in knownIds) order.add(id)
            }
        }

        // 分类默认提前提醒天数：只留已知分类 id + 合法档位；脏键、空档位直接丢掉，不写回
        val remindDefaults = LinkedHashMap<String, List<Int>>()
        stored?.optJSONObject("categoryRemindDefaults")?.let { obj ->
            for (key in obj.keys()) {
                if (key !in knownIds) continue
                val arr = obj.optJSONArray(key) ?: continue
                val days = (0 until arr.length()).mapNotNull { i ->
                    when (val v = arr.opt(i)) {
                        is Number -> v.toInt()
                        is String -> v.toIntOrNull()
                        else -> null
                    }
                }
                val clean = normalizeRemindDays(days)
                if (clean.isNotEmpty()) remindDefaults[key] = clean
            }
        }

        // 空间：自定义项（id 不能与内置默认空间撞车，重复 id 只留第一条）
        val spaces = LinkedHashMap<String, SpaceInfo>()
        stored?.optJSONArray("spaces")?.let { arr ->
            for (i in 0 until arr.length()) {
                val space = SpaceInfo.fromJson(arr.opt(i)) ?: continue
                spaces.putIfAbsent(space.id, space)
            }
        }

        // 空间颜色覆盖：「未分配」「全部空间」的颜色（自定义空间的颜色直接写在 spaces 里）
        val spaceColors = LinkedHashMap<String, String>()
        stored?.optJSONObject("spaceColors")?.let { colorJson ->
            for (key in colorJson.keys()) {
                val value = colorJson.optStringOrNull(key)
                val known = key == Spaces.ALL || key == Spaces.UNASSIGNED_KEY
                if (known && value != null && isHexColor(value)) spaceColors[key] = value
            }
        }

        _state.value = ExpiryStore.State(
            loaded = true,
            items = migratedItems,
            categories = categories,
            categoryColors = colors,
            categoryLabels = labels,
            order = order.toList(),
            spaces = spaces.values.toList(),
            spaceColors = spaceColors,
            revision = stored?.optLong("revision", 0L) ?: 0L,
            categoryRemindDefaults = remindDefaults,
        )
        // 以当前内容作为「已落盘」基线，首次写入不会把全部老数据误判成新修改
        lastHashes.clear()
        for (item in migratedItems) lastHashes[item.id] = contentHash(item)

        // 兼容策略：不改写数据。物品 spaceId 指向未维护的空间（旧数据/被删空间）时，
        // 由 itemsInSpace / itemCountInSpace 在查询时用 resolveSpaceId 归一为「未分配」

        // v3 图片迁移改动了数据才落盘（既有逻辑，仅转换存储形式，不删数据）
        if (migrated) persistLocked(context)
        // 旧版本 data.json 没有 syncId：立刻按 id 派生补发（首次落盘时自然写入）
        else if (migratedItems.any { it.syncId.isBlank() }) {
            persistLocked(context)
        }
    }
}

suspend fun ExpiryStore.persist(context: Context) {
    mutex.withLock { persistLocked(context) }
}

/** 供导入后整体重载。 */
suspend fun ExpiryStore.reload(context: Context) {
    mutex.withLock { _state.value = ExpiryStore.State() }
    load(context)
}

// ---------------------------------------------------------------- merge

/** 把合并后的 data.json 写回磁盘（导入合并模式用）。 */
suspend fun ExpiryStore.applyMergedDataJson(context: Context, mergedJson: String) {
    AtomicFiles.writeText(ImageStore.dataFile(context), mergedJson)
    reload(context)
}
