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
  public static int initialStatus(Target t, int savedStatus) {
    if (t == null || !t.usable()) {
      if (t != null && ("missing".equals(t.reason) || "token".equals(t.reason))) {
        return STATUS_MISSING;
      }
      return STATUS_UNSET;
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
}
