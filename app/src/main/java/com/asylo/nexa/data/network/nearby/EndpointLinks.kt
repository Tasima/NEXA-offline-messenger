// EndpointLinks - Link bookkeeping NearbyService clears when a connection ends or is cancelled.
package com.asylo.nexa.data.network.nearby

internal object EndpointLinks {

    /**
     * Forgets the link to [endpointId]: it leaves [connected] and its endpoint-to-device binding is
     * removed. The device-to-endpoint binding goes only while it still points at [endpointId], so a
     * device that already reconnected through another endpoint keeps that link.
     *
     * The discovered endpoint itself is not touched; callers decide whether its row stays.
     *
     * @return the device id the endpoint was bound to, or null when the handshake never resolved it.
     */
    fun forget(
        endpointId: String,
        connected: MutableSet<String>,
        endpointToDevice: MutableMap<String, String>,
        deviceToEndpoint: MutableMap<String, String>,
    ): String? {
        connected.remove(endpointId)
        val deviceId = endpointToDevice.remove(endpointId) ?: return null
        deviceToEndpoint.remove(deviceId, endpointId)
        return deviceId
    }
}
