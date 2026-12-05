// FakeFeatureDependencies - Every feature dependency as an in-memory fake (no transport, no libsodium).
package com.asylo.nexa.testing

import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.data.session.CallLog
import com.asylo.nexa.data.session.FakeMessages
import com.asylo.nexa.data.session.FakeUiPrefs
import com.asylo.nexa.di.FeatureDependencies
import com.asylo.nexa.feature.chat.FakeDeviceStatus
import com.asylo.nexa.feature.chat.FakeMessagingRepository
import com.asylo.nexa.feature.chat.FakeNetworkingRepository
import com.asylo.nexa.feature.chat.FakePeerKeys
import com.asylo.nexa.feature.chat.FakeSecuritySettings
import com.asylo.nexa.feature.chat.LOCAL_ID
import com.asylo.nexa.feature.identity.FakeAccounts
import com.asylo.nexa.feature.identity.FakePeers
import com.asylo.nexa.shell.FakeMeshController
import com.asylo.nexa.shell.FakeSessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope

/**
 * [FeatureDependencies] assembled from the existing feature fakes, for Robolectric tests that render
 * real routes (through `NexaRoot` or directly) under `LocalFeatureDependencies provides ...`.
 *
 * The typed properties let a test drive the fakes (add peers, flip the session, read mesh calls).
 * The Nearby primer is marked done so signing in lands on Chats rather than the first-run primer.
 *
 * @param sessionRepository the session the shell and screens observe (Signed out by default).
 * @param deviceKey this phone's public key, as the key store reports it.
 */
class FakeFeatureDependencies(
    override val sessionRepository: SessionRepository = FakeSessionRepository(SessionState.SignedOut),
    deviceKey: ByteArray? = ByteArray(DEVICE_KEY_SIZE) { (it * 3 + 5).toByte() },
    override val appScope: CoroutineScope = MainScope(),
) : FeatureDependencies {

    val accounts = FakeAccounts()
    val peers = FakePeers()
    val messages = FakeMessages(CallLog())
    val settings = FakeSecuritySettings()
    val keys = FakePeerKeys()
    val networking = FakeNetworkingRepository()
    val messaging = FakeMessagingRepository()
    val deviceStatus = FakeDeviceStatus()
    val mesh = FakeMeshController()
    val uiPreferences = FakeUiPrefs().apply { setPermissionsPrimerDone(true) }

    override val deviceIdProvider: () -> String = { LOCAL_ID }
    override val accountRepository get() = accounts
    override val peerRepository get() = peers
    override val messageRepository get() = messages
    override val settingsRepository get() = settings
    override val identityRepository: IdentityRepository = DeviceKeyStore(keys, deviceKey)
    override val networkingRepository get() = networking
    override val messagingRepository get() = messaging
    override val deviceStatusRepository get() = deviceStatus
    override val meshController get() = mesh
    override val uiPreferencesRepository get() = uiPreferences

    /** Peer keys from [FakePeerKeys], plus this phone's own key. */
    private class DeviceKeyStore(peers: FakePeerKeys, private val deviceKey: ByteArray?) :
        IdentityRepository by peers {
        override fun getDevicePublicKey(): ByteArray? = deviceKey
        override fun getDeviceKeys(): Pair<ByteArray, ByteArray>? = deviceKey?.let { it to ByteArray(DEVICE_KEY_SIZE) }
    }

    private companion object {
        const val DEVICE_KEY_SIZE = 32
    }
}
