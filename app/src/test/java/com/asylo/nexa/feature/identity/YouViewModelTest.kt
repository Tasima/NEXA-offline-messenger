package com.asylo.nexa.feature.identity

import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class YouViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val deviceId = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"
    private val identity = FakeIdentity()
    private val images = FakeImages()
    private val accounts = FakeAccounts(UserEntity(id = "user-1", username = "amara", passwordHash = "h"))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Harness(val vm: YouViewModel, val events: MutableList<YouEvent>)

    private fun TestScope.start(session: FakeSession = FakeSession()): Harness {
        val vm = YouViewModel(session, accounts, identity, { deviceId }, images, ioDispatcher = dispatcher)
        val events = mutableListOf<YouEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        runCurrent()
        return Harness(vm, events)
    }

    @Test
    fun standard_account_shows_name_username_fingerprint_and_the_device_id_qr() = runTest(dispatcher) {
        val state = start().vm.state.value
        assertFalse(state.loading)
        assertFalse(state.isGhost)
        assertEquals("Amara Okafor", state.displayName)
        assertEquals("amara", state.username)
        assertEquals(KeyFingerprint.of(identity.publicKey!!).hex, state.fingerprint?.hex)
        assertFalse(state.keyMissing)
        assertTrue(state.qr is QrUi.Ready)
        assertTrue(state.canShare)
        assertEquals(listOf(deviceId), images.qrContents)
    }

    @Test
    fun username_is_not_repeated_when_it_is_the_shown_name() = runTest(dispatcher) {
        val state = start(FakeSession(localAccount(displayName = "amara"))).vm.state.value
        assertEquals("amara", state.displayName)
        assertNull(state.username)
    }

    @Test
    fun ghost_shows_no_name_photo_or_share_and_never_shares() = runTest(dispatcher) {
        val harness = start(FakeSession(localAccount(type = AccountType.GHOST, hasPhoto = true)))
        val state = harness.vm.state.value
        assertTrue(state.isGhost)
        assertNull(state.displayName)
        assertNull(state.username)
        assertNull(state.avatar)
        assertFalse(state.canShare)
        assertTrue(images.avatarCalls.isEmpty())

        harness.vm.onAction(YouAction.Share)
        runCurrent()
        assertTrue(harness.events.isEmpty())
        assertFalse(harness.vm.state.value.isSharing)
    }

    @Test
    fun missing_key_offers_set_up_and_then_shows_the_fingerprint() = runTest(dispatcher) {
        identity.publicKey = null
        val harness = start()
        assertTrue(harness.vm.state.value.keyMissing)
        assertNull(harness.vm.state.value.fingerprint)

        harness.vm.onAction(YouAction.SetUpKeys)
        runCurrent()
        val state = harness.vm.state.value
        assertEquals(1, identity.initializeCalls)
        assertFalse(state.keyMissing)
        assertFalse(state.settingUpKeys)
        assertNotNull(state.fingerprint)
        assertTrue(harness.events.isEmpty())
    }

    @Test
    fun failed_key_set_up_says_so() = runTest(dispatcher) {
        identity.publicKey = null
        identity.keyAfterInit = null
        val harness = start()
        harness.vm.onAction(YouAction.SetUpKeys)
        runCurrent()
        assertTrue(harness.vm.state.value.keyMissing)
        assertEquals(listOf(YouEvent.ShowMessage(UiText.Res(R.string.identity_you_keys_failed))), harness.events)
    }

    @Test
    fun qr_failure_shows_an_error_and_retry_makes_it_again() = runTest(dispatcher) {
        images.qr = null
        val harness = start()
        assertEquals(QrUi.Error, harness.vm.state.value.qr)
        assertFalse(harness.vm.state.value.canShare)

        images.qr = FakeImageBitmap("again")
        harness.vm.onAction(YouAction.RetryQr)
        runCurrent()
        assertTrue(harness.vm.state.value.qr is QrUi.Ready)
        assertEquals(2, images.qrContents.size)
    }

    @Test
    fun share_hands_out_the_bitmap_once_until_it_finishes() = runTest(dispatcher) {
        val harness = start()
        val bitmap = (harness.vm.state.value.qr as QrUi.Ready).bitmap
        harness.vm.onAction(YouAction.Share)
        harness.vm.onAction(YouAction.Share)
        runCurrent()
        assertEquals(listOf<YouEvent>(YouEvent.ShareQr(bitmap)), harness.events)
        assertTrue(harness.vm.state.value.isSharing)

        harness.vm.onAction(YouAction.ShareFinished(shared = false))
        runCurrent()
        assertFalse(harness.vm.state.value.isSharing)
        assertEquals(YouEvent.ShowMessage(UiText.Res(R.string.identity_you_share_failed)), harness.events.last())
    }

    @Test
    fun an_interrupted_share_resets_without_a_failure_message() = runTest(dispatcher) {
        val harness = start()
        harness.vm.onAction(YouAction.Share)
        runCurrent()
        assertTrue(harness.vm.state.value.isSharing)

        harness.vm.onAction(YouAction.ShareCancelled)
        runCurrent()
        assertFalse(harness.vm.state.value.isSharing)
        assertTrue(harness.events.none { it is YouEvent.ShowMessage })
    }

    @Test
    fun the_first_value_already_reflects_a_ghost_session() = runTest(dispatcher) {
        // Read before any collector runs: this is what the first frame renders.
        val vm = YouViewModel(
            FakeSession(localAccount(type = AccountType.GHOST)),
            accounts,
            identity,
            { deviceId },
            images,
            ioDispatcher = dispatcher,
        )
        val first = vm.state.value
        assertTrue(first.signedIn)
        assertTrue(first.isGhost)
        assertFalse(first.isStandard)
        assertNull(first.displayName)
    }

    @Test
    fun without_a_signed_in_account_nothing_is_shown_as_standard() = runTest(dispatcher) {
        val session = FakeSession()
        val harness = start(session)
        assertTrue(harness.vm.state.value.isStandard)

        session.session.value = SessionState.SignedOut
        runCurrent()
        val state = harness.vm.state.value
        assertFalse(state.signedIn)
        assertFalse(state.isStandard)
        assertFalse(state.canShare)
        assertNull(state.displayName)

        harness.vm.onAction(YouAction.Share)
        runCurrent()
        assertTrue(harness.events.isEmpty())
    }

    @Test
    fun standard_photo_is_decoded_and_read_again_on_refresh() = runTest(dispatcher) {
        accounts.current = accounts.current!!.copy(profilePicture = byteArrayOf(9, 9))
        val harness = start(FakeSession(localAccount(hasPhoto = true)))
        assertNotNull(harness.vm.state.value.avatar)
        assertEquals(1, images.avatarCalls.size)

        harness.vm.onAction(YouAction.Refresh)
        runCurrent()
        assertEquals(2, images.avatarCalls.size)
    }

    @Test
    fun no_photo_means_the_identicon() = runTest(dispatcher) {
        val state = start().vm.state.value
        assertNull(state.avatar)
        assertTrue(images.avatarCalls.isEmpty())
    }
}
