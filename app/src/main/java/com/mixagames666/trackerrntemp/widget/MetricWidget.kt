package com.mixagames666.trackerrntemp.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mixagames666.trackerrntemp.MainActivity
import com.mixagames666.trackerrntemp.TrackerApp
import com.mixagames666.trackerrntemp.domain.computeDebt
import com.mixagames666.trackerrntemp.domain.getUpcomingPayments
import com.mixagames666.trackerrntemp.util.Time
import com.mixagames666.trackerrntemp.util.applySavedCurrency
import com.mixagames666.trackerrntemp.util.formatCurrency
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// Widget «Métrica» 2x2: una sola cifra grande (arriba a la izquierda) y un gráfico en la mitad inferior.

private enum class Tone { NEUTRAL, GOOD, BAD }

/** Lo que dibuja el widget; `visual` pinta el gráfico a un tamaño en px y con los colores del tema vigente. */
private class MetricValue(
    val big: String,
    val label: String,
    val tone: Tone = Tone.NEUTRAL,
    val caption: String? = null,
    val captionTone: Tone = Tone.NEUTRAL,
    val footnote: String? = null,
    val visual: (w: Int, h: Int, g: GfxColors, density: Float) -> Bitmap,
)

private suspend fun loadMetric(app: TrackerApp, metric: Metric): MetricValue {
    val container = app.container
    container.legacyMigration.await() // el widget puede dibujarse antes que la app al arrancar el proceso
    val repos = container.repos
    applySavedCurrency(repos)
    val now = Time.now()
    val today = now.toLocalDate()
    return when (metric) {
        Metric.LIMIT -> {
            val goal = repos.settings.get().monthlyGoal
            val spent = container.aggregates.getMonthlySummary(now.year, now.monthValue).totalExpenses
            if (goal <= 0) {
                MetricValue("Define tu límite", "Toca para configurarlo", visual = { w, h, g, d -> gaugeBitmap(w, h, 0f, g, d, null) })
            } else {
                val f = (spent / goal).toFloat()
                val left = goal - spent
                MetricValue(
                    big = "${(f * 100).roundToInt()}%",
                    label = "del límite mensual",
                    tone = if (f > 1f) Tone.BAD else Tone.NEUTRAL,
                    visual = { w, h, g, d -> gaugeBitmap(w, h, f, g, d, if (left >= 0) "Te quedan ${formatCurrency(left)}" else "Excedido ${formatCurrency(-left)}") },
                )
            }
        }
        Metric.WEEK -> {
            val week = weekStats(repos.expenses.getAll(), today)
            val delta = week.deltaPct
            MetricValue(
                big = formatCurrency(week.total),
                label = "Gasto 7 días",
                // Para quien ahorra, gastar más que la semana anterior es lo malo.
                caption = delta?.let { (if (it > 0) "↑ " else if (it < 0) "↓ " else "") + "${abs(it)}%" },
                captionTone = if ((delta ?: 0) > 0) Tone.BAD else if ((delta ?: 0) < 0) Tone.GOOD else Tone.NEUTRAL,
                visual = { w, h, g, d -> barsBitmap(w, h, week.daily, week.labels, g, d) },
            )
        }
        Metric.SAVINGS -> {
            val m = container.aggregates.getMonthlySummary(now.year, now.monthValue)
            val saved = m.totalIncome - m.totalExpenses
            val usedF = if (m.totalIncome > 0) (m.totalExpenses / m.totalIncome).toFloat() else if (m.totalExpenses > 0) 1f else 0f
            MetricValue(
                big = formatCurrency(saved),
                label = "Ahorro del mes",
                tone = if (saved < 0) Tone.BAD else if (saved > 0) Tone.GOOD else Tone.NEUTRAL,
                visual = { w, h, g, d ->
                    // Lleno = gastos sobre los ingresos; el resto (lo ahorrado) va con rayas en verde.
                    if (usedF >= 1f) segmentBarBitmap(w, h, listOf(1f to g.bad), null, g, d)
                    else segmentBarBitmap(w, h, listOf(usedF to g.accent), g.good, g, d)
                },
            )
        }
        Metric.BALANCE -> {
            val total = container.aggregates.getTotalBalance().balance
            val series = balanceSeries(total, repos.income.getAll(), repos.expenses.getAll(), today)
            MetricValue(
                big = formatCurrency(total),
                label = "Balance total",
                tone = if (total < 0) Tone.BAD else Tone.NEUTRAL,
                visual = { w, h, g, d -> sparklineBitmap(w, h, series, g, d) },
            )
        }
        Metric.DEBT -> {
            val debt = computeDebt(repos.loans.getActive(), repos.creditCards.getAll())
            val loansF = if (debt.total > 0) (debt.loans / debt.total).toFloat() else 0f
            MetricValue(
                big = formatCurrency(debt.total),
                label = "Deuda activa",
                footnote = "Préstamos ${formatCurrency(debt.loans)} · Tarjetas ${formatCurrency(debt.cards)}",
                visual = { w, h, g, d -> segmentBarBitmap(w, h, listOf(loansF to g.accent, (1f - loansF) to g.accentSoft), null, g, d) },
            )
        }
        Metric.NEXT -> {
            val next = getUpcomingPayments(repos, 30).firstOrNull { it.daysLeft >= 0 }
            if (next == null) {
                MetricValue("—", "Sin pagos próximos", visual = { w, h, g, d -> dotsBitmap(w, h, 0f, g, d) })
            } else {
                MetricValue(
                    big = when (next.daysLeft) { 0 -> "Hoy"; 1 -> "Mañana"; else -> "${next.daysLeft} días" },
                    label = next.title,
                    footnote = formatCurrency(next.amount),
                    // Cada punto es un día de los próximos 30: los llenos ya pasaron.
                    visual = { w, h, g, d -> dotsBitmap(w, h, (30 - next.daysLeft) / 30f, g, d) },
                )
            }
        }
    }
}

class MetricWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact // el fondo y los gráficos se dibujan al tamaño real de la celda

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val metric = WidgetPrefs.metric(context, appWidgetId)
        val opacity = WidgetPrefs.opacity(context, appWidgetId)
        val value = loadMetric(context.applicationContext as TrackerApp, metric)
        provideContent { MetricContent(value, opacity) }
    }

    companion object {
        suspend fun updateIfPresent(context: Context) {
            if (GlanceAppWidgetManager(context).getGlanceIds(MetricWidget::class.java).isNotEmpty()) MetricWidget().updateAll(context)
        }
    }
}

@Composable
private fun MetricContent(v: MetricValue, opacity: Int) {
    val context = LocalContext.current
    val size = LocalSize.current
    val style = WidgetStyle(opacity)
    val density = context.resources.displayMetrics.density
    val scale = min(density, 2f)
    val toneColor = { t: Tone -> when (t) { Tone.GOOD -> IncomeColor; Tone.BAD -> ExpenseColor; Tone.NEUTRAL -> style.text } }

    val pad = 14
    val footH = if (v.footnote != null) 24 else 0
    val visualW = (size.width.value - 2 * pad).coerceAtLeast(40f)
    val visualH = (size.height.value - 2 * pad - 62 - footH).coerceAtLeast(26f)
    val dark = isNight(context)
    val bitmap = remember(v, visualW, visualH, dark) {
        v.visual((visualW * scale).toInt(), (visualH * scale).toInt(), GfxColors(dark), scale)
    }

    GlassBox(opacity, radiusDp = 24, modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>())) {
        Column(GlanceModifier.fillMaxSize().padding(pad.dp), verticalAlignment = Alignment.Vertical.Top) {
            val bigSize = when { v.big.length <= 7 -> 26.sp; v.big.length <= 10 -> 20.sp; else -> 15.sp }
            Text(v.big, style = TextStyle(fontSize = bigSize, fontWeight = FontWeight.Bold, color = toneColor(v.tone)), maxLines = 1)
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Text(v.label, style = TextStyle(fontSize = 11.sp, color = style.muted), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                v.caption?.let { Text(it, style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = toneColor(v.captionTone)), maxLines = 1) }
            }
            Spacer(GlanceModifier.defaultWeight())
            Image(
                ImageProvider(bitmap),
                contentDescription = "${v.big}, ${v.label}",
                modifier = GlanceModifier.fillMaxWidth().height(visualH.dp),
                contentScale = ContentScale.FillBounds,
            )
            v.footnote?.let { Text(it, style = TextStyle(fontSize = 10.sp, color = style.muted), maxLines = 2) }
        }
    }
}

class MetricReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MetricWidget()
}
