package com.sparkwave.walletatease.core.legal

import java.net.URI

/**
 * Where the Privacy Policy and Terms & Conditions live. They ship as bundled assets for now.
 * To host them remotely, change the two URLs to https addresses (INTERNET is already granted)
 * and bump [VERSION] whenever the text changes so every account accepts the new version once.
 */
internal object LegalDocuments {
    const val VERSION = 2
    const val PRIVACY_URL = "file:///android_asset/legal/privacy_policy.html"
    const val TERMS_URL = "file:///android_asset/legal/terms_and_conditions.html"
}

private const val ASSET_PREFIX = "file:///android_asset/"

/** True when [target] must open in the browser instead of the WebView showing [documentUrl]. */
internal fun opensExternally(documentUrl: String, target: String): Boolean {
    if (documentUrl.startsWith(ASSET_PREFIX)) {
        // Other bundled documents stay in the WebView; every other link leaves the app.
        return !target.startsWith(ASSET_PREFIX)
    }
    val document = runCatching { URI(documentUrl) }.getOrNull() ?: return true
    val link = runCatching { URI(target) }.getOrNull() ?: return true
    val scheme = link.scheme?.lowercase() ?: return true
    if (scheme != "http" && scheme != "https") return true
    val host = link.host ?: return true
    return !host.equals(document.host, ignoreCase = true)
}

/** Schemes an external link may hand to another app; anything else (intent:, file:, javascript:) is dropped. */
internal fun externalSchemeAllowed(target: String): Boolean {
    val scheme = runCatching { URI(target).scheme }.getOrNull()?.lowercase() ?: return false
    return scheme in EXTERNAL_SCHEMES
}

private val EXTERNAL_SCHEMES = setOf("http", "https", "mailto", "tel")

/** True when the account accepted an older version (or none, 0) than [currentVersion]. */
internal fun needsTermsAcceptance(acceptedVersion: Int, currentVersion: Int = LegalDocuments.VERSION): Boolean =
    acceptedVersion < currentVersion
