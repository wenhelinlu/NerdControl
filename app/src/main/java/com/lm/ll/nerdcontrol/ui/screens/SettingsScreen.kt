package com.lm.ll.nerdcontrol.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lm.ll.nerdcontrol.R
import com.lm.ll.nerdcontrol.data.store.AppSettings
import com.lm.ll.nerdcontrol.ui.i18n.Lang
import com.lm.ll.nerdcontrol.ui.i18n.LocalStrings
import com.lm.ll.nerdcontrol.ui.theme.Palette
import com.lm.ll.nerdcontrol.ui.theme.paletteScheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onLanguage: (Lang) -> Unit,
    onTheme: (String) -> Unit,
    onPalette: (String) -> Unit,
    onRefresh: (Int) -> Unit,
    onDonate: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val repoUrl = stringResource(R.string.repo_url).trim()
    // Read the version from the installed package instead of hardcoding it, so the
    // About row cannot drift away from what was actually built.
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    val refreshOptions = listOf(0, 30, 60, 300)

    // Palette previews must show the colours for the mode the user is about to
    // get, so resolve the effective dark state once and reuse it for both cards.
    val dark = when (settings.theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settings, fontWeight = FontWeight.SemiBold) },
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GroupLabel(strings.appearance)
            SettingsGroup {
                SettingBlock(label = strings.language) {
                    ChipChoice(
                        options = Lang.entries.map { lang ->
                            Option(
                                value = lang.tag,
                                label = when (lang) {
                                    Lang.System -> strings.followSystem
                                    Lang.Chinese -> "中文"
                                    Lang.English -> "English"
                                },
                            )
                        },
                        selected = settings.language,
                        onSelect = { tag -> onLanguage(Lang.fromTag(tag)) },
                    )
                }
                GroupDivider()
                SettingBlock(label = strings.theme) {
                    ChipChoice(
                        options = listOf(
                            Option("system", strings.themeSystem),
                            Option("light", strings.themeLight),
                            Option("dark", strings.themeDark),
                        ),
                        selected = settings.theme,
                        onSelect = onTheme,
                    )
                }
                GroupDivider()
                SettingBlock(label = strings.palette) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PaletteCard(
                            label = strings.paletteMonet,
                            scheme = paletteScheme(Palette.Monet, dark),
                            selected = Palette.fromTag(settings.palette) == Palette.Monet,
                            onClick = { onPalette(Palette.Monet.tag) },
                            modifier = Modifier.weight(1f),
                        )
                        PaletteCard(
                            label = strings.paletteBrand,
                            scheme = paletteScheme(Palette.Brand, dark),
                            selected = Palette.fromTag(settings.palette) == Palette.Brand,
                            onClick = { onPalette(Palette.Brand.tag) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = strings.paletteNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }

            GroupLabel(strings.general)
            SettingsGroup {
                SettingBlock(label = strings.autoRefresh) {
                    ChipChoice(
                        options = refreshOptions.map { seconds ->
                            Option(
                                value = seconds.toString(),
                                label = if (seconds == 0) strings.autoRefreshOff
                                else strings.everySeconds.format(seconds),
                            )
                        },
                        selected = settings.refreshSeconds.toString(),
                        onSelect = { value -> value.toIntOrNull()?.let(onRefresh) },
                    )
                }
            }

            GroupLabel(strings.support)
            SettingsGroup {
                ActionRow(
                    icon = rememberVectorPainter(Icons.Default.Favorite),
                    title = strings.donate,
                    subtitle = strings.donateSubtitle,
                    onClick = onDonate,
                )
            }

            GroupLabel(strings.about)
            SettingsGroup {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = strings.aboutBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                GroupDivider()
                ActionRow(
                    icon = painterResource(R.drawable.ic_github),
                    title = strings.repoTitle,
                    subtitle = strings.repoSubtitle,
                    onClick = {
                        val opened = runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)).addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK,
                                ),
                            )
                        }.isSuccess
                        if (!opened) onMessage(strings.repoUnavailable)
                    },
                )
                GroupDivider()
                Text(
                    text = "${strings.version} $versionName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(16.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Section header above each rounded group. */
@Composable
private fun GroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 2.dp),
    )
}

/** Rounded container that holds consecutive setting rows. */
@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
    ) {
        content()
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
    )
}

/**
 * A tappable row with a leading icon, a title/subtitle stack and a chevron.
 *
 * Extracted because the donate and source-code rows must be visually identical;
 * duplicating the row made the two drift apart on padding.
 */
@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.painter.Painter,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

/** A label with its control stacked underneath, which reads better than a long row. */
@Composable
private fun SettingBlock(label: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        content()
    }
}

private data class Option(val value: String, val label: String)

/**
 * Single-choice chips instead of radio rows: the labels wrap gracefully in both
 * languages, and the selected chip reads as a state rather than a form control.
 *
 * FlowRow rather than Row because four chips overflow 1080 px in English
 * ("Every 300 s" would break inside its own label); wrapping keeps labels intact.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipChoice(
    options: List<Option>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option.value == selected,
                onClick = { onSelect(option.value) },
                label = {
                    Text(option.label, maxLines = 1, softWrap = false)
                },
            )
        }
    }
}

/**
 * Miniature preview of a palette: the card itself is painted with the palette's
 * own surface, so the choice is judged on real colours rather than swatch dots.
 */
@Composable
private fun PaletteCard(
    label: String,
    scheme: androidx.compose.material3.ColorScheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(scheme.primary)
                Dot(scheme.secondary)
                Dot(scheme.tertiary)
            }
            if (selected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        // A tiny fake card, so the preview shows surface + accent together.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(scheme.surfaceVariant)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.7f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primary),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.35f)),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun Dot(color: Color) {
    Box(
        Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color),
    )
}
