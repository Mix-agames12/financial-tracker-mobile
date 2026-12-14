package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Repos
import com.mixagames666.trackerrntemp.data.Settings
import com.mixagames666.trackerrntemp.util.roundMoney
import java.time.LocalDate
import java.time.YearMonth

// Resumen de fin de mes (función experimental): ingresos, gastos, categorías, fuentes de ingreso y pagos de deudas.

data class MonthlyRecap(
    val month: YearMonth,
    val totalIncome: Double,
    val totalExpenses: Double,
    val topCategories: List<Pair<String, Double>>,
    val topSources: List<Pair<String, Double>>,
    val loansPaid: Double,
    val cardsPaid: Double,
) {
    val balance: Double get() = roundMoney(totalIncome - totalExpenses)
    val isEmpty: Boolean get() = totalIncome == 0.0 && totalExpenses == 0.0
}

/** Mes que toca resumir: el último día del mes, el mes en curso; cualquier otro día, el anterior. */
fun recapMonthFor(today: LocalDate): YearMonth =
    if (today.dayOfMonth == today.lengthOfMonth()) YearMonth.from(today) else YearMonth.from(today).minusMonths(1)

/** Si la función está activa y ese mes aún no se mostró, el mes a resumir; si no, null. */
fun dueRecapMonth(settings: Settings, today: LocalDate): YearMonth? =
    recapMonthFor(today).takeIf { settings.experimentalMonthlySummary == true && settings.lastMonthlySummary != it.toString() }

suspend fun loadMonthlyRecap(repos: Repos, month: YearMonth): MonthlyRecap {
    val prefix = month.toString() // 'YYYY-MM'
    val expenses = repos.expenses.getAll().filter { it.date.startsWith(prefix) }
    val incomes = repos.income.getAll().filter { it.date.startsWith(prefix) }
    val loansById = repos.loans.getAll().associateBy { it.id }
    val (debtPayments, spending) = expenses.partition { it.isLoanPayment == true }
    val (cardPayments, loanPayments) = debtPayments.partition { !loansById[it.loanId]?.cardId.isNullOrEmpty() }
    fun top(pairs: List<Pair<String, Double>>) =
        pairs.groupBy({ it.first }, { it.second }).map { (k, v) -> k to roundMoney(v.sum()) }.sortedByDescending { it.second }.take(3)
    return MonthlyRecap(
        month = month,
        totalIncome = roundMoney(incomes.sumOf { it.amount }),
        totalExpenses = roundMoney(expenses.sumOf { it.amount }),
        topCategories = top(spending.map { it.category.ifEmpty { "Sin categoría" } to it.amount }),
        topSources = top(incomes.map { (if (it.isSalary == true) "Sueldo" else it.source.ifEmpty { it.detail.ifEmpty { "Otros" } }) to it.amount }),
        loansPaid = roundMoney(loanPayments.sumOf { it.amount }),
        cardsPaid = roundMoney(cardPayments.sumOf { it.amount }),
    )
}
