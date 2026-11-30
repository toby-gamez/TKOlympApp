package com.tkolymp.tkolympapp

import com.tkolymp.shared.payments.PaymentLoader
import com.tkolymp.shared.user.UserService
import com.tkolymp.tkolympapp.fakes.FakeGraphQlClient
import com.tkolymp.tkolympapp.fakes.FakeUserStorage
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaymentLoaderTest {
    private val posted = LocalDate(2026, 5, 4)
    private val storage = FakeUserStorage()
    private val loader = PaymentLoader { UserService(FakeGraphQlClient(), storage) }
    private suspend fun load(html: String, today: LocalDate = posted) = loader.load(html, html, today)

    @Test
    fun payliboQrIsFilledFromProfileAndWinsOverText() = runTest {
        storage.savePersonDetailsJson("""{"id":"1","firstName":"Jan","lastName":"Novák","nationalIdNumber":"900101/1234"}""")
        val r = load(
            """<p>Účet: 1806875329/0800</p><img src="https://api.paylibo.com/paylibo/generator/czech/image?accountNumber=1806875329&amp;bankCode=0800&amp;amount=450.00">"""
        )
        val qr = r.qrs.single()
        assertEquals("1806875329/0800", qr.account)
        assertEquals(45000L, qr.amountMinor)
        assertEquals("9001011234", qr.variableSymbol)
        assertNull(r.draft)
    }

    @Test
    fun accountInTextGivesDraft() = runTest {
        val r = load("<p>Cena: 500 Kč</p><p>Účet: 1806875329/0800</p>")
        assertTrue(r.qrs.isEmpty())
        assertEquals("1806875329/0800", assertNotNull(r.draft).account)
        assertNotNull(r.profile)
    }

    @Test
    fun textWithoutPaymentGivesNothing() = runTest {
        val r = load("<p>Trénink v pátek odpadá.</p>")
        assertTrue(r.qrs.isEmpty())
        assertNull(r.draft)
        assertNull(r.profile)
    }

    @Test
    fun yearlessPriceDateIsRelativeToThePostingDate() = runTest {
        val html = "<p>Cena: 500 Kč do 31. 5.</p><p>Účet: 1806875329/0800</p>"
        val until = assertNotNull(load(html).draft).amounts.single().until
        assertEquals(LocalDate(2026, 5, 31), until)
    }
}
