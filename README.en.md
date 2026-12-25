# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

**A PC trackpad, remote control, clipboard/link share and Wake-on-LAN suite over one Wi‑Fi network** — a Windows PC companion server (Python standard library only), an iPhone web app (PWA) served straight from the PC, and an Android tablet app on the same Liquid Glass frame as PadFont and PadCTS.

- Latest version: **v0.1.0** (`versionCode 10`) · package `dev.warage.padremote` · minSdk 28 · targetSdk 35
- Download: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.0.apk`, `PadRemote-0.1.0.apk.sha256`, `PadRemote-pc-server.zip`
- Signer fingerprint (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2` (CN=PadRemote Release, RSA 2048, v3-only)
- What's new in v0.1.0: an `App info` card at the bottom of Connect · Settings (app version v0.1.0, the four requested permissions as wrapping chips, minimum compatible PC server v0.0.6+ and a saved-PC badge), backup export results that show how many PC profiles / chips were saved, and a final regression audit (`readHtmlTag` skips HTML comments / DOCTYPE / processing instructions, protects `>` inside quoted attributes, linearizes adversarial scans, never returns a budget-cut tag fragment, ASCII-only 4-hex `\u` escapes, `RemoteBackup` / PWA `app.js` guards, PC server boundaries re-checked) — [CHANGELOG.md](CHANGELOG.md)
- License: GPL-3.0-only

## Components

| Component | Location | What it does |
|---|---|---|
| Windows PC server | `pc-server/` | Python 3.9+ standard library only (zero third-party packages). Real mouse move/click/scroll, keyboard, volume & media keys, clipboard read/write, open URL, screen lock/off/sleep/restart/shutdown through Win32 `ctypes`. Shows the QR code and LAN IP in the console and setup page. One-click `start-windows.bat` / `setup-windows.ps1`. |
| iPhone web app (PWA) | `pc-server/web/` | Served by the PC server itself. `manifest.webmanifest`, Add to Home Screen on iOS, three tabs (Trackpad · Media/Share · Connect/Settings), pure neutral light/dark. |
| Android tablet app | `src/` → `PadRemote-0.1.0.apk` | PadFont/PadCTS v1.2.2+ Liquid Glass frame (3-tab floating dock, 5 launcher icons, in-app updater). |

## Features (three tabs, cleanly separated sections)

### 1. Trackpad
- Large touch canvas: one-finger move, tap = left click, double tap = double click, two-finger drag = scroll, two-finger tap = right click
- Dedicated button bar: **Left click / Scroll (mode) / Right click**
- **Drag lock** (holds the left button), connection status badge, collapsible **sensitivity** panel
- **Pinch to zoom**: spread or pinch two fingers to send **Ctrl+wheel** zoom on the PC
- **Latency (RTT) badge · auto-reconnect**: the status pill shows the round-trip time in ms, and the app reconnects by itself every few seconds after a Wi‑Fi drop

### 2. Media · Share
- **Media controls**: previous / play-pause / next + **4 playback presets**: −5 s (`←`) · play/pause (`Space`) · +5 s (`→`) · mute (`M`) for YouTube / Netflix
- **Volume**: mute / − / + / slider
- **Clipboard · link share**: send text/link to the PC, open URL on the PC, fetch the PC clipboard, recent sent history
- **Quick URL chips (v0.0.4)**: save up to 8 http(s) addresses and open them in the PC browser with one tap (same URL whitelist and server validation)
- **Keyboard · shortcuts**: send typed text, Enter / Esc / Backspace / Tab / Win / Alt+Tab / Ctrl+C / Ctrl+V / Ctrl+A / Ctrl+Z / arrow keys / **Desktop · F11 fullscreen · Ctrl+W close tab · Ctrl+Shift+T reopen tab · Alt+F4 close window**
- **Modifier lock · shortcut chips (v0.0.4)**: arm Ctrl / Shift / Alt / Win, then press a key (A–Z · 0–9 · arrows · Tab…) to send it as one combo request (Ctrl+A, Shift+Tab…). The lock clears after one key and `Release` sweeps stuck modifiers up on the PC; long-press any key to pin it as a shortcut chip
- **PC power**: lock / screen off / sleep / restart / shut down — restart and shutdown always go through an opaque confirmation dialog

### 3. Connect · Settings
- **Saved PC profiles**: keep up to 12 PCs (home, shop, laptop…) and tap a chip to switch label / host / port / token / MAC in one tap; `Save current PC`, delete, automatic migration of the v0.0.2 single-PC settings
- **PC connection**: IP · port · token (paste the whole pairing URL if you like), connect / disconnect / test connection, copy the PC server command
- **Wake-on-LAN (optional)**: enter the MAC (`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`) and tap **Wake PC (WOL)** — pure-Java UDP magic packet (102 bytes, UDP 9), no new permission
- **Wake-on-LAN guidance (v0.0.4)**: sends the magic packet 3× per target and shows a cause-specific hint (not on Wi‑Fi / socket failed / packet sent — check BIOS WOL, wired LAN, Fast Startup)
- **JSON backup · restore (v0.0.5)**: the PC connection card's `Export backup` / `Import backup` saves and restores saved PC profiles (up to 12), quick URL chips, shortcut chips and trackpad settings (cursor/scroll sensitivity, tap click, natural scroll, haptics) as one JSON file. `Include tokens in backup` is off by default (pairing tokens are never written); importing a token-free backup keeps the existing token for the same PC. Android uses the system file picker (no storage permission), the PWA downloads/selects a file, and the two formats are interchangeable.
- **Restore summary · PC server compatibility notice (v0.0.6)**: after importing a backup the card shows how many PC profiles, URL chips and shortcut chips were added / updated / skipped with skip reasons (invalid, duplicate, limit reached). On connect the app reads the version and capability flags from `GET /api/ping` and warns when the PC server is older than v0.0.6.
- **Profile edit · duplicate · server version/RTT (v0.0.7)**: `Edit` on the active profile changes its name, IP and port in one dialog (a host:port already used by another profile is refused), and `Duplicate` creates a copy with a new name so it can be saved for another PC. The profile status caption also shows the PC server version and round-trip time from `GET /api/ping` (e.g. "• Home PC — just now connected · v0.0.7 · 12 ms").
- **Connection diagnostics copy · saved-PC summary (v0.0.8)**: `Copy connection diagnostics` copies the app version, PC address:port, connection state, PC server version and compatibility verdict (min v0.0.6), status / ping RTT (ms) and last success / last failure times in one block — **the pairing token is not even a parameter of the builder, so it can never be included**. Above the saved-PC chips a one-line summary shows "Saved: 3 · latest connection: Home PC (just now)".
- **PWA connection diagnostics copy · backup meta (v0.0.9)**: the PWA (`web/` in the PC server zip) now has the same `연결 진단 복사` button on the Connect · Settings → PC connection card: it copies the 8-line diagnostics block (app version v0.0.9 (PWA), PC label/address:port, state, PC server version and compatibility, status RTT, last success / last attempt). The builder takes plain values only — the token is not even a parameter — and strips control characters / line breaks from labels and error tags so they cannot forge lines. Android `RemoteBackup` and the PWA backup JSON now write `schema: "PadRemote.backup.v1"` and `exportedAt` (ms); v1 backups without `schema` still import, and any other `schema` value is refused.
- **App info card · backup export counts (v0.1.0)**: the bottom of Connect · Settings now has an `App info` card showing the app version (v0.1.0), the four requested permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) as wrapping chips, the minimum compatible PC server (v0.0.6+) and a saved-PC count badge (`Saved PCs N/12`). Exporting a backup JSON now shows the PC profiles and chips actually written in both the toast and the result notice (e.g. "Saved 2 PC profiles and 3 chips."); the PWA export toast shows the same counts.
- **Trackpad behaviour**: cursor & scroll sensitivity (20–300%), tap click, natural scroll, haptic feedback
- **Display · theme**: auto / light / dark
- **Liquid Glass**: two separate 0–100% sliders for the bottom dock (`dock_glass_pct`) and cards (`card_glass_pct`), 100% is truly clear, **every dialog stays opaque (`DIALOG_PERCENT=0`)**
- **Language**: 한국어 · English · 简体中文 · 日本語 · Русский · ไทย + follow device language
- **Five app icons**: Classic remote (default) / Mono dark / Minimal white / Cursor point / Media control — launcher icon and in-app logo switch together
- **App update**: checks GitHub `WaraGe/PadRemote`, launch popup ON/OFF, SHA-256 verification, 403→302 fallback

## Quick start

### 1) Windows PC
1. Unzip `PadRemote-pc-server.zip` and run `start-windows.bat` (or `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`).
2. The console prints the **Pairing URL** and a **QR code**, and the PC browser opens the setup page (`/setup`).
3. Keep the window open while using PadRemote. (Python 3.9+ required, no extra packages to install.)

### 2) iPhone
Open the QR/URL (`http://<PC IP>:8765/?token=...`) in Safari → **Share → Add to Home Screen**.

### 3) Android (OPD2515 etc.)
Install `PadRemote-0.1.0.apk` → **Connect · Settings → PC connection**: paste the whole pairing URL or type IP · port · token → **Connect**.

## Security

- Every `/api/*` call requires the **pairing token** (random once per install, `%APPDATA%\PadRemote\config.json`) in the `X-PadRemote-Token` header, checked with a **constant-time comparison**. Missing or wrong → 401.
- Binds to the LAN by default (`0.0.0.0:8765`). **Use it only on a trusted home Wi‑Fi** and never open it to the internet with router port forwarding.
- The `/setup` page that shows the QR code and token is served to **this computer only (loopback)** — IPv4 `127.0.0.0/8`, IPv6 `::1`, IPv4-mapped `::ffff:127.0.0.1`, checked with `ipaddress`.
- **CSRF / Origin / DNS-rebinding guard**: `/api/*` refuses a foreign `Origin` (403 `forbidden_origin`), `Sec-Fetch-Site: cross-site` and a public-domain `Host` (403 `forbidden_host`); `Access-Control-Allow-Origin` is never sent and `OPTIONS` is 405.
- **Auth brute-force guard (v0.0.4)**: 10 wrong tokens in 60 s lock that device out for 30 s (doubling up to 5 min) with HTTP 429 `too_many_attempts` + `Retry-After`; a good token clears it. Chunked bodies (`Transfer-Encoding`) are refused with 400 and the connection closed, and idle keep-alive sockets time out after 30 s.
- **Security re-audit (v0.0.5)**: client addresses are normalised as IPv6 (`::ffff:127.0.0.1`, `::ffff:7f00:1`, `0:0:0:0:0:0:0:1` → one key) so switching address family cannot double the attempt budget; the throttle table is capped by distinct clients and keeps its lockout escalation level when full. Duplicate/non-numeric `Content-Length` (sign, underscore, non-ASCII digits) is 400; `/api/openurl` rejects encoded / double-encoded control characters and backslashes (`%0a`, `%250a`, `%5c`), percent-encoded hosts and non-ASCII ports, and non-string clipboard text is 400 `bad_text`. Win32 `release_modifiers` still tries all four modifiers (one retry each) when a key-up fails, and `SendInput` failures report the Win32 error code.
- **Compatibility & framing audit (v0.0.6)**: `GET /api/ping` (token required) returns `serverVersion`, `apiVersion` and `capabilities`, and `/api/status` carries the same fields. `HEAD` responses carry headers only (never a body), and a 31+ digit (including 4,300+ digit) `Content-Length` is refused immediately with 413 `payload_too_large`. UTF-8 bodies with a charset-less `Content-Type` (and a leading UTF-8 BOM) are accepted, Win32 input sequences (combo, `release_modifiers`, click, typing, volume) are serialized across threads, and `AuthThrottle` keeps the attempt limit under concurrent requests and prunes expired failures before evicting a live lockout. The console banner no longer crashes on a non-UTF-8 console.
- **Final audit (v0.0.7)**: `AuthThrottle` keeps counting elapsed time from a high-water mark when the clock steps backwards (NTP correction), so old failures do not linger and a lockout is not extended; failures and lockouts expire normally after a long time. `--port` / `PADREMOTE_PORT` accept ASCII digits only (`８０`, `8_765`, `+80` are refused instead of binding another port), and error lines never crash a cp1252/ASCII stderr. Win32 `_input_lock` stays the only (re-entrant) lock and is now taken per SendInput batch / per volume tap instead of for a whole long text. The Android JSON parsers cap nesting at 64 levels (deeper input is ignored, no StackOverflowError), `readHtmlTag` returns the same tag as the whole-body scan for every 1..N byte cut and overlapping prefix in linear time, and a maximal backup (43,463 bytes) roundtrips intact under the 256 KiB cap.
- **Final regression audit (v0.0.8)**: a 200 HTML release page now reads `<link rel="canonical">` → `og:url` → `twitter:url` first, so another release link in the body cannot mislead the updater (same result across 1-byte cuts, case, single quotes, entities and `&amp;`). `.sha256` accepts only real sha256sum / BSD / `sha256:` lines and refuses 64-hex runs buried in URLs, JSON or words. A damaged or outdated pending APK is detected by `apkFileIntact`/`pendingState` and removed, and `cleanupStaleApks` drops old APKs, `.part` leftovers and orphan `.idsig` files. Backups refuse 64- and 100,000-level nesting safely, export unpaired surrogates as `\uXXXX` so the UTF-8 roundtrip is byte-identical, and enforce the 256 KiB cap in UTF-8 bytes instead of chars. When system dark/light mode flips, an open dialog's background, text, fields and buttons are restyled in place, and unsaved connection-field edits survive a recreate. `onDestroy` releases in-flight update callbacks so the activity is not leaked.
- **Final audit (v0.0.9)**: Android and PWA backups read only the document's top-level members, so a nested document such as `{"meta":{"app":"OtherApp","profiles":[…]}}` is never misread as a backup (nested profiles/chips/settings are not imported), and nesting deeper than 64 (65, 100,000) is refused safely (the PWA scans the raw text before `JSON.parse`, skipping strings and escapes). Unpaired surrogates are written as `\uXXXX` (Android) / escaped by `JSON.stringify` (PWA), so the UTF-8 roundtrip is byte-identical. The `AppUpdater` JSON parser accepts exactly four hex digits after `\u` (refusing `\u+123`), and `cleanupStaleApks` limits `.part`/`.idsig` cleanup to `PadRemote-` files so another app's files are untouched. Win32 `volume` serializes whole calls (`_volume_lock`, order `_volume_lock` → `_input_lock`) so concurrent opposite targets (90↔10) cannot interleave taps, and a mid-way `SendInput` failure only counts the taps actually sent. `ConnectionDiagnostics` was re-verified by reflection, static and six-language dynamic tests to carry no token parameter, auth header or token text; `GET /api/ping`, HEAD without body, the `AuthThrottle` high-water clock, `parse_port_arg`, the cp1252 console, `_input_lock`, `readHtmlTag` canonical priority, `parseSha256File` and prerelease/draft rejection are pinned again by regression tests.
- **Final audit (v0.1.0)**: the 200 release HTML scan no longer treats HTML comments (`<!-- … -->`), `<!DOCTYPE>` or processing instructions (`<?…?>`) as elements, so a commented-out canonical link or a DOCTYPE release URL cannot win; a `>` inside a quoted attribute no longer ends the element early. It stays linear on 400k attribute bodies, an unterminated `</head` and 20,000 comments, and when the 2 MB scan budget cuts a tag in the middle it returns no fragment but ends with "response too large" (a complete tag inside the budget still wins). `\u` escapes accept exactly four ASCII hex digits (full-width / Arabic-Indic digits refused), `parseSha256File` keeps its strict line formats and `cleanupStaleApks` only removes `PadRemote-`-prefixed APK / `.part` / `.idsig` files. Backup guards (schema / exportedAt, top-level members only, depth 64 rejection, lone-surrogate UTF-8), the `ConnectionDiagnostics` token exclusion and the PC server boundaries (`_volume_lock`, `_input_lock`, `GET /api/ping`, HEAD without body, `AuthThrottle` high-water clock, `parse_port_arg`, cp1252 console) are pinned again by regression tests.
- "Open URL on PC" accepts **`http://` and `https://` only** — `file://`, `cmd://`, `javascript:`, `data:` and every other scheme are rejected by both the app and the server. Backslashes (`http://host\@evil`), invisible Unicode format characters, C1 controls and out-of-range ports are refused too.
- Restart and shutdown are rejected with 400 unless the JSON boolean `"confirm": true` is sent (`"true"` and `1` do not count), and the app/PWA always shows an opaque confirmation dialog first.
- Android permissions are exactly four: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`. No root, no hooks, no foreground service.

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

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0, no Gradle)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# Tests (JVM 3,528 checks + Python 163 tests)
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# Run the PC server alone (development; input control answers 501 on non-Windows hosts)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

## Verification status (honest record)

- **Automated tests pass**: JVM 3,528 checks (protocol serialization, URL whitelist, sensitivity/gesture math, neutral background / opaque dialog invariants, 5-icon consistency, `AppUpdater` 403→302 fallback, SHA-256, 6-language keys; v0.0.3 `PcProfiles` MAC validation, 102-byte magic packet, serialization/migration, `WakeOnLan.broadcastTargets`, `onConfigurationChanged` gesture cancel + focus restore, 31 new keys × 6 languages, PWA backoff/SW/playback row) · Python 163 tests (401/200, constant-time token, URL schemes, mocked clipboard, command dispatch, PWA static assets, manifest, pure neutral CSS, QR encoder, v0.0.2 pinch zoom / shortcuts / 40-byte Win32 `INPUT` marshalling, v0.0.3 Origin · Sec-Fetch-Site · Host guard 403, no CORS header, loopback address forms, negative Content-Length 400, deeply nested JSON 400, strict boolean `confirm`, URL hardening, M/Space/arrow key mapping; v0.0.5 IPv6 throttle normalisation, full-table lockout doubling, duplicate Content-Length 400, double-encoded URL 400, `RemoteBackup` token-excluded default/bounds/merge, `QuickChips` separator escaping, four MAC notations, WOL failure tolerance, WCAG contrast, 6-language placeholder parity). v0.0.6: compatibility notice, restore summary, HEAD without body, 31+ digit Content-Length 413, UTF-8 bodies, Win32 input serialization, throttle concurrency/expiry, `readHtmlTag` >512 KB 200 HTML, strict 64-char `parseSha256File`, prerelease/draft rejection, PWA backup roundtrip (quickjs), WCAG contrast. v0.0.7: profile edit/duplicate helpers and status caption version/RTT, `readHtmlTag` 1–48 byte cuts / overlapping prefixes / linear 300k run, JSON depth limit 64 (100k deep safe), maximal backup 43,463 B roundtrip and oversize rejection, `PcProfiles` conflict/duplicate, 6-language keys, WCAG contrast retained; Python: `AuthThrottle` clock rollback and long expiry, `/api/ping` Origin/Host/Sec-Fetch-Site/token HTTP boundary, strict port parsing and cp1252 error console, `_input_lock` mixed load and per-batch/per-tap locking, PWA accepts a 0.0.7 server. v0.0.8: connection diagnostics in 6 languages without tokens and with line-injection guard, PC profile summary, `readHtmlTag` canonical/og:url/twitter:url priority (8 cut sizes), strict sha256sum lines, `apkFileIntact`/`cleanupStaleApks`, backup depth 64 / 100k safe, unpaired surrogates as `\uXXXX`, UTF-8 byte cap, dialog palette hooks / edit-state restore / `onDestroy` callback release, WCAG contrast retained; Python: HEAD 401/403/404/429 without body, `/api/ping` query and token placement, `AuthThrottle` repeated clock rollbacks, ASCII-stream console, Win32 12-thread mixed load, PWA `padremote-v0.0.8` and unicode/surrogate backup roundtrip. v0.0.9: PWA connection diagnostics copy (token excluded, line-injection guard), backup schema/exportedAt, top-level members only, depth 64/65/100k rejection, surrogates as `\uXXXX` valid UTF-8, AppUpdater 4-hex `\u` escapes and PadRemote-scoped `cleanupStaleApks`, Win32 concurrent volume consistency and partial-failure state; Python: `GET /api/ping`, HEAD without body, `AuthThrottle` high-water clock, `parse_port_arg`, cp1252 console, PWA quickjs diagnostics/backup/360px, WCAG contrast retained. v0.1.0: app info card (4 permission chips, minimum server, saved-PC badge) and export counts, `readHtmlTag` comments/DOCTYPE/PI, quoted `>`, linear scans (400k attribute, unterminated `</head`, 20k comments), no budget 1..60 fragment, full-width/Arabic `\u` rejection, `RemoteBackup`/PWA guards, PC server boundaries, Win32 locks, WCAG contrast re-checked.
- **Not verified on hardware**: live mouse/keyboard/clipboard injection on a real Windows PC, Wake-on-LAN magic-packet reception on a real router / WOL-capable PC (only the packet bytes and broadcast targets are covered by JVM tests), real iPhone Safari PWA touch gestures / backoff ping / network-first SW, profile switching, MAC entry, focus restore and the playback row on a physical OPD2515, and v0.0.5 Android SAF backup file picking, PWA backup file download/import, the 360px narrow layout and on-device colour contrast. This build environment has no Windows PC, iPhone or device. v0.0.6: the compatibility notice against a real 0.0.5 PC server, concurrent input serialization and a non-UTF-8 console on a real Windows PC, SAF rotation state, restore result card and dialog de-duplication on a physical device. v0.0.7: profile edit dialog, duplicate flow and the version/RTT caption on a physical device, mouse responsiveness during long typing and a cp1252 stderr on a real Windows PC, throttle behaviour when the clock is corrected in a real environment. v0.0.8: connection diagnostics copy and the summary line on a physical device, open-dialog palette refresh during a system theme flip and field edits kept after rotation/recreate, 12-thread concurrent input and corrupt pending APK cleanup on a real Windows PC. v0.0.9: the PWA `Copy connection diagnostics` clipboard copy and 360px layout on a real iPhone Safari, concurrent volume changes / mid-way `SendInput` failure on a real Windows PC, schema-bearing backup export/import on a physical Android device. v0.1.0: the `App info` card chips at 360dp and the export result toast/notice on a physical device, PWA export toast counts on a real iPhone Safari.

## Credits · License

- GPL-3.0-only. The UI design system was adapted through PadFont/PadCTS from [wolfdate25/ember](https://github.com/wolfdate25/ember) (GPL-3.0-only) — see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
