package com.sparkwave.walletatease.feature.settings.connectedaccounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.core.domain.collab.CollaborationService
import com.sparkwave.walletatease.core.domain.collab.Invite
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Phase 5: ViewModel for collaboration/connected accounts features.
 */
@HiltViewModel
internal class CollaborationViewModel @Inject constructor(
    private val collaborationService: CollaborationService,
    private val auth: GoogleAuthenticator
) : ViewModel() {

    /** Who is signed in and whether they may read invites; refreshed by [refreshVerification]. */
    private data class InviteAccess(val uid: String?, val needsVerification: Boolean) {
        val canReadInvites: Boolean get() = uid != null && !needsVerification
    }

    private val access = MutableStateFlow(readAccess())

    private val _needsEmailVerification = MutableStateFlow(access.value.needsVerification)

    /**
     * Signed in with an email that isn't verified yet. Invites can't be read until it is,
     * so Home shows the verify-email prompt instead of invites.
     */
    val needsEmailVerification: StateFlow<Boolean> = _needsEmailVerification.asStateFlow()

    /** Base delay before re-subscribing to invites after a failure; doubles per attempt, capped at a minute. */
    internal var inviteRetryBaseMs = 2_000L

    /**
     * Flow of pending invites for the current user. It starts once the email is verified and
     * re-subscribes when the signed-in account changes. A failed listener is retried with
     * backoff, so the banner keeps updating; a rules denial just reads as "no invites".
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val pendingInvites: Flow<List<Invite>> = access.flatMapLatest { current ->
        if (!current.canReadInvites) {
            flowOf(emptyList())
        } else {
            collaborationService.pendingInvites().retryWhen { error, attempt ->
                if (error is kotlinx.coroutines.CancellationException) return@retryWhen false
                Log.w("WalletAtEase", "Pending invites unavailable, retrying", error)
                delay((inviteRetryBaseMs shl attempt.coerceAtMost(5).toInt()).coerceAtMost(60_000L))
                true
            }
        }
    }

    /**
     * Re-reads the account, reloading it from Firebase first while its email is unverified
     * (verification only shows up after a reload and a token refresh). Call on resume and from
     * the "I've verified" action. [onResult] gets true when invites can now be read.
     */
    fun refreshVerification(onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            if (readAccess().needsVerification) auth.reloadUser()
            val current = readAccess()
            access.value = current
            _needsEmailVerification.value = current.needsVerification
            onResult(!current.needsVerification)
        }
    }

    private fun readAccess(): InviteAccess {
        val uid = auth.currentUid()
        val needs = uid != null && !auth.currentEmail.isNullOrBlank() && !auth.isEmailVerified
        return InviteAccess(uid, needs)
    }

    /**
     * Current user's uid (empty if not signed in).
     */
    val currentUserUid: String
        get() = auth.currentUid() ?: ""

    /**
     * Whether the current user's email is verified.
     */
    val isEmailVerified: Boolean
        get() = auth.isEmailVerified

    /**
     * Create a new shared ledger.
     */
    fun createSharedLedger(
        name: String,
        emoji: String,
        color: String = "blue",
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.createLedger(LedgerType.SHARED, name, emoji, color)
            deliver(result, onResult)
        }
    }

    /**
     * Phase 3: Create a new trip ledger and invite its participants.
     * The trip is created even when some invites fail; [CreatedTrip.failedInvites] counts those.
     */
    fun createTrip(
        name: String,
        emoji: String,
        startDate: String,
        endDate: String,
        currency: String,
        participants: List<Pair<String, String>>,  // email to display name
        onResult: (Result<CreatedTrip>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.createLedger(
                type = LedgerType.TRIP,
                name = name,
                emoji = emoji,
                color = "blue",
                startDate = startDate,
                endDate = endDate,
                currency = currency
            )
            val created = result.map { ledgerId ->
                val failed = participants.count { (email, name) ->
                    collaborationService.invite(ledgerId, email, MemberRole.EDITOR, name)
                        .onFailure { Log.e("WalletAtEase", "Trip invite failed", it) }
                        .isFailure
                }
                CreatedTrip(ledgerId, failed)
            }
            deliver(created, onResult)
        }
    }

    /**
     * Invite a user by email to a ledger.
     */
    fun inviteMember(
        ledgerId: String,
        email: String,
        role: MemberRole,
        displayName: String = "",
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.invite(ledgerId, email, role, displayName)
            deliver(result, onResult)
        }
    }

    /**
     * Accept an invite.
     */
    fun acceptInvite(invite: Invite, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.accept(invite)
            deliver(result, onResult)
        }
    }

    /**
     * Decline an invite.
     */
    fun declineInvite(invite: Invite, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.decline(invite)
            deliver(result, onResult)
        }
    }

    /**
     * Remove a member from a ledger (owner only).
     */
    fun removeMember(
        ledgerId: String,
        memberId: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.removeMember(ledgerId, memberId)
            deliver(result, onResult)
        }
    }

    /**
     * Leave a shared or trip ledger (non-owner).
     */
    fun leaveLedger(ledgerId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.leave(ledgerId)
            deliver(result, onResult)
        }
    }

    /**
     * Rename a ledger (owner only).
     */
    fun renameLedger(
        ledgerId: String,
        newName: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.renameLedger(ledgerId, newName)
            deliver(result, onResult)
        }
    }

    /**
     * Change a ledger's name and emoji (owner only).
     */
    fun editLedger(
        ledgerId: String,
        name: String,
        emoji: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.editLedger(ledgerId, name, emoji)
            deliver(result, onResult)
        }
    }

    /**
     * Edit trip details (owner only).
     */
    fun editTrip(
        ledgerId: String,
        name: String,
        emoji: String,
        startDate: String,
        endDate: String,
        currency: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.editTrip(ledgerId, name, emoji, startDate, endDate, currency)
            deliver(result, onResult)
        }
    }

    /**
     * Archive or unarchive a ledger (owner only, non-PERSONAL only).
     */
    fun setArchived(
        ledgerId: String,
        archived: Boolean,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.setArchived(ledgerId, archived)
            deliver(result, onResult)
        }
    }

    /**
     * Rename a member's display name.
     * Allowed for the ledger owner or the member editing their own row.
     */
    fun renameMember(
        ledgerId: String,
        memberId: String,
        displayName: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.renameMember(ledgerId, memberId, displayName)
            deliver(result, onResult)
        }
    }

    /**
     * Delete a shared or trip ledger (owner only).
     */
    fun deleteLedger(ledgerId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = collaborationService.deleteLedger(ledgerId)
            deliver(result, onResult)
        }
    }

    /**
     * Resend verification email.
     */
    fun resendVerificationEmail(onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val error = auth.sendEmailVerification()
            if (error == null) {
                onResult(Result.success(Unit))
            } else {
                onResult(Result.failure(Exception(error.toString())))
            }
        }
    }

    /** Service calls run on IO (they touch Room); results go back to the UI on Main. */
    private suspend fun <T> deliver(result: Result<T>, onResult: (Result<T>) -> Unit) {
        result.exceptionOrNull()?.let { Log.e("WalletAtEase", "Collaboration action failed", it) }
        withContext(Dispatchers.Main) { onResult(result) }
    }
}

/** A trip that was created; [failedInvites] participants could not be invited. */
internal data class CreatedTrip(val ledgerId: String, val failedInvites: Int)
