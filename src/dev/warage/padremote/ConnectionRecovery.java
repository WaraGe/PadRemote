// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java last-connection text + one-tap recovery rules (v0.1.10).
package dev.warage.padremote;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

/**
 * v0.1.10: the two connection card helpers shared by Android and the PWA:
 *
 * <ul>
 *   <li>{@link #lastConnectedText} — a clean last-successful-connection stamp ("마지막 연결 ·
 *       오늘 01:20", "마지막 연결 · 어제 23:10", "마지막 연결 · 12월 25일 01:20") or "연결 기록
 *       없음" when this PC never answered.
 *   <li>{@link #planFor} / {@link #decideAfterPing} / {@link #planForStep} — the one-tap recovery
 *       state machine. {@code 원터치 복구} clears the stale transient error and backoff, then
 *       checks {@code /api/ping} and {@code /api/status}; the reply decides the clearest next step:
 *       a rejected token (focus the token field), an unreachable PC (same Wi‑Fi / firewall check,
 *       or Wake-on-LAN when a MAC is saved) or a server error (retry).
 * </ul>
 *
 * <p>No Android imports: the desktop JVM tests drive every branch.
 */
public final class ConnectionRecovery {
  /** No recovery outcome yet (the card shows the plan for the current failure). */
  public static final int STEP_NONE = 0;
  /** The PC rejected the token → check / paste the new token. */
  public static final int STEP_TOKEN = 1;
  /** The PC could not be reached → same Wi‑Fi / firewall (or Wake-on-LAN when a MAC is saved). */
  public static final int STEP_NETWORK = 2;
  /** The PC answered with an error (4xx/5xx/429) → retry in a moment. */
  public static final int STEP_RETRY = 3;
  /** The recovery round trip succeeded. */
  public static final int STEP_OK = 4;

  /** One recovery plan: the outcome step plus localized title/body and the Wake-on-LAN offer. */
  public static final class Plan {
    public final int step;
    public final String title;
    public final String body;
    /** True when the plan offers the "PC 깨우기(WOL)" action (a MAC is saved). */
    public final boolean offerWol;
    /** True when the plan wants the token field focused so a new token can be pasted. */
    public final boolean focusToken;

    Plan(int step, String title, String body, boolean offerWol, boolean focusToken) {
      this.step = step;
      this.title = title == null ? "" : title;
      this.body = body == null ? "" : body;
      this.offerWol = offerWol;
      this.focusToken = focusToken;
    }
  }

  private ConnectionRecovery() {}

  /**
   * Last successful connection as a clean local-time stamp. {@code lastOkMs <= 0} → "연결 기록
   * 없음". The clock and zone are parameters so the desktop tests pin "today" / "yesterday" / an
   * older date in any time zone.
   */
  public static String lastConnectedText(long nowMs, long lastOkMs) {
    return lastConnectedText(nowMs, lastOkMs, null);
  }

  /** Same with an explicit zone (null = device zone). */
  public static String lastConnectedText(long nowMs, long lastOkMs, ZoneId zone) {
    if (lastOkMs <= 0L) return Lang.t("last_conn_none");
    ZoneId z = zone == null ? ZoneId.systemDefault() : zone;
    if (z == null) z = ZoneId.systemDefault();
    try {
      LocalDate today = Instant.ofEpochMilli(Math.max(0L, nowMs)).atZone(z).toLocalDate();
      LocalDate day = Instant.ofEpochMilli(lastOkMs).atZone(z).toLocalDate();
      if (day.equals(today)) {
        return Lang.f("last_conn_today", clockText(lastOkMs, z));
      }
      if (day.equals(today.minusDays(1))) {
        return Lang.f("last_conn_yesterday", clockText(lastOkMs, z));
      }
      String stamp = RemoteBackup.localStamp(lastOkMs);
      if (stamp == null || stamp.isEmpty()) stamp = clockText(lastOkMs, z);
      return Lang.f("last_conn_date", stamp);
    } catch (RuntimeException e) {
      return Lang.t("last_conn_none");
    }
  }

  /** "HH:mm" in {@code zone} for {@code ms} (24h, zero padded). */
  private static String clockText(long ms, ZoneId zone) {
    try {
      java.time.LocalDateTime t =
          Instant.ofEpochMilli(Math.max(0L, ms)).atZone(zone).toLocalDateTime();
      return String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute());
    } catch (RuntimeException e) {
      return "--:--";
    }
  }

  /** Normalized failure tag: unauthorized / timeout / refused / unknown_host / network / http / too_many. */
  public static String normalizeTag(String errorTag) {
    return ProfileStatus.cleanTag(errorTag);
  }

  /**
   * The plan to show for a failed connection (before the user taps 원터치 복구). A rejected token
   * names the token; a transport failure names the same Wi‑Fi / firewall check and offers
   * Wake-on-LAN when a MAC is saved; a server error asks for a retry.
   */
  public static Plan planFor(String errorTag, boolean hasMac) {
    String tag = normalizeTag(errorTag);
    if ("unauthorized".equals(tag)) return tokenPlan();
    if ("http".equals(tag) || "too_many".equals(tag) || tag.startsWith("http_")) return retryPlan();
    return networkPlan(hasMac);
  }

  /** The plan for an explicit step (after a recovery attempt, or STEP_NONE → {@link #planFor}). */
  public static Plan planForStep(int step, String errorTag, boolean hasMac) {
    if (step == STEP_TOKEN) return tokenPlan();
    if (step == STEP_NETWORK) return networkPlan(hasMac);
    if (step == STEP_RETRY) return retryPlan();
    if (step == STEP_OK) return new Plan(STEP_OK, Lang.t("recover_ok_toast"), "", false, false);
    return planFor(errorTag, hasMac);
  }

  private static Plan tokenPlan() {
    return new Plan(
        STEP_TOKEN, Lang.t("recover_step_token_title"), Lang.t("recover_step_token_body"), false, true);
  }

  private static Plan networkPlan(boolean hasMac) {
    if (hasMac) {
      return new Plan(
          STEP_NETWORK, Lang.t("recover_step_wol_title"), Lang.t("recover_step_wol_body"), true, false);
    }
    return new Plan(
        STEP_NETWORK, Lang.t("recover_step_wifi_title"), Lang.t("recover_step_wifi_body"), false, false);
  }

  private static Plan retryPlan() {
    return new Plan(
        STEP_RETRY, Lang.t("recover_step_retry_title"), Lang.t("recover_step_retry_body"), false, false);
  }

  /**
   * Decides the recovery outcome from the status / ping reply the one-tap recovery received.
   *
   * @param ok the status check succeeded
   * @param httpCode the HTTP status code (0 for a transport failure)
   * @param transportError true when no HTTP reply arrived (timeout / refused / network)
   * @param transportTag the transport error tag (timeout / refused / unknown_host / network)
   * @param hasMac a MAC is saved for Wake-on-LAN
   */
  public static int decideAfterPing(
      boolean ok, int httpCode, boolean transportError, String transportTag, boolean hasMac) {
    if (ok) return STEP_OK;
    if (!transportError) {
      if (httpCode == 401) return STEP_TOKEN;
      if (httpCode >= 400) return STEP_RETRY;
    }
    return STEP_NETWORK;
  }

  /** True for a transport failure tag (no HTTP reply). */
  public static boolean isTransportTag(String tag) {
    String t = normalizeTag(tag);
    return "timeout".equals(t) || "refused".equals(t) || "unknown_host".equals(t)
        || "network".equals(t);
  }
}
