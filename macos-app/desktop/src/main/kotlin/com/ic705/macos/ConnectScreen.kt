package com.ic705.macos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ic705.protocol.transport.LinkState

@Composable
fun ConnectScreen(
    settings: ConnectionSettings,
    onSettingsChange: (ConnectionSettings) -> Unit,
    controller: Ic705Controller
) {
    val state = controller.state
    var revealPassword by remember { mutableStateOf(false) }
    val busy = state.linkState != LinkState.DISCONNECTED && state.linkState != LinkState.FAILED
    val statusColor = when (state.linkState) {
        LinkState.READY -> MacPalette.Green
        LinkState.FAILED -> MacPalette.Red
        LinkState.DISCONNECTED -> MacPalette.Muted
        else -> MacPalette.Accent
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("连接驾驶舱", color = MacPalette.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text("同一套 Icom UDP 传输，支持机内热点、家庭局域网、WireGuard / Tailscale 与公网映射。", color = MacPalette.Muted, fontSize = 12.sp)
            }
            Pill(if (settings.allowExternal) "外网连接已启用" else "仅 Wi-Fi / VPN", if (settings.allowExternal) MacPalette.Accent else MacPalette.Amber, filled = true)
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(Modifier.weight(1.35f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Panel(Modifier.fillMaxWidth(), padding = 22.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(MacPalette.Accent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Wifi, contentDescription = null, tint = MacPalette.Accent, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("IC-705 网络入口", color = MacPalette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("RS-BA1 UDP · 控制 / CI-V / 12 kHz 语音", color = MacPalette.Muted, fontSize = 10.sp)
                        }
                        StatusDot(statusColor, pulsing = busy && state.linkState != LinkState.READY)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            when (state.linkState) {
                                LinkState.DISCONNECTED -> "待机"
                                LinkState.DISCOVERING -> "发现中"
                                LinkState.AUTHENTICATING -> "认证中"
                                LinkState.READY -> "在线"
                                LinkState.RECONNECTING -> "重连中"
                                LinkState.FAILED -> "失败"
                            },
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MacTextField(
                            value = settings.host,
                            onValueChange = { onSettingsChange(settings.copy(host = it)) },
                            label = "电台地址 / VPN IP / 公网域名",
                            placeholder = "192.168.59.1 或 radio.example.com",
                            modifier = Modifier.weight(1f)
                        )
                        MacTextField(
                            value = settings.port.toString(),
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(5)
                                onSettingsChange(settings.copy(port = digits.toIntOrNull() ?: 0))
                            },
                            label = "UDP 端口",
                            modifier = Modifier.width(118.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }

                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("快速定位", color = MacPalette.Muted, fontSize = 10.sp)
                        GhostButton("机内热点", { onSettingsChange(settings.copy(host = "192.168.59.1", port = 50001)) })
                        GhostButton("清空主机", { onSettingsChange(settings.copy(host = "")) })
                        Pill("VPN / 公网：保留当前地址", MacPalette.Muted)
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MacTextField(
                            value = settings.user,
                            onValueChange = { onSettingsChange(settings.copy(user = it)) },
                            label = "Network User1 用户名",
                            placeholder = "在 IC-705 Remote Settings 中设置",
                            modifier = Modifier.weight(1f)
                        )
                        MacTextField(
                            value = settings.password,
                            onValueChange = { onSettingsChange(settings.copy(password = it)) },
                            label = "Network User1 密码",
                            placeholder = "••••••••",
                            password = !revealPassword,
                            modifier = Modifier.weight(1f)
                        )
                        GhostButton(
                            if (revealPassword) "隐藏" else "显示",
                            { revealPassword = !revealPassword },
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                            .background(if (settings.allowExternal) MacPalette.Accent.copy(alpha = 0.07f) else MacPalette.Amber.copy(alpha = 0.07f))
                            .border(1.dp, if (settings.allowExternal) MacPalette.Accent.copy(alpha = 0.24f) else MacPalette.Amber.copy(alpha = 0.24f), RoundedCornerShape(13.dp))
                            .padding(14.dp)
                    ) {
                        SwitchRow(
                            title = "允许外网连接（4G/5G / 公网 / VPN）",
                            description = "开启后，系统可按目标地址选择局域网、VPN 或蜂窝公网。关闭后仍可使用 Wi-Fi 与 WireGuard / Tailscale。",
                            checked = settings.allowExternal,
                            onCheckedChange = { onSettingsChange(settings.copy(allowExternal = it)) }
                        )
                    }

                    if (settings.host.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "目标：${settings.host}:${settings.port.coerceAtLeast(1)} · ${targetHint(settings.host)}",
                            color = MacPalette.Muted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton(
                            text = if (busy) "重新连接" else "连接到 IC-705",
                            onClick = {
                                val normalized = settings.normalized()
                                onSettingsChange(normalized)
                                controller.connect(normalized)
                            },
                            icon = Icons.Filled.PlayArrow,
                            modifier = Modifier.weight(1f),
                            enabled = !busy
                        )
                        if (busy) {
                            GhostButton(
                                text = "断开并释放会话",
                                onClick = controller::disconnect,
                                enabled = true,
                                color = MacPalette.Red,
                                icon = Icons.Filled.StopCircle,
                                modifier = Modifier.weight(0.62f)
                            )
                        }
                    }

                    Spacer(Modifier.height(11.dp))
                    Text(state.status, color = if (state.fatalError != null) MacPalette.Red else MacPalette.Text2, fontSize = 11.sp)
                    state.fatalError?.let { error ->
                        Spacer(Modifier.height(4.dp))
                        Text(error, color = MacPalette.Red, fontSize = 10.sp)
                    }
                }

                Panel(Modifier.fillMaxWidth().weight(1f), padding = 18.dp) {
                    SectionTitle("连接活动", "最近 100 条传输与握手日志，敏感字段不会写入日志。")
                    Spacer(Modifier.height(12.dp))
                    if (state.logs.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("连接后，这里会显示 Discovery、Login、Token、端口协商与链路状态。", color = MacPalette.Dim, fontSize = 11.sp)
                        }
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            state.logs.takeLast(40).forEach { line ->
                                Text(
                                    line,
                                    color = if ("错误" in line || "失败" in line || "WARN" in line) MacPalette.Amber else MacPalette.Text2,
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(Modifier.width(350.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Panel(Modifier.fillMaxWidth(), raised = true) {
                    SectionTitle("自动选路", "macOS 使用系统路由；共享策略与 Android 外网版保持一致。")
                    Spacer(Modifier.height(16.dp))
                    RouteStage("01", "局域网直连", "机内热点或同一 Wi-Fi 子网，优先直达", Icons.Filled.Wifi, MacPalette.Accent, "优先")
                    RouteConnector()
                    RouteStage("02", "VPN 回家庭局域网", "WireGuard / Tailscale / 其他 TUN 路由", Icons.Filled.Shield, MacPalette.AccentBlue, "推荐")
                    RouteConnector()
                    RouteStage(
                        "03",
                        "公网 / 4G / 5G",
                        if (settings.allowExternal) "域名或公网映射地址可由默认网络直连" else "当前开关已关闭，不走蜂窝公网",
                        Icons.Filled.Public,
                        if (settings.allowExternal) MacPalette.Amber else MacPalette.Muted,
                        if (settings.allowExternal) "可用" else "已关闭"
                    )
                }

                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = MacPalette.Amber, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("链路安全", color = MacPalette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                "Icom 的 UDP 协议本身不提供 TLS/DTLS 加密。公网访问请使用 WireGuard、Tailscale、可信站点 VPN，或至少把 UDP 50001–50003 限制在受控隧道内。不要裸暴露家庭网络与无线电台控制端口。",
                                color = MacPalette.Muted,
                                fontSize = 10.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Pill("50001 控制", MacPalette.Accent)
                        Pill("50002 CI-V", MacPalette.AccentBlue)
                        Pill("50003 音频", MacPalette.Green)
                    }
                }

                Panel(Modifier.fillMaxWidth()) {
                    SectionTitle("发射前检查", "首次连接建议先用接收模式确认控制与音频。")
                    Spacer(Modifier.height(10.dp))
                    CheckLine("IC-705 本机 TX Time-out Timer 已开启")
                    CheckLine("假负载或确认天线、功率与 SWR")
                    CheckLine("有人值守，随时可断开连接或停止发射")
                }
            }
        }
    }
}

@Composable
private fun RouteStage(number: String, title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, badge: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(color.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(number, color = color, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(7.dp))
                Text(title, color = MacPalette.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(3.dp))
            Text(detail, color = MacPalette.Muted, fontSize = 9.sp, lineHeight = 13.sp)
        }
        Pill(badge, color)
    }
}

@Composable
private fun RouteConnector() {
    Row(Modifier.fillMaxWidth().height(22.dp)) {
        Box(Modifier.width(44.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(1.dp).height(22.dp).background(MacPalette.Line))
        }
    }
}

@Composable
private fun CheckLine(text: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(MacPalette.Green))
        Spacer(Modifier.width(9.dp))
        Text(text, color = MacPalette.Text2, fontSize = 10.sp)
    }
}

private fun targetHint(host: String): String {
    val h = host.trim().lowercase()
    return when {
        h == "localhost" || h.endsWith(".local") -> "局域网 / mDNS"
        h.startsWith("192.168.") || h.startsWith("10.") || h.startsWith("172.16.") -> "私有地址 · 局域网或 VPN"
        h.startsWith("100.") -> "CGNAT / Tailscale 常见网段"
        else -> "公网地址或域名 · 需可路由到电台"
    }
}
