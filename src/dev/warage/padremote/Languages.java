// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import java.util.Locale;

/**
 * Android glue for {@link Lang} (v0.2.2): reads the manual language choice from the shared
 * {@code ui} SharedPreferences, reads the device locale, and sets Lang's active language. All the
 * actual decisions (manual choice priority, six-language mapping, English fallback) live in the
 * pure-Java Lang class so the desktop JVM tests cover them.
 */
final class Languages {
  private Languages() {}

  /** Saved menu choice ({@link Lang#AUTO} or a supported code); never null. */
  static String saved(Context c) {
    // v0.1.4: typed reads go through SafePrefs (getAll() snapshot), so a wrongly typed stored
    // value (ClassCastException) falls back to the default instead of throwing.
    return Lang.normalizeChoice(snap(c).getString(Lang.KEY, Lang.AUTO));
  }

  static void save(Context c, String choice) {
    prefs(c).edit().putString(Lang.KEY, Lang.normalizeChoice(choice)).apply();
  }

  /** Device locale tag, e.g. "ko-KR" or "zh-CN". */
  static String deviceLocale(Context c) {
    try {
      Configuration cfg = Resources.getSystem().getConfiguration();
      if (Build.VERSION.SDK_INT >= 24) {
        if (cfg.getLocales() != null && !cfg.getLocales().isEmpty()) {
          return cfg.getLocales().get(0).toLanguageTag();
        }
      } else if (cfg.locale != null) {
        return cfg.locale.toLanguageTag();
      }
    } catch (RuntimeException ignored) {
    }
    Locale d = Locale.getDefault();
    return d == null ? "" : d.toLanguageTag();
  }

  /** Resolves the active language from SharedPreferences + device locale. */
  static String resolve(Context c) {
    return Lang.resolve(
        (key, def) -> snap(c).getString(key, def), deviceLocale(c));
  }

  /** Applies the resolved language to {@link Lang#t(String)} for this process. */
  static void apply(Context c) {
    Lang.setLanguage(resolve(c));
  }

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(Lang.PREFS, Context.MODE_PRIVATE);
  }

  /** v0.1.4: type-safe snapshot; a broken prefs store behaves like an empty one. */
  private static SafePrefs snap(Context c) {
    try {
      return SafePrefs.of(prefs(c).getAll());
    } catch (RuntimeException e) {
      return SafePrefs.of(null);
    }
  }
}
