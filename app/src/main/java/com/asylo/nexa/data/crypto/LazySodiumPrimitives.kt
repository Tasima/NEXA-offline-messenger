// LazySodiumPrimitives - SodiumPrimitives on Lazysodium for Android (libsodium 1.0.20 through JNA).
package com.asylo.nexa.data.crypto

import com.goterl.lazysodium.SodiumAndroid
import com.sun.jna.NativeLong

/**
 * The production [SodiumPrimitives]. Lazysodium's `libsodium.so` (and JNA's `libjnidispatch.so`)
 * load on first use, or from [load], never when this object is merely referenced, so code that
 * only names it (a default argument, say) stays safe to run in JVM tests.
 */
object LazySodiumPrimitives : SodiumPrimitives {

    // SodiumAndroid registers the natives and runs sodium_init(); it throws if either fails.
    private val sodium: SodiumAndroid by lazy { SodiumAndroid() }

    /** Loads and initialises libsodium now; throws if it can't. NexaApp calls this at start-up. */
    fun load() {
        sodium
    }

    override fun boxKeypair(publicKey: ByteArray, secretKey: ByteArray): Int =
        sodium.crypto_box_keypair(publicKey, secretKey)

    override fun boxBeforenm(sharedKey: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int =
        sodium.crypto_box_beforenm(sharedKey, publicKey, secretKey)

    override fun boxEasy(cipherText: ByteArray, message: ByteArray, nonce: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int =
        sodium.crypto_box_easy(cipherText, message, message.size.toLong(), nonce, publicKey, secretKey)

    override fun boxOpenEasy(message: ByteArray, cipherText: ByteArray, nonce: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int =
        sodium.crypto_box_open_easy(message, cipherText, cipherText.size.toLong(), nonce, publicKey, secretKey)

    override fun secretboxEasy(cipherText: ByteArray, message: ByteArray, nonce: ByteArray, key: ByteArray): Int =
        sodium.crypto_secretbox_easy(cipherText, message, message.size.toLong(), nonce, key)

    override fun secretboxOpenEasy(message: ByteArray, cipherText: ByteArray, nonce: ByteArray, key: ByteArray): Int =
        sodium.crypto_secretbox_open_easy(message, cipherText, cipherText.size.toLong(), nonce, key)

    override fun randomBytes(buffer: ByteArray) {
        sodium.randombytes_buf(buffer, buffer.size)
    }

    override fun pwhashStr(out: ByteArray, password: ByteArray, opsLimit: Long, memLimit: Long): Int =
        sodium.crypto_pwhash_str(out, password, password.size.toLong(), opsLimit, NativeLong(memLimit))

    override fun pwhashStrVerify(hash: ByteArray, password: ByteArray): Int =
        sodium.crypto_pwhash_str_verify(hash, password, password.size.toLong())
}
