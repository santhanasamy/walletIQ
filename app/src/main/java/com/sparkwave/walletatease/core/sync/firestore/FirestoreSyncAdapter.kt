package com.sparkwave.walletatease.core.sync.firestore

import com.sparkwave.walletatease.core.sync.*
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import com.google.firebase.firestore.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firestore implementation of SyncAdapter.
 * The only place in the codebase that imports com.google.firebase.firestore.
 */
@Singleton
internal class FirestoreSyncAdapter @Inject constructor(
    private val auth: GoogleAuthenticator
) : SyncAdapter {
    override val name = "firestore"

    private val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance().also { db ->
            val settings = FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(false)  // Room is the cache, turn off Firestore's cache
                .build()
            db.firestoreSettings = settings
        }
    }

    override suspend fun push(ledgerId: String, records: List<SyncRecord>): PushResult {
        val uid = auth.currentUid() ?: return PushResult.Failure("Not signed in")

        if (records.isEmpty()) {
            return PushResult.Success(0)
        }

        return try {
            // Split into batches of 500 (Firestore limit)
            val batches = records.chunked(500)
            var totalPushed = 0

            for (batch in batches) {
                val writeBatch = firestore.batch()

                for (record in batch) {
                    // Finding 2: Ledger record goes to top-level ledgers/{L}, not ledgers/{L}/ledgers/{L}
                    val docRef = if (record.collection == "ledgers") {
                        firestore.collection("ledgers").document(record.id)
                    } else {
                        firestore
                            .collection("ledgers")
                            .document(ledgerId)
                            .collection(record.collection)
                            .document(record.id)
                    }

                    // Finding 1: Convert JsonElement to Firestore native types
                    val data = JsonConverter.mapToFirestore(record.payload).toMutableMap<String, Any?>().apply {
                        put("updatedAt", record.updatedAt)
                        // Finding 3: Stamp updatedBy with current uid (in case LedgerStore missed it)
                        put("updatedBy", uid)
                        put("deleted", record.deleted)
                        // Finding 3: Stamp serverUpdatedAt
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                        put("schema", 12)
                    }

                    if (record.collection == "ledgers") {
                        // Membership (memberUids / roles) is owned by the collaboration flow, not by
                        // sync: merge so a ledger push never wipes the member list. A personal ledger
                        // has exactly one member, its owner, which the create rule requires.
                        if (data["type"] == "PERSONAL") {
                            data["memberUids"] = listOf(uid)
                            data["roles"] = mapOf(uid to "OWNER")
                        }
                        writeBatch.set(docRef, data, SetOptions.merge())
                    } else if (record.collection == "members") {
                        // Member rows: merge so owner edits (renameMember) don't drop existing fields
                        // like id and createdAt that the invite flow sets but LedgerStore doesn't track.
                        // Apply MemberPushFields to trim non-editable fields when pushing another member's row.
                        val trimmedData = MemberPushFields.forPush(data, uid)
                        writeBatch.set(docRef, trimmedData, SetOptions.merge())
                    } else {
                        writeBatch.set(docRef, data)
                    }
                }

                writeBatch.commit().await()
                totalPushed += batch.size
            }

            PushResult.Success(totalPushed)
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                throw PermissionDeniedException("Permission denied: ${e.message}")
            } else if (e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                throw SessionExpiredException("Session expired: ${e.message}")
            } else if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                throw NetworkUnavailableException("Network unavailable: ${e.message}")
            } else if (e.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT) {
                throw InvalidArgumentException("Invalid argument: ${e.message}")
            } else {
                PushResult.Failure(e.message ?: "Push failed")
            }
        } catch (e: Exception) {
            PushResult.Failure(e.message ?: "Push failed")
        }
    }

    override suspend fun pull(ledgerId: String, collection: String, since: SyncCursor?): PullPage {
        try {
            // Page through everything changed since the cursor. Paging uses the last
            // DocumentSnapshot (serverUpdatedAt, docId), so equal timestamps never stall or skip.
            // The ledger itself is the top-level ledgers/{L} document, not a subcollection.
            if (collection == "ledgers") return pullLedgerDocument(ledgerId, since)

            val base = firestore
                .collection("ledgers")
                .document(ledgerId)
                .collection(collection)
                .let { ref ->
                    if (since != null) {
                        val seconds = Math.floorDiv(since.timestampMs, 1000L)
                        val nanos = (Math.floorMod(since.timestampMs, 1000L) * 1_000_000L).toInt()
                        ref.whereGreaterThanOrEqualTo("serverUpdatedAt", com.google.firebase.Timestamp(seconds, nanos))
                    } else ref
                }
                .orderBy("serverUpdatedAt")
                .orderBy(com.google.firebase.firestore.FieldPath.documentId())

            val documents = mutableListOf<com.google.firebase.firestore.DocumentSnapshot>()
            var last: com.google.firebase.firestore.DocumentSnapshot? = null
            while (true) {
                val pageQuery = (last?.let { base.startAfter(it) } ?: base).limit(PAGE_SIZE)
                val page = pageQuery.get().await()
                documents += page.documents
                if (page.size() < PAGE_SIZE) break
                last = page.documents.last()
            }
            return toPullPage(documents, ledgerId, collection)
        } catch (e: FirebaseFirestoreException) {
            throw mapError(e, ledgerId)
        }
    }

    private suspend fun pullLedgerDocument(ledgerId: String, since: SyncCursor?): PullPage = try {
        val doc = firestore.collection("ledgers").document(ledgerId).get().await()
        val changedAt = doc.getTimestamp("serverUpdatedAt")?.toDate()?.time
        val changed = doc.exists() && (since == null || changedAt == null || changedAt >= since.timestampMs)
        toPullPage(if (changed) listOf(doc) else emptyList(), ledgerId, "ledgers")
    } catch (e: FirebaseFirestoreException) {
        throw mapError(e, ledgerId)
    }

    private fun mapError(e: FirebaseFirestoreException, ledgerId: String): Exception = when (e.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> PermissionDeniedException("Access denied to ledger $ledgerId")
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> SessionExpiredException("Session expired")
        FirebaseFirestoreException.Code.UNAVAILABLE -> NetworkUnavailableException("Network unavailable")
        else -> e
    }

    private fun toPullPage(
        documents: List<DocumentSnapshot>,
        ledgerId: String,
        collection: String
    ): PullPage {
            val snapshot = object { val documents = documents }
            val records = snapshot.documents.mapNotNull { doc ->
                try {
                    val data = doc.data ?: return@mapNotNull null

                    val updatedAt = data["updatedAt"] as? Long ?: 0
                    val updatedBy = data["updatedBy"] as? String ?: ""
                    val deleted = data["deleted"] as? Boolean ?: false

                    // Remove sync metadata before creating payload
                    val payload = data.toMutableMap().apply {
                        remove("updatedAt")
                        remove("updatedBy")
                        remove("deleted")
                        remove("serverUpdatedAt")
                        remove("schema")
                    }

                    // Finding 1: Convert Firestore native types to JsonElement
                    SyncRecord(
                        collection = collection,
                        ledgerId = ledgerId,
                        id = doc.id,
                        updatedAt = updatedAt,
                        updatedBy = updatedBy,
                        deleted = deleted,
                        payload = JsonConverter.mapFromFirestore(payload)
                    )
                } catch (e: Exception) {
                    null
                }
            }

            // Cursor = newest serverUpdatedAt seen (documents are ordered by it).
            val newCursor = snapshot.documents.lastOrNull()?.let { lastDoc ->
                val serverTimestamp = lastDoc.getTimestamp("serverUpdatedAt")
                serverTimestamp?.let {
                    SyncCursor(
                        timestampMs = it.toDate().time,
                        ledgerId = ledgerId,
                        collection = collection,
                    )
                }
            }

            return PullPage(records, newCursor)
    }

    override fun observe(ledgerId: String): Flow<List<SyncRecord>> = callbackFlow {
        val uid = auth.currentUid()
        if (uid == null) {
            close()
            return@callbackFlow
        }

        // The ledger document is top-level and picked up by pull(); it has no subcollection to watch.
        val collections = listOf("entries", "categories", "recurring", "budgets", "members", "settlements")
        val listeners = mutableListOf<ListenerRegistration>()

        for (collection in collections) {
            val listener = firestore
                .collection("ledgers")
                .document(ledgerId)
                .collection(collection)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }

                    // Filter: skip from-cache events AND per-document pending writes
                    if (snapshot != null && !snapshot.metadata.isFromCache) {
                        val records = snapshot.documentChanges
                            .filter { it.type != DocumentChange.Type.REMOVED }
                            .filter { !it.document.metadata.hasPendingWrites() }
                            .mapNotNull { change ->
                                try {
                                    val doc = change.document
                                    val data = doc.data

                                    val updatedAt = data["updatedAt"] as? Long ?: 0
                                    val updatedBy = data["updatedBy"] as? String ?: ""
                                    val deleted = data["deleted"] as? Boolean ?: false

                                    val payload = data.toMutableMap().apply {
                                        remove("updatedAt")
                                        remove("updatedBy")
                                        remove("deleted")
                                        remove("serverUpdatedAt")
                                        remove("schema")
                                    }

                                    // Finding 1: Convert Firestore native types to JsonElement
                                    SyncRecord(
                                        collection = collection,
                                        ledgerId = ledgerId,
                                        id = doc.id,
                                        updatedAt = updatedAt,
                                        updatedBy = updatedBy,
                                        deleted = deleted,
                                        payload = JsonConverter.mapFromFirestore(payload)
                                    )
                                } catch (e: Exception) {
                                    null
                                }
                            }

                        if (records.isNotEmpty()) {
                            trySend(records)
                        }
                    }
                }
            listeners.add(listener)
        }

        awaitClose {
            listeners.forEach { it.remove() }
        }
    }

    /** Throws when the query fails; an empty list always means "a member of nothing". */
    override suspend fun ledgersForCurrentUser(): List<RemoteLedger> {
        val uid = auth.currentUid() ?: throw SessionExpiredException("Not signed in")

        return try {
            val snapshot = firestore
                .collection("ledgers")
                .whereArrayContains("memberUids", uid)
                // Membership decides whether a ledger is deleted locally: never answer from cache.
                .get(Source.SERVER)
                .await()
            if (snapshot.metadata.isFromCache) throw NetworkUnavailableException("Membership answered from cache")

            snapshot.documents.mapNotNull { doc ->
                try {
                    val data = doc.data ?: return@mapNotNull null
                    RemoteLedger(
                        id = doc.id,
                        type = data["type"] as? String ?: "PERSONAL",
                        name = data["name"] as? String ?: "",
                        emoji = data["emoji"] as? String ?: "🏠",
                        ownerUid = data["ownerUid"] as? String ?: "",
                        memberUids = (data["memberUids"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    )
                } catch (e: Exception) {
                    null
                }
            }
        } catch (e: FirebaseFirestoreException) {
            throw mapError(e, "membership")
        }
    }

    private companion object {
        const val PAGE_SIZE = 100L
    }
}

/** The backend refused access to a ledger (rules / membership). */
internal class PermissionDeniedException(message: String) : Exception(message)

/** The signed-in session is no longer valid; the user must sign in again. */
internal class SessionExpiredException(message: String) : Exception(message)

/** The backend could not be reached. */
internal class NetworkUnavailableException(message: String) : Exception(message)

/** The write was rejected due to invalid data or constraint violation. */
internal class InvalidArgumentException(message: String) : Exception(message)
