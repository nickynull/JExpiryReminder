package com.jimmy.expiryreminder.core

import com.jimmy.expiryreminder.core.ImageStore
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** 分类改名的失败原因；成功时返回 null。 */
enum class CategoryNameError { empty, duplicate }

/** 空间改名的失败原因；成功时返回 null。 */
enum class SpaceNameError { empty, duplicate }

/**
 * 到期提醒数据仓库。
 * 单例 + Mutex 串行化落盘，UI 通过 [items] / [categories] StateFlow 订阅。
 */
class ExpiryStore private constructor() {

    data class State(
        val loaded: Boolean = false,
        val items: List<ExpiryItem> = emptyList(),
        val categories: List<CustomCategory> = emptyList(),
        val categoryColors: Map<String, String> = emptyMap(),
        /** 内置分类的改名覆盖（自定义分类的改名直接改 [categories] 里的条目）。 */
        val categoryLabels: Map<String, String> = emptyMap(),
        /** 分类展示顺序（只存 id），用户在分类管理里拖动排序后写入。 */
        val order: List<String> = emptyList(),
        /** 自定义空间（用户在空间管理里主动创建）。 */
        val spaces: List<SpaceInfo> = emptyList(),
        /** 「未分配」「全部空间」的颜色覆盖。 */
        val spaceColors: Map<String, String> = emptyMap(),
        /** 本机全局修改时钟（Lamport）：所有物品 rev 的水位。 */
        val revision: Long = 0,
        /** 各分类新增物品时预填的提前提醒天数（键 = 分类 id；没有键 = 无默认）。 */
        val categoryRemindDefaults: Map<String, List<Int>> = emptyMap(),
        /** 删除墓碑（键 = 物品 id）：删除动作要经同步传播到另一台设备。 */
    )

    internal val _state = MutableStateFlow(State())
    val state: StateFlow<State> get() = _state

    val loaded: Boolean get() = _state.value.loaded
    val items: List<ExpiryItem> get() = _state.value.items
    val categories: List<CustomCategory> get() = _state.value.categories
    val revision: Long get() = _state.value.revision

    internal val mutex = Mutex()

    /** 上一次落盘时每条记录的内容指纹（不含 rev）：用于在统一入口识别「真的改过」。 */
    internal val lastHashes = HashMap<String, Int>()

    /** 内容指纹刻意排除 rev，避免「只改标记」被当成一次新修改。 */
    /** 内容指纹用于判断「本机有没有改过」；排除同步元字段，避免补发 syncId 造成 rev 震荡。 */
    internal fun contentHash(item: ExpiryItem): Int =
        item.copy(rev = 0L, syncId = "").toJson().toString().hashCode()

    companion object {
        /** 墓碑留存上限：超过后从最旧的开始丢，防止极端情况下无限增长。 */

        @Volatile
        private var instance: ExpiryStore? = null

        fun get(): ExpiryStore = instance ?: synchronized(this) {
            instance ?: ExpiryStore().also { instance = it }
        }

        /** 通用合并：
         *  对象逐键递归，带 id 的数组按 id 覆盖，其余以新数据为准。 */
        fun mergeValue(base: Any?, incoming: Any?): Any? {
            if (base is JSONArray && incoming is JSONArray) {
                fun allWithId(arr: JSONArray): Boolean {
                    if (arr.length() == 0) return false
                    for (i in 0 until arr.length()) {
                        val e = arr.opt(i)
                        if (e !is JSONObject || !e.has("id") || e.opt("id") !is String) return false
                    }
                    return true
                }
                if (allWithId(base) && allWithId(incoming)) {
                    val map = LinkedHashMap<String, Any>()
                    for (i in 0 until base.length()) {
                        val e = base.opt(i) as JSONObject
                        map[e.getString("id")] = e
                    }
                    for (i in 0 until incoming.length()) {
                        val e = incoming.opt(i) as JSONObject
                        map[e.getString("id")] = e
                    }
                    return JSONArray(map.values.toList())
                }
                return incoming
            }
            if (base is JSONObject && incoming is JSONObject) {
                val merged = JSONObject()
                for (key in base.keys()) merged.put(key, base.opt(key))
                for (key in incoming.keys()) {
                    merged.put(key, mergeValue(base.opt(key), incoming.opt(key)))
                }
                return merged
            }
            return incoming
        }
    }

    /**
     * 统一落盘入口，也是修改标记的唯一分配点：
     * 本机写操作（新增/编辑/导入/批量改…）→ 内容确实变了的记录 rev = ++时钟。
     */
    internal suspend fun persistLocked(context: Context) {
        val current = _state.value
        var clock = current.revision
        val hashes = HashMap<String, Int>(current.items.size)
        val stamped = current.items.map { raw ->
            // 旧数据没有共同唯一 ID：按本地 id 稳定派生，不随机、不产生跨设备漂移
            val item = if (raw.syncId.isBlank()) raw.copy(syncId = "s_" + raw.id) else raw
            val hash = contentHash(item)
            hashes[item.id] = hash
            val changed = lastHashes[item.id] != hash
            if (changed || item.rev <= 0L) {
                clock += 1
                item.copy(rev = clock)
            } else item
        }
        lastHashes.clear()
        lastHashes.putAll(hashes)
        val next = current.copy(items = stamped, revision = clock)

        val file = ImageStore.dataFile(context)
        file.parentFile?.mkdirs()
        val payload = ExpiryData(
            version = DATA_VERSION,
            items = next.items,
            categories = next.categories,
            categoryColors = next.categoryColors,
            categoryLabels = next.categoryLabels,
            categoryOrder = categoryOptions().map { it.id },
            spaces = next.spaces,
            spaceColors = next.spaceColors,
            revision = next.revision,
            categoryRemindDefaults = next.categoryRemindDefaults,
        )
        AtomicFiles.writeText(file, payload.toJson().toString(2))

        // 必须先落盘再发状态（2026-11-29 教训）：App.kt 收集到 state 变化就广播刷新
        // 小组件，Provider 收到广播后立刻读 data.json——若先发后写，刷新会读到旧文件，
        // 出现「加了物品日历圆标/列表不刷新」的竞态。StateFlow 会吞掉中间值，最后一次
        // 发射（即本次写盘之后的发射）必然触发一次读到大盘新文件的刷新。
        _state.value = next
    }
}
