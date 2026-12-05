package com.asylo.nexa.feature.identity.profile

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.ProfileUpdateResult
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.identity.FakeAccounts
import com.asylo.nexa.feature.identity.FakeIdentity
import com.asylo.nexa.feature.identity.FakeImages
import com.asylo.nexa.feature.identity.FakeNetworking
import com.asylo.nexa.feature.identity.FakeSession
import com.asylo.nexa.feature.identity.localAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileEditViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val session = FakeSession(localAccount(hasPhoto = true))
    private val accounts = FakeAccounts(
        UserEntity(
            id = "user-1",
            username = "amara",
            passwordHash = "h",
            profilePicture = byteArrayOf(7),
            deviceInfo = """{"firstName":"Amara","lastName":"Okafor"}""",
        ),
    )
    private val networking = FakeNetworking()
    private val images = FakeImages()
    private val identity = FakeIdentity()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Harness(val vm: ProfileEditViewModel, val events: MutableList<ProfileEditEvent>)

    private fun TestScope.start(): Harness {
        val vm = ProfileEditViewModel(session, accounts, networking, images, identity, ioDispatcher = dispatcher)
        val events = mutableListOf<ProfileEditEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        runCurrent()
        return Harness(vm, events)
    }

    private fun TestScope.type(field: TextFieldState, text: String) {
        field.setTextAndPlaceCursorAtEnd(text)
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    @Test
    fun loads_the_stored_names_and_photo_untouched() = runTest(dispatcher) {
        val harness = start()
        val state = harness.vm.state.value
        assertFalse(state.loading)
        assertEquals("amara", harness.vm.username.text.toString())
        assertEquals("Amara", harness.vm.firstName.text.toString())
        assertEquals("Okafor", harness.vm.lastName.text.toString())
        assertNotNull(state.photo)
        assertEquals(UsernameStatus.Unchanged, state.usernameStatus)
        assertFalse(state.dirty)
        assertFalse(state.canSave)
    }

    @Test
    fun an_unreadable_account_cannot_be_edited_so_its_names_are_never_wiped() = runTest(dispatcher) {
        accounts.current = null
        val harness = start()
        type(harness.vm.lastName, "O.")
        harness.vm.onAction(ProfileEditAction.Save)
        runCurrent()
        assertTrue(harness.vm.state.value.loadFailed)
        assertFalse(harness.vm.state.value.canSave)
        assertTrue(accounts.updates.isEmpty())
        assertEquals(
            listOf<ProfileEditEvent>(ProfileEditEvent.ShowMessage(UiText.Res(R.string.identity_profile_load_failed))),
            harness.events,
        )
    }

    @Test
    fun ghost_gets_no_form() = runTest(dispatcher) {
        session.session.value = com.asylo.nexa.core.domain.model.SessionState.SignedIn(localAccount(type = AccountType.GHOST))
        val state = start().vm.state.value
        assertTrue(state.isGhost)
        assertFalse(state.loading)
    }

    @Test
    fun a_new_username_is_checked_after_the_debounce_excluding_the_own_account() = runTest(dispatcher) {
        val harness = start()
        type(harness.vm.username, "amara2")
        assertEquals(UsernameStatus.Checking, harness.vm.state.value.usernameStatus)
        assertFalse(harness.vm.state.value.canSave)

        advanceTimeBy(ProfileEditViewModel.USERNAME_DEBOUNCE_MS + 1)
        runCurrent()
        assertEquals(listOf("amara2" to "user-1"), session.checked)
        assertEquals(UsernameStatus.Available, harness.vm.state.value.usernameStatus)
        assertTrue(harness.vm.state.value.canSave)
    }

    @Test
    fun a_taken_name_blocks_saving() = runTest(dispatcher) {
        session.usernameCheck = UsernameCheck.Taken
        val harness = start()
        type(harness.vm.username, "ben")
        advanceTimeBy(ProfileEditViewModel.USERNAME_DEBOUNCE_MS + 1)
        runCurrent()
        assertEquals(UsernameStatus.Taken, harness.vm.state.value.usernameStatus)
        assertFalse(harness.vm.state.value.canSave)
    }

    @Test
    fun invalid_names_fail_locally_without_a_check() = runTest(dispatcher) {
        val harness = start()
        type(harness.vm.username, "  ")
        assertEquals(UsernameStatus.Blank, harness.vm.state.value.usernameStatus)
        type(harness.vm.username, "ghost-abc")
        assertEquals(UsernameStatus.Reserved, harness.vm.state.value.usernameStatus)
        type(harness.vm.username, "a".repeat(33))
        assertEquals(UsernameStatus.TooLong, harness.vm.state.value.usernameStatus)
        advanceTimeBy(1_000)
        runCurrent()
        assertTrue(session.checked.isEmpty())
    }

    @Test
    fun a_name_that_reads_as_a_ghost_handle_blocks_saving() = runTest(dispatcher) {
        val harness = start()
        type(harness.vm.firstName, "ghost-12")
        assertTrue(harness.vm.state.value.nameReserved)
        assertTrue(harness.vm.state.value.dirty)
        assertFalse(harness.vm.state.value.canSave)
    }

    @Test
    fun save_writes_the_profile_then_refreshes_the_advertised_name_and_the_session() = runTest(dispatcher) {
        val log = accounts.log
        networking.log = log
        session.log = log
        val harness = start()
        type(harness.vm.firstName, " Amarachi ")
        type(harness.vm.lastName, "")
        harness.vm.onAction(ProfileEditAction.Save)
        runCurrent()

        assertEquals(listOf("amara", "Amarachi", null, null), accounts.updates.single())
        assertEquals(listOf("update", "refreshName", "refreshAccount"), log)
        assertTrue(harness.vm.state.value.saved)
        assertFalse(harness.vm.state.value.canSave)
        // Success is state (the route closes from `saved`), so a rotation can't lose it.
        assertTrue(harness.events.isEmpty())
    }

    @Test
    fun a_name_taken_at_save_time_marks_the_field() = runTest(dispatcher) {
        accounts.updateResult = ProfileUpdateResult.UsernameTaken
        val harness = start()
        type(harness.vm.lastName, "O.")
        harness.vm.onAction(ProfileEditAction.Save)
        runCurrent()
        val state = harness.vm.state.value
        assertEquals(UsernameStatus.Taken, state.usernameStatus)
        assertFalse(state.saving)
        assertFalse(state.saved)
        assertEquals(0, networking.refreshNameCalls)
    }

    @Test
    fun a_failed_save_says_so() = runTest(dispatcher) {
        accounts.updateResult = ProfileUpdateResult.Failure
        val harness = start()
        type(harness.vm.lastName, "O.")
        harness.vm.onAction(ProfileEditAction.Save)
        runCurrent()
        assertEquals(
            listOf<ProfileEditEvent>(ProfileEditEvent.ShowMessage(UiText.Res(R.string.identity_profile_save_failed))),
            harness.events,
        )
        assertTrue(harness.vm.state.value.canSave)
    }

    @Test
    fun a_picked_photo_is_processed_and_saved() = runTest(dispatcher) {
        val harness = start()
        harness.vm.onAction(ProfileEditAction.PhotoPicked("content://media/1"))
        runCurrent()
        assertEquals(listOf("content://media/1"), images.pickedUris)
        assertEquals(images.processed!!.preview, harness.vm.state.value.photo)
        assertTrue(harness.vm.state.value.dirty)

        harness.vm.onAction(ProfileEditAction.Save)
        runCurrent()
        assertArrayEquals(images.processed!!.jpeg, accounts.updates.single()[3] as ByteArray)
    }

    @Test
    fun an_unusable_photo_says_so_and_changes_nothing() = runTest(dispatcher) {
        images.processed = null
        val harness = start()
        harness.vm.onAction(ProfileEditAction.PhotoPicked("content://media/2"))
        runCurrent()
        assertFalse(harness.vm.state.value.dirty)
        assertFalse(harness.vm.state.value.photoProcessing)
        assertEquals(
            listOf<ProfileEditEvent>(ProfileEditEvent.ShowMessage(UiText.Res(R.string.identity_profile_photo_failed))),
            harness.events,
        )
    }

    @Test
    fun back_with_changes_asks_before_discarding() = runTest(dispatcher) {
        val harness = start()
        type(harness.vm.lastName, "O.")
        harness.vm.onAction(ProfileEditAction.Back)
        runCurrent()
        assertTrue(harness.vm.state.value.showDiscardDialog)
        harness.vm.onAction(ProfileEditAction.DismissDiscard)
        runCurrent()
        assertFalse(harness.vm.state.value.showDiscardDialog)
        assertTrue(harness.events.isEmpty())

        harness.vm.onAction(ProfileEditAction.Back)
        harness.vm.onAction(ProfileEditAction.ConfirmDiscard)
        runCurrent()
        assertEquals(listOf<ProfileEditEvent>(ProfileEditEvent.Close), harness.events)
    }

    @Test
    fun the_avatar_seed_is_this_phones_key_as_on_the_you_tab() = runTest(dispatcher) {
        val harness = start()
        assertEquals(KeyFingerprint.of(checkNotNull(identity.publicKey)).hex, harness.vm.state.value.avatarKeyHex)
    }

    @Test
    fun without_a_device_key_there_is_no_identicon_seed() = runTest(dispatcher) {
        identity.publicKey = null
        val harness = start()
        assertFalse(harness.vm.state.value.loading)
        assertEquals(null, harness.vm.state.value.avatarKeyHex)
    }

    @Test
    fun back_without_changes_just_closes() = runTest(dispatcher) {
        val harness = start()
        harness.vm.onAction(ProfileEditAction.Back)
        runCurrent()
        assertFalse(harness.vm.state.value.showDiscardDialog)
        assertEquals(listOf<ProfileEditEvent>(ProfileEditEvent.Close), harness.events)
    }
}
