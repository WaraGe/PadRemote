# PadRemote PC server

Zero-dependency Python 3.9+ companion server for **PadRemote** (Windows PC trackpad / remote).

## Start

1. Unzip `PadRemote-pc-server.zip` to a folder (e.g. `Documents\PadRemote-pc-server`).
2. Double-click **`start-windows.bat`** (or run `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`).
3. The console shows the **Pairing URL** and a **QR code**, and the PC browser opens the setup page.
4. On iPhone (Safari): scan the QR / open the URL → Share → **Add to Home Screen**.
   On Android: install `PadRemote-0.1.3.apk` → **연결 · 설정 → PC 연결** → paste the pairing URL (or host / port / token).

## First run (v0.0.6)

1. If Windows Defender Firewall asks, allow Python on **Private** networks (home Wi-Fi). If the phone cannot connect, allow **TCP 8765** (or your `--port`) for Private networks.
2. The console banner (v0.0.6) prints the Pairing URL, Host / Port / Token, a QR code, the local setup page link (`http://127.0.0.1:8765/setup`) and a short checklist: same Wi-Fi, guest Wi-Fi isolation, Android Pairing-URL paste / iPhone Safari → Share → Add to Home Screen.
3. The setup page is also where the QR, token and URL are shown again on the PC itself.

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
- **Auth brute-force guard (v0.0.4)**: every wrong pairing token counts per client address. 10 failures inside 60 s lock that client out for 30 s (doubling on each further lockout up to 5 min); the server then answers **HTTP 429** `too_many_attempts` with `Retry-After` before comparing any token. A good token clears the client's record, and the tables are bounded so fake source addresses cannot grow memory.
- **Request framing (v0.0.4)**: a `Transfer-Encoding: chunked` body has no `Content-Length`, so it is refused with 400 `bad_request` and the connection is closed (previously the chunk data was read as the *next* request — a keep-alive desync). Idle keep-alive connections time out after 30 s instead of holding a worker thread, and console log lines strip control characters from the request path.
- **Auth throttle hardening (v0.0.5)**: the per-client key is normalised through `ipaddress` (`::ffff:127.0.0.1`, `::ffff:7f00:1`, `0:0:0:0:0:0:0:1`, `::1%lo` and the plain IPv4/IPv6 forms all map to one key), so switching address family cannot double the attempt budget or bypass a lockout. The table is capped by distinct clients (not dictionary entries) and an expired lockout's doubling level survives a full table.
- **Body framing (v0.0.5)**: duplicate or malformed `Content-Length` headers are refused with 400 `bad_request` and the connection is closed — more than one header, `+5`, `1_1`, full-width/Arabic-Indic digits and other non-ASCII-digit values are rejected (only one all-ASCII-digits value is accepted).
- **URL hardening (v0.0.5)**: `/api/openurl` also refuses percent-encoded and multi-encoded control characters / backslashes (`%0a`, `%0d%0a`, `%09`, `%00`, `%5c`, `%250a`, `%25250a`, `%e2%80%8b`), percent-encoded or malformed hostnames (`evil.com%0a.example`, `exa%20mple.com`) and non-ASCII port digits (`:８０`). Encoded spaces (`%20`) in a path/query and IPv6 literals still open. The Android client and PWA apply the same rule.
- **Clipboard / text bounds (v0.0.5)**: `POST /api/clipboard` `op:set` with a non-string `text` (number, list, object, bool, null) is 400 `bad_text`; text over 200,000 characters is 400 `too_long`; a body over 1 MiB is 413/400 and never reaches the backend.
- **Win32 recovery (v0.0.5)**: `release_modifiers` attempts (and retries once) all four Shift/Ctrl/Alt/Win key-ups even if one `SendInput` fails, then raises `BackendError`; `SendInput` short counts include the Win32 error code; lone surrogates in typed text are replaced with `?` instead of sending invalid UTF-16; a `webbrowser.open` exception becomes `BackendError` (500 `backend_error`) instead of a bare traceback.
- **Compatibility probe `GET /api/ping` (v0.0.6)**: token-protected like every other `/api/*` route, it returns `{ok, pong, name, platform, version, serverVersion, apiVersion, capabilities, features}` so the Android app and PWA can tell when the PC server is an older release (`serverVersion` < 0.0.6; a 0.0.5 server answers 405 here). `GET /api/status` also reports `serverVersion`, `apiVersion` and `capabilities`.
- **HEAD / framing / encoding (v0.0.6)**: `HEAD` responses carry the GET headers (`Content-Length`, `Content-Type`) but never a body; a 31+ digit `Content-Length` (including a 4,300+ digit value that Python's `int()` refuses) is answered 413 `payload_too_large` and the connection is closed; UTF-8 request bodies with a charset-less `Content-Type` (or no Content-Type) and a leading UTF-8 BOM are accepted. Console output falls back to replacement characters on a console that cannot encode an em dash or Korean text instead of crashing the server at startup.
- **Throttle concurrency & expiry (v0.0.6)**: `AuthThrottle.begin()/finish()/cancel()` reserve an attempt slot atomically with the lockout check, so a burst of concurrent wrong-token requests is limited to `max_failures` token comparisons (the rest get 429 `too_many_attempts`). Eviction prunes expired lockouts and expired failure windows before dropping a live lockout, and a freshly locked client's recency is its real lockout start.
- **Win32 input serialization (v0.0.6)**: `WindowsBackend._input_lock` (re-entrant lock) serializes combos, `release_modifiers`, key taps, typing, clicks/buttons/scrolls, zoom, volume and the fractional mouse accumulator across request threads, so a concurrent `release_modifiers` can no longer lift a modifier in the middle of a `combo:` sequence.
- **Clock rollback, ports & lock hold time (v0.0.7)**: the throttle compensates a backwards clock step instead of keeping stale failures or stretching lockouts; `--port` / `PADREMOTE_PORT` refuse non-ASCII-digit values (`８０`, `8_765`, `+80`); stderr errors survive a cp1252/ASCII console; `type_text` and `volume` hold `_input_lock` per SendInput batch / per tap so other requests are not blocked for seconds.
- **Final regression audit (v0.0.8)**: `HEAD` error replies (401/403/404/429) keep the GET headers but never write a body; `/api/ping` accepts query strings but only the `X-PadRemote-Token` header for the token; `AuthThrottle`'s high-water logical clock is exercised across repeated backwards steps; console helpers survive strict ASCII streams without an `encoding` attribute; the Win32 `_input_lock` is stress-tested with 12 mixed concurrent threads. No `/api/*` route, Origin / Host / Sec-Fetch-Site / token / `AuthThrottle` boundary changed.
- **Final audit (v0.0.9)**: `GET /api/ping` is pinned again over real HTTP (query string allowed, `?token=` 401, `POST` 405, `OPTIONS` 405 without CORS headers, `serverVersion` 0.0.9); every `HEAD` route (200/401/403/404/405/429, static, `/setup`, `/api/*`) keeps `Content-Length` and never writes a body; `AuthThrottle`'s high-water clock and long-idle expiry, `parse_port_arg` and the cp1252/ASCII console helpers are re-checked. Win32 `volume()` now serializes whole calls with `_volume_lock` (lock order `_volume_lock` → `_input_lock`; every tap still holds `_input_lock` only for that tap) so concurrent opposite targets (90↔10) cannot interleave taps and leave `_volume` disagreeing with the PC, and a mid-way `SendInput` failure only counts the taps actually sent. No `/api/*` route, Origin / Host / Sec-Fetch-Site / token / `AuthThrottle` boundary changed.
- The server binds `0.0.0.0:8765` (LAN) by default; pass `--host 127.0.0.1` to keep it local, or `--host ::` to listen on IPv6 (an IPv6 literal is bracketed in the pairing URL: `http://[::1]:8765/?token=…`). An invalid `--host` such as `192.168.0.5:8765` or a bad `PADREMOTE_PORT` is refused with a clear message instead of a traceback.

- **Final audit (v0.1.0)**: `GET /api/ping` is re-pinned over real HTTP (`serverVersion` 0.1.0, query strings allowed, `?token=` 401, `POST`/`OPTIONS` 405 without CORS headers); every `HEAD` route (200/401/403/404/405/429) keeps `Content-Length` and never writes a body; `AuthThrottle`'s high-water clock, `parse_port_arg` and the cp1252/ASCII console helpers are re-checked; `WindowsBackend._volume_lock` / `_input_lock` stay consistent under concurrent volume targets, partial `SendInput` failure and a mixed load. No `/api/*` route, Origin / Host / Sec-Fetch-Site / token / `AuthThrottle` boundary changed.

## v0.1.3 additions

- **Request smuggling boundaries + leftover drain**: a reply that never reads a body (GET/HEAD/OPTIONS with a body, POST to a non-API path, 400/413 body errors) now inspects every `Content-Length` line — `Content-Length: 0` followed by `Content-Length: N` used to read as "no body" and kept the connection alive, so the N bytes were answered as the next request. Duplicate Content-Length lines are "has a body" now (connection closed after the reply). A `Transfer-Encoding` header is refused by its presence, even with an empty value (`Transfer-Encoding: ` + `Content-Length` was accepted before: POST now gets 400 `bad_request`). Duplicate `Host` / `Origin` header lines are 403 `forbidden_host` / `forbidden_origin`. When a closing connection still has bytes queued, `Handler.finish()` drains at most 64 KiB (only bytes already readable, 0.25 s cap) so the kernel does not answer the close with a TCP RST that discards the reply; a clean close adds no delay.
- **Corrupt `config.json` recovery**: the file is read at most 64 KiB (`MAX_CONFIG_BYTES`); a leading UTF-8 BOM is stripped so a valid token still survives; only a token of 16..128 characters from the URL/header-safe set `A-Za-z0-9-_.~` is reused. Control characters, spaces, `&`, `#`, `%`, `+`, `?`, non-ASCII or over-long tokens (which used to split the pairing URL / QR code and could forge console lines) are re-issued as a fresh 32-hex token. Non-UTF-8 and empty files recover the same way.
- **PWA v0.1.3** (`web/`): service worker cache `padremote-v0.1.3`; `APP_VERSION = "0.1.3"`; `MIN_SERVER_COMPAT` stays `0.0.6`. Diagnostics flatten U+2028/U+2029 as well and show `없음` / `?` instead of `NaN일 전` for a corrupt timestamp; the backup size cap is counted in UTF-8 bytes; rotation / hiding the tab drops queued scroll notches as well as queued moves; the "마지막 성공" line shows the PC server version (`· v0.1.3`).
- **Server version**: `0.1.3` (`GET /api/status` → `version: "0.1.3"`, `GET /api/ping` → `serverVersion: "0.1.3"`). No `/api/*` route, Origin / Host / Sec-Fetch-Site / token / `AuthThrottle` boundary changed. Win32 modifier release and volume/input locking were re-checked with regression tests (no code change).

## v0.1.2 additions

- **Token re-issue boundary (`load_or_create_token`)**: a `config.json` that holds valid JSON of another shape (`[]`, a bare string/number, `null`) used to raise `AttributeError` and stop the server, and a numeric token was reused as-is. Now only a JSON object whose `token` is a string of 16+ characters is reused; anything else re-issues a fresh 32-hex token. The new file is written to a per-process temp name (`config.json.<pid>.<rand>.tmp`) with mode 600 and atomically moved into place, so two first-run servers cannot interleave writes. An unwritable token folder is reported by `main()` as a clear error (exit 1) instead of a traceback.
- **IPv6 pairing URLs everywhere**: the `/setup` page and the console banner bracket IPv6 LAN addresses (`http://[fe80::1]:8765/?token=…`, `[fe80::1] : 8765`) the same way `pairing_url()` already did. The Origin / Host / Sec-Fetch-Site guards and the absence of CORS headers are re-checked over HTTP with an IPv6 `Host: [::1]:port` and `Origin: http://[::1]:port`.
- **PWA v0.1.2** (`web/`): service worker cache `padremote-v0.1.2`; `APP_VERSION = "0.1.2"`; `MIN_SERVER_COMPAT` stays `0.0.6`. The status pill shows **토큰 확인 필요** (Check token) on 401 instead of the generic disconnected label. A token saved by another tab / new pairing link is adopted when the tab becomes visible again (`adoptStoredConnection`). A screen rotation while dragging re-anchors the next touchmove instead of sending the swap distance as a cursor jump, and hiding the tab / window blur drops an in-progress gesture.
- **Server version**: `0.1.2` (`GET /api/status` → `version: "0.1.2"`, `GET /api/ping` → `serverVersion: "0.1.2"`). No `/api/*` route, Origin / Host / Sec-Fetch-Site / token / `AuthThrottle` boundary changed.

## v0.1.1 additions

- **Open-URL percent-decoding fails closed**: `_decodes_to_control` now unwraps up to 8 layers (`MAX_DECODE_ROUNDS`) and treats a chain that is still changing at the cap as unsafe. Before, the 4-round cap returned `False` on exhaustion, so a 4x-encoded newline (`%252525250a`) and anything deeper passed. The PWA `hasEncodedUnsafe` uses the same 8-round fail-closed rule.
- **Unread bodies close the connection**: a POST to a non-`/api` path (404), an OPTIONS carrying a body, and a GET/HEAD carrying a body are answered without reading the body, so the connection is closed (`Connection: close`) instead of leaving those bytes to be parsed as the next request on the keep-alive socket (request smuggling). Body-less keep-alive traffic is unchanged.
- **Host port digits are ASCII-only**: `Host: localhost:８７６５` / `[::1]:８７６５` (full-width digits, which `str.isdigit()` accepted) are refused with 403 `forbidden_host`.
- **Win32 modifier release is exception-safe**: `_combo`, `_hold`, `_tap` and `release_modifiers` catch any `Exception` (not only `BackendError`), so an `OSError` / ctypes error during a key-up still lets go of every key pressed earlier in the combo.
- **PWA v0.1.1** (`web/`): service worker cache `padremote-v0.1.1`; `APP_VERSION = "0.1.1"`; `MIN_SERVER_COMPAT` stays `0.0.6`. Whole-notch scroll carry (`takeWheel`) keeps the fraction of a wheel delta for the next move instead of letting the PC's `round()` drop slow scrolling; a drag-lock release that failed while disconnected is sent again on the next successful request.
- **Server version**: `0.1.1` (`GET /api/status` → `version: "0.1.1"`, `GET /api/ping` → `serverVersion: "0.1.1"`). No `/api/*` route, Origin / Host / Sec-Fetch-Site / token / `AuthThrottle` boundary changed.

## v0.1.0 additions

- **App info card (Android)**: the bottom of the 연결 · 설정 tab gains an `앱 정보` card — app version (v0.1.0), the four requested permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) as wrapping chips, the minimum compatible PC server (v0.0.6+) and a saved-PC count badge (N/12).
- **Backup export result counts (Android + PWA)**: the export toast and result notice now show how many PC profiles and chips were actually written (e.g. "PC 프로필 2개 · 칩 3개를 저장했어요."), counted from what `exportJson` wrote.
- **PWA v0.1.0** (`web/`): service worker cache `padremote-v0.1.0`; `MIN_SERVER_COMPAT` stays `0.0.6`; `APP_VERSION = "0.1.0"`; export toast shows saved PC / chip counts; 360px rules and the neutral light/dark palette unchanged.
- **Server version**: `0.1.0` (`GET /api/status` → `version: "0.1.0"`, `GET /api/ping` → `serverVersion: "0.1.0"`).
- **Final audit**: `AppUpdater.readHtmlTag` skips HTML comments, `<!DOCTYPE>` and processing instructions, never ends an element at a `>` inside a quoted attribute, stays linear on adversarial pages (400k attribute bodies, unterminated `</head`, 20,000 comments) and never returns a tag fragment cut by the scan budget (PadGuard v0.1.0 / NextStop v0.0.9 finding); `\u` escapes accept exactly four ASCII hex digits; `parseSha256File` stays strict and `cleanupStaleApks` only touches `PadRemote-*` APK / `.part` / `.idsig` files.

## v0.0.9 additions

- **PWA connection diagnostics copy**: the PWA (`web/`) now mirrors the Android `연결 진단 복사` button on the 연결 · 설정 → PC 연결 card (`#connDiagCopy`). It copies the same 8-line plain-text block — app version `v0.0.9 (PWA)`, PC label/address:port, connection state, PC server version and compatibility verdict (min v0.0.6), status RTT (ms), last success and last attempt — while the builder takes plain values only (the pairing token is never an input) and strips control characters / line breaks so a field cannot forge lines. Unconfigured state is a 4-line block.
- **Backup JSON meta fields (Android + PWA)**: both exporters write `"schema": "PadRemote.backup.v1"` next to `app`/`version` and an `exportedAt` millisecond stamp. Pre-v0.0.9 v1 backups without `schema` still import (100% compatible); any other top-level `schema` value is refused.
- **Backup audit**: Android `RemoteBackup` and PWA `app.js` read only the document's **top-level** members (a nested `{"meta":{"app":"OtherApp","profiles":[…]}}` is never treated as the backup, and nested profiles/chips/settings are not imported). RemoteBackup refuses any nesting deeper than 16 levels (so 64/65/100,000-level input is rejected cleanly); the PWA scans the raw JSON text before `JSON.parse` and rejects nesting deeper than 64 levels (root + 63 arrays is the deepest accepted). Unpaired surrogates roundtrip as valid UTF-8 (`\uXXXX` on Android, `JSON.stringify` escapes on the PWA).
- **PWA v0.0.9** (`web/`): service worker cache `padremote-v0.0.9`; `MIN_SERVER_COMPAT` stays `0.0.6`; `APP_VERSION = "0.0.9"`; 360px rules unchanged (the new button reuses `.btn full`).
- **Server version**: `0.0.9` (`GET /api/status` → `version: "0.0.9"`, `GET /api/ping` → `serverVersion: "0.0.9"`).
- **Clients**: `AppUpdater`'s JSON parser accepts exactly four hex digits after `\u` (refusing `\u+123`), and `cleanupStaleApks` limits `.part` / `.idsig` cleanup to `PadRemote-` prefixed files so another app's files in the updates cache are left alone. `ConnectionDiagnostics` carries no token parameter, auth header or token text (verified by reflection, static and six-language dynamic tests).

## v0.0.8 additions

- **Connection diagnostics copy (Android)**: the PC 연결 card's `연결 진단 복사` button copies a plain-text block — app version, PC address:port, connection state, PC server version and compatibility verdict, status / `GET /api/ping` RTT and the last success / last failure times. The pairing token is not a parameter of the builder, so it can never appear in the copied text; profile labels and error tags are stripped of control characters and line breaks.
- **Saved-PC summary line (Android)**: above the saved-PC chips, a one-line caption shows the saved count and the most recently connected saved PC (`저장됨 N개 · 최근 연결: <profile> (age)`).
- **No API changes**: `GET /api/ping`, `GET /api/status` and every `/api/*` route keep the same Origin / Host / Sec-Fetch-Site / token / `AuthThrottle` guards. Regression tests add HEAD error paths (401/403/404/429 without a body), `/api/ping` query strings and header-only token placement, repeated clock rollbacks on the throttle's high-water clock, strict ASCII console streams, a 12-thread Win32 mixed input load, and the PWA `padremote-v0.0.8` cache with a Unicode / lone-surrogate backup roundtrip.
- **PWA v0.0.8** (`web/`): service worker cache `padremote-v0.0.8`; `MIN_SERVER_COMPAT` stays `0.0.6`; 360px rules unchanged.
- **Server version**: `0.0.8` (`GET /api/status` → `version: "0.0.8"`, `GET /api/ping` → `serverVersion: "0.0.8"`).
- **Clients**: Android `AppUpdater.readHtmlTag` reads `<link rel="canonical">` → `og:url` → `twitter:url` before any body link, `parseSha256File` accepts only strict sha256sum / BSD / `sha256:` lines, `apkFileIntact` / `pendingState` forget corrupt pending APKs and `cleanupStaleApks` removes stale APKs / `.part` / orphan `.idsig`, `RemoteBackup` caps UTF-8 bytes at 256 KiB and escapes unpaired surrogates, `MainActivity` restyles an open dialog when the system theme flips, keeps connection-field edits across a recreate and releases update callbacks in `onDestroy`.

## v0.0.7 additions

- **Profile status caption (Android)**: `GET /api/ping` is now timed separately on every connect / reconnect, and the saved-PC caption shows the server version and ping RTT in ms (e.g. "Home PC — just now connected · v0.0.7 · 12 ms").
- **`AuthThrottle` logical clock**: a backwards step of the clock (NTP correction) no longer makes old failure timestamps look "fresh" or stretches a lockout; elapsed time continues from the high-water mark and failures / lockouts expire normally after long idle periods (`_now()`).
- **Strict port parsing**: `--port` and `PADREMOTE_PORT` accept plain ASCII digits (1–65535) only (`parse_port_arg`); full-width digits (`８０`), `8_765`, `+80` and spaces are refused with exit code 2 instead of binding a different port.
- **Error console encoding**: startup error lines (invalid `--host` / `--port`, bind failure) go through `console_error_write` / `console_error_print`, so a cp1252 or ASCII stderr shows replacement characters instead of a traceback.
- **Win32 `_input_lock` granularity**: `type_text` takes the lock per SendInput batch and `volume` per tap, so a long paste or a 50-tap volume change no longer blocks mouse / keyboard / `release_modifiers` requests for seconds. The RLock is the only lock (no lock-order cycle; `key("release_modifiers")` re-enters it safely).
- **PWA v0.0.7** (`web/`): service worker cache `padremote-v0.0.7`; a 0.0.7 server is accepted as compatible (`MIN_SERVER_COMPAT` stays `0.0.6`), 360px wrapping rules unchanged.
- **Server version**: `0.0.7` (`GET /api/status` → `version: "0.0.7"`, `GET /api/ping` → `serverVersion: "0.0.7"`). All `/api/*` guards and endpoints are unchanged; `/api/ping` keeps the same Origin / Host / Sec-Fetch-Site / token / `AuthThrottle` checks (covered by HTTP regression tests, including `OPTIONS` 405 without CORS headers and HEAD without a body).

## v0.0.6 additions

- **`GET /api/ping`** — token-protected compatibility probe returning `serverVersion` (0.0.6), `apiVersion` (1), `capabilities` (`ping`, `server_version`, `status`, `mouse`, `keyboard`, `media`, `volume`, `clipboard`, `openurl`, `power`, `zoom`, `shortcuts`, `combos`, `release_modifiers`, `backup_v1`), `features`, `pong`. `GET /api/status` also reports `serverVersion`, `apiVersion` and `capabilities`. A 0.0.5 server answers `/api/ping` with 405, which the Android app and PWA treat as an outdated server and show an update notice for.
- **HEAD without body** — every HEAD response (static, `/setup`, `/api/*`, 404/403/429) keeps the GET headers (`Content-Length`, `Content-Type`) but never writes a body, so keep-alive stays in sync.
- **Long Content-Length 413** — a 31+ digit (including 4,300+ digit) `Content-Length` is answered 413 `payload_too_large` + connection close before any `int()` conversion.
- **UTF-8 without charset / BOM** — a UTF-8 JSON body with `Content-Type: application/json` (no charset) or no Content-Type, and a leading UTF-8 BOM, are accepted; responses are `application/json; charset=utf-8`.
- **Console encoding safety** — the first-run banner and QR are written with `console_write`, replacing characters the console cannot encode instead of crashing on a cp1252/ASCII console.
- **Win32 serialization & throttle concurrency** — see the Security notes above (`_input_lock`, `AuthThrottle.begin()/finish()/cancel()`, expired-entry pruning, real lockout-start recency).
- **PWA v0.0.6** (`web/`): service worker cache `padremote-v0.0.6`; `#serverCompat` notice, restore summary (`#backupResult`), `release_modifiers` shortcut chip, dark `--track #61728A`, 360px wrapping rules for the new cards.
- **Server version**: `0.0.6` (`GET /api/status` → `version: "0.0.6"`). Existing endpoints and the Origin / Host / token / `AuthThrottle` boundaries are unchanged; `/api/ping` sits behind the same guard, throttle and constant-time token check.
- **Clients**: Android `RemoteBackup.RestoreSummary` restore result card, `RemoteProtocol.ping()`/`serverCompatibility`, `MainActivity` worker/dialog/SAF state fixes, `AppUpdater` `readHtmlTag` incremental scan + prerelease/draft rejection + strict 64-char `parseSha256File`, dark slider track contrast.

## v0.0.5 additions

- **Console first-run banner**: shows the Pairing URL, Host / Port / Token, QR code, the Windows Firewall / TCP 8765 note, the local `http://127.0.0.1:<port>/setup` page link and the same-Wi-Fi checklist.
- **PWA v0.0.5** (`web/`): service worker cache `padremote-v0.0.5`; **JSON backup** in 연결 · 설정 → PC 연결 (백업 내보내기 / 백업 불러오기, `백업에 토큰 포함` off by default; same JSON shape as the Android app); encoded/double-encoded URL sequences refused in `normalizeOpenUrl`; WCAG AA contrast fixes (`--muted #626E7B`, `--track #788A9F`, dark `--choice-stroke #62738A`, visible 1px input border) and 360px narrow-screen rules.
- **Server version**: `0.0.5` (`GET /api/status` → `version: "0.0.5"`). No API endpoint changed; all v0.0.4 endpoints and the Origin / Host / token / `AuthThrottle` boundaries are unchanged.
- **Clients**: Android `RemoteBackup` (pure Java) JSON export/import via the system file picker (no new permission; tokens excluded by default); `QuickChips` per-kind 8-chip cap and U+001F separator escaping; `ProfileStatus` decode de-duplication; MAC notation support (colon, hyphen, Cisco dotted, bare 12 hex, space-separated); Wake-on-LAN delivery loop tolerant of single-target failure; `AppUpdater` quoted-HTML 200 fallback tag parsing and stricter ZIP EOCD validation; Android XML and PWA CSS contrast fixes.

## v0.0.4 additions

- **Modifier combos**: `POST /api/key` now also accepts `{"action":"combo:ctrl+shift+t"}` — lowercase modifiers from `ctrl`, `shift`, `alt`, `win` in any order (unique) plus one key from `a`–`z`, `0`–`9`, `tab enter esc backspace delete space left right up down home end pageup pagedown f4 f5 f11 f12`. Anything else is 400 `bad_action`. Each combo is one self-contained request: the PC presses the modifiers, taps the key and releases everything again, and the release loop runs in `finally` so a short `SendInput` mid-combo can no longer leave Ctrl/Alt/Shift stuck. A non-string action (e.g. a JSON array) is also 400, not 500.
- **`release_modifiers`**: `{"action":"release_modifiers"}` sends key-up for Shift, Ctrl, Alt and Win — the Android app and the PWA send it when a modifier lock is cleared, when the app pauses, and when the keyboard tab is left.
- **Clipboard size handling**: `GET`-style `{"op":"get"}` replies are capped at 200,000 characters with `"truncated": true`; the Win32 reader bounds its NUL scan by `GlobalSize` (max 400,000 code units) and writes lone surrogates as `?` instead of invalid UTF-16.
- **PWA v0.0.4** (`web/`): service worker cache `padremote-v0.0.4`; modifier-lock row (Ctrl/Shift/Alt/Win), A–Z · 0–9 letter grid, pinned shortcut chips, quick URL chips, per-connection last-success time, release of drag lock / modifier lock when the tab is hidden (`pagehide` + `visibilitychange`, `keepalive` fetch), 16 px input font so iOS Safari does not zoom on focus, `parsePairingLink` IPv6 bracket support, and `too_many_attempts` (429) message.
- **Clients**: Android `KeyLock`, `QuickChips`, `ProfileStatus` (pure Java), IPv6 host bracketing for URL input; WOL sends 3 datagrams per target and explains the cause (not on Wi-Fi / socket failed / packet sent — check BIOS WOL, wired LAN, Fast Startup); the Android updater rejects a non-ZIP, truncated or size-mismatched APK (`update_apk_corrupt`), follows only https download redirects, and ignores an APK asset whose version is not the release's.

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
py -3 padremote_server.py [--port 8765] [--host 0.0.0.0|::] [--no-browser] [--no-qr] [--token TOKEN]
```

`--token` overrides the saved token for development; do not use it in normal use.
