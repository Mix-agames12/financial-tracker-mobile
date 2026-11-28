package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Expense
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnalyticsInsightsTest {
    private fun e(date: String, amount: Double, est: String? = null) = Expense(date = date, amount = amount, establishment = est)

    @Test
    fun deltaAndSavingsRate() {
        assertEquals(0.25, spendDelta(125.0, 100.0)!!, 1e-9)
        assertEquals(-0.5, spendDelta(50.0, 100.0)!!, 1e-9)
        assertNull(spendDelta(50.0, 0.0))
        assertEquals(0.25, savingsRate(100.0, 75.0)!!, 1e-9)
        assertEquals(-0.5, savingsRate(100.0, 150.0)!!, 1e-9)
        assertNull(savingsRate(0.0, 10.0))
    }

    @Test
    fun weekdayAveragesAndInsight() {
        // 2026-11-02 es lunes; dos semanas completas: sábados con 30 y 10 -> promedio 20; lunes 14 -> 7.
        val ex = listOf(e("2026-11-07", 30.0), e("2026-11-14", 10.0), e("2026-11-02", 14.0))
        val avg = weekdayAverages(ex, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 15))
        assertEquals(7.0, avg[0], 1e-9)
        assertEquals(20.0, avg[5], 1e-9)
        val (day, pct) = weekdayInsight(avg)!!
        assertEquals(5, day)
        assertEquals(20.0 / (27.0 / 7) - 1, pct, 1e-9)
        assertNull(weekdayInsight(List(7) { 0.0 }))
    }

    @Test
    fun topEstablishmentsIgnoresBlankAndOutOfRange() {
        val ex = listOf(e("2026-11-01", 10.0, "Super"), e("2026-11-02", 5.0, "Super"), e("2026-11-03", 7.0, "Cafe"), e("2026-11-03", 99.0), e("2026-10-01", 50.0, "Viejo"))
        assertEquals(listOf("Super" to 15.0, "Cafe" to 7.0), topEstablishments(ex, "2026-11-01", "2026-11-30"))
    }

    @Test
    fun topWithOthersGroupsTail() {
        val s = (1..7).map { PieSlice("c$it", it.toDouble(), "#ffffff") }
        val r = topWithOthers(s, 5)
        assertEquals(6, r.size)
        assertEquals("Otros", r.last().name)
        assertEquals(3.0, r.last().population, 1e-9)
    }

    @Test
    fun previousPeriodSpendIsAdjacent() {
        // Diario = 2026-11-01..2026-11-30; el anterior equivalente = 2026-10-02..2026-10-31.
        val today = LocalDate.of(2026, 11, 30)
        val ex = listOf(e("2026-11-30", 40.0), e("2026-11-01", 10.0), e("2026-10-31", 20.0), e("2026-10-02", 5.0), e("2026-10-01", 99.0))
        val d = computeAnalytics(AnalyticsPeriod.DAILY, ex, emptyList(), emptySet(), emptyList(), today, 100.0)
        assertEquals(30, d.periodDays)
        assertEquals(50.0, d.totalSpent, 1e-9)
        assertEquals(25.0, d.prevSpent, 1e-9)
        assertEquals(50.0, d.monthSpent, 1e-9)
        assertEquals(100.0, d.monthlyGoal, 1e-9)
    }
}
