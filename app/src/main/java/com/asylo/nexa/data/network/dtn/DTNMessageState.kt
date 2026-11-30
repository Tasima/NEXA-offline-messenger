// DTNMessageState - Delivery lifecycle of a DTN message.
// Created by Tasima Hapazari.
// Date: 2025-08-23
package com.asylo.nexa.data.network.dtn

enum class DTNMessageState {
    PENDING,        // Waiting to be sent
    IN_TRANSIT,     // Actively being transmitted
    IN_MESH,        // Successfully injected into mesh
    DELIVERED,      // Confirmed delivery
    FAILED,         // All attempts failed or a policy check refused the bundle
    EXPIRED         // Relay window or hop budget ran out before delivery (in memory only)
}
