// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java masking helpers for pairing tokens (v0.1.10).
package dev.warage.padremote;

/**
 * Masks pairing tokens / secrets before they are rendered in a summary, a preview or a
 * diagnostic block.
 *
 * <p>Rule (v0.1.10): a token of 8+ characters keeps its first two and last two characters
 * around four bullets ({@code ab••••yz}); a 4–7 character token keeps its first character
 * ({@code a••••}); anything shorter is replaced by bullets only ({@code ••••}). An empty token
 * stays empty so callers can tell "no token" from a masked one. {@link #preview(String,
 * boolean)} is the only way to get the raw value back, and only when the user explicitly
 * revealed the field.
 *
 * <p>No Android imports: the desktop JVM tests drive the exact helper.
 */
public final class SecretMask {
  /** Placeholder shown in place of hidden token characters. */
  public static final String BULLETS = "••••";

  private SecretMask() {}

  /** Masked preview of {@code token}: {@code ab••••yz} / {@code a••••} / {@code ••••}; empty for none. */
  public static String maskToken(String token) {
    if (token == null) return "";
    String t = token.trim();
    int n = t.length();
    if (n == 0) return "";
    if (n >= 8) return t.substring(0, 2) + BULLETS + t.substring(n - 2);
    if (n >= 4) return t.substring(0, 1) + BULLETS;
    return BULLETS;
  }

  /** Always-masked preview for summaries and pairing previews (never reveals characters beyond the rule). */
  public static String maskedPreview(String token) {
    return maskToken(token);
  }

  /**
   * Preview shown in a summary / pairing preview: masked unless the user explicitly revealed
   * the token. An empty token stays empty (nothing to reveal).
   */
  public static String preview(String token, boolean revealed) {
    if (token == null) return "";
    String t = token.trim();
    if (t.isEmpty()) return "";
    return revealed ? t : maskToken(t);
  }

  /** True when the token would render as a masked value (i.e. it is non-empty and hidden). */
  public static boolean hidesAnything(String token, boolean revealed) {
    if (token == null || token.trim().isEmpty()) return false;
    return !revealed && !maskToken(token).equals(token.trim());
  }
}
