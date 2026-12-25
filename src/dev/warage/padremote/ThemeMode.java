// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

/**
 * Pure-Java theme-mode rules (v1.1.1): explicit dark / light, or automatic (system) that follows
 * the device's dark-mode setting. No Android imports so the desktop JVM tests drive the same
 * decisions the activity applies.
 *
 * <p>{@link #NIGHT_MASK} and {@link #NIGHT_YES} mirror {@code Configuration.UI_MODE_NIGHT_MASK}
 * (0x30) and {@code Configuration.UI_MODE_NIGHT_YES} (0x20); {@link #overrideUiMode} returns 0
 * (undefined) for automatic mode, which {@code Configuration.updateFrom()} ignores so the
 * activity keeps following the device.
 */
public final class ThemeMode {
  public static final String DARK = "dark";
  public static final String LIGHT = "light";
  public static final String SYSTEM = "system";

  public static final int NIGHT_MASK = 0x30;
  public static final int NIGHT_YES = 0x20;
  public static final int NIGHT_NO = 0x10;

  private ThemeMode() {}

  /** Unknown or missing saved values fall back to dark (the app's long-standing default). */
  public static String normalize(String mode) {
    if (LIGHT.equals(mode)) return LIGHT;
    if (SYSTEM.equals(mode)) return SYSTEM;
    return DARK;
  }

  /** True when {@code mode} resolves to dark for a configuration's uiMode. */
  public static boolean isDark(String mode, int uiMode) {
    String m = normalize(mode);
    if (LIGHT.equals(m)) return false;
    if (SYSTEM.equals(m)) return (uiMode & NIGHT_MASK) == NIGHT_YES;
    return true;
  }

  /**
   * uiMode value for Activity.applyOverrideConfiguration: the base uiMode with only the night
   * bits replaced by the explicit dark/light choice; 0 (undefined = no override) for automatic
   * mode so the activity follows the system and receives night changes through
   * onConfigurationChanged.
   */
  public static int overrideUiMode(String mode, int baseUiMode) {
    String m = normalize(mode);
    if (SYSTEM.equals(m)) return 0;
    return (baseUiMode & ~NIGHT_MASK) | (isDark(m, baseUiMode) ? NIGHT_YES : NIGHT_NO);
  }
}
