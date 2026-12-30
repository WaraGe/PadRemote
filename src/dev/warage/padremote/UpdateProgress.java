// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.39 — in-app update download progress: the horizontal solid progress bar state,
// the immutable snapshot line (canceling · retry number · last percent) and the monotonic
// download elapsed ms. Pure Java, no Android imports (PadCTS v1.3.14 · PayCal v0.5.9 ·
// SmoothOS v0.5.4 parity).
package dev.warage.padremote;

import java.util.Locale;

/**
 * Formats the update download progress the UPDATE card shows while the APK streams in, and the
 * state of its horizontal bar.
 *
 * <ul>
 *   <li>{@link #isDeterminate(long)} — true when the response declared a {@code Content-Length}
 *       (a positive total) so a real percentage exists;</li>
 *   <li>{@link #percent(long, long)} — 0..100 (delegates to {@link AppUpdater#progressPercent}:
 *       overflow-safe and clamped, -1 when the total is unknown);</li>
 *   <li>{@link #barState(boolean, boolean, long, long)} — {@code 0..100} while a download is
 *       active with a known total, {@link #BAR_INDETERMINATE} while the total is unknown, and
 *       {@link #BAR_HIDDEN} once there is no active download or the user asked to cancel — so
 *       the bar disappears on cancel, completion and failure;</li>
 *   <li>{@link #progressLine(boolean, int, int, long, long)} — the progress text built from the
 *       immutable {@code UpdateCenter} snapshot ({@code 다시 시도 1/2 · 45% · 0.6 / 1.4 MB}),
 *       empty before any byte/total is known, and {@code 취소하는 중…} while canceling;</li>
 *   <li>{@link #elapsedMs(long, long)} — download duration in ms from two {@link
 *       System#nanoTime()} readings (monotonic, 1 ms minimum, capped at
 *       {@link DownloadHistory#MAX_ELAPSED_MS}).</li>
 * </ul>
 */
public final class UpdateProgress {
  private UpdateProgress() {}

  /** v0.1.39: bar state while the total is unknown — the bar flows indeterminately (no fake %). */
  public static final int BAR_INDETERMINATE = -1;
  /** v0.1.39: bar state when there is no active download or a cancel is in flight (bar hidden). */
  public static final int BAR_HIDDEN = -2;
  /** v0.1.39 (PayCal v0.6.2 · PadCTS v1.3.18 parity): ETA needs at least this long of measured transfer. */
  public static final long ETA_MIN_ELAPSED_MS = 1_000L;
  /** v0.1.39: an estimate above one hour is omitted instead of shown as a huge number. */
  public static final long ETA_MAX_SECONDS = 3_600L;
  /** v0.1.39 (PadGuard v0.3.11 · PadFont v1.3.18 · NextStop v0.1.39 parity): recent-speed window (4 s). */
  public static final long ETA_WINDOW_MS = 4_000L;
  /** v0.1.39: most recent (elapsed ms, received bytes) samples kept in the window. */
  public static final int ETA_WINDOW_MAX_SAMPLES = 32;

  /** True when the total size is known (a positive Content-Length) and a real percentage exists. */
  public static boolean isDeterminate(long total) {
    return total > 0L;
  }

  /**
   * Percentage 0..100 of {@code done} out of {@code total}; -1 when the total is unknown. The
   * received amount past the total clamps to 100, a negative one to 0, and huge values never
   * overflow ({@link AppUpdater#progressPercent}).
   */
  public static int percent(long done, long total) {
    return AppUpdater.progressPercent(done, total);
  }

  /**
   * v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 cross-patch): state of the horizontal progress bar
   * under the UPDATE card's progress row — {@code 0..100} when a download is active and the
   * response declared a {@code Content-Length}, {@link #BAR_INDETERMINATE} (-1) while the total
   * is unknown, and {@link #BAR_HIDDEN} (-2) once there is no active download or the user asked
   * to cancel — the bar disappears on cancel, completion and failure. Never throws.
   */
  public static int barState(boolean active, boolean canceling, long done, long total) {
    if (!active || canceling) return BAR_HIDDEN;
    if (!isDeterminate(total)) return BAR_INDETERMINATE;
    return percent(done, total);
  }

  /**
   * v0.1.39 (PayCal v0.5.9 · SmoothOS v0.5.4 parity): the UPDATE card's progress line built from
   * the immutable snapshot values, so a recreated screen reads the same last percent and retry
   * number the worker recorded.
   *
   * <ul>
   *   <li>canceling — {@link UpdateHistory#cancelLine()} ({@code 취소하는 중…}) instead of a
   *       percentage;</li>
   *   <li>nothing received and the total unknown — "" (the card shows only its busy row);</li>
   *   <li>retry number 1..totalRetries — {@code 다시 시도 r/n · } before the progress text
   *       ({@link Lang#f(String, Object...)} key {@code update_download_retry_prefix}); out-of-
   *       range retry values are clamped so no empty or negative label is produced.</li>
   * </ul>
   *
   * The body is {@link AppUpdater#progressText(long, long)} (decimal MB: {@code 45% · 0.6 / 1.4
   * MB}, or bytes only without a Content-Length). Never null, never throws.
   */
  public static String progressLine(
      boolean canceling, int retry, int totalRetries, long done, long total) {
    return progressLine(canceling, retry, totalRetries, done, total, 0L);
  }

  /**
   * v0.1.39 (SmoothOS v0.5.8 · PadCTS v1.3.18 · PayCal v0.6.2 parity): the same progress line with
   * the current attempt's elapsed ms, appending the average-speed remaining time to a known-total
   * transfer — {@code 45% · 621 KB / 1.0 MB · 남은 시간 약 3초}. The estimate is omitted when the
   * elapsed time is under one second, when the download is finished, for a chunked response
   * (unknown total) and during a retry ({@code retry > 0} drops the ETA clock), and above one
   * hour ({@link #etaSeconds(long, long, long)}). The 5-argument form stays ETA-free.
   */
  public static String progressLine(
      boolean canceling,
      int retry,
      int totalRetries,
      long done,
      long total,
      long elapsedMs) {
    if (canceling) return UpdateHistory.cancelLine();
    int tries = Math.max(1, totalRetries);
    int r = retry <= 0 ? 0 : Math.min(retry, tries);
    String body;
    if (isDeterminate(total) || done > 0L) {
      // v0.1.39: a retry attempt never shows the previous try's remaining-time estimate.
      long elapsed = r > 0 ? 0L : elapsedMs;
      body = progressBody(done, total, elapsed);
    } else {
      return "";
    }
    if (r > 0) return Lang.f("update_download_retry_prefix", r, tries, body);
    return body;
  }

  /**
   * v0.1.39 (PadCTS v1.3.18 parity): seconds left at the average speed so far, rounded up.
   * Returns -1 (omit) when the total is unknown, nothing has been received yet, the download is
   * finished, the elapsed time is shorter than {@link #ETA_MIN_ELAPSED_MS} (1 s), or the estimate
   * would exceed {@link #ETA_MAX_SECONDS} (1 hour). Uses a double ratio so huge byte counts
   * cannot overflow and rejects NaN / infinite results.
   */
  public static long etaSeconds(long done, long total, long elapsedMs) {
    if (total <= 0L || done <= 0L || done >= total) return -1L;
    if (elapsedMs < ETA_MIN_ELAPSED_MS) return -1L;
    double remain = (double) (total - done);
    double bytesPerMs = (double) done / (double) elapsedMs;
    if (!(bytesPerMs > 0.0) || Double.isNaN(bytesPerMs) || Double.isInfinite(bytesPerMs)) return -1L;
    double remainMs = remain / bytesPerMs;
    if (Double.isNaN(remainMs) || Double.isInfinite(remainMs) || remainMs <= 0.0) return -1L;
    double secs = Math.ceil(remainMs / 1000.0);
    if (secs > (double) ETA_MAX_SECONDS) return -1L;
    long out = (long) secs;
    return out <= 0L ? 1L : out;
  }

  /**
   * v0.1.39: localized remaining-time sentence — {@code 남은 시간 약 3초} (six languages,
   * {@code update_download_eta}) — or "" when the estimate is omitted.
   */
  public static String etaText(long done, long total, long elapsedMs) {
    long secs = etaSeconds(done, total, elapsedMs);
    if (secs <= 0L) return "";
    return Lang.f("update_download_eta", String.valueOf(secs));
  }

  /**
   * v0.1.39 (SmoothOS v0.5.8 · PadCTS v1.3.18 parity): the progress body —
   * {@code 45% · 621 KB / 1.0 MB} plus {@code  · 남은 시간 약 3초} when the total is known and
   * the estimate is within bounds; the chunked (unknown total) body stays the decimal size only.
   */
  public static String progressBody(long done, long total, long elapsedMs) {
    String base = AppUpdater.progressText(done, total);
    if (isDeterminate(total)) {
      String eta = etaText(done, total, elapsedMs);
      if (!eta.isEmpty()) return base + " \u00b7 " + eta;
    }
    return base;
  }

  // ---- v0.1.39: recent 4-second window average remaining time (EtaWindow)

  /**
   * v0.1.39 (PadGuard v0.3.11 · PadFont v1.3.18 · NextStop v0.1.39 parity): estimates the remaining
   * time from the transfer speed inside the recent {@link #ETA_WINDOW_MS} (4 s) window instead of
   * the whole-download average, so one early burst or a short stall no longer skews every later
   * estimate. Samples are (monotonic elapsed ms, received bytes) pairs kept up to
   * {@link #ETA_WINDOW_MAX_SAMPLES}; the window is widened into older samples when it holds less
   * than {@link #ETA_MIN_ELAPSED_MS} (1 s) of transfer. A download worker adds samples and the UI
   * thread reads them, so every method is synchronized. Negative or backwards samples are ignored.
   */
  public static final class EtaWindow {
    private final long[] elapsed = new long[ETA_WINDOW_MAX_SAMPLES];
    private final long[] done = new long[ETA_WINDOW_MAX_SAMPLES];
    private int count;

    /** Drops every sample (a new download, a retry attempt, a cancel, the end of a download). */
    public synchronized void reset() {
      count = 0;
    }

    /** Adds one sample; a negative or backwards (elapsed or bytes) sample is ignored. */
    public synchronized void add(long doneBytes, long elapsedMs) {
      if (doneBytes < 0L || elapsedMs < 0L) return;
      if (count > 0) {
        int last = count - 1;
        if (elapsedMs < elapsed[last] || doneBytes < done[last]) return;
        if (elapsedMs == elapsed[last] && doneBytes == done[last]) return;
      }
      if (count == ETA_WINDOW_MAX_SAMPLES) {
        System.arraycopy(elapsed, 1, elapsed, 0, count - 1);
        System.arraycopy(done, 1, done, 0, count - 1);
        count--;
      }
      elapsed[count] = elapsedMs;
      done[count] = doneBytes;
      count++;
    }

    /** Number of samples currently held (0..{@link #ETA_WINDOW_MAX_SAMPLES}). */
    public synchronized int size() {
      return count;
    }

    /**
     * Seconds left at the recent-window speed (rounded up), or -1 (omit). Only the time up to the
     * last sample is used — pass the current elapsed time to {@link #etaSeconds(long, long)} so a
     * stall keeps counting against the speed.
     */
    public synchronized long etaSeconds(long total) {
      return etaSeconds(total, count < 1 ? 0L : elapsed[count - 1]);
    }

    /**
     * v0.1.39: seconds left at the recent-window speed including the stall time passed in as the
     * current elapsed time ({@code nowElapsedMs}) — without new samples the remaining estimate
     * grows instead of freezing at the last sample (and is omitted once the stall leaves no
     * received bytes inside the 4 s window or pushes the estimate past one hour). A value earlier
     * than the last sample is ignored.
     */
    public synchronized long etaSeconds(long total, long nowElapsedMs) {
      if (count < 1 || total <= 0L) return -1L;
      int last = count - 1;
      long dNow = done[last];
      long eNow = Math.max(elapsed[last], nowElapsedMs);
      if (dNow <= 0L || dNow >= total) return -1L;
      int first = last;
      while (first > 0 && eNow - elapsed[first - 1] <= ETA_WINDOW_MS) first--;
      while (first > 0 && eNow - elapsed[first] < ETA_MIN_ELAPSED_MS) first--;
      long span = eNow - elapsed[first];
      long bytes = dNow - done[first];
      if (span < ETA_MIN_ELAPSED_MS || bytes <= 0L) return -1L;
      double rate = (double) bytes / (double) span;
      if (!(rate > 0.0) || Double.isNaN(rate) || Double.isInfinite(rate)) return -1L;
      double remainingMs = (double) (total - dNow) / rate;
      if (Double.isNaN(remainingMs) || Double.isInfinite(remainingMs) || remainingMs <= 0.0) return -1L;
      double secs = Math.ceil(remainingMs / 1000.0);
      if (secs > (double) ETA_MAX_SECONDS) return -1L;
      long out = (long) secs;
      return out <= 0L ? 1L : out;
    }

    /** Recent-window remaining-time sentence ({@code 남은 시간 약 2초}) or "". */
    public synchronized String etaText(long total) {
      return etaText(total, count < 1 ? 0L : elapsed[count - 1]);
    }

    /** v0.1.39: remaining-time sentence including the current elapsed time (stall-aware), or "". */
    public synchronized String etaText(long total, long nowElapsedMs) {
      long secs = etaSeconds(total, nowElapsedMs);
      if (secs <= 0L) return "";
      return Lang.f("update_download_eta", String.valueOf(secs));
    }
  }

  /**
   * v0.1.39 (PadFont v1.3.18 · NextStop v0.1.39 parity): the progress body built from the recent
   * 4 s window — {@code 45% · 626 KB / 1.0 MB · 남은 시간 약 2초} when the total is known and the
   * estimate is available, else the decimal size only (chunked responses never show an ETA).
   */
  public static String progressBody(long done, long total, EtaWindow window) {
    String base = AppUpdater.progressText(done, total);
    if (!isDeterminate(total) || window == null) return base;
    String eta = window.etaText(total);
    return eta.isEmpty() ? base : base + " \u00b7 " + eta;
  }

  /** v0.1.39: the same body with the attempt's current elapsed time ({@code nowElapsedMs}) so a stall is reflected. */
  public static String progressBody(long done, long total, EtaWindow window, long nowElapsedMs) {
    String base = AppUpdater.progressText(done, total);
    if (!isDeterminate(total) || window == null) return base;
    String eta = window.etaText(total, nowElapsedMs);
    return eta.isEmpty() ? base : base + " \u00b7 " + eta;
  }

  /**
   * v0.1.39: download elapsed time in ms from two {@link System#nanoTime()} readings (monotonic,
   * so a wall-clock change cannot make the duration negative or huge). A zero/non-positive delta
   * returns 0, a sub-millisecond delta rounds up to 1 ms, and the result is clamped to
   * {@link DownloadHistory#MAX_ELAPSED_MS} (10 minutes — the download budget is 3 minutes). The
   * subtraction stays correct across a nanoTime wrap-around.
   */
  public static long elapsedMs(long startNanos, long endNanos) {
    long delta = endNanos - startNanos;
    if (delta <= 0L) return 0L;
    long ms = delta / 1_000_000L;
    if (ms <= 0L) ms = 1L;
    return Math.min(ms, DownloadHistory.MAX_ELAPSED_MS);
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 parity): TalkBack announcement bucket for the streaming progress row,
   * so the screen does not read out every 64 KB step. With a known total a new bucket starts
   * every 10% (0..10, 100% = 10); without a total the bucket advances once per decimal megabyte
   * (0..64, the APK cap). A negative count counts as 0. The UI updates the live region's
   * contentDescription only when this value changes.
   */
  public static int announceBucket(long done, long total) {
    // v0.1.39 audit (SmoothOS v0.5.6 parity): d is clamped non-negative, a huge done never wraps
    // (percent delegates to AppUpdater.progressPercent's d * 100 overflow guard) and the result
    // stays inside 0..10 with a known total and 0..64 without one.
    long d = Math.max(0L, done);
    if (isDeterminate(total)) {
      int p = percent(d, total);
      if (p < 0) p = 0;
      if (p > 100) p = 100;
      return Math.min(10, p / 10);
    }
    long mb = d / 1_000_000L;
    return (int) Math.max(0L, Math.min(64L, mb));
  }

  /**
   * v0.1.39 (SmoothOS v0.5.6 · PadGuard v0.3.8 parity): compact decimal download size for a
   * response without a Content-Length (a chunked download), so the progress row shows the real
   * received amount instead of a made-up percentage: {@code 0 B}, {@code 999 B}, {@code 621 KB},
   * {@code 1.2 MB}, {@code 1.5 GB}, {@code 2.0 TB}. Below 1 MB the KB value is a whole number
   * (rounded; 999,500 B and up promote to {@code 1.0 MB} instead of printing {@code 1000 KB}),
   * MB and above keep one decimal. Decimal units only (1 KB = 1,000 B, 1 MB = 1,000,000 B); a
   * negative count (unknown) reads as {@code 0 B} so the card never shows a negative size.
   */
  public static String size(long bytes) {
    long b = Math.max(0L, bytes);
    if (b < 1_000L) return b + " B";
    if (b < 1_000_000L) {
      long kb = Math.round(b / 1000.0);
      if (kb < 1000L) return kb + " KB";
    }
    double v = b / 1_000_000.0;
    final String[] units = {"MB", "GB", "TB"};
    int u = 0;
    while (u < units.length - 1 && Math.round(v * 10.0) >= 10_000L) {
      v /= 1000.0;
      ++u;
    }
    return String.format(Locale.ROOT, "%.1f %s", v, units[u]);
  }
}
