package com.sparkwave.walletatease.core.sync.firestore

import kotlinx.serialization.json.*

/**
 * Bidirectional converter between kotlinx JsonElement and Firestore native types.
 * Finding 1: Firestore rejects JsonPrimitive objects and pull fails to parse them back.
 */
internal object JsonConverter {
    /**
     * Convert JsonElement to Firestore-compatible native types.
     * @return Long/Double/Boolean/String/null/List<Any?>/Map<String, Any?>
     */
    fun toFirestoreValue(element: JsonElement?): Any? = when (element) {
        null, is JsonNull -> null
        is JsonPrimitive -> when {
            element.isString -> element.content
            element.booleanOrNull != null -> element.boolean
            else -> {
                // Try long first (preserves integers exactly), fall back to double
                element.longOrNull ?: element.doubleOrNull ?: element.content
            }
        }
        is JsonArray -> element.map { toFirestoreValue(it) }
        is JsonObject -> element.mapValues { (_, v) -> toFirestoreValue(v) }
    }

    /**
     * Convert Firestore native types to JsonElement.
     * @return JsonElement
     */
    fun fromFirestoreValue(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map { fromFirestoreValue(it) })
        is Map<*, *> -> {
            val map = value.entries.associate { (k, v) ->
                (k as? String ?: k.toString()) to fromFirestoreValue(v)
            }
            JsonObject(map)
        }
        else -> JsonPrimitive(value.toString())
    }

    /**
     * Convert entire Map to native Firestore types.
     */
    fun mapToFirestore(map: Map<String, JsonElement>): Map<String, Any?> {
        return map.mapValues { (_, v) -> toFirestoreValue(v) }
    }

    /**
     * Convert entire Map from Firestore to JsonObject.
     */
    fun mapFromFirestore(map: Map<String, Any?>): JsonObject {
        return JsonObject(map.mapValues { (_, v) -> fromFirestoreValue(v) })
    }
}
