// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.33 — last three update-download outcomes (result · time · elapsed ms · file ·
// reason · expected/actual SHA prefixes) with a tapped failed/canceled detail dialog and the
// [다시 다운로드] shortcut, pure Java (PadCTS v1.3.15/v1.3.16 · PadFont v1.3.13 · SmoothOS v0.5.5 ·
// PayCal v0.6.0 parity).
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * PadRemote v0.1.33 (PadCTS v1.3.14 · PadGuard v0.3.7 · PayCal v0.5.9 cross-patch): the last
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
 * {@code 성공 · 12-29 21:40 · 275 ms · PadRemote-0.1.33.apk}, {@code 취소 · 12-29 21:40 · 124 ms}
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
  /**
   * v0.1.33 (SmoothOS v0.5.5 parity): hex digits kept from one expected / received SHA-256 —
   * only the front of each digest is ever stored or shown in the detail dialog.
   */
  public static final int MAX_SHA_STORE_CHARS = 16;
  /** v0.1.33: hex digits of a SHA-256 shown before the ellipsis in the summary line. */
  public static final int SHA_PREFIX_CHARS = 8;

  /** One download outcome. */
  public static final class Record {
    public final String result;
    public final long atMs;
    /** v0.1.33: download duration in ms from the monotonic clock, 0 when not recorded. */
    public final long elapsedMs;
    public final String file;
    public final String detail;
    /** v0.1.33: hex-only front of the expected SHA-256 of a checksum failure, else "". */
    public final String shaExpected;
    /** v0.1.33: hex-only front of the received SHA-256 of a checksum failure, else "". */
    public final String shaActual;

    /** A record without an elapsed time. */
    public Record(String result, long atMs, String file, String detail) {
      this(result, atMs, 0L, file, detail, "", "");
    }

    /** A record carrying the monotonic download (or cancel) elapsed ms. */
    public Record(String result, long atMs, long elapsedMs, String file, String detail) {
      this(result, atMs, elapsedMs, file, detail, "", "");
    }

    /**
     * v0.1.33 (SmoothOS v0.5.5 parity): a record that also carries the expected / received
     * SHA-256 front of a checksum failure (hex digits only, lower-cased, at most
     * {@link #MAX_SHA_STORE_CHARS}; kept only for failure results).
     */
    public Record(
        String result,
        long atMs,
        long elapsedMs,
        String file,
        String detail,
        String shaExpected,
        String shaActual) {
      this.result = normalizeResult(result);
      this.atMs = atMs;
      this.elapsedMs = cleanElapsed(elapsedMs);
      this.file = cleanFile(file);
      this.detail = cleanDetail(detail);
      boolean shaResult =
          RESULT_SHA.equals(this.result)
              || RESULT_SPACE.equals(this.result)
              || RESULT_FAILED.equals(this.result);
      this.shaExpected = shaResult ? cleanSha(shaExpected) : "";
      this.shaActual = shaResult ? cleanSha(shaActual) : "";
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

  /** v0.1.33: true for a failed download record (space · sha · failed) — not ok or canceled. */
  public static boolean isFailure(Record rec) {
    if (rec == null) return false;
    return RESULT_SPACE.equals(rec.result)
        || RESULT_SHA.equals(rec.result)
        || RESULT_FAILED.equals(rec.result);
  }

  /** v0.1.33: true for a download the user stopped with [다운로드 취소]. */
  public static boolean isCanceled(Record rec) {
    return rec != null && RESULT_CANCELED.equals(rec.result);
  }

  /** v0.1.33: true when tapping this row opens the detail dialog (failed or canceled rows). */
  public static boolean detailOpenable(Record rec) {
    return isFailure(rec) || isCanceled(rec);
  }

  /**
   * v0.1.33 (SmoothOS v0.5.5 parity): keeps only hex digits (lower-cased) of one expected or
   * received SHA-256, at most {@link #MAX_SHA_STORE_CHARS} of them, so a tampered or foreign
   * string can never smuggle anything else into the detail dialog or the stored history. ""
   * when there is no hex digit at all.
   */
  public static String cleanSha(String raw) {
    if (raw == null) return "";
    StringBuilder b = new StringBuilder(MAX_SHA_STORE_CHARS);
    for (int i = 0; i < raw.length() && b.length() < MAX_SHA_STORE_CHARS; i++) {
      char c = Character.toLowerCase(raw.charAt(i));
      if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')) b.append(c);
    }
    return b.toString();
  }

  /**
   * v0.1.33: the short front summary of one SHA-256 — its first {@link #SHA_PREFIX_CHARS} hex
   * digits plus one ellipsis (the rest is masked) — or "" when there is no hex digit. Always at
   * most {@link #SHA_PREFIX_CHARS} + 1 characters.
   */
  public static String shaPrefix(String raw) {
    String hex = cleanSha(raw);
    if (hex.isEmpty()) return "";
    return hex.substring(0, Math.min(SHA_PREFIX_CHARS, hex.length())) + "\u2026";
  }

  /**
   * v0.1.33 (SmoothOS v0.5.5 parity): one summary line comparing the expected and the received
   * SHA-256 prefixes ({@code SHA 기대 a1b2c3d4… · 실제 9f8e7d6c…}, six languages), or "" when
   * either side is missing so no partial line is ever shown.
   */
  public static String shaSummaryLine(String expected, String actual) {
    String e = shaPrefix(expected);
    String a = shaPrefix(actual);
    if (e.isEmpty() || a.isEmpty()) return "";
    return Lang.f("update_dl_detail_sha", e, a);
  }

  /** v0.1.33: a plausible elapsed time — strictly positive and at most {@link #MAX_ELAPSED_MS}. */
  public static long cleanElapsed(long elapsedMs) {
    return elapsedMs > 0L && elapsedMs <= MAX_ELAPSED_MS ? elapsedMs : 0L;
  }

  /**
   * v0.1.33: localized elapsed-time fragment — {@code 275 ms} (group separators, six languages),
   * or "" when the record has no sane elapsed time (old records, damaged values).
   */
  public static String elapsedText(long elapsedMs) {
    long ms = cleanElapsed(elapsedMs);
    if (ms <= 0L) return "";
    return Lang.f("update_hist_elapsed", String.format(Locale.ROOT, "%,d", ms));
  }

  /**
   * v0.1.33: the stored result code for one finished download — success → {@link #RESULT_OK},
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
    // v0.1.33: a structural APK verification failure (update_apk_corrupt) is an integrity
    // failure too — record it as sha so the detail dialog offers the verify next step.
    if ("update_sha_failed".equals(reasonKey) || "update_apk_corrupt".equals(reasonKey)) {
      return RESULT_SHA;
    }
    if (AppUpdater.isSpaceFailure(detail)) return RESULT_SPACE;
    return RESULT_FAILED;
  }

  /** v0.1.33: a safe single-line file name — cleaned, token-masked, clipped to 80 chars. */
  public static String cleanFile(String raw) {
    if (raw == null) return "";
    return clip(UpdateHistory.sanitizeError(raw), MAX_FILE_CHARS);
  }

  /** v0.1.33: a safe single-line reason — cleaned, token-masked, clipped to 200 chars. */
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
   * v0.1.33: one localized download-record line — {@code 성공 · 12-29 21:40 · 275 ms ·
   * PadRemote-0.1.33.apk}, {@code 취소 · 12-29 21:40 · 124 ms} or {@code 실패 · 12-29 21:40 ·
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

  // ---------------------------------------------------------------- v0.1.33 failed-row detail dialog

  /** v0.1.33: true when the raw text names a SHA-256 mismatch (not a structural APK problem). */
  private static boolean isShaMismatch(String detail) {
    String d = detail == null ? "" : detail.toLowerCase(Locale.ROOT);
    return d.contains("sha-256 mismatch") || d.contains("sha256 mismatch") || d.contains("sha mismatch");
  }

  /**
   * v0.1.33: short localized classification of a failed or canceled download — space · SHA
   * mismatch · APK integrity · the {@link UpdateHistory#failureClass(String)} label (HTTP 503 ·
   * offline · timed out …) or the cleaned reason itself; "" when nothing is known.
   */
  public static String classificationLabel(Record rec) {
    if (rec == null) return "";
    if (isCanceled(rec)) return Lang.t("update_hist_canceled");
    if (!isFailure(rec)) return "";
    if (RESULT_SPACE.equals(rec.result)) return Lang.t("update_dl_reason_space");
    if (RESULT_SHA.equals(rec.result)) {
      return Lang.t(isShaMismatch(rec.detail) ? "update_dl_reason_sha" : "update_dl_reason_integrity");
    }
    int cls = UpdateHistory.failureClass(rec.detail);
    if (cls == UpdateHistory.FAIL_NONE) return cleanDetail(rec.detail);
    return UpdateHistory.reasonLabel(rec.detail);
  }

  /**
   * v0.1.33 (PadCTS v1.3.15 · PadFont v1.3.13 parity): the detail dialog title of a tapped row —
   * {@code 다운로드 실패 상세 · HTTP 503} when the reason is classified, {@code 다운로드 취소
   * 상세} for a canceled row, otherwise the plain {@code 다운로드 실패 상세}. Never null.
   */
  public static String detailTitle(Record rec) {
    if (rec == null) return Lang.t("update_dl_detail_title_plain");
    if (isCanceled(rec)) return Lang.t("update_dl_detail_title_canceled");
    if (!isFailure(rec)) return Lang.t("update_dl_detail_title_plain");
    if (RESULT_SPACE.equals(rec.result)) {
      return Lang.f("update_dl_detail_title_fail", Lang.t("update_dl_reason_space"));
    }
    if (RESULT_SHA.equals(rec.result)) {
      String label =
          Lang.t(isShaMismatch(rec.detail) ? "update_dl_reason_sha" : "update_dl_reason_integrity");
      return Lang.f("update_dl_detail_title_fail", label);
    }
    int cls = UpdateHistory.failureClass(rec.detail);
    if (cls == UpdateHistory.FAIL_NONE) return Lang.t("update_dl_detail_title_plain");
    String label = UpdateHistory.reasonLabel(rec.detail);
    if (label.isEmpty()) return Lang.t("update_dl_detail_title_plain");
    return Lang.f("update_dl_detail_title_fail", label);
  }

  /**
   * v0.1.33 (PadCTS v1.3.15 parity): the concrete next step of one tapped download row (six
   * languages), or "" for null / successful records. Space and checksum failures get their own
   * sentence; offline / timeout / HTTP reuse the download-specific hints; any other failure
   * points at [다시 다운로드]; a canceled row says it can be downloaded again.
   */
  public static String nextAction(Record rec) {
    if (rec == null) return "";
    if (isCanceled(rec)) return Lang.t("update_dl_next_canceled");
    if (!isFailure(rec)) return "";
    if (RESULT_SPACE.equals(rec.result)) return Lang.t("update_dl_next_space");
    if (RESULT_SHA.equals(rec.result)) return Lang.t("update_dl_next_verify");
    int cls = UpdateHistory.failureClass(rec.detail);
    if (cls == UpdateHistory.FAIL_OFFLINE) return Lang.t("update_dl_next_offline");
    if (cls == UpdateHistory.FAIL_TIMEOUT) return Lang.t("update_dl_next_timeout");
    if (cls == UpdateHistory.FAIL_HTTP_403 || cls == UpdateHistory.FAIL_HTTP) {
      return Lang.t("update_dl_next_http");
    }
    return Lang.t("update_dl_next_failed");
  }

  /**
   * v0.1.33 (PadCTS v1.3.15 · SmoothOS v0.5.5 parity): the token-masked detail dialog body of
   * one tapped download row — time · elapsed ms, the result, the full masked reason (up to 200
   * chars from the stored detail), the classification, one short expected/actual SHA prefix line
   * for a checksum failure and the next step. "" for null or successful records.
   */
  public static String detailMessage(Record rec, String timeText) {
    if (rec == null || !detailOpenable(rec)) return "";
    String t = UpdateHistory.cleanLine(timeText);
    StringBuilder sb = new StringBuilder();
    sb.append(Lang.t("update_detail_time"))
        .append(" \u00b7 ")
        .append(t.isEmpty() ? Lang.t("update_detail_unknown_time") : t);
    String elapsed = elapsedText(rec.elapsedMs);
    if (!elapsed.isEmpty()) sb.append(" \u00b7 ").append(elapsed);
    sb.append('\n')
        .append(Lang.t("update_detail_result"))
        .append(" \u00b7 ")
        .append(Lang.t(isCanceled(rec) ? "update_hist_canceled" : "update_hist_fail"));
    String reason;
    if (isCanceled(rec)) {
      reason =
          rec.detail.isEmpty() || AppUpdater.isInterruptError(rec.detail)
              ? Lang.t("update_dl_cancel_reason")
              : cleanDetail(rec.detail);
    } else {
      reason = cleanDetail(rec.detail);
    }
    sb.append("\n\n")
        .append(Lang.t("update_detail_reason"))
        .append('\n')
        .append(reason.isEmpty() ? Lang.t("update_detail_no_reason") : reason);
    String cls = classificationLabel(rec);
    if (!cls.isEmpty()) {
      sb.append("\n\n").append(Lang.t("update_detail_class")).append(" \u00b7 ").append(cls);
    }
    String shaLine = shaSummaryLine(rec.shaExpected, rec.shaActual);
    if (!shaLine.isEmpty()) sb.append("\n\n").append(shaLine);
    String next = nextAction(rec);
    if (!next.isEmpty()) {
      sb.append("\n\n").append(Lang.t("update_next_title")).append('\n').append(next);
    }
    return sb.toString();
  }

  /**
   * v0.1.33: TalkBack description of a failed or canceled download row — the visible line plus
   * "tap to see the full error reason (and next step)". Other rows keep their plain line.
   */
  public static String detailA11y(Record rec, String timeText) {
    String line = line(rec, timeText);
    if (!detailOpenable(rec)) return line;
    String tail =
        nextAction(rec).isEmpty()
            ? Lang.t("update_detail_open_a11y")
            : Lang.t("update_detail_open_a11y_next");
    return line + ". " + tail;
  }

  /**
   * v0.1.33 (PadCTS v1.3.15 · SmoothOS v0.5.5 parity): true when the detail dialog may offer the
   * {@code [다시 다운로드]} shortcut — a checksum (sha) failure, a canceled download, or a failed
   * record where downloading the same release again can succeed (offline · timeout · HTTP 5xx ·
   * 408/429 · generic · TLS). A full volume (free space first), a 4xx refusal (403 / 404), a
   * blocked redirect or a bad release response returns false.
   */
  public static boolean retryable(Record rec) {
    if (rec == null) return false;
    if (isCanceled(rec)) return true;
    if (!isFailure(rec)) return false;
    if (RESULT_SHA.equals(rec.result)) return true;
    if (RESULT_SPACE.equals(rec.result)) return false;
    int cls = UpdateHistory.failureClass(rec.detail);
    if (cls == UpdateHistory.FAIL_REDIRECT || cls == UpdateHistory.FAIL_FORMAT) return false;
    if (cls == UpdateHistory.FAIL_HTTP_403) return false;
    if (cls == UpdateHistory.FAIL_HTTP) {
      int code = UpdateHistory.httpStatus(rec.detail);
      return code >= 500 || code == 408 || code == 429;
    }
    return true;
  }

  /**
   * v0.1.33: the diagnostics report lines for the download history — the heading line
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
      Object shaWantVal = m.get("shaWant");
      Object shaGotVal = m.get("shaGot");
      out.add(
          new Record(
              result,
              at,
              elapsed,
              fileVal instanceof String ? (String) fileVal : "",
              detailVal instanceof String ? (String) detailVal : "",
              shaWantVal instanceof String ? (String) shaWantVal : "",
              shaGotVal instanceof String ? (String) shaGotVal : ""));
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
    return append(raw, result, atMs, 0L, file, detail, "", "");
  }

  /** Puts one new download outcome with its elapsed ms in front of the stored records. */
  public static String append(
      String raw, String result, long atMs, long elapsedMs, String file, String detail) {
    return append(raw, result, atMs, elapsedMs, file, detail, "", "");
  }

  /**
   * v0.1.33: the same append with the expected / received SHA-256 of a checksum failure (hex
   * only, at most {@link #MAX_SHA_STORE_CHARS} kept, stored as {@code "shaWant"} / {@code
   * "shaGot"} only when non-empty).
   */
  public static String append(
      String raw,
      String result,
      long atMs,
      long elapsedMs,
      String file,
      String detail,
      String shaExpected,
      String shaActual) {
    List<Record> prev = parse(raw);
    List<Record> all = new ArrayList<>(MAX_RECORDS);
    String res = normalizeResult(result);
    if (!res.isEmpty() && atMs > 0L && atMs <= MAX_TIME_MS) {
      all.add(new Record(res, atMs, elapsedMs, file, detail, shaExpected, shaActual));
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
      if (!r.shaExpected.isEmpty()) {
        b.append(",\"shaWant\":").append(UpdateHistory.jsonString(r.shaExpected));
      }
      if (!r.shaActual.isEmpty()) {
        b.append(",\"shaGot\":").append(UpdateHistory.jsonString(r.shaActual));
      }
      b.append('}');
    }
    return b.append(']').toString();
  }
}
