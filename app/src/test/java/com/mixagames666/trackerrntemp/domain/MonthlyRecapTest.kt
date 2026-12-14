package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.Income
import com.mixagames666.trackerrntemp.data.JsonStore
import com.mixagames666.trackerrntemp.data.Loan
import com.mixagames666.trackerrntemp.data.Repos
import com.mixagames666.trackerrntemp.data.Settings
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MonthlyRecapTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun recapMonthIsCurrentOnLastDayElsePrevious() {
        assertEquals(YearMonth.of(2026, 12), recapMonthFor(LocalDate.of(2026, 12, 31)))
        assertEquals(YearMonth.of(2026, 11), recapMonthFor(LocalDate.of(2026, 12, 13)))
        val on = Settings(experimentalMonthlySummary = true)
        assertEquals(YearMonth.of(2026, 11), dueRecapMonth(on, LocalDate.of(2026, 12, 13)))
        assertNull(dueRecapMonth(on.copy(lastMonthlySummary = "2026-11"), LocalDate.of(2026, 12, 13)))
        assertNull(dueRecapMonth(Settings(), LocalDate.of(2026, 12, 13))) // función apagada
    }

    @Test
    fun recapSplitsDebtPaymentsAndRanks() = runBlocking {
        val repos = Repos(JsonStore(tmp.newFolder("stores")))
        val card = repos.loans.add(Loan(name = "Compra TC", cardId = "c1"))
        val own = repos.loans.add(Loan(name = "Auto"))
        listOf(
            Expense(amount = 50.0, date = "2026-11-03", category = "Comida"),
            Expense(amount = 20.0, date = "2026-11-04", category = "Taxi"),
            Expense(amount = 30.0, date = "2026-11-05", category = "Comida"),
            Expense(amount = 100.0, date = "2026-11-06", category = "Préstamo", isLoanPayment = true, loanId = own.id),
            Expense(amount = 40.0, date = "2026-11-07", category = "Préstamo", isLoanPayment = true, loanId = card.id),
            Expense(amount = 999.0, date = "2026-10-30", category = "Otro mes"),
        ).forEach { repos.expenses.add(it) }
        repos.income.add(Income(amount = 1000.0, date = "2026-11-01", isSalary = true, source = "Sueldo (Automático)"))
        repos.income.add(Income(amount = 80.0, date = "2026-11-10", source = "Cobro"))
        val r = loadMonthlyRecap(repos, YearMonth.of(2026, 11))
        assertEquals(1080.0, r.totalIncome, 0.0)
        assertEquals(240.0, r.totalExpenses, 0.0)
        assertEquals(listOf("Comida" to 80.0, "Taxi" to 20.0), r.topCategories)
        assertEquals(listOf("Sueldo" to 1000.0, "Cobro" to 80.0), r.topSources)
        assertEquals(100.0, r.loansPaid, 0.0)
        assertEquals(40.0, r.cardsPaid, 0.0)
    }
}
