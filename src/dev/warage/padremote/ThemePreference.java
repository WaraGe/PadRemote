// SPDX-License-Identifier: GPL-3.0-only
// Adapted from wolfdate25/ember ThemePreference.java (GPL-3.0-only).
package dev.warage.padremote;

import android.content.Context;
import android.content.res.Configuration;

/**
 * Theme choice remembered on this device (v1.1.1): explicit dark / light, or "system" which
 * follows the device's dark-mode setting ({@code Configuration.UI_MODE_NIGHT_MASK}). Dark is the
 * default, so an install that predates the automatic option keeps its dark look. The rules live
 * in the pure-Java {@link ThemeMode} so the desktop JVM tests cover them.
 */
final class ThemePreference {
  private static final String PREFS = "ui";
  private static final String KEY = "theme";

  private ThemePreference() {}

  /** Saved mode, normalized to dark / light / system. Legacy or unknown values mean dark. */
  static String mode(Context c) {
    String raw;
    try {
      // v0.1.4: read through SafePrefs (getAll() snapshot) so a wrongly typed stored value falls
      // back to the default instead of throwing ClassCastException.
      raw = SafePrefs.of(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getAll())
          .getString(KEY, ThemeMode.DARK);
    } catch (RuntimeException e) {
      raw = ThemeMode.DARK;
    }
    return ThemeMode.normalize(raw);
  }

  static void setMode(Context c, String mode) {
    c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY, ThemeMode.normalize(mode))
        .apply();
  }

  /** Explicit dark/light setter kept for the top-bar toggle (a manual choice, never "system"). */
  static void setDark(Context c, boolean dark) {
    setMode(c, dark ? ThemeMode.DARK : ThemeMode.LIGHT);
  }

  /** True when the app should draw dark right now (system mode reads the current configuration). */
  static boolean dark(Context c) {
    int uiMode;
    try {
      uiMode = c.getResources().getConfiguration().uiMode;
    } catch (RuntimeException e) {
      uiMode = 0;
    }
    return ThemeMode.isDark(mode(c), uiMode);
  }

  /**
   * Override for Activity.applyOverrideConfiguration, so night resources follow an explicit
   * dark/light choice. In "system" mode the returned configuration leaves {@code uiMode} at 0
   * (undefined): Configuration.updateFrom() ignores an undefined uiMode, so the activity follows
   * the device and receives the night-mode change through onConfigurationChanged.
   */
  static Configuration override(Context base) {
    Configuration override = new Configuration();
    int ui = 0;
    try {
      ui = base.getResources().getConfiguration().uiMode;
    } catch (RuntimeException ignored) {
    }
    override.uiMode =
        ThemeMode.overrideUiMode(mode(base), ui);
    return override;
  }
}
