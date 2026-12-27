// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java one-tap shortcut presets (v0.1.13).
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * v0.1.13: the compact one-line shortcut preset bar shared by the keyboard card and its JVM
 * tests. Every preset is built only from actions the PC server already accepts:
 *
 * <ul>
 *   <li>plain / composed key actions in {@link RemoteProtocol#KEY_ACTIONS} ({@code alt_tab},
 *       {@code ctrl_c}, {@code ctrl_v}, {@code show_desktop}),</li>
 *   <li>server-validated modifier combos ({@code combo:shift+win+s} → Win+Shift+S,
 *       {@code combo:shift+win+left} / {@code combo:shift+win+right} → move the active window to
 *       the other monitor, {@code combo:win+p} → Windows display-mode menu). The Android
 *       {@link KeyLock#actionFor(String, String)} and the PC server's
 *       {@code padremote_core.parse_combo_action} use the same modifier / base-key tables, so
 *       nothing outside them can ever be sent,</li>
 *   <li>media keys in {@link RemoteProtocol#MEDIA_ACTIONS} ({@code prev}, {@code play_pause},
 *       {@code next}).</li>
 * </ul>
 *
 * <p>No Android imports: the desktop JVM tests check every preset against the protocol tables
 * and drive {@link #request(Preset)} for the exact JSON body the app sends.
 */
public final class ShortcutPresets {
  private ShortcutPresets() {}

  /** One preset button. {@code media} true → POST /api/media, false → POST /api/key. */
  public static final class Preset {
    /** Stable id used by the UI and the PWA ({@code data-preset}). */
    public final String id;
    /** {@link Lang} key of the visible label. */
    public final String labelKey;
    /** Whitelisted action sent to the PC server. */
    public final String action;
    /** True → /api/media, false → /api/key. */
    public final boolean media;
    /** True → multi-monitor group (Win+Shift+←/→, Win+P). */
    public final boolean monitor;

    Preset(String id, String labelKey, String action, boolean media, boolean monitor) {
      this.id = id;
      this.labelKey = labelKey;
      this.action = action;
      this.media = media;
      this.monitor = monitor;
    }

    /** Localized button label (never empty). */
    public String label() {
      return Lang.t(labelKey);
    }
  }

  /** Win+Shift+S — Windows screen-clipping capture. */
  public static final String COMBO_CAPTURE = "combo:shift+win+s";
  /** Win+Shift+← — move the active window to the monitor on the left. */
  public static final String COMBO_WINDOW_LEFT = "combo:shift+win+left";
  /** Win+Shift+→ — move the active window to the monitor on the right. */
  public static final String COMBO_WINDOW_RIGHT = "combo:shift+win+right";
  /** Win+P — Windows display-mode menu (duplicate / extend / second screen). */
  public static final String COMBO_DISPLAY_MODE = "combo:win+p";

  private static final Preset[] QUICK = {
    new Preset("alt_tab", "key_alt_tab", "alt_tab", false, false),
    new Preset("capture", "preset_capture", COMBO_CAPTURE, false, false),
    new Preset("copy", "key_ctrl_c", "ctrl_c", false, false),
    new Preset("paste", "key_ctrl_v", "ctrl_v", false, false),
    new Preset("desktop", "key_show_desktop", "show_desktop", false, false),
    new Preset("media_prev", "media_prev", "prev", true, false),
    new Preset("media_play", "media_play_pause", "play_pause", true, false),
    new Preset("media_next", "media_next", "next", true, false),
  };

  private static final Preset[] MONITOR = {
    new Preset("mon_left", "preset_move_left", COMBO_WINDOW_LEFT, false, true),
    new Preset("mon_right", "preset_move_right", COMBO_WINDOW_RIGHT, false, true),
    new Preset("screen_mode", "preset_screen_mode", COMBO_DISPLAY_MODE, false, true),
  };

  private static final List<Preset> QUICK_LIST =
      Collections.unmodifiableList(new ArrayList<>(Arrays.asList(QUICK)));
  private static final List<Preset> MONITOR_LIST =
      Collections.unmodifiableList(new ArrayList<>(Arrays.asList(MONITOR)));

  /** Frequently used shortcuts: window switch, capture, copy/paste, desktop, media. */
  public static List<Preset> quick() {
    return QUICK_LIST;
  }

  /** Multi-monitor presets: move the active window left/right, display-mode menu. */
  public static List<Preset> monitor() {
    return MONITOR_LIST;
  }

  /** Every preset (quick row followed by the multi-monitor row). */
  public static List<Preset> all() {
    List<Preset> out = new ArrayList<>(QUICK_LIST.size() + MONITOR_LIST.size());
    out.addAll(QUICK_LIST);
    out.addAll(MONITOR_LIST);
    return Collections.unmodifiableList(out);
  }

  /**
   * The exact request for a preset, or null when the action is not on the server whitelist.
   * Key presets go through {@link RemoteProtocol#key(String)} (validates
   * {@link RemoteProtocol#KEY_ACTIONS}) and media presets through
   * {@link RemoteProtocol#media(String)} (validates {@link RemoteProtocol#MEDIA_ACTIONS}).
   */
  public static RemoteProtocol.Request request(Preset preset) {
    if (preset == null) return null;
    return preset.media ? RemoteProtocol.media(preset.action) : RemoteProtocol.key(preset.action);
  }

  /** True when the preset may be pinned to "내 단축키 칩" (key presets only, never media). */
  public static boolean pinnable(Preset preset) {
    return preset != null && !preset.media && RemoteProtocol.KEY_ACTIONS.contains(preset.action);
  }

  /** Finds a preset by its stable id, or null. */
  public static Preset byId(String id) {
    if (id == null) return null;
    for (Preset p : all()) {
      if (p.id.equals(id)) return p;
    }
    return null;
  }
}
