package com.tkolymp.tkolympapp

import com.tkolymp.shared.legal.LegalChanges
import com.tkolymp.shared.legal.LegalConsentService
import com.tkolymp.shared.legal.LegalConsentStore
import com.tkolymp.shared.legal.LegalVersions
import com.tkolymp.shared.legal.legalChanges
import com.tkolymp.shared.legal.parseLegalVersions
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LegalConsentServiceTest {

    private class FakeStore(
        var accepted: LegalVersions? = null,
        var analytics: Boolean = false,
        var withdrawn: Boolean = false,
    ) : LegalConsentStore {
        override suspend fun setAnalyticsConsentWithdrawn(withdrawn: Boolean) { this.withdrawn = withdrawn }
        override suspend fun isAnalyticsConsentWithdrawn() = withdrawn
        override suspend fun getAcceptedLegalVersions() = accepted
        override suspend fun setAcceptedLegalVersions(versions: LegalVersions) { accepted = versions }
        override suspend fun setAnalyticsConsentAccepted(accepted: Boolean) { analytics = accepted }
        override suspend fun hasAcceptedAnalyticsConsent() = analytics
    }

    private val bundled = LegalVersions("2026-12-20", "2026-06-16")

    @Test
    fun parsesPublishedFile() {
        assertEquals(bundled, parseLegalVersions("privacy_policy=2026-12-20\nterms_of_use=2026-06-16\n"))
    }

    @Test
    fun parseToleratesWhitespaceCommentsAndUnknownKeys() {
        val text = "# legal\r\n  terms_of_use = 2026-06-16 \r\nother=x\nprivacy_policy=2026-12-20\r\n"
        assertEquals(bundled, parseLegalVersions(text))
    }

    @Test
    fun parseRejectsMissingOrMalformedValues() {
        assertNull(parseLegalVersions("privacy_policy=2026-12-20"))
        assertNull(parseLegalVersions("privacy_policy=soon\nterms_of_use=2026-06-16"))
        assertNull(parseLegalVersions("<!DOCTYPE html><html></html>"))
    }

    @Test
    fun changesOnlyWhenRequiredIsNewer() {
        assertEquals(LegalChanges(true, true), legalChanges(null, bundled))
        assertEquals(LegalChanges(false, false), legalChanges(bundled, bundled))
        assertEquals(LegalChanges(true, false), legalChanges(LegalVersions("2026-01-01", "2026-06-16"), bundled))
        // Accepted a newer version than required (offline fallback to the bundled ones): no re-ask.
        assertEquals(LegalChanges(false, false), legalChanges(LegalVersions("2027-03-01", "2027-03-01"), bundled))
    }

    @Test
    fun legacyConsentWithoutVersionsIsAskedAgain() = runTest {
        val store = FakeStore(accepted = null)
        val service = LegalConsentService(store, { bundled }, bundled)
        service.check(consented = true)
        assertEquals(LegalChanges(true, true), service.pending.value)
        assertTrue(service.needsAnalyticsNotice())
    }

    @Test
    fun upToDateConsentShowsNothing() = runTest {
        val service = LegalConsentService(FakeStore(accepted = bundled, analytics = true), { bundled }, bundled)
        service.check(consented = true)
        assertNull(service.pending.value)
    }

    @Test
    fun newerPublishedVersionIsAskedAndAcceptingStoresIt() = runTest {
        val store = FakeStore(accepted = bundled, analytics = true)
        val remote = LegalVersions("2026-12-20", "2027-02-01")
        val service = LegalConsentService(store, { remote }, bundled)
        service.check(consented = true)
        assertEquals(LegalChanges(privacyPolicy = false, termsOfUse = true), service.pending.value)
        assertFalse(service.needsAnalyticsNotice())

        service.accept()
        assertNull(service.pending.value)
        assertEquals(remote, store.accepted)
        assertTrue(store.analytics)
    }

    @Test
    fun offlineFallsBackToBundledVersions() = runTest {
        val store = FakeStore(accepted = LegalVersions("2026-06-16", "2026-06-16"))
        val service = LegalConsentService(store, { null }, bundled)
        service.check(consented = true)
        assertEquals(LegalChanges(privacyPolicy = true, termsOfUse = false), service.pending.value)
    }

    @Test
    fun publishedFileOlderThanBuildDoesNotLowerRequirement() = runTest {
        val store = FakeStore()
        val service = LegalConsentService(store, { LegalVersions("2026-01-01", "2026-01-01") }, bundled)
        service.check(consented = false)
        service.recordConsent()
        assertEquals(bundled, store.accepted)
    }

    @Test
    fun notYetConsentedGetsNoDialogButRecordsFetchedVersions() = runTest {
        val store = FakeStore()
        val remote = LegalVersions("2027-01-10", "2027-01-10")
        val service = LegalConsentService(store, { remote }, bundled)
        service.check(consented = false)
        assertNull(service.pending.value)

        service.recordConsent()
        assertEquals(remote, store.accepted)
        assertTrue(store.analytics)
    }

    @Test
    fun laterHidesForTheSessionWithoutStoring() = runTest {
        val store = FakeStore(accepted = null)
        val service = LegalConsentService(store, { bundled }, bundled)
        service.check(consented = true)
        service.dismiss()
        assertNull(service.pending.value)
        service.check(consented = true)
        assertNull(service.pending.value)
        assertNull(store.accepted)
        assertFalse(store.analytics)
    }

    @Test
    fun withdrawingInSettingsTurnsAnalyticsOff() = runTest {
        val store = FakeStore(accepted = bundled, analytics = true)
        val service = LegalConsentService(store, { bundled }, bundled)
        service.setAnalyticsEnabled(false)
        assertFalse(service.isAnalyticsEnabled())
        assertTrue(store.withdrawn)
    }

    @Test
    fun acceptingAnUpdateAfterWithdrawalKeepsAnalyticsOff() = runTest {
        val store = FakeStore(accepted = bundled, analytics = false, withdrawn = true)
        val remote = LegalVersions("2027-05-01", "2026-06-16")
        val service = LegalConsentService(store, { remote }, bundled)
        service.check(consented = true)
        assertEquals(LegalChanges(privacyPolicy = true, termsOfUse = false), service.pending.value)
        assertFalse(service.needsAnalyticsNotice())

        service.accept()
        assertEquals(remote, store.accepted)
        assertFalse(store.analytics)
        assertNull(service.pending.value)
    }

    @Test
    fun switchingBackOnClearsTheWithdrawal() = runTest {
        val store = FakeStore(accepted = bundled, analytics = false, withdrawn = true)
        val service = LegalConsentService(store, { bundled }, bundled)
        service.setAnalyticsEnabled(true)
        assertTrue(store.analytics)
        assertFalse(store.withdrawn)
    }
}
