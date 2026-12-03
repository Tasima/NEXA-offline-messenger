package com.asylo.nexa.data.network.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionAttemptsTest {

    private val attempts = ConnectionAttempts()

    @Test
    fun aRequestThatFailsOnItsOwnIsReported() {
        val attempt = attempts.start("ep-1")
        assertFalse(attempts.finish(attempt))
        assertTrue(attempts.pendingEndpoints.isEmpty())
    }

    @Test
    fun aRequestTheUserWithdrewIsNotReported() {
        val attempt = attempts.start("ep-1")
        attempts.withdraw("ep-1")
        assertTrue(attempts.finish(attempt))
        assertTrue(attempts.pendingEndpoints.isEmpty())
    }

    @Test
    fun withdrawingOneEndpointLeavesTheOthersAlone() {
        val first = attempts.start("ep-1")
        val second = attempts.start("ep-2")
        attempts.withdraw("ep-1")
        assertFalse(attempts.finish(second))
        assertTrue(attempts.finish(first))
    }

    @Test
    fun aCancelWithNothingPendingDoesNotSilenceTheNextRequest() {
        attempts.withdraw("ep-1")
        assertFalse(attempts.finish(attempts.start("ep-1")))
    }

    @Test
    fun aNewRequestAfterWithdrawingIsReportedWhileTheOldOneStaysQuiet() {
        val old = attempts.start("ep-1")
        attempts.withdraw("ep-1")
        val renewed = attempts.start("ep-1")

        assertTrue(attempts.finish(old))
        // The old Task finishing must not drop the new request from the pending set.
        assertEquals(setOf("ep-1"), attempts.pendingEndpoints)
        assertFalse(attempts.finish(renewed))
        assertTrue(attempts.pendingEndpoints.isEmpty())
    }
}
