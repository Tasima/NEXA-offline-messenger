package com.asylo.nexa.data.messaging

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The key a Trusted-only send encrypts to. The rule ([signedSendKey]) is pure; EnhancedMsgHandler
 * loads libsodium and can't run in JVM tests, so its use of the rule is guarded on the source, as
 * is the production transport handing the checked key through. MessagingEngineTest covers the
 * engine's side (it passes the key it checked, and how a refusal is reported).
 */
class SignedSendKeyTest {

    private val derived = mutableListOf<ByteArray>()

    private fun derive(key: ByteArray): ByteArray {
        derived += key
        return ByteArray(key.size) { (key[it] + 100).toByte() }
    }

    @Test
    fun derives_from_the_checked_key_while_the_store_still_holds_it() {
        val shared = signedSendKey(K1, K1.copyOf(), ::derive)
        assertArrayEquals(ByteArray(32) { 101 }, shared)
        assertArrayEquals(K1, derived.single())
    }

    @Test
    fun a_key_changed_after_the_check_is_refused_and_never_derived_from() {
        assertNull(signedSendKey(K1, K2, ::derive))
        assertNull(signedSendKey(K1, null, ::derive))
        assertTrue(derived.isEmpty())
    }

    private fun source(relative: String): String {
        val path = "src/main/java/com/asylo/nexa/data/messaging/$relative"
        return listOf(File(path), File("app/$path")).first { it.isFile }.readText().replace("\r\n", "\n")
    }

    private fun body(file: String, signature: String): String =
        source(file).substringAfter(signature).substringBefore("\n    }")

    @Test
    fun the_transport_hands_the_checked_key_to_the_handler() {
        val send = body("OutboundTransport.kt", "override suspend fun sendSigned(")
        assertTrue(send.contains("handler.sendSignedMessage(peerDeviceId, bytes, peerPublicKey)"))
    }

    @Test
    fun the_handler_encrypts_through_the_rule_with_the_store_key_read_at_send_time() {
        // The checked key is required: there is no signed send that picks its own key.
        assertTrue(
            source("EnhancedMsgHandler.kt").contains(
                "suspend fun sendSignedMessage(recipientId: String, plaintext: ByteArray, peerPublicKey: ByteArray): String? {"
            )
        )
        val send = body("EnhancedMsgHandler.kt", "suspend fun sendSignedMessage(")
        val keyChoice = send.substringBefore("encryptionService.encryptMessage(")
        assertTrue(keyChoice.contains("val sharedKey = signedSendKey(peerPublicKey, keyManager.getPeerPublicKey(recipientId))"))
        assertTrue(keyChoice.contains("encryptionService.deriveSharedKey(it, myPrivateKey)"))
        assertTrue(keyChoice.contains("return null"))
        // Nothing else picks the key on any signed send: no branch, no cached or legacy shared key.
        assertEquals(1, Regex("getPeerPublicKey\\(").findAll(send).count())
        assertTrue(!send.contains("getSharedKey(") && !send.contains("getOrDeriveSharedKey"))
        assertTrue(!send.contains("} else {"))
    }

    private companion object {
        val K1 = ByteArray(32) { 1 }
        val K2 = ByteArray(32) { 2 }
    }
}
