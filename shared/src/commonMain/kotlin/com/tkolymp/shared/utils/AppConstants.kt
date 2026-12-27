package com.tkolymp.shared.utils

object AppConstants {
    const val WEEKLY_RECURRENCE_MIN_DAYS = 6.5
    const val WEEKLY_RECURRENCE_MAX_DAYS = 7.5
    const val DEFAULT_EVENT_DURATION_MS = 3_600_000L

    const val SYNC_DEBOUNCE_SECONDS = 300L

    /** An automatic (app start) full offline download runs only when the last completed one is older than this. */
    const val FULL_DOWNLOAD_MAX_AGE_SECONDS = 12 * 60 * 60L

    const val FETCH_LIMIT_WEEK   = 200
    const val FETCH_LIMIT_PERIOD = 500
    const val FETCH_LIMIT_FULL   = 1_000
}
