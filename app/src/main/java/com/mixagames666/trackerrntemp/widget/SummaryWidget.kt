package com.mixagames666.trackerrntemp.widget

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider as dayNightColorProvider
import androidx.glance.unit.ColorProvider
import com.mixagames666.trackerrntemp.MainActivity
import com.mixagames666.trackerrntemp.TrackerApp
import com.mixagames666.trackerrntemp.util.formatCurrency
import com.mixagames666.trackerrntemp.util.formatDateShort
import com.mixagames666.trackerrntemp.util.getMonthName
import com.mixagames666.trackerrntemp.util.Time
import com.mixagames666.trackerrntemp.util.applySavedCurrency
import com.mixagames666.trackerrntemp.domain.getUpcomingPayments
import kotlin.math.abs
import kotlin.math.min

// Port de src/widgets/*: widget "Resumen financiero" (balance total, ingresos y gastos del mes, próximo pago).
// Estirado en alto añade las categorías con más gasto, los últimos 7 días y su gráfica de barras.

/** Categoría con más gasto del mes: nombre, monto ya formateado y color de la categoría (ARGB). */
data class TopCategory(val name: String, val amount: String, val color: Int)

/** Datos del widget ya formateados (WidgetSummary de widgetData.ts). */
data class WidgetSummary(
    val appName: String,
    val monthLabel: String,
    val balance: String,
    val isNegative: Boolean,
    val monthIncome: String,
    val monthExpenses: String,
    val nextPayment: String?,
    val updatedAt: String,
    val topCategories: List<TopCategory>,
    val week: WeekStats,
    val weekTotal: String,
)

suspend fun loadWidgetSummary(app: TrackerApp): WidgetSummary {
    val container = app.container
    container.legacyMigration.await() // el widget puede dibujarse antes que la app al arrancar el proceso
    applySavedCurrency(container.repos)
    val now = Time.now()
    val settings = container.repos.settings.get()
    val totals = container.aggregates.getTotalBalance()
    val monthly = container.aggregates.getMonthlySummary(now.year, now.monthValue)
    val upcoming = getUpcomingPayments(container.repos, 30)
    val next = upcoming.firstOrNull { it.daysLeft >= 0 }
    val expenses = container.repos.expenses.getAll()
    val categoryColors = container.repos.categories.getAll().filter { it.type == "expense" }.associate { it.name to it.color }
    val week = weekStats(expenses, now.toLocalDate())

    return WidgetSummary(
        appName = settings.appName.ifEmpty { "Financial Tracker" },
        monthLabel = "${getMonthName(now.monthValue)} ${now.year}",
        balance = formatCurrency(totals.balance),
        isNegative = totals.balance < 0,
        monthIncome = formatCurrency(monthly.totalIncome),
        monthExpenses = formatCurrency(monthly.totalExpenses),
        nextPayment = next?.let { "${it.title} · ${formatDateShort(it.dueDate)} · ${formatCurrency(it.amount)}" },
        updatedAt = "%02d:%02d".format(now.hour, now.minute),
        topCategories = topCategories(expenses, now.year, now.monthValue).map { (name, total) ->
            val color = runCatching { AndroidColor.parseColor(categoryColors[name]) }.getOrDefault(0xFF6063EA.toInt())
            TopCategory(name, formatCurrency(total), color)
        },
        week = week,
        weekTotal = formatCurrency(week.total),
    )
}

// Paleta clara/oscura del widget (SummaryWidget.tsx -> PALETTE)
internal fun palette(light: Long, dark: Long): ColorProvider = dayNightColorProvider(day = Color(light), night = Color(dark))

internal val TextColor = palette(0xFF0F172A, 0xFFF1F5F9)
internal val MutedColor = palette(0xFF475569, 0xFF94A3B8)
internal val IncomeColor = palette(0xFF059669, 0xFF34D399)
internal val ExpenseColor = palette(0xFFE11D48, 0xFFFB7185)
internal val AccentColor = palette(0xFF4F46E5, 0xFF818CF8)
/** Mismo color que `widget_background` (res/values y values-night). */
internal val BackgroundColor = palette(0xFFFFFFFF, 0xFF1E293B)

/** Colores de texto según la opacidad del fondo: con el fondo casi transparente se usa el de máximo contraste. */
internal class WidgetStyle(opacity: Int) {
    val text = TextColor
    val muted = if (opacity < 60) TextColor else MutedColor
}

/** Ancho (dp) de 3 y de 4 celdas: el widget se redimensiona de 3x2 a 4x2 y la versión estrecha recorta textos. */
private val CompactSize = DpSize(180.dp, 110.dp)
private val RegularSize = DpSize(250.dp, 110.dp)
/** Al estirarlo en alto (>= ~4 celdas) se añaden categorías y los últimos 7 días. */
private val TallCompactSize = DpSize(180.dp, 250.dp)
private val TallRegularSize = DpSize(250.dp, 250.dp)
/** Aún más alto: la gráfica crece y vuelve la línea de próximo pago. */
private val XlCompactSize = DpSize(180.dp, 380.dp)
private val XlRegularSize = DpSize(250.dp, 380.dp)

class SummaryWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(CompactSize, RegularSize, TallCompactSize, TallRegularSize, XlCompactSize, XlRegularSize))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val load = suspend { loadWidgetSummary(context.applicationContext as TrackerApp) to WidgetPrefs.opacity(context, appWidgetId) }
        val initial = load()
        provideContent {
            val (data, opacity) = rememberWidgetData(initial, load)
            WidgetContent(data, opacity)
        }
    }

    companion object {
        /** Redibuja el widget de resumen si está en la pantalla de inicio. */
        suspend fun updateIfPresent(context: Context) {
            refreshAll(context, SummaryWidget())
        }
    }
}

@Composable
private fun WidgetContent(data: WidgetSummary, opacity: Int) {
    val size = LocalSize.current
    val compact = size.width < RegularSize.width
    val tall = size.height >= TallCompactSize.height
    val style = WidgetStyle(opacity)
    GlassBox(opacity, radiusDp = 20, modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>())) {
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(if (tall) 12.dp else 14.dp),
            verticalAlignment = Alignment.Vertical.Top,
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Text(
                    text = data.appName,
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AccentColor),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                if (!compact) Text(text = data.monthLabel, style = TextStyle(fontSize = 11.sp, color = style.muted))
            }

            Spacer(if (tall) GlanceModifier.height(10.dp) else GlanceModifier.defaultWeight())

            Column {
                Text(text = "Balance total", style = TextStyle(fontSize = 11.sp, color = style.muted))
                Text(
                    text = data.balance,
                    style = TextStyle(fontSize = if (compact) 20.sp else 22.sp, fontWeight = FontWeight.Bold, color = if (data.isNegative) ExpenseColor else style.text),
                    maxLines = 1,
                )
            }

            Spacer(if (tall) GlanceModifier.height(10.dp) else GlanceModifier.defaultWeight())

            Row(GlanceModifier.fillMaxWidth()) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(text = if (compact) "Ingresos" else "Ingresos del mes", style = TextStyle(fontSize = 10.sp, color = style.muted))
                    Text(text = data.monthIncome, style = TextStyle(fontSize = if (compact) 13.sp else 14.sp, fontWeight = FontWeight.Bold, color = IncomeColor), maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.Horizontal.End) {
                    Text(text = if (compact) "Gastos" else "Gastos del mes", style = TextStyle(fontSize = 10.sp, color = style.muted))
                    Text(text = data.monthExpenses, style = TextStyle(fontSize = if (compact) 13.sp else 14.sp, fontWeight = FontWeight.Bold, color = ExpenseColor), maxLines = 1)
                }
            }

            if (tall) {
                Spacer(GlanceModifier.height(8.dp))
                TallSection(data, style, size.width.value - 24f, barsH = if (size.height >= XlCompactSize.height) 130f else 38f)
                Spacer(GlanceModifier.defaultWeight())
            } else {
                Spacer(GlanceModifier.defaultWeight())
            }

            // Entre 250 y 380 dp de alto no cabe una línea más debajo de las barras.
            if (!tall || size.height >= XlCompactSize.height) {
                Text(
                    text = if (data.nextPayment != null) "Próximo pago: ${data.nextPayment}" else "Actualizado ${data.updatedAt}",
                    style = TextStyle(fontSize = 10.sp, color = style.muted),
                    maxLines = 1,
                )
            }
        }
    }
}

/** Categorías con más gasto, resumen de los últimos 7 días y gráfica de barras diaria. */
@Composable
private fun TallSection(data: WidgetSummary, style: WidgetStyle, widthDp: Float, barsH: Float) {
    val context = LocalContext.current
    val dark = isNight(context)
    val scale = min(context.resources.displayMetrics.density, 2f)
    val bars = remember(data.week, widthDp, barsH, dark) {
        barsBitmap((widthDp * scale).toInt(), (barsH * scale).toInt(), data.week.daily, data.week.labels, GfxColors(dark), scale)
    }

    // Columna propia: Glance admite como máximo 10 hijos por Column y el contenedor de fuera ya va lleno.
    Column(GlanceModifier.fillMaxWidth()) {
    Text("Más gastado este mes", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = style.muted), maxLines = 1)
    if (data.topCategories.isEmpty()) {
        Text("Aún no hay gastos este mes", style = TextStyle(fontSize = 11.sp, color = style.muted), maxLines = 1)
    }
    data.topCategories.forEach { cat ->
        Row(GlanceModifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Image(ImageProvider(remember(cat.color) { dotBitmap(cat.color) }), contentDescription = null, modifier = GlanceModifier.size(8.dp))
            Spacer(GlanceModifier.width(6.dp))
            Text(cat.name, style = TextStyle(fontSize = 11.sp, color = style.text), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(cat.amount, style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = style.text), maxLines = 1)
        }
    }

    Spacer(GlanceModifier.height(8.dp))
    val delta = data.week.deltaPct
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
        Text("Últimos 7 días", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = style.muted), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        Text(data.weekTotal, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = style.text), maxLines = 1)
        if (delta != null) {
            Spacer(GlanceModifier.width(6.dp))
            // Gastar más que los 7 días anteriores es lo malo para quien ahorra.
            Text(
                (if (delta > 0) "↑ " else if (delta < 0) "↓ " else "") + "${abs(delta)}%",
                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (delta > 0) ExpenseColor else if (delta < 0) IncomeColor else style.muted),
                maxLines = 1,
            )
        }
    }
    Spacer(GlanceModifier.height(4.dp))
    Image(
        ImageProvider(bars),
        contentDescription = "Gasto diario de los últimos 7 días",
        modifier = GlanceModifier.fillMaxWidth().height(barsH.dp),
        contentScale = ContentScale.FillBounds,
    )
    }
}

/**
 * Receptor del widget. Se llama `Resumen` como el widget de la versión React Native
 * (react-native-android-widget generaba `.widget.Resumen`), así al actualizar sobre esa versión el widget
 * que el usuario ya colocó en su pantalla de inicio sigue funcionando.
 */
class Resumen : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SummaryWidget()
}
