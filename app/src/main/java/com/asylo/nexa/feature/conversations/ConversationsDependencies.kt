// ConversationsDependencies - Domain dependencies of the Chats tab (AppModule in production).
package com.asylo.nexa.feature.conversations

import androidx.compose.runtime.staticCompositionLocalOf
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.di.AppModule

/**
 * What [ConversationsViewModel] is built from. Production reads the domain getters of
 * [AppModule] lazily (inside the ViewModel initializer); shell-level tests provide fakes through
 * [LocalConversationsDependencies] so no transport or libsodium is touched.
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
        fun fromAppModule(): ConversationsDependencies = ConversationsDependencies(
            messaging = AppModule.messagingRepository,
            networking = AppModule.networkingRepository,
            session = AppModule.sessionRepository,
            mesh = AppModule.meshController,
            deviceStatus = AppModule.deviceStatusRepository,
            localDeviceId = AppModule.deviceIdProvider,
        )
    }
}

/** Null (the default) means "use [ConversationsDependencies.fromAppModule]". */
val LocalConversationsDependencies = staticCompositionLocalOf<ConversationsDependencies?> { null }
