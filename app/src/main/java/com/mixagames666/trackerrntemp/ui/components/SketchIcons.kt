package com.mixagames666.trackerrntemp.ui.components

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

/**
 * Iconos dibujados a mano (estilo «duotono»): un trazo de tinta irregular sobre una mancha de relleno desplazada,
 * como un sello mal registrado. Ambos se pintan en negro y se tiñen con el color del icono (ColorFilter.tint), así
 * la mancha queda en el mismo tono a [FILL_ALPHA] y la paleta de la app no cambia.
 *
 * Guía de dibujo (rejilla 24×24, la que usan UiSketches y CategorySketches):
 * - `ink`: sólo trazos (se dibujan con [STROKE] de grosor, puntas y uniones redondas). Líneas un poco imperfectas:
 *   curvas suaves en vez de rectas perfectas, esquinas algo redondeadas, algún extremo que no cierra del todo.
 * - `fill`: formas rellenas, simples y redondeadas, desplazadas ~1–1,5 unidades abajo-derecha respecto al dibujo,
 *   cubriendo sólo una parte (el cuerpo principal), nunca todo el contorno. Vacío si el icono es de línea.
 * - Margen de 2 unidades en los bordes; detalles pequeños (puntos, chispas) como trazos cortos.
 * - Los nombres «-outline» de Ionicons usan el mismo dibujo sin mancha: así la pestaña activa (rellena) se distingue
 *   de la inactiva (sólo trazo).
 */
internal class Sketch(val ink: String, val fill: String = "")

private const val STROKE = 1.8f
private const val FILL_ALPHA = 0.32f

object SketchIcons {
    private val all: Map<String, Sketch> by lazy { UiSketches + CategorySketches }
    private val cache = HashMap<String, ImageVector>()

    /** Vector para un nombre de Ionicons, o null si aún no hay versión dibujada a mano (se usa la fuente). */
    fun get(name: String): ImageVector? = synchronized(cache) {
        cache[name]?.let { return it }
        val outline = name.endsWith("-outline")
        val sketch = all[name.removeSuffix("-outline").removeSuffix("-sharp")] ?: return null
        build(name, sketch, withFill = !outline).also { cache[name] = it }
    }

    private fun build(name: String, sketch: Sketch, withFill: Boolean): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply {
                if (withFill && sketch.fill.isNotBlank()) {
                    addPath(PathParser().parsePathString(sketch.fill).toNodes(), fill = SolidColor(Color.Black), fillAlpha = FILL_ALPHA)
                }
                addPath(
                    PathParser().parsePathString(sketch.ink).toNodes(),
                    stroke = SolidColor(Color.Black), strokeLineWidth = STROKE,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }.build()
}
