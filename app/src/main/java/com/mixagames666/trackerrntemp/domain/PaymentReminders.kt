package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Repos
import com.mixagames666.trackerrntemp.util.JsCompat
import com.mixagames666.trackerrntemp.util.Time
import com.mixagames666.trackerrntemp.util.daysUntil
import com.mixagames666.trackerrntemp.util.nextDateForDay
import com.mixagames666.trackerrntemp.util.nextDateForMonthDay
import com.mixagames666.trackerrntemp.util.orZero
import com.mixagames666.trackerrntemp.util.roundMoney
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// Port de src/utils/paymentReminders.ts

enum class UpcomingPaymentKind(val wireName: String) {
    LOAN("loan"),
    CARD("card"),
    RECURRING("recurring"),
}

data class UpcomingPayment(
    val id: String,
    val kind: UpcomingPaymentKind,
    val title: String,
    val amount: Double,
    val dueDate: String, // 'YYYY-MM-DD'
    val daysLeft: Int, // negativo = vencido
    val reminderDays: List<Int>? = null, // avisos elegidos para este pago (null = por defecto)
)

/** Avisos que se ofrecen en cada pago: días antes del vencimiento. */
val REMINDER_OPTIONS = listOf(0, 1, 3, 7)

/**
 * Momento (a las [hour]) de cada aviso que aún no pasó, con sus días de anticipación. Sin configurar, como
 * siempre: el día anterior o, si ya pasó, el mismo día. Con una lista vacía, el pago no avisa.
 */
fun reminderTimes(dueDate: String, days: List<Int>?, now: LocalDateTime, hour: Int = 9): List<Pair<LocalDateTime, Int>> {
    val due = runCatching { LocalDate.parse(dueDate) }.getOrNull() ?: return emptyList()
    fun at(d: Int) = LocalDateTime.of(due.minusDays(d.toLong()), LocalTime.of(hour, 0)) to d
    if (days == null) return listOfNotNull(listOf(at(1), at(0)).firstOrNull { it.first.isAfter(now) })
    return days.distinct().sortedDescending().map { at(it) }.filter { it.first.isAfter(now) }
}

/** Guarda los avisos elegidos en el préstamo, la tarjeta o el gasto recurrente al que apunta [paymentId]. */
suspend fun setReminderDays(repos: Repos, paymentId: String, days: List<Int>) {
    val id = paymentId.substringAfter('-')
    val sorted = days.distinct().sorted()
    when (paymentId.substringBefore('-')) {
        "loan" -> repos.loans.get(id)?.let { repos.loans.update(it.copy(reminderDays = sorted)) }
        "card" -> repos.creditCards.get(id)?.let { card ->
            repos.creditCards.update(card.copy(reminderDays = sorted))
            // Las compras de la tarjeta (préstamos vinculados) avisan igual que ella.
            repos.loans.getAll().filter { it.cardId == card.id }.forEach { repos.loans.update(it.copy(reminderDays = sorted)) }
        }
        "recurring" -> repos.expenses.get(id)?.let { repos.expenses.update(it.copy(reminderDays = sorted)) }
    }
}

/**
 * Pagos pendientes dentro de `horizonDays` días, ordenados por fecha.
 * Incluye préstamos vencidos (daysLeft < 0) para poder mostrarlos en la app.
 */
suspend fun getUpcomingPayments(repos: Repos, horizonDays: Int = 30, today: LocalDate = Time.today()): List<UpcomingPayment> {
    val allLoans = repos.loans.getAll()
    val cards = repos.creditCards.getAll()
    val expenses = repos.expenses.getAll()
    val payments = mutableListOf<UpcomingPayment>()

    allLoans.filter { it.status != "paid" }.forEach { loan ->
        val due = loan.nextPaymentDate
        if (due.isNullOrEmpty() || loan.paidInstallments >= loan.installments) return@forEach
        val daysLeft = daysUntil(due, today) ?: return@forEach // fecha inválida: nunca pasa el filtro
        payments.add(
            UpcomingPayment(
                id = "loan-${loan.id}",
                kind = UpcomingPaymentKind.LOAN,
                title = loan.name,
                amount = loan.monthlyQuota.orZero(),
                dueDate = due,
                daysLeft = daysLeft,
                reminderDays = loan.reminderDays,
            ),
        )
    }

    // Lo que cargaron las compras registradas en la app ya tiene su aviso como préstamo vinculado
    // (cardId); la tarjeta sólo avisa del saldo ingresado manualmente.
    cards.forEach { card ->
        if (card.paymentDueDay == 0) return@forEach
        val tracked = allLoans.filter { it.cardId == card.id }.fold(0.0) { sum, l -> sum + loanCardOutstanding(l) }
        val manualBalance = roundMoney(card.currentBalance.orZero() - tracked)
        if (manualBalance <= 0) return@forEach
        val dueDate = nextDateForDay(card.paymentDueDay, today)
        payments.add(
            UpcomingPayment(
                id = "card-${card.id}",
                kind = UpcomingPaymentKind.CARD,
                title = "Tarjeta ${card.name}",
                amount = manualBalance,
                dueDate = dueDate,
                daysLeft = daysUntil(dueDate, today) ?: return@forEach,
                reminderDays = card.reminderDays,
            ),
        )
    }

    // Un gasto recurrente se registra varias veces (una por mes): se toma el más reciente de cada uno.
    // Los avisos elegidos valen para todo el recurrente: se toman del registro más reciente que los tenga.
    val seen = HashSet<String>()
    val recurring = expenses
        .filter { it.isRecurring == true && it.parentExpenseId.isNullOrEmpty() && !it.detail.endsWith(TAX_DETAIL_SUFFIX) }
        .sortedWith { a, b -> b.date.compareTo(a.date) }
    val recurringReminders = HashMap<String, List<Int>>()
    recurring.forEach { e -> e.reminderDays?.let { recurringReminders.putIfAbsent("${e.detail}|${e.category}".lowercase(), it) } }
    recurring
        .forEach { exp ->
            val parts = exp.date.split('-').map { JsCompat.number(it) }
            val purchaseMonth = parts.getOrElse(1) { Double.NaN }
            val purchaseDay = parts.getOrElse(2) { Double.NaN }
            val yearly = exp.recurringFrequency == "yearly"
            val recurringDay = exp.recurringDay ?: 0
            val day: Double = if ((exp.recurringFrequency == "specific" || yearly) && recurringDay != 0) recurringDay.toDouble() else purchaseDay
            val month: Double = if (yearly) (exp.recurringMonth?.takeIf { it != 0 }?.toDouble() ?: purchaseMonth) else 0.0
            if (day.isNaN() || day == 0.0 || (yearly && (month.isNaN() || month == 0.0))) return@forEach
            val key = "${exp.detail}|${exp.category}|${month.toInt()}|${day.toInt()}".lowercase()
            if (!seen.add(key)) return@forEach
            // Semanal, quincenal y bimestral siguen su propio calendario; el resto, como siempre.
            val dueDate = when (exp.recurringFrequency) {
                "weekly", "biweekly", "bimonthly" -> exp.recurrence()?.let { nextOccurrence(it, today) }?.toString() ?: return@forEach
                else -> if (yearly) nextDateForMonthDay(month.toInt(), day.toInt(), today) else nextDateForDay(day.toInt(), today)
            }
            payments.add(
                UpcomingPayment(
                    id = "recurring-${exp.id}",
                    kind = UpcomingPaymentKind.RECURRING,
                    title = exp.detail.ifEmpty { exp.category },
                    amount = exp.amount.orZero(),
                    dueDate = dueDate,
                    daysLeft = daysUntil(dueDate, today) ?: return@forEach,
                    reminderDays = recurringReminders["${exp.detail}|${exp.category}".lowercase()],
                ),
            )
        }

    return payments
        .filter { it.daysLeft <= horizonDays }
        .sortedWith { a, b -> a.dueDate.compareTo(b.dueDate) }
}
