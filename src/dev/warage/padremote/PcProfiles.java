// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java saved PC profiles + Wake-on-LAN MAC rules (v0.0.3).
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Saved PC profiles (label / host / port / token / MAC) and the Wake-on-LAN magic-packet builder.
 *
 * <p>No Android imports: the desktop JVM tests drive the exact serialization, legacy migration,
 * MAC validation and packet bytes the settings screen uses. The profiles are stored as one
 * escaped line-per-profile string in SharedPreferences ({@code remote/profiles}); existing single
 * PC settings ({@code host}/{@code port}/{@code token}) are migrated into the first profile
 * when the list is still empty, so an upgrade from v0.0.2 keeps the connected PC.
 */
public final class PcProfiles {
  /** Maximum number of saved PCs (a home PC, a shop PC, a laptop…). */
  public static final int MAX_PROFILES = 12;
  /** Maximum characters kept for a profile label. */
  public static final int MAX_LABEL = 40;
  /** Stored strings longer than this are treated as corrupt and ignored (v0.0.5). */
  public static final int MAX_STORED = 65536;
  /** Magic packet size: 6 × 0xFF + 16 × MAC. */
  public static final int MAGIC_PACKET_BYTES = 102;
  /** MAC repetitions inside a magic packet. */
  public static final int MAGIC_REPEATS = 16;

  private PcProfiles() {}

  /** One saved PC. {@code label} may be empty (the UI then shows the host). */
  public static final class Profile {
    public final String id;
    public final String label;
    public final String host;
    public final int port;
    public final String token;
    public final String mac;

    public Profile(String id, String label, String host, int port, String token, String mac) {
      this.id = id == null ? "" : id.trim();
      this.label = cleanLabel(label);
      this.host = RemoteLink.cleanHost(host);
      this.port = RemoteLink.isValidPort(port) ? port : RemoteProtocol.DEFAULT_PORT;
      this.token = token == null ? "" : token.trim();
      String normalized = normalizeMac(mac);
      this.mac = normalized == null ? "" : normalized;
    }

    /** Name shown on the chip: the label when set, otherwise the host. */
    public String displayLabel() {
      return label.isEmpty() ? host : label;
    }

    /** True when both point at the same PC host and port (ignores label / token / MAC). */
    public boolean sameEndpoint(Profile other) {
      return other != null && host.equals(other.host) && port == other.port;
    }
  }

  // ---------------------------------------------------------------- MAC + magic packet

  /**
   * Validates a MAC address and returns the canonical uppercase colon form, or null when invalid.
   *
   * <p>v0.0.5: accepts every notation Windows tools print — {@code AA:BB:CC:DD:EE:FF},
   * {@code AA-BB-CC-DD-EE-FF} (colon or hyphen), Cisco dotted {@code aabb.ccdd.eeff}, bare 12 hex
   * digits {@code aabbccddeeff}, and space-separated groups {@code AA BB CC DD EE FF} (any case).
   * Mixed separators, wrong group sizes and anything else are refused. All-zero, broadcast and
   * multicast addresses (IEEE 802 group bit, LSB of the first octet) can never be woken and are
   * rejected.
   */
  public static String normalizeMac(String raw) {
    if (raw == null) return null;
    String s = raw.trim();
    if (s.isEmpty() || s.length() > 32) return null;
    boolean colon = s.indexOf(':') >= 0;
    boolean dash = s.indexOf('-') >= 0;
    boolean dot = s.indexOf('.') >= 0;
    boolean space = false;
    for (int i = 0; i < s.length(); i++) {
      if (Character.isWhitespace(s.charAt(i))) space = true;
    }
    int kinds = (colon ? 1 : 0) + (dash ? 1 : 0) + (dot ? 1 : 0) + (space ? 1 : 0);
    if (kinds > 1) return null;
    StringBuilder hex = new StringBuilder(12);
    if (kinds == 0) {
      if (s.length() != 12) return null;
      hex.append(s);
    } else if (colon || dash) {
      String[] parts = s.split(colon ? ":" : "-", -1);
      if (parts.length != 6) return null;
      for (String p : parts) {
        if (p.length() != 2) return null;
        hex.append(p);
      }
    } else if (dot) {
      // Cisco style: aabb.ccdd.eeff (3 groups of 4 hex digits).
      String[] parts = s.split("\\.", -1);
      if (parts.length != 3) return null;
      for (String p : parts) {
        if (p.length() != 4) return null;
        hex.append(p);
      }
    } else {
      // Space / tab separated groups: AA BB CC DD EE FF.
      String[] parts = s.split("\\s+");
      if (parts.length != 6) return null;
      for (String p : parts) {
        if (p.length() != 2) return null;
        hex.append(p);
      }
    }
    if (hex.length() != 12) return null;
    for (int i = 0; i < 12; i++) {
      if (!isHex(hex.charAt(i))) return null;
    }
    String upper = hex.toString().toUpperCase(Locale.ROOT);
    StringBuilder out = new StringBuilder(17);
    for (int i = 0; i < 6; i++) {
      if (i > 0) out.append(':');
      out.append(upper, i * 2, i * 2 + 2);
    }
    String canonical = out.toString();
    if ("00:00:00:00:00:00".equals(canonical) || "FF:FF:FF:FF:FF:FF".equals(canonical)) return null;
    // v0.0.4: the IEEE 802 group bit (LSB of the first octet) marks a multicast address, e.g.
    // 01:00:5E:… or 01:23:45:67:89:AB. No network card listens on one, so a magic packet sent
    // there can never wake the PC — refuse it instead of reporting a successful send.
    int first = (Character.digit(canonical.charAt(0), 16) << 4) | Character.digit(canonical.charAt(1), 16);
    if ((first & 0x01) != 0) return null;
    return canonical;
  }

  /** 6 MAC bytes, or null for an invalid MAC. */
  public static byte[] macBytes(String mac) {
    String canonical = normalizeMac(mac);
    if (canonical == null) return null;
    byte[] out = new byte[6];
    int at = 0;
    for (int i = 0; i < 6; i++) {
      int hi = Character.digit(canonical.charAt(at), 16);
      int lo = Character.digit(canonical.charAt(at + 1), 16);
      out[i] = (byte) ((hi << 4) | lo);
      at += 3;
    }
    return out;
  }

  /**
   * Wake-on-LAN magic packet: 6 bytes of 0xFF followed by the 6-byte MAC repeated 16 times
   * (102 bytes), or null when the MAC is invalid.
   */
  public static byte[] magicPacket(String mac) {
    byte[] addr = macBytes(mac);
    if (addr == null) return null;
    byte[] packet = new byte[MAGIC_PACKET_BYTES];
    for (int i = 0; i < 6; i++) packet[i] = (byte) 0xFF;
    for (int r = 0; r < MAGIC_REPEATS; r++) {
      System.arraycopy(addr, 0, packet, 6 + r * 6, 6);
    }
    return packet;
  }

  private static boolean isHex(char c) {
    return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
  }

  // ---------------------------------------------------------------- list operations

  /** The smallest unused id ({@code pc1} … {@code pc12}) for a new profile. */
  public static String newId(List<Profile> list) {
    for (int n = 1; n <= MAX_PROFILES + 50; n++) {
      String id = "pc" + n;
      boolean used = false;
      if (list != null) {
        for (Profile p : list) {
          if (p != null && id.equals(p.id)) {
            used = true;
            break;
          }
        }
      }
      if (!used) return id;
    }
    return "pc" + System.nanoTime();
  }

  /** Returns the profile with the same host + port, or null. */
  public static Profile findByEndpoint(List<Profile> list, String host, int port) {
    if (list == null) return null;
    String h = RemoteLink.cleanHost(host);
    for (Profile p : list) {
      if (p != null && p.host.equals(h) && p.port == port) return p;
    }
    return null;
  }

  /** Returns the profile with the given id, or null (v0.0.7). */
  public static Profile findById(List<Profile> list, String id) {
    if (list == null || id == null) return null;
    for (Profile p : list) {
      if (p != null && id.equals(p.id)) return p;
    }
    return null;
  }

  /**
   * v0.0.7: the saved profile (other than {@code keepId}) that already uses host:port, or null.
   * The profile edit dialog uses this to refuse an edit that would give two profiles the same
   * PC endpoint (applyProfile / status lookup / backup merge all key on host:port).
   */
  public static Profile findConflict(List<Profile> list, String host, int port, String keepId) {
    if (list == null) return null;
    String h = RemoteLink.cleanHost(host);
    for (Profile p : list) {
      if (p == null) continue;
      if (keepId != null && keepId.equals(p.id)) continue;
      if (p.host.equals(h) && p.port == port) return p;
    }
    return null;
  }

  /**
   * v0.0.7: label for a duplicated profile — the source's display label plus {@code suffix}
   * (e.g. " copy"), trimmed to {@link #MAX_LABEL} without cutting off the suffix first.
   */
  public static String copyLabel(Profile source, String suffix) {
    if (source == null) return "";
    String base = source.displayLabel();
    String sfx = suffix == null ? "" : suffix;
    int room = Math.max(0, MAX_LABEL - sfx.length());
    if (base.length() > room) base = TextLimits.cut(base, room);
    return (base + sfx).trim();
  }

  /**
   * v0.0.7: duplicates the profile with {@code id} under a new id and a copy label
   * ({@link #copyLabel}), keeping host / port / token / MAC so the edit dialog can point the
   * copy at another PC. Returns the list unchanged when the id is unknown or the
   * MAX_PROFILES cap is reached.
   */
  public static List<Profile> duplicate(List<Profile> list, String id, String suffix) {
    List<Profile> out = new ArrayList<>();
    if (list != null) out.addAll(list);
    Profile src = findById(out, id);
    if (src == null || out.size() >= MAX_PROFILES) return out;
    Profile copy = sanitize(new Profile(newId(out), copyLabel(src, suffix), src.host, src.port, src.token, src.mac));
    if (copy != null) out.add(copy);
    return out;
  }

  /** Replaces the profile with the same id (in place) or appends it; capped at MAX_PROFILES. */
  public static List<Profile> upsert(List<Profile> list, Profile profile) {
    List<Profile> out = new ArrayList<>();
    if (list != null) out.addAll(list);
    if (profile == null) return out;
    Profile clean = sanitize(profile);
    if (clean == null) return out;
    for (int i = 0; i < out.size(); i++) {
      if (out.get(i) != null && out.get(i).id.equals(clean.id)) {
        out.set(i, clean);
        return out;
      }
    }
    if (out.size() >= MAX_PROFILES) return out;
    out.add(clean);
    return out;
  }

  /** Removes the profile with {@code id}; missing ids leave the list unchanged. */
  public static List<Profile> remove(List<Profile> list, String id) {
    List<Profile> out = new ArrayList<>();
    if (list == null) return out;
    for (Profile p : list) {
      if (p == null) continue;
      if (id != null && id.equals(p.id)) continue;
      out.add(p);
    }
    return out;
  }

  /**
   * v0.0.3 upgrade path: when no profile exists yet but the v0.0.2 single-PC connection is
   * valid, turn it into the first saved profile (label empty → chip shows the host).
   */
  public static List<Profile> migrate(
      List<Profile> existing, String host, int port, String token, String mac) {
    List<Profile> out = new ArrayList<>();
    if (existing != null) out.addAll(existing);
    if (!out.isEmpty()) return out;
    String h = RemoteLink.cleanHost(host);
    String t = token == null ? "" : token.trim();
    if (!RemoteLink.isValidHost(h) || !RemoteLink.isValidToken(t)) return out;
    int p = RemoteLink.isValidPort(port) ? port : RemoteProtocol.DEFAULT_PORT;
    Profile profile = sanitize(new Profile("pc1", "", h, p, t, mac));
    if (profile != null) out.add(profile);
    return out;
  }

  private static Profile sanitize(Profile p) {
    String host = RemoteLink.cleanHost(p.host);
    if (!RemoteLink.isValidHost(host)) return null;
    int port = RemoteLink.isValidPort(p.port) ? p.port : RemoteProtocol.DEFAULT_PORT;
    String token = p.token == null ? "" : p.token.trim();
    if (!token.isEmpty() && !RemoteLink.isValidToken(token)) token = "";
    String id = p.id == null ? "" : p.id.replaceAll("[^A-Za-z0-9_-]", "");
    if (id.isEmpty()) id = "pc" + System.nanoTime();
    return new Profile(id, cleanLabel(p.label), host, port, token, p.mac);
  }

  private static String cleanLabel(String label) {
    if (label == null) return "";
    // v0.1.7: tabs/newlines/CR and every other control character — C0, DEL, C1
    // (U+0080–U+009F, e.g. U+0085 NEL, U+009B CSI) and U+2028/U+2029 — become a plain space, so
    // an imported label cannot carry invisible line breaks or terminal controls into the UI.
    StringBuilder b = new StringBuilder(label.length());
    for (int i = 0; i < label.length(); i++) {
      char c = label.charAt(i);
      b.append(TextLimits.isControlChar(c) ? ' ' : c);
    }
    String s = b.toString().trim();
    if (s.length() > MAX_LABEL) s = TextLimits.cut(s, MAX_LABEL);
    return s;
  }

  // ---------------------------------------------------------------- storage encoding

  /** Encodes profiles as one string: one profile per line, fields separated by tab, escaped. */
  public static String encode(List<Profile> list) {
    if (list == null || list.isEmpty()) return "";
    StringBuilder sb = new StringBuilder();
    int written = 0;
    for (Profile raw : list) {
      if (raw == null || written >= MAX_PROFILES) continue;
      Profile p = sanitize(raw);
      if (p == null) continue;
      if (written > 0) sb.append('\n');
      sb.append(escape(p.id))
          .append('\t').append(escape(p.label))
          .append('\t').append(escape(p.host))
          .append('\t').append(p.port)
          .append('\t').append(escape(p.token))
          .append('\t').append(escape(p.mac));
      written++;
    }
    return sb.toString();
  }

  /** Decodes the stored string; malformed lines are skipped, duplicate ids keep the first. */
  public static List<Profile> decode(String raw) {
    List<Profile> out = new ArrayList<>();
    if (raw == null || raw.isEmpty() || raw.length() > MAX_STORED) return out;
    for (String line : raw.split("\n", -1)) {
      if (line.isEmpty() || out.size() >= MAX_PROFILES) continue;
      String[] f = line.split("\t", -1);
      if (f.length < 6) continue;
      int port;
      try {
        port = Integer.parseInt(f[3].trim());
      } catch (NumberFormatException e) {
        continue;
      }
      Profile p = sanitize(new Profile(unescape(f[0]), unescape(f[1]), unescape(f[2]), port,
          unescape(f[4]), unescape(f[5])));
      if (p == null) continue;
      boolean dup = false;
      for (Profile q : out) {
        if (q.id.equals(p.id)) {
          dup = true;
          break;
        }
      }
      if (!dup) out.add(p);
    }
    return out;
  }

  private static String escape(String s) {
    if (s == null) return "";
    StringBuilder out = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\') out.append("\\\\");
      else if (c == '\t') out.append("\\t");
      else if (c == '\n') out.append("\\n");
      else if (c == '\r') out.append("\\r");
      else out.append(c);
    }
    return out.toString();
  }

  private static String unescape(String s) {
    if (s == null) return "";
    StringBuilder out = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c != '\\' || i + 1 >= s.length()) {
        out.append(c);
        continue;
      }
      char n = s.charAt(++i);
      if (n == 't') out.append('\t');
      else if (n == 'n') out.append('\n');
      else if (n == 'r') out.append('\r');
      else if (n == '\\') out.append('\\');
      else out.append(n);
    }
    return out.toString();
  }
}
