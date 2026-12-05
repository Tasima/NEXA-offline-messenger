// PermissionState - Runtime-permission groups, their status and the pure status rule.
package com.asylo.nexa.core.permissions

import android.content.Context

/**
 * Where a permission group stands.
 * - [NotRequested]: never asked on this install (the system dialog will show).
 * - [Denied]: asked and refused, but Android will still show the dialog again.
 * - [PermanentlyDenied]: asked and Android won't show the dialog: only app settings can grant it.
 */
enum class PermissionStatus { NotRequested, Granted, Denied, PermanentlyDenied }

/**
 * Permission groups the redesigned UI requests, each in context (never all at once). [key] is the
 * stable name stored in `nexa_ui_prefs` through `UiPreferencesRepository.wasAsked/markAsked`.
 */
enum class PermissionGroup(val key: String) {
    Nearby("nearby"),
    Notifications("notifications"),
    Camera("camera"),
    ;

    /** The runtime permissions this group needs on the running API level (may be empty). */
    fun permissions(): Set<String> = when (this) {
        Nearby -> PermissionUtils.getNearbyPermissions()
        Notifications -> PermissionUtils.getNotificationPermissions()
        Camera -> PermissionUtils.getCameraPermissions()
    }

    fun isGranted(context: Context): Boolean = PermissionUtils.hasAllPermissions(context, permissions())
}

/**
 * Pure status rule (JVM-tested). `shouldShowRequestPermissionRationale` is false both before the
 * first request and after "don't ask again", so the stored "asked" flag tells the two apart.
 *
 * @param allGranted every permission of the group is granted.
 * @param askedBefore the group was requested at least once on this install.
 * @param shouldShowRationale any permission of the group returns true for
 *   `shouldShowRequestPermissionRationale`.
 */
fun resolvePermissionStatus(
    allGranted: Boolean,
    askedBefore: Boolean,
    shouldShowRationale: Boolean,
): PermissionStatus = when {
    allGranted -> PermissionStatus.Granted
    !askedBefore -> PermissionStatus.NotRequested
    shouldShowRationale -> PermissionStatus.Denied
    else -> PermissionStatus.PermanentlyDenied
}
