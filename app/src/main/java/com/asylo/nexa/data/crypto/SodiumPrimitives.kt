// SodiumPrimitives - The libsodium calls EncryptionService makes, behind a seam JVM tests can fake.
package com.asylo.nexa.data.crypto

/**
 * The native libsodium functions [EncryptionService] uses, one to one. Each returns libsodium's
 * result code (0 is success) and writes into the arrays it is given, as the C API does. Production
 * uses [LazySodiumPrimitives]; JVM tests use a fake, because native libsodium never loads there.
 */
interface SodiumPrimitives {
    fun boxKeypair(publicKey: ByteArray, secretKey: ByteArray): Int
    fun boxBeforenm(sharedKey: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int
    fun boxEasy(cipherText: ByteArray, message: ByteArray, nonce: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int
    fun boxOpenEasy(message: ByteArray, cipherText: ByteArray, nonce: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int
    fun secretboxEasy(cipherText: ByteArray, message: ByteArray, nonce: ByteArray, key: ByteArray): Int
    fun secretboxOpenEasy(message: ByteArray, cipherText: ByteArray, nonce: ByteArray, key: ByteArray): Int
    fun randomBytes(buffer: ByteArray)
    fun pwhashStr(out: ByteArray, password: ByteArray, opsLimit: Long, memLimit: Long): Int
    /** [hash] must be NUL-terminated: libsodium reads it as a C string. */
    fun pwhashStrVerify(hash: ByteArray, password: ByteArray): Int
}

/**
 * libsodium's sizes for the primitives NEXA uses. They are fixed by the algorithms
 * (crypto_box_curve25519xsalsa20poly1305, crypto_secretbox_xsalsa20poly1305, Argon2id) and are
 * part of the storage and wire contracts: stored keys are 32 bytes and a Trusted-only frame is a
 * 24-byte nonce followed by the secretbox ciphertext.
 */
object SodiumSizes {
    const val BOX_PUBLICKEYBYTES = 32
    const val BOX_SECRETKEYBYTES = 32
    const val BOX_BEFORENMBYTES = 32
    const val BOX_NONCEBYTES = 24
    const val BOX_MACBYTES = 16
    const val SECRETBOX_KEYBYTES = 32
    const val SECRETBOX_NONCEBYTES = 24
    const val SECRETBOX_MACBYTES = 16
    const val PWHASH_STRBYTES = 128
    const val PWHASH_OPSLIMIT_MODERATE = 3L
    const val PWHASH_MEMLIMIT_MODERATE = 268_435_456L
}
