package com.ic705.macos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    settings: ConnectionSettings,
    onSettingsChange: (ConnectionSettings) -> Unit,
    controller: Ic705Controller
) {
    val state = controller.state
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp)) {
        Text("Mac 端设置", color = MacPalette.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text("设置即时写入 ~/Library/Application Support/IC705 Remote/settings.properties。", color = MacPalette.Muted, fontSize = 12.sp)
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Panel(Modifier.fillMaxWidth()) {
                    SectionTitle("网络与路由", "沿用 Android 外网版的策略说明，同时由 macOS 系统路由表执行。")
                    Spacer(Modifier.height(17.dp))
                    SwitchRow(
                        title = "允许外网 / 蜂窝 / 公网地址",
                        description = "开启后可连接公网域名、公网 IP、4G/5G 或 VPN 网段；关闭后仍可经 Wi-Fi 与 VPN 连接。",
                        checked = settings.allowExternal,
                        onCheckedChange = { onSettingsChange(settings.copy(allowExternal = it)) }
                    )
                    Spacer(Modifier.height(15.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(MacPalette.Line.copy(alpha = 0.5f)))
                    Spacer(Modifier.height(15.dp))
                    val pathText = when {
                        settings.allowExternal -> "自动：局域网 → VPN → 公网 / 4G / 5G"
                        else -> "受限：Wi-Fi → VPN（不经蜂窝直连公网）"
                    }
                    Text(pathText, color = MacPalette.Accent, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }

                Panel(Modifier.fillMaxWidth()) {
                    SectionTitle("接收音频", "12 kHz / 16-bit / mono PCM 输出到当前 macOS 默认音频设备。")
                    Spacer(Modifier.height(17.dp))
                    SwitchRow(
                        title = "播放电台接收音频",
                        description = "关闭后仍保持控制与频谱，不占用输出设备。",
                        checked = settings.rxAudio,
                        onCheckedChange = { onSettingsChange(settings.copy(rxAudio = it)) },
                        accent = MacPalette.Green
                    )
                    state.rxAudioWarning?.let { warning ->
                        Spacer(Modifier.height(12.dp))
                        Text(warning, color = MacPalette.Amber, fontSize = 10.sp)
                    }
                }

                Panel(Modifier.fillMaxWidth()) {
                    SectionTitle("发射超时保护 TOT", "客户端在松开 PTT、链路掉线或达到时限时都会主动发送 PTT OFF。")
                    Spacer(Modifier.height(15.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 20, 30, 45, 60).forEach { seconds ->
                            GhostButton(
                                "${seconds}s",
                                { onSettingsChange(settings.copy(totSeconds = seconds)) },
                                active = settings.totSeconds == seconds,
                                color = MacPalette.Red,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    Text(
                        "当前客户端上限：${settings.totSeconds} 秒。该保护不能替代 IC-705 本机 TX Time-out Timer；断网或系统休眠时，只有电台自己的超时保护可靠。",
                        color = MacPalette.Amber,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            Column(Modifier.width(390.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Panel(Modifier.fillMaxWidth(), raised = true) {
                    SectionTitle("当前会话", "系统状态与最近一次握手结果。")
                    Spacer(Modifier.height(14.dp))
                    InfoRow("链路状态", state.linkState.name)
                    InfoRow("目标端点", state.endpoint.ifBlank { "未连接" })
                    InfoRow("路由范围", if (settings.allowExternal) "LAN / VPN / EXTERNAL" else "LAN / VPN ONLY")
                    InfoRow("接收音频", if (settings.rxAudio) "ON" else "OFF")
                    InfoRow("频谱帧", if (state.scope != null) "${state.scope.pointCount} 点" else "尚未收到")
                }

                Panel(Modifier.fillMaxWidth()) {
                    SectionTitle("公开说明", "关于连接、隐私和项目来源。")
                    Spacer(Modifier.height(10.dp))
                    Text("• 本项目是 BBRSZY/ic-705-remote 的 GPL-3.0 衍生版本。\n• Icom LAN/UDP 协议本身不加密。\n• 密码仅保存在当前用户目录的本地设置文件中，文件权限设为 600。\n• App 不包含遥测或第三方控制服务器。", color = MacPalette.Text2, fontSize = 10.sp, lineHeight = 17.sp)
                }

                Panel(Modifier.fillMaxWidth(), raised = true) {
                    SectionTitle("发射安全", "远程操作必须保持有人值守。")
                    Spacer(Modifier.height(11.dp))
                    Text("PTT 是按住发射：松开鼠标、窗口失焦、链路切换或达到 ${settings.totSeconds}s TOT 都会释放发射。首次测试请使用假负载和最低可用功率。", color = MacPalette.Red, fontSize = 10.sp, lineHeight = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MacPalette.Muted, fontSize = 10.sp, modifier = Modifier.width(88.dp))
        Text(value, color = MacPalette.Text, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
    }
}
