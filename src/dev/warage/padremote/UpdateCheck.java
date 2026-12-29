// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.30 — one total wall-clock budget (16 s) for a release check, the 3-minute
// download budget and the per-hop remaining-budget rule (pure Java, no Android imports).
package dev.warage.padremote;

/**
 * v0.1.30 (SmoothOS v0.4.8 · PayCal v0.5.4 cross-patch): the <b>total wall-clock budget</b> of one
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
   * v0.1.30: total time budget (ms) for one check — the API attempt plus the web fallback. The
   * same constant on Android and the desktop JVM, so the tests pin this exact value.
   */
  public static final int TOTAL_MS = 16000;

  /**
   * v0.1.30: number of completion callbacks the check slot can hold at once.
   * {@link SingleFlight#adopt(Object)} replaces the previous callback with the new one, so the
   * bound is 1 (no callback chain, no queue).
   */
  public static final int MAX_QUEUED_CALLBACKS = 1;

  /**
   * v0.1.30: deadline (nanoseconds, {@code System.nanoTime} base) {@link #TOTAL_MS} after
   * {@code startNanos}. An addition overflow saturates at {@link Long#MAX_VALUE}.
   */
  public static long deadline(long startNanos) {
    final long add = TOTAL_MS * 1_000_000L;
    return startNanos > Long.MAX_VALUE - add ? Long.MAX_VALUE : startNanos + add;
  }

  /**
   * v0.1.30: milliseconds left until the deadline. 0 when the deadline has passed (never
   * negative). A {@link Long#MAX_VALUE} deadline means no limit and returns a very large value
   * (the no-limit test seam). v0.1.30 cross-patch (PayCal v0.5.6 · PadFont v1.3.9 · PadGuard
   * v0.3.3): {@code System.nanoTime()} can start below zero, so the subtraction itself can
   * overflow negative while {@code deadline > now} — that means budget remains, not zero.
   */
  public static long remainingMs(long deadlineNanos, long nowNanos) {
    if (deadlineNanos == Long.MAX_VALUE) return Long.MAX_VALUE / 4;
    final long left = deadlineNanos - nowNanos;
    if (left <= 0L) {
      // deadline > now but the subtraction overflowed negative → budget remains.
      if (deadlineNanos > nowNanos) return Long.MAX_VALUE / 4;
      return 0L;
    }
    return left / 1_000_000L;
  }

  /**
   * v0.1.30: when no budget remains the check must not continue.
   *
   * <p>v0.1.30 audit: judged in <b>nanoseconds</b>, not whole milliseconds. Before, one nanosecond
   * before the deadline made {@link #remainingMs} return 0 and {@code expired} said true — a hop
   * was refused with a hair of budget still left. Overflow of the subtraction is treated as
   * budget remaining (the same rule as {@link #remainingMs}).
   */
  public static boolean expired(long deadlineNanos, long nowNanos) {
    if (deadlineNanos == Long.MAX_VALUE) return false;
    final long left = deadlineNanos - nowNanos;
    if (left > 0L) return false;
    if (left == 0L) return true;
    // left < 0: genuinely past, or subtraction overflow (deadline > now = budget still left).
    return !(deadlineNanos > nowNanos);
  }

  /**
   * v0.1.30: connect/read timeout (ms) for one hop — the smaller of the configured value and the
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
