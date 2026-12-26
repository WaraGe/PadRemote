// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — surrogate-safe truncation for user-visible text (v0.1.5, pure Java).
package dev.warage.padremote;

/**
 * v0.1.5: cuts text to a length limit without splitting a UTF-16 surrogate pair.
 *
 * <p>An emoji (or any non-BMP character) is stored as two Java {@code char}s: a high surrogate
 * followed by a low surrogate. {@code substring(0, n)} and a {@code StringBuilder} loop that
 * stop {@code n} chars in can land between the two halves: the result ends in a lone high
 * surrogate. In the UI that shows as a broken replacement glyph, in copied diagnostics it is a
 * corrupt character, and JSON/UTF-8 encoders replace or reject it. Every user-text cut (labels,
 * clipboard history, typed/clipboard text, diagnostics fields, release notes) goes through
 * {@link #cut(String, int)} so the cut moves back one char instead.
 */
public final class TextLimits {
  private TextLimits() {}

  /** True when {@code s} has a high surrogate at {@code i} paired with a low surrogate at i+1. */
  public static boolean pairAt(String s, int i) {
    if (s == null || i < 0 || i + 1 >= s.length()) return false;
    return Character.isHighSurrogate(s.charAt(i)) && Character.isLowSurrogate(s.charAt(i + 1));
  }

  /**
   * Returns the longest prefix of {@code s} that is at most {@code maxChars} Java chars long and
   * never ends in the middle of a surrogate pair. Returns "" for null or a non-positive limit.
   */
  public static String cut(String s, int maxChars) {
    if (s == null || maxChars <= 0) return "";
    if (s.length() <= maxChars) return s;
    int end = maxChars;
    // If the last kept char is a high surrogate whose partner is the first dropped char, drop the
    // high surrogate too so the pair is never split.
    if (Character.isHighSurrogate(s.charAt(end - 1))
        && Character.isLowSurrogate(s.charAt(end))) {
      end--;
    }
    return s.substring(0, end);
  }

  /** v0.1.7: C0 (0x00–0x1F), DEL (0x7F), C1 (U+0080–U+009F — U+0085 NEL, U+009B CSI…) and the
   * Unicode line/paragraph separators (U+2028/U+2029): characters a label must never carry.
   * {@code Character.isISOControl} covers C0, DEL and C1 alike. */
  public static boolean isControlChar(char c) {
    return c < 0x20 || c == 0x7F || (c >= 0x80 && c <= 0x9F) || c == '\u2028' || c == '\u2029';
  }

  /** v0.1.7: drops control characters (C0/DEL/C1/U+2028/U+2029) from a label — used when a
   * stored or imported label is turned into text for display / export. Surrogate pairs stay. */
  public static String stripControls(String s) {
    if (s == null) return "";
    StringBuilder b = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (!isControlChar(c)) b.append(c);
    }
    return b.toString();
  }

  /** True when {@link #cut(String, int)} would drop anything from {@code s}. */
  public static boolean exceeds(String s, int maxChars) {
    return s != null && s.length() > maxChars;
  }
}
