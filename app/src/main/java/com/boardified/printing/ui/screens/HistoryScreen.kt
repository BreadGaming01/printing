package com.boardified.printing.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.domain.JobStatus
import com.boardified.printing.domain.PrintJob
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.Divider
import com.boardified.printing.ui.components.EmptyState
import com.boardified.printing.ui.components.OptionChips
import com.boardified.printing.ui.components.StatusPill
import com.boardified.printing.ui.components.rememberSaveHistory
import com.boardified.printing.util.Format

private enum class HistoryFilter(val label: String) { ALL("All"), SUCCESS("Successful"), FAILED("Failed") }
private enum class HistorySort(val label: String) { NEWEST("Newest"), OLDEST("Oldest"), NAME("Name"), PRINTER("Printer") }

@Composable
fun HistoryScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onReprint: (String) -> Unit
) {
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val documents by vm.documents.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var sort by remember { mutableStateOf(HistorySort.NEWEST) }
    var sortMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<PrintJob?>(null) }
    val saveHistory = rememberSaveHistory { uri ->
        if (uri != null) vm.exportHistory(context, uri)
    }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val filtered = jobs
        .filter { job ->
            when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.SUCCESS -> job.status == JobStatus.COMPLETED
                HistoryFilter.FAILED -> job.status == JobStatus.FAILED
            }
        }
        .filter { job ->
            query.isBlank() || job.documentName.contains(query, true) || job.printerName.contains(query, true)
        }
        .let { list ->
            when (sort) {
                HistorySort.NEWEST -> list.sortedByDescending { it.createdAt }
                HistorySort.OLDEST -> list.sortedBy { it.createdAt }
                HistorySort.NAME -> list.sortedBy { it.documentName.lowercase() }
                HistorySort.PRINTER -> list.sortedBy { it.printerName.lowercase() }
            }
        }

    BoardifiedScaffold(
        title = stringResource(R.string.history_title),
        subtitle = if (jobs.isEmpty()) null else "${jobs.size} job(s)",
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            androidx.compose.material3.IconButton(onClick = { sortMenu = true }) {
                Icon(Icons.Outlined.Search, contentDescription = null)
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    HistorySort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text("Sort: ${option.label}") },
                            onClick = { sort = option; sortMenu = false }
                        )
                    }
                }
            }
            IconButton(onClick = { saveHistory("boardified-history.csv") }) {
                Icon(Icons.Outlined.Download, contentDescription = stringResource(R.string.export_history))
            }
            IconButton(onClick = { confirmDelete = true }, enabled = jobs.isNotEmpty()) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_history))
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            )
            OptionChips(
                options = HistoryFilter.entries,
                selected = filter,
                label = { it.label },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                onSelect = { filter = it }
            )
            if (filtered.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.History,
                    title = stringResource(R.string.history_empty),
                    body = stringResource(R.string.history_empty_hint)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 60.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { job ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { detail = job }
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            job.documentName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${Format.dateTime(job.createdAt)} · ${job.printerName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatusPill(job.status.label, statusColor(job.status))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "${job.pages} pages · ${job.copies} copy/copies · ${job.paperSize.label} · ${job.colorMode.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "${job.darknessPreset.label} · ${job.enhanceSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val doc = documents.firstOrNull { it.id == job.documentId }
                                    if (doc != null) {
                                        AssistChip(
                                            onClick = { onReprint(doc.id) },
                                            label = { Text(stringResource(R.string.reprint)) },
                                            leadingIcon = { Icon(Icons.Outlined.Print, null, modifier = Modifier.width(14.dp)) }
                                        )
                                    }
                                    AssistChip(
                                        onClick = { vm.removeJob(job) },
                                        label = { Text(stringResource(R.string.delete)) },
                                        leadingIcon = { Icon(Icons.Outlined.Delete, null, modifier = Modifier.width(14.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_history)) },
            text = { Text(stringResource(R.string.delete_history_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteHistory()
                    confirmDelete = false
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    detail?.let { job ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(stringResource(R.string.job_details)) },
            text = {
                Column {
                    DetailRow(stringResource(R.string.document_name), job.documentName)
                    DetailRow(stringResource(R.string.date_time), Format.dateTime(job.createdAt))
                    DetailRow(stringResource(R.string.printer_name), job.printerName)
                    DetailRow(stringResource(R.string.status), job.status.label)
                    DetailRow(stringResource(R.string.estimated_pages), job.pages.toString())
                    DetailRow(stringResource(R.string.copies), job.copies.toString())
                    DetailRow(stringResource(R.string.paper_size), job.paperSize.label)
                    DetailRow(stringResource(R.string.colour_mode), job.colorMode.label)
                    DetailRow(stringResource(R.string.darkness), job.darknessPreset.label)
                    DetailRow(stringResource(R.string.mode), job.enhancementMode.label)
                    DetailRow("Route", job.route.label)
                    Divider()
                    Text(job.enhanceSummary, style = MaterialTheme.typography.bodySmall)
                    job.error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detail = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.3f))
    }
}
