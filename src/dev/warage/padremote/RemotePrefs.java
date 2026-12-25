// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — Android SharedPreferences glue for connection and trackpad settings.
package dev.warage.padremote;

import android.content.Context;
import android.content.SharedPreferences;

/** Connection (host / port / token), trackpad toggles and recent-send history, in the ui prefs. */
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
  static final String KEY_HISTORY = "history";
  /** The volume slider position the PC was last told (best-effort volume steps). */
  static final String KEY_VOLUME = "volume";

  private RemotePrefs() {}

  private static SharedPreferences p(Context c) {
    return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }

  static String host(Context c) {
    try {
      return RemoteLink.cleanHost(p(c).getString(KEY_HOST, ""));
    } catch (RuntimeException e) {
      return "";
    }
  }

  static int port(Context c) {
    try {
      return RemoteLink.parsePort(p(c).getString(KEY_PORT, String.valueOf(RemoteProtocol.DEFAULT_PORT)), RemoteProtocol.DEFAULT_PORT);
    } catch (RuntimeException e) {
      return RemoteProtocol.DEFAULT_PORT;
    }
  }

  static String token(Context c) {
    try {
      String t = p(c).getString(KEY_TOKEN, "");
      return t == null ? "" : t.trim();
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

  static boolean connected(Context c) {
    try {
      return p(c).getBoolean(KEY_CONNECTED, false);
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
      String s = p(c).getString(KEY_HISTORY, "");
      return s == null ? "" : s;
    } catch (RuntimeException e) {
      return "";
    }
  }

  static void setHistoryRaw(Context c, String raw) {
    p(c).edit().putString(KEY_HISTORY, raw).apply();
  }

  private static int getInt(Context c, String key, int def) {
    try {
      return p(c).getInt(key, def);
    } catch (RuntimeException e) {
      return def;
    }
  }

  private static boolean getBool(Context c, String key, boolean def) {
    try {
      return p(c).getBoolean(key, def);
    } catch (RuntimeException e) {
      return def;
    }
  }
}
