// MessageMode - How a message is routed: direct P2P, DTN mesh, or group mesh.
// Created by Tasima Hapazari.
// Date: 2025-08-23
package com.asylo.nexa.data.network.dtn

enum class MessageMode {
    DIRECT_P2P, //Direct (use NearbyConncetions)
    DTN_P2P, //P2P via mesh routing
    GROUP_MESH //Group message via mesh
}
