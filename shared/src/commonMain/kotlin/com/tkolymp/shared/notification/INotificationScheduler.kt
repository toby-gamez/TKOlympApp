package com.tkolymp.shared.notification

interface INotificationScheduler {
    /**
     * Schedule a notification at ISO datetime minus minutesBefore. Returns trigger epoch millis or null if scheduling skipped.
     */
    suspend fun scheduleNotificationAt(notificationId: String, title: String?, text: String?, isoDateTime: String, minutesBefore: Int, eventId: Long? = null, tab: Int = 0): Long?
    /**
     * Remind [minutesBefore] every occurrence of [recurrence]. [cancelNotification] with the same id
     * removes the whole series. Returns the next trigger epoch millis or null if nothing was scheduled.
     */
    suspend fun scheduleWeeklyNotification(notificationId: String, title: String?, text: String?, recurrence: WeeklyRecurrence, minutesBefore: Int): Long?
    /**
     * Makes the live training status match [trainings]; anything not listed is removed.
     * Android shows a notification, iOS a Live Activity; the default does nothing.
     */
    suspend fun syncLiveTrainings(trainings: List<LiveTraining>) {}
    suspend fun cancelNotification(notificationId: String)
    suspend fun cancelAllNotifications()
    /** Request runtime permissions where applicable (Activity-level request must be performed elsewhere). */
    suspend fun requestPermissions(): Boolean
}
