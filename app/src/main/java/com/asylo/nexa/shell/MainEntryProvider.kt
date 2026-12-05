// MainEntryProvider - Maps every signed-in route to its feature entry function and NavEntry metadata.
package com.asylo.nexa.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.NavEntry
import com.asylo.nexa.core.navigation.NexaRoute
import com.asylo.nexa.core.navigation.PrimerReason
import com.asylo.nexa.core.navigation.ScanPurpose
import com.asylo.nexa.core.navigation.ScanResult
import com.asylo.nexa.core.navigation.TopLevelDestination
import com.asylo.nexa.feature.about.AboutRoute
import com.asylo.nexa.feature.about.LicensesRoute
import com.asylo.nexa.feature.chat.ChatRoute
import com.asylo.nexa.feature.controlpanel.ControlPanelRoute
import com.asylo.nexa.feature.controlpanel.RelayQueueRoute
import com.asylo.nexa.feature.conversations.ConversationsRoute
import com.asylo.nexa.feature.groups.GroupsRoute
import com.asylo.nexa.feature.identity.YouRoute
import com.asylo.nexa.feature.identity.finddevice.FindDeviceRoute
import com.asylo.nexa.feature.identity.profile.ChangePasswordRoute
import com.asylo.nexa.feature.identity.profile.ProfileEditRoute
import com.asylo.nexa.feature.identity.scanner.ScannerRoute
import com.asylo.nexa.feature.networking.NearbyRoute
import com.asylo.nexa.feature.onboarding.permissions.PermissionsPrimerRoute
import com.asylo.nexa.feature.peers.PeerDetailRoute
import com.asylo.nexa.feature.peers.VerifyPeerRoute
import com.asylo.nexa.feature.safety.SafetyRoute
import com.asylo.nexa.feature.settings.SettingsRoute

/**
 * Builds the NavEntry for [route] on [tab]'s stack. The content key is prefixed with the tab so the
 * same route (e.g. one Chat) can sit on two tab stacks without colliding in the saveable-state and
 * ViewModel-store decorators.
 */
fun mainEntry(tab: TopLevelDestination, route: NexaRoute, navigator: Navigator): NavEntry<NexaRoute> =
    NavEntry(
        key = route,
        contentKey = "${tab.name}:$route",
        metadata = RouteMetadata.forMainRoute(route),
    ) { key -> MainRouteContent(key, navigator) }

@Composable
private fun MainRouteContent(route: NexaRoute, navigator: Navigator) {
    val back: () -> Unit = { navigator.goBack() }
    val openChat: (String) -> Unit = { navigator.openChat(it) }
    val openPeer: (String) -> Unit = { navigator.navigate(NexaRoute.PeerDetail(it)) }
    val openScanner: () -> Unit = { navigator.navigate(NexaRoute.Scanner(ScanPurpose.Connect)) }
    val fixPermissions: () -> Unit = { navigator.navigate(NexaRoute.PermissionsPrimer(PrimerReason.Fix)) }
    val openSafety: () -> Unit = { navigator.navigate(NexaRoute.Safety) }
    val openControlPanel: () -> Unit = { navigator.navigate(NexaRoute.ControlPanel) }

    when (route) {
        is NexaRoute.PermissionsPrimer -> PermissionsPrimerRoute(
            firstRun = route.reason == PrimerReason.FirstRun,
            onDone = back,
            onBack = back,
        )
        NexaRoute.Conversations -> ConversationsRoute(
            onOpenChat = openChat,
            onOpenPeer = openPeer,
            onOpenScanner = openScanner,
            onOpenNearby = { navigator.selectTab(TopLevelDestination.Nearby) },
            onOpenGroups = { navigator.navigate(NexaRoute.Groups) },
            onFixPermissions = fixPermissions,
        )
        NexaRoute.Nearby -> NearbyRoute(
            onOpenChat = openChat,
            onOpenPeer = openPeer,
            onOpenScanner = openScanner,
            onOpenControlPanel = openControlPanel,
            onShowMyCode = { navigator.selectTab(TopLevelDestination.You) },
            onFixPermissions = fixPermissions,
        )
        NexaRoute.You -> YouRoute(
            onOpenSettings = { navigator.navigate(NexaRoute.Settings) },
            onOpenScanner = openScanner,
            onOpenProfileEdit = { navigator.navigate(NexaRoute.ProfileEdit) },
            onOpenControlPanel = openControlPanel,
            onOpenSafety = openSafety,
            onOpenGroups = { navigator.navigate(NexaRoute.Groups) },
            onOpenAbout = { navigator.navigate(NexaRoute.About) },
        )
        is NexaRoute.Chat -> ChatRoute(
            peerId = route.peerId,
            onBack = back,
            onOpenPeer = { openPeer(route.peerId) },
            onOpenSafety = openSafety,
            onVerifyPeer = { navigator.navigate(NexaRoute.VerifyPeer(route.peerId)) },
        )
        is NexaRoute.PeerDetail -> PeerDetailRoute(
            peerId = route.peerId,
            onBack = back,
            onOpenChat = openChat,
            onVerify = { navigator.navigate(NexaRoute.VerifyPeer(route.peerId)) },
            onOpenSafety = openSafety,
        )
        is NexaRoute.VerifyPeer -> VerifyPeerRoute(
            peerId = route.peerId,
            scannedDeviceId = navigator.pendingScanResult
                ?.takeIf { it.verifyPeerId == route.peerId }
                ?.deviceId,
            onScannedDeviceIdConsumed = { navigator.consumeScanResult() },
            onBack = back,
            onVerified = back,
            onScanQr = { navigator.navigate(NexaRoute.Scanner(ScanPurpose.Verify, route.peerId)) },
        )
        is NexaRoute.Scanner -> ScannerRoute(
            forVerification = route.purpose == ScanPurpose.Verify,
            onDeviceScanned = { deviceId -> onScanned(route, deviceId, navigator) },
            onBack = back,
            onShowMyCode = { navigator.selectTab(TopLevelDestination.You) },
        )
        is NexaRoute.FindDevice -> FindDeviceRoute(
            deviceId = route.deviceId,
            onBack = back,
            onOpenChat = { navigator.replaceTop(NexaRoute.Chat(it)) },
            onOpenNearby = {
                navigator.goBack()
                navigator.selectTab(TopLevelDestination.Nearby)
            },
        )
        NexaRoute.ControlPanel -> ControlPanelRoute(
            onBack = back,
            onOpenPeer = openPeer,
            onOpenRelayQueue = { navigator.navigate(NexaRoute.RelayQueue) },
            onFixPermissions = fixPermissions,
        )
        NexaRoute.RelayQueue -> RelayQueueRoute(onBack = back, onOpenChat = openChat)
        NexaRoute.Settings -> SettingsRoute(
            onBack = back,
            onOpenProfileEdit = { navigator.navigate(NexaRoute.ProfileEdit) },
            onOpenSafety = openSafety,
            onOpenAbout = { navigator.navigate(NexaRoute.About) },
        )
        NexaRoute.Safety -> SafetyRoute(
            onBack = back,
            onVerifySomeone = { navigator.selectTab(TopLevelDestination.Nearby) },
        )
        NexaRoute.ProfileEdit -> ProfileEditRoute(
            onBack = back,
            onChangePassword = { navigator.navigate(NexaRoute.ChangePassword) },
        )
        NexaRoute.ChangePassword -> ChangePasswordRoute(onBack = back, onDone = back)
        NexaRoute.Groups -> GroupsRoute(onBack = back)
        NexaRoute.About -> AboutRoute(onBack = back, onOpenLicenses = { navigator.navigate(NexaRoute.Licenses) })
        NexaRoute.Licenses -> LicensesRoute(onBack = back)
        // Signed-out routes never belong in the signed-in graph: drop them.
        NexaRoute.Welcome, is NexaRoute.StandardAuth, NexaRoute.GhostSetup ->
            LaunchedEffect(route) { navigator.goBack() }
    }
}

/** Connect scans replace the scanner with FindDevice; Verify scans return to VerifyPeer. */
private fun onScanned(route: NexaRoute.Scanner, deviceId: String, navigator: Navigator) {
    val verifyPeerId = route.verifyPeerId
    if (route.purpose == ScanPurpose.Verify && verifyPeerId != null) {
        navigator.deliverScanResult(ScanResult(verifyPeerId = verifyPeerId, deviceId = deviceId))
    } else {
        navigator.replaceTop(NexaRoute.FindDevice(deviceId))
    }
}
