package com.boardified.printing.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.boardified.printing.BoardifiedApp
import com.boardified.printing.domain.DarknessPreset
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.domain.EnhanceParams
import com.boardified.printing.domain.EnhancementMode
import com.boardified.printing.domain.PrintSettings
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.enhance.EnhancementEngine
import com.boardified.printing.pdf.PdfTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Editing session for one document: preview, enhancement parameters (non-destructive with
 * undo/redo), page operations, print settings and PDF export.
 */
class EditorViewModel(
    private val app: BoardifiedApp,
    private val documentId: String
) : ViewModel() {

    private val container = app.container

    private val _document = MutableStateFlow<DocumentInfo?>(null)
    val document: StateFlow<DocumentInfo?> = _document.asStateFlow()

    private val _pageCount = MutableStateFlow(1)
    val pageCount: StateFlow<Int> = _pageCount.asStateFlow()

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _params = MutableStateFlow(EnhanceParams())
    val params: StateFlow<EnhanceParams> = _params.asStateFlow()

    private val _preset = MutableStateFlow(DarknessPreset.ORIGINAL)
    val preset: StateFlow<DarknessPreset> = _preset.asStateFlow()

    private val _mode = MutableStateFlow(EnhancementMode.TEXT)
    val mode: StateFlow<EnhancementMode> = _mode.asStateFlow()

    private val _originalPreview = MutableStateFlow<Bitmap?>(null)
    val originalPreview: StateFlow<Bitmap?> = _originalPreview.asStateFlow()

    private val _enhancedPreview = MutableStateFlow<Bitmap?>(null)
    val enhancedPreview: StateFlow<Bitmap?> = _enhancedPreview.asStateFlow()

    private val _previewBusy = MutableStateFlow(false)
    val previewBusy: StateFlow<Boolean> = _previewBusy.asStateFlow()

    private val _selectedPages = MutableStateFlow<Set<Int>>(emptySet())
    val selectedPages: StateFlow<Set<Int>> = _selectedPages.asStateFlow()

    private val _processing = MutableStateFlow<Processing?>(null)
    val processing: StateFlow<Processing?> = _processing.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _settings = MutableStateFlow(PrintSettings())
    val printSettings: StateFlow<PrintSettings> = _settings.asStateFlow()

    private val _revisionCreated = MutableSharedFlow<DocumentInfo>(extraBufferCapacity = 2)
    val revisionCreated: SharedFlow<DocumentInfo> = _revisionCreated.asSharedFlow()

    data class Processing(val title: String, val done: Int, val total: Int)

    private val undoStack = ArrayDeque<EnhanceParams>()
    private val redoStack = ArrayDeque<EnhanceParams>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private var previewJob: Job? = null

    init {
        viewModelScope.launch {
            val defaults = container.settings.settings.first()
            val base = EnhanceParams.forMode(defaults.defaultMode).let { modeParams ->
                if (defaults.defaultDarknessPreset == DarknessPreset.ORIGINAL) modeParams
                else EnhanceParams.forPreset(defaults.defaultDarknessPreset)
            }
            val restored = SessionState.params(documentId)
            if (restored != null) {
                _params.value = restored
            } else {
                _params.value = base
            }
            _mode.value = defaults.defaultMode
            _preset.value = defaults.defaultDarknessPreset
            _settings.value = PrintSettings(
                paperSize = defaults.defaultPaper,
                orientation = defaults.defaultOrientation,
                quality = defaults.defaultQuality,
                colorMode = if (defaults.defaultGrayscale) com.boardified.printing.domain.ColorMode.GRAYSCALE
                else com.boardified.printing.domain.ColorMode.COLOUR,
                duplex = defaults.defaultDuplex,
                marginMm = defaults.defaultMarginMm,
                pagesPerSheet = defaults.defaultPagesPerSheet,
                enhanceParams = base,
                enhancementMode = defaults.defaultMode,
                darknessPreset = defaults.defaultDarknessPreset
            )
            loadDocument(documentId)
        }
    }

    fun loadDocument(id: String) {
        viewModelScope.launch {
            val doc = container.documents.get(id) ?: return@launch
            container.documents.touch(id)
            _document.value = doc
            _pageCount.value = if (doc.isPdf) doc.pageCount.coerceAtLeast(1) else 1
            _currentPage.value = 0
            _selectedPages.value = emptySet()
            renderPreviews()
        }
    }

    // ---------------------------------------------------------------- enhancement

    private var lastParamEditAt = 0L

    fun updateParams(next: EnhanceParams, userInitiated: Boolean = true) {
        val now = System.currentTimeMillis()
        // Coalesce a slider drag into a single undo entry instead of one per pixel.
        if (userInitiated && now - lastParamEditAt > 500) {
            undoStack.addLast(_params.value)
            if (undoStack.size > 40) undoStack.removeFirst()
            redoStack.clear()
        }
        lastParamEditAt = now
        _params.value = next
        _preset.value = DarknessPreset.CUSTOM
        updateUndoRedo()
        _settings.value = _settings.value.copy(enhanceParams = next, darknessPreset = DarknessPreset.CUSTOM)
        SessionState.putParams(documentId, next)
        SessionState.putSettings(documentId, _settings.value)
        schedulePreview()
    }

    fun applyPreset(preset: DarknessPreset) {
        if (preset == DarknessPreset.CUSTOM) return
        undoStack.addLast(_params.value)
        redoStack.clear()
        val next = EnhanceParams.forPreset(preset, _params.value)
        _params.value = next
        _preset.value = preset
        updateUndoRedo()
        _settings.value = _settings.value.copy(enhanceParams = next, darknessPreset = preset)
        SessionState.putParams(documentId, next)
        SessionState.putSettings(documentId, _settings.value)
        schedulePreview()
    }

    fun applyMode(mode: EnhancementMode) {
        undoStack.addLast(_params.value)
        redoStack.clear()
        val next = EnhanceParams.forMode(mode)
        _params.value = next
        _mode.value = mode
        _preset.value = DarknessPreset.CUSTOM
        updateUndoRedo()
        _settings.value = _settings.value.copy(enhanceParams = next, enhancementMode = mode)
        SessionState.putParams(documentId, next)
        SessionState.putSettings(documentId, _settings.value)
        schedulePreview()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_params.value)
        _params.value = previous
        _preset.value = DarknessPreset.CUSTOM
        _settings.value = _settings.value.copy(enhanceParams = previous)
        updateUndoRedo()
        schedulePreview()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_params.value)
        _params.value = next
        _settings.value = _settings.value.copy(enhanceParams = next)
        updateUndoRedo()
        schedulePreview()
    }

    fun resetEnhancement() {
        undoStack.addLast(_params.value)
        redoStack.clear()
        _params.value = EnhanceParams()
        _preset.value = DarknessPreset.ORIGINAL
        _settings.value = _settings.value.copy(
            enhanceParams = EnhanceParams(),
            darknessPreset = DarknessPreset.ORIGINAL
        )
        updateUndoRedo()
        schedulePreview()
    }

    private fun updateUndoRedo() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    // ---------------------------------------------------------------- preview

    fun setPage(index: Int) {
        if (index !in 0 until _pageCount.value) return
        _currentPage.value = index
        _settings.value = _settings.value.copy(currentPage = index)
        renderPreviews()
    }

    fun toggleSelection(index: Int) {
        val current = _selectedPages.value.toMutableSet()
        if (!current.add(index)) current.remove(index)
        _selectedPages.value = current
        _settings.value = _settings.value.copy(
            selectedPages = current,
            pageSelection = if (current.isEmpty()) com.boardified.printing.domain.PageSelection.ALL
            else com.boardified.printing.domain.PageSelection.SELECTED
        )
    }

    fun clearSelection() {
        _selectedPages.value = emptySet()
        _settings.value = _settings.value.copy(pageSelection = com.boardified.printing.domain.PageSelection.ALL)
    }

    private fun schedulePreview() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(180)
            renderPreviews()
        }
    }

    fun renderPreviews() {
        val doc = _document.value ?: return
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _previewBusy.value = true
            val page = _currentPage.value
            val base = withContext(Dispatchers.IO) { renderPageBitmap(doc, page) }
            _originalPreview.value = base
            if (base != null) {
                val enhanced = withContext(Dispatchers.Default) {
                    runCatching { EnhancementEngine.preview(base, _params.value) }.getOrNull()
                }
                _enhancedPreview.value = enhanced
            } else {
                _enhancedPreview.value = null
            }
            _previewBusy.value = false
        }
    }

    private fun renderPageBitmap(doc: DocumentInfo, page: Int): Bitmap? {
        val file = File(doc.path)
        if (!file.exists()) return null
        return if (doc.isPdf) {
            PdfTools.renderPage(file, page, 900, forPrint = false)
        } else {
            PdfTools.loadImage(file, maxDimension = 1200)
        }
    }

    // ---------------------------------------------------------------- page operations

    fun rotatePage(index: Int, degrees: Int) = applyPageOperation("Rotating") { source, out ->
        PdfTools.rotatePages(source, setOf(index), degrees, out)
    }

    fun rotateSelected(degrees: Int) {
        val selection = _selectedPages.value.ifEmpty { setOf(_currentPage.value) }
        applyPageOperation("Rotating") { source, out ->
            PdfTools.rotatePages(source, selection, degrees, out)
        }
    }

    fun deleteSelected() {
        val selection = _selectedPages.value
        if (selection.isEmpty()) {
            _messages.tryEmit("Select the pages you want to delete")
            return
        }
        if (selection.size >= _pageCount.value) {
            _messages.tryEmit("A document needs at least one page")
            return
        }
        applyPageOperation("Deleting pages") { source, out ->
            PdfTools.deletePages(source, selection, out)
        }
    }

    fun extractSelected() {
        val selection = _selectedPages.value.sorted()
        if (selection.isEmpty()) {
            _messages.tryEmit("Select the pages you want to extract")
            return
        }
        applyPageOperation("Extracting pages") { source, out ->
            PdfTools.extractPages(source, selection, out)
        }
    }

    fun movePage(from: Int, to: Int) {
        val count = _pageCount.value
        if (from !in 0 until count || to !in 0 until count || from == to) return
        val order = (0 until count).toMutableList()
        val item = order.removeAt(from)
        order.add(to, item)
        applyPageOperation("Reordering pages") { source, out ->
            PdfTools.reorderPages(source, order, out)
        }
    }

    fun splitIntoChunks(chunkSize: Int) {
        val doc = _document.value ?: return
        if (!doc.isPdf) {
            _messages.tryEmit("Only PDF documents can be split")
            return
        }
        viewModelScope.launch {
            _processing.value = Processing("Splitting document", 0, 1)
            runCatching {
                val dir = File(app.cacheDir, "exports").apply { mkdirs() }
                val parts = withContext(Dispatchers.IO) {
                    PdfTools.splitIntoChunks(File(doc.path), chunkSize, dir, doc.name.substringBeforeLast('.'))
                }
                parts.forEach { part ->
                    container.documents.saveNewFile(part, part.name)
                    part.delete()
                }
                parts.size
            }.onSuccess { count ->
                _messages.emit("Created $count document(s)")
            }.onFailure { _messages.emit(it.message ?: "Split failed") }
            _processing.value = null
        }
    }

    private fun applyPageOperation(title: String, operation: (File, File) -> Unit) {
        val doc = _document.value ?: return
        if (!doc.isPdf) {
            _messages.tryEmit("Page operations need a PDF document")
            return
        }
        viewModelScope.launch {
            _processing.value = Processing(title, 0, 1)
            runCatching {
                val out = File(app.cacheDir, "exports/${UUID.randomUUID()}.pdf").apply { parentFile?.mkdirs() }
                withContext(Dispatchers.IO) { operation(File(doc.path), out) }
                val revision = container.documents.saveRevision(doc, out)
                out.delete()
                revision
            }.onSuccess { revision ->
                _document.value = revision
                _pageCount.value = revision.pageCount.coerceAtLeast(1)
                _currentPage.value = _currentPage.value.coerceIn(0, _pageCount.value - 1)
                _selectedPages.value = emptySet()
                _revisionCreated.emit(revision)
                renderPreviews()
                _messages.emit("$title complete — new revision saved")
            }.onFailure { _messages.emit(it.message ?: "Operation failed") }
            _processing.value = null
        }
    }

    // ---------------------------------------------------------------- settings & export

    fun updatePrintSettings(transform: (PrintSettings) -> PrintSettings) {
        _settings.value = transform(_settings.value)
        SessionState.putSettings(documentId, _settings.value)
    }

    fun savePreset(name: String) {
        val settings = _settings.value
        viewModelScope.launch {
            container.presets.save(
                com.boardified.printing.domain.PrintPreset(
                    name = name,
                    builtIn = false,
                    enhanceParams = _params.value,
                    mode = _mode.value,
                    darknessPreset = _preset.value,
                    paperSize = settings.paperSize,
                    orientation = settings.orientation,
                    colorMode = settings.colorMode,
                    duplex = settings.duplex,
                    fitToPage = settings.fitToPage
                )
            )
            _messages.emit("Preset saved")
        }
    }

    /** Writes the enhanced document to a user-selected SAF location. */
    fun exportPdf(context: Context, destination: Uri, onDone: (Boolean) -> Unit) {
        val doc = _document.value ?: return
        viewModelScope.launch {
            _processing.value = Processing("Preparing PDF", 0, 1)
            runCatching {
                val prepared = container.preparer.prepare(doc, _settings.value) { done, total ->
                    _processing.value = Processing("Preparing PDF", done, total)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destination)?.use { out ->
                        prepared.file.inputStream().use { it.copyTo(out, 64 * 1024) }
                    } ?: error("Cannot write to the selected location")
                }
                prepared.file.delete()
            }.onSuccess {
                _messages.emit("PDF saved")
                onDone(true)
            }.onFailure {
                _messages.emit(it.message ?: "Could not save the PDF")
                onDone(false)
            }
            _processing.value = null
        }
    }

    fun cancelProcessing() {
        _processing.value = null
    }

    companion object {
        fun factory(app: BoardifiedApp, documentId: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    EditorViewModel(app, documentId) as T
            }
    }
}
