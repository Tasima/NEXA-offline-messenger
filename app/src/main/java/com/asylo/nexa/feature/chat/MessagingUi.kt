// MessagingUi - UI models and pure mappers shared by the Chats list and the Chat screen.
package com.asylo.nexa.feature.chat

// TODO(P5-merge): features may depend only on core (blueprint section 1), but feature/conversations
//  imports this file and MessageTime.kt. Move both (PeerPresenceUi, MessagingUiMapper,
//  toPresenceState, reasonRes, MessageDays, formatListTimestamp, ...) to core/ui (package
//  com.asylo.nexa.core.ui.messaging) and update the imports in feature/chat and feature/conversations.

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.PresenceState
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.ui.RelativeTime
import com.asylo.nexa.core.ui.label
import kotlin.math.ceil

/**
 * Reachability of a peer as kept in UI state. Times stay raw so the UI formats them with the
 * minute ticker ([toPresenceState]); [Unknown] renders no presence label at all.
 */
@Immutable
sealed interface PeerPresenceUi {
    data object Connected : PeerPresenceUi
    data object InRange : PeerPresenceUi
    data object Connecting : PeerPresenceUi
    data class Away(val lastSeenMillis: Long) : PeerPresenceUi
    data object Unknown : PeerPresenceUi
}

/** A mesh problem that keeps messages from leaving this phone (radio or mesh state, not permissions). */
enum class MeshProblem { RadiosOff, MeshOff }

/** Pure rules shared by the conversation list and the chat (JVM-tested). */
object MessagingUiMapper {

    private const val MINUTE_MS = 60_000L

    /**
     * The fixed store-and-forward window the UI promises ("NEXA retries for 1 hour"). It mirrors
     * the data layer's DTN TTL, which features may not import; summaries don't carry the end time.
     * TODO(P5-merge): add `lastRelayWindowEndsAt` to ConversationSummary (set in DeliveryMapper.toSummary)
     *  and drop this copy of the window length.
     */
    const val RELAY_WINDOW_MS = 60 * MINUTE_MS

    /** Connected beats in range (discovered with a known device id) beats a stored last-seen time. */
    fun presenceOf(
        peerId: String,
        connectivity: ConnectivityState,
        discovered: Collection<PeerEntity>,
        lastSeenMillis: Long?,
    ): PeerPresenceUi = when {
        peerId in connectivity.connectedDeviceIds -> PeerPresenceUi.Connected
        discovered.any { it.deviceId == peerId } -> PeerPresenceUi.InRange
        lastSeenMillis != null && lastSeenMillis > 0L -> PeerPresenceUi.Away(lastSeenMillis)
        else -> PeerPresenceUi.Unknown
    }

    /** Domain delivery state to the design-system glyph; null (incoming) stays null. */
    fun deliveryOf(state: DeliveryState?): DeliveryIndicator? = when (state) {
        DeliveryState.QUEUED -> DeliveryIndicator.Queued
        DeliveryState.FORWARDED -> DeliveryIndicator.Forwarded
        DeliveryState.DELIVERED -> DeliveryIndicator.Delivered
        DeliveryState.EXPIRED -> DeliveryIndicator.Expired
        DeliveryState.FAILED -> DeliveryIndicator.Failed
        DeliveryState.UNKNOWN -> DeliveryIndicator.Unknown
        null -> null
    }

    /** OPEN (or unknown peer) is Unverified: only a verified fingerprint makes a peer Trusted. */
    fun trustOf(visibility: PeerVisibility?): TrustLevel = when (visibility) {
        PeerVisibility.TRUSTED -> TrustLevel.Trusted
        PeerVisibility.BLOCKED -> TrustLevel.Blocked
        PeerVisibility.OPEN, null -> TrustLevel.Unverified
    }

    /** End of the relay window for a summary's last message (queued or forwarded only). */
    fun relayWindowEndsAt(sentAtMillis: Long, delivery: DeliveryState?): Long? = when (delivery) {
        DeliveryState.QUEUED, DeliveryState.FORWARDED -> sentAtMillis + RELAY_WINDOW_MS
        else -> null
    }

    /** NEXA keeps retrying only while the 1h relay window is open. */
    fun isRetrying(relayEndsAt: Long?, nowMillis: Long): Boolean = relayEndsAt != null && nowMillis < relayEndsAt

    /** Fraction of the relay window already used, 0..1 (the ring depletes as it grows). */
    fun relayConsumed(sentAtMillis: Long, relayEndsAt: Long, nowMillis: Long): Float {
        val window = relayEndsAt - sentAtMillis
        if (window <= 0L) return 1f
        return ((nowMillis - sentAtMillis).toFloat() / window).coerceIn(0f, 1f)
    }

    /** Whole minutes left in the relay window, rounded up; 0 once it has closed. */
    fun minutesLeft(relayEndsAt: Long, nowMillis: Long): Int {
        val left = relayEndsAt - nowMillis
        if (left <= 0L) return 0
        return ceil(left.toDouble() / MINUTE_MS).toInt()
    }

    /**
     * Both radios off, then a mesh that is neither starting nor doing any radio work (the same rule
     * as the status bar's "Mesh off"). Null when messages can leave this phone.
     */
    fun meshProblem(device: DeviceStatus, mesh: MeshStatus, connectivity: ConnectivityState): MeshProblem? {
        if (device.bluetoothEnabled == false && device.wifiEnabled == false) return MeshProblem.RadiosOff
        val working = connectivity.isAdvertising || connectivity.isDiscovering ||
            connectivity.connectedDeviceIds.isNotEmpty() || connectivity.connectedEndpointIds.isNotEmpty()
        return if (working || mesh.phase == MeshPhase.Starting) null else MeshProblem.MeshOff
    }

    /** Bytes of a fingerprint's hex, used only as a deterministic identicon seed. */
    fun identiconSeed(fingerprintHex: String?): ByteArray? =
        fingerprintHex
            ?.chunked(2)
            ?.mapNotNull { it.toIntOrNull(16)?.toByte() }
            ?.toByteArray()
            ?.takeIf { it.isNotEmpty() }
}

/** Label for this presence at [nowMillis], or null when nothing honest can be said. */
@Composable
fun PeerPresenceUi.toPresenceState(nowMillis: Long): PresenceState? = when (this) {
    PeerPresenceUi.Connected -> PresenceState.Connected
    PeerPresenceUi.InRange -> PresenceState.InRange
    PeerPresenceUi.Connecting -> PresenceState.Connecting
    is PeerPresenceUi.Away -> PresenceState.Away(RelativeTime.of(lastSeenMillis, nowMillis).label())
    PeerPresenceUi.Unknown -> null
}

/** Short reason shown after "Not sent · ". */
@StringRes
fun SendFailure.reasonRes(): Int = when (this) {
    SendFailure.NO_SESSION -> R.string.chat_failure_no_session
    SendFailure.PEER_BLOCKED -> R.string.chat_failure_blocked
    SendFailure.RECIPIENT_NOT_TRUSTED -> R.string.chat_failure_not_trusted
    SendFailure.NO_PEER_KEY -> R.string.chat_failure_no_key
    SendFailure.ENCRYPTION_UNAVAILABLE -> R.string.chat_failure_encryption
    SendFailure.UNKNOWN -> R.string.chat_failure_unknown
}
