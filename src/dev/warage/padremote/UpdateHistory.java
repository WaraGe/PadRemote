// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.24 — last three update-check results (success/failure, time, reason), pure Java.
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * v0.1.24 (SmoothOS v0.4.5 · PayCal v0.4.9 cross-patch): the last three update-check results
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
