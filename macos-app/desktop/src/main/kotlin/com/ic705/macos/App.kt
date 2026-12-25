package com.ic705.macos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ic705.protocol.transport.LinkState

enum class MacScreen(val label: String, val icon: ImageVector, val eyebrow: String) {
    Connect("连接电台", Icons.Filled.Wifi, "CONNECTION COCKPIT"),
    Control("控制台", Icons.Filled.Tune, "RADIO CONTROL"),
    Spectrum("频谱瀑布", Icons.Filled.Timeline, "SCOPE & WATERFALL"),
    Settings("系统设置", Icons.Filled.Settings, "PREFERENCES")
}

@Composable
fun App(controller: Ic705Controller, store: AppSettingsStore) {
    var settings by remember { mutableStateOf(store.load()) }
    var screen by remember { mutableStateOf(MacScreen.Connect) }
    val state = controller.state

    fun updateSettings(next: ConnectionSettings) {
        settings = next
        store.save(next)
        controller.applyPreferences(next)
    }

    DisposableEffect(Unit) {
        onDispose { controller.close() }
    }

    Row(Modifier.fillMaxSize().background(MacPalette.Background)) {
        Sidebar(screen, onSelect = { screen = it }, state = state, settings = settings)

        Column(Modifier.weight(1f).fillMaxHeight()) {
            TopBar(
                screen = screen,
                state = state,
                settings = settings,
                onDisconnect = controller::disconnect,
                onPowerOff = controller::powerOff
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF0C2632), MacPalette.Background, MacPalette.Background),
                            radius = 980f
                        )
                    )
            ) {
                when (screen) {
                    MacScreen.Connect -> ConnectScreen(settings, ::updateSettings, controller)
                    MacScreen.Control -> ControlScreen(controller)
                    MacScreen.Spectrum -> SpectrumScreen(controller)
                    MacScreen.Settings -> SettingsScreen(settings, ::updateSettings, controller)
                }
            }
        }
    }
}

@Composable
private fun Sidebar(
    screen: MacScreen,
    onSelect: (MacScreen) -> Unit,
    state: RadioState,
    settings: ConnectionSettings
) {
    val linkColor = when (state.linkState) {
        LinkState.READY -> MacPalette.Green
        LinkState.FAILED -> MacPalette.Red
        LinkState.DISCONNECTED -> MacPalette.Muted
        else -> MacPalette.Accent
    }
    Column(
        Modifier.width(218.dp).fillMaxHeight().background(MacPalette.Sidebar)
            .border(width = 0.5.dp, color = MacPalette.Line.copy(alpha = 0.55f))
            .padding(horizontal = 14.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(MacPalette.Accent, MacPalette.AccentBlue))),
                contentAlignment = Alignment.Center
            ) {
                Text("705", color = Color(0xFF041216), fontSize = 15.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("IC-705", color = MacPalette.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("REMOTE · macOS", color = MacPalette.Accent, fontSize = 8.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.2.sp)
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("工作区", color = MacPalette.Dim, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.padding(horizontal = 8.dp))
        Spacer(Modifier.height(9.dp))
        MacScreen.entries.forEach { item ->
            val selected = item == screen
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (selected) MacPalette.Accent.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelect(item) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(3.dp).height(20.dp).clip(RoundedCornerShape(2.dp)).background(if (selected) MacPalette.Accent else Color.Transparent))
                Spacer(Modifier.width(10.dp))
                Icon(item.icon, contentDescription = null, tint = if (selected) MacPalette.Accent else MacPalette.Muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(item.label, color = if (selected) MacPalette.Text else MacPalette.Text2, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }

        Spacer(Modifier.weight(1f))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(MacPalette.Panel)
                .border(1.dp, MacPalette.Line.copy(alpha = 0.65f), RoundedCornerShape(15.dp)).padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(linkColor, pulsing = state.linkState == LinkState.DISCOVERING || state.linkState == LinkState.AUTHENTICATING || state.linkState == LinkState.RECONNECTING)
                Spacer(Modifier.width(7.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (state.linkState) {
                            LinkState.READY -> "电台在线"
                            LinkState.DISCONNECTED -> "电台待机"
                            LinkState.FAILED -> "连接失败"
                            else -> "连接进行中"
                        },
                        color = MacPalette.Text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(state.endpoint.ifBlank { "尚未选择目标" }, color = MacPalette.Muted, fontSize = 8.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(MacPalette.Line.copy(alpha = 0.55f)))
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(if (settings.allowExternal) "WAN OK" else "LAN/VPN", if (settings.allowExternal) MacPalette.Accent else MacPalette.Amber)
                Pill(if (settings.rxAudio) "AUDIO" else "MUTE", if (settings.rxAudio) MacPalette.Green else MacPalette.Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("GPL-3.0 · 1.1.0 · 外网增强版", color = MacPalette.Dim, fontSize = 8.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun TopBar(
    screen: MacScreen,
    state: RadioState,
    settings: ConnectionSettings,
    onDisconnect: () -> Unit,
    onPowerOff: () -> Unit
) {
    var powerOffAsk by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(66.dp).background(MacPalette.Background2.copy(alpha = 0.88f))
            .border(width = 0.5.dp, color = MacPalette.Line.copy(alpha = 0.5f)).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(screen.eyebrow, color = MacPalette.Accent, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(2.dp))
            Text(screen.label, color = MacPalette.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        if (state.txActive) {
            Pill("TX ACTIVE · ${state.totRemaining}s", MacPalette.Red, filled = true)
            Spacer(Modifier.width(8.dp))
        }
        Pill(if (settings.allowExternal) "WAN / VPN ALLOWED" else "LAN / VPN ONLY", if (settings.allowExternal) MacPalette.Accent else MacPalette.Amber, filled = true)
        Spacer(Modifier.width(8.dp))
        Pill(settings.host.ifBlank { "no target" }, MacPalette.Muted)
        if (state.poweringOff) {
            Spacer(Modifier.width(8.dp))
            Pill("RADIO POWERING OFF", MacPalette.Red, filled = true)
        }
        if (state.linkState == LinkState.READY && !state.poweringOff) {
            Spacer(Modifier.width(8.dp))
            GhostButton(
                "软关机",
                { powerOffAsk = true },
                color = MacPalette.Red,
                icon = Icons.Filled.PowerSettingsNew
            )
        }
        if (state.linkState != LinkState.DISCONNECTED) {
            Spacer(Modifier.width(9.dp))
            GhostButton("断开", onDisconnect, color = MacPalette.Red)
        }
    }
    if (powerOffAsk) {
        AlertDialog(
            onDismissRequest = { powerOffAsk = false },
            title = { Text("电台软关机", color = MacPalette.Text, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "确定要让当前 IC-705 软关机吗？客户端会先停止发射与音频，连续发送 CI-V 0x18 00 关机指令，再断开并释放远程会话。下次使用前需要重新打开电台电源。",
                    color = MacPalette.Text2,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    powerOffAsk = false
                    onPowerOff()
                }) {
                    Text("关机", color = MacPalette.Red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { powerOffAsk = false }) {
                    Text("取消", color = MacPalette.Muted)
                }
            },
            containerColor = MacPalette.PanelRaised
        )
    }
}
