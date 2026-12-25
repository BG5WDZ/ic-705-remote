package com.ic705.macos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ic705.protocol.civ.CivCommands
import com.ic705.protocol.civ.Mode
import com.ic705.protocol.transport.LinkState

private data class BandPreset(val label: String, val hz: Long)

private val bands = listOf(
    BandPreset("160m", 1_900_000L),
    BandPreset("80m", 3_600_000L),
    BandPreset("40m", 7_100_000L),
    BandPreset("20m", 14_270_000L),
    BandPreset("15m", 21_270_000L),
    BandPreset("10m", 28_500_000L),
    BandPreset("6m", 50_150_000L),
    BandPreset("2m", 145_520_000L),
    BandPreset("70cm", 433_500_000L)
)

private val modeChoices = listOf(Mode.LSB, Mode.USB, Mode.CW, Mode.AM, Mode.FM, Mode.DV)
private val functionChoices = listOf(
    "PRE" to CivCommands.FUNC_PREAMP,
    "NB" to CivCommands.FUNC_NB,
    "NR" to CivCommands.FUNC_NR,
    "ANF" to CivCommands.FUNC_ANF,
    "COMP" to CivCommands.FUNC_COMP,
    "VOX" to CivCommands.FUNC_VOX
)

@Composable
fun ControlScreen(controller: Ic705Controller) {
    val state = controller.state
    var directFrequency by remember { mutableStateOf("") }
    val ready = state.linkState == LinkState.READY

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("电台控制台", color = MacPalette.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text("大频率视窗、仪表、电平与按住发射集中在单屏；所有控制均经真实 CI-V 指令。", color = MacPalette.Muted, fontSize = 12.sp)
            }
            if (ready) {
                GhostButton("刷新电台", controller::refreshRadioState, active = state.settingsLoaded)
                Spacer(Modifier.width(8.dp))
            }
            Pill(
                when {
                    !ready && state.linkState == LinkState.RECONNECTING -> "RECONNECTING"
                    !ready -> "OFFLINE"
                    state.settingsLoaded -> "STATE LOADED"
                    else -> "LOADING STATE"
                },
                if (ready && state.settingsLoaded) MacPalette.Green else MacPalette.Amber,
                filled = true
            )
            Spacer(Modifier.width(9.dp))
            Pill(state.endpoint.ifBlank { "未选择电台" }, MacPalette.Muted)
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Panel(Modifier.weight(1.55f), padding = 22.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill("VFO A", MacPalette.Accent, filled = true)
                    Spacer(Modifier.width(8.dp))
                    Pill(state.mode.label, MacPalette.AccentBlue, filled = true)
                    Spacer(Modifier.width(8.dp))
                    Pill("FIL ${state.filter.wire}", MacPalette.Muted)
                    Spacer(Modifier.weight(1f))
                    Text("VFO · SELECTED", color = MacPalette.Dim, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    formatFrequency(state.frequencyHz),
                    color = if (ready) MacPalette.Text else MacPalette.Dim,
                    fontSize = 51.sp,
                    lineHeight = 55.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
                Text(
                    if (state.frequencyHz > 0) "MHz" else "等待电台回读频率",
                    color = MacPalette.Muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    bands.forEach { band ->
                        GhostButton(band.label, { controller.setFrequency(band.hz) }, enabled = ready, active = state.frequencyHz in band.hz..band.hz + 500_000L)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(-10_000L to "−10k", -1_000L to "−1k", -100L to "−100", 100L to "+100", 1_000L to "+1k", 10_000L to "+10k").forEach { (delta, label) ->
                        GhostButton(label, { controller.setFrequency((state.frequencyHz + delta).coerceAtLeast(30_000L)) }, enabled = ready)
                    }
                    Spacer(Modifier.weight(1f))
                    MacTextField(
                        value = directFrequency,
                        onValueChange = { directFrequency = it.filter { ch -> ch.isDigit() || ch == '.' }.take(12) },
                        label = "频率 MHz",
                        placeholder = "14.270",
                        enabled = ready,
                        modifier = Modifier.width(138.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    GhostButton("跳转", {
                        directFrequency.toDoubleOrNull()?.let { mhz -> controller.setFrequency((mhz * 1_000_000.0).toLong()) }
                    }, enabled = ready && directFrequency.toDoubleOrNull() != null)
                }
            }

            Panel(Modifier.weight(0.72f), raised = true) {
                SectionTitle("实时仪表", if (ready) "500 ms 轮询 · 原始表值归一显示" else "连接后刷新", trailing = { Pill("LIVE", MacPalette.Green) })
                Spacer(Modifier.height(20.dp))
                MeterBar("信号 S-METER", (state.meters[CivCommands.METER_S_METER] ?: 0) / 255f, MacPalette.Accent)
                Spacer(Modifier.height(15.dp))
                MeterBar("发射功率", (state.meters[CivCommands.METER_POWER] ?: 0) / 255f, MacPalette.Amber)
                Spacer(Modifier.height(15.dp))
                MeterBar("驻波 SWR", (state.meters[CivCommands.METER_SWR] ?: 0) / 255f, if ((state.meters[CivCommands.METER_SWR] ?: 0) > 130) MacPalette.Red else MacPalette.Green)
                Spacer(Modifier.height(15.dp))
                MeterBar("ALC", (state.meters[CivCommands.METER_ALC] ?: 0) / 255f, MacPalette.AccentBlue)
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(MacPalette.Line.copy(alpha = 0.55f)))
                Spacer(Modifier.height(13.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("RX AUDIO", if (state.rxAudioEnabled) MacPalette.Green else MacPalette.Muted, filled = true)
                    Pill("TX ${if (state.txActive) "ACTIVE" else "IDLE"}", if (state.txActive) MacPalette.Red else MacPalette.Muted, filled = true)
                    Pill("TOT ${state.totRemaining.coerceAtLeast(0)}s", if (state.txActive) MacPalette.Red else MacPalette.Muted)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Panel(Modifier.weight(1f)) {
                SectionTitle("电平与音量", "拖动后直接发送 0x14 指令；回读会同步滑块。", trailing = { Pill("REAL TIME", MacPalette.Accent) })
                Spacer(Modifier.height(14.dp))
                LevelSlider("AF 音量", state.levels[CivCommands.LEVEL_AF] ?: 0, ready, MacPalette.Accent) { controller.setLevel(CivCommands.LEVEL_AF, it) }
                LevelSlider("RF 增益", state.levels[CivCommands.LEVEL_RF] ?: 0, ready, MacPalette.AccentBlue) { controller.setLevel(CivCommands.LEVEL_RF, it) }
                LevelSlider("静噪 SQL", state.levels[CivCommands.LEVEL_SQL] ?: 0, ready, MacPalette.Amber) { controller.setLevel(CivCommands.LEVEL_SQL, it) }
                LevelSlider("发射功率", state.levels[CivCommands.LEVEL_RF_POWER] ?: 0, ready, MacPalette.Red) { controller.setLevel(CivCommands.LEVEL_RF_POWER, it) }
            }

            Panel(Modifier.weight(0.86f)) {
                SectionTitle("模式与处理", "常用 DSP / 前端开关，状态来自电台回帧。", trailing = { Pill("0x16", MacPalette.Muted) })
                Spacer(Modifier.height(13.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    modeChoices.forEach { mode ->
                        GhostButton(mode.label, { controller.setMode(mode) }, enabled = ready, active = state.mode == mode, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    functionChoices.forEach { (label, sub) ->
                        GhostButton(label, { controller.toggleFunction(sub) }, enabled = ready, active = state.functions[sub] == true, color = MacPalette.Amber, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "提示：PTT 需要持续按住；松开、窗口失焦或链路掉线都会主动发送 PTT OFF。电台本机 TX Time-out Timer 仍应保持开启。",
                    color = MacPalette.Muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Panel(Modifier.fillMaxWidth(), padding = 16.dp, raised = state.txActive) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("按住发射", color = if (state.txActive) MacPalette.Red else MacPalette.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(9.dp))
                        Pill(if (state.txActive) "正在发射" else "PTT ARMED", if (state.txActive) MacPalette.Red else MacPalette.Green, filled = true)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            state.linkState != LinkState.READY -> "连接就绪后才可发射"
                            state.txActive -> "松开立即停止 · 超时保护剩余 ${state.totRemaining}s"
                            else -> "按住下方发射键；松开发送 PTT OFF · 自动超时 ${controller.transmitTimeoutSeconds}s"
                        },
                        color = MacPalette.Muted,
                        fontSize = 10.sp
                    )
                    state.micWarning?.let { Text(it, color = MacPalette.Amber, fontSize = 9.sp, modifier = Modifier.padding(top = 4.dp)) }
                }
                Box(
                    Modifier
                        .width(360.dp)
                        .height(84.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(
                            Brush.horizontalGradient(
                                if (state.txActive) listOf(Color(0xFFFF3650), Color(0xFFB9162E))
                                else if (ready) listOf(Color(0xFFFF5366), Color(0xFFE13B53))
                                else listOf(MacPalette.Line, MacPalette.Line.copy(alpha = 0.7f))
                            )
                        )
                        .border(1.dp, if (state.txActive) Color.White.copy(alpha = 0.45f) else MacPalette.Red.copy(alpha = 0.55f), RoundedCornerShape(17.dp))
                        .pointerInput(ready, state.txActive) {
                            if (ready) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    controller.setPtt(true)
                                    try {
                                        waitForUpOrCancellation()
                                    } finally {
                                        controller.setPtt(false)
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Icon(Icons.Filled.Mic, contentDescription = null, tint = Color.White.copy(alpha = if (ready) 1f else 0.4f))
                        Spacer(Modifier.height(4.dp))
                        Text("按住发射", color = Color.White.copy(alpha = if (ready) 1f else 0.4f), fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun LevelSlider(label: String, raw: Int, enabled: Boolean, color: Color, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MacPalette.Text2, fontSize = 11.sp, modifier = Modifier.width(74.dp))
        Slider(
            value = raw.coerceIn(0, 255) / 255f,
            onValueChange = onChange,
            enabled = enabled,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = color,
                activeTrackColor = color,
                inactiveTrackColor = MacPalette.Line,
                disabledThumbColor = MacPalette.Dim,
                disabledActiveTrackColor = MacPalette.Line,
                disabledInactiveTrackColor = MacPalette.Line.copy(alpha = 0.5f)
            )
        )
        Text(raw.toString().padStart(3, '0'), color = if (enabled) color else MacPalette.Dim, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(34.dp), textAlign = TextAlign.End)
    }
}

fun formatFrequency(hz: Long): String {
    if (hz <= 0) return "—.———.———"
    val digits = hz.toString().padStart(8, '0')
    val mhz = digits.dropLast(6)
    val khz = digits.takeLast(6).take(3)
    val low = digits.takeLast(3)
    return "$mhz.$khz.$low"
}
