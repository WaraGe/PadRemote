// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — v0.1.19 home-screen media widget rules (pure Java, no Android imports).
package dev.warage.padremote;

import java.util.List;

/**
 * Rules for the v0.1.19 Android home-screen media widget (issue #1 comment · Unified Remote
 * "widget &amp; quick actions" benchmark):
 *
 * <ul>
 *   <li>Only the three existing media commands — previous, play/pause, next — are offered
 *       ({@link #MEDIA}); screen lock, shutdown and clipboard are never part of the widget and no
 *       new server command is added.</li>
 *   <li>The widget controls ONE saved PC chosen explicitly in the app ({@link #resolve(String,
 *       List)}); changing the active PC in the app does not change the widget's target, and a
 *       deleted profile / cleared token never falls back to another PC — the widget asks to set
 *       it up again ({@link #STATUS_MISSING}).</li>
 *   <li>An unreachable PC shows "연결 확인 필요" ({@link #STATUS_NEED_CHECK}); a failed tap is a
 *       single attempt and is never queued or resent when the connection comes back.</li>
 * </ul>
 */
public final class HomeWidget {
  private HomeWidget() {}

  /** Broadcast action sent by the widget's three buttons. */
  public static final String ACTION_MEDIA = "dev.warage.padremote.action.WIDGET_MEDIA";
  /** Extra holding the media action ({@code prev} / {@code play_pause} / {@code next}). */
  public static final String EXTRA_MEDIA = "media_action";

  /**
   * v0.1.20: extra on the app-open intent from the 1×1 status widget — MainActivity switches to
   * the connection/settings tab and asks for one fresh status check.
   */
  public static final String EXTRA_OPEN_SETTINGS = "open_settings_from_widget";
  /**
   * v0.1.21: action carried by the 1×1 status widget's settings PendingIntent so MainActivity only
   * treats its own widget tap as the settings shortcut (not any launcher intent that happens to
   * carry the extra).
   */
  public static final String ACTION_OPEN_SETTINGS =
      "dev.warage.padremote.action.WIDGET_OPEN_SETTINGS";
  /**
   * v0.1.21: a stored SENDING / CHECKING state older than this is stale (the widget check can
   * take at most the 8 s connect/read timeout). If the app process was killed mid-request, the
   * widget would otherwise show "확인 중…" / "전송 중…" forever.
   */
  public static final long IN_FLIGHT_STALE_MS = 60_000L;

  /**
   * v0.1.20 status widget codes (stored in prefs as a small int). Same target rules as the media
   * widget: ONE explicitly chosen saved PC, no fallback to another PC, one attempt per check and
   * no retry queue.
   */
  public static final int PING_IDLE = 0;
  public static final int PING_CHECKING = 1;
  public static final int PING_OK = 2;
  public static final int PING_NEED_CHECK = 3;
  public static final int PING_UNSET = 4;
  public static final int PING_MISSING = 5;
  /** Largest round-trip time the 1×1 widget prints (ms); anything longer is clamped. */
  public static final int PING_MAX_MS = 9999;

  /** The only media commands the widget sends, in button order. */
  public static final String[] MEDIA = {"prev", "play_pause", "next"};

  /** Status codes (stored in prefs as a small int). */
  public static final int STATUS_IDLE = 0;
  public static final int STATUS_SENDING = 1;
  public static final int STATUS_SENT = 2;
  public static final int STATUS_NEED_CHECK = 3;
  public static final int STATUS_UNSET = 4;
  public static final int STATUS_MISSING = 5;

  /** True only for the three widget media actions (never lock / shutdown / clipboard). */
  public static boolean isAllowedMedia(String action) {
    if (action == null) return false;
    for (String m : MEDIA) {
      if (m.equals(action)) return true;
    }
    return false;
  }

  /** The whitelisted media request for the widget, or null for anything else. */
  public static RemoteProtocol.Request requestFor(String action) {
    if (!isAllowedMedia(action)) return null;
    return RemoteProtocol.media(action);
  }

  /** A resolved widget target: the chosen profile and the reason ("ok" / "unset" / "missing" / "token"). */
  public static final class Target {
    public final PcProfiles.Profile profile;
    public final String reason;

    Target(PcProfiles.Profile profile, String reason) {
      this.profile = profile;
      this.reason = reason == null ? "unset" : reason;
    }

    /** True when the target exists and can actually be sent to (host, port and token valid). */
    public boolean usable() {
      return profile != null && "ok".equals(reason);
    }

    public String label() {
      return profile == null ? "" : profile.displayLabel();
    }
  }

  /**
   * Resolves the widget's explicitly chosen PC from the saved profiles. Never falls back to any
   * other PC: an empty id is "unset", a removed profile is "missing", and a profile without a
   * usable token is "token".
   */
  public static Target resolve(String targetId, List<PcProfiles.Profile> profiles) {
    if (targetId == null || targetId.trim().isEmpty()) return new Target(null, "unset");
    PcProfiles.Profile p = PcProfiles.findById(profiles, targetId.trim());
    if (p == null) return new Target(null, "missing");
    if (!RemoteLink.isValidHost(p.host)
        || !RemoteLink.isValidPort(p.port)
        || !RemoteLink.isValidToken(p.token)) {
      return new Target(p, "token");
    }
    return new Target(p, "ok");
  }

  /** Status code after a send attempt: an ok reply is SENT, anything else is NEED_CHECK. */
  public static int statusAfter(RemoteProtocol.Reply reply) {
    return reply != null && reply.ok() ? STATUS_SENT : STATUS_NEED_CHECK;
  }

  /** Lang key for a widget status code. */
  public static String statusKey(int status) {
    switch (status) {
      case STATUS_SENDING:
        return "widget_status_sending";
      case STATUS_SENT:
        return "widget_status_sent";
      case STATUS_NEED_CHECK:
        return "widget_status_need_check";
      case STATUS_UNSET:
        return "widget_status_unset";
      case STATUS_MISSING:
        return "widget_status_missing";
      default:
        return "widget_status_idle";
    }
  }

  /** Localized status line text for the widget. */
  public static String statusText(int status) {
    return Lang.t(statusKey(status));
  }

  /** Name shown on the widget: the resolved PC name, or a prompt to pick a PC. */
  public static String targetLabel(Target t) {
    if (t != null && t.usable()) return t.label();
    return Lang.t("widget_target_none");
  }

  /**
   * Status to render for a resolved target: an unusable target always asks to pick / re-set up
   * the PC; otherwise the last stored result (sent / 연결 확인 필요) is kept so the widget state
   * survives a launcher restart.
   */
  /**
   * v0.1.21: identity of the resolved widget PC (profile id + host + port + token digest). A
   * stored widget result is shown only while it still belongs to this exact target; editing the
   * PC's address/token or choosing another PC drops the old "전송됨"/"연결 확인 필요" state.
   */
  public static String targetIdentity(Target t) {
    if (t == null || !t.usable()) return "";
    PcProfiles.Profile p = t.profile;
    String tokenPrint =
        AppUpdater.sha256Hex(
            p.token == null
                ? new byte[0]
                : p.token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    if (tokenPrint.length() > 12) tokenPrint = tokenPrint.substring(0, 12);
    return p.id + "|" + p.host + "|" + p.port + "|" + tokenPrint;
  }

  /** True when a stored in-flight state is stale (no timestamp, clock moved back, or too old). */
  private static boolean staleInFlight(
      int savedStatus, int inFlightStatus, long savedAtMs, long nowMs) {
    if (savedStatus != inFlightStatus) return false;
    if (savedAtMs <= 0L || nowMs <= 0L) return true;
    if (nowMs < savedAtMs) return true;
    return nowMs - savedAtMs > IN_FLIGHT_STALE_MS;
  }

  public static int initialStatus(Target t, int savedStatus) {
    return initialStatus(t, savedStatus, "", 0L, 0L);
  }

  /**
   * v0.1.21: {@link #initialStatus(Target, int)} with the saved target identity and save time.
   * A result saved for a different PC (or a different address/token of it) is dropped to IDLE,
   * and an in-flight SENDING state that is older than {@link #IN_FLIGHT_STALE_MS} (process killed
   * mid-request) is never shown forever.
   */
  public static int initialStatus(
      Target t, int savedStatus, String savedIdentity, long savedAtMs, long nowMs) {
    if (t == null || !t.usable()) {
      if (t != null && ("missing".equals(t.reason) || "token".equals(t.reason))) {
        return STATUS_MISSING;
      }
      return STATUS_UNSET;
    }
    if (savedIdentity != null
        && !savedIdentity.isEmpty()
        && !savedIdentity.equals(targetIdentity(t))) {
      return STATUS_IDLE;
    }
    if (savedStatus == STATUS_SENDING
        && staleInFlight(savedStatus, STATUS_SENDING, savedAtMs, nowMs)) {
      return STATUS_IDLE;
    }
    if (savedStatus == STATUS_SENDING
        || savedStatus == STATUS_SENT
        || savedStatus == STATUS_NEED_CHECK) {
      return savedStatus;
    }
    return STATUS_IDLE;
  }

  /** Status stored when a widget target without a usable token is hit. */
  public static int statusForUnusable(Target t) {
    if (t != null && ("missing".equals(t.reason) || "token".equals(t.reason))) {
      return STATUS_MISSING;
    }
    return STATUS_UNSET;
  }

  // ---------------------------------------------------------------- v0.1.20 1×1 status widget

  /**
   * Round-trip time clamped into 0..{@link #PING_MAX_MS} ms. A negative measurement (clock skew)
   * becomes 0 and an absurdly long one stops at the cap instead of printing a giant number.
   */
  public static int pingMs(long elapsedMs) {
    if (elapsedMs <= 0L) return 0;
    if (elapsedMs > PING_MAX_MS) return PING_MAX_MS;
    return (int) elapsedMs;
  }

  /**
   * Status-widget code after one {@code /api/status} attempt: an ok reply with a successful HTTP
   * status is {@link #PING_OK}; anything else (timeout, refused, 401, non-JSON error) is
   * {@link #PING_NEED_CHECK}. Never queued or retried — the next attempt is the next tap.
   */
  public static int pingStatusAfter(RemoteProtocol.Reply reply) {
    return reply != null && reply.ok() && reply.code == 200 ? PING_OK : PING_NEED_CHECK;
  }

  /** Localized ping text {@code "12 ms"} for a measured value, or "" when out of range. */
  public static String pingText(int ms) {
    if (ms < 0 || ms > PING_MAX_MS) return "";
    return Lang.f("status_widget_ms", String.valueOf(ms));
  }

  /** Lang key for a status-widget code. */
  public static String pingStatusKey(int status) {
    switch (status) {
      case PING_CHECKING:
        return "status_widget_checking";
      case PING_OK:
        return "status_widget_ms";
      case PING_NEED_CHECK:
        return "widget_status_need_check";
      case PING_UNSET:
        return "widget_status_unset";
      case PING_MISSING:
        return "widget_status_missing";
      default:
        return "status_widget_idle";
    }
  }

  /**
   * What the 1×1 status widget prints: the ping text when the last check succeeded, otherwise the
   * localized state ("연결 확인 필요" / "탭해서 확인" / pick / set-up-again prompt).
   */
  public static String pingStatusText(int status, int ms) {
    if (status == PING_OK) {
      String t = pingText(ms);
      if (!t.isEmpty()) return t;
      return Lang.t("widget_status_need_check");
    }
    return Lang.t(pingStatusKey(status));
  }

  /**
   * Status-widget code to render for a resolved target: an unusable target always asks to pick /
   * re-set up the PC (never shows a stale ping of another PC); otherwise the last stored result
   * is kept so the state survives a launcher restart.
   */
  public static int initialPingStatus(Target t, int saved) {
    return initialPingStatus(t, saved, "", 0L, 0L);
  }

  /**
   * v0.1.21: {@link #initialPingStatus(Target, int)} with the saved target identity and save
   * time. A ping/state saved for another PC or for a changed address/token is dropped to IDLE
   * (never shows the previous PC's ms), and a CHECKING state left by a killed process is dropped
   * after {@link #IN_FLIGHT_STALE_MS} instead of staying "확인 중…" forever.
   */
  public static int initialPingStatus(
      Target t, int saved, String savedIdentity, long savedAtMs, long nowMs) {
    if (t == null || !t.usable()) {
      if (t != null && ("missing".equals(t.reason) || "token".equals(t.reason))) {
        return PING_MISSING;
      }
      return PING_UNSET;
    }
    if (savedIdentity != null
        && !savedIdentity.isEmpty()
        && !savedIdentity.equals(targetIdentity(t))) {
      return PING_IDLE;
    }
    if (saved == PING_CHECKING
        && staleInFlight(saved, PING_CHECKING, savedAtMs, nowMs)) {
      return PING_IDLE;
    }
    if (saved == PING_CHECKING || saved == PING_OK || saved == PING_NEED_CHECK) return saved;
    return PING_IDLE;
  }

  /** Status-widget code stored when the target is unusable. */
  public static int pingStatusForUnusable(Target t) {
    if (t != null && ("missing".equals(t.reason) || "token".equals(t.reason))) {
      return PING_MISSING;
    }
    return PING_UNSET;
  }
}
