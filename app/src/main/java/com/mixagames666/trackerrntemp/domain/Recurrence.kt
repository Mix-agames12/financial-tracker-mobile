package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.Income
import com.mixagames666.trackerrntemp.data.Salary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

// Calendario de los movimientos recurrentes: en qué fechas cae cada cobro o pago dentro de un rango.

enum class Frequency(val wire: String, val label: String) {
    WEEKLY("weekly", "Semanal"),
    BIWEEKLY("biweekly", "Quincenal"),
    MONTHLY("monthly", "Mensual"),
    BIMONTHLY("bimonthly", "Bimestral"),
    YEARLY("yearly", "Anual"),
    ;

    companion object {
        /** 'specific' (día fijo del mes) es mensual; lo desconocido o vacío también. */
        fun fromWire(w: String?): Frequency = entries.firstOrNull { it.wire == w } ?: MONTHLY
    }
}

/**
 * Regla de repetición. [anchor] es la primera fecha conocida (fija el día de la semana en semanal y la cadencia de
 * 14 días en quincenal); [day] es el día del mes en mensual/bimestral/anual (31 = último día si el mes es más corto);
 * [month] el mes en anual. [weekday] fuerza el día de la semana (sueldo semanal).
 */
data class Recurrence(
    val frequency: Frequency,
    val anchor: LocalDate,
    val day: Int = anchor.dayOfMonth,
    val month: Int = anchor.monthValue,
    val weekday: DayOfWeek? = null,
    val lastDayOfMonth: Boolean = false,
)

private fun dayIn(ym: YearMonth, day: Int, last: Boolean): LocalDate =
    if (last) ym.atEndOfMonth() else ym.atDay(day.coerceIn(1, ym.lengthOfMonth()))

/** Fechas de [r] entre [from] y [to] (ambas incluidas), en orden. Nunca lanza por fechas de fin de mes. */
fun occurrences(r: Recurrence, from: LocalDate, to: LocalDate): List<LocalDate> {
    if (to.isBefore(from)) return emptyList()
    val out = ArrayList<LocalDate>()
    when (r.frequency) {
        Frequency.WEEKLY, Frequency.BIWEEKLY -> {
            val step = if (r.frequency == Frequency.WEEKLY) 7L else 14L
            val base = if (r.weekday != null) r.anchor.with(TemporalAdjusters.nextOrSame(r.weekday)) else r.anchor
            // Primera fecha >= from en la cadencia de base (también hacia atrás si from es anterior).
            val offset = Math.floorMod(ChronoUnit.DAYS.between(base, from), step)
            var d = if (offset == 0L) from else from.plusDays(step - offset)
            while (!d.isAfter(to)) {
                out.add(d)
                d = d.plusDays(step)
            }
        }
        Frequency.MONTHLY, Frequency.BIMONTHLY, Frequency.YEARLY -> {
            var ym = YearMonth.from(from)
            val end = YearMonth.from(to)
            val anchorYm = YearMonth.from(r.anchor)
            while (!ym.isAfter(end)) {
                val inCycle = when (r.frequency) {
                    Frequency.MONTHLY -> true
                    Frequency.BIMONTHLY -> Math.floorMod(ChronoUnit.MONTHS.between(anchorYm, ym), 2L) == 0L
                    else -> ym.monthValue == r.month
                }
                if (inCycle) {
                    val d = dayIn(ym, r.day, r.lastDayOfMonth)
                    if (!d.isBefore(from) && !d.isAfter(to)) out.add(d)
                }
                ym = ym.plusMonths(1)
            }
        }
    }
    return out
}

fun occurrencesIn(r: Recurrence, month: YearMonth): List<LocalDate> = occurrences(r, month.atDay(1), month.atEndOfMonth())

/** Próxima fecha (hoy incluido) de [r]; null si la regla no produce ninguna en dos años. */
fun nextOccurrence(r: Recurrence, today: LocalDate): LocalDate? = occurrences(r, today, today.plusYears(2)).firstOrNull()

private fun parseDate(s: String?): LocalDate? = s?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** Regla de un gasto recurrente (según su registro más reciente); null si no es recurrente o no tiene fecha. */
fun Expense.recurrence(): Recurrence? {
    if (isRecurring != true) return null
    val anchor = parseDate(date) ?: return null
    val f = Frequency.fromWire(recurringFrequency)
    val day = when (recurringFrequency) {
        "specific", "yearly" -> recurringDay?.takeIf { it in 1..31 } ?: anchor.dayOfMonth
        else -> anchor.dayOfMonth
    }
    val month = if (f == Frequency.YEARLY) recurringMonth?.takeIf { it in 1..12 } ?: anchor.monthValue else anchor.monthValue
    return Recurrence(f, anchor, day = day, month = month)
}

/** Regla de un ingreso recurrente; null si no es recurrente o no tiene fecha. */
fun Income.recurrence(): Recurrence? {
    if (isRecurring != true) return null
    val anchor = parseDate(date) ?: return null
    return Recurrence(Frequency.fromWire(recurringFrequency), anchor)
}

/**
 * Calendario del sueldo: «Mensual» el día configurado (o el último / último hábil), «Quincenal» el 15 y el último
 * día del mes, «Semanal» cada viernes. [Salary.amount] es lo que llega en cada pago.
 */
fun Salary.recurrence(reference: LocalDate): Recurrence {
    val firstOfMonth = reference.withDayOfMonth(1)
    return when (recurrence) {
        "Semanal" -> Recurrence(Frequency.WEEKLY, firstOfMonth, weekday = DayOfWeek.FRIDAY)
        else -> Recurrence(
            Frequency.MONTHLY, firstOfMonth,
            day = payDate.toIntOrNull()?.takeIf { it in 1..31 } ?: 31,
            lastDayOfMonth = payDateType == "last" || payDateType == "lastBusiness",
        )
    }
}

/** Fechas de pago del sueldo entre [from] y [to]; «último hábil» retrocede del sábado/domingo al viernes. */
fun salaryOccurrences(s: Salary, from: LocalDate, to: LocalDate): List<LocalDate> {
    if (s.recurrence == "Quincenal") {
        val mid = occurrences(Recurrence(Frequency.MONTHLY, from, day = 15), from, to)
        val end = occurrences(Recurrence(Frequency.MONTHLY, from, lastDayOfMonth = true), from, to)
        return (mid + end).sorted()
    }
    val dates = occurrences(s.recurrence(from), from, to)
    if (s.payDateType != "lastBusiness") return dates
    return dates.map {
        when (it.dayOfWeek) {
            DayOfWeek.SATURDAY -> it.minusDays(1)
            DayOfWeek.SUNDAY -> it.minusDays(2)
            else -> it
        }
    }
}
