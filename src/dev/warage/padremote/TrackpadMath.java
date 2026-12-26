// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java trackpad gesture & sensitivity math (shared with the desktop JVM tests).
package dev.warage.padremote;

/**
 * Sensitivity, scroll-direction and tap-detection rules for the trackpad canvas. No Android
 * imports so the desktop JVM tests drive the exact numbers the touch view sends to the PC.
 *
 * <p>Sign conventions (same as the PC server and the PWA):
 * <ul>
 *   <li>Cursor move: {@code dx}/{@code dy} are relative screen pixels, +x right, +y down.
 *   <li>Scroll: {@code dy} is a classic Windows wheel delta — positive scrolls the page content
 *       <b>up</b> (equivalent to one wheel notch = +120), negative scrolls down.
 *   <li>Touch deltas: finger moving <b>down</b> is +dy. With natural scrolling ON the content
 *       follows the finger (drag down → content moves down → wheel negative, toward the top).
 * </ul>
 */
public final class TrackpadMath {
  private TrackpadMath() {}

  public static final int SENS_MIN = 20;
  public static final int SENS_MAX = 300;
  public static final int SENS_DEFAULT = 100;

  /** Cursor pixels per trackpad dp at 100 % sensitivity. */
  public static final double CURSOR_BASE = 1.5;
  /** Wheel delta per trackpad px at 100 % scroll sensitivity. */
  public static final double SCROLL_BASE = 0.45;
  /** Largest single move/scroll request the client sends (keeps a fast flick smooth). */
  public static final double MAX_MOVE = 480.0;
  public static final double MAX_WHEEL = 1440.0;

  /** Tap slop in dp (finger travel allowed for a tap). */
  public static final float TAP_SLOP_DP = 12f;
  /** Tap maximum duration in ms. */
  public static final long TAP_MAX_MS = 280L;
  /** Double-tap window in ms (from the first tap up to the second tap up). */
  public static final long DOUBLE_TAP_MS = 320L;
  /** Double-tap maximum distance in dp between the two taps. */
  public static final float DOUBLE_TAP_SLOP_DP = 28f;

  /** Log finger-distance change that equals one zoom notch (Ctrl+wheel): about 12.7 %. */
  public static final double PINCH_LOG_STEP = 0.12;
  /** Minimum finger separation (px) before pinch zoom is measured, so close fingers do not jitter. */
  public static final float PINCH_MIN_DIST_PX = 24f;

  public static int clampSensitivity(int percent) {
    return percent < SENS_MIN ? SENS_MIN : Math.min(percent, SENS_MAX);
  }

  /** Cursor gain at {@code sensPercent} (100 % → 1.5 px per dp, 300 % → 4.5, 20 % → 0.3). */
  public static double cursorGain(int sensPercent) {
    return CURSOR_BASE * clampSensitivity(sensPercent) / 100.0;
  }

  /**
   * Relative cursor move for a finger delta in px: scaled by {@link #cursorGain(int)} with a mild
   * speed boost (faster flicks travel a little farther, up to +40 %), clamped to
   * {@code ±MAX_MOVE}.
   */
  public static double[] move(double dxPx, double dyPx, int sensPercent) {
    double gain = cursorGain(sensPercent);
    double speed = Math.sqrt(dxPx * dxPx + dyPx * dyPx);
    double boost = 1.0 + Math.min(0.4, speed / 600.0);
    double g = gain * boost;
    return new double[] {clamp(dxPx * g, MAX_MOVE), clamp(dyPx * g, MAX_MOVE)};
  }

  /**
   * Wheel delta for a two-finger (or scroll-mode) drag delta in px. {@code natural} true means
   * content follows the finger.
   */
  public static double scrollWheel(double dxPx, double dyPx, int scrollSensPercent, boolean natural) {
    double factor = SCROLL_BASE * clampSensitivity(scrollSensPercent) / 100.0;
    double sign = natural ? 1.0 : -1.0;
    return clamp(dyPx * factor * sign, MAX_WHEEL);
  }

  /** Horizontal wheel delta (for completeness; the UI's scroll gestures are vertical-first). */
  public static double scrollWheelX(double dxPx, int scrollSensPercent, boolean natural) {
    double factor = SCROLL_BASE * clampSensitivity(scrollSensPercent) / 100.0;
    double sign = natural ? 1.0 : -1.0;
    return clamp(dxPx * factor * sign, MAX_WHEEL);
  }

  /**
   * v0.1.1: turns fractional wheel deltas into whole wheel notches while carrying the remainder.
   *
   * <p>The PC server converts a wheel delta with {@code int(round(dy))}, so a delta under 0.5
   * (a slow drag at low scroll sensitivity: 0.3 wheel per touch move) used to be rounded to 0
   * and lost completely. The caller keeps the returned remainder and passes it in with the next
   * delta: adding 0.3 five times sends 1 and 2 sends 1 (0.3+0.3=0.6 → 1, remainder -0.4; -0.4+0.3
   * = -0.1 → 0; …). Negative deltas round the same way (Math.round(-0.6) = -1).
   *
   * @return {@code double[] {whole, remainder}} — {@code whole} is what to send now (0 when the
   *     accumulated movement is still under half a notch) and {@code remainder} is kept for the
   *     next call. NaN / infinite input resets both to 0.
   */
  public static double[] carryWheel(double remainder, double delta) {
    double total = remainder + delta;
    if (Double.isNaN(total) || Double.isInfinite(total)) return new double[] {0.0, 0.0};
    double whole = Math.round(total);
    if (whole == 0.0) return new double[] {0.0, total};
    return new double[] {whole, total - whole};
  }

  /**
   * True when a gesture qualifies as a tap: one pointer, travel within {@code tapSlopDp} and
   * duration within {@link #TAP_MAX_MS}. A {@code null} or zero slop falls back to
   * {@link #TAP_SLOP_DP}.
   */
  public static boolean isTap(int maxPointers, float travelDp, long durationMs, float tapSlopDp) {
    float slop = tapSlopDp <= 0f ? TAP_SLOP_DP : tapSlopDp;
    return maxPointers <= 1 && travelDp <= slop && durationMs <= TAP_MAX_MS;
  }

  /** True when a two-finger gesture (never more than 2 pointers) is short and still on a tap. */
  public static boolean isTwoFingerTap(float travelDp, long durationMs, float tapSlopDp) {
    float slop = tapSlopDp <= 0f ? TAP_SLOP_DP : tapSlopDp;
    return travelDp <= slop && durationMs <= TAP_MAX_MS;
  }

  /** True when a new tap within the double-tap window and slop continues the previous tap. */
  public static boolean isDoubleTap(long sinceLastTapMs, float distanceDp) {
    return sinceLastTapMs >= 0L
        && sinceLastTapMs <= DOUBLE_TAP_MS
        && distanceDp <= DOUBLE_TAP_SLOP_DP;
  }

  /**
   * Adds a two-finger distance change to the pinch accumulator (natural log of the distance ratio:
   * fingers moving apart &gt; 0 → zoom in, together &lt; 0 → zoom out). Invalid or very small
   * separations leave the accumulator unchanged.
   */
  public static double pinchAccumulate(double acc, double prevDistPx, double newDistPx) {
    if (prevDistPx <= 0 || newDistPx <= 0) return acc;
    if (prevDistPx < PINCH_MIN_DIST_PX || newDistPx < PINCH_MIN_DIST_PX) return acc;
    return acc + Math.log(newDistPx / prevDistPx);
  }

  /** Whole zoom notches (Ctrl+wheel steps) due for the accumulator; positive = zoom in. */
  public static int pinchSteps(double acc) {
    if (Double.isNaN(acc) || Double.isInfinite(acc)) return 0;
    return (int) (acc / PINCH_LOG_STEP);
  }

  /** Accumulator remainder after sending {@link #pinchSteps(double)} notches. */
  public static double pinchRemainder(double acc, int steps) {
    return acc - steps * PINCH_LOG_STEP;
  }

  /** Wheel steps for a 0–100 % volume slider: how many VK_VOLUME_UP/DOWN presses a delta makes. */
  public static int volumePresses(int fromPercent, int toPercent) {
    int from = Math.max(0, Math.min(100, fromPercent));
    int to = Math.max(0, Math.min(100, toPercent));
    int diff = to - from;
    if (diff == 0) return 0;
    // Each Windows volume key press changes the level by about 2 %.
    int presses = (int) Math.round(Math.abs(diff) / 2.0);
    if (presses == 0) presses = 1;
    return diff > 0 ? presses : -presses;
  }

  private static double clamp(double v, double limit) {
    if (v < -limit) return -limit;
    if (v > limit) return limit;
    return v;
  }
}
