package com.app.walletiq.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject

internal class GoogleAccountStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE)

    fun linked() = prefs.contains("google_uid_hash")

    fun link(uid: String) {
        val salt = ByteArray(24).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("google_uid_salt", Base64.getEncoder().encodeToString(salt))
            .putString("google_uid_hash", hashUid(uid, salt))
            .apply()
    }

    fun matches(uid: String): Boolean {
        val salt = prefs.getString("google_uid_salt", null) ?: return false
        val expected = prefs.getString("google_uid_hash", "") ?: ""
        val actual = hashUid(uid, Base64.getDecoder().decode(salt))
        return MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray())
    }

    fun tipShown() = prefs.getBoolean("passcode_tip_shown", false)

    fun markTipShown() {
        prefs.edit().putBoolean("passcode_tip_shown", true).apply()
    }

    companion object {
        internal fun hashUid(uid: String, salt: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.update(uid.toByteArray(Charsets.UTF_8))
            return Base64.getEncoder().encodeToString(digest.digest())
        }
    }
}
