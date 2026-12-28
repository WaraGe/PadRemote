// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/**
 * App background behind every card (v0.1.18).
 *
 * <p>v1.2.1 painted a coloured gradient with three radial orbs; v1.2.2 replaced it with a neutral
 * off-white / charcoal gradient; v0.1.18 follows the user's fixed rule — a <b>pure solid
 * {@code #FFFFFF}</b> canvas in light mode and a <b>pure solid {@code #000000}</b> canvas in dark
 * mode. No gradient shader, no orbs, no glow: {@link #draw(Canvas)} paints one flat rectangle and
 * allocates nothing. Cards stay readable through their flat surface fill (#F5F6F8 light /
 * #141414 dark) and 1 dp hairline (UiSpec).
 */
final class AmbientBackground extends Drawable {
  /** Pure white canvas in light mode — kept in sync with op_background in values/colors.xml. */
  public static final int LIGHT_BG = 0xFFFFFFFF;
  /** Pure black canvas in dark mode — kept in sync with op_background in values-night/colors.xml. */
  public static final int DARK_BG = 0xFF000000;

  private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private int width;
  private int height;

  AmbientBackground(Context c) {
    boolean dark = ThemePreference.dark(c);
    basePaint.setStyle(Paint.Style.FILL);
    basePaint.setColor(dark ? DARK_BG : LIGHT_BG);
  }

  @Override
  public void setBounds(int left, int top, int right, int bottom) {
    super.setBounds(left, top, right, bottom);
    width = Math.max(1, right - left);
    height = Math.max(1, bottom - top);
  }

  @Override
  public void draw(Canvas canvas) {
    if (width <= 0 || height <= 0) return;
    canvas.drawRect(0f, 0f, width, height, basePaint);
  }

  @Override
  public void setAlpha(int alpha) {
    basePaint.setAlpha(alpha);
    invalidateSelf();
  }

  @Override
  public int getAlpha() {
    return basePaint.getAlpha();
  }

  @Override
  public void setColorFilter(ColorFilter cf) {
    basePaint.setColorFilter(cf);
    invalidateSelf();
  }

  @Override
  public int getOpacity() {
    return PixelFormat.OPAQUE;
  }
}
