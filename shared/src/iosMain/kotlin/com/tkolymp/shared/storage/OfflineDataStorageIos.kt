package com.tkolymp.shared.storage

import com.tkolymp.shared.Logger
import com.tkolymp.shared.sync.OfflineKeys
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSDataWritingFileProtectionComplete
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionComplete
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.writeToFile
import platform.posix.rename

internal fun defaultOfflineDirectory(): String {
    val appSupport = NSSearchPathForDirectoriesInDomains(
        NSApplicationSupportDirectory, NSUserDomainMask, true
    ).firstOrNull() as? String ?: ""
    return "$appSupport/offline"
}

/** @param directory where blobs are stored; null = Application Support/offline (tests pass their own). */
@OptIn(ExperimentalForeignApi::class)
class OfflineDataStorageIos(private val directory: String? = null) : OfflineDataStorage {
    private val fm get() = NSFileManager.defaultManager

    private val offlineDir: String by lazy {
        val dir = directory ?: defaultOfflineDirectory()
        // Cached member/payment data: keep it unreadable while the device is locked (the default class only
        // protects it until the first unlock after boot). New files inherit the directory's class; files
        // written before this change are upgraded once here. The app never reads this cache in the background.
        val protection = mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionComplete)
        fm.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = protection, error = null)
        fm.setAttributes(protection, ofItemAtPath = dir, error = null)
        fileNames(dir).forEach { name -> fm.setAttributes(protection, ofItemAtPath = "$dir/$name", error = null) }
        dir
    }

    private companion object {
        const val TAG = "OfflineDataStorage"
        const val LEGACY_INDEX = "offline_index.tsv"
        const val INDEX = "offline_index_v2.tsv"
        const val MAX_CAMP_DAYS = 31

        /** Empty file: the blobs written before backup exclusion existed have been flagged. */
        const val BACKUP_FLAGS_DONE = ".backup_flags_v1"
        val PROTECTED_WRITE = NSDataWritingAtomic or NSDataWritingFileProtectionComplete

        /**
         * What exists only on this phone and would be lost with it. These files stay in iCloud/computer backups;
         * everything else is left out, above all member and payment data. That includes the payments a user saved
         * (saved_payments_*): they are lost with the phone, which the owner accepted.
         */
        val BACKED_UP_PREFIXES = listOf(
            "personal_events_", "camp_schedule_", "achievements_earned_badges",
            "achievements_seen_diploma_ids", OfflineKeys.DISMISSED_CANCELLED,
        )
    }

    /** Guards [index] and every write or delete. Reads need no lock: writes replace files atomically. */
    private val mutex = Mutex()

    /** hash -> key, loaded on first use. Only read or changed under [mutex]. */
    private var index: MutableMap<String, String>? = null

    private fun sha256Hex(input: String): String {
        val data = (input as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return input.hashCode().toString()
        val digest = ByteArray(CC_SHA256_DIGEST_LENGTH)
        digest.usePinned { pinned ->
            CC_SHA256(data.bytes, data.length.convert(), pinned.addressOf(0).reinterpret<UByteVar>())
        }
        val hexChars = "0123456789abcdef"
        val sb = StringBuilder(CC_SHA256_DIGEST_LENGTH * 2)
        for (i in 0 until CC_SHA256_DIGEST_LENGTH) {
            val b = digest[i].toInt() and 0xFF
            sb.append(hexChars[(b ushr 4) and 0xF])
            sb.append(hexChars[b and 0xF])
        }
        return sb.toString()
    }

    private fun pathOf(name: String) = "$offlineDir/$name"

    private fun fileNames(dir: String): List<String> =
        fm.contentsOfDirectoryAtPath(dir, error = null).orEmpty().mapNotNull { it as? String }

    private fun read(path: String): String? =
        NSString.create(contentsOfFile = path, encoding = NSUTF8StringEncoding, error = null)?.toString()

    // NSDataWritingAtomic replaces an existing file. Never moveItemAtPath over one: it fails with error 516.
    private fun write(path: String, content: String) {
        val data = (content as NSString).dataUsingEncoding(NSUTF8StringEncoding)
        check(data?.writeToFile(path, options = PROTECTED_WRITE, error = null) == true) { "offline write failed" }
    }

    /** An atomic write creates a new file without the flag, so this has to follow every [write] of a blob. */
    private fun setBackupExclusion(path: String, key: String?): Boolean {
        val excluded = key == null || BACKED_UP_PREFIXES.none { key.startsWith(it) }
        val done = NSURL.fileURLWithPath(path).setResourceValue(excluded, NSURLIsExcludedFromBackupKey, null)
        if (!done) Logger.w(TAG, "backup exclusion failed")
        return done
    }

    private fun remove(path: String): Boolean =
        !fm.fileExistsAtPath(path) || fm.removeItemAtPath(path, error = null)

    private fun parseIndex(content: String): MutableMap<String, String> = content.lines()
        .map { it.split('\t', limit = 2) }
        .filter { it.size == 2 }
        .associateTo(mutableMapOf()) { it[0] to it[1] }

    private fun storeIndex(map: MutableMap<String, String>) {
        write(pathOf(INDEX), map.entries.joinToString("\n") { "${it.key}\t${it.value}" })
        index = map
    }

    /** Throws when the index exists but can't be read (locked device), so it is never replaced by an empty one. */
    private fun openIndex(): MutableMap<String, String> {
        index?.let { return it }
        val path = pathOf(INDEX)
        val loaded = if (fm.fileExistsAtPath(path)) {
            parseIndex(checkNotNull(read(path)) { "offline index unreadable" })
        } else recoverLegacyFiles()
        val names = fm.contentsOfDirectoryAtPath(offlineDir, error = null)?.mapNotNull { it as? String }?.toSet()
        if (names != null) {
            // Files written by earlier versions have no flag yet. Only once: it takes a while with thousands of files.
            // The index itself (only key names) is backed up.
            if (BACKUP_FLAGS_DONE !in names) {
                val failed = names.count { it != INDEX && !setBackupExclusion(pathOf(it), loaded[it]) }
                if (failed == 0) fm.createFileAtPath(pathOf(BACKUP_FLAGS_DONE), contents = null, attributes = null)
            }
            // After a restore from a backup the index still lists the files that were left out of it.
            loaded.keys.retainAll(names)
        }
        index = loaded
        return loaded
    }

    /**
     * Earlier versions could not overwrite files: the first save of a key stayed in `<hash>`, the latest one was
     * stuck in `<hash>.tmp`, and the index was empty. Puts the latest versions in place and indexes the keys that
     * can be rebuilt. Other files stay readable by key and are indexed again when loaded or saved.
     * Runs until it succeeds once (the v2 index then exists); a promoted file has no .tmp, so a rerun is safe.
     */
    private fun recoverLegacyFiles(): MutableMap<String, String> {
        val recovered = mutableMapOf<String, String>()
        fileNames(offlineDir).filter { it.endsWith(".tmp") && !it.startsWith(LEGACY_INDEX) }.forEach { name ->
            val target = pathOf(name.removeSuffix(".tmp"))
            // POSIX rename replaces the target atomically, so neither version can be lost halfway.
            check(rename(pathOf(name), target) == 0) { "offline recovery failed" }
        }
        val legacy = pathOf(LEGACY_INDEX)
        if (fm.fileExistsAtPath(legacy)) {
            recovered.putAll(parseIndex(checkNotNull(read(legacy)) { "offline index unreadable" }))
        }
        val names = fileNames(offlineDir).toSet()
        fun consider(key: String) {
            val hash = sha256Hex(key)
            if (hash in names) recovered[hash] = key
        }
        knownKeys.forEach(::consider)
        // Camp schedules are listed through allKeys(), so their keys are rebuilt from the cached camps.
        val camps = pathOf(sha256Hex(OfflineKeys.CAL_CAMPS_ALL))
        val ids = if (fm.fileExistsAtPath(camps)) {
            val json = checkNotNull(read(camps)) { "offline data unreadable" }
            Regex("\\d{1,9}").findAll(json).map { it.value }.toSet()
        } else emptySet()
        ids.forEach { id ->
            consider("camp_schedule_groupnum_$id")
            consider("camp_schedule_reminder_minutes_$id")
            for (day in 0..MAX_CAMP_DAYS) {
                consider("camp_schedule_${id}_day_$day")
                consider("camp_schedule_photo_${id}_day_$day")
                consider("camp_schedule_reminder_ids_${id}_day_$day")
            }
        }
        storeIndex(recovered)
        remove(legacy)
        remove("$legacy.tmp")
        return recovered
    }

    private val knownKeys = listOf(
        OfflineKeys.PAYMENTS, OfflineKeys.CAL_CAMPS_ALL, OfflineKeys.ANN_STICKY, OfflineKeys.ANN_NONSTICKY,
        OfflineKeys.PEOPLE, OfflineKeys.CLUB, OfflineKeys.CLUB_COHORTS, OfflineKeys.CLUB_BASIC,
        OfflineKeys.COMPETITIONS, OfflineKeys.COMPETITIONS_PAST, OfflineKeys.CDATA_FEDERATIONS,
        OfflineKeys.META_LAST_SYNC, OfflineKeys.META_SCHEMA_VERSION, OfflineKeys.DISMISSED_CANCELLED,
        "personal_events_v1", "achievements_earned_badges", "achievements_context", "achievements_seen_diploma_ids",
    )

    override suspend fun save(key: String, json: String) = saveAll(mapOf(key to json))

    /** The index is written before the blobs: after a crash it may list a missing file, but no file escapes a delete. */
    override suspend fun saveAll(entries: Map<String, String>) {
        if (entries.isEmpty()) return
        withContext(Dispatchers.Default) {
            val hashed = entries.map { (key, json) -> Triple(sha256Hex(key), key, json) }
            mutex.withLock {
                val current = openIndex()
                if (hashed.any { (hash, key, _) -> current[hash] != key }) {
                    storeIndex(current.toMutableMap().apply { hashed.forEach { (hash, key, _) -> put(hash, key) } })
                }
                var failure: Exception? = null
                hashed.forEach { (hash, key, json) ->
                    try {
                        write(pathOf(hash), json)
                        setBackupExclusion(pathOf(hash), key)
                    } catch (e: Exception) { failure = e }
                }
                failure?.let {
                    Logger.e(TAG, "save failed", it)
                    throw it
                }
            }
        }
    }

    override suspend fun load(key: String): String? = withContext(Dispatchers.Default) {
        val hash = sha256Hex(key)
        try {
            // Also makes sure recovery has run before anything is read.
            val indexed = mutex.withLock { openIndex().containsKey(hash) }
            val content = read(pathOf(hash)) ?: return@withContext null
            if (!indexed) mutex.withLock {
                if (fm.fileExistsAtPath(pathOf(hash))) {
                    storeIndex(openIndex().toMutableMap().apply { put(hash, key) })
                    setBackupExclusion(pathOf(hash), key)
                }
            }
            content
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(TAG, "load failed", e)
            null
        }
    }

    override suspend fun deleteByPrefix(prefix: String) {
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (prefix.isEmpty()) {
                    // Logout: remove every file, indexed or not, even when the index can't be read.
                    val failed = fileNames(offlineDir).count { !remove(pathOf(it)) }
                    index = null
                    check(failed == 0) { "offline delete failed for $failed files" }
                    storeIndex(mutableMapOf())
                } else {
                    val current = openIndex()
                    val removed = current.filterValues { it.startsWith(prefix) }.keys.filterTo(HashSet()) { remove(pathOf(it)) }
                    storeIndex(current.filterKeys { it !in removed }.toMutableMap())
                }
            }
        }
    }

    override suspend fun allKeys(): Set<String> = withContext(Dispatchers.Default) {
        try {
            mutex.withLock { openIndex().values.toSet() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(TAG, "allKeys failed", e)
            emptySet()
        }
    }
}
