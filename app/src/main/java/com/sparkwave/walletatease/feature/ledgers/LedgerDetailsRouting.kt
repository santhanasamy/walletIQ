package com.sparkwave.walletatease.feature.ledgers

import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType

/** The owner of a ledger may edit, invite and delete. A blank owner (a local-only ledger) is yours. */
internal fun isLedgerOwner(ledger: LedgerInfo, uid: String): Boolean =
    ledger.ownerUid.isBlank() || ledger.ownerUid == uid

/**
 * The ledger the Ledger Details screen shows for [id], or null when there is no id, the ledger is
 * gone (deleted or left elsewhere) or it is a trip (trips have their own Trip details screen).
 */
internal fun resolveDetailsLedger(id: String?, ledgers: List<LedgerInfo>): LedgerInfo? =
    id?.let { wanted -> ledgers.firstOrNull { it.id == wanted } }?.takeIf { it.type != LedgerType.TRIP }

/**
 * Whether an open Ledger Details page for [id] should close: only once the ledger list has
 * [loaded] and the ledger no longer resolves. Before loading (e.g. after process death) the list
 * is still empty, and closing then would drop a valid page.
 */
internal fun shouldCloseDetails(id: String?, ledgers: List<LedgerInfo>, loaded: Boolean): Boolean =
    id != null && loaded && resolveDetailsLedger(id, ledgers) == null
