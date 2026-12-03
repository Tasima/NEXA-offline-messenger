package com.asylo.nexa.feature.chat

import com.asylo.nexa.testing.FakeFeatureDependencies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

/** The outbox outlives each Chat screen: one per FeatureDependencies, never shared between them. */
class ChatDependenciesTest {

    private fun features() = FakeFeatureDependencies(appScope = CoroutineScope(Job()))

    @Test
    fun every_chat_built_from_the_same_dependencies_shares_one_outbox() {
        val features = features()
        val first = ChatDependencies.from(features)
        val second = ChatDependencies.from(features)

        assertSame(first.outbox, second.outbox)
        assertSame(features.messaging, first.messaging)
        assertSame(features.networking, first.networking)
        assertSame(features.identityRepository, first.identity)
        assertSame(features.settings, first.settings)
        assertSame(features.mesh, first.mesh)
        assertSame(features.deviceStatus, first.deviceStatus)
    }

    @Test
    fun other_dependencies_get_their_own_outbox() {
        assertNotSame(ChatDependencies.from(features()).outbox, ChatDependencies.from(features()).outbox)
    }
}
