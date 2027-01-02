plugins { id("org.jetbrains.kotlin.multiplatform"); id("org.jetbrains.kotlin.plugin.compose") }
val cmp = "1.8.2"
val core = rootDir.resolve("../../android-project/core/src").canonicalPath
kotlin {
    compilerOptions { freeCompilerArgs.addAll("-Xexpect-actual-classes", "-Xallow-kotlin-package"); suppressWarnings.set(true) }
    jvm("desktop"); val phone = iosArm64()
    sourceSets {
        commonMain { kotlin.srcDir("gen_core") }
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:$cmp"); implementation("org.jetbrains.compose.foundation:foundation:$cmp")
            implementation("org.jetbrains.compose.ui:ui:$cmp"); implementation("org.jetbrains.compose.ui:ui-backhandler:$cmp")
            implementation("org.jetbrains.compose.material3:material3:$cmp"); implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.0"); implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2"); implementation("androidx.annotation:annotation:1.9.1")
        }
        val desktopMain by getting { kotlin.srcDirs("$core/androidMain/kotlin", "gen", "shim/android/g", "shim/stub/auto", "shim/more", "shim/desktop", "shim/deskgl"); dependencies {
            implementation("org.jetbrains.compose.desktop:desktop-jvm-linux-x64:$cmp"); implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2"); implementation("com.ibm.icu:icu4j:77.1")
            // The 3D worlds, painted by this machine's own OpenGL ES.
            val lw = "3.3.6"; for (m in listOf("lwjgl", "lwjgl-egl", "lwjgl-opengles")) implementation("org.lwjgl:$m:$lw"); for (m in listOf("lwjgl", "lwjgl-opengles")) runtimeOnly("org.lwjgl:$m:$lw:natives-linux") } }
        val iosMain by creating { dependsOn(commonMain.get()); dependencies { implementation(project(":libj")) } }
        phone.compilations["main"].defaultSourceSet { dependsOn(iosMain); kotlin.srcDirs("gen_ios") }
    }
}
tasks.register("cp") { dependsOn("compileKotlinDesktop"); val f = configurations.named("desktopRuntimeClasspath"); doLast { File("/tmp/cp.txt").writeText(f.get().files.joinToString(":")) } }
kotlin.sourceSets.getByName("desktopMain").kotlin.srcDir(rootDir.resolve("libj/src/t"))
