package com.sparkwave.walletatease.core.data.database

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

/**
 * UUID generation utilities for schema v12.
 * - Random UUIDs for most entities
 * - Deterministic UUIDv5 for recurring occurrences (so two devices generate the same id)
 * - Built-in category ids use `b:<key>` format
 */

/** Generates a random UUID as lowercase string without braces */
internal fun randomUuid(): String = UUID.randomUUID().toString()

/**
 * Generates a deterministic UUIDv5 from a namespace and name.
 * Used for recurring occurrences: `uuidv5(rule_id, occurrence_date)`
 */
internal fun uuidv5(namespace: String, name: String): String {
    val namespaceBytes = namespace.toByteArray(Charsets.UTF_8)
    val nameBytes = name.toByteArray(Charsets.UTF_8)
    val combined = namespaceBytes + nameBytes

    val md = MessageDigest.getInstance("SHA-1")
    val hash = md.digest(combined)

    // Set version (5) and variant bits according to RFC 4122
    hash[6] = ((hash[6].toInt() and 0x0F) or 0x50).toByte()
    hash[8] = ((hash[8].toInt() and 0x3F) or 0x80).toByte()

    // Convert first 16 bytes to UUID
    val buffer = ByteBuffer.wrap(hash, 0, 16)
    val mostSigBits = buffer.long
    val leastSigBits = buffer.long

    return UUID(mostSigBits, leastSigBits).toString()
}

/** Formats a built-in category id from its key */
internal fun builtinCategoryId(key: String): String = "b:$key"

/** Checks if a category id is a built-in */
internal fun isBuiltinCategoryId(id: String): Boolean = id.startsWith("b:")
