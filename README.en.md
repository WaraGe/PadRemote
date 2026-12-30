<div align="center">

# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

Turn your Android device or iPhone into a trackpad and media remote for a Windows PC on the same Wi-Fi network. Share clipboard text and links. Use trusted networks only and keep the pairing URL and QR code private.

<div align="left">

- Latest version: **v0.1.36** (`versionCode 46`) · package `dev.warage.padremote` · minSdk 28 · targetSdk 35
- Download: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.36.apk`, `PadRemote-0.1.36.apk.sha256`, `PadRemote-pc-server.zip`
- Signer fingerprint (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2` (CN=PadRemote Release, RSA 2048, v3-only)
- What's new in v0.1.36: **average-speed remaining time (`Downloading 45% · 621 KB / 1.0 MB · about 3 s left`; omitted under 1 s, when finished, for chunked responses, over 1 hour and during retries) · [Delete file] confirmation dialog (file name · decimal size · first 12 hex of SHA-256 + warning, one more tap to delete) · record area collapses when both histories hold 3+ records (`Checks N (pass P%) · Downloads N (ok P%)` · [Show records]/[Collapse records], diagnostics buttons kept outside) · unified [Records summary] dialog ([Copy] · [Share] · [Close], selectable body) · per-outcome download counts line (`OK 1 · canceled 1 · failed 1 · SHA-256 mismatch ×1`) and diagnostics `Download counts` line · waiting APK SHA-256 cache (`ShaMatchCache`) and NOFOLLOW verification · success detail signing-key line (`Pending APK signing key · f6f996bc…9d19d2 · matches`) · deep audit (waiting APK SHA match · NOFOLLOW `sha256File` · `resolveApk` link refusal · PWA pairing-URL and connect-form token validation)** · 4 permissions · same v3-only signing key · pure white/black solid backgrounds · real GitHub 302 `Location` passes · 6-digit pairing code — [CHANGELOG.md](CHANGELOG.md)

</div>

## Quick start

### 1) Windows PC
<div align="left">

1. Unzip `PadRemote-pc-server.zip` and run `start-windows.bat` (or `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`).
2. The console prints the **Pairing URL** and a **QR code**, and the PC browser opens the setup page (`/setup`).
3. Keep the window open while using PadRemote. (Python 3.9+ required, no extra packages to install.)

</div>

### 2) iPhone
Open the QR/URL (`http://<PC IP>:8765/?token=...`) in Safari → **Share → Add to Home Screen**.

### 3) Android (OPD2515 etc.)
Install `PadRemote-0.1.36.apk` → **Connect · Settings → PC connection**: paste the whole pairing URL or type IP · port · token → **Connect**.

### 1. Trackpad
<div align="left">

- Large touch canvas: one-finger move, tap = left click, double tap = double click, two-finger drag = scroll, two-finger tap = right click

</div>

<div align="left">

- **Pinch to zoom**: spread or pinch two fingers to send **Ctrl+wheel** zoom on the PC

</div>

### 2. Media · Share
<div align="left">

- **Media controls**: previous / play-pause / next + **4 playback presets**: −5 s (`←`) · play/pause (`Space`) · +5 s (`→`) · mute (`M`) for YouTube / Netflix
- **Volume**: mute / − / + / slider
- **Clipboard · link share**: send text/link to the PC, open URL on the PC, fetch the PC clipboard, recent sent history

</div>

<div align="left">

- **PC power**: lock / screen off / sleep / restart / shut down — restart and shutdown always go through an opaque confirmation dialog

</div>

### 3. Connect · Settings
<div align="left">

- **Saved PC profiles**: keep up to 12 PCs (home, shop, laptop…) and tap a chip to switch label / host / port / token / MAC in one tap; `Save current PC`, delete, automatic migration of the v0.0.2 single-PC settings

</div>

<div align="left">

- **Wake-on-LAN (optional)**: enter the MAC (`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`) and tap **Wake PC (WOL)** — pure-Java UDP magic packet (102 bytes, UDP 9), no new permission

</div>

<div align="left">

- **JSON backup · restore (v0.0.5)**: the PC connection card's `Export backup` / `Import backup` saves and restores saved PC profiles (up to 12), quick URL chips, shortcut chips and trackpad settings (cursor/scroll sensitivity, tap click, natural scroll, haptics) as one JSON file. `Include tokens in backup` is off by default (pairing tokens are never written); importing a token-free backup keeps the existing token for the same PC. Android uses the system file picker (no storage permission), the PWA downloads/selects a file, and the two formats are interchangeable.

</div>

## Security

<div align="left">

- Every `/api/*` call requires the **pairing token** (random once per install, `%APPDATA%\PadRemote\config.json`) in the `X-PadRemote-Token` header, checked with a **constant-time comparison**. Missing or wrong → 401.
- Binds to the LAN by default (`0.0.0.0:8765`). **Use it only on a trusted home Wi‑Fi** and never open it to the internet with router port forwarding.
- The `/setup` page that shows the QR code and token is served to **this computer only** — loopback IPv4 `127.0.0.0/8`, IPv6 `::1`, IPv4-mapped `::ffff:127.0.0.1` (checked with `ipaddress`) plus this PC's own bound/adapter addresses (`AccessPlan.is_same_pc`, v0.1.36).

</div>

<div align="left">

- "Open URL on PC" accepts **`http://` and `https://` only** — `file://`, `cmd://`, `javascript:`, `data:` and every other scheme are rejected by both the app and the server. Backslashes (`http://host\@evil`), invisible Unicode format characters, C1 controls and out-of-range ports are refused too.
- Restart and shutdown are rejected with 400 unless the JSON boolean `"confirm": true` is sent (`"true"` and `1` do not count), and the app/PWA always shows an opaque confirmation dialog first.
- Android permissions are exactly four: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`. No root, no hooks, no foreground service.

</div>

<details>
<summary>Build and tests</summary>

## Components

| Component | Location | What it does |
|---|---|---|
| Windows PC server | `pc-server/` | Python 3.9+ standard library only (zero third-party packages). Real mouse move/click/scroll, keyboard, volume & media keys, clipboard read/write, open URL, screen lock/off/sleep/restart/shutdown through Win32 `ctypes`. Shows the QR code and LAN IP in the console and setup page. One-click `start-windows.bat` / `setup-windows.ps1`. |
| iPhone web app (PWA) | `pc-server/web/` | Served by the PC server itself. `manifest.webmanifest`, Add to Home Screen on iOS, three tabs (Trackpad · Media/Share · Connect/Settings), pure neutral light/dark. |
| Android tablet app | `src/` → `PadRemote-0.1.36.apk` | PadFont/PadCTS v1.2.2+ Liquid Glass frame (3-tab floating dock, 5 launcher icons, in-app updater). |

## PC server API (all require the `X-PadRemote-Token` header)

| Method · path | Body | Description |
|---|---|---|
| `GET /api/status` | – | PC name, version, platform |
| `GET /api/ping` | – | v0.0.6: `serverVersion`, `apiVersion`, `capabilities`, `pong` (an older server answers 405) |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | Relative cursor move (px) |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | Click |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | Button down/up (drag lock) |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | Wheel scroll |
| `POST /api/mouse/zoom` | `{"delta":2}` | Pinch zoom — Ctrl+wheel, 1 notch per step (clamped ±10) |
| `POST /api/key` | `{"action":"ctrl_c"}` or `{"action":"type","text":"..."}` | Whitelisted keys/shortcuts, type text · v0.0.4: `combo:ctrl+shift+t` / `release_modifiers` |
| `POST /api/media` | `{"action":"play_pause"}` | Media key |
| `POST /api/volume` | `{"value":40}` | Volume (stepped keys) |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | Read/write the PC clipboard |
| `POST /api/openurl` | `{"url":"https://..."}` | Open in the PC's default browser (http/https only) |
| `POST /api/power` | `{"action":"lock","confirm":false}` | Lock / screen off / sleep (restart & shutdown need confirm=true) |

## Build from source

<div align="left">

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0, no Gradle)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# Tests (JVM 8,677 checks + Python 404 tests)
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# Run the PC server alone (development; input control answers 501 on non-Windows hosts)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

</div>

</details>

## Credits · License

<div align="left">

- GPL-3.0-only. The UI design system was adapted through PadFont/PadCTS from [wolfdate25/ember](https://github.com/wolfdate25/ember) (GPL-3.0-only) — see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

</div>

[Previous README](https://github.com/WaraGe/PadRemote/blob/c66e30f822858588bdbea8b01ad0d7fad61e75f7/README.en.md)

<details>
<summary>More links</summary>

[CHANGELOG.md](CHANGELOG.md)

</details>

</div>
