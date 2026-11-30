package com.lm.ll.nerdcontrol.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.VpsInfo
import com.lm.ll.nerdcontrol.ui.ServerUiState
import com.lm.ll.nerdcontrol.ui.components.FieldRow
import com.lm.ll.nerdcontrol.ui.components.ResourceBar
import com.lm.ll.nerdcontrol.ui.components.SectionCard
import com.lm.ll.nerdcontrol.ui.components.StatusPill
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings
import kotlinx.coroutines.launch

private const val ACTION_BOOT = "boot"
private const val ACTION_SHUTDOWN = "shutdown"
private const val ACTION_REBOOT = "reboot"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerDetailScreen(
    server: Server,
    state: ServerUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    onPower: (String) -> Unit,
    onSetRdns: (String, String, (Boolean, String) -> Unit) -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalStrings.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingPower by remember { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    var showRaw by rememberSaveable { mutableStateOf(false) }
    var rdnsTarget by remember { mutableStateOf<String?>(null) }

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
                            text = state.info?.hostname.orEmpty(),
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
                StatusPill(state.info?.online)
                if (state.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onRefresh, enabled = !state.loading) {
                    Text(strings.refresh)
                }
            }

            state.error?.let { error ->
                SectionCard(title = strings.failed) {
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

            SectionCard(title = strings.powerActions) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PowerButton(
                        label = strings.boot,
                        icon = Icons.Default.PowerSettingsNew,
                        enabled = state.busyAction == null && state.info?.online != true,
                        busy = state.busyAction == ACTION_BOOT,
                        onClick = { pendingPower = ACTION_BOOT },
                        modifier = Modifier.weight(1f),
                    )
                    PowerButton(
                        label = strings.reboot,
                        icon = Icons.Default.RestartAlt,
                        enabled = state.busyAction == null,
                        busy = state.busyAction == ACTION_REBOOT,
                        onClick = { pendingPower = ACTION_REBOOT },
                        modifier = Modifier.weight(1f),
                    )
                    PowerButton(
                        label = strings.shutdown,
                        icon = Icons.Default.PowerSettingsNew,
                        enabled = state.busyAction == null && state.info?.online != false,
                        busy = state.busyAction == ACTION_SHUTDOWN,
                        onClick = { pendingPower = ACTION_SHUTDOWN },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            val info = state.info
            SectionCard(title = strings.resources) {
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
            }

            SectionCard(title = strings.systemInfo) {
                FieldRow(label = strings.os, value = info?.os)
                // The panel ignores every location flag it was probed with, so
                // this row would read "not reported" forever on the public API;
                // it stays for panels that do answer it.
                if (!info?.location.isNullOrBlank()) {
                    FieldRow(label = strings.location, value = info?.location)
                }
                // Reverse DNS is answered only for plans that support it, so
                // the row appears once the panel actually reports a value.
                if (!info?.rdns.isNullOrBlank()) {
                    FieldRow(label = strings.rdns, value = info?.rdns)
                }
            }

            SectionCard(title = strings.ips) {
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
                            if (!state.rdnsUnavailable) {
                                TextButton(onClick = { rdnsTarget = ip }) { Text(strings.setRdns) }
                            }
                        }
                    }
                }
                if (state.rdnsUnavailable) {
                    Text(
                        text = strings.rdnsUnavailable,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionCard(title = strings.rawFields) {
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
            ACTION_BOOT -> strings.boot
            ACTION_REBOOT -> strings.reboot
            else -> strings.shutdown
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
        RdnsDialog(
            ip = ip,
            initial = state.info?.rdns.orEmpty(),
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

@Composable
private fun RdnsDialog(
    ip: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var host by rememberSaveable(ip) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.setRdns) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(ip, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.trim() },
                    label = { Text(strings.rdns) },
                    placeholder = { Text(strings.rdnsHint) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(host) },
                enabled = host.isNotBlank(),
            ) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

/** Shows a snackbar once per distinct server message. */
@Composable
private fun LaunchedSnackbar(message: String, host: SnackbarHostState) {
    androidx.compose.runtime.LaunchedEffect(message) {
        host.showSnackbar(message)
    }
}
