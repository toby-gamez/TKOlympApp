package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.components.platform.MenuItem
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.launch
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.writeToURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.darwin.NSObject

/** Receives the picked file. Held by the composition: UIDocumentPickerViewController keeps its delegate weakly. */
private class JsonPickerDelegate(var onPicked: (NSURL) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        (didPickDocumentsAtURLs.firstOrNull() as? NSURL)?.let(onPicked)
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberNotificationFileMenu(
    onGetExportJson: () -> String,
    onImportJson: (String) -> Unit,
    onMessage: (String) -> Unit
): List<MenuItem> {
    val scope = rememberCoroutineScope()
    val currentExport by rememberUpdatedState(onGetExportJson)
    val currentImport by rememberUpdatedState(onImportJson)
    val currentMessage by rememberUpdatedState(onMessage)
    val pickerDelegate = remember {
        JsonPickerDelegate { url ->
            scope.launch {
                try {
                    url.startAccessingSecurityScopedResource()
                    val data = NSData.create(contentsOfURL = url)
                    url.stopAccessingSecurityScopedResource()
                    val str = data?.let { NSString.create(it, NSUTF8StringEncoding)?.toString() } ?: return@launch
                    currentImport(str)
                } catch (_: Exception) {
                    currentMessage(AppStrings.current.importExport.importFailed)
                }
            }
        }
    }

    val strings = AppStrings.current.importExport
    return listOf(
        MenuItem(strings.exportJson) {
            scope.launch {
                try {
                    val data = (currentExport() as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return@launch
                    val dir = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).firstOrNull() as? String
                        ?: return@launch
                    val fileUrl = NSURL.fileURLWithPath("$dir/notification_settings.json")
                    data.writeToURL(fileUrl, atomically = true)
                    val share = UIActivityViewController(activityItems = listOf(fileUrl), applicationActivities = null)
                    topViewController()?.presentViewController(share, animated = true, completion = null)
                    currentMessage(AppStrings.current.importExport.exportSuccessful)
                } catch (_: Exception) {
                    currentMessage(AppStrings.current.importExport.exportFailed)
                }
            }
        },
        MenuItem(strings.importJson) {
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeJSON))
            picker.delegate = pickerDelegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        },
    )
}
