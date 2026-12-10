package com.boardified.printing.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButtonDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.boardified.printing.BoardifiedApp
import com.boardified.printing.R
import com.boardified.printing.domain.DarknessPreset
import com.boardified.printing.domain.EnhanceParams
import com.boardified.printing.domain.EnhancementMode
import com.boardified.printing.ui.EditorViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.ExpandableSection
import com.boardified.printing.ui.components.OptionChips
import com.boardified.printing.ui.components.SliderRow
import com.boardified.printing.ui.components.rememberCreatePdf
import com.boardified.printing.ui.theme.BrandGradientColors

@Composable
fun EnhanceScreen(
    app: BoardifiedApp,
    documentId: String,
    onBack: () -> Unit,
    onPrint: (String) -> Unit
) {
    val vm: EditorViewModel = viewModel(key = "editor-$documentId", factory = EditorViewModel.factory(app, documentId))
    val document by vm.document.collectAsStateWithLifecycle()
    val original by vm.originalPreview.collectAsStateWithLifecycle()
    val enhanced by vm.enhancedPreview.collectAsStateWithLifecycle()
    val params by vm.params.collectAsStateWithLifecycle()
    val preset by vm.preset.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val busy by vm.previewBusy.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    val canRedo by vm.canRedo.collectAsStateWithLifecycle()
    val selectedPages by vm.selectedPages.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var compareMode by remember { mutableStateOf(false) }
    var saveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    val createPdf = rememberCreatePdf { uri ->
        if (uri != null) vm.exportPdf(context, uri) { }
    }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    BoardifiedScaffold(
        title = stringResource(R.string.enhance_title),
        subtitle = document?.name,
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = vm::undo, enabled = canUndo) {
                Icon(Icons.Outlined.Undo, contentDescription = stringResource(R.string.undo))
            }
            IconButton(onClick = vm::redo, enabled = canRedo) {
                Icon(Icons.Outlined.Redo, contentDescription = stringResource(R.string.redo))
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                PreviewPanel(
                    original = original,
                    enhanced = enhanced,
                    compareMode = compareMode,
                    busy = busy,
                    onToggleCompare = { compareMode = !compareMode }
                )
            }

            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.darkness),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${params.darkness.toInt()}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    SliderRow(
                        label = "",
                        value = params.darkness,
                        valueRange = -100f..100f,
                        valueLabel = darknessLabel(params.darkness),
                        onChange = { vm.updateParams(params.copy(darkness = it)) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.updateParams(params.copy(darkness = (params.darkness - 2f).coerceIn(-100f, 100f))) }) {
                            Text("− fine")
                        }
                        TextButton(onClick = { vm.updateParams(params.copy(darkness = (params.darkness + 2f).coerceIn(-100f, 100f))) }) {
                            Text("+ fine")
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = vm::resetEnhancement) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.reset_to_original))
                        }
                    }
                }
            }

            item {
                SectionLabel(stringResource(R.string.preset))
                OptionChips(
                    options = DarknessPreset.entries.filter { it != DarknessPreset.CUSTOM },
                    selected = preset,
                    label = { it.label },
                    onSelect = { vm.applyPreset(it) }
                )
            }

            item {
                SectionLabel(stringResource(R.string.mode))
                OptionChips(
                    options = EnhancementMode.entries,
                    selected = mode,
                    label = { it.label },
                    onSelect = { vm.applyMode(it) }
                )
            }

            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    ExpandableSection(
                        title = stringResource(R.string.advanced_controls),
                        subtitle = "Tone, threshold, background and detail"
                    ) {
                        SliderRow("Brightness", params.brightness, -100f..100f, "${params.brightness.toInt()}") {
                            vm.updateParams(params.copy(brightness = it))
                        }
                        SliderRow("Contrast", params.contrast, -100f..100f, "${params.contrast.toInt()}") {
                            vm.updateParams(params.copy(contrast = it))
                        }
                        SliderRow("Black point", params.blackPoint, 0f..60f, "${params.blackPoint.toInt()}") {
                            vm.updateParams(params.copy(blackPoint = it))
                        }
                        SliderRow("White point", params.whitePoint, 40f..100f, "${params.whitePoint.toInt()}") {
                            vm.updateParams(params.copy(whitePoint = it))
                        }
                        SliderRow("Gamma", params.gamma, 0.3f..2.5f, String.format(java.util.Locale.US, "%.2f", params.gamma)) {
                            vm.updateParams(params.copy(gamma = it))
                        }
                        SliderRow("Exposure", params.exposure, -2f..2f, String.format(java.util.Locale.US, "%+.1f EV", params.exposure)) {
                            vm.updateParams(params.copy(exposure = it))
                        }
                    }
                    ExpandableSection(title = "Background & shadows") {
                        SliderRow("Background removal", params.backgroundRemoval, 0f..100f, "${params.backgroundRemoval.toInt()}%") {
                            vm.updateParams(params.copy(backgroundRemoval = it))
                        }
                        SliderRow("Paper whitening", params.paperWhitening, 0f..100f, "${params.paperWhitening.toInt()}%") {
                            vm.updateParams(params.copy(paperWhitening = it))
                        }
                        SliderRow("Shadow removal", params.shadowRemoval, 0f..100f, "${params.shadowRemoval.toInt()}%") {
                            vm.updateParams(params.copy(shadowRemoval = it))
                        }
                        SliderRow("Local contrast", params.localContrast, 0f..100f, "${params.localContrast.toInt()}%") {
                            vm.updateParams(params.copy(localContrast = it))
                        }
                    }
                    ExpandableSection(title = "Text recovery") {
                        SliderRow("Text darkening", params.textDarkening, 0f..100f, "${params.textDarkening.toInt()}%") {
                            vm.updateParams(params.copy(textDarkening = it))
                        }
                        SliderRow("Faint text recovery", params.faintTextRecovery, 0f..100f, "${params.faintTextRecovery.toInt()}%") {
                            vm.updateParams(params.copy(faintTextRecovery = it))
                        }
                        SliderRow("Thin line preservation", params.thinLinePreservation, 0f..100f, "${params.thinLinePreservation.toInt()}%") {
                            vm.updateParams(params.copy(thinLinePreservation = it))
                        }
                        SliderRow("Fine detail preservation", params.fineDetailPreservation, 0f..100f, "${params.fineDetailPreservation.toInt()}%") {
                            vm.updateParams(params.copy(fineDetailPreservation = it))
                        }
                    }
                    ExpandableSection(title = "Threshold & sharpening") {
                        SliderRow("Adaptive threshold", params.adaptiveThreshold, 0f..100f, "${params.adaptiveThreshold.toInt()}%") {
                            vm.updateParams(params.copy(adaptiveThreshold = it))
                        }
                        SliderRow("Global threshold", params.threshold, 0f..100f, "${params.threshold.toInt()}") {
                            vm.updateParams(params.copy(threshold = it))
                        }
                        SliderRow("Edge sharpening", params.edgeSharpening, 0f..100f, "${params.edgeSharpening.toInt()}%") {
                            vm.updateParams(params.copy(edgeSharpening = it))
                        }
                        com.boardified.printing.ui.components.SettingSwitch(
                            title = stringResource(R.string.black_and_white),
                            subtitle = "Two-tone output for maximum contrast",
                            checked = params.blackAndWhite,
                            onChange = { vm.updateParams(params.copy(blackAndWhite = it)) }
                        )
                        com.boardified.printing.ui.components.SettingSwitch(
                            title = stringResource(R.string.grayscale),
                            subtitle = "Remove colour before printing",
                            checked = params.grayscale,
                            onChange = { vm.updateParams(params.copy(grayscale = it)) }
                        )
                    }
                    ExpandableSection(title = "Cleanup & geometry") {
                        SliderRow("Noise reduction", params.noiseReduction, 0f..100f, "${params.noiseReduction.toInt()}%") {
                            vm.updateParams(params.copy(noiseReduction = it))
                        }
                        SliderRow("Speckle removal", params.speckleRemoval.toFloat(), 0f..20f, "${params.speckleRemoval}") {
                            vm.updateParams(params.copy(speckleRemoval = it.toInt()))
                        }
                        com.boardified.printing.ui.components.SettingSwitch(
                            title = stringResource(R.string.deskew),
                            subtitle = "Straighten a tilted scan",
                            checked = params.deskew,
                            onChange = { vm.updateParams(params.copy(deskew = it)) }
                        )
                        com.boardified.printing.ui.components.SettingSwitch(
                            title = stringResource(R.string.border_removal),
                            subtitle = "Crop the empty margins",
                            checked = params.borderRemoval,
                            onChange = { vm.updateParams(params.copy(borderRemoval = it)) }
                        )
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.enhancement_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = { presetName = ""; saveDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.save_preset))
                        }
                        Button(onClick = { onPrint(documentId) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.print))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = {
                            createPdf("${document?.name?.substringBeforeLast('.') ?: "document"}_enhanced.pdf")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_enhanced_pdf))
                    }
                    if (selectedPages.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Enhancement applies to all pages; ${selectedPages.size} page(s) are selected for printing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (saveDialog) {
        AlertDialog(
            onDismissRequest = { saveDialog = false },
            title = { Text(stringResource(R.string.save_preset)) },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text(stringResource(R.string.preset_name)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (presetName.isNotBlank()) vm.savePreset(presetName.trim())
                    saveDialog = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { saveDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun PreviewPanel(
    original: android.graphics.Bitmap?,
    enhanced: android.graphics.Bitmap?,
    compareMode: Boolean,
    busy: Boolean,
    onToggleCompare: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (compareMode) stringResource(R.string.side_by_side) else stringResource(R.string.enhanced),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onToggleCompare) {
                Text(if (compareMode) "Single view" else stringResource(R.string.compare))
            }
        }
        Spacer(Modifier.height(6.dp))
        if (compareMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PreviewImage(original, stringResource(R.string.original), Modifier.weight(1f))
                PreviewImage(enhanced, stringResource(R.string.enhanced), Modifier.weight(1f))
            }
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PreviewImage(enhanced ?: original, null, Modifier.fillMaxWidth())
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewImage(bitmap: android.graphics.Bitmap?, label: String?, modifier: Modifier) {
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(androidx.compose.ui.graphics.Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                CircularProgressIndicator()
            }
        }
        if (label != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun darknessLabel(value: Float): String = when {
    value <= -40 -> "Lighter"
    value < -5 -> "Slightly lighter"
    value <= 5 -> "Original"
    value < 20 -> "Slightly darker"
    value < 40 -> "Darker"
    value < 60 -> "Strong dark"
    value < 80 -> "Extra dark"
    else -> "Maximum"
}
