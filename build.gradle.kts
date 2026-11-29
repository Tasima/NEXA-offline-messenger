plugins {
    id("com.android.application") version "8.11.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
    // KSP2 release matched to Kotlin 2.2.20. Do not move to KSP >= 2.3.12 without bumping AGP to 8.12+.
    id("com.google.devtools.ksp") version "2.2.20-2.0.4" apply false
    id("androidx.room") version "2.8.5" apply false
}
