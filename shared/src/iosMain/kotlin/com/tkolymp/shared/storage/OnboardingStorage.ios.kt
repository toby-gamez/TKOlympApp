package com.tkolymp.shared.storage

import com.tkolymp.shared.legal.LegalConsentStore
import com.tkolymp.shared.legal.LegalVersions
import platform.Foundation.NSUserDefaults
import com.tkolymp.shared.models.UserRole

actual class OnboardingStorage actual constructor(platformContext: Any) : LegalConsentStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    actual suspend fun hasSeenOnboarding(): Boolean =
        defaults.boolForKey("onboarding_completed")

    actual suspend fun setOnboardingCompleted() {
        defaults.setBool(true, "onboarding_completed")
        defaults.synchronize()
    }

    actual suspend fun setUserRole(role: UserRole) {
        defaults.setObject(role.name, "user_role")
        defaults.synchronize()
    }

    actual suspend fun getUserRole(): UserRole? {
        val name = defaults.stringForKey("user_role") ?: return null
        return try {
            UserRole.valueOf(name)
        } catch (_: Throwable) {
            null
        }
    }

    actual suspend fun hasSeenTutorial(): Boolean =
        defaults.boolForKey("tutorial_seen")

    actual suspend fun setTutorialSeen() {
        defaults.setBool(true, "tutorial_seen")
        defaults.synchronize()
    }

    actual suspend fun hasAcceptedPrivacyConsent(): Boolean =
        defaults.boolForKey("privacy_consent_accepted")

    actual suspend fun setPrivacyConsentAccepted() {
        defaults.setBool(true, "privacy_consent_accepted")
        defaults.synchronize()
    }

    actual suspend fun isErrorReportingEnabled(): Boolean =
        if (defaults.objectForKey("error_reporting_enabled") == null) true else defaults.boolForKey("error_reporting_enabled")

    actual suspend fun setErrorReportingEnabled(enabled: Boolean) {
        defaults.setBool(enabled, "error_reporting_enabled")
        defaults.synchronize()
    }

    override suspend fun getAcceptedLegalVersions(): LegalVersions? {
        val privacy = defaults.stringForKey("accepted_privacy_policy_version") ?: return null
        val terms = defaults.stringForKey("accepted_terms_of_use_version") ?: return null
        return LegalVersions(privacy, terms)
    }

    override suspend fun setAcceptedLegalVersions(versions: LegalVersions) {
        defaults.setObject(versions.privacyPolicy, "accepted_privacy_policy_version")
        defaults.setObject(versions.termsOfUse, "accepted_terms_of_use_version")
        defaults.synchronize()
    }

    // Key read by iOSApp.swift (AnalyticsConsent), which follows UserDefaults changes to switch Firebase Analytics.
    override suspend fun hasAcceptedAnalyticsConsent(): Boolean =
        defaults.boolForKey("analytics_consent_accepted")

    override suspend fun setAnalyticsConsentAccepted(accepted: Boolean) {
        defaults.setBool(accepted, "analytics_consent_accepted")
        defaults.synchronize()
    }

    override suspend fun isAnalyticsConsentWithdrawn(): Boolean =
        defaults.boolForKey("analytics_consent_withdrawn")

    override suspend fun setAnalyticsConsentWithdrawn(withdrawn: Boolean) {
        defaults.setBool(withdrawn, "analytics_consent_withdrawn")
        defaults.synchronize()
    }
}
