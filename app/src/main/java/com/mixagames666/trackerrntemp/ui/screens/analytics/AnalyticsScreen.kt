package com.mixagames666.trackerrntemp.ui.screens.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mixagames666.trackerrntemp.AppContainer
import com.mixagames666.trackerrntemp.domain.ANALYTICS_COLORS
import com.mixagames666.trackerrntemp.domain.AnalyticsPeriod
import com.mixagames666.trackerrntemp.domain.ComparisonOutcome
import com.mixagames666.trackerrntemp.domain.ComparisonResult
import com.mixagames666.trackerrntemp.domain.savingsRate
import com.mixagames666.trackerrntemp.domain.spendDelta
import com.mixagames666.trackerrntemp.domain.topWithOthers
import com.mixagames666.trackerrntemp.domain.weekdayInsight
import com.mixagames666.trackerrntemp.ui.charts.AreaSparkline
import com.mixagames666.trackerrntemp.ui.charts.DonutChart
import com.mixagames666.trackerrntemp.ui.charts.GroupedBarChart
import com.mixagames666.trackerrntemp.ui.charts.ProgressRing
import com.mixagames666.trackerrntemp.ui.charts.SemiGauge
import com.mixagames666.trackerrntemp.ui.charts.StackedBar
import com.mixagames666.trackerrntemp.ui.components.Alerts
import com.mixagames666.trackerrntemp.ui.components.AppButton
import com.mixagames666.trackerrntemp.ui.components.AppCard
import com.mixagames666.trackerrntemp.ui.components.AppTextField
import com.mixagames666.trackerrntemp.ui.components.AutoSizeText
import com.mixagames666.trackerrntemp.ui.components.BottomSheet
import com.mixagames666.trackerrntemp.ui.components.FormColumn
import com.mixagames666.trackerrntemp.ui.components.Ionicon
import com.mixagames666.trackerrntemp.ui.components.touchableOpacity
import com.mixagames666.trackerrntemp.ui.screens.appViewModel
import com.mixagames666.trackerrntemp.ui.theme.AppTheme
import com.mixagames666.trackerrntemp.ui.theme.hexColor
import com.mixagames666.trackerrntemp.ui.theme.topInset
import com.mixagames666.trackerrntemp.util.JsCompat
import com.mixagames666.trackerrntemp.util.Time
import com.mixagames666.trackerrntemp.util.formatCurrency
import com.mixagames666.trackerrntemp.util.formatPercentLocalized
import com.mixagames666.trackerrntemp.util.getMonthName
import com.mixagames666.trackerrntemp.util.jsDate
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

// Port de screens/AnalyticsScreen.tsx

private class PickerConfig(
    val title: String,
    val options: List<String>,
    val value: String,
    val onSelect: (String) -> Unit,
)

private fun pad2(n: Int) = n.toString().padStart(2, '0')

/** Los últimos 24 meses con el desborde de `Date.setMonth` (un día 31 puede repetir o saltar meses). */
private fun recentMonths(): List<String> {
    val list = mutableListOf<String>()
    var d = Time.today()
    repeat(24) {
        list.add("${d.year}-${pad2(d.monthValue)}")
        d = jsDate(d.year, d.monthValue - 2, d.dayOfMonth)
    }
    return list
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(container: AppContainer) {
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    val vm = appViewModel(container) { AnalyticsViewModel(it) }
    val ui by vm.state.collectAsState()
    val data = ui.data

    // Comparison state
    val now = Time.today()
    var compareP1 by remember { mutableStateOf("${now.year}-${pad2(now.monthValue)}") }
    var compareP2 by remember { mutableStateOf("${now.year}-${pad2(max(1, now.monthValue - 1))}") }
    var compCategory by remember { mutableStateOf("") }
    var compMethod by remember { mutableStateOf("") }
    var compIncomeSource by remember { mutableStateOf("") }
    var comparisonResult by remember { mutableStateOf<ComparisonResult?>(null) }
    val recentMonthsList = remember { recentMonths() }

    var pickerVisible by remember { mutableStateOf(false) }
    var pickerConfig by remember { mutableStateOf(PickerConfig("", emptyList(), "") {}) }

    var isInfoOpen by remember { mutableStateOf(false) }
    var infoText by remember { mutableStateOf("") }

    // useFocusEffect(…, [period])
    LaunchedEffect(ui.period) { vm.load() }

    fun showPicker(title: String, options: List<String>, value: String, onSelect: (String) -> Unit) {
        pickerConfig = PickerConfig(title, options, value, onSelect)
        pickerVisible = true
    }

    fun handleComparison() {
        scope.launch {
            when (val outcome = vm.compare(compareP1, compareP2, compCategory, compMethod, compIncomeSource)) {
                null -> Unit
                is ComparisonOutcome.Invalid -> Alerts.alert("Error", outcome.message)
                is ComparisonOutcome.Result -> comparisonResult = outcome.value
            }
        }
    }

    fun showInfo(type: String) {
        infoText = when (type) {
            "spent" -> "Suma total de todos los gastos registrados en el período seleccionado (diario: últimos 30 días, semanal: últimas 12 semanas, mensual: últimos 12 meses)."
            "saved" -> "Porcentaje de tus ingresos que no gastaste en el período: (Ingresos - Gastos) / Ingresos. Si es negativo (↓) gastaste más de lo que ingresaste y se muestra en rojo."
            else -> "Gasto promedio por día. Se calcula dividiendo el total gastado entre la cantidad de días del período."
        }
        isInfoOpen = true
    }

    val totalSpent = data?.totalSpent ?: 0.0
    val totalIncome = data?.totalIncome ?: 0.0
    val avgSpent = totalSpent / max(1, data?.periodDays ?: 1)
    val saved = totalIncome - totalSpent

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(top = topInset()),
    ) {
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
            Text("Análisis", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
        }

        PullToRefreshBox(isRefreshing = ui.refreshing, onRefresh = { vm.refresh() }, modifier = Modifier.weight(1f)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 100.dp)),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                // Toggle Period
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceContainer, RoundedCornerShape(20.dp))
                        .padding(4.dp),
                ) {
                    listOf(AnalyticsPeriod.DAILY to "Diario", AnalyticsPeriod.WEEKLY to "Semanal", AnalyticsPeriod.MONTHLY to "Mensual").forEach { (p, label) ->
                        val active = ui.period == p
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) colors.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(16.dp))
                                .touchableOpacity(role = null) { vm.setPeriod(p) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (active) colors.onPrimary else colors.onSurfaceVariant)
                        }
                    }
                }

                if (data != null) {
                    val expColor = colors.error
                    val incColor = colors.secondary
                    val delta = spendDelta(totalSpent, data.prevSpent)
                    val rate = savingsRate(totalIncome, totalSpent)

                    // Valor: responde de un vistazo «¿voy gastando más o menos que antes?», la pregunta base de quien ahorra.
                    ChartCard("Gastado", onInfo = { showInfo("spent") }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AutoSizeText(
                                formatCurrency(totalSpent), fontSize = 32.sp, color = colors.onSurface, fontWeight = FontWeight.Bold,
                                minimumScale = 0.6f, modifier = Modifier.weight(1f, fill = false),
                            )
                            if (delta != null) DeltaPill(delta)
                        }
                        Text(
                            if (delta != null) "frente al período anterior (${formatCurrency(data.prevSpent)})" else "Aún no hay un período anterior para comparar",
                            fontSize = 12.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
                        )
                        AreaSparkline(
                            data.expData, expColor,
                            "Gastos del período: total ${formatCurrency(totalSpent)}, último tramo ${formatCurrency(data.expData.lastOrNull() ?: 0.0)}",
                        )
                    }

                    // Valor: la tasa de ahorro es la métrica que mide si el usuario cumple su objetivo; el promedio diario le da una cifra accionable.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChartCard("Tasa de ahorro", onInfo = { showInfo("saved") }, modifier = Modifier.weight(1f)) {
                            val rateColor = if (rate != null && rate < 0) colors.errorText else colors.successText
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ProgressRing(
                                    fraction = (rate ?: 0.0).toFloat(), color = if (rate != null && rate < 0) colors.error else incColor,
                                    track = colors.surfaceContainerHighest,
                                    description = "Tasa de ahorro: ${rate?.let { formatPercentLocalized(it) } ?: "sin ingresos"}",
                                    size = 52.dp, stroke = 7.dp,
                                )
                                Text(
                                    rate?.let { "${if (it < 0) "↓ " else ""}${formatPercentLocalized(it)}" } ?: "—",
                                    fontSize = 20.sp, fontWeight = FontWeight.Bold, color = rateColor,
                                )
                            }
                            Text(
                                if (rate != null) "${if (saved < 0) "Déficit" else "Ahorrado"} ${formatCurrency(abs(saved))}" else "Sin ingresos en el período",
                                fontSize = 12.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                        ChartCard("Promedio diario", onInfo = { showInfo("avg") }, modifier = Modifier.weight(1f)) {
                            AutoSizeText(formatCurrency(avgSpent), fontSize = 22.sp, color = colors.onSurface, fontWeight = FontWeight.Bold, minimumScale = 0.6f, modifier = Modifier.fillMaxWidth())
                            Text("por día en ${data.periodDays} días", fontSize = 12.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                        }
                    }

                    // Valor: es el núcleo del ahorro; muestra cuánto margen queda este mes, sin importar el período elegido.
                    val goal = data.monthlyGoal
                    if (goal > 0) {
                        val used = data.monthSpent / goal
                        val over = data.monthSpent > goal
                        val gaugeColor = when {
                            used >= 1.0 -> colors.error
                            used >= 0.8 -> colors.tertiary
                            else -> incColor
                        }
                        val msg = if (!over) "Te quedan ${formatCurrency(goal - data.monthSpent)}" else "Te pasaste por ${formatCurrency(data.monthSpent - goal)}"
                        ChartCard("Límite de gastos mensual") {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                SemiGauge(
                                    fraction = used.toFloat(), color = gaugeColor, track = colors.surfaceContainerHighest,
                                    description = "Has usado ${formatPercentLocalized(used)} del límite mensual de ${formatCurrency(goal)}. $msg",
                                ) {
                                    Text("${if (over) "↑ " else ""}${formatPercentLocalized(used, 0)}", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                }
                                Text(msg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (over) colors.errorText else colors.successText, modifier = Modifier.padding(top = 8.dp))
                                Text("${formatCurrency(data.monthSpent)} de ${formatCurrency(goal)} este mes", fontSize = 12.sp, color = colors.onSurfaceVariant)
                            }
                        }
                    } else {
                        ChartCard("Límite de gastos mensual") {
                            Text("Define tu límite de gastos mensual en Configuración para ver aquí cuánto te queda cada mes.", fontSize = 14.sp, color = colors.onSurfaceVariant)
                        }
                    }

                    // Valor: muestra el flujo de caja (no solo el gasto); ahorra quien ve que sus gastos se acercan a lo que ingresa.
                    ChartCard("Ingresos vs gastos") {
                        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            LegendDot(incColor, "Ingresos")
                            LegendDot(expColor, "Gastos")
                        }
                        GroupedBarChart(
                            labels = data.labels, income = data.incData, expense = data.expData,
                            incomeColor = incColor, expenseColor = expColor,
                            labelColor = colors.onSurfaceVariant, gridColor = colors.outlineVariant.copy(alpha = 0.5f),
                            pillColor = colors.inverseSurface ?: colors.onSurface, pillTextColor = colors.inverseOnSurface ?: colors.background,
                            format = { formatCurrency(it) },
                            description = "Ingresos ${formatCurrency(totalIncome)} y gastos ${formatCurrency(totalSpent)} en el período",
                        )
                    }

                    // Valor: dice en qué se va la plata para decidir dónde recortar; top 5 + «Otros» evita ruido.
                    ChartCard("Por categoría") {
                        val slices = topWithOthers(data.pieCategory)
                        val total = slices.sumOf { it.population }
                        if (slices.isNotEmpty() && total > 0) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                DonutChart(
                                    slices, colors.surfaceContainerHighest,
                                    "Gasto por categoría, total ${formatCurrency(total)}: " + slices.joinToString { "${it.name} ${formatCurrency(it.population)}" },
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Total", fontSize = 11.sp, color = colors.onSurfaceVariant)
                                        AutoSizeText(formatCurrency(total), fontSize = 16.sp, color = colors.onSurface, fontWeight = FontWeight.Bold, minimumScale = 0.6f, modifier = Modifier.width(88.dp), textAlign = TextAlign.Center)
                                    }
                                }
                            }
                            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                slices.forEach { LegendRow(hexColor(it.color), it.name, formatCurrency(it.population), it.population / total) }
                            }
                        } else NoData()
                    }

                    // Valor: un insight de comportamiento accionable («los sábados gasto más») que ningún total deja ver.
                    ChartCard("¿Qué día gastas más?") {
                        val avgs = data.weekdayAvg
                        val insight = weekdayInsight(avgs)
                        if (insight != null) {
                            val maxAvg = avgs.max()
                            val names = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábados", "domingos")
                            val letters = listOf("L", "M", "X", "J", "V", "S", "D")
                            Row(
                                Modifier.fillMaxWidth().semantics {
                                    contentDescription = "Gasto promedio por día: " + avgs.indices.joinToString { "${names[it]} ${formatCurrency(avgs[it])}" }
                                },
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                avgs.forEachIndexed { i, v ->
                                    val top = i == insight.first
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth().height(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.surfaceContainerHighest)
                                                .background(colors.primary.copy(alpha = if (maxAvg > 0) (0.12f + 0.88f * (v / maxAvg).toFloat()) else 0f), RoundedCornerShape(10.dp)),
                                        )
                                        Text(letters[i], fontSize = 12.sp, fontWeight = if (top) FontWeight.Bold else FontWeight.Normal, color = if (top) colors.onSurface else colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                                    }
                                }
                            }
                            val pct = insight.second
                            Text(
                                if (pct < 0.05) "Gastas casi lo mismo todos los días de la semana."
                                else "Los ${names[insight.first]} gastas un ${formatPercentLocalized(pct, 0)} más que tu promedio (${formatCurrency(avgs[insight.first])} por día).",
                                fontSize = 13.sp, color = colors.onSurface, modifier = Modifier.padding(top = 12.dp),
                            )
                        } else NoData()
                    }

                    // Valor: señala los comercios concretos donde se concentra el gasto; solo aparece si el usuario los registra.
                    if (data.topEstablishments.isNotEmpty()) {
                        ChartCard("Dónde gastas") {
                            val maxVal = data.topEstablishments.maxOf { it.second }
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                data.topEstablishments.forEach { (name, v) ->
                                    Column {
                                        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(name, color = colors.onSurface, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                            Text(formatCurrency(v), color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        }
                                        ThinBar((v / maxVal).toFloat(), colors.primary)
                                    }
                                }
                            }
                        }
                    }

                    // Valor: compara de un vistazo cuánto del gasto va por efectivo/débito/crédito (el crédito es riesgo de deuda); más compacto que un pie.
                    ChartCard("Método de pago") {
                        val slices = data.pieMethod
                        val total = slices.sumOf { it.population }
                        if (slices.isNotEmpty() && total > 0) {
                            StackedBar(slices, "Método de pago: " + slices.joinToString { "${it.name} ${formatPercentLocalized(it.population / total, 0)}" })
                            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                slices.forEach { LegendRow(hexColor(it.color), it.name, formatCurrency(it.population), it.population / total) }
                            }
                        } else NoData()
                    }

                    // Valor: muestra de qué cuenta sale el dinero para vigilar saldos; se mantiene con el estilo nuevo.
                    ChartCard("Gastos por cuenta") {
                        val rows = data.byAccountExpense
                        if (rows.isNotEmpty()) {
                            val maxVal = rows.maxOf { it.second }
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                rows.forEachIndexed { i, (label, value) ->
                                    Column {
                                        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(label, color = colors.onSurface, fontSize = 14.sp)
                                            Text(formatCurrency(value), color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        }
                                        ThinBar((if (maxVal > 0) value / maxVal else 0.0).toFloat(), hexColor(ANALYTICS_COLORS[i % ANALYTICS_COLORS.size]), 10.dp)
                                    }
                                }
                            }
                        } else NoData()
                    }
                }

                // Comparison
                Column(Modifier.padding(top = 16.dp)) {
                    SectionTitle("swap-horizontal", "Comparativa mensual")

                    AppCard(cornerRadius = 20.dp) {
                        // Cada fila ya separa 16 dp: el campo no debe sumar su propio margen (espacios dobles).
                        FormColumn(spacing = 0.dp) {
                            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.weight(1f)) {
                                    AppTextField("Período 1", compareP1, {}, placeholder = "YYYY-MM", onPress = {
                                        showPicker("Seleccionar Período 1", recentMonthsList, compareP1) { compareP1 = it }
                                    })
                                }
                                Box(Modifier.weight(1f)) {
                                    AppTextField("Período 2", compareP2, {}, placeholder = "YYYY-MM", onPress = {
                                        showPicker("Seleccionar Período 2", recentMonthsList, compareP2) { compareP2 = it }
                                    })
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.weight(1f)) {
                                    AppTextField("Filtro Categoría", compCategory.ifEmpty { "Todas" }, {}, placeholder = "Todas", onPress = {
                                        showPicker("Seleccionar Categoría", listOf("Todas") + (data?.optCategories.orEmpty()), compCategory.ifEmpty { "Todas" }) {
                                            compCategory = if (it == "Todas") "" else it
                                        }
                                    })
                                }
                                Box(Modifier.weight(1f)) {
                                    AppTextField("Filtro de Pago", compMethod.ifEmpty { "Todos" }, {}, placeholder = "Todos", onPress = {
                                        showPicker("Seleccionar Método", listOf("Todos") + (data?.optMethods.orEmpty()), compMethod.ifEmpty { "Todos" }) {
                                            compMethod = if (it == "Todos") "" else it
                                        }
                                    })
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.weight(1f)) {
                                    AppTextField("Filtro de Ingresos", compIncomeSource.ifEmpty { "Todas" }, {}, placeholder = "Todas las fuentes", onPress = {
                                        showPicker("Seleccionar Ingreso", listOf("Todas") + (data?.optIncomeSources.orEmpty()), compIncomeSource.ifEmpty { "Todas" }) {
                                            compIncomeSource = if (it == "Todas") "" else it
                                        }
                                    })
                                }
                            }
                            AppButton("Comparar", onClick = { handleComparison() }, modifier = Modifier.fillMaxWidth(), icon = "analytics")

                            comparisonResult?.let { r -> ComparisonSummary(r) }
                        }
                    }
                }
            }
        }
    }

    BottomSheet(visible = isInfoOpen, onClose = { isInfoOpen = false }, title = "¿Cómo se calcula?") {
        Text(infoText, fontSize = 16.sp, lineHeight = 24.sp, color = colors.onSurface, modifier = Modifier.padding(bottom = 24.dp))
        AppButton("Entendido", onClick = { isInfoOpen = false }, modifier = Modifier.fillMaxWidth())
    }

    BottomSheet(visible = pickerVisible, onClose = { pickerVisible = false }, title = pickerConfig.title) {
        Column(
            Modifier
                .height(300.dp.coerceAtMost((pickerConfig.options.size * 55).dp))
                .verticalScroll(rememberScrollState()),
        ) {
            pickerConfig.options.forEach { opt ->
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .touchableOpacity(role = null) {
                                pickerConfig.onSelect(opt)
                                pickerVisible = false
                            }
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(opt, fontSize = 16.sp, color = if (pickerConfig.value == opt) colors.primary else colors.onSurface)
                        if (pickerConfig.value == opt) Ionicon("checkmark", 20, colors.primary)
                    }
                    HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
                }
            }
        }
    }
}

/** Tarjeta de gráfico: esquinas de 20 dp, título pequeño arriba a la izquierda y, opcional, el botón ⓘ. */
@Composable
private fun ChartCard(title: String, modifier: Modifier = Modifier, onInfo: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = AppTheme.colors
    AppCard(modifier = modifier, contentPadding = 16.dp, bottomMargin = 0.dp, cornerRadius = 20.dp) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 13.sp, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (onInfo != null) {
                Box(Modifier.touchableOpacity(onClick = onInfo).padding(2.dp)) { Ionicon("information-circle", 18, colors.onSurfaceVariant) }
            }
        }
        content()
    }
}

/** Pill de variación: flecha + % (no depende solo del color): ↑ rojo = gastó más, ↓ verde = gastó menos. */
@Composable
private fun DeltaPill(delta: Double) {
    val colors = AppTheme.colors
    val (txt, fg) = when {
        abs(delta) < 0.005 -> "= 0%" to colors.onSurfaceVariant
        delta > 0 -> "↑ ${formatPercentLocalized(delta, 0)}" to colors.errorText
        else -> "↓ ${formatPercentLocalized(-delta, 0)}" to colors.successText
    }
    Text(
        txt, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(fg.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 12.sp, color = AppTheme.colors.onSurfaceVariant)
    }
}

/** Leyenda: punto de color, nombre, monto en negrita y porcentaje. */
@Composable
private fun LegendRow(color: androidx.compose.ui.graphics.Color, name: String, amount: String, share: Double) {
    val colors = AppTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(name, fontSize = 14.sp, color = colors.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
        Text(amount, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
        Text(formatPercentLocalized(share, 0), fontSize = 12.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
    }
}

@Composable
private fun ThinBar(fraction: Float, color: androidx.compose.ui.graphics.Color, height: androidx.compose.ui.unit.Dp = 6.dp) {
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(AppTheme.colors.surfaceContainerHighest)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).background(color, RoundedCornerShape(50)))
    }
}

@Composable
private fun SectionTitle(icon: String, title: String) {
    val colors = AppTheme.colors
    Row(
        Modifier.padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Ionicon(icon, 20, colors.onSurface)
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
    }
}

@Composable
private fun NoData() {
    Text(
        "Sin datos",
        textAlign = TextAlign.Center,
        color = AppTheme.colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
    )
}

@Composable
private fun ComparisonSummary(r: ComparisonResult) {
    val colors = AppTheme.colors
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MonthBox(Modifier.weight(1f), "${getMonthName(r.m1)} ${r.y1}", r.expenses1, r.income1)
            MonthBox(Modifier.weight(1f), "${getMonthName(r.m2)} ${r.y2}", r.expenses2, r.income2)
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerHighest, RoundedCornerShape(12.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Resultado Comparativo", fontSize = 13.sp, color = colors.onSurfaceVariant, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
            val percent = JsCompat.numberToString(abs(r.diffPercent))
            Text(
                text = when {
                    r.diff > 0 -> "Has gastado más en el Período 1 respecto al Período 2.\nEl sobrecosto aumentó un $percent%."
                    r.diff < 0 -> "¡Excelente! Has ahorrado en el Período 1 frente al Período 2.\nTus gastos se redujeron un $percent%."
                    else -> "El volumen de gastos es idéntico en ambos períodos."
                },
                textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 20.sp, color = colors.onSurface,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Text(
                "${if (r.diff > 0) "+" else ""}${formatCurrency(r.diff)}",
                fontSize = 24.sp, fontWeight = FontWeight.Bold, color = if (r.diff > 0) colors.errorText else colors.successText,
            )
        }
    }
}

@Composable
private fun MonthBox(modifier: Modifier, title: String, expenses: Double, income: Double) {
    val colors = AppTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainer, RoundedCornerShape(12.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, fontSize = 12.sp, color = colors.onSurfaceVariant)
        Text(formatCurrency(expenses), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.errorText, modifier = Modifier.padding(vertical = 4.dp))
        Text("Ingreso: ${formatCurrency(income)}", fontSize = 10.sp, color = colors.onSurfaceVariant)
    }
}
