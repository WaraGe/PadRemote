<div align="center">

# PadRemote

[한국어](../README.md) | [English](README.en.md) | 简体中文 | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

把同一 Wi-Fi 下的 Android 设备或 iPhone 当作 Windows PC 的**触控板和媒体遥控器**，并在两者之间互传文本、链接和剪贴板。

**[⬇ 下载 PadRemote-1.0.0.apk](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk)** · [PC 服务器 ZIP](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-pc-server.zip) · [SHA-256](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk.sha256) · [发布页面](https://github.com/WaraGe/PadRemote/releases/latest)

</div>

## 主要功能

| 标签 | 可以做什么 |
|---|---|
| 触控板 | 单指移动光标、点按为左键、双指点按为右键、拖动滚动、张开或捏合缩放 |
| 媒体 · 传输 | 播放/暂停·音量、读写 PC 剪贴板、打开链接、键盘快捷键·文本输入、锁屏·电源控制 |
| 连接 · 设置 | 最多保存 12 台 PC、查看连接延迟与最近状态、调整灵敏度与手势、Wake-on-LAN |

- iPhone 用 Safari 打开 QR/URL 后选择 **分享 → 添加到主屏幕**，即可作为同一个网页应用（PWA）使用。
- 支持主屏幕小部件（媒体 · 连接状态）与设置 JSON 备份（默认不含配对令牌）。

## 支持环境

| 项目 | 内容 |
|---|---|
| PC | Windows · Python 3.9+（无需安装额外包） |
| Android | 8.0（API 28）以上 · targetSdk 35 · v1.0.0（versionCode 54） · `dev.warage.padremote` |
| iPhone | iOS Safari（添加到主屏幕的网页应用） |
| 网络 | 与 PC 相同的 Wi-Fi · PC 服务器默认端口 TCP 8765 |

## 安装与使用

1. **Windows PC** — 解压 `PadRemote-pc-server.zip` 并运行 `start-windows.bat`（或在 PowerShell 中运行 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。控制台会显示 **Pairing URL** 和 **QR 码**，PC 浏览器会打开设置页面（`http://127.0.0.1:8765/setup`）。出现 Windows 防火墙提示时在**专用网络**中允许，并保持控制台窗口开启。
2. **Android** — 安装 `PadRemote-1.0.0.apk` → **连接 · 设置 → PC 连接**：粘贴完整配对 URL，或输入 IP·端口·令牌 → **连接**。
3. **iPhone** — 用 Safari 打开 QR/URL（`http://<PC IP>:8765/?token=...`）→ **分享 → 添加到主屏幕**。

## 变更记录

旧版本可在 [GitHub Releases](https://github.com/WaraGe/PadRemote/releases) 下载，各版本的变更记录也列在该页面。

<details>
<summary><b>权限 · 安全 · 注意事项</b></summary>

- 请仅在**可信的家庭 Wi-Fi**中使用。配对 URL 和 QR 码含有可控制 PC 的令牌，请勿发给他人，也不要用路由器端口转发开放到互联网。
- 显示 QR 与令牌的 `/setup` 页面只能在那台 PC 上打开。
- PC 上打开的 URL 只允许 `http://`·`https://`。重启·关机都会先经过确认窗口。
- Android 权限共 4 个：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。无 root、钩子、前台服务。
- 连接不上时，请确认是否在同一 Wi-Fi，以及防火墙是否在专用网络中允许 Python 和 TCP 8765。

</details>

<details>
<summary><b>备份 · 小部件 · 常见问题</b></summary>

- PC 配置、快捷键、触控板设置可备份为 JSON，在 Android 与网页应用之间迁移。配对令牌默认不包含在备份中。
- 主屏幕小部件：**PadRemote 媒体**（上一个 · 播放/暂停 · 下一个）、**PadRemote 连接状态**（所选一台 PC 的响应时间）。
- 若提示 PC 服务器为旧版本，请到 [发布页面](https://github.com/WaraGe/PadRemote/releases/latest) 下载新的 `PadRemote-pc-server.zip` 替换服务器。
- PC 服务器用于 Windows PC。非 Windows 系统上输入控制会返回 501。

</details>

<details>
<summary><b>开发 · 构建</b></summary>

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0，无需 Gradle)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # -> padremote-unsigned.apk
sh tests/run-tests.sh                              # JVM + Python 测试

# 单独运行 PC 服务器（开发用）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

- PC 服务器：`pc-server/`（仅用 Python 3.9+ 标准库） · iPhone 网页应用（PWA）：`pc-server/web/`
- 发布说明：`docs/releases/` · 详细记录：`CHANGELOG.md`

</details>

## 许可证

GPL-3.0-only · [LICENSE](../LICENSE) · [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)
