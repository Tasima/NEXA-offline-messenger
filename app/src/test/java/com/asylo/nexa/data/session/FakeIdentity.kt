// FakeIdentity - IdentityRepository fake that only records the calls SessionController makes.
package com.asylo.nexa.data.session

import com.asylo.nexa.core.domain.repository.IdentityRepository

class FakeIdentity(private val log: CallLog) : IdentityRepository {
    var initializeCount = 0

    /** What initializeDeviceKeys returns; null models KeyManager's own failure result. */
    var keys: Pair<ByteArray, ByteArray>? = ByteArray(32) to ByteArray(32)
    var initializeError: Exception? = null

    override fun initializeDeviceKeys(): Pair<ByteArray, ByteArray>? {
        initializeCount++
        initializeError?.let { throw it }
        return keys
    }

    override fun clearKeyCache() {
        log += "clearKeyCache"
    }

    override fun getDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun getDevicePublicKey(): ByteArray? = null
    override fun getDevicePrivateKey(): ByteArray? = null
    override fun rotateDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun storePeerKey(peerDeviceId: String, sharedKey: ByteArray) = Unit
    override fun storePeerPublicKey(peerDeviceId: String, publicKey: ByteArray) = Unit
    override fun getPeerPublicKey(peerDeviceId: String): ByteArray? = null
    override fun cacheSharedKey(peerDeviceId: String, sharedKey: ByteArray) = Unit
    override fun getCachedSharedKey(peerDeviceId: String): ByteArray? = null
    override fun getOrDeriveSharedKey(peerDeviceId: String, myPrivateKey: ByteArray): ByteArray? = null
    override fun getPeerKey(peerDeviceId: String): ByteArray = ByteArray(0)
    override fun removePeerKey(peerDeviceId: String) = Unit
    override fun performKeyExchange(peerPublicKey: ByteArray, myPrivateKey: ByteArray): ByteArray = ByteArray(0)
    override fun storeGroupKey(groupId: String, groupKey: ByteArray) = Unit
    override fun getGroupKey(groupId: String): ByteArray = ByteArray(0)
    override fun removeGroupKey(groupId: String) = Unit
    override fun markHandshakeComplete(peerDeviceId: String, timestamp: Long) = Unit
    override fun getHandshakeTimestamp(peerDeviceId: String): Long? = null
    override fun isHandshakeComplete(peerDeviceId: String, freshnessMs: Long) = false
    override fun clearHandshakeState(peerDeviceId: String) = Unit
    override fun getHandshakeStates(): Map<String, Long> = emptyMap()
    override fun getAllPeerIds(): Set<String> = emptySet()
    override fun getAllGroupIds(): Set<String> = emptySet()
}
