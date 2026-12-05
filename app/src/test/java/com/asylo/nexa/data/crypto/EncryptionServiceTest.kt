package com.asylo.nexa.data.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * EncryptionService's own logic (size checks, buffer sizes, result codes, the pwhash string
 * handling) over a fake [SodiumPrimitives], so no native libsodium loads. The bytes libsodium
 * produces are pinned on a device by the instrumented SodiumCompatibilityTest.
 */
class EncryptionServiceTest {

    private val sodium = FakeSodiumPrimitives()
    private val service = EncryptionService(sodium)

    private val key = ByteArray(32)
    private val nonce = ByteArray(24)
    private val message = ByteArray(55) { it.toByte() }

    private inline fun <reified T : Throwable> failure(block: () -> Unit): T {
        val thrown = runCatching(block).exceptionOrNull()
        assertTrue("expected ${T::class.simpleName}, got $thrown", thrown is T)
        return thrown as T
    }

    @Test
    fun the_sizes_are_libsodiums() {
        // The storage and wire contracts: 32-byte keys, a 24-byte nonce, a 16-byte MAC.
        assertEquals(32, SodiumSizes.BOX_PUBLICKEYBYTES)
        assertEquals(32, SodiumSizes.BOX_SECRETKEYBYTES)
        assertEquals(32, SodiumSizes.BOX_BEFORENMBYTES)
        assertEquals(32, SodiumSizes.SECRETBOX_KEYBYTES)
        assertEquals(24, SodiumSizes.SECRETBOX_NONCEBYTES)
        assertEquals(16, SodiumSizes.SECRETBOX_MACBYTES)
        assertEquals(24, SodiumSizes.BOX_NONCEBYTES)
        assertEquals(16, SodiumSizes.BOX_MACBYTES)
        assertEquals(128, SodiumSizes.PWHASH_STRBYTES)
    }

    @Test
    fun building_the_service_calls_no_native_code() {
        EncryptionService(sodium)
        assertTrue(sodium.calls.isEmpty())
    }

    @Test
    fun a_key_pair_is_two_32_byte_arrays() {
        val (publicKey, secretKey) = service.generateKeyPair()
        assertEquals(32, publicKey.size)
        assertEquals(32, secretKey.size)
        assertEquals(FakeSodiumPrimitives.Call("boxKeypair", listOf(32, 32)), sodium.calls.single())
    }

    @Test
    fun secretbox_adds_the_mac_and_opening_removes_it() {
        assertEquals(55 + 16, service.encryptMessage(message, nonce, key).size)
        assertEquals(FakeSodiumPrimitives.Call("secretboxEasy", listOf(71, 55, 24, 32)), sodium.calls.last())

        assertEquals(55, service.decryptMessage(ByteArray(71), nonce, key).size)
        assertEquals(FakeSodiumPrimitives.Call("secretboxOpenEasy", listOf(55, 71, 24, 32)), sodium.calls.last())
    }

    @Test
    fun secretbox_refuses_wrong_sizes_before_any_native_call() {
        failure<IllegalArgumentException> { service.encryptMessage(ByteArray(0), nonce, key) }
        failure<IllegalArgumentException> { service.encryptMessage(null, nonce, key) }
        failure<IllegalArgumentException> { service.encryptMessage(message, ByteArray(23), key) }
        failure<IllegalArgumentException> { service.encryptMessage(message, nonce, ByteArray(31)) }
        failure<IllegalArgumentException> { service.decryptMessage(ByteArray(0), nonce, key) }
        failure<IllegalArgumentException> { service.decryptMessage(ByteArray(15), nonce, key) }
        failure<IllegalArgumentException> { service.decryptMessage(ByteArray(40), ByteArray(25), key) }
        failure<IllegalArgumentException> { service.decryptMessage(ByteArray(40), nonce, ByteArray(33)) }
        assertTrue(sodium.calls.isEmpty())
    }

    @Test
    fun a_failed_native_call_throws_a_message_with_no_key_material() {
        sodium.result = -1
        val sealed = failure<RuntimeException> { service.encryptMessage(message, nonce, key) }
        val opened = failure<RuntimeException> { service.decryptMessage(ByteArray(71), nonce, key) }
        val derived = failure<RuntimeException> { service.deriveSharedKey(ByteArray(32), ByteArray(32)) }
        val pair = failure<RuntimeException> { service.generateKeyPair() }
        assertEquals("Encryption failed in crypto_secretbox_easy()", sealed.message)
        assertEquals("Decryption failed - invalid key, nonce, or corrupted data", opened.message)
        assertEquals("Failed to derive shared key via crypto_box_beforenm", derived.message)
        assertEquals("Keypair generation failed", pair.message)
    }

    @Test
    fun the_shared_key_is_32_bytes_from_32_byte_keys_only() {
        assertEquals(32, service.deriveSharedKey(ByteArray(32), ByteArray(32)).size)
        assertEquals(FakeSodiumPrimitives.Call("boxBeforenm", listOf(32, 32, 32)), sodium.calls.single())
        failure<IllegalArgumentException> { service.deriveSharedKey(ByteArray(31), ByteArray(32)) }
        failure<IllegalArgumentException> { service.deriveSharedKey(ByteArray(32), ByteArray(64)) }
        assertEquals(1, sodium.calls.size)
    }

    @Test
    fun box_checks_nonce_and_key_sizes_and_sizes_its_buffers() {
        val pk = ByteArray(32)
        val sk = ByteArray(32)
        assertEquals(55 + 16, service.encryptMessageAsymmetric(message, nonce, pk, sk).size)
        assertEquals(FakeSodiumPrimitives.Call("boxEasy", listOf(71, 55, 24, 32, 32)), sodium.calls.last())
        assertEquals(55, service.decryptMessageAsymmetric(ByteArray(71), nonce, pk, sk).size)
        assertEquals(FakeSodiumPrimitives.Call("boxOpenEasy", listOf(55, 71, 24, 32, 32)), sodium.calls.last())

        val before = sodium.calls.size
        failure<IllegalArgumentException> { service.encryptMessageAsymmetric(message, nonce, ByteArray(16), sk) }
        failure<IllegalArgumentException> { service.encryptMessageAsymmetric(message, nonce, pk, ByteArray(16)) }
        failure<IllegalArgumentException> { service.decryptMessageAsymmetric(ByteArray(71), ByteArray(8), pk, sk) }
        failure<IllegalArgumentException> { service.decryptMessageAsymmetric(ByteArray(71), nonce, ByteArray(33), sk) }
        assertEquals(before, sodium.calls.size)
    }

    @Test
    fun keys_and_nonces_come_from_the_random_source_at_their_sizes() {
        assertEquals(32, service.generateSymmetricKey().size)
        assertEquals(24, service.generateNonce().size)
        assertEquals(24, service.generateAsymmetricNonce().size)
        assertEquals(listOf(32, 24, 24), sodium.calls.map { it.sizes.single() })
        assertTrue(sodium.calls.all { it.name == "randomBytes" })
        assertArrayEquals(ByteArray(4) { (80 + it).toByte() }, service.generateRandomBytes(4))
    }

    @Test
    fun a_password_hash_is_the_c_string_libsodium_writes_at_the_moderate_limits() {
        sodium.pwhashOutput = "\$argon2id\$v=19\$m=262144,t=3,p=1\$salt\$hash".toByteArray(Charsets.UTF_8)
        assertEquals("\$argon2id\$v=19\$m=262144,t=3,p=1\$salt\$hash", service.hashPassword("pw"))
        val call = sodium.calls.single()
        assertEquals(listOf(128, 2), call.sizes)
        assertEquals(listOf(3L, 268_435_456L), call.longs)
    }

    @Test
    fun a_password_hash_without_a_terminator_is_refused() {
        sodium.pwhashOutput = ByteArray(128) { 'a'.code.toByte() }
        failure<RuntimeException> { service.hashPassword("pw") }
    }

    @Test
    fun the_stored_hash_reaches_libsodium_nul_terminated() {
        assertTrue(service.verifyPassword("pw", "\$argon2id\$x"))
        assertArrayEquals("\$argon2id\$x".toByteArray(Charsets.UTF_8) + 0.toByte(), sodium.lastVerifiedHash)

        sodium.result = -1
        assertFalse(service.verifyPassword("pw", "\$argon2id\$x"))
        assertFalse(service.verifyPassword("", "\$argon2id\$x"))
        assertFalse(service.verifyPassword("pw", ""))
    }

    @Test
    fun no_main_source_uses_libsodium_jni() {
        val path = "src/main/java"
        val main = listOf(File(path), File("app/$path")).first { it.isDirectory }
        val offenders = main.walk().filter { it.isFile && it.extension == "kt" && it.readText().contains("org.libsodium") }
            .map { it.name }.toList()
        assertEquals(emptyList<String>(), offenders)
    }
}
