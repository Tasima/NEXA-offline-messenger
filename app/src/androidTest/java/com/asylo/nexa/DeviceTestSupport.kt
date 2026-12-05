// DeviceTestSupport - Shared helpers for the instrumented tests: strings, session seam, screens, intents.
package com.asylo.nexa

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.util.Consumer
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.navigation.NotificationTarget
import com.asylo.nexa.di.AppModule
import com.asylo.nexa.feature.chat.CHAT_SCREEN_TAG
import com.asylo.nexa.feature.conversations.CONVERSATIONS_SCREEN_TAG
import com.asylo.nexa.feature.onboarding.welcome.WELCOME_SCREEN_TAG
import com.asylo.nexa.shell.AuthGateViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Generous on purpose: on a loaded emulator the first frame of a run took 12 s. Waits end as soon
 * as their condition holds, so passing runs never pay for it.
 */
const val UI_TIMEOUT_MS = 60_000L

/** The exact launcher component of the manifest (an alias kept from the pre-redesign app). */
const val LAUNCHER_ALIAS = "ui.LoginScreen"

val targetContext: Context
    get() = InstrumentationRegistry.getInstrumentation().targetContext

/** Copy comes from the app's resources, never hard-coded, so the tests follow wording changes. */
fun string(@StringRes id: Int): String = targetContext.getString(id)

/**
 * Signs in and out through the app's own [com.asylo.nexa.core.domain.repository.SessionRepository]
 * (the same one the UI uses), never by clearing app data: the emulator's other accounts stay.
 */
object TestSession {

    private val repository get() = AppModule.sessionRepository

    /** A normal sign-out: the Ghost vault is kept, so the Ghost can be resumed later. */
    fun signOut() = runBlocking { repository.signOut(SignOutMode.NORMAL) }

    /** Resumes the Ghost already on this phone, or creates one when there is none. */
    fun signInAsGhost() = runBlocking {
        val resumable = repository.ghostStatus() is GhostStatus.Resumable
        var result = repository.continueAsGhost(newIdentity = !resumable)
        // The vault pointed at an account that no longer exists (it was cleared): start a new one.
        if (result is GhostResult.Orphaned) result = repository.continueAsGhost(newIdentity = true)
        check(result is GhostResult.Ready) { "Ghost sign-in failed: ${result::class.simpleName}" }
    }

    /** The signed-in account's ID. */
    fun activeUserId(): String = checkNotNull(repository.activeUserId.value) { "Nobody is signed in" }

    /**
     * Stores a new peer row for the signed-in account and returns its device ID: the shell opens a
     * Chat deep link only for a peer the account knows.
     */
    fun seedKnownPeer(): String = runBlocking {
        val deviceId = UUID.randomUUID().toString()
        AppModule.peerRepository.upsertPeerProfile(
            deviceId = deviceId,
            displayName = null,
            lastEndpointId = null,
            ownerUserId = activeUserId(),
        )
        check(AppModule.peerRepository.getPeerProfile(deviceId, activeUserId()) != null) { "The peer was not stored" }
        deviceId
    }
}

/** The plain intent that starts MainActivity directly (no launcher category, no deep link). */
fun mainActivityIntent(): Intent = Intent(targetContext, MainActivity::class.java)

/** Whether any node, in any window (dialogs included), matches [matcher] right now. */
fun ComposeTestRule.exists(matcher: SemanticsMatcher): Boolean =
    onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

fun ComposeTestRule.waitFor(matcher: SemanticsMatcher, timeoutMillis: Long = UI_TIMEOUT_MS) =
    waitUntil(matcher.description, timeoutMillis) { exists(matcher) }

/** A bottom-bar (or rail) tab: its label plus the Selected property, so a screen title never matches. */
fun navTab(@StringRes label: Int): SemanticsMatcher = hasText(string(label)) and isSelectable()

val welcomeScreen: SemanticsMatcher get() = hasTestTag(WELCOME_SCREEN_TAG)

val chatsScreen: SemanticsMatcher get() = hasTestTag(CONVERSATIONS_SCREEN_TAG)

val chatScreen: SemanticsMatcher get() = hasTestTag(CHAT_SCREEN_TAG)

fun ComposeTestRule.waitForWelcome() = waitFor(welcomeScreen)

/**
 * Waits after sign-in until [condition] holds. A phone without the Nearby permissions is offered
 * the first-run permissions primer once after sign-in: it is left with "Continue without nearby".
 */
fun ComposeTestRule.waitPastPrimer(description: String, condition: () -> Boolean) {
    val leavePrimer = hasText(string(R.string.onboarding_primer_continue_without)) and hasClickAction()
    waitUntil(description, UI_TIMEOUT_MS) {
        if (exists(leavePrimer)) onNode(leavePrimer).performScrollTo().performClick()
        condition()
    }
}

/** Waits for the Chats tab root. */
fun ComposeTestRule.waitForChats() {
    val chatsTab = navTab(R.string.nav_tab_chats) and isSelected()
    waitPastPrimer("Chats is the selected tab and shows its list") { exists(chatsScreen) && exists(chatsTab) }
}

/** Waits for an open conversation. */
fun ComposeTestRule.waitForChat() = waitPastPrimer("A chat is open") { exists(chatScreen) }

/** Gives a wrongly applied deep link every chance to navigate before the test looks. */
fun ComposeTestRule.settle(millis: Long = 1_000L) {
    waitForIdle()
    mainClock.advanceTimeBy(millis)
    waitForIdle()
}

fun ComposeTestRule.openTab(@StringRes label: Int) {
    waitFor(navTab(label))
    onNode(navTab(label)).performClick()
    waitFor(navTab(label) and isSelected())
}

/** The Activity on screen, read on the main thread. */
fun <A : Activity> ActivityScenario<A>.current(): A {
    lateinit var activity: A
    onActivity { activity = it }
    return activity
}

/** Whether the Activity's window blocks screenshots, recordings and the Recents thumbnail. */
fun ActivityScenario<out Activity>.isSecure(): Boolean {
    var secure = false
    onActivity { secure = it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0 }
    return secure
}

/** The deep link MainActivity's auth gate is holding for after sign-in (null: none). */
fun ActivityScenario<MainActivity>.pendingDeepLink(): NotificationTarget? {
    var pending: NotificationTarget? = null
    onActivity { activity ->
        // The Activity's own instance: same store, same default key as `by viewModels`.
        val gate = ViewModelProvider(activity, AuthGateViewModel.Factory)[AuthGateViewModel::class.java]
        pending = gate.pendingDeepLink.value
    }
    return pending
}

/**
 * Starts [intent] from the running MainActivity, as a notification would while the app is in front
 * (single top: the same instance gets it through onNewIntent), and returns once it was delivered.
 * MainActivity's own new-intent listener was added first, so it has already handled the intent.
 */
fun ActivityScenario<MainActivity>.deliverNewIntent(intent: Intent) {
    val delivered = CountDownLatch(1)
    val listener = Consumer<Intent> { delivered.countDown() }
    onActivity { activity ->
        activity.addOnNewIntentListener(listener)
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
    try {
        assertTrue("MainActivity never received the new intent", delivered.await(UI_TIMEOUT_MS, TimeUnit.MILLISECONDS))
    } finally {
        onActivity { it.removeOnNewIntentListener(listener) }
    }
}
