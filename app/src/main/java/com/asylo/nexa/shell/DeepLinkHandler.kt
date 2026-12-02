// DeepLinkHandler - Parses launch intents into the AuthGate and applies them after sign-in.
package com.asylo.nexa.shell

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.asylo.nexa.core.navigation.NotificationRoute
import com.asylo.nexa.core.navigation.NotificationTarget

object DeepLinkHandler {

    /** Validates [intent]'s extras and stores the target in [authGate]; invalid input is dropped. */
    fun handle(intent: Intent?, authGate: AuthGateViewModel) {
        authGate.onDeepLink(NotificationRoute.parse(intent))
    }

    /**
     * Applies [target]: Chat opens only if [peerExists] says the peer is known to [ownerUserId]
     * (contacts or stored profile); otherwise, and for Conversations, the Chats root is shown.
     */
    suspend fun apply(
        target: NotificationTarget,
        navigator: Navigator,
        ownerUserId: String,
        peerExists: suspend (deviceId: String, ownerUserId: String) -> Boolean,
    ) {
        val chatAllowed = target is NotificationTarget.Chat && peerExists(target.peerId, ownerUserId)
        navigator.openDeepLink(target, chatAllowed)
    }
}

/** Applies the gate's pending deep link inside the signed-in graph, then clears it. */
@Composable
fun PendingDeepLinkEffect(
    authGate: AuthGateViewModel,
    navigator: Navigator,
    ownerUserId: String,
    peerExists: suspend (deviceId: String, ownerUserId: String) -> Boolean,
) {
    val pending by authGate.pendingDeepLink.collectAsState()
    LaunchedEffect(pending, ownerUserId) {
        val target = pending ?: return@LaunchedEffect
        DeepLinkHandler.apply(target, navigator, ownerUserId, peerExists)
        authGate.consumeDeepLink()
    }
}
