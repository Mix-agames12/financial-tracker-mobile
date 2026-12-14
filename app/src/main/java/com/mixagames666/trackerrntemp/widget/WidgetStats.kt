package com.mixagames666.trackerrntemp.widget

import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.Income
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

// Cálculos puros de los widgets (sin Android) para poder probarlos en JVM.

/** Gasto de los últimos 7 días (incluido hoy) y de los 7 anteriores. `daily` va del día más antiguo a hoy. */
data class WeekStats(val total: Double, val previous: Double, val daily: List<Double>, val labels: List<String>) {
    /** Variación en % frente a los 7 días anteriores; null si entonces no se gastó nada (no hay base). */
    val deltaPct: Int? get() = if (previous > 0) ((total - previous) / previous * 100).roundToInt() else null
}

private fun String.day(): String = take(10)

private fun dayLetter(d: DayOfWeek): String = when (d) {
    DayOfWeek.MONDAY -> "L"
    DayOfWeek.TUESDAY -> "M"
    DayOfWeek.WEDNESDAY -> "X"
    DayOfWeek.THURSDAY -> "J"
    DayOfWeek.FRIDAY -> "V"
    DayOfWeek.SATURDAY -> "S"
    DayOfWeek.SUNDAY -> "D"
}

fun weekStats(expenses: List<Expense>, today: LocalDate): WeekStats {
    val byDay = expenses.groupBy { it.date.day() }.mapValues { (_, l) -> l.sumOf { it.amount } }
    fun at(offset: Int) = byDay[today.minusDays(offset.toLong()).toString()] ?: 0.0
    val daily = (6 downTo 0).map { at(it) }
    return WeekStats(
        total = daily.sum(),
        previous = (13 downTo 7).sumOf { at(it) },
        daily = daily,
        labels = (6 downTo 0).map { dayLetter(today.minusDays(it.toLong()).dayOfWeek) },
    )
}

/** Las [n] categorías con más gasto del mes (año-mes) como pares nombre → monto, de mayor a menor. */
fun topCategories(expenses: List<Expense>, year: Int, month: Int, n: Int = 3): List<Pair<String, Double>> {
    val prefix = "%04d-%02d".format(year, month)
    return expenses.filter { it.date.startsWith(prefix) }
        .groupBy { it.category.ifEmpty { "Sin categoría" } }
        .map { (name, l) -> name to l.sumOf { it.amount } }
        .sortedByDescending { it.second }
        .take(n)
}

/** Saldo al cierre de cada uno de los últimos [days] días (el último es [current]), del más antiguo a hoy. */
fun balanceSeries(current: Double, incomes: List<Income>, expenses: List<Expense>, today: LocalDate, days: Int = 30): List<Double> {
    val inc = incomes.groupBy { it.date.day() }.mapValues { (_, l) -> l.sumOf { it.amount } }
    val exp = expenses.groupBy { it.date.day() }.mapValues { (_, l) -> l.sumOf { it.amount } }
    val out = ArrayDeque<Double>()
    var v = current
    for (i in 0 until days) {
        val d = today.minusDays(i.toLong()).toString()
        out.addFirst(v)
        v = v - (inc[d] ?: 0.0) + (exp[d] ?: 0.0) // saldo del cierre del día anterior
    }
    return out.toList()
}

/** Un día del mapa de calor: fecha y gasto total de ese día. */
data class DaySpend(val date: LocalDate, val amount: Double)

/** Gasto de cada uno de los últimos [days] días (incluido hoy), del más antiguo a hoy. */
fun dailySpend(expenses: List<Expense>, today: LocalDate, days: Int = 30): List<DaySpend> {
    val byDay = expenses.groupBy { it.date.day() }.mapValues { (_, l) -> l.sumOf { it.amount } }
    return (days - 1 downTo 0).map { val d = today.minusDays(it.toLong()); DaySpend(d, byDay[d.toString()] ?: 0.0) }
}

/** Intensidad 0–4 como el recuadro de commits de GitHub: 0 = sin gasto, 4 = el día de más gasto. */
fun spendLevel(amount: Double, peak: Double): Int =
    if (amount <= 0 || peak <= 0) 0 else kotlin.math.ceil(amount / peak * 4).toInt().coerceIn(1, 4)
