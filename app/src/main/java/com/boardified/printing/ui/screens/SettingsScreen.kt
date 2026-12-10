package com.boardified.printing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.BuildConfig
import com.boardified.printing.R
import com.boardified.printing.domain.AppLanguage
import com.boardified.printing.domain.DarknessPreset
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.EnhancementMode
import com.boardified.printing.domain.MotionPreference
import com.boardified.printing.domain.Orientation
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.domain.PrintQuality
import com.boardified.printing.domain.ThemeMode
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.SettingRow
import com.boardified.printing.ui.components.SettingSwitch
import com.boardified.printing.ui.components.SectionHeader
import com.boardified.printing.ui.theme.BrandGradientColors
import com.boardified.printing.util.Format

private data class Choice(val label: String, val onSelect: () -> Unit)

@Composable
fun SettingsScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenPrinters: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val printers by vm.printers.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val tPaper = stringResource(R.string.default_paper_size)
    val tOrientation = stringResource(R.string.default_orientation)
    val tDuplex = stringResource(R.string.duplex)
    val tDarkness = stringResource(R.string.default_darkness)
    val tMode = stringResource(R.string.default_enhancement_mode)
    val tRetention = stringResource(R.string.history_retention)
    val r30 = stringResource(R.string.retention_30)
    val r90 = stringResource(R.string.retention_90)
    val rForever = stringResource(R.string.retention_forever)
    val tTheme = stringResource(R.string.theme)
    val themeSystem = stringResource(R.string.theme_system)
    val themeLight = stringResource(R.string.theme_light)
    val themeDark = stringResource(R.string.theme_dark)
    val tAnimations = stringResource(R.string.animations)
    val animSystem = stringResource(R.string.animations_system)
    val animFull = stringResource(R.string.animations_full)
    val animReduced = stringResource(R.string.animations_reduced)
    val tLanguage = stringResource(R.string.language)
    var choiceDialog by remember { mutableStateOf<Pair<String, List<Choice>>?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var cacheSize by remember { mutableStateOf(0L) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        cacheSize = vm.temporaryFileSize()
    }

    BoardifiedScaffold(
        title = stringResource(R.string.settings_title),
        onBack = onBack
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 60.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { SectionHeader(stringResource(R.string.section_printing)) }
            item {
                SettingsCard {
                    SettingRow(
                        title = stringResource(R.string.default_printer),
                        value = printers.firstOrNull { it.id == settings.defaultPrinterId }?.name
                            ?: printers.firstOrNull { it.isDefault }?.name
                            ?: "None",
                        onClick = onOpenPrinters
                    )
                    SettingRow(
                        title = tPaper,
                        value = settings.defaultPaper.label,
                        onClick = {
                            choiceDialog = tPaper to
                                PaperSize.entries.map { paper ->
                                    Choice(paper.label) {
                                        vm.updateSettings { it.copy(defaultPaper = paper) }
                                    }
                                }
                        }
                    )
                    SettingRow(
                        title = tOrientation,
                        value = settings.defaultOrientation.label,
                        onClick = {
                            choiceDialog = tOrientation to
                                Orientation.entries.map { orientation ->
                                    Choice(orientation.label) {
                                        vm.updateSettings { it.copy(defaultOrientation = orientation) }
                                    }
                                }
                        }
                    )
                    SettingRow(
                        title = "Default print quality",
                        value = settings.defaultQuality.label,
                        onClick = {
                            choiceDialog = "Default print quality" to PrintQuality.entries.map { quality ->
                                Choice(quality.label) {
                                    vm.updateSettings { it.copy(defaultQuality = quality) }
                                }
                            }
                        }
                    )
                    SettingRow(
                        title = tDuplex,
                        value = settings.defaultDuplex.label,
                        onClick = {
                            choiceDialog = tDuplex to DuplexMode.entries.map { duplex ->
                                Choice(duplex.label) {
                                    vm.updateSettings { it.copy(defaultDuplex = duplex) }
                                }
                            }
                        }
                    )
                    SettingSwitch(
                        title = stringResource(R.string.default_grayscale),
                        subtitle = "Print in monochrome unless changed",
                        checked = settings.defaultGrayscale,
                        onChange = { value -> vm.updateSettings { it.copy(defaultGrayscale = value) } }
                    )
                    SettingSwitch(
                        title = stringResource(R.string.auto_reconnect),
                        subtitle = stringResource(R.string.auto_reconnect_hint),
                        checked = settings.autoReconnect,
                        onChange = { value -> vm.updateSettings { it.copy(autoReconnect = value) } }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.section_enhancement)) }
            item {
                SettingsCard {
                    SettingRow(
                        title = tDarkness,
                        value = settings.defaultDarknessPreset.label,
                        onClick = {
                            choiceDialog = tDarkness to
                                DarknessPreset.entries.map { preset ->
                                    Choice(preset.label) {
                                        vm.updateSettings { it.copy(defaultDarknessPreset = preset) }
                                    }
                                }
                        }
                    )
                    SettingRow(
                        title = tMode,
                        value = settings.defaultMode.label,
                        onClick = {
                            choiceDialog = tMode to
                                EnhancementMode.entries.map { mode ->
                                    Choice(mode.label) {
                                        vm.updateSettings { it.copy(defaultMode = mode) }
                                    }
                                }
                        }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.discovery_preferences)) }
            item {
                SettingsCard {
                    SettingSwitch(
                        title = stringResource(R.string.discover_network_printers),
                        subtitle = "DNS-SD on the local Wi-Fi network",
                        checked = settings.discoverNetwork,
                        onChange = { value -> vm.updateSettings { it.copy(discoverNetwork = value) } }
                    )
                    SettingSwitch(
                        title = stringResource(R.string.discover_usb_printers),
                        subtitle = "USB OTG printer detection",
                        checked = settings.discoverUsb,
                        onChange = { value -> vm.updateSettings { it.copy(discoverUsb = value) } }
                    )
                    SettingSwitch(
                        title = stringResource(R.string.show_thumbnails),
                        subtitle = stringResource(R.string.document_preview),
                        checked = settings.showThumbnails,
                        onChange = { value -> vm.updateSettings { it.copy(showThumbnails = value) } }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.section_privacy)) }
            item {
                SettingsCard {
                    SettingRow(
                        title = tRetention,
                        value = when (settings.historyRetentionDays) {
                            0 -> rForever
                            30 -> r30
                            else -> r90
                        },
                        onClick = {
                            choiceDialog = tRetention to listOf(
                                Choice(r30) {
                                    vm.updateSettings { it.copy(historyRetentionDays = 30) }
                                },
                                Choice(r90) {
                                    vm.updateSettings { it.copy(historyRetentionDays = 90) }
                                },
                                Choice(rForever) {
                                    vm.updateSettings { it.copy(historyRetentionDays = 0) }
                                }
                            )
                        }
                    )
                    SettingRow(
                        title = stringResource(R.string.clear_cache),
                        value = Format.bytes(cacheSize),
                        onClick = { confirmClearCache = true }
                    )
                    SettingRow(
                        title = stringResource(R.string.delete_history),
                        value = "Delete all",
                        onClick = { vm.deleteHistory() }
                    )
                    Row(Modifier.padding(vertical = 8.dp)) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.privacy_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_appearance)) }
            item {
                SettingsCard {
                    SettingRow(
                        title = tTheme,
                        value = when (settings.theme) {
                            ThemeMode.SYSTEM -> themeSystem
                            ThemeMode.LIGHT -> themeLight
                            ThemeMode.DARK -> themeDark
                        },
                        onClick = {
                            choiceDialog = tTheme to listOf(
                                Choice(themeSystem) {
                                    vm.updateSettings { it.copy(theme = ThemeMode.SYSTEM) }
                                },
                                Choice(themeLight) {
                                    vm.updateSettings { it.copy(theme = ThemeMode.LIGHT) }
                                },
                                Choice(themeDark) {
                                    vm.updateSettings { it.copy(theme = ThemeMode.DARK) }
                                }
                            )
                        }
                    )
                    SettingRow(
                        title = tAnimations,
                        value = when (settings.motion) {
                            MotionPreference.SYSTEM -> animSystem
                            MotionPreference.FULL -> animFull
                            MotionPreference.REDUCED -> animReduced
                        },
                        onClick = {
                            choiceDialog = tAnimations to listOf(
                                Choice(animSystem) {
                                    vm.updateSettings { it.copy(motion = MotionPreference.SYSTEM) }
                                },
                                Choice(animFull) {
                                    vm.updateSettings { it.copy(motion = MotionPreference.FULL) }
                                },
                                Choice(animReduced) {
                                    vm.updateSettings { it.copy(motion = MotionPreference.REDUCED) }
                                }
                            )
                        }
                    )
                    SettingSwitch(
                        title = stringResource(R.string.haptics),
                        checked = settings.haptics,
                        onChange = { value -> vm.updateSettings { it.copy(haptics = value) } }
                    )
                    SettingRow(
                        title = tLanguage,
                        value = settings.language.label,
                        onClick = {
                            choiceDialog = tLanguage to AppLanguage.entries.map { language ->
                                Choice(language.label) {
                                    vm.setLanguage(language)
                                    (context as? android.app.Activity)?.recreate()
                                }
                            }
                        }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.section_about)) }
            item {
                SettingsCard {
                    SettingRow(
                        title = stringResource(R.string.about_title),
                        value = "v${BuildConfig.VERSION_NAME}",
                        onClick = onOpenAbout
                    )
                    SettingRow(
                        title = stringResource(R.string.reset_preferences),
                        onClick = { confirmReset = true }
                    )
                    SettingRow(
                        title = "Open-source licences",
                        onClick = onOpenAbout
                    )
                }
            }

            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.boardified_mark),
                            contentDescription = null,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "BOARDIFIED v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "No ads · No trackers · No account",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    choiceDialog?.let { (title, choices) ->
        AlertDialog(
            onDismissRequest = { choiceDialog = null },
            title = { Text(title) },
            text = {
                Column {
                    choices.forEach { choice ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .androidxClickable {
                                    choice.onSelect()
                                    choiceDialog = null
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(choice.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choiceDialog = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.reset_preferences)) },
            text = { Text(stringResource(R.string.reset_preferences_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.resetPreferences()
                    confirmReset = false
                }) { Text(stringResource(R.string.reset)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (confirmClearCache) {
        AlertDialog(
            onDismissRequest = { confirmClearCache = false },
            title = { Text(stringResource(R.string.clear_cache)) },
            text = { Text("Prepared print files and temporary imports will be deleted. Imported documents are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearTemporaryFiles()
                    cacheSize = 0
                    confirmClearCache = false
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCache = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), content = content)
    }
}

private fun Modifier.androidxClickable(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(onClick = onClick))
