package com.tkolymp.shared.language

/** Short labels, fallbacks and onboarding sample texts. No defaults, so every translation has to provide them. */
data class LabelStrings(
    val weekdaysShort: String,
    val daysShort: String,
    val asMyself: String,
    val coupleFallback: String,
    val trainerFallback: String,
    val barcode: String,
    val eventsChannel: String,
    val eventFallbackTitle: String,
    val eventStartingNow: String,
    val newMessage: String,
    val mockGreenGroup: String,
    val mockGoldGroup: String,
    val mockCampLong: String,
    val mockCampShort: String,
    val mockNewsTitle1: String,
    val mockNewsBody1: String,
    val mockNewsTitle2: String,
    val mockNewsBody2: String,
) {
    /** [isoDay]: Monday = 1 … Sunday = 7. */
    fun weekdayShort(isoDay: Int): String = weekdaysShort.split(",").getOrElse(isoDay - 1) { "" }
}
