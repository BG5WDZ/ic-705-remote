package com.ic705.transport

import com.ic705.protocol.udp.UdpProtocol
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.net.URLEncoder

data class IcomStreamCheckpoint(
    val localId: Int = 0,
    val remoteId: Int = 0,
    val localPort: Int = 0,
    val remotePort: Int = 0,
    val trackedSeq: Int = 0,
    val innerSeq: Int = 0
)

data class IcomSessionCheckpoint(
    val targetHost: String,
    val endpoint: String?,
    val controlPort: Int,
    val localId: Int,
    val remoteId: Int,
    val localPort: Int,
    val localToken: Int,
    val rigToken: Long,
    val nextTrackedSeq: Int,
    val nextInnerSeq: Int,
    val lastSeenAtMs: Long,
    val civ: IcomStreamCheckpoint? = null,
    val audio: IcomStreamCheckpoint? = null
)

interface SessionRecoveryStorage {
    fun read(): String?
    fun write(value: String)
}

/**
 * 跨进程保存 IC-705 的单会话检查点，并在下一次连接前重复发送释放包。
 * 当 App 崩溃、被强杀或 UDP 清理包丢失时，电台仍可能占用旧会话；IC-705 同一时间只服务一个远程会话。
 */
class IcomSessionRecovery(
    private val storage: SessionRecoveryStorage?,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val lock = Any()

    fun load(): List<IcomSessionCheckpoint> = synchronized(lock) {
        runCatching { decode(storage?.read().orEmpty()) }.getOrDefault(emptyList())
            .filter { it.lastSeenAtMs > 0L }
    }

    fun record(
        targetHost: String,
        endpoint: String?,
        controlPort: Int,
        localId: Long,
        remoteId: Long,
        localPort: Int,
        localToken: Int,
        rigToken: Long,
        nextTrackedSeq: Int,
        nextInnerSeq: Int,
        civ: IcomStreamCheckpoint? = null,
        audio: IcomStreamCheckpoint? = null
    ) {
        if (localId == 0L || remoteId == 0L || controlPort !in 1..65535 || localPort !in 1..65535) return
        val hostNorm = targetHost.trim().lowercase()
        val endpointNorm = endpoint?.trim()?.lowercase().orEmpty().ifBlank { null }
        val checkpoint = IcomSessionCheckpoint(
            targetHost = hostNorm,
            endpoint = endpointNorm,
            controlPort = controlPort,
            localId = localId.toInt(),
            remoteId = remoteId.toInt(),
            localPort = localPort,
            localToken = localToken,
            rigToken = rigToken,
            nextTrackedSeq = nextTrackedSeq,
            nextInnerSeq = nextInnerSeq,
            lastSeenAtMs = clock(),
            civ = civ ?: IcomStreamCheckpoint(),
            audio = audio ?: IcomStreamCheckpoint()
        )
        synchronized(lock) {
            val retained = load().filterNot { matches(it, hostNorm, endpointNorm, controlPort) }
            val next = (retained + checkpoint).sortedByDescending { it.lastSeenAtMs }.take(MAX_RECORDS)
            runCatching { storage?.write(encode(next)) }
        }
    }

    fun clear(targetHost: String, endpoint: String?, controlPort: Int) {
        val hostNorm = targetHost.trim().lowercase()
        val endpointNorm = endpoint?.trim()?.lowercase()
        synchronized(lock) {
            val retained = load().filterNot { matches(it, hostNorm, endpointNorm, controlPort) }
            runCatching { storage?.write(encode(retained)) }
        }
    }

    /** 与 ARCH-ICOM 一样，发送重复的 Token 删除、Control/Audio DISCONNECT 和 CI-V close。 */
    fun releasePrevious(
        targetHost: String,
        controlPort: Int,
        targetAddress: InetAddress,
        binder: SocketBinder,
        nowMs: Long = clock()
    ): Boolean {
        val hostNorm = targetHost.trim().lowercase()
        val endpointNorm = targetAddress.hostAddress?.trim()?.lowercase()
        val checkpoints = load().filter { cp ->
            cp.controlPort == controlPort &&
                (cp.targetHost.equals(hostNorm, true) ||
                    (!endpointNorm.isNullOrBlank() &&
                        (cp.endpoint.equals(endpointNorm, true) || cp.targetHost.equals(endpointNorm, true)))) &&
                cp.lastSeenAtMs <= nowMs && nowMs - cp.lastSeenAtMs <= RELEASE_MAX_AGE_MS
        }
        if (checkpoints.isEmpty()) return false

        var sentAny = false
        for (saved in checkpoints) {
            val localId = saved.localId.toLong() and 0xFFFFFFFFL
            val remoteId = saved.remoteId.toLong() and 0xFFFFFFFFL
            val tokenDelete = UdpProtocol.withSequence(
                UdpProtocol.token(
                    UdpProtocol.TOKEN_REMOVE,
                    localId,
                    remoteId,
                    saved.nextInnerSeq,
                    saved.localToken,
                    saved.rigToken
                ),
                saved.nextTrackedSeq
            )
            val disconnect = UdpProtocol.disconnect(0, localId, remoteId)
            if (sendPackets(
                    targetAddress,
                    saved.localPort,
                    controlPort,
                    listOf(tokenDelete, tokenDelete, disconnect, disconnect, disconnect),
                    binder
                )
            ) sentAny = true

            val civ = saved.civ
            if (civ != null && civ.localId != 0 && civ.remoteId != 0 && civ.localPort in 1..65535 && civ.remotePort in 1..65535) {
                val civLocal = civ.localId.toLong() and 0xFFFFFFFFL
                val civRemote = civ.remoteId.toLong() and 0xFFFFFFFFL
                val close = UdpProtocol.withSequence(
                    UdpProtocol.openCloseCiv(false, civLocal, civRemote, civ.innerSeq),
                    civ.trackedSeq
                )
                val civDisconnect = UdpProtocol.disconnect(0, civLocal, civRemote)
                if (sendPackets(
                        targetAddress,
                        civ.localPort,
                        civ.remotePort,
                        listOf(close, close, civDisconnect, civDisconnect),
                        binder
                    )
                ) sentAny = true
            }

            val audio = saved.audio
            if (audio != null && audio.localId != 0 && audio.remoteId != 0 && audio.localPort in 1..65535 && audio.remotePort in 1..65535) {
                val audioLocal = audio.localId.toLong() and 0xFFFFFFFFL
                val audioRemote = audio.remoteId.toLong() and 0xFFFFFFFFL
                val audioDisconnect = UdpProtocol.disconnect(0, audioLocal, audioRemote)
                if (sendPackets(
                        targetAddress,
                        audio.localPort,
                        audio.remotePort,
                        listOf(audioDisconnect, audioDisconnect),
                        binder
                    )
                ) sentAny = true
            }
        }
        if (sentAny) runCatching { Thread.sleep(500L) }
        return sentAny
    }

    private fun sendPackets(
        address: InetAddress,
        localPort: Int,
        remotePort: Int,
        packets: List<ByteArray>,
        binder: SocketBinder
    ): Boolean {
        if (localPort !in 1..65535 || remotePort !in 1..65535) return false
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket(null).apply { reuseAddress = true }
            socket.bind(InetSocketAddress(localPort))
            runCatching { binder.bind(socket, address) }
            for (packet in packets) {
                socket.send(DatagramPacket(packet, packet.size, address, remotePort))
                runCatching { Thread.sleep(45L) }
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun matches(cp: IcomSessionCheckpoint, hostNorm: String, endpointNorm: String?, port: Int): Boolean {
        if (cp.controlPort != port) return false
        return cp.targetHost.equals(hostNorm, true) ||
            (!endpointNorm.isNullOrBlank() && (cp.endpoint.equals(endpointNorm, true) || cp.targetHost.equals(endpointNorm, true)))
    }

    private fun encode(items: List<IcomSessionCheckpoint>): String = items.joinToString("\n") { cp ->
        fun enc(s: String?): String = URLEncoder.encode(s.orEmpty(), Charsets.UTF_8.name())
        val civ = cp.civ ?: IcomStreamCheckpoint()
        val audio = cp.audio ?: IcomStreamCheckpoint()
        listOf(
            FORMAT_VERSION, enc(cp.targetHost), enc(cp.endpoint), cp.controlPort,
            cp.localId.toLong() and 0xFFFFFFFFL, cp.remoteId.toLong() and 0xFFFFFFFFL,
            cp.localPort, cp.localToken, cp.rigToken, cp.nextTrackedSeq, cp.nextInnerSeq, cp.lastSeenAtMs,
            civ.localId.toLong() and 0xFFFFFFFFL, civ.remoteId.toLong() and 0xFFFFFFFFL,
            civ.localPort, civ.remotePort, civ.trackedSeq, civ.innerSeq,
            audio.localId.toLong() and 0xFFFFFFFFL, audio.remoteId.toLong() and 0xFFFFFFFFL,
            audio.localPort, audio.remotePort
        ).joinToString("|")
    }

    private fun decode(raw: String): List<IcomSessionCheckpoint> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            runCatching {
                val f = line.split('|')
                if (f.size < 22 || f[0].toIntOrNull() != FORMAT_VERSION) return@runCatching null
                val civLocal = f[12].toLong().toInt()
                val civRemote = f[13].toLong().toInt()
                val civ = IcomStreamCheckpoint(
                    localId = civLocal,
                    remoteId = civRemote,
                    localPort = f[14].toInt(),
                    remotePort = f[15].toInt(),
                    trackedSeq = f[16].toInt().toShort().toInt(),
                    innerSeq = f[17].toInt().toShort().toInt()
                ).takeUnless { it.localId == 0 && it.remoteId == 0 }
                val audioLocal = f[18].toLong().toInt()
                val audioRemote = f[19].toLong().toInt()
                val audio = IcomStreamCheckpoint(
                    localId = audioLocal,
                    remoteId = audioRemote,
                    localPort = f[20].toInt(),
                    remotePort = f[21].toInt()
                ).takeUnless { it.localId == 0 && it.remoteId == 0 }
                IcomSessionCheckpoint(
                    targetHost = URLDecoder.decode(f[1], Charsets.UTF_8.name()),
                    endpoint = URLDecoder.decode(f[2], Charsets.UTF_8.name()).ifBlank { null },
                    controlPort = f[3].toInt(),
                    localId = f[4].toLong().toInt(),
                    remoteId = f[5].toLong().toInt(),
                    localPort = f[6].toInt(),
                    localToken = f[7].toInt(),
                    rigToken = f[8].toLong(),
                    nextTrackedSeq = f[9].toInt().toShort().toInt(),
                    nextInnerSeq = f[10].toInt().toShort().toInt(),
                    lastSeenAtMs = f[11].toLong(),
                    civ = civ,
                    audio = audio
                )
            }.getOrNull()
        }.toList()
    }

    private companion object {
        const val FORMAT_VERSION = 1
        const val MAX_RECORDS = 12
        const val RELEASE_MAX_AGE_MS = 24 * 60 * 60_000L
    }
}
