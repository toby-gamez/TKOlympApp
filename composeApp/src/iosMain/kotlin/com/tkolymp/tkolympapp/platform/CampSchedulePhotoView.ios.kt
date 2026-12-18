package com.tkolymp.tkolympapp.platform

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToURL

/** Thumbnail of the uploaded schedule photo; a tap opens it full screen (pinch to zoom), as on Android. */
@Composable
actual fun CampSchedulePhotoThumbnail(photoBytes: ByteArray, modifier: Modifier) {
    val bitmap: ImageBitmap? = remember(photoBytes) {
        try { org.jetbrains.skia.Image.makeFromEncoded(photoBytes).toComposeImageBitmap() } catch (_: Exception) { null }
    }
    var expanded by remember { mutableStateOf(false) }
    // The full-screen viewer takes a URL, so the photo is written to a temporary file once.
    var fileUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(photoBytes) {
        fileUrl = withContext(Dispatchers.Default) { writeViewFile(photoBytes) }
    }

    if (bitmap == null) return
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .clickable { expanded = true }
    )
    if (expanded) {
        fileUrl?.let { FullscreenImageViewer(imageUrl = it, onDismiss = { expanded = false }) }
            ?: run { expanded = false }
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun writeViewFile(bytes: ByteArray): String? {
    val dir = NSURL.fileURLWithPath(NSTemporaryDirectory()).URLByAppendingPathComponent("camp_schedule") ?: return null
    NSFileManager.defaultManager.createDirectoryAtURL(dir, withIntermediateDirectories = true, attributes = null, error = null)
    val file = dir.URLByAppendingPathComponent("view_photo.jpg") ?: return null
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    return if (data.writeToURL(file, atomically = true)) file.absoluteString else null
}
