// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java protocol core shared by the Android app and the desktop JVM tests.
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Wire protocol between the PadRemote Android app / iPhone PWA and the Windows PC companion
 * server ({@code pc-server/padremote_server.py}).
 *
 * <p>Every control call is a JSON {@code POST} under {@code /api/…} carrying the pairing token in
 * the {@code X-PadRemote-Token} header. This class builds the request path + body and parses the
 * small JSON replies; it has no Android imports so the desktop JVM tests drive the exact same
 * requests the app sends and the Python server tests verify the same endpoints.
 */
public final class RemoteProtocol {
  /** Header carrying the per-install pairing token. */
  public static final String TOKEN_HEADER = "X-PadRemote-Token";
  /** Default PC server port. */
  public static final int DEFAULT_PORT = 8765;
  /** Current server/app protocol version. */
  public static final String VERSION = "0.1.28";
  /** v0.0.7: maximum JSON nesting depth accepted when parsing a server reply (objects + arrays). */
  public static final int MAX_JSON_DEPTH = 64;
  /** v0.0.6: oldest PC server release that answers GET /api/ping with serverVersion/capabilities. */
  public static final String MIN_SERVER_COMPAT = "0.0.6";
  /** Capability flag reported by GET /api/ping on a 0.0.6+ PC server. */
  public static final String CAP_PING = "ping";
  /** v0.1.22: capability / feature flag for POST /api/pair (short 6-digit one-time pairing code). */
  public static final String CAP_PAIR_CODE = "pair_code";
  /** v0.1.22: one-time 6-digit pairing code exchange route (no token header needed). */
  public static final String PAIR_PATH = "/api/pair";
  /** Compatibility verdicts returned by {@link #serverCompatibility(Map)}. */
  public static final String COMPAT_OK = "ok";
  public static final String COMPAT_OUTDATED = "outdated";
  public static final String COMPAT_UNKNOWN = "unknown";
  /** Maximum characters accepted for a clipboard / typed text payload. */
  public static final int MAX_TEXT = 200000;
  /** Maximum zoom (Ctrl+wheel) notches the server accepts in one request. */
  public static final int MAX_ZOOM_STEPS = 10;

  /** Whitelisted key / shortcut actions (anything else is rejected by client and server). */
  public static final Set<String> KEY_ACTIONS =
      Collections.unmodifiableSet(
          new LinkedHashSet<>(
              Arrays.asList(
                  "enter", "esc", "backspace", "delete", "tab", "space",
                  "win", "alt_tab", "ctrl_c", "ctrl_v", "ctrl_a", "ctrl_z", "ctrl_s",
                  "arrow_up", "arrow_down", "arrow_left", "arrow_right",
                  "show_desktop", "copy", "paste",
                  "f11", "ctrl_w", "ctrl_shift_t", "alt_f4",
                  // v0.0.3 playback presets: M toggles mute in YouTube/Netflix (Space and the
                  // arrow keys were already whitelisted from v0.0.1)
                  "m",
                  // v0.0.4: release Ctrl/Shift/Alt/Win on the PC (stuck-modifier sweep)
                  "release_modifiers",
                  // v0.1.13 shortcut presets: the PC server validates every combo part by part
                  // (padremote_core.parse_combo_action — same modifier / base-key tables as
                  // KeyLock). Win+Shift+S capture, Win+Shift+←/→ move window to monitor,
                  // Win+P display mode.
                  ShortcutPresets.COMBO_CAPTURE,
                  ShortcutPresets.COMBO_WINDOW_LEFT,
                  ShortcutPresets.COMBO_WINDOW_RIGHT,
                  ShortcutPresets.COMBO_DISPLAY_MODE)));

  /** Whitelisted media / volume key actions. */
  public static final Set<String> MEDIA_ACTIONS =
      Collections.unmodifiableSet(
          new LinkedHashSet<>(
              Arrays.asList("play_pause", "next", "prev", "stop", "mute", "vol_up", "vol_down")));

  /** Whitelisted power actions. */
  public static final Set<String> POWER_ACTIONS =
      Collections.unmodifiableSet(
          new LinkedHashSet<>(
              Arrays.asList("lock", "screen_off", "sleep", "restart", "shutdown")));

  /** Power actions that destroy unsaved work: they always need an explicit confirmation. */
  public static final Set<String> DESTRUCTIVE_POWER =
      Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList("restart", "shutdown")));

  private RemoteProtocol() {}

  /** One HTTP request the client sends: method, path (with query), and JSON body (null for GET). */
  public static final class Request {
    public final String method;
    public final String path;
    public final String body;

    public Request(String method, String path, String body) {
      this.method = method;
      this.path = path;
      this.body = body;
    }
  }

  // ---------------------------------------------------------------- request builders

  public static Request status() {
    return new Request("GET", "/api/status", null);
  }

  /**
   * v0.0.6 compatibility probe: GET /api/ping. A 0.0.6+ PC server answers
   * {@code {ok, pong, serverVersion, apiVersion, capabilities}}; a 0.0.5 server answers 405 and
   * an older one 404, which the client reports as an outdated PC server.
   */
  public static Request ping() {
    return new Request("GET", "/api/ping", null);
  }

  public static Request move(double dx, double dy) {
    return post("/api/mouse/move", "{\"dx\":" + number(dx) + ",\"dy\":" + number(dy) + "}");
  }

  public static Request click(String button, int count) {
    String b = normalizeButton(button);
    int c = count < 1 ? 1 : Math.min(count, 3);
    return post("/api/mouse/click", "{\"button\":\"" + b + "\",\"count\":" + c + "}");
  }

  public static Request button(String button, boolean down) {
    return post(
        "/api/mouse/button",
        "{\"button\":\"" + normalizeButton(button) + "\",\"state\":\"" + (down ? "down" : "up") + "\"}");
  }

  public static Request scroll(double dx, double dy) {
    return post("/api/mouse/scroll", "{\"dx\":" + number(dx) + ",\"dy\":" + number(dy) + "}");
  }

  /**
   * Pinch-to-zoom: Ctrl + mouse wheel on the PC. Positive steps zoom in, negative zoom out;
   * clamped to ±10 notches per request, zero returns null (nothing to send).
   */
  public static Request zoom(int steps) {
    int n = steps < -MAX_ZOOM_STEPS ? -MAX_ZOOM_STEPS : Math.min(steps, MAX_ZOOM_STEPS);
    if (n == 0) return null;
    return post("/api/mouse/zoom", "{\"delta\":" + n + "}");
  }

  /** {@code action} must be in {@link #KEY_ACTIONS}; invalid actions return null. */
  public static Request key(String action) {
    if (action == null || !KEY_ACTIONS.contains(action)) return null;
    return post("/api/key", "{\"action\":\"" + action + "\"}");
  }

  /**
   * v0.0.4 modifier combo: armed modifiers ({@code "ctrl+shift"}) + a base key ({@code "t"},
   * {@code "left"}…) → one self-contained {@code combo:ctrl+shift+t} request. Returns null when
   * no modifier is armed or the key is not in the server's combo table.
   */
  public static Request keyCombo(String activeMods, String baseKey) {
    String action = KeyLock.actionFor(activeMods, baseKey);
    if (action == null) return null;
    return post("/api/key", "{\"action\":\"" + action + "\"}");
  }

  /** The server's stuck-modifier sweep: releases Ctrl/Shift/Alt/Win on the PC. */
  public static Request releaseModifiers() {
    return post("/api/key", "{\"action\":\"release_modifiers\"}");
  }

  /** Types {@code text} on the PC (newlines allowed, capped at {@link #MAX_TEXT} characters). */
  public static Request typeText(String text) {
    if (text == null) return null;
    String capped = TextLimits.cut(text, MAX_TEXT);
    return post("/api/key", "{\"action\":\"type\",\"text\":" + quote(capped) + "}");
  }

  /** {@code action} must be in {@link #MEDIA_ACTIONS}; invalid actions return null. */
  public static Request media(String action) {
    if (action == null || !MEDIA_ACTIONS.contains(action)) return null;
    return post("/api/media", "{\"action\":\"" + action + "\"}");
  }

  /** Best-effort system volume 0..100 (the server steps the volume keys by the delta). */
  public static Request volume(int percent) {
    int v = clamp(percent, 0, 100);
    return post("/api/volume", "{\"value\":" + v + "}");
  }

  public static Request clipboardSet(String text) {
    if (text == null) return null;
    String capped = TextLimits.cut(text, MAX_TEXT);
    return post("/api/clipboard", "{\"op\":\"set\",\"text\":" + quote(capped) + "}");
  }

  public static Request clipboardGet() {
    return post("/api/clipboard", "{\"op\":\"get\"}");
  }

  /**
   * Opens {@code url} in the PC's default browser. Only http/https URLs are sent; anything else
   * (file://, cmd://, javascript:, empty…) returns null so the app never asks the PC to open it.
   */
  public static Request openUrl(String url) {
    String safe = RemoteLink.normalizeOpenUrl(url);
    if (safe == null) return null;
    return post("/api/openurl", "{\"url\":" + quote(safe) + "}");
  }

  /** {@code action} must be in {@link #POWER_ACTIONS}; invalid actions return null. */
  public static Request power(String action, boolean confirm) {
    if (action == null || !POWER_ACTIONS.contains(action)) return null;
    return post(
        "/api/power",
        "{\"action\":\"" + action + "\",\"confirm\":" + (confirm ? "true" : "false") + "}");
  }

  /**
   * v0.1.22: exchanges a one-time 6-digit pairing code for the pairing token
   * ({@code POST /api/pair}). The code travels as a JSON string so "012345" keeps its leading
   * zero; anything that is not exactly 6 ASCII digits returns null.
   */
  public static Request pair(String code) {
    String c = PairingCode.clean(code);
    if (!PairingCode.isCode(c)) return null;
    return post(PAIR_PATH, "{\"code\":" + quote(c) + "}");
  }

  private static Request post(String path, String body) {
    return new Request("POST", path, body);
  }

  public static String normalizeButton(String button) {
    return "right".equalsIgnoreCase(button) ? "right" : "left";
  }

  /** True when the power action can destroy open work and must be confirmed in the UI. */
  public static boolean requiresConfirmation(String action) {
    return action != null && DESTRUCTIVE_POWER.contains(action);
  }

  // ---------------------------------------------------------------- JSON helpers

  public static String quote(String s) {
    StringBuilder out = new StringBuilder(s.length() + 16);
    out.append('"');
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      switch (ch) {
        case '"':
          out.append("\\\"");
          break;
        case '\\':
          out.append("\\\\");
          break;
        case '\n':
          out.append("\\n");
          break;
        case '\r':
          out.append("\\r");
          break;
        case '\t':
          out.append("\\t");
          break;
        case '\b':
          out.append("\\b");
          break;
        case '\f':
          out.append("\\f");
          break;
        default:
          if (ch < 0x20) {
            out.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
          } else {
            out.append(ch);
          }
      }
    }
    out.append('"');
    return out.toString();
  }

  /** Compact JSON number: integers without ".0", others rounded to 2 decimals. */
  public static String number(double v) {
    if (Double.isNaN(v) || Double.isInfinite(v)) return "0";
    double r = Math.round(v * 100.0) / 100.0;
    if (r == 0.0) return "0";
    if (r == Math.rint(r) && Math.abs(r) < 1e12) return Long.toString((long) r);
    String s = String.format(Locale.ROOT, "%.2f", r);
    while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
    if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
    return s;
  }

  /**
   * Minimal JSON parser for server replies (objects, arrays, strings, numbers, booleans, null).
   * Returns an empty map for null/blank/malformed input — callers treat that as a bad reply.
   */
  public static Map<String, Object> parseObject(String json) {
    if (json == null) return Collections.emptyMap();
    try {
      Parser p = new Parser(json);
      Object v = p.value();
      p.ws();
      // v0.1.13: RFC 8259 §2 — a document is one value, so trailing garbage ("{…} x") is not
      // valid JSON and must not be accepted as a server reply.
      if (p.i != json.length()) return Collections.emptyMap();
      if (v instanceof Map) {
        @SuppressWarnings("unchecked")
        Map<String, Object> m = (Map<String, Object>) v;
        return m;
      }
    } catch (RuntimeException ignored) {
    } catch (StackOverflowError ignored) {
      // v0.0.7: the Parser depth guard (MAX_JSON_DEPTH) rejects deep nesting first; this keeps a
      // stray recursive descent from crashing the main thread with an Error.
    }
    return Collections.emptyMap();
  }

  public static String str(Map<String, Object> m, String key) {
    if (m == null) return "";
    Object v = m.get(key);
    return v == null ? "" : String.valueOf(v);
  }

  public static boolean bool(Map<String, Object> m, String key) {
    if (m == null) return false;
    Object v = m.get(key);
    if (v instanceof Boolean) return (Boolean) v;
    if (v instanceof Number) return ((Number) v).doubleValue() != 0;
    return "true".equalsIgnoreCase(String.valueOf(v));
  }

  /**
   * Server version reported by a /api/ping or /api/status reply ("serverVersion", else "version").
   *
   * <p>v0.1.15: only a real version token is accepted (at least one ASCII digit, release-tag
   * characters, at most 64 chars) and returned normalized without a leading "v". Digit-less
   * values such as "v", "vv", "v-" or "v." used to reach compareVersions, which read them as
   * 0.0.0 … 0 — not older than MIN_SERVER_COMPAT — so a bogus reply was reported as
   * {@link #COMPAT_OK}. Such values now report "" (unknown compatibility).
   */
  public static String serverVersion(Map<String, Object> json) {
    if (json == null) return "";
    String v = str(json, "serverVersion").trim();
    if (v.isEmpty()) v = str(json, "version").trim();
    if (!AppUpdater.isVersionToken(v)) return "";
    return AppUpdater.normalizeVersion(v);
  }

  /** String list field (e.g. "capabilities") of a reply; empty when missing or malformed. */
  public static List<String> stringList(Map<String, Object> json, String key) {
    List<String> out = new ArrayList<>();
    if (json == null) return out;
    Object raw = json.get(key);
    if (!(raw instanceof List)) return out;
    for (Object o : (List<?>) raw) {
      if (o != null) out.add(String.valueOf(o));
    }
    return out;
  }

  /** True when the server reply advertises the capability (e.g. {@link #CAP_PING}). */
  public static boolean supportsCapability(Map<String, Object> json, String capability) {
    return capability != null && stringList(json, "capabilities").contains(capability);
  }

  /**
   * Compatibility of the PC server described by a /api/ping or /api/status reply:
   * {@link #COMPAT_OK} when it reports a version at or above {@link #MIN_SERVER_COMPAT},
   * {@link #COMPAT_OUTDATED} for an older release (e.g. 0.0.5), or {@link #COMPAT_UNKNOWN}
   * when no version was reported.
   */
  public static String serverCompatibility(Map<String, Object> json) {
    if (json == null || json.isEmpty()) return COMPAT_UNKNOWN;
    String version = serverVersion(json);
    if (version.isEmpty()) return COMPAT_UNKNOWN;
    if (AppUpdater.compareVersions(version, MIN_SERVER_COMPAT) < 0) return COMPAT_OUTDATED;
    return COMPAT_OK;
  }

  /** Result of a parsed server reply. */
  public static final class Reply {
    public final int code;
    public final String body;
    public final String error;
    /** Set when the HTTP layer itself failed (no server listener / timeout / DNS…). */
    public final boolean transportError;

    public Reply(int code, String body, String error, boolean transportError) {
      this.code = code;
      this.body = body;
      this.error = error;
      this.transportError = transportError;
    }

    public boolean ok() {
      return !transportError && code >= 200 && code < 300 && bool(parseObject(body), "ok");
    }

    public Map<String, Object> json() {
      return parseObject(body);
    }

    /** Short human-readable failure: server "error" field or the transport message. */
    public String errorText() {
      Map<String, Object> j = json();
      String e = str(j, "error");
      if (!e.isEmpty()) return e;
      if (transportError) return error == null ? "network" : error;
      return "HTTP " + code;
    }
  }

  // ---------------------------------------------------------------- tiny recursive-descent JSON

  private static final class Parser {
    final String s;
    int i;
    int depth;

    Parser(String s) {
      this.s = s;
    }

    void ws() {
      while (i < s.length()) {
        char c = s.charAt(i);
        if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++;
        else break;
      }
    }

    Object value() {
      ws();
      if (i >= s.length()) throw new IllegalArgumentException("eof");
      char c = s.charAt(i);
      if (c == '{') return object();
      if (c == '[') return array();
      if (c == '"') return string();
      if (c == 't' && s.startsWith("true", i)) {
        i += 4;
        return Boolean.TRUE;
      }
      if (c == 'f' && s.startsWith("false", i)) {
        i += 5;
        return Boolean.FALSE;
      }
      if (c == 'n' && s.startsWith("null", i)) {
        i += 4;
        return null;
      }
      return number();
    }

    Map<String, Object> object() {
      if (++depth > MAX_JSON_DEPTH) throw new IllegalArgumentException("JSON nested too deep");
      Map<String, Object> m = new LinkedHashMap<>();
      i++; // {
      ws();
      if (i < s.length() && s.charAt(i) == '}') {
        i++;
        depth--;
        return m;
      }
      while (true) {
        ws();
        String key = string();
        ws();
        expect(':');
        m.put(key, value());
        ws();
        if (i >= s.length()) throw new IllegalArgumentException("eof");
        char c = s.charAt(i++);
        if (c == '}') break;
        if (c != ',') throw new IllegalArgumentException("comma");
      }
      depth--;
      return m;
    }

    List<Object> array() {
      if (++depth > MAX_JSON_DEPTH) throw new IllegalArgumentException("JSON nested too deep");
      List<Object> a = new ArrayList<>();
      i++; // [
      ws();
      if (i < s.length() && s.charAt(i) == ']') {
        i++;
        depth--;
        return a;
      }
      while (true) {
        a.add(value());
        ws();
        if (i >= s.length()) throw new IllegalArgumentException("eof");
        char c = s.charAt(i++);
        if (c == ']') break;
        if (c != ',') throw new IllegalArgumentException("comma");
      }
      depth--;
      return a;
    }

    String string() {
      expect('"');
      StringBuilder out = new StringBuilder();
      while (i < s.length()) {
        char c = s.charAt(i++);
        if (c == '"') return out.toString();
        if (c != '\\') {
          // v0.1.13: RFC 8259 §7 — a raw control character (U+0000..U+001F) is invalid JSON.
          if (c < 0x20) throw new IllegalArgumentException("control char in string");
          out.append(c);
          continue;
        }
        if (i >= s.length()) throw new IllegalArgumentException("escape");
        char e = s.charAt(i++);
        switch (e) {
          case '"':
            out.append('"');
            break;
          case '\\':
            out.append('\\');
            break;
          case '/':
            out.append('/');
            break;
          case 'n':
            out.append('\n');
            break;
          case 'r':
            out.append('\r');
            break;
          case 't':
            out.append('\t');
            break;
          case 'b':
            out.append('\b');
            break;
          case 'f':
            out.append('\f');
            break;
          case 'u':
            if (i + 4 > s.length()) throw new IllegalArgumentException("unicode");
            // v0.1.13: exactly four ASCII hex digits (Integer.parseInt also accepted a sign and
            // full-width / Arabic-Indic digits, which are not JSON escapes).
            int code = 0;
            for (int k = 0; k < 4; k++) {
              int d = hexDigit(s.charAt(i + k));
              if (d < 0) throw new IllegalArgumentException("unicode");
              code = (code << 4) | d;
            }
            out.append((char) code);
            i += 4;
            break;
          default:
            // v0.1.13: RFC 8259 §7 allows only the escapes above; \x was silently read as x.
            throw new IllegalArgumentException("bad escape");
        }
      }
      throw new IllegalArgumentException("unterminated");
    }

    Double number() {
      // v0.1.13: RFC 8259 §6 number grammar — ["-"] ("0" | [1-9][0-9]*) ("." [0-9]+)?
      // ([eE] [+-]? [0-9]+)?. The old scanner accepted 01, -01, 1., .5 and +1 (Double.parseDouble
      // tolerates them) as if they were valid JSON.
      int start = i;
      if (i < s.length() && s.charAt(i) == '-') i++;
      if (i >= s.length()) throw new IllegalArgumentException("number");
      char first = s.charAt(i);
      if (first == '0') {
        i++;
      } else if (first >= '1' && first <= '9') {
        i++;
        while (i < s.length() && asciiDigit(s.charAt(i))) i++;
      } else {
        throw new IllegalArgumentException("bad number at " + start);
      }
      if (i < s.length() && s.charAt(i) == '.') {
        i++;
        int frac = i;
        while (i < s.length() && asciiDigit(s.charAt(i))) i++;
        if (i == frac) throw new IllegalArgumentException("bad number at " + start);
      }
      if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
        i++;
        if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
        int exp = i;
        while (i < s.length() && asciiDigit(s.charAt(i))) i++;
        if (i == exp) throw new IllegalArgumentException("bad number at " + start);
      }
      // v0.1.14: 1e999 overflows to Infinity (NaN is impossible under the grammar) — a server
      // reply must carry finite JSON numbers, so treat the whole reply as malformed.
      double d = Double.parseDouble(s.substring(start, i));
      if (Double.isNaN(d) || Double.isInfinite(d)) {
        throw new IllegalArgumentException("bad number at " + start);
      }
      return Double.valueOf(d);
    }

    void expect(char ch) {
      if (i >= s.length() || s.charAt(i) != ch) throw new IllegalArgumentException("expected " + ch);
      i++;
    }
  }

  /** v0.1.13: ASCII hex digit value 0..15, or -1 (same rule as AppUpdater / RemoteBackup). */
  static int hexDigit(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
  }

  /** v0.1.13: ASCII decimal digit only (never Unicode digits). */
  static boolean asciiDigit(char c) {
    return c >= '0' && c <= '9';
  }

  private static int clamp(int v, int lo, int hi) {
    return v < lo ? lo : Math.min(v, hi);
  }
}
