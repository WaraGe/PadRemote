// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import java.util.List;

/**
 * Applies the chosen launcher icon (v0.2.1) through the five manifest <activity-alias> entries.
 *
 * <p>Only the alias components are toggled, always with {@link
 * PackageManager#DONT_KILL_APP}: MainActivity's task (and its id used by the recents toggle), the
 * tile trampoline, the tiles and the watcher service are never recreated or stopped. The chosen
 * alias is enabled first and the other four are disabled afterwards, so there is always exactly
 * one enabled launcher entry. No root, no hooks — this is the standard PackageManager API.
 */
final class LauncherIcons {
  /** Result of one icon switch: {@code ok} true only when the chosen alias was enabled cleanly. */
  static final class Result {
    final boolean ok;
    final String error;

    Result(boolean ok, String error) {
      this.ok = ok;
      this.error = error;
    }
  }

  private LauncherIcons() {}

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(IconChoice.PREFS, Context.MODE_PRIVATE);
  }

  /** Saved choice, normalized to a valid id (amber by default); bad types fall back too. */
  static String selected(Context c) {
    // v0.1.4: typed read through SafePrefs (a wrongly typed stored value becomes null → default).
    return IconChoice.normalize(snap(c).getString(IconChoice.KEY, null));
  }

  /** True once the user has chosen an icon (on a fresh install the manifest defaults apply). */
  static boolean hasSavedChoice(Context c) {
    return snap(c).contains(IconChoice.KEY);
  }

  /** v0.1.4: type-safe snapshot; a broken prefs store behaves like an empty one. */
  private static SafePrefs snap(Context c) {
    try {
      return SafePrefs.of(prefs(c).getAll());
    } catch (RuntimeException e) {
      return SafePrefs.of(null);
    }
  }

  /**
   * Switches the enabled launcher alias to {@code id}. Enables the chosen alias first; if that
   * fails the old alias stays enabled and nothing else is touched. Then disables the other four.
   * The preference is written only after the chosen alias is enabled.
   */
  static Result apply(Context c, String id) {
    final String chosen = IconChoice.normalize(id);
    final PackageManager pm;
    try {
      pm = c.getPackageManager();
    } catch (RuntimeException e) {
      return new Result(false, message(e));
    }
    if (pm == null) return new Result(false, Lang.t("icon_err_no_pm"));
    final String pkg = c.getPackageName();
    final List<String> order = IconChoice.enableOrder(chosen);
    boolean chosenEnabled = false;
    String disableError = null;
    for (String alias : order) {
      final boolean enable = IconChoice.isSelected(alias, chosen);
      final int state =
          enable
              ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
              : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
      try {
        pm.setComponentEnabledSetting(
            new ComponentName(pkg, alias), state, PackageManager.DONT_KILL_APP);
        if (enable) chosenEnabled = true;
      } catch (RuntimeException e) {
        if (enable) {
          // The chosen alias could not be enabled: keep the previous icon active instead of
          // disabling it and leaving the app with no launcher entry.
          return new Result(false, Lang.f("icon_err_switch", message(e)));
        }
        if (disableError == null) disableError = message(e);
      }
    }
    if (!chosenEnabled) return new Result(false, Lang.t("icon_err_switch_generic"));
    String saveError = null;
    try {
      prefs(c).edit().putString(IconChoice.KEY, chosen).apply();
    } catch (RuntimeException e) {
      saveError = message(e);
    }
    if (disableError != null) {
      return new Result(false, Lang.f("icon_err_disable_old", disableError));
    }
    if (saveError != null) return new Result(false, Lang.f("icon_err_save", saveError));
    return new Result(true, null);
  }

  /**
   * Re-applies a saved choice on startup only when the system's alias states drifted (e.g. a
   * restored preference backup). On a fresh install nothing is written; on the normal path every
   * alias already matches, so no component is touched.
   */
  static void sync(Context c) {
    if (!hasSavedChoice(c)) return;
    final String chosen = selected(c);
    final PackageManager pm;
    try {
      pm = c.getPackageManager();
    } catch (RuntimeException e) {
      return;
    }
    if (pm == null) return;
    final String pkg = c.getPackageName();
    for (String alias : IconChoice.aliasClassNames()) {
      final boolean desired = IconChoice.isSelected(alias, chosen);
      final int want =
          desired
              ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
              : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
      try {
        ComponentName cn = new ComponentName(pkg, alias);
        if (pm.getComponentEnabledSetting(cn) != want) {
          pm.setComponentEnabledSetting(cn, want, PackageManager.DONT_KILL_APP);
        }
      } catch (RuntimeException ignored) {
      }
    }
  }

  private static String message(Throwable t) {
    return t.getMessage() == null ? t.toString() : t.getMessage();
  }
}
