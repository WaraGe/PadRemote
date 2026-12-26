// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — dialog height cap and keyboard-inset arithmetic (v0.1.9). Pure Java (no Android
// imports) so the desktop JVM tests can pin the 85 % dialog cap and the IME padding rules.
package dev.warage.padremote;

/**
 * Screen-fit rules for the Android UI (v0.1.9).
 *
 * <p>The three app dialogs (name / profile edit / confirmation) used to be a plain vertical
 * {@code LinearLayout} laid out with {@code WRAP_CONTENT} and no scroll container: on a phone in
 * landscape (≈ 360 dp tall) or with the keyboard up, the profile-edit dialog (title + 3 labels +
 * 3 fields + 취소/저장) grew past the screen and the bottom buttons were clipped off. Every dialog
 * now has a scrollable body and a fixed action row, and the whole dialog is capped at
 * {@link #DIALOG_MAX_PERCENT} % of the screen (or the space left above the keyboard, whichever is
 * smaller).
 *
 * <p>The activity is edge-to-edge ({@code setDecorFitsSystemWindows(false)}) on API 30+, so
 * {@code adjustResize} alone no longer keeps the connection fields (IP / port / token / MAC) or
 * the clipboard / keyboard inputs above the keyboard: the frame must pad its bottom by the larger
 * of the system-bar inset and the IME inset ({@link #imeBottomPadding}).
 */
public final class ScreenFit {
  private ScreenFit() {}

  /** Dialogs never grow taller than this share of the screen height. */
  public static final int DIALOG_MAX_PERCENT = 85;

  /** Largest dialog height in px for a screen of {@code screenHeightPx} (85 %, floored). */
  public static int dialogMaxHeightPx(int screenHeightPx) {
    if (screenHeightPx <= 0) return 0;
    return (int) ((long) screenHeightPx * DIALOG_MAX_PERCENT / 100L);
  }

  /**
   * Height budget for a dialog: at most 85 % of the screen AND never taller than the height the
   * window actually offers (which shrinks above the keyboard). A non-positive
   * {@code availableHeightPx} (unspecified measure pass) falls back to the screen cap.
   */
  public static int dialogBudgetPx(int screenHeightPx, int availableHeightPx) {
    int cap = dialogMaxHeightPx(screenHeightPx);
    if (availableHeightPx <= 0) return cap;
    return Math.min(cap, availableHeightPx);
  }

  /**
   * Maximum height of the dialog's scrolling body: the budget minus the fixed chrome (padding +
   * title + action row). Never negative, so the fixed buttons always keep their space.
   */
  public static int dialogScrollMaxHeightPx(int budgetPx, int chromePx) {
    if (budgetPx <= 0) return 0;
    return Math.max(0, budgetPx - Math.max(0, chromePx));
  }

  /** Final window height when the content was measured: content height, capped at 85 %. */
  public static int dialogWindowHeightPx(int contentHeightPx, int screenHeightPx) {
    if (contentHeightPx <= 0) return 0;
    int cap = dialogMaxHeightPx(screenHeightPx);
    return cap <= 0 ? contentHeightPx : Math.min(contentHeightPx, cap);
  }

  /**
   * Bottom padding of the edge-to-edge activity frame: the larger of the system-bar inset and the
   * IME (keyboard) inset, so the page and its focused field end above the keyboard.
   */
  public static int imeBottomPadding(int systemBarsBottomPx, int imeBottomPx) {
    return Math.max(Math.max(0, systemBarsBottomPx), Math.max(0, imeBottomPx));
  }

  /** True when the IME inset reports a visible keyboard. */
  public static boolean imeShown(int imeBottomPx) {
    return imeBottomPx > 0;
  }
}
