/* SPDX-License-Identifier: GPL-3.0-only
 * PadRemote PWA — served by the PC companion server (pc-server/padremote_server.py).
 * Every /api/* call carries the pairing token in the X-PadRemote-Token header (never in the URL).
 */
(function () {
  "use strict";

  var LS = "padremote.";
  // v0.1.1: PWA build version shown in the copied connection diagnostics (ships with the PC server zip).
  var APP_VERSION = "0.1.38";
  // v0.1.23: length of the short one-time pairing code shown on the PC-only /setup page.
  var PAIR_CODE_LEN = 6;
  var $ = function (id) { return document.getElementById(id); };
  var $$ = function (sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); };

  /**
   * v0.1.5: slice at most max UTF-16 code units without splitting a surrogate pair (an emoji is
   * two code units). A plain slice(0, max) that stopped between the halves left a lone high
   * surrogate: the emoji showed as a broken glyph and the broken unit travelled into backups
   * and diagnostics.
   */
  function cutUnits(s, max) {
    s = String(s === null || s === undefined ? "" : s);
    if (!(max > 0)) return "";
    if (s.length <= max) return s;
    var end = max;
    var c = s.charCodeAt(end - 1);
    if (c >= 0xD800 && c <= 0xDBFF) end--;
    return s.slice(0, end);
  }

  /**
   * v0.1.7: C0 (0x00-0x1F), DEL (0x7F), C1 (U+0080-U+009F — NEL U+0085, CSI U+009B…) and the
   * Unicode line/paragraph separators (U+2028/U+2029) become a plain space in a label, so an
   * imported chip / PC label cannot carry invisible line breaks or terminal controls.
   */
  function cleanLabelText(s) {
    s = String(s === null || s === undefined ? "" : s);
    var out = "";
    for (var i = 0; i < s.length; i++) {
      var c = s.charCodeAt(i);
      out += (c < 0x20 || c === 0x7f || (c >= 0x80 && c <= 0x9f) || c === 0x2028 || c === 0x2029) ? " " : s.charAt(i);
    }
    return out.trim();
  }

  /** v0.1.7: JSON text with DEL / C1 / U+2028 / U+2029 escaped as \uXXXX (JSON.stringify leaves
   *  them raw, which made a backup file carry invisible control characters). */
  function backupJsonText(doc) {
    return JSON.stringify(doc, null, 2)
      .replace(/[\u007f-\u009f\u2028\u2029]/g, function (ch) {
        return "\\u" + ("0000" + ch.charCodeAt(0).toString(16)).slice(-4);
      }) + "\n";
  }

  // ------------------------------------------------------------------ settings

  var DEFAULT_SETTINGS = {
    theme: "system",
    cursorSens: 100,
    scrollSens: 100,
    tapClick: true,
    naturalScroll: true,
    haptics: true,
    keepAwake: true,
    dockGlass: 50,
    cardGlass: 20
  };

  function loadJSON(key, fallback) {
    try {
      var raw = localStorage.getItem(LS + key);
      if (!raw) return fallback;
      return JSON.parse(raw);
    } catch (e) { return fallback; }
  }
  function saveJSON(key, value) {
    try { localStorage.setItem(LS + key, JSON.stringify(value)); } catch (e) {}
  }

  var settings = Object.assign({}, DEFAULT_SETTINGS, loadJSON("settings", {}));
  var conn = Object.assign({ host: "", port: 8765, token: "", connected: false, pcName: "", lastOkAt: 0, lastFailAt: 0, lastFailTag: "", serverVersion: "", serverCompat: "" }, loadJSON("conn", {}));
  var history = loadJSON("history", []);
  if (!Array.isArray(history)) history = [];
  var volume = typeof loadJSON("volume", 50) === "number" ? loadJSON("volume", 50) : 50;
  // v0.1.5: time of the last successful JSON backup export shown on the backup card.
  var lastBackupAt = Number(loadJSON("lastBackupAt", 0)) || 0;
  // v0.1.6: fingerprint of what that export carried, for the "지금과 같음" / "이후 변경됨" hint.
  var lastBackupSig = String(loadJSON("lastBackupSig", "") || "");
  var scrollMode = false;
  var dragLock = false;

  // v0.0.4: modifier lock (Remote Mouse "Shortcut Bar" benchmark) and quick chips
  // (Unified Remote custom actions benchmark). One combo is one self-contained request, so no
  // key is ever left held on the PC; clearing the lock sends release_modifiers as a sweep.
  var COMBO_MODIFIERS = ["ctrl", "shift", "alt", "win"];
  var KEY_ACTIONS = ["enter", "esc", "backspace", "delete", "tab", "space", "win", "alt_tab", "ctrl_c", "ctrl_v", "ctrl_a", "ctrl_z", "ctrl_s", "arrow_left", "arrow_up", "arrow_down", "arrow_right", "show_desktop", "copy", "paste", "f11", "ctrl_w", "ctrl_shift_t", "alt_f4", "m", "release_modifiers", "combo:shift+win+s", "combo:shift+win+left", "combo:shift+win+right", "combo:win+p"];
  var KEY_LABELS = { enter: "Enter", esc: "Esc", backspace: "Backspace", delete: "Delete", tab: "Tab", space: "Space", win: "Win", alt_tab: "Alt+Tab", ctrl_c: "Ctrl+C", ctrl_v: "Ctrl+V", ctrl_a: "Ctrl+A", ctrl_z: "Ctrl+Z", ctrl_s: "Ctrl+S", arrow_left: "←", arrow_up: "↑", arrow_down: "↓", arrow_right: "→", show_desktop: "바탕 화면 (Win+D)", copy: "복사 (Ctrl+C)", paste: "붙여넣기 (Ctrl+V)", f11: "F11 전체화면", ctrl_w: "Ctrl+W", ctrl_shift_t: "Ctrl+Shift+T", alt_f4: "Alt+F4", m: "M 음소거", release_modifiers: "수정 키 모두 해제", "combo:shift+win+s": "Win+Shift+S 캡처", "combo:shift+win+left": "Win+Shift+← 창 이동", "combo:shift+win+right": "Win+Shift+→ 창 이동", "combo:win+p": "Win+P 화면 모드" };
  // v0.1.13: one-line shortcut presets — same list, order and whitelist as Android
  // ShortcutPresets (pc-server padremote_core.parse_combo_action validates every combo).
  var SHORTCUT_PRESETS = [
    { id: "alt_tab", label: "Alt+Tab", action: "alt_tab", kind: "key" },
    { id: "capture", label: "Win+Shift+S 캡처", action: "combo:shift+win+s", kind: "key" },
    { id: "copy", label: "Ctrl+C", action: "ctrl_c", kind: "key" },
    { id: "paste", label: "Ctrl+V", action: "ctrl_v", kind: "key" },
    { id: "desktop", label: "바탕 화면", action: "show_desktop", kind: "key" },
    { id: "media_prev", label: "이전", action: "prev", kind: "media" },
    { id: "media_play", label: "재생 · 일시정지", action: "play_pause", kind: "media" },
    { id: "media_next", label: "다음", action: "next", kind: "media" },
    { id: "mon_left", label: "Win+Shift+← 창 이동", action: "combo:shift+win+left", kind: "key" },
    { id: "mon_right", label: "Win+Shift+→ 창 이동", action: "combo:shift+win+right", kind: "key" },
    { id: "screen_mode", label: "Win+P 화면 모드", action: "combo:win+p", kind: "key" }
  ];
  var MEDIA_ACTIONS = ["play_pause", "next", "prev", "stop", "mute", "vol_up", "vol_down"];
  var BASE_KEY_BY_ACTION = { enter: "enter", esc: "esc", backspace: "backspace", delete: "delete", tab: "tab", space: "space", arrow_left: "left", arrow_right: "right", arrow_up: "up", arrow_down: "down", f11: "f11", m: "m" };
  var activeMods = [];
  var MAX_CHIPS = 8;
  var urlChips = cleanUrlChips(loadJSON("urlChips", []));
  var keyChips = cleanKeyChips(loadJSON("keyChips", []));

  function cleanUrlChips(list) {
    var out = [];
    if (!Array.isArray(list)) return out;
    list.forEach(function (c) {
      if (!c || typeof c.label !== "string" || typeof c.url !== "string") return;
      var url = normalizeOpenUrl(c.url);
      if (!url || out.length >= MAX_CHIPS) return;
      var label = cutUnits(cleanLabelText(c.label), 24) || hostOf(url);
      out.push({ label: label, url: url });
    });
    return out;
  }

  function cleanKeyChips(list) {
    var out = [];
    if (!Array.isArray(list)) return out;
    list.forEach(function (c) {
      if (!c || typeof c.action !== "string" || KEY_ACTIONS.indexOf(c.action) < 0) return;
      if (out.length >= MAX_CHIPS) return;
      var label = cutUnits(cleanLabelText(c.label), 24) || KEY_LABELS[c.action] || c.action;
      out.push({ label: label, action: c.action });
    });
    return out;
  }

  function hostOf(url) {
    try { return new URL(url).hostname || cutUnits(url, 24); } catch (e) { return cutUnits(url, 24); }
  }
  // Round-trip time of the last status ping (ms), -1 when unknown / disconnected.
  var rttMs = -1;
  // v0.1.14: recent successful status RTT samples (newest last) for the typical-latency note.
  var rttSamples = [];
  var hadConnection = !!conn.connected;
  // v0.1.10: the pairing token is masked by default; one-tap recovery clears a stale error and
  // re-probes /api/ping + /api/status, then picks the clearest next step.
  var tokenRevealed = false;
  var recoveryStep = 0;
  var recoveryBusy = false;
  var REC_STEP_NONE = 0, REC_STEP_TOKEN = 1, REC_STEP_NETWORK = 2, REC_STEP_RETRY = 3, REC_STEP_OK = 4;

  function saveSettings() { saveJSON("settings", settings); renderBackupLast(); }

  /**
   * v0.1.23: a 6-digit one-time pairing code is a credential only for POST /api/pair — it is
   * never the pairing token. It must never be saved as conn.token (localStorage, backup,
   * diagnostics), so configured() / saveConn() refuse a 6-digit token outright. Codes stay text
   * ("012345" keeps its leading zero; never parsed as a number).
   */
  function isPairCode(raw) {
    var s = String(raw === null || raw === undefined ? "" : raw).trim();
    if (s.length !== PAIR_CODE_LEN) return false;
    for (var i = 0; i < s.length; i++) {
      var c = s.charAt(i);
      if (c < "0" || c > "9") return false;
    }
    return true;
  }

  /** Digits only, at most PAIR_CODE_LEN (a pasted "012 345" becomes "012345"). */
  function cleanPairCode(raw) {
    var s = String(raw === null || raw === undefined ? "" : raw);
    var out = "";
    for (var i = 0; i < s.length && out.length < PAIR_CODE_LEN; i++) {
      var c = s.charAt(i);
      if (c >= "0" && c <= "9") out += c;
    }
    return out;
  }

  function saveConn() {
    // v0.1.23: a 6-digit pairing code is never stored as the saved pairing token.
    if (isPairCode(conn.token)) { conn.token = ""; conn.connected = false; }
    saveJSON("conn", conn);
  }

  // Pairing URL from the PC: http://192.168.x.x:8765/?token=...
  (function takeTokenFromUrl() {
    try {
      var params = new URLSearchParams(location.search);
      var t = params.get("token");
      // v0.1.38 audit: a pairing link can carry the token in the fragment too (#token=…).
      // parsePairingLink already accepts that form, so a direct browser open takes the token
      // the same way and strips it from the address bar / browser history.
      var hashText = location.hash ? String(location.hash) : "";
      var hashToken = hashText.indexOf("#token=") === 0;
      if (!t && hashToken) {
        var frag = hashText.slice(7);
        try { t = decodeURIComponent(frag); } catch (e) { t = frag; }
      }
      var lh = location.hostname || "";
      // v0.1.38 audit: an empty location.port means the origin's default port (80 / 443), not
      // 8765 — a pairing link opened on a default-port server used to save port 8765.
      var lp = Number(location.port);
      if (!(lp >= 1 && lp <= 65535)) {
        var lproto = String(location.protocol || "");
        lp = lproto === "https:" ? 443 : (lproto === "http:" || lproto === "" ? 80 : 8765);
      }
      var cleanUrl = false;
      if (t && isPairCode(t)) {
        // v0.1.23: a 6-digit code in the URL is a one-time pairing code, not a pairing token —
        // route it to the code field (boot() exchanges it at POST /api/pair) and never save it
        // as conn.token.
        if (lh) { conn.host = lh; conn.port = lp; }
        var pairField = $("pairCodeInput");
        if (pairField) pairField.value = cleanPairCode(t);
        cleanUrl = true;
      } else if (t && isUsablePairToken(t)) {
        conn.token = t.trim();
        // The PWA is served by the PC itself: its origin is the PC address. Without this the
        // first scan on an iPhone saved the token but left host empty, so every tap asked for
        // connection details first.
        if (lh) { conn.host = lh; conn.port = lp; }
        conn.connected = true;
        conn.error = "";
        saveConn();
        cleanUrl = true;
      } else {
        if (!conn.host && lh) {
          conn.host = lh;
          conn.port = lp;
          saveConn();
        }
        // v0.1.38 audit: a fragment token that is not a usable value is still stripped from
        // the address bar instead of lingering in the URL / history.
        // v0.1.38 audit: a token in the pairing URL that is not 16..128 URL/header-safe
        // characters (e.g. a link cut in the middle, a newline or space, a non-ASCII copy) is
        // never saved as conn.token — it would make every request fail after the token had
        // already been removed from the address bar. Keep the existing connection and strip it.
        if (t || hashToken) cleanUrl = true;
      }
      // v0.1.30 audit: the local clipboard-history array shadows the global `history` object in
      // this scope, so `history.replaceState` threw (swallowed below) and the secret token/code
      // stayed in the address bar and browser history. Use window.history explicitly.
      if (cleanUrl && window.history && typeof window.history.replaceState === "function") {
        window.history.replaceState(null, "", location.pathname);
      }
    } catch (e) {}
  })();

  /**
   * v0.1.2: a newly issued PC server token (the config was regenerated, or the user opened the
   * new pairing link in another tab) is written to localStorage by that tab. This tab adopts
   * token/host/port when it becomes visible again, so the old tab does not stay stuck on 401.
   */
  function adoptStoredConnection() {
    try {
      var raw = localStorage.getItem(LS + "conn");
      if (!raw) return;
      var stored = JSON.parse(raw);
      if (!stored || typeof stored !== "object") return;
      var t = typeof stored.token === "string" ? stored.token : conn.token;
      // v0.1.23: a 6-digit pairing code is never adopted as the saved token — keep the token this
      // tab already holds instead of wiping it with a value that can only be a code.
      if (isPairCode(t)) t = conn.token;
      var h = typeof stored.host === "string" ? stored.host : conn.host;
      var p = Number(stored.port);
      if (!(p >= 1 && p <= 65535)) p = conn.port;
      if (t !== conn.token || h !== conn.host || p !== conn.port) {
        conn.token = t;
        conn.host = h;
        conn.port = p;
        conn.error = "";
        fillConnInputs();
        // v0.1.4: repaint the badge / captions with the adopted details right away.
        renderConnUI();
      }
    } catch (e) {}
  }

  // ------------------------------------------------------------------ theme + glass

  var media = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;

  function effectiveDark() {
    if (settings.theme === "dark") return true;
    if (settings.theme === "light") return false;
    return !!(media && media.matches);
  }

  function applyTheme() {
    var dark = effectiveDark();
    document.documentElement.setAttribute("data-theme", dark ? "dark" : "light");
    var btn = $("themeBtn");
    if (btn) {
      btn.textContent = dark ? "☀" : "☾";
      btn.setAttribute("aria-label", dark ? "라이트 테마로 전환" : "다크 테마로 전환");
    }
    $$("#themeChoices .choice").forEach(function (b) {
      var on = b.getAttribute("data-theme-choice") === settings.theme;
      b.classList.toggle("is-selected", on);
      // v0.1.8: the visual .is-selected fill alone was invisible to screen readers; the
      // pressed state is now exposed as aria-pressed (VoiceOver / TalkBack "선택됨").
      b.setAttribute("aria-pressed", on ? "true" : "false");
    });
    var auto = document.querySelector('.choice[data-theme-choice="system"]');
    if (auto) {
      auto.classList.toggle("is-selected", settings.theme === "system");
      auto.setAttribute("aria-pressed", settings.theme === "system" ? "true" : "false");
    }
    // v0.1.9: update EVERY theme-color meta (the light-media and dark-media tags). Updating
    // only the first one left the dark-media tag at #0E1014, so choosing 라이트 while the phone is
    // in dark mode still painted a dark toolbar/status bar.
    var metas = document.querySelectorAll('meta[name="theme-color"]');
    for (var mi = 0; mi < metas.length; mi++) {
      metas[mi].setAttribute("content", dark ? "#000000" : "#FFFFFF");
    }
    updateSettingsSubtitles();
  }

  function applyGlass() {
    var root = document.documentElement.style;
    root.setProperty("--dock-alpha", String(Math.max(0, 1 - settings.dockGlass / 100)));
    root.setProperty("--card-alpha", String(Math.max(0, 1 - settings.cardGlass / 100)));
    $("dockGlassVal").textContent = settings.dockGlass + "%";
    $("cardGlassVal").textContent = settings.cardGlass + "%";
    $("dockGlass").value = settings.dockGlass;
    $("cardGlass").value = settings.cardGlass;
    updateRangeFill($("dockGlass"));
    updateRangeFill($("cardGlass"));
    updateSettingsSubtitles();
  }

  function updateRangeFill(el) {
    if (!el) return;
    var min = Number(el.min || 0), max = Number(el.max || 100), v = Number(el.value);
    var pct = max > min ? ((v - min) / (max - min)) * 100 : 0;
    el.style.setProperty("--fill", pct + "%");
  }

  // ------------------------------------------------------------------ toast

  var toastTimer = null;
  function toast(text, ms) {
    var el = $("toast");
    if (!el || !text) return;
    el.textContent = text;
    el.hidden = false;
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.hidden = true; }, ms || 2200);
  }

  function haptic(ms) {
    if (!settings.haptics) return;
    try { if (navigator.vibrate) navigator.vibrate(ms); } catch (e) {}
  }

  // ------------------------------------------------------------------ connection state + API

  var ERRORS = {
    unauthorized: "토큰이 올바르지 않음",
    not_found: "PC 서버 버전이 다름",
    timeout: "PC 응답 시간 초과",
    network: "PC 서버에 연결할 수 없음",
    unsupported_platform: "이 PC에서는 입력 제어를 지원하지 않아요",
    too_many_attempts: "시도가 너무 많아요 — 잠시 후 다시 시도하세요"
  };

  function errorText(status, data, fallback) {
    if (data && data.error && ERRORS[data.error]) return ERRORS[data.error];
    if (data && data.error === "confirmation_required") return "확인 후에만 실행할 수 있어요";
    if (data && data.error === "invalid_url_scheme") return "http:// 또는 https:// 주소만 PC에서 열 수 있어요";
    if (fallback) return fallback;
    if (status === 401) return ERRORS.unauthorized;
    if (status === 404) return ERRORS.not_found;
    return "PC 서버 오류 (" + status + ")";
  }

  function connStatus() {
    if (conn.connected) return "on";
    if (conn.error) return "off";
    return "unknown";
  }

  function statusLabel() {
    var s = connStatus();
    if (s === "on") return rttMs >= 0 ? "연결됨 · " + rttMs + "ms" : "연결됨";
    // v0.1.2: a rejected token (e.g. the PC server was re-issued a new token) is named in the
    // badge itself, like the Android app, instead of the generic disconnected text.
    if (s === "off" && conn.error === "unauthorized") return "토큰 확인 필요";
    return s === "off" ? "연결 안 됨" : "미확인";
  }

  // ------------------------------------------------------------------ connection quality (v0.1.14)
  // Same rules as Android's ConnectionQuality (pure Java): 0–40ms 양호, 41–120ms 보통, 121ms+ 느림.
  // A negative RTT says 측정 중… (never invents a number), a failure shows the likely cause, and
  // the last five RTT samples give a typical value (median) to flag "평소보다 느림" spikes — the
  // RustDesk quality monitor / Remotle "delay … typically" benchmark.
  var QUALITY_GOOD_MAX_MS = 40, QUALITY_FAIR_MAX_MS = 120, QUALITY_MAX_SAMPLES = 5;
  var QUALITY_MIN_BASELINE = 2, QUALITY_SPIKE_MIN_DELTA_MS = 40;

  function qualityBucket(ms) {
    var n = Number(ms);
    if (typeof ms !== "number" || !isFinite(n) || n < 0) return "unknown";
    if (n <= QUALITY_GOOD_MAX_MS) return "good";
    if (n <= QUALITY_FAIR_MAX_MS) return "fair";
    return "slow";
  }

  function qualityLabel(ms) {
    var b = qualityBucket(ms);
    return b === "good" ? "양호" : b === "fair" ? "보통" : b === "slow" ? "느림" : "측정 안 됨";
  }

  function qualitySummary(ms) {
    var n = Number(ms);
    if (typeof ms !== "number" || !isFinite(n) || n < 0) return "측정 중…";
    n = Math.min(60000, Math.round(n));
    return n + "ms · " + qualityLabel(n);
  }

  // v0.1.15: only real numbers are samples — Number(null) / Number("") / Number(false) used to
  // turn a missing value into a valid 0 ms (or 1 ms) sample, unlike Android which drops nulls.
  function qualityValidSamples(samples) {
    var out = [];
    if (!samples || !samples.length) return out;
    for (var i = 0; i < samples.length; i++) {
      var raw = samples[i];
      var n = Number(raw);
      if (typeof raw !== "number" || !isFinite(n) || n < 0) continue;
      out.push(Math.min(60000, Math.round(n)));
    }
    return out;
  }

  /** Lowest valid sample, or -1 when there is none. */
  function qualityMin(samples) {
    var valid = qualityValidSamples(samples);
    if (!valid.length) return -1;
    var min = valid[0];
    for (var i = 1; i < valid.length; i++) if (valid[i] < min) min = valid[i];
    return min;
  }

  /** Highest valid sample, or -1 when there is none. */
  function qualityMax(samples) {
    var valid = qualityValidSamples(samples);
    if (!valid.length) return -1;
    var max = valid[0];
    for (var i = 1; i < valid.length; i++) if (valid[i] > max) max = valid[i];
    return max;
  }

  /**
   * v0.1.15: latency spread — mean absolute change between consecutive valid samples, rounded
   * to ms (Remotle connection stats "Jitter — how much the delay varies"); -1 below 2 samples.
   * Same rule as Android ConnectionQuality.jitterMs.
   */
  function qualityJitter(samples) {
    var valid = qualityValidSamples(samples);
    if (valid.length < QUALITY_MIN_BASELINE) return -1;
    var sum = 0;
    for (var i = 1; i < valid.length; i++) sum += Math.abs(valid[i] - valid[i - 1]);
    return Math.round(sum / (valid.length - 1));
  }

  /** Lower median of the valid samples, or -1 with fewer than 2 samples. */
  function qualityTypical(samples) {
    var valid = qualityValidSamples(samples);
    if (valid.length < QUALITY_MIN_BASELINE) return -1;
    valid.sort(function (a, b) { return a - b; });
    return valid[(valid.length - 1) >> 1];
  }

  function qualitySlowerThanUsual(ms, samples) {
    if (typeof ms !== "number") return false;
    var n = Number(ms);
    var typical = qualityTypical(samples);
    if (!isFinite(n) || n < 0 || typical < 0) return false;
    return n >= typical * 2 && n - typical >= QUALITY_SPIKE_MIN_DELTA_MS;
  }

  /**
   * v0.1.15: typical note with the recent sample spread, jitter and count —
   * "평소 12ms (8~19ms · 흔들림 3ms · 표본 5개)" or "평소보다 느림 (평소 12ms · …)"; "" below 2 samples.
   */
  function qualityBaselineNote(ms, samples) {
    var typical = qualityTypical(samples);
    if (typical < 0) return "";
    var min = qualityMin(samples);
    var max = qualityMax(samples);
    var jitter = qualityJitter(samples);
    if (jitter < 0) jitter = 0;
    var count = qualityValidSamples(samples).length;
    var head = qualitySlowerThanUsual(ms, samples) ? "평소보다 느림 (평소 " + typical + "ms · " : "평소 " + typical + "ms (";
    return head + min + "~" + max + "ms · 흔들림 " + jitter + "ms · 표본 " + count + "개)";
  }

  function qualityConnectedLine(ms, samples) {
    var base = qualitySummary(ms);
    var note = qualityBaselineNote(ms, samples);
    return note ? base + " · " + note : base;
  }

  /** Failure cause hint from the last error tag (token / timeout / refused / host / http / network). */
  function qualityHint(tag) {
    var t = String(tag === null || tag === undefined ? "" : tag).toLowerCase().replace(/[^a-z0-9_-]/g, "");
    if (t === "unauthorized") return "토큰이 올바르지 않음 — 새 토큰 입력";
    if (t === "timeout") return "응답 없음 — PC 절전·방화벽·같은 Wi‑Fi 확인";
    if (t === "refused") return "연결 거부 — PC 서버 실행·방화벽 확인";
    if (t === "unknown_host") return "PC 주소를 찾을 수 없음 — IP·같은 Wi‑Fi 확인";
    if (t === "http" || t.indexOf("http") === 0 || t.indexOf("too_many") >= 0) return "PC 서버 오류 — 잠시 후 재시도";
    return "연결할 수 없음 — 같은 Wi‑Fi·PC 절전·방화벽 확인";
  }

  function qualityLine(connected, ms, samples, tag) {
    return connected ? qualityConnectedLine(ms, samples) : qualityHint(tag);
  }

  /** Appends one successful RTT sample, keeping the last QUALITY_MAX_SAMPLES valid samples. */
  function recordRttSample(ms) {
    if (typeof ms !== "number") return;
    var n = Number(ms);
    if (!isFinite(n) || n < 0) return;
    rttSamples = qualityValidSamples(rttSamples.concat([Math.min(60000, Math.round(n))]));
    while (rttSamples.length > QUALITY_MAX_SAMPLES) rttSamples.shift();
  }

  function paintPill(el, label, state) {
    if (!el) return;
    var span = el.querySelector("span:last-child");
    if (span) span.textContent = label;
    el.classList.toggle("is-on", state === "on");
    el.classList.toggle("is-off", state === "off");
  }

  function renderConnUI() {
    var state = connStatus();
    var label = statusLabel();
    paintPill($("padBadgePill"), label, state);
    paintPill($("connBadgePill"), label, state);
    var port = conn.port || 8765;
    var addr = conn.host ? conn.host + ":" + port : "";
    var sub = state === "on"
      ? (conn.pcName ? "PC: " + conn.pcName + (addr ? " · " + addr : "") : addr)
      : (state === "off" && conn.error === "unauthorized"
          ? "토큰이 올바르지 않음 — 눌러서 연결 설정 열기"
          : (state === "off" && configured() ? "다시 연결 시도 중…" : "눌러서 연결 설정 열기"));
    $("padBadgeSub").textContent = sub || "눌러서 연결 설정 열기";
    $("padHint").textContent = state === "on" ? "손가락으로 움직이세요" : "먼저 연결 · 설정에서 PC를 연결하세요";
    // v0.1.14: one-line connection quality / failure hint + quick reconnect on the trackpad page.
    // Hidden after a manual disconnect (not connected, no error tag) so it never claims a failure
    // the user did not have.
    var qTag = conn.error || conn.lastFailTag || "";
    var q = configured() && (state === "on" || qTag) ? qualityLine(state === "on", rttMs, rttSamples, qTag) : "";
    if ($("padQuality")) { $("padQuality").textContent = q; $("padQuality").hidden = !q; }
    if ($("padQualityRow")) $("padQualityRow").hidden = !q;
    if ($("connQuality")) { $("connQuality").textContent = q; $("connQuality").hidden = !q; }
    if ($("padQuickRetry")) {
      var showQuickRetry = configured() && state !== "on" && !!qTag;
      $("padQuickRetry").hidden = !showQuickRetry;
      $("padQuickRetry").disabled = recoveryBusy;
      $("padQuickRetry").textContent = recoveryBusy ? "복구 확인 중…" : "빠른 재연결";
    }
    renderConnLast();
    renderLastConnected();
    renderRecovery();
    renderServerCompat();
    renderBackupLast();
    updateSettingsSubtitles();
    updateKeepAwake();
  }

  // ------------------------------------------------------------------ screen wake lock (v0.1.17)
  // KDE Connect "Keep screen on while using the presenter plugin" benchmark: while this
  // phone/tablet is actually connected to the PC, keep the screen awake so the trackpad is
  // ready; release it on disconnect, when the tab is hidden, or when the toggle is off. Uses
  // the standard Screen Wake Lock API (no extra permission) and silently no-ops on browsers
  // that do not support it.
  var wakeLockSentinel = null;
  var wakeLockPending = false;

  function keepAwakeWanted() {
    return !!settings.keepAwake && configured() && !!conn.connected && !document.hidden;
  }

  function releaseWakeLock() {
    var sentinel = wakeLockSentinel;
    wakeLockSentinel = null;
    if (sentinel && typeof sentinel.release === "function") {
      try {
        var r = sentinel.release();
        if (r && typeof r.catch === "function") r.catch(function () {});
      } catch (e) {}
    }
  }

  function updateKeepAwake() {
    var want = keepAwakeWanted();
    if (!want) { releaseWakeLock(); return; }
    if (wakeLockSentinel || wakeLockPending) return;
    if (typeof navigator === "undefined" || !navigator.wakeLock || typeof navigator.wakeLock.request !== "function") return;
    wakeLockPending = true;
    try {
      var p = navigator.wakeLock.request("screen");
      if (p && typeof p.then === "function") {
        p.then(function (sentinel) {
          wakeLockPending = false;
          wakeLockSentinel = sentinel || null;
          if (!keepAwakeWanted()) releaseWakeLock();
        }, function () { wakeLockPending = false; wakeLockSentinel = null; });
      } else {
        wakeLockPending = false;
        wakeLockSentinel = p || null;
      }
    } catch (e) { wakeLockPending = false; wakeLockSentinel = null; }
  }


  // ------------------------------------------------------------------ server compatibility (v0.0.6)
  // GET /api/ping reports serverVersion / apiVersion / capabilities. A 0.0.5 PC server answers
  // 405 and its /api/status only has "version" — both mean the PC server should be updated.

  var MIN_SERVER_COMPAT = "0.0.6";

  function compareServerVersions(a, b) {
    var pa = String(a || "").replace(/^v/i, "").split("-")[0].split("+")[0].split(".");
    var pb = String(b || "").replace(/^v/i, "").split("-")[0].split("+")[0].split(".");
    for (var i = 0; i < Math.max(pa.length, pb.length); i++) {
      var na = parseInt(pa[i] || "0", 10) || 0;
      var nb = parseInt(pb[i] || "0", 10) || 0;
      if (na !== nb) return na < nb ? -1 : 1;
    }
    return 0;
  }

  function setServerCompat(version, state) {
    var v = version || "";
    var st = state || "";
    var changed = conn.serverVersion !== v || conn.serverCompat !== st;
    conn.serverVersion = v;
    conn.serverCompat = st;
    if (changed) saveConn();
    renderServerCompat();
  }

  function renderServerCompat() {
    var el = $("serverCompat");
    if (!el) return;
    var outdated = conn.serverCompat === "outdated" || conn.serverCompat === "unknown";
    if (!outdated) { el.hidden = true; el.textContent = ""; return; }
    el.textContent = "PC 서버가 v" + (conn.serverVersion || "?") + "이에요. 이 앱은 v" + MIN_SERVER_COMPAT +
      " 이상 서버의 기능 플래그(GET /api/ping)를 사용해요. PC에서 새 padremote-pc-server.zip으로 서버를 업데이트하세요.";
    el.hidden = false;
  }

  // v0.1.15: a server version must contain a digit and use release-tag characters only
  // (parity with Android AppUpdater.isVersionToken — "v", "vv", "v-", "v." are not versions).
  function isServerVersionToken(v) {
    var s = String(v === null || v === undefined ? "" : v).trim();
    if (!s || s.length > 65 || !/^[vV]?[0-9A-Za-z._+-]+$/.test(s)) return false;
    return /[0-9]/.test(s.replace(/^[vV]/, ""));
  }

  function noteServerVersion(data) {
    if (!data || typeof data !== "object") return;
    var sv = String(data.serverVersion || data.version || "").trim();
    if (sv && !isServerVersionToken(sv)) sv = "";
    if (sv) sv = sv.replace(/^[vV]/, "");
    if (!sv) { if (!conn.serverCompat) setServerCompat("", "unknown"); return; }
    setServerCompat(sv, compareServerVersions(sv, MIN_SERVER_COMPAT) < 0 ? "outdated" : "ok");
  }

  /** One GET /api/ping probe: 200 = new server with flags, 405/404 = older server (not an error). */
  function probeServerCompat() {
    if (!configured()) return;
    try {
      fetch("/api/ping", { headers: { "X-PadRemote-Token": conn.token }, cache: "no-store" })
        .then(function (res) {
          return res.json().catch(function () { return {}; }).then(function (d) { return { status: res.status, data: d }; });
        })
        .then(function (r) {
          if (r.status === 200 && r.data && r.data.ok) {
            noteServerVersion(r.data);
          } else if (r.status === 405 || r.status === 404) {
            setServerCompat(conn.serverVersion || "?", "outdated");
          }
        })
        .catch(function () {});
    } catch (e) {}
  }

  // v0.0.4: "last successful connection" time (per saved PC) shown in the connection card.
  function relTime(ts) {
    if (!ts) return "";
    var sec = Math.max(0, Math.round((Date.now() - ts) / 1000));
    if (sec < 60) return "방금 전";
    var min = Math.round(sec / 60);
    if (min < 60) return min + "분 전";
    var hr = Math.round(min / 60);
    if (hr < 24) return hr + "시간 전";
    return Math.round(hr / 24) + "일 전";
  }

  function clockText(ts) {
    try {
      var d = new Date(ts);
      return (d.getHours() < 10 ? "0" : "") + d.getHours() + ":" + (d.getMinutes() < 10 ? "0" : "") + d.getMinutes();
    } catch (e) { return ""; }
  }

  function renderConnLast() {
    var el = $("connLast");
    if (!el) return;
    if (conn.lastOkAt) {
      // v0.1.3: the PC server version recorded by /api/status or /api/ping is shown with the
      // last success, so the connection card tells which server build a PC is running.
      var ver = diagOneLine(conn.serverVersion, 24).replace(/^v/i, "");
      el.textContent = "마지막 성공: " + relTime(conn.lastOkAt) + " (" + clockText(conn.lastOkAt) + ")" + (ver ? " · v" + ver : "");
    } else if (conn.lastFailAt) {
      el.textContent = "아직 성공 기록이 없어요. 마지막 시도 실패: " + relTime(conn.lastFailAt);
    } else {
      el.textContent = "아직 연결 기록이 없어요.";
    }
  }

  // ------------------------------------------------------------------ last connection + one-tap recovery (v0.1.10)

  /** Clean last-success stamp: "마지막 연결 · 오늘 01:20" / "어제 23:10" / "12월 25일 01:20" / "연결 기록 없음". */
  function lastConnectedText(nowMs, lastOkMs) {
    if (!(lastOkMs > 0)) return "연결 기록 없음";
    var now = new Date(nowMs);
    var then = new Date(lastOkMs);
    if (!isFinite(then.getTime()) || !isFinite(now.getTime())) return "연결 기록 없음";
    function p2(n) { return (n < 10 ? "0" : "") + n; }
    function hm(d) { return p2(d.getHours()) + ":" + p2(d.getMinutes()); }
    // v0.1.11: compare calendar days in UTC built from the local Y/M/D — subtracting local
    // midnights and dividing by 24h was off by one on a 23h/25h DST changeover day.
    var today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate());
    var day = Date.UTC(then.getFullYear(), then.getMonth(), then.getDate());
    var diff = Math.round((today - day) / 86400000);
    if (diff === 0) return "마지막 연결 · 오늘 " + hm(then);
    if (diff === 1) return "마지막 연결 · 어제 " + hm(then);
    return "마지막 연결 · " + (then.getMonth() + 1) + "월 " + then.getDate() + "일 " + hm(then);
  }

  function renderLastConnected() {
    var el = $("connLastConnected");
    if (!el) return;
    el.textContent = lastConnectedText(Date.now(), conn.lastOkAt || 0);
  }

  /** Same outcomes as Android's ConnectionRecovery: token / network (same Wi‑Fi · firewall) / retry. */
  function recoveryPlan(errorTag, step) {
    var tag = String(errorTag || "").toLowerCase();
    var s = (step && step !== REC_STEP_NONE)
      ? step
      : (tag === "unauthorized" ? REC_STEP_TOKEN
        : (tag === "http" || tag === "too_many" || tag.indexOf("http_") === 0 ? REC_STEP_RETRY : REC_STEP_NETWORK));
    if (s === REC_STEP_TOKEN) {
      return {
        step: s,
        title: "토큰 확인 필요",
        body: "PC 서버 토큰이 바뀌었어요. PC 서버 화면의 새 토큰을 붙여넣고 원터치 복구를 다시 눌러 주세요."
      };
    }
    if (s === REC_STEP_RETRY) {
      return {
        step: s,
        title: "서버 응답 이상",
        body: "PC 서버가 응답했지만 오류를 돌려줬어요. 잠시 후 원터치 복구를 다시 시도하세요."
      };
    }
    return {
      step: s,
      title: "같은 Wi‑Fi · 방화벽 확인",
      body: "PC가 켜져 있고 휴대폰과 같은 Wi‑Fi인지 확인하세요. Windows 방화벽에서 개인 네트워크의 서버 포트를 허용해야 해요."
    };
  }

  function renderRecovery() {
    var box = $("recoveryBox");
    if (!box) return;
    var show = recoveryBusy || (!conn.connected && !!conn.error && configured());
    if (!show) { box.hidden = true; return; }
    var plan = recoveryPlan(conn.error || conn.lastFailTag || "", recoveryStep);
    $("recoveryTitle").textContent = plan.title;
    $("recoveryBody").textContent = plan.body;
    var btn = $("oneTapRecover");
    btn.textContent = recoveryBusy ? "복구 확인 중…" : "원터치 복구";
    btn.disabled = recoveryBusy;
    // PWA stores no MAC, so Wake-on-LAN is the Android app's job (the text still names same Wi‑Fi/firewall).
    if ($("recoveryWol")) $("recoveryWol").hidden = true;
    box.hidden = false;
  }

  /** One raw probe (/api/ping or /api/status) that never changes connection state by itself. */
  function recoveryProbe(path, token) {
    return new Promise(function (resolve) {
      var ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
      var timer = ctrl ? setTimeout(function () { ctrl.abort(); }, 3500) : null;
      // v0.1.15: the probe times itself (fetch + JSON only) — the caller no longer wraps the
      // promise in its own timer, which also counted the callback / scheduling delay.
      var t0 = (window.performance && performance.now) ? performance.now() : Date.now();
      function finish(r) {
        if (timer) clearTimeout(timer);
        r.ms = Math.max(0, Math.round(((window.performance && performance.now) ? performance.now() : Date.now()) - t0));
        resolve(r);
      }
      try {
        fetch(path, { headers: { "X-PadRemote-Token": token }, cache: "no-store", signal: ctrl ? ctrl.signal : undefined })
          .then(function (res) {
            return res.json().catch(function () { return {}; }).then(function (d) {
              finish({ status: res.status, data: d || {}, ok: !!res.ok });
            });
          })
          .catch(function (err) {
            finish({ status: 0, data: {}, ok: false, transport: true, tag: (err && err.name === "AbortError") ? "timeout" : "network" });
          });
      } catch (e) {
        finish({ status: 0, data: {}, ok: false, transport: true, tag: "network" });
      }
    });
  }

  /**
   * v0.1.10 원터치 복구: clears the stale transient error and retry backoff, checks
   * GET /api/ping then GET /api/status, and presents the clearest next step.
   */
  function runOneTapRecovery() {
    if (recoveryBusy) return;
    var t = readConnInputs();
    if (!t) { toast(portInputErrorText()); return; }
    if (!t.host) { toast("PC IP 주소를 확인하세요."); return; }
    if (!t.token) { toast("페어링 토큰을 입력하세요. PC 서버 화면에서 확인할 수 있어요."); return; }
    conn.host = t.host; conn.port = t.port; conn.token = t.token;
    conn.error = ""; conn.lastFailTag = "";
    saveConn();
    fillConnInputs();
    // Clear the stale transient error / retry backoff and stop background polling while probing.
    pingDelay = PING_MS;
    stopPing();
    pingSeq++;
    pingBusy = false;
    recoveryBusy = true;
    recoveryStep = REC_STEP_NONE;
    renderRecovery();
    recoveryProbe("/api/ping", conn.token).then(function (p) {
      // v0.1.15: the /api/status round trip is timed by recoveryProbe itself (status.ms) —
      // still only that one request, never the /api/ping before it.
      return recoveryProbe("/api/status", conn.token).then(function (s) {
        return { ping: p, status: s, statusMs: Math.max(0, Math.round(Number(s.ms) || 0)) };
      });
    }).then(function (res) {
      var ping = res.ping;
      var status = res.status;
      recoveryBusy = false;
      var statusOk = !!(status.ok && status.data && status.data.ok);
      var step;
      if (statusOk) step = REC_STEP_OK;
      else if (!status.transport && status.status === 401) step = REC_STEP_TOKEN;
      else if (!status.transport && status.status >= 400) step = REC_STEP_RETRY;
      else step = REC_STEP_NETWORK;
      recoveryStep = step;
      if (step === REC_STEP_OK) {
        setConnState(true, "", status.data.name || "");
        noteServerVersion(status.data);
        probeServerCompat();
        rttMs = Math.max(0, Math.round(res.statusMs));
        recordRttSample(rttMs);
        pingDelay = PING_MS;
        hadConnection = true;
        toast("다시 연결됐어요");
        renderConnUI();
        if (!document.hidden) scheduleNextPing(PING_MS);
        return;
      }
      var tag;
      if (status.transport) tag = status.tag || "network";
      else if (status.status === 401) tag = "unauthorized";
      else tag = (status.data && status.data.error) || ("http_" + status.status);
      setConnState(false, tag);
      rttMs = -1;
      renderConnUI();
      if (step === REC_STEP_TOKEN) {
        toast("토큰 확인 필요");
        var ti = $("tokenInput");
        if (ti) { try { ti.focus(); } catch (e) {} }
      } else {
        toast("아직 연결되지 않았어요 — 안내를 확인하세요");
      }
    });
  }

  function setConnState(ok, errorTag, pcName) {
    var changed = false;
    if (ok) {
      if (pcName && pcName !== conn.pcName) { conn.pcName = pcName; changed = true; }
      if (!conn.connected) { conn.connected = true; changed = true; }
      if (conn.error) { conn.error = ""; changed = true; }
      var now = Date.now();
      if (!conn.lastOkAt || now - conn.lastOkAt >= 30000) { conn.lastOkAt = now; changed = true; }
      else conn.lastOkAt = now;
      if (conn.lastFailTag) { conn.lastFailTag = ""; changed = true; }
      // v0.1.10: a successful round trip is the recovery outcome — clear the failure plan.
      if (recoveryStep !== REC_STEP_NONE) { recoveryStep = REC_STEP_NONE; changed = true; }
    } else {
      if (conn.error !== errorTag) { conn.error = errorTag; changed = true; }
      if (conn.connected) { conn.connected = false; changed = true; }
      conn.lastFailAt = Date.now();
      if (conn.lastFailTag !== errorTag) { conn.lastFailTag = errorTag; changed = true; }
    }
    if (changed) { saveConn(); renderConnUI(); }
  }

  function configured() {
    // v0.1.23: a 6-digit pairing code is not a configured token (it is exchanged at /api/pair).
    return !!(conn.host && conn.token && !isPairCode(conn.token));
  }

  function api(path, body, silent) {
    if (!configured()) {
      if (!silent) toast("PC 연결 정보를 먼저 입력하세요");
      return Promise.resolve({ ok: false, status: 0, error: "not_configured" });
    }
    if (!conn.connected && !silent) {
      // Allow the first status check / reconnect from a control press, but say why for real actions.
      if (path !== "/api/status") {
        toast("PC에 연결되어 있지 않아요. 연결 · 설정에서 연결하세요.");
        return Promise.resolve({ ok: false, status: 0, error: "not_connected" });
      }
    }
    var ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
    var timer = ctrl ? setTimeout(function () { ctrl.abort(); }, 3500) : null;
    // v0.1.15: time the round trip inside api() itself — fetch + response JSON only, before any
    // state save / DOM render — so callers get the real RTT from r.ms instead of measuring from
    // before the call to inside their own .then (which used to include the UI work).
    var t0 = (window.performance && performance.now) ? performance.now() : Date.now();
    var opts = {
      method: body === undefined ? "GET" : "POST",
      headers: { "X-PadRemote-Token": conn.token },
      cache: "no-store",
      signal: ctrl ? ctrl.signal : undefined
    };
    if (body !== undefined) {
      opts.headers["Content-Type"] = "application/json";
      opts.body = JSON.stringify(body);
      // Keep the last small request (e.g. "release drag lock" when the tab is hidden) alive
      // even if the page is being backgrounded right now.
      if (opts.body.length < 60000) opts.keepalive = true;
    }
    return fetch(path, opts).then(function (res) {
      return res.json().catch(function () { return {}; }).then(function (data) {
        var rtt = Math.max(0, Math.round(((window.performance && performance.now) ? performance.now() : Date.now()) - t0));
        if (timer) clearTimeout(timer);
        if (!res.ok || !data || !data.ok) {
          var tag = (data && data.error) || ("http_" + res.status);
          setConnState(false, res.status === 401 ? "unauthorized" : tag);
          if (!silent) toast(errorText(res.status, data));
          return { ok: false, status: res.status, data: data, ms: rtt };
        }
        setConnState(true, "", data.name || "");
        if (path === "/api/status" || path === "/api/ping") noteServerVersion(data);
        // v0.1.1: a drag-lock release that failed while the PC was unreachable is retried now
        // that a request got through again (the button-up request itself never recurses).
        if (buttonUpPending && !dragLock && path !== "/api/mouse/button") sendButtonUp(true);
        // v0.1.4: a modifier sweep that failed while the PC was unreachable is retried on the
        // next successful request (the sweep itself is /api/key and never recurses).
        if (modsSweepPending && path !== "/api/key") sendModSweep(true);
        // Any successful call proves the PC is awake: reset the backoff and keep the ping chain
        // alive (e.g. right after the user fixed the token and pressed Connect).
        pingDelay = PING_MS;
        if (!pingBusy && !document.hidden && configured()) {
          scheduleNextPing(PING_MS);
        }
        return { ok: true, status: res.status, data: data, ms: rtt };
      });
    }).catch(function (err) {
      if (timer) clearTimeout(timer);
      var tag = err && err.name === "AbortError" ? "timeout" : "network";
      setConnState(false, tag);
      if (!silent) toast(ERRORS[tag]);
      return { ok: false, status: 0, error: tag };
    });
  }

  // ------------------------------------------------------------------ latency ping + auto-reconnect

  // v0.0.3: exponential backoff while the PC is asleep (6s → 12s → 24s → 48s → 60s max) instead
  // of hammering the LAN every 6s, and no polling at all while the tab is hidden — the
  // visibilitychange handler restarts the ping the moment the screen wakes up.
  var PING_MS = 6000;
  var PING_MAX_MS = 60000;
  var pingDelay = PING_MS;
  var pingTimer = null;
  var pingBusy = false;
  // v0.1.4: a ping result from before a background/resume cycle is stale and dropped; a ping
  // frozen while the tab was hidden must not keep pingBusy true forever.
  var pingSeq = 0;

  function stopPing() {
    if (pingTimer) { clearTimeout(pingTimer); pingTimer = null; }
  }

  function scheduleNextPing(ms) {
    stopPing();
    pingTimer = setTimeout(function () { pingTimer = null; pingNow(); }, ms);
  }

  function pingNow() {
    if (pingBusy || !configured() || document.hidden) return;
    if (conn.error === "unauthorized") { scheduleNextPing(PING_MAX_MS); return; }
    pingBusy = true;
    var gen = pingSeq;
    var wasOn = connStatus() === "on";
    api("/api/status", undefined, true).then(function (r) {
      if (gen !== pingSeq) return; // v0.1.4: stale ping from before hide / resume
      pingBusy = false;
      if (r.ok) {
        // v0.1.15: the round trip comes from api() (r.ms: fetch + JSON only, no UI work).
        rttMs = Math.max(0, Math.round(Number(r.ms) || 0));
        recordRttSample(rttMs);
        pingDelay = PING_MS;
        if (hadConnection && !wasOn && conn.connected) toast("PC에 다시 연결됐어요.");
        hadConnection = true;
      } else {
        rttMs = -1;
        pingDelay = Math.min(PING_MAX_MS, pingDelay * 2);
      }
      renderConnUI();
      if (document.hidden) return;
      scheduleNextPing(conn.error === "unauthorized" ? PING_MAX_MS : pingDelay);
    });
  }

  function startPing() {
    pingDelay = PING_MS;
    stopPing();
    pingNow();
  }

  document.addEventListener("visibilitychange", function () {
    if (document.hidden) {
      // v0.0.4: leaving the screen must not leave the PC's left button held down (drag lock)
      // or a modifier lock armed. Release both, then stop polling while hidden.
      // v0.1.2: also drop an in-progress finger/mouse gesture — if the browser did not deliver
      // touchcancel/mouseup before hiding, the stale anchor would turn the next move into a jump.
      // v0.1.4: a ping in flight while the tab was hidden is invalidated (its result is stale) so
      // it cannot keep pingBusy true and block the resume ping after the phone wakes the tab.
      releaseDragLock(true);
      clearMods(true);
      resetPointerGesture();
      // v0.1.5: a pending "✓ 복사됨" button goes back to its label when the tab leaves the screen.
      restoreAllCopyFeedback();
      pingSeq++;
      pingBusy = false;
      stopPing();
      updateKeepAwake();
      return;
    }
    // v0.1.2: adopt connection details another tab / a re-pairing link wrote while hidden
    // (e.g. a newly issued PC server token) before the resume ping.
    // v0.1.4: always start a fresh ping generation on resume (a frozen old ping is dropped).
    adoptStoredConnection();
    pingSeq++;
    pingBusy = false;
    if (configured()) { pingDelay = PING_MS; pingNow(); }
    updateKeepAwake();
  });
  window.addEventListener("pagehide", function () {
    releaseDragLock(true);
    clearMods(true);
    resetPointerGesture();
    restoreAllCopyFeedback();
    releaseWakeLock();
  });

  // ------------------------------------------------------------------ trackpad

  var pad = $("pad");

  function clamp(v, limit) { return v > limit ? limit : v < -limit ? -limit : v; }
  function round2(v) { return Math.round(v * 100) / 100; }

  var pendMove = { dx: 0, dy: 0 }, moveBusy = false;
  var pendScroll = { dx: 0, dy: 0 }, scrollBusy = false;
  // v0.1.4: each flush loop carries the generation it started in; resetPointerGesture() bumps
  // both so a response from a request frozen in the background never resumes the old loop.
  var moveGen = 0, scrollGen = 0;

  function queueMove(dxPx, dyPx) {
    if (connStatus() !== "on") { setConnState(false, "not_connected"); return; }
    var speed = Math.hypot(dxPx, dyPx);
    var gain = 1.5 * (settings.cursorSens / 100) * (1 + Math.min(0.4, speed / 600));
    pendMove.dx = clamp(pendMove.dx + dxPx * gain, 1200);
    pendMove.dy = clamp(pendMove.dy + dyPx * gain, 1200);
    flushMove();
  }

  function flushMove() {
    if (moveBusy) return;
    if (Math.abs(pendMove.dx) < 0.01 && Math.abs(pendMove.dy) < 0.01) return;
    moveBusy = true;
    var gen = moveGen;
    (function step() {
      var dx = pendMove.dx, dy = pendMove.dy;
      pendMove.dx = 0; pendMove.dy = 0;
      if (Math.abs(dx) < 0.01 && Math.abs(dy) < 0.01) { moveBusy = false; return; }
      api("/api/mouse/move", { dx: round2(dx), dy: round2(dy) }, true).then(function (r) {
        if (gen !== moveGen) return; // v0.1.4: dropped by hide — this loop is stale
        if (!r.ok) { pendMove.dx = 0; pendMove.dy = 0; moveBusy = false; return; }
        step();
      });
    })();
  }

  function queueScroll(dxPx, dyPx) {
    if (connStatus() !== "on") { setConnState(false, "not_connected"); return; }
    var factor = 0.45 * (settings.scrollSens / 100) * (settings.naturalScroll ? 1 : -1);
    pendScroll.dx = clamp(pendScroll.dx + dxPx * factor, 2880);
    pendScroll.dy = clamp(pendScroll.dy + dyPx * factor, 2880);
    flushScroll();
  }

  // v0.1.1: take whole wheel notches out of the accumulator and leave the fraction behind.
  // The PC server turns a delta into int(round(dy)), so sending every tiny touchmove delta as
  // it was dropped anything under 0.5 — a slow drag at low scroll sensitivity scrolled nothing.
  function takeWheel() {
    var dx = Math.round(pendScroll.dx), dy = Math.round(pendScroll.dy);
    pendScroll.dx -= dx; pendScroll.dy -= dy;
    return { dx: dx, dy: dy };
  }

  function flushScroll() {
    if (scrollBusy) return;
    var first = takeWheel();
    if (!first.dx && !first.dy) return;
    scrollBusy = true;
    var gen = scrollGen;
    (function step(w) {
      api("/api/mouse/scroll", { dx: w.dx, dy: w.dy }, true).then(function (r) {
        if (gen !== scrollGen) return; // v0.1.4: dropped by hide — this loop is stale
        if (!r.ok) { pendScroll.dx = 0; pendScroll.dy = 0; scrollBusy = false; return; }
        var next = takeWheel();
        if (!next.dx && !next.dy) { scrollBusy = false; return; }
        step(next);
      });
    })(first);
  }

  function click(button, count) {
    haptic(10);
    if (connStatus() !== "on") {
      toast("PC에 연결되어 있지 않아요. 연결 · 설정에서 연결하세요.");
      return;
    }
    api("/api/mouse/click", { button: button, count: count || 1 });
  }

  var gesture = null;
  var lastTap = { t: 0, x: 0, y: 0 };
  var TAP_SLOP = 12, TAP_MAX_MS = 280, DOUBLE_MS = 320, DOUBLE_SLOP = 28;
  // Pinch zoom: one Ctrl+wheel notch per ~12.7 % finger-distance change (log ratio step 0.12).
  var ZOOM_LOG_STEP = 0.12, ZOOM_MIN_DIST = 24;

  function centroid(touches) {
    var x = 0, y = 0, n = touches.length;
    for (var i = 0; i < n; i++) { x += touches[i].clientX; y += touches[i].clientY; }
    return { x: x / n, y: y / n };
  }

  function fingerDistance(touches) {
    if (!touches || touches.length < 2) return 0;
    var dx = touches[0].clientX - touches[1].clientX;
    var dy = touches[0].clientY - touches[1].clientY;
    return Math.sqrt(dx * dx + dy * dy);
  }

  function sendZoom(steps) {
    if (!steps) return;
    if (connStatus() !== "on") return;
    var n = Math.max(-5, Math.min(5, steps));
    api("/api/mouse/zoom", { delta: n }, true);
  }

  pad.addEventListener("touchstart", function (e) {
    e.preventDefault();
    var now = performance.now();
    if (!gesture) {
      gesture = { x: 0, y: 0, anchorX: 0, anchorY: 0, downT: now, travel: 0, maxP: e.touches.length, multi: false };
    }
    if (e.touches.length >= 2) {
      gesture.multi = true;
      gesture.maxP = Math.max(gesture.maxP, e.touches.length);
      var c = centroid(e.touches);
      gesture.x = c.x; gesture.y = c.y;
      gesture.dist = fingerDistance(e.touches);
      gesture.zoomAcc = gesture.zoomAcc || 0;
    } else {
      var t = e.touches[0];
      gesture.x = t.clientX; gesture.y = t.clientY;
      gesture.anchorX = t.clientX; gesture.anchorY = t.clientY;
      gesture.dist = 0;
    }
  }, { passive: false });

  pad.addEventListener("touchmove", function (e) {
    e.preventDefault();
    if (!gesture) return;
    var n = e.touches.length;
    if (gesture.reanchor) {
      // v0.1.2: first move after a screen rotation — take this finger position as the new
      // anchor without sending the old-to-new coordinate jump as cursor movement.
      gesture.reanchor = false;
      if (n >= 2) {
        var c0 = centroid(e.touches);
        gesture.x = c0.x; gesture.y = c0.y;
        gesture.dist = fingerDistance(e.touches);
        gesture.zoomAcc = 0;
      } else if (n === 1) {
        var t0 = e.touches[0];
        gesture.x = t0.clientX; gesture.y = t0.clientY;
        gesture.dist = 0;
      }
      return;
    }
    if (n >= 2) {
      var c = centroid(e.touches);
      var dx = c.x - gesture.x, dy = c.y - gesture.y;
      gesture.x = c.x; gesture.y = c.y;
      gesture.travel += Math.hypot(dx, dy);
      var dist = fingerDistance(e.touches);
      var zoomed = false;
      if (dist >= ZOOM_MIN_DIST && gesture.dist >= ZOOM_MIN_DIST) {
        gesture.zoomAcc = (gesture.zoomAcc || 0) + Math.log(dist / gesture.dist);
        var steps = Math.trunc(gesture.zoomAcc / ZOOM_LOG_STEP);
        if (steps !== 0) {
          gesture.zoomAcc -= steps * ZOOM_LOG_STEP;
          sendZoom(steps);
          zoomed = true;
        }
      }
      gesture.dist = dist;
      if (!zoomed) queueScroll(dx, dy);
    } else if (n === 1) {
      var t = e.touches[0];
      var mx = t.clientX - gesture.x, my = t.clientY - gesture.y;
      gesture.x = t.clientX; gesture.y = t.clientY;
      gesture.travel += Math.hypot(mx, my);
      if (scrollMode) queueScroll(mx, my); else queueMove(mx, my);
    }
  }, { passive: false });

  function endTouch(e, cancelled) {
    e.preventDefault();
    if (!gesture) return;
    if (e.touches && e.touches.length > 0) {
      if (e.touches.length === 1) {
        var t = e.touches[0];
        gesture.x = t.clientX; gesture.y = t.clientY;
        gesture.dist = 0;
        gesture.zoomAcc = 0;
      } else {
        var c = centroid(e.touches);
        gesture.x = c.x; gesture.y = c.y;
        gesture.dist = fingerDistance(e.touches);
      }
      return;
    }
    var g = gesture;
    gesture = null;
    if (cancelled) return;
    var dur = performance.now() - g.downT;
    if (g.multi) {
      if (g.maxP <= 2 && g.travel <= TAP_SLOP && dur <= TAP_MAX_MS) click("right", 1);
      return;
    }
    if (g.travel > TAP_SLOP || dur > TAP_MAX_MS) return;
    if (!settings.tapClick) return;
    var now = performance.now();
    var dist = Math.hypot(g.anchorX - lastTap.x, g.anchorY - lastTap.y);
    if (lastTap.t && now - lastTap.t <= DOUBLE_MS && dist <= DOUBLE_SLOP) {
      lastTap.t = 0;
      click("left", 2);
    } else {
      lastTap = { t: now, x: g.anchorX, y: g.anchorY };
      click("left", 1);
    }
  }
  pad.addEventListener("touchend", function (e) { endTouch(e, false); }, { passive: false });
  pad.addEventListener("touchcancel", function (e) { endTouch(e, true); }, { passive: false });
  // Desktop pointer fallback for trying the PWA on the PC itself (mouse drag = move, click = left).
  var mouseDown = false, mx = 0, my = 0;
  pad.addEventListener("mousedown", function (e) { mouseDown = true; mx = e.clientX; my = e.clientY; });
  window.addEventListener("mousemove", function (e) {
    if (!mouseDown) return;
    queueMove(e.clientX - mx, e.clientY - my);
    mx = e.clientX; my = e.clientY;
  });
  window.addEventListener("mouseup", function () { mouseDown = false; });
  // v0.1.2: alt-tab / window blur while dragging never delivers mouseup — drop the drag.
  window.addEventListener("blur", function () { mouseDown = false; });

  /** v0.1.2: drops a gesture in progress (backgrounded tab, bfcache pagehide). */
  function resetPointerGesture() {
    gesture = null;
    mouseDown = false;
    // v0.1.3: also drop queued, not-yet-sent movement/scroll so a move collected before the tab
    // was hidden cannot fire after it comes back.
    pendMove.dx = 0; pendMove.dy = 0;
    pendScroll.dx = 0; pendScroll.dy = 0;
    // v0.1.4: invalidate the flush loops so a request frozen in the background cannot keep
    // moveBusy/scrollBusy true (which would swallow every move after resume) or send old deltas.
    moveGen++;
    scrollGen++;
    moveBusy = false;
    scrollBusy = false;
  }

  // v0.1.2: a rotation swaps the viewport aspect while a finger or mouse drag is active; the
  // next touchmove arrives in the new coordinate space. Re-anchor it instead of sending the
  // whole swap distance as one huge cursor jump. Address-bar resizes (same aspect) are ignored.
  var viewportW = window.innerWidth || 0;
  var viewportH = window.innerHeight || 0;
  function reanchorOnRotation() {
    var w = window.innerWidth || 0, h = window.innerHeight || 0;
    var rotated = viewportW > 0 && viewportH > 0 && w > 0 && h > 0 && (w > h) !== (viewportW > viewportH);
    viewportW = w;
    viewportH = h;
    if (!rotated) return;
    mouseDown = false;
    pendMove.dx = 0; pendMove.dy = 0;
    // v0.1.3: a queued scroll notch from the old coordinate space is dropped too.
    pendScroll.dx = 0; pendScroll.dy = 0;
    if (gesture) { gesture.reanchor = true; gesture.zoomAcc = 0; gesture.dist = 0; }
  }
  window.addEventListener("resize", reanchorOnRotation);
  window.addEventListener("orientationchange", reanchorOnRotation);

  function setScrollMode(on) {
    scrollMode = on;
    $("btnScroll").classList.toggle("is-active", on);
    $("btnScroll").setAttribute("aria-pressed", on ? "true" : "false");
    $("btnScroll").textContent = on ? "스크롤 ●" : "스크롤";
    toast(on ? "스크롤 모드 켜짐 — 한 손가락으로 스크롤해요." : "스크롤 모드 꺼짐 — 한 손가락으로 커서를 움직여요.");
  }

  $("btnLeft").addEventListener("click", function () { click("left", 1); });
  $("btnRight").addEventListener("click", function () { click("right", 1); });
  $("btnScroll").addEventListener("click", function () { haptic(10); setScrollMode(!scrollMode); });

  // v0.1.1: set when a left-button-up could not be delivered (the connection dropped while the
  // drag lock was on). The next successful request lifts it, so the PC's left button is never
  // left held down after a reconnect.
  var buttonUpPending = false;

  /** Tells the PC to let go of the left button whenever a PC is configured. */
  function sendButtonUp(silent) {
    if (!configured()) return;
    api("/api/mouse/button", { button: "left", state: "up" }, silent).then(function (r) {
      buttonUpPending = !r.ok;
    });
  }

  /** Releases an active drag lock (and tells the PC to let go of the left button). */
  function releaseDragLock(send) {
    if (!dragLock) return;
    dragLock = false;
    var cb = $("dragLock");
    if (cb) cb.checked = false;
    // v0.1.1: send whenever a PC is configured, not only while the last status looked reachable.
    // A transient timeout while dragging used to leave the PC's left button held down: hiding
    // the tab / switching tabs saw connStatus() !== "on" and skipped the release (Android sends
    // it either way), and a reconnect never sent one either.
    if (send && configured()) sendButtonUp(true);
  }

  $("dragLock").addEventListener("change", function (e) {
    var on = e.target.checked;
    if (on && connStatus() !== "on") {
      e.target.checked = false;
      toast("PC에 연결되어 있지 않아요. 연결 · 설정에서 연결하세요.");
      return;
    }
    dragLock = on;
    haptic(14);
    if (on) buttonUpPending = false;
    api("/api/mouse/button", { button: "left", state: on ? "down" : "up" }).then(function (r) {
      if (!on) buttonUpPending = !r.ok;
    });
    toast(on ? "드래그 잠금 켜짐 — 왼쪽 버튼을 누른 상태예요." : "드래그 잠금 꺼짐 — 왼쪽 버튼을 놓았어요.");
  });

  // ------------------------------------------------------------------ v0.1.19 unified numeric fields
  // Every numeric field in the PWA (port, cursor/scroll sensitivity, volume, glass transparency)
  // works the same way: 1) pick — the range slider (drag/tap) or the 선택 button (number picker
  // dialog), 2) step ±1 — the −/+ buttons (the range sliders are step=1 now), 3) direct keypad
  // edit — the number input itself (inputmode=numeric). A typed value outside the allowed range
  // is NEVER clamped silently: the inline message "잘못된 값입니다 (허용 범위: 1~65535)" is shown and
  // the value is not applied / 연결·확인 are blocked until it is valid again.

  function numParse(raw, min, max) {
    var s = String(raw === null || raw === undefined ? "" : raw).trim();
    if (!s) return { valid: false, error: "empty" };
    if (!/^[0-9]+$/.test(s)) return { valid: false, error: "digits" };
    if (s.length > 9) return { valid: false, error: "range" };
    var v = parseInt(s, 10);
    if (!(v >= min && v <= max)) return { valid: false, error: "range" };
    return { valid: true, value: v };
  }

  function numRangeText(min, max) { return min + "~" + max; }

  function numErrorText(r, min, max) {
    if (!r || r.valid) return "";
    var range = numRangeText(min, max);
    if (r.error === "empty") return "값을 입력하세요 (허용 범위: " + range + ")";
    if (r.error === "digits") return "숫자만 입력하세요 (허용 범위: " + range + ")";
    return "잘못된 값입니다 (허용 범위: " + range + ")";
  }

  /** One-step ±1 move clamped to the range (button stepping; typed input is validated strictly). */
  function numStepValue(current, delta, min, max) {
    var v = Number(current) + Number(delta);
    if (!isFinite(v)) v = min;
    return Math.max(min, Math.min(max, v));
  }

  var NUM_CONTROLS = [];
  var numPickerCurrent = null;

  /** One numeric control: [−] [number input] [+] [선택] + inline range error. */
  function bindNumControl(cfg) {
    var el = $(cfg.input);
    var err = cfg.err ? $(cfg.err) : null;
    if (!el) return null;
    function showError(msg) {
      if (err) { err.textContent = msg; err.hidden = !msg; }
      if (msg) el.classList.add("is-invalid"); else el.classList.remove("is-invalid");
    }
    function sync(v) {
      if (el.value !== String(v)) el.value = String(v);
    }
    function validate() {
      var r = numParse(el.value, cfg.min, cfg.max);
      showError(numErrorText(r, cfg.min, cfg.max));
      if (r.valid) cfg.set(r.value);
      return r;
    }
    el.addEventListener("input", validate);
    el.addEventListener("blur", validate);
    el.addEventListener("keydown", function (e) {
      if (e.key === "Enter") { e.preventDefault(); validate(); }
    });
    var dec = cfg.dec ? $(cfg.dec) : null;
    var inc = cfg.inc ? $(cfg.inc) : null;
    var pick = cfg.pick ? $(cfg.pick) : null;
    if (dec) dec.addEventListener("click", function () {
      haptic(8);
      var r = numParse(el.value, cfg.min, cfg.max);
      var next = numStepValue(r.valid ? r.value : cfg.get(), -1, cfg.min, cfg.max);
      showError(""); sync(next); cfg.set(next);
    });
    if (inc) inc.addEventListener("click", function () {
      haptic(8);
      var r = numParse(el.value, cfg.min, cfg.max);
      var next = numStepValue(r.valid ? r.value : cfg.get(), +1, cfg.min, cfg.max);
      showError(""); sync(next); cfg.set(next);
    });
    if (pick) pick.addEventListener("click", function () { openNumberPicker(cfg); });
    var api = { validate: validate, sync: sync, showError: showError, cfg: cfg };
    NUM_CONTROLS.push(api);
    sync(cfg.get());
    return api;
  }

  function openNumberPicker(cfg) {
    var el = $(cfg.input);
    var r = numParse(el ? el.value : "", cfg.min, cfg.max);
    numPickerCurrent = { cfg: cfg, value: r.valid ? r.value : cfg.get() };
    $("numPickerTitle").textContent = cfg.title + " 선택";
    $("numPickerInput").value = String(numPickerCurrent.value);
    $("numPickerHint").textContent =
        "숫자를 눌러 직접 입력하거나 −/+로 1씩 조절하세요 (허용 범위: " +
        numRangeText(cfg.min, cfg.max) + ").";
    numPickerValidate();
    $("numPickerBackdrop").hidden = false;
  }
  function closeNumberPicker() {
    numPickerCurrent = null;
    $("numPickerBackdrop").hidden = true;
  }
  function numPickerValidate() {
    if (!numPickerCurrent) return { valid: false };
    var cfg = numPickerCurrent.cfg;
    var r = numParse($("numPickerInput").value, cfg.min, cfg.max);
    var msg = numErrorText(r, cfg.min, cfg.max);
    $("numPickerError").textContent = msg;
    $("numPickerError").hidden = !msg;
    $("numPickerInput").classList.toggle("is-invalid", !!msg);
    $("numPickerOk").disabled = !!msg;
    $("numPickerOk").style.opacity = msg ? "0.45" : "1";
    if (r.valid) numPickerCurrent.value = r.value;
    return r;
  }

  /** Re-syncs every numeric field with its current value (theme / backup restore / settings sync). */
  function syncNumericUI() {
    for (var i = 0; i < NUM_CONTROLS.length; i++) {
      var c = NUM_CONTROLS[i];
      try {
        var v = c.cfg.get();
        if (typeof v === "number" && isFinite(v)) {
          c.sync(v);
          c.showError("");
        }
      } catch (e) {}
    }
  }

  // ------------------------------------------------------------------ sliders / toggles

  function bindSens(rangeId, inputId, valId, valId2, key) {
    var r1 = $(rangeId), r2 = $(inputId);
    var num1 = null, num2 = null;
    var title = key === "cursorSens" ? "커서 감도" : "스크롤 감도";
    function applySens(v) {
      if (!(v >= 20 && v <= 300)) return;
      settings[key] = v;
      saveSettings();
      r1.value = v; r2.value = v;
      $(valId).textContent = v + "%"; $(valId2).textContent = v + "%";
      updateRangeFill(r1); updateRangeFill(r2);
      updateSettingsSubtitles();
      if (num1) num1.sync(v);
      if (num2) num2.sync(v);
    }
    r1.addEventListener("input", function () { applySens(Number(r1.value)); });
    r2.addEventListener("input", function () { applySens(Number(r2.value)); });
    num1 = bindNumControl({ input: rangeId + "Num", dec: rangeId + "Dec", inc: rangeId + "Inc",
      pick: rangeId + "Pick", err: rangeId + "Err", min: 20, max: 300, title: title,
      get: function () { return settings[key]; }, set: applySens });
    num2 = bindNumControl({ input: inputId + "Num", dec: inputId + "Dec", inc: inputId + "Inc",
      pick: inputId + "Pick", err: inputId + "Err", min: 20, max: 300, title: title,
      get: function () { return settings[key]; }, set: applySens });
    r1.value = settings[key]; r2.value = settings[key];
    $(valId).textContent = settings[key] + "%"; $(valId2).textContent = settings[key] + "%";
    updateRangeFill(r1); updateRangeFill(r2);
    if (num1) num1.sync(settings[key]);
    if (num2) num2.sync(settings[key]);
  }
  bindSens("cursorSens", "cursorSens2", "cursorSensVal", "cursorSensVal2", "cursorSens");
  bindSens("scrollSens", "scrollSens2", "scrollSensVal", "scrollSensVal2", "scrollSens");

  function bindToggle(id, key) {
    var el = $(id);
    if (!el) return;
    el.checked = !!settings[key];
    el.addEventListener("change", function () {
      settings[key] = el.checked;
      saveSettings();
      updateSettingsSubtitles();
      if (key === "haptics" && el.checked) haptic(12);
      if (key === "keepAwake") updateKeepAwake();
    });
  }
  bindToggle("setTapClick", "tapClick");
  bindToggle("setNaturalScroll", "naturalScroll");
  bindToggle("setHaptics", "haptics");
  bindToggle("setKeepAwake", "keepAwake");

  $("themeBtn").addEventListener("click", function () {
    settings.theme = effectiveDark() ? "light" : "dark";
    saveSettings();
    applyTheme();
  });
  $$("[data-theme-choice]").forEach(function (b) {
    b.addEventListener("click", function () {
      settings.theme = b.getAttribute("data-theme-choice");
      saveSettings();
      applyTheme();
    });
  });
  if (media && media.addEventListener) media.addEventListener("change", applyTheme);

  $("dockGlass").addEventListener("input", function (e) {
    settings.dockGlass = Number(e.target.value); saveSettings(); applyGlass();
    if (dockNumCtl) dockNumCtl.sync(settings.dockGlass);
  });
  $("cardGlass").addEventListener("input", function (e) {
    settings.cardGlass = Number(e.target.value); saveSettings(); applyGlass();
    if (cardNumCtl) cardNumCtl.sync(settings.cardGlass);
  });
  // v0.1.19: unified numeric fields for the glass transparency sliders (− / direct keypad / + / 선택).
  var dockNumCtl = bindNumControl({ input: "dockGlassNum", dec: "dockGlassDec", inc: "dockGlassInc",
    pick: "dockGlassPick", err: "dockGlassErr", min: 0, max: 100, title: "하단 바 투명도",
    get: function () { return settings.dockGlass; },
    set: function (v) { settings.dockGlass = v; saveSettings(); applyGlass(); } });
  var cardNumCtl = bindNumControl({ input: "cardGlassNum", dec: "cardGlassDec", inc: "cardGlassInc",
    pick: "cardGlassPick", err: "cardGlassErr", min: 0, max: 100, title: "카드 투명도",
    get: function () { return settings.cardGlass; },
    set: function (v) { settings.cardGlass = v; saveSettings(); applyGlass(); } });
  if (dockNumCtl) dockNumCtl.sync(settings.dockGlass);
  if (cardNumCtl) cardNumCtl.sync(settings.cardGlass);

  // ------------------------------------------------------------------ media / volume

  $$("[data-media]").forEach(function (b) {
    b.addEventListener("click", function () {
      haptic(10);
      api("/api/media", { action: b.getAttribute("data-media") });
    });
  });

  function paintVolume() {
    $("volVal").textContent = volume + "%";
    $("volSlider").value = volume;
    updateRangeFill($("volSlider"));
    $("volSlider").setAttribute("aria-label", "PC 볼륨 " + volume + "%");
    if (typeof volNumCtl !== "undefined" && volNumCtl) volNumCtl.sync(volume);
  }
  var volumeSendTimer = 0;
  function queueVolumeSend() {
    if (volumeSendTimer) clearTimeout(volumeSendTimer);
    volumeSendTimer = setTimeout(function () {
      volumeSendTimer = 0;
      api("/api/volume", { value: volume });
    }, 350);
  }
  var volNumCtl = bindNumControl({ input: "volNum", dec: "volDec", inc: "volInc", pick: "volPick",
    err: "volErr", min: 0, max: 100, title: "볼륨",
    get: function () { return volume; },
    set: function (v) { volume = v; saveJSON("volume", volume); paintVolume(); queueVolumeSend(); } });
  $("volSlider").addEventListener("input", function (e) {
    volume = Number(e.target.value);
    paintVolume();
  });
  $("volSlider").addEventListener("change", function (e) {
    volume = Number(e.target.value);
    saveJSON("volume", volume);
    paintVolume();
    api("/api/volume", { value: volume });
  });
  paintVolume();

  // Modal listeners for the number picker dialog (picker: step ±1 + direct numeric input + 확인).
  if ($("numPickerDec")) {
    $("numPickerDec").addEventListener("click", function () {
      if (!numPickerCurrent) return;
      haptic(8);
      var cfg = numPickerCurrent.cfg;
      numPickerCurrent.value = numStepValue(numPickerCurrent.value, -1, cfg.min, cfg.max);
      $("numPickerInput").value = String(numPickerCurrent.value);
      numPickerValidate();
    });
    $("numPickerInc").addEventListener("click", function () {
      if (!numPickerCurrent) return;
      haptic(8);
      var cfg = numPickerCurrent.cfg;
      numPickerCurrent.value = numStepValue(numPickerCurrent.value, +1, cfg.min, cfg.max);
      $("numPickerInput").value = String(numPickerCurrent.value);
      numPickerValidate();
    });
    $("numPickerInput").addEventListener("input", numPickerValidate);
    $("numPickerCancel").addEventListener("click", closeNumberPicker);
    $("numPickerBackdrop").addEventListener("click", function (e) {
      if (e.target === $("numPickerBackdrop")) closeNumberPicker();
    });
    $("numPickerOk").addEventListener("click", function () {
      var r = numPickerValidate();
      if (!numPickerCurrent) return;
      if (!r.valid) {
        var cfg = numPickerCurrent.cfg;
        toast(numErrorText(r, cfg.min, cfg.max));
        return;
      }
      var current = numPickerCurrent;
      closeNumberPicker();
      current.cfg.set(r.value);
      var input = $(current.cfg.input);
      if (input) input.value = String(r.value);
      if (current.cfg.err) $(current.cfg.err).hidden = true;
      if (input) input.classList.remove("is-invalid");
    });
  }

  // ------------------------------------------------------------------ clipboard / link

  function normalizeOpenUrl(raw) {
    var s = (raw || "").trim();
    if (!s || s.length > 4096) return null;
    // No whitespace, control characters, or invisible format characters (zero-width, bidi).
    if (/[\s\u0000-\u001f\u007f-\u009f\u200b-\u200f\u2028-\u202e\u2060-\u206f\ufeff]/.test(s)) return null;
    if (s.indexOf("\\") >= 0) return null; // browsers disagree on backslash hosts: reject outright
    // v0.0.5: encoded / double-encoded control, backslash or format characters (%0a, %250a, %5c,
    // %e2%80%8b…) are refused; a legitimate %20 space stays allowed.
    if (hasEncodedUnsafe(s)) return null;
    var lower = s.toLowerCase(), candidate;
    if (lower.indexOf("http://") === 0 || lower.indexOf("https://") === 0) {
      candidate = s;
    } else if (s.indexOf("://") >= 0 || hasSchemeColon(s)) {
      return null; // any other scheme (file:, cmd:, javascript:, data:, tel: ...)
    } else if (s.indexOf("//") === 0) {
      candidate = "https:" + s;
    } else {
      candidate = "https://" + s;
    }
    try {
      var u = new URL(candidate);
      if ((u.protocol !== "http:" && u.protocol !== "https:") || !u.hostname || u.username || u.password) return null;
      if (u.hostname.indexOf("%") >= 0) return null; // percent-encoded / malformed host
      if (u.port && (!/^\d{1,5}$/.test(u.port) || Number(u.port) < 1 || Number(u.port) > 65535)) return null;
      return u.href;
    } catch (e) { return null; }
  }

  function hasEncodedUnsafe(s) {
    if (s.indexOf("%") < 0) return false;
    var cur = s;
    // v0.1.1: 8 decode rounds and FAIL CLOSED. With 4 rounds the loop fell out and returned
    // false while the text was still changing, so a 4x-encoded newline (%252525250a) and
    // anything deeper passed (the Python core returned false there too). A chain that is still
    // changing after 8 rounds is treated as unsafe.
    for (var round = 0; round < 8; round++) {
      var dec;
      try { dec = decodeURIComponent(cur); } catch (e) { return true; }
      if (/[\u0000-\u001f\u007f-\u009f\u00ad\\\u200b-\u200f\u2028-\u202e\u2060-\u206f\ufeff]/.test(dec)) return true;
      if (dec === cur) return false;
      cur = dec;
    }
    return true;
  }

  function hasSchemeColon(text) {
    var colon = text.indexOf(":");
    if (colon <= 0) return false;
    var head = text.slice(0, colon);
    if (!/^[A-Za-z][A-Za-z0-9+.-]*$/.test(head)) return false;
    var rest = text.slice(colon + 1);
    var hostPart = rest.split("/")[0];
    var hostLike = head.indexOf(".") >= 0 || head.toLowerCase() === "localhost" || head.charAt(0) === "[";
    if (hostLike && /^\d+$/.test(hostPart)) return false; // host:port, not a scheme
    return true;
  }

  function renderHistory() {
    var ul = $("clipHistory");
    ul.innerHTML = "";
    if (!history.length) {
      var li = document.createElement("li");
      li.className = "history-empty";
      li.style.background = "transparent";
      li.style.padding = "0";
      li.style.cursor = "default";
      li.textContent = "아직 보낸 항목이 없어요.";
      ul.appendChild(li);
      return;
    }
    history.forEach(function (item) {
      var li = document.createElement("li");
      li.textContent = item;
      li.title = item;
      li.setAttribute("aria-label", item + ", 눌러서 입력창에 불러오기");
      li.addEventListener("click", function () { $("clipInput").value = item; });
      ul.appendChild(li);
    });
  }

  function remember(text) {
    var t = cutUnits((text || "").trim(), 400);
    if (!t) return;
    history = [t].concat(history.filter(function (x) { return x !== t; })).slice(0, 12);
    saveJSON("history", history);
    renderHistory();
  }

  $("clipSend").addEventListener("click", function () {
    var text = $("clipInput").value;
    if (!text.trim()) { toast("보낼 텍스트를 먼저 입력하세요."); return; }
    api("/api/clipboard", { op: "set", text: text }).then(function (r) {
      if (r.ok) { remember(text); toast("PC 클립보드로 보냈어요."); }
    });
  });

  $("clipOpen").addEventListener("click", function () {
    var url = normalizeOpenUrl($("clipInput").value);
    if (!url) { toast("http:// 또는 https:// 주소만 PC에서 열 수 있어요."); return; }
    api("/api/openurl", { url: url }).then(function (r) {
      if (r.ok) { remember(url); toast("PC 기본 브라우저에서 열었어요."); }
    });
  });

  $("clipGet").addEventListener("click", function () {
    api("/api/clipboard", { op: "get" }).then(function (r) {
      if (!r.ok) return;
      var text = (r.data && r.data.text) || "";
      if (!text) { toast("PC 클립보드가 비어 있어요."); return; }
      $("clipInput").value = text;
      // iOS Safari only offers navigator.clipboard on HTTPS; on the plain-HTTP LAN address fall
      // back to the textarea + execCommand copy, and if that is blocked still leave the text
      // selected in the input so it can be copied by long-press.
      copyTextCompat(text).then(function (copied) {
        if (copied) {
          toast("PC 클립보드를 가져왔어요.");
        } else {
          try { $("clipInput").focus(); $("clipInput").select(); } catch (e) {}
          toast("PC 클립보드를 입력창에 담았어요. 길게 눌러 복사하세요.", 3200);
        }
      });
    });
  });

  // ------------------------------------------------------------------ quick URL chips (v0.0.4)

  function saveUrlChips() { saveJSON("urlChips", urlChips); }

  function renderUrlChips() {
    renderBackupLast();
    var box = $("urlChips");
    if (!box) return;
    box.innerHTML = "";
    if (!urlChips.length) {
      var empty = document.createElement("span");
      empty.className = "chip-empty";
      empty.textContent = "아직 URL 칩이 없어요.";
      box.appendChild(empty);
      return;
    }
    urlChips.forEach(function (chip) {
      var wrap = document.createElement("span");
      wrap.className = "chip";
      var b = document.createElement("button");
      b.type = "button";
      b.className = "chip-main";
      b.textContent = chip.label;
      b.title = chip.url;
      b.setAttribute("aria-label", chip.label + " 열기 — " + chip.url);
      b.addEventListener("click", function () { openUrlChip(chip); });
      wrap.appendChild(b);
      var x = document.createElement("button");
      x.type = "button";
      x.className = "chip-x";
      x.textContent = "×";
      x.setAttribute("aria-label", chip.label + " 칩 삭제");
      x.addEventListener("click", function () {
        urlChips = urlChips.filter(function (c) { return c.url !== chip.url; });
        saveUrlChips();
        renderUrlChips();
        toast("칩을 삭제했어요: " + chip.label);
      });
      wrap.appendChild(x);
      box.appendChild(wrap);
    });
  }

  function openUrlChip(chip) {
    api("/api/openurl", { url: chip.url }).then(function (r) {
      if (r.ok) { remember(chip.url); toast("PC 기본 브라우저에서 열었어요: " + chip.label); }
    });
  }

  if ($("urlChipAdd")) {
    $("urlChipAdd").addEventListener("click", function () {
      var url = normalizeOpenUrl($("clipInput").value);
      if (!url) { toast("http:// 또는 https:// 주소만 칩으로 저장할 수 있어요."); return; }
      if (urlChips.some(function (c) { return c.url === url; })) { toast("이미 저장된 주소예요."); return; }
      if (urlChips.length >= MAX_CHIPS) { toast("URL 칩은 최대 " + MAX_CHIPS + "개까지 저장할 수 있어요."); return; }
      var suggested = hostOf(url);
      var label = null;
      try { label = window.prompt("URL 칩 이름", suggested); } catch (e) { label = suggested; }
      if (label === null) return;
      var chip = cleanUrlChips([{ label: label || suggested, url: url }]);
      if (!chip.length) { toast("http:// 또는 https:// 주소만 칩으로 저장할 수 있어요."); return; }
      urlChips.push(chip[0]);
      saveUrlChips();
      renderUrlChips();
      toast("URL 칩을 저장했어요: " + chip[0].label);
    });
  }

  // ------------------------------------------------------------------ keyboard

  $("keySend").addEventListener("click", function () {
    var text = $("keyInput").value;
    if (!text) { toast("보낼 텍스트를 먼저 입력하세요."); return; }
    api("/api/key", { action: "type", text: text }).then(function (r) {
      if (r.ok) toast("PC로 보냈어요: 텍스트 전송");
    });
  });
  // ------------------------------------------------------------------ modifier lock + key press (v0.0.4)

  function modsLabel(mods) {
    return mods.map(function (m) {
      return m === "ctrl" ? "Ctrl" : m === "shift" ? "Shift" : m === "alt" ? "Alt" : "Win";
    }).join("+");
  }

  function renderMods() {
    $$("[data-mod]").forEach(function (b) {
      var m = b.getAttribute("data-mod");
      var on = activeMods.indexOf(m) >= 0;
      b.classList.toggle("is-active", on);
      b.setAttribute("aria-pressed", on ? "true" : "false");
    });
    var hint = $("modHint");
    if (hint) hint.textContent = activeMods.length
      ? modsLabel(activeMods) + " 잠금 — 다음 키와 함께 보내요"
      : "수정 키 잠금 꺼짐";
  }

  function clearMods(sweep) {
    if (!activeMods.length) return;
    activeMods = [];
    renderMods();
    // Sweep: after the lock is released, make sure the PC has no modifier left down.
    if (sweep) sendModSweep(true);
  }

  // v0.1.1: set when a modifier sweep could not be delivered (connection dropped before the tab
  // was hidden / the lock was cleared). v0.1.4: retried on the next successful request, like
  // buttonUpPending, and sent whenever a PC is configured (not only while status looked "on").
  var modsSweepPending = false;

  function sendModSweep(silent) {
    if (!configured()) return;
    modsSweepPending = true;
    api("/api/key", { action: "release_modifiers" }, silent).then(function (r) {
      modsSweepPending = !r.ok;
    });
  }

  function comboAction(mods, key) { return "combo:" + mods.join("+") + "+" + key; }

  function sendKeyAction(action) {
    haptic(8);
    if (activeMods.length) {
      var base = BASE_KEY_BY_ACTION[action];
      if (base) {
        var mods = activeMods.slice();
        clearMods(false);
        api("/api/key", { action: comboAction(mods, base) });
        return;
      }
      clearMods(false);
      toast("이 키는 수정 키 조합 대상이 아니어서 잠금을 해제했어요");
    }
    api("/api/key", { action: action });
  }

  function sendComboKey(key) {
    haptic(8);
    if (activeMods.length) {
      var mods = activeMods.slice();
      clearMods(false);
      api("/api/key", { action: comboAction(mods, key) });
    } else {
      api("/api/key", { action: "type", text: key });
    }
  }

  $$("[data-mod]").forEach(function (b) {
    b.addEventListener("click", function () {
      var m = b.getAttribute("data-mod");
      if (activeMods.indexOf(m) >= 0) activeMods = activeMods.filter(function (x) { return x !== m; });
      else activeMods = COMBO_MODIFIERS.filter(function (x) { return x === m || activeMods.indexOf(x) >= 0; });
      haptic(8);
      renderMods();
    });
  });

  // Playback presets + key grid share the same [data-key] handler (v0.0.3 adds Space and M).
  $$("[data-key]").forEach(function (b) {
    b.addEventListener("click", function () { sendKeyAction(b.getAttribute("data-key")); });
  });

  // Letters/digits grid (built here so the HTML stays small): with a modifier lock armed it
  // sends combo:ctrl+a; with no lock it types the character.
  (function buildLetterGrid() {
    var grid = $("letterGrid");
    if (!grid) return;
    var keys = [];
    for (var i = 0; i < 26; i++) keys.push(String.fromCharCode(97 + i));
    for (var d = 0; d < 10; d++) keys.push(String(d));
    keys.forEach(function (k) {
      var b = document.createElement("button");
      b.type = "button";
      b.className = "btn key";
      b.textContent = k.toUpperCase();
      b.setAttribute("data-combo-key", k);
      b.addEventListener("click", function () { sendComboKey(k); });
      grid.appendChild(b);
    });
  })();

  // ------------------------------------------------------------------ quick key chips (v0.0.4)

  function saveKeyChips() { saveJSON("keyChips", keyChips); }

  function renderKeyChips() {
    renderBackupLast();
    var box = $("keyChips");
    if (!box) return;
    box.innerHTML = "";
    // v0.1.15: one-glance pinned count + order ("고정한 단축키 3/8 · 순서: Enter → Esc → Ctrl+C")
    // and the reset-all button (hidden while there is nothing pinned).
    var statusEl = $("keyChipStatus");
    if (statusEl) {
      statusEl.textContent = keyChips.length
        ? "고정한 단축키 " + keyChips.length + "/" + MAX_CHIPS + " · 순서: " + keyChips.map(function (c) { return c.label; }).join(" → ")
        : "";
      statusEl.hidden = !keyChips.length;
    }
    if ($("keyChipManage")) $("keyChipManage").hidden = !keyChips.length;
    if (!keyChips.length) {
      var empty = document.createElement("span");
      empty.className = "chip-empty";
      empty.textContent = "아직 단축키 칩이 없어요.";
      box.appendChild(empty);
      return;
    }
    keyChips.forEach(function (chip) {
      var wrap = document.createElement("span");
      wrap.className = "chip";
      var b = document.createElement("button");
      b.type = "button";
      b.className = "chip-main";
      b.textContent = chip.label;
      b.setAttribute("aria-label", chip.label + " 전송");
      b.addEventListener("click", function () { sendKeyAction(chip.action); });
      wrap.appendChild(b);
      var x = document.createElement("button");
      x.type = "button";
      x.className = "chip-x";
      x.textContent = "×";
      x.setAttribute("aria-label", chip.label + " 칩 삭제");
      x.addEventListener("click", function () {
        keyChips = keyChips.filter(function (c) { return c.action !== chip.action; });
        saveKeyChips();
        renderKeyChips();
        toast("칩을 삭제했어요: " + chip.label);
      });
      wrap.appendChild(x);
      box.appendChild(wrap);
    });
  }

  (function buildKeyChipSelect() {
    var sel = $("keyChipSelect");
    if (!sel) return;
    KEY_ACTIONS.forEach(function (a) {
      var o = document.createElement("option");
      o.value = a;
      o.textContent = KEY_LABELS[a] || a;
      sel.appendChild(o);
    });
    var add = $("keyChipAdd");
    if (add) add.addEventListener("click", function () {
      var action = sel.value;
      if (KEY_ACTIONS.indexOf(action) < 0) return;
      if (keyChips.some(function (c) { return c.action === action; })) { toast("이미 저장된 단축키예요."); return; }
      if (keyChips.length >= MAX_CHIPS) { toast("단축키 칩은 최대 " + MAX_CHIPS + "개까지 저장할 수 있어요."); return; }
      keyChips.push({ label: KEY_LABELS[action] || action, action: action });
      saveKeyChips();
      renderKeyChips();
      toast("단축키 칩을 저장했어요: " + (KEY_LABELS[action] || action));
    });
  })();

  // v0.1.15: reset-all for pinned shortcut chips behind the opaque confirm dialog. Only the
  // shortcut chips are cleared; quick URL chips stay.
  if ($("keyChipReset")) {
    $("keyChipReset").addEventListener("click", function () {
      if (!keyChips.length) return;
      openConfirmDialog(
        "단축키 칩을 모두 초기화할까요?",
        "고정한 단축키 칩 " + keyChips.length + "개를 모두 해제해요. 빠른 URL 칩은 그대로 남아요.",
        "초기화",
        function () {
          keyChips = [];
          saveKeyChips();
          renderKeyChips();
          toast("단축키 칩을 모두 해제했어요");
        });
    });
  }

  // ------------------------------------------------------------------ shortcut presets (v0.1.13)
  // Unified Remote "Quick Actions" benchmark: a favourite button can be pinned as a chip.
  // Long-press (550 ms) a key preset → add it to 내 단축키 칩; a short tap sends it. Media
  // presets go to /api/media and are never pinned (chips only carry /api/key actions).

  function pinPresetChip(action, label) {
    if (KEY_ACTIONS.indexOf(action) < 0) return false;
    if (keyChips.some(function (c) { return c.action === action; })) {
      toast("이미 저장된 단축키예요.");
      return false;
    }
    if (keyChips.length >= MAX_CHIPS) {
      toast("단축키 칩은 최대 " + MAX_CHIPS + "개까지 저장할 수 있어요.");
      return false;
    }
    var text = label || KEY_LABELS[action] || action;
    keyChips.push({ label: text, action: action });
    saveKeyChips();
    renderKeyChips();
    haptic(12);
    toast("단축키 칩을 추가했어요: " + text);
    return true;
  }

  function sendPreset(action, kind) {
    haptic(8);
    if (kind === "media") {
      if (MEDIA_ACTIONS.indexOf(action) < 0) return;
      api("/api/media", { action: action });
      return;
    }
    sendKeyAction(action);
  }

  function wireShortcutPresets() {
    $$("[data-preset]").forEach(function (b) {
      var action = b.getAttribute("data-preset");
      var kind = b.getAttribute("data-preset-kind") || "key";
      var timer = null;
      var longFired = false;
      function cancel() {
        if (timer) { clearTimeout(timer); timer = null; }
      }
      if (kind === "key") {
        b.addEventListener("pointerdown", function () {
          longFired = false;
          cancel();
          timer = setTimeout(function () {
            timer = null;
            longFired = true;
            pinPresetChip(action, b.textContent);
          }, 550);
        });
        b.addEventListener("pointerup", cancel);
        b.addEventListener("pointercancel", cancel);
        b.addEventListener("pointerleave", cancel);
        b.addEventListener("contextmenu", function (e) { if (e && e.preventDefault) e.preventDefault(); });
      }
      b.addEventListener("click", function () {
        if (longFired) { longFired = false; return; }
        sendPreset(action, kind);
      });
    });
  }

  // ------------------------------------------------------------------ power + opaque confirm dialog

  var pendingConfirm = null;

  function runPower(action) {
    haptic(12);
    var needConfirm = action === "restart" || action === "shutdown";
    api("/api/power", { action: action, confirm: needConfirm }).then(function (r) {
      if (r.ok) toast("PC에 보냈어요: " + POWER_LABELS[action]);
    });
  }

  var POWER_LABELS = {
    lock: "화면 잠금", screen_off: "화면 끄기", sleep: "절전", restart: "재시작", shutdown: "종료"
  };

  $$("[data-power]").forEach(function (b) {
    b.addEventListener("click", function () { runPower(b.getAttribute("data-power")); });
  });

  /** v0.1.15: shared opaque confirm dialog (PC power + chip reset); okLabel defaults to 확인. */
  function openConfirmDialog(titleText, bodyText, okLabel, onOk) {
    pendingConfirm = onOk || null;
    $("confirmTitle").textContent = titleText;
    $("confirmBody").textContent = bodyText;
    $("confirmOk").textContent = okLabel || "확인";
    $("confirmBackdrop").hidden = false;
  }
  function openConfirm(action) {
    openConfirmDialog(
      action === "restart" ? "PC를 재시작할까요?" : "PC를 종료할까요?",
      "저장하지 않은 작업이 사라질 수 있어요. 계속하려면 [확인]을 누르세요.",
      "확인",
      function () { runPower(action); });
  }
  function closeConfirm() {
    pendingConfirm = null;
    $("confirmBackdrop").hidden = true;
  }
  $$("[data-power-confirm]").forEach(function (b) {
    b.addEventListener("click", function () {
      if (connStatus() !== "on") { toast("PC에 연결되어 있지 않아요. 연결 · 설정에서 연결하세요."); return; }
      openConfirm(b.getAttribute("data-power-confirm"));
    });
  });
  $("confirmCancel").addEventListener("click", closeConfirm);
  $("confirmOk").addEventListener("click", function () {
    var fn = pendingConfirm;
    closeConfirm();
    if (fn) fn();
  });
  $("confirmBackdrop").addEventListener("click", function (e) {
    if (e.target === $("confirmBackdrop")) closeConfirm();
  });

  // ------------------------------------------------------------------ connection settings

  function parsePairingLink(input) {
    var s = (input || "").trim();
    var token = "";
    var hash = s.indexOf("#");
    if (hash >= 0) {
      var frag = s.slice(hash + 1);
      s = s.slice(0, hash);
      if (frag.indexOf("token=") === 0) token = frag.slice(6);
    }
    var q = s.indexOf("?");
    if (q >= 0) {
      var query = s.slice(q + 1);
      s = s.slice(0, q);
      query.split("&").forEach(function (part) {
        var eq = part.indexOf("=");
        if (eq > 0 && part.slice(0, eq).toLowerCase() === "token") {
          try { token = decodeURIComponent(part.slice(eq + 1)); } catch (e) { token = part.slice(eq + 1); }
        }
      });
    }
    var lower = s.toLowerCase();
    if (lower.indexOf("http://") === 0) s = s.slice(7);
    else if (lower.indexOf("https://") === 0) s = s.slice(8);
    var slash = s.indexOf("/");
    if (slash >= 0) s = s.slice(0, slash);
    var port = -1;
    if (s.charAt(0) === "[") {
      // v0.0.4: IPv6 literal with a port — [::1]:8765 (the old lastIndexOf(":") split failed).
      var close = s.indexOf("]");
      if (close > 0) {
        var rest = s.slice(close + 1);
        s = s.slice(0, close + 1);
        if (rest.charAt(0) === ":" && /^\d+$/.test(rest.slice(1))) {
          var p6 = Number(rest.slice(1));
          if (p6 >= 1 && p6 <= 65535) port = p6;
        }
      }
    } else {
      var colon = s.lastIndexOf(":");
      if (colon > 0 && s.indexOf(":") === colon && /^\d+$/.test(s.slice(colon + 1))) {
        var p = Number(s.slice(colon + 1));
        if (p >= 1 && p <= 65535) port = p;
        s = s.slice(0, colon);
      }
    }
    return { host: s.trim(), port: port, token: token };
  }

  function isLanHost(host) {
    var h = (host || "").toLowerCase().trim();
    if (!h) return false;
    if (h === "localhost" || h.slice(-6) === ".local" || h.slice(-4) === ".lan") return true;
    if (h.charAt(0) === "[" && h.slice(-1) === "]") h = h.slice(1, -1);
    if (h === "::1" || h.slice(0, 5) === "fe80:" || h.slice(0, 2) === "fc" || h.slice(0, 2) === "fd") return true;
    var m = /^(\d+)\.(\d+)\.(\d+)\.(\d+)$/.exec(h);
    if (!m) return false;
    var a = Number(m[1]), b = Number(m[2]);
    if (a > 255 || b > 255 || Number(m[3]) > 255 || Number(m[4]) > 255) return false;
    return a === 127 || a === 10 || (a === 192 && b === 168) || (a === 172 && b >= 16 && b <= 31) || (a === 169 && b === 254);
  }

  function fillConnInputs() {
    $("hostInput").value = conn.host || "";
    $("portInput").value = conn.port || 8765;
    $("tokenInput").value = conn.token || "";
    if (typeof portNumCtl !== "undefined" && portNumCtl) {
      portNumCtl.sync(conn.port || 8765);
      portNumCtl.showError("");
    }
    renderTokenField();
  }

  // ------------------------------------------------------------------ token masking (v0.1.10)

  /** Same rule as Android's SecretMask: ab••••yz (8+), a•••• (4-7), •••• (shorter), "" (none). */
  function maskToken(token) {
    var t = String(token === null || token === undefined ? "" : token).trim();
    if (!t) return "";
    if (t.length >= 8) return t.slice(0, 2) + "••••" + t.slice(-2);
    if (t.length >= 4) return t.slice(0, 1) + "••••";
    return "••••";
  }

  function tokenPreviewValue(raw) {
    var t = String(raw === null || raw === undefined ? "" : raw).trim();
    if (!t) return "토큰 없음";
    // v0.1.23: a 6-digit pairing code typed in the token field is exchanged, never saved.
    if (isPairCode(t)) return "6자리 페어링 코드 — 연결을 누르면 한 번만 교환돼요 (토큰으로 저장되지 않음)";
    return "토큰 미리보기: " + (tokenRevealed ? t : maskToken(t));
  }

  /** Applies the masked/revealed state to the token input, the 보기/숨기기 button and the preview. */
  function renderTokenField() {
    var input = $("tokenInput");
    if (input) input.type = tokenRevealed ? "text" : "password";
    var toggle = $("tokenToggle");
    if (toggle) {
      toggle.textContent = tokenRevealed ? "숨기기" : "보기";
      toggle.setAttribute("aria-pressed", tokenRevealed ? "true" : "false");
    }
    var preview = $("tokenPreview");
    if (preview) preview.textContent = tokenPreviewValue(input ? input.value : conn.token);
  }

  /**
   * v0.1.10: a pasted pairing URL holds the raw token in the host field. Move the token into the
   * masked token field and keep only host / port in the host field (pairing preview never leaves
   * the secret visible).
   */
  function adoptPairingFromHostInput() {
    var raw = $("hostInput").value.trim();
    if (!raw) return;
    var parsed = parsePairingLink(raw);
    if (!parsed.token) return;
    $("hostInput").value = parsed.host;
    if (parsed.port > 0) {
      $("portInput").value = String(parsed.port);
      if (typeof portNumCtl !== "undefined" && portNumCtl) {
        portNumCtl.sync(parsed.port);
        portNumCtl.showError("");
      }
    }
    $("tokenInput").value = parsed.token;
    tokenRevealed = false;
    renderTokenField();
  }

  /**
   * v0.1.19: unified port field — [−] [editable number] [+] [선택] with inline range error.
   * The typed port is strictly validated (1~65535): an invalid value shows
   * "잘못된 값입니다 (허용 범위: 1~65535)" and 연결 / 연결 테스트 / 원터치 복구 refuse to run.
   */
  var portNumCtl = bindNumControl({
    input: "portInput", dec: "portDec", inc: "portInc", pick: "portPick", err: "portError",
    min: 1, max: 65535, title: "포트",
    get: function () { return conn.port || 8765; },
    set: function (v) { /* the field is the source until 연결 */ }
  });

  function portInputErrorText() {
    var r = numParse($("portInput").value, 1, 65535);
    return numErrorText(r, 1, 65535);
  }

  function readConnInputs() {
    var rawHost = $("hostInput").value.trim();
    var parsed = parsePairingLink(rawHost);
    var host = parsed.host;
    var port;
    if (parsed.port > 0) {
      port = parsed.port;
    } else {
      // v0.1.19: no silent 8765 fallback — an invalid port returns null and shows the range error.
      var pr = numParse($("portInput").value, 1, 65535);
      if (!pr.valid) {
        if (portNumCtl) portNumCtl.showError(numErrorText(pr, 1, 65535));
        return null;
      }
      port = pr.value;
    }
    var token = parsed.token || $("tokenInput").value.trim();
    return { host: host, port: port, token: token };
  }

  // ------------------------------------------------------------------ 6-digit one-time pairing code (v0.1.23)
  // The PC-only /setup page shows a 6-digit code (2 min · single use · 5 wrong guesses burn it).
  // The PWA sends the code as text to POST /api/pair (same origin, no token header needed — knowing
  // the live code is the credential) and stores only the pairing token the server answers.
  // The 6-digit code itself is never saved as conn.token / localStorage.

  var pairBusy = false;
  var pairLastFailed = "";
  var pairLastInput = "";

  function pairCodeErrorText(status, data) {
    var e = data && data.error ? String(data.error) : "";
    if (e === "invalid_code") {
      var left = data && typeof data.attemptsLeft === "number" && isFinite(data.attemptsLeft) ? data.attemptsLeft : -1;
      return left >= 0
        ? "6자리 코드가 올바르지 않아요 (남은 시도 " + left + "회)."
        : "6자리 코드가 올바르지 않아요.";
    }
    if (e === "code_expired") return "코드가 만료됐어요 — PC 화면에서 새 6자리 코드를 받으세요.";
    if (e === "code_used") return "이미 사용한 코드예요 — PC 화면에서 새 6자리 코드를 받으세요.";
    if (e === "code_attempts_exceeded") return "시도 횟수를 초과했어요 — PC 화면에서 새 6자리 코드를 받으세요.";
    if (e === "invalid_code_format") return "6자리 숫자 코드를 입력하세요 (앞자리 0 포함).";
    if (e === "too_many_attempts" || status === 429) return "시도가 너무 많아요 — 잠시 후 다시 시도하세요.";
    if (e === "pairing_unavailable" || status === 404 || status === 405) {
      return "이 PC 서버는 6자리 코드를 지원하지 않아요 — PC 서버를 최신 버전으로 업데이트하세요.";
    }
    if (e === "forbidden_host" || e === "forbidden_origin") {
      return "이 주소로는 PC 서버가 요청을 거부했어요 — PC 화면에 표시된 주소로 다시 여세요.";
    }
    if (e === "network" || e === "timeout") return "PC에 연결하지 못해 6자리 코드를 확인할 수 없어요.";
    if (status >= 500) return "PC 서버 오류로 6자리 코드를 확인하지 못했어요. 다시 시도하세요.";
    return "6자리 코드를 확인하지 못했어요. 다시 시도하세요.";
  }

  function setPairCodeError(text) {
    var err = $("pairCodeErr");
    if (err) {
      err.textContent = text || "";
      err.hidden = !text;
    }
    var input = $("pairCodeInput");
    if (input && input.classList) input.classList.toggle("is-invalid", !!text);
  }

  /** The reply token must satisfy the pairing-token rule and never be another 6-digit code. */
  function isUsablePairToken(raw) {
    var t = String(raw === null || raw === undefined ? "" : raw).trim();
    if (t.length < 16 || t.length > 128 || isPairCode(t)) return false;
    for (var i = 0; i < t.length; i++) {
      var c = t.charAt(i);
      var ok = (c >= "A" && c <= "Z") || (c >= "a" && c <= "z") || (c >= "0" && c <= "9")
        || c === "-" || c === "." || c === "_" || c === "~";
      if (!ok) return false;
    }
    return true;
  }

  /**
   * v0.1.38 audit: a token typed / pasted into the connection form (or taken from a pasted
   * pairing URL) must satisfy the same rule the PC server enforces (16..128 URL/header-safe
   * characters) or be a 6-digit pairing code. Returns "" when acceptable, else the toast text.
   */
  function connectionTokenProblem(raw) {
    var t = String(raw === null || raw === undefined ? "" : raw).trim();
    if (!t) return "페어링 토큰을 입력하세요. PC 서버 화면에서 확인할 수 있어요.";
    if (isPairCode(t) || isUsablePairToken(t)) return "";
    return "페어링 토큰 형식이 올바르지 않아요 — PC 화면의 주소나 토큰을 다시 복사하세요.";
  }

  function postPairCode(code) {
    var ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
    var timer = ctrl ? setTimeout(function () { ctrl.abort(); }, 3500) : null;
    return fetch("/api/pair", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ code: code }),
      cache: "no-store",
      signal: ctrl ? ctrl.signal : undefined
    }).then(function (res) {
      return res.json().catch(function () { return {}; }).then(function (data) {
        if (timer) clearTimeout(timer);
        return { status: res.status, ok: !!res.ok, data: data || {} };
      });
    }).catch(function (err) {
      if (timer) clearTimeout(timer);
      var tag = err && err.name === "AbortError" ? "timeout" : "network";
      return { status: 0, ok: false, data: { ok: false, error: tag } };
    });
  }

  /**
   * v0.1.23: exchanges the 6-digit code in #pairCodeInput at POST /api/pair and, only on success,
   * saves the returned pairing token (never the code) and connects. The inline error under the
   * field names the reason (wrong code + tries left / expired / used / attempts exceeded / rate
   * limit / old server / network) and any edit of the field clears it right away (재입력).
   * `manual` ([코드로 연결] / Enter) retries the same code; the automatic call from the 6th digit
   * does not re-send a code that just failed.
   */
  function pairWithCode(manual) {
    if (pairBusy) return;
    var input = $("pairCodeInput");
    var code = input ? cleanPairCode(input.value) : "";
    if (input && input.value !== code) input.value = code;
    if (!isPairCode(code)) {
      setPairCodeError("6자리 숫자 코드를 입력하세요 (앞자리 0 포함).");
      return;
    }
    if (!manual && code === pairLastFailed) return;
    var t = readConnInputs();
    if (!t) { setPairCodeError(portInputErrorText()); return; }
    if (!t.host) { setPairCodeError("PC IP 주소를 확인하세요."); return; }
    pairBusy = true;
    var btn = $("pairCodeBtn");
    if (btn) btn.disabled = true;
    setPairCodeError("");
    postPairCode(code).then(function (r) {
      pairBusy = false;
      if (btn) btn.disabled = false;
      var data = r.data || {};
      if (r.ok && data.ok === true && isUsablePairToken(data.token)) {
        pairLastFailed = "";
        pairLastInput = "";
        if (input) input.value = "";
        recoveryStep = REC_STEP_NONE;
        conn.host = t.host;
        conn.port = t.port;
        conn.token = String(data.token).trim();
        conn.connected = true;
        conn.error = "";
        rttMs = -1;
        hadConnection = false;
        saveConn();
        fillConnInputs();
        $("hostInput").value = conn.host;
        $("portInput").value = String(conn.port);
        renderConnUI();
        updateSettingsSubtitles();
        api("/api/status").then(function (s) {
          if (s.ok) {
            noteServerVersion(s.data);
            probeServerCompat();
            rttMs = Math.max(0, Math.round(Number(s.ms) || 0));
            recordRttSample(rttMs);
            toast("6자리 코드로 연결됐어요: " + (conn.pcName || conn.host));
            renderConnUI();
            updateSettingsSubtitles();
          } else {
            toast("6자리 코드로 페어링됐어요 — 연결 확인은 연결 테스트를 눌러 주세요");
          }
        });
        return;
      }
      pairLastFailed = code;
      setPairCodeError(pairCodeErrorText(r.status, data));
      if (input) { try { input.focus(); input.select(); } catch (e) {} }
    });
  }

  // ------------------------------------------------------------------ pairing QR scan (v0.1.30)
  // The PC-only /setup page renders a QR holding the pairing URL
  // (http://<PC-IP>:<port>/?token=<pairing-token>). On browsers that expose the Shape Detection
  // API (BarcodeDetector) and a camera (getUserMedia — secure context only), the PWA scans it
  // and fills host / port / token. Safari and plain-http LAN pages keep the manual 6-digit code
  // field above with a guide caption; nothing is stored unless the scanned token passes the
  // same pairing-token rule (a 6-digit code goes through POST /api/pair and is never saved).

  var QR_SCAN_INTERVAL_MS = 250;
  var QR_SCAN_MAX_TICKS = 360; // about 90 seconds, then the camera is released
  var QR_SCAN_UNSUPPORTED_TEXT = "이 브라우저는 QR 스캔을 지원하지 않아요 — 아래 6자리 코드를 입력하세요.";
  // v0.1.30: a plain http:// LAN page is not a secure context, so the browser withholds the camera
  // even in browsers that do support QR scanning over https/localhost — that is a different reason
  // from an unsupported browser and gets its own guide.
  var QR_SCAN_INSECURE_TEXT = "지금 주소는 암호화되지 않은 http:// LAN 주소라 브라우저가 카메라(QR 스캔)를 막아요 — 아래 6자리 코드를 입력하세요.";
  var QR_SCAN_READY_TEXT = "PC /setup 화면의 QR을 비추거나, 아래에 6자리 코드를 입력하세요.";
  var qrScanSeq = 0;
  var qrScanStream = null;
  var qrScanTimer = null;
  var qrScanBusy = false;

  /** True only when this browser has BarcodeDetector and a camera stream API (secure context). */
  function qrScanSupported() {
    try {
      if (typeof window.BarcodeDetector !== "function") return false;
      if (!navigator.mediaDevices || typeof navigator.mediaDevices.getUserMedia !== "function") return false;
      return true;
    } catch (e) {
      return false;
    }
  }

  /**
   * v0.1.30: the guide shown when the scan button is hidden — a plain http:// LAN page (insecure
   * context, no camera API) says the address blocks the camera; any other browser without QR
   * support (e.g. Safari over https) says it is unsupported. Both keep the 6-digit code field.
   */
  function qrScanBlockedText() {
    try {
      var cameraApi = !!(navigator.mediaDevices && typeof navigator.mediaDevices.getUserMedia === "function");
      if (!cameraApi && window.isSecureContext === false) return QR_SCAN_INSECURE_TEXT;
    } catch (e) {}
    return QR_SCAN_UNSUPPORTED_TEXT;
  }

  /** A scanned host must be a plain hostname / IPv4 or a bracketed IPv6 literal — nothing else. */
  function isScannablePairHost(host) {
    var h = String(host === null || host === undefined ? "" : host).trim();
    if (!h || h.length > 255) return false;
    for (var i = 0; i < h.length; i++) {
      var c = h.charAt(i);
      var code = c.charCodeAt(0);
      if (code <= 0x20 || code === 0x7f || c === "/" || c === "\\" || c === "?" || c === "#" || c === "@" || c === "\"" || c === "'") return false;
    }
    if (h.charAt(0) === "[") {
      if (h.charAt(h.length - 1) !== "]") return false;
      var inner = h.slice(1, -1);
      if (!inner) return false;
      for (var j = 0; j < inner.length; j++) {
        var ch = inner.charAt(j);
        var ok6 = (ch >= "0" && ch <= "9") || (ch >= "a" && ch <= "f") || (ch >= "A" && ch <= "F") || ch === ":" || ch === "." || ch === "%";
        if (!ok6) return false;
      }
      return true;
    }
    for (var k = 0; k < h.length; k++) {
      var hc = h.charAt(k);
      var okh = (hc >= "a" && hc <= "z") || (hc >= "A" && hc <= "Z") || (hc >= "0" && hc <= "9") || hc === "." || hc === "-";
      if (!okh) return false;
    }
    return true;
  }

  /**
   * v0.1.30: turns raw QR text into a pairing target {host, port, token, code}, or null. Only an
   * http/https pairing URL with a valid pairing token (or a 6-digit one-time code) and a safe
   * host is accepted — a random QR code (a web link, plain text, another app's login) is refused.
   */
  function parseScannedPairing(raw) {
    var s = String(raw === null || raw === undefined ? "" : raw).trim();
    if (!s || s.length > 2048) return null;
    var lower = s.toLowerCase();
    if (lower.indexOf("http://") !== 0 && lower.indexOf("https://") !== 0) return null;
    var parsed = parsePairingLink(s);
    if (!parsed || !isScannablePairHost(parsed.host)) return null;
    var token = String(parsed.token || "").trim();
    if (!isPairCode(token) && !isUsablePairToken(token)) return null;
    var port = parsed.port;
    if (!(port >= 1 && port <= 65535)) port = conn.port >= 1 && conn.port <= 65535 ? conn.port : 8765;
    return { host: parsed.host.trim(), port: port, token: token, code: isPairCode(token) };
  }

  function setQrScanStatus(text) {
    var st = $("qrScanStatus");
    if (st) st.textContent = text || "";
  }

  /** Releases the camera tracks / timer and bumps the sequence so late callbacks are ignored. */
  function stopQrScan(hidePanel) {
    qrScanSeq++;
    if (qrScanTimer) { clearTimeout(qrScanTimer); qrScanTimer = null; }
    qrScanBusy = false;
    if (qrScanStream) {
      try {
        var tracks = qrScanStream.getTracks ? qrScanStream.getTracks() : [];
        for (var i = 0; i < tracks.length; i++) { try { tracks[i].stop(); } catch (e) {} }
      } catch (e) {}
      qrScanStream = null;
    }
    var video = $("qrScanVideo");
    if (video) {
      try { video.pause(); } catch (e) {}
      try { video.srcObject = null; } catch (e) {}
    }
    var btn = $("qrScanBtn");
    if (btn) btn.disabled = false;
    if (hidePanel !== false) {
      var p = $("qrScanPanel");
      if (p) p.hidden = true;
    }
  }

  function qrScanErrorMessage(err) {
    var name = err && err.name ? String(err.name) : "";
    if (name === "NotAllowedError" || name === "SecurityError") {
      return "카메라 권한이 거부됐어요 — 브라우저 설정에서 카메라를 허용하거나 아래 6자리 코드를 입력하세요.";
    }
    if (name === "NotFoundError" || name === "OverconstrainedError") {
      return "카메라를 찾지 못했어요 — 아래 6자리 코드를 입력하세요.";
    }
    if (name === "NotReadableError") {
      return "카메라를 열 수 없어요(다른 앱이 쓰는 중) — 아래 6자리 코드를 입력하세요.";
    }
    return "QR 스캔을 시작하지 못했어요 — 아래 6자리 코드를 입력하세요.";
  }

  function qrScanFail(seq, text) {
    if (seq !== qrScanSeq) return;
    stopQrScan(false);
    setQrScanStatus(text || "");
  }

  /**
   * v0.1.30: applies one scanned pairing QR. Returns true when accepted (the scanner closes);
   * false leaves the scan running with a guide line when the QR is not a PadRemote pairing QR.
   */
  function applyScannedPairing(raw, seq) {
    var target = parseScannedPairing(raw);
    if (!target) {
      setQrScanStatus("PadRemote 페어링 QR이 아니에요 — PC /setup 화면의 QR을 비춰 주세요.");
      return false;
    }
    if (seq !== undefined) stopQrScan(true);
    setPairCodeError("");
    $("hostInput").value = target.host;
    $("portInput").value = String(target.port);
    if (typeof portNumCtl !== "undefined" && portNumCtl) {
      portNumCtl.sync(target.port);
      portNumCtl.showError("");
    }
    if (target.code) {
      // Same one-time code flow as the manual field: POST /api/pair, never saved as a token.
      $("tokenInput").value = "";
      var pcIn = $("pairCodeInput");
      if (pcIn) pcIn.value = target.token;
      tokenRevealed = false;
      renderTokenField();
      pairLastFailed = "";
      pairLastInput = target.token;
      pairWithCode(true);
      return true;
    }
    $("pairCodeInput").value = "";
    $("tokenInput").value = target.token;
    conn.host = target.host;
    conn.port = target.port;
    conn.token = target.token;
    conn.connected = true;
    conn.error = "";
    recoveryStep = REC_STEP_NONE;
    rttMs = -1;
    hadConnection = false;
    saveConn();
    fillConnInputs();
    renderConnUI();
    updateSettingsSubtitles();
    api("/api/status").then(function (s) {
      if (s.ok) {
        noteServerVersion(s.data);
        probeServerCompat();
        rttMs = Math.max(0, Math.round(Number(s.ms) || 0));
        recordRttSample(rttMs);
        toast("QR로 연결됐어요: " + (conn.pcName || conn.host));
        renderConnUI();
        updateSettingsSubtitles();
      } else {
        toast("QR로 페어링됐어요 — 연결 확인은 연결 테스트를 눌러 주세요");
      }
    });
    return true;
  }

  /** Detects QR codes from the live video until one is read, the user stops it, or ~90 s pass. */
  function startQrDetector(seq) {
    if (seq !== qrScanSeq) return;
    if (typeof window.BarcodeDetector !== "function") {
      qrScanFail(seq, qrScanBlockedText());
      return;
    }
    var detector;
    try {
      detector = new window.BarcodeDetector({ formats: ["qr_code"] });
    } catch (e) {
      try {
        detector = new window.BarcodeDetector();
      } catch (e2) {
        qrScanFail(seq, qrScanBlockedText());
        return;
      }
    }
    setQrScanStatus("QR 코드를 찾는 중…");
    var ticks = 0;
    var errors = 0;
    function tick() {
      if (seq !== qrScanSeq) return;
      if (++ticks > QR_SCAN_MAX_TICKS) {
        stopQrScan(true);
        setPairCodeError("QR 스캔 시간이 끝났어요 — 다시 시도하거나 6자리 코드를 입력하세요.");
        return;
      }
      var video = $("qrScanVideo");
      var pending;
      try {
        pending = detector.detect(video);
      } catch (e) {
        pending = Promise.reject(e);
      }
      Promise.resolve(pending).then(function (codes) {
        if (seq !== qrScanSeq) return;
        errors = 0;
        var list = codes || [];
        for (var i = 0; i < list.length; i++) {
          var raw = list[i] && list[i].rawValue ? String(list[i].rawValue) : "";
          if (!raw) continue;
          if (applyScannedPairing(raw, seq)) return;
        }
        qrScanTimer = setTimeout(tick, QR_SCAN_INTERVAL_MS);
      }, function () {
        if (seq !== qrScanSeq) return;
        if (++errors >= 8) {
          qrScanFail(seq, "QR 스캔 중 오류가 났어요 — 아래 6자리 코드를 입력하세요.");
          return;
        }
        qrScanTimer = setTimeout(tick, QR_SCAN_INTERVAL_MS);
      });
    }
    tick();
  }

  function startQrScan() {
    if (qrScanBusy) return;
    if (!qrScanSupported()) {
      setPairCodeError(qrScanBlockedText());
      return;
    }
    var panel = $("qrScanPanel");
    var video = $("qrScanVideo");
    var btn = $("qrScanBtn");
    if (!panel || !video) return;
    qrScanBusy = true;
    if (btn) btn.disabled = true;
    panel.hidden = false;
    setQrScanStatus("카메라를 준비하는 중…");
    var seq = ++qrScanSeq;
    var got;
    try {
      got = navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: { ideal: "environment" } } });
    } catch (e) {
      qrScanBusy = false;
      if (btn) btn.disabled = false;
      setQrScanStatus(qrScanErrorMessage(e));
      return;
    }
    Promise.resolve(got).then(function (stream) {
      if (seq !== qrScanSeq) {
        // The user closed the scanner while the camera permission prompt was open.
        try {
          var ts = stream && stream.getTracks ? stream.getTracks() : [];
          for (var i = 0; i < ts.length; i++) { try { ts[i].stop(); } catch (e) {} }
        } catch (e) {}
        return;
      }
      qrScanStream = stream;
      try { video.srcObject = stream; } catch (e) {}
      var played;
      try { played = video.play(); } catch (e) { played = Promise.resolve(); }
      Promise.resolve(played).then(function () { startQrDetector(seq); }, function () { startQrDetector(seq); });
    }, function (err) {
      if (seq !== qrScanSeq) return;
      qrScanBusy = false;
      if (btn) btn.disabled = false;
      setQrScanStatus(qrScanErrorMessage(err));
    });
  }

  /** Shows the scan button only in browsers with BarcodeDetector + camera; otherwise the guide. */
  function initQrScanSupport() {
    var btn = $("qrScanBtn");
    var hint = $("qrScanHint");
    if (!btn) return;
    if (!qrScanSupported()) {
      btn.hidden = true;
      if (hint) hint.textContent = qrScanBlockedText();
      return;
    }
    btn.hidden = false;
    if (hint) hint.textContent = QR_SCAN_READY_TEXT;
    var formats = null;
    try {
      if (typeof window.BarcodeDetector.getSupportedFormats === "function") {
        formats = window.BarcodeDetector.getSupportedFormats();
      }
    } catch (e) {
      formats = null;
    }
    if (formats && typeof formats.then === "function") {
      formats.then(function (list) {
        if (!list || list.indexOf("qr_code") < 0) {
          btn.hidden = true;
          if (hint) hint.textContent = qrScanBlockedText();
        }
      }, function () {});
    }
  }

  /** v0.1.23: a 6-digit code typed into the token field is routed to the pairing field instead. */
  function routeTokenFieldPairCode(t) {
    if (!t || !isPairCode(t.token)) return false;
    var pcIn = $("pairCodeInput");
    if (pcIn) pcIn.value = cleanPairCode(t.token);
    $("tokenInput").value = "";
    renderTokenField();
    pairWithCode(true);
    return true;
  }

  function testConnection(manual) {
    var t = readConnInputs();
    if (!t) { toast(portInputErrorText()); return; }
    if (!t.host) { toast("PC IP 주소를 확인하세요."); return; }
    if (routeTokenFieldPairCode(t)) return;
    var tokenErr = connectionTokenProblem(t.token);
    if (tokenErr) { toast(tokenErr); return; }
    recoveryStep = REC_STEP_NONE;
    conn.host = t.host; conn.port = t.port; conn.token = t.token;
    saveConn();
    fillConnInputs();
    $("hostInput").value = conn.host;
    $("portInput").value = String(conn.port);
    $("tokenInput").value = conn.token;
    conn.connected = true; // allow the status call itself
    conn.error = "";
    rttMs = -1;
    api("/api/status").then(function (r) {
      if (r.ok) {
        noteServerVersion(r.data);
        probeServerCompat();
        // v0.1.15: use the RTT measured inside api() (fetch + JSON only).
        rttMs = Math.max(0, Math.round(Number(r.ms) || 0));
        recordRttSample(rttMs);
        // v0.1.11: refresh the badge/pill right away — conn.connected was pre-set above to let
        // the status call through, so setConnState() alone may not mark the UI as changed.
        renderConnUI();
        if (manual) toast("연결 테스트 성공: " + (conn.pcName || conn.host) + " (v" + ((r.data && (r.data.serverVersion || r.data.version)) || "?") + ")");
        return true;
      }
      return false;
    });
  }

  $("connConnect").addEventListener("click", function () {
    var t = readConnInputs();
    if (!t) { toast(portInputErrorText()); return; }
    if (!t.host) { toast("PC IP 주소를 확인하세요."); return; }
    if (routeTokenFieldPairCode(t)) return;
    var tokenErr2 = connectionTokenProblem(t.token);
    if (tokenErr2) { toast(tokenErr2); return; }
    recoveryStep = REC_STEP_NONE;
    conn.host = t.host; conn.port = t.port; conn.token = t.token;
    conn.connected = true; conn.error = "";
    rttMs = -1;
    hadConnection = false;
    saveConn();
    $("hostInput").value = conn.host;
    $("portInput").value = String(conn.port);
    $("tokenInput").value = conn.token;
    api("/api/status").then(function (r) {
      if (r.ok) {
        saveConn();
        noteServerVersion(r.data);
        probeServerCompat();
        // v0.1.15: use the RTT measured inside api() (fetch + JSON only).
        rttMs = Math.max(0, Math.round(Number(r.ms) || 0));
        recordRttSample(rttMs);
        toast("PC에 연결됐어요: " + (conn.pcName || conn.host));
        renderConnUI();
      }
    });
  });

  $("connDisconnect").addEventListener("click", function () {
    releaseDragLock(true);
    clearMods(true);
    recoveryStep = REC_STEP_NONE;
    conn.connected = false;
    conn.error = "";
    conn.lastFailTag = "";
    conn.pcName = "";
    conn.serverVersion = "";
    conn.serverCompat = "";
    rttMs = -1;
    rttSamples = [];
    hadConnection = false;
    saveConn();
    renderConnUI();
    if ($("pairCodeInput")) $("pairCodeInput").value = "";
    setPairCodeError("");
    toast("연결을 해제했어요.");
  });

  $("connTest").addEventListener("click", function () { testConnection(true); });

  // v0.1.10: token 보기/숨기기 + 복사, pairing-URL extraction and one-tap recovery wiring.
  if ($("tokenToggle")) {
    $("tokenToggle").addEventListener("click", function () {
      tokenRevealed = !tokenRevealed;
      renderTokenField();
    });
  }
  if ($("tokenCopy")) {
    $("tokenCopy").addEventListener("click", function () {
      var token = String($("tokenInput").value || conn.token || "").trim();
      if (!token) { toast("토큰 없음"); return; }
      copyFromButton($("tokenCopy"), token, "토큰을 복사했어요");
    });
  }
  if ($("tokenInput")) {
    $("tokenInput").addEventListener("input", function () { renderTokenField(); });
  }
  // v0.1.23: 6-digit pairing code field — digits only, automatic exchange on the 6th digit, any
  // edit clears the previous inline error (재입력), Enter or [코드로 연결] retries the same code.
  if ($("pairCodeInput")) {
    $("pairCodeInput").addEventListener("input", function () {
      var input = $("pairCodeInput");
      var clean = cleanPairCode(input.value);
      if (input.value !== clean) input.value = clean;
      // A real edit (the digit string changed) clears the previous inline error at once (재입력)
      // and re-arms the automatic exchange; an input event with the same code (repeated
      // keystroke, IME) does not resend a code that just failed.
      if (clean !== pairLastInput) {
        pairLastInput = clean;
        pairLastFailed = "";
        setPairCodeError("");
      }
      if (isPairCode(clean)) pairWithCode(false);
    });
    $("pairCodeInput").addEventListener("keydown", function (ev) {
      if (ev && ev.key === "Enter") {
        if (ev.preventDefault) ev.preventDefault();
        pairWithCode(true);
      }
    });
  }
  if ($("pairCodeBtn")) {
    $("pairCodeBtn").addEventListener("click", function () { pairWithCode(true); });
  }
  // v0.1.30: pairing QR scan button + close; stop the camera when the page is hidden or left.
  if ($("qrScanBtn")) {
    $("qrScanBtn").addEventListener("click", function () { startQrScan(); });
  }
  if ($("qrScanStop")) {
    $("qrScanStop").addEventListener("click", function () {
      stopQrScan(true);
      setPairCodeError("");
    });
  }
  document.addEventListener("visibilitychange", function () {
    if (document.hidden && qrScanBusy) stopQrScan(true);
  });
  window.addEventListener("pagehide", function () {
    if (qrScanBusy) stopQrScan(true);
  });
  if ($("hostInput")) {
    $("hostInput").addEventListener("blur", adoptPairingFromHostInput);
    $("hostInput").addEventListener("change", adoptPairingFromHostInput);
  }
  if ($("oneTapRecover")) {
    $("oneTapRecover").addEventListener("click", function () { runOneTapRecovery(); });
  }
  // v0.1.14: quick reconnect button under the trackpad status card.
  if ($("padQuickRetry")) {
    $("padQuickRetry").addEventListener("click", function () { runOneTapRecovery(); });
  }

  $("connCopyCmd").addEventListener("click", function () {
    var t = readConnInputs();
    if (!t) { toast(portInputErrorText()); return; }
    var cmd = "py -3 padremote_server.py --port " + t.port;
    // v0.1.4: the button itself shows "✓ 복사됨" (COPY_FEEDBACK_MS) on success.
    copyFromButton($("connCopyCmd"), cmd, "명령을 복사했어요: " + cmd);
  });

  // ------------------------------------------------------------------ connection diagnostics (v0.0.9)

  // Same plain-text block as the Android app's "연결 진단 복사" (ConnectionDiagnostics): app
  // version, PC endpoint, connection state, PC server version + compatibility verdict, RTT and
  // the last success / last attempt times. The pairing token is deliberately NOT an input of
  // buildConnectionDiagnostics(): the click handler passes plain values (never conn or its
  // token field), so the copied text can never carry the token. Free-form values pass through
  // diagOneLine() which strips control characters / line breaks so they cannot forge lines.
  var DIAG_MIN_COMPAT = MIN_SERVER_COMPAT;

  function diagOneLine(value, max) {
    if (value === null || value === undefined || !(max > 0)) return "";
    var s = String(value);
    var out = "";
    for (var i = 0; i < s.length; ) {
      if (out.length >= max) break;
      var c = s.charCodeAt(i);
      // v0.1.5: keep a surrogate pair (emoji) whole and only when both units fit; a cut between
      // the halves left a lone high surrogate in the copied diagnostics block.
      if (c >= 0xD800 && c <= 0xDBFF) {
        var d = i + 1 < s.length ? s.charCodeAt(i + 1) : 0;
        if (d >= 0xDC00 && d <= 0xDFFF) {
          if (out.length + 2 > max) break;
          out += s.charAt(i) + s.charAt(i + 1);
          i += 2;
          continue;
        }
        out += "?"; i++; continue;
      }
      if (c >= 0xDC00 && c <= 0xDFFF) { out += "?"; i++; continue; }
      // v0.1.3: U+2028 / U+2029 are line breaks even though they are not C0/C1 controls.
      if (c < 0x20 || c === 0x7f || (c >= 0x80 && c <= 0x9f) || c === 0x2028 || c === 0x2029) out += " ";
      else out += s.charAt(i);
      i++;
    }
    return out.replace(/^\s+|\s+$/g, "");
  }

  function diagAge(ts, nowMs) {
    var t = Number(ts);
    if (!isFinite(t) || t <= 0) return "";
    var now = Number(nowMs);
    if (!isFinite(now)) now = Date.now();
    var sec = Math.max(0, Math.round((now - t) / 1000));
    if (sec < 60) return "방금 전";
    var min = Math.round(sec / 60);
    if (min < 60) return min + "분 전";
    var hr = Math.round(min / 60);
    if (hr < 24) return hr + "시간 전";
    return Math.round(hr / 24) + "일 전";
  }

  function diagVersion(value) {
    var v = diagOneLine(value, 24).replace(/^v/i, "");
    return /^[0-9A-Za-z._?+\-]+$/.test(v) ? v : "";
  }

  function buildConnectionDiagnostics(d) {
    var lines = ["PadRemote 연결 진단"];
    lines.push("앱 버전: v" + diagOneLine(d.appVersion, 24) + " (PWA)");
    var host = diagOneLine(d.host, 253);
    var port = Number(d.port);
    if (!(port >= 1 && port <= 65535) || Math.round(port) !== port) port = 8765;
    var endpoint = (host || "?") + ":" + port;
    var label = diagOneLine(reportRedactSecrets(diagOneLine(d.label, 256)), 64);
    lines.push(label ? "PC: " + label + " (" + endpoint + ")" : "PC: " + endpoint);
    if (!d.configured) {
      lines.push("설정: PC 주소나 토큰이 비어 있어요");
      return lines.join("\n");
    }
    var state;
    if (d.connected) state = "연결됨";
    else if (d.errorTag) state = "연결 실패 (" + diagOneLine(d.errorTag, 24) + ")";
    else state = "확인 안 됨";
    lines.push("상태: " + state);
    var ver = diagVersion(d.serverVersion);
    var compatText;
    if (d.serverCompat === "ok") compatText = "호환 가능 (최소 v" + DIAG_MIN_COMPAT + ")";
    else if (d.serverCompat === "outdated") compatText = "구버전 (최소 v" + DIAG_MIN_COMPAT + " 필요)";
    else compatText = "호환 여부 확인 안 됨";
    if (!ver) lines.push("PC 서버: 버전 확인 안 됨 (최소 v" + DIAG_MIN_COMPAT + " 필요)");
    else lines.push("PC 서버: v" + ver + " · " + compatText);
    var ms = Number(d.rttMs);
    if (!isFinite(ms) || ms < 0) lines.push("RTT: 확인 안 됨");
    else {
      ms = Math.round(ms);
      if (ms > 60000) ms = 60000;
      lines.push("RTT: 상태 " + ms + "ms");
    }
    var nowMs = Number(d.nowMs) || Date.now();
    var okAt = Number(d.lastOkAt);
    lines.push((isFinite(okAt) && okAt > 0) ? "마지막 성공: " + (diagAge(okAt, nowMs) || "?") : "마지막 성공: 없음");
    var failAt = Number(d.lastFailAt);
    if (d.lastFailAt && !d.connected) {
      var tag = diagOneLine(d.lastFailTag, 24) || "?";
      lines.push("마지막 시도: " + ((isFinite(failAt) && failAt > 0) ? (diagAge(failAt, nowMs) || "?") : "?") + " · 실패 (" + tag + ")");
    } else {
      lines.push("마지막 실패: 없음");
    }
    return lines.join("\n");
  }

  if ($("connDiagCopy")) {
    $("connDiagCopy").addEventListener("click", function () {
      // Only plain values are passed to the builder; the token is not one of them.
      var text = buildConnectionDiagnostics({
        appVersion: APP_VERSION,
        label: conn.pcName || "",
        host: conn.host || "",
        port: conn.port || 8765,
        configured: configured(),
        connected: !!conn.connected,
        errorTag: conn.error || "",
        serverVersion: conn.serverVersion || "",
        serverCompat: conn.serverCompat || "",
        rttMs: rttMs,
        lastOkAt: conn.lastOkAt || 0,
        lastFailAt: conn.lastFailAt || 0,
        lastFailTag: conn.lastFailTag || "",
        nowMs: Date.now()
      });
      copyFromButton($("connDiagCopy"), text, "연결 진단을 복사했어요 (토큰 제외)");
    });
  }

  // ------------------------------------------------------------------ JSON backup (v0.0.5)

  /**
   * v0.1.5: one-line backup card status — the last JSON backup time (local stamp + age) and how
   * many PCs are saved (the PWA keeps one PC connection). Saved in localStorage only after an
   * export actually started; "아직 없음" until then.
   */
  function backupStampText(ms) {
    var d = new Date(ms);
    if (!isFinite(d.getTime())) return "";
    function p2(n) { return (n < 10 ? "0" : "") + n; }
    return (d.getMonth() + 1) + "월 " + d.getDate() + "일 " + p2(d.getHours()) + ":" + p2(d.getMinutes());
  }
  function backupAgeText(ms) {
    var s = Math.max(0, Math.round((Date.now() - ms) / 1000));
    if (s < 60) return "방금 전";
    if (s < 3600) return Math.max(1, Math.floor(s / 60)) + "분 전";
    if (s < 86400) return Math.max(1, Math.floor(s / 3600)) + "시간 전";
    return Math.max(1, Math.floor(s / 86400)) + "일 전";
  }
  function renderBackupLast() {
    var el = $("backupLast");
    if (!el) return;
    var when = lastBackupAt > 0
      ? backupStampText(lastBackupAt) + " (" + backupAgeText(lastBackupAt) + ")"
      : "아직 없음";
    var pcs = conn.host ? 1 : 0;
    var hint = "";
    if (lastBackupAt > 0 && lastBackupSig) {
      var nowSig = "";
      try { nowSig = backupSignature(buildBackupJson(false)); } catch (e) { nowSig = ""; }
      if (nowSig) hint = " · " + (lastBackupSig === nowSig ? "지금과 같음" : "이후 변경됨");
    }
    el.textContent = "마지막 JSON 백업: " + when + " · 저장된 PC " + pcs + "대" + hint;
  }
  /**
   * v0.1.6: works the same as Android's RemoteBackup.backupSignature — a text fingerprint of
   * what a backup carries (PC profile without its token, URL/shortcut chips, trackpad settings),
   * so the fingerprint saved at export tells "지금과 같음" from "이후 변경됨" on the backup card.
   */
  function backupSignature(doc) {
    var parts = [];
    ((doc && doc.profiles) || []).forEach(function (p) {
      parts.push(["P", p.id || "", p.label || "", p.host || "", p.port || 0, p.mac || ""].join("|"));
    });
    ((doc && doc.urlChips) || []).forEach(function (c) {
      parts.push(["U", c.label || "", c.url || ""].join("|"));
    });
    ((doc && doc.keyChips) || []).forEach(function (c) {
      parts.push(["K", c.label || "", c.action || ""].join("|"));
    });
    var s = (doc && doc.settings) || {};
    parts.push(["S", s.cursorSens, s.scrollSens, !!s.tapClick, !!s.naturalScroll, !!s.haptics].join("|"));
    return parts.join("\n");
  }

  // Same document shape as the Android RemoteBackup (app / version / profiles / urlChips /
  // keyChips / settings). Pairing tokens are left out unless the user ticks "백업에 토큰 포함".
  var BACKUP_APP = "PadRemote";
  // v0.0.9: schema marker next to the version. v1 backups written before v0.0.9 have no schema
  // member and still import; any other top-level schema value is refused.
  var BACKUP_SCHEMA = "PadRemote.backup.v1";
  var BACKUP_VERSION = 1;
  var BACKUP_MAX_BYTES = 262144;
  var BACKUP_MAX_DEPTH = 64;

  function backupFileName() {
    var d = new Date();
    function p2(n) { return (n < 10 ? "0" : "") + n; }
    return "PadRemote-backup-" + d.getFullYear() + p2(d.getMonth() + 1) + p2(d.getDate()) + "-" + p2(d.getHours()) + p2(d.getMinutes()) + ".json";
  }

  function buildBackupJson(includeTokens) {
    var profile = {
      id: "current",
      label: cutUnits(cleanLabelText(conn.pcName || ""), 40),
      host: conn.host || "",
      port: conn.port || 8765,
      token: includeTokens ? (conn.token || "") : "",
      mac: ""
    };
    return {
      app: BACKUP_APP,
      schema: BACKUP_SCHEMA,
      version: BACKUP_VERSION,
      exportedAt: Date.now(),
      includeTokens: !!includeTokens,
      profiles: profile.host ? [profile] : [],
      urlChips: urlChips.map(function (c) { return { label: c.label, url: c.url }; }),
      keyChips: keyChips.map(function (c) { return { label: c.label, action: c.action }; }),
      settings: {
        cursorSens: settings.cursorSens,
        scrollSens: settings.scrollSens,
        tapClick: !!settings.tapClick,
        naturalScroll: !!settings.naturalScroll,
        haptics: !!settings.haptics
      }
    };
  }

  function clampSensValue(v, def) {
    var n = Number(v);
    if (!isFinite(n)) return def;
    n = Math.round(n / 5) * 5;
    return Math.max(20, Math.min(300, n));
  }

  function syncSettingsUI() {
    [
      ["cursorSens", "cursorSens2", "cursorSensVal", "cursorSensVal2", "cursorSens"],
      ["scrollSens", "scrollSens2", "scrollSensVal", "scrollSensVal2", "scrollSens"]
    ].forEach(function (p) {
      var r1 = $(p[0]), r2 = $(p[1]);
      if (!r1 || !r2) return;
      r1.value = settings[p[4]]; r2.value = settings[p[4]];
      $(p[2]).textContent = settings[p[4]] + "%";
      $(p[3]).textContent = settings[p[4]] + "%";
      updateRangeFill(r1); updateRangeFill(r2);
    });
    if ($("setTapClick")) $("setTapClick").checked = !!settings.tapClick;
    if ($("setNaturalScroll")) $("setNaturalScroll").checked = !!settings.naturalScroll;
    if ($("setHaptics")) $("setHaptics").checked = !!settings.haptics;
    if ($("setKeepAwake")) $("setKeepAwake").checked = !!settings.keepAwake;
    if (typeof syncNumericUI === "function") syncNumericUI();
  }

  /**
   * Validates/normalizes imported chips of one kind and counts added / updated / skipped.
   * The PWA replaces its chip list with the backup's list (same as v0.0.5); the counts feed the
   * restore result note under the backup buttons (v0.0.6).
   */
  function mergeImportedChips(kind, rawList, summary) {
    var current = kind === "url" ? urlChips : keyChips;
    var out = [];
    var added = 0, updated = 0, skipped = 0;
    if (!Array.isArray(rawList)) rawList = [];
    for (var i = 0; i < rawList.length; i++) {
      var c = rawList[i];
      if (!c || typeof c !== "object") { summary.skippedInvalid++; skipped++; continue; }
      var chip = null;
      if (kind === "url") {
        if (typeof c.url !== "string") { summary.skippedInvalid++; skipped++; continue; }
        var u = normalizeOpenUrl(c.url);
        if (!u) { summary.skippedInvalid++; skipped++; continue; }
        var label = (typeof c.label === "string" ? cutUnits(cleanLabelText(c.label), 24) : "") || hostOf(u);
        chip = { label: label, url: u };
      } else {
        if (typeof c.action !== "string" || KEY_ACTIONS.indexOf(c.action) < 0) { summary.skippedInvalid++; skipped++; continue; }
        var kl = (typeof c.label === "string" ? cutUnits(cleanLabelText(c.label), 24) : "") || KEY_LABELS[c.action] || c.action;
        chip = { label: kl, action: c.action };
      }
      var dup = false;
      for (var j = 0; j < out.length; j++) {
        var o = out[j];
        if (kind === "url" ? o.url === chip.url : o.action === chip.action) { dup = true; break; }
      }
      if (dup) { summary.skippedDuplicate++; skipped++; continue; }
      if (out.length >= MAX_CHIPS) { summary.skippedCap++; skipped++; continue; }
      var existed = false;
      for (var k = 0; k < current.length; k++) {
        var cur = current[k];
        if (kind === "url" ? cur.url === chip.url : cur.action === chip.action) { existed = true; break; }
      }
      if (existed) updated++; else added++;
      out.push(chip);
    }
    return { list: out, added: added, updated: updated, skipped: skipped };
  }

  /**
   * v0.0.9: true when the JSON text nests objects/arrays deeper than limit levels (a backup
   * document is 3 levels deep). Scans the raw text while skipping string literals and escapes,
   * so a huge nesting (100,000 arrays) is rejected before the engine's JSON.parse recurses.
   */
  function backupNestingExceeds(text, limit) {
    var depth = 0;
    var inString = false;
    var escaped = false;
    for (var i = 0; i < text.length; i++) {
      var ch = text.charAt(i);
      if (inString) {
        if (escaped) escaped = false;
        else if (ch === "\\") escaped = true;
        else if (ch === '"') inString = false;
        continue;
      }
      if (ch === '"') { inString = true; continue; }
      if (ch === "{" || ch === "[") {
        depth++;
        if (depth > limit) return true;
      } else if (ch === "}" || ch === "]") {
        depth--;
      }
    }
    return false;
  }

  /**
   * v0.1.3: UTF-8 encoded byte length of a JS string, stopping as soon as the cap is passed
   * (surrogate pairs 4 bytes, a lone surrogate 3 bytes — the same rule as RemoteBackup.utf8Length).
   * The backup cap is 256 KiB of UTF-8: counting UTF-16 code units let 87,000 Korean characters
   * (3 bytes each) pass as "87k".
   */
  function backupUtf8Bytes(text, cap) {
    var bytes = 0;
    for (var i = 0; i < text.length; i++) {
      var c = text.charCodeAt(i);
      if (c < 0x80) bytes += 1;
      else if (c < 0x800) bytes += 2;
      else if (c >= 0xd800 && c <= 0xdbff && i + 1 < text.length) {
        var lo = text.charCodeAt(i + 1);
        if (lo >= 0xdc00 && lo <= 0xdfff) { bytes += 4; i++; }
        else bytes += 3;
      } else bytes += 3;
      if (bytes > cap) return bytes;
    }
    return bytes;
  }

  /**
   * v0.0.9: parses backup text with a BOM strip, size cap, nesting cap (64) and a root-object
   * requirement. Returns the parsed top-level object or null.
   * v0.1.3: the size cap is checked in UTF-8 bytes (backupUtf8Bytes), not UTF-16 code units, and
   * a BOM after leading whitespace is refused like any other mid-document BOM.
   */
  function parseBackupText(text) {
    if (typeof text !== "string") return null;
    var s = text;
    if (s.charCodeAt(0) === 0xfeff) s = s.slice(1);
    s = s.trim();
    if (!s || s.length > BACKUP_MAX_BYTES) return null;
    if (backupUtf8Bytes(s, BACKUP_MAX_BYTES) > BACKUP_MAX_BYTES) return null;
    if (s.charAt(0) !== "{") return null;
    if (backupNestingExceeds(s, BACKUP_MAX_DEPTH)) return null;
    try {
      return JSON.parse(s);
    } catch (e) {
      return null;
    }
  }

  /** True when key is an own top-level member of obj (never inherited). */
  function backupOwn(obj, key) {
    return Object.prototype.hasOwnProperty.call(obj, key);
  }

  // ------------------------------------------------------------------ v0.1.10 strict backup validation

  /**
   * Validates a parsed backup object strictly before anything is applied: explicit schema /
   * version check, strict types for every structural member and every settings member. Returns
   * {ok, field, reason} naming the exact invalid field — nothing is touched on failure.
   */
  function validateBackupObject(obj) {
    if (!obj || typeof obj !== "object" || Array.isArray(obj)) {
      return { ok: false, code: "not_object", field: "root", reason: "JSON 최상위가 객체가 아니에요" };
    }
    if (!backupOwn(obj, "app") || obj.app !== BACKUP_APP) {
      return { ok: false, code: "wrong_app", field: "app", reason: "PadRemote 백업이 아니에요 (app 값이 PadRemote가 아님)" };
    }
    if (!backupOwn(obj, "version") || typeof obj.version !== "number" || !isFinite(obj.version)
        || Math.floor(obj.version) !== obj.version || obj.version < 1) {
      return { ok: false, code: "bad_version", field: "version", reason: "version이 1이 아니에요" };
    }
    if (obj.version > BACKUP_VERSION) {
      return { ok: false, code: "version_too_new", field: "version", reason: "이 앱보다 새 버전(" + obj.version + ")의 백업이라 열 수 없어요" };
    }
    if (backupOwn(obj, "schema")) {
      if (typeof obj.schema !== "string") {
        return { ok: false, code: "invalid_type", field: "schema", reason: "형식(타입)이 올바르지 않아요: schema" };
      }
      if (obj.schema !== BACKUP_SCHEMA) {
        return { ok: false, code: "bad_schema", field: "schema", reason: "schema 값이 PadRemote.backup.v1이 아니에요" };
      }
    }
    if (backupOwn(obj, "exportedAt")) {
      var e = obj.exportedAt;
      if (typeof e !== "number" || !isFinite(e) || Math.floor(e) !== e) {
        return { ok: false, code: "invalid_type", field: "exportedAt", reason: "형식(타입)이 올바르지 않아요: exportedAt" };
      }
      if (e < 0 || e > BACKUP_MAX_AT_MS) {
        return { ok: false, code: "out_of_range", field: "exportedAt", reason: "값이 허용 범위를 벗어났어요: exportedAt" };
      }
    }
    if (backupOwn(obj, "includeTokens") && typeof obj.includeTokens !== "boolean") {
      return { ok: false, code: "invalid_type", field: "includeTokens", reason: "형식(타입)이 올바르지 않아요: includeTokens" };
    }
    var arrFields = ["profiles", "urlChips", "keyChips"];
    for (var i = 0; i < arrFields.length; i++) {
      var f = arrFields[i];
      if (backupOwn(obj, f) && !Array.isArray(obj[f])) {
        return { ok: false, code: "invalid_type", field: f, reason: "형식(타입)이 올바르지 않아요: " + f };
      }
    }
    if (backupOwn(obj, "settings")) {
      var st = obj.settings;
      if (!st || typeof st !== "object" || Array.isArray(st)) {
        return { ok: false, code: "invalid_type", field: "settings", reason: "형식(타입)이 올바르지 않아요: settings" };
      }
      var nums = ["cursorSens", "scrollSens"];
      for (var n = 0; n < nums.length; n++) {
        var nk = nums[n];
        if (backupOwn(st, nk) && (typeof st[nk] !== "number" || !isFinite(st[nk]))) {
          return { ok: false, code: "invalid_type", field: "settings." + nk, reason: "형식(타입)이 올바르지 않아요: settings." + nk };
        }
      }
      var bools = ["tapClick", "naturalScroll", "haptics"];
      for (var b = 0; b < bools.length; b++) {
        var bk = bools[b];
        if (backupOwn(st, bk) && typeof st[bk] !== "boolean") {
          return { ok: false, code: "invalid_type", field: "settings." + bk, reason: "형식(타입)이 올바르지 않아요: settings." + bk };
        }
      }
    }
    return { ok: true };
  }

  /** Full text validation (size cap, depth cap, JSON syntax, object shape) with a clear reason. */
  function validateBackupText(text) {
    if (typeof text !== "string") {
      return { ok: false, code: "empty", field: "document", reason: "파일이 비어 있어요" };
    }
    var s = text;
    if (s.charCodeAt(0) === 0xfeff) s = s.slice(1);
    s = s.trim();
    if (!s) return { ok: false, code: "empty", field: "document", reason: "파일이 비어 있어요" };
    if (s.length > BACKUP_MAX_BYTES || backupUtf8Bytes(s, BACKUP_MAX_BYTES) > BACKUP_MAX_BYTES) {
      return { ok: false, code: "too_large", field: "document", reason: "파일이 너무 커요 (최대 256 KB)" };
    }
    if (s.charAt(0) !== "{") {
      return { ok: false, code: "not_object", field: "root", reason: "JSON 최상위가 객체가 아니에요" };
    }
    if (backupNestingExceeds(s, BACKUP_MAX_DEPTH)) {
      return { ok: false, code: "too_deep", field: "root", reason: "JSON 중첩이 너무 깊어요 (최대 64단계)" };
    }
    var obj;
    try {
      obj = JSON.parse(s);
    } catch (e) {
      return { ok: false, code: "invalid_json", field: "document", reason: "JSON 형식이 올바르지 않아요" };
    }
    var shape = validateBackupObject(obj);
    if (!shape.ok) return shape;
    return { ok: true, obj: obj };
  }

  /** Two-line human-readable rejection: exact invalid field + reason. */
  function backupRejectText(detail) {
    var field = detail && detail.field && detail.field !== "document" ? detail.field : "문서 전체";
    var reason = detail && detail.reason ? detail.reason : "JSON 형식이 올바르지 않아요";
    return "문제 항목: " + field + "\n이유: " + reason;
  }

  /** Shows a validation rejection without touching any local profile / chip / setting. */
  function showBackupReject(detail) {
    var resultEl = $("backupResult");
    if (resultEl) {
      resultEl.textContent = backupRejectText(detail);
      resultEl.hidden = false;
    }
    toast("백업 파일을 적용하지 않았어요: " + ((detail && detail.reason) ? detail.reason : ""), 3200);
  }

  /**
   * Applies a parsed backup object (same shape as the Android RemoteBackup export) and returns
   * the restore summary, or null when the file is not a PadRemote backup (v0.0.6).
   * v0.0.9: only own TOP-LEVEL members of the root object are read — a nested meta object such
   * as {"meta":{"app":"OtherApp","profiles":[...]}} is never mistaken for the backup root,
   * and a nested profiles / urlChips / keyChips / settings member is never imported.
   */
  function applyBackupObject(obj) {
    if (!obj || typeof obj !== "object" || Array.isArray(obj)) return null;
    if (!backupOwn(obj, "app") || obj.app !== BACKUP_APP) return null;
    if (!backupOwn(obj, "version") || typeof obj.version !== "number" || obj.version < 1 || obj.version > BACKUP_VERSION) return null;
    if (backupOwn(obj, "schema") && obj.schema !== BACKUP_SCHEMA) return null;
    // v0.1.7: capture this device's setup before the restore for the difference summary.
    var beforeDoc = buildBackupJson(false);
    var summary = {
      profilesAdded: 0, profilesUpdated: 0, profilesSkipped: 0,
      urlChipsAdded: 0, urlChipsUpdated: 0, urlChipsSkipped: 0,
      keyChipsAdded: 0, keyChipsUpdated: 0, keyChipsSkipped: 0,
      skippedInvalid: 0, skippedDuplicate: 0, skippedCap: 0, settingsApplied: false
    };
    var urls = mergeImportedChips("url", backupOwn(obj, "urlChips") ? obj.urlChips : null, summary);
    urlChips = urls.list;
    summary.urlChipsAdded = urls.added;
    summary.urlChipsUpdated = urls.updated;
    summary.urlChipsSkipped = urls.skipped;
    var keys = mergeImportedChips("key", backupOwn(obj, "keyChips") ? obj.keyChips : null, summary);
    keyChips = keys.list;
    summary.keyChipsAdded = keys.added;
    summary.keyChipsUpdated = keys.updated;
    summary.keyChipsSkipped = keys.skipped;
    var restoredCounts = { profiles: 0, urlChips: urls.list.length, keyChips: keys.list.length };
    saveUrlChips();
    saveKeyChips();
    var rawSettings = backupOwn(obj, "settings") ? obj.settings : null;
    var s = (rawSettings && typeof rawSettings === "object" && !Array.isArray(rawSettings)) ? rawSettings : {};
    if (typeof s.cursorSens === "number") settings.cursorSens = clampSensValue(s.cursorSens, settings.cursorSens);
    if (typeof s.scrollSens === "number") settings.scrollSens = clampSensValue(s.scrollSens, settings.scrollSens);
    if (typeof s.tapClick === "boolean") settings.tapClick = s.tapClick;
    if (typeof s.naturalScroll === "boolean") settings.naturalScroll = s.naturalScroll;
    if (typeof s.haptics === "boolean") settings.haptics = s.haptics;
    summary.settingsApplied = true;
    saveSettings();
    syncSettingsUI();
    // Connection: the PWA keeps one PC connection, so the first valid profile is applied. An
    // empty token keeps the current token when the host matches (token-free backup).
    var list = backupOwn(obj, "profiles") ? obj.profiles : null;
    if (!Array.isArray(list)) list = [];
    var applied = false;
    for (var i = 0; i < list.length; i++) {
      var prof = list[i];
      if (!prof || typeof prof !== "object" || typeof prof.host !== "string") {
        summary.profilesSkipped++; summary.skippedInvalid++; continue;
      }
      var host = cutUnits(prof.host.trim(), 253);
      if (!/^[A-Za-z0-9._:\[\]-]{1,253}$/.test(host)) {
        summary.profilesSkipped++; summary.skippedInvalid++; continue;
      }
      // v0.1.38 audit: a restored port must be a real integer 1..65535 — Number(true) is 1 and
      // 8765.5 passed the old range check, saving an unroutable port on the connection.
      var rawPort = prof.port;
      var port = typeof rawPort === "number"
          ? rawPort
          : (typeof rawPort === "string" && /^\d{1,5}$/.test(rawPort.trim()) ? Number(rawPort.trim()) : NaN);
      if (!(port >= 1 && port <= 65535) || Math.round(port) !== port) {
        summary.profilesSkipped++; summary.skippedInvalid++; continue;
      }
      if (applied) {
        summary.profilesSkipped++; summary.skippedCap++; continue;
      }
      var tok = (typeof prof.token === "string" ? prof.token.trim() : "");
      // v0.1.38 audit: a restored token must satisfy the same pairing-token rule as the connect
      // form (16..128 URL/header-safe characters, never a 6-digit code). A malformed token saved
      // here made configured() true while every request answered 401 (Android RemoteBackup
      // already drops such a token on import).
      if (tok && !isUsablePairToken(tok)) tok = "";
      if (!tok && conn.host === host) tok = conn.token || "";
      var same = conn.host === host && conn.port === port && !!(conn.token || "");
      conn.host = host; conn.port = port; conn.token = tok;
      conn.connected = !!tok;
      conn.error = "";
      conn.serverCompat = "";
      conn.serverVersion = "";
      saveConn();
      fillConnInputs();
      renderConnUI();
      if (configured()) { conn.connected = true; startPing(); }
      if (same) summary.profilesUpdated++; else summary.profilesAdded++;
      restoredCounts.profiles = 1;
      applied = true;
    }
    renderUrlChips();
    renderKeyChips();
    renderServerCompat();
    // v0.1.7: difference summary against this device before the restore.
    summary.delta = restoreDeltaText(beforeDoc, obj, buildBackupJson(false), restoredCounts);
    return summary;
  }

  // v0.1.7: latest backup stamp shown (ms) — 9999-12-31 23:59 at UTC+14, so the local
  // yyyy-MM-dd HH:mm date is always 16 characters with a four-digit year in every time zone.
  var BACKUP_MAX_AT_MS = 253402250399999;

  /** v0.1.7: backup stamp as "yyyy-MM-dd HH:mm" ("" when missing / out of range / not an integer). */
  function backupExportedAtLabel(ms) {
    var n = Number(ms);
    if (!isFinite(n) || n <= 0 || Math.floor(n) !== n || n > BACKUP_MAX_AT_MS) return "";
    var d = new Date(n);
    if (!isFinite(d.getTime())) return "";
    var y = d.getFullYear();
    if (y < 1000 || y > 9999) return "";
    function p2(v) { return (v < 10 ? "0" : "") + v; }
    return ("000" + y).slice(-4) + "-" + p2(d.getMonth() + 1) + "-" + p2(d.getDate()) + " " + p2(d.getHours()) + ":" + p2(d.getMinutes());
  }

  /** v0.1.7: "PC 2대 · URL 칩 1개 · 단축키 칩 1개". */
  function backupCountsText(c) {
    return "PC " + Math.max(0, c.profiles | 0) + "대 · URL 칩 " + Math.max(0, c.urlChips | 0) + "개 · 단축키 칩 " + Math.max(0, c.keyChips | 0) + "개";
  }

  function backupSigned(n) { return n > 0 ? "+" + n : (n < 0 ? "-" + (-n) : "0"); }

  /**
   * v0.1.7: difference summary shown under the restore result (same wording as the Android
   * RestoreDelta):
   *   복원 전 이 기기: PC 1대 · URL 칩 2개 · 단축키 칩 1개
   *   달라진 점: PC 1 → 2대 (+1) · URL 칩 2 → 3개 (+1)
   *   이번에 복원한 백업: 2026-12-26 15:40 · PC 2대 · URL 칩 1개 · 단축키 칩 1개
   * When counts are all equal, the content fingerprints decide (nothing changed vs 내용이 달라졌습니다).
   */
  function restoreDeltaText(beforeDoc, restoredDoc, afterDoc, restoredCounts) {
    var b = { profiles: ((beforeDoc && beforeDoc.profiles) || []).length, urlChips: ((beforeDoc && beforeDoc.urlChips) || []).length, keyChips: ((beforeDoc && beforeDoc.keyChips) || []).length };
    var a = { profiles: ((afterDoc && afterDoc.profiles) || []).length, urlChips: ((afterDoc && afterDoc.urlChips) || []).length, keyChips: ((afterDoc && afterDoc.keyChips) || []).length };
    var lines = ["복원 전 이 기기: " + backupCountsText(b)];
    var changed = [];
    if (a.profiles !== b.profiles) changed.push("PC " + b.profiles + " → " + a.profiles + "대 (" + backupSigned(a.profiles - b.profiles) + ")");
    if (a.urlChips !== b.urlChips) changed.push("URL 칩 " + b.urlChips + " → " + a.urlChips + "개 (" + backupSigned(a.urlChips - b.urlChips) + ")");
    if (a.keyChips !== b.keyChips) changed.push("단축키 칩 " + b.keyChips + " → " + a.keyChips + "개 (" + backupSigned(a.keyChips - b.keyChips) + ")");
    if (changed.length) lines.push("달라진 점: " + changed.join(" · "));
    else if (backupSignature(beforeDoc) === backupSignature(afterDoc)) lines.push("달라진 점: 없음 — 복원 전 이 기기와 내용이 같습니다.");
    else lines.push("달라진 점: 개수는 같지만 내용이 달라졌습니다");
    var when = restoredDoc ? backupExportedAtLabel(restoredDoc.exportedAt) : "";
    if (when && restoredCounts) lines.push("이번에 복원한 백업: " + when + " · " + backupCountsText(restoredCounts));
    return lines.join("\n");
  }

  function backupSummaryText(summary) {
    var lines = [
      "PC 프로필 — 추가 " + summary.profilesAdded + " · 갱신 " + summary.profilesUpdated + " · 건너뜀 " + summary.profilesSkipped,
      "URL 칩 — 추가 " + summary.urlChipsAdded + " · 갱신 " + summary.urlChipsUpdated + " · 건너뜀 " + summary.urlChipsSkipped,
      "단축키 칩 — 추가 " + summary.keyChipsAdded + " · 갱신 " + summary.keyChipsUpdated + " · 건너뜀 " + summary.keyChipsSkipped
    ];
    if (summary.profilesSkipped + summary.urlChipsSkipped + summary.keyChipsSkipped > 0) {
      lines.push("건너뜀 사유 — 잘못된 항목 " + summary.skippedInvalid + " · 중복 " + summary.skippedDuplicate + " · 상한 초과 " + summary.skippedCap);
    }
    if (summary.settingsApplied) lines.push("트랙패드 설정 5개를 적용했어요.");
    return lines.join("\n");
  }

  if ($("backupExport")) {
    $("backupExport").addEventListener("click", function () {
      var include = !!($("backupTokens") && $("backupTokens").checked);
      // v0.1.0: the export toast shows how many PC profiles / chips were saved (same wording
      // as the Android export result).
      var doc = buildBackupJson(include);
      var text = backupJsonText(doc);
      try {
        var blob = new Blob([text], { type: "application/json" });
        var url = URL.createObjectURL(blob);
        var a = document.createElement("a");
        a.href = url;
        a.download = backupFileName();
        document.body.appendChild(a);
        a.click();
        setTimeout(function () {
          try { document.body.removeChild(a); URL.revokeObjectURL(url); } catch (e) {}
        }, 500);
        // v0.1.5: remember when the last JSON backup was exported for the backup card line.
        lastBackupAt = Date.now();
        saveJSON("lastBackupAt", lastBackupAt);
        // v0.1.6: remember what it carried so the card can say 지금과 같음 / 이후 변경됨.
        lastBackupSig = backupSignature(doc);
        saveJSON("lastBackupSig", lastBackupSig);
        renderBackupLast();
        toast("백업을 저장했어요: " + a.download + " — PC " + doc.profiles.length + "개 · 칩 " +
          (doc.urlChips.length + doc.keyChips.length) + "개", 3200);
      } catch (e) {
        toast("백업을 저장하지 못했어요.");
      }
    });
  }
  if ($("backupImport") && $("backupFile")) {
    $("backupImport").addEventListener("click", function () { $("backupFile").click(); });
    $("backupFile").addEventListener("change", function (e) {
      var input = e.target;
      var file = input.files && input.files[0];
      if (!file) return;
      if (file.size > BACKUP_MAX_BYTES) { toast("백업 파일을 읽을 수 없어요. PadRemote 백업 JSON인지 확인하세요.", 3200); input.value = ""; return; }
      var reader = new FileReader();
      reader.onload = function () {
        input.value = "";
        // v0.1.10: validate BEFORE applying — a rejected file changes nothing (zero partial overwrite)
        // and the result note names the exact invalid field and reason.
        var detail = validateBackupText(String(reader.result || ""));
        if (!detail.ok) { showBackupReject(detail); return; }
        var summary = applyBackupObject(detail.obj);
        if (summary === null) { toast("백업 파일을 읽을 수 없어요. PadRemote 백업 JSON인지 확인하세요.", 3200); return; }
        var resultEl = $("backupResult");
        if (resultEl) { resultEl.textContent = backupSummaryText(summary) + (summary.delta ? "\n\n" + summary.delta : ""); resultEl.hidden = false; }
        var chips = summary.urlChipsAdded + summary.urlChipsUpdated + summary.keyChipsAdded + summary.keyChipsUpdated;
        var skipped = summary.profilesSkipped + summary.urlChipsSkipped + summary.keyChipsSkipped;
        toast("백업을 불러왔어요 — PC " + (summary.profilesAdded + summary.profilesUpdated) + "개 · 칩 " + chips + "개" +
          (skipped > 0 ? " · 건너뜀 " + skipped + "개" : ""), 3200);
      };
      reader.onerror = function () { input.value = ""; toast("백업 파일을 열지 못했어요."); };
      reader.readAsText(file, "utf-8");
    });
  }

  // ------------------------------------------------------------------ redacted diagnostic report (v0.1.10)

  /** Masks a host for a shareable report: IPv4 keeps first two octets (192.168.•.•), IPv6 its first group. */
  function reportMaskHost(host) {
    var h = String(host === null || host === undefined ? "" : host).trim();
    if (!h) return "";
    var scheme = h.indexOf("://");
    if (scheme >= 0) h = h.slice(scheme + 3);
    var cut = h.indexOf("/");
    if (cut >= 0) h = h.slice(0, cut);
    cut = h.indexOf("?");
    if (cut >= 0) h = h.slice(0, cut);
    cut = h.indexOf("#");
    if (cut >= 0) h = h.slice(0, cut);
    var at = h.lastIndexOf("@");
    if (at >= 0) h = h.slice(at + 1);
    if (h.charAt(0) === "[") {
      var close = h.indexOf("]");
      h = close > 0 ? h.slice(1, close) : h.slice(1);
    } else if (h.indexOf(":") >= 0 && h.indexOf("::") < 0) {
      var c = h.lastIndexOf(":");
      if (/^\d{1,5}$/.test(h.slice(c + 1))) h = h.slice(0, c);
    }
    if (!h) return "?";
    if (h.indexOf(":") >= 0) {
      var first = h.charAt(0) === ":" ? "" : h.slice(0, h.indexOf(":"));
      return first ? first + ":••••" : "••••";
    }
    var oct = h.split(".");
    if (oct.length === 4) {
      var ok = true;
      for (var i = 0; i < 4; i++) {
        if (!/^\d{1,3}$/.test(oct[i]) || Number(oct[i]) > 255) ok = false;
      }
      if (ok) return oct[0] + "." + oct[1] + ".•.•";
    }
    var clean = h.replace(/[^0-9A-Za-z._-]/g, "");
    return clean || "?";
  }

  /**
   * v0.1.12: drops unpaired UTF-16 surrogates (a broken \uD83D escape, a cut value) so redacted
   * text is always valid UTF-16; paired surrogates (emoji) are kept whole. Same rule as Android
   * TextLimits.stripLoneSurrogates.
   */
  function stripLoneSurrogates(s) {
    s = String(s === null || s === undefined ? "" : s);
    var out = "";
    for (var i = 0; i < s.length; i++) {
      var c = s.charCodeAt(i);
      if (c >= 0xD800 && c <= 0xDBFF) {
        var d = i + 1 < s.length ? s.charCodeAt(i + 1) : 0;
        if (d >= 0xDC00 && d <= 0xDFFF) { out += s.charAt(i) + s.charAt(i + 1); i++; }
        continue;
      }
      if (c >= 0xDC00 && c <= 0xDFFF) continue;
      out += s.charAt(i);
    }
    return out;
  }

  /**
   * v0.1.12: PEM private key blocks (including a truncated block without END and PGP
   * "PRIVATE KEY BLOCK") — same rule as Android DiagnosticReport.PRIVATE_KEY_BLOCK.
   */
  var REPORT_PEM_KEY = /-----BEGIN [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----[\s\S]*?(?:-----END [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----|$)/gi;
  // v0.1.13: quoted secret key/value pairs ("password":"…", "token": "…", "cookie":"…",
  // session_id) — parity with Android DiagnosticReport.KEY_VALUE_SECRET. The separator may be
  // preceded by the key's closing quote; a quoted value keeps its quotes around [REDACTED].
  // v0.1.14: prefixed secret keys (access_token=, refresh_token=, client_secret=, id_token=,
  // my_password=, x-api-key, x-session-id) used to slip past the old \b boundary because _ and -
  // are word characters. The boundary is now the previous character (^ or not [A-Za-z0-9]) and
  // the key may carry foo_/foo- prefixes, kept whole in the output. No lookbehind (older Safari).
  // v0.1.15: lowerCamelCase secret keys (accessToken=, refreshToken=, clientSecret=, idToken=,
  // myPassword=, sessionId=, xApiKey=, privateKey= — quoted JSON keys too). Case-sensitive so it
  // can tell myToken from the plain word "mytoken" (parity with Android DiagnosticReport.
  // CAMEL_SECRET_PAIR). No lookbehind (older Safari): the previous character is the prefix group.
  // v0.1.17: PascalCase prefixes (AccessToken, XApiKey, IdToken, AuthToken), trailing digits
  // (myAccessToken2, apiKey2), quoted values with spaces/escapes, and Unicode horizontal blanks
  // around the separator (clientSecret\u00A0=) — ported from PadGuard v0.2.2's masking audit.
  var REPORT_CAMEL_SECRET = /(^|[^A-Za-z0-9_])((?:(?:[A-Za-z][a-zA-Z0-9]*)?(?:Token|Secret|Password|Passwd|ApiKey|apiKey|PrivateKey|Credential|Signature|SessionId|SessionID)|sessionId|sessionID|SessionId|apiKey)(?:[0-9]+)?)\b(["']?[ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]*[:=][ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]*)((?:"(?:[^"\\]|\\.){0,1024}"|'(?:[^'\\]|\\.){0,1024}'|"[^\r\n]*|'[^\r\n]*|[^ \t\r\n,;&"']+))/g;
  // v0.1.17: joined auth prefixes without a separator (accesstoken, authtoken, refreshtoken,
  // clientsecret, userpassword, idtoken, sessiontoken — lower-case and ALL-CAPS), trailing digits
  // (token2, password1, access_token2, apiKey2), extra joined segments (access_token_v2,
  // client_secret_key), an array suffix (token[]), Unicode blanks around the separator, and a
  // quoted value with spaces/escapes. Ordinary words stay untouched: mytoken=5, MYTOKEN=5,
  // tokenize, Secretary, PasswordManager, SessionIdle.
  var REPORT_KV_SECRET = /(^|[^A-Za-z0-9])((?:[a-z0-9]+[_-])*(?:(?:access|refresh|auth|oauth|id|api|session|client|user|login|account|service|app|device|push|fcm|csrf|xsrf|jwt|sso|bearer|sign|signing|root|admin|db|database|master|private|public|shared|security|personal|pass|backup|recovery|sync|local|remote|webhook|bot|server|token|password|secret|credential)?(?:token|password|passwd|pwd|secret|api[_-]?key|apikey|auth(?:orization)?|x-padremote-token|cookie|set-cookie|session[_-]?id|sessionid|session(?:[_-]?id)?|private[_-]?key|credential|passphrase)(?:[_-][a-z0-9]+|[0-9]+)*))\b(?:\[[0-9a-z_\-]*\])?(["']?[ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]*[:=][ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]*)((?:"(?:[^"\\]|\\.){0,1024}"|'(?:[^'\\]|\\.){0,1024}'|"[^\r\n]*|'[^\r\n]*|[^ \t\r\n,;&"']+))/gi;
  // v0.1.13: an HTTP Cookie / Set-Cookie header holds several name=value pairs on one line;
  // the whole header value is redacted (parity with Android DiagnosticReport.COOKIE_HEADER).
  // v0.1.17: only horizontal blanks (Unicode included) between Cookie and ':' — never a newline.
  var REPORT_COOKIE_HEADER = /\b((?:set-)?cookie[ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]*:[ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]*)([^\r\n]+)/gi;
  // v0.1.18 audit: Authorization / Proxy-Authorization headers carry any scheme (Token, Digest,
  // AWS4-HMAC-SHA256 …) or a bare credential; the whole value up to the line break is redacted
  // (parity with Android DiagnosticReport.AUTH_HEADER).
  var REPORT_AUTH_HEADER = /\b((?:proxy-)?authorization[ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]*:[ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]*)([^\r\n]+)/gi;

  /** Masks a MAC: keeps the first three octets (AA:BB:CC:••:••:••). */
  function reportMaskMac(mac) {
    var raw = String(mac === null || mac === undefined ? "" : mac).trim();
    if (!raw) return "";
    // v0.1.12: every character must be a hex digit or a MAC separator (: - . or space) and the
    // total hex digits must be exactly 12. The old loop stopped at 12 digits, so a 13+ hex string
    // (e.g. a token pasted into the MAC field) showed its first 6 digits instead of being fully
    // masked. Parity with Android DiagnosticReport.maskMac (v0.1.11).
    var hex = "";
    for (var i = 0; i < raw.length; i++) {
      var ch = raw.charAt(i);
      if (/[0-9a-fA-F]/.test(ch)) {
        hex += ch;
        if (hex.length > 12) return "••••";
      } else if (ch === ":" || ch === "-" || ch === "." || ch === " ") {
        continue;
      } else {
        return "••••";
      }
    }
    if (hex.length !== 12) return "••••";
    hex = hex.toUpperCase();
    return hex.slice(0, 2) + ":" + hex.slice(2, 4) + ":" + hex.slice(4, 6) + ":••:••:••";
  }

  /** Removes tokens, URL secrets, auth-header values and token-like runs; masks MACs and IPv4s. */
  function reportRedactSecrets(text) {
    // v0.1.12: unpaired surrogates first, then PEM private key blocks (a cut block runs to the
    // end of the text) — before any other rule could leave part of the key body visible.
    var s = stripLoneSurrogates(text);
    if (!s) return "";
    s = s.replace(REPORT_PEM_KEY, "[REDACTED]");
    s = s.replace(/\b(bearer|basic)[ \t\u00A0\u1680\u180E\u2000-\u200D\u202F\u205F\u3000\uFEFF]+([A-Za-z0-9._~+/=-]{6,})/gi, "$1 [REDACTED]");
    s = s.replace(/([?&](?:token|key|secret|auth|password|passwd|pwd)=)([^&#\s]+)/gi, "$1[REDACTED]");
    s = s.replace(REPORT_COOKIE_HEADER, "$1[REDACTED]");
    // v0.1.18: Authorization / Proxy-Authorization headers (any scheme) up to the line break.
    s = s.replace(REPORT_AUTH_HEADER, "$1[REDACTED]");
    // v0.1.15: lowerCamelCase secret keys first (case-sensitive; leaves mytoken=5 / privacy key).
    s = s.replace(REPORT_CAMEL_SECRET, function (m, pre, key, sep, val) {
      var q = (val.length >= 2 && (val.charAt(0) === "\"" || val.charAt(0) === "'") && val.charAt(val.length - 1) === val.charAt(0)) ? val.charAt(0) : "";
      return pre + key + sep + (q ? q + "[REDACTED]" + q : "[REDACTED]");
    });
    // v0.1.13: one key/value rule for bare AND quoted pairs ("password":"…", "token": "…",
    // "cookie":"…", session_id …). A quoted value keeps its quotes around [REDACTED].
    s = s.replace(REPORT_KV_SECRET, function (m, pre, key, sep, val) {
      var q = (val.length >= 2 && (val.charAt(0) === "\"" || val.charAt(0) === "'") && val.charAt(val.length - 1) === val.charAt(0)) ? val.charAt(0) : "";
      return pre + key + sep + (q ? q + "[REDACTED]" + q : "[REDACTED]");
    });
    s = s.replace(/[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}(\.[A-Za-z0-9_-]{4,})?/g, "[REDACTED]");
    s = s.replace(/\b[0-9a-fA-F]{24,}\b/g, "[REDACTED]");
    s = s.replace(/[A-Za-z0-9+/=_-]{24,}/g, function (run) {
      if (run === "REDACTED") return run;
      return (/[0-9]/.test(run) && /[A-Za-z]/.test(run)) ? "[REDACTED]" : run;
    });
    s = s.replace(/\b(?:[0-9a-fA-F]{2}[:-]){5}[0-9a-fA-F]{2}\b/g, function (m) { return reportMaskMac(m); });
    s = s.replace(/\b(?:\d{1,3}\.){3}\d{1,3}\b/g, function (ip) {
      var p = ip.split(".");
      for (var i = 0; i < p.length; i++) if (Number(p[i]) > 255) return ip;
      return reportMaskHost(ip);
    });
    return s;
  }

  function reportNetText() {
    try {
      if (typeof navigator !== "undefined" && navigator.onLine === false) return "연결 없음";
      var c = (typeof navigator !== "undefined" && navigator.connection) || null;
      if (c && (c.type === "wifi" || c.type === "ethernet")) return "Wi‑Fi";
      if (c && c.type === "cellular") return "모바일 데이터";
    } catch (e) {}
    return "확인 안 됨";
  }

  /** Structured, redacted report — app/server version, ping RTT, last error code, network, counts only. */
  function buildDiagnosticReport(d) {
    var lines = ["PadRemote 진단 보고서 (민감 정보 마스킹)"];
    lines.push("앱 버전: v" + diagOneLine(d.appVersion, 24) + " (PWA)");
    var host = diagOneLine(d.host, 253);
    var port = Number(d.port);
    if (!(port >= 1 && port <= 65535) || Math.round(port) !== port) port = 8765;
    var endpoint = (host ? reportMaskHost(host) : "?") + ":" + port;
    var label = diagOneLine(reportRedactSecrets(diagOneLine(d.label, 256)), 64);
    lines.push(label ? "PC: " + label + " (" + endpoint + ")" : "PC: " + endpoint);
    var err = diagOneLine(d.lastErrorTag, 24).toLowerCase().replace(/[^a-z0-9_-]/g, "");
    var state;
    if (d.connected) state = "연결됨";
    else state = err ? "연결 실패 (" + err + ")" : "확인 안 됨";
    lines.push("상태: " + state);
    var ver = diagVersion(d.serverVersion);
    var compatText;
    if (d.compatState === "ok") compatText = "호환 가능 (최소 v" + DIAG_MIN_COMPAT + ")";
    else if (d.compatState === "outdated") compatText = "구버전 (최소 v" + DIAG_MIN_COMPAT + " 필요)";
    else compatText = "호환 여부 확인 안 됨";
    lines.push(ver ? "PC 서버: v" + ver + " · " + compatText : "PC 서버: 확인 안 됨");
    var ms = Number(d.rttMs);
    if (!isFinite(ms) || ms < 0) lines.push("RTT: 확인 안 됨");
    else {
      ms = Math.round(ms);
      if (ms > 60000) ms = 60000;
      lines.push("RTT: 상태 " + ms + "ms");
    }
    lines.push(err ? "마지막 오류 코드: " + err : "마지막 오류 코드: 없음");
    lines.push(lastConnectedText(Number(d.nowMs) || Date.now(), Number(d.lastOkMs) || 0));
    var failAt = Number(d.lastFailAt);
    if (isFinite(failAt) && failAt > 0 && !d.connected) {
      lines.push("마지막 시도: " + (diagAge(failAt, Number(d.nowMs) || Date.now()) || "?") + " · 실패 (" + (err || "?") + ")");
    }
    lines.push("네트워크: " + reportNetText());
    lines.push("저장된 PC " + Math.max(0, d.profileCount | 0) + "대 · 칩 " + Math.max(0, d.chipCount | 0) + "개");
    lines.push("PC MAC: 없음");
    lines.push("※ 토큰·인증 헤더·페어링 URL 비밀값은 제외했고, MAC과 IP 끝자리는 가렸어요.");
    return lines.join("\n");
  }

  if ($("connDiagExport")) {
    $("connDiagExport").addEventListener("click", function () {
      // Only plain values are passed to the builder; the token is not one of them.
      var text = buildDiagnosticReport({
        appVersion: APP_VERSION,
        label: conn.pcName || "",
        host: conn.host || "",
        port: conn.port || 8765,
        connected: !!conn.connected,
        lastErrorTag: conn.error || "",
        serverVersion: conn.serverVersion || "",
        compatState: conn.serverCompat || "",
        rttMs: rttMs,
        lastOkAt: conn.lastOkAt || 0,
        lastFailAt: conn.lastFailAt || 0,
        nowMs: Date.now(),
        profileCount: conn.host ? 1 : 0,
        chipCount: urlChips.length + keyChips.length
      });
      copyFromButton($("connDiagExport"), text, "진단 로그를 복사했어요 (토큰·MAC·IP 마스킹)");
    });
  }

  /** Copies text on the phone: async Clipboard API on HTTPS, textarea fallback on plain HTTP. */
  function copyTextCompat(text) {
    return new Promise(function (resolve) {
      if (navigator.clipboard && window.isSecureContext && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(
          function () { resolve(true); },
          function () { resolve(copyWithTextarea(text)); }
        );
        return;
      }
      resolve(copyWithTextarea(text));
    });
  }

  // v0.1.4: how long a copy button shows "✓ 복사됨" after a successful copy.
  var COPY_FEEDBACK_MS = 1800;

  // v0.1.5: buttons currently showing "✓ 복사됨" (disabled). A timer throttled while the tab is
  // hidden used to leave the button disabled with "✓ 복사됨" long after the copy; hiding the tab
  // / page now restores them at once, and the original label is remembered on the element so a
  // second copy can never capture "✓ 복사됨" itself as the label to restore.
  var copyFeedbackButtons = [];

  function restoreCopyButton(btn) {
    if (!btn) return;
    if (btn.__copyTimer) { clearTimeout(btn.__copyTimer); btn.__copyTimer = null; }
    btn.disabled = false;
    if (typeof btn.__copyOriginal === "string") btn.textContent = btn.__copyOriginal;
    btn.__copyOriginal = null;
    var at = copyFeedbackButtons.indexOf(btn);
    if (at >= 0) copyFeedbackButtons.splice(at, 1);
  }

  function restoreAllCopyFeedback() {
    copyFeedbackButtons.slice().forEach(restoreCopyButton);
  }

  /**
   * v0.1.4: copies {"text"} and flips {"btn"} to "✓ 복사됨" for COPY_FEEDBACK_MS on success (toast
   * included). On failure the button keeps its label and "복사하지 못했어요." is toasted, so the
   * UI never claims a copy that never happened. v0.1.5: state is restored immediately when the
   * tab/page is hidden.
   */
  function copyFromButton(btn, text, okToast) {
    if (!btn) return;
    var original = btn.__copyOriginal || btn.textContent;
    copyTextCompat(text).then(function (ok) {
      if (!ok) { toast("복사하지 못했어요."); return; }
      if (okToast) toast(okToast);
      btn.__copyOriginal = original;
      btn.textContent = "✓ 복사됨";
      btn.disabled = true;
      if (btn.__copyTimer) clearTimeout(btn.__copyTimer);
      if (copyFeedbackButtons.indexOf(btn) < 0) copyFeedbackButtons.push(btn);
      btn.__copyTimer = setTimeout(function () { restoreCopyButton(btn); }, COPY_FEEDBACK_MS);
    });
  }

  function copyWithTextarea(text) {
    var ta = null;
    try {
      ta = document.createElement("textarea");
      ta.value = text;
      ta.setAttribute("readonly", "");
      ta.style.position = "fixed";
      ta.style.top = "0";
      ta.style.opacity = "0";
      document.body.appendChild(ta);
      ta.focus();
      ta.select();
      ta.setSelectionRange(0, text.length);
      var ok = false;
      try { ok = document.execCommand("copy"); } catch (e2) { ok = false; }
      return !!ok;
    } catch (e) {
      return false;
    } finally {
      if (ta && ta.parentNode) ta.parentNode.removeChild(ta);
    }
  }

  $("hostInput").addEventListener("input", function () {
    var parsed = parsePairingLink($("hostInput").value);
    if (parsed.host && !isLanHost(parsed.host)) {
      toast("입력한 주소가 공용 IP예요. 같은 Wi-Fi의 사설 IP(192.168.x.x 등)를 권장해요.", 3200);
    }
  });

  // ------------------------------------------------------------------ dock tabs

  var TABS = ["pad", "media", "settings"];
  // v0.1.18 crystal-glass dock: the translucent pill follows the finger while grabbed (1.07×),
  // then springs to the nearest tab (CSS cubic-bezier overshoot) with a light haptic tick.
  var dockIndex = 0;
  var suppressDockClickUntil = 0;

  function dockCellWidth() {
    var dock = $("dock");
    var w = dock && dock.clientWidth ? dock.clientWidth : 0;
    return w > 8 ? (w - 8) / TABS.length : 1;
  }

  function positionDockIndicator(pos, grabbed) {
    var ind = $("dockIndicator");
    if (!ind) return;
    ind.style.transform = "translateX(" + (pos * dockCellWidth()) + "px) scale(" + (grabbed ? 1.07 : 1) + ")";
  }

  function selectTab(id) {
    if (TABS.indexOf(id) < 0) id = "pad";
    // Leaving a tab must not leave the PC's left button down (drag lock) or a modifier armed.
    releaseDragLock(true);
    clearMods(true);
    TABS.forEach(function (t, i) {
      $("page-" + t).hidden = t !== id;
      var tab = document.querySelector('.dock-tab[data-tab="' + t + '"]');
      tab.classList.toggle("is-selected", t === id);
      if (t === id) tab.setAttribute("aria-current", "page"); else tab.removeAttribute("aria-current");
    });
    dockIndex = TABS.indexOf(id);
    positionDockIndicator(dockIndex, false);
    window.scrollTo(0, 0);
  }

  $$(".dock-tab").forEach(function (tab) {
    tab.addEventListener("click", function () {
      if (Date.now() < suppressDockClickUntil) return;
      selectTab(tab.getAttribute("data-tab"));
    });
  });
  $("padBadge").addEventListener("click", function () { selectTab("settings"); });

  (function initDockDrag() {
    var dock = $("dock");
    if (!dock || !dock.addEventListener) return;
    var grabbing = false, dragging = false, downX = 0, downY = 0, startPos = 0, curPos = 0, lastIdx = 0;
    function buzz(ms) { if (navigator.vibrate) { try { navigator.vibrate(ms); } catch (err) {} } }
    dock.addEventListener("pointerdown", function (e) {
      if (e.pointerType === "mouse" && e.button !== 0) return;
      grabbing = true; dragging = false;
      downX = e.clientX; downY = e.clientY;
      startPos = dockIndex; curPos = dockIndex; lastIdx = Math.round(curPos);
      dock.classList.add("is-grabbed");
      positionDockIndicator(curPos, true);
      buzz(8);
    });
    window.addEventListener("pointermove", function (e) {
      if (!grabbing) return;
      var dx = e.clientX - downX, dy = e.clientY - downY;
      if (!dragging && Math.abs(dx) > 6 && Math.abs(dx) >= Math.abs(dy)) {
        dragging = true;
        try { dock.setPointerCapture(e.pointerId); } catch (err) {}
      }
      if (!dragging) return;
      curPos = Math.max(0, Math.min(TABS.length - 1, startPos + dx / dockCellWidth()));
      positionDockIndicator(curPos, true);
      var near = Math.max(0, Math.min(TABS.length - 1, Math.round(curPos)));
      if (near !== lastIdx) { lastIdx = near; buzz(6); }
    });
    function endDrag() {
      if (!grabbing) return;
      grabbing = false;
      dock.classList.remove("is-grabbed");
      if (dragging) {
        dragging = false;
        suppressDockClickUntil = Date.now() + 300;
        var target = Math.max(0, Math.min(TABS.length - 1, Math.round(curPos)));
        if (TABS[target] !== TABS[dockIndex]) selectTab(TABS[target]);
        else positionDockIndicator(target, false);
      } else {
        positionDockIndicator(dockIndex, false);
      }
    }
    window.addEventListener("pointerup", endDrag);
    window.addEventListener("pointercancel", endDrag);
    window.addEventListener("resize", function () { positionDockIndicator(dockIndex, false); });
  })();

  // ------------------------------------------------------------------ compact 설정 (v0.1.10)
  // Each 설정 card is a collapsible group: all collapsed by default, one open at a time, with a
  // crisp live status on the right of the header row. Every control inside stays exactly the same.

  function updateSettingsSubtitles() {
    var connSub = $("grpConnSub");
    if (connSub) connSub.textContent = configured() ? statusLabel() : "PC 미설정";
    var padSub = $("grpPadSub");
    if (padSub) padSub.textContent = "감도 " + settings.cursorSens + "/" + settings.scrollSens + "%";
    var themeSub = $("grpThemeSub");
    if (themeSub) themeSub.textContent = settings.theme === "dark" ? "다크" : settings.theme === "light" ? "라이트" : "자동";
    var glassSub = $("grpGlassSub");
    if (glassSub) glassSub.textContent = "하단 " + settings.dockGlass + "% · 카드 " + settings.cardGlass + "%";
  }

  function initSettingsGroups() {
    var heads = $$("#page-settings .group-head");
    if (!heads || !heads.length) return;
    Array.prototype.forEach.call(heads, function (head) {
      head.addEventListener("click", function () {
        var card = head.parentNode;
        var wasOpen = head.getAttribute("aria-expanded") === "true";
        Array.prototype.forEach.call(heads, function (h) {
          h.setAttribute("aria-expanded", "false");
          var c = h.parentNode;
          if (c && c.classList) c.classList.remove("is-open");
          var cue = h.querySelector ? h.querySelector(".group-cue") : null;
          if (cue) cue.textContent = "▸";
        });
        if (!wasOpen) {
          head.setAttribute("aria-expanded", "true");
          if (card && card.classList) card.classList.add("is-open");
          var cue2 = head.querySelector ? head.querySelector(".group-cue") : null;
          if (cue2) cue2.textContent = "▾";
        }
        haptic(8);
      });
    });
  }

  // ------------------------------------------------------------------ boot

  function boot() {
    // v0.1.23: a saved conn that carries a 6-digit pairing code as its token (an old or damaged
    // write) is cleaned at launch — a code is never a saved token.
    if (isPairCode(conn.token)) { conn.token = ""; conn.connected = false; conn.error = ""; saveConn(); }
    applyTheme();
    applyGlass();
    fillConnInputs();
    initQrScanSupport();
    renderConnUI();
    renderHistory();
    renderMods();
    renderUrlChips();
    renderKeyChips();
    initSettingsGroups();
    updateSettingsSubtitles();
    wireShortcutPresets();
    selectTab("pad");
    // v0.1.23: a 6-digit code handed over in the page URL was placed in #pairCodeInput by
    // takeTokenFromUrl() — exchange it once now that the DOM and listeners are wired.
    if ($("pairCodeInput") && isPairCode($("pairCodeInput").value)) pairWithCode(false);
    // Quietly confirm a saved connection on launch, like the Android app, then poll RTT.
    if (configured()) {
      conn.connected = true;
      startPing();
    }
    if ("serviceWorker" in navigator && window.isSecureContext) {
      navigator.serviceWorker.register("/sw.js").catch(function () {});
    }
  }

  boot();
})();
