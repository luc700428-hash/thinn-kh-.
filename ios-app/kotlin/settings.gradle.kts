pluginManagement { repositories { maven("https://maven-central.storage-download.googleapis.com/maven2/"); google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { maven("https://maven-central.storage-download.googleapis.com/maven2/"); google(); mavenCentral() } }
rootProject.name = "thinn-ios-lab"
include(":libj", ":app", ":phone")
