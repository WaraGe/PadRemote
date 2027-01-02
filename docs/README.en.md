<div align="center">

# PadRemote

[한국어](../README.md) | English | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

Use an Android device or iPhone on the same Wi-Fi as a **trackpad and media remote** for a Windows PC, and share text, links and clipboard between them.

**[⬇ Download PadRemote-1.0.0.apk](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk)** · [PC server ZIP](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-pc-server.zip) · [SHA-256](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk.sha256) · [Releases](https://github.com/WaraGe/PadRemote/releases/latest)

</div>

## Features

| Tab | What you can do |
|---|---|
| Trackpad | Move the cursor with one finger, tap for left click, two-finger tap for right click, drag to scroll, spread or pinch to zoom |
| Media · Share | Play/pause and volume, read/write the PC clipboard, open links, keyboard shortcuts and text input, screen lock and power control |
| Connect · Settings | Save up to 12 PCs, check latency and recent status, tune sensitivity and gestures, Wake-on-LAN |

- On iPhone, open the QR/URL in Safari and use **Share → Add to Home Screen** to use the same web app (PWA).
- Home-screen widgets (media · connection status) and JSON settings backup (pairing tokens excluded by default) are included.

## Requirements

| Item | Detail |
|---|---|
| PC | Windows · Python 3.9+ (no extra packages) |
| Android | 8.0 (API 28) or later · targetSdk 35 · v1.0.0 (versionCode 54) · `dev.warage.padremote` |
| iPhone | iOS Safari (web app added to the home screen) |
| Network | Same Wi-Fi as the PC · PC server default port TCP 8765 |

## Install and use

1. **Windows PC** — unzip `PadRemote-pc-server.zip` and run `start-windows.bat` (or `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`). The console prints the **Pairing URL** and a **QR code**, and the PC browser opens the setup page (`http://127.0.0.1:8765/setup`). If Windows Firewall asks, allow it on **Private** networks, and keep the console window open.
2. **Android** — install `PadRemote-1.0.0.apk` → **Connect · Settings → PC connection**: paste the whole pairing URL or type IP · port · token → **Connect**.
3. **iPhone** — open the QR/URL (`http://<PC IP>:8765/?token=...`) in Safari → **Share → Add to Home Screen**.

## Changelog

Earlier versions are on [GitHub Releases](https://github.com/WaraGe/PadRemote/releases), where the changes of every version are listed.

<details>
<summary><b>Permissions · security · notes</b></summary>

- Use it only on a **trusted home Wi-Fi**. The pairing URL and QR code contain a token that can control the PC, so do not share them or forward the port on your router.
- The `/setup` page showing the QR and token opens on that PC only.
- URLs opened on the PC accept `http://` and `https://` only. Restart and shutdown go through a confirmation dialog.
- Android permissions are exactly four: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`. No root, hooks or foreground service.
- If it does not connect, check that both are on the same Wi-Fi and that the firewall allows Python and TCP 8765 on Private networks.

</details>

<details>
<summary><b>Backup · widgets · FAQ</b></summary>

- PC profiles, shortcuts and trackpad settings back up as JSON and move between the Android app and the web app. Pairing tokens are excluded from the backup by default.
- Home-screen widgets: **PadRemote media** (previous · play/pause · next) and **PadRemote connection status** (response time of the selected PC).
- If a notice says the PC server is outdated, download the new `PadRemote-pc-server.zip` from the [Releases page](https://github.com/WaraGe/PadRemote/releases/latest) and replace the server.
- The PC server is for Windows PCs. On non-Windows systems input control answers 501.

</details>

<details>
<summary><b>Development · build</b></summary>

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0, no Gradle)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # -> padremote-unsigned.apk
sh tests/run-tests.sh                              # JVM + Python tests

# PC server only (for development)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

- PC server: `pc-server/` (Python 3.9+ standard library only) · iPhone web app (PWA): `pc-server/web/`
- Release notes: `docs/releases/` · full history: `CHANGELOG.md`

</details>

## License

GPL-3.0-only · [LICENSE](../LICENSE) · [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)
