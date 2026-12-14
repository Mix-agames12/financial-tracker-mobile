package com.mixagames666.trackerrntemp.widget

import android.content.Context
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
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.mixagames666.trackerrntemp.MainActivity
import com.mixagames666.trackerrntemp.TrackerApp
import com.mixagames666.trackerrntemp.util.Time
import com.mixagames666.trackerrntemp.util.applySavedCurrency
import com.mixagames666.trackerrntemp.util.formatCurrency
import com.mixagames666.trackerrntemp.util.formatDateShort
import kotlin.math.min

// Widget «Mapa de gastos»: los últimos 30 días como el recuadro de commits de GitHub (más intenso = más gasto),
// con el día de más gasto, el de menos y cuántos días no se gastó nada.

private data class HeatmapData(val days: List<DaySpend>, val most: DaySpend?, val least: DaySpend?, val zeroDays: Int, val total: String)

private suspend fun loadHeatmap(app: TrackerApp): HeatmapData {
    app.container.legacyMigration.await()
    applySavedCurrency(app.container.repos)
    val days = dailySpend(app.container.repos.expenses.getAll(), Time.today())
    val spent = days.filter { it.amount > 0 }
    return HeatmapData(
        days = days,
        most = spent.maxByOrNull { it.amount },
        least = spent.minByOrNull { it.amount }?.takeIf { spent.size > 1 },
        zeroDays = days.size - spent.size,
        total = formatCurrency(days.sumOf { it.amount }),
    )
}

class HeatmapWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val load = suspend { loadHeatmap(context.applicationContext as TrackerApp) to WidgetPrefs.opacity(context, appWidgetId) }
        val initial = load()
        provideContent {
            val (data, opacity) = rememberWidgetData(initial, load)
            HeatmapContent(data, opacity)
        }
    }

    companion object {
        suspend fun updateIfPresent(context: Context) {
            refreshAll(context, HeatmapWidget())
        }
    }
}

private fun DaySpend.label() = "${formatDateShort(date.toString())} · ${formatCurrency(amount)}"

@Composable
private fun HeatmapContent(data: HeatmapData, opacity: Int) {
    val size = LocalSize.current
    val context = LocalContext.current
    val style = WidgetStyle(opacity)
    // Con 3 o más celdas de ancho los textos van a la derecha del mapa; más estrecho, sólo el mapa.
    val withSide = size.width >= 220.dp
    val pad = 12.dp
    val gridW = (if (withSide) min(size.width.value * 0.45f, 150f) else size.width.value - pad.value * 2)
    val gridH = size.height.value - pad.value * 2 - 20f
    val dark = isNight(context)
    val scale = min(context.resources.displayMetrics.density, 2f)
    val grid = remember(data.days, gridW, gridH, dark) {
        heatmapBitmap((gridW * scale).toInt(), (gridH * scale).toInt(), data.days, GfxColors(dark), scale)
    }
    GlassBox(opacity, radiusDp = 20, modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>())) {
        Column(GlanceModifier.fillMaxSize().padding(pad)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Text("Gastos · 30 días", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = style.muted), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                if (withSide) Text(data.total, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = style.text), maxLines = 1)
            }
            Spacer(GlanceModifier.height(6.dp))
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                Image(
                    ImageProvider(grid),
                    contentDescription = "Mapa de calor del gasto diario de los últimos 30 días",
                    modifier = GlanceModifier.width(gridW.dp).fillMaxHeight(),
                    contentScale = ContentScale.Fit,
                )
                if (withSide) {
                    Spacer(GlanceModifier.width(10.dp))
                    Column(GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                        Text("Más gasto", style = TextStyle(fontSize = 10.sp, color = style.muted), maxLines = 1)
                        Text(data.most?.label() ?: "Sin gastos", style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ExpenseColor), maxLines = 1)
                        Spacer(GlanceModifier.height(4.dp))
                        Text("Menos gasto", style = TextStyle(fontSize = 10.sp, color = style.muted), maxLines = 1)
                        Text(data.least?.label() ?: "—", style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IncomeColor), maxLines = 1)
                        Spacer(GlanceModifier.height(4.dp))
                        Text("${data.zeroDays} días sin gastar", style = TextStyle(fontSize = 10.sp, color = style.text), maxLines = 1)
                    }
                }
            }
        }
    }
}

class HeatmapReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HeatmapWidget()
}
