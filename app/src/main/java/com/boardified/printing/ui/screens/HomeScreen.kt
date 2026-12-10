package com.boardified.printing.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.JobStatus
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.domain.PrinterState
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.ActionCard
import com.boardified.printing.ui.components.BrandMark
import com.boardified.printing.ui.components.DocumentThumb
import com.boardified.printing.ui.components.EmptyState
import com.boardified.printing.ui.components.GradientText
import com.boardified.printing.ui.components.IconTile
import com.boardified.printing.ui.components.SectionHeader
import com.boardified.printing.ui.components.StatusPill
import com.boardified.printing.ui.components.rememberDocumentPicker
import com.boardified.printing.ui.theme.BrandGradientColors
import com.boardified.printing.ui.theme.LocalMotion
import com.boardified.printing.ui.theme.SuccessGreen
import com.boardified.printing.ui.theme.WarningAmber
import com.boardified.printing.util.Format

@Composable
fun HomeScreen(
    vm: AppViewModel,
    onOpenDocument: (String) -> Unit,
    onNavigate: (String) -> Unit
) {
    val documents by vm.documents.collectAsStateWithLifecycle()
    val defaultPrinter by vm.defaultPrinter.collectAsStateWithLifecycle()
    val activeJobs by vm.activeJobs.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val presets by vm.presets.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val pickDocument = rememberDocumentPicker { vm.importUris(it) }
    val capture = com.boardified.printing.ui.components.rememberCameraCapture { uri ->
        if (uri != null) vm.importUris(listOf(uri))
    }

    LaunchedEffect(defaultPrinter?.id) {
        defaultPrinter?.let { vm.refreshPrinter(it) }
    }

    Box(Modifier.fillMaxWidth()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandMark(size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        GradientText("BOARDIFIED", style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onNavigate("settings") }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                }
            }

            item {
                PrinterHeroCard(
                    printer = defaultPrinter,
                    onFindPrinters = { onNavigate("printers") },
                    onDiagnostics = { id -> onNavigate("printer/$id") },
                    onRefresh = { defaultPrinter?.let(vm::refreshPrinter) }
                )
            }

            item { SectionHeader(stringResource(R.string.quick_print)) }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard(
                        icon = Icons.Outlined.Print,
                        title = stringResource(R.string.quick_print),
                        subtitle = stringResource(R.string.quick_print_hint),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            documents.firstOrNull()?.let { onNavigate("print/${it.id}") }
                                ?: pickDocument()
                        }
                    )
                    ActionCard(
                        icon = Icons.Outlined.Description,
                        title = stringResource(R.string.select_document),
                        subtitle = "PDF, photos and text files",
                        modifier = Modifier.weight(1f),
                        accent = listOf(Color(0xFF244EDC), Color(0xFF872DDC)),
                        onClick = pickDocument
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard(
                        icon = Icons.Outlined.PhotoCamera,
                        title = stringResource(R.string.scan_or_import),
                        subtitle = stringResource(R.string.scan_hint),
                        modifier = Modifier.weight(1f),
                        accent = listOf(Color(0xFF244EDC), Color(0xFF872DDC)),
                        onClick = capture
                    )
                    ActionCard(
                        icon = Icons.Outlined.AutoFixHigh,
                        title = stringResource(R.string.enhance_document),
                        subtitle = stringResource(R.string.enhance_hint),
                        modifier = Modifier.weight(1f),
                        accent = listOf(Color(0xFFF01E82), Color(0xFF872DDC)),
                        onClick = {
                            documents.firstOrNull()?.let { onNavigate("enhance/${it.id}") }
                                ?: pickDocument()
                        }
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard(
                        icon = Icons.Outlined.PictureAsPdf,
                        title = stringResource(R.string.save_as_pdf),
                        subtitle = stringResource(R.string.save_as_pdf_hint),
                        modifier = Modifier.weight(1f),
                        accent = listOf(Color(0xFF872DDC), Color(0xFF244EDC)),
                        onClick = { onNavigate("savepdf") }
                    )
                    ActionCard(
                        icon = Icons.Outlined.Queue,
                        title = stringResource(R.string.print_queue),
                        subtitle = stringResource(R.string.queue_short_hint),
                        modifier = Modifier.weight(1f),
                        accent = listOf(Color(0xFF1B7F4B), Color(0xFF244EDC)),
                        onClick = { onNavigate("queue") }
                    )
                }
            }

            item {
                SectionHeader(
                    stringResource(R.string.recent_documents),
                    trailing = {
                        if (documents.isNotEmpty()) {
                            Text(
                                stringResource(R.string.see_all),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onNavigate("documents") }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                )
            }

            item {
                if (documents.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        EmptyState(
                            icon = Icons.Outlined.ImageSearch,
                            title = stringResource(R.string.empty_documents),
                            body = stringResource(R.string.empty_documents_hint),
                            actionLabel = stringResource(R.string.import_files),
                            onAction = pickDocument
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(documents.take(8), key = { it.id }) { doc ->
                            RecentDocumentCard(doc.name, doc.pageCount, { onOpenDocument(doc.id) }, doc)
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.print_queue)) }

            item {
                QueueSummaryCard(
                    activeCount = activeJobs.size,
                    latestStatus = activeJobs.firstOrNull()?.status ?: jobs.firstOrNull()?.status,
                    latestName = activeJobs.firstOrNull()?.documentName ?: jobs.firstOrNull()?.documentName,
                    onClick = { onNavigate("queue") }
                )
            }

            item { SectionHeader(stringResource(R.string.print_history)) }

            item {
                HistorySummaryCard(
                    total = jobs.size,
                    recent = jobs.take(3),
                    onClick = { onNavigate("history") }
                )
            }

            item {
                SectionHeader(
                    stringResource(R.string.saved_presets),
                    trailing = {
                        Text(
                            stringResource(R.string.see_all),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onNavigate("presets") }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets.take(8), key = { it.id }) { preset ->
                        AssistChip(
                            onClick = { onNavigate("presets") },
                            label = { Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }

            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.offline_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (importing) {
            com.boardified.printing.ui.components.BusyOverlay(
                visible = true,
                text = stringResource(R.string.share_importing),
                modifier = Modifier.align(Alignment.Center)
            )
        }

        FloatingActionButton(
            onClick = { documents.firstOrNull()?.let { onNavigate("print/${it.id}") } ?: pickDocument() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Icon(Icons.Filled.Print, contentDescription = stringResource(R.string.print))
        }
    }
}

@Composable
private fun RecentDocumentCard(
    name: String,
    pages: Int,
    onClick: () -> Unit,
    document: com.boardified.printing.domain.DocumentInfo
) {
    Column(
        Modifier
            .width(112.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        DocumentThumb(document, Modifier.size(width = 112.dp, height = 148.dp))
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (pages == 1) "1 page" else "$pages pages",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun PrinterHeroCard(
    printer: PrinterInfo?,
    onFindPrinters: () -> Unit,
    onDiagnostics: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val motion = LocalMotion.current
    val pulse by animateFloatAsState(
        targetValue = if (printer?.state == PrinterState.PROCESSING) 1f else 0.6f,
        animationSpec = tween(motion.millis(900)),
        label = "pulse"
    )
    if (printer == null) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            stringResource(R.string.no_printer_connected),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            stringResource(R.string.no_printer_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                FilledTonalButton(onClick = onFindPrinters) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.find_printers))
                }
            }
        }
        return
    }

    val online = printer.reachable
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier
                .background(Brush.linearGradient(BrandGradientColors))
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null, tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.connected_printer).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                    Text(
                        printer.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOfNotNull(printer.model, printer.address).joinToString(" · ").ifBlank { printer.displayModel },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f * pulse + 0.08f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        when {
                            !online -> "Offline"
                            printer.state == PrinterState.PROCESSING -> "Printing"
                            printer.state == PrinterState.IDLE -> "Idle"
                            else -> "Online"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroButton(
                    icon = Icons.Outlined.Refresh,
                    label = stringResource(R.string.run_diagnostics),
                    onClick = onRefresh
                )
                HeroButton(
                    icon = Icons.Outlined.Tune,
                    label = stringResource(R.string.diagnostics),
                    onClick = { onDiagnostics(printer.id) }
                )
            }
        }
    }
}

@Composable
private fun HeroButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

@Composable
private fun QueueSummaryCard(activeCount: Int, latestStatus: JobStatus?, latestName: String?, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Outlined.Queue, colors = listOf(Color(0xFF244EDC), Color(0xFF872DDC)))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (activeCount == 0) "No active jobs" else "$activeCount active job(s)",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    latestName ?: "Jobs you send appear here",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            latestStatus?.let {
                StatusPill(
                    text = it.label,
                    color = when (it) {
                        JobStatus.COMPLETED -> SuccessGreen
                        JobStatus.FAILED -> MaterialTheme.colorScheme.error
                        JobStatus.PRINTING, JobStatus.PROCESSING -> WarningAmber
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
            }
        }
    }
}

@Composable
private fun HistorySummaryCard(total: Int, recent: List<com.boardified.printing.domain.PrintJob>, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (total == 0) "No prints yet" else "$total recorded job(s)",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.see_all),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (recent.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                recent.forEach { job ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            when (job.status) {
                                JobStatus.COMPLETED -> Icons.Outlined.CheckCircle
                                JobStatus.FAILED -> Icons.Outlined.ErrorOutline
                                else -> Icons.Outlined.Print
                            },
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = when (job.status) {
                                JobStatus.COMPLETED -> SuccessGreen
                                JobStatus.FAILED -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            job.documentName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            Format.relative(job.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
