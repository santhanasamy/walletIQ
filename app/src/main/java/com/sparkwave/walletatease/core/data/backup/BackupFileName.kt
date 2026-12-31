package com.sparkwave.walletatease.core.data.backup

import com.sparkwave.walletatease.core.domain.backup.BackupKind
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The `<scope>` part of a file name: `all`, or an inclusive `yyyyMMdd-yyyyMMdd` range (Transactions CSV only). */
internal sealed interface ExportScope {
    val token: String

    data object All : ExportScope {
        override val token = "all"
    }

    data class Range(val from: LocalDate, val to: LocalDate) : ExportScope {
        init {
            require(!to.isBefore(from)) { "Range end must not be before its start" }
        }

        override val token: String
            get() = "${from.format(DateTimeFormatter.BASIC_ISO_DATE)}-${to.format(DateTimeFormatter.BASIC_ISO_DATE)}"
    }
}

internal object BackupFileName {
    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    fun build(kind: BackupKind, account: String, scope: ExportScope, now: LocalDateTime, format: Int?): String {
        require((kind == BackupKind.Transactions) == (format == null)) {
            "CSV export must not have format; JSON backups must have format"
        }
        require(kind == BackupKind.Transactions || scope == ExportScope.All) {
            "Only Transactions CSV exports can have a date range"
        }

        val timestamp = now.format(timestampFormatter)
        val formatPart = if (format != null) "_f$format" else ""

        return "${BackupBrand.FILE_PREFIX}_${kind.token}_${account}_${scope.token}_${timestamp}${formatPart}.${kind.extension}"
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
