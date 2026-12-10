package com.boardified.printing.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.PrintPreset
import com.boardified.printing.domain.PrintSettings
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.SessionState
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.EmptyState
import com.boardified.printing.ui.components.IconTile
import com.boardified.printing.ui.components.StatusPill
import com.boardified.printing.ui.theme.BrandGradientColors

@Composable
fun PresetsScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onUsePreset: (String) -> Unit
) {
    val presets by vm.presets.collectAsStateWithLifecycle()
    val documents by vm.documents.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var createDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<PrintPreset?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<PrintPreset?>(null) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    BoardifiedScaffold(
        title = stringResource(R.string.presets_title),
        subtitle = "${presets.size} preset(s)",
        onBack = onBack,
        snackbarHostState = snackbar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { newName = ""; createDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.create_preset))
            }
        }
    ) { padding ->
        if (presets.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                EmptyState(
                    icon = Icons.Outlined.Tune,
                    title = stringResource(R.string.presets_empty),
                    body = stringResource(R.string.presets_empty_hint),
                    actionLabel = stringResource(R.string.create_preset),
                    onAction = { createDialog = true }
                )
            }
            return@BoardifiedScaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(presets, key = { it.id }) { preset ->
                var menu by remember { mutableStateOf(false) }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val doc = documents.firstOrNull()
                            if (doc == null) {
                                vm.message("Import a document first")
                            } else {
                                val presetSettings = PrintSettings(
                                    paperSize = preset.paperSize,
                                    orientation = preset.orientation,
                                    colorMode = preset.colorMode,
                                    duplex = preset.duplex,
                                    fitToPage = preset.fitToPage,
                                    enhanceParams = preset.enhanceParams,
                                    enhancementMode = preset.mode,
                                    darknessPreset = preset.darknessPreset
                                )
                                SessionState.putSettings(doc.id, presetSettings)
                                onUsePreset(doc.id)
                            }
                        }
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(
                            Icons.Outlined.Tune,
                            colors = if (preset.builtIn) BrandGradientColors
                            else listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    preset.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (preset.builtIn) {
                                    Spacer(Modifier.width(6.dp))
                                    StatusPill(stringResource(R.string.built_in), MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(
                                "${preset.mode.label} · ${preset.darknessPreset.label} · ${preset.paperSize.label} · ${preset.colorMode.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                            Text(
                                preset.enhanceParams.describe(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.print)) },
                                    leadingIcon = { Icon(Icons.Outlined.Print, null) },
                                    onClick = {
                                        menu = false
                                        val doc = documents.firstOrNull()
                                        if (doc == null) vm.message("Import a document first")
                                        else {
                                            SessionState.putSettings(
                                                doc.id,
                                                PrintSettings(
                                                    paperSize = preset.paperSize,
                                                    orientation = preset.orientation,
                                                    colorMode = preset.colorMode,
                                                    duplex = preset.duplex,
                                                    fitToPage = preset.fitToPage,
                                                    enhanceParams = preset.enhanceParams,
                                                    enhancementMode = preset.mode,
                                                    darknessPreset = preset.darknessPreset
                                                )
                                            )
                                            onUsePreset(doc.id)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rename)) },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                    onClick = {
                                        menu = false
                                        renameTarget = preset
                                        renameValue = preset.name
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.duplicate_preset)) },
                                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                    onClick = { menu = false; vm.duplicatePreset(preset) }
                                )
                                if (!preset.builtIn) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.delete),
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                                        },
                                        onClick = { menu = false; deleteTarget = preset }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (createDialog) {
        AlertDialog(
            onDismissRequest = { createDialog = false },
            title = { Text(stringResource(R.string.create_preset)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.preset_name)) },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Saves your current defaults: ${settings.defaultMode.label}, ${settings.defaultDarknessPreset.label}, ${settings.defaultPaper.label}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        vm.savePreset(
                            PrintPreset(
                                name = newName.trim(),
                                builtIn = false,
                                enhanceParams = com.boardified.printing.domain.EnhanceParams
                                    .forPreset(settings.defaultDarknessPreset),
                                mode = settings.defaultMode,
                                darknessPreset = settings.defaultDarknessPreset,
                                paperSize = settings.defaultPaper,
                                orientation = settings.defaultOrientation,
                                colorMode = if (settings.defaultGrayscale)
                                    com.boardified.printing.domain.ColorMode.GRAYSCALE
                                else com.boardified.printing.domain.ColorMode.COLOUR,
                                duplex = settings.defaultDuplex
                            )
                        )
                        createDialog = false
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { createDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    renameTarget?.let { preset ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.rename)) },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    label = { Text(stringResource(R.string.preset_name)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameValue.isNotBlank()) {
                        vm.savePreset(preset.copy(name = renameValue.trim()))
                    }
                    renameTarget = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    deleteTarget?.let { preset ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_preset)) },
            text = { Text("“${preset.name}” will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deletePreset(preset)
                    deleteTarget = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
