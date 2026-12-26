package com.app.walletiq

import com.app.walletiq.core.domain.collab.memberDisplayName
import com.app.walletiq.feature.trips.isInvitableEmail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticipantNameTest {
    @Test fun blankNameFallsBackToEmailPrefix() {
        assertEquals("sam.lee", memberDisplayName("", "sam.lee@example.com"))
        assertEquals("sam.lee", memberDisplayName("   ", " sam.lee@example.com "))
    }

    @Test fun givenNameIsKeptTrimmed() {
        assertEquals("Sam", memberDisplayName("  Sam ", "sam.lee@example.com"))
    }

    @Test fun inviteEmailNeedsTextOnBothSidesOfAt() {
        assertTrue(isInvitableEmail("a@b.co"))
        assertFalse(isInvitableEmail("@b.co"))
        assertFalse(isInvitableEmail("a@"))
        assertFalse(isInvitableEmail("a b@c.co"))
        assertFalse(isInvitableEmail("plain"))
    }
}
