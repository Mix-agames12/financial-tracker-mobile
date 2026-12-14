package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Aggregates
import com.mixagames666.trackerrntemp.data.Account
import com.mixagames666.trackerrntemp.data.Category
import com.mixagames666.trackerrntemp.data.CreditCard
import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.Income
import com.mixagames666.trackerrntemp.data.Loan
import com.mixagames666.trackerrntemp.data.MonthlySummary
import com.mixagames666.trackerrntemp.data.Repos
import com.mixagames666.trackerrntemp.data.TotalBalance
import com.mixagames666.trackerrntemp.util.JsCompat
import com.mixagames666.trackerrntemp.util.Time
import com.mixagames666.trackerrntemp.util.daysInMonthOf
import com.mixagames666.trackerrntemp.util.orZero
import java.time.LocalDateTime
import kotlin.math.max
import kotlin.math.min

// Lógica de carga de DashboardScreen (loadData) sin la UI.

/** Aviso de "Día de sueldo" (la hoja que pregunta si ya se acreditó el sueldo). */
data class SalaryPrompt(val amount: Double, val account: String, val configId: String)

/** Una fila de "Últimas transacciones": un gasto o un ingreso. */
data class RecentTransaction(
    val expense: Expense?,
    val income: Income?,
    val sortKey: String,
) {
    val isExpense: Boolean get() = expense != null
    val id: String get() = expense?.id ?: income?.id.orEmpty()
}

/** Deuda activa: préstamos propios y tarjetas (compras con tarjeta + saldo sin préstamo vinculado). */
data class DebtSummary(val loans: Double, val cards: Double) {
    val total: Double get() = loans + cards
}

/**
 * Cada compra con tarjeta ya es un préstamo vinculado (cardId) y su pendiente está en `cardOutstanding`,
 * así que sólo se suma del saldo de la tarjeta lo que NO está cubierto por esos préstamos (saldo inicial
 * o compras anteriores al vínculo); el resto de la deuda de tarjeta sale de sus préstamos, sin repetirse.
 */
fun computeDebt(activeLoans: List<Loan>, cards: List<CreditCard>): DebtSummary {
    fun remaining(l: Loan) = (l.installments - l.paidInstallments) * l.monthlyQuota
    val (cardLoans, ownLoans) = activeLoans.partition { !it.cardId.isNullOrEmpty() }
    val unlinked = cards.sumOf { c ->
        max(0.0, c.currentBalance.orZero() - cardLoans.filter { it.cardId == c.id }.sumOf { loanCardOutstanding(it) })
    }
    return DebtSummary(loans = ownLoans.sumOf { remaining(it) }, cards = cardLoans.sumOf { remaining(it) } + unlinked)
}

data class AccountBalance(val account: Account, val balance: Double)

data class DashboardData(
    val appName: String,
    val balance: TotalBalance,
    val monthly: MonthlySummary,
    val debt: DebtSummary,
    val accounts: List<AccountBalance>,
    val monthlyGoal: Double,
    val recentTx: List<RecentTransaction>,
    val categories: List<Category>,
    val upcoming: List<UpcomingPayment>,
    val needsWelcome: Boolean,
    val salaryPrompt: SalaryPrompt?,
    val monthlyRecap: MonthlyRecap? = null, // experimental: resumen de fin de mes pendiente de mostrar
    /** Proyección del mes siguiente (tarjeta de Inicio que abre la pantalla de Proyección). */
    val nextMonthProjection: MonthProjection? = null,
    /** Hay ingreso declarado para estimar el ahorro. */
    val projectionHasIncome: Boolean = false,
)

class DashboardLoader(private val repos: Repos, private val aggregates: Aggregates) {

    suspend fun load(now: LocalDateTime = Time.now()): DashboardData {
        val year = now.year
        val month = now.monthValue

        val balance = aggregates.getTotalBalance()
        val monthly = aggregates.getMonthlySummary(year, month)
        val settings = repos.settings.get()
        val activeLoans = repos.loans.getActive()

        val debt = computeDebt(activeLoans, repos.creditCards.getAll())
        val balances = aggregates.getAccountBalances()
        val accounts = repos.accounts.getAll().map { AccountBalance(it, balances[it.id] ?: 0.0) }

        val allExpenses = repos.expenses.getAll()
        val allIncomes = repos.income.getAll()

        val allTx = (
            allExpenses.map { RecentTransaction(it, null, "${it.date}T${it.time.takeUnless { t -> t.isNullOrEmpty() } ?: "00:00:00"}") } +
                allIncomes.map { RecentTransaction(null, it, "${it.date}T23:59:59") } // incomes al final del día si no hay hora
            )
            .sortedWith { a, b -> b.sortKey.compareTo(a.sortKey) }
            .take(8)

        val categories = repos.categories.getAll()
        val upcoming = getUpcomingPayments(repos, 30, now.toLocalDate())

        // Primer inicio: la hoja de bienvenida (moneda) va antes que cualquier otro aviso.
        val needsWelcome = settings.onboardingCompleted != true

        // Salary Check Logic
        var salaryPrompt: SalaryPrompt? = null
        val salaryConfig = repos.salary.getAll().firstOrNull()
        if (!needsWelcome && salaryConfig != null && salaryConfig.amount > 0) {
            var payDay = 31
            if (salaryConfig.payDateType == "specific") {
                payDay = JsCompat.parseIntOrZero(salaryConfig.payDate).let { if (it == 0) 31 else it }
            } else if (salaryConfig.payDateType == "last" || salaryConfig.payDateType == "lastBusiness") {
                payDay = daysInMonthOf(year, month)
            }

            val lastDayOfMonth = daysInMonthOf(year, month)
            val actualPayDay = min(payDay, lastDayOfMonth)

            if (now.dayOfMonth >= actualPayDay) {
                val mm = month.toString().padStart(2, '0')
                val start = "$year-$mm-01"
                val end = "$year-$mm-${lastDayOfMonth.toString().padStart(2, '0')}"
                val currentIncomes = repos.income.getByDateRange(start, end)

                val alreadyPaid = currentIncomes.any { it.isSalary == true }

                if (!alreadyPaid) {
                    val postponeUntil = settings.salaryPromptPostponedUntil ?: 0L
                    if (Time.nowMillis() > postponeUntil) {
                        salaryPrompt = SalaryPrompt(
                            amount = salaryConfig.amount,
                            account = salaryConfig.bankAccount?.takeIf { it.isNotEmpty() } ?: "Efectivo",
                            configId = salaryConfig.id,
                        )
                    }
                }
            }
        }

        val projection = buildProjection(loadProjectionInput(repos), now.toLocalDate(), 1, settings.projectionProrateAnnual == true)

        return DashboardData(
            appName = settings.appName.ifEmpty { "Financial Tracker" },
            balance = balance,
            monthly = monthly,
            debt = debt,
            accounts = accounts,
            monthlyGoal = settings.monthlyGoal,
            recentTx = allTx,
            categories = categories,
            upcoming = upcoming,
            needsWelcome = needsWelcome,
            salaryPrompt = salaryPrompt,
            nextMonthProjection = projection.months.firstOrNull(),
            projectionHasIncome = projection.hasIncome,
            monthlyRecap = if (needsWelcome) null else dueRecapMonth(settings, now.toLocalDate())?.let { loadMonthlyRecap(repos, it) }?.takeUnless { it.isEmpty },
        )
    }
}
