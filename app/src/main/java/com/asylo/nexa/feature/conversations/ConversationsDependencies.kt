// ConversationsDependencies - Domain dependencies of the Chats tab, built from FeatureDependencies.
package com.asylo.nexa.feature.conversations

import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.di.FeatureDependencies

/**
 * What [ConversationsViewModel] is built from. [ConversationsRoute] builds it from
 * `LocalFeatureDependencies` inside the ViewModel initializer, so nothing is touched before the
 * tab opens and tests that provide fake [FeatureDependencies] get fakes here too.
 */
class ConversationsDependencies(
    val messaging: MessagingRepository,
    val networking: NetworkingRepository,
    val session: SessionRepository,
    val mesh: MeshController,
    val deviceStatus: DeviceStatusRepository,
    val localDeviceId: () -> String,
) {
    companion object {
        fun from(features: FeatureDependencies): ConversationsDependencies = ConversationsDependencies(
            messaging = features.messagingRepository,
            networking = features.networkingRepository,
            session = features.sessionRepository,
            mesh = features.meshController,
            deviceStatus = features.deviceStatusRepository,
            localDeviceId = features.deviceIdProvider,
        )
    }
}
