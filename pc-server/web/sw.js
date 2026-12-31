/* SPDX-License-Identifier: GPL-3.0-only — PadRemote PWA service worker.
 * Caches only the static shell; /api/* is never cached. On a plain-http LAN address browsers do
 * not register service workers (not a secure context), so the PWA still works online without it.
 *
 * v0.0.3: network-first for the shell. A new PC server release is picked up on the next load
 * (cache-first could keep serving the old app.js until every client happened to clear it), while
 * v0.0.4: cache bumped for the modifier-lock / quick-chip PWA build (network-first stays).
 * v0.0.5: cache bumped for the JSON backup / WCAG contrast PWA build (network-first stays).
 * v0.0.6: cache bumped for the server compatibility notice / restore summary PWA build.
 * v0.0.7: cache bumped for the server 0.0.7 build (profile status caption / server audit fixes).
 * v0.0.8: cache bumped for the server 0.0.8 build (connection diagnostics copy / final audit).
 * v0.0.9: cache bumped for the server 0.0.9 build (PWA connection diagnostics copy + backup
 * schema/depth audit).
 * v0.1.0: cache bumped for the server 0.1.0 build (app info card, export counts, final audit).
 * v0.1.1: cache bumped for the server 0.1.1 build (URL decode fail-closed, wheel carry, drag-lock release).
 * v0.1.2: cache bumped for the server 0.1.2 build (HTML5 abrupt comments/CDATA, SafePrefs, token badge + cross-tab token, rotation re-anchor).
 * v0.1.3: cache bumped for the server 0.1.3 build (request-smuggling guard + drain, corrupt config.json recovery, zero-read stream guard, diagnostics line-break safe, queued scroll cleared on rotate/hide).
 * v0.1.4: cache bumped for the server 0.1.4 build (slowloris request deadline + 503 busy cap, config.json symlink defense, copy button "✓ 복사됨" feedback, hidden/resume ping + modifier sweep retry).
 * v0.1.5: cache bumped for the server 0.1.5 build (quote-aware HTML5 canonical parser + HTML5 head tokenizer, pipelined request deadline, backup last-export line, surrogate-safe truncation, copy feedback state on hide).
 * v0.1.6: cache bumped for the server 0.1.6 build (quote-aware tag header in the marker fallback scanner, HTML5 numeric character references, backup change hint 지금과 같음 / 이후 변경됨).
 * v0.1.7: cache bumped for the server 0.1.7 build (UpdateProvider O_NOFOLLOW+fstat, hard-link .part defense, single NOFOLLOW apkFileIntact, MAX_AT_MS / C1 cleanup, restore difference summary, 0.25 s drain deadline, non-blocking 503).
 * v0.1.8: cache bumped for the server 0.1.8 build (HTML5 tag opening / full tag-name range / ASCII-only rel folding in the updater scanner, Host/Origin OWS + port + ASCII host guards, AuthThrottle non-finite clock guard, selected-state accessibility).
 * v0.1.9: cache bumped for the server 0.1.9 build (scrollable 85%-capped dialogs, edge-to-edge IME padding + focus kept across rebuilds, PWA landscape safe-area + theme-color, Windows PowerShell/batch launcher fixes).
 * v0.1.10: cache bumped for the server 0.1.10 build (token masking, last-connection stamp, one-tap recovery, redacted diagnostic log export, strict backup validation).
 * v0.1.11: cache bumped for the server 0.1.11 build (compact button/popup sizing audit, 85% capped scrolling modal, DST-safe last-connection stamp, connection-test badge refresh).
 * v0.1.12: cache bumped for the server 0.1.12 build (PWA diagnostic report PEM private-key block redaction + 13+ hex MAC parity, wide-screen .btn.full PWA pill).
 * v0.1.13: cache bumped for the server 0.1.13 build (one-line shortcut presets + multi-monitor Win+Shift+←/→ · Win+P, quoted secret key/value redaction).
 * v0.1.14: cache bumped for the server 0.1.14 build (connection quality one-liner + failure hint + quick reconnect, typical-latency note, prefixed secret key redaction, strict release JSON).
 * v0.1.15: cache bumped for the server 0.1.15 build (pinned shortcut chip status/one-tap unpin/reset-all, latency range + jitter + sample count, lowerCamelCase secret key redaction, digit-less version tags refused, PWA api() RTT timing).
 * v0.1.16: cache bumped for the server 0.1.16 build (one AccessPlan for banner/setup/QR/browser-open, loopback hides QR, adapter list).
 * v0.1.17: cache bumped for the server 0.1.17 build (AccessPlan/secret-masking deep audit, /setup Host guard, virtual adapter priority, keep-screen-on while connected).
 * The cache name is bumped every release and the old one is deleted on activate.
 * v0.1.24: cache bumped for the server 0.1.24 build (PWA pairing QR scan, release-path asset
 * binding, update check history).
 * v0.1.25: cache bumped for the server 0.1.25 build (http:// LAN QR-scan guide, update check
 * history clear + classified failure reasons, guarded check prefs write).
 * v0.1.26: cache bumped for the server 0.1.26 build (update check history detail + last success
 * + next steps, diagnostics copy/share, strict digest/canonical tag cross-patch).
 * v0.1.27: cache bumped for the server 0.1.27 build (check-history 전체/성공/실패 filter chips
 * with counts, 16 s update-check budget, strict .sha256 line parser, accordion pref cleanup).
 * v0.1.29: cache bumped for the server 0.1.29 build (5 check records, recent success rate,
 * check elapsed ms, download retries 3× / 800·1,600 ms + .part cleanup + ENOSPC stop).
 * v0.1.31: cache bumped for the server 0.1.31 build (collapsible check history + failure-detail
 * dialog in the app, cancel-state freeze, AUTH_HEADER short-value masking; PWA assets unchanged).
 * v0.1.34: cache bumped for the server 0.1.34 build (download statistics line, long-press copy
 * of a failed/canceled download row, digest-disagree vs sha256 mismatch labels, chunked decimal
 * KB/MB progress size, strict wholeElapsed integer check, bucket overflow guard; PWA assets
 * unchanged).
 * v0.1.36: cache bumped for the server 0.1.36 build (average-speed remaining time in the
 * progress line, [파일 지우기] confirmation, record-area compression + unified [기록 요약]
 * dialog, per-outcome download counts + diagnostics counts line, PWA ignores an unusable token
 * in the pairing URL instead of saving it).
 * v0.1.36: cache bumped for the server 0.1.36 build (waiting APK summary + [파일 지우기] +
 * success detail dialog, .sha256 asset damage cause labels, known-size decimal received/total
 * progress, empty-time download line block, download filters/collapse/share summary, PWA strips
 * a #token= fragment pairing link from the address bar).
 * v0.1.30: cache bumped for the server 0.1.30 build (unified diagnostics share template
 * subject/header + 공유 앱이 없어 복사했습니다, symlink-safe .part cleanup, pending-prefs guard,
 * pre-worker download cancel, PWA strips the pairing token/code from the URL via window.history).
 * v0.1.39: cache bumped for the server 0.1.39 build (failure-class download filters +
 * newest-failure-only [다시 다운로드], waiting APK signing-key cache, summary dialog clear
 * shortcuts + success-rate trend, 4-button selectable failure detail, PWA backup token rule
 * and default-port pairing-link fix).
 * v0.1.39: cache bumped for the server 0.1.39 build (check failure-class filter chips, HTTP 5xx
 * and TLS next actions, one-time clear undo, boxCap dialog safety).
 * v0.1.40: cache bumped for the server 0.1.40 build (HTTP 503 (HTTP 5xx) class label, 5-of-10
 * history folding, summary filter state line and class shortcuts, pre-install compatibility check).
 * v0.1.41: cache bumped for the server 0.1.41 build (filter pref start-up migration, class chip
 * re-tap clears to All, undo dialog survives recreation, pending APK compat notice + meta line).
 * v0.1.42: cache bumped for the server 0.1.42 build (TLS failure-class chip, compact summary
 * class lines + recent-first shortcut allocation, blocked pending APK card, chip/shortcut focus).
 * v0.1.43: cache bumped for the server 0.1.43 build (storage cleanup UpdateStorage, blocked waiting-APK
 * popup [Delete file] shortcut, compact summary counts line, installed-state cache lifecycle).
 * v1.0.0: cache bumped for the server 1.0.0 build (final stabilization release — pure #FFFFFF/#000000
 * manifest splash colours, pairing-link huge-port crash fix, pairAt overflow fix).
 */
const CACHE = "padremote-v1.0.0";
const SHELL = ["/", "/index.html", "/style.css", "/app.js", "/manifest.webmanifest", "/icon-192.png", "/icon-512.png", "/apple-touch-icon.png"];

self.addEventListener("install", (event) => {
  event.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const url = new URL(event.request.url);
  if (event.request.method !== "GET" || url.pathname.startsWith("/api/") || url.pathname === "/setup" || url.pathname === "/setup.css" || url.pathname === "/setup.js") return;
  // Network-first: always try the PC server (same Wi-Fi, fast) and refresh the cached copy.
  event.respondWith(
    fetch(event.request).then((res) => {
      if (res && res.ok) {
        const copy = res.clone();
        caches.open(CACHE).then((c) => c.put(event.request, copy)).catch(() => {});
      }
      return res;
    }).catch(() => caches.match(event.request).then((hit) => hit || caches.match("/index.html")))
  );
});
