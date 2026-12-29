package com.tkolymp.shared.viewmodels

import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.people.AttendedEvent
import com.tkolymp.shared.people.PeopleService
import com.tkolymp.shared.people.PersonDetails
import com.tkolymp.shared.user.CohortDisplay
import com.tkolymp.shared.user.CurrentUser
import com.tkolymp.shared.user.ProfileDerivedState
import com.tkolymp.shared.user.PersonUpdateRequest
import com.tkolymp.shared.user.UserService
import com.tkolymp.shared.user.deriveProfileState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.jsonObject
import androidx.compose.runtime.Immutable
import com.tkolymp.shared.json.AppJson

@Immutable
data class ProfileState(
    val person: PersonDetails? = null,
    val currentUser: CurrentUser? = null,
    val coupleIds: List<String> = emptyList(),
    val derived: ProfileDerivedState = ProfileDerivedState(
        titleText = null, addrText = null, emailText = null,
        activeCoupleNames = emptyList(), cohortItems = emptyList(),
        personFields = emptyList(), currentUserFields = emptyList(), addressFields = emptyList(),
        personalList = emptyList(), contactList = emptyList(), externalList = emptyList(), otherList = emptyList()
    ),
    /** Full detail of the signed-in person (couples, age groups, federation data); null until loaded or offline. */
    val detail: PersonDetails? = null,
    /** ISO datetime of the last lesson; null when unknown or not readable. */
    val lastLessonAt: String? = null,
    /** Trainings the person attended, newest first. */
    val attendedEvents: List<AttendedEvent> = emptyList(),
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

class ProfileViewModel(
    private val userService: UserService = ServiceLocator.userService,
    private val tokenStorage: com.tkolymp.shared.storage.ITokenStorage = ServiceLocator.tokenStorage,
    private val peopleService: () -> PeopleService = { ServiceLocator.peopleService }
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = _state.asStateFlow()

    suspend fun load() {
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            withContext(Dispatchers.Default) {
                var pid = try { userService.getCachedPersonId() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("ProfileViewModel", "getCachedPersonId failed: ${e.message}"); null }
                if (pid.isNullOrBlank()) {
                    // login could not resolve the person (flaky first request) — try again now
                    pid = try { userService.fetchAndStorePersonId() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("ProfileViewModel", "fetchAndStorePersonId failed: ${e.message}"); null }
                    if (!pid.isNullOrBlank()) try { userService.fetchAndStoreActiveCouples() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                }

                if (!pid.isNullOrBlank()) {
                    val cachedPerson = try { userService.getCachedPersonDetails() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("ProfileViewModel", "getCachedPersonDetails (pre-check) failed: ${e.message}"); null }
                    val cachedPersonJson = try { userService.getCachedPersonDetailsJson() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("ProfileViewModel", "getCachedPersonDetailsJson failed: ${e.message}"); null }
                    val needsRefetch = try {
                        if (cachedPerson == null || cachedPersonJson.isNullOrBlank()) true
                        else {
                            val parsed = try { AppJson.parseToJsonElement(cachedPersonJson).jsonObject } catch (_: Exception) { null }
                            val hasActiveCouples = parsed?.get("activeCouplesList") != null
                            val hasCohorts = parsed?.get("cohortMembershipsList") != null
                            val hasEmail = parsed?.get("email") != null || parsed?.get("uEmail") != null
                            val hasCstsProgress = parsed?.containsKey("cstsProgressList") == true
                            val hasNote = parsed?.containsKey("note") == true && parsed.containsKey("nationalIdNumber") && parsed.containsKey("taxIdentificationNumber")
                            !(hasActiveCouples && hasCohorts && hasEmail && hasCstsProgress && hasNote)
                        }
                    } catch (_: Exception) { true }
                    if (needsRefetch) {
                        try { userService.fetchAndStorePersonDetails(pid) } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("ProfileViewModel", "fetchAndStorePersonDetails failed: ${e.message}") }
                    }
                }

                val person = try { userService.getCachedPersonDetails() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("ProfileViewModel", "getCachedPersonDetails failed: ${e.message}"); null }
                val currentUser = try { userService.getCachedCurrentUser() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("ProfileViewModel", "getCachedCurrentUser failed: ${e.message}"); null }
                val coupleIds = try { userService.getCachedCoupleIds() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("ProfileViewModel", "getCachedCoupleIds failed: ${e.message}"); emptyList() }
                val derived = deriveProfileState(person, currentUser, coupleIds)

                _state.value = _state.value.copy(person = person, currentUser = currentUser, coupleIds = coupleIds, derived = derived, isLoading = false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (ex: Exception) {
            _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: com.tkolymp.shared.language.AppStrings.current.errorMessages.errorLoadingProfile, ex))
        }
    }

    /**
     * Loads what only the profile screen shows on top of the cached person. Call after [load]. Every part is
     * optional: on failure (offline, no permission) the previous value stays and no error is raised.
     */
    suspend fun loadExtras() {
        val pid = _state.value.person?.id ?: return
        suspend fun <T> optional(block: suspend () -> T): T? =
            try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

        optional { peopleService().fetchPerson(pid) }?.let { d -> _state.update { it.copy(detail = d) } }
        optional { peopleService().fetchPersonLastLessonAt(pid) }?.let { at -> _state.update { it.copy(lastLessonAt = at) } }
        optional { peopleService().fetchPersonAttendedEvents(pid) }?.let { list -> _state.update { it.copy(attendedEvents = list) } }
    }

    /** Saves [request] for the signed-in person; returns null on success or a user-facing error message. */
    suspend fun savePerson(request: PersonUpdateRequest): String? {
        val strings = com.tkolymp.shared.language.AppStrings.current
        return try {
            val pid = userService.getCachedPersonId()
            when {
                pid.isNullOrBlank() -> strings.cannotDetermineUserId
                userService.updatePerson(pid, request) -> null
                else -> "${strings.saveFailed}: ${userService.getLastApiError() ?: "?"}"
            }
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            ex.message ?: strings.saveFailed
        }
    }

    /** Sets ([jpegBytes] given) or removes (null) the profile photo; returns null on success or an error message. */
    suspend fun setAvatar(jpegBytes: ByteArray?): String? {
        val strings = com.tkolymp.shared.language.AppStrings.current
        return try {
            val pid = userService.getCachedPersonId()
            val ok = when {
                pid.isNullOrBlank() -> return strings.cannotDetermineUserId
                jpegBytes == null -> userService.removeAvatar(pid)
                else -> userService.uploadAvatar(pid, jpegBytes)
            }
            if (ok) { load(); null }
            else userService.getLastApiError()?.takeIf { it.isNotBlank() }?.let { "${strings.profile.photoUpdateFailed}: $it" } ?: strings.profile.photoUpdateFailed
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            strings.profile.photoUpdateFailed
        }
    }

    /** Changes the password; returns null on success or a user-facing error message. */
    suspend fun changePassword(oldPass: String, newPass: String): String? {
        val strings = com.tkolymp.shared.language.AppStrings.current
        return try {
            if (userService.changePassword(oldPass, newPass)) null
            else userService.getLastApiError()?.takeIf { it.isNotBlank() }?.let { "${strings.changePasswordFailed}: $it" } ?: strings.changePasswordFailed
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            val cause = generateSequence(ex.cause) { it.cause }.mapNotNull { it.message }.firstOrNull()
            "${strings.changePasswordFailed}: ${cause ?: ex.message ?: ex}"
        }
    }

    /**
     * Signs the user out. [onSignedOut] runs as soon as the credentials and cached account are gone, so the
     * UI can show the login screen at once instead of waiting for the slower cleanup (push topics, files,
     * notifications). The whole thing is non-cancellable: leaving the profile screen (which cancels the
     * caller's scope) must not abort a half-finished logout, or the next tap would find it half done.
     */
    suspend fun logout(onSignedOut: () -> Unit = {}) = withContext(NonCancellable) {
        // Cohort push topics are per-device FCM subscriptions, not per-account: unless dropped the next
        // person to log in on this device keeps receiving the previous user's group (coach) messages.
        // Read the cohort ids before userService.clear() wipes the cached person.
        val cohortIds = try {
            userService.getCachedPersonDetails()?.cohortMembershipsList
                ?.mapNotNull { it.cohort?.id }?.toSet().orEmpty()
        } catch (_: Exception) { emptySet() }
        try { tokenStorage.clear() } catch (_: Exception) {}
        try { userService.clear() } catch (_: Exception) {}
        try { ServiceLocator.cacheService.clear() } catch (_: Exception) {}
        OtherViewModel.clearCache()
        onSignedOut()
        // Everything below is personal data of the account that just logged out; a shared or handed-over
        // device must not show it offline, in widgets or as reminders for the next user.
        try { ServiceLocator.offlineDataStorage.deleteByPrefix("") } catch (_: Exception) {}
        try { ServiceLocator.notificationScheduler.cancelAllNotifications() } catch (_: Exception) {}
        try {
            val notifications = ServiceLocator.notificationStorage
            notifications.saveScheduledNotifications(emptyList())
            notifications.saveLiveTrainings(emptyList())
            notifications.saveReceivedNotifications(emptyList())
            notifications.saveEventReminders(emptyList())
            notifications.saveScheduledBirthdayNotificationIds(emptyList())
        } catch (_: Exception) {}
        try { withContext(Dispatchers.Default) { ServiceLocator.localFilesCleaner?.invoke() } } catch (_: Exception) {}
        // Last and bounded: an offline logout must not hang on Play Services.
        if (cohortIds.isNotEmpty()) {
            try { withTimeoutOrNull(5_000) { ServiceLocator.topicManager?.updateSubscriptions(emptySet(), cohortIds) } } catch (_: Exception) {}
        }
    }
}
