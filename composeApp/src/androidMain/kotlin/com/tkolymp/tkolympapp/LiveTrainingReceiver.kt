package com.tkolymp.tkolympapp

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.text.format.DateFormat
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.notification.LiveTraining
import com.tkolymp.shared.notification.NotificationSchedulerAndroid
import com.tkolymp.tkolympapp.res.R
import com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary
import com.tkolymp.tkolympapp.widget.deepLinkIntent
import java.util.Date

private const val CHANNEL_ID = "tkolymp_live_training"

/** Draws the countdown to a training, gone once it starts; a Live Update on Android 16+. */
class LiveTrainingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduler = NotificationSchedulerAndroid(context)
        if (intent.action == NotificationSchedulerAndroid.ACTION_LIVE_TRAINING_DISMISSED) {
            scheduler.onLiveTrainingDismissed(intent)
            return
        }
        val training = scheduler.liveTrainingToShow(intent) ?: return
        val now = System.currentTimeMillis()
        // An inexact alarm or a manual clock change can deliver this early: only arm the next one then.
        if (now >= training.showAtEpochMs) show(context, scheduler, training, now)
        scheduler.scheduleNextLiveUpdate(training)
    }

    private fun show(context: Context, scheduler: NotificationSchedulerAndroid, training: LiveTraining, now: Long) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) return
        applySavedLanguage(context)
        val strings = AppStrings.current.notifications
        // Low importance: silent, the ordinary reminders already make the sound.
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, strings.liveTrainingTitle, NotificationManager.IMPORTANCE_LOW)
        )

        val time = DateFormat.getTimeFormat(context).format(Date(training.startEpochMs))
        val status = strings.liveTrainingStartsAt.replace("{0}", time)
        // The trainer is left out when it already is the title.
        val details = listOfNotNull(status, training.location, training.trainer?.takeIf { it != training.title })

        val primary = BrandLightPrimary.toArgb()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(training.title)
            .setContentText(details.joinToString(" · "))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setRequestPromotedOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setColor(primary)
            // A single line in the brand colour: full at the moment the training starts.
            .setStyle(
                NotificationCompat.ProgressStyle()
                    .addProgressSegment(NotificationCompat.ProgressStyle.Segment(100).setColor(primary))
                    .setProgress(training.progressPercent(now))
            )
            // The system counts down to `when` itself, also in the status bar chip.
            .setWhen(training.startEpochMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(training.hideAtEpochMs - now)
            .setDeleteIntent(scheduler.liveDismissIntent(training.instanceId))
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    training.instanceId.hashCode(),
                    deepLinkIntent(context, "event/${training.eventId}?tab=0"),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        NotificationManagerCompat.from(context).notify(
            NotificationSchedulerAndroid.LIVE_NOTIFICATION_TAG, training.instanceId.hashCode(), builder.build()
        )
    }
}
