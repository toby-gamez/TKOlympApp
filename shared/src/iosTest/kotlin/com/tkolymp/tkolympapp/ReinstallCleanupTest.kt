package com.tkolymp.tkolympapp

import com.tkolymp.shared.storage.clearKeychainAfterReinstall
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalForeignApi::class)
class ReinstallCleanupTest {
    private val suite = "reinstall-" + NSUUID().UUIDString
    private val defaults = NSUserDefaults(suiteName = suite)
    private val dir = NSTemporaryDirectory() + suite
    private var clears = 0

    private fun launch(success: Boolean = true) =
        clearKeychainAfterReinstall(defaults, dir) { clears++; success }

    @AfterTest
    fun cleanUp() {
        defaults.removePersistentDomainForName(suite)
        NSFileManager.defaultManager.removeItemAtPath(dir, error = null)
    }

    @Test
    fun newInstallClearsOnce() {
        launch()
        launch()
        assertEquals(1, clears)
    }

    @Test
    fun updateKeepsTheLogin() {
        defaults.setObject("cs", "language_code")
        launch()
        // Still an existing install later, even if the trace is gone.
        defaults.removeObjectForKey("language_code")
        launch()
        assertEquals(0, clears)
    }

    @Test
    fun updateWithOnlyOfflineDataKeepsTheLogin() {
        NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        launch()
        assertEquals(0, clears)
    }

    @Test
    fun failedCleanupIsRetried() {
        launch(success = false)
        launch()
        assertEquals(2, clears)
    }
}
