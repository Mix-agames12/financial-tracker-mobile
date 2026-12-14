package com.mixagames666.trackerrntemp.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

// Dibujo de los widgets con Bitmap + Canvas: fondo «vidrio», anillos, barras, hatch y sparklines.

internal fun isNight(c: Context) =
    (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/** Colores de los gráficos (Int ARGB), resueltos para el tema vigente al dibujar. */
internal class GfxColors(val dark: Boolean) {
    val accent = 0xFF6063EA.toInt() // primario de la app
    val accentSoft = 0xFFA5B4FC.toInt()
    val good = if (dark) 0xFF34D399.toInt() else 0xFF059669.toInt()
    val bad = if (dark) 0xFFFB7185.toInt() else 0xFFE11D48.toInt()
    val text = if (dark) 0xFFF1F5F9.toInt() else 0xFF0F172A.toInt()
    val muted = if (dark) 0xFF94A3B8.toInt() else 0xFF475569.toInt()
    val surface = if (dark) 0xFF1E293B.toInt() else 0xFFFFFFFF.toInt()
    val track = withAlpha(muted, 0.28f)
}

internal fun withAlpha(color: Int, a: Float) = Color.argb((a.coerceIn(0f, 1f) * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))

private fun newBitmap(w: Int, h: Int) = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)

private fun paint(color: Int, style: Paint.Style = Paint.Style.FILL, stroke: Float = 0f) =
    Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; this.style = style; strokeWidth = stroke }

// ---------------------------------------------------------------- fondo «vidrio»

internal class GlassLayers(val mask: Bitmap, val frost: Bitmap?)

/**
 * Fondo del widget. Android no deja desenfocar el wallpaper detrás de un AppWidget (RemoteViews no tiene
 * backdrop blur y leer el wallpaper exige permisos), así que el «vidrio esmerilado» se simula: cuanto menos
 * opaco, más intensa la capa [frost] (brillo diagonal + grano + borde claro).
 * `mask` es blanca con alpha = opacidad y se tiñe con el color de fondo del tema (día/noche).
 */
internal fun glassLayers(widthPx: Int, heightPx: Int, radiusPx: Float, opacity: Int, dark: Boolean, density: Float): GlassLayers {
    val w = widthPx.coerceAtLeast(1)
    val h = heightPx.coerceAtLeast(1)
    val op = opacity.coerceIn(0, 100) / 100f
    val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())

    val mask = newBitmap(w, h)
    Canvas(mask).drawRoundRect(rect, radiusPx, radiusPx, paint(Color.argb((op * 255).roundToInt(), 255, 255, 255)))
    if (op >= 1f) return GlassLayers(mask, null)

    val t = 1f - op // intensidad del escarchado: crece al bajar la opacidad
    val raw = newBitmap(w, h)
    val rnd = Random(7)
    val grain = (if (dark) 26 else 44) * t
    raw.setPixels(IntArray(w * h) { (rnd.nextFloat() * grain).toInt() shl 24 or 0xFFFFFF }, 0, w, 0, 0, w, h)
    val sheen = (if (dark) 0.16f else 0.50f) * t
    Canvas(raw).drawRect(
        rect,
        Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), withAlpha(Color.WHITE, sheen), withAlpha(Color.WHITE, sheen * 0.3f), Shader.TileMode.CLAMP) },
    )

    val frost = newBitmap(w, h)
    val c = Canvas(frost)
    c.drawRoundRect(rect, radiusPx, radiusPx, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) })
    val bw = density.coerceAtLeast(1f)
    val inset = bw / 2
    c.drawRoundRect(RectF(inset, inset, w - inset, h - inset), radiusPx - inset, radiusPx - inset, paint(withAlpha(Color.WHITE, if (dark) 0.22f else 0.55f), Paint.Style.STROKE, bw))
    raw.recycle()
    return GlassLayers(mask, frost)
}

/** Contenedor con el fondo de vidrio (opacidad 0–100) a tamaño completo; el contenido va encima. */
@Composable
internal fun GlassBox(opacity: Int, radiusDp: Int, modifier: GlanceModifier = GlanceModifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val size = LocalSize.current
    val dark = isNight(context)
    val density = context.resources.displayMetrics.density
    val scale = min(density, 2f) // los bitmaps de RemoteViews pesan: se limita la resolución
    val layers = remember(size, opacity, dark) {
        glassLayers((size.width.value * scale).toInt(), (size.height.value * scale).toInt(), radiusDp * scale, opacity, dark, scale)
    }
    Box(modifier.fillMaxSize()) {
        Image(ImageProvider(layers.mask), null, GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.tint(BackgroundColor))
        layers.frost?.let { Image(ImageProvider(it), null, GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        content()
    }
}

// ---------------------------------------------------------------- gráficos

/** Rayas diagonales dentro de [area] (esquinas redondeadas) a partir de x = [from]. */
private fun hatch(c: Canvas, area: RectF, radius: Float, from: Float, color: Int, density: Float) {
    c.save()
    c.clipPath(Path().apply { addRoundRect(area, radius, radius, Path.Direction.CW) })
    c.clipRect(from, area.top, area.right, area.bottom)
    val p = paint(color, Paint.Style.STROKE, 1.3f * density)
    val step = 5f * density
    var x = area.left - area.height()
    while (x < area.right) {
        c.drawLine(x, area.bottom, x + area.height(), area.top, p)
        x += step
    }
    c.restore()
}

/** Arco grueso de medio círculo (progreso 0..1; >1 = excedido, en rojo) con un texto opcional en el centro. */
internal fun gaugeBitmap(w: Int, h: Int, fraction: Float, g: GfxColors, density: Float, text: String?): Bitmap {
    val bmp = newBitmap(w, h)
    val c = Canvas(bmp)
    val stroke = min(h * 0.3f, w * 0.14f).coerceAtLeast(5f * density)
    val r = max(min(w / 2f, h.toFloat()) - stroke / 2, 1f)
    val cx = w / 2f
    val cy = h - stroke / 2
    val oval = RectF(cx - r, cy - r, cx + r, cy + r)
    fun arc(color: Int, sweep: Float) = c.drawArc(oval, 180f, sweep, false, paint(color, Paint.Style.STROKE, stroke).apply { strokeCap = Paint.Cap.ROUND })
    arc(g.track, 180f)
    if (fraction > 0f) arc(if (fraction > 1f) g.bad else g.accent, (180f * min(fraction, 1f)).coerceAtLeast(2f))
    if (text != null) {
        val tp = paint(g.text).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; textSize = min(r * 0.36f, 11f * density) }
        c.drawText(text, cx, cy - stroke * 0.1f, tp)
    }
    return bmp
}

/** Barras redondeadas (la última, «hoy», resaltada) con etiquetas opcionales debajo. */
internal fun barsBitmap(w: Int, h: Int, values: List<Double>, labels: List<String>?, g: GfxColors, density: Float): Bitmap {
    val bmp = newBitmap(w, h)
    val c = Canvas(bmp)
    val labelH = if (labels != null) 12f * density else 0f
    val chartH = h - labelH - 2f * density
    val n = values.size.coerceAtLeast(1)
    val gap = w / (n * 3.2f)
    val barW = (w - gap * (n - 1)) / n
    val peak = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val lp = paint(g.muted).apply { textAlign = Paint.Align.CENTER; textSize = 9f * density }
    values.forEachIndexed { i, v ->
        val left = i * (barW + gap)
        val barH = max((v / peak).toFloat() * chartH, 3f * density)
        val last = i == values.lastIndex
        val color = when {
            v <= 0.0 -> withAlpha(g.muted, 0.35f)
            last -> g.accent
            else -> withAlpha(g.accent, 0.5f)
        }
        c.drawRoundRect(RectF(left, chartH - barH, left + barW, chartH), barW / 2.5f, barW / 2.5f, paint(color))
        labels?.getOrNull(i)?.let {
            lp.color = if (last) g.text else g.muted
            lp.typeface = if (last) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            c.drawText(it, left + barW / 2, h - 1.5f * density, lp)
        }
    }
    return bmp
}

/**
 * Barra horizontal: tramos (fracción, color) desde la izquierda; si se indica [hatchColor], el resto se
 * rellena con rayas diagonales (la parte «por alcanzar»).
 */
internal fun segmentBarBitmap(w: Int, h: Int, segments: List<Pair<Float, Int>>, hatchColor: Int?, g: GfxColors, density: Float): Bitmap {
    val bmp = newBitmap(w, h)
    val c = Canvas(bmp)
    val bh = (h * 0.55f).coerceIn(8f * density, 20f * density)
    val area = RectF(0f, (h - bh) / 2, w.toFloat(), (h + bh) / 2)
    val radius = bh / 2
    c.drawRoundRect(area, radius, radius, paint(g.track))
    c.save()
    c.clipPath(Path().apply { addRoundRect(area, radius, radius, Path.Direction.CW) })
    var x = 0f
    segments.forEach { (f, color) ->
        val right = min(x + f.coerceIn(0f, 1f) * w, w.toFloat())
        if (right > x) c.drawRect(x, area.top, right, area.bottom, paint(color))
        x = right
    }
    c.restore()
    if (hatchColor != null && x < w) hatch(c, area, radius, x, hatchColor, density)
    return bmp
}

/** Línea de tendencia con relleno suave y un punto marcado en el último valor. */
internal fun sparklineBitmap(w: Int, h: Int, values: List<Double>, g: GfxColors, density: Float): Bitmap {
    val bmp = newBitmap(w, h)
    val c = Canvas(bmp)
    if (values.size < 2) return bmp
    val pad = 5f * density
    val lo = values.min()
    val span = (values.max() - lo).takeIf { it > 0 } ?: 1.0
    val pts = values.mapIndexed { i, v ->
        val y = if (values.max() == lo) h / 2f else pad + (1f - ((v - lo) / span).toFloat()) * (h - 2 * pad)
        (pad + i * (w - 2 * pad) / (values.size - 1)) to y
    }
    val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.first, p.second) else lineTo(p.first, p.second) } }
    val fill = Path(line).apply { lineTo(pts.last().first, h.toFloat()); lineTo(pts.first().first, h.toFloat()); close() }
    c.drawPath(fill, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), withAlpha(g.accent, 0.30f), withAlpha(g.accent, 0f), Shader.TileMode.CLAMP) })
    c.drawPath(line, paint(g.accent, Paint.Style.STROKE, 2f * density).apply { strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND })
    val (lx, ly) = pts.last()
    c.drawCircle(lx, ly, 4.5f * density, paint(g.accent))
    c.drawCircle(lx, ly, 2f * density, paint(g.surface))
    return bmp
}

/** Cuadrícula de puntos: los llenos son el % alcanzado; los demás llevan rayas diagonales (hatch). */
internal fun dotsBitmap(w: Int, h: Int, fraction: Float, g: GfxColors, density: Float): Bitmap {
    val bmp = newBitmap(w, h)
    val c = Canvas(bmp)
    val cols = 10
    val rows = if (h >= 30 * density) 3 else 2
    val cell = min(w / cols.toFloat(), h / rows.toFloat())
    val r = cell * 0.34f
    val x0 = (w - cell * cols) / 2
    val y0 = (h - cell * rows) / 2
    val filled = (fraction.coerceIn(0f, 1f) * cols * rows).roundToInt()
    val hp = paint(g.muted, Paint.Style.STROKE, 1.2f * density)
    for (i in 0 until cols * rows) {
        val cx = x0 + (i % cols + 0.5f) * cell
        val cy = y0 + (i / cols + 0.5f) * cell
        if (i < filled) {
            c.drawCircle(cx, cy, r, paint(g.accent))
        } else {
            c.drawCircle(cx, cy, r, paint(g.track))
            c.save()
            c.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
            c.drawLine(cx - r, cy + r, cx + r, cy - r, hp)
            c.drawLine(cx - r, cy + r * 0.2f, cx - r * 0.2f, cy - r, hp)
            c.drawLine(cx + r * 0.2f, cy + r, cx + r, cy - r * 0.2f, hp)
            c.restore()
        }
    }
    return bmp
}

/** Punto de color (categoría) de 8dp. */
internal fun dotBitmap(color: Int): Bitmap {
    val bmp = newBitmap(24, 24)
    Canvas(bmp).drawCircle(12f, 12f, 11f, paint(color))
    return bmp
}

/**
 * Mapa de calor estilo GitHub: una columna por semana y una fila por día (lunes arriba); cada celda se pinta
 * con el rojo de gasto, más intenso cuanto más se gastó ese día. Hoy lleva borde.
 */
internal fun heatmapBitmap(w: Int, h: Int, days: List<DaySpend>, g: GfxColors, density: Float): Bitmap {
    val bmp = newBitmap(w, h)
    if (days.isEmpty()) return bmp
    val c = Canvas(bmp)
    val firstRow = days.first().date.dayOfWeek.value - 1 // 0 = lunes
    val cols = (firstRow + days.size + 6) / 7
    val labelW = 12f * density
    val cell = min((w - labelW) / cols, h / 7f)
    val gap = cell * 0.18f
    val r = cell * 0.22f
    val x0 = labelW + ((w - labelW) - cell * cols) / 2
    val y0 = (h - cell * 7) / 2
    val lp = paint(g.muted).apply { textSize = min(9f * density, cell * 0.7f); textAlign = Paint.Align.LEFT }
    listOf(0 to "L", 2 to "X", 4 to "V", 6 to "D").forEach { (row, t) ->
        c.drawText(t, 0f, y0 + row * cell + cell / 2 + lp.textSize / 3, lp)
    }
    val peak = days.maxOf { it.amount }
    val alphas = floatArrayOf(0f, 0.30f, 0.52f, 0.76f, 1f)
    days.forEachIndexed { i, d ->
        val idx = firstRow + i
        val left = x0 + (idx / 7) * cell
        val top = y0 + (idx % 7) * cell
        val rect = RectF(left + gap / 2, top + gap / 2, left + cell - gap / 2, top + cell - gap / 2)
        val level = spendLevel(d.amount, peak)
        c.drawRoundRect(rect, r, r, paint(if (level == 0) g.track else withAlpha(g.bad, alphas[level])))
        if (i == days.lastIndex) c.drawRoundRect(rect, r, r, paint(g.text, Paint.Style.STROKE, 1.2f * density))
    }
    return bmp
}
