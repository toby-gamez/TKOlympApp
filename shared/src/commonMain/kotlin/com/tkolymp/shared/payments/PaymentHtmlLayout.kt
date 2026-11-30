package com.tkolymp.shared.payments

/** A piece of HTML and the payments whose QR image it contains; their details go right below it. */
data class PaymentHtmlPart(val html: String, val payments: List<QrPayment> = emptyList())

private val htmlTokenRegex = Regex("""<!--.*?-->|<(/?)([a-zA-Z][a-zA-Z0-9]*)(?:"[^"]*"|'[^']*'|[^>"'])*>""", RegexOption.DOT_MATCHES_ALL)
private val imgSrcValueRegex = Regex("""\ssrc\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""", RegexOption.IGNORE_CASE)
private val afterQrRegex = Regex("""(?:\s|&nbsp;|<br\s*/?>)*(?=</)""", RegexOption.IGNORE_CASE)
private val anyTagRegex = Regex("<[^>]*>")
private val voidTags = setOf("br", "hr", "img", "input", "meta", "link", "col", "wbr")

/**
 * Cuts [htmls] after each QR image that belongs to one of [qrs], so the payment details can be shown right
 * below it. Open tags are closed at the cut and reopened after it. A table is never cut: its payments
 * follow the whole table. Payments without an image in the text come last, in a part with no HTML.
 */
fun layoutPaymentHtml(htmls: List<String>, qrs: List<QrPayment>): List<PaymentHtmlPart> {
    val remaining = qrs.toMutableList()
    val parts = htmls.filter { it.isNotBlank() }.flatMap { cutAtQrs(it, remaining) }
    return if (remaining.isEmpty()) parts else parts + PaymentHtmlPart("", remaining.toList())
}

private fun cutAtQrs(html: String, remaining: MutableList<QrPayment>): List<PaymentHtmlPart> {
    if (remaining.isEmpty()) return listOf(PaymentHtmlPart(html))
    val parts = mutableListOf<PaymentHtmlPart>()
    val open = ArrayDeque<Pair<String, String>>() // tag name to its full opening tag
    var pending = mutableListOf<QrPayment>()
    var prefix = ""
    var start = 0
    var pos = 0

    while (true) {
        val m = htmlTokenRegex.find(html, pos) ?: break
        pos = m.range.last + 1
        val name = m.groupValues[2].lowercase()
        when {
            name.isEmpty() -> Unit
            m.groupValues[1] == "/" -> {
                val i = open.indexOfLast { it.first == name }
                if (i >= 0) while (open.size > i) open.removeLast()
            }
            name == "img" -> {
                val src = imgSrcValueRegex.find(m.value)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
                    ?.replace("&amp;", "&")?.trim()
                val i = remaining.indexOfFirst { it.url == src }
                if (i >= 0) pending += remaining.removeAt(i)
            }
            name !in voidTags && !m.value.endsWith("/>") -> open.addLast(name to m.value)
        }
        if (pending.isEmpty() || open.any { it.first == "table" }) continue
        // The tags closing right after the image belong above the cut; otherwise they'd be reopened empty.
        if (afterQrRegex.matchAt(html, pos) != null && open.isNotEmpty()) continue
        val closing = open.reversed().joinToString("") { "</${it.first}>" }
        parts += PaymentHtmlPart(prefix + html.substring(start, pos) + closing, pending)
        pending = mutableListOf()
        prefix = open.joinToString("") { it.second }
        start = pos
    }

    val rest = html.substring(start)
    val restVisible = rest.contains("<img", ignoreCase = true) ||
        anyTagRegex.replace(rest, "").replace("&nbsp;", "").isNotBlank()
    if (pending.isNotEmpty() || restVisible || parts.isEmpty()) parts += PaymentHtmlPart(prefix + rest, pending)
    return parts
}
