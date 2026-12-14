package com.mixagames666.trackerrntemp.widget

import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.Income
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetStatsTest {
    private val today = LocalDate.of(2026, 11, 27) // viernes

    private fun exp(date: String, amount: Double, cat: String = "Comida") = Expense(amount = amount, date = date, category = cat)

    @Test
    fun weekStatsCompareWithPreviousSevenDays() {
        val list = listOf(exp("2026-11-27", 30.0), exp("2026-11-21", 10.0), exp("2026-11-20", 40.0), exp("2026-11-10", 99.0))
        val w = weekStats(list, today)
        assertEquals(40.0, w.total, 0.0) // 21..27 nov
        assertEquals(40.0, w.previous, 0.0) // 14..20 nov
        assertEquals(0, w.deltaPct)
        assertEquals(listOf("S", "D", "L", "M", "X", "J", "V"), w.labels)
        assertEquals(30.0, w.daily.last(), 0.0)
        assertNull(weekStats(emptyList(), today).deltaPct)
    }

    @Test
    fun topCategoriesSortsAndLimitsToMonth() {
        val list = listOf(exp("2026-11-01", 5.0, "A"), exp("2026-11-02", 50.0, "B"), exp("2026-11-03", 20.0, "C"), exp("2026-11-04", 1.0, "D"), exp("2026-10-30", 500.0, "Z"))
        assertEquals(listOf("B", "C", "A"), topCategories(list, 2026, 11).map { it.first })
    }

    @Test
    fun balanceSeriesEndsAtCurrentBalance() {
        val s = balanceSeries(100.0, listOf(Income(amount = 50.0, date = "2026-11-27")), listOf(exp("2026-11-26", 20.0)), today, days = 3)
        assertEquals(listOf(70.0, 50.0, 100.0), s) // antes del ingreso: 50; antes del gasto: 70
    }

    @Test
    fun dailySpendCoversThirtyDaysAndLevelsScaleToPeak() {
        val d = dailySpend(listOf(exp("2026-11-27", 30.0), exp("2026-11-27", 10.0), exp("2026-10-29", 5.0), exp("2026-10-28", 99.0)), today)
        assertEquals(30, d.size)
        assertEquals(LocalDate.of(2026, 10, 29), d.first().date) // el día 28 queda fuera
        assertEquals(5.0, d.first().amount, 0.0)
        assertEquals(40.0, d.last().amount, 0.0)
        assertEquals(listOf(0, 1, 2, 4), listOf(0.0, 5.0, 15.0, 40.0).map { spendLevel(it, 40.0) })
    }
}
