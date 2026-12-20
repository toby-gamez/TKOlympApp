package com.tkolymp.shared.storage

/** Also stores the accepted legal-document versions and the analytics consent ([com.tkolymp.shared.legal.LegalConsentStore]). */
expect class OnboardingStorage(platformContext: Any) : com.tkolymp.shared.legal.LegalConsentStore {
    suspend fun hasSeenOnboarding(): Boolean
    suspend fun setOnboardingCompleted()
    suspend fun setUserRole(role: com.tkolymp.shared.models.UserRole)
    suspend fun getUserRole(): com.tkolymp.shared.models.UserRole?
    suspend fun hasSeenTutorial(): Boolean
    suspend fun setTutorialSeen()
    suspend fun hasAcceptedPrivacyConsent(): Boolean
    suspend fun setPrivacyConsentAccepted()
    /** Whether automatic (pseudonymous, scrubbed) error/crash reports may be sent. Defaults to true; chosen on the privacy screen, changeable in Settings. */
    suspend fun isErrorReportingEnabled(): Boolean
    suspend fun setErrorReportingEnabled(enabled: Boolean)
}
