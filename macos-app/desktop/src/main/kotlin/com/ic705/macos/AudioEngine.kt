package com.ic705.macos

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine
import java.util.concurrent.atomic.AtomicBoolean

/** 12 kHz / 16-bit / mono PCM bridge between the radio and macOS sound devices. */
class AudioEngine {
    private val format = AudioFormat(12_000f, 16, 1, true, false)
    private val lock = Any()
    private var rxLine: SourceDataLine? = null
    private var txLine: TargetDataLine? = null
    private var txThread: Thread? = null
    private var rxEnabled = true
    private val txActive = AtomicBoolean(false)

    fun startRx(enabled: Boolean): String? {
        rxEnabled = enabled
        if (!enabled) return null
        synchronized(lock) {
            if (rxLine?.isOpen == true) return null
            return runCatching {
                val info = DataLine.Info(SourceDataLine::class.java, format)
                val line = AudioSystem.getLine(info) as SourceDataLine
                line.open(format, 480 * 12)
                line.start()
                rxLine = line
                null
            }.getOrElse { "接收音频设备不可用：${it.message ?: it.javaClass.simpleName}" }
        }
    }

    fun setRxEnabled(enabled: Boolean) {
        rxEnabled = enabled
        if (!enabled) stopRx() else startRx(true)
    }

    fun playRx(pcm: ByteArray) {
        if (!rxEnabled || pcm.isEmpty()) return
        val line = synchronized(lock) { rxLine } ?: return
        runCatching { line.write(pcm, 0, pcm.size) }
    }

    fun startTx(onChunk: (ByteArray) -> Unit): String? {
        if (txActive.get()) return null
        txActive.set(true)
        val thread = Thread({
            var line: TargetDataLine? = null
            try {
                val info = DataLine.Info(TargetDataLine::class.java, format)
                line = (AudioSystem.getLine(info) as TargetDataLine).also {
                    it.open(format, 480 * 10)
                    it.start()
                    synchronized(lock) { txLine = it }
                }
                val buffer = ByteArray(480)
                while (txActive.get()) {
                    val count = line.read(buffer, 0, buffer.size)
                    if (count > 0) onChunk(buffer.copyOf(count))
                }
            } catch (_: Throwable) {
                // UI reads txMicrophoneReady to explain that control/carrier remains available.
            } finally {
                runCatching { line?.stop() }
                runCatching { line?.close() }
                synchronized(lock) { if (txLine === line) txLine = null }
                txActive.set(false)
            }
        }, "ic705-mac-tx-audio").apply {
            isDaemon = true
            start()
        }
        txThread = thread
        return null
    }

    fun stopTx() {
        txActive.set(false)
        val line = synchronized(lock) { txLine }
        runCatching { line?.stop() }
        runCatching { line?.close() }
        runCatching { txThread?.join(300) }
        txThread = null
    }

    fun stopRx() {
        val line = synchronized(lock) {
            val old = rxLine
            rxLine = null
            old
        }
        runCatching { line?.stop() }
        runCatching { line?.close() }
    }

    fun close() {
        stopTx()
        stopRx()
    }
}
