// SPDX-License-Identifier: GPL-3.0-only
// Adapted from wolfdate25/ember's core Views.java design system (GPL-3.0-only).
// See THIRD_PARTY_NOTICES.md.
// v0.1.18: every spacing value comes from UiSpec (8 · 16 · 24 dp only), corners follow the
// concentric formula (card 24 dp / padding 16 dp → inner 8 dp; tab bar 28 / 4 → 24), buttons are
// 48 dp tall with 8 dp gaps, and the filled accent style is reserved for the single core CTA per
// screen/section (Views.primaryButton); selected options use Views.selectedButton (outlined).
package dev.warage.padremote;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.CompoundButton;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Shared design system (same visual language as Ember): theme-aware colors from
 * res/values[-night]/colors.xml, a small type scale, and the components every card is built from.
 */
final class Views {
  private Views() {}

  /**
   * Type scale, in sp (v0.1.11 compact scale from {@link UiScale}; buttons and dialogs use their
   * own {@code UiScale.DIALOG_*} / {@code BUTTON_SP} sizes).
   */
  static final int DISPLAY = UiScale.PAGE_TITLE_SP,
      TITLE = UiScale.CARD_TITLE_SP,
      HEADING = UiScale.SECTION_TITLE_SP,
      BODY = UiScale.BODY_SP,
      CAPTION = UiScale.CAPTION_SP,
      LABEL = UiScale.LABEL_SP;

  /**
   * v0.1.11: sets a text size in px so the system font scale only counts up to {@code maxScale}.
   * A phone/tablet with the largest font setting no longer pushes dialog titles, body text or
   * buttons past the dialog width or height (the popup text was reported as too big to read).
   */
  static void cappedText(TextView t, Context c, int sp, float maxScale) {
    if (t == null || c == null) return;
    DisplayMetrics dm = c.getResources().getDisplayMetrics();
    float fontScale = c.getResources().getConfiguration().fontScale;
    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiScale.cappedPx(sp, dm.density, fontScale, maxScale));
  }

  private static final int READABLE_WIDTH = 960;
  private static final int HAIRLINE_DP = 1;

  /** Floating Liquid Glass capsule navigation bar metrics (v0.1.18 UiSpec: 72dp / 16dp). */
  static final int NAV_BAR_HEIGHT_DP = UiSpec.BAR_HEIGHT;
  static final int NAV_BAR_MARGIN_DP = UiSpec.BAR_BOTTOM_MARGIN;
  /** Bottom padding of every tab page so content scrolls clear of the floating capsule bar. */
  static final int PAGE_BOTTOM_DP = UiSpec.PAGE_BOTTOM_PADDING;

  enum Tone {
    INFO,
    WARNING,
    DANGER,
    SUCCESS
  }

  static int dp(Context c, int n) {
    return Math.round(c.getResources().getDisplayMetrics().density * n);
  }

  static int color(Context c, int res) {
    return c.getColor(res);
  }

  static Typeface medium() {
    return Typeface.create("sans-serif-medium", Typeface.NORMAL);
  }

  static boolean wide(Context c) {
    return c.getResources().getConfiguration().screenWidthDp >= 600;
  }

  static GradientDrawable rounded(Context c, int fill, int radiusDp) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(fill);
    d.setCornerRadius(dp(c, radiusDp));
    return d;
  }

  /** Outlined variant used by the selected (non-CTA) option buttons. */
  static GradientDrawable roundedStroke(
      Context c, int fill, int stroke, int strokeDp, int radiusDp) {
    GradientDrawable d = rounded(c, fill, radiusDp);
    d.setStroke(dp(c, strokeDp), stroke);
    return d;
  }

  // ---- Layout ----

  /** A page body whose width is capped for readable line lengths on large screens. */
  static LinearLayout page(Context c) {
    LinearLayout l = clamped(c, READABLE_WIDTH);
    l.setOrientation(LinearLayout.VERTICAL);
    int side = wide(c) ? UiSpec.PAGE_SIDE_WIDE : UiSpec.PAGE_SIDE_NARROW;
    // v0.1.18: bottom padding 120 dp (5 × 24) clears the 72 dp floating bar + 16 dp margin.
    l.setPadding(
        dp(c, side), dp(c, UiSpec.GROUP_GAP), dp(c, side), dp(c, UiSpec.PAGE_BOTTOM_PADDING));
    return l;
  }

  /**
   * v0.1.19: a container capped at {@code maxDp} (measured EXACTLY at the cap when the parent
   * offers more), centered by a parent with CENTER_HORIZONTAL gravity. The top bar uses this so
   * it shares the page's 960 dp left start line on landscape tablets.
   */
  static LinearLayout clamped(Context c, int maxDp) {
    return new Clamped(c, dp(c, Math.max(1, maxDp)));
  }

  static ScrollView scroll(LinearLayout l) {
    PageScrollView s = new PageScrollView(l.getContext());
    s.setFillViewport(true);
    s.setClipToPadding(false);
    s.setVerticalScrollBarEnabled(false);
    s.addView(l, new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
    return s;
  }

  /**
   * ScrollView that notifies when its own display list is drawn/re-recorded (v1.2.2). Kept for
   * source compatibility; the v0.1.18 GlassDock no longer runs a blur backdrop (crystal glass,
   * no frost blur), so the hook currently has no listener attached.
   */
  static final class PageScrollView extends ScrollView {
    private Runnable onContentDraw;

    PageScrollView(Context c) {
      super(c);
    }

    void setOnContentDraw(Runnable r) {
      onContentDraw = r;
    }

    @Override
    public void draw(Canvas canvas) {
      super.draw(canvas);
      Runnable r = onContentDraw;
      if (r != null) r.run();
    }
  }

  /**
   * Buttons side by side on wide screens, stacked on phones.
   *
   * <p>v0.1.18: wide rows are capped at {@link UiScale#ACTION_ROW_MAX_DP} (416 dp, on the 8 dp
   * grid) and right-aligned; phones keep the full-width stack. Adjacent buttons keep 8 dp between
   * them (styledButton right/bottom margin only).
   */
  static LinearLayout actions(LinearLayout parent) {
    Context c = parent.getContext();
    boolean rowWise = wide(c);
    LinearLayout row =
        rowWise ? new CappedRow(c, dp(c, UiScale.ACTION_ROW_MAX_DP)) : new LinearLayout(c);
    row.setOrientation(rowWise ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, dp(c, UiSpec.GROUP_GAP), 0, 0);
    if (rowWise) p.gravity = Gravity.END;
    parent.addView(row, p);
    return row;
  }

  /**
   * v0.1.11: a plain horizontal row (media/volume/power buttons, key grids, chip rows) capped at
   * {@link UiScale#ACTION_ROW_MAX_DP} on every width so its weighted buttons stay compact on a
   * tablet card instead of stretching to 200–280dp each.
   */
  static LinearLayout cappedRow(Context c, int maxDp) {
    LinearLayout r = new CappedRow(c, dp(c, Math.max(1, maxDp)));
    r.setOrientation(LinearLayout.HORIZONTAL);
    return r;
  }

  /**
   * Always-vertical button column (v1.1.8): for a dialog whose buttons carry long labels in every
   * language so they never wrap inside a half-width cell even on full width.
   */
  static LinearLayout buttonColumn(LinearLayout parent) {
    Context c = parent.getContext();
    LinearLayout column = new LinearLayout(c);
    column.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, dp(c, UiSpec.GROUP_GAP), 0, 0);
    parent.addView(column, p);
    return column;
  }

  static LinearLayout card(LinearLayout parent) {
    Context c = parent.getContext();
    LinearLayout card = new LinearLayout(c);
    card.setOrientation(LinearLayout.VERTICAL);
    // v0.1.18: flat solid surface + 1 dp hairline, 24 dp concentric radius, 16 dp padding;
    // cards sit 24 dp apart (UiSpec.SECTION_GAP).
    card.setBackground(LiquidGlassDrawable.card(c));
    card.setPadding(
        dp(c, UiSpec.CARD_PADDING),
        dp(c, UiSpec.CARD_PADDING),
        dp(c, UiSpec.CARD_PADDING),
        dp(c, UiSpec.CARD_PADDING));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, 0, 0, dp(c, UiSpec.SECTION_GAP));
    parent.addView(card, p);
    return card;
  }

  /**
   * v0.1.18 minimal layout (Apple TV Remote / Things 3 feel): a borderless section — one small
   * secondary title line and a plain vertical container, no card frame or nested boxes.
   */
  static LinearLayout section(LinearLayout parent, String title) {
    Context c = parent.getContext();
    if (title != null && !title.isEmpty()) {
      TextView t = new TextView(c);
      t.setText(title);
      t.setTextSize(CAPTION + 1);
      t.setTypeface(medium());
      t.setTextColor(color(c, R.color.op_text_secondary));
      LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
      tp.setMargins(0, dp(c, UiSpec.TWO), 0, dp(c, UiSpec.GROUP_GAP));
      parent.addView(t, tp);
    }
    LinearLayout box = new LinearLayout(c);
    box.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, 0, 0, dp(c, UiSpec.SECTION_GAP));
    parent.addView(box, p);
    return box;
  }

  static void divider(LinearLayout parent) {
    Context c = parent.getContext();
    View line = new View(c);
    line.setBackgroundColor(color(c, R.color.op_outline));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, HAIRLINE_DP)));
    p.setMargins(0, dp(c, UiSpec.TWO), 0, 0);
    parent.addView(line, p);
  }

  // ---- Text ----

  private static TextView styled(
      LinearLayout parent, String value, int size, int colorRes, boolean emphasis) {
    Context c = parent.getContext();
    TextView t = new TextView(c);
    t.setText(value);
    t.setTextSize(size);
    t.setTextColor(color(c, colorRes));
    if (emphasis) t.setTypeface(medium());
    t.setLineSpacing(0, 1.2f);
    parent.addView(t);
    return t;
  }

  static TextView title(LinearLayout parent, String value) {
    TextView t = styled(parent, value, TITLE, R.color.op_text, true);
    t.setPadding(0, 0, 0, dp(parent.getContext(), UiSpec.GROUP_GAP));
    return t;
  }

  static TextView heading(LinearLayout parent, String value) {
    TextView t = styled(parent, value, HEADING, R.color.op_text, true);
    t.setPadding(0, dp(parent.getContext(), UiSpec.GROUP_GAP), 0, dp(parent.getContext(), UiSpec.GROUP_GAP));
    return t;
  }

  static TextView body(LinearLayout parent, String value) {
    TextView t = styled(parent, value, BODY, R.color.op_text_secondary, false);
    t.setPadding(0, 0, 0, dp(parent.getContext(), UiSpec.GROUP_GAP));
    return t;
  }

  static TextView caption(LinearLayout parent, String value) {
    TextView t = styled(parent, value, CAPTION, R.color.op_text_muted, false);
    t.setPadding(0, 0, 0, dp(parent.getContext(), UiSpec.GROUP_GAP));
    return t;
  }

  /**
   * v0.1.31 (PadGuard v0.3.5 · NextStop v0.1.39 parity): a tappable check-history row — the same
   * caption look as {@link #caption}, with a 48 dp minimum touch height, ripple feedback, focus
   * support and a TalkBack description. The whole row is one touch target; the label wraps freely
   * (no singleLine) so a long reason stays readable at 360 dp × 1.15×.
   * v0.1.39 (PadCTS v1.3.16 · SmoothOS v0.5.4 parity): an optional long-press action — a failed
   * download row long-pressed copies its masked detail body (TalkBack exposes the long click as
   * a standard action).
   */
  static TextView tapCaption(
      LinearLayout parent,
      String value,
      String description,
      Runnable onClick,
      Runnable longPressAction) {
    Context c = parent.getContext();
    TextView t = new TextView(c);
    t.setText(value);
    t.setTextSize(CAPTION);
    t.setTextColor(color(c, R.color.op_text_muted));
    t.setLineSpacing(0, 1.18f);
    t.setMinHeight(dp(c, UiSpec.TOUCH_MIN));
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setPadding(dp(c, 8), dp(c, 8), dp(c, 8), dp(c, 8));
    t.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(color(c, R.color.op_outline)),
            null,
            rounded(c, 0xffffffff, UiSpec.INNER_RADIUS)));
    t.setClickable(true);
    t.setFocusable(true);
    if (description != null && !description.isEmpty()) t.setContentDescription(description);
    t.setOnClickListener(v -> onClick.run());
    if (longPressAction != null) {
      t.setLongClickable(true);
      t.setOnLongClickListener(
          v -> {
            longPressAction.run();
            return true;
          });
    }
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, 0, 0, dp(c, UiSpec.GROUP_GAP));
    parent.addView(t, p);
    return t;
  }

  /** The same tappable caption without a long-press action. */
  static TextView tapCaption(LinearLayout parent, String value, String description, Runnable onClick) {
    return tapCaption(parent, value, description, onClick, null);
  }

  /** Small all-caps label above a heading. */
  static TextView overline(LinearLayout parent, String value) {
    TextView t = styled(parent, value, LABEL, R.color.op_primary, true);
    t.setLetterSpacing(0.10f);
    t.setPadding(0, 0, 0, dp(parent.getContext(), UiSpec.GROUP_GAP));
    return t;
  }

  /** Selectable monospace box for raw device output (concentric 8 dp radius inside a card). */
  static TextView output(LinearLayout parent, String value) {
    Context c = parent.getContext();
    TextView t = new TextView(c);
    t.setText(value);
    t.setTextSize(CAPTION);
    t.setTypeface(Typeface.MONOSPACE);
    t.setTextColor(color(c, R.color.op_text_secondary));
    t.setTextIsSelectable(true);
    t.setBackground(rounded(c, color(c, R.color.op_surface_high), UiSpec.INNER_RADIUS));
    t.setPadding(
        dp(c, UiSpec.TWO), dp(c, UiSpec.TWO), dp(c, UiSpec.TWO), dp(c, UiSpec.TWO));
    t.setLineSpacing(0, 1.15f);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, dp(c, UiSpec.GROUP_GAP), 0, dp(c, UiSpec.GROUP_GAP));
    parent.addView(t, p);
    return t;
  }

  /** Page title with a one-line summary and an optional refresh action. */
  static void header(LinearLayout page, String title, String summary, Runnable refresh) {
    Context c = page.getContext();
    LinearLayout row = new LinearLayout(c);
    row.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout words = new LinearLayout(c);
    words.setOrientation(LinearLayout.VERTICAL);
    TextView t = styled(words, title, DISPLAY, R.color.op_text, false);
    t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    if (summary != null) {
      TextView s = styled(words, summary, BODY, R.color.op_text_secondary, false);
      s.setLineSpacing(0, 1.22f);
      s.setPadding(0, dp(c, UiSpec.GROUP_GAP), 0, 0);
    }
    row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
    if (refresh != null) row.addView(iconButton(c, R.drawable.op_ic_refresh, Lang.t("a11y_refresh"), refresh));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, 0, 0, dp(c, UiSpec.SECTION_GAP));
    page.addView(row, p);
  }

  /** Card heading trio used at the top of every card: overline, title, plain-language summary. */
  static void cardHeader(LinearLayout card, String overline, String title, String summary) {
    overline(card, overline);
    title(card, title);
    if (summary != null && !summary.isEmpty()) {
      TextView s = styled(card, summary, BODY, R.color.op_text_secondary, false);
      s.setLineSpacing(0, 1.22f);
      s.setPadding(0, 0, 0, dp(card.getContext(), UiSpec.GROUP_GAP));
    }
  }

  /** Card heading trio with a badge at the right of the overline row (v0.2, e.g. "5/7 준비됨"). */
  static void cardHeaderBadge(
      LinearLayout card, String overline, TextView badge, String title, String summary) {
    Context c = card.getContext();
    LinearLayout row = new LinearLayout(c);
    row.setGravity(Gravity.CENTER_VERTICAL);
    TextView ov = overline(row, overline);
    ov.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
    if (badge != null) {
      LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
      bp.setMargins(dp(c, UiSpec.GROUP_GAP), 0, 0, 0);
      row.addView(badge, bp);
    }
    card.addView(row, new LinearLayout.LayoutParams(-1, -2));
    title(card, title);
    if (summary != null && !summary.isEmpty()) {
      TextView s = styled(card, summary, BODY, R.color.op_text_secondary, false);
      s.setLineSpacing(0, 1.22f);
      s.setPadding(0, 0, 0, dp(c, UiSpec.GROUP_GAP));
    }
  }

  // ---- Buttons ----

  /** Tonal button for ordinary actions. */
  static Button button(LinearLayout l, String title, Runnable action) {
    Context c = l.getContext();
    return styledButton(
        l,
        title,
        action,
        color(c, R.color.op_primary_container),
        color(c, R.color.op_on_primary_container),
        0);
  }

  /**
   * The one filled accent CTA of a screen / section ({@code op_primary}). Do not use for selected
   * options or secondary actions (reel 1: accent colour marks the core CTA only).
   */
  static Button primaryButton(LinearLayout l, String title, Runnable action) {
    Context c = l.getContext();
    return styledButton(
        l, title, action, color(c, R.color.op_primary), color(c, R.color.op_on_primary), 0);
  }

  /**
   * v0.1.18: selected option style — surface fill with a 2 dp accent outline and accent text
   * instead of a filled accent fill, so the accent colour only marks the single core CTA.
   */
  static Button selectedButton(LinearLayout l, String title, Runnable action) {
    Context c = l.getContext();
    return styledButton(
        l,
        title,
        action,
        color(c, R.color.op_surface_high),
        color(c, R.color.op_primary),
        2);
  }

  /** Button for removal, restore-to-stock and other actions that undo work. */
  static Button dangerButton(LinearLayout l, String title, Runnable action) {
    Context c = l.getContext();
    return styledButton(
        l,
        title,
        action,
        color(c, R.color.op_danger_container),
        color(c, R.color.op_danger),
        0);
  }

  /**
   * v0.0.8: re-applies a button's theme colors from the current resources. Used by the open
   * dialog palette refresh when the system dark/light mode flips while a dialog is showing.
   */
  static void applyButtonPalette(Button b, Context c, int fillRes, int textRes) {
    if (b == null || c == null) return;
    int fill = color(c, fillRes);
    int textColor = color(c, textRes);
    b.setTextColor(textColor);
    b.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf((textColor & 0x00ffffff) | 0x33000000),
            rounded(c, fill, UiSpec.INNER_RADIUS),
            null));
  }

  /**
   * v0.1.18: 48 dp tall button, 14sp text capped at 1.2x font scale, 16 dp side padding, 8 dp
   * concentric corners (24 − 16 in a card), 8 dp gap to the next button (right margin when
   * horizontal, bottom margin when stacked — the left edge stays on the single start line).
   */
  private static Button styledButton(
      LinearLayout l, String title, Runnable action, int fill, int textColor, int strokePx) {
    Context c = l.getContext();
    Button b = new Button(c);
    b.setText(title);
    b.setAllCaps(false);
    cappedText(b, c, UiScale.BUTTON_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    b.setTypeface(medium());
    b.setStateListAnimator(null);
    b.setBackgroundTintList(null);
    b.setTextColor(textColor);
    GradientDrawable shape =
        roundedStroke(
            c,
            fill,
            strokePx > 0 ? color(c, R.color.op_primary) : 0x00000000,
            strokePx > 0 ? 2 : 0,
            UiSpec.INNER_RADIUS);
    b.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf((textColor & 0x00ffffff) | 0x33000000), shape, null));
    b.setMinHeight(dp(c, UiSpec.BUTTON_HEIGHT));
    b.setMinimumHeight(dp(c, UiSpec.BUTTON_HEIGHT));
    b.setMinWidth(dp(c, UiScale.BUTTON_MIN_WIDTH_DP));
    b.setPadding(
        dp(c, UiSpec.TWO), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.TWO), dp(c, UiSpec.GROUP_GAP));
    b.setOnClickListener(v -> action.run());
    LinearLayout.LayoutParams p;
    if (l.getOrientation() == LinearLayout.HORIZONTAL) {
      p = new LinearLayout.LayoutParams(0, -2, 1);
      p.setMargins(0, 0, dp(c, UiSpec.BUTTON_GAP), 0);
    } else {
      // v0.1.12: on a tablet (≥600dp) a stacked button in a card or dialog is a compact pill
      // (WRAP_CONTENT) instead of stretching across the whole 800dp+ card; phones keep the
      // full-width tap target.
      p = new LinearLayout.LayoutParams(UiScale.verticalButtonWidthSpec(wide(c)), -2);
      p.setMargins(0, 0, 0, dp(c, UiSpec.BUTTON_GAP));
    }
    l.addView(b, p);
    return b;
  }

  static ImageView icon(Context c, int res, int tint, int sizeDp) {
    ImageView i = new ImageView(c);
    i.setImageResource(res);
    i.setImageTintList(ColorStateList.valueOf(tint));
    i.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
    return i;
  }

  static ImageButton iconButton(Context c, int res, String description, Runnable action) {
    ImageButton b = new ImageButton(c);
    b.setImageResource(res);
    b.setImageTintList(ColorStateList.valueOf(color(c, R.color.op_text_secondary)));
    b.setBackground(
        new RippleDrawable(ColorStateList.valueOf(color(c, R.color.op_outline)), null, null));
    b.setContentDescription(description);
    b.setTooltipText(description);
    b.setOnClickListener(v -> action.run());
    b.setLayoutParams(new LinearLayout.LayoutParams(dp(c, UiSpec.TOUCH_MIN), dp(c, UiSpec.TOUCH_MIN)));
    return b;
  }

  /**
   * Labelled ON/OFF switch row (v1.2), used by the update popup toggle and every settings switch:
   * the label (up to 3 lines) takes the remaining width and the Switch stays on the right so it
   * stays reachable at 360 dp. Returns the Switch so callers/tests can inspect its state.
   */
  static Switch toggleRow(
      LinearLayout parent,
      String label,
      String caption,
      boolean checked,
      CompoundButton.OnCheckedChangeListener listener) {
    Context c = parent.getContext();
    LinearLayout row = new LinearLayout(c);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(c, UiScale.TOGGLE_ROW_MIN_DP));
    LinearLayout words = new LinearLayout(c);
    words.setOrientation(LinearLayout.VERTICAL);
    TextView name = new TextView(c);
    name.setText(label);
    name.setTextSize(BODY);
    name.setTypeface(medium());
    name.setTextColor(color(c, R.color.op_text));
    name.setSingleLine(false);
    name.setMaxLines(3);
    words.addView(name, new LinearLayout.LayoutParams(-1, -2));
    if (caption != null && !caption.isEmpty()) {
      TextView s = new TextView(c);
      s.setText(caption);
      s.setTextSize(CAPTION);
      s.setTextColor(color(c, R.color.op_text_secondary));
      s.setLineSpacing(0f, 1.15f);
      s.setPadding(0, dp(c, UiSpec.GROUP_GAP), 0, 0);
      words.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }
    LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1f);
    wp.setMargins(0, 0, dp(c, UiSpec.TWO), 0);
    row.addView(words, wp);
    Switch sw = new Switch(c);
    sw.setChecked(checked);
    sw.setText("");
    sw.setMinHeight(dp(c, UiSpec.TOUCH_MIN));
    sw.setMinimumHeight(dp(c, UiSpec.TOUCH_MIN));
    sw.setContentDescription(label);
    sw.setOnCheckedChangeListener(listener);
    row.addView(sw, new LinearLayout.LayoutParams(-2, -2));
    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
    rp.setMargins(0, dp(c, UiSpec.GROUP_GAP), 0, dp(c, UiSpec.GROUP_GAP));
    parent.addView(row, rp);
    return sw;
  }

  // ---- Status ----

  /** Colored, text-labeled state: green ON, red OFF, gray for unknown or not applicable. */
  static TextView pill(Context c, Boolean on, String label) {
    int fg =
        color(
            c,
            on == null
                ? R.color.op_text_secondary
                : on ? R.color.op_success : R.color.op_danger);
    int bg =
        color(
            c,
            on == null
                ? R.color.op_surface_high
                : on ? R.color.op_success_container : R.color.op_danger_container);
    TextView t = new TextView(c);
    t.setText(label);
    t.setTextSize(LABEL);
    t.setTypeface(medium());
    t.setLetterSpacing(0.04f);
    t.setTextColor(fg);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setBackground(rounded(c, bg, UiSpec.PILL_RADIUS));
    t.setPadding(
        dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP));
    GradientDrawable dot = new GradientDrawable();
    dot.setShape(GradientDrawable.OVAL);
    dot.setColor(fg);
    dot.setSize(dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP));
    t.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
    t.setCompoundDrawablePadding(dp(c, UiSpec.GROUP_GAP));
    return t;
  }

  /** "Label ........ [● value]" row. */
  static TextView statusRow(LinearLayout parent, String label, Boolean on, String value) {
    Context c = parent.getContext();
    LinearLayout row = new LinearLayout(c);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(c, UiScale.STATUS_ROW_MIN_DP));
    TextView name = new TextView(c);
    name.setText(label);
    name.setTextSize(BODY);
    name.setTextColor(color(c, R.color.op_text));
    LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
    np.setMargins(0, 0, dp(c, UiSpec.TWO), 0);
    row.addView(name, np);
    TextView state = pill(c, on, value);
    row.addView(state, new LinearLayout.LayoutParams(-2, -2));
    parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    return state;
  }

  /**
   * Tappable checklist row (v0.2): ripple feedback, a small spinner while that row is re-checking,
   * the state pill and a refresh cue so it reads as "tap to check again". 48 dp minimum touch
   * height; the left edge stays on the card's single start line.
   */
  static LinearLayout checkRow(
      LinearLayout parent, String label, Boolean on, String value, boolean checking, Runnable onClick) {
    Context c = parent.getContext();
    // v1.1.8: in a narrow window (multi-window / split-screen, 360–480 dp) a long pill such as
    // Thai "กำลังเชื่อมต่อใหม่" beside the label left the label only ~58 dp at 360 dp. Below
    // 600 dp the pill moves under the label instead, and the label gets the full row width.
    final boolean stacked =
        NarrowLayout.stackCheckPill(c.getResources().getConfiguration().screenWidthDp);
    LinearLayout row = new LinearLayout(c);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(c, UiSpec.TOUCH_MIN));
    row.setPadding(0, dp(c, UiSpec.GROUP_GAP), 0, dp(c, UiSpec.GROUP_GAP));
    row.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(color(c, R.color.op_outline)),
            null,
            rounded(c, 0xffffffff, UiSpec.INNER_RADIUS)));
    row.setClickable(true);
    row.setFocusable(true);
    row.setOnClickListener(v -> onClick.run());
    row.setContentDescription(Lang.f("a11y_check_row", label, value));
    TextView name = new TextView(c);
    name.setText(label);
    name.setTextSize(BODY);
    name.setTextColor(color(c, R.color.op_text));
    name.setEllipsize(TextUtils.TruncateAt.END);
    if (checking) name.setAlpha(0.6f);
    TextView statePill = pill(c, on, value);
    if (stacked) {
      LinearLayout words = new LinearLayout(c);
      words.setOrientation(LinearLayout.VERTICAL);
      name.setSingleLine(false);
      // v0.1.19: at large system font scales (1.3×–2.0×) the stacked STATUS label gets a third
      // line instead of being cut after two.
      name.setMaxLines(UiScale.isLargeFont(c.getResources().getConfiguration().fontScale) ? 3 : 2);
      words.addView(name, new LinearLayout.LayoutParams(-1, -2));
      LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
      pp.setMargins(0, dp(c, UiSpec.GROUP_GAP), 0, 0);
      words.addView(statePill, pp);
      LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1);
      wp.setMargins(0, 0, dp(c, UiSpec.GROUP_GAP), 0);
      row.addView(words, wp);
      if (checking) {
        ProgressBar pb = new ProgressBar(c, null, android.R.attr.progressBarStyleSmall);
        pb.setIndeterminateTintList(ColorStateList.valueOf(color(c, R.color.op_primary)));
        LinearLayout.LayoutParams ppb = new LinearLayout.LayoutParams(dp(c, UiSpec.ICON_HINT), dp(c, UiSpec.ICON_HINT));
        ppb.setMargins(0, 0, dp(c, UiSpec.GROUP_GAP), 0);
        row.addView(pb, ppb);
      } else {
        row.addView(refreshCue(c));
      }
    } else {
      name.setSingleLine(true);
      LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
      np.setMargins(0, 0, dp(c, UiSpec.GROUP_GAP), 0);
      row.addView(name, np);
      if (checking) {
        ProgressBar pb = new ProgressBar(c, null, android.R.attr.progressBarStyleSmall);
        pb.setIndeterminateTintList(ColorStateList.valueOf(color(c, R.color.op_primary)));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(c, UiSpec.ICON_HINT), dp(c, UiSpec.ICON_HINT));
        pp.setMargins(0, 0, dp(c, UiSpec.GROUP_GAP), 0);
        row.addView(pb, pp);
      }
      row.addView(statePill, new LinearLayout.LayoutParams(-2, -2));
      row.addView(refreshCue(c));
    }
    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
    rp.setMargins(0, 0, 0, 0);
    parent.addView(row, rp);
    return row;
  }

  /** Small muted refresh icon at the right of a checklist row (16 dp, 8 dp left margin). */
  private static ImageView refreshCue(Context c) {
    ImageView cue = icon(c, R.drawable.op_ic_refresh, color(c, R.color.op_text_muted), UiSpec.ICON_HINT);
    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(c, UiSpec.ICON_HINT), dp(c, UiSpec.ICON_HINT));
    cp.setMargins(dp(c, UiSpec.GROUP_GAP), 0, 0, 0);
    cue.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    cue.setLayoutParams(cp);
    return cue;
  }

  /**
   * One selectable launcher icon cell (v0.2.1): rounded, clipped preview, short label and a check
   * badge when selected. The whole cell is one 48 dp+ tap target with ripple feedback; the cell
   * corner uses the concentric 8 dp radius inside the 16 dp padded card.
   */
  static LinearLayout iconChoiceCell(
      LinearLayout row, int previewRes, String label, boolean selected, Runnable onClick) {
    Context c = row.getContext();
    LinearLayout cell = new LinearLayout(c);
    cell.setOrientation(LinearLayout.VERTICAL);
    cell.setGravity(Gravity.CENTER_HORIZONTAL);
    cell.setMinimumHeight(dp(c, UiScale.ICON_CELL_MIN_HEIGHT_DP));
    cell.setPadding(
        dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP));
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(c, UiSpec.INNER_RADIUS));
    if (selected) {
      bg.setColor(color(c, R.color.op_primary_container));
      bg.setStroke(dp(c, HAIRLINE_DP * 2), color(c, R.color.op_primary));
    } else {
      bg.setColor(color(c, R.color.op_choice_fill));
      bg.setStroke(Math.max(1, dp(c, HAIRLINE_DP)), color(c, R.color.op_choice_stroke));
    }
    cell.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(color(c, R.color.op_outline)),
            bg,
            rounded(c, 0xffffffff, UiSpec.INNER_RADIUS)));
    cell.setClickable(true);
    cell.setFocusable(true);
    cell.setSelected(selected);
    cell.setOnClickListener(v -> onClick.run());
    cell.setContentDescription(
        selected
            ? Lang.f("a11y_icon_selected", label)
            : Lang.f("a11y_icon_unselected", label));

    int px = dp(c, UiSpec.TOUCH_MIN);
    FrameLayout box = new FrameLayout(c);
    ImageView icon = new ImageView(c);
    icon.setImageResource(previewRes);
    icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
    icon.setBackground(rounded(c, 0xffffffff, UiSpec.INNER_RADIUS));
    icon.setClipToOutline(true);
    icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    box.addView(icon, new FrameLayout.LayoutParams(px, px));
    if (selected) {
      ImageView check = new ImageView(c);
      check.setImageResource(R.drawable.op_ic_check_circle);
      check.setImageTintList(ColorStateList.valueOf(color(c, R.color.op_primary)));
      check.setBackground(rounded(c, color(c, R.color.op_surface), UiSpec.PILL_RADIUS));
      check.setPadding(dp(c, HAIRLINE_DP), dp(c, HAIRLINE_DP), dp(c, HAIRLINE_DP), dp(c, HAIRLINE_DP));
      check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      box.addView(
          check,
          new FrameLayout.LayoutParams(dp(c, UiSpec.ICON_INLINE), dp(c, UiSpec.ICON_INLINE), Gravity.TOP | Gravity.END));
    }
    cell.addView(box, new LinearLayout.LayoutParams(px, px));

    TextView name = new TextView(c);
    name.setText(label);
    name.setTextSize(LABEL);
    name.setTypeface(medium());
    name.setSingleLine(false);
    name.setMaxLines(2);
    name.setEllipsize(TextUtils.TruncateAt.END);
    name.setGravity(Gravity.CENTER);
    name.setTextColor(color(c, selected ? R.color.op_primary : R.color.op_text_secondary));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, dp(c, UiSpec.GROUP_GAP), 0, 0);
    cell.addView(name, lp);

    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -2, 1f);
    rp.setMargins(0, 0, dp(c, UiSpec.BUTTON_GAP), 0);
    row.addView(cell, rp);
    return cell;
  }

  /**
   * One selectable language / theme cell: rounded ripple target with a check badge when active.
   * 48 dp minimum touch height; concentric 8 dp radius inside the 16 dp padded card.
   */
  static LinearLayout langChoiceCell(
      LinearLayout row, String label, boolean selected, Runnable onClick) {
    Context c = row.getContext();
    LinearLayout cell = new LinearLayout(c);
    cell.setOrientation(LinearLayout.HORIZONTAL);
    cell.setGravity(Gravity.CENTER);
    cell.setMinimumHeight(dp(c, UiScale.CHOICE_CELL_MIN_HEIGHT_DP));
    cell.setPadding(
        dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP));
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(c, UiSpec.INNER_RADIUS));
    if (selected) {
      bg.setColor(color(c, R.color.op_primary_container));
      bg.setStroke(dp(c, HAIRLINE_DP * 2), color(c, R.color.op_primary));
    } else {
      bg.setColor(color(c, R.color.op_choice_fill));
      bg.setStroke(Math.max(1, dp(c, HAIRLINE_DP)), color(c, R.color.op_choice_stroke));
    }
    cell.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(color(c, R.color.op_outline)),
            bg,
            rounded(c, 0xffffffff, UiSpec.INNER_RADIUS)));
    cell.setClickable(true);
    cell.setFocusable(true);
    cell.setSelected(selected);
    cell.setOnClickListener(v -> onClick.run());
    cell.setContentDescription(
        selected
            ? Lang.f("a11y_lang_selected", label)
            : Lang.f("a11y_lang_unselected", label));
    if (selected) {
      ImageView check = new ImageView(c);
      check.setImageResource(R.drawable.op_ic_check_circle);
      check.setImageTintList(ColorStateList.valueOf(color(c, R.color.op_primary)));
      check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      LinearLayout.LayoutParams cp =
          new LinearLayout.LayoutParams(dp(c, UiSpec.ICON_HINT), dp(c, UiSpec.ICON_HINT));
      cp.setMargins(0, 0, dp(c, UiSpec.GROUP_GAP), 0);
      cell.addView(check, cp);
    }
    TextView name = new TextView(c);
    name.setText(label);
    name.setTextSize(BODY);
    name.setTypeface(medium());
    name.setEllipsize(TextUtils.TruncateAt.END);
    name.setGravity(Gravity.CENTER);
    name.setTextColor(color(c, selected ? R.color.op_primary : R.color.op_text));
    cell.addView(name, new LinearLayout.LayoutParams(-2, -2));
    LinearLayout.LayoutParams lp;
    if (row.getOrientation() == LinearLayout.HORIZONTAL) {
      // v0.1.19: on large system fonts the horizontal cell wraps to two lines instead of
      // ellipsizing ("Englis…", "Русск…") — PadCTS v1.2.8 parity.
      if (UiScale.isLargeFont(c.getResources().getConfiguration().fontScale)) {
        name.setSingleLine(false);
        name.setMaxLines(2);
      } else {
        name.setSingleLine(true);
      }
      lp = new LinearLayout.LayoutParams(0, -2, 1f);
      lp.setMargins(0, 0, dp(c, UiSpec.BUTTON_GAP), 0);
    } else {
      name.setSingleLine(false);
      name.setMaxLines(2);
      lp = new LinearLayout.LayoutParams(-1, -2);
      lp.setMargins(0, 0, 0, dp(c, UiSpec.BUTTON_GAP));
    }
    row.addView(cell, lp);
    return cell;
  }

  // ---- Liquid Glass transparency sliders (v1.2.1) ----

  /** Round slider thumb diameter in dp (component geometry, not a spacing token). */
  static final int GLASS_THUMB_DP = 26;
  /** Rounded slider track thickness in dp. */
  static final int GLASS_TRACK_DP = 8;
  /** v0.1.39: thickness of the UPDATE card's horizontal progress bar (solid track + fill). */
  static final int UPDATE_BAR_DP = 8;

  /**
   * Styles a SeekBar as a crisp glass slider in both themes: a round accent-glass thumb with a
   * contrast ring, a thicker rounded track (8 dp) with an accent fill. 16 dp side padding so the
   * thumb is never clipped at 0 % / 100 %; 48 dp minimum touch height.
   */
  static void styleGlassSlider(Context c, SeekBar bar, int progress, int max) {
    bar.setProgressDrawable(new SliderTrack(c));
    bar.setThumb(sliderThumb(c));
    bar.setThumbOffset(dp(c, GLASS_THUMB_DP / 2));
    bar.setSplitTrack(false);
    bar.setMax(max);
    bar.setProgress(progress);
    bar.setBackground(null);
    bar.setPadding(dp(c, UiSpec.TWO), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.TWO), dp(c, UiSpec.GROUP_GAP));
    bar.setMinimumHeight(dp(c, UiSpec.TOUCH_MIN));
    bar.setMinimumWidth(dp(c, 120));
  }

  /** Round glass knob: accent fill, contrast ring, small gloss highlight (26 dp). */
  static Drawable sliderThumb(Context c) {
    int size = dp(c, GLASS_THUMB_DP);
    int dot = dp(c, Math.max(2, GLASS_THUMB_DP - UiSpec.TWO)); // 10 dp = 26 − 16
    int ring = Math.max(2, dp(c, HAIRLINE_DP) * 2);
    GradientDrawable body = new GradientDrawable();
    body.setShape(GradientDrawable.OVAL);
    body.setColor(color(c, R.color.op_primary));
    body.setStroke(ring, color(c, R.color.op_slider_thumb_ring));
    body.setSize(size, size);
    GradientDrawable gloss = new GradientDrawable();
    gloss.setShape(GradientDrawable.OVAL);
    gloss.setColor(0x80FFFFFF);
    gloss.setSize(dot, dot);
    LayerDrawable layers = new LayerDrawable(new Drawable[] {body, gloss});
    int lr = (size - dot) / 2;
    int top = Math.max(0, lr - ring);
    layers.setLayerInset(1, lr, top, lr, size - top - dot);
    return layers;
  }

  /**
   * Rounded 8 dp track: muted full track + accent progress, drawn from the SeekBar level.
   * v1.2.3: the track is painted at the 8 dp design thickness, vertically centred inside the
   * drawable bounds, with a fill stub of one thickness at low percents — see
   * {@link GlassSliderTrack}.
   */
  static final class SliderTrack extends Drawable {
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int height;
    private int level;

    SliderTrack(Context c) {
      height = Math.max(2, dp(c, GLASS_TRACK_DP));
      trackPaint.setColor(color(c, R.color.op_slider_track));
      fillPaint.setColor(color(c, R.color.op_primary));
    }

    @Override
    public int getIntrinsicHeight() {
      return height;
    }

    @Override
    public int getIntrinsicWidth() {
      return -1;
    }

    @Override
    protected boolean onLevelChange(int lv) {
      if (lv != level) {
        level = lv;
        invalidateSelf();
        return true;
      }
      return false;
    }

    @Override
    public void draw(Canvas canvas) {
      Rect b = getBounds();
      if (b.width() <= 0 || b.height() <= 0) return;
      float boundsH = b.height();
      float t = GlassSliderTrack.thickness(boundsH, height);
      float top = GlassSliderTrack.top(b.top, boundsH, height);
      float bottom = top + t;
      float r = GlassSliderTrack.radius(boundsH, height);
      canvas.drawRoundRect(b.left, top, b.right, bottom, r, r, trackPaint);
      float right = GlassSliderTrack.fillRight(b.left, b.right, level, boundsH, height);
      if (right > b.left) {
        canvas.drawRoundRect(b.left, top, right, bottom, r, r, fillPaint);
      }
    }

    @Override
    public void setAlpha(int alpha) {
      trackPaint.setAlpha(alpha);
      fillPaint.setAlpha(alpha);
      invalidateSelf();
    }

    @Override
    public int getAlpha() {
      return fillPaint.getAlpha();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
      trackPaint.setColorFilter(cf);
      fillPaint.setColorFilter(cf);
      invalidateSelf();
    }

    @Override
    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }
  }

  /**
   * v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 cross-patch): solid horizontal progress bar drawable
   * for the UPDATE card — a single-colour rounded track (op_slider_track) and a single-colour
   * rounded fill (op_primary), 0% gradient and no blur. The bar's level (0..10000 from
   * ProgressBar.setProgress(0..100)) decides the fill width; the indeterminate animation and the
   * GONE state are driven by {@link UpdateProgress#barState}. Never paints a gradient.
   */
  static final class SolidBar extends Drawable {
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int height;
    private int level;

    SolidBar(Context c) {
      height = Math.max(2, dp(c, UPDATE_BAR_DP));
      trackPaint.setColor(color(c, R.color.op_slider_track));
      fillPaint.setColor(color(c, R.color.op_primary));
      trackPaint.setStyle(Paint.Style.FILL);
      fillPaint.setStyle(Paint.Style.FILL);
    }

    @Override
    public int getIntrinsicHeight() {
      return height;
    }

    @Override
    public int getIntrinsicWidth() {
      return -1;
    }

    @Override
    protected boolean onLevelChange(int lv) {
      if (lv != level) {
        level = lv;
        invalidateSelf();
        return true;
      }
      return false;
    }

    @Override
    public void draw(Canvas canvas) {
      Rect b = getBounds();
      if (b.width() <= 0 || b.height() <= 0) return;
      float cy = (b.top + b.bottom) * 0.5f;
      float t = Math.min(height, b.height());
      float top = cy - t * 0.5f;
      float bottom = top + t;
      float r = t * 0.5f;
      canvas.drawRoundRect(b.left, top, b.right, bottom, r, r, trackPaint);
      int lv = Math.max(0, Math.min(10000, getLevel()));
      float right = b.left + (b.right - b.left) * lv / 10000f;
      if (right > b.left) {
        canvas.drawRoundRect(b.left, top, right, bottom, r, r, fillPaint);
      }
    }

    @Override
    public void setAlpha(int alpha) {
      trackPaint.setAlpha(alpha);
      fillPaint.setAlpha(alpha);
      invalidateSelf();
    }

    @Override
    public int getAlpha() {
      return fillPaint.getAlpha();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
      trackPaint.setColorFilter(cf);
      fillPaint.setColorFilter(cf);
      invalidateSelf();
    }

    @Override
    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }
  }

  /** Neutral capsule chip for facts (permissions, format, axes, size). */
  static TextView chip(Context c, String label, int fgRes, int bgRes) {
    TextView t = new TextView(c);
    t.setText(label);
    t.setTextSize(LABEL);
    t.setTypeface(medium());
    t.setTextColor(color(c, fgRes));
    t.setBackground(rounded(c, color(c, bgRes), UiSpec.PILL_RADIUS));
    t.setPadding(
        dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
    p.setMargins(0, 0, dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.GROUP_GAP));
    t.setLayoutParams(p);
    return t;
  }

  /**
   * v0.1.30 (PadCTS v1.3.9 cross-patch): selectable capsule filter chip — 48 dp touch target, 8 dp
   * gap, selected state filled with op_primary_container + 2 dp op_primary stroke, unselected the
   * choice fill/stroke. TalkBack reads a selected chip as "{label}, 선택됨" (a11y_chip_selected).
   */
  static TextView filterChip(Context c, String label, boolean selected, Runnable onClick) {
    TextView t = new TextView(c);
    t.setText(label);
    t.setTextSize(CAPTION);
    t.setTypeface(medium());
    t.setTextColor(color(c, selected ? R.color.op_primary : R.color.op_text));
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(c, 999));
    int stroke2 = Math.max(1, dp(c, UiSpec.BAR_PADDING) / 2);
    if (selected) {
      bg.setColor(color(c, R.color.op_primary_container));
      bg.setStroke(stroke2, color(c, R.color.op_primary));
    } else {
      bg.setColor(color(c, R.color.op_choice_fill));
      bg.setStroke(Math.max(1, dp(c, 1)), color(c, R.color.op_choice_stroke));
    }
    t.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(color(c, R.color.op_outline)),
            bg,
            rounded(c, 0xffffffff, 999)));
    t.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
    t.setMinHeight(dp(c, UiSpec.TOUCH_MIN));
    t.setMinimumHeight(dp(c, UiSpec.TOUCH_MIN));
    t.setMinWidth(dp(c, UiSpec.TOUCH_MIN));
    t.setGravity(Gravity.CENTER);
    t.setClickable(true);
    t.setFocusable(true);
    t.setSelected(selected);
    t.setContentDescription(
        selected ? Lang.f("a11y_chip_selected", label) : label);
    t.setOnClickListener(v -> onClick.run());
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
    p.setMargins(0, dp(c, UiSpec.GROUP_GAP) / 2, dp(c, 8), 0);
    t.setLayoutParams(p);
    return t;
  }

  /** v0.1.0: chip container that wraps its children onto new rows at the available width. */
  static ViewGroup chipFlow(Context c) {
    return new FlowLayout(c);
  }

  /** Minimal wrap layout for chips (rows of children broken at the available width). */
  private static final class FlowLayout extends ViewGroup {
    FlowLayout(Context c) {
      super(c);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
      int widthMode = MeasureSpec.getMode(widthMeasureSpec);
      int widthSize = MeasureSpec.getSize(widthMeasureSpec);
      int available =
          widthMode == MeasureSpec.UNSPECIFIED
              ? Integer.MAX_VALUE
              : Math.max(0, widthSize - getPaddingLeft() - getPaddingRight());
      int x = 0;
      int y = 0;
      int rowHeight = 0;
      int maxRow = 0;
      for (int i = 0; i < getChildCount(); i++) {
        View child = getChildAt(i);
        if (child.getVisibility() == GONE) continue;
        measureChildWithMargins(child, widthMeasureSpec, 0, heightMeasureSpec, 0);
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) child.getLayoutParams();
        int cw = child.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
        int ch = child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
        if (x > 0 && x + cw > available) {
          maxRow = Math.max(maxRow, x);
          x = 0;
          y += rowHeight;
          rowHeight = 0;
        }
        x += cw;
        rowHeight = Math.max(rowHeight, ch);
      }
      maxRow = Math.max(maxRow, x);
      int height = getPaddingTop() + y + rowHeight + getPaddingBottom();
      int measuredWidth =
          widthMode == MeasureSpec.UNSPECIFIED
              ? maxRow + getPaddingLeft() + getPaddingRight()
              : widthSize;
      setMeasuredDimension(measuredWidth, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
      int available = Math.max(0, r - l - getPaddingLeft() - getPaddingRight());
      // v0.1.30 audit (PadCTS v1.3.9 parity): mirror the chip flow in RTL so Arabic/Hebrew style
      // layout directions do not draw chips from the wrong edge.
      boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
      int x = 0;
      int y = getPaddingTop();
      int rowHeight = 0;
      for (int i = 0; i < getChildCount(); i++) {
        View child = getChildAt(i);
        if (child.getVisibility() == GONE) continue;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) child.getLayoutParams();
        int cw = child.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
        int ch = child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
        if (x > 0 && x + cw > available) {
          x = 0;
          y += rowHeight;
          rowHeight = 0;
        }
        int left = rtl ? r - getPaddingRight() - x - lp.rightMargin - child.getMeasuredWidth()
            : getPaddingLeft() + x + lp.leftMargin;
        int top = y + lp.topMargin;
        child.layout(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
        x += cw;
        rowHeight = Math.max(rowHeight, ch);
      }
    }
  }

  // ---- Explanations ----

  /** Highlighted note with an icon: information, caution or a problem that needs attention. */
  static LinearLayout callout(LinearLayout parent, Tone tone, String title, String text) {
    Context c = parent.getContext();
    int fg, bg, glyph;
    switch (tone) {
      case WARNING:
        fg = R.color.op_warning;
        bg = R.color.op_warning_container;
        glyph = R.drawable.op_ic_warning;
        break;
      case DANGER:
        fg = R.color.op_danger;
        bg = R.color.op_danger_container;
        glyph = R.drawable.op_ic_warning;
        break;
      case SUCCESS:
        fg = R.color.op_success;
        bg = R.color.op_success_container;
        glyph = R.drawable.op_ic_check_circle;
        break;
      default:
        fg = R.color.op_primary;
        bg = R.color.op_primary_container;
        glyph = R.drawable.op_ic_info;
    }
    LinearLayout box = new LinearLayout(c);
    // Concentric 8 dp radius inside the 24 dp / 16 dp padded card.
    box.setBackground(rounded(c, color(c, bg), UiSpec.INNER_RADIUS));
    box.setPadding(
        dp(c, UiSpec.TWO), dp(c, UiSpec.TWO), dp(c, UiSpec.TWO), dp(c, UiSpec.TWO));
    ImageView i = icon(c, glyph, color(c, fg), UiSpec.ICON_INLINE);
    ((LinearLayout.LayoutParams) i.getLayoutParams()).setMargins(0, 0, dp(c, UiSpec.GROUP_GAP), 0);
    box.addView(i);
    LinearLayout words = new LinearLayout(c);
    words.setOrientation(LinearLayout.VERTICAL);
    if (title != null) {
      TextView t = styled(words, title, BODY, fg, true);
      t.setPadding(0, 0, 0, dp(c, UiSpec.GROUP_GAP));
    }
    styled(words, text, CAPTION + 1, R.color.op_text, false);
    box.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, dp(c, UiSpec.GROUP_GAP), 0, dp(c, UiSpec.GROUP_GAP));
    parent.addView(box, p);
    return box;
  }

  /**
   * The body text view inside a box returned by {@link #callout} (the second line under its
   * title), so a screen can refresh just that text in place. Null when the box does not have
   * that shape.
   */
  static TextView calloutBody(LinearLayout box) {
    if (box == null || box.getChildCount() < 2) return null;
    View words = box.getChildAt(1);
    if (!(words instanceof ViewGroup) || ((ViewGroup) words).getChildCount() < 2) return null;
    View body = ((ViewGroup) words).getChildAt(1);
    return body instanceof TextView ? (TextView) body : null;
  }

  /** Callout with a tonal action button under its text (e.g. "알림 설정 열기"). */
  static LinearLayout calloutAction(
      LinearLayout parent,
      Tone tone,
      String title,
      String text,
      String actionLabel,
      Runnable action) {
    LinearLayout box = callout(parent, tone, title, text);
    if (actionLabel != null && action != null && box.getChildCount() > 1) {
      LinearLayout words = (LinearLayout) box.getChildAt(1);
      Button b = button(words, actionLabel, action);
      b.setMinHeight(dp(parent.getContext(), UiSpec.BUTTON_HEIGHT));
      b.setMinimumHeight(dp(parent.getContext(), UiSpec.BUTTON_HEIGHT));
    }
    return box;
  }

  /** v0.1.30: guarded getAll() snapshot — a damaged prefs file that makes getAll() throw falls back to an empty snapshot. */
  static java.util.Map<String, ?> prefSnapshot(android.content.SharedPreferences prefs) {
    if (prefs == null) return java.util.Collections.emptyMap();
    try {
      return prefs.getAll();
    } catch (RuntimeException e) {
      return java.util.Collections.emptyMap();
    }
  }

  /** Collapsible section; its open/closed state is remembered under the given key. */
  static LinearLayout disclosure(
      LinearLayout parent, String title, String key, boolean openByDefault) {
    Context c = parent.getContext();
    android.content.SharedPreferences prefs =
        c.getSharedPreferences("ui", Context.MODE_PRIVATE);
    String pref = "open." + key;
    // v0.1.31 (user UI fix): the WHOLE header row — the title, the chevron and the space around
    // and below the chevron — is one 48 dp touch target. MinHeightRow guarantees the measured
    // height never shrinks to the title's line height (which left the lower half of the chevron
    // outside the row, so only tapping the text expanded the section).
    LinearLayout row = new MinHeightRow(c, UiSpec.TOUCH_MIN);
    row.setPadding(dp(c, UiSpec.ONE), 0, dp(c, UiSpec.ONE), 0);
    row.setClickable(true);
    row.setFocusable(true);
    row.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(color(c, R.color.op_outline)),
            null,
            rounded(c, 0xffffffff, UiSpec.INNER_RADIUS)));
    TextView label = new TextView(c);
    label.setText(title);
    label.setTextSize(BODY);
    label.setTypeface(medium());
    label.setTextColor(color(c, R.color.op_primary));
    label.setClickable(false);
    label.setFocusable(false);
    row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
    ImageView chevron = icon(c, R.drawable.op_ic_expand_more, color(c, R.color.op_primary), UiSpec.ICON_BUTTON);
    // v0.1.31: the chevron is decoration only — never clickable or focusable, so a tap on the
    // arrow (or the space below it inside the row) falls through to the row's single listener.
    chevron.setClickable(false);
    chevron.setFocusable(false);
    chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    row.addView(chevron);
    LinearLayout content = new LinearLayout(c);
    content.setOrientation(LinearLayout.VERTICAL);
    // v0.1.2/v0.1.30: read through getAll() + AccordionPrefs.bool so a wrong-typed stored value
    // falls back to the default instead of throwing ClassCastException while building the page.
    boolean open =
        AccordionPrefs.bool(prefSnapshot(prefs), pref, openByDefault);
    content.setVisibility(open ? View.VISIBLE : View.GONE);
    chevron.setRotation(open ? 180 : 0);
    row.setContentDescription(
        open ? Lang.f("a11y_expanded", title) : Lang.f("a11y_collapsed", title));
    row.setOnClickListener(
        v -> {
          boolean show = content.getVisibility() != View.VISIBLE;
          content.setVisibility(show ? View.VISIBLE : View.GONE);
          chevron.animate().rotation(show ? 180 : 0).setDuration(150).start();
          row.setContentDescription(
              show ? Lang.f("a11y_expanded", title) : Lang.f("a11y_collapsed", title));
          // v0.1.30: only the known section keys are persisted, inside a RuntimeException guard so
          // a broken prefs store cannot crash the tap.
          if (AccordionPrefs.isKnownPref(pref)) {
            try {
              prefs.edit().putBoolean(pref, show).apply();
            } catch (RuntimeException ignored) {
            }
          }
        });
    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
    rp.setMargins(0, dp(c, UiSpec.GROUP_GAP), 0, 0);
    parent.addView(row, rp);
    parent.addView(content, new LinearLayout.LayoutParams(-1, -2));
    return content;
  }

  /**
   * v0.1.31 (user UI fix): a horizontal header row whose measured height is never below a
   * minimum (48 dp touch) — the chevron and the space around / below it stay inside the row's
   * touch bounds, so tapping the arrow toggles the section exactly like tapping the title.
   * A plain wrap_content LinearLayout could measure shorter than its minimum-height hint when
   * the parent does not apply it, which left only the text area tappable.
   */
  static final class MinHeightRow extends LinearLayout {
    private final int minPx;

    MinHeightRow(Context c, int minDp) {
      super(c);
      this.minPx = dp(c, minDp);
      setOrientation(LinearLayout.HORIZONTAL);
      setGravity(Gravity.CENTER_VERTICAL);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
      super.onMeasure(widthSpec, heightSpec);
      int h = getMeasuredHeight();
      if (h < minPx) setMeasuredDimension(getMeasuredWidth(), minPx);
    }
  }

  /**
   * v0.1.11: horizontal action row capped at a maximum width (416dp) so its weighted buttons
   * stay compact pills on a tablet instead of stretching across the full card.
   */
  private static final class CappedRow extends LinearLayout {
    private final int max;

    CappedRow(Context c, int max) {
      super(c);
      this.max = max;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
      int mode = MeasureSpec.getMode(widthSpec);
      int size = MeasureSpec.getSize(widthSpec);
      if (mode != MeasureSpec.UNSPECIFIED && size > max) {
        widthSpec = MeasureSpec.makeMeasureSpec(max, MeasureSpec.EXACTLY);
      }
      super.onMeasure(widthSpec, heightSpec);
    }
  }

  /** LinearLayout capped at a maximum width, centered by its parent. */
  private static final class Clamped extends LinearLayout {
    private final int max;

    Clamped(Context c, int max) {
      super(c);
      this.max = max;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
      int size = MeasureSpec.getSize(widthSpec);
      if (size > max) widthSpec = MeasureSpec.makeMeasureSpec(max, MeasureSpec.EXACTLY);
      super.onMeasure(widthSpec, heightSpec);
    }
  }
}
