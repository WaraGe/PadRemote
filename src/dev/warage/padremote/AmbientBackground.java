// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Clean neutral app background behind the glass (v1.2.2).
 *
 * <p>v1.2.1 painted a coloured sky/lavender/silver gradient with three radial orbs. That looked
 * gaudy and dated, so v1.2.2 strips every coloured gradient and orb: light mode is a calm neutral
 * off-white ({@code #F7F8FA} → {@code #F5F6F8}) and dark mode a deep neutral charcoal
 * ({@code #101216} → {@code #0C0E12}), like stock iOS / Android. The clear glass dock and cards
 * still have something neutral to distinguish their border and rim against, while no hue ever
 * tints the UI.
 *
 * <p>The shader is built once per bounds change; {@link #draw(Canvas)} allocates nothing. Pure
 * gradient drawing — no blur filter, no RenderEffect, safe on API 28–35.
 */
final class AmbientBackground extends Drawable {
  /** Light mode: clean neutral white/off-white palette (top → bottom). */
  public static final int LIGHT_TOP = 0xFFF7F8FA;
  public static final int LIGHT_BOTTOM = 0xFFF5F6F8;
  /** Dark mode: clean deep neutral charcoal palette (top → bottom). */
  public static final int DARK_TOP = 0xFF101216;
  public static final int DARK_BOTTOM = 0xFF0C0E12;

  private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final int topColor;
  private final int bottomColor;
  private int width;
  private int height;

  AmbientBackground(Context c) {
    boolean dark = ThemePreference.dark(c);
    topColor = dark ? DARK_TOP : LIGHT_TOP;
    bottomColor = dark ? DARK_BOTTOM : LIGHT_BOTTOM;
    basePaint.setStyle(Paint.Style.FILL);
    basePaint.setDither(true);
  }

  @Override
  public void setBounds(int left, int top, int right, int bottom) {
    super.setBounds(left, top, right, bottom);
    width = Math.max(1, right - left);
    height = Math.max(1, bottom - top);
    rebuild();
  }

  private void rebuild() {
    basePaint.setShader(
        new LinearGradient(
            0f,
            0f,
            0f,
            height,
            new int[] {topColor, bottomColor},
            new float[] {0f, 1f},
            Shader.TileMode.CLAMP));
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
