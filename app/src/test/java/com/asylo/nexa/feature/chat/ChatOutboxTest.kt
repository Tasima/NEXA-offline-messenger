package com.asylo.nexa.feature.chat

import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.domain.model.SendResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ChatOutboxTest {

    private val owner = MutableStateFlow<String?>("me")

    @Test
    fun forget_sent_keeps_sending_and_failed_entries() = runTest(UnconfinedTestDispatcher()) {
        val outbox = ChatOutbox(backgroundScope, owner)
        val gate = CompletableDeferred<SendResult>()
        outbox.send(AMARA, "a", "sent", 1L) { SendResult.Sent("bundle-a") }
        outbox.send(AMARA, "b", "failed", 2L) { SendResult.Failed(SendFailure.UNKNOWN) }
        outbox.send(AMARA, "c", "sending", 3L) { gate.await() }

        outbox.forgetSent(AMARA)
        assertEquals(listOf("b", "c"), outbox.pending(AMARA).first().map { it.clientId })
        gate.complete(SendResult.Sent("bundle-c"))
    }

    @Test
    fun a_throwing_send_is_recorded_as_failed() = runTest(UnconfinedTestDispatcher()) {
        val outbox = ChatOutbox(backgroundScope, owner)
        val result = outbox.send(AMARA, "a", "hi", 1L) { throw IOException("radio gone") }
        assertEquals(SendResult.Failed(SendFailure.UNKNOWN), result.await())
        assertEquals(PendingStatus.Failed(SendFailure.UNKNOWN), outbox.pending(AMARA).first().single().status)
    }

    @Test
    fun only_failed_entries_can_be_retried() = runTest(UnconfinedTestDispatcher()) {
        val outbox = ChatOutbox(backgroundScope, owner)
        outbox.send(AMARA, "a", "hi", 1L) { SendResult.Sent("bundle-a") }
        assertNull(outbox.retry(AMARA, "a", 2L) { SendResult.Sent("again") })

        outbox.send(AMARA, "b", "yo", 3L) { SendResult.Failed(SendFailure.NO_PEER_KEY) }
        val retried = outbox.retry(AMARA, "b", 4L) { text -> SendResult.Sent("bundle-$text") }
        assertEquals("yo", retried?.text)
        assertEquals(SendResult.Sent("bundle-yo"), retried?.result?.await())
        val entry = outbox.pending(AMARA).first().single { it.clientId == "b" }
        assertEquals(PendingStatus.Sent("bundle-yo"), entry.status)
        assertEquals(4L, entry.createdAtMillis)
    }

    @Test
    fun entries_belong_to_the_peer_they_were_sent_to() = runTest(UnconfinedTestDispatcher()) {
        val outbox = ChatOutbox(backgroundScope, owner)
        outbox.send(AMARA, "a", "hi", 1L) { SendResult.Failed(SendFailure.UNKNOWN) }
        outbox.send(THANDI, "b", "hi", 2L) { SendResult.Failed(SendFailure.UNKNOWN) }
        assertEquals(listOf("a"), outbox.pending(AMARA).first().map { it.clientId })
        assertEquals(listOf("b"), outbox.pending(THANDI).first().map { it.clientId })
    }
}
