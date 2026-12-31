package com.sparkwave.walletatease.core.data.account

import android.annotation.SuppressLint
import android.content.SharedPreferences

/** Which bind event led to the account-link notice; picks the notice title. */
internal enum class LinkNoticeKind(val key: String) {
    Bind("bind"),
    Rebind("rebind"),
    Move("move");

    companion object {
        /** A missing or unknown value is a plain bind. */
        fun fromKey(key: String?): LinkNoticeKind = entries.firstOrNull { it.key == key } ?: Bind
    }
}

/**
 * One-time account notices, keyed by the bound account's `uid_hash6`: the account-link notice
 * (S1) and the first-sync confirmation (S4). A new uid (switch, rebind, move) has a new
 * `uid_hash6`, so the notices come back by themselves and nothing ever has to clear them.
 */
internal interface AccountNoticeStore {
    /** The `uid_hash6` of the account last shown the link notice, or null. */
    fun linkNoticeUid6(): String?

    fun acknowledgeLinkNotice(uidHash6: String)

    /** The `uid_hash6` of the account last shown the first-sync confirmation, or null. */
    fun firstSyncUid6(): String?

    fun acknowledgeFirstSync(uidHash6: String)

    fun linkNoticeKind(): LinkNoticeKind

    /** Written on the sign-in path before unlock, so the notice shows the right wording. */
    fun setLinkNoticeKind(kind: LinkNoticeKind)
}

/**
 * [AccountNoticeStore] in its own `account_notices` file, outside `app_lock`: the binding key
 * schema and `unbind()` stay untouched, and account wipes don't need to know about it.
 */
internal class SharedPrefsAccountNoticeStore(private val prefs: SharedPreferences) : AccountNoticeStore {
    override fun linkNoticeUid6(): String? = prefs.getString(KEY_LINK_NOTICE, null)

    // commit(): the flag must be on disk before the app opens past the gate.
    @SuppressLint("ApplySharedPref")
    override fun acknowledgeLinkNotice(uidHash6: String) {
        prefs.edit().putString(KEY_LINK_NOTICE, uidHash6).commit()
    }

    override fun firstSyncUid6(): String? = prefs.getString(KEY_FIRST_SYNC, null)

    @SuppressLint("ApplySharedPref")
    override fun acknowledgeFirstSync(uidHash6: String) {
        prefs.edit().putString(KEY_FIRST_SYNC, uidHash6).commit()
    }

    override fun linkNoticeKind(): LinkNoticeKind = LinkNoticeKind.fromKey(prefs.getString(KEY_KIND, null))

    // commit(): written right before unlock; the notice reads it on the next frame.
    @SuppressLint("ApplySharedPref")
    override fun setLinkNoticeKind(kind: LinkNoticeKind) {
        prefs.edit().putString(KEY_KIND, kind.key).commit()
    }

    companion object {
        const val FILE = "account_notices"
        const val KEY_LINK_NOTICE = "link_notice_uid6"
        const val KEY_FIRST_SYNC = "first_sync_uid6"
        const val KEY_KIND = "link_notice_kind"
    }
}
