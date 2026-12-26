package com.app.walletiq.core.data.backup

import com.app.walletiq.core.domain.backup.BackupKind
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object BackupFileName {
    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    fun build(kind: BackupKind, account: String, scope: String, now: LocalDateTime, format: Int?): String {
        require((kind == BackupKind.Transactions) == (format == null)) {
            "CSV export must not have format; JSON backups must have format"
        }

        val timestamp = now.format(timestampFormatter)
        val formatPart = if (format != null) "_f$format" else ""

        return "walletiq_${kind.token}_${account}_${scope}_${timestamp}${formatPart}.${kind.extension}"
    }

    fun accountTag(email: String?, uid: String?): String {
        val localPart = email?.substringBefore('@')
            ?.lowercase(Locale.ROOT)
            ?.map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }
            ?.joinToString("")
            ?.replace(Regex("-+"), "-")
            ?.trim('-')
            ?.take(20)
            ?.trimEnd('-')
            ?: ""

        val base = if (localPart.isEmpty()) "account" else localPart
        val hashSuffix = uid?.let { "-${uidHash6(it)}" } ?: ""

        return "$base$hashSuffix"
    }

    fun uidHash6(uid: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(uid.toByteArray(Charsets.UTF_8))
        return hash.take(3).joinToString("") { "%02x".format(it) }
    }
}
