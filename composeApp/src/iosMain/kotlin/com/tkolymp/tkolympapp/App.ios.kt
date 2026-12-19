package com.tkolymp.tkolympapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.appearance.AppearanceSettings
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.platform.applyThemeToWindows
import com.tkolymp.tkolympapp.platform.clearImageCaches
import com.tkolymp.tkolympapp.widget.WidgetSync
import platform.Foundation.NSBundle
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidEnterBackgroundNotification

@Composable
fun App() {
    val themeMode by AppearanceSettings.themeMode.collectAsStateWithLifecycle()
    LaunchedEffect(themeMode) { applyThemeToWindows(themeMode) }

    // Home-screen widgets read a snapshot the app writes: refresh it once the services are up and
    // whenever the app goes to the background (the usual moment someone then looks at the home screen).
    LaunchedEffect(Unit) {
        while (!ServiceLocator.isInitialized) kotlinx.coroutines.delay(100)
        WidgetSync.refresh()
        NSNotificationCenter.defaultCenter.addObserverForName(
            UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue
        ) { _ -> WidgetSync.refresh() }
    }

    // One-time system setup of the native glass controls, paid while the first screen is idle instead of on the
    // first tab switch (see prewarmNativeControls).
    LaunchedEffect(Unit) {
        while (!ServiceLocator.isInitialized) kotlinx.coroutines.delay(100)
        kotlinx.coroutines.delay(2_000)
        com.tkolymp.tkolympapp.platform.prewarmNativeControls()
    }

    // App-icon quick actions carry titles in the app language: re-publish when it changes.
    LaunchedEffect(Unit) {
        AppStrings.languageFlow.collect { AppShortcuts.publish() }
    }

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
                    try { deleteFiles?.invoke() } finally { clearImageCaches(); WidgetSync.clear() }
                }
            }
        }
    )
}
