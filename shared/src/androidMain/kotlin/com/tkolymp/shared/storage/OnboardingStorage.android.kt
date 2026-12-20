package com.tkolymp.shared.storage

import android.content.Context
import com.tkolymp.shared.legal.LegalConsentStore
import com.tkolymp.shared.legal.LegalVersions
import com.tkolymp.shared.models.UserRole

actual class OnboardingStorage actual constructor(platformContext: Any) : LegalConsentStore {
    private val prefs = (platformContext as Context)
        .getSharedPreferences("tkolymp_prefs", Context.MODE_PRIVATE)

    actual suspend fun hasSeenOnboarding(): Boolean =
        prefs.getBoolean("onboarding_completed", false)

    actual suspend fun setOnboardingCompleted() {
        prefs.edit().putBoolean("onboarding_completed", true).apply()
    }

    actual suspend fun setUserRole(role: UserRole) {
        prefs.edit().putString("user_role", role.name).apply()
    }

    actual suspend fun getUserRole(): UserRole? {
        val name = prefs.getString("user_role", null) ?: return null
        return try {
            UserRole.valueOf(name)
        } catch (_: Exception) {
            null
        }
    }

    actual suspend fun hasSeenTutorial(): Boolean =
        prefs.getBoolean("tutorial_seen", false)

    actual suspend fun setTutorialSeen() {
        prefs.edit().putBoolean("tutorial_seen", true).apply()
    }

    actual suspend fun hasAcceptedPrivacyConsent(): Boolean =
        prefs.getBoolean("privacy_consent_accepted", false)

    actual suspend fun setPrivacyConsentAccepted() {
        prefs.edit().putBoolean("privacy_consent_accepted", true).apply()
    }

    actual suspend fun isErrorReportingEnabled(): Boolean =
        prefs.getBoolean("error_reporting_enabled", true)

    actual suspend fun setErrorReportingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("error_reporting_enabled", enabled).apply()
    }

    override suspend fun getAcceptedLegalVersions(): LegalVersions? {
        val privacy = prefs.getString("accepted_privacy_policy_version", null) ?: return null
        val terms = prefs.getString("accepted_terms_of_use_version", null) ?: return null
        return LegalVersions(privacy, terms)
    }

    override suspend fun setAcceptedLegalVersions(versions: LegalVersions) {
        prefs.edit()
            .putString("accepted_privacy_policy_version", versions.privacyPolicy)
            .putString("accepted_terms_of_use_version", versions.termsOfUse)
            .apply()
    }

    // Key read by MainActivity (ANALYTICS_CONSENT_KEY), which listens for changes to switch Firebase Analytics.
    override suspend fun hasAcceptedAnalyticsConsent(): Boolean =
        prefs.getBoolean("analytics_consent_accepted", false)

    override suspend fun setAnalyticsConsentAccepted(accepted: Boolean) {
        prefs.edit().putBoolean("analytics_consent_accepted", accepted).apply()
    }

    override suspend fun isAnalyticsConsentWithdrawn(): Boolean =
        prefs.getBoolean("analytics_consent_withdrawn", false)

    override suspend fun setAnalyticsConsentWithdrawn(withdrawn: Boolean) {
        prefs.edit().putBoolean("analytics_consent_withdrawn", withdrawn).apply()
    }
}
