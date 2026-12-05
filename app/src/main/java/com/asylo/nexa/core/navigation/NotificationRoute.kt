// NotificationRoute - The only deep-link contract: intent extras from notifications, validated.
package com.asylo.nexa.core.navigation

import android.content.Context
import android.content.Intent

/** A validated deep-link destination. */
sealed interface NotificationTarget {
    data object Conversations : NotificationTarget
    data class Chat(val peerId: String) : NotificationTarget
}

/**
 * Deep links arrive as two string extras on the MainActivity intent:
 * - [EXTRA_ROUTE]: [ROUTE_CONVERSATIONS] or [ROUTE_CHAT]
 * - [EXTRA_PEER_ID]: a UUID device ID, required for [ROUTE_CHAT]
 *
 * Anything else (unknown route, missing or malformed peer ID, path tricks such as `../x`) parses
 * to null for an unknown route, or degrades to [NotificationTarget.Conversations] for a chat
 * link whose peer ID is invalid. Extras are untrusted: any app can start an exported launcher
 * alias with them.
 */
object NotificationRoute {
    const val EXTRA_ROUTE = "com.asylo.nexa.extra.ROUTE"
    const val EXTRA_PEER_ID = "com.asylo.nexa.extra.PEER_ID"

    const val ROUTE_CONVERSATIONS = "conversations"
    const val ROUTE_CHAT = "chat"

    /** Fully-qualified MainActivity class (core must not import the app entry point). */
    private const val MAIN_ACTIVITY_CLASS = "com.asylo.nexa.MainActivity"

    private const val MAX_EXTRA_LENGTH = 64
    private val UUID_REGEX =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /** Whether [value] is a well-formed UUID device ID. */
    fun isValidPeerId(value: String?): Boolean =
        value != null && value.length <= MAX_EXTRA_LENGTH && UUID_REGEX.matches(value)

    /**
     * Pure parsing rule (JVM-tested).
     * - [ROUTE_CONVERSATIONS] -> Conversations (any peer ID is ignored)
     * - [ROUTE_CHAT] with a valid UUID -> Chat(peerId, lower-cased)
     * - [ROUTE_CHAT] with a missing or invalid peer ID -> Conversations
     * - anything else -> null (no deep link)
     */
    fun parse(route: String?, peerId: String?): NotificationTarget? {
        if (route == null || route.length > MAX_EXTRA_LENGTH) return null
        return when (route) {
            ROUTE_CONVERSATIONS -> NotificationTarget.Conversations
            ROUTE_CHAT -> if (isValidPeerId(peerId)) {
                NotificationTarget.Chat(peerId!!.lowercase())
            } else {
                NotificationTarget.Conversations
            }
            else -> null
        }
    }

    /** Reads and validates the extras of [intent]. Malformed extras bundles parse to null. */
    fun parse(intent: Intent?): NotificationTarget? {
        if (intent == null) return null
        // Reopening from Recents re-delivers the original notification intent: never replay it.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        return runCatching {
            parse(intent.getStringExtra(EXTRA_ROUTE), intent.getStringExtra(EXTRA_PEER_ID))
        }.getOrNull()
    }

    /** Builds the intent a notification uses to open [target] in MainActivity (single top). */
    fun intentFor(context: Context, target: NotificationTarget): Intent =
        Intent().setClassName(context, MAIN_ACTIVITY_CLASS)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply {
                when (target) {
                    NotificationTarget.Conversations -> putExtra(EXTRA_ROUTE, ROUTE_CONVERSATIONS)
                    is NotificationTarget.Chat -> {
                        putExtra(EXTRA_ROUTE, ROUTE_CHAT)
                        putExtra(EXTRA_PEER_ID, target.peerId)
                    }
                }
            }

    /** Compact string form for SavedStateHandle; [decode] re-validates it. */
    fun encode(target: NotificationTarget): String = when (target) {
        NotificationTarget.Conversations -> ROUTE_CONVERSATIONS
        is NotificationTarget.Chat -> "$ROUTE_CHAT:${target.peerId}"
    }

    /** Inverse of [encode]; returns null for anything that does not validate. */
    fun decode(value: String?): NotificationTarget? {
        if (value == null) return null
        val route = value.substringBefore(':')
        val peer = value.substringAfter(':', missingDelimiterValue = "").ifEmpty { null }
        return parse(route, peer)
    }
}
