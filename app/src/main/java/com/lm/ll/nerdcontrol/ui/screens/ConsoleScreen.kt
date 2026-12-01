package com.lm.ll.nerdcontrol.ui.screens

import android.content.Context
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lm.ll.nerdcontrol.data.api.ApiResult
import com.lm.ll.nerdcontrol.data.api.CtrlApiClient
import com.lm.ll.nerdcontrol.data.api.KiwiVmClient
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.Vendor
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings
import kotlinx.coroutines.launch

/**
 * Only the actions the live ctrl panel actually accepts. Anything else — `vnc`,
 * `hostname`, `reinstall`, `firewall` … — is answered with "Invalid action",
 * so offering them as presets would just waste a round trip.
 */
private val CTRL_PRESETS = listOf(
    "info",
    "status",
    "boot",
    "reboot",
    "shutdown",
    "rdns",
)

/** The KiwiVM calls worth one tap; the rest of the set stays free-form. */
private val KIWI_PRESETS = listOf(
    "getServiceInfo",
    "getLiveServiceInfo",
    "getRateLimitStatus",
    "start",
    "stop",
    "restart",
    "kill",
    "snapshot/list",
    "getAvailableOS",
)

/**
 * Free-form console: any action plus arbitrary extra parameters, with the raw
 * response printed verbatim. Useful for probing actions the app does not wrap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsoleScreen(
    servers: List<Server>,
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // One client per vendor: KiwiVM takes a path segment, the ctrl panel a
    // form action, so the two cannot share a request builder.
    val ctrl = remember { CtrlApiClient() }
    val kiwi = remember { KiwiVmClient() }

    var serverIndex by rememberSaveable { mutableStateOf(0) }
    var action by rememberSaveable { mutableStateOf("info") }
    var params by rememberSaveable { mutableStateOf("bw=true&ipaddr=true") }
    var preferJson by rememberSaveable { mutableStateOf(true) }
    var useGet by rememberSaveable { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<String?>(null) }

    val server = servers.getOrNull(serverIndex)
    val kiwiTarget = server?.vendor == Vendor.BandwagonHost

    // Switching provider changes the whole action vocabulary, so reset the
    // pre-filled request rather than sending a ctrl action to KiwiVM.
    LaunchedEffect(server?.id) {
        if (server != null) {
            action = if (kiwiTarget) "getLiveServiceInfo" else "info"
            params = if (kiwiTarget) "" else "bw=true&ipaddr=true"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.rawConsole, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
                    }
                },
                actions = {
                    output?.let { text ->
                        IconButton(onClick = {
                            context.copyToClipboard(strings.copy, text)
                            summary = strings.copied
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = strings.copy)
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (servers.isEmpty()) {
                Text(strings.noServersYet, style = MaterialTheme.typography.bodyLarge)
                Text(
                    strings.noServersHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }

            Text(strings.selectServer, style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                servers.forEachIndexed { index, item ->
                    FilterChip(
                        selected = index == serverIndex,
                        onClick = { serverIndex = index },
                        label = { Text(item.displayName) },
                    )
                }
            }

            OutlinedTextField(
                value = action,
                onValueChange = { action = it.trim() },
                label = { Text(strings.action) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Next,
                ),
            )

            Text(strings.presets, style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (if (kiwiTarget) KIWI_PRESETS else CTRL_PRESETS).forEach { preset ->
                    FilterChip(
                        selected = action == preset,
                        onClick = { action = preset },
                        label = { Text(preset) },
                    )
                }
            }

            OutlinedTextField(
                value = params,
                onValueChange = { params = it },
                label = { Text(strings.extraParams) },
                placeholder = { Text(strings.extraParamsHint) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
            )

            // KiwiVM always answers JSON over GET, so these two switches only
            // describe a ctrl-panel request.
            if (!kiwiTarget) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = preferJson,
                        onClick = { preferJson = !preferJson },
                        label = { Text("rdtype=json") },
                    )
                    FilterChip(
                        selected = useGet,
                        onClick = { useGet = !useGet },
                        label = { Text("GET") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                androidx.compose.material3.Button(
                    onClick = {
                        val target = server ?: return@Button
                        running = true
                        summary = null
                        output = null
                        scope.launch {
                            val parsed = parseParams(params)
                            val result = if (kiwiTarget) {
                                kiwi.execute(
                                    veid = target.veid,
                                    apiKey = target.key,
                                    call = action,
                                    params = parsed,
                                )
                            } else {
                                ctrl.execute(
                                    endpoint = target.endpoint,
                                    key = target.key,
                                    hash = target.hash,
                                    action = action,
                                    params = parsed,
                                    preferJson = preferJson,
                                    useGet = useGet,
                                )
                            }
                            when (result) {
                                is ApiResult.Ok -> {
                                    val body = result.value.body
                                    output = formatOutput(result.value.code, result.value.contentType, body)
                                    summary = summarize(body)
                                }

                                is ApiResult.Err -> {
                                    output = result.message
                                    summary = null
                                }
                            }
                            running = false
                        }
                    },
                    enabled = !running && action.isNotBlank(),
                ) {
                    if (running) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(strings.send)
                }
            }

            summary?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            output?.let { text ->
                Text(strings.response, style = MaterialTheme.typography.labelLarge)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .horizontalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Turns `a=1&b=2` into a map, tolerating stray whitespace and bare keys. */
internal fun parseParams(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    return raw.split('&', '\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { pair ->
            val index = pair.indexOf('=')
            if (index <= 0) {
                // A bare flag such as `bw` is treated as `bw=true`.
                pair.takeIf { it.isNotBlank() }?.let { it to "true" }
            } else {
                pair.substring(0, index).trim() to pair.substring(index + 1).trim()
            }
        }
        .toMap()
}

private fun formatOutput(code: Int, contentType: String?, body: String): String = buildString {
    append("HTTP ")
    append(code)
    contentType?.let {
        append("  ·  ")
        append(it)
    }
    append("\n\n")
    append(truncateLongLines(pretty(body)))
}

/**
 * KiwiVM's `getLiveServiceInfo` ships a whole PNG screenshot as
 * `screendump_png_base64` — 17 K characters of base64 on one line. Printing it
 * verbatim froze the console's horizontally-scrolling text, so every over-long
 * line is clipped and its true length reported instead.
 */
private const val MAX_LINE_CHARS = 160

private fun truncateLongLines(text: String): String = text
    .lineSequence()
    .joinToString("\n") { line ->
        if (line.length <= MAX_LINE_CHARS) {
            line
        } else {
            "${line.take(MAX_LINE_CHARS)}… (${line.length} chars)"
        }
    }

/** Pretty-prints JSON when possible; XML is left alone. */
private fun pretty(body: String): String {
    val trimmed = body.trim()
    if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return trimmed
    return try {
        org.json.JSONObject(trimmed).toString(2)
    } catch (e: Exception) {
        try {
            org.json.JSONArray(trimmed).toString(2)
        } catch (e2: Exception) {
            trimmed
        }
    }
}

private fun summarize(body: String): String? = when (val parsed = com.lm.ll.nerdcontrol.data.api.ApiParser.parse(body)) {
    is com.lm.ll.nerdcontrol.data.api.ApiParser.Parsed.Success -> parsed.fields.entries.joinToString("  ") {
        val value = if (it.value.length <= 60) it.value else "${it.value.take(60)}…"
        "${it.key}=$value"
    }

    is com.lm.ll.nerdcontrol.data.api.ApiParser.Parsed.Failure -> parsed.message
}

/**
 * Copies [text] to the system clipboard.
 *
 * Uses the platform ClipboardManager rather than the Compose one because the
 * Compose wrapper is deprecated in favour of a suspend API that needs a
 * coroutine just to set a label.
 */
private fun Context.copyToClipboard(label: String, text: String) {
    val manager = getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return
    manager.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
}
