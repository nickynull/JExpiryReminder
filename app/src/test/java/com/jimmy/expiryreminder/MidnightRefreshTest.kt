package com.jimmy.expiryreminder

import com.jimmy.expiryreminder.notify.ReminderService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 跨天零点闹钟的排程计算：只覆盖纯函数，AlarmManager 投递本身靠真机。
 *
 * 关键回归点：
 * - 00:00:00~00:00:10 窗口不能把「今天那条」推成明天（曾导致整天不刷新）；
 * - pending 保护：Doze 延迟投递中的闹钟不能被同步兜底覆盖，但也不能永久卡死。
 */
class MidnightRefreshTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val delay = ReminderService.MIDNIGHT_DELAY_MS
    private val day: LocalDate = LocalDate.of(2026, 12, 8)

    private fun epoch(date: LocalDate, time: LocalTime): Long =
        ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()

    private fun midnightOf(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun `白天排明天零点加十秒`() {
        val now = epoch(day, LocalTime.of(12, 0))
        assertEquals(midnightOf(day.plusDays(1)) + delay, ReminderService.midnightTriggerAt(now, zone))
    }

    @Test
    fun `零点后十秒内排今天而不是明天`() {
        val now = epoch(day, LocalTime.of(0, 0, 5))
        assertEquals(midnightOf(day) + delay, ReminderService.midnightTriggerAt(now, zone))
    }

    @Test
    fun `恰好到触发点才滚到明天`() {
        val at = midnightOf(day) + delay
        assertEquals(at, ReminderService.midnightTriggerAt(at - 1, zone))
        assertEquals(midnightOf(day.plusDays(1)) + delay, ReminderService.midnightTriggerAt(at, zone))
    }

    @Test
    fun `深夜二十三时五十九分仍是明天零点`() {
        val now = epoch(day, LocalTime.of(23, 59, 59))
        assertEquals(midnightOf(day.plusDays(1)) + delay, ReminderService.midnightTriggerAt(now, zone))
    }

    @Test
    fun `队列里有更早的未消费闹钟时保留不动`() {
        val pending = midnightOf(day) + delay
        val now = epoch(day, LocalTime.of(0, 2))
        val trigger = ReminderService.midnightTriggerAt(now, zone)
        assertTrue(ReminderService.keepMidnightPending(pending, trigger, now))
    }

    @Test
    fun `pending 过期到失效就允许重排`() {
        val pending = midnightOf(day) + delay
        val now = epoch(day.plusDays(2), LocalTime.of(12, 0))
        val trigger = ReminderService.midnightTriggerAt(now, zone)
        assertFalse(ReminderService.keepMidnightPending(pending, trigger, now))
    }

    @Test
    fun `三小时内仍按可能延迟投递保留`() {
        val pending = midnightOf(day) + delay
        val now = epoch(day, LocalTime.of(2, 0))
        val trigger = ReminderService.midnightTriggerAt(now, zone)
        assertTrue(ReminderService.keepMidnightPending(pending, trigger, now))
    }

    @Test
    fun `超过三小时视为闹钟已丢失`() {
        val pending = midnightOf(day) + delay
        val now = epoch(day, LocalTime.of(3, 1))
        val trigger = ReminderService.midnightTriggerAt(now, zone)
        assertFalse(ReminderService.keepMidnightPending(pending, trigger, now))
    }

    @Test
    fun `没有 pending 时正常排程`() {
        val now = epoch(day, LocalTime.of(12, 0))
        val trigger = ReminderService.midnightTriggerAt(now, zone)
        assertFalse(ReminderService.keepMidnightPending(0L, trigger, now))
    }

    @Test
    fun `pending 已等于目标时无需重排`() {
        val now = epoch(day, LocalTime.of(0, 0, 5))
        val trigger = ReminderService.midnightTriggerAt(now, zone)
        assertTrue(ReminderService.keepMidnightPending(trigger, trigger, now))
    }

    @Test
    fun `零点闹钟投递后续排到次日 白天兜底保持不动`() {
        // 00:00:10 触发后 clear + 续排会把 pending 写成次日零点；当天任意次
        // onStart / onUpdate / 数据变更兜底都不应再动它（重复排也不会错，但
        // keep 能保证 Doze 延迟中的那条不被覆盖）。
        val nextPending = midnightOf(day.plusDays(1)) + delay
        val now = epoch(day, LocalTime.of(15, 0))
        val trigger = ReminderService.midnightTriggerAt(now, zone)
        assertEquals(nextPending, trigger)
        assertTrue(ReminderService.keepMidnightPending(nextPending, trigger, now))
    }

    @Test
    fun `当天闹钟丢失且已过三小时 允许补排次日零点`() {
        val pending = midnightOf(day) + delay
        val now = epoch(day, LocalTime.of(8, 0))
        val trigger = ReminderService.midnightTriggerAt(now, zone)
        assertEquals(midnightOf(day.plusDays(1)) + delay, trigger)
        assertFalse(ReminderService.keepMidnightPending(pending, trigger, now))
    }

    @Test
    fun `月末跨月排次月一日零点`() {
        val now = epoch(LocalDate.of(2026, 12, 31), LocalTime.of(12, 0))
        val expected = LocalDate.of(2027, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli() + delay
        assertEquals(expected, ReminderService.midnightTriggerAt(now, zone))
    }

    @Test
    fun `夏令时开始日仍返回有效的次日零点`() {
        val ny = ZoneId.of("America/New_York")
        val dstDay = LocalDate.of(2026, 3, 8)
        val now = ZonedDateTime.of(dstDay, LocalTime.of(12, 0), ny).toInstant().toEpochMilli()
        val trigger = ReminderService.midnightTriggerAt(now, ny)
        val expected = LocalDate.of(2026, 3, 9).atStartOfDay(ny).toInstant().toEpochMilli() + delay
        assertEquals(expected, trigger)
        assertTrue(trigger > now)
    }
}
