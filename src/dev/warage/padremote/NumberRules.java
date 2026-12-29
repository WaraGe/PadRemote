// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — v0.1.19 unified numeric-field rules (pure Java, no Android imports).
package dev.warage.padremote;

/**
 * Rules shared by every numeric input / picker in the app (port, cursor &amp; scroll sensitivity,
 * volume, glass transparency):
 *
 * <ul>
 *   <li><b>Tap to pick</b> — the number opens a wheel picker dialog ({@code NumberPicker}) with a
 *       direct-entry field.</li>
 *   <li><b>One-step adjust</b> — the wheel or the −/+ buttons move the value by 1.</li>
 *   <li><b>Direct keypad edit</b> — the number itself is an editable numeric field (never
 *       {@code FOCUS_BLOCK_DESCENDANTS}).</li>
 *   <li><b>Explicit range error</b> — a typed value outside the allowed range is never silently
 *       clamped: {@link #parse(String, int, int)} returns an invalid result with an error code
 *       and {@link #errorMessage(Result, int, int)} builds the localized message
 *       ("잘못된 값입니다 (허용 범위: 1~65535)") that the UI shows inline and that blocks confirm /
 *       connect / apply until the value is valid again.</li>
 * </ul>
 */
public final class NumberRules {
  private NumberRules() {}

  /** PC server port range (1–65535). */
  public static final int PORT_MIN = 1;
  public static final int PORT_MAX = 65535;
  /** Cursor / scroll sensitivity range (20–300 %), same as {@link TrackpadMath}. */
  public static final int SENS_MIN = TrackpadMath.SENS_MIN;
  public static final int SENS_MAX = TrackpadMath.SENS_MAX;
  /** Volume and glass transparency range (0–100 %). */
  public static final int PERCENT_MIN = 0;
  public static final int PERCENT_MAX = 100;

  /** Error codes carried by {@link Result#error}. */
  public static final String ERR_EMPTY = "empty";
  public static final String ERR_NOT_NUMBER = "not_number";
  public static final String ERR_RANGE = "range";

  /** Result of parsing typed text. {@code valid} false → {@code error} names the reason. */
  public static final class Result {
    public final boolean valid;
    public final int value;
    public final String error;

    private Result(boolean valid, int value, String error) {
      this.valid = valid;
      this.value = value;
      this.error = error;
    }

    public boolean isValid() {
      return valid;
    }
  }

  private static final Result BAD_EMPTY = new Result(false, 0, ERR_EMPTY);
  private static final Result BAD_NUMBER = new Result(false, 0, ERR_NOT_NUMBER);
  private static final Result BAD_RANGE = new Result(false, 0, ERR_RANGE);

  /**
   * Parses typed text strictly: ASCII digits only (surrounding whitespace trimmed). Full-width /
   * Arabic-Indic digits, signs, decimals and anything else are {@link #ERR_NOT_NUMBER}; a number
   * outside {@code [min, max]} — or wider than 9 digits — is {@link #ERR_RANGE}; never clamped.
   * v0.1.21: a signed zero such as "-0" / "-000" is a sign, not a whole number, so it stays
   * {@link #ERR_NOT_NUMBER} and can never be applied as 0.
   */
  public static Result parse(String raw, int min, int max) {
    if (raw == null) return BAD_EMPTY;
    String s = raw.trim();
    if (s.isEmpty()) return BAD_EMPTY;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c < '0' || c > '9') return BAD_NUMBER;
    }
    if (s.length() > 9) return BAD_RANGE;
    int v;
    try {
      v = Integer.parseInt(s);
    } catch (NumberFormatException e) {
      return BAD_RANGE;
    }
    if (v < min || v > max) return BAD_RANGE;
    return new Result(true, v, null);
  }

  /**
   * −/+ button step: moves {@code current} by {@code delta} (±1) and stops at the range bounds
   * (stepping at a bound keeps the bound; the typed range error is handled by {@link #parse}).
   */
  public static int step(int current, int delta, int min, int max) {
    long v = (long) current + (long) delta;
    if (v < min) v = min;
    if (v > max) v = max;
    return (int) v;
  }

  /** Localized range text: "1~65535". */
  public static String rangeText(int min, int max) {
    return min + "~" + max;
  }

  /**
   * Localized message for an invalid result ("잘못된 값입니다 (허용 범위: 1~65535)"), or "" when the
   * result is valid. Six languages through {@link Lang}.
   */
  public static String errorMessage(Result r, int min, int max) {
    if (r == null || r.valid) return "";
    String range = rangeText(min, max);
    if (ERR_EMPTY.equals(r.error)) return Lang.f("num_err_empty", range);
    if (ERR_NOT_NUMBER.equals(r.error)) return Lang.f("num_err_digits", range);
    return Lang.f("num_err_range", range);
  }

  /** Convenience: parse then return the error message ("" when valid). */
  public static String errorFor(String raw, int min, int max) {
    return errorMessage(parse(raw, min, max), min, max);
  }

  /** v0.1.21: longest draft text kept per field (sign + digits + spaces). */
  public static final int MAX_DRAFT_CHARS = 12;

  /**
   * v0.1.21 (PadGuard v0.2.7 cross-patch): keeps only what an integer entry can carry — ASCII
   * digits, a minus sign and spaces — collects first and trims before the length cap, so leading
   * spaces can never push the digits past {@value #MAX_DRAFT_CHARS} (a padded "        42" is
   * still "42"). Any other character (letters, ANSI escapes, bidi controls) is dropped.
   */
  public static String draftText(String raw) {
    if (raw == null) return "";
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < raw.length() && b.length() < MAX_DRAFT_CHARS * 2; i++) {
      char c = raw.charAt(i);
      if ((c >= '0' && c <= '9') || c == '-' || c == ' ') b.append(c);
    }
    String t = b.toString().trim();
    return t.length() > MAX_DRAFT_CHARS ? t.substring(0, MAX_DRAFT_CHARS) : t;
  }

  /**
   * v0.1.20 (PadCTS v1.3.0 draft parity): typed text of a numeric field that is not applied yet
   * (blank mid-edit or rejected out of range). Carrying this draft across onPause, a recreation
   * and a language switch restores the text and its inline range error instead of the last saved
   * value; it can never be applied while invalid because only {@link Result#valid} values reach
   * the field's callback. A valid value drops the draft. v0.1.21: the text is cleaned and capped
   * by {@link #draftText(String)} (trimmed before the length cap).
   */
  public static final class Draft {
    public final String text;
    public final Result result;

    private Draft(String text, Result result) {
      this.text = text;
      this.result = result;
    }

    public static Draft of(String raw, int min, int max) {
      String t = draftText(raw);
      return new Draft(t, parse(t, min, max));
    }

    /** True when the draft is a valid value (the caller applies it and drops the draft). */
    public boolean valid() {
      return result.valid;
    }

    /** True when the field is mid-edit with invalid text (shows its inline range error). */
    public boolean pending() {
      return !result.valid;
    }

    public int value() {
      return result.value;
    }

    public String errorMessage(int min, int max) {
      return NumberRules.errorMessage(result, min, max);
    }
  }
}
