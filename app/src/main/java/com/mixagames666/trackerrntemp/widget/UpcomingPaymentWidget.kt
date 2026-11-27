package com.mixagames666.trackerrntemp.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.mixagames666.trackerrntemp.MainActivity
import com.mixagames666.trackerrntemp.R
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

class UpcomingPaymentWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TrackerApp
        app.container.legacyMigration.await() // el widget puede dibujarse antes que la app al arrancar el proceso
        applySavedCurrency(app.container.repos)
        val payments = getUpcomingPayments(app.container.repos, 30).filter { it.daysLeft >= 0 }
        provideContent { UpcomingPaymentContent(payments.getOrNull(0), payments.getOrNull(1)) }
    }

    companion object {
        /** Redibuja el widget si está en la pantalla de inicio. */
        suspend fun updateIfPresent(context: Context) {
            val ids = GlanceAppWidgetManager(context).getGlanceIds(UpcomingPaymentWidget::class.java)
            if (ids.isNotEmpty()) UpcomingPaymentWidget().updateAll(context)
        }
    }
}

@Composable
private fun UpcomingPaymentContent(next: UpcomingPayment?, after: UpcomingPayment?) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_background))
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        if (next == null) {
            Text("Sin pagos próximos", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MutedColor))
            return@Column
        }
        Text("Próximo pago", style = TextStyle(fontSize = 11.sp, color = MutedColor), maxLines = 1)
        Text(next.title, style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextColor), maxLines = 1)
        Text(next.whenAndHowMuch(), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AccentColor), maxLines = 1)
        if (after != null) {
            Spacer(GlanceModifier.height(8.dp))
            Text("Luego: ${after.title} · ${after.whenAndHowMuch()}", style = TextStyle(fontSize = 11.sp, color = MutedColor), maxLines = 1)
        }
    }
}

class UpcomingPaymentReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingPaymentWidget()
}
