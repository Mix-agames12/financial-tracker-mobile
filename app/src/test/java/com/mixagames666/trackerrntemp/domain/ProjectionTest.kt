package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.Income
import com.mixagames666.trackerrntemp.data.Loan
import com.mixagames666.trackerrntemp.data.Salary
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectionTest {
    private val today = LocalDate.of(2026, 12, 14) // lunes; diciembre tiene 31 días
    private val salary = Salary(amount = 1000.0, payDateType = "specific", payDate = "30")

    private fun exp(date: String, amount: Double, cat: String = "Comida", detail: String = "x") =
        Expense(id = "$date-$cat-$amount-$detail", amount = amount, date = date, category = cat, detail = detail)

    private fun rec(date: String, amount: Double, detail: String, freq: String = "monthly") =
        exp(date, amount, "Servicios", detail).copy(isRecurring = true, recurringFrequency = freq)

    @Test
    fun coldStartUsesOnlyDeclaredFlows() {
        val p = buildProjection(ProjectionInput(listOf(rec("2026-12-02", 100.0, "Luz")), emptyList(), salary), today, 3)
        assertEquals(Confidence.LOW, p.confidence)
        val jan = p.months.first()
        assertEquals(1000.0, jan.income, 0.0)
        assertEquals(100.0, jan.fixedExpenses, 0.0)
        assertEquals(0.0, jan.variableExpenses, 0.0)
        assertEquals(90.0, jan.savingsRate!!, 1e-9)
        assertTrue(p.hasIncome)
    }

    @Test
    fun withoutIncomeThereIsNoSavingsRate() {
        val p = buildProjection(ProjectionInput(listOf(rec("2026-12-02", 100.0, "Luz")), emptyList(), null), today, 1)
        assertNull(p.months.first().savingsRate)
        assertTrue(!p.hasIncome && p.months.first().isDeficit)
    }

    @Test
    fun highConfidenceWeightsAndCapsOutliers() {
        val normal = listOf(exp("2026-11-03", 100.0), exp("2026-10-03", 200.0), exp("2026-09-03", 300.0))
        val p = buildProjection(ProjectionInput(normal, emptyList(), salary), today, 1)
        assertEquals(Confidence.HIGH, p.confidence)
        assertEquals(170.0, p.months.first().variableExpenses, 1e-9) // 0,5·100 + 0,3·200 + 0,2·300

        val spike = listOf(exp("2026-11-03", 1000.0), exp("2026-10-03", 100.0), exp("2026-09-03", 100.0))
        assertEquals(100.0, buildProjection(ProjectionInput(spike, emptyList(), salary), today, 1).months.first().variableExpenses, 1e-9)

        // Una categoría que sólo aparece un mes (concierto): promedio simple, no la mitad del pico.
        val once = normal + exp("2026-11-22", 600.0, "Ocio")
        assertEquals(170.0 + 200.0, buildProjection(ProjectionInput(once, emptyList(), salary), today, 1).months.first().variableExpenses, 1e-9)
    }

    @Test
    fun mediumConfidenceAveragesAndExtraordinaryIsExcluded() {
        val list = listOf(
            exp("2026-11-03", 100.0), exp("2026-10-03", 300.0),
            exp("2026-11-20", 2000.0, "Tecnología").copy(isExtraordinary = true),
        )
        val p = buildProjection(ProjectionInput(list, emptyList(), salary), today, 1)
        assertEquals(Confidence.MEDIUM, p.confidence)
        assertEquals(200.0, p.months.first().variableExpenses, 1e-9)
        assertEquals(1.0 / 3, p.extraordinaryShare, 1e-9)
    }

    @Test
    fun weeklyExpenseProjectsFiveOccurrencesInFiveWeekMonths() {
        val p = buildProjection(ProjectionInput(listOf(rec("2026-12-03", 10.0, "Clase", "weekly")), emptyList(), salary), today, 4)
        assertEquals(40.0, p.months[0].fixedExpenses, 1e-9) // enero 2027: 4 jueves
        assertEquals(50.0, p.months[3].fixedExpenses, 1e-9) // abril 2027: 5 jueves
    }

    @Test
    fun currentMonthDoesNotDoubleCountWhatWasAlreadyPaid() {
        val list = listOf(
            rec("2026-11-20", 15.0, "Netflix"), // diciembre: el 20 aún pendiente
            rec("2026-11-05", 30.0, "Gym"), rec("2026-12-05", 30.0, "Gym"), // diciembre: ya pagado
            exp("2026-11-08", 100.0), exp("2026-12-10", 50.0),
        )
        val m0 = buildProjection(ProjectionInput(list, emptyList(), salary), today, 0).current
        assertEquals(80.0, m0.spentSoFar, 1e-9)
        assertEquals(15.0, m0.fixedExpenses, 1e-9)
        assertEquals(100.0 * 17 / 31, m0.variableExpenses, 0.01) // proporcional a los 17 días que faltan
        assertEquals(1000.0, m0.income, 1e-9) // sueldo del 30 pendiente
    }

    @Test
    fun loansAnnualProrateAndDeficitCategories() {
        val loan = Loan(id = "l", name = "Auto", installments = 3, paidInstallments = 1, monthlyQuota = 400.0, nextPaymentDate = "2027-01-10")
        val seguro = rec("2026-03-01", 1200.0, "Seguro", "yearly").copy(recurringMonth = 3, recurringDay = 1)
        val input = ProjectionInput(listOf(seguro), emptyList(), salary.copy(amount = 500.0), loans = listOf(loan))
        val p = buildProjection(input, today, 3)
        assertEquals(listOf(400.0, 400.0, 1200.0), p.months.map { it.fixedExpenses }) // ene y feb: cuotas; mar: seguro
        val march = p.months[2]
        assertTrue(march.isDeficit)
        assertEquals(700.0, march.deficit, 1e-9)
        assertEquals("Servicios", march.topCategories(2).first().first)
        val prorated = buildProjection(input, today, 3, prorateAnnual = true)
        assertEquals(listOf(500.0, 500.0, 100.0), prorated.months.map { it.fixedExpenses })
    }

    @Test
    fun variableIncomeIsConservative() {
        val freelance = listOf(500.0 to "2026-11-15", 900.0 to "2026-10-15", 400.0 to "2026-09-15").map { (a, d) ->
            Income(amount = a, date = d, source = "Freelance", isRecurring = true, isVariable = true)
        }
        val p = buildProjection(ProjectionInput(emptyList(), freelance, null), today, 1)
        // ponderado 0,5·500 + 0,3·900 + 0,2·400 = 600; mediana 500 → se toma 500
        assertEquals(500.0, p.months.first().income, 1e-9)
    }

    @Test
    fun sixMonthsWithFiveThousandTransactionsIsFast() {
        val rnd = Random(7)
        val cats = listOf("Comida", "Transporte", "Ocio", "Salud", "Ropa")
        val list = (0 until 5000).map { i ->
            val d = today.minusDays(rnd.nextLong(0, 365))
            exp(d.toString(), rnd.nextDouble(1.0, 80.0), cats[i % cats.size], "t$i").let { if (i % 50 == 0) it.copy(isRecurring = true) else it }
        }
        val input = ProjectionInput(list, emptyList(), salary)
        repeat(3) { buildProjection(input, today, 6) } // calentamiento de la JVM
        val t0 = System.nanoTime()
        buildProjection(input, today, 6)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("Proyección 6 meses / 5000 movimientos: $ms ms")
        assertTrue("tardó $ms ms", ms < 150)
    }
}
