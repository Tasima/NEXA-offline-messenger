package com.asylo.nexa.data.network.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class EndpointLinksTest {

    private val connected: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val endpointToDevice = ConcurrentHashMap<String, String>()
    private val deviceToEndpoint = ConcurrentHashMap<String, String>()

    private fun forget(endpointId: String) =
        EndpointLinks.forget(endpointId, connected, endpointToDevice, deviceToEndpoint)

    @Test
    fun forgetsTheLinkAndBothBindings() {
        connected += setOf("e1", "e2")
        endpointToDevice += mapOf("e1" to "d1", "e2" to "d2")
        deviceToEndpoint += mapOf("d1" to "e1", "d2" to "e2")

        assertEquals("d1", forget("e1"))

        assertEquals(setOf("e2"), connected)
        assertEquals(mapOf("e2" to "d2"), endpointToDevice)
        assertEquals(mapOf("d2" to "e2"), deviceToEndpoint)
    }

    @Test
    fun aHalfOpenLinkHasNoDeviceToForget() {
        connected += "e1"
        deviceToEndpoint["d9"] = "e9"

        assertNull(forget("e1"))

        assertEquals(emptySet<String>(), connected)
        assertEquals(mapOf("d9" to "e9"), deviceToEndpoint)
    }

    @Test
    fun aPendingRequestIsNotConnectedAndChangesNothing() {
        connected += "e2"
        endpointToDevice["e2"] = "d2"
        deviceToEndpoint["d2"] = "e2"

        assertNull(forget("e1"))

        assertEquals(setOf("e2"), connected)
        assertEquals(mapOf("e2" to "d2"), endpointToDevice)
        assertEquals(mapOf("d2" to "e2"), deviceToEndpoint)
    }

    @Test
    fun aDeviceThatAlreadyReconnectedElsewhereKeepsItsNewEndpoint() {
        connected += setOf("e1", "e3")
        endpointToDevice += mapOf("e1" to "d1", "e3" to "d1")
        deviceToEndpoint["d1"] = "e3"

        assertEquals("d1", forget("e1"))

        assertEquals(setOf("e3"), connected)
        assertEquals(mapOf("e3" to "d1"), endpointToDevice)
        assertEquals(mapOf("d1" to "e3"), deviceToEndpoint)
    }
}
