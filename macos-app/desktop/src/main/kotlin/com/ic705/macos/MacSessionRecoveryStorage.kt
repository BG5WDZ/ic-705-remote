package com.ic705.macos

import com.ic705.transport.SessionRecoveryStorage
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties

/** macOS 端将恢复检查点写入 Application Support，权限固定为当前用户只读写。 */
class MacSessionRecoveryStorage(
    private val file: Path = defaultFile()
) : SessionRecoveryStorage {
    override fun read(): String? {
        if (!Files.isRegularFile(file)) return null
        val props = Properties()
        return runCatching {
            Files.newInputStream(file).use(props::load)
            props.getProperty(KEY_SESSIONS)
        }.getOrNull()
    }

    override fun write(value: String) {
        val props = Properties().apply { setProperty(KEY_SESSIONS, value) }
        runCatching {
            Files.createDirectories(file.parent)
            Files.newOutputStream(file).use { props.store(it, "IC705 Remote Icom session recovery") }
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"))
        }
    }

    companion object {
        private const val KEY_SESSIONS = "sessions"

        fun defaultFile(): Path = Paths.get(
            System.getProperty("user.home"),
            "Library",
            "Application Support",
            "IC705 Remote",
            "session_recovery.properties"
        )
    }
}
