package com.asylo.nexa.feature.about

import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.feature.onboarding.KeyedIdentity
import com.asylo.nexa.feature.onboarding.ScriptedSession
import com.asylo.nexa.shell.account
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

@OptIn(ExperimentalCoroutinesApi::class)
class AboutViewModelTest {

    private val key = ByteArray(32) { (it * 3).toByte() }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun fingerprint_is_shown_only_while_signed_in() = runTest {
        val session = ScriptedSession(SessionState.SignedOut)
        val vm = AboutViewModel(session, KeyedIdentity(key), ioDispatcher = UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertNull(vm.state.value.ownFingerprint)

        session.session.value = SessionState.SignedIn(account())
        assertEquals(FingerprintUi(KeyFingerprint.of(key).hex), vm.state.value.ownFingerprint)

        session.session.value = SessionState.SignedOut
        assertNull(vm.state.value.ownFingerprint)
    }

    @Test
    fun no_device_key_means_no_fingerprint() = runTest {
        val session = ScriptedSession(SessionState.SignedIn(account()))
        val vm = AboutViewModel(session, KeyedIdentity(null), ioDispatcher = UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertNull(vm.state.value.ownFingerprint)
    }

    @Test
    fun the_protection_sheet_opens_and_closes() = runTest {
        val vm = AboutViewModel(ScriptedSession(), KeyedIdentity(key), ioDispatcher = UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.onAction(AboutAction.OpenProtection)
        assertTrue(vm.state.value.showProtectionSheet)
        vm.onAction(AboutAction.DismissProtection)
        assertFalse(vm.state.value.showProtectionSheet)
    }

    @Test
    fun the_licence_list_states_the_confirmed_licences() {
        fun licenceOf(name: Int) = OpenSourceLicenses.single { it.name == name }.licence
        assertEquals(R.string.licenses_isc, licenceOf(R.string.licenses_libsodium_name))
        assertEquals(R.string.licenses_apache2, licenceOf(R.string.licenses_symbols_name))
        assertEquals(R.string.licenses_apache2, licenceOf(R.string.licenses_zxing_name))
        assertEquals(R.string.licenses_mpl2, licenceOf(R.string.licenses_lazysodium_name))
        assertEquals(OpenSourceLicenses.size, OpenSourceLicenses.map { it.name }.distinct().size)
    }
}
