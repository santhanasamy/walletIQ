package com.sparkwave.walletatease.core.sync.firestore

import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.domain.collab.CollaborationService
import com.sparkwave.walletatease.core.domain.collab.Invite
import com.sparkwave.walletatease.core.domain.collab.InviteStatus
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phase 5: Firestore implementation of CollaborationService.
 * Only place importing com.google.firebase.firestore.
 */
@Singleton
internal class FirestoreCollaborationService @Inject constructor(
    private val auth: GoogleAuthenticator,
    private val database: ExpenseDatabase,
    private val settings: com.sparkwave.walletatease.core.data.SettingsRepository,
    private val ledgerStore: com.sparkwave.walletatease.core.data.database.LedgerStore,
    // Lazy: SyncController is only needed after an edit, and this keeps the graph acyclic.
    private val syncController: dagger.Lazy<com.sparkwave.walletatease.core.sync.SyncController>
) : CollaborationService {

        private val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance().also { db ->
            val settings = FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(false)  // Room is the cache
                .build()
            db.firestoreSettings = settings
        }
    }

    override suspend fun createLedger(
        type: LedgerType,
        name: String,
        emoji: String,
        color: String,
        startDate: String?,
        endDate: String?,
        currency: String?
    ): Result<String> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))
        val email = auth.currentEmail ?: ""
        val displayName = auth.currentProfile()?.name ?: email

        if (type == LedgerType.PERSONAL) {
            return Result.failure(Exception("Cannot create PERSONAL ledger via collaboration service"))
        }

        val ledgerId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val ledgerDoc = hashMapOf(
            "id" to ledgerId,
            "type" to type.name,
            "name" to name,
            "emoji" to emoji,
            "color" to color,
            "ownerUid" to uid,
            "memberUids" to listOf(uid),
            "roles" to mapOf(uid to MemberRole.OWNER.name),
            "currency" to (currency ?: settings.state.value.currency),
            "updatedAt" to now,
            "updatedBy" to uid,
            "serverUpdatedAt" to FieldValue.serverTimestamp(),
            "deleted" to false,
            "schema" to 12
        )

        // Add trip-specific fields
        if (type == LedgerType.TRIP) {
            startDate?.let { ledgerDoc["startDate"] = it }
            endDate?.let { ledgerDoc["endDate"] = it }
        }

        // Create member row for owner
        val memberId = UUID.randomUUID().toString()
        val memberDoc = hashMapOf(
            "id" to memberId,
            "uid" to uid,
            "emailLower" to email.lowercase(),
            "displayName" to displayName,
            "role" to MemberRole.OWNER.name,
            "status" to "ACTIVE",
            "updatedAt" to now,
            "updatedBy" to uid,
            "serverUpdatedAt" to FieldValue.serverTimestamp(),
            "deleted" to false,
            "schema" to 12
        )

        return try {
            val batch = firestore.batch()
            batch.set(firestore.collection("ledgers").document(ledgerId), ledgerDoc)
            batch.set(
                firestore.collection("ledgers").document(ledgerId)
                    .collection("members").document(memberId),
                memberDoc
            )
            batch.commit().await()

            // Also create locally
            val db = database.openHelper.writableDatabase
            database.runInTransaction {
                // Finding 12: Use passed currency parameter, not shadowed settings.state
                val ledgerCurrency = currency ?: settings.state.value.currency
                // Finding 12: Use passed startDate and endDate, not NULL
                db.execSQL(
                    """INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency,
                       created_at, updated_at, updated_by, dirty, local_rev, deleted, archived,
                       default_category_id, start_date, end_date)
                       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, 0, NULL, ?, ?)""",
                    arrayOf(ledgerId, type.name, name, emoji, color, uid, ledgerCurrency, now, now, uid, startDate, endDate)
                )

                db.execSQL(
                    """INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name,
                       role, status, created_at, updated_at, updated_by, dirty, local_rev, deleted)
                       VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?, 0, 0, 0)""",
                    arrayOf(
                        ledgerId, memberId, uid,
                        email.lowercase(),
                        displayName,
                        MemberRole.OWNER.name,
                        now, now, uid
                    )
                )

                // Coordinator request: Call ensureLedgerSeeded to create ledger row and built-in categories
                ledgerStore.ensureLedgerSeeded(ledgerId, type.name, name, uid)
            }

            Result.success(ledgerId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun invite(ledgerId: String, email: String, role: MemberRole, displayName: String): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))
        val currentEmail = auth.currentEmail ?: ""
        val inviterName = auth.currentProfile()?.name ?: currentEmail
        val emailLower = email.trim().lowercase()
        val memberName = com.sparkwave.walletatease.core.domain.collab.memberDisplayName(displayName, emailLower)

        if (emailLower.isEmpty()) {
            return Result.failure(Exception("Email cannot be empty"))
        }

        // Check ownership
        val ledgerSnap = try {
            firestore.collection("ledgers").document(ledgerId).get().await()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val ownerUid = ledgerSnap.getString("ownerUid")
        if (ownerUid != uid) {
            return Result.failure(Exception("Only the owner can invite members"))
        }

        val ledgerType = ledgerSnap.getString("type") ?: "SHARED"
        if (ledgerType == "PERSONAL") {
            return Result.failure(Exception("Cannot invite to a PERSONAL ledger"))
        }

        val inviteId = "${ledgerId}_${emailLower}"
        val memberId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val inviteDoc = hashMapOf(
            "id" to inviteId,
            "ledgerId" to ledgerId,
            "ledgerName" to ledgerSnap.getString("name"),
            "ledgerEmoji" to ledgerSnap.getString("emoji"),
            "emailLower" to emailLower,
            "role" to role.name,
            "status" to "PENDING",
            "invitedBy" to uid,
            "inviterName" to inviterName,
            "memberId" to memberId,
            "memberName" to memberName,
            "createdAt" to now
        )

        // Create INVITED member row
        val memberDoc = hashMapOf(
            "id" to memberId,
            "uid" to "",  // Filled in when invite is accepted
            "emailLower" to emailLower,
            "displayName" to memberName,
            "role" to role.name,
            "status" to "INVITED",
            "createdAt" to now,
            "updatedAt" to now,
            "updatedBy" to uid,
            "serverUpdatedAt" to FieldValue.serverTimestamp(),
            "deleted" to false,
            "schema" to 12
        )

        return try {
            val batch = firestore.batch()
            batch.set(firestore.collection("invites").document(inviteId), inviteDoc)
            batch.set(
                firestore.collection("ledgers").document(ledgerId)
                    .collection("members").document(memberId),
                memberDoc
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun pendingInvites(): Flow<List<Invite>> = callbackFlow {
        val email = auth.currentEmail
        // The invites rule requires a verified email; an unverified query is always denied.
        if (email == null || !auth.isEmailVerified) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val emailLower = email.lowercase()

        val listener = firestore.collection("invites")
            .whereEqualTo("emailLower", emailLower)
            .whereEqualTo("status", "PENDING")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        // The rules refused this account (for example a stale unverified token):
                        // there is nothing to list, and retrying won't change that until it refreshes.
                        trySend(emptyList())
                        close()
                    } else {
                        close(error)  // transient: the collector retries with backoff
                    }
                    return@addSnapshotListener
                }

                val invites = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        Invite(
                            id = doc.id,
                            ledgerId = doc.getString("ledgerId") ?: return@mapNotNull null,
                            ledgerName = doc.getString("ledgerName") ?: "",
                            ledgerEmoji = doc.getString("ledgerEmoji") ?: "📁",
                            inviterName = doc.getString("inviterName") ?: "",
                            emailLower = doc.getString("emailLower") ?: "",
                            role = MemberRole.valueOf(doc.getString("role") ?: "EDITOR"),
                            status = InviteStatus.valueOf(doc.getString("status") ?: "PENDING"),
                            memberId = doc.getString("memberId") ?: return@mapNotNull null,
                            memberName = doc.getString("memberName") ?: ""
                        )
                    } catch (e: Exception) {
                        null
                    }
                } ?: emptyList()

                trySend(invites)
            }

        awaitClose { listener.remove() }
    }

    override suspend fun accept(invite: Invite): Result<Unit> {
        val uid = auth.currentUid()
        if (uid == null || !auth.isEmailVerified) {
            return Result.failure(Exception("Email must be verified to accept invites"))
        }

        val email = auth.currentEmail ?: ""
        // Keep the name the owner chose; otherwise the invitee's own name, then the email prefix.
        val displayName = invite.memberName.ifBlank {
            auth.currentProfile()?.name?.takeIf { it.isNotBlank() } ?: com.sparkwave.walletatease.core.domain.collab.memberDisplayName("", email)
        }
        val now = System.currentTimeMillis()

        return try {
            val batch = firestore.batch()

            // Update ledger: add self to memberUids and roles
            val ledgerRef = firestore.collection("ledgers").document(invite.ledgerId)
            batch.update(
                ledgerRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "roles.$uid" to invite.role.name,
                    "updatedAt" to now,
                    "updatedBy" to uid,
                    "serverUpdatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Update member row: fill in uid, displayName, set ACTIVE
            val memberRef = ledgerRef.collection("members").document(invite.memberId)
            batch.set(
                memberRef,
                mapOf(
                    "uid" to uid,
                    "displayName" to displayName,
                    "status" to "ACTIVE",
                    "updatedAt" to now,
                    "updatedBy" to uid,
                    "serverUpdatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )

            // Update invite status
            val inviteRef = firestore.collection("invites").document(invite.id)
            batch.update(inviteRef, "status", "ACCEPTED")

            batch.commit().await()

            // Finding 1: Call ensureLedgerSeeded with dirty=0, updatedAt=0 for joined ledgers
            // so the invitee doesn't try to push the ledger doc (only the owner may update it)
            val ledgerSnap = firestore.collection("ledgers").document(invite.ledgerId).get().await()
            val ledgerType = ledgerSnap.getString("type") ?: "SHARED"
            val ledgerName = ledgerSnap.getString("name") ?: ""
            val ownerUid = ledgerSnap.getString("ownerUid") ?: ""
            ledgerStore.ensureLedgerSeeded(
                ledgerId = invite.ledgerId,
                type = ledgerType,
                name = ledgerName,
                ownerUid = ownerUid,
                dirty = 0,
                updatedAt = 0
            )

            startSyncAfterJoin()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Pulls the joined ledger right away. Turns sync on first when it is off (the same call the
     * Settings toggle makes), since a shared ledger is useless without it. The join already
     * succeeded, so a failure here is logged, never reported as a failed accept.
     */
    private suspend fun startSyncAfterJoin() {
        try {
            val controller = syncController.get()
            if (!controller.isEnabled) {
                controller.enable().onFailure { android.util.Log.w("WalletAtEase", "Could not enable sync after joining", it) }
            }
            controller.scheduleExpeditedSync()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("WalletAtEase", "Could not start sync after joining", e)
        }
    }

    override suspend fun decline(invite: Invite): Result<Unit> {
        auth.currentUid() ?: return Result.failure(Exception("Not signed in"))

        return try {
            firestore.collection("invites").document(invite.id)
                .update("status", "DECLINED")
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun removeMember(ledgerId: String, memberId: String): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))

        // Check ownership
        val ledgerSnap = try {
            firestore.collection("ledgers").document(ledgerId).get().await()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val ownerUid = ledgerSnap.getString("ownerUid")
        if (ownerUid != uid) {
            return Result.failure(Exception("Only the owner can remove members"))
        }

        // Get the member's uid and email
        val memberSnap = try {
            firestore.collection("ledgers").document(ledgerId)
                .collection("members").document(memberId).get().await()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val targetUid = memberSnap.getString("uid") ?: ""
        val emailLower = memberSnap.getString("emailLower") ?: ""
        val now = System.currentTimeMillis()

        return try {
            // For INVITED members with blank uid: set status=REMOVED and delete the invite if it exists
            if (targetUid.isBlank()) {
                // Check if member exists remotely
                val memberExists = memberSnap.exists()

                if (memberExists) {
                    val batch = firestore.batch()

                    // Set member status to REMOVED
                    val memberRef = firestore.collection("ledgers").document(ledgerId)
                        .collection("members").document(memberId)
                    batch.update(
                        memberRef,
                        mapOf(
                            "status" to "REMOVED",
                            "updatedAt" to now,
                            "updatedBy" to uid,
                            "serverUpdatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    // Check if the pending invite exists and delete it
                    if (emailLower.isNotBlank()) {
                        val inviteId = "${ledgerId}_${emailLower}"
                        val inviteSnap = try {
                            firestore.collection("invites").document(inviteId).get().await()
                        } catch (e: Exception) {
                            null
                        }

                        if (inviteSnap?.exists() == true) {
                            val inviteRef = firestore.collection("invites").document(inviteId)
                            batch.delete(inviteRef)
                        }
                    }

                    batch.commit().await()
                }

                // Update local ledger_members row status to REMOVED (dirty=0 since remote is updated or doesn't exist)
                database.openHelper.writableDatabase.execSQL(
                    "UPDATE ledger_members SET status = 'REMOVED', updated_at = ?, updated_by = ?, dirty = 0 WHERE ledger_id = ? AND id = ?",
                    arrayOf(now, uid, ledgerId, memberId)
                )

                Result.success(Unit)
            } else {
                val batch = firestore.batch()
                // For ACTIVE members: update ledger memberUids/roles and set member status to REMOVED
                // Update ledger: remove from memberUids and roles
                val ledgerRef = firestore.collection("ledgers").document(ledgerId)
                batch.update(
                    ledgerRef,
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(targetUid),
                        "roles.$targetUid" to FieldValue.delete(),
                        "updatedAt" to now,
                        "updatedBy" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Set member status to REMOVED
                val memberRef = firestore.collection("ledgers").document(ledgerId)
                    .collection("members").document(memberId)
                batch.update(
                    memberRef,
                    mapOf(
                        "status" to "REMOVED",
                        "updatedAt" to now,
                        "updatedBy" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                )

                batch.commit().await()

                // Update local ledger_members row status to REMOVED (dirty=0 since remote is updated)
                database.openHelper.writableDatabase.execSQL(
                    "UPDATE ledger_members SET status = 'REMOVED', updated_at = ?, updated_by = ?, dirty = 0 WHERE ledger_id = ? AND id = ?",
                    arrayOf(now, uid, ledgerId, memberId)
                )

                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun leave(ledgerId: String): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))

        // Check that user is not the owner
        val ledgerSnap = try {
            firestore.collection("ledgers").document(ledgerId).get().await()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val ownerUid = ledgerSnap.getString("ownerUid")
        if (ownerUid == uid) {
            return Result.failure(Exception("Owner cannot leave. Delete the ledger instead."))
        }

        val now = System.currentTimeMillis()

        return try {
            // Update ledger: remove self from memberUids and roles
            firestore.collection("ledgers").document(ledgerId)
                .update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(uid),
                        "roles.$uid" to FieldValue.delete(),
                        "updatedAt" to now,
                        "updatedBy" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            // Delete local copy
            deleteLocalLedger(database, ledgerId)

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun renameLedger(ledgerId: String, newName: String): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))

        // Check ownership
        val ledgerSnap = try {
            firestore.collection("ledgers").document(ledgerId).get().await()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val ownerUid = ledgerSnap.getString("ownerUid")
        if (ownerUid != uid) {
            return Result.failure(Exception("Only the owner can rename the ledger"))
        }

        val now = System.currentTimeMillis()

        return try {
            firestore.collection("ledgers").document(ledgerId)
                .update(
                    mapOf(
                        "name" to newName,
                        "updatedAt" to now,
                        "updatedBy" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            // Update local copy
            database.openHelper.writableDatabase.execSQL(
                "UPDATE ledgers SET name = ?, updated_at = ?, updated_by = ?, dirty = 1, local_rev = local_rev + 1 WHERE id = ?",
                arrayOf(newName, now, uid, ledgerId)
            )

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun editLedger(ledgerId: String, name: String, emoji: String): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))
        val trimmedName = name.trim()
        val trimmedEmoji = emoji.trim()
        if (trimmedName.isEmpty() || trimmedEmoji.isEmpty()) {
            return Result.failure(Exception("Name and emoji are required"))
        }
        val ownerUid = database.openHelper.readableDatabase
            .query("SELECT owner_uid FROM ledgers WHERE id = ? AND deleted = 0", arrayOf(ledgerId))
            .use { if (it.moveToFirst()) it.getString(0) else null }
            ?: return Result.failure(Exception("Ledger not found"))
        if (ownerUid.isNotBlank() && ownerUid != uid) {
            return Result.failure(Exception("Only the owner can edit the ledger"))
        }
        // Local first: the ledger table adapter pushes the change on the next sync.
        database.openHelper.writableDatabase.execSQL(
            "UPDATE ledgers SET name = ?, emoji = ?, updated_at = ?, updated_by = ?, dirty = 1, local_rev = local_rev + 1 WHERE id = ?",
            arrayOf(trimmedName, trimmedEmoji, System.currentTimeMillis(), uid, ledgerId)
        )
        syncController.get().scheduleExpeditedSync()
        return Result.success(Unit)
    }

    override suspend fun editTrip(
        ledgerId: String,
        name: String,
        emoji: String,
        startDate: String,
        endDate: String,
        currency: String
    ): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))

        // Validate inputs
        val validationError = com.sparkwave.walletatease.core.domain.collab.validateTripEdit(name, emoji, startDate, endDate, currency)
        if (validationError != null) {
            val message = when (validationError) {
                com.sparkwave.walletatease.core.domain.collab.TripEditError.NAME_REQUIRED -> "Name is required"
                com.sparkwave.walletatease.core.domain.collab.TripEditError.INVALID_START_DATE -> "Invalid start date"
                com.sparkwave.walletatease.core.domain.collab.TripEditError.INVALID_END_DATE -> "Invalid end date"
                com.sparkwave.walletatease.core.domain.collab.TripEditError.END_BEFORE_START -> "End date must be on or after start date"
                com.sparkwave.walletatease.core.domain.collab.TripEditError.INVALID_CURRENCY -> "Currency must be exactly 3 uppercase letters"
            }
            return Result.failure(Exception(message))
        }

        val trimmedName = name.trim()
        val trimmedEmoji = emoji.trim()
        val trimmedCurrency = currency.trim().uppercase()

        // Check ownership and type
        val ledgerInfo = database.openHelper.readableDatabase
            .query("SELECT owner_uid, type FROM ledgers WHERE id = ? AND deleted = 0", arrayOf(ledgerId))
            .use {
                if (it.moveToFirst()) it.getString(0) to it.getString(1)
                else null
            } ?: return Result.failure(Exception("Ledger not found"))

        val (ownerUid, type) = ledgerInfo
        if (type != "TRIP") {
            return Result.failure(Exception("Only TRIP ledgers can be edited with editTrip"))
        }
        if (ownerUid.isNotBlank() && ownerUid != uid) {
            return Result.failure(Exception("Only the owner can edit the trip"))
        }

        // Local first: the ledger table adapter pushes the change on the next sync.
        database.openHelper.writableDatabase.execSQL(
            """UPDATE ledgers SET name = ?, emoji = ?, start_date = ?, end_date = ?, currency = ?,
               updated_at = ?, updated_by = ?, dirty = 1, local_rev = local_rev + 1 WHERE id = ?""",
            arrayOf(trimmedName, trimmedEmoji, startDate, endDate, trimmedCurrency, System.currentTimeMillis(), uid, ledgerId)
        )
        syncController.get().scheduleExpeditedSync()
        return Result.success(Unit)
    }

    override suspend fun setArchived(ledgerId: String, archived: Boolean): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))

        // Check ownership and type
        val ledgerInfo = database.openHelper.readableDatabase
            .query("SELECT owner_uid, type FROM ledgers WHERE id = ? AND deleted = 0", arrayOf(ledgerId))
            .use {
                if (it.moveToFirst()) it.getString(0) to it.getString(1)
                else null
            } ?: return Result.failure(Exception("Ledger not found"))

        val (ownerUid, type) = ledgerInfo
        if (ownerUid.isNotBlank() && ownerUid != uid) {
            return Result.failure(Exception("Only the owner can archive the ledger"))
        }
        if (type == "PERSONAL") {
            return Result.failure(Exception("Cannot archive PERSONAL ledger"))
        }

        // Local first: the ledger table adapter pushes the change on the next sync.
        database.openHelper.writableDatabase.execSQL(
            "UPDATE ledgers SET archived = ?, updated_at = ?, updated_by = ?, dirty = 1, local_rev = local_rev + 1 WHERE id = ?",
            arrayOf(if (archived) 1 else 0, System.currentTimeMillis(), uid, ledgerId)
        )
        syncController.get().scheduleExpeditedSync()
        return Result.success(Unit)
    }

    override suspend fun renameMember(ledgerId: String, memberId: String, displayName: String): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))
        val trimmedName = displayName.trim()

        if (trimmedName.isEmpty()) {
            return Result.failure(Exception("Display name is required"))
        }

        // Check if user is the owner or editing their own row
        val memberInfo = database.openHelper.readableDatabase
            .query("SELECT uid FROM ledger_members WHERE ledger_id = ? AND id = ? AND deleted = 0", arrayOf(ledgerId, memberId))
            .use {
                if (it.moveToFirst()) it.getString(0)
                else null
            } ?: return Result.failure(Exception("Member not found"))

        val ownerUid = database.openHelper.readableDatabase
            .query("SELECT owner_uid FROM ledgers WHERE id = ? AND deleted = 0", arrayOf(ledgerId))
            .use { if (it.moveToFirst()) it.getString(0) else null }
            ?: return Result.failure(Exception("Ledger not found"))

        val isOwner = ownerUid.isBlank() || ownerUid == uid
        val isOwnRow = memberInfo == uid

        if (!isOwner && !isOwnRow) {
            return Result.failure(Exception("You can only rename your own member row"))
        }

        // Local first: the member table adapter pushes the change on the next sync.
        database.openHelper.writableDatabase.execSQL(
            "UPDATE ledger_members SET display_name = ?, updated_at = ?, updated_by = ?, dirty = 1, local_rev = local_rev + 1 WHERE ledger_id = ? AND id = ?",
            arrayOf(trimmedName, System.currentTimeMillis(), uid, ledgerId, memberId)
        )
        syncController.get().scheduleExpeditedSync()
        return Result.success(Unit)
    }

    override suspend fun deleteLedger(ledgerId: String): Result<Unit> {
        val uid = auth.currentUid() ?: return Result.failure(Exception("Not signed in"))

        // Ownership and type come from the local copy, so a ledger whose create never reached
        // Firestore (or was already deleted there) can still be removed from this device.
        val local = database.openHelper.readableDatabase
            .query("SELECT type, owner_uid FROM ledgers WHERE id = ?", arrayOf(ledgerId))
            .use { if (it.moveToFirst()) it.getString(0) to it.getString(1) else null }
            ?: return Result.failure(Exception("Ledger not found"))
        if (local.first == "PERSONAL") {
            return Result.failure(Exception("Cannot delete PERSONAL ledger"))
        }
        if (!local.second.isNullOrBlank() && local.second != uid) {
            return Result.failure(Exception("Only the owner can delete the ledger"))
        }

        return try {
            // Delete from Firestore. Missing (or no longer readable) means there is nothing to delete there.
            val ref = firestore.collection("ledgers").document(ledgerId)
            val remote = try {
                ref.get().await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                    e.code == FirebaseFirestoreException.Code.NOT_FOUND) null else throw e
            }
            if (remote != null && remote.exists()) {
                if (remote.getString("ownerUid") != uid) {
                    return Result.failure(Exception("Only the owner can delete the ledger"))
                }
                ref.delete().await()
            }

            // Delete local copy
            deleteLocalLedger(database, ledgerId)

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal companion object {
        /**
         * Deletes the local copy of a ledger in one transaction (leave and delete ledger): every
         * row including entry splits, its sync cursors and its quarantine entries (spec section 5.3).
         */
        fun deleteLocalLedger(database: ExpenseDatabase, ledgerId: String) {
            val db = database.openHelper.writableDatabase
            database.runInTransaction {
                db.execSQL("DELETE FROM entry_splits WHERE entry_id IN (SELECT id FROM entries WHERE ledger_id = ?)", arrayOf(ledgerId))
                db.execSQL("DELETE FROM entries WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM categories WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM recurring WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM budgets WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM settlements WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM ledger_members WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM ledgers WHERE id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM sync_state WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM sync_quarantine WHERE ledger_id = ?", arrayOf(ledgerId))
            }
        }
    }
}
