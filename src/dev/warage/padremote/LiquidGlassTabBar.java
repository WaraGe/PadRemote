// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — v0.1.18 native crystal-glass floating tab bar (pure Android Java, zero dependencies).
package dev.warage.padremote;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Floating liquid glass capsule tab bar implementing the
 * {@code Kashifstar151/rn-liquid-glass-bottom-tabs} concept natively:
 *
 * <ul>
 *   <li><b>Concentric geometry</b>: outer capsule radius 28 dp, 4 dp padding → 24 dp selection
 *       pill ({@link UiSpec#BAR_INNER_RADIUS} = 28 − 4). Height 72 dp → pill 64 dp.</li>
 *   <li><b>Drag to select</b>: press and drag — the pill follows the finger; tabs near it flex
 *       slightly ({@link LiquidGlassTabBarModel#emphasisScale}).</li>
 *   <li><b>Magnify on grab</b>: the pill scales to 1.07 (inside the user's 1.06–1.08 window) the
 *       moment it is grabbed and shrinks back when released.</li>
 *   <li><b>Spring snap + haptics</b>: on release the pill springs to the nearest tab (stiffness
 *       220, damping 16, mass 0.8, semi-implicit Euler in 2 ms sub-steps — all in
 *       {@link LiquidGlassTabBarModel}, desktop-tested) with a light haptic tick.</li>
 *   <li><b>Crystal glass, no frost blur (v0.1.18 feedback)</b>: crisp translucent crystal capsule
 *       and a translucent glass selection pill one step denser than the capsule (never an
 *       opaque inverted pill), both with a specular rim + lens glint on the glass piece
 *       itself. Selected tab ink is crisp solid, unselected ~55 %. No gradients.</li>
 * </ul>
 *
 * <p>The tab bar View carries the single 4 dp floating elevation shadow of the app (cards stay
 * 0 dp + hairline). Accessibility: each tab is a clickable, focusable cell (TalkBack can tap
 * tabs); normal touch input goes through {@link #onTouchEvent(MotionEvent)}.
 */
final class LiquidGlassTabBar extends FrameLayout {
  /** Called when the user selects a different tab (tap or drag-snap). */
  interface Listener {
    void onTabSelected(String id);
  }

  private final float density;
  private final float paddingPx;
  private final int touchSlop;
  private final String[] tabIds;
  private final int count;

  private final View indicator;
  private final LinearLayout row;
  private final ImageView[] icons;
  private final TextView[] labels;
  private final LinearLayout[] cells;

  private String selected;
  private Listener listener;

  /** Indicator position in tab units (0 .. count−1). */
  private float pos;
  /** Spring state {position, velocity} for the snap animation. */
  private final float[] spring = new float[2];
  private float springTarget;
  private boolean settling;
  private long lastFrameMs;
  private int indicatorWidth;
  private int indicatorHeight;

  private boolean grabbing;
  private boolean dragging;
  private float downX;
  private float downY;
  private float grabStartPos;
  /** v0.1.20: a multi-touch pointer-up cancels the current press (never becomes a tab tap). */
  private boolean suppressTap;
  /**
   * v0.1.20: last drag boundary tick (ms) — throttled by BOUNDARY_HAPTIC_MIN_MS.
   * v0.1.23: -1 means "no tick yet" (see {@link LiquidGlassTabBarModel#boundaryHapticDue}).
   */
  private long lastBoundaryTickMs = -1L;
  /** Current magnify scale of the selection pill (1.0 at rest, 1.07 while grabbed). */
  private float indicatorScale = 1f;
  private android.animation.ValueAnimator scaleAnim;

  private final DecelerateInterpolator decelerate = new DecelerateInterpolator();
  private final Runnable frame =
      new Runnable() {
        @Override
        public void run() {
          onFrame();
        }
      };

  LiquidGlassTabBar(
      Context c,
      String[] tabIds,
      String[] labelsIn,
      int[] iconsIn,
      int initialIndex,
      Listener listener) {
    super(c);
    this.tabIds = tabIds == null ? new String[0] : tabIds;
    this.count = Math.min(this.tabIds.length, Math.min(labelsIn == null ? 0 : labelsIn.length,
        iconsIn == null ? 0 : iconsIn.length));
    this.listener = listener;
    this.density = getResources().getDisplayMetrics().density;
    this.paddingPx = UiSpec.BAR_PADDING * density;
    this.touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
    this.selected = count == 0 ? "" : tabIds[0];

    setBackground(LiquidGlassDrawable.capsule(c));
    setContentDescription(Lang.t("tab_bar_desc"));
    setClipToPadding(false);
    setClipChildren(false);
    setClickable(true);
    setFocusable(true);
    // The single 4 dp floating elevation of the app: system shadow follows the 28 dp capsule.
    setElevation(UiSpec.ELEVATION_FLOATING_DP * density);
    setOutlineProvider(
        new ViewOutlineProvider() {
          @Override
          public void getOutline(View view, Outline outline) {
            int w = view.getWidth();
            int h = view.getHeight();
            if (w > 0 && h > 0) {
              float r = Math.min(UiSpec.BAR_OUTER_RADIUS * LiquidGlassTabBar.this.density, h / 2f);
              outline.setRoundRect(0, 0, w, h, r);
            }
          }
        });

    indicator = new View(c);
    indicator.setBackground(LiquidGlassDrawable.indicator(c));
    indicator.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    addView(indicator, new FrameLayout.LayoutParams(0, 0));

    icons = new ImageView[count];
    labels = new TextView[count];
    cells = new LinearLayout[count];
    row = new LinearLayout(c);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(
        UiSpec.BAR_PADDING, UiSpec.BAR_PADDING, UiSpec.BAR_PADDING, UiSpec.BAR_PADDING);
    for (int i = 0; i < count; i++) {
      final int index = i;
      final String id = tabIds[i];
      final String label = labelsIn[i];
      LinearLayout cell = new LinearLayout(c);
      cell.setOrientation(LinearLayout.VERTICAL);
      cell.setGravity(Gravity.CENTER);
      cell.setClickable(true);
      cell.setFocusable(true);
      cell.setContentDescription(label);
      cell.setBackground(
          new RippleDrawable(
              ColorStateList.valueOf(0x33FFFFFF),
              null,
              Views.rounded(c, 0xFFFFFFFF, UiSpec.PILL_RADIUS)));
      cell.setOnClickListener(v -> selectIndex(index, true));
      ImageView icon = new ImageView(c);
      icon.setImageResource(iconsIn[i]);
      icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      int iconPx = Math.round(UiSpec.ICON_TAB * density);
      cell.addView(icon, new LinearLayout.LayoutParams(iconPx, iconPx));
      TextView text = new TextView(c);
      text.setText(label);
      Views.cappedText(text, c, UiScale.TAB_LABEL_SP, UiScale.BUTTON_MAX_FONT_SCALE);
      text.setGravity(Gravity.CENTER);
      text.setSingleLine(true);
      text.setEllipsize(android.text.TextUtils.TruncateAt.END);
      text.setPadding(0, Math.round(UiSpec.BAR_PADDING * density), 0, 0);
      text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      cell.addView(text);
      row.addView(cell, new LinearLayout.LayoutParams(0, -1, 1f));
      icons[i] = icon;
      labels[i] = text;
      cells[i] = cell;
    }
    addView(row, new FrameLayout.LayoutParams(-1, -1));
    pos = count == 0 ? 0f : Math.max(0, Math.min(count - 1, initialIndex));
    spring[0] = pos;
    applyTints();
  }

  void setListener(Listener l) {
    listener = l;
  }

  /** Moves the selection (programmatic tab switch); does not call the listener. */
  void setSelectedTab(String id, boolean animate) {
    int idx = 0;
    for (int i = 0; i < count; i++) {
      if (tabIds[i].equals(id)) {
        idx = i;
        break;
      }
    }
    selected = count == 0 ? "" : tabIds[idx];
    applyTints();
    if (!animate) {
      cancelSettle();
      pos = idx;
      spring[0] = idx;
      spring[1] = 0f;
      applyPosition();
      return;
    }
    if (Math.abs(pos - idx) < 0.001f && !settling) {
      pos = idx;
      applyPosition();
      return;
    }
    snapTo(idx);
  }

  String selectedTab() {
    return selected;
  }

  private int selectedIndex() {
    for (int i = 0; i < count; i++) {
      if (tabIds[i].equals(selected)) return i;
    }
    return 0;
  }

  private void applyTints() {
    int sel = selectedIndex();
    boolean dark = ThemePreference.dark(getContext());
    // Selected tab: crisp solid ink (#111111 light / #FFFFFF dark). Unselected: ~55 % alpha.
    int selectedInk = dark ? UiSpec.DARK_TAB_SELECTED : UiSpec.LIGHT_TAB_SELECTED;
    int unselectedInk = dark ? UiSpec.DARK_TAB_UNSELECTED : UiSpec.LIGHT_TAB_UNSELECTED;
    for (int i = 0; i < count; i++) {
      boolean on = i == sel;
      int color = on ? selectedInk : unselectedInk;
      icons[i].setImageTintList(ColorStateList.valueOf(color));
      labels[i].setTextColor(color);
      labels[i].setTypeface(
          on ? Views.medium() : Typeface.create("sans-serif", Typeface.NORMAL));
      cells[i].setSelected(on);
      cells[i].setContentDescription(
          on
              ? Lang.f("a11y_tab_selected", labels[i].getText().toString())
              : Lang.f("a11y_tab_unselected", labels[i].getText().toString()));
    }
  }

  private float cellWidthPx() {
    return LiquidGlassTabBarModel.cellWidth(getWidth(), Math.round(paddingPx), count);
  }

  @Override
  protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
    super.onLayout(changed, left, top, right, bottom);
    int w = right - left;
    int h = bottom - top;
    if (w <= 0 || h <= 0 || count <= 0) return;
    int cw = Math.round(LiquidGlassTabBarModel.indicatorWidth(w, Math.round(paddingPx), count));
    int ch = Math.round(LiquidGlassTabBarModel.indicatorHeight(h, Math.round(paddingPx), count));
    if (cw != indicatorWidth || ch != indicatorHeight) {
      indicatorWidth = cw;
      indicatorHeight = ch;
      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) indicator.getLayoutParams();
      lp.width = cw;
      lp.height = ch;
      lp.leftMargin = Math.round(paddingPx);
      lp.topMargin = Math.round(LiquidGlassTabBarModel.indicatorY(h, Math.round(paddingPx), count));
      indicator.setLayoutParams(lp);
    }
    applyPosition();
  }

  private void applyPosition() {
    if (indicatorWidth <= 0 || getWidth() <= 0) return;
    float cell = cellWidthPx();
    int w = getWidth();
    int h = getHeight();
    int pad = Math.round(paddingPx);
    // v0.1.20: the 1.07× grab pill is clipped inside the capsule (scaleRectInside) instead of
    // poking out of the glass at the first/last tab or on wide screens.
    float[] rect = new float[4];
    LiquidGlassTabBarModel.scaledIndicatorRect(rect, pos, w, h, pad, count, indicatorScale);
    float baseLeft = pad + pos * cell;
    float baseTop = LiquidGlassTabBarModel.indicatorY(h, pad, count);
    float sx = indicatorWidth <= 0 ? 1f : (rect[2] - rect[0]) / indicatorWidth;
    float sy = indicatorHeight <= 0 ? 1f : (rect[3] - rect[1]) / indicatorHeight;
    indicator.setScaleX(sx);
    indicator.setScaleY(sy);
    indicator.setTranslationX((rect[0] + rect[2]) / 2f - (baseLeft + indicatorWidth / 2f));
    indicator.setTranslationY((rect[1] + rect[3]) / 2f - (baseTop + indicatorHeight / 2f));
    for (int i = 0; i < count; i++) {
      float scale = LiquidGlassTabBarModel.emphasisScale(pos - i);
      icons[i].setScaleX(scale);
      icons[i].setScaleY(scale);
    }
  }

  private void animateGrabScale(boolean grabbed) {
    float target = LiquidGlassTabBarModel.grabScale(grabbed);
    if (scaleAnim != null) {
      scaleAnim.cancel();
      scaleAnim = null;
    }
    final float from = indicatorScale;
    if (Math.abs(from - target) < 0.0001f) {
      indicatorScale = target;
      applyPosition();
      return;
    }
    scaleAnim = android.animation.ValueAnimator.ofFloat(from, target);
    scaleAnim.setDuration(grabbed ? 110 : 140);
    scaleAnim.setInterpolator(decelerate);
    scaleAnim.addUpdateListener(
        a -> {
          Object v = a.getAnimatedValue();
          if (v instanceof Float && !Float.isNaN((Float) v)) {
            indicatorScale = (Float) v;
            applyPosition();
          }
        });
    scaleAnim.start();
  }

  private void cancelSettle() {
    settling = false;
    removeCallbacks(frame);
  }

  private void tick() {
    try {
      performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    } catch (RuntimeException ignored) {
    }
  }
  private void snapTo(int index) {
    springTarget = Math.max(0, Math.min(count - 1, index));
    spring[0] = pos;
    spring[1] = 0f;
    settling = true;
    lastFrameMs = SystemClock.uptimeMillis();
    removeCallbacks(frame);
    postOnAnimation(frame);
  }

  private void onFrame() {
    if (!settling) return;
    long now = SystemClock.uptimeMillis();
    float dt = Math.max(0.001f, Math.min(0.05f, (now - lastFrameMs) / 1000f));
    lastFrameMs = now;
    LiquidGlassTabBarModel.stepSpring(spring, springTarget, dt);
    pos = LiquidGlassTabBarModel.clampPosition(spring[0], count);
    applyPosition();
    if (LiquidGlassTabBarModel.settled(spring[0], spring[1], springTarget)) {
      pos = springTarget;
      spring[0] = springTarget;
      spring[1] = 0f;
      settling = false;
      applyPosition();
    } else {
      postOnAnimation(frame);
    }
  }

  private void selectIndex(int index, boolean haptic) {
    if (index < 0 || index >= count) return;
    String id = tabIds[index];
    boolean changed = !id.equals(selected);
    selected = id;
    applyTints();
    snapTo(index);
    if (haptic) {
      tick();
    }
    if (changed && listener != null) listener.onTabSelected(id);
    if (haptic) lastBoundaryTickMs = SystemClock.uptimeMillis();
  }

  @Override
  public boolean onInterceptTouchEvent(MotionEvent ev) {
    // The bar owns every touch in its bounds (drag-to-select); cells stay clickable for
    // accessibility / keyboard activation.
    return true;
  }

  @Override
  public boolean onTouchEvent(MotionEvent ev) {
    switch (ev.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        cancelSettle();
        grabbing = true;
        dragging = false;
        suppressTap = false;
        downX = ev.getX();
        downY = ev.getY();
        if (Float.isNaN(downX) || Float.isNaN(downY)
            || Float.isInfinite(downX) || Float.isInfinite(downY)) {
          grabbing = false; // v0.1.20: NaN touch never grabs; v0.1.21: infinite too
          return true;
        }
        grabStartPos = pos;
        spring[0] = pos;
        spring[1] = 0f;
        lastBoundaryTickMs = -1L;
        animateGrabScale(true);
        tick();
        return true;
      case MotionEvent.ACTION_MOVE:
        if (!grabbing) return true;
        float dx = ev.getX() - downX;
        float dy = ev.getY() - downY;
        if (Float.isNaN(dx) || Float.isNaN(dy)
            || Float.isInfinite(dx) || Float.isInfinite(dy)) {
          return true; // v0.1.20: NaN touch never drags; v0.1.21: infinite too
        }
        boolean wasDragging = dragging;
        if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) >= Math.abs(dy)) {
          dragging = true;
        }
        if (dragging) {
          float cell = cellWidthPx();
          if (cell > 0f) {
            float prevPos = pos;
            pos = LiquidGlassTabBarModel.clampPosition(grabStartPos + dx / cell, count);
            spring[0] = pos;
            spring[1] = 0f;
            applyPosition();
            // v0.1.20: a light tick only when the dragged pill crosses a tab boundary (never for
            // a move inside the same slot), throttled by BOUNDARY_HAPTIC_MIN_MS.
            // v0.1.21 (PadGuard v0.2.7 cross-patch): the move that starts the drag already
            // ticked once on ACTION_DOWN, so the first jump to the finger never adds a second
            // CLOCK_TICK in the same frame (double-tick fix).
            if (wasDragging) {
              int crossed = LiquidGlassTabBarModel.crossedBoundary(prevPos, pos);
              long now = SystemClock.uptimeMillis();
              // v0.1.23 (SmoothOS v0.4.3 · PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): the 45 ms
              // throttle is boundaryHapticDue() — a backwards clock (now < last) is refused
              // before subtracting so it can never overflow into a due tick.
              if (crossed >= 1 && LiquidGlassTabBarModel.boundaryHapticDue(lastBoundaryTickMs, now)) {
                tick();
                lastBoundaryTickMs = now;
              }
            }
          }
        }
        return true;
      case MotionEvent.ACTION_POINTER_UP:
        // v0.1.20: a second finger lifted — cancel this press instead of treating it as a tap.
        if (grabbing) {
          suppressTap = true;
          grabbing = false;
          dragging = false;
          animateGrabScale(false);
          snapTo(selectedIndex());
        }
        return true;
      case MotionEvent.ACTION_UP:
        if (!grabbing) return true;
        grabbing = false;
        animateGrabScale(false);
        if (suppressTap) {
          suppressTap = false;
          dragging = false;
          snapTo(selectedIndex());
          return true;
        }
        if (dragging) {
          dragging = false;
          int target = LiquidGlassTabBarModel.nearestIndex(pos, count);
          selectIndex(target, false);
        } else {
          // v0.1.20 (PadCTS v1.3.0 isTapWithin parity): a press released outside the bar or moved
          // past the touch slop is not a tap — it must not select whichever tab sat under x.
          if (!LiquidGlassTabBarModel.isTapWithin(
              downX, downY, ev.getX(), ev.getY(), getWidth(), getHeight(), touchSlop)) {
            snapTo(selectedIndex());
            return true;
          }
          int idx =
              LiquidGlassTabBarModel.indexAtX(
                  ev.getX(), getWidth(), Math.round(paddingPx), count);
          if (idx >= 0) {
            selectIndex(idx, true);
          } else {
            snapTo(selectedIndex());
          }
        }
        return true;
      case MotionEvent.ACTION_CANCEL:
        if (grabbing) {
          grabbing = false;
          dragging = false;
          animateGrabScale(false);
          snapTo(selectedIndex());
        }
        return true;
      default:
        return true;
    }
  }

  @Override
  public boolean performClick() {
    super.performClick();
    return true;
  }
}
