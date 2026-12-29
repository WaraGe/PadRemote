// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.25 — last three update-check results (success/failure, time, reason) + failure classification, pure Java.
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v0.1.25 (SmoothOS v0.4.5 · PayCal v0.4.9 cross-patch): the last three update-check results
 * shown on the update card — success or failure, the check time and the failure reason. Pure
 * Java (only the strict {@link AppUpdater#parseJsonDocument(String)} parser), so the JVM tests
 * pin every boundary:
 *
 * <ul>
 *   <li>{@link #append(String, boolean, long, String)} puts the newest result first and keeps at
 *       most {@link #MAX_RECORDS} (3) entries; a time of 0 or below (or beyond the sane clock
 *       range) is not stored, and a damaged previous value starts an empty history instead of
 *       throwing;</li>
 *   <li>{@link #parse(String)} ignores a non-array, an over-long (over {@link #MAX_RAW_CHARS}) or
 *       tampered value and every entry whose ok/at has the wrong shape, never throws;</li>
 *   <li>a failure reason goes through {@link #sanitizeError(String)}: ANSI escapes, control and
 *       FORMAT characters are dropped, newlines fold to one space and the text is clipped to
 *       {@link #MAX_ERROR_CHARS} (surrogate safe) — remote or device text never reaches the card
 *       or TalkBack raw;</li>
 *   <li>{@link #line(Record)} is one card line: {@code "성공 · 12-29 17:40" } or
 *       {@code "실패 · 12-29 17:40 — reason"} built by the caller from {@link #sanitizeError}.</li>
 *   <li>v0.1.25 (NextStop v0.1.26 cross-patch): {@link #failureClass(String)} sorts a cleaned failure
 *       reason into a short label — offline (DNS / unreachable), timeout, HTTP 403, another HTTP
 *       status, TLS, response format or blocked redirect — so the card shows
 *       {@code 실패 · 12-29 17:40 — 오프라인} instead of a raw exception string. The labels live in
 *       {@code Lang} (six languages); {@link #httpStatus(String)} returns the 3-digit HTTP code.</li>
 * </ul>
 */
public final class UpdateHistory {
  private UpdateHistory() {}

  /** Entries kept for the card (three lines). */
  public static final int MAX_RECORDS = 3;
  /** Longest failure reason on one line (surrogate-safe clip with an ellipsis). */
  public static final int MAX_ERROR_CHARS = 120;
  /** Stored history text longer than this is treated as damaged and not read. */
  public static final int MAX_RAW_CHARS = 4096;
  /** Longest raw failure text inspected before cleaning (guards against huge exception text). */
  static final int MAX_RAW_ERROR_CHARS = 4096;
  /** Sane upper bound for a stored check time (year 3000) — anything beyond is a damaged value. */
  static final long MAX_TIME_MS = 32503680000000L;

  // ---- v0.1.25: failure classes (0 = not classified) ----
  public static final int FAIL_NONE = 0;
  public static final int FAIL_OFFLINE = 1;
  public static final int FAIL_TIMEOUT = 2;
  public static final int FAIL_HTTP_403 = 3;
  public static final int FAIL_HTTP = 4;
  public static final int FAIL_TLS = 5;
  public static final int FAIL_FORMAT = 6;
  public static final int FAIL_REDIRECT = 7;

  /** One check result. */
  public static final class Record {
    public final boolean ok;
    public final long atMs;
    public final String error;

    public Record(boolean ok, long atMs, String error) {
      this.ok = ok;
      this.atMs = atMs;
      this.error = error == null ? "" : error;
    }

    /** True only for a failed check with a reason. */
    public boolean hasError() {
      return !ok && !error.isEmpty();
    }
  }

  /**
   * One safe line of a failure reason: the input is capped first, then {@link TextLimits#clean}
   * drops ANSI escapes, control/FORMAT characters and lone surrogates and folds whitespace runs
   * into single spaces; the result is clipped to {@link #MAX_ERROR_CHARS} (surrogate safe, with
   * an ellipsis). Never null.
   */
  public static String sanitizeError(String raw) {
    if (raw == null) return "";
    String bounded = TextLimits.cut(raw, MAX_RAW_ERROR_CHARS);
    String clean = TextLimits.clean(bounded);
    if (clean.length() > MAX_ERROR_CHARS) {
      int end = MAX_ERROR_CHARS - 1;
      if (end > 0 && Character.isHighSurrogate(clean.charAt(end - 1))) end--;
      clean = TextLimits.cut(clean, end).trim() + "\u2026";
    }
    return clean;
  }

  /**
   * v0.1.25 (NextStop v0.1.26 cross-patch): classifies a failure reason into one short category
   * so the card can show a readable label instead of the raw error text. The reason is cleaned
   * with {@link #sanitizeError(String)} first; the checks run in this order:
   *
   * <ol>
   *   <li>offline — DNS failure ("unable to resolve host", "unknownhost", "no address
   *       associated", "could not resolve host", or an error text that is only a GitHub host
   *       name such as {@code api.github.com} — the JVM UnknownHostException message),
   *       "failed to connect", "network is unreachable", "no route to host", "enetcunnreach",
   *       "enetunreach", "errname not resolved";</li>
   *   <li>HTTP — the first {@code HTTP <3-digit>} code (400–599): 403 is its own class, any other
   *       code {@link #FAIL_HTTP}; {@link #httpStatus(String)} returns the code. (Checked before
   *       timeout: the checker joins the API error and the web-fallback error with " / ", so
   *       {@code HTTP 403 / timed out} is a rate-limited API first.)</li>
   *   <li>timeout — "timed out", "timeout", "time out";</li>
   *   <li>TLS — "ssl", "handshake", "certificate", "trust anchor";</li>
   *   <li>format — "invalid release json", "bad release tag", "not found in page", "invalid
   *       json", "draft release", "prerelease release";</li>
   *   <li>redirect — "blocked redirect", "disallowed download url", "bad redirect", "redirect
   *       without location", "too many redirects".</li>
   * </ol>
   *
   * Anything else (and an empty reason) is {@link #FAIL_NONE}. Never throws.
   */
  public static int failureClass(String rawError) {
    String error = sanitizeError(rawError);
    if (error.isEmpty()) return FAIL_NONE;
    String lower = error.toLowerCase(Locale.ROOT);
    if (containsAny(lower, "unable to resolve host", "unknownhost", "no address associated",
        "failed to connect", "network is unreachable", "network unreachable", "no route to host",
        "enetcunnreach", "enetunreach", "errname not resolved", "could not resolve host")
        || isHostOnlyOffline(lower)) {
      return FAIL_OFFLINE;
    }
    // v0.1.25: an HTTP status is checked before timeout — the checker joins the API error and
    // the web-fallback error with " / ", so "HTTP 403 / timed out" is a rate-limited API first.
    int code = httpStatus(error);
    if (code == 403) return FAIL_HTTP_403;
    if (code > 0) return FAIL_HTTP;
    if (containsAny(lower, "timed out", "timeout", "time out")) return FAIL_TIMEOUT;
    if (containsAny(lower, "ssl", "handshake", "certificate", "trust anchor")) return FAIL_TLS;
    if (containsAny(lower, "invalid release json", "bad release tag", "not found in page",
        "invalid json", "draft release", "prerelease release")) {
      return FAIL_FORMAT;
    }
    if (containsAny(lower, "blocked redirect", "disallowed download url", "bad redirect",
        "redirect without location", "too many redirects")) {
      return FAIL_REDIRECT;
    }
    return FAIL_NONE;
  }

  /**
   * True when the cleaned error text is nothing but this project's GitHub hosts (one or two of
   * them joined by the checker's " / " separator or spaces) — a DNS failure whose exception
   * message is only the host name on a desktop JVM ({@code UnknownHostException: api.github.com}).
   */
  private static boolean isHostOnlyOffline(String lower) {
    String rest = lower;
    for (String host : new String[] {"api.github.com", "github.com",
        "objects.githubusercontent.com", "release-assets.githubusercontent.com"}) {
      rest = rest.replace(host, " ");
    }
    rest = rest.replace("/", " ").replace(",", " ").replace(" ", "");
    return rest.isEmpty();
  }

  /**
   * v0.1.25: the first {@code HTTP <3-digit>} status code (400–599) in the cleaned reason — also
   * matches the checker's {@code redirect HTTP 404} wording — or 0 when there is none.
   */
  public static int httpStatus(String rawError) {
    String lower = sanitizeError(rawError).toLowerCase(Locale.ROOT);
    int from = 0;
    while (from < lower.length()) {
      int i = lower.indexOf("http ", from);
      if (i < 0) return 0;
      int p = i + 5;
      if (p + 3 <= lower.length()) {
        char a = lower.charAt(p);
        char b = lower.charAt(p + 1);
        char c = lower.charAt(p + 2);
        boolean digits = a >= '0' && a <= '9' && b >= '0' && b <= '9' && c >= '0' && c <= '9';
        boolean end = p + 3 == lower.length() || lower.charAt(p + 3) < '0' || lower.charAt(p + 3) > '9';
        if (digits && end) {
          int code = (a - '0') * 100 + (b - '0') * 10 + (c - '0');
          if (code >= 400 && code <= 599) return code;
        }
      }
      from = i + 5;
    }
    return 0;
  }

  private static boolean containsAny(String text, String... needles) {
    for (String n : needles) {
      if (n != null && !n.isEmpty() && text.contains(n)) return true;
    }
    return false;
  }

  /** Reads the stored history (newest first, at most MAX_RECORDS). A damaged value is an empty list. */
  public static List<Record> parse(String raw) {
    List<Record> out = new ArrayList<>();
    if (raw == null) return out;
    String text = raw.trim();
    if (text.isEmpty() || text.length() > MAX_RAW_CHARS) return out;
    Object root = AppUpdater.parseJsonDocument(text);
    if (!(root instanceof List)) return out;
    for (Object o : (List<?>) root) {
      if (out.size() >= MAX_RECORDS) break;
      if (!(o instanceof Map)) continue;
      Map<?, ?> m = (Map<?, ?>) o;
      Object okVal = m.get("ok");
      Object atVal = m.get("at");
      if (!(okVal instanceof Boolean)) continue;
      long at = wholeNumber(atVal);
      if (at <= 0L || at > MAX_TIME_MS) continue;
      boolean ok = (Boolean) okVal;
      Object errVal = m.get("error");
      String err = !ok && errVal instanceof String ? sanitizeError((String) errVal) : "";
      out.add(new Record(ok, at, err));
    }
    return out;
  }

  /** An integral JSON number inside the sane time range, or -1 (booleans, strings, NaN/Infinity refused). */
  private static long wholeNumber(Object v) {
    if (v instanceof Long || v instanceof Integer || v instanceof Short || v instanceof Byte) {
      return ((Number) v).longValue();
    }
    if (v instanceof Number) {
      double d = ((Number) v).doubleValue();
      if (Double.isNaN(d) || Double.isInfinite(d) || d != Math.rint(d)) return -1L;
      if (d <= 0.0 || d > (double) MAX_TIME_MS) return -1L;
      return (long) d;
    }
    return -1L;
  }

  /**
   * Puts one new result in front of the stored history and serialises the newest MAX_RECORDS
   * entries as compact JSON. A time of 0 or below (or beyond the sane clock range) is not stored;
   * a damaged old value is ignored.
   */
  public static String append(String raw, boolean ok, long atMs, String error) {
    List<Record> prev = parse(raw);
    List<Record> all = new ArrayList<>(MAX_RECORDS);
    if (atMs > 0L && atMs <= MAX_TIME_MS) {
      all.add(new Record(ok, atMs, ok ? "" : sanitizeError(error)));
    }
    for (Record r : prev) {
      if (all.size() >= MAX_RECORDS) break;
      if (r != null) all.add(r);
    }
    if (all.isEmpty()) return "";
    StringBuilder b = new StringBuilder("[");
    for (int i = 0; i < all.size(); i++) {
      Record r = all.get(i);
      if (i > 0) b.append(',');
      b.append("{\"ok\":").append(r.ok)
          .append(",\"at\":").append(r.atMs)
          .append(",\"error\":").append(jsonString(r.error)).append('}');
    }
    return b.append(']').toString();
  }

  /** Minimal JSON string literal (only control / quote / backslash need escaping after sanitizeError). */
  private static String jsonString(String s) {
    if (s == null) return "\"\"";
    StringBuilder b = new StringBuilder("\"");
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '"' || c == '\\') {
        b.append('\\').append(c);
      } else if (c < 0x20 || c == 0x7F) {
        b.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
      } else {
        b.append(c);
      }
    }
    return b.append('"').toString();
  }
}
