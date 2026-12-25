# PadRemote PC server

Zero-dependency Python 3.9+ companion server for **PadRemote** (Windows PC trackpad / remote).

## Start

1. Unzip `PadRemote-pc-server.zip` to a folder (e.g. `Documents\PadRemote-pc-server`).
2. Double-click **`start-windows.bat`** (or run `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`).
3. The console shows the **Pairing URL** and a **QR code**, and the PC browser opens the setup page.
4. On iPhone (Safari): scan the QR / open the URL → Share → **Add to Home Screen**.
   On Android: install `PadRemote-0.0.2.apk` → **연결 · 설정 → PC 연결** → paste the pairing URL (or host / port / token).

## Pairing token

A random 32-character token is created once per Windows user and stored in
`%APPDATA%\PadRemote\config.json`. Every `/api/*` request must send it in the
`X-PadRemote-Token` header (constant-time comparison, 401 otherwise).

## Security notes

- Use it only on a **trusted home Wi-Fi**. Never forward the port on your router.
- `/setup` (the page with the QR and token) is served to this computer only (loopback).
- "Open URL on PC" accepts `http://` and `https://` only — `file:`, `cmd:`, `javascript:` and every other scheme are rejected on both the app and the server.
- `restart` / `shutdown` require `"confirm": true`; the apps always show an opaque confirmation dialog first.
- The server binds `0.0.0.0:8765` (LAN) by default; pass `--host 127.0.0.1` to keep it local.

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
