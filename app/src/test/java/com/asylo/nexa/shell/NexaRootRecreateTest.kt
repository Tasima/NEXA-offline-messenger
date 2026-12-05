package com.asylo.nexa.shell

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.ui.SecureScreen
import com.asylo.nexa.di.LocalFeatureDependencies
import com.asylo.nexa.feature.conversations.CONVERSATIONS_SCREEN_TAG
import com.asylo.nexa.feature.onboarding.ScriptedSession
import com.asylo.nexa.feature.onboarding.ghost.GhostSetupViewModel
import com.asylo.nexa.testing.FakeFeatureDependencies
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Robolectric, end to end: NexaRoot over [FakeFeatureDependencies] in a real Activity that sets
 * its content in onCreate (as MainActivity does), recreated as on a rotation. Android destroys the
 * old Activity (its composition disposes and releases its request) before it creates the new one,
 * whose composition then acquires again; requests are counted per Activity, so the new window
 * must end up FLAG_SECURE with exactly its own requests.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class NexaRootRecreateTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private var hosting: Application.ActivityLifecycleCallbacks? = null

    @After
    fun tearDown() {
        hosting?.let(app::unregisterActivityLifecycleCallbacks)
    }

    /**
     * Every Activity created from now on shows NexaRoot right after its onCreate, like MainActivity.
     * [gate] is shared by all of them: it is Activity-scoped and survives a configuration change.
     */
    private fun hostNexaRoot(session: SessionRepository, features: FakeFeatureDependencies): AuthGateViewModel {
        val gate = AuthGateViewModel(session, SavedStateHandle())
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPostCreated(activity: Activity, savedInstanceState: Bundle?) {
                (activity as ComponentActivity).setContent {
                    CompositionLocalProvider(LocalFeatureDependencies provides features) { NexaRoot(authGate = gate) }
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        }
        app.registerActivityLifecycleCallbacks(callbacks)
        hosting = callbacks
        return gate
    }

    private fun Activity.isSecure(): Boolean =
        window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    private fun ActivityScenario<ComponentActivity>.current(): Activity {
        lateinit var activity: Activity
        onActivity { activity = it }
        return activity
    }

    @Test
    fun a_ghost_session_stays_secure_on_the_recreated_activity() {
        val session = FakeSessionRepository(SessionState.SignedIn(account(type = AccountType.GHOST)))
        hostNexaRoot(session, FakeFeatureDependencies(sessionRepository = session))

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            rule.waitForIdle()
            val old = scenario.current()
            rule.onNodeWithTag(CONVERSATIONS_SCREEN_TAG).assertIsDisplayed()
            assertTrue(old.isSecure())
            assertEquals(1, SecureScreen.requestCount(old))

            scenario.recreate()
            rule.waitForIdle()

            val recreated = scenario.current()
            assertNotSame(old, recreated)
            rule.onNodeWithTag(CONVERSATIONS_SCREEN_TAG).assertIsDisplayed()
            assertTrue(recreated.isSecure())
            assertEquals(1, SecureScreen.requestCount(recreated))
            // The destroyed Activity's composition released its own request, but never cleared the
            // window: the platform may hand that window to the recreated Activity.
            assertEquals(0, SecureScreen.requestCount(old))
            assertTrue(old.isSecure())
        }
    }

    @Test
    fun a_recreated_activity_clears_a_flag_it_no_longer_needs() {
        val session = FakeSessionRepository(SessionState.SignedIn(account(type = AccountType.GHOST)))
        hostNexaRoot(session, FakeFeatureDependencies(sessionRepository = session))

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            rule.waitForIdle()
            val old = scenario.current()
            assertTrue(old.isSecure())
            // During the change the Ghost session ends, and the new Activity is handed a window
            // that still carries FLAG_SECURE (as when the platform preserves the old window).
            val handOver = object : Application.ActivityLifecycleCallbacks {
                override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                    if (activity === old) return
                    session.session.value = SessionState.SignedOut
                    activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            }
            app.registerActivityLifecycleCallbacks(handOver)
            try {
                scenario.recreate()
                rule.waitForIdle()
            } finally {
                app.unregisterActivityLifecycleCallbacks(handOver)
            }

            val recreated = scenario.current()
            assertNotSame(old, recreated)
            rule.onNodeWithText("Ghost").assertExists() // signed out: onboarding
            assertEquals(0, SecureScreen.requestCount(recreated))
            assertFalse(recreated.isSecure())
        }
    }

    @Test
    fun the_held_ghost_ready_step_keeps_both_requests_on_the_recreated_activity() {
        val session = ScriptedSession(SessionState.SignedOut)
        val gate = hostNexaRoot(session, FakeFeatureDependencies(sessionRepository = session))

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            rule.waitForIdle()
            assertFalse(scenario.current().isSecure())
            createGhost()
            val old = scenario.current()
            assertTrue(gate.holdOnboarding.value)
            assertEquals(2, SecureScreen.requestCount(old))

            scenario.recreate()
            rule.waitForIdle()

            val recreated = scenario.current()
            assertNotSame(old, recreated)
            rule.onNodeWithText("You're a Ghost").assertIsDisplayed()
            // GhostSetup's own request plus the shell's request for the Ghost session.
            assertTrue(recreated.isSecure())
            assertEquals(2, SecureScreen.requestCount(recreated))
            assertEquals(0, SecureScreen.requestCount(old))

            rule.onNodeWithText("Enter NEXA").performScrollTo().performClick()
            rule.waitForIdle()
            rule.onNodeWithTag(CONVERSATIONS_SCREEN_TAG).assertIsDisplayed()
            assertTrue(recreated.isSecure())
            assertEquals(1, SecureScreen.requestCount(recreated))
        }
    }

    private fun createGhost() {
        rule.onNodeWithText("Ghost").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("I understand").performScrollTo().performClick()
        rule.onNodeWithText("Create Ghost identity").performScrollTo().performClick()
        rule.waitForIdle()
        // The fake signs in as a Ghost at once; the Creating step lasts at least MIN_CREATING_MS.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(GhostSetupViewModel.MIN_CREATING_MS + 100))
        rule.waitUntil(TIMEOUT_MS) { rule.onAllNodes(hasText("You're a Ghost")).fetchSemanticsNodes().isNotEmpty() }
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
