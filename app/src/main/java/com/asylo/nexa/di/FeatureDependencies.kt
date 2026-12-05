// FeatureDependencies - The one seam through which Compose routes get their domain dependencies.
package com.asylo.nexa.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessageRepository
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import kotlinx.coroutines.CoroutineScope

/**
 * The domain-typed getters feature screens may use (docs/ARCHITECTURE.md, "Layers and
 * dependency rules": features depend on the core packages and these getters only). [AppModule]
 * implements it in production; Robolectric tests provide fakes through
 * [LocalFeatureDependencies], so no transport, key store or libsodium loads.
 *
 * When the getters are read (each [AppModule] getter builds its object on first use):
 * - Most routes read [LocalFeatureDependencies] during composition and touch the getters only
 *   inside their `viewModelFactory { initializer { ... } }`, i.e. when their ViewModel is built.
 * - NearbyRoute, ScannerRoute, SettingsRoute and PermissionsPrimerRoute also read
 *   [uiPreferencesRepository] during composition (the asked-permission flags).
 * - `NexaRoot` builds `ShellDependencies.from(...)` on its first composition, signed in or not: it
 *   reads [deviceStatusRepository], [networkingRepository] (its `connectivity`), [meshController]
 *   and [uiPreferencesRepository] right away. [peerRepository] and the networking `peerContacts`
 *   are read only when a deep link is checked.
 *
 * Only the app shell, the service and the data layer use [AppModule]'s concrete members.
 */
interface FeatureDependencies {
    /** Process-wide scope for work that must outlive a screen (sends, sign-out, observers). */
    val appScope: CoroutineScope

    /** This phone's device ID (the QR payload). */
    val deviceIdProvider: () -> String

    val accountRepository: AccountRepository
    val peerRepository: PeerRepository
    val messageRepository: MessageRepository
    val settingsRepository: SettingsRepository
    val identityRepository: IdentityRepository
    val networkingRepository: NetworkingRepository
    val sessionRepository: SessionRepository
    val messagingRepository: MessagingRepository
    val deviceStatusRepository: DeviceStatusRepository
    val meshController: MeshController
    val uiPreferencesRepository: UiPreferencesRepository
}

/** [AppModule] unless a test (or preview) provides another [FeatureDependencies]. */
val LocalFeatureDependencies = staticCompositionLocalOf<FeatureDependencies> { AppModule }
