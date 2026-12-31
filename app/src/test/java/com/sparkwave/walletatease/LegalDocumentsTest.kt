package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.legal.LegalDocuments
import com.sparkwave.walletatease.core.legal.externalSchemeAllowed
import com.sparkwave.walletatease.core.legal.needsTermsAcceptance
import com.sparkwave.walletatease.core.legal.opensExternally
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalDocumentsTest {

    private fun asset(path: String): String = javaClass.classLoader!!.getResource(path)!!.readText()

    @Test
    fun urlsPointAtBundledAssets() {
        assertTrue(LegalDocuments.PRIVACY_URL.startsWith("file:///android_asset/legal/"))
        assertTrue(LegalDocuments.TERMS_URL.startsWith("file:///android_asset/legal/"))
        listOf("legal/privacy_policy.html", "legal/terms_and_conditions.html").forEach {
            val html = asset(it)
            assertTrue(html.contains("prefers-color-scheme"))
            assertFalse(html.contains("<script", ignoreCase = true))
            listOf("{{PUBLISHER_NAME}}", "{{CONTACT_EMAIL}}", "{{EFFECTIVE_DATE}}").forEach { p -> assertTrue("$it $p", html.contains(p)) }
            assertTrue(html.contains("<!-- Draft – not legal advice -->"))
        }
        val privacy = asset("legal/privacy_policy.html")
        listOf("Crashlytics", "Firestore", "location", "backup").forEach { assertTrue(it, privacy.contains(it, ignoreCase = true)) }
        assertTrue(asset("legal/terms_and_conditions.html").contains("{{GOVERNING_LAW}}"))
    }

    @Test
    fun linkRouting() {
        val asset = LegalDocuments.PRIVACY_URL
        assertFalse(opensExternally(asset, LegalDocuments.TERMS_URL))
        assertTrue(opensExternally(asset, "https://firebase.google.com/support/privacy"))
        assertTrue(opensExternally(asset, "mailto:x@example.com"))
        assertFalse(opensExternally("https://walletatease.app/privacy", "https://walletatease.app/terms"))
        assertTrue(opensExternally("https://walletatease.app/privacy", "https://other.example/x"))
    }

    @Test
    fun onlySafeSchemesLaunchExternally() {
        listOf("https://firebase.google.com/x", "http://example.com", "mailto:x@example.com", "tel:+15550100", "HTTPS://Example.com")
            .forEach { assertTrue(it, externalSchemeAllowed(it)) }
        listOf("intent://scan/#Intent;scheme=zxing;end", "file:///sdcard/x.html", "javascript:alert(1)", "content://x/y", "market://details?id=x", "no scheme", "")
            .forEach { assertFalse(it, externalSchemeAllowed(it)) }
    }

    @Test
    fun versionGate() {
        assertTrue(needsTermsAcceptance(0))
        assertTrue(needsTermsAcceptance(1))
        assertFalse(needsTermsAcceptance(LegalDocuments.VERSION))
        assertTrue(needsTermsAcceptance(1, 2))
    }
}
