// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java modifier lock for the keyboard shortcut bar (v0.0.4).
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Modifier lock (Remote Mouse "Shortcut Bar" benchmark): tap Ctrl / Shift / Alt / Win to arm
 * them, then tap a key — the pair goes to the PC as one self-contained combo request
 * ("combo:ctrl+shift+t") and the lock clears itself. No modifier is ever left held on the PC
 * between requests; releasing an armed lock without sending a key makes the caller send the
 * server's {@code release_modifiers} sweep instead.
 *
 * <p>Mirror of the PC server's combo rules ({@code padremote_core.COMBO_MODIFIERS} /
 * {@code COMBO_KEYS}): lowercase tokens only, canonical order ctrl → shift → alt → win, one
 * trailing key from {@link #BASE_KEYS}.
 */
public final class KeyLock {
  public static final String CTRL = "ctrl";
  public static final String SHIFT = "shift";
  public static final String ALT = "alt";
  public static final String WIN = "win";
  /** Canonical modifier order in a combo action name. */
  public static final String[] ORDER = {CTRL, SHIFT, ALT, WIN};
  /** Server-side maximum length of a combo action string. */
  public static final int MAX_ACTION = 48;

  /** Base keys a combo may end with (mirror of the server's COMBO_KEYS table). */
  public static final String[] BASE_KEYS = {
    "a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m",
    "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z",
    "0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
    "tab", "enter", "esc", "backspace", "delete", "space",
    "left", "right", "up", "down", "home", "end", "pageup", "pagedown",
    "f4", "f5", "f11", "f12"
  };

  private KeyLock() {}

  public static boolean isModifier(String mod) {
    return mod != null
        && (CTRL.equals(mod) || SHIFT.equals(mod) || ALT.equals(mod) || WIN.equals(mod));
  }

  public static boolean isBaseKey(String key) {
    if (key == null) return false;
    for (String k : BASE_KEYS) {
      if (k.equals(key)) return true;
    }
    return false;
  }

  /** Canonical, de-duplicated modifier string ("ctrl+shift") from any order / separators. */
  public static String normalize(String active) {
    if (active == null) return "";
    String lower = active.toLowerCase(Locale.ROOT);
    StringBuilder sb = new StringBuilder();
    for (String mod : ORDER) {
      if (containsToken(lower, mod)) {
        if (sb.length() > 0) sb.append('+');
        sb.append(mod);
      }
    }
    return sb.toString();
  }

  private static boolean containsToken(String active, String mod) {
    for (String part : active.split("\\+")) {
      if (part.trim().equals(mod)) return true;
    }
    return false;
  }

  /** Adds or removes one modifier (a tap toggles it) and returns the new canonical string. */
  public static String toggle(String active, String mod) {
    String canon = normalize(active);
    // v0.0.5: accept any case / padding for the modifier token ("SHIFT", " ctrl ").
    String m = mod == null ? "" : mod.trim().toLowerCase(Locale.ROOT);
    if (!isModifier(m)) return canon;
    List<String> list = new ArrayList<>();
    if (!canon.isEmpty()) {
      for (String p : canon.split("\\+")) list.add(p);
    }
    if (list.contains(m)) list.remove(m);
    else if (list.size() < ORDER.length) list.add(m);
    StringBuilder raw = new StringBuilder();
    for (String p : list) {
      if (raw.length() > 0) raw.append('+');
      raw.append(p);
    }
    return normalize(raw.toString());
  }

  public static boolean isEmpty(String active) {
    return normalize(active).isEmpty();
  }

  /** "Ctrl+Shift" for the status caption; "" when no modifier is armed. */
  public static String label(String active) {
    String canon = normalize(active);
    if (canon.isEmpty()) return "";
    StringBuilder sb = new StringBuilder();
    for (String p : canon.split("\\+")) {
      if (sb.length() > 0) sb.append('+');
      sb.append(p.equals(CTRL) ? "Ctrl" : p.equals(SHIFT) ? "Shift" : p.equals(ALT) ? "Alt" : "Win");
    }
    return sb.toString();
  }

  /** The combo action for armed modifiers + base key ("combo:ctrl+shift+t"), or null. */
  public static String actionFor(String active, String baseKey) {
    String canon = normalize(active);
    String key = baseKey == null ? "" : baseKey.trim().toLowerCase(Locale.ROOT);
    if (canon.isEmpty() || !isBaseKey(key)) return null;
    String action = "combo:" + canon + "+" + key;
    return action.length() <= MAX_ACTION ? action : null;
  }

  /**
   * Combo base key for a key-grid action: "arrow_left" → "left", "space" → "space",
   * "m" → "m"… null for actions that are already a combo (ctrl_c, alt_tab, show_desktop…).
   */
  public static String baseKeyForAction(String action) {
    if (action == null) return null;
    switch (action) {
      case "arrow_left":
        return "left";
      case "arrow_right":
        return "right";
      case "arrow_up":
        return "up";
      case "arrow_down":
        return "down";
      case "enter":
      case "esc":
      case "backspace":
      case "delete":
      case "tab":
      case "space":
      case "f11":
      case "m":
        return action;
      default:
        return isBaseKey(action) ? action : null;
    }
  }
}
