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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.Orientation
import com.boardified.printing.domain.PageSelection
import com.boardified.printing.domain.PagesPerSheet
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.DocumentThumb
import com.boardified.printing.ui.components.OptionChips
import com.boardified.printing.ui.components.SliderRow
import com.boardified.printing.ui.components.rememberCreatePdf
import com.boardified.printing.ui.components.rememberDocumentPicker

@Composable
fun SavePdfScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenDocument: (String) -> Unit
) {
    val documents by vm.documents.collectAsStateWithLifecycle()
    val progress by vm.printingProgress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var paper by remember { mutableStateOf(PaperSize.A4) }
    var orientation by remember { mutableStateOf(Orientation.PORTRAIT) }
    var margin by remember { mutableStateOf(8f) }
    var quality by remember { mutableStateOf(82) }
    var fileName by remember { mutableStateOf("BOARDIFIED document") }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberDocumentPicker { vm.importUris(it, openAfterImport = false) }
    val createPdf = rememberCreatePdf { uri ->
        if (uri != null) {
            val docs = documents.filter { it.id in selected }
            busy = true
            vm.exportCombinedPdf(
                context = context,
                documents = docs,
                settings = com.boardified.printing.domain.PrintSettings(
                    paperSize = paper,
                    orientation = orientation,
                    marginMm = margin,
                    pageSelection = PageSelection.ALL,
                    pagesPerSheet = PagesPerSheet.ONE,
                    quality = com.boardified.printing.domain.PrintQuality.HIGH
                ),
                quality = quality,
                uri = uri
            ) { ok ->
                busy = false
                if (ok) selected = emptySet()
            }
        }
    }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    BoardifiedScaffold(
        title = stringResource(R.string.save_pdf_title),
        subtitle = "Works without a printer",
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            androidx.compose.material3.IconButton(onClick = pick) {
                Icon(Icons.Outlined.Add, contentDescription = null)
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Select documents", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Pick one or more PDFs, photos or text files. Images are converted to pages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        if (documents.isEmpty()) {
                            Button(onClick = pick) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.import_files))
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(documents, key = { it.id }) { doc ->
                                    val isSelected = doc.id in selected
                                    Column(
                                        Modifier
                                            .width(84.dp)
                                            .clickable {
                                                selected = if (isSelected) selected - doc.id else selected + doc.id
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box {
                                            DocumentThumb(doc, Modifier.size(width = 84.dp, height = 110.dp))
                                            Icon(
                                                if (isSelected) Icons.Outlined.CheckCircle
                                                else Icons.Outlined.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outline,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            doc.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.paper_size), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        OptionChips(
                            options = PaperSize.entries.filter { it != PaperSize.CUSTOM },
                            selected = paper,
                            label = { it.label },
                            onSelect = { paper = it }
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.orientation), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        OptionChips(
                            options = listOf(Orientation.PORTRAIT, Orientation.LANDSCAPE),
                            selected = orientation,
                            label = { it.label },
                            onSelect = { orientation = it }
                        )
                        SliderRow(
                            label = stringResource(R.string.margins),
                            value = margin,
                            valueRange = 0f..30f,
                            valueLabel = "${margin.toInt()} mm",
                            onChange = { margin = it }
                        )
                        SliderRow(
                            label = stringResource(R.string.image_quality),
                            value = quality.toFloat(),
                            valueRange = 40f..95f,
                            valueLabel = when {
                                quality < 60 -> stringResource(R.string.quality_low)
                                quality < 85 -> stringResource(R.string.quality_medium)
                                else -> stringResource(R.string.quality_high_pdf)
                            },
                            onChange = { quality = it.toInt() }
                        )
                        OutlinedTextField(
                            value = fileName,
                            onValueChange = { fileName = it },
                            label = { Text(stringResource(R.string.output_file_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.save_location_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (progress != null) {
                item {
                    Column {
                        Text(
                            "${progress!!.stage}: ${progress!!.documentName}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(6.dp))
                        if (progress!!.total > 0) {
                            LinearProgressIndicator(
                                progress = { progress!!.done.toFloat() / progress!!.total },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        val name = fileName.ifBlank { "BOARDIFIED document" }
                        createPdf("$name.pdf")
                    },
                    enabled = selected.isNotEmpty() && !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.create_pdf), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
