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
 * The domain-typed getters feature screens may use (blueprint section 1: features depend on the
 * core packages and these getters only). [AppModule] implements it in production; Robolectric
 * tests provide fakes through [LocalFeatureDependencies], so no transport, key store or libsodium
 * loads.
 *
 * Routes read [LocalFeatureDependencies] during composition but touch its getters only inside
 * their `viewModelFactory { initializer { ... } }`, so nothing is built before a ViewModel needs it.
 * Legacy View Activities keep using [AppModule] directly until the P6 cutover.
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
