plugins {
    id("com.android.application")
    // AGP 9 built-in Kotlin compiles the app's Kotlin; only the Compose compiler plugin is applied.
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.atmos.weather"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "io.atmos.weather"
        minSdk = 31
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = providers.gradleProperty("THINN_VERSION_CODE").orNull?.toIntOrNull() ?: 26001000
        versionName = providers.gradleProperty("THINN_VERSION_NAME").orNull ?: "26.1.000"
        // Git commit identifier injected by the CI, so installed builds can be audited.
        val sourceCommit = providers.gradleProperty("THINN_BUILD_SHA").orNull ?: "local"
        require(Regex("(?:[a-fA-F0-9]{40}|local)").matches(sourceCommit)) {
            "THINN_BUILD_SHA must be a 40-character commit id or 'local'"
        }
        buildConfigField("String", "THINN_BUILD_SHA", "\"$sourceCommit\"")
        // Candidate builds receive a separate, opt-in test OTA stream.
        val otaChannel = providers.gradleProperty("THINN_OTA_CHANNEL").orNull ?: "preview"
        require(otaChannel == "preview" || otaChannel == "official") { "Invalid OTA channel" }
        buildConfigField("String", "THINN_OTA_CHANNEL", "\"$otaChannel\"")
        vectorDrawables.useSupportLibrary = true

        // BuildConfig values belong to defaultConfig (ApplicationDefaultConfig),
        // not to the top-level android extension. These are PUBLIC project IDs,
        // never Firebase service-account credentials or private signing keys.
        listOf(
            "THINN_FIREBASE_APP_ID", "THINN_FIREBASE_API_KEY",
            "THINN_FIREBASE_SENDER_ID", "THINN_FIREBASE_PROJECT_ID",
            "THINN_PUSH_FUNCTIONS_REGION", "THINN_AZURE_PROXY_URL"
        ).forEach { key ->
            val value = providers.gradleProperty(key).orNull.orEmpty()
            val escaped = value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
            buildConfigField("String", key, "\"$escaped\"")
        }
        // CWA open-data authorization code, injected by CI from the CWA_API_KEY repository
        // secret. It is never committed; builds without it fall back to Open-Meteo/MET Norway.
        val cwaKey = providers.gradleProperty("THINN_CWA_API_KEY").orNull.orEmpty()
            .filter { it.isLetterOrDigit() || it == '-' }
        buildConfigField("String", "THINN_CWA_API_KEY", "\"$cwaKey\"")
        // Debug builds keep the GitHub updater for development; release builds are Google Play only.
        buildConfigField("boolean", "THINN_PLAY_STORE", "false")
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        // Release builds go through R8 in full mode: the app's own code and the libraries are
        // shrunk, optimised and renamed, with keep rules only for what is found by name
        // (proguard-rules.pro lists each and why; r130 removed the app-wide keep, r139 the
        // Filament-wide keep), and unused resources are dropped. Stack traces are mapped back with
        // the mapping file, which goes to Google Play with each bundle.
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            // Released through Google Play only: Play delivers updates, so the in-app APK updater,
            // its install permission and its download service exist only in debug builds
            // (src/debug/AndroidManifest.xml).
            buildConfigField("boolean", "THINN_PLAY_STORE", "true")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        // Each device UI test runs in its own process, so the graphics buffers one test creates are
        // released before the next starts. On the SwiftShader CI emulator they otherwise piled up
        // over the run until the emulator itself disappeared mid-test.
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        // Native Compose tests recreate Android Loopers; isolate their static dispatcher/render state.
        unitTests.all {
            it.forkEvery = 1
            // Tests run with assertions on, which turns on kotlinx.coroutines debug mode: every
            // coroutine resume then renames the thread. Animated pages resume coroutines every frame,
            // and the renaming alone made single render tests take minutes on CI.
            it.systemProperty("kotlinx.coroutines.debug", "off")
            // Maven Central answers GitHub runners with 429 (too many requests); Robolectric then
            // fails whole test classes. Google's official mirror of Maven Central serves the same files.
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            // Robolectric's Android 16 runtime needs Java 21. App bytecode stays Java 17.
            it.javaLauncher.set(project.extensions.getByType<org.gradle.jvm.toolchain.JavaToolchainService>().launcherFor {
                languageVersion.set(org.gradle.jvm.toolchain.JavaLanguageVersion.of(21))
            })
        }
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    // Notification channels, MediaPlayer and AudioTrack play sounds straight out of the APK through a
    // file descriptor, which only works for files stored uncompressed. Android's built-in
    // no-compress list covers .ogg, .mp3 and .wav but not .flac: r106's FLAC notification tones
    // were zipped, could not be opened, and every notification went silent.
    androidResources { noCompress.add("flac") }
}

// AGP 9 built-in Kotlin: compiler options live in kotlin {} (kotlinOptions inside android {} is gone).
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

composeCompiler {
    // Shared and java.time types are immutable: let Compose skip them when they have not changed.
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose-stability.conf"))
}

dependencies {
    // Weather logic shared with the iPhone app (conditions, skies, units, place names).
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.ui:ui")
    implementation("com.google.android.filament:filament-utils-android:1.75.1")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    // Pulled in by other libraries at 1.1.0 (flagged as outdated by Google Play); use the current release.
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.window:window:1.5.1")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("org.shredzone.commons:commons-suncalc:3.11")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    // 天空浮水印相機: live preview, capture, flash, zoom and tap-to-focus.
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("androidx.camera:camera-video:1.4.2")
    implementation("androidx.camera:camera-extensions:1.4.2")
    implementation("androidx.camera:camera-effects:1.4.2")
    implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-functions")
    // Google Play Billing: sponsorship (one-time tips and a monthly plan) through the Play Store.
    implementation("com.android.billingclient:billing-ktx:8.3.0")
    // Google Play in-app updates: the update page downloads and installs new versions from Play.
    implementation("com.google.android.play:app-update:2.1.0")
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    // The emulator's own checks (RenderingRegressionTest) in short, before anything is uploaded.
    testImplementation(platform("androidx.compose:compose-bom:2025.04.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.04.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestUtil("androidx.test:orchestrator:1.5.1")
    androidTestUtil("androidx.test.services:test-services:1.5.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
