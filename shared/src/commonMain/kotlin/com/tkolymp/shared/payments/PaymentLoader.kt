package com.tkolymp.shared.payments

import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.user.UserService
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Payments found in a text: ready QRs, or (only when there are none) a [draft] parsed from the free text. */
data class TextPayments(
    val qrs: List<QrPayment> = emptyList(),
    val draft: ParsedPayment? = null,
    val profile: PaymentProfile? = null
)

/**
 * Finds payments in the HTML of events and notices and fills them from the user's profile. The birth
 * number only lives in memory and is never logged.
 */
class PaymentLoader(private val userService: () -> UserService = { ServiceLocator.userService }) {

    /** [today] and [eventEnd] only resolve dates written without a year, see [parsePayment]. */
    suspend fun load(qrHtml: String, draftHtml: String, today: LocalDate, eventEnd: LocalDate? = null): TextPayments {
        val hasPayliboQr = qrHtml.contains("paylibo", ignoreCase = true)
        val qrs = findPaymentQrs(
            qrHtml,
            if (hasPayliboQr) loadNationalIdNumber() else null,
            if (hasPayliboQr) loadFullName() else null
        )
        if (qrs.isNotEmpty()) return TextPayments(qrs = qrs)

        val text = htmlToPlainText(draftHtml)
        val withoutProfile = parsePayment(text, null, today, eventEnd)
        if (withoutProfile.account == null && withoutProfile.iban == null) return TextPayments()
        val details = try { userService().getCachedPersonDetails() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val profile = PaymentProfile(loadNationalIdNumber(), details?.firstName, details?.lastName)
        return TextPayments(draft = parsePayment(text, profile, today, eventEnd), profile = profile)
    }

    private suspend fun loadFullName(): String? = try {
        userService().getCachedPersonDetails()
            ?.let { PaymentProfile(null, it.firstName, it.lastName).fullName }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /**
     * The user's personal ID (birth number), used as the payment variable symbol. The website stores
     * it in `nationalIdNumber` or, when that is empty, `taxIdentificationNumber`. Read from the cached
     * profile first, else fetched from the account.
     */
    private suspend fun loadNationalIdNumber(): String? = try {
        val users = userService()
        val cached = users.getCachedPersonDetails()
        (cached?.nationalIdNumber?.takeIf { it.isNotBlank() } ?: cached?.taxIdentificationNumber?.takeIf { it.isNotBlank() })
            ?: users.getCachedPersonId()?.let { pid ->
                val person = users.fetchAndStorePersonDetails(pid)
                listOf("nationalIdNumber", "taxIdentificationNumber")
                    .firstNotNullOfOrNull { key -> person?.get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } }
            }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
}
