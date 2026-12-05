// ChatDependencies - Domain dependencies of the Chat screen, built from FeatureDependencies.
package com.asylo.nexa.feature.chat

import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.di.FeatureDependencies
import java.util.WeakHashMap

/**
 * What [ChatViewModel] is built from. [ChatRoute] builds it from `LocalFeatureDependencies` inside
 * the ViewModel initializer, so the chat reads none of these getters (key store, messaging engine)
 * before a chat opens (the shell has already read some; see [FeatureDependencies]), and tests that
 * provide fake [FeatureDependencies] get fakes here too.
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
        fun from(features: FeatureDependencies): ChatDependencies = ChatDependencies(
            messaging = features.messagingRepository,
            networking = features.networkingRepository,
            identity = features.identityRepository,
            settings = features.settingsRepository,
            mesh = features.meshController,
            deviceStatus = features.deviceStatusRepository,
            outbox = ChatOutboxes.of(features),
        )
    }
}

/**
 * One [ChatOutbox] per [FeatureDependencies] instance: a single one for the process in production
 * (`AppModule` is an object), and a fresh one per test that provides its own fakes, so tests never
 * share pending sends. Entries go away with their dependencies (weak keys, identity equality).
 */
internal object ChatOutboxes {
    private val outboxes = WeakHashMap<FeatureDependencies, ChatOutbox>()

    /** Sends in [FeatureDependencies.appScope], scoped to the signed-in account. */
    @Synchronized
    fun of(features: FeatureDependencies): ChatOutbox = outboxes.getOrPut(features) {
        ChatOutbox(scope = features.appScope, activeOwner = features.sessionRepository.activeUserId)
    }
}
