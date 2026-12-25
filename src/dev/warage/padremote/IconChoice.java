// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The five selectable launcher icon variants. Pure Java so the desktop JVM tests can
 * verify the same rules the UI uses: valid ids, labels, the <activity-alias> class names declared
 * in AndroidManifest.xml, which alias should be enabled for a chosen icon, and the order used when
 * switching (enable the new alias first, then disable the other four, so the app never disappears
 * from the launcher mid-switch).
 */
final class IconChoice {
  static final String PREFS = "ui";
  static final String KEY = "icon";
  static final String DEFAULT_ID = "classic";

  /** One selectable icon: id (saved in preferences), localized label key and its alias class. */
  static final class Option {
    final String id;
    final String aliasClassName;

    Option(String id, String aliasClassName) {
      this.id = id;
      this.aliasClassName = aliasClassName;
    }

    /** Icon name in the active language (v0.2.2: six languages via Lang). */
    String label() {
      return Lang.t("icon_" + id);
    }

    String aliasSimpleName() {
      return aliasClassName.substring(aliasClassName.lastIndexOf('.') + 1);
    }

    /**
     * Legacy round launcher bitmap (res/mipmap-*&#47;{@code <name>.png}) the app draws as its own
     * in-app logo for this variant (v1.1.1): the top bar logo follows the chosen launcher icon.
     */
    String logoResName() {
      return "ic_launcher_" + id + "_round";
    }
  }

  private static final Option[] OPTIONS = {
    new Option("classic", "dev.warage.padremote.LauncherClassic"),
    new Option("dark", "dev.warage.padremote.LauncherDark"),
    new Option("light", "dev.warage.padremote.LauncherLight"),
    new Option("cursor", "dev.warage.padremote.LauncherCursor"),
    new Option("media", "dev.warage.padremote.LauncherMedia"),
  };

  private IconChoice() {}

  static List<Option> options() {
    return Collections.unmodifiableList(Arrays.asList(OPTIONS));
  }

  static boolean isValid(String id) {
    return find(id) != null;
  }

  /** Returns the option for {@code id}, or null when it is null/unknown. */
  static Option find(String id) {
    if (id == null) return null;
    for (Option o : OPTIONS) {
      if (o.id.equals(id)) return o;
    }
    return null;
  }

  /** Unknown or missing saved values fall back to the default (classic) icon. */
  static String normalize(String id) {
    return isValid(id) ? id : DEFAULT_ID;
  }

  static Option option(String id) {
    return find(normalize(id));
  }

  static String label(String id) {
    return option(id).label();
  }

  static String aliasClassName(String id) {
    return option(id).aliasClassName;
  }

  /** Resource name of the in-app logo bitmap for the chosen icon (e.g. ic_launcher_aurora_round). */
  static String logoResName(String id) {
    return option(id).logoResName();
  }

  static List<String> aliasClassNames() {
    List<String> names = new ArrayList<>();
    for (Option o : OPTIONS) names.add(o.aliasClassName);
    return names;
  }

  /** True when {@code aliasClassName} is the alias that should be enabled for {@code selectedId}. */
  static boolean isSelected(String aliasClassName, String selectedId) {
    return aliasClassName != null && aliasClassName.equals(aliasClassName(selectedId));
  }

  /**
   * Desired enabled state of every alias for the chosen icon: exactly one alias enabled (the
   * chosen one) and the other four disabled.
   */
  static Map<String, Boolean> statesFor(String selectedId) {
    String chosen = aliasClassName(selectedId);
    Map<String, Boolean> states = new LinkedHashMap<>();
    for (Option o : OPTIONS) states.put(o.aliasClassName, o.aliasClassName.equals(chosen));
    return states;
  }

  /**
   * Safe switching order: the chosen alias first (enabled), then the other four (disabled). The
   * app therefore has an enabled launcher entry at every step of the switch.
   */
  static List<String> enableOrder(String selectedId) {
    String chosen = aliasClassName(selectedId);
    List<String> order = new ArrayList<>();
    order.add(chosen);
    for (Option o : OPTIONS) {
      if (!o.aliasClassName.equals(chosen)) order.add(o.aliasClassName);
    }
    return order;
  }

  /** Caption shown under the ICON card (launcher refresh can take a few seconds). Localized. */
  static String launcherDelayNote() {
    return Lang.t("icon_launcher_delay");
  }

  /** Success callout after a switch. Localized. */
  static String switchNotice(String id) {
    return Lang.f("icon_switch_notice", label(id), launcherDelayNote());
  }
}
