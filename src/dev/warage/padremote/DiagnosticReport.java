// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java redacted diagnostic report for the "진단 로그 내보내기" button (v0.1.10).
package dev.warage.padremote;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v0.1.10: a structured, shareable diagnostic report that carries only safe diagnostic facts —
 * app version, server version, ping RTT, last error code, Wi-Fi state, profile count, chip
 * count — and masks everything that could identify the user's network or credentials:
 *
 * <ul>
 *   <li>PEM private key blocks (including a truncated block and PGP), pairing tokens,
 *       {@code ?token=} / {@code &secret=} URL secrets, auth-header values and long token-like
 *       runs are replaced by {@code [REDACTED]}.
 *   <li>The PC host's private IPv4 suffix is masked ({@code 192.168.•.•}) and IPv6 keeps only
 *       its first group ({@code fe80:••••}).
 *   <li>A saved MAC keeps its first three octets only ({@code AA:BB:CC:••:••:••}).
 * </ul>
 *
 * <p>This class has no parameter that accepts a pairing token: the raw token can never enter
 * the report even by accident. Free-form values (label, error tag) are also passed through
 * {@link #redactSecrets} and {@link ConnectionDiagnostics#oneLine} so they cannot forge extra
 * lines or smuggle a secret past the redactor.
 *
 * <p>No Android imports: the desktop JVM tests drive the exact formatter in all six languages.
 */
public final class DiagnosticReport {
  private DiagnosticReport() {}

  /** Report input: plain values only — there is deliberately no token field. */
  public static final class Info {
    public String appVersion = "";
    /** True when the report is produced by the PWA (served by the PC server). */
    public boolean pwa = false;
    public String profileLabel = "";
    public String host = "";
    public int port = RemoteProtocol.DEFAULT_PORT;
    public boolean configured = false;
    public boolean connected = false;
    public String lastErrorTag = "";
    public String serverVersion = "";
    public String compatState = "";
    public int statusRttMs = -1;
    public int pingRttMs = -1;
    /** "", "wifi", "mobile", "none" or "unknown" (localized through report_net_* keys). */
    public String networkState = "";
    public int profileCount = 0;
    public int chipCount = 0;
    /** Raw MAC is accepted here only to be masked by {@link #maskMac(String)}. */
    public String mac = "";
    public long lastOkMs = 0L;
    public long lastFailMs = 0L;
    public long nowMs = 0L;
  }

  private static final Pattern URL_SECRET =
      Pattern.compile("(?i)([?&](?:token|key|secret|auth|password|passwd|pwd)=)([^&#\\s]+)");
  /**
   * v0.1.13: quoted secret key/value pairs. The old rule required the separator right after the
   * key, so a JSON line like {@code {"password":"hunter2"}} — with a closing quote between the
   * key and the colon — was not redacted at all, and {@code cookie} / {@code session_id} were
   * missing from the keyword list. The value may be a double/single-quoted string (escapes kept
   * inside it) or a bare token; a quoted value keeps its quotes around {@code [REDACTED]}.
   *
   * <p>v0.1.14: prefixed secret keys ({@code access_token=}, {@code refresh_token=},
   * {@code client_secret=}, {@code id_token=}, {@code my_password=}, {@code x-api-key},
   * {@code x-session-id}) were missed by the old leading {@code \b}: {@code _} and {@code -} are
   * word characters, so there was no boundary between the prefix and the keyword. The boundary
   * is now the previous character (not {@code [A-Za-z0-9]}) and the key may carry
   * {@code foo_}/{@code foo-} prefixes, kept whole in the output. The separator allows only
   * spaces/tabs around {@code :}/{@code =} so it never swallows the next line.
   */
  /**
   * v0.1.15: lowerCamelCase secret keys ({@code accessToken=}, {@code refreshToken=},
   * {@code clientSecret=}, {@code idToken=}, {@code myPassword=}, {@code sessionId=},
   * {@code xApiKey=}, {@code privateKey=} … including JSON quoted keys).
   *
   * <p>{@link #KEY_VALUE_SECRET} is case-insensitive, so it cannot tell "myToken" from the plain
   * word "mytoken" (existing rule keeps {@code mytoken=5} untouched) and its prefix rule requires
   * {@code _}/{@code -}. This separate case-sensitive rule masks only a key that contains a
   * capitalised secret word (Token / Secret / Password / ApiKey / PrivateKey / SessionId …) after
   * an optional lower prefix, keeps the whole key name, and runs before KEY_VALUE_SECRET. Plain
   * lowercase words ({@code mytoken=5}, {@code privacy key note}, {@code tokenize}) stay as they
   * are. Ported from NextStop's v0.1.16 audit.
   */
  /**
   * v0.1.17: the horizontal blanks a secret key and its separator may be joined by, and that may
   * follow Bearer/Basic — ASCII space/tab plus every Unicode space (NBSP U+00A0, ogham U+1680,
   * U+180E, en/em/thin spaces U+2000–U+200D, narrow NBSP U+202F, medium math space U+205F,
   * ideographic space U+3000, BOM U+FEFF). Line breaks stay out on purpose so a mask never
   * crosses a line in multi-line text; {@link #safeText} folds to one line FIRST and then masks,
   * so "token\n=abc" / "token\u00A0=abc" can no longer dodge the mask. Ported from PadGuard
   * v0.2.2's masking audit.
   */
  private static final String BLANKS =
      " \\t\\u00A0\\u1680\\u180E\\u2000-\\u200D\\u202F\\u205F\\u3000\\uFEFF";
  /**
   * v0.1.17: secret value group — a double/single quoted value (spaces and escaped quotes kept,
   * bounded to avoid backtracking on a hostile paste), an unclosed quote to end of line, or a
   * bare token up to whitespace / comma / semicolon / &.
   */
  private static final String SECRET_VALUE =
      "\"(?:[^\"\\\\]++|\\\\.){0,1024}\"|'(?:[^'\\\\]++|\\\\.){0,1024}'"
          + "|\"[^\\r\\n]*|'[^\\r\\n]*|[^\\s,;&\"']+";
  /**
   * v0.1.17: the secret key core. Besides the old keyword list it accepts:
   *
   * <ul>
   *   <li>a compound key written without a separator when its prefix is an auth word —
   *       {@code accesstoken}, {@code authtoken}, {@code refreshtoken}, {@code clientsecret},
   *       {@code userpassword}, {@code idtoken}, {@code sessiontoken} (lower-case and ALL-CAPS of
   *       the camelCase keys already covered),</li>
   *   <li>digits attached after the secret word ({@code token2}, {@code password1},
   *       {@code access_token2}, {@code apiKey2}) and extra joined segments ({@code access_token_v2},
   *       {@code client_secret_key}, {@code my_password_2}, {@code x-api-key-v2}), plus an array
   *       bracket suffix ({@code token[]}).</li>
   * </ul>
   *
   * Ordinary words still stay untouched: {@code mytoken=5}, {@code MYTOKEN=5}, {@code tokenize},
   * {@code Secretary}, {@code PasswordManager}, {@code SessionIdle}.
   */
  private static final String SECRET_KEY_CORE =
      "(?:access|refresh|auth|oauth|id|api|session|client|user|login|account|service|app"
          + "|device|push|fcm|csrf|xsrf|jwt|sso|bearer|sign|signing|root|admin|db|database"
          + "|master|private|public|shared|security|personal|pass|backup|recovery|sync|local"
          + "|remote|webhook|bot|server|token|password|secret|credential)?"
          + "(?:token|password|passwd|pwd|secret|api[_-]?key|apikey|auth(?:orization)?"
          + "|x-padremote-token|cookie|set-cookie|session[_-]?id|sessionid"
          + "|session(?:[_-]?id)?|private[_-]?key|credential|passphrase)(?:[_-][a-z0-9]+|[0-9]+)*";
  /**
   * v0.1.17: prefix/bare/quoted secret key-value pairs. The key may carry {@code foo_}/{@code foo-}
   * prefixes, a joined auth prefix, digit suffix or extra segments; the separator accepts Unicode
   * horizontal blanks around {@code :}/{@code =} (never a newline); the boundary is "previous
   * character is not [A-Za-z0-9]". A quoted value keeps its quotes around {@code [REDACTED]}.
   */
  private static final Pattern KEY_VALUE_SECRET = Pattern.compile(
      "(?i)(?<![A-Za-z0-9])((?:[a-z0-9]+[_-])*" + SECRET_KEY_CORE + ")"
          + "\\b(?:\\[[0-9a-z_\\-]*\\])?([\"']?[" + BLANKS + "]*[:=][" + BLANKS + "]*)"
          + "(" + SECRET_VALUE + ")");
  /**
   * v0.1.17: case-sensitive lowerCamelCase secret keys ({@code accessToken}, {@code clientSecret},
   * {@code myPassword}, {@code sessionId}, {@code xApiKey}, {@code privateKey} … including PascalCase
   * {@code AccessToken}, {@code XApiKey}, {@code IdToken}, {@code AuthToken}), trailing digits
   * ({@code myAccessToken2}, {@code apiKey2}) and Unicode blanks around the separator
   * ({@code clientSecret\u00A0=}). Runs before KEY_VALUE_SECRET. Ported from PadGuard v0.2.2.
   */
  private static final Pattern CAMEL_SECRET_PAIR = Pattern.compile(
      "(?<![A-Za-z0-9])((?:(?:[A-Za-z][a-zA-Z0-9]*)?(?:Token|Secret|Password|Passwd|ApiKey|apiKey"
          + "|PrivateKey|Credential|Signature|SessionId|SessionID)|sessionId|sessionID|SessionId"
          + "|apiKey)(?:[0-9]+)?)"
          + "\\b([\"']?[" + BLANKS + "]*[:=][" + BLANKS + "]*)"
          + "(" + SECRET_VALUE + ")");
  /**
   * v0.1.13: an HTTP {@code Cookie:} / {@code Set-Cookie:} header carries several name=value
   * pairs on one line ({@code SID=abc; csrftoken=zzz}); masking only the first token left the
   * rest of the line visible, so the whole header value up to the line break is replaced.
   * v0.1.17: blanks/tabs (including Unicode spaces) between Cookie and ':' only — never a newline.
   */
  private static final Pattern COOKIE_HEADER =
      Pattern.compile("(?i)\\b((?:set-)?cookie[" + BLANKS + "]*:[" + BLANKS + "]*)([^\\r\\n]+)");
  /**
   * v0.1.18 audit: an Authorization / Proxy-Authorization header can carry any scheme
   * ({@code Token …}, {@code Digest …}, {@code AWS4-HMAC-SHA256 …}) or a bare credential. The
   * old rules masked only the scheme word (KEY_VALUE_SECRET stopped at the first space), leaving
   * the actual credential on the line. The whole header value up to the line break is replaced,
   * like Cookie.
   */
  private static final Pattern AUTH_HEADER =
      Pattern.compile("(?i)\\b((?:proxy-)?authorization[" + BLANKS + "]*:[" + BLANKS + "]*)([^\\r\\n]+)");
  /** v0.1.17: Bearer/Basic values accept Unicode blanks after the scheme (never a newline). */
  private static final Pattern BEARER =
      Pattern.compile("(?i)\\b(bearer|basic)[" + BLANKS + "]+[A-Za-z0-9._~+/=-]{6,}");
  /**
   * v0.1.12: PEM private key blocks — {@code -----BEGIN [RSA|EC|OPENSSH|ENCRYPTED|PGP … ]PRIVATE KEY-----}
   * up to the matching {@code -----END …PRIVATE KEY-----}. A block whose END line is missing (a
   * paste that was cut) is redacted to the end of the text instead of leaving the base64 key body
   * visible. PGP uses the {@code … PRIVATE KEY BLOCK-----} form; case is ignored.
   */
  private static final Pattern PRIVATE_KEY_BLOCK =
      Pattern.compile(
          "(?i)-----BEGIN [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----[\\s\\S]*?"
              + "(?:-----END [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----|$)");
  private static final Pattern MAC_TEXT = Pattern.compile(
      "(?i)(?<![0-9a-f])(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}(?![0-9a-f])");
  private static final Pattern IPV4_TEXT = Pattern.compile(
      "(?<![0-9.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![0-9.])");
  private static final Pattern HEX_RUN = Pattern.compile("(?i)(?<![0-9a-f])[0-9a-f]{24,}(?![0-9a-f])");
  private static final Pattern JWT_LIKE =
      Pattern.compile("[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}(\\.[A-Za-z0-9_-]{4,})?");
  private static final Pattern TOKEN_RUN = Pattern.compile("[A-Za-z0-9+/=_-]{24,}");

  /**
   * Builds the redacted report. No pairing token is a parameter, so none can appear in the text.
   */
  public static String build(Info info) {
    Info d = info == null ? new Info() : info;
    long now = d.nowMs > 0L ? d.nowMs : System.currentTimeMillis();
    StringBuilder out = new StringBuilder(512);
    out.append(Lang.t("report_title"));

    String app = ConnectionDiagnostics.oneLine(d.appVersion, 24);
    out.append('\n').append(Lang.f("report_app", app, Lang.t(d.pwa ? "report_platform_pwa" : "report_platform_android")));

    String host = RemoteLink.cleanHost(d.host == null ? "" : d.host);
    String maskedHost = host.isEmpty() ? "?" : maskHost(host);
    int port = RemoteLink.isValidPort(d.port) ? d.port : RemoteProtocol.DEFAULT_PORT;
    String endpoint = maskedHost + ":" + port;
    String label = safeText(d.profileLabel, 64);
    if (!label.isEmpty()) {
      out.append('\n').append(Lang.f("report_pc", label, endpoint));
    } else {
      out.append('\n').append(Lang.f("report_pc_nolabel", endpoint));
    }

    String state;
    if (d.connected) {
      state = Lang.t("diag_state_connected");
    } else {
      String tag = ProfileStatus.cleanTag(d.lastErrorTag);
      state = tag.isEmpty()
          ? Lang.t("diag_state_unknown")
          : Lang.f("diag_state_failed", tag);
    }
    out.append('\n').append(Lang.f("report_state", state));

    String ver = ProfileStatus.cleanVersion(d.serverVersion);
    String compat = ConnectionDiagnostics.oneLine(d.compatState, 16);
    String compatText;
    if (RemoteProtocol.COMPAT_OK.equals(compat)) {
      compatText = Lang.f("diag_compat_ok", RemoteProtocol.MIN_SERVER_COMPAT);
    } else if (RemoteProtocol.COMPAT_OUTDATED.equals(compat)) {
      compatText = Lang.f("diag_compat_outdated", RemoteProtocol.MIN_SERVER_COMPAT);
    } else {
      compatText = Lang.t("diag_compat_unknown");
    }
    if (ver.isEmpty()) {
      out.append('\n').append(Lang.t("report_server_none"));
    } else {
      out.append('\n').append(Lang.f("report_server", ver, compatText));
    }

    int statusMs = ProfileStatus.clampRtt(d.statusRttMs);
    int pingMs = ProfileStatus.clampRtt(d.pingRttMs);
    if (statusMs >= 0 && pingMs >= 0) {
      out.append('\n').append(Lang.f("diag_rtt_both", statusMs, pingMs));
    } else if (statusMs >= 0) {
      out.append('\n').append(Lang.f("diag_rtt_status", statusMs));
    } else if (pingMs >= 0) {
      out.append('\n').append(Lang.f("diag_rtt_ping", pingMs));
    } else {
      out.append('\n').append(Lang.t("diag_rtt_none"));
    }

    String err = ProfileStatus.cleanTag(d.lastErrorTag);
    out.append('\n')
        .append(err.isEmpty() ? Lang.t("report_last_error_none") : Lang.f("report_last_error", err));

    out.append('\n').append(ConnectionRecovery.lastConnectedText(now, d.lastOkMs));
    if (d.lastFailMs > 0L && !d.connected) {
      out.append('\n')
          .append(Lang.f("diag_last_fail", ProfileStatus.ageText(now, d.lastFailMs), err.isEmpty() ? "?" : err));
    }

    out.append('\n').append(Lang.f("report_net", networkText(d.networkState)));
    out.append('\n')
        .append(
            Lang.f(
                "report_counts",
                String.valueOf(Math.max(0, d.profileCount)),
                String.valueOf(Math.max(0, d.chipCount))));

    String mac;
    try {
      mac = maskMac(d.mac);
    } catch (RuntimeException e) {
      mac = "";
    }
    out.append('\n').append(mac.isEmpty() ? Lang.t("report_masked_mac_none") : Lang.f("report_masked_mac", mac));
    out.append('\n').append(Lang.t("report_redacted_note"));
    return out.toString();
  }

  private static String safeText(String value, int max) {
    // v0.1.17: fold to one line FIRST, then mask, then apply the field limit. The old order
    // (redact on raw text, fold afterwards) let a line break or Unicode space between a secret
    // key and its '=' ("token\n=abc") dodge the mask and then printed "token =abc" unmasked.
    String raw = value == null ? "" : value;
    String folded = ConnectionDiagnostics.oneLine(raw, Math.max(max, 512));
    return ConnectionDiagnostics.oneLine(redactSecrets(folded), max);
  }

  private static String networkText(String code) {
    String c = code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    if ("wifi".equals(c)) return Lang.t("report_net_wifi");
    if ("mobile".equals(c)) return Lang.t("report_net_mobile");
    if ("none".equals(c)) return Lang.t("report_net_none");
    return Lang.t("report_net_unknown");
  }

  /**
   * Masks a host for a shareable report: an IPv4 keeps its first two octets ({@code 192.168.•.•}),
   * an IPv6 keeps only its first group ({@code fe80:••••}), a host name is kept because it is not
   * a private IP (whitespace / URL parts are stripped).
   */
  public static String maskHost(String host) {
    if (host == null) return "";
    String h = host.trim();
    if (h.isEmpty()) return "";
    // Strip a URL wrapper if a pairing URL slipped in: keep only host[:port].
    int scheme = h.indexOf("://");
    if (scheme >= 0) h = h.substring(scheme + 3);
    int slash = h.indexOf('/');
    if (slash >= 0) h = h.substring(0, slash);
    int q = h.indexOf('?');
    if (q >= 0) h = h.substring(0, q);
    int hash = h.indexOf('#');
    if (hash >= 0) h = h.substring(0, hash);
    int at = h.lastIndexOf('@');
    if (at >= 0) h = h.substring(at + 1);
    if (h.startsWith("[")) {
      int close = h.indexOf(']');
      h = close > 0 ? h.substring(1, close) : h.substring(1);
    } else if (h.indexOf(':') >= 0 && !h.contains("::")) {
      // host:port — drop the port part only when it is all digits.
      int c = h.lastIndexOf(':');
      String tail = h.substring(c + 1);
      if (isDigits(tail)) h = h.substring(0, c);
    }
    if (h.isEmpty()) return "?";
    if (h.indexOf(':') >= 0) {
      // IPv6: keep the first group only.
      String first = h.startsWith(":") ? "" : h.substring(0, h.indexOf(':'));
      return first.isEmpty() ? "••••" : first + ":••••";
    }
    String[] oct = h.split("\\.", -1);
    if (oct.length == 4 && isOctet(oct[0]) && isOctet(oct[1]) && isOctet(oct[2]) && isOctet(oct[3])) {
      return oct[0] + "." + oct[1] + ".•.•";
    }
    // Host name: keep only safe name characters so nothing else can leak.
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < h.length() && b.length() < 253; i++) {
      char c = h.charAt(i);
      if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
          || c == '.' || c == '-' || c == '_') {
        b.append(c);
      }
    }
    return b.length() == 0 ? "?" : b.toString();
  }

  private static boolean isDigits(String s) {
    if (s == null || s.isEmpty() || s.length() > 5) return false;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c < '0' || c > '9') return false;
    }
    return true;
  }

  private static boolean isOctet(String s) {
    if (!isDigits(s) || s.length() > 3) return false;
    return Integer.parseInt(s) <= 255;
  }

  /**
   * Masks a MAC address: keeps the first three octets, replaces the rest with bullets
   * ({@code AA:BB:CC:••:••:••}). Accepts colon / hyphen / dotted / bare forms; anything that is
   * not 12 hex digits becomes {@code ••••}.
   */
  public static String maskMac(String mac) {
    if (mac == null) return "";
    String raw = mac.trim();
    if (raw.isEmpty()) return "";
    // v0.1.11: every character must be a hex digit or a MAC separator (: - . or space) and the
    // total hex digits must be exactly 12. The old loop stopped at 12 digits, so a 13+ hex
    // string (e.g. a token pasted into the MAC field) was truncated and its first 6 digits were
    // shown instead of being masked completely.
    StringBuilder hex = new StringBuilder();
    for (int i = 0; i < raw.length(); i++) {
      char c = raw.charAt(i);
      int d = hexDigit(c);
      if (d >= 0) {
        if (hex.length() < 13) hex.append("0123456789abcdef".charAt(d));
      } else if (c == ':' || c == '-' || c == '.' || c == ' ') {
        continue;
      } else {
        return "••••";
      }
    }
    if (hex.length() != 12) {
      // Not a MAC (e.g. the field holds something strange): mask the whole value.
      return "••••";
    }
    String up = hex.toString().toUpperCase(Locale.ROOT);
    return up.substring(0, 2) + ":" + up.substring(2, 4) + ":" + up.substring(4, 6) + ":••:••:••";
  }

  private static int hexDigit(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
  }

  /**
   * Redacts secrets from free-form text: PEM private key blocks ({@code -----BEGIN … PRIVATE KEY-----}
   * including a truncated block and PGP), {@code ?token=…} / {@code &key=…} URL secrets,
   * {@code token: …} / {@code X-PadRemote-Token: …} header or key/value pairs, {@code Bearer …}
   * values, long hex / token-like runs; and masks every MAC and IPv4 that appears in the text.
   * v0.1.12: unpaired surrogates are dropped first so the redacted text is always valid UTF-16.
   */
  public static String redactSecrets(String text) {
    if (text == null || text.isEmpty()) return "";
    String s = TextLimits.stripLoneSurrogates(text);
    // v0.1.12: PEM private key blocks first (a cut block runs to the end of the text) — before
    // any other rule could nibble at the base64 body and leave part of the key behind.
    s = PRIVATE_KEY_BLOCK.matcher(s).replaceAll("[REDACTED]");
    // Bearer tokens first (before the generic key: value rule would replace only the word "Bearer").
    s = BEARER.matcher(s).replaceAll("$1 [REDACTED]");
    s = URL_SECRET.matcher(s).replaceAll("$1[REDACTED]");
    Matcher cm = COOKIE_HEADER.matcher(s);
    StringBuffer cb = new StringBuffer(s.length() + 16);
    while (cm.find()) {
      cm.appendReplacement(cb, Matcher.quoteReplacement(cm.group(1) + "[REDACTED]"));
    }
    cm.appendTail(cb);
    s = cb.toString();
    // v0.1.18: Authorization / Proxy-Authorization headers (any scheme) up to the line break.
    Matcher am = AUTH_HEADER.matcher(s);
    StringBuffer ab = new StringBuffer(s.length() + 16);
    while (am.find()) {
      am.appendReplacement(ab, Matcher.quoteReplacement(am.group(1) + "[REDACTED]"));
    }
    am.appendTail(ab);
    s = ab.toString();
    // v0.1.15: lowerCamelCase secret keys first (case-sensitive; leaves mytoken=5 / privacy key alone).
    Matcher cs = CAMEL_SECRET_PAIR.matcher(s);
    StringBuffer csb = new StringBuffer(s.length() + 16);
    while (cs.find()) {
      String val = cs.group(3);
      char q = val.length() >= 2 ? val.charAt(0) : 0;
      boolean quoted = (q == '"' || q == '\'') && val.charAt(val.length() - 1) == q;
      String replaced = cs.group(1) + cs.group(2) + (quoted ? q + "[REDACTED]" + q : "[REDACTED]");
      cs.appendReplacement(csb, Matcher.quoteReplacement(replaced));
    }
    cs.appendTail(csb);
    s = csb.toString();
    Matcher km = KEY_VALUE_SECRET.matcher(s);
    StringBuffer kb = new StringBuffer(s.length() + 16);
    while (km.find()) {
      String val = km.group(3);
      char q = val.length() >= 2 ? val.charAt(0) : 0;
      boolean quoted = (q == '"' || q == '\'') && val.charAt(val.length() - 1) == q;
      String replaced = km.group(1) + km.group(2) + (quoted ? q + "[REDACTED]" + q : "[REDACTED]");
      km.appendReplacement(kb, Matcher.quoteReplacement(replaced));
    }
    km.appendTail(kb);
    s = kb.toString();
    s = JWT_LIKE.matcher(s).replaceAll("[REDACTED]");
    s = HEX_RUN.matcher(s).replaceAll("[REDACTED]");
    // Bearer/header names and separator words are safe; redact other long alphanumeric runs only
    // when they look like a token (contain both letters and digits).
    Matcher tm = TOKEN_RUN.matcher(s);
    StringBuffer sb = new StringBuffer(s.length() + 16);
    while (tm.find()) {
      String run = tm.group();
      boolean hasDigit = false;
      boolean hasLetter = false;
      for (int i = 0; i < run.length(); i++) {
        char c = run.charAt(i);
        if (c >= '0' && c <= '9') hasDigit = true;
        else if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) hasLetter = true;
      }
      if (hasDigit && hasLetter && !"REDACTED".equals(run)) {
        tm.appendReplacement(sb, Matcher.quoteReplacement("[REDACTED]"));
      } else {
        tm.appendReplacement(sb, Matcher.quoteReplacement(run));
      }
    }
    tm.appendTail(sb);
    s = sb.toString();

    Matcher mm = MAC_TEXT.matcher(s);
    StringBuffer mb = new StringBuffer(s.length() + 16);
    while (mm.find()) {
      mm.appendReplacement(mb, Matcher.quoteReplacement(maskMac(mm.group())));
    }
    mm.appendTail(mb);
    s = mb.toString();

    Matcher im = IPV4_TEXT.matcher(s);
    StringBuffer ib = new StringBuffer(s.length() + 16);
    while (im.find()) {
      String ip = im.group();
      String[] oct = ip.split("\\.", -1);
      boolean valid = oct.length == 4;
      for (int i = 0; valid && i < 4; i++) valid = isOctet(oct[i]);
      im.appendReplacement(ib, Matcher.quoteReplacement(valid ? maskHost(ip) : ip));
    }
    im.appendTail(ib);
    return ib.toString();
  }
}
