package com.sparkwave.walletatease.core.data

import android.annotation.SuppressLint
import android.content.Context
import com.sparkwave.walletatease.core.data.backup.BackupFileName
import com.sparkwave.walletatease.core.domain.account.AccountIdentity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.inject.Inject

internal class AccountBindingStore @Inject constructor(@ApplicationContext context: Context) : AccountIdentity {
    private val prefs = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE)

    fun linked() = prefs.contains("google_uid_hash")

    /** Links [uid] as this device's account. [provider] is [PROVIDER_GOOGLE] or [PROVIDER_EMAIL]. */
    fun link(uid: String, provider: String = PROVIDER_GOOGLE, email: String? = null) {
        val salt = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val editor = prefs.edit()
            .putString("google_uid_salt", Base64.getEncoder().encodeToString(salt))
            .putString("google_uid_hash", hashUid(uid, salt))
            .putString("account_provider", provider)

        if (email != null) {
            editor.putString("email_hash", hashEmail(email, salt))
                .putString("email_hint", maskEmail(email))
        }

        editor.putString("uid_hash6", BackupFileName.uidHash6(uid))
            .putString("file_tag", BackupFileName.accountTag(email, uid))
            .commit()
    }

    /** Moves the binding to [uid], a re-created account with the same verified [email], signed in with [provider]. */
    // commit(): the new binding must be on disk before the app unlocks into the kept data.
    @SuppressLint("ApplySharedPref")
    fun rebind(uid: String, provider: String, email: String) {
        val salt = ByteArray(24).also { SecureRandom().nextBytes(it) }

        prefs.edit()
            .putString("google_uid_salt", Base64.getEncoder().encodeToString(salt))
            .putString("google_uid_hash", hashUid(uid, salt))
            .putString("email_hash", hashEmail(email, salt))
            .putString("email_hint", maskEmail(email))
            .putString("uid_hash6", BackupFileName.uidHash6(uid))
            .putString("file_tag", BackupFileName.accountTag(email, uid))
            .putString("account_provider", provider)
            .commit()
    }

    // commit(): the email identity decides later Rebind/VerifyEmail checks, so it is written before unlock.
    @SuppressLint("ApplySharedPref")
    fun recordIdentity(uid: String, email: String?) {
        if (!matches(uid)) return
        if (prefs.contains("email_hash")) return
        if (email == null) return

        val saltString = prefs.getString("google_uid_salt", null) ?: return
        val salt = Base64.getDecoder().decode(saltString)

        prefs.edit()
            .putString("email_hash", hashEmail(email, salt))
            .putString("email_hint", maskEmail(email))
            .putString("uid_hash6", BackupFileName.uidHash6(uid))
            .putString("file_tag", BackupFileName.accountTag(email, uid))
            .commit()
    }

    fun unbind() {
        prefs.edit()
            .remove("google_uid_salt")
            .remove("google_uid_hash")
            .remove("account_provider")
            .remove("email_hash")
            .remove("email_hint")
            .remove("uid_hash6")
            .remove("file_tag")
            .remove("passcode_tip_shown")
            .remove("switch_clearance")
            // TermsAcceptanceStore's key: a new account accepts the legal documents again.
            .remove("terms_accepted_version")
            .commit()
    }

    /** True when the linked account signed in with email and password. Older links have no provider and are Google. */
    fun linkedWithEmail() = prefs.getString("account_provider", null) == PROVIDER_EMAIL

    fun matches(uid: String): Boolean {
        val salt = prefs.getString("google_uid_salt", null) ?: return false
        val expected = prefs.getString("google_uid_hash", "") ?: ""
        val actual = hashUid(uid, Base64.getDecoder().decode(salt))
        return MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray())
    }

    fun matchesEmail(email: String?): Boolean {
        if (email == null) return false
        val saltString = prefs.getString("google_uid_salt", null) ?: return false
        val expected = prefs.getString("email_hash", null) ?: return false
        val salt = Base64.getDecoder().decode(saltString)
        val actual = hashEmail(email, salt)
        return MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray())
    }

    fun tipShown() = prefs.getBoolean("passcode_tip_shown", false)

    fun markTipShown() {
        prefs.edit().putBoolean("passcode_tip_shown", true).apply()
    }

    fun setSwitchClearance() {
        prefs.edit().putBoolean("switch_clearance", true).commit()
    }

    fun switchCleared(): Boolean = prefs.getBoolean("switch_clearance", false)

    fun clearSwitchClearance() {
        prefs.edit().remove("switch_clearance").commit()
    }

    fun markWipePending() {
        prefs.edit().putBoolean("wipe_pending", true).commit()
    }

    fun wipePending(): Boolean = prefs.getBoolean("wipe_pending", false)

    fun clearWipePending() {
        prefs.edit().remove("wipe_pending").commit()
    }

    override fun fileTag(): String = prefs.getString("file_tag", null) ?: "account"

    override fun uidHash6(): String? = prefs.getString("uid_hash6", null)

    override fun emailHint(): String? = prefs.getString("email_hint", null)

    override fun provider(): String? = prefs.getString("account_provider", null) ?: if (linked()) PROVIDER_GOOGLE else null

    companion object {
        const val PROVIDER_GOOGLE = "google"
        const val PROVIDER_EMAIL = "password"

        internal fun hashUid(uid: String, salt: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.update(uid.toByteArray(Charsets.UTF_8))
            return Base64.getEncoder().encodeToString(digest.digest())
        }

        internal fun hashEmail(email: String, salt: ByteArray): String {
            return hashUid(email.trim().lowercase(Locale.ROOT), salt)
        }

        internal fun maskEmail(email: String): String {
            val atIndex = email.indexOf('@')
            if (atIndex < 0) return "•••"

            val localPart = email.substring(0, atIndex)
            val domain = email.substring(atIndex + 1)

            val masked = when {
                localPart.length > 2 -> localPart.substring(0, 2) + "•••"
                localPart.isNotEmpty() -> localPart.substring(0, 1) + "•••"
                else -> "•••"
            }

            return "$masked@$domain"
        }
    }
}
