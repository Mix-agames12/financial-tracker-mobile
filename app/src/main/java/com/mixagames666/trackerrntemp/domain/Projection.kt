package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.CreditCard
import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.Income
import com.mixagames666.trackerrntemp.data.Investment
import com.mixagames666.trackerrntemp.data.Loan
import com.mixagames666.trackerrntemp.data.ProjectionSnapshot
import com.mixagames666.trackerrntemp.data.Repos
import com.mixagames666.trackerrntemp.data.Salary
import com.mixagames666.trackerrntemp.util.Time
import com.mixagames666.trackerrntemp.util.nextDateForDay
import com.mixagames666.trackerrntemp.util.orZero
import com.mixagames666.trackerrntemp.util.roundMoney
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// Proyección de flujo de caja 100 % local y determinista. Separa tres naturalezas de movimiento:
//  1. Fijos recurrentes: gastos/ingresos recurrentes, sueldo, cuotas de préstamos y tarjetas, depósitos de inversión.
//     Se calendarizan exactos en el mes en que caen (semanal: 4 o 5 veces según el mes).
//  2. Variables: el resto de gastos, estimados por categoría con los últimos 3 meses cerrados.
//  3. Extraordinarios (isExtraordinary): fuera de la estimación.

enum class Confidence(val wire: String, val label: String) {
    LOW("low", "Baja"),
    MEDIUM("medium", "Media"),
    HIGH("high", "Alta"),
}

enum class FlowKind { FIXED, VARIABLE, SPENT }

data class CategoryAmount(val category: String, val amount: Double, val kind: FlowKind)

data class MonthProjection(
    val month: YearMonth,
    val isCurrent: Boolean,
    /** Ingresos estimados del mes (en el mes en curso: lo ya recibido + lo pendiente). */
    val income: Double,
    /** Fijos calendarizados (en el mes en curso, sólo los que faltan por pagar). */
    val fixedExpenses: Double,
    /** Estimación de variables (en el mes en curso, la parte proporcional a los días que faltan). */
    val variableExpenses: Double,
    /** Sólo mes en curso: lo gastado hasta hoy (todo lo registrado en el mes). */
    val spentSoFar: Double = 0.0,
    /** Sólo mes en curso: lo recibido hasta hoy. */
    val receivedSoFar: Double = 0.0,
    val byCategory: List<CategoryAmount> = emptyList(),
) {
    val expenses: Double get() = roundMoney(spentSoFar + fixedExpenses + variableExpenses)
    val savings: Double get() = roundMoney(income - expenses)

    /** % de ahorro; null sin ingresos (no se puede calcular). */
    val savingsRate: Double? get() = if (income > 0) savings / income * 100 else null
    val isDeficit: Boolean get() = savings < 0
    val deficit: Double get() = if (savings < 0) -savings else 0.0

    /** Categorías de mayor peso del mes (sumando fijo, variable y gastado). */
    fun topCategories(n: Int = 2): List<Pair<String, Double>> =
        byCategory.groupBy { it.category }.map { (k, v) -> k to roundMoney(v.sumOf { it.amount }) }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(n)
}

data class Projection(
    val current: MonthProjection,
    /** Meses siguientes al actual (M1…Mh). */
    val months: List<MonthProjection>,
    val confidence: Confidence,
    /** Meses cerrados con historial (0, 1, 2 o 3+). */
    val closedMonths: Int,
    /** Hay ingreso declarado (sueldo o ingreso recurrente): sin él no se calcula el % de ahorro. */
    val hasIncome: Boolean,
    /** Parte de los movimientos marcados como extraordinarios (0–1): sobre 0,3 la clasificación no es clara. */
    val extraordinaryShare: Double,
)

data class ProjectionInput(
    val expenses: List<Expense>,
    val incomes: List<Income>,
    val salary: Salary?,
    val loans: List<Loan> = emptyList(),
    val investments: List<Investment> = emptyList(),
    val cards: List<CreditCard> = emptyList(),
)

const val CATEGORY_LOANS = "Préstamos"
const val CATEGORY_CARDS = "Tarjetas de crédito"
const val CATEGORY_INVESTMENTS = "Inversiones"

private fun ym(date: String): YearMonth? = date.take(7).let { runCatching { YearMonth.parse(it) }.getOrNull() }
private fun day(date: String): LocalDate? = date.take(10).let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun median(v: List<Double>): Double {
    if (v.isEmpty()) return 0.0
    val s = v.sorted()
    return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
}

/** Pesos del promedio móvil: 50 % el mes t-1, 30 % t-2, 20 % t-3. */
private val WEIGHTS = doubleArrayOf(0.5, 0.3, 0.2)

/**
 * Estimado de un mes a partir de los totales de los meses cerrados ([values][0] = t-1). Media: promedio simple;
 * alta: los meses por encima del doble de la mediana se recortan a la mediana y se pondera 50/30/20 (si la mediana
 * es 0, la categoría es esporádica y se usa el promedio simple).
 */
internal fun estimateMonthly(values: List<Double>, confidence: Confidence): Double = when (confidence) {
    Confidence.LOW -> 0.0
    Confidence.MEDIUM -> if (values.isEmpty()) 0.0 else values.sum() / values.size
    Confidence.HIGH -> {
        val m = median(values)
        // Mediana 0: la categoría sólo apareció en un mes (gasto esporádico); se reparte en promedio simple.
        if (m == 0.0) values.sum() / values.size
        else values.take(3).mapIndexed { i, v -> (if (v > 2 * m) m else v) * WEIGHTS[i] }.sum()
    }
}

/** Para ingresos irregulares: el menor entre el estimado y la mediana (mejor quedarse corto que prometer de más). */
private fun conservative(values: List<Double>, confidence: Confidence): Double =
    minOf(estimateMonthly(values, confidence), if (confidence == Confidence.LOW) 0.0 else median(values))

private fun recurringKey(e: Expense) = "${e.detail}|${e.category}".lowercase()
private fun recurringKey(i: Income) = "${i.source}|${i.detail}".lowercase()

fun buildProjection(input: ProjectionInput, today: LocalDate, horizon: Int, prorateAnnual: Boolean = false): Projection {
    val m0 = YearMonth.from(today)
    val m0Start = m0.atDay(1)
    val m0End = m0.atEndOfMonth()
    val future = (1..horizon.coerceAtLeast(0)).map { m0.plusMonths(it.toLong()) }

    // ---------- historial y confianza
    val firstMonth = (input.expenses.mapNotNull { ym(it.date) } + input.incomes.mapNotNull { ym(it.date) }).minOrNull()
    val closedMonths = if (firstMonth == null) 0 else ChronoUnit.MONTHS.between(firstMonth, m0).toInt().coerceAtLeast(0)
    val confidence = when {
        closedMonths < 1 -> Confidence.LOW
        closedMonths < 3 -> Confidence.MEDIUM
        else -> Confidence.HIGH
    }
    val window = (1..minOf(closedMonths, 3)).map { m0.minusMonths(it.toLong()) } // t-1, t-2, t-3

    val expensesByMonth = input.expenses.groupBy { ym(it.date) }
    val incomesByMonth = input.incomes.groupBy { ym(it.date) }

    // ---------- gastos variables: todo lo que no es fijo, ni financiado con cuotas, ni extraordinario
    val financedIds = input.loans.mapNotNull { it.sourceExpenseId }.toSet()
    val excluded = input.expenses.filter {
        it.isRecurring == true || it.isLoanPayment == true || it.isInvestmentDeposit == true ||
            it.isExtraordinary == true || it.isDeferred == true || it.id in financedIds
    }.map { it.id }.toSet()
    fun isVariable(e: Expense) = e.id !in excluded && (e.parentExpenseId.isNullOrEmpty() || e.parentExpenseId !in excluded)

    val variableByCategory: Map<String, Double> = run {
        val perCategory = HashMap<String, DoubleArray>()
        window.forEachIndexed { i, month ->
            expensesByMonth[month].orEmpty().filter(::isVariable).forEach { e ->
                perCategory.getOrPut(e.category.ifEmpty { "Sin categoría" }) { DoubleArray(window.size) }[i] += e.amount.orZero()
            }
        }
        perCategory.mapValues { (_, v) -> roundMoney(estimateMonthly(v.toList(), confidence)) }.filterValues { it > 0 }
    }
    val variableTotal = variableByCategory.values.sum()

    // ---------- gastos fijos
    val expenseTemplates = input.expenses
        .filter { it.isRecurring == true && it.parentExpenseId.isNullOrEmpty() && !it.detail.endsWith(TAX_DETAIL_SUFFIX) }
        .groupBy(::recurringKey)
        .mapNotNull { (_, list) -> list.maxByOrNull { it.date }?.takeIf { it.isExtraordinary != true }?.let { it to list } }

    /** Fijos de [month]: en el mes en curso sólo lo que falta (ocurrencias menos lo ya registrado). */
    fun fixedFor(month: YearMonth): List<CategoryAmount> {
        val isCurrent = month == m0
        val out = ArrayList<CategoryAmount>()
        for ((t, records) in expenseTemplates) {
            val r = t.recurrence() ?: continue
            val amount = t.amount.orZero()
            if (r.frequency == Frequency.YEARLY && prorateAnnual) {
                out.add(CategoryAmount(t.category, amount / 12, FlowKind.FIXED))
                continue
            }
            var n = occurrencesIn(r, month).size
            if (isCurrent) n -= records.count { ym(it.date) == m0 }
            if (n > 0) out.add(CategoryAmount(t.category, amount * n, FlowKind.FIXED))
        }
        for (loan in input.loans) {
            if (loan.status == "paid") continue
            val remaining = loan.installments - loan.paidInstallments
            if (remaining <= 0 || loan.monthlyQuota <= 0) continue
            // Sin fecha: una cuota por mes desde el mes siguiente. Las vencidas se cobran en el mes en curso.
            val start = loan.nextPaymentDate?.let(::day) ?: m0.plusMonths(1).atDay(1)
            val dates = (0 until remaining).map { start.plusMonths(it.toLong()) }
            val n = dates.count { if (isCurrent) !it.isAfter(m0End) else YearMonth.from(it) == month }
            if (n > 0) out.add(CategoryAmount(if (loan.cardId.isNullOrEmpty()) CATEGORY_LOANS else CATEGORY_CARDS, loan.monthlyQuota * n, FlowKind.FIXED))
        }
        for (inv in input.investments) {
            if (inv.remainingMonths <= 0 || inv.monthlyDeposit <= 0) continue
            val depositedNow = input.expenses.any { it.investmentId == inv.id && ym(it.date) == m0 }
            val k = ChronoUnit.MONTHS.between(m0, month).toInt() // 0 = mes en curso
            val slot = if (depositedNow) k - 1 else k // n.º de depósito pendiente que cae en este mes
            if (slot in 0 until inv.remainingMonths) out.add(CategoryAmount(CATEGORY_INVESTMENTS, inv.monthlyDeposit, FlowKind.FIXED))
        }
        for (card in input.cards) {
            if (card.paymentDueDay == 0) continue
            val tracked = input.loans.filter { it.cardId == card.id }.sumOf { loanCardOutstanding(it) }
            val manual = roundMoney(card.currentBalance.orZero() - tracked)
            if (manual <= 0) continue
            if (ym(nextDateForDay(card.paymentDueDay, today)) == month) out.add(CategoryAmount(CATEGORY_CARDS, manual, FlowKind.FIXED))
        }
        return out
    }

    // ---------- ingresos
    val incomeTemplates = input.incomes
        .filter { it.isRecurring == true && it.isSalary != true }
        .groupBy(::recurringKey)
        .mapNotNull { (_, list) -> list.maxByOrNull { it.date }?.takeIf { it.isExtraordinary != true }?.let { it to list } }
    val salary = input.salary?.takeIf { it.amount > 0 }

    fun historyOf(records: List<Income>): List<Double> =
        window.map { m -> records.filter { ym(it.date) == m && it.isExtraordinary != true }.sumOf { it.amount.orZero() } }

    fun incomeFor(month: YearMonth): Double {
        val isCurrent = month == m0
        val start = month.atDay(1)
        val end = month.atEndOfMonth()
        var total = 0.0
        if (salary != null) {
            val occ = salaryOccurrences(salary, start, end).size
            val received = input.incomes.filter { it.isSalary == true && ym(it.date) == month }
            if (salary.isVariable == true && confidence != Confidence.LOW) {
                val est = conservative(historyOf(input.incomes.filter { it.isSalary == true }), confidence)
                total += if (isCurrent) maxOf(0.0, est - received.sumOf { it.amount }) else est
            } else {
                total += salary.amount * (if (isCurrent) maxOf(0, occ - received.size) else occ)
            }
        }
        for ((t, records) in incomeTemplates) {
            val r = t.recurrence() ?: continue
            val occ = occurrencesIn(r, month).size
            val received = records.filter { ym(it.date) == month }
            if (t.isVariable == true && confidence != Confidence.LOW) {
                val est = conservative(historyOf(records), confidence)
                total += if (isCurrent) maxOf(0.0, est - received.sumOf { it.amount }) else est
            } else {
                total += t.amount.orZero() * (if (isCurrent) maxOf(0, occ - received.size) else occ)
            }
        }
        return total
    }

    // ---------- mes en curso: gastado hasta hoy + fijos pendientes + variables proporcionales a los días que faltan
    val m0Expenses = expensesByMonth[m0].orEmpty()
    val spent = m0Expenses.sumOf { it.amount.orZero() }
    val received = incomesByMonth[m0].orEmpty().sumOf { it.amount.orZero() }
    val remainingFraction = ChronoUnit.DAYS.between(today, m0End).toDouble() / m0.lengthOfMonth()
    val m0Fixed = fixedFor(m0)
    val m0Variable = variableByCategory.map { (c, v) -> CategoryAmount(c, v * remainingFraction, FlowKind.VARIABLE) }
    val m0Spent = m0Expenses.groupBy { it.category.ifEmpty { "Sin categoría" } }.map { (c, l) -> CategoryAmount(c, l.sumOf { it.amount }, FlowKind.SPENT) }
    val current = MonthProjection(
        month = m0,
        isCurrent = true,
        income = roundMoney(received + incomeFor(m0)),
        fixedExpenses = roundMoney(m0Fixed.sumOf { it.amount }),
        variableExpenses = roundMoney(m0Variable.sumOf { it.amount }),
        spentSoFar = roundMoney(spent),
        receivedSoFar = roundMoney(received),
        byCategory = (m0Spent + m0Fixed + m0Variable).sortedByDescending { it.amount },
    )

    val months = future.map { month ->
        val fixed = fixedFor(month)
        val variable = variableByCategory.map { (c, v) -> CategoryAmount(c, v, FlowKind.VARIABLE) }
        MonthProjection(
            month = month,
            isCurrent = false,
            income = roundMoney(incomeFor(month)),
            fixedExpenses = roundMoney(fixed.sumOf { it.amount }),
            variableExpenses = roundMoney(variableTotal),
            byCategory = (fixed + variable).sortedByDescending { it.amount },
        )
    }

    val totalRecords = input.expenses.size + input.incomes.size
    val extraordinary = input.expenses.count { it.isExtraordinary == true } + input.incomes.count { it.isExtraordinary == true }
    return Projection(
        current = current,
        months = months,
        confidence = confidence,
        closedMonths = closedMonths,
        hasIncome = salary != null || incomeTemplates.isNotEmpty(),
        extraordinaryShare = if (totalRecords == 0) 0.0 else extraordinary.toDouble() / totalRecords,
    )
}

suspend fun loadProjectionInput(repos: Repos) = ProjectionInput(
    expenses = repos.expenses.getAll(),
    incomes = repos.income.getAll(),
    salary = repos.salary.getAll().firstOrNull(),
    loans = repos.loans.getAll(),
    investments = repos.investments.getAll(),
    cards = repos.creditCards.getAll(),
)

/** Proyección con los datos guardados; [prorateAnnual] null = el ajuste guardado del usuario. */
suspend fun loadProjection(repos: Repos, horizon: Int, prorateAnnual: Boolean? = null, today: LocalDate = Time.today()): Projection =
    buildProjection(loadProjectionInput(repos), today, horizon, prorateAnnual ?: (repos.settings.get().projectionProrateAnnual == true))

// ---------------------------------------------------------------- Estimado vs real

/** Comparación de un mes cerrado: lo que se estimó al empezarlo contra lo que pasó (sin extraordinarios). */
data class ProjectionCheck(
    val month: YearMonth,
    val estimatedIncome: Double,
    val estimatedExpenses: Double,
    val estimatedSavings: Double,
    val realIncome: Double,
    val realExpenses: Double,
) {
    val realSavings: Double get() = roundMoney(realIncome - realExpenses)
    val savingsDeviation: Double get() = roundMoney(realSavings - estimatedSavings)
    val savingsDeviationPct: Double? get() = if (estimatedSavings != 0.0) savingsDeviation / abs(estimatedSavings) * 100 else null

    /** Error del gasto estimado (|estimado − real| / real); null si no hubo gasto real. */
    val expenseError: Double? get() = if (realExpenses > 0) abs(estimatedExpenses - realExpenses) / realExpenses else null
}

/** Guarda la estimación del mes en curso si aún no hay una (la primera vez que se abre la app en el mes). */
suspend fun ensureMonthlySnapshot(repos: Repos, today: LocalDate = Time.today()): ProjectionSnapshot? {
    val month = YearMonth.from(today).toString()
    if (repos.projectionSnapshots.getAll().any { it.month == month }) return null
    val p = loadProjection(repos, horizon = 0, today = today)
    if (!p.hasIncome && p.current.expenses == 0.0) return null // sin datos aún: nada que comparar después
    return repos.projectionSnapshots.add(
        ProjectionSnapshot(
            month = month,
            takenOn = today.toString(),
            income = p.current.income,
            expenses = p.current.expenses,
            savings = p.current.savings,
            confidence = p.confidence.wire,
        ),
    )
}

/** Meses cerrados con estimación guardada, del más reciente al más antiguo. */
suspend fun projectionChecks(repos: Repos, today: LocalDate = Time.today()): List<ProjectionCheck> {
    val m0 = YearMonth.from(today)
    val expenses = repos.expenses.getAll().filter { it.isExtraordinary != true }.groupBy { ym(it.date) }
    val incomes = repos.income.getAll().filter { it.isExtraordinary != true }.groupBy { ym(it.date) }
    return repos.projectionSnapshots.getAll()
        .mapNotNull { s -> ym(s.month)?.takeIf { it.isBefore(m0) }?.let { it to s } }
        .sortedByDescending { it.first }
        .map { (month, s) ->
            ProjectionCheck(
                month = month,
                estimatedIncome = s.income,
                estimatedExpenses = s.expenses,
                estimatedSavings = s.savings,
                realIncome = roundMoney(incomes[month].orEmpty().sumOf { it.amount }),
                realExpenses = roundMoney(expenses[month].orEmpty().sumOf { it.amount }),
            )
        }
}

/** MAPE local del gasto (0–1): error porcentual medio de los meses comparados; null sin meses comparables. */
fun expenseMape(checks: List<ProjectionCheck>): Double? = checks.mapNotNull { it.expenseError }.takeIf { it.isNotEmpty() }?.average()
