package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.util.AccountTag
import com.asylo.nexa.data.session.FakeUiPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellNoticeViewModelTest {

    private val prefs = FakeUiPrefs()

    private fun vm(keysReady: Boolean = true, userId: String = USER) = ShellNoticeViewModel(keysReady, userId, prefs)

    private fun allPending() {
        prefs.setSecurityResetNoticeFor(AccountTag.of(USER))
        prefs.setLegacyTrustNoticePending(true)
    }

    @Test
    fun nothing_is_shown_when_nothing_is_pending() {
        assertNull(vm().current.value)
    }

    @Test
    fun each_pending_notice_is_current_once_in_order_and_its_flag_clears_when_shown() {
        allPending()
        val vm = vm(keysReady = false)

        assertEquals(ShellNotice.KeysUnavailable, vm.current.value)
        vm.onAction(ShellNoticeAction.Shown(ShellNotice.KeysUnavailable))

        assertEquals(ShellNotice.SecurityReset, vm.current.value)
        assertEquals(AccountTag.of(USER), prefs.securityResetNoticeFor.value)
        vm.onAction(ShellNoticeAction.Shown(ShellNotice.SecurityReset))
        assertNull(prefs.securityResetNoticeFor.value)

        assertEquals(ShellNotice.LegacyTrustReset, vm.current.value)
        assertTrue(prefs.legacyTrustNoticePending.value)
        vm.onAction(ShellNoticeAction.Shown(ShellNotice.LegacyTrustReset))
        assertFalse(prefs.legacyTrustNoticePending.value)

        assertNull(vm.current.value)
    }

    @Test
    fun a_notice_that_was_not_reported_shown_stays_current() {
        // e.g. a rotation disposed the snackbar mid-display: the next composition reads it again.
        allPending()
        val vm = vm()
        assertEquals(ShellNotice.SecurityReset, vm.current.value)
        assertEquals(ShellNotice.SecurityReset, vm.current.value)
        assertEquals(AccountTag.of(USER), prefs.securityResetNoticeFor.value)
    }

    @Test
    fun a_stale_or_repeated_report_changes_nothing() {
        allPending()
        val vm = vm(keysReady = false)

        vm.onAction(ShellNoticeAction.Shown(ShellNotice.LegacyTrustReset))
        assertEquals(ShellNotice.KeysUnavailable, vm.current.value)
        assertTrue(prefs.legacyTrustNoticePending.value)

        vm.onAction(ShellNoticeAction.Shown(ShellNotice.KeysUnavailable))
        vm.onAction(ShellNoticeAction.Shown(ShellNotice.KeysUnavailable))
        assertEquals(ShellNotice.SecurityReset, vm.current.value)
    }

    @Test
    fun only_the_pending_notices_are_queued() {
        prefs.setLegacyTrustNoticePending(true)
        val vm = vm()
        assertEquals(ShellNotice.LegacyTrustReset, vm.current.value)
        vm.onAction(ShellNoticeAction.Shown(ShellNotice.LegacyTrustReset))
        assertNull(vm.current.value)
    }

    @Test
    fun the_security_notice_is_only_for_the_account_that_signed_out() {
        prefs.setSecurityResetNoticeFor(AccountTag.of("someone-else"))
        assertNull(vm().current.value)
    }

    @Test
    fun the_next_session_repeats_only_what_was_never_shown() {
        allPending()
        val first = vm()
        first.onAction(ShellNoticeAction.Shown(ShellNotice.SecurityReset))

        // e.g. the app was closed while the trust notice was on screen.
        val next = vm()
        assertEquals(ShellNotice.LegacyTrustReset, next.current.value)
        next.onAction(ShellNoticeAction.Shown(ShellNotice.LegacyTrustReset))
        assertNull(next.current.value)
    }

    private companion object {
        const val USER = "user-1"
    }
}
