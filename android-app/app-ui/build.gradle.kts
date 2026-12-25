plugins {
    id("com.android.application")
}

android {
    namespace = "com.ic705.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.ic705.app"
        minSdk = 25
        targetSdk = 34
        versionCode = 8
        versionName = "0.5.1"
    }

    flavorDimensions += "edition"
    productFlavors {
        create("bodycam") {
            dimension = "edition"
            applicationIdSuffix = ".bodycam"
            versionNameSuffix = "-bodycam"
        }
        create("generic") {
            dimension = "edition"
            applicationIdSuffix = ".generic"
            versionNameSuffix = "-generic"
        }
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

base {
    archivesName.set("IC705_remote")
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("started", "passed", "failed", "skipped")
        showStandardStreams = false
    }
}

dependencies {
    implementation(project(":core-protocol"))
    implementation(project(":core-transport"))
    implementation(project(":core-audio"))
    implementation(project(":core-hardware"))
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.activity:activity-ktx:1.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
