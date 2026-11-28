package com.mixagames666.trackerrntemp.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mixagames666.trackerrntemp.MainActivity
import com.mixagames666.trackerrntemp.R
import com.mixagames666.trackerrntemp.ui.navigation.QuickAction

// Widget de accesos rápidos 1x1 / 2x1: «Gasto» e «Ingreso» abren la app directo en su formulario.

private val IconOnlySize = DpSize(57.dp, 57.dp)
private val WithLabelSize = DpSize(110.dp, 57.dp)

class QuickActionsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(IconOnlySize, WithLabelSize))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val load = suspend { WidgetPrefs.opacity(context, appWidgetId) }
        val initial = load()
        provideContent { QuickActionsContent(rememberWidgetData(initial, load)) }
    }
}

@Composable
private fun QuickActionsContent(opacity: Int) {
    // 1x1: sólo íconos (la etiqueta no cabe); 2x1: ícono + etiqueta.
    val withLabel = LocalSize.current.width >= WithLabelSize.width
    val style = WidgetStyle(opacity)
    GlassBox(opacity, radiusDp = 20) {
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            QuickButton(QuickAction.EXPENSE, "Gasto", R.drawable.ic_widget_remove, ExpenseColor, style.text, withLabel)
            QuickButton(QuickAction.INCOME, "Ingreso", R.drawable.ic_widget_add, IncomeColor, style.text, withLabel)
        }
    }
}

@Composable
private fun RowScope.QuickButton(action: String, label: String, icon: Int, tint: ColorProvider, labelColor: ColorProvider, withLabel: Boolean) {
    // Cada botón ocupa toda la altura del widget: el área táctil es la mitad de la celda como mínimo.
    Column(
        GlanceModifier
            .defaultWeight()
            .fillMaxHeight()
            .clickable(actionStartActivity<MainActivity>(actionParametersOf(ActionParameters.Key<String>(QuickAction.EXTRA) to action))),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        Image(ImageProvider(icon), contentDescription = label, modifier = GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
        if (withLabel) {
            Spacer(GlanceModifier.height(2.dp))
            Text(label, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = labelColor), maxLines = 1)
        }
    }
}

class QuickActionsReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickActionsWidget()
}
