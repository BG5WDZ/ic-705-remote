package com.ic705.macos

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties

data class ConnectionSettings(
    val host: String = "192.168.59.1",
    val port: Int = 50001,
    val user: String = "",
    val password: String = "",
    val allowExternal: Boolean = true,
    val rxAudio: Boolean = true,
    val totSeconds: Int = 20
) {
    fun normalized(): ConnectionSettings = copy(
        host = host.trim().removePrefix("http://").removePrefix("https://").trimEnd('/'),
        port = port.coerceIn(1, 65535),
        user = user.trim(),
        allowExternal = allowExternal,
        totSeconds = totSeconds.coerceIn(5, 60)
    )

    fun validationError(): String? = when {
        host.isBlank() -> "请填写电台、VPN 或公网映射地址"
        port !in 1..65535 -> "UDP 端口必须在 1–65535 之间"
        user.isBlank() -> "请填写 IC-705 Network User1 用户名"
        else -> null
    }
}

class AppSettingsStore(
    private val file: Path = defaultFile()
) {
    fun load(): ConnectionSettings {
        if (!Files.isRegularFile(file)) return ConnectionSettings()
        val props = Properties()
        return runCatching {
            Files.newInputStream(file).use(props::load)
            ConnectionSettings(
                host = props.getProperty("host", "192.168.59.1"),
                port = props.getProperty("port", "50001").toIntOrNull() ?: 50001,
                user = props.getProperty("user", ""),
                password = props.getProperty("password", ""),
                allowExternal = props.getProperty("allowExternal", "true").toBooleanStrictOrNull() ?: true,
                rxAudio = props.getProperty("rxAudio", "true").toBooleanStrictOrNull() ?: true,
                totSeconds = props.getProperty("totSeconds", "20").toIntOrNull() ?: 20
            ).normalized()
        }.getOrElse { ConnectionSettings() }
    }

    fun save(settings: ConnectionSettings) {
        val value = settings.normalized()
        val props = Properties().apply {
            setProperty("host", value.host)
            setProperty("port", value.port.toString())
            setProperty("user", value.user)
            setProperty("password", value.password)
            setProperty("allowExternal", value.allowExternal.toString())
            setProperty("rxAudio", value.rxAudio.toString())
            setProperty("totSeconds", value.totSeconds.toString())
        }
        runCatching {
            Files.createDirectories(file.parent)
            Files.newOutputStream(file).use { props.store(it, "IC705 Remote macOS settings") }
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"))
        }
    }

    companion object {
        fun defaultFile(): Path = Paths.get(
            System.getProperty("user.home"),
            "Library",
            "Application Support",
            "IC705 Remote",
            "settings.properties"
        )
    }
}
