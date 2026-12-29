/* SPDX-License-Identifier: GPL-3.0-only — PC-only /setup copy buttons (v0.1.4).
 * Each button copies the text of its data-copy target (the pairing URL / token shown on the
 * page) and flips to "✓ 복사됨" for COPY_FEEDBACK_MS; a failed copy shows "복사 실패" instead of
 * claiming a copy that never happened. No token is stored, sent or logged here — the text is
 * read from the page element the server already rendered. */
(function () {
  "use strict";
  var COPY_FEEDBACK_MS = 1800;

  function legacyCopy(text) {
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
      try { ok = document.execCommand("copy"); } catch (e) { ok = false; }
      return !!ok;
    } catch (e) {
      return false;
    } finally {
      if (ta && ta.parentNode) ta.parentNode.removeChild(ta);
    }
  }

  function copyText(text) {
    if (navigator.clipboard && window.isSecureContext && navigator.clipboard.writeText) {
      return navigator.clipboard.writeText(text).then(
        function () { return true; },
        function () { return legacyCopy(text); }
      );
    }
    return Promise.resolve(legacyCopy(text));
  }

  // v0.1.5: buttons showing "✓ 복사됨" / "복사 실패" go back to their label when the page is
  // hidden (a throttled timer in a background tab used to leave a disabled button on return).
  var pending = [];

  function restore(btn) {
    if (!btn) return;
    if (btn.__copyTimer) { clearTimeout(btn.__copyTimer); btn.__copyTimer = null; }
    btn.disabled = false;
    var original = btn.getAttribute("data-label");
    if (original) btn.textContent = original;
    var at = pending.indexOf(btn);
    if (at >= 0) pending.splice(at, 1);
  }

  function restoreAll() {
    pending.slice().forEach(restore);
  }

  document.addEventListener("visibilitychange", function () { if (document.hidden) restoreAll(); });
  window.addEventListener("pagehide", restoreAll);

  // v0.1.22: 6-digit one-time pairing code countdown (120 s). The page issued a fresh code on
  // load; "새 6자리 코드 받기" reloads /setup for another one. Only the remaining time is shown
  // here — the code itself stays in the element the server rendered.
  var PAIR_TTL_MS = 120000;
  var pairTimer = document.getElementById("pairTimer");
  var pairNew = document.getElementById("pairNew");
  if (pairTimer) {
    var pairLeftFrom = Date.now();
    var pairTick = function () {
      var left = PAIR_TTL_MS - (Date.now() - pairLeftFrom);
      if (left <= 0) {
        pairTimer.textContent = "코드가 만료됐어요 — 새 6자리 코드 받기를 누르세요.";
        clearInterval(pairTimerId);
        return;
      }
      var sec = Math.ceil(left / 1000);
      var mm = Math.floor(sec / 60);
      var ss = sec % 60;
      pairTimer.textContent = "남은 시간 " + mm + ":" + (ss < 10 ? "0" : "") + ss;
    };
    var pairTimerId = setInterval(pairTick, 250);
    pairTick();
  }
  if (pairNew) {
    pairNew.addEventListener("click", function () { window.location.reload(); });
  }

  var buttons = document.querySelectorAll("[data-copy]");
  Array.prototype.forEach.call(buttons, function (btn) {
    btn.addEventListener("click", function () {
      var target = document.getElementById(btn.getAttribute("data-copy"));
      if (!target) return;
      if (!btn.getAttribute("data-label")) btn.setAttribute("data-label", btn.textContent);
      var original = btn.getAttribute("data-label");
      copyText(String(target.textContent || "")).then(function (ok) {
        btn.textContent = ok ? "✓ 복사됨" : "복사 실패";
        btn.disabled = true;
        if (btn.__copyTimer) clearTimeout(btn.__copyTimer);
        if (pending.indexOf(btn) < 0) pending.push(btn);
        btn.__copyTimer = setTimeout(function () { restore(btn); }, COPY_FEEDBACK_MS);
      });
    });
  });
})();
