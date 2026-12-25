// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java decision core for the "update popup on app launch" toggle (no Android imports).
package dev.warage.padremote;

/**
 * v1.2 — the in-app updater now checks for a newer release when the app launches and shows the
 * Liquid Glass popup right away, and the user can turn that behaviour off from
 * Settings → UPDATE → “실행 시 업데이트 알림 팝업” (stored string "1" / "0", default ON).
 *
 * <p>Pure Java so the ON/OFF toggle, the short duplicate-protection cooldown and the same-version
 * “나중에” snooze can all be unit-tested without Android.
 */
public final class UpdatePopup {
  /** SharedPreferences key in {@code UpdateCenter.PREFS} ("update"). */
  public static final String KEY_ENABLED = "popup_on_launch";

  /**
   * Short duplicate-protection cooldown: a second launch (or an Activity recreation) within this
   * window does not fire another check/popup, so a quick close-and-reopen never nags twice.
   */
  public static final long LAUNCH_COOLDOWN_MS = 2L * 60L * 1000L;

  private UpdatePopup() {}

  /** Stored form of the toggle ("1" on, "0" off). */
  public static String store(boolean enabled) {
    return enabled ? "1" : "0";
  }

  /**
   * Reads the toggle. Default is ON when the key has never been written (fresh install or upgrade
   * from v1.1.x, which had no toggle); only an explicit off value turns it off.
   */
  public static boolean enabled(String raw) {
    if (raw == null) return true;
    String s = raw.trim().toLowerCase(java.util.Locale.ROOT);
    if (s.isEmpty()) return true;
    return !("0".equals(s) || "false".equals(s) || "off".equals(s));
  }

  /**
   * True when an app launch should run the automatic update check (which shows the popup when a
   * newer release exists). With the toggle OFF it never runs automatically — the manual
   * [업데이트 확인] button stays available. With it ON it runs on launch unless the last check
   * happened within the short cooldown (a failed check waits {@link AppUpdater#FAILED_RETRY_MS}
   * so an offline / 403 launch is skipped quietly instead of retried on every tap).
   */
  public static boolean shouldCheckOnLaunch(
      boolean popupEnabled, long lastCheckMs, boolean lastCheckOk, long nowMs) {
    if (!popupEnabled) return false;
    if (lastCheckMs <= 0L) return true;
    long since = nowMs - lastCheckMs;
    if (since < 0L) return true; // device clock moved back: treat as due once
    long wait = lastCheckOk ? LAUNCH_COOLDOWN_MS : AppUpdater.FAILED_RETRY_MS;
    return since >= wait;
  }

  /**
   * True when the finished launch check should open the update dialog: a successful check found a
   * newer version and the user has not pressed [나중에] for that same version within its snooze
   * window. Offline / 403 results (ok=false) stay silent.
   */
  public static boolean shouldShowDialog(boolean ok, boolean newer, boolean snoozed) {
    return ok && newer && !snoozed;
  }
}
