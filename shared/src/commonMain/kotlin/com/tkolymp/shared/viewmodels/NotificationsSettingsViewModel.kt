package com.tkolymp.shared.viewmodels

import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.notification.LiveTraining
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import com.tkolymp.shared.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import com.tkolymp.shared.people.Person
import com.tkolymp.shared.notification.EventReminder
import com.tkolymp.shared.notification.FilterType
import com.tkolymp.shared.notification.NotificationRule
import com.tkolymp.shared.notification.NotificationSettings
import com.tkolymp.shared.notification.ReceivedMessage
import androidx.compose.runtime.Immutable
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.systemTimeZone

@Immutable
data class NotificationsSettingsState(
    val enabledCategories: Set<String> = emptySet(),
    val settings: NotificationSettings? = null,
    // derived from settings — used directly by screen (no local copy)
    val rules: List<NotificationRule> = emptyList(),
    val globalEnabled: Boolean = true,
    val liveTrainingEnabled: Boolean = false,
    // club data for rule dialogs
    val availableLocations: List<String> = emptyList(),
    val availableTrainers: List<Pair<String, String>> = emptyList(),
    // UI data
    val availableGroups: List<Pair<String, String>> = emptyList(),
    val myCohortIds: Set<String> = emptySet(),
    val coachMessages: List<ReceivedMessage> = emptyList(),
    val reminders: List<EventReminder> = emptyList(),
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

class NotificationsSettingsViewModel(
    private val notificationService: com.tkolymp.shared.notification.NotificationService = ServiceLocator.notificationService,
    private val peopleService: com.tkolymp.shared.people.PeopleService = ServiceLocator.peopleService,
    private val userService: com.tkolymp.shared.user.UserService = ServiceLocator.userService,
    private val clubService: com.tkolymp.shared.club.ClubService = ServiceLocator.clubService,
    private val notificationStorage: com.tkolymp.shared.notification.INotificationStorage = ServiceLocator.notificationStorage,
    private val personalEventService: com.tkolymp.shared.personalevents.PersonalEventService = ServiceLocator.personalEventService,
    private val campScheduleReminderService: com.tkolymp.shared.campschedule.CampScheduleReminderService = ServiceLocator.campScheduleReminderService
) : ViewModel() {
    private val _state = MutableStateFlow(NotificationsSettingsState())
    val state: StateFlow<NotificationsSettingsState> = _state.asStateFlow()

    suspend fun loadSettings() {
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            val settings = try { notificationService.getSettings() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            val prefs = settings?.rules?.flatMap { rule -> rule.types }.orEmpty().toSet()
            _state.value = _state.value.copy(
                enabledCategories = prefs,
                settings = settings,
                rules = settings?.rules ?: emptyList(),
                globalEnabled = settings?.globalEnabled ?: true,
                liveTrainingEnabled = settings?.liveTrainingEnabled ?: false,
                isLoading = false
            )
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoadingSettings, ex))
        }
    }

    suspend fun loadClubData() {
        try {
            val club = withContext(Dispatchers.Default) { clubService.fetchClubData() }
            val locations = club.locations.mapNotNull { it.name?.trim() }
                .filter { it.isNotBlank() && !it.equals("ZRUŠENO", ignoreCase = true) }
                .distinct()
            val trainers = club.trainers.mapNotNull { t ->
                t.person?.let { p ->
                    val name = listOfNotNull(p.firstName, p.lastName).joinToString(" ").trim()
                    val id = p.id ?: return@mapNotNull null
                    if (name.isNotBlank()) Pair(id, name) else null
                }
            }.distinct()
            _state.value = _state.value.copy(availableLocations = locations, availableTrainers = trainers)
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    suspend fun loadUiData() {
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            try {
                val pid = try { userService.getCachedPersonId() } catch (_: Exception) { null }
                if (!pid.isNullOrBlank()) {
                    val cachedPerson = try { userService.getCachedPersonDetails() } catch (_: Exception) { null }
                    val cachedPersonJson = try { userService.getCachedPersonDetailsJson() } catch (_: Exception) { null }
                    val needsRefetch = cachedPerson == null || cachedPersonJson.isNullOrBlank() || !(
                        cachedPersonJson.contains("activeCouplesList") &&
                            cachedPersonJson.contains("cohortMembershipsList")
                        )
                    if (needsRefetch) {
                        try { userService.fetchAndStorePersonDetails(pid) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                    }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}

            val people = try { peopleService.fetchPeople() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList<Person>() }
            val groups = people.flatMap { p -> p.cohortMembershipsList.mapNotNull { it.cohort } }
                .filter { it.isVisible == true }
                .distinctBy { it.id }
                .mapNotNull { c -> c.id?.let { id -> Pair(id, c.name ?: id) } }

            val me = try { userService.getCachedPersonDetails() } catch (_: Exception) { null }
            val myIds = me?.cohortMembershipsList?.mapNotNull { it.cohort?.id }?.toSet() ?: emptySet()

            val msgs = try { notificationStorage.getReceivedNotifications() } catch (_: Exception) { emptyList<ReceivedMessage>() }

            try {
                val subscribe = myIds + "all"
                val allGroupIds = groups.map { it.first }.toSet()
                val unsubscribe = allGroupIds - myIds
                ServiceLocator.topicManager?.updateSubscriptions(subscribe, unsubscribe)
            } catch (_: Exception) {}

            _state.value = _state.value.copy(availableGroups = groups, myCohortIds = myIds, coachMessages = msgs, isLoading = false)
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoadingData, ex))
        }
    }

    suspend fun setGlobalEnabled(enabled: Boolean) {
        val previous = _state.value
        _state.value = _state.value.copy(globalEnabled = enabled, error = null)
        saveCurrentSettings(previous)
    }

    suspend fun setLiveTrainingEnabled(enabled: Boolean) {
        val previous = _state.value
        _state.value = _state.value.copy(liveTrainingEnabled = enabled, error = null)
        saveCurrentSettings(previous)
        refreshLiveTrainings()
    }

    /** Applies a changed switch right away instead of waiting for the next calendar refresh. */
    private suspend fun refreshLiveTrainings() {
        try {
            val settings = _state.value.settings ?: return
            val instances = if (settings.liveTrainingEnabled) {
                val today = Clock.System.todayIn(systemTimeZone())
                val end = today.plus(LiveTraining.HORIZON.inWholeDays.toInt(), DateTimeUnit.DAY)
                withContext(Dispatchers.Default) {
                    ServiceLocator.eventService.fetchEventsGroupedByDay(
                        startRangeIso = "${today}T00:00:00Z",
                        endRangeIso = "${end}T23:59:59Z",
                        onlyMine = true,
                        cacheNamespace = "live_training"
                    ).values.flatten()
                }
            } else emptyList()
            notificationService.updateLiveTrainings(instances)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Logger.w("NotificationsSettings", "live training refresh failed: ${e.message}")
        }
    }

    suspend fun addOrUpdateRule(rule: NotificationRule) {
        val previous = _state.value
        val existingIdx = previous.rules.indexOfFirst { it.id == rule.id }
        val newRules = if (existingIdx >= 0) {
            previous.rules.toMutableList().also { it[existingIdx] = rule }
        } else {
            previous.rules + rule
        }
        _state.value = _state.value.copy(rules = newRules, error = null)
        saveCurrentSettings(previous)
    }

    suspend fun deleteRule(id: String) {
        val previous = _state.value
        _state.value = _state.value.copy(rules = previous.rules.filter { it.id != id }, error = null)
        saveCurrentSettings(previous)
    }

    suspend fun toggleRule(id: String, enabled: Boolean) {
        val previous = _state.value
        val newRules = previous.rules.map { if (it.id == id) it.copy(enabled = enabled) else it }
        _state.value = _state.value.copy(rules = newRules, error = null)
        saveCurrentSettings(previous)
    }

    suspend fun importSettings(settings: NotificationSettings) {
        val previous = _state.value
        _state.value = _state.value.copy(rules = settings.rules, globalEnabled = settings.globalEnabled, error = null)
        saveCurrentSettings(previous)
    }

    /**
     * Persists [_state]'s current rules/globalEnabled. Every caller above mutates state
     * optimistically before calling this, so on failure we roll back to [previousStateOnFailure]
     * (captured by the caller before its mutation) instead of leaving a change on screen that
     * was never actually saved, and surface the failure via [NotificationsSettingsState.error].
     */
    private suspend fun saveCurrentSettings(previousStateOnFailure: NotificationsSettingsState) {
        try {
            val settings = NotificationSettings(
                globalEnabled = _state.value.globalEnabled,
                rules = _state.value.rules,
                liveTrainingEnabled = _state.value.liveTrainingEnabled
            )
            notificationService.updateSettings(settings)
            _state.value = _state.value.copy(settings = settings)
            try { personalEventService.rescheduleAllPersonalEvents() } catch (_: Exception) {}
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = previousStateOnFailure.copy(
                error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex)
            )
        }
    }

    suspend fun loadReminders() {
        try {
            val reminders = notificationService.getReminders()
            _state.value = _state.value.copy(reminders = reminders)
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    suspend fun deleteReminder(id: String) {
        try {
            val reminder = _state.value.reminders.find { it.id == id }
            if (reminder?.campDayIndex != null) {
                // Each camp lesson has its own reminder row/notification — cancel just this one.
                campScheduleReminderService.cancelLessonReminder(reminder)
            } else {
                notificationService.deleteReminder(id)
            }
            _state.value = _state.value.copy(reminders = _state.value.reminders.filter { it.id != id })
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex))
        }
    }

    suspend fun updateReminderMinutes(reminder: EventReminder, minutesBefore: Int) {
        try {
            if (reminder.campDayIndex != null) {
                campScheduleReminderService.updateMinutesForLesson(reminder, minutesBefore)
                val updated = reminder.copy(minutesBefore = minutesBefore)
                val newList = _state.value.reminders.map { if (it.id == reminder.id) updated else it }
                _state.value = _state.value.copy(reminders = newList)
            } else {
                val updated = notificationService.addOrUpdateReminder(reminder.copy(minutesBefore = minutesBefore))
                val newList = _state.value.reminders.map { if (it.id == reminder.id) updated else it }
                _state.value = _state.value.copy(reminders = newList)
            }
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex))
        }
    }

    suspend fun toggleCategory(category: String) {
        val current = _state.value.enabledCategories
        val new = if (current.contains(category)) current - category else current + category
        try {
            val settings = notificationService.getSettings() ?: NotificationSettings(globalEnabled = true, rules = listOf())
            val existingTypeRule = settings.rules.firstOrNull { it.filterType == FilterType.BY_TYPE }
            val updatedTypeRule = (existingTypeRule ?: NotificationRule(
                id = kotlin.random.Random.Default.nextLong().toString(),
                name = "types", enabled = true,
                filterType = FilterType.BY_TYPE,
                locations = listOf(), trainers = listOf(),
                types = listOf(), timesBeforeMinutes = listOf(60)
            )).copy(types = new.toList())
            val newRules = settings.rules.filter { it.filterType != FilterType.BY_TYPE } + updatedTypeRule
            val newSettings = settings.copy(rules = newRules)
            notificationService.updateSettings(newSettings)
            try { personalEventService.rescheduleAllPersonalEvents() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            _state.value = _state.value.copy(enabledCategories = new, settings = newSettings,
                rules = newSettings.rules, globalEnabled = newSettings.globalEnabled)
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorUpdating, ex))
        }
    }
}

