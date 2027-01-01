package com.sparkwave.walletatease.core.data

/**
 * Thrown by a local write on a ledger the user can only view (a VIEWER member of a shared or trip
 * ledger). Firestore rules reject a viewer's writes, so the app refuses them before they are stored.
 */
internal class ReadOnlyLedgerException : IllegalStateException("Read-only ledger")
