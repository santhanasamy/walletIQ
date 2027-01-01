package com.sparkwave.walletatease.core.sync.fake

import com.sparkwave.walletatease.core.sync.*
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
    /** Pulls throw [com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException], as a rules denial does. */
    var pullPermissionDenied = false
    /** Pulls of a ledger it matches throw PermissionDeniedException (evaluated on every pull). */
    var denyPull: (String) -> Boolean = { false }
    /** Pushes throw [com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException], as for a removed member. */
    var pushPermissionDenied = false
    /** The membership query throws instead of answering. */
    var ledgersShouldFail = false

    /** If any record in a push call matches, throw PermissionDeniedException and store nothing (all-or-nothing). */
    var denyRecord: (SyncRecord) -> Boolean = { false }
    /** If any record in a push call matches, throw InvalidArgumentException and store nothing (all-or-nothing). */
    var invalidRecord: (SyncRecord) -> Boolean = { false }
    /** If it matches the whole call, throw PermissionDeniedException and store nothing (rules that read the post-batch state). */
    var denyCall: (List<SyncRecord>) -> Boolean = { false }
    /** When >= 0, every push call after that many successful calls throws NetworkUnavailableException. */
    var networkFailAfterPushes: Int = -1

    private val _pushCalls = mutableListOf<List<SyncRecord>>()
    /** Every call's records, in order (recorded even for calls that throw). */
    val pushCalls: List<List<SyncRecord>> get() = _pushCalls

    private var successfulPushCount = 0

    override suspend fun push(ledgerId: String, records: List<SyncRecord>): PushResult {
        // Record the call even if it throws
        _pushCalls.add(records)

        // Existing flags take precedence (backward compatibility)
        if (pushShouldFail) {
            return PushResult.Failure("Fake push failure")
        }
        if (pushPermissionDenied) {
            throw com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException("Permission denied: fake push")
        }

        // New checks run before storing anything (all-or-nothing)
        if (records.any { denyRecord(it) } || denyCall(records)) {
            throw com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException("Permission denied: fake record check")
        }
        if (records.any { invalidRecord(it) }) {
            throw com.sparkwave.walletatease.core.sync.firestore.InvalidArgumentException("Invalid argument: fake record check")
        }
        if (networkFailAfterPushes >= 0 && successfulPushCount >= networkFailAfterPushes) {
            throw com.sparkwave.walletatease.core.sync.firestore.NetworkUnavailableException("Network unavailable after $networkFailAfterPushes pushes")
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

        // Count this as a successful push for networkFailAfterPushes
        successfulPushCount++

        return PushResult.Success(records.size)
    }

    override suspend fun pull(ledgerId: String, collection: String, since: SyncCursor?): PullPage {
        if (pullShouldFail) {
            throw Exception("Fake pull failure")
        }
        if (pullPermissionDenied || denyPull(ledgerId)) {
            throw com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException("Access denied to ledger $ledgerId")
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
            throw com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException("Fake membership query failure")
        }
        return ledgersMap.values.toList()
    }

    // Test helpers

    fun addLedger(ledger: RemoteLedger) {
        ledgersMap[ledger.id] = ledger
    }

    /** Drops a ledger from the membership answer, as when the user is removed from it. */
    fun removeLedger(ledgerId: String) {
        ledgersMap.remove(ledgerId)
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
        _pushCalls.clear()
        successfulPushCount = 0
    }
}
