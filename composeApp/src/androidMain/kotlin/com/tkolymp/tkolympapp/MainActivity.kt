package com.tkolymp.tkolympapp

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.lifecycleScope
import com.tkolymp.tkolympapp.platform.appVersionCode
import com.tkolymp.tkolympapp.platform.appVersionName
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.messaging.FirebaseMessaging
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppLanguage
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.language.getDeviceLanguageCode
import com.tkolymp.shared.storage.LanguageStorage
import com.tkolymp.tkolympapp.widget.WidgetUpdateWorker
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

@SuppressLint("InvalidFragmentVersionForActivityResult")
// Key written by OnboardingStorage.setAnalyticsConsentAccepted() in the "tkolymp_prefs" file: set when the consent
// screen or the legal-update dialog (both disclose the analytics) is accepted, not by the older privacy consent.
private const val ANALYTICS_CONSENT_KEY = "analytics_consent_accepted"

private val DEEP_LINK_ROUTE_PATTERN = Regex("^[a-z][A-Za-z0-9_-]{0,40}(/[A-Za-z0-9_-]{1,40}){0,3}(\\?[A-Za-z0-9_=&-]{1,80})?$")

class MainActivity : ComponentActivity() {
    private val requestNotificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // permission result handled; we don't strictly need to do anything here
    }

    // Analytics collection is off in the manifest; it is switched on only after the analytics consent is stored.
    private val consentPrefs by lazy { getSharedPreferences("tkolymp_prefs", Context.MODE_PRIVATE) }
    private val consentListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == ANALYTICS_CONSENT_KEY) syncAnalyticsConsent()
    }

    private var analyticsApplied: Boolean? = null

    private fun syncAnalyticsConsent() {
        val accepted = consentPrefs.getBoolean(ANALYTICS_CONSENT_KEY, false)
        if (accepted == analyticsApplied) return
        val wasCollecting = analyticsApplied == true
        analyticsApplied = accepted
        try {
            val analytics = FirebaseAnalytics.getInstance(this)
            analytics.setAnalyticsCollectionEnabled(accepted)
            // Withdrawn in Settings: also drop the app instance id and the data not yet uploaded.
            if (wasCollecting && !accepted) analytics.resetAnalyticsData()
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        consentPrefs.unregisterOnSharedPreferenceChangeListener(consentListener)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        syncAnalyticsConsent()
        consentPrefs.registerOnSharedPreferenceChangeListener(consentListener)

        // Store app version for the About screen (read from commonMain via getAppVersion())
        try {
            val pkgInfo = packageManager.getPackageInfo(packageName, 0)
            appVersionName = pkgInfo.versionName
            appVersionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
        } catch (_: Exception) {}

        // A widget/notification tap that cold-starts the app becomes the task's base intent,
        // so Android replays it (extras included) when the app is reopened from Recents or
        // the activity is recreated. Only honour the deep link on a genuinely fresh launch,
        // and strip it so it can't be applied again.
        val launchedFromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        val deepLinkRoute = if (savedInstanceState == null && !launchedFromHistory) {
            // MainActivity is exported, so any app can send this extra: accept only plain in-app route shapes.
            intent.getStringExtra("DEEP_LINK_ROUTE")?.takeIf { DEEP_LINK_ROUTE_PATTERN.matches(it) }
        } else null
        intent.removeExtra("DEEP_LINK_ROUTE")

        // Load language asynchronously before first composition.
        lifecycleScope.launch {
            val savedCode = try { LanguageStorage(this@MainActivity).getLanguageCode() } catch (_: Exception) { null }
            val language = if (savedCode != null) {
                AppLanguage.fromCode(savedCode)
            } else {
                AppLanguage.fromCode(getDeviceLanguageCode())
            }
            AppStrings.setLanguage(language)

            // Re-publishes when the language is changed in the app.
            launch {
                AppStrings.languageFlow.collect {
                    AppShortcuts.publish(this@MainActivity)
                    createNotificationChannels()
                }
            }

            setContent {
                App(initialRoute = deepLinkRoute)
            }

            WidgetUpdateWorker.schedule(this@MainActivity)

            // Přihlášení k topicu 'all' pro broadcast notifikace
            FirebaseMessaging.getInstance().subscribeToTopic("all")
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        Logger.d("FCM", "Subscribed to topic 'all'")
                    } else {
                        Logger.e("FCM", "Topic subscription failed", task.exception)
                    }
                }
        }

        createNotificationChannels()

        // Request runtime notification permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) requestNotificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }

        // Note: UI composition and FCM setup are performed in lifecycleScope.launch above.
    }

    override fun onStop() {
        super.onStop()
        // Login/logout and freshly synced data only reach the widgets on their next refresh,
        // which can be up to 30 minutes away. Refresh now, as the user heads to the home screen.
        WidgetUpdateWorker.scheduleOneshot(this)
    }

    /** Safe to call again: re-creating a channel only updates its name and description. */
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelEvents = NotificationChannel(
                "tkolymp_events",
                AppStrings.current.labels.eventsChannel,
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channelEvents)

            val channelCoach = NotificationChannel(
                "coach",
                AppStrings.current.notifications.fromCoach,
                NotificationManager.IMPORTANCE_HIGH
            )
            channelCoach.description = AppStrings.current.notifications.fromCoach
            nm.createNotificationChannel(channelCoach)
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
