package com.boardified.printing.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

private val DOCUMENT_MIME_TYPES = arrayOf(
    "application/pdf",
    "image/*",
    "text/plain",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
)

@Composable
fun rememberDocumentPicker(onPicked: (List<Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onPicked(uris)
    }
    return { launcher.launch(DOCUMENT_MIME_TYPES) }
}

@Composable
fun rememberImagePicker(onPicked: (List<Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onPicked(uris)
    }
    return { launcher.launch(arrayOf("image/*")) }
}

@Composable
fun rememberCreatePdf(onCreated: (Uri?) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        onCreated(uri)
    }
    return { suggestedName -> launcher.launch(suggestedName) }
}

@Composable
fun rememberOpenTree(onPicked: (Uri?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        onPicked(uri)
    }
    return { launcher.launch(null) }
}

@Composable
fun rememberSaveHistory(onCreated: (Uri?) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        onCreated(uri)
    }
    return { name -> launcher.launch(name) }
}

/**
 * Launches the device camera through ACTION_IMAGE_CAPTURE and returns a FileProvider URI of
 * the captured photo, which is then imported like any other document.
 */
@Composable
fun rememberCameraCapture(onCaptured: (Uri?) -> Unit): () -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Uri?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        onCaptured(if (success) pending else null)
    }
    return {
        runCatching {
            val dir = File(context.cacheDir, "scans").apply { mkdirs() }
            val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pending = uri
            launcher.launch(uri)
        }.onFailure { onCaptured(null) }
    }
}
