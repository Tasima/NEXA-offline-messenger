// DeviceStatusRepository - Battery, power-saving and radio state of this phone.
package com.asylo.nexa.core.domain.repository

import com.asylo.nexa.core.domain.model.DeviceStatus
import kotlinx.coroutines.flow.StateFlow

interface DeviceStatusRepository {
    val status: StateFlow<DeviceStatus>
}
