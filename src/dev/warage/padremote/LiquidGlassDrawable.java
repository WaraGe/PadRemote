// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — Liquid Glass drawable (v0.1.18 crystal-glass pass):
// • 0 % gradient: every surface is a flat solid fill + solid rim + at most a 4 dp two-layer
//   shadow (elevation 0 flat / 4 dp floating). Every LinearGradient shader (sheen, bounce,
//   border, rim, fill) was removed.
// • App canvas stays pure #FFFFFF / #000000; cards are flat solid surface + 1 dp hairline.
// • The floating tab bar (capsule) and its selected pill are the ONLY surfaces with a specular
//   rim highlight + subtle lens glint, per user feedback: crisp translucent crystal glass with
//   no RenderEffect frost blur. Both the outer capsule and the selected pill are translucent
//   glass (the pill one step denser — never an opaque inverted pill). On software rendering
//   the capsule falls back to an opaque solid surface.
// • 0 % = opaque, 100 % = genuinely clear glass (tint alpha 0, rim/highlights remain).
// • Concentric radii (UiSpec): capsule 28 dp, pill 24 dp (28 − 4), card/dialog 24 dp.
// Pure Android API, zero external dependencies. onDraw() allocates nothing.
package dev.warage.padremote;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.Interpolator;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;

/**
 * One Drawable for every Liquid Glass surface: the floating bottom capsule navigation bar, its
 * high-contrast selection pill, cards and dialogs.
 *
 * <p>v0.1.18 (user feedback on the tab bar style):
 * <ul>
 *   <li>The frosty RenderEffect backdrop blur is gone — the tab bar is crisp translucent crystal
 *       glass ({@link #STYLE_CAPSULE}) or an opaque solid surface on software rendering.</li>
 *   <li>An iPhone-glass specular rim + small lens glint is drawn on the glass piece itself
 *       (capsule + selection pill only; cards and the app canvas stay flat, 0 % gradient).</li>
 *   <li>The selection pill is translucent crystal glass one step denser than the capsule
 *       ({@code 0x24000000} light / {@code 0x3DFFFFFF} dark) with a white rim highlight, a top
 *       lens glint and a crisp edge — never an opaque inverted pill. The selected tab's icon
 *       and label turn crisp solid (#111111 / #FFFFFF) while unselected tabs sit at ~55 %.</li>
 * </ul>
 *
 * <p>Transparency sliders: {@link #STYLE_CAPSULE} (dock channel) and {@link #STYLE_CARD} (card
 * channel) stay independent. {@link #STYLE_DIALOG} is always a solid opaque surface and is never
 * a preview target for either slider. The selection pill ({@link #STYLE_INDICATOR}) stays solid
 * high-contrast ink at every slider value.
 */
public final class LiquidGlassDrawable extends Drawable {

  /** Duration of the sliding tab selection indicator (legacy capsule mode). */
  public static final long INDICATOR_MS = 200L;

  /** Surface styles. */
  public static final int STYLE_CARD = 0;
  public static final int STYLE_CAPSULE = 1;
  public static final int STYLE_DIALOG = 2;
  /** v0.1.18: high-contrast selection pill of the floating tab bar (dock channel visuals). */
  public static final int STYLE_INDICATOR = 3;

  private static final Interpolator EASE = new AccelerateDecelerateInterpolator();

  /**
   * Live surfaces so the Settings transparency sliders can repaint every visible glass layer in
   * real time while dragging. Weak references only: a discarded screen's drawables are collected.
   */
  private static final ArrayList<WeakReference<LiquidGlassDrawable>> LIVE = new ArrayList<>();

  private final float density;
  private final int style;
  private final boolean dark;
  private final int elevation;

  private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint indicatorRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

  private final RectF glass = new RectF();
  private final RectF tmp = new RectF();
  private final RectF lens = new RectF();
  private final RectF indicator = new RectF();
  private final RectF shadowRect = new RectF();
  private final Path glassPath = new Path();

  private final float inset;
  private final float rimWidth;

  private int percent;
  private float radius;
  private int indicatorIndex;
  private int indicatorCount;
  private float indicatorPos;
  private ValueAnimator indicatorAnim;
  private int alpha = 255;
  private ColorFilter colorFilter;
  private int currentTier = UiSpec.GLASS_CRYSTAL;

  private LiquidGlassDrawable(boolean dark, int style, float density, int percent) {
    this.density = density;
    this.style = style;
    this.dark = dark;
    this.percent =
        style == STYLE_INDICATOR ? GlassOpacity.DIALOG_PERCENT : GlassOpacity.clamp(percent);
    // Only the floating dialog keeps a 4 dp shadow inside its own bounds; cards are flat (0 dp)
    // and the tab bar's 4 dp elevation shadow is drawn by the View outline (API 21+).
    this.elevation =
        style == STYLE_DIALOG
            ? UiSpec.ELEVATION_FLOATING
            : style == STYLE_CARD ? UiSpec.ELEVATION_CARD : UiSpec.ELEVATION_FLAT;
    this.inset = dp(style == STYLE_DIALOG ? UiSpec.ELEVATION_FLOATING_DP : 0f);
    // The crystal bar and its pill carry a 1.25 dp specular rim (user feedback: 1.25–1.5 dp);
    // flat cards and dialogs keep the 1 dp hairline.
    this.rimWidth =
        Math.max(1f, dp(style == STYLE_CAPSULE || style == STYLE_INDICATOR ? UiSpec.CRYSTAL_RIM_DP : 1f));

    fillPaint.setStyle(Paint.Style.FILL);
    rimPaint.setStyle(Paint.Style.STROKE);
    rimPaint.setStrokeWidth(rimWidth);
    highlightPaint.setStyle(Paint.Style.STROKE);
    highlightPaint.setStrokeWidth(Math.max(1f, dp(1.5f)));
    lensPaint.setStyle(Paint.Style.FILL);
    shadowPaint.setStyle(Paint.Style.FILL);
    indicatorPaint.setStyle(Paint.Style.FILL);
    indicatorRimPaint.setStyle(Paint.Style.STROKE);
    indicatorRimPaint.setStrokeWidth(rimWidth);

    indicatorPos = -1f;
    updateColors();
    LIVE.add(new WeakReference<>(this));
    if (LIVE.size() > 96) pruneLive();
  }

  /** Card surface: flat solid surface (light #F5F6F8 / dark #141414), 24 dp concentric radius. */
  public static LiquidGlassDrawable card(Context c) {
    return new LiquidGlassDrawable(
        ThemePreference.dark(c), STYLE_CARD, density(c), currentCardPercent(c));
  }

  /** Floating bottom navigation capsule: crystal glass, 28 dp outer radius (dock channel). */
  public static LiquidGlassDrawable capsule(Context c) {
    return new LiquidGlassDrawable(
        ThemePreference.dark(c), STYLE_CAPSULE, density(c), currentDockPercent(c));
  }

  /**
   * Legacy capsule with a built-in sliding indicator (kept for compatibility / tests). The
   * v0.1.18 tab bar uses {@link #capsule(Context)} + {@link #indicator(Context)} instead.
   */
  public static LiquidGlassDrawable capsule(Context c, int initialIndex, int count) {
    LiquidGlassDrawable d =
        new LiquidGlassDrawable(
            ThemePreference.dark(c), STYLE_CAPSULE, density(c), currentDockPercent(c));
    d.indicatorCount = Math.max(0, count);
    d.indicatorIndex = initialIndex;
    d.indicatorPos = initialIndex;
    return d;
  }

  /**
   * v0.1.18: selection pill of the floating tab bar — translucent crystal glass one step denser
   * than the outer capsule (0x24000000 light / 0x3DFFFFFF dark) with a white rim highlight, a
   * top lens glint and a crisp edge — never an opaque inverted pill. Concentric radius 24 dp.
   */
  public static LiquidGlassDrawable indicator(Context c) {
    return new LiquidGlassDrawable(
        ThemePreference.dark(c),
        STYLE_INDICATOR,
        density(c),
        LiquidGlassDrawable.currentDockPercent(c));
  }

  /**
   * Pop-up dialog surface (v1.2.2): always a solid opaque high-contrast surface. It is excluded
   * from both transparency sliders — see {@link GlassOpacity#DIALOG_PERCENT} /
   * {@link GlassOpacity#previewTargets}.
   */
  public static LiquidGlassDrawable dialog(Context c) {
    return new LiquidGlassDrawable(
        ThemePreference.dark(c), STYLE_DIALOG, density(c), GlassOpacity.DIALOG_PERCENT);
  }

  // ---------------------------------------------------------------- transparency preferences

  private static Map<String, ?> uiPrefs(Context c) {
    try {
      SharedPreferences p =
          c.getApplicationContext().getSharedPreferences(GlassOpacity.PREFS, Context.MODE_PRIVATE);
      // getAll() is type-safe: a value stored under the wrong type never throws ClassCastException.
      return p.getAll();
    } catch (RuntimeException e) {
      // v0.1.2: a broken prefs store falls back to the default transparency instead of crashing.
      return null;
    }
  }

  private static String text(Map<String, ?> all, String key) {
    if (all == null) return null;
    Object v = all.get(key);
    return v == null ? null : String.valueOf(v);
  }

  private static String preset(Map<String, ?> all, String key) {
    if (all == null) return null;
    Object v = all.get(key);
    return v instanceof String ? (String) v : null;
  }

  /** Reads the saved dock transparency 0–100 % (migrating the v1.2 single slider / v1.1 preset). */
  public static int currentDockPercent(Context c) {
    Map<String, ?> all = uiPrefs(c);
    return GlassOpacity.dockFromStored(
        text(all, GlassOpacity.KEY_DOCK),
        text(all, GlassOpacity.LEGACY_KEY),
        preset(all, GlassOpacity.LEGACY_PRESET_KEY));
  }

  /** Reads the saved card transparency 0–100 % (defaults to the readable card value). */
  public static int currentCardPercent(Context c) {
    return GlassOpacity.cardFromStored(text(uiPrefs(c), GlassOpacity.KEY_CARD));
  }

  /** Saves the dock transparency 0–100 % and drops the superseded v1.2 single-slider key. */
  public static void saveDockPercent(Context c, int percent) {
    c.getApplicationContext()
        .getSharedPreferences(GlassOpacity.PREFS, Context.MODE_PRIVATE)
        .edit()
        .putInt(GlassOpacity.KEY_DOCK, GlassOpacity.clamp(percent))
        .remove(GlassOpacity.LEGACY_KEY)
        .apply();
  }

  /** Saves the card transparency 0–100 %. */
  public static void saveCardPercent(Context c, int percent) {
    c.getApplicationContext()
        .getSharedPreferences(GlassOpacity.PREFS, Context.MODE_PRIVATE)
        .edit()
        .putInt(GlassOpacity.KEY_CARD, GlassOpacity.clamp(percent))
        .apply();
  }

  /**
   * Repaints only the dock surfaces (capsule + selection pill) at {@code percent} immediately
   * while the dock slider is dragged. Card surfaces are untouched.
   */
  public static void previewDockTransparency(int percent) {
    previewTransparency(percent, true);
  }

  /**
   * Repaints only the card surfaces at {@code percent} immediately while the card slider is
   * dragged. The dock capsule and every pop-up dialog are untouched.
   */
  public static void previewCardTransparency(int percent) {
    previewTransparency(percent, false);
  }

  private static void previewTransparency(int percent, boolean dockChannel) {
    int pct = GlassOpacity.clamp(percent);
    pruneLive();
    for (int i = 0; i < LIVE.size(); i++) {
      LiquidGlassDrawable d = LIVE.get(i).get();
      if (d == null || !GlassOpacity.previewTargets(d.isCapsule(), d.style, dockChannel)) continue;
      d.applyPercent(pct);
    }
  }

  /** True when this surface belongs to the floating capsule navigation bar (dock channel). */
  public boolean isCapsule() {
    return style == STYLE_CAPSULE || style == STYLE_INDICATOR;
  }

  /** True for the selection pill drawable (v0.1.18). */
  public boolean isIndicator() {
    return style == STYLE_INDICATOR;
  }

  private static void pruneLive() {
    for (int i = LIVE.size() - 1; i >= 0; i--) {
      if (LIVE.get(i).get() == null) LIVE.remove(i);
    }
  }

  /** Current transparency in percent (0..100). */
  public int transparencyPercent() {
    return percent;
  }

  /** Shadow tier: 0 flat (card, pill, capsule via View elevation), 2 floating dialog. */
  public int elevation() {
    return elevation;
  }

  /** Corner radius in px (concentric: capsule 28 dp, pill/card/dialog 24 dp). */
  public float cornerRadiusPx() {
    return radius;
  }

  /** Last drawn glass tier (crystal / opaque fallback / clear). */
  public int glassTier() {
    return currentTier;
  }

  private void applyPercent(int pct) {
    // Dialogs never follow a slider; the selection pill stays solid high-contrast ink.
    if (!GlassOpacity.followsSlider(style) || style == STYLE_INDICATOR) return;
    int p = GlassOpacity.clamp(pct);
    if (p == percent) return;
    percent = p;
    updateColors();
    invalidateSelf();
  }

  private float dp(float v) {
    return v * density;
  }

  private static float density(Context c) {
    return c.getResources().getDisplayMetrics().density;
  }

  // ---------------------------------------------------------------- sliding indicator (legacy)

  /**
   * Moves the built-in selection pill to {@code index} of {@code count} slots (legacy capsule
   * mode). With {@code animate} the pill glides over {@link #INDICATOR_MS} ms.
   */
  public void setIndicator(int index, int count, boolean animate) {
    if (count <= 0) {
      indicatorCount = 0;
      indicatorPos = -1f;
      return;
    }
    int target = Math.max(0, Math.min(count - 1, index));
    indicatorCount = count;
    indicatorIndex = target;
    if (indicatorAnim != null) {
      indicatorAnim.cancel();
      indicatorAnim = null;
    }
    if (!animate || indicatorPos < 0f || indicatorPos == target) {
      indicatorPos = target;
      invalidateSelf();
      return;
    }
    final float from = indicatorPos;
    final float to = target;
    ValueAnimator anim = ValueAnimator.ofFloat(from, to);
    anim.setDuration(INDICATOR_MS);
    anim.setInterpolator(EASE);
    anim.addUpdateListener(
        new ValueAnimator.AnimatorUpdateListener() {
          @Override
          public void onAnimationUpdate(ValueAnimator a) {
            indicatorPos = ((Float) a.getAnimatedValue()).floatValue();
            invalidateSelf();
          }
        });
    indicatorAnim = anim;
    anim.start();
  }

  /** Current indicator slot index (target while animating). */
  public int indicatorIndex() {
    return indicatorIndex;
  }

  /** Current (possibly mid-animation) indicator position in slot units. */
  public float indicatorPosition() {
    return indicatorPos;
  }

  @Override
  protected void onBoundsChange(Rect bounds) {
    super.onBoundsChange(bounds);
    // Floating dialogs reserve 4 dp inside their own bounds for the soft shadow; the tab bar
    // capsule, its pill and cards use the full bounds (0 dp flat / API elevation shadow).
    glass.set(
        bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset);
    float styleR = dp(styleRadiusDp());
    float maxR = Math.min(glass.width(), glass.height()) / 2f;
    radius = Math.max(0f, Math.min(styleR, maxR));
    glassPath.reset();
    glassPath.addRoundRect(glass, radius, radius, Path.Direction.CW);
    updateColors();
  }

  private int styleRadiusDp() {
    switch (style) {
      case STYLE_CAPSULE:
        return UiSpec.BAR_OUTER_RADIUS; // 28
      case STYLE_INDICATOR:
        return UiSpec.BAR_INNER_RADIUS; // 24 = 28 − 4
      case STYLE_CARD:
      case STYLE_DIALOG:
      default:
        return UiSpec.CARD_RADIUS; // 24
    }
  }

  /**
   * Builds flat solid fill/rim colors from the current transparency percent and the Drawable
   * alpha multiplier — never called from draw().
   *
   * <p>v0.1.19 audit (PadCTS v1.2.8 parity): {@link #setAlpha(int)} used to call
   * {@code Paint.setAlpha(alpha)} on every paint, which REPLACED the translucent crystal alpha
   * (capsule fill 0.22–0.35, pill 0x24 / 0x3D, rim, lens, hairline) with 255 and turned the glass
   * opaque. {@code alpha} is now a multiplier: every base alpha goes through
   * {@link UiSpec#scaleColorAlpha(int, int)}, so {@code setAlpha(255)} restores the exact
   * translucent colour and {@code setAlpha(0)} makes the surface fully transparent.
   */
  private void updateColors() {
    boolean capsule = style == STYLE_CAPSULE;
    boolean pill = style == STYLE_INDICATOR;
    boolean dialog = style == STYLE_DIALOG;

    int fillRgb;
    int fillAlpha;
    if (dialog) {
      fillRgb = dark ? UiSpec.DARK_SURFACE : 0xFFFFFFFF;
      fillAlpha = 255;
    } else if (pill) {
      fillRgb = dark ? UiSpec.DARK_PILL_FILL : UiSpec.LIGHT_PILL_FILL;
      fillAlpha = (fillRgb >>> 24) & 0xFF; // translucent glass pill (0x24 light / 0x3D dark)
    } else if (capsule) {
      fillRgb = dark ? UiSpec.DARK_CRYSTAL : 0xFFFFFFFF;
      fillAlpha = GlassOpacity.fillAlpha(STYLE_CAPSULE, percent);
    } else {
      fillRgb = dark ? UiSpec.DARK_SURFACE : UiSpec.LIGHT_SURFACE;
      fillAlpha = GlassOpacity.fillAlpha(STYLE_CARD, percent);
    }
    int fillColor = withAlpha(fillRgb, fillAlpha);
    int rimColor;
    int highlightColor;
    int lensColor;

    if (pill) {
      // Translucent glass pill: one step denser than the capsule + white rim highlight + lens.
      rimColor = dark ? 0x99FFFFFF : 0x66FFFFFF;
      highlightColor = dark ? 0xF2FFFFFF : 0xE6FFFFFF;
      lensColor = dark ? 0x4DFFFFFF : 0x99FFFFFF;
    } else if (capsule) {
      // Crystal glass rim: a visible hairline on the pure white canvas (light) and a bright
      // specular edge on the pure black canvas (dark); the top edge is highlighted in draw().
      rimColor = dark ? 0x52FFFFFF : 0xB3C4CBD4;
      highlightColor = dark ? 0xB3FFFFFF : 0xF2FFFFFF;
      lensColor = dark ? 0x2EFFFFFF : 0x99FFFFFF;
    } else {
      rimColor = dark ? UiSpec.DARK_HAIRLINE : UiSpec.LIGHT_HAIRLINE;
      highlightColor = 0x00000000;
      lensColor = 0x00000000;
    }

    // Shadow paint (dialogs only): two solid translucent layers, no blur. The layer alpha is set
    // in draw() through UiSpec.scaleAlpha so the Drawable alpha multiplier still applies.
    int shadowColor = dark ? 0xFF000000 : 0xFF0B2540;

    fillPaint.setColor(UiSpec.scaleColorAlpha(fillColor, alpha));
    rimPaint.setColor(UiSpec.scaleColorAlpha(rimColor, alpha));
    highlightPaint.setColor(UiSpec.scaleColorAlpha(highlightColor, alpha));
    lensPaint.setColor(UiSpec.scaleColorAlpha(lensColor, alpha));
    shadowPaint.setColor(UiSpec.scaleColorAlpha(shadowColor, alpha));

    // Legacy built-in sliding pill (STYLE_CAPSULE with indicatorCount > 1): translucent glass
    // pill one step denser than the capsule (never opaque).
    if (capsule) {
      double scale = 0.85 + 0.15 * (1.0 - GlassOpacity.clamp(percent) / 100.0);
      int base = dark ? UiSpec.DARK_PILL_FILL : UiSpec.LIGHT_PILL_FILL;
      indicatorPaint.setColor(
          UiSpec.scaleColorAlpha(
              withAlpha(base, (int) Math.round(((base >>> 24) & 0xFF) * scale)), alpha));
      indicatorRimPaint.setColor(UiSpec.scaleColorAlpha(dark ? 0x99FFFFFF : 0x66FFFFFF, alpha));
    }
  }

  @Override
  public void draw(Canvas canvas) {
    onDraw(canvas);
  }

  // No allocations here: every Paint, RectF and the glass Path is created in the constructor /
  // onBoundsChange / updateColors, and the legacy indicator uses the pre-allocated RectF.
  void onDraw(Canvas canvas) {
    if (glass.width() <= 0f || glass.height() <= 0f) return;

    final boolean hardware = canvas.isHardwareAccelerated();
    final boolean capsule = style == STYLE_CAPSULE;
    final boolean pill = style == STYLE_INDICATOR;
    final boolean glassy = capsule || pill;
    currentTier =
        glassy
            ? UiSpec.glassTier(hardware, percent)
            : (percent >= GlassOpacity.MAX ? GlassOpacity.fillAlpha(style, percent) == 0
                ? UiSpec.GLASS_CLEAR : UiSpec.GLASS_CRYSTAL : UiSpec.GLASS_CRYSTAL);

    // 1) Shadow tier — dialogs only (cards 0 dp, capsule/pill 0 dp inside the drawable; the tab
    //    bar View carries the single 4 dp floating elevation shadow). Two cheap solid layers,
    //    clipped OUT of the glass shape so the interior is never tinted.
    if (elevation >= UiSpec.ELEVATION_FLOATING) {
      float d = density;
      canvas.save();
      canvas.clipOutPath(glassPath);
      // Layer 2: soft 4 dp spread.
      float grow = d * UiSpec.ELEVATION_FLOATING_DP;
      shadowRect.set(
          glass.left - grow * 0.25f,
          glass.top + grow * 0.6f,
          glass.right + grow * 0.25f,
          glass.bottom + grow);
      shadowPaint.setAlpha(UiSpec.scaleAlpha(dark ? 26 : 14, alpha));
      canvas.drawRoundRect(shadowRect, radius + grow * 0.4f, radius + grow * 0.4f, shadowPaint);
      // Layer 1: contact shadow hugging the glass edge.
      shadowRect.set(
          glass.left, glass.top + d * 0.8f, glass.right, glass.bottom + d * 0.8f);
      shadowPaint.setAlpha(UiSpec.scaleAlpha(dark ? 38 : 22, alpha));
      canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint);
      canvas.restore();
    }

    // 2) Flat solid fill (no gradient shader anywhere). On software rendering the crystal
    //    capsule falls back to an opaque solid surface (readable without hardware compositing).
    int savedColor = fillPaint.getColor();
    if (style == STYLE_CAPSULE && currentTier == UiSpec.GLASS_OPAQUE_FALLBACK) {
      fillPaint.setColor(
          UiSpec.scaleColorAlpha(dark ? UiSpec.DARK_SURFACE : UiSpec.LIGHT_SURFACE, alpha));
    } else if (style == STYLE_CARD && !hardware) {
      fillPaint.setColor(
          UiSpec.scaleColorAlpha(dark ? UiSpec.DARK_SURFACE : UiSpec.LIGHT_SURFACE, alpha));
    }
    if (Color.alpha(fillPaint.getColor()) > 0) {
      canvas.drawRoundRect(glass, radius, radius, fillPaint);
    }
    fillPaint.setColor(savedColor);

    // 3) Solid 1 dp rim (kept at 100 % clear glass so the glass edge stays readable).
    float half = rimWidth / 2f;
    tmp.set(glass.left + half, glass.top + half, glass.right - half, glass.bottom - half);
    float rimR = Math.max(0f, radius - half);
    canvas.drawRoundRect(tmp, rimR, rimR, rimPaint);

    // 4) Specular rim highlight + subtle lens glint — TAB BAR CAPSULE AND SELECTION PILL ONLY.
    //    (Cards / dialogs / canvas stay at 0 % gradient and draw none of this.)
    if (glassy && currentTier != UiSpec.GLASS_OPAQUE_FALLBACK) {
      // 4a) Bright top specular arc: full rounded stroke clipped to the top 45 % of the glass.
      canvas.save();
      canvas.clipRect(glass.left, glass.top, glass.right, glass.top + glass.height() * 0.45f);
      float hw = Math.max(1f, dp(1.5f)) / 2f;
      tmp.set(glass.left + hw, glass.top + hw, glass.right - hw, glass.bottom - hw);
      canvas.drawRoundRect(tmp, Math.max(0f, radius - hw), Math.max(0f, radius - hw), highlightPaint);
      canvas.restore();
      // 4b) Lens glint: a small solid translucent rounded streak near the top-left corner.
      float lensW = Math.min(glass.width() * 0.30f, dp(56f));
      float lensH = Math.max(2f, dp(3f));
      lens.set(
          glass.left + radius * 0.55f,
          glass.top + dp(3f),
          glass.left + radius * 0.55f + lensW,
          glass.top + dp(3f) + lensH);
      canvas.drawRoundRect(lens, lensH / 2f, lensH / 2f, lensPaint);
    }

    // 5) Legacy sliding selection indicator (capsule with built-in pill); the v0.1.18 tab bar
    //    draws its selection pill in its own STYLE_INDICATOR View instead.
    if (style == STYLE_CAPSULE && indicatorCount > 1 && indicatorPos >= 0f) {
      float pad = dp(UiSpec.BAR_PADDING);
      float usable = glass.width() - pad * 2f;
      if (usable > 0f) {
        float slotW = usable / indicatorCount;
        float gap = dp(1f);
        float left = glass.left + pad + indicatorPos * slotW + gap;
        float right = glass.left + pad + (indicatorPos + 1f) * slotW - gap;
        if (right > left) {
          indicator.set(left, glass.top + pad, right, glass.bottom - pad);
          float ir = Math.min(indicator.height() / 2f, dp(UiSpec.BAR_INNER_RADIUS));
          canvas.drawRoundRect(indicator, ir, ir, indicatorPaint);
          float ih = indicatorRimPaint.getStrokeWidth() / 2f;
          tmp.set(
              indicator.left + ih,
              indicator.top + ih,
              indicator.right - ih,
              indicator.bottom - ih);
          canvas.drawRoundRect(
              tmp, Math.max(0f, ir - ih), Math.max(0f, ir - ih), indicatorRimPaint);
        }
      }
    }
  }

  /**
   * v0.1.19 audit: Drawable alpha is a MULTIPLIER over the translucent base colours, never a
   * replacement for them. Rebuilds every paint colour through {@link UiSpec#scaleColorAlpha}
   * (the old Paint.setAlpha(alpha) wiped the crystal glass alpha to 255 and made the bar opaque).
   */
  @Override
  public void setAlpha(int value) {
    alpha = Math.max(0, Math.min(255, value));
    updateColors();
    invalidateSelf();
  }

  @Override
  public int getAlpha() {
    return alpha;
  }

  @Override
  public void setColorFilter(ColorFilter cf) {
    colorFilter = cf;
    fillPaint.setColorFilter(cf);
    rimPaint.setColorFilter(cf);
    highlightPaint.setColorFilter(cf);
    lensPaint.setColorFilter(cf);
    shadowPaint.setColorFilter(cf);
    indicatorPaint.setColorFilter(cf);
    indicatorRimPaint.setColorFilter(cf);
    invalidateSelf();
  }

  @Override
  public ColorFilter getColorFilter() {
    return colorFilter;
  }

  @Override
  public int getOpacity() {
    return PixelFormat.TRANSLUCENT;
  }

  private static int withAlpha(int rgb, int alpha) {
    return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0x00FFFFFF);
  }

  private static int scaleAlpha(int color, double scale) {
    int a = (int) Math.round(Color.alpha(color) * scale);
    return (Math.max(0, Math.min(255, a)) << 24) | (color & 0x00FFFFFF);
  }
}
