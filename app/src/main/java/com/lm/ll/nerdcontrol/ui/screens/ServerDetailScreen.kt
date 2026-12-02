package com.lm.ll.nerdcontrol.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lm.ll.nerdcontrol.data.api.LatencyProbe
import com.lm.ll.nerdcontrol.data.api.LatencyResult
import com.lm.ll.nerdcontrol.data.api.LatencyTransport
import com.lm.ll.nerdcontrol.data.api.MigrationOptions
import com.lm.ll.nerdcontrol.data.api.MigrationTarget
import com.lm.ll.nerdcontrol.data.api.OsCatalog
import com.lm.ll.nerdcontrol.data.api.PowerAction
import com.lm.ll.nerdcontrol.data.api.Snapshot
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.Vendor
import com.lm.ll.nerdcontrol.data.model.formatBytes
import com.lm.ll.nerdcontrol.ui.ServerUiState
import com.lm.ll.nerdcontrol.ui.components.FieldRow
import com.lm.ll.nerdcontrol.ui.components.ResourceBar
import com.lm.ll.nerdcontrol.ui.components.SectionCard
import com.lm.ll.nerdcontrol.ui.components.StatusPill
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings
import com.lm.ll.nerdcontrol.ui.i18n.formatAge
import com.lm.ll.nerdcontrol.ui.i18n.rememberNow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerDetailScreen(
    server: Server,
    state: ServerUiState,
    snapshots: List<Snapshot>,
    osCatalog: OsCatalog?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    onPower: (PowerAction) -> Unit,
    onSetRdns: (String, String, (Boolean, String) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onLoadSnapshots: () -> Unit = {},
    onCreateSnapshot: (String, () -> Unit) -> Unit = { _, _ -> },
    onDeleteSnapshot: (String) -> Unit = {},
    onRestoreSnapshot: (String) -> Unit = {},
    onToggleSnapshotSticky: (String) -> Unit = {},
    onLoadOsCatalog: () -> Unit = {},
    onReinstallOs: (String) -> Unit = {},
    onResetRootPassword: ((String?, String) -> Unit) -> Unit = {},
    onSetHostname: (String, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    latency: LatencyResult? = null,
    latencyBusy: Boolean = false,
    onMeasureLatency: (Int) -> Unit = {},
    migration: MigrationOptions? = null,
    migrationBusy: Boolean = false,
    onLoadMigration: () -> Unit = {},
    onMigrate: (String) -> Unit = {},
) {
    val strings = LocalStrings.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingPower by remember { mutableStateOf<PowerAction?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    var showRaw by rememberSaveable { mutableStateOf(false) }
    var rdnsTarget by remember { mutableStateOf<String?>(null) }
    var showHostnameDialog by remember { mutableStateOf(false) }
    var showReinstall by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    val info = state.info
    val kiwi = server.vendor == Vendor.BandwagonHost

    // Snapshot state is held by the view model, so the screen has to ask for it
    // on first paint rather than fetching in composition.
    LaunchedEffect(server.id, kiwi) {
        if (kiwi) {
            onLoadSnapshots()
            onLoadOsCatalog()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = server.displayName,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = info?.hostname.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = strings.editServer)
                    }
                    IconButton(onClick = { showDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = strings.delete)
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatusPill(info?.online)
                if (state.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
                // Both panels serve cached usage, so show how old the numbers
                // are rather than letting a stale percentage look live.
                val updatedAt = info?.updatedAt
                if (updatedAt != null && updatedAt > 0L) {
                    val now = rememberNow()
                    Text(
                        text = "${strings.updated} ${formatAge(now - updatedAt, strings)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onRefresh, enabled = !state.loading) {
                    Text(strings.refresh)
                }
            }

            // A suspended VPS answers every power call with an error, so say why
            // up front instead of letting the user hammer the buttons.
            if (info?.suspended == true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = strings.suspended,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            state.error?.let { error ->
                SectionCard(
                    title = strings.failed,
                    icon = Icons.Default.Warning,
                    tint = MaterialTheme.colorScheme.error,
                ) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    if (state.invalidCredentials) {
                        Text(
                            text = strings.apiNotEnabled,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = onRefresh) { Text(strings.retry) }
                }
            }

            SectionCard(title = strings.powerActions, icon = Icons.Default.PowerSettingsNew) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PowerButton(
                        label = strings.boot,
                        icon = Icons.Default.PowerSettingsNew,
                        enabled = state.busyAction == null && info?.online != true,
                        busy = state.busyAction == PowerAction.Start.name,
                        onClick = { pendingPower = PowerAction.Start },
                        modifier = Modifier.weight(1f),
                    )
                    PowerButton(
                        label = strings.reboot,
                        icon = Icons.Default.RestartAlt,
                        enabled = state.busyAction == null,
                        busy = state.busyAction == PowerAction.Restart.name,
                        onClick = { pendingPower = PowerAction.Restart },
                        modifier = Modifier.weight(1f),
                    )
                    PowerButton(
                        label = strings.shutdown,
                        icon = Icons.Default.PowerSettingsNew,
                        enabled = state.busyAction == null && info?.online != false,
                        busy = state.busyAction == PowerAction.Stop.name,
                        onClick = { pendingPower = PowerAction.Stop },
                        modifier = Modifier.weight(1f),
                    )
                }
                // Only KiwiVM has a hard power-off. Showing it on the ctrl panel
                // would promise an immediate stop it cannot deliver.
                if (kiwi) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { pendingPower = PowerAction.Kill },
                        enabled = state.busyAction == null && info?.online != false,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.busyAction == PowerAction.Kill.name) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(strings.kill, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            SectionCard(title = strings.resources, icon = Icons.Default.CloudQueue) {
                ResourceBar(
                    label = strings.bandwidth,
                    stat = info?.bandwidth,
                )
                ResourceBar(
                    label = strings.memory,
                    stat = info?.memory,
                )
                ResourceBar(
                    label = strings.disk,
                    stat = info?.disk,
                )
                // Some machines come back with `mem` as a capacity and the
                // used/free split flattened to zero. Say so instead of leaving
                // the user staring at a bar that never moves.
                if (info?.memory != null && !info.memory.usageKnown) {
                    Text(
                        text = strings.memoryUsageHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                info?.bandwidthResetAt?.let { epoch ->
                    FieldRow(label = strings.resetDate, value = formatDate(epoch))
                }
                // Percentages here are the panel's cached sample, not a live
                // probe — say so once instead of leaving the reader to guess.
                Text(
                    text = strings.staleHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }

            SectionCard(title = strings.systemInfo, icon = Icons.Default.Info) {
                FieldRow(label = strings.os, value = info?.os)
                // The ctrl panel ignores every location flag it was probed with,
                // so this row would read "not reported" forever on the public
                // API; it stays for panels that do answer it.
                if (!info?.location.isNullOrBlank()) {
                    FieldRow(label = strings.location, value = info?.location)
                }
                if (!info?.node.isNullOrBlank()) {
                    FieldRow(label = strings.node, value = info?.node)
                }
                if (!info?.plan.isNullOrBlank()) {
                    FieldRow(label = strings.plan, value = info?.plan)
                }
                info?.sshPort?.let { port ->
                    FieldRow(label = strings.sshPort, value = port.toString())
                }
                if (!info?.loadAverage.isNullOrBlank()) {
                    FieldRow(label = strings.loadAverage, value = info?.loadAverage)
                }
                // Reverse DNS is answered only for plans that support it, so
                // the row appears once the panel actually reports a value.
                if (!info?.rdns.isNullOrBlank()) {
                    FieldRow(label = strings.rdns, value = info?.rdns)
                }
            }

            SectionCard(title = strings.ips, icon = Icons.Default.Language) {
                if (info?.ips.isNullOrEmpty()) {
                    Text(strings.notReported, color = MaterialTheme.colorScheme.outline)
                } else {
                    info.ips.forEach { ip ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ip,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            // KiwiVM states plainly whether it accepts ptr
                            // changes; on the ctrl panel the flag is unknown
                            // until an attempt fails.
                            val canEdit = info.rdnsAvailable != false && !state.rdnsUnavailable
                            if (canEdit) {
                                TextButton(onClick = { rdnsTarget = ip }) { Text(strings.setRdns) }
                            }
                        }
                    }
                }
                info?.ipv6?.takeIf { it.isNotEmpty() }?.forEach { ip ->
                    Text(
                        text = ip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (info?.rdnsAvailable == false || state.rdnsUnavailable) {
                    Text(
                        text = if (info?.rdnsAvailable == false) strings.rdnsNotAvailable else strings.rdnsUnavailable,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionCard(title = strings.latency, icon = Icons.Default.NetworkCheck) {
                LatencyBody(
                    result = latency,
                    busy = latencyBusy,
                    defaultPort = LatencyProbe.defaultPort(info?.sshPort),
                    host = info?.ips?.firstOrNull().orEmpty(),
                    onMeasure = onMeasureLatency,
                )
            }

            if (kiwi) {
                MigrationCard(
                    options = migration,
                    busy = migrationBusy,
                    onLoad = onLoadMigration,
                    onMigrate = onMigrate,
                )

                SnapshotsCard(
                    snapshots = snapshots,
                    onCreate = { description, done -> onCreateSnapshot(description, done) },
                    onRestore = onRestoreSnapshot,
                    onDelete = onDeleteSnapshot,
                    onToggleSticky = onToggleSnapshotSticky,
                    onReload = onLoadSnapshots,
                )

                SectionCard(title = strings.advanced, icon = Icons.Default.Tune) {
                    TextButton(onClick = { showHostnameDialog = true }) { Text(strings.setHostname) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                    TextButton(onClick = {
                        confirmReset = true
                    }) { Text(strings.resetRootPassword) }
                }

                SectionCard(
                    title = strings.dangerousZone,
                    icon = Icons.Default.Warning,
                    tint = MaterialTheme.colorScheme.error,
                ) {
                    Text(
                        text = strings.reinstallWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            showReinstall = true
                            onLoadOsCatalog()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(strings.reinstall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            SectionCard(title = strings.rawFields, icon = Icons.Default.Code) {
                TextButton(onClick = { showRaw = !showRaw }) {
                    Text(if (showRaw) strings.hideRawFields else strings.showRawFields)
                }
                if (showRaw) {
                    info?.fields?.forEach { (k, v) ->
                        FieldRow(label = k, value = v)
                    }
                    FieldRow(label = strings.endpoint, value = server.endpoint)
                }
            }
        }
    }

    pendingPower?.let { action ->
        val label = when (action) {
            PowerAction.Start -> strings.boot
            PowerAction.Restart -> strings.reboot
            PowerAction.Stop -> strings.shutdown
            PowerAction.Kill -> strings.kill
        }
        AlertDialog(
            onDismissRequest = { pendingPower = null },
            title = { Text(strings.powerActions) },
            text = { Text(strings.powerConfirm.format(label)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingPower = null
                    onPower(action)
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { pendingPower = null }) { Text(strings.cancel) }
            },
        )
    }

    rdnsTarget?.let { ip ->
        TextInputDialog(
            title = strings.setRdns,
            label = strings.rdns,
            placeholder = strings.rdnsHint,
            initial = info?.rdns.orEmpty(),
            keyboardType = KeyboardType.Uri,
            onDismiss = { rdnsTarget = null },
            onConfirm = { host ->
                rdnsTarget = null
                onSetRdns(ip, host) { ok, message ->
                    scope.launch {
                        val text = when {
                            ok -> strings.rdnsUpdated
                            // "This action is unavailable." is panel jargon for
                            // a plan that has rDNS switched off entirely.
                            message.contains("unavailable", ignoreCase = true) -> strings.rdnsUnavailable
                            else -> "${strings.rdnsFailed}: $message"
                        }
                        snackbar.showSnackbar(text)
                    }
                }
            },
        )
    }

    if (showHostnameDialog) {
        TextInputDialog(
            title = strings.setHostname,
            label = strings.hostname,
            placeholder = strings.hostnameHint,
            initial = info?.hostname.orEmpty(),
            keyboardType = KeyboardType.Uri,
            onDismiss = { showHostnameDialog = false },
            onConfirm = { host ->
                showHostnameDialog = false
                onSetHostname(host) { ok, message ->
                    scope.launch {
                        snackbar.showSnackbar(if (ok) message else "${strings.testFailed.format(message)}")
                    }
                }
            },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(strings.resetRootPassword) },
            text = { Text(strings.resetPasswordWarning) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onResetRootPassword { password, error ->
                        if (password != null) {
                            newPassword = password
                        } else {
                            scope.launch { snackbar.showSnackbar(error) }
                        }
                    }
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(strings.cancel) }
            },
        )
    }

    // The password is shown exactly once, in its own dialog, never in a toast:
    // a snackbar is easy to miss and cannot be copied reliably.
    newPassword?.let { password ->
        AlertDialog(
            onDismissRequest = { newPassword = null },
            title = { Text(strings.newPassword) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(password, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = strings.resetPasswordWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { newPassword = null }) { Text(strings.close) }
            },
        )
    }

    if (showReinstall) {
        AlertDialog(
            onDismissRequest = { showReinstall = false },
            title = { Text(strings.reinstall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.reinstallWarning, color = MaterialTheme.colorScheme.error)
                    osCatalog?.installed?.let {
                        Text("${strings.installedOs}: $it", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReinstall = false }) { Text(strings.cancel) }
            },
        )
    }

    // Kept outside the dialog above so the OS list stays scrollable and the
    // destructive action keeps its own confirmation.
    if (showReinstall && !osCatalog?.templates.isNullOrEmpty()) {
        ReinstallPicker(
            catalog = osCatalog!!,
            onDismiss = { showReinstall = false },
            onPick = { os ->
                showReinstall = false
                onReinstallOs(os)
            },
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(strings.confirmDeleteTitle) },
            text = { Text(strings.confirmDeleteBody) },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    onDelete()
                }) { Text(strings.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text(strings.cancel) }
            },
        )
    }

    state.message?.let { message ->
        LaunchedSnackbar(message, snackbar)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReinstallPicker(
    catalog: OsCatalog,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var selected by rememberSaveable { mutableStateOf(catalog.installed.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.reinstall) },
        text = {
            Column {
                Text(
                    text = strings.reinstallWarning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(12.dp))
                // 16 templates is too many for a Column inside an AlertDialog,
                // so the list is capped and the chosen one is echoed below.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    catalog.templates.forEach { template ->
                        FilterChip(
                            selected = selected == template,
                            onClick = { selected = template },
                            label = {
                                Text(
                                    text = template,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPick(selected) },
                enabled = selected.isNotBlank() && selected != catalog.installed,
            ) { Text(strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun SnapshotsCard(
    snapshots: List<Snapshot>,
    onCreate: (String, () -> Unit) -> Unit,
    onRestore: (String) -> Unit,
    onDelete: (String) -> Unit,
    onToggleSticky: (String) -> Unit,
    onReload: () -> Unit,
) {
    val strings = LocalStrings.current
    var creating by remember { mutableStateOf(false) }
    var description by rememberSaveable { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    SectionCard(title = strings.snapshots, icon = Icons.Default.Backup) {
        // The two actions used to be plain text buttons sitting on the same
        // baseline as the list text below, which made them look like labels.
        // They now carry a filled surface, an icon and a border so the header
        // row reads as a control strip.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (snapshots.isEmpty()) {
                    strings.snapshotEmpty
                } else {
                    strings.snapshotCount.format(snapshots.size)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = onReload,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.refresh, style = MaterialTheme.typography.labelMedium)
            }
            FilledTonalButton(
                onClick = { creating = !creating },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(
                    if (creating) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(strings.snapshotCreate, style = MaterialTheme.typography.labelMedium)
            }
        }

        if (creating) {
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(strings.snapshotDescription) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = {
                    onCreate(description) {
                        description = ""
                        creating = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.snapshotCreate)
            }
        }

        snapshots.forEach { snapshot ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = snapshot.description.ifBlank { snapshot.fileName },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    // `size` is a string in the live payload; formatBytes gets a Long.
                    text = buildString {
                        append(formatBytes(snapshot.sizeBytes))
                        snapshot.os?.let { append(" · ").append(it) }
                        if (snapshot.sticky) {
                            append(" · ").append(strings.snapshotStickyOn)
                        } else if (snapshot.purgesInSeconds > 0) {
                            append(" · ")
                                .append(strings.snapshotPurgesIn.format(snapshot.purgesInSeconds / 86400))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SnapshotAction(
                        label = strings.snapshotRestore,
                        icon = Icons.Default.Restore,
                        onClick = { pendingRestore = snapshot.fileName },
                    )
                    SnapshotAction(
                        label = if (snapshot.sticky) strings.snapshotStickyOn else strings.snapshotSticky,
                        icon = if (snapshot.sticky) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        selected = snapshot.sticky,
                        onClick = { onToggleSticky(snapshot.fileName) },
                    )
                    SnapshotAction(
                        label = strings.snapshotDelete,
                        icon = Icons.Default.Delete,
                        danger = true,
                        onClick = { pendingDelete = snapshot.fileName },
                    )
                }
            }
        }
    }

    pendingRestore?.let { fileName ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(strings.snapshotRestore) },
            text = { Text(strings.restoreConfirm) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    onRestore(fileName)
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text(strings.cancel) }
            },
        )
    }

    pendingDelete?.let { fileName ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(strings.snapshotDelete) },
            text = { Text(strings.deleteSnapshotConfirm) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDelete(fileName)
                }) { Text(strings.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    placeholder: String,
    initial: String,
    keyboardType: KeyboardType,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var value by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.trim() },
                label = { Text(label) },
                placeholder = { Text(placeholder) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = ImeAction.Done,
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value) },
                enabled = value.isNotBlank(),
            ) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun PowerButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/**
 * A per-snapshot action.
 *
 * Plain `TextButton`s read as plain text next to the row's own description, so
 * these carry a bordered surface: the affordance is the border, and [danger]
 * only changes the ink so a delete never looks like a primary action.
 */
@Composable
private fun SnapshotAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    selected: Boolean = false,
    danger: Boolean = false,
) {
    val color = when {
        danger -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)
                },
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/**
 * Datacentre migration for KiwiVM.
 *
 * The location list is fetched only on demand: `migrate/getLocations` costs an
 * API call and most visits never need it. Once loaded, the current datacentre
 * is marked and excluded from the picker — `migrate/start` to the current
 * location is not a no-op, the provider rejects it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MigrationCard(
    options: MigrationOptions?,
    busy: Boolean,
    onLoad: () -> Unit,
    onMigrate: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var pending by remember { mutableStateOf<MigrationTarget?>(null) }

    SectionCard(title = strings.migration, icon = Icons.Default.SwapHoriz) {
        Text(
            text = strings.migrationWarning,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (options == null) {
            FilledTonalButton(onClick = onLoad, enabled = !busy) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.migrationLoad)
                }
            }
            return@SectionCard
        }

        // `currentLocation` is blank on some plans even though the list is
        // populated, so say so instead of printing an empty "Current:".
        Text(
            text = options.currentLocation.ifBlank { strings.notReported }
                .let { strings.migrationCurrent.format(it) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (options.currentLocation.isBlank()) {
            Text(
                text = strings.migrationIpNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }

        val selectable = options.targets.filterNot { it.isCurrent }
        if (selectable.isEmpty()) {
            Text(
                text = strings.migrationNoTargets,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        } else {
            Text(
                text = strings.migrationTarget,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Six locations is too many for a Row but small enough that the
            // whole set can be visible at once, which the picker needs.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                selectable.forEach { target ->
                    FilterChip(
                        selected = false,
                        onClick = { pending = target },
                        enabled = !busy,
                        label = {
                            Column {
                                Text(
                                    text = target.description,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                // A multiplier other than 1 changes the monthly
                                // allowance, which the panel applies silently.
                                if (target.multiplier != 1.0) {
                                    Text(
                                        text = strings.migrationMultiplier.format(target.multiplier),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }

        if (busy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = strings.loading,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    pending?.let { target ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(strings.migration) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.migrationConfirm.format(target.description))
                    Text(
                        text = strings.migrationWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    onMigrate(target.id)
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(strings.cancel) }
            },
        )
    }
}

/** Shows a snackbar once per distinct server message. */
@Composable
private fun LaunchedSnackbar(message: String, host: SnackbarHostState) {
    LaunchedEffect(message) {
        host.showSnackbar(message)
    }
}

private fun formatDate(epochSeconds: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(epochSeconds * 1000L))

/** "142 ms", and red once it is slow enough to feel sluggish over SSH. */
private fun latencyValue(ms: Long): String = "$ms ms"

@Composable
private fun latencyColor(ms: Long): androidx.compose.ui.graphics.Color = when {
    ms < 80 -> MaterialTheme.colorScheme.primary
    ms < 180 -> MaterialTheme.colorScheme.onSurface
    else -> MaterialTheme.colorScheme.error
}

/**
 * Latency section body. Kept separate from the screen so the layout stays
 * readable and the empty/running/result states sit next to each other.
 */
@Composable
private fun LatencyBody(
    result: LatencyResult?,
    busy: Boolean,
    defaultPort: Int,
    host: String,
    onMeasure: (Int) -> Unit,
) {
    val strings = LocalStrings.current
    var portText by rememberSaveable(result?.host) { mutableStateOf(defaultPort.toString()) }
    val port = portText.toIntOrNull()
    // ICMP needs no port, so the field stays hidden until a measurement has
    // actually fallen back to TCP and the user may want a different one.
    val needsPort = result?.transport == LatencyTransport.Tcp

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (needsPort) {
            OutlinedTextField(
                value = portText,
                onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                label = { Text(strings.latencyPort) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.latencyIcmp,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = result?.host?.takeIf { it.isNotBlank() } ?: host,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FilledTonalButton(
            // With ICMP the port is irrelevant, so fall back to the default
            // rather than disabling the button on an empty hidden field.
            onClick = { onMeasure(port ?: defaultPort) },
            enabled = !busy && (!needsPort || (port != null && port in 1..65535)),
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Text(strings.latencyRun)
            }
        }
    }

    when {
        busy -> Text(
            text = strings.latencyRunning,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        result == null -> Text(
            text = strings.latencyNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        !result.reachable -> Text(
            text = strings.latencyUnreachable,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )

        else -> {
            // Each probe is a round trip, so report the distribution rather than
            // a single number that hides a bad tail.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                result.samples.forEach { sample ->
                    Text(
                        text = "$sample",
                        style = MaterialTheme.typography.bodySmall,
                        color = latencyColor(sample),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
            FieldRow(label = strings.latencyAverage, value = latencyValue(result.average))
            FieldRow(
                label = strings.latencyRange,
                value = "${result.min} / ${result.max} ms",
            )
            FieldRow(label = strings.latencyJitter, value = latencyValue(result.jitter))
            val method = if (result.transport == LatencyTransport.Icmp) strings.latencyIcmp else strings.latencyTcp
            Text(
                text = "$method · ${if (result.transport == LatencyTransport.Icmp) strings.latencyNote else strings.latencyTcpNote}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
