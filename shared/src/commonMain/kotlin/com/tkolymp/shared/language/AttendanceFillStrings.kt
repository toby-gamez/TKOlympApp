package com.tkolymp.shared.language

/** Trainer attendance filling: the overview banner and the attendance screen. Placeholders: {n}, {date}; the banner shows the count itself next to [bannerTitle]. */
data class AttendanceFillStrings(
    val bannerTitle: String = "events without attendance",
    val bannerSubtitle: String = "{n} people still unfilled · tap to fill in",
    val screenTitle: String = "Fill in attendance",
    val markDayAttended: String = "Everyone attended",
    val markEventAttended: String = "All attended",
    /** Group events: everyone not yet filled in (the trainer marks the absent few first, then confirms the rest). */
    val markRestAttended: String = "Rest attended",
    val confirmEventText: String = "Everyone in {event} without attendance yet will be set to Present. Mark the absent ones first.",
    val confirmDayTitle: String = "Mark {n} people as attended?",
    val confirmDayText: String = "All unfilled attendance in lessons on {date} will be set to Attended. Other events stay untouched.",
    val pendingPeople: String = "{n} unfilled",
    val allFilled: String = "All attendance is filled in",
    val allFilledHint: String = "Events of this season you train will appear here as soon as they start.",
    val saveFailed: String = "Some attendance could not be saved",
    val untitledEvent: String = "Lesson",
    /** Trainer's note on one person's attendance. */
    val note: String = "Attendance note",
    /** Trainer marks someone else as present: not stats.attendanceAttended ("I attended"). */
    val attended: String = "Present",
    val summaryTitle: String = "Your season",
    val summaryLessons: String = "Lessons",
    /** Group trainings, called "vedené" (led) in the club, never "skupinovky". */
    val summaryGroups: String = "Guided",
    val summaryFilled: String = "Attendance filled in",
    val summaryUnfilledEvents: String = "Events to fill in",
)
