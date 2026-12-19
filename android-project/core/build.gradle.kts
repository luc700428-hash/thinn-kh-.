plugins {
    id("org.jetbrains.kotlin.multiplatform")
    // AGP 9: the Android target of a multiplatform module comes from the Android-KMP library plugin.
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
    // r128: no org.jetbrains.compose Gradle plugin. Version 1.8.2 was built against the older
    // Android-KMP API and broke the AGP 9 build ("KotlinMultiplatformAndroidComponentsExtension
    // .onVariant" not found). This module used it only for the compose.* dependency shortcuts,
    // which Compose Multiplatform itself now deprecates; the same libraries are listed directly
    // below, at the same version, and the Compose compiler comes from the Kotlin plugin above.
}

val composeMultiplatform = "1.8.2"

// The code the Android app and the iPhone app share: the same screens, translations, settings
// and weather logic, so both phones look and behave the same. Android-only and iPhone-only
// pieces live in androidMain / iosMain behind small expect/actual bridges.
kotlin {
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    // Replaces androidTarget {} and the separate android {} block (AGP 9). Host tests are opt-in
    // with this plugin; they live in src/androidHostTest (was src/androidUnitTest) and run with
    // :core:testAndroidHostTest (was :core:testDebugUnitTest).
    androidLibrary {
        namespace = "io.atmos.weather.core"
        compileSdk = 36
        minSdk = 31
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
        withHostTest {}
    }
    listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach {
        it.binaries.framework { baseName = "ThinnShared"; isStatic = true }
    }
    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:$composeMultiplatform")
            implementation("org.jetbrains.compose.foundation:foundation:$composeMultiplatform")
            implementation("org.jetbrains.compose.ui:ui:$composeMultiplatform")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
        }
        commonTest.dependencies { implementation(kotlin("test")) }
        // Android host tests run on JUnit 4, as the old unit tests did.
        getByName("androidHostTest").dependencies { implementation(kotlin("test-junit")) }
    }
}
