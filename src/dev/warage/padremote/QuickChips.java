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
 */
public final class QuickChips {
  /** Maximum chips kept per kind. */
  public static final int MAX = 8;
  /** Maximum characters kept for a chip label. */
  public static final int MAX_LABEL = 24;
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

  /** Adds a chip (an existing chip with the same value is replaced), max {@link #MAX}. */
  public static List<Chip> add(List<Chip> current, Chip chip) {
    List<Chip> out = new ArrayList<>();
    if (current != null) {
      for (Chip c : current) {
        if (c != null && (chip == null || !c.sameValue(chip))) out.add(c);
      }
    }
    if (chip != null && out.size() < MAX) out.add(chip);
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

  public static String encode(List<Chip> list) {
    if (list == null || list.isEmpty()) return "";
    StringBuilder b = new StringBuilder();
    int n = 0;
    for (Chip raw : list) {
      if (raw == null || n >= MAX) continue;
      Chip c = revalidate(raw);
      if (c == null) continue;
      if (b.length() > 0) b.append(SEP);
      b.append(c.url ? 'u' : 'k')
          .append('\t').append(escape(c.label))
          .append('\t').append(escape(c.value));
      n++;
    }
    return b.toString();
  }

  public static List<Chip> decode(String stored) {
    List<Chip> out = new ArrayList<>();
    if (stored == null || stored.isEmpty()) return out;
    for (String part : stored.split(String.valueOf(SEP), -1)) {
      if (out.size() >= MAX) break;
      String[] f = part.split("\t", -1);
      if (f.length != 3) continue;
      Chip c = null;
      if ("u".equals(f[0])) c = urlChip(unescape(f[1]), unescape(f[2]));
      else if ("k".equals(f[0])) c = keyChip(unescape(f[1]), unescape(f[2]));
      if (c != null) out.add(c);
    }
    return out;
  }

  private static Chip revalidate(Chip c) {
    return c.url ? urlChip(c.label, c.value) : keyChip(c.label, c.value);
  }

  static String cleanLabel(String label) {
    if (label == null) return "";
    String s = label.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    if (s.length() > MAX_LABEL) s = s.substring(0, MAX_LABEL);
    return s;
  }

  /** Host of a URL (or its first 24 characters) used as the default chip label. */
  public static String hostOf(String url) {
    try {
      URI u = new URI(url);
      String h = u.getHost();
      if (h != null && !h.isEmpty()) {
        return h.length() > MAX_LABEL ? h.substring(0, MAX_LABEL) : h;
      }
    } catch (Exception ignored) {
    }
    if (url == null) return "";
    return url.length() > MAX_LABEL ? url.substring(0, MAX_LABEL) : url;
  }

  private static String escape(String s) {
    return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
  }

  private static String unescape(String s) {
    StringBuilder b = new StringBuilder();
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
        if (n == '\\') {
          b.append('\\');
          i++;
          continue;
        }
      }
      b.append(c);
    }
    return b.toString();
  }
}
