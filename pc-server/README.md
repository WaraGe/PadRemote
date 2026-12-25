# PadRemote PC server

Zero-dependency Python 3.9+ companion server for **PadRemote** (Windows PC trackpad / remote).

## Start

1. Unzip `PadRemote-pc-server.zip` to a folder (e.g. `Documents\PadRemote-pc-server`).
2. Double-click **`start-windows.bat`** (or run `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`).
3. The console shows the **Pairing URL** and a **QR code**, and the PC browser opens the setup page.
4. On iPhone (Safari): scan the QR / open the URL → Share → **Add to Home Screen**.
   On Android: install `PadRemote-0.0.3.apk` → **연결 · 설정 → PC 연결** → paste the pairing URL (or host / port / token).

## Pairing token

A random 32-character token is created once per Windows user and stored in
`%APPDATA%\PadRemote\config.json`. Every `/api/*` request must send it in the
`X-PadRemote-Token` header (constant-time comparison, 401 otherwise).

## Security notes

- Use it only on a **trusted home Wi-Fi**. Never forward the port on your router.
- `/setup` (the page with the QR and token) is served to this computer only (loopback: IPv4 `127.0.0.0/8`, IPv6 `::1`, IPv4-mapped `::ffff:127.0.0.1`, checked with `ipaddress`).
- **Cross-site / CSRF and DNS-rebinding guard (v0.0.3)**: `/api/*` refuses a foreign `Origin` (403 `forbidden_origin`), `Sec-Fetch-Site: cross-site`, and any `Host` that is not an IP literal, `localhost`, `.local`/`.lan`/`.home.arpa` or a dotless LAN hostname (403 `forbidden_host`). No `Access-Control-Allow-Origin` header is ever sent and `OPTIONS` is 405.
- "Open URL on PC" accepts `http://` and `https://` only — `file:`, `cmd:`, `javascript:` and every other scheme are rejected on both the app and the server. v0.0.3 also rejects backslashes (`http://host\@evil`), invisible Unicode format characters, C1 controls and out-of-range ports.
- `restart` / `shutdown` require the JSON boolean `"confirm": true` (not `"true"` or `1`); the apps always show an opaque confirmation dialog first.
- Request bodies are capped at 1 MiB (413); a negative/garbage `Content-Length` is 400 `bad_request`, malformed UTF-8 and deeply nested JSON are 400 `invalid_json`.
- The server binds `0.0.0.0:8765` (LAN) by default; pass `--host 127.0.0.1` to keep it local.

## v0.0.3 additions

- Playback preset key **`m`** (`{"action":"m"}`) — YouTube/Netflix mute toggle; `space` (play/pause) and `arrow_left` / `arrow_right` (5 s seek) were already in the key whitelist. The Android app and the PWA both gained a compact playback row.
- Security audit fixes: Origin / `Sec-Fetch-Site` / Host (DNS-rebinding) guard on `/api/*`, ipaddress-based `/setup` loopback check, strict boolean `confirm`, `NaN`/`Infinity` volume rejection, deep-JSON `RecursionError` → 400, URL hardening (backslash, format characters, port range).
- PWA: service worker cache `padremote-v0.0.3` with network-first shell, exponential reconnect backoff (6→60 s) that stops polling while the tab is hidden, `touch-action: pan-y` on sliders.
- Wake-on-LAN lives in the Android app (pure-Java UDP magic packet to port 9, no new permission); the PC server needs **nothing installed** — just enable Wake-on-LAN in the Windows network adapter / BIOS.

## v0.0.2 additions

- `POST /api/mouse/zoom` `{"delta": 2}` — pinch-to-zoom on the phone becomes **Ctrl + mouse wheel** on the PC (1 notch per step, clamped to ±10).
- Quick PC shortcuts in the key whitelist: `show_desktop` (Win+D), `f11` (fullscreen), `ctrl_w` (close tab), `ctrl_shift_t` (reopen tab), `alt_f4` (close window).
- `GET /api/status` is also the lightweight ping used for the latency (RTT) badge and auto-reconnect.
- Win32 backend fixes: 64-bit `INPUT` layout check (40 bytes), full argtypes/restypes for `GlobalFree`/clipboard/`SendMessageTimeoutW`/`SetSuspendState`, clipboard HGLOBAL freed on every failure path, `SetSuspendState(False, False, False)` (never force), batched UTF-16 typing (surrogate pairs).

## Options

```
py -3 padremote_server.py [--port 8765] [--host 0.0.0.0] [--no-browser] [--no-qr] [--token TOKEN]
```

`--token` overrides the saved token for development; do not use it in normal use.
