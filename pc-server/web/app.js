/* SPDX-License-Identifier: GPL-3.0-only
 * PadRemote PWA — served by the PC companion server (pc-server/padremote_server.py).
 * Every /api/* call carries the pairing token in the X-PadRemote-Token header (never in the URL).
 */
(function () {
  "use strict";

  var LS = "padremote.";
  var $ = function (id) { return document.getElementById(id); };
  var $$ = function (sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); };

  // ------------------------------------------------------------------ settings

  var DEFAULT_SETTINGS = {
    theme: "system",
    cursorSens: 100,
    scrollSens: 100,
    tapClick: true,
    naturalScroll: true,
    haptics: true,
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
  var conn = Object.assign({ host: "", port: 8765, token: "", connected: false, pcName: "" }, loadJSON("conn", {}));
  var history = loadJSON("history", []);
  if (!Array.isArray(history)) history = [];
  var volume = typeof loadJSON("volume", 50) === "number" ? loadJSON("volume", 50) : 50;
  var scrollMode = false;
  var dragLock = false;
  // Round-trip time of the last status ping (ms), -1 when unknown / disconnected.
  var rttMs = -1;
  var hadConnection = !!conn.connected;

  function saveSettings() { saveJSON("settings", settings); }
  function saveConn() { saveJSON("conn", conn); }

  // Pairing URL from the PC: http://192.168.x.x:8765/?token=...
  (function takeTokenFromUrl() {
    try {
      var params = new URLSearchParams(location.search);
      var t = params.get("token");
      var lh = location.hostname || "";
      var lp = Number(location.port) || 8765;
      if (t) {
        conn.token = t.trim();
        // The PWA is served by the PC itself: its origin is the PC address. Without this the
        // first scan on an iPhone saved the token but left host empty, so every tap asked for
        // connection details first.
        if (lh) { conn.host = lh; conn.port = lp; }
        conn.connected = true;
        conn.error = "";
        saveConn();
        history.replaceState(null, "", location.pathname);
      } else if (!conn.host && lh) {
        conn.host = lh;
        conn.port = lp;
        saveConn();
      }
    } catch (e) {}
  })();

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
    });
    var auto = document.querySelector('.choice[data-theme-choice="system"]');
    if (auto) auto.classList.toggle("is-selected", settings.theme === "system");
    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute("content", dark ? "#0E1014" : "#F5F6F8");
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
    unsupported_platform: "이 PC에서는 입력 제어를 지원하지 않아요"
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
    return s === "off" ? "연결 안 됨" : "미확인";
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
  }

  function setConnState(ok, errorTag, pcName) {
    var changed = false;
    if (ok) {
      if (pcName && pcName !== conn.pcName) { conn.pcName = pcName; changed = true; }
      if (!conn.connected) { conn.connected = true; changed = true; } else changed = changed || false;
      if (conn.error) { conn.error = ""; changed = true; }
    } else {
      if (conn.error !== errorTag) { conn.error = errorTag; changed = true; }
      if (conn.connected) { conn.connected = false; changed = true; }
    }
    if (changed) { saveConn(); renderConnUI(); }
  }

  function configured() {
    return !!(conn.host && conn.token);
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
    var opts = {
      method: body === undefined ? "GET" : "POST",
      headers: { "X-PadRemote-Token": conn.token },
      cache: "no-store",
      signal: ctrl ? ctrl.signal : undefined
    };
    if (body !== undefined) {
      opts.headers["Content-Type"] = "application/json";
      opts.body = JSON.stringify(body);
    }
    return fetch(path, opts).then(function (res) {
      return res.json().catch(function () { return {}; }).then(function (data) {
        if (timer) clearTimeout(timer);
        if (!res.ok || !data || !data.ok) {
          var tag = (data && data.error) || ("http_" + res.status);
          setConnState(false, res.status === 401 ? "unauthorized" : tag);
          if (!silent) toast(errorText(res.status, data));
          return { ok: false, status: res.status, data: data };
        }
        setConnState(true, "", data.name || "");
        // Any successful call proves the PC is awake: reset the backoff and keep the ping chain
        // alive (e.g. right after the user fixed the token and pressed Connect).
        pingDelay = PING_MS;
        if (!pingBusy && !document.hidden && configured()) {
          scheduleNextPing(PING_MS);
        }
        return { ok: true, status: res.status, data: data };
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
    var t0 = (window.performance && performance.now) ? performance.now() : Date.now();
    var wasOn = connStatus() === "on";
    api("/api/status", undefined, true).then(function (r) {
      pingBusy = false;
      if (r.ok) {
        var t1 = (window.performance && performance.now) ? performance.now() : Date.now();
        rttMs = Math.max(0, Math.round(t1 - t0));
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
    if (document.hidden) { stopPing(); return; }
    if (configured()) { pingDelay = PING_MS; pingNow(); }
  });

  // ------------------------------------------------------------------ trackpad

  var pad = $("pad");

  function clamp(v, limit) { return v > limit ? limit : v < -limit ? -limit : v; }
  function round2(v) { return Math.round(v * 100) / 100; }

  var pendMove = { dx: 0, dy: 0 }, moveBusy = false;
  var pendScroll = { dx: 0, dy: 0 }, scrollBusy = false;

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
    (function step() {
      var dx = pendMove.dx, dy = pendMove.dy;
      pendMove.dx = 0; pendMove.dy = 0;
      if (Math.abs(dx) < 0.01 && Math.abs(dy) < 0.01) { moveBusy = false; return; }
      api("/api/mouse/move", { dx: round2(dx), dy: round2(dy) }, true).then(function (r) {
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

  function flushScroll() {
    if (scrollBusy) return;
    if (Math.abs(pendScroll.dx) < 0.01 && Math.abs(pendScroll.dy) < 0.01) return;
    scrollBusy = true;
    (function step() {
      var dx = pendScroll.dx, dy = pendScroll.dy;
      pendScroll.dx = 0; pendScroll.dy = 0;
      if (Math.abs(dx) < 0.01 && Math.abs(dy) < 0.01) { scrollBusy = false; return; }
      api("/api/mouse/scroll", { dx: round2(dx), dy: round2(dy) }, true).then(function (r) {
        if (!r.ok) { pendScroll.dx = 0; pendScroll.dy = 0; scrollBusy = false; return; }
        step();
      });
    })();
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

  $("dragLock").addEventListener("change", function (e) {
    var on = e.target.checked;
    if (on && connStatus() !== "on") {
      e.target.checked = false;
      toast("PC에 연결되어 있지 않아요. 연결 · 설정에서 연결하세요.");
      return;
    }
    dragLock = on;
    haptic(14);
    api("/api/mouse/button", { button: "left", state: on ? "down" : "up" });
    toast(on ? "드래그 잠금 켜짐 — 왼쪽 버튼을 누른 상태예요." : "드래그 잠금 꺼짐 — 왼쪽 버튼을 놓았어요.");
  });

  // ------------------------------------------------------------------ sliders / toggles

  function bindSens(rangeId, inputId, valId, valId2, key) {
    var r1 = $(rangeId), r2 = $(inputId);
    function sync(source) {
      var v = Number(source.value);
      settings[key] = v;
      saveSettings();
      r1.value = v; r2.value = v;
      $(valId).textContent = v + "%"; $(valId2).textContent = v + "%";
      updateRangeFill(r1); updateRangeFill(r2);
    }
    r1.addEventListener("input", function () { sync(r1); });
    r2.addEventListener("input", function () { sync(r2); });
    r1.value = settings[key]; r2.value = settings[key];
    $(valId).textContent = settings[key] + "%"; $(valId2).textContent = settings[key] + "%";
    updateRangeFill(r1); updateRangeFill(r2);
  }
  bindSens("cursorSens", "cursorSens2", "cursorSensVal", "cursorSensVal2", "cursorSens");
  bindSens("scrollSens", "scrollSens2", "scrollSensVal", "scrollSensVal2", "scrollSens");

  function bindToggle(id, key) {
    var el = $(id);
    el.checked = !!settings[key];
    el.addEventListener("change", function () {
      settings[key] = el.checked;
      saveSettings();
      if (key === "haptics" && el.checked) haptic(12);
    });
  }
  bindToggle("setTapClick", "tapClick");
  bindToggle("setNaturalScroll", "naturalScroll");
  bindToggle("setHaptics", "haptics");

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
  });
  $("cardGlass").addEventListener("input", function (e) {
    settings.cardGlass = Number(e.target.value); saveSettings(); applyGlass();
  });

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
  }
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

  // ------------------------------------------------------------------ clipboard / link

  function normalizeOpenUrl(raw) {
    var s = (raw || "").trim();
    if (!s || s.length > 4096) return null;
    // No whitespace, control characters, or invisible format characters (zero-width, bidi).
    if (/[\s\u0000-\u001f\u007f-\u009f\u200b-\u200f\u2028-\u202e\u2060-\u206f\ufeff]/.test(s)) return null;
    if (s.indexOf("\\") >= 0) return null; // browsers disagree on backslash hosts: reject outright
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
      if (u.port && !/^\d{1,5}$/.test(u.port)) return null;
      return u.href;
    } catch (e) { return null; }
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
    var t = (text || "").trim().slice(0, 400);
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

  // ------------------------------------------------------------------ keyboard

  $("keySend").addEventListener("click", function () {
    var text = $("keyInput").value;
    if (!text) { toast("보낼 텍스트를 먼저 입력하세요."); return; }
    api("/api/key", { action: "type", text: text }).then(function (r) {
      if (r.ok) toast("PC로 보냈어요: 텍스트 전송");
    });
  });
  // Playback presets + key grid share the same [data-key] handler (v0.0.3 adds Space and M).
  $$("[data-key]").forEach(function (b) {
    b.addEventListener("click", function () {
      haptic(8);
      api("/api/key", { action: b.getAttribute("data-key") });
    });
  });

  // ------------------------------------------------------------------ power + opaque confirm dialog

  var pendingPower = null;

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

  function openConfirm(action) {
    pendingPower = action;
    $("confirmTitle").textContent = action === "restart" ? "PC를 재시작할까요?" : "PC를 종료할까요?";
    $("confirmBody").textContent = "저장하지 않은 작업이 사라질 수 있어요. 계속하려면 [확인]을 누르세요.";
    $("confirmBackdrop").hidden = false;
  }
  function closeConfirm() {
    pendingPower = null;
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
    var action = pendingPower;
    closeConfirm();
    if (action) runPower(action);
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
    var colon = s.lastIndexOf(":");
    if (colon > 0 && s.indexOf(":") === colon && /^\d+$/.test(s.slice(colon + 1))) {
      var p = Number(s.slice(colon + 1));
      if (p >= 1 && p <= 65535) port = p;
      s = s.slice(0, colon);
    }
    return { host: s.trim(), port: port, token: token };
  }

  function isLanHost(host) {
    var h = (host || "").toLowerCase();
    if (!h) return false;
    if (h === "localhost" || h.slice(-6) === ".local") return true;
    var m = /^(\d+)\.(\d+)\.(\d+)\.(\d+)$/.exec(h);
    if (!m) return false;
    var a = Number(m[1]), b = Number(m[2]);
    return a === 127 || a === 10 || (a === 192 && b === 168) || (a === 172 && b >= 16 && b <= 31);
  }

  function fillConnInputs() {
    $("hostInput").value = conn.host || "";
    $("portInput").value = conn.port || 8765;
    $("tokenInput").value = conn.token || "";
  }

  function readConnInputs() {
    var rawHost = $("hostInput").value.trim();
    var parsed = parsePairingLink(rawHost);
    var host = parsed.host;
    var port = parsed.port > 0 ? parsed.port : Number($("portInput").value.trim() || 8765);
    if (!(port >= 1 && port <= 65535)) port = 8765;
    var token = parsed.token || $("tokenInput").value.trim();
    return { host: host, port: port, token: token };
  }

  function testConnection(manual) {
    var t = readConnInputs();
    if (!t.host) { toast("PC IP 주소를 확인하세요."); return; }
    if (!t.token) { toast("페어링 토큰을 입력하세요. PC 서버 화면에서 확인할 수 있어요."); return; }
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
        if (manual) toast("연결 테스트 성공: " + (conn.pcName || conn.host) + " (v" + ((r.data && r.data.version) || "?") + ")");
        return true;
      }
      return false;
    });
  }

  $("connConnect").addEventListener("click", function () {
    var t = readConnInputs();
    if (!t.host) { toast("PC IP 주소를 확인하세요."); return; }
    if (!t.token) { toast("페어링 토큰을 입력하세요. PC 서버 화면에서 확인할 수 있어요."); return; }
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
        toast("PC에 연결됐어요: " + (conn.pcName || conn.host));
        renderConnUI();
      }
    });
  });

  $("connDisconnect").addEventListener("click", function () {
    if (dragLock) {
      dragLock = false;
      $("dragLock").checked = false;
      if (connStatus() === "on") api("/api/mouse/button", { button: "left", state: "up" }, true);
    }
    conn.connected = false;
    conn.error = "";
    conn.pcName = "";
    rttMs = -1;
    hadConnection = false;
    saveConn();
    renderConnUI();
    toast("연결을 해제했어요.");
  });

  $("connTest").addEventListener("click", function () { testConnection(true); });

  $("connCopyCmd").addEventListener("click", function () {
    var port = Number(($("portInput").value || "8765").trim()) || 8765;
    var cmd = "py -3 padremote_server.py --port " + port;
    copyTextCompat(cmd).then(function (ok) {
      if (ok) toast("명령을 복사했어요: " + cmd);
      else toast("복사하지 못했어요.");
    });
  });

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

  function selectTab(id) {
    if (TABS.indexOf(id) < 0) id = "pad";
    if (dragLock && id !== "pad") {
      dragLock = false;
      $("dragLock").checked = false;
      if (connStatus() === "on") api("/api/mouse/button", { button: "left", state: "up" }, true);
    }
    TABS.forEach(function (t, i) {
      $("page-" + t).hidden = t !== id;
      var tab = document.querySelector('.dock-tab[data-tab="' + t + '"]');
      tab.classList.toggle("is-selected", t === id);
      if (t === id) tab.setAttribute("aria-current", "page"); else tab.removeAttribute("aria-current");
    });
    var idx = TABS.indexOf(id);
    $("dockIndicator").style.transform = "translateX(" + (idx * 100) + "%)";
    window.scrollTo(0, 0);
  }

  $$(".dock-tab").forEach(function (tab) {
    tab.addEventListener("click", function () { selectTab(tab.getAttribute("data-tab")); });
  });
  $("padBadge").addEventListener("click", function () { selectTab("settings"); });

  // ------------------------------------------------------------------ boot

  function boot() {
    applyTheme();
    applyGlass();
    fillConnInputs();
    renderConnUI();
    renderHistory();
    selectTab("pad");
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
