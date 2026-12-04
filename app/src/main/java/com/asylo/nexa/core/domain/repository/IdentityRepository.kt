// IdentityRepository - Cryptographic identity: device key pair, peer/group keys and handshake times.
package com.asylo.nexa.core.domain.repository

interface IdentityRepository {
    fun initializeDeviceKeys(): Pair<ByteArray, ByteArray>?
    fun getDeviceKeys(): Pair<ByteArray, ByteArray>?
    fun getDevicePublicKey(): ByteArray?
    fun getDevicePrivateKey(): ByteArray?

    fun storePeerKey(peerDeviceId: String, sharedKey: ByteArray)
    fun storePeerPublicKey(peerDeviceId: String, publicKey: ByteArray)
    fun getPeerPublicKey(peerDeviceId: String): ByteArray?
    fun cacheSharedKey(peerDeviceId: String, sharedKey: ByteArray)
    fun getCachedSharedKey(peerDeviceId: String): ByteArray?
    fun getOrDeriveSharedKey(peerDeviceId: String, myPrivateKey: ByteArray): ByteArray?
    fun getPeerKey(peerDeviceId: String): ByteArray
    fun removePeerKey(peerDeviceId: String)
    fun performKeyExchange(peerPublicKey: ByteArray, myPrivateKey: ByteArray): ByteArray

    fun storeGroupKey(groupId: String, groupKey: ByteArray)
    fun getGroupKey(groupId: String): ByteArray

    fun markHandshakeComplete(peerDeviceId: String, timestamp: Long = System.currentTimeMillis())
    fun getHandshakeTimestamp(peerDeviceId: String): Long?

    fun clearKeyCache()
}
