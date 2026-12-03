package com.asylo.nexa.shell

import com.asylo.nexa.data.session.FakeUiPrefs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShellNoticeViewModelTest {

    private val prefs = FakeUiPrefs()

    private fun TestScope.collect(vm: ShellNoticeViewModel): List<ShellNotice> {
        val seen = mutableListOf<ShellNotice>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.notices.toList(seen) }
        return seen
    }

    private fun allPending() {
        prefs.setSecurityResetNoticePending(true)
        prefs.setLegacyTrustNoticePending(true)
    }

    @Test
    fun nothing_is_shown_when_nothing_is_pending() = runTest {
        assertTrue(collect(ShellNoticeViewModel(keysReady = true, uiPreferences = prefs)).isEmpty())
    }

    @Test
    fun each_pending_notice_is_emitted_once_in_order() = runTest {
        allPending()
        val vm = ShellNoticeViewModel(keysReady = false, uiPreferences = prefs)

        assertEquals(
            listOf(ShellNotice.KeysUnavailable, ShellNotice.SecurityReset, ShellNotice.LegacyTrustReset),
            collect(vm),
        )
        // The screen after a rotation collects the same session-scoped ViewModel again: nothing repeats.
        assertTrue(collect(vm).isEmpty())
    }

    @Test
    fun only_the_pending_notices_are_emitted() = runTest {
        prefs.setLegacyTrustNoticePending(true)
        assertEquals(listOf(ShellNotice.LegacyTrustReset), collect(ShellNoticeViewModel(true, prefs)))
    }

    @Test
    fun each_flag_is_cleared_once_its_notice_was_shown() {
        allPending()
        val vm = ShellNoticeViewModel(keysReady = false, uiPreferences = prefs)
        assertTrue(prefs.securityResetNoticePending.value)

        vm.onAction(ShellNoticeAction.Shown(ShellNotice.KeysUnavailable))
        vm.onAction(ShellNoticeAction.Shown(ShellNotice.SecurityReset))
        assertFalse(prefs.securityResetNoticePending.value)
        assertTrue(prefs.legacyTrustNoticePending.value)

        vm.onAction(ShellNoticeAction.Shown(ShellNotice.LegacyTrustReset))
        assertFalse(prefs.legacyTrustNoticePending.value)
    }

    @Test
    fun the_next_session_repeats_only_what_was_never_shown() = runTest {
        allPending()
        val first = ShellNoticeViewModel(keysReady = true, uiPreferences = prefs)
        collect(first)
        first.onAction(ShellNoticeAction.Shown(ShellNotice.SecurityReset))

        // e.g. the app was closed while the trust notice was on screen.
        assertEquals(listOf(ShellNotice.LegacyTrustReset), collect(ShellNoticeViewModel(true, prefs)))
    }
}
