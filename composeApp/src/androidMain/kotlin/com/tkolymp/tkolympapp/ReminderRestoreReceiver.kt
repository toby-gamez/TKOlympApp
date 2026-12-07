package com.tkolymp.tkolympapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppLanguage
import com.tkolymp.shared.language.AppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Re-arms training reminders after the system drops or invalidates alarms: reboot, app update,
 * clock or time zone change, and the exact-alarm permission being granted.
 */
class ReminderRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                withTimeout(8_000) {
                    // TKOlympApplication initialises the services asynchronously.
                    while (!ServiceLocator.isInitialized) delay(50)
                    ServiceLocator.languageStorage.getLanguageCode()?.let { AppStrings.setLanguage(AppLanguage.fromCode(it)) }
                    // No new data here: replans the stored trainings.
                    ServiceLocator.notificationService.updateLiveTrainings(emptyList())
                    ServiceLocator.personalEventService.rescheduleAllPersonalEvents()
                }
            } catch (e: Exception) {
                Logger.w("ReminderRestore", "reschedule failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }
}
