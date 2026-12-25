// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — one in-flight background task whose completion callback can be handed over to a
// recreated screen. Pure Java (no Android imports) so the desktop JVM tests can prove the race.
package dev.warage.padremote;

/**
 * A single-flight slot for a background task that posts its result to the main thread (v1.1.7).
 *
 * <p>Why: the in-app update download runs on a worker thread and reports back on the main thread.
 * When the screen is recreated while the task runs (system dark-mode flip in Auto theme, low
 * memory, "don't keep activities"), the old instance's callback belongs to a destroyed activity
 * and its posted result is dropped. The recreated instance must be able to take the completion
 * callback over — including in the window after the background task finished and before its
 * main-thread runnable ran. If the slot were cleared the moment the background work ended, an
 * adopter in that window would find it idle and the result would still go to the dead callback.
 *
 * <p>Lifecycle: {@code IDLE -> RUNNING (begin) -> DELIVERING (complete) -> IDLE (take)}.
 * {@link #adopt} works in both RUNNING and DELIVERING; {@link #take} is called on the main thread
 * when the posted delivery runs and returns whichever callback is current at that moment.
 */
public final class SingleFlight<T> {
  private static final int IDLE = 0;
  private static final int RUNNING = 1;
  private static final int DELIVERING = 2;

  private int state = IDLE;
  private T callback;

  /** Starts a flight with {@code cb}; false when one is already active (adopt instead). */
  public synchronized boolean begin(T cb) {
    if (state != IDLE) return false;
    state = RUNNING;
    callback = cb;
    return true;
  }

  /**
   * Hands the completion callback over to a newer screen. Works while the task runs and while its
   * finished result waits for the main thread. False when nothing is active.
   */
  public synchronized boolean adopt(T cb) {
    if (state == IDLE) return false;
    callback = cb;
    return true;
  }

  /** True from {@link #begin} until {@link #take} (the recreated screen shows its busy state). */
  public synchronized boolean isBusy() {
    return state != IDLE;
  }

  /** True after the background work finished and before the main-thread delivery took it. */
  public synchronized boolean isDelivering() {
    return state == DELIVERING;
  }

  /** Background work finished and its result is about to be posted; still adoptable. */
  public synchronized boolean complete() {
    if (state != RUNNING) return false;
    state = DELIVERING;
    return true;
  }

  /** The current callback without ending the flight (nil when idle); for progress posts. */
  public synchronized T peek() {
    return state == IDLE ? null : callback;
  }

  /** Main-thread delivery: ends the flight and returns the callback current right now. */
  public synchronized T take() {
    if (state == IDLE) return null;
    T cb = callback;
    state = IDLE;
    callback = null;
    return cb;
  }

  /**
   * v0.0.8: drops the stored callback while the flight stays active. A screen destroyed for good
   * (not recreated) calls this so a long download / check no longer keeps the destroyed activity
   * reachable; a recreated screen can still {@link #adopt} a fresh callback before delivery.
   */
  public synchronized void forget() {
    callback = null;
  }

  /** Forgets any active flight (nothing is delivered). */
  public synchronized void reset() {
    state = IDLE;
    callback = null;
  }
}
