// ChatOutbox - Optimistic sends that outlive one Chat screen, so a late failure is never lost.
package com.asylo.nexa.feature.chat

import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.domain.model.SendResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update

/**
 * Sends that aren't stored yet, kept for the signed-in account across Chat screens.
 *
 * - A send can wait 7s or more for a connection, and the user may leave the chat meanwhile.
 *   Sends run in [scope] (the app scope in production), and their result is recorded here, so a
 *   failure shows as "Not sent · Retry" when the chat is opened again instead of vanishing.
 * - Failed sends were never stored anywhere else. They are kept in memory only (never persisted)
 *   until they are retried, re-sent from the composer, or another account signs in.
 * - Sent entries map a client id to its bundle id (stable list keys); the chat that started them
 *   drops them with [forgetSent] when it closes.
 */
class ChatOutbox(
    private val scope: CoroutineScope,
    private val activeOwner: StateFlow<String?>,
) {
    private data class Entry(val owner: String?, val peerId: String, val send: PendingSend)

    private val entries = MutableStateFlow<List<Entry>>(emptyList())

    /** Pending sends to [peerId] for the current account, oldest first. */
    fun pending(peerId: String): Flow<List<PendingSend>> =
        combine(entries, activeOwner) { list, owner ->
            list.filter { it.owner == owner && it.peerId == peerId }.map { it.send }
        }.distinctUntilChanged()

    /**
     * Adds a Sending entry and starts [send] in [scope]. A Failed entry with the same [text] to the
     * same peer is dropped: its text was put back in the composer and is being sent again.
     */
    fun send(
        peerId: String,
        clientId: String,
        text: String,
        createdAtMillis: Long,
        send: suspend () -> SendResult,
    ): Deferred<SendResult> {
        val owner = activeOwner.value
        val entry = Entry(owner, peerId, PendingSend(clientId, text, createdAtMillis, PendingStatus.Sending))
        entries.update { list ->
            list.filter { it.owner == owner && !(it.peerId == peerId && it.isFailedWith(text)) } + entry
        }
        return launch(owner, peerId, clientId, send)
    }

    /** Sends a Failed entry again under the same client id; null when there is nothing to retry. */
    fun retry(
        peerId: String,
        clientId: String,
        nowMillis: Long,
        send: suspend (text: String) -> SendResult,
    ): Retried? {
        val owner = activeOwner.value
        val target = entries.value.firstOrNull { it.matches(owner, peerId, clientId) && it.send.status is PendingStatus.Failed }
            ?: return null
        val text = target.send.text
        entries.update { list ->
            list.map {
                if (it.matches(owner, peerId, clientId)) {
                    it.copy(send = it.send.copy(status = PendingStatus.Sending, createdAtMillis = nowMillis))
                } else {
                    it
                }
            }
        }
        return Retried(text, launch(owner, peerId, clientId) { send(text) })
    }

    /** Drops the Sent entries for [peerId] (their messages are stored); Sending and Failed stay. */
    fun forgetSent(peerId: String) {
        val owner = activeOwner.value
        entries.update { list ->
            list.filterNot { it.owner == owner && it.peerId == peerId && it.send.status is PendingStatus.Sent }
        }
    }

    private fun launch(
        owner: String?,
        peerId: String,
        clientId: String,
        send: suspend () -> SendResult,
    ): Deferred<SendResult> = scope.async {
        val result = try {
            send()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SendResult.Failed(SendFailure.UNKNOWN)
        }
        val status = when (result) {
            is SendResult.Sent -> PendingStatus.Sent(result.messageId)
            is SendResult.Failed -> PendingStatus.Failed(result.reason)
        }
        entries.update { list ->
            list.map { if (it.matches(owner, peerId, clientId)) it.copy(send = it.send.copy(status = status)) else it }
        }
        result
    }

    private fun Entry.matches(owner: String?, peerId: String, clientId: String): Boolean =
        this.owner == owner && this.peerId == peerId && send.clientId == clientId

    private fun Entry.isFailedWith(text: String): Boolean = send.status is PendingStatus.Failed && send.text == text

    /** A retry that started: the text being sent and its result. */
    class Retried(val text: String, val result: Deferred<SendResult>)
}
