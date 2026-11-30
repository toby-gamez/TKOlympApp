package com.tkolymp.tkolympapp

import com.tkolymp.shared.deleteSharedFiles
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalForeignApi::class)
class SharedFilesCleanupTest {
    @Test
    fun deletesOnlySharedFiles() {
        val fm = NSFileManager.defaultManager
        val dir = NSTemporaryDirectory() + "shared-" + NSUUID().UUIDString
        try {
            fm.createDirectoryAtPath("$dir/coil3_disk_cache", withIntermediateDirectories = true, attributes = null, error = null)
            listOf("tkolymp_payment_1.png", "notification_settings.json", "keep.json", "coil3_disk_cache/a.png")
                .forEach { fm.createFileAtPath("$dir/$it", contents = null, attributes = null) }

            deleteSharedFiles(dir)

            assertEquals(setOf("keep.json", "coil3_disk_cache"), fm.contentsOfDirectoryAtPath(dir, error = null)?.toSet())
            assertEquals(listOf<Any?>("a.png"), fm.contentsOfDirectoryAtPath("$dir/coil3_disk_cache", error = null))
        } finally {
            fm.removeItemAtPath(dir, error = null)
        }
    }
}
