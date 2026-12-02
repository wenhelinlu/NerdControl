package com.lm.ll.nerdcontrol.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.Vendor
import com.lm.ll.nerdcontrol.ui.ServerUiState
import com.lm.ll.nerdcontrol.ui.components.StatusPill
import com.lm.ll.nerdcontrol.ui.components.UsageBar
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings
import com.lm.ll.nerdcontrol.ui.i18n.formatAge
import com.lm.ll.nerdcontrol.ui.i18n.rememberNow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerListScreen(
    servers: List<Server>,
    loaded: Boolean,
    states: Map<String, ServerUiState>,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onRefreshAll: () -> Unit,
    onConsole: () -> Unit,
) {
    val strings = LocalStrings.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.servers, fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = onConsole) {
                        Icon(Icons.Default.Dns, contentDescription = strings.rawConsole)
                    }
                    IconButton(onClick = onRefreshAll) {
                        Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Default.Settings, contentDescription = strings.settings)
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = strings.addServer)
            }
        },
    ) { padding ->
        if (!loaded) {
            // First frame before DataStore emits: show nothing rather than the
            // empty state, which would flash "No servers yet" on every cold start.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        } else if (servers.isEmpty()) {
            EmptyState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                onAdd = onAdd,
            )
        } else {
            // One clock for the whole list, so every card's age advances together
            // and the list does not recompose once per card per tick.
            val now = rememberNow()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(servers, key = { it.id }) { server ->
                    ServerCard(
                        server = server,
                        state = states[server.id] ?: ServerUiState(),
                        now = now,
                        onClick = { onOpen(server.id) },
                    )
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }
}

@Composable
private fun ServerCard(
    server: Server,
    state: ServerUiState,
    now: Long,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = server.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Which API this server belongs to. Without it a mixed list is
            // ambiguous, because the two panels report different fields.
            if (server.vendor == Vendor.BandwagonHost) {
                Text(
                    text = strings.vendorBandwagon,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
            if (state.loading || state.busyAction != null) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                StatusPill(state.info?.online)
            }
        }

        val info = state.info
        Text(
            text = buildList {
                info?.ips?.firstOrNull()?.let { add(it) }
                // The panel never reports a location; the OS string is the
                // useful substitute and it is always populated.
                info?.os?.let { add(it) }
                // Never echo the KiwiVM key here: it is the credential itself.
                // `Server.subtitle` picks a non-secret identifier per vendor.
                if (isEmpty()) add(server.subtitle)
            }.joinToString("  ·  "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (info != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MiniGauge(
                    label = strings.bandwidth,
                    value = info.bandwidth?.percentValue,
                    modifier = Modifier.weight(1f),
                )
                MiniGauge(
                    label = strings.memory,
                    // Some machines report `total,0,total,0` for RAM; dropping the
                    // stub keeps the gauge at "—" instead of claiming 0 % in use.
                    value = info.memory?.takeIf { it.usageKnown }?.percentValue,
                    modifier = Modifier.weight(1f),
                )
                MiniGauge(
                    label = strings.disk,
                    value = info.disk?.percentValue,
                    modifier = Modifier.weight(1f),
                )
            }
            // The age matters more on the list than on the detail screen: a card
            // is what the user glances at to decide whether to open anything, and
            // both panels serve cached usage.
            val updatedAt = info.updatedAt
            Text(
                text = "${strings.updated} ${formatAge(now - updatedAt, strings)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
            )
        }

        state.error?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiniGauge(label: String, value: Float?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value?.let { "${it.formatPercent()}" } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (value == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        } else {
            UsageBar(
                ratio = value / 100f,
                tint = when {
                    value >= 90f -> MaterialTheme.colorScheme.error
                    value >= 70f -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.primary
                },
            )
        }
    }
}

private fun Float.formatPercent(): String {
    val rounded = kotlin.math.round(this)
    return if (kotlin.math.abs(this - rounded) < 0.05f) "${rounded.toInt()}%" else String.format("%.1f%%", this)
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier, onAdd: () -> Unit) {
    val strings = LocalStrings.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Text(
                text = strings.noServersYet,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = strings.noServersHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.Button(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(strings.addFirstServer)
            }
        }
    }
}
