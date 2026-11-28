package com.mixagames666.trackerrntemp.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState

/** Métrica que muestra el widget «Métrica» 2x2 (la elige el usuario al configurarlo). */
enum class Metric(val key: String, val title: String, val description: String) {
    LIMIT("limit", "Límite de gastos mensual", "Qué porcentaje de tu límite llevas gastado y cuánto te queda"),
    WEEK("week", "Gasto de la semana", "Lo gastado en 7 días, por día, frente a la semana anterior"),
    SAVINGS("savings", "Ahorro del mes", "Ingresos menos gastos del mes"),
    BALANCE("balance", "Balance total", "Tu balance y cómo ha evolucionado en 30 días"),
    DEBT("debt", "Deuda activa", "Préstamos y tarjetas pendientes de pago"),
    NEXT("next", "Próximo pago", "Cuántos días faltan para tu siguiente pago");

    companion object {
        fun fromKey(key: String?): Metric = entries.firstOrNull { it.key == key } ?: LIMIT
    }
}

/** Ajustes por instancia de widget (clave por appWidgetId): opacidad del fondo y, en «Métrica», la métrica. */
object WidgetPrefs {
    private fun prefs(c: Context) = c.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE)

    /** 0–100; por defecto 100 (fondo opaco, como antes). */
    fun opacity(c: Context, appWidgetId: Int): Int = prefs(c).getInt("opacity_$appWidgetId", 100).coerceIn(0, 100)

    fun metric(c: Context, appWidgetId: Int): Metric = Metric.fromKey(prefs(c).getString("metric_$appWidgetId", null))

    fun save(c: Context, appWidgetId: Int, opacity: Int, metric: Metric?) {
        prefs(c).edit().apply {
            putInt("opacity_$appWidgetId", opacity.coerceIn(0, 100))
            if (metric != null) putString("metric_$appWidgetId", metric.key)
        }.apply()
    }

    fun clear(c: Context, ids: IntArray) {
        prefs(c).edit().apply { ids.forEach { remove("opacity_$it"); remove("metric_$it") } }.apply()
    }
}

/** Base de los receptores: al quitar un widget se borran sus ajustes. */
abstract class BaseWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetPrefs.clear(context, appWidgetIds)
    }
}

// Glance mantiene viva la sesión del widget unos segundos tras dibujarlo: en ese lapso `update()` sólo recompone y
// lo leído en provideGlance quedaría viejo. Cada actualización sube REV (estado de Glance) y el contenido recarga.
private val REV = intPreferencesKey("rev")

/** Datos del widget que se recargan con cada [refreshWidget]/[refreshAll]; [initial] es la carga de provideGlance. */
@Composable
internal fun <T> rememberWidgetData(initial: T, load: suspend () -> T): T {
    val rev = currentState(REV) ?: 0
    val firstRev = remember { rev }
    var value by remember { mutableStateOf(initial) }
    LaunchedEffect(rev) { if (rev != firstRev) value = load() }
    return value
}

internal suspend fun refreshWidget(context: Context, widget: GlanceAppWidget, id: GlanceId) {
    updateAppWidgetState(context, id) { it[REV] = (it[REV] ?: 0) + 1 }
    widget.update(context, id)
}

/** Redibuja con datos nuevos todas las instancias colocadas de [widget]. */
internal suspend fun refreshAll(context: Context, widget: GlanceAppWidget) {
    GlanceAppWidgetManager(context).getGlanceIds(widget::class.java).forEach { refreshWidget(context, widget, it) }
}
