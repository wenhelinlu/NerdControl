package com.lm.ll.nerdcontrol.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lm.ll.nerdcontrol.data.model.ResourceStat
import com.lm.ll.nerdcontrol.data.model.formatBytes
import com.lm.ll.nerdcontrol.ui.theme.LocalStatusColors
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings

/** Small pill showing online/offline/unknown with a coloured dot. */
@Composable
fun StatusPill(online: Boolean?, modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    val statusColors = LocalStatusColors.current
    val (label, color) = when (online) {
        true -> strings.online to statusColors.online
        false -> strings.offline to statusColors.offline
        null -> strings.unknownState to statusColors.unknown
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Full-width usage bar on its own, used where the caller draws its own labels. */
@Composable
fun UsageBar(ratio: Float, tint: Color, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { ratio.coerceIn(0f, 1f) },
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50)),
        color = tint,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
        drawStopIndicator = {},
    )
}

/**
 * A labelled usage bar; [stat] may be null when the panel omits the field.
 *
 * The panel reports bytes for every resource, so [formatBytes] is applied
 * directly — there is no per-field unit to guess.
 *
 * When [ResourceStat.usageKnown] is false the bar renders as an empty track and
 * the text shows the capacity alone: the panel returned a `total,0,total,0`
 * stub, so drawing "0 %" would misreport the machine as idle.
 */
@Composable
fun ResourceBar(
    label: String,
    stat: ResourceStat?,
    modifier: Modifier = Modifier,
    detail: ((ResourceStat) -> String)? = null,
) {
    val strings = LocalStrings.current
    val render: (ResourceStat) -> String = detail ?: { s ->
        when {
            !s.usageKnown -> "${formatBytes(s.total)} · ${strings.usageNotReported}"
            s.total > 0 -> "${formatBytes(s.used)} / ${formatBytes(s.total)}"
            else -> "${s.percentValue.toInt()}%"
        }
    }
    val ratio = if (stat?.usageKnown == true) stat.ratio else 0f
    val percent = stat?.takeIf { it.usageKnown }?.percentValue
    val tint = when {
        percent == null -> MaterialTheme.colorScheme.outline
        percent >= 90f -> LocalStatusColors.current.offline
        percent >= 70f -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (stat == null) strings.notReported else render(stat),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        if (percent == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        } else {
            UsageBar(ratio = ratio, tint = tint)
        }
    }
}

/** Monospaced key/value row used throughout the detail screen. */
@Composable
fun FieldRow(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val strings = LocalStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(112.dp),
        )
        Text(
            text = value?.takeIf { it.isNotBlank() } ?: strings.notReported,
            style = MaterialTheme.typography.bodyMedium,
            color = if (value.isNullOrBlank()) MaterialTheme.colorScheme.outline else valueColor,
        )
    }
}

/**
 * Section wrapper with a title.
 *
 * [icon] is optional but every section on the detail screen passes one: the
 * titles alone were hard to tell apart from the rows underneath them, and a
 * tinted glyph in front reads as a heading at a glance.
 */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            icon?.let {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
        }
        content()
    }
}

/**
 * A compact action for use inline, beside a row of text.
 *
 * The detail screen used to reach for `TextButton` here, and the failure was
 * always the same: a bare label on the same baseline as the value next to it
 * reads as more text, not as something to press. The border and the glyph are
 * what carry the affordance — [danger] only changes the ink, so a delete never
 * looks like the primary action of its group.
 */
@Composable
fun InlineAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    danger: Boolean = false,
) {
    val color = when {
        danger -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier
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
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/**
 * A full-width row that performs an action, as opposed to showing a value.
 *
 * Used where the control is the whole point of its row ("Set hostname") rather
 * than a secondary affordance beside some text, so it spans the card and gets a
 * trailing chevron to read as navigational.
 */
@Composable
fun RowAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    showChevron: Boolean = true,
) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (danger) color else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = Modifier.weight(1f),
        )
        if (showChevron) {
            androidx.compose.material3.Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Confirmation that costs more than a tap, for operations that cannot be undone.
 *
 * A plain confirm dialog is one stray tap away from wiping a disk, so the user
 * has to retype [token] before the confirm button enables. The token is the
 * value about to be applied — the OS template being installed, the datacentre
 * being migrated to — rather than a constant like "DELETE": a constant proves
 * the user was paying attention, while the real value also proves they picked
 * the right option, which is the failure that actually happens (`debian-11` and
 * `debian-12` look identical in a chip row).
 *
 * The comparison trims surrounding whitespace and ignores case, because neither
 * changes which operation is being confirmed; IME capitalisation on the first
 * character was the one mismatch users hit for no reason.
 */
@Composable
fun TypedConfirmDialog(
    title: String,
    token: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    body: @Composable () -> Unit,
) {
    val strings = LocalStrings.current
    var typed by rememberSaveable(token) { mutableStateOf("") }
    val matched = typed.trim().equals(token.trim(), ignoreCase = true)
    val mono = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
    )

    // Deliberately NOT `androidx.compose.material3.AlertDialog`: its `text` slot
    // is one scroll container, so when a caller passes a tall body (the
    // reinstall picker lists 16 templates) the confirmation field and the
    // buttons get pushed out and Material clips them silently — worse, a
    // scroll modifier inside that slot measures badly and can drop content
    // entirely. Here the title and the button row are pinned and only the body
    // scrolls, so the dialog is always confirmable regardless of locale.
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        androidx.compose.material3.Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = androidx.compose.ui.unit.Dp(6f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    body()
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = strings.typeToConfirm.format(token),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    singleLine = true,
                    isError = typed.isNotEmpty() && !matched,
                    textStyle = mono,
                    placeholder = {
                        Text(text = token, style = mono, color = MaterialTheme.colorScheme.outline)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    androidx.compose.material3.TextButton(onClick = onDismiss) {
                        Text(strings.cancel)
                    }
                    Spacer(Modifier.width(4.dp))
                    androidx.compose.material3.TextButton(onClick = onConfirm, enabled = matched) {
                        Text(
                            text = confirmLabel,
                            color = if (matched) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        )
                    }
                }
            }
        }
    }
}