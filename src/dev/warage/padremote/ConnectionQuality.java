// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java one-line connection quality summary + failure hint (v0.1.14).
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * v0.1.14: plain-language connection quality for the trackpad badge and the PC 연결 card,
 * shared by Android and the PWA.
 *
 * <ul>
 *   <li>{@link #summary} turns the measured {@code /api/status} round trip into one honest
 *       line: {@code 12ms · 양호} / {@code 85ms · 보통} / {@code 210ms · 느림}. A negative RTT
 *       (not measured yet) says {@code 측정 중…} instead of inventing a number.
 *   <li>{@link #hint} names the most likely cause after a failed attempt (same Wi‑Fi · PC
 *       sleep · firewall · token) using the same error tags the connection state already
 *       records.
 *   <li>{@link #addSample} keeps the last five successful RTT samples and
 *       {@link #baselineNote} compares the current RTT with their median — {@code 평소 12ms}
 *       or {@code 평소보다 느림} when the round trip is at least twice the usual value and
 *       40 ms slower (RustDesk quality monitor / Remotle "delay … typically" benchmark).
 * </ul>
 *
 * <p>Thresholds: 0–40 ms 양호, 41–120 ms 보통, 121 ms+ 느림 (clamped to {@link
 * ProfileStatus#MAX_RTT_MS}). No Android imports: the desktop JVM tests drive every branch.
 */
public final class ConnectionQuality {
  /** Round trips at or below this are "good" (LAN Wi‑Fi is usually a few ms). */
  public static final int GOOD_MAX_MS = 40;
  /** Round trips at or below this are "fair"; anything slower is "slow". */
  public static final int FAIR_MAX_MS = 120;
  /** Number of recent successful RTT samples kept for the typical (median) baseline. */
  public static final int MAX_SAMPLES = 5;
  /** At least this many samples are needed before a typical value is shown. */
  public static final int MIN_BASELINE = 2;
  /** A round trip must be this many ms above the usual value to count as a spike. */
  public static final int SPIKE_MIN_DELTA_MS = 40;

  public static final String GOOD = "good";
  public static final String FAIR = "fair";
  public static final String SLOW = "slow";
  public static final String UNKNOWN = "unknown";

  private ConnectionQuality() {}

  /** "good" (≤40 ms), "fair" (≤120 ms), "slow" (>120 ms) or "unknown" (negative / not a number). */
  public static String bucket(int rttMs) {
    if (rttMs < 0) return UNKNOWN;
    if (rttMs <= GOOD_MAX_MS) return GOOD;
    if (rttMs <= FAIR_MAX_MS) return FAIR;
    return SLOW;
  }

  /** Localized word for a bucket ("양호" / "보통" / "느림" / "측정 안 됨"). */
  public static String labelFor(String bucket) {
    if (GOOD.equals(bucket)) return Lang.t("quality_good");
    if (FAIR.equals(bucket)) return Lang.t("quality_fair");
    if (SLOW.equals(bucket)) return Lang.t("quality_slow");
    return Lang.t("quality_unknown");
  }

  /** "12ms · 양호" / "85ms · 보통" / "210ms · 느림"; a negative RTT says "측정 중…". */
  public static String summary(int rttMs) {
    int ms = ProfileStatus.clampRtt(rttMs);
    if (ms < 0) return Lang.t("quality_measuring");
    return Lang.f("quality_line", String.valueOf(ms), labelFor(bucket(ms)));
  }

  /**
   * Appends one successful RTT sample (newest last), keeping only the last {@link
   * #MAX_SAMPLES} valid samples. A negative RTT is ignored and returns an unchanged copy.
   */
  public static List<Integer> addSample(List<Integer> samples, int rttMs) {
    List<Integer> out = new ArrayList<>();
    if (samples != null) {
      for (Integer s : samples) {
        if (s == null) continue;
        int v = ProfileStatus.clampRtt(s);
        if (v >= 0) out.add(v);
      }
    }
    while (out.size() > MAX_SAMPLES - 1) out.remove(0);
    int ms = ProfileStatus.clampRtt(rttMs);
    if (ms >= 0) {
      out.add(ms);
      while (out.size() > MAX_SAMPLES) out.remove(0);
    }
    return out;
  }

  /** Valid samples (0..MAX_RTT_MS) in order. */
  public static List<Integer> validSamples(List<Integer> samples) {
    List<Integer> out = new ArrayList<>();
    if (samples == null) return out;
    for (Integer s : samples) {
      if (s == null) continue;
      int v = ProfileStatus.clampRtt(s);
      if (v >= 0) out.add(v);
    }
    return out;
  }

  /**
   * Lower median of the valid samples, or -1 when there are fewer than {@link #MIN_BASELINE}
   * samples. The median ignores one-off spikes, so a single slow ping does not move the baseline.
   */
  public static int typicalMs(List<Integer> samples) {
    List<Integer> valid = validSamples(samples);
    if (valid.size() < MIN_BASELINE) return -1;
    Collections.sort(valid);
    return valid.get((valid.size() - 1) / 2);
  }

  /** True when {@code rttMs} is at least twice the typical value and ≥40 ms above it. */
  public static boolean slowerThanUsual(int rttMs, List<Integer> samples) {
    int ms = ProfileStatus.clampRtt(rttMs);
    int typical = typicalMs(samples);
    if (ms < 0 || typical < 0) return false;
    return ms >= typical * 2 && ms - typical >= SPIKE_MIN_DELTA_MS;
  }

  /** "평소 12ms" or "평소보다 느림", or "" when there is no baseline yet. */
  public static String baselineNote(int rttMs, List<Integer> samples) {
    if (typicalMs(samples) < 0) return "";
    if (slowerThanUsual(rttMs, samples)) return Lang.t("quality_spike");
    return Lang.f("quality_typical", String.valueOf(typicalMs(samples)));
  }

  /** Connected line: "12ms · 양호" plus the typical note when a baseline exists. */
  public static String connectedLine(int rttMs, List<Integer> samples) {
    String base = summary(rttMs);
    String note = baselineNote(rttMs, samples);
    return note.isEmpty() ? base : base + " · " + note;
  }

  /**
   * One-line hint for the last failure tag: token / timeout (PC sleep) / refused (server off,
   * firewall) / unknown host (IP, Wi‑Fi) / server error (retry) / generic network.
   */
  public static String hint(String errorTag) {
    String t = ProfileStatus.cleanTag(errorTag);
    if ("unauthorized".equals(t)) return Lang.t("quality_hint_token");
    if ("timeout".equals(t)) return Lang.t("quality_hint_timeout");
    if ("refused".equals(t)) return Lang.t("quality_hint_refused");
    if ("unknown_host".equals(t)) return Lang.t("quality_hint_host");
    if ("http".equals(t) || t.startsWith("http") || t.contains("too_many")) {
      return Lang.t("quality_hint_http");
    }
    return Lang.t("quality_hint_network");
  }

  /**
   * The one line shown under the connection badge: connected → latency summary (+ typical
   * note), failed → the cause hint. Never throws on null samples / tags.
   */
  public static String line(boolean connected, int rttMs, List<Integer> samples, String errorTag) {
    if (connected) return connectedLine(rttMs, samples);
    return hint(errorTag);
  }
}
