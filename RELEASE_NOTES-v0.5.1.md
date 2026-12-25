# IC705 remote v0.5.1

macOS 1.0.1 热修复 · Android 0.5.0 兼容

## 修复

- 修复 macOS 已连接但频率、模式、滤波器、电平、功能状态与频谱未载入的问题。
- 轮询现在从 READY 状态流独立启动，真实电台释放旧会话或握手超过 20 秒后仍会自动同步。
- READY 后读取电台当前频率、VFO 模式/滤波器、S 表/功率/SWR/ALC、AF/RF/SQL/功率电平和常用功能键。
- 不覆盖电台已有 Scope MODE / SPAN；仅启用 CI-V 数据输出，确认无扫频回帧时才自动打开 Scope。
- 控制台和频谱页新增“刷新电台”按钮。

## 安装包

- `IC705-Remote-macOS-arm64-v1.0.1.dmg`
- Android 安装包继续使用 v0.5.0：`IC705_remote-generic-v0.5.0.apk`、`IC705_remote-bodycam-v0.5.0.apk`

## 验证

- macOS 控制器对模拟 IC-705 的握手、读频、模式/电平/功能同步、手动刷新、475 点频谱与 PTT 集成测试通过。

Icom LAN/UDP 不提供 TLS/DTLS；公网使用 WireGuard、Tailscale 或可信站点 VPN，并保持电台本机 TX Time-out Timer 开启。
