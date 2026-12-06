package com.tkolymp.tkolympapp.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.club.ClubSettings
import com.tkolymp.shared.widget.WidgetSnapshot
import com.tkolymp.shared.widget.WidgetSnapshotBuilder
import com.tkolymp.tkolympapp.ui.theme.DarkColorScheme
import com.tkolymp.tkolympapp.ui.theme.LightColorScheme
import com.tkolymp.tkolympapp.ui.theme.withClubAccent
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIApplication

/**
 * Keeps the WidgetKit extension's data file up to date. The extension has no Kotlin, network or token, so
 * the app writes [WidgetSnapshot] JSON into the App Group container and asks WidgetKit to reload.
 * WidgetCenter is Swift-only, so iOSApp.swift installs [reloadTimelines].
 */
object WidgetSync {
    const val APP_GROUP = "group.com.tkolymp.tkolympapp"
    private const val FILE_NAME = "widget_snapshot.json"

    /** Set from Swift: `WidgetCenter.shared.reloadAllTimelines()`. */
    var reloadTimelines: (() -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var running: Job? = null

    private fun fileUrl(): NSURL? =
        NSFileManager.defaultManager.containerURLForSecurityApplicationGroupIdentifier(APP_GROUP)
            ?.URLByAppendingPathComponent(FILE_NAME)

    private fun hex(c: Color): String = "#" + (c.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()

    private fun accents(): Pair<String, String> {
        val club = ClubSettings.state.value
        return hex(withClubAccent(LightColorScheme, false, club.accentLight).primary) to
            hex(withClubAccent(DarkColorScheme, true, club.accentDark).primary)
    }

    /** Rebuilds the snapshot from the services and reloads the widgets. Collapses overlapping calls. */
    fun refresh() {
        if (!ServiceLocator.isInitialized || running?.isActive == true) return
        running = scope.launch {
            // Keeps the process alive long enough to finish when this runs as the app goes to the background.
            val task = withContext(Dispatchers.Main) { UIApplication.sharedApplication.beginBackgroundTaskWithExpirationHandler(null) }
            try {
                mutex.withLock {
                    val (light, dark) = accents()
                    write(WidgetSnapshotBuilder.build(read(), light, dark))
                }
            } catch (e: Exception) {
                Logger.d("WidgetSync", "refresh failed: ${e.message}")
            } finally {
                withContext(Dispatchers.Main) { UIApplication.sharedApplication.endBackgroundTask(task) }
            }
        }
    }

    /** Logout: the widgets switch to "not logged in" and nothing personal stays in the shared container. */
    fun clear() {
        running?.cancel()
        try {
            val (light, dark) = accents()
            write(WidgetSnapshotBuilder.loggedOut(light, dark))
        } catch (e: Exception) {
            Logger.d("WidgetSync", "clear failed: ${e.message}")
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun read(): WidgetSnapshot? {
        val url = fileUrl() ?: return null
        val raw = NSString.stringWithContentsOfURL(url, NSUTF8StringEncoding, null) ?: return null
        return WidgetSnapshotBuilder.decode(raw)
    }

    @OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
    private fun write(snapshot: WidgetSnapshot) {
        val url = fileUrl() ?: run { Logger.d("WidgetSync", "no App Group container"); return }
        val json = WidgetSnapshotBuilder.encode(snapshot)
        NSString.create(string = json).writeToURL(url, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        val reload = reloadTimelines ?: return
        scope.launch(Dispatchers.Main) { reload() }
    }
}
