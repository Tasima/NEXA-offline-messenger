plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.asylo.nexa"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // Storage/upgrade contract: never change (see docs/ARCHITECTURE.md).
        applicationId = "com.example.nexausingnearby"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // JNA's AAR also has armeabi, mips and mips64 builds; NEXA ships the four ABIs the
            // rest of its native code (libsodium, AndroidX) has.
            excludes += setOf("lib/armeabi/**", "lib/mips/**", "lib/mips64/**")
        }
    }

    lint {
        // The toolchain and library versions in gradle/libs.versions.toml, and targetSdk 36,
        // are pinned on purpose to the set the app is built and verified with (targetSdk 37
        // changes platform behaviour and needs its own test pass on an API 37 device).
        // Upgrading them is a separate, tested change, so "a newer version exists" is not a
        // finding here. Every other check runs with no baseline: fix new issues in code.
        // AndroidGradlePluginVersion is the same nag for the Gradle wrapper and AGP.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    testImplementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.androidx.core)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.nearby)
    implementation(libs.zxing.android.embedded)
    implementation(libs.zxing.core)
    implementation(libs.androidx.security.crypto)
    // libsodium through Lazysodium. Both as AARs, as Lazysodium documents: JNA's AAR carries the
    // Android libjnidispatch.so (its jar has only desktop binaries), and the artifact-only
    // notation keeps Lazysodium from pulling the JNA jar in beside it.
    implementation(variantOf(libs.lazysodium.android) { artifactType("aar") })
    implementation(variantOf(libs.jna) { artifactType("aar") })

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

// Emit a plain-text log for Gradle test runs
tasks.withType<Test>().configureEach {
    val detailsFile = layout.buildDirectory.file("reports/tests/unit-test-details.txt")
    addTestListener(object : org.gradle.api.tasks.testing.TestListener {
        override fun beforeSuite(suite: org.gradle.api.tasks.testing.TestDescriptor) {
            if (suite.parent == null) {
                val file = detailsFile.get().asFile
                file.parentFile.mkdirs()
                file.writeText("")
            }
        }
        override fun beforeTest(testDescriptor: org.gradle.api.tasks.testing.TestDescriptor) = Unit
        override fun afterTest(testDescriptor: org.gradle.api.tasks.testing.TestDescriptor, result: org.gradle.api.tasks.testing.TestResult) {
            val file = detailsFile.get().asFile
            val durationMs = result.endTime - result.startTime
            val line = "${testDescriptor.className}#${testDescriptor.displayName}: ${result.resultType} (time=${durationMs} ms)\n"
            file.appendText(line)
        }
        override fun afterSuite(suite: org.gradle.api.tasks.testing.TestDescriptor, result: org.gradle.api.tasks.testing.TestResult) {
            if (suite.parent == null) {
                val file = detailsFile.get().asFile
                val summary = "Summary: total=${result.testCount}, passed=${result.successfulTestCount}, failed=${result.failedTestCount}, skipped=${result.skippedTestCount}\n"
                file.appendText(summary)
            }
        }
    })
}
