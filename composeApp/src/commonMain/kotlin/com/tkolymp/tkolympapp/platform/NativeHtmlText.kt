package com.tkolymp.tkolympapp.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tkolymp.shared.html.HtmlSanitizer

/*
 * Native HTML rendering: the sanitised club HTML (notices, event descriptions, group/person bios) is turned
 * into Compose text blocks + images instead of being loaded into a WebView. Text therefore uses the app's
 * typography and Dynamic Type, measures synchronously (no 200dp placeholder, no height jump), follows the
 * theme, and selection/links are the platform's own.
 *
 * The input has already been through [HtmlSanitizer] (fixed tag/attribute allowlist, quoted attributes) and
 * [autoLinkHtmlBody], so a small tokenizer is enough; no general-purpose HTML parser is needed.
 */

/** One rendered block of the document. */
internal sealed interface HtmlBlock {
    /** Paragraph-like text. [level] 1–6 for headings, 0 otherwise. */
    data class Paragraph(val text: AnnotatedString, val level: Int = 0, val quote: Boolean = false, val pre: Boolean = false) : HtmlBlock
    /** List item; [marker] is "•" or "3.", [depth] starts at 1. */
    data class ListItem(val marker: String, val depth: Int, val text: AnnotatedString) : HtmlBlock
    data class Image(val url: String, val alt: String?) : HtmlBlock
    data object Rule : HtmlBlock
}

/** Annotation tag prefix for a tappable bank account (copy to clipboard). */
private const val BANK_TAG = "tko-bank:"

private val tokenRegex = Regex("<[^>]*>|[^<]+")
private val tagNameRegex = Regex("^<\\s*(/?)\\s*([a-zA-Z][a-zA-Z0-9]*)")
private val attrRegex = Regex("([a-zA-Z_:][-a-zA-Z0-9_:.]*)\\s*=\\s*\"([^\"]*)\"")
private val whitespaceRegex = Regex("\\s+")
private val entityRegex = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,31});")

private val namedEntities = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0",
    "ndash" to "–", "mdash" to "—", "hellip" to "…", "bdquo" to "„", "ldquo" to "“", "rdquo" to "”",
    "lsquo" to "‘", "rsquo" to "’", "sbquo" to "‚", "laquo" to "«", "raquo" to "»", "bull" to "•",
    "middot" to "·", "copy" to "©", "reg" to "®", "trade" to "™", "euro" to "€", "deg" to "°",
    "times" to "×", "shy" to "\u00AD", "zwj" to "\u200D", "zwnj" to "\u200C",
)

internal fun decodeHtmlEntities(s: String): String = entityRegex.replace(s) { m ->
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

private val blockTags = setOf(
    "p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre", "figure", "figcaption",
    "table", "thead", "tbody", "tfoot", "tr", "caption", "ul", "ol", "li",
)

/** Styling inputs the parser needs to build the annotated strings. */
internal data class HtmlStyle(val linkColor: Color, val codeBackground: Color, val markBackground: Color)

/**
 * Parses sanitised, auto-linked HTML into [HtmlBlock]s. Whitespace is collapsed like a browser does;
 * `<br>` and `<pre>` keep their line breaks.
 */
internal fun parseHtmlBlocks(html: String, style: HtmlStyle): List<HtmlBlock> {
    val blocks = mutableListOf<HtmlBlock>()
    var builder = AnnotatedString.Builder()
    // Pending trailing space: emitted only if more inline text follows on the same block.
    var pendingSpace = false
    var headingLevel = 0
    var quoteDepth = 0
    var preDepth = 0
    var cellIndex = 0
    // List stack: null marker = unordered, else the running counter of an <ol>.
    val lists = ArrayDeque<IntArray?>()
    var currentListMarker: String? = null
    var currentListDepth = 0
    // Open inline spans, popped by their closing tag (sanitised input is well nested enough).
    val openInline = ArrayDeque<Pair<String, Int>>() // tag name -> builder push count

    fun flush() {
        val text = builder.toAnnotatedString()
        val trimmed = if (preDepth > 0) text else text.trimBlock()
        if (trimmed.text.isNotBlank()) {
            val marker = currentListMarker
            blocks += if (marker != null) {
                HtmlBlock.ListItem(marker, currentListDepth, trimmed)
            } else {
                HtmlBlock.Paragraph(trimmed, headingLevel, quote = quoteDepth > 0, pre = preDepth > 0)
            }
            currentListMarker = null
        }
        // Re-open the inline styles still active so they continue in the next block.
        val reopen = openInline.toList()
        builder = AnnotatedString.Builder()
        openInline.clear()
        reopen.forEach { (tag, _) -> openInline.addLast(tag to pushInline(builder, tag, null, style)) }
        pendingSpace = false
    }

    for (token in tokenRegex.findAll(html).map { it.value }) {
        if (!token.startsWith("<")) {
            if (preDepth > 0) {
                builder.append(decodeHtmlEntities(token))
                continue
            }
            val collapsed = decodeHtmlEntities(whitespaceRegex.replace(token, " "))
            if (collapsed.isEmpty()) continue
            val startsWithSpace = collapsed.first() == ' '
            val endsWithSpace = collapsed.last() == ' '
            val core = collapsed.trim(' ')
            if (core.isEmpty()) {
                if (builder.length > 0) pendingSpace = true
                continue
            }
            if ((pendingSpace || startsWithSpace) && builder.length > 0 && !builder.endsWithBreak()) builder.append(' ')
            builder.append(core)
            pendingSpace = endsWithSpace
            continue
        }
        val nameMatch = tagNameRegex.find(token) ?: continue
        val closing = nameMatch.groupValues[1] == "/"
        val name = nameMatch.groupValues[2].lowercase()
        val attrs = attrRegex.findAll(token).associate { it.groupValues[1].lowercase() to decodeHtmlEntities(it.groupValues[2]) }

        when {
            name == "br" -> { builder.append('\n'); pendingSpace = false }
            name == "hr" -> { flush(); blocks += HtmlBlock.Rule }
            name == "img" -> {
                val src = attrs["src"]
                if (src != null && src.startsWith("https://")) {
                    flush()
                    blocks += HtmlBlock.Image(src, attrs["alt"])
                }
            }
            name in blockTags -> {
                if (name == "li" && closing) { flush(); continue }
                flush()
                when (name) {
                    "h1", "h2", "h3", "h4", "h5", "h6" -> headingLevel = if (closing) 0 else name[1].digitToInt()
                    "blockquote" -> quoteDepth = (quoteDepth + if (closing) -1 else 1).coerceAtLeast(0)
                    "pre" -> preDepth = (preDepth + if (closing) -1 else 1).coerceAtLeast(0)
                    "ul" -> if (closing) lists.removeLastOrNull() else lists.addLast(null)
                    "ol" -> if (closing) lists.removeLastOrNull() else lists.addLast(intArrayOf(0))
                    "tr" -> cellIndex = 0
                    "li" -> {
                        val top = lists.lastOrNull()
                        currentListDepth = lists.size.coerceAtLeast(1)
                        currentListMarker = if (top != null) { top[0]++; "${top[0]}." } else "•"
                    }
                }
            }
            name == "td" || name == "th" -> {
                if (!closing) {
                    if (cellIndex > 0) builder.append("  ·  ")
                    cellIndex++
                    if (name == "th") openInline.addLast("b" to pushInline(builder, "b", null, style))
                } else if (name == "th") {
                    closeInline(builder, openInline, "b")
                }
            }
            closing -> closeInline(builder, openInline, name)
            else -> {
                val pushed = pushInline(builder, name, attrs, style)
                if (pushed > 0) openInline.addLast(name to pushed)
            }
        }
    }
    flush()
    return blocks
}

/** Starts the span for an inline tag; returns how many builder levels were pushed (0 = not a styling tag). */
private fun pushInline(b: AnnotatedString.Builder, tag: String, attrs: Map<String, String>?, style: HtmlStyle): Int {
    val span: SpanStyle? = when (tag) {
        "b", "strong" -> SpanStyle(fontWeight = FontWeight.Bold)
        "i", "em" -> SpanStyle(fontStyle = FontStyle.Italic)
        "u", "ins" -> SpanStyle(textDecoration = TextDecoration.Underline)
        "s", "strike", "del" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        "code" -> SpanStyle(fontFamily = FontFamily.Monospace, background = style.codeBackground)
        "mark" -> SpanStyle(background = style.markBackground)
        "small" -> SpanStyle(fontSize = 0.85.em)
        "sub" -> SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 0.75.em)
        "sup" -> SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.75.em)
        else -> null
    }
    if (span != null) { b.pushStyle(span); return 1 }
    if (tag == "a") {
        val href = attrs?.get("href") ?: return 0
        b.pushLink(LinkAnnotation.Url(href, TextLinkStyles(SpanStyle(color = style.linkColor))))
        return 1
    }
    if (tag == "span" && attrs?.get("class") == "tko-bank-account") {
        val account = attrs["data-account"] ?: return 0
        b.pushLink(
            LinkAnnotation.Clickable(
                BANK_TAG + account,
                TextLinkStyles(SpanStyle(color = style.linkColor, textDecoration = TextDecoration.Underline)),
                linkInteractionListener = null
            )
        )
        return 1
    }
    return 0
}

private fun closeInline(b: AnnotatedString.Builder, open: ArrayDeque<Pair<String, Int>>, tag: String) {
    val aliases = when (tag) {
        "strong" -> setOf("strong", "b"); "b" -> setOf("b", "strong")
        "em" -> setOf("em", "i"); "i" -> setOf("i", "em")
        else -> setOf(tag)
    }
    val idx = open.indexOfLast { it.first in aliases }
    if (idx < 0) return
    // Pop everything above it too (mis-nested input), then the tag itself.
    while (open.size > idx) {
        val (_, count) = open.removeLast()
        repeat(count) { b.pop() }
    }
}

private fun AnnotatedString.Builder.endsWithBreak(): Boolean =
    length > 0 && toAnnotatedString().text.last() == '\n'

/** Trims surrounding whitespace/newlines of a block while keeping the spans. */
private fun AnnotatedString.trimBlock(): AnnotatedString {
    val start = text.indexOfFirst { !it.isWhitespace() }
    if (start < 0) return AnnotatedString("")
    val end = text.indexOfLast { !it.isWhitespace() } + 1
    return subSequence(start, end)
}

/**
 * Renders sanitised club HTML as native Compose text and images (no WebView). Same contract as [HtmlText]:
 * links open in the system (http/https/mailto/tel only), bank-account numbers copy to the clipboard and call
 * [onBankAccountCopy], images open via [onImageClick], [selectable] enables text selection.
 */
@Composable
internal fun NativeHtmlText(
    html: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.Unspecified,
    linkColor: Color = Color.Unspecified,
    textSizeSp: Float = 14f,
    selectable: Boolean = false,
    onImageClick: ((String) -> Unit)? = null,
    onBankAccountCopy: ((String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val resolvedText = if (textColor != Color.Unspecified) textColor else colors.onSurface
    val resolvedLink = if (linkColor != Color.Unspecified) linkColor else colors.primary
    val style = HtmlStyle(resolvedLink, colors.surfaceVariant, colors.tertiaryContainer)
    val blocks = remember(html, style) {
        parseHtmlBlocks(autoLinkHtmlBody(HtmlSanitizer.sanitize(html)), style)
    }
    val uriHandler = LocalUriHandler.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    // Route link taps: only plain web/mail/phone links leave the app; bank accounts copy.
    val withHandlers: (AnnotatedString) -> AnnotatedString = { text ->
        buildAnnotatedString {
            // Text + span styles only; the parser's links are re-added below with listeners attached.
            append(AnnotatedString(text.text, text.spanStyles, text.paragraphStyles))
            // Replace each link annotation with one that carries our listener.
            text.getLinkAnnotations(0, text.length).forEach { range ->
                val link = range.item
                when (link) {
                    is LinkAnnotation.Url -> addLink(
                        LinkAnnotation.Url(link.url, link.styles) {
                            val url = link.url
                            if (url.lowercase().let { u -> listOf("http://", "https://", "mailto:", "tel:").any(u::startsWith) }) {
                                try { uriHandler.openUri(url) } catch (_: Throwable) {}
                            }
                        },
                        range.start, range.end
                    )
                    is LinkAnnotation.Clickable -> addLink(
                        LinkAnnotation.Clickable(link.tag, link.styles) {
                            val account = link.tag.removePrefix(BANK_TAG)
                            clipboard.setText(AnnotatedString(account))
                            onBankAccountCopy?.invoke(account)
                        },
                        range.start, range.end
                    )
                    else -> {}
                }
            }
        }
    }

    val base = MaterialTheme.typography.bodyLarge.copy(
        color = resolvedText,
        fontSize = textSizeSp.sp,
        lineHeight = (textSizeSp * 1.4f).sp,
    )

    val content: @Composable () -> Unit = {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is HtmlBlock.Paragraph -> ParagraphBlock(block, withHandlers(block.text), base, resolvedLink)
                    is HtmlBlock.ListItem -> Row(Modifier.fillMaxWidth().padding(start = (16 * (block.depth - 1)).dp)) {
                        Text(block.marker, style = base, modifier = Modifier.width(if (block.marker == "•") 18.dp else 26.dp))
                        Text(withHandlers(block.text), style = base, modifier = Modifier.weight(1f))
                    }
                    is HtmlBlock.Image -> {
                        val click = onImageClick
                        RemoteImage(
                            url = block.url,
                            keepAspectRatio = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .then(if (click != null) Modifier.clickable { click(block.url) } else Modifier),
                            fallback = {}
                        )
                    }
                    HtmlBlock.Rule -> Box(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp)
                            .background(colors.outlineVariant)
                    )
                }
            }
        }
    }
    if (selectable) SelectionContainer { content() } else content()
}

@Composable
private fun ParagraphBlock(block: HtmlBlock.Paragraph, text: AnnotatedString, base: TextStyle, accent: Color) {
    val style = when (block.level) {
        1 -> base.copy(fontSize = base.fontSize * 1.5f, lineHeight = base.fontSize * 1.9f, fontWeight = FontWeight.Bold)
        2 -> base.copy(fontSize = base.fontSize * 1.3f, lineHeight = base.fontSize * 1.7f, fontWeight = FontWeight.Bold)
        3 -> base.copy(fontSize = base.fontSize * 1.15f, lineHeight = base.fontSize * 1.5f, fontWeight = FontWeight.Bold)
        in 4..6 -> base.copy(fontWeight = FontWeight.Bold)
        else -> if (block.pre) base.copy(fontFamily = FontFamily.Monospace) else base
    }
    if (block.quote) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(accent.copy(alpha = 0.5f), RoundedCornerShape(2.dp)))
            Text(text, style = style.copy(color = style.color.copy(alpha = 0.8f)), modifier = Modifier.padding(start = 10.dp).weight(1f))
        }
    } else {
        Text(text, style = style, modifier = Modifier.fillMaxWidth())
    }
}
