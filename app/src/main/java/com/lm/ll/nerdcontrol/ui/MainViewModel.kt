package com.lm.ll.nerdcontrol.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lm.ll.nerdcontrol.data.api.ApiResult
import com.lm.ll.nerdcontrol.data.api.LatencyProbe
import com.lm.ll.nerdcontrol.data.api.LatencyResult
import com.lm.ll.nerdcontrol.data.api.MigrationOptions
import com.lm.ll.nerdcontrol.data.api.OsCatalog
import com.lm.ll.nerdcontrol.data.api.PowerAction
import com.lm.ll.nerdcontrol.data.api.Snapshot
import com.lm.ll.nerdcontrol.data.api.Vendors
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.Vendor
import com.lm.ll.nerdcontrol.data.model.VpsInfo
import com.lm.ll.nerdcontrol.data.store.AppSettings
import com.lm.ll.nerdcontrol.data.store.ServerStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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

/**
 * Owns the server list and every per-server request.
 *
 * There is deliberately no auto-refresh loop in here: `viewModelScope` outlives
 * the UI, so a timer started here kept polling both panels while the app was in
 * the background — wasted battery, and on KiwiVM it burns the per-account rate
 * limit for data nobody is looking at. The timer lives in `App.kt` under
 * `repeatOnLifecycle(RESUMED)`; this class just exposes [refreshAll] / [refresh].
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val store = ServerStore(app)
    private val vendors = Vendors()

    val servers: StateFlow<List<Server>> = store.servers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val settings: StateFlow<AppSettings> = store.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _states = MutableStateFlow<Map<String, ServerUiState>>(emptyMap())
    val states: StateFlow<Map<String, ServerUiState>> = _states.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast = _toast.asStateFlow()

    /** KiwiVM-only extras, held apart from [ServerUiState] so a refresh never clears them. */
    private val _snapshots = MutableStateFlow<Map<String, List<Snapshot>>>(emptyMap())
    val snapshots = _snapshots.asStateFlow()

    private val _osCatalog = MutableStateFlow<Map<String, OsCatalog>>(emptyMap())
    val osCatalog = _osCatalog.asStateFlow()

    /** Datacentres each KiwiVM server may move to, keyed by server id. */
    private val _migration = MutableStateFlow<Map<String, MigrationOptions>>(emptyMap())
    val migration = _migration.asStateFlow()

    private val _migrationBusy = MutableStateFlow<Set<String>>(emptySet())
    val migrationBusy = _migrationBusy.asStateFlow()

    /**
     * Latency results live beside [ServerUiState] rather than inside it, so a
     * scheduled refresh does not wipe a measurement the user just ran.
     */
    private val _latency = MutableStateFlow<Map<String, LatencyResult>>(emptyMap())
    val latency = _latency.asStateFlow()

    private val _latencyBusy = MutableStateFlow<Set<String>>(emptySet())
    val latencyBusy = _latencyBusy.asStateFlow()

    fun stateFor(id: String): ServerUiState = _states.value[id] ?: ServerUiState()

    fun refreshAll() {
        servers.value.forEach { refreshServer(it) }
    }

    /**
     * Fetches one server and stores the result.
     *
     * Takes the [Server] object instead of an id so it can be called straight
     * after a save: DataStore emits the new list asynchronously, and looking the
     * id up in [servers] during that window would silently do nothing — which is
     * why a freshly added server used to sit at "Unknown" until the next manual
     * refresh.
     */
    fun refreshServer(server: Server) {
        val current = _states.value[server.id] ?: ServerUiState()
        if (current.loading || current.busyAction != null) return
        update(server.id) { it.copy(loading = true, error = null, invalidCredentials = false) }
        viewModelScope.launch {
            when (val result = vendors.forServer(server).info(server)) {
                is ApiResult.Ok -> update(server.id) {
                    it.copy(info = result.value, loading = false, error = null, invalidCredentials = false)
                }

                is ApiResult.Err -> update(server.id) {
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

    fun refresh(id: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        refreshServer(server)
    }

    fun power(id: String, action: PowerAction) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        val current = stateFor(id)
        if (current.busyAction != null) return
        update(id) { it.copy(busyAction = action.name, error = null) }
        viewModelScope.launch {
            val provider = vendors.forServer(server)
            when (val result = provider.power(server, action)) {
                is ApiResult.Ok -> {
                    update(id) { it.copy(busyAction = null, message = result.value) }
                    // Both panels take a moment before the new state is visible.
                    // Poll instead of guessing: the old fixed 1.5 s delay was a
                    // coin flip on a slow reboot.
                    var settled = false
                    repeat(6) {
                        if (!settled) {
                            delay(1000)
                            val latest = servers.value.firstOrNull { it.id == id } ?: return@repeat
                            when (val info = provider.info(latest)) {
                                is ApiResult.Ok -> {
                                    update(id) { it.copy(info = info.value, loading = false) }
                                    settled = info.value.online == expectedOnline(action)
                                }

                                is ApiResult.Err -> update(id) { it.copy(error = info.message) }
                            }
                        }
                    }
                    if (!settled) {
                        // The action was accepted but the state never flipped;
                        // fetch once more so the UI is not left mid-transition.
                        val latest = servers.value.firstOrNull { it.id == id } ?: return@launch
                        when (val info = provider.info(latest)) {
                            is ApiResult.Ok -> update(id) { it.copy(info = info.value, loading = false) }
                            is ApiResult.Err -> update(id) { it.copy(error = info.message) }
                        }
                    }
                }

                is ApiResult.Err -> update(id) {
                    it.copy(busyAction = null, error = result.message, invalidCredentials = result.invalidCredentials)
                }
            }
        }
    }

    /** The state a power action is expected to reach, so polling can stop early. */
    private fun expectedOnline(action: PowerAction): Boolean? = when (action) {
        PowerAction.Start -> true
        PowerAction.Stop, PowerAction.Kill -> false
        // A reboot returns to running, so it cannot be detected by state alone.
        PowerAction.Restart -> null
    }

    fun setRdns(id: String, ip: String, rdns: String, onDone: (Boolean, String) -> Unit) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        val current = stateFor(id)
        if (current.busyAction != null) return
        update(id) { it.copy(busyAction = "rdns", error = null) }
        viewModelScope.launch {
            val provider = vendors.forServer(server)
            when (val result = provider.setRdns(server, ip, rdns)) {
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

    // === KiwiVM-only extras =================================================
    // These are no-ops for RackNerd servers; the UI never offers them there.

    fun loadSnapshots(id: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().snapshots(server)) {
                is ApiResult.Ok -> _snapshots.update { it + (id to result.value) }
                is ApiResult.Err -> showToast(result.message)
            }
        }
    }

    fun createSnapshot(id: String, description: String, onDone: () -> Unit = {}) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().createSnapshot(server, description)) {
                is ApiResult.Ok -> {
                    showToast(result.value)
                    // Snapshot creation runs in the background on the node, so an
                    // immediate re-list may still miss it; the UI exposes a manual
                    // refresh for that reason.
                    delay(2000)
                    loadSnapshots(id)
                    onDone()
                }

                is ApiResult.Err -> showToast(result.message)
            }
        }
    }

    fun deleteSnapshot(id: String, fileName: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().deleteSnapshot(server, fileName)) {
                is ApiResult.Ok -> {
                    showToast(result.value)
                    loadSnapshots(id)
                }

                is ApiResult.Err -> showToast(result.message)
            }
        }
    }

    fun restoreSnapshot(id: String, fileName: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().restoreSnapshot(server, fileName)) {
                is ApiResult.Ok -> showToast(result.value)
                is ApiResult.Err -> showToast(result.message)
            }
        }
    }

    fun toggleSnapshotSticky(id: String, fileName: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().toggleSnapshotSticky(server, fileName)) {
                is ApiResult.Ok -> {
                    showToast(result.value)
                    loadSnapshots(id)
                }

                is ApiResult.Err -> showToast(result.message)
            }
        }
    }

    fun loadOsCatalog(id: String) {        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().availableOs(server)) {
                is ApiResult.Ok -> _osCatalog.update { it + (id to result.value) }
                is ApiResult.Err -> showToast(result.message)
            }
        }
    }

    fun reinstallOs(id: String, os: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().reinstallOs(server, os)) {
                is ApiResult.Ok -> showToast(result.value)
                is ApiResult.Err -> showToast(result.message)
            }
        }
    }

    /**
     * `migrate/getLocations`. Cached per server so reopening the card does not
     * spend another API call; the UI offers an explicit reload.
     */
    fun loadMigrationOptions(id: String) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        if (_migrationBusy.value.contains(id)) return
        _migrationBusy.update { it + id }
        viewModelScope.launch {
            when (val result = vendors.kiwi().migrationOptions(server)) {
                is ApiResult.Ok -> _migration.update { it + (id to result.value) }
                is ApiResult.Err -> showToast(result.message)
            }
            _migrationBusy.update { it - id }
        }
    }

    /**
     * `migrate/start`. Re-fetches afterwards because the IPv4 address changes,
     * which invalidates the IP list, rDNS and the latency target all at once.
     */
    fun migrate(id: String, location: String, onDone: (Boolean, String) -> Unit) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        if (_migrationBusy.value.contains(id)) return
        _migrationBusy.update { it + id }
        viewModelScope.launch {
            when (val result = vendors.kiwi().migrate(server, location)) {
                is ApiResult.Ok -> {
                    showToast(result.value)
                    onDone(true, result.value)
                    // The move runs out of band and the machine is stopped
                    // during it, so an immediate re-fetch only records the
                    // stopped state; give it a moment before asking again.
                    delay(3000)
                    refreshServer(server)
                }

                is ApiResult.Err -> {
                    showToast(result.message)
                    onDone(false, result.message)
                }
            }
            _migrationBusy.update { it - id }
        }
    }

    /**
     * Returns the new password through [onResult] only.
     *
     * It is deliberately NOT put in [toast] or the state map: a root password in
     * a snackbar is a shoulder-surfing risk, and it would also be captured by the
     * raw API console.
     */
    fun resetRootPassword(id: String, onResult: (String?, String) -> Unit) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().resetRootPassword(server)) {
                is ApiResult.Ok -> onResult(result.value, "")
                is ApiResult.Err -> onResult(null, result.message)
            }
        }
    }

    fun setHostname(id: String, hostname: String, onDone: (Boolean, String) -> Unit) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (server.vendor != Vendor.BandwagonHost) return
        viewModelScope.launch {
            when (val result = vendors.kiwi().setHostname(server, hostname)) {
                is ApiResult.Ok -> {
                    onDone(true, result.value)
                    refresh(id)
                }

                is ApiResult.Err -> onDone(false, result.message)
            }
        }
    }

    /**
     * Runs [LatencyProbe] against the server's IPv4 address on [port].
     *
     * Uses the IP from the last successful info fetch rather than the
     * hostname, because the panel's hostname is frequently `localhost…` and
     * resolving it would measure DNS, not the VPS.
     */
    fun measureLatency(id: String, port: Int? = null) {
        val server = servers.value.firstOrNull { it.id == id } ?: return
        if (_latencyBusy.value.contains(id)) return
        val info = stateFor(id).info
        val host = info?.ips?.firstOrNull()
            ?: info?.hostname?.takeIf { it.isNotBlank() && !it.startsWith("localhost") }
            ?: return
        val target = port ?: LatencyProbe.defaultPort(info?.sshPort)

        _latencyBusy.update { it + id }
        viewModelScope.launch {
            val result = LatencyProbe.measure(host = host, port = target)
            _latency.update { it + (id to result) }
            _latencyBusy.update { it - id }
        }
    }

    /** Cheap probe used by the edit screen's "Test connection" button. */
    fun testConnection(server: Server, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            when (val result = vendors.forServer(server).info(server)) {
                is ApiResult.Ok -> onResult(
                    true,
                    result.value.hostname ?: result.value.ips.firstOrNull() ?: "OK",
                )

                is ApiResult.Err -> onResult(false, result.message)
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
