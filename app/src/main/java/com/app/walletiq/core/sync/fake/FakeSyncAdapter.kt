package com.app.walletiq.core.sync.fake

import com.app.walletiq.core.sync.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory fake sync adapter for testing.
 * Can be shared between two simulated devices to test sync behavior.
 */
@Singleton
internal class FakeSyncAdapter @Inject constructor() : SyncAdapter {
    override val name = "fake"

    // Shared in-memory "server" state
    private val server = ConcurrentHashMap<String, MutableMap<String, SyncRecord>>() // ledgerId -> (collection:id -> record)
    private val serverTimestamps = ConcurrentHashMap<String, Long>() // "ledgerId:collection:id" -> serverUpdatedAt
    private val ledgersMap = ConcurrentHashMap<String, RemoteLedger>()

    private val realtimeFlow = MutableSharedFlow<List<SyncRecord>>()

    var pushShouldFail = false
    var pullShouldFail = false
    /** Pulls throw [com.app.walletiq.core.sync.firestore.PermissionDeniedException], as a rules denial does. */
    var pullPermissionDenied = false
    /** Pushes throw [com.app.walletiq.core.sync.firestore.PermissionDeniedException], as for a removed member. */
    var pushPermissionDenied = false
    /** The membership query throws instead of answering. */
    var ledgersShouldFail = false

    override suspend fun push(ledgerId: String, records: List<SyncRecord>): PushResult {
        if (pushShouldFail) {
            return PushResult.Failure("Fake push failure")
        }
        if (pushPermissionDenied) {
            throw com.app.walletiq.core.sync.firestore.PermissionDeniedException("Permission denied: fake push")
        }

        val ledgerMap = server.getOrPut(ledgerId) { mutableMapOf() }
        for (record in records) {
            val key = "${record.collection}:${record.id}"
            ledgerMap[key] = record

            // Assign server timestamp (simulate server-side timestamp)
            val serverTime = System.currentTimeMillis()
            serverTimestamps["$ledgerId:$key"] = serverTime
        }

        // Emit to realtime listeners
        realtimeFlow.emit(records)

        return PushResult.Success(records.size)
    }

    override suspend fun pull(ledgerId: String, collection: String, since: SyncCursor?): PullPage {
        if (pullShouldFail) {
            throw Exception("Fake pull failure")
        }
        if (pullPermissionDenied) {
            throw com.app.walletiq.core.sync.firestore.PermissionDeniedException("Access denied to ledger $ledgerId")
        }

        val ledgerMap = server[ledgerId] ?: return PullPage(emptyList(), null)
        val sinceMs = since?.timestampMs ?: 0L

        val records = ledgerMap.entries
            .filter { it.key.startsWith("$collection:") }
            .filter {
                val serverTime = serverTimestamps["$ledgerId:${it.key}"] ?: 0L
                serverTime > sinceMs
            }
            .map { it.value }

        // New cursor is the max serverUpdatedAt seen
        val maxServerTime = ledgerMap.entries
            .filter { it.key.startsWith("$collection:") }
            .mapNotNull { serverTimestamps["$ledgerId:${it.key}"] }
            .maxOrNull()

        val newCursor = maxServerTime?.let { SyncCursor(it, ledgerId, collection) }

        return PullPage(records, newCursor)
    }

    override fun observe(ledgerId: String): Flow<List<SyncRecord>> {
        // Filter to only records for this ledger
        return realtimeFlow
    }

    override suspend fun ledgersForCurrentUser(): List<RemoteLedger> {
        if (ledgersShouldFail) {
            throw com.app.walletiq.core.sync.firestore.PermissionDeniedException("Fake membership query failure")
        }
        return ledgersMap.values.toList()
    }

    // Test helpers

    fun addLedger(ledger: RemoteLedger) {
        ledgersMap[ledger.id] = ledger
    }

    fun getRecord(ledgerId: String, collection: String, id: String): SyncRecord? {
        return server[ledgerId]?.get("$collection:$id")
    }

    fun getAllRecords(ledgerId: String): List<SyncRecord> {
        return server[ledgerId]?.values?.toList() ?: emptyList()
    }

    fun clear() {
        server.clear()
        serverTimestamps.clear()
        ledgersMap.clear()
    }
}
