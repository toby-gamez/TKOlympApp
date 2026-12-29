package com.tkolymp.shared.viewmodels

import androidx.lifecycle.ViewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.days
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.payments.PaymentLoader
import com.tkolymp.shared.payments.ParsedPayment
import com.tkolymp.shared.payments.PaymentProfile
import com.tkolymp.shared.payments.htmlToPlainText
import com.tkolymp.shared.payments.parsePayment
import kotlinx.serialization.json.contentOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import com.tkolymp.shared.utils.asJsonObjectOrNull
import com.tkolymp.shared.utils.asJsonArrayOrNull
import com.tkolymp.shared.utils.str
import com.tkolymp.shared.utils.int
import com.tkolymp.shared.utils.bool
import com.tkolymp.shared.utils.AppConstants
import com.tkolymp.shared.utils.formatTimesWithDateAlways
import com.tkolymp.shared.utils.describeSchedule
import kotlinx.serialization.json.jsonObject
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.event.EventType
import androidx.compose.runtime.Immutable
import com.tkolymp.shared.event.toEventType
import com.tkolymp.shared.registration.computeCanEditRegistration
import com.tkolymp.shared.registration.filterOwnedRegistrations
import com.tkolymp.shared.utils.systemTimeZone
import com.tkolymp.shared.utils.safeLong

@Immutable
data class EventState(
    val eventJson: JsonObject? = null,
    // Parsed display fields
    val eventName: String = "",
    val imageUrl: String? = null,
    val eventType: String = "",
    /** Raw `TrainingDiscipline` names of the event. */
    val disciplines: List<String> = emptyList(),
    val eventDescription: String = "",
    val paymentQrs: List<com.tkolymp.shared.payments.QrPayment> = emptyList(),
    /** Payment details parsed from the trainer's free text; set only when there is no ready QR. */
    val paymentDraft: com.tkolymp.shared.payments.ParsedPayment? = null,
    val paymentProfile: com.tkolymp.shared.payments.PaymentProfile? = null,
    /** The text has images from other hosts that may hold a payment QR; they load only after a tap. */
    val paymentQrImagesPending: Boolean = false,
    val isLoadingPaymentQrImages: Boolean = false,
    /** The user asked to read the images and none of them held a payment QR. */
    val paymentQrImagesNoneFound: Boolean = false,
    val locationName: String? = null,
    val isVisible: Boolean = false,
    val isPublic: Boolean = false,
    val isLocked: Boolean = false,
    val enableNotes: Boolean = false,
    val capacity: Int? = null,
    val remainingPersonSpots: Int? = null,
    val remainingLessons: Int? = null,
    val instances: JsonArray = JsonArray(emptyList()),
    val trainers: JsonArray = JsonArray(emptyList()),
    val cohorts: JsonArray = JsonArray(emptyList()),
    val registrations: JsonArray = JsonArray(emptyList()),
    val trainerDisplayNames: String = "",
    val cohortDisplayNames: String = "",
    val eventDateText: String = "",
    val scheduleText: String? = null,
    val myPersonId: String? = null,
    val myCoupleIds: List<String> = emptyList(),
    val isCancelled: Boolean = false,
    val isPast: Boolean = false,
    val userRegistered: Boolean = false,
    val registerButtonVisible: Boolean = false,
    val registrationActionsRowVisible: Boolean = false,
    val editRegistrationButtonVisible: Boolean = false,
    val ownedRegistrationCount: Int = 0,
    val isDeletingRegistration: Boolean = false,
    val isAddedToCalendar: Boolean = false,
    val firstInstanceIso: String? = null,
    /** Start/end of the shown slot: the selected instance, else first start..last end across instances. */
    val heroStartIso: String? = null,
    val heroEndIso: String? = null,
    val reminderMinutesBefore: Int? = null,
    val reminderId: String? = null,
    val isOffline: Boolean = false,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

sealed class EventSideEffect {
    data class CalendarResult(val success: Boolean) : EventSideEffect()
    data class ReminderResult(val set: Boolean) : EventSideEffect()
    data object ReminderFailed : EventSideEffect()
    data class RegistrationDeleteFailed(val message: String) : EventSideEffect()
}

class EventViewModel(
    private val eventService: com.tkolymp.shared.event.IEventService = ServiceLocator.eventService,
    private val userService: com.tkolymp.shared.user.UserService = ServiceLocator.userService,
    private val calendarStorage: com.tkolymp.shared.storage.ICalendarPreferenceStorage = ServiceLocator.calendarPreferenceStorage,
    private val systemCalendarService: com.tkolymp.shared.systemcalendar.ISystemCalendarService = ServiceLocator.systemCalendarService,
    private val notificationService: com.tkolymp.shared.notification.NotificationService = ServiceLocator.notificationService,
    private val paymentQrImages: com.tkolymp.shared.payments.IPaymentQrImageService? = null
) : ViewModel() {
    private val _state = MutableStateFlow(EventState())
    val state: StateFlow<EventState> = _state.asStateFlow()

    private val _sideEffect = Channel<EventSideEffect>(Channel.BUFFERED)
    val sideEffect: Flow<EventSideEffect> = _sideEffect.receiveAsFlow()

    private var lastInstanceId: Long? = null

    suspend fun loadEvent(eventId: Long, instanceId: Long? = null, forceRefresh: Boolean = false) {
        lastInstanceId = instanceId
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            // Eagerly check if already added to calendar
            val alreadyAdded = try { calendarStorage.isEventInCalendar(eventId) } catch (_: Exception) { false }
            // When offline, don't bypass the CacheService — use whatever was cached recently.
            // forceRefresh=true only makes sense when the network is actually available.
            val isCurrentlyOnline = try { ServiceLocator.networkMonitor.isConnected() } catch (_: Exception) { true }
            Logger.d("EventViewModel", "loadEvent($eventId): online=$isCurrentlyOnline forceRefresh=$forceRefresh")
            val effectiveForceRefresh = forceRefresh && isCurrentlyOnline
            var ev = try { withContext(Dispatchers.Default) { eventService.fetchEventById(eventId, effectiveForceRefresh) } } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                Logger.d("EventViewModel", "fetchEventById($eventId) exception: ${ex.message}"); null }
            Logger.d("EventViewModel", "fetchEventById($eventId) result: ${if (ev == null) "null" else "JsonObject(keys=${ev.keys})"} ")
            var isOfflineUsed = false
            if (ev == null) {
                try {
                    val raw = ServiceLocator.offlineSyncManager.loadEventDetail(eventId)
                    Logger.d("EventViewModel", "offlineSyncManager.loadEventDetail($eventId): ${if (raw == null) "null" else "found (${raw.length} chars)"}")
                    if (raw != null) {
                        ev = AppJson.parseToJsonElement(raw).jsonObject
                        isOfflineUsed = true
                    }
                } catch (ex: Exception) { Logger.d("EventViewModel", "offlineSyncManager.loadEventDetail($eventId) exception: ${ex.message}") }
            }
            // After all fallbacks, if ev is still null there's nothing to show — set an error
            // so the UI can display a retry button instead of a permanent blank state.
            if (ev == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isOffline = !isCurrentlyOnline,
                    error = AppError.notFound(AppStrings.current.events.noEventToShow)
                )
                return
            }
            val eventObj = ev
            var myPerson: String? = null
            var myCouples: List<String> = emptyList()
            try {
                withContext(Dispatchers.Default) {
                    myPerson = try { userService.getCachedPersonId() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("EventViewModel", "getCachedPersonId failed: ${e.message}"); null }
                    myCouples = try { userService.getCachedCoupleIds() } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("EventViewModel", "getCachedCoupleIds failed: ${e.message}"); emptyList() }
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { Logger.d("EventViewModel", "failed to read user cache: ${e.message}") }

            // Derive business-logic fields from loaded JSON.
            // eventInstancesList holds child instances (e.g. camp days); for a single
            // training the list is empty and we treat the event itself as the sole instance.
            val childInstances = eventObj.get("eventInstancesList")?.asJsonArrayOrNull() ?: JsonArray(emptyList())
            val instances = if (childInstances.isNotEmpty()) childInstances else JsonArray(listOf(eventObj))
            val firstDate = instances.firstOrNull()?.asJsonObjectOrNull()?.str("since")
            val lastDate = instances.lastOrNull()?.asJsonObjectOrNull()?.str("until")
            val isPast = try {
                val now = kotlin.time.Clock.System.now()
                when {
                    lastDate != null -> Instant.parse(lastDate) < now
                    firstDate != null -> (Instant.parse(firstDate) + 1.days) < now
                    else -> false
                }
            } catch (_: Exception) { false }

            val registrations = eventObj.get("eventRegistrationsList")?.asJsonArrayOrNull() ?: JsonArray(emptyList())
            val userRegistered = registrations.any { regEl ->
                val reg = regEl.asJsonObjectOrNull() ?: return@any false
                val personId = reg["person"].asJsonObjectOrNull()?.str("id")
                val coupleId = reg["couple"].asJsonObjectOrNull()?.str("id")
                (personId != null && personId == myPerson) || (coupleId != null && coupleId in myCouples)
            }

            val type = eventObj.str("type") ?: ""
            // Offline copies saved before the move to registrationInfo still carry the old isLocked flag.
            val isLocked = eventObj.get("remainingPersonSpots")?.asJsonObjectOrNull()?.bool("registrationOpen")?.not()
                ?: eventObj.bool("isLocked") ?: false
            val isRegistrationOpen = if (isLocked) false else (eventObj.bool("isRegistrationOpen") ?: true)
            // No sign-up while the shown slot is running. Without a selected instance any live one counts.
            val shownInstances = instances.mapNotNull { it.asJsonObjectOrNull() }.filter { inst ->
                if (instanceId != null) inst["id"]?.jsonPrimitive?.safeLong == instanceId
                else inst.bool("isCancelled") != true
            }
            val now = Clock.System.now()
            val isRunning = shownInstances.any { inst ->
                val since = inst.str("since")?.let { Instant.parseOrNull(it) }
                val until = inst.str("until")?.let { Instant.parseOrNull(it) }
                since != null && until != null && since <= now && now < until
            }
            val registerButtonVisible = !isPast && !isRunning && !userRegistered && isRegistrationOpen && !isOfflineUsed
            val registrationActionsRowVisible = !isPast && userRegistered && isRegistrationOpen && !isOfflineUsed
            val ownedRegistrations = filterOwnedRegistrations(registrations, myPerson, myCouples)
            val trainersForEdit = eventObj.get("eventTrainersList")?.asJsonArrayOrNull() ?: JsonArray(emptyList())
            val editRegistrationButtonVisible = type.toEventType() != EventType.LESSON && type.toEventType() != EventType.GROUP &&
                computeCanEditRegistration(type, eventObj.bool("enableNotes") ?: false, trainersForEdit, ownedRegistrations)

            val trainers = eventObj.get("eventTrainersList")?.asJsonArrayOrNull() ?: JsonArray(emptyList())
            val cohorts = eventObj.get("eventTargetCohortsList")?.asJsonArrayOrNull() ?: JsonArray(emptyList())

            val rawName = eventObj.str("name")
            val eventName = when {
                !rawName.isNullOrBlank() -> rawName
                type.toEventType() == EventType.LESSON -> {
                    val t = trainers.firstOrNull()?.asJsonObjectOrNull()
                    (t?.get("person")?.asJsonObjectOrNull()?.str("name") ?: t?.str("name"))?.takeIf { it.isNotBlank() }
                        ?: AppStrings.current.dialogs.noName
                }
                else -> AppStrings.current.dialogs.noName
            }
            val eventDescription = eventObj.str("description") ?: ""
            val locationName = eventObj.get("location")?.asJsonObjectOrNull()?.str("name") ?: eventObj.str("locationText")
            val isVisible = eventObj.bool("isVisible") ?: false
            val isPublic = eventObj.bool("isPublic") ?: false
            val enableNotes = eventObj.bool("enableNotes") ?: false
            val capacity = eventObj.int("capacity")
            val remainingPersonSpots = eventObj.get("remainingPersonSpots")?.asJsonObjectOrNull()?.int("remainingCapacity")
            val remainingLessons = eventObj.int("remainingLessons")

            val trainerDisplayNames = trainers.mapNotNull { trainerEl ->
                val trainer = trainerEl.asJsonObjectOrNull() ?: return@mapNotNull null
                val trainerName = trainer["person"]?.asJsonObjectOrNull()?.str("name")
                    ?: trainer.str("name") ?: AppStrings.current.dialogs.noName
                val lessonsOffered = trainer.int("lessonsOffered")?.takeIf { it > 0 }
                val lessonsRemaining = trainer.int("lessonsRemaining")?.takeIf { it > 0 }
                when {
                    lessonsOffered != null && lessonsRemaining != null ->
                        "$trainerName (${AppStrings.current.events.trainerOffersLabel}: $lessonsOffered, ${AppStrings.current.events.trainerRemainingLabel}: $lessonsRemaining)"
                    else -> trainerName
                }
            }.joinToString(", ")

            val cohortDisplayNames = cohorts.mapNotNull { cohortEl ->
                cohortEl.asJsonObjectOrNull()
                    ?.get("cohort")
                    ?.asJsonObjectOrNull()
                    ?.str("name")
            }.joinToString(", ")

            val isCancelled = if (instanceId != null) {
                instances.any { inst ->
                    val obj = inst.asJsonObjectOrNull() ?: return@any false
                    obj["id"]?.jsonPrimitive?.safeLong == instanceId && obj.bool("isCancelled") == true
                }
            } else if (childInstances.isEmpty()) {
                eventObj.bool("isCancelled") ?: false
            } else {
                childInstances.all { it.asJsonObjectOrNull()?.bool("isCancelled") == true }
            }

            val selectedInstance = if (instanceId != null) {
                instances.firstOrNull { inst ->
                    inst.asJsonObjectOrNull()?.get("id")?.jsonPrimitive?.safeLong == instanceId
                }?.asJsonObjectOrNull()
            } else null

            val eventDateText = when {
                selectedInstance != null -> {
                    val since = selectedInstance.str("since")
                    val until = selectedInstance.str("until")
                    formatTimesWithDateAlways(since, until)
                }
                firstDate != null && lastDate != null && firstDate != lastDate ->
                    "${formatTimesWithDateAlways(firstDate, null)} - ${formatTimesWithDateAlways(lastDate, null)}"
                firstDate != null -> formatTimesWithDateAlways(firstDate, lastDate)
                else -> ""
            }
            val scheduleText = if (selectedInstance != null) null
                               else describeSchedule(instances, AppStrings.currentLanguage.code)

            // Year-less dates in the payment text refer to the event, so the draft needs its last day.
            val eventEnd = (lastDate ?: firstDate)?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val payments = PaymentLoader().load(
                qrHtml = eventDescription,
                draftHtml = eventDescription,
                today = today(),
                eventEnd = eventEnd
            )
            // Image QRs read before come straight from the cache, so a refresh shows them at once
            // instead of flashing the text draft until the images are read again.
            val cachedImageQrs = try {
                imageQrService()?.cachedPayments(eventDescription)?.let { completeImagePayments(it) }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: emptyList()

            // A paylibo link is the trainer's own QR and always wins; an image QR replaces the draft
            // only when it is the same payment (see reconcileImageQrsWithDraft).
            val linkQrs = payments.qrs
            val textDraft = payments.draft?.let { d -> payments.profile?.let { p -> d to p } }
            // The price of a QR that names none is read from the text, even when the text draft itself is not shown.
            val priceText = parsePayment(htmlToPlainText(eventDescription), null, today(), eventEnd)
            textPrice = priceText
            val filledLinkQrs = com.tkolymp.shared.payments.fillAmountlessQrs(linkQrs, priceText, today())
            linkPaymentQrs = filledLinkQrs
            textPaymentDraft = textDraft
            val (shownImageQrs, keptDraft) = com.tkolymp.shared.payments.reconcileImageQrsWithDraft(cachedImageQrs, textDraft?.first, today())
            val paymentQrs = com.tkolymp.shared.payments.fillAmountlessQrs((filledLinkQrs + shownImageQrs).distinct(), priceText, today()).distinct()

            _state.value = _state.value.copy(
                eventJson = ev,
                paymentQrs = paymentQrs,
                paymentDraft = keptDraft,
                paymentProfile = if (keptDraft != null) textDraft?.second else null,
                paymentQrImagesPending = false,
                isLoadingPaymentQrImages = false,
                paymentQrImagesNoneFound = false,
                eventName = eventName,
                imageUrl = com.tkolymp.shared.utils.resolveFileUrl(eventObj.get("coverImage")?.asJsonObjectOrNull()?.str("url")),
                eventType = type,
                disciplines = com.tkolymp.shared.event.parseDisciplines(eventObj["disciplines"]),
                eventDescription = eventDescription,
                locationName = locationName,
                isVisible = isVisible,
                isPublic = isPublic,
                isLocked = isLocked,
                enableNotes = enableNotes,
                capacity = capacity,
                remainingPersonSpots = remainingPersonSpots,
                remainingLessons = remainingLessons,
                instances = instances,
                trainers = trainers,
                cohorts = cohorts,
                registrations = registrations,
                trainerDisplayNames = trainerDisplayNames,
                cohortDisplayNames = cohortDisplayNames,
                eventDateText = eventDateText,
                heroStartIso = selectedInstance?.str("since") ?: firstDate,
                heroEndIso = selectedInstance?.str("until") ?: lastDate,
                scheduleText = scheduleText,
                myPersonId = myPerson,
                myCoupleIds = myCouples,
                isCancelled = isCancelled,
                isPast = isPast,
                userRegistered = userRegistered,
                registerButtonVisible = registerButtonVisible,
                registrationActionsRowVisible = registrationActionsRowVisible,
                editRegistrationButtonVisible = editRegistrationButtonVisible,
                ownedRegistrationCount = ownedRegistrations.size,
                isDeletingRegistration = false,
                isAddedToCalendar = alreadyAdded,
                firstInstanceIso = firstDate,
                reminderMinutesBefore = try { notificationService.getReminderForEvent(eventId)?.minutesBefore } catch (_: Exception) { null },
                reminderId = try { notificationService.getReminderForEvent(eventId)?.id } catch (_: Exception) { null },
                isLoading = false,
                isOffline = isOfflineUsed
            )

            // QR payments drawn as plain images: decoded after the event is shown, so a slow or missing
            // image never delays the screen. Only inline/trusted images are fetched here; other hosts
            // wait for the user (see loadPaymentQrsFromImages).
            paymentImageHtml = eventDescription
            addImagePaymentQrs(ev, paymentImageHtml, allowDownload = false)
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoadingEvent, ex))
        }
    }

    /** Saves a payment from the draft card to Payments (local); the event supplies the title and id. */
    suspend fun saveUnpaidPayment(eventId: Long, payment: com.tkolymp.shared.payments.SavedPayment): Boolean = try {
        val title = _state.value.eventName
        val pid = ServiceLocator.userService.getCachedPersonId()
        com.tkolymp.shared.payments.SavedPaymentsStore(ServiceLocator.offlineDataStorage).upsert(
            pid,
            payment.copy(
                id = com.tkolymp.shared.payments.savedPaymentId(eventId, title, payment.amountMinor, payment.dueDate),
                eventId = eventId,
                title = title,
                savedAt = Clock.System.now().toString()
            )
        )
        true
    } catch (e: CancellationException) { throw e } catch (_: Exception) { false }

    /** HTML of the event currently shown, kept for [loadPaymentQrsFromImages]. */
    private var paymentImageHtml: String = ""
    /** Payments of the event shown, kept so image QRs found later can be merged in again. */
    private var linkPaymentQrs: List<com.tkolymp.shared.payments.QrPayment> = emptyList()
    private var textPaymentDraft: Pair<ParsedPayment, PaymentProfile>? = null
    private var textPrice: ParsedPayment? = null

    private fun today() = Clock.System.todayIn(systemTimeZone())

    /**
     * Downloads the event's images from other hosts and reads payment QRs from them. Called only on
     * the user's tap: the download tells those hosts that someone opened the event.
     */
    suspend fun loadPaymentQrsFromImages() {
        val current = _state.value
        if (current.isLoadingPaymentQrImages || !current.paymentQrImagesPending) return
        val ev = current.eventJson
        _state.value = current.copy(isLoadingPaymentQrImages = true, paymentQrImagesNoneFound = false)
        val added = addImagePaymentQrs(ev, paymentImageHtml, allowDownload = true)
        if (_state.value.eventJson !== ev) return
        _state.value = _state.value.copy(isLoadingPaymentQrImages = false, paymentQrImagesNoneFound = !added)
    }

    /** Adds payments decoded from images; returns true when at least one was found. */
    private suspend fun addImagePaymentQrs(
        ev: JsonObject?,
        html: String,
        allowDownload: Boolean
    ): Boolean {
        if (com.tkolymp.shared.payments.findQrImageSources(html).isEmpty()) return false
        val service = imageQrService() ?: return false
        val found = try { service.findPayments(html, allowDownload) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        val pending = try { service.hasPendingExternalImages(html) } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        if (_state.value.eventJson !== ev) return false
        _state.value = _state.value.copy(paymentQrImagesPending = pending)
        if (found.isEmpty()) return false
        val fromImages = completeImagePayments(found)
        // A newer load (other event or refresh) has replaced the state: do not mix its payments in.
        if (_state.value.eventJson !== ev) return false
        val draft = textPaymentDraft
        val (shown, keptDraft) = com.tkolymp.shared.payments.reconcileImageQrsWithDraft(fromImages, draft?.first, today())
        _state.value = _state.value.copy(
            paymentQrs = com.tkolymp.shared.payments.fillAmountlessQrs((linkPaymentQrs + shown).distinct(), textPrice, today()).distinct(),
            paymentDraft = keptDraft,
            paymentProfile = if (keptDraft != null) draft?.second else null
        )
        return true
    }

    private fun imageQrService(): com.tkolymp.shared.payments.IPaymentQrImageService? =
        paymentQrImages ?: try { ServiceLocator.paymentQrImageService } catch (_: Exception) { null }

    /** Fills in what image QRs often leave out: the birth number as VS, the user's name in the message. */
    private suspend fun completeImagePayments(
        found: List<com.tkolymp.shared.payments.QrPayment>
    ): List<com.tkolymp.shared.payments.QrPayment> {
        if (found.isEmpty()) return found
        val vs = if (found.any { it.variableSymbol == null }) loadNationalIdNumber()?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() } else null
        val name = if (found.any { it.message != null }) loadFullName() else null
        return found.map { pay ->
            pay.copy(
                variableSymbol = pay.variableSymbol ?: vs,
                message = pay.message?.let { com.tkolymp.shared.payments.replaceNamePlaceholder(it, name) }
            )
        }
    }

    private suspend fun loadFullName(): String? = try {
        ServiceLocator.userService.getCachedPersonDetails()
            ?.let { PaymentProfile(null, it.firstName, it.lastName).fullName }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /**
     * The user's personal ID (birth number), used as the payment variable symbol. The website stores
     * it in `nationalIdNumber` or, when that is empty, `taxIdentificationNumber`. Read from the cached
     * profile first, else fetched from the account.
     */
    private suspend fun loadNationalIdNumber(): String? = try {
        val users = ServiceLocator.userService
        val cached = users.getCachedPersonDetails()
        (cached?.nationalIdNumber?.takeIf { it.isNotBlank() } ?: cached?.taxIdentificationNumber?.takeIf { it.isNotBlank() })
            ?: users.getCachedPersonId()?.let { pid ->
                val person = users.fetchAndStorePersonDetails(pid)
                listOf("nationalIdNumber", "taxIdentificationNumber")
                    .firstNotNullOfOrNull { key -> person?.get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } }
            }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /**
     * Removes the user's only registration straight from the event screen (no selection step).
     * No-op unless exactly one owned registration exists; multiple go through the delete screen.
     */
    suspend fun deleteOnlyRegistration(eventId: Long) {
        val s = _state.value
        if (s.isDeletingRegistration) return
        val owned = filterOwnedRegistrations(s.registrations, s.myPersonId, s.myCoupleIds)
        val reg = owned.singleOrNull()?.asJsonObjectOrNull() ?: return
        val pid = reg["person"]?.asJsonObjectOrNull()?.str("id")?.toLongOrNull() ?: reg.str("personId")?.toLongOrNull()
        val cid = reg["couple"]?.asJsonObjectOrNull()?.str("id")?.toLongOrNull() ?: reg.str("coupleId")?.toLongOrNull()
        if (pid == null && cid == null) {
            _sideEffect.trySend(EventSideEffect.RegistrationDeleteFailed(AppStrings.current.registration.noRegistrationOwned))
            return
        }
        _state.value = s.copy(isDeletingRegistration = true)
        val failure: String? = try {
            val result = withContext(Dispatchers.Default) {
                eventService.setEventInstanceRegistration(
                    instanceId = eventId, personId = pid, coupleId = cid, isRegistered = false
                )
            }
            if (result == null) AppStrings.current.errorMessages.networkError else null
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            e.message ?: AppStrings.current.errorMessages.unknownError
        }
        if (failure != null) {
            _state.value = _state.value.copy(isDeletingRegistration = false)
            if (_sideEffect.trySend(EventSideEffect.RegistrationDeleteFailed(failure)).isFailure) {
                Logger.w("EventViewModel", "registration delete side-effect channel full, event dropped")
            }
            return
        }
        // loadEvent resets isDeletingRegistration on success
        loadEvent(eventId, instanceId = lastInstanceId, forceRefresh = true)
        _state.value = _state.value.copy(isDeletingRegistration = false)
    }

    suspend fun addToCalendar(eventId: Long) {
        val s = _state.value
        // Build event data from state
        val title = s.eventName.ifBlank { AppStrings.current.events.event }
        val description = s.eventDescription.ifBlank { null }
        val location = s.locationName

        // Use first instance for time; fall back to 1-hour block starting now
        val firstInstance = s.instances.firstOrNull()?.asJsonObjectOrNull()
        val sinceStr = firstInstance?.str("since")
        val untilStr = firstInstance?.str("until")
        val startMs = sinceStr?.let {
            try { Instant.parse(it).toEpochMilliseconds() } catch (_: Exception) { null }
        } ?: kotlin.time.Clock.System.now().toEpochMilliseconds()
        val endMs = untilStr?.let {
            try { Instant.parse(it).toEpochMilliseconds() } catch (_: Exception) { null }
        } ?: (startMs + AppConstants.DEFAULT_EVENT_DURATION_MS)

        // Detect weekly recurrence: instances are weekly if the gap between the
        // first two instances is between 6.5 and 7.5 days.
        val weeklyRepeatCount: Int? = run {
            if (s.instances.size < 2) return@run null
            val first = s.instances.getOrNull(0)?.asJsonObjectOrNull()?.str("since") ?: return@run null
            val second = s.instances.getOrNull(1)?.asJsonObjectOrNull()?.str("since") ?: return@run null
            val t0 = try { Instant.parse(first).toEpochMilliseconds() } catch (_: Exception) { return@run null }
            val t1 = try { Instant.parse(second).toEpochMilliseconds() } catch (_: Exception) { return@run null }
            val diffDays = (t1 - t0) / 86_400_000.0
            if (diffDays in AppConstants.WEEKLY_RECURRENCE_MIN_DAYS..AppConstants.WEEKLY_RECURRENCE_MAX_DAYS) s.instances.size else null
        }

        val result = try {
            withContext(Dispatchers.Default) {
                systemCalendarService.addEvent(title, description, location, startMs, endMs, weeklyRepeatCount)
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        // null = the user dismissed the system editor: not a failure, nothing to report.
        val success = result ?: return

        if (success) {
            try { calendarStorage.setEventInCalendar(eventId) } catch (_: Exception) {}
        }
        _state.value = _state.value.copy(isAddedToCalendar = if (success) true else _state.value.isAddedToCalendar)
        if (_sideEffect.trySend(EventSideEffect.CalendarResult(success)).isFailure) {
            Logger.w("EventViewModel", "calendar result side-effect channel full, event dropped")
        }
    }

    suspend fun setReminder(eventId: Long, minutesBefore: Int) {
        val s = _state.value
        val startIso = s.firstInstanceIso ?: return
        try {
            val reminder = com.tkolymp.shared.notification.EventReminder(
                id = "reminder_evt_$eventId",
                eventId = eventId,
                eventName = s.eventName,
                eventStartIso = startIso,
                minutesBefore = minutesBefore
            )
            val saved = notificationService.addOrUpdateReminder(reminder)
            // Not scheduled: notifications are not allowed, or the time is already past. Don't keep (or announce) a
            // reminder that will never fire.
            if (saved.scheduledNotificationId == null) {
                notificationService.deleteReminder(saved.id)
                _state.value = _state.value.copy(reminderMinutesBefore = null, reminderId = null)
                if (_sideEffect.trySend(EventSideEffect.ReminderFailed).isFailure) {
                    Logger.w("EventViewModel", "reminder result side-effect channel full, event dropped")
                }
                return
            }
            _state.value = _state.value.copy(reminderMinutesBefore = saved.minutesBefore, reminderId = saved.id)
            if (_sideEffect.trySend(EventSideEffect.ReminderResult(set = true)).isFailure) {
                Logger.w("EventViewModel", "reminder result side-effect channel full, event dropped")
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            if (_sideEffect.trySend(EventSideEffect.ReminderFailed).isFailure) {
                Logger.w("EventViewModel", "reminder result side-effect channel full, event dropped")
            }
        }
    }

    suspend fun removeReminder(eventId: Long) {
        val id = _state.value.reminderId ?: "reminder_evt_$eventId"
        try {
            notificationService.deleteReminder(id)
            _state.value = _state.value.copy(reminderMinutesBefore = null, reminderId = null)
            if (_sideEffect.trySend(EventSideEffect.ReminderResult(set = false)).isFailure) {
                Logger.w("EventViewModel", "reminder result side-effect channel full, event dropped")
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
}
