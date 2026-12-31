// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java connection/address rules (host, port, token, open-URL policy).
package dev.warage.padremote;

import java.net.URI;
import java.util.Locale;

/**
 * Connection and URL rules for PadRemote, kept free of Android imports so the desktop JVM tests
 * cover the exact normalization the settings screen uses.
 *
 * <ul>
 *   <li>{@link #parsePairingLink(String)} turns what the PC shows on screen — either the bare
 *       {@code http://192.168.0.12:8765/?token=abc…} URL, {@code 192.168.0.12:8765}, or a plain
 *       host — into host / port / token.
 *   <li>{@link #normalizeOpenUrl(String)} is the client side of the "open on PC" policy: only
 *       {@code http://} and {@code https://} URLs pass, a bare domain gets {@code https://}, and
 *       every other scheme ({@code file:}, {@code cmd:}, {@code javascript:}…) is rejected.
 *   <li>{@link #isLanHost(String)} flags private-LAN addresses so the UI can warn when a public
 *       address is entered (the server is meant for a trusted Wi-Fi only).
 * </ul>
 */
public final class RemoteLink {
  private RemoteLink() {}

  /** Parsed connection settings. {@code host} is "" when the input had no usable host. */
  public static final class Target {
    public final String host;
    public final int port;
    public final String token;

    public Target(String host, int port, String token) {
      this.host = host == null ? "" : host;
      this.port = port;
      this.token = token == null ? "" : token;
    }

    public boolean hasHost() {
      return !host.isEmpty();
    }

    /** Base URL the app talks to, e.g. {@code http://192.168.0.12:8765} (IPv6 is bracketed). */
    public String baseUrl() {
      return "http://" + bracketedHost(host) + ":" + port;
    }

    /** The URL the PC displays (and the QR code encodes): base URL plus the token query. */
    public String pairingUrl() {
      return baseUrl() + "/?token=" + token;
    }
  }

  /** Trims and strips an accidental scheme / trailing slashes from a host field. */
  public static String cleanHost(String raw) {
    if (raw == null) return "";
    String h = raw.trim();
    if (h.isEmpty()) return "";
    String lower = h.toLowerCase(Locale.ROOT);
    if (lower.startsWith("http://")) h = h.substring(7);
    else if (lower.startsWith("https://")) h = h.substring(8);
    int slash = h.indexOf('/');
    if (slash >= 0) h = h.substring(0, slash);
    int q = h.indexOf('?');
    if (q >= 0) h = h.substring(0, q);
    h = h.trim();
    if (h.startsWith("[")) {
      // v0.0.4: bracketed IPv6 literal — drop a trailing ":port" (and anything else after "]").
      int close = h.indexOf(']');
      if (close > 0) return h.substring(0, close + 1);
    }
    // A host:port pasted into the host field: split off the port there.
    int colon = h.lastIndexOf(':');
    if (colon > 0 && h.indexOf(':') == colon && isDigits(h.substring(colon + 1))) {
      h = h.substring(0, colon);
    }
    return h;
  }

  /**
   * v0.0.4: host as it must appear in a URL — a raw IPv6 literal gets brackets ({@code "::1"} →
   * {@code "[::1]"}); an already bracketed host or a name/IPv4 is returned as is.
   */
  public static String bracketedHost(String host) {
    if (host == null) return "";
    String h = host.trim();
    if (h.isEmpty() || h.startsWith("[") || h.indexOf(':') < 0) return h;
    return "[" + h + "]";
  }

  /** Port found in a pasted host:port string, or -1. */
  public static int portInHostInput(String raw) {
    if (raw == null) return -1;
    String h = raw.trim();
    String lower = h.toLowerCase(Locale.ROOT);
    if (lower.startsWith("http://")) h = h.substring(7);
    else if (lower.startsWith("https://")) h = h.substring(8);
    int slash = h.indexOf('/');
    if (slash >= 0) h = h.substring(0, slash);
    if (h.startsWith("[")) {
      // v0.0.4: bracketed IPv6 with a port — [::1]:9000 (the old colon split returned -1).
      int close = h.indexOf(']');
      if (close < 0) return -1;
      String rest = h.substring(close + 1).trim();
      if (!rest.startsWith(":") || !isDigits(rest.substring(1)) || rest.length() > 6) return -1;
      int port6 = Integer.parseInt(rest.substring(1));
      return isValidPort(port6) ? port6 : -1;
    }
    int colon = h.lastIndexOf(':');
    if (colon <= 0 || h.indexOf(':') != colon) return -1;
    String p = h.substring(colon + 1);
    if (!isDigits(p) || p.length() > 5) return -1;
    int port = Integer.parseInt(p);
    return port >= 1 && port <= 65535 ? port : -1;
  }

  /** Valid port text → value, else -1. Defaults to {@link RemoteProtocol#DEFAULT_PORT}. */
  public static int parsePort(String raw, int fallback) {
    if (raw == null) return fallback;
    String p = raw.trim();
    if (p.isEmpty()) return fallback;
    if (!isDigits(p) || p.length() > 5) return fallback;
    int port = Integer.parseInt(p);
    return port >= 1 && port <= 65535 ? port : fallback;
  }

  public static boolean isValidPort(int port) {
    return port >= 1 && port <= 65535;
  }

  /** Valid host text: letters, digits, dots, dashes, or a bracketed IPv6 literal; no spaces. */
  public static boolean isValidHost(String host) {
    if (host == null) return false;
    String h = host.trim();
    if (h.isEmpty() || h.length() > 253) return false;
    if (h.indexOf(' ') >= 0 || h.indexOf('/') >= 0 || h.indexOf('\\') >= 0) return false;
    for (int i = 0; i < h.length(); i++) {
      char c = h.charAt(i);
      boolean ok =
          (c >= 'a' && c <= 'z')
              || (c >= 'A' && c <= 'Z')
              || (c >= '0' && c <= '9')
              || c == '.' || c == '-' || c == '_' || c == ':' || c == '[' || c == ']';
      if (!ok) return false;
    }
    return true;
  }

  /** Token text: printable ASCII without whitespace (the server generates URL-safe hex). */
  public static boolean isValidToken(String token) {
    if (token == null) return false;
    String t = token.trim();
    if (t.isEmpty() || t.length() > 256) return false;
    for (int i = 0; i < t.length(); i++) {
      char c = t.charAt(i);
      if (c < 0x21 || c > 0x7e) return false;
    }
    return true;
  }

  /** v0.1.20: pairing-token validation codes (see {@link #tokenProblem(String)}). */
  public static final String TOKEN_OK = "";
  public static final String TOKEN_ERR_EMPTY = "empty";
  public static final String TOKEN_ERR_SHORT_CODE = "short_code";
  public static final String TOKEN_ERR_TOO_SHORT = "too_short";
  public static final String TOKEN_ERR_TOO_LONG = "too_long";
  public static final String TOKEN_ERR_CHARS = "chars";

  /**
   * v0.1.22: true when the text is a short 6-digit one-time pairing code (issued on the PC
   * /setup page). The connection screen then exchanges it for the real token at POST /api/pair
   * instead of using it as the token.
   */
  public static boolean isPairCode(String token) {
    return PairingCode.isCode(token);
  }

  /**
   * v0.1.20 (short 6-digit pairing code review): validates a hand-typed pairing token against the
   * same rule the PC server uses for its saved token — 16..128 characters from {@code A-Za-z0-9
   * -._~} (the server generates 32 lowercase hex characters).
   *
   * <ul>
   *   <li>v0.1.22: an exact 6-digit code is accepted as a <b>pairing code</b> ({@link #TOKEN_OK};
   *       the connection flow exchanges it at POST /api/pair and never saves it as the token).
   *       Any other short numeric value (1–5 or 7–8 digits) still returns
   *       {@link #TOKEN_ERR_SHORT_CODE} with guidance to enter the 6-digit code or the 32-char
   *       token.</li>
   *   <li>The token is handled strictly as text: "012345" keeps its leading zero and is never
   *       parsed as a number.</li>
   * </ul>
   */
  public static String tokenProblem(String token) {
    if (token == null) return TOKEN_ERR_EMPTY;
    String t = token.trim();
    if (t.isEmpty()) return TOKEN_ERR_EMPTY;
    boolean digitsOnly = true;
    boolean ascii = true;
    for (int i = 0; i < t.length(); i++) {
      char c = t.charAt(i);
      if (c < '0' || c > '9') digitsOnly = false;
      if (c < 0x21 || c > 0x7e) ascii = false;
    }
    if (digitsOnly && t.length() == PairingCode.LENGTH) return TOKEN_OK;
    if (digitsOnly && t.length() <= 8) return TOKEN_ERR_SHORT_CODE;
    if (!ascii) return TOKEN_ERR_CHARS;
    for (int i = 0; i < t.length(); i++) {
      char c = t.charAt(i);
      boolean ok =
          (c >= 'a' && c <= 'z')
              || (c >= 'A' && c <= 'Z')
              || (c >= '0' && c <= '9')
              || c == '-'
              || c == '_'
              || c == '.'
              || c == '~';
      if (!ok) return TOKEN_ERR_CHARS;
    }
    if (t.length() < 16) return TOKEN_ERR_TOO_SHORT;
    if (t.length() > 128) return TOKEN_ERR_TOO_LONG;
    return TOKEN_OK;
  }

  /** v0.1.20: Lang key carrying the explicit guidance for a token validation code. */
  public static String tokenErrorKey(String problem) {
    if (TOKEN_ERR_SHORT_CODE.equals(problem)) return "token_err_short_code";
    if (TOKEN_ERR_TOO_SHORT.equals(problem)) return "token_err_too_short";
    if (TOKEN_ERR_TOO_LONG.equals(problem)) return "token_err_too_long";
    if (TOKEN_ERR_CHARS.equals(problem)) return "token_err_chars";
    return "conn_err_token";
  }

  /**
   * Parses the pairing URL or a plain {@code host[:port]} / host string. The token stays empty
   * when the input did not carry one ({@code ?token=…} or {@code #token=…}); the caller keeps the
   * token it already had in that case.
   */
  public static Target parsePairingLink(String input) {
    if (input == null) return new Target("", RemoteProtocol.DEFAULT_PORT, "");
    String s = input.trim();
    String token = "";
    int hash = s.indexOf('#');
    if (hash >= 0) {
      String frag = s.substring(hash + 1);
      s = s.substring(0, hash);
      int eq = frag.indexOf('=');
      if (frag.startsWith("token=") || (eq > 0 && "token".equalsIgnoreCase(frag.substring(0, eq)))) {
        token = eq >= 0 ? frag.substring(eq + 1) : "";
      }
    }
    int q = s.indexOf('?');
    if (q >= 0) {
      String query = s.substring(q + 1);
      s = s.substring(0, q);
      for (String part : query.split("&")) {
        int eq = part.indexOf('=');
        if (eq > 0 && "token".equalsIgnoreCase(part.substring(0, eq))) {
          token = decode(part.substring(eq + 1));
          break;
        }
      }
    }
    String lower = s.toLowerCase(Locale.ROOT);
    if (lower.startsWith("http://")) s = s.substring(7);
    else if (lower.startsWith("https://")) s = s.substring(8);
    int slash = s.indexOf('/');
    if (slash >= 0) s = s.substring(0, slash);
    int port = -1;
    if (s.startsWith("[")) {
      // IPv6 literal [addr]:port
      int close = s.indexOf(']');
      if (close > 0) {
        String rest = s.substring(close + 1);
        s = s.substring(0, close + 1);
        if (rest.startsWith(":")) {
          int p6 = portDigits(rest.substring(1));
          if (p6 > 0) port = p6;
        }
      }
    } else {
      int colon = s.lastIndexOf(':');
      if (colon > 0 && s.indexOf(':') == colon && isDigits(s.substring(colon + 1))) {
        int p4 = portDigits(s.substring(colon + 1));
        if (p4 > 0) port = p4;
        s = s.substring(0, colon);
      }
    }
    String host = s.trim();
    if (!isValidHost(host)) host = "";
    if (port < 0) port = RemoteProtocol.DEFAULT_PORT;
    return new Target(host, port, token);
  }

  /**
   * v1.0.0 audit: an ASCII-digit port text → 1..65535, else -1. At most five digits are read, so
   * a pasted pairing link with a huge port ("http://192.168.0.5:99999999999999999999/") no
   * longer overflows Integer.parseInt and throws NumberFormatException out of
   * {@link #parsePairingLink(String)}; it falls back to the default port like any other
   * out-of-range port (the host part is still kept).
   */
  private static int portDigits(String digits) {
    if (digits == null || digits.isEmpty() || digits.length() > 5 || !isDigits(digits)) return -1;
    int p = Integer.parseInt(digits);
    return isValidPort(p) ? p : -1;
  }

  /** True for loopback and RFC 1918 / link-local / .local LAN hosts. */
  public static boolean isLanHost(String host) {
    if (host == null) return false;
    String h = host.trim().toLowerCase(Locale.ROOT);
    if (h.isEmpty()) return false;
    if ("localhost".equals(h) || h.endsWith(".local") || h.endsWith(".lan")) return true;
    if (h.startsWith("[") && h.endsWith("]")) h = h.substring(1, h.length() - 1);
    if ("::1".equals(h)) return true;
    if (h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) return true;
    String[] p = h.split("\\.");
    if (p.length != 4) return false;
    int[] o = new int[4];
    for (int i = 0; i < 4; i++) {
      if (!isDigits(p[i]) || p[i].length() > 3) return false;
      o[i] = Integer.parseInt(p[i]);
      if (o[i] > 255) return false;
    }
    if (o[0] == 127) return true;
    if (o[0] == 10) return true;
    if (o[0] == 192 && o[1] == 168) return true;
    if (o[0] == 172 && o[1] >= 16 && o[1] <= 31) return true;
    if (o[0] == 169 && o[1] == 254) return true;
    return false;
  }

  /**
   * Normalizes a URL for "open on PC": returns a safe absolute http/https URL, or null when the
   * input is empty, contains control characters / spaces, or uses any other scheme. A bare
   * {@code example.com/path} gets {@code https://} prepended; {@code file:///C:/…},
   * {@code javascript:…}, {@code cmd://…} and {@code data:…} are rejected.
   */
  public static String normalizeOpenUrl(String raw) {
    if (raw == null) return null;
    String s = raw.trim();
    if (s.isEmpty() || s.length() > 4096) return null;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      // v0.0.3: space, C0/C1 controls, invisible format characters (zero-width / bidi) and a
      // backslash (browsers disagree on `http://host\@evil` → userinfo confusion) are refused.
      if (c < 0x20 || c == 0x7f || c == ' ' || c == '\\' || (c >= 0x80 && c <= 0x9f)
          || Character.getType(c) == Character.FORMAT || c == '\u2028' || c == '\u2029') {
        return null;
      }
    }
    // v0.0.5: encoded / double-encoded control, backslash or format characters (``%0a``,
    // ``%250a``, ``%5c``, ``%e2%80%8b``…) are refused. A legitimate ``%20`` space stays allowed.
    if (hasEncodedUnsafe(s)) return null;
    String lower = s.toLowerCase(Locale.ROOT);
    String candidate;
    if (lower.startsWith("http://") || lower.startsWith("https://")) {
      candidate = s;
    } else if (s.contains("://") || hasSchemeColon(s)) {
      // Any other explicit scheme (file:, cmd:, javascript:, data:, smb:…) is refused.
      return null;
    } else if (s.startsWith("//")) {
      candidate = "https:" + s;
    } else {
      candidate = "https://" + s;
    }
    try {
      URI uri = new URI(candidate);
      String scheme = uri.getScheme();
      if (scheme == null) return null;
      String sl = scheme.toLowerCase(Locale.ROOT);
      if (!"http".equals(sl) && !"https".equals(sl)) return null;
      String host = uri.getHost();
      if (host == null || host.isEmpty()) return null;
      // No user-info (http://user@host) and no host that looks like a local executable.
      if (uri.getRawUserInfo() != null) return null;
      if (host.indexOf('%') >= 0) return null; // percent-encoded / malformed host (v0.0.5)
      int port = uri.getPort();
      if (port == 0 || port > 65535) return null;
      return uri.toASCIIString();
    } catch (Exception e) {
      return null;
    }
  }

  /**
   * True when one or more rounds of percent-decoding reveal a control character, backslash or
   * invisible format character (v0.0.5). Decoding happens as UTF-8 so ``%e2%80%8b`` is caught as
   * U+200B; a malformed escape is treated as unsafe. Spaces from ``%20`` are intentionally
   * allowed — they are ordinary in URLs.
   */
  static boolean hasEncodedUnsafe(String s) {
    if (s == null || s.indexOf('%') < 0) return false;
    String current = s;
    for (int round = 0; round < 4; round++) {
      String decoded;
      try {
        decoded = java.net.URLDecoder.decode(current.replace("+", "%2B"), "UTF-8");
      } catch (Exception e) {
        return true;
      }
      for (int i = 0; i < decoded.length(); i++) {
        char c = decoded.charAt(i);
        if (c < 0x20 || c == 0x7f || c == '\\' || (c >= 0x80 && c <= 0x9f)
            || Character.getType(c) == Character.FORMAT || c == '\u2028' || c == '\u2029') {
          return true;
        }
      }
      if (decoded.equals(current)) return false;
      current = decoded;
    }
    return false;
  }

  /** True when text before the first ':' (or '://') looks like an explicit URL scheme. */
  private static boolean hasSchemeColon(String s) {
    int colon = s.indexOf(':');
    if (colon <= 0) return false;
    for (int i = 0; i < colon; i++) {
      char c = s.charAt(i);
      boolean ok =
          (c >= 'a' && c <= 'z')
              || (c >= 'A' && c <= 'Z')
              || (c >= '0' && c <= '9')
              || c == '+' || c == '-' || c == '.';
      if (!ok) return false;
    }
    // "example.com:8080/x" is host:port, not a scheme: a numeric port after a dotted host
    // (or localhost / [IPv6]) is not a scheme. "tel:1234" has no host part before the colon and
    // stays an explicit (rejected) scheme.
    String head = s.substring(0, colon);
    String rest = s.substring(colon + 1);
    boolean hostLike = head.indexOf('.') >= 0 || "localhost".equalsIgnoreCase(head) || head.startsWith("[");
    if (hostLike && !rest.isEmpty() && isDigits(rest.split("/")[0])) return false;
    return true;
  }

  /** The command shown in the app's "copy PC server command" button. */
  public static String serverCommand(int port) {
    int p = isValidPort(port) ? port : RemoteProtocol.DEFAULT_PORT;
    return "py -3 padremote_server.py --port " + p;
  }

  private static boolean isDigits(String s) {
    if (s == null || s.isEmpty()) return false;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c < '0' || c > '9') return false;
    }
    return true;
  }

  private static String decode(String s) {
    try {
      return java.net.URLDecoder.decode(s, "UTF-8");
    } catch (Exception e) {
      return s;
    }
  }
}
