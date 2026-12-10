package com.boardified.printing.ui

import com.boardified.printing.domain.EnhanceParams
import com.boardified.printing.domain.PrintSettings

/**
 * In-memory hand-off between the editor, enhancement and print screens so settings survive
 * navigation. Nothing is persisted here; saved presets live in Room.
 */
object SessionState {
    private val params = mutableMapOf<String, EnhanceParams>()
    private val settings = mutableMapOf<String, PrintSettings>()

    fun putParams(documentId: String, value: EnhanceParams) {
        params[documentId] = value
    }

    fun params(documentId: String): EnhanceParams? = params[documentId]

    fun putSettings(documentId: String, value: PrintSettings) {
        settings[documentId] = value
        params[documentId] = value.enhanceParams
    }

    fun settings(documentId: String): PrintSettings? = settings[documentId]
}
