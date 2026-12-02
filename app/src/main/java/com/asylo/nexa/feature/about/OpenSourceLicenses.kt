// OpenSourceLicenses - Static list of the libraries, icons and services NEXA ships with.
package com.asylo.nexa.feature.about

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.asylo.nexa.R

/**
 * One licences row: what it is, what NEXA uses it for, under which licence, where the licence
 * text is ([licenseUrls]) and where its source code is ([sourceUrls]; empty when closed source).
 */
@Immutable
data class LicenseEntry(
    @param:StringRes val name: Int,
    @param:StringRes val description: Int,
    @param:StringRes val licence: Int,
    val licenseUrls: List<String>,
    val sourceUrls: List<String> = emptyList(),
)

private const val APACHE_2 = "https://www.apache.org/licenses/LICENSE-2.0"
private const val MPL_2 = "https://www.mozilla.org/MPL/2.0/"
private const val LGPL_2_1 = "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html"
private const val ANDROID_SDK_TERMS = "https://developer.android.com/studio/terms"

/**
 * Checked against the dependency catalogue: lazysodium (MPL-2.0) and libsodium-jni (Apache-2.0)
 * from their source headers, JNA (Apache-2.0 or LGPL-2.1+) from its bundled LICENSE, Play services
 * under the Android SDK licence. Update this list whenever a dependency is added or removed
 * (CircleImageView and the legacy View libraries leave at P7).
 *
 * TODO(P5-merge): this list names each licence and points to its text and source (enough for
 *  MPL-2.0 §3.2), but doesn't ship the full texts or copyright notices that Apache-2.0 §4(a) and
 *  ISC ask for, nor the third_party_licenses bundled in the Play services AARs. Apply
 *  `com.google.android.gms.oss-licenses-plugin` (Gradle) and link its OssLicensesMenuActivity from
 *  this screen, or ship the texts as res/raw files; both are outside the onboarding group's scope.
 */
val OpenSourceLicenses: List<LicenseEntry> = listOf(
    LicenseEntry(
        R.string.licenses_androidx_name, R.string.licenses_androidx_body, R.string.licenses_apache2,
        licenseUrls = listOf(APACHE_2),
        sourceUrls = listOf("https://android.googlesource.com/platform/frameworks/support"),
    ),
    LicenseEntry(
        R.string.licenses_kotlin_name, R.string.licenses_kotlin_body, R.string.licenses_apache2,
        licenseUrls = listOf(APACHE_2),
        sourceUrls = listOf(
            "https://github.com/JetBrains/kotlin",
            "https://github.com/Kotlin/kotlinx.coroutines",
            "https://github.com/Kotlin/kotlinx.serialization",
        ),
    ),
    LicenseEntry(
        R.string.licenses_symbols_name, R.string.licenses_symbols_body, R.string.licenses_apache2,
        licenseUrls = listOf(APACHE_2),
        sourceUrls = listOf("https://github.com/google/material-design-icons"),
    ),
    LicenseEntry(
        R.string.licenses_zxing_name, R.string.licenses_zxing_body, R.string.licenses_apache2,
        licenseUrls = listOf(APACHE_2),
        sourceUrls = listOf("https://github.com/zxing/zxing"),
    ),
    LicenseEntry(
        R.string.licenses_zxing_embedded_name, R.string.licenses_zxing_embedded_body, R.string.licenses_apache2,
        licenseUrls = listOf(APACHE_2),
        sourceUrls = listOf("https://github.com/journeyapps/zxing-android-embedded"),
    ),
    LicenseEntry(
        R.string.licenses_libsodium_name, R.string.licenses_libsodium_body, R.string.licenses_isc,
        licenseUrls = listOf("https://github.com/jedisct1/libsodium/blob/master/LICENSE"),
        sourceUrls = listOf("https://github.com/jedisct1/libsodium"),
    ),
    LicenseEntry(
        R.string.licenses_libsodium_jni_name, R.string.licenses_libsodium_jni_body, R.string.licenses_apache2,
        licenseUrls = listOf(APACHE_2),
        sourceUrls = listOf("https://github.com/joshjdevl/libsodium-jni"),
    ),
    LicenseEntry(
        R.string.licenses_lazysodium_name, R.string.licenses_lazysodium_body, R.string.licenses_mpl2,
        licenseUrls = listOf(MPL_2),
        sourceUrls = listOf("https://github.com/terl/lazysodium-android"),
    ),
    LicenseEntry(
        R.string.licenses_jna_name, R.string.licenses_jna_body, R.string.licenses_apache2_or_lgpl,
        licenseUrls = listOf(APACHE_2, LGPL_2_1),
        sourceUrls = listOf("https://github.com/java-native-access/jna"),
    ),
    LicenseEntry(
        R.string.licenses_tink_name, R.string.licenses_tink_body, R.string.licenses_apache2,
        licenseUrls = listOf(APACHE_2),
        sourceUrls = listOf("https://github.com/tink-crypto/tink-java"),
    ),
    LicenseEntry(
        R.string.licenses_circleimageview_name, R.string.licenses_circleimageview_body, R.string.licenses_apache2,
        licenseUrls = listOf(APACHE_2),
        sourceUrls = listOf("https://github.com/hdodenhof/CircleImageView"),
    ),
    LicenseEntry(
        R.string.licenses_play_services_name, R.string.licenses_play_services_body, R.string.licenses_android_sdk,
        licenseUrls = listOf(ANDROID_SDK_TERMS),
    ),
)
