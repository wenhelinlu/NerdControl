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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.lm.ll.nerdcontrol.data.model.DEFAULT_ENDPOINT
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerEditScreen(
    existing: Server?,
    onBack: () -> Unit,
    onSave: (Server) -> Unit,
) {
    val strings = LocalStrings.current
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var key by rememberSaveable { mutableStateOf(existing?.key.orEmpty()) }
    var hash by rememberSaveable { mutableStateOf(existing?.hash.orEmpty()) }
    var endpoint by rememberSaveable { mutableStateOf(existing?.endpoint ?: DEFAULT_ENDPOINT) }
    var showHash by rememberSaveable { mutableStateOf(false) }
    var showKey by rememberSaveable { mutableStateOf(false) }

    val valid = key.isNotBlank() && hash.isNotBlank() && endpoint.isNotBlank()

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

            if (!valid) {
                Text(
                    text = strings.fillAllFields,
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
                    onClick = {
                        onSave(
                            (existing ?: Server()).copy(
                                name = name.trim(),
                                key = key.trim(),
                                hash = hash.trim(),
                                endpoint = endpoint.trim().ifBlank { DEFAULT_ENDPOINT },
                            ),
                        )
                    },
                    enabled = valid,
                    modifier = Modifier.weight(1f),
                ) { Text(strings.save) }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
