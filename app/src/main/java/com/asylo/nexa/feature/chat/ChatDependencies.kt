// ChatDependencies - Domain dependencies of the Chat screen (AppModule in production).
package com.asylo.nexa.feature.chat

import androidx.compose.runtime.staticCompositionLocalOf
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.di.AppModule

/**
 * What [ChatViewModel] is built from. Production reads the domain getters of [AppModule] lazily
 * (inside the ViewModel initializer); shell-level tests provide fakes through
 * [LocalChatDependencies] so no transport, key store or libsodium is touched.
 *
 * [outbox] must be shared by every chat of the process (it outlives each Chat screen).
 */
class ChatDependencies(
    val messaging: MessagingRepository,
    val networking: NetworkingRepository,
    val identity: IdentityRepository,
    val settings: SettingsRepository,
    val mesh: MeshController,
    val deviceStatus: DeviceStatusRepository,
    val outbox: ChatOutbox,
) {
    companion object {
        /** One outbox per process, sending in the app scope and scoped to the signed-in account. */
        private val appOutbox: ChatOutbox by lazy {
            ChatOutbox(scope = AppModule.appScope, activeOwner = AppModule.sessionRepository.activeUserId)
        }

        fun fromAppModule(): ChatDependencies = ChatDependencies(
            messaging = AppModule.messagingRepository,
            networking = AppModule.networkingRepository,
            identity = AppModule.identityRepository,
            settings = AppModule.settingsRepository,
            mesh = AppModule.meshController,
            deviceStatus = AppModule.deviceStatusRepository,
            outbox = appOutbox,
        )
    }
}

/** Null (the default) means "use [ChatDependencies.fromAppModule]". */
val LocalChatDependencies = staticCompositionLocalOf<ChatDependencies?> { null }
