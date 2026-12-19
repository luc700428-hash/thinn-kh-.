plugins {
    id("com.android.application") version "9.0.1" apply false
    // AGP 9: Kotlin Multiplatform modules use the Android-KMP library plugin, not com.android.library.
    id("com.android.kotlin.multiplatform.library") version "9.0.1" apply false
    // AGP 9 compiles Kotlin itself (built-in Kotlin): no org.jetbrains.kotlin.android plugin.
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.2.21" apply false
    id("org.jetbrains.compose") version "1.8.2" apply false
}
