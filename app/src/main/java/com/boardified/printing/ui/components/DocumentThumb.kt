package com.boardified.printing.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.pdf.PdfTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.LinkedHashMap

/** Small in-memory thumbnail cache so scrolling document lists stays smooth. */
object ThumbnailCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 32
    }

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache[key] }

    fun put(key: String, bitmap: ImageBitmap) = synchronized(cache) { cache[key] = bitmap }

    suspend fun load(document: DocumentInfo, maxDimension: Int = 320): ImageBitmap? = withContext(Dispatchers.IO) {
        get(document.id)?.let { return@withContext it }
        val file = File(document.path)
        if (!file.exists()) return@withContext null
        val bitmap: Bitmap? = if (document.isPdf) {
            PdfTools.renderPage(file, 0, maxDimension, forPrint = false)
        } else {
            PdfTools.loadImage(file, maxDimension)
        }
        bitmap?.let {
            val image = it.asImageBitmap()
            put(document.id, image)
            image
        }
    }
}

@Composable
fun PageThumb(
    document: DocumentInfo,
    page: Int,
    modifier: Modifier = Modifier,
    corner: Dp = 10.dp,
    selected: Boolean = false
) {
    val key = "${document.id}#$page"
    var image by remember(key) { mutableStateOf(ThumbnailCache.get(key)) }
    LaunchedEffect(key) {
        if (image == null) {
            val loaded = withContext(Dispatchers.IO) {
                val file = File(document.path)
                if (!file.exists()) null
                else if (document.isPdf) PdfTools.renderPage(file, page, 240, forPrint = false)
                else PdfTools.loadImage(file, 240)
            }
            if (loaded != null) {
                val bitmap = loaded.asImageBitmap()
                ThumbnailCache.put(key, bitmap)
                image = bitmap
            }
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val current = image
        if (current != null) {
            Image(
                bitmap = current,
                contentDescription = "Page ${page + 1}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                Icons.Outlined.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun DocumentThumb(
    document: DocumentInfo,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
    showPlaceholder: Boolean = true
) {
    var image by remember(document.id) { mutableStateOf(ThumbnailCache.get(document.id)) }
    LaunchedEffect(document.id) {
        if (image == null) image = ThumbnailCache.load(document)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val current = image
        if (current != null) {
            Image(
                bitmap = current,
                contentDescription = document.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else if (showPlaceholder) {
            Icon(
                if (document.isImage) Icons.Outlined.Image else Icons.Outlined.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
