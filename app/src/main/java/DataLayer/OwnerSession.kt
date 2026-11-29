// OwnerSession - Process-wide cache of the signed-in account id shared by every DatabaseRepository.
package DataLayer

/**
 * Holds the active owner (local account) id.
 *
 * Every [DatabaseRepository] instance shares [shared], so a logout seen by one instance (for
 * example ProfileScreen) is immediately seen by the long-lived ones (NearbyService,
 * NexaMessagingService). [generation] increases on every [set], which lets a slow database
 * fallback avoid restoring an owner that was logged out while it was reading.
 */
class OwnerSession {

    @Volatile
    private var owner: String? = null

    @Volatile
    private var generation: Long = 0L

    fun get(): String? = owner

    @Synchronized
    fun set(userId: String?) {
        owner = userId?.trim()?.takeIf { it.isNotEmpty() }
        generation++
    }

    fun snapshotGeneration(): Long = generation

    /** Caches [userId] only if nothing called [set] since [expectedGeneration] was taken. */
    @Synchronized
    fun fillIfUnchanged(expectedGeneration: Long, userId: String) {
        if (generation == expectedGeneration && owner == null) {
            owner = userId.trim().takeIf { it.isNotEmpty() }
        }
    }

    companion object {
        val shared = OwnerSession()
    }
}
