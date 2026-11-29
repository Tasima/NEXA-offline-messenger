package DataLayer.dao

import DataLayer.models.PendingBundleEntity
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PendingBundleDaoTest : DaoTestBase() {

    private val dao get() = db.pendingBundleDao()

    private fun bundle(id: String, createdAt: Long, expiry: Long = 1_000L) = PendingBundleEntity(
        bundleId = id,
        serializedBundle = byteArrayOf(1),
        targetDeviceId = null,
        mode = "STORE_AND_FORWARD",
        expiryAt = expiry,
        hopCount = 0,
        lastAttemptAt = 0L,
        attemptedPeersCsv = "",
        createdAt = createdAt
    )

    @Test
    fun upsertReplacesAndGetAllOrdersByCreation() = runBlocking {
        dao.upsert(bundle("b", createdAt = 20))
        dao.upsert(bundle("a", createdAt = 10))
        dao.upsert(bundle("b", createdAt = 30))

        assertEquals(listOf("a", "b"), dao.getAll().map { it.bundleId })
        assertEquals(30L, dao.getAll().last().createdAt)
    }

    @Test
    fun updateAttemptDeleteAndExpiry() = runBlocking {
        dao.upsert(bundle("keep", createdAt = 1, expiry = 500))
        dao.upsert(bundle("old", createdAt = 2, expiry = 100))

        assertEquals(1, dao.updateAttempt("keep", "p1,p2", 42L, 3))
        val keep = dao.getAll().first { it.bundleId == "keep" }
        assertEquals("p1,p2", keep.attemptedPeersCsv)
        assertEquals(42L, keep.lastAttemptAt)
        assertEquals(3, keep.hopCount)

        assertEquals(1, dao.deleteExpired(200L))
        assertEquals(listOf("keep"), dao.getAll().map { it.bundleId })
        assertEquals(1, dao.delete("keep"))
        assertEquals(0, dao.getAll().size)
    }
}
