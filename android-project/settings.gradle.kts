pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "thinn-khi"
// The iPhone build (.github/workflows/build-ios.yml) runs on a Mac without the Android SDK:
// it needs only the shared logic and the iPhone screens.
include(":core")
if (System.getenv("THINN_IOS_ONLY") != "1") include(":app")
