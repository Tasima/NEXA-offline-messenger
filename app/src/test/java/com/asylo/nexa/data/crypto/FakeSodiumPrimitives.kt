// FakeSodiumPrimitives - SodiumPrimitives without native code, for EncryptionService's JVM tests.
package com.asylo.nexa.data.crypto

/**
 * Records every call with the sizes of the arrays it was given and returns [result] (0 unless a
 * test sets a failure). It writes recognisable bytes: [FILL] into outputs and an incrementing
 * counter from [randomBytes]. [pwhashOutput] is what [pwhashStr] writes. No crypto happens here;
 * the real bytes are pinned by the instrumented SodiumCompatibilityTest.
 */
class FakeSodiumPrimitives : SodiumPrimitives {

    data class Call(val name: String, val sizes: List<Int>, val longs: List<Long> = emptyList())

    val calls = mutableListOf<Call>()
    var result = 0
    var pwhashOutput: ByteArray = "\$argon2id\$fake".toByteArray(Charsets.UTF_8)
    /** The hash bytes [pwhashStrVerify] last received, terminator included. */
    var lastVerifiedHash: ByteArray? = null
    private var counter = 0

    private fun record(name: String, vararg arrays: ByteArray, longs: List<Long> = emptyList()): Int {
        calls += Call(name, arrays.map { it.size }, longs)
        return result
    }

    override fun boxKeypair(publicKey: ByteArray, secretKey: ByteArray): Int {
        publicKey.fill(FILL); secretKey.fill(FILL)
        return record("boxKeypair", publicKey, secretKey)
    }

    override fun boxBeforenm(sharedKey: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int {
        sharedKey.fill(FILL)
        return record("boxBeforenm", sharedKey, publicKey, secretKey)
    }

    override fun boxEasy(cipherText: ByteArray, message: ByteArray, nonce: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int =
        record("boxEasy", cipherText, message, nonce, publicKey, secretKey)

    override fun boxOpenEasy(message: ByteArray, cipherText: ByteArray, nonce: ByteArray, publicKey: ByteArray, secretKey: ByteArray): Int =
        record("boxOpenEasy", message, cipherText, nonce, publicKey, secretKey)

    override fun secretboxEasy(cipherText: ByteArray, message: ByteArray, nonce: ByteArray, key: ByteArray): Int {
        cipherText.fill(FILL)
        return record("secretboxEasy", cipherText, message, nonce, key)
    }

    override fun secretboxOpenEasy(message: ByteArray, cipherText: ByteArray, nonce: ByteArray, key: ByteArray): Int {
        message.fill(FILL)
        return record("secretboxOpenEasy", message, cipherText, nonce, key)
    }

    override fun randomBytes(buffer: ByteArray) {
        for (i in buffer.indices) buffer[i] = (counter++).toByte()
        record("randomBytes", buffer)
    }

    override fun pwhashStr(out: ByteArray, password: ByteArray, opsLimit: Long, memLimit: Long): Int {
        out.fill(0)
        pwhashOutput.copyInto(out)
        return record("pwhashStr", out, password, longs = listOf(opsLimit, memLimit))
    }

    override fun pwhashStrVerify(hash: ByteArray, password: ByteArray): Int {
        lastVerifiedHash = hash.copyOf()
        return record("pwhashStrVerify", hash, password)
    }

    companion object {
        const val FILL: Byte = 0x5A
    }
}
