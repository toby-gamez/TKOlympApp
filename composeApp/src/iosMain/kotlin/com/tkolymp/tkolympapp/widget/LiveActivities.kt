package com.tkolymp.tkolympapp.widget

import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.notification.LiveActivityBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Swift's door to the live training status: `shared` is not exported to the framework, so iOSApp.swift reaches
 * [LiveActivityBridge] through here.
 */
object LiveActivities {
    /** Set from Swift: receives the plan as JSON whenever it changes. */
    var sync: ((String) -> Unit)?
        get() = LiveActivityBridge.sync
        set(value) { LiveActivityBridge.sync = value }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Re-sends the stored plan. An activity can only be started while the app is in the foreground, so the app
     * calls this whenever it becomes active (a training may have entered its window while the app was closed).
     */
    fun resync() {
        if (!ServiceLocator.isInitialized) return
        scope.launch {
            // No fetched events: the stored plan is kept, only trainings that have started drop out.
            try { ServiceLocator.notificationService.updateLiveTrainings(emptyList()) } catch (e: Exception) {
                Logger.d("LiveActivities", "resync failed: ${e.message}")
            }
        }
    }
}
