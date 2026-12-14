package com.mixagames666.trackerrntemp.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mixagames666.trackerrntemp.AppContainer
import com.mixagames666.trackerrntemp.domain.REMINDER_OPTIONS
import com.mixagames666.trackerrntemp.domain.setReminderDays
import com.mixagames666.trackerrntemp.ui.theme.AppTheme
import kotlinx.coroutines.launch

private fun optionLabel(days: Int) = when (days) {
    0 -> "El mismo día"
    1 -> "1 día antes"
    7 -> "1 semana antes"
    else -> "$days días antes"
}

/**
 * Avisos de un pago (préstamo, tarjeta o recurrente): se pueden marcar varios y se guardan al tocarlos.
 * [current] null = por defecto (un día antes); ninguno marcado = ese pago no avisa.
 */
@Composable
fun ReminderPicker(container: AppContainer, paymentId: String, current: List<Int>?, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var selected by remember(paymentId) { mutableStateOf(current ?: listOf(1)) }
    Column(modifier) {
        FieldLabel("Recordatorios (09:00)")
        ChipFlow {
            REMINDER_OPTIONS.forEach { d ->
                Chip(label = optionLabel(d), active = d in selected, onClick = {
                    selected = if (d in selected) selected - d else selected + d
                    val days = selected
                    scope.launch {
                        setReminderDays(container.repos, paymentId, days)
                        container.dataSync.syncAfterDataChange() // reprograma los avisos
                    }
                })
            }
        }
        if (selected.isEmpty()) {
            Text("Este pago no te avisará", fontSize = 12.sp, color = AppTheme.colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
