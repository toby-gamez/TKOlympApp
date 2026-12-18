package com.tkolymp.shared.storage

import android.content.Context
import com.tkolymp.shared.Logger
import eu.anifantakis.lib.ksafe.KSafe
import eu.anifantakis.lib.ksafe.KSafeMemoryPolicy
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class OfflineDataStorageAndroid(context: Context) : OfflineDataStorage {
    companion object {
        private const val TAG = "OfflineDataStorage"
        private const val INDEX_KEY = "__offline_index__"
        private const val LEGACY_PURGE_DONE_KEY = "__legacy_purge_done__"
        private const val SHARDS = 16
        private val legacyHashFileName = Regex("^[0-9a-f]{64}$")
        private val mutexes = ConcurrentHashMap<String, Mutex>()
        // Guards the index (readIndex/writeIndex) plus, together with the per-hash mutex,
        // keeps save/deleteByPrefix mutually exclusive the same way the previous file-based
        // implementation's dirMutex did.
        private val dirMutex = Mutex()

        private fun mutexFor(hash: String): Mutex = mutexes.computeIfAbsent(hash) { Mutex() }
    }

    // A DataStore preferences file is parsed and rewritten whole on every put, so one file holding
    // every blob (10+ MB after a few syncs) ran the heap out of memory. Blobs are spread over
    // SHARDS small files by hash, opened lazily, and the key index lives in a file of its own.
    // ENCRYPTED keeps only ciphertext in RAM; the default would also keep every decrypted blob read.
    private val indexStore = KSafe(context, fileName = "offlineindex", memoryPolicy = KSafeMemoryPolicy.ENCRYPTED)
    private val shards = Array(SHARDS) { i -> lazy { KSafe(context, fileName = "offlineshard$i", memoryPolicy = KSafeMemoryPolicy.ENCRYPTED) } }

    private fun shardFor(hash: String): KSafe = shards[hash.substring(0, 2).toInt(16) % SHARDS].value

    init {
        // The single-file store this replaced is unreadable for the new layout and was the memory
        // problem itself: remove it (and its temp file) without ever loading it. The next sync refills.
        dropSingleFileStore(context)
        // Only sweep for legacy plaintext residue once per install, not on every cold start,
        // so this can't keep deleting an unrelated feature's same-shaped filesDir entries.
        if (!indexStore.getDirect(LEGACY_PURGE_DONE_KEY, false)) {
            purgeLegacyPlaintextFiles(context)
            indexStore.putDirect(LEGACY_PURGE_DONE_KEY, true)
        }
    }

    private fun dropSingleFileStore(context: Context) {
        try {
            val dir = java.io.File(context.filesDir, "datastore")
            listOf("", ".tmp").forEach { suffix ->
                java.io.File(dir, "eu_anifantakis_ksafe_datastore_offlinestore.preferences_pb$suffix").takeIf { it.exists() }?.delete()
            }
        } catch (e: Exception) {
            Logger.w(TAG, "dropSingleFileStore failed", e)
        }
    }

    // The previous implementation stored blobs as plaintext files named by sha256(key), plus a
    // plaintext offline_index.tsv. Both leaked cached member/payment data on disk. This removes
    // that residue so it doesn't sit there unencrypted forever after the switch to ksafe below.
    private fun purgeLegacyPlaintextFiles(context: Context) {
        try {
            context.filesDir.listFiles()?.forEach { f ->
                if (f.isFile && (legacyHashFileName.matches(f.name) ||
                        f.name == "offline_index.tsv" || f.name == "offline_index.tsv.tmp")
                ) {
                    f.delete()
                }
            }
        } catch (e: Exception) {
            Logger.w(TAG, "purgeLegacyPlaintextFiles failed", e)
        }
    }

    private fun sha256Hex(s: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(s.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private suspend fun readIndex(): MutableMap<String, String> {
        val raw = indexStore.get(INDEX_KEY, "")
        if (raw.isEmpty()) return mutableMapOf()
        return try {
            Json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw).toMutableMap()
        } catch (e: Exception) {
            Logger.w(TAG, "readIndex failed", e)
            mutableMapOf()
        }
    }

    private suspend fun writeIndex(map: Map<String, String>) {
        try {
            indexStore.put(INDEX_KEY, Json.encodeToString(MapSerializer(String.serializer(), String.serializer()), map))
        } catch (e: Exception) {
            Logger.w(TAG, "writeIndex failed", e)
        }
    }

    override suspend fun save(key: String, json: String) {
        val hash = sha256Hex(key)
        val m = mutexFor(hash)
        dirMutex.withLock {
            m.withLock {
                try {
                    shardFor(hash).put(hash, json)
                } catch (e: Exception) {
                    Logger.e(TAG, "save failed for key=$key", e)
                    throw e
                }
                val idx = readIndex()
                idx[hash] = key
                writeIndex(idx)
            }
        }
    }

    // save() rewrites the whole index and awaits a full persist per entry, all under one global lock, so
    // saving hundreds of event details was quadratic. Here blobs go to ksafe's in-memory cache (persisted
    // in coalesced background batches) and the index is read and written once.
    override suspend fun saveAll(entries: Map<String, String>) {
        if (entries.isEmpty()) return
        val hashed = entries.map { (key, json) -> Triple(key, sha256Hex(key), json) }
        dirMutex.withLock {
            hashed.forEach { (_, hash, json) -> shardFor(hash).putDirect(hash, json) }
            val idx = readIndex()
            hashed.forEach { (key, hash, _) -> idx[hash] = key }
            writeIndex(idx)
        }
    }

    override suspend fun load(key: String): String? {
        val hash = sha256Hex(key)
        val m = mutexFor(hash)
        return m.withLock {
            try {
                // Check the index rather than an empty-string sentinel, so a legitimately
                // stored empty value isn't indistinguishable from a missing key.
                if (!readIndex().containsKey(hash)) return@withLock null
                shardFor(hash).get(hash, "")
            } catch (e: Exception) {
                Logger.w(TAG, "load failed for key=$key", e)
                null
            }
        }
    }

    override suspend fun deleteByPrefix(prefix: String) {
        dirMutex.withLock {
            try {
                val idx = readIndex()
                val toRemove = idx.filterValues { it.startsWith(prefix) }.keys.toList()
                toRemove.forEach { hash ->
                    val m = mutexFor(hash)
                    try {
                        m.withLock {
                            try {
                                shardFor(hash).delete(hash)
                            } catch (e: Exception) {
                                Logger.w(TAG, "deleteByPrefix failed for hash=$hash", e)
                            }
                            idx.remove(hash)
                        }
                    } catch (e: Exception) {
                        Logger.w(TAG, "deleteByPrefix lock failed for $hash", e)
                    }
                }
                writeIndex(idx)
            } catch (e: Exception) {
                Logger.w(TAG, "deleteByPrefix failed", e)
            }
        }
    }

    override suspend fun deleteKeys(keys: Collection<String>) {
        if (keys.isEmpty()) return
        dirMutex.withLock {
            try {
                val idx = readIndex()
                keys.forEach { key ->
                    val hash = sha256Hex(key)
                    if (idx.remove(hash) != null) {
                        try { mutexFor(hash).withLock { shardFor(hash).delete(hash) } } catch (e: Exception) { Logger.w(TAG, "deleteKeys failed for $key", e) }
                    }
                }
                writeIndex(idx)
            } catch (e: Exception) {
                Logger.w(TAG, "deleteKeys failed", e)
            }
        }
    }

    override suspend fun allKeys(): Set<String> {
        return try {
            readIndex().values.toSet()
        } catch (e: Exception) {
            Logger.w(TAG, "allKeys failed", e)
            emptySet()
        }
    }
}
