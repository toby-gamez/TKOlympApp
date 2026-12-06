package com.tkolymp.shared.payments

/**
 * Reads a Czech "QR Platba" (SPD 1.0) payload, as decoded from a QR image, into a [QrPayment].
 * Returns null for anything that is not an SPD payment with a valid account. A missing variable
 * symbol falls back to [fallbackVs] (digits only), the same rule as paylibo QR links.
 */
fun parseSpdPayload(payload: String, fallbackVs: String? = null): QrPayment? {
    val parts = payload.trim().split('*')
    if (parts.size < 3 || !parts[0].equals("SPD", ignoreCase = true)) return null
    val fields = parts.drop(2).mapNotNull { part ->
        val colon = part.indexOf(':')
        if (colon <= 0) null else part.substring(0, colon).uppercase() to spdDecode(part.substring(colon + 1))
    }.toMap()

    // ACC may carry a BIC after '+'; only the IBAN is needed.
    val iban = fields["ACC"]?.substringBefore('+')?.filterNot { it.isWhitespace() }?.uppercase()
        ?.takeIf { it.length >= 15 } ?: return null
    if (toIban(iban) == null) return null

    return QrPayment(
        account = ibanToCzechAccount(iban) ?: iban,
        amountMinor = fields["AM"]?.trim()?.let(::parseDecimalToMinorUnits)?.takeIf { it > 0 },
        currency = fields["CC"]?.trim()?.takeIf { it.length == 3 }?.uppercase() ?: "CZK",
        specificSymbol = fields["X-SS"]?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() },
        variableSymbol = fields["X-VS"]?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }
            ?: fallbackVs?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() },
        message = fields["MSG"]?.trim()?.takeIf { it.isNotEmpty() }
    )
}

/** True when the payload looks like an SPD payment, so images without one can be ignored cheaply. */
fun isSpdPayload(payload: String): Boolean = payload.trimStart().startsWith("SPD*", ignoreCase = true)

/**
 * Turns a Czech IBAN (`CZkk BBBB PPPPPP NNNNNNNNNN`) into the local `[prefix-]number/bank` form
 * people recognise. Returns null for other countries or malformed input.
 */
internal fun ibanToCzechAccount(iban: String): String? {
    val s = iban.filterNot { it.isWhitespace() }.uppercase()
    if (s.length != 24 || !s.startsWith("CZ") || !s.substring(2).all { it.isDigit() }) return null
    val bank = s.substring(4, 8)
    val prefix = s.substring(8, 14).trimStart('0')
    val number = s.substring(14).trimStart('0').ifEmpty { return null }
    return (if (prefix.isNotEmpty()) "$prefix-" else "") + "$number/$bank"
}

// SPD escapes '*' (and optionally other bytes) as %XX; '+' is literal.
private fun spdDecode(raw: String): String {
    if ('%' !in raw) return raw
    val bytes = ArrayList<Byte>(raw.length)
    var i = 0
    while (i < raw.length) {
        val c = raw[i]
        // Only two real hex digits form an escape: toIntOrNull(16) would also accept "+1" or "-5".
        val hex = if (c == '%' && i + 3 <= raw.length) {
            val hi = raw[i + 1].digitToIntOrNull(16)
            val lo = raw[i + 2].digitToIntOrNull(16)
            if (hi != null && lo != null) hi * 16 + lo else null
        } else null
        if (hex != null) {
            bytes.add(hex.toByte()); i += 3
        } else {
            bytes.addAll(c.toString().encodeToByteArray().toList()); i++
        }
    }
    return bytes.toByteArray().decodeToString()
}

private val imgTagRegex = Regex("""<img\b(?:[^>"']|"[^"]*"|'[^']*')*>""", RegexOption.IGNORE_CASE)
private val srcAttrRegex = Regex("""\bsrc\s*=\s*(["'])(.*?)\1""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

/**
 * Image sources in [html] that may hold a payment QR: https URLs (site-relative ones resolved against the
 * club site; `http://` upgraded, since the app allows no cleartext) and inline `data:image` URIs.
 * paylibo.com links that [parsePayliboUrl] reads from the URL are left out; other paylibo images (the IBAN
 * generator) are decoded like any picture. Duplicates are removed. When there are more than [limit],
 * images that look like a QR (`qr`/`platba`/`payment` in the source or alt text) come first, so a payment
 * QR after a photo gallery is still read.
 */
fun findQrImageSources(html: String, limit: Int = 6): List<String> {
    val candidates = imgTagRegex.findAll(html)
        .mapNotNull { tag ->
            val raw = srcAttrRegex.find(tag.value)?.groupValues?.get(2)?.trim()?.replace("&amp;", "&") ?: return@mapNotNull null
            val src = when {
                raw.startsWith("/") && !raw.startsWith("//") -> com.tkolymp.shared.utils.SITE_ORIGIN + raw
                raw.startsWith("http://", ignoreCase = true) -> "https://" + raw.substring("http://".length)
                else -> raw
            }
            src to tag.value
        }
        .filter { (src, _) ->
            (src.startsWith("https://", true) || src.startsWith("data:image/", true)) &&
                !(src.contains("paylibo.com", ignoreCase = true) && parsePayliboUrl(src, null) != null)
        }
        .distinctBy { it.first }
        .toList()
    if (candidates.size <= limit) return candidates.map { it.first }
    val looksLikeQr = Regex("""qr|platb|payment""", RegexOption.IGNORE_CASE)
    val (likely, others) = candidates.partition { (src, tag) ->
        src.startsWith("data:", true) || looksLikeQr.containsMatchIn(tag)
    }
    val chosen = (likely + others).take(limit).toSet()
    // Keep document order among the chosen ones.
    return candidates.filter { it in chosen }.map { it.first }
}

/**
 * True for image sources that may be read without asking: inline `data:image` URIs (no request at all)
 * and https URLs on the hosts the event HTML already loads images from ([HtmlSanitizer.trustedImageHosts]).
 */
fun isAutoReadQrImageSource(src: String): Boolean =
    src.startsWith("data:image/", ignoreCase = true) || com.tkolymp.shared.html.HtmlSanitizer.isTrustedImageHost(src)

/**
 * True when an image QR is the same payment as the text [draft]: same account and, when both name
 * amounts, one of the draft's prices (any program, level, deposit or remainder).
 */
fun imageQrMatchesDraft(qr: QrPayment, draft: ParsedPayment): Boolean {
    val draftIban = draft.iban?.let(::toIban) ?: draft.account?.let(::toIban) ?: return false
    if (toIban(qr.account) != draftIban) return false
    val amount = qr.amountMinor ?: return true
    val prices = draft.programs.flatMap { p -> p.options.map { it.amountMinor } }
    val deposit = draft.deposit
    val known = prices + listOfNotNull(deposit?.amountMinor) +
        (if (deposit != null) prices.mapNotNull { remainderAmount(it, deposit) } else emptyList())
    // A per-day price is multiplied by the days chosen, so it cannot be compared.
    if (known.isEmpty() || draft.programs.any { p -> p.options.any { it.perDay } }) return true
    return amount in known
}

/**
 * Decides what to show when the event has both payment QR images and a draft read from its text.
 * Returns the image QRs to show and the draft to keep:
 * - no image QR matches the draft: both stay (an unrelated QR, e.g. a hotel's, must not hide the club payment);
 * - a match and the draft's deadline has passed: the draft stays (it shows the too-late notice) and the
 *   matching QRs are dropped, so the deadline holds for image QRs too;
 * - a match otherwise: the QR replaces the draft, as a ready QR always did; a QR without an amount gets the
 *   price from the text ([priceForAmountlessQr]), or stays without one (shown as unknown).
 */
fun reconcileImageQrsWithDraft(
    imageQrs: List<QrPayment>,
    draft: ParsedPayment?,
    today: kotlinx.datetime.LocalDate
): Pair<List<QrPayment>, ParsedPayment?> {
    if (draft == null || imageQrs.isEmpty()) return imageQrs to draft
    val matching = imageQrs.filter { imageQrMatchesDraft(it, draft) }
    return when {
        matching.isEmpty() -> imageQrs to draft
        isPastDue(draft, today) -> (imageQrs - matching.toSet()) to draft
        else -> {
            // An image QR often carries no amount: always try to read it from the text, else it stays unknown.
            val price = priceForAmountlessQr(draft, today)
            imageQrs.map { if (it in matching && it.amountMinor == null) it.copy(amountMinor = price) else it } to null
        }
    }
}

/**
 * The amount for a QR that names none, read from the text: the club price valid today. Null when the text gives
 * no single answer (several programs with different prices, a deposit, per-day prices); the amount is never guessed.
 */
fun priceForAmountlessQr(draft: ParsedPayment, today: kotlinx.datetime.LocalDate): Long? {
    if (draft.deposit != null) return null
    val all = draft.programs.flatMap { applicableOptions(it.options) }
    if (all.isEmpty() || all.any { it.perDay }) return null
    if (programsDiffer(draft)) return all.map { it.amountMinor }.distinct().singleOrNull()
    return preselectedAmount(draft, today)?.takeUnless { it.perDay }?.amountMinor
}

/**
 * Gives every QR that names no amount the price read from the event text ([priceForAmountlessQr]), whether the
 * QR came from a link or an image. The QR must be for the account in the text or for the club account (an
 * unrelated one, e.g. a hotel's, is left alone). Without a price in the text the QR stays amountless.
 */
fun fillAmountlessQrs(qrs: List<QrPayment>, draft: ParsedPayment?, today: kotlinx.datetime.LocalDate): List<QrPayment> {
    if (draft == null || qrs.none { it.amountMinor == null }) return qrs
    val price = priceForAmountlessQr(draft, today) ?: return qrs
    val draftIban = draft.iban?.let(::toIban) ?: draft.account?.let(::toIban)
    return qrs.map { qr ->
        val related = draftIban == null || toIban(qr.account) == draftIban || isClubAccount(qr.account)
        if (qr.amountMinor == null && related) qr.copy(amountMinor = price) else qr
    }
}
