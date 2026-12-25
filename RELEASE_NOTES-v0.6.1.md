# IC705 remote v0.6.1

Android 0.5.1 · macOS 1.1.1 · 登录状态机与会话恢复

## 修复

- 登录后的 Token 流程与 ARCH-ICOM 对齐：只发送一次 `TOKEN_CONFIRM`，60 秒后才续订。
- 解析电台 `0x40` Token 回复；支持 `0xFFFFFFFF` 立即建立传输连接。
- ConnInfo 改为每 1.2 秒探测、最多 5 次，不再只等待一次固定 600ms。
- 正确区分 ConnInfo `busy=0/1`：回复 `busy=0`，把 `busy=1` 当作正常过渡并继续等待 `0x50`。
- 保存 `0xA8` transport ID，并在主动连接请求中回填。

## 持久化会话恢复

- Android 使用独立 SharedPreferences，macOS 使用 Application Support 属性文件保存完整会话检查点。
- App 崩溃、强杀或 UDP 清理包丢失后，下一次连接前自动重发：
  - 2 次 Token 删除
  - 3 次 Control DISCONNECT
  - 2 次 CI-V close + 2 次 CI-V DISCONNECT
  - 2 次 Audio DISCONNECT
- 普通断开与退出仍不会发送软关机命令；顶栏“软关机”保持独立确认流程。

## 安装包

- `IC705_remote-generic-v0.5.1.apk`
- `IC705_remote-bodycam-v0.5.1.apk`
- `IC705-Remote-macOS-arm64-v1.1.1.dmg`

## 验证

- 协议测试覆盖 Token 回复解析、软关机和既有 UDP/CI-V 黄金包。
- 共享传输层对模拟 IC-705 验证新 Token/ConnInfo 状态机。
- 会话恢复测试验证跨实例读取检查点，并能在新连接前通过旧本地端口重放全部清理包。
- Android generic/bodycam 与 macOS 控制器集成测试通过。
