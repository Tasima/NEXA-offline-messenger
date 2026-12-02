package com.asylo.nexa.feature.onboarding.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.data.session.user
import com.asylo.nexa.feature.onboarding.ScriptedSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StandardAuthViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val session = ScriptedSession()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(create: Boolean): StandardAuthViewModel {
        val vm = StandardAuthViewModel(session, startInCreateMode = create)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        runCurrent()
        return vm
    }

    private fun TestScope.type(field: TextFieldState, text: String) {
        field.setTextAndPlaceCursorAtEnd(text)
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    @Test
    fun create_mode_checks_the_name_only_after_the_debounce() = runTest(dispatcher) {
        val vm = viewModel(create = true)
        type(vm.username, "amara")
        assertEquals(UsernameStatus.Checking, vm.state.value.usernameStatus)

        advanceTimeBy(StandardAuthViewModel.USERNAME_DEBOUNCE_MS - 1)
        runCurrent()
        assertTrue(session.checked.isEmpty())

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf("amara"), session.checked)
        assertEquals(UsernameStatus.Available, vm.state.value.usernameStatus)
    }

    @Test
    fun a_new_keystroke_cancels_the_pending_check() = runTest(dispatcher) {
        val vm = viewModel(create = true)
        type(vm.username, "am")
        advanceTimeBy(200)
        type(vm.username, "amara ")
        advanceTimeBy(StandardAuthViewModel.USERNAME_DEBOUNCE_MS + 1)
        runCurrent()
        // Only the settled, trimmed name was looked up.
        assertEquals(listOf("amara"), session.checked)
    }

    @Test
    fun reserved_and_too_long_names_are_answered_locally() = runTest(dispatcher) {
        val vm = viewModel(create = true)
        type(vm.username, "Ghost-abc")
        assertEquals(UsernameStatus.Reserved, vm.state.value.usernameStatus)
        type(vm.username, "x".repeat(33))
        assertEquals(UsernameStatus.Invalid, vm.state.value.usernameStatus)
        advanceTimeBy(1_000)
        runCurrent()
        assertTrue(session.checked.isEmpty())
    }

    @Test
    fun taken_and_failed_lookups_map_to_their_status() = runTest(dispatcher) {
        session.checkAnswer = { if (it == "amara") UsernameCheck.Taken else throw IllegalStateException("db") }
        val vm = viewModel(create = true)
        type(vm.username, "amara")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(UsernameStatus.Taken, vm.state.value.usernameStatus)
        type(vm.username, "kofi")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(UsernameStatus.CheckFailed, vm.state.value.usernameStatus)
    }

    @Test
    fun sign_in_mode_never_checks_availability() = runTest(dispatcher) {
        val vm = viewModel(create = false)
        type(vm.username, "amara")
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(UsernameStatus.Idle, vm.state.value.usernameStatus)
        assertTrue(session.checked.isEmpty())
    }

    @Test
    fun sign_in_trims_the_name_but_never_the_password() = runTest(dispatcher) {
        session.signInAnswer = AuthenticationResult.Success(user("id-1", "amara"))
        val vm = viewModel(create = false)
        type(vm.username, "  amara ")
        type(vm.password, " pass word ")
        vm.onAction(StandardAuthAction.RememberMe(true))
        runCurrent()
        assertTrue(vm.state.value.canSubmit)

        vm.onAction(StandardAuthAction.Submit)
        runCurrent()
        assertEquals(listOf(ScriptedSession.Credentials("amara", " pass word ", true)), session.signIns)
        assertFalse(vm.state.value.isSubmitting)
    }

    @Test
    fun remember_me_is_off_unless_the_user_ticks_it() = runTest(dispatcher) {
        val vm = viewModel(create = true)
        assertFalse(vm.state.value.rememberMe)
        type(vm.username, "amara")
        type(vm.password, "secret1")
        type(vm.confirmPassword, "secret1")
        advanceTimeBy(400)
        vm.onAction(StandardAuthAction.Submit)
        runCurrent()
        assertEquals(listOf(ScriptedSession.Credentials("amara", "secret1", false)), session.registrations)
    }

    @Test
    fun create_validates_length_and_confirmation_before_calling_the_session() = runTest(dispatcher) {
        val vm = viewModel(create = true)
        type(vm.username, "amara")
        type(vm.password, "12345")
        type(vm.confirmPassword, "12346")
        vm.onAction(StandardAuthAction.Submit)
        runCurrent()
        val state = vm.state.value
        assertEquals(UiText.Plural(R.plurals.onboarding_auth_password_too_short, 6, 6), state.passwordError)
        assertEquals(UiText.Res(R.string.onboarding_auth_confirm_mismatch), state.confirmError)
        assertTrue(session.registrations.isEmpty())

        // Editing a field clears only its own error.
        type(vm.password, "123456")
        assertNull(vm.state.value.passwordError)
        assertEquals(UiText.Res(R.string.onboarding_auth_confirm_mismatch), vm.state.value.confirmError)
    }

    @Test
    fun a_taken_name_offers_sign_in_and_the_switch_keeps_the_name() = runTest(dispatcher) {
        session.registerAnswer = RegistrationResult.UsernameTaken
        val vm = viewModel(create = true)
        type(vm.username, "amara")
        type(vm.password, "secret1")
        type(vm.confirmPassword, "secret1")
        vm.onAction(StandardAuthAction.Submit)
        runCurrent()
        assertEquals(UsernameErrorAction.SignInInstead, vm.state.value.usernameErrorAction)
        assertEquals(UiText.Res(R.string.onboarding_auth_username_taken), vm.state.value.usernameError)

        vm.onAction(StandardAuthAction.ModeChange(StandardAuthMode.SignIn))
        runCurrent()
        assertEquals(StandardAuthMode.SignIn, vm.state.value.mode)
        assertNull(vm.state.value.usernameError)
        assertEquals("amara", vm.username.text.toString())
    }

    @Test
    fun unknown_user_and_wrong_password_land_on_their_fields() = runTest(dispatcher) {
        session.signInAnswer = AuthenticationResult.UserNotFound
        val vm = viewModel(create = false)
        type(vm.username, "amara")
        type(vm.password, "pw")
        vm.onAction(StandardAuthAction.Submit)
        runCurrent()
        assertEquals(UiText.Res(R.string.onboarding_auth_username_not_found), vm.state.value.usernameError)
        assertEquals(UsernameErrorAction.CreateInstead, vm.state.value.usernameErrorAction)

        session.signInAnswer = AuthenticationResult.InvalidCredentials
        vm.onAction(StandardAuthAction.Submit)
        runCurrent()
        assertEquals(UiText.Res(R.string.onboarding_auth_password_wrong), vm.state.value.passwordError)
    }

    @Test
    fun registration_failure_is_reported_as_a_message() = runTest(dispatcher) {
        session.registerAnswer = RegistrationResult.Failure
        val vm = viewModel(create = true)
        type(vm.username, "amara")
        type(vm.password, "secret1")
        type(vm.confirmPassword, "secret1")
        vm.onAction(StandardAuthAction.Submit)
        runCurrent()
        assertEquals(
            StandardAuthEvent.ShowMessage(UiText.Res(R.string.onboarding_auth_create_failed)),
            vm.events.first(),
        )
    }

    @Test
    fun forgot_sheet_opens_and_go_ghost_closes_it_and_navigates() = runTest(dispatcher) {
        val vm = viewModel(create = false)
        vm.onAction(StandardAuthAction.Forgot)
        runCurrent()
        assertTrue(vm.state.value.showForgotSheet)

        vm.onAction(StandardAuthAction.GoGhost)
        runCurrent()
        assertFalse(vm.state.value.showForgotSheet)
        assertEquals(StandardAuthEvent.NavigateGhost, vm.events.first())
    }
}
