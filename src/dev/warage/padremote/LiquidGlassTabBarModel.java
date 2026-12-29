// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java model of the v0.1.18 native liquid glass floating tab bar (no Android imports).
package dev.warage.padremote;

/**
 * Geometry, motion and glass rules of the floating capsule tab bar, ported from the
 * {@code Kashifstar151/rn-liquid-glass-bottom-tabs} concept to plain Java so they can be tested
 * on a desktop JVM:
 *
 * <ul>
 *   <li><b>Concentric geometry</b>: outer capsule 28 dp, 4 dp padding, so the selection pill is
 *       24 dp ({@link UiSpec#BAR_INNER_RADIUS}). The pill is one cell wide inside the padded row.
 *   <li><b>Grab &amp; drag</b>: the pill follows the finger while the bar is grabbed and grows
 *       symmetrically ({@link #GRAB_SCALE}, 1.07 — inside the user's 1.06–1.08 window); tabs near
 *       the pill flex slightly ({@link #emphasisScale}).
 *   <li><b>Snap</b>: on release the pill springs to the nearest tab (rounded with a 0.5 cell
 *       threshold) using the reference spring defaults (stiffness 220, damping 16, mass 0.8).
 *   <li><b>Crystal glass, no frost blur (v0.1.18 feedback)</b>: hardware rendering draws crisp
 *       translucent crystal glass with a thin specular rim and lens glint on the bar/pill only;
 *       software rendering falls back to an opaque solid surface; 100 % on the transparency
 *       slider draws the rim only. No gradient shaders anywhere.
 * </ul>
 */
public final class LiquidGlassTabBarModel {
  private LiquidGlassTabBarModel() {}

  /** Magnify on grab: 1.07 (user feedback: 1.06–1.08 while held/dragging). */
  public static final float GRAB_SCALE = 1.07f;
  public static final float GRAB_SCALE_MIN = 1.06f;
  public static final float GRAB_SCALE_MAX = 1.08f;

  /** Fraction of a tab cell the pill must cross before the release snaps to it. */
  public static final float SNAP_THRESHOLD = 0.5f;

  /** Spring defaults of rn-liquid-glass-bottom-tabs (stiffness 220, damping 16, mass 0.8). */
  public static final float SPRING_STIFFNESS = 220f;
  public static final float SPRING_DAMPING = 16f;
  public static final float SPRING_MASS = 0.8f;

  /** Integration step for the semi-implicit Euler spring (seconds). */
  public static final float SPRING_STEP = 0.002f;

  /** Position (tab units) and velocity (tab units/s) under which the pill is considered settled. */
  public static final float SETTLE_POSITION = 0.004f;
  public static final float SETTLE_VELOCITY = 0.05f;

  /** v0.1.20: minimum gap between drag boundary tick haptics (ms) so fast drags stay light. */
  public static final long BOUNDARY_HAPTIC_MIN_MS = 45L;

  /**
   * v0.1.23 (SmoothOS v0.4.3 · PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): true when the drag
   * boundary tick is due — a {@link #BOUNDARY_HAPTIC_MIN_MS} throttle. {@code lastTickMs < 0}
   * means "never ticked yet". A backwards clock ({@code nowMs < lastTickMs}, e.g. a wrapped or
   * reset uptime clock) is refused BEFORE subtracting, so the difference can never overflow into
   * a positive number and fire a spurious tick (nor starve ticks forever after the jump).
   */
  public static boolean boundaryHapticDue(long lastTickMs, long nowMs) {
    if (lastTickMs < 0L) return true;
    if (nowMs < lastTickMs) return false;
    return nowMs - lastTickMs >= BOUNDARY_HAPTIC_MIN_MS;
  }

  /** Extra scale a tab icon gains while the pill passes over its centre (ripple deformation). */
  public static final float EMPHASIS_SCALE = 0.06f;

  /** Concentric inner radius of the selection pill: outer − padding (28 − 4 = 24). */
  public static int innerRadiusDp(int outerDp, int paddingDp) {
    return UiSpec.concentric(outerDp, paddingDp);
  }

  /** Width of one tab cell inside the padded capsule (px). */
  public static float cellWidth(int barWidthPx, int paddingPx, int count) {
    if (count <= 0) return 0f;
    return Math.max(0f, (barWidthPx - 2f * paddingPx) / count);
  }

  /** Indicator translation X (px) for a fractional position in tab units (0 .. count−1). */
  public static float indicatorX(int barWidthPx, int paddingPx, int count, float position) {
    float cell = cellWidth(barWidthPx, paddingPx, count);
    return paddingPx + clampPosition(position, count) * cell;
  }

  /** Indicator translation Y (px): vertical centring inside the padded capsule. */
  public static float indicatorY(int barHeightPx, int paddingPx, int count) {
    if (count <= 0) return 0f;
    return paddingPx;
  }

  /** Indicator width (px): one tab cell. */
  public static float indicatorWidth(int barWidthPx, int paddingPx, int count) {
    return cellWidth(barWidthPx, paddingPx, count);
  }

  /** Indicator height (px): bar height minus the concentric padding on both sides. */
  public static float indicatorHeight(int barHeightPx, int paddingPx, int count) {
    if (count <= 0) return 0f;
    return Math.max(0f, barHeightPx - 2f * paddingPx);
  }

  /** Clamps an indicator position (tab units) into 0 .. count−1. */
  public static float clampPosition(float position, int count) {
    if (count <= 0 || Float.isNaN(position)) return 0f;
    if (position < 0f) return 0f;
    if (position > count - 1) return count - 1;
    return position;
  }

  /** Nearest tab index for a position in tab units (clamped). */
  public static int nearestIndex(float position, int count) {
    if (count <= 0) return 0;
    int idx = Math.round(clampPosition(position, count));
    return Math.max(0, Math.min(count - 1, idx));
  }

  /**
   * Tab index for a tap at {@code xPx} inside the bar, or −1 when the point falls in the capsule
   * padding outside any cell. v0.1.20: a NaN coordinate or a zero-width bar selects nothing
   * (before, NaN fell through the range checks and selected tab 0).
   */
  public static int indexAtX(float xPx, int barWidthPx, int paddingPx, int count) {
    if (count <= 0 || Float.isNaN(xPx) || Float.isNaN(barWidthPx)) return -1;
    float cell = cellWidth(barWidthPx, paddingPx, count);
    if (cell <= 0f) return -1;
    float rel = xPx - paddingPx;
    if (rel < 0f || rel >= cell * count) return -1;
    int idx = (int) (rel / cell);
    return Math.max(0, Math.min(count - 1, idx));
  }

  /** Magnified pill scale while grabbed (1.07), 1.0 otherwise. */
  public static float grabScale(boolean grabbed) {
    return grabbed ? GRAB_SCALE : 1f;
  }

  /** True when {@code scale} is inside the 1.06–1.08 grab window. */
  public static boolean grabScaleInRange(float scale) {
    return scale >= GRAB_SCALE_MIN && scale <= GRAB_SCALE_MAX;
  }

  /** Ripple emphasis scale for a tab icon {@code dist} cells from the held/settling pill centre. */
  public static float emphasisScale(float dist) {
    // v0.1.20: a NaN distance means no ripple deformation (setScaleX(NaN) would hide the icon).
    if (Float.isNaN(dist)) return 1f;
    float d = Math.abs(dist);
    if (d >= 1f) return 1f;
    return 1f + EMPHASIS_SCALE * (1f - d);
  }

  /**
   * v0.1.20 (PadCTS v1.3.0 / PadFont v1.3.0 parity): true only for a tap that ends inside the bar
   * and within the touch slop of where it started. A press dragged off the bar and released is not
   * a tap and must not select a tab; NaN coordinates fail closed.
   */
  public static boolean isTapWithin(
      float downX, float downY, float upX, float upY, int widthPx, int heightPx, float touchSlopPx) {
    if (widthPx <= 0 || heightPx <= 0) return false;
    if (Float.isNaN(downX) || Float.isNaN(downY) || Float.isNaN(upX) || Float.isNaN(upY)) {
      return false;
    }
    if (upX < 0f || upX > widthPx || upY < 0f || upY > heightPx) return false;
    float slop = Math.max(0f, touchSlopPx);
    return Math.abs(upX - downX) <= slop && Math.abs(upY - downY) <= slop;
  }

  /**
   * v0.1.20 (PadCTS v1.3.0 parity): scales the rect {@code [left, top, right, bottom]} stored in
   * {@code rect[0..3]} around its centre by {@code scale} and clips it inside the given bounds in
   * place (no allocation). Keeps the 1.07× magnified selection pill inside the capsule glass on
   * wide screens and at the first/last tab. A NaN or below-1 scale is treated as 1.
   */
  public static void scaleRectInside(
      float[] rect, float scale, float minLeft, float minTop, float maxRight, float maxBottom) {
    if (rect == null || rect.length < 4) return;
    float s = (Float.isNaN(scale) || scale < 1f) ? 1f : scale;
    float cx = (rect[0] + rect[2]) / 2f;
    float cy = (rect[1] + rect[3]) / 2f;
    float hw = Math.max(0f, rect[2] - rect[0]) * s / 2f;
    float hh = Math.max(0f, rect[3] - rect[1]) * s / 2f;
    float l = cx - hw;
    float r = cx + hw;
    float t = cy - hh;
    float b = cy + hh;
    if (l < minLeft) l = minLeft;
    if (r > maxRight) r = maxRight;
    if (t < minTop) t = minTop;
    if (b > maxBottom) b = maxBottom;
    rect[0] = l;
    rect[1] = t;
    rect[2] = Math.max(l, r);
    rect[3] = Math.max(t, b);
  }

  /**
   * v0.1.20: the visual rect {@code [left, top, right, bottom]} of the selection pill at a
   * fractional {@code pos} with magnify {@code scale}, clipped inside the bar capsule
   * {@code [0, 0, barWidthPx, barHeightPx]}. The view uses it to set the pill's scale and
   * translation so the 1.07× grab never pokes out of the glass at the ends or on wide screens.
   */
  public static void scaledIndicatorRect(
      float[] rect,
      float pos,
      int barWidthPx,
      int barHeightPx,
      int paddingPx,
      int count,
      float scale) {
    if (rect == null || rect.length < 4) return;
    float p = clampPosition(pos, count);
    float left = indicatorX(barWidthPx, paddingPx, count, p);
    float top = indicatorY(barHeightPx, paddingPx, count);
    rect[0] = left;
    rect[1] = top;
    rect[2] = left + indicatorWidth(barWidthPx, paddingPx, count);
    rect[3] = top + indicatorHeight(barHeightPx, paddingPx, count);
    scaleRectInside(rect, scale, 0f, 0f, barWidthPx, barHeightPx);
  }

  /**
   * v0.1.20: the tab boundary crossed when the dragged pill moves from {@code prevPos} to
   * {@code nextPos} (a continuous 0 … count−1 slot position). Returns the boundary index k
   * (between slot k−1 and k, 1 … count−1), or −1 when no integer boundary was crossed. Only an
   * actual slot change counts: a move inside the same slot k (k ≥ 1, e.g. 1.1 → 1.9) is not a
   * boundary crossing and must not fire a haptic tick (PadFont v1.3.0 same-slot fix).
   */
  public static int crossedBoundary(float prevPos, float nextPos) {
    if (Float.isNaN(prevPos) || Float.isNaN(nextPos) || prevPos == nextPos) return -1;
    int a = (int) Math.floor(prevPos);
    int b = (int) Math.floor(nextPos);
    if (a == b) return -1;
    int boundary = Math.max(a, b);
    return boundary >= 1 ? boundary : -1;
  }

  /**
   * Glass tier for the bar surface (v0.1.18: frost blur removed per user feedback).
   * Hardware rendering → crisp translucent crystal glass; software rendering → opaque solid
   * surface fallback; 100 % on the transparency slider → clear rim only.
   */
  public static int tierFor(boolean hardwareAccelerated, int percent) {
    return UiSpec.glassTier(hardwareAccelerated, percent);
  }

  /** Legacy 3-arg overload kept for source compatibility: the SDK level no longer changes the tier. */
  public static int tierFor(int apiLevel, int percent) {
    return UiSpec.glassTier(true, percent);
  }

  /** Name of a tier for diagnostics and tests. */
  public static String tierName(int tier) {
    return UiSpec.glassTierName(tier);
  }

  /**
   * Advances the spring state {position, velocity} toward {@code target} by {@code dtSeconds}
   * using semi-implicit Euler in 2 ms sub-steps (stable at any frame rate, matching the
   * reference implementation).
   */
  public static void stepSpring(float[] state, float target, float dtSeconds) {
    if (state == null || state.length < 2) return;
    float dt = dtSeconds;
    if (dt < 0.001f) dt = 0.001f;
    if (dt > 0.05f) dt = 0.05f;
    float remaining = dt;
    while (remaining > 0f) {
      float h = Math.min(SPRING_STEP, remaining);
      float accel =
          (SPRING_STIFFNESS * (target - state[0]) - SPRING_DAMPING * state[1]) / SPRING_MASS;
      state[1] += accel * h;
      state[0] += state[1] * h;
      remaining -= h;
    }
  }

  /** True when the spring has come to rest on {@code target}. */
  public static boolean settled(float position, float velocity, float target) {
    return Math.abs(position - target) <= SETTLE_POSITION
        && Math.abs(velocity) <= SETTLE_VELOCITY;
  }

  /** Approximate duration (ms) a spring started from rest at {@code distance} tabs takes to settle. */
  public static int settleDurationMs(float distance) {
    float[] st = {0f, 0f};
    int frames = 0;
    while (frames < 120 && !settled(st[0], st[1], distance)) {
      stepSpring(st, distance, 1f / 60f);
      frames++;
    }
    return frames * 16;
  }
}
