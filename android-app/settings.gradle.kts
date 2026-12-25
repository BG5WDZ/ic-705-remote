pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // China-network mirror first; official repositories remain as fallback.
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
    }
}

rootProject.name = "ic705-android-client"

include(":core-protocol")
include(":transport-core")
project(":transport-core").projectDir = file("../shared/transport-core")
include(":core-transport")
include(":core-audio")
include(":core-hardware")
include(":app-ui")
