package com.ic705.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class IcomSessionRecoveryTest {
    private class MemoryStorage : SessionRecoveryStorage {
        var value: String? = null
        override fun read(): String? = value
        override fun write(value: String) { this.value = value }
    }

    private fun freePort(): Int = DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { it.localPort }

    private fun receive(socket: DatagramSocket, count: Int): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        socket.soTimeout = 2_000
        repeat(count) {
            val buf = ByteArray(2048)
            val p = DatagramPacket(buf, buf.size)
            socket.receive(p)
            out += p.data.copyOfRange(p.offset, p.offset + p.length)
        }
        return out
    }

    @Test
    fun `persisted checkpoint replays arch compatible cleanup before next login`() {
        val loopback = InetAddress.getByName("127.0.0.1")
        val controlServer = DatagramSocket(0, loopback)
        val civServer = DatagramSocket(0, loopback)
        val audioServer = DatagramSocket(0, loopback)
        val controlLocalPort = freePort()
        val civLocalPort = freePort()
        val audioLocalPort = freePort()
        val storage = MemoryStorage()
        val savedAt = 1_000_000L
        try {
            IcomSessionRecovery(storage) { savedAt }.record(
                targetHost = "radio.example.lan",
                endpoint = "127.0.0.1",
                controlPort = controlServer.localPort,
                localId = 0x11223344L,
                remoteId = 0x55667788L,
                localPort = controlLocalPort,
                localToken = 0x1234,
                rigToken = 0x99AABBCCL,
                nextTrackedSeq = 5,
                nextInnerSeq = 7,
                civ = IcomStreamCheckpoint(
                    localId = 0x10203040,
                    remoteId = 0x50607080L.toInt(),
                    localPort = civLocalPort,
                    remotePort = civServer.localPort,
                    trackedSeq = 9,
                    innerSeq = 3
                ),
                audio = IcomStreamCheckpoint(
                    localId = 0x0A0B0C0D,
                    remoteId = 0x60708090L.toInt(),
                    localPort = audioLocalPort,
                    remotePort = audioServer.localPort,
                    trackedSeq = 11,
                    innerSeq = 0
                )
            )

            // 新进程只拿到同一个持久化存储，也必须能恢复并释放旧会话。
            val reopened = IcomSessionRecovery(storage)
            assertEquals(1, reopened.load().size)
            assertTrue(reopened.releasePrevious(
                targetHost = "radio.example.lan",
                controlPort = controlServer.localPort,
                targetAddress = loopback,
                binder = NoopSocketBinder,
                nowMs = savedAt + 5_000L
            ))

            val control = receive(controlServer, 5)
            assertEquals(listOf(0x40, 0x40, 0x10, 0x10, 0x10), control.map { it.size })
            assertEquals(0x01, control[0][21].toInt() and 0xFF)
            assertEquals(0x01, control[1][21].toInt() and 0xFF)
            assertTrue(control.drop(2).all { it[4].toInt() == 0x05 })

            val civ = receive(civServer, 4)
            assertEquals(listOf(0x16, 0x16, 0x10, 0x10), civ.map { it.size })
            assertEquals(0x00, civ[0][0x15].toInt() and 0xFF)
            assertTrue(civ.drop(2).all { it[4].toInt() == 0x05 })

            val audio = receive(audioServer, 2)
            assertEquals(listOf(0x10, 0x10), audio.map { it.size })
            assertTrue(audio.all { it[4].toInt() == 0x05 })

            reopened.clear("radio.example.lan", null, controlServer.localPort)
            assertTrue(IcomSessionRecovery(storage).load().isEmpty())
        } finally {
            controlServer.close(); civServer.close(); audioServer.close()
        }
    }

    @Test
    fun `expired checkpoint is not replayed`() {
        val storage = MemoryStorage()
        val port = freePort()
        IcomSessionRecovery(storage) { 100L }.record(
            targetHost = "radio", endpoint = "127.0.0.1", controlPort = 50001,
            localId = 1, remoteId = 2, localPort = port, localToken = 3, rigToken = 4,
            nextTrackedSeq = 1, nextInnerSeq = 1
        )
        assertFalse(IcomSessionRecovery(storage).releasePrevious(
            targetHost = "radio", controlPort = 50001,
            targetAddress = InetAddress.getByName("127.0.0.1"),
            binder = NoopSocketBinder,
            nowMs = 100L + 24L * 60L * 60_000L + 1L
        ))
    }
}
