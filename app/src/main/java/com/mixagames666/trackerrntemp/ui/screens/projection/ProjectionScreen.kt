package com.mixagames666.trackerrntemp.ui.screens.projection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mixagames666.trackerrntemp.AppContainer
import com.mixagames666.trackerrntemp.domain.Confidence
import com.mixagames666.trackerrntemp.domain.MonthProjection
import com.mixagames666.trackerrntemp.domain.expenseMape
import com.mixagames666.trackerrntemp.ui.components.AppButton
import com.mixagames666.trackerrntemp.ui.components.AppCard
import com.mixagames666.trackerrntemp.ui.components.Chip
import com.mixagames666.trackerrntemp.ui.components.ChipRow
import com.mixagames666.trackerrntemp.ui.components.EmptyState
import com.mixagames666.trackerrntemp.ui.components.FieldLabel
import com.mixagames666.trackerrntemp.ui.components.Ionicon
import com.mixagames666.trackerrntemp.ui.screens.appViewModel
import com.mixagames666.trackerrntemp.ui.theme.AppTheme
import com.mixagames666.trackerrntemp.ui.theme.MoneyStyle
import com.mixagames666.trackerrntemp.util.formatCurrency
import com.mixagames666.trackerrntemp.util.formatPercentLocalized
import com.mixagames666.trackerrntemp.util.getMonthName
import kotlin.math.abs

private fun MonthProjection.title() = "${getMonthName(month.monthValue)} ${month.year}"

private fun signedPct(pct: Double) = "${if (pct >= 0) "+" else "-"}${formatPercentLocalized(abs(pct) / 100)}"

@Composable
fun ProjectionScreen(container: AppContainer, onConfigureIncome: () -> Unit) {
    val colors = AppTheme.colors
    val vm = appViewModel(container) { ProjectionViewModel(it) }
    val ui by vm.state.collectAsState()
    val p = ui.projection

    if (ui.isLoading || p == null) {
        Column(
            Modifier.fillMaxSize().background(colors.background),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(36.dp))
            Text("Calculando tu proyección…", fontSize = 14.sp, color = colors.onSurfaceVariant)
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 40.dp),
    ) {
        // Controles: horizonte y gastos anuales.
        FieldLabel("Horizonte")
        ChipRow {
            listOf(1 to "1 mes", 3 to "3 meses", 6 to "6 meses").forEach { (h, label) ->
                Chip(label = label, active = ui.horizon == h, onClick = { vm.setHorizon(h) })
            }
        }
        FieldLabel("Gastos anuales", modifier = Modifier.padding(top = 16.dp))
        ChipRow {
            Chip(label = "En su mes de cobro", active = !ui.prorate, onClick = { vm.setProrate(false) })
            Chip(label = "Prorrateados ÷12", active = ui.prorate, onClick = { vm.setProrate(true) })
        }

        // Confianza (texto + ícono, no sólo color).
        val low = p.confidence == Confidence.LOW
        val explanation = when (p.confidence) {
            Confidence.LOW -> "Menos de 1 mes de historial: solo se usan tus ingresos y gastos fijos declarados. Faltan datos de gastos variables."
            Confidence.MEDIUM -> "1–2 meses cerrados: gastos variables con promedio simple."
            Confidence.HIGH -> "3+ meses cerrados: promedio ponderado 50/30/20 sin valores atípicos."
        }
        AppCard(
            modifier = Modifier.padding(top = 16.dp),
            backgroundColor = if (low) colors.tertiaryContainer else null,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ionicon(if (low) "warning" else "shield-checkmark-outline", 20, if (low) colors.tertiaryDark else colors.primary)
                Text(
                    "Confianza: ${p.confidence.label}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (low) colors.onTertiaryContainer else colors.onSurface,
                )
            }
            Text(
                explanation,
                fontSize = 13.sp,
                color = if (low) colors.onTertiaryContainer else colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        // Arranque en frío: sin ingreso declarado no hay % de ahorro.
        if (!p.hasIncome) {
            AppCard {
                EmptyState(
                    icon = "wallet-outline",
                    title = "Sin ingreso estimado",
                    message = "Configura tu ingreso mensual estimado para calcular tu ahorro",
                    action = { AppButton(title = "Configurar ingreso", onClick = onConfigureIncome) },
                )
            }
        }

        // Mes en curso
        SectionTitle("Mes en curso · ${p.current.title()}")
        AppCard {
            val c = p.current
            Row2("Gastado hasta hoy", formatCurrency(c.spentSoFar))
            Row2("Fijos pendientes", formatCurrency(c.fixedExpenses))
            Row2("Variables estimados (resto del mes)", formatCurrency(c.variableExpenses))
            Row2("Ingresos (recibido + pendiente)", formatCurrency(c.income))
            Row2("Ahorro estimado al cierre", formatCurrency(c.savings), bold = true, valueColor = if (c.isDeficit) colors.errorText else colors.successText)
            c.savingsRate?.takeIf { p.hasIncome }?.let { Row2("Tasa de ahorro", formatPercentLocalized(it / 100)) }
        }

        // Meses futuros
        p.months.forEach { m ->
            SectionTitle(m.title())
            MonthCard(m, p.hasIncome)
        }

        // Estimado vs real
        SectionTitle("Estimado vs real")
        AppCard {
            val last = ui.checks.firstOrNull()
            if (last == null) {
                Text("Al cerrar este mes verás aquí lo estimado contra lo real.", fontSize = 14.sp, color = colors.onSurfaceVariant)
            } else {
                val dev = last.savingsDeviationPct?.let { " (${signedPct(it)})" }.orEmpty()
                Text(
                    "${getMonthName(last.month.monthValue)}: Ahorro estimado ${formatCurrency(last.estimatedSavings)} · real ${formatCurrency(last.realSavings)} · " +
                        "desviación ${formatCurrency(last.savingsDeviation)}$dev",
                    fontSize = 14.sp,
                    color = colors.onSurface,
                )
                if (ui.checks.size > 1) {
                    expenseMape(ui.checks)?.let {
                        Text(
                            "Error medio del gasto estimado: ${formatPercentLocalized(it)}",
                            fontSize = 13.sp,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }

        if (p.extraordinaryShare > 0.3) {
            Text(
                "Marcaste como extraordinarios más del 30 % de tus movimientos; revisa si algunos son en realidad gastos habituales.",
                fontSize = 12.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
        Text(
            "Todo se calcula en tu teléfono; tus datos no salen del dispositivo.",
            fontSize = 12.sp,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = AppTheme.colors.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
    )
}

@Composable
private fun Row2(label: String, value: String, bold: Boolean = false, valueColor: Color = AppTheme.colors.onSurface) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = AppTheme.colors.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Text(value, fontSize = 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = valueColor, style = MoneyStyle)
    }
}

@Composable
private fun MonthCard(m: MonthProjection, hasIncome: Boolean) {
    val colors = AppTheme.colors
    val deficit = m.isDeficit
    AppCard(
        // Fondo normal (texto legible en ambos temas); la alerta va en el borde, el ícono y el encabezado.
        borderColor = if (deficit) colors.error else null,
        borderWidth = if (deficit) 1.dp else 0.dp,
    ) {
        if (deficit) {
            val top = m.topCategories(2).map { it.first }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                Ionicon("warning", 20, colors.errorText)
                Text("Déficit de ${formatCurrency(m.deficit)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.errorText)
            }
            if (top.isNotEmpty()) {
                Text("Mayor peso: ${top.joinToString(" y ")}", fontSize = 13.sp, color = colors.onSurface, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
        Row2("Ingresos estimados", formatCurrency(m.income))
        Row2("Gastos fijos", formatCurrency(m.fixedExpenses))
        Row2("Gastos variables estimados", formatCurrency(m.variableExpenses))
        Row2("Ahorro neto proyectado", formatCurrency(m.savings), bold = true, valueColor = if (deficit) colors.errorText else colors.successText)
        m.savingsRate?.takeIf { hasIncome }?.let { Row2("Tasa de ahorro", formatPercentLocalized(it / 100)) }
        val cats = m.topCategories(3)
        if (cats.isNotEmpty()) {
            Text("Mayores categorías", fontSize = 12.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
            cats.forEach { (name, amount) -> Row2(name, formatCurrency(amount)) }
        }
    }
}
