package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

/** Held by the composition: UIDocumentPickerViewController keeps its delegate weakly. */
private class FilePickerDelegate(val onPicked: (NSURL) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        (didPickDocumentsAtURLs.firstOrNull() as? NSURL)?.let(onPicked)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun readPicked(url: NSURL): PickedFile {
    val name = url.lastPathComponent ?: "file"
    val type = url.pathExtension?.let { UTType.typeWithFilenameExtension(it)?.preferredMIMEType } ?: "application/octet-stream"
    val size = url.path?.let { NSFileManager.defaultManager.attributesOfItemAtPath(it, error = null)?.get(NSFileSize) as? NSNumber }?.longLongValue
    val bytes = if (size == null || size > MAX_PICKED_FILE_BYTES) null else NSData.create(contentsOfURL = url)?.toByteArray()
    return PickedFile(name, type, bytes)
}

@Composable
actual fun rememberFilePicker(onPicked: (PickedFile) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val latestOnPicked = rememberUpdatedState(onPicked)
    val delegate = remember {
        FilePickerDelegate { url -> scope.launch { latestOnPicked.value(withContext(Dispatchers.Default) { readPicked(url) }) } }
    }
    return remember {
        {
            // asCopy: the picked file lands in the app's own temporary folder, so no security scope has to be held.
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}
