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
import com.ic705.transport.IcomSessionRecovery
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
    val settingsLoaded: Boolean = false,
    val poweringOff: Boolean = false,
    val txActive: Boolean = false,
    val totRemaining: Int = 0,
    val logs: List<String> = emptyList(),
    val rxAudioEnabled: Boolean = true,
    val rxAudioWarning: String? = null,
    val micWarning: String? = null,
    val fatalError: String? = null
)

class Ic705Controller(
    private val sessionRecovery: IcomSessionRecovery? = IcomSessionRecovery(MacSessionRecoveryStorage())
) {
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
    private var syncJob: Job? = null
    private var totJob: Job? = null
    private var powerOffJob: Job? = null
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
        powerOffJob?.cancel()
        pollJob?.cancel()
        syncJob?.cancel()
        totJob?.cancel()
        audio.stopTx()
        transport?.let { old -> ioScope.launch { runCatching { old.disconnect() } } }
        scopeAssembler.reset()

        val next = WifiUdpTransport(NoopSocketBinder, sessionRecovery)
        transport = next
        bindTransport(next)
        // 轮询必须独立于 connect() 的首次 20 秒超时。真实电台释放旧会话后可能稍晚才 READY，
        // 状态流到 READY 时仍要自动载入频率、模式、滤波器、电平、功能键与 Scope。
        startPolling(next)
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
            } else {
                val liveState = next.state.value
                state = if (liveState == LinkState.FAILED) {
                    state.copy(
                        linkState = LinkState.FAILED,
                        status = "认证被拒绝，请检查用户名和密码",
                        fatalError = "无法建立 IC-705 会话"
                    )
                } else {
                    // WifiUdpTransport 在 20 秒超时后仍会后台退避重试；这里不能锁死在 FAILED。
                    state.copy(
                        linkState = liveState,
                        status = "首次握手超时，后台继续重试；就绪后会自动载入电台状态与频谱",
                        fatalError = null
                    )
                }
            }
        }
    }

    fun disconnect() {
        val active = transport
        val wasTx = state.txActive
        audio.stopTx()
        totJob?.cancel()
        pollJob?.cancel()
        syncJob?.cancel()
        connectJob?.cancel()
        powerOffJob?.cancel()
        state = state.copy(linkState = LinkState.DISCONNECTED, status = "正在断开并释放电台会话…", txActive = false, poweringOff = false, totRemaining = 0)
        if (active != null) {
            uiScope.launch {
                if (wasTx) runCatching { active.send(CivCommands.setPtt(false)) }
                runCatching { active.disconnect() }
                audio.stopRx()
                if (transport === active) transport = null
                state = state.copy(linkState = LinkState.DISCONNECTED, status = "已断开")
            }
        }
    }

    /**
     * 仅由“电台软关机”确认框调用，和普通断开 / 退出应用严格分离。
     * 对齐 ARCH-ICOM：先停 PTT 与音频，再发送两轮共 6 帧 CI-V 0x18 00，
     * 最后发送 UDP DISCONNECT 释放会话，避免会话结束又被自动重连拉起。
     */
    fun powerOff() {
        val active = transport ?: return
        if (state.linkState != LinkState.READY || state.poweringOff) return
        val wasTx = state.txActive
        totJob?.cancel()
        audio.stopTx()
        pollJob?.cancel()
        pollJob = null
        syncJob?.cancel()
        syncJob = null
        state = state.copy(
            txActive = false,
            totRemaining = 0,
            poweringOff = true,
            status = "正在发送电台软关机指令…"
        )
        powerOffJob?.cancel()
        powerOffJob = uiScope.launch {
            var sentAll = false
            try {
                if (wasTx) runCatching { active.send(CivCommands.setPtt(false)) }
                repeat(2) {
                    repeat(3) {
                        runCatching { active.send(CivCommands.setPowerState(false)) }
                        delay(70)
                    }
                    delay(120)
                }
                delay(250)
                sentAll = true
                runCatching { active.disconnect() }
            } finally {
                audio.stopRx()
                if (transport === active) {
                    transport = null
                    state = if (sentAll) {
                        RadioState(
                            linkState = LinkState.DISCONNECTED,
                            endpoint = state.endpoint,
                            status = "电台已软关机，远程会话已释放；下次使用前需重新打开电台电源",
                            logs = state.logs,
                            rxAudioEnabled = currentSettings.rxAudio,
                            rxAudioWarning = state.rxAudioWarning
                        )
                    } else {
                        state.copy(poweringOff = false, status = "软关机已取消")
                    }
                }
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
                    if (state.poweringOff) {
                        state = state.copy(linkState = link)
                        return@launch
                    }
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
            var previousLink: LinkState? = null
            var tick = 0
            while (isActive && transport === active) {
                val link = active.state.value
                if (link == LinkState.READY) {
                    if (previousLink != LinkState.READY) {
                        state = state.copy(
                            linkState = LinkState.READY,
                            status = "链路就绪，正在载入电台现有设置…",
                            fatalError = null,
                            settingsLoaded = false
                        )
                        syncJob?.cancel()
                        syncJob = uiScope.launch { syncRadioState(active) }
                    }
                    active.send(CivCommands.readFrequency())
                    val meterOrder = listOf(
                        CivCommands.METER_S_METER,
                        CivCommands.METER_POWER,
                        CivCommands.METER_SWR,
                        CivCommands.METER_ALC
                    )
                    active.send(CivCommands.readMeter(meterOrder[tick % meterOrder.size]))
                    if (tick % 2 == 0) {
                        val levelOrder = listOf(
                            CivCommands.LEVEL_AF,
                            CivCommands.LEVEL_RF,
                            CivCommands.LEVEL_SQL,
                            CivCommands.LEVEL_RF_POWER
                        )
                        active.send(CivCommands.readLevel(levelOrder[(tick / 2) % levelOrder.size]))
                    }
                    if (tick % 3 == 0) {
                        val functionOrder = listOf(
                            CivCommands.FUNC_PREAMP,
                            CivCommands.FUNC_NB,
                            CivCommands.FUNC_NR,
                            CivCommands.FUNC_ANF,
                            CivCommands.FUNC_COMP,
                            CivCommands.FUNC_VOX,
                            CivCommands.FUNC_MONITOR,
                            CivCommands.FUNC_DIAL_LOCK
                        )
                        active.send(CivCommands.readFunction(functionOrder[(tick / 3) % functionOrder.size]))
                    }
                    if (tick % 6 == 0) {
                        active.send(CivCommands.readVfoMode())
                    }
                }
                previousLink = link
                tick++
                delay(500)
            }
        }
    }

    /**
     * READY 后顺序读取电台现状，命令之间留出间隔，避免真实机瞬时丢包。
     * 只读现有频率、模式、滤波器、电平与功能状态；绝不会用 27 15 SPAN 覆盖电台当前扫宽。
     * Scope 先仅开启 CI-V 数据输出；若电台本机 Scope 原本关闭、650ms 内无扫频数据，才自动打开 Scope。
     */
    private suspend fun syncRadioState(active: WifiUdpTransport) {
        val queries = buildList {
            add(CivCommands.readFrequency())
            add(CivCommands.readVfoMode())
            add(CivCommands.readMeter(CivCommands.METER_S_METER))
            add(CivCommands.readMeter(CivCommands.METER_POWER))
            add(CivCommands.readMeter(CivCommands.METER_SWR))
            add(CivCommands.readMeter(CivCommands.METER_ALC))
            add(CivCommands.readLevel(CivCommands.LEVEL_AF))
            add(CivCommands.readLevel(CivCommands.LEVEL_RF))
            add(CivCommands.readLevel(CivCommands.LEVEL_SQL))
            add(CivCommands.readLevel(CivCommands.LEVEL_RF_POWER))
            listOf(
                CivCommands.FUNC_PREAMP,
                CivCommands.FUNC_NB,
                CivCommands.FUNC_NR,
                CivCommands.FUNC_ANF,
                CivCommands.FUNC_COMP,
                CivCommands.FUNC_VOX,
                CivCommands.FUNC_MONITOR,
                CivCommands.FUNC_DIAL_LOCK
            ).forEach { add(CivCommands.readFunction(it)) }
        }
        for (query in queries) {
            if (transport !== active || active.state.value != LinkState.READY) return
            active.send(query)
            delay(55)
        }
        if (transport !== active || active.state.value != LinkState.READY) return
        active.send(CivCommands.setScopeDataOutput(true))
        delay(650)
        // 不覆盖电台现有 Scope 模式、中心频率或 SPAN。只有等待后完全没有扫频回帧时，
        // 才把本机 Scope 打开（并重新确认数据输出），用于首次连接且电台屏幕频谱关闭的情况。
        if (state.scope == null && transport === active && active.state.value == LinkState.READY) {
            active.send(CivCommands.setScopeOn(true))
            delay(90)
            if (transport !== active || active.state.value != LinkState.READY) return
            active.send(CivCommands.setScopeDataOutput(true))
            delay(550)
        }
        if (transport !== active || active.state.value != LinkState.READY) return
        state = state.copy(
            settingsLoaded = true,
            status = if (state.scope == null) {
                "电台设置已载入；等待 Scope 数据，请确认电台本机频谱已开启"
            } else {
                "电台设置与实时频谱已载入"
            }
        )
    }

    /** 控制台 / 频谱页的手动“刷新电台”动作。 */
    fun refreshRadioState() {
        val active = transport ?: return
        if (active.state.value != LinkState.READY) return
        syncJob?.cancel()
        state = state.copy(settingsLoaded = false, status = "正在重新读取电台设置…")
        syncJob = uiScope.launch { syncRadioState(active) }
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
        syncJob?.cancel()
        totJob?.cancel()
        powerOffJob?.cancel()
        ioScope.cancel()
        uiScope.cancel()
    }
}
