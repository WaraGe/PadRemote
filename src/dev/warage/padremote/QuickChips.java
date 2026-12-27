// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java quick chips: saved URL chips and shortcut chips (v0.0.4).
package dev.warage.padremote;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * User-defined quick chips (Unified Remote custom actions benchmark).
 *
 * <p>Two kinds share one tiny store: a <b>URL chip</b> (label + http/https URL, normalized by
 * {@link RemoteLink#normalizeOpenUrl(String)}) opens that page in the PC browser through
 * {@code /api/openurl}, and a <b>shortcut chip</b> (label + one whitelisted
 * {@link RemoteProtocol#KEY_ACTIONS} action) sends that key through {@code /api/key}. Both
 * pass the same validation the rest of the app uses, so a chip can never smuggle a non-http
 * scheme or an unknown key action to the PC; the server re-validates every request anyway.
 *
 * <p>Storage: one SharedPreferences string, chips separated by U+001F, each {@code kind \t
 * label \t value} with backslash escapes; {@link #decode(String)} re-validates every chip.
 * v0.0.5: the U+001F separator is escaped inside fields (a label could otherwise split one
 * record into two and corrupt every chip after it), {@link #MAX} applies per kind (8 URL chips
 * and 8 shortcut chips = 16 total, matching the PWA), and an oversized stored string is
 * ignored instead of being parsed.
 */
public final class QuickChips {
  /** Maximum chips kept per kind (URL chips and shortcut chips each get this cap). */
  public static final int MAX = 8;
  /** Maximum characters kept for a chip label. */
  public static final int MAX_LABEL = 24;
  /** Stored strings longer than this are treated as corrupt and ignored. */
  public static final int MAX_STORED = 65536;
  private static final char SEP = '\u001F';

  private QuickChips() {}

  /** One chip. {@code url} true → {@code value} is a normalized URL; false → a key action. */
  public static final class Chip {
    public final String label;
    public final String value;
    public final boolean url;

    private Chip(String label, String value, boolean url) {
      this.label = label;
      this.value = value;
      this.url = url;
    }

    /** Label shown on the chip: the label, or the host / action when it is empty. */
    public String displayLabel() {
      if (!label.isEmpty()) return label;
      return url ? hostOf(value) : value;
    }

    public boolean sameValue(Chip other) {
      return other != null && url == other.url && value.equals(other.value);
    }
  }

  /** Valid URL chip, or null (non-http(s) schemes, user-info, control chars… are refused). */
  public static Chip urlChip(String label, String rawUrl) {
    String url = RemoteLink.normalizeOpenUrl(rawUrl);
    if (url == null) return null;
    String l = cleanLabel(label);
    return new Chip(l.isEmpty() ? hostOf(url) : l, url, true);
  }

  /** Valid shortcut chip, or null (the action must be in {@link RemoteProtocol#KEY_ACTIONS}). */
  public static Chip keyChip(String label, String action) {
    if (action == null || !RemoteProtocol.KEY_ACTIONS.contains(action)) return null;
    String l = cleanLabel(label);
    return new Chip(l.isEmpty() ? action : l, action, false);
  }

  /** Adds a chip (an existing chip with the same value is replaced), max {@link #MAX} per kind. */
  public static List<Chip> add(List<Chip> current, Chip chip) {
    List<Chip> out = new ArrayList<>();
    int sameKind = 0;
    if (current != null) {
      for (Chip c : current) {
        if (c == null) continue;
        if (chip != null && c.sameValue(chip)) continue;
        out.add(c);
        if (chip != null && c.url == chip.url) sameKind++;
      }
    }
    if (chip != null && sameKind < MAX) out.add(chip);
    return out;
  }

  /** Removes the chip with the same value; null leaves the list unchanged. */
  public static List<Chip> remove(List<Chip> current, Chip chip) {
    List<Chip> out = new ArrayList<>();
    if (current == null) return out;
    for (Chip c : current) {
      if (c != null && (chip == null || !c.sameValue(chip))) out.add(c);
    }
    return out;
  }

  public static boolean contains(List<Chip> list, Chip chip) {
    if (list == null || chip == null) return false;
    for (Chip c : list) {
      if (c != null && c.sameValue(chip)) return true;
    }
    return false;
  }

  /** Only the URL chips, in order. */
  public static List<Chip> urls(List<Chip> list) {
    List<Chip> out = new ArrayList<>();
    if (list != null) {
      for (Chip c : list) {
        if (c != null && c.url) out.add(c);
      }
    }
    return out;
  }

  /** Only the shortcut chips, in order. */
  public static List<Chip> keys(List<Chip> list) {
    List<Chip> out = new ArrayList<>();
    if (list != null) {
      for (Chip c : list) {
        if (c != null && !c.url) out.add(c);
      }
    }
    return out;
  }

  /**
   * v0.1.15: drops every pinned shortcut chip and keeps the URL chips in order (the "전체 초기화"
   * action of the pinned shortcut chip section; fast URL chips stay untouched).
   */
  public static List<Chip> clearKeys(List<Chip> list) {
    return urls(list);
  }

  /**
   * v0.1.15: the pinned shortcut chip labels in order, joined by {@code sep} ("Enter → Esc →
   * Ctrl+C") — the one-glance order line above the chips. Null / empty list gives "".
   */
  public static String keyOrder(List<Chip> list, String separator) {
    String sep = separator == null ? "" : separator;
    StringBuilder b = new StringBuilder();
    for (Chip c : keys(list)) {
      if (b.length() > 0) b.append(sep);
      b.append(c.displayLabel());
    }
    return b.toString();
  }

  public static String encode(List<Chip> list) {
    if (list == null || list.isEmpty()) return "";
    StringBuilder b = new StringBuilder();
    int urls = 0;
    int keys = 0;
    for (Chip raw : list) {
      if (raw == null) continue;
      if (raw.url ? urls >= MAX : keys >= MAX) continue;
      Chip c = revalidate(raw);
      if (c == null) continue;
      if (b.length() > 0) b.append(SEP);
      b.append(c.url ? 'u' : 'k')
          .append('\t').append(escape(c.label))
          .append('\t').append(escape(c.value));
      if (c.url) urls++;
      else keys++;
    }
    return b.toString();
  }

  public static List<Chip> decode(String stored) {
    List<Chip> out = new ArrayList<>();
    if (stored == null || stored.isEmpty() || stored.length() > MAX_STORED) return out;
    int urls = 0;
    int keys = 0;
    for (String part : stored.split(String.valueOf(SEP), -1)) {
      if (urls >= MAX && keys >= MAX) break;
      String[] f = part.split("\t", -1);
      if (f.length != 3) continue;
      Chip c = null;
      if ("u".equals(f[0])) {
        if (urls >= MAX) continue;
        c = urlChip(unescape(f[1]), unescape(f[2]));
        if (c != null) urls++;
      } else if ("k".equals(f[0])) {
        if (keys >= MAX) continue;
        c = keyChip(unescape(f[1]), unescape(f[2]));
        if (c != null) keys++;
      }
      if (c != null) out.add(c);
    }
    return out;
  }

  private static Chip revalidate(Chip c) {
    return c.url ? urlChip(c.label, c.value) : keyChip(c.label, c.value);
  }

  static String cleanLabel(String label) {
    if (label == null) return "";
    String s = label.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').replace(SEP, ' ').trim();
    // Drop any other control (e.g. from a pasted label); keeps the stored format unambiguous.
    // v0.1.7: C1 (U+0080–U+009F), DEL and U+2028/U+2029 are replaced too, not only C0.
    StringBuilder b = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      b.append(TextLimits.isControlChar(c) ? ' ' : c);
    }
    s = b.toString().trim();
    if (s.length() > MAX_LABEL) s = TextLimits.cut(s, MAX_LABEL);
    return s;
  }

  /** Host of a URL (or its first 24 characters) used as the default chip label. */
  public static String hostOf(String url) {
    try {
      URI u = new URI(url);
      String h = u.getHost();
      if (h != null && !h.isEmpty()) {
        return TextLimits.cut(h, MAX_LABEL);
      }
    } catch (Exception ignored) {
    }
    if (url == null) return "";
    return TextLimits.cut(url, MAX_LABEL);
  }

  private static String escape(String s) {
    if (s == null) return "";
    StringBuilder b = new StringBuilder(s.length() + 8);
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\') b.append("\\\\");
      else if (c == '\t') b.append("\\t");
      else if (c == '\n') b.append("\\n");
      else if (c == '\r') b.append("\\r");
      else if (c == SEP) b.append("\\u001f");
      else if (c < 0x20 || c == 0x7F) b.append(' ');
      else b.append(c);
    }
    return b.toString();
  }

  private static String unescape(String s) {
    if (s == null) return "";
    StringBuilder b = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\' && i + 1 < s.length()) {
        char n = s.charAt(i + 1);
        if (n == 't') {
          b.append('\t');
          i++;
          continue;
        }
        if (n == 'n') {
          b.append('\n');
          i++;
          continue;
        }
        if (n == 'r') {
          b.append('\r');
          i++;
          continue;
        }
        if (n == '\\') {
          b.append('\\');
          i++;
          continue;
        }
        if (n == 'u' && i + 5 < s.length() && s.regionMatches(true, i + 2, "001f", 0, 4)) {
          b.append(SEP);
          i += 5;
          continue;
        }
      }
      b.append(c);
    }
    return b.toString();
  }
}
