<div align="center">

# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

将同一 Wi-Fi 下的安卓设备或 iPhone 变成 Windows 电脑的触控板和媒体遥控器，也可传送剪贴板文字和链接。仅在可信网络使用，请勿分享配对网址或二维码。

<div align="left">

- 最新版本：**v0.1.36**（`versionCode 46`）· 包名 `dev.warage.padremote` · minSdk 28 · targetSdk 35
- 下载：[Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.36.apk`、`PadRemote-0.1.36.apk.sha256`、`PadRemote-pc-server.zip`
- 签名证书指纹（SHA-256）：`f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`（CN=PadRemote Release，RSA 2048，仅 v3）
- v0.1.36 变更：**基于平均速度的剩余时间（`正在下载 45% · 621 KB / 1.0 MB · 剩余约 3 秒`；不足 1 秒、已完成、chunked、超过 1 小时、重试时省略）· [删除文件] 确认窗口（文件名 · 十进制大小 · SHA-256 前 12 位 + 警告，再按一次才删除）· 记录 3 条以上折叠（`检查 N 条(成功率 P%) · 下载 N 条(成功率 P%)` · [展开记录]/[收起记录]，诊断按钮保留在外）· 统一 [记录摘要] 对话框（[复制] · [分享] · [关闭]，正文可选中）· 下载结果计数行（`成功 1 · 取消 1 · 失败 1 · SHA-256 不匹配 ×1`）与诊断 `下载次数` 行 · 待安装 APK SHA-256 缓存（`ShaMatchCache`）与 NOFOLLOW 校验 · 成功详情签名密钥行（`待安装 APK 签名密钥 · f6f996bc…9d19d2 · 一致`）· 深度审计（待安装 APK SHA 对比 · `sha256File` NOFOLLOW · `resolveApk` 拒绝链接 · PWA 配对 URL/连接表单令牌校验）** · 4 个权限 · 原 v3-only 签名密钥 · 纯白/黑纯色背景 · 实际 GitHub 302 `Location` 通过 · 6 位配对码 — [CHANGELOG.md](CHANGELOG.md)

</div>

## 快速开始

### 1) Windows PC
<div align="left">

1. 解压 `PadRemote-pc-server.zip`，运行 `start-windows.bat`（或 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。
2. 控制台显示 **Pairing URL** 和 **二维码**，PC 浏览器打开设置页面（`/setup`）。
3. 使用期间保持窗口开启。（需要 Python 3.9+，无需安装任何额外包。）

</div>

### 2) iPhone
在 Safari 打开二维码/URL（`http://<PC IP>:8765/?token=...`）→ **分享 → 添加到主屏幕**。

### 3) Android（OPD2515 等）
安装 `PadRemote-0.1.36.apk` → **连接 · 设置 → PC 连接**：粘贴整段配对 URL，或输入 IP · 端口 · 令牌 → **连接**。

### 1. 触控板
<div align="left">

- 大尺寸触摸区域：单指移动、轻点=左键、双击=双击、双指拖动=滚动、双指轻点=右键

</div>

<div align="left">

- **双指缩放**：两指张开或捏合即向 PC 发送 **Ctrl+滚轮** 缩放

</div>

### 2. 媒体 · 传输
<div align="left">

- **媒体控制**：上一首 / 播放·暂停 / 下一首 + **4 个播放操作键**：后退 5 秒（`←`）· 播放/暂停（`Space`）· 前进 5 秒（`→`）· M 静音（`M`）（YouTube·Netflix）
- **音量**：静音 / − / + / 滑块
- **剪贴板 · 链接传输**：发送文本/链接到 PC、在 PC 上直接打开 URL、获取 PC 剪贴板、最近发送记录

</div>

<div align="left">

- **PC 电源**：屏幕锁定 / 关闭屏幕 / 睡眠 / 重启 / 关机 — 重启和关机始终先弹出不透明确认对话框

</div>

### 3. 连接 · 设置
<div align="left">

- **已保存的 PC 配置文件**：最多保存 12 台 PC，点按芯片一键切换名称·主机·端口·令牌·MAC；`保存当前 PC`、删除、v0.0.2 单 PC 设置自动迁移

</div>

<div align="left">

- **Wake-on-LAN（可选）**：输入 MAC（`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`）后点按 **唤醒 PC（WOL）** — 纯 Java UDP 魔术包（102 字节，UDP 9），不新增权限

</div>

<div align="left">

- **JSON 备份 · 恢复（v0.0.5）**：在 PC 连接卡片中，`导出备份` / `导入备份` 将已保存的 PC 配置（最多 12 个）、快捷 URL 芯片、快捷键芯片和触控板设置（光标/滚动灵敏度、点按点击、自然滚动、触觉反馈）保存或恢复为一个 JSON 文件。`备份中包含令牌` 默认关闭（不把配对令牌写入文件），不带令牌导入时同一 PC 的现有令牌会保留。Android 使用系统文件选择器（不新增存储权限），PWA 通过文件下载/选择操作，两者格式互通。

</div>

## 安全

<div align="left">

- 所有 `/api/*` 都要求 **配对令牌**（每次安装随机生成一次，保存在 `%APPDATA%\PadRemote\config.json`），通过 `X-PadRemote-Token` 请求头传递并以**常量时间比较**校验。缺失或错误返回 401。
- 默认绑定局域网（`0.0.0.0:8765`）。**仅在可信的家庭 Wi‑Fi 中使用**，切勿通过路由器端口转发暴露到互联网。
- 显示二维码与令牌的 `/setup` 页面**仅本机可访问**（回环 IPv4 `127.0.0.0/8`、IPv6 `::1`、IPv4 映射 `::ffff:127.0.0.1`，以 `ipaddress` 判定，以及本机自身的绑定/网卡地址 `AccessPlan.is_same_pc`）。

</div>

<div align="left">

- “在 PC 上打开 URL”**只允许 `http://` 与 `https://`** — `file://`、`cmd://`、`javascript:`、`data:` 等都会被应用与服务器双方拒绝。反斜杠（`http://host\@evil`）、零宽/双向等不可见 Unicode 格式字符、C1 控制字符和超出范围的端口同样拒绝。
- 重启与关机在 API 层必须带 JSON 布尔值 `"confirm": true`（`"true"`、`1` 均无效），否则返回 400；应用/PWA 始终先显示不透明确认对话框。
- Android 权限恰好四个：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。无 root、无钩子、无前台服务。

</div>

<details>
<summary>构建与测试</summary>

## 组成

| 组件 | 位置 | 说明 |
|---|---|---|
| Windows PC 服务器 | `pc-server/` | 仅 Python 3.9+ 标准库（零第三方依赖）。通过 Win32 `ctypes` 实现真实的鼠标移动/点击/滚动、键盘、音量与媒体键、剪贴板读写、打开 URL、屏幕锁定/关闭/睡眠/重启/关机。在控制台与设置页面显示二维码和局域网 IP。提供 `start-windows.bat` / `setup-windows.ps1` 一键启动。 |
| iPhone 网页应用（PWA） | `pc-server/web/` | 直接由 PC 服务器托管。包含 `manifest.webmanifest`、iOS 添加到主屏幕、三个标签页（触控板 · 媒体/传输 · 连接/设置）、纯中性浅色/深色。 |
| Android 平板应用 | `src/` → `PadRemote-0.1.36.apk` | PadFont/PadCTS v1.2.2+ 液态玻璃框架（三标签浮动坞、5 种应用图标、应用内更新）。 |

## PC 服务器 API（均需 `X-PadRemote-Token` 请求头）

| 方法 · 路径 | 请求体 | 说明 |
|---|---|---|
| `GET /api/status` | – | PC 名称、版本、平台 |
| `GET /api/ping` | – | v0.0.6：`serverVersion`·`apiVersion`·`capabilities`·`pong`（旧版服务器返回 405） |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | 相对移动光标（px） |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | 点击 |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | 按下/松开（拖动锁定） |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | 滚轮滚动 |
| `POST /api/mouse/zoom` | `{"delta":2}` | 双指缩放 — Ctrl+滚轮，每格 1 档（限 ±10） |
| `POST /api/key` | `{"action":"ctrl_c"}` 或 `{"action":"type","text":"..."}` | 白名单按键/快捷键、输入文本 · v0.0.4: `combo:ctrl+shift+t` / `release_modifiers` |
| `POST /api/media` | `{"action":"play_pause"}` | 媒体键 |
| `POST /api/volume` | `{"value":40}` | 音量（按步进按键） |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | 读写 PC 剪贴板 |
| `POST /api/openurl` | `{"url":"https://..."}` | 用 PC 默认浏览器打开（仅 http/https） |
| `POST /api/power` | `{"action":"lock","confirm":false}` | 锁定/关闭屏幕/睡眠（重启、关机需 confirm=true） |

## 从源码构建

<div align="left">

```bash
# Android（JDK 17 + Android SDK 35 build-tools 35.0.0，不使用 Gradle）
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# 测试（JVM 8,677 项检查 + Python 404 个测试）
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# 单独运行 PC 服务器（开发用；非 Windows 主机上输入控制返回 501）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

</div>

</details>

## 致谢 · 许可证

<div align="left">

- GPL-3.0-only。UI 设计系统经由 PadFont/PadCTS 改编自 [wolfdate25/ember](https://github.com/wolfdate25/ember)（GPL-3.0-only）——见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

</div>

[旧版说明](https://github.com/WaraGe/PadRemote/blob/c66e30f822858588bdbea8b01ad0d7fad61e75f7/README.zh-CN.md)

<details>
<summary>更多链接</summary>

[CHANGELOG.md](CHANGELOG.md)

</details>

</div>
