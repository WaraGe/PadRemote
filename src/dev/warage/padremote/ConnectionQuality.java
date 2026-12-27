// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java one-line connection quality summary + failure hint (v0.1.14, v0.1.15).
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
 * <p>v0.1.15: the baseline note now carries the spread of the recent successful samples —
 * {@code 평소 12ms (8~19ms · 흔들림 3ms · 표본 5개)} — and {@link #jitterMs} reports the
 * average change between consecutive samples (Remotle connection stats "Jitter — how much the
 * delay varies"). With fewer than {@link #MIN_BASELINE} samples nothing beyond the summary is
 * shown. {@link #addSample} also no longer drops the oldest stored sample when it is handed an
 * invalid (negative) RTT.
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
   * #MAX_SAMPLES} valid samples. A negative RTT is ignored and returns the valid stored
   * samples unchanged (newest {@link #MAX_SAMPLES} kept).
   *
   * <p>v0.1.15: the old loop trimmed the list to {@code MAX_SAMPLES - 1} before looking at the
   * new RTT, so an invalid (-1) RTT removed the oldest valid sample and returned only four
   * samples. The trim now happens only when a sample is actually appended.
   */
  public static List<Integer> addSample(List<Integer> samples, int rttMs) {
    List<Integer> out = validSamples(samples);
    while (out.size() > MAX_SAMPLES) out.remove(0);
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

  /** Number of valid samples (0 when null / all invalid). */
  public static int sampleCount(List<Integer> samples) {
    return validSamples(samples).size();
  }

  /** Lowest valid sample, or -1 when there is none. */
  public static int minMs(List<Integer> samples) {
    List<Integer> valid = validSamples(samples);
    if (valid.isEmpty()) return -1;
    int min = valid.get(0);
    for (int v : valid) if (v < min) min = v;
    return min;
  }

  /** Highest valid sample, or -1 when there is none. */
  public static int maxMs(List<Integer> samples) {
    List<Integer> valid = validSamples(samples);
    if (valid.isEmpty()) return -1;
    int max = valid.get(0);
    for (int v : valid) if (v > max) max = v;
    return max;
  }

  /**
   * v0.1.15: latency spread across the recent samples — the mean absolute change between
   * consecutive samples, rounded to ms (Remotle connection stats "Jitter — how much the delay
   * varies"), or -1 with fewer than {@link #MIN_BASELINE} valid samples. A steady LAN link
   * reads 0–2 ms; a wobbly Wi‑Fi link reads tens of ms.
   */
  public static int jitterMs(List<Integer> samples) {
    List<Integer> valid = validSamples(samples);
    if (valid.size() < MIN_BASELINE) return -1;
    long sum = 0L;
    for (int i = 1; i < valid.size(); i++) {
      sum += Math.abs(valid.get(i) - valid.get(i - 1));
    }
    return (int) Math.round((double) sum / (valid.size() - 1));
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

  /**
   * Typical note with the sample spread and count: {@code 평소 12ms (8~19ms · 흔들림 3ms ·
   * 표본 5개)}, or {@code 평소보다 느림 (평소 12ms · 8~19ms · 흔들림 3ms · 표본 5개)} for a spike.
   * Empty when there are fewer than {@link #MIN_BASELINE} samples (nothing to compare yet).
   */
  public static String baselineNote(int rttMs, List<Integer> samples) {
    int typical = typicalMs(samples);
    if (typical < 0) return "";
    int min = minMs(samples);
    int max = maxMs(samples);
    int jitter = jitterMs(samples);
    int count = sampleCount(samples);
    if (jitter < 0) jitter = 0;
    String key = slowerThanUsual(rttMs, samples) ? "quality_spike_range" : "quality_typical_range";
    return Lang.f(
        key,
        String.valueOf(typical),
        String.valueOf(min),
        String.valueOf(max),
        String.valueOf(jitter),
        String.valueOf(count));
  }

  /** Connected line: "12ms · 양호" plus the typical note (with range, jitter, count) when available. */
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
