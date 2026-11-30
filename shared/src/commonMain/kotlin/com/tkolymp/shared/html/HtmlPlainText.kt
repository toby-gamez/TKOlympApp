package com.tkolymp.shared.html

/**
 * Converts backend HTML to readable plain text (e.g. for sharing): paragraphs are separated by a blank line,
 * list items get "•" or a number, and links keep their address. Images are dropped.
 */
object HtmlPlainText {
    private val tokenRegex = Regex("<[^>]*>|[^<]+")
    private val tagNameRegex = Regex("^<(/?)([a-zA-Z][a-zA-Z0-9]*)")
    private val hrefRegex = Regex("\\shref=\"([^\"]*)\"")
    private val whitespaceRegex = Regex("[ \\t\\r\\n\\u000C]+")
    private val tooManyBreaks = Regex("\n{3,}")

    /** Blocks set apart by a blank line; [lineTags] only start a new line. */
    private val paragraphTags = setOf(
        "p", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre", "figure", "table", "ul", "ol", "hr",
    )
    private val lineTags = setOf("div", "li", "tr", "caption", "figcaption")

    fun convert(html: String): String {
        val out = StringBuilder()
        // null = unordered list, else the running counter of an <ol>.
        val lists = ArrayDeque<IntArray?>()
        // True right after a list marker, so the <p> editors put inside <li> stays on the marker's line.
        var afterMarker = false
        var preDepth = 0
        var firstCell = true
        var href: String? = null
        var linkStart = 0

        fun breakLine(count: Int) {
            if (afterMarker) return
            while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
            if (out.isEmpty()) return
            val present = out.length - out.trimEnd('\n').length
            repeat(count - present) { out.append('\n') }
        }

        for (token in tokenRegex.findAll(HtmlSanitizer.sanitize(html)).map { it.value }) {
            if (!token.startsWith("<")) {
                val text = if (preDepth > 0) {
                    token
                } else {
                    val collapsed = whitespaceRegex.replace(token, " ")
                    val atGap = out.isEmpty() || out.last() == ' ' || out.last() == '\n'
                    if (atGap) collapsed.trimStart(' ') else collapsed
                }
                if (text.isEmpty()) continue
                out.append(decodeHtmlEntities(text).replace('\u00A0', ' ').replace("\u00AD", ""))
                if (text.isNotBlank()) afterMarker = false
                continue
            }
            val match = tagNameRegex.find(token) ?: continue
            val closing = match.groupValues[1] == "/"
            val name = match.groupValues[2].lowercase()
            when (name) {
                "br" -> if (!afterMarker) {
                    while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
                    out.append('\n')
                }
                "a" -> if (!closing) {
                    href = hrefRegex.find(token)?.groupValues?.get(1)?.let(::decodeHtmlEntities)
                    linkStart = out.length
                } else {
                    val target = href
                    if (target != null) appendAddress(out, linkStart.coerceAtMost(out.length), target)
                    href = null
                }
                "td", "th" -> if (!closing) {
                    if (!firstCell) out.append(" · ")
                    firstCell = false
                }
                "li" -> {
                    if (closing) {
                        afterMarker = false
                        breakLine(1)
                    } else {
                        afterMarker = false
                        breakLine(1)
                        val counter = lists.lastOrNull()
                        repeat((lists.size - 1).coerceAtLeast(0)) { out.append("  ") }
                        out.append(if (counter != null) "${++counter[0]}. " else "• ")
                        afterMarker = true
                    }
                }
                "ul", "ol" -> {
                    afterMarker = false
                    if (closing) lists.removeLastOrNull()
                    breakLine(if (lists.isEmpty()) 2 else 1)
                    if (!closing) lists.addLast(if (name == "ol") intArrayOf(0) else null)
                }
                in paragraphTags -> {
                    if (name == "pre") preDepth = (preDepth + if (closing) -1 else 1).coerceAtLeast(0)
                    breakLine(if (lists.isEmpty()) 2 else 1)
                }
                in lineTags -> {
                    breakLine(1)
                    if (name == "tr") firstCell = true
                }
            }
        }
        return tooManyBreaks.replace(out.lines().joinToString("\n") { it.trimEnd() }, "\n\n").trim()
    }

    /** The text to share for a titled piece of content: the title, a blank line, then the body as plain text. */
    fun shareText(title: String?, html: String?): String =
        listOf(title?.trim().orEmpty(), html?.let(::convert).orEmpty())
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

    private fun appendAddress(out: StringBuilder, start: Int, href: String) {
        val label = out.substring(start).trim()
        val address = href.removePrefix("mailto:").removePrefix("tel:")
        fun bare(s: String) = s.replace(" ", "").substringAfter("://").removePrefix("www.").trimEnd('/').lowercase()
        when {
            label.isEmpty() -> out.append(address)
            bare(label) != bare(address) -> {
                while (out.last() == ' ') out.setLength(out.length - 1)
                out.append(" (").append(address).append(')')
            }
        }
    }
}
