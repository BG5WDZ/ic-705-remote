import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.ui)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(project(":transport-core"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")

    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.ic705.macos.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.AppImage)
            packageName = "IC705 Remote"
            packageVersion = "1.1.0"
            description = "IC-705 LAN and external-network remote control for macOS"
            copyright = "GPL-3.0-or-later · based on BBRSZY/ic-705-remote"
            macOS {
                bundleID = "com.ic705.remote.macos"
                dockName = "IC705 Remote"
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>IC705 Remote 使用麦克风采集语音并发送到 IC-705。</string>
                    """.trimIndent()
                }
                entitlementsFile.set(file("src/main/resources/entitlements.plist"))
                runtimeEntitlementsFile.set(file("src/main/resources/entitlements.plist"))
            }
        }
    }
}

tasks.test {
    useJUnit()
    listOf("mock.host", "mock.port").forEach { key ->
        val value = System.getProperty(key) ?: project.findProperty(key)?.toString()
        if (value != null) systemProperty(key, value)
    }
}
