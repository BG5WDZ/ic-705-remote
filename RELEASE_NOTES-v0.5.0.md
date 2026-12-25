# IC705 remote v0.5.0

Android 0.5.0 · macOS 1.0.0 · 外网增强版

## 新增

- Android 与 macOS 共用纯 JVM 传输核心，支持局域网 Wi-Fi、VPN、4G/5G 与公网目标自动选路。
- Android 新增“允许外网连接”开关：可连接公网 IP、DDNS 域名、VPN 与蜂窝网络；关闭时不走蜂窝。
- macOS 原生 Compose Desktop 版：重新排版的连接驾驶舱、大频率控制台、实时频谱/瀑布与系统设置。
- macOS 支持 CI-V 控制、475 点频谱、12 kHz 接收音频、麦克风上行、按住 PTT、取消/掉线释放和客户端 TOT。

## 安装包

- `IC705_remote-generic-v0.5.0.apk`：通用 Android 手机版，`com.ic705.app.generic`
- `IC705_remote-bodycam-v0.5.0.apk`：DSJ-HECH1A1 执法记录仪版，`com.ic705.app.bodycam`
- `IC705-Remote-macOS-arm64-v1.0.0.dmg`：Apple Silicon macOS 版

## 验证

- Android 协议层、核心音频/硬件/传输、generic/bodycam 全量单元测试通过。
- 共享传输层 16 项测试通过：完整 UDP 握手、心跳保活、PTT 回执、音频回环、登录错误处理与路由策略。
- macOS 控制器对模拟 IC-705 的握手、读频、475 点频谱与 PTT 集成测试通过。

## 安全提示

Icom LAN/UDP 不提供 TLS/DTLS。公网使用强烈建议 WireGuard、Tailscale 或可信站点 VPN；不要裸暴露 UDP 50001–50003。首次发射请使用假负载并开启电台本机 TX Time-out Timer。
