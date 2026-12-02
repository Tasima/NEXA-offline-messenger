package com.asylo.nexa.feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.ReduceMotion
import com.asylo.nexa.core.permissions.PermissionStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: Settings account variants, permission rows, reduce motion and logout confirm. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SettingsScreenUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(@StringRes id: Int) = context.getString(id)

    private val actions = mutableListOf<SettingsAction>()
    private val permissionActions = mutableListOf<PermissionKind>()
    private var profileClicks = 0

    private val standard = SettingsUiState(
        account = SettingsAccountUi(isGhost = false, displayName = "Amara Okafor", username = "amara", ghostFingerprint = null),
        rememberMe = true,
    )

    private val ghost = SettingsUiState(
        account = SettingsAccountUi(isGhost = true, displayName = "ghost-0a1b2c3d4e", username = "ghost-0a1b2c3d4e", ghostFingerprint = "A1B2 C3D4 E5F6 0718"),
        rememberMe = true,
        rememberMeLocked = true,
    )

    private val permissions = listOf(
        PermissionRowUi(PermissionKind.Nearby, PermissionStatus.Granted),
        PermissionRowUi(PermissionKind.Camera, PermissionStatus.NotRequested),
        PermissionRowUi(PermissionKind.Notifications, PermissionStatus.PermanentlyDenied),
    )

    private fun setSettings(state: SettingsUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            SettingsScreen(
                state = state,
                permissions = permissions,
                appVersion = AppVersionUi("1.0", 1),
                onAction = { actions += it },
                onBack = {},
                onOpenProfileEdit = { profileClicks++ },
                onOpenSafety = {},
                onOpenAbout = {},
                onPermissionAction = { permissionActions += it },
                onOpenNotificationSettings = {},
            )
        }
    }

    @Test
    fun standard_account_links_to_profile_and_offers_log_out() {
        setSettings(standard)
        rule.onNodeWithText("Amara Okafor").performClick()
        rule.onNodeWithText("@amara").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_log_out)).assertIsDisplayed().performClick()
        rule.onNode(isToggleable()).assertIsOn()
        assertEquals(1, profileClicks)
        assertEquals(listOf<SettingsAction>(SettingsAction.LogoutClicked), actions)
    }

    @Test
    fun ghost_account_shows_fingerprint_and_locks_stay_signed_in() {
        setSettings(ghost)
        rule.onNodeWithText(str(R.string.settings_ghost_identity)).assertIsDisplayed()
        rule.onNodeWithText("A1B2 C3D4 E5F6 0718").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_sign_out_ghost)).assertIsDisplayed()
        rule.onNode(isToggleable()).assertIsOn().assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.settings_stay_signed_in_ghost)).assertIsDisplayed()
    }

    @Test
    fun permission_rows_use_text_status_and_real_actions() {
        setSettings(standard)
        rule.onNodeWithText(str(R.string.settings_permission_allowed)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_permission_not_allowed)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_permission_blocked)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_permission_allow)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.settings_permission_open_settings)).performScrollTo().performClick()
        assertEquals(listOf(PermissionKind.Camera, PermissionKind.Notifications), permissionActions)
    }

    @Test
    fun honest_placeholders_and_fixed_values_are_shown() {
        setSettings(standard)
        rule.onNodeWithText(str(R.string.settings_message_alerts_body)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_relay_window_value)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_history_value)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Version 1.0 (1)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_security_open)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun reduce_motion_is_a_radio_group() {
        setSettings(standard.copy(reduceMotion = ReduceMotion.On))
        val on = rule.onNode(hasText(str(R.string.settings_reduce_motion_on)) and isSelectable())
        on.performScrollTo().assertIsSelected()
        rule.onNode(hasText(str(R.string.settings_reduce_motion_off)) and isSelectable()).performScrollTo().assertIsNotSelected().performClick()
        assertEquals(listOf<SettingsAction>(SettingsAction.SetReduceMotion(ReduceMotion.Off)), actions)
    }

    @Test
    fun logout_confirm_explains_what_happens() {
        setSettings(standard.copy(showLogoutConfirm = true))
        rule.onNodeWithText(str(R.string.settings_logout_body)).assertIsDisplayed()
        rule.onNode(hasText(str(R.string.settings_log_out)) and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf<SettingsAction>(SettingsAction.ConfirmLogout), actions)
    }
}
