package com.tkolymp.tkolympapp

import com.tkolymp.shared.payments.PaymentHtmlPart
import com.tkolymp.shared.payments.findPaymentQrs
import com.tkolymp.shared.payments.layoutPaymentHtml
import kotlin.test.Test
import kotlin.test.assertEquals

class PaymentHtmlLayoutTest {
    private fun img(amount: Int) =
        """<img src="https://api.paylibo.com/paylibo/generator/czech/image?accountNumber=1806875329&amp;bankCode=0800&amp;amount=$amount">"""

    private fun layout(vararg htmls: String) = layoutPaymentHtml(htmls.toList(), findPaymentQrs(htmls.joinToString(""), null))
    private fun List<PaymentHtmlPart>.shape() = map { it.html to it.payments.map { p -> p.amountMinor } }

    @Test
    fun cutsAfterTheBlockHoldingTheQr() = assertEquals(
        listOf("<p>A</p><p>${img(1)}</p>" to listOf(100L), "<p>B</p>" to emptyList()),
        layout("<p>A</p><p>${img(1)}</p><p>B</p>").shape()
    )

    @Test
    fun reopensTagsWhenTextFollowsInTheSameBlock() = assertEquals(
        listOf("<p><b>${img(1)}</b></p>" to listOf(100L), "<p> text</p>" to emptyList()),
        layout("<p><b>${img(1)}</b> text</p>").shape()
    )

    @Test
    fun eachQrGetsItsOwnDetails() = assertEquals(
        listOf("<p>${img(1)}</p>" to listOf(100L), "<p>B</p>${img(2)}" to listOf(200L), "<p>C</p>" to emptyList()),
        layout("<p>${img(1)}</p>", "<p>B</p>${img(2)}<p>C</p>").shape()
    )

    @Test
    fun tableStaysWhole() {
        val table = "<table><tr><td>${img(1)}</td><td>${img(2)}</td></tr></table>"
        assertEquals(listOf(table to listOf(100L, 200L), "<p>B</p>" to emptyList()), layout("$table<p>B</p>").shape())
    }

    @Test
    fun repeatedQrIsDescribedOnce() = assertEquals(
        listOf("<p>${img(1)}</p>" to listOf(100L), "<p>${img(1)}</p>" to emptyList()),
        layout("<p>${img(1)}</p><p>${img(1)}</p>").shape()
    )

    @Test
    fun qrAtTheEndLeavesNoEmptyPart() = assertEquals(
        listOf("<p>A</p><p>${img(1)}<br></p>" to listOf(100L)),
        layout("<p>A</p><p>${img(1)}<br></p>").shape()
    )

    @Test
    fun qrOnlyLinkedComesLast() {
        val link = """<p><a href="https://api.paylibo.com/x?accountNumber=1806875329&amp;bankCode=0800&amp;amount=1">QR</a></p>"""
        assertEquals(listOf(link to emptyList(), "" to listOf(100L)), layout(link).shape())
    }

    @Test
    fun textWithoutPaymentIsUntouched() =
        assertEquals(listOf("<p>A</p>" to emptyList<Long?>()), layout("<p>A</p>", "").shape())
}
