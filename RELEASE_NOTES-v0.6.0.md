# IC705 remote v0.6.0

macOS 1.1.0 · Android 0.5.0 兼容

## 新增

- macOS 顶栏新增独立的“电台软关机”按钮和确认框，与普通“断开”和退出应用分离。
- 确认后自动停止 PTT 与麦克风发射音频，连续发送两轮共 6 帧 CI-V `0x18 00`，随后发送 UDP DISCONNECT 释放远程会话，避免后台重连重新占用电台。
- 公共协议层新增 `CivCommands.setPowerState(on)`，线路字节为 `FE FE A4 E0 18 00/01 FD`。
- 普通断开、关闭窗口或应用退出不会发送 `0x18 00`。

## 安装包

- `IC705-Remote-macOS-arm64-v1.1.0.dmg`
- Android 安装包继续使用 v0.5.0：`IC705_remote-generic-v0.5.0.apk`、`IC705_remote-bodycam-v0.5.0.apk`

## 验证

- 协议命令精确字节测试通过。
- 模拟 IC-705 日志确认收到 6 次 `0x18 00` 软关机命令，随后收到 UDP DISCONNECT。
- macOS 控制器集成测试确认软关机完成后状态为已断开并显示软关机提示。

请保持 IC-705 本机 TX Time-out Timer 开启；软关机只应在确认需要关闭电台电源时使用。
