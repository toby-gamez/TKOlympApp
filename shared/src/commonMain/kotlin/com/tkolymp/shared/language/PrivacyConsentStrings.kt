package com.tkolymp.shared.language

data class PrivacyConsentStrings(
    val title: String = "Your privacy",
    val body: String = "Before you continue, please read our Privacy Policy. It explains what data we collect about club members (such as name, contact details and payment status) and how it is used. We also collect anonymous usage statistics (Google Firebase Analytics: which screens you open, device type, approximate location from your IP address) to improve the app. They are not linked to your name or account and are not used for advertising.",
    val readPolicyLinkLabel: String = "Read the Privacy Policy",
    val readTermsLinkLabel: String = "Read the Terms of Use",
    /** Accepting it also switches Firebase Analytics on (Android MainActivity, iOS iOSApp.swift AnalyticsConsent). */
    val checkboxLabel: String = "I have read the Privacy Policy, agree to the Terms of Use and to anonymous usage statistics",
    val continueButton: String = "Continue",
    val errorReportingLabel: String = "Send error reports",
    val errorReportingDescription: String = "Technical error and crash reports (device model, OS and app version — no name or e-mail) are sent to the app developer so bugs can be fixed. You can turn this off at any time in Settings.",
    /** Same as [errorReportingDescription] without the "turn off in Settings" hint, for use inside Settings itself. */
    val errorReportingSettingsDescription: String = "Technical error and crash reports (device model, OS and app version — no name or e-mail) are sent to the app developer so bugs can be fixed.",
    /** Settings section holding the error-report switch and the privacy policy link (withdrawal must be as easy as opting in, GDPR art. 7(3)/21). */
    val settingsSection: String = "Privacy",
    val privacyPolicyRow: String = "Privacy Policy",
    val termsRow: String = "Terms of Use",
    /** Settings switch for the Firebase Analytics consent (withdrawable at any time, GDPR art. 7(3)). */
    val analyticsLabel: String = "Anonymous usage statistics",
    val analyticsSettingsDescription: String = "Anonymous usage statistics (Google Firebase Analytics: screens opened, device type, approximate location from the IP address) help us improve the app. They are not linked to your name or account and are not used for advertising. Turning them off also deletes the statistics data stored on this device.",
    /** Dialog shown when version.txt lists a newer privacy policy / terms than the user accepted (LegalConsentService). */
    val updateTitle: String = "Updated documents",
    val updatePrivacyChanged: String = "We have updated our Privacy Policy.",
    val updateTermsChanged: String = "We have updated our Terms of Use.",
    /** Both documents changed: one sentence instead of two "We have updated…". */
    val updateBothChanged: String = "We have updated our Privacy Policy and Terms of Use.",
    val updateAnalyticsNotice: String = "We now also collect anonymous usage statistics (Google Firebase Analytics: which screens you open, device type, approximate location from your IP address) to improve the app. They are not linked to your name or account and are not used for advertising.",
    val updateFooter: String = "Please read the changes. By tapping Agree you accept them.",
    val updateAgree: String = "Agree",
    val updateLater: String = "Later",
)
