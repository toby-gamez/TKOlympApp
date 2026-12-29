package com.tkolymp.shared.language

data class WidgetStrings(
    val myTrainings: String = "My Trainings",
    val notLoggedIn: String = "Not logged in",
    val noUpcomingEvents: String = "No upcoming trainings",
    val myNearestEvent: String = "My Next Training",
    val noNearestEvent: String = "No upcoming trainings",
    val noUpcomingBirthdays: String = "No upcoming birthdays",
    val turns: String = "turns",
    val todayLabel: String = "Today",
    val tomorrowLabel: String = "Tomorrow",
    val inXDays: String = "In %d days",
    val inFewDays: String = inXDays,
    val daysAway: String = "days away",
    val dayAway: String = "day away",
    val fewDaysAway: String = daysAway,
    val startCountdown: String = "Countdown",
    val stopCountdown: String = "Stop countdown",
    val previousTrainings: String = "Previous trainings",
    val nextTrainings: String = "Next trainings",
    val toolboxConfigTitle: String = "Configure Toolbox",
    val toolboxConfigShown: String = "Shown on widget",
    val toolboxConfigAddMore: String = "Add more",
    val toolboxConfigShowLabels: String = "Show labels",
    val toolboxConfigMaxItems: String = "Up to 5 items",
) {
    fun daysAwayLabel(days: Int): String = pluralForm(days, dayAway, fewDaysAway, daysAway)

    fun formatBirthdayLabel(daysUntil: Int, age: Int): String {
        val prefix = when (daysUntil) {
            0 -> todayLabel
            1 -> tomorrowLabel
            else -> pluralForm(daysUntil, inXDays, inFewDays, inXDays).replace("%d", daysUntil.toString())
        }
        return "$prefix · $turns $age"
    }
}
