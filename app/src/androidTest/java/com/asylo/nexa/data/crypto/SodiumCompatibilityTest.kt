// SodiumCompatibilityTest - Known-answer tests that pin EncryptionService's bytes on a real device.
package com.asylo.nexa.data.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Known-answer tests for the crypto behind Trusted-only messages, run with the real native
 * libsodium. They use only [EncryptionService]'s public API, so the same file ran unchanged against
 * the libsodium-jni implementation (NEXA 2.0 before the Lazysodium move) and runs against the
 * Lazysodium one now.
 *
 * Two kinds of vectors:
 * - libsodium's own reference vectors (test/default/box.c and secretbox.c, libsodium 1.0.20):
 *   Alice's secret key and Bob's public key give the `crypto_box_beforenm` key `firstkey`, and
 *   secretbox under it gives a known ciphertext.
 * - A Trusted-only frame (`nonce || secretbox`, as EnhancedMsgHandler sends it) and an Argon2id
 *   password hash, both made on the emulator by the libsodium-jni code. (Its own verifyPassword
 *   rejected that hash: it passed the hash to libsodium without a terminating NUL. Nothing in the
 *   app calls it; the hash format is the same, and the current verifyPassword accepts it.)
 *
 * secretbox and beforenm are deterministic, so old code == vectors == new code means the two
 * produce the same bytes: a ciphertext from an older NEXA on the mesh decrypts here, a ciphertext
 * from this build decrypts there, and a key pair stored by an older install derives the same shared
 * keys. All keys here are test values, never a real device's.
 */
@RunWith(AndroidJUnit4::class)
class SodiumCompatibilityTest {

    private val service = EncryptionService()

    @Test
    fun beforenm_of_the_reference_keys_gives_the_reference_shared_key() {
        assertArrayEquals(FIRST_KEY, service.deriveSharedKey(BOB_PUBLIC, ALICE_SECRET))
    }

    @Test
    fun secretbox_under_the_reference_key_gives_the_reference_ciphertext() {
        assertArrayEquals(REFERENCE_CIPHERTEXT, service.encryptMessage(REFERENCE_MESSAGE, REFERENCE_NONCE, FIRST_KEY))
    }

    @Test
    fun the_reference_ciphertext_opens_to_the_reference_message() {
        assertArrayEquals(REFERENCE_MESSAGE, service.decryptMessage(REFERENCE_CIPHERTEXT, REFERENCE_NONCE, FIRST_KEY))
    }

    @Test
    fun a_frame_made_by_the_old_code_opens_and_is_made_again_byte_for_byte() {
        // The receive path's split: the first 24 bytes are the nonce.
        val nonce = OLD_FRAME.copyOfRange(0, NONCE_BYTES)
        val ciphertext = OLD_FRAME.copyOfRange(NONCE_BYTES, OLD_FRAME.size)
        assertArrayEquals(FRAME_NONCE, nonce)

        assertArrayEquals(FRAME_TEXT, service.decryptMessage(ciphertext, nonce, FRAME_KEY))
        assertArrayEquals(OLD_FRAME, FRAME_NONCE + service.encryptMessage(FRAME_TEXT, FRAME_NONCE, FRAME_KEY))
    }

    @Test
    fun a_tampered_frame_is_refused() {
        val ciphertext = OLD_FRAME.copyOfRange(NONCE_BYTES, OLD_FRAME.size)
        ciphertext[ciphertext.size - 1] = (ciphertext.last().toInt() xor 1).toByte()
        val failure = runCatching { service.decryptMessage(ciphertext, FRAME_NONCE, FRAME_KEY) }.exceptionOrNull()
        assertTrue(failure is RuntimeException)
    }

    @Test
    fun a_password_hash_made_by_the_old_code_verifies() {
        assertTrue(service.verifyPassword(OLD_PASSWORD, OLD_PASSWORD_HASH))
        assertFalse(service.verifyPassword("not-the-password", OLD_PASSWORD_HASH))
    }

    @Test
    fun generated_keys_and_nonces_keep_their_sizes() {
        val (publicKey, secretKey) = service.generateKeyPair()
        assertEquals(32, publicKey.size)
        assertEquals(32, secretKey.size)
        assertEquals(32, service.generateSymmetricKey().size)
        assertEquals(NONCE_BYTES, service.generateNonce().size)
        assertEquals(NONCE_BYTES, service.generateAsymmetricNonce().size)
        assertNotEquals(service.generateNonce().toList(), service.generateNonce().toList())
    }

    @Test
    fun two_generated_key_pairs_share_a_key_both_ways_and_exchange_a_message() {
        val (alicePublic, aliceSecret) = service.generateKeyPair()
        val (bobPublic, bobSecret) = service.generateKeyPair()
        val aliceShared = service.deriveSharedKey(bobPublic, aliceSecret)
        assertArrayEquals(aliceShared, service.deriveSharedKey(alicePublic, bobSecret))

        val nonce = service.generateNonce()
        val sealed = service.encryptMessage(FRAME_TEXT, nonce, aliceShared)
        assertEquals(FRAME_TEXT.size + MAC_BYTES, sealed.size)
        assertArrayEquals(FRAME_TEXT, service.decryptMessage(sealed, nonce, service.deriveSharedKey(alicePublic, bobSecret)))

        val boxNonce = service.generateAsymmetricNonce()
        val boxed = service.encryptMessageAsymmetric(FRAME_TEXT, boxNonce, bobPublic, aliceSecret)
        assertArrayEquals(FRAME_TEXT, service.decryptMessageAsymmetric(boxed, boxNonce, alicePublic, bobSecret))
    }

    private companion object {
        const val NONCE_BYTES = 24
        const val MAC_BYTES = 16

        fun hex(vararg parts: String): ByteArray {
            val s = parts.joinToString("")
            return ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        }

        // libsodium 1.0.20, test/default/box.c and secretbox.c.
        val ALICE_SECRET = hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val BOB_PUBLIC = hex("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f")
        val FIRST_KEY = hex("1b27556473e985d462cd51197a9a46c76009549eac6474f206c4ee0844f68389")
        val REFERENCE_NONCE = hex("69696ee955b62b73cd62bda875fc73d68219e0036b7a0b37")
        val REFERENCE_MESSAGE = hex(
            "be075fc53c81f2d5cf141316ebeb0c7b5228c52a4c62cbd44b66849b64244ffce5ecbaaf33bd751a1ac728d45e6c6129",
            "6cdc3c01233561f41db66cce314adb310e3be8250c46f06dceea3a7fa1348057e2f6556ad6b1318a024a838f21af1fde",
            "048977eb48f59ffd4924ca1c60902e52f0a089bc76897040e082f937763848645e0705",
        )
        val REFERENCE_CIPHERTEXT = hex(
            "f3ffc7703f9400e52a7dfb4b3d3305d98e993b9f48681273c29650ba32fc76ce48332ea7164d96a4476fb8c531a1186a",
            "c0dfc17c98dce87b4da7f011ec48c97271d2c20f9b928fe2270d6fb863d51738b48eeee314a7cc8ab932164548e526ae",
            "90224368517acfeabd6bb3732bc0e9da99832b61ca01b6de56244a9e88d5f9b37973f622a43d14a6599b1f654cb45a74",
            "e355a5",
        )

        // Made by EncryptionService on libsodium-jni 2.0.2 (libsodium 1.0.17), API 36 emulator.
        val FRAME_KEY = ByteArray(32) { it.toByte() }
        val FRAME_NONCE = ByteArray(NONCE_BYTES) { (0xA0 + it).toByte() }
        val FRAME_TEXT = "NEXA wire-compat vector: a Trusted-only message ✓ 2.0".toByteArray(Charsets.UTF_8)
        val OLD_FRAME = hex(
            "a0a1a2a3a4a5a6a7a8a9aaabacadaeafb0b1b2b3b4b5b6b7e59b44c518da6a93f7ca8b04208eff0578d0ef5ba2118edc",
            "120658249bd817b274edb5cd4de47a05102a738038169c72aa8e66cb40281805922e13456e8c6cd082874965be9c64",
        )
        const val OLD_PASSWORD = "nexa-compat-test-password"
        const val OLD_PASSWORD_HASH =
            "\$argon2id\$v=19\$m=262144,t=3,p=1\$y9jUl+2p1DLYYGzPDTKNmg\$OhR6DDTlfjiKlCuFv05vJJlVbmJIr1NKbZQlLo4NSM8"
    }
}
