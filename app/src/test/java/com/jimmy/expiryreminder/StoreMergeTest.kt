package com.jimmy.expiryreminder

import com.jimmy.expiryreminder.core.ExpiryStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 数据合并规则：ExpiryStore.mergeValue 是跨设备同步与导入的核心纯函数。
 * 规则：对象逐键递归；带 id 的数组按 id 覆盖（incoming 胜出、base 独有的保留）；
 * 其余数组/标量以 incoming 为准。这些分支都没有 UI/Context 依赖，适合 JVM 单测。
 */
class StoreMergeTest {

    private fun arr(vararg objs: JSONObject): JSONArray = JSONArray().apply {
        objs.forEach { put(it) }
    }

    private fun obj(id: String, name: String): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)

    // ---- 带 id 的数组：按 id 覆盖 ----

    @Test
    fun `同 id 以 incoming 覆盖，base 独有的条目保留`() {
        val base = arr(obj("a", "旧牛奶"), obj("b", "面包"))
        val incoming = arr(obj("a", "新牛奶"), obj("c", "鸡蛋"))
        val merged = ExpiryStore.mergeValue(base, incoming) as JSONArray

        assertEquals(3, merged.length())
        val byId = (0 until merged.length()).associate {
            val o = merged.getJSONObject(it)
            o.getString("id") to o.getString("name")
        }
        assertEquals("新牛奶", byId["a"])   // 同 id：新数据胜出，且不是简单追加
        assertEquals("面包", byId["b"])     // base 独有：保留
        assertEquals("鸡蛋", byId["c"])     // incoming 独有：新增
    }

    @Test
    fun `按 id 合并不产生重复 id`() {
        val base = arr(obj("a", "1"), obj("a", "2"))
        val incoming = arr(obj("a", "3"))
        val merged = ExpiryStore.mergeValue(base, incoming) as JSONArray

        // base 内同 id 时 putIfAbsent 语义由 map 保证唯一，最终 incoming 胜出
        assertEquals(1, merged.length())
        assertEquals("3", merged.getJSONObject(0).getString("name"))
    }

    @Test
    fun `保持 base 的顺序，incoming 新条目追加在后`() {
        val base = arr(obj("a", "A"), obj("b", "B"))
        val incoming = arr(obj("b", "B2"), obj("c", "C"))
        val merged = ExpiryStore.mergeValue(base, incoming) as JSONArray

        val ids = (0 until merged.length()).map { merged.getJSONObject(it).getString("id") }
        assertEquals(listOf("a", "b", "c"), ids)
    }

    @Test
    fun `id 非字符串的数组不当作按 id 合并，整取 incoming`() {
        val base = arr(JSONObject().put("id", 123).put("name", "旧"))
        val incoming = arr(JSONObject().put("id", 456).put("name", "新"))
        val merged = ExpiryStore.mergeValue(base, incoming) as JSONArray

        // id 不是 String → allWithId 为 false → 直接取 incoming
        assertEquals(1, merged.length())
        assertEquals(456, merged.getJSONObject(0).getInt("id"))
    }

    @Test
    fun `普通标量数组按整数组替换，不逐项合并`() {
        val base = JSONArray().put(30).put(7).put(1)
        val incoming = JSONArray().put(45)
        val merged = ExpiryStore.mergeValue(base, incoming) as JSONArray

        assertEquals(1, merged.length())
        assertEquals(45, merged.getInt(0))
    }

    // ---- 对象：逐键递归 ----

    @Test
    fun `对象逐键递归合并，incoming 字段覆盖同名字段`() {
        val base = JSONObject()
            .put("name", "旧名")
            .put("note", "保留的备注")
            .put("items", arr(obj("a", "旧A")))
        val incoming = JSONObject()
            .put("name", "新名")
            .put("items", arr(obj("a", "新A"), obj("b", "B")))
        val merged = ExpiryStore.mergeValue(base, incoming) as JSONObject

        assertEquals("新名", merged.getString("name"))
        assertEquals("保留的备注", merged.getString("note")) // base 独有键保留
        val items = merged.getJSONArray("items")
        assertEquals(2, items.length())                      // 嵌套数组也走了按 id 合并
        assertEquals("新A", items.getJSONObject(0).getString("name"))
    }

    @Test
    fun `对象里 incoming 的 JSONObject 与 base 的同名键递归而非整个替换`() {
        val base = JSONObject().put("meta", JSONObject().put("a", 1).put("b", 2))
        val incoming = JSONObject().put("meta", JSONObject().put("b", 20).put("c", 3))
        val merged = ExpiryStore.mergeValue(base, incoming) as JSONObject
        val meta = merged.getJSONObject("meta")

        assertEquals(1, meta.getInt("a"))  // base 独有
        assertEquals(20, meta.getInt("b")) // 覆盖
        assertEquals(3, meta.getInt("c"))  // 新增
    }

    // ---- 标量 / 边界 ----

    @Test
    fun `标量以 incoming 为准，包括 incoming 为空字符串`() {
        assertEquals("新", ExpiryStore.mergeValue("旧", "新"))
        assertEquals("", ExpiryStore.mergeValue("旧", ""))
        assertEquals(9, ExpiryStore.mergeValue(1, 9))
        assertEquals(true, ExpiryStore.mergeValue(false, true))
    }

    @Test
    fun `base 为 null 时返回 incoming，incoming 为 null 时返回 null`() {
        val payload = JSONObject().put("k", "v")
        assertTrue(payload === ExpiryStore.mergeValue(null, payload))
        assertEquals(null, ExpiryStore.mergeValue(payload, null))
    }

    @Test
    fun `空数组对空数组仍返回空数组`() {
        val merged = ExpiryStore.mergeValue(JSONArray(), JSONArray()) as JSONArray
        assertEquals(0, merged.length())
    }
}
