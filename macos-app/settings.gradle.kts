pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "IC705-Remote-macOS"
include(":desktop")
include(":core-protocol")
project(":core-protocol").projectDir = file("../android-app/core-protocol")
include(":transport-core")
project(":transport-core").projectDir = file("../shared/transport-core")
