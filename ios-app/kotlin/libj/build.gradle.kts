plugins { id("org.jetbrains.kotlin.multiplatform") }
kotlin {
    compilerOptions { freeCompilerArgs.addAll("-Xallow-kotlin-package", "-Xexpect-actual-classes"); suppressWarnings.set(true) }
    val i = iosArm64(); val l = linuxX64 { binaries.executable("t") { entryPoint = "test_.main" } }
    sourceSets {
        commonMain.dependencies { implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2"); implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.2") }
        i.compilations["main"].defaultSourceSet { kotlin.srcDirs("src/n", "src/ios") }
        l.compilations["main"].defaultSourceSet { kotlin.srcDirs("src/n", "src/linux", "src/t") }
    }
}
