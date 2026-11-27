package com.tkolymp.shared.systemcalendar

interface ISystemCalendarService {
    /** true = added (or the add UI was opened), false = failed, null = the user cancelled: show nothing. */
    suspend fun addEvent(
        title: String,
        description: String?,
        location: String?,
        startMs: Long,
        endMs: Long,
        weeklyRepeatCount: Int?
    ): Boolean?
}
