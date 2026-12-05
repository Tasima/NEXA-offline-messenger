package com.asylo.nexa.data.session

import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.util.AccountTag
import com.asylo.nexa.core.domain.util.GhostHandle
import com.asylo.nexa.data.local.GhostCredentials
import com.asylo.nexa.shell.FakeMeshHost
import com.asylo.nexa.shell.NexaMeshController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionControllerTest {

    private val log = CallLog()
    private val accounts = FakeAccounts(log)
    private val settings = FakeSettings(log)
    private val identity = FakeIdentity(log)
    private val vault = FakeGhostVault()
    private val uiPrefs = FakeUiPrefs()
    private val ownerChanges = mutableListOf<String?>()
    private var signedInHooks = 0
    private var signedOutHook: suspend () -> Unit = { log += "meshStop" }
    private var legacyResets = 0
    private var legacyResetChanged = 0

    private fun TestScope.controller(): SessionController {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        return SessionController(
            accounts = accounts,
            settings = settings,
            identity = identity,
            messages = FakeMessages(log),
            peers = FakePeers(log),
            ghostStore = vault,
            uiPrefs = uiPrefs,
            deviceId = { "dev" },
            deviceFingerprint = { null },
            onActiveUserChanged = { owner ->
                ownerChanges += owner
                log += "owner:$owner"
            },
            onSignedIn = { signedInHooks++ },
            onSignedOut = { signedOutHook() },
            clearShareCache = { log += "clearShareCache" },
            resetLegacyTrust = { legacyResets++; legacyResetChanged },
            ioDispatcher = dispatcher,
            ghostSecretEncoder = { bytes -> bytes.joinToString("") { "%02x".format(it) } },
        )
    }

    private fun seed(id: String, password: String = "pw123456") {
        accounts.users[id] = user(id) to password
    }

    // --- restore / remember-me ---

    @Test
    fun restore_ignoresCurrentRowThatIsNotTheRememberedAccount() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        seed("bob")
        accounts.current = accounts.users["alice"]!!.first
        settings.rememberMe = true
        settings.rememberedId = "bob"

        val state = controller().restore()

        assertEquals("bob", (state as SessionState.SignedIn).account.userId)
        assertEquals(listOf("bob"), accounts.restoreCalls)
        assertEquals(listOf<String?>("bob"), ownerChanges)
    }

    @Test
    fun restore_reusesCurrentRowWhenItMatches() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        accounts.current = accounts.users["alice"]!!.first
        settings.rememberMe = true
        settings.rememberedId = "alice"

        val state = controller().restore()

        assertEquals("alice", (state as SessionState.SignedIn).account.userId)
        assertTrue(accounts.restoreCalls.isEmpty())
    }

    @Test
    fun restore_unknownRememberedUser_clearsAndSignsOut() = runTest(UnconfinedTestDispatcher()) {
        settings.rememberMe = true
        settings.rememberedId = "ghost-of-the-past"

        val controller = controller()
        assertEquals(SessionState.SignedOut, controller.restore())
        assertNull(settings.rememberedId)
        assertNull(controller.activeUserId.value)
    }

    @Test
    fun restore_toSignedOut_stopsAMeshAStickyRestartStartedForThePersistedOwner() = runTest(UnconfinedTestDispatcher()) {
        // The process died while alice was signed in without remember-me; the service restarted.
        settings.activeId = "alice"
        val controller = controller()

        assertEquals(SessionState.SignedOut, controller.restore())

        assertEquals(listOf("meshStop", "owner:null"), log.calls)
        assertNull(controller.activeUserId.value)
        assertNull(settings.activeId)
    }

    @Test
    fun restore_withARememberedAccountThatIsGone_stopsTheMeshItWasResumedFor() = runTest(UnconfinedTestDispatcher()) {
        settings.activeId = "alice"
        settings.rememberMe = true
        settings.rememberedId = "alice"
        val controller = controller()
        assertEquals("alice", controller.meshOwner())

        assertEquals(SessionState.SignedOut, controller.restore())

        assertEquals(listOf("meshStop", "owner:null"), log.calls)
        assertNull(controller.meshOwner())
    }

    @Test
    fun restore_toSignedOut_withoutAPersistedOwner_leavesTheMeshAlone() = runTest(UnconfinedTestDispatcher()) {
        assertEquals(SessionState.SignedOut, controller().restore())
        assertFalse("meshStop" in log.calls)
    }

    @Test
    fun meshOwner_beforeRestore_isThePersistedOwnerOnlyIfRestoreWillSignItIn() = runTest(UnconfinedTestDispatcher()) {
        settings.activeId = "alice"
        assertNull("remember-me off", controller().meshOwner())

        settings.rememberMe = true
        settings.rememberedId = "bob"
        assertNull("another account is remembered", controller().meshOwner())

        settings.rememberedId = "alice"
        assertEquals("alice", controller().meshOwner())
    }

    @Test
    fun meshOwner_followsSignInAndSignOut() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        val controller = controller()
        controller.restore()
        assertNull(controller.meshOwner())

        controller.signIn("alice", "pw123456", rememberMe = false)
        assertEquals("alice", controller.meshOwner())

        controller.signOut(SignOutMode.NORMAL)
        assertNull(controller.meshOwner())
    }

    @Test
    fun restore_runsLegacyTrustResetOnlyOnce() = runTest(UnconfinedTestDispatcher()) {
        controller().restore()
        controller().restore()
        assertEquals(1, legacyResets)
        assertTrue(uiPrefs.legacyTrustResetDone)
        // Nothing was reset, so there is nothing to tell.
        assertFalse(uiPrefs.legacyTrustNoticePending.value)
    }

    @Test
    fun restore_legacyTrustResetThatChangedPeers_leavesANoticePending() = runTest(UnconfinedTestDispatcher()) {
        legacyResetChanged = 2
        controller().restore()
        assertTrue(uiPrefs.legacyTrustNoticePending.value)
        assertTrue(uiPrefs.legacyTrustResetDone)
    }

    @Test
    fun restore_failedLegacyTrustReset_leavesNoNotice() = runTest(UnconfinedTestDispatcher()) {
        val failing = SessionController(
            accounts = accounts, settings = settings, identity = identity, messages = FakeMessages(log),
            peers = FakePeers(log), ghostStore = vault, uiPrefs = uiPrefs, deviceId = { "dev" },
            deviceFingerprint = { null }, onActiveUserChanged = {}, onSignedIn = {}, onSignedOut = {},
            clearShareCache = {}, resetLegacyTrust = { error("database locked") },
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        failing.restore()
        assertFalse(uiPrefs.legacyTrustNoticePending.value)
        assertFalse(uiPrefs.legacyTrustResetDone)
    }

    // --- sign-in / registration ---

    @Test
    fun signIn_failure_doesNotWriteRememberMe() = runTest(UnconfinedTestDispatcher()) {
        seed("alice", "correct-horse")
        val result = controller().signIn("alice", "wrong-pass", rememberMe = true)
        assertEquals(AuthenticationResult.InvalidCredentials, result)
        assertTrue(settings.writes.isEmpty())
        assertEquals(0, signedInHooks)
    }

    @Test
    fun signIn_success_writesRememberMeAndNeverTrimsThePassword() = runTest(UnconfinedTestDispatcher()) {
        seed("alice", " spaced pw ")
        val controller = controller()
        val result = controller.signIn("  alice ", " spaced pw ", rememberMe = true)

        assertTrue(result is AuthenticationResult.Success)
        assertEquals("alice" to " spaced pw ", accounts.authCalls.single())
        assertEquals(listOf("rememberMe=true", "remember=alice"), settings.writes)
        assertEquals("alice", controller.activeUserId.value)
        assertEquals(1, identity.initializeCount)
        assertEquals(1, signedInHooks)
    }

    @Test
    fun signIn_withDeviceKeys_isKeysReady() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        val controller = controller()
        controller.signIn("alice", "pw123456", rememberMe = false)
        assertTrue((controller.session.value as SessionState.SignedIn).account.keysReady)
    }

    @Test
    fun signIn_whenKeyInitialisationReturnsNothing_isNotKeysReady() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        identity.keys = null
        val controller = controller()

        val result = controller.signIn("alice", "pw123456", rememberMe = false)

        assertTrue(result is AuthenticationResult.Success)
        assertFalse((controller.session.value as SessionState.SignedIn).account.keysReady)
        assertEquals(1, signedInHooks)
    }

    @Test
    fun register_whenKeyInitialisationThrows_isNotKeysReadyAndKeepsItOnRefresh() = runTest(UnconfinedTestDispatcher()) {
        identity.initializeError = IllegalStateException("keystore unavailable")
        val controller = controller()

        controller.registerStandard("carol", "secret123", rememberMe = false)
        assertFalse((controller.session.value as SessionState.SignedIn).account.keysReady)

        controller.refreshAccount()
        assertFalse((controller.session.value as SessionState.SignedIn).account.keysReady)
    }

    @Test
    fun signIn_reservedGhostName_isRejectedLocally() = runTest(UnconfinedTestDispatcher()) {
        val result = controller().signIn("ghost-0123456789", "whatever", rememberMe = false)
        assertEquals(AuthenticationResult.UserNotFound, result)
        assertTrue(accounts.authCalls.isEmpty())
    }

    @Test
    fun registerStandard_withoutRememberMe_clearsRememberedUser() = runTest(UnconfinedTestDispatcher()) {
        val controller = controller()
        val result = controller.registerStandard("carol", "secret123", rememberMe = false)
        assertTrue(result is RegistrationResult.Success)
        assertEquals(listOf("rememberMe=false", "clearRemembered"), settings.writes)
        val account = (controller.session.value as SessionState.SignedIn).account
        assertEquals(AccountType.STANDARD, account.type)
    }

    // --- Ghost ---

    @Test
    fun ghost_create_writesVaultBeforeRegisteringAndRerollsTakenHandles() = runTest(UnconfinedTestDispatcher()) {
        accounts.registrationQueue += RegistrationResult.UsernameTaken
        val controller = controller()

        val result = controller.continueAsGhost(newIdentity = true)

        val account = (result as GhostResult.Ready).account
        assertEquals(AccountType.GHOST, account.type)
        assertEquals(2, vault.credentialWrites.size)
        assertTrue(vault.credentialWrites.all { GhostHandle.isGhostHandle(it) })
        val stored = vault.stored!!
        assertEquals(account.userId, stored.userId)
        assertEquals(stored.handle, account.username)
        assertTrue(settings.rememberMe)
        assertEquals(account.userId, settings.rememberedId)
        assertEquals(account.userId, controller.activeUserId.value)
    }

    @Test
    fun ghost_resume_restoresByUserId() = runTest(UnconfinedTestDispatcher()) {
        seed("ghost-user")
        vault.stored = GhostCredentials("ghost-aaaaaaaaaa", "s", "ghost-user", 1L)

        val result = controller().continueAsGhost(newIdentity = false)

        assertEquals("ghost-user", (result as GhostResult.Ready).account.userId)
        assertEquals(AccountType.GHOST, result.account.type)
        assertEquals(listOf("ghost-user"), accounts.restoreCalls)
        assertTrue(vault.credentialWrites.isEmpty())
    }

    @Test
    fun ghost_orphanedVault_isClearedAndReported() = runTest(UnconfinedTestDispatcher()) {
        vault.stored = GhostCredentials("ghost-bbbbbbbbbb", "s", null, 1L)

        val result = controller().continueAsGhost(newIdentity = false)

        assertEquals(GhostResult.Orphaned, result)
        assertNull(vault.stored)
        assertEquals(1, vault.clearCount)
    }

    @Test
    fun ghost_withoutSecureStorage_isUnavailable() = runTest(UnconfinedTestDispatcher()) {
        vault.available = false
        assertEquals(GhostResult.SecureStorageUnavailable, controller().continueAsGhost(newIdentity = true))
        assertTrue(accounts.users.isEmpty())
    }

    // --- sign-out ---

    @Test
    fun signOut_runsInTheDocumentedOrder() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        val controller = controller()
        controller.signIn("alice", "pw123456", rememberMe = true)
        log.calls.clear()

        controller.signOut(SignOutMode.NORMAL)

        assertEquals(
            listOf(
                "meshStop",
                "cleanupMessages:alice",
                "cleanupPeers:alice",
                "logout",
                "clearSession",
                "owner:null",
                "clearKeyCache",
                "clearShareCache",
            ),
            log.calls,
        )
        assertEquals(SessionState.SignedOut, controller.session.value)
        assertNull(controller.activeUserId.value)
    }

    @Test
    fun signOut_fromTrustedOnly_leavesTheSecurityResetNoticePending() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        val controller = controller()
        controller.signIn("alice", "pw123456", rememberMe = false)
        settings.setMessagingSecurityMode(MessagingSecurityMode.REQUIRE_TRUSTED)

        controller.signOut(SignOutMode.NORMAL)

        // Read before clearSession, which resets the mode to Open; tagged, never the raw user ID.
        assertEquals(MessagingSecurityMode.OPEN, settings.getMessagingSecurityMode())
        assertEquals(AccountTag.of("alice"), uiPrefs.securityResetNoticeFor.value)
    }

    @Test
    fun signOut_fromOpen_leavesNoSecurityNotice() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        val controller = controller()
        controller.signIn("alice", "pw123456", rememberMe = false)

        controller.signOut(SignOutMode.PANIC)

        assertNull(uiPrefs.securityResetNoticeFor.value)
    }

    @Test
    fun signIn_sameAccountAfterTrustedOnlySignOut_keepsTheSecurityNoticeForIt() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        val controller = controller()
        controller.signIn("alice", "pw123456", rememberMe = false)
        settings.setMessagingSecurityMode(MessagingSecurityMode.REQUIRE_TRUSTED)
        controller.signOut(SignOutMode.NORMAL)

        controller.signIn("alice", "pw123456", rememberMe = false)

        assertEquals(AccountTag.of("alice"), uiPrefs.securityResetNoticeFor.value)
    }

    @Test
    fun signIn_otherAccount_dropsTheSecurityNoticeSilently() = runTest(UnconfinedTestDispatcher()) {
        seed("alice")
        seed("bob")
        val controller = controller()
        controller.signIn("alice", "pw123456", rememberMe = false)
        settings.setMessagingSecurityMode(MessagingSecurityMode.REQUIRE_TRUSTED)
        controller.signOut(SignOutMode.NORMAL)

        controller.signIn("bob", "pw123456", rememberMe = false)

        // Bob must not learn that another account on this phone used Trusted-only.
        assertNull(uiPrefs.securityResetNoticeFor.value)
    }

    @Test
    fun restore_whileTrustedOnlyIsOn_dropsTheSecurityNotice() = runTest(UnconfinedTestDispatcher()) {
        // The notice was never shown (e.g. the app closed); then Trusted-only was turned back on.
        seed("alice")
        uiPrefs.setSecurityResetNoticeFor(AccountTag.of("alice"))
        settings.setMessagingSecurityMode(MessagingSecurityMode.REQUIRE_TRUSTED)
        settings.rememberMe = true
        settings.rememberedId = "alice"

        val state = controller().restore()

        assertTrue(state is SessionState.SignedIn)
        // "Message security is Open (not encrypted)" would be false now.
        assertNull(uiPrefs.securityResetNoticeFor.value)
    }

    @Test
    fun signOut_stopsRadiosButNeverTearsDownTheMesh() = runTest(UnconfinedTestDispatcher()) {
        val host = FakeMeshHost()
        val mesh = NexaMeshController(host, backgroundScope, UnconfinedTestDispatcher(testScheduler))
        signedOutHook = { mesh.stopForSignOut() }
        seed("alice")
        val controller = controller()
        controller.signIn("alice", "pw123456", rememberMe = false)

        controller.signOut(SignOutMode.PANIC)

        assertEquals(listOf("stopAdvertising", "stopDiscovery", "disconnectAll", "stopMessagingService"), host.calls)
        assertFalse(host.calls.any { it.contains("shutdown") || it == "stopDtn" })
        assertEquals(MeshPhase.Stopped, mesh.status.value.phase)
        assertTrue(vault.clearCount == 0)
    }
}
