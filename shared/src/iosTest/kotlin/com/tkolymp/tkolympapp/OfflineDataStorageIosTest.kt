package com.tkolymp.tkolympapp

import com.tkolymp.shared.storage.OfflineDataStorageIos
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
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

    private val flagsDone = ".backup_flags_v1"

    private fun storage() = OfflineDataStorageIos(dir)
    private fun files() = fm.contentsOfDirectoryAtPath(dir, error = null).orEmpty().map { it as String }.filter { it != flagsDone }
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

    /** A new NSURL each time: an instance caches its resource values. */
    private fun isExcluded(name: String): Boolean = memScoped {
        val value = alloc<ObjCObjectVar<Any?>>()
        NSURL.fileURLWithPath("$dir/$name").getResourceValue(value.ptr, NSURLIsExcludedFromBackupKey, null)
        value.value == true
    }

    private val deviceOnly = listOf(
        "personal_events_v1", "camp_schedule_42_day_3", "camp_schedule_photo_42_day_3",
        "achievements_earned_badges", "achievements_seen_diploma_ids", "dismissed_cancelled_replacements",
    )
    private val leftOut = listOf("saved_payments_me", "offline_people", "offline_payments_person_7", "registrant_couple_3", "achievements_context")

    @Test
    fun paymentsAndDownloadedDataAreNotBackedUp() = runTest {
        val storage = storage()
        // The second round overwrites the files, which must not lose the flag.
        repeat(2) { storage.saveAll((deviceOnly + leftOut).associateWith { "v" }) }
        deviceOnly.forEach { assertEquals(false, isExcluded(hashOf(it)), it) }
        leftOut.forEach { assertEquals(true, isExcluded(hashOf(it)), it) }
        assertEquals(false, isExcluded("offline_index_v2.tsv"))
    }

    @Test
    fun filesOfEarlierVersionsAreExcludedOnFirstUse() = runTest {
        storage().saveAll(mapOf("offline_people" to "p", "personal_events_v1" to "e"))
        fm.removeItemAtPath("$dir/$flagsDone", error = null)
        put(hashOf("offline_people"), "p")
        put(hashOf("camp_schedule_groupnum_42"), "s")
        assertEquals(false, isExcluded(hashOf("offline_people")))

        val storage = storage()
        storage.allKeys()
        assertEquals(true, isExcluded(hashOf("offline_people")))
        assertEquals(false, isExcluded(hashOf("personal_events_v1")))
        // Not in the index: excluded until its key is known.
        assertEquals(true, isExcluded(hashOf("camp_schedule_groupnum_42")))
        assertEquals("s", storage.load("camp_schedule_groupnum_42"))
        assertEquals(false, isExcluded(hashOf("camp_schedule_groupnum_42")))
        assertEquals(true, fm.fileExistsAtPath("$dir/$flagsDone"))
    }

    @Test
    fun restoredBackupKeepsDeviceOnlyDataAndForgetsTheRest() = runTest {
        storage().saveAll(mapOf("offline_people" to "p", "personal_events_v1" to "e"))
        fm.removeItemAtPath("$dir/${hashOf("offline_people")}", error = null)
        assertEquals(setOf("personal_events_v1"), storage().allKeys())
        assertEquals("e", storage().load("personal_events_v1"))
    }
}
