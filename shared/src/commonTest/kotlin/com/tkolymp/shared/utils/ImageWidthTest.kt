package com.tkolymp.shared.utils

import kotlin.test.Test
import kotlin.test.assertEquals

class ImageWidthTest {
    private val url = "https://tkolymp.cz/f/1/a.png"

    @Test fun roundsUpToSupportedWidth() {
        assertEquals("$url?w=64", withImageWidth(url, 48))
        assertEquals("$url?w=128", withImageWidth(url, 96))
        assertEquals("$url?w=256", withImageWidth(url, 240))
        assertEquals("$url?w=512", withImageWidth(url, 480))
        assertEquals("$url?w=1024", withImageWidth(url, 4000))
    }

    @Test fun leavesForeignAndQueriedUrlsAlone() {
        assertEquals("https://x.cz/a.png", withImageWidth("https://x.cz/a.png", 96))
        assertEquals("$url?w=64", withImageWidth("$url?w=64", 256))
        assertEquals(null, withImageWidth(null, 96))
    }
}
