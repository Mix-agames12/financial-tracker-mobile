package com.mixagames666.trackerrntemp.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.mixagames666.trackerrntemp.TrackerApp
import com.mixagames666.trackerrntemp.ui.components.AppButton
import com.mixagames666.trackerrntemp.ui.components.ButtonVariant
import com.mixagames666.trackerrntemp.ui.theme.AppTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Configuración de un widget (la comparten todos): opacidad del fondo con vista previa en vivo y,
 * en «Métrica», qué métrica seguir. Se abre al colocar el widget y con «Configurar» (mantener pulsado).
 */
class WidgetConfigActivity : ComponentActivity() {

    private val appWidgetId by lazy {
        intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Si el usuario sale sin guardar, el sistema descarta el widget recién colocado.
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()

        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className.orEmpty()
        val isMetric = provider.endsWith("MetricReceiver")
        val container = (application as TrackerApp).container

        setContent {
            AppTheme(isDark = container.theme.isDark) {
                ConfigScreen(
                    isMetric = isMetric,
                    initialOpacity = WidgetPrefs.opacity(this, appWidgetId),
                    initialMetric = WidgetPrefs.metric(this, appWidgetId),
                    onCancel = { finish() },
                    onSave = { opacity, metric -> save(provider, opacity, if (isMetric) metric else null) },
                )
            }
        }
    }

    private fun save(provider: String, opacity: Int, metric: Metric?) {
        WidgetPrefs.save(this, appWidgetId, opacity, metric)
        lifecycleScope.launch {
            val widget: GlanceAppWidget = when {
                provider.endsWith("MetricReceiver") -> MetricWidget()
                provider.endsWith("QuickActionsReceiver") -> QuickActionsWidget()
                provider.endsWith("UpcomingPaymentReceiver") -> UpcomingPaymentWidget()
                provider.endsWith("HeatmapReceiver") -> HeatmapWidget()
                else -> SummaryWidget()
            }
            runCatching { refreshWidget(this@WidgetConfigActivity, widget, GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(appWidgetId)) }
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}

@Composable
private fun ConfigScreen(isMetric: Boolean, initialOpacity: Int, initialMetric: Metric, onCancel: () -> Unit, onSave: (Int, Metric) -> Unit) {
    val colors = AppTheme.colors
    var opacity by remember { mutableFloatStateOf(initialOpacity.toFloat()) }
    var metric by remember { mutableStateOf(initialMetric) }

    Column(
        Modifier.fillMaxSize().background(colors.background).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Configurar widget", color = colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        if (isMetric) {
            Text("¿Qué quieres seguir?", color = colors.onSurfaceVariant, fontSize = 13.sp)
            Metric.entries.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { metric = m }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = metric == m, onClick = { metric = m })
                    Column(Modifier.weight(1f)) {
                        Text(m.title, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(m.description, color = colors.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
        }

        Text("Opacidad del fondo: ${opacity.roundToInt()}%", color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0f..100f)
        Text("Cuanto más transparente, más efecto de vidrio esmerilado.", color = colors.onSurfaceVariant, fontSize = 12.sp)

        GlassPreview(opacity.roundToInt())

        Spacer(Modifier.height(4.dp))
        AppButton("Guardar", onClick = { onSave(opacity.roundToInt(), metric) }, modifier = Modifier.fillMaxWidth())
        AppButton("Cancelar", onClick = onCancel, variant = ButtonVariant.Outlined, modifier = Modifier.fillMaxWidth())
    }
}

/** Vista previa en vivo: el mismo fondo de vidrio del widget sobre un fondo colorido (como un wallpaper). */
@Composable
private fun GlassPreview(opacity: Int) {
    val dark = AppTheme.isDark
    val g = remember(dark) { GfxColors(dark) }
    val density = LocalDensity.current.density
    val scale = minOf(density, 2f)
    val wDp = 220
    val hDp = 120
    val layers = remember(opacity, dark) { glassLayers((wDp * scale).toInt(), (hDp * scale).toInt(), 20 * scale, opacity, dark, scale) }
    val textColor = g.text // con poca opacidad se mantiene el color de máximo contraste del tema
    Box(
        Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFFF59E0B), Color(0xFFEC4899)))),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.height(hDp.dp).fillMaxWidth(wDp / 260f)) {
            androidx.compose.foundation.Image(layers.mask.asImageBitmap(), null, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(Color(g.surface)))
            layers.frost?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
            Column(Modifier.padding(14.dp)) {
                Text("Balance total", color = Color(textColor), fontSize = 11.sp)
                Text("$2,450.00", color = Color(textColor), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
