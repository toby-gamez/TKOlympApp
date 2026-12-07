package com.tkolymp.shared.language

/** Price warnings of payment drafts. Placeholders: {price}, {next}, {date}, {days}, {n}. */
data class PaymentHintStrings(
    val expired: String,
    val lastToday: String,
    val lastTomorrow: String,
    val validUntil: String,
    val oneDayLeft: String,
    val fewDaysLeft: String,
    val manyDaysLeft: String,
)
