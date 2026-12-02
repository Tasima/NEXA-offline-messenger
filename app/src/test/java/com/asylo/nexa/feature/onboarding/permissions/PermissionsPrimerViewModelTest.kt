package com.asylo.nexa.feature.onboarding.permissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.data.session.FakeUiPrefs
import com.asylo.nexa.feature.onboarding.FakeDeviceStatus
import com.asylo.nexa.shell.FakeMeshController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.reflect.KClass

@OptIn(ExperimentalCoroutinesApi::class)
class PermissionsPrimerViewModelTest {

    private val device = FakeDeviceStatus()
    private val mesh = FakeMeshController()
    private val prefs = FakeUiPrefs()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(locationNeeded: Boolean = false) = PermissionsPrimerViewModel(
        deviceStatusRepository = device,
        meshController = mesh,
        uiPreferences = prefs,
        firstRun = true,
        locationNeeded = locationNeeded,
    )

    @Test
    fun radio_gates_follow_the_device_status() = runTest {
        val vm = viewModel(locationNeeded = true)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertFalse(vm.state.value.showBluetoothOff)
        assertFalse(vm.state.value.showLocationOff)

        device.status.value = DeviceStatus(bluetoothEnabled = false, locationEnabled = false)
        assertTrue(vm.state.value.showBluetoothOff)
        assertTrue(vm.state.value.showLocationOff)

        // Unknown radio state never shows a gate.
        device.status.value = DeviceStatus(bluetoothEnabled = null, locationEnabled = null)
        assertFalse(vm.state.value.showBluetoothOff)
        assertFalse(vm.state.value.showLocationOff)
    }

    @Test
    fun location_gate_only_where_location_gates_discovery() = runTest {
        device.status.value = DeviceStatus(bluetoothEnabled = true, locationEnabled = false)
        val vm = viewModel(locationNeeded = false)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertFalse(vm.state.value.showLocationOff)
    }

    @Test
    fun the_mesh_starts_once_nearby_is_granted() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.onAction(PermissionsPrimerAction.PermissionsChanged(PermissionStatus.Denied, null))
        assertEquals(0, mesh.ensureStartedCalls)
        assertNull(vm.state.value.notifications)

        vm.onAction(PermissionsPrimerAction.PermissionsChanged(PermissionStatus.Granted, PermissionStatus.NotRequested))
        vm.onAction(PermissionsPrimerAction.PermissionsChanged(PermissionStatus.Granted, PermissionStatus.Granted))
        assertEquals(1, mesh.ensureStartedCalls)
        assertTrue(vm.state.value.nearbyGranted)
        assertEquals(PermissionStatus.Granted, vm.state.value.notifications)
    }

    @Test
    fun every_exit_marks_the_primer_done() {
        listOf(
            PermissionsPrimerAction.Continue,
            PermissionsPrimerAction.ContinueWithoutNearby,
            PermissionsPrimerAction.Back,
        ).forEach { exit ->
            prefs.setPermissionsPrimerDone(false)
            viewModel().onAction(exit)
            assertTrue("$exit", prefs.permissionsPrimerDone.value)
        }
    }

    @Test
    fun system_back_marks_the_primer_done_when_the_entry_is_cleared() {
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T = viewModel() as T
        }
        ViewModelProvider.create(store, factory)[PermissionsPrimerViewModel::class]
        assertFalse(prefs.permissionsPrimerDone.value)
        store.clear()
        assertTrue(prefs.permissionsPrimerDone.value)
    }
}
