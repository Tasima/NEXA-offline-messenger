package DataLayer

import DataLayer.models.PeerVisibility
import org.junit.Assert.assertEquals
import org.junit.Test

class NexaTypeConvertersTest {

    private val converters = NexaTypeConverters()

    @Test
    fun everyVisibilityRoundTrips() {
        PeerVisibility.entries.forEach {
            assertEquals(it, converters.toVisibility(converters.fromVisibility(it)))
        }
    }

    @Test
    fun unknownOrMissingValuesReadAsOpen() {
        assertEquals(PeerVisibility.OPEN, converters.toVisibility(null))
        assertEquals(PeerVisibility.OPEN, converters.toVisibility(""))
        assertEquals(PeerVisibility.OPEN, converters.toVisibility("garbage"))
    }

    @Test
    fun readingIsCaseInsensitive() {
        assertEquals(PeerVisibility.TRUSTED, converters.toVisibility("trusted"))
        assertEquals(PeerVisibility.BLOCKED, converters.toVisibility("Blocked"))
    }
}
