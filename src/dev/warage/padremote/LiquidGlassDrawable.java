// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.Interpolator;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;

/**
 * Liquid Glass surface for PadRemote (v1.2.1 — truly clear at 100 % transparency).
 *
 * <p>One Drawable draws every layer in a single pass with <b>zero allocations in
 * {@link #onDraw}</b>:
 * <ul>
 *   <li>a soft outer shadow (7 pre-allocated ambient rings + one tight contact shadow) clipped
 *       <b>outside</b> the glass path with {@code clipOutPath}, so the shadow never tints the
 *       inside of the glass (the v1.2 bug that turned a 100 % glass card/dock into a gray slab);
 *   <li>a translucent 3-stop tinted glass fill whose opacity follows the surface's own 0–100 %
 *       transparency ({@link GlassOpacity}: 0 % opaque → 100 % fill alpha 0, truly clear);
 *   <li>a multi-stop specular top sheen and a subtle bottom bounce highlight — both fade to 0 at
 *       100 % transparency so they never cloud the glass;
 *   <li>a 1 dp gradient specular border and a finer inner rim hairline inset just inside it,
 *       which stay crisp at every transparency;
 *   <li>an optional sliding selection indicator (200 ms animation) for the three-tab capsule bar.
 * </ul>
 *
 * <p><b>Two independent channels (v1.2.1):</b> {@link #STYLE_CAPSULE} (the floating dock) reads the
 * dock transparency; {@link #STYLE_CARD} reads the card transparency.
 * {@link #previewDockTransparency(int)} repaints only the capsule, while
 * {@link #previewCardTransparency(int)} repaints only the card surfaces, so dragging one slider
 * never makes the other surface disappear.
 *
 * <p><b>Pop-ups / dialogs are never slider-driven (v1.2.2):</b> {@link #STYLE_DIALOG} is always a
 * solid high-contrast surface (fill alpha 255, fixed {@link GlassOpacity#DIALOG_GLOSS} sheen) in
 * light and dark mode. Neither preview method touches a dialog drawable
 * ({@link GlassOpacity#previewTargets}), and {@link #applyPercent(int)} ignores dialogs.
 *
 * <p>Safe fallback on API 28–35: no RenderEffect / BlurMaskFilter / hardware-only shadow layer is
 * used, so it renders identically from Android 9 to Android 15 in dark and light themes with
 * crisp text contrast. (The floating dock's backdrop blur is a separate API 31+ view in
 * {@link GlassDock}; the glass layers themselves never ask for it.)
 */
public final class LiquidGlassDrawable extends Drawable {

  /** Duration of the sliding tab selection indicator. */
  public static final long INDICATOR_MS = 200L;

  /** Surface styles. */
  public static final int STYLE_CARD = 0;
  public static final int STYLE_CAPSULE = 1;
  public static final int STYLE_DIALOG = 2;

  private static final int SHADOW_RINGS = 7;
  private static final Interpolator EASE = new AccelerateDecelerateInterpolator();

  /**
   * Live surfaces so the Settings transparency sliders can repaint every visible glass layer in
   * real time while dragging. Weak references only: a discarded screen's drawables are collected.
   */
  private static final ArrayList<WeakReference<LiquidGlassDrawable>> LIVE = new ArrayList<>();

  private final float density;
  private final int style;
  private final boolean dark;
  private final float inset;
  private final float shadowStep;
  private final float shadowDy;
  private final float contactSpread;
  private final float contactDy;
  private final float borderWidth;
  private final float rimWidth;
  private final float rimInset;
  private final float indicatorPad;
  private final float indicatorGap;

  private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint bouncePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint contactPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint indicatorBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint[] shadowPaints = new Paint[SHADOW_RINGS];

  private final RectF glass = new RectF();
  private final RectF tmp = new RectF();
  private final RectF indicator = new RectF();
  private final RectF contactRect = new RectF();
  private final Path glassPath = new Path();

  // Palette (RGB carries the hue; alpha is applied from GlassOpacity at draw-shader build time).
  private final int fillRgb;
  private final int fillTopRgb;
  private final int fillBottomRgb;
  private final int sheenTop;
  private final int sheenMid;
  private final int bounceBottom;
  private final int borderTop;
  private final int borderMid;
  private final int borderBottom;
  private final int rimTop;
  private final int rimBottom;
  private final int indicatorFill;
  private final int indicatorBorder;

  private int percent;
  private float radius;
  private int indicatorIndex;
  private int indicatorCount;
  private float indicatorPos;
  private ValueAnimator indicatorAnim;
  private int alpha = 255;
  private ColorFilter colorFilter;

  private LiquidGlassDrawable(boolean dark, int style, float density, int percent) {
    this.density = density;
    this.style = style;
    this.dark = dark;
    this.percent = GlassOpacity.clamp(percent);
    this.inset = dp(style == STYLE_CARD ? 6f : style == STYLE_CAPSULE ? 7f : 8f);
    this.shadowStep = inset / (SHADOW_RINGS + 1f);
    this.shadowDy = Math.max(1f, dp(2f));
    this.contactSpread = dp(1.5f);
    this.contactDy = Math.max(1f, dp(2.5f));
    this.borderWidth = Math.max(1f, dp(1f));
    this.rimWidth = Math.max(1f, dp(0.75f));
    this.rimInset = dp(1.5f);
    this.indicatorPad = dp(4f);
    this.indicatorGap = dp(3f);

    if (dark) {
      fillRgb = 0x101010;
      fillTopRgb = 0x1E2024;
      fillBottomRgb = 0x0A0B0D;
      sheenTop = 0x42FFFFFF;
      sheenMid = 0x12FFFFFF;
      bounceBottom = 0x1CBFD8FF;
      borderTop = 0x8CFFFFFF;
      borderMid = 0x24FFFFFF;
      borderBottom = 0x47FFFFFF;
      rimTop = 0x4DFFFFFF;
      rimBottom = 0x0FFFFFFF;
      // v1.2.2: a stronger pill tint keeps the selected tab legible over a 100 % clear dock.
      indicatorFill = 0x4D8AB4F8;
      indicatorBorder = 0x998AB4F8;
    } else {
      fillRgb = 0xFFFFFF;
      fillTopRgb = 0xFFFFFF;
      fillBottomRgb = 0xEEF2F7;
      sheenTop = 0x99FFFFFF;
      sheenMid = 0x1AFFFFFF;
      bounceBottom = 0x2EFFFFFF;
      // v1.2.1: stronger light-mode edges so clear glass still reads on the pale ambient gradient.
      borderTop = 0xFFFFFFFF;
      borderMid = 0x475C7088;
      borderBottom = 0x8A708A9E;
      rimTop = 0xE6FFFFFF;
      rimBottom = 0x337A8B9E;
      indicatorFill = 0x4D1B5FA8;
      indicatorBorder = 0xAA1B5FA8;
    }
    int shadowColor = dark ? 0x66000000 : 0x260B2540;
    contactPaint.setStyle(Paint.Style.FILL);
    contactPaint.setColor(dark ? 0x52000000 : 0x2B0B2540);

    fillPaint.setStyle(Paint.Style.FILL);
    sheenPaint.setStyle(Paint.Style.FILL);
    bouncePaint.setStyle(Paint.Style.FILL);
    borderPaint.setStyle(Paint.Style.STROKE);
    borderPaint.setStrokeWidth(borderWidth);
    rimPaint.setStyle(Paint.Style.STROKE);
    rimPaint.setStrokeWidth(rimWidth);
    indicatorPaint.setStyle(Paint.Style.FILL);
    indicatorPaint.setColor(indicatorFill);
    indicatorBorderPaint.setStyle(Paint.Style.STROKE);
    indicatorBorderPaint.setStrokeWidth(Math.max(1f, dp(1f)));
    indicatorBorderPaint.setColor(indicatorBorder);

    int baseAlpha = Color.alpha(shadowColor);
    int rgb = shadowColor & 0x00FFFFFF;
    for (int i = 0; i < SHADOW_RINGS; i++) {
      // Innermost ring gets the largest weight, outermost the smallest -> soft falloff.
      int weight = SHADOW_RINGS - i;
      int a = baseAlpha * weight / (SHADOW_RINGS * (SHADOW_RINGS + 1) / 2);
      Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
      p.setStyle(Paint.Style.FILL);
      p.setColor((a << 24) | rgb);
      shadowPaints[i] = p;
    }
    indicatorPos = -1f;
    LIVE.add(new WeakReference<>(this));
    if (LIVE.size() > 96) pruneLive();
  }

  /** Card surface: translucent glass with a soft shadow, 22dp corners (card transparency channel). */
  public static LiquidGlassDrawable card(Context c) {
    return new LiquidGlassDrawable(
        ThemePreference.dark(c), STYLE_CARD, density(c), currentCardPercent(c));
  }

  /** Floating bottom navigation capsule (fully rounded) with a sliding selection indicator (dock channel). */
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
   * Pop-up dialog surface (v1.2.2): always a solid opaque high-contrast surface with a fixed
   * subtle gloss. It is excluded from both transparency sliders — see
   * {@link GlassOpacity#DIALOG_PERCENT} / {@link GlassOpacity#previewTargets}.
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
   * while the dock slider is dragged. Card surfaces are untouched. Caller persists the value
   * with {@link #saveDockPercent}.
   */
  public static void previewDockTransparency(int percent) {
    previewTransparency(percent, true);
  }

  /**
   * Repaints only the card surfaces at {@code percent} immediately while the card slider is
   * dragged. The dock capsule and every pop-up dialog are untouched (v1.2.2). Caller persists
   * with {@link #saveCardPercent}.
   */
  public static void previewCardTransparency(int percent) {
    previewTransparency(percent, false);
  }

  private static void previewTransparency(int percent, boolean dockChannel) {
    int pct = GlassOpacity.clamp(percent);
    pruneLive();
    for (int i = 0; i < LIVE.size(); i++) {
      LiquidGlassDrawable d = LIVE.get(i).get();
      // v1.2.2: dialogs are never preview targets for either slider (GlassOpacity.previewTargets).
      if (d == null || !GlassOpacity.previewTargets(d.isCapsule(), d.style, dockChannel)) continue;
      d.applyPercent(pct);
    }
  }

  /** True when this surface is the floating capsule navigation bar (dock channel). */
  public boolean isCapsule() {
    return style == STYLE_CAPSULE;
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

  private void applyPercent(int pct) {
    // v1.2.2: a dialog surface is fixed opaque and can never be made transparent by a preview.
    if (!GlassOpacity.followsSlider(style)) return;
    int p = GlassOpacity.clamp(pct);
    if (p == percent) return;
    percent = p;
    buildShaders();
    invalidateSelf();
  }

  private float dp(float v) {
    return v * density;
  }

  private static float density(Context c) {
    return c.getResources().getDisplayMetrics().density;
  }

  private static int withAlpha(int rgb, int alpha) {
    return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0x00FFFFFF);
  }

  private static int scaleAlpha(int color, double scale) {
    int a = (int) Math.round(Color.alpha(color) * scale);
    return (Math.max(0, Math.min(255, a)) << 24) | (color & 0x00FFFFFF);
  }

  // ---------------------------------------------------------------- sliding indicator

  /**
   * Moves the selection indicator to {@code index} of {@code count} slots. With {@code animate}
   * the pill glides from its current position over {@link #INDICATOR_MS} ms (200ms).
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
  protected void onBoundsChange(android.graphics.Rect bounds) {
    super.onBoundsChange(bounds);
    // Reserve a small inset inside the View bounds for the soft outer shadow, so the shadow is
    // never clipped by the parent (clipChildren) on any API level.
    glass.set(
        bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset);
    float r = style == STYLE_CAPSULE ? glass.height() / 2f : dp(style == STYLE_CARD ? 22f : 30f);
    float maxR = Math.min(glass.width(), glass.height()) / 2f;
    if (r > maxR) r = maxR;
    radius = Math.max(0f, r);
    // The glass outline path is what onDraw clips the outer shadows against (v1.2.1).
    glassPath.reset();
    glassPath.addRoundRect(glass, radius, radius, Path.Direction.CW);
    buildShaders();
  }

  /** Builds every gradient shader for the current bounds and transparency (no draw-time work). */
  private void buildShaders() {
    if (glass.width() <= 0f || glass.height() <= 0f) return;
    final float h = glass.height();
    final int fillAlpha = GlassOpacity.fillAlpha(style, percent);
    final int cTop = withAlpha(fillTopRgb, fillAlpha);
    final int cMid = withAlpha(fillRgb, fillAlpha);
    final int cBottom = withAlpha(fillBottomRgb, fillAlpha);
    fillPaint.setShader(
        new LinearGradient(
            0f,
            glass.top,
            0f,
            glass.bottom,
            new int[] {cTop, cMid, cBottom},
            new float[] {0f, 0.42f, 1f},
            Shader.TileMode.CLAMP));

    // v1.2.1: highlight scale reaches 0.0 at 100 % so sheen/bounce vanish completely (no haze).
    // v1.2.2: dialogs use the fixed subtle DIALOG_GLOSS instead of the slider value.
    final double hs = GlassOpacity.highlightScale(style, percent);
    sheenPaint.setShader(
        new LinearGradient(
            0f,
            glass.top,
            0f,
            glass.top + h * 0.32f,
            new int[] {scaleAlpha(sheenTop, hs), scaleAlpha(sheenMid, hs), 0x00FFFFFF},
            new float[] {0f, 0.5f, 1f},
            Shader.TileMode.CLAMP));

    final int bounceLow = scaleAlpha(bounceBottom, hs);
    bouncePaint.setShader(
        new LinearGradient(
            0f,
            glass.bottom - h * 0.24f,
            0f,
            glass.bottom,
            new int[] {withAlpha(bounceBottom & 0x00FFFFFF, 0), bounceLow},
            null,
            Shader.TileMode.CLAMP));

    borderPaint.setShader(
        new LinearGradient(
            glass.left,
            glass.top,
            glass.right,
            glass.bottom,
            new int[] {borderTop, borderMid, borderBottom},
            new float[] {0f, 0.48f, 1f},
            Shader.TileMode.CLAMP));

    rimPaint.setShader(
        new LinearGradient(
            0f,
            glass.top,
            0f,
            glass.bottom,
            new int[] {rimTop, rimBottom},
            new float[] {0f, 1f},
            Shader.TileMode.CLAMP));

    // The selected-tab pill stays a clear tinted glass pill: its fill fades with dock
    // transparency (min 45 % of the base alpha), its crisp border stays visible.
    if (style == STYLE_CAPSULE) {
      double ind = GlassOpacity.indicatorFillScale(percent);
      indicatorPaint.setColor(scaleAlpha(indicatorFill, ind));
    } else {
      indicatorPaint.setColor(indicatorFill);
    }
  }

  @Override
  public void draw(Canvas canvas) {
    onDraw(canvas);
  }

  // No allocations here: every Paint, shader, RectF and the glass Path is created in the
  // constructor / onBoundsChange / buildShaders, and the indicator uses the pre-allocated RectF.
  void onDraw(Canvas canvas) {
    if (glass.width() <= 0f || glass.height() <= 0f) return;

    // 1-2) Soft outer shadows, clipped OUTSIDE the glass outline: the 7 ambient rings and the
    // tight contact shadow must never be painted under the translucent/clear glass interior
    // (v1.2.1 fix — that inner shadow made 100 % glass look like an opaque gray slab).
    canvas.save();
    canvas.clipOutPath(glassPath);
    for (int i = SHADOW_RINGS - 1; i >= 0; i--) {
      float spread = shadowStep * (i + 1);
      tmp.set(
          glass.left - spread,
          glass.top - spread + shadowDy,
          glass.right + spread,
          glass.bottom + spread + shadowDy);
      canvas.drawRoundRect(tmp, radius + spread, radius + spread, shadowPaints[i]);
    }
    // Tight contact shadow directly under the surface (depth), also outside only.
    contactRect.set(
        glass.left - contactSpread,
        glass.top - contactSpread + contactDy,
        glass.right + contactSpread,
        glass.bottom + contactSpread + contactDy);
    canvas.drawRoundRect(
        contactRect, radius + contactSpread, radius + contactSpread, contactPaint);
    canvas.restore();

    // 3) Translucent tinted glass fill (3-stop vertical gradient, alpha from the slider).
    // At 100 % the fill alpha is 0 while the border/rim below stay crisp.
    canvas.drawRoundRect(glass, radius, radius, fillPaint);
    // 4) Top specular sheen (vanishes at 100 % rather than leaving any haze).
    if (GlassOpacity.highlightScale(style, percent) > 0.001) {
      canvas.drawRoundRect(glass, radius, radius, sheenPaint);
      // 5) Subtle bottom bounce highlight.
      canvas.drawRoundRect(glass, radius, radius, bouncePaint);
    }
    // 6) Fine inner rim hairline.
    tmp.set(
        glass.left + rimInset,
        glass.top + rimInset,
        glass.right - rimInset,
        glass.bottom - rimInset);
    float rimR = Math.max(0f, radius - rimInset);
    canvas.drawRoundRect(tmp, rimR, rimR, rimPaint);
    // 7) 1dp specular gradient border (inset by half a stroke so it stays inside the glass).
    float half = borderWidth / 2f;
    tmp.set(glass.left + half, glass.top + half, glass.right - half, glass.bottom - half);
    canvas.drawRoundRect(tmp, Math.max(0f, radius - half), Math.max(0f, radius - half), borderPaint);

    // 8) Sliding selection indicator (nav capsule only).
    if (indicatorCount > 1 && indicatorPos >= 0f) {
      float usable = glass.width() - indicatorPad * 2f;
      if (usable > 0f) {
        float slotW = usable / indicatorCount;
        float left = glass.left + indicatorPad + indicatorPos * slotW + indicatorGap;
        float right = glass.left + indicatorPad + (indicatorPos + 1f) * slotW - indicatorGap;
        if (right > left) {
          indicator.set(left, glass.top + indicatorPad, right, glass.bottom - indicatorPad);
          float ir = Math.min(indicator.height() / 2f, dp(18f));
          canvas.drawRoundRect(indicator, ir, ir, indicatorPaint);
          float ih = indicatorBorderPaint.getStrokeWidth() / 2f;
          tmp.set(
              indicator.left + ih,
              indicator.top + ih,
              indicator.right - ih,
              indicator.bottom - ih);
          canvas.drawRoundRect(
              tmp, Math.max(0f, ir - ih), Math.max(0f, ir - ih), indicatorBorderPaint);
        }
      }
    }
  }

  @Override
  public void setAlpha(int value) {
    alpha = Math.max(0, Math.min(255, value));
    fillPaint.setAlpha(alpha);
    sheenPaint.setAlpha(alpha);
    bouncePaint.setAlpha(alpha);
    borderPaint.setAlpha(alpha);
    rimPaint.setAlpha(alpha);
    contactPaint.setAlpha(alpha);
    indicatorPaint.setAlpha(alpha);
    indicatorBorderPaint.setAlpha(alpha);
    for (int i = 0; i < SHADOW_RINGS; i++) shadowPaints[i].setAlpha(alpha);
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
    sheenPaint.setColorFilter(cf);
    bouncePaint.setColorFilter(cf);
    borderPaint.setColorFilter(cf);
    rimPaint.setColorFilter(cf);
    contactPaint.setColorFilter(cf);
    indicatorPaint.setColorFilter(cf);
    indicatorBorderPaint.setColorFilter(cf);
    for (int i = 0; i < SHADOW_RINGS; i++) shadowPaints[i].setColorFilter(cf);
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
}
