# IC705 remote · Android + macOS 外网增强版

面向 **Icom IC-705** 便携短波/UV 电台的 Android 与 macOS 远程控制客户端。两条产品线共享同一套 Icom RS-BA1 UDP 协议、CI-V 编解码、外网选路与 12 kHz 双向语音传输；Android 端保留 Wi-Fi UDP + 蓝牙 SPP，macOS 端采用重新排版的桌面驾驶舱界面。

## 直接下载安装（v0.6.1）

- **通用 Android 手机版**：[IC705_remote-generic-v0.5.1.apk](releases/IC705_remote-generic-v0.5.1.apk)（`com.ic705.app.generic` · `0.5.1-generic` · Android 7.1+）
- **执法记录仪专用版（DSJ-HECH1A1）**：[IC705_remote-bodycam-v0.5.1.apk](releases/IC705_remote-bodycam-v0.5.1.apk)（`com.ic705.app.bodycam` · `0.5.1-bodycam` · Android 7.1+）
- **macOS Apple Silicon 版**：[IC705-Remote-macOS-arm64-v1.1.1.dmg](releases/IC705-Remote-macOS-arm64-v1.1.1.dmg)（macOS 13+ / Apple Silicon · 原生 Compose Desktop）

> Release 安装包为未公证的开发构建。首次打开 macOS App 如被 Gatekeeper 拦截，请在“系统设置 → 隐私与安全性”中允许本次打开，或自行从源码构建。Android 包使用 Android Debug 签名，适合测试与侧载。

---

## 核心特性

- **双链路接入（Android）**
  - **Wi-Fi UDP（RS-BA1）**：完整实现 Discovery / Login / Token / ConnInfo / Status 握手、CI-V 数据流与 12 kHz PCM 双向语音。
  - **蓝牙 SPP**：低功耗纯控制链路，自动隐藏频谱与 Wi-Fi 语音模块；`bodycam` Root 模式支持蓝牙 HFP SCO 音频联动与 `DATA OFF MOD` 自动切换/恢复。
- **外网增强选路（Android + macOS）**
  - 移植并强化 ARCH-ICOM 的按目标地址选路思路：私有目标优先匹配局域网 Wi-Fi，其次 VPN；公网目标优先系统默认网络，其次 VPN、蜂窝与 Wi-Fi。
  - Android 可在 VPN、Wi-Fi、4G/5G 网络上下文中分别解析域名，并按候选网络逐个 `bindSocket`；macOS 复用同一套判定说明并交由系统路由表。
  - 新增“允许外网连接”开关：开启后允许 4G/5G/公网/DDNS；关闭后仍保留 Wi-Fi 与 WireGuard/Tailscale 等 VPN，但阻止公网流量私走蜂窝。
- **ARCH‑ICOM 对齐的登录与会话恢复（Android + macOS）**
  - Token 确认后不立即续订，60 秒后才开始续期；解析电台 `0x40` Token 回复并按 1.2 秒间隔探测 ConnInfo，最多 5 次。
  - 正确忽略 ConnInfo `busy=1` 的过渡状态并回复 `busy=0` 的连接参数，不再把电台正常处理中误判为失败。
  - 持久化保存控制/CI‑V/音频会话检查点；App 崩溃或强杀后，下一次连接前自动重发 Token 删除、Control/Audio DISCONNECT 与 CI‑V close，释放 IC‑705 的单远程会话。
- **电台操控、仪表与扫描**
  - 实时频率、模式、滤波、中继差频与哑音（CTCSS / DTCS）、功率、静噪、RF/AF、NR/NB/前放/衰减。
  - 实时频谱瀑布、多用表（S 表/功率/SWR/ALC/COMP/Vd/Id）、自动 SWR 扫频。
  - 频率/收藏/信道扫描、自动寻峰、内置信道库与重复参数记忆。
- **半双工语音与发射安全**
  - Android 内置防啸叫半双工引擎、QSO 录音回放、T1–T6 语音槽位；macOS 支持 12 kHz 接收音频和麦克风上行。
  - 松开发射键、窗口失焦/指针取消、链路掉线或客户端 TOT 到期都会主动发送 PTT OFF；实际电台仍应开启本机 TX Time-out Timer。
- **macOS 重新排版**
  - 侧边栏工作区：连接驾驶舱、控制台、频谱瀑布、系统设置。
  - 大频率视窗、实时仪表、四路电平、模式/DSP、按住发射、历史瀑布和完整连接日志。
  - 顶栏提供独立的“软关机”按钮：确认后停止发射/音频，连续发送 CI‑V `0x18 00`，再释放远程会话；普通断开或退出应用不会触发电台关机。

---

## 外网连接说明

本版本不依赖第三方控制服务器，也不会绕过运营商 CGNAT；它解决的是客户端在“局域网 / VPN / 蜂窝 / 公网”并存时选错网卡或错误禁止蜂窝网络的问题。

1. **推荐：WireGuard / Tailscale / 自建 VPN**。先建立 VPN，再在 Android 或 macOS 客户端填写 IC-705 的私有地址（如 `192.168.x.x`、`100.x.x.x`）或 VPN 内域名。私网目标优先匹配局域网 Wi-Fi，其次交给 VPN。
2. **公网映射**：将路由器/防火墙的 UDP `50001`（控制）、`50002`（CI-V）、`50003`（音频）映射到 IC-705，填写公网 IP 或 DDNS 域名，并确认当前网络允许 UDP 入站。
3. **开关语义**：“允许外网连接”开启时，Android 可经 4G/5G 或 Wi-Fi 连接公网目标；关闭时不走蜂窝，但仍允许 Wi-Fi 与 VPN。
4. **安全边界**：Icom LAN/UDP 本身没有 TLS/DTLS。裸公网映射会暴露电台控制与语音端口；长期使用应走 WireGuard/Tailscale，至少应通过防火墙限制来源与端口。
5. IC-705 一次只接受一个远程会话。异常掉线后，客户端会退避重试并清理旧会话。

---

## Android 双风味（Product Flavors）

项目通过 `edition` 维度提供两个可并存安装的版本：

| 维度 | `bodycam`（DSJ-HECH1A1 执法仪版） | `generic`（通用 Android 手机版） |
| --- | --- | --- |
| 包名 | `com.ic705.app.bodycam` | `com.ic705.app.generic` |
| 硬件键 | 锁定 `KEYCODE_PTT(286)`，厂商广播与 Root 底层事件 | 触屏按住/锁定 PTT、音量键/线控/蓝牙外接 PTT |
| 渲染与布局 | 关闭硬件加速，适配 640×960 小屏 | 硬件加速、全面屏安全边距 |
| 专属能力 | FM2018 麦克风、Root 三色灯/震动、CPU 限频、蓝牙 HFP | 通用音频路由、外接 PTT 预设 |

### 环境要求

- **JDK**：JDK 17（Temurin/Corretto 均可）
- **Gradle**：9.8.0（仓库已带 Wrapper，无需单独安装）
- **Android 工具链**：AGP `9.4.1` / Kotlin `2.4.20` / `compileSdk = 37` / `minSdk = 25`
- **Android SDK**：在 `android-app/local.properties` 写入 `sdk.dir=...`，或设置 `ANDROID_HOME`
- **macOS**：Apple Silicon、macOS 13+、JDK 17；打包 DMG 需 `jpackage`（Temurin 17 自带）

### Android 构建与测试

```bash
cd android-app

# 协议、音频、硬件、传输、双风味全部单元测试
./gradlew :core-protocol:test :core-audio:testDebugUnitTest :core-hardware:testDebugUnitTest \
  :core-transport:testDebugUnitTest :app-ui:testBodycamDebugUnitTest :app-ui:testGenericDebugUnitTest

# 构建通用手机版与执法记录仪版
./gradlew :app-ui:assembleGenericDebug :app-ui:assembleBodycamDebug
```

APK 产物位于 `android-app/app-ui/build/outputs/apk/{generic,bodycam}/debug/`。

### macOS 构建与测试

```bash
cd macos-app
./gradlew :transport-core:test
./gradlew :desktop:createDistributable   # 生成 IC705 Remote.app
./gradlew :desktop:packageDmg            # 生成 DMG
```

产物位于 `macos-app/desktop/build/compose/binaries/main/`。

### 模拟电台端到端联调

```bash
python3 tools/mock_ic705/ic705_mock.py --host 127.0.0.1 --port 51800 --civ-port 51801 --audio-port 51802 --exit-after 180

# 另开一个终端：共享传输层（握手、心跳、PTT、音频回环）
./macos-app/gradlew -p macos-app :transport-core:test -Dmock.port=51800

# macOS 控制器（握手、读频、475 点频谱、PTT）
./macos-app/gradlew -p macos-app :desktop:test -Dmock.port=51800
```

---

## 架构概览

```text
android-app/
├── core-protocol/   # 纯 Kotlin JVM：Icom UDP 帧、CI-V、频谱、扫描、SWR 引擎
├── core-transport/  # Android Library：Android 多网络 Socket 绑定、蓝牙 SPP
├── core-audio/      # Android Library：12 kHz 半双工音频、录音/回放、本地音源
├── core-hardware/   # Android Library：实体 PTT 分发与去重、厂商广播
└── app-ui/          # Android App：XML 主界面、设置、频谱/仪表、双风味

shared/
└── transport-core/  # Android/macOS 共用：WifiUdpTransport、重传/保活、局域网/VPN/4G/公网选路

macos-app/
└── desktop/         # Compose Desktop：连接驾驶舱、控制台、频谱瀑布、设置与 12 kHz 音频桥

tools/
├── mock_ic705/          # 虚拟 IC-705 UDP 电台与自测
├── probe_real_radio.py  # 真机握手与读频探针
└── dsj_probe/           # DSJ-HECH1A1 设备探测
```

---

## 真机联调

### IC-705 Wi-Fi UDP

1. 在 IC-705 开启 WLAN（连接局域网路由器，或使用机内 AP；默认网关 `192.168.59.1`）。
2. 在电台 `SET > WLAN Set > Remote Settings > Network User1` 设置用户名和密码。
3. 在 App 中填写地址、控制端口（默认 `50001`）、用户名和密码。

诊断脚本：

```bash
python3 -X utf8 tools/probe_real_radio.py \
  --host 192.168.59.1 --port 50001 --user ic705 --password '<YOUR_PASSWORD>'
```

真机只读集成测试可通过 `-Dreal.host=... -Dreal.port=... -Dreal.user=... -Dreal.password=...` 注入；不要将真实密码写入仓库。

### 蓝牙 SPP

1. 在 Android 系统蓝牙设置中与 IC-705 配对。
2. 在 App“连接设置”页选择已配对设备。

### DSJ-HECH1A1

详见 [docs/dsj_hech1a1_device.md](docs/dsj_hech1a1_device.md) 与 [docs/DSJ_HECH1A1_ROOT_AND_ENV_GUIDE.md](docs/DSJ_HECH1A1_ROOT_AND_ENV_GUIDE.md)。

---

## 参考资料与致谢

- **Icom UDP 协议上游参考**：Jouni OH3CUF 的 `icom-udp-example`（MIT，用于对照验证握手、保活与重传）。
- **Icom 官方文档**：Icom Inc. *IC-705 CI-V Reference Manual*。
- **外网选路参考**：ARCH-ICOM / ARCH-ICOM-Android 的多网络候选、私有地址判定与 VPN/蜂窝路由思路（GPL-3.0）。
- **上游项目**：`BBRSZY/ic-705-remote`（GPL-3.0）。

---

## 开源协议

本项目基于 **GNU General Public License v3.0 (GPL-3.0)** 开源，详见 [LICENSE](LICENSE)。

## 业余无线电合法合规与安全免责声明

1. **合法合规发射**：控制电台发射前，操作者必须持有当地无线电管理机构颁发的有效业余无线电台执照，并遵守频率、功率、呼号和射频暴露规定。
2. **假负载与天线安全**：首次联调 PTT、音频增益或 SWR 扫频前，应接入合规的 50 Ω 假负载或确认天线驻波比正常。
3. **免责条款**：本软件按“现状（AS IS）”提供，不附带任何明示或默示担保。因网络延迟、链路中断、软件缺陷、硬件异常或操作不当导致的电台持续发射、设备损坏、干扰、数据损坏或其他损失，作者及贡献者不承担任何责任。
