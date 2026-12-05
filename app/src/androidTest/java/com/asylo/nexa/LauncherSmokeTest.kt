// LauncherSmokeTest - The installed app keeps its upgrade contract and starts from its launcher icon.
package com.asylo.nexa

import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke test on a real device: the launcher icon of an existing install (component
 * `ui.LoginScreen`, an alias kept from before the redesign) still opens the app, and it settles on
 * Welcome (signed out) or Chats (a remembered account). It makes no assumption about who is signed
 * in and changes nothing.
 */
@RunWith(AndroidJUnit4::class)
class LauncherSmokeTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun the_installed_app_keeps_its_application_id() {
        // Storage and upgrade contract: never change (folded in from the old ExampleInstrumentedTest).
        assertEquals("com.example.nexausingnearby", targetContext.packageName)
    }

    @Test
    fun the_only_launcher_entry_is_the_legacy_alias_of_main_activity() {
        val launcherQuery = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(targetContext.packageName)
        val launchers = targetContext.packageManager.queryIntentActivities(launcherQuery, 0)

        assertEquals(listOf(LAUNCHER_ALIAS), launchers.map { it.activityInfo.name })
        assertEquals(MainActivity::class.java.name, launchers.single().activityInfo.targetActivity)
    }

    @Test
    fun the_launcher_component_resumes_main_activity_on_welcome_or_chats() {
        val launch = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(targetContext.packageName, LAUNCHER_ALIAS))

        ActivityScenario.launch<MainActivity>(launch).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            val activity = scenario.current()
            assertEquals("com.asylo.nexa.MainActivity", activity.javaClass.name)
            // Started through the alias: the framework keeps the alias as the component.
            assertEquals(LAUNCHER_ALIAS, activity.componentName.className)

            compose.waitUntil("Welcome or Chats is shown", UI_TIMEOUT_MS) {
                compose.exists(welcomeScreen) || compose.exists(chatsScreen)
            }
            if (compose.exists(welcomeScreen)) {
                val ghostCard = hasText(string(R.string.onboarding_welcome_ghost_title)) and hasClickAction()
                val standardCard = hasText(string(R.string.onboarding_welcome_standard_title)) and hasClickAction()
                assertTrue("Welcome offers Ghost", compose.exists(ghostCard))
                assertTrue("Welcome offers a Standard account", compose.exists(standardCard))
            } else {
                compose.onNode(navTab(R.string.nav_tab_chats)).assertIsSelected()
            }
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }
}
