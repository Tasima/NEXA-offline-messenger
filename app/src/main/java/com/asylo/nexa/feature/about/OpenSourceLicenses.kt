// OpenSourceLicenses - Static list of the libraries, icons and services NEXA ships with.
package com.asylo.nexa.feature.about

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.asylo.nexa.R

/** One licences row: what it is, what NEXA uses it for, and under which licence. */
@Immutable
data class LicenseEntry(
    @param:StringRes val name: Int,
    @param:StringRes val description: Int,
    @param:StringRes val licence: Int,
)

/**
 * Checked against the dependency catalogue: lazysodium (MPL-2.0) and libsodium-jni (Apache-2.0)
 * from their source headers, JNA (Apache-2.0 or LGPL-2.1+) from its bundled LICENSE. Update this
 * list whenever a dependency is added or removed (CircleImageView and the legacy View libraries
 * leave at P7).
 */
val OpenSourceLicenses: List<LicenseEntry> = listOf(
    LicenseEntry(R.string.licenses_androidx_name, R.string.licenses_androidx_body, R.string.licenses_apache2),
    LicenseEntry(R.string.licenses_kotlin_name, R.string.licenses_kotlin_body, R.string.licenses_apache2),
    LicenseEntry(R.string.licenses_symbols_name, R.string.licenses_symbols_body, R.string.licenses_apache2),
    LicenseEntry(R.string.licenses_zxing_name, R.string.licenses_zxing_body, R.string.licenses_apache2),
    LicenseEntry(R.string.licenses_zxing_embedded_name, R.string.licenses_zxing_embedded_body, R.string.licenses_apache2),
    LicenseEntry(R.string.licenses_libsodium_name, R.string.licenses_libsodium_body, R.string.licenses_isc),
    LicenseEntry(R.string.licenses_libsodium_jni_name, R.string.licenses_libsodium_jni_body, R.string.licenses_apache2),
    LicenseEntry(R.string.licenses_lazysodium_name, R.string.licenses_lazysodium_body, R.string.licenses_mpl2),
    LicenseEntry(R.string.licenses_jna_name, R.string.licenses_jna_body, R.string.licenses_apache2_or_lgpl),
    LicenseEntry(R.string.licenses_tink_name, R.string.licenses_tink_body, R.string.licenses_apache2),
    LicenseEntry(R.string.licenses_circleimageview_name, R.string.licenses_circleimageview_body, R.string.licenses_apache2),
    LicenseEntry(R.string.licenses_play_services_name, R.string.licenses_play_services_body, R.string.licenses_google_terms),
)
