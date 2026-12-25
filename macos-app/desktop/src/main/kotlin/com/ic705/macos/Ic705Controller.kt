package com.ic705.macos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ic705.protocol.civ.CivCommands
import com.ic705.protocol.civ.CivFrame
import com.ic705.protocol.civ.CivReplies
import com.ic705.protocol.civ.FilterSlot
import com.ic705.protocol.civ.Mode
import com.ic705.protocol.scope.ScopeAssembler
import com.ic705.protocol.scope.ScopeSweep
import com.ic705.protocol.transport.LinkState
import com.ic705.protocol.transport.TransportConfig
import com.ic705.transport.NoopSocketBinder
import com.ic705.transport.WifiUdpTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

data class RadioState(
    val linkState: LinkState = LinkState.DISCONNECTED,
    val endpoint: String = "",
    val status: String = "尚未连接电台",
    val frequencyHz: Long = 0L,
    val mode: Mode = Mode.USB,
    val filter: FilterSlot = FilterSlot.FIL1,
    val levels: Map<Int, Int> = mapOf(
        CivCommands.LEVEL_AF to 128,
        CivCommands.LEVEL_RF to 255,
        CivCommands.LEVEL_SQL to 0,
        CivCommands.LEVEL_RF_POWER to 128
    ),
    val meters: Map<Int, Int> = emptyMap(),
    val functions: Map<Int, Boolean> = emptyMap(),
    val scope: ScopeSweep? = null,
    val txActive: Boolean = false,
    val totRemaining: Int = 0,
    val logs: List<String> = emptyList(),
    val rxAudioEnabled: Boolean = true,
    val rxAudioWarning: String? = null,
    val micWarning: String? = null,
    val fatalError: String? = null
)

class Ic705Controller {
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audio = AudioEngine()
    private val scopeAssembler = ScopeAssembler()
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

    var state by mutableStateOf(RadioState())
        private set

    val transmitTimeoutSeconds: Int get() = currentSettings.totSeconds

    private var transport: WifiUdpTransport? = null
    private var connectJob: Job? = null
    private var pollJob: Job? = null
    private var totJob: Job? = null
    private var currentSettings = ConnectionSettings()

    val isReady: Boolean get() = state.linkState == LinkState.READY

    fun connect(settings: ConnectionSettings) {
        val value = settings.normalized()
        val invalid = value.validationError()
        if (invalid != null) {
            state = state.copy(status = invalid, fatalError = invalid)
            return
        }
        currentSettings = value
        connectJob?.cancel()
        pollJob?.cancel()
        totJob?.cancel()
        audio.stopTx()
        transport?.let { old -> ioScope.launch { runCatching { old.disconnect() } } }
        scopeAssembler.reset()

        val next = WifiUdpTransport(NoopSocketBinder)
        transport = next
        bindTransport(next)
        state = RadioState(
            linkState = LinkState.DISCOVERING,
            endpoint = "${value.host}:${value.port}",
            status = if (value.allowExternal) "正在解析并连接 ${value.host}…" else "正在局域网 / VPN 内连接 ${value.host}…",
            rxAudioEnabled = value.rxAudio,
            logs = state.logs
        )
        if (value.rxAudio) {
            audio.startRx(true)?.let { warning ->
                state = state.copy(rxAudioWarning = warning)
            }
        }

        connectJob = uiScope.launch {
            val ok = next.connect(
                TransportConfig.Wifi(
                    host = value.host,
                    controlPort = value.port,
                    user = value.user,
                    password = value.password,
                    appName = "IC705-macOS",
                    allowExternal = value.allowExternal
                )
            )
            if (transport !== next) return@launch
            if (ok) {
                state = state.copy(
                    linkState = LinkState.READY,
                    status = "链路就绪 · ${if (value.allowExternal) "局域网 / VPN / 外网自动路由" else "仅 Wi-Fi / VPN"}",
                    fatalError = null
                )
                startPolling(next)
            } else {
                state = state.copy(
                    linkState = LinkState.FAILED,
                    status = "连接失败，请检查地址、端口、用户名和路由",
                    fatalError = "无法建立 IC-705 会话"
                )
            }
        }
    }

    fun disconnect() {
        val active = transport
        val wasTx = state.txActive
        audio.stopTx()
        totJob?.cancel()
        pollJob?.cancel()
        connectJob?.cancel()
        state = state.copy(linkState = LinkState.DISCONNECTED, status = "正在断开并释放电台会话…", txActive = false, totRemaining = 0)
        if (active != null) {
            uiScope.launch {
                if (wasTx) runCatching { active.send(CivCommands.setPtt(false)) }
                runCatching { active.disconnect() }
                if (transport === active) transport = null
                state = state.copy(linkState = LinkState.DISCONNECTED, status = "已断开")
            }
        }
    }

    fun setFrequency(hz: Long) {
        if (hz !in 30_000L..470_000_000L) return
        state = state.copy(frequencyHz = hz)
        send(CivCommands.setFrequency(hz))
    }

    fun setMode(mode: Mode) {
        state = state.copy(mode = mode)
        send(CivCommands.setMode(mode))
    }

    fun setLevel(subCommand: Int, normalized: Float) {
        val raw = (normalized.coerceIn(0f, 1f) * 255f).roundToInt()
        state = state.copy(levels = state.levels + (subCommand to raw))
        send(CivCommands.setLevel(subCommand, raw))
    }

    fun toggleFunction(subCommand: Int) {
        val current = state.functions[subCommand] == true
        val next = !current
        state = state.copy(functions = state.functions + (subCommand to next))
        send(CivCommands.setFunction(subCommand, if (next) 1 else 0))
    }

    fun setRxAudio(enabled: Boolean) {
        currentSettings = currentSettings.copy(rxAudio = enabled)
        audio.setRxEnabled(enabled)
        val warning = if (enabled) audio.startRx(true) else null
        state = state.copy(rxAudioEnabled = enabled, rxAudioWarning = warning)
    }

    fun applyPreferences(settings: ConnectionSettings) {
        currentSettings = currentSettings.copy(
            allowExternal = settings.allowExternal,
            rxAudio = settings.rxAudio,
            totSeconds = settings.totSeconds
        )
        if (state.rxAudioEnabled != settings.rxAudio) setRxAudio(settings.rxAudio)
    }

    fun setPtt(pressed: Boolean) {
        val active = transport ?: return
        if (pressed) {
            if (state.linkState != LinkState.READY || state.txActive) return
            state = state.copy(
                txActive = true,
                totRemaining = currentSettings.totSeconds,
                micWarning = null,
                status = "正在发射 · 松开发送键或等待超时保护"
            )
            uiScope.launch {
                if (!active.send(CivCommands.setPtt(true))) {
                    state = state.copy(txActive = false, totRemaining = 0, status = "PTT 指令发送失败")
                    return@launch
                }
            }
            audio.startTx { chunk -> active.sendAudio(chunk) }
            totJob?.cancel()
            totJob = uiScope.launch {
                val total = currentSettings.totSeconds
                repeat(total) { elapsed ->
                    delay(1_000)
                    if (!state.txActive) return@launch
                    state = state.copy(totRemaining = (total - elapsed - 1).coerceAtLeast(0))
                }
                if (state.txActive) {
                    stopPtt("已触发 ${total}s 发射超时保护，自动停止发射")
                }
            }
        } else {
            stopPtt("已停止发射")
        }
    }

    private fun stopPtt(status: String) {
        val wasActive = state.txActive
        totJob?.cancel()
        audio.stopTx()
        state = state.copy(txActive = false, totRemaining = 0, status = status)
        if (wasActive) send(CivCommands.setPtt(false))
    }

    private fun bindTransport(next: WifiUdpTransport) {
        ioScope.launch {
            next.logs.collect { entry ->
                if (transport !== next) return@collect
                val line = "${LocalTime.now().format(timeFormat)}  ${entry.message}"
                uiScope.launch {
                    if (transport === next) state = state.copy(logs = (state.logs + line).takeLast(100))
                }
            }
        }
        ioScope.launch {
            next.state.collect { link ->
                if (transport !== next) return@collect
                uiScope.launch {
                    if (transport !== next) return@launch
                    if (link != LinkState.READY && state.txActive) stopPtt("链路中断，自动停止发射")
                    state = state.copy(
                        linkState = link,
                        status = when (link) {
                            LinkState.DISCOVERING -> "正在搜索电台…"
                            LinkState.AUTHENTICATING -> "正在认证并协商 CI-V / 音频端口…"
                            LinkState.RECONNECTING -> "链路掉线，正在自动重连…"
                            LinkState.READY -> if (state.linkState == LinkState.RECONNECTING) "链路已恢复" else state.status
                            else -> state.status
                        }
                    )
                }
            }
        }
        ioScope.launch {
            next.incoming.collect { frame ->
                if (transport !== next) return@collect
                consumeFrame(frame)
            }
        }
        ioScope.launch {
            next.incomingAudio.collect { pcm ->
                if (transport === next) audio.playRx(pcm)
            }
        }
    }

    private fun consumeFrame(frame: CivFrame) {
        val sweep = scopeAssembler.offer(frame)
        val frequency = CivReplies.frequency(frame)
        val mode = CivReplies.mode(frame)
        val vfo = CivReplies.vfoMode(frame)
        val level = CivReplies.level(frame)
        val meter = CivReplies.meter(frame)
        val function = CivReplies.function(frame)
        if (sweep == null && frequency == null && mode == null && vfo == null && level == null && meter == null && function == null) return
        uiScope.launch {
            var nextState = state
            if (sweep != null) nextState = nextState.copy(scope = sweep)
            if (frequency != null) nextState = nextState.copy(frequencyHz = frequency)
            if (vfo != null) nextState = nextState.copy(mode = vfo.mode, filter = vfo.filter)
            if (mode != null) nextState = nextState.copy(mode = mode)
            if (level != null) nextState = nextState.copy(levels = nextState.levels + (level.subCommand to level.raw))
            if (meter != null) nextState = nextState.copy(meters = nextState.meters + (meter.subCommand to meter.raw))
            if (function != null) {
                nextState = nextState.copy(functions = nextState.functions + (function.first to (function.second != 0)))
            }
            state = nextState
        }
    }

    private fun startPolling(active: WifiUdpTransport) {
        pollJob?.cancel()
        pollJob = uiScope.launch {
            var tick = 0
            while (isActive && transport === active) {
                if (active.state.value == LinkState.READY) {
                    active.send(CivCommands.readFrequency())
                    active.send(CivCommands.readMeter(CivCommands.METER_S_METER))
                    if (tick % 2 == 0) {
                        active.send(CivCommands.readLevel(CivCommands.LEVEL_AF))
                        active.send(CivCommands.readLevel(CivCommands.LEVEL_RF))
                        active.send(CivCommands.readLevel(CivCommands.LEVEL_SQL))
                        active.send(CivCommands.readLevel(CivCommands.LEVEL_RF_POWER))
                        active.send(CivCommands.readMode())
                    }
                    if (tick % 5 == 0) {
                        listOf(
                            CivCommands.FUNC_PREAMP,
                            CivCommands.FUNC_NB,
                            CivCommands.FUNC_NR,
                            CivCommands.FUNC_ANF,
                            CivCommands.FUNC_COMP,
                            CivCommands.FUNC_VOX
                        ).forEach { active.send(CivCommands.readFunction(it)) }
                    }
                    if (tick == 1) {
                        active.send(CivCommands.setScopeOn(true))
                        active.send(CivCommands.setScopeDataOutput(true))
                        active.send(CivCommands.setScopeSpan(200_000L))
                    }
                }
                tick++
                delay(500)
            }
        }
    }

    private fun send(frame: CivFrame) {
        val active = transport ?: return
        uiScope.launch { active.send(frame) }
    }

    fun close() {
        audio.close()
        runBlocking { runCatching { transport?.disconnect() } }
        connectJob?.cancel()
        pollJob?.cancel()
        totJob?.cancel()
        ioScope.cancel()
        uiScope.cancel()
    }
}
