// GhostCredentialStore - Encrypted vault for the auto-generated Ghost account's credentials.
package com.asylo.nexa.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** What the vault holds. [userId] is null until registration finished (crash-safe order). */
data class GhostCredentials(
    val handle: String,
    val secret: String,
    val userId: String?,
    val createdAt: Long,
)

interface GhostCredentialStore {
    /** False when secure storage cannot be opened; Ghost mode is then unavailable. */
    fun isAvailable(): Boolean

    fun read(): GhostCredentials?

    /** Writes handle and secret (step 3 of Ghost creation); throws when storage is unavailable. */
    fun writeCredentials(handle: String, secret: String, createdAt: Long = System.currentTimeMillis())

    /** Records the registered user id (step 5 of Ghost creation). */
    fun writeUserId(userId: String)

    fun clear()
}

/**
 * EncryptedSharedPreferences file `nexa_ghost_identity` under its own master key alias.
 *
 * Unlike KeyManager there is **no plaintext fallback**: if the keystore or the file cannot be
 * opened, [isAvailable] is false and every write throws, so Ghost creation fails instead of
 * storing the secret in the clear.
 */
class EncryptedGhostCredentialStore(context: Context) : GhostCredentialStore {

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences? by lazy {
        try {
            val masterKey = MasterKey.Builder(appContext, MASTER_KEY_ALIAS)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                PREF_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.e(TAG, "Secure Ghost storage unavailable", e)
            null
        }
    }

    override fun isAvailable(): Boolean = prefs != null

    override fun read(): GhostCredentials? {
        val store = prefs ?: return null
        return try {
            val handle = store.getString(KEY_HANDLE, null) ?: return null
            val secret = store.getString(KEY_SECRET, null) ?: return null
            GhostCredentials(
                handle = handle,
                secret = secret,
                userId = store.getString(KEY_USER_ID, null),
                createdAt = store.getLong(KEY_CREATED_AT, 0L)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unable to read Ghost vault", e)
            null
        }
    }

    override fun writeCredentials(handle: String, secret: String, createdAt: Long) {
        requireStore().edit(commit = true) {
            clear()
            putInt(KEY_VAULT_VERSION, VAULT_VERSION)
            putString(KEY_HANDLE, handle)
            putString(KEY_SECRET, secret)
            putLong(KEY_CREATED_AT, createdAt)
        }
    }

    override fun writeUserId(userId: String) {
        requireStore().edit(commit = true) { putString(KEY_USER_ID, userId) }
    }

    override fun clear() {
        prefs?.edit(commit = true) { clear() }
    }

    private fun requireStore(): SharedPreferences =
        prefs ?: throw IllegalStateException("Secure Ghost storage unavailable")

    companion object {
        private const val TAG = "GhostCredentialStore"
        const val PREF_NAME = "nexa_ghost_identity"
        const val MASTER_KEY_ALIAS = "nexa_ghost_master_key"
        private const val VAULT_VERSION = 1
        private const val KEY_VAULT_VERSION = "vault_version"
        private const val KEY_HANDLE = "ghost_handle"
        private const val KEY_SECRET = "ghost_secret"
        private const val KEY_USER_ID = "ghost_user_id"
        private const val KEY_CREATED_AT = "ghost_created_at"
    }
}
