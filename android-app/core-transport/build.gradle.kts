plugins {
    id("com.android.library")
}

android {
    namespace = "com.ic705.transport"
    compileSdk = 37

    defaultConfig {
        minSdk = 25
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// 把 -Dmock.* 与 -Dreal.* 转发给单元测试 JVM，供 mock 集成测试与真机只读联调使用。
tasks.withType<Test>().configureEach {
    listOf("mock.host", "mock.port", "real.host", "real.port", "real.user", "real.password").forEach { key ->
        val value = System.getProperty(key) ?: project.findProperty(key)?.toString()
        if (value != null) systemProperty(key, value)
    }
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = false
    }
}

dependencies {
    api(project(":transport-core"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
