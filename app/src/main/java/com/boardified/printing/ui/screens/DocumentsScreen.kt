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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ContentCopy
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.DocumentThumb
import com.boardified.printing.ui.components.EmptyState
import com.boardified.printing.ui.components.OptionChips
import com.boardified.printing.ui.components.rememberDocumentPicker
import com.boardified.printing.ui.theme.BrandGradientColors
import com.boardified.printing.util.Format
import com.boardified.printing.util.ShareUtil

private enum class DocumentFilter(val label: String) {
    ALL("All"), PDF("PDF"), IMAGES("Images")
}

@Composable
fun DocumentsScreen(
    vm: AppViewModel,
    onOpenDocument: (String) -> Unit,
    onPrintDocument: (String) -> Unit,
    onEnhanceDocument: (String) -> Unit
) {
    val documents by vm.documents.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var filter by remember { mutableStateOf(DocumentFilter.ALL) }
    var selectionMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var renameTarget by remember { mutableStateOf<DocumentInfo?>(null) }
    var deleteTarget by remember { mutableStateOf<DocumentInfo?>(null) }
    val pick = rememberDocumentPicker { vm.importUris(it) }

    val visible = when (filter) {
        DocumentFilter.ALL -> documents
        DocumentFilter.PDF -> documents.filter { it.isPdf }
        DocumentFilter.IMAGES -> documents.filter { it.isImage }
    }

    BoardifiedScaffold(
        title = stringResource(R.string.documents_title),
        subtitle = if (documents.isEmpty()) null else "${documents.size} on this device",
        actions = {
            if (documents.isNotEmpty()) {
                IconButton(onClick = {
                    selectionMode = !selectionMode
                    if (!selectionMode) selected = emptySet()
                }) {
                    Icon(
                        if (selectionMode) Icons.Outlined.CheckCircle else Icons.Outlined.Merge,
                        contentDescription = "Select for merge"
                    )
                }
            }
            IconButton(onClick = pick) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.import_files))
            }
        },
        floatingActionButton = {
            if (!selectionMode) {
                ExtendedFloatingActionButton(
                    onClick = pick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.import_files))
                }
            } else {
                ExtendedFloatingActionButton(
                    onClick = {
                        val docs = documents.filter { it.id in selected }
                        vm.mergeDocuments(docs) { id ->
                            selected = emptySet()
                            selectionMode = false
                            if (id != null) onOpenDocument(id)
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Outlined.Merge, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Merge (${selected.size})")
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OptionChips(
                options = DocumentFilter.entries,
                selected = filter,
                label = { it.label },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                onSelect = { filter = it }
            )
            if (visible.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.Description,
                    title = stringResource(R.string.empty_documents),
                    body = stringResource(R.string.empty_documents_hint),
                    actionLabel = stringResource(R.string.import_files),
                    onAction = pick
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visible, key = { it.id }) { document ->
                        DocumentRow(
                            document = document,
                            selectionMode = selectionMode,
                            selected = document.id in selected,
                            onClick = {
                                if (selectionMode) {
                                    selected = if (document.id in selected) selected - document.id
                                    else selected + document.id
                                } else onOpenDocument(document.id)
                            },
                            onPrint = { onPrintDocument(document.id) },
                            onEnhance = { onEnhanceDocument(document.id) },
                            onShare = { ShareUtil.shareDocument(context, document) },
                            onRename = { renameTarget = document },
                            onDuplicate = { vm.duplicateDocument(document) },
                            onDelete = { deleteTarget = document }
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.rename)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.document_name)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) vm.renameDocument(target, name.trim())
                    renameTarget = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete document?") },
            text = { Text("“${target.name}” will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteDocument(target)
                    deleteTarget = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun DocumentRow(
    document: DocumentInfo,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onPrint: () -> Unit,
    onEnhance: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            DocumentThumb(document, Modifier.size(width = 54.dp, height = 72.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    document.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append(if (document.isPdf) "${document.pageCount} pages" else "Image")
                        append(" · ")
                        append(Format.bytes(document.sizeBytes))
                        append(" · ")
                        append(Format.relative(document.lastOpenedAt))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selectionMode) {
                Icon(
                    if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            } else {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_options))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.print)) },
                            leadingIcon = { Icon(Icons.Outlined.Print, null) },
                            onClick = { menuOpen = false; onPrint() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.enhance_document)) },
                            leadingIcon = { Icon(Icons.Outlined.AutoFixHigh, null) },
                            onClick = { menuOpen = false; onEnhance() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.share)) },
                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                            onClick = { menuOpen = false; onShare() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rename)) },
                            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                            onClick = { menuOpen = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.duplicate)) },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                            onClick = { menuOpen = false; onDuplicate() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}
