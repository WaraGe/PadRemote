// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java rules for the v0.1.22 short 6-digit one-time pairing code.
package dev.warage.padremote;

import java.util.Map;

/**
 * Short 6-digit one-time pairing code (v0.1.22), shared by the Android connection screen and
 * the desktop JVM tests.
 *
 * <p>The PC server issues the code only on its PC-only {@code /setup} page. It expires after
 * 120 seconds, can be redeemed once and is burned after 5 wrong guesses. The Android app sends
 * the code as text to {@code POST /api/pair} (no token header needed: knowing the live code is
 * the credential) and receives the per-install pairing token on success. The code is handled
 * strictly as text, so {@code "012345"} keeps its leading zero and is never parsed as a number.
 */
public final class PairingCode {
  private PairingCode() {}

  /** Exact number of digits of a pairing code. */
  public static final int LENGTH = 6;

  /** Normalized error tags (mirror the PC server's /api/pair error strings). */
  public static final String ERR_INVALID = "invalid_code";
  public static final String ERR_EXPIRED = "code_expired";
  public static final String ERR_USED = "code_used";
  public static final String ERR_ATTEMPTS = "code_attempts_exceeded";
  public static final String ERR_FORMAT = "invalid_code_format";
  public static final String ERR_UNAVAILABLE = "pairing_unavailable";
  public static final String ERR_RATE_LIMITED = "rate_limited";
  public static final String ERR_NETWORK = "network";
  public static final String ERR_UNKNOWN = "unknown";

  /**
   * True only for a 6-character ASCII-digit text code (surrounding whitespace is ignored).
   * A 6-digit JSON number would have lost a leading zero, so only text is ever accepted; fullwidth
   * digits, 5/7-digit strings and 32-character tokens return false.
   */
  public static boolean isCode(String text) {
    if (text == null) return false;
    String t = text.trim();
    if (t.length() != LENGTH) return false;
    for (int i = 0; i < t.length(); i++) {
      char c = t.charAt(i);
      if (c < '0' || c > '9') return false;
    }
    return true;
  }

  /** Trimmed code text (kept as text — leading zeros are preserved). */
  public static String clean(String raw) {
    return raw == null ? "" : raw.trim();
  }

  /** Result of one POST /api/pair exchange: the pairing token, or a normalized error tag. */
  public static final class Result {
    public final boolean ok;
    public final String token;
    public final String error;
    /** Wrong guesses still allowed for the current code, or -1 when the server did not say. */
    public final int attemptsLeft;

    public Result(boolean ok, String token, String error, int attemptsLeft) {
      this.ok = ok;
      this.token = token == null ? "" : token;
      this.error = error == null ? "" : error;
      this.attemptsLeft = attemptsLeft;
    }
  }

  /**
   * Parses the HTTP reply of {@code POST /api/pair}.
   *
   * <ul>
   *   <li>200 with {@code ok:true} and a usable pairing token (the same token rule the settings
   *       screen applies) → success carrying the token.</li>
   *   <li>403 with a known server error → that error; the wrong-code reply also carries
   *       {@code attemptsLeft}. (The server answers refused codes with 403 rather than 401
   *       because the desktop JVM HttpURLConnection drops the body of a 401 reply to a POST.)</li>
   *   <li>429 → rate limited (the server's failed-auth throttle locked this client out).</li>
   *   <li>404/405 or {@code pairing_unavailable} → the PC server is too old for 6-digit codes.</li>
   *   <li>Transport failure → network.</li>
   * </ul>
   */
  public static Result parse(RemoteProtocol.Reply reply) {
    if (reply == null) return new Result(false, "", ERR_UNKNOWN, -1);
    if (reply.transportError) return new Result(false, "", ERR_NETWORK, -1);
    Map<String, Object> json = reply.json();
    if (reply.code == 200 && RemoteProtocol.bool(json, "ok")) {
      String token = RemoteProtocol.str(json, "token").trim();
      // The reply must carry a real pairing token (the settings screen's token rule) and never
      // another 6-digit code — accepting a code here would loop the pairing exchange.
      if (!isCode(token) && RemoteLink.TOKEN_OK.equals(RemoteLink.tokenProblem(token))) {
        return new Result(true, token, "", 0);
      }
      return new Result(false, "", ERR_UNKNOWN, -1);
    }
    String e = RemoteProtocol.str(json, "error");
    int left = intValue(json, "attemptsLeft", -1);
    if (reply.code == 429) return new Result(false, "", ERR_RATE_LIMITED, -1);
    if (ERR_INVALID.equals(e)) return new Result(false, "", ERR_INVALID, left);
    if (ERR_EXPIRED.equals(e)) return new Result(false, "", ERR_EXPIRED, 0);
    if (ERR_USED.equals(e)) return new Result(false, "", ERR_USED, 0);
    if (ERR_ATTEMPTS.equals(e)) return new Result(false, "", ERR_ATTEMPTS, 0);
    if (ERR_FORMAT.equals(e)) return new Result(false, "", ERR_FORMAT, 0);
    if (ERR_UNAVAILABLE.equals(e) || reply.code == 404 || reply.code == 405) {
      return new Result(false, "", ERR_UNAVAILABLE, 0);
    }
    return new Result(false, "", ERR_UNKNOWN, -1);
  }

  /** Lang key carrying the localized message for a normalized pairing error tag. */
  public static String errorKey(String error) {
    if (ERR_INVALID.equals(error)) return "pair_err_invalid";
    if (ERR_EXPIRED.equals(error)) return "pair_err_expired";
    if (ERR_USED.equals(error)) return "pair_err_used";
    if (ERR_ATTEMPTS.equals(error)) return "pair_err_attempts";
    if (ERR_FORMAT.equals(error)) return "pair_err_format";
    if (ERR_UNAVAILABLE.equals(error)) return "pair_err_old_server";
    if (ERR_RATE_LIMITED.equals(error)) return "pair_err_rate_limited";
    if (ERR_NETWORK.equals(error)) return "pair_err_network";
    return "pair_err_unknown";
  }

  /**
   * Localized inline message for a failed exchange. The wrong-code message carries the remaining
   * attempt count when the server reported one ({@code attemptsLeft >= 0}).
   */
  public static String errorMessage(String error, int attemptsLeft) {
    String key = errorKey(error);
    if (ERR_INVALID.equals(error) && attemptsLeft >= 0) return Lang.f(key, attemptsLeft);
    return Lang.t(key);
  }

  private static int intValue(Map<String, Object> m, String key, int fallback) {
    if (m == null) return fallback;
    Object v = m.get(key);
    if (v instanceof Number) {
      double d = ((Number) v).doubleValue();
      if (!Double.isNaN(d) && !Double.isInfinite(d)) return (int) d;
    }
    return fallback;
  }
}
