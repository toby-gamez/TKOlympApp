package com.tkolymp.tkolympapp.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The Toolbox widget has no data and no periodic update, so nothing else re-renders it. The host
 * keeps the last RemoteViews, which reference resource IDs of the APK that produced them; after an
 * app update they can fail to inflate ("Couldn't add widget").
 */
suspend fun refreshToolboxWidget(context: Context) {
    try {
        ToolboxWidget().updateAll(context)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        // Best effort: a failed widget refresh must never crash app startup.
    }
}

class ToolboxWidgetPackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                refreshToolboxWidget(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
