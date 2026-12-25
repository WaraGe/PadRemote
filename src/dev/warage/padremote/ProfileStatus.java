// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java per-PC last connection record (v0.0.4).
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.List;

/**
 * Per PC (host + port) record of the last successful {@code /api/status} round trip and the
 * last failure tag ({@code unauthorized}, {@code timeout}, {@code refused}, {@code network}…).
 *
 * <p>Shown under the saved-PC chips in 연결 · 설정 ("집 PC · 3분 전 연결됨"), so a user with
 * several PCs can see at a glance which one is awake without tapping each chip. The record is
 * stored separately from {@link PcProfiles} so the v0.0.3 profile format stays unchanged.
 */
public final class ProfileStatus {
  /** Tag stored after a successful status round trip. */
  public static final String OK = "ok";
  /** Maximum records kept (more PCs than profiles). */
  public static final int MAX = 24;
  /** Stored strings longer than this are treated as corrupt and ignored (v0.0.5). */
  public static final int MAX_STORED = 32768;
  /** Age buckets returned by {@link #ageKey(long, long)}; the values are Lang keys. */
  public static final String TIME_JUST = Lang.TIME_JUST;
  public static final String TIME_MIN = Lang.TIME_MIN;
  public static final String TIME_HOUR = Lang.TIME_HOUR;
  public static final String TIME_DAY = Lang.TIME_DAY;

  private static final char SEP = '\u001F';

  private ProfileStatus() {}

  /** One record. {@code lastOkMs} is 0 when this PC never answered. */
  public static final class Entry {
    public final String host;
    public final int port;
    public final long lastOkMs;
    public final long lastMs;
    public final String tag;

    public Entry(String host, int port, long lastOkMs, long lastMs, String tag) {
      this.host = host == null ? "" : host;
      this.port = port;
      this.lastOkMs = Math.max(0L, lastOkMs);
      this.lastMs = Math.max(0L, lastMs);
      this.tag = cleanTag(tag);
    }

    public boolean sameEndpoint(String h, int p) {
      return host.equals(h) && port == p;
    }

    /** True when the last attempt succeeded. */
    public boolean isOk() {
      return OK.equals(tag);
    }

    /** True when this PC has ever answered. */
    public boolean everConnected() {
      return lastOkMs > 0L;
    }
  }

  /** The record for host + port, or null. */
  public static Entry find(List<Entry> list, String host, int port) {
    if (list == null) return null;
    String h = RemoteLink.cleanHost(host);
    for (Entry e : list) {
      if (e != null && e.sameEndpoint(h, port)) return e;
    }
    return null;
  }

  /**
   * Records one attempt for host + port. A success keeps the time in {@code lastOkMs}; a
   * failure keeps the previous {@code lastOkMs} (so "last success" survives a failed ping) and
   * stores the failure tag. Newest first, capped at {@link #MAX}. Invalid endpoints are ignored.
   */
  public static List<Entry> record(
      List<Entry> list, String host, int port, boolean ok, String tag, long nowMs) {
    List<Entry> out = new ArrayList<>();
    String h = RemoteLink.cleanHost(host);
    if (!RemoteLink.isValidHost(h) || !RemoteLink.isValidPort(port)) {
      if (list != null) out.addAll(list);
      return out;
    }
    Entry old = find(list, h, port);
    long lastOk = ok ? nowMs : (old == null ? 0L : old.lastOkMs);
    out.add(new Entry(h, port, lastOk, nowMs, ok ? OK : cleanTag(tag)));
    if (list != null) {
      for (Entry e : list) {
        if (e != null && !e.sameEndpoint(h, port) && out.size() < MAX) out.add(e);
      }
    }
    return out;
  }

  public static String encode(List<Entry> list) {
    if (list == null || list.isEmpty()) return "";
    StringBuilder b = new StringBuilder();
    int n = 0;
    for (Entry e : list) {
      if (e == null || n >= MAX) continue;
      if (!RemoteLink.isValidHost(e.host) || !RemoteLink.isValidPort(e.port)) continue;
      if (b.length() > 0) b.append(SEP);
      b.append(e.host)
          .append('\t').append(e.port)
          .append('\t').append(e.lastOkMs)
          .append('\t').append(e.lastMs)
          .append('\t').append(cleanTag(e.tag));
      n++;
    }
    return b.toString();
  }

  public static List<Entry> decode(String stored) {
    List<Entry> out = new ArrayList<>();
    if (stored == null || stored.isEmpty() || stored.length() > MAX_STORED) return out;
    for (String part : stored.split(String.valueOf(SEP), -1)) {
      if (out.size() >= MAX) break;
      String[] f = part.split("\t", -1);
      if (f.length != 5) continue;
      String host = RemoteLink.cleanHost(f[0]);
      if (!RemoteLink.isValidHost(host)) continue;
      try {
        int port = Integer.parseInt(f[1].trim());
        long lastOk = Long.parseLong(f[2].trim());
        long last = Long.parseLong(f[3].trim());
        if (!RemoteLink.isValidPort(port)) continue;
        // v0.0.5: a duplicated endpoint would make find() and record() disagree; keep the first.
        boolean dup = false;
        for (Entry e : out) {
          if (e.sameEndpoint(host, port)) {
            dup = true;
            break;
          }
        }
        if (!dup) out.add(new Entry(host, port, lastOk, last, f[4]));
      } catch (NumberFormatException ignored) {
        // malformed record: skipped like PcProfiles.decode does
      }
    }
    return out;
  }

  /** Age bucket Lang key for a timestamp: TIME_JUST / TIME_MIN / TIME_HOUR / TIME_DAY. */
  public static String ageKey(long nowMs, long thenMs) {
    long s = Math.max(0L, (nowMs - thenMs) / 1000L);
    if (s < 60L) return TIME_JUST;
    if (s < 3600L) return TIME_MIN;
    if (s < 86400L) return TIME_HOUR;
    return TIME_DAY;
  }

  /** Number for the age bucket ({@code TIME_JUST} has no count: returns 0). */
  public static int ageCount(long nowMs, long thenMs) {
    long s = Math.max(0L, (nowMs - thenMs) / 1000L);
    if (s < 60L) return 0;
    if (s < 3600L) return (int) Math.max(1L, s / 60L);
    if (s < 86400L) return (int) Math.max(1L, s / 3600L);
    return (int) Math.max(1L, s / 86400L);
  }

  /** Localized age text ("방금 전", "3분 전"…). */
  public static String ageText(long nowMs, long thenMs) {
    String key = ageKey(nowMs, thenMs);
    if (TIME_JUST.equals(key)) return Lang.t(TIME_JUST);
    return Lang.f(key, ageCount(nowMs, thenMs));
  }

  /** Normalizes an error tag to a short lowercase token ("unauthorized", "timeout"…). */
  public static String cleanTag(String tag) {
    if (tag == null) return "";
    String t = tag.trim().toLowerCase(java.util.Locale.ROOT);
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < t.length() && b.length() < 24; i++) {
      char c = t.charAt(i);
      if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') b.append(c);
    }
    return b.toString();
  }
}
