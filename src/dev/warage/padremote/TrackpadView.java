// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — the touch trackpad canvas (1-finger move, tap, 2-finger scroll/tap, scroll mode).
package dev.warage.padremote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/**
 * Large touch surface for the 트랙패드 tab.
 *
 * <ul>
 *   <li>1 finger drag → relative cursor move ({@link Listener#onMove})
 *   <li>1 finger tap → left click, two taps in a row → double click ({@link Listener#onTap} /
 *       {@link Listener#onDoubleTap}), only when "탭 클릭" is on
 *   <li>2 finger drag → wheel scroll ({@link Listener#onScroll}); 2 finger tap → right click
 *       ({@link Listener#onTwoFingerTap}); 2 finger pinch → Ctrl+wheel zoom
 *       ({@link Listener#onZoom})
 *   <li>scroll mode ON ("스크롤" button) → 1 finger drag scrolls instead of moving the cursor
 * </ul>
 * Vertical drags never leak to the surrounding ScrollView ({@code requestDisallowInterceptTouchEvent}).
 */
final class TrackpadView extends View {
  interface Listener {
    void onMove(float dxPx, float dyPx);

    void onScroll(float dxPx, float dyPx);

    void onZoom(int steps);

    void onTap();

    void onDoubleTap();

    void onTwoFingerTap();
  }

  private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float density;
  private final float tapSlopPx;
  private final float doubleSlopPx;

  private Listener listener;
  private String hint = "";
  private boolean scrollMode;
  private boolean tapClick = true;

  private boolean tracking;
  private boolean multiTouch;
  private int maxPointers;
  private float lastX;
  private float lastY;
  private float lastDist;
  private double zoomAcc;
  private float travelPx;
  private long downTimeMs;
  private long lastTapUpMs = -1L;
  private float lastTapX;
  private float lastTapY;

  TrackpadView(Context c) {
    super(c);
    density = c.getResources().getDisplayMetrics().density;
    tapSlopPx = TrackpadMath.TAP_SLOP_DP * density;
    doubleSlopPx = TrackpadMath.DOUBLE_TAP_SLOP_DP * density;
    hintPaint.setColor(0xFF8A94A3);
    hintPaint.setTextAlign(Paint.Align.CENTER);
    // v0.1.11: the centred hint is a single drawText line — cap the system font scale at 1.2x so
    // the largest font setting cannot push it past the touch surface edges.
    float fontScale = c.getResources().getConfiguration().fontScale;
    hintPaint.setTextSize(
        UiScale.cappedPx(
            UiScale.TRACKPAD_HINT_SP,
            c.getResources().getDisplayMetrics().density,
            fontScale,
            UiScale.BUTTON_MAX_FONT_SCALE));
    hintPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    dotPaint.setColor(0x228A94A3);
    setClickable(true);
    setFocusable(true);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
  }

  void setListener(Listener l) {
    listener = l;
  }

  void setHint(String text) {
    hint = text == null ? "" : text;
    invalidate();
  }

  void setScrollMode(boolean on) {
    scrollMode = on;
  }

  boolean isScrollMode() {
    return scrollMode;
  }

  void setTapClick(boolean on) {
    tapClick = on;
  }

  /** Drops any in-progress touch gesture (called when the screen pauses) without sending clicks. */
  void cancelGesture() {
    tracking = false;
    multiTouch = false;
    lastDist = 0f;
    zoomAcc = 0.0;
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    // Faint dot grid so the touch area reads as a trackpad surface in both themes.
    final int step = Math.round(28f * density);
    final float r = Math.max(1f, 1.1f * density);
    int w = getWidth();
    int h = getHeight();
    if (w > 0 && h > 0 && step > 0) {
      for (int y = step; y < h; y += step) {
        for (int x = step; x < w; x += step) {
          canvas.drawCircle(x, y, r, dotPaint);
        }
      }
    }
    if (hint != null && !hint.isEmpty()) {
      float ty = h / 2f - (hintPaint.descent() + hintPaint.ascent()) / 2f;
      canvas.drawText(hint, w / 2f, ty, hintPaint);
    }
  }

  @Override
  public boolean onTouchEvent(MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        tracking = true;
        multiTouch = false;
        maxPointers = 1;
        lastX = e.getX();
        lastY = e.getY();
        lastDist = 0f;
        zoomAcc = 0.0;
        travelPx = 0f;
        downTimeMs = e.getEventTime();
        return true;
      case MotionEvent.ACTION_POINTER_DOWN:
        if (!tracking) return true;
        maxPointers = Math.max(maxPointers, e.getPointerCount());
        multiTouch = true;
        // Start measuring travel from the new two-finger centroid.
        lastX = centroidX(e);
        lastY = centroidY(e);
        lastDist = e.getPointerCount() >= 2 ? distance(e) : 0f;
        zoomAcc = 0.0;
        return true;
      case MotionEvent.ACTION_MOVE:
        if (!tracking) return true;
        int count = e.getPointerCount();
        if (count >= 2) {
          float cx = centroidX(e);
          float cy = centroidY(e);
          float dx = cx - lastX;
          float dy = cy - lastY;
          lastX = cx;
          lastY = cy;
          travelPx += (float) Math.hypot(dx, dy);
          // Pinch: a change in finger distance becomes Ctrl+wheel zoom notches. The centroid
          // shift of a symmetric pinch is tiny, and the move that emits zoom is not scrolled.
          float dist = distance(e);
          zoomAcc = TrackpadMath.pinchAccumulate(zoomAcc, lastDist, dist);
          lastDist = dist;
          int steps = TrackpadMath.pinchSteps(zoomAcc);
          boolean zoomed = false;
          if (steps != 0) {
            zoomAcc = TrackpadMath.pinchRemainder(zoomAcc, steps);
            zoomed = true;
            if (listener != null) listener.onZoom(steps);
          }
          if (!zoomed && listener != null) listener.onScroll(dx, dy);
        } else {
          float x = e.getX();
          float y = e.getY();
          float dx = x - lastX;
          float dy = y - lastY;
          lastX = x;
          lastY = y;
          travelPx += (float) Math.hypot(dx, dy);
          if (listener != null) {
            if (scrollMode) listener.onScroll(dx, dy);
            else listener.onMove(dx, dy);
          }
        }
        return true;
      case MotionEvent.ACTION_POINTER_UP:
        // Re-anchor on the pointer that stays down so lifting one finger never jumps the cursor.
        int upIndex = e.getActionIndex();
        int remaining = e.getPointerCount() - 1;
        if (remaining >= 1) {
          int keep = upIndex == 0 ? 1 : 0;
          lastX = e.getX(keep);
          lastY = e.getY(keep);
        }
        lastDist = 0f;
        zoomAcc = 0.0;
        return true;
      case MotionEvent.ACTION_UP:
        if (!tracking) return true;
        tracking = false;
        long duration = e.getEventTime() - downTimeMs;
        float upX = e.getX();
        float upY = e.getY();
        if (multiTouch && maxPointers == 2) {
          if (TrackpadMath.isTwoFingerTap(travelPx / density, duration, TrackpadMath.TAP_SLOP_DP)) {
            lastTapUpMs = -1L;
            if (listener != null) listener.onTwoFingerTap();
          }
          return true;
        }
        if (!multiTouch && maxPointers <= 1 && tapClick
            && TrackpadMath.isTap(1, travelPx / density, duration, TrackpadMath.TAP_SLOP_DP)) {
          long now = e.getEventTime();
          long since = lastTapUpMs < 0 ? -1L : now - lastTapUpMs;
          float dist = (float) Math.hypot(upX - lastTapX, upY - lastTapY);
          if (TrackpadMath.isDoubleTap(since, dist / density)) {
            lastTapUpMs = -1L;
            if (listener != null) listener.onDoubleTap();
          } else {
            lastTapUpMs = now;
            lastTapX = upX;
            lastTapY = upY;
            if (listener != null) listener.onTap();
          }
        } else {
          lastTapUpMs = -1L;
        }
        return true;
      case MotionEvent.ACTION_CANCEL:
        tracking = false;
        multiTouch = false;
        lastDist = 0f;
        zoomAcc = 0.0;
        return true;
      default:
        return super.onTouchEvent(e);
    }
  }

  private static float centroidX(MotionEvent e) {
    float sum = 0f;
    int n = e.getPointerCount();
    for (int i = 0; i < n; i++) sum += e.getX(i);
    return sum / n;
  }

  private static float centroidY(MotionEvent e) {
    float sum = 0f;
    int n = e.getPointerCount();
    for (int i = 0; i < n; i++) sum += e.getY(i);
    return sum / n;
  }

  /** Finger distance in px between the first two active pointers. */
  private static float distance(MotionEvent e) {
    if (e.getPointerCount() < 2) return 0f;
    return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
  }
}
