// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.28 — one total wall-clock budget (16 s) for a release check and the per-hop
// remaining-budget rule (pure Java, no Android imports).
package dev.warage.padremote;

/**
 * v0.1.28 (SmoothOS v0.4.8 · PayCal v0.5.4 cross-patch): the <b>total wall-clock budget</b> of one
 * update check in one place.
 *
 * <p>Why: {@link AppUpdater#fetchLatest()} used to try the API path (up to 5 hops × 8 s
 * connect/read) and then the web fallback path (up to 5 hops × 8 s), so on an unresponsive
 * network one check could take about 80 seconds. {@link AppUpdater#TIMEOUT_MS} was the limit for
 * one hop only. Now a check sets one deadline — {@link #deadline(long)} = start +
 * {@link #TOTAL_MS} (16 s) — and passes it to {@link AppUpdater}; every hop takes
 * {@link #hopTimeoutMs(int, long)} = {@code min(configured, remaining)} as its connect/read
 * timeout and stops with {@code timeout} before opening a connection once the budget is gone.
 * Reading a response body also checks the deadline between reads (slow drip responses).
 *
 * <p>The check slot ({@link SingleFlight}) holds a <b>single</b> completion callback: a newer
 * caller replaces the previous one ({@link #MAX_QUEUED_CALLBACKS} = 1) — no callback chain or
 * queue builds up from repeated taps or screen recreations. Pure Java so the desktop JVM tests
 * pin every boundary.
 */
public final class UpdateCheck {
  private UpdateCheck() {}

  /**
   * v0.1.28: total time budget (ms) for one check — the API attempt plus the web fallback. The
   * same constant on Android and the desktop JVM, so the tests pin this exact value.
   */
  public static final int TOTAL_MS = 16000;

  /**
   * v0.1.28: number of completion callbacks the check slot can hold at once.
   * {@link SingleFlight#adopt(Object)} replaces the previous callback with the new one, so the
   * bound is 1 (no callback chain, no queue).
   */
  public static final int MAX_QUEUED_CALLBACKS = 1;

  /**
   * v0.1.28: deadline (nanoseconds, {@code System.nanoTime} base) {@link #TOTAL_MS} after
   * {@code startNanos}. An addition overflow saturates at {@link Long#MAX_VALUE}.
   */
  public static long deadline(long startNanos) {
    final long add = TOTAL_MS * 1_000_000L;
    return startNanos > Long.MAX_VALUE - add ? Long.MAX_VALUE : startNanos + add;
  }

  /**
   * v0.1.28: milliseconds left until the deadline. 0 when the deadline has passed (never
   * negative). A {@link Long#MAX_VALUE} deadline means no limit and returns a very large value
   * (the no-limit test seam).
   */
  public static long remainingMs(long deadlineNanos, long nowNanos) {
    if (deadlineNanos == Long.MAX_VALUE) return Long.MAX_VALUE / 4;
    if (nowNanos >= deadlineNanos) return 0L;
    final long left = deadlineNanos - nowNanos;
    if (left < 0L) return Long.MAX_VALUE / 4; // subtraction overflow(now very small) — budget remains
    return left / 1_000_000L;
  }

  /** v0.1.28: when no budget remains the check must not continue. */
  public static boolean expired(long deadlineNanos, long nowNanos) {
    return remainingMs(deadlineNanos, nowNanos) <= 0L;
  }

  /**
   * v0.1.28: connect/read timeout (ms) for one hop — the smaller of the configured value and the
   * remaining budget.
   *
   * <p>Returns 0 when no budget remains. The caller must NOT open a connection on 0:
   * {@code HttpURLConnection.setConnectTimeout(0)} means <b>wait forever</b>, so passing 0
   * through would throw the budget away.
   */
  public static int hopTimeoutMs(int configuredMs, long remainingMs) {
    if (remainingMs <= 0L) return 0;
    final long cap = configuredMs <= 0 ? remainingMs : Math.min((long) configuredMs, remainingMs);
    if (cap <= 0L) return 0;
    return cap > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) cap;
  }
}
