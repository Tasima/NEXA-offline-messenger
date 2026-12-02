package com.asylo.nexa.feature.identity.profile

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.PasswordChangeResult
import com.asylo.nexa.core.domain.util.UsernamePolicy
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.identity.FakeAccounts
import com.asylo.nexa.feature.identity.FakeSession
import com.asylo.nexa.feature.identity.localAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChangePasswordViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val accounts = FakeAccounts()
    private val tooShort = UiText.Plural(
        R.plurals.identity_password_too_short,
        UsernamePolicy.MIN_PASSWORD_LENGTH,
        UsernamePolicy.MIN_PASSWORD_LENGTH,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Harness(val vm: ChangePasswordViewModel, val events: MutableList<ChangePasswordEvent>)

    private fun TestScope.start(session: FakeSession = FakeSession()): Harness {
        val vm = ChangePasswordViewModel(session, accounts)
        val events = mutableListOf<ChangePasswordEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        runCurrent()
        return Harness(vm, events)
    }

    private fun TestScope.type(field: TextFieldState, text: String) {
        field.setTextAndPlaceCursorAtEnd(text)
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private fun TestScope.fill(vm: ChangePasswordViewModel, current: String, new: String, confirm: String = new) {
        type(vm.currentPassword, current)
        type(vm.newPassword, new)
        type(vm.confirmPassword, confirm)
    }

    @Test
    fun empty_fields_get_errors_under_each_field() = runTest(dispatcher) {
        val harness = start()
        harness.vm.onAction(ChangePasswordAction.Submit)
        val state = harness.vm.state.value
        assertEquals(UiText.Res(R.string.identity_password_current_required), state.currentError)
        assertEquals(tooShort, state.newError)
        assertNull(state.confirmError)
        assertTrue(accounts.passwordChanges.isEmpty())
    }

    @Test
    fun a_mismatch_is_shown_under_the_confirm_field() = runTest(dispatcher) {
        val harness = start()
        fill(harness.vm, "old-pass", "new-pass1", "new-pass2")
        harness.vm.onAction(ChangePasswordAction.Submit)
        assertEquals(UiText.Res(R.string.identity_password_mismatch), harness.vm.state.value.confirmError)
        assertTrue(accounts.passwordChanges.isEmpty())
    }

    @Test
    fun passwords_are_passed_exactly_as_typed_and_cleared_after_success() = runTest(dispatcher) {
        val harness = start()
        fill(harness.vm, " old pass ", " new pass1 ")
        harness.vm.onAction(ChangePasswordAction.Submit)
        runCurrent()
        assertEquals(listOf(" old pass " to " new pass1 "), accounts.passwordChanges)
        assertTrue(harness.vm.state.value.done)
        assertEquals("", harness.vm.newPassword.text.toString())
        // Success is state (the route closes from `done`), so a rotation can't lose it.
        assertTrue(harness.events.isEmpty())
    }

    @Test
    fun a_wrong_current_password_marks_the_current_field_until_it_is_edited() = runTest(dispatcher) {
        accounts.passwordResult = PasswordChangeResult.IncorrectPassword
        val harness = start()
        fill(harness.vm, "wrong-one", "new-pass1")
        harness.vm.onAction(ChangePasswordAction.Submit)
        runCurrent()
        assertEquals(UiText.Res(R.string.identity_password_incorrect), harness.vm.state.value.currentError)

        type(harness.vm.currentPassword, "wrong-on")
        assertNull(harness.vm.state.value.currentError)
    }

    @Test
    fun repository_results_map_to_fields_or_messages() = runTest(dispatcher) {
        accounts.passwordResult = PasswordChangeResult.TooShort
        val harness = start()
        fill(harness.vm, "old-pass", "new-pass1")
        harness.vm.onAction(ChangePasswordAction.Submit)
        runCurrent()
        assertEquals(tooShort, harness.vm.state.value.newError)

        accounts.passwordResult = PasswordChangeResult.Failure
        harness.vm.onAction(ChangePasswordAction.Submit)
        runCurrent()
        assertEquals(
            listOf<ChangePasswordEvent>(ChangePasswordEvent.ShowMessage(UiText.Res(R.string.identity_password_failed))),
            harness.events,
        )
    }

    @Test
    fun ghost_has_no_password_to_change() = runTest(dispatcher) {
        val harness = start(FakeSession(localAccount(type = AccountType.GHOST)))
        assertTrue(harness.vm.state.value.isGhost)
        fill(harness.vm, "old-pass", "new-pass1")
        harness.vm.onAction(ChangePasswordAction.Submit)
        runCurrent()
        assertTrue(accounts.passwordChanges.isEmpty())
    }
}
