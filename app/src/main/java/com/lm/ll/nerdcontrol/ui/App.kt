package com.lm.ll.nerdcontrol.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.ui.i18n.Lang
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings
import com.lm.ll.nerdcontrol.ui.i18n.stringsFor
import com.lm.ll.nerdcontrol.ui.screens.ConsoleScreen
import com.lm.ll.nerdcontrol.ui.screens.DonateScreen
import com.lm.ll.nerdcontrol.ui.screens.ServerDetailScreen
import com.lm.ll.nerdcontrol.ui.screens.ServerEditScreen
import com.lm.ll.nerdcontrol.ui.screens.ServerListScreen
import com.lm.ll.nerdcontrol.ui.screens.SettingsScreen
import com.lm.ll.nerdcontrol.ui.theme.NerdControlTheme
import com.lm.ll.nerdcontrol.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private object Routes {
    const val LIST = "list"
    const val ADD = "edit"
    const val EDIT = "edit/{serverId}"
    const val DETAIL = "detail/{serverId}"
    const val CONSOLE = "console"
    const val SETTINGS = "settings"
    const val DONATE = "donate"

    fun edit(id: String?) = if (id == null) ADD else "edit/$id"

    fun detail(id: String) = "detail/$id"
}

@Composable
fun NerdControlApp(vm: MainViewModel = viewModel()) {
    // Null means DataStore has not emitted yet. Keeping that apart from
    // `emptyList()` stops the first frame from flashing "No servers yet" on a
    // cold start before the stored list has been read.
    val loadedServers by vm.servers
        .map<List<Server>, List<Server>?> { it }
        .collectAsStateWithLifecycle(initialValue = null)
    val servers = loadedServers.orEmpty()
    val loaded = loadedServers != null
    val settings by vm.settings.collectAsStateWithLifecycle()
    val states by vm.states.collectAsStateWithLifecycle()
    val snapshots by vm.snapshots.collectAsStateWithLifecycle()
    val osCatalog by vm.osCatalog.collectAsStateWithLifecycle()
    val latency by vm.latency.collectAsStateWithLifecycle()
    val latencyBusy by vm.latencyBusy.collectAsStateWithLifecycle()
    val migration by vm.migration.collectAsStateWithLifecycle()
    val migrationBusy by vm.migrationBusy.collectAsStateWithLifecycle()
    val toast by vm.toast.collectAsStateWithLifecycle()

    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (settings.theme) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    val palette = Palette.fromTag(settings.palette)

    val configuration = LocalConfiguration.current
    val language = when (Lang.fromTag(settings.language)) {
        Lang.Chinese -> Lang.Chinese
        Lang.English -> Lang.English
        Lang.System -> {
            val tag = configuration.locales[0]?.language.orEmpty()
            if (tag.startsWith("zh")) Lang.Chinese else Lang.English
        }
    }
    val strings = stringsFor(language)

    CompositionLocalProvider(LocalStrings provides strings) {
        NerdControlTheme(darkTheme = darkTheme, palette = palette) {
            val nav = rememberNavController()
            val scope = rememberCoroutineScope()
            val snackbar = remember { SnackbarHostState() }

            LaunchedEffect(toast) {
                val message = toast ?: return@LaunchedEffect
                snackbar.showSnackbar(message)
                vm.showToast(null)
            }

            // The auto-refresh timer lives here, not in MainViewModel, so it
            // follows the UI lifecycle: `repeatOnLifecycle(RESUMED)` suspends the
            // loop as soon as the app is backgrounded and restarts it on return.
            // A timer inside `viewModelScope` kept polling both panels forever,
            // which drained battery and (on KiwiVM) burned the per-account rate
            // limit for data nobody could see.
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            val refreshSeconds = settings.refreshSeconds
            val serversRef = rememberUpdatedState(servers)
            LaunchedEffect(lifecycle, refreshSeconds) {
                if (refreshSeconds <= 0) return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    while (true) {
                        delay(refreshSeconds * 1000L)
                        serversRef.value.forEach { vm.refreshServer(it) }
                    }
                }
            }

            // Refresh once when the app comes to the foreground with a stored
            // list. Without this the list keeps whatever the previous session
            // left in memory — nothing, after a process death — so every card
            // read "Unknown" until the user hit refresh by hand.
            //
            // Keyed on `loaded` so it waits for DataStore, and on the server id
            // set rather than the list contents: a refresh replaces the state
            // map and would otherwise re-trigger itself.
            val serverIds = servers.map { it.id }
            LaunchedEffect(loaded, serverIds) {
                if (!loaded) return@LaunchedEffect
                serversRef.value.forEach { vm.refreshServer(it) }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(navController = nav, startDestination = Routes.LIST) {
                    composable(Routes.LIST) {
                        ServerListScreen(
                            servers = servers,
                            loaded = loaded,
                            states = states,
                            onOpen = { nav.navigate(Routes.detail(it)) },
                            onAdd = { nav.navigate(Routes.ADD) },
                            onSettings = { nav.navigate(Routes.SETTINGS) },
                            onRefreshAll = { vm.refreshAll() },
                            onConsole = { nav.navigate(Routes.CONSOLE) },
                        )
                    }

                    composable(Routes.ADD) {
                        ServerEditScreen(
                            existing = null,
                            onBack = { nav.popBackStack() },
                            onSave = { server ->
                                scope.launch {
                                    vm.saveServer(server)
                                    // Fetch immediately using the object we just
                                    // saved. Waiting for DataStore to emit and
                                    // then looking the id up in `servers` used to
                                    // race, leaving a freshly added server at
                                    // "Unknown" until a manual refresh.
                                    vm.refreshServer(server)
                                    vm.showToast(strings.serverSaved)
                                }
                                nav.popBackStack()
                            },
                            onTestConnection = { draft ->
                                suspendCoroutine { cont ->
                                    vm.testConnection(draft) { ok, message -> cont.resume(ok to message) }
                                }
                            },
                        )
                    }

                    composable(
                        route = Routes.EDIT,
                        arguments = listOf(navArgument("serverId") { type = NavType.StringType }),
                    ) { entry ->
                        val id = entry.arguments?.getString("serverId")
                        val existing = id?.let { sid -> servers.firstOrNull { it.id == sid } }
                        ServerEditScreen(
                            existing = existing,
                            onBack = { nav.popBackStack() },
                            onSave = { server ->
                                scope.launch {
                                    vm.saveServer(server)
                                    // Fetch immediately using the object we just
                                    // saved. Waiting for DataStore to emit and
                                    // then looking the id up in `servers` used to
                                    // race, leaving a freshly added server at
                                    // "Unknown" until a manual refresh.
                                    vm.refreshServer(server)
                                    vm.showToast(strings.serverSaved)
                                }
                                nav.popBackStack()
                            },
                            onTestConnection = { draft ->
                                suspendCoroutine { cont ->
                                    vm.testConnection(draft) { ok, message -> cont.resume(ok to message) }
                                }
                            },
                        )
                    }

                    composable(
                        route = Routes.DETAIL,
                        arguments = listOf(navArgument("serverId") { type = NavType.StringType }),
                    ) { entry ->
                        val id = entry.arguments?.getString("serverId").orEmpty()
                        val server = servers.firstOrNull { it.id == id }
                        if (server == null) {
                            // Either deleted, or the first frame before DataStore loads.
                            LaunchedEffect(id, servers.size) {
                                if (servers.isNotEmpty()) nav.popBackStack()
                            }
                        } else {
                            LaunchedEffect(server.id) {
                                if (vm.stateFor(server.id).info == null) vm.refresh(server.id)
                            }
                            ServerDetailScreen(
                                server = server,
                                state = states[server.id] ?: ServerUiState(),
                                snapshots = snapshots[server.id].orEmpty(),
                                osCatalog = osCatalog[server.id],
                                onBack = { nav.popBackStack() },
                                onEdit = { nav.navigate(Routes.edit(server.id)) },
                                onRefresh = { vm.refresh(server.id) },
                                onPower = { action -> vm.power(server.id, action) },
                                onSetRdns = { ip, host, done -> vm.setRdns(server.id, ip, host, done) },
                                onDelete = {
                                    vm.deleteServer(server.id)
                                    nav.popBackStack()
                                },
                                onLoadSnapshots = { vm.loadSnapshots(server.id) },
                                onCreateSnapshot = { description, done ->
                                    vm.createSnapshot(server.id, description, done)
                                },
                                onDeleteSnapshot = { vm.deleteSnapshot(server.id, it) },
                                onRestoreSnapshot = { vm.restoreSnapshot(server.id, it) },
                                onToggleSnapshotSticky = { vm.toggleSnapshotSticky(server.id, it) },
                                onLoadOsCatalog = { vm.loadOsCatalog(server.id) },
                                onReinstallOs = { vm.reinstallOs(server.id, it) },
                                onResetRootPassword = { done -> vm.resetRootPassword(server.id, done) },
                                onSetHostname = { host, done -> vm.setHostname(server.id, host, done) },
                                latency = latency[server.id],
                                latencyBusy = latencyBusy.contains(server.id),
                                onMeasureLatency = { port -> vm.measureLatency(server.id, port) },
                                migration = migration[server.id],
                                migrationBusy = migrationBusy.contains(server.id),
                                onLoadMigration = { vm.loadMigrationOptions(server.id) },
                                onMigrate = { location -> vm.migrate(server.id, location) { _, _ -> } },
                            )
                        }
                    }

                    composable(Routes.CONSOLE) {
                        ConsoleScreen(
                            servers = servers,
                            onBack = { nav.popBackStack() },
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            onBack = { nav.popBackStack() },
                            onLanguage = { lang -> vm.updateSettings { it.copy(language = lang.tag) } },
                            onTheme = { theme -> vm.updateSettings { it.copy(theme = theme) } },
                            onPalette = { value -> vm.updateSettings { it.copy(palette = value) } },
                            onRefresh = { seconds -> vm.updateSettings { it.copy(refreshSeconds = seconds) } },
                            onDonate = { nav.navigate(Routes.DONATE) },
                            onMessage = { vm.showToast(it) },
                        )
                    }

                    composable(Routes.DONATE) {
                        DonateScreen(onBack = { nav.popBackStack() })
                    }
                }

                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                )
            }
        }
    }
}
