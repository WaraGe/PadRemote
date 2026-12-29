// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.32 — last three update-download outcomes (result · time · elapsed ms · file ·
// reason) with their own diagnostics block, pure Java (PadCTS v1.3.14/v1.3.15 · PadGuard
// v0.3.7 · PayCal v0.5.9 parity).
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * PadRemote v0.1.32 (PadCTS v1.3.14 · PadGuard v0.3.7 · PayCal v0.5.9 cross-patch): the last
 * {@link #MAX_RECORDS} (3) update-download outcomes, shown on the UPDATE card as {@code 다운로드
 * 기록 (최근 3건)} with their own {@code [기록 비우기]} and in the diagnostics report. Each record
 * is structured:
 *
 * <ul>
 *   <li>{@link Record#result} — one of {@link #RESULT_OK} ({@code ok}), {@code canceled},
 *       {@code space}, {@code sha} or {@code failed};</li>
 *   <li>{@link Record#atMs} — when the download ended (sane range only, like {@link
 *       UpdateHistory#MAX_AT_MS});</li>
 *   <li>{@link Record#elapsedMs} — how long the download took in ms from the monotonic clock
 *       ({@link System#nanoTime()}); for a user cancel this is the cancel latency from the
 *       [다운로드 취소] tap to the worker stopping (0 = not recorded / an old record);</li>
 *   <li>{@link Record#file} — the verified APK file name for a success (cleaned, token-masked,
 *       clipped to {@link #MAX_FILE_CHARS});</li>
 *   <li>{@link Record#detail} — the cleaned, token-masked failure/cancel reason (clipped to
 *       {@link #MAX_DETAIL_CHARS}).</li>
 * </ul>
 *
 * <p>{@link #append(String, String, long, long, String, String)} puts the newest record in front
 * and keeps at most three as compact JSON; an unknown result code, a zero/out-of-range time or a
 * damaged previous value never throws (the bad record is ignored / the old list is rewritten).
 * {@link #parse(String)} refuses a non-array, an over-long (over {@link #MAX_RAW_CHARS}) or
 * tampered value and every entry with a wrong-typed field. {@link #line(Record, String)} reuses
 * {@link UpdateHistory#lastDownloadLine(String, String, String, String)} so a record reads like
 * {@code 성공 · 12-29 21:40 · 275 ms · PadRemote-0.1.32.apk}, {@code 취소 · 12-29 21:40 · 124 ms}
 * or {@code 실패 · 12-29 21:40 · 1,003 ms · 저장 공간 부족}. The elapsed fragment is omitted when
 * the record has none.
 */
public final class DownloadHistory {
  private DownloadHistory() {}

  /** Records kept for the card and the diagnostics report (최근 3건). */
  public static final int MAX_RECORDS = 3;
  /** Result code of a verified download (the newest pending APK is on disk). */
  public static final String RESULT_OK = "ok";
  /** Result code of a download the user stopped with [다운로드 취소]. */
  public static final String RESULT_CANCELED = "canceled";
  /** Result code of a download that ran out of storage (ENOSPC). */
  public static final String RESULT_SPACE = "space";
  /** Result code of a download whose SHA-256 / APK verification failed. */
  public static final String RESULT_SHA = "sha";
  /** Result code of any other failure (network · HTTP · response format …). */
  public static final String RESULT_FAILED = "failed";
  /** Longest stored JSON text read back ({@code 3} worst-case records round-trip comfortably). */
  public static final int MAX_RAW_CHARS = 4096;
  /** Longest file name kept in one record. */
  public static final int MAX_FILE_CHARS = 80;
  /** Longest failure/cancel reason kept in one record. */
  public static final int MAX_DETAIL_CHARS = 200;
  /** Sane upper bound for a stored time — the same bound every other stored timestamp uses. */
  public static final long MAX_TIME_MS = UpdateHistory.MAX_AT_MS;
  /**
   * Sane upper bound for a stored download duration (10 minutes). The download core's own budget
   * is {@link AppUpdater#DOWNLOAD_TOTAL_MS} (3 minutes); a value above this is treated as damaged
   * and shown as no elapsed time.
   */
  public static final long MAX_ELAPSED_MS = 600_000L;
  /** Raw failure text inspected before cleaning (guards against huge exception text). */
  static final int MAX_RAW_DETAIL_CHARS = 2048;

  /** One download outcome. */
  public static final class Record {
    public final String result;
    public final long atMs;
    /** v0.1.32: download duration in ms from the monotonic clock, 0 when not recorded. */
    public final long elapsedMs;
    public final String file;
    public final String detail;

    /** A record without an elapsed time. */
    public Record(String result, long atMs, String file, String detail) {
      this(result, atMs, 0L, file, detail);
    }

    /** A record carrying the monotonic download (or cancel) elapsed ms. */
    public Record(String result, long atMs, long elapsedMs, String file, String detail) {
      this.result = normalizeResult(result);
      this.atMs = atMs;
      this.elapsedMs = cleanElapsed(elapsedMs);
      this.file = cleanFile(file);
      this.detail = cleanDetail(detail);
    }
  }

  /** Lower-case result code when it is one of the five known codes, else "". */
  public static String normalizeResult(String raw) {
    if (raw == null) return "";
    String r = raw.trim().toLowerCase(Locale.ROOT);
    if (RESULT_OK.equals(r)
        || RESULT_CANCELED.equals(r)
        || RESULT_SPACE.equals(r)
        || RESULT_SHA.equals(r)
        || RESULT_FAILED.equals(r)) {
      return r;
    }
    return "";
  }

  /** v0.1.32: true for a failed download record (space · sha · failed) — not ok or canceled. */
  public static boolean isFailure(Record rec) {
    if (rec == null) return false;
    return RESULT_SPACE.equals(rec.result)
        || RESULT_SHA.equals(rec.result)
        || RESULT_FAILED.equals(rec.result);
  }

  /** v0.1.32: a plausible elapsed time — strictly positive and at most {@link #MAX_ELAPSED_MS}. */
  public static long cleanElapsed(long elapsedMs) {
    return elapsedMs > 0L && elapsedMs <= MAX_ELAPSED_MS ? elapsedMs : 0L;
  }

  /**
   * v0.1.32: localized elapsed-time fragment — {@code 275 ms} (group separators, six languages),
   * or "" when the record has no sane elapsed time (old records, damaged values).
   */
  public static String elapsedText(long elapsedMs) {
    long ms = cleanElapsed(elapsedMs);
    if (ms <= 0L) return "";
    return Lang.f("update_hist_elapsed", String.format(Locale.ROOT, "%,d", ms));
  }

  /**
   * v0.1.32: the stored result code for one finished download — success → {@link #RESULT_OK},
   * user cancel (canceled reason key or an interrupted error) → {@link #RESULT_CANCELED}, a
   * SHA-256 / APK verification failure → {@link #RESULT_SHA}, a full cache volume → {@link
   * #RESULT_SPACE}, anything else → {@link #RESULT_FAILED}. A cancel requested after the download
   * already succeeded (ok=true) is recorded as the real result: success.
   */
  public static String resultCode(boolean ok, String reasonKey, String detail) {
    if (ok) return RESULT_OK;
    if ("update_download_canceled".equals(reasonKey) || AppUpdater.isInterruptError(detail)) {
      return RESULT_CANCELED;
    }
    if ("update_sha_failed".equals(reasonKey)) return RESULT_SHA;
    if (AppUpdater.isSpaceFailure(detail)) return RESULT_SPACE;
    return RESULT_FAILED;
  }

  /** v0.1.32: a safe single-line file name — cleaned, token-masked, clipped to 80 chars. */
  public static String cleanFile(String raw) {
    if (raw == null) return "";
    return clip(UpdateHistory.sanitizeError(raw), MAX_FILE_CHARS);
  }

  /** v0.1.32: a safe single-line reason — cleaned, token-masked, clipped to 200 chars. */
  public static String cleanDetail(String raw) {
    if (raw == null) return "";
    String bounded =
        raw.length() > MAX_RAW_DETAIL_CHARS ? raw.substring(0, MAX_RAW_DETAIL_CHARS) : raw;
    return clip(UpdateHistory.sanitizeDetail(bounded), MAX_DETAIL_CHARS);
  }

  /** Surrogate-safe cut to at most {@code max} UTF-16 units, ending in an ellipsis when cut. */
  private static String clip(String s, int max) {
    if (s == null) return "";
    if (s.length() <= max) return s;
    if (max <= 0) return "";
    int end = max - 1;
    if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) end--;
    return s.substring(0, end).trim() + "\u2026";
  }

  /**
   * v0.1.32: one localized download-record line — {@code 성공 · 12-29 21:40 · 275 ms ·
   * PadRemote-0.1.32.apk}, {@code 취소 · 12-29 21:40 · 124 ms} or {@code 실패 · 12-29 21:40 ·
   * 1,003 ms · 저장 공간 부족}. The elapsed fragment sits right after the time when the record
   * carries one. Never null; "" for null or an unusable record/time.
   */
  public static String line(Record rec, String timeText) {
    if (rec == null) return "";
    String time = UpdateHistory.cleanLine(timeText);
    String elapsed = elapsedText(rec.elapsedMs);
    String timePart;
    if (elapsed.isEmpty()) {
      timePart = time;
    } else if (time.isEmpty()) {
      timePart = elapsed;
    } else {
      timePart = time + " \u00b7 " + elapsed;
    }
    return UpdateHistory.lastDownloadLine(rec.result, rec.file, rec.detail, timePart);
  }

  /**
   * v0.1.32: the diagnostics report lines for the download history — the heading line
   * ({@code 다운로드 기록 (최근 3건):}) followed by one bullet line per record (at most {@link
   * #MAX_RECORDS}). An empty or null list returns an empty list so the caller appends nothing.
   */
  public static List<String> reportLines(List<Record> records) {
    List<String> out = new ArrayList<>();
    if (records == null) return out;
    List<String> bullets = new ArrayList<>();
    for (Record r : records) {
      if (r == null) continue;
      if (bullets.size() >= MAX_RECORDS) break;
      String bullet = UpdateHistory.cleanLine("\u2022 " + line(r, formatTime(r.atMs)));
      if (bullet.isEmpty() || "\u2022".equals(bullet)) continue;
      bullets.add(bullet);
    }
    if (bullets.isEmpty()) return out;
    out.add(UpdateHistory.cleanLine(Lang.f("update_dl_history_title", bullets.size())) + ":");
    out.addAll(bullets);
    return out;
  }

  /** "yyyy-MM-dd HH:mm" of a stored download record time, or "" when invalid. */
  private static String formatTime(long ms) {
    long at = Math.min(MAX_TIME_MS, Math.max(0L, ms));
    if (at <= 0L) return "";
    try {
      return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)
          .format(new java.util.Date(at));
    } catch (RuntimeException e) {
      return "";
    }
  }

  /** Reads the stored download records (newest first, at most 3). A damaged value is an empty list. */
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
      Object resultVal = m.get("result");
      if (!(resultVal instanceof String)) continue;
      String result = normalizeResult((String) resultVal);
      if (result.isEmpty()) continue;
      long at = wholeTime(m.get("at"));
      if (at <= 0L || at > MAX_TIME_MS) continue;
      long elapsed = cleanElapsed(UpdateHistory.wholeNumber(m.get("ms")));
      Object fileVal = m.get("file");
      Object detailVal = m.get("detail");
      out.add(
          new Record(
              result,
              at,
              elapsed,
              fileVal instanceof String ? (String) fileVal : "",
              detailVal instanceof String ? (String) detailVal : ""));
    }
    return Collections.unmodifiableList(out);
  }

  /** An integral JSON number inside the sane time range, or -1 (booleans, strings, NaN/Infinity refused). */
  private static long wholeTime(Object v) {
    long n = UpdateHistory.wholeNumber(v);
    return n <= 0L || n > MAX_TIME_MS ? -1L : n;
  }

  /** Puts one new download outcome in front of the stored records (no elapsed time). */
  public static String append(String raw, String result, long atMs, String file, String detail) {
    return append(raw, result, atMs, 0L, file, detail);
  }

  /**
   * v0.1.32: puts one new download outcome in front of the stored records and serialises the
   * newest {@link #MAX_RECORDS} as compact JSON ({@code "result"}, {@code "at"}, optional
   * {@code "ms"} when sane and positive, {@code "file"}, optional {@code "detail"}). An unknown
   * result code or an out-of-range time is not stored (the older records are kept); a damaged
   * previous value is ignored. A worst-case list that somehow exceeded {@link #MAX_RAW_CHARS}
   * drops its oldest records instead of growing without bound.
   */
  public static String append(
      String raw, String result, long atMs, long elapsedMs, String file, String detail) {
    List<Record> prev = parse(raw);
    List<Record> all = new ArrayList<>(MAX_RECORDS);
    String res = normalizeResult(result);
    if (!res.isEmpty() && atMs > 0L && atMs <= MAX_TIME_MS) {
      all.add(new Record(res, atMs, elapsedMs, file, detail));
    }
    for (Record r : prev) {
      if (all.size() >= MAX_RECORDS) break;
      if (r != null) all.add(r);
    }
    if (all.isEmpty()) return "";
    String json = serialize(all);
    while (json.length() > MAX_RAW_CHARS && all.size() > 1) {
      all.remove(all.size() - 1);
      json = serialize(all);
    }
    return json.length() <= MAX_RAW_CHARS ? json : "";
  }

  /** Compact JSON array of the given records (oldest last). */
  private static String serialize(List<Record> records) {
    StringBuilder b = new StringBuilder("[");
    for (int i = 0; i < records.size(); i++) {
      Record r = records.get(i);
      if (i > 0) b.append(',');
      b.append("{\"result\":").append(UpdateHistory.jsonString(r.result))
          .append(",\"at\":").append(r.atMs);
      if (r.elapsedMs > 0L) {
        b.append(",\"ms\":").append(r.elapsedMs);
      }
      b.append(",\"file\":").append(UpdateHistory.jsonString(r.file));
      if (!r.detail.isEmpty()) {
        b.append(",\"detail\":").append(UpdateHistory.jsonString(r.detail));
      }
      b.append('}');
    }
    return b.append(']').toString();
  }
}
