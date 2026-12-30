// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — Liquid Glass UI built on the shared PadFont/PadCTS design system (Views.java).
package dev.warage.padremote;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * PadRemote v0.1.43 — Wi‑Fi PC trackpad, media/clipboard remote, link share and Wake-on-LAN.
 *
 * <p>Three cleanly separated tabs inside the floating crystal-glass capsule bar (v0.1.18:
 * 72 dp bar, 28 dp outer radius / 4 dp padding / 24 dp selection pill, drag + 1.07× grab +
 * spring snap + haptics, no frost blur, specular rim + lens glint on the glass only):
 * <ol>
 *   <li><b>트랙패드</b> — connection badge, large touch canvas (1-finger move, tap left click,
 *       2-finger scroll / tap right click, drag lock), dedicated 좌클릭 / 스크롤 / 우클릭 bar and a
 *       collapsible 감도 조절 panel.
 *   <li><b>미디어 · 전송</b> — sharply separated cards for 미디어 제어 (with a compact YouTube /
 *       Netflix playback row: ← 5s · Space play/pause · → 5s · M mute), 볼륨, 클립보드 · 링크 전송
 *       (send text/link, open URL on the PC, quick URL chips, fetch PC clipboard, recent history),
 *       키보드 · 단축키 (modifier lock Ctrl/Shift/Alt/Win combos, A–Z letter keys and pinned
 *       shortcut chips) and PC 전원 (restart / shutdown behind an opaque confirmation dialog).
 *   <li><b>연결 · 설정</b> — PC 연결 (saved PC profiles for 1-tap switching with each PC's last
 *       connection status, server version and ping RTT; v0.0.7 edit / duplicate buttons; host /
 *       port / token / MAC; Wake-on-LAN button with cause-specific guidance; connect /
 *       disconnect / test, copy the PC server command, v0.0.8 copy connection diagnostics
 *       (token never included; mirrored in the PWA in v0.0.9); v0.0.5 JSON backup export / import
 *       with tokens excluded by default, v0.0.9 schema + exportedAt meta, v0.1.0 export result
 *       PC / chip counts), 트랙패드 동작, 화면 · 테마, 리퀴드 글래스 (2 sliders, dialogs opaque), 언어,
 *       앱 아이콘 (5 choices), 앱 업데이트, v0.1.0 앱 정보 card (version, 4 permission chips,
 *       minimum PC server v0.0.6+, saved-PC count badge).
 * </ol>
 * No root, no hooks, minimal permissions (INTERNET, ACCESS_NETWORK_STATE, VIBRATE,
 * REQUEST_INSTALL_PACKAGES).
 */
public final class MainActivity extends Activity {
  // Bottom capsule tabs.
  private static final String TAB_PAD = "pad";
  private static final String TAB_MEDIA = "media";
  private static final String TAB_SETTINGS = "settings";
  private static final String[] TABS = {TAB_PAD, TAB_MEDIA, TAB_SETTINGS};
  private static final int[] TAB_ICONS = {
    R.drawable.op_ic_trackpad, R.drawable.op_ic_media, R.drawable.op_ic_settings
  };

  private String tab = TAB_PAD;
  private int lastRenderedTabIndex = 0;
  private boolean animateIndicator;
  private boolean scrollToTopNext;
  private int pendingScrollY;

  // In-app update.
  private boolean updateBusy;
  private boolean updateChecking;
  private String updateBusyText = "";
  private String updateNotice;
  private boolean updateNoticeError;
  /**
   * v0.1.30: an informational update notice (a user-cancelled download) — shown with the INFO
   * tone and the cancel title instead of the Done / Something went wrong ones.
   */
  private boolean updateNoticeInfo;
  /** v0.1.30: the busy row's text view, so "다시 시도 1/2" and "취소하는 중…" update in place. */
  private TextView updateBusyView;
  /**
   * v0.1.31: [다운로드 취소] was tapped for the in-flight download — the busy row and the cancel
   * button stay on "취소하는 중…", late progress / retry callbacks are ignored (progress frozen)
   * and a result that arrives after the cancel (CANCEL_TOO_LATE) does not open the install screen.
   */
  private boolean updateCancelRequested;
  /**
   * v0.1.31: accordion key of the collapsible check history — shared "ui" prefs
   * {@code open.update_history} (whitelisted in AccordionPrefs), kept across rotation / restart.
   */
  private static final String KEY_HISTORY_OPEN =
      AccordionPrefs.openPref(AccordionPrefs.UPDATE_HISTORY);
  /**
   * v0.1.39 (PadCTS v1.3.17 · SmoothOS v0.5.2 parity): accordion key of the collapsible download
   * history — shared "ui" prefs {@code open.download_history} (whitelisted in AccordionPrefs).
   */
  private static final String KEY_DL_HISTORY_OPEN =
      AccordionPrefs.openPref(AccordionPrefs.DOWNLOAD_HISTORY);
  /**
   * v0.1.39 (PadCTS v1.3.18 · PayCal v0.6.3 · SmoothOS v0.5.8 parity): record-area compression
   * toggle — shared "ui" prefs {@code update_records_open} (not an open.* accordion key, so the
   * accordion orphan cleanup never touches it). Dropped when either history falls below 3 rows.
   */
  private static final String KEY_UPDATE_RECORDS_OPEN = "update_records_open";
  // v0.1.10: streaming download progress text + one-tap retry of the last failed download.
  private String updateProgressText = "";
  private TextView updateProgressView;
  /** v0.1.39: the UPDATE card's solid horizontal progress bar (driven by UpdateProgress.barState). */
  private ProgressBar updateProgressBarView;
  /**
   * v0.1.39 (PadCTS v1.3.15 parity): last TalkBack announcement bucket handed to the live
   * region ({@link UpdateProgress#announceBucket}) so the contentDescription only changes at
   * 10% / 1 MB boundaries (or on a forced retry / cancel / outcome).
   */
  private int updateAnnounceBucket = -1;
  private AppUpdater.ReleaseInfo updateRetryRelease;
  private String updateRetryVersion = "";
  // v0.1.10: the release currently being downloaded, so a failure can offer 다시 시도.
  private AppUpdater.ReleaseInfo updateDownloadingRelease;

  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final Handler main = new Handler(Looper.getMainLooper());

  private FrameLayout frame;
  private ScrollView scroll;

  // Connection state.
  private boolean connected;
  private String pcName = "";
  private String lastErrorTag;
  private String hostText = "";
  private String portText = String.valueOf(RemoteProtocol.DEFAULT_PORT);
  private String tokenText = "";
  private String macText = "";
  private EditText hostField;
  private EditText portField;
  private EditText tokenField;
  private EditText macField;
  private EditText clipField;
  private EditText keyField;
  // v0.0.3: saved PC profiles and the signature of what the last render was built for
  // (language | dark | width class) so onConfigurationChanged can skip needless rebuilds.
  private List<PcProfiles.Profile> profiles = new ArrayList<>();
  // v0.0.4: modifier lock ("ctrl+shift"), quick chips (URL + shortcut) and per-PC last status.
  private String modifierLock = "";
  private List<QuickChips.Chip> chips = new ArrayList<>();
  // v0.1.15: pinned shortcut chip edit mode — a tap on a pinned chip unpins it right away.
  private boolean chipEditMode = false;
  private List<ProfileStatus.Entry> profileStatuses = new ArrayList<>();
  private String wolNotice;
  private boolean wolNoticeError;
  private TextView connLastView;
  // v0.1.10: token masking (hidden by default), last-connected stamp and one-tap recovery state.
  private boolean tokenRevealed;
  private TextView tokenPreviewView;
  // v0.1.22: short 6-digit one-time pairing code — inline result message under the token field
  // (empty = none) and a guard so a second 연결 tap cannot start a parallel exchange.
  private String pairError = "";
  private TextView pairErrorView;
  private boolean pairingBusy;
  private TextView connLastConnectedView;
  private int recoveryStep = ConnectionRecovery.STEP_NONE;
  private boolean recoveryBusy;
  private boolean recoveryAttempted;
  // v0.1.10: compact 설정 tab — one collapsible group open at a time ("" = all collapsed).
  private String settingsGroup = "";
  /**
   * v0.1.20 (PadCTS v1.3.0 draft parity): typed text of numeric fields that is not applied yet
   * (blank mid-edit or rejected out of range). Kept across onPause, a recreation and a language
   * switch so the field shows the same text and its inline range error again; cleared the moment
   * a valid value is applied (typing, ± step, picker, slider).
   */
  private final java.util.HashMap<String, String> numDrafts = new java.util.HashMap<>();
  private static final String DRAFT_PREFIX = "numDraft:";
  private static final String NUM_PORT_CONN = "port_conn";
  private static final String NUM_CURSOR_SENS = "cursor_sens";
  private static final String NUM_SCROLL_SENS = "scroll_sens";
  private static final String NUM_VOLUME = "volume";
  private static final String NUM_DOCK_OPACITY = "dock_opacity";
  private static final String NUM_CARD_OPACITY = "card_opacity";
  /** v0.1.20: update card release-notes summary length (one-line compact form). */
  private static final int UPDATE_NOTES_MAX_CHARS = 140;
  private String renderedSignature = "";
  // v0.0.5: JSON backup (SAF file picker; tokens excluded unless the user opts in).
  private static final int REQ_BACKUP_EXPORT = 4201;
  private static final int REQ_BACKUP_IMPORT = 4202;
  private boolean backupIncludeTokens;
  private String pendingBackupJson;
  private String pendingBackupName;
  // v0.1.0: how many PC profiles / chips the pending export JSON actually contains (shown in the
  // export result toast + notice). Restored with the pending JSON across a recreate.
  private int pendingBackupProfiles;
  private int pendingBackupChips;
  // v0.0.6: restore result card, PC server compatibility notice and the single tracked dialog.
  private String backupNotice;
  private boolean backupNoticeError;
  private boolean backupNoticeWarning;
  private String serverCompatState = "";
  private String serverCompatVersion = "";
  private Dialog activeDialog;
  /**
   * v0.1.41 (PadGuard v0.3.14 pattern): which [되돌리기] confirmation is showing — "check" ·
   * "download" · "". Saved in onSaveInstanceState ("undoDialog") and re-shown after a recreate
   * while the one-time stash is still valid; any dismissal clears it through dialogDismissHook.
   */
  private String undoDialogKind = "";
  private Runnable dialogDismissHook;
  /**
   * v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): the tag of the filter chip that should get
   * TalkBack focus after the next {@link #render()} rebuilds it — set when a chip or a [기록 요약]
   * shortcut changes a filter, consumed once by render().
   */
  private String pendingChipFocusTag = "";
  // v0.0.8: stylers for the views of the tracked dialog, re-run when the light/dark theme
  // changes while a dialog is still open (Auto theme flipping at sunset, system dark mode…).
  private final List<Runnable> dialogPaletteHooks = new ArrayList<>();
  /**
   * v0.1.12: capped text views of the open dialog (view, sp, font-scale cap). Manifest
   * {@code configChanges} includes {@code fontScale|density}, so changing the system font size
   * or display size mid-dialog does not recreate the activity: those views are re-applied with
   * the new scale (still capped at 1.25x / 1.2x) by {@link #refitActiveDialogText()}. Cleared
   * with the palette hooks when the dialog closes or a new one is built.
   */
  private final List<DialogTextSize> dialogTextSizes = new ArrayList<>();
  /** v0.1.12: the system font scale / density reflected by the last configuration we handled. */
  private float lastFontScale = 1f;
  private float lastDensity = 1f;

  /** v0.1.12: one capped dialog text view (sp + font-scale cap) remembered for live refit. */
  private static final class DialogTextSize {
    final TextView view;
    final int sp;
    final float maxScale;

    DialogTextSize(TextView view, int sp, float maxScale) {
      this.view = view;
      this.sp = sp;
      this.maxScale = maxScale;
    }
  }
  private TextView profileSummaryView;
  private TrackpadView padView;
  private String lastBadgeText = "";
  private TextView badgePillView;
  private TextView badgeSubView;
  private TextView connPillView;

  // Connection latency ping (RTT badge) + automatic reconnect.
  private static final long PING_INTERVAL_MS = 5000L;
  private static final long PING_RETRY_UNAUTHORIZED_MS = 15000L;
  /** v0.1.4: how long a copy button shows "✓ 복사됨" after a successful copy. */
  private static final long COPY_FEEDBACK_MS = 1800L;
  /** v0.1.5: the one copy button currently showing "✓ 복사됨" and its pending restore. */
  private Button copyFeedbackButton;
  private String copyFeedbackLabel;
  private Runnable copyFeedbackTask;
  private final Runnable pingTask = this::sendPing;
  private int rttMs = -1;
  // v0.1.14: recent successful status RTT samples (newest last) for the typical-latency note,
  // plus the one-line connection quality / failure hint views (trackpad badge + PC 연결 card).
  private final List<Integer> rttSamples = new ArrayList<>();
  private TextView badgeQualityView;
  private TextView connQualityView;
  private boolean resumedActivity;
  private boolean pinging;
  private boolean hadConnection;
  private boolean userPausedConnection;
  private boolean releaseDragOnResume;
  // v0.1.9: keyboard (IME) inset state — drives the edge-to-edge bottom padding and keeps the
  // caret (and keyboard) on the field being edited across render() rebuilds.
  private boolean imeShown;
  private int imeBottomPx;

  // Trackpad state.
  private boolean scrollMode;
  private boolean dragLock;
  // v0.1.1: a drag-lock left-button-up that could not be delivered (connection dropped while
  // dragging) is lifted again on the next reconnect. Written from the release thread.
  private volatile boolean dragReleasePending;
  // v0.1.4: a modifier sweep (release_modifiers) that failed while the PC was unreachable (screen
  // paused / tab changed / lock cleared) is sent again on the next successful reply, like
  // dragReleasePending. Written from the sweep thread.
  private volatile boolean modsSweepPending;
  private boolean suppressToggle;
  private Button scrollBtn;

  // Compose fields kept across render().
  private String clipText = "";
  private String keyText = "";
  private int volumeValue = 50;

  // Selectable launcher icon.
  private String iconChoice = IconChoice.DEFAULT_ID;
  private String iconNotice;
  private String iconProblem;

  /** Move / scroll coalescing so a fast finger does not queue hundreds of HTTP requests. */
  private final Object moveLock = new Object();
  private double moveDx;
  private double moveDy;
  private boolean moveFlushing;

  private final Object scrollLock = new Object();
  private double wheelDx;
  private double wheelDy;
  // v0.1.1: sub-notch wheel remainder carried between requests (TrackpadMath.carryWheel), so a
  // slow drag at low scroll sensitivity is not rounded away to 0 on the PC.
  private double wheelRemX;
  private double wheelRemY;
  private boolean scrollFlushing;

  // ---------------------------------------------------------------- lifecycle

  @Override
  protected void attachBaseContext(Context base) {
    super.attachBaseContext(base);
    Languages.apply(base);
    applyOverrideConfiguration(ThemePreference.override(base));
  }

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    Languages.apply(this);
    // v0.1.30 (PadFont v1.3.7 · PadCTS v1.3.9 cross-patch): drop orphan / damaged open.*/help.*
    // accordion prefs once at start — lang, theme, update and other ui prefs stay untouched.
    cleanOrphanAccordionPrefs();
    // v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): one start-up pass over the remembered
    // check and download filters — padded valid keys are migrated once, damaged / unknown /
    // over-long values are removed; a valid choice stays.
    UpdateCenter.cleanUpdateFilterPrefs(this);
    lastFontScale = getResources().getConfiguration().fontScale;
    lastDensity = getResources().getDisplayMetrics().density;
    if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
    frame = new FrameLayout(this);
    frame.setBackground(new AmbientBackground(this));
    if (Build.VERSION.SDK_INT >= 30) {
      frame.setOnApplyWindowInsetsListener(
          (v, insets) -> {
            android.graphics.Insets b =
                insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            // v0.1.9: edge-to-edge (setDecorFitsSystemWindows(false)) — adjustResize no longer
            // shrinks the window for the keyboard, so the frame pads its bottom by the IME inset
            // too and the page ends above the keyboard instead of behind it.
            int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
            v.setPadding(b.left, b.top, b.right, ScreenFit.imeBottomPadding(b.bottom, ime));
            onImeInset(ime);
            return insets;
          });
    }
    setContentView(frame);

    hostText = RemotePrefs.host(this);
    portText = String.valueOf(RemotePrefs.port(this));
    tokenText = RemotePrefs.token(this);
    macText = RemotePrefs.mac(this);
    profiles = RemotePrefs.profiles(this);
    connected = RemotePrefs.connected(this);
    volumeValue = RemotePrefs.volume(this);
    chips = RemotePrefs.chips(this);
    profileStatuses = RemotePrefs.profileStatuses(this);

    if (state != null) {
      tab = normalizeTab(state.getString("tab"));
      lastRenderedTabIndex = tabIndex(tab);
      pendingScrollY = state.getInt("scrollY", 0);
      pcName = state.getString("pcName", "");
      lastErrorTag = state.getString("lastErrorTag");
      // v0.0.8: unsaved edits in the connection fields survive a recreate (theme toggle, process
      // death) instead of snapping back to the last saved preferences.
      hostText = state.getString("hostText", hostText);
      portText = state.getString("portText", portText);
      tokenText = state.getString("tokenText", tokenText);
      wolNotice = state.getString("wolNotice");
      wolNoticeError = state.getBoolean("wolNoticeError", false);
      clipText = state.getString("clipText", "");
      keyText = state.getString("keyText", "");
      macText = state.getString("macText", macText);
      scrollMode = state.getBoolean("scrollMode", false);
      // Never trust a restored drag lock: the previous instance released the PC's left button
      // (onPause / onDestroy), so send one more button-up and start with the lock off.
      if (state.getBoolean("dragLock", false)) releaseButtonAsync();
      dragLock = false;
      iconNotice = state.getString("iconNotice");
      iconProblem = state.getString("iconProblem");
      updateNotice = state.getString("updateNotice");
      updateNoticeError = state.getBoolean("updateNoticeError", false);
      updateNoticeInfo = state.getBoolean("updateNoticeInfo", false);
      backupIncludeTokens = state.getBoolean("backupIncludeTokens", false);
      // v0.0.6: SAF picker state survives a recreate while the system document screen is open,
      // and the result card / compatibility notice survive rotation & process death.
      pendingBackupJson = state.getString("pendingBackupJson");
      pendingBackupName = state.getString("pendingBackupName");
      pendingBackupProfiles = state.getInt("pendingBackupProfiles", 0);
      pendingBackupChips = state.getInt("pendingBackupChips", 0);
      backupNotice = state.getString("backupNotice");
      backupNoticeError = state.getBoolean("backupNoticeError", false);
      backupNoticeWarning = state.getBoolean("backupNoticeWarning", false);
      serverCompatState = state.getString("serverCompatState", "");
      serverCompatVersion = state.getString("serverCompatVersion", "");
      // v0.1.10: token reveal state, recovery outcome and the failed-download retry target.
      tokenRevealed = state.getBoolean("tokenRevealed", false);
      pairError = state.getString("pairError", "");
      if (pairError == null) pairError = "";
      recoveryStep = state.getInt("recoveryStep", ConnectionRecovery.STEP_NONE);
      recoveryAttempted = state.getBoolean("recoveryAttempted", false);
      // v0.1.15: chip edit mode survives a recreate (rotation while unpinning).
      chipEditMode = state.getBoolean("chipEditMode", false);
      // v0.1.14: restore the recent RTT samples so the typical-latency note survives a recreate.
      ArrayList<Integer> savedSamples = state.getIntegerArrayList("rttSamples");
      if (savedSamples != null) {
        rttSamples.clear();
        rttSamples.addAll(savedSamples);
      }
      settingsGroup = state.getString("settingsGroup", "");
      if (settingsGroup == null) settingsGroup = "";
      updateRetryVersion = state.getString("updateRetryVersion", "");
      if (updateRetryVersion != null && !updateRetryVersion.isEmpty()) {
        updateRetryRelease = AppUpdater.fallbackRelease("v" + updateRetryVersion);
      }
      // v0.1.41: remember which [되돌리기] confirmation was showing across a recreate.
      String undoKind = state.getString("undoDialog", "");
      undoDialogKind = "check".equals(undoKind) || "download".equals(undoKind) ? undoKind : "";
    }
    iconChoice = LauncherIcons.selected(this);
    LauncherIcons.sync(this);

    // v0.1.20: restore pending numeric-field drafts saved before a recreation / process death.
    numDrafts.clear();
    if (state != null) {
      for (String k : state.keySet()) {
        if (k != null && k.startsWith(DRAFT_PREFIX)) {
          String v = state.getString(k);
          if (v != null) numDrafts.put(k.substring(DRAFT_PREFIX.length()), v);
        }
      }
    }

    if (UpdateCenter.isDownloadInFlight()) {
      updateBusy = true;
      // v0.1.31: a screen recreated after [다운로드 취소] restores the frozen canceling state
      // (progress is not revived) instead of "업데이트 다운로드 중…".
      updateCancelRequested = UpdateCenter.isDownloadCancelling();
      updateBusyText =
          updateCancelRequested ? UpdateHistory.cancelLine() : Lang.t("update_downloading");
      if (!UpdateCenter.adoptDownload(this::handleUpdateDownloadResult)) {
        updateBusy = false;
        updateCancelRequested = false;
        updateBusyText = "";
      } else {
        // v0.1.39: the recreated screen takes over the throttled progress / retry callbacks of
        // the in-flight worker and reads the immutable snapshot, so the percentage and retry
        // number continue instead of freezing at the recreated state.
        UpdateCenter.setDownloadProgressCallbacks(updateProgressCallback(), updateRetryCallback());
        updateProgressText = UpdateCenter.downloadProgressText();
      }
    } else if (UpdateCenter.isCheckInFlight()) {
      updateChecking = true;
      updateBusy = true;
      updateBusyText = Lang.t("update_checking");
      UpdateCenter.adoptCheck(this::handleAdoptedCheckResult);
    }
    render();
    maybeAutoUpdateCheck();
    // v0.1.41: a recreated screen re-shows the [되돌리기] confirmation while the stash is valid.
    if (state != null) restoreUndoDialogAfterRecreate();
    handleWidgetTapIntent(getIntent());
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    handleWidgetTapIntent(intent);
  }

  /**
   * v0.1.20: a tap on the 1×1 connection status widget opens this activity on the connection /
   * settings tab and asks for one fresh /api/status check for the widget (single attempt, no
   * queue; the whole check runs in StatusWidgetProvider's background thread).
   */
  private void handleWidgetTapIntent(Intent intent) {
    if (intent == null) return;
    try {
      // v0.1.21: accept only the status widget's own action + extra (never a random launcher
      // intent that happens to carry the boolean).
      if (!HomeWidget.ACTION_OPEN_SETTINGS.equals(intent.getAction())) return;
      if (!intent.getBooleanExtra(HomeWidget.EXTRA_OPEN_SETTINGS, false)) return;
      intent.removeExtra(HomeWidget.EXTRA_OPEN_SETTINGS);
      if (!TAB_SETTINGS.equals(tab)) {
        tab = TAB_SETTINGS;
        scrollToTopNext = true;
        render();
      }
      StatusWidgetProvider.checkAll(this);
    } catch (RuntimeException ignored) {
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putString("tab", tab);
    out.putInt("scrollY", currentScrollY());
    out.putString("pcName", pcName);
    out.putString("lastErrorTag", lastErrorTag);
    out.putString("hostText", hostText);
    out.putString("portText", portText);
    out.putString("tokenText", tokenText);
    out.putString("pairError", pairError == null ? "" : pairError);
    if (wolNotice != null) out.putString("wolNotice", wolNotice);
    out.putBoolean("wolNoticeError", wolNoticeError);
    out.putString("clipText", clipText);
    out.putString("keyText", keyText);
    out.putString("macText", macText);
    out.putBoolean("scrollMode", scrollMode);
    out.putBoolean("dragLock", dragLock);
    out.putString("iconNotice", iconNotice);
    out.putString("iconProblem", iconProblem);
    out.putString("updateNotice", updateNotice);
    out.putBoolean("updateNoticeError", updateNoticeError);
    out.putBoolean("updateNoticeInfo", updateNoticeInfo);
    out.putBoolean("backupIncludeTokens", backupIncludeTokens);
    if (pendingBackupJson != null) out.putString("pendingBackupJson", pendingBackupJson);
    if (pendingBackupName != null) out.putString("pendingBackupName", pendingBackupName);
    out.putInt("pendingBackupProfiles", pendingBackupProfiles);
    out.putInt("pendingBackupChips", pendingBackupChips);
    if (backupNotice != null) out.putString("backupNotice", backupNotice);
    out.putBoolean("backupNoticeError", backupNoticeError);
    out.putBoolean("backupNoticeWarning", backupNoticeWarning);
    out.putString("serverCompatState", serverCompatState == null ? "" : serverCompatState);
    out.putString("serverCompatVersion", serverCompatVersion == null ? "" : serverCompatVersion);
    out.putBoolean("tokenRevealed", tokenRevealed);
    out.putInt("recoveryStep", recoveryStep);
    out.putBoolean("recoveryAttempted", recoveryAttempted);
    out.putBoolean("chipEditMode", chipEditMode);
    out.putIntegerArrayList("rttSamples", new ArrayList<>(rttSamples));
    out.putString("settingsGroup", settingsGroup == null ? "" : settingsGroup);
    out.putString("updateRetryVersion", updateRetryVersion == null ? "" : updateRetryVersion);
    // v0.1.41: remember which [되돌리기] confirmation is showing so a recreated screen shows it again.
    out.putString("undoDialog", undoDialogKind);
    // v0.1.20: pending numeric-field drafts survive a recreation / process death.
    for (java.util.Map.Entry<String, String> e : numDrafts.entrySet()) {
      if (e.getKey() != null && e.getValue() != null) {
        out.putString(DRAFT_PREFIX + e.getKey(), e.getValue());
      }
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    resumedActivity = true;
    // v0.1.43 (SmoothOS v0.6.5 패리티 — 설치 상태 캐시 수명주기): 한 번의 PackageInfo 읽기로 설치본의
    // versionCode · lastUpdateTime이 바뀌었는지 보고, 바뀌었으면 설치된 서명 · 버전 캐시와 대기 APK 캐시를
    // 버립니다. 카드의 잦은 다시 그리기는 여전히 PackageManager를 부르지 않습니다.
    UpdateCenter.refreshInstalledState(this);
    applyKeepAwake();
    // v0.1.5: coming back from the background never leaves a copy button stuck on "✓ 복사됨".
    restoreCopyFeedback();
    if (UpdateCenter.waitingInstallPermission(this)
        && UpdateCenter.canInstall(this)
        && !UpdateCenter.pendingApk(this).isEmpty()) {
      UpdateCenter.setWaitingInstallPermission(this, false);
      launchPendingInstall();
    }
    if (releaseDragOnResume) {
      releaseDragOnResume = false;
      render();
    }
    // Quietly confirm the saved connection, measure RTT and keep auto-reconnecting.
    sendPing();
  }

  @Override
  protected void onPause() {
    super.onPause();
    resumedActivity = false;
    applyKeepAwake();
    // v0.1.5: leaving the screen restores the copy button now instead of relying on a delayed
    // callback that may be frozen while paused.
    restoreCopyFeedback();
    main.removeCallbacks(pingTask);
    pinging = false;
    if (padView != null) padView.cancelGesture();
    // Leaving the screen must never leave the PC's left button held down by drag lock.
    if (dragLock) {
      dragLock = false;
      releaseDragOnResume = true;
      releaseButtonAsync();
    }
    // v0.0.4: an armed modifier lock is cleared when the screen pauses and Ctrl/Shift/Alt/Win are
    // swept up on the PC so no modifier is left held there.
    if (!KeyLock.isEmpty(modifierLock)) {
      modifierLock = "";
      sweepModifiersAsync();
    }
  }

  /** Sends Ctrl/Shift/Alt/Win key-up on a daemon thread (the server's release_modifiers sweep). */
  private void sweepModifiersAsync() {
    final RemoteClient c = currentClient();
    // v0.1.4: send whenever a PC is configured, not only while the last status looked reachable.
    // A transient disconnect at pause/tab change used to skip the sweep and leave the PC's
    // modifiers held down; a failed sweep is remembered and retried on the next reply.
    if (!c.isConfigured()) return;
    final RemoteProtocol.Request sweep = RemoteProtocol.releaseModifiers();
    modsSweepPending = true;
    Thread release =
        new Thread(
            () -> {
              boolean ok = false;
              try {
                ok = c.execute(sweep).ok();
              } catch (RuntimeException ignored) {
              }
              modsSweepPending = !ok;
            });
    release.setDaemon(true);
    release.start();
  }

  /** Sends a left button-up on a daemon thread (survives pausing / the worker shutting down). */
  private void releaseButtonAsync() {
    final RemoteClient c = currentClient();
    if (!c.isConfigured()) return;
    final RemoteProtocol.Request up = RemoteProtocol.button("left", false);
    Thread release =
        new Thread(
            () -> {
              boolean ok = false;
              try {
                ok = c.execute(up).ok();
              } catch (RuntimeException ignored) {
              }
              // v0.1.1: a release that could not be delivered (the connection dropped while the
              // drag lock was on) is remembered and lifted again on the next reconnect.
              dragReleasePending = !ok && !dragLock;
            });
    release.setDaemon(true);
    release.start();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    dismissActiveDialog();
    dialogDismissHook = null;
    // v0.0.8: drop the static update callbacks that still point at this activity so a long
    // download / check does not leak the destroyed screen (a recreated one adopts them in
    // onCreate).
    UpdateCenter.abandonDownload();
    UpdateCenter.abandonCheck();
    main.removeCallbacksAndMessages(null);
    // Never leave the PC's left button held down by an active drag lock.
    if (dragLock) {
      dragLock = false;
      releaseButtonAsync();
    }
    worker.shutdownNow();
  }

  @Override
  public void onBackPressed() {
    if (dragLock) {
      setDragLock(false);
      return;
    }
    if (!TAB_PAD.equals(tab)) {
      selectTab(TAB_PAD);
      return;
    }
    super.onBackPressed();
  }

  @Override
  public void onConfigurationChanged(Configuration newConfig) {
    super.onConfigurationChanged(newConfig);
    Languages.apply(this);
    // v0.1.12: fontScale and density are in the manifest's configChanges, so the activity is not
    // recreated when the system font size / display size changes mid-session. Remember the live
    // values (configSignature includes them, so the page rebuilds once), re-fit the open dialog
    // text with the same 1.25x / 1.2x caps and re-measure the dialog window (rotation /
    // multi-window resize keeps the 520dp-capped width in step with the new screen too).
    Configuration cfgNow = newConfig == null ? getResources().getConfiguration() : newConfig;
    float scaleNow = cfgNow.fontScale;
    float densityNow = getResources().getDisplayMetrics().density;
    boolean textMetricsChanged = Math.abs(scaleNow - lastFontScale) > 0.001f
        || Math.abs(densityNow - lastDensity) > 0.001f;
    lastFontScale = scaleNow;
    lastDensity = densityNow;
    resizeActiveDialog();
    if (textMetricsChanged) refitActiveDialogText();
    // v0.0.3: only rebuild when something the page depends on actually changed (language,
    // dark mode, column class, font scale / density). A keyboardHidden-only change used to
    // rebuild the whole page mid-typing and drop the cursor, and an active trackpad gesture was
    // replaced without being cancelled. Now we cancel the gesture first and restore the focused
    // field.
    String signature = configSignature(cfgNow.screenWidthDp);
    if (signature.equals(renderedSignature)) return;
    String focusTag = focusedFieldTag();
    if (padView != null) padView.cancelGesture();
    render();
    restoreFocus(focusTag);
    // v0.0.8: a dialog that was open across the light/dark switch gets the new palette too.
    restyleActiveDialog();
  }

  private String configSignature(int widthDp) {
    Configuration cfg = getResources().getConfiguration();
    return Lang.language()
        + "|"
        + ThemePreference.dark(this)
        + "|"
        + NarrowLayout.languageColumns(widthDp)
        + "|"
        + NarrowLayout.iconColumns(widthDp)
        // v0.1.12: font scale and density rebuild the page once so its capped text is redrawn
        // with the new metrics instead of keeping the px sizes of the previous setting.
        + "|"
        + UiScale.scaleKey(cfg.fontScale)
        + "@"
        + UiScale.densityKey(getResources().getDisplayMetrics().density);
  }

  /** Which text field held focus before a rebuild ("host" … "key"), or null. */
  private String focusedFieldTag() {
    View f = getCurrentFocus();
    if (f == null) return null;
    if (f == hostField) return "host";
    if (f == portField) return "port";
    if (f == tokenField) return "token";
    if (f == macField) return "mac";
    if (f == clipField) return "clip";
    if (f == keyField) return "key";
    return null;
  }

  /**
   * v0.1.9: remembers the keyboard inset and, when the keyboard opens (or changes height),
   * scrolls the page so the focused input field sits above it — on API 30+ the edge-to-edge
   * window is not resized by adjustResize, so a field at the bottom (IP / token / MAC, clipboard,
   * keyboard) used to stay hidden behind the keyboard.
   */
  private void onImeInset(int imeBottom) {
    boolean shown = ScreenFit.imeShown(imeBottom);
    boolean changed = imeBottom != imeBottomPx;
    imeBottomPx = Math.max(0, imeBottom);
    imeShown = shown;
    if (shown && changed && frame != null) {
      frame.post(
          () -> {
            if (frame != null && imeShown) scrollFocusedFieldIntoView();
          });
    }
  }

  /** Scrolls the scrolling page so the field being edited is fully visible above the keyboard. */
  private void scrollFocusedFieldIntoView() {
    View f = getCurrentFocus();
    if (f == null || scroll == null) return;
    if (f != hostField
        && f != portField
        && f != tokenField
        && f != macField
        && f != clipField
        && f != keyField) {
      return;
    }
    if (f.getWidth() <= 0 || f.getHeight() <= 0) return;
    Rect visible = new Rect(0, 0, f.getWidth(), f.getHeight() + Views.dp(this, 16));
    f.requestRectangleOnScreen(visible, true);
  }

  /** v0.1.9: re-opens the keyboard for the field restored after a render() rebuild. */
  private void showKeyboardForCurrentField() {
    final View f = getCurrentFocus();
    if (f == null) return;
    f.post(
        () -> {
          if (f != getCurrentFocus()) return;
          try {
            InputMethodManager imm =
                (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(f, InputMethodManager.SHOW_IMPLICIT);
          } catch (RuntimeException ignored) {
          }
        });
  }

  /** Puts focus (and the caret at the end) back on the field that was being edited. */
  private boolean restoreFocus(String tag) {
    if (tag == null) return false;
    EditText target;
    switch (tag) {
      case "host":
        target = hostField;
        break;
      case "port":
        target = portField;
        break;
      case "token":
        target = tokenField;
        break;
      case "mac":
        target = macField;
        break;
      case "clip":
        target = clipField;
        break;
      case "key":
        target = keyField;
        break;
      default:
        target = null;
    }
    if (target == null) return false;
    target.requestFocus();
    if (target.getText() != null) target.setSelection(target.getText().length());
    return true;
  }

  // ---------------------------------------------------------------- connection helpers

  private boolean configured() {
    return RemoteLink.isValidHost(hostText)
        && !tokenText.trim().isEmpty()
        // v0.1.22: a 6-digit pairing code is exchanged at POST /api/pair first; it is never
        // used as the token for /api/status or control calls.
        && !RemoteLink.isPairCode(tokenText);
  }

  private RemoteClient currentClient() {
    return new RemoteClient(hostText, RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT), tokenText);
  }

  /** True when a request can be sent right now. */
  private boolean ready() {
    if (!configured()) {
      toast(Lang.t("err_not_configured"));
      return false;
    }
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      return false;
    }
    return true;
  }

  private void toast(String text) {
    if (text == null || text.isEmpty()) return;
    Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
  }

  private void haptic(int ms) {
    if (!RemotePrefs.haptics(this)) return;
    try {
      Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
      if (v == null || !v.hasVibrator()) return;
      if (Build.VERSION.SDK_INT >= 26) {
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
      } else {
        v.vibrate(ms);
      }
    } catch (RuntimeException ignored) {
    }
  }

  /** Maps a failed reply to the localized error caption. */
  private String errorText(RemoteProtocol.Reply r) {
    if (r == null) return Lang.t("err_network");
    if (r.transportError) {
      String tag = r.error == null ? "network" : r.error;
      switch (tag) {
        case "timeout":
          return Lang.t("err_timeout");
        case "refused":
          return Lang.t("err_refused");
        case "unknown_host":
          return Lang.t("err_unknown_host");
        default:
          return Lang.t("err_network");
      }
    }
    if (r.code == 401) return Lang.t("err_unauthorized");
    if (r.code == 429) return Lang.t("err_too_many");
    if (r.code == 404) return Lang.t("err_not_found");
    String body = RemoteProtocol.str(r.json(), "error");
    if ("unauthorized".equals(body)) return Lang.t("err_unauthorized");
    return Lang.f("err_http", String.valueOf(r.code));
  }

  /**
   * Applies a reply to the connection state. Returns true when the badge state changed (the
   * caller should re-render to show it).
   */
  private boolean applyConnectionState(RemoteProtocol.Reply r) {
    return applyConnectionState(r, null, -1);
  }

  /**
   * v0.0.7: same as {@link #applyConnectionState(RemoteProtocol.Reply)} and records the PC server
   * version + GET /api/ping round-trip time for the saved-PC caption (null / -1 keeps old values).
   */
  private boolean applyConnectionState(RemoteProtocol.Reply r, String serverVersion, int pingMs) {
    boolean nowOk = r != null && !r.transportError && r.code >= 200 && r.code < 300;
    boolean changed = false;
    if (nowOk) {
      String name = RemoteProtocol.str(r.json(), "name");
      if (!name.isEmpty() && !name.equals(pcName)) {
        pcName = name;
        changed = true;
      }
      if (!connected) {
        connected = true;
        hadConnection = true;
        RemotePrefs.setConnected(this, true);
        changed = true;
        // v0.1.1: a drag-lock button-up that failed while the PC was unreachable is sent now.
        if (dragReleasePending && !dragLock) releaseButtonAsync();
      }
      // v0.1.4: a modifier sweep that could not be delivered is retried on the next successful
      // reply (the sweep itself uses release_modifiers, not applyConnectionState, so no loop).
      if (modsSweepPending) sweepModifiersAsync();
      if (lastErrorTag != null) {
        lastErrorTag = null;
        changed = true;
      }
      recordProfileStatus(true, null, serverVersion, pingMs);
    } else {
      String tag;
      if (r == null) tag = "network";
      else if (r.transportError) tag = r.error == null ? "network" : r.error;
      else if (r.code == 401) tag = "unauthorized";
      else if (r.code == 429) tag = "too_many";
      else tag = "http";
      if (!tag.equals(lastErrorTag)) {
        lastErrorTag = tag;
        changed = true;
      }
      if (connected) {
        connected = false;
        RemotePrefs.setConnected(this, false);
        changed = true;
      }
      recordProfileStatus(false, tag, null, -1);
    }
    applyKeepAwake();
    return changed;
  }

  /**
   * v0.1.17: keep the screen on while connected to the PC (KDE Connect "Keep screen on while
   * using the presenter plugin" benchmark). FLAG_KEEP_SCREEN_ON needs no extra permission and
   * only applies while this activity is resumed; disconnecting, leaving the app or turning the
   * setting off clears the flag so the normal screen timeout returns.
   */
  private void applyKeepAwake() {
    Window w = getWindow();
    if (w == null) return;
    boolean want = resumedActivity && connected && RemotePrefs.keepAwake(this);
    if (want) {
      w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    } else {
      w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
  }

  /** v0.0.4: remembers this PC's last success time / failure tag for the profile captions. */
  private void recordProfileStatus(boolean ok, String tag) {
    recordProfileStatus(ok, tag, null, -1);
  }

  /**
   * v0.0.7: same as above and also stores the server version / ping RTT reported by GET /api/ping
   * (empty version or negative RTT keeps what was recorded before). The preference is rewritten
   * at most once every 30 s unless the server version changed, so a burst of trackpad replies
   * does not hammer SharedPreferences.
   */
  private void recordProfileStatus(boolean ok, String tag, String serverVersion, int pingMs) {
    int port = RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
    String host = RemoteLink.cleanHost(hostText);
    if (!RemoteLink.isValidHost(host) || !RemoteLink.isValidPort(port)) return;
    long now = System.currentTimeMillis();
    ProfileStatus.Entry old = ProfileStatus.find(profileStatuses, host, port);
    String ver = ProfileStatus.cleanVersion(serverVersion);
    boolean versionChanged = !ver.isEmpty() && (old == null || !ver.equals(old.serverVersion));
    if (old != null && old.isOk() == ok && old.tag.equals(ok ? ProfileStatus.OK : ProfileStatus.cleanTag(tag))
        && !versionChanged && now >= old.lastMs && now - old.lastMs < 30000L) {
      // Every trackpad move reply would otherwise rewrite the preference: about one update / 30 s.
      return;
    }
    profileStatuses = ProfileStatus.record(profileStatuses, host, port, ok, tag, now, serverVersion, pingMs);
    RemotePrefs.saveProfileStatuses(this, profileStatuses);
    refreshConnLast();
  }

  /** Caption under the connection status row: "마지막 성공: 3분 전" for the current host:port. */
  private String connLastText() {
    String host = RemoteLink.cleanHost(hostText);
    int port = RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
    ProfileStatus.Entry e = ProfileStatus.find(profileStatuses, host, port);
    long now = System.currentTimeMillis();
    if (e == null) return Lang.t("conn_last_never");
    if (e.everConnected()) {
      // v0.1.3: show the recorded PC server version and ping latency with the last success,
      // the same detail the saved-PC captions carry (ProfileStatus.withServerInfo).
      return ProfileStatus.withServerInfo(
          Lang.f("conn_last_ok", ProfileStatus.ageText(now, e.lastOkMs)), e.serverVersion, e.rttMs);
    }
    if (e.lastMs > 0L) {
      return Lang.f("conn_last_fail", ProfileStatus.ageText(now, e.lastMs));
    }
    return Lang.t("conn_last_never");
  }

  private void refreshConnLast() {
    if (connLastView != null) connLastView.setText(connLastText());
  }

  // ---------------------------------------------------------------- v0.1.10 token mask + recovery

  /** The ProfileStatus record for the endpoint currently in the connection fields, or null. */
  private ProfileStatus.Entry currentStatusEntry() {
    return ProfileStatus.find(
        profileStatuses,
        RemoteLink.cleanHost(hostText),
        RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT));
  }

  /** True when a valid Wake-on-LAN MAC is entered (the recovery plan offers PC 깨우기). */
  private boolean hasSavedMac() {
    return PcProfiles.normalizeMac(macText) != null;
  }

  /** Cowork with the masked token field: "토큰 미리보기: ab••••yz" or "토큰 없음". */
  private String tokenPreviewText() {
    String token = tokenText == null ? "" : tokenText.trim();
    if (token.isEmpty()) return Lang.t("token_masked_empty");
    return Lang.f("token_masked_preview", SecretMask.preview(token, tokenRevealed));
  }

  /** Refreshes the masked token preview in place (no full render while typing). */
  private void refreshTokenPreview() {
    if (tokenPreviewView != null) tokenPreviewView.setText(tokenPreviewText());
  }

  /** Re-applies the password transformation to the token field for the current reveal state. */
  private void applyTokenFieldMask() {
    if (tokenField == null) return;
    int type =
        InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | (tokenRevealed
                ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                : InputType.TYPE_TEXT_VARIATION_PASSWORD);
    tokenField.setInputType(type);
    tokenField.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    if (tokenField.getText() != null) tokenField.setSelection(tokenField.getText().length());
    refreshTokenPreview();
  }

  /** 보기 / 숨기기: flips the token field between masked bullets and plain text. */
  private void toggleTokenReveal() {
    tokenRevealed = !tokenRevealed;
    render();
  }

  /** Copies the raw pairing token to the clipboard with the ✓ 복사됨 button feedback. */
  private void copyTokenFromButton(Button b) {
    String token = tokenText == null ? "" : tokenText.trim();
    if (token.isEmpty()) {
      toast(Lang.t("token_masked_empty"));
      return;
    }
    copyFromButton(b, token, Lang.t("token_copied_toast"));
  }

  /**
   * v0.1.10: moves a pairing URL's token out of the host field into the masked token field and
   * leaves only host/port in the host field (pairing preview never shows the raw token).
   */
  private void absorbPairingLink() {
    String raw = hostText == null ? "" : hostText.trim();
    if (raw.isEmpty()) return;
    RemoteLink.Target parsed = RemoteLink.parsePairingLink(raw);
    if (parsed == null || parsed.token.isEmpty()) return;
    String host = parsed.host;
    int port = RemoteLink.portInHostInput(raw);
    if (port < 0 && parsed.port > 0) port = parsed.port;
    hostText = host == null ? "" : host;
    if (port > 0) portText = String.valueOf(port);
    tokenText = parsed.token;
    tokenRevealed = false;
    if (hostField != null) hostField.setText(hostText);
    if (portField != null) portField.setText(portText);
    if (tokenField != null) tokenField.setText(tokenText);
    applyTokenFieldMask();
  }

  // ---------------------------------------------------------------- v0.1.10 one-tap recovery

  /**
   * v0.1.10 원터치 복구: clears the stale transient error / backoff, checks GET /api/ping and
   * GET /api/status, then shows the clearest next step for the reply — recovered, check the
   * token (focuses the token field), same Wi‑Fi / firewall (or Wake-on-LAN when a MAC is saved),
   * or retry for a server error.
   */
  private void runOneTapRecovery() {
    if (recoveryBusy) return;
    saveInputs();
    String portMsg = portError();
    if (!portMsg.isEmpty()) {
      toast(portMsg);
      render();
      return;
    }
    if (!RemoteLink.isValidHost(hostText)) {
      toast(Lang.t("conn_err_host"));
      return;
    }
    if (RemoteLink.isPairCode(tokenText)) {
      // v0.1.22: exchange the 6-digit code for the token, then continue the recovery probe.
      pairAndThen(true, this::runOneTapRecovery, null);
      return;
    }
    String tokenMsg = tokenError();
    if (!tokenMsg.isEmpty()) {
      toast(tokenMsg);
      return;
    }
    if (dragLock) {
      dragLock = false;
      dragReleasePending = false;
    }
    RemotePrefs.saveConnection(
        this,
        new RemoteLink.Target(
            hostText, RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT), tokenText));
    // Clear the stale transient error / retry backoff and stop the background ping while probing.
    userPausedConnection = false;
    hadConnection = false;
    rttMs = -1;
    recoveryBusy = true;
    recoveryAttempted = false;
    recoveryStep = ConnectionRecovery.STEP_NONE;
    main.removeCallbacks(pingTask);
    render();
    final RemoteClient client = currentClient();
    final boolean macSaved = hasSavedMac();
    runInWorker(
        () -> {
          long p0 = System.nanoTime();
          final RemoteProtocol.Reply ping = client.ping();
          final int pingMs =
              ping.ok()
                  ? (int) Math.max(0L, Math.round((System.nanoTime() - p0) / 1_000_000.0))
                  : -1;
          long s0 = System.nanoTime();
          final RemoteProtocol.Reply status = client.status();
          final int ms =
              (int) Math.max(0L, Math.round((System.nanoTime() - s0) / 1_000_000.0));
          final String sv =
              RemoteProtocol.serverVersion((ping.ok() ? ping : status).json());
          final int step =
              ConnectionRecovery.decideAfterPing(
                  status.ok(), status.code, status.transportError, status.error, macSaved);
          deliver(
              () -> {
                if (!alive()) return;
                recoveryBusy = false;
                recoveryAttempted = true;
                recoveryStep = step;
                if (step == ConnectionRecovery.STEP_OK) {
                  boolean changed = applyConnectionState(status, sv, pingMs);
                  rttMs = ms;
                  recordRttSample(ms);
                  applyServerCompat(status, ping);
                  if (!changed) refreshStatusLabels();
                  toast(Lang.t("recover_ok_toast"));
                  render();
                  scheduleNextPing();
                  return;
                }
                applyConnectionState(status);
                toast(
                    Lang.t(
                        step == ConnectionRecovery.STEP_TOKEN
                            ? "recover_step_token_title"
                            : "recover_still_fail_toast"));
                render();
                if (step == ConnectionRecovery.STEP_TOKEN && tokenField != null) {
                  tokenField.requestFocus();
                  showKeyboardForCurrentField();
                }
              });
        });
  }

  /** PC 깨우기(WOL) from the recovery callout: sends the magic packet with the saved MAC. */
  private void wolFromRecovery() {
    saveInputs();
    if (PcProfiles.normalizeMac(macText) == null) {
      toast(Lang.t("recover_wol_missing"));
      return;
    }
    wakePc();
    toast(Lang.t("recover_wol_sent"));
  }

  /** Wi‑Fi / mobile / none / unknown network state code for the redacted diagnostic report. */
  private String networkStateCode() {
    try {
      android.net.ConnectivityManager cm =
          (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
      if (cm == null) return "unknown";
      android.net.Network n = cm.getActiveNetwork();
      if (n == null) return "none";
      android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(n);
      if (caps == null) return "unknown";
      if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
          || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)) {
        return "wifi";
      }
      if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)) return "mobile";
      return "unknown";
    } catch (RuntimeException e) {
      return "unknown";
    }
  }

  /**
   * v0.1.10: copies the structured diagnostic report (DiagnosticReport): app / server version,
   * ping RTT, last error code, Wi‑Fi state, saved PC and chip counts — with tokens, auth-header
   * values and pairing URL secrets removed and MAC / private IP suffixes masked. No token is
   * passed to the builder (it has no token parameter).
   */
  private void copyDiagnosticReport(Button b) {
    saveInputs();
    String host = RemoteLink.cleanHost(hostText);
    int port = RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
    ProfileStatus.Entry stat = ProfileStatus.find(profileStatuses, host, port);
    PcProfiles.Profile active = matchingProfile();
    DiagnosticReport.Info info = new DiagnosticReport.Info();
    info.appVersion = UpdateCenter.currentVersion(this);
    info.pwa = false;
    info.profileLabel = active == null ? "" : active.displayLabel();
    info.host = host;
    info.port = port;
    info.configured = RemoteLink.isValidHost(host) && !tokenText.trim().isEmpty();
    info.connected = connected;
    info.lastErrorTag = lastErrorTag == null ? "" : lastErrorTag;
    info.serverVersion = serverCompatVersion == null ? "" : serverCompatVersion;
    info.compatState = serverCompatState == null ? "" : serverCompatState;
    info.statusRttMs = rttMs;
    info.pingRttMs = stat == null ? -1 : stat.rttMs;
    info.networkState = networkStateCode();
    info.profileCount = profiles.size();
    info.chipCount = chips.size();
    info.mac = macText == null ? "" : macText;
    info.lastOkMs = stat == null ? 0L : stat.lastOkMs;
    info.lastFailMs = stat == null ? 0L : stat.lastMs;
    info.nowMs = System.currentTimeMillis();
    String text = DiagnosticReport.build(info);
    copyFromButton(b, text, Lang.t("diag_export_copied"));
  }

  private interface ReplyHandler {
    void onReply(RemoteProtocol.Reply r);
  }

  /** Sends one request on the worker thread and reports back on the main thread. */
  private void send(final RemoteProtocol.Request req, final boolean toastOnFail, final ReplyHandler cb) {
    if (req == null) return;
    if (!ready()) return;
    final RemoteClient client = currentClient();
    runInWorker(
        () -> {
          final RemoteProtocol.Reply r = client.execute(req);
          deliver(
              () -> {
                if (!alive()) return;
                boolean changed = applyConnectionState(r);
                if (changed) render();
                else if (!r.ok() && toastOnFail) toast(errorText(r));
                if (!r.ok() && toastOnFail && changed) toast(errorText(r));
                if (cb != null && r.ok()) cb.onReply(r);
              });
        });
  }

  private void action(RemoteProtocol.Request req) {
    send(req, true, null);
  }

  private String statusText() {
    if (connected) {
      return rttMs >= 0
          ? Lang.f("conn_status_on_ms", String.valueOf(rttMs))
          : Lang.t("conn_status_on");
    }
    // v0.1.2: a rejected token (e.g. the PC server was re-issued a new token) is named in the
    // badge itself — "끊김" hid the one fix the user has to make.
    if ("unauthorized".equals(lastErrorTag)) return Lang.t("conn_status_unauthorized");
    if (lastErrorTag != null) return Lang.t("conn_status_off");
    return Lang.t("conn_status_unknown");
  }

  private Boolean statusBool() {
    if (connected) return Boolean.TRUE;
    if (lastErrorTag != null) return Boolean.FALSE;
    return null;
  }

  private String badgeSubtitle() {
    if (connected) {
      String addr = hostText + ":" + RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
      String base = pcName.isEmpty() ? addr : Lang.f("pad_pc_name", pcName) + " · " + addr;
      return rttMs >= 0 ? base + " · " + Lang.f("pad_ping_ms", String.valueOf(rttMs)) : base;
    }
    if ("unauthorized".equals(lastErrorTag)) return Lang.t("pad_unauthorized_hint");
    if (configured() && lastErrorTag != null) {
      return Lang.t("pad_auto_reconnecting");
    }
    return Lang.t("pad_tap_to_settings");
  }

  /** v0.1.14: remembers one successful status RTT for the typical-latency note. */
  private void recordRttSample(int ms) {
    List<Integer> next = ConnectionQuality.addSample(rttSamples, ms);
    rttSamples.clear();
    rttSamples.addAll(next);
  }

  /**
   * v0.1.14: one-line quality summary / failure hint. Empty until a PC is configured, and empty
   * after a manual disconnect (connected=false, no error) so it never claims "연결할 수 없음"
   * when the user chose to disconnect.
   */
  private String qualityLine() {
    if (!configured()) return "";
    if (!connected && (lastErrorTag == null || lastErrorTag.isEmpty())) return "";
    return ConnectionQuality.line(connected, rttMs, rttSamples, lastErrorTag);
  }

  /** Sets the quality line text and hides it while there is nothing to say (not configured). */
  private void applyQualityText(TextView v) {
    if (v == null) return;
    String q = qualityLine();
    v.setText(q);
    v.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
  }

  /** Refreshes the pills / subtitle in place (no full render, so typing is never interrupted). */
  private void refreshStatusLabels() {
    String label = statusText();
    if (badgePillView != null) badgePillView.setText(label);
    if (connPillView != null) connPillView.setText(label);
    if (badgeSubView != null) badgeSubView.setText(headerSubtitle());
    applyQualityText(badgeQualityView);
    applyQualityText(connQualityView);
    refreshConnLast();
    refreshProfileSummary();
    if (padView != null) {
      padView.setHint(Lang.t(connected ? "pad_hint_connected" : "pad_hint_disconnected"));
    }
  }

  /**
   * One /api/status round trip: measures the RTT shown in the badge, flips the connection state
   * and keeps retrying every few seconds so the app reconnects by itself after a Wi-Fi blip.
   */
  private void sendPing() {
    if (!resumedActivity || pinging || !configured() || userPausedConnection) return;
    final RemoteClient client = currentClient();
    final boolean wasConnected = connected;
    pinging = true;
    try {
      runInWorker(
          () -> {
            long t0 = System.nanoTime();
            final RemoteProtocol.Reply r = client.status();
            final int ms = (int) Math.max(0L, Math.round((System.nanoTime() - t0) / 1_000_000.0));
            // v0.0.7: time GET /api/ping as well, so the saved-PC caption can show the server
            // version and the ping round-trip time (the status RTT stays the trackpad badge).
            final RemoteProtocol.Reply ping;
            final int pingMs;
            if (r.ok()) {
              long p0 = System.nanoTime();
              ping = client.ping();
              pingMs = ping.ok()
                  ? (int) Math.max(0L, Math.round((System.nanoTime() - p0) / 1_000_000.0))
                  : -1;
            } else {
              ping = null;
              pingMs = -1;
            }
            final String sv = RemoteProtocol.serverVersion((ping != null && ping.ok() ? ping : r).json());
            deliver(
                () -> {
                  pinging = false;
                  if (!alive()) return;
                  boolean changed = applyConnectionState(r, sv, pingMs);
                  if (r.ok()) {
                    rttMs = ms;
                    recordRttSample(ms);
                    if (applyServerCompat(r, ping)) changed = true;
                    if (hadConnection && !wasConnected) toast(Lang.t("conn_reconnected_toast"));
                    hadConnection = true;
                  } else {
                    rttMs = -1;
                  }
                  if (changed) render();
                  else refreshStatusLabels();
                  scheduleNextPing();
                });
          });
    } catch (RuntimeException rejected) {
      pinging = false; // executor already shut down
    }
  }

  private void scheduleNextPing() {
    main.removeCallbacks(pingTask);
    if (!resumedActivity || !configured() || userPausedConnection) return;
    long delay =
        "unauthorized".equals(lastErrorTag) ? PING_RETRY_UNAUTHORIZED_MS : PING_INTERVAL_MS;
    main.postDelayed(pingTask, delay);
  }

  /**
   * Records the PC server version and compatibility verdict from a status / ping reply
   * (v0.0.6). Returns true when the notice state changed so the caller re-renders the card.
   */
  private boolean applyServerCompat(RemoteProtocol.Reply status, RemoteProtocol.Reply ping) {
    RemoteProtocol.Reply source = ping != null && ping.ok() ? ping : status;
    if (source == null) return false;
    Map<String, Object> json = source.json();
    String sv = RemoteProtocol.serverVersion(json);
    String compat = RemoteProtocol.serverCompatibility(json);
    boolean changed = false;
    if (!sv.isEmpty() && !sv.equals(serverCompatVersion)) {
      serverCompatVersion = sv;
      changed = true;
    }
    if (!compat.equals(serverCompatState)) {
      serverCompatState = compat;
      changed = true;
    }
    return changed;
  }

  /** True when a reachable PC server is older than RemoteProtocol.MIN_SERVER_COMPAT. */
  private boolean serverOutdated() {
    return RemoteProtocol.COMPAT_OUTDATED.equals(serverCompatState)
        || RemoteProtocol.COMPAT_UNKNOWN.equals(serverCompatState);
  }

  /**
   * Parses the connection fields, saves them and tests /api/status. Reports the outcome through
   * the optional callback (true on success, false with a localized reason).
   */
  private interface VerifyDone {
    void done(boolean ok, String detail);
  }

  private void saveInputs() {
    String raw = hostText == null ? "" : hostText.trim();
    RemoteLink.Target parsed = RemoteLink.parsePairingLink(raw);
    String host = parsed.hasHost() ? parsed.host : "";
    int portFromHost = RemoteLink.portInHostInput(raw);
    if (portFromHost > 0) portText = String.valueOf(portFromHost);
    String token = !parsed.token.isEmpty() ? parsed.token : (tokenText == null ? "" : tokenText.trim());
    hostText = host;
    tokenText = token;
  }

  /**
   * v0.1.19: blocks connection actions while the port field holds an invalid value (empty,
   * non-numeric or outside 1~65535) and reports the localized range error instead of silently
   * falling back to the default port.
   */
  private String portError() {
    NumberRules.Result r = NumberRules.parse(portText, NumberRules.PORT_MIN, NumberRules.PORT_MAX);
    return r.valid
        ? ""
        : NumberRules.errorMessage(r, NumberRules.PORT_MIN, NumberRules.PORT_MAX);
  }

  /**
   * v0.1.20 (short 6-digit pairing code review): explicit message for a pairing token problem
   * (1–5 / 7–8 digit numeric code → short_code guidance, too short / too long / bad characters),
   * or "" when the token is usable. v0.1.22: an exact 6-digit code is a valid one-time pairing
   * code ({@link RemoteLink#isPairCode}) and is exchanged at POST /api/pair, so it is not an
   * error here. The token stays text only — leading zeros are kept.
   */
  private String tokenError() {
    String problem = RemoteLink.tokenProblem(tokenText);
    if (RemoteLink.TOKEN_OK.equals(problem)) return "";
    return Lang.t(RemoteLink.tokenErrorKey(problem));
  }

  /** Refreshes the inline 6-digit pairing message in place (no full render while typing). */
  private void refreshPairError() {
    if (pairErrorView == null) return;
    String msg = pairError == null ? "" : pairError;
    pairErrorView.setText(msg);
    pairErrorView.setVisibility(msg.isEmpty() ? View.GONE : View.VISIBLE);
  }

  /**
   * v0.1.22: exchanges the one-time 6-digit pairing code in the token field for the pairing
   * token (POST /api/pair) on the worker lane. On success the returned token replaces the code
   * in the (masked) token field and {@code after} continues the normal connection flow; on
   * failure the localized reason is shown inline under the token field (live region polite),
   * toasted when {@code manual}, and {@code fail} (when given) receives it. The code is left in
   * the field so the user can correct it, and nothing is saved as the token.
   */
  private void pairAndThen(
      final boolean manual, final Runnable after, final VerifyDone fail) {
    if (pairingBusy) return;
    final String code = PairingCode.clean(tokenText);
    if (!RemoteLink.isPairCode(code)) {
      if (after != null) after.run();
      return;
    }
    final String host = RemoteLink.cleanHost(hostText);
    final int port = RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
    pairingBusy = true;
    pairError = "";
    refreshPairError();
    if (manual) toast(Lang.t("pair_busy"));
    final RemoteClient client = new RemoteClient(host, port, "");
    runInWorker(
        () -> {
          final PairingCode.Result result = PairingCode.parse(client.pair(code));
          deliver(
              () -> {
                pairingBusy = false;
                if (!alive()) return;
                if (result.ok) {
                  tokenText = result.token;
                  pairError = "";
                  tokenRevealed = false;
                  if (tokenField != null) tokenField.setText(tokenText);
                  applyTokenFieldMask();
                  toast(Lang.t("pair_ok_toast"));
                  if (after != null) after.run();
                } else {
                  String msg = PairingCode.errorMessage(result.error, result.attemptsLeft);
                  pairError = msg;
                  refreshPairError();
                  if (manual) toast(msg);
                  if (fail != null) fail.done(false, msg);
                  render();
                }
              });
        });
  }

  private void verifyConnection(final boolean manual, final VerifyDone done) {
    userPausedConnection = false;
    saveInputs();
    String portMsg = portError();
    if (!portMsg.isEmpty()) {
      if (manual) {
        toast(portMsg);
        render();
      }
      if (done != null) done.done(false, portMsg);
      return;
    }
    if (!RemoteLink.isValidHost(hostText)) {
      if (manual) {
        toast(Lang.t("conn_err_host"));
        render();
      }
      if (done != null) done.done(false, Lang.t("conn_err_host"));
      return;
    }
    if (RemoteLink.isPairCode(tokenText)) {
      // v0.1.22: a 6-digit code is exchanged for the real token first; the normal verify runs
      // again once tokenText holds the pairing token.
      pairAndThen(manual, () -> verifyConnection(manual, done), done);
      return;
    }
    if (!RemoteLink.isValidToken(tokenText)) {
      if (manual) {
        toast(Lang.t("conn_err_token"));
        render();
      }
      if (done != null) done.done(false, Lang.t("conn_err_token"));
      return;
    }
    String tokenMsg = tokenError();
    if (!tokenMsg.isEmpty()) {
      if (manual) {
        toast(tokenMsg);
        render();
      }
      if (done != null) done.done(false, tokenMsg);
      return;
    }
    RemotePrefs.saveConnection(this, new RemoteLink.Target(hostText, RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT), tokenText));
    RemotePrefs.saveMac(this, macText);
    final RemoteClient client = currentClient();
    runInWorker(
        () -> {
          long t0 = System.nanoTime();
          final RemoteProtocol.Reply r = client.status();
          final int ms = (int) Math.max(0L, Math.round((System.nanoTime() - t0) / 1_000_000.0));
          // v0.0.6: after a successful status, probe GET /api/ping for serverVersion/capabilities
          // (a 0.0.5 server answers 405; compat then falls back to status's "version" field).
          // v0.0.7: time the ping separately — the profile caption shows this RTT in ms.
          final RemoteProtocol.Reply ping;
          final int pingMs;
          if (r.ok()) {
            long p0 = System.nanoTime();
            ping = client.ping();
            pingMs = ping.ok()
                ? (int) Math.max(0L, Math.round((System.nanoTime() - p0) / 1_000_000.0))
                : -1;
          } else {
            ping = null;
            pingMs = -1;
          }
          final String sv = RemoteProtocol.serverVersion((ping != null && ping.ok() ? ping : r).json());
          deliver(
              () -> {
                if (!alive()) return;
                boolean changed = applyConnectionState(r, sv, pingMs);
                rttMs = r.ok() ? ms : -1;
                if (r.ok()) recordRttSample(ms);
                if (r.ok()) {
                  applyServerCompat(r, ping);
                  RemoteProtocol.Reply okReply = r;
                  String name = RemoteProtocol.str(okReply.json(), "name");
                  String ver = RemoteProtocol.str(okReply.json(), "version");
                  if (!name.isEmpty()) pcName = name;
                  if (manual) toast(Lang.f("conn_test_ok", name.isEmpty() ? hostText : name, ver));
                  if (done != null) done.done(true, name);
                } else {
                  String e = errorText(r);
                  if (manual) toast(Lang.f("conn_test_fail", e));
                  if (done != null) done.done(false, e);
                }
                render();
                scheduleNextPing();
              });
        });
  }

  private void connectFromInputs() {
    saveInputs();
    verifyConnection(
        false,
        (ok, detail) -> {
          if (ok) {
            toast(Lang.f("conn_connected_toast", detail == null || detail.isEmpty() ? hostText : detail));
          } else {
            toast(Lang.f("conn_test_fail", detail == null ? "" : detail));
          }
        });
  }

  private void disconnect() {
    if (dragLock) {
      final RemoteClient c = currentClient();
      if (c.isConfigured()) {
        final RemoteProtocol.Request up = RemoteProtocol.button("left", false);
        runInWorker(() -> c.execute(up));
      }
      dragLock = false;
    }
    connected = false;
    lastErrorTag = null;
    rttMs = -1;
    rttSamples.clear();
    hadConnection = false;
    userPausedConnection = true;
    modifierLock = "";
    serverCompatState = "";
    serverCompatVersion = "";
    main.removeCallbacks(pingTask);
    RemotePrefs.setConnected(this, false);
    toast(Lang.t("conn_disconnected_toast"));
    render();
  }

  /**
   * v0.1.4: writes {@code text} to the phone clipboard and reports whether it really worked.
   * The success toast is shown only after the clipboard accepted the text; otherwise the
   * failure message is shown, so the app never claims a copy that never happened.
   */
  private boolean copyToClipboard(String text) {
    try {
      ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
      if (cm == null || text == null) return false;
      cm.setPrimaryClip(ClipData.newPlainText("PadRemote", text));
      return true;
    } catch (RuntimeException e) {
      return false;
    }
  }

  /** Shows the success toast only when {@code copied}; otherwise the honest failure toast. */
  private void copyText(boolean copied, String okToast) {
    toast(copied ? okToast : Lang.t("conn_copy_failed"));
  }

  /**
   * v0.1.4: the copy buttons' success feedback. On a successful copy the button itself turns into
   * "✓ 복사됨" for COPY_FEEDBACK_MS (in addition to the toast), then returns to its label; a
   * failed copy keeps the button and shows the failure toast from {@link #copyText(boolean,
   * String)}.
   *
   * <p>v0.1.5 state consistency: only one button shows the confirmation at a time, and
   * {@link #restoreCopyFeedback()} puts it back immediately on pause / resume, on a render rebuild
   * (rotation, theme) and when the delayed restore fires — so a backgrounded or rotated screen
   * never leaves a disabled "✓ 복사됨" button behind. The delayed restore only touches the button
   * it was scheduled for (and onDestroy clears all handler callbacks).
   */
  private void copyFromButton(final Button b, final String text, final String okToast) {
    if (b == null) return;
    restoreCopyFeedback();
    final String original = String.valueOf(b.getText());
    boolean copied = copyToClipboard(text);
    copyText(copied, okToast);
    if (!copied) return;
    b.setText(Lang.t("copy_done_label"));
    b.setEnabled(false);
    copyFeedbackButton = b;
    copyFeedbackLabel = original;
    copyFeedbackTask =
        () -> {
          if (copyFeedbackButton != b) return;
          if (!alive()) return;
          restoreCopyFeedback();
        };
    main.postDelayed(copyFeedbackTask, COPY_FEEDBACK_MS);
  }

  /**
   * v0.1.5: restores the copy button that is showing "✓ 복사됨" to its original label and enabled
   * state at once, and cancels its pending delayed restore. Safe to call when none is pending.
   */
  private void restoreCopyFeedback() {
    if (copyFeedbackTask != null) main.removeCallbacks(copyFeedbackTask);
    if (copyFeedbackButton != null) {
      copyFeedbackButton.setEnabled(true);
      if (copyFeedbackLabel != null) copyFeedbackButton.setText(copyFeedbackLabel);
    }
    copyFeedbackButton = null;
    copyFeedbackLabel = null;
    copyFeedbackTask = null;
  }

  private void copyServerCommand(Button b) {
    saveInputs();
    int port = RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
    String cmd = RemoteLink.serverCommand(port);
    copyFromButton(b, cmd, Lang.f("conn_cmd_copied", cmd));
  }

  /**
   * v0.0.8: copies the plain-text connection diagnostics (app version, PC endpoint, state, PC
   * server version + compatibility verdict, status / ping RTT and the last success / attempt
   * times). The pairing token is never passed to the builder, so it cannot be in the text.
   */
  private void copyConnectionDiagnostics(Button b) {
    saveInputs();
    String host = RemoteLink.cleanHost(hostText);
    int port = RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
    PcProfiles.Profile active = matchingProfile();
    ProfileStatus.Entry stat = ProfileStatus.find(profileStatuses, host, port);
    boolean configured = RemoteLink.isValidHost(host) && !tokenText.trim().isEmpty();
    String text =
        ConnectionDiagnostics.build(
            UpdateCenter.currentVersion(this),
            active == null ? "" : active.displayLabel(),
            host,
            port,
            configured,
            connected,
            lastErrorTag,
            serverCompatVersion,
            serverCompatState,
            rttMs,
            stat,
            System.currentTimeMillis());
    copyFromButton(b, text, Lang.t("conn_diag_copied"));
  }

  /** Refreshes the saved-PC summary caption in place ("저장됨 N개 · 최근 연결: …"). */
  private void refreshProfileSummary() {
    if (profileSummaryView == null) return;
    if (profiles.isEmpty()) {
      profileSummaryView.setVisibility(View.GONE);
      return;
    }
    profileSummaryView.setVisibility(View.VISIBLE);
    profileSummaryView.setText(
        ProfileStatus.summary(profiles, profileStatuses, System.currentTimeMillis()));
  }

  // ---------------------------------------------------------------- trackpad sending

  private void trackpadMove(float dxPx, float dyPx) {
    if (!connected) return;
    int sens = RemotePrefs.cursorSens(this);
    double[] mv = TrackpadMath.move(dxDp(dxPx), dyPx / density(), sens);
    double cap = TrackpadMath.MAX_MOVE * 2.5;
    synchronized (moveLock) {
      moveDx = clampAbs(moveDx + mv[0], cap);
      moveDy = clampAbs(moveDy + mv[1], cap);
      if (moveFlushing) return;
      moveFlushing = true;
    }
    flushMove();
  }

  private void flushMove() {
    final double dx;
    final double dy;
    synchronized (moveLock) {
      dx = moveDx;
      dy = moveDy;
      moveDx = 0;
      moveDy = 0;
    }
    if (dx == 0 && dy == 0) {
      synchronized (moveLock) {
        moveFlushing = false;
      }
      return;
    }
    final RemoteClient client = currentClient();
    if (!client.isConfigured()) {
      synchronized (moveLock) {
        moveFlushing = false;
      }
      return;
    }
    final RemoteProtocol.Request req = RemoteProtocol.move(dx, dy);
    runInWorker(
        () -> {
          final RemoteProtocol.Reply r = client.execute(req);
          deliver(
              () -> {
                if (!alive()) return;
                boolean changed = applyConnectionState(r);
                boolean more;
                synchronized (moveLock) {
                  more = moveDx != 0 || moveDy != 0;
                  if (!more) moveFlushing = false;
                }
                if (changed) {
                  moveDx = 0;
                  moveDy = 0;
                  moveFlushing = false;
                  render();
                  return;
                }
                if (more) flushMove();
              });
        });
  }

  private void trackpadScroll(float dxPx, float dyPx) {
    if (!connected) return;
    int sens = RemotePrefs.scrollSens(this);
    boolean natural = RemotePrefs.naturalScroll(this);
    double wheelY = TrackpadMath.scrollWheel(dxDp(dxPx), dyPx / density(), sens, natural);
    double wheelX = TrackpadMath.scrollWheelX(dxDp(dxPx), sens, natural);
    double cap = TrackpadMath.MAX_WHEEL * 2.5;
    synchronized (scrollLock) {
      wheelDx = clampAbs(wheelDx + wheelX, cap);
      wheelDy = clampAbs(wheelDy + wheelY, cap);
      if (scrollFlushing) return;
      scrollFlushing = true;
    }
    flushScroll();
  }

  private void flushScroll() {
    final double dx;
    final double dy;
    synchronized (scrollLock) {
      // v0.1.1: send whole notches only and carry the fraction to the next move. The PC turns
      // the delta into int(round(dy)), so sending 0.3 directly used to scroll nothing at all.
      double[] wx = TrackpadMath.carryWheel(wheelRemX, wheelDx);
      double[] wy = TrackpadMath.carryWheel(wheelRemY, wheelDy);
      dx = wx[0];
      dy = wy[0];
      wheelRemX = wx[1];
      wheelRemY = wy[1];
      wheelDx = 0;
      wheelDy = 0;
    }
    if (dx == 0 && dy == 0) {
      synchronized (scrollLock) {
        scrollFlushing = false;
      }
      return;
    }
    final RemoteClient client = currentClient();
    if (!client.isConfigured()) {
      synchronized (scrollLock) {
        scrollFlushing = false;
      }
      return;
    }
    final RemoteProtocol.Request req = RemoteProtocol.scroll(dx, dy);
    runInWorker(
        () -> {
          final RemoteProtocol.Reply r = client.execute(req);
          deliver(
              () -> {
                if (!alive()) return;
                boolean changed = applyConnectionState(r);
                boolean more;
                synchronized (scrollLock) {
                  more = wheelDx != 0 || wheelDy != 0;
                  if (!more) scrollFlushing = false;
                }
                if (changed) {
                  synchronized (scrollLock) {
                    wheelDx = 0;
                    wheelDy = 0;
                    wheelRemX = 0;
                    wheelRemY = 0;
                    scrollFlushing = false;
                  }
                  render();
                  return;
                }
                if (more) flushScroll();
              });
        });
  }

  private void click(String button, int count) {
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      return;
    }
    haptic(10);
    action(RemoteProtocol.click(button, count));
  }

  /** Two-finger pinch → Ctrl+wheel zoom on the PC (+ = zoom in). */
  private void trackpadZoom(int steps) {
    if (!connected) return;
    RemoteProtocol.Request req = RemoteProtocol.zoom(steps);
    if (req == null) return;
    haptic(6);
    send(req, false, null);
  }

  private void setScrollMode(boolean on) {
    scrollMode = on;
    if (padView != null) padView.setScrollMode(on);
    toast(Lang.t(on ? "pad_scroll_on_toast" : "pad_scroll_off_toast"));
    render();
  }

  private void setDragLock(boolean on) {
    if (on == dragLock) return;
    if (on && !ready()) {
      render();
      return;
    }
    RemoteClient client = currentClient();
    dragLock = on;
    haptic(14);
    if (on) {
      dragReleasePending = false;
    } else if (client.isConfigured() && !connected) {
      // v0.1.1: the connection dropped while dragging, so the PC may still hold the left
      // button: send the button-up as soon as the connection is back.
      dragReleasePending = true;
    }
    if (client.isConfigured()) {
      final RemoteProtocol.Request req = RemoteProtocol.button("left", on);
      if (connected) {
        runInWorker(
            () -> {
              final RemoteProtocol.Reply r = client.execute(req);
              deliver(
                  () -> {
                    if (!alive()) return;
                    // v0.1.1: the button-up did not reach the PC — retry it after reconnecting.
                    if (!on) dragReleasePending = !r.ok();
                    boolean changed = applyConnectionState(r);
                    if (changed) render();
                  });
            });
      }
    }
    toast(Lang.t(on ? "pad_drag_on_toast" : "pad_drag_off_toast"));
    render();
  }

  private float density() {
    return getResources().getDisplayMetrics().density;
  }

  private float dxDp(float dxPx) {
    return dxPx / density();
  }

  private static double clampAbs(double v, double limit) {
    if (v > limit) return limit;
    if (v < -limit) return -limit;
    return v;
  }

  // ---------------------------------------------------------------- rendering

  private int ink(int res) {
    return getColor(res);
  }

  private void styleSystemBars() {
    boolean dark = ThemePreference.dark(this);
    Window w = getWindow();
    if (Build.VERSION.SDK_INT >= 30) {
      WindowInsetsController c = w.getInsetsController();
      if (c != null) {
        int mask =
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        c.setSystemBarsAppearance(dark ? 0 : mask, mask);
      }
    } else {
      w.setStatusBarColor(ink(R.color.op_background));
      w.setNavigationBarColor(ink(R.color.op_background));
      View d = w.getDecorView();
      int flags =
          View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
      int cur = d.getSystemUiVisibility();
      d.setSystemUiVisibility(dark ? (cur & ~flags) : (cur | flags));
    }
  }

  private int currentScrollY() {
    if (scroll != null && scroll.getHeight() > 0) return scroll.getScrollY();
    return pendingScrollY;
  }

  private boolean alive() {
    return !isFinishing() && !isDestroyed();
  }

  /**
   * Posts a worker result to the main thread only while the activity is still alive, so a task
   * that finishes after onDestroy() (a slow HTTP timeout, a document picker result) cannot queue
   * a callback that keeps a destroyed activity reachable.
   */
  private void deliver(Runnable action) {
    if (action == null || !alive()) return;
    main.post(action);
  }

  /** Submits a task to the single worker lane; a submission after onDestroy() is ignored. */
  private boolean runInWorker(Runnable task) {
    if (task == null || !alive()) return false;
    try {
      worker.execute(task);
      return true;
    } catch (RuntimeException rejected) {
      return false; // executor already shut down
    }
  }

  /**
   * Runs SAF backup file I/O on its own daemon thread. onDestroy() shuts the shared worker down
   * with shutdownNow(), which used to interrupt an export/import write when the screen was
   * recreated right after the system file picker returned; this thread finishes the file work.
   */
  private void runBackupIo(Runnable task) {
    if (task == null) return;
    Thread io = new Thread(task, "padremote-backup-io");
    io.setDaemon(true);
    io.start();
  }

  /**
   * Shows a dialog and dismisses any dialog this screen already has open, so rapid taps (or an
   * automatic update prompt + a manual check) can never stack two dialogs. The tracked dialog is
   * dismissed in onDestroy() so its window does not leak the activity.
   */
  private void showTrackedDialog(Dialog dialog) {
    if (dialog == null || !alive()) return;
    Dialog previous = activeDialog;
    activeDialog = dialog;
    // v0.1.41 (PadGuard v0.3.14 pattern): one-shot hook run after this dialog closes for any
    // reason (button, back key, outside tap, replacement) — the [되돌리기] confirmation clears its
    // remembered kind here so a later recreate never re-opens a closed dialog.
    final Runnable onDismissed = dialogDismissHook;
    dialogDismissHook = null;
    dialog.setOnDismissListener(
        d -> {
          if (activeDialog == dialog) {
            activeDialog = null;
            dialogPaletteHooks.clear();
            dialogTextSizes.clear();
          }
          if (onDismissed != null) onDismissed.run();
        });
    if (previous != null && previous != dialog) {
      try {
        previous.dismiss();
      } catch (RuntimeException ignored) {
      }
    }
    try {
      dialog.show();
    } catch (RuntimeException ignored) {
      if (activeDialog == dialog) activeDialog = null;
    }
  }

  private void dismissActiveDialog() {
    Dialog d = activeDialog;
    activeDialog = null;
    dialogPaletteHooks.clear();
    dialogTextSizes.clear();
    if (d != null) {
      try {
        d.dismiss();
      } catch (RuntimeException ignored) {
      }
    }
  }

  // ------------------------------------------------ v0.0.8 dialog palette refresh helpers

  /** Clears the palette stylers of the dialog being built (called before its views are made). */
  private void resetDialogPaletteHooks() {
    dialogPaletteHooks.clear();
    dialogTextSizes.clear();
  }

  /** Sets a dialog text color from the current theme and records how to re-apply it. */
  private TextView trackDialogText(TextView v, int colorRes) {
    if (v != null) {
      v.setTextColor(ink(colorRes));
      dialogPaletteHooks.add(() -> v.setTextColor(ink(colorRes)));
    }
    return v;
  }

  /** Sets the opaque dialog surface from the current theme and records how to re-apply it. */
  private void trackDialogBackground(View box) {
    if (box == null) return;
    box.setBackground(LiquidGlassDrawable.dialog(this));
    dialogPaletteHooks.add(() -> box.setBackground(LiquidGlassDrawable.dialog(this)));
  }

  /** Re-applies the theme colors of a dialog input field (text, hint, fill and 1dp border). */
  private void applyDialogFieldPalette(EditText e) {
    if (e == null) return;
    android.graphics.drawable.GradientDrawable fieldBg =
        Views.rounded(this, ink(R.color.op_surface_high), UiSpec.INNER_RADIUS);
    fieldBg.setStroke(Math.max(1, Views.dp(this, 1)), ink(R.color.op_choice_stroke));
    e.setBackground(fieldBg);
    e.setHintTextColor(ink(R.color.op_text_muted));
    e.setTextColor(ink(R.color.op_text));
  }

  /** Tracks a dialog EditText so its palette follows a live theme switch. */
  private EditText trackDialogField(EditText e) {
    if (e != null) {
      applyDialogFieldPalette(e);
      dialogPaletteHooks.add(() -> applyDialogFieldPalette(e));
      // v0.1.12: dialog fields are 14sp capped at 1.2x — remembered for a live font refit.
      rememberDialogText(e, UiScale.INPUT_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    }
    return e;
  }

  /** v0.1.12: dialog field label — theme color + palette hook + capped text remembered for refit. */
  private TextView trackDialogLabel(TextView v, int colorRes) {
    trackDialogText(v, colorRes);
    rememberDialogText(v, Views.CAPTION, UiScale.BUTTON_MAX_FONT_SCALE);
    return v;
  }

  /** Dialog button (same Views style) whose colors follow a live theme switch. */
  private Button dialogButton(
      LinearLayout row, String label, boolean primary, Runnable action) {
    final int fill = primary ? R.color.op_primary : R.color.op_primary_container;
    final int text = primary ? R.color.op_on_primary : R.color.op_on_primary_container;
    Button b =
        primary ? Views.primaryButton(row, label, action) : Views.button(row, label, action);
    // v0.1.11: dialog button text is 14sp capped at 1.25x font scale (Views.styledButton is 40dp).
    sizeDialogText(b, UiScale.DIALOG_BUTTON_SP);
    dialogPaletteHooks.add(() -> Views.applyButtonPalette(b, this, fill, text));
    return b;
  }

  /**
   * v0.1.11: dialog text sizes — the system font scale is honoured only up to
   * {@link UiScale#DIALOG_MAX_FONT_SCALE} (1.25x) so a phone/tablet set to the largest font never
   * pushes the popup title, body text or buttons past the dialog width or height.
   */
  private void sizeDialogText(TextView v, int sp) {
    Views.cappedText(v, this, sp, UiScale.DIALOG_MAX_FONT_SCALE);
    // v0.1.14: remember it so a live font-scale / density change re-fits the open dialog.
    rememberDialogText(v, sp, UiScale.DIALOG_MAX_FONT_SCALE);
  }

  /** v0.1.12: records a capped dialog text view (view, sp, font-scale cap) for refitActiveDialogText(). */
  private void rememberDialogText(TextView v, int sp, float maxScale) {
    if (v != null && sp > 0) dialogTextSizes.add(new DialogTextSize(v, sp, maxScale));
  }

  /**
   * v0.1.12: re-applies every capped text view of the open dialog after the system font size or
   * display density changed mid-dialog (title / body / buttons stay capped at 1.25x, input
   * fields and labels at 1.2x) and re-measures the dialog window.
   */
  private void refitActiveDialogText() {
    Dialog d = activeDialog;
    if (d == null) return;
    for (DialogTextSize s : new ArrayList<>(dialogTextSizes)) {
      try {
        if (s.view != null) Views.cappedText(s.view, this, s.sp, s.maxScale);
      } catch (RuntimeException ignored) {
      }
    }
    resizeActiveDialog();
  }

  /** v0.1.12: re-fits the open dialog window width to the current screen (rotation / resize). */
  private void resizeActiveDialog() {
    Dialog d = activeDialog;
    if (d == null) return;
    try {
      Window w = d.getWindow();
      if (w != null) {
        w.setLayout(dialogWidthPx(), WindowManager.LayoutParams.WRAP_CONTENT);
        View decor = w.getDecorView();
        if (decor != null) decor.requestLayout();
      }
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.12: dialog window width in px — min(520dp, screen width − 32dp), at least 1px. */
  private int dialogWidthPx() {
    int screenW = getResources().getDisplayMetrics().widthPixels;
    int width = Math.min(Views.dp(this, 520), screenW - Views.dp(this, UiSpec.TWO * 2));
    return Math.max(1, width);
  }

  /**
   * v0.0.8: re-applies the light/dark palette to the dialog that is still showing after the
   * system theme flipped (onConfigurationChanged → render). Opaque dialog background, title /
   * body / label text, input fields and buttons are all refreshed in place.
   */
  private void restyleActiveDialog() {
    if (activeDialog == null) return;
    for (Runnable hook : new ArrayList<>(dialogPaletteHooks)) {
      try {
        hook.run();
      } catch (RuntimeException ignored) {
      }
    }
    try {
      Window w = activeDialog.getWindow();
      if (w != null) w.getDecorView().invalidate();
    } catch (RuntimeException ignored) {
    }
  }

  private void render() {
    if (frame == null) return;
    applyKeepAwake();
    // v0.1.5: a rebuild (rotation, theme, language) drops the button a pending "✓ 복사됨" text
    // belonged to; restore it and drop the callback before the views are replaced.
    restoreCopyFeedback();
    // v0.1.9: a rebuild (send result, modifier lock, theme…) used to drop the EditText the user
    // was typing in and close the keyboard; remember the edited field so focus and keyboard stay.
    String editingTag = (imeShown && hasWindowFocus()) ? focusedFieldTag() : null;
    int oldY = scrollToTopNext ? 0 : currentScrollY();
    scrollToTopNext = false;
    pendingScrollY = oldY;
    styleSystemBars();
    frame.setBackground(new AmbientBackground(this));
    frame.removeAllViews();
    hostField = null;
    portField = null;
    tokenField = null;
    macField = null;
    clipField = null;
    keyField = null;
    padView = null;
    scrollBtn = null;
    badgePillView = null;
    badgeSubView = null;
    badgeQualityView = null;
    connQualityView = null;
    connPillView = null;
    connLastView = null;
    connLastConnectedView = null;
    tokenPreviewView = null;
    // v0.1.39: a rebuilt screen drops the old live-region descriptions (idle reset: null) and
    // starts a fresh announcement bucket.
    if (updateProgressView != null) updateProgressView.setContentDescription(null);
    if (updateBusyView != null) updateBusyView.setContentDescription(null);
    updateAnnounceBucket = -1;
    updateProgressView = null;
    updateProgressBarView = null;
    updateBusyView = null;
    profileSummaryView = null;

    LinearLayout shell = new LinearLayout(this);
    shell.setOrientation(LinearLayout.VERTICAL);
    shell.addView(topBar());

    LinearLayout page = Views.page(this);
    buildPage(page);

    scroll = Views.scroll(page);
    scroll.setBackgroundColor(Color.TRANSPARENT);
    shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
    frame.addView(shell, new FrameLayout.LayoutParams(-1, -1));

    int navWidth =
        Math.min(
            Views.dp(this, UiSpec.BAR_MAX_WIDTH),
            Math.max(
                Views.dp(this, UiSpec.BAR_MIN_WIDTH),
                getResources().getDisplayMetrics().widthPixels - Views.dp(this, UiSpec.TWO * 2)));
    FrameLayout.LayoutParams navLp =
        new FrameLayout.LayoutParams(navWidth, Views.dp(this, UiSpec.BAR_HEIGHT));
    navLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
    navLp.bottomMargin = Views.dp(this, UiSpec.BAR_BOTTOM_MARGIN);
    frame.addView(GlassDock.wrap(scroll, buildNavBar()), navLp);
    lastRenderedTabIndex = tabIndex(tab);
    animateIndicator = false;
    renderedSignature = configSignature(getResources().getConfiguration().screenWidthDp);
    // v0.1.20: keep the 1×1 status widget in step with the app (target PC, profile edits/deletes,
    // language/theme rebuild) — re-render from stored state only, no network.
    StatusWidgetProvider.refreshAll(this);
    // v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): move TalkBack focus to the rebuilt filter
    // chip the user just chose (or back to 전체 when a class chip was cleared) and bring it on
    // screen.
    final String chipFocusTag = pendingChipFocusTag;
    pendingChipFocusTag = "";
    if (!chipFocusTag.isEmpty()) {
      final ScrollView chipHost = scroll;
      chipHost.post(
          () -> {
            if (chipHost != scroll) return;
            View chip = chipHost.findViewWithTag(chipFocusTag);
            if (chip != null) focusChipView(chip);
          });
    }

    final ScrollView target = scroll;
    if (oldY > 0) {
      target.addOnLayoutChangeListener(
          new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(
                View v, int left, int top, int right, int bottom,
                int oldLeft, int oldTop, int oldRight, int oldBottom) {
              target.removeOnLayoutChangeListener(this);
              if (target == scroll) target.scrollTo(0, oldY);
            }
          });
    }
    if (editingTag != null && restoreFocus(editingTag)) {
      showKeyboardForCurrentField();
    }
  }

  /**
   * v0.1.18 minimal status header (Apple TV Remote / Things 3 feel): one line — state pill
   * (dot + state) + PC name · latency ms — tappable to open 연결 · 설정, plus the theme toggle.
   *
   * <p>v0.1.19 (PadCTS v1.2.8 parity): the bar is clamped to the same 960 dp centered page as the
   * body and padded with the page side padding, so on a landscape 1280 dp tablet the status pill
   * and theme button share the page's left/right start lines instead of hugging the screen edge.
   */
  private View topBar() {
    LinearLayout bar = Views.clamped(this, NarrowLayout.READABLE_WIDTH_DP);
    bar.setOrientation(LinearLayout.HORIZONTAL);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setMinimumHeight(Views.dp(this, UiSpec.TOUCH_MIN + UiSpec.GROUP_GAP));
    final int side =
        Views.wide(this) ? UiSpec.PAGE_SIDE_WIDE : UiSpec.PAGE_SIDE_NARROW;
    bar.setPadding(
        Views.dp(this, side), Views.dp(this, UiSpec.GROUP_GAP),
        Views.dp(this, side), 0);
    LinearLayout statusArea = new LinearLayout(this);
    statusArea.setOrientation(LinearLayout.HORIZONTAL);
    statusArea.setGravity(Gravity.CENTER_VERTICAL);
    statusArea.setMinimumHeight(Views.dp(this, UiSpec.TOUCH_MIN));
    statusArea.setClickable(true);
    statusArea.setFocusable(true);
    statusArea.setContentDescription(Lang.t("pad_tap_to_settings"));
    statusArea.setOnClickListener(v -> selectTab(TAB_SETTINGS));
    badgePillView = Views.pill(this, statusBool(), statusText());
    statusArea.addView(badgePillView, new LinearLayout.LayoutParams(-2, -2));
    badgeSubView = new TextView(this);
    badgeSubView.setText(headerSubtitle());
    badgeSubView.setTextSize(Views.BODY);
    badgeSubView.setTypeface(Views.medium());
    badgeSubView.setTextColor(ink(R.color.op_text));
    badgeSubView.setSingleLine(true);
    badgeSubView.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1f);
    sp.setMargins(Views.dp(this, UiSpec.GROUP_GAP), 0, Views.dp(this, UiSpec.GROUP_GAP), 0);
    statusArea.addView(badgeSubView, sp);
    bar.addView(statusArea, new LinearLayout.LayoutParams(0, -2, 1f));
    final boolean dark = ThemePreference.dark(this);
    bar.addView(
        Views.iconButton(
            this,
            dark ? R.drawable.op_ic_light_mode : R.drawable.op_ic_dark_mode,
            dark ? Lang.t("theme_to_light") : Lang.t("theme_to_dark"),
            () -> {
              if (updateBusy || updateChecking) {
                toast(Lang.t("back_busy_toast"));
                return;
              }
              ThemePreference.setDark(this, !dark);
              recreate();
            }));
    // Centered wrapper: a MATCH_PARENT child that the Clamped bar shrinks to 960 dp is laid out
    // at the horizontal center with this gravity.
    FrameLayout wrap = new FrameLayout(this);
    wrap.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
    return wrap;
  }

  /** One-line header subtitle: PC name (or PadRemote) · live latency in ms when connected. */
  private String headerSubtitle() {
    String name = pcName == null ? "" : pcName.trim();
    if (name.isEmpty()) name = "PadRemote";
    if (connected && rttMs >= 0) return name + " · " + rttMs + "ms";
    return name;
  }

  private static int logoRes(String id) {
    switch (IconChoice.normalize(id)) {
      case "dark":
        return R.mipmap.ic_launcher_dark_round;
      case "light":
        return R.mipmap.ic_launcher_light_round;
      case "cursor":
        return R.mipmap.ic_launcher_cursor_round;
      case "media":
        return R.mipmap.ic_launcher_media_round;
      default:
        return R.mipmap.ic_launcher_classic_round;
    }
  }

  private static String normalizeTab(String value) {
    return TAB_MEDIA.equals(value) || TAB_SETTINGS.equals(value) ? value : TAB_PAD;
  }

  private static int tabIndex(String value) {
    for (int i = 0; i < TABS.length; i++) {
      if (TABS[i].equals(value)) return i;
    }
    return 0;
  }

  private void selectTab(String next) {
    String target = normalizeTab(next);
    if (target.equals(tab)) return;
    if (dragLock) {
      final RemoteClient c = currentClient();
      if (c.isConfigured()) {
        final RemoteProtocol.Request up = RemoteProtocol.button("left", false);
        runInWorker(() -> c.execute(up));
      }
      dragLock = false;
    }
    // v0.0.4: leaving the keyboard tab disarms the modifier lock and sweeps the PC's modifiers.
    if (!KeyLock.isEmpty(modifierLock)) {
      modifierLock = "";
      sweepModifiersAsync();
    }
    tab = target;
    scrollToTopNext = true;
    animateIndicator = true;
    render();
  }

  /**
   * v0.1.18: floating crystal-glass capsule tab bar (UiSpec: outer radius 28 dp, padding 4 dp,
   * selection pill 24 dp = 28 − 4, height 72 dp, bottom margin 16 dp). Drag across the bar or
   * tap a tab — the translucent glass pill grows to 1.07× while grabbed, springs to the nearest
   * tab and gives a light haptic tick. The selected tab icon/label turn crisp solid while the
   * other tabs stay at ~55 % ink.
   */
  private View buildNavBar() {
    String[] labels = new String[TABS.length];
    for (int i = 0; i < TABS.length; i++) labels[i] = Lang.t("tab_" + TABS[i]);
    return new LiquidGlassTabBar(
        this,
        TABS,
        labels,
        TAB_ICONS,
        tabIndex(tab),
        id -> {
          if (!id.equals(tab)) {
            haptic(8);
            selectTab(id);
          }
        });
  }

  private void buildPage(LinearLayout page) {
    if (TAB_MEDIA.equals(tab)) {
      buildMediaPage(page);
      return;
    }
    if (TAB_SETTINGS.equals(tab)) {
      buildSettingsPage(page);
      return;
    }
    buildPadPage(page);
  }

  private void footer(LinearLayout page) {
    String ver = versionLabel();
    TextView f =
        Views.caption(
            page, "PadRemote" + (ver.isEmpty() ? "" : " " + ver) + Lang.t("footer_credit"));
    f.setGravity(Gravity.CENTER_HORIZONTAL);
    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) f.getLayoutParams();
    lp.setMargins(0, Views.dp(this, UiSpec.TWO), 0, Views.dp(this, UiSpec.SECTION_GAP));
  }

  private String versionLabel() {
    try {
      String v =
          Build.VERSION.SDK_INT >= 33
              ? getPackageManager()
                  .getPackageInfo(getPackageName(), PackageManager.PackageInfoFlags.of(0))
                  .versionName
              : getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
      return v == null || v.trim().isEmpty() ? "" : "v" + v.trim();
    } catch (PackageManager.NameNotFoundException | RuntimeException e) {
      return "";
    }
  }

  // ---------------------------------------------------------------- shared small views

  private LinearLayout hrow(LinearLayout parent, int topDp) {
    LinearLayout row = Views.cappedRow(this, UiScale.ACTION_ROW_MAX_DP);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, Views.dp(this, topDp), 0, 0);
    parent.addView(row, p);
    return row;
  }

  /**
   * A slim, 40 dp-tall grid button that fits four across even at 360 dp (shortcut keys).
   * v0.1.11: 12sp text capped at 1.2x font scale (was 12.5sp / 48dp).
   */
  private Button gridButton(LinearLayout row, String label, boolean danger, Runnable action) {
    Button b = new Button(this);
    b.setText(label);
    b.setAllCaps(false);
    Views.cappedText(b, this, UiScale.KEY_BUTTON_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    b.setTypeface(Views.medium());
    b.setTextColor(ink(danger ? R.color.op_danger : R.color.op_on_primary_container));
    b.setStateListAnimator(null);
    b.setBackgroundTintList(null);
    b.setBackground(
        new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(0x33000000),
            Views.rounded(
                this,
                ink(danger ? R.color.op_danger_container : R.color.op_primary_container),
                UiSpec.INNER_RADIUS),
            null));
    b.setMinHeight(Views.dp(this, UiSpec.BUTTON_HEIGHT));
    b.setMinimumHeight(Views.dp(this, UiSpec.BUTTON_HEIGHT));
    b.setMinimumWidth(0);
    b.setPadding(
        Views.dp(this, UiSpec.GROUP_GAP), Views.dp(this, UiSpec.GROUP_GAP),
        Views.dp(this, UiSpec.GROUP_GAP), Views.dp(this, UiSpec.GROUP_GAP));
    b.setSingleLine(true);
    b.setEllipsize(TextUtils.TruncateAt.END);
    b.setOnClickListener(v -> action.run());
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
    // 8 dp gap between adjacent keys (right margin only); the left edge stays on one start line.
    p.setMargins(0, 0, Views.dp(this, UiSpec.BUTTON_GAP), 0);
    row.addView(b, p);
    return b;
  }

  /** gridButton with a long-press hook (v0.0.4: long-press a key to pin it as a shortcut chip). */
  private Button gridButton(
      LinearLayout row, String label, boolean danger, Runnable action, Runnable onLongPress) {
    Button b = gridButton(row, label, danger, action);
    if (onLongPress != null) {
      b.setOnLongClickListener(
          v -> {
            onLongPress.run();
            return true;
          });
    }
    return b;
  }

  /**
   * v0.1.13: a one-line shortcut-preset strip. The strip is a horizontal ScrollView, so on a
   * 360dp phone the preset pills keep their full label and scroll sideways instead of wrapping
   * or being clipped; on a tablet in landscape every pill fits in one row.
   */
  private LinearLayout presetStrip(LinearLayout parent) {
    HorizontalScrollView scroll = new HorizontalScrollView(this);
    scroll.setHorizontalScrollBarEnabled(false);
    scroll.setFillViewport(true);
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    scroll.addView(row, new android.view.ViewGroup.LayoutParams(-2, -2));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    parent.addView(scroll, lp);
    return row;
  }

  /** A compact, single-line preset pill (36dp, 12sp capped 1.2x, WRAP_CONTENT so text is never cut). */
  private void addPresetButton(LinearLayout row, final ShortcutPresets.Preset preset) {
    Button b = new Button(this);
    b.setText(preset.label());
    b.setAllCaps(false);
    Views.cappedText(b, this, UiScale.KEY_BUTTON_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    b.setTypeface(Views.medium());
    b.setTextColor(ink(R.color.op_on_primary_container));
    b.setStateListAnimator(null);
    b.setBackgroundTintList(null);
    b.setBackground(
        new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(0x33000000),
            Views.rounded(this, ink(R.color.op_primary_container), UiSpec.PILL_RADIUS),
            null));
    b.setMinHeight(Views.dp(this, UiSpec.BUTTON_HEIGHT));
    b.setMinimumHeight(Views.dp(this, UiSpec.BUTTON_HEIGHT));
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    b.setPadding(
        Views.dp(this, UiSpec.TWO), Views.dp(this, UiSpec.GROUP_GAP),
        Views.dp(this, UiSpec.TWO), Views.dp(this, UiSpec.GROUP_GAP));
    b.setSingleLine(true);
    b.setEllipsize(null);
    b.setOnClickListener(v -> presetTap(preset));
    if (ShortcutPresets.pinnable(preset)) {
      // Unified Remote "Quick Actions" benchmark: long-press a favourite preset to pin it in
      // "내 단축키 칩" so it stays one tap away with the user's own shortcuts.
      b.setOnLongClickListener(
          v -> {
            pinKeyChip(preset.action, preset.label());
            return true;
          });
    }
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
    p.setMargins(0, 0, Views.dp(this, UiSpec.BUTTON_GAP), 0);
    row.addView(b, p);
  }

  /**
   * v0.1.13: sends one preset through the same whitelist as the key grid. A preset is already a
   * complete combo (or a media key), so an armed modifier lock cannot join it — it is cleared
   * with the same notice a non-combo key shows.
   */
  private void presetTap(ShortcutPresets.Preset preset) {
    haptic(8);
    RemoteProtocol.Request req = ShortcutPresets.request(preset);
    if (req == null) return;
    boolean locked = !KeyLock.isEmpty(modifierLock);
    if (locked && !preset.media) {
      modifierLock = "";
      toast(Lang.t("keylock_combo_unsupported"));
    }
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      if (locked) render();
      return;
    }
    send(req, true, null);
    if (locked) render();
  }

  private void addSpacer(LinearLayout row) {
    row.addView(new View(this), new LinearLayout.LayoutParams(0, -2, 1f));
  }

  private EditText editField(
      LinearLayout parent, String value, String hint, int inputType, boolean multiLine, int maxLines) {
    EditText e = new EditText(this);
    e.setHint(hint);
    e.setText(value == null ? "" : value);
    e.setHintTextColor(ink(R.color.op_text_muted));
    e.setTextColor(ink(R.color.op_text));
    e.setTextSize(Views.BODY);
    // v0.1.18: 14sp capped at 1.2x font scale, 48dp min height, 16x8dp padding, 8dp inner radius.
    Views.cappedText(e, this, UiScale.INPUT_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    // v0.0.5: visible 1dp border (choice-stroke ≥3:1 in both themes) so a text field is
    // recognisable without relying on the faint surface-high fill alone.
    android.graphics.drawable.GradientDrawable fieldBg =
        Views.rounded(this, ink(R.color.op_surface_high), UiSpec.INNER_RADIUS);
    fieldBg.setStroke(Math.max(1, Views.dp(this, 1)), ink(R.color.op_choice_stroke));
    e.setBackground(fieldBg);
    e.setPadding(
        Views.dp(this, UiSpec.TWO), Views.dp(this, UiSpec.GROUP_GAP),
        Views.dp(this, UiSpec.TWO), Views.dp(this, UiSpec.GROUP_GAP));
    e.setMinHeight(Views.dp(this, UiScale.FIELD_MIN_HEIGHT_DP));
    e.setInputType(inputType);
    if (multiLine) {
      e.setSingleLine(false);
      e.setMaxLines(maxLines);
      e.setMinLines(2);
      e.setGravity(Gravity.TOP | Gravity.START);
    } else {
      e.setSingleLine(true);
      e.setImeOptions(EditorInfo.IME_ACTION_DONE);
    }
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, Views.dp(this, UiSpec.GROUP_GAP));
    parent.addView(e, p);
    return e;
  }

  private TextView fieldLabel(LinearLayout parent, String text) {
    TextView t = new TextView(this);
    t.setText(text);
    t.setTextSize(Views.CAPTION);
    Views.cappedText(t, this, Views.CAPTION, UiScale.BUTTON_MAX_FONT_SCALE);
    t.setTypeface(Views.medium());
    t.setTextColor(ink(R.color.op_text_secondary));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.setMargins(0, Views.dp(this, UiSpec.TWO), 0, 0);
    parent.addView(t, p);
    return t;
  }

  // ------------------------------------------------ v0.1.19 unified numeric fields
  // Every numeric input in the app (port, cursor/scroll sensitivity, volume, glass transparency)
  // uses the same three ways to change it:
  //   1) tap the number → wheel picker dialog (NumberPicker; its own number stays directly
  //      editable with the numeric keypad — FOCUS_AFTER_DESCENDANTS, never FOCUS_BLOCK_DESCENDANTS)
  //   2) [−] / [+] buttons or the wheel → one-step ±1 adjust
  //   3) the number itself is an editable numeric EditText (tap → numeric keypad)
  // A typed value outside the allowed range is NEVER silently clamped: the field shows
  // "잘못된 값입니다 (허용 범위: 1~65535)" inline (NumberRules.errorMessage) and the value is not
  // applied until it is valid; 확인 / 연결 / 저장 are blocked with the same message.

  /** Receives a validated number from a numeric field or its picker. */
  private interface IntCallback {
    void apply(int value);
  }

  /** v0.1.19: one numeric field — editable number + [−]/[+] 1-step + picker + inline range error. */
  private final class NumField {
    final int min;
    final int max;
    final String title;
    final String suffix;
    final String a11yKey;
    EditText edit;
    TextView error;
    IntCallback onValid;
    int lastValid;
    boolean valid = true;
    boolean quiet;
    /** v0.1.20: draft key in {@code numDrafts} ("" = not persisted, e.g. a dialog field). */
    String key = "";

    NumField(int min, int max, String title, String suffix, String a11yKey, int value) {
      this.min = min;
      this.max = max;
      this.title = title == null ? "" : title;
      this.suffix = suffix == null ? "" : suffix;
      this.a11yKey = a11yKey == null ? "" : a11yKey;
      this.lastValid = Math.max(min, Math.min(max, value));
    }

    String raw() {
      return edit == null || edit.getText() == null ? "" : edit.getText().toString();
    }

    NumberRules.Result result() {
      return NumberRules.parse(raw(), min, max);
    }

    /**
     * Validates the typed text: shows the inline range error and returns false (nothing is
     * applied) while the value is empty / not a number / out of range.
     */
    boolean validate() {
      NumberRules.Result r = result();
      valid = r.valid;
      String msg = r.valid ? "" : NumberRules.errorMessage(r, min, max);
      if (error != null) {
        error.setText(msg);
        error.setVisibility(msg.isEmpty() ? View.GONE : View.VISIBLE);
      }
      if (edit != null) edit.setTextColor(ink(r.valid ? R.color.op_text : R.color.op_danger));
      if (r.valid) {
        lastValid = r.value;
        // v0.1.20: a valid value is applied now, so its pending draft is dropped.
        if (!key.isEmpty()) numDrafts.remove(key);
        String shown = r.value + suffix;
        if (edit != null) {
          edit.setContentDescription(
              a11yKey.isEmpty() ? (title + " " + shown) : Lang.f(a11yKey, shown));
        }
        if (!quiet && onValid != null) onValid.apply(r.value);
      } else if (!key.isEmpty()) {
        // v0.1.20: blank / rejected text is kept as a draft (restored after onPause, recreation or
        // a language switch with its inline range error; never applied while invalid).
        // v0.1.21: cleaned/capped by NumberRules.draftText (trim before length cap).
        numDrafts.put(key, NumberRules.draftText(raw()));
      }
      return r.valid;
    }

    /** Writes a clamped value into the field and applies it once it validates. */
    void setValue(int value) {
      int v = Math.max(min, Math.min(max, value));
      quiet = true;
      if (edit.getText() == null || !String.valueOf(v).contentEquals(edit.getText())) {
        edit.setText(String.valueOf(v));
      } else if (edit.getSelectionStart() < 0) {
        edit.setSelection(edit.getText().length());
      }
      quiet = false;
      lastValid = v;
      validate();
    }

    /** [−] / [+] (or the dialog's step buttons): move ±1 inside the range and apply. */
    void stepBy(int delta) {
      NumberRules.Result r = result();
      int current = r.valid ? r.value : lastValid;
      setValue(NumberRules.step(current, delta, min, max));
    }
  }

  /** Compact 48dp [−]/[+] or picker button for numeric fields. */
  private Button numStepButton(String label, String desc, Runnable action) {
    Button b = new Button(this);
    b.setText(label);
    b.setAllCaps(false);
    Views.cappedText(b, this, UiScale.BUTTON_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    b.setTypeface(Views.medium());
    b.setTextColor(ink(R.color.op_on_primary_container));
    b.setStateListAnimator(null);
    b.setBackgroundTintList(null);
    b.setBackground(
        new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(0x33000000),
            Views.rounded(this, ink(R.color.op_primary_container), UiSpec.INNER_RADIUS),
            null));
    b.setMinHeight(Views.dp(this, UiSpec.BUTTON_HEIGHT));
    b.setMinimumHeight(Views.dp(this, UiSpec.BUTTON_HEIGHT));
    b.setMinWidth(Views.dp(this, UiSpec.TOUCH_MIN));
    b.setMinimumWidth(Views.dp(this, UiSpec.TOUCH_MIN));
    b.setPadding(
        Views.dp(this, UiSpec.GROUP_GAP), 0, Views.dp(this, UiSpec.GROUP_GAP), 0);
    b.setSingleLine(true);
    b.setEllipsize(null);
    b.setContentDescription(desc);
    b.setOnClickListener(
        v -> {
          haptic(8);
          action.run();
        });
    return b;
  }

  private LinearLayout.LayoutParams numStepLp(boolean gapAfter) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
    if (gapAfter) p.setMargins(0, 0, Views.dp(this, UiSpec.BUTTON_GAP), 0);
    return p;
  }

  /** Numeric EditText shared by every numeric field (numeric keypad, select-all on focus). */
  private EditText numEditText(int value, String hint) {
    EditText edit = new EditText(this);
    edit.setHint(hint);
    edit.setText(String.valueOf(value));
    edit.setInputType(InputType.TYPE_CLASS_NUMBER);
    edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
    edit.setSingleLine(true);
    edit.setSelectAllOnFocus(true);
    edit.setGravity(Gravity.CENTER);
    Views.cappedText(edit, this, UiScale.INPUT_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    edit.setTextColor(ink(R.color.op_text));
    edit.setHintTextColor(ink(R.color.op_text_muted));
    android.graphics.drawable.GradientDrawable bg =
        Views.rounded(this, ink(R.color.op_surface_high), UiSpec.INNER_RADIUS);
    bg.setStroke(Math.max(1, Views.dp(this, 1)), ink(R.color.op_choice_stroke));
    edit.setBackground(bg);
    edit.setPadding(
        Views.dp(this, UiSpec.GROUP_GAP), Views.dp(this, UiSpec.GROUP_GAP),
        Views.dp(this, UiSpec.GROUP_GAP), Views.dp(this, UiSpec.GROUP_GAP));
    edit.setMinHeight(Views.dp(this, UiScale.FIELD_MIN_HEIGHT_DP));
    edit.setMinimumHeight(Views.dp(this, UiScale.FIELD_MIN_HEIGHT_DP));
    edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    return edit;
  }

  /**
   * v0.1.19: builds one unified numeric field row: [−] [editable number] (suffix) [+] [선택],
   * followed by an inline error line (polite live region) that appears only while the typed
   * value is invalid. The field starts at {@code value} clamped into [min, max].
   */
  private NumField numField(
      LinearLayout parent,
      String title,
      String suffix,
      int value,
      final int min,
      final int max,
      final String a11yKey,
      final IntCallback onValid,
      boolean withPicker,
      final String draftKey) {
    final NumField f = new NumField(min, max, title, suffix, a11yKey, value);
    f.onValid = onValid;
    f.key = draftKey == null ? "" : draftKey;
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);

    row.addView(numStepButton("−", Lang.t("num_dec"), () -> f.stepBy(-1)), numStepLp(true));

    EditText edit = numEditText(f.lastValid, title);
    f.edit = edit;
    // v0.1.20 (PadCTS v1.3.0 draft parity): a pending draft (blank mid-edit or rejected out of
    // range) is restored instead of the saved value — the same text and range error come back
    // after onPause, a recreation and a language switch, and the invalid value is never applied.
    String draftText = f.key.isEmpty() ? null : numDrafts.get(f.key);
    NumberRules.Draft restored =
        draftText == null ? null : NumberRules.Draft.of(draftText, min, max);
    if (restored != null && restored.pending()) {
      edit.setText(restored.text);
      if (edit.getText() != null) edit.setSelection(edit.getText().length());
    }
    LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, -2, 1f);
    elp.setMargins(0, 0, Views.dp(this, UiSpec.BUTTON_GAP), 0);
    row.addView(edit, elp);

    if (!f.suffix.isEmpty()) {
      TextView sfx = new TextView(this);
      sfx.setText(f.suffix);
      Views.cappedText(sfx, this, Views.BODY, UiScale.BUTTON_MAX_FONT_SCALE);
      sfx.setTypeface(Views.medium());
      sfx.setTextColor(ink(R.color.op_text_secondary));
      LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
      slp.setMargins(0, 0, Views.dp(this, UiSpec.BUTTON_GAP), 0);
      row.addView(sfx, slp);
    }

    row.addView(numStepButton("+", Lang.t("num_inc"), () -> f.stepBy(+1)), numStepLp(withPicker));

    if (withPicker) {
      Button pick =
          numStepButton(Lang.t("num_pick_btn"), Lang.t("num_pick"), () -> openNumberPicker(f));
      row.addView(pick, new LinearLayout.LayoutParams(-2, -2));
    }

    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
    rp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    parent.addView(row, rp);

    TextView error = new TextView(this);
    Views.cappedText(error, this, Views.CAPTION, UiScale.BUTTON_MAX_FONT_SCALE);
    error.setTextColor(ink(R.color.op_danger));
    error.setVisibility(View.GONE);
    error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, -2);
    ep.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    parent.addView(error, ep);
    f.error = error;

    edit.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            if (f.quiet) return;
            f.validate();
          }
        });
    f.quiet = true;
    f.validate();
    f.quiet = false;
    return f;
  }

  /** Recursively finds the first EditText inside a view tree (the NumberPicker's own input). */
  private static EditText findEditText(View v) {
    if (v instanceof EditText) return (EditText) v;
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) {
        EditText e = findEditText(g.getChildAt(i));
        if (e != null) return e;
      }
    }
    return null;
  }

  /**
   * v0.1.19: wheel picker for one numeric field — NumberPicker wheel (scroll = ±1), [−]/[+] step
   * buttons, a direct-entry numeric field (tap the number → keypad) and [취소]/[확인]. The
   * NumberPicker's own text input stays editable (FOCUS_AFTER_DESCENDANTS) and BOTH that input and
   * the direct-entry field are validated with NumberRules: an out-of-range number shows
   * "잘못된 값입니다 (허용 범위: …)" and [확인] refuses to apply it until it is valid again.
   */
  private void openNumberPicker(final NumField field) {
    if (field == null || !alive()) return;
    final int start = field.result().valid ? field.result().value : field.lastValid;
    final DialogFrame tf = startDialogFrame(Lang.f("num_pick_title", field.title));
    final Dialog dialog = tf.dialog;
    final LinearLayout body = tf.body;

    final NumberPicker wheel = new NumberPicker(this);
    wheel.setMinValue(field.min);
    wheel.setMaxValue(field.max);
    wheel.setValue(Math.max(field.min, Math.min(field.max, start)));
    wheel.setWrapSelectorWheel(false);
    wheel.setFormatter(v -> String.valueOf(v));
    wheel.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
    wheel.setContentDescription(field.title);
    body.addView(wheel, new LinearLayout.LayoutParams(-1, Views.dp(this, 168)));

    final EditText direct = trackDialogField(editField(
        body,
        String.valueOf(start),
        Lang.t("num_direct_hint"),
        InputType.TYPE_CLASS_NUMBER,
        false,
        1));
    direct.setGravity(Gravity.CENTER);
    direct.setSelectAllOnFocus(true);
    direct.setContentDescription(Lang.t("num_direct_hint"));

    LinearLayout stepRow = new LinearLayout(this);
    stepRow.setOrientation(LinearLayout.HORIZONTAL);
    stepRow.setGravity(Gravity.CENTER_VERTICAL);
    Button dec =
        numStepButton(
            "−",
            Lang.t("num_dec"),
            () -> wheel.setValue(NumberRules.step(wheel.getValue(), -1, field.min, field.max)));
    stepRow.addView(dec, numStepLp(true));
    Button inc =
        numStepButton(
            "+",
            Lang.t("num_inc"),
            () -> wheel.setValue(NumberRules.step(wheel.getValue(), +1, field.min, field.max)));
    stepRow.addView(inc, new LinearLayout.LayoutParams(-2, -2));
    LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(-1, -2);
    srp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    body.addView(stepRow, srp);

    final TextView err = new TextView(this);
    Views.cappedText(err, this, Views.CAPTION, UiScale.DIALOG_MAX_FONT_SCALE);
    err.setTextColor(ink(R.color.op_danger));
    err.setVisibility(View.GONE);
    err.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    LinearLayout.LayoutParams erp = new LinearLayout.LayoutParams(-1, -2);
    erp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    body.addView(err, erp);

    TextView hint = new TextView(this);
    Views.cappedText(hint, this, Views.CAPTION, UiScale.DIALOG_MAX_FONT_SCALE);
    hint.setText(Lang.f("num_pick_hint", NumberRules.rangeText(field.min, field.max)));
    hint.setTextColor(ink(R.color.op_text_secondary));
    LinearLayout.LayoutParams hrp = new LinearLayout.LayoutParams(-1, -2);
    hrp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    body.addView(hint, hrp);

    final boolean[] syncing = {false};
    final Button[] okRef = new Button[1];
    final Runnable validate =
        () -> {
          String dText = direct.getText() == null ? "" : direct.getText().toString();
          NumberRules.Result dr = NumberRules.parse(dText, field.min, field.max);
          EditText inner = findEditText(wheel);
          String iText = inner == null || inner.getText() == null ? "" : inner.getText().toString();
          NumberRules.Result bad = !dr.valid ? dr : null;
          if (bad == null && inner != null && !iText.trim().isEmpty()) {
            NumberRules.Result ir = NumberRules.parse(iText, field.min, field.max);
            if (!ir.valid) bad = ir;
          }
          String msg = bad == null ? "" : NumberRules.errorMessage(bad, field.min, field.max);
          err.setText(msg);
          err.setVisibility(msg.isEmpty() ? View.GONE : View.VISIBLE);
          direct.setTextColor(ink(dr.valid ? R.color.op_text : R.color.op_danger));
          if (okRef[0] != null) {
            okRef[0].setEnabled(bad == null);
            okRef[0].setAlpha(bad == null ? 1f : 0.45f);
          }
        };

    wheel.setOnValueChangedListener(
        (picker, oldVal, newVal) -> {
          if (!syncing[0]) {
            syncing[0] = true;
            direct.setText(String.valueOf(newVal));
            if (direct.getText() != null) direct.setSelection(direct.getText().length());
            syncing[0] = false;
          }
          validate.run();
        });
    direct.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            if (syncing[0]) return;
            NumberRules.Result r =
                NumberRules.parse(s == null ? "" : s.toString(), field.min, field.max);
            if (r.valid) {
              syncing[0] = true;
              wheel.setValue(r.value);
              syncing[0] = false;
            }
            validate.run();
          }
        });
    EditText innerInput = findEditText(wheel);
    if (innerInput != null) {
      innerInput.addTextChangedListener(
          new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
              validate.run();
            }
          });
      // v0.1.20 (PadCTS v1.3.0 numeric audit parity): NumberPicker's own focus listener silently
      // clamps an invalid entry (e.g. 70000 → 65535) when the field loses focus (screen off, app
      // switch, tapping +). Keep the invalid text and its range error instead — a rejected value
      // is never applied or clamped.
      final EditText innerForFocus = innerInput;
      final View.OnFocusChangeListener innerListener = innerForFocus.getOnFocusChangeListener();
      innerForFocus.setOnFocusChangeListener(
          (v, hasFocus) -> {
            if (!hasFocus && v.isAttachedToWindow()) {
              String raw =
                  innerForFocus.getText() == null ? "" : innerForFocus.getText().toString();
              NumberRules.Result rr = NumberRules.parse(raw, field.min, field.max);
              if (!rr.valid && !NumberRules.ERR_EMPTY.equals(rr.error)) {
                validate.run();
                return; // skip NumberPicker's clamping validator for a rejected entry
              }
            }
            if (innerListener != null) innerListener.onFocusChange(v, hasFocus);
          });
    }

    LinearLayout row = Views.actions(tf.box);
    dialogButton(row, Lang.t("power_cancel"), false, () -> dialog.dismiss());
    final Button ok =
        dialogButton(
            row,
            Lang.t("num_ok"),
            true,
            () -> {
              validate.run();
              String dText = direct.getText() == null ? "" : direct.getText().toString();
              NumberRules.Result dr = NumberRules.parse(dText, field.min, field.max);
              EditText inner = findEditText(wheel);
              if (inner != null && inner.getText() != null
                  && !inner.getText().toString().trim().isEmpty()) {
                NumberRules.Result ir =
                    NumberRules.parse(inner.getText().toString(), field.min, field.max);
                if (!ir.valid) {
                  String msg = NumberRules.errorMessage(ir, field.min, field.max);
                  err.setText(msg);
                  err.setVisibility(View.VISIBLE);
                  toast(msg);
                  return;
                }
              }
              if (!dr.valid) {
                String msg = NumberRules.errorMessage(dr, field.min, field.max);
                err.setText(msg);
                err.setVisibility(View.VISIBLE);
                toast(msg);
                return;
              }
              int v = dr.value;
              dialog.dismiss();
              field.setValue(v);
            });
    okRef[0] = ok;
    validate.run();
    showDialogFrame(tf);
  }

  // ---------------------------------------------------------------- TAB 1: 트랙패드

  private void buildPadPage(LinearLayout page) {
    // v0.1.18 minimal remote (Apple TV Remote / Things 3): one wide glass touch surface right
    // under the one-line status header — no page title, no badge card, no nested boxes. The
    // connection details and trackpad options live in the collapsible 자세히 보기 below.
    final TrackpadView pad = new TrackpadView(this);
    pad.setBackground(LiquidGlassDrawable.card(this));
    pad.setHint(Lang.t(connected ? "pad_hint_connected" : "pad_hint_disconnected"));
    pad.setTapClick(RemotePrefs.tapClick(this));
    pad.setScrollMode(scrollMode);
    pad.setContentDescription(Lang.t("pad_a11y_canvas"));
    int padHeight =
        Math.max(
            Views.dp(this, 360),
            Math.min(
                Views.dp(this, 560),
                (int) (getResources().getDisplayMetrics().heightPixels * 0.52f)));
    pad.setListener(
        new TrackpadView.Listener() {
          @Override
          public void onMove(float dxPx, float dyPx) {
            trackpadMove(dxPx, dyPx);
          }

          @Override
          public void onScroll(float dxPx, float dyPx) {
            trackpadScroll(dxPx, dyPx);
          }

          @Override
          public void onZoom(int steps) {
            trackpadZoom(steps);
          }

          @Override
          public void onTap() {
            click("left", 1);
          }

          @Override
          public void onDoubleTap() {
            click("left", 2);
          }

          @Override
          public void onTwoFingerTap() {
            click("right", 1);
          }
        });
    LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, padHeight);
    pp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, Views.dp(this, UiSpec.TWO));
    page.addView(pad, pp);
    padView = pad;

    // Dedicated 좌클릭 / 스크롤 / 우클릭 pill row (48 dp targets, 8 dp gaps).
    LinearLayout clickRow = new LinearLayout(this);
    clickRow.setOrientation(LinearLayout.HORIZONTAL);
    LinearLayout.LayoutParams crp = new LinearLayout.LayoutParams(-1, -2);
    crp.setMargins(0, 0, 0, Views.dp(this, UiSpec.SECTION_GAP));
    page.addView(clickRow, crp);
    Views.button(
        clickRow,
        Lang.t("pad_btn_left"),
        () -> {
          haptic(10);
          if (connected) action(RemoteProtocol.click("left", 1));
          else toast(Lang.t("pad_not_connected_toast"));
        });
    scrollBtn =
        Views.button(
            clickRow,
            Lang.t("pad_btn_scroll") + (scrollMode ? " ●" : ""),
            () -> setScrollMode(!scrollMode));
    scrollBtn.setContentDescription(
        Lang.t(scrollMode ? "pad_scroll_on_toast" : "pad_btn_scroll"));
    if (scrollMode) scrollBtn.setTextColor(ink(R.color.op_primary));
    Views.button(
        clickRow,
        Lang.t("pad_btn_right"),
        () -> {
          haptic(10);
          if (connected) action(RemoteProtocol.click("right", 1));
          else toast(Lang.t("pad_not_connected_toast"));
        });

    // 자세히 보기: connection quality / one-tap recovery, drag lock, sensitivity sliders.
    LinearLayout more = Views.disclosure(page, Lang.t("more_details"), "pad_more", false);
    TextView quality = new TextView(this);
    badgeQualityView = quality;
    quality.setText(qualityLine());
    quality.setTextSize(Views.CAPTION);
    quality.setTextColor(ink(R.color.op_text_secondary));
    quality.setLineSpacing(0, 1.18f);
    quality.setMaxLines(3);
    quality.setVisibility(qualityLine().isEmpty() ? View.GONE : View.VISIBLE);
    LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, -2);
    qp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    more.addView(quality, qp);
    if (configured() && !connected && lastErrorTag != null) {
      LinearLayout quickRow = Views.actions(more);
      Button quickRetry =
          Views.button(
              quickRow,
              Lang.t("quality_retry_btn"),
              () -> {
                if (!recoveryBusy) runOneTapRecovery();
              });
      quickRetry.setEnabled(!recoveryBusy);
      quickRetry.setAlpha(recoveryBusy ? 0.45f : 1f);
    }
    Views.toggleRow(
        more,
        Lang.t("pad_draglock_title"),
        Lang.t("pad_draglock_caption"),
        dragLock,
        (buttonView, isChecked) -> {
          if (suppressToggle) return;
          setDragLock(isChecked);
        });
    Views.divider(more);
    addSensitivitySlider(
        more,
        Lang.t("padset_cursor_label"),
        RemotePrefs.cursorSens(this),
        "padset_cursor_a11y",
        true,
        0);
    Views.divider(more);
    addSensitivitySlider(
        more,
        Lang.t("padset_scroll_label"),
        RemotePrefs.scrollSens(this),
        "padset_scroll_a11y",
        false,
        0);
    footer(page);
  }

  /**
   * One sensitivity slider (20–300 %): label + unified numeric field (− / direct keypad /
   * + / wheel picker, inline range error), glass SeekBar, slow/fast endpoints.
   * {@code cursor} true persists the cursor value, false the scroll value.
   */
  private SeekBar addSensitivitySlider(
      LinearLayout card,
      String labelText,
      int saved,
      final String a11yKey,
      final boolean cursor,
      int topDp) {
    LinearLayout head = new LinearLayout(this);
    head.setOrientation(LinearLayout.HORIZONTAL);
    head.setGravity(Gravity.CENTER_VERTICAL);
    TextView name = new TextView(this);
    name.setText(labelText);
    name.setTextSize(Views.BODY);
    name.setTypeface(Views.medium());
    name.setTextColor(ink(R.color.op_text));
    name.setSingleLine(false);
    name.setMaxLines(2);
    name.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
    np.setMargins(0, Views.dp(this, topDp), 0, 0);
    head.addView(name, np);
    card.addView(head, new LinearLayout.LayoutParams(-1, -2));

    final SeekBar bar = new SeekBar(this);
    int span = TrackpadMath.SENS_MAX - TrackpadMath.SENS_MIN;
    Views.styleGlassSlider(this, bar, saved - TrackpadMath.SENS_MIN, span);
    bar.setContentDescription(Lang.f(a11yKey, GlassOpacity.label(saved)));
    final boolean[] syncing = {false};
    final NumField f =
        numField(
            card,
            labelText,
            "%",
            TrackpadMath.clampSensitivity(saved),
            NumberRules.SENS_MIN,
            NumberRules.SENS_MAX,
            a11yKey,
            value -> {
              int pct = TrackpadMath.clampSensitivity(value);
              if (bar.getProgress() != pct - TrackpadMath.SENS_MIN) {
                syncing[0] = true;
                bar.setProgress(pct - TrackpadMath.SENS_MIN);
                syncing[0] = false;
              }
              bar.setContentDescription(Lang.f(a11yKey, GlassOpacity.label(pct)));
              if (cursor) RemotePrefs.setCursorSens(MainActivity.this, pct);
              else RemotePrefs.setScrollSens(MainActivity.this, pct);
            },
            true,
            cursor ? NUM_CURSOR_SENS : NUM_SCROLL_SENS);
    card.addView(bar, new LinearLayout.LayoutParams(-1, -2));

    LinearLayout ends = new LinearLayout(this);
    ends.setOrientation(LinearLayout.HORIZONTAL);
    TextView slow = new TextView(this);
    slow.setText(Lang.t("padset_slow"));
    slow.setTextSize(Views.CAPTION);
    slow.setTextColor(ink(R.color.op_text_muted));
    ends.addView(slow, new LinearLayout.LayoutParams(0, -2, 1f));
    TextView fast = new TextView(this);
    fast.setText(Lang.t("padset_fast"));
    fast.setTextSize(Views.CAPTION);
    fast.setTextColor(ink(R.color.op_text_muted));
    fast.setGravity(Gravity.END);
    ends.addView(fast, new LinearLayout.LayoutParams(0, -2, 1f));
    LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, -2);
    ep.setMargins(0, 0, 0, Views.dp(this, UiSpec.GROUP_GAP));
    card.addView(ends, ep);

    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          private void apply(int progress) {
            int pct = TrackpadMath.clampSensitivity(TrackpadMath.SENS_MIN + progress);
            bar.setContentDescription(Lang.f(a11yKey, GlassOpacity.label(pct)));
            if (syncing[0]) return;
            syncing[0] = true;
            f.setValue(pct);
            syncing[0] = false;
            if (cursor) RemotePrefs.setCursorSens(MainActivity.this, pct);
            else RemotePrefs.setScrollSens(MainActivity.this, pct);
          }

          @Override
          public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            apply(progress);
          }

          @Override
          public void onStartTrackingTouch(SeekBar seekBar) {
            disallowScrollWhileDragging(seekBar, true);
          }

          @Override
          public void onStopTrackingTouch(SeekBar seekBar) {
            disallowScrollWhileDragging(seekBar, false);
            apply(seekBar.getProgress());
          }
        });
    return bar;
  }

  // ---------------------------------------------------------------- TAB 2: 미디어 · 전송

  private void buildMediaPage(LinearLayout page) {
    // v0.1.18 minimal remote layout: borderless sections (media, volume, clipboard, keyboard)
    // with pill/icon grids; PC power sits in a collapsible 자세히 보기 at the bottom.
    Views.header(page, Lang.t("media_title"), null, null);
    buildMediaCard(page);
    buildVolumeCard(page);
    buildClipboardCard(page);
    buildKeyboardCard(page);
    buildPowerCard(page);
    footer(page);
  }

  // v0.1.18 minimal layout: the old helper captions (pb_sec_label / pb_caption) are gone from
  // the main surface; the playback shortcuts stay as a clean key row.
  private void buildMediaCard(LinearLayout page) {
    LinearLayout card = Views.section(page, Lang.t("media_sec_title"));
    LinearLayout row = hrow(card, 0);
    Views.button(row, Lang.t("media_prev"), () -> mediaTap("prev", Lang.t("media_prev")));
    Views.button(row, Lang.t("media_play_pause"), () -> mediaTap("play_pause", Lang.t("media_play_pause")));
    Views.button(row, Lang.t("media_next"), () -> mediaTap("next", Lang.t("media_next")));
    // v0.0.3 compact playback presets for YouTube / Netflix (keyboard shortcuts the sites use).
    LinearLayout pbRow = hrow(card, 8);
    gridButton(pbRow, Lang.t("pb_back"), false, () -> keyTap("arrow_left", Lang.t("pb_back")),
        () -> pinKeyChip("arrow_left", Lang.t("pb_back")));
    gridButton(pbRow, Lang.t("pb_play"), false, () -> keyTap("space", Lang.t("pb_play")),
        () -> pinKeyChip("space", Lang.t("pb_play")));
    gridButton(pbRow, Lang.t("pb_fwd"), false, () -> keyTap("arrow_right", Lang.t("pb_fwd")),
        () -> pinKeyChip("arrow_right", Lang.t("pb_fwd")));
    gridButton(pbRow, Lang.t("pb_mute"), false, () -> keyTap("m", Lang.t("pb_mute")),
        () -> pinKeyChip("m", Lang.t("pb_mute")));
  }

  private void mediaTap(String action, String label) {
    haptic(10);
    RemoteProtocol.Request req = RemoteProtocol.media(action);
    if (req == null) return;
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      return;
    }
    send(req, true, null);
  }

  private void buildVolumeCard(LinearLayout page) {
    LinearLayout card = Views.section(page, null);
    LinearLayout row = hrow(card, 0);
    Views.button(row, Lang.t("vol_mute"), () -> mediaTap("mute", Lang.t("vol_mute")));
    Views.button(row, Lang.t("vol_down"), () -> mediaTap("vol_down", Lang.t("vol_down")));
    Views.button(row, Lang.t("vol_up"), () -> mediaTap("vol_up", Lang.t("vol_up")));

    LinearLayout head = new LinearLayout(this);
    head.setOrientation(LinearLayout.HORIZONTAL);
    head.setGravity(Gravity.CENTER_VERTICAL);
    TextView name = new TextView(this);
    name.setText(Lang.t("vol_sec_title"));
    name.setTextSize(Views.BODY);
    name.setTypeface(Views.medium());
    name.setTextColor(ink(R.color.op_text));
    head.addView(name, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
    hp.setMargins(0, Views.dp(this, UiSpec.TWO), 0, 0);
    card.addView(head, hp);

    final SeekBar bar = new SeekBar(this);
    Views.styleGlassSlider(this, bar, volumeValue, 100);
    bar.setContentDescription(Lang.f("vol_slider_a11y", GlassOpacity.label(volumeValue)));
    final boolean[] syncing = {false};
    final NumField f =
        numField(
            card,
            Lang.t("vol_sec_title"),
            "%",
            volumeValue,
            NumberRules.PERCENT_MIN,
            NumberRules.PERCENT_MAX,
            "vol_slider_a11y",
            value -> {
              volumeValue = value;
              if (bar.getProgress() != value) {
                syncing[0] = true;
                bar.setProgress(value);
                syncing[0] = false;
              }
              bar.setContentDescription(Lang.f("vol_slider_a11y", GlassOpacity.label(value)));
              RemotePrefs.setVolume(MainActivity.this, value);
            },
            true,
            NUM_VOLUME);
    card.addView(bar, new LinearLayout.LayoutParams(-1, -2));
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          @Override
          public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            volumeValue = Math.max(0, Math.min(100, progress));
            bar.setContentDescription(Lang.f("vol_slider_a11y", GlassOpacity.label(volumeValue)));
            if (syncing[0]) return;
            syncing[0] = true;
            f.setValue(volumeValue);
            syncing[0] = false;
          }

          @Override
          public void onStartTrackingTouch(SeekBar seekBar) {
            disallowScrollWhileDragging(seekBar, true);
          }

          @Override
          public void onStopTrackingTouch(SeekBar seekBar) {
            disallowScrollWhileDragging(seekBar, false);
            volumeValue = Math.max(0, Math.min(100, seekBar.getProgress()));
            RemotePrefs.setVolume(MainActivity.this, volumeValue);
            if (!connected) {
              toast(Lang.t("pad_not_connected_toast"));
              return;
            }
            action(RemoteProtocol.volume(volumeValue));
          }
        });
  }

  private void buildClipboardCard(LinearLayout page) {
    LinearLayout card = Views.section(page, Lang.t("clip_sec_title"));

    final EditText input =
        editField(
            card,
            clipText,
            Lang.t("clip_input_hint"),
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            true,
            4);
    clipField = input;
    input.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            clipText = s == null ? "" : s.toString();
          }
        });

    LinearLayout sendRow = Views.actions(card);
    Views.primaryButton(sendRow, Lang.t("clip_send_btn"), () -> sendClipboardText(input.getText().toString()));
    LinearLayout urlRow = Views.actions(card);
    Views.button(urlRow, Lang.t("clip_open_btn"), () -> openUrlOnPc(input.getText().toString()));
    LinearLayout getRow = Views.actions(card);
    Views.button(getRow, Lang.t("clip_get_btn"), this::fetchClipboard);

    // ---- v0.0.4 quick URL chips (Unified Remote custom actions benchmark) ----
    LinearLayout more = Views.disclosure(card, Lang.t("more_details"), "clip_more", false);
    Views.caption(more, Lang.t("chips_url_sec"));
    List<QuickChips.Chip> urlChips = QuickChips.urls(chips);
    if (urlChips.isEmpty()) {
      Views.caption(more, Lang.t("chips_url_empty"));
    } else {
      for (int start = 0; start < urlChips.size(); start += 4) {
        LinearLayout row = hrow(more, start == 0 ? 2 : 0);
        int end = Math.min(start + 4, urlChips.size());
        for (int i = start; i < end; i++) {
          final QuickChips.Chip chip = urlChips.get(i);
          Button cb = gridButton(row, chip.displayLabel(), false, () -> openUrlOnPc(chip.value));
          cb.setContentDescription(Lang.f("a11y_chip_url", chip.displayLabel()));
          cb.setOnLongClickListener(
              v -> {
                confirmDeleteChip(chip);
                return true;
              });
        }
        for (int i = end - start; i < 4; i++) addSpacer(row);
      }
      Views.caption(more, Lang.t("chips_url_hint"));
    }
    LinearLayout chipAddRow = Views.actions(more);
    Views.button(
        chipAddRow,
        Lang.t("chips_url_add_btn"),
        () -> saveUrlChipFromInput(input.getText() == null ? "" : input.getText().toString()));

    Views.divider(more);
    Views.caption(more, Lang.t("clip_history_title"));
    List<String> history = ClipHistory.decode(RemotePrefs.historyRaw(this));
    if (history.isEmpty()) {
      Views.caption(more, Lang.t("clip_history_empty"));
    } else {
      for (final String item : history) {
        TextView t = new TextView(this);
        t.setText(item);
        t.setTextSize(Views.BODY);
        t.setTextColor(ink(R.color.op_text));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setMinHeight(Views.dp(this, UiScale.HISTORY_ROW_MIN_DP));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Views.dp(this, UiSpec.TWO), 0, Views.dp(this, UiSpec.TWO), 0);
        t.setBackground(
            new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(ink(R.color.op_outline)),
                Views.rounded(this, ink(R.color.op_surface_high), UiSpec.INNER_RADIUS),
                null));
        t.setContentDescription(Lang.f("clip_history_item_a11y", item));
        t.setOnClickListener(
            v -> {
              clipText = item;
              render();
            });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
        more.addView(t, lp);
      }
    }
  }

  private void rememberSent(String text) {
    List<String> next = ClipHistory.add(ClipHistory.decode(RemotePrefs.historyRaw(this)), text);
    RemotePrefs.setHistoryRaw(this, ClipHistory.encode(next));
  }

  private void sendClipboardText(String text) {
    String t = text == null ? "" : text.trim();
    if (t.isEmpty()) {
      toast(Lang.t("clip_empty_input"));
      return;
    }
    clipText = text;
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      return;
    }
    send(
        RemoteProtocol.clipboardSet(t),
        true,
        r -> {
          rememberSent(t);
          toast(Lang.t("clip_sent_toast"));
          render();
        });
  }

  private void openUrlOnPc(String text) {
    String url = RemoteLink.normalizeOpenUrl(text);
    if (url == null) {
      toast(Lang.t("clip_invalid_url"));
      return;
    }
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      return;
    }
    send(
        RemoteProtocol.openUrl(url),
        true,
        r -> {
          rememberSent(url);
          toast(Lang.t("clip_open_toast"));
          render();
        });
  }

  private void fetchClipboard() {
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      return;
    }
    send(
        RemoteProtocol.clipboardGet(),
        true,
        r -> {
          String text = RemoteProtocol.str(r.json(), "text");
          if (text.isEmpty()) {
            toast(Lang.t("clip_got_empty"));
            return;
          }
          clipText = text;
          try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("PadRemote", text));
          } catch (RuntimeException ignored) {
          }
          toast(Lang.t("clip_got_toast"));
          render();
        });
  }

  // v0.1.18 minimal layout: the modifier caption (keylock_caption) and verbose hint are gone;
  // the armed state is shown on the modifier pills themselves (KeyLock.modHintText stays unused).
  private void buildKeyboardCard(LinearLayout page) {
    LinearLayout card = Views.section(page, Lang.t("key_sec_title"));
    // ---- v0.1.13 one-line shortcut presets + multi-monitor presets ----
    LinearLayout quickPresetRow = presetStrip(card);
    for (ShortcutPresets.Preset p : ShortcutPresets.quick()) addPresetButton(quickPresetRow, p);
    LinearLayout monitorPresetRow = presetStrip(card);
    for (ShortcutPresets.Preset p : ShortcutPresets.monitor()) addPresetButton(monitorPresetRow, p);
    Views.divider(card);
    final EditText input =
        editField(
            card,
            keyText,
            Lang.t("key_input_hint"),
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            false,
            1);
    keyField = input;
    input.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            keyText = s == null ? "" : s.toString();
          }
        });
    LinearLayout typeRow = Views.actions(card);
    Views.button(
        typeRow,
        Lang.t("key_type_btn"),
        () -> {
          String t = input.getText().toString();
          if (t.isEmpty()) {
            toast(Lang.t("clip_empty_input"));
            return;
          }
          if (!connected) {
            toast(Lang.t("pad_not_connected_toast"));
            return;
          }
          send(RemoteProtocol.typeText(t), true, r -> toast(Lang.f("key_sent_toast", Lang.t("key_type_btn"))));
        });

    // ---- v0.0.4 modifier lock: arm Ctrl / Shift / Alt / Win, then a key sends the combo ----
    LinearLayout modRow = hrow(card, 8);
    final String canonMods = KeyLock.normalize(modifierLock);
    for (final String mod : KeyLock.ORDER) {
      final boolean on = modArmed(canonMods, mod);
      Button mb = gridButton(modRow, modLabel(mod), false, () -> toggleModifier(mod));
      styleModButton(mb, on);
      // v0.1.8: armed modifier buttons also carry the selected state for TalkBack.
      mb.setSelected(on);
      mb.setContentDescription(
          Lang.f("keylock_mod_a11y", modLabel(mod), Lang.t(on ? "pill_on" : "pill_off")));
    }
    if (!canonMods.isEmpty()) {
      LinearLayout clearRow = Views.actions(card);
      Views.button(clearRow, Lang.t("keylock_clear"), () -> clearModifierLock(true));
    }

    LinearLayout r1 = hrow(card, 8);
    gridButton(r1, Lang.t("key_enter"), false, () -> keyTap("enter", Lang.t("key_enter")),
        () -> pinKeyChip("enter", Lang.t("key_enter")));
    gridButton(r1, Lang.t("key_esc"), false, () -> keyTap("esc", Lang.t("key_esc")),
        () -> pinKeyChip("esc", Lang.t("key_esc")));
    gridButton(r1, Lang.t("key_backspace"), false, () -> keyTap("backspace", Lang.t("key_backspace")),
        () -> pinKeyChip("backspace", Lang.t("key_backspace")));
    gridButton(r1, Lang.t("key_tab"), false, () -> keyTap("tab", Lang.t("key_tab")),
        () -> pinKeyChip("tab", Lang.t("key_tab")));
    LinearLayout r2 = hrow(card, 0);
    gridButton(r2, Lang.t("key_win"), false, () -> keyTap("win", Lang.t("key_win")),
        () -> pinKeyChip("win", Lang.t("key_win")));
    gridButton(r2, Lang.t("key_alt_tab"), false, () -> keyTap("alt_tab", Lang.t("key_alt_tab")),
        () -> pinKeyChip("alt_tab", Lang.t("key_alt_tab")));
    gridButton(r2, Lang.t("key_ctrl_c"), false, () -> keyTap("ctrl_c", Lang.t("key_ctrl_c")),
        () -> pinKeyChip("ctrl_c", Lang.t("key_ctrl_c")));
    gridButton(r2, Lang.t("key_ctrl_v"), false, () -> keyTap("ctrl_v", Lang.t("key_ctrl_v")),
        () -> pinKeyChip("ctrl_v", Lang.t("key_ctrl_v")));
    LinearLayout r3 = hrow(card, 0);
    gridButton(r3, Lang.t("key_ctrl_a"), false, () -> keyTap("ctrl_a", Lang.t("key_ctrl_a")),
        () -> pinKeyChip("ctrl_a", Lang.t("key_ctrl_a")));
    gridButton(r3, Lang.t("key_ctrl_z"), false, () -> keyTap("ctrl_z", Lang.t("key_ctrl_z")),
        () -> pinKeyChip("ctrl_z", Lang.t("key_ctrl_z")));
    gridButton(r3, Lang.t("key_left"), false, () -> keyTap("arrow_left", Lang.t("key_left")),
        () -> pinKeyChip("arrow_left", Lang.t("key_left")));
    gridButton(r3, Lang.t("key_up"), false, () -> keyTap("arrow_up", Lang.t("key_up")),
        () -> pinKeyChip("arrow_up", Lang.t("key_up")));
    LinearLayout r4 = hrow(card, 0);
    gridButton(r4, Lang.t("key_down"), false, () -> keyTap("arrow_down", Lang.t("key_down")),
        () -> pinKeyChip("arrow_down", Lang.t("key_down")));
    gridButton(r4, Lang.t("key_right"), false, () -> keyTap("arrow_right", Lang.t("key_right")),
        () -> pinKeyChip("arrow_right", Lang.t("key_right")));
    gridButton(r4, Lang.t("key_show_desktop"), false, () -> keyTap("show_desktop", Lang.t("key_show_desktop")),
        () -> pinKeyChip("show_desktop", Lang.t("key_show_desktop")));
    gridButton(r4, Lang.t("key_f11"), false, () -> keyTap("f11", Lang.t("key_f11")),
        () -> pinKeyChip("f11", Lang.t("key_f11")));
    LinearLayout r5 = hrow(card, 0);
    gridButton(r5, Lang.t("key_ctrl_w"), false, () -> keyTap("ctrl_w", Lang.t("key_ctrl_w")),
        () -> pinKeyChip("ctrl_w", Lang.t("key_ctrl_w")));
    gridButton(r5, Lang.t("key_ctrl_shift_t"), false, () -> keyTap("ctrl_shift_t", Lang.t("key_ctrl_shift_t")),
        () -> pinKeyChip("ctrl_shift_t", Lang.t("key_ctrl_shift_t")));
    gridButton(r5, Lang.t("key_alt_f4"), false, () -> keyTap("alt_f4", Lang.t("key_alt_f4")),
        () -> pinKeyChip("alt_f4", Lang.t("key_alt_f4")));
    gridButton(r5, Lang.t("key_ctrl_s"), false, () -> keyTap("ctrl_s", Lang.t("key_ctrl_s")),
        () -> pinKeyChip("ctrl_s", Lang.t("key_ctrl_s")));

    // ---- v0.0.4 quick shortcut chips: long-press any key above to pin it here ----
    // v0.1.15: one-glance count / order line, one-tap unpin edit mode and reset-all (confirm).
    LinearLayout more = Views.disclosure(card, Lang.t("more_details"), "key_more", false);
    Views.caption(more, Lang.t("chips_key_sec"));
    List<QuickChips.Chip> keyChips = QuickChips.keys(chips);
    if (keyChips.isEmpty()) {
      chipEditMode = false;
      Views.caption(more, Lang.t("chips_key_empty"));
    } else {
      TextView keyChipOrder =
          Views.caption(
              card,
              Lang.f(
                  "chips_key_status",
                  String.valueOf(keyChips.size()),
                  String.valueOf(QuickChips.MAX),
                  QuickChips.keyOrder(keyChips, " → ")));
      // Wraps inside the card at 360dp and tablet landscape (no singleLine / ellipsize).
      keyChipOrder.setContentDescription(keyChipOrder.getText());
      if (chipEditMode) Views.caption(more, Lang.t("chips_key_edit_hint"));
      for (int start = 0; start < keyChips.size(); start += 4) {
        LinearLayout row = hrow(more, start == 0 ? 2 : 0);
        int end = Math.min(start + 4, keyChips.size());
        for (int i = start; i < end; i++) {
          final QuickChips.Chip chip = keyChips.get(i);
          if (chipEditMode) {
            // v0.1.15: edit mode — one tap unpins the chip immediately (no confirm dialog).
            Button cb =
                gridButton(
                    row, "✕ " + chip.displayLabel(), true, () -> removeKeyChipOneTap(chip));
            cb.setContentDescription(Lang.f("chips_key_remove_a11y", chip.displayLabel()));
          } else {
            Button cb =
                gridButton(
                    row, chip.displayLabel(), false, () -> keyTap(chip.value, chip.displayLabel()));
            cb.setContentDescription(Lang.f("a11y_chip_key", chip.displayLabel()));
            cb.setOnLongClickListener(
                v -> {
                  confirmDeleteChip(chip);
                  return true;
                });
          }
        }
        for (int i = end - start; i < 4; i++) addSpacer(row);
      }
      LinearLayout keyChipManageRow = Views.actions(more);
      Views.button(
          keyChipManageRow,
          Lang.t(chipEditMode ? "chips_key_edit_done" : "chips_key_edit_btn"),
          () -> {
            chipEditMode = !chipEditMode;
            haptic(8);
            render();
          });
      Views.button(keyChipManageRow, Lang.t("chips_reset_btn"), this::confirmResetKeyChips);
    }
    Views.caption(more, Lang.t("chips_key_hint"));

    // ---- v0.0.4 letters/digits for modifier combos (Ctrl+A, Shift+Tab…), collapsed by default ----
    LinearLayout letters = Views.disclosure(card, Lang.t("keylock_letters"), "key_letters", false);
    Views.caption(letters, Lang.t("keylock_letters_caption"));
    final String[] letterKeys = letterKeys();
    for (int start = 0; start < letterKeys.length; start += 6) {
      LinearLayout row = hrow(letters, start == 0 ? 2 : 0);
      int end = Math.min(start + 6, letterKeys.length);
      for (int i = start; i < end; i++) {
        final String key = letterKeys[i];
        gridButton(row, key.toUpperCase(java.util.Locale.ROOT), false, () -> comboKeyTap(key));
      }
      for (int i = end - start; i < 6; i++) addSpacer(row);
    }
  }

  private static String[] letterKeys() {
    String[] keys = new String[36];
    for (int i = 0; i < 26; i++) keys[i] = String.valueOf((char) ('a' + i));
    for (int d = 0; d < 10; d++) keys[26 + d] = String.valueOf(d);
    return keys;
  }

  private static boolean modArmed(String canon, String mod) {
    if (canon == null || canon.isEmpty()) return false;
    for (String p : canon.split("\\+")) {
      if (p.equals(mod)) return true;
    }
    return false;
  }

  private void styleModButton(Button b, boolean on) {
    b.setTextColor(ink(on ? R.color.op_on_primary : R.color.op_on_primary_container));
    b.setBackground(
        new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(0x33000000),
            Views.rounded(this, ink(on ? R.color.op_primary : R.color.op_primary_container), UiSpec.INNER_RADIUS),
            null));
  }

  /**
   * A grid key press. v0.0.4: when a modifier lock is armed (Ctrl/Shift/Alt/Win) a base key is
   * sent as one combo request (Remote Mouse "Shortcut Bar" behaviour) and the lock clears itself;
   * any other key sends normally. The PC never holds a modifier between requests.
   */
  private void keyTap(String action, String label) {
    haptic(8);
    boolean locked = !KeyLock.isEmpty(modifierLock);
    RemoteProtocol.Request req;
    if (locked) {
      String base = KeyLock.baseKeyForAction(action);
      if (base == null) toast(Lang.t("keylock_combo_unsupported"));
      req = base != null ? RemoteProtocol.keyCombo(modifierLock, base) : RemoteProtocol.key(action);
      modifierLock = "";
    } else {
      req = RemoteProtocol.key(action);
    }
    if (req == null) return;
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      if (locked) render();
      return;
    }
    send(req, true, null);
    if (locked) render();
  }

  /** Letter / digit key from the A–Z · 0–9 grid: combo with the armed modifier, else typed. */
  private void comboKeyTap(String key) {
    haptic(8);
    boolean locked = !KeyLock.isEmpty(modifierLock);
    RemoteProtocol.Request req;
    if (locked) {
      req = RemoteProtocol.keyCombo(modifierLock, key);
      modifierLock = "";
    } else {
      req = RemoteProtocol.typeText(key);
    }
    if (req == null) return;
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      if (locked) render();
      return;
    }
    send(req, true, null);
    if (locked) render();
  }

  private static String modLabel(String mod) {
    return KeyLock.CTRL.equals(mod)
        ? "Ctrl"
        : KeyLock.SHIFT.equals(mod) ? "Shift" : KeyLock.ALT.equals(mod) ? "Alt" : "Win";
  }

  private String modHintText() {
    String canon = KeyLock.normalize(modifierLock);
    return canon.isEmpty()
        ? Lang.t("keylock_none")
        : Lang.f("keylock_active", KeyLock.label(canon));
  }

  /** Tap a modifier to arm / disarm it; the whole row is redrawn so the armed look is clear. */
  private void toggleModifier(String mod) {
    modifierLock = KeyLock.toggle(modifierLock, mod);
    haptic(8);
    render();
  }

  /** Disarms the modifier lock and (optionally) sweeps Ctrl/Shift/Alt/Win up on the PC. */
  private void clearModifierLock(boolean sweep) {
    if (KeyLock.isEmpty(modifierLock)) return;
    modifierLock = "";
    if (sweep) sweepModifiersAsync();
    toast(Lang.t("keylock_released_toast"));
    render();
  }

  /** Long-press a key: pins it as a shortcut chip (validated by QuickChips.keyChip). */
  private void pinKeyChip(String action, String label) {
    QuickChips.Chip chip = QuickChips.keyChip(label, action);
    if (chip == null) return;
    if (QuickChips.contains(chips, chip)) {
      toast(Lang.t("chips_key_dup_toast"));
      return;
    }
    if (QuickChips.keys(chips).size() >= QuickChips.MAX) {
      toast(Lang.t("chips_full_toast"));
      return;
    }
    chips = QuickChips.add(chips, chip);
    RemotePrefs.saveChips(this, chips);
    haptic(12);
    toast(Lang.f("chips_key_added_toast", chip.displayLabel()));
    render();
  }

  /** Long-press a chip: delete it after an opaque confirmation dialog. */
  private void confirmDeleteChip(final QuickChips.Chip chip) {
    if (chip == null) return;
    showGlassDialog(
        Lang.t("chips_delete_title"),
        Lang.f("chips_delete_body", chip.displayLabel()),
        Lang.t("profile_delete_ok"),
        Lang.t("power_cancel"),
        () -> {
          chips = QuickChips.remove(chips, chip);
          RemotePrefs.saveChips(this, chips);
          if (QuickChips.keys(chips).isEmpty()) chipEditMode = false;
          toast(Lang.f("chips_deleted_toast", chip.displayLabel()));
          render();
        },
        null,
        true);
  }

  /**
   * v0.1.15: one-tap unpin in chip edit mode — removes the chip right away (no confirmation
   * dialog) and leaves the edit mode once the last pinned chip is gone.
   */
  private void removeKeyChipOneTap(final QuickChips.Chip chip) {
    if (chip == null) return;
    chips = QuickChips.remove(chips, chip);
    RemotePrefs.saveChips(this, chips);
    if (QuickChips.keys(chips).isEmpty()) chipEditMode = false;
    haptic(8);
    toast(Lang.f("chips_key_removed_toast", chip.displayLabel()));
    render();
  }

  /**
   * v0.1.15: reset-all for pinned shortcut chips behind an opaque confirmation dialog. Only the
   * shortcut chips are removed; fast URL chips stay as they are.
   */
  private void confirmResetKeyChips() {
    final int count = QuickChips.keys(chips).size();
    if (count == 0) return;
    showGlassDialog(
        Lang.t("chips_reset_title"),
        Lang.f("chips_reset_body", String.valueOf(count)),
        Lang.t("chips_reset_ok"),
        Lang.t("power_cancel"),
        () -> {
          chips = QuickChips.clearKeys(chips);
          RemotePrefs.saveChips(this, chips);
          chipEditMode = false;
          toast(Lang.t("chips_reset_done_toast"));
          render();
        },
        null,
        true);
  }

  /** Saves the clipboard field text as a URL chip (asks a label, opaque dialog). */
  private void saveUrlChipFromInput(String text) {
    final QuickChips.Chip chip = QuickChips.urlChip("", text);
    if (chip == null) {
      toast(Lang.t("chips_url_invalid_toast"));
      return;
    }
    for (QuickChips.Chip c : QuickChips.urls(chips)) {
      if (c.sameValue(chip)) {
        toast(Lang.t("chips_url_dup_toast"));
        return;
      }
    }
    if (QuickChips.urls(chips).size() >= QuickChips.MAX) {
      toast(Lang.t("chips_full_toast"));
      return;
    }
    showNameDialog(
        Lang.t("chips_url_label_title"),
        Lang.t("chips_url_label_hint"),
        Lang.t("profile_save_ok"),
        QuickChips.hostOf(chip.value),
        name -> {
          QuickChips.Chip labeled = QuickChips.urlChip(name, chip.value);
          if (labeled == null) {
            toast(Lang.t("chips_url_invalid_toast"));
            return;
          }
          chips = QuickChips.add(chips, labeled);
          RemotePrefs.saveChips(this, chips);
          toast(Lang.f("chips_url_added_toast", labeled.displayLabel()));
          render();
        });
  }

  private void buildPowerCard(LinearLayout page) {
    // v0.1.30: PC power actions live in a collapsible 자세히 보기 — restart / shutdown are not
    // on the main remote surface.
    LinearLayout card = Views.disclosure(page, Lang.t("more_details"), "media_power", false);
    LinearLayout r1 = hrow(card, 0);
    Views.button(r1, Lang.t("power_lock"), () -> powerTap("lock", Lang.t("power_lock")));
    Views.button(r1, Lang.t("power_screen_off"), () -> powerTap("screen_off", Lang.t("power_screen_off")));
    Views.button(r1, Lang.t("power_sleep"), () -> powerTap("sleep", Lang.t("power_sleep")));
    LinearLayout r2 = hrow(card, 0);
    Views.dangerButton(r2, Lang.t("power_restart"), () -> confirmPower("restart", Lang.t("power_restart")));
    Views.dangerButton(r2, Lang.t("power_shutdown"), () -> confirmPower("shutdown", Lang.t("power_shutdown")));
  }

  private void powerTap(String action, String label) {
    haptic(12);
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      return;
    }
    RemoteProtocol.Request req = RemoteProtocol.power(action, !RemoteProtocol.requiresConfirmation(action));
    if (req == null) return;
    send(req, true, r -> toast(Lang.f("power_sent_toast", label)));
  }

  /** Restart / shutdown: always an explicit opaque confirmation dialog before the PC is touched. */
  private void confirmPower(final String action, final String label) {
    if (!RemoteProtocol.requiresConfirmation(action)) {
      powerTap(action, label);
      return;
    }
    if (!connected) {
      toast(Lang.t("pad_not_connected_toast"));
      return;
    }
    String title =
        Lang.t("restart".equals(action) ? "power_confirm_restart_title" : "power_confirm_shutdown_title");
    showGlassDialog(
        title,
        Lang.t("power_confirm_body"),
        Lang.t("power_confirm_ok"),
        Lang.t("power_cancel"),
        () ->
            send(
                RemoteProtocol.power(action, true),
                true,
                r -> toast(Lang.f("power_sent_toast", label))),
        null,
        true);
  }

  // ---------------------------------------------------------------- TAB 3: 연결 · 설정

  private void buildSettingsPage(LinearLayout page) {
    Views.header(page, Lang.t("settings_title"), null, null);
    buildConnCard(page);
    buildPadSettingsCard(page);
    buildThemeCard(page);
    buildGlassCard(page);
    buildLanguageCard(page);
    buildIconCard(page);
    buildUpdateCard(page);
    buildAppInfoCard(page);
    footer(page);
  }

  // ------------------------------------------------ v0.1.10 compact 설정: collapsible groups

  /**
   * v0.1.10: one 설정 group — a tappable header row with the title, a crisp live status on the
   * right and an open/closed cue. The group's controls are built only when it is the open group,
   * so the whole 설정 screen fits without endless scrolling (zero feature loss: every card body
   * is unchanged once expanded).
   *
   * <p>v0.1.11: compact typography — title 14sp (1.2x font-scale cap, up to two wrapped lines),
   * status 11sp (1.2x cap), 52dp minimum row. Below 600dp the status sits on its own line under
   * the title so long titles ("Прозрачность Liquid Glass", "ความโปร่งใสของ Liquid Glass") are
   * never ellipsized at 360dp; on a tablet the status stays right-aligned on the same row.
   */
  private LinearLayout settingsGroupCard(
      LinearLayout page, final String id, String title, String subtitle) {
    final boolean open = id.equals(settingsGroup);
    final int screenWidthDp = getResources().getConfiguration().screenWidthDp;
    final boolean stacked = screenWidthDp < NarrowLayout.WIDE_MIN_DP;
    LinearLayout card = Views.card(page);
    // v0.1.31 (user UI fix): the whole header row — title, live status, the ▸/▾ cue and the
    // space around / below the cue — is one 56 dp touch target. Views.MinHeightRow enforces the
    // height, the texts are not clickable and the row owns the single click listener.
    LinearLayout row = new Views.MinHeightRow(this, UiScale.ACCORDION_ROW_MIN_DP);
    row.setPadding(0, Views.dp(this, UiSpec.ONE), 0, Views.dp(this, UiSpec.ONE));
    row.setClickable(true);
    row.setFocusable(true);
    row.setBackground(
        new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(ink(R.color.op_outline)), null, null));
    TextView name = new TextView(this);
    name.setClickable(false);
    name.setFocusable(false);
    name.setText(title);
    Views.cappedText(name, this, UiScale.ACCORDION_TITLE_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    name.setTypeface(Views.medium());
    name.setTextColor(ink(R.color.op_text));
    name.setSingleLine(false);
    // v0.1.30: 3 lines instead of clipping a long Thai/Russian title at large font scales.
    name.setMaxLines(3);
    name.setEllipsize(TextUtils.TruncateAt.END);
    final String subText = subtitle == null ? "" : subtitle;
    TextView sub = new TextView(this);
    sub.setClickable(false);
    sub.setFocusable(false);
    sub.setText(subText);
    Views.cappedText(sub, this, UiScale.ACCORDION_SUBTITLE_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    sub.setTextColor(ink(open ? R.color.op_primary : R.color.op_text_secondary));
    if (open) sub.setTypeface(Views.medium());
    sub.setSingleLine(true);
    sub.setEllipsize(TextUtils.TruncateAt.END);
    sub.setGravity(Gravity.END);
    TextView cue = new TextView(this);
    cue.setText(open ? "▾" : "▸");
    Views.cappedText(cue, this, UiScale.ACCORDION_CUE_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    cue.setTextColor(ink(open ? R.color.op_primary : R.color.op_text_secondary));
    cue.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    // v0.1.31: the cue never takes the click itself — tapping the ▸/▾ or the area below it
    // toggles the group through the row's listener exactly like tapping the title.
    cue.setClickable(false);
    cue.setFocusable(false);
    if (stacked) {
      // Narrow window: title (2 lines) + status under it; the cue stays at the right of both.
      LinearLayout words = new LinearLayout(this);
      words.setOrientation(LinearLayout.VERTICAL);
      words.addView(name, new LinearLayout.LayoutParams(-1, -2));
      sub.setGravity(Gravity.START);
      sub.setSingleLine(false);
      sub.setMaxLines(2);
      LinearLayout.LayoutParams spp = new LinearLayout.LayoutParams(-1, -2);
      spp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
      words.addView(sub, spp);
      LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1f);
      wp.setMargins(0, 0, Views.dp(this, UiScale.ACCORDION_GAP_DP), 0);
      row.addView(words, wp);
      row.addView(cue, new LinearLayout.LayoutParams(-2, -2));
    } else {
      row.addView(name, new LinearLayout.LayoutParams(-2, -2));
      LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1f);
      sp.setMargins(
          Views.dp(this, UiScale.ACCORDION_GAP_DP), 0,
          Views.dp(this, UiScale.ACCORDION_GAP_DP), 0);
      row.addView(sub, sp);
      LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
      cp.setMargins(Views.dp(this, UiScale.ACCORDION_CUE_GAP_DP), 0, 0, 0);
      row.addView(cue, cp);
    }
    row.setContentDescription(Lang.f(open ? "grp_a11y_open" : "grp_a11y_closed", title, subText));
    row.setOnClickListener(v -> toggleSettingsGroup(id));
    card.addView(row, new LinearLayout.LayoutParams(-1, -2));
    if (open) {
      View line = new View(this);
      line.setBackgroundColor(ink(R.color.op_outline));
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(-1, Math.max(1, Views.dp(this, 1)));
      lp.setMargins(0, Views.dp(this, UiSpec.TWO), 0, 0);
      card.addView(line, lp);
    }
    return card;
  }

  /** Opens the tapped group and closes every other one; tapping the open group collapses it. */
  private void toggleSettingsGroup(String id) {
    String next = id.equals(settingsGroup) ? "" : id;
    if (next.equals(settingsGroup)) return;
    settingsGroup = next;
    haptic(8);
    render();
  }

  /** Crisp live status shown on the right side of each collapsed settings group header. */
  private String settingsGroupSubtitle(String id) {
    if ("conn".equals(id)) {
      if (!RemoteLink.isValidHost(RemoteLink.cleanHost(hostText))) return Lang.t("grp_conn_unset");
      return statusText();
    }
    if ("pad".equals(id)) {
      return Lang.f(
          "grp_pad_sub",
          String.valueOf(RemotePrefs.cursorSens(this)),
          String.valueOf(RemotePrefs.scrollSens(this)));
    }
    if ("theme".equals(id)) {
      String mode = ThemePreference.mode(this);
      if (ThemeMode.DARK.equals(mode)) return Lang.t("theme_dark");
      if (ThemeMode.LIGHT.equals(mode)) return Lang.t("theme_light");
      return Lang.t("theme_auto");
    }
    if ("glass".equals(id)) {
      return Lang.f(
          "grp_glass_sub",
          String.valueOf(LiquidGlassDrawable.currentDockPercent(this)),
          String.valueOf(LiquidGlassDrawable.currentCardPercent(this)));
    }
    if ("lang".equals(id)) {
      String saved = Languages.saved(this);
      if (Lang.AUTO.equals(saved)) return Lang.f("grp_lang_auto", Lang.displayName(Lang.language()));
      return Lang.displayName(Lang.language());
    }
    if ("icon".equals(id)) return IconChoice.label(iconChoice);
    if ("update".equals(id)) {
      if (updateBusy || updateChecking) {
        return updateBusyText == null || updateBusyText.isEmpty()
            ? Lang.t("update_checking")
            : updateBusyText;
      }
      String latest = UpdateCenter.latestVersion(this);
      if (UpdateCenter.available(this) && !latest.isEmpty()) {
        return Lang.f("grp_update_new", "v" + latest);
      }
      // v0.1.30: after a failed check the subtitle says so instead of pretending the current
      // version is the latest state.
      if (UpdateCenter.lastCheckedMs(this) > 0L && !UpdateCenter.lastCheckOk(this)) {
        return Lang.f("grp_update_failed", UpdateCenter.currentVersion(this));
      }
      return "v" + UpdateCenter.currentVersion(this);
    }
    if ("info".equals(id)) {
      return Lang.f(
          "grp_info_sub",
          UpdateCenter.currentVersion(this),
          String.valueOf(AppFacts.permissionCount()));
    }
    return "";
  }

  private void buildConnCard(LinearLayout page) {
    LinearLayout card =
        settingsGroupCard(page, "conn", Lang.t("conn_sec_title"), settingsGroupSubtitle("conn"));
    if (!"conn".equals(settingsGroup)) return;

    fieldLabel(card, "IP");
    hostField =
        editField(
            card,
            hostText,
            Lang.t("conn_host_hint"),
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            false,
            1);
    hostField.setContentDescription(Lang.t("conn_host_hint"));
    // v0.1.10: a pasted pairing URL carries the raw token in the host field. When the field
    // loses focus the token is moved into the (masked) token field and the host field keeps
    // only host / port, so the pairing preview never leaves the secret in plain sight.
    hostField.setOnFocusChangeListener(
        (v, hasFocus) -> {
          if (!hasFocus) absorbPairingLink();
        });
    hostField.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            hostText = s == null ? "" : s.toString();
          }
        });

    fieldLabel(card, Lang.t("conn_port_hint"));
    // v0.1.19: unified numeric field — [−] [editable number] [+] [선택(wheel picker)] + inline
    // range error. A typed port outside 1~65535 shows "잘못된 값입니다 (허용 범위: 1~65535)" and
    // 연결/테스트 block with the same message until it is fixed (never silently 8765).
    final NumberRules.Result initialPort =
        NumberRules.parse(portText, NumberRules.PORT_MIN, NumberRules.PORT_MAX);
    final NumField portNum =
        numField(
            card,
            Lang.t("conn_port_hint"),
            "",
            initialPort.valid
                ? initialPort.value
                : RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT),
            NumberRules.PORT_MIN,
            NumberRules.PORT_MAX,
            "",
            value -> portText = String.valueOf(value),
            true,
            NUM_PORT_CONN);
    portField = portNum.edit;
    portField.setContentDescription(Lang.t("conn_port_hint"));

    fieldLabel(card, Lang.t("conn_token_hint"));
    // v0.1.10: the token is masked by default (password transformation); 보기/숨기기 flips it.
    tokenField =
        editField(
            card,
            tokenText,
            Lang.t("conn_token_hint"),
            InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (tokenRevealed
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD),
            false,
            1);
    tokenField.setContentDescription(Lang.t("conn_token_hint"));
    tokenField.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    tokenField.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            tokenText = s == null ? "" : s.toString();
            refreshTokenPreview();
            // v0.1.22: editing the code clears the previous pairing error right away.
            if (!pairError.isEmpty()) {
              pairError = "";
              refreshPairError();
            }
          }
        });
    LinearLayout tokenRow = Views.actions(card);
    final Button[] tokenButtons = new Button[2];
    tokenButtons[0] =
        Views.button(
            tokenRow,
            Lang.t(tokenRevealed ? "token_hide" : "token_show"),
            this::toggleTokenReveal);
    tokenButtons[0].setSelected(tokenRevealed);
    tokenButtons[1] =
        Views.button(tokenRow, Lang.t("token_copy_btn"), () -> copyTokenFromButton(tokenButtons[1]));
    tokenPreviewView = Views.caption(card, tokenPreviewText());
    // v0.1.22: inline 6-digit pairing result right under the token field (live region polite so
    // TalkBack reads a wrong/expired code message when it appears).
    pairErrorView = new TextView(this);
    Views.cappedText(pairErrorView, this, Views.CAPTION, UiScale.BUTTON_MAX_FONT_SCALE);
    pairErrorView.setTextColor(ink(R.color.op_danger));
    pairErrorView.setText(pairError == null ? "" : pairError);
    pairErrorView.setVisibility(pairError == null || pairError.isEmpty() ? View.GONE : View.VISIBLE);
    pairErrorView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    LinearLayout.LayoutParams pairErrLp = new LinearLayout.LayoutParams(-1, -2);
    pairErrLp.setMargins(0, 0, 0, Views.dp(this, UiSpec.GROUP_GAP));
    card.addView(pairErrorView, pairErrLp);

    LinearLayout mainRow = Views.actions(card);
    Views.primaryButton(mainRow, Lang.t("conn_connect"), this::connectFromInputs);
    Views.button(mainRow, Lang.t("conn_disconnect"), this::disconnect);
    LinearLayout testRow = Views.actions(card);
    Views.button(testRow, Lang.t("conn_test"), () -> verifyConnection(true, null));

    // v0.1.18 minimal settings: saved PCs, MAC/Wake-on-LAN, status, diagnostics, backup and
    // notes sit in the collapsible 자세히 보기 so the connection group opens to just the
    // three fields and the primary 연결 button.
    LinearLayout more = Views.disclosure(card, Lang.t("more_details"), "conn_more", false);
    // ---- v0.0.3 saved PC profiles: one tap switches host / port / token / MAC.
    Views.caption(more, Lang.t("profile_sec"));
    if (profiles.isEmpty()) {
      Views.body(more, Lang.t("profile_empty"));
    } else {
      // v0.0.8: one-line summary — "저장됨 3개 · 최근 연결: 집 PC (방금 전)".
      profileSummaryView =
          Views.caption(
              more, ProfileStatus.summary(profiles, profileStatuses, System.currentTimeMillis()));
      final int cols =
          NarrowLayout.languageColumns(getResources().getConfiguration().screenWidthDp);
      for (int start = 0; start < profiles.size(); start += cols) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.setMargins(0, Views.dp(this, start == 0 ? 6 : 4), 0, 0);
        more.addView(row, rp);
        int end = Math.min(start + cols, profiles.size());
        for (int i = start; i < end; i++) {
          final PcProfiles.Profile profile = profiles.get(i);
          final boolean selected = profileMatchesInputs(profile);
          LinearLayout cell =
              Views.langChoiceCell(row, profile.displayLabel(), selected, () -> applyProfile(profile));
          cell.setContentDescription(
              Lang.f(
                  selected ? "a11y_profile_selected" : "a11y_profile_unselected",
                  profile.displayLabel()));
        }
        for (int i = end - start; i < cols; i++) {
          row.addView(new View(this), new LinearLayout.LayoutParams(0, -2, 1f));
        }
      }
      Views.caption(more, Lang.t("profile_caption"));
      // v0.0.4: each saved PC's last success / failure (stored newest first in profileStatuses).
      // v0.0.7: the same caption also shows the server version and GET /api/ping RTT (ms).
      long nowMs = System.currentTimeMillis();
      for (PcProfiles.Profile p : profiles) {
        ProfileStatus.Entry st = ProfileStatus.find(profileStatuses, p.host, p.port);
        if (st == null) continue;
        String text = ProfileStatus.caption(st, nowMs);
        if (text.isEmpty()) continue;
        TextView line = Views.caption(more, "• " + p.displayLabel() + " — " + text);
        line.setSingleLine(true);
        line.setEllipsize(TextUtils.TruncateAt.END);
      }
      // v0.1.10: each saved PC's pairing token is masked in the profile summary unless the
      // user explicitly revealed tokens (ab••••yz / a•••• / ••••).
      for (PcProfiles.Profile p : profiles) {
        String tokenPreview = SecretMask.preview(p.token, tokenRevealed);
        if (tokenPreview.isEmpty()) continue;
        TextView tokenLine =
            Views.caption(more, Lang.f("profile_token_line", p.displayLabel(), tokenPreview));
        tokenLine.setSingleLine(true);
        tokenLine.setEllipsize(TextUtils.TruncateAt.END);
      }
    }
    LinearLayout profileRow = Views.actions(more);
    Views.button(profileRow, Lang.t("profile_save_btn"), this::saveCurrentProfile);
    PcProfiles.Profile activeProfile = matchingProfile();
    if (activeProfile != null) {
      // v0.0.7: one-tap edit (rename / change host + port) and duplicate for the active profile.
      Views.button(
          profileRow, Lang.t("profile_edit_btn"), () -> showProfileEditDialog(activeProfile, false));
      Views.button(profileRow, Lang.t("profile_duplicate_btn"), () -> duplicateProfile(activeProfile));
      Views.dangerButton(
          profileRow,
          Lang.f("profile_delete_btn", activeProfile.displayLabel()),
          () -> confirmDeleteProfile(activeProfile));
    }
    // ---- v0.1.19 home-screen media widget target: one explicitly chosen saved PC. Changing the
    // active PC never changes the widget's target; a removed profile / cleared token asks to
    // re-set up instead of switching to another PC (HomeWidget rules).
    Views.caption(more, Lang.t("widget_target_sec"));
    final String widgetChosen = RemotePrefs.widgetProfile(this);
    if (!profiles.isEmpty()) {
      final int wcols =
          NarrowLayout.languageColumns(getResources().getConfiguration().screenWidthDp);
      for (int start = 0; start < profiles.size(); start += wcols) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.setMargins(0, Views.dp(this, start == 0 ? UiSpec.GROUP_GAP : UiSpec.GROUP_GAP), 0, 0);
        more.addView(row, rp);
        int end = Math.min(start + wcols, profiles.size());
        for (int i = start; i < end; i++) {
          final PcProfiles.Profile wp = profiles.get(i);
          final boolean picked = wp.id.equals(widgetChosen);
          LinearLayout cell =
              Views.langChoiceCell(row, wp.displayLabel(), picked, () -> pickWidgetProfile(wp));
          cell.setContentDescription(
              Lang.f(
                  picked ? "a11y_profile_selected" : "a11y_profile_unselected",
                  wp.displayLabel()));
        }
        for (int i = end - start; i < wcols; i++) {
          row.addView(new View(this), new LinearLayout.LayoutParams(0, -2, 1f));
        }
      }
    }
    Views.caption(more, Lang.t("widget_target_caption"));
    // v0.1.20: the 1×1 connection status widget uses the same chosen PC.
    Views.caption(more, Lang.t("status_widget_caption"));
    Views.divider(more);

    // ---- v0.0.3 MAC address + Wake-on-LAN (optional, pure-Java UDP broadcast on port 9).
    fieldLabel(more, Lang.t("mac_label"));
    macField =
        editField(
            more,
            macText,
            Lang.t("mac_hint"),
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            false,
            1);
    macField.setContentDescription(Lang.t("mac_label"));
    macField.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            macText = s == null ? "" : s.toString();
          }
        });
    LinearLayout wolRow = Views.actions(more);
    Views.button(wolRow, Lang.t("wol_btn"), this::wakePc);
    Views.caption(more, Lang.t("wol_caption"));
    if (wolNotice != null && !wolNotice.isEmpty()) {
      Views.callout(
          more,
          wolNoticeError ? Views.Tone.WARNING : Views.Tone.SUCCESS,
          Lang.t("wol_guide_title"),
          wolNotice);
    }

    LinearLayout statusRow = new LinearLayout(this);
    statusRow.setOrientation(LinearLayout.HORIZONTAL);
    statusRow.setGravity(Gravity.CENTER_VERTICAL);
    statusRow.setMinimumHeight(Views.dp(this, UiScale.STATUS_ROW_MIN_DP));
    TextView statusName = new TextView(this);
    statusName.setText(Lang.t("conn_status_label"));
    statusName.setTextSize(Views.BODY);
    statusName.setTextColor(ink(R.color.op_text));
    statusRow.addView(statusName, new LinearLayout.LayoutParams(0, -2, 1f));
    connPillView = Views.pill(this, statusBool(), statusText());
    statusRow.addView(connPillView, new LinearLayout.LayoutParams(-2, -2));
    LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(-1, -2);
    srp.setMargins(0, Views.dp(this, UiSpec.TWO), 0, 0);
    more.addView(statusRow, srp);
    // v0.0.4: "마지막 성공: 3분 전" for the host:port currently in the fields.
    // v0.1.10: a clean last-connection stamp ("마지막 연결 · 오늘 01:20" / "연결 기록 없음").
    ProfileStatus.Entry activeStat = currentStatusEntry();
    connLastConnectedView =
        Views.caption(
            more,
            ConnectionRecovery.lastConnectedText(
                System.currentTimeMillis(), activeStat == null ? 0L : activeStat.lastOkMs));
    connLastView = Views.caption(more, connLastText());
    // v0.1.14: one-line connection quality / failure hint under the last-connection lines.
    connQualityView = Views.caption(more, qualityLine());
    connQualityView.setTextColor(ink(R.color.op_text_secondary));
    connQualityView.setLineSpacing(0, 1.18f);
    applyQualityText(connQualityView);
    if (!connected && lastErrorTag != null && configured()) {
      // v0.1.10: one-tap recovery — the clearest next step for this failure (token / same Wi‑Fi &
      // firewall / Wake-on-LAN when a MAC is saved / retry).
      ConnectionRecovery.Plan plan =
          ConnectionRecovery.planForStep(recoveryStep, lastErrorTag, hasSavedMac());
      Views.callout(more, Views.Tone.WARNING, plan.title, plan.body);
      LinearLayout recoveryRow = Views.actions(more);
      Button recoverBtn =
          Views.button(
              recoveryRow,
              Lang.t(recoveryBusy ? "recover_busy" : "recover_btn"),
              () -> {
                if (!recoveryBusy) runOneTapRecovery();
              });
      recoverBtn.setEnabled(!recoveryBusy);
      recoverBtn.setAlpha(recoveryBusy ? 0.45f : 1f);
      if (plan.offerWol) {
        Views.button(recoveryRow, Lang.t("recover_wol_btn"), this::wolFromRecovery);
      }
    }
    if (serverOutdated()) {
      Views.callout(
          more,
          Views.Tone.WARNING,
          Lang.t("server_outdated_title"),
          Lang.f(
              "server_outdated_body",
              serverCompatVersion == null || serverCompatVersion.isEmpty()
                  ? "?"
                  : serverCompatVersion,
              RemoteProtocol.MIN_SERVER_COMPAT));
    }

    LinearLayout cmdRow = Views.actions(more);
    // v0.1.4: the copy buttons flip to "✓ 복사됨" for COPY_FEEDBACK_MS on success.
    final Button[] cmdButtons = new Button[2];
    cmdButtons[0] =
        Views.button(cmdRow, Lang.t("conn_copy_cmd"), () -> copyServerCommand(cmdButtons[0]));
    // v0.0.8: plain-text connection diagnostics (no token) for sharing / troubleshooting.
    cmdButtons[1] =
        Views.button(cmdRow, Lang.t("conn_diag_btn"), () -> copyConnectionDiagnostics(cmdButtons[1]));
    // v0.1.10: structured, redacted diagnostic report (token / auth header / pairing URL secret
    // removed, MAC and private IP suffixes masked).
    LinearLayout reportRow = Views.actions(more);
    final Button[] reportButtons = new Button[1];
    reportButtons[0] =
        Views.button(
            reportRow, Lang.t("diag_export_btn"), () -> copyDiagnosticReport(reportButtons[0]));

    // ---- v0.0.5 JSON backup: PC profiles + quick chips + trackpad settings (tokens opt-in) ----
    Views.divider(more);
    Views.caption(more, Lang.t("backup_sec"));
    Views.caption(more, Lang.t("backup_caption"));
    // v0.1.5: one-line status — last JSON backup time (with age) and the saved PC count.
    // v0.1.6: also "지금과 같음" / "이후 변경됨" against the setup saved at that export.
    Views.caption(
        more,
        RemoteBackup.lastBackupLine(
            RemotePrefs.lastBackupMs(this),
            profiles.size(),
            System.currentTimeMillis(),
            RemoteBackup.backupChangeState(RemotePrefs.lastBackupSignature(this), currentBackup())));
    Views.toggleRow(
        more,
        Lang.t("backup_tokens_title"),
        Lang.t("backup_tokens_sub"),
        backupIncludeTokens,
        (bv, checked) -> backupIncludeTokens = checked);
    LinearLayout backupRow = Views.actions(more);
    Views.button(backupRow, Lang.t("backup_export_btn"), this::startBackupExport);
    Views.button(backupRow, Lang.t("backup_import_btn"), this::startBackupImport);
    if (backupNotice != null && !backupNotice.isEmpty()) {
      Views.callout(
          more,
          backupNoticeError || backupNoticeWarning ? Views.Tone.WARNING : Views.Tone.SUCCESS,
          Lang.t(backupNoticeError ? "backup_reject_title" : "backup_result_title"),
          backupNotice);
    }

    RemoteLink.Target parsed = RemoteLink.parsePairingLink(hostText);
    if (parsed.hasHost() && !RemoteLink.isLanHost(parsed.host)) {
      Views.callout(more, Views.Tone.WARNING, null, Lang.t("conn_caption_lan_warn"));
    }
    Views.caption(more, Lang.t("conn_caption_trusted"));
  }

  /**
   * v0.1.0: "앱 정보" card — app version, the exactly four permissions the manifest declares
   * (as chips), the minimum compatible PC server version and a saved-PC count badge, gathered in
   * one place at the bottom of the SETTINGS tab.
   */
  private void buildAppInfoCard(LinearLayout page) {
    LinearLayout card =
        settingsGroupCard(page, "info", Lang.t("app_info_title"), settingsGroupSubtitle("info"));
    if (!"info".equals(settingsGroup)) return;
    TextView badge =
        Views.chip(
            this,
            Lang.f("app_info_saved_badge", profiles.size(), AppFacts.maxProfiles()),
            R.color.op_text_secondary,
            R.color.op_surface_high);
    // The group header already carries the title; keep the overline + badge row and the summary.
    Views.cardHeaderBadge(
        card, Lang.t("app_info_overline"), badge, Lang.t("app_info_summary"), null);

    String ver = versionLabel();
    Views.statusRow(
        card,
        Lang.t("app_info_version_label"),
        null,
        ver.isEmpty() ? Lang.t("app_info_version_unknown") : ver);

    Views.statusRow(
        card,
        Lang.f("app_info_perms_label", AppFacts.permissionCount()),
        null,
        Lang.f("app_info_perms_pill", AppFacts.permissionCount()));
    ViewGroup chipsRow = Views.chipFlow(this);
    chipsRow.setPadding(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    card.addView(chipsRow, new LinearLayout.LayoutParams(-1, -2));
    for (String permission : AppFacts.PERMISSIONS) {
      chipsRow.addView(
          Views.chip(
              this,
              AppFacts.shortPermission(permission),
              R.color.op_text_secondary,
              R.color.op_surface_high));
    }
    Views.caption(card, Lang.t("app_info_perms_note"));

    Views.statusRow(
        card,
        Lang.t("app_info_server_label"),
        null,
        Lang.f("app_info_server_value", AppFacts.minServerCompat()));
  }

  // ---------------------------------------------------------------- v0.0.5 JSON backup

  private RemoteBackup.Backup currentBackup() {
    RemoteBackup.Backup b = new RemoteBackup.Backup();
    b.profiles.addAll(profiles);
    b.urlChips.addAll(QuickChips.urls(chips));
    b.keyChips.addAll(QuickChips.keys(chips));
    b.cursorSens = RemotePrefs.cursorSens(this);
    b.scrollSens = RemotePrefs.scrollSens(this);
    b.tapClick = RemotePrefs.tapClick(this);
    b.naturalScroll = RemotePrefs.naturalScroll(this);
    b.haptics = RemotePrefs.haptics(this);
    b.includeTokens = backupIncludeTokens;
    return b;
  }

  /** Asks the system file picker (SAF, no storage permission) where to write the JSON backup. */
  private void startBackupExport() {
    RemoteBackup.Backup backup = currentBackup();
    // v0.1.0: count what exportJson actually writes (invalid entries / items over the cap are
    // dropped there), so the result toast and notice say how many PCs and chips were saved.
    RemoteBackup.ExportCounts counts = RemoteBackup.countExport(backup);
    pendingBackupJson = RemoteBackup.exportJson(backup);
    pendingBackupName = RemoteBackup.fileName(System.currentTimeMillis());
    pendingBackupProfiles = counts.profiles;
    pendingBackupChips = counts.chips();
    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("application/json");
    intent.putExtra(Intent.EXTRA_TITLE, pendingBackupName);
    try {
      startActivityForResult(intent, REQ_BACKUP_EXPORT);
    } catch (RuntimeException e) {
      pendingBackupJson = null;
      pendingBackupName = null;
      pendingBackupProfiles = 0;
      pendingBackupChips = 0;
      toast(Lang.t("backup_no_file_picker_toast"));
    }
  }

  /** Opens the system document picker for a PadRemote backup JSON file. */
  private void startBackupImport() {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("*/*");
    intent.putExtra(
        Intent.EXTRA_MIME_TYPES,
        new String[] {"application/json", "text/plain", "application/octet-stream"});
    try {
      startActivityForResult(intent, REQ_BACKUP_IMPORT);
    } catch (RuntimeException e) {
      toast(Lang.t("backup_no_file_picker_toast"));
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    Uri uri = resultCode == RESULT_OK && data != null ? data.getData() : null;
    if (requestCode == REQ_BACKUP_EXPORT) {
      final String json = pendingBackupJson;
      final String name = pendingBackupName;
      final int exportedProfiles = pendingBackupProfiles;
      final int exportedChips = pendingBackupChips;
      pendingBackupJson = null;
      pendingBackupName = null;
      pendingBackupProfiles = 0;
      pendingBackupChips = 0;
      if (uri == null) return;
      if (json == null) {
        // The activity was recreated without its saved state while the picker was open.
        toast(Lang.t("backup_lost_toast"));
        return;
      }
      runBackupIo(
          () -> {
            boolean ok = false;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
              if (out != null) {
                out.write(json.getBytes(StandardCharsets.UTF_8));
                out.flush();
                ok = true;
              }
            } catch (Exception ignored) {
              ok = false;
            }
            final boolean written = ok;
            deliver(
                () -> {
                  if (!alive()) return;
                  if (written) {
                    // v0.1.0: the export result shows the saved PC profile / chip counts in
                    // both the toast and the result callout under the backup buttons.
                    String saved =
                        Lang.f(
                            "backup_exported_toast",
                            name == null ? "" : name,
                            String.valueOf(exportedProfiles),
                            String.valueOf(exportedChips));
                    backupNoticeError = false;
                    backupNoticeWarning = false;
                    backupNotice =
                        Lang.f(
                            "backup_export_notice",
                            String.valueOf(exportedProfiles),
                            String.valueOf(exportedChips));
                    // v0.1.5: remember the export time for the backup card's last-backup line.
                    RemotePrefs.setLastBackupMs(this, System.currentTimeMillis());
                    // v0.1.6: remember what the file carries (profiles, chips, settings; no
                    // tokens) so the card says "지금과 같음" or "이후 변경됨" afterwards.
                    RemoteBackup.Backup exported = RemoteBackup.parse(json);
                    if (exported != null) {
                      RemotePrefs.setLastBackupSignature(this, RemoteBackup.backupSignature(exported));
                    }
                    toast(saved);
                    render();
                  } else {
                    toast(Lang.t("backup_write_failed_toast"));
                  }
                });
          });
      return;
    }
    if (requestCode == REQ_BACKUP_IMPORT && uri != null) {
      runBackupIo(
          () -> {
            String text = null;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
              if (in != null) {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int n;
                int total = 0;
                boolean tooBig = false;
                while ((n = in.read(chunk)) > 0) {
                  total += n;
                  if (total > RemoteBackup.MAX_BYTES) {
                    tooBig = true;
                    break;
                  }
                  buf.write(chunk, 0, n);
                }
                if (!tooBig) text = new String(buf.toByteArray(), StandardCharsets.UTF_8);
              }
            } catch (Exception ignored) {
              text = null;
            }
            final String body = text;
            deliver(
                () -> {
                  if (!alive()) return;
                  if (body == null) {
                    toast(Lang.t("backup_read_failed_toast"));
                    return;
                  }
                  applyBackup(body);
                });
          });
    }
  }

  /**
   * Validates a backup JSON and merges its profiles / chips / settings into the local prefs.
   * v0.0.6: fills a RestoreSummary (added / updated / skipped per item, skip reasons) and shows
   * it as the result callout card under the backup buttons.
   */
  private void applyBackup(String json) {
    // v0.1.10: strict validation BEFORE touching any profile / chip / setting. A rejected file
    // leaves every local value untouched (zero partial overwrite) and the callout names the
    // exact invalid field and reason.
    RemoteBackup.Validation validation = RemoteBackup.validate(json);
    RemoteBackup.Backup backup = validation.ok ? validation.backup : null;
    if (backup == null) {
      backupNoticeError = true;
      backupNoticeWarning = false;
      backupNotice =
          validation.reason.isEmpty()
              ? Lang.t("backup_invalid_toast")
              : validation.detail();
      toast(Lang.f("backup_reject_toast", validation.reason));
      render();
      return;
    }
    RemoteBackup.Backup beforeState = currentBackup();
    RemoteBackup.RestoreSummary sum = new RemoteBackup.RestoreSummary();
    sum.add(backup.parseSummary);
    profiles = RemoteBackup.mergeProfiles(profiles, backup.profiles, sum);
    RemotePrefs.saveProfiles(this, profiles);
    MediaWidgetProvider.refreshAll(this);
    chips = RemoteBackup.mergeChips(chips, backup.urlChips, true, sum);
    chips = RemoteBackup.mergeChips(chips, backup.keyChips, false, sum);
    RemotePrefs.saveChips(this, chips);
    RemotePrefs.setCursorSens(this, backup.cursorSens);
    RemotePrefs.setScrollSens(this, backup.scrollSens);
    RemotePrefs.setBool(this, RemotePrefs.KEY_TAP_CLICK, backup.tapClick);
    RemotePrefs.setBool(this, RemotePrefs.KEY_NATURAL_SCROLL, backup.naturalScroll);
    RemotePrefs.setBool(this, RemotePrefs.KEY_HAPTICS, backup.haptics);
    if (padView != null) padView.setTapClick(backup.tapClick);
    sum.settingsApplied = true;
    backupNoticeError = false;
    backupNoticeWarning = sum.skipped() > 0;
    // v0.1.7: append the difference summary against this device before the restore (counts,
    // content change when counts are equal, and the restored backup's own export stamp).
    backupNotice =
        backupSummaryText(sum)
            + "\n\n"
            + RestoreDelta.summaryBlock(beforeState, backup, currentBackup());
    toast(
        Lang.f(
            "backup_imported_toast",
            String.valueOf(profiles.size()),
            String.valueOf(chips.size())));
    render();
  }

  /** Localized multi-line restore summary for the result card (v0.0.6). */
  private String backupSummaryText(RemoteBackup.RestoreSummary s) {
    StringBuilder b = new StringBuilder();
    b.append(
        Lang.f(
            "backup_result_profiles",
            s.profilesAdded,
            s.profilesUpdated,
            s.profilesSkipped));
    b.append('\n')
        .append(Lang.f("backup_result_urls", s.urlChipsAdded, s.urlChipsUpdated, s.urlChipsSkipped));
    b.append('\n')
        .append(Lang.f("backup_result_keys", s.keyChipsAdded, s.keyChipsUpdated, s.keyChipsSkipped));
    if (s.skipped() > 0) {
      b.append('\n')
          .append(
              Lang.f(
                  "backup_result_skipped",
                  s.skippedInvalid,
                  s.skippedDuplicate,
                  s.skippedCap));
    }
    if (s.settingsApplied) b.append('\n').append(Lang.t("backup_result_settings"));
    return b.toString();
  }

  // ---------------------------------------------------------------- v0.0.3 PC profiles + WOL

  private interface NameDone {
    void done(String name);
  }

  private boolean profileMatchesInputs(PcProfiles.Profile p) {
    String host = RemoteLink.cleanHost(hostText);
    int port = RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
    return p != null && p.host.equals(host) && p.port == port;
  }

  /** The saved profile for the host + port currently shown in the fields, or null. */
  private PcProfiles.Profile matchingProfile() {
    return PcProfiles.findByEndpoint(
        profiles,
        RemoteLink.cleanHost(hostText),
        RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT));
  }

  /** One-tap profile switch: fills host / port / token / MAC, saves them and reconnects. */
  private void applyProfile(final PcProfiles.Profile p) {
    if (p == null) return;
    hostText = p.host;
    portText = String.valueOf(p.port);
    tokenText = p.token;
    macText = p.mac == null ? "" : p.mac;
    RemotePrefs.saveConnection(this, new RemoteLink.Target(p.host, p.port, p.token));
    RemotePrefs.saveMac(this, macText);
    userPausedConnection = false;
    render();
    toast(Lang.f("profile_switch_toast", p.displayLabel()));
    verifyConnection(
        false,
        (ok, detail) -> {
          if (ok) {
            toast(
                Lang.f(
                    "conn_connected_toast",
                    detail == null || detail.isEmpty() ? p.host : detail));
          }
        });
  }

  /**
   * v0.1.19: chooses the one saved PC the home-screen media widget controls. Stored by profile id,
   * independent from the active connection, then every placed widget is re-rendered.
   */
  private void pickWidgetProfile(final PcProfiles.Profile p) {
    if (p == null) return;
    RemotePrefs.setWidgetProfile(this, p.id);
    // v0.1.21: reset both widget results (status, identity and save time) for a new widget PC.
    RemotePrefs.resetWidgetStatus(this);
    // v0.1.20: a new widget PC drops the 1×1 status widget's old ping / state (never shows the
    // previous PC's ms).
    RemotePrefs.resetStatusWidget(this);
    MediaWidgetProvider.refreshAll(this);
    StatusWidgetProvider.refreshAll(this);
    toast(Lang.f("widget_target_set_toast", p.displayLabel()));
    render();
  }

  /** Saves the current fields as a profile (updates an existing host:port, else asks a name). */
  private void saveCurrentProfile() {
    saveInputs();
    if (!RemoteLink.isValidHost(hostText)) {
      toast(Lang.t("conn_err_host"));
      return;
    }
    final String host = hostText;
    final int port = RemoteLink.parsePort(portText, RemoteProtocol.DEFAULT_PORT);
    final String token = tokenText;
    final String mac = macText == null ? "" : macText.trim();
    PcProfiles.Profile existing = PcProfiles.findByEndpoint(profiles, host, port);
    if (existing != null) {
      profiles =
          PcProfiles.upsert(
              profiles, new PcProfiles.Profile(existing.id, existing.label, host, port, token, mac));
      RemotePrefs.saveProfiles(this, profiles);
      MediaWidgetProvider.refreshAll(this);
      toast(Lang.f("profile_updated_toast", existing.displayLabel()));
      render();
      return;
    }
    if (profiles.size() >= PcProfiles.MAX_PROFILES) {
      toast(Lang.t("profile_full_toast"));
      return;
    }
    String suggestion = pcName == null || pcName.trim().isEmpty() ? host : pcName.trim();
    showProfileNameDialog(
        suggestion,
        name -> {
          PcProfiles.Profile created =
              new PcProfiles.Profile(PcProfiles.newId(profiles), name, host, port, token, mac);
          profiles = PcProfiles.upsert(profiles, created);
          RemotePrefs.saveProfiles(this, profiles);
          MediaWidgetProvider.refreshAll(this);
          toast(Lang.f("profile_saved_toast", created.displayLabel()));
          render();
        });
  }

  // ------------------------------------------------ v0.1.9 dialog frame (scroll + 85% cap)

  /**
   * v0.1.9: every app dialog is built on this frame — an opaque box with a title, a scrolling
   * body (add content to {@code body}) and a fixed action row at the bottom (취소 / 저장 / 확인)
   * added to {@code box} after the scroll. {@link #showDialogFrame} caps the window height.
   */
  private static final class DialogFrame {
    Dialog dialog;
    DialogColumn box;
    LinearLayout body;
  }

  /**
   * v0.1.9: vertical dialog column. On every measure pass it reserves the fixed chrome (padding +
   * title + action row) first, then caps the scrolling body so title + body + buttons never
   * exceed {@link ScreenFit#dialogBudgetPx} (85 % of the screen, or less when the window was
   * shrunk above the keyboard). The action row therefore always stays on screen.
   */
  private static final class DialogColumn extends LinearLayout {
    CappedScrollView bodyScroll;

    DialogColumn(Context c) {
      super(c);
      setOrientation(LinearLayout.VERTICAL);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
      int width = MeasureSpec.getSize(widthMeasureSpec);
      int innerW = Math.max(0, width - getPaddingLeft() - getPaddingRight());
      int chrome = getPaddingTop() + getPaddingBottom();
      int childW = MeasureSpec.makeMeasureSpec(innerW, MeasureSpec.AT_MOST);
      int childH = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
      for (int i = 0; i < getChildCount(); i++) {
        View child = getChildAt(i);
        if (child.getVisibility() == View.GONE) continue;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
        if (child == bodyScroll) {
          // v0.1.39 (NextStop v0.1.39 audit parity): the scroll view's own vertical margins are
          // fixed height too — counting them keeps the box inside the budget.
          chrome += lp.topMargin + lp.bottomMargin;
          continue;
        }
        child.measure(childW, childH);
        chrome += child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
      }
      int displayH = getResources().getDisplayMetrics().heightPixels;
      int avail =
          MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED
              ? 0
              : MeasureSpec.getSize(heightMeasureSpec);
      int budget = ScreenFit.dialogBudgetPx(displayH, avail);
      int scrollMax = 0;
      if (bodyScroll != null) {
        // v0.1.39: when the fixed chrome (a 5-button summary column) fills the budget, the body
        // keeps a 72 dp floor instead of collapsing to 0 px.
        scrollMax =
            ScreenFit.dialogScrollHeightPx(
                budget, chrome, Views.dp(getContext(), UiScale.MIN_SCROLL_DP));
        bodyScroll.setMaxHeight(scrollMax);
      }
      // v0.1.39 ([기록 요약] boxCap safety, NextStop v0.1.39 parity): never cut the box below
      // chrome + scroll max, so the bottom buttons of a tall column stay on screen.
      int boxCap = ScreenFit.dialogBoxCapPx(budget, chrome, scrollMax);
      super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(boxCap, MeasureSpec.AT_MOST));
    }
  }

  /** v0.1.9: ScrollView whose measured height is capped by the dialog column's budget. */
  private static final class CappedScrollView extends ScrollView {
    private int maxHeightPx = -1;

    CappedScrollView(Context c) {
      super(c);
    }

    void setMaxHeight(int px) {
      maxHeightPx = Math.max(0, px);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
      if (maxHeightPx >= 0) {
        heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);
      }
      super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
  }

  /**
   * Builds a dialog frame: opaque box, title, scrollable body, capped measure (v0.1.9).
   * v0.1.11: 20dp padding (UiScale.DIALOG_PAD_DP, was 26/28dp) and a 17sp capped title.
   */
  private DialogFrame startDialogFrame(String titleText) {
    DialogFrame f = new DialogFrame();
    f.dialog = new Dialog(this);
    f.dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    DialogColumn box = new DialogColumn(this);
    resetDialogPaletteHooks();
    trackDialogBackground(box);
    int pad = Views.dp(this, UiScale.DIALOG_PAD_DP);
    box.setPadding(pad, pad, pad, pad);
    f.box = box;

    TextView title = new TextView(this);
    title.setText(titleText);
    sizeDialogText(title, UiScale.DIALOG_TITLE_SP);
    title.setTypeface(Views.medium());
    trackDialogText(title, R.color.op_text);
    // v0.1.9: TalkBack announces the dialog's title when its window opens.
    box.setAccessibilityPaneTitle(titleText == null ? "" : titleText);
    box.addView(title, new LinearLayout.LayoutParams(-1, -2));

    CappedScrollView scroll = new CappedScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setFillViewport(false);
    LinearLayout body = new LinearLayout(this);
    body.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
    box.bodyScroll = scroll;
    box.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
    f.body = body;
    return f;
  }

  /** Shows a dialog frame: fixed width, WRAP_CONTENT height capped by DialogColumn, resize for IME. */
  private void showDialogFrame(DialogFrame f) {
    if (f == null || f.dialog == null || f.box == null) return;
    f.dialog.setContentView(f.box);
    Window w = f.dialog.getWindow();
    if (w != null) {
      w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
      w.setLayout(dialogWidthPx(), WindowManager.LayoutParams.WRAP_CONTENT);
      // v0.1.9: let the dialog window shrink above the keyboard; DialogColumn hands the freed
      // height to the scrolling body so 취소/저장/확인 stay visible.
      w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    showTrackedDialog(f.dialog);
  }

  /** Small opaque dialog that asks for a profile label (defaults to the PC name / host). */
  private void showProfileNameDialog(String suggestion, final NameDone done) {
    showNameDialog(
        Lang.t("profile_save_title"),
        Lang.t("profile_save_hint"),
        Lang.t("profile_save_ok"),
        suggestion,
        done);
  }

  /** Generic small opaque dialog that asks for a short name (profile label, URL chip label…). */
  private void showNameDialog(
      String dialogTitle,
      String hint,
      String okLabel,
      String suggestion,
      final NameDone done) {
    if (!alive()) return;
    // v0.1.9: scrollable body + fixed 취소/저장 row, window capped (85 % of screen / above keyboard).
    final DialogFrame tf = startDialogFrame(dialogTitle);
    final Dialog dialog = tf.dialog;
    LinearLayout box = tf.box;

    final String fallback = suggestion == null ? "" : suggestion.trim();
    final EditText name =
        trackDialogField(
            editField(
                tf.body,
                fallback,
                hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                false,
                1));
    name.setSelection(name.getText() == null ? 0 : name.getText().length());

    LinearLayout row = Views.actions(box);
    dialogButton(row, Lang.t("power_cancel"), false, () -> dialog.dismiss());
    dialogButton(
        row,
        okLabel,
        true,
        () -> {
          String value = name.getText() == null ? "" : name.getText().toString().trim();
          value = TextLimits.cut(value, PcProfiles.MAX_LABEL);
          if (value.isEmpty()) value = fallback;
          dialog.dismiss();
          if (done != null) done.done(value);
        });

    showDialogFrame(tf);
  }

  /**
   * v0.0.7: one-tap edit of the active profile (name / host / port). When {@code asCopy} is true
   * the dialog edits a brand-new copy of {@code source} (new id, prefilled copy label) and saves
   * it only when the user confirms; a host:port already used by another profile is refused.
   */
  private void showProfileEditDialog(final PcProfiles.Profile source, final boolean asCopy) {
    if (source == null || !alive()) return;
    // v0.1.9: 3 fields + 취소/저장 — the scrollable body keeps the buttons on screen on a phone
    // in landscape and while the keyboard is open.
    final DialogFrame tf = startDialogFrame(Lang.t("profile_edit_title"));
    final Dialog dialog = tf.dialog;
    LinearLayout box = tf.box;
    LinearLayout body = tf.body;

    trackDialogLabel(fieldLabel(body, Lang.t("profile_save_title")), R.color.op_text_secondary);
    final EditText nameF =
        trackDialogField(
            editField(
                body,
                asCopy ? PcProfiles.copyLabel(source, Lang.t("profile_copy_suffix")) : source.label,
                Lang.t("profile_save_hint"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                false,
                1));
    trackDialogLabel(fieldLabel(body, "IP"), R.color.op_text_secondary);
    final EditText hostF =
        trackDialogField(
            editField(
                body,
                source.host,
                Lang.t("conn_host_hint"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                false,
                1));
    hostF.setContentDescription(Lang.t("conn_host_hint"));
    trackDialogLabel(fieldLabel(body, Lang.t("conn_port_hint")), R.color.op_text_secondary);
    // v0.1.19: unified numeric field in the dialog too — [−] number [+] 선택 + inline range error.
    final NumField portNum =
        numField(
            body,
            Lang.t("conn_port_hint"),
            "",
            source.port,
            NumberRules.PORT_MIN,
            NumberRules.PORT_MAX,
            "",
            null,
            true,
            null);
    final EditText portF = portNum.edit;
    portF.setContentDescription(Lang.t("conn_port_hint"));
    rememberDialogText(portF, UiScale.INPUT_SP, UiScale.BUTTON_MAX_FONT_SCALE);
    dialogPaletteHooks.add(() -> applyDialogFieldPalette(portF));

    LinearLayout row = Views.actions(box);
    dialogButton(row, Lang.t("power_cancel"), false, () -> dialog.dismiss());
    dialogButton(
        row,
        Lang.t("profile_save_ok"),
        true,
        () -> {
          String rawHost = hostF.getText() == null ? "" : hostF.getText().toString().trim();
          String host = RemoteLink.cleanHost(rawHost);
          if (!RemoteLink.isValidHost(host)) {
            toast(Lang.t("conn_err_host"));
            return;
          }
          String portRaw = portF.getText() == null ? "" : portF.getText().toString();
          NumberRules.Result pr =
              NumberRules.parse(portRaw, NumberRules.PORT_MIN, NumberRules.PORT_MAX);
          if (!pr.valid) {
            String msg =
                NumberRules.errorMessage(pr, NumberRules.PORT_MIN, NumberRules.PORT_MAX);
            portNum.validate();
            toast(msg);
            return;
          }
          int port = pr.value;
          if (!RemoteLink.isValidPort(port)) {
            toast(Lang.t("profile_edit_port_bad"));
            return;
          }
          String editingId = asCopy ? null : source.id;
          PcProfiles.Profile conflict = PcProfiles.findConflict(profiles, host, port, editingId);
          if (conflict != null) {
            toast(Lang.f("profile_edit_conflict", conflict.displayLabel()));
            return;
          }
          String label = nameF.getText() == null ? "" : nameF.getText().toString().trim();
          label = TextLimits.cut(label, PcProfiles.MAX_LABEL);
          String id = editingId == null ? PcProfiles.newId(profiles) : editingId;
          PcProfiles.Profile edited =
              new PcProfiles.Profile(id, label, host, port, source.token, source.mac);
          boolean wasActive = !asCopy && profileMatchesInputs(source);
          profiles = PcProfiles.upsert(profiles, edited);
          RemotePrefs.saveProfiles(this, profiles);
          MediaWidgetProvider.refreshAll(this);
          if (wasActive) {
            // Keep the connection fields in sync with the edited profile.
            hostText = edited.host;
            portText = String.valueOf(edited.port);
            tokenText = edited.token;
            RemotePrefs.saveConnection(
                this, new RemoteLink.Target(edited.host, edited.port, edited.token));
          }
          dialog.dismiss();
          toast(
              Lang.f(
                  asCopy ? "profile_saved_toast" : "profile_updated_toast",
                  edited.displayLabel()));
          render();
        });

    showDialogFrame(tf);
  }

  /** v0.0.7: opens the edit dialog prefilled as a copy of {@code p} (new id, copy label). */
  private void duplicateProfile(final PcProfiles.Profile p) {
    if (p == null) return;
    if (profiles.size() >= PcProfiles.MAX_PROFILES) {
      toast(Lang.t("profile_full_toast"));
      return;
    }
    showProfileEditDialog(p, true);
  }

  private void confirmDeleteProfile(final PcProfiles.Profile p) {
    if (p == null) return;
    showGlassDialog(
        Lang.t("profile_delete_title"),
        Lang.f("profile_delete_body", p.displayLabel()),
        Lang.t("profile_delete_ok"),
        Lang.t("power_cancel"),
        () -> {
          profiles = PcProfiles.remove(profiles, p.id);
          RemotePrefs.saveProfiles(this, profiles);
          MediaWidgetProvider.refreshAll(this);
          toast(Lang.t("profile_deleted_toast"));
          render();
        },
        null,
        true);
  }

  /** True when the phone is on Wi‑Fi or Ethernet — a UDP broadcast needs a LAN link. */
  private boolean onWifi() {
    try {
      android.net.ConnectivityManager cm =
          (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
      if (cm == null) return true; // unknown: never wrongly blame Wi‑Fi
      android.net.Network n = cm.getActiveNetwork();
      if (n == null) return false;
      android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(n);
      return caps != null
          && (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
              || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET));
    } catch (RuntimeException e) {
      return true;
    }
  }

  /**
   * Sends the Wake-on-LAN magic packet for the entered MAC on the worker thread. v0.0.4: the
   * result code drives a cause-specific guidance callout (not on Wi‑Fi / socket failed / packet
   * sent — check BIOS WOL, wired LAN, Fast Startup) instead of a bare "failed" toast.
   */
  private void wakePc() {
    final String mac = PcProfiles.normalizeMac(macText);
    if (mac == null) {
      toast(Lang.t("mac_invalid_toast"));
      return;
    }
    macText = mac;
    RemotePrefs.saveMac(this, mac);
    final String hint = RemoteLink.cleanHost(hostText);
    final boolean wifi = onWifi();
    try {
      runInWorker(
          () -> {
            final int result = WakeOnLan.sendResult(mac, hint);
            final String guideKey = WakeOnLan.guidanceKey(result, wifi);
            deliver(
                () -> {
                  if (!alive()) return;
                  final boolean ok = result == WakeOnLan.SEND_OK;
                  toast(Lang.t(ok ? "wol_sent_toast" : "wol_failed_toast"));
                  wolNotice = Lang.t(guideKey);
                  wolNoticeError = !ok;
                  if (macField != null && !mac.equals(macField.getText().toString())) {
                    macField.setText(mac);
                  }
                  render();
                });
          });
    } catch (RuntimeException rejected) {
      toast(Lang.t("wol_failed_toast"));
    }
  }

  private void buildPadSettingsCard(LinearLayout page) {
    LinearLayout card =
        settingsGroupCard(page, "pad", Lang.t("padset_sec_title"), settingsGroupSubtitle("pad"));
    if (!"pad".equals(settingsGroup)) return;
    addSensitivitySlider(
        card,
        Lang.t("padset_cursor_label"),
        RemotePrefs.cursorSens(this),
        "padset_cursor_a11y",
        true,
        8);
    Views.divider(card);
    addSensitivitySlider(
        card,
        Lang.t("padset_scroll_label"),
        RemotePrefs.scrollSens(this),
        "padset_scroll_a11y",
        false,
        0);
    Views.divider(card);
    Views.toggleRow(
        card,
        Lang.t("padset_tap_title"),
        Lang.t("padset_tap_caption"),
        RemotePrefs.tapClick(this),
        (bv, checked) -> {
          RemotePrefs.setBool(this, RemotePrefs.KEY_TAP_CLICK, checked);
          if (padView != null) padView.setTapClick(checked);
        });
    Views.toggleRow(
        card,
        Lang.t("padset_natural_title"),
        Lang.t("padset_natural_caption"),
        RemotePrefs.naturalScroll(this),
        (bv, checked) -> RemotePrefs.setBool(this, RemotePrefs.KEY_NATURAL_SCROLL, checked));
    Views.toggleRow(
        card,
        Lang.t("padset_haptics_title"),
        Lang.t("padset_haptics_caption"),
        RemotePrefs.haptics(this),
        (bv, checked) -> RemotePrefs.setBool(this, RemotePrefs.KEY_HAPTICS, checked));
    Views.toggleRow(
        card,
        Lang.t("padset_keep_awake_title"),
        Lang.t("padset_keep_awake_caption"),
        RemotePrefs.keepAwake(this),
        (bv, checked) -> {
          RemotePrefs.setBool(this, RemotePrefs.KEY_KEEP_AWAKE, checked);
          applyKeepAwake();
        });
  }

  private void buildThemeCard(LinearLayout page) {
    LinearLayout card =
        settingsGroupCard(page, "theme", Lang.t("theme_title"), settingsGroupSubtitle("theme"));
    if (!"theme".equals(settingsGroup)) return;
    final String mode = ThemePreference.mode(this);
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
    rp.setMargins(0, Views.dp(this, 8), 0, 0);
    card.addView(row, rp);
    Views.langChoiceCell(row, Lang.t("theme_dark"), ThemeMode.DARK.equals(mode), () -> onThemeModeChoice(ThemeMode.DARK));
    Views.langChoiceCell(row, Lang.t("theme_light"), ThemeMode.LIGHT.equals(mode), () -> onThemeModeChoice(ThemeMode.LIGHT));
    LinearLayout autoRow = new LinearLayout(this);
    autoRow.setOrientation(LinearLayout.VERTICAL);
    card.addView(autoRow, new LinearLayout.LayoutParams(-1, -2));
    Views.langChoiceCell(autoRow, Lang.t("theme_auto"), ThemeMode.SYSTEM.equals(mode), () -> onThemeModeChoice(ThemeMode.SYSTEM));
    Views.caption(card, Lang.t("theme_auto_hint"));
  }

  private void onThemeModeChoice(String mode) {
    if (updateBusy || updateChecking) {
      toast(Lang.t("back_busy_toast"));
      return;
    }
    final String chosen = ThemeMode.normalize(mode);
    if (ThemePreference.mode(this).equals(chosen)) return;
    ThemePreference.setMode(this, chosen);
    recreate();
  }

  // ---------------------------------------------------------------- LIQUID GLASS

  private void buildGlassCard(LinearLayout page) {
    LinearLayout card =
        settingsGroupCard(page, "glass", Lang.t("glass_title"), settingsGroupSubtitle("glass"));
    if (!"glass".equals(settingsGroup)) return;
    addGlassSlider(
        card,
        Lang.t("glass_dock_label"),
        LiquidGlassDrawable.currentDockPercent(this),
        true,
        "a11y_glass_dock_slider",
        "a11y_glass_dock_value",
        true);
    Views.divider(card);
    addGlassSlider(
        card,
        Lang.t("glass_card_label"),
        LiquidGlassDrawable.currentCardPercent(this),
        false,
        "a11y_glass_card_slider",
        "a11y_glass_card_value",
        false);
  }

  private void addGlassSlider(
      LinearLayout card,
      String labelText,
      int saved,
      final boolean dock,
      final String a11ySliderKey,
      final String a11yValueKey,
      boolean first) {
    LinearLayout head = new LinearLayout(this);
    head.setOrientation(LinearLayout.HORIZONTAL);
    head.setGravity(Gravity.CENTER_VERTICAL);
    TextView name = new TextView(this);
    name.setText(labelText);
    name.setTextSize(Views.BODY);
    name.setTypeface(Views.medium());
    name.setTextColor(ink(R.color.op_text));
    name.setSingleLine(false);
    name.setMaxLines(2);
    name.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
    np.setMargins(0, Views.dp(this, first ? UiSpec.TWO : 0), 0, 0);
    head.addView(name, np);
    card.addView(head, new LinearLayout.LayoutParams(-1, -2));

    final SeekBar bar = new SeekBar(this);
    Views.styleGlassSlider(this, bar, saved, GlassOpacity.MAX);
    bar.setContentDescription(Lang.f(a11ySliderKey, GlassOpacity.label(saved)));
    final boolean[] syncing = {false};
    final NumField f =
        numField(
            card,
            labelText,
            "%",
            GlassOpacity.clamp(saved),
            NumberRules.PERCENT_MIN,
            NumberRules.PERCENT_MAX,
            a11yValueKey,
            value -> {
              int pct = GlassOpacity.clamp(value);
              if (bar.getProgress() != pct) {
                syncing[0] = true;
                bar.setProgress(pct);
                syncing[0] = false;
              }
              bar.setContentDescription(Lang.f(a11ySliderKey, GlassOpacity.label(pct)));
              if (dock) {
                LiquidGlassDrawable.saveDockPercent(MainActivity.this, pct);
                LiquidGlassDrawable.previewDockTransparency(pct);
                GlassDock.previewTransparency(pct);
              } else {
                LiquidGlassDrawable.saveCardPercent(MainActivity.this, pct);
                LiquidGlassDrawable.previewCardTransparency(pct);
              }
            },
            true,
            dock ? NUM_DOCK_OPACITY : NUM_CARD_OPACITY);
    card.addView(bar, new LinearLayout.LayoutParams(-1, -2));

    LinearLayout ends = new LinearLayout(this);
    ends.setOrientation(LinearLayout.HORIZONTAL);
    TextView opaque = new TextView(this);
    opaque.setText(Lang.t("glass_endpoint_opaque"));
    opaque.setTextSize(Views.CAPTION);
    opaque.setTextColor(ink(R.color.op_text_muted));
    ends.addView(opaque, new LinearLayout.LayoutParams(0, -2, 1f));
    TextView clear = new TextView(this);
    clear.setText(Lang.t("glass_endpoint_clear"));
    clear.setTextSize(Views.CAPTION);
    clear.setTextColor(ink(R.color.op_text_muted));
    clear.setGravity(Gravity.END);
    ends.addView(clear, new LinearLayout.LayoutParams(0, -2, 1f));
    LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, -2);
    ep.setMargins(0, 0, 0, Views.dp(this, UiSpec.GROUP_GAP));
    card.addView(ends, ep);

    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          private void apply(int progress) {
            int pct = GlassOpacity.clamp(progress);
            bar.setContentDescription(Lang.f(a11ySliderKey, GlassOpacity.label(pct)));
            if (syncing[0]) return;
            syncing[0] = true;
            f.setValue(pct);
            syncing[0] = false;
            if (dock) {
              LiquidGlassDrawable.saveDockPercent(MainActivity.this, pct);
              LiquidGlassDrawable.previewDockTransparency(pct);
              GlassDock.previewTransparency(pct);
            } else {
              LiquidGlassDrawable.saveCardPercent(MainActivity.this, pct);
              LiquidGlassDrawable.previewCardTransparency(pct);
            }
          }

          @Override
          public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            apply(progress);
          }

          @Override
          public void onStartTrackingTouch(SeekBar seekBar) {
            disallowScrollWhileDragging(seekBar, true);
          }

          @Override
          public void onStopTrackingTouch(SeekBar seekBar) {
            disallowScrollWhileDragging(seekBar, false);
            apply(seekBar.getProgress());
          }
        });
  }

  /**
   * While a slider is being dragged, stop the surrounding ScrollView from stealing the touch
   * (a slightly diagonal drag inside the ScrollView used to cancel the slider mid-gesture).
   */
  private static void disallowScrollWhileDragging(View bar, boolean disallow) {
    ViewParent parent = bar == null ? null : bar.getParent();
    if (parent != null) parent.requestDisallowInterceptTouchEvent(disallow);
  }

  // ---------------------------------------------------------------- ICON

  private void buildIconCard(LinearLayout page) {
    LinearLayout card =
        settingsGroupCard(page, "icon", Lang.t("icon_title"), settingsGroupSubtitle("icon"));
    if (!"icon".equals(settingsGroup)) return;
    final int columns =
        NarrowLayout.iconColumns(getResources().getConfiguration().screenWidthDp);
    final List<IconChoice.Option> options = IconChoice.options();
    for (int start = 0; start < options.size(); start += columns) {
      LinearLayout row = new LinearLayout(this);
      row.setOrientation(LinearLayout.HORIZONTAL);
      LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
      card.addView(row, rp);
      int end = Math.min(start + columns, options.size());
      for (int i = start; i < end; i++) {
        final IconChoice.Option option = options.get(i);
        final boolean selected = option.id.equals(iconChoice);
        Views.iconChoiceCell(
            row, iconPreviewRes(option.id), option.label(), selected, () -> onIconChoice(option.id));
      }
      for (int i = end - start; i < columns; i++) {
        row.addView(new View(this), new LinearLayout.LayoutParams(0, -2, 1f));
      }
    }
    if (iconProblem != null) {
      Views.callout(card, Views.Tone.WARNING, Lang.t("icon_switch_failed_title"), iconProblem);
    } else if (iconNotice != null) {
      Views.callout(card, Views.Tone.SUCCESS, Lang.t("icon_switched_title"), iconNotice);
    }
    Views.caption(card, Lang.f("icon_current_caption", IconChoice.label(iconChoice)));
    Views.caption(card, IconChoice.launcherDelayNote());
  }

  private static int iconPreviewRes(String id) {
    switch (IconChoice.normalize(id)) {
      case "dark":
        return R.drawable.ic_icon_preview_dark;
      case "light":
        return R.drawable.ic_icon_preview_light;
      case "cursor":
        return R.drawable.ic_icon_preview_cursor;
      case "media":
        return R.drawable.ic_icon_preview_media;
      default:
        return R.drawable.ic_icon_preview_classic;
    }
  }

  private void onIconChoice(final String id) {
    final String chosen = IconChoice.normalize(id);
    if (chosen.equals(iconChoice) && iconProblem == null) return;
    LauncherIcons.Result result = LauncherIcons.apply(this, chosen);
    if (result.ok) {
      iconChoice = chosen;
      iconProblem = null;
      iconNotice = IconChoice.switchNotice(chosen);
    } else {
      iconChoice = LauncherIcons.selected(this);
      iconNotice = null;
      iconProblem = result.error == null ? Lang.t("icon_err_switch_generic") : result.error;
    }
    render();
  }

  // ---------------------------------------------------------------- LANGUAGE

  private void buildLanguageCard(LinearLayout page) {
    LinearLayout card =
        settingsGroupCard(page, "lang", Lang.t("lang_title"), settingsGroupSubtitle("lang"));
    if (!"lang".equals(settingsGroup)) return;
    final String saved = Languages.saved(this);
    LinearLayout autoRow = new LinearLayout(this);
    autoRow.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(-1, -2);
    arp.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
    card.addView(autoRow, arp);
    Views.langChoiceCell(autoRow, Lang.t("lang_auto"), Lang.AUTO.equals(saved), () -> onLanguageChoice(Lang.AUTO));
    final List<String> supported = Lang.SUPPORTED;
    final int columns =
        NarrowLayout.languageColumns(getResources().getConfiguration().screenWidthDp);
    for (int start = 0; start < supported.size(); start += columns) {
      LinearLayout row = new LinearLayout(this);
      row.setOrientation(LinearLayout.HORIZONTAL);
      LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
      card.addView(row, rp);
      for (int i = start; i < start + columns && i < supported.size(); i++) {
        final String code = supported.get(i);
        Views.langChoiceCell(row, Lang.displayName(code), code.equals(saved), () -> onLanguageChoice(code));
      }
      for (int i = Math.min(start + columns, supported.size()) - start; i < columns; i++) {
        row.addView(new View(this), new LinearLayout.LayoutParams(0, -2, 1f));
      }
    }
    Views.caption(card, Lang.t("lang_saved_caption"));
  }

  private void onLanguageChoice(final String choice) {
    final String normalized = Lang.normalizeChoice(choice);
    Languages.save(this, normalized);
    Lang.setLanguage(Lang.resolve(normalized, Languages.deviceLocale(this)));
    render();
  }

  // ---------------------------------------------------------------- UPDATE

  private void buildUpdateCard(LinearLayout page) {
    LinearLayout card =
        settingsGroupCard(page, "update", Lang.t("update_title"), settingsGroupSubtitle("update"));
    if (!"update".equals(settingsGroup)) return;

    Views.toggleRow(
        card,
        Lang.t("update_popup_title"),
        Lang.t("update_popup_caption"),
        UpdateCenter.popupEnabled(this),
        (buttonView, isChecked) -> UpdateCenter.setPopupEnabled(this, isChecked));

    // v0.1.31: while a cancel is in flight the busy row stays on "취소하는 중…" and the progress
    // caption is not drawn (frozen) — a re-render (or a recreated screen) restores the same state.
    final boolean histCancelingDownload =
        updateBusy && (updateCancelRequested || UpdateCenter.isDownloadCancelling());
    if (updateChecking || updateBusy) {
      String busyShown =
          updateBusyText == null || updateBusyText.isEmpty() ? Lang.t("update_checking") : updateBusyText;
      if (histCancelingDownload) busyShown = UpdateHistory.cancelLine();
      addBusyRow(card, busyShown);
      if (updateBusyView != null) {
        // v0.1.39 (PadCTS v1.3.15 parity): polite live region with the initial contentDescription
        // fixed to what the row shows; later updates change it only on a forced retry / cancel.
        updateBusyView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        updateBusyView.setContentDescription(busyShown);
      }
      // v0.1.39: the progress line comes from UpdateCenter's immutable snapshot (last percent,
      // retry number) so a recreated screen continues where the download is instead of freezing.
      if (updateBusy && !histCancelingDownload) {
        updateProgressText = UpdateCenter.downloadProgressText();
      }
      if (updateBusy
          && !histCancelingDownload
          && updateProgressText != null
          && !updateProgressText.isEmpty()) {
        // v0.1.10: "다운로드 중 42% · 0.4 / 1.0 MB" (indeterminate "0.4 MB" when Content-Length is unknown).
        updateProgressView = Views.caption(card, Lang.f("update_download_progress", updateProgressText));
        // v0.1.39: the progress caption is the polite live region — its contentDescription starts
        // fixed at the current snapshot and changes only when UpdateProgress.announceBucket
        // advances (10% / 1 MB).
        updateProgressView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        updateProgressView.setContentDescription(
            Lang.f("update_download_progress", updateProgressText));
        updateAnnounceBucket = UpdateCenter.downloadAnnounceBucket();
      }
      if (updateBusy && !histCancelingDownload && UpdateCenter.isDownloadInFlight()) {
        // v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 cross-patch): solid horizontal progress bar
        // (single colour track + fill, 0% gradient) driven by UpdateProgress.barState —
        // determinate 0..100 with a known total, indeterminate while the total is unknown, and
        // hidden on cancel / completion / failure.
        int barState = UpdateCenter.downloadProgressBarState(true);
        if (barState != UpdateProgress.BAR_HIDDEN) {
          ProgressBar bar =
              new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
          bar.setMax(100);
          int accent = ink(R.color.op_primary);
          bar.setProgressTintList(ColorStateList.valueOf(accent));
          bar.setIndeterminateTintList(ColorStateList.valueOf(accent));
          bar.setProgressDrawable(new Views.SolidBar(this));
          bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
          if (barState == UpdateProgress.BAR_INDETERMINATE) {
            bar.setIndeterminate(true);
          } else {
            bar.setIndeterminate(false);
            bar.setProgress(barState);
          }
          LinearLayout.LayoutParams barLp =
              new LinearLayout.LayoutParams(-1, Views.dp(this, Views.UPDATE_BAR_DP));
          barLp.setMargins(0, Views.dp(this, UiSpec.ONE), 0, 0);
          card.addView(bar, barLp);
          updateProgressBarView = bar;
        }
      }
      if (updateBusy && UpdateCenter.isDownloadInFlight()) {
        // v0.1.30: [다운로드 취소] interrupts the download worker thread — the retry pause wakes at
        // once, the regular .part is removed and the previously verified APK stays intact.
        // v0.1.31: while canceling the button reads "취소하는 중…", is disabled and tells TalkBack
        // the current state (a disabled button must not still say "취소").
        LinearLayout cancelRow = Views.actions(card);
        Button cancelBtn =
            Views.button(
                cancelRow,
                histCancelingDownload
                    ? UpdateHistory.cancelLine()
                    : Lang.t("update_download_cancel_btn"),
                this::cancelUpdateDownload);
        cancelBtn.setEnabled(!histCancelingDownload);
        cancelBtn.setAlpha(histCancelingDownload ? 0.45f : 1f);
        cancelBtn.setContentDescription(
            Lang.t(
                histCancelingDownload
                    ? "update_download_cancel_a11y_canceling"
                    : "update_download_cancel_a11y"));
      }
    }
    if (updateNotice != null && !updateNotice.isEmpty()) {
      LinearLayout noticeBox =
          Views.callout(
              card,
              updateNoticeError
                  ? Views.Tone.WARNING
                  : (updateNoticeInfo ? Views.Tone.INFO : Views.Tone.SUCCESS),
              Lang.t(
                  updateNoticeError
                      ? "problem_title"
                      : (updateNoticeInfo ? "update_canceled_title" : "done_title")),
              updateNotice);
      // v0.1.39: the result callout is a polite live region so TalkBack reads the outcome
      // (verified / installed / canceled / failed) when the busy row disappears.
      TextView noticeBody = Views.calloutBody(noticeBox);
      if (noticeBody != null) {
        noticeBody.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      }
    }
    if (!updateBusy && !updateChecking && updateRetryRelease != null) {
      // v0.1.10: a failed download keeps the previous verified APK and offers a one-tap retry.
      Views.caption(card, Lang.t("update_download_failed_retry"));
      LinearLayout retryRow = Views.actions(card);
      Views.primaryButton(
          retryRow, Lang.t("update_retry_btn"), () -> startUpdateDownload(updateRetryRelease));
    }

    String cur = "v" + UpdateCenter.currentVersion(this);
    long last = UpdateCenter.lastCheckedMs(this);
    String latest = UpdateCenter.latestVersion(this);
    String err = UpdateCenter.lastError(this);
    final boolean hasNewer = UpdateCenter.available(this) && !latest.isEmpty();
    final String pending = UpdateCenter.pendingApk(this);
    final String pendingSha = pending.isEmpty() ? "" : UpdateCenter.pendingSha(this);
    // v0.1.30 pref hygiene (NextStop v0.1.30 · PadCTS v1.3.6 · PadFont v1.3.5 cross-patch):
    // update_notes_open / update_sha_open belong to one newer version / one pending APK file.
    // The pure AppUpdater.toggleHygiene decides; legacy v0.1.21–v0.1.30 key names are dropped.
    UpdateCenter.hygieneUpdatePrefs(
        this,
        hasNewer,
        latest,
        hasNewer && AppUpdater.notesCollapsible(UpdateCenter.latestBody(this)),
        pending,
        !pendingSha.isEmpty());
    if (last <= 0L) {
      Views.body(card, Lang.t("update_never_checked"));
    } else {
      // v0.1.30 (PayCal v0.5.4 · PadFont v1.3.7 · PadCTS v1.3.8 cross-patch): when the last check
      // failed, never print "최신 버전입니다" from a latest version left over by an earlier
      // successful check — the failure and its classified reason come first.
      final boolean lastOk = UpdateCenter.lastCheckOk(this);
      if (hasNewer) {
        Views.body(card, Lang.f("update_available", "v" + latest, cur));
      } else if (lastOk && !latest.isEmpty()) {
        Views.body(card, Lang.f("update_up_to_date", cur));
      } else if (!lastOk || !err.isEmpty()) {
        Views.body(card, Lang.f("update_failed", cleanUpdateError(err)));
      } else if (!latest.isEmpty()) {
        Views.body(card, Lang.f("update_up_to_date", cur));
      }
      Views.caption(card, Lang.f("update_last_checked", formatCheckTime(last)));
    }
    // v0.1.30 (SmoothOS v0.4.5 · PayCal v0.4.9 cross-patch): the last three check results —
    // success/failure, time and a cleaned failure reason — so a flaky connection is visible.
    // v0.1.30 (NextStop v0.1.30 cross-patch): the reason is classified (오프라인 · 시간 초과 ·
    // HTTP 403 …) and a [기록 비우기] button clears the stored history after a count confirm.
    // v0.1.30: [상세 보기] expands each failure to its redacted raw reason and next step, the
    // card adds a failure-reason count summary, the last successful check time, a next-step
    // callout for the newest failure and [진단 복사]/[진단 공유] (ACTION_SEND, clipboard fallback).
    List<UpdateHistory.Record> checkHistory = UpdateCenter.checkHistory(this);
    // v0.1.31 cross-patch (PadCTS v1.3.13 · PayCal v0.5.8 · PadFont v1.3.10): an empty-history
    // render no longer wipes the remembered filter chip — the choice survives until the next
    // record arrives, and only the explicit [기록 비우기] resets it to 전체.
    // v0.1.39 (PadCTS v1.3.18 · PayCal v0.6.3 · SmoothOS v0.5.8 parity): record-area compression —
    // when BOTH the check history and the download history hold 3+ records the two blocks fold
    // into one summary line (확인 N건(성공률 P%) · 다운로드 N건(성공률 P%)) and a [기록 펼치기]
    // toggle; the open state lives in the "ui" prefs and is dropped once a side falls below 3.
    // [진단 복사]/[진단 공유]/[기록 요약] stay outside the compression gate.
    List<DownloadHistory.Record> downloadHistory = UpdateCenter.downloadHistory(this);
    final boolean recordsCompressible =
        UpdateHistory.recordsCompressible(checkHistory, downloadHistory);
    if (!recordsCompressible
        && Views.prefSnapshot(historyUiPrefs()).containsKey(KEY_UPDATE_RECORDS_OPEN)) {
      clearRecordsOpenPref();
    }
    final boolean recordsExpanded =
        recordsCompressible
            && AccordionPrefs.bool(
                Views.prefSnapshot(historyUiPrefs()), KEY_UPDATE_RECORDS_OPEN, false);
    final boolean recordsCompressed = recordsCompressible && !recordsExpanded;
    if (recordsCompressed) {
      String recordsSummary = UpdateHistory.recordsSummary(checkHistory, downloadHistory);
      if (!recordsSummary.isEmpty()) Views.caption(card, recordsSummary);
      LinearLayout recordsRow = Views.actions(card);
      Button recordsToggle =
          Views.button(
              recordsRow,
              UpdateHistory.recordsToggleLabel(false),
              () -> {
                setRecordsOpenPref(true);
                render();
              });
      recordsToggle.setContentDescription(
          UpdateHistory.recordsToggleA11y(checkHistory, downloadHistory, false));
    }
    if (!recordsCompressed && !checkHistory.isEmpty()) {
      // v0.1.39 (SmoothOS v0.6.1 parity): a failure-class filter narrows the caption
      // (확인 기록 · HTTP 403 1건 / 전체 10건); 전체 · 성공 · 실패 keep the plain total title.
      final String currentFilter = UpdateCenter.historyFilter(this);
      Views.caption(card, UpdateHistory.filteredTitle(currentFilter, checkHistory));
      // v0.1.30 (PadCTS v1.3.9 cross-patch): 전체/성공/실패 filter chips with counts — shown only
      // while there is history, kept in the update prefs across rotation / theme / language
      // changes and reset to 전체 when the history is cleared. They wrap onto a second line in a
      // 360 dp window through Views.chipFlow (48 dp touch, 8 dp gap).
      ViewGroup filterRow = Views.chipFlow(this);
      for (String f : UpdateHistory.FILTERS) {
        TextView chip =
            Views.filterChip(
                this,
                UpdateHistory.filterChipLabel(f, checkHistory),
                f.equals(currentFilter),
                () -> {
                  if (f.equals(UpdateCenter.historyFilter(this))) return;
                  UpdateCenter.setHistoryFilter(this, f);
                  // v0.1.42: the rebuilt chip keeps TalkBack focus and scrolls back on screen.
                  pendingChipFocusTag = "check-chip:" + f;
                  render();
                });
        chip.setTag("check-chip:" + f);
        filterRow.addView(chip);
      }
      LinearLayout.LayoutParams filterParams = new LinearLayout.LayoutParams(-1, -2);
      filterParams.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
      card.addView(filterRow, filterParams);
      // v0.1.39 (SmoothOS v0.6.1 · PadFont v1.3.19 parity): failure-class chips under the three
      // base chips — HTTP 403 · HTTP 5xx · 시간 초과 · 오프라인 · TLS · 그 밖의 실패, only classes
      // with at least one record (plus the selected one); an empty history draws none.
      List<String> checkClassChips =
          UpdateHistory.visibleClassFilters(checkHistory, currentFilter);
      if (!checkClassChips.isEmpty()) {
        // v0.1.41 (SmoothOS v0.6.3 parity): tapping the already-selected failure-class chip
        // clears it back to 전체 (toggleSelection); the three base chips keep their plain selection.
        // v0.1.42: the rebuilt chip (or 전체 after clearing) gets the focus back.
        ViewGroup checkClassRow = Views.chipFlow(this);
        for (String f : checkClassChips) {
          TextView chip =
              Views.filterChip(
                  this,
                  UpdateHistory.filterChipLabel(f, checkHistory),
                  f.equals(currentFilter),
                  () -> {
                    String now = UpdateCenter.historyFilter(this);
                    String next = UpdateHistory.toggleSelection(now, f);
                    if (next.equals(now)) return;
                    UpdateCenter.setHistoryFilter(this, next);
                    pendingChipFocusTag = "check-chip:" + next;
                    render();
                  });
          chip.setTag("check-chip:" + f);
          checkClassRow.addView(chip);
        }
        LinearLayout.LayoutParams checkClassParams = new LinearLayout.LayoutParams(-1, -2);
        checkClassParams.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
        card.addView(checkClassRow, checkClassParams);
      }
      List<UpdateHistory.Record> shownHistory =
          UpdateHistory.filter(checkHistory, currentFilter);
      if (shownHistory.isEmpty()) {
        Views.caption(card, UpdateHistory.emptyFilterText(currentFilter));
      }
      // v0.1.31 (PadGuard v0.3.5 · NextStop v0.1.39 · PadCTS v1.3.11 parity): collapsible history —
      // v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 parity): six or more shown rows
      // collapse to the newest five and expand on request. The open state lives in ui prefs
      // open.update_history (whitelisted in AccordionPrefs) and is kept across rotation / restart;
      // it is dropped as soon as the history can no longer collapse.
      if (!UpdateHistory.collapsible(checkHistory)) {
        clearHistoryOpenPref();
      }
      final boolean historyCollapsible = UpdateHistory.collapsible(shownHistory);
      final boolean histOpen =
          historyCollapsible
              && AccordionPrefs.bool(
                  Views.prefSnapshot(historyUiPrefs()), KEY_HISTORY_OPEN, false);
      // audit: a list shorter than the collapse threshold (e.g. a filter with 2 hits) is always
      // shown in full — passing the collapsed flag there would hide the second row with no toggle.
      List<UpdateHistory.Record> visibleHistory =
          UpdateHistory.visibleRecords(shownHistory, !historyCollapsible || histOpen);
      for (UpdateHistory.Record rec : visibleHistory) {
        if (rec == null) continue;
        final String recTime = formatCheckTime(rec.atMs);
        final String recLine = "\u2022 " + UpdateHistory.line(rec, recTime);
        if (!rec.ok) {
          // v0.1.31: tapping a failed row opens the token-masked failure-detail dialog
          // (48 dp touch target, focusable, TalkBack description via Views.tapCaption).
          final UpdateHistory.Record detailRec = rec;
          Views.tapCaption(
              card,
              recLine,
              UpdateHistory.detailA11y(rec, recTime),
              () -> showHistoryDetail(detailRec, recTime));
        } else {
          Views.caption(card, recLine);
        }
      }
      if (historyCollapsible) {
        LinearLayout histToggleRow = Views.actions(card);
        Button histToggle =
            Views.button(
                histToggleRow,
                UpdateHistory.toggleLabel(histOpen),
                () -> {
                  setHistoryOpenPref(!histOpen);
                  render();
                });
        histToggle.setContentDescription(UpdateHistory.toggleA11y(shownHistory, histOpen));
      }
      String summary = UpdateHistory.summaryLine(checkHistory);
      if (!summary.isEmpty()) Views.caption(card, summary);
      // v0.1.30: recent success rate line (최근 N건 중 성공 M건 (K%)).
      String recentRate = UpdateHistory.recentSuccessLine(checkHistory);
      if (!recentRate.isEmpty()) Views.caption(card, recentRate);
      // v0.1.40 (PayCal v0.6.7 패리티): 실패 분류 필터를 고른 상태면 그 분류의 다음 행동을,
      // 아니면 가장 최근 확인 실패의 다음 행동을 보여 준다(400자 상세 우선 분류).
      String newestNext = UpdateHistory.nextAction(checkHistory.get(0));
      String categoryNext = UpdateHistory.categoryNextAction(currentFilter);
      if (!categoryNext.isEmpty()) newestNext = categoryNext;
      if (!newestNext.isEmpty()) {
        Views.callout(card, Views.Tone.WARNING, Lang.t("update_next_title"), newestNext);
      }
      long lastSuccess = UpdateCenter.lastSuccessMs(this);
      Views.caption(
          card,
          lastSuccess > 0L
              ? Lang.f("update_last_success", formatCheckTime(lastSuccess))
              : Lang.t("update_last_success_none"));
      LinearLayout histRow = Views.actions(card);
      Button clearHistory =
          Views.button(histRow, Lang.t("update_history_clear_btn"), this::confirmClearCheckHistory);
      clearHistory.setContentDescription(Lang.f("update_history_clear_a11y", checkHistory.size()));
    }
    // v0.1.39 (PadCTS v1.3.19 · PayCal v0.6.3 parity): [기록 요약] opens one dialog with both
    // record blocks' success rate · average ms · outcome counts · newest failure class, with
    // [복사] · [공유] · [닫기]; shown whenever either history holds a record.
    if (!checkHistory.isEmpty() || !downloadHistory.isEmpty()) {
      LinearLayout summaryRow = Views.actions(card);
      Button summaryBtn =
          Views.button(summaryRow, Lang.t("update_summary_btn"), this::showUpdateSummaryDialog);
      summaryBtn.setContentDescription(Lang.t("update_summary_btn_a11y"));
    }
    if (last > 0L || !checkHistory.isEmpty()) {
      LinearLayout diagRow = Views.actions(card);
      final Button[] diagButtons = new Button[1];
      diagButtons[0] =
          Views.button(
              diagRow,
              Lang.t("update_diag_copy_btn"),
              () -> copyUpdateDiagnostics(diagButtons[0]));
      diagButtons[0].setContentDescription(Lang.t("update_diag_copy_a11y"));
      Button shareDiag =
          Views.button(diagRow, Lang.t("update_diag_share_btn"), this::shareUpdateDiagnostics);
      shareDiag.setContentDescription(Lang.t("update_diag_share_a11y"));
    }

    // v0.1.39 (PadCTS v1.3.14 · PadGuard v0.3.7 cross-patch): the last three download outcomes
    // (success · canceled · failed — time · elapsed ms · file · reason) with their own
    // [기록 비우기]; the pending APK and the check history stay untouched.
    if (!recordsCompressed && !downloadHistory.isEmpty()) {
      final boolean hasPendingApk = !pending.isEmpty();
      // v0.1.39 (PadCTS v1.3.17 · SmoothOS v0.5.2 parity): 전체/성공/실패 filter chips on the
      // download history; the statistics line is recalculated for the filtered records.
      final String currentDlFilter = UpdateCenter.downloadFilter(this);
      List<DownloadHistory.Record> dlShown = DownloadHistory.filter(downloadHistory, currentDlFilter);
      // v0.1.39 (PadCTS v1.3.20 · PadFont v1.3.17 parity): failure-class filter chips with count
      // badges (전체 · 성공 · HTTP 403 · 시간 초과 · 체크섬 불일치 · 체크섬 파일 손상 · 저장 공간 부족).
      // Only classes that have a record are drawn (the selected one stays even at 0); a remembered
      // class filter whose records rotated out already fell back to 전체 in UpdateCenter.downloadFilter.
      Views.caption(
          card,
          DownloadHistory.FILTER_ALL.equals(currentDlFilter)
              ? Lang.f("update_dl_history_title", downloadHistory.size())
              : DownloadHistory.filteredTitle(currentDlFilter, downloadHistory));
      ViewGroup dlFilterRow = Views.chipFlow(this);
      for (String f : DownloadHistory.visibleFilters(downloadHistory, currentDlFilter)) {
        TextView chip =
            Views.filterChip(
                this,
                DownloadHistory.filterChipLabel(f, downloadHistory),
                f.equals(currentDlFilter),
                () -> {
                  // v0.1.41 (SmoothOS v0.6.3 parity): tapping the selected download failure-class
                  // chip again clears it back to 전체 (전체 · 성공 keep their plain selection).
                  String now = UpdateCenter.downloadFilter(this);
                  String next = DownloadHistory.toggleSelection(now, f);
                  if (next.equals(now)) return;
                  UpdateCenter.setDownloadFilter(this, next);
                  // v0.1.42: the rebuilt chip (or 전체 after clearing) gets the focus back.
                  pendingChipFocusTag = "dl-chip:" + next;
                  render();
                });
        chip.setTag("dl-chip:" + f);
        dlFilterRow.addView(chip);
      }
      LinearLayout.LayoutParams dlFilterParams = new LinearLayout.LayoutParams(-1, -2);
      dlFilterParams.setMargins(0, Views.dp(this, UiSpec.GROUP_GAP), 0, 0);
      card.addView(dlFilterRow, dlFilterParams);
      // v0.1.39 (PadCTS v1.3.16 parity): one line of recent download statistics — success rate
      // and average elapsed ms over the records that pass the selected filter chip.
      String dlStats = DownloadHistory.statsLine(dlShown);
      if (!dlStats.isEmpty()) Views.caption(card, dlStats);
      // v0.1.39 (PadCTS v1.3.18 · SmoothOS v0.5.8 parity): per-outcome counts —
      // 성공 1 · 취소 1 · 실패 1 · 체크섬 파일 손상 ×1 (recalculated for the selected filter).
      String dlCounts = DownloadHistory.countsLine(dlShown);
      if (!dlCounts.isEmpty()) Views.caption(card, dlCounts);
      if (dlShown.isEmpty()) {
        String dlEmpty = DownloadHistory.emptyFilterText(currentDlFilter);
        if (!dlEmpty.isEmpty()) Views.caption(card, dlEmpty);
      }
      // v0.1.39 (PadCTS v1.3.17 parity): collapsible download records. v0.1.40 (PayCal v0.6.7 ·
      // PadCTS v1.3.22 · SmoothOS v0.6.2 parity): six or more shown records collapse to the newest
      // five and expand on request (open state kept in ui prefs open.download_history).
      if (!DownloadHistory.collapsible(downloadHistory)) {
        clearDlHistoryOpenPref();
      }
      final boolean dlCollapsible = DownloadHistory.collapsible(dlShown);
      final boolean dlOpen =
          dlCollapsible
              && AccordionPrefs.bool(
                  Views.prefSnapshot(historyUiPrefs()), KEY_DL_HISTORY_OPEN, false);
      List<DownloadHistory.Record> visibleDl =
          DownloadHistory.visibleRecords(dlShown, !dlCollapsible || dlOpen);
      for (DownloadHistory.Record dlRec : visibleDl) {
        if (dlRec == null) continue;
        final String dlTime = formatCheckTime(dlRec.atMs);
        String dlBody = DownloadHistory.line(dlRec, dlTime);
        if (dlBody.isEmpty()) continue;
        final String dlLine = "\u2022 " + dlBody;
        // v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 parity): a success row is tappable too while
        // its verified APK is waiting (success detail with the waiting file summary and
        // [파일 지우기]). Failed / canceled rows keep their detail dialog.
        if (DownloadHistory.detailOpenable(dlRec, hasPendingApk)) {
          final DownloadHistory.Record detailDl = dlRec;
          final String pendingNow = pending;
          Views.tapCaption(
              card,
              dlLine,
              DownloadHistory.rowA11y(dlRec, dlTime, hasPendingApk),
              () -> showDownloadHistoryDetail(detailDl, dlTime, pendingNow),
              () -> copyDownloadDetail(downloadDetailText(detailDl, dlTime, pendingNow)));
        } else {
          Views.caption(card, dlLine);
        }
      }
      if (dlCollapsible) {
        LinearLayout dlToggleRow = Views.actions(card);
        Button dlToggle =
            Views.button(
                dlToggleRow,
                DownloadHistory.toggleLabel(dlOpen),
                () -> {
                  setDlHistoryOpenPref(!dlOpen);
                  render();
                });
        dlToggle.setContentDescription(DownloadHistory.toggleA11y(dlShown, dlOpen));
      }
      LinearLayout dlRow = Views.actions(card);
      Button clearDlBtn =
          Views.button(dlRow, Lang.t("update_history_clear_btn"), this::confirmClearDownloadHistory);
      clearDlBtn.setContentDescription(
          Lang.f("update_dl_history_clear_a11y", downloadHistory.size()));
    }
    if (recordsCompressible && recordsExpanded) {
      // v0.1.39: the expanded record area folds back into the one-line summary.
      LinearLayout recordsRow = Views.actions(card);
      Button recordsCollapse =
          Views.button(
              recordsRow,
              UpdateHistory.recordsToggleLabel(true),
              () -> {
                setRecordsOpenPref(false);
                render();
              });
      recordsCollapse.setContentDescription(
          UpdateHistory.recordsToggleA11y(checkHistory, downloadHistory, true));
    }

    // v0.1.20 (PadCTS v1.3.0 parity): latest release-notes summary (AppUpdater.summarizeLine) and
    // the APK asset size in decimal KB/MB/GB — only while a newer release is actually known.
    // v0.1.21 (PadCTS v1.3.2 cross-patch): long release notes collapse to the one-line summary
    // and expand on request through AppUpdater.notesCollapsible / notesFull; the open state is
    // kept in the update prefs so a re-render or language switch keeps it. The installed
    // signing-key fingerprint is shown as a short 8…6 hex summary.
    if (hasNewer) {
      String body = UpdateCenter.latestBody(this);
      boolean collapsible = AppUpdater.notesCollapsible(body);
      if (!collapsible) UpdateCenter.clearNotesOpen(this);
      boolean expanded = collapsible && UpdateCenter.notesExpanded(this);
      String notes =
          expanded
              ? AppUpdater.notesFull(body)
              : AppUpdater.summarizeLine(body, UPDATE_NOTES_MAX_CHARS);
      if (!notes.isEmpty()) Views.body(card, Lang.f("update_notes_summary", notes));
      if (collapsible) {
        Views.button(
            Views.actions(card),
            Lang.t(expanded ? "update_notes_less" : "update_notes_more"),
            () -> {
              UpdateCenter.setNotesExpanded(this, !expanded);
              render();
            });
      }
      long apkSize = UpdateCenter.latestApkSize(this);
      if (apkSize > 0L) {
        Views.caption(card, Lang.f("update_apk_size", AppUpdater.formatBytes(apkSize)));
      }
      String signerFp = UpdateCenter.installedSignerFingerprint(this);
      if (!signerFp.isEmpty()) {
        Views.caption(card, Lang.f("update_signer_fingerprint", signerFp));
      }
    }

    if (!pending.isEmpty()) {
      Views.caption(card, Lang.f("update_ready_caption", pending));
      String sha = pendingSha;
      if (sha != null && !sha.isEmpty()) {
        // v0.1.22 (PayCal v0.4.8 / PadCTS v1.3.3 cross-patch): the full 64-hex SHA-256 is
        // collapsed by default — the caption shows the short 8…6 form and a
        // [SHA-256 전문 보기]/[SHA-256 접기] toggle reveals the whole digest (state kept in
        // UpdateCenter so a re-render or language switch keeps it). A non-digest value is shown
        // as is with no toggle.
        boolean shaOpen = UpdateCenter.shaExpanded(this);
        String shortSha = AppUpdater.shortFingerprint(sha);
        if (shortSha.isEmpty()) shortSha = sha;
        Views.caption(card, Lang.f("update_sha_ok_caption", shaOpen ? sha : shortSha));
        if (!shortSha.equals(sha)) {
          Views.button(
              Views.actions(card),
              Lang.t(shaOpen ? "update_sha_hide_btn" : "update_sha_show_btn"),
              () -> {
                UpdateCenter.setShaExpanded(this, !shaOpen);
                render();
              });
        }
      }
      // v0.1.39 (PadFont v1.3.18 parity): the metadata comes from the same ONE archive read that
      // fills the signer cache (PendingMetaCache · pendingSignerCache).
      AppUpdater.PendingMeta meta = UpdateCenter.pendingMeta(this, pending);
      String pendingCompat = "";
      if (meta != null) {
        String vName = meta.versionName.isEmpty() ? "?" : "v" + meta.versionName;
        String codeText = meta.versionCode > 0L ? String.valueOf(meta.versionCode) : "?";
        String minText = meta.minSdk > 0 ? String.valueOf(meta.minSdk) : "?";
        Views.caption(
            card,
            Lang.f(
                "update_pending_meta",
                vName,
                codeText,
                minText,
                AppUpdater.formatBytes(meta.sizeBytes)));
        // v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): the waiting APK's manifest metadata
        // warns beforehand when its minSdk is newer than this device or its versionCode equals the
        // installed app (installing changes nothing). Unknown values never raise a false alarm.
        pendingCompat =
            UpdateHistory.pendingCompatNotice(
                meta.minSdk,
                meta.versionCode,
                Build.VERSION.SDK_INT,
                UpdateCenter.currentVersionCode(this));
        if (!pendingCompat.isEmpty()) Views.caption(card, pendingCompat);
      }
      // v0.1.21: short signer fingerprint of the verified pending APK (when it can be read).
      String pendingFp = UpdateCenter.pendingSignerFingerprint(this, pending);
      if (!pendingFp.isEmpty()) {
        Views.caption(card, Lang.f("update_pending_signer_fingerprint", pendingFp));
      }
      // v0.1.39 (PayCal v0.6.2 · PadCTS v1.3.17 · PadFont v1.3.15 parity): waiting APK summary
      // (name · decimal size · SHA-256 first 12 hex) + [파일 지우기] to clear the waiting file.
      long pendingBytes = UpdateCenter.pendingSizeBytes(this, pending);
      String pendingSummary = DownloadHistory.pendingSummary(pending, pendingBytes, pendingSha);
      if (!pendingSummary.isEmpty()) Views.caption(card, pendingSummary);
      LinearLayout delRow = Views.actions(card);
      Button delBtn =
          Views.button(delRow, Lang.t("update_dl_delete_btn"), this::confirmDeletePendingApk);
      boolean delEnabled = !updateBusy && !updateChecking && !UpdateCenter.isDownloadInFlight();
      delBtn.setEnabled(delEnabled);
      delBtn.setAlpha(delEnabled ? 1f : 0.45f);
      delBtn.setContentDescription(Lang.f("update_dl_delete_a11y", pending));
      int signer = UpdateCenter.signerState(this, pending);
      // v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): one block decision for the card's
      // [설치] button — the install check (signer · downgrade · package), a minSdk newer than this
      // device, or a versionCode equal to the installed app. A blocked file keeps [설치] disabled
      // and tells the user to delete it with [파일 지우기].
      final String pendingBlock = installCompatibility(pending);
      final boolean pendingBlocked = InstallCheck.isBlocked(pendingBlock);
      if (signer == UpdateCenter.SIGNER_MISMATCH) {
        Views.callout(card, Views.Tone.WARNING, Lang.t("update_signer_title"), Lang.t("update_signer_body"));
        LinearLayout sr = Views.actions(card);
        Views.primaryButton(sr, Lang.t("update_signer_app_info_btn"), () -> openAppDetails());
        Views.button(sr, Lang.t("update_signer_install_anyway_btn"), () -> launchPendingInstallForce());
      } else if (pendingBlocked) {
        // v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): blocked — explain the reason, keep
        // [설치] disabled and point the user at the [파일 지우기] button.
        String blockWhy = pendingBlockReasonText(pendingBlock, pending);
        Views.callout(
            card,
            Views.Tone.WARNING,
            Lang.t("update_install_block_title"),
            blockWhy + "\n" + Lang.t("update_pending_delete_hint"));
        LinearLayout pr = Views.actions(card);
        Button blockedBtn =
            Views.primaryButton(pr, Lang.t("update_install_blocked_btn"), () -> {});
        blockedBtn.setEnabled(false);
        blockedBtn.setAlpha(0.45f);
      } else if (!UpdateCenter.canInstall(this)) {
        Views.callout(card, Views.Tone.WARNING, Lang.t("update_permission_title"), Lang.t("update_permission_caption"));
        LinearLayout pr = Views.actions(card);
        Views.primaryButton(pr, Lang.t("update_open_settings"), () -> openInstallPermission());
      } else {
        LinearLayout pr = Views.actions(card);
        Views.primaryButton(pr, Lang.t("update_install_btn"), () -> launchPendingInstall());
      }
    } else if (UpdateCenter.available(this) && !latest.isEmpty()) {
      LinearLayout ir = Views.actions(card);
      Button installBtn =
          Views.primaryButton(ir, Lang.f("update_install_card_btn", "v" + latest), () -> onUpdateInstallClick());
      boolean installEnabled = !updateBusy && !updateChecking;
      installBtn.setEnabled(installEnabled);
      installBtn.setAlpha(installEnabled ? 1f : 0.45f);
    }

    // v0.1.43 (NextStop v0.1.42 · PadFont v1.3.23 · PadGuard v0.3.16 · PadCTS v1.3.26 · SmoothOS
    // v0.6.5 패리티): 저장 공간 정리 안내 — 받아 둔 업데이트 파일과 cache/updates에 남은 오래된
    // .idsig/.part 잔존 용량을 십진 KB/MB로 보여 주고, 잔존이 있을 때만 [오래된 파일 정리]를
    // 보입니다(진행 중 확인·다운로드 중에는 비활성). 스캔·정리는 NOFOLLOW·디렉터리 안전.
    final long storagePendingBytes =
        pending.isEmpty() ? 0L : UpdateCenter.pendingSizeBytes(this, pending);
    final List<UpdateStorage.Leftover> storageLeftovers =
        UpdateCenter.staleUpdateLeftovers(this, pending);
    final int storageLeftoverCount = storageLeftovers.size();
    final long storageLeftoverBytes = UpdateStorage.totalBytes(storageLeftovers);
    final String storageLine =
        UpdateStorage.spaceLine(
            !pending.isEmpty(), storagePendingBytes, storageLeftoverCount, storageLeftoverBytes);
    if (!storageLine.isEmpty()) Views.caption(card, storageLine);
    if (storageLeftoverCount > 0) {
      Button cleanStorageBtn =
          Views.button(
              Views.actions(card),
              Lang.t("update_storage_clean_btn"),
              this::cleanStaleUpdateFiles);
      cleanStorageBtn.setContentDescription(
          UpdateStorage.cleanButtonA11y(storageLeftoverCount, storageLeftoverBytes));
      boolean storageBusy =
          updateBusy || updateChecking || UpdateCenter.isDownloadInFlight();
      cleanStorageBtn.setEnabled(!storageBusy);
      cleanStorageBtn.setAlpha(storageBusy ? 0.45f : 1f);
    }

    LinearLayout row = Views.actions(card);
    Button checkBtn =
        Views.primaryButton(
            row,
            (updateChecking || updateBusy) ? Lang.t("update_checking") : Lang.t("update_check_btn"),
            () -> onUpdateCheckClick());
    boolean enabled = !updateBusy && !updateChecking;
    checkBtn.setEnabled(enabled);
    checkBtn.setAlpha(enabled ? 1f : 0.45f);
    // v0.1.21 (PadCTS v1.3.1 cross-patch): the verified release page — the checked release's
    // html_url when it passes isAllowedReleasePageUrl, else the fixed latest-releases page.
    final String releasePage = AppUpdater.releasePageUrl(UpdateCenter.latestUrl(this));
    if (AppUpdater.isAllowedReleasePageUrl(releasePage)) {
      LinearLayout rr = Views.actions(card);
      Views.button(rr, Lang.t("update_release_page_btn"), () -> openReleasePage(releasePage));
      // v0.1.22 (PayCal v0.4.8 cross-patch): copy or share the verified release page address;
      // both re-check isAllowedReleasePageUrl right before using it.
      // v0.1.23 (PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): [주소 복사] · [공유] sit in their own
      // actions row below. Three buttons in one 600 dp tablet row (~420 dp cap) left ~130 dp of
      // text per button and cut the long Russian / Thai label at 1.15× font; two-up on the second
      // row keeps ~216 dp each. The verified address is also shown as a caption.
      LinearLayout rl = Views.actions(card);
      Views.button(rl, Lang.t("update_copy_url_btn"), () -> copyReleasePage(releasePage));
      Views.button(rl, Lang.t("update_share_btn"), () -> shareReleasePage(releasePage));
      Views.caption(card, Lang.f("update_release_url", releasePage));
    }
    Views.caption(card, Lang.t("update_auto_caption"));
    Views.caption(card, Lang.t("update_perm_caption"));
  }

  /**
   * v0.1.21 (PadCTS v1.2.9 / PayCal v0.4.7 cross-patch): opens the update card's release page in
   * the external browser. Only this repository's https release page ({@link
   * AppUpdater#isAllowedReleasePageUrl}, which also requires isAllowedCheckUrl) is opened; if no
   * browser handles it, the address is copied to the clipboard with the guide-link toast.
   */
  private void openReleasePage(final String url) {
    if (url == null || !AppUpdater.isAllowedReleasePageUrl(url)) return;
    try {
      Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      startActivity(i);
    } catch (RuntimeException e) {
      copyToClipboard(url);
      toast(Lang.t("guide_link_unavailable_toast"));
    }
  }

  /**
   * v0.1.22 (PayCal v0.4.8 cross-patch): copies the update card's verified release page address.
   * The URL is re-validated ({@link AppUpdater#isAllowedReleasePageUrl}) right before the copy,
   * so nothing outside this repository's https release pages can reach the clipboard.
   */
  private void copyReleasePage(final String url) {
    if (url == null || !AppUpdater.isAllowedReleasePageUrl(url)) return;
    boolean copied = copyToClipboard(url);
    copyText(copied, Lang.t("update_url_copied_toast"));
  }

  /**
   * v0.1.22: shares the verified release page address through the system share sheet. When no
   * share target is available, the address is copied to the clipboard instead.
   */
  private void shareReleasePage(final String url) {
    if (url == null || !AppUpdater.isAllowedReleasePageUrl(url)) return;
    try {
      Intent send = new Intent(Intent.ACTION_SEND);
      send.setType("text/plain");
      send.putExtra(Intent.EXTRA_SUBJECT, Lang.t("update_share_subject"));
      send.putExtra(Intent.EXTRA_TEXT, url);
      startActivity(Intent.createChooser(send, Lang.t("update_share_btn")));
    } catch (RuntimeException e) {
      boolean copied = copyToClipboard(url);
      copyText(copied, Lang.t("update_url_copied_toast"));
    }
  }

  /**
   * v0.1.30: the [진단 복사]/[진단 공유] report body — app version, last check, last successful
   * check and the up to three history lines (redacted raw reasons + next steps). No token or PC
   * address is passed to the builder.
   */
  private String updateDiagnosticText() {
    return UpdateHistory.diagnosticText(
        UpdateCenter.currentVersion(this),
        UpdateCenter.lastCheckedMs(this),
        UpdateCenter.lastCheckOk(this),
        UpdateCenter.lastSuccessMs(this),
        UpdateCenter.checkHistory(this),
        UpdateHistory.cancelElapsedText(UpdateCenter.lastCancelMs(this)),
        UpdateCenter.downloadHistory(this));
  }

  /** v0.1.30: [진단 복사] — copies the update-check diagnostics; a failed copy shows the failure toast. */
  private void copyUpdateDiagnostics(Button b) {
    copyFromButton(b, updateDiagnosticText(), Lang.t("update_diag_copied_toast"));
  }

  /**
   * v0.1.30 (PayCal v0.5.2 cross-patch): [진단 공유] — shares the same text through the system
   * share sheet (ACTION_SEND, text/plain, no new permission). When the share sheet cannot be
   * opened, the text is copied to the clipboard instead and the toast says which happened
   * ({@link UpdateHistory#shareFallbackMessage(boolean)}).
   * v0.1.30: the share subject is "PadRemote v<version> 진단" and the body starts with the
   * version · filtered state · summary header ({@link UpdateHistory#diagShareBody}).
   */
  private void shareUpdateDiagnostics() {
    final String report = updateDiagnosticText();
    if (report == null || report.isEmpty()) return;
    // v0.1.30 (PadCTS v1.3.12 · PayCal v0.5.7 cross-patch): the share carries a subject
    // (EXTRA_SUBJECT: "PadRemote v0.1.30 진단") and a body header (version · 필터 선택: … ·
    // summary) above the same report; the [진단 복사] clipboard copy stays the plain report.
    String ver = UpdateCenter.currentVersion(this);
    String version = ver == null || ver.isEmpty() ? "?" : ver;
    List<UpdateHistory.Record> hist = UpdateCenter.checkHistory(this);
    // v0.1.39 (PadCTS v1.3.21 · NextStop v0.1.39 audit parity): the share header reports the
    // filter actually shown (a class whose records rotated out already reads 전체 on the card).
    String currentFilter =
        UpdateHistory.effectiveFilter(UpdateCenter.historyFilter(this), hist);
    // v0.1.39 (PadCTS v1.3.17 · SmoothOS v0.5.2 parity): the share header also carries the recent
    // download summary line (최근 받기 요약: …) for the selected download filter chip.
    String body =
        UpdateHistory.diagShareBody(
            version,
            report,
            currentFilter,
            hist,
            UpdateCenter.downloadFilter(this),
            UpdateCenter.downloadHistory(this));
    if (body.isEmpty()) return;
    String subject = UpdateHistory.diagShareSubject(version);
    try {
      Intent send = new Intent(Intent.ACTION_SEND);
      send.setType("text/plain");
      send.putExtra(Intent.EXTRA_SUBJECT, subject);
      send.putExtra(Intent.EXTRA_TEXT, body);
      startActivity(Intent.createChooser(send, Lang.t("update_diag_share_chooser")));
    } catch (RuntimeException e) {
      boolean copied = copyToClipboard(body);
      toast(UpdateHistory.shareFallbackMessage(copied));
    }
  }

  /**
   * v0.1.31 (PadGuard v0.3.5 · NextStop v0.1.39 parity): the failure-detail dialog for one failed
   * check-history row — time, elapsed ms, result, the token-masked full failure reason (up to
   * 400 chars), its class and the classified next step, with [복사] copying the same body to the
   * clipboard and [닫기] closing. Uses the shared glass dialog (no new dialog builder); successful
   * rows never open it.
   */
  private void showHistoryDetail(final UpdateHistory.Record rec, final String timeText) {
    if (!alive() || rec == null || rec.ok) return;
    final String message = UpdateHistory.detailMessage(rec, timeText);
    showGlassDialog(
        UpdateHistory.detailTitle(rec),
        message,
        UpdateHistory.detailCopyLabel(),
        UpdateHistory.detailCloseLabel(),
        () -> {
          boolean copied = copyToClipboard(message);
          toast(copied ? UpdateHistory.detailCopiedToast() : Lang.t("conn_copy_failed"));
        },
        null,
        false,
        null,
        null,
        null,
        null,
        true);
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 · PadFont v1.3.13 parity): the detail dialog of a tapped failed or
   * canceled download-history row — time · elapsed ms, result, the token-masked 200-char reason,
   * classification, one short expected/actual SHA prefix line for a checksum failure and the next
   * step. A retryable failure/cancel offers [복사] · [닫기] · [다시 다운로드] stacked in a column
   * (so the labels never wrap at 360 dp / 1.15×); other rows offer [복사] · [닫기].
   */
  private void showDownloadHistoryDetail(
      final DownloadHistory.Record rec, final String timeText, final String pendingName) {
    final String pending = pendingName == null ? "" : pendingName;
    if (!alive() || rec == null || !DownloadHistory.detailOpenable(rec, !pending.isEmpty())) {
      return;
    }
    final String message = downloadDetailText(rec, timeText, pending);
    if (message.isEmpty()) return;
    final Runnable copyDetail = () -> copyDownloadDetail(message);
    final String title = DownloadHistory.detailTitle(rec);
    final String deleteLabel = pending.isEmpty() ? null : Lang.t("update_dl_delete_btn");
    final Runnable deleteAction = pending.isEmpty() ? null : this::confirmDeletePendingApk;
    if (DownloadHistory.isFailure(rec) || DownloadHistory.isCanceled(rec)) {
      // v0.1.39 (PadCTS v1.3.20 · PadFont v1.3.17 parity): [다시 다운로드] belongs to the newest
      // failed record only (older failures stay read-only) and only while a newer release is
      // known; a canceled row keeps its retry. A waiting update file adds [파일 지우기], so the
      // retryable + waiting-file dialog stacks four actions in one column and its body is
      // selectable for manual copy.
      final boolean canRetry =
          DownloadHistory.retryable(rec)
              && UpdateCenter.available(this)
              && (DownloadHistory.isCanceled(rec)
                  || DownloadHistory.isNewestFailure(rec, UpdateCenter.downloadHistory(this)));
      if (canRetry) {
        showGlassDialog(
            title,
            message,
            Lang.t("update_dl_retry_btn"),
            Lang.t("update_detail_close"),
            this::startRedownload,
            null,
            true,
            Lang.t("update_detail_copy_btn"),
            copyDetail,
            deleteLabel,
            deleteAction,
            true);
      } else if (deleteLabel != null) {
        showGlassDialog(
            title,
            message,
            Lang.t("update_detail_copy_btn"),
            Lang.t("update_detail_close"),
            copyDetail,
            null,
            false,
            deleteLabel,
            deleteAction,
            null,
            null,
            true);
      } else {
        showGlassDialog(
            title,
            message,
            Lang.t("update_detail_copy_btn"),
            Lang.t("update_detail_close"),
            copyDetail,
            null,
            false,
            null,
            null,
            null,
            null,
            true);
      }
      return;
    }
    // v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 parity): success + waiting APK — [복사] · [닫기]
    // · [파일 지우기] stacked in one column. v0.1.39: [파일 지우기] asks for confirmation first.
    if (!pending.isEmpty()) {
      showGlassDialog(
          title,
          message,
          Lang.t("update_dl_delete_btn"),
          Lang.t("update_detail_close"),
          this::confirmDeletePendingApk,
          null,
          true,
          Lang.t("update_detail_copy_btn"),
          copyDetail,
          null,
          null,
          true);
    }
  }

  /**
   * v0.1.39 (PayCal v0.6.3 · PadCTS v1.3.19 parity): the detail body with the waiting APK summary
   * block (name · decimal size · SHA prefix) and the waiting APK signing-key line (fingerprint ·
   * matches/mismatch/unknown) right under it.
   */
  private String downloadDetailText(
      final DownloadHistory.Record rec, final String timeText, final String pendingName) {
    String pending = pendingName == null ? "" : pendingName;
    long size = pending.isEmpty() ? 0L : UpdateCenter.pendingSizeBytes(this, pending);
    String sha =
        !pending.isEmpty() && pending.equals(UpdateCenter.pendingApk(this))
            ? UpdateCenter.pendingSha(this)
            : "";
    String fp = pending.isEmpty() ? "" : UpdateCenter.pendingSignerFingerprint(this, pending);
    int signerState =
        pending.isEmpty() ? UpdateCenter.SIGNER_UNKNOWN : UpdateCenter.signerState(this, pending);
    // v0.1.41 (SmoothOS v0.6.3 · PadCTS v1.3.23 parity): the success detail also shows the waiting
    // APK's archive metadata line (versionCode · minSdk) right under the signing-key line.
    AppUpdater.PendingMeta meta = pending.isEmpty() ? null : UpdateCenter.pendingMeta(this, pending);
    long pendingCode = meta == null ? 0L : meta.versionCode;
    int pendingMinSdk = meta == null ? 0 : meta.minSdk;
    String detail = DownloadHistory.detailMessage(rec, timeText, pending, size, sha, fp, signerState);
    return DownloadHistory.withPendingMetaLine(detail, pending, size, sha, pendingCode, pendingMinSdk);
  }

  /**
   * v0.1.39 (PadCTS v1.3.18 · PadFont v1.3.16 · SmoothOS v0.5.8 parity): [파일 지우기] asks first
   * — the confirmation repeats the waiting file's name, decimal size and SHA-256 prefix
   * ({@link DownloadHistory#deleteConfirmBody}) plus the warning that deleting removes the
   * install action, so a wrong tap can never delete the verified update file. A running download
   * or check is refused before any dialog.
   */
  private void confirmDeletePendingApk() {
    if (!alive()) return;
    if (updateBusy || updateChecking || UpdateCenter.isDownloadInFlight()) {
      toast(Lang.t("update_dl_delete_busy_toast"));
      return;
    }
    String pending = UpdateCenter.pendingApk(this);
    if (pending.isEmpty()) {
      deletePendingApkNow();
      return;
    }
    String body =
        DownloadHistory.deleteConfirmBody(
            pending, UpdateCenter.pendingSizeBytes(this, pending), UpdateCenter.pendingSha(this));
    showGlassDialog(
        Lang.t("update_dl_delete_title"),
        body,
        Lang.t("update_dl_delete_confirm"),
        Lang.t("power_cancel"),
        this::deletePendingApkNow,
        null,
        true);
  }

  /**
   * v0.1.39 (PayCal v0.6.2 · PadCTS v1.3.17 · PadFont v1.3.15 parity): [파일 지우기] after the
   * v0.1.39 confirmation — refuses while a download / check runs, then deletes the verified file
   * (a symbolic link as the link only) and clears the pending prefs, with an honest toast and a
   * re-render.
   */
  private void deletePendingApkNow() {
    if (!alive()) return;
    if (updateBusy || updateChecking || UpdateCenter.isDownloadInFlight()) {
      toast(Lang.t("update_dl_delete_busy_toast"));
      return;
    }    boolean deleted = UpdateCenter.deletePendingApk(this);
    updateNotice = null;
    updateNoticeInfo = false;
    updateNoticeError = false;
    toast(Lang.t(deleted ? "update_dl_deleted_toast" : "update_dl_delete_failed_toast"));
    render();
  }

  /**
   * v0.1.43 (NextStop v0.1.42 · PadFont v1.3.23 · PadGuard v0.3.16 · PadCTS v1.3.26 · SmoothOS
   * v0.6.5 패리티): [오래된 파일 정리] — cache/updates의 오래된 .idsig/.part 잔존을 NOFOLLOW·
   * 디렉터리 안전하게 원탭 정리하고, 실제 제거 건수와 십진 해방 용량을 그대로 토스트로 알립니다.
   * 확인·다운로드 중에는 거절합니다.
   */
  private void cleanStaleUpdateFiles() {
    if (!alive()) return;
    if (updateChecking || updateBusy || UpdateCenter.isDownloadInFlight()) {
      Toast.makeText(this, Lang.t("update_storage_toast_failed"), Toast.LENGTH_SHORT).show();
      return;
    }
    String pendingNow = UpdateCenter.pendingApk(this);
    UpdateStorage.CleanResult res = UpdateCenter.cleanStaleUpdateFiles(this, pendingNow);
    if (res == null) {
      Toast.makeText(this, Lang.t("update_storage_toast_failed"), Toast.LENGTH_SHORT).show();
      return;
    }
    Toast.makeText(
            this,
            UpdateStorage.cleanToast(res.removedCount, res.freedBytes, res.failedCount),
            Toast.LENGTH_LONG)
        .show();
    render();
  }

  /**
   * v0.1.39 (PadCTS v1.3.16 · SmoothOS v0.5.4 parity): copies the masked failure-detail body of a
   * failed or canceled download — from the detail dialog's [복사] or a long press on the row.
   * Empty text says there is nothing to copy instead of reporting a fake success; a missing or
   * refusing clipboard says the copy failed.
   */
  private void copyDownloadDetail(String text) {
    if (text == null || text.trim().isEmpty()) {
      toast(Lang.t("update_dl_copy_empty"));
      return;
    }
    boolean copied = copyToClipboard(text);
    toast(copied ? Lang.t("update_dl_detail_copied_toast") : Lang.t("conn_copy_failed"));
  }

  /** v0.1.31: shared "ui" prefs that hold the check-history collapse state (open.update_history). */
  private android.content.SharedPreferences historyUiPrefs() {
    return getSharedPreferences("ui", MODE_PRIVATE);
  }

  /** v0.1.39: stores the record-area compression toggle (ui prefs update_records_open) safely. */
  private void setRecordsOpenPref(boolean open) {
    try {
      historyUiPrefs().edit().putBoolean(KEY_UPDATE_RECORDS_OPEN, open).apply();
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.39: forgets the record-area compression toggle once a side falls below 3 records. */
  private void clearRecordsOpenPref() {
    try {
      if (Views.prefSnapshot(historyUiPrefs()).containsKey(KEY_UPDATE_RECORDS_OPEN)) {
        historyUiPrefs().edit().remove(KEY_UPDATE_RECORDS_OPEN).apply();
      }
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.40 (PayCal v0.6.7 패리티): [기록 요약] 분류 바로가기 버튼 상한 — 버튼이 쌓여 다이얼로그 높이 예산을 넘지 않게 최대 2개. */
  private static final int SUMMARY_MAX_FILTER_SHORTCUTS = 2;

  /**
   * v0.1.39 (PadCTS v1.3.19 · PayCal v0.6.3 parity): [기록 요약] — the check history and the
   * download history in one dialog: recent success rate · average ms · outcome counts · newest
   * failure class for both, with [복사] · [공유] · [닫기] in one stacked column (body
   * selectable, same as download detail).
   * v0.1.40 (PayCal v0.6.7 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 본문에 선택된 확인·다운로드
   * 필터 상태 줄(4인자 summaryDialogBody)을 더하고, 1건 이상 있는 실패 분류는
   * [확인 · HTTP 5xx 1] 같은 바로가기 버튼(최대 2개, 버튼 합계 6개 이하)으로 카드 필터를 켜고
   * 기록 영역을 펼쳐 보여 준다.
   */
  private void showUpdateSummaryDialog() {
    if (!alive()) return;
    // v0.1.39 (PadCTS v1.3.20 · PayCal v0.6.4 parity): the same column also offers
    // [확인 기록 지우기] / [다운로드 기록 지우기] shortcuts for the sides that hold records (each
    // opens its own count confirmation); the body carries each side's success-rate trend line.
    final List<UpdateHistory.Record> checks = UpdateCenter.checkHistory(this);
    final List<DownloadHistory.Record> downloads = UpdateCenter.downloadHistory(this);
    final String checkFilterNow = UpdateCenter.historyFilter(this);
    final String dlFilterNow = UpdateCenter.downloadFilter(this);
    final String body =
        UpdateHistory.summaryDialogBody(checks, downloads, checkFilterNow, dlFilterNow);
    String cur = UpdateCenter.currentVersion(this);
    final String version = cur == null || cur.isEmpty() ? "?" : cur;
    final String subject = Lang.f("update_summary_share_subject", version);
    List<String> extraLabels = new ArrayList<>();
    List<Runnable> extraActions = new ArrayList<>();
    // v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): per-button TalkBack text — the filter
    // shortcut buttons say they apply a filter and keep their count badge ("필터 적용: 확인 · TLS 1").
    List<String> extraDescs = new ArrayList<>();
    extraLabels.add(Lang.t("update_detail_copy_btn"));
    extraActions.add(
        () -> {
          boolean copied = copyToClipboard(body);
          toast(Lang.t(copied ? "update_summary_copied_toast" : "conn_copy_failed"));
        });
    extraDescs.add(null);
    if (!checks.isEmpty()) {
      extraLabels.add(Lang.t("update_summary_clear_checks"));
      extraActions.add(this::confirmClearCheckHistory);
      extraDescs.add(null);
    }
    if (!downloads.isEmpty()) {
      extraLabels.add(Lang.t("update_summary_clear_downloads"));
      extraActions.add(this::confirmClearDownloadHistory);
      extraDescs.add(null);
    }
    // v0.1.40 (PayCal v0.6.7 패리티): 분류 건수에서 카드 필터로 바로 넘어가는 바로가기 — 1건
    // 이상인 실패 분류만. 버튼 합계 6개(복사·지우기·바로가기·공유·닫기)를 넘기지 않게 제한해 짧은
    // 가로 화면에서도 다이얼로그 높이 예산 안에 둔다.
    // v0.1.42 (PadGuard v0.3.15 패리티): 남는 칸이 1개면 더 최근 실패 쪽(같은 시각이면 확인), 2개
    // 이상이면 확인 → 다운로드 → 확인 … 순서로 번갈아 배분해 다운로드 바로가기도 항상 닿는다.
    // 누르면 그 필터를 켜고 기록 영역과 그 쪽 접힘을 함께 펼친 뒤 그 분류 칩으로 포커스를 옮긴다.
    final int maxShortcuts =
        Math.min(SUMMARY_MAX_FILTER_SHORTCUTS, Math.max(0, 6 - (extraLabels.size() + 2)));
    for (UpdateHistory.SummaryShortcut sc :
        UpdateHistory.summaryFilterShortcuts(
            checks, downloads, checkFilterNow, dlFilterNow, maxShortcuts)) {
      final boolean isDl = sc.downloads;
      final String key = sc.filter;
      String shortcutLabel =
          isDl
              ? DownloadHistory.filterShortcutLabel(key, downloads)
              : UpdateHistory.filterShortcutLabel(key, checks);
      extraLabels.add(shortcutLabel);
      extraDescs.add(Lang.f("update_summary_shortcut_a11y", shortcutLabel));
      extraActions.add(
          () -> {
            if (isDl) {
              UpdateCenter.setDownloadFilter(this, key);
              setDlHistoryOpenPref(true);
              pendingChipFocusTag = "dl-chip:" + key;
            } else {
              UpdateCenter.setHistoryFilter(this, key);
              setHistoryOpenPref(true);
              pendingChipFocusTag = "check-chip:" + key;
            }
            setRecordsOpenPref(true);
            render();
          });
    }
    extraLabels.add(Lang.t("update_share_btn"));
    extraActions.add(() -> shareSummaryText(subject, body));
    extraDescs.add(null);
    showGlassDialog(
        Lang.t("update_summary_title"),
        body,
        Lang.t("update_detail_close"),
        null,
        null,
        null,
        true,
        extraLabels.toArray(new String[0]),
        extraActions.toArray(new Runnable[0]),
        extraDescs.toArray(new String[0]),
        true);
  }

  /**
   * v0.1.39: [공유] of the records summary — ACTION_SEND text/plain (no new permission); when no
   * share sheet opens, the same body is copied to the clipboard with an honest toast.
   */
  private void shareSummaryText(String subject, String body) {
    if (body == null || body.isEmpty()) return;
    try {
      Intent send = new Intent(Intent.ACTION_SEND);
      send.setType("text/plain");
      send.putExtra(Intent.EXTRA_SUBJECT, subject);
      send.putExtra(Intent.EXTRA_TEXT, body);
      startActivity(Intent.createChooser(send, Lang.t("update_summary_share_chooser")));
    } catch (RuntimeException e) {
      boolean copied = copyToClipboard(body);
      toast(UpdateHistory.shareFallbackMessage(copied));
    }
  }

  /** v0.1.31: stores the check-history collapse state (open.update_history) inside a guard. */
  private void setHistoryOpenPref(boolean open) {
    try {
      if (AccordionPrefs.isKnownPref(KEY_HISTORY_OPEN)) {
        historyUiPrefs().edit().putBoolean(KEY_HISTORY_OPEN, open).apply();
      }
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.31: forgets the check-history collapse state (no longer collapsible / cleared). */
  private void clearHistoryOpenPref() {
    try {
      if (Views.prefSnapshot(historyUiPrefs()).containsKey(KEY_HISTORY_OPEN)) {
        historyUiPrefs().edit().remove(KEY_HISTORY_OPEN).apply();
      }
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.39: stores the download-history collapse state (open.download_history) inside a guard. */
  private void setDlHistoryOpenPref(boolean open) {
    try {
      if (AccordionPrefs.isKnownPref(KEY_DL_HISTORY_OPEN)) {
        historyUiPrefs().edit().putBoolean(KEY_DL_HISTORY_OPEN, open).apply();
      }
    } catch (RuntimeException ignored) {
    }
  }

  /** v0.1.39: forgets the download-history collapse state (no longer collapsible / cleared). */
  private void clearDlHistoryOpenPref() {
    try {
      if (Views.prefSnapshot(historyUiPrefs()).containsKey(KEY_DL_HISTORY_OPEN)) {
        historyUiPrefs().edit().remove(KEY_DL_HISTORY_OPEN).apply();
      }
    } catch (RuntimeException ignored) {
    }
  }

  /**
   * v0.1.30: [기록 비우기] — clears only the stored check history after a dialog that names the
   * count (the shared glass dialog, no new dialog builder). The last result and a pending APK
   * stay. v0.1.31: the collapse state (ui prefs open.update_history) is dropped too, so the next
   * history starts collapsed.
   */
  private void confirmClearCheckHistory() {
    final int count = UpdateCenter.checkHistory(this).size();
    if (count <= 0) return;
    showGlassDialog(
        Lang.t("update_history_clear_title"),
        Lang.f("update_history_clear_body", count),
        Lang.t("update_history_clear_ok"),
        Lang.t("power_cancel"),
        () -> {
          // v0.1.39 (PayCal v0.6.6 · SmoothOS v0.6.1 parity): the clear returns the removed count,
          // resets the filter to 전체 and keeps the raw list for one [되돌리기].
          int cleared = UpdateCenter.clearCheckHistory(this);
          clearHistoryOpenPref();
          toast(Lang.t("update_history_cleared_toast"));
          render();
          showClearUndoDialog(false, cleared);
        },
        null,
        false);
  }

  /**
   * v0.1.39 (PayCal v0.6.6 · SmoothOS v0.6.1 parity): the one-time [되돌리기] dialog right after
   * [기록 비우기] — [되돌리기] restores the cleared records exactly once (never over a new record);
   * [닫기] leaves them cleared.
   */
  private void showClearUndoDialog(final boolean downloads, final int count) {
    if (!alive()) return;
    final String body =
        downloads ? UpdateHistory.clearDownloadUndoBody(count) : UpdateHistory.clearUndoBody(count);
    if (body.isEmpty()) return;
    // v0.1.41 (PadGuard v0.3.14 pattern): any dismissal (button, back, outside tap, replacement)
    // clears the remembered kind through the dismiss hook; a recreate re-shows this dialog.
    dialogDismissHook = () -> undoDialogKind = "";
    showGlassDialog(
        UpdateHistory.clearUndoTitle(),
        body,
        UpdateHistory.undoButtonLabel(),
        Lang.t("update_detail_close"),
        () -> {
          if (downloads) {
            boolean restored = UpdateCenter.undoClearDownloadHistory(this);
            int n = restored ? UpdateCenter.downloadHistory(this).size() : 0;
            toast(UpdateHistory.undoDownloadDoneToast(n));
          } else {
            boolean restored = UpdateCenter.undoClearCheckHistory(this);
            int n = restored ? UpdateCenter.checkHistory(this).size() : 0;
            toast(UpdateHistory.undoDoneToast(n));
          }
          if (alive()) render();
        },
        null,
        false);
    undoDialogKind = downloads ? "download" : "check";
  }

  /**
   * v0.1.41 (PadGuard v0.3.14 pattern): re-shows the [되돌리기] confirmation after the activity was
   * recreated (theme / language recreate(), system recreation). Only shown when the one-time stash
   * is still valid — the recreated state remembered the dialog and no new record has filled the
   * history in between (checked under the same lock as undo).
   */
  private void restoreUndoDialogAfterRecreate() {
    String kind = undoDialogKind;
    undoDialogKind = "";
    if ("check".equals(kind)) {
      if (!UpdateCenter.canUndoCheckHistory(this)) return;
      showClearUndoDialog(false, UpdateCenter.clearedCheckHistoryCount());
    } else if ("download".equals(kind)) {
      if (!UpdateCenter.canUndoDownloadHistory(this)) return;
      showClearUndoDialog(true, UpdateCenter.clearedDownloadHistoryCount());
    }
  }

  private void confirmClearDownloadHistory() {
    final int count = UpdateCenter.downloadHistory(this).size();
    if (count <= 0) return;
    showGlassDialog(
        Lang.t("update_dl_history_clear_title"),
        Lang.f("update_dl_history_clear_body", count),
        Lang.t("update_history_clear_ok"),
        Lang.t("power_cancel"),
        () -> {
          int cleared = UpdateCenter.clearDownloadHistory(this);
          clearDlHistoryOpenPref();
          toast(Lang.t("update_dl_history_cleared_toast"));
          render();
          showClearUndoDialog(true, cleared);
        },
        null,
        false);
  }

  private String formatCheckTime(long ms) {
    try {
      return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(ms));
    } catch (RuntimeException e) {
      return String.valueOf(ms);
    }
  }

  /**
   * v0.1.30 (PadFont v1.3.7 cross-patch): classified, never-empty failure text for the card status
   * line and the update_failed notices — the failure class label (오프라인 · 시간 초과 · HTTP 403 …)
   * or the cleaned reason, and "알 수 없는 오류" (update_error_unknown) when even that is empty.
   */
  private String cleanUpdateError(final String rawError) {
    String reason = UpdateHistory.reasonLabel(rawError);
    return reason.isEmpty() ? Lang.t("update_error_unknown") : reason;
  }

  /**
   * v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): focuses one filter chip in the freshly
   * rebuilt card and asks its scrolling ancestors to bring it on screen, so TalkBack follows the
   * chip the user tapped (or overall 전체 after a class chip was cleared).
   */
  private static void focusChipView(View chip) {
    chip.setFocusableInTouchMode(true);
    chip.requestFocus();
    android.graphics.Rect r = new android.graphics.Rect();
    chip.getDrawingRect(r);
    chip.requestRectangleOnScreen(r, false);
  }

  /**
   * v0.1.30 (PadFont v1.3.7 · PadCTS v1.3.9 cross-patch): removes accordion state left over from
   * removed sections (or a damaged non-Boolean value under a real key) — only open.* / help.* keys
   * outside the AccordionPrefs.KEYS whitelist; lang, theme, update and other prefs are untouched.
   */
  private void cleanOrphanAccordionPrefs() {
    try {
      android.content.SharedPreferences p = getSharedPreferences("ui", MODE_PRIVATE);
      java.util.List<String> stale = AccordionPrefs.staleKeys(Views.prefSnapshot(p));
      if (stale.isEmpty()) return;
      android.content.SharedPreferences.Editor ed = p.edit();
      for (String k : stale) ed.remove(k);
      ed.apply();
    } catch (RuntimeException ignored) {
    }
  }

  /**
   * v0.1.30 audit: a successful check clears a previous failure callout (a quiet automatic retry
   * used to leave "업데이트를 확인하지 못했어요" on the update card) and forgets a retry target
   * whose version is no longer the latest.
   */
  private void clearUpdateFailureAfterCheck(final AppUpdater.ReleaseInfo release, final boolean newer) {
    updateNotice = null;
    updateNoticeError = false;
    updateNoticeInfo = false;
    if (updateRetryRelease != null
        && (!newer || release == null || !updateRetryVersion.equals(release.version))) {
      updateRetryRelease = null;
      updateRetryVersion = "";
    }
  }

  private void maybeAutoUpdateCheck() {
    if (updateBusy || updateChecking) return;
    if (!UpdatePopup.shouldCheckOnLaunch(
        UpdateCenter.popupEnabled(this),
        UpdateCenter.lastCheckedMs(this),
        UpdateCenter.lastCheckOk(this),
        System.currentTimeMillis())) return;
    UpdateCenter.checkQuiet(
        this,
        (ok, release, newer, error) -> {
          if (!alive()) return;
          if (!ok || release == null) return;
          clearUpdateFailureAfterCheck(release, newer);
          if (TAB_SETTINGS.equals(tab)) render();
          if (UpdateCenter.popupEnabled(this)
              && UpdatePopup.shouldShowDialog(
                  ok, newer, UpdateCenter.isSnoozed(this, release.version))) {
            showUpdateDialog(release);
          }
        });
  }

  private void onUpdateCheckClick() {
    if (updateBusy || updateChecking) return;
    updateChecking = true;
    updateBusy = true;
    updateBusyText = Lang.t("update_checking");
    updateNotice = null;
    updateNoticeInfo = false;
    render();
    UpdateCenter.check(
        this,
        (ok, release, newer, error) -> {
          if (!alive()) return;
          updateChecking = false;
          updateBusy = false;
          updateBusyText = "";
          if (!ok) {
            updateNotice = Lang.f("update_failed", cleanUpdateError(error));
            updateNoticeError = true;
            updateNoticeInfo = false;
            render();
          } else {
            clearUpdateFailureAfterCheck(release, newer);
            if (newer && release != null) {
              render();
              showUpdateDialog(release);
            } else {
              updateNotice = Lang.f("update_up_to_date", "v" + UpdateCenter.currentVersion(this));
              updateNoticeError = false;
              updateNoticeInfo = false;
              render();
            }
          }
        });
  }

  private void onUpdateInstallClick() {
    if (updateBusy || updateChecking) return;
    String pending = UpdateCenter.pendingApk(this);
    if (!pending.isEmpty()) {
      launchPendingInstall();
      return;
    }
    checkThenDownload();
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 · PadFont v1.3.13 parity): [다시 다운로드] from a failed or canceled
   * download-history detail dialog. Always re-checks the latest release (the cached state has no
   * asset URLs) and downloads it again when it is still newer than the installed app — the same
   * path as the card's [업데이트 설치] without the pending-APK shortcut, so a failed attempt is
   * retried for real.
   */
  private void startRedownload() {
    if (!alive() || updateBusy || updateChecking) return;
    checkThenDownload();
  }

  /**
   * v0.1.39: one-tap re-check then download (shared by [업데이트 설치] and [다시 다운로드]):
   * shows the busy/checking row, re-checks the latest release and downloads it when it is newer.
   */
  private void checkThenDownload() {
    updateChecking = true;
    updateBusy = true;
    updateBusyText = Lang.t("update_checking");
    updateNotice = null;
    updateNoticeInfo = false;
    render();
    UpdateCenter.check(
        this,
        (ok, release, newer, error) -> {
          if (!alive()) return;
          updateChecking = false;
          updateBusy = false;
          updateBusyText = "";
          if (!ok || release == null) {
            updateNotice = Lang.f("update_failed", cleanUpdateError(error));
            updateNoticeError = true;
            updateNoticeInfo = false;
            render();
          } else {
            clearUpdateFailureAfterCheck(release, newer);
            if (newer) {
              startUpdateDownload(release);
            } else {
              updateNotice = Lang.f("update_up_to_date", "v" + UpdateCenter.currentVersion(this));
              updateNoticeError = false;
              updateNoticeInfo = false;
              render();
            }
          }
        });
  }

  private void showUpdateDialog(final AppUpdater.ReleaseInfo release) {
    if (!alive() || release == null) return;
    String cur = "v" + UpdateCenter.currentVersion(this);
    String newer = "v" + release.version;
    String msg = Lang.f("update_dialog_current", cur, newer);
    // v0.1.11: cut the release-note summary to what the current screen's scroll area shows
    // (360dp phone ≈ 320 chars, 1.25x font scale ≈ 192, landscape tablet capped at 480) — the
    // fixed 700-char summary made the popup scroll forever once the text was enlarged.
    Configuration cfg = getResources().getConfiguration();
    int limit = UiScale.popupSummaryLimit(cfg.screenWidthDp, cfg.screenHeightDp, cfg.fontScale);
    String summary = AppUpdater.summarizeBody(release.body, limit);
    if (!summary.isEmpty()) msg = msg + "\n\n" + summary;
    // v0.1.43 (SmoothOS v0.6.5 패리티): 차단된 대기 APK가 있으면 팝업 본문에 차단 안내를 붙이고
    // [파일 지우기] 바로가기를 더합니다. 바로가기는 이 팝업을 닫고 카드와 같은 확인 창
    // (confirmDeletePendingApk — 이름 · 십진 크기 · SHA-256 앞 12자리)을 열며, 확인 후에만 지웁니다.
    final String popupPending = UpdateCenter.pendingApk(this);
    final String popupBlock = popupPending.isEmpty() ? "" : installCompatibility(popupPending);
    if (InstallCheck.isBlocked(popupBlock)) {
      msg =
          msg
              + "\n\n"
              + Lang.t("update_install_block_title")
              + "\n"
              + pendingBlockReasonText(popupBlock, popupPending)
              + "\n"
              + Lang.t("update_pending_delete_hint");
      showGlassDialog(
          Lang.f("update_dialog_title", newer),
          msg,
          Lang.t("update_now"),
          Lang.t("update_later"),
          () -> startUpdateDownload(release),
          () -> UpdateCenter.snoozeVersion(this, release.version),
          true,
          new String[] {Lang.t("update_dl_delete_btn")},
          new Runnable[] {this::confirmDeletePendingApk},
          new String[] {Lang.f("update_dl_delete_a11y", popupPending)},
          false);
      return;
    }
    showGlassDialog(
        Lang.f("update_dialog_title", newer),
        msg,
        Lang.t("update_now"),
        Lang.t("update_later"),
        () -> startUpdateDownload(release),
        () -> UpdateCenter.snoozeVersion(this, release.version));
  }

  /** Opaque Liquid Glass dialog (GlassOpacity.DIALOG_PERCENT = 0: never slider-driven). */
  private void showGlassDialog(
      String title,
      String message,
      String positiveLabel,
      String negativeLabel,
      final Runnable onPositive,
      final Runnable onNegative) {
    showGlassDialog(title, message, positiveLabel, negativeLabel, onPositive, onNegative, false);
  }

  private void showGlassDialog(
      String title,
      String message,
      String positiveLabel,
      String negativeLabel,
      final Runnable onPositive,
      final Runnable onNegative,
      final boolean alwaysColumn) {
    showGlassDialog(
        title, message, positiveLabel, negativeLabel, onPositive, onNegative, alwaysColumn, null,
        null);
  }

  /**
   * v0.1.39 (PadCTS v1.3.16 · SmoothOS v0.5.4 parity): the same dialog with one optional neutral
   * action ({@code extraLabel}) beside the positive and negative ones — the failed/canceled
   * download detail dialog's [복사]. In a button column it sits on top (neutral · negative ·
   * positive), on a wide row it comes first; a null extraLabel keeps the two-button dialogs
   * unchanged.
   */
  private void showGlassDialog(
      String title,
      String message,
      String positiveLabel,
      String negativeLabel,
      final Runnable onPositive,
      final Runnable onNegative,
      final boolean alwaysColumn,
      final String extraLabel,
      final Runnable onExtra) {
    showGlassDialog(
        title, message, positiveLabel, negativeLabel, onPositive, onNegative, alwaysColumn,
        extraLabel, onExtra, null, null, false);
  }

  /**
   * v0.1.39 (PadCTS v1.3.19 · PayCal v0.6.3 parity): the same dialog with a second optional
   * neutral action ({@code extraLabel2}) and an optional selectable body — the unified
   * [기록 요약] dialog's [복사] · [공유] · [닫기] column (body selectable for manual copy). In a
   * button column the neutral buttons sit on top (extra2 · extra · negative · positive); a null
   * label skips that button.
   */
  private void showGlassDialog(
      String title,
      String message,
      String positiveLabel,
      String negativeLabel,
      final Runnable onPositive,
      final Runnable onNegative,
      final boolean alwaysColumn,
      final String extraLabel,
      final Runnable onExtra,
      final String extraLabel2,
      final Runnable onExtra2,
      final boolean selectableBody) {
    // v0.1.39: the 2-extra form is the array form with up to two neutral buttons — extra2 on
    // top, then extra, so existing callers keep their order.
    List<String> labels = new ArrayList<>();
    List<Runnable> actions = new ArrayList<>();
    if (extraLabel2 != null) {
      labels.add(extraLabel2);
      actions.add(onExtra2);
    }
    if (extraLabel != null) {
      labels.add(extraLabel);
      actions.add(onExtra);
    }
    showGlassDialogImpl(
        title,
        message,
        positiveLabel,
        negativeLabel,
        onPositive,
        onNegative,
        alwaysColumn,
        labels.toArray(new String[0]),
        actions.toArray(new Runnable[0]),
        null,
        selectableBody);
  }

  /**
   * v0.1.39 (PadCTS v1.3.20 · PayCal v0.6.4 parity): the same dialog frame with a list of neutral
   * actions ({@code extraLabels} / {@code extraActions}) above the optional negative and the
   * positive button — the unified [기록 요약] dialog's [복사] · [확인 기록 지우기] · [다운로드 기록
   * 지우기] · [공유] · [닫기] column. A null label skips that button; a null array behaves like a
   * plain two-button dialog. In a button column every neutral action sits on top in the given
   * order.
   */
  private void showGlassDialog(
      String title,
      String message,
      String positiveLabel,
      String negativeLabel,
      final Runnable onPositive,
      final Runnable onNegative,
      final boolean alwaysColumn,
      final String[] extraLabels,
      final Runnable[] extraActions,
      final boolean selectableBody) {
    showGlassDialogImpl(
        title,
        message,
        positiveLabel,
        negativeLabel,
        onPositive,
        onNegative,
        alwaysColumn,
        extraLabels,
        extraActions,
        null,
        selectableBody);
  }

  /**
   * v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): the same dialog with optional per-button
   * TalkBack descriptions ({@code extraDescriptions[i]} for {@code extraLabels[i]}; null · empty
   * keeps the button's visible label) — the [기록 요약] filter shortcut buttons name their action.
   */
  private void showGlassDialog(
      String title,
      String message,
      String positiveLabel,
      String negativeLabel,
      final Runnable onPositive,
      final Runnable onNegative,
      final boolean alwaysColumn,
      final String[] extraLabels,
      final Runnable[] extraActions,
      final String[] extraDescriptions,
      final boolean selectableBody) {
    showGlassDialogImpl(
        title,
        message,
        positiveLabel,
        negativeLabel,
        onPositive,
        onNegative,
        alwaysColumn,
        extraLabels,
        extraActions,
        extraDescriptions,
        selectableBody);
  }

  /** v0.1.39: one shared implementation behind the 2-extra and array showGlassDialog forms. */
  private void showGlassDialogImpl(
      String title,
      String message,
      String positiveLabel,
      String negativeLabel,
      final Runnable onPositive,
      final Runnable onNegative,
      final boolean alwaysColumn,
      final String[] extraLabels,
      final Runnable[] extraActions,
      final String[] extraDescriptions,
      final boolean selectableBody) {
    if (!alive()) return;
    // v0.1.9: title + scrollable message body + fixed button row; long update notes scroll
    // instead of pushing 취소/확인 off a landscape or small screen.
    // v0.1.11: 20dp padding (UiScale.DIALOG_PAD_DP), body 14sp capped at 1.25x font scale.
    final DialogFrame tf = startDialogFrame(title);
    final Dialog dialog = tf.dialog;
    LinearLayout box = tf.box;

    TextView m = new TextView(this);
    m.setText(message);
    sizeDialogText(m, UiScale.DIALOG_BODY_SP);
    trackDialogText(m, R.color.op_text_secondary);
    m.setLineSpacing(0f, 1.18f);
    if (selectableBody) m.setTextIsSelectable(true);
    LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
    mp.setMargins(0, Views.dp(this, UiScale.DIALOG_BODY_PAD_DP), 0, 0);
    tf.body.addView(m, mp);

    LinearLayout row = alwaysColumn ? Views.buttonColumn(box) : Views.actions(box);
    if (extraLabels != null) {
      for (int i = 0; i < extraLabels.length; i++) {
        final String label = extraLabels[i];
        if (label == null) continue;
        final Runnable action =
            extraActions != null && i < extraActions.length ? extraActions[i] : null;
        Button extraBtn =
            dialogButton(
                row,
                label,
                false,
                () -> {
                  dialog.dismiss();
                  if (action != null) action.run();
                });
        // v0.1.42 (SmoothOS v0.6.4 parity): a button's TalkBack text can name its action (the
        // [기록 요약] filter shortcuts read "필터 적용: 확인 · TLS 1") while keeping the label.
        if (extraDescriptions != null
            && i < extraDescriptions.length
            && extraDescriptions[i] != null
            && !extraDescriptions[i].isEmpty()) {
          extraBtn.setContentDescription(extraDescriptions[i]);
        }
      }
    }
    if (negativeLabel != null) {
      dialogButton(
          row,
          negativeLabel,
          false,
          () -> {
            dialog.dismiss();
            if (onNegative != null) onNegative.run();
            if (alive()) render();
          });
    }
    dialogButton(
        row,
        positiveLabel,
        true,
        () -> {
          dialog.dismiss();
          if (onPositive != null) onPositive.run();
        });

    showDialogFrame(tf);
  }

  private void handleAdoptedCheckResult(
      boolean ok, AppUpdater.ReleaseInfo release, boolean newer, String error) {
    if (!alive()) return;
    updateChecking = false;
    updateBusy = false;
    updateBusyText = "";
    if (!ok) {
      updateNotice = Lang.f("update_failed", cleanUpdateError(error));
      updateNoticeError = true;
      updateNoticeInfo = false;
      render();
    } else {
      clearUpdateFailureAfterCheck(release, newer);
      if (newer && release != null) {
        render();
        showUpdateDialog(release);
      } else {
        updateNotice = Lang.f("update_up_to_date", "v" + UpdateCenter.currentVersion(this));
        updateNoticeError = false;
        updateNoticeInfo = false;
        render();
      }
    }
  }

  private void startUpdateDownload(final AppUpdater.ReleaseInfo release) {
    if (updateBusy) return;
    updateBusy = true;
    updateCancelRequested = false;
    updateBusyText = Lang.t("update_downloading");
    updateProgressText = "";
    updateNotice = null;
    updateNoticeInfo = false;
    updateDownloadingRelease = release;
    render();
    UpdateCenter.downloadAndVerify(
        this,
        release,
        release.version,
        this::handleUpdateDownloadResult,
        updateProgressCallback(),
        updateRetryCallback());
  }

  /**
   * v0.1.39: throttled download progress listener — reads the immutable UpdateCenter snapshot
   * (UpdateProgress.progressLine over AppUpdater.progressText(done, total) and the retry prefix)
   * so a recreated screen continues the same percentage. Late callbacks after [다운로드 취소]
   * are ignored (v0.1.31 freeze).
   */
  private UpdateCenter.ProgressCallback updateProgressCallback() {
    return (done, total) -> {
      // v0.1.31: after [다운로드 취소] a late progress callback must not overwrite the frozen
      // "취소하는 중…" state (the percentage stays frozen until the result arrives).
      if (!alive() || updateCancelRequested || UpdateCenter.isDownloadCancelling()) return;
      updateProgressText = UpdateCenter.downloadProgressText();
      if (updateProgressView != null && updateProgressText != null) {
        if (updateProgressText.isEmpty()) {
          updateProgressView.setText("");
          updateProgressView.setVisibility(View.GONE);
        } else {
          updateProgressView.setVisibility(View.VISIBLE);
          updateProgressView.setText(Lang.f("update_download_progress", updateProgressText));
        }
      }
      // v0.1.39: the polite live region speaks only at the next 10% / 1 MB bucket boundary.
      announceUpdateProgress(false);
      applyUpdateProgressBar();
    };
  }

  /** v0.1.39: retry notice listener — the snapshot already carries retry/retryMax ("다시 시도 1/2"). */
  private UpdateCenter.RetryCallback updateRetryCallback() {
    return (retry, totalRetries) -> {
      // v0.1.31: a retry line must not overwrite "취소하는 중…" either.
      if (!alive() || updateCancelRequested || UpdateCenter.isDownloadCancelling()) return;
      // v0.1.30: "다시 시도 1/2" goes into the busy line while the retry pause runs.
      updateBusyText = Lang.f("update_download_retry", retry, totalRetries);
      if (updateBusyView != null) updateBusyView.setText(updateBusyText);
      updateProgressText = UpdateCenter.downloadProgressText();
      if (updateProgressView != null && updateProgressText != null) {
        if (updateProgressText.isEmpty()) {
          updateProgressView.setText("");
          updateProgressView.setVisibility(View.GONE);
        } else {
          updateProgressView.setVisibility(View.VISIBLE);
          updateProgressView.setText(Lang.f("update_download_progress", updateProgressText));
        }
      }
      // v0.1.39: a retry is always announced at once (forced), regardless of the bucket.
      announceUpdateProgress(true);
      announceUpdateBusy();
      applyUpdateProgressBar();
    };
  }

  /**
   * v0.1.39 (PadCTS v1.3.15 parity): updates the progress caption's contentDescription only when
   * the TalkBack announcement bucket changes (10% steps with a known total, 1 MB steps without
   * one — {@link UpdateProgress#announceBucket}) or when {@code force} is true (retry / cancel).
   * The polite live region then reads progress at most ~11 times per download instead of every
   * 64 KB step, while the visible text still updates on every throttled event.
   */
  private void announceUpdateProgress(boolean force) {
    final TextView v = updateProgressView;
    if (v == null) return;
    int bucket = UpdateCenter.downloadAnnounceBucket();
    if (!force && bucket == updateAnnounceBucket) return;
    updateAnnounceBucket = bucket;
    String shown =
        updateProgressText == null || updateProgressText.isEmpty()
            ? ""
            : Lang.f("update_download_progress", updateProgressText);
    v.setContentDescription(shown.isEmpty() ? null : shown);
  }

  /** v0.1.39: forces the busy row's live-region description to its current text (retry / cancel). */
  private void announceUpdateBusy() {
    final TextView v = updateBusyView;
    if (v == null) return;
    v.setContentDescription(updateBusyText == null ? "" : updateBusyText);
  }

  /**
   * v0.1.39: updates the UPDATE card's horizontal progress bar in place from UpdateCenter's
   * snapshot — determinate 0..100, indeterminate while the total is unknown, GONE when idle or
   * canceling (UpdateProgress.barState). No-op when the card is not showing the bar.
   */
  private void applyUpdateProgressBar() {
    final ProgressBar bar = updateProgressBarView;
    if (bar == null) return;
    int state = UpdateCenter.downloadProgressBarState(updateBusy && UpdateCenter.isDownloadInFlight());
    if (state == UpdateProgress.BAR_HIDDEN) {
      bar.setVisibility(View.GONE);
      return;
    }
    bar.setVisibility(View.VISIBLE);
    if (state == UpdateProgress.BAR_INDETERMINATE) {
      if (!bar.isIndeterminate()) bar.setIndeterminate(true);
    } else {
      if (bar.isIndeterminate()) bar.setIndeterminate(false);
      if (bar.getProgress() != state) bar.setProgress(state);
    }
  }

  /**
   * v0.1.30: [다운로드 취소] — interrupts the download worker thread. The retry pause wakes at
   * once with InterruptedException (and the hop/read loops stop at the next step), the regular
   * .part is removed and the previously verified APK stays intact.
   * v0.1.31: the card re-renders with the frozen "취소하는 중…" state (busy row and a disabled
   * cancel button) that late progress / retry callbacks cannot overwrite; when the worker rejects
   * the request (result already being delivered) the flag is rolled back so the button never
   * stays locked.
   */
  private void cancelUpdateDownload() {
    if (!UpdateCenter.isDownloadInFlight() || updateCancelRequested) return;
    updateCancelRequested = true;
    if (!UpdateCenter.cancelDownload()) {
      updateCancelRequested = false;
      render();
      return;
    }
    updateBusyText = UpdateHistory.cancelLine();
    if (updateBusyView != null) updateBusyView.setText(updateBusyText);
    // v0.1.39: canceling is announced at once (forced) even though the percentage is frozen.
    announceUpdateBusy();
    render();
  }

  private void handleUpdateDownloadResult(
      boolean ok, String fileName, String sha, String reasonKey, String detail) {
    if (!alive()) return;
    // v0.1.39: idle — drop the live-region descriptions (null) and start the next bucket fresh.
    updateAnnounceBucket = -1;
    if (updateProgressView != null) updateProgressView.setContentDescription(null);
    if (updateBusyView != null) updateBusyView.setContentDescription(null);
    final boolean cancelRequested = updateCancelRequested;
    final boolean interrupted =
        !ok && ("update_download_canceled".equals(reasonKey) || AppUpdater.isInterruptError(detail));
    updateBusy = false;
    updateCancelRequested = false;
    updateBusyText = "";
    updateProgressText = "";
    // v0.1.31 (PayCal v0.5.8 parity): a cancel request decides the outcome — CANCEL_DONE when the
    // download really stopped as interrupted (notice with the elapsed ms), CANCEL_TOO_LATE when
    // it had already completed (the install screen is NOT opened by itself; the verified APK
    // stays pending and can be installed from the card).
    final int cancelOutcome =
        UpdateHistory.cancelOutcome(cancelRequested || interrupted, ok, interrupted);
    if (cancelOutcome == UpdateHistory.CANCEL_DONE) {
      if (updateDownloadingRelease != null) {
        updateRetryRelease = updateDownloadingRelease;
        updateRetryVersion = updateDownloadingRelease.version;
      }
      updateNotice = UpdateHistory.cancelDoneLine(UpdateCenter.lastCancelMs(this));
      updateNoticeError = false;
      updateNoticeInfo = true;
      render();
      return;
    }
    if (cancelOutcome == UpdateHistory.CANCEL_TOO_LATE) {
      updateRetryRelease = null;
      updateRetryVersion = "";
      updateDownloadingRelease = null;
      updateNotice = UpdateHistory.cancelTooLateLine();
      updateNoticeError = false;
      updateNoticeInfo = true;
      render();
      return;
    }
    if (!ok) {
      // v0.1.10: keep the failed release so the card shows 다시 시도; the previously verified
      // APK in cache/updates was never replaced (the .part file is verified before the rename).
      if (updateDownloadingRelease != null) {
        updateRetryRelease = updateDownloadingRelease;
        updateRetryVersion = updateDownloadingRelease.version;
      }
      // v0.1.30: a user-cancelled download ([다운로드 취소]) is not an error — show the canceled
      // sentence with the INFO tone instead of the raw "interrupted" failure.
      if (interrupted) {
        updateNotice = UpdateHistory.cancelDoneLine(UpdateCenter.lastCancelMs(this));
        updateNoticeError = false;
        updateNoticeInfo = true;
      } else {
        updateNotice =
            "update_sha_failed".equals(reasonKey)
                ? Lang.t("update_sha_failed")
                : Lang.f(
                    reasonKey == null ? "update_download_failed" : reasonKey,
                    detail == null ? "" : detail);
        updateNoticeError = true;
        updateNoticeInfo = false;
      }
      render();
      return;
    }
    updateRetryRelease = null;
    updateRetryVersion = "";
    updateDownloadingRelease = null;
    updateNotice = Lang.t("update_install_ready");
    updateNoticeError = false;
    updateNoticeInfo = false;
    render();
    if (!UpdateCenter.canInstall(this)) {
      UpdateCenter.setWaitingInstallPermission(this, true);
      showInstallPermissionDialog();
    } else {
      launchPendingInstall();
    }
  }

  private void showInstallPermissionDialog() {
    if (!alive()) return;
    showGlassDialog(
        Lang.t("update_permission_title"),
        Lang.t("update_permission_body"),
        Lang.t("update_open_settings"),
        Lang.t("update_later"),
        this::openInstallPermission,
        () -> {
          UpdateCenter.setWaitingInstallPermission(this, false);
          render();
        });
  }

  private void openInstallPermission() {
    UpdateCenter.setWaitingInstallPermission(this, true);
    if (UpdateCenter.openInstallPermissionSettings(this)) {
      updateNotice = Lang.t("update_permission_caption");
      updateNoticeError = false;
      updateNoticeInfo = false;
    } else {
      updateNotice = Lang.t("sc_settings_open_failed_msg");
      updateNoticeError = true;
      updateNoticeInfo = false;
    }
    render();
  }

  private void launchPendingInstall() {
    String pending = UpdateCenter.pendingApk(this);
    if (pending.isEmpty()) {
      updateNotice = Lang.t("update_no_apk");
      updateNoticeError = true;
      updateNoticeInfo = false;
      render();
      return;
    }
    if (UpdateCenter.signerState(this, pending) == UpdateCenter.SIGNER_MISMATCH) {
      updateNotice = Lang.t("update_signer_body");
      updateNoticeError = true;
      updateNoticeInfo = false;
      showSignerMismatchDialog();
      return;
    }
    // v0.1.40 (PayCal v0.6.7 · PadFont v1.3.20 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 설치 직전
    // 호환성 검사가 카드가 이미 읽은 아카이브 캐시(InstallArchiveCache)를 다시 읽지 않고 나눠 쓴다 —
    // 패키지 불일치·다운그레이드는 설치 화면을 열기 전에 이유를 설명한다.
    final String blocked = installCompatibility(pending);
    if (!InstallCheck.OK.equals(blocked)) {
      // v0.1.42 감사: minSdk · 같은 versionCode 차단은 statusKey가 비어 빈 상태 문구가 되던
      // 경로 — 대기 APK의 호환성 안내 문장을 상태 줄로 쓰고, 그것도 없으면 차단 제목으로 대체한다.
      String status = InstallCheck.statusText(blocked);
      if (status.isEmpty()) {
        AppUpdater.PendingMeta meta = UpdateCenter.pendingMeta(this, pending);
        String compat =
            meta == null
                ? ""
                : UpdateHistory.pendingCompatNotice(
                    meta.minSdk,
                    meta.versionCode,
                    Build.VERSION.SDK_INT,
                    UpdateCenter.currentVersionCode(this));
        status = compat.isEmpty() ? Lang.t("update_install_block_title") : compat;
      }
      updateNotice = status;
      updateNoticeError = true;
      updateNoticeInfo = false;
      render();
      showInstallBlockedDialog(blocked);
      return;
    }
    launchPendingInstallForce();
  }

  /**
   * v0.1.40 (PayCal v0.6.7 · PadFont v1.3.20 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 설치 직전
   * 호환성 검사 — 설치된 앱과 받아 둔 APK의 패키지명·서명 이력·버전 코드. 아카이브 필드는 카드의
   * 한 번의 읽기와 공유하는 캐시({@link UpdateCenter#pendingInstallArchive})에서 가져오고, 아카이브
   * 값을 모르면 막지 않고 시스템 설치기를 최종 판정으로 둔다.
   * v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): the same decision also blocks an APK whose
   * minSdk is newer than this device or whose versionCode equals the installed app's (installing
   * changes nothing). Unknown archive values never block.
   */
  private String installCompatibility(String fileName) {
    AppUpdater.InstallArchive install = UpdateCenter.pendingInstallArchive(this, fileName);
    String archivePkg = install == null ? "" : install.packageName;
    String archiveSigners = install == null ? "" : install.signers;
    long archiveCode = install == null ? 0L : install.versionCode;
    String base =
        InstallCheck.check(
            getPackageName(),
            archivePkg,
            UpdateCenter.installedSignerFingerprints(this),
            archiveSigners,
            UpdateCenter.currentVersionCode(this),
            archiveCode);
    AppUpdater.PendingMeta meta = UpdateCenter.pendingMeta(this, fileName);
    int minSdk = meta == null ? 0 : meta.minSdk;
    long code = archiveCode > 0L ? archiveCode : (meta == null ? 0L : meta.versionCode);
    return InstallCheck.pendingBlock(
        base, minSdk, code, Build.VERSION.SDK_INT, UpdateCenter.currentVersionCode(this));
  }

  /**
   * v0.1.43 (SmoothOS v0.6.5 패리티): 차단된 대기 APK의 이유를 사람이 읽을 문장으로 돌려줍니다 —
   * minSdk · 같은 versionCode는 대기 APK 메타의 호환성 안내(pendingCompatNotice), 서명 · 다운그레이드 ·
   * 패키지 불일치는 설치 검사 문장, 모르면 차단 제목. 카드 · 업데이트 팝업 · 차단 다이얼로그가
   * 같은 문장을 나눠 씁니다.
   */
  private String pendingBlockReasonText(String block, String pendingName) {
    if (InstallCheck.MIN_SDK.equals(block) || InstallCheck.SAME_VERSION.equals(block)) {
      String pending = pendingName == null ? "" : pendingName;
      AppUpdater.PendingMeta meta = pending.isEmpty() ? null : UpdateCenter.pendingMeta(this, pending);
      String compat =
          meta == null
              ? ""
              : UpdateHistory.pendingCompatNotice(
                  meta.minSdk,
                  meta.versionCode,
                  Build.VERSION.SDK_INT,
                  UpdateCenter.currentVersionCode(this));
      if (!compat.isEmpty()) return compat;
    } else {
      String key = InstallCheck.messageKey(block);
      if (!key.isEmpty()) {
        String text = Lang.t(key);
        if (!text.isEmpty() && !key.equals(text)) return text;
      }
    }
    return Lang.t("update_install_block_title");
  }

  /**
   * v0.1.40: 설치를 막는 이유(다운그레이드 · 패키지 불일치 등)를 공용 다이얼로그로 설명한다.
   * v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): a minSdk / same-versionCode block is
   * explained with the waiting APK's own metadata notice, and every blocked dialog points at
   * [파일 지우기].
   */
  private void showInstallBlockedDialog(final String reason) {
    if (!alive()) return;
    String body = Lang.t(InstallCheck.messageKey(reason));
    if (body.isEmpty()
        || InstallCheck.MIN_SDK.equals(reason)
        || InstallCheck.SAME_VERSION.equals(reason)) {
      String pending = UpdateCenter.pendingApk(this);
      AppUpdater.PendingMeta meta =
          pending.isEmpty() ? null : UpdateCenter.pendingMeta(this, pending);
      String compat =
          meta == null
              ? ""
              : UpdateHistory.pendingCompatNotice(
                  meta.minSdk,
                  meta.versionCode,
                  Build.VERSION.SDK_INT,
                  UpdateCenter.currentVersionCode(this));
      body = compat.isEmpty() ? Lang.t("update_install_block_title") : compat;
    }
    String hint = Lang.t("update_pending_delete_hint");
    if (!hint.isEmpty()) body = body + "\n\n" + hint;
    showGlassDialog(
        Lang.t("update_install_block_title"),
        body,
        Lang.t("update_detail_close"),
        null,
        null,
        null,
        false);
  }

  private void launchPendingInstallForce() {
    String pending = UpdateCenter.pendingApk(this);
    if (pending.isEmpty()) {
      updateNotice = Lang.t("update_no_apk");
      updateNoticeError = true;
      updateNoticeInfo = false;
      render();
      return;
    }
    if (!UpdateCenter.launchInstall(this, pending)) {
      updateNotice = Lang.f("update_install_failed", pending);
      updateNoticeError = true;
      updateNoticeInfo = false;
      render();
      return;
    }
    updateNotice = Lang.t("update_install_ready");
    updateNoticeError = false;
    updateNoticeInfo = false;
    render();
  }

  private void showSignerMismatchDialog() {
    if (!alive()) return;
    showGlassDialog(
        Lang.t("update_signer_title"),
        Lang.t("update_signer_body"),
        Lang.t("update_signer_app_info_btn"),
        Lang.t("update_later"),
        this::openAppDetails,
        null,
        true);
  }

  private void openAppDetails() {
    try {
      Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
      i.setData(Uri.parse("package:" + getPackageName()));
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      startActivity(i);
    } catch (RuntimeException e) {
      updateNotice = Lang.f("update_install_failed", e.getMessage() == null ? "settings" : e.getMessage());
      updateNoticeError = true;
      updateNoticeInfo = false;
      render();
    }
  }

  private void addBusyRow(LinearLayout parent, String text) {
    LinearLayout busyRow = new LinearLayout(this);
    busyRow.setGravity(Gravity.CENTER_VERTICAL);
    busyRow.setPadding(0, Views.dp(this, UiSpec.GROUP_GAP), 0, Views.dp(this, UiSpec.GROUP_GAP));
    ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
    pb.setIndeterminateTintList(ColorStateList.valueOf(ink(R.color.op_primary)));
    busyRow.addView(pb, new LinearLayout.LayoutParams(Views.dp(this, 24), Views.dp(this, 24)));
    TextView bt = new TextView(this);
    bt.setText(text);
    // v0.1.11: the busy/progress line is 14sp capped at 1.2x font scale and wraps freely —
    // "다운로드 중 100% · 20.0 / 20.0 MB" fits one line at 360dp, longer text wraps to two lines.
    Views.cappedText(bt, this, Views.BODY, UiScale.BUTTON_MAX_FONT_SCALE);
    bt.setTypeface(Views.medium());
    bt.setTextColor(ink(R.color.op_primary));
    // v0.1.30: kept so the retry line ("다시 시도 1/2") and the canceling line update in place.
    updateBusyView = bt;
    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
    bp.setMargins(Views.dp(this, UiSpec.TWO), 0, 0, 0);
    busyRow.addView(bt, bp);
    parent.addView(busyRow);
  }
}
