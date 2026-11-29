// NexaTypeConverters - Room type converters for NEXA entities.
package DataLayer

import DataLayer.models.PeerVisibility
import androidx.room.TypeConverter

/**
 * Stores [PeerVisibility] by name. Reading delegates to [PeerVisibility.fromDatabaseValue], so an
 * unknown, blank or differently-cased value reads back as OPEN instead of throwing (Room's
 * built-in enum converter would throw).
 */
class NexaTypeConverters {
    @TypeConverter
    fun fromVisibility(value: PeerVisibility): String = PeerVisibility.toDatabaseValue(value)

    @TypeConverter
    fun toVisibility(raw: String?): PeerVisibility = PeerVisibility.fromDatabaseValue(raw)
}
