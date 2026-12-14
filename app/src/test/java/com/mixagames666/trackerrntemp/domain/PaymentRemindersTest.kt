package com.mixagames666.trackerrntemp.domain

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentRemindersTest {
    private val now = LocalDateTime.of(2026, 12, 13, 10, 0)

    @Test
    fun defaultIsDayBeforeOrSameDay() {
        assertEquals(listOf(1), reminderTimes("2026-12-20", null, now).map { it.second })
        assertEquals(listOf(0), reminderTimes("2026-12-14", null, now).map { it.second }) // el día 13 a las 9 ya pasó
        assertEquals(emptyList<Int>(), reminderTimes("2026-12-13", null, now).map { it.second })
    }

    @Test
    fun customDaysScheduleEachFutureReminder() {
        val t = reminderTimes("2026-12-20", listOf(0, 7, 3, 3), now)
        assertEquals(listOf(3, 0), t.map { it.second }) // 7 días antes = hoy 09:00, ya pasó
        assertEquals(LocalDateTime.of(2026, 12, 13, 9, 0), reminderTimes("2026-12-20", listOf(7), now.minusHours(2)).single().first)
        assertEquals(emptyList<Int>(), reminderTimes("2026-12-20", emptyList(), now).map { it.second }) // sin avisos
        assertEquals(emptyList<Int>(), reminderTimes("no-es-fecha", listOf(1), now).map { it.second })
    }
}
