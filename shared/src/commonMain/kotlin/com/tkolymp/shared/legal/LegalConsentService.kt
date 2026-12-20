package com.tkolymp.shared.legal

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the privacy policy and terms live; version.txt lists their current versions. */
const val LEGAL_DOCS_BASE_URL = "https://toby-gamez.github.io/tkolymp-docs.github.io"

/**
 * Versions of the legal documents, as ISO dates (yyyy-MM-dd), so they compare as plain strings.
 * Published in [LEGAL_DOCS_BASE_URL]/version.txt as `privacy_policy=…` / `terms_of_use=…` lines.
 */
data class LegalVersions(val privacyPolicy: String, val termsOfUse: String)

/**
 * The versions this build's consent screen was written for, used while version.txt cannot be fetched.
 * Raise them together with the published file whenever a document changes in a way the app's texts reflect.
 */
val BUNDLED_LEGAL_VERSIONS = LegalVersions(privacyPolicy = "2026-12-20", termsOfUse = "2026-06-16")

/** Parses version.txt; null when either key is missing or not an ISO date. Unknown lines are ignored. */
fun parseLegalVersions(text: String): LegalVersions? {
    val values = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
        .associate { line -> line.substringBefore('=').trim() to line.substringAfter('=').trim() }
    val isoDate = Regex("""\d{4}-\d{2}-\d{2}""")
    val privacy = values["privacy_policy"]?.takeIf { isoDate.matches(it) } ?: return null
    val terms = values["terms_of_use"]?.takeIf { isoDate.matches(it) } ?: return null
    return LegalVersions(privacy, terms)
}

/** Which documents changed since the user last agreed to them. */
data class LegalChanges(val privacyPolicy: Boolean, val termsOfUse: Boolean) {
    val any: Boolean get() = privacyPolicy || termsOfUse
}

/**
 * A document counts as changed only when the required version is newer than the accepted one, so a device
 * that is offline (and falls back to [BUNDLED_LEGAL_VERSIONS]) never re-asks for an older version.
 * Nothing stored (a consent given before versions were tracked) counts as changed.
 */
fun legalChanges(accepted: LegalVersions?, required: LegalVersions): LegalChanges = LegalChanges(
    privacyPolicy = accepted == null || accepted.privacyPolicy < required.privacyPolicy,
    termsOfUse = accepted == null || accepted.termsOfUse < required.termsOfUse,
)

/** Persistence for [LegalConsentService]; OnboardingStorage on both platforms. */
interface LegalConsentStore {
    suspend fun getAcceptedLegalVersions(): LegalVersions?
    suspend fun setAcceptedLegalVersions(versions: LegalVersions)
    /** Read natively at launch (Android MainActivity, iOS iOSApp.swift) to switch Firebase Analytics on. */
    suspend fun setAnalyticsConsentAccepted(accepted: Boolean)
    suspend fun hasAcceptedAnalyticsConsent(): Boolean
    /** The user switched the usage statistics off in Settings; an update dialog must not switch them back on. */
    suspend fun setAnalyticsConsentWithdrawn(withdrawn: Boolean)
    suspend fun isAnalyticsConsentWithdrawn(): Boolean
}

/** Fetches version.txt; null when offline or the file is unusable. */
suspend fun fetchLegalVersions(client: HttpClient, url: String = "$LEGAL_DOCS_BASE_URL/version.txt"): LegalVersions? =
    try {
        val response = client.get(url)
        if (response.status.isSuccess()) parseLegalVersions(response.bodyAsText()) else null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

/**
 * Tracks which privacy policy / terms version the user agreed to and asks again when a newer one is published.
 * The consent screen calls [recordConsent]; for users who already consented, [check] at startup fills [pending],
 * which the UI shows as a dialog until [accept] or [dismiss] (the latter only for this session).
 */
class LegalConsentService(
    private val store: LegalConsentStore,
    private val fetchRemote: suspend () -> LegalVersions?,
    private val bundled: LegalVersions = BUNDLED_LEGAL_VERSIONS,
) {
    private val _pending = MutableStateFlow<LegalChanges?>(null)
    val pending: StateFlow<LegalChanges?> = _pending.asStateFlow()

    /** The newest versions known: the published ones once fetched, otherwise the bundled ones. */
    private var required: LegalVersions = bundled
    private var dismissed = false

    private suspend fun refreshRequired(): LegalVersions {
        fetchRemote()?.let { remote ->
            // Never go below what this build was written for, e.g. while the published file lags behind.
            required = LegalVersions(
                privacyPolicy = maxOf(remote.privacyPolicy, bundled.privacyPolicy),
                termsOfUse = maxOf(remote.termsOfUse, bundled.termsOfUse),
            )
        }
        return required
    }

    /**
     * Run at startup. Fetches the published versions either way, so a consent given later records them; for a
     * user who has already [consented], shows the dialog when a document changed since then.
     */
    suspend fun check(consented: Boolean) {
        val required = refreshRequired()
        if (!consented || dismissed) return
        val changes = legalChanges(store.getAcceptedLegalVersions(), required)
        _pending.value = changes.takeIf { it.any }
    }

    /**
     * Whether, in the dialog, the user is also agreeing to analytics they have not agreed to before.
     * Not after a withdrawal in Settings: agreeing to the documents then leaves the analytics off.
     */
    suspend fun needsAnalyticsNotice(): Boolean =
        !store.hasAcceptedAnalyticsConsent() && !store.isAnalyticsConsentWithdrawn()

    /** The consent screen was accepted: its text covers the current documents and the analytics. */
    suspend fun recordConsent() {
        store.setAcceptedLegalVersions(required)
        setAnalyticsEnabled(true)
        _pending.value = null
    }

    /** The update dialog was accepted; switches the analytics on unless the user withdrew them in Settings. */
    suspend fun accept() {
        store.setAcceptedLegalVersions(required)
        if (!store.isAnalyticsConsentWithdrawn()) store.setAnalyticsConsentAccepted(true)
        _pending.value = null
    }

    suspend fun isAnalyticsEnabled(): Boolean = store.hasAcceptedAnalyticsConsent()

    /**
     * Settings switch: giving or withdrawing the analytics consent (GDPR art. 7(3)). The native side follows the
     * stored key at once and, on withdrawal, also deletes the analytics data kept on the device.
     */
    suspend fun setAnalyticsEnabled(enabled: Boolean) {
        store.setAnalyticsConsentAccepted(enabled)
        store.setAnalyticsConsentWithdrawn(!enabled)
    }

    /** "Later": hide the dialog until the next launch; nothing is stored, so analytics stay as they were. */
    fun dismiss() {
        dismissed = true
        _pending.value = null
    }
}
