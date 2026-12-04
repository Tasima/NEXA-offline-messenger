package com.asylo.nexa.data.messaging

import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.data.network.dtn.DTNConfig
import com.asylo.nexa.data.network.dtn.DTNMessageState
import com.asylo.nexa.data.network.dtn.OutboundBundleRaw
import com.asylo.nexa.data.network.dtn.RelayQueueSnapshotRaw
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MessagingEngineTest {

    private val owner = MutableStateFlow<String?>("u1")
    private val mode = MutableStateFlow(MessagingSecurityMode.OPEN)
    private val store = FakeConversationStore()
    private val transport = FakeTransport()
    private val centers = mutableListOf<FakeOwnerCenter>()
    /** The owner's row for the peer: null visibility means no row. */
    private var visibility: PeerVisibility? = PeerVisibility.OPEN
    /** The key on the owner's row (the key it trusted). */
    private var accountKey: ByteArray? = TRUSTED_KEY
    /** The phone-wide key store's key, which encryption uses; [hasKey] false means none. */
    private var storeKey: ByteArray = TRUSTED_KEY.copyOf()
    private var hasKey = true
    /** Runs right after each key-store read (a handshake landing just after the engine read it). */
    private var afterKeyRead: () -> Unit = {}

    init {
        // As EnhancedMsgHandler: a signed send goes out only while the store still holds its key.
        transport.storeKey = { storeKey.takeIf { hasKey } }
    }

    private fun TestScope.engine(): MessagingEngine = engineIn(backgroundScope, UnconfinedTestDispatcher(testScheduler))

    private fun engineIn(scope: CoroutineScope, io: TestDispatcher) = MessagingEngine(
        deviceId = { LOCAL_DEVICE },
        activeOwner = owner,
        store = store,
        transport = transport,
        peerDeviceKey = { storeKey.takeIf { hasKey }.also { afterKeyRead() } },
        peerRecord = { peer, ownerId ->
            visibility?.let { PeerProfile(peer, null, null, 0L, it, null, accountKey, null, null, ownerId, 0L, 0L) }
        },
        securityMode = mode,
        centerFactory = { id -> FakeOwnerCenter(id).also { centers += it } },
        appScope = scope,
        ioDispatcher = io,
        clock = { 1_234L },
    )

    private fun failure(result: SendResult): SendFailure = (result as SendResult.Failed).reason

    @Test
    fun sendText_persistsOutgoingUnderTheBundleId() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        transport.nextBundleId = "bundle-42"

        val result = engine.sendText(PEER, "hello")

        assertEquals(SendResult.Sent("bundle-42"), result)
        assertEquals(1, transport.sentOpen.size)
        val saved = centers.single().saved.single()
        assertEquals("bundle-42", saved.messageId)
        assertEquals(PEER, saved.receiverId)
        assertEquals(0, saved.payloadType)
        assertEquals(1_234L, saved.timestamp)
        assertEquals("hello", String(saved.content, Charsets.UTF_8))
    }

    @Test
    fun sendText_storesTheBundleCreationTimeSoTheRelayWindowIsDtns() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        transport.nextBundleId = "queued"
        transport.snapshot = RelayQueueSnapshotRaw(own = listOf(OutboundBundleRaw("queued", PEER, 1_250L, DTNMessageState.PENDING, 0)))
        transport.stateOnSend = DTNMessageState.PENDING

        engine.sendText(PEER, "hi")
        val saved = centers.single().saved.single()
        assertEquals(1_250L, saved.timestamp)

        store.messages += saved
        val shown = engine.observeConversation(PEER).first().single()
        assertEquals(1_250L + DTNConfig.STORE_AND_FORWARD_TTL_MS, shown.relayWindowEndsAt)
    }

    @Test
    fun sendText_noOwner_isNoSession() = runTest(UnconfinedTestDispatcher()) {
        owner.value = null
        val result = engine().sendText(PEER, "x")
        assertEquals(SendFailure.NO_SESSION, failure(result))
        assertTrue(transport.sentOpen.isEmpty())
    }

    @Test
    fun sendText_blockedPeer_isPeerBlocked() = runTest(UnconfinedTestDispatcher()) {
        visibility = PeerVisibility.BLOCKED
        assertEquals(SendFailure.PEER_BLOCKED, failure(engine().sendText(PEER, "x")))
        assertTrue(transport.sentOpen.isEmpty())
    }

    @Test
    fun sendText_requireTrusted_untrustedPeer_isRecipientNotTrusted() = runTest(UnconfinedTestDispatcher()) {
        mode.value = MessagingSecurityMode.REQUIRE_TRUSTED
        visibility = PeerVisibility.OPEN
        assertEquals(SendFailure.RECIPIENT_NOT_TRUSTED, failure(engine().sendText(PEER, "x")))
        assertTrue(transport.sentSigned.isEmpty())
    }

    @Test
    fun sendText_requireTrusted_missingKey_isNoPeerKey() = runTest(UnconfinedTestDispatcher()) {
        mode.value = MessagingSecurityMode.REQUIRE_TRUSTED
        visibility = PeerVisibility.TRUSTED
        hasKey = false
        assertEquals(SendFailure.NO_PEER_KEY, failure(engine().sendText(PEER, "x")))
        assertTrue(transport.sentSigned.isEmpty())
    }

    @Test
    fun sendText_requireTrusted_trustedWithKey_sendsSigned() = runTest(UnconfinedTestDispatcher()) {
        mode.value = MessagingSecurityMode.REQUIRE_TRUSTED
        visibility = PeerVisibility.TRUSTED
        val result = engine().sendText(PEER, "secret")
        assertEquals(SendResult.Sent("bundle-1"), result)
        assertEquals(1, transport.sentSigned.size)
        assertTrue(transport.sentOpen.isEmpty())
        // Encrypted to the key that passed the trust check.
        assertArrayEquals(TRUSTED_KEY, transport.signedKeys.single())
    }

    @Test
    fun sendText_requireTrusted_keySwappedAfterTheCheck_isNeverEncryptedToTheNewKey() = runTest(UnconfinedTestDispatcher()) {
        mode.value = MessagingSecurityMode.REQUIRE_TRUSTED
        visibility = PeerVisibility.TRUSTED
        // A handshake stores another key right after the engine read the store for its check.
        afterKeyRead = { storeKey = OTHER_KEY }

        assertEquals(SendFailure.RECIPIENT_NOT_TRUSTED, failure(engine().sendText(PEER, "secret")))
        // The transport was handed the checked key, not the one the store holds by then, and
        // refused it; nothing was sent or stored.
        assertArrayEquals(TRUSTED_KEY, transport.signedKeys.single())
        assertTrue(transport.sent.isEmpty())
        assertTrue(centers.single().saved.isEmpty())
    }

    @Test
    fun sendText_requireTrusted_storeKeyIsNotTheTrustedKey_isRecipientNotTrusted() = runTest(UnconfinedTestDispatcher()) {
        // The row was trusted for K1; a handshake while signed out put K2 in the phone-wide store.
        mode.value = MessagingSecurityMode.REQUIRE_TRUSTED
        visibility = PeerVisibility.TRUSTED
        storeKey = OTHER_KEY
        assertEquals(SendFailure.RECIPIENT_NOT_TRUSTED, failure(engine().sendText(PEER, "x")))
        assertTrue(transport.sentSigned.isEmpty())
        assertTrue(transport.sentOpen.isEmpty())
    }

    @Test
    fun sendText_requireTrusted_trustedRowWithoutAKey_isRecipientNotTrusted() = runTest(UnconfinedTestDispatcher()) {
        mode.value = MessagingSecurityMode.REQUIRE_TRUSTED
        visibility = PeerVisibility.TRUSTED
        accountKey = null
        assertEquals(SendFailure.RECIPIENT_NOT_TRUSTED, failure(engine().sendText(PEER, "x")))
        assertTrue(transport.sentSigned.isEmpty())
    }

    @Test
    fun sendText_openMode_ignoresTheTrustedKey() = runTest(UnconfinedTestDispatcher()) {
        visibility = PeerVisibility.TRUSTED
        storeKey = OTHER_KEY
        assertEquals(SendResult.Sent("bundle-1"), engine().sendText(PEER, "x"))
        assertEquals(1, transport.sentOpen.size)
    }

    @Test
    fun sendText_transportFailure_mapsByMode() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        transport.nextBundleId = null
        assertEquals(SendFailure.UNKNOWN, failure(engine.sendText(PEER, "x")))

        mode.value = MessagingSecurityMode.REQUIRE_TRUSTED
        visibility = PeerVisibility.TRUSTED
        assertEquals(SendFailure.ENCRYPTION_UNAVAILABLE, failure(engine.sendText(PEER, "x")))
        assertTrue(centers.single().saved.isEmpty())
    }

    @Test
    fun sendText_dtnPolicyBackstop_isNotPersisted() = runTest(UnconfinedTestDispatcher()) {
        transport.stateOnSend = DTNMessageState.FAILED
        val result = engine().sendText(PEER, "x")
        assertTrue(result is SendResult.Failed)
        assertTrue(centers.single().saved.isEmpty())
    }

    @Test
    fun observeConversation_decodesBothTextPayloadTypes() = runTest(UnconfinedTestDispatcher()) {
        store.messages += stored("out-1", LOCAL_DEVICE, PEER, "sent text", 10, payloadType = 0)
        store.messages += stored("in-1", PEER, LOCAL_DEVICE, "received text", 20, payloadType = 1)
        store.messages += stored("bin-1", PEER, LOCAL_DEVICE, "binary", 30, payloadType = 5)
        transport.deliveryStatus.value = mapOf("out-1" to DTNMessageState.DELIVERED)

        val messages = engine().observeConversation(PEER, limit = 50).first()

        assertEquals(listOf("out-1", "in-1", "bin-1"), messages.map { it.id })
        assertEquals("sent text", messages[0].body)
        assertEquals(DeliveryState.DELIVERED, messages[0].delivery)
        assertEquals("received text", messages[1].body)
        assertNull(messages[1].delivery)
        assertNull(messages[2].body)
        assertEquals(50, store.lastLimit)
    }

    @Test
    fun observeConversation_signedOut_isEmpty() = runTest(UnconfinedTestDispatcher()) {
        owner.value = null
        store.messages += stored("in-1", PEER, LOCAL_DEVICE, "x", 20, payloadType = 1)
        assertTrue(engine().observeConversation(PEER).first().isEmpty())
    }

    @Test
    fun observeConversationSummaries_newestFirst() = runTest(UnconfinedTestDispatcher()) {
        store.messages += stored("a", LOCAL_DEVICE, "p1", "old", 10, payloadType = 0)
        store.messages += stored("b", "p2", LOCAL_DEVICE, "new", 50, payloadType = 1)
        val summaries = engine().observeConversationSummaries().first()
        assertEquals(listOf("p2", "p1"), summaries.map { it.peerDeviceId })
    }

    @Test
    fun ownerChanges_detachThePreviousCentre() = runTest(UnconfinedTestDispatcher()) {
        engine()
        val first = centers.single()
        assertEquals("u1", first.owner)

        owner.value = null
        assertEquals(1, first.detachCount)
        assertEquals(1, centers.size)

        owner.value = "u2"
        assertEquals(2, centers.size)
        assertEquals("u2", centers.last().owner)
        assertEquals(0, centers.last().detachCount)
    }

    // --- relayQueue: owner-scoped (every account on the phone shares the device id) ---

    private fun queued(vararg ids: String, carrying: Int = 0) = RelayQueueSnapshotRaw(
        own = ids.map { OutboundBundleRaw(it, PEER, 1_000L, DTNMessageState.PENDING, 0) },
        carryingForOthers = carrying,
    )

    @Test
    fun relayQueue_listsOnlyBundlesTheActiveOwnerSent() = runTest(UnconfinedTestDispatcher()) {
        store.messages += stored("mine", LOCAL_DEVICE, PEER, "a", 1_000, payloadType = 0, owner = "u1")
        store.messages += stored("ghost", LOCAL_DEVICE, PEER, "b", 1_000, payloadType = 0, owner = "u2")
        store.messages += stored("incoming", PEER, LOCAL_DEVICE, "c", 1_000, payloadType = 1, owner = "u1")
        transport.snapshot = queued("mine", "ghost", "incoming", "unknown", carrying = 1)

        val queue = engine().relayQueue.first()

        assertEquals(listOf("mine"), queue.own.map { it.bundleId })
        assertEquals(4, queue.carryingForOthers)
    }

    @Test
    fun relayQueue_loadsSentMessagesOncePerOwnerWithinTwiceTheTtl() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        transport.snapshot = queued("bundle-1")
        engine.relayQueue.first()
        engine.sendText(PEER, "x")
        transport.deliveryStatus.value = mapOf("bundle-1" to DTNMessageState.PENDING)
        engine.relayQueue.first()

        assertEquals(listOf("u1" to 1_234L - 2 * DTNConfig.STORE_AND_FORWARD_TTL_MS), store.outgoingLookups)
    }

    @Test
    fun relayQueue_addsWhatThisOwnerSendsWithoutReloading() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        transport.nextBundleId = "fresh"
        transport.snapshot = queued("fresh")
        assertTrue(engine.relayQueue.first().own.isEmpty())

        engine.sendText(PEER, "hi")

        assertEquals(listOf("fresh"), engine.relayQueue.first().own.map { it.bundleId })
        assertEquals(1, store.outgoingLookups.size)
    }

    @Test
    fun relayQueue_ownerChange_movesThePreviousOwnersBundlesToCarried() = runTest(UnconfinedTestDispatcher()) {
        store.messages += stored("u1-msg", LOCAL_DEVICE, PEER, "a", 1_000, payloadType = 0, owner = "u1")
        store.messages += stored("u2-msg", LOCAL_DEVICE, PEER, "b", 1_000, payloadType = 0, owner = "u2")
        transport.snapshot = queued("u1-msg", "u2-msg")
        val engine = engine()
        assertEquals(listOf("u1-msg"), engine.relayQueue.first().own.map { it.bundleId })

        owner.value = "u2"
        assertEquals(listOf("u2-msg"), engine.relayQueue.first().own.map { it.bundleId })
        assertEquals(1, engine.relayQueue.first().carryingForOthers)

        owner.value = null
        val signedOut = engine.relayQueue.first()
        assertTrue(signedOut.own.isEmpty())
        assertEquals(2, signedOut.carryingForOthers)
    }

    @Test
    fun relayQueue_failedLookup_failsClosed() = runTest(UnconfinedTestDispatcher()) {
        store.messages += stored("mine", LOCAL_DEVICE, PEER, "a", 1_000, payloadType = 0, owner = "u1")
        store.outgoingFailure = IllegalStateException("db closed")
        transport.snapshot = queued("mine")

        val queue = engine().relayQueue.first()

        assertTrue(queue.own.isEmpty())
        assertEquals(1, queue.carryingForOthers)
    }

    @Test
    fun relayQueue_sendFromAPreviousOwner_isNotCountedAsTheNewOwners() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        transport.snapshot = queued("bundle-1")
        engine.sendText(PEER, "x")
        owner.value = "u2"

        assertTrue(engine.relayQueue.first().own.isEmpty())
    }

    private companion object {
        val TRUSTED_KEY = ByteArray(32) { 1 }
        val OTHER_KEY = ByteArray(32) { 2 }
    }
}
