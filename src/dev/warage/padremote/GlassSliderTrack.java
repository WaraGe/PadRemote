// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

/**
 * PadRemote — pure-Java geometry of the Liquid Glass slider track ({@code Views.SliderTrack}).
 *
 * <p><b>v1.2.3 fix:</b> a platform SeekBar ({@code ProgressBar.updateDrawableBounds}) hands its
 * progress drawable the <b>whole content height</b> of the view, and {@code AbsSeekBar.onMeasure}
 * keeps that content at least as tall as the thumb (26 dp) — plus the 12 dp top/bottom padding.
 * v1.2.1/v1.2.2 drew the track from {@code bounds.top} to {@code bounds.bottom} with
 * {@code radius = bounds.height() / 2}, so the "8 dp rounded track" actually painted a
 * <b>26 dp tall</b> pill (as tall as the thumb), and the small-value fill stub ({@code 2 × radius})
 * was 26 dp wide. The track is now always painted at its design thickness (8 dp), vertically
 * centred inside the bounds, with a radius of half that thickness and a fill stub of one
 * thickness — so the 26 dp round thumb sits centred on a slim 8 dp track.
 *
 * <p>Pure Java (no Android imports) so the desktop JVM tests ({@code PadCtsTest.twelfthRound})
 * cover the geometry.
 */
public final class GlassSliderTrack {
  private GlassSliderTrack() {}

  /**
   * Painted thickness (px): the design thickness (8 dp) clamped to the drawable bounds. A bounds
   * height of 0 or less means "nothing to paint".
   */
  public static float thickness(float boundsHeight, float designThickness) {
    if (boundsHeight <= 0f) return 0f;
    float design = designThickness <= 0f ? boundsHeight : designThickness;
    return Math.min(design, boundsHeight);
  }

  /** Top edge (px) of the painted track: vertically centred inside the bounds. */
  public static float top(float boundsTop, float boundsHeight, float designThickness) {
    if (boundsHeight <= 0f) return boundsTop;
    return boundsTop + (boundsHeight - thickness(boundsHeight, designThickness)) / 2f;
  }

  /** Round end radius (px) of the painted track: half its painted thickness. */
  public static float radius(float boundsHeight, float designThickness) {
    return thickness(boundsHeight, designThickness) / 2f;
  }

  /**
   * Canvas x where the accent fill ends for a SeekBar level ({@code 0..10000}, 10000 = 100 %).
   * Returns {@code left} at 0 (no fill), never less than one track thickness (the 2 × radius
   * rounded stub) once a fill is drawn, and never past {@code right}.
   */
  public static float fillRight(
      float left, float right, int level, float boundsHeight, float designThickness) {
    float width = right - left;
    if (width <= 0f) return left;
    int lv = Math.max(0, Math.min(10000, level));
    float filled = width * (lv / 10000f);
    if (filled <= 0.5f) return left;
    float t = thickness(boundsHeight, designThickness);
    float out = Math.max(left + t, left + filled);
    return Math.min(out, right);
  }
}
