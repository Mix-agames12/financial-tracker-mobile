package com.mixagames666.trackerrntemp.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Acción pedida desde el widget de accesos rápidos: la navegación abre la pestaña y la pantalla consume la acción. */
object QuickAction {
    const val EXTRA = "quick_action"
    const val EXPENSE = "expense"
    const val INCOME = "income"

    var pending by mutableStateOf<String?>(null)
        private set

    fun request(action: String?) {
        if (action == EXPENSE || action == INCOME) pending = action
    }

    /** true (y la limpia) si la acción pendiente es `action`. */
    fun consume(action: String): Boolean = (pending == action).also { if (it) pending = null }
}
