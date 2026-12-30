// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.39 — update-check results (success/failure, time, elapsed ms, classified
// reason, token-masked text, full 400-char failure detail), the last five results, recent success
// rate, 전체/성공/실패 filter chips with counts, per-failure next steps, the 16 s timeout-budget
// label, collapsible history (3+ rows → newest one + 자세히 보기/접기), the failure-detail dialog
// (token-masked 400-char reason · elapsed ms · class · next step · 복사), download cancel state
// (취소하는 중… · cancel outcome · elapsed ms), the check summary in the diagnostics report, the
// diagnostics report and the unified share template, pure Java.
package dev.warage.padremote;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v0.1.25–v0.1.30 (SmoothOS v0.4.5 · PayCal v0.4.9/v0.5.2 · PadCTS v1.3.8 · PadFont v1.3.6
 * cross-patch): the last three update-check results shown on the update card — success or
 * failure, the check time, a classified failure reason and a one-line next step — plus the
 * summary line and the diagnostics report copied or shared from the card. Pure Java (only the
 * strict {@link AppUpdater#parseJsonDocument(String)} parser), so the JVM tests pin every
 * boundary:
 *
 * <ul>
 *   <li>{@link #append(String, boolean, long, String)} puts the newest result first and keeps at
 *       most {@link #MAX_RECORDS} (5) entries; a time of 0 or below (or beyond the sane clock
 *       range) is not stored, and a damaged previous value starts an empty history instead of
 *       throwing;</li>
 *   <li>{@link #parse(String)} ignores a non-array, an over-long (over {@link #MAX_RAW_CHARS}) or
 *       tampered value and every entry whose ok/at has the wrong shape, never throws;</li>
 *   <li>a failure reason goes through {@link #sanitizeError(String)}: ANSI escapes, control and
 *       FORMAT characters are dropped, newlines fold to one space and the text is clipped to
 *       {@link #MAX_ERROR_CHARS} (surrogate safe) — remote or device text never reaches the card
 *       or TalkBack raw;</li>
 *   <li>{@link #line(Record, String)} is one card line: {@code "성공 · 12-29 17:40"} or
 *       {@code "실패 · 12-29 17:40 — HTTP 403 (한도 초과·접근 거부)"} built from {@link
 *       #failureClass(String)} and {@link #httpStatus(String)}. The labels live in {@code Lang}
 *       (six languages); HTTP is checked before offline/timeout;</li>
 *   <li>v0.1.30: {@link #nextAction(Record)} gives the one-line next step for offline · HTTP 403 ·
 *       timed out; {@link #summaryLine(List)} summarises success/failure counts and each failure
 *       reason count; {@link #redactDetail(String)} cleans and redacts the raw failure text for
 *       the expanded detail; {@link #diagnosticText(String, long, boolean, long, List)} builds the
 *       [진단 복사]/[진단 공유] report (capped at {@link #MAX_REPORT_CHARS}).</li>
 *   <li>v0.1.30 (PadCTS v1.3.10 · NextStop v0.1.30 · SmoothOS v0.5.0 cross-patch): the history
 *       keeps the last {@link #MAX_RECORDS} (5) results; each record stores how long the check
 *       took in milliseconds ({@link Record#elapsedMs}, JSON {@code "ms"}, {@link
 *       #MAX_ELAPSED_MS}, {@link #cleanElapsed(long)}, {@link #elapsedText(long)}) and {@link
 *       #line(Record, String)} shows it between the time and the reason; {@link
 *       #recentSuccessLine(List)} gives the one-line recent success rate ({@code 최근 3건 중 성공
 *       2건 (67%)}).</li>
 *   <li>v0.1.30 (PadCTS v1.3.12 · PayCal v0.5.7 cross-patch): {@link #diagShareSubject(String)}
 *       ({@code PadRemote v0.1.30 진단}) and {@link #diagShareBody(String, String, String, List)}
 *       put a header line (version · {@link #filterStateLine(String, List)} · {@link
 *       #summaryLine(List)}) above the report; {@link #shareFallbackMessage(boolean)} is the
 *       unified {@code 공유 앱이 없어 복사했습니다} toast.</li>
 *   <li>v0.1.31 (PadGuard v0.3.5 · NextStop v0.1.39 · PadCTS v1.3.11 parity): {@link Record#detail}
 *       keeps the full, token-masked failure reason (JSON {@code "detail"}, up to {@link
 *       #MAX_DETAIL_CHARS} 400 chars) next to the 120-char card line; {@link #sanitizeDetail(String)}
 *       cleans and masks it (clean → mask → clip); {@link #collapsible(List)} / {@link
 *       #visibleRecords(List, boolean)} collapse {@link #MIN_COLLAPSE_RECORDS} (3) or more shown
 *       rows to the newest one with {@link #toggleLabel(boolean)} ({@code 자세히 보기} / {@code 접기})
 *       and {@link #toggleA11y(List, boolean)}; {@link #detailTitle(Record)}, {@link
 *       #detailMessage(Record, String)}, {@link #detailA11y(Record, String)}, {@link
 *       #detailCopyLabel()} and {@link #detailCloseLabel()} drive the failure-detail dialog;
 *       {@link #cancelLine()}, {@link #cancelOutcome(boolean, boolean, boolean)}, {@link
 *       #cancelDoneLine(long)}, {@link #cancelTooLateLine()} and {@link #cancelElapsedText(long)}
 *       freeze the canceling state and report the cancel outcome; {@link #MAX_RAW_CHARS} is 8,192
 *       so five worst-case records still round-trip.</li>
 *   <li>v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 · PayCal v0.5.9 cross-patch): {@link
 *       #maskTokens(String)} normalises an already GitHub-masked header value ({@code
 *       Authorization: Bearer ghp_***}) to one {@code Bearer ***} instead of double-masking it to
 *       {@code Bearer ******} (idempotent); {@link #lastDownloadLine(String, String, String,
 *       String)} formats one download-history row; {@link #diagnosticText(String, long, boolean,
 *       long, List, String, java.util.List)} adds the last three structured download records
 *       ({@link DownloadHistory}) to the diagnostics report and share body.</li>
 * </ul>
 */
public final class UpdateHistory {
  private UpdateHistory() {}

  /**
   * Entries kept for the card (v0.1.30: five lines — brief name 기록5건; v0.1.31: the stored value
   * cap is 8,192 chars so five worst-case records with a 400-char detail still round-trip).
   * v0.1.39 (PayCal v0.6.5 parity): ten lines, cap 16,384 chars, drop-oldest guard in append.
   */
  public static final int MAX_RECORDS = 10;
  /** v0.1.30 (PadCTS v1.3.9 cross-patch): update-check history filter values (전체 · 성공 · 실패). */
  public static final String FILTER_ALL = "all";
  public static final String FILTER_SUCCESS = "success";
  public static final String FILTER_FAILURE = "failure";
  /** The three filter chips in display order. */
  public static final String[] FILTERS = {FILTER_ALL, FILTER_SUCCESS, FILTER_FAILURE};
  /**
   * v0.1.39 (SmoothOS v0.6.1 · PadFont v1.3.19 parity): check-history failure-class filter keys —
   * every failed check lands in exactly one of HTTP 403 · HTTP 5xx · 시간 초과 · 오프라인 · TLS · 그 밖의 실패.
   * v0.1.42 (PayCal · PadFont · PadGuard · PadCTS parity): TLS (secure connection / certificate)
   * failures get their own class chip and count instead of hiding inside 그 밖의 실패.
   */
  public static final String FILTER_HTTP_403 = "http403";
  public static final String FILTER_HTTP_5XX = "http5xx";
  public static final String FILTER_TIMEOUT = "timeout";
  public static final String FILTER_OFFLINE = "offline";
  /** v0.1.42: check-history filter key — TLS / certificate / handshake failures. */
  public static final String FILTER_TLS = "tls";
  public static final String FILTER_OTHER = "other";
  /** v0.1.42: the six failure-class keys in chip order (TLS sits before 그 밖의 실패). */
  public static final String[] CLASS_FILTERS = {
    FILTER_HTTP_403, FILTER_HTTP_5XX, FILTER_TIMEOUT, FILTER_OFFLINE, FILTER_TLS, FILTER_OTHER
  };
  /** v0.1.42: every precise check filter key (전체 · 성공 · HTTP 403 · HTTP 5xx · 시간 초과 · 오프라인 · TLS · 그 밖의 실패). */
  private static final String[] FILTER_KEYS = {
    FILTER_ALL, FILTER_SUCCESS, FILTER_HTTP_403, FILTER_HTTP_5XX, FILTER_TIMEOUT, FILTER_OFFLINE,
    FILTER_TLS, FILTER_OTHER
  };
  /** v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): longest stored filter value accepted from prefs. */
  public static final int MAX_FILTER_CHARS = 16;
  /** Longest failure reason on one line (surrogate-safe clip with an ellipsis). */
  public static final int MAX_ERROR_CHARS = 120;
  /** v0.1.31: longest failure reason shown in the detail dialog (stored as JSON "detail"). */
  public static final int MAX_DETAIL_CHARS = 400;
  /**
   * v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 접했을 때 기본으로
   * 보여 줄 확인 기록 건수 — 최신 5건만 그리고 [자세히 보기]로 최대 10건을 펼친다.
   */
  public static final int COLLAPSED_VISIBLE_RECORDS = 5;
  /** v0.1.40: 확인 기록 접기를 시작하는 최소 건수(6건 이상이면 최신 5건만 접어 보여 준다). */
  public static final int MIN_COLLAPSE_RECORDS = 6;
  /**
   * Stored history text longer than this is treated as damaged and not read.
   *
   * <p>v0.1.31: raised from 4,096 to 8,192 so five worst-case records (120-char error + 400-char
   * detail, each quote/backslash JSON-escaped to two characters) still round-trip; at 4,096 a
   * hostile failure text could push the stored JSON over the limit and the next check would
   * silently drop the four older records. v0.1.39: raised to 16,384 for ten records, and
   * {@link #append} now drops the oldest records whenever the serialized value would exceed it.
   */
  public static final int MAX_RAW_CHARS = 16384;
  /** v0.1.31: sane upper bound for a recorded cancel elapsed time (one hour). */
  public static final long MAX_CANCEL_MS = 3600000L;
  /** Longest raw failure text inspected before cleaning (guards against huge exception text). */
  static final int MAX_RAW_ERROR_CHARS = 4096;
  /** Sane upper bound for a stored check time (year 3000) — anything beyond is a damaged value. */
  static final long MAX_TIME_MS = 32503680000000L;
  /**
   * v0.1.30 cross-patch (PadFont v1.3.6 · PadCTS v1.3.8 · PayCal v0.5.2): public alias of the same
   * upper bound, so a crafted {@code "at":1e300} or a far-future stored time is refused by
   * {@link #parse(String)} / {@link #append(String, boolean, long, String)} and by
   * {@link #cleanAt(long)} instead of being shown as a bogus date.
   */
  public static final long MAX_AT_MS = MAX_TIME_MS;
  /**
   * v0.1.30: sane upper bound for a stored check elapsed time — the check itself is budgeted at
   * {@link UpdateCheck#TOTAL_MS} (16 s), so anything past 60 s is a damaged value and is not shown.
   */
  public static final long MAX_ELAPSED_MS = 60000L;
  /** Longest single line of the diagnostics report (surrogate-safe clip with an ellipsis). */
  public static final int MAX_LINE_CHARS = 200;
  /** Longest whole diagnostics report shared or copied (surrogate-safe clip with an ellipsis). v0.1.39: 4,096 for 10+10 records. */
  public static final int MAX_REPORT_CHARS = 4096;

  // ---- v0.1.30: failure classes (0 = not classified) ----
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
    /** v0.1.30: how long the check took in milliseconds (0 = not recorded / damaged). */
    public final long elapsedMs;
    /**
     * v0.1.31: the full, token-masked failure reason for the detail dialog (up to {@link
     * #MAX_DETAIL_CHARS}); equals {@link #error} for old records and direct constructions and ""
     * for a successful check.
     */
    public final String detail;

    public Record(boolean ok, long atMs, String error) {
      this(ok, atMs, error, 0L);
    }

    /** v0.1.30: a record with the check's elapsed time in milliseconds. */
    public Record(boolean ok, long atMs, String error, long elapsedMs) {
      this(ok, atMs, error, elapsedMs, null);
    }

    /** v0.1.31: a record with the check's elapsed time and the full failure detail. */
    public Record(boolean ok, long atMs, String error, long elapsedMs, String detail) {
      this.ok = ok;
      this.atMs = atMs;
      this.error = error == null ? "" : error;
      this.elapsedMs = cleanElapsed(elapsedMs);
      String d = detail == null ? "" : detail;
      this.detail = ok ? "" : (d.isEmpty() ? this.error : d);
    }

    /** True only for a failed check with a reason. */
    public boolean hasError() {
      return !ok && !error.isEmpty();
    }
  }

  /** v0.1.30: a plausible elapsed time — strictly positive and at most {@link #MAX_ELAPSED_MS}, else 0. */
  public static long cleanElapsed(long elapsedMs) {
    return elapsedMs > 0L && elapsedMs <= MAX_ELAPSED_MS ? elapsedMs : 0L;
  }

  /**
   * v0.1.30: localized elapsed-time fragment — {@code 1,234 ms} (group separators), or "" when
   * the record has no sane elapsed time (old records, damaged values).
   */
  public static String elapsedText(long elapsedMs) {
    long ms = cleanElapsed(elapsedMs);
    if (ms <= 0L) return "";
    return Lang.f("update_hist_elapsed", String.format(Locale.ROOT, "%,d", ms));
  }

  /** v0.1.30: a sane stored/derived check time — 0 or below and anything past MAX_AT_MS → 0. */
  public static long cleanAt(long atMs) {
    return atMs > 0L && atMs <= MAX_AT_MS ? atMs : 0L;
  }

  /**
   * v0.1.30: time of the newest successful check in the list (0 when there is none). A damaged
   * entry (null, zero / negative / far-future time) is skipped.
   */
  public static long lastSuccessMs(List<Record> records) {
    if (records == null) return 0L;
    for (Record r : records) {
      if (r == null || !r.ok) continue;
      long at = cleanAt(r.atMs);
      if (at > 0L) return at;
    }
    return 0L;
  }

  /**
   * One safe line of a failure reason: the input is capped first, then {@link TextLimits#clean}
   * drops ANSI escapes, control/FORMAT characters and lone surrogates and folds whitespace runs
   * into single spaces; the result is clipped to {@link #MAX_ERROR_CHARS} (surrogate safe, with
   * an ellipsis). Never null.
   */
  public static String sanitizeError(String raw) {
    return clipClean(sanitizeDetailBase(raw), MAX_ERROR_CHARS);
  }

  /**
   * v0.1.31 (PadGuard v0.3.5 · NextStop v0.1.39 parity): the full failure reason for the detail
   * dialog — the same cleaning as {@link #sanitizeError(String)} (ANSI/control/FORMAT removed,
   * whitespace folded, lone surrogates dropped) and the same token masking ({@link
   * #maskTokens(String)}), capped at {@link #MAX_DETAIL_CHARS} (400, surrogate safe). Never null.
   */
  public static String sanitizeDetail(String raw) {
    return clipClean(sanitizeDetailBase(raw), MAX_DETAIL_CHARS);
  }

  /** Cleaned + token-masked text capped at the raw-inspection limit; not yet clipped to a field. */
  private static String sanitizeDetailBase(String raw) {
    if (raw == null) return "";
    String bounded = TextLimits.cut(raw, MAX_RAW_ERROR_CHARS);
    // v0.1.30 cross-patch (PadCTS v1.3.11 · PayCal v0.5.6 · PadFont v1.3.9): tokens and signatures
    // are masked before the card line, raw detail or diagnostics report can show them. Masking
    // runs on the cleaned text and before the field clip, so a token in the middle is masked as a
    // whole instead of being cut in half and left half-readable.
    return maskTokens(TextLimits.clean(bounded));
  }

  /** v0.1.31: surrogate-safe clip to {@code maxChars} with a trailing ellipsis (when cut). */
  private static String clipClean(String clean, int maxChars) {
    if (clean == null) return "";
    if (clean.length() > maxChars) {
      int end = maxChars - 1;
      if (end > 0 && Character.isHighSurrogate(clean.charAt(end - 1))) end--;
      clean = TextLimits.cut(clean, end).trim() + "\u2026";
    }
    return clean;
  }

  // ---- v0.1.30: token masking for failure text (PadCTS v1.3.11 · PayCal v0.5.6 cross-patch)

  /** GitHub tokens (ghp_/gho_/ghu_/ghs_/ghr_/github_pat_) — the whole token after the prefix is masked. */
  private static final Pattern GITHUB_TOKEN =
      Pattern.compile("(?i)\\b(gh[pousr]_|github_pat_)[A-Za-z0-9_]{8,}");
  /** "Authorization: Bearer x" / "authorization=token x" / "X-Api-Key: x" header values. */
  /**
   * "Authorization: Bearer x" / "authorization=token x" / "X-Api-Key: x" header values.
   * v0.1.31 cross-patch (PadFont v1.3.10 · PadCTS v1.3.13 · PayCal v0.5.8): the minimum value length
   * is 1 ({@code {1,}}) — before, values shorter than 4 characters such as {@code X-Api-Key: ab}
   * or {@code X-Auth-Token: z} slipped past the mask and reached the card, detail dialog and
   * diagnostics. An already-masked {@code ***} is re-masked to the same shape (idempotent).
   */
  /**
   * v0.1.39 (PadCTS v1.3.14 · PayCal v0.5.9 · PadGuard v0.3.7 cross-patch): the GitHub-token rule
   * masks {@code ghp_…} first to {@code ghp_***}; this header rule then saw only {@code ghp_} as
   * the value and masked the trailing stars again, producing {@code Authorization: Bearer ******}.
   * Now a prefix+stars value ({@code ghp_***}) or a run of stars ({@code ******}) is consumed as
   * one value and normalised to the single canonical {@code Bearer ***}.
   */
  private static final Pattern AUTH_HEADER =
      Pattern.compile(
          "(?i)\\b((?:proxy-)?authorization\\s*[:=]\\s*|(?:x-api-key|x-auth-token)\\s*[:=]\\s*)"
              + "(?:(bearer|token|basic)\\s+)?"
              + "(?:[A-Za-z0-9._~+/=-]+\\*{3,}|[A-Za-z0-9._~+/=-]{1,}|\\*{3,})");
  /**
   * A bare "Bearer <token>" anywhere in the text (an already-masked "Bearer ***" is left as is).
   * v0.1.39: a prefix+stars value ({@code ghp_***}) and several stars ({@code ******}) collapse to
   * one {@code Bearer ***} (same double-mask normalisation as {@link #AUTH_HEADER}).
   */
  private static final Pattern BEARER =
      Pattern.compile(
          "(?i)\\b(bearer)\\s+"
              + "(?:[A-Za-z0-9._~+/=-]{8,}\\*{3,}|[A-Za-z0-9._~+/=-]{8,}"
              + "|[A-Za-z0-9._~+/=-]+\\*{3,}|\\*{3,})");
  /** Credentials inside a URL: https://user:pass@host → https://***@host. */
  private static final Pattern URL_USERINFO =
      Pattern.compile("(?i)\\b(https?://)[^/\\s:@]+:[^/\\s@]+@");
  /** Query / form parameter name=value pairs (the value is masked only for a secret-looking name). */
  private static final Pattern QUERY_PARAM =
      Pattern.compile("(?i)([?&;,\\s]|^)([A-Za-z0-9_.-]+)=([^&#\\s\"'<>]+)");

  /** v0.1.30: true for parameter names that carry a secret (token, signature, key, credential…). */
  static boolean sensitiveParamName(String name) {
    if (name == null) return false;
    String n = name.toLowerCase(Locale.ROOT);
    if (n.equals("key") || n.equals("sig") || n.equals("pwd") || n.equals("sas") || n.equals("sid")) {
      return true;
    }
    return n.contains("token")
        || n.contains("secret")
        || n.contains("signature")
        || n.contains("credential")
        || n.contains("password")
        || n.contains("passwd")
        || n.contains("auth")
        || n.contains("apikey")
        || n.contains("api_key")
        || n.endsWith("_key")
        || n.endsWith("_sig");
  }

  /**
   * v0.1.30 cross-patch: masks tokens and signatures in a failure reason so the card, the raw
   * detail and the diagnostics report never show a credential: GitHub tokens, Authorization /
   * X-Api-Key header values, a bare Bearer token, URL user:pass credentials and secret-looking
   * query/form parameter values (token, access_token, sig, signature, X-Amz-Signature,
   * X-Amz-Credential, key, api_key, password…). Non-secret parameters (sp, sv, se, sr…) stay
   * readable. Idempotent (masking a masked text changes nothing), never null.
   */
  public static String maskTokens(String raw) {
    if (raw == null || raw.isEmpty()) return "";
    String s = raw;
    s = GITHUB_TOKEN.matcher(s).replaceAll("$1***");
    s = replaceAuthHeader(s);
    s = BEARER.matcher(s).replaceAll("$1 ***");
    s = URL_USERINFO.matcher(s).replaceAll("$1***@");
    s = maskQueryParams(s);
    return s;
  }

  private static String replaceAuthHeader(String s) {
    Matcher m = AUTH_HEADER.matcher(s);
    StringBuffer sb = new StringBuffer();
    while (m.find()) {
      String scheme = m.group(2);
      String masked = m.group(1) + (scheme == null ? "" : scheme + " ") + "***";
      m.appendReplacement(sb, Matcher.quoteReplacement(masked));
    }
    m.appendTail(sb);
    return sb.toString();
  }

  private static String maskQueryParams(String s) {
    Matcher m = QUERY_PARAM.matcher(s);
    StringBuffer sb = new StringBuffer();
    boolean changed = false;
    while (m.find()) {
      String name = m.group(2);
      if (sensitiveParamName(name)) {
        m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + name + "=***"));
        changed = true;
      }
    }
    if (!changed) return s;
    m.appendTail(sb);
    return sb.toString();
  }

  /**
   * v0.1.30 (NextStop v0.1.30 cross-patch): classifies a failure reason into one short category
   * so the card can show a readable label instead of the raw error text. The reason is cleaned
   * with {@link #sanitizeError(String)} first; the checks run in this order:
   *
   * <ol>
   *   <li>HTTP — the first {@code HTTP <3-digit>} code (400–599, at a word start): 403 is its own
   *       class, any other code {@link #FAIL_HTTP}; {@link #httpStatus(String)} returns the code.
   *       Checked before everything else (v0.1.30): the checker joins the API error and the
   *       web-fallback error with " / ", so {@code HTTP 403 / timed out} is a rate-limited API
   *       first;</li>
   *   <li>offline — DNS failure ("unable to resolve host", "unknownhost", "no address
   *       associated", "could not resolve host", or an error text that is only a GitHub host
   *       name such as {@code api.github.com} — the JVM UnknownHostException message),
   *       "failed to connect", "network is unreachable", "no route to host", "enetcunnreach",
   *       "enetunreach", "errname not resolved";</li>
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
    // v0.1.39 audit: classify over the full 400-char detail, not the 120-char card clip, so an
    // HTTP status or keyword past the card clip is still recognised.
    String error = sanitizeDetail(rawError);
    if (error.isEmpty()) return FAIL_NONE;
    String lower = error.toLowerCase(Locale.ROOT);
    // v0.1.30 cross-patch (PadFont v1.3.6 · PadCTS v1.3.8): the HTTP status is checked before
    // every other rule. The checker joins the API error and the web-fallback error with " / ",
    // so "HTTP 403 / timed out" is a rate-limited API first (and an HTTP 503 keeps its status).
    int code = httpStatus(error);
    if (code == 403) return FAIL_HTTP_403;
    if (code > 0) return FAIL_HTTP;
    if (containsAny(lower, "unable to resolve host", "unknownhost", "no address associated",
        "failed to connect", "network is unreachable", "network unreachable", "no route to host",
        "enetcunnreach", "enetunreach", "errname not resolved", "could not resolve host")
        || isHostOnlyOffline(lower)) {
      return FAIL_OFFLINE;
    }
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
    // v0.1.30 audit: at least one GitHub host must actually be present. Before, any error made
    // only of separators ("/", ",", spaces) was left empty by the strip below and misreported
    // as offline.
    boolean anyHost = false;
    String rest = lower;
    for (String host : new String[] {"api.github.com", "github.com",
        "objects.githubusercontent.com", "release-assets.githubusercontent.com"}) {
      if (rest.contains(host)) {
        anyHost = true;
        rest = rest.replace(host, " ");
      }
    }
    if (!anyHost) return false;
    rest = rest.replace("/", " ").replace(",", " ").replace(" ", "");
    return rest.isEmpty();
  }

  /**
   * v0.1.30: the first {@code HTTP <3-digit>} status code (400–599) in the cleaned reason — also
   * matches the checker's {@code redirect HTTP 404} wording — or 0 when there is none.
   */
  public static int httpStatus(String rawError) {
    String lower = sanitizeDetail(rawError).toLowerCase(Locale.ROOT);
    int from = 0;
    while (from < lower.length()) {
      int i = lower.indexOf("http ", from);
      if (i < 0) return 0;
      // v0.1.30 audit: "http " inside a longer word ("myhttp 500") is not an HTTP status.
      boolean wordStart = i == 0 || !isWordChar(lower.charAt(i - 1));
      if (!wordStart) {
        from = i + 5;
        continue;
      }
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

  private static boolean isWordChar(char c) {
    return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
  }

  private static boolean containsAny(String text, String... needles) {
    for (String n : needles) {
      if (n != null && !n.isEmpty() && text.contains(n)) return true;
    }
    return false;
  }

  /**
   * v0.1.30: localized short label for a failure class ("오프라인" · "HTTP 403 (한도 초과·접근
   * 거부)" · "시간 초과" …), or "" for {@link #FAIL_NONE}.
   */
  public static String failureClassLabel(int failureClass) {
    switch (failureClass) {
      case FAIL_OFFLINE:
        return Lang.t("update_fail_offline");
      case FAIL_TIMEOUT:
        // v0.1.30: a timeout names the whole-check time budget — "시간 초과 (16초 예산)".
        return timeoutBudgetLabel();
      case FAIL_HTTP_403:
        return Lang.t("update_fail_http403");
      case FAIL_HTTP:
        return Lang.t("update_fail_http_label");
      case FAIL_TLS:
        return Lang.t("update_fail_tls");
      case FAIL_FORMAT:
        return Lang.t("update_fail_format");
      case FAIL_REDIRECT:
        return Lang.t("update_fail_redirect");
      default:
        return "";
    }
  }

  /**
   * v0.1.30: localized reason for the card / summary — the classified label (with the HTTP code
   * for another status) when one matches, otherwise the cleaned error text itself. Never null.
   */
  public static String reasonLabel(String rawError) {
    String clean = sanitizeError(rawError);
    int cls = failureClass(rawError);
    if (cls == FAIL_HTTP) {
      int code = httpStatus(rawError);
      // v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): HTTP 5xx 실패는 상태 코드와
      // 분류를 병기한다 — HTTP 503 (HTTP 5xx). 다운로드 실패 줄·확인 실패 줄·분류 라벨이 같은 이름을
      // 쓴다(예전에는 확인 기록은 HTTP 503, 다운로드 상세 제목은 HTTP 5xx로 달랐다).
      if (isHttp5xx(rawError)) {
        return Lang.f(
            "update_fail_http", code + " (" + Lang.t("update_dl_class_http_5xx") + ")");
      }
      return Lang.f("update_fail_http", String.valueOf(code));
    }
    String label = failureClassLabel(cls);
    return label.isEmpty() ? clean : label;
  }

  /**
   * v0.1.40 심층 감사: 한 기록의 실패 문장 — 400자 상세({@code detail})가 있으면 카드의 120자
   * 오류({@code error})보다 먼저 쓴다. 긴 오류에서 HTTP 상태·분류가 120자 뒤에 있어도 제목·상세
   * 분류·다음 행동·요약이 카드 오류만으로 달라지지 않게 한다.
   */
  static String recordRaw(Record rec) {
    if (rec == null) return "";
    String d = rec.detail == null ? "" : rec.detail;
    if (!d.isEmpty()) return d;
    return rec.error == null ? "" : rec.error;
  }

  /**
   * v0.1.30: one localized card line — {@code 성공 · 12-29 17:40} or {@code 실패 · 12-29 17:40 —
   * HTTP 403 (한도 초과·접근 거부)}. When {@code timeText} is empty the time is omitted.
   */
  public static String line(Record rec, String timeText) {
    if (rec == null) return "";
    String t = cleanLine(timeText);
    StringBuilder sb = new StringBuilder();
    sb.append(Lang.t(rec.ok ? "update_hist_ok" : "update_hist_fail"));
    if (!t.isEmpty()) sb.append(" \u00b7 ").append(t);
    // v0.1.30: the check's elapsed time (ms) sits between the time and a failure reason.
    String elapsed = elapsedText(rec.elapsedMs);
    if (!elapsed.isEmpty()) sb.append(" \u00b7 ").append(elapsed);
    // v0.1.40 감사: 카드 줄의 분류도 400자 상세를 먼저 본다(120자 카드 오류 뒤에 있는 HTTP 상태도 반영).
    String raw = recordRaw(rec);
    if (!raw.isEmpty()) {
      String why = reasonLabel(raw);
      if (!why.isEmpty()) sb.append(" \u2014 ").append(why);
    }
    return sb.toString();
  }

  /**
   * v0.1.30 (PadCTS v1.3.8 cross-patch): Lang key of the one-line next step for a failure reason —
   * the three failures a user can act on (offline · HTTP 403 · timed out), or "" for anything
   * else.
   */
  public static String nextActionKey(String rawError) {
    switch (failureClass(rawError)) {
      case FAIL_OFFLINE:
        return "update_next_offline";
      case FAIL_HTTP_403:
        return "update_next_http_403";
      case FAIL_TIMEOUT:
        return "update_next_timeout";
      case FAIL_TLS:
        // v0.1.39 (SmoothOS v0.6.1 parity): a dedicated sentence for a certificate/TLS failure.
        return "update_next_tls";
      case FAIL_HTTP:
        // v0.1.39: an HTTP 5xx has its own next step (another HTTP status still has none).
        return isHttp5xx(rawError) ? "update_next_5xx" : "";
      default:
        return "";
    }
  }

  /**
   * v0.1.39 (SmoothOS v0.6.1 parity): true when the failure reason is an HTTP 5xx — the first HTTP
   * status is 500–599 and HTTP is the leading cause (so {@code HTTP 503 / connect timed out} is 5xx,
   * while {@code timed out / HTTP 503} is a timeout first and {@code myhttp 500} is not HTTP at all).
   */
  public static boolean isHttp5xx(String rawError) {
    if (failureClass(rawError) != FAIL_HTTP) return false;
    int code = httpStatus(rawError);
    return code >= 500 && code <= 599;
  }

  /** v0.1.30: localized timeout reason with the check's time budget — 시간 초과 (16초 예산). */
  public static String timeoutBudgetLabel() {
    return Lang.f("update_reason_timeout_budget", UpdateCheck.TOTAL_MS / 1000);
  }

  /** v0.1.30: localized one-line next step for a raw failure reason, or "" when none applies. */
  public static String nextAction(String rawError) {
    String key = nextActionKey(rawError);
    return key.isEmpty() ? "" : Lang.t(key);
  }

  /** v0.1.30: next step for a failed record only (null / successful records give ""). */
  public static String nextAction(Record rec) {
    if (rec == null || rec.ok) return "";
    // v0.1.40 감사: 400자 상세를 먼저 본다 — 카드 오류(120자)에서 잘린 분류도 다음 행동을 낳는다.
    return nextAction(recordRaw(rec));
  }

  /**
   * v0.1.40 (PayCal v0.6.7 패리티): 실패 분류 필터에 해당하는 다음 행동 한 문장 — 모든 분류에
   * 문장이 있다(HTTP 403 · HTTP 5xx · 시간 초과 · 오프라인 · 그 밖의 실패). 모르는 키·기본
   * 필터는 빈 문자열.
   */
  public static String categoryNextAction(String category) {
    if (category == null) return "";
    String c = category.trim();
    if (FILTER_HTTP_403.equals(c)) return Lang.t("update_next_http_403");
    if (FILTER_HTTP_5XX.equals(c)) return Lang.t("update_next_5xx");
    if (FILTER_TIMEOUT.equals(c)) return Lang.t("update_next_timeout");
    if (FILTER_OFFLINE.equals(c)) return Lang.t("update_next_offline");
    // v0.1.42 (PayCal · PadFont · PadGuard · PadCTS parity): TLS has its own next step.
    if (FILTER_TLS.equals(c)) return Lang.t("update_next_tls");
    if (FILTER_OTHER.equals(c)) return Lang.t("update_next_other");
    return "";
  }

  // ---------------------------------------------------------------- v0.1.31 collapse · detail · cancel

  /**
   * v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): true when the shown
   * history has at least {@link #MIN_COLLAPSE_RECORDS} (6) valid records and can be collapsed to
   * the newest {@link #COLLAPSED_VISIBLE_RECORDS} (5). Null lists and null records are skipped.
   */
  public static boolean collapsible(List<Record> shown) {
    if (shown == null) return false;
    int n = 0;
    for (Record r : shown) {
      if (r != null && ++n >= MIN_COLLAPSE_RECORDS) return true;
    }
    return false;
  }

  /**
   * v0.1.40: the rows to draw — collapsed ({@code expanded=false}) keeps the newest
   * {@link #COLLAPSED_VISIBLE_RECORDS} (5) valid records, expanded returns every valid record (at
   * most {@link #MAX_RECORDS}). Null lists and null records are skipped. A list shorter than the
   * collapse threshold is always drawn in full by the caller ({@code expanded=true}).
   */
  public static List<Record> visibleRecords(List<Record> shown, boolean expanded) {
    List<Record> out = new ArrayList<>();
    if (shown == null) return java.util.Collections.unmodifiableList(out);
    int limit = expanded ? MAX_RECORDS : COLLAPSED_VISIBLE_RECORDS;
    for (Record r : shown) {
      if (r == null) continue;
      if (out.size() >= limit) break;
      out.add(r);
    }
    return java.util.Collections.unmodifiableList(out);
  }

  /** v0.1.31: the collapse toggle label — 자세히 보기 when collapsed, 접기 when expanded. */
  public static String toggleLabel(boolean expanded) {
    return Lang.t(expanded ? "update_history_less" : "update_history_more");
  }

  /** v0.1.31: TalkBack description of the collapse toggle — 확인 기록 5건 자세히 보기. */
  public static String toggleA11y(List<Record> shown, boolean expanded) {
    // v0.1.41 감사: 표시 건수를 validCount로 세어 최근 MAX_RECORDS(10)건 창 밖 기록을 세던 문제를 고쳤다.
    return Lang.f("update_history_toggle_a11y", validCount(shown), toggleLabel(expanded));
  }

  // ---------------------------------------------------------------- v0.1.39 record compression · summary

  /**
   * v0.1.39 (PadCTS v1.3.18 · PayCal v0.6.3 · SmoothOS v0.5.8 parity): the update card's two
   * record blocks (check history and download history) fold into one summary line +
   * [기록 펼치기]/[기록 접기] once BOTH hold at least this many valid records.
   */
  public static final int MIN_COMPRESS_RECORDS = 3;

  /** Number of non-null check-history records counted (bounded by {@link #MAX_RECORDS}). */
  public static int validCount(List<Record> shown) {
    int n = 0;
    if (shown != null) {
      for (Record r : shown) {
        if (r == null) continue;
        if (++n >= MAX_RECORDS) break;
      }
    }
    return n;
  }

  /**
   * v0.1.39: true when the check history and the download history BOTH have at least
   * {@link #MIN_COMPRESS_RECORDS} valid records, so the record area can collapse to one line.
   */
  public static boolean recordsCompressible(
      List<Record> checks, List<DownloadHistory.Record> downloads) {
    return validCount(checks) >= MIN_COMPRESS_RECORDS
        && DownloadHistory.validCount(downloads) >= MIN_COMPRESS_RECORDS;
  }

  /**
   * v0.1.39: the one-line summary of the compressed record area —
   * {@code 확인 5건(성공률 60%) · 다운로드 3건(성공률 33%)} (six languages, {@code update_records_summary}).
   * Success means an ok check / an {@code ok} download result; canceled and failed downloads count
   * in the total only. Empty when neither side has a record.
   */
  public static String recordsSummary(
      List<Record> checks, List<DownloadHistory.Record> downloads) {
    int checkTotal = 0;
    int checkOk = 0;
    if (checks != null) {
      for (Record r : checks) {
        if (r == null) continue;
        if (checkTotal >= MAX_RECORDS) break;
        checkTotal++;
        if (r.ok) checkOk++;
      }
    }
    int dlTotal = 0;
    int dlOk = 0;
    if (downloads != null) {
      for (DownloadHistory.Record r : downloads) {
        if (r == null) continue;
        if (dlTotal >= DownloadHistory.MAX_RECORDS) break;
        dlTotal++;
        if (DownloadHistory.RESULT_OK.equals(r.result)) dlOk++;
      }
    }
    if (checkTotal == 0 && dlTotal == 0) return "";
    return Lang.f(
        "update_records_summary",
        checkTotal,
        percentOf(checkOk, checkTotal),
        dlTotal,
        percentOf(dlOk, dlTotal));
  }

  /** Rounded 0..100 percentage; 0 for an empty side. */
  private static int percentOf(int part, int total) {
    if (total <= 0) return 0;
    int pct = (int) Math.round(part * 100.0 / total);
    if (pct < 0) pct = 0;
    if (pct > 100) pct = 100;
    return pct;
  }

  /** v0.1.39: the compressed record area's toggle label — 기록 펼치기 when collapsed, 기록 접기 when open. */
  public static String recordsToggleLabel(boolean expanded) {
    return Lang.t(expanded ? "update_records_less" : "update_records_more");
  }

  /**
   * v0.1.39: TalkBack description of the record-area toggle — {@code 기록 요약, 확인 5건 · 다운로드 3건, 기록 펼치기}.
   */
  public static String recordsToggleA11y(
      List<Record> checks, List<DownloadHistory.Record> downloads, boolean expanded) {
    return Lang.f(
        "update_records_toggle_a11y",
        validCount(checks),
        DownloadHistory.validCount(downloads),
        recordsToggleLabel(expanded));
  }

  /**
   * v0.1.39 (PadCTS v1.3.19 · PayCal v0.6.3 parity): one line of check statistics for the summary
   * dialog — {@code 최근 5건 중 성공 3건 (60%) · 평균 1,200 ms}, or the rate only when no record
   * carries a sane elapsed time. "" for no record.
   */
  public static String checkStatsLine(List<Record> records) {
    if (records == null) return "";
    int total = 0;
    int ok = 0;
    long sum = 0L;
    int timed = 0;
    for (Record r : records) {
      if (r == null) continue;
      if (total >= MAX_RECORDS) break;
      total++;
      if (r.ok) ok++;
      long e = cleanElapsed(r.elapsedMs);
      if (e > 0L) {
        sum += e;
        timed++;
      }
    }
    if (total == 0) return "";
    int pct = percentOf(ok, total);
    if (timed == 0) return Lang.f("update_hist_success_rate", total, ok, pct);
    long avg = Math.round((double) sum / timed);
    if (avg < 0L) avg = 0L;
    return Lang.f(
        "update_summary_check_stats", total, ok, pct, String.format(Locale.ROOT, "%,d", avg));
  }

  /**
   * v0.1.39 (PadCTS v1.3.19 parity): the short label of the newest failed check (first failed
   * record in newest-first order) — its classified reason, or "" when every stored check passed.
   */
  public static String newestFailureLabel(List<Record> records) {
    if (records == null) return "";
    int n = 0;
    for (Record r : records) {
      if (r == null) continue;
      if (n >= MAX_RECORDS) break;
      n++;
      if (r.ok) continue;
      String raw = sanitizeDetail(r.detail);
      if (raw.isEmpty()) raw = sanitizeDetail(r.error);
      String why = reasonLabel(raw);
      return why.isEmpty() ? Lang.t("update_error_unknown") : why;
    }
    return "";
  }

  /**
   * v0.1.39 (PadCTS v1.3.20 · PayCal v0.6.4 parity): the success-rate trend within the
   * check-history window (at most {@link #MAX_RECORDS}) — how the newest check compares with the
   * older ones, e.g. {@code 확인 성공률 추세 · 이전 2건 50% → 최신 1건 100% (상승)}. Empty when
   * fewer than two records.
   */
  public static String checkTrendLine(List<Record> records) {
    List<Record> valid = new ArrayList<>();
    if (records != null) {
      for (Record r : records) {
        if (r == null) continue;
        valid.add(r);
        if (valid.size() >= MAX_RECORDS) break;
      }
    }
    if (valid.size() < 2) return "";
    int newestPct = valid.get(0).ok ? 100 : 0;
    int olderOk = 0;
    for (int i = 1; i < valid.size(); i++) {
      if (valid.get(i).ok) olderOk++;
    }
    int olderTotal = valid.size() - 1;
    int olderPct = percentOf(olderOk, olderTotal);
    String dir =
        newestPct > olderPct
            ? Lang.t("update_trend_up")
            : (newestPct < olderPct ? Lang.t("update_trend_down") : Lang.t("update_trend_same"));
    return Lang.f("update_check_trend", olderTotal, olderPct, newestPct, dir);
  }

  /**
   * v0.1.39 ([기록 요약] dialog, PadCTS v1.3.19 · PayCal v0.6.3 · SmoothOS v0.5.8 parity): both
   * record blocks in one screen — recent success rate · average ms, outcome counts and the newest
   * failure class of the check history and of the download history, each side shown as 없음 when
   * it has no record. v0.1.39: each side with two or more records also carries its success-rate
   * trend line right under the stats line. Pure Java; every value is cleaned to one line. Always
   * non-empty.
   */
  public static String summaryDialogBody(
      List<Record> checks, List<DownloadHistory.Record> downloads) {
    return summaryDialogBody(checks, downloads, null, null);
  }

  /**
   * v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): [기록 요약] 본문에 지금
   * 선택된 확인·다운로드 필터 상태 줄({@code 필터 선택: HTTP 5xx 1})을 각 기록 블록에 더하는
   * 4인자 오버로드. 필터 인자가 null이면 기존 2인자 본문과 같다.
   */
  public static String summaryDialogBody(
      List<Record> checks,
      List<DownloadHistory.Record> downloads,
      String checkFilter,
      String downloadFilter) {
    String none = Lang.t("update_summary_none");
    StringBuilder sb = new StringBuilder();
    String checkStats = checkStatsLine(checks);
    sb.append(Lang.f("update_summary_check_head", checkStats.isEmpty() ? none : checkStats));
    if (!checkStats.isEmpty()) {
      String checkTrend = cleanLine(checkTrendLine(checks));
      if (!checkTrend.isEmpty()) sb.append('\n').append(checkTrend);
      // v0.1.40: 선택한 확인 필터 상태 줄 — 기록이 있을 때만.
      if (checkFilter != null) {
        String fs = cleanLine(filterStateLine(checkFilter, checks));
        if (!fs.isEmpty()) sb.append('\n').append(fs);
      }
      String counts = cleanLine(summaryCountsLine(checks));
      if (!counts.isEmpty()) {
        sb.append('\n').append(Lang.f("update_summary_counts", counts));
      }
      // v0.1.39 (SmoothOS v0.6.1 · PayCal v0.6.6 parity): the check failure-class counts appear
      // only while at least one check failed. v0.1.42 (PadGuard v0.3.15 parity): compact —
      // only classes that actually hold a record (summaryCategoryLine hides zero counts).
      if (failCount(checks) > 0) {
        String checkClasses = cleanLine(summaryCategoryLine(checks));
        if (!checkClasses.isEmpty()) {
          sb.append('\n').append(Lang.f("update_summary_check_classes", checkClasses));
        }
      }
      String fail = cleanLine(newestFailureLabel(checks));
      sb.append('\n')
          .append(Lang.f("update_summary_newest_check_fail", fail.isEmpty() ? none : fail));
    }
    sb.append("\n\n");
    String dlStats = DownloadHistory.statsLine(downloads);
    sb.append(Lang.f("update_summary_dl_head", dlStats.isEmpty() ? none : dlStats));
    if (!dlStats.isEmpty()) {
      String dlTrend = cleanLine(DownloadHistory.trendLine(downloads));
      if (!dlTrend.isEmpty()) sb.append('\n').append(dlTrend);
      // v0.1.40: 선택한 다운로드 필터 상태 줄 — 기록이 있을 때만.
      if (downloadFilter != null) {
        String dfs = cleanLine(DownloadHistory.filterStateLine(downloadFilter, downloads));
        if (!dfs.isEmpty()) sb.append('\n').append(dfs);
      }
      // v0.1.43 (PadGuard v0.3.16 parity): compact counts line — no per-reason breakdown in the
      // summary dialog (the download failure-class line right under it names every class).
      String counts = cleanLine(DownloadHistory.summaryCountsLine(downloads));
      if (!counts.isEmpty()) {
        sb.append('\n').append(Lang.f("update_summary_counts", counts));
      }
      String fail = cleanLine(DownloadHistory.newestFailureLabel(downloads));
      sb.append('\n')
          .append(Lang.f("update_summary_newest_dl_fail", fail.isEmpty() ? none : fail));
      // v0.1.42 (PadGuard v0.3.15 parity): the download failure classes are summarised under
      // the newest-failure line too, compact and only when something failed.
      if (DownloadHistory.failureCount(downloads) > 0) {
        String dlClasses = cleanLine(DownloadHistory.summaryCategoryLine(downloads));
        if (!dlClasses.isEmpty()) {
          sb.append('\n').append(Lang.f("update_summary_dl_classes", dlClasses));
        }
      }
    }
    return sb.toString();
  }

  /**
   * v0.1.42 (PadGuard v0.3.15 · PadCTS v1.3.24 · PadFont v1.3.21 parity): the compact [기록 요약]
   * check failure-class line — only the classes that actually have records, in chip order
   * (e.g. {@code HTTP 5xx 1 · TLS 1}). "" when nothing failed. The zero-padded list stays in
   * {@link #categoryCountsLine} for the [진단 공유] header.
   */
  public static String summaryCategoryLine(List<Record> records) {
    if (failCount(records) == 0) return "";
    StringBuilder sb = new StringBuilder();
    for (String k : CLASS_FILTERS) {
      int n = countFor(k, records);
      if (n <= 0) continue;
      if (sb.length() > 0) sb.append(" \u00b7 ");
      sb.append(filterLabel(k)).append(' ').append(n);
    }
    return sb.toString();
  }

  /**
   * v0.1.42 (PadGuard v0.3.15 parity): one [기록 요약] failure-class shortcut — a check class
   * (downloads=false) or a download class (downloads=true).
   */
  public static final class SummaryShortcut {
    public final boolean downloads;
    public final String filter;

    public SummaryShortcut(boolean downloads, String filter) {
      this.downloads = downloads;
      this.filter = filter;
    }
  }

  /**
   * v0.1.42 (PadGuard v0.3.15 · PadCTS v1.3.24 parity): the [기록 요약] failure-class shortcut
   * buttons within the remaining button budget ({@code max}). Only classes with at least one
   * matching record are offered (chip order). When the budget leaves one slot and both sides
   * have a failure class, the side whose newest failure is more recent goes first (a tie gives
   * the slot to check); with two or more slots both sides get one first, alternating
   * check → download → check …, so a download shortcut is reachable whenever the download
   * history has a failure class. Null/empty histories and max <= 0 give an empty list.
   */
  public static List<SummaryShortcut> summaryFilterShortcuts(
      List<Record> checks,
      List<DownloadHistory.Record> downloads,
      String checkFilter,
      String downloadFilter,
      int max) {
    List<SummaryShortcut> out = new ArrayList<>();
    if (max <= 0) return out;
    List<String> c = new ArrayList<>();
    for (String k : visibleFailureClasses(checks)) {
      if (isClassFilter(k) && countFor(k, checks) > 0) c.add(k);
    }
    List<String> d = new ArrayList<>();
    for (String k : DownloadHistory.visibleFailureClasses(downloads)) {
      if (DownloadHistory.isClassFilter(k) && DownloadHistory.countFor(k, downloads) > 0) d.add(k);
    }
    boolean dlFirst =
        !c.isEmpty()
            && !d.isEmpty()
            && max == 1
            && newestDownloadFailureAt(downloads) > newestCheckFailureAt(checks);
    int ci = 0;
    int di = 0;
    while (out.size() < max && (ci < c.size() || di < d.size())) {
      if (dlFirst) {
        if (di < d.size()) out.add(new SummaryShortcut(true, d.get(di++)));
        else if (ci < c.size()) out.add(new SummaryShortcut(false, c.get(ci++)));
      } else {
        if (ci < c.size()) out.add(new SummaryShortcut(false, c.get(ci++)));
        else if (di < d.size()) out.add(new SummaryShortcut(true, d.get(di++)));
      }
      dlFirst = !dlFirst;
    }
    return out;
  }

  /** v0.1.42: newest failed check record, or null when every check passed / none is stored. */
  public static Record newestFailure(List<Record> records) {
    if (records == null) return null;
    int n = 0;
    for (Record r : records) {
      if (r == null) continue;
      if (n >= MAX_RECORDS) break;
      n++;
      if (!r.ok) return r;
    }
    return null;
  }

  /** v0.1.42: newest failed check record's time, or 0 when there is none. */
  private static long newestCheckFailureAt(List<Record> checks) {
    Record r = newestFailure(checks);
    return r == null ? 0L : r.atMs;
  }

  /** v0.1.42: newest failed (not canceled) download record's time, or 0 when there is none. */
  private static long newestDownloadFailureAt(List<DownloadHistory.Record> downloads) {
    DownloadHistory.Record r = DownloadHistory.newestFailure(downloads);
    return r == null ? 0L : r.atMs;
  }

  /**
   * v0.1.31: failure-detail dialog title — {@code 확인 실패 상세 · HTTP 403 (한도 초과·접근 거부)}
   * when the reason is classified, otherwise the plain {@code 확인 실패 상세}. Never null.
   */
  public static String detailTitle(Record rec) {
    if (rec == null || rec.ok) return Lang.t("update_detail_title_plain");
    // v0.1.40 감사: 400자 상세를 먼저 분류한다(카드 오류에서 잘린 분류도 제목에 나온다).
    String raw = recordRaw(rec);
    if (failureClass(raw) == FAIL_NONE) return Lang.t("update_detail_title_plain");
    String label = reasonLabel(raw);
    if (label.isEmpty()) return Lang.t("update_detail_title_plain");
    return Lang.f("update_detail_title_fail", label);
  }

  /**
   * v0.1.31: the failure-detail dialog body — time (+ elapsed ms), result, the token-masked full
   * failure reason ({@link Record#detail}, fallback {@link Record#error}, up to 400 chars) and the
   * classified next step (offline · HTTP 403 · timeout only). Never null.
   */
  public static String detailMessage(Record rec, String timeText) {
    if (rec == null) return "";
    String t = cleanLine(timeText);
    StringBuilder sb = new StringBuilder();
    sb.append(Lang.t("update_detail_time"))
        .append(" \u00b7 ")
        .append(t.isEmpty() ? Lang.t("update_detail_unknown_time") : t);
    String elapsed = elapsedText(rec.elapsedMs);
    if (!elapsed.isEmpty()) sb.append(" \u00b7 ").append(elapsed);
    sb.append('\n')
        .append(Lang.t("update_detail_result"))
        .append(" \u00b7 ")
        .append(Lang.t(rec.ok ? "update_hist_ok" : "update_hist_fail"));
    if (!rec.ok) {
      String reason = sanitizeDetail(rec.detail);
      if (reason.isEmpty()) reason = sanitizeDetail(rec.error);
      sb.append("\n\n")
          .append(Lang.t("update_detail_reason"))
          .append('\n')
          .append(reason.isEmpty() ? Lang.t("update_detail_no_reason") : reason);
      String raw = recordRaw(rec);
      String cls = failureClass(raw) == FAIL_NONE ? "" : reasonLabel(raw);
      if (!cls.isEmpty()) {
        sb.append("\n\n").append(Lang.t("update_detail_class")).append(" \u00b7 ").append(cls);
      }
      String next = nextAction(rec);
      if (!next.isEmpty()) {
        sb.append("\n\n").append(Lang.t("update_next_title")).append('\n').append(next);
      }
    }
    return sb.toString();
  }

  /**
   * v0.1.31: TalkBack description of a history row — the visible line plus "tap to see the full
   * error reason (and next step)". Empty for null; successful rows keep their plain line.
   */
  public static String detailA11y(Record rec, String timeText) {
    if (rec == null) return "";
    String line = line(rec, timeText);
    if (rec.ok) return line;
    String tail =
        nextAction(rec).isEmpty()
            ? Lang.t("update_detail_open_a11y")
            : Lang.t("update_detail_open_a11y_next");
    return line + ". " + tail;
  }

  /** v0.1.31: the detail dialog's copy button label. */
  public static String detailCopyLabel() {
    return Lang.t("update_detail_copy_btn");
  }

  /** v0.1.31: the detail dialog's close button label. */
  public static String detailCloseLabel() {
    return Lang.t("update_detail_close");
  }

  /** v0.1.31: toast after the detail dialog body was copied to the clipboard. */
  public static String detailCopiedToast() {
    return Lang.t("update_detail_copied_toast");
  }

  /**
   * v0.1.31: elapsed milliseconds between two {@code System.nanoTime()} readings (a monotonic
   * clock — never negative). A backwards step or a value past {@link #MAX_CANCEL_MS} reads as 0.
   */
  public static long elapsedSince(long startNanos, long endNanos) {
    long ns = endNanos - startNanos;
    if (ns <= 0L) return 0L;
    long ms = ns / 1000000L;
    return ms > 0L && ms <= MAX_CANCEL_MS ? ms : 0L;
  }

  /** v0.1.31: a plausible cancel elapsed time — strictly positive and at most MAX_CANCEL_MS, else 0. */
  public static long cleanCancelMs(long ms) {
    return ms > 0L && ms <= MAX_CANCEL_MS ? ms : 0L;
  }

  /** v0.1.31: the fresh cancel state line shown while the worker finishes — 취소하는 중… */
  public static String cancelLine() {
    return Lang.t("update_download_canceling_short");
  }

  /** v0.1.31: no cancel was requested (or the download failed for another reason). */
  public static final int CANCEL_NONE = 0;
  /** v0.1.31: the cancel reached the worker and the download ended as interrupted. */
  public static final int CANCEL_DONE = 1;
  /** v0.1.31: cancel was requested but the download had already completed — no install screen. */
  public static final int CANCEL_TOO_LATE = 2;

  /**
   * v0.1.31 (PayCal v0.5.8 parity): the outcome of a cancel request and the download result —
   * {@link #CANCEL_NONE} when no cancel was requested (or the download failed for another
   * reason), {@link #CANCEL_TOO_LATE} when cancel was requested but the download still succeeded
   * (the install screen must NOT open by itself), {@link #CANCEL_DONE} when the download ended as
   * interrupted.
   */
  public static int cancelOutcome(boolean cancelRequested, boolean ok, boolean interrupted) {
    if (!cancelRequested) return CANCEL_NONE;
    if (ok) return CANCEL_TOO_LATE;
    return interrupted ? CANCEL_DONE : CANCEL_NONE;
  }

  /**
   * v0.1.31: the notice after a cancel actually stopped the download — {@code 업데이트 다운로드를
   * 취소했어요 (124 ms)}; the elapsed part is omitted when unknown (0).
   */
  public static String cancelDoneLine(long cancelMs) {
    long ms = cleanCancelMs(cancelMs);
    return ms > 0L ? Lang.f("update_download_canceled_ms", ms) : Lang.t("update_download_canceled");
  }

  /** v0.1.31: notice when the cancel came too late and the verified APK was kept (no auto install). */
  public static String cancelTooLateLine() {
    return Lang.t("update_download_cancel_too_late");
  }

  /** v0.1.31: the last cancel's elapsed time for the diagnostics line — {@code 124ms}, or "" when unknown. */
  public static String cancelElapsedText(long cancelMs) {
    long ms = cleanCancelMs(cancelMs);
    return ms > 0L ? ms + "ms" : "";
  }

  /**
   * v0.1.30 (PadCTS v1.3.8 · PayCal v0.5.2 cross-patch): one localized summary line of the stored
   * records — success/failure counts plus how many times each failure reason occurred, e.g.
   * {@code 성공 1 · 실패 2 · HTTP 403 (한도 초과·접근 거부) ×1, 오프라인 ×1}. Reasons keep their
   * first-seen order. Empty when there is no valid record. Never null.
   */
  public static String summaryLine(List<Record> records) {
    if (records == null || records.isEmpty()) return "";
    int ok = 0;
    int fail = 0;
    int seen = 0;
    Map<String, Integer> reasons = new LinkedHashMap<>();
    for (Record r : records) {
      if (r == null) continue;
      if (seen >= MAX_RECORDS) break;
      seen++;
      if (r.ok) {
        ok++;
        continue;
      }
      fail++;
      String raw = recordRaw(r);
      if (raw.isEmpty()) continue;
      String why = reasonLabel(raw);
      if (why.isEmpty()) continue;
      Integer prev = reasons.get(why);
      reasons.put(why, prev == null ? 1 : prev + 1);
    }
    if (ok + fail == 0) return "";
    StringBuilder sb = new StringBuilder(Lang.f("update_hist_summary", ok, fail));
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

  /**
   * v0.1.43 (PadGuard v0.3.16 패리티 — [기록 요약] 줄 나눔 최적화): the compact check counts line
   * for the [기록 요약] dialog — {@code 성공 3 · 실패 2} without the per-reason breakdown. The
   * failure-class line already names every class, so repeating long reason labels only padded
   * the summary. The card and the share text keep {@link #summaryLine(List)}. "" when there is
   * no valid record.
   */
  public static String summaryCountsLine(List<Record> records) {
    if (records == null || records.isEmpty()) return "";
    int ok = 0;
    int fail = 0;
    int seen = 0;
    for (Record r : records) {
      if (r == null) continue;
      if (seen >= MAX_RECORDS) break;
      seen++;
      if (r.ok) {
        ok++;
      } else {
        fail++;
      }
    }
    if (ok + fail == 0) return "";
    return Lang.f("update_hist_summary", ok, fail);
  }

  /**
   * v0.1.30 (NextStop v0.1.30 · PadCTS v1.3.10 cross-patch): recent success-rate line — {@code
   * 최근 3건 중 성공 2건 (67%)} over the newest {@link #MAX_RECORDS} valid records. Null records
   * are skipped; the percentage is rounded to an integer and clamped to 0..100. Empty when there
   * is no record.
   */
  public static String recentSuccessLine(List<Record> records) {
    if (records == null) return "";
    int total = 0;
    int ok = 0;
    for (Record r : records) {
      if (r == null) continue;
      if (total >= MAX_RECORDS) break;
      total++;
      if (r.ok) ok++;
    }
    if (total == 0) return "";
    int pct = (int) Math.round(ok * 100.0 / total);
    if (pct < 0) pct = 0;
    if (pct > 100) pct = 100;
    return Lang.f("update_hist_success_rate", total, ok, pct);
  }

  /**
   * v0.1.30 cross-patch (PadCTS v1.3.11 · PayCal v0.5.6): the one-line check summary put in the
   * diagnostics body as the "확인 요약" line — counted chips plus the recent success rate:
   * {@code 전체 5 · 성공 3 · 실패 2 · 최근 5건 중 성공 3건 (60%)}. Null records are skipped and only
   * the newest {@link #MAX_RECORDS} are counted (the same range for chips and rate). Empty when
   * there is no valid record.
   */
  public static String historySummary(List<Record> records) {
    if (records == null) return "";
    List<Record> top = new ArrayList<>();
    for (Record r : records) {
      if (r == null) continue;
      top.add(r);
      if (top.size() >= MAX_RECORDS) break;
    }
    if (top.isEmpty()) return "";
    return filterChipLabel(FILTER_ALL, top) + " \u00b7 " + filterChipLabel(FILTER_SUCCESS, top)
        + " \u00b7 " + filterChipLabel(FILTER_FAILURE, top) + " \u00b7 " + recentSuccessLine(top);
  }

  // ---------------------------------------------------------------- v0.1.30 filter chips

  /** v0.1.30: an unknown filter value (null included) is treated as 전체. */
  public static String normalizeFilter(String filter) {
    if (filter == null) return FILTER_ALL;
    String v = filter.trim();
    // v0.1.43 audit (PadCTS v1.3.26 · PadFont v1.3.21 parity): reject an over-long value before
    // comparing it against the filter keys instead of scanning a huge trimmed string on every render.
    if (v.isEmpty() || v.length() > MAX_FILTER_CHARS) return FILTER_ALL;
    if (FILTER_FAILURE.equals(v)) return FILTER_FAILURE;
    for (String k : FILTER_KEYS) if (k.equals(v)) return k;
    return FILTER_ALL;
  }

  /** v0.1.39: true only for a value the app stores — one of the seven precise keys or the legacy 실패 key. */
  public static boolean isKnownFilter(String filter) {
    if (filter == null) return false;
    String v = filter.trim();
    if (FILTER_FAILURE.equals(v)) return true;
    for (String k : FILTER_KEYS) if (k.equals(v)) return true;
    return false;
  }

  /** v0.1.41 (SmoothOS v0.6.3 parity): true only for one of the five failure-class chip keys. */
  public static boolean isClassFilter(String filter) {
    if (filter == null) return false;
    String v = filter.trim();
    for (String k : CLASS_FILTERS) if (k.equals(v)) return true;
    return false;
  }

  /**
   * v0.1.41 (SmoothOS v0.6.3 parity): the filter chip to select after a tap — tapping the
   * already-selected failure-class chip clears it back to 전체, any other tap selects the tapped
   * chip as it is (전체 · 성공 · 실패 keep their own plain selection).
   */
  public static String toggleSelection(String current, String tapped) {
    String cur = normalizeFilter(current);
    String t = normalizeFilter(tapped);
    if (isClassFilter(t) && t.equals(cur)) return FILTER_ALL;
    return t;
  }

  /** v0.1.41: true when the stored value itself is one exact valid filter key within the length cap. */
  public static boolean isValidFilter(String raw) {
    if (raw == null) return false;
    String s = raw;
    if (s.isEmpty() || s.length() > MAX_FILTER_CHARS) return false;
    if (FILTER_FAILURE.equals(s)) return true;
    for (String k : FILTER_KEYS) if (k.equals(s)) return true;
    return false;
  }

  /** v0.1.41: a stored filter value as it is when valid, else "" (never trims — migration does). */
  public static String sanitizeStoredFilter(String raw) {
    return isValidFilter(raw) ? raw : "";
  }

  /**
   * v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 · PadFont v1.3.21 parity): start-up hygiene
   * decision for one stored check filter from SharedPreferences — the exact valid key stays, a
   * padded value whose trimmed text is a valid key ({@code " http5xx "}) is migrated to the
   * trimmed key once, and anything else (non-String, unknown, over-long) returns "" so the caller
   * removes the pref instead of keeping garbage.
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
   * v0.1.41 (SmoothOS v0.6.3 parity): one line of the waiting APK's archive metadata —
   * {@code versionCode 51 · minSdk 28}. Unknown (0) parts are omitted ("" when neither is
   * known); absurd values clamp.
   */
  public static String pendingMetaLine(long versionCode, int minSdk) {
    StringBuilder b = new StringBuilder();
    if (versionCode > 0L) b.append("versionCode ").append(Math.min(versionCode, 9_999_999_999L));
    if (minSdk > 0) {
      if (b.length() > 0) b.append(" \u00b7 ");
      b.append("minSdk ").append(Math.min(minSdk, 999));
    }
    return b.toString();
  }

  /**
   * v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): the advance notice for the waiting APK
   * when its manifest metadata says the install cannot help or cannot run on this device — the
   * APK's minSdk is higher than the device SDK, or its versionCode equals the installed app's
   * (installing changes nothing). "" when both are fine or unknown (0), so a missing value never
   * raises a false alarm. The minSdk notice wins when both apply.
   */
  public static String pendingCompatNotice(
      int minSdk, long versionCode, int deviceSdk, long installedVersionCode) {
    if (minSdk > 0 && deviceSdk > 0 && minSdk > deviceSdk) {
      return Lang.f("update_pending_warn_minsdk", Math.min(minSdk, 999), Math.min(deviceSdk, 999));
    }
    if (versionCode > 0L && installedVersionCode > 0L && versionCode == installedVersionCode) {
      return Lang.f("update_pending_warn_same", Math.min(versionCode, 9_999_999_999L));
    }
    return "";
  }

  /** v0.1.30: localized filter name only — 전체 · 성공 · 실패 · HTTP 403 · HTTP 5xx · 시간 초과 · 오프라인 · 그 밖의 실패. */
  public static String filterLabel(String filter) {
    String f = normalizeFilter(filter);
    if (FILTER_SUCCESS.equals(f)) return Lang.t("update_hist_ok");
    if (FILTER_FAILURE.equals(f)) return Lang.t("update_hist_fail");
    if (FILTER_HTTP_403.equals(f)) return Lang.t("update_dl_class_http_403");
    if (FILTER_HTTP_5XX.equals(f)) return Lang.t("update_dl_class_http_5xx");
    if (FILTER_TIMEOUT.equals(f)) return Lang.t("update_dl_class_timeout");
    if (FILTER_OFFLINE.equals(f)) return Lang.t("update_class_offline");
    if (FILTER_TLS.equals(f)) return Lang.t("update_dl_class_tls");
    if (FILTER_OTHER.equals(f)) return Lang.t("update_dl_class_other");
    return Lang.t("update_filter_all");
  }

  /** v0.1.30: number of successful records (null entries skipped, newest {@link #MAX_RECORDS} only). */
  public static int okCount(List<Record> source) {
    int n = 0;
    int seen = 0;
    if (source == null) return n;
    for (Record r : source) {
      if (r == null) continue;
      if (seen >= MAX_RECORDS) break;
      seen++;
      if (r.ok) n++;
    }
    return n;
  }

  /** v0.1.30: number of failed records (null entries skipped, newest {@link #MAX_RECORDS} only). */
  public static int failCount(List<Record> source) {
    int n = 0;
    int seen = 0;
    if (source == null) return n;
    for (Record r : source) {
      if (r == null) continue;
      if (seen >= MAX_RECORDS) break;
      seen++;
      if (!r.ok) n++;
    }
    return n;
  }

  /**
   * v0.1.39 (SmoothOS v0.6.1 parity): the failure-class key of one failed check record —
   * {@link #FILTER_HTTP_403} · {@link #FILTER_HTTP_5XX} · {@link #FILTER_TIMEOUT} ·
   * {@link #FILTER_OFFLINE} · {@link #FILTER_OTHER}, or "" for a successful (or null) record. Every
   * failed check lands in exactly one class: TLS · format · redirect · non-403 4xx · unknown read as
   * {@link #FILTER_OTHER}. HTTP is checked before timeout (so {@code HTTP 503 / connect timed out}
   * is HTTP 5xx). The card error wins; a record with only a detail uses the detail.
   */
  public static String failureClassOf(Record rec) {
    if (rec == null || rec.ok) return "";
    // v0.1.39 audit: the full 400-char detail wins over the 120-char card error, so an HTTP
    // status squeezed past the card clip is still classified correctly.
    String raw = recordRaw(rec);
    int cls = failureClass(raw);
    int status = httpStatus(raw);
    if (cls == FAIL_HTTP_403 || (cls == FAIL_HTTP && status == 403)) return FILTER_HTTP_403;
    if (cls == FAIL_HTTP && status >= 500 && status <= 599) return FILTER_HTTP_5XX;
    if (cls == FAIL_TIMEOUT) return FILTER_TIMEOUT;
    if (cls == FAIL_OFFLINE) return FILTER_OFFLINE;
    // v0.1.42 (PayCal · PadFont · PadGuard · PadCTS parity): TLS failures have their own class.
    if (cls == FAIL_TLS) return FILTER_TLS;
    return FILTER_OTHER;
  }

  /** v0.1.30: record count for one filter — 전체 / 성공 / 실패 / a failure class (newest window only). */
  public static int countFor(String filter, List<Record> source) {
    String f = normalizeFilter(filter);
    if (FILTER_SUCCESS.equals(f)) return okCount(source);
    if (FILTER_FAILURE.equals(f)) return failCount(source);
    if (FILTER_ALL.equals(f)) return okCount(source) + failCount(source);
    return filter(source, f).size();
  }

  /**
   * v0.1.30: chip label with its count — {@code 전체 3 · 성공 1 · 실패 2 · HTTP 403 1} (six
   * languages). The count is the number of stored records (newest {@link #MAX_RECORDS}) the chip
   * would show.
   */
  public static String filterChipLabel(String filter, List<Record> source) {
    String f = normalizeFilter(filter);
    int n = countFor(f, source);
    if (FILTER_SUCCESS.equals(f)) return Lang.f("update_filter_ok_count", n);
    if (FILTER_FAILURE.equals(f)) return Lang.f("update_filter_fail_count", n);
    if (FILTER_ALL.equals(f)) return Lang.f("update_filter_all_count", n);
    return filterLabel(f) + " " + n;
  }

  /**
   * v0.1.30: the records matching the selected filter in their original newest-first order. Null
   * lists and null records are skipped, an unknown filter is treated as 전체, and only the newest
   * {@link #MAX_RECORDS} valid records are inspected (v0.1.39 window consistency).
   */
  public static List<Record> filter(List<Record> source, String filter) {
    List<Record> out = new ArrayList<>();
    if (source == null) return java.util.Collections.unmodifiableList(out);
    String f = normalizeFilter(filter);
    int seen = 0;
    for (Record r : source) {
      if (r == null) continue;
      if (seen >= MAX_RECORDS) break;
      seen++;
      if (FILTER_SUCCESS.equals(f) && !r.ok) continue;
      if (FILTER_FAILURE.equals(f) && r.ok) continue;
      if (!FILTER_ALL.equals(f) && !FILTER_SUCCESS.equals(f) && !FILTER_FAILURE.equals(f)) {
        if (!f.equals(failureClassOf(r))) continue;
      }
      out.add(r);
    }
    return java.util.Collections.unmodifiableList(out);
  }

  /**
   * v0.1.39 (SmoothOS v0.6.1 parity): the failure-class chips the card draws under the three base
   * chips — only classes that hold at least one record, plus the selected class even when its
   * count is 0; an empty history draws none (no orphan zero-count chip).
   */
  public static List<String> visibleClassFilters(List<Record> records, String selected) {
    List<String> out = new ArrayList<>();
    String current = normalizeFilter(selected);
    if (validCount(records) == 0) return out;
    for (String k : CLASS_FILTERS) {
      if (k.equals(current) || countFor(k, records) > 0) out.add(k);
    }
    return out;
  }

  /**
   * v0.1.40 (PayCal v0.6.7 패리티): 1건 이상 있는 확인 실패 분류만 칩 순서로 돌려준다 — [기록
   * 요약]의 분류 바로가기 버튼에 쓴다(선택된 0건 분류·전체·성공·실패는 제외).
   */
  public static List<String> visibleFailureClasses(List<Record> records) {
    List<String> out = new ArrayList<>();
    if (validCount(records) == 0) return out;
    for (String k : CLASS_FILTERS) {
      if (countFor(k, records) > 0) out.add(k);
    }
    return out;
  }

  /**
   * v0.1.40 (PayCal v0.6.7 패리티): [기록 요약] 다이얼로그의 분류 건수 바로가기 버튼 이름 —
   * {@code 확인 · HTTP 5xx 1}. 확인 기록 칩과 같은 분류 이름·건수 배지를 쓴다.
   */
  public static String filterShortcutLabel(String filter, List<Record> records) {
    String f = normalizeFilter(filter);
    return Lang.f("update_filter_shortcut_check", filterChipLabel(f, records));
  }

  /**
   * v0.1.39 (PayCal v0.6.6 · SmoothOS v0.6.1 parity): the filter actually shown — 전체 · 성공 · 실패
   * keep the user's own choice (성공/실패 may honestly show their empty caption), a failure-class
   * filter whose records have all rotated out of the newest {@link #MAX_RECORDS} falls back to 전체,
   * and with no valid record a restored class filter survives until the first record arrives.
   */
  public static String effectiveFilter(String saved, List<Record> records) {
    String f = normalizeFilter(saved);
    if (FILTER_ALL.equals(f) || FILTER_SUCCESS.equals(f) || FILTER_FAILURE.equals(f)) return f;
    if (validCount(records) == 0) return f;
    return countFor(f, records) > 0 ? f : FILTER_ALL;
  }

  /**
   * v0.1.39: check-history caption — {@code 확인 기록 (최근 3건)} for 전체, or
   * {@code 확인 기록 · HTTP 403 1건 / 전체 10건} while a failure-class filter is selected. The
   * base success/failure chips keep the plain total title.
   */
  public static String filteredTitle(String filter, List<Record> records) {
    String f = normalizeFilter(filter);
    if (FILTER_ALL.equals(f) || FILTER_SUCCESS.equals(f) || FILTER_FAILURE.equals(f)) {
      return Lang.f("update_history_title", validCount(records));
    }
    return Lang.f("update_hist_filtered", filterLabel(f), countFor(f, records), validCount(records));
  }

  /**
   * v0.1.39 (PayCal v0.6.6 · SmoothOS v0.6.1 parity): failure-class counts of the newest
   * {@link #MAX_RECORDS} check records — {@code HTTP 403 1 · HTTP 5xx 1 · 시간 초과 1 · 오프라인 1 ·
   * 그 밖의 실패 1} in chip order, {@code 실패 없음} when every record passed, "" when there is no
   * valid record.
   */
  public static String categoryCountsLine(List<Record> records) {
    List<Record> top = new ArrayList<>();
    if (records != null) {
      for (Record r : records) {
        if (r == null) continue;
        top.add(r);
        if (top.size() >= MAX_RECORDS) break;
      }
    }
    if (top.isEmpty()) return "";
    int failures = 0;
    for (Record r : top) if (!r.ok) failures++;
    if (failures == 0) return Lang.t("update_dl_no_failures");
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < CLASS_FILTERS.length; i++) {
      String k = CLASS_FILTERS[i];
      if (i > 0) sb.append(" \u00b7 ");
      sb.append(filterLabel(k)).append(' ').append(countFor(k, top));
    }
    return sb.toString();
  }

  /** v0.1.39: the [진단 공유] header line of check failure classes — {@code 확인 실패 분류: …}; "" without records. */
  public static String diagShareCheckLine(List<Record> records) {
    String counts = categoryCountsLine(records);
    if (counts.isEmpty()) return "";
    return Lang.f("update_diag_check_classes", counts);
  }

  /**
   * v0.1.30: one localized line shown when the selected filter has no matching record (성공/실패/
   * a failure class); 전체 returns "" because the card draws nothing extra when there is no history.
   */
  public static String emptyFilterText(String filter) {
    String f = normalizeFilter(filter);
    if (FILTER_SUCCESS.equals(f)) return Lang.t("update_filter_empty_ok");
    if (FILTER_FAILURE.equals(f)) return Lang.t("update_filter_empty_fail");
    if (FILTER_ALL.equals(f)) return "";
    return "\u2022 " + Lang.f("update_dl_filter_empty", filterLabel(f));
  }

  /** One safe value line for the card detail / diagnostics (capped first, cleaned, clipped to 200). */
  public static String cleanLine(String raw) {
    if (raw == null) return "";
    String bounded = TextLimits.cut(raw, MAX_RAW_ERROR_CHARS);
    String clean = TextLimits.clean(bounded);
    if (clean.length() > MAX_LINE_CHARS) {
      int end = MAX_LINE_CHARS - 1;
      if (end > 0 && Character.isHighSurrogate(clean.charAt(end - 1))) end--;
      clean = TextLimits.cut(clean, end).trim() + "\u2026";
    }
    return clean;
  }

  /**
   * v0.1.30 audit: the raw failure text shown in the expanded detail and the diagnostics report —
   * cleaned to one safe line and then passed through {@link DiagnosticReport#redactSecrets} so a
   * URL token, auth header or long hex run that slipped into an exception message never reaches
   * the screen, clipboard or a shared message.
   */
  public static String redactDetail(String rawError) {
    String clean = sanitizeError(rawError);
    if (clean.isEmpty()) return "";
    try {
      return cleanLine(DiagnosticReport.redactSecrets(clean));
    } catch (RuntimeException e) {
      return clean;
    }
  }

  /**
   * v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 cross-patch): one download-history row — {@code
   * 성공 · 12-29 21:40 · 275 ms · PadRemote-0.1.39.apk}, {@code 취소 · 12-29 21:40 · 124 ms},
   * {@code 실패 · 12-29 21:40 · 1,003 ms · 저장 공간 부족} or {@code 실패 · 12-29 21:40 · HTTP 503}.
   * The token-masked detail is classified with {@link #reasonLabel(String)} (raw text when no
   * class matches); an empty time yields "". Never null.
   */
  public static String lastDownloadLine(
      String result, String fileName, String detail, String timeText) {
    String r = result == null ? "" : result.trim().toLowerCase(Locale.ROOT);
    String time = cleanLine(timeText);
    if (r.isEmpty() || time.isEmpty()) return "";
    if ("ok".equals(r)) {
      String file = sanitizeError(fileName);
      return Lang.f("update_last_dl_ok", time, file.isEmpty() ? "?" : file);
    }
    if ("canceled".equals(r)) return Lang.f("update_last_dl_canceled", time);
    if ("space".equals(r)) return Lang.f("update_last_dl_space", time);
    if (!"sha".equals(r) && !"failed".equals(r)) return "";
    String why = reasonLabel(sanitizeDetail(detail));
    if (why.isEmpty()) why = Lang.t("update_error_unknown");
    return Lang.f("update_last_dl_failed", time, why);
  }

  /** Local date/time of a check stamp for the report ("2026-12-29 17:40"), or "" when invalid. */
  public static String formatTime(long ms) {
    long at = cleanAt(ms);
    if (at <= 0L) return "";
    try {
      return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(at));
    } catch (RuntimeException e) {
      return "";
    }
  }

  /**
   * v0.1.30 (PayCal v0.5.2 · PadFont v1.3.6 cross-patch): the [진단 복사]/[진단 공유] report — a
   * title line, the app version, the last check, the last successful check and the up to three
   * history lines (with the next step and the redacted raw reason of each failure). Every value
   * goes through {@link #cleanLine} / {@link #redactDetail}, no token or PC address is a
   * parameter, and the whole text is capped at {@link #MAX_REPORT_CHARS} (surrogate safe).
   */
  public static String diagnosticText(
      String appVersion,
      long lastCheckMs,
      boolean lastCheckOk,
      long lastSuccessMs,
      List<Record> records) {
    return diagnosticText(appVersion, lastCheckMs, lastCheckOk, lastSuccessMs, records, "");
  }

  /**
   * v0.1.31: the same report plus the last download cancel's elapsed time ({@link
   * #cancelElapsedText(long)}) as a {@code 다운로드 취소: 124ms} line — an empty value (no cancel
   * recorded) leaves the report identical to the 5-argument form.
   */
  public static String diagnosticText(
      String appVersion,
      long lastCheckMs,
      boolean lastCheckOk,
      long lastSuccessMs,
      List<Record> records,
      String cancelElapsed) {
    return buildDiagnosticText(
        appVersion, lastCheckMs, lastCheckOk, lastSuccessMs, records, cancelElapsed, null);
  }

  /**
   * v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 cross-patch): the same report with the last three
   * structured download records ({@link DownloadHistory}) under their own heading ({@code 다운로드
   * 기록 (최근 3건):}) right after the {@code 다운로드 취소} line. A null or empty list adds
   * nothing (identical to the 6-argument report); the whole report stays capped at {@link
   * #MAX_REPORT_CHARS}.
   */
  public static String diagnosticText(
      String appVersion,
      long lastCheckMs,
      boolean lastCheckOk,
      long lastSuccessMs,
      List<Record> records,
      String cancelElapsed,
      List<DownloadHistory.Record> downloads) {
    return buildDiagnosticText(
        appVersion, lastCheckMs, lastCheckOk, lastSuccessMs, records, cancelElapsed, downloads);
  }

  private static String buildDiagnosticText(
      String appVersion,
      long lastCheckMs,
      boolean lastCheckOk,
      long lastSuccessMs,
      List<Record> records,
      String cancelElapsed,
      List<DownloadHistory.Record> downloads) {
    StringBuilder out = new StringBuilder(256);
    out.append(Lang.t("update_diag_title"));
    String ver = cleanLine(appVersion);
    if (!ver.isEmpty()) out.append('\n').append(Lang.t("update_diag_app")).append(": v").append(ver);
    long last = cleanAt(lastCheckMs);
    String lastLine =
        last > 0L
            ? formatTime(last) + " \u00b7 " + Lang.t(lastCheckOk ? "update_hist_ok" : "update_hist_fail")
            : Lang.t("update_diag_none");
    out.append('\n').append(Lang.t("update_diag_last")).append(": ").append(cleanLine(lastLine));
    long okAt = cleanAt(lastSuccessMs);
    if (okAt <= 0L) okAt = lastSuccessMs(records);
    out.append('\n')
        .append(Lang.t("update_last_success_label"))
        .append(": ")
        .append(okAt > 0L ? formatTime(okAt) : Lang.t("update_diag_none"));
    String cancelText = cleanLine(cancelElapsed);
    if (!cancelText.isEmpty()) {
      out.append('\n').append(Lang.t("update_diag_cancel")).append(": ").append(cancelText);
    }
    // v0.1.39: the recent structured download records (heading + up to three bullet lines).
    List<String> downloadLines = DownloadHistory.reportLines(downloads);
    for (String dlLine : downloadLines) {
      String cleanDl = cleanLine(dlLine);
      if (!cleanDl.isEmpty()) out.append('\n').append(cleanDl);
    }
    // v0.1.39 (PadCTS v1.3.16 clarity · SmoothOS v0.5.6 parity): the one-line download statistics
    // ({@code 최근 3건 중 성공 1건 (33%) · 평균 189 ms}) right after the download-record block.
    String dlStats = DownloadHistory.statsLine(downloads);
    if (!dlStats.isEmpty()) {
      out.append('\n')
          .append(Lang.t("update_diag_dl_stats"))
          .append(": ")
          .append(cleanLine(dlStats));
    }
    // v0.1.39 (PadCTS v1.3.18 · SmoothOS v0.5.8 parity): per-outcome download counts and each
    // failure reason's count as its own line right after the download statistics.
    String dlCounts = DownloadHistory.countsLine(downloads);
    if (!dlCounts.isEmpty()) {
      out.append('\n')
          .append(Lang.t("update_diag_dl_counts"))
          .append(": ")
          .append(cleanLine(dlCounts));
    }
    // v0.1.30 cross-patch: the counted check summary (chips + recent success rate) as one line.
    String checkSummary = historySummary(records);
    if (!checkSummary.isEmpty()) {
      out.append('\n')
          .append(Lang.t("update_diag_summary"))
          .append(": ")
          .append(cleanLine(checkSummary));
    }
    if (records != null && !records.isEmpty()) {
      int shown = 0;
      StringBuilder hist = new StringBuilder();
      for (Record r : records) {
        if (shown >= MAX_RECORDS) break;
        if (r == null) continue;
        String line = cleanLine(line(r, formatTime(r.atMs)));
        if (line.isEmpty()) continue;
        if (hist.length() > 0) hist.append('\n');
        hist.append("\u2022 ").append(line);
        String recRaw = recordRaw(r);
        if (!recRaw.isEmpty()) {
          String next = nextAction(recRaw);
          if (!next.isEmpty()) {
            hist.append('\n').append("  ").append(cleanLine(Lang.f("update_hist_detail_next", next)));
          }
          String raw = redactDetail(r.error);
          if (!raw.isEmpty()) {
            hist.append('\n').append("  ").append(cleanLine(Lang.f("update_hist_detail_raw", raw)));
          }
        }
        shown++;
      }
      if (shown > 0) {
        out.append('\n').append(Lang.f("update_diag_history", shown)).append(":\n").append(hist);
      }
    }
    out.append('\n').append(Lang.t("update_diag_note"));
    return clipReport(out.toString());
  }

  /** Surrogate-safe length cap of the whole diagnostics report ({@link #MAX_REPORT_CHARS}). */
  public static String clipReport(String raw) {
    if (raw == null) return "";
    if (raw.length() <= MAX_REPORT_CHARS) return raw;
    int end = MAX_REPORT_CHARS - 1;
    if (end > 0 && Character.isHighSurrogate(raw.charAt(end - 1))) end--;
    return raw.substring(0, end) + "\u2026";
  }

  /**
   * v0.1.30 (PadCTS v1.3.12 · PayCal v0.5.7 cross-patch): toast when the OS share sheet could not
   * be opened and the clipboard was used instead — exactly {@code 공유 앱이 없어 복사했습니다}
   * (six languages) when the copy worked, or the failure sentence when it did not.
   */
  public static String shareFallbackMessage(boolean copied) {
    return Lang.t(copied ? "share_no_app_copied" : "share_unavailable_failed");
  }

  // ---------------------------------------------------------------- v0.1.30 share template

  /**
   * v0.1.30 (PadCTS v1.3.12 · PayCal v0.5.7 cross-patch): one report line of the filter chip
   * currently selected, with its count — {@code 필터 선택: 전체 5} — or "" when there is no
   * valid record. Every record is still listed in the report whatever chip is chosen; the line
   * only states which chip is selected.
   */
  public static String filterStateLine(String filter, List<Record> records) {
    // v0.1.40 감사: 유효 기록 수도 최근 MAX_RECORDS건 창으로 센다(창 밖 기록만 있을 때 유령 줄 방지).
    if (validCount(records) == 0) return "";
    String f = normalizeFilter(filter);
    return Lang.f("update_filter_state", filterChipLabel(f, records));
  }

  /** v0.1.30: the share subject of the update-card diagnostic report (EXTRA_SUBJECT) — {@code PadRemote v0.1.30 진단}. */
  public static String diagShareSubject(String version) {
    String v = safeShareVersion(version);
    return Lang.f("update_diag_subject", v.isEmpty() ? "?" : v);
  }

  /**
   * v0.1.30: the share body of the update-card diagnostic report — a header line (app version ·
   * 필터 선택: … · summary) above the masked report. "" when the report itself is empty (no
   * empty share). Never null. The [진단 복사] clipboard copy stays the plain report.
   */
  public static String diagShareBody(
      String version, String report, String filter, List<Record> records) {
    return diagShareBody(version, report, filter, records, null, null);
  }

  /**
   * v0.1.39 (PadCTS v1.3.17 · SmoothOS v0.5.2 parity): the same share body with the recent
   * download summary line ({@code 최근 받기 요약: 최근 3건 중 성공 1건 (33%) · 평균 189 ms}) for the
   * currently selected download filter chip appended to the header. A null/empty download
   * history adds nothing, so the 4-argument template stays byte-identical.
   */
  public static String diagShareBody(
      String version,
      String report,
      String filter,
      List<Record> records,
      String downloadFilter,
      List<DownloadHistory.Record> downloadRecords) {
    String rep = report == null ? "" : report.trim();
    if (rep.isEmpty()) return "";
    String v = safeShareVersion(version);
    StringBuilder header =
        new StringBuilder(cleanLine(Lang.f("update_diag_header", v.isEmpty() ? "?" : v)));
    if (records != null) {
      boolean any = false;
      for (Record r : records) {
        if (r != null) {
          any = true;
          break;
        }
      }
      if (any) {
        String fs = filterStateLine(filter, records);
        if (!fs.isEmpty()) header.append(" \u00b7 ").append(cleanLine(fs));
        String sum = summaryLine(records);
        if (!sum.isEmpty()) header.append(" \u00b7 ").append(cleanLine(sum));
      }
    }
    String dlSummary = DownloadHistory.shareSummaryLine(downloadFilter, downloadRecords);
    if (!dlSummary.isEmpty()) header.append(" \u00b7 ").append(cleanLine(dlSummary));
    // v0.1.39 (PayCal v0.6.6 · SmoothOS v0.6.1 parity): the 6-argument share body also carries
    // the check failure-class counts line above the download failure-class + trend line. The
    // 4-argument form stays single-header for older callers.
    String checkClasses =
        downloadFilter == null && downloadRecords == null ? "" : diagShareCheckLine(records);
    if (!checkClasses.isEmpty()) header.append('\n').append(cleanLine(checkClasses));
    // v0.1.39 (PadCTS v1.3.20 · PayCal v0.6.5 parity): a second header line summarises the
    // download failure-class counts and the success-rate trend of the stored download records.
    String dlClasses = diagShareDownloadLine(downloadRecords);
    if (!dlClasses.isEmpty()) header.append('\n').append(cleanLine(dlClasses));
    return header + "\n\n" + rep;
  }

  /**
   * v0.1.39 (PayCal v0.6.6 parity): [기록 비우기] 1회 되돌리기 — 지운 직후 확인 창의 제목.
   */
  public static String clearUndoTitle() {
    return Lang.t("update_clear_undo_title");
  }

  /** v0.1.39: 확인 기록을 지운 직후 [되돌리기] 확인 창의 본문 (0건이면 ""). */
  public static String clearUndoBody(int count) {
    if (count <= 0) return "";
    return Lang.f("update_clear_undo_check_body", count);
  }

  /** v0.1.39: 확인 기록을 되돌린 뒤 토스트 (0건이면 되돌릴 것이 없다는 문장). */
  public static String undoDoneToast(int count) {
    if (count <= 0) return Lang.t("update_undo_missing_toast");
    return Lang.f("update_undo_check_done_toast", count);
  }

  /** v0.1.39: 다운로드 기록을 지운 직후 [되돌리기] 확인 창의 본문 (0건이면 ""). */
  public static String clearDownloadUndoBody(int count) {
    if (count <= 0) return "";
    return Lang.f("update_clear_undo_dl_body", count);
  }

  /** v0.1.39: 다운로드 기록을 되돌린 뒤 토스트 (0건이면 되돌릴 것이 없다는 문장). */
  public static String undoDownloadDoneToast(int count) {
    if (count <= 0) return Lang.t("update_undo_missing_toast");
    return Lang.f("update_undo_dl_done_toast", count);
  }

  /** v0.1.39: the [되돌리기] button label of the one-time undo dialog. */
  public static String undoButtonLabel() {
    return Lang.t("update_undo_btn");
  }

  /**
   * v0.1.39 (PayCal v0.6.5 parity): the second header line of [진단 공유] — the download
   * failure-class counts ({@link DownloadHistory#categoryCountsLine}) followed by the
   * success-rate trend when at least two records exist. Empty when there is no download record.
   */
  public static String diagShareDownloadLine(List<DownloadHistory.Record> downloads) {
    String counts = DownloadHistory.categoryCountsLine(downloads);
    if (counts.isEmpty()) return "";
    String line = Lang.f("update_diag_dl_classes", counts);
    String trend = DownloadHistory.trendLine(downloads);
    if (!trend.isEmpty()) line += " \u00b7 " + trend;
    return line;
  }

  /** A clean, short version string for the share subject/header (never raw stored text). */
  private static String safeShareVersion(String version) {
    if (version == null) return "";
    String v = cleanLine(version.trim());
    if (v.length() > 24) {
      int end = 23;
      if (end > 0 && Character.isHighSurrogate(v.charAt(end - 1))) end--;
      v = v.substring(0, end).trim();
    }
    return v;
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
      // v0.1.30: optional elapsed ms — wrong types, non-positive, fractional or over-cap values
      // read as 0 (no elapsed shown); old records without "ms" stay valid.
      // v0.1.39: strict integer literal (DownloadHistory.wholeElapsed) — an exponent like 1e3 is no
      // longer converted into a bogus duration on this sibling parse path either.
      long elapsedMs = DownloadHistory.wholeElapsed(m.get("ms"));
      // v0.1.31: the optional full failure detail (string only, cleaned + token-masked); an old
      // record without "detail" or with a wrong-typed value falls back to the card error.
      Object detailVal = m.get("detail");
      String detail = !ok && detailVal instanceof String ? sanitizeDetail((String) detailVal) : "";
      out.add(new Record(ok, at, err, elapsedMs, ok ? "" : detail));
    }
    return out;
  }

  /** An integral JSON number inside the sane time range, or -1 (booleans, strings, NaN/Infinity refused). */
  static long wholeNumber(Object v) {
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
    return append(raw, ok, atMs, error, 0L);
  }

  /**
   * v0.1.30: the same append with the check's elapsed time in milliseconds (stored as "ms" only
   * when sane and positive, so an old value stays byte-compatible).
   */
  public static String append(
      String raw, boolean ok, long atMs, String error, long elapsedMs) {
    List<Record> prev = parse(raw);
    List<Record> all = new ArrayList<>(MAX_RECORDS);
    if (atMs > 0L && atMs <= MAX_TIME_MS) {
      all.add(
          new Record(
              ok, atMs, ok ? "" : sanitizeError(error), elapsedMs, ok ? "" : sanitizeDetail(error)));
    }
    for (Record r : prev) {
      if (all.size() >= MAX_RECORDS) break;
      if (r != null) all.add(r);
    }
    if (all.isEmpty()) return "";
    String json = serialize(all);
    // v0.1.39 audit (PayCal v0.6.5 parity): ten sanitized records fit in MAX_RAW_CHARS
    // (16,384), but if a hostile value ever overflows it, drop the oldest records instead of
    // writing a value parse() would reject whole on the next read.
    while (json.length() > MAX_RAW_CHARS && all.size() > 1) {
      all.remove(all.size() - 1);
      json = serialize(all);
    }
    return json.length() <= MAX_RAW_CHARS ? json : "";
  }

  /** v0.1.39: one place that serialises the check records as compact JSON. */
  private static String serialize(List<Record> all) {
    StringBuilder b = new StringBuilder("[");
    for (int i = 0; i < all.size(); i++) {
      Record r = all.get(i);
      if (i > 0) b.append(',');
      b.append("{\"ok\":").append(r.ok)
          .append(",\"at\":").append(r.atMs)
          .append(",\"error\":").append(jsonString(r.error));
      if (r.elapsedMs > 0L) b.append(",\"ms\":").append(r.elapsedMs);
      // v0.1.31: the full detail is stored only when it adds something over the card error.
      if (!r.detail.isEmpty() && !r.detail.equals(r.error)) {
        b.append(",\"detail\":").append(jsonString(r.detail));
      }
      b.append('}');
    }
    return b.append(']').toString();
  }

  /** Minimal JSON string literal (only control / quote / backslash need escaping after sanitizeError). */
  static String jsonString(String s) {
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
