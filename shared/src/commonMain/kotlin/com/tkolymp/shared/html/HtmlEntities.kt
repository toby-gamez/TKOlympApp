package com.tkolymp.shared.html

private val entityRegex = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,31});")

private val namedEntities = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0",
    "ndash" to "–", "mdash" to "—", "hellip" to "…", "bdquo" to "„", "ldquo" to "“", "rdquo" to "”",
    "lsquo" to "‘", "rsquo" to "’", "sbquo" to "‚", "laquo" to "«", "raquo" to "»", "bull" to "•",
    "middot" to "·", "copy" to "©", "reg" to "®", "trade" to "™", "euro" to "€", "deg" to "°",
    "times" to "×", "shy" to "\u00AD", "zwj" to "\u200D", "zwnj" to "\u200C",
)

/** Replaces named and numeric HTML entities; unknown ones are kept as they are. */
fun decodeHtmlEntities(s: String): String = entityRegex.replace(s) { m ->
    val body = m.groupValues[1]
    when {
        body.startsWith("#x") || body.startsWith("#X") -> body.substring(2).toIntOrNull(16)?.let(::codePointToString)
        body.startsWith("#") -> body.substring(1).toIntOrNull()?.let(::codePointToString)
        else -> namedEntities[body] ?: namedEntities[body.lowercase()]
    } ?: m.value
}

private fun codePointToString(cp: Int): String? = when {
    cp <= 0 || cp > 0x10FFFF || cp in 0xD800..0xDFFF -> null
    cp < 0x10000 -> cp.toChar().toString()
    else -> {
        val v = cp - 0x10000
        charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
    }
}
