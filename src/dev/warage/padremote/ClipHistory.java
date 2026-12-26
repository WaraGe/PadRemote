// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java recent clipboard/link history (stored as one preference string).
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Recent texts/links sent to the PC (newest first, at most {@link #MAX} entries, duplicates moved
 * to the front). Stored in one SharedPreferences string: entries are separated by U+001F and
 * newlines inside an entry become {@code \n} escapes, so multi-line text is kept on one line.
 */
public final class ClipHistory {
  public static final int MAX = 12;
  public static final int MAX_ENTRY = 400;
  private static final char SEP = '\u001F';

  private ClipHistory() {}

  public static List<String> decode(String stored) {
    List<String> out = new ArrayList<>();
    if (stored == null || stored.isEmpty()) return out;
    String[] parts = stored.split(String.valueOf(SEP), -1);
    for (String p : parts) {
      String e = unescape(p);
      if (!e.isEmpty() && out.size() < MAX) out.add(e);
    }
    return out;
  }

  public static String encode(List<String> items) {
    if (items == null || items.isEmpty()) return "";
    StringBuilder b = new StringBuilder();
    int n = Math.min(items.size(), MAX);
    for (int i = 0; i < n; i++) {
      String e = clean(items.get(i));
      if (e.isEmpty()) continue;
      if (b.length() > 0) b.append(SEP);
      b.append(escape(e));
    }
    return b.toString();
  }

  /** Returns a new list with {@code text} at the front (de-duplicated, capped). */
  public static List<String> add(List<String> current, String text) {
    String e = clean(text);
    List<String> out = new ArrayList<>();
    if (!e.isEmpty()) out.add(e);
    if (current != null) {
      for (String c : current) {
        if (c == null) continue;
        String s = clean(c);
        if (s.isEmpty() || out.contains(s)) continue;
        out.add(s);
        if (out.size() >= MAX) break;
      }
    }
    return out;
  }

  public static List<String> add(String stored, String text) {
    return add(decode(stored), text);
  }

  public static List<String> empty() {
    return Collections.emptyList();
  }

  static String clean(String s) {
    if (s == null) return "";
    String t = s.trim();
    if (t.length() > MAX_ENTRY) t = TextLimits.cut(t, MAX_ENTRY);
    return t;
  }

  private static String escape(String s) {
    return s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "");
  }

  private static String unescape(String s) {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\' && i + 1 < s.length()) {
        char n = s.charAt(i + 1);
        if (n == 'n') {
          b.append('\n');
          i++;
          continue;
        }
        if (n == '\\') {
          b.append('\\');
          i++;
          continue;
        }
      }
      b.append(c);
    }
    return clean(b.toString());
  }
}
