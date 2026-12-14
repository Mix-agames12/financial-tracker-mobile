package com.mixagames666.trackerrntemp.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Acción pedida desde el widget de accesos rápidos o una notificación: la navegación abre la pestaña y la pantalla la consume. */
object QuickAction {
    const val EXTRA = "quick_action"
    const val EXPENSE = "expense"
    const val INCOME = "income"

    /** Sólo navegación: abre la pestaña Ingresos (desde Proyección); MainTabs la consume al instante. */
    const val INCOME_TAB = "income_tab"

    /** «payment:loan-…», «payment:card-…», «payment:recurring-…»: abrir el detalle de un pago (desde su notificación). */
    const val PAYMENT_PREFIX = "payment:"

    var pending by mutableStateOf<String?>(null)
        private set

    fun request(action: String?) {
        if (action == EXPENSE || action == INCOME || action == INCOME_TAB || action?.startsWith(PAYMENT_PREFIX) == true) pending = action
    }

    /** true (y la limpia) si la acción pendiente es `action`. */
    fun consume(action: String): Boolean = (pending == action).also { if (it) pending = null }
}
