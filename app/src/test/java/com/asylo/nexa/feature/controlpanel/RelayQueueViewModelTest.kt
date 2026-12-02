package com.asylo.nexa.feature.controlpanel

import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.OutboundBundleInfo
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.networking.FakeMessaging
import com.asylo.nexa.feature.networking.FakeNetworkingRepository
import com.asylo.nexa.feature.networking.PeerLabels
import com.asylo.nexa.feature.networking.outgoingMessage
import com.asylo.nexa.feature.networking.profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RelayQueueViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val hour = 3_600_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun bundle(id: String, to: String, createdAt: Long, state: DeliveryState = DeliveryState.QUEUED, tried: Int = 0) =
        OutboundBundleInfo(id, to, createdAt, createdAt + hour, state, tried)

    @Test
    fun maps_own_bundles_oldest_first_with_contact_names_and_the_carried_count() = runTest(dispatcher) {
        val messaging = FakeMessaging()
        val net = FakeNetworkingRepository()
        net.peerContacts.value = mapOf("d1" to profile("d1", "Thandi"))
        val vm = RelayQueueViewModel(messaging, net)
        backgroundScope.launch { vm.state.collect { } }
        assertTrue(vm.state.value.isLoading)
        assertFalse(vm.state.value.isEmpty)

        runCurrent()
        assertTrue(vm.state.value.isEmpty)

        messaging.queueOwn(
            RelayQueueSnapshot(
                own = listOf(bundle("new", "d2", createdAt = 2_000L), bundle("old", "d1", createdAt = 1_000L, DeliveryState.FORWARDED, tried = 2)),
                carryingForOthers = 3,
            ),
        )
        runCurrent()
        val state = vm.state.value
        assertEquals(listOf("old", "new"), state.own.map { it.bundleId })
        assertEquals(UiText.Raw("Thandi"), state.own[0].to.title)
        assertEquals(DeliveryIndicator.Forwarded, state.own[0].state)
        assertEquals(2, state.own[0].attemptedPeerCount)
        assertEquals(UiText.Res(R.string.nearby_peer_device, PeerLabels.deviceLabel("d2")), state.own[1].to.title)
        assertEquals(3, state.carryingForOthers)
        assertFalse(state.isEmpty)
    }

    @Test
    fun only_the_signed_in_accounts_bundles_are_listed_as_its_own() = runTest(dispatcher) {
        val messaging = FakeMessaging()
        val net = FakeNetworkingRepository()
        net.peerContacts.value = mapOf("d1" to profile("d1", "Thandi"))
        // "mine" is stored for this account. "ghost" went to the same peer from another account on
        // this phone (same device ID), "other" to a peer this account never wrote to.
        messaging.conversations.value = mapOf("d1" to listOf(outgoingMessage("mine", "d1")))
        messaging.queue.value = RelayQueueSnapshot(
            own = listOf(bundle("mine", "d1", 1_000L), bundle("ghost", "d1", 2_000L), bundle("other", "d3", 3_000L)),
            carryingForOthers = 1,
        )
        val vm = RelayQueueViewModel(messaging, net)
        backgroundScope.launch { vm.state.collect { } }
        runCurrent()
        assertEquals(listOf("mine"), vm.state.value.own.map { it.bundleId })
        assertEquals(3, vm.state.value.carryingForOthers)

        // Once this account stores the message, the bundle moves to its own list.
        messaging.conversations.value = mapOf("d1" to listOf(outgoingMessage("mine", "d1")), "d3" to listOf(outgoingMessage("other", "d3")))
        runCurrent()
        assertEquals(listOf("mine", "other"), vm.state.value.own.map { it.bundleId })
        assertEquals(2, vm.state.value.carryingForOthers)
    }

    @Test
    fun an_unreadable_history_fails_closed() = runTest(dispatcher) {
        val messaging = FakeMessaging()
        messaging.queueOwn(RelayQueueSnapshot(own = listOf(bundle("b1", "d1", 1_000L), bundle("b2", "d2", 1_000L))))
        messaging.unreadable += "d2"
        val vm = RelayQueueViewModel(messaging, FakeNetworkingRepository())
        backgroundScope.launch { vm.state.collect { } }
        runCurrent()
        assertEquals(listOf("b1"), vm.state.value.own.map { it.bundleId })
        assertEquals(1, vm.state.value.carryingForOthers)
    }

    @Test
    fun partition_keeps_only_stored_ids_and_counts_the_rest() {
        val snapshot = RelayQueueSnapshot(own = listOf(bundle("a", "d1", 0L), bundle("b", "d1", 0L)), carryingForOthers = 4)
        assertEquals(RelayQueueSnapshot(listOf(bundle("a", "d1", 0L)), 5), OwnRelayQueue.partition(snapshot, setOf("a", "zzz")))
        assertEquals(RelayQueueSnapshot(emptyList(), 6), OwnRelayQueue.partition(snapshot, emptySet()))
    }

    @Test
    fun ring_progress_uses_the_bundle_timestamp_over_the_one_hour_window() {
        val created = 10_000L
        assertEquals(0f, RelayQueueMapper.consumed(created, created + hour, created), 0f)
        assertEquals(0.3f, RelayQueueMapper.consumed(created, created + hour, created + 18 * 60_000L), 0.0001f)
        assertEquals(1f, RelayQueueMapper.consumed(created, created + hour, created + 2 * hour), 0f)
        assertEquals(0f, RelayQueueMapper.consumed(created, created + hour, created - 5_000L), 0f)
        assertEquals(1f, RelayQueueMapper.consumed(created, created, created), 0f)
    }

    @Test
    fun minutes_left_round_up_and_the_window_closes_after_an_hour() {
        val ends = hour
        assertEquals(42, RelayQueueMapper.minutesLeft(ends, ends - 41 * 60_000L - 1))
        assertEquals(1, RelayQueueMapper.minutesLeft(ends, ends - 1))
        assertEquals(0, RelayQueueMapper.minutesLeft(ends, ends + 1))

        val queued = RelayQueueMapper.map(RelayQueueSnapshot(own = listOf(bundle("b", "d", 0L))), emptyMap()).own.single()
        assertTrue(RelayQueueMapper.isWindowOpen(queued, hour - 1))
        assertFalse(RelayQueueMapper.isWindowOpen(queued, hour))
        assertTrue(RelayQueueMapper.isWindowOpen(queued.copy(state = DeliveryIndicator.Forwarded), hour - 1))
        assertFalse(RelayQueueMapper.isWindowOpen(queued.copy(state = DeliveryIndicator.Expired), 0L))
        assertEquals(DeliveryIndicator.Unknown, RelayQueueMapper.indicatorOf(DeliveryState.UNKNOWN))
    }
}
