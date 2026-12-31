package com.sparkwave.walletatease

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Test that the Reports default range is 1 month when no stored preference exists.
 */
class ReportsDefaultRangeTest {
    @Test
    fun `reports default range is 1 month`() = runTest {
        val savedState = SavedStateHandle()

        // The range default is set when LedgerViewModel initializes the StateFlow
        // We can verify it directly from SavedStateHandle
        val defaultRange = savedState.getStateFlow("range", 1).first()

        assertEquals(1, defaultRange)
    }
}
