plugins { id("org.jetbrains.kotlin.multiplatform"); id("org.jetbrains.kotlin.plugin.compose") }
kotlin {
    compilerOptions { suppressWarnings.set(true) }
    // The two steps left out gain little and need several GB of memory with an app of this size.
    val i = iosArm64 { binaries.framework { baseName = "ThinnShared"; isStatic = true; binaryOption("bundleId", "io.atmos.weather.shared"); binaryOption("gc", "cms"); freeCompilerArgs += listOf("-Xdisable-phases=EscapeAnalysis,RemoveRedundantCallsToStaticInitializersPhase") } }
    sourceSets {
        commonMain.dependencies { implementation("org.jetbrains.compose.ui:ui-uikit:1.8.2"); implementation("org.jetbrains.compose.ui:ui:1.8.2"); implementation("org.jetbrains.compose.runtime:runtime:1.8.2"); implementation("org.jetbrains.compose.foundation:foundation:1.8.2"); implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2"); implementation(project(":app")); implementation(project(":libj")) }
        i.compilations["main"].defaultSourceSet { kotlin.srcDirs("src") }
    }
}
// The order matters: Kotlin 2.2.21 stumbles over Compose's own Objective-C part when it comes after the app that uses it.
configurations.matching { it.name.startsWith("iosArm64") }.configureEach { resolutionStrategy.sortArtifacts(ResolutionStrategy.SortOrder.DEPENDENCY_FIRST) }
