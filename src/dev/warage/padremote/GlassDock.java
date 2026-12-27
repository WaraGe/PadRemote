package dev.warage.padremote;

import android.graphics.*;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;

/**
 * Blur only the strip behind the dock. Never capture the dock itself.
 *
 * <p>v1.2.1: the backdrop blur belongs to the dock transparency channel only. Its strength follows
 * {@link GlassOpacity#backdropAlpha(int)} — 12 dp at 0 % down to 0 at 100 %, where the blur layer
 * is skipped entirely so scrolled cards and text behind the dock stay sharp and unclouded.
 *
 * <p>v1.2.2 — dirty-only rendering (battery): the backdrop keeps a cached snapshot RenderNode and
 * remembers whether it is <b>dirty</b>. It re-snapshots the page only when
 * <ul>
 *   <li>the page itself was actually redrawn ({@link Views.PageScrollView#setOnContentDraw} — a
 *       scroll, status refresh, text/layout change or tab switch), or</li>
 *   <li>the dock slide hide/show animation moves the backdrop, or</li>
 *   <li>the dock transparency / size changes.</li>
 * </ul>
 * When nothing changed (idle screen) no snapshot, no blur work and no invalidation happens. At
 * 100 % dock transparency the backdrop draws nothing at all and ignores dirty signals; while the
 * dock is scrolled out of view it stops taking snapshots too. The page hook is on the page's own
 * draw pass, so invalidating the backdrop can never poke the page and loop.
 */
final class GlassDock {
  private static final ArrayList<WeakReference<Backdrop>> LIVE = new ArrayList<>();

  static View wrap(ScrollView page, View bar, int insetDp) {
    FrameLayout dock = new FrameLayout(page.getContext());
    float d = page.getResources().getDisplayMetrics().density;
    final Backdrop backdrop =
        Build.VERSION.SDK_INT >= 31 ? new Backdrop(page, d * insetDp) : null;
    if (backdrop != null) dock.addView(backdrop, -1, -1);
    dock.addView(bar, -1, -1);
    final DockScroll controller = new DockScroll(page, dock, backdrop, d);
    page.setOnScrollChangeListener(controller);
    if (backdrop != null && page instanceof Views.PageScrollView) {
      ((Views.PageScrollView) page).setOnContentDraw(controller::onPageContentDrawn);
    }
    return dock;
  }

  /** Live preview while dragging the dock transparency slider; card surfaces are untouched. */
  static void previewTransparency(int percent) {
    pruneLive();
    for (int i = 0; i < LIVE.size(); i++) {
      Backdrop b = LIVE.get(i).get();
      if (b != null) b.setDockPercent(percent);
    }
  }

  private static void pruneLive() {
    for (int i = LIVE.size() - 1; i >= 0; i--) {
      if (LIVE.get(i).get() == null) LIVE.remove(i);
    }
  }

  /**
   * v0.1.12: whether TalkBack touch exploration is on. {@code getSystemService} can return null
   * (or the lookup can throw on a stripped-down system); the old code called
   * {@code isTouchExplorationEnabled()} directly on that result, so every scroll on such a
   * device threw NullPointerException inside the dock listener.
   */
  static boolean touchExplorationEnabled(android.content.Context c) {
    if (c == null) return false;
    try {
      android.view.accessibility.AccessibilityManager am =
          c.getSystemService(android.view.accessibility.AccessibilityManager.class);
      return am != null && am.isTouchExplorationEnabled();
    } catch (RuntimeException e) {
      return false;
    }
  }

  /**
   * Scroll listener for the floating dock: runs the auto-hide travel logic and forwards the page
   * content redraw signal to the backdrop as a dirty flag (no unconditional invalidate anymore).
   */
  private static final class DockScroll implements View.OnScrollChangeListener {
    final FrameLayout dock;
    final Backdrop backdrop;
    final float d;
    int travel;
    boolean hidden;

    DockScroll(ScrollView page, FrameLayout dock, Backdrop backdrop, float d) {
      this.dock = dock;
      this.backdrop = backdrop;
      this.d = d;
    }

    /** The page re-recorded its display list: pixels behind the dock may have changed. */
    void onPageContentDrawn() {
      if (backdrop != null && !hidden) backdrop.markDirty();
    }

    @Override
    public void onScrollChange(View v, int x, int y, int oldX, int oldY) {
      int delta = y - oldY;
      if (Integer.signum(delta) != Integer.signum(travel)) travel = 0;
      travel += delta;
      boolean accessible = touchExplorationEnabled(v.getContext());
      boolean hide = !accessible && y > 24*d && v.canScrollVertically(1)
          && (hidden ? travel > -6*d : travel > 14*d);
      if (hide == hidden || dock.getHeight() == 0) return;
      hidden = hide;
      travel = 0;
      if (backdrop != null) backdrop.markDirty();
      dock.animate().translationY(hide ? dock.getHeight()+32*d : 0)
          .setDuration(hide ? 170 : 215)
          .setInterpolator(new android.view.animation.DecelerateInterpolator())
          .setUpdateListener(a -> {
            // The backdrop moves with the dock, so its snapshot region changes each frame.
            if (backdrop != null) backdrop.markDirty();
          }).start();
    }
  }

  private static final class Backdrop extends View {
    final ScrollView page;
    final float inset;
    final float density;
    final int[] src = new int[2], dst = new int[2];
    final Path mask = new Path();
    final RenderNode node = new RenderNode("Dock backdrop");
    int dockPercent;
    /** True when the cached snapshot must be rebuilt on the next draw (v1.2.2 dirty-only). */
    boolean dirty = true;
    /** True while this view is re-recording the page into its own snapshot (loop guard). */
    boolean capturing;

    Backdrop(ScrollView page, float inset) {
      super(page.getContext());
      this.page = page;
      this.inset = inset;
      this.density = getResources().getDisplayMetrics().density;
      this.dockPercent = LiquidGlassDrawable.currentDockPercent(page.getContext());
      applyBlur();
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      LIVE.add(new WeakReference<>(this));
      if (LIVE.size() > 24) pruneLive();
    }

    /** Applies the dock transparency to the blur strength: 12 dp at 0 %, none at 100 %. */
    private void applyBlur() {
      float factor = GlassOpacity.backdropAlpha(dockPercent);
      float blur = 12f * density * factor;
      if (factor <= 0.001f || blur < 0.5f) {
        node.setRenderEffect(null);
      } else {
        node.setRenderEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP));
      }
    }

    /**
     * Marks the snapshot stale and schedules one repaint. Nothing happens at 100 % dock
     * transparency (the backdrop draws nothing) and while already dirty (no double invalidate).
     */
    void markDirty() {
      if (dockPercent >= GlassOpacity.MAX) return;
      if (dirty || capturing) return;
      dirty = true;
      invalidate();
    }

    void setDockPercent(int percent) {
      int p = GlassOpacity.clamp(percent);
      if (p == dockPercent) return;
      dockPercent = p;
      applyBlur();
      // Repaint once at the new blur strength — or clear the last snapshot at 100 %.
      dirty = true;
      invalidate();
    }

    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
      mask.reset();
      // v1.2: match the Liquid Glass capsule's inner glass rect (inset 7dp, radius = glass height / 2).
      float r = Math.max(0f, (h - 2 * inset) / 2f);
      mask.addRoundRect(inset, inset, w-inset, h-inset, r, r, Path.Direction.CW);
      node.setPosition(0,0,w,h);
      dirty = true;
    }

    protected void onDraw(Canvas c) {
      // 100 % dock transparency = truly clear glass: no blur, no snapshot at all.
      if (dockPercent >= GlassOpacity.MAX) return;
      if (!c.isHardwareAccelerated() || !page.isLaidOut()) return;
      if (dirty) {
        capturing = true;
        try {
          page.getLocationInWindow(src);
          getLocationInWindow(dst);
          Canvas layer = node.beginRecording();
          try {
            layer.translate(src[0]-dst[0], src[1]-dst[1]-page.getScrollY());
            page.draw(layer);
          } finally {
            node.endRecording();
          }
          dirty = false;
        } finally {
          capturing = false;
        }
      }
      c.save();
      c.clipPath(mask);
      c.drawRenderNode(node);
      c.restore();
    }
  }
}
