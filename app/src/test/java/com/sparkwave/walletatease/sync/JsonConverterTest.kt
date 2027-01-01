package com.sparkwave.walletatease.sync

import com.sparkwave.walletatease.core.sync.firestore.JsonConverter
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Finding 1: Unit tests for JsonConverter bidirectional conversion.
 */
class JsonConverterTest {

    @Test
    fun `toFirestoreValue converts null to null`() {
        val result = JsonConverter.toFirestoreValue(JsonNull)
        assertNull(result)
    }

    @Test
    fun `toFirestoreValue converts boolean`() {
        val result = JsonConverter.toFirestoreValue(JsonPrimitive(true))
        assertEquals(true, result)
    }

    @Test
    fun `toFirestoreValue converts string`() {
        val result = JsonConverter.toFirestoreValue(JsonPrimitive("hello"))
        assertEquals("hello", result)
    }

    @Test
    fun `toFirestoreValue converts integer to Long`() {
        val result = JsonConverter.toFirestoreValue(JsonPrimitive(42))
        assertEquals(42L, result)
    }

    @Test
    fun `toFirestoreValue converts double`() {
        val result = JsonConverter.toFirestoreValue(JsonPrimitive(3.14))
        assertEquals(3.14, result)
    }

    @Test
    fun `toFirestoreValue converts array`() {
        val json = JsonArray(listOf(JsonPrimitive(1), JsonPrimitive("two"), JsonPrimitive(true)))
        val result = JsonConverter.toFirestoreValue(json) as List<*>
        assertEquals(3, result.size)
        assertEquals(1L, result[0])
        assertEquals("two", result[1])
        assertEquals(true, result[2])
    }

    @Test
    fun `toFirestoreValue converts object`() {
        val json = buildJsonObject {
            put("name", "Alice")
            put("age", 30)
            put("active", true)
        }
        val result = JsonConverter.toFirestoreValue(json) as Map<*, *>
        assertEquals("Alice", result["name"])
        assertEquals(30L, result["age"])
        assertEquals(true, result["active"])
    }

    @Test
    fun `toFirestoreValue converts nested object`() {
        val json = buildJsonObject {
            put("user", buildJsonObject {
                put("name", "Alice")
                put("details", buildJsonObject {
                    put("age", 30)
                })
            })
        }
        val result = JsonConverter.toFirestoreValue(json) as Map<*, *>
        val user = result["user"] as Map<*, *>
        assertEquals("Alice", user["name"])
        val details = user["details"] as Map<*, *>
        assertEquals(30L, details["age"])
    }

    @Test
    fun `fromFirestoreValue converts null to JsonNull`() {
        val result = JsonConverter.fromFirestoreValue(null)
        assertEquals(JsonNull, result)
    }

    @Test
    fun `fromFirestoreValue converts boolean`() {
        val result = JsonConverter.fromFirestoreValue(true)
        assertEquals(JsonPrimitive(true), result)
    }

    @Test
    fun `fromFirestoreValue converts string`() {
        val result = JsonConverter.fromFirestoreValue("hello")
        assertEquals(JsonPrimitive("hello"), result)
    }

    @Test
    fun `fromFirestoreValue converts Long`() {
        val result = JsonConverter.fromFirestoreValue(42L)
        assertEquals(JsonPrimitive(42), result)
    }

    @Test
    fun `fromFirestoreValue converts Double`() {
        val result = JsonConverter.fromFirestoreValue(3.14)
        assertEquals(JsonPrimitive(3.14), result)
    }

    @Test
    fun `fromFirestoreValue converts list`() {
        val list = listOf(1L, "two", true)
        val result = JsonConverter.fromFirestoreValue(list) as JsonArray
        assertEquals(3, result.size)
        assertEquals(JsonPrimitive(1), result[0])
        assertEquals(JsonPrimitive("two"), result[1])
        assertEquals(JsonPrimitive(true), result[2])
    }

    @Test
    fun `fromFirestoreValue converts map`() {
        val map = mapOf("name" to "Alice", "age" to 30L, "active" to true)
        val result = JsonConverter.fromFirestoreValue(map) as JsonObject
        assertEquals(JsonPrimitive("Alice"), result["name"])
        assertEquals(JsonPrimitive(30), result["age"])
        assertEquals(JsonPrimitive(true), result["active"])
    }

    @Test
    fun `roundtrip conversion preserves data`() {
        val original = buildJsonObject {
            put("string", "value")
            put("int", 42)
            put("double", 3.14)
            put("bool", true)
            put("null", JsonNull)
            put("array", JsonArray(listOf(JsonPrimitive(1), JsonPrimitive(2))))
            put("nested", buildJsonObject {
                put("key", "value")
            })
        }

        val firestore = JsonConverter.mapToFirestore(original.toMap())
        val restored = JsonConverter.mapFromFirestore(firestore)

        assertEquals(original, restored)
    }

    @Test
    fun `cents field preserves Long type not Double`() {
        // Finding 1: Ensure cents (and other integral fields) remain Long, not Double
        val json = buildJsonObject {
            put("cents", 12345)
        }

        val firestore = JsonConverter.mapToFirestore(json.toMap())
        assertEquals(12345L, firestore["cents"])
        assertTrue(firestore["cents"] is Long)

        val restored = JsonConverter.mapFromFirestore(firestore)
        val cents = restored["cents"]?.jsonPrimitive?.long
        assertEquals(12345L, cents)
    }
}
