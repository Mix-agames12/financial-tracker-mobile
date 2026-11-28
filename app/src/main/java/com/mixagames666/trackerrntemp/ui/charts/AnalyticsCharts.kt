package com.mixagames666.trackerrntemp.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mixagames666.trackerrntemp.domain.PieSlice
import com.mixagames666.trackerrntemp.ui.theme.hexColor

// Gráficos minimalistas de Análisis dibujados con Canvas (sin ejes pesados, extremos redondeados, degradados).

/** Área con degradado vertical y el último punto marcado. */
@Composable
fun AreaSparkline(data: List<Double>, color: Color, description: String, modifier: Modifier = Modifier, height: Dp = 72.dp) {
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        if (data.isEmpty()) return@Canvas
        val pad = 6.dp.toPx()
        val max = data.max().coerceAtLeast(1e-9)
        val stepX = if (data.size > 1) (size.width - 2 * pad) / (data.size - 1) else 0f
        fun x(i: Int) = pad + i * stepX
        fun y(v: Double) = pad + (size.height - 2 * pad) * (1f - (v / max).toFloat())
        val line = Path().apply {
            moveTo(x(0), y(data[0]))
            for (i in 1 until data.size) lineTo(x(i), y(data[i]))
        }
        val area = Path().apply {
            addPath(line)
            lineTo(x(data.size - 1), size.height)
            lineTo(x(0), size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0f))))
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        val c = Offset(x(data.size - 1), y(data.last()))
        drawCircle(color.copy(alpha = 0.25f), 8.dp.toPx(), c)
        drawCircle(color, 4.dp.toPx(), c)
    }
}

/** Anillo de progreso; el tramo restante queda en un tono tenue. */
@Composable
fun ProgressRing(fraction: Float, color: Color, track: Color, description: String, modifier: Modifier = Modifier, size: Dp = 64.dp, stroke: Dp = 8.dp, content: @Composable () -> Unit = {}) {
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val d = Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), d, style = Stroke(s))
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(s / 2, s / 2), d, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Medidor semicircular; [fraction] > 1 se dibuja lleno. */
@Composable
fun SemiGauge(fraction: Float, color: Color, track: Color, description: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.width(220.dp).height(124.dp).semantics { contentDescription = description }, contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.width(220.dp).height(124.dp)) {
            val s = 18.dp.toPx()
            val d = Size(size.width - s, (size.width - s))
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 180f, 180f, false, tl, d, style = Stroke(s, cap = StrokeCap.Round))
            if (fraction > 0f) drawArc(color, 180f, 180f * fraction.coerceIn(0f, 1f), false, tl, d, style = Stroke(s, cap = StrokeCap.Round))
        }
        Box(Modifier.padding(bottom = 6.dp)) { content() }
    }
}

/**
 * Barras agrupadas (ingreso / gasto) por bucket, con scroll horizontal si no caben y un tooltip tipo pill
 * con el monto de la barra tocada.
 */
@Composable
fun GroupedBarChart(
    labels: List<String>,
    income: List<Double>,
    expense: List<Double>,
    incomeColor: Color,
    expenseColor: Color,
    labelColor: Color,
    gridColor: Color,
    pillColor: Color,
    pillTextColor: Color,
    format: (Double) -> String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = remember(labelColor) { TextStyle(color = labelColor, fontSize = 10.sp) }
    val pillStyle = remember(pillTextColor) { TextStyle(color = pillTextColor, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    var selected by remember(labels, income, expense) { mutableStateOf<Pair<Int, Boolean>?>(null) } // (bucket, esIngreso)
    val groupW = 44.dp
    BoxWithConstraints(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        val total = maxOf(maxWidth, groupW * labels.size)
        val max = maxOf(income.maxOrNull() ?: 0.0, expense.maxOrNull() ?: 0.0).coerceAtLeast(1e-9)
        val scroll = rememberScrollState()
        // Arranca en lo más reciente (a la derecha): los buckets viejos suelen estar vacíos.
        LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        Box(Modifier.horizontalScroll(scroll)) {
            Canvas(
                Modifier.width(total).height(190.dp).pointerInput(labels, income, expense) {
                    detectTapGestures { p ->
                        val gw = size.width.toFloat() / labels.size
                        val i = (p.x / gw).toInt().coerceIn(0, labels.size - 1)
                        val isInc = (p.x - i * gw) < gw / 2
                        selected = if (selected == (i to isInc)) null else (i to isInc)
                    }
                },
            ) {
                val top = 30.dp.toPx()
                val bottom = size.height - 20.dp.toPx()
                val gw = size.width / labels.size
                for (g in 0..2) {
                    val y = top + (bottom - top) * g / 2f
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                val barW = (gw * 0.28f).coerceAtMost(14.dp.toPx())
                val r = CornerRadius(barW / 2)
                fun bar(x: Float, v: Double, c: Color, dim: Boolean) {
                    val h = ((bottom - top) * (v / max)).toFloat().coerceAtLeast(if (v > 0) barW else 0f)
                    if (h > 0f) drawRoundRect(if (dim) c.copy(alpha = 0.45f) else c, Offset(x, bottom - h), Size(barW, h), r)
                }
                labels.forEachIndexed { i, label ->
                    val cx = gw * i + gw / 2
                    val sel = selected?.first == i
                    bar(cx - barW - 1.dp.toPx(), income[i], incomeColor, selected != null && !(sel && selected?.second == true))
                    bar(cx + 1.dp.toPx(), expense[i], expenseColor, selected != null && !(sel && selected?.second == false))
                    val l = measurer.measure(label, labelStyle)
                    drawText(l, topLeft = Offset(cx - l.size.width / 2f, bottom + 4.dp.toPx()))
                }
                selected?.let { (i, isInc) ->
                    val v = (if (isInc) income else expense)[i]
                    val l = measurer.measure(format(v), pillStyle)
                    val w = l.size.width + 16.dp.toPx()
                    val h = l.size.height + 8.dp.toPx()
                    val cx = gw * i + gw / 2 + (if (isInc) -barW / 2 - 1.dp.toPx() else barW / 2 + 1.dp.toPx())
                    val x = (cx - w / 2).coerceIn(0f, size.width - w)
                    val barTop = bottom - ((bottom - top) * (v / max)).toFloat()
                    val y = (barTop - h - 6.dp.toPx()).coerceAtLeast(0f)
                    drawRoundRect(pillColor, Offset(x, y), Size(w, h), CornerRadius(h / 2))
                    drawText(l, topLeft = Offset(x + 8.dp.toPx(), y + 4.dp.toPx()))
                }
            }
        }
    }
}

/** Dona con el total al centro (el contenido lo pone quien llama). */
@Composable
fun DonutChart(slices: List<PieSlice>, track: Color, description: String, modifier: Modifier = Modifier, size: Dp = 150.dp, center: @Composable () -> Unit) {
    val colors = remember(slices) { slices.map { hexColor(it.color) } }
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = 22.dp.toPx()
            val tl = Offset(s / 2, s / 2)
            val d = Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, tl, d, style = Stroke(s))
            val total = slices.sumOf { it.population }
            if (total > 0) {
                var start = -90f
                val gap = if (slices.size > 1) 3f else 0f
                slices.forEachIndexed { i, sl ->
                    val sweep = (sl.population / total * 360).toFloat()
                    drawArc(colors[i], start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, tl, d, style = Stroke(s))
                    start += sweep
                }
            }
        }
        center()
    }
}

/** Barra apilada horizontal única; cada tramo proporcional a su peso. */
@Composable
fun StackedBar(slices: List<PieSlice>, description: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)).semantics { contentDescription = description }) {
        val total = slices.sumOf { it.population }
        slices.forEach { sl ->
            if (sl.population > 0 && total > 0) {
                Box(Modifier.weight((sl.population / total).toFloat()).height(16.dp).background(hexColor(sl.color)))
                Spacer(Modifier.width(2.dp))
            }
        }
    }
}
