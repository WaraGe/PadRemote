# PadRemote PC server

Zero-dependency Python 3.9+ companion server for **PadRemote** (Windows PC trackpad / remote).

## Start

1. Unzip `PadRemote-pc-server.zip` to a folder (e.g. `Documents\PadRemote-pc-server`).
2. Double-click **`start-windows.bat`** (or run `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`).
3. The console shows the **Pairing URL** and a **QR code**, and the PC browser opens the setup page.
4. On iPhone (Safari): scan the QR / open the URL → Share → **Add to Home Screen**.
   On Android: install `PadRemote-0.0.1.apk` → **연결 · 설정 → PC 연결** → paste the pairing URL (or host / port / token).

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

## Options

```
py -3 padremote_server.py [--port 8765] [--host 0.0.0.0] [--no-browser] [--no-qr] [--token TOKEN]
```

`--token` overrides the saved token for development; do not use it in normal use.
