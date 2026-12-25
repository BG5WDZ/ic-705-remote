plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core-protocol"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")

    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
    listOf("mock.host", "mock.port", "real.host", "real.port", "real.user", "real.password").forEach { key ->
        val value = System.getProperty(key) ?: project.findProperty(key)?.toString()
        if (value != null) systemProperty(key, value)
    }
}
