package com.mixagames666.trackerrntemp.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.mixagames666.trackerrntemp.MainActivity
import com.mixagames666.trackerrntemp.TrackerApp
import com.mixagames666.trackerrntemp.domain.UpcomingPayment
import com.mixagames666.trackerrntemp.domain.getUpcomingPayments
import com.mixagames666.trackerrntemp.util.applySavedCurrency
import com.mixagames666.trackerrntemp.util.formatCurrency
import com.mixagames666.trackerrntemp.util.formatDateShort

// Widget "Próximos pagos": el más cercano en grande y el siguiente en pequeño.

private fun UpcomingPayment.whenAndHowMuch(): String {
    val day = when (daysLeft) {
        0 -> "Hoy"
        1 -> "Mañana"
        else -> formatDateShort(dueDate)
    }
    return "$day · ${formatCurrency(amount)}"
}

/** 3x2 ajustado (110 dp de alto) y holgado (>= 140 dp): cambian los tamaños de letra para que nada se corte. */
private val TightSize = DpSize(180.dp, 110.dp)
private val RoomySize = DpSize(180.dp, 140.dp)

class UpcomingPaymentWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(TightSize, RoomySize))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TrackerApp
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val load = suspend {
            app.container.legacyMigration.await() // el widget puede dibujarse antes que la app al arrancar el proceso
            applySavedCurrency(app.container.repos)
            getUpcomingPayments(app.container.repos, 30).filter { it.daysLeft >= 0 } to WidgetPrefs.opacity(context, appWidgetId)
        }
        val initial = load()
        provideContent {
            val (payments, opacity) = rememberWidgetData(initial, load)
            UpcomingPaymentContent(payments.getOrNull(0), payments.getOrNull(1), opacity)
        }
    }

    companion object {
        /** Redibuja el widget si está en la pantalla de inicio. */
        suspend fun updateIfPresent(context: Context) {
            refreshAll(context, UpcomingPaymentWidget())
        }
    }
}

@Composable
private fun UpcomingPaymentContent(next: UpcomingPayment?, after: UpcomingPayment?, opacity: Int) {
    val roomy = LocalSize.current.height >= RoomySize.height
    val style = WidgetStyle(opacity)
    GlassBox(opacity, radiusDp = 20, modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>())) {
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(if (roomy) 14.dp else 12.dp),
            verticalAlignment = Alignment.Vertical.Top,
        ) {
            if (next == null) {
                Text("Próximo pago", style = TextStyle(fontSize = if (roomy) 12.sp else 10.sp, color = style.muted), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                Text("Sin pagos próximos", style = TextStyle(fontSize = if (roomy) 18.sp else 16.sp, fontWeight = FontWeight.Bold, color = style.muted), maxLines = 2)
                Spacer(GlanceModifier.defaultWeight())
                return@Column
            }
            // Título arriba a la izquierda; nombre, «día · monto» y «Luego» se reparten el resto.
            Text("Próximo pago", style = TextStyle(fontSize = if (roomy) 12.sp else 10.sp, color = style.muted), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Text(next.title, style = TextStyle(fontSize = if (roomy) 20.sp else 16.sp, fontWeight = FontWeight.Bold, color = style.text), maxLines = 2)
            Text(next.whenAndHowMuch(), style = TextStyle(fontSize = if (roomy) 15.sp else 13.sp, fontWeight = FontWeight.Bold, color = AccentColor), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            if (after != null) {
                Text("Luego: ${after.title} · ${after.whenAndHowMuch()}", style = TextStyle(fontSize = if (roomy) 11.sp else 10.sp, color = style.muted), maxLines = if (roomy) 2 else 1)
            }
        }
    }
}

class UpcomingPaymentReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingPaymentWidget()
}
