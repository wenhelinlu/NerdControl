package com.lm.ll.nerdcontrol.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.lm.ll.nerdcontrol.R
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings

/**
 * One donation channel: its label, the expected drawable name, and the deep link
 * encoded in the code (so the payer can jump straight into the wallet app when
 * scanning is impossible — a phone cannot scan a code shown on its own screen).
 */
private data class Channel(
    val label: String,
    val drawable: String,
    val linkRes: Int,
    val targetPackage: String,
)

private val CHANNELS = listOf(
    Channel("alipay", "donate_alipay", R.string.donate_alipay_link, "com.eg.android.AlipayGphone"),
    Channel("wechat", "donate_wechat", R.string.donate_wechat_link, "com.tencent.mm"),
)

/** What the "open" affordance under each code should do, if anything. */
private enum class OpenAction { AlipayApp, WeChatApp, Browser, None }

/**
 * Donation screen.
 *
 * The payment codes are looked up by *name* at runtime rather than referenced as
 * `R.drawable.*`, so a PNG dropped into `res/drawable` as `donate_alipay.png` or
 * `donate_wechat.png` takes effect without touching code — and the screen still
 * builds and runs, showing a placeholder, before any image exists.
 *
 * The deep link is a secondary entry point only: the code stays the primary one,
 * because a wallet deep link can be rejected by the wallet for any reason and the
 * payer must never be left with a button that does nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DonateScreen(onBack: () -> Unit) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    var zoomed by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }

    val channels = CHANNELS.map { channel ->
        val id = remember(channel.drawable) {
            context.resources.getIdentifier(channel.drawable, "drawable", context.packageName)
        }
        val bitmap = remember(id) {
            if (id == 0) null
            else runCatching {
                androidx.core.content.ContextCompat.getDrawable(context, id)?.toBitmap()?.asImageBitmap()
            }.getOrNull()
        }
        val link = remember(channel.linkRes) {
            context.getString(channel.linkRes).trim()
        }
        val action = remember(channel, link) {
            when {
                link.isEmpty() -> OpenAction.None
                channel.targetPackage == ALIPAY_PACKAGE && isInstalled(context, ALIPAY_PACKAGE) -> OpenAction.AlipayApp
                channel.targetPackage == WECHAT_PACKAGE && isInstalled(context, WECHAT_PACKAGE) -> OpenAction.WeChatApp
                // Only the https-style code has a chance outside its own wallet app.
                link.startsWith("http", ignoreCase = true) && resolves(context, Uri.parse(link)) -> OpenAction.Browser
                else -> OpenAction.None
            }
        }
        ChannelState(channel, id != 0, bitmap, link, action)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.donate, fontWeight = FontWeight.SemiBold) },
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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = strings.donateBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                channels.forEach { state ->
                    val label = when (state.channel.label) {
                        "alipay" -> strings.donateAlipay
                        else -> strings.donateWechat
                    }
                    CodeCard(
                        label = label,
                        bitmap = state.bitmap,
                        present = state.present,
                        onClick = { state.bitmap?.let { zoomed = it } },
                        actionLabel = when (state.action) {
                            OpenAction.AlipayApp -> strings.donateOpenAlipay
                            OpenAction.WeChatApp -> strings.donateOpenWechat
                            OpenAction.Browser -> strings.donateOpenBrowser
                            OpenAction.None -> null
                        },
                        onAction = { openWallet(context, state.action, state.link) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }

            Text(
                text = strings.donateTapToZoom,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )

            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.donateThanks,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Start,
            )
        }
    }

    zoomed?.let { bitmap ->
        Dialog(
            onDismissRequest = { zoomed = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.85f))
                    .clickable { zoomed = null },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .clip(RoundedCornerShape(20.dp)),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

private const val ALIPAY_PACKAGE = "com.eg.android.AlipayGphone"
private const val WECHAT_PACKAGE = "com.tencent.mm"

/** Resolved state for one channel: what artwork exists and what opening it would do. */
private data class ChannelState(
    val channel: Channel,
    val present: Boolean,
    val bitmap: androidx.compose.ui.graphics.ImageBitmap?,
    val link: String,
    val action: OpenAction,
)

private fun isInstalled(context: Context, pkg: String): Boolean = runCatching {
    context.packageManager.getPackageInfo(pkg, 0)
}.isSuccess

private fun resolves(context: Context, uri: Uri): Boolean = runCatching {
    Intent(Intent.ACTION_VIEW, uri).resolveActivity(context.packageManager) != null
}.getOrDefault(false)

/**
 * Opens the wallet at its scan/collect page, or the browser as a fallback.
 *
 * Alipay's own scan page accepts the decoded code URL as a `qrcode` parameter, which
 * lands the payer on the same page the camera would have opened. WeChat only accepts
 * its `wxp://` payload, so when WeChat is absent the action is not offered at all.
 */
private fun openWallet(context: Context, action: OpenAction, link: String) {
    val uri = when (action) {
        OpenAction.AlipayApp -> Uri.parse(
            "alipays://platformapi/startapp?saId=10000007&qrcode=" + Uri.encode(link)
        )
        OpenAction.WeChatApp -> Uri.parse(link)
        OpenAction.Browser -> Uri.parse(link)
        OpenAction.None -> return
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun CodeCard(
    label: String,
    bitmap: androidx.compose.ui.graphics.ImageBitmap?,
    present: Boolean,
    onClick: () -> Unit,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .clickable(enabled = present, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.QrCode2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = strings.donatePlaceholder,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        if (actionLabel != null) {
            TextButton(
                onClick = onAction,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 8.dp,
                    vertical = 0.dp,
                ),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
