package com.tkolymp.tkolympapp

import com.tkolymp.shared.update.AppStoreRelease
import com.tkolymp.shared.update.parseAppStoreLookup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppStoreLookupTest {
    @Test fun parsesListedApp() = assertEquals(
        AppStoreRelease("2.3.0", "https://apps.apple.com/cz/app/tk-olymp/id1?uo=4"),
        parseAppStoreLookup(
            """{"resultCount":1,"results":[{"version":"2.3.0","trackViewUrl":"https://apps.apple.com/cz/app/tk-olymp/id1?uo=4","bundleId":"x","price":0}]}"""
        ),
    )

    @Test fun notListedIsNull() = assertNull(parseAppStoreLookup("""{"resultCount":0,"results":[]}"""))

    @Test fun missingVersionIsNull() =
        assertNull(parseAppStoreLookup("""{"resultCount":1,"results":[{"trackViewUrl":"https://apps.apple.com/x"}]}"""))

    @Test fun nonHttpsUrlIsNull() =
        assertNull(parseAppStoreLookup("""{"resultCount":1,"results":[{"version":"1.0","trackViewUrl":"http://apps.apple.com/x"}]}"""))
}
