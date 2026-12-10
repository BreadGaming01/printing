package com.boardified.printing.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.boardified.printing.BoardifiedApp
import com.boardified.printing.R
import com.boardified.printing.ui.EditorViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.PageThumb
import com.boardified.printing.ui.components.rememberCreatePdf
import com.boardified.printing.util.ShareUtil
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    app: BoardifiedApp,
    documentId: String,
    onBack: () -> Unit,
    onEnhance: (String) -> Unit,
    onPrint: (String) -> Unit,
    onOpenDocument: (String) -> Unit
) {
    val vm: EditorViewModel = viewModel(key = "editor-$documentId", factory = EditorViewModel.factory(app, documentId))
    val document by vm.document.collectAsStateWithLifecycle()
    val pageCount by vm.pageCount.collectAsStateWithLifecycle()
    val currentPage by vm.currentPage.collectAsStateWithLifecycle()
    val original by vm.originalPreview.collectAsStateWithLifecycle()
    val enhanced by vm.enhancedPreview.collectAsStateWithLifecycle()
    val busy by vm.previewBusy.collectAsStateWithLifecycle()
    val selectedPages by vm.selectedPages.collectAsStateWithLifecycle()
    val processing by vm.processing.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    val canRedo by vm.canRedo.collectAsStateWithLifecycle()
    val params by vm.params.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var showPages by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(true) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val createPdf = rememberCreatePdf { uri ->
        if (uri != null) vm.exportPdf(context, uri) { }
    }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        vm.revisionCreated.collect { revision ->
            snackbar.showSnackbar("Saved as a new revision")
        }
    }

    BoardifiedScaffold(
        title = document?.name ?: stringResource(R.string.loading),
        subtitle = document?.let { if (it.isPdf) "${it.pageCount} pages" else "Image" },
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = vm::undo, enabled = canUndo) {
                Icon(Icons.Outlined.Undo, contentDescription = stringResource(R.string.undo))
            }
            IconButton(onClick = vm::redo, enabled = canRedo) {
                Icon(Icons.Outlined.Redo, contentDescription = stringResource(R.string.redo))
            }
            IconButton(onClick = { document?.let { ShareUtil.shareDocument(context, it) } }) {
                Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.share))
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                val bitmap = if (showPreview) enhanced ?: original else original
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Page preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    CircularProgressIndicator()
                }
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { vm.setPage(currentPage - 1) }, enabled = currentPage > 0) {
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous page")
                    }
                    Text(
                        "${currentPage + 1} / $pageCount",
                        style = MaterialTheme.typography.labelLarge
                    )
                    IconButton(
                        onClick = { vm.setPage(currentPage + 1) },
                        enabled = currentPage < pageCount - 1
                    ) {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Next page")
                    }
                }
                if (!params.isNeutral) {
                    TextButton(
                        onClick = { showPreview = !showPreview },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    ) {
                        Text(if (showPreview) stringResource(R.string.enhanced) else stringResource(R.string.original))
                    }
                }
            }

            if (document?.isPdf == true && pageCount > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items((0 until pageCount).toList()) { index ->
                        val isSelected = index in selectedPages
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                PageThumb(
                                    document = document!!,
                                    page = index,
                                    selected = isSelected,
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 74.dp)
                                        .clickable {
                                            if (selectedPages.isEmpty()) vm.setPage(index) else vm.toggleSelection(index)
                                        }
                                )
                                if (isSelected) {
                                    Box(
                                        Modifier
                                            .matchParentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (index == currentPage) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = { onEnhance(documentId) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.enhance_title))
                }
                Button(
                    onClick = { onPrint(documentId) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.print))
                }
                FilledTonalIconButton(onClick = { showPages = true }) {
                    Icon(Icons.Outlined.ViewCarousel, contentDescription = "Pages")
                }
                FilledTonalIconButton(onClick = { createPdf("${document?.name?.substringBeforeLast('.') ?: "document"}_enhanced.pdf") }) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = stringResource(R.string.save_as_pdf))
                }
            }
        }
    }

    if (showPages) {
        ModalBottomSheet(onDismissRequest = { showPages = false }, sheetState = sheetState) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.reorder_pages),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (selectedPages.isEmpty()) "Tap pages to select"
                        else stringResource(R.string.selected_pages, selectedPages.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items((0 until pageCount).toList()) { index ->
                        val selected = index in selectedPages
                        Box {
                            PageThumb(
                                document = document!!,
                                page = index,
                                selected = selected,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .clickable { vm.toggleSelection(index) }
                            )
                            if (selected) {
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                )
                            }
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                    .padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(onClick = { vm.rotateSelected(-90) }) {
                        Icon(Icons.Outlined.RotateLeft, contentDescription = stringResource(R.string.rotate_left))
                    }
                    FilledTonalIconButton(onClick = { vm.rotateSelected(90) }) {
                        Icon(Icons.Outlined.RotateRight, contentDescription = stringResource(R.string.rotate_right))
                    }
                    FilledTonalIconButton(onClick = { vm.extractSelected() }) {
                        Icon(Icons.Outlined.ContentCut, contentDescription = stringResource(R.string.extract))
                    }
                    FilledTonalIconButton(onClick = { vm.deleteSelected() }) {
                        Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_pages))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { vm.clearSelection() }) {
                        Text(stringResource(R.string.clear))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { vm.splitIntoChunks(2) }) { Text("Split every 2") }
                    TextButton(onClick = { vm.splitIntoChunks(5) }) { Text("Split every 5") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { showPages = false }) {
                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.close))
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    processing?.let { state ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { },
            confirmButton = {},
            title = { Text(state.title) },
            text = {
                Column {
                    if (state.total > 1) {
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { state.done.toFloat() / state.total },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("${state.done} / ${state.total}", style = MaterialTheme.typography.bodySmall)
                    } else {
                        androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        )
    }
}
