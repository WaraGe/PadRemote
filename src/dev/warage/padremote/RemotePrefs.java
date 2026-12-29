// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — Android SharedPreferences glue for connection and trackpad settings.
package dev.warage.padremote;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Connection (host / port / token / MAC), saved PC profiles, trackpad toggles and history. */
final class RemotePrefs {
  static final String PREFS = "remote";
  static final String KEY_HOST = "host";
  static final String KEY_PORT = "port";
  static final String KEY_TOKEN = "token";
  static final String KEY_CONNECTED = "connected";
  static final String KEY_CURSOR_SENS = "cursor_sens";
  static final String KEY_SCROLL_SENS = "scroll_sens";
  static final String KEY_TAP_CLICK = "tap_click";
  static final String KEY_NATURAL_SCROLL = "natural_scroll";
  static final String KEY_HAPTICS = "haptics";
  /** v0.1.17: keep the phone/tablet screen on while the app is connected to the PC. */
  static final String KEY_KEEP_AWAKE = "keep_awake";
  static final String KEY_HISTORY = "history";
  /** The volume slider position the PC was last told (best-effort volume steps). */
  static final String KEY_VOLUME = "volume";
  /** v0.0.3: saved PC profiles (label / host / port / token / MAC) as one encoded string. */
  static final String KEY_PROFILES = "profiles";
  /** v0.0.3: MAC address of the current PC for Wake-on-LAN (empty when not set). */
  static final String KEY_MAC = "mac";
  /** v0.0.4: saved quick chips (URL chips + shortcut chips) as one encoded string. */
  static final String KEY_CHIPS = "chips";
  /** v0.0.4: per-PC last connection status (host / port / last success / last tag). */
  static final String KEY_PROFILE_STATUS = "profile_status";
  /** v0.1.5: time (ms since epoch) of the last successful JSON backup export (0 = never). */
  static final String KEY_LAST_BACKUP = "last_backup_ms";
  /** v0.1.6: RemoteBackup.backupSignature() of the last successful export (empty = none). */
  static final String KEY_LAST_BACKUP_SIG = "last_backup_sig";
  /** v0.1.19: saved PC profile id the home-screen media widget controls (empty = not chosen). */
  static final String KEY_WIDGET_PROFILE = "widget_profile";
  /** v0.1.19: last widget status code (HomeWidget.STATUS_*). */
  static final String KEY_WIDGET_STATUS = "widget_status";
  /** v0.1.20: 1×1 status widget last code (HomeWidget.PING_*) and measured ping (ms). */
  static final String KEY_STATUS_WIDGET_STATUS = "status_widget_status";
  static final String KEY_STATUS_WIDGET_PING = "status_widget_ping";
  /**
   * v0.1.21: which widget PC a stored status/ping belongs to (HomeWidget.targetIdentity) and when
   * it was saved. A result left by another PC / changed address or token is dropped, and a stuck
   * SENDING / CHECKING state is treated as stale after HomeWidget.IN_FLIGHT_STALE_MS.
   */
  static final String KEY_WIDGET_STATUS_ID = "widget_status_id";
  static final String KEY_WIDGET_STATUS_AT = "widget_status_at";
  static final String KEY_STATUS_WIDGET_ID = "status_widget_id";
  static final String KEY_STATUS_WIDGET_AT = "status_widget_at";

  private RemotePrefs() {}

  private static SharedPreferences p(Context c) {
    return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }

  /**
   * v0.1.2: type-safe snapshot of the connection prefs (see SafePrefs). Every getter here reads
   * through it, so a key stored under another type (corrupt/edited prefs, restored backup) falls
   * back to its default instead of throwing ClassCastException.
   */
  private static SafePrefs snap(Context c) {
    try {
      return SafePrefs.of(p(c).getAll());
    } catch (RuntimeException e) {
      return SafePrefs.of(null);
    }
  }

  static String host(Context c) {
    try {
      return RemoteLink.cleanHost(snap(c).getString(KEY_HOST, ""));
    } catch (RuntimeException e) {
      return "";
    }
  }

  static int port(Context c) {
    try {
      return RemoteLink.parsePort(snap(c).getString(KEY_PORT, String.valueOf(RemoteProtocol.DEFAULT_PORT)), RemoteProtocol.DEFAULT_PORT);
    } catch (RuntimeException e) {
      return RemoteProtocol.DEFAULT_PORT;
    }
  }

  static String token(Context c) {
    try {
      return snap(c).getString(KEY_TOKEN, "").trim();
    } catch (RuntimeException e) {
      return "";
    }
  }

  static void saveConnection(Context c, RemoteLink.Target t) {
    p(c)
        .edit()
        .putString(KEY_HOST, t.host)
        .putString(KEY_PORT, String.valueOf(t.port))
        .putString(KEY_TOKEN, t.token)
        .apply();
  }

  static void saveHostPort(Context c, String host, int port) {
    p(c).edit().putString(KEY_HOST, host).putString(KEY_PORT, String.valueOf(port)).apply();
  }

  static void saveToken(Context c, String token) {
    p(c).edit().putString(KEY_TOKEN, token).apply();
  }

  static String mac(Context c) {
    try {
      return snap(c).getString(KEY_MAC, "").trim();
    } catch (RuntimeException e) {
      return "";
    }
  }

  static void saveMac(Context c, String mac) {
    p(c).edit().putString(KEY_MAC, mac == null ? "" : mac.trim()).apply();
  }

  /**
   * Saved PC profiles. On the first call after upgrading from v0.0.2 the existing single-PC
   * connection (host / port / token) is migrated into the first profile and persisted once.
   */
  static List<PcProfiles.Profile> profiles(Context c) {
    try {
      List<PcProfiles.Profile> list = PcProfiles.decode(snap(c).getString(KEY_PROFILES, ""));
      if (list.isEmpty()) {
        List<PcProfiles.Profile> migrated =
            PcProfiles.migrate(list, host(c), port(c), token(c), mac(c));
        if (!migrated.isEmpty()) {
          p(c).edit().putString(KEY_PROFILES, PcProfiles.encode(migrated)).apply();
        }
        return migrated;
      }
      return list;
    } catch (RuntimeException e) {
      return new ArrayList<>();
    }
  }

  static void saveProfiles(Context c, List<PcProfiles.Profile> list) {
    p(c).edit().putString(KEY_PROFILES, PcProfiles.encode(list)).apply();
  }

  // ---- v0.0.4: quick chips (URL + shortcut) ----

  static List<QuickChips.Chip> chips(Context c) {
    return QuickChips.decode(getString(c, KEY_CHIPS, ""));
  }

  static void saveChips(Context c, List<QuickChips.Chip> list) {
    p(c).edit().putString(KEY_CHIPS, QuickChips.encode(list)).apply();
  }

  // ---- v0.0.4: per-PC last connection status ----

  static List<ProfileStatus.Entry> profileStatuses(Context c) {
    return ProfileStatus.decode(getString(c, KEY_PROFILE_STATUS, ""));
  }

  static void saveProfileStatuses(Context c, List<ProfileStatus.Entry> list) {
    p(c).edit().putString(KEY_PROFILE_STATUS, ProfileStatus.encode(list)).apply();
  }

  /** v0.1.5: last successful JSON backup export time in ms, or 0 when never exported. */
  static long lastBackupMs(Context c) {
    try {
      long v = snap(c).getLong(KEY_LAST_BACKUP, 0L);
      return v > 0L ? v : 0L;
    } catch (RuntimeException e) {
      return 0L;
    }
  }

  static void setLastBackupMs(Context c, long ms) {
    p(c).edit().putLong(KEY_LAST_BACKUP, Math.max(0L, ms)).apply();
  }

  /** v0.1.6: backup fingerprint stored with the export; read only through SafePrefs. */
  static String lastBackupSignature(Context c) {
    try {
      return snap(c).getString(KEY_LAST_BACKUP_SIG, "");
    } catch (RuntimeException e) {
      return "";
    }
  }

  static void setLastBackupSignature(Context c, String sig) {
    p(c).edit().putString(KEY_LAST_BACKUP_SIG, sig == null ? "" : sig).apply();
  }

  static boolean connected(Context c) {
    try {
      return snap(c).getBoolean(KEY_CONNECTED, false);
    } catch (RuntimeException e) {
      return false;
    }
  }

  static void setConnected(Context c, boolean connected) {
    p(c).edit().putBoolean(KEY_CONNECTED, connected).apply();
  }

  static int cursorSens(Context c) {
    return TrackpadMath.clampSensitivity(getInt(c, KEY_CURSOR_SENS, TrackpadMath.SENS_DEFAULT));
  }

  static int scrollSens(Context c) {
    return TrackpadMath.clampSensitivity(getInt(c, KEY_SCROLL_SENS, TrackpadMath.SENS_DEFAULT));
  }

  static void setCursorSens(Context c, int v) {
    p(c).edit().putInt(KEY_CURSOR_SENS, TrackpadMath.clampSensitivity(v)).apply();
  }

  static void setScrollSens(Context c, int v) {
    p(c).edit().putInt(KEY_SCROLL_SENS, TrackpadMath.clampSensitivity(v)).apply();
  }

  static boolean tapClick(Context c) {
    return getBool(c, KEY_TAP_CLICK, true);
  }

  static boolean naturalScroll(Context c) {
    return getBool(c, KEY_NATURAL_SCROLL, true);
  }

  static boolean haptics(Context c) {
    return getBool(c, KEY_HAPTICS, true);
  }

  /** v0.1.17: default ON while connected (KDE Connect "Keep screen on" benchmark). */
  static boolean keepAwake(Context c) {
    return getBool(c, KEY_KEEP_AWAKE, true);
  }

  static void setBool(Context c, String key, boolean v) {
    p(c).edit().putBoolean(key, v).apply();
  }

  static int volume(Context c) {
    return Math.max(0, Math.min(100, getInt(c, KEY_VOLUME, 50)));
  }

  static void setVolume(Context c, int v) {
    p(c).edit().putInt(KEY_VOLUME, Math.max(0, Math.min(100, v))).apply();
  }

  static String historyRaw(Context c) {
    try {
      return snap(c).getString(KEY_HISTORY, "");
    } catch (RuntimeException e) {
      return "";
    }
  }

  static void setHistoryRaw(Context c, String raw) {
    p(c).edit().putString(KEY_HISTORY, raw).apply();
  }

  // ---- v0.1.19: home-screen media widget target PC + last status ----

  /** Saved profile id the widget controls (explicitly chosen — never follows the active PC). */
  static String widgetProfile(Context c) {
    try {
      String id = snap(c).getString(KEY_WIDGET_PROFILE, "");
      if (id == null) return "";
      String s = id.trim();
      if (s.length() > 64) s = s.substring(0, 64);
      for (int i = 0; i < s.length(); i++) {
        char ch = s.charAt(i);
        boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
            || (ch >= '0' && ch <= '9') || ch == '_' || ch == '-';
        if (!ok) return "";
      }
      return s;
    } catch (RuntimeException e) {
      return "";
    }
  }

  static void setWidgetProfile(Context c, String id) {
    String s = id == null ? "" : id.trim();
    if (s.length() > 64) s = s.substring(0, 64);
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
          || (ch >= '0' && ch <= '9') || ch == '_' || ch == '-';
      if (!ok) {
        s = "";
        break;
      }
    }
    p(c).edit().putString(KEY_WIDGET_PROFILE, s).apply();
  }

  static int widgetStatus(Context c) {
    int s = getInt(c, KEY_WIDGET_STATUS, HomeWidget.STATUS_IDLE);
    return s < HomeWidget.STATUS_IDLE || s > HomeWidget.STATUS_MISSING ? HomeWidget.STATUS_IDLE : s;
  }

  static void setWidgetStatus(Context c, int status) {
    p(c).edit().putInt(KEY_WIDGET_STATUS, status).apply();
  }

  /** v0.1.21: stores the status together with the target identity and save time. */
  static void setWidgetStatus(Context c, int status, String identity) {
    p(c).edit()
        .putInt(KEY_WIDGET_STATUS, status)
        .putString(KEY_WIDGET_STATUS_ID, identity == null ? "" : identity)
        .putLong(KEY_WIDGET_STATUS_AT, System.currentTimeMillis())
        .apply();
  }

  /** v0.1.21: identity of the PC the stored media-widget status belongs to (empty = legacy/unknown). */
  static String widgetStatusId(Context c) {
    String s = getString(c, KEY_WIDGET_STATUS_ID, "");
    return s == null ? "" : s;
  }

  /** v0.1.21: when the stored media-widget status was saved (ms since epoch, 0 = unknown). */
  static long widgetStatusAt(Context c) {
    long v = getLong(c, KEY_WIDGET_STATUS_AT, 0L);
    return v < 0L ? 0L : v;
  }

  // ---- v0.1.20: 1×1 connection status widget last result ----

  static int statusWidgetStatus(Context c) {
    int s = getInt(c, KEY_STATUS_WIDGET_STATUS, HomeWidget.PING_IDLE);
    return s < HomeWidget.PING_IDLE || s > HomeWidget.PING_MISSING ? HomeWidget.PING_IDLE : s;
  }

  static void setStatusWidgetStatus(Context c, int status) {
    p(c).edit().putInt(KEY_STATUS_WIDGET_STATUS, status).apply();
  }

  /** v0.1.21: stores the status-widget state together with the target identity and save time. */
  static void setStatusWidgetStatus(Context c, int status, String identity) {
    p(c).edit()
        .putInt(KEY_STATUS_WIDGET_STATUS, status)
        .putString(KEY_STATUS_WIDGET_ID, identity == null ? "" : identity)
        .putLong(KEY_STATUS_WIDGET_AT, System.currentTimeMillis())
        .apply();
  }

  /** v0.1.21: identity of the PC the stored status-widget result belongs to (empty = legacy/unknown). */
  static String statusWidgetId(Context c) {
    String s = getString(c, KEY_STATUS_WIDGET_ID, "");
    return s == null ? "" : s;
  }

  /** v0.1.21: when the stored status-widget result was saved (ms since epoch, 0 = unknown). */
  static long statusWidgetAt(Context c) {
    long v = getLong(c, KEY_STATUS_WIDGET_AT, 0L);
    return v < 0L ? 0L : v;
  }

  static int statusWidgetPing(Context c) {
    int ms = getInt(c, KEY_STATUS_WIDGET_PING, -1);
    return ms < 0 || ms > HomeWidget.PING_MAX_MS ? -1 : ms;
  }

  static void setStatusWidgetPing(Context c, int ms) {
    int v = ms < 0 || ms > HomeWidget.PING_MAX_MS ? -1 : ms;
    p(c).edit().putInt(KEY_STATUS_WIDGET_PING, v).apply();
  }

  /** Clears the stored status-widget result (e.g. when the chosen widget PC changes). */
  static void resetStatusWidget(Context c) {
    p(c).edit()
        .putInt(KEY_STATUS_WIDGET_STATUS, HomeWidget.PING_IDLE)
        .putInt(KEY_STATUS_WIDGET_PING, -1)
        .putString(KEY_STATUS_WIDGET_ID, "")
        .putLong(KEY_STATUS_WIDGET_AT, 0L)
        .apply();
  }

  /** v0.1.21: clears the stored media-widget result (target identity / time included). */
  static void resetWidgetStatus(Context c) {
    p(c).edit()
        .putInt(KEY_WIDGET_STATUS, HomeWidget.STATUS_IDLE)
        .putString(KEY_WIDGET_STATUS_ID, "")
        .putLong(KEY_WIDGET_STATUS_AT, 0L)
        .apply();
  }

  private static int getInt(Context c, String key, int def) {
    return snap(c).getInt(key, def);
  }

  private static long getLong(Context c, String key, long def) {
    return snap(c).getLong(key, def);
  }

  private static String getString(Context c, String key, String def) {
    return snap(c).getString(key, def);
  }

  private static boolean getBool(Context c, String key, boolean def) {
    return snap(c).getBoolean(key, def);
  }
}
