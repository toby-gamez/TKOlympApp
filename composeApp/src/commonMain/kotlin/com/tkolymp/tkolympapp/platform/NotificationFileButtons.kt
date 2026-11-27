package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.components.platform.MenuItem

/**
 * Export / Import menu items for the notification settings, shown as the top bar's overflow
 * (a native pull-down menu on iOS, a DropdownMenu on Android).
 * Android: files via the Storage Access Framework. iOS: share sheet / document picker.
 * [onGetExportJson] supplies the JSON to export, [onImportJson] receives the imported JSON,
 * [onMessage] delivers toast/snackbar text.
 */
@Composable
expect fun rememberNotificationFileMenu(
    onGetExportJson: () -> String,
    onImportJson: (String) -> Unit,
    onMessage: (String) -> Unit
): List<MenuItem>
