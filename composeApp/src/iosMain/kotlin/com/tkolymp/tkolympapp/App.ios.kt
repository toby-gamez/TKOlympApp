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
import com.tkolymp.tkolympapp.platform.trimImageMemory
import com.tkolymp.tkolympapp.widget.WidgetSync
import platform.Foundation.NSBundle
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import com.tkolymp.tkolympapp.util.FirstContent

/** A full Kotlin/Native GC off the main thread, so freed heap pages can go back to the system. */
@OptIn(kotlin.native.runtime.NativeRuntimeApi::class)
private fun collectGarbage() {
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
        kotlin.native.runtime.GC.collect()
    }
}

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
        ) { _ ->
            WidgetSync.refresh()
            // iOS ends the largest background apps first: give back what is cheap to rebuild.
            trimImageMemory(all = false)
            collectGarbage()
        }
    }

    // Nothing reacted to memory pressure before: decoded images and the service cache stayed until the app was killed.
    LaunchedEffect(Unit) {
        NSNotificationCenter.defaultCenter.addObserverForName(
            UIApplicationDidReceiveMemoryWarningNotification, null, NSOperationQueue.mainQueue
        ) { _ ->
            trimImageMemory(all = true)
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
                if (ServiceLocator.isInitialized) try { ServiceLocator.cacheService.clear() } catch (_: Exception) {}
                collectGarbage()
            }
        }
    }

    // One-time system setup of the native glass controls, paid while the first screen is idle instead of on the
    // first tab switch (see prewarmNativeControls). It used to fire 2 s after the services came up, which landed
    // while the first screen was still loading; now it waits for that screen's content (at most 15 s).
    LaunchedEffect(Unit) {
        while (!ServiceLocator.isInitialized) kotlinx.coroutines.delay(100)
        kotlinx.coroutines.withTimeoutOrNull(15_000) { FirstContent.shown.first { it } }
        kotlinx.coroutines.delay(1_000)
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
