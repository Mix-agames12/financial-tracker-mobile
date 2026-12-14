package com.mixagames666.trackerrntemp.ui.screens.loans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mixagames666.trackerrntemp.AppContainer
import com.mixagames666.trackerrntemp.data.Account
import com.mixagames666.trackerrntemp.data.Receivable
import com.mixagames666.trackerrntemp.domain.ReceivableForm
import com.mixagames666.trackerrntemp.domain.ReceivableMode
import com.mixagames666.trackerrntemp.domain.buildReceivable
import com.mixagames666.trackerrntemp.domain.collectReceivable
import com.mixagames666.trackerrntemp.domain.isCollected
import com.mixagames666.trackerrntemp.domain.nextQuota
import com.mixagames666.trackerrntemp.domain.owed
import com.mixagames666.trackerrntemp.domain.pending
import com.mixagames666.trackerrntemp.ui.components.AlertButton
import com.mixagames666.trackerrntemp.ui.components.AlertButtonStyle
import com.mixagames666.trackerrntemp.ui.components.Alerts
import com.mixagames666.trackerrntemp.ui.components.AppButton
import com.mixagames666.trackerrntemp.ui.components.AppCard
import com.mixagames666.trackerrntemp.ui.components.AppTextField
import com.mixagames666.trackerrntemp.ui.components.BottomSheet
import com.mixagames666.trackerrntemp.ui.components.ButtonVariant
import com.mixagames666.trackerrntemp.ui.components.Chip
import com.mixagames666.trackerrntemp.ui.components.ChipRow
import com.mixagames666.trackerrntemp.ui.components.ChipScrollRow
import com.mixagames666.trackerrntemp.ui.components.DatePickerSheet
import com.mixagames666.trackerrntemp.ui.components.DetailGrid
import com.mixagames666.trackerrntemp.ui.components.DetailItem
import com.mixagames666.trackerrntemp.ui.components.FieldKeyboard
import com.mixagames666.trackerrntemp.ui.components.FieldLabel
import com.mixagames666.trackerrntemp.ui.components.FormColumn
import com.mixagames666.trackerrntemp.ui.components.Ionicon
import com.mixagames666.trackerrntemp.ui.components.ToastManager
import com.mixagames666.trackerrntemp.ui.components.touchableOpacity
import com.mixagames666.trackerrntemp.ui.theme.AppTheme
import com.mixagames666.trackerrntemp.util.JsCompat
import com.mixagames666.trackerrntemp.util.formatCurrency
import com.mixagames666.trackerrntemp.util.formatDate
import com.mixagames666.trackerrntemp.util.getCurrencySymbol
import com.mixagames666.trackerrntemp.util.toAmountInput
import kotlinx.coroutines.launch

// Sección «Por cobrar» de Préstamos: dinero que otros le deben al usuario (préstamo en cuotas o cuenta dividida).

private const val CASH = "Efectivo"

private fun Receivable.summary(): String = buildString {
    if (mode == ReceivableMode.SPLIT) append("Cuenta de ${formatCurrency(totalAmount)} dividida entre $people")
    else append(if (installments > 1) "$collectedInstallments de $installments cuotas" else "Un solo pago")
    if (detail.isNotEmpty()) append(" · $detail")
}

@Composable
fun ReceivablesSection(container: AppContainer, accounts: List<Account>) {
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    val rev by container.store.changes.collectAsState()
    var items by remember { mutableStateOf(emptyList<Receivable>()) }
    LaunchedEffect(rev) { items = container.repos.receivables.getAll().sortedBy { it.isCollected } }

    var selected by remember { mutableStateOf<Receivable?>(null) }
    var editing by remember { mutableStateOf<Receivable?>(null) }
    var isFormOpen by remember { mutableStateOf(false) }
    var isDateOpen by remember { mutableStateOf(false) }

    // Formulario
    var person by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(ReceivableMode.INSTALLMENTS) }
    var total by remember { mutableStateOf("") }
    var people by remember { mutableStateOf("2") }
    var installments by remember { mutableStateOf("1") }
    var dueDate by remember { mutableStateOf("") }

    // Cobro
    var collectAmount by remember { mutableStateOf("") }
    var collectAccount by remember { mutableStateOf(CASH) }

    fun openForm(r: Receivable?) {
        editing = r
        person = r?.person.orEmpty()
        detail = r?.detail.orEmpty()
        mode = r?.mode ?: ReceivableMode.INSTALLMENTS
        total = toAmountInput(r?.totalAmount)
        people = (r?.people ?: 2).toString()
        installments = (r?.installments ?: 1).toString()
        dueDate = r?.nextDueDate.orEmpty()
        selected = null
        isFormOpen = true
    }

    fun openDetail(r: Receivable) {
        selected = r
        collectAmount = toAmountInput(r.nextQuota)
        collectAccount = CASH
    }

    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "POR COBRAR", fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
            color = colors.onSurfaceVariant, modifier = Modifier.weight(1f),
        )
        Text(
            "+ Registrar cobro", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.primaryText,
            modifier = Modifier.touchableOpacity(onClickLabel = "Registrar cobro") { openForm(null) }.padding(8.dp),
        )
    }
    if (items.isEmpty()) {
        Text(
            "¿Prestaste dinero o dividiste una cuenta? Regístralo para saber cuánto te deben y cuándo te pagan.",
            fontSize = 13.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 16.dp),
        )
    }
    items.forEach { r ->
        Box(Modifier.touchableOpacity(role = null) { openDetail(r) }) {
            AppCard(bottomMargin = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ionicon(if (r.mode == ReceivableMode.SPLIT) "people-outline" else "hand-left-outline", 24, colors.successText)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(r.person, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(r.summary(), fontSize = 12.sp, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (r.isCollected) {
                            Text("Cobrado", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.successText)
                        } else {
                            Text(formatCurrency(r.pending), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.successText)
                            r.nextDueDate?.let { Text(formatDate(it), fontSize = 12.sp, color = colors.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }

    // ==== DETALLE / COBRO ====
    val sel = selected
    BottomSheet(visible = sel != null, onClose = { selected = null }, title = sel?.person ?: "Cobro") {
        if (sel == null) return@BottomSheet
        FormColumn {
            DetailGrid {
                val half = Modifier.fillMaxWidth(0.45f)
                DetailItem(if (sel.mode == ReceivableMode.SPLIT) "Te deben" else "Monto prestado", formatCurrency(sel.owed), half, bold = true)
                DetailItem("Pendiente", formatCurrency(sel.pending), half, valueColor = colors.successText, bold = true)
                DetailItem("Cobrado", formatCurrency(sel.collectedAmount), half)
                DetailItem("Cuotas", "${sel.collectedInstallments} de ${sel.installments}", half)
                if (sel.mode == ReceivableMode.SPLIT) DetailItem("Cuenta total", "${formatCurrency(sel.totalAmount)} entre ${sel.people}", half)
                sel.nextDueDate?.let { DetailItem("Próximo cobro pactado", formatDate(it), half) }
                if (sel.detail.isNotEmpty()) DetailItem("Detalle", sel.detail, Modifier.fillMaxWidth())
            }
            if (!sel.isCollected) {
                AppTextField(
                    "Monto que recibiste", collectAmount, { collectAmount = it },
                    keyboard = FieldKeyboard.Decimal, prefix = getCurrencySymbol(),
                )
                Column {
                    FieldLabel("¿Dónde lo recibiste?")
                    ChipScrollRow {
                        Chip(label = CASH, active = collectAccount == CASH, onClick = { collectAccount = CASH })
                        accounts.forEach { a ->
                            val ref = "${a.name} - ${a.bankName}"
                            Chip(label = "${a.name} · ${a.bankName}", active = collectAccount == ref, onClick = { collectAccount = ref })
                        }
                    }
                }
                AppButton("Registrar cobro", icon = "cash-outline", modifier = Modifier.fillMaxWidth(), onClick = {
                    val amount = JsCompat.parseFloat(collectAmount.replace(',', '.'))
                    if (amount.isNaN() || amount <= 0) {
                        Alerts.alert("Monto inválido", "Ingresa un monto mayor a 0")
                        return@AppButton
                    }
                    scope.launch {
                        val updated = collectReceivable(container.repos, sel, amount, collectAccount)
                        container.dataSync.syncAfterDataChange()
                        selected = null
                        ToastManager.show(if (updated.isCollected) "¡Deuda cobrada por completo!" else "Cobro registrado como ingreso")
                    }
                })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppButton("Eliminar", variant = ButtonVariant.Outlined, modifier = Modifier.weight(1f), onClick = {
                    Alerts.alert(
                        "Eliminar", "¿Eliminar este registro de cobro? Los ingresos ya registrados se conservan.",
                        listOf(
                            AlertButton("Cancelar", AlertButtonStyle.Cancel),
                            AlertButton("Eliminar", AlertButtonStyle.Destructive) {
                                scope.launch { container.repos.receivables.delete(sel.id); selected = null }
                            },
                        ),
                    )
                })
                AppButton("Editar", variant = ButtonVariant.Tonal, modifier = Modifier.weight(1f), onClick = { openForm(sel) })
            }
        }
    }

    // ==== FORMULARIO ====
    BottomSheet(visible = isFormOpen, onClose = { isFormOpen = false }, title = if (editing != null) "Editar cobro" else "Nuevo cobro") {
        FormColumn {
            Column {
                FieldLabel("Tipo")
                ChipRow {
                    Chip(label = "Préstamo / cuotas", active = mode == ReceivableMode.INSTALLMENTS, onClick = { mode = ReceivableMode.INSTALLMENTS })
                    Chip(label = "Cuenta dividida", active = mode == ReceivableMode.SPLIT, onClick = { mode = ReceivableMode.SPLIT })
                }
            }
            AppTextField(
                if (mode == ReceivableMode.SPLIT) "¿Con quién dividiste? *" else "¿A quién le prestaste? *", person, { person = it },
                placeholder = if (mode == ReceivableMode.SPLIT) "Ej. Ana y Luis" else "Ej. Carlos",
            )
            AppTextField("Detalle (Opcional)", detail, { detail = it }, placeholder = if (mode == ReceivableMode.SPLIT) "Ej. Cena de cumpleaños" else "Ej. Para el arriendo")
            AppTextField(
                if (mode == ReceivableMode.SPLIT) "Total de la cuenta que pagaste *" else "Monto prestado *", total, { total = it },
                keyboard = FieldKeyboard.Decimal, prefix = getCurrencySymbol(), placeholder = "Ej. 120",
            )
            if (mode == ReceivableMode.SPLIT) {
                AppTextField(
                    "Personas (contándote a ti) *", people, { people = it }, keyboard = FieldKeyboard.Number, placeholder = "Ej. 2",
                )
            }
            AppTextField(
                "Cuotas pactadas", installments, { installments = it }, keyboard = FieldKeyboard.Number, placeholder = "1 = un solo pago",
                supportingText = "Cuántos pagos mensuales acordaron (1 si te pagan todo de una vez)",
            )
            AppTextField(
                label = "Fecha pactada del próximo cobro (Opcional)", placeholder = "YYYY-MM-DD", value = dueDate,
                onValueChange = {}, onPress = { isDateOpen = true },
            )
            val preview = buildReceivable(ReceivableForm(person.ifEmpty { "-" }, detail, mode, total, people, installments, dueDate), editing).first
            if (preview != null) {
                AppCard(Modifier.fillMaxWidth(), backgroundColor = colors.surfaceContainerHighest, bottomMargin = 0.dp) {
                    Text(if (mode == ReceivableMode.SPLIT) "Te deben (la parte de los demás)" else "Te deben", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    Text(formatCurrency(preview.owed), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = colors.successText)
                    if (preview.installments > 1) {
                        Text("${preview.installments} cuotas de ${formatCurrency(preview.owed / preview.installments)}", fontSize = 14.sp, color = colors.onSurface)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppButton("Cancelar", onClick = { isFormOpen = false }, modifier = Modifier.weight(1f), variant = ButtonVariant.Outlined)
                AppButton(if (editing != null) "Actualizar" else "Guardar", modifier = Modifier.weight(1f), onClick = {
                    val (r, error) = buildReceivable(ReceivableForm(person, detail, mode, total, people, installments, dueDate), editing)
                    if (r == null) {
                        Alerts.alert("Revisa el formulario", error.orEmpty())
                        return@AppButton
                    }
                    scope.launch {
                        if (editing != null) container.repos.receivables.update(r) else container.repos.receivables.add(r)
                        isFormOpen = false
                        ToastManager.show("Cobro guardado")
                    }
                })
            }
        }
    }

    DatePickerSheet(visible = isDateOpen, onClose = { isDateOpen = false }, value = dueDate, onSelect = { dueDate = it })
}
