package com.tkolymp.tkolympapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.appearance.AppearanceSettings
import com.tkolymp.tkolympapp.platform.applyThemeToWindows
import com.tkolymp.tkolympapp.platform.clearImageCaches
import platform.Foundation.NSBundle

@Composable
fun App() {
    val themeMode by AppearanceSettings.themeMode.collectAsStateWithLifecycle()
    LaunchedEffect(themeMode) { applyThemeToWindows(themeMode) }

    AppContent(
        platformInit = {
            val baseUrl = NSBundle.mainBundle.objectForInfoDictionaryKey("API_BASE_URL") as? String ?: ""
            val tenantId = NSBundle.mainBundle.objectForInfoDictionaryKey("TENANT_ID") as? String ?: "1"
            try {
                com.tkolymp.shared.initNetworking(baseUrl, tenantId)
            } finally {
                // Coil lives in this module, so its caches join the logout cleanup here.
                val deleteFiles = ServiceLocator.localFilesCleaner
                ServiceLocator.localFilesCleaner = {
                    try { deleteFiles?.invoke() } finally { clearImageCaches() }
                }
            }
        }
    )
}
