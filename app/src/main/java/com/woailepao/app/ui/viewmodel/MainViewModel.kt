package com.woailepao.app.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.woailepao.app.domain.model.RouteDefinition
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.domain.preset.PresetRoutes
import com.woailepao.app.service.SimulationController
import com.woailepao.app.service.SimulationRunningState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val runningState: SimulationRunningState,
    val availableRoutes: List<RouteDefinition> = PresetRoutes.ALL,
    val selectedTab: Int = 0,
    val hasLocationPermission: Boolean = false,
    val hasNotificationPermission: Boolean = false
) {
    val currentRoute: RouteDefinition get() = runningState.currentRoute
    val currentFrame get() = runningState.currentFrame
    val config get() = runningState.currentConfig
    val executionState get() = runningState.executionState
    val elapsedSeconds: Long get() = runningState.elapsedSeconds
    val locationStatus get() = runningState.locationStatus
    val lastInjection get() = runningState.lastInjection
    val errorMessage get() = runningState.errorMessage
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = SimulationController.getInstance(application)

    private val _selectedTab = MutableStateFlow(0)
    private val _permissions = MutableStateFlow(Pair(false, false))

    val uiState: StateFlow<MainUiState> = combine(
        controller.state,
        _selectedTab,
        _permissions
    ) { runningState, tab, (hasLocation, hasNotification) ->
        MainUiState(
            runningState = runningState,
            selectedTab = tab,
            hasLocationPermission = hasLocation,
            hasNotificationPermission = hasNotification
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(
            runningState = controller.state.value,
            selectedTab = 0,
            hasLocationPermission = false,
            hasNotificationPermission = false
        )
    )

    init {
        checkSystemPermissions()
    }

    fun checkSystemPermissions() {
        val app = getApplication<Application>()
        val fineLocation = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val notificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        _permissions.value = Pair(fineLocation, notificationGranted)
    }

    fun setTab(index: Int) {
        _selectedTab.value = index
        checkSystemPermissions()
    }

    fun start() {
        checkSystemPermissions()
        controller.start(getApplication())
    }

    fun pause() {
        controller.pause(getApplication())
    }

    fun resume() {
        checkSystemPermissions()
        controller.resume(getApplication())
    }

    fun stop() {
        controller.stop(getApplication())
    }

    fun reset() {
        controller.reset(getApplication())
    }

    fun selectRoute(route: RouteDefinition) {
        controller.setRoute(route, getApplication())
    }

    fun updateSpeed(speedKmh: Double) {
        controller.updateSpeed(speedKmh)
    }

    fun updateMode(mode: SimulationMode) {
        controller.updateMode(mode)
    }

    fun toggleJitter(enabled: Boolean) {
        controller.toggleJitter(enabled)
    }

    fun restoreSnapshot() {
        viewModelScope.launch {
            controller.restoreSavedSnapshot(getApplication())
        }
    }
}
