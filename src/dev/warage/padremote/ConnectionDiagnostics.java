// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java plain-text connection diagnostics for the "연결 진단 복사" button (v0.0.8).
package dev.warage.padremote;

import java.util.Map;

/**
 * Builds the short, shareable connection diagnostic block the PC 연결 card copies to the
 * clipboard: app version, PC endpoint, connection state, PC server version and compatibility
 * verdict, status / {@code GET /api/ping} round-trip times and the last success / last attempt
 * times this app recorded.
 *
 * <p><b>Security:</b> the pairing token is deliberately <b>not</b> a parameter of
 * {@link #build} — the only text it can emit about credentials is the fixed phrase "token
 * excluded", so a copied diagnostic can never carry the token even by accident. Free-form
 * values (profile label, host, version, error tag) pass through {@link #oneLine} which strips
 * control characters and line breaks so they cannot forge extra lines of the block.
 *
 * <p>No Android imports: the desktop JVM tests drive the exact formatter in all six languages.
 */
public final class ConnectionDiagnostics {
  private ConnectionDiagnostics() {}

  /** Maximum length kept for a profile label / version token in the copied block. */
  public static final int MAX_FIELD = 64;

  /**
   * Returns the diagnostic text (localized with {@link Lang}).
   *
   * @param appVersion installed PadRemote version (e.g. {@code "0.0.9"})
   * @param profileLabel label of the saved profile matching the endpoint, or {@code ""}
   * @param host the PC host currently in the connection fields
   * @param port the PC port currently in the connection fields
   * @param configured true when the host is valid and a token is present (token itself is not passed)
   * @param connected true when the last status round trip succeeded
   * @param lastErrorTag the last failure tag ({@code timeout}, {@code unauthorized}…), or null
   * @param serverVersion server version reported by {@code /api/ping} or {@code /api/status}
   * @param compatState {@link RemoteProtocol#COMPAT_OK} / {@code COMPAT_OUTDATED} / unknown
   * @param statusRttMs the status round-trip time shown in the badge, or -1 when unknown
   * @param stat the per-PC last connection record (ping RTT + last success / failure times), or null
   * @param nowMs current time in milliseconds for the relative age texts
   */
  public static String build(
      String appVersion,
      String profileLabel,
      String host,
      int port,
      boolean configured,
      boolean connected,
      String lastErrorTag,
      String serverVersion,
      String compatState,
      int statusRttMs,
      ProfileStatus.Entry stat,
      long nowMs) {
    StringBuilder out = new StringBuilder(320);
    out.append(Lang.t("diag_title"));
    out.append('\n').append(Lang.f("diag_app", oneLine(appVersion, 24)));

    String h = oneLine(RemoteLink.cleanHost(host), 253);
    boolean hostOk = RemoteLink.isValidHost(h);
    int p = RemoteLink.isValidPort(port) ? port : RemoteProtocol.DEFAULT_PORT;
    String endpoint = (hostOk ? h : "?") + ":" + p;
    // v0.1.17: fold the free-form label to one line FIRST, then run the shared secret
    // redactor (a profile label can carry "token\n=abc" or a pasted pairing URL).
    String label =
        oneLine(DiagnosticReport.redactSecrets(oneLine(profileLabel, 256)), MAX_FIELD);
    if (!label.isEmpty()) {
      out.append('\n').append(Lang.f("diag_pc", label, endpoint));
    } else {
      out.append('\n').append(Lang.f("diag_pc_nolabel", endpoint));
    }
    if (!configured) {
      out.append('\n').append(Lang.t("diag_not_configured"));
      return out.toString();
    }

    String state;
    if (connected) {
      state = Lang.t("diag_state_connected");
    } else if (lastErrorTag != null && !oneLine(lastErrorTag, 24).isEmpty()) {
      state = Lang.f("diag_state_failed", oneLine(lastErrorTag, 24));
    } else {
      state = Lang.t("diag_state_unknown");
    }
    out.append('\n').append(Lang.f("diag_state", state));

    String ver = ProfileStatus.cleanVersion(serverVersion);
    String compat = oneLine(compatState, 16);
    String compatText;
    if (RemoteProtocol.COMPAT_OK.equals(compat)) {
      compatText = Lang.f("diag_compat_ok", RemoteProtocol.MIN_SERVER_COMPAT);
    } else if (RemoteProtocol.COMPAT_OUTDATED.equals(compat)) {
      compatText = Lang.f("diag_compat_outdated", RemoteProtocol.MIN_SERVER_COMPAT);
    } else {
      compatText = Lang.t("diag_compat_unknown");
    }
    if (ver.isEmpty()) {
      out.append('\n').append(Lang.f("diag_server_none", RemoteProtocol.MIN_SERVER_COMPAT));
    } else {
      out.append('\n').append(Lang.f("diag_server", ver, compatText));
    }

    int pingMs = stat == null ? -1 : stat.rttMs;
    int statusMs = ProfileStatus.clampRtt(statusRttMs);
    if (statusMs >= 0 && pingMs >= 0) {
      out.append('\n').append(Lang.f("diag_rtt_both", statusMs, pingMs));
    } else if (statusMs >= 0) {
      out.append('\n').append(Lang.f("diag_rtt_status", statusMs));
    } else if (pingMs >= 0) {
      out.append('\n').append(Lang.f("diag_rtt_ping", pingMs));
    } else {
      out.append('\n').append(Lang.t("diag_rtt_none"));
    }

    if (stat != null && stat.everConnected()) {
      out.append('\n').append(Lang.f("diag_last_ok", ProfileStatus.ageText(nowMs, stat.lastOkMs)));
    } else {
      out.append('\n').append(Lang.t("diag_last_ok_never"));
    }
    if (stat != null && stat.lastMs > 0L && !stat.isOk()) {
      String tag = stat.tag == null || stat.tag.isEmpty() ? "?" : oneLine(stat.tag, 24);
      out.append('\n').append(Lang.f("diag_last_fail", ProfileStatus.ageText(nowMs, stat.lastMs), tag));
    } else {
      out.append('\n').append(Lang.t("diag_last_fail_none"));
    }
    return out.toString();
  }

  /** Single-line, control-character-free copy of {@code s}, cut to {@code max} chars. */
  static String oneLine(String s, int max) {
    if (s == null || max <= 0) return "";
    StringBuilder b = new StringBuilder(Math.min(s.length(), max) + 2);
    for (int i = 0; i < s.length(); ) {
      if (b.length() >= max) break;
      char c = s.charAt(i);
      // v0.1.5: a surrogate pair (emoji) is kept whole and only when both chars fit in the
      // budget; cutting between them used to leave a lone high surrogate in the copied block.
      if (Character.isHighSurrogate(c)) {
        if (i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
          if (b.length() + 2 > max) break;
          b.append(c).append(s.charAt(i + 1));
          i += 2;
          continue;
        }
        b.append('?'); // a lone surrogate would corrupt the shared diagnostic text
        i++;
        continue;
      }
      if (Character.isLowSurrogate(c)) {
        b.append('?');
        i++;
        continue;
      }
      // v0.1.3: Unicode line/paragraph separators (U+2028, U+2029) are line breaks even though
      // they are not C0/C1 controls — a PC name carrying one used to split the copied block
      // into a forged extra line. They become a space like every other break character.
      if (c == '\n' || c == '\r' || c == '\t' || c < 0x20 || c == 0x7f || (c >= 0x80 && c <= 0x9f)
          || c == '\u2028' || c == '\u2029') {
        b.append(' ');
      } else {
        b.append(c);
      }
      i++;
    }
    return b.toString().trim();
  }
}
