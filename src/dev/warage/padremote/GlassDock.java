// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import android.content.Context;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ScrollView;

/**
 * Floating dock wrapper for the bottom liquid glass capsule bar (v0.1.18).
 *
 * <p>v0.1.18 user feedback: the frosty RenderEffect backdrop blur (12–22 dp) was removed — the
 * tab bar is now crisp translucent crystal glass drawn by {@link LiquidGlassDrawable}
 * ({@code STYLE_CAPSULE} / {@code STYLE_INDICATOR}) with a specular rim and lens glint on the
 * glass piece itself. There is no backdrop RenderNode and no blur work behind the dock anymore.
 *
 * <p>What stays: the auto-hide travel logic — scrolling down slides the dock away, scrolling
 * back up (or reaching the top) slides it back in — and the TalkBack guard that keeps the dock
 * visible while touch exploration is on (a screen-reader user must never lose the tab bar).
 */
final class GlassDock {
  private GlassDock() {}

  /** Wraps the bar in a transparent container that slides away on downward scroll. */
  static View wrap(ScrollView page, View bar) {
    FrameLayout dock = new FrameLayout(page.getContext());
    dock.addView(bar, -1, -1);
    final float d = page.getResources().getDisplayMetrics().density;
    final DecelerateInterpolator decelerate = new DecelerateInterpolator();
    page.setOnScrollChangeListener(new View.OnScrollChangeListener() {
      int travel;
      boolean hidden;

      @Override
      public void onScrollChange(View v, int x, int y, int oldX, int oldY) {
        int delta = y - oldY;
        if (Integer.signum(delta) != Integer.signum(travel)) travel = 0;
        travel += delta;
        boolean accessible = touchExplorationEnabled(v.getContext());
        boolean hide =
            !accessible
                && y > 24 * d
                && v.canScrollVertically(1)
                && (hidden ? travel > -6 * d : travel > 14 * d);
        if (hide == hidden || dock.getHeight() == 0) return;
        hidden = hide;
        travel = 0;
        dock
            .animate()
            .translationY(hide ? dock.getHeight() + 32 * d : 0)
            .setDuration(hide ? 170 : 215)
            .setInterpolator(decelerate)
            .start();
      }
    });
    return dock;
  }

  /** Legacy signature (v0.1.0–v0.1.17 passed the old shadow inset in dp); the inset is unused. */
  static View wrap(ScrollView page, View bar, int insetDp) {
    return wrap(page, bar);
  }

  /**
   * Legacy transparency hook: v0.1.17 updated a blur backdrop strength here. The blur is gone in
   * v0.1.18, so the dock surfaces are repainted directly by
   * {@link LiquidGlassDrawable#previewDockTransparency(int)} and this is a no-op.
   */
  static void previewTransparency(int percent) {
    // No backdrop blur layer exists anymore (v0.1.18 crystal glass feedback).
  }

  /**
   * Whether TalkBack touch exploration is on. {@code getSystemService} can return null (or the
   * lookup can throw on a stripped-down system); calling {@code isTouchExplorationEnabled()}
   * directly on that result would throw NullPointerException inside every scroll on such a
   * device (v0.1.12 fix kept: null-safe lookup).
   */
  static boolean touchExplorationEnabled(android.content.Context c) {
    if (c == null) return false;
    try {
      AccessibilityManager am = c.getSystemService(AccessibilityManager.class);
      return am != null && am.isTouchExplorationEnabled();
    } catch (RuntimeException e) {
      return false;
    }
  }
}
