// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java design tokens for the v0.1.18 UI/UX rules (no Android imports).
package dev.warage.padremote;

/**
 * PadRemote v0.1.18 design tokens derived from the three UI references:
 *
 * <ul>
 *   <li><b>Concentric corners</b> (reel 1): a nested rounded box uses
 *       {@code inner = outer − padding}. Cards and dialogs are 24 dp with 16 dp padding, so
 *       boxes inside them use 8 dp. The floating liquid glass tab bar is 28 dp with 4 dp
 *       padding, so its selection pill is 24 dp (28 − 4) — the rn-liquid-glass-bottom-tabs
 *       geometry.</li>
 *   <li><b>Elevation</b> (reel 1): only two shadow levels — flat cards (0 dp + 1 dp hairline)
 *       and floating surfaces (4 dp: tab bar, dialog).</li>
 *   <li><b>Accent</b> (reel 1): one filled accent CTA per screen/section ({@code op_primary});
 *       the selected tab pill is a high-contrast inverted ink pill, not the accent colour.</li>
 *   <li><b>Spacing scale</b> (reel 2): margins and paddings use 8, 16 or 24 dp only. Items in
 *       the same group sit 8 dp apart; groups are separated by 24 dp. Every column shares one
 *       left start line. Touch targets are at least 48×48 dp and adjacent buttons keep at
 *       least 8 dp between them.</li>
 *   <li><b>Glass (v0.1.18 user feedback)</b>: the app canvas stays pure {@code #FFFFFF} /
 *       {@code #000000} and cards stay flat solid (0 % gradient). The floating tab bar alone is
 *       crisp translucent crystal glass — the RenderEffect frost blur is removed, and a thin
 *       specular rim + subtle lens glint is drawn on the glass piece itself. The selection pill
 *       is translucent glass too (never an opaque inverted pill). On software rendering the bar
 *       falls back to an opaque solid surface.</li>
 * </ul>
 */
public final class UiSpec {
  private UiSpec() {}

  // ---- Spacing scale (8 · 16 · 24 dp only) ----
  public static final int ONE = 8;
  public static final int TWO = 16;
  public static final int THREE = 24;
  public static final int[] SPACING_SCALE = {ONE, TWO, THREE};

  /** Same-group gap. */
  public static final int GROUP_GAP = ONE;

  /** Gap between two groups / sections / cards. */
  public static final int SECTION_GAP = THREE;

  /** Page side padding on narrow windows and on wide screens. */
  public static final int PAGE_SIDE_NARROW = ONE * 2;
  public static final int PAGE_SIDE_WIDE = THREE;

  // ---- Radii (concentric: inner = outer − padding) ----
  public static final int CARD_RADIUS = THREE; // 24
  public static final int CARD_PADDING = TWO; // 16
  public static final int INNER_RADIUS = CARD_RADIUS - CARD_PADDING; // 8

  public static final int BAR_OUTER_RADIUS = 28;
  public static final int BAR_PADDING = 4;
  public static final int BAR_INNER_RADIUS = BAR_OUTER_RADIUS - BAR_PADDING; // 24
  public static final int BAR_HEIGHT = 72; // 3 × 24
  public static final int BAR_BOTTOM_MARGIN = TWO; // 16
  public static final int BAR_MAX_WIDTH = 440;
  public static final int BAR_MIN_WIDTH = 240;

  public static final int DIALOG_RADIUS = CARD_RADIUS; // 24
  public static final int DIALOG_PADDING = CARD_PADDING; // 16
  public static final int DIALOG_INNER_RADIUS = DIALOG_RADIUS - DIALOG_PADDING; // 8

  /** Pill / capsule radius: fully rounded. */
  public static final int PILL_RADIUS = 999;

  // ---- Touch & button rules ----
  public static final int TOUCH_MIN = 48;
  public static final int BUTTON_HEIGHT = 48;
  public static final int BUTTON_GAP = ONE; // 8 dp between adjacent buttons

  // ---- Elevation: only two shadow levels (0 dp flat / 4 dp floating) ----
  public static final int ELEVATION_FLAT_DP = 0;
  public static final int ELEVATION_FLOATING_DP = 4;
  public static final int ELEVATION_FLAT = 0;
  public static final int ELEVATION_CARD = 1;
  public static final int ELEVATION_FLOATING = 2;

  // ---- Icon set (one 24dp Material set, consistent rendered sizes) ----
  public static final int ICON_INLINE = 20;
  public static final int ICON_HINT = 16;
  public static final int ICON_BUTTON = 24;
  public static final int ICON_TAB = 24;

  /** Scroll content bottom padding: bar 72 + margin 16 + breathing room 32 = 120 (5 × 24). */
  public static final int PAGE_BOTTOM_PADDING = THREE * 5;

  // ---- Pure solid canvas / surface tokens ----
  public static final int LIGHT_CANVAS = 0xFFFFFFFF;
  public static final int DARK_CANVAS = 0xFF000000;
  public static final int LIGHT_SURFACE = 0xFFF5F6F8;
  public static final int DARK_SURFACE = 0xFF141414;
  public static final int LIGHT_HAIRLINE = 0xFFE8EAED;
  public static final int DARK_HAIRLINE = 0xFF262626;
  /** Dark crystal capsule base: a slightly lifted neutral so the clear glass reads on black. */
  public static final int DARK_CRYSTAL = 0xFF1C1C1E;
  /**
   * v0.1.18 (selection-pill glass feedback): the selected pill is translucent crystal glass one
   * step denser than the outer capsule — never an opaque inverted pill.
   * Light 0x24000000 (≈14 % black), dark 0x3DFFFFFF (≈24 % white).
   */
  public static final int LIGHT_PILL_FILL = 0x24000000;
  public static final int DARK_PILL_FILL = 0x3DFFFFFF;
  /** Selected tab ink is a crisp solid; unselected tabs sit at about 55 % alpha. */
  public static final int LIGHT_TAB_SELECTED = 0xFF111111;
  public static final int DARK_TAB_SELECTED = 0xFFFFFFFF;
  public static final int LIGHT_TAB_UNSELECTED = 0x8C111111;
  public static final int DARK_TAB_UNSELECTED = 0x8CFFFFFF;
  /** Specular rim stroke width of the crystal glass bar / pill (1.25–1.5 dp). */
  public static final float CRYSTAL_RIM_DP = 1.25f; 

  // ---- Glass fallback tiers (v0.1.18: frost blur removed) ----
  /** Crisp translucent crystal glass (hardware accelerated). */
  public static final int GLASS_CRYSTAL = 1;
  /** Opaque solid surface fallback (software rendering). */
  public static final int GLASS_OPAQUE_FALLBACK = 0;
  /** 100 % clear transparency slider state: tint alpha 0, rim + highlights only. */
  public static final int GLASS_CLEAR = 2;

  /**
   * Concentric corner formula: the radius of a box nested inside an outer box of radius
   * {@code outerDp} with {@code paddingDp} of space between them.
   */
  public static int concentric(int outerDp, int paddingDp) {
    return Math.max(0, outerDp - paddingDp);
  }

  /** True when {@code dp} is one of the three spacing steps (8, 16, 24). */
  public static boolean isSpacing(int dp) {
    return dp == ONE || dp == TWO || dp == THREE;
  }

  /** Snaps a dp value to the nearest spacing step (ties round up: 12 → 16, 20 → 24). */
  public static int snapSpacing(int dp) {
    if (dp < (ONE + TWO) / 2) return ONE;
    if (dp < (TWO + THREE) / 2) return TWO;
    return THREE;
  }

  /** True when {@code dp} sits on the 8 dp grid (0 included). */
  public static boolean onGrid(int dp) {
    return dp >= 0 && dp % ONE == 0;
  }

  /** Elevation level for a surface role name: "flat", "card" or "floating". */
  public static int elevationFor(String role) {
    if ("card".equals(role)) return ELEVATION_CARD;
    if ("floating".equals(role)) return ELEVATION_FLOATING;
    return ELEVATION_FLAT;
  }

  /**
   * Glass tier of the floating tab bar (v0.1.18: no RenderEffect blur). Hardware-accelerated
   * rendering gets crisp translucent crystal glass; software rendering falls back to an opaque
   * solid surface; the 100 % transparency slider state draws the rim + highlights only.
   */
  public static int glassTier(boolean hardwareAccelerated, int percent) {
    if (percent >= GlassOpacity.MAX) return GLASS_CLEAR;
    return hardwareAccelerated ? GLASS_CRYSTAL : GLASS_OPAQUE_FALLBACK;
  }

  /** Name of a glass tier for diagnostics and tests. */
  public static String glassTierName(int tier) {
    if (tier == GLASS_CRYSTAL) return "crystal";
    if (tier == GLASS_CLEAR) return "clear";
    return "opaque";
  }

  /**
   * v0.1.19 audit (same root cause as PadCTS v1.2.8): {@code Drawable.setAlpha()} must scale the
   * base alpha, never replace it. The crystal capsule/pill fills are translucent by design
   * (0x24 / 0x3D …); {@code paint.setAlpha(255)} would turn the glass opaque. Multiplies an
   * 8-bit alpha channel by a Drawable alpha multiplier (0..255) with rounding and clamps.
   */
  public static int scaleAlpha(int baseAlpha, int drawableAlpha) {
    int a = Math.max(0, Math.min(255, baseAlpha));
    int m = Math.max(0, Math.min(255, drawableAlpha));
    return (int) Math.round(a * m / 255.0);
  }

  /** Multiplies the alpha channel of {@code argb} by {@code drawableAlpha} (0..255), keeping RGB. */
  public static int scaleColorAlpha(int argb, int drawableAlpha) {
    return (scaleAlpha((argb >>> 24) & 0xFF, drawableAlpha) << 24) | (argb & 0x00FFFFFF);
  }
}
