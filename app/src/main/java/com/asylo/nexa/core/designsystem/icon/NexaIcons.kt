// NexaIcons - Material Symbols Rounded drawable IDs and the NexaIcon composable
// (docs/DESIGN_SYSTEM.md, "Icons").
package com.asylo.nexa.core.designsystem.icon

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * Material Symbols Rounded (weight 400, fill 0, 24px; Apache-2.0) as white-filled vector
 * drawables, tinted at runtime. `*Fill` entries are the FILL=1 variants for selected tabs.
 * The frozen extended Material icons artifact is never used.
 */
@Suppress("unused")
object NexaIcons {
    @DrawableRes val Add = R.drawable.ic_sym_add
    @DrawableRes val ArrowBack = R.drawable.ic_sym_arrow_back
    @DrawableRes val AttachFile = R.drawable.ic_sym_attach_file
    @DrawableRes val BatteryAlert = R.drawable.ic_sym_battery_alert
    @DrawableRes val BatteryChargingFull = R.drawable.ic_sym_battery_charging_full
    @DrawableRes val BatteryFull = R.drawable.ic_sym_battery_full
    @DrawableRes val Block = R.drawable.ic_sym_block
    @DrawableRes val Bluetooth = R.drawable.ic_sym_bluetooth
    @DrawableRes val BluetoothDisabled = R.drawable.ic_sym_bluetooth_disabled
    @DrawableRes val BluetoothSearching = R.drawable.ic_sym_bluetooth_searching
    @DrawableRes val Bolt = R.drawable.ic_sym_bolt
    @DrawableRes val Check = R.drawable.ic_sym_check
    @DrawableRes val ChevronRight = R.drawable.ic_sym_chevron_right
    @DrawableRes val Close = R.drawable.ic_sym_close
    @DrawableRes val ContentCopy = R.drawable.ic_sym_content_copy
    @DrawableRes val Done = R.drawable.ic_sym_done
    @DrawableRes val Edit = R.drawable.ic_sym_edit
    @DrawableRes val Emergency = R.drawable.ic_sym_emergency
    @DrawableRes val EnergySavingsLeaf = R.drawable.ic_sym_energy_savings_leaf
    @DrawableRes val Error = R.drawable.ic_sym_error
    @DrawableRes val ExpandMore = R.drawable.ic_sym_expand_more
    @DrawableRes val Fingerprint = R.drawable.ic_sym_fingerprint
    @DrawableRes val FingerprintFill = R.drawable.ic_sym_fingerprint_fill
    @DrawableRes val FlashlightOff = R.drawable.ic_sym_flashlight_off
    @DrawableRes val FlashlightOn = R.drawable.ic_sym_flashlight_on
    @DrawableRes val Forum = R.drawable.ic_sym_forum
    @DrawableRes val ForumFill = R.drawable.ic_sym_forum_fill
    @DrawableRes val GppMaybe = R.drawable.ic_sym_gpp_maybe
    @DrawableRes val Group = R.drawable.ic_sym_group
    @DrawableRes val History = R.drawable.ic_sym_history
    @DrawableRes val HourglassBottom = R.drawable.ic_sym_hourglass_bottom
    @DrawableRes val Hub = R.drawable.ic_sym_hub
    @DrawableRes val Info = R.drawable.ic_sym_info
    @DrawableRes val Key = R.drawable.ic_sym_key
    @DrawableRes val LayersClear = R.drawable.ic_sym_layers_clear
    @DrawableRes val LocationOff = R.drawable.ic_sym_location_off
    @DrawableRes val LocationOn = R.drawable.ic_sym_location_on
    @DrawableRes val Lock = R.drawable.ic_sym_lock
    @DrawableRes val LockOpen = R.drawable.ic_sym_lock_open
    @DrawableRes val Logout = R.drawable.ic_sym_logout
    @DrawableRes val Mic = R.drawable.ic_sym_mic
    @DrawableRes val MoreVert = R.drawable.ic_sym_more_vert
    @DrawableRes val Notifications = R.drawable.ic_sym_notifications
    @DrawableRes val NotificationsOff = R.drawable.ic_sym_notifications_off
    @DrawableRes val Person = R.drawable.ic_sym_person
    @DrawableRes val PhotoCamera = R.drawable.ic_sym_photo_camera
    @DrawableRes val QrCode2 = R.drawable.ic_sym_qr_code_2
    @DrawableRes val QrCodeScanner = R.drawable.ic_sym_qr_code_scanner
    @DrawableRes val Radar = R.drawable.ic_sym_radar
    @DrawableRes val RadarFill = R.drawable.ic_sym_radar_fill
    @DrawableRes val Refresh = R.drawable.ic_sym_refresh
    @DrawableRes val Schedule = R.drawable.ic_sym_schedule
    @DrawableRes val Search = R.drawable.ic_sym_search
    @DrawableRes val Send = R.drawable.ic_sym_send
    @DrawableRes val Settings = R.drawable.ic_sym_settings
    @DrawableRes val Share = R.drawable.ic_sym_share
    @DrawableRes val Sync = R.drawable.ic_sym_sync
    @DrawableRes val TimerOff = R.drawable.ic_sym_timer_off
    @DrawableRes val VerifiedUser = R.drawable.ic_sym_verified_user
    @DrawableRes val Visibility = R.drawable.ic_sym_visibility
    @DrawableRes val VisibilityOff = R.drawable.ic_sym_visibility_off
    @DrawableRes val Warning = R.drawable.ic_sym_warning
    @DrawableRes val Wifi = R.drawable.ic_sym_wifi
    @DrawableRes val WifiFind = R.drawable.ic_sym_wifi_find
    @DrawableRes val WifiOff = R.drawable.ic_sym_wifi_off

    /** NEXA logo mark (multi-colour; draw with `Image`, never tint). */
    @DrawableRes val NexaMark = R.drawable.ic_nexa_mark

    /** Splash-screen icon (108dp adaptive canvas); referenced by the splash theme. */
    @DrawableRes val SplashMark = R.drawable.ic_splash_mark
}

/**
 * Draws a NEXA drawable icon tinted with [tint] (defaults to the local content colour).
 * Pass `contentDescription = null` for decorative icons that sit next to text.
 */
@Composable
fun NexaIcon(
    @DrawableRes icon: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

@NexaPreviews
@Composable
private fun NexaIconPreview() {
    NexaPreviewMatrix {
        val colors = NexaTheme.colors
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(NexaIcons.NexaMark), contentDescription = null, modifier = Modifier.size(32.dp))
            NexaIcon(NexaIcons.Forum, null, tint = colors.onSurfaceMuted)
            NexaIcon(NexaIcons.ForumFill, null, tint = colors.onSurface)
            NexaIcon(NexaIcons.Radar, null, tint = colors.onSurfaceMuted)
            NexaIcon(NexaIcons.RadarFill, null, tint = colors.onSurface)
            NexaIcon(NexaIcons.FingerprintFill, null, tint = colors.onSurface)
            NexaIcon(NexaIcons.ArrowBack, null, tint = colors.primary)
            NexaIcon(NexaIcons.Send, null, tint = colors.primary)
            NexaIcon(NexaIcons.VisibilityOff, null, tint = colors.accent)
        }
    }
}
