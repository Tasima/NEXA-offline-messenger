package com.asylo.nexa.feature.peers

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: PeerDetail and VerifyPeer key states and their honest copy. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class PeerScreensUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(@StringRes id: Int) = context.getString(id)

    private val peerActions = mutableListOf<PeerDetailAction>()
    private val verifyActions = mutableListOf<VerifyPeerAction>()
    private var verifyClicks = 0
    private var scanClicks = 0

    private fun setPeerDetail(state: PeerDetailUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            PeerDetailScreen(
                state = state,
                snackbarHostState = SnackbarHostState(),
                nowMillis = PREVIEW_NOW,
                onAction = { peerActions += it },
                onBack = {},
                onMessage = {},
                onVerify = { verifyClicks++ },
                onOpenSafety = {},
                onCopyDeviceId = {},
                onCopied = {},
            )
        }
    }

    private fun setVerify(state: VerifyPeerUiState) = rule.setContent {
        NexaTheme(reducedMotion = true) {
            VerifyPeerScreen(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onAction = { verifyActions += it },
                onBack = {},
                onScanQr = { scanClicks++ },
            )
        }
    }

    @Test
    fun trusted_contact_shows_identity_trust_security_and_remove_trust() {
        setPeerDetail(previewPeerContent(TrustLevel.Trusted))
        rule.onNodeWithText("Thandi").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.trust_trusted)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.peer_presence_connected)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.peer_detail_security_encrypted_title)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.peer_detail_key_changed)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.peer_detail_remove_trust)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.peer_detail_block)).performScrollTo().performClick()
        assertEquals(listOf(PeerDetailAction.RemoveTrustClicked, PeerDetailAction.BlockClicked), peerActions)
    }

    @Test
    fun key_changed_without_a_key_disables_verify_and_says_why() {
        setPeerDetail(previewPeerContent(TrustLevel.Unverified).copy(fingerprint = null, keyChanged = true))
        rule.onNodeWithText(str(R.string.peer_detail_key_changed)).assertIsDisplayed()
        rule.onAllNodesWithText(str(R.string.peer_detail_verify)).assertCountEquals(2).assertAll(isNotEnabled())
        rule.onNodeWithText(str(R.string.peer_detail_verify_needs_key)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.peer_detail_no_key)).assertIsDisplayed()
    }

    @Test
    fun block_confirm_uses_the_honest_copy() {
        setPeerDetail(previewPeerContent(TrustLevel.Unverified).copy(dialog = PeerDetailDialog.ConfirmBlock))
        rule.onNodeWithText(str(R.string.peer_detail_block_body)).assertIsDisplayed()
        rule.onNode(hasText(str(R.string.peer_detail_block_confirm)) and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf<PeerDetailAction>(PeerDetailAction.ConfirmBlock), peerActions)
    }

    @Test
    fun blocked_contact_offers_unblock_only() {
        setPeerDetail(previewPeerContent(TrustLevel.Blocked).copy(security = PeerSecurityUi.Blocked))
        rule.onNodeWithText(str(R.string.peer_detail_unblock)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.peer_detail_block)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.peer_detail_remove_trust)).assertDoesNotExist()
        assertEquals(listOf<PeerDetailAction>(PeerDetailAction.Unblock), peerActions)
    }

    @Test
    fun unknown_contact_says_not_found() {
        setPeerDetail(PeerDetailUiState.NotFound)
        rule.onNodeWithText(str(R.string.peer_detail_not_found_title)).assertIsDisplayed()
    }

    private fun verifyContent() = VerifyPeerUiState.Content(
        peerTitle = PeerTitleUi.Name("Thandi"),
        trust = TrustLevel.Unverified,
        theirCode = PreviewPeerFingerprint,
        yourCode = FingerprintUi("7F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F4417C2D0E9A6B3F158"),
    )

    @Test
    fun verify_reads_groups_one_by_one_and_can_show_the_full_code() {
        setVerify(verifyContent())
        rule.onNodeWithText("Verify Thandi").assertIsDisplayed()
        rule.onNodeWithContentDescription("Group 1 of 8: A 1 B 2").assertIsDisplayed()
        rule.onNodeWithContentDescription("Group 8 of 8: E 8 1 5").assertExists()
        rule.onNodeWithText(str(R.string.verify_show_full)).performScrollTo().performClick()
        rule.onNodeWithContentDescription("Group 16 of 16: 5 F 4 4").assertExists()
        rule.onNodeWithText(str(R.string.verify_codes_match)).performScrollTo().assertIsEnabled().performClick()
        rule.onNodeWithText(str(R.string.verify_check_qr)).performScrollTo().performClick()
        assertEquals(listOf<VerifyPeerAction>(VerifyPeerAction.CodesMatch), verifyActions)
        assertEquals(1, scanClicks)
    }

    @Test
    fun qr_match_is_neutral_and_says_it_does_not_check_the_code() {
        setVerify(verifyContent().copy(qrCheck = QrCheck.SameDevice))
        rule.onNodeWithText(str(R.string.verify_qr_same_device)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.verify_qr_different_device)).assertDoesNotExist()
        rule.onNodeWithTag(QR_RESULT_INFO_ICON_TAG, useUnmergedTree = true).assertExists()
        rule.onNodeWithTag(QR_RESULT_WARNING_ICON_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun qr_different_device_is_a_warning() {
        setVerify(verifyContent().copy(qrCheck = QrCheck.DifferentDevice))
        rule.onNodeWithText(str(R.string.verify_qr_different_device)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag(QR_RESULT_WARNING_ICON_TAG, useUnmergedTree = true).assertExists()
        rule.onNodeWithTag(QR_RESULT_INFO_ICON_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun a_changed_code_shows_the_banner_and_disables_trust_until_acknowledged() {
        setVerify(verifyContent().copy(codeChanged = true))
        rule.onNodeWithText(str(R.string.verify_key_changed_while_open)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.verify_codes_match)).performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.verify_codes_dont_match)).performScrollTo().assertIsEnabled()
        rule.onNodeWithText(str(R.string.verify_key_changed_ack)).performScrollTo().performClick()
        assertEquals(listOf<VerifyPeerAction>(VerifyPeerAction.AcknowledgeCodeChange), verifyActions)
    }

    @Test
    fun a_fingerprint_titled_peer_keeps_hex_out_of_the_top_bar() {
        setVerify(verifyContent().copy(peerTitle = PeerTitleUi.Fingerprint("A1B2 C3D4 E5F6 0718")))
        rule.onNodeWithText(str(R.string.verify_title_generic)).assertIsDisplayed()
        rule.onNodeWithText("A1B2 C3D4 E5F6 0718", substring = true).assertDoesNotExist()
    }

    @Test
    fun fingerprint_title_on_the_contact_screen_is_spelled_out() {
        setPeerDetail(previewPeerContent(TrustLevel.Unverified).copy(title = PeerTitleUi.Fingerprint("A1B2 C3D4 E5F6 0718")))
        rule.onNodeWithContentDescription("Key fingerprint: A 1 B 2, C 3 D 4, E 5 F 6, 0 7 1 8").assertIsDisplayed()
    }

    @Test
    fun no_key_disables_both_compare_buttons() {
        setVerify(verifyContent().copy(theirCode = null))
        rule.onNodeWithText(str(R.string.verify_no_key_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.verify_codes_match)).performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.verify_codes_dont_match)).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun mismatch_dialog_offers_block() {
        setVerify(verifyContent().copy(mismatchDialog = MismatchDialog.OfferBlock))
        rule.onNodeWithText(str(R.string.verify_mismatch_body)).assertIsDisplayed()
        rule.onNode(hasText(str(R.string.verify_mismatch_block)) and hasAnyAncestor(isDialog())).performClick()
        assertTrue(VerifyPeerAction.ConfirmBlock in verifyActions)
    }

    @Test
    fun mismatch_on_a_trusted_peer_says_trust_was_removed() {
        setVerify(verifyContent().copy(mismatchDialog = MismatchDialog.TrustRemoved))
        rule.onNodeWithText(str(R.string.verify_mismatch_trust_removed_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.verify_mismatch_trust_removed_body)).assertIsDisplayed()
        rule.onNode(hasText(str(R.string.verify_mismatch_keep_unverified)) and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf<VerifyPeerAction>(VerifyPeerAction.DismissDialog), verifyActions)
    }
}
