package com.sparkwave.walletatease.sync

import com.sparkwave.walletatease.core.sync.firestore.MemberPushFields
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for MemberPushFields: trimming member row fields for push.
 */
class MemberPushFieldsTest {

    @Test
    fun `own row keeps every field`() {
        val payload = mapOf(
            "id" to "member-123",
            "uid" to "me",
            "emailLower" to "me@example.com",
            "displayName" to "Me",
            "role" to "OWNER",
            "status" to "ACTIVE",
            "createdAt" to 1000L,
            "updatedAt" to 2000L,
            "updatedBy" to "me",
            "deleted" to false,
            "serverUpdatedAt" to "timestamp-placeholder",
            "schema" to 12
        )
        val currentUid = "me"

        val result = MemberPushFields.forPush(payload, currentUid)

        assertEquals(payload, result)
    }

    @Test
    fun `other member row keeps only owner editable fields and stamps`() {
        val payload = mapOf(
            "id" to "member-456",
            "uid" to "bob",
            "emailLower" to "bob@example.com",
            "displayName" to "Bob",
            "role" to "EDITOR",
            "status" to "ACTIVE",
            "createdAt" to 1000L,
            "updatedAt" to 2000L,
            "updatedBy" to "owner",
            "deleted" to false,
            "serverUpdatedAt" to "timestamp-placeholder",
            "schema" to 12
        )
        val currentUid = "owner"

        val result = MemberPushFields.forPush(payload, currentUid)

        // Exactly the owner branch of firestore.rules: onlyKeys(['role','status','displayName']) plus
        // the stamps it always allows. deleted and schema are left to the merge.
        val expectedKeys = setOf("displayName", "role", "status", "updatedAt", "updatedBy", "serverUpdatedAt")
        assertEquals(expectedKeys, result.keys)
        assertEquals("Bob", result["displayName"])
        assertEquals("EDITOR", result["role"])
        assertEquals("ACTIVE", result["status"])
        assertEquals(2000L, result["updatedAt"])
        assertEquals("owner", result["updatedBy"])
        assertEquals("timestamp-placeholder", result["serverUpdatedAt"])
        assertFalse("deleted" in result)
        assertFalse("schema" in result)
    }

    @Test
    fun `guest row with blank uid is treated as another member`() {
        val payload = mapOf(
            "id" to "member-789",
            "uid" to "",
            "emailLower" to "guest@example.com",
            "displayName" to "Guest",
            "role" to "VIEWER",
            "status" to "INVITED",
            "createdAt" to 1000L,
            "updatedAt" to 2000L,
            "updatedBy" to "owner",
            "deleted" to false,
            "serverUpdatedAt" to "timestamp-placeholder",
            "schema" to 12
        )
        val currentUid = "owner"

        val result = MemberPushFields.forPush(payload, currentUid)

        val expectedKeys = setOf("displayName", "role", "status", "updatedAt", "updatedBy", "serverUpdatedAt")
        assertEquals(expectedKeys, result.keys)
    }
}
