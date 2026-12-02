package com.asylo.nexa.core.permissions

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionStatusTest {

    @Test
    fun granted_wins() {
        assertEquals(PermissionStatus.Granted, resolvePermissionStatus(true, askedBefore = false, shouldShowRationale = false))
        assertEquals(PermissionStatus.Granted, resolvePermissionStatus(true, askedBefore = true, shouldShowRationale = true))
    }

    @Test
    fun never_asked_is_not_requested_even_without_rationale() {
        assertEquals(PermissionStatus.NotRequested, resolvePermissionStatus(false, askedBefore = false, shouldShowRationale = false))
    }

    @Test
    fun asked_with_rationale_is_denied_and_without_is_permanent() {
        assertEquals(PermissionStatus.Denied, resolvePermissionStatus(false, askedBefore = true, shouldShowRationale = true))
        assertEquals(
            PermissionStatus.PermanentlyDenied,
            resolvePermissionStatus(false, askedBefore = true, shouldShowRationale = false),
        )
    }
}
