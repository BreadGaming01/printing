package com.boardified.printing.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.boardified.printing.domain.DocumentInfo
import java.io.File

object ShareUtil {

    fun shareDocument(context: Context, document: DocumentInfo) {
        runCatching {
            val file = File(document.path)
            require(file.exists()) { "File not found" }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = document.mimeType.ifBlank { "application/pdf" }
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TITLE, document.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, document.name))
        }
    }
}
