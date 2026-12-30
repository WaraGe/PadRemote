// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Android glue for the in-app updater (v1.0.0): SharedPreferences state, the background check
 * and download (delegated to the pure-Java {@link AppUpdater}), writing the verified APK into
 * {@code cache/updates/}, and opening the system install screen through {@link UpdateProvider}.
 *
 * <p>Release checks ({@code CHECK_NET}) and downloads ({@code NET}) each run on their own single
 * background thread (v1.1.7: separate queues, so a check never waits behind a download); every
 * callback is posted back
 * to the main thread.
 */
final class UpdateCenter {
  private UpdateCenter() {}

  static final String PREFS = "update";
  static final String KEY_LAST_CHECK = "last_check_ms";
  static final String KEY_LATEST_VERSION = "latest_version";
  static final String KEY_LATEST_NAME = "latest_name";
  static final String KEY_LATEST_BODY = "latest_body";
  static final String KEY_LATEST_URL = "latest_html_url";
  /** v0.1.20: APK asset size (bytes) recorded by the last successful release check (0 = unknown). */
  static final String KEY_LATEST_SIZE = "latest_apk_size";
  static final String KEY_AVAILABLE = "available";
  static final String KEY_LAST_ERROR = "last_error";
  /** Whether the last check succeeded: a failed check retries after FAILED_RETRY_MS, not a day. */
  static final String KEY_LAST_OK = "last_ok";
  /** [나중에] snoozes the automatic prompt for the same version for SNOOZE_MS (not forever). */
  static final String KEY_SNOOZE_VERSION = "snooze_version";
  static final String KEY_SNOOZE_UNTIL = "snooze_until_ms";
  static final String KEY_PENDING_APK = "pending_apk";
  static final String KEY_PENDING_SHA = "pending_sha";
  /** True while the user is in the "Install unknown apps" settings screen for the pending APK. */
  static final String KEY_WAIT_INSTALL = "waiting_install_permission";
  /** v0.1.21: whether the update card's long release notes are expanded (kept across re-render). */
  static final String KEY_NOTES_OPEN = "update_notes_open";
  /** v0.1.22: whether the pending APK's full SHA-256 is expanded (default shows the short 8…6 form). */
  static final String KEY_SHA_OPEN = "update_sha_open";
  /** v0.1.30: the last three update-check results (success/failure, time, reason) as JSON. */
  static final String KEY_CHECK_HISTORY = "check_history";
  /** v0.1.30: the version whose release-notes expand state belongs to (pref hygiene). */
  static final String KEY_NOTES_VERSION = "update_notes_version";
  /** v0.1.30: the pending APK file the SHA-256 expand state belongs to (pref hygiene). */
  static final String KEY_SHA_APK = "update_sha_apk";
  /** v0.1.30: time of the last successful update check (0 = never); stays when the history is cleared. */
  static final String KEY_LAST_SUCCESS_MS = "last_success_check_ms";
  /**
   * v0.1.31: the last [다운로드 취소] elapsed time in milliseconds (0 = none / unknown) — shown as
   * a diagnostics line and appended to the cancel notice.
   */
  static final String KEY_LAST_CANCEL_MS = "last_cancel_ms";
  /** v0.1.39: the recent three update-download outcomes (DownloadHistory JSON, newest first). */
  static final String KEY_DOWNLOAD_HISTORY = "download_history";
  /** v0.1.39 (PadCTS v1.3.17 · SmoothOS v0.5.2 parity): selected download-history filter chip (all/success/failure). */
  static final String KEY_DL_HISTORY_FILTER = "download_history_filter";
  /** v0.1.30 (PadCTS v1.3.9 cross-patch): selected check-history filter chip (all/success/failure). */
  static final String KEY_HISTORY_FILTER = "update_history_filter";
  /**
   * v0.1.30: pre-rename key names kept in the same "update" prefs file before v0.1.31
   * (notes_open / sha_open / notes_version / sha_apk / update_history_open — the v0.1.30 inline
   * history-detail toggle, replaced in v0.1.31 by the collapsible history + failure-detail dialog
   * whose open state lives in ui prefs open.update_history) — removed during hygiene so a renamed
   * or retired key never leaves an orphaned value behind.
   */
  static final String[] LEGACY_TOGGLE_KEYS = {
    "notes_open", "sha_open", "notes_version", "sha_apk", "update_history_open"
  };

  /** Result of comparing the installed app's signer with a downloaded APK (v1.1.1). */
  static final int SIGNER_UNKNOWN = 0;
  static final int SIGNER_MATCH = 1;
  static final int SIGNER_MISMATCH = 2;

  private static final ExecutorService NET = Executors.newSingleThreadExecutor();
  /**
   * v1.1.7: release checks get their own single thread. Checks and downloads used to share
   * {@link #NET}, so a release check submitted while a download was queued/running waited behind
   * the whole APK transfer (and vice versa).
   */
  private static final ExecutorService CHECK_NET = Executors.newSingleThreadExecutor();
  private static final Handler MAIN = new Handler(Looper.getMainLooper());

  /**
   * v1.1.5/v1.1.7: one download at a time can be in flight. A screen recreated while it runs (system
   * recreation, "don't keep activities" in the background, low-memory recreate) takes the
   * completion callback over with {@link #adoptDownload}, so the finished pending APK shows on
   * the recreated screen right away instead of waiting for its next manual refresh. The slot
   * stays adoptable until the result is delivered on the main thread (SingleFlight DELIVERING),
   * so an adoption in the window between the end of the background work and that delivery is no
   * longer lost to the destroyed activity's callback.
   */
  private static final SingleFlight<DownloadCallback> DOWNLOAD = new SingleFlight<>();
  /**
   * v1.1.6/v1.1.7: one release check at a time, with the same callback handover as the download. A
   * screen recreated while a manual check ran used to lose the busy state, the guard and the
   * result (dialog / error) because the result was posted to the destroyed activity's callback.
   */
  private static final Object CHECK_LOCK = new Object();

  private static final SingleFlight<CheckCallback> CHECK = new SingleFlight<>();
  /** True when the in-flight check came from a screen that showed the busy state (manual). */
  private static boolean checkAdoptable;
  /**
   * v0.1.30: the thread running the in-flight update download; [다운로드 취소] interrupts it so
   * the retry pause wakes at once, the body loop stops at the next chunk (and no further hop
   * opens) and only a regular .part is removed. Cleared in the worker's finally, together with
   * the pooled thread's interrupt flag (Thread.interrupted()).
   */
  private static volatile Thread downloadThread;
  /**
   * v0.1.30 audit (NextStop v0.1.31 parity): a cancel that arrives before the worker thread has
   * even started (the pool was busy) is remembered here and applied as a self-interrupt when the
   * worker wakes up. Reset when a new download begins and when the owning worker finishes.
   */
  private static volatile boolean downloadCancelRequested;
  /**
   * v0.1.31: true from [다운로드 취소] until the worker finishes — the update card's busy row and
   * the cancel button show "취소하는 중…" and late progress/retry callbacks are ignored instead
   * of overwriting it (and a recreated screen restores the same state through
   * {@link #isDownloadCancelling()}).
   */
  private static volatile boolean downloadCanceling;
  /** v0.1.31: monotonic ({@code System.nanoTime}) reading when cancel was requested, for elapsed ms. */
  private static volatile long cancelRequestedNanos;
  /** v0.1.31: the last cancel's elapsed ms in this process (kept in memory next to the pref). */
  private static volatile long lastCancelElapsedMs;
  /** v0.1.31: true once a cancel elapsed was recorded in this process (a 0 ms value still wins). */
  private static volatile boolean lastCancelRecorded;

  /**
   * v0.1.39 (PayCal v0.5.9 · SmoothOS v0.5.4 parity): immutable download-progress snapshot — the
   * worker replaces the whole reference, the UI reads it. One volatile reference means a screen
   * never sees a mixed state like retry=1 with the previous try's byte count; after a screen
   * recreation the last percent and retry number are read from here instead of freezing.
   */
  private static final class DownloadProgress {
    final long done;
    final long total;
    final int retry;
    final int retryMax;

    DownloadProgress(long done, long total, int retry, int retryMax) {
      this.done = done;
      this.total = total;
      this.retry = retry;
      this.retryMax = retryMax;
    }
  }

  private static volatile DownloadProgress downloadProgress =
      new DownloadProgress(0L, -1L, 0, 0);
  /**
   * v0.1.39 (PadCTS v1.3.18 · PayCal v0.6.2 parity): monotonic start of the current transfer for
   * the average-speed remaining-time estimate. Reset when a download starts and whenever progress
   * restarts from 0 (retry), so a retry pause is never counted as transfer time.
   */
  private static volatile long downloadStartedNanos = 0L;
  /**
   * v0.1.39 (PayCal v0.6.3 · PadCTS v1.3.19 parity): SHA-256 match results of the waiting APK,
   * keyed by path · size · modified time · expected digest — the card calls pendingApk several
   * times per render, so the whole APK is hashed once instead of on every call. Cleared when a
   * download is committed, the pending entry is cleared, or the file is deleted.
   */
  private static final AppUpdater.ShaMatchCache pendingShaCache = new AppUpdater.ShaMatchCache();
  /**
   * v0.1.39 (PadCTS v1.3.20 · PadFont v1.3.17 · PayCal v0.6.4 parity): the waiting APK's signing
   * key fingerprint and match state against the installed app, keyed by path · size · modified
   * time — the update card asks for both on every render, so PackageManager parses the archive
   * once per file instead of on every call. Cleared together with {@link #pendingShaCache}.
   */
  private static final AppUpdater.SignerCache pendingSignerCache = new AppUpdater.SignerCache();
  /**
   * v0.1.39 (PadFont v1.3.18 parity): the waiting APK's manifest metadata (version name · version
   * code · minSdk · decimal size), keyed by path · size · modified time. The same single archive
   * read that fills {@link #pendingSignerCache} also fills this cache, so a card re-render no
   * longer parses the archive again. Cleared together with {@link #pendingShaCache}.
   */
  private static final AppUpdater.PendingMetaCache pendingMetaCache =
      new AppUpdater.PendingMetaCache();
  /**
   * v0.1.40 (PayCal v0.6.7 · PadFont v1.3.20 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 대기 APK의
   * 설치 호환성 필드(패키지명·서명 이력 지문·버전 코드) 캐시 — 카드가 이미 읽은 한 번의 아카이브
   * 읽기({@link #readPendingArchive})를 설치 직전 호환성 검사({@link #pendingInstallArchive})가 다시
   * 읽지 않고 나눠 쓴다. 서명·메타 캐시와 함께 비운다.
   */
  private static final AppUpdater.InstallArchiveCache pendingInstallCache =
      new AppUpdater.InstallArchiveCache();
  /**
   * v0.1.39 (PadGuard v0.3.11 · PadFont v1.3.18 · NextStop v0.1.39 parity): (elapsed ms, received
   * bytes) samples of the recent 4 s window used for the remaining-time estimate. The download
   * worker adds samples and the UI thread reads the estimate; both hold no lock in common — the
   * window itself is synchronized. Reset when a download starts, on a retry start, when progress
   * restarts from 0 and when the download finishes.
   */
  private static final UpdateProgress.EtaWindow dlEtaWindow = new UpdateProgress.EtaWindow();
  /**
   * v0.1.39: progress / retry listeners of the screen that currently owns the download (the
   * original screen at start, the recreated screen after {@link #adoptDownload}), so throttled
   * updates keep reaching the live screen after a recreation.
   */
  private static volatile ProgressCallback activeProgress;
  private static volatile RetryCallback activeRetry;
  /**
   * v0.1.39 audit: serialises [다운로드 취소] against the worker's completion so a cancel that
   * loses the race to a finished download never leaves {@code downloadCanceling} stuck true.
   */
  private static final Object CANCEL_LOCK = new Object();
  /**
   * v0.1.39: guards the download-history pref read-modify-write (worker append vs. main-thread
   * clear) so a clear can never be undone by a concurrent append or lose a record.
   */
  private static final Object DOWNLOAD_HISTORY_LOCK = new Object();
  /**
   * v0.1.39 audit (PayCal v0.6.5 · PadGuard v0.3.12 parity): the check history is also a
   * read-modify-write — the check worker appends its outcome on its own thread while the main
   * thread can clear the history ([기록 비우기] on the card or the [기록 요약] shortcut). Both
   * sides hold this lock so a clear can never be undone by a concurrent append that read the
   * older list before it.
   */
  private static final Object CHECK_HISTORY_LOCK = new Object();
  /**
   * v0.1.39 (PayCal v0.6.6 · SmoothOS v0.6.1 parity): the raw JSON and record count of the last
   * [기록 비우기] — kept in memory only, written back once by undoClearCheckHistory /
   * undoClearDownloadHistory and never over a record that arrived in the meantime.
   */
  private static String lastClearedCheckRaw = "";
  private static int lastClearedCheckCount = 0;
  private static String lastClearedDownloadRaw = "";
  private static int lastClearedDownloadCount = 0;

  interface CheckCallback {
    /** Called on the main thread. {@code release} is null when the check failed. */
    void onChecked(boolean ok, AppUpdater.ReleaseInfo release, boolean newer, String error);
  }

  interface DownloadCallback {
    /** Called on the main thread; {@code ok} false means failure with a localized reason key. */
    void onDownloaded(
        boolean ok, String fileName, String sha256, String reasonKey, String detail);
  }

  /** v0.1.10: download progress callback ({@code total} is -1 when Content-Length is unknown); posted to the main thread. */
  interface ProgressCallback {
    void onProgress(long done, long total);
  }

  /**
   * v0.1.30: retry progress callback — retry 1..totalRetries ("다시 시도 1/2"), posted to the
   * main thread before each retry pause.
   */
  interface RetryCallback {
    void onRetry(int retry, int totalRetries);
  }

  /**
   * v0.1.31: [다운로드 취소] — interrupts the download worker thread (no-op when idle or when the
   * finished result is already being delivered). Returns true when the cancel was requested. The
   * cancel state ({@link #isDownloadCancelling()}) stays true until the worker finishes so the
   * card cannot slip back to a percentage ("취소하는 중…" stays frozen).
   */
  static boolean cancelDownload() {
    if (!DOWNLOAD.isBusy() || DOWNLOAD.isDelivering()) return false;
    // v0.1.39 audit: re-check under the cancel lock — deliver() clears the flags and completes
    // the flight under the same lock, so a cancel arriving right as the worker finishes either
    // wins (the result is handled as CANCEL_TOO_LATE) or is refused without a stale flag.
    synchronized (CANCEL_LOCK) {
      return cancelLocked();
    }
  }

  private static boolean cancelLocked() {
    if (!DOWNLOAD.isBusy() || DOWNLOAD.isDelivering()) return false;
    if (!downloadCancelRequested) cancelRequestedNanos = System.nanoTime();
    // v0.1.30 audit: remember the cancel even before the worker thread has started.
    downloadCancelRequested = true;
    downloadCanceling = true;
    final Thread t = downloadThread;
    if (t != null) t.interrupt();
    return true;
  }

  /** v0.1.31: true from [다운로드 취소] until the worker finishes — progress stays frozen. */
  static boolean isDownloadCancelling() {
    return downloadCanceling;
  }

  /**
   * v0.1.31: records how long the cancel took (monotonic clock, 0 for backwards/past an hour) in
   * memory and in the "update" prefs (guarded — a damaged prefs store never throws).
   */
  static void recordCancelElapsed(Context app, long startNanos, long endNanos) {
    long ms = UpdateHistory.elapsedSince(startNanos, endNanos);
    lastCancelElapsedMs = ms;
    lastCancelRecorded = true;
    if (app == null) return;
    try {
      prefs(app).edit().putLong(KEY_LAST_CANCEL_MS, ms).apply();
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.31: the last cancel's elapsed ms — this process's record first, else the stored value. */
  static long lastCancelMs(Context c) {
    if (lastCancelRecorded) return UpdateHistory.cleanCancelMs(lastCancelElapsedMs);
    return UpdateHistory.cleanCancelMs(state(c).getLong(KEY_LAST_CANCEL_MS, 0L));
  }

  // ---------------------------------------------------------------- v0.1.39 progress snapshot

  /** v0.1.39: a new download starts at 0 bytes, unknown total, retry 0. v0.1.39: clears the 4 s ETA window. */
  static void resetDownloadProgress() {
    downloadProgress = new DownloadProgress(0L, -1L, 0, 0);
    downloadStartedNanos = System.nanoTime();
    dlEtaWindow.reset();
  }

  /** v0.1.39: records the bytes received so far (keeps the current retry counters). */
  static void noteDownloadProgress(long done, long total) {
    DownloadProgress p = downloadProgress;
    long d = Math.max(0L, done);
    long t = total > 0L ? total : -1L;
    // v0.1.39: a progress restart (first bytes of a try, retry reset) restarts the ETA clock.
    // v0.1.39: the recent 4 s window is cleared and fed (received bytes, elapsed ms) samples.
    if (d <= 0L) {
      downloadStartedNanos = System.nanoTime();
      dlEtaWindow.reset();
    } else {
      long start = downloadStartedNanos;
      if (start != 0L) dlEtaWindow.add(d, UpdateProgress.elapsedMs(start, System.nanoTime()));
    }
    downloadProgress = new DownloadProgress(d, t, p.retry, p.retryMax);
  }

  /** v0.1.39: starts a retry attempt — zeroes the byte progress and remembers retry/max. */
  static void noteDownloadRetry(int retry, int totalRetries) {
    int tries = Math.max(1, totalRetries);
    int r = Math.max(1, Math.min(retry, tries));
    // v0.1.39: the retry attempt starts its own ETA clock and window (PadGuard v0.3.11 parity).
    downloadStartedNanos = System.nanoTime();
    dlEtaWindow.reset();
    downloadProgress = new DownloadProgress(0L, -1L, r, tries);
  }

  /**
   * v0.1.39: the UPDATE card's progress line from the immutable snapshot — cancelling sentence
   * first, otherwise {@code 다시 시도 1/2 · 45% · 0.6 / 1.4 MB} (empty before any byte/total is
   * known). A recreated screen reads the same value so the progress continues.
   * v0.1.39: the remaining time comes from the recent 4 s window ({@link UpdateProgress.EtaWindow})
   * with the current elapsed time passed in, so a stall grows the estimate instead of freezing it
   * (PadGuard v0.3.11 · PadFont v1.3.18 · NextStop v0.1.39 parity).
   */
  static String downloadProgressText() {
    DownloadProgress p = downloadProgress;
    if (downloadCanceling) return UpdateHistory.cancelLine();
    long elapsedMs = 0L;
    long start = downloadStartedNanos;
    if (start != 0L) elapsedMs = UpdateProgress.elapsedMs(start, System.nanoTime());
    String body;
    if (UpdateProgress.isDeterminate(p.total) || p.done > 0L) {
      body = UpdateProgress.progressBody(p.done, p.total, dlEtaWindow, elapsedMs);
    } else {
      return "";
    }
    if (p.retry > 0) {
      int tries = Math.max(1, p.retryMax);
      int r = Math.min(p.retry, tries);
      return Lang.f("update_download_retry_prefix", r, tries, body);
    }
    return body;
  }

  /**
   * v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 parity): state of the horizontal progress bar —
   * 0..100 with a known total, -1 ({@link UpdateProgress#BAR_INDETERMINATE}) while the total is
   * unknown, -2 ({@link UpdateProgress#BAR_HIDDEN}) when idle or canceling.
   */
  static int downloadProgressBarState(boolean active) {
    DownloadProgress p = downloadProgress;
    return UpdateProgress.barState(active, downloadCanceling, p.done, p.total);
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 parity): TalkBack announcement bucket of the current progress
   * snapshot — 10% steps with a known total, 1 MB steps without one ({@link
   * UpdateProgress#announceBucket}). The progress row updates its contentDescription only when
   * this number changes, so TalkBack does not read out every 64 KB step while the visible line
   * keeps updating.
   */
  static int downloadAnnounceBucket() {
    DownloadProgress p = downloadProgress;
    return UpdateProgress.announceBucket(p.done, p.total);
  }

  /**
   * v0.1.39: the progress / retry listeners of the screen that owns the download now (called at
   * start and again by a recreated screen that adopted the in-flight download).
   */
  static void setDownloadProgressCallbacks(ProgressCallback progress, RetryCallback retry) {
    activeProgress = progress;
    activeRetry = retry;
  }

  /** v0.1.39: the recent download outcomes (success · canceled · failed — time · ms · file · reason), newest first, at most 3. */
  static List<DownloadHistory.Record> downloadHistory(Context c) {
    return DownloadHistory.parse(state(c).getString(KEY_DOWNLOAD_HISTORY, ""));
  }

  /**
   * v0.1.39: removes only the stored download history (pending APK / check history / cancel ms
   * stay). Holds {@link #DOWNLOAD_HISTORY_LOCK} so a worker append cannot race the clear.
   * v0.1.39: the download filter chip goes back to 전체 together with the cleared records.
   * v0.1.39: returns how many records were removed and keeps the raw JSON in memory for one
   * [되돌리기].
   */
  static int clearDownloadHistory(Context c) {
    try {
      synchronized (DOWNLOAD_HISTORY_LOCK) {
        SafePrefs snap = state(c);
        String before = snap.getString(KEY_DOWNLOAD_HISTORY, "");
        int n = DownloadHistory.parse(before).size();
        lastClearedDownloadRaw = before;
        lastClearedDownloadCount = n;
        SharedPreferences.Editor ed = prefs(c).edit();
        boolean changed = false;
        if (snap.contains(KEY_DOWNLOAD_HISTORY)) {
          ed.remove(KEY_DOWNLOAD_HISTORY);
          changed = true;
        }
        if (snap.contains(KEY_DL_HISTORY_FILTER)) {
          ed.remove(KEY_DL_HISTORY_FILTER);
          changed = true;
        }
        if (changed) ed.apply();
        return n;
      }
    } catch (RuntimeException ignored) {
      return 0;
    }
  }

  /**
   * v0.1.39 (PayCal v0.6.6 · SmoothOS v0.6.1 parity): restores the download history cleared a
   * moment ago — once only, and never over a record written in the meantime (false then).
   */
  static boolean undoClearDownloadHistory(Context c) {
    if (c == null) return false;
    synchronized (DOWNLOAD_HISTORY_LOCK) {
      String stash = lastClearedDownloadRaw;
      int count = lastClearedDownloadCount;
      lastClearedDownloadRaw = "";
      lastClearedDownloadCount = 0;
      if (stash == null || stash.isEmpty()) return false;
      try {
        // v0.1.43 audit (PadGuard v0.3.16 · SmoothOS v0.6.4 parity): the same rule as canUndo —
        // only a real new download record blocks the undo (an empty "[]" or damaged value does not).
        if (!DownloadHistory.canUndo(stash, count, state(c).getString(KEY_DOWNLOAD_HISTORY, ""))) {
          return false;
        }
        prefs(c).edit().putString(KEY_DOWNLOAD_HISTORY, stash).apply();
        return true;
      } catch (RuntimeException ignored) {
        return false;
      }
    }
  }

  /** v0.1.39: how many download records the last [기록 비우기] removed (0 when none). */
  static int clearedDownloadHistoryCount() {
    return lastClearedDownloadCount;
  }

  /**
   * v0.1.41 (PadGuard v0.3.14 pattern): true when a recreated screen may re-show the download
   * [되돌리기] confirmation — the stash still holds records, its count is positive and no new
   * download record has filled the history in between (checked under the same lock as undo).
   */
  static boolean canUndoDownloadHistory(Context c) {
    if (c == null) return false;
    return underLock(
        DOWNLOAD_HISTORY_LOCK,
        () ->
            DownloadHistory.canUndo(
                lastClearedDownloadRaw,
                lastClearedDownloadCount,
                state(c).getString(KEY_DOWNLOAD_HISTORY, "")));
  }

  /** v0.1.41: runs a lock-guarded yes/no check without throwing out of a render or dialog path. */
  private static boolean underLock(Object lock, java.util.concurrent.Callable<Boolean> body) {
    synchronized (lock) {
      try {
        Boolean ok = body.call();
        return ok != null && ok.booleanValue();
      } catch (Exception ignored) {
        return false;
      }
    }
  }

  /**
   * v0.1.39 (PadCTS v1.3.17 · SmoothOS v0.5.2 parity): the selected download-history filter
   * chip kept across rotation, theme/language changes and process recreation (전체 default). A
   * missing or damaged value reads as 전체. v0.1.39: a failure-class filter whose records have
   * rotated out of the recent three falls back to 전체 and the stored value is reset, so a new
   * record is never hidden behind a chip picked for an older list.
   */
  static String downloadFilter(Context c) {
    String saved = DownloadHistory.normalizeFilter(state(c).getString(KEY_DL_HISTORY_FILTER, ""));
    String effective = DownloadHistory.effectiveFilter(saved, downloadHistory(c));
    if (!effective.equals(saved)) setDownloadFilter(c, effective);
    return effective;
  }

  /** v0.1.39: stores the selected download filter chip; 전체 removes the key instead of writing it. */
  static void setDownloadFilter(Context c, String filter) {
    String f = DownloadHistory.normalizeFilter(filter);
    try {
      SharedPreferences.Editor ed = prefs(c).edit();
      if (DownloadHistory.FILTER_ALL.equals(f)) {
        if (state(c).contains(KEY_DL_HISTORY_FILTER)) {
          ed.remove(KEY_DL_HISTORY_FILTER);
          ed.apply();
        }
        return;
      }
      ed.putString(KEY_DL_HISTORY_FILTER, f).apply();
    } catch (RuntimeException ignored) {
    }
  }

  /**
   * v0.1.39: appends one finished download outcome to the three-record history. Called on the
   * worker BEFORE the result is delivered, so the record exists even when a recreated screen
   * adopted the callback; the read-modify-write holds {@link #DOWNLOAD_HISTORY_LOCK}. A damaged
   * prefs store never turns the already-decided result into a failure.
   */
  private static void recordDownloadOutcome(
      Context app,
      boolean ok,
      String file,
      String reasonKey,
      String detail,
      long elapsedMs,
      long finishedAtMs,
      String shaExpected,
      String shaActual) {
    if (app == null) return;
    try {
      synchronized (DOWNLOAD_HISTORY_LOCK) {
        String result = DownloadHistory.resultCode(ok, reasonKey, detail);
        if (result.isEmpty()) return;
        SharedPreferences sp = prefs(app);
        String raw = state(app).getString(KEY_DOWNLOAD_HISTORY, "");
        // v0.1.39: the one finish timestamp and the expected/actual SHA prefixes of a checksum
        // failure are stored together with the outcome (SmoothOS v0.5.5 parity).
        String next =
            DownloadHistory.append(
                raw,
                result,
                finishedAtMs,
                elapsedMs,
                file == null ? "" : file,
                detail == null ? "" : detail,
                shaExpected == null ? "" : shaExpected,
                shaActual == null ? "" : shaActual);
        sp.edit().putString(KEY_DOWNLOAD_HISTORY, next).apply();
      }
    } catch (RuntimeException ignored) {
    }
  }

  /** True while a download+verify is running in this process (v1.1.5). */
  static boolean isDownloadInFlight() {
    return DOWNLOAD.isBusy();
  }

  /**
   * A recreated screen takes over the completion callback of the in-flight download (v1.1.5).
   * Returns false when no download is running, so the caller leaves its busy state alone.
   */
  static boolean adoptDownload(DownloadCallback cb) {
    return DOWNLOAD.adopt(cb);
  }

  /** True while a manual release check is running in this process (v1.1.6). */
  static boolean isCheckInFlight() {
    synchronized (CHECK_LOCK) {
      return CHECK.isBusy() && checkAdoptable;
    }
  }

  /**
   * A recreated screen takes over the completion callback of the in-flight manual check
   * (v1.1.6). Returns false when no adoptable check is running, so the caller leaves its busy
   * state alone. A quiet automatic check keeps its original callback (it showed no busy state).
   */
  static boolean adoptCheck(CheckCallback cb) {
    synchronized (CHECK_LOCK) {
      if (!CHECK.isBusy() || !checkAdoptable) return false;
      return CHECK.adopt(cb);
    }
  }

  private static SharedPreferences prefs(Context c) {
    return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }

  /**
   * v0.1.2: type-safe snapshot of the updater prefs. SharedPreferences.get* throws
   * ClassCastException when a key holds another type (corrupt/edited prefs); getAll() never
   * casts, so a mismatched value simply reads as its default.
   */
  private static SafePrefs state(Context c) {
    try {
      return SafePrefs.of(prefs(c).getAll());
    } catch (RuntimeException e) {
      return SafePrefs.of(null);
    }
  }

  // ---------------------------------------------------------------- state

  static long lastCheckedMs(Context c) {
    // v0.1.30 audit: a damaged / far-future stored time reads as 0 (never checked) instead of
    // printing a bogus date on the card or blocking the automatic check forever.
    return UpdateHistory.cleanAt(state(c).getLong(KEY_LAST_CHECK, 0L));
  }

  /**
   * v0.1.30: time of the last successful update check, or 0 when none is known. The dedicated
   * key survives later failures and [기록 비우기]; a v0.1.30 install without it falls back to the
   * newest successful record in the stored history. A damaged value reads as 0.
   */
  static long lastSuccessMs(Context c) {
    long stored = UpdateHistory.cleanAt(state(c).getLong(KEY_LAST_SUCCESS_MS, 0L));
    if (stored > 0L) return stored;
    return UpdateHistory.lastSuccessMs(checkHistory(c));
  }

  static String latestVersion(Context c) {
    // v0.1.30 (PadCTS v1.3.9 cross-patch): a damaged / tampered stored version must not reach the
    // card or the install button ("새 버전 v<garbage>") — only a valid version token is read, and
    // it is normalized (no leading "v", no surrounding whitespace).
    String v = state(c).getString(KEY_LATEST_VERSION, "");
    return AppUpdater.isVersionToken(v) ? AppUpdater.normalizeVersion(v) : "";
  }

  static String latestName(Context c) {
    return state(c).getString(KEY_LATEST_NAME, "");
  }

  static String latestBody(Context c) {
    return state(c).getString(KEY_LATEST_BODY, "");
  }

  /**
   * v0.1.19 audit: the stored release page URL is re-validated on read, so an old saved value
   * (written before html_url was filtered) can never be handed to a browser either.
   */
  static String latestUrl(Context c) {
    String u = state(c).getString(KEY_LATEST_URL, "");
    return AppUpdater.isAllowedCheckUrl(u) ? u : "";
  }

  /** v0.1.20: APK asset size recorded by the last successful check, or 0 when unknown. */
  static long latestApkSize(Context c) {
    long v = state(c).getLong(KEY_LATEST_SIZE, 0L);
    // v0.1.30 audit: a damaged / absurd stored size is not shown on the card (same cap as assets).
    return (v <= 0L || v > AppUpdater.MAX_ASSET_BYTES) ? 0L : v;
  }

  /** v0.1.21: true while the update card's long release notes are expanded. */
  static boolean notesExpanded(Context c) {
    return state(c).getBoolean(KEY_NOTES_OPEN, false);
  }

  /** v0.1.21: stores the release-notes expand state for the next render. */
  static void setNotesExpanded(Context c, boolean open) {
    putBool(c, KEY_NOTES_OPEN, open);
  }

  /** v0.1.22 (PayCal v0.4.8 / PadCTS v1.3.3 cross-patch): pending APK full SHA-256 collapsed by default. */
  static boolean shaExpanded(Context c) {
    return state(c).getBoolean(KEY_SHA_OPEN, false);
  }

  /** v0.1.22: stores the pending APK SHA-256 expand state (kept across re-render / language change). */
  static void setShaExpanded(Context c, boolean open) {
    putBool(c, KEY_SHA_OPEN, open);
  }

  /** v0.1.30: true while the check-history detail lines are expanded (collapsed by default). */
  /**
   * v0.1.31: the check-history collapse toggle lives in the shared "ui" prefs
   * ({@code open.update_history}, whitelisted in {@link AccordionPrefs}) — the v0.1.30 inline
   * detail expand state in the "update" prefs is retired (dropped through LEGACY_TOGGLE_KEYS).
   */

  /**
   * v0.1.30 (PadCTS v1.3.9 cross-patch): the check-history filter chip kept across rotation,
   * theme/language changes, process recreation and restarts ({@link UpdateHistory#FILTER_ALL}
   * default). v0.1.39: a failure-class filter whose records rotated out of the newest 10 falls
   * back to 전체 (the stored value is cleaned), while a valid choice survives an empty list — a
   * restored class filter waits for the next check.
   */
  static String historyFilter(Context c) {
    cleanCheckFilterPref(c);
    String saved = UpdateHistory.normalizeFilter(state(c).getString(KEY_HISTORY_FILTER, ""));
    String effective = UpdateHistory.effectiveFilter(saved, checkHistory(c));
    if (!effective.equals(saved)) setHistoryFilter(c, effective);
    return effective;
  }

  /**
   * v0.1.39: removes only a damaged / unknown update_history_filter value (a non-string or a value
   * that is not one of the check filter keys). A valid choice — 전체 · 성공 · 실패 · HTTP 403 ·
   * HTTP 5xx · 시간 초과 · 오프라인 · 그 밖의 실패 — survives restarts; [기록 비우기] is the only
   * place that resets the choice to 전체 (clearCheckHistory drops the key).
   */
  /**
   * v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 · PadFont v1.3.21 parity): one start-up pass over
   * the remembered check and download filters ({@code update_history_filter} /
   * {@code download_history_filter}) — an exact valid key stays, a padded value whose trimmed
   * text is a valid key ({@code " http5xx "}) is migrated to the trimmed key once, and a
   * non-String, unknown, empty or over-long value is removed so garbage is never kept. A valid
   * choice survives restarts. Called once from MainActivity.onCreate; returns true when it wrote.
   */
  static boolean cleanUpdateFilterPrefs(Context c) {
    if (c == null) return false;
    try {
      java.util.Map<String, ?> all = prefs(c).getAll();
      if (all == null) return false;
      SharedPreferences.Editor ed = prefs(c).edit();
      boolean write = false;
      if (all.containsKey(KEY_HISTORY_FILTER)) {
        Object raw = all.get(KEY_HISTORY_FILTER);
        String valid = UpdateHistory.migrateStoredFilter(raw);
        if (valid.isEmpty()) {
          ed.remove(KEY_HISTORY_FILTER);
          write = true;
        } else if (!valid.equals(raw)) {
          ed.putString(KEY_HISTORY_FILTER, valid);
          write = true;
        }
      }
      if (all.containsKey(KEY_DL_HISTORY_FILTER)) {
        Object raw = all.get(KEY_DL_HISTORY_FILTER);
        String valid = DownloadHistory.migrateStoredFilter(raw);
        if (valid.isEmpty()) {
          ed.remove(KEY_DL_HISTORY_FILTER);
          write = true;
        } else if (!valid.equals(raw)) {
          ed.putString(KEY_DL_HISTORY_FILTER, valid);
          write = true;
        }
      }
      if (write) ed.apply();
      return write;
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  static boolean cleanCheckFilterPref(Context c) {
    try {
      SafePrefs snap = state(c);
      if (!snap.contains(KEY_HISTORY_FILTER)) return false;
      String raw = snap.getString(KEY_HISTORY_FILTER, "");
      if (!raw.isEmpty() && UpdateHistory.isKnownFilter(raw.trim())) return false;
      prefs(c).edit().remove(KEY_HISTORY_FILTER).apply();
      return true;
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  /**
   * v0.1.30: stores the selected filter chip. 전체 is the default, so it removes the key instead of
   * writing it; a prefs failure never throws.
   */
  static void setHistoryFilter(Context c, String filter) {
    String f = UpdateHistory.normalizeFilter(filter);
    try {
      SharedPreferences.Editor ed = prefs(c).edit();
      if (UpdateHistory.FILTER_ALL.equals(f)) {
        if (state(c).contains(KEY_HISTORY_FILTER)) {
          ed.remove(KEY_HISTORY_FILTER);
          ed.apply();
        }
        return;
      }
      ed.putString(KEY_HISTORY_FILTER, f).apply();
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.30: forgets the filter chip pref (used when the history is cleared or empty). */
  static void clearHistoryFilter(Context c) {
    try {
      if (state(c).contains(KEY_HISTORY_FILTER)) prefs(c).edit().remove(KEY_HISTORY_FILTER).apply();
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.30 audit: state writes never throw out of a render / click path (a broken prefs store). */
  private static void putBool(Context c, String key, boolean value) {
    try {
      prefs(c).edit().putBoolean(key, value).apply();
    } catch (RuntimeException ignored) {
    }
  }

  /**
   * v0.1.20 (PadCTS v1.3.0 parity): the waiting APK's manifest metadata (minSdk, version code,
   * version name and decimal size). Returns null when the name is not a safe file in the updates
   * folder or the entry is a symbolic link / special file; fields the platform could not parse
   * stay 0 / "" instead of being guessed.
   * v0.1.39 (PadFont v1.3.18 parity): the record is {@link AppUpdater.PendingMeta} and the result
   * comes from {@link AppUpdater.PendingMetaCache} — the same ONE archive read that fills the
   * signer cache also fills this cache, so a card re-render reuses it instead of parsing the
   * archive again.
   */
  static AppUpdater.PendingMeta pendingMeta(Context c, String fileName) {
    if (!UpdateProvider.isSafeName(fileName)) return null;
    File dir = UpdateProvider.safeUpdatesDir(c);
    if (dir == null) return null;
    File f = new File(dir, fileName);
    // v0.1.39 audit: never follow a symbolic link or special entry to read metadata/size.
    if (AppUpdater.isSymlink(f) || !AppUpdater.isRegularNoFollow(f)) return null;
    if (!pendingMetaCache.matches(f)) refreshPendingMetaCache(c, f);
    return pendingMetaCache.meta();
  }

  /**
   * v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 · PadFont v1.3.15 parity): byte size of the waiting
   * APK file read from disk without following a symbolic link (0 when missing, an unsafe name,
   * a link, or a non-regular entry).
   */
  static long pendingSizeBytes(Context c, String fileName) {
    if (c == null || !UpdateProvider.isSafeName(fileName)) return 0L;
    try {
      File dir = UpdateProvider.safeUpdatesDir(c);
      if (dir == null) return 0L;
      File f = new File(dir, fileName);
      if (AppUpdater.isSymlink(f) || !AppUpdater.isRegularNoFollow(f)) return 0L;
      return Math.max(0L, f.length());
    } catch (RuntimeException e) {
      return 0L;
    }
  }

  /**
   * v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 parity): [파일 지우기] for the waiting update file.
   * Refuses while a download is in flight (returns false — the caller says so with a toast),
   * deletes only a regular file or a symbolic link itself (its target is never followed; a real
   * directory or special entry stays), clears the pending APK/SHA prefs and SHA expand state,
   * and cleans older PadRemote-* leftovers with the same NOFOLLOW rules as the updater.
   */
  static boolean deletePendingApk(Context c) {
    if (c == null) return false;
    synchronized (CANCEL_LOCK) {
      if (DOWNLOAD.isBusy()) return false;
    }
    try {
      String name = state(c).getString(KEY_PENDING_APK, "");
      File dir = UpdateProvider.safeUpdatesDir(c);
      boolean gone = true;
      if (dir != null && UpdateProvider.isSafeName(name)) {
        gone = AppUpdater.deletePendingUpdateFile(dir, name);
      }
      try {
        SharedPreferences.Editor ed = prefs(c).edit().remove(KEY_PENDING_APK).remove(KEY_PENDING_SHA);
        if (state(c).contains(KEY_SHA_OPEN)) ed.remove(KEY_SHA_OPEN);
        if (state(c).contains(KEY_SHA_APK)) ed.remove(KEY_SHA_APK);
        ed.apply();
      } catch (RuntimeException ignored) {
      }
      pendingShaCache.clear();
      pendingSignerCache.clear();
      pendingMetaCache.clear();
      pendingInstallCache.clear();
      try {
        if (dir != null) AppUpdater.cleanupStaleApks(dir, "", currentVersion(c));
      } catch (RuntimeException ignored) {
      }
      return gone;
    } catch (RuntimeException e) {
      return false;
    }
  }

  /**
   * v0.1.43 (NextStop v0.1.42 · PadFont v1.3.23 · PadGuard v0.3.16 · PadCTS v1.3.26 · SmoothOS
   * v0.6.5 패리티): cache/updates에 남은 오래된 .idsig/.part 잔존 목록 — NOFOLLOW·디렉터리 안전
   * 스캔. updates 디렉터리가 없거나 링크·손상이면 빈 목록.
   */
  static List<UpdateStorage.Leftover> staleUpdateLeftovers(Context c, String pendingFileName) {
    if (c == null) return java.util.Collections.emptyList();
    try {
      File dir = UpdateProvider.safeUpdatesDir(c);
      if (dir == null) return java.util.Collections.emptyList();
      return UpdateStorage.scan(dir, pendingFileName, System.currentTimeMillis());
    } catch (RuntimeException e) {
      return java.util.Collections.emptyList();
    }
  }

  /**
   * v0.1.43 (NextStop v0.1.42 · PadFont v1.3.23 · PadGuard v0.3.16 · PadCTS v1.3.26 · SmoothOS
   * v0.6.5 패리티): [오래된 파일 정리] 원탭 정리 — 다운로드 중이면 null(거절), 아니면 NOFOLLOW·
   * 디렉터리 안전하게 잔존만 지운 결과.
   */
  static UpdateStorage.CleanResult cleanStaleUpdateFiles(Context c, String pendingFileName) {
    if (c == null) return new UpdateStorage.CleanResult(0, 0L, 0);
    File dir = UpdateProvider.safeUpdatesDir(c);
    if (dir == null) return new UpdateStorage.CleanResult(0, 0L, 0);
    synchronized (CANCEL_LOCK) {
      if (DOWNLOAD.isBusy()) return null;
    }
    return UpdateStorage.clean(dir, pendingFileName, System.currentTimeMillis());
  }

  /**
   * True when the latest known release is still newer than the installed version. v1.1.2: once
   * the update has been installed the stale flag is cleared here, instead of the card claiming
   * "new version v1.1.2 available (current v1.1.2)" until the next daily check (up to 24h).
   */
  static boolean available(Context c) {
    if (!state(c).getBoolean(KEY_AVAILABLE, false)) return false;
    String latest = latestVersion(c);
    if (latest.isEmpty()) return false;
    if (!AppUpdater.isNewer(currentVersion(c), latest)) {
      putBool(c, KEY_AVAILABLE, false);
      return false;
    }
    return true;
  }

  /** True while the user went to the install-permission settings and the install continues on return. */
  static boolean waitingInstallPermission(Context c) {
    return state(c).getBoolean(KEY_WAIT_INSTALL, false);
  }

  /** Persisted so returning from Settings still continues the install after the activity was recreated. */
  static void setWaitingInstallPermission(Context c, boolean waiting) {
    putBool(c, KEY_WAIT_INSTALL, waiting);
  }

  static String lastError(Context c) {
    // v0.1.30 audit: exception / remote text is cleaned before it reaches the card or TalkBack
    // (ANSI escapes, control/FORMAT characters, newlines and absurd length are stripped).
    return UpdateHistory.sanitizeError(state(c).getString(KEY_LAST_ERROR, ""));
  }

  /** v0.1.30: the last three update-check results (newest first, at most 3); damaged = empty. */
  static List<UpdateHistory.Record> checkHistory(Context c) {
    return UpdateHistory.parse(state(c).getString(KEY_CHECK_HISTORY, ""));
  }

  /**
   * v0.1.30 (NextStop v0.1.30 · SmoothOS v0.4.6 cross-patch): [기록 비우기] — removes only the
   * stored check history. The last check result (last_check_ms / last_ok / last_error), the
   * known release and the pending APK stay exactly as they are. A prefs failure never throws.
   * v0.1.39: returns how many records were removed and keeps the raw JSON in memory for one
   * [되돌리기]; the selected filter chip goes back to 전체 (the pref key is removed).
   */
  static int clearCheckHistory(Context c) {
    try {
      synchronized (CHECK_HISTORY_LOCK) {
        String before = state(c).getString(KEY_CHECK_HISTORY, "");
        int n = UpdateHistory.parse(before).size();
        lastClearedCheckRaw = before;
        lastClearedCheckCount = n;
        SharedPreferences.Editor ed = prefs(c).edit();
        boolean changed = false;
        if (state(c).contains(KEY_CHECK_HISTORY)) {
          ed.remove(KEY_CHECK_HISTORY);
          changed = true;
        }
        if (state(c).contains(KEY_HISTORY_FILTER)) {
          ed.remove(KEY_HISTORY_FILTER);
          changed = true;
        }
        if (changed) ed.apply();
        return n;
      }
    } catch (RuntimeException ignored) {
      return 0;
    }
  }

  /**
   * v0.1.39 (PayCal v0.6.6 · SmoothOS v0.6.1 parity): restores the check history cleared a moment
   * ago — once only, and never over a record written in the meantime (false then). Serialised with
   * the check worker's append on CHECK_HISTORY_LOCK.
   */
  static boolean undoClearCheckHistory(Context c) {
    if (c == null) return false;
    synchronized (CHECK_HISTORY_LOCK) {
      String stash = lastClearedCheckRaw;
      int count = lastClearedCheckCount;
      lastClearedCheckRaw = "";
      lastClearedCheckCount = 0;
      if (stash == null || stash.isEmpty()) return false;
      try {
        // v0.1.43 audit (PadGuard v0.3.16 · SmoothOS v0.6.4 parity): the same rule as canUndo —
        // only a real new check record blocks the undo (an empty "[]" or damaged value does not).
        if (!UpdateHistory.canUndo(stash, count, state(c).getString(KEY_CHECK_HISTORY, ""))) {
          return false;
        }
        prefs(c).edit().putString(KEY_CHECK_HISTORY, stash).apply();
        return true;
      } catch (RuntimeException ignored) {
        return false;
      }
    }
  }

  /** v0.1.39: how many check records the last [기록 비우기] removed (0 when none). */
  static int clearedCheckHistoryCount() {
    return lastClearedCheckCount;
  }

  /**
   * v0.1.41 (PadGuard v0.3.14 pattern): true when a recreated screen may re-show the check
   * [되돌리기] confirmation — the stash still holds records, its count is positive and no new
   * check record has filled the history in between (checked under the same lock as undo).
   */
  static boolean canUndoCheckHistory(Context c) {
    if (c == null) return false;
    return underLock(
        CHECK_HISTORY_LOCK,
        () ->
            UpdateHistory.canUndo(
                lastClearedCheckRaw,
                lastClearedCheckCount,
                state(c).getString(KEY_CHECK_HISTORY, "")));
  }

  /** v0.1.30: appends one finished check to the stored history; a prefs failure never throws. */
  private static String historyWith(Context app, boolean ok, long at, String error) {
    return historyWith(app, ok, at, error, 0L);
  }

  /**
   * v0.1.30: the same append carrying how long the check took in milliseconds (shown on the card
   * line and in the diagnostics report; values outside 1..60,000 ms are stored as 0).
   */
  private static String historyWith(
      Context app, boolean ok, long at, String error, long elapsedMs) {
    try {
      String old = state(app).getString(KEY_CHECK_HISTORY, "");
      return UpdateHistory.append(old, ok, at, error, elapsedMs);
    } catch (RuntimeException e) {
      return state(app).getString(KEY_CHECK_HISTORY, "");
    }
  }

  /**
   * v0.1.30: elapsed milliseconds of a check measured with System.nanoTime() (never negative).
   * The value is reported as measured — {@link UpdateHistory#cleanElapsed(long)} decides whether
   * it is plausible (over 60 s reads as 0 instead of being clamped to a fake "60,000 ms").
   */
  private static long elapsedMsSince(long startNanos) {
    long ns = System.nanoTime() - startNanos;
    if (ns <= 0L) return 0L;
    return ns / 1000000L;
  }

  /**
   * v0.1.30 pref hygiene (NextStop v0.1.30 · PadCTS v1.3.6 · PadFont v1.3.5 cross-patch):
   * update_notes_open / update_sha_open belong to one newer version / one pending APK file. The
   * decision is the pure Java {@link AppUpdater#toggleHygiene}; this applies it to the "update"
   * prefs — every read goes through the type-safe {@link #state(Context)} snapshot and every
   * write is guarded so a broken prefs store never crashes a render. Legacy pre-rename key
   * names in this file (notes_open / sha_open / notes_version / sha_apk) are dropped on the way.
   */
  static void hygieneUpdatePrefs(
      Context c, boolean hasNewerRelease, String latestVersion, boolean notesCollapsible,
      String pendingApk, boolean hasPendingSha) {
    try {
      SafePrefs snap = state(c);
      String notesVer = snap.getString(KEY_NOTES_VERSION, "");
      String shaApk = snap.getString(KEY_SHA_APK, "");
      AppUpdater.ToggleHygiene h =
          AppUpdater.toggleHygiene(
              hasNewerRelease, latestVersion, notesCollapsible, pendingApk, hasPendingSha,
              notesVer, shaApk);
      SharedPreferences.Editor ed = prefs(c).edit();
      boolean changed = false;
      if (h.clearNotesOpen && snap.contains(KEY_NOTES_OPEN)) {
        ed.remove(KEY_NOTES_OPEN);
        changed = true;
      }
      if (h.notesVersion.isEmpty()) {
        if (snap.contains(KEY_NOTES_VERSION)) {
          ed.remove(KEY_NOTES_VERSION);
          changed = true;
        }
      } else if (!h.notesVersion.equals(notesVer)) {
        ed.putString(KEY_NOTES_VERSION, h.notesVersion);
        changed = true;
      }
      if (h.clearShaOpen && snap.contains(KEY_SHA_OPEN)) {
        ed.remove(KEY_SHA_OPEN);
        changed = true;
      }
      if (h.shaApk.isEmpty()) {
        if (snap.contains(KEY_SHA_APK)) {
          ed.remove(KEY_SHA_APK);
          changed = true;
        }
      } else if (!h.shaApk.equals(shaApk)) {
        ed.putString(KEY_SHA_APK, h.shaApk);
        changed = true;
      }
      if (removeLegacyToggleKeys(ed, snap)) changed = true;
      if (changed) ed.apply();
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.30: drops any pre-rename toggle key left in the "update" prefs file; true if one went. */
  private static boolean removeLegacyToggleKeys(SharedPreferences.Editor ed, SafePrefs snap) {
    boolean changed = false;
    for (String legacy : LEGACY_TOGGLE_KEYS) {
      if (snap.contains(legacy)) {
        ed.remove(legacy);
        changed = true;
      }
    }
    return changed;
  }

  /** v0.1.30: notes that are no longer collapsible (or an unverified body) forget the expand state. */
  static void clearNotesOpen(Context c) {
    try {
      if (state(c).contains(KEY_NOTES_OPEN)) prefs(c).edit().remove(KEY_NOTES_OPEN).apply();
    } catch (RuntimeException ignored) {
    }
  }

  static String snoozedVersion(Context c) {
    return state(c).getString(KEY_SNOOZE_VERSION, "");
  }

  /** [나중에]: holds back the automatic prompt for this version for 24 hours. */
  static void snoozeVersion(Context c, String version) {
    try {
      prefs(c)
          .edit()
          .putString(KEY_SNOOZE_VERSION, version == null ? "" : version)
          .putLong(KEY_SNOOZE_UNTIL, System.currentTimeMillis() + AppUpdater.SNOOZE_MS)
          .apply();
    } catch (RuntimeException ignored) {
    }
  }

  static boolean isSnoozed(Context c, String version) {
    SafePrefs state = state(c);
    return AppUpdater.snoozeActive(
        version,
        state.getString(KEY_SNOOZE_VERSION, ""),
        state.getLong(KEY_SNOOZE_UNTIL, 0L),
        System.currentTimeMillis());
  }

  static boolean shouldAutoCheck(Context c) {
    SafePrefs state = state(c);
    return AppUpdater.shouldAutoCheck(
        state.getLong(KEY_LAST_CHECK, 0L),
        state.getBoolean(KEY_LAST_OK, true),
        System.currentTimeMillis());
  }

  /** Whether the last recorded release check succeeded (defaults to true before any check). */
  static boolean lastCheckOk(Context c) {
    return state(c).getBoolean(KEY_LAST_OK, true);
  }

  /** v1.2: the "update popup on launch" toggle (stored under UpdatePopup.KEY_ENABLED, default ON). */
  static boolean popupEnabled(Context c) {
    // v0.1.2: SafePrefs reads through getAll(); a stray non-string value reads as null (default ON).
    return UpdatePopup.enabled(state(c).getString(UpdatePopup.KEY_ENABLED, null));
  }

  static void setPopupEnabled(Context c, boolean enabled) {
    try {
      prefs(c).edit().putString(UpdatePopup.KEY_ENABLED, UpdatePopup.store(enabled)).apply();
    } catch (RuntimeException ignored) {
    }
  }

  /** Installed app versionName, e.g. "1.0.0" (never null; "" when unreadable). */
  static String currentVersion(Context c) {
    try {
      PackageManager pm = c.getPackageManager();
      String v =
          Build.VERSION.SDK_INT >= 33
              ? pm.getPackageInfo(c.getPackageName(), PackageManager.PackageInfoFlags.of(0))
                  .versionName
              : pm.getPackageInfo(c.getPackageName(), 0).versionName;
      return v == null ? "" : v.trim();
    } catch (PackageManager.NameNotFoundException | RuntimeException e) {
      return "";
    }
  }

  /** True when a verified APK is waiting in cache/updates to be installed. */
  /**
   * v0.1.40 (PayCal v0.6.7 · PadFont v1.3.20 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 대기 APK의
   * 설치 호환성 필드(패키지명·서명 이력 지문·버전 코드). {@link #pendingInstallCache}에 기억된 값이
   * 있으면 아카이브를 다시 읽지 않고 그대로 돌려주고, 미스에서는 서명·메타 캐시와 같은 한 번의
   * {@link #readPendingArchive}로 세 캐시를 함께 채운다. 안전하지 않은 이름·없는 파일·심볼릭 링크·
   * 특수 파일은 null.
   */
  static AppUpdater.InstallArchive pendingInstallArchive(Context c, String fileName) {
    if (c == null || !UpdateProvider.isSafeName(fileName)) return null;
    File dir = UpdateProvider.safeUpdatesDir(c);
    if (dir == null) return null;
    File f = new File(dir, fileName);
    if (pendingInstallCache.matches(f)) return pendingInstallCache.value();
    // 링크·특수 파일은 PackageManager에 넘기지 않는다(NOFOLLOW 속성 확인).
    if (AppUpdater.isSymlink(f) || !AppUpdater.isRegularNoFollow(f)) {
      pendingSignerCache.clear();
      pendingMetaCache.clear();
      pendingInstallCache.clear();
      return null;
    }
    PendingArchive archive = readPendingArchive(c, f);
    if (archive == null) {
      pendingSignerCache.clear();
      pendingMetaCache.clear();
      pendingInstallCache.clear();
      return null;
    }
    if (!archive.fingerprint.isEmpty()) {
      pendingSignerCache.store(f, archive.fingerprint, archive.signerState);
    } else {
      pendingSignerCache.clear();
    }
    if (archive.meta != null) pendingMetaCache.store(f, archive.meta);
    pendingInstallCache.store(f, archive.install);
    return archive.install;
  }

  /**
   * v0.1.40 (PayCal v0.6.7 패리티): 설치된 앱의 서명 이력 지문을 정규형 문자열 하나로 돌려준다
   * (콤마 결합 · 소문자 · 정렬 · 중복 제거 — {@link InstallCheck#check}가 비교하는 모양). 프로세스가
   * 살아 있는 동안 바뀌지 않으므로 매번 PackageManager를 묻지 않고 한 번 읽어 기억한다.
   */
  private static volatile String installedFingerprintsCache = "";

  static String installedSignerFingerprints(Context c) {
    String cached = installedFingerprintsCache;
    if (!cached.isEmpty()) return cached;
    String fps = InstallCheck.normalizeFingerprints(installedSignerDigests(c));
    if (!fps.isEmpty()) installedFingerprintsCache = fps;
    return fps;
  }

  /**
   * v0.1.40 (PayCal v0.6.7 패리티): 설치된 앱의 versionCode(읽지 못하면 0 — 다운그레이드 판정은
   * 0을 건너뛴다).
   * v0.1.41 감사 (SmoothOS v0.6.3 패리티): 이 값은 프로세스 수명 동안 바뀌지 않고(재설치하면
   * 프로세스가 새로 뜬다), 이제 카드 렌더마다 대기 APK 사전 안내에도 쓰이므로 한 번 읽은 양수
   * 값을 기억한다. 읽기 실패(0)는 캐시하지 않고 다음 호출에 다시 시도한다.
   */
  private static volatile long installedVersionCodeCache = 0L;

  static long currentVersionCode(Context c) {
    long cached = installedVersionCodeCache;
    if (cached > 0L) return cached;
    try {
      PackageManager pm = c.getPackageManager();
      PackageInfo info =
          Build.VERSION.SDK_INT >= 33
              ? pm.getPackageInfo(c.getPackageName(), PackageManager.PackageInfoFlags.of(0))
              : pm.getPackageInfo(c.getPackageName(), 0);
      long code =
          Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : (long) info.versionCode;
      if (code > 0L) installedVersionCodeCache = code;
      return code;
    } catch (PackageManager.NameNotFoundException | RuntimeException e) {
      return 0L;
    }
  }

  /**
   * v0.1.43 (SmoothOS v0.6.5 패리티 — 설치 상태 캐시 수명주기): stamp of the installed package
   * state the caches were filled from (versionCode · lastUpdateTime, see
   * {@link InstallCheck#installedStamp}) — empty until the first resume read.
   */
  private static volatile String installedStateStamp = "";
  private static final Object INSTALLED_STATE_LOCK = new Object();

  /**
   * v0.1.43 (SmoothOS v0.6.5 패리티): drops the installed-state caches (installed signer ·
   * signing fingerprints · versionCode · waiting-APK SHA/signer/meta/install caches) when the
   * package's lastUpdateTime or versionCode changed since they were filled. The pure comparison
   * rule is {@link InstallCheck#installedStateStale}; a cold stamp only records the stamp, an
   * unreadable stamp (empty) never drops anything.
   */
  static void noteInstalledState(long versionCode, long lastUpdateTime) {
    String stamp = InstallCheck.installedStamp(versionCode, lastUpdateTime);
    if (stamp.isEmpty()) return;
    synchronized (INSTALLED_STATE_LOCK) {
      if (installedStateStamp.isEmpty()) {
        installedStateStamp = stamp;
        return;
      }
      if (!InstallCheck.installedStateStale(installedStateStamp, stamp)) return;
      installedFingerprintCache = "";
      installedFingerprintsCache = "";
      installedVersionCodeCache = 0L;
      pendingShaCache.clear();
      pendingSignerCache.clear();
      pendingMetaCache.clear();
      pendingInstallCache.clear();
      installedStateStamp = stamp;
    }
  }

  /**
   * v0.1.43 (SmoothOS v0.6.5 패리티): reads the installed package's versionCode · lastUpdateTime
   * once and invalidates the installed-state caches if the package changed (called from
   * MainActivity.onResume, so the once-a-second card refresh still never calls PackageManager).
   */
  static void refreshInstalledState(Context c) {
    if (c == null) return;
    try {
      PackageInfo info =
          Build.VERSION.SDK_INT >= 33
              ? c.getPackageManager()
                  .getPackageInfo(c.getPackageName(), PackageManager.PackageInfoFlags.of(0))
              : c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
      long code =
          Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : (long) info.versionCode;
      noteInstalledState(code, info.lastUpdateTime);
    } catch (PackageManager.NameNotFoundException | RuntimeException e) {
      // unreadable package info leaves the caches and the last stamp as they are
    }
  }

  static String pendingApk(Context c) {
    String name = state(c).getString(KEY_PENDING_APK, "");
    // v0.1.4: the updates directory itself must be a real directory, never a symbolic link.
    // A linked directory is treated like a missing one: the pending entry is forgotten.
    File dir = UpdateProvider.safeUpdatesDir(c);
    if (dir == null) {
      pendingShaCache.clear();
      pendingSignerCache.clear();
      pendingMetaCache.clear();
      pendingInstallCache.clear();
      try {
        prefs(c).edit().remove(KEY_PENDING_APK).remove(KEY_PENDING_SHA)
            .remove(KEY_SHA_OPEN).remove(KEY_SHA_APK).apply();
      } catch (RuntimeException ignored) {
      }
      return "";
    }
    File file = UpdateProvider.isSafeName(name) ? new File(dir, name) : null;
    boolean safe = UpdateProvider.isSafeName(name);
    boolean exists = file != null && file.isFile();
    // v0.0.8: a present-but-damaged pending APK (0 bytes, not a ZIP, truncated) is remembered
    // no more than a missing one, and stale/partial files left in cache/updates are cleaned up.
    boolean intact = exists && AppUpdater.apkFileIntact(file);
    String current = currentVersion(c);
    int state = AppUpdater.pendingState(name, safe, exists, intact, current);
    if (state == AppUpdater.PENDING_CLEAR) {
      pendingShaCache.clear();
      pendingSignerCache.clear();
      pendingMetaCache.clear();
      pendingInstallCache.clear();
      try {
        prefs(c).edit().remove(KEY_PENDING_APK).remove(KEY_PENDING_SHA)
            .remove(KEY_SHA_OPEN).remove(KEY_SHA_APK).apply();
      } catch (RuntimeException ignored) {
      }
      AppUpdater.cleanupStaleApks(dir, "", current);
      return "";
    }
    if (state == AppUpdater.PENDING_USE) {
      // v0.1.39 (PadCTS v1.3.19 · PayCal v0.6.3 parity): the cached file must still hash to the
      // digest recorded when it was verified. A structurally valid but different APK swapped in
      // under the same name, a missing digest or a link/special entry drops the waiting file
      // instead of offering an install; the hash result is cached by path · size · mtime · sha.
      String sha = state(c).getString(KEY_PENDING_SHA, "");
      if (!AppUpdater.isSha256Hex(sha) || !pendingShaCache.matches(file, sha)) {
        AppUpdater.deletePendingUpdateFile(dir, name);
        pendingShaCache.clear();
        pendingSignerCache.clear();
        pendingMetaCache.clear();
      pendingInstallCache.clear();
        try {
          prefs(c).edit().remove(KEY_PENDING_APK).remove(KEY_PENDING_SHA)
              .remove(KEY_SHA_OPEN).remove(KEY_SHA_APK).apply();
        } catch (RuntimeException ignored) {
        }
        AppUpdater.cleanupStaleApks(dir, "", current);
        return "";
      }
      AppUpdater.cleanupStaleApks(dir, name, current);
      return name;
    }
    // Nothing pending: drop any orphaned older APK / .part left in the updates directory.
    AppUpdater.cleanupStaleApks(dir, "", current);
    return "";
  }

  /**
   * v0.0.8: called from onDestroy() so an in-flight update download / check does not keep the
   * destroyed activity reachable through its static completion callback. The flight itself keeps
   * running and a recreated screen adopts it in onCreate().
   */
  static void abandonDownload() {
    DOWNLOAD.forget();
  }

  static void abandonCheck() {
    synchronized (CHECK_LOCK) {
      CHECK.forget();
    }
  }

  static String pendingSha(Context c) {
    if (pendingApk(c).isEmpty()) return "";
    String sha = state(c).getString(KEY_PENDING_SHA, "");
    // v0.1.23 (PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): only a strict 64-hex digest is a
    // verified SHA-256. A missing, old-format or damaged pref value must never be shown as
    // "SHA-256 일치" on the update card (or offered a full-digest toggle).
    return AppUpdater.isSha256Hex(sha) ? sha.toLowerCase(Locale.ROOT) : "";
  }

  // ---------------------------------------------------------------- check

  /**
   * Checks GitHub's latest release on a background thread and posts {@link CheckCallback} to the
   * main thread. A failed automatic check (offline / 403) is recorded quietly and returns ok=false.
   *
   * <p>v1.1.6: only one check runs at a time; a caller arriving while one is in flight takes over
   * the completion callback (same handover as {@link #adoptDownload}), so a recreated screen gets
   * the result instead of the destroyed one. Any unchecked failure is reported as a failed check
   * and always clears the in-flight state.
   */
  static void check(final Context c, final CheckCallback cb) {
    startCheck(c, cb, true);
  }

  /**
   * Silent automatic check (daily launch check): shows no busy state, so a recreated screen does
   * not adopt it (v1.1.6). Shares the one-check-at-a-time slot with {@link #check}.
   */
  static void checkQuiet(final Context c, final CheckCallback cb) {
    startCheck(c, cb, false);
  }

  private static void startCheck(final Context c, final CheckCallback cb, boolean adoptable) {
    final Context app = c.getApplicationContext();
    synchronized (CHECK_LOCK) {
      if (!CHECK.begin(cb)) {
        // v0.1.30 cross-patch (PadFont v1.3.8 · PadCTS v1.3.11 · PayCal v0.5.5): a quiet
        // automatic check (adoptable=false) arriving while a manual check runs must not steal
        // the manual callback — the screen would stay "확인 중…" forever. Only an adoptable
        // caller (a manual check or a recreated screen) takes the running flight over; a quiet
        // check just skips.
        if (adoptable) {
          CHECK.adopt(cb);
          checkAdoptable = true;
        }
        return;
      }
      checkAdoptable = adoptable;
    }
    try {
      CHECK_NET.execute(
        new Runnable() {
          @Override
          public void run() {
            boolean ok = false;
            AppUpdater.ReleaseInfo release = null;
            boolean newer = false;
            String error = null;
            long checkStartedNanos = System.nanoTime();
            long elapsedMs = 0L;
            try {
              final AppUpdater.CheckResult r = AppUpdater.fetchLatest();
              elapsedMs = elapsedMsSince(checkStartedNanos);
              final long now = System.currentTimeMillis();
              if (!r.ok) {
                error = r.error;
                String safeError = UpdateHistory.sanitizeError(r.error);
                // v0.1.30 audit: a damaged prefs store must not throw into the catch below and
                // replace the real failure reason with the prefs exception message.
                try {
                  synchronized (CHECK_HISTORY_LOCK) {
                    prefs(app)
                      .edit()
                      .putLong(KEY_LAST_CHECK, now)
                      .putBoolean(KEY_LAST_OK, false)
                      .putString(KEY_LAST_ERROR, safeError)
                      .putString(KEY_CHECK_HISTORY, historyWith(app, false, now, safeError, elapsedMs))
                      .apply();
                  }
                } catch (RuntimeException ignored) {
                }
              } else {
                final String current = currentVersion(app);
                newer = AppUpdater.isNewer(current, r.release.version);
                ok = true;
                release = r.release;
                // v0.1.20: remember the APK asset size for the update card (decimal KB/MB/GB).
                long apkSize = 0L;
                try {
                  AppUpdater.Asset apk = AppUpdater.pickApkAsset(r.release, r.release.version);
                  if (apk != null && apk.size > 0L) apkSize = apk.size;
                } catch (RuntimeException ignored) {
                }
                // v0.1.30 audit: a prefs write failure must not fall into the catch below with
                // ok=true / release set and turn a successful check into a recorded failure.
                try {
                  synchronized (CHECK_HISTORY_LOCK) {
                String oldVersion = state(app).getString(KEY_LATEST_VERSION, "");
                SharedPreferences.Editor ed =
                    prefs(app)
                        .edit()
                        .putLong(KEY_LAST_CHECK, now)
                        .putLong(KEY_LAST_SUCCESS_MS, now)
                        .putString(KEY_LATEST_VERSION, r.release.version)
                        .putString(KEY_LATEST_NAME, r.release.name)
                        .putString(KEY_LATEST_BODY, r.release.body)
                        .putString(KEY_LATEST_URL, r.release.htmlUrl)
                        .putLong(KEY_LATEST_SIZE, apkSize)
                        .putBoolean(KEY_AVAILABLE, newer)
                        .putBoolean(KEY_LAST_OK, true)
                        .putString(KEY_LAST_ERROR, "")
                        .putString(KEY_CHECK_HISTORY, historyWith(app, true, now, "", elapsedMs));
                // v0.1.30 pref hygiene: a new / no-longer-newer release forgets the previous
                // version's notes / SHA-256 expand states.
                if (AppUpdater.resetUpdateToggles(oldVersion, r.release.version, newer)) {
                  ed.remove(KEY_NOTES_OPEN)
                      .remove(KEY_NOTES_VERSION)
                      .remove(KEY_SHA_OPEN)
                      .remove(KEY_SHA_APK);
                }
                removeLegacyToggleKeys(ed, state(app));
                ed.apply();
                  }
                } catch (RuntimeException ignored) {
                }
              }
            } catch (Throwable t) {
              elapsedMs = elapsedMsSince(checkStartedNanos);
              error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
              // v0.1.22 audit (PadCTS v1.3.3 parity): a runtime failure inside the check also has
              // to record WHEN it failed and that it failed. Before, only the error message
              // reached the callback and the stored last_check/last_ok stayed at the previous
              // success, so the retry interval never started and every launch re-ran the check.
              // v0.1.30: the cleaned reason is also kept in the three-line check history.
              long failNow = System.currentTimeMillis();
              String safeError = UpdateHistory.sanitizeError(error);
              // v0.1.30 audit: the failure write itself must not throw out of this Runnable —
              // an unhandled RuntimeException here skipped CHECK.complete() and left the one
              // check slot busy forever (no callback delivered, manual check stuck on 확인 중…).
              try {
                synchronized (CHECK_HISTORY_LOCK) {
                  prefs(app)
                      .edit()
                      .putLong(KEY_LAST_CHECK, failNow)
                      .putBoolean(KEY_LAST_OK, false)
                      .putString(KEY_LAST_ERROR, safeError)
                      .putString(KEY_CHECK_HISTORY, historyWith(app, false, failNow, safeError, elapsedMs))
                      .apply();
                }
              } catch (RuntimeException ignored) {
                // A failing prefs store must never keep the check slot busy: delivery continues.
              }
            }
            // v1.1.7: the flight stays adoptable (DELIVERING) until the main-thread take, so a
            // screen recreated between the end of the fetch and this delivery still gets it.
            CHECK.complete();
            final boolean fOk = ok;
            final AppUpdater.ReleaseInfo fRelease = release;
            final boolean fNewer = newer;
            final String fError = error;
            try {
              MAIN.post(
                  new Runnable() {
                    @Override
                    public void run() {
                      final CheckCallback target;
                      synchronized (CHECK_LOCK) {
                        target = CHECK.take();
                        checkAdoptable = false;
                      }
                      if (target != null) target.onChecked(fOk, fRelease, fNewer, fError);
                    }
                  });
            } catch (RuntimeException e) {
              // v0.1.30 audit (PadCTS v1.3.11 · PayCal v0.5.5 parity): if the main looper rejects
              // the delivery, release the slot instead of leaving it DELIVERING forever (no
              // take() ever runs).
              synchronized (CHECK_LOCK) {
                CHECK.reset();
                checkAdoptable = false;
              }
            }
          }
        });
    } catch (RuntimeException e) {
      // v0.1.30 audit (PadFont v1.3.8 · PadCTS v1.3.11 · PayCal v0.5.5 parity): a rejected
      // execute() (shutdown or exhausted queue) used to leave CHECK RUNNING and every screen
      // stuck in "확인 중…". Release the slot and report a failed check on the main thread.
      synchronized (CHECK_LOCK) {
        CHECK.reset();
        checkAdoptable = false;
      }
      final String err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
      Runnable fail =
          new Runnable() {
            @Override
            public void run() {
              try {
                cb.onChecked(false, null, false, err);
              } catch (RuntimeException ignored) {
              }
            }
          };
      try {
        if (Looper.myLooper() == Looper.getMainLooper()) fail.run();
        else MAIN.post(fail);
      } catch (RuntimeException ignored) {
      }
    }
  }

  // ---------------------------------------------------------------- download + verify

  /**
   * Downloads the release APK, resolves the expected SHA-256 (API digest or the .sha256 asset),
   * verifies it, and writes the verified bytes to {@code cache/updates/PadRemote-<version>.apk}.
   * Nothing is written before the SHA-256 matches.
   */
  static void downloadAndVerify(
      final Context c, final AppUpdater.ReleaseInfo release, final String version, final DownloadCallback cb) {
    downloadAndVerify(c, release, version, cb, null);
  }

  /**
   * v0.1.10: streaming download into a {@code .part} file with progress. The file is verified
   * (size, SHA-256, APK structure) BEFORE any existing APK is replaced; on any failure only the
   * .part file is removed and the previously verified APK stays intact and installable.
   */
  static void downloadAndVerify(
      final Context c,
      final AppUpdater.ReleaseInfo release,
      final String version,
      final DownloadCallback cb,
      final ProgressCallback progress) {
    downloadAndVerify(c, release, version, cb, progress, null);
  }

  /**
   * v0.1.30: the same download with a retry-progress callback ("다시 시도 1/2") and [다운로드 취소]
   * support ({@link #cancelDownload()} interrupts the worker thread). The whole download (all 3
   * tries + pauses) runs inside the 3-minute {@link AppUpdater#DOWNLOAD_TOTAL_MS} budget.
   */
  static void downloadAndVerify(
      final Context c,
      final AppUpdater.ReleaseInfo release,
      final String version,
      final DownloadCallback cb,
      final ProgressCallback progress,
      final RetryCallback retry) {
    final Context app = c.getApplicationContext();
    // v1.1.5: record the in-flight download before the background work starts, so a screen
    // recreated while it runs can adopt the completion callback (see adoptDownload).
    // v1.1.7: one download at a time — a duplicate request hands its callback over instead of
    // queuing a second transfer that would deliver its result to the wrong callback.
    // v0.1.39 audit (PadCTS v1.3.16 · PayCal v0.6.0 parity): begin() and the flag reset share
    // CANCEL_LOCK with cancelDownload(), so a cancel landing right after begin() can never be
    // wiped by this reset.
    synchronized (CANCEL_LOCK) {
      if (!DOWNLOAD.begin(cb)) {
        DOWNLOAD.adopt(cb);
        return;
      }
      downloadCancelRequested = false;
      downloadCanceling = false;
      cancelRequestedNanos = 0L;
    }
    resetDownloadProgress();
    setDownloadProgressCallbacks(progress, retry);
    try {
      NET.execute(
        new Runnable() {
          @Override
          public void run() {
            final Thread self = Thread.currentThread();
            // v0.1.39 audit (PadCTS v1.3.16 parity): the worker reference and the early-cancel
            // consumption happen under CANCEL_LOCK; a cancel tapped before this runnable started
            // is consumed here and arrives as a self-interrupt, so the attempt loop stops before
            // opening any connection.
            synchronized (CANCEL_LOCK) {
              downloadThread = self;
              if (downloadCancelRequested) {
                downloadCancelRequested = false;
                self.interrupt();
              }
            }
            // v0.1.30: the outer try/finally clears the interrupt flag ([다운로드 취소]) so the
            // pooled worker thread stays reusable, and forgets this thread reference unless a
            // newer download already took it over.
            // v0.1.31: reasonKey is declared here so the finally block can record the cancel
            // elapsed time when the download ended as a user cancel.
            final long dlStartNanos = System.nanoTime();
            String reasonKey = null;
            // v0.1.39: declared before the outer try so the finally block can record the
            // download outcome and its elapsed ms BEFORE deliver() posts the result (the
            // main-thread handler and a recreated screen read the fresh record).
            boolean ok = false;
            String outFile = null;
            String sha = null;
            String detail = null;
            // v0.1.39: the expected / received SHA-256 of a checksum failure, for the detail
            // dialog's short prefix line (SmoothOS v0.5.5 parity).
            String shaWant = null;
            String shaGot = null;
            try {
            // v1.1.6: the whole task is wrapped so EVERY exit path — including an unchecked
            // failure in asset selection, the SHA downloads or the store step — goes through
            // deliver() once. Before, a Throwable outside the inner try never called back and
            // left the download slot busy forever (a recreated screen showed "downloading…" and
            // every button stayed disabled until the app was restarted).
            try {
              final AppUpdater.Asset apk = AppUpdater.pickApkAsset(release, version);
              if (apk == null || apk.url.isEmpty()) {
                reasonKey = "update_download_failed";
                detail = "APK asset not found";
              } else {
                // v1.1.2: use both SHA-256 sources. The API digest and the release's .sha256
                // asset are independent; when both exist they must agree before anything is
                // installed (parity with PadFont v1.1.1). The fallback path has no API digest,
                // so the .sha256 asset is its only source.
                String apiDigest = AppUpdater.expectedSha(apk, null);
                String shaFileText = null;
                AppUpdater.Asset shaAsset = AppUpdater.pickShaAsset(release, apk);
                if (shaAsset != null && !shaAsset.url.isEmpty()) {
                  byte[] shaBytes = AppUpdater.downloadBytes(shaAsset.url);
                  if (shaBytes != null) {
                    shaFileText =
                        new String(shaBytes, java.nio.charset.Charset.forName("UTF-8"));
                  }
                }
                // v0.1.39 (SmoothOS v0.5.7 parity): a .sha256 asset that was fetched (HTTP 200)
                // but whose own content is damaged fails with its cause token sha-asset:<cause>
                // (len65 · name · two · empty · format) — the published checksum is never
                // silently skipped just because the API digest also exists.
                AppUpdater.ShaAsset parsedAsset =
                    shaFileText == null ? null : AppUpdater.parseSha256Asset(shaFileText);
                String expected;
                if (parsedAsset != null && !parsedAsset.ok()) {
                  reasonKey = "update_sha_failed";
                  detail = AppUpdater.SHA_ASSET + ":" + parsedAsset.cause;
                  expected = null;
                } else {
                  expected = AppUpdater.reconcileSha(apiDigest, shaFileText);
                  if (expected == null) {
                    reasonKey = "update_sha_failed";
                    // v0.1.39 (SmoothOS v0.5.6 parity): the two published checksum sources
                    // disagreeing (API asset digest vs the release's .sha256 asset) is its own
                    // reason token so the detail labels it as a digest disagreement with an
                    // "API 다이제스트 … · 체크섬 …" line — distinct from a downloaded file that failed
                    // its checksum ("SHA-256 mismatch", stored as shaWant/shaGot too).
                    String fileDigest = parsedAsset == null ? null : parsedAsset.digest;
                    if (AppUpdater.isSha256Hex(apiDigest) && fileDigest != null) {
                      detail = "digest-disagree";
                      shaWant = apiDigest;
                      shaGot = fileDigest;
                    } else {
                      detail = "no usable SHA-256 (missing or invalid)";
                    }
                  }
                }
                if (expected == null) {
                  // checksum resolution failed (reasonKey/detail already set above)
                } else {
                  final String fileName =
                      AppUpdater.apkFileName(version.isEmpty() ? release.version : version);
                  // v0.1.4: a linked / escaping updates directory is refused before the store
                  // step (storeVerifiedApk checks it again).
                  final File updateDir = UpdateProvider.safeUpdatesDir(app);
                  if (updateDir == null) {
                    reasonKey = "update_download_failed";
                    detail = "unsafe updates dir";
                  } else if (!updateDir.isDirectory() && !updateDir.mkdirs()) {
                    reasonKey = "update_download_failed";
                    detail = "cache dir";
                  } else if (!AppUpdater.updatesDirSafe(updateDir)) {
                    reasonKey = "update_download_failed";
                    detail = "unsafe updates dir";
                  } else {
                    final File partFile = new File(updateDir, fileName + ".part");
                    // v0.1.10: stream into the .part file and report progress (throttled to a
                    // changed percent or 150 ms) on the main thread.
                    final int[] lastPct = {-1};
                    final long[] lastTime = {0L};
                    AppUpdater.ProgressListener listener =
                        progress == null
                            ? null
                            : new AppUpdater.ProgressListener() {
                              @Override
                              public void onProgress(final long done, final long total) {
                                // v0.1.39: update the immutable snapshot first — even if this
                                // screen's post is dropped, a recreated screen reads the latest
                                // percent and retry number from it.
                                noteDownloadProgress(done, total);
                                // v0.1.31 audit (PayCal v0.5.8 parity): the 150 ms throttle uses the
                                // monotonic clock (System.nanoTime) — a wall-clock step backwards
                                // made now - last negative (< 150) and froze progress updates for
                                // the whole same-percent stretch; a forward jump defeated it.
                                long now = System.nanoTime();
                                // v0.1.12: AppUpdater.progressPercent — done * 100 no longer overflows
                                // for a huge done (Long.MAX_VALUE / 100) and the result stays 0..100.
                                int pct = AppUpdater.progressPercent(done, total);
                                // v0.1.11: the final byte (done == total) is always delivered —
                                // the 150 ms throttle used to drop the last 100% update when the
                                // previous post happened just before the stream ended.
                                boolean isLast = total > 0L && done >= total;
                                if (!isLast && pct == lastPct[0] && now - lastTime[0] < 150000000L) return;
                                lastPct[0] = pct;
                                lastTime[0] = now;
                                MAIN.post(
                                    new Runnable() {
                                      @Override
                                      public void run() {
                                        if (progress != null) progress.onProgress(done, total);
                                        ProgressCallback cur = activeProgress;
                                        if (cur != null && cur != progress) {
                                          try {
                                            cur.onProgress(done, total);
                                          } catch (RuntimeException ignored) {
                                          }
                                        }
                                      }
                                    });
                              }
                            };
                    // v0.1.30: retry progress ("다시 시도 1/2") goes to the screen on the main thread.
                    final AppUpdater.RetryListener retryListener =
                        retry == null
                            ? null
                            : new AppUpdater.RetryListener() {
                              @Override
                              public void onRetry(final int retryIndex, final int totalRetries) {
                                // v0.1.39: zero the snapshot bytes and remember retry/max so a
                                // recreated screen keeps showing "다시 시도 1/2 · …".
                                noteDownloadRetry(retryIndex, totalRetries);
                                try {
                                  MAIN.post(
                                      new Runnable() {
                                        @Override
                                        public void run() {
                                          try {
                                            retry.onRetry(retryIndex, totalRetries);
                                          } catch (RuntimeException ignored) {
                                          }
                                          RetryCallback cur = activeRetry;
                                          if (cur != null && cur != retry) {
                                            try {
                                              cur.onRetry(retryIndex, totalRetries);
                                            } catch (RuntimeException ignored) {
                                            }
                                          }
                                        }
                                      });
                                } catch (RuntimeException ignored) {
                                }
                              }
                            };
                    AppUpdater.DownloadOutcome dl =
                        AppUpdater.downloadToPartFile(apk.url, partFile, listener, retryListener);
                    if (!dl.ok) {
                      // v0.1.30: a user-cancelled download ([다운로드 취소] → worker interrupted) is
                      // reported with its own reason key instead of a generic failure.
                      reasonKey =
                          AppUpdater.isInterruptError(dl.error)
                              ? "update_download_canceled"
                              : "update_download_failed";
                      detail = dl.error == null ? "download failed" : dl.error;
                    } else {
                      // v0.1.30 audit (PadCTS v1.3.12 parity): a downloaded .part that is not
                      // verified and committed — corrupt, commit failure, or an unchecked
                      // Throwable/Error in between — never lingers; deletePartFileQuietly only
                      // removes a regular, non-symlink file (a planted link/directory stays).
                      boolean committed = false;
                      try {
                      // v0.0.4/v0.1.10: structural corrupt-APK guard on the downloaded file,
                      // before it can replace any existing APK.
                      byte[] bytes = readFileBounded(partFile, AppUpdater.MAX_APK_BYTES);
                      String problem = bytes == null ? "unreadable" : AppUpdater.apkProblem(apk, bytes);
                      if (problem != null) {
                        AppUpdater.deletePartFileQuietly(partFile);
                        reasonKey = "update_apk_corrupt";
                        detail = problem;
                      } else {
                        // v0.1.10: verify size + SHA-256 from the .part file itself, then one
                        // atomic rename. Older PadRemote files are cleaned only after success.
                        long expectedBytes = apk.size > 0L ? apk.size : dl.total;
                        // v0.1.39: the commit check hands back the SHA-256 it actually computed
                        // from the .part so a checksum failure keeps both prefixes.
                        String[] actualSha = new String[1];
                        String commitError =
                            AppUpdater.commitVerifiedPart(
                                updateDir, fileName, expected, expectedBytes, actualSha);
                        if (commitError != null) {
                          if ("sha_mismatch".equals(commitError)) {
                            reasonKey = "update_sha_failed";
                            detail = "SHA-256 mismatch";
                            shaWant = expected;
                            shaGot = actualSha[0];
                          } else if ("size_mismatch".equals(commitError)) {
                            reasonKey = "update_apk_corrupt";
                            detail = "size_mismatch";
                          } else if ("not_apk".equals(commitError)) {
                            reasonKey = "update_apk_corrupt";
                            detail = "not_apk";
                          } else {
                            reasonKey = "update_download_failed";
                            detail = commitError;
                          }
                        } else {
                          committed = true;
                          // v0.1.30 audit (PadCTS v1.3.12 parity): the APK is already committed —
                          // a damaged prefs store throwing on edit() must NOT turn this into a
                          // reported download failure (the pending pref is only bookkeeping).
                          try {
                            // v0.1.30 pref hygiene: a different pending APK forgets the old
                            // file's SHA-256 expand state.
                            SharedPreferences.Editor ed =
                                prefs(app)
                                    .edit()
                                    .putString(KEY_PENDING_APK, fileName)
                                    .putString(KEY_PENDING_SHA, expected);
                            if (!fileName.equals(state(app).getString(KEY_PENDING_APK, ""))) {
                              ed.remove(KEY_SHA_OPEN).remove(KEY_SHA_APK);
                            }
                            ed.apply();
                          } catch (RuntimeException ignored) {
                          }
                          ok = true;
                          outFile = fileName;
                          sha = expected;
                          // v0.1.39: a newly committed APK always invalidates the cached match.
                          pendingShaCache.clear();
                          pendingSignerCache.clear();
                          pendingMetaCache.clear();
      pendingInstallCache.clear();
                        }
                      }
                      } finally {
                        if (!committed) AppUpdater.deletePartFileQuietly(partFile);
                      }
                    }
                  }
                }
              }
            } catch (Throwable t) {
              ok = false;
              outFile = null;
              sha = null;
              // v0.1.30: an interrupt escaping to here is still a user cancel, not a failure.
              reasonKey =
                  Thread.currentThread().isInterrupted() || AppUpdater.isInterruptError(t.getMessage())
                      ? "update_download_canceled"
                      : "update_download_failed";
              detail = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            }
            } finally {
              // v0.1.39 (SmoothOS v0.5.5 · PayCal v0.6.0 parity): one finish instant — a single
              // monotonic reading for the elapsed / cancel ms and a single wall-clock
              // timestamp for the download record — instead of calling both clocks several
              // times in the finally.
              final long endNanos = System.nanoTime();
              final long finishedAtMs = System.currentTimeMillis();
              // v0.1.31: when the download ended as a user cancel, remember how long the cancel
              // took (monotonic clock, from the [다운로드 취소] tap to the worker finishing).
              if ("update_download_canceled".equals(reasonKey)) {
                recordCancelElapsed(app, cancelRequestedNanos, endNanos);
              }
              // record the outcome (with its elapsed ms) ONCE on the worker BEFORE deliver()
              // posts the result — the main-thread notice, a recreated/adopted screen and the
              // history list all read the record written here. A user cancel stores the cancel
              // latency (tap → worker stopping); every other result stores the whole download
              // duration. Both come from the monotonic clock.
              long elapsedMs;
              if ("update_download_canceled".equals(reasonKey)) {
                elapsedMs =
                    cancelRequestedNanos > 0L
                        ? UpdateProgress.elapsedMs(cancelRequestedNanos, endNanos)
                        : UpdateProgress.elapsedMs(dlStartNanos, endNanos);
              } else {
                elapsedMs = UpdateProgress.elapsedMs(dlStartNanos, endNanos);
              }
              recordDownloadOutcome(
                  app, ok, outFile, reasonKey, detail, elapsedMs, finishedAtMs, shaWant, shaGot);
              resetDownloadProgress();
              // v0.1.30: clear the interrupt flag so the pooled worker thread stays reusable.
              // v0.1.39 (PadCTS v1.3.16 · PayCal v0.6.0 parity): only this worker clears its own
              // thread reference; the cancel flags are cleared in deliver() under CANCEL_LOCK so
              // an old worker can never wipe a newer download's cancel request and a late
              // cancel cannot write a second record for the same attempt.
              Thread.interrupted();
              if (downloadThread == self) downloadThread = null;
            }
            deliver(cb, ok, outFile, sha, reasonKey, detail);
          }
        });
    } catch (RuntimeException e) {
      // v0.1.30 audit (PadCTS v1.3.11 · PayCal v0.5.5 parity): a rejected download queue must not
      // leave DOWNLOAD busy forever (every later tap ignored) — reset the slot and report it.
      DOWNLOAD.reset();
      resetDownloadProgress();
      setDownloadProgressCallbacks(null, null);
      downloadCancelRequested = false;
      downloadCanceling = false;
      cancelRequestedNanos = 0L;
      final String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
      try {
        MAIN.post(
            new Runnable() {
              @Override
              public void run() {
                try {
                  cb.onDownloaded(false, null, null, "update_download_failed", msg);
                } catch (RuntimeException ignored) {
                }
              }
            });
      } catch (RuntimeException ignored) {
      }
    }
  }

  /** Reads a plain file up to {@code cap} bytes (null when missing / linked / larger / unreadable). */
  private static byte[] readFileBounded(File file, int cap) {
    if (file == null || AppUpdater.isSymlink(file) || !file.isFile()) return null;
    long len = file.length();
    if (len <= 0L || len > cap) return null;
    java.io.FileInputStream in = null;
    try {
      in = new java.io.FileInputStream(file);
      byte[] out = new byte[(int) len];
      int off = 0;
      while (off < out.length) {
        int n = in.read(out, off, out.length - off);
        if (n <= 0) return null;
        off += n;
      }
      return out;
    } catch (Exception e) {
      return null;
    } finally {
      if (in != null) {
        try {
          in.close();
        } catch (java.io.IOException ignored) {
        }
      }
    }
  }

  private static void deliver(
      final DownloadCallback cb,
      final boolean ok,
      final String fileName,
      final String sha,
      final String reasonKey,
      final String detail) {
    // v1.1.7: the background work is done but the flight stays busy (DELIVERING) until the
    // main-thread delivery runs, so a screen recreated in that window can still adopt it and
    // the result reaches the current screen instead of the destroyed activity's callback.
    synchronized (CANCEL_LOCK) {
      // v0.1.39 audit: complete() and the flag clear happen together under the cancel lock, so
      // a [다운로드 취소] racing the completion either wins (handled as CANCEL_TOO_LATE) or is
      // refused — downloadCanceling can never be left stuck true after the result is delivered.
      downloadCancelRequested = false;
      downloadCanceling = false;
      cancelRequestedNanos = 0L;
      activeProgress = null;
      activeRetry = null;
      DOWNLOAD.complete();
    }
    try {
      MAIN.post(
          new Runnable() {
            @Override
            public void run() {
              // v0.0.8: the callback is taken only from the flight; after abandonDownload() (a
              // destroyed screen) nothing is delivered instead of falling back to the dead cb.
              DownloadCallback target = DOWNLOAD.take();
              if (target != null) target.onDownloaded(ok, fileName, sha, reasonKey, detail);
            }
          });
    } catch (RuntimeException e) {
      // v0.1.30 audit (PadCTS v1.3.11 · PayCal v0.5.5 parity): a rejected main-thread post
      // clears the slot so a later download is not refused with "이미 다운로드 중".
      DOWNLOAD.reset();
    }
  }

  // ---------------------------------------------------------------- signer compatibility

  /**
   * Compares the signing certificates of the installed app with a downloaded update APK
   * (v1.1.1). A different key means Android refuses the overwrite
   * (INSTALL_FAILED_UPDATE_INCOMPATIBLE), e.g. when a re-signed build was installed; the screen
   * then explains that the app must be uninstalled and installed fresh instead of failing in the
   * system installer with a cryptic error.
   */
  static int signerState(Context c, String fileName) {
    if (!UpdateProvider.isSafeName(fileName)) return SIGNER_UNKNOWN;
    File dir = UpdateProvider.safeUpdatesDir(c);
    if (dir == null) return SIGNER_UNKNOWN;
    File f = new File(dir, fileName);
    // v0.1.39 audit: a symbolic link or special entry is never judged or opened.
    if (AppUpdater.isSymlink(f) || !AppUpdater.isRegularNoFollow(f)) return SIGNER_UNKNOWN;
    if (!pendingSignerCache.matches(f)) refreshPendingSignerCache(c, f);
    return pendingSignerCache.state();
  }

  /**
   * v0.1.39 (PadFont v1.3.18 parity): what ONE archive read of the waiting APK yields — the short
   * signing-key fingerprint, the signer match state against the installed app and the manifest
   * metadata.
   */
  private static final class PendingArchive {
    final String fingerprint;
    final int signerState;
    final AppUpdater.PendingMeta meta;
    /** v0.1.40: 같은 한 번의 읽기에서 얻은 패키지명·서명 이력 지문·버전 코드. */
    final AppUpdater.InstallArchive install;

    PendingArchive(
        String fingerprint, int signerState, AppUpdater.PendingMeta meta,
        AppUpdater.InstallArchive install) {
      this.fingerprint = fingerprint == null ? "" : fingerprint;
      this.signerState = signerState;
      this.meta = meta;
      this.install = install;
    }
  }

  /**
   * v0.1.39 (PadFont v1.3.18 parity): reads the waiting APK archive ONCE — PackageManager
   * getPackageArchiveInfo with GET_SIGNING_CERTIFICATES — and derives the short signing-key
   * fingerprint, the signer match state and the manifest metadata from that one result. A
   * symbolic link, directory or special file is never handed to PackageManager.
   */
  private static PendingArchive readPendingArchive(Context c, File apk) {
    if (apk == null || AppUpdater.isSymlink(apk) || !AppUpdater.isRegularNoFollow(apk)) return null;
    long size = Math.max(0L, apk.length());
    PackageInfo archive = archiveInfo(c, apk);
    int state = SIGNER_UNKNOWN;
    String[] apkDigests = signerDigests(archive);
    String[] installed = installedSignerDigests(c);
    if (installed != null && apkDigests != null) {
      // v1.1.3: with signing-key rotation the APK's history (getSigningCertificateHistory) also
      // lists the previous key that signed the installed app, so the installed set can be a strict
      // subset of the archive's. Parity with PadFont's InstallCheck.signersCoverInstalled.
      boolean compatible =
          AppUpdater.sameSignerSets(installed, apkDigests)
              || AppUpdater.signerSetCoveredBy(installed, apkDigests);
      state = compatible ? SIGNER_MATCH : SIGNER_MISMATCH;
    }
    AppUpdater.PendingMeta meta = pendingMetaOf(archive, size);
    // v0.1.40 (PayCal v0.6.7 · PadFont v1.3.20 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 같은 한
    // 번의 읽기에서 설치 호환성 필드(패키지명·정규화한 서명 이력 지문·버전 코드)까지 얻는다 — 설치
    // 직전 검사가 아카이브를 다시 읽지 않는다.
    String packageName = archive == null || archive.packageName == null ? "" : archive.packageName;
    AppUpdater.InstallArchive install =
        new AppUpdater.InstallArchive(
            packageName, InstallCheck.normalizeFingerprints(apkDigests), meta.versionCode);
    return new PendingArchive(currentSignerFingerprint(archive), state, meta, install);
  }

  /**
   * v0.1.39: manifest metadata from the one archive PackageInfo read by
   * {@link #readPendingArchive(Context, File)} — fields the platform could not parse stay 0 / "".
   */
  private static AppUpdater.PendingMeta pendingMetaOf(PackageInfo info, long size) {
    int minSdk = 0;
    long code = 0L;
    String versionName = "";
    if (info != null) {
      if (info.applicationInfo != null) minSdk = info.applicationInfo.minSdkVersion;
      if (Build.VERSION.SDK_INT >= 28) code = info.getLongVersionCode();
      else code = info.versionCode;
      versionName = info.versionName == null ? "" : info.versionName.trim();
    }
    return new AppUpdater.PendingMeta(minSdk, code, versionName, size);
  }

  /**
   * v0.1.39: the waiting APK's signer fingerprint and match state read from one archive query
   * and stored in {@link #pendingSignerCache} under path · size · modified time. Called only
   * for an already validated regular (non-link) file.
   * v0.1.39: the same read also fills {@link #pendingMetaCache} when it is missing, and an
   * unreadable archive (empty fingerprint) is NOT cached so the next render retries instead of
   * freezing the state at "확인 불가" (PadGuard v0.3.11 audit parity).
   */
  private static void refreshPendingSignerCache(Context c, File f) {
    boolean metaHit = pendingMetaCache.matches(f);
    AppUpdater.PendingMeta cachedMeta = metaHit ? pendingMetaCache.meta() : null;
    PendingArchive archive = readPendingArchive(c, f);
    if (archive == null) {
      pendingSignerCache.clear();
      pendingMetaCache.clear();
      pendingInstallCache.clear();
      return;
    }
    if (!archive.fingerprint.isEmpty()) {
      pendingSignerCache.store(f, archive.fingerprint, archive.signerState);
    } else {
      pendingSignerCache.clear();
    }
    if (cachedMeta == null && archive.meta != null) pendingMetaCache.store(f, archive.meta);
    pendingInstallCache.store(f, archive.install);
  }

  /**
   * v0.1.39: fills {@link #pendingMetaCache} from one archive read; when the signer cache is
   * missing too the same read fills it as well (one archive read for both caches).
   */
  private static void refreshPendingMetaCache(Context c, File f) {
    boolean signerHit = pendingSignerCache.matches(f);
    PendingArchive archive = readPendingArchive(c, f);
    if (archive == null) {
      pendingMetaCache.clear();
      pendingSignerCache.clear();
      pendingInstallCache.clear();
      return;
    }
    if (!signerHit) {
      if (!archive.fingerprint.isEmpty()) {
        pendingSignerCache.store(f, archive.fingerprint, archive.signerState);
      } else {
        pendingSignerCache.clear();
      }
    }
    if (archive.meta != null) pendingMetaCache.store(f, archive.meta);
    pendingInstallCache.store(f, archive.install);
  }

  /** v0.1.39: PackageManager archive info of a waiting APK with its signing certificates, or null. */
  private static PackageInfo archiveInfo(Context c, File apk) {
    try {
      PackageManager pm = c.getPackageManager();
      return Build.VERSION.SDK_INT >= 33
          ? pm.getPackageArchiveInfo(
              apk.getAbsolutePath(),
              PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES))
          : pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
    } catch (RuntimeException e) {
      return null;
    }
  }

  private static String[] installedSignerDigests(Context c) {
    try {
      PackageManager pm = c.getPackageManager();
      PackageInfo info =
          Build.VERSION.SDK_INT >= 33
              ? pm.getPackageInfo(
                  c.getPackageName(),
                  PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES))
              : pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
      return signerDigests(info);
    } catch (PackageManager.NameNotFoundException | RuntimeException e) {
      return null;
    }
  }

  /**
   * v0.1.23 (SmoothOS v0.4.3 · PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): the installed app's
   * signer cannot change while this process lives (reinstalling kills the process), so a
   * successful non-empty fingerprint is cached for the process lifetime instead of re-querying
   * PackageManager on every re-render. Failures and empty reads are NOT cached, so a transient
   * failure is retried next time.
   */
  private static volatile String installedFingerprintCache = "";

  /**
   * v0.1.21 (PadCTS v1.3.2 cross-patch): short signing-key fingerprint of the installed app
   * (first 8…last 6 hex of the certificate SHA-256), or "" when it cannot be read.
   */
  static String installedSignerFingerprint(Context c) {
    String cached = installedFingerprintCache;
    if (!cached.isEmpty()) return cached;
    try {
      PackageManager pm = c.getPackageManager();
      PackageInfo info =
          Build.VERSION.SDK_INT >= 33
              ? pm.getPackageInfo(
                  c.getPackageName(),
                  PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES))
              : pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
      String fp = currentSignerFingerprint(info);
      if (!fp.isEmpty()) installedFingerprintCache = fp;
      return fp;
    } catch (PackageManager.NameNotFoundException | RuntimeException e) {
      return "";
    }
  }

  /** v0.1.21: short signing-key fingerprint of a verified pending APK, or "". v0.1.39: cached. */
  static String pendingSignerFingerprint(Context c, String fileName) {
    if (!UpdateProvider.isSafeName(fileName)) return "";
    File dir = UpdateProvider.safeUpdatesDir(c);
    if (dir == null) return "";
    File f = new File(dir, fileName);
    // v0.1.39 audit: never follow a symbolic link or special entry for the signer read.
    if (AppUpdater.isSymlink(f) || !AppUpdater.isRegularNoFollow(f)) return "";
    if (!pendingSignerCache.matches(f)) refreshPendingSignerCache(c, f);
    return pendingSignerCache.fingerprint();
  }

  /** The certificate that signed the APK contents (current signer), short fingerprint or "". */
  private static String currentSignerFingerprint(PackageInfo info) {
    if (info == null || info.signingInfo == null) return "";
    Signature[] signers = info.signingInfo.getApkContentsSigners();
    if (signers == null || signers.length == 0) {
      signers = info.signingInfo.getSigningCertificateHistory();
    }
    if (signers == null || signers.length == 0) return "";
    return AppUpdater.shortFingerprint(AppUpdater.sha256Hex(signers[0].toByteArray()));
  }

  private static String[] signerDigests(PackageInfo info) {
    if (info == null || info.signingInfo == null) return null;
    // v1.1.2: a rotated signing key keeps its lineage in getSigningCertificateHistory(); a
    // multi-signer APK has no single history and uses getApkContentsSigners(). Same rule as
    // PadFont's InstallCheck, and since v1.1.3 both apps compare the history as a set the
    // installed signers must be covered by (a rotation lineage keeps the previous key).
    Signature[] signers =
        info.signingInfo.hasMultipleSigners()
            ? info.signingInfo.getApkContentsSigners()
            : info.signingInfo.getSigningCertificateHistory();
    if (signers == null || signers.length == 0) {
      signers = info.signingInfo.getApkContentsSigners();
    }
    if (signers == null || signers.length == 0) return null;
    String[] out = new String[signers.length];
    for (int i = 0; i < signers.length; i++) {
      out[i] = AppUpdater.sha256Hex(signers[i].toByteArray());
    }
    return out;
  }

  // ---------------------------------------------------------------- install

  /** True when the user already allowed PadRemote to open APK install screens. */
  static boolean canInstall(Context c) {
    if (Build.VERSION.SDK_INT < 26) return true;
    try {
      return c.getPackageManager().canRequestPackageInstalls();
    } catch (RuntimeException e) {
      return false;
    }
  }

  /** Opens Settings → Install unknown apps → PadRemote (falls back to app details). */
  static boolean openInstallPermissionSettings(Context c) {
    String pkg = c.getPackageName();
    try {
      Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
      i.setData(Uri.parse("package:" + pkg));
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      c.startActivity(i);
      return true;
    } catch (RuntimeException e) {
      try {
        Intent fallback = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        fallback.setData(Uri.parse("package:" + pkg));
        fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(fallback);
        return true;
      } catch (RuntimeException ignored) {
        return false;
      }
    }
  }

  /**
   * Opens the system APK install screen for the verified APK via ACTION_VIEW with a temporary
   * read grant on the app-private ContentProvider Uri. Returns false when no handler exists.
   */
  static boolean launchInstall(Context c, String fileName) {
    if (!UpdateProvider.isSafeName(fileName)) return false;
    File dir = UpdateProvider.safeUpdatesDir(c);
    if (dir == null) return false;
    File f = new File(dir, fileName);
    // v0.1.39 audit: never hand a symbolic link or special entry to the install screen.
    if (AppUpdater.isSymlink(f) || !AppUpdater.isRegularNoFollow(f)) return false;
    try {
      Uri uri = UpdateProvider.uriFor(fileName);
      Intent i = new Intent(Intent.ACTION_VIEW);
      i.setDataAndType(uri, AppUpdater.APK_MIME);
      i.addFlags(
          Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
      // v1.1.2: the same URI in ClipData keeps the read grant with OEM installers that copy the
      // clip.
      i.setClipData(ClipData.newRawUri("apk", uri));
      // v1.1.6: start the install screen directly and catch ActivityNotFoundException. Since
      // Android 11 (targetSdk 35 here) Intent.resolveActivity() is filtered by package
      // visibility, so it can return null for the system installer even though startActivity()
      // opens it fine (Android's own guidance: invoke the intent and handle the exception). The
      // old resolveActivity gate could refuse a working install with "no installer".
      c.startActivity(i);
      // Keep the pending entry (and the verified file) so the Settings card can reopen the
      // install screen if the user backs out of it.
      return true;
    } catch (android.content.ActivityNotFoundException e) {
      return false;
    } catch (RuntimeException e) {
      return false;
    }
  }
}
