package com.tkolymp.tkolympapp.platform

import com.tkolymp.shared.Logger
import kotlinx.coroutines.CancellationException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.components.platform.MenuItem
import kotlinx.coroutines.launch

@Composable
actual fun rememberNotificationFileMenu(
    onGetExportJson: () -> String,
    onImportJson: (String) -> Unit,
    onMessage: (String) -> Unit
): List<MenuItem> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val jsonStr = onGetExportJson()
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(jsonStr.toByteArray(Charsets.UTF_8))
                    }
                    onMessage(AppStrings.current.importExport.exportSuccessful)
                } catch (e: CancellationException) { throw e } catch (t: Exception) {
                    Logger.e("NotificationsSettings", "Export failed", t)
                    onMessage(AppStrings.current.importExport.exportFailed)
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val jsonStr = context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                    if (jsonStr != null) {
                        onImportJson(jsonStr)
                    }
                } catch (e: CancellationException) { throw e } catch (t: Exception) {
                    Logger.e("NotificationsSettings", "Import failed", t)
                    onMessage("${AppStrings.current.importExport.importFailed}: ${t.message}")
                }
            }
        }
    }

    return listOf(
        MenuItem(AppStrings.current.importExport.exportJson) { exportLauncher.launch("notification_settings.json") },
        MenuItem(AppStrings.current.importExport.importJson) { importLauncher.launch(arrayOf("application/json", "text/plain")) },
    )
}
