package com.sparkwave.walletatease.trip

import com.sparkwave.walletatease.feature.trips.tripDefaultIcon
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for tripDefaultIcon() helper.
 * Tests proper grapheme cluster extraction and handling of letters, digits, emoji, and edge cases.
 */
class TripDefaultIconTest {

    @Test
    fun `tripDefaultIcon - blank name returns T`() {
        assertEquals("T", tripDefaultIcon(""))
        assertEquals("T", tripDefaultIcon("   "))
    }

    @Test
    fun `tripDefaultIcon - single ASCII letter uppercase`() {
        assertEquals("S", tripDefaultIcon("Summer"))
        assertEquals("V", tripDefaultIcon("vacation"))
        assertEquals("W", tripDefaultIcon("WINTER"))
    }

    @Test
    fun `tripDefaultIcon - single ASCII digit uppercase`() {
        assertEquals("2", tripDefaultIcon("2026 Trip"))
        assertEquals("5", tripDefaultIcon("5 days"))
    }

    @Test
    fun `tripDefaultIcon - non-ASCII letter uppercase`() {
        assertEquals("Ü", tripDefaultIcon("Über"))
        assertEquals("Ñ", tripDefaultIcon("ñapa"))
        assertEquals("É", tripDefaultIcon("été"))
    }

    @Test
    fun `tripDefaultIcon - emoji name uses emoji`() {
        assertEquals("🏖️", tripDefaultIcon("🏖️ Beach Trip"))
        assertEquals("✈️", tripDefaultIcon("✈️ Flight"))
        assertEquals("🎉", tripDefaultIcon("🎉 Party"))
    }

    @Test
    fun `tripDefaultIcon - emoji-only name uses emoji`() {
        assertEquals("🏖️", tripDefaultIcon("🏖️"))
        assertEquals("✈️", tripDefaultIcon("✈️"))
    }

    @Test
    fun `tripDefaultIcon - name starting with space then letter`() {
        assertEquals("T", tripDefaultIcon("  Trip"))
    }

    @Test
    fun `tripDefaultIcon - name with leading whitespace`() {
        assertEquals("S", tripDefaultIcon("  Summer"))
    }

    @Test
    fun `tripDefaultIcon - name with special character uses it`() {
        // Special characters that aren't letters/digits are used as-is
        assertEquals("@", tripDefaultIcon("@home"))
        assertEquals("#", tripDefaultIcon("#vacation"))
    }

    @Test
    fun `tripDefaultIcon - CJK character uses it`() {
        assertEquals("東", tripDefaultIcon("東京旅行"))
        assertEquals("北", tripDefaultIcon("北京"))
    }

    @Test
    fun `tripDefaultIcon - Arabic character uses it`() {
        assertEquals("م", tripDefaultIcon("مصر"))
    }

    @Test
    fun `tripDefaultIcon - name with multi-codepoint emoji (family emoji)`() {
        // Family emoji is multiple code points forming one grapheme
        val familyEmoji = "👨‍👩‍👧‍👦"
        assertEquals(familyEmoji, tripDefaultIcon("$familyEmoji Family Trip"))
    }

    @Test
    fun `tripDefaultIcon - name with emoji with skin tone modifier`() {
        val waveEmoji = "👋🏽"
        assertEquals(waveEmoji, tripDefaultIcon("$waveEmoji Hello"))
    }

    @Test
    fun `tripDefaultIcon - mixed case letter uppercase`() {
        assertEquals("T", tripDefaultIcon("tRiP"))
        assertEquals("A", tripDefaultIcon("aBc"))
    }

    @Test
    fun `tripDefaultIcon - name with only numbers`() {
        assertEquals("2", tripDefaultIcon("2026"))
        assertEquals("1", tripDefaultIcon("123"))
    }
}
