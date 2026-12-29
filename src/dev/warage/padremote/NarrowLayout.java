// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — narrow-window (multi-window / split-screen) layout rules (v1.1.8). Pure Java (no
// Android imports) so PadCtsTest can verify the 6-language label budget at 360–480 dp on the
// desktop JVM.
package dev.warage.padremote;

/**
 * Layout decisions for narrow windows (v1.1.8).
 *
 * <p>On the tablet in full screen (≥ 600 dp wide) the 5-up launcher icon row, the 3-up language
 * grid and the single-line STATUS checklist rows (label | state pill | refresh cue) have plenty
 * of room. In a multi-window or split-screen window the same screen can be only 360–480 dp wide
 * (card content 288–408 dp):
 *
 * <ul>
 *   <li>5 icon cells are ~54 dp wide at 360 dp (each cell: 2 dp row margin + 2 dp padding per
 *       side), narrower than the widest 12 sp icon label (Thai "ไทเทเนียม" ≈ 96 dp, Russian
 *       "Фиолетовый" ≈ 74 dp, Japanese "バイオレット" ≈ 72 dp) — the single-line label is cut.
 *       Below {@link #ICON_FIVE_MIN_DP} (620 dp: a 5-up cell at 600 dp is still 93.6 dp) the
 *       grid uses {@link #ICON_THREE_COLUMNS} columns
 *       (3 + 2 with a spacer so every cell keeps the same width) and the label may wrap to two
 *       lines.
 *   <li>the 3-up language grid gives each cell ~91 dp at 360 dp (75 dp after the 8 dp padding),
 *       and the selected cell also spends 16 dp + 6 dp on its check badge: "English"/"Русский"
 *       (15 sp ≈ 65 dp) no longer fit and were ellipsized to "Englis…". Below
 *       {@link #LANGUAGE_THREE_MIN_DP} the grid uses {@link #LANGUAGE_TWO_COLUMNS} columns.
 *   <li>a right-hand state pill such as Thai "กำลังเชื่อมต่อใหม่" (~192 dp incl. dot + padding)
 *       leaves the single-line label of a STATUS row only ~58 dp at 360 dp. Below the full-width
 *       tablet threshold ({@link #WIDE_MIN_DP}) the pill moves under the label instead and the
 *       label may wrap onto two lines.
 *   <li>the Liquid Glass dialog puts its two buttons side by side: at 360 dp the dialog is
 *       328 dp wide (272 dp inside the 28 dp padding) and each half-width button has ~92 dp of
 *       text — Russian "Открыть настройки" (154 dp) / Thai (150 dp) wrapped to two lines. Below
 *       600 dp the dialog buttons stack full width; the signature-mismatch dialog's long
 *       "Открыть настройки приложения" (Korean 134 dp, Russian 346 dp) always stacks.
 * </ul>
 */
public final class NarrowLayout {
  private NarrowLayout() {}

  /** Full-width tablet layout threshold, the same 600 dp used by {@code Views.wide()}. */
  public static final int WIDE_MIN_DP = 600;

  /** v0.1.19: the page body is capped at 960 dp and centered on wide screens (Views.READABLE_WIDTH). */
  public static final int READABLE_WIDTH_DP = 960;

  /** Narrow (multi-window) range checked by the tests: 360 dp … 480 dp. */
  public static final int NARROW_MIN_DP = 360;
  public static final int NARROW_MAX_DP = 480;

  /**
   * From this screen width up a 5-up icon row leaves each cell ≥ 96 dp of label width (Thai
   * "ไทเทเนียม" 96 dp). At the full-width 600 dp threshold the page uses its 28 dp side padding
   * (card content 508 dp), so a 5-up cell gives (508 − 20) / 5 − 4 = 93.6 dp — 2.4 dp short; the
   * exact fit is 612 dp. 620 dp keeps a small margin. Below that the icon card uses 3 columns.
   */
  public static final int ICON_FIVE_MIN_DP = 620;

  public static final int ICON_FIVE_COLUMNS = 5;
  public static final int ICON_THREE_COLUMNS = 3;

  /**
   * From this screen width up the 3-up language grid leaves ≥ 87 dp for a selected label
   * (check badge 16 + 6 dp, then "English"/"Русский" 15 sp ≈ 65 dp): 410 dp gives 92 − 22 = 70 dp.
   * A 360 dp window uses 2 columns (3 rows of 2).
   */
  public static final int LANGUAGE_THREE_MIN_DP = 410;

  public static final int LANGUAGE_THREE_COLUMNS = 3;
  public static final int LANGUAGE_TWO_COLUMNS = 2;

  /**
   * Below the full-width tablet threshold the STATUS state pill is placed under the label instead
   * of beside it: side by side, a ~192 dp pill leaves the label ~58 dp at 360 dp.
   */
  public static final int STACK_PILL_BELOW_DP = WIDE_MIN_DP;

  /** Horizontal padding of the page body for the given screen width (Views.page: 16 / 28 dp). */
  public static int pageSideDp(int screenWidthDp) {
    return screenWidthDp >= WIDE_MIN_DP ? 28 : 16;
  }

  /**
   * v0.1.19 (PadCTS v1.2.8 parity): left edge in dp where the page content starts on a screen of
   * the given width — the centered 960 dp page plus its side padding. The top bar must use the
   * same left start line, otherwise on a landscape 1280 dp tablet it sits at 16 dp while the page
   * begins at 188 dp (1280 − 960)/2 + 28. 1280 → 188, 800 → 28, 360 → 16.
   */
  public static float contentLeftDp(int screenWidthDp) {
    float pageLeft = Math.max(0f, (screenWidthDp - READABLE_WIDTH_DP) / 2f);
    return pageLeft + pageSideDp(screenWidthDp);
  }

  /** Width of a card's inner content area (page side padding + card 20 dp padding on both sides, v1.2). */
  public static float cardContentWidthDp(int screenWidthDp) {
    return screenWidthDp - 2f * pageSideDp(screenWidthDp) - 2f * 20f;
  }

  /**
   * Label width beside the ON/OFF Switch in {@code Views.toggleRow} (v1.2): card content minus the
   * Switch (~52 dp) and its 12 dp left margin. The label may wrap up to 3 lines.
   */
  public static float toggleLabelWidthDp(int screenWidthDp) {
    return cardContentWidthDp(screenWidthDp) - 52f - 12f;
  }

  /** Width of one of the two 0 % / 100 % endpoint labels under the transparency slider. */
  public static float glassEndpointWidthDp(int screenWidthDp) {
    return cardContentWidthDp(screenWidthDp) / 2f;
  }

  /**
   * Text width of a full-width vertical choice cell (v1.2.2 — LANGUAGE/THEME Auto rows): card
   * content minus cell padding 16 dp, cell margins 6 dp and the selected check badge 16 + 6 dp.
   */
  public static float autoCellTextWidthDp(int screenWidthDp) {
    return cardContentWidthDp(screenWidthDp) - 16f - 6f - 22f;
  }

  /** Text width inside a full-width card button (button 16 dp side padding on both sides, v0.1.11). */
  public static float cardButtonTextWidthDp(int screenWidthDp) {
    return cardContentWidthDp(screenWidthDp) - 2f * UiScale.BUTTON_SIDE_PAD_DP;
  }

  /**
   * v0.1.11: below the full-width tablet threshold the 설정 group header puts its live status on
   * its own line under the title (title gets the full card width and may wrap to 2 lines).
   */
  public static boolean stackSettingsStatus(int screenWidthDp) {
    return screenWidthDp < WIDE_MIN_DP;
  }

  /** Gap left between the footer text and the top of the floating dock at the end of the scroll. */
  public static int footerToDockGapDp() {
    return PAGE_BOTTOM_DP - (DOCK_HEIGHT_DP + DOCK_MARGIN_DP);
  }

  /** Mirrors of the layout metrics in {@code Views} (kept here so this pure-Java rule is testable). */
  public static final int PAGE_BOTTOM_DP = 136;
  public static final int DOCK_HEIGHT_DP = 64;
  public static final int DOCK_MARGIN_DP = 14;

  /** 5 icon columns on full-width screens, 3 columns in narrow windows. */
  public static int iconColumns(int screenWidthDp) {
    return screenWidthDp >= ICON_FIVE_MIN_DP ? ICON_FIVE_COLUMNS : ICON_THREE_COLUMNS;
  }

  /**
   * Label width inside one icon cell: the row gives every cell an equal weight, each cell has
   * 2 dp left/right margins (iconChoiceCell) and 2 dp left/right padding.
   */
  public static float iconCellContentWidthDp(int screenWidthDp, int columns) {
    if (columns <= 0) return 0f;
    float cell = (cardContentWidthDp(screenWidthDp) - 4f * columns) / columns;
    return cell - 4f;
  }

  /** Number of language cells per row: 3 on the full-width grid, 2 in a 360–409 dp window. */
  public static int languageColumns(int screenWidthDp) {
    return screenWidthDp >= LANGUAGE_THREE_MIN_DP
        ? LANGUAGE_THREE_COLUMNS
        : LANGUAGE_TWO_COLUMNS;
  }

  /**
   * Content width inside one language cell (langChoiceCell: 3 dp margins + 8 dp padding on both
   * sides). A selected cell loses another 22 dp for its 16 dp check badge and 6 dp gap.
   */
  public static float languageCellContentWidthDp(int screenWidthDp, int columns) {
    if (columns <= 0) return 0f;
    return (cardContentWidthDp(screenWidthDp) - 6f * columns) / columns - 16f;
  }

  /** Text width left for a label in a selected language cell (check badge 16 + 6 dp gap). */
  public static float languageSelectedTextWidthDp(int screenWidthDp, int columns) {
    return Math.max(0f, languageCellContentWidthDp(screenWidthDp, columns) - 22f);
  }

  /** True when a STATUS checklist row should put its state pill under the label (narrow window). */
  public static boolean stackCheckPill(int screenWidthDp) {
    return screenWidthDp < STACK_PILL_BELOW_DP;
  }

  /**
   * Label width in a stacked narrow STATUS row: card content − row padding 10 (6 + 4) − words
   * right margin 8 − refresh cue 24 (16 dp icon + 6 + 2 dp margins).
   */
  public static float stackedCheckWordsWidthDp(int screenWidthDp) {
    return cardContentWidthDp(screenWidthDp) - 10f - 8f - 24f;
  }

  /**
   * Width inside the Liquid Glass dialog (showGlassDialog): window = min(520, screen − 32),
   * content = window − 2 × padding (v0.1.11: {@link UiScale#DIALOG_PAD_DP} = 20dp, was 28dp →
   * 288dp at 360dp instead of 272dp; the thinner frame is part of the compact popup budget).
   */
  public static float dialogInnerWidthDp(int screenWidthDp) {
    float window = Math.min(520f, screenWidthDp - 32f);
    return Math.max(0f, window - 2f * UiScale.DIALOG_PAD_DP);
  }

  /** Text width left for one button in a horizontal k-up dialog button row (16 dp side padding). */
  public static float dialogButtonTextBudgetDp(int screenWidthDp, int columns) {
    if (columns <= 0) return 0f;
    float inner = dialogInnerWidthDp(screenWidthDp);
    float button = (inner - 8f * columns) / columns;
    return button - 2f * UiScale.BUTTON_SIDE_PAD_DP;
  }

  /** True when a Liquid Glass dialog should stack its two buttons full width (narrow window). */
  public static boolean stackDialogButtons(int screenWidthDp) {
    return screenWidthDp < WIDE_MIN_DP;
  }

  /**
   * Width of one cell in the floating 3-tab Liquid Glass capsule (bottomNav): the capsule is
   * min(520, screen − 40) wide minus its 8 dp row padding, split into 3 equal cells.
   */
  public static float tabCellWidthDp(int screenWidthDp) {
    return (Math.min(520f, screenWidthDp - 40f) - 8f) / 3f;
  }
}
