package com.mixagames666.trackerrntemp.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mixagames666.trackerrntemp.domain.MonthlyRecap
import com.mixagames666.trackerrntemp.util.formatCurrency
import com.mixagames666.trackerrntemp.util.getMonthName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Resumen de fin de mes (experimental): la tarjeta se puede guardar como imagen en la galería.

/** Guarda [bitmap] en Imágenes/Financial Tracker; false si no se pudo. */
private fun saveToGallery(context: Context, bitmap: Bitmap, name: String): Boolean {
    // shortcut: en Android 9 o menos haría falta el permiso WRITE_EXTERNAL_STORAGE; pedirlo si hay usuarios con esas versiones.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Financial Tracker")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    val ok = runCatching { resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } == true }.getOrDefault(false)
    if (!ok) {
        resolver.delete(uri, null, null)
        return false
    }
    resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    return true
}

@Composable
fun MonthlyRecapSheet(recap: MonthlyRecap?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var saving by remember { mutableStateOf(false) }
    val title = recap?.let { "Tu ${getMonthName(it.month.monthValue).lowercase()}" } ?: "Resumen del mes"
    BottomSheet(visible = recap != null, onClose = onClose, title = title) {
        if (recap == null) return@BottomSheet
        Box(Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) {
            RecapCard(recap)
        }
        Spacer(Modifier.height(16.dp))
        AppButton("Guardar como imagen", icon = "image-outline", loading = saving, modifier = Modifier.fillMaxWidth(), onClick = {
            saving = true
            scope.launch {
                val bitmap = layer.toImageBitmap().asAndroidBitmap()
                val ok = withContext(Dispatchers.IO) { saveToGallery(context, bitmap, "resumen-${recap.month}") }
                saving = false
                if (ok) ToastManager.show("Guardado en tu galería (Imágenes › Financial Tracker)")
                else Alerts.alert("No se pudo guardar", "Guardar en la galería necesita Android 10 o superior.")
            }
        })
        Spacer(Modifier.height(12.dp))
        AppButton("Cerrar", variant = ButtonVariant.Outlined, modifier = Modifier.fillMaxWidth(), onClick = onClose)
    }
}

@Composable
private fun RecapCard(r: MonthlyRecap) {
    AppCard(gradient = true, bottomMargin = 0.dp) {
        Text("Resumen de ${getMonthName(r.month.monthValue)} ${r.month.year}", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        Text(
            formatCurrency(r.balance), fontSize = 30.sp, fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(if (r.balance < 0) "Gastaste más de lo que ingresó" else "Ahorrado este mes", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Ingresos", formatCurrency(r.totalIncome), Modifier.weight(1f))
            Stat("Gastos", formatCurrency(r.totalExpenses), Modifier.weight(1f))
        }
        RecapList("Dónde más gastaste", r.topCategories, "Sin gastos este mes")
        RecapList("Principales ingresos", r.topSources, "Sin ingresos este mes")
        Divider()
        Text("Pagos de deudas", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Line("Préstamos", formatCurrency(r.loansPaid))
        Line("Tarjetas de crédito", formatCurrency(r.cardsPaid))
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(vertical = 12.dp), thickness = 1.dp, color = Color.White.copy(alpha = 0.2f))

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun RecapList(title: String, items: List<Pair<String, Double>>, empty: String) {
    Divider()
    Text(title, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    if (items.isEmpty()) Line(empty, "")
    items.forEachIndexed { i, (name, amount) -> Line("${i + 1}. $name", formatCurrency(amount)) }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(label, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
