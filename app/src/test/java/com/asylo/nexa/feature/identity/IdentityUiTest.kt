package com.asylo.nexa.feature.identity

import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.feature.identity.profile.ProfileEditUiState
import com.asylo.nexa.feature.identity.profile.UsernameStatus
import com.asylo.nexa.feature.identity.profile.blocksSave
import com.asylo.nexa.feature.identity.profile.isError
import com.asylo.nexa.feature.identity.profile.toStatus
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentityUiTest {

    @Test
    fun device_id_prefix_is_eight_upper_case_hex_in_two_groups() {
        assertEquals("3F2A 91C0", IdentityUi.deviceIdPrefix("3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"))
        assertEquals("AB", IdentityUi.deviceIdPrefix("ab"))
    }

    @Test
    fun identicon_seed_is_the_fingerprint_bytes() {
        assertArrayEquals(byteArrayOf(0x7F, 0x3A, 0x91.toByte()), IdentityUi.identiconSeed("7F3A91"))
        assertNull(IdentityUi.identiconSeed(null))
        assertNull(IdentityUi.identiconSeed(""))
    }

    @Test
    fun sample_size_keeps_the_shorter_side_at_or_above_the_target() {
        assertEquals(1, sampleSizeFor(256, 256, 256))
        assertEquals(1, sampleSizeFor(500, 400, 256))
        assertEquals(2, sampleSizeFor(1024, 600, 256))
        assertEquals(8, sampleSizeFor(4032, 3024, 256))
        assertEquals(1, sampleSizeFor(0, 0, 256))
    }

    @Test
    fun qr_pixels_become_black_modules_on_the_light_quiet_zone() {
        assertEquals(IdentityImages.QR_DARK, qrPixel(0xFF000000.toInt()))
        assertEquals(IdentityImages.QR_LIGHT, qrPixel(0xFFFFFFFF.toInt()))
        assertEquals(0xFFE8E8EC.toInt(), IdentityImages.QR_LIGHT)
    }

    @Test
    fun username_checks_map_to_statuses_and_only_real_errors_block_saving() {
        assertEquals(UsernameStatus.Available, UsernameCheck.Available.toStatus())
        assertEquals(UsernameStatus.Reserved, UsernameCheck.Reserved.toStatus())
        assertTrue(UsernameStatus.Taken.isError)
        assertTrue(UsernameStatus.Checking.blocksSave)
        assertFalse(UsernameStatus.Checking.isError)
        assertFalse(UsernameStatus.CheckFailed.blocksSave)
        assertFalse(UsernameStatus.Unchanged.blocksSave)
    }

    @Test
    fun edit_profile_saves_only_when_dirty_valid_and_idle() {
        val ready = ProfileEditUiState(loading = false, dirty = true, usernameStatus = UsernameStatus.Available)
        assertTrue(ready.canSave)
        assertFalse(ready.copy(dirty = false).canSave)
        assertFalse(ready.copy(saving = true).canSave)
        assertFalse(ready.copy(photoProcessing = true).canSave)
        assertFalse(ready.copy(nameReserved = true).canSave)
        assertFalse(ready.copy(usernameStatus = UsernameStatus.Taken).canSave)
        assertFalse(ready.copy(saved = true).canSave)
    }
}
