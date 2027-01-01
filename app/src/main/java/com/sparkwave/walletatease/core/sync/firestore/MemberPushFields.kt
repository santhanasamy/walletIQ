package com.sparkwave.walletatease.core.sync.firestore

/**
 * Trims member row fields for push to satisfy firestore.rules onlyKeys constraint.
 * An owner can only edit displayName, role, and status of another member's row;
 * pushing createdAt, uid, or emailLower that differ from the remote doc is denied.
 */
internal object MemberPushFields {
    val OWNER_EDITABLE: Set<String> = setOf("displayName", "role", "status")

    /**
     * The stamps the rules' onlyKeys always allows. `deleted` and `schema` are not in that list, so
     * they are left out: the push merges, and the remote values stay as they are.
     */
    private val STAMPS = setOf("updatedAt", "updatedBy", "serverUpdatedAt")

    /**
     * Returns the payload unchanged if it is the current user's own member row.
     * Otherwise, keeps exactly the rules' owner set: OWNER_EDITABLE plus [STAMPS].
     */
    fun forPush(payload: Map<String, Any?>, currentUid: String): Map<String, Any?> {
        val payloadUid = payload["uid"]
        return if (payloadUid == currentUid) {
            payload
        } else {
            val allowed = OWNER_EDITABLE + STAMPS
            payload.filterKeys { it in allowed }
        }
    }
}
