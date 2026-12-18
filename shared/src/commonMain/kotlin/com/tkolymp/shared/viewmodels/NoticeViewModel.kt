package com.tkolymp.shared.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tkolymp.shared.ServiceLocator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import com.tkolymp.shared.announcements.Announcement
import com.tkolymp.shared.payments.ParsedPayment
import com.tkolymp.shared.payments.PaymentLoader
import com.tkolymp.shared.payments.PaymentProfile
import com.tkolymp.shared.payments.QrPayment
import com.tkolymp.shared.payments.SavedPayment
import com.tkolymp.shared.payments.SavedPaymentsStore
import com.tkolymp.shared.payments.TextPayments
import com.tkolymp.shared.payments.savedPaymentId
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.shared.json.AppJson
import androidx.compose.runtime.Immutable
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.systemTimeZone

@Immutable
data class NoticeState(
    val announcement: com.tkolymp.shared.announcements.Announcement? = null,
    val isOffline: Boolean = false,
    val paymentQrs: List<QrPayment> = emptyList(),
    /** Payment details parsed from the notice text; set only when there is no ready QR. */
    val paymentDraft: ParsedPayment? = null,
    val paymentProfile: PaymentProfile? = null,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

class NoticeViewModel(
    private val announcementService: com.tkolymp.shared.announcements.IAnnouncementService = ServiceLocator.announcementService,
    private val paymentLoader: PaymentLoader = PaymentLoader()
) : ViewModel() {
    private val _state = MutableStateFlow(NoticeState())
    val state: StateFlow<NoticeState> = _state.asStateFlow()

    fun load(announcementId: Long, forceRefresh: Boolean = false) {
        _state.value = _state.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            try {
                data class FetchResult(val announcement: com.tkolymp.shared.announcements.Announcement?, val usedOffline: Boolean)
                val result = withContext(Dispatchers.Default) {
                    var a = when (val r = announcementService.getAnnouncementById(announcementId, forceRefresh)) {
                        is DataResult.Success -> r.data
                        is DataResult.Error -> null
                    }
                    var usedOffline = false
                    if (a == null) {
                        try {
                            val raw = ServiceLocator.offlineSyncManager.loadAnnouncementDetail(announcementId)
                            if (raw != null) {
                                a = AppJson.decodeFromString(com.tkolymp.shared.announcements.Announcement.serializer(), raw)
                                usedOffline = true
                            }
                        } catch (_: Exception) { }
                    }
                    FetchResult(a, usedOffline)
                }
                if (result.announcement == null) {
                    _state.value = _state.value.copy(isLoading = false, error = AppError.generic(AppStrings.current.errorMessages.errorAnnouncementNotFound))
                } else {
                    _state.value = _state.value.copy(announcement = result.announcement, isLoading = false, isOffline = result.usedOffline)
                    // After the text is shown: filling the payment may need the profile from the network.
                    val payments = loadPayments(result.announcement)
                    _state.value = _state.value.copy(
                        paymentQrs = payments.qrs,
                        paymentDraft = payments.draft,
                        paymentProfile = payments.profile
                    )
                }
            } catch (e: CancellationException) { throw e } catch (ex: Exception) {
                _state.value = _state.value.copy(isLoading = false, error = AppError.generic(ex.message ?: AppStrings.current.errorMessages.errorLoading, ex))
            }
        }
    }

    /** A notice has no event date, so dates written without a year are read relative to when it was posted. */
    private suspend fun loadPayments(a: Announcement): TextPayments = try {
        withContext(Dispatchers.Default) {
            val body = a.body.orEmpty()
            val posted = parseToLocal(a.createdAt)?.date ?: Clock.System.todayIn(systemTimeZone())
            paymentLoader.load(qrHtml = body, draftHtml = a.title.orEmpty() + "\n" + body, today = posted)
        }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { TextPayments() }

    /** Saves a payment from the draft card to Payments (local); the notice supplies the title. */
    suspend fun saveUnpaidPayment(payment: SavedPayment): Boolean = try {
        val title = _state.value.announcement?.title.orEmpty()
        SavedPaymentsStore(ServiceLocator.offlineDataStorage).upsert(
            ServiceLocator.userService.getCachedPersonId(),
            payment.copy(
                id = savedPaymentId(null, title, payment.amountMinor, payment.dueDate),
                title = title,
                savedAt = Clock.System.now().toString()
            )
        )
        true
    } catch (e: CancellationException) { throw e } catch (_: Exception) { false }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }
}
