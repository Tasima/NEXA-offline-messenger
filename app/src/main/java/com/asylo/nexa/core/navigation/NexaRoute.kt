// NexaRoute - Every Navigation 3 destination of the Compose app
// (docs/ARCHITECTURE.md, "Navigation 3").
package com.asylo.nexa.core.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** How StandardAuth opens; the user can switch mode inside the screen (it is state, not a route). */
@Serializable
enum class AuthMode { SignIn, Create }

/** Why the permissions primer is shown: automatically after the first sign-in, or to fix access. */
@Serializable
enum class PrimerReason { FirstRun, Fix }

/** What a QR scan is for: connecting to a new device, or checking a peer's device ID. */
@Serializable
enum class ScanPurpose { Connect, Verify }

/**
 * Route keys. Only the app shell (`shell/`) builds and pushes these: feature screens take
 * navigation lambdas and never import routes.
 *
 * Arguments are IDs only (never entities), so every key survives process death through
 * kotlinx.serialization. Peer and device IDs are the app's UUID device IDs.
 */
@Serializable
sealed interface NexaRoute : NavKey {

    // --- Signed-out graph ---

    @Serializable
    data object Welcome : NexaRoute

    @Serializable
    data class StandardAuth(val mode: AuthMode) : NexaRoute

    @Serializable
    data object GhostSetup : NexaRoute

    // --- Shared by both graphs ---

    @Serializable
    data object About : NexaRoute

    @Serializable
    data object Licenses : NexaRoute

    // --- Main (signed-in) graph ---

    @Serializable
    data class PermissionsPrimer(val reason: PrimerReason) : NexaRoute

    /** Root of the Chats tab. */
    @Serializable
    data object Conversations : NexaRoute

    /** Root of the Nearby tab. */
    @Serializable
    data object Nearby : NexaRoute

    /** Root of the You tab. */
    @Serializable
    data object You : NexaRoute

    @Serializable
    data class Chat(val peerId: String) : NexaRoute

    @Serializable
    data class PeerDetail(val peerId: String) : NexaRoute

    @Serializable
    data class VerifyPeer(val peerId: String) : NexaRoute

    /** [verifyPeerId] is set only for [ScanPurpose.Verify]: the peer whose device ID is checked. */
    @Serializable
    data class Scanner(val purpose: ScanPurpose, val verifyPeerId: String? = null) : NexaRoute

    @Serializable
    data class FindDevice(val deviceId: String) : NexaRoute

    @Serializable
    data object ControlPanel : NexaRoute

    @Serializable
    data object RelayQueue : NexaRoute

    @Serializable
    data object Settings : NexaRoute

    @Serializable
    data object Safety : NexaRoute

    @Serializable
    data object ProfileEdit : NexaRoute

    @Serializable
    data object ChangePassword : NexaRoute

    @Serializable
    data object Groups : NexaRoute
}
