// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java model of the Liquid Glass transparency preferences (no Android imports).
package dev.warage.padremote;

/**
 * Liquid Glass transparency preferences for PadRemote v1.2.2: <b>two independent 0–100 % values</b>.
 *
 * <ul>
 *   <li><b>Dock</b> ({@link #KEY_DOCK}) — the floating bottom capsule bar, its sliding selection
 *       pill and the blur backdrop behind it. Dragging the dock slider never touches the cards.
 *   <li><b>Card</b> ({@link #KEY_CARD}) — the Liquid Glass card surfaces.
 * </ul>
 *
 * <p><b>Pop-ups / dialogs are excluded from both sliders (v1.2.2).</b> Every modal dialog (the
 * launch update pop-up, the signer-mismatch dialog, the install-permission dialog and any other
 * {@code STYLE_DIALOG} surface) is always a high-contrast opaque solid — fill alpha 255, with only
 * a fixed {@link #DIALOG_GLOSS} sheen — in light and dark mode, whatever the dock or card sliders
 * say. {@link #previewTargets(boolean, int, boolean)} returns false for {@code STYLE_DIALOG} in
 * both channels, so neither slider preview ever repaints a dialog.
 *
 * <p><b>0 %</b> is fully opaque (fill alpha 255). <b>100 %</b> is truly clear glass: the card and
 * dock fill alpha, top sheen, bottom bounce and the dock blur backdrop all drop to 0, so what is
 * behind shows through sharp and unclouded. Only the crisp 1 dp specular border, the inner rim
 * hairline and the soft outer shadow remain.
 *
 * <p>Migration: the v1.2 single slider ({@link #LEGACY_KEY}, {@code glass_pct}) and the v1.1
 * preset string ({@link #LEGACY_PRESET_KEY}, {@code glass} = clear/medium/dense) belong to the
 * dock channel only. A user who left the old single slider at 100 % gets a crystal-clear dock
 * but keeps the readable {@link #DEFAULT_CARD} card transparency — the card value never inherits
 * the old single slider.
 *
 * <p>Kept pure Java so clamping, migration, dialog exclusion and the per-percent alpha helpers are
 * covered by the desktop JVM tests ({@code PadCtsTest.eleventhRound}).
 */
public final class GlassOpacity {
  public static final String PREFS = "ui";
  /** Integer key: bottom dock transparency 0–100 %. */
  public static final String KEY_DOCK = "dock_glass_pct";
  /** Integer key: card surface transparency 0–100 %. */
  public static final String KEY_CARD = "card_glass_pct";
  /** v1.2 single-slider key; read once as the dock value when {@link #KEY_DOCK} is missing. */
  public static final String LEGACY_KEY = "glass_pct";
  /** v1.1 preset string key ("clear" / "medium" / "dense"). */
  public static final String LEGACY_PRESET_KEY = "glass";

  public static final int MIN = 0;
  public static final int MAX = 100;
  /** Returned by {@link #parse(String)} for missing / non-numeric text. */
  public static final int INVALID = Integer.MIN_VALUE;

  /** Dock default: half transparent — visibly glassy yet comfortable to read tabs over content. */
  public static final int DEFAULT_DOCK = 50;
  /** Card default: 20 % transparency — crisp text on the neutral background, clearly glass. */
  public static final int DEFAULT_CARD = 20;

  /**
   * Dialogs are never slider-driven (v1.2.2): they always draw at this fixed transparency (0 % =
   * completely opaque) so a pop-up over a dimmed screen is equally crisp at every slider value.
   */
  public static final int DIALOG_PERCENT = 0;
  /**
   * Fixed, very light gloss for dialog surfaces (v1.2.2): 30 % of the normal sheen/bounce, so a
   * dialog keeps a subtle glass polish while staying a solid high-contrast surface.
   */
  public static final double DIALOG_GLOSS = 0.30;

  /** Surface style indices, matching {@code LiquidGlassDrawable.STYLE_*}. */
  public static final int STYLE_CARD = 0;
  public static final int STYLE_CAPSULE = 1;
  public static final int STYLE_DIALOG = 2;

  /**
   * Fill alpha (0..255) at 100 % transparency: cards and the dock reach 0 (true clear glass — the
   * border, rim and outer shadow still read as glass). Dialogs are never transparent: they always
   * return 255 through the explicit dialog branch in {@link #fillAlpha(int, int)}.
   */
  private static final int[] FLOOR_ALPHA = {0, 0, 255};

  private GlassOpacity() {}

  /** Clamps any progress value to the valid 0–100 % range. */
  public static int clamp(int percent) {
    return percent < MIN ? MIN : Math.min(percent, MAX);
  }

  /**
   * Parses a stored percentage; returns {@link #INVALID} when the text is missing or not a number.
   * Any number (including -7 or 199) is returned as-is so the callers can clamp it.
   */
  public static int parse(String raw) {
    if (raw == null) return INVALID;
    String s = raw.trim();
    if (s.isEmpty()) return INVALID;
    try {
      return Integer.parseInt(s);
    } catch (NumberFormatException e) {
      return INVALID;
    }
  }

  /**
   * Maps a legacy three-step preset to a natural percentage: "clear" was the most see-through
   * (83 %), "medium" matches the dock default, "dense" was the most opaque (22 %). Unknown or
   * null names return -1.
   */
  public static int legacyPercent(String preset) {
    if (preset == null) return -1;
    String s = preset.trim().toLowerCase(java.util.Locale.ROOT);
    if ("clear".equals(s)) return 83;
    if ("medium".equals(s)) return DEFAULT_DOCK;
    if ("dense".equals(s)) return 22;
    return -1;
  }

  /**
   * Dock transparency from the stored values: the dock key wins when valid, otherwise the v1.2
   * single slider ({@code legacyPercent}) is migrated, otherwise the v1.1 preset string, otherwise
   * {@link #DEFAULT_DOCK}.
   */
  public static int dockFromStored(String rawDock, String legacyPercent, String legacyPreset) {
    int own = parse(rawDock);
    if (own != INVALID) return clamp(own);
    int legacy = parse(legacyPercent);
    if (legacy != INVALID) return clamp(legacy);
    int migrated = legacyPercent(legacyPreset);
    return migrated >= 0 ? clamp(migrated) : DEFAULT_DOCK;
  }

  /**
   * Card transparency from the stored card key only; missing / invalid falls back to
   * {@link #DEFAULT_CARD}. The v1.2 single-slider value is deliberately NOT inherited, so a
   * 100 % old slider never wipes out the card surfaces after the update.
   */
  public static int cardFromStored(String rawCard) {
    int own = parse(rawCard);
    return own != INVALID ? clamp(own) : DEFAULT_CARD;
  }

  /**
   * Transparency used for the dialog glass (v1.2.2): always {@link #DIALOG_PERCENT} (0 %, fully
   * opaque). The card slider value is intentionally ignored — pop-ups never fade (the v1.2.1
   * "follow the card value up to 50 %" rule made the update pop-up see-through over a dimmed
   * screen).
   */
  public static int dialogPercent(int cardPercent) {
    return DIALOG_PERCENT;
  }

  /** True when a surface style follows the transparency sliders (cards and dock do, dialogs don't). */
  public static boolean followsSlider(int style) {
    return style != STYLE_DIALOG;
  }

  /**
   * Whether a live transparency preview for {@code dockChannel} (true = dock slider, false = card
   * slider) should repaint a surface with the given capsule flag and style. Dialogs are never a
   * preview target in either channel; the dock slider only repaints capsules and the card slider
   * only repaints cards.
   */
  public static boolean previewTargets(boolean isCapsule, int style, boolean dockChannel) {
    if (style == STYLE_DIALOG) return false;
    return isCapsule == dockChannel;
  }

  /**
   * Fill alpha (0..255) of the glass tint at {@code percent}: 255 (fully opaque) at 0 % down to
   * the style's floor at 100 %. Dialogs are always 255 — they never follow either slider.
   * Monotonic for the slider-driven styles: a higher transparency never makes the fill denser.
   */
  public static int fillAlpha(int style, int percent) {
    int s = style < STYLE_CARD || style > STYLE_DIALOG ? STYLE_CARD : style;
    if (s == STYLE_DIALOG) return 255;
    int p = clamp(percent);
    int floor = FLOOR_ALPHA[s];
    int alpha = floor + (int) Math.round((255 - floor) * (1.0 - p / 100.0));
    return Math.max(floor, Math.min(255, alpha));
  }

  /**
   * Multiplier for the decorative sheen and bottom bounce: 1.0 at 0 %, 0.0 at 100 %. At full
   * transparency the highlights vanish completely so the glass is not clouded by white haze.
   */
  public static double highlightScale(int percent) {
    return 1.0 - (clamp(percent) / 100.0);
  }

  /**
   * Highlight multiplier for a surface style (v1.2.2): dialogs keep a fixed subtle
   * {@link #DIALOG_GLOSS}; cards and the dock follow their slider value.
   */
  public static double highlightScale(int style, int percent) {
    if (style == STYLE_DIALOG) return DIALOG_GLOSS;
    return highlightScale(percent);
  }

  /**
   * Backdrop blur strength for the floating dock: 1.0 at 0 %, 0.0 at 100 %. At 100 % the blur
   * layer is skipped entirely, so scrolled cards and text behind the dock stay sharp.
   */
  public static float backdropAlpha(int dockPercent) {
    return (float) (1.0 - (clamp(dockPercent) / 100.0));
  }

  /**
   * Fill multiplier of the selected-tab pill (v1.2.2): 1.0 at 0 % down to 0.75 at 100 %, so the
   * selected tab stays a clearly tinted, outlined pill over whatever scrolls behind a crystal-clear
   * dock (v1.2.1's 0.45 floor left the pill almost invisible over content).
   */
  public static double indicatorFillScale(int dockPercent) {
    return 0.75 + 0.25 * (1.0 - (clamp(dockPercent) / 100.0));
  }

  /** Display string for a live percentage value, e.g. "45%". */
  public static String label(int percent) {
    return clamp(percent) + "%";
  }
}
