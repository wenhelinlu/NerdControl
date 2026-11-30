package com.lm.ll.nerdcontrol.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lm.ll.nerdcontrol.data.api.ApiResult
import com.lm.ll.nerdcontrol.data.api.CtrlApiClient
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.VpsInfo
import com.lm.ll.nerdcontrol.data.store.AppSettings
import com.lm.ll.nerdcontrol.data.store.ServerStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Per-server transient state: the last fetch result and any in-flight action. */
data class ServerUiState(
    val info: VpsInfo? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val invalidCredentials: Boolean = false,
    val busyAction: String? = null,
    val message: String? = null,
    /** Set once the panel answers `This action is unavailable.` for rDNS. */
    val rdnsUnavailable: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val store = ServerStore(app)
    private val api = CtrlApiClient()

    val servers: StateFlow<List<Server>> = store.servers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val settings: StateFlow<AppSettings> = store.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _states = MutableStateFlow<Map<String, ServerUiState>>(emptyMap())
    val states: StateFlow<Map<String, ServerUiState>> = _states.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast = _toast.asStateFlow()

    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            settings.collect { config ->
                refreshJob?.cancel()
                if (config.refreshSeconds > 0) {
                    refreshJob = viewModelScope.launch {
                        while (isActive) {
                            delay(config.refreshSeconds * 1000L)
                            servers.value.forEach { refresh(it.id) }
                        }
                    }
                }
            }
        }
    }

    fun stateFor(id: String): ServerUiState = _states.value[id] ?: ServerUiState()

    fun refreshAll() {
        servers.value.forEach { refresh(it.id) }
    }

    fun refresh(id: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        val current = stateFor(id)
        if (current.loading || current.busyAction != null) return
        update(id) { it.copy(loading = true, error = null, invalidCredentials = false) }
        viewModelScope.launch {
            when (val result = api.info(server)) {
                is ApiResult.Ok -> update(id) {
                    it.copy(info = result.value, loading = false, error = null, invalidCredentials = false)
                }

                is ApiResult.Err -> update(id) {
                    it.copy(
                        loading = false,
                        error = result.message,
                        invalidCredentials = result.invalidCredentials,
                        info = it.info,
                    )
                }
            }
        }
    }

    fun power(id: String, action: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        val current = stateFor(id)
        if (current.busyAction != null) return
        update(id) { it.copy(busyAction = action, error = null) }
        viewModelScope.launch {
            when (val result = api.power(server.endpoint, server.key, server.hash, action)) {
                is ApiResult.Ok -> {
                    update(id) { it.copy(busyAction = null, message = result.value) }
                    // The panel needs a moment before status reflects the new state.
                    delay(1500)
                    val server = servers.value.firstOrNull { it.id == id } ?: return@launch
                    when (val info = api.info(server)) {
                        is ApiResult.Ok -> update(id) { it.copy(info = info.value, loading = false) }
                        is ApiResult.Err -> update(id) { it.copy(error = info.message) }
                    }
                }

                is ApiResult.Err -> update(id) {
                    it.copy(busyAction = null, error = result.message, invalidCredentials = result.invalidCredentials)
                }
            }
        }
    }

    fun setRdns(id: String, ip: String, rdns: String, onDone: (Boolean, String) -> Unit) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        val current = stateFor(id)
        if (current.busyAction != null) return
        update(id) { it.copy(busyAction = "rdns", error = null) }
        viewModelScope.launch {
            when (val result = api.setRdns(server.endpoint, server.key, server.hash, ip, rdns)) {
                is ApiResult.Ok -> {
                    update(id) { it.copy(busyAction = null, message = result.value) }
                    onDone(true, result.value)
                    refresh(id)
                }

                is ApiResult.Err -> {
                    // RackNerd permanently disables rDNS on some plans. That is
                    // not a fetch failure, so it must not raise the error card;
                    // it only hides the action and shows a toast instead.
                    val unavailable = result.message.contains("unavailable", ignoreCase = true)
                    update(id) {
                        it.copy(
                            busyAction = null,
                            error = if (unavailable) it.error else result.message,
                            rdnsUnavailable = unavailable || it.rdnsUnavailable,
                        )
                    }
                    onDone(false, result.message)
                }
            }
        }
    }

    suspend fun saveServer(server: Server): Server {
        store.upsert(server)
        return server
    }

    fun deleteServer(id: String) {
        viewModelScope.launch {
            store.delete(id)
            _states.update { it - id }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { store.updateSettings(transform) }
    }

    fun showToast(message: String?) {
        _toast.value = message
    }

    fun serverById(id: String): Server? = servers.value.firstOrNull { it.id == id }

    private fun update(id: String, transform: (ServerUiState) -> ServerUiState) {
        _states.update { map ->
            map + (id to transform(map[id] ?: ServerUiState()))
        }
    }
}
