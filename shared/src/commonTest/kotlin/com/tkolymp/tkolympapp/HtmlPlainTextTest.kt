package com.tkolymp.tkolympapp

import com.tkolymp.shared.html.HtmlPlainText
import kotlin.test.Test
import kotlin.test.assertEquals

class HtmlPlainTextTest {
    private fun check(expected: String, html: String) = assertEquals(expected, HtmlPlainText.convert(html))

    @Test fun paragraphsAndInlineTags() = check("Ahoj světe!\n\nDruhý", "<p>Ahoj <b>světe</b>!</p>\n<p>Druhý</p>")

    @Test fun lineBreaks() = check("a\nb", "<p>a <br/> b</p>")

    @Test fun emptyParagraphsCollapse() = check("a\n\nb", "<p>a</p><p><br></p><p>&nbsp;</p><p>b</p>")

    @Test fun entities() = check("a & b <c> 😀", "a &amp; b&nbsp;&lt;c&gt; &#128512;")

    @Test fun lists() = check("Vem:\n\n• boty\n• pití\n\nKonec", "<p>Vem:</p><ul><li><p>boty</p></li> <li>pití</li></ul><p>Konec</p>")

    @Test fun nestedAndOrderedLists() =
        check("1. a\n  • x\n2. b", "<ol><li>a<ul><li>x</li></ul></li><li>b</li></ol>")

    @Test fun linkKeepsAddress() =
        check("Viz web (https://x.cz/?a=1&b=2).", "<p>Viz <a href=\"https://x.cz/?a=1&amp;b=2\">web</a>.</p>")

    @Test fun linkAddressNotRepeated() =
        check("www.x.cz a@x.cz", "<a href=\"https://x.cz/\">www.x.cz</a> <a href=\"mailto:a@x.cz\">a@x.cz</a>")

    @Test fun tables() = check("a · b\nc · d", "<table><tr><td>a</td><td>b</td></tr><tr><td>c</td><td>d</td></tr></table>")

    @Test fun preKeepsLineBreaks() = check("a\n  b", "<pre>a\n  b</pre>")

    @Test fun scriptsAndImagesDropped() =
        check("a", "<script>x()</script><p>a<img src=\"https://tkolymp.cz/i.png\"></p>")

    @Test fun plainTextBody() = check("Jen text", "Jen text")

    @Test fun shareTextSkipsEmptyParts() {
        assertEquals("Titulek\n\nText", HtmlPlainText.shareText(" Titulek ", "<p>Text</p>"))
        assertEquals("Titulek", HtmlPlainText.shareText("Titulek", null))
        assertEquals("Text", HtmlPlainText.shareText(null, "<p>Text</p>"))
        assertEquals("", HtmlPlainText.shareText(null, "<p></p>"))
    }
}
