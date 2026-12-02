package com.asylo.nexa.feature.identity.scanner

import com.asylo.nexa.core.permissions.PermissionStatus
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScannerViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val ownId = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"
    private val peerId = "8a1c22d4-9e0f-4b1a-a2c3-d4e5f6a7b8c9"

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.start(events: MutableList<ScannerEvent>): ScannerViewModel {
        val vm = ScannerViewModel({ ownId }, ioDispatcher = dispatcher)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        runCurrent()
        return vm
    }

    @Test
    fun a_peer_code_is_reported_once() = runTest(dispatcher) {
        val events = mutableListOf<ScannerEvent>()
        val vm = start(events)
        vm.onAction(ScannerAction.Decoded(" $peerId "))
        vm.onAction(ScannerAction.Decoded(peerId))
        runCurrent()
        assertEquals(listOf<ScannerEvent>(ScannerEvent.DeviceScanned(peerId)), events)
        assertFalse(vm.state.value.armed)
    }

    @Test
    fun a_foreign_code_says_so_and_rearms_after_two_seconds() = runTest(dispatcher) {
        val events = mutableListOf<ScannerEvent>()
        val vm = start(events)
        vm.onAction(ScannerAction.Decoded("https://example.com"))
        runCurrent()
        assertEquals(ScanStatus.NotNexa, vm.state.value.status)
        assertFalse(vm.state.value.armed)

        advanceTimeBy(ScannerViewModel.RESUME_DELAY_MS - 1)
        runCurrent()
        assertFalse(vm.state.value.armed)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(ScanStatus.Aiming, vm.state.value.status)
        assertTrue(vm.state.value.armed)
        assertTrue(events.isEmpty())
    }

    @Test
    fun only_device_id_text_counts_as_a_nexa_code() {
        assertEquals(peerId, ScannerViewModel.parseDeviceId(" $peerId "))
        assertEquals("abcdef12", ScannerViewModel.parseDeviceId("abcdef12"))
        assertEquals(null, ScannerViewModel.parseDeviceId("https://example.com/a-long-link"))
        assertEquals(null, ScannerViewModel.parseDeviceId("WIFI:S:home;T:WPA;P:secret;;"))
        assertEquals(null, ScannerViewModel.parseDeviceId("short"))
    }

    @Test
    fun the_own_code_is_recognised_in_any_case() = runTest(dispatcher) {
        val events = mutableListOf<ScannerEvent>()
        val vm = start(events)
        vm.onAction(ScannerAction.Decoded(ownId.uppercase()))
        runCurrent()
        assertEquals(ScanStatus.OwnCode, vm.state.value.status)
        assertTrue(events.isEmpty())
    }

    @Test
    fun torch_toggles() = runTest(dispatcher) {
        val vm = start(mutableListOf())
        vm.onAction(ScannerAction.ToggleTorch)
        assertTrue(vm.state.value.torchOn)
        vm.onAction(ScannerAction.ToggleTorch)
        assertFalse(vm.state.value.torchOn)
    }

    @Test
    fun camera_access_checks_the_hardware_before_the_permission() {
        assertEquals(CameraAccess.NoCamera, cameraAccessOf(hasCamera = false, status = PermissionStatus.Granted))
        assertEquals(CameraAccess.Granted, cameraAccessOf(true, PermissionStatus.Granted))
        assertEquals(CameraAccess.NotRequested, cameraAccessOf(true, PermissionStatus.NotRequested))
        assertEquals(CameraAccess.Denied, cameraAccessOf(true, PermissionStatus.Denied))
        assertEquals(CameraAccess.PermanentlyDenied, cameraAccessOf(true, PermissionStatus.PermanentlyDenied))
    }
}
