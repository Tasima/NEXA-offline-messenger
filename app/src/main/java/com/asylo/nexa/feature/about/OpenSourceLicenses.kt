// OpenSourceLicenses - Static list of the libraries, icons and services NEXA ships with.
package com.asylo.nexa.feature.about

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.asylo.nexa.R

/**
 * A full licence text shipped in res/raw. Each file starts with the copyright notices of the
 * components NEXA uses under it (Apache-2.0 §4, ISC), then the licence text itself.
 */
enum class LicenceText(@param:RawRes val raw: Int, @param:StringRes val title: Int) {
    Apache2(R.raw.licence_apache_2_0, R.string.licenses_apache2),
    Mpl2(R.raw.licence_mpl_2_0, R.string.licenses_mpl2),
    IscLibsodium(R.raw.licence_isc_libsodium, R.string.licenses_isc),
    Lgpl21(R.raw.licence_lgpl_2_1, R.string.licenses_lgpl21),
    Gpl3(R.raw.licence_gpl_3_0, R.string.licenses_gpl3),
}

/**
 * One licences row: what it is, what NEXA uses it for, under which licence, its copyright
 * notice, the full licence [texts] shipped in the app, where else the terms are
 * ([licenseUrls], for terms NEXA can't ship) and where its source code is ([sourceUrls]; empty
 * when closed source).
 */
@Immutable
data class LicenseEntry(
    @param:StringRes val name: Int,
    @param:StringRes val description: Int,
    @param:StringRes val licence: Int,
    @param:StringRes val copyright: Int?,
    val texts: List<LicenceText>,
    val licenseUrls: List<String> = emptyList(),
    val sourceUrls: List<String> = emptyList(),
)

private fun apache(
    @StringRes name: Int,
    @StringRes description: Int,
    @StringRes copyright: Int?,
    vararg sourceUrls: String,
) = LicenseEntry(name, description, R.string.licenses_apache2, copyright, listOf(LicenceText.Apache2), sourceUrls = sourceUrls.toList())

/**
 * Every library of the release runtime classpath (`:app:dependencies --configuration
 * releaseRuntimeClasspath`), with AndroidX and Kotlin/kotlinx grouped under their shared licence,
 * plus the Material Symbols drawables. Licences come from each library's POM; copyright holders
 * from its source headers or POM developers. Where they disagree, the row says so
 * (libsodium-jni: GPL-3.0 POM and project LICENSE, Apache-2.0 source headers). Play services
 * are closed source under the Android SDK licence; their AARs keep their third-party notices in a
 * root third_party_licenses.txt that the Android build doesn't package, so the row says where
 * they are. Update this list, and the notices in res/raw, whenever a dependency changes.
 */
val OpenSourceLicenses: List<LicenseEntry> = listOf(
    apache(
        R.string.licenses_androidx_name, R.string.licenses_androidx_body, R.string.licenses_androidx_copyright,
        "https://android.googlesource.com/platform/frameworks/support",
    ),
    apache(
        R.string.licenses_kotlin_name, R.string.licenses_kotlin_body, R.string.licenses_kotlin_copyright,
        "https://github.com/JetBrains/kotlin",
        "https://github.com/Kotlin/kotlinx.coroutines",
        "https://github.com/Kotlin/kotlinx.serialization",
    ),
    apache(
        R.string.licenses_symbols_name, R.string.licenses_symbols_body, R.string.licenses_symbols_copyright,
        "https://github.com/google/material-design-icons",
    ),
    apache(
        R.string.licenses_zxing_name, R.string.licenses_zxing_body, R.string.licenses_zxing_copyright,
        "https://github.com/zxing/zxing",
    ),
    apache(
        R.string.licenses_zxing_embedded_name, R.string.licenses_zxing_embedded_body, R.string.licenses_zxing_embedded_copyright,
        "https://github.com/journeyapps/zxing-android-embedded",
    ),
    LicenseEntry(
        R.string.licenses_libsodium_name, R.string.licenses_libsodium_body, R.string.licenses_isc,
        R.string.licenses_libsodium_copyright, listOf(LicenceText.IscLibsodium),
        sourceUrls = listOf("https://github.com/jedisct1/libsodium"),
    ),
    LicenseEntry(
        R.string.licenses_libsodium_jni_name, R.string.licenses_libsodium_jni_body, R.string.licenses_libsodium_jni_licence,
        copyright = null, texts = listOf(LicenceText.Gpl3, LicenceText.Apache2),
        sourceUrls = listOf("https://github.com/joshjdevl/libsodium-jni"),
    ),
    LicenseEntry(
        R.string.licenses_lazysodium_name, R.string.licenses_lazysodium_body, R.string.licenses_mpl2,
        R.string.licenses_lazysodium_copyright, listOf(LicenceText.Mpl2),
        sourceUrls = listOf("https://github.com/terl/lazysodium-android"),
    ),
    LicenseEntry(
        R.string.licenses_jna_name, R.string.licenses_jna_body, R.string.licenses_apache2_or_lgpl,
        R.string.licenses_jna_copyright, listOf(LicenceText.Apache2, LicenceText.Lgpl21),
        sourceUrls = listOf("https://github.com/java-native-access/jna"),
    ),
    apache(
        R.string.licenses_tink_name, R.string.licenses_tink_body, R.string.licenses_tink_copyright,
        "https://github.com/tink-crypto/tink-java",
    ),
    apache(
        R.string.licenses_gson_name, R.string.licenses_gson_body, R.string.licenses_gson_copyright,
        "https://github.com/google/gson",
    ),
    apache(
        R.string.licenses_listenablefuture_name, R.string.licenses_listenablefuture_body,
        R.string.licenses_listenablefuture_copyright,
        "https://github.com/google/guava",
    ),
    apache(
        R.string.licenses_jetbrains_annotations_name, R.string.licenses_jetbrains_annotations_body,
        R.string.licenses_jetbrains_annotations_copyright,
        "https://github.com/JetBrains/java-annotations",
    ),
    apache(
        R.string.licenses_jspecify_name, R.string.licenses_jspecify_body, copyright = null,
        "https://github.com/jspecify/jspecify",
    ),
    LicenseEntry(
        R.string.licenses_play_services_name, R.string.licenses_play_services_body, R.string.licenses_android_sdk,
        copyright = null, texts = emptyList(),
        licenseUrls = listOf("https://developer.android.com/studio/terms"),
    ),
)
