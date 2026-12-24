package com.app.walletiq

import com.app.walletiq.core.data.GoogleAccountStore
import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom

class GoogleAccountStoreTest {

    @Test
    fun hashUidIsDeterministicAndSaltSensitive() {
        val uid = "test-uid-12345"
        val salt1 = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val salt2 = ByteArray(24).also { SecureRandom().nextBytes(it) }

        // Same input produces same output
        val hash1a = GoogleAccountStore.hashUid(uid, salt1)
        val hash1b = GoogleAccountStore.hashUid(uid, salt1)
        assertEquals(hash1a, hash1b)

        // Different salt produces different output
        val hash2 = GoogleAccountStore.hashUid(uid, salt2)
        assertNotEquals(hash1a, hash2)

        // Different uid produces different output
        val hash3 = GoogleAccountStore.hashUid("different-uid", salt1)
        assertNotEquals(hash1a, hash3)
    }
}
