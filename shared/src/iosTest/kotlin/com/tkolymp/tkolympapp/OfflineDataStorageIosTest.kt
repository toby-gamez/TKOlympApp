package com.tkolymp.tkolympapp

import com.tkolymp.shared.storage.OfflineDataStorageIos
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.writeToFile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull

@OptIn(ExperimentalForeignApi::class)
class OfflineDataStorageIosTest {
    private val fm = NSFileManager.defaultManager
    private val dir = NSTemporaryDirectory() + "/offline-" + NSUUID().UUIDString

    private fun storage() = OfflineDataStorageIos(dir)
    private fun files() = fm.contentsOfDirectoryAtPath(dir, error = null).orEmpty().map { it as String }
    private fun hashes() = files().filter { it.length == 64 }

    private fun put(name: String, text: String) {
        fm.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        @Suppress("CAST_NEVER_SUCCEEDS")
        (text as NSString).writeToFile("$dir/$name", atomically = true, encoding = NSUTF8StringEncoding, error = null)
    }

    /** File name the storage uses for [key], found by saving it to a scratch directory. */
    private suspend fun hashOf(key: String): String {
        val scratch = "$dir-hash"
        OfflineDataStorageIos(scratch).save(key, "x")
        val name = fm.contentsOfDirectoryAtPath(scratch, error = null).orEmpty().map { it as String }.single { it.length == 64 }
        fm.removeItemAtPath(scratch, error = null)
        return name
    }

    @AfterTest
    fun cleanUp() {
        fm.removeItemAtPath(dir, error = null)
        fm.removeItemAtPath("$dir-hash", error = null)
    }

    @Test
    fun secondSaveReplacesTheFirst() = runTest {
        storage().save("a", "first")
        storage().save("a", "druhý 🎉")
        assertEquals("druhý 🎉", storage().load("a"))
        assertEquals(2, files().size)
    }

    @Test
    fun saveAllKeepsEveryKeyAcrossInstances() = runTest {
        val entries = (1..500).associate { "offline_event_$it" to "v$it" }
        storage().saveAll(entries)
        storage().saveAll(mapOf("offline_event_1" to "new", "other" to "o"))
        assertEquals(entries.keys + "other", storage().allKeys())
        assertEquals("new", storage().load("offline_event_1"))
        assertEquals("v500", storage().load("offline_event_500"))
    }

    @Test
    fun deleteByPrefixRemovesOnlyMatchingKeys() = runTest {
        storage().saveAll(mapOf("offline_a" to "1", "personal_events_v1" to "2"))
        storage().deleteByPrefix("offline_")
        assertNull(storage().load("offline_a"))
        assertEquals("2", storage().load("personal_events_v1"))
        assertEquals(setOf("personal_events_v1"), storage().allKeys())
    }

    @Test
    fun emptyPrefixRemovesUnindexedFilesToo() = runTest {
        storage().save("a", "1")
        put("f".repeat(64), "orphan")
        put("f".repeat(64) + ".tmp", "orphan")
        storage().deleteByPrefix("")
        assertEquals(listOf("offline_index_v2.tsv"), files())
    }

    @Test
    fun failedWriteIsReported() = runTest {
        put("blocker", "a file where the directory should be")
        assertFails { OfflineDataStorageIos("$dir/blocker").save("a", "1") }
    }

    @Test
    fun recoveryPromotesStuckVersionsAndRebuildsKeys() = runTest {
        val personal = hashOf("personal_events_v1")
        val camps = hashOf("offline_cal_CAMPS_all")
        val day = hashOf("camp_schedule_42_day_3")
        val event = hashOf("offline_event_7")
        put(personal, "old"); put("$personal.tmp", "new")
        put(camps, """{"id":"42"}""")
        put(day, "day3")
        put(event, "stale"); put("$event.tmp", "fresh")
        put("offline_index.tsv", ""); put("offline_index.tsv.tmp", "x\ty")

        assertEquals("new", storage().load("personal_events_v1"))
        assertEquals(setOf("personal_events_v1", "offline_cal_CAMPS_all", "camp_schedule_42_day_3"), storage().allKeys())
        assertEquals("fresh", storage().load("offline_event_7"))
        assertEquals(true, "offline_event_7" in storage().allKeys())
        assertEquals(4, hashes().size)
        assertEquals(5, files().size)
    }
}
