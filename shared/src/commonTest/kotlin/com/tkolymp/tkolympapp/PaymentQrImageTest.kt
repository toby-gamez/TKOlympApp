package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.payments.PaymentQrImageService
import com.tkolymp.shared.payments.QrPayment
import com.tkolymp.shared.payments.findQrImageSources
import com.tkolymp.shared.payments.parsePayment
import com.tkolymp.shared.payments.fillAmountlessQrs
import com.tkolymp.shared.payments.reconcileImageQrsWithDraft
import kotlinx.datetime.LocalDate
import com.tkolymp.shared.payments.parseSpdPayload
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaymentQrImageTest {
    @Test
    fun parsesFullSpdPayload() {
        val pay = parseSpdPayload("SPD*1.0*ACC:CZ6508000000192000145399+GIBACZPX*AM:450.00*CC:CZK*MSG:SOUSTREDENI%2A LETO*X-SS:99*X-VS:12345")
        requireNotNull(pay)
        assertEquals("19-2000145399/0800", pay.account)
        assertEquals(45000L, pay.amountMinor)
        assertEquals("CZK", pay.currency)
        assertEquals("99", pay.specificSymbol)
        assertEquals("12345", pay.variableSymbol)
        assertEquals("SOUSTREDENI* LETO", pay.message)
    }

    @Test
    fun spdWithoutVsUsesFallbackDigits() {
        val pay = parseSpdPayload("SPD*1.0*ACC:CZ9320100000002000145399*AM:100", fallbackVs = "010203/1234")
        assertEquals("0102031234", pay?.variableSymbol)
        assertEquals("2000145399/2010", pay?.account)
        assertEquals("CZK", pay?.currency)
    }

    @Test
    fun foreignIbanIsKeptAsIban() {
        val pay = parseSpdPayload("SPD*1.0*ACC:SK3112000000198742637541*CC:EUR")
        assertEquals("SK3112000000198742637541", pay?.account)
        assertEquals("EUR", pay?.currency)
        assertNull(pay?.amountMinor)
    }

    @Test
    fun rejectsNonSpdAndMissingAccount() {
        assertNull(parseSpdPayload("https://example.com"))
        assertNull(parseSpdPayload("SPD*1.0*AM:100.00"))
        assertNull(parseSpdPayload("SPD*1.0*ACC:nonsense"))
    }

    @Test
    fun findsImageSourcesButSkipsPaylibo() {
        val html = """
            <p>Platba:</p>
            <img alt="qr" src="https://example.com/qr.png?a=1&amp;b=2">
            <img src='https://api.paylibo.com/paylibo/generator/czech/image?accountNumber=2000145399&amp;bankCode=2010'>
            <img src='https://api.paylibo.com/paylibo/generator/image?iban=CZ5608000000000002171532&amp;amount=100'>
            <IMG class="x" SRC="data:image/png;base64,AAAA">
            <img src="/relative.png">
            <img src="https://example.com/qr.png?a=1&b=2">
        """.trimIndent()
        assertEquals(
            listOf(
                "https://example.com/qr.png?a=1&b=2",
                // An IBAN generator link is not readable from its URL, so the image is decoded instead.
                "https://api.paylibo.com/paylibo/generator/image?iban=CZ5608000000000002171532&amount=100",
                "data:image/png;base64,AAAA",
                "https://tkolymp.cz/relative.png"
            ),
            findQrImageSources(html)
        )
    }

    // The service's 15 s timeout must run on real time: under runTest's virtual clock it would fire
    // before MockEngine (which answers on its own dispatcher) responds.
    @Test
    fun serviceDecodesImagesFollowsRedirectAndCaches() = runTest { withContext(Dispatchers.Default) {
        var requests = 0
        val engine = MockEngine { req ->
            requests++
            when (req.url.encodedPath) {
                "/old.png" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/qr.png"))
                "/qr.png" -> respond(byteArrayOf(1, 2, 3), HttpStatusCode.OK)
                else -> respond("", HttpStatusCode.ServiceUnavailable)
            }
        }
        val decoded = mutableListOf<Int>()
        val service = PaymentQrImageService(HttpClient(engine) { followRedirects = false }, CacheService()) { bytes ->
            decoded += bytes.size
            listOf("SPD*1.0*ACC:CZ9320100000002000145399*AM:250.00", "not a payment")
        }
        val html = """<img src="https://img.example.com/old.png"><img src="https://img.example.com/missing.png">"""

        // Other hosts are never contacted without the user's consent.
        assertTrue(service.findPayments(html).isEmpty())
        assertEquals(0, requests)
        assertTrue(service.hasPendingExternalImages(html))

        val first = service.findPayments(html, allowDownload = true)
        assertEquals(1, first.size)
        assertEquals("2000145399/2010", first[0].account)
        assertEquals(25000L, first[0].amountMinor)
        assertEquals(listOf(3), decoded)

        // The decoded image is cached, so it is shown without asking and without a request.
        val requestsAfterFirst = requests
        assertEquals(first, service.findPayments(html))
        assertEquals(requestsAfterFirst, requests)
        // The failed (temporary error, uncached) source still waits for the user.
        assertTrue(service.hasPendingExternalImages(html))
        service.findPayments(html, allowDownload = true)
        assertEquals(requestsAfterFirst + 1, requests)
        assertTrue(decoded.size == 1)
    } }

    @Test
    fun trustedImagesAreReadWithoutAskingButNeverRedirectedElsewhere() = runTest { withContext(Dispatchers.Default) {
        val hosts = mutableListOf<String>()
        val engine = MockEngine { req ->
            hosts += req.url.host
            when (req.url.encodedPath) {
                "/f/qr.png" -> respond(byteArrayOf(1), HttpStatusCode.OK)
                "/f/away.png" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://tracker.example/p.png"))
                else -> respond(byteArrayOf(2), HttpStatusCode.OK)
            }
        }
        val service = PaymentQrImageService(HttpClient(engine) { followRedirects = false }, CacheService()) {
            listOf("SPD*1.0*ACC:CZ9320100000002000145399*AM:100")
        }
        val html = """<img src="https://tkolymp.cz/f/qr.png"><img src="https://tkolymp.cz/f/away.png">"""

        assertEquals(1, service.findPayments(html).size)
        assertEquals(listOf("tkolymp.cz", "tkolymp.cz"), hosts)
        assertTrue(!service.hasPendingExternalImages(html))
    } }

    @Test
    fun clubFilesCarryTheLoginAndPermanentFailuresAreCached() = runTest { withContext(Dispatchers.Default) {
        val auth = mutableMapOf<String, String?>()
        var requests = 0
        val engine = MockEngine { req ->
            requests++
            auth[req.url.encodedPath] = req.headers[HttpHeaders.Authorization]
            when (req.url.encodedPath) {
                "/f/1/qr.png" -> respond(byteArrayOf(1), HttpStatusCode.OK)
                "/big.png" -> respond(ByteArray(5 * 1024 * 1024 + 10), HttpStatusCode.OK)
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        var decodedCount = 0
        val service = PaymentQrImageService(
            HttpClient(engine) { followRedirects = false }, CacheService(), tokenProvider = { "tok" }
        ) { decodedCount++; listOf("SPD*1.0*ACC:CZ9320100000002000145399*AM:100") }
        val html = """<img src="/f/1/qr.png"><img src="https://x.example/big.png"><img src="https://x.example/gone.png">"""

        assertEquals(1, service.findPayments(html, allowDownload = true).size)
        assertEquals("Bearer tok", auth["/f/1/qr.png"])
        assertNull(auth["/big.png"])
        assertEquals(1, decodedCount) // the oversized body is never decoded

        // Too large and 404 are final: cached, so neither is fetched again nor offered to the user.
        val before = requests
        service.findPayments(html, allowDownload = true)
        assertEquals(before, requests)
        assertTrue(!service.hasPendingExternalImages(html))
    } }

    @Test
    fun percentSignWithoutHexDigitsStaysLiteral() {
        val pay = parseSpdPayload("SPD*1.0*ACC:CZ9320100000002000145399*MSG:SLEVA 5%+10 KC A 10%-15 %2A")
        assertEquals("SLEVA 5%+10 KC A 10%-15 *", pay?.message)
    }

    @Test
    fun manyImagesPreferLikelyQrAndUpgradeHttp() {
        val photos = (1..7).joinToString("") { """<img src="https://photos.example/$it.jpg">""" }
        val html = photos + """<img src="http://pay.example/x.png" alt="QR platba">"""
        val sources = findQrImageSources(html)
        assertEquals(6, sources.size)
        assertEquals("https://pay.example/x.png", sources.last())
    }

    private val clubDraft = parsePayment(
        "Cena: 4 500 Kč\nČíslo účtu: 2000145399/2010\nTermín: 15. 5. 2026", null, LocalDate(2026, 5, 1)
    )
    private val clubQr = QrPayment("2000145399/2010", 450000L, "CZK", null, null, null)
    private val hotelQr = QrPayment("19-2000145399/0800", 900000L, "CZK", null, null, null)

    @Test
    fun unrelatedImageQrKeepsTheDraft() {
        val (shown, draft) = reconcileImageQrsWithDraft(listOf(hotelQr), clubDraft, LocalDate(2026, 5, 1))
        assertEquals(listOf(hotelQr), shown)
        assertEquals(clubDraft, draft)
    }

    @Test
    fun matchingImageQrReplacesTheDraftUntilTheDeadline() {
        val before = reconcileImageQrsWithDraft(listOf(clubQr, hotelQr), clubDraft, LocalDate(2026, 5, 1))
        assertEquals(listOf(clubQr, hotelQr), before.first)
        assertNull(before.second)

        // After the deadline the draft (with its too-late notice) stays and the matching QR is dropped.
        val after = reconcileImageQrsWithDraft(listOf(clubQr, hotelQr), clubDraft, LocalDate(2026, 5, 20))
        assertEquals(listOf(hotelQr), after.first)
        assertEquals(clubDraft, after.second)
    }

    private val campDraft = parsePayment(
        "🎄 Cena\n⭐ pro členy Olympu 1649 Kč/os\n⭐ pro ostatní 1799 Kč/os\n⭐ Platba za soustředění: účet klubu: 1806875329/0800,\n⭐ VS rodné číslo,\n⭐ SS: 20262812",
        null, LocalDate(2026, 12, 6)
    )

    @Test
    fun amountlessImageQrGetsTheClubPriceFromTheText() {
        val qr = QrPayment("1806875329/0800", null, "CZK", "20262812", null, null)
        val (shown, draft) = reconcileImageQrsWithDraft(listOf(qr), campDraft, LocalDate(2026, 12, 6))
        assertEquals(listOf(qr.copy(amountMinor = 164900L)), shown)
        assertNull(draft)
    }

    @Test
    fun amountlessImageQrStaysUnknownWhenTheTextGivesNoSinglePrice() {
        val twoPrograms = parsePayment("1) Malé\nCena: 4 000 Kč\n\n2) Velké\nCena: 5 000 Kč\nÚčet: 2000145399/2010", null, LocalDate(2026, 5, 1))
        val qr = QrPayment("2000145399/2010", null, "CZK", null, null, null)
        val (shown, draft) = reconcileImageQrsWithDraft(listOf(qr), twoPrograms, LocalDate(2026, 5, 1))
        assertEquals(listOf(qr), shown)
        assertNull(draft)
    }

    @Test
    fun fillAmountlessQrsPricesLinkAndClubQrsButNotUnrelatedOnes() {
        val today = LocalDate(2026, 12, 6)
        val amountless = QrPayment("1806875329/0800", null, "CZK", null, null, null)
        val withAmount = QrPayment("1806875329/0800", 100L, "CZK", null, null, null)
        val hotel = QrPayment("19-2000145399/0800", null, "CZK", null, null, null)
        val out = fillAmountlessQrs(listOf(amountless, withAmount, hotel), campDraft, today)
        assertEquals(listOf(amountless.copy(amountMinor = 164900L), withAmount, hotel), out)
        // No price in the text: unchanged (shown as unknown).
        val noPrice = parsePayment("Účet: 1806875329/0800", null, today)
        assertEquals(listOf(amountless), fillAmountlessQrs(listOf(amountless), noPrice, today))
    }
}
