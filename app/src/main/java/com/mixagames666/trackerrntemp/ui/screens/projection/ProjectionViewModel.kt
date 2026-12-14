package com.mixagames666.trackerrntemp.ui.screens.projection

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mixagames666.trackerrntemp.AppContainer
import com.mixagames666.trackerrntemp.domain.Projection
import com.mixagames666.trackerrntemp.domain.ProjectionCheck
import com.mixagames666.trackerrntemp.domain.loadProjection
import com.mixagames666.trackerrntemp.domain.projectionChecks
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Estado de ProjectionScreen: horizonte, prorrateo de anuales y la proyección calculada en el teléfono. */
class ProjectionViewModel(private val container: AppContainer) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = true,
        val horizon: Int = 3,
        val prorate: Boolean = false,
        val projection: Projection? = null,
        val checks: List<ProjectionCheck> = emptyList(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = _state.value.copy(prorate = container.repos.settings.get().projectionProrateAnnual == true)
            reload()
        }
        // Marcar un movimiento como extraordinario (o cualquier escritura) recalcula al instante.
        viewModelScope.launch {
            container.store.changes.drop(1).collectLatest {
                delay(150)
                reload()
            }
        }
    }

    private suspend fun reload() {
        try {
            val s = _state.value
            val p = loadProjection(container.repos, s.horizon, s.prorate)
            _state.value = _state.value.copy(projection = p, checks = projectionChecks(container.repos))
        } catch (e: Exception) {
            Log.e("ProjectionViewModel", "No se pudo calcular la proyección", e)
        } finally {
            _state.value = _state.value.copy(isLoading = false)
        }
    }

    fun setHorizon(h: Int) {
        _state.value = _state.value.copy(horizon = h)
        viewModelScope.launch { reload() }
    }

    fun setProrate(value: Boolean) {
        _state.value = _state.value.copy(prorate = value)
        viewModelScope.launch {
            container.repos.settings.save { it.copy(projectionProrateAnnual = value) }
            reload()
        }
    }
}
