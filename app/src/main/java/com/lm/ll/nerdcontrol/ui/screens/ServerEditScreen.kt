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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.lm.ll.nerdcontrol.data.model.DEFAULT_ENDPOINT
import com.lm.ll.nerdcontrol.data.model.KIWIVM_ENDPOINT
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.Vendor
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerEditScreen(
    existing: Server?,
    onBack: () -> Unit,
    onSave: (Server) -> Unit,
    onTestConnection: suspend (Server) -> Pair<Boolean, String>,
) {
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var key by rememberSaveable { mutableStateOf(existing?.key.orEmpty()) }
    var hash by rememberSaveable { mutableStateOf(existing?.hash.orEmpty()) }
    var veid by rememberSaveable { mutableStateOf(existing?.veid.orEmpty()) }
    var vendorTag by rememberSaveable { mutableStateOf((existing?.vendor ?: Vendor.RackNerd).tag) }
    var endpoint by rememberSaveable {
        mutableStateOf(existing?.endpoint ?: DEFAULT_ENDPOINT)
    }
    var showHash by rememberSaveable { mutableStateOf(false) }
    var showKey by rememberSaveable { mutableStateOf(false) }
    var testing by rememberSaveable { mutableStateOf(false) }
    var testResult by rememberSaveable { mutableStateOf<String?>(null) }
    var testOk by rememberSaveable { mutableStateOf(false) }

    val vendor = Vendor.fromTag(vendorTag)
    val kiwi = vendor == Vendor.BandwagonHost

    // RackNerd needs key + hash; KiwiVM needs the API key + VEID instead.
    val valid = key.isNotBlank() && if (kiwi) veid.isNotBlank() else hash.isNotBlank() && endpoint.isNotBlank()

    fun draft() = (existing ?: Server()).copy(
        name = name.trim(),
        key = key.trim(),
        hash = if (kiwi) "" else hash.trim(),
        veid = if (kiwi) veid.trim() else "",
        vendor = vendor,
        endpoint = when {
            kiwi -> KIWIVM_ENDPOINT
            endpoint.isBlank() -> DEFAULT_ENDPOINT
            else -> endpoint.trim()
        },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existing == null) strings.addServer else strings.editServer,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = strings.credentialsNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Provider first: it decides which credential fields exist at all.
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.vendor,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !kiwi,
                        onClick = {
                            vendorTag = Vendor.RackNerd.tag
                            testResult = null
                        },
                        label = { Text(strings.vendorRackNerd, maxLines = 1, softWrap = false) },
                    )
                    FilterChip(
                        selected = kiwi,
                        onClick = {
                            vendorTag = Vendor.BandwagonHost.tag
                            testResult = null
                        },
                        label = { Text(strings.vendorBandwagon, maxLines = 1, softWrap = false) },
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(strings.serverName) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )

            OutlinedTextField(
                value = key,
                onValueChange = { key = it.trim() },
                label = { Text(strings.apiKey) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Next,
                ),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                        )
                    }
                },
            )

            if (kiwi) {
                OutlinedTextField(
                    value = veid,
                    onValueChange = { veid = it.filter(Char::isDigit) },
                    label = { Text(strings.veid) },
                    placeholder = { Text(strings.veidHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                )
            } else {
                OutlinedTextField(
                    value = hash,
                    onValueChange = { hash = it.trim() },
                    label = { Text(strings.apiHash) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showHash) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showHash = !showHash }) {
                            Icon(
                                if (showHash) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                            )
                        }
                    },
                )

                // KiwiVM has a single, fixed host, so the endpoint is only
                // meaningful for the ctrl panel.
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it.trim() },
                    label = { Text(strings.endpoint) },
                    placeholder = { Text(strings.endpointHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                )
            }

            OutlinedButton(
                onClick = {
                    testing = true
                    testResult = null
                    scope.launch {
                        val (ok, message) = onTestConnection(draft())
                        testOk = ok
                        testResult = message
                        testing = false
                    }
                },
                enabled = valid && !testing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                }
                Text(strings.testConnection)
            }

            testResult?.let { result ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (testOk) strings.testOk.format(result) else strings.testFailed.format(result),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testOk) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }

            if (!valid) {
                Text(
                    // The hint has to name the field that is actually missing,
                    // and that differs per provider.
                    text = if (kiwi) strings.fillVeid else strings.fillAllFields,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onBack,
                    modifier = Modifier.weight(1f),
                ) { Text(strings.cancel) }
                Button(
                    onClick = { onSave(draft()) },
                    enabled = valid,
                    modifier = Modifier.weight(1f),
                ) { Text(strings.save) }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
