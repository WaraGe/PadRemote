// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.39 — last three update-download outcomes (result · time · elapsed ms · file ·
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
 * PadRemote v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 · PayCal v0.5.9 cross-patch): the last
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
 * {@code 성공 · 12-29 21:40 · 275 ms · PadRemote-0.1.39.apk}, {@code 취소 · 12-29 21:40 · 124 ms}
 * or {@code 실패 · 12-29 21:40 · 1,003 ms · 저장 공간 부족}. The elapsed fragment is omitted when
 * the record has none.
 */
public final class DownloadHistory {
  private DownloadHistory() {}

  /** Records kept for the card and the diagnostics report (v0.1.39: 최근 10건 — was 3). */
  public static final int MAX_RECORDS = 10;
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
  /** Longest stored JSON text read back (v0.1.39: 10 worst-case records round-trip comfortably). */
  public static final int MAX_RAW_CHARS = 16384;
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
   * v0.1.39 (SmoothOS v0.5.5 parity): hex digits kept from one expected / received SHA-256 —
   * only the front of each digest is ever stored or shown in the detail dialog.
   */
  public static final int MAX_SHA_STORE_CHARS = 16;
  /** v0.1.39: hex digits of a SHA-256 shown before the ellipsis in the summary line. */
  public static final int SHA_PREFIX_CHARS = 8;
  /**
   * v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 다운로드 기록 접힘 시 기본으로
   * 보여 줄 최신 건수 — 6건 이상이면 최신 5건만 보여 주고 [자세히 보기]로 최대 10건을 펼친다.
   */
  public static final int COLLAPSED_VISIBLE_RECORDS = 5;
  /** v0.1.40: 다운로드 기록 접기를 시작하는 최소 건수(6건 이상이면 최신 5건만 접어 보여 준다). */
  public static final int MIN_COLLAPSE_RECORDS = 6;
  /**
   * v0.1.39: filter chip keys reused from the check-history chips (전체 / 성공 / 실패). v0.1.39
   * (PadCTS v1.3.20 · PadFont v1.3.17 parity): the chips grow into failure-class chips — 전체 ·
   * 성공 · HTTP 403 · 시간 초과 · 체크섬 불일치 · 체크섬 파일 손상 · 저장 공간 부족.
   * {@link #FILTER_SUCCESS} and {@link #FILTER_FAILURE} stay readable as legacy v0.1.39 values.
   */
  public static final String FILTER_ALL = UpdateHistory.FILTER_ALL;
  public static final String FILTER_SUCCESS = UpdateHistory.FILTER_SUCCESS;
  public static final String FILTER_FAILURE = UpdateHistory.FILTER_FAILURE;
  /** v0.1.39: download-history filter key — verified ({@code ok}) downloads only. */
  public static final String FILTER_OK = "ok";
  /** v0.1.39: download-history filter key — failures classified as HTTP 403. */
  public static final String FILTER_HTTP_403 = "http403";
  /** v0.1.39 (PadCTS v1.3.20 · PayCal v0.6.5 parity): download-history filter key — failures classified as HTTP 5xx (500–599). */
  public static final String FILTER_HTTP_5XX = "http5xx";
  /** v0.1.39: download-history filter key — failures classified as a timeout. */
  public static final String FILTER_TIMEOUT = "timeout";
  /** v0.1.39: download-history filter key — checksum / API digest mismatch (and integrity failures). */
  public static final String FILTER_CHECKSUM = "checksum";
  /** v0.1.39: download-history filter key — a damaged published checksum file ({@code sha-asset:*}). */
  public static final String FILTER_SHA_ASSET = "shaasset";
  /** v0.1.39: download-history filter key — storage-space failures. */
  public static final String FILTER_SPACE = "space";
  /**
   * v0.1.42 (PayCal · PadFont · PadGuard · PadCTS parity): download-history filter key — TLS /
   * certificate / handshake failures, split out of 그 밖의 실패.
   */
  public static final String FILTER_TLS = "tls";
  /** v0.1.42: download-history filter key — every remaining failure (offline · 4xx other than 403 · blocked · bad response). */
  public static final String FILTER_OTHER = "other";
  private static final String[] FILTER_KEYS = {
    FILTER_ALL, FILTER_OK, FILTER_HTTP_403, FILTER_HTTP_5XX, FILTER_TIMEOUT, FILTER_CHECKSUM,
    FILTER_SHA_ASSET, FILTER_SPACE, FILTER_TLS, FILTER_OTHER
  };
  public static final String[] FILTERS = FILTER_KEYS;
  /**
   * v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): the download failure-class chip
   * keys in chip order — 전체 · 성공 are the two base chips, every other key is a class chip whose
   * second tap clears back to 전체.
   * v0.1.42 (PayCal · PadFont · PadGuard · PadCTS parity): TLS joins the class chips — eight class
   * keys before 전체 · 성공 (ten filter keys total).
   */
  public static final String[] CLASS_FILTERS = {
    FILTER_HTTP_403, FILTER_HTTP_5XX, FILTER_TIMEOUT, FILTER_CHECKSUM, FILTER_SHA_ASSET,
    FILTER_SPACE, FILTER_TLS, FILTER_OTHER
  };
  /** v0.1.41: longest stored filter value accepted from prefs. */
  public static final int MAX_FILTER_CHARS = 16;

  /** One download outcome. */
  public static final class Record {
    public final String result;
    public final long atMs;
    /** v0.1.39: download duration in ms from the monotonic clock, 0 when not recorded. */
    public final long elapsedMs;
    public final String file;
    public final String detail;
    /** v0.1.39: hex-only front of the expected SHA-256 of a checksum failure, else "". */
    public final String shaExpected;
    /** v0.1.39: hex-only front of the received SHA-256 of a checksum failure, else "". */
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
     * v0.1.39 (SmoothOS v0.5.5 parity): a record that also carries the expected / received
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

  /** v0.1.39: true for a failed download record (space · sha · failed) — not ok or canceled. */
  public static boolean isFailure(Record rec) {
    if (rec == null) return false;
    return RESULT_SPACE.equals(rec.result)
        || RESULT_SHA.equals(rec.result)
        || RESULT_FAILED.equals(rec.result);
  }

  /** v0.1.39: true for a download the user stopped with [다운로드 취소]. */
  public static boolean isCanceled(Record rec) {
    return rec != null && RESULT_CANCELED.equals(rec.result);
  }

  /** v0.1.39: true when tapping this row opens the detail dialog (failed or canceled rows). */
  public static boolean detailOpenable(Record rec) {
    return isFailure(rec) || isCanceled(rec);
  }

  /**
   * v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 · PadFont v1.3.15 parity): a failed/canceled record
   * always opens its detail, and a successful record opens the success detail while its verified
   * APK is still waiting on disk. Without a waiting APK a success row stays a plain caption.
   */
  public static boolean detailOpenable(Record rec, boolean hasPendingApk) {
    if (rec == null) return false;
    if (isFailure(rec) || isCanceled(rec)) return true;
    return hasPendingApk && RESULT_OK.equals(rec.result);
  }

  /**
   * v0.1.39 (SmoothOS v0.5.5 parity): keeps only hex digits (lower-cased) of one expected or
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
   * v0.1.39: the short front summary of one SHA-256 — its first {@link #SHA_PREFIX_CHARS} hex
   * digits plus one ellipsis (the rest is masked) — or "" when there is no hex digit. Always at
   * most {@link #SHA_PREFIX_CHARS} + 1 characters.
   */
  public static String shaPrefix(String raw) {
    String hex = cleanSha(raw);
    if (hex.isEmpty()) return "";
    return hex.substring(0, Math.min(SHA_PREFIX_CHARS, hex.length())) + "\u2026";
  }

  /**
   * v0.1.39 (SmoothOS v0.5.5 parity): one summary line comparing the expected and the received
   * SHA-256 prefixes ({@code SHA 기대 a1b2c3d4… · 실제 9f8e7d6c…}, six languages), or "" when
   * either side is missing so no partial line is ever shown.
   */
  public static String shaSummaryLine(String expected, String actual) {
    String e = shaPrefix(expected);
    String a = shaPrefix(actual);
    if (e.isEmpty() || a.isEmpty()) return "";
    return Lang.f("update_dl_detail_sha", e, a);
  }

  /** v0.1.39: a plausible elapsed time — strictly positive and at most {@link #MAX_ELAPSED_MS}. */
  public static long cleanElapsed(long elapsedMs) {
    return elapsedMs > 0L && elapsedMs <= MAX_ELAPSED_MS ? elapsedMs : 0L;
  }

  /**
   * v0.1.39: localized elapsed-time fragment — {@code 275 ms} (group separators, six languages),
   * or "" when the record has no sane elapsed time (old records, damaged values).
   */
  public static String elapsedText(long elapsedMs) {
    long ms = cleanElapsed(elapsedMs);
    if (ms <= 0L) return "";
    return Lang.f("update_hist_elapsed", String.format(Locale.ROOT, "%,d", ms));
  }

  /**
   * v0.1.39: the stored result code for one finished download — success → {@link #RESULT_OK},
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
    // v0.1.39: a structural APK verification failure (update_apk_corrupt) is an integrity
    // failure too — record it as sha so the detail dialog offers the verify next step.
    if ("update_sha_failed".equals(reasonKey) || "update_apk_corrupt".equals(reasonKey)) {
      return RESULT_SHA;
    }
    if (AppUpdater.isSpaceFailure(detail)) return RESULT_SPACE;
    return RESULT_FAILED;
  }

  /** v0.1.39: a safe single-line file name — cleaned, token-masked, clipped to 80 chars. */
  public static String cleanFile(String raw) {
    if (raw == null) return "";
    return clip(UpdateHistory.sanitizeError(raw), MAX_FILE_CHARS);
  }

  /** v0.1.39: a safe single-line reason — cleaned, token-masked, clipped to 200 chars. */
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
   * v0.1.39: one localized download-record line — {@code 성공 · 12-29 21:40 · 275 ms ·
   * PadRemote-0.1.39.apk}, {@code 취소 · 12-29 21:40 · 124 ms} or {@code 실패 · 12-29 21:40 ·
   * 1,003 ms · 저장 공간 부족}. The elapsed fragment sits right after the time when the record
   * carries one. Never null; "" for null or an unusable record/time.
   */
  public static String line(Record rec, String timeText) {
    if (rec == null) return "";
    String time = UpdateHistory.cleanLine(timeText);
    // v0.1.39 (PadGuard v0.3.8 · PadCTS v1.3.17 parity): a record with no readable time never
    // becomes a line that starts with " · 275 ms" — there is nothing to anchor it, so hide it.
    if (time.trim().isEmpty()) return "";
    String elapsed = elapsedText(rec.elapsedMs);
    String timePart = elapsed.isEmpty() ? time : time + " \u00b7 " + elapsed;
    return UpdateHistory.lastDownloadLine(rec.result, rec.file, rec.detail, timePart);
  }

  /**
   * v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 · SmoothOS v0.5.7 parity): the waiting update file
   * summary block — {@code 받아 둔 업데이트 파일 · PadRemote-0.1.39.apk · 1.01 MB · SHA-256
   * 3cc2ed182c86…}. The decimal size (KB/MB/GB/TB) and the first-12-hex digest are omitted when
   * unknown; "" when the file name is empty.
   */
  public static String pendingSummary(String name, long sizeBytes, String sha256) {
    String file = cleanFile(name);
    if (file.isEmpty()) return "";
    StringBuilder sb = new StringBuilder(Lang.t("update_dl_pending_file"));
    sb.append(" \u00b7 ").append(file);
    if (sizeBytes > 0L) {
      String size = AppUpdater.formatBytes(sizeBytes);
      if (!size.isEmpty()) sb.append(" \u00b7 ").append(size);
    }
    String sha =
        AppUpdater.isSha256Hex(sha256)
            ? AppUpdater.shortSha(sha256.trim().toLowerCase(Locale.ROOT))
            : "";
    if (!sha.isEmpty()) sb.append(" \u00b7 SHA-256 ").append(sha);
    return sb.toString();
  }

  /**
   * v0.1.39 (PadCTS v1.3.18 · PadFont v1.3.16 · SmoothOS v0.5.8 parity): the confirmation body of
   * [\ud30c\uc77c \uc9c0\uc6b0\uae30] — the waiting file's name, decimal size and SHA-256 first 12 hex
   * ({@link #pendingSummary}) followed by the warning that deleting it removes the install action
   * and needs a re-download. "" when the file name is empty so no hollow confirm is shown.
   */
  public static String deleteConfirmBody(String name, long sizeBytes, String sha256) {
    String summary = pendingSummary(name, sizeBytes, sha256);
    if (summary.isEmpty()) return "";
    return Lang.f("update_dl_delete_body", summary);
  }

  /**
   * v0.1.39 (PayCal v0.6.3 · PadCTS v1.3.19 parity): {@code 대기 APK 서명 키 · baebebd3…66fdff · 일치}
   * — the waiting APK's signing-key fingerprint (8…6 hex shape only, anything else is refused)
   * and whether it matches the installed app, shown in the success detail before installing.
   * "" when the fingerprint is not the 8…6 hex shape.
   */
  public static String signerLine(String fingerprint, int signerState) {
    if (fingerprint == null) return "";
    String fp = fingerprint.trim().toLowerCase(Locale.ROOT);
    if (fp.length() != 15 || fp.charAt(8) != '\u2026') return "";
    for (int i = 0; i < fp.length(); i++) {
      if (i == 8) continue;
      char c = fp.charAt(i);
      if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return "";
    }
    return Lang.f(
        "update_dl_signer_line", fp, Lang.t(AppUpdater.signerSummaryKey(signerState)));
  }

  /**
   * v0.1.40 감사 (PayCal v0.6.7 패리티): number of valid download records (known result code
   * only, bounded by MAX_RECORDS) — filter · failureCount처럼 모르는 결과 코드
   * (normalizeResult가 빈 문자열)는 건너뛴다.
   */
  public static int validCount(List<Record> records) {
    int n = 0;
    if (records != null) {
      for (Record r : records) {
        if (r == null) continue;
        if (normalizeResult(r.result).isEmpty()) continue;
        if (++n >= MAX_RECORDS) break;
      }
    }
    return n;
  }

  /**
   * v0.1.39 (PadCTS v1.3.18 · PayCal v0.6.3 parity): the per-outcome counts of the stored
   * download records — {@code 성공 1 · 취소 1 · 실패 1} plus each failure reason with its count in
   * first-seen order ({@code · SHA-256 불일치 ×1, 저장 공간 부족 ×1}). Success is {@code ok};
   * canceled is {@code canceled}; every other result (space · sha · failed) counts as a failure.
   * Reason labels are short, localized and token-masked (the same classification the detail dialog
   * uses). Empty or all-null lists return "".
   */
  public static String countsLine(List<Record> records) {
    if (records == null) return "";
    int total = 0;
    int ok = 0;
    int canceled = 0;
    int failed = 0;
    Map<String, Integer> reasons = new java.util.LinkedHashMap<>();
    for (Record r : records) {
      if (r == null) continue;
      // v0.1.40 감사: 모르는 결과 코드는 filter · failureCount처럼 건너뛴다(통계·저장 건수 정합).
      String res = normalizeResult(r.result);
      if (res.isEmpty()) continue;
      if (total >= MAX_RECORDS) break;
      total++;
      if (RESULT_OK.equals(res)) {
        ok++;
      } else if (RESULT_CANCELED.equals(res)) {
        canceled++;
      } else {
        failed++;
        String why = failureReasonLabel(r);
        if (!why.isEmpty()) {
          Integer prev = reasons.get(why);
          reasons.put(why, prev == null ? 1 : prev + 1);
        }
      }
    }
    if (total == 0) return "";
    StringBuilder sb = new StringBuilder(Lang.f("update_dl_counts", ok, canceled, failed));
    if (!reasons.isEmpty()) {
      sb.append(" \u00b7 ");
      boolean first = true;
      for (Map.Entry<String, Integer> e : reasons.entrySet()) {
        if (!first) sb.append(", ");
        first = false;
        sb.append(e.getKey()).append(" \u00d7").append(e.getValue());
      }
    }
    return sb.toString();
  }

  /** v0.1.39: longest reason label kept in the counts line (PadGuard v0.3.11 audit parity). */
  public static final int MAX_REASON_LABEL_CHARS = 40;

  /**
   * v0.1.43 (PadGuard v0.3.16 패리티 — [기록 요약] 줄 나눔 최적화): the compact download counts line
   * for the [기록 요약] dialog — {@code 성공 1 · 취소 1 · 실패 8} without the per-reason breakdown.
   * The failure-class line right under it already names every class, so repeating long reason
   * labels (checksum file damaged · 65-char hash …) only pushed the ten-record summary to 26
   * lines. The card and the share text keep {@link #countsLine(List)}. "" for no valid record.
   */
  public static String summaryCountsLine(List<Record> records) {
    if (records == null) return "";
    int total = 0;
    int ok = 0;
    int canceled = 0;
    int failed = 0;
    for (Record r : records) {
      if (r == null) continue;
      String res = normalizeResult(r.result);
      if (res.isEmpty()) continue;
      if (total >= MAX_RECORDS) break;
      total++;
      if (RESULT_OK.equals(res)) {
        ok++;
      } else if (RESULT_CANCELED.equals(res)) {
        canceled++;
      } else {
        failed++;
      }
    }
    if (total == 0) return "";
    return Lang.f("update_dl_counts", ok, canceled, failed);
  }

  /** v0.1.39: localized short reason label of one failed record (never empty, at most 40 chars). */
  private static String failureReasonLabel(Record rec) {
    if (rec == null) return "";
    if (!shaAssetCause(rec.detail).isEmpty()) return Lang.t("update_dl_reason_sha_asset");
    String label = classificationLabel(rec);
    if (label.isEmpty()) label = Lang.t("update_error_unknown");
    return clip(UpdateHistory.cleanLine(label), MAX_REASON_LABEL_CHARS);
  }

  /**
   * v0.1.39 (PadGuard v0.3.12 · PayCal v0.6.5 parity): failure-class counts for the [진단 공유]
   * header second line — {@code HTTP 403 1 · HTTP 5xx 0 · 시간 초과 1 · 체크섬 불일치 0 ·
   * 체크섬 파일 손상 0 · 저장 공간 부족 0 · 그 밖의 실패 0} in chip order with the same
   * localized names. "" when there is no valid record; the no-failure sentence when no record
   * failed. Counts only the newest {@link #MAX_RECORDS} (10) records, the same window as the
   * filter chips.
   */
  public static String categoryCountsLine(List<Record> records) {
    if (validCount(records) == 0) return "";
    int failures = 0;
    int seen = 0;
    if (records != null) {
      for (Record r : records) {
        if (r == null) continue;
        if (seen >= MAX_RECORDS) break;
        seen++;
        String res = normalizeResult(r.result);
        if (res.isEmpty() || RESULT_OK.equals(res) || RESULT_CANCELED.equals(res)) continue;
        failures++;
      }
    }
    if (failures == 0) return Lang.t("update_dl_no_failures");
    StringBuilder sb = new StringBuilder();
    for (int i = 2; i < FILTER_KEYS.length; i++) {
      String k = FILTER_KEYS[i];
      if (sb.length() > 0) sb.append(" \u00b7 ");
      sb.append(filterLabel(k)).append(' ').append(countFilter(records, k));
    }
    return sb.toString();
  }

  /**
   * v0.1.39 (PadCTS v1.3.18 · SmoothOS v0.5.8 parity): the newest failed record (first failure in
   * newest-first order, at most {@link #MAX_RECORDS} inspected), or null when every record
   * succeeded / was canceled or the list is empty.
   */
  public static Record newestFailure(List<Record> records) {
    if (records == null) return null;
    int n = 0;
    for (Record r : records) {
      if (r == null) continue;
      // v0.1.40 감사: 모르는 결과 코드는 10건 창에 세지 않고 건너뛴다(filter · failureCount와 같은 창).
      if (normalizeResult(r.result).isEmpty()) continue;
      if (n >= MAX_RECORDS) break;
      n++;
      if (isFailure(r)) return r;
    }
    return null;
  }

  /** v0.1.39: the short label of the newest failure in the stored download records, or "". */
  public static String newestFailureLabel(List<Record> records) {
    Record fail = newestFailure(records);
    if (fail == null) return "";
    return failureReasonLabel(fail);
  }

  // ---------------------------------------------------------------- v0.1.39 sha asset cause

  /**
   * v0.1.39 (SmoothOS v0.5.7 parity): the cause code of a damaged .sha256 asset token
   * ({@code sha-asset:len65} -> {@code len65}) — len65, name, two, empty or format (an unknown /
   * missing cause reads as format). "" for any other failure text.
   */
  public static String shaAssetCause(String rawError) {
    String clean = UpdateHistory.sanitizeError(rawError);
    if (!clean.startsWith(AppUpdater.SHA_ASSET)) return "";
    String rest = clean.substring(AppUpdater.SHA_ASSET.length());
    if (rest.startsWith(":")) rest = rest.substring(1);
    if (rest.equals(AppUpdater.ASSET_LEN65)
        || rest.equals(AppUpdater.ASSET_NAME)
        || rest.equals(AppUpdater.ASSET_TWO)
        || rest.equals(AppUpdater.ASSET_EMPTY)) {
      return rest;
    }
    return AppUpdater.ASSET_FORMAT;
  }

  /**
   * v0.1.39 (SmoothOS v0.5.7 parity): the cause line of a damaged .sha256 asset failure —
   * {@code 체크섬 파일 손상 · 원인: 65자 해시} (six languages, {@code update_dl_detail_sha_asset})
   * with the localized cause word; "" for any other failure text.
   */
  public static String shaAssetSummaryLine(String rawError) {
    String cause = shaAssetCause(rawError);
    if (cause.isEmpty()) return "";
    return Lang.f("update_dl_detail_sha_asset", Lang.t("update_dl_sha_asset_" + cause));
  }

  // ---------------------------------------------------------------- v0.1.39 failed-row detail dialog

  /** v0.1.39: true when the raw text names a SHA-256 mismatch (not a structural APK problem). */
  private static boolean isShaMismatch(String detail) {
    String d = detail == null ? "" : detail.toLowerCase(Locale.ROOT);
    return d.contains("sha-256 mismatch") || d.contains("sha256 mismatch") || d.contains("sha mismatch");
  }

  /**
   * v0.1.39 (SmoothOS v0.5.6 parity): true when the failure is the two published checksum sources
   * disagreeing — the GitHub API asset digest and the release's .sha256 asset hold different
   * values (detail {@code digest-disagree}), or an older v0.1.33 record whose detail still says
   * {@code sources disagree}. That is a different problem from a downloaded file failing its
   * checksum ({@link #isShaMismatch(String)}), so it gets its own label and its own line naming
   * which published value is which.
   */
  public static boolean digestDisagree(String detail) {
    String d = detail == null ? "" : detail.toLowerCase(Locale.ROOT);
    return d.contains("digest-disagree")
        || d.contains("digest_disagree")
        || d.contains("digest disagree")
        || d.contains("sources disagree");
  }

  /**
   * v0.1.39: short label of a {@code sha} result — mismatch · digest disagree · integrity.
   * v0.1.39 (SmoothOS v0.5.7 parity): a damaged .sha256 asset itself has its own label
   * ({@code 체크섬 파일 손상}), separate from a checksum mismatch and an API digest disagreement.
   */
  private static String shaResultLabel(Record rec) {
    if (!shaAssetCause(rec.detail).isEmpty()) return Lang.t("update_dl_reason_sha_asset");
    if (isShaMismatch(rec.detail)) return Lang.t("update_dl_reason_sha");
    if (digestDisagree(rec.detail)) return Lang.t("update_dl_reason_digest");
    return Lang.t("update_dl_reason_integrity");
  }

  /**
   * v0.1.39 (SmoothOS v0.5.6 parity): the separate summary line of a digest-disagree failure —
   * {@code API 다이제스트 a1b2c3d4… · 체크섬 9f8e7d6c…} (six languages, {@code update_dl_detail_sha_api}):
   * both are published values, not an expected and a downloaded file. Same masking and length
   * rules as {@link #shaSummaryLine(String, String)}; "" when either side is missing.
   */
  public static String shaApiSummaryLine(String apiDigest, String checksumAsset) {
    String e = shaPrefix(apiDigest);
    String a = shaPrefix(checksumAsset);
    if (e.isEmpty() || a.isEmpty()) return "";
    return Lang.f("update_dl_detail_sha_api", e, a);
  }

  /**
   * v0.1.39: short localized classification of a failed or canceled download — space · SHA
   * mismatch · APK integrity · the {@link UpdateHistory#failureClass(String)} label (HTTP 503 ·
   * offline · timed out …) or the cleaned reason itself; "" when nothing is known.
   */
  public static String classificationLabel(Record rec) {
    if (rec == null) return "";
    if (isCanceled(rec)) return Lang.t("update_hist_canceled");
    if (!isFailure(rec)) return "";
    if (RESULT_SPACE.equals(rec.result)) return Lang.t("update_dl_reason_space");
    if (RESULT_SHA.equals(rec.result)) {
      return shaResultLabel(rec);
    }
    int cls = UpdateHistory.failureClass(rec.detail);
    if (cls == UpdateHistory.FAIL_NONE) return cleanDetail(rec.detail);
    return UpdateHistory.reasonLabel(rec.detail);
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 · PadFont v1.3.13 parity): the detail dialog title of a tapped row —
   * {@code 다운로드 실패 상세 · HTTP 503} when the reason is classified, {@code 다운로드 취소
   * 상세} for a canceled row, otherwise the plain {@code 다운로드 실패 상세}. Never null.
   */
  public static String detailTitle(Record rec) {
    if (rec == null) return Lang.t("update_dl_detail_title_plain");
    // v0.1.39 (PayCal v0.6.1 parity): a successful record with a waiting APK has its own detail.
    if (RESULT_OK.equals(rec.result)) return Lang.t("update_dl_detail_title_ok");
    if (isCanceled(rec)) return Lang.t("update_dl_detail_title_canceled");
    if (!isFailure(rec)) return Lang.t("update_dl_detail_title_plain");
    if (RESULT_SPACE.equals(rec.result)) {
      return Lang.f("update_dl_detail_title_fail", Lang.t("update_dl_reason_space"));
    }
    if (RESULT_SHA.equals(rec.result)) {
      return Lang.f("update_dl_detail_title_fail", shaResultLabel(rec));
    }
    // v0.1.39 (SmoothOS v0.6.1 parity): an HTTP 5xx detail names its class (HTTP 5xx) instead of
    // one status code.
    if (UpdateHistory.isHttp5xx(rec.detail)) {
      return Lang.f("update_dl_detail_title_fail", Lang.t("update_dl_class_http_5xx"));
    }
    int cls = UpdateHistory.failureClass(rec.detail);
    if (cls == UpdateHistory.FAIL_NONE) return Lang.t("update_dl_detail_title_plain");
    String label = UpdateHistory.reasonLabel(rec.detail);
    if (label.isEmpty()) return Lang.t("update_dl_detail_title_plain");
    return Lang.f("update_dl_detail_title_fail", label);
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 parity): the concrete next step of one tapped download row (six
   * languages), or "" for null / successful records. Space and checksum failures get their own
   * sentence; offline / timeout / HTTP reuse the download-specific hints; any other failure
   * points at [다시 다운로드]; a canceled row says it can be downloaded again.
   */
  public static String nextAction(Record rec) {
    if (rec == null) return "";
    if (isCanceled(rec)) return Lang.t("update_dl_next_canceled");
    if (!isFailure(rec)) return "";
    if (RESULT_SPACE.equals(rec.result)) return Lang.t("update_dl_next_space");
    if (RESULT_SHA.equals(rec.result)) {
      if (!shaAssetCause(rec.detail).isEmpty()) return Lang.t("update_dl_next_sha_asset");
      return Lang.t("update_dl_next_verify");
    }
    int cls = UpdateHistory.failureClass(rec.detail);
    if (cls == UpdateHistory.FAIL_OFFLINE) return Lang.t("update_dl_next_offline");
    if (cls == UpdateHistory.FAIL_TIMEOUT) return Lang.t("update_dl_next_timeout");
    // v0.1.39 (SmoothOS v0.6.1 parity): HTTP 5xx and TLS failures get their own sentences.
    if (cls == UpdateHistory.FAIL_TLS) return Lang.t("update_dl_next_tls");
    if (UpdateHistory.isHttp5xx(rec.detail)) return Lang.t("update_dl_next_5xx");
    if (cls == UpdateHistory.FAIL_HTTP_403 || cls == UpdateHistory.FAIL_HTTP) {
      return Lang.t("update_dl_next_http");
    }
    return Lang.t("update_dl_next_failed");
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 · SmoothOS v0.5.5 parity): the token-masked detail dialog body of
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
    // v0.1.39 (SmoothOS v0.5.6 parity): a digest-disagree failure names the API digest and the
    // .sha256 checksum instead of reusing the expected/actual downloaded-file label.
    String shaLine =
        digestDisagree(rec.detail)
            ? shaApiSummaryLine(rec.shaExpected, rec.shaActual)
            : shaSummaryLine(rec.shaExpected, rec.shaActual);
    if (!shaLine.isEmpty()) sb.append("\n\n").append(shaLine);
    // v0.1.39 (SmoothOS v0.5.7 parity): a damaged .sha256 asset adds its own cause line between
    // the reason / SHA line and the next step.
    String assetLine = shaAssetSummaryLine(rec.detail);
    if (!assetLine.isEmpty()) sb.append("\n\n").append(assetLine);
    String next = nextAction(rec);
    if (!next.isEmpty()) {
      sb.append("\n\n").append(Lang.t("update_next_title")).append('\n').append(next);
    }
    return sb.toString();
  }

  /**
   * v0.1.39: TalkBack description of a failed or canceled download row — the visible line plus
   * "tap to see the full error reason (and next step)". Other rows keep their plain line.
   */
  public static String detailA11y(Record rec, String timeText) {
    String line = line(rec, timeText);
    // v0.1.39 audit: with no readable time there is no line to describe — never emit an orphan
    // ". 탭하여 …" hint.
    if (line.isEmpty()) return "";
    if (!detailOpenable(rec)) return line;
    String tail =
        nextAction(rec).isEmpty()
            ? Lang.t("update_detail_open_a11y")
            : Lang.t("update_detail_open_a11y_next");
    return line + ". " + tail;
  }

  /**
   * v0.1.39 (PadCTS v1.3.16 · SmoothOS v0.5.4 parity): TalkBack description of a failed or
   * canceled download row that can be tapped — the {@link #detailA11y(Record, String)} hint plus
   * the long-press copy hint ({@code update_dl_longpress_a11y}). A row that cannot be opened
   * keeps its plain line.
   */
  public static String detailRowA11y(Record rec, String timeText) {
    String base = detailA11y(rec, timeText);
    if (base.isEmpty() || !detailOpenable(rec)) return base;
    return base + ". " + Lang.t("update_dl_longpress_a11y");
  }

  /**
   * v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 parity): TalkBack description of a download row that
   * can be opened — a failed/canceled row keeps its tap-to-open-reason hint, a successful row
   * with a waiting APK says it opens the waiting file details, and both add the long-press copy
   * hint. Rows that cannot be opened keep their plain line ("" when the line is empty).
   */
  public static String rowA11y(Record rec, String timeText, boolean hasPendingApk) {
    if (rec == null) return "";
    String line = line(rec, timeText);
    if (line.isEmpty()) return "";
    if (!detailOpenable(rec, hasPendingApk)) return line;
    String base =
        (isFailure(rec) || isCanceled(rec))
            ? detailA11y(rec, timeText)
            : line + ". " + Lang.t("update_dl_open_pending_a11y");
    if (base.isEmpty()) return "";
    return base + ". " + Lang.t("update_dl_longpress_a11y");
  }

  /**
   * v0.1.39: detail body of a successful download record (time · elapsed, result, file,
   * verified note). The waiting APK summary is appended by the 5-argument overload.
   */
  private static String successDetailMessage(Record rec, String timeText) {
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
        .append(Lang.t("update_hist_ok"));
    if (!rec.file.isEmpty()) {
      sb.append('\n')
          .append(Lang.t("update_dl_detail_file_label"))
          .append(" \u00b7 ")
          .append(rec.file);
    }
    sb.append("\n\n").append(Lang.t("update_dl_detail_ok_body"));
    return sb.toString();
  }

  /**
   * v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 parity): the detail body with the waiting APK
   * summary (name · decimal size · SHA-256 first 12 hex) appended as its own block. Works for a
   * failed/canceled record and for a successful record (while its verified file is still
   * waiting); the 2-argument {@link #detailMessage(Record, String)} stays failure/cancel-only.
   */
  public static String detailMessage(
      Record rec, String timeText, String pendingName, long pendingSizeBytes, String pendingSha256) {
    if (rec == null) return "";
    String base = detailMessage(rec, timeText);
    if (base.isEmpty()) {
      if (!RESULT_OK.equals(rec.result)) return "";
      base = successDetailMessage(rec, timeText);
    }
    String pending = pendingSummary(pendingName, pendingSizeBytes, pendingSha256);
    if (pending.isEmpty()) return base;
    return base + "\n\n" + pending;
  }

  /**
   * v0.1.39 (PayCal v0.6.3 · PadCTS v1.3.19 parity): the same detail body with the waiting APK
   * signing-key line ({@link #signerLine}) right under the waiting-file summary, so the success
   * detail shows which key signed the file before installing. A missing / malformed fingerprint
   * leaves the 5-argument body unchanged.
   */
  public static String detailMessage(
      Record rec,
      String timeText,
      String pendingName,
      long pendingSizeBytes,
      String pendingSha256,
      String pendingFingerprint,
      int signerState) {
    String base = detailMessage(rec, timeText, pendingName, pendingSizeBytes, pendingSha256);
    if (base.isEmpty()) return "";
    String pending = pendingSummary(pendingName, pendingSizeBytes, pendingSha256);
    if (pending.isEmpty()) return base;
    String signer = signerLine(pendingFingerprint, signerState);
    return signer.isEmpty() ? base : base + "\n" + signer;
  }

  /**
   * v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): the success / waiting-file detail body
   * with the waiting APK's archive metadata line right under the signing-key line —
   * {@code 대기 APK 정보 · versionCode 51 · minSdk 28} ({@code update_dl_meta_line}). Unknown
   * (0) fields are omitted; when neither is known the 7-argument body is returned unchanged.
   */
  public static String detailMessage(
      Record rec,
      String timeText,
      String pendingName,
      long pendingSizeBytes,
      String pendingSha256,
      String pendingFingerprint,
      int signerState,
      long pendingVersionCode,
      int pendingMinSdk) {
    String base =
        detailMessage(
            rec, timeText, pendingName, pendingSizeBytes, pendingSha256, pendingFingerprint,
            signerState);
    return withPendingMetaLine(
        base, pendingName, pendingSizeBytes, pendingSha256, pendingVersionCode, pendingMinSdk);
  }

  /**
   * v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): appends the waiting APK's archive
   * metadata line ({@code 대기 APK 정보 · versionCode 51 · minSdk 28}) under an existing detail
   * body when a waiting file and a known versionCode / minSdk are present. A body without a
   * waiting-file summary, or with unknown (0) meta, is returned unchanged.
   */
  public static String withPendingMetaLine(
      String body,
      String pendingName,
      long pendingSizeBytes,
      String pendingSha256,
      long pendingVersionCode,
      int pendingMinSdk) {
    if (body == null || body.isEmpty()) return "";
    String pending = pendingSummary(pendingName, pendingSizeBytes, pendingSha256);
    if (pending.isEmpty()) return body;
    String meta = UpdateHistory.pendingMetaLine(pendingVersionCode, pendingMinSdk);
    if (meta.isEmpty()) return body;
    return body + "\n" + Lang.f("update_dl_meta_line", meta);
  }

  /**
   * v0.1.39 (PadCTS v1.3.16 parity): one line of recent download statistics over the stored
   * records (at most {@link #MAX_RECORDS}): {@code 최근 3건 중 성공 1건 (33%) · 평균 189 ms} (six
   * languages, {@code update_dl_stats}). A success is the {@code ok} result; canceled and failed
   * outcomes count in the total but not as successes. The average covers only records with a sane
   * elapsed time and is omitted when none has one ({@code update_dl_stats_rate}). An empty or
   * all-null list returns "".
   */
  public static String statsLine(List<Record> records) {
    if (records == null) return "";
    int total = 0;
    int ok = 0;
    int timed = 0;
    long sum = 0L;
    for (Record r : records) {
      if (r == null) continue;
      // v0.1.40 감사: 모르는 결과 코드는 filter · failureCount처럼 건너뛴다.
      String res = normalizeResult(r.result);
      if (res.isEmpty()) continue;
      if (total >= MAX_RECORDS) break;
      total++;
      if (RESULT_OK.equals(res)) ok++;
      long e = cleanElapsed(r.elapsedMs);
      if (e > 0L) {
        sum += e;
        timed++;
      }
    }
    if (total == 0) return "";
    int pct = (int) Math.round(ok * 100.0 / total);
    if (pct < 0) pct = 0;
    if (pct > 100) pct = 100;
    if (timed == 0) return Lang.f("update_dl_stats_rate", total, ok, pct);
    long avg = Math.round((double) sum / timed);
    if (avg < 0L) avg = 0L;
    return Lang.f("update_dl_stats", total, ok, pct, String.format(Locale.ROOT, "%,d", avg));
  }

  // ---------------------------------------------------------------- v0.1.39 filter · collapse · share

  /**
   * v0.1.39: the stored filter value — one of the seven precise keys; the legacy v0.1.39
   * "success" reads as 성공 and "failure" stays a legacy failure filter (retired to 전체 by
   * {@link #effectiveFilter}). Null, blank or unknown values read as 전체.
   */
  public static String normalizeFilter(String filter) {
    if (filter == null) return FILTER_ALL;
    String v = filter.trim();
    // v0.1.43 audit (PadCTS v1.3.26 · PadFont v1.3.21 parity): reject an over-long value before
    // comparing it against the filter keys instead of scanning a huge trimmed string on every render.
    if (v.isEmpty() || v.length() > MAX_FILTER_CHARS) return FILTER_ALL;
    if (FILTER_SUCCESS.equals(v)) return FILTER_OK;
    if (FILTER_FAILURE.equals(v)) return FILTER_FAILURE;
    for (String k : FILTER_KEYS) if (k.equals(v)) return k;
    return FILTER_ALL;
  }

  /** v0.1.41 (SmoothOS v0.6.3 parity): true only for one of the seven download failure-class chip keys. */
  public static boolean isClassFilter(String filter) {
    if (filter == null) return false;
    String v = filter.trim();
    for (String k : CLASS_FILTERS) if (k.equals(v)) return true;
    return false;
  }

  /**
   * v0.1.41 (SmoothOS v0.6.3 parity): the download filter chip to select after a tap — tapping
   * the already-selected failure-class chip clears it back to 전체, any other tap selects the
   * tapped chip as it is (전체 · 성공 keep their own plain selection).
   */
  public static String toggleSelection(String current, String tapped) {
    String cur = normalizeFilter(current);
    String t = normalizeFilter(tapped);
    if (isClassFilter(t) && t.equals(cur)) return FILTER_ALL;
    return t;
  }

  /** v0.1.41: true when the stored value itself is one exact valid filter key within the length cap. */
  public static boolean isValidFilter(String raw) {
    if (raw == null || raw.isEmpty() || raw.length() > MAX_FILTER_CHARS) return false;
    for (String k : FILTER_KEYS) if (k.equals(raw)) return true;
    return false;
  }

  /** v0.1.41: a stored download filter as it is when valid, else "" (never trims — migration does). */
  public static String sanitizeStoredFilter(String raw) {
    return isValidFilter(raw) ? raw : "";
  }

  /**
   * v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): start-up hygiene decision for one stored
   * download filter from SharedPreferences — the exact valid key stays, a padded value whose
   * trimmed text is a valid key ({@code " http5xx "}) is migrated to the trimmed key once, and
   * anything else (non-String, legacy success/failure, unknown, over-long) returns "" so the
   * caller removes the pref instead of keeping garbage.
   */
  public static String migrateStoredFilter(Object raw) {
    if (!(raw instanceof String)) return "";
    String text = (String) raw;
    if (isValidFilter(text)) return text;
    String trimmed = text.trim();
    return isValidFilter(trimmed) ? trimmed : "";
  }

  /**
   * v0.1.41 (PadGuard v0.3.14 pattern): true when a recreated screen may re-show the [되돌리기]
   * confirmation for the remembered stash — the stash still holds records, its count is positive,
   * and no new record has filled the history in between (the same conditions undoClear* enforce).
   */
  public static boolean canUndo(String stashRaw, int count, String storedRaw) {
    if (stashRaw == null || stashRaw.isEmpty() || count <= 0) return false;
    // v0.1.43 audit (PadGuard v0.3.16 · SmoothOS v0.6.4 parity): a stored value that parses to
    // no valid record ("[]", "[{}]" or damaged JSON) does not block the undo — only a real new
    // record does.
    return parse(storedRaw).isEmpty();
  }

  /**
   * v0.1.39: localized filter chip label (전체 · 성공 · HTTP 403 · HTTP 5xx · 시간 초과 · 체크섬 불일치 ·
   * 체크섬 파일 손상 · 저장 공간 부족 · 그 밖의 실패).
   */
  public static String filterLabel(String filter) {
    String f = normalizeFilter(filter);
    if (FILTER_OK.equals(f)) return Lang.t("update_hist_ok");
    if (FILTER_FAILURE.equals(f)) return Lang.t("update_hist_fail");
    if (FILTER_HTTP_403.equals(f)) return Lang.t("update_dl_class_http_403");
    if (FILTER_HTTP_5XX.equals(f)) return Lang.t("update_dl_class_http_5xx");
    if (FILTER_TIMEOUT.equals(f)) return Lang.t("update_dl_class_timeout");
    if (FILTER_CHECKSUM.equals(f)) return Lang.t("update_dl_class_checksum");
    if (FILTER_SHA_ASSET.equals(f)) return Lang.t("update_dl_class_sha_asset");
    if (FILTER_SPACE.equals(f)) return Lang.t("update_dl_class_space");
    if (FILTER_TLS.equals(f)) return Lang.t("update_dl_class_tls");
    if (FILTER_OTHER.equals(f)) return Lang.t("update_dl_class_other");
    return Lang.t("update_filter_all");
  }

  /** v0.1.39: true for a verified download record (the ok result). */
  public static boolean isSuccess(Record rec) {
    return rec != null && RESULT_OK.equals(rec.result);
  }

  /** v0.1.39: record count for one download filter — 전체 = all valid, 성공 = ok, 실패 = everything else (canceled included). */
  public static int countFor(String filter, List<Record> source) {
    return countFilter(source, filter);
  }

  /** v0.1.39: download filter chip label with its count — 전체 3 · 성공 1 · HTTP 403 1 (six languages). */
  public static String filterChipLabel(String filter, List<Record> source) {
    String f = normalizeFilter(filter);
    int n = countFor(f, source);
    if (FILTER_OK.equals(f)) return Lang.f("update_filter_ok_count", n);
    if (FILTER_FAILURE.equals(f)) return Lang.f("update_filter_fail_count", n);
    if (FILTER_ALL.equals(f)) return Lang.f("update_filter_all_count", n);
    return filterLabel(f) + " " + n;
  }

  /**
   * v0.1.39 (PadCTS v1.3.20 · PadFont v1.3.17 parity): the failure class of one failed record —
   * {@link #FILTER_HTTP_403} · {@link #FILTER_HTTP_5XX} · {@link #FILTER_TIMEOUT} ·
   * {@link #FILTER_CHECKSUM} · {@link #FILTER_SHA_ASSET} · {@link #FILTER_SPACE} ·
   * {@link #FILTER_OTHER}, or "" for a success or a cancel. v0.1.39 (PadCTS v1.3.20 ·
   * PayCal v0.6.5 · PadFont v1.3.18 parity): HTTP 5xx and the catch-all 그 밖의 실패 were added
   * so EVERY failure lands in exactly one class (offline · TLS · HTTP 4xx other than 403 ·
   * blocked · bad response · unknown all read as {@link #FILTER_OTHER}). The result code wins
   * for a full volume; a damaged checksum asset is its own class before the generic checksum
   * rule; a {@code sha} failure whose reason names no class still counts as a checksum mismatch.
   * HTTP is checked before timeout (so {@code HTTP 503 / connect timed out} is HTTP 5xx).
   */
  public static String failureClassOf(Record rec) {
    if (rec == null) return "";
    String res = normalizeResult(rec.result);
    if (res.isEmpty() || RESULT_OK.equals(res) || RESULT_CANCELED.equals(res)) return "";
    if (RESULT_SPACE.equals(res) || AppUpdater.isSpaceFailure(rec.detail)) return FILTER_SPACE;
    if (!shaAssetCause(rec.detail).isEmpty()) return FILTER_SHA_ASSET;
    if (RESULT_SHA.equals(res) || isShaMismatch(rec.detail) || digestDisagree(rec.detail)) {
      return FILTER_CHECKSUM;
    }
    int cls = UpdateHistory.failureClass(rec.detail);
    int status = UpdateHistory.httpStatus(rec.detail);
    if (cls == UpdateHistory.FAIL_HTTP_403 || (cls == UpdateHistory.FAIL_HTTP && status == 403)) {
      return FILTER_HTTP_403;
    }
    if (cls == UpdateHistory.FAIL_HTTP && status >= 500 && status <= 599) return FILTER_HTTP_5XX;
    if (cls == UpdateHistory.FAIL_TIMEOUT) return FILTER_TIMEOUT;
    // v0.1.42 (PayCal · PadFont · PadGuard · PadCTS parity): TLS failures have their own class
    // (HTTP status · timeout · space · checksum still win when they match first).
    if (cls == UpdateHistory.FAIL_TLS) return FILTER_TLS;
    return FILTER_OTHER;
  }

  /** v0.1.39: number of download filter chip keys (v0.1.39: 전체·성공·HTTP 403·HTTP 5xx·시간 초과·체크섬 불일치·체크섬 파일 손상·저장 공간 부족·그 밖의 실패 = 9). */
  public static int filterCount() {
    return FILTER_KEYS.length;
  }

  /** v0.1.39: filter key at a chip index ("" out of range). */
  public static String filterKeyAt(int index) {
    return index < 0 || index >= FILTER_KEYS.length ? "" : FILTER_KEYS[index];
  }

  /** v0.1.39: true only for one of the nine precise filter keys (the legacy "success"/"failure" are not). */
  public static boolean isFilterKey(String key) {
    if (key == null) return false;
    for (String k : FILTER_KEYS) if (k.equals(key)) return true;
    return false;
  }

  /**
   * v0.1.39: the download records matching the filter in newest-first order — 성공 keeps
   * successes, a failure-class filter keeps only failures of that class, 전체 keeps every
   * record and the legacy "failure" keeps everything that is not ok (canceled included); null
   * records, unknown results and records past {@link #MAX_RECORDS} are skipped.
   */
  public static List<Record> filter(List<Record> source, String filter) {
    List<Record> out = new ArrayList<>();
    if (source == null) return Collections.unmodifiableList(out);
    String f = normalizeFilter(filter);
    int n = 0;
    for (Record r : source) {
      if (r == null) continue;
      String res = normalizeResult(r.result);
      if (res.isEmpty()) continue;
      if (n >= MAX_RECORDS) break;
      n++;
      boolean ok = RESULT_OK.equals(res);
      if (FILTER_OK.equals(f)) {
        if (!ok) continue;
      } else if (FILTER_FAILURE.equals(f)) {
        if (ok) continue;
      } else if (!FILTER_ALL.equals(f)) {
        if (!f.equals(failureClassOf(r))) continue;
      }
      out.add(r);
    }
    return Collections.unmodifiableList(out);
  }

  /** v0.1.39: how many records match the filter (chip count). */
  public static int countFilter(List<Record> records, String filter) {
    return filter(records, filter).size();
  }

  /**
   * v0.1.42 (PadGuard v0.3.15 · PadCTS v1.3.24 · PadFont v1.3.21 parity): number of failed
   * download records in the newest {@link #MAX_RECORDS} window — canceled and ok records and
   * unknown result codes are skipped (the same window as the filter chips).
   */
  public static int failureCount(List<Record> records) {
    int n = 0;
    int seen = 0;
    if (records == null) return n;
    for (Record r : records) {
      if (r == null) continue;
      String res = normalizeResult(r.result);
      if (res.isEmpty()) continue;
      if (seen >= MAX_RECORDS) break;
      seen++;
      if (RESULT_OK.equals(res) || RESULT_CANCELED.equals(res)) continue;
      n++;
    }
    return n;
  }

  /**
   * v0.1.42 (PadGuard v0.3.15 · PadCTS v1.3.24 · PadFont v1.3.21 parity): the compact [기록 요약]
   * download failure-class line — only the classes that actually have records, in chip order
   * (e.g. {@code HTTP 5xx 1 · TLS 1}). "" when nothing failed. The zero-padded list stays in
   * {@link #categoryCountsLine} for the [진단 공유] header.
   */
  public static String summaryCategoryLine(List<Record> records) {
    if (failureCount(records) == 0) return "";
    StringBuilder sb = new StringBuilder();
    for (int i = 2; i < FILTER_KEYS.length; i++) {
      String k = FILTER_KEYS[i];
      int n = countFilter(records, k);
      if (n <= 0) continue;
      if (sb.length() > 0) sb.append(" \u00b7 ");
      sb.append(filterLabel(k)).append(' ').append(n);
    }
    return sb.toString();
  }

  /**
   * v0.1.39 (PadCTS v1.3.20 · PadFont v1.3.17 parity): the chips the card draws — 전체 and 성공
   * always, then each failure class that has at least one matching record (a zero-count class
   * badge never clutters the card). The selected filter stays in the list even when its count
   * drops to 0 so the selected chip is always visible and the user can switch away.
   * v0.1.39: on an empty history (no valid record) no failure-class chip is drawn — a filter
   * restored from prefs survives in {@link #effectiveFilter(String, List)} for the next record,
   * but an orphan zero-count class chip is never shown on the empty card.
   */
  public static List<String> visibleFilters(List<Record> records, String selected) {
    List<String> out = new ArrayList<>();
    String current = normalizeFilter(selected);
    out.add(FILTER_ALL);
    out.add(FILTER_OK);
    if (validCount(records) == 0) return out;
    for (int i = 2; i < FILTER_KEYS.length; i++) {
      String k = FILTER_KEYS[i];
      if (k.equals(current) || countFilter(records, k) > 0) out.add(k);
    }
    return out;
  }

  /**
   * v0.1.39 (PadCTS v1.3.20 · PadFont v1.3.17 parity): the filter that is actually shown — a
   * remembered failure-class filter whose records have all rotated out of the recent three falls
   * back to 전체 so a new record is never hidden behind a chip the user picked for an older list.
   * The legacy v0.1.39 "failure" filter is retired to 전체 the same way. The always-visible 전체 /
   * 성공 chips keep the user's own choice (성공 may honestly show its empty-filter caption). With
   * no stored record at all there is nothing to judge against, so a restored class filter
   * survives until the first download record arrives.
   */
  public static String effectiveFilter(String saved, List<Record> records) {
    String f = normalizeFilter(saved);
    if (FILTER_FAILURE.equals(f)) return FILTER_ALL;
    if (FILTER_ALL.equals(f) || FILTER_OK.equals(f)) return f;
    if (validCount(records) == 0) return f;
    if (countFilter(records, f) > 0) return f;
    return FILTER_ALL;
  }

  /** v0.1.39 (PadCTS v1.3.20 parity): alias of {@link #filterChipLabel} — 칩 라벨 + 건수. */
  public static String chipLabel(String filter, List<Record> records) {
    return filterChipLabel(filter, records);
  }

  /** v0.1.39: the empty-state sentence of one download filter chip — 전체 returns "". */
  public static String emptyFilterText(String filter) {
    String f = normalizeFilter(filter);
    if (FILTER_ALL.equals(f)) return "";
    if (FILTER_OK.equals(f)) return Lang.t("update_dl_filter_empty_ok");
    if (FILTER_FAILURE.equals(f)) return Lang.t("update_dl_filter_empty_fail");
    return "\u2022 " + Lang.f("update_dl_filter_empty", filterLabel(f));
  }

  /**
   * v0.1.39: download-history caption — {@code 다운로드 기록 (최근 3건)} for 전체, or
   * {@code 다운로드 기록 · HTTP 403 1건 / 전체 3건} while a filter is selected.
   */
  public static String filteredTitle(String filter, List<Record> records) {
    String f = normalizeFilter(filter);
    if (FILTER_ALL.equals(f)) return Lang.f("update_dl_history_title", validCount(records));
    return Lang.f(
        "update_dl_history_filtered",
        filterLabel(f),
        countFilter(records, f),
        validCount(records));
  }

  /**
   * v0.1.39 (PadCTS v1.3.20 parity): true when {@code rec} is the newest failed record among the
   * stored download records — only that one is offered the [다시 다운로드] shortcut, older
   * failures stay read-only.
   */
  public static boolean isNewestFailure(Record rec, List<Record> records) {
    if (rec == null) return false;
    Record newest = newestFailure(records);
    return newest != null
        && newest.result.equals(rec.result)
        && newest.atMs == rec.atMs
        && newest.elapsedMs == rec.elapsedMs
        && newest.file.equals(rec.file)
        && newest.detail.equals(rec.detail)
        && newest.shaExpected.equals(rec.shaExpected)
        && newest.shaActual.equals(rec.shaActual);
  }

  /**
   * v0.1.39 (PadCTS v1.3.20 · PayCal v0.6.4 parity): the success-rate trend within the stored
   * window (at most {@link #MAX_RECORDS}) — how the newest record compares with the older ones,
   * e.g. {@code 성공률 추세 · 이전 2건 50% → 최신 1건 100% (상승)}. A success is the {@code ok}
   * result; canceled and failed records count as non-success. Empty when fewer than two valid
   * records.
   */
  public static String trendLine(List<Record> records) {
    List<Record> valid = new ArrayList<>();
    if (records != null) {
      for (Record r : records) {
        if (r == null) continue;
        if (normalizeResult(r.result).isEmpty()) continue;
        valid.add(r);
        if (valid.size() >= MAX_RECORDS) break;
      }
    }
    if (valid.size() < 2) return "";
    int newestPct = RESULT_OK.equals(normalizeResult(valid.get(0).result)) ? 100 : 0;
    int olderOk = 0;
    for (int i = 1; i < valid.size(); i++) {
      if (RESULT_OK.equals(normalizeResult(valid.get(i).result))) olderOk++;
    }
    int olderTotal = valid.size() - 1;
    int olderPct = (int) Math.round(olderOk * 100.0 / olderTotal);
    if (olderPct < 0) olderPct = 0;
    if (olderPct > 100) olderPct = 100;
    String dir =
        newestPct > olderPct
            ? Lang.t("update_trend_up")
            : (newestPct < olderPct ? Lang.t("update_trend_down") : Lang.t("update_trend_same"));
    return Lang.f("update_dl_trend", olderTotal, olderPct, newestPct, dir);
  }

  /**
   * v0.1.39 (PadCTS v1.3.17 · SmoothOS v0.5.2 parity): the one-line recent-download summary put in
   * the diagnostic share header — {@code 최근 받기 요약: 최근 3건 중 성공 1건 (33%) · 평균 189 ms}
   * over the records matching the currently selected filter chip. "" when nothing matches.
   */
  public static String shareSummaryLine(String filter, List<Record> records) {
    List<Record> shown = filter(records, filter);
    String stats = statsLine(shown);
    if (stats.isEmpty()) return "";
    return Lang.f("update_dl_share_summary", stats);
  }

  /**
   * v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 6건 이상의 유효한 다운로드
   * 기록은 최신 5건만 접어 보여 주고 [자세히 보기]로 펼친다. 유효하지 않은 결과 코드는 건너뛴다.
   */
  public static boolean collapsible(List<Record> shown) {
    return validCount(shown) >= MIN_COLLAPSE_RECORDS;
  }

  /**
   * v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 패리티): the download records the card shows — collapsed
   * keeps the newest {@link #COLLAPSED_VISIBLE_RECORDS} (5) valid records, expanded returns up to
   * {@link #MAX_RECORDS} (10). Null entries and unknown result codes are skipped.
   */
  public static List<Record> visibleRecords(List<Record> shown, boolean expanded) {
    List<Record> out = new ArrayList<>();
    if (shown == null) return Collections.unmodifiableList(out);
    int limit = expanded ? MAX_RECORDS : COLLAPSED_VISIBLE_RECORDS;
    for (Record r : shown) {
      if (r == null) continue;
      if (normalizeResult(r.result).isEmpty()) continue;
      if (out.size() >= limit) break;
      out.add(r);
    }
    return Collections.unmodifiableList(out);
  }

  /** v0.1.39: collapse toggle label (reuses the check-history 자세히 보기 / 접기 words). */
  public static String toggleLabel(boolean expanded) {
    return UpdateHistory.toggleLabel(expanded);
  }

  /** v0.1.40: TalkBack description of the download-history collapse toggle — 다운로드 기록 10건 자세히 보기. */
  public static String toggleA11y(List<Record> shown, boolean expanded) {
    return Lang.f("update_dl_toggle_a11y", validCount(shown), toggleLabel(expanded));
  }

  /**
   * v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): [기록 요약] 다이얼로그의
   * 선택된 다운로드 필터 상태 한 줄 — {@code 필터 선택: HTTP 5xx 1}. 유효한 기록이 없으면 빈 문자열.
   */
  public static String filterStateLine(String filter, List<Record> records) {
    if (validCount(records) == 0) return "";
    return Lang.f("update_filter_state", chipLabel(normalizeFilter(filter), records));
  }

  /**
   * v0.1.40 (PayCal v0.6.7 패리티): [기록 요약] 다이얼로그의 분류 건수 바로가기 버튼 이름 —
   * {@code 다운로드 · HTTP 5xx 1}. 다운로드 기록 칩과 같은 분류 이름·건수 배지를 쓴다.
   */
  public static String filterShortcutLabel(String filter, List<Record> records) {
    String f = normalizeFilter(filter);
    return Lang.f("update_filter_shortcut_dl", chipLabel(f, records));
  }

  /**
   * v0.1.40 (PayCal v0.6.7 패리티): 1건 이상 있는 다운로드 실패 분류만 칩 순서로 돌려준다 — [기록
   * 요약]의 분류 바로가기 버튼에 쓴다(전체·성공·0건 분류는 제외).
   */
  public static List<String> visibleFailureClasses(List<Record> records) {
    List<String> out = new ArrayList<>();
    if (validCount(records) == 0) return out;
    for (int i = 2; i < FILTER_KEYS.length; i++) {
      String k = FILTER_KEYS[i];
      if (countFilter(records, k) > 0) out.add(k);
    }
    return out;
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 · SmoothOS v0.5.5 parity): true when the detail dialog may offer the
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
   * v0.1.39: the diagnostics report lines for the download history — the heading line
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
      String body = line(r, formatTime(r.atMs));
      if (body.isEmpty()) continue;
      String bullet = UpdateHistory.cleanLine("\u2022 " + body);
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
      long elapsed = wholeElapsed(m.get("ms"));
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

  /**
   * v0.1.39 (PadGuard v0.3.8 · PadCTS v1.3.16 · SmoothOS v0.5.6 parity): a stored elapsed time must
   * be a plain JSON integer literal — the parser hands plain integers back as Long/Integer/Short/
   * Byte, while a fraction ({@code 1.9}), an exponent ({@code 1e3} / {@code 1e300}), a string or a
   * boolean arrives as another type and reads as 0 (no elapsed time) instead of being converted
   * loosely into a bogus duration.
   */
  static long wholeElapsed(Object v) {
    if (v instanceof Long || v instanceof Integer || v instanceof Short || v instanceof Byte) {
      return cleanElapsed(((Number) v).longValue());
    }
    return 0L;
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
   * v0.1.39: the same append with the expected / received SHA-256 of a checksum failure (hex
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
