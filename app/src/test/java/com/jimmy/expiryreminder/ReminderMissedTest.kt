package com.jimmy.expiryreminder

import com.jimmy.expiryreminder.core.ExpiryImage
import com.jimmy.expiryreminder.core.ExpiryItem
import com.jimmy.expiryreminder.core.ShelfLifeUnit
import com.jimmy.expiryreminder.notify.ReminderService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 前台兜底补发：buildReminderPlan 的 includeMissed 分支。
 * 场景——当天到期、推送时刻已过、且这一档还没通知过，转成 5 秒后的立即提醒；
 * 已通知过的档位（notifiedKeys）不能重复弹。这段逻辑原先没有单测覆盖。
 */
class ReminderMissedTest {

    private fun item(
        id: String,
        expireAt: String,
        remindDays: List<Int> = listOf(0),
        notifiedKeys: List<String> = emptyList(),
        repeatEnabled: Boolean = false,
        reminderTime: String = "",
    ) = ExpiryItem(
        id = id, name = "吃药", category = "food",
        productionDate = "", shelfLife = 0, shelfLifeUnit = ShelfLifeUnit.day,
        expireAt = expireAt, remindDays = remindDays, quantity = 1, note = "",
        images = emptyList<ExpiryImage>(), notifiedKeys = notifiedKeys, archived = false,
        createdAt = "2026-01-01T00:00:00", updatedAt = "2026-01-01T00:00:00",
        repeatEnabled = repeatEnabled, reminderTime = reminderTime,
    )

    // now = 当天 15:00，全局推送时刻 09:00 已过 6 小时
    private val nowAfterNotify = LocalDateTime.of(2026, 11, 11, 15, 0)

    @Test
    fun `当天已过推送时刻且未通知过时5秒后补发`() {
        val plan = ReminderService.buildReminderPlan(
            listOf(item("a", "2026-11-11")),
            "09:00", nowAfterNotify, includeMissed = true,
        )
        assertEquals(1, plan.size)
        val p = plan.first()
        assertEquals("2026-11-11:a:0", p.key)
        assertEquals(nowAfterNotify.plusSeconds(5), p.at) // 立即补发形态，不是原 09:00
        assertTrue(p.body.isNotEmpty())
    }

    @Test
    fun `已通知过的档位不重复补发`() {
        val plan = ReminderService.buildReminderPlan(
            listOf(item("a", "2026-11-11", notifiedKeys = listOf("2026-11-11:a:0"))),
            "09:00", nowAfterNotify, includeMissed = true,
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun `includeMissed为false时已过时刻直接丢弃`() {
        // 默认调用（前台兜底之外的常规排程）不该产生补发
        val plan = ReminderService.buildReminderPlan(
            listOf(item("a", "2026-11-11")),
            "09:00", nowAfterNotify,
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun `推送时刻还没到时按原时刻排程而非补发`() {
        val now = LocalDateTime.of(2026, 11, 11, 8, 0) // 距 09:00 还有 1 小时 > MIN_LEAD_MS
        val plan = ReminderService.buildReminderPlan(
            listOf(item("a", "2026-11-11")),
            "09:00", now, includeMissed = true,
        )
        assertEquals(1, plan.size)
        assertEquals(LocalDateTime.of(2026, 11, 11, 9, 0), plan.first().at)
    }

    @Test
    fun `非当天触发的过期档位不补发`() {
        // 到期日 11-11、提前 7 天档 → 触发日 11-04（不是今天），早已过去；
        // 30 天档 → 10-12 同理。都不该走「当天补发」，只有 0 天档会补。
        val plan = ReminderService.buildReminderPlan(
            listOf(item("a", "2026-11-11", remindDays = listOf(30, 7))),
            "09:00", nowAfterNotify, includeMissed = true,
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun `定点循环任务按自己的时刻判定补发`() {
        // 定点 10:00，now 15:00 → 已过；到期日 11-11 的 0 天档触发日就是今天
        val plan = ReminderService.buildReminderPlan(
            listOf(item("f", "2026-11-11", repeatEnabled = true, reminderTime = "10:00")),
            "09:00", nowAfterNotify, includeMissed = true,
        )
        assertEquals(1, plan.size)
        assertEquals("2026-11-11:f:0", plan.first().key)
        assertEquals(nowAfterNotify.plusSeconds(5), plan.first().at)
    }

    @Test
    fun `定点任务已通知过的档位同样不补发`() {
        val plan = ReminderService.buildReminderPlan(
            listOf(
                item(
                    "f", "2026-11-11", repeatEnabled = true, reminderTime = "10:00",
                    notifiedKeys = listOf("2026-11-11:f:0"),
                )
            ),
            "09:00", nowAfterNotify, includeMissed = true,
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun `同物品多档位只补发未通知的档`() {
        // 到期日 11-18，提前 7 天档触发日 11-11（今天）：09:00 已过
        // 已通知 7 天档，但未通知 0 天档（触发日 11-18 在未来，正常排程）
        val plan = ReminderService.buildReminderPlan(
            listOf(
                item(
                    "a", "2026-11-18", remindDays = listOf(7, 0),
                    notifiedKeys = listOf("2026-11-11:a:7"),
                )
            ),
            "09:00", nowAfterNotify, includeMissed = true,
        )
        assertEquals(listOf("2026-11-18:a:0"), plan.map { it.key })
        // 0 天档是正常排程，at 应是到期日 09:00 而非 now+5s
        assertEquals(LocalDateTime.of(2026, 11, 18, 9, 0), plan.first().at)
    }
}
