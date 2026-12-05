package com.asylo.nexa.feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.model.ReduceMotion
import com.asylo.nexa.core.permissions.PermissionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        account = SettingsAccountUi(isGhost = false, displayName = "Amara Okafor", username = "amara"),
        rememberMe = true,
    )

    private fun ghost(key: GhostKeyUi) = SettingsUiState(
        account = SettingsAccountUi(isGhost = true, displayName = "ghost-0a1b2c3d4e", username = "ghost-0a1b2c3d4e", ghostKey = key),
        rememberMe = true,
        rememberMeLocked = true,
    )

    private val ghostFingerprint = FingerprintUi("A1B2C3D4E5F60718A1B2C3D4E5F60718A1B2C3D4E5F60718A1B2C3D4E5F60718")

    private val defaultPermissions = listOf(
        PermissionRowUi(PermissionKind.Nearby, PermissionStatus.Granted),
        PermissionRowUi(PermissionKind.Camera, PermissionStatus.NotRequested),
        PermissionRowUi(PermissionKind.Notifications, PermissionStatus.PermanentlyDenied),
    )

    private fun setSettings(state: SettingsUiState, permissions: List<PermissionRowUi> = defaultPermissions) = rule.setContent {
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
        setSettings(ghost(GhostKeyUi.Ready(ghostFingerprint)))
        rule.onNodeWithText(str(R.string.settings_ghost_identity)).assertIsDisplayed()
        // Monospace FingerprintText, read one character at a time.
        rule.onNodeWithContentDescription("Key fingerprint: A 1 B 2, C 3 D 4, E 5 F 6, 0 7 1 8").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_ghost_key_missing)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.settings_sign_out_ghost)).assertIsDisplayed()
        rule.onNode(isToggleable()).assertIsOn().assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.settings_stay_signed_in_ghost)).assertIsDisplayed()
    }

    @Test
    fun ghost_key_says_nothing_while_loading_and_missing_once_read() {
        setSettings(ghost(GhostKeyUi.Loading))
        rule.onNodeWithText(str(R.string.settings_ghost_identity)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_ghost_key_missing)).assertDoesNotExist()
    }

    @Test
    fun ghost_key_missing_is_said_once_read() {
        setSettings(ghost(GhostKeyUi.Missing))
        rule.onNodeWithText(str(R.string.settings_ghost_key_missing)).assertIsDisplayed()
    }

    @Test
    fun ghost_logout_confirm_warns_that_anyone_can_resume_it() {
        setSettings(ghost(GhostKeyUi.Loading).copy(showLogoutConfirm = true))
        rule.onNodeWithText(str(R.string.settings_logout_ghost_body)).assertIsDisplayed()
    }

    @Test
    fun notifications_turned_off_in_system_settings_are_not_called_allowed() {
        setSettings(
            standard,
            permissions = listOf(PermissionRowUi(PermissionKind.Notifications, PermissionStatus.Granted, turnedOffInSystem = true)),
        )
        rule.onNodeWithText(str(R.string.settings_notifications_turned_off)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.settings_permission_allowed)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.settings_permission_open_settings)).performScrollTo().performClick()
        assertEquals(listOf(PermissionKind.Notifications), permissionActions)
    }

    @Test
    fun reduce_motion_label_is_a_heading() {
        setSettings(standard)
        rule.onNode(hasText(str(R.string.settings_reduce_motion)) and isHeading()).performScrollTo().assertIsDisplayed()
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
    fun storage_note_follows_history_in_mesh_and_storage_and_matches_the_backup_rules() {
        setSettings(standard)
        val note = rule.onNodeWithText(str(R.string.settings_storage_note)).performScrollTo()
        note.assertIsDisplayed()
        val noteTop = note.getUnclippedBoundsInRoot().top
        val historyTop = rule.onNodeWithText(str(R.string.settings_history_value)).getUnclippedBoundsInRoot().top
        val aboutTop = rule.onNode(hasText(str(R.string.settings_section_about), ignoreCase = true) and isHeading())
            .getUnclippedBoundsInRoot().top
        assertTrue("note below History", noteTop > historyTop)
        assertTrue("note above the About section", noteTop < aboutTop)
        assertEquals(
            "Android backup and phone transfers don't copy NEXA. Your messages, accounts, keys and settings stay on this phone.",
            str(R.string.settings_storage_note),
        )
        rule.onNodeWithText("Android backup may copy", substring = true).assertDoesNotExist()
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
