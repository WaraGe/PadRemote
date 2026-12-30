// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java update core for PadRemote v1.2 (no Android imports, so the desktop JVM tests cover
 * every decision the app makes: GitHub release JSON parsing, semver comparison, SHA-256
 * verification and the daily check interval).
 *
 * <p>The app side ({@link UpdateCenter}) only adds Android glue: SharedPreferences, the download
 * cache, the glass pop-up dialog and the install intent.
 */
public final class AppUpdater {
  private AppUpdater() {}

  /** GitHub repository the in-app updater checks. */
  public static final String REPO = "WaraGe/PadRemote";
  /** Latest published (non-prerelease) release API endpoint. */
  public static final String API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
  /** Human-readable release page (also used for the manual link). */
  public static final String RELEASES_LATEST = "https://github.com/" + REPO + "/releases/latest";
  /**
   * Release page of one tag. Used when the REST API is unavailable (v1.1.2): the
   * {@code /releases/latest} redirect gives the tag, the download URLs follow the repository's
   * {@code PadRemote-<version>.apk} naming rule.
   */
  public static final String RELEASES_TAG_BASE = "https://github.com/" + REPO + "/releases/tag/";
  /** Tagged asset download base (fallback path). */
  public static final String RELEASES_DOWNLOAD_BASE =
      "https://github.com/" + REPO + "/releases/download/";
  /** User-Agent sent with every update request. */
  public static final String USER_AGENT = "PadRemote/0.1.43";
  /**
   * v0.1.3: how many consecutive zero-length reads {@link #readHtmlTag} tolerates before it
   * gives up. An InputStream contract says a non-empty read blocks until at least one byte or
   * EOF, but a misbehaving stream (a wrapper returning 0 forever) used to spin the loop with
   * the budget never filling up — an endless busy loop on the updater thread.
   */
  static final int MAX_ZERO_READS = 16;
  /** Connect/read timeout for the release check. */
  public static final int TIMEOUT_MS = 8000;
  /** Download timeout for the APK (bytes can be slower than the JSON check). */
  public static final int DOWNLOAD_TIMEOUT_MS = 20000;
  /**
   * v0.1.21 (PadCTS v1.3.2 cross-patch): maximum redirect hops followed by a release check or
   * download (every hop, including the first URL, is re-validated before it is opened).
   */
  public static final int MAX_REDIRECT_HOPS = 5;
  /**
   * v0.1.22 (PadCTS v1.3.3 cross-patch): longest update URL (check, tag Location, release page,
   * download and every redirect hop) accepted, in characters. A real GitHub release-asset
   * redirect Location with its signed query string is ~945 characters, so 2,048 leaves room for
   * longer signatures while still bounding what the validator has to scan.
   */
  public static final int DOWNLOAD_URL_MAX = 2048;
  /** Maximum APK size accepted from the update asset (sanity cap). */
  public static final int MAX_APK_BYTES = 20 * 1024 * 1024;
  /**
   * v0.1.30 (PadFont v1.3.8 · SmoothOS v0.4.9 cross-patch): maximum download tries (the first
   * attempt + two retries) for one update APK. A retryable failure (HTTP 5xx / 408 / 429, a
   * truncated body, a stalled stream or a network error) is repeated after a linear backoff; a
   * full volume (ENOSPC) or a non-retryable failure (unsafe part/URL, oversize, other 4xx) stops
   * at once.
   */
  public static final int DOWNLOAD_MAX_TRIES = 3;
  /** v0.1.30: pause before a retry grows linearly by failed attempt — 800 ms, then 1,600 ms. */
  public static final long DOWNLOAD_RETRY_BASE_MS = 800L;
  /**
   * v0.1.30 (PayCal v0.5.6 · PadGuard v0.3.3 cross-patch): total wall-clock budget (ms) of one
   * update APK download — all tries and their retry pauses together (3 minutes). Before, each hop
   * had only its 20 s read timeout, so a slowly dripping response could keep a download running
   * indefinitely. Judged in nanoseconds by {@link UpdateCheck#expired(long, long)}.
   */
  public static final int DOWNLOAD_TOTAL_MS = 180_000;
  /**
   * v0.1.23 (SmoothOS v0.4.4 · PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): upper bound of a
   * release asset {@code size} field in the GitHub JSON. A size of 0, a negative value, a value
   * over this cap (the same limit as {@link #MAX_APK_BYTES}) or an overflowing number rejects
   * the asset instead of letting an absurd "size" flow into the update card / apkProblem.
   */
  public static final long MAX_ASSET_BYTES = MAX_APK_BYTES;
  /**
   * v0.0.6: cap for the 200-response HTML release page scan ({@link #readHtmlTag}). The tag is
   * read incrementally and the scan stops at the first complete tag, so a real release page
   * larger than the old 512 KB whole-body buffer is still handled.
   */
  public static final int MAX_HTML_BYTES = 2 * 1024 * 1024;
  /**
   * v0.0.7: maximum JSON nesting depth (objects + arrays) accepted by the release API parser.
   * The recursive-descent parser used to recurse without a bound: a hostile / broken payload
   * of 100,000 nested arrays raised a StackOverflowError that escaped parseReleaseJson (it only
   * caught RuntimeException) and crashed the updater thread. At 64 levels a ReleaseInfo payload
   * (root object + 1 nested array of assets) is still parsed.
   */
  public static final int MAX_JSON_DEPTH = 64;
  /** Automatic check interval: once a day after a successful check. */
  public static final long CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;
  /** After a failed check (offline / 403), try again quietly this much sooner than a full day. */
  public static final long FAILED_RETRY_MS = 15L * 60L * 1000L;
  /** How long [나중에] (later) holds back the automatic prompt for the same version. */
  public static final long SNOOZE_MS = 24L * 60L * 60L * 1000L;
  /**
   * v0.1.4: an unfinished download ({@code PadRemote-*.apk.part}) older than six hours is an
   * orphan. A {@code .part} that was modified within this window may belong to a write that is
   * still in progress (a download thread writing while the UI thread runs a stale-APK cleanup),
   * so cleanup leaves it alone; only older leftovers are deleted.
   */
  public static final long ORPHAN_PART_MAX_AGE_MS = 6L * 60L * 60L * 1000L;

  public static final String APK_PREFIX = "PadRemote-";
  public static final String APK_SUFFIX = ".apk";
  public static final String SHA_SUFFIX = ".apk.sha256";
  /** v0.1.30: the only non-APK asset this repository publishes on a release (PC server zip). */
  public static final String PC_SERVER_ZIP = "PadRemote-pc-server.zip";
  /** Authority of the app-private ContentProvider that serves only cache/updates/*.apk. */
  public static final String PROVIDER_AUTHORITY = "dev.warage.padremote.updates";
  public static final String APK_MIME = "application/vnd.android.package-archive";

  // ---------------------------------------------------------------- data

  /** One release asset from the GitHub API. */
  public static final class Asset {
    public final String name;
    public final String url;
    public final long size;
    /** API "digest" field, e.g. "sha256:ab12…"; may be null on older GitHub responses. */
    public final String digest;

    public Asset(String name, String url, long size, String digest) {
      this.name = name == null ? "" : name;
      this.url = url == null ? "" : url;
      this.size = size;
      this.digest = digest;
    }
  }

  /** Parsed subset of GitHub's /releases/latest response. */
  public static final class ReleaseInfo {
    public final String tag;
    public final String version;
    public final String name;
    public final String body;
    public final String htmlUrl;
    public final List<Asset> assets;
    public final boolean prerelease;
    public final boolean draft;

    public ReleaseInfo(
        String tag,
        String version,
        String name,
        String body,
        String htmlUrl,
        List<Asset> assets) {
      this(tag, version, name, body, htmlUrl, assets, false, false);
    }

    public ReleaseInfo(
        String tag,
        String version,
        String name,
        String body,
        String htmlUrl,
        List<Asset> assets,
        boolean prerelease,
        boolean draft) {
      this.tag = tag == null ? "" : tag;
      this.version = version == null ? "" : version;
      this.name = name == null ? "" : name;
      this.body = body == null ? "" : body;
      this.htmlUrl = htmlUrl == null ? "" : htmlUrl;
      this.assets = assets == null ? Collections.<Asset>emptyList() : assets;
      this.prerelease = prerelease;
      this.draft = draft;
    }

    /** First line of the release notes, for compact status text. */
    public String title() {
      if (!name.isEmpty()) return name;
      return version.isEmpty() ? tag : "v" + version;
    }
  }

  /** Result of checking the latest release: either ok with a release, or an error message. */
  public static final class CheckResult {
    public final boolean ok;
    public final ReleaseInfo release;
    public final String error;

    private CheckResult(boolean ok, ReleaseInfo release, String error) {
      this.ok = ok;
      this.release = release;
      this.error = error;
    }

    public static CheckResult ok(ReleaseInfo release) {
      return new CheckResult(true, release, null);
    }

    public static CheckResult error(String error) {
      return new CheckResult(false, null, error == null ? "" : error);
    }
  }

  // ---------------------------------------------------------------- versions

  /** Strips a leading "v"/"V" and whitespace from a release tag ("v1.0.0" → "1.0.0"). */
  public static String normalizeVersion(String tag) {
    if (tag == null) return "";
    String v = tag.trim();
    if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
    return v.trim();
  }

  /**
   * v0.1.15: true when the normalized version is a real version token — non-empty, at most 64
   * characters, only release-tag characters (a-z A-Z 0-9 . _ - +) and at least one ASCII digit.
   *
   * <p>Digit-less tags {@code "v"}, {@code "vv"} (normalized → {@code "v"}), {@code "v-"} and
   * {@code "v."} used to pass as versions, so {@code apkFileName("v")} produced
   * {@code "PadRemote-v.apk"} and a release tagged "vv" became an update candidate. Ported from
   * NextStop's v0.1.16 audit.
   */
  public static boolean isVersionToken(String version) {
    if (version == null) return false;
    String v = normalizeVersion(version);
    if (v.isEmpty() || v.length() > 64) return false;
    boolean digit = false;
    for (int i = 0; i < v.length(); i++) {
      char c = v.charAt(i);
      if (c >= '0' && c <= '9') {
        digit = true;
        continue;
      }
      if (!isTagChar(c)) return false;
    }
    return digit;
  }

  /**
   * v0.1.30 cross-patch (PadFont v1.3.6 · PadCTS v1.3.8 · PayCal v0.5.2): true only for a
   * canonical release tag — lower-case {@code v} followed by the exact normalized version
   * ({@code "v" + normalizeVersion(tag) == tag}) that {@link #isVersionToken(String)} accepts.
   * {@link #fallbackRelease(String)} and {@link #releaseDownloadPath(String)} share this one
   * rule, so every URL a fallback release builds passes {@link #isAllowedDownloadUrl(String)}.
   * Before, a tag such as {@code "0.1.30"} (no v) or {@code "V0.1.30"} (upper-case) still built a
   * fallback release whose asset download policy then refused.
   */
  public static boolean canonicalReleaseTag(String tag) {
    if (tag == null) return false;
    if (!tag.startsWith("v")) return false;
    String version = normalizeVersion(tag);
    if (version.startsWith("v") || version.startsWith("V")) return false;
    if (!isVersionToken(version)) return false;
    return ("v" + version).equals(tag);
  }

  /** Builds the APK file name for a version ("1.0.0" → "PadRemote-1.0.0.apk"). */
  public static String apkFileName(String version) {
    if (!isVersionToken(version)) return "";
    return APK_PREFIX + normalizeVersion(version) + APK_SUFFIX;
  }

  /**
   * Compares two dotted versions numerically: negative when {@code a < b}, zero when equal,
   * positive when {@code a > b}. A pre-release suffix ("-beta.2" / "+build") sorts before the
   * plain release of the same core version; missing numeric parts count as 0.
   */
  public static int compareVersions(String a, String b) {
    String va = normalizeVersion(a);
    String vb = normalizeVersion(b);
    String coreA = core(va);
    String coreB = core(vb);
    String[] pa = coreA.isEmpty() ? new String[0] : coreA.split("\\.", -1);
    String[] pb = coreB.isEmpty() ? new String[0] : coreB.split("\\.", -1);
    int n = Math.max(pa.length, pb.length);
    for (int i = 0; i < n; i++) {
      // v0.1.13: ASCII digits only and no int overflow. Character.isDigit + Integer.parseInt
      // treated Arabic-Indic / full-width digits ("١.٢.٠", "１.２.０") as 1.2.0 and returned 0
      // for a segment longer than Integer.MAX_VALUE, so a huge tag looked "not newer".
      int c = compareNumeric(i < pa.length ? pa[i] : "", i < pb.length ? pb[i] : "");
      if (c != 0) return c < 0 ? -1 : 1;
    }
    boolean preA = hasPrerelease(va);
    boolean preB = hasPrerelease(vb);
    if (preA != preB) return preA ? -1 : 1;
    if (preA) return comparePrerelease(preSuffix(va), preSuffix(vb));
    return 0;
  }

  /** True when {@code latest} is strictly newer than {@code current}. */
  public static boolean isNewer(String current, String latest) {
    return compareVersions(latest, current) > 0;
  }

  private static String core(String v) {
    int cut = v.length();
    int dash = v.indexOf('-');
    if (dash >= 0 && dash < cut) cut = dash;
    int plus = v.indexOf('+');
    if (plus >= 0 && plus < cut) cut = plus;
    return v.substring(0, cut).trim();
  }

  private static boolean hasPrerelease(String v) {
    int cut = v.indexOf('+');
    String noBuild = cut >= 0 ? v.substring(0, cut) : v;
    return noBuild.indexOf('-') >= 0;
  }

  private static String preSuffix(String v) {
    int cut = v.indexOf('+');
    String noBuild = cut >= 0 ? v.substring(0, cut) : v;
    int dash = noBuild.indexOf('-');
    return dash >= 0 ? noBuild.substring(dash + 1) : "";
  }

  /** v0.1.13: ASCII decimal digit only (Unicode digits such as ١ / １ are not version digits). */
  static boolean asciiDigit(char c) {
    return c >= '0' && c <= '9';
  }

  /** Leading ASCII-digit run of a dotted-version segment ("12abc" → "12", "١٢" → ""). */
  private static String digitRun(String part) {
    if (part == null) return "";
    int i = 0;
    while (i < part.length() && asciiDigit(part.charAt(i))) i++;
    return part.substring(0, i);
  }

  /** Drops leading zeros so "007" and "7" are the same magnitude (all zeros → ""). */
  private static String stripLeadingZeros(String digits) {
    int i = 0;
    while (i < digits.length() && digits.charAt(i) == '0') i++;
    return digits.substring(i);
  }

  /**
   * v0.1.13: compares the numeric part of two version segments without any int parsing —
   * digit runs of any length compare by magnitude (strip leading zeros, then length, then
   * lexicographic), so "99999999999" is correctly greater than "0" instead of overflowing to 0.
   * Missing digits, empty text and non-ASCII digits count as 0.
   */
  public static int compareNumeric(String a, String b) {
    String na = stripLeadingZeros(digitRun(a));
    String nb = stripLeadingZeros(digitRun(b));
    if (na.length() != nb.length()) return na.length() < nb.length() ? -1 : 1;
    int c = na.compareTo(nb);
    return c < 0 ? -1 : (c > 0 ? 1 : 0);
  }

  /**
   * v0.1.13: SemVer 2.0 pre-release precedence — dot-separated identifiers compare left to right;
   * numeric identifiers compare as numbers ("beta.2" < "beta.10", previously lexical so
   * "beta.2" looked newer than "beta.10"), numeric sorts before alphanumeric, and a shorter set
   * of identifiers sorts before a longer one when all preceding identifiers are equal.
   */
  static int comparePrerelease(String a, String b) {
    if (a.equals(b)) return 0;
    String[] pa = a.split("\\.", -1);
    String[] pb = b.split("\\.", -1);
    int n = Math.max(pa.length, pb.length);
    for (int i = 0; i < n; i++) {
      if (i >= pa.length) return -1;
      if (i >= pb.length) return 1;
      String x = pa[i];
      String y = pb[i];
      boolean nx = !x.isEmpty() && allAsciiDigits(x);
      boolean ny = !y.isEmpty() && allAsciiDigits(y);
      int c;
      if (nx && ny) {
        c = compareNumeric(x, y);
      } else if (nx != ny) {
        c = nx ? -1 : 1;
      } else {
        c = x.compareTo(y);
        c = c < 0 ? -1 : (c > 0 ? 1 : 0);
      }
      if (c != 0) return c;
    }
    return 0;
  }

  /** True when the automatic daily check should run now. */
  public static boolean shouldAutoCheck(long lastCheckMs, long nowMs) {
    return shouldAutoCheck(lastCheckMs, true, nowMs);
  }

  /**
   * True when the automatic check should run now: a full day after a successful check, but only
   * {@link #FAILED_RETRY_MS} after a failed one (offline / 403) so one transient error no longer
   * hides a new release for 24 hours.
   */
  public static boolean shouldAutoCheck(long lastCheckMs, boolean lastCheckOk, long nowMs) {
    if (lastCheckMs <= 0L) return true;
    if (nowMs < lastCheckMs) return true; // clock moved back: check rather than wait forever
    return nowMs - lastCheckMs >= (lastCheckOk ? CHECK_INTERVAL_MS : FAILED_RETRY_MS);
  }

  /** True while [나중에] (later) holds back the automatic prompt for the same version. */
  public static boolean snoozeActive(
      String version, String snoozedVersion, long snoozedUntilMs, long nowMs) {
    if (version == null || version.isEmpty() || snoozedVersion == null) return false;
    if (!version.equals(snoozedVersion)) return false;
    return snoozedUntilMs > 0L && nowMs < snoozedUntilMs && nowMs >= snoozedUntilMs - SNOOZE_MS;
  }

  /** Version inside a release APK file name ("PadRemote-1.1.1.apk" → "1.1.1"), or "". */
  public static String versionFromApkName(String name) {
    if (name == null) return "";
    String n = name.trim();
    if (!n.startsWith(APK_PREFIX) || !n.endsWith(APK_SUFFIX)) return "";
    String v = n.substring(APK_PREFIX.length(), n.length() - APK_SUFFIX.length());
    return v.trim();
  }

  /**
   * True when a downloaded pending APK is still newer than the installed version. Once the user
   * has installed it (same or older), the cached file is stale and the card must stop offering it.
   */
  public static boolean pendingStillUseful(String pendingFileName, String currentVersion) {
    String pendingVersion = versionFromApkName(pendingFileName);
    if (pendingVersion.isEmpty()) return false;
    return isNewer(currentVersion, pendingVersion);
  }

  /** No pending APK was ever recorded (nothing to show, nothing to forget). */
  public static final int PENDING_NONE = 0;
  /** The recorded APK is a safe name, exists on disk and is still newer: offer it. */
  public static final int PENDING_USE = 1;
  /** A pending name is recorded but cannot be used (file gone, bad name, already installed): forget it. */
  public static final int PENDING_CLEAR = 2;

  /**
   * Decides what UpdateCenter.pendingApk() should do with the recorded pending APK name (v1.1.6).
   *
   * <p>v1.1.5 cleared the {@code pending_apk}/{@code pending_sha} preferences only when the APK was
   * stale (already installed). When the file was missing (the OS cleared {@code cache/updates},
   * the user removed it) or the stored name was not a safe file name, the method returned "" but
   * left both keys behind, so the stale name/SHA stayed in preferences forever. PENDING_CLEAR
   * tells the caller to remove both keys in every one of those cases.
   */
  public static int pendingState(
      String pendingFileName, boolean validName, boolean fileExists, String currentVersion) {
    return pendingState(pendingFileName, validName, fileExists, true, currentVersion);
  }

  /**
   * v0.0.8: same decision with a separate "file is intact" flag. A recorded pending APK whose
   * file is present but damaged (0 bytes, not a ZIP, truncated before the EOCD record — e.g. a
   * cache write cut short or a file edited by another tool) must be forgotten and deleted just
   * like a missing or already-installed one, instead of being offered to the system installer
   * where it fails with a cryptic parse error.
   */
  public static int pendingState(
      String pendingFileName,
      boolean validName,
      boolean fileExists,
      boolean fileIntact,
      String currentVersion) {
    if (pendingFileName == null || pendingFileName.isEmpty()) return PENDING_NONE;
    if (!validName || !fileExists || !fileIntact) return PENDING_CLEAR;
    if (!pendingStillUseful(pendingFileName, currentVersion)) return PENDING_CLEAR;
    return PENDING_USE;
  }

  /**
   * v0.0.8: cheap structural check of a cached APK file on disk (no full read): size, ZIP local
   * header signature and a valid end-of-central-directory record in the last 22 + 65,535 bytes.
   * Returns false for missing files, directories, empty files and truncated/corrupt archives.
   */
  public static boolean apkFileIntact(File file) {
    // v0.1.1: a symbolic link is never a verified pending APK. Files.isFile() follows the link,
    // so a link planted at cache/updates/PadRemote-<v>.apk used to pass the structure check on
    // whatever file it points at (and UpdateProvider.resolveApk then refuses the canonical path).
    // v0.1.4: a file inside a symbolic-linked directory (a link planted at cache/updates itself)
    // is not a pending APK either — isFile() would follow the directory link too.
    // v0.1.7: the old check-then-open (isSymlink → RandomAccessFile, which re-opens the path and
    // follows a link planted in between) is replaced by ONE open with LinkOption.NOFOLLOW_LINKS
    // (O_NOFOLLOW — opening fails if the entry became a link), a regular-file re-check right
    // after it, and positional reads + size on the SAME channel. No second open of the path.
    if (file == null || isSymlink(file) || isSymlink(file.getParentFile()) || !file.isFile()
        || !isRegularNoFollow(file)) {
      return false;
    }
    java.nio.channels.FileChannel ch = null;
    try {
      ch = java.nio.channels.FileChannel.open(file.toPath(),
          java.nio.file.StandardOpenOption.READ, java.nio.file.LinkOption.NOFOLLOW_LINKS);
      // Opening a directory or a special file can succeed: confirm the entry is a plain file.
      if (!isRegularNoFollow(file)) return false;
      long length = ch.size();
      if (length < 22L || length > MAX_APK_BYTES) return false;
      java.nio.ByteBuffer headBuf = java.nio.ByteBuffer.allocate(4);
      if (readAt(ch, headBuf, 0L) != 4) return false;
      byte[] head = headBuf.array();
      boolean startZip = head[0] == 'P' && head[1] == 'K'
          && ((head[2] == 3 && head[3] == 4) || (head[2] == 5 && head[3] == 6));
      if (!startZip) return false;
      int tailLen = (int) Math.min(length, 22L + 0xFFFFL);
      java.nio.ByteBuffer tailBuf = java.nio.ByteBuffer.allocate(tailLen);
      if (readAt(ch, tailBuf, length - tailLen) != tailLen) return false;
      byte[] tail = tailBuf.array();
      long base = length - tailLen;
      for (int i = tailLen - 22; i >= 0; i--) {
        if (tail[i] == 'P' && tail[i + 1] == 'K' && tail[i + 2] == 5 && tail[i + 3] == 6) {
          if (validEocdAt(tail, i, base, length)) return true;
        }
      }
      return false;
    } catch (IOException | RuntimeException e) {
      return false;
    } finally {
      if (ch != null) {
        try {
          ch.close();
        } catch (IOException ignored) {
        }
      }
    }
  }

  /**
   * v0.1.7: true when the entry at {@code f} is a plain regular file, judged WITHOUT following a
   * symbolic link (Files.readAttributes NOFOLLOW_LINKS, Android API 26+ / minSdk 28). Directories,
   * special files, links and missing files are false.
   */
  static boolean isRegularNoFollow(File f) {
    if (f == null) return false;
    try {
      return java.nio.file.Files.readAttributes(f.toPath(),
              java.nio.file.attribute.BasicFileAttributes.class,
              java.nio.file.LinkOption.NOFOLLOW_LINKS)
          .isRegularFile();
    } catch (Exception e) {
      return false;
    }
  }

  /**
   * v0.1.7: positional read filling {@code buf} from {@code position} on one open channel; returns
   * the bytes read (short at EOF). A stream that keeps returning 0 is bounded.
   */
  private static int readAt(
      java.nio.channels.FileChannel ch, java.nio.ByteBuffer buf, long position) throws IOException {
    int total = 0;
    int zeroReads = 0;
    while (buf.hasRemaining()) {
      int n = ch.read(buf, position + total);
      if (n < 0) break;
      if (n == 0) {
        if (++zeroReads > 64) break;
        continue;
      }
      zeroReads = 0;
      total += n;
    }
    return total;
  }

  /** EOCD check for a window that starts at absolute offset {@code base} of a file of {@code total} bytes. */
  private static boolean validEocdAt(byte[] b, int pos, long base, long total) {
    if (pos < 0 || pos + 22 > b.length) return false;
    int disk = le16(b, pos + 4);
    int cdDisk = le16(b, pos + 6);
    int entriesDisk = le16(b, pos + 8);
    int entries = le16(b, pos + 10);
    long cdSize = le32(b, pos + 12);
    long cdOffset = le32(b, pos + 16);
    int commentLen = le16(b, pos + 20);
    if (disk != 0 || cdDisk != 0) return false;
    if (entriesDisk != entries) return false;
    long absPos = base + pos;
    if (absPos + 22L + commentLen != total) return false;
    if (cdOffset + cdSize > absPos) return false;
    return true;
  }

  /**
   * v0.0.8: removes stale update files from the app-private cache/updates directory.
   *
   * <p>Keeps only {@code keepName} when it is a safe name whose version is still newer than the
   * installed app (the pending APK the install card is offering). Every other {@code
   * PadRemote-*.apk} (already installed / older / oddly named), every leftover PadRemote
   * {@code PadRemote-*.apk.part} write and every orphan {@code PadRemote-*.apk.idsig} companion
   * is deleted. Unrelated files (including another app's {@code *.part} / {@code *.idsig}) and
   * subdirectories are left alone (v0.0.9: the .part/.idsig patterns are anchored to the
   * PadRemote- prefix instead of matching any file with that suffix). Returns how many files
   * were removed.
   */
  /**
   * v0.1.1: true when {@code f} itself is a symbolic link (checked without following it).
   * {@link java.nio.file.Files#isSymbolicLink} is available from Android API 26 (minSdk 28).
   *
   * <p>v0.1.31 audit (PadCTS v1.3.12 · NextStop v0.1.39 · PayCal v0.5.8 parity): fail-closed —
   * when the check itself throws (SecurityException, InvalidPathException and the like) the path
   * is treated as a link, so {@code storeVerifiedApk} / {@code downloadAttempt} /
   * {@code cleanupStaleApks} / {@code deletePartFileQuietly} refuse it instead of letting it
   * through. Before, the exception read as "not a link" and the symlink guard was bypassed.
   */
  static boolean isSymlink(File f) {
    if (f == null) return false;
    try {
      return java.nio.file.Files.isSymbolicLink(f.toPath());
    } catch (RuntimeException | Error e) {
      return true;
    }
  }

  /**
   * v0.1.4: true when {@code dir} is a real update directory, never a symbolic link (or a link
   * resolved through its parent path). A link planted at {@code cache/updates} pointing elsewhere
   * made every earlier guard — which only looked at the files inside it — pass: listing, writing
   * and deleting then all landed in the link's target directory.
   */
  public static boolean updatesDirSafe(File dir) {
    if (dir == null || isSymlink(dir)) return false;
    if (dir.exists() && !dir.isDirectory()) return false;
    try {
      // v0.1.5: the immediate parent must not be a symbolic link either. Comparing canonical
      // paths alone (below) resolves symlinks on both sides, so a linked parent directory — the
      // cache dir replaced by a link to another location — used to pass and every write/delete
      // landed in the link's target. The parent of cache/updates is the app's own cache dir,
      // which is a real directory on Android, so a link there is always an attack or corruption.
      File pathParent = dir.getAbsoluteFile().getParentFile();
      if (pathParent == null || isSymlink(pathParent)) return false;
      File canonical = dir.getCanonicalFile();
      File parent = canonical.getParentFile();
      if (parent == null) return false;
      return parent.equals(pathParent.getCanonicalFile());
    } catch (Exception e) {
      return false;
    }
  }

  /** True when an unfinished download's last-modified time is older than {@code maxAgeMs}. */
  public static boolean isOrphanPartStale(long lastModifiedMs, long nowMs, long maxAgeMs) {
    if (lastModifiedMs <= 0L || maxAgeMs < 0L) return false;
    return nowMs - lastModifiedMs > maxAgeMs;
  }

  public static int cleanupStaleApks(File dir, String keepName, String currentVersion) {
    return cleanupStaleApks(dir, keepName, currentVersion, System.currentTimeMillis());
  }

  /**
   * v0.1.4: same cleanup with an explicit clock (desktop tests). A
   * {@code PadRemote-*.apk.part} regular file is only removed when its last-modified time is
   * more than {@link #ORPHAN_PART_MAX_AGE_MS} before {@code nowMs} (an orphan); a fresh partial
   * could be a write that is still in progress, and deleting it mid-write made the atomic
   * store's rename fail. A symbolic link with that name is still unlinked at once. A
   * symbolic-linked or otherwise unsafe directory is refused (nothing is listed or deleted
   * through it).
   */
  public static int cleanupStaleApks(
      File dir, String keepName, String currentVersion, long nowMs) {
    if (!updatesDirSafe(dir) || !dir.isDirectory()) return 0;
    File[] files = dir.listFiles();
    if (files == null) return 0;
    boolean keep =
        keepName != null
            && isSafeApkName(keepName)
            && pendingStillUseful(keepName, currentVersion);
    int removed = 0;
    for (File f : files) {
      if (f == null) continue;
      String n = f.getName();
      // v0.1.1: symbolic links are judged by their own name and only the LINK is unlinked
      // (File.delete() never follows it), including a dangling link that isFile() reports as
      // false and left behind forever. A real subdirectory is never touched.
      boolean link = isSymlink(f);
      // v0.1.30 audit: only a regular file (NOFOLLOW_LINKS) is ever considered; special files stay.
      if (!link && !isRegularNoFollow(f)) continue;
      boolean prefixed = n.startsWith(APK_PREFIX);
      boolean part = prefixed && n.endsWith(APK_SUFFIX + ".part");
      boolean apk = prefixed && n.endsWith(APK_SUFFIX);
      boolean idsig = prefixed && n.endsWith(APK_SUFFIX + ".idsig");
      if (!part && !apk && !idsig) continue;
      // v0.1.4: an orphan partial download is cleaned only after six hours; a link is never a
      // download in progress and is unlinked at once.
      if (part && !link && !isOrphanPartStale(f.lastModified(), nowMs, ORPHAN_PART_MAX_AGE_MS)) {
        continue;
      }
      // v0.1.3: only a real regular file is ever kept. A symbolic link planted under keepName
      // (or keepName.idsig) was left in place by the keep rule even though apkFileIntact
      // rejects links — the link itself is now unlinked like any other stale PadRemote entry
      // (File.delete() never follows it).
      boolean keepThis = keep && (n.equals(keepName) || n.equals(keepName + ".idsig"));
      if (keepThis && !link) continue;
      if (f.delete()) removed++;
    }
    return removed;
  }

  /**
   * Compares the signing-certificate SHA-256 digests of the installed app and a downloaded APK
   * (order-insensitive, case-insensitive). Android refuses to overwrite an app when the signer
   * differs (INSTALL_FAILED_UPDATE_INCOMPATIBLE); the app checks first so it can say so plainly.
   * This is the exact-set test; {@link #signerSetCoveredBy} additionally accepts a rotated APK
   * whose signing lineage still names the installed signer.
   */
  public static boolean sameSignerSets(String[] installed, String[] apk) {
    if (installed == null || apk == null || installed.length == 0 || apk.length == 0) return false;
    List<String> a = normalizedDigests(installed);
    List<String> b = normalizedDigests(apk);
    if (a.isEmpty() || b.isEmpty() || a.size() != b.size()) return false;
    Collections.sort(a);
    Collections.sort(b);
    return a.equals(b);
  }

  private static List<String> normalizedDigests(String[] digests) {
    List<String> out = new ArrayList<>();
    for (String d : digests) {
      if (d == null) continue;
      String t = d.trim().toLowerCase(Locale.ROOT);
      if (isSha256Hex(t)) out.add(t);
    }
    return out;
  }

  /**
   * True when every signer digest of the installed app is also in the APK's signer list
   * (v1.1.3). For an ordinary re-sign the two sets are equal and {@link #sameSignerSets} already
   * says so. With Android's APK Signature Scheme v3 key rotation, the new APK's
   * {@code getSigningCertificateHistory()} lists its new key first and the previous key that
   * signed the installed app after it — the installed set is then a strict subset, and Android
   * accepts the update through the lineage proof. Demanding equality there raised a false
   * "different signing key — uninstall first" warning. The archive's multiple-signer set never
   * grows in practice; if it did, this check only says "same key family", never blocks.
   */
  public static boolean signerSetCoveredBy(String[] installed, String[] apk) {
    if (installed == null || apk == null || installed.length == 0 || apk.length == 0) return false;
    List<String> a = normalizedDigests(installed);
    List<String> b = normalizedDigests(apk);
    if (a.isEmpty() || b.isEmpty()) return false;
    return b.containsAll(a);
  }

  // ---------------------------------------------------------------- JSON parsing

  /** Parses GitHub's /releases/latest JSON. Returns null when the payload is not usable. */
  public static ReleaseInfo parseReleaseJson(String json) {
    if (json == null) return null;
    Object root;
    try {
      // v0.1.13: the whole payload must be one JSON value — trailing garbage is rejected.
      root = new JsonParser(json).parseDocument();
    } catch (RuntimeException e) {
      return null;
    } catch (StackOverflowError e) {
      // Belt and suspenders: the depth limit (MAX_JSON_DEPTH) stops runaway recursion first.
      return null;
    }
    if (!(root instanceof Map)) return null;
    Map<?, ?> map = (Map<?, ?>) root;
    // v0.1.14: tag_name must be a JSON string — numbers / arrays / booleans used to be turned
    // into text with String.valueOf, and a whitespace-only or "v"-only tag produced an empty
    // version ("PadRemote-.apk"). Reject both.
    Object tagRaw = map.get("tag_name");
    if (!(tagRaw instanceof String)) return null;
    String tag = ((String) tagRaw).trim();
    if (tag.isEmpty()) return null;
    // v0.1.15: a full version token is required — "v", "vv", "v-", "v.", "v+" are refused.
    if (!isVersionToken(tag)) return null;
    String version = normalizeVersion(tag);
    if (version.isEmpty()) return null;
    // v0.1.14: name / body / html_url are strings (null is allowed — GitHub may send body:null).
    if (!isOptionalString(map.get("name"))
        || !isOptionalString(map.get("body"))
        || !isOptionalString(map.get("html_url"))) {
      return null;
    }
    String name = str(map.get("name"));
    String body = str(map.get("body"));
    String htmlUrl = str(map.get("html_url"));
    // v0.1.19 audit (PadCTS v1.2.8 parity): html_url is remote metadata that may later be opened
    // in a browser — keep it only when it is an https GitHub URL (api.github.com / github.com,
    // no user-info, no unusual port, no backslash/control). Anything else is dropped.
    if (!htmlUrl.isEmpty() && !isAllowedCheckUrl(htmlUrl)) htmlUrl = "";
    // v0.1.14: prerelease / draft must be JSON booleans — "true" (string) and 1 (number) are
    // rejected instead of being read as true / silently as false.
    if (!isOptionalBoolean(map.get("prerelease")) || !isOptionalBoolean(map.get("draft"))) {
      return null;
    }
    boolean prerelease = Boolean.TRUE.equals(map.get("prerelease"));
    boolean draft = Boolean.TRUE.equals(map.get("draft"));
    List<Asset> assets = new ArrayList<>();
    Object rawAssets = map.get("assets");
    if (rawAssets != null && !(rawAssets instanceof List)) return null;
    if (rawAssets instanceof List) {
      for (Object o : (List<?>) rawAssets) {
        if (!(o instanceof Map)) continue;
        Map<?, ?> m = (Map<?, ?>) o;
        // v0.1.14: asset fields must carry their JSON types — name is a string,
        // browser_download_url and digest are strings (or null), size is a JSON number.
        // A non-string / non-number field skips that asset instead of being stringified.
        Object assetNameRaw = m.get("name");
        if (!(assetNameRaw instanceof String)) continue;
        String assetName = ((String) assetNameRaw).trim();
        if (assetName.isEmpty()) continue;
        Object urlRaw = m.get("browser_download_url");
        if (urlRaw != null && !(urlRaw instanceof String)) continue;
        Object digestRaw = m.get("digest");
        if (digestRaw != null && !(digestRaw instanceof String)) continue;
        Object sizeRaw = m.get("size");
        if (sizeRaw != null && !(sizeRaw instanceof Number)) continue;
        long size = sizeRaw instanceof Number ? sizeOf((Number) sizeRaw) : 0L;
        // v0.1.23: a missing, zero, negative, non-integral, overflowing or over-cap size rejects
        // the asset (sizeOf returns -1 for all of those).
        if (size <= 0L) continue;
        // v0.1.30 cross-patch (PadFont v1.3.6 · PadCTS v1.3.8 · PayCal v0.5.2): only a sha256:
        // digest (any case) or a bare 64-hex value is a SHA-256; sha512:, md5: and any other
        // algorithm or malformed value is dropped (null) instead of being read later as one.
        String digestHex = strictSha256Digest(digestRaw == null ? null : (String) digestRaw);
        assets.add(
            new Asset(
                assetName,
                urlRaw == null ? "" : (String) urlRaw,
                size,
                digestHex == null ? null : "sha256:" + digestHex));
      }
    }
    return new ReleaseInfo(
        tag,
        version,
        name,
        body,
        htmlUrl,
        Collections.unmodifiableList(assets),
        prerelease,
        draft);
  }

  /**
   * v0.1.30: strict JSON document parse shared with {@link UpdateHistory} (trailing data,
   * duplicate keys and depth over {@link #MAX_JSON_DEPTH} are refused). Returns null when the
   * text is not one valid JSON value; never throws.
   */
  static Object parseJsonDocument(String json) {
    if (json == null) return null;
    try {
      return new JsonParser(json).parseDocument();
    } catch (RuntimeException e) {
      return null;
    } catch (StackOverflowError e) {
      return null;
    }
  }

  private static boolean isOptionalString(Object o) {
    return o == null || o instanceof String;
  }

  private static boolean isOptionalBoolean(Object o) {
    return o == null || o instanceof Boolean;
  }

  /**
   * v0.1.14: a JSON asset size — positive integral finite number within
   * {@link #MAX_ASSET_BYTES}, otherwise -1 (rejected). v0.1.23: zero and absurdly large values
   * (over the cap / overflowing double) are rejected too.
   */
  private static long sizeOf(Number n) {
    if (n instanceof Long || n instanceof Integer || n instanceof Short || n instanceof Byte) {
      long v = n.longValue();
      return (v <= 0L || v > MAX_ASSET_BYTES) ? -1L : v;
    }
    double d = n.doubleValue();
    if (Double.isNaN(d) || Double.isInfinite(d) || d <= 0 || d != Math.rint(d)) {
      return -1L;
    }
    // A valid JSON integer wider than 64 bits is kept as a double — anything over the cap (even
    // one that would overflow a long) is refused instead of being clamped.
    if (d > (double) MAX_ASSET_BYTES) return -1L;
    long v = (long) d;
    return v <= 0L ? -1L : v;
  }

  private static boolean bool(Object o) {
    if (o instanceof Boolean) return (Boolean) o;
    return o != null && "true".equalsIgnoreCase(String.valueOf(o));
  }

  private static String str(Object o) {
    return o == null ? "" : String.valueOf(o);
  }

  private static long num(Object o) {
    if (o instanceof Number) return ((Number) o).longValue();
    if (o instanceof String) {
      try {
        return Long.parseLong(((String) o).trim());
      } catch (NumberFormatException ignored) {
      }
    }
    return 0L;
  }

  /** v0.1.0: ASCII hex digit value 0..15, or -1 (no Unicode-digit / sign leniency). */
  static int hexDigit(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
  }

  /** Minimal recursive-descent JSON reader (objects → LinkedHashMap, arrays → ArrayList). */
  private static final class JsonParser {
    private final String s;
    private final int maxDepth;
    private int i;
    private int depth;

    JsonParser(String s) {
      this(s, MAX_JSON_DEPTH);
    }

    JsonParser(String s, int maxDepth) {
      this.s = s;
      this.maxDepth = maxDepth;
    }

    Object parseValue() {
      ws();
      if (i >= s.length()) throw new IllegalArgumentException("empty JSON");
      char c = s.charAt(i);
      switch (c) {
        case '{':
          return object();
        case '[':
          return array();
        case '"':
          return string();
        case 't':
          expect("true");
          return Boolean.TRUE;
        case 'f':
          expect("false");
          return Boolean.FALSE;
        case 'n':
          expect("null");
          return null;
        default:
          return number();
      }
    }

    /** v0.1.13: one root value with only whitespace after it (RFC 8259 §2). */
    Object parseDocument() {
      // v0.1.17: tolerate ONE UTF-8 BOM only at the very start of the document. ws() no longer
      // treats U+FEFF as whitespace (RFC 8259 allows only SP/HTAB/LF/CR), so a BOM between
      // tokens or inside an object ({"tag_name"\uFEFF:"v1"}) is rejected as malformed JSON.
      if (s.length() > 0 && s.charAt(0) == '\uFEFF') i = 1;
      Object v = parseValue();
      ws();
      if (i != s.length()) throw new IllegalArgumentException("trailing data at " + i);
      return v;
    }

    private void ws() {
      while (i < s.length()) {
        char c = s.charAt(i);
        if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++;
        else break;
      }
    }

    private void expect(String word) {
      if (!s.startsWith(word, i)) throw new IllegalArgumentException("bad literal at " + i);
      i += word.length();
    }

    private Map<String, Object> object() {
      if (++depth > maxDepth) throw new IllegalArgumentException("JSON nested too deep");
      Map<String, Object> map = new LinkedHashMap<>();
      i++; // {
      ws();
      if (i < s.length() && s.charAt(i) == '}') {
        i++;
        depth--;
        return map;
      }
      while (true) {
        ws();
        if (i >= s.length() || s.charAt(i) != '"')
          throw new IllegalArgumentException("expected key at " + i);
        String key = string();
        ws();
        if (i >= s.length() || s.charAt(i) != ':')
          throw new IllegalArgumentException("expected : at " + i);
        i++;
        // v0.1.17: duplicate object keys are refused instead of silently letting the last
        // one win (a smuggled second "tag_name"/"assets" must not replace the first).
        if (map.containsKey(key)) throw new IllegalArgumentException("duplicate key: " + key);
        map.put(key, parseValue());
        ws();
        if (i >= s.length()) throw new IllegalArgumentException("unterminated object");
        char c = s.charAt(i++);
        if (c == '}') {
          depth--;
          return map;
        }
        if (c != ',') throw new IllegalArgumentException("expected , or } at " + (i - 1));
      }
    }

    private List<Object> array() {
      if (++depth > maxDepth) throw new IllegalArgumentException("JSON nested too deep");
      List<Object> list = new ArrayList<>();
      i++; // [
      ws();
      if (i < s.length() && s.charAt(i) == ']') {
        i++;
        depth--;
        return list;
      }
      while (true) {
        list.add(parseValue());
        ws();
        if (i >= s.length()) throw new IllegalArgumentException("unterminated array");
        char c = s.charAt(i++);
        if (c == ']') {
          depth--;
          return list;
        }
        if (c != ',') throw new IllegalArgumentException("expected , or ] at " + (i - 1));
      }
    }

    private String string() {
      StringBuilder sb = new StringBuilder();
      i++; // opening quote
      while (i < s.length()) {
        char c = s.charAt(i++);
        if (c == '"') return sb.toString();
        if (c != '\\') {
          // v0.1.12: RFC 8259 §7 — a raw control character (U+0000..U+001F) inside a JSON string is
          // invalid JSON. The parser used to store an unescaped newline / tab / NUL verbatim, so a
          // broken or hostile release body could carry raw control bytes into the update popup.
          if (c < 0x20) throw new IllegalArgumentException("control char in string");
          sb.append(c);
          continue;
        }
        if (i >= s.length()) throw new IllegalArgumentException("bad escape");
        char e = s.charAt(i++);
        switch (e) {
          case '"':
            sb.append('"');
            break;
          case '\\':
            sb.append('\\');
            break;
          case '/':
            sb.append('/');
            break;
          case 'b':
            sb.append('\b');
            break;
          case 'f':
            sb.append('\f');
            break;
          case 'n':
            sb.append('\n');
            break;
          case 'r':
            sb.append('\r');
            break;
          case 't':
            sb.append('\t');
            break;
          case 'u':
            if (i + 4 > s.length()) throw new IllegalArgumentException("bad \\u escape");
            // v0.0.9: exactly four hex digits. Integer.parseInt(..., 16) also accepted a sign
            // ("\\u+123" → U+0123) or mixed sign text, so validate each digit explicitly.
            // v0.1.0: ASCII hex only — Character.digit() also accepted full-width / Arabic-Indic
            // digits ('\\u１２３４'), which are not JSON escapes.
            int code = 0;
            for (int k = 0; k < 4; k++) {
              int d = hexDigit(s.charAt(i + k));
              if (d < 0) throw new IllegalArgumentException("bad \\u escape");
              code = (code << 4) | d;
            }
            sb.append((char) code);
            i += 4;
            break;
          default:
            throw new IllegalArgumentException("bad escape \\" + e);
        }
      }
      throw new IllegalArgumentException("unterminated string");
    }

    private Object number() {
      // v0.1.13: RFC 8259 §6 number grammar — ["-"] ("0" | [1-9][0-9]*) ("." [0-9]+)?
      // ([eE] [+-]? [0-9]+)?. The old scanner took any run of [0-9+-.eE] and handed it to
      // Long.parseLong / Double.parseDouble, which accepted 01, -01, 1., .5 and +1 as valid
      // numbers even though RFC 8259 JSON forbids them.
      int start = i;
      if (i < s.length() && s.charAt(i) == '-') i++;
      if (i >= s.length()) throw new IllegalArgumentException("bad number at " + start);
      char first = s.charAt(i);
      if (first == '0') {
        i++;
      } else if (first >= '1' && first <= '9') {
        i++;
        while (i < s.length() && asciiDigit(s.charAt(i))) i++;
      } else {
        throw new IllegalArgumentException("bad number at " + start);
      }
      boolean decimal = false;
      if (i < s.length() && s.charAt(i) == '.') {
        decimal = true;
        i++;
        int frac = i;
        while (i < s.length() && asciiDigit(s.charAt(i))) i++;
        if (i == frac) throw new IllegalArgumentException("bad number at " + start);
      }
      if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
        decimal = true;
        i++;
        if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
        int exp = i;
        while (i < s.length() && asciiDigit(s.charAt(i))) i++;
        if (i == exp) throw new IllegalArgumentException("bad number at " + start);
      }
      String n = s.substring(start, i);
      if (!decimal) {
        try {
          return Long.valueOf(Long.parseLong(n));
        } catch (NumberFormatException overflow) {
          // Valid JSON integer wider than 64 bits: keep it as a double rather than refusing a
          // legal document (callers cap sizes / compare numerically anyway).
          double d = Double.parseDouble(n);
          // v0.1.14: a 400-digit integer becomes Infinity — not representable, reject.
          if (Double.isNaN(d) || Double.isInfinite(d)) {
            throw new IllegalArgumentException("bad number " + n);
          }
          return Double.valueOf(d);
        }
      }
      try {
        double d = Double.parseDouble(n);
        // v0.1.14: 1e999 overflows to Infinity (NaN is impossible under the grammar) — RFC 8259
        // numbers must be finite, so refuse instead of carrying Infinity into the update path.
        if (Double.isNaN(d) || Double.isInfinite(d)) {
          throw new IllegalArgumentException("bad number " + n);
        }
        return Double.valueOf(d);
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException("bad number " + n);
      }
    }
  }

  // ---------------------------------------------------------------- assets

  /**
   * Picks the PadRemote APK asset for a release: only the exact "PadRemote-<version>.apk" name.
   *
   * <p>v0.0.4: the old fallback picked any other {@code PadRemote-*.apk} in the release. If a
   * mis-uploaded APK of an older version was the only one there, it was saved under the new
   * version's file name and offered as the update. A foreign version is never accepted now.
   */
  public static Asset pickApkAsset(ReleaseInfo release, String version) {
    if (release == null) return null;
    String expected = apkFileName(version == null || version.isEmpty() ? release.version : version);
    if (expected.isEmpty()) return null;
    for (Asset a : release.assets) {
      if (a.name.equals(expected) && !a.url.isEmpty()) return a;
    }
    return null;
  }

  /**
   * v0.0.4 corrupt-APK guard: checks the downloaded update bytes before anything is stored.
   * Returns null when they look like a complete APK, otherwise a short problem tag:
   * "empty", "size_mismatch" (the API reported a size and the download differs), "not_apk"
   * (no ZIP signature at the start) or "truncated" (no end-of-central-directory record, e.g. a
   * connection cut mid-file). UpdateCenter refuses such bytes with update_apk_corrupt.
   */
  public static String apkProblem(Asset apk, byte[] bytes) {
    if (bytes == null || bytes.length == 0) return "empty";
    if (apk != null && apk.size > 0 && bytes.length != apk.size) return "size_mismatch";
    if (bytes.length < 22) return "not_apk";
    boolean startZip = bytes[0] == 'P' && bytes[1] == 'K'
        && ((bytes[2] == 3 && bytes[3] == 4) || (bytes[2] == 5 && bytes[3] == 6));
    if (!startZip) return "not_apk";
    // The ZIP end-of-central-directory record (PK\x05\x06) sits in the last 22 + 65535 bytes.
    // v0.0.5: the candidate record is validated field by field (disk 0, comment inside the file,
    // central directory inside the file) so random bytes / an HTML page containing the
    // signature cannot pass, and the search continues earlier if a comment happens to contain
    // the signature after the real record.
    int floor = Math.max(0, bytes.length - 22 - 0xFFFF);
    for (int i = bytes.length - 22; i >= floor; i--) {
      if (bytes[i] == 'P' && bytes[i + 1] == 'K' && bytes[i + 2] == 5 && bytes[i + 3] == 6) {
        if (validEocd(bytes, i)) return null;
      }
    }
    return "truncated";
  }

  private static int le16(byte[] b, int off) {
    return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
  }

  private static long le32(byte[] b, int off) {
    return (b[off] & 0xFFL) | ((b[off + 1] & 0xFFL) << 8) | ((b[off + 2] & 0xFFL) << 16)
        | ((b[off + 3] & 0xFFL) << 24);
  }

  /** Structural check of a ZIP end-of-central-directory record at ``pos`` (v0.0.5). */
  private static boolean validEocd(byte[] b, int pos) {
    if (pos < 0 || pos + 22 > b.length) return false;
    int disk = le16(b, pos + 4);
    int cdDisk = le16(b, pos + 6);
    int entriesDisk = le16(b, pos + 8);
    int entries = le16(b, pos + 10);
    long cdSize = le32(b, pos + 12);
    long cdOffset = le32(b, pos + 16);
    int commentLen = le16(b, pos + 20);
    if (disk != 0 || cdDisk != 0) return false;
    if (entriesDisk != entries) return false;
    // The record plus its comment must end exactly at EOF (no trailing junk after the EOCD).
    if ((long) pos + 22L + commentLen != b.length) return false;
    if (cdOffset + cdSize > (long) pos) return false;
    return true;
  }

  /** Picks the ".apk.sha256" companion asset, if the release includes one. */
  public static Asset pickShaAsset(ReleaseInfo release, Asset apk) {
    if (release == null || apk == null) return null;
    String want = apk.name + ".sha256";
    for (Asset a : release.assets) {
      if (a.name.equals(want) || a.name.equals(apk.name.replace(APK_SUFFIX, SHA_SUFFIX))) {
        return a;
      }
    }
    return null;
  }

  /**
   * v0.1.30 cross-patch (PadFont v1.3.6 · PadCTS v1.3.8 · PayCal v0.5.2): strict SHA-256 hex from
   * a GitHub API {@code digest} value. Only {@code sha256:<64 hex>} (algorithm case-insensitive)
   * or a bare 64-hex string is accepted and returned lower-cased; {@code sha512:…}, {@code md5:…}
   * and any other algorithm or malformed value return null — another algorithm is never misread
   * as SHA-256 (the .sha256 asset becomes the only source then).
   */
  public static String strictSha256Digest(String raw) {
    if (raw == null) return null;
    String d = raw.trim();
    if (d.isEmpty() || d.length() > 128) return null;
    int colon = d.indexOf(':');
    if (colon >= 0) {
      String algo = d.substring(0, colon).trim().toLowerCase(Locale.ROOT);
      if (!"sha256".equals(algo)) return null;
      d = d.substring(colon + 1).trim();
    }
    return isSha256Hex(d) ? d.toLowerCase(Locale.ROOT) : null;
  }

  /**
   * Resolves the expected SHA-256 hex digest: the API {@code digest} field ("sha256:…") when
   * present, otherwise the first 64-hex token from the downloaded {@code .sha256} file.
   */
  public static String expectedSha(Asset apk, String shaFileText) {
    if (apk != null && apk.digest != null) {
      String d = strictSha256Digest(apk.digest);
      if (d != null) return d;
    }
    if (shaFileText != null) {
      String fromFile = parseSha256File(shaFileText);
      if (fromFile != null) return fromFile;
    }
    return null;
  }

  /** One strict sha256sum line: the 64-hex digest first, optionally followed by a file name. */
  private static final Pattern SHA256SUM_LINE =
      Pattern.compile("^([0-9A-Fa-f]{64})(?:[ \\t]+\\*?(\\S.*))?$");
  /** BSD style: {@code SHA256 (file.apk) = <64 hex>}. */
  private static final Pattern SHA256_BSD_LINE =
      Pattern.compile("(?i)^sha256[ \\t]*\\(([^)]*)\\)[ \\t]*=[ \\t]*([0-9A-Fa-f]{64})$");
  /** OpenSSL style digest value: {@code sha256:<64 hex>}. */
  private static final Pattern SHA256_PREFIX_LINE =
      Pattern.compile("(?i)^sha256[ \\t]*:[ \\t]*([0-9A-Fa-f]{64})$");

  /**
   * v0.0.6/v0.0.8: extracts a SHA-256 hex digest from a {@code .sha256} file body (or a digest
   * value), lower-cased.
   *
   * <p>v0.0.8 tightens this to a real sha256sum format check, line by line: a line is accepted
   * only when it is (a) {@code <64 hex>} at the start of the line, optionally followed by white
   * space and a file name (the sha256sum / coreutils output, including the {@code *file} binary
   * marker), (b) the BSD form {@code SHA256 (file) = <64 hex>} or (c) {@code sha256:<64 hex>}.
   * A 64-hex run buried in a longer token, a URL, a quoted JSON value or any other prose is
   * refused instead of being picked out of arbitrary text; 65+ hex runs (SHA-512) never match.
   *
   * <p>v0.1.30 (PadCTS v1.3.9 · PayCal v0.5.4 · PadFont v1.3.7 cross-patch): strict whole-file rule.
   * A line that carries a 64-hex run but is malformed (65-hex, embedded in a URL / JSON / token)
   * rejects the <b>whole file</b> instead of being skipped, a file with two different digests is
   * refused (null), and a filename that itself embeds another 64-hex run rejects the line (so a
   * crafted {@code <hex>  file-<other hex>.apk} line cannot choose a different digest than the one
   * the file is about). A plain junk line with no hex run is still ignored (v0.0.8).
   */
  public static String parseSha256File(String content) {
    ShaAsset a = parseSha256Asset(content);
    return a.ok() ? a.digest : null;
  }

  /** v0.1.39 (SmoothOS v0.5.7 parity): failure token of a published .sha256 asset whose own content is damaged. */
  public static final String SHA_ASSET = "sha-asset";
  /** v0.1.39: cause codes of a damaged .sha256 asset — 65+ hex run, digest inside a file name / token, two
   * different digests, an empty file, or any other bad line (format). */
  public static final String ASSET_LEN65 = "len65", ASSET_NAME = "name", ASSET_TWO = "two",
      ASSET_EMPTY = "empty", ASSET_FORMAT = "format";

  /** v0.1.39: what {@link #parseSha256Asset(String)} found — the strict lower-case 64-hex digest and an empty
   * cause when the asset is valid, otherwise an empty digest and one of the cause codes above. */
  public static final class ShaAsset {
    public final String digest;
    public final String cause;

    public ShaAsset(String digest, String cause) {
      this.digest = digest == null ? "" : digest;
      this.cause = cause == null ? "" : cause;
    }

    public boolean ok() {
      return cause.isEmpty() && !digest.isEmpty();
    }
  }

  private static final int CAUSE_LEN65 = 1, CAUSE_NAME = 2, CAUSE_TWO = 4, CAUSE_FORMAT = 8;

  /**
   * v0.1.39 (SmoothOS v0.5.7 parity): the same strict line parser as {@link #parseSha256File(String)}
   * plus the reason a damaged asset was refused. The cause is chosen in a fixed order — a 65+-hex
   * run (len65), a digest inside a file name or elsewhere in a line (name), two different valid
   * digests on separate lines (two), an empty/blank file (empty), otherwise another bad line
   * (format). A valid file ignores plain lines without any digest, exactly like before.
   */
  public static ShaAsset parseSha256Asset(String content) {
    if (content == null) return new ShaAsset("", ASSET_EMPTY);
    String text = content;
    // v0.1.4: only a UTF-8 BOM at the very start of the file is tolerated (a file written by
    // Notepad / PowerShell can carry one, or a re-saved copy can carry it twice). A BOM anywhere
    // else — mid-line, or before a later line — is not a BOM and makes that line invalid.
    while (text.startsWith("\uFEFF")) text = text.substring(1);
    String found = null;
    boolean any = false;
    int[] causes = {0};
    for (String rawLine : text.split("\r?\n|\r", -1)) {
      // v0.1.4: trim only plain spaces and tabs. String.trim() also strips NUL, ESC and other
      // C0 controls, so a line holding a control character at either end was silently accepted.
      String line = trimAsciiSpaceTab(rawLine);
      if (line.isEmpty()) continue;
      any = true;
      String hex = sha256LineDigest(line, causes);
      if (hex == null) continue;
      hex = hex.toLowerCase(Locale.ROOT);
      // v0.1.30: two different digests in one file is a contradiction — refuse the whole file.
      if (found != null && !found.equals(hex)) {
        causes[0] |= CAUSE_TWO;
        continue;
      }
      found = hex;
    }
    if (!any) return new ShaAsset("", ASSET_EMPTY);
    if (causes[0] == 0 && found != null) return new ShaAsset(found, "");
    int c = causes[0];
    String cause =
        (c & CAUSE_LEN65) != 0
            ? ASSET_LEN65
            : (c & CAUSE_NAME) != 0
                ? ASSET_NAME
                : (c & CAUSE_TWO) != 0 ? ASSET_TWO : ASSET_FORMAT;
    return new ShaAsset("", cause);
  }

  /** v0.1.39: true when 64 consecutive ASCII hex characters start at the beginning of {@code s}. */
  private static boolean startsWithSha256Hex64(String s) {
    if (s == null || s.length() < 64) return false;
    for (int i = 0; i < 64; i++) {
      char c = s.charAt(i);
      boolean hex =
          (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
      if (!hex) return false;
    }
    return true;
  }

  /** v0.1.39: true when at least {@code min} consecutive ASCII hex characters appear in {@code s}. */
  private static boolean hasHexRun(String s, int min) {
    if (s == null || s.length() < min) return false;
    int run = 0;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      boolean hex =
          (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
      run = hex ? run + 1 : 0;
      if (run >= min) return true;
    }
    return false;
  }

  /** v0.1.39: records why one line with a 64-hex run was not an accepted sha256sum line. */
  private static void noteBadLine(String text, int[] causes) {
    if (hasHexRun(text, 65)) {
      causes[0] |= CAUSE_LEN65;
    } else if (startsWithSha256Hex64(text)) {
      causes[0] |= CAUSE_FORMAT;
    } else {
      causes[0] |= CAUSE_NAME;
    }
  }

  private static String trimAsciiSpaceTab(String s) {
    int a = 0;
    int b = s.length();
    while (a < b && (s.charAt(a) == ' ' || s.charAt(a) == '\t')) a++;
    while (b > a && (s.charAt(b - 1) == ' ' || s.charAt(b - 1) == '\t')) b--;
    return s.substring(a, b);
  }

  /**
   * v0.1.4: true when the line carries a control character (C0 / DEL / C1), a Unicode line
   * separator (U+2028 / U+2029) or a U+FEFF that is not the file-start BOM. Such a line is
   * malformed and never becomes a digest, even if a 64-hex run sits inside it.
   */
  private static boolean hasControlOrSeparator(String line) {
    for (int i = 0; i < line.length(); i++) {
      char c = line.charAt(i);
      // A tab is the sha256sum field separator and stays allowed; any other C0 control, DEL,
      // C1 control, Unicode line separator or stray BOM makes the line malformed.
      if ((c < 0x20 && c != '\t') || c == 0x7F || (c >= 0x80 && c <= 0x9F) || c == '\u2028'
          || c == '\u2029' || c == '\uFEFF') {
        return true;
      }
    }
    return false;
  }

  /**
   * Digest hex when {@code line} (trimmed) is exactly one of the accepted sha256 sum formats.
   * v0.1.30: {@code poisoned[0]} is set when the line is malformed <b>and</b> carries a 64-hex
   * run (65-hex, URL/JSON/token embedding, a second hex run in the filename, a control/separator
   * character beside a hash) — the caller then rejects the whole file.
   */
  private static String sha256LineDigest(String line, int[] causes) {
    if (hasControlOrSeparator(line)) {
      if (containsSha256HexRun(line)) noteBadLine(line, causes);
      return null;
    }
    Matcher m = SHA256SUM_LINE.matcher(line);
    if (m.matches()) {
      // v0.1.30: a second 64-hex run inside the file name part rejects the line (and the file).
      if (m.group(2) != null && containsSha256HexRun(m.group(2))) {
        noteBadLine(m.group(2), causes);
        return null;
      }
      return m.group(1);
    }
    m = SHA256_BSD_LINE.matcher(line);
    if (m.matches()) {
      if (m.group(1) != null && containsSha256HexRun(m.group(1))) {
        noteBadLine(m.group(1), causes);
        return null;
      }
      return m.group(2);
    }
    m = SHA256_PREFIX_LINE.matcher(line);
    if (m.matches()) return m.group(1);
    // No accepted format: any 64-hex run anywhere in this line poisons the whole file.
    if (containsSha256HexRun(line)) noteBadLine(line, causes);
    return null;
  }

  /** True when 64 consecutive ASCII hex characters appear anywhere in {@code s} (v0.1.30). */
  private static boolean containsSha256HexRun(String s) {
    if (s == null || s.length() < 64) return false;
    int run = 0;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      boolean hex =
          (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
      run = hex ? run + 1 : 0;
      if (run >= 64) return true;
    }
    return false;
  }

  /**
   * Reconciles the two independent SHA-256 sources: the API asset {@code digest} (64-hex, or
   * null) and the text of the release's {@code .sha256} asset. Returns the digest to verify
   * against, or null when neither source has a usable digest OR when both are present and
   * disagree (a swapped asset must never pass). v1.1.2 pairs this with the 403 fallback.
   */
  public static String reconcileSha(String apiDigestHex, String shaFileText) {
    String fromApi = isSha256Hex(apiDigestHex) ? apiDigestHex.toLowerCase(Locale.ROOT) : null;
    String fromFile = parseSha256File(shaFileText);
    if (fromApi != null && fromFile != null) {
      return fromApi.equals(fromFile) ? fromApi : null;
    }
    return fromApi != null ? fromApi : fromFile;
  }

  /**
   * Extracts the tag (e.g. "v1.1.2") from a github.com {@code /releases/tag/<tag>} location.
   * Returns null when the location is not a release-tag URL. Query, fragment and extra path
   * parts are ignored.
   */
  public static String tagFromReleaseLocation(String location) {
    if (location == null) return null;
    String l = location.trim();
    int i = l.indexOf("/releases/tag/");
    if (i < 0) return null;
    String t = l.substring(i + "/releases/tag/".length());
    int cut = t.length();
    for (char stop : new char[] {'?', '#', '/'}) {
      int k = t.indexOf(stop);
      if (k >= 0 && k < cut) cut = k;
    }
    t = t.substring(0, cut).trim();
    if (t.isEmpty()) return null;
    for (int k = 0; k < t.length(); k++) {
      if (!isTagChar(t.charAt(k))) return null;
    }
    // The tag is syntactic here; whether it is a real version (at least one digit…) is decided by
    // isVersionToken in parseReleaseJson / fallbackRelease / apkFileName (v0.1.15).
    return t;
  }

  private static boolean isTagChar(char ch) {
    return (ch >= 'a' && ch <= 'z')
        || (ch >= 'A' && ch <= 'Z')
        || (ch >= '0' && ch <= '9')
        || ch == '.'
        || ch == '_'
        || ch == '-'
        || ch == '+';
  }

  /**
   * Extracts the tag from a github.com release page body (v0.0.5). The 302-followed-by-proxy
   * case returns HTML in which the tag is followed by a quote or `<` (``href="…/releases/tag/
   * v0.0.5"``); the old code fed the rest of the HTML into {@link #tagFromReleaseLocation} and
   * rejected it for the trailing quote. Scans every ``/releases/tag/`` occurrence for the first
   * valid tag.
   */
  public static String tagFromReleasePage(String body) {
    if (body == null) return null;
    byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    String priority = extractPriorityTag(bytes, bytes.length);
    if (priority != null) return priority;
    // v0.1.0: the fallback uses the same byte scanner as readHtmlTag, so a commented-out or
    // declared link is skipped here too.
    return scanHtmlTagBytes(bytes, bytes.length, new int[] {0, -1, 0, 0}, true);
  }

  private static final byte[] RELEASE_TAG_MARKER = "/releases/tag/".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

  /**
   * v0.0.6: reads a 200-response HTML body in chunks and returns the first complete release tag
   * found, so a large release page does not have to be buffered completely. The scan is
   * byte-level and incremental (the marker and tag characters are ASCII, which never occur
   * inside a multi-byte UTF-8 sequence). A tag whose character run reaches the end of the data
   * read so far is not accepted yet — it may continue in the next chunk — so a read boundary
   * inside {@code /releases/tag/v0.0.6} cannot return a truncated tag such as {@code v0.0}.
   * Throws when the body exceeds {@code cap} without containing a tag.
   *
   * <p>v0.0.7: a candidate whose tag run reaches the end of the buffer keeps its scan position
   * in {@code resume[1]} so the next chunk continues where the previous one stopped. Before,
   * every chunk rescanned the whole open run from the marker again, so a 1-byte read stream
   * (or a page that streams in tiny pieces) over a long candidate cost O(n²) byte comparisons.
   */
  static String readHtmlTag(InputStream in, int cap) throws IOException {
    byte[] data = new byte[16 * 1024];
    int len = 0;
    byte[] buf = new byte[16 * 1024];
    int total = 0;
    // v0.1.0: scan state shared by every chunk:
    //   st[0] headEnd (just past </head>, -1 while the head is still open),
    //   st[1] head tokenizer position (next byte scanHeadClose inspects),
    //   st[2], st[3] reserved (0),
    //   st[4] 1 once the canonical/og/twitter priority pass has run,
    //   st[5] next byte to inspect, st[6] open tag-run scan position (-1 none),
    //   st[7] scanner mode (0 normal, 1 comment, 2 bogus/declaration, 3 DOCTYPE, 4 CDATA),
    //   st[8] sub-state of that mode (comment state, DOCTYPE quote, CDATA ']' count),
    //   st[9] head tokenizer state (0 text, 1 comment, 2 bogus, 3 DOCTYPE, 4 CDATA, 5 tag, 6 rawtext),
    //   st[10] sub-state (comment state / DOCTYPE quote / CDATA ']' count / tag state / rawtext match),
    //   st[11], st[12] lowercase tag-name bytes 0..3 and 4..7, st[13] name length (9 = longer),
    //   st[14] tag kind (0 start tag, 1 end tag, 2 the </head> end tag itself).
    int[] st = new int[] {-1, 0, 0, 0, 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, 0};
    int zeroReads = 0;
    while (true) {
      int n = in.read(buf);
      if (n < 0) {
        // Real end of the response: a tag run that reaches the end is complete (EOF delimits).
        String tag = scanHtmlBuffered(data, len, st, true);
        if (tag != null) return tag;
        if (st[0] < 0 && st[4] == 0) {
          // No </head> in the whole document: metadata first, then the first link.
          String priority = extractPriorityTag(data, len);
          if (priority != null) return priority;
          // v0.1.5: the document ended inside a raw-text element (script/style/title/…). In
          // HTML5 nothing after it is an element, so a /releases/tag/ string inside that script
          // must not be picked up by the marker fallback.
          if (st[9] == 6) return null;
          return scanHtmlTagBytes(data, len, new int[] {0, -1, 0, 0}, true);
        }
        return null;
      }
      if (n == 0) {
        // v0.1.3: a stream that keeps answering 0 without EOF used to loop forever (0 bytes
        // per read, budget never reached). Tolerate a few empty reads, then fail like a
        // broken response instead of hanging the update check.
        if (++zeroReads >= MAX_ZERO_READS) throw new IOException("empty read");
        continue;
      }
      zeroReads = 0;
      // v0.1.0: the read budget is a hard cut. Only bytes up to the cap are buffered and scanned
      // with "not end of stream" semantics, so a tag whose character run is cut by the budget
      // (e.g. "/releases/tag/v0.1" at the 2 MB boundary) is never returned as a fragment — that
      // is the PadGuard v0.1.0 / NextStop v0.0.9 finding re-checked here. A complete,
      // delimiter-terminated tag inside the budget still wins over the "too large" error.
      int take = Math.min(n, cap - total);
      boolean overCap = take < n;
      if (take > 0) {
        total += take;
        if (len + take > data.length) {
          int size = data.length;
          while (size < len + take) size = Math.min(size * 2, cap);
          if (size < len + take) size = len + take;
          data = java.util.Arrays.copyOf(data, size);
        }
        System.arraycopy(buf, 0, data, len, take);
        len += take;
      }
      String tag = scanHtmlBuffered(data, len, st, false);
      if (tag != null) return tag;
      if (overCap) {
        // The budget is over. If the head never closed, give the metadata / first-link scan a
        // chance over the buffered budget (a tag that is completely inside it still counts; a
        // run touching the cut is held back by streamEnd=false and never leaked as a fragment).
        if (st[0] < 0 && st[4] == 0) {
          String priority = extractPriorityTag(data, len);
          if (priority != null) return priority;
          if (st[9] != 6) {
            tag = scanHtmlTagBytes(data, len, new int[] {0, -1, 0, 0}, false);
            if (tag != null) return tag;
          }
        }
        throw new IOException("response too large");
      }
    }
  }

  /**
   * v0.1.0, v0.1.5: one incremental scan step over the buffered HTML. While the page head is
   * still open, {@link #scanHeadClose} tokenizes the document like the HTML5 parser until the
   * real {@code </head>} end tag has arrived (state in st[1], st[9..14], resumed on the next
   * chunk). After the head is complete the canonical/og:url/twitter:url metadata is read from
   * it, then the fallback marker scan runs from the start of the document. {@code streamEnd} is
   * true only at real EOF: a tag run that touches the buffer end is held back for the next
   * chunk otherwise.
   */
  private static String scanHtmlBuffered(byte[] data, int len, int[] st, boolean streamEnd) {
    if (st[4] == 0) {
      if (st[0] < 0) {
        st[0] = scanHeadClose(data, len, st);
        if (st[0] < 0) return null;
        st[1] = 0;
      }
      // <head> is complete: <link rel="canonical"> → og:url → twitter:url, in that order.
      String priority = extractPriorityTag(data, st[0]);
      st[4] = 1;
      st[5] = 0;
      st[6] = -1;
      st[7] = 0;
      st[8] = 0;
      if (priority != null) return priority;
      // No metadata tag in the head: scan on for the first /releases/tag/<tag> link.
    }
    int[] r = new int[] {st[5], st[6], st[7], st[8]};
    String tag = scanHtmlTagBytes(data, len, r, streamEnd);
    st[5] = r[0];
    st[6] = r[1];
    st[7] = r[2];
    st[8] = r[3];
    return tag;
  }

  /** Tag names whose content the HTML5 tokenizer reads as raw text (no child elements). */
  private static final String[] RAW_TEXT_TAGS = {
    "script", "style", "textarea", "title", "xmp", "iframe", "noembed", "noframes", "noscript"
  };

  private static boolean isRawTextName(String tagName) {
    for (String n : RAW_TEXT_TAGS) {
      if (n.equals(tagName)) return true;
    }
    return false;
  }

  /** Lower-case letters of a tag name as stored in st[11..13], compared with {@code name}. */
  private static boolean headTagNameIs(int[] st, String name) {
    if (st[13] != name.length()) return false;
    for (int k = 0; k < name.length(); k++) {
      int packed = k < 4
          ? ((st[11] >>> (8 * k)) & 0xff)
          : ((st[12] >>> (8 * (k - 4))) & 0xff);
      if (packed != (name.charAt(k) & 0xff)) return false;
    }
    return true;
  }

  private static boolean isRawTextTag(int[] st) {
    for (String n : RAW_TEXT_TAGS) {
      if (headTagNameIs(st, n)) return true;
    }
    return false;
  }

  private static int rawNameByte(int[] st, int k) {
    return k < 4 ? ((st[11] >>> (8 * k)) & 0xff) : ((st[12] >>> (8 * (k - 4))) & 0xff);
  }

  /**
   * v0.1.5: resumable HTML5-aware head tokenizer. Returns the index just past the '>' of the
   * document's real {@code </head>} end tag, or -1 while it has not arrived yet. Comments,
   * declarations, processing instructions, quoted attribute values and raw-text elements
   * (script, style, title, textarea, …) are tokenized the way the HTML5 parser does, so a
   * literal {@code </head>} inside a comment, inside a {@code content="</head>"} attribute or
   * inside a script string no longer closes the head early — that cut the canonical link out of
   * the head scan (extractPriorityTag saw an unclosed comment/tag at the cut and returned null)
   * and let an earlier alternate link win. The state lives in st[1] and st[9..14], so any chunk
   * cut gives the same result as one whole-buffer pass.
   */
  private static int scanHeadClose(byte[] data, int len, int[] st) {
    int i = st[1];
    int state = st[9];
    int sub = st[10];
    while (true) {
      if (state == 0) {
        // Text: find the next '<'.
        while (i < len && data[i] != '<') i++;
        if (i >= len) break;
        if (i + 1 >= len) break; // a lone '<' at the buffer end: wait for the next chunk
        int b1 = data[i + 1] & 0xff;
        if (b1 == '!') {
          if (i + 2 >= len) break;
          int b2 = data[i + 2] & 0xff;
          if (b2 == '-') {
            if (i + 3 >= len) break;
            if ((data[i + 3] & 0xff) == '-') {
              i += 4;
              state = 1;
              sub = 0;
              continue;
            }
            i += 2;
            state = 2;
            sub = 0;
            continue;
          }
          if (b2 == '[') {
            int r = matchAscii(data, len, i + 2, "[CDATA[", false);
            if (r == 1) {
              i += 9;
              state = 4;
              sub = 0;
              continue;
            }
            if (r < 0) break;
            i += 2;
            state = 2;
            sub = 0;
            continue;
          }
          int r = matchAscii(data, len, i + 2, "doctype", true);
          if (r == 1) {
            if (i + 9 >= len) break;
            int next = data[i + 9] & 0xff;
            if (next == '>' || isHtmlSpace((byte) next)) {
              i += 9;
              state = 3;
              sub = 0;
              continue;
            }
          } else if (r < 0) {
            break;
          }
          i += 2;
          state = 2;
          sub = 0;
          continue;
        }
        if (b1 == '?') {
          i += 2;
          state = 2;
          sub = 0;
          continue;
        }
        if (b1 == '/') {
          if (i + 2 >= len) break;
          if (data[i + 2] == '>') {
            // v0.1.8: HTML5 `</>` emits nothing (not a bogus comment that would eat the next
            // tag's '>' and lose a canonical link after it).
            i += 3;
            continue;
          }
          if (!isAsciiLetter(data[i + 2])) {
            i += 2;
            state = 2;
            sub = 0;
            continue;
          }
          i += 2;
          state = 5;
          sub = 7; // reading the tag name
          st[11] = 0;
          st[12] = 0;
          st[13] = 0;
          st[14] = 1;
          continue;
        }
        if (isAsciiLetter((byte) b1)) {
          i += 1;
          state = 5;
          sub = 7;
          st[11] = 0;
          st[12] = 0;
          st[13] = 0;
          st[14] = 0;
          continue;
        }
        i += 1; // a bare '<' in text
        continue;
      }
      if (state == 1) {
        // HTML5 comment (same machine as indexOfCommentEnd and scanHtmlTagBytes mode 1).
        int cs = sub;
        boolean closed = false;
        while (i < len) {
          int c = data[i] & 0xff;
          if (cs == 0) {
            if (c == '-') cs = 1;
            else if (c == '>') {
              i++;
              closed = true;
              break;
            } else cs = 2;
          } else if (cs == 1) {
            if (c == '-') cs = 4;
            else if (c == '>') {
              i++;
              closed = true;
              break;
            } else cs = 2;
          } else if (cs == 2) {
            if (c == '-') cs = 3;
          } else if (cs == 3) {
            cs = (c == '-') ? 4 : 2;
          } else if (cs == 4) {
            if (c == '>') {
              i++;
              closed = true;
              break;
            }
            if (c == '!') cs = 5;
            else if (c != '-') cs = 2;
          } else {
            if (c == '>') {
              i++;
              closed = true;
              break;
            }
            cs = (c == '-') ? 3 : 2;
          }
          i++;
        }
        sub = cs;
        if (!closed) break;
        state = 0;
        sub = 0;
        continue;
      }
      if (state == 2) {
        // Bogus comment / processing instruction: ends at the first '>'.
        while (i < len && data[i] != '>') i++;
        if (i >= len) break;
        i++;
        state = 0;
        sub = 0;
        continue;
      }
      if (state == 3) {
        // DOCTYPE: quoted public/system identifiers may hold '>'.
        int quote = sub;
        boolean closed = false;
        while (i < len) {
          int c = data[i] & 0xff;
          if (quote != 0) {
            if (c == quote) quote = 0;
          } else if (c == '"' || c == '\'') {
            quote = c;
          } else if (c == '>') {
            i++;
            closed = true;
            break;
          }
          i++;
        }
        sub = quote;
        if (!closed) break;
        state = 0;
        sub = 0;
        continue;
      }
      if (state == 4) {
        // CDATA section: up to and including "]]>".
        int brackets = sub;
        boolean closed = false;
        while (i < len) {
          int c = data[i] & 0xff;
          if (c == ']') {
            if (brackets < 2) brackets++;
          } else if (c == '>' && brackets == 2) {
            i++;
            closed = true;
            break;
          } else {
            brackets = 0;
          }
          i++;
        }
        sub = brackets;
        if (!closed) break;
        state = 0;
        sub = 0;
        continue;
      }
      if (state == 5) {
        // Inside a tag: name then attributes, quote-aware, ending at '>'.
        if (sub == 7) {
          while (i < len && isAsciiLetter(data[i])) {
            int k = st[13];
            int c = lowerAscii(data[i]) & 0xff;
            if (k < 4) st[11] |= c << (8 * k);
            else if (k < 8) st[12] |= c << (8 * (k - 4));
            if (k < 9) st[13] = k + 1;
            i++;
          }
          if (i >= len) break;
          int b = data[i] & 0xff;
          boolean delimiter = b == '>' || isHtmlSpace(data[i]) || b == '/';
          if (st[14] == 1 && delimiter && headTagNameIs(st, "head")) {
            st[14] = 2;
          } else if (st[14] == 0 && !delimiter) {
            // v0.1.8: HTML5 keeps reading the tag name past '<', digits and other bytes
            // (<script<x> is a tag named "script<x", not a raw-text <script>; <head<link> is
            // not </head>). Mark it so no raw-text / head rule is applied to this tag.
            st[14] = 3;
          }
          sub = 0;
          // fall through: the attribute state re-examines the current byte
        }
        boolean done = false;
        while (i < len) {
          int c = data[i] & 0xff;
          if (sub == 0) {
            if (c == '>') {
              i++;
              done = true;
              break;
            }
            if (isHtmlSpace(data[i]) || c == '/') {
              i++;
              continue;
            }
            if (c == '=') {
              i++;
              continue;
            }
            sub = 1;
            continue;
          }
          if (sub == 1) {
            if (c == '=') {
              sub = 3;
              i++;
              continue;
            }
            if (isHtmlSpace(data[i])) {
              sub = 2;
              i++;
              continue;
            }
            if (c == '/') {
              sub = 0;
              i++;
              continue;
            }
            if (c == '>') {
              i++;
              done = true;
              break;
            }
            i++;
            continue;
          }
          if (sub == 2) {
            if (isHtmlSpace(data[i])) {
              i++;
              continue;
            }
            if (c == '=') {
              sub = 3;
              i++;
              continue;
            }
            if (c == '>') {
              i++;
              done = true;
              break;
            }
            sub = 0;
            continue;
          }
          if (sub == 3) {
            if (isHtmlSpace(data[i])) {
              i++;
              continue;
            }
            if (c == '"') {
              sub = 4;
              i++;
              continue;
            }
            if (c == '\'') {
              sub = 5;
              i++;
              continue;
            }
            if (c == '>') {
              i++;
              done = true;
              break;
            }
            sub = 6;
            continue;
          }
          if (sub == 4) {
            if (c == '"') sub = 0;
            i++;
            continue;
          }
          if (sub == 5) {
            if (c == '\'') sub = 0;
            i++;
            continue;
          }
          // sub == 6: unquoted attribute value ends at whitespace or '>'.
          if (c == '>') {
            i++;
            done = true;
            break;
          }
          if (isHtmlSpace(data[i])) {
            sub = 0;
            i++;
            continue;
          }
          i++;
        }
        if (!done) break;
        int kind = st[14];
        if (kind == 2) {
          st[1] = i;
          st[9] = 0;
          st[10] = 0;
          st[11] = 0;
          st[12] = 0;
          st[13] = 0;
          st[14] = 0;
          return i;
        }
        boolean raw = kind == 0 && isRawTextTag(st);
        st[14] = 0;
        if (raw) {
          state = 6;
          sub = 0;
          continue;
        }
        st[11] = 0;
        st[12] = 0;
        st[13] = 0;
        state = 0;
        sub = 0;
        continue;
      }
      if (state == 6) {
        // Raw-text / RCDATA element content: skip to the matching end tag.
        int plen = st[13] + 2;
        int m = sub;
        while (i < len) {
          int c = data[i] & 0xff;
          if (m == plen) {
            if (c == '>') {
              i++;
              state = 0;
              sub = 0;
              st[11] = 0;
              st[12] = 0;
              st[13] = 0;
              break;
            }
            if (isHtmlSpace(data[i]) || c == '/') {
              i++;
              // An end tag with attributes: skip it with the quote-aware tag state.
              st[14] = 1;
              state = 5;
              sub = 0;
              break;
            }
            m = (c == '<') ? 1 : 0;
            i++;
            continue;
          }
          int expect;
          if (m == 0) expect = '<';
          else if (m == 1) expect = '/';
          else expect = rawNameByte(st, m - 2);
          if (c == expect) {
            m++;
            i++;
            continue;
          }
          m = (c == '<') ? 1 : 0;
          i++;
        }
        if (state == 6) {
          sub = m;
          break;
        }
        continue;
      }
    }
    st[1] = i;
    st[9] = state;
    st[10] = sub;
    return -1;
  }

  /**
   * v0.0.8: scans an HTML byte range for the release's own metadata URL and returns its tag.
   * Priority: {@code <link rel="canonical" href>}, then {@code <meta property="og:url">}
   * (or name), then {@code <meta name="twitter:url">} / {@code property}. Tag and attribute
   * names are case-insensitive, attributes may be in any order and quoted with " or ', and the
   * URL may be absolute, relative or contain HTML entities. Returns null when none of the three
   * carries a valid {@code /releases/tag/<tag>}.
   *
   * <p>v0.1.0 audit: HTML comments ({@code <!-- … -->}), declarations ({@code <!DOCTYPE …>}) and
   * processing instructions ({@code <?…?>}) are not elements — a commented-out canonical link or
   * a DOCTYPE URL no longer wins over the page's real canonical link. The element's closing '>'
   * is searched outside quoted attribute values ({@code title="a>b"}), and attributes are read
   * with a linear byte scanner instead of a backtracking regex (the old regex re-read a long
   * attribute body from every start position, which is quadratic on a hostile page).
   *
   * <p>v0.1.2 audit: comment ends follow the HTML5 tokenizer — the empty abrupt comments
   * {@code <!-->} and {@code <!--->} close immediately, and {@code --!>} also ends a comment
   * (it used to hide the real canonical link up to the end of the page). A CDATA section is
   * skipped to {@code ]]>}, a DOCTYPE only ends at a '>' outside quotes, and any other
   * {@code <!…} / {@code <?…} is a bogus comment ending at the first '>' (so a stray quote in
   * it can no longer swallow the canonical link that follows).
   */
  static String extractPriorityTag(byte[] data, int len) {
    String canonical = null;
    String og = null;
    String twitter = null;
    int i = 0;
    while (i < len) {
      if (data[i] != '<') {
        i++;
        continue;
      }
      if (isCommentStart(data, len, i)) {
        int end = indexOfCommentEnd(data, len, i + 4);
        if (end < 0) break; // an unclosed comment runs to the end of the document
        i = end;
        continue;
      }
      if (i + 1 < len && data[i + 1] == '!') {
        int end = indexOfDeclarationSkip(data, len, i);
        if (end < 0) break;
        i = end;
        continue;
      }
      if (i + 1 < len && data[i + 1] == '?') {
        int end = indexOfBogusEnd(data, len, i + 2);
        if (end < 0) break;
        i = end;
        continue;
      }
      if (i + 1 >= len) break; // a lone '<' at the end of the buffered data
      int b1 = data[i + 1] & 0xff;
      if (b1 == '/') {
        // v0.1.8: an end tag is not an element. HTML5 reads `</` + ASCII letter as an end tag
        // (skip it whole — a `<link>` spelled inside its attributes is just an attribute),
        // `</>` as nothing, and any other `</…` as a bogus comment up to the first '>'.
        if (i + 2 >= len) break;
        if (isAsciiLetter(data[i + 2])) {
          int tagEnd = findTagEnd(data, i + 2, len);
          if (tagEnd < 0) break;
          i = tagEnd + 1;
          continue;
        }
        if (data[i + 2] == '>') {
          i += 3;
          continue;
        }
        int end = indexOfBogusEnd(data, len, i + 2);
        if (end < 0) break;
        i = end;
        continue;
      }
      if (!isAsciiLetter(data[i + 1])) {
        // v0.1.8: HTML5 opens a tag only on `<` + ASCII letter. `<3 <link …>` is the text
        // "<3" followed by a real <link> element, so scanning resumes just after this '<'.
        i++;
        continue;
      }
      int nameStart = i + 1;
      int j = nameStart;
      // v0.1.8: an HTML5 tag name runs until whitespace, '/' or '>' and may contain '<', digits
      // and anything else: <link<link rel="canonical" …> is one tag named "link<link", not a
      // <link> element, and <link2 <link …> is a <link2> element. The WHOLE name range is read
      // and compared, so a fake link nested in a longer tag name can never beat the real one.
      while (j < len && !isHtmlSpace(data[j]) && data[j] != '/' && data[j] != '>') j++;
      if (j >= len) break; // incomplete tag at the end of the buffered data
      int nameLen = j - nameStart;
      boolean link = equalsAsciiIgnoreCase(data, nameStart, j, "link");
      boolean meta = equalsAsciiIgnoreCase(data, nameStart, j, "meta");
      int tagEnd = findTagEnd(data, j, len);
      if (tagEnd < 0) break; // incomplete tag at the end of the buffered data
      if (!link && !meta) {
        // v0.1.5: skip the whole element header (quote-aware) and, for raw-text elements such
        // as script/style/title/textarea, their content too. A fake <link rel='canonical'>
        // written inside another element's attribute value (div title="<link rel='canonical'
        // href='/releases/tag/v9.9.9'>") or inside a script string is text, not an element, so
        // it can no longer beat the page's real canonical link.
        i = tagEnd + 1;
        if (nameLen <= 9) {
          String tagName = asciiLowerName(data, nameStart, j);
          if (isRawTextName(tagName)) {
            int rawEnd = indexOfRawTextEnd(data, i, len, tagName);
            if (rawEnd < 0) break; // unclosed raw text runs to the end of the document
            i = rawEnd;
          }
        }
        continue;
      }
      if (link) {
        if (canonical == null && isCanonicalElement(data, j, tagEnd)) {
          String t = tagFromMetaUrl(elementAttr(data, j, tagEnd, "href"));
          if (t != null) canonical = t;
        }
      } else {
        String key = elementAttr(data, j, tagEnd, "property");
        if (key == null || key.trim().isEmpty()) key = elementAttr(data, j, tagEnd, "name");
        if (key != null) {
          String k = key.trim();
          if (og == null && asciiEqualsIgnoreCase(k, "og:url")) {
            String t = tagFromMetaUrl(elementAttr(data, j, tagEnd, "content"));
            if (t != null) og = t;
          } else if (twitter == null && asciiEqualsIgnoreCase(k, "twitter:url")) {
            String t = tagFromMetaUrl(elementAttr(data, j, tagEnd, "content"));
            if (t != null) twitter = t;
          }
        }
      }
      i = tagEnd + 1;
    }
    if (canonical != null) return canonical;
    if (og != null) return og;
    return twitter;
  }

  private static boolean isAsciiLetter(byte b) {
    int c = b & 0xff;
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
  }

  private static byte lowerAscii(byte b) {
    int c = b & 0xff;
    return (byte) ((c >= 'A' && c <= 'Z') ? c + 32 : c);
  }

  /**
   * v0.1.8: HTML5 whitespace is TAB (0x09), LF (0x0A), FF (0x0C), CR (0x0D) and space only —
   * the vertical tab (0x0B) is NOT a space character in the HTML5 tokenizer (`<link\vrel=…>` is
   * a tag named "link\vrel=…", never a <link>).
   */
  private static boolean isHtmlSpace(byte b) {
    int c = b & 0xff;
    return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f';
  }

  /** v0.1.8: the same HTML5 whitespace set for an already-decoded Java string (no VT, NBSP…). */
  private static boolean isHtmlSpaceChar(char c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f';
  }

  /**
   * v0.1.8: ASCII-only case-insensitive equality (A–Z / a–z). String.equalsIgnoreCase folds
   * Unicode per char: the Kelvin sign U+212A equals 'k', the Turkish dotless i U+0131 and the
   * dotted I U+0130 equal 'i', so `canonıcal` / `CANONİCAL` used to pass as the rel token
   * "canonical". HTML5 keyword matching is ASCII case-insensitive only.
   */
  static boolean asciiEqualsIgnoreCase(String a, String b) {
    if (a == null || b == null || a.length() != b.length()) return false;
    for (int i = 0; i < a.length(); i++) {
      char x = a.charAt(i);
      char y = b.charAt(i);
      if (x >= 'A' && x <= 'Z') x = (char) (x + 32);
      if (y >= 'A' && y <= 'Z') y = (char) (y + 32);
      if (x != y) return false;
    }
    return true;
  }

  /** v0.1.8: ASCII-lower-cased tag name from a byte range (ISO-8859-1 keeps 1:1 char mapping). */
  private static String asciiLowerName(byte[] data, int from, int to) {
    byte[] b = new byte[Math.max(0, to - from)];
    for (int k = 0; k < b.length; k++) b[k] = lowerAscii(data[from + k]);
    return new String(b, java.nio.charset.StandardCharsets.ISO_8859_1);
  }

  /** True when data[at..] is the start of an HTML comment ({@code <!--}). */
  private static boolean isCommentStart(byte[] data, int len, int at) {
    return at + 3 < len
        && data[at] == '<'
        && data[at + 1] == '!'
        && data[at + 2] == '-'
        && data[at + 3] == '-';
  }

  /**
   * v0.1.2: index just past the '>' that closes an HTML5 comment whose opener {@code <!--} ends
   * at {@code from - 4}, or -1 when the comment is still open at {@code len}.
   *
   * <p>States: 0 right after {@code <!--} (a '>' closes an abrupt empty comment, a '-' starts the
   * dash run); 1 right after {@code <!-- -} ('>' closes {@code <!--->}); 2 content; 3 one '-' in
   * content; 4 comment end state (two dashes seen: '>' / '--!>' close); 5 comment end bang state
   * (after {@code --!}). This is the same machine the incremental scanner uses in mode 1, so a
   * chunk boundary anywhere in a comment gives the same result as one whole-buffer pass.
   */
  private static int indexOfCommentEnd(byte[] data, int len, int from) {
    int i = Math.max(0, from);
    int cs = 0;
    while (i < len) {
      int c = data[i] & 0xff;
      if (cs == 0) {
        if (c == '-') {
          cs = 1;
        } else if (c == '>') {
          return i + 1;
        } else {
          cs = 2;
        }
      } else if (cs == 1) {
        if (c == '-') {
          cs = 4;
        } else if (c == '>') {
          return i + 1;
        } else {
          cs = 2;
        }
      } else if (cs == 2) {
        if (c == '-') cs = 3;
      } else if (cs == 3) {
        cs = (c == '-') ? 4 : 2;
      } else if (cs == 4) {
        if (c == '>') return i + 1;
        if (c == '!') cs = 5;
        else if (c != '-') cs = 2;
      } else {
        if (c == '>') return i + 1;
        cs = (c == '-') ? 3 : 2;
      }
      i++;
    }
    return -1;
  }

  /**
   * v0.1.2: index just past a non-element section that starts at {@code data[at] == '<'} with
   * {@code data[at + 1] == '!'}, or -1 when the section is incomplete at {@code len}.
   *
   * <ul>
   *   <li>{@code <!--} → an HTML5 comment (see {@link #indexOfCommentEnd}).
   *   <li>{@code <![CDATA[} → a CDATA section, skipped to {@code ]]>}.
   *   <li>{@code <!DOCTYPE} (ASCII case-insensitive, followed by whitespace or '>') → skipped to
   *       a '>' outside quotes.
   *   <li>anything else ({@code <!foo>}, {@code <![if IE]>}) → an HTML5 bogus comment ending at the
   *       first '>' (quotes are plain text there).
   * </ul>
   */
  private static int indexOfDeclarationSkip(byte[] data, int len, int at) {
    int from = at + 2;
    if (from >= len) return -1;
    int c2 = data[from] & 0xff;
    if (c2 == '-') {
      if (from + 1 >= len) return -1;
      if ((data[from + 1] & 0xff) == '-') return indexOfCommentEnd(data, len, from + 2);
      return indexOfBogusEnd(data, len, from);
    }
    int cdata = matchAscii(data, len, from, "[CDATA[", false);
    if (cdata == 1) return indexOfCdataEnd(data, len, from + 7);
    if (cdata < 0) return -1;
    int doctype = matchAscii(data, len, from, "doctype", true);
    if (doctype == 1) {
      int after = from + 7;
      if (after >= len) return -1;
      int next = data[after] & 0xff;
      if (next == '>' || isHtmlSpace((byte) next)) return findDeclarationEnd(data, after, len);
    } else if (doctype < 0) {
      return -1;
    }
    return indexOfBogusEnd(data, len, from);
  }

  /**
   * Compares {@code data[at..]} with {@code literal}: 1 = full match, 0 = mismatch, -1 = the
   * buffer ended while the bytes seen so far still matched (caller waits for the next chunk).
   */
  private static int matchAscii(byte[] data, int len, int at, String literal, boolean ignoreCase) {
    for (int k = 0; k < literal.length(); k++) {
      if (at + k >= len) return -1;
      int c = data[at + k] & 0xff;
      if (ignoreCase && c >= 'A' && c <= 'Z') c += 32;
      if (c != literal.charAt(k)) return 0;
    }
    return 1;
  }

  /** Index just past the first '>' at or after {@code from} (HTML5 bogus comment end), or -1. */
  private static int indexOfBogusEnd(byte[] data, int len, int from) {
    for (int i = Math.max(0, from); i < len; i++) {
      if (data[i] == '>') return i + 1;
    }
    return -1;
  }

  /** Index just past the {@code ]]>} closing a CDATA section searched from {@code from}, or -1. */
  private static int indexOfCdataEnd(byte[] data, int len, int from) {
    for (int i = Math.max(0, from); i + 2 < len; i++) {
      if (data[i] == ']' && data[i + 1] == ']' && data[i + 2] == '>') return i + 3;
    }
    return -1;
  }

  /**
   * Index just past the '>' that ends a DOCTYPE, skipping quoted text, or -1 when it is not
   * complete yet. (Only DOCTYPE is quote-aware: its public/system identifiers may hold '>'.)
   */
  private static int findDeclarationEnd(byte[] data, int from, int len) {
    int quote = 0;
    for (int i = Math.max(0, from); i < len; i++) {
      int c = data[i] & 0xff;
      if (quote != 0) {
        if (c == quote) quote = 0;
      } else if (c == '"' || c == '\'') {
        quote = c;
      } else if (c == '>') {
        return i + 1;
      }
    }
    return -1;
  }

  /** Index of the closing '>' of a tag, skipping quoted attribute values, or -1 if cut off. */
  private static int findTagEnd(byte[] data, int from, int len) {
    int i = Math.max(0, from);
    while (i < len) {
      int c = data[i] & 0xff;
      if (c == '>') return i;
      if (isHtmlSpace(data[i]) || c == '/' || c == '=') {
        i++;
        continue;
      }
      // Attribute name: runs until whitespace, '=', '/' or '>'.
      while (i < len) {
        c = data[i] & 0xff;
        if (c == '=' || c == '/' || c == '>' || isHtmlSpace(data[i])) break;
        i++;
      }
      while (i < len && isHtmlSpace(data[i])) i++;
      if (i < len && data[i] == '=') {
        i++; // '='
        while (i < len && isHtmlSpace(data[i])) i++;
        if (i >= len) return -1;
        int q = data[i] & 0xff;
        if (q == '"' || q == '\'') {
          // Quoted value: '>' inside it is plain text.
          i++;
          while (i < len && (data[i] & 0xff) != q) i++;
          if (i >= len) return -1;
          i++;
        } else if (q != '>') {
          // Unquoted value (v0.1.5): ends at whitespace or '>'; a quote character here is an
          // ordinary value byte, not the start of a quoted string (HTML5 attribute value
          // unquoted state), so <link rel=canonical href=/releases/tag/x data-a=a'b> ends
          // at the real '>' just like a browser reads it.
          while (i < len && !isHtmlSpace(data[i]) && data[i] != '>') i++;
        }
      }
    }
    return -1;
  }

  /**
   * v0.1.5: true when the <link> element header {@code data[from, tagEnd)} carries a rel
   * attribute whose whitespace-separated token list contains "canonical". Attributes are read
   * with the quote-aware HTML5 attribute parser ({@link #elementAttr}), so a rel='canonical'
   * spelled inside another attribute's value (title="rel='canonical'") is never mistaken for
   * the element's own rel, and the first rel attribute wins like in HTML5.
   */
  static boolean isCanonicalElement(byte[] data, int from, int tagEnd) {
    if (data == null || from < 0 || tagEnd < from || tagEnd > data.length) return false;
    String rel = elementAttr(data, from, tagEnd, "rel");
    return rel != null && hasRelToken(rel, "canonical");
  }

  /**
   * v0.1.5: index just past the end tag that closes a raw-text element whose content starts at
   * {@code from}, or -1 when it is not closed inside {@code data[..len)}. The end tag name is
   * matched ASCII case-insensitively and must be followed by '>', whitespace or '/' — so
   * {@code </scriptx>} inside a script string does not end the element.
   */
  private static int indexOfRawTextEnd(byte[] data, int from, int len, String tagName) {
    int n = tagName.length();
    for (int i = Math.max(0, from); i + 2 + n <= len; i++) {
      if (data[i] != '<' || data[i + 1] != '/') continue;
      if (!equalsAsciiIgnoreCase(data, i + 2, i + 2 + n, tagName)) continue;
      int k = i + 2 + n;
      if (k >= len) return -1; // the delimiter has not arrived yet
      byte b = data[k];
      if (b != '>' && !isHtmlSpace(b) && b != '/') continue;
      int end = findTagEnd(data, k, len);
      return end < 0 ? -1 : end + 1;
    }
    return -1;
  }

  /**
   * v0.1.0: value of attribute {@code name} in the element header bytes [start, end) (inside the
   * {@code < … >} brackets), or null when the attribute is absent. One linear pass over the
   * bytes (no regex backtracking); attribute names are matched ASCII case-insensitively; quoted
   * ("…" / '…') and unquoted values are supported, and HTML character references are decoded.
   */
  private static String elementAttr(byte[] data, int start, int end, String name) {
    int i = start;
    while (i < end) {
      int before = i;
      while (i < end && isHtmlSpace(data[i])) i++;
      if (i >= end) break;
      int nameStart = i;
      while (i < end
          && data[i] != '='
          && !isHtmlSpace(data[i])
          && data[i] != '/'
          && data[i] != '>') {
        i++;
      }
      int nameEnd = i;
      while (i < end && isHtmlSpace(data[i])) i++;
      if (i >= end || data[i] != '=') {
        if (i == before) i++;
        continue;
      }
      i++; // '='
      while (i < end && isHtmlSpace(data[i])) i++;
      if (i >= end) break;
      int valStart;
      int valEnd;
      int quote = data[i] & 0xff;
      if (quote == '"' || quote == '\'') {
        i++;
        valStart = i;
        while (i < end && (data[i] & 0xff) != quote) i++;
        valEnd = i;
        if (i < end) i++;
      } else {
        valStart = i;
        while (i < end && !isHtmlSpace(data[i]) && data[i] != '>') i++;
        valEnd = i;
      }
      if (nameEnd - nameStart == name.length()
          && equalsAsciiIgnoreCase(data, nameStart, nameEnd, name)) {
        String raw = new String(data, valStart, valEnd - valStart,
            java.nio.charset.StandardCharsets.ISO_8859_1);
        return decodeHtmlEntities(raw);
      }
      if (i == before) i++;
    }
    return null;
  }

  private static boolean equalsAsciiIgnoreCase(byte[] data, int from, int to, String name) {
    if (to - from != name.length()) return false;
    for (int i = 0; i < name.length(); i++) {
      int c = data[from + i] & 0xff;
      if (c >= 'A' && c <= 'Z') c += 32;
      if (c != name.charAt(i)) return false;
    }
    return true;
  }

  /**
   * v0.1.8: splits the rel value on HTML5 whitespace only and compares each token with ASCII
   * case folding. Before, rel.trim().split(...) + String.equalsIgnoreCase accepted a control
   * byte at either end (String.trim strips every char <= U+0020, vertical tab included, so
   * "canonical\v" became "canonical") and Unicode case folds (dotless i U+0131 / dotted I
   * U+0130 → i, Kelvin sign → k). HTML5 splits rel on ASCII whitespace and matches ASCII only.
   */
  private static boolean hasRelToken(String rel, String token) {
    if (rel == null) return false;
    int i = 0;
    int n = rel.length();
    while (i < n) {
      while (i < n && isHtmlSpaceChar(rel.charAt(i))) i++;
      int start = i;
      while (i < n && !isHtmlSpaceChar(rel.charAt(i))) i++;
      if (i > start && asciiEqualsIgnoreCase(rel.substring(start, i), token)) return true;
    }
    return false;
  }

  /** Tag of a metadata URL value (absolute, relative or entity-encoded), or null. */
  private static String tagFromMetaUrl(String value) {
    if (value == null) return null;
    String v = decodeHtmlEntities(value).trim();
    if (v.isEmpty()) return null;
    // v0.1.20: a protocol-relative "//host/..." metadata URL is never a page-local link (it would
    // smuggle another host's /releases/tag/<tag> into the canonical/og scan). Refuse it.
    if (v.startsWith("//")) return null;
    String candidate;
    if (v.startsWith("/")) {
      candidate = v;
    } else if (v.indexOf("://") >= 0
        || v.regionMatches(true, 0, "http:", 0, 5)
        || v.regionMatches(true, 0, "https:", 0, 6)) {
      // v0.1.21 audit: an absolute metadata URL must be THIS repository's https github.com
      // release tag (the v0.1.20 tag Location rule applied to the HTML head scan too). Before,
      // https://github.com/Other/Repo/releases/tag/v9.9.9 or another host's /releases/tag/ was
      // trusted as the latest tag.
      return isAllowedTagLocation(v) ? tagFromReleaseLocation(v) : null;
    } else {
      candidate = "/" + v;
    }
    // v0.1.21 audit: a relative link must be the page-local /releases/tag/<tag> or THIS
    // repository's /WaraGe/PadRemote/releases/tag/<tag>; any other path is refused.
    String path = candidate;
    int cut = path.length();
    for (char stop : new char[] {'?', '#'}) {
      int k = path.indexOf(stop);
      if (k >= 0 && k < cut) cut = k;
    }
    path = path.substring(0, cut);
    if (!hasSafePath(path)) return null;
    if (!path.startsWith("/releases/tag/") && !path.startsWith("/" + REPO + "/releases/tag/")) {
      return null;
    }
    return tagFromReleaseLocation(path);
  }

  /** Decodes the handful of HTML character references a URL attribute can carry. */
  private static String decodeHtmlEntities(String s) {
    if (s.indexOf('&') < 0) return s;
    StringBuilder out = new StringBuilder(s.length());
    int i = 0;
    while (i < s.length()) {
      char ch = s.charAt(i);
      if (ch != '&') {
        out.append(ch);
        i++;
        continue;
      }
      int semi = s.indexOf(';', i + 1);
      if (semi > i + 1 && semi - i <= 10) {
        String ref = s.substring(i + 1, semi);
        String rep = null;
        if (asciiEqualsIgnoreCase(ref, "amp")) rep = "&";
        else if (asciiEqualsIgnoreCase(ref, "quot")) rep = "\"";
        else if (asciiEqualsIgnoreCase(ref, "apos") || ref.equals("#39")) rep = "'";
        else if (asciiEqualsIgnoreCase(ref, "lt")) rep = "<";
        else if (asciiEqualsIgnoreCase(ref, "gt")) rep = ">";
        else if (ref.startsWith("#x") || ref.startsWith("#X")) {
          // v0.1.0: only plain hex digits (no sign, no non-ASCII digits).
          String digits = ref.substring(2);
          if (digits.length() > 0 && digits.length() <= 6 && allHexDigits(digits)) {
            rep = numericReference(Integer.parseInt(digits, 16));
          }
        } else if (ref.startsWith("#")) {
          String digits = ref.substring(1);
          if (digits.length() > 0 && digits.length() <= 7 && allAsciiDigits(digits)) {
            rep = numericReference(Integer.parseInt(digits, 10));
          }
        }
        if (rep != null) {
          out.append(rep);
          i = semi + 1;
          continue;
        }
      }
      out.append(ch);
      i++;
    }
    return out.toString();
  }

  /**
   * v0.1.6: the character an HTML5 numeric character reference stands for. U+0000, a surrogate
   * (U+D800..U+DFFF) and anything past U+10FFFF become U+FFFD (a lone surrogate is not a
   * character and used to leak into tag comparisons); the C1 range 0x80..0x9F maps through
   * windows-1252 exactly like a browser reading a UTF-8 document.
   */
  private static String numericReference(int cp) {
    if (cp == 0 || (cp >= 0xD800 && cp <= 0xDFFF) || cp > 0x10FFFF) return "\uFFFD";
    if (cp >= 0x80 && cp <= 0x9F) return new String(Character.toChars(CP1252_C1[cp - 0x80]));
    return new String(Character.toChars(cp));
  }

  /** windows-1252 replacements for U+0080..U+009F (HTML5 numeric character reference table). */
  private static final int[] CP1252_C1 = {
    0x20AC, 0x0081, 0x201A, 0x0192, 0x201E, 0x2026, 0x2020, 0x2021,
    0x02C6, 0x2030, 0x0160, 0x2039, 0x0152, 0x008D, 0x017D, 0x008F,
    0x0090, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2013, 0x2014,
    0x02DC, 0x2122, 0x0161, 0x203A, 0x0153, 0x009D, 0x017E, 0x0178
  };

  private static boolean allHexDigits(String s) {
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
      if (!hex) return false;
    }
    return true;
  }

  private static boolean allAsciiDigits(String s) {
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c < '0' || c > '9') return false;
    }
    return true;
  }

  /**
   * Scans buffered bytes for a complete {@code /releases/tag/<tag>} candidate (v0.0.6, v0.0.7).
   *
   * <p>v0.1.0 audit: HTML comments ({@code <!-- … -->}) and declarations / processing
   * instructions ({@code <!DOCTYPE …>}, {@code <?…?>}) are skipped, so a commented-out link
   * {@code <!-- <a href="/releases/tag/v0.0.1"> -->} no longer becomes the fallback tag when
   * the page has no canonical element. Every byte is visited a bounded number of times: the
   * next '<' is searched from the last position, the marker search is bounded by it, and an
   * open tag run resumes at {@code st[1]}.
   *
   * <p>v0.1.2 audit: the skip modes are resumable byte-by-byte states stored in {@code st[2]}
   * (mode) and {@code st[3]} (sub-state), so any chunk cut gives the same answer as one pass:
   * <ul>
   *   <li>mode 1 — HTML5 comment: abrupt {@code <!-->} / {@code <!--->} close immediately,
   *       {@code -->} and {@code --!>} close, {@code <!--!>} does not (sub-states 0 start,
   *       1 start dash, 2 content, 3 one dash, 4 end, 5 end bang);
   *   <li>mode 2 — bogus comment ({@code <?…}, {@code <!foo>}): ends at the first '>', quotes are
   *       plain text as in the HTML5 tokenizer;
   *   <li>mode 3 — DOCTYPE: ends at a '>' outside quotes (sub-state = open quote byte or 0);
   *   <li>mode 4 — CDATA section: ends at {@code ]]>} (sub-state = number of trailing ']' 0..2).
   * </ul>
   */
  private static String scanHtmlTagBytes(byte[] data, int len, int[] st, boolean eof) {
    final int markerLen = RELEASE_TAG_MARKER.length;
    if (st.length < 4) st = java.util.Arrays.copyOf(st, 4);
    int mode = st[2];
    while (true) {
      if (mode == 1) {
        // HTML5 comment (see indexOfCommentEnd for the same state machine in one pass).
        int i = st[0];
        int cs = st[3];
        while (i < len) {
          int c = data[i] & 0xff;
          if (cs == 0) {
            if (c == '-') cs = 1;
            else if (c == '>') {
              i++;
              st[0] = i;
              st[1] = -1;
              st[2] = 0;
              st[3] = 0;
              mode = 0;
              break;
            } else cs = 2;
          } else if (cs == 1) {
            if (c == '-') cs = 4;
            else if (c == '>') {
              i++;
              st[0] = i;
              st[1] = -1;
              st[2] = 0;
              st[3] = 0;
              mode = 0;
              break;
            } else cs = 2;
          } else if (cs == 2) {
            if (c == '-') cs = 3;
          } else if (cs == 3) {
            cs = (c == '-') ? 4 : 2;
          } else if (cs == 4) {
            if (c == '>') {
              i++;
              st[0] = i;
              st[1] = -1;
              st[2] = 0;
              st[3] = 0;
              mode = 0;
              break;
            }
            if (c == '!') cs = 5;
            else if (c != '-') cs = 2;
          } else {
            if (c == '>') {
              i++;
              st[0] = i;
              st[1] = -1;
              st[2] = 0;
              st[3] = 0;
              mode = 0;
              break;
            }
            cs = (c == '-') ? 3 : 2;
          }
          i++;
        }
        if (mode == 1) {
          st[0] = i;
          st[1] = -1;
          st[2] = 1;
          st[3] = cs;
          return null;
        }
        continue;
      }
      if (mode == 2) {
        // Bogus comment / processing instruction: the HTML5 tokenizer ends it at the first '>'.
        int i = st[0];
        while (i < len && data[i] != '>') i++;
        if (i >= len) {
          st[0] = len;
          st[1] = -1;
          st[2] = 2;
          st[3] = 0;
          return null;
        }
        st[0] = i + 1;
        st[1] = -1;
        st[2] = 0;
        st[3] = 0;
        mode = 0;
        continue;
      }
      if (mode == 3) {
        // DOCTYPE: its quoted public/system identifiers may contain '>'.
        int i = st[0];
        int quote = st[3];
        boolean closed = false;
        while (i < len) {
          int c = data[i] & 0xff;
          if (quote != 0) {
            if (c == quote) quote = 0;
          } else if (c == '"' || c == '\'') {
            quote = c;
          } else if (c == '>') {
            i++;
            closed = true;
            break;
          }
          i++;
        }
        if (!closed) {
          st[0] = i;
          st[1] = -1;
          st[2] = 3;
          st[3] = quote;
          return null;
        }
        st[0] = i;
        st[1] = -1;
        st[2] = 0;
        st[3] = 0;
        mode = 0;
        continue;
      }
      if (mode == 4) {
        // CDATA section: skipped up to and including "]]>".
        int i = st[0];
        int brackets = st[3];
        boolean closed = false;
        while (i < len) {
          int c = data[i] & 0xff;
          if (c == ']') {
            if (brackets < 2) brackets++;
          } else if (c == '>' && brackets == 2) {
            i++;
            closed = true;
            break;
          } else {
            brackets = 0;
          }
          i++;
        }
        if (!closed) {
          st[0] = i;
          st[1] = -1;
          st[2] = 4;
          st[3] = brackets;
          return null;
        }
        st[0] = i;
        st[1] = -1;
        st[2] = 0;
        st[3] = 0;
        mode = 0;
        continue;
      }
      if (mode == 5) {
        // Element tag header (v0.1.6): a quote-aware scan of the tag's attributes. A `<!--`,
        // `<![CDATA[`, `<!DOCTYPE` or `<?` sequence spelled inside a quoted attribute value
        // (e.g. <div title="<!--">) is text in HTML5, not markup, so it no longer opens a
        // comment / CDATA section that swallowed the real /releases/tag/ link after the tag.
        // The tag still ends at the first '>' outside a quoted value, and a marker inside an
        // attribute value (href="…/releases/tag/…") is still read. st[3] holds the open quote
        // byte (0, '"' or '\'') and, in bit 8, whether a quote may open the next value (just
        // after '='); an unquoted value's quote character is an ordinary byte, as in HTML5.
        // The state is resumable across every chunk cut.
        int quote = st[3] & 0xff;
        int valStart = (st[3] >>> 8) & 1;
        int i = st[0];
        if (st[1] >= 0) {
          // Continue a marker run that touched the previous buffer end.
          int start = i + markerLen;
          int p = st[1];
          while (p < len && isTagByte(data[p])) p++;
          if (p == len && !eof) {
            st[1] = p;
            return null;
          }
          String done = finishTagRun(data, start, p, len);
          if (done != null) return done;
          i = Math.max(start, p);
          if (quote == 0) valStart = 0;
          st[1] = -1;
        }
        boolean leave = false;
        while (i < len) {
          int c = data[i] & 0xff;
          if (c == '/') {
            int m = 0;
            while (m < markerLen && i + m < len && data[i + m] == RELEASE_TAG_MARKER[m]) m++;
            if (m == markerLen) {
              int start = i + markerLen;
              int p = start;
              while (p < len && isTagByte(data[p])) p++;
              if (p == len && !eof) {
                // The run reaches the buffer end: wait for the next chunk.
                st[0] = i;
                st[1] = p;
                st[2] = 5;
                st[3] = quote | (valStart << 8);
                return null;
              }
              String done = finishTagRun(data, start, p, len);
              if (done != null) return done;
              i = Math.max(start, p);
              if (quote == 0) valStart = 0;
              continue;
            }
            if (m > 0 && i + m >= len && !eof) {
              // A marker split across the chunk boundary: wait for the rest.
              st[0] = i;
              st[1] = -1;
              st[2] = 5;
              st[3] = quote | (valStart << 8);
              return null;
            }
            i++;
            continue;
          }
          if (quote != 0) {
            if (c == quote) quote = 0;
            i++;
            continue;
          }
          if (c == '>') {
            i++;
            leave = true;
            break;
          }
          if (c == '=') {
            valStart = 1;
            i++;
            continue;
          }
          if (c == '"' || c == '\'') {
            if (valStart == 1) {
              quote = c;
              valStart = 0;
            }
            i++;
            continue;
          }
          if (!isHtmlSpace((byte) c)) valStart = 0;
          i++;
        }
        st[0] = i;
        st[1] = -1;
        if (!leave) {
          st[2] = 5;
          st[3] = quote | (valStart << 8);
          return null;
        }
        st[2] = 0;
        st[3] = 0;
        mode = 0;
        continue;
      }
      if (st[1] >= 0) {
        // Continue the tag run that touched the previous buffer end (no rescan).
        int at = st[0];
        int start = at + markerLen;
        int p = st[1];
        while (p < len && isTagByte(data[p])) p++;
        if (p == len && !eof) {
          st[1] = p;
          st[2] = 0;
          return null;
        }
        String done = finishTagRun(data, start, p, len);
        if (done != null) return done;
        st[0] = Math.max(start, p);
        st[1] = -1;
        st[2] = 0;
        continue;
      }
      int lt = indexOfLt(data, len, st[0]);
      int at = indexOfMarker(data, len, st[0], lt < 0 ? len : lt);
      if (at < 0) {
        if (lt < 0) {
          st[0] = Math.max(st[0], len - (markerLen - 1));
          st[1] = -1;
          st[2] = 0;
          return null;
        }
        if (lt + 1 >= len) {
          // A lone '<' at the very end: wait for the next chunk to tell what it starts.
          st[0] = eof ? len : lt;
          st[1] = -1;
          st[2] = 0;
          return null;
        }
        int b1 = data[lt + 1] & 0xff;
        if (b1 == '!') {
          if (lt + 2 >= len) {
            st[0] = eof ? len : lt;
            st[1] = -1;
            st[2] = 0;
            return null;
          }
          int b2 = data[lt + 2] & 0xff;
          if (b2 == '-') {
            if (lt + 3 >= len) {
              st[0] = eof ? len : lt;
              st[1] = -1;
              st[2] = 0;
              return null;
            }
            if ((data[lt + 3] & 0xff) == '-') {
              st[0] = lt + 4;
              st[1] = -1;
              st[2] = 1;
              st[3] = 0;
              mode = 1;
              continue;
            }
            st[0] = lt + 2;
            st[1] = -1;
            st[2] = 2;
            st[3] = 0;
            mode = 2;
            continue;
          }
          if (b2 == '[') {
            int r = matchAscii(data, len, lt + 2, "[CDATA[", false);
            if (r == 1) {
              st[0] = lt + 9;
              st[1] = -1;
              st[2] = 4;
              st[3] = 0;
              mode = 4;
              continue;
            }
            if (r < 0) {
              // Not enough bytes yet to tell "<![CDATA[" from another bogus comment.
              st[0] = eof ? len : lt;
              st[1] = -1;
              st[2] = 0;
              return null;
            }
          } else {
            int r = matchAscii(data, len, lt + 2, "doctype", true);
            if (r == 1) {
              if (lt + 9 >= len) {
                // The keyword matched but the delimiter after it has not arrived yet.
                st[0] = eof ? len : lt;
                st[1] = -1;
                st[2] = 0;
                return null;
              }
              int next = data[lt + 9] & 0xff;
              if (next == '>' || isHtmlSpace((byte) next)) {
                st[0] = lt + 9;
                st[1] = -1;
                st[2] = 3;
                st[3] = 0;
                mode = 3;
                continue;
              }
            } else if (r < 0) {
              st[0] = eof ? len : lt;
              st[1] = -1;
              st[2] = 0;
              return null;
            }
          }
          st[0] = lt + 2;
          st[1] = -1;
          st[2] = 2;
          st[3] = 0;
          mode = 2;
          continue;
        }
        if (b1 == '?') {
          st[0] = lt + 2;
          st[1] = -1;
          st[2] = 2;
          st[3] = 0;
          mode = 2;
          continue;
        }
        // v0.1.6: an ordinary start/end tag enters mode 5, which skips the tag header
        // quote-aware (a comment/CDATA opener inside a quoted attribute value is text) while
        // still reading a marker inside an attribute value (href="…/releases/tag/…").
        // v0.1.8: HTML5 end-tag open state — `</` + ASCII letter is an end tag (mode 5), `</>`
        // emits nothing, and any other `</…` is a bogus comment that runs to the first '>'.
        // The old code treated `</3 <a href="/releases/tag/v9">` as text and picked the link
        // out of what a browser reads as one comment.
        if (b1 == '/') {
          if (lt + 2 >= len) {
            if (!eof) {
              st[0] = lt;
              st[1] = -1;
              st[2] = 0;
              return null;
            }
            st[0] = len;
            st[1] = -1;
            st[2] = 0;
            return null;
          }
          int b2 = data[lt + 2] & 0xff;
          if (b2 == '>') {
            st[0] = lt + 3;
            st[1] = -1;
            st[2] = 0;
            continue;
          }
          if (isAsciiLetter(data[lt + 2])) {
            st[0] = lt + 1;
            st[1] = -1;
            st[2] = 5;
            st[3] = 0;
            mode = 5;
            continue;
          }
          st[0] = lt + 2;
          st[1] = -1;
          st[2] = 2;
          st[3] = 0;
          mode = 2;
          continue;
        }
        if (isAsciiLetter((byte) b1)) {
          st[0] = lt + 1;
          st[1] = -1;
          st[2] = 5;
          st[3] = 0;
          mode = 5;
          continue;
        }
        st[0] = lt + 1;
        st[1] = -1;
        st[2] = 0;
        continue;
      }
      int start = at + markerLen;
      int p = start;
      while (p < len && isTagByte(data[p])) p++;
      if (p == len && !eof) {
        st[0] = at;
        st[1] = p;
        st[2] = 0;
        return null;
      }
      String done = finishTagRun(data, start, p, len);
      if (done != null) return done;
      st[0] = Math.max(start, p);
      st[1] = -1;
      st[2] = 0;
    }
  }

  /** The complete tag of the character run data[start..p) when it is valid and delimited. */
  private static String finishTagRun(byte[] data, int start, int p, int len) {
    if (p <= start) return null;
    boolean delimiter = p == len || isTagDelimiter(data[p]);
    if (!delimiter) return null;
    // v0.1.20: a protocol-relative "//host/..." link never points at this page's release — skip
    // it so a canonical/og/link like //evil.example/WaraGe/PadRemote/releases/tag/v9.9.9 is
    // not taken as the latest tag.
    // v0.1.21 audit: the URL prefix before /releases/tag/ must be empty (page-local), this
    // repository's relative path (/WaraGe/PadRemote) or its https github.com URL. Before, an
    // absolute link to another repository or host (https://evil.example/x/releases/tag/v9)
    // passed the //-only check and was trusted as the latest tag.
    if (!isAllowedTagUrlPrefix(data, start - RELEASE_TAG_MARKER.length)) return null;
    String tag = new String(data, start, p - start, java.nio.charset.StandardCharsets.US_ASCII);
    if (tagFromReleaseLocation("https://github.com/x/releases/tag/" + tag) == null) return null;
    return tag;
  }

  /**
   * v0.1.21: true when the URL-like run ending just before {@code markerStart} is a page-local
   * {@code /releases/tag/...} link, this repository's relative {@code /WaraGe/PadRemote} path or
   * its {@code https://github.com/WaraGe/PadRemote} URL — never {@code //host}, another
   * repository, plain http or another host.
   */
  private static boolean isAllowedTagUrlPrefix(byte[] data, int markerStart) {
    if (data == null || markerStart < 0) return false;
    if (markerStart == 0) return true;
    int k = markerStart;
    int min = Math.max(0, k - 512);
    while (k > min && isUrlRunByte(data[k - 1])) k--;
    if (k + 1 < markerStart && data[k] == '/' && data[k + 1] == '/') return false;
    int prefixLen = markerStart - k;
    if (prefixLen <= 0) return true;
    if (k + prefixLen > data.length) return false;
    String prefix = new String(data, k, prefixLen, java.nio.charset.StandardCharsets.US_ASCII);
    if (prefix.equals("/" + REPO)
        || prefix.startsWith("/" + REPO + "/")
        || prefix.equals("https://github.com/" + REPO)
        || prefix.startsWith("https://github.com/" + REPO + "/")) {
      return true;
    }
    // A bare relative segment with no path separator, scheme or dot ("foo/releases/tag/v1" on a
    // page at /WaraGe/PadRemote/releases/latest) resolves inside this repository's path, so it is
    // not another repository or host; a prefix containing '/', ':' or '.' (another repo/host,
    // //host, scheme, dot segment) is refused.
    for (int i = 0; i < prefix.length(); i++) {
      char c = prefix.charAt(i);
      if (c == '/' || c == ':' || c == '.') return false;
    }
    return true;
  }

  private static boolean isUrlRunByte(byte b) {
    int c = b & 0xff;
    if (c <= 0x20 || c >= 0x7f) return false;
    return c != '"' && c != '\'' && c != '<' && c != '>' && c != '(' && c != ')' && c != '=' && c != '\\';
  }

  private static int indexOfLt(byte[] data, int len, int from) {
    for (int i = Math.max(0, from); i < len; i++) {
      if (data[i] == '<') return i;
    }
    return -1;
  }

  /** Index of the next marker that starts before {@code limit} (and ends by it), or -1. */
  private static int indexOfMarker(byte[] data, int len, int from, int limit) {
    int m = RELEASE_TAG_MARKER.length;
    int last = Math.min(len, limit) - m;
    for (int i = Math.max(0, from); i <= last; i++) {
      int k = 0;
      while (k < m && data[i + k] == RELEASE_TAG_MARKER[k]) k++;
      if (k == m) return i;
    }
    return -1;
  }

  private static boolean isTagByte(byte b) {
    int c = b & 0xff;
    return (c >= 'a' && c <= 'z')
        || (c >= 'A' && c <= 'Z')
        || (c >= '0' && c <= '9')
        || c == '.'
        || c == '_'
        || c == '-'
        || c == '+';
  }

  private static boolean isTagDelimiter(byte b) {
    int c = b & 0xff;
    return c == '"'
        || c == '\''
        || c == '<'
        || c == '>'
        || c == ')'
        || c == '?'
        || c == '#'
        || c == '/'
        || c == '&'
        || c == ' '
        || c == '\t'
        || c == '\n'
        || c == '\r'
        || c == '\f';
  }

  /**
   * Builds a {@link ReleaseInfo} from just a tag using the repository's asset naming rule:
   * {@code .../releases/download/<tag>/PadRemote-<version>.apk} plus its {@code .sha256}. Release
   * notes and the API digest are unavailable on this path (empty / null); the .sha256 asset is
   * still downloaded and checked before installing.
   */
  public static ReleaseInfo fallbackRelease(String tag) {
    if (tag == null || tag.trim().isEmpty()) return null;
    String t = tag.trim();
    // v0.1.30 cross-patch (PadFont v1.3.6 · PadCTS v1.3.8 · PayCal v0.5.2): the fallback
    // release must produce exactly the URLs the download policy accepts. Only the canonical
    // lower-case v<version> tag is accepted now ("0.1.30" without v, "V0.1.30" or "vv0.1.30"
    // are refused), the same rule releaseDownloadPath and the release page URL follow.
    if (!canonicalReleaseTag(t)) return null;
    String version = normalizeVersion(t);
    if (version.isEmpty()) return null;
    String apkName = apkFileName(version);
    String base = RELEASES_DOWNLOAD_BASE + t + "/";
    List<Asset> assets = new ArrayList<>();
    assets.add(new Asset(apkName, base + apkName, 0L, null));
    assets.add(new Asset(apkName + ".sha256", base + apkName + ".sha256", 0L, null));
    return new ReleaseInfo(
        t,
        version,
        "PadRemote " + t,
        "",
        RELEASES_TAG_BASE + t,
        Collections.unmodifiableList(assets),
        false,
        false);
  }

  /**
   * v0.1.30 (SmoothOS v0.4.5 · PayCal v0.5.0 cross-patch): whether the update card's saved
   * expand states (notes_open / sha_open) must be cleared — when the latest release is not
   * newer than the installed app, or when the latest version changed to a different one (a
   * stale open state of an older release must not carry over to the next one).
   */
  public static boolean resetUpdateToggles(String oldVersion, String newVersion, boolean newer) {
    if (!newer) return true;
    if (oldVersion == null || newVersion == null) return true;
    return !oldVersion.equals(newVersion);
  }

  /**
   * v0.1.30 (NextStop v0.1.30 · PadCTS v1.3.6 · PadFont v1.3.5 cross-patch): which remembered
   * expand/collapse toggles on the update card belong to an outdated state and must be cleared.
   *
   * <ul>
   *   <li>{@code clearNotesOpen} — the release-notes expansion ({@code update_notes_open}) belongs
   *       to one version: cleared when there is no newer release, the newer version changed, or
   *       its notes are short (not collapsible).</li>
   *   <li>{@code notesVersion} — the version marker ({@code update_notes_version}) to keep; ""
   *       means remove it.</li>
   *   <li>{@code clearShaOpen} — the pending-SHA expansion ({@code update_sha_open}) belongs to one
   *       pending APK file: cleared when there is no usable pending SHA or the pending file
   *       changed.</li>
   *   <li>{@code shaApk} — the pending-file marker ({@code update_sha_apk}) to keep; "" means
   *       remove it.</li>
   * </ul>
   */
  public static final class ToggleHygiene {
    public final boolean clearNotesOpen;
    public final String notesVersion;
    public final boolean clearShaOpen;
    public final String shaApk;

    ToggleHygiene(boolean clearNotesOpen, String notesVersion, boolean clearShaOpen, String shaApk) {
      this.clearNotesOpen = clearNotesOpen;
      this.notesVersion = notesVersion == null ? "" : notesVersion;
      this.clearShaOpen = clearShaOpen;
      this.shaApk = shaApk == null ? "" : shaApk;
    }
  }

  /**
   * v0.1.30: decides which update-card expansion prefs must be cleared when the newer version or
   * the pending APK changed (or disappeared). Pure so the JVM tests pin every transition.
   */
  public static ToggleHygiene toggleHygiene(
      boolean hasNewerRelease, String latestVersion, boolean notesCollapsible,
      String pendingApk, boolean hasPendingSha,
      String notesVersionStored, String shaApkStored) {
    String latest = latestVersion == null ? "" : latestVersion.trim();
    String pending = pendingApk == null ? "" : pendingApk.trim();
    String storedNotesVer = notesVersionStored == null ? "" : notesVersionStored.trim();
    String storedShaApk = shaApkStored == null ? "" : shaApkStored.trim();
    boolean clearNotes;
    String notesVersion;
    if (!hasNewerRelease || latest.isEmpty()) {
      clearNotes = true;
      notesVersion = "";
    } else if (!latest.equals(storedNotesVer)) {
      clearNotes = true;
      notesVersion = latest;
    } else if (!notesCollapsible) {
      clearNotes = true;
      notesVersion = latest;
    } else {
      clearNotes = false;
      notesVersion = latest;
    }
    boolean clearSha;
    String shaApk;
    if (pending.isEmpty() || !hasPendingSha) {
      clearSha = true;
      shaApk = "";
    } else if (!pending.equals(storedShaApk)) {
      clearSha = true;
      shaApk = pending;
    } else {
      clearSha = false;
      shaApk = pending;
    }
    return new ToggleHygiene(clearNotes, notesVersion, clearSha, shaApk);
  }

  public static boolean isSha256Hex(String s) {
    if (s == null || s.length() != 64) return false;
    for (int i = 0; i < 64; i++) {
      char c = s.charAt(i);
      boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
      if (!hex) return false;
    }
    return true;
  }

  /**
   * v0.1.21 (PadCTS v1.3.2 cross-patch): short signing-certificate fingerprint for the update
   * card — the first 8 hex characters, an ellipsis and the last 6 hex characters of a SHA-256
   * (e.g. "f6f996bc…9d19d2"). Anything that is not a 64-hex digest returns "".
   */
  public static String shortFingerprint(String sha256) {
    if (!isSha256Hex(sha256)) return "";
    String s = sha256.toLowerCase(Locale.ROOT);
    return s.substring(0, 8) + "\u2026" + s.substring(s.length() - 6);
  }

  /** v0.1.39 (PadCTS v1.3.19 · PayCal v0.6.3 parity): pending-APK signer comparison states. */
  public static final int SIGNER_UNKNOWN = 0;
  public static final int SIGNER_MATCH = 1;
  public static final int SIGNER_MISMATCH = 2;

  /** Lang key of the signer comparison state — 일치 / 불일치 / 확인 불가 (v0.1.39). */
  public static String signerSummaryKey(int signerState) {
    if (signerState == SIGNER_MATCH) return "update_signer_match";
    if (signerState == SIGNER_MISMATCH) return "update_signer_mismatch";
    return "update_signer_unknown";
  }

  /**
   * v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 · SmoothOS v0.5.7 parity): the short front form of a
   * pending APK's SHA-256 for the waiting-file summary — the first 12 hex digits plus one
   * ellipsis ({@code 3cc2ed182c86…}). Text of 16 characters or fewer is returned trimmed; null
   * and empty return "". Callers pass an already validated 64-hex digest.
   */
  public static String shortSha(String sha) {
    if (sha == null) return "";
    String s = sha.trim();
    if (s.length() <= 16) return s;
    return s.substring(0, 12) + "\u2026";
  }

  /**
   * v0.1.39 (PayCal v0.6.1 · PadCTS v1.3.17 · PadFont v1.3.15 parity): [파일 지우기] for the waiting
   * update file. A symbolic link is deleted as the link only (its target is never followed), a
   * regular file is deleted, and a real directory or special entry is left untouched (false). A
   * missing file or an unsafe name counts as gone (true) — only the pending preference needs
   * clearing. A symbolic-linked directory is never touched. Never throws.
   */
  public static boolean deletePendingUpdateFile(File dir, String name) {
    if (dir == null || isSymlink(dir)) return false;
    if (!isSafeApkName(name)) return true;
    File f = new File(dir, name);
    try {
      if (isSymlink(f)) return f.delete();
      if (isRegularNoFollow(f)) return f.delete();
      if (f.exists()) return false; // a real directory or special file is never removed
      return true;
    } catch (RuntimeException e) {
      return false;
    }
  }

  /** Lowercase hex SHA-256 of the given bytes. */
  public static String sha256Hex(byte[] data) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] digest = md.digest(data == null ? new byte[0] : data);
      StringBuilder sb = new StringBuilder(digest.length * 2);
      for (byte b : digest) {
        sb.append(Character.forDigit((b >> 4) & 0xf, 16));
        sb.append(Character.forDigit(b & 0xf, 16));
      }
      return sb.toString();
    } catch (Exception e) {
      return "";
    }
  }

  /** True only when the data's SHA-256 matches a 64-hex expected digest. */
  public static boolean verifySha256(byte[] data, String expectedHex) {
    if (!isSha256Hex(expectedHex)) return false;
    String actual = sha256Hex(data);
    return actual.equalsIgnoreCase(expectedHex);
  }

  private static final Pattern SAFE_APK_NAME = Pattern.compile("PadRemote-[0-9A-Za-z._-]+\\.apk");

  /** True for a plain "PadRemote-<version>.apk" file name with no path parts (same rule as UpdateProvider). */
  public static boolean isSafeApkName(String name) {
    return name != null && name.length() <= 96 && SAFE_APK_NAME.matcher(name).matches();
  }

  /**
   * Writes SHA-256-verified update bytes into {@code dir} atomically (v1.1.4).
   *
   * <p>The bytes go to {@code <name>.part} first and are renamed over the destination only once
   * the write and fsync finished, so the replacement is a single same-filesystem rename. Older
   * {@code PadRemote-*.apk} files and stale {@code *.part} files are removed only <em>after</em> the
   * new APK is in place: a failed write (storage full, I/O error) leaves the previously verified
   * pending APK untouched and removes only the new partial file, instead of first deleting the
   * old APK and then failing. UpdateCenter used to delete old downloads before writing, so a
   * failed write lost the pending APK the install screen was about to use.
   */
  /** Opener of the {@code .part} file; the desktop tests inject a stream that fails unchecked. */
  interface StreamOpener {
    FileOutputStream open(File f) throws IOException;
  }

  public static File storeVerifiedApk(File dir, String fileName, byte[] bytes) throws IOException {
    return storeVerifiedApk(
        dir,
        fileName,
        bytes,
        new StreamOpener() {
          @Override
          public FileOutputStream open(File f) throws IOException {
            return new FileOutputStream(f);
          }
        });
  }

  static File storeVerifiedApk(File dir, String fileName, byte[] bytes, StreamOpener opener)
      throws IOException {
    if (dir == null || !isSafeApkName(fileName)) throw new IOException("unsafe update file name");
    if (bytes == null || bytes.length == 0) throw new IOException("empty update");
    // v0.1.4: never write into a directory that is itself a symbolic link (or resolves through
    // one): the .part file, the rename and the cleanup would all land in the link's target.
    if (!updatesDirSafe(dir)) throw new IOException("unsafe updates dir");
    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cache dir");
    if (!updatesDirSafe(dir)) throw new IOException("unsafe updates dir");
    File tmp = new File(dir, fileName + ".part");
    File dest = new File(dir, fileName);
    // v0.1.1: never open/write through a symbolic link planted at the .part path (it would
    // truncate the link's target outside the update directory). Remove the link itself first.
    // v0.1.7: a leftover regular .part (an interrupted save, or a .part that is a HARD LINK to
    // another file) is also removed first and a fresh file is created: FileOutputStream(f)
    // truncates in place, so a hard-linked .part used to wipe the file it shared an inode with.
    // A real directory at the .part path is refused, and after the delete the path is re-checked
    // so an entry that is still there (undeletable) is rejected before anything is opened.
    if (!isSymlink(tmp) && tmp.isDirectory()) throw new IOException("unsafe part file");
    try {
      if (tmp.exists() || isSymlink(tmp)) java.nio.file.Files.delete(tmp.toPath());
      if (tmp.exists() || isSymlink(tmp)) throw new IOException("unsafe part file");
    } catch (IOException e) {
      throw new IOException("unsafe part file");
    } catch (RuntimeException e) {
      throw new IOException("unsafe part file");
    }
    if (isSymlink(dest)) {
      // The rename below replaces the link itself, never its target, but make sure a dangling
      // link cannot linger when the fallback path runs.
      if (!dest.delete() && isSymlink(dest)) throw new IOException("unsafe dest file");
    }
    try {
      try (FileOutputStream out = opener.open(tmp)) {
        // v0.1.7: re-check after opening the fresh .part: if the entry turned into a link or a
        // non-regular file before the write, refuse before writing a single byte.
        if (isSymlink(tmp) || !isRegularNoFollow(tmp)) throw new IOException("unsafe part file");
        out.write(bytes);
        out.getFD().sync();
      }
    } catch (IOException e) {
      // v0.1.30 audit: only a regular, non-symlink .part is ever removed.
      deletePartFileQuietly(tmp);
      throw e;
    } catch (RuntimeException | Error e) {
      // v1.1.6: an unchecked failure while writing/syncing/closing (e.g. an OOM or a ROM storage
      // wrapper throwing RuntimeException) also leaves no partial file behind.
      // v0.1.30: deletes only a regular, non-symlink file (NOFOLLOW_LINKS).
      deletePartFileQuietly(tmp);
      throw e;
    }
    if (!tmp.renameTo(dest)) {
      // rename(2) replaces dest atomically on Android; fall back only if the rename refused.
      if (dest.exists() && !dest.delete()) {
        deletePartFileQuietly(tmp);
        throw new IOException("old file");
      }
      if (!tmp.renameTo(dest)) {
        deletePartFileQuietly(tmp);
        throw new IOException("rename failed");
      }
    }
    File[] old = dir.listFiles();
    if (old != null) {
      for (File f : old) {
        if (f == null) continue;
        String n = f.getName();
        if (n.equals(fileName)) continue;
        boolean link = isSymlink(f);
        // v0.1.30 audit: regular files only (NOFOLLOW_LINKS) — subdirectories and special files stay.
        if (!link && !isRegularNoFollow(f)) continue;
        // v0.1.1: same PadRemote- prefix scope as cleanupStaleApks. Only PadRemote-*.apk.part is
        // touched, so an unrelated *.part file in the directory is always preserved. The old `endsWith(".part")`
        // deleted every .part file in the directory, including files that are not ours.
        boolean prefixed = n.startsWith(APK_PREFIX);
        boolean oldApk = prefixed && n.endsWith(APK_SUFFIX);
        boolean stalePart = prefixed && n.endsWith(APK_SUFFIX + ".part");
        boolean orphanIdsig = prefixed && n.endsWith(APK_SUFFIX + ".idsig");
        // v0.1.4: another .part file is removed only when it is an orphan (> 6 h old); a fresh
        // one is left alone just like in cleanupStaleApks, and any link is removed at once.
        if (stalePart && !link
            && !isOrphanPartStale(
                f.lastModified(), System.currentTimeMillis(), ORPHAN_PART_MAX_AGE_MS)) {
          stalePart = false;
        }
        if (oldApk || stalePart || orphanIdsig) {
          //noinspection ResultOfMethodCallIgnored
          f.delete();
        }
      }
    }
    return dest;
  }

  // ---------------------------------------------------------------- update provider projection

  /** Column names of {@link android.provider.OpenableColumns} used by UpdateProvider.query(). */
  public static final String COLUMN_DISPLAY_NAME = "_display_name";

  public static final String COLUMN_SIZE = "_size";

  /**
   * Sanitizes the projection a ContentResolver caller passed to UpdateProvider.query()
   * (v1.1.5). Unknown columns (for example {@code _data}) are kept so the caller sees the column
   * with a null value, but a null or blank column name is dropped: MatrixCursor would otherwise
   * be built with a null column name, which crashes callers that scan the cursor with
   * columnName.equals(...) and can break the window bridge when the cursor crosses a process.
   *
   * <p>A null projection (all columns) or one with no usable name falls back to
   * [_display_name, _size], the same two columns AndroidX FileProvider reports. The returned
   * array is always a fresh copy.
   */
  public static String[] sanitizeProjection(String[] projection) {
    String[] defaults = {COLUMN_DISPLAY_NAME, COLUMN_SIZE};
    if (projection == null) return defaults;
    String[] out = new String[projection.length];
    int n = 0;
    for (String col : projection) {
      if (isBlankColumn(col)) continue;
      out[n++] = col;
    }
    if (n == 0) return defaults;
    return n == out.length ? out : java.util.Arrays.copyOf(out, n);
  }

  /**
   * v0.1.12: true for a column name MatrixCursor must not be built with — null or empty, and
   * also a name made only of whitespace that {@code String.trim()} leaves behind: NBSP (U+00A0),
   * full-width space (U+3000), the BOM (U+FEFF) and zero-width characters (U+200B..U+200D,
   * U+2060). Those invisible names used to pass the old {@code trim().isEmpty()} test and ended
   * up as cursor columns that callers cannot match or print.
   */
  static boolean isBlankColumn(String col) {
    if (col == null) return true;
    for (int i = 0; i < col.length(); i++) {
      char c = col.charAt(i);
      if (c == '\uFEFF' || c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\u2060') continue;
      if (Character.isWhitespace(c) || Character.isSpaceChar(c)) continue;
      return false;
    }
    return true;
  }

  // ---------------------------------------------------------------- release notes summary

  /**
   * Turns the markdown release body into a short plain-text summary for the update dialog:
   * markdown markers are removed, blank lines collapsed, and the text cut at {@code maxChars}.
   */
  public static String summarizeBody(String body, int maxChars) {
    if (body == null) return "";
    StringBuilder sb = new StringBuilder();
    String[] lines = body.replace("\r\n", "\n").replace('\r', '\n').split("\n");
    for (String raw : lines) {
      // v0.1.19 audit (PadCTS v1.2.8 parity): the GitHub release body is remote text. Clean every
      // line first — ANSI/VT escape sequences, C0/C1 controls, bidi/zero-width FORMAT characters
      // and U+2028/U+2029 never reach the update popup — then strip the markdown markers.
      String line = TextLimits.clean(raw);
      if (line.isEmpty()) continue;
      // v0.1.11: skip markdown table dividers (|:--|--:|) and horizontal rules (---, ***) so they
      // no longer show up as garbage lines inside the update popup.
      if (isMarkdownRule(line)) continue;
      // v0.1.23 (SmoothOS v0.4.3 · PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): strip the leading
      // markdown heading markers in one linear index scan. The old loop of startsWith("#") +
      // substring(1).trim() copied the rest of the line on every '#', so a hostile release note
      // of 200k markers cost O(n²) on the UI thread that builds the update card / dialog.
      line = stripLeadingMarker(line, '#');
      if (line.startsWith("- ") || line.startsWith("* ")) line = "• " + line.substring(2).trim();
      // v0.1.11: fold a table row `| a | b |` into `a · b` (pipes and separator columns broke
      // lines in the enlarged popup).
      if (line.length() >= 3 && line.startsWith("|") && line.endsWith("|")) line = tableRow(line);
      line = line.replace("**", "").replace("`", "").replace("__", "");
      if (line.isEmpty()) continue;
      if (sb.length() > 0) sb.append('\n');
      sb.append(line);
      if (maxChars > 0 && sb.length() >= maxChars) break;
    }
    // v0.1.12: drop unpaired surrogates first (a broken \\uD83D escape in the release body) so the
    // update popup never shows a corrupt replacement glyph.
    String out = TextLimits.stripLoneSurrogates(sb.toString());
    if (maxChars > 0 && out.length() > maxChars) {
      // v0.1.5: cut at a surrogate boundary so an emoji at the edge is dropped whole, never
      // left as a lone high surrogate before the ellipsis.
      out = TextLimits.cut(out, Math.max(0, maxChars - 1)).trim() + "…";
    }
    return out;
  }

  /**
   * v0.1.23 (SmoothOS v0.4.3 · PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): removes a leading run
   * of {@code marker} characters (and spaces/tabs between them) in one O(n) pass. Returns the
   * same cleaned text the old repeated startsWith + substring + trim loop produced, without
   * copying the rest of the line once per marker.
   */
  static String stripLeadingMarker(String line, char marker) {
    if (line == null || line.isEmpty()) return "";
    int i = 0;
    int n = line.length();
    while (i < n) {
      char c = line.charAt(i);
      if (c == marker || c == ' ' || c == '\t') {
        i++;
        continue;
      }
      break;
    }
    return i == 0 ? line : line.substring(i).trim();
  }

  /**
   * v0.1.20 (PadCTS v1.3.0 parity): compact one-line form of {@link #summarizeBody} for the update
   * card — the cleaned lines are joined with " · " and the result is capped at {@code maxChars}
   * (surrogate-safe, never a doubled ellipsis). Empty input returns "".
   */
  public static String summarizeLine(String body, int maxChars) {
    String s = summarizeBody(body, maxChars);
    if (s.isEmpty()) return "";
    StringBuilder sb = new StringBuilder();
    for (String raw : s.split("\n")) {
      String line = raw.trim();
      if (line.isEmpty()) continue;
      if (sb.length() > 0) sb.append(" \u00b7 ");
      sb.append(line);
    }
    String out = TextLimits.stripLoneSurrogates(sb.toString());
    if (maxChars > 0 && out.length() > maxChars) {
      out = TextLimits.cut(out, Math.max(0, maxChars - 1)).trim();
      if (!out.endsWith("\u2026")) out = out + "\u2026";
    }
    return out;
  }

  /** v0.1.21: collapsed one-line release-note summary length on the update card. */
  public static final int NOTES_SUMMARY_CHARS = 140;
  /** v0.1.21: safety cap of the expanded release notes shown on the update card. */
  public static final int NOTES_FULL_MAX_CHARS = 4000;

  /**
   * v0.1.21 (PadCTS v1.3.2 cross-patch): true when the cleaned release notes are longer than the
   * collapsed summary, so the update card offers the 접기/펼치기 control. Short notes never show a
   * toggle.
   */
  public static boolean notesCollapsible(String body) {
    String full = summarizeBody(body, 0);
    return !full.isEmpty() && full.length() > NOTES_SUMMARY_CHARS;
  }

  /**
   * v0.1.21: the expanded release notes for the update card — the same cleaned, markdown-stripped
   * multi-line text as the dialog, capped at {@link #NOTES_FULL_MAX_CHARS} (surrogate-safe).
   */
  public static String notesFull(String body) {
    return summarizeBody(body, NOTES_FULL_MAX_CHARS);
  }

  /**
   * v0.1.21: decimal size label using only B / KB / MB / GB / TB (1,000 B = 1 KB, 1,000,000 B =
   * 1 MB — the user's rule: decimal units only, never binary units). Negative input returns "".
   * v0.1.21: promote the unit when the value ROUNDS to 1000.00 (999,999 B used to print
   * "1000.00 KB" instead of "1.00 MB").
   */
  public static String formatBytes(long bytes) {
    if (bytes < 0L) return "";
    if (bytes < 1000L) return bytes + " B";
    double v = bytes / 1000.0;
    String[] units = {"KB", "MB", "GB", "TB"};
    int u = 0;
    while (u < units.length - 1 && Math.round(v * 100.0) >= 100000L) {
      v /= 1000.0;
      u++;
    }
    return String.format(Locale.ROOT, "%.2f %s", v, units[u]);
  }

  /** v0.1.11: true for a line made only of a markdown horizontal rule / table divider ('---', '***', '|---|---|'). */
  static boolean isMarkdownRule(String line) {
    if (line == null) return false;
    String s = line.trim();
    if (s.length() < 3) return false;
    int ruleChars = 0;
    boolean pipe = false;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '-' || c == '*' || c == '_') ruleChars++;
      else if (c == '|' || c == ':') pipe = true;
      else if (c == ' ') continue;
      else return false;
    }
    return ruleChars >= 3 || (pipe && ruleChars >= 1);
  }

  /** v0.1.11: a table row `| a | b |` → `a · b` (empty cells skipped). */
  static String tableRow(String line) {
    if (line == null || line.length() < 3) return line == null ? "" : line;
    String inner = line.substring(1, line.length() - 1);
    String[] cells = inner.split("\\|", -1);
    StringBuilder out = new StringBuilder();
    for (String cell : cells) {
      String v = cell.trim();
      if (v.isEmpty()) continue;
      if (out.length() > 0) out.append(" · ");
      out.append(v);
    }
    return out.toString();
  }

  // ---------------------------------------------------------------- network

  /**
   * Fetches and parses the latest published GitHub release (8 s timeout). Never throws.
   *
   * <p>v1.1.2 — when the REST API fails (HTTP 403 rate-limit on a shared carrier IP, 5xx,
   * timeout), falls back to the plain github.com {@code /releases/latest} redirect to read the
   * tag and builds the download URLs from the {@code PadRemote-<version>.apk} naming rule (parity
   * with PadFont v1.1.1).
   */
  public static CheckResult fetchLatest() {
    // v0.1.30 (SmoothOS v0.4.8 · PayCal v0.5.4 cross-patch): one check = one 16 s budget
    // (UpdateCheck.deadline) shared by the API attempt and the web fallback.
    return fetchLatestFromUrls(API_LATEST, RELEASES_LATEST, UpdateCheck.deadline(System.nanoTime()));
  }

  /** Test seam for {@link #fetchLatest()}: the API URL and web redirect URL are injectable. */
  static CheckResult fetchLatestFromUrls(final String apiUrl, final String webLatestUrl) {
    return fetchLatestFromUrls(apiUrl, webLatestUrl, UpdateCheck.deadline(System.nanoTime()));
  }

  /**
   * v0.1.30 (SmoothOS v0.4.8 · PayCal v0.5.4 cross-patch): one deadline ({@code deadlineNanos},
   * System.nanoTime base) bounds the API attempt and the web fallback together to one total budget
   * ({@link UpdateCheck#TOTAL_MS} = 16 s). If the API path used the whole budget, the first web
   * fallback hop stops with {@code timeout} before any connection is opened.
   */
  static CheckResult fetchLatestFromUrls(
      final String apiUrl, final String webLatestUrl, final long deadlineNanos) {
    CheckResult api = fetchLatestApi(apiUrl, deadlineNanos);
    if (api.ok && api.release != null && !api.release.version.isEmpty()) return api;
    String apiError = api.error == null || api.error.isEmpty() ? "API failed" : api.error;
    try {
      String tag = fetchLatestTag(webLatestUrl, deadlineNanos);
      ReleaseInfo rel = fallbackRelease(tag);
      if (rel == null) throw new IOException("bad release tag");
      return CheckResult.ok(rel);
    } catch (Exception e) {
      String fallbackError = e.getMessage();
      if (fallbackError == null || fallbackError.isEmpty()) {
        fallbackError = e.getClass().getSimpleName();
      }
      return CheckResult.error(apiError + " / " + fallbackError);
    }
  }

  private static CheckResult fetchLatestApi(String apiUrl, long deadlineNanos) {
    HttpURLConnection conn = null;
    try {
      // v0.1.19 audit (PadCTS v1.2.8 parity): follow redirects manually (at most 5 hops) and
      // require every hop to stay on an https GitHub host. HttpURLConnection's built-in
      // follower (setInstanceFollowRedirects(true)) would silently chase a tampered Location
      // to any host/scheme and parse whatever JSON it returned as a release.
      String target = apiUrl;
      for (int hop = 0; hop < MAX_REDIRECT_HOPS; hop++) {
        // v0.1.30: every hop waits only for the remaining budget — when none is left, stop
        // before opening a connection (setConnectTimeout(0) means wait forever).
        int hopTimeout =
            UpdateCheck.hopTimeoutMs(TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()));
        if (hopTimeout <= 0) return CheckResult.error("timeout");
        conn = (HttpURLConnection) new URL(target).openConnection();
        conn.setConnectTimeout(hopTimeout);
        conn.setReadTimeout(hopTimeout);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        conn.setInstanceFollowRedirects(false);
        int code = conn.getResponseCode();
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
          String loc = conn.getHeaderField("Location");
          if (loc == null) loc = conn.getHeaderField("location");
          conn.disconnect();
          conn = null;
          if (loc == null || loc.isEmpty()) return CheckResult.error("HTTP " + code);
          URL next = new URL(new URL(target), loc);
          if (!isAllowedCheckUrl(next.toString())) return CheckResult.error("blocked redirect");
          target = next.toString();
          continue;
        }
        if (code != HttpURLConnection.HTTP_OK) {
          return CheckResult.error("HTTP " + code);
        }
        // v0.1.30: re-fit the read limit to the remaining budget right before reading the body
        // (waiting for the headers may have spent part of it).
        int bodyTimeout =
            UpdateCheck.hopTimeoutMs(TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()));
        if (bodyTimeout <= 0) return CheckResult.error("timeout");
        conn.setReadTimeout(bodyTimeout);
        String body = readText(conn.getInputStream(), deadlineNanos);
        ReleaseInfo info = parseReleaseJson(body);
        if (info == null || info.version.isEmpty()) return CheckResult.error("invalid release JSON");
        // v0.0.6: /releases/latest never returns a draft/prerelease normally; if a proxy or a
        // mis-tagged release does, refuse it and let the web-tag fallback decide instead of
        // offering an unstable build as the update.
        if (info.draft) return CheckResult.error("draft release");
        if (info.prerelease) return CheckResult.error("prerelease release");
        return CheckResult.ok(info);
      }
      return CheckResult.error("too many redirects");
    } catch (Exception e) {
      String msg = e.getMessage();
      return CheckResult.error(msg == null ? e.getClass().getSimpleName() : msg);
    } finally {
      if (conn != null) conn.disconnect();
    }
  }

  /**
   * Reads the latest release tag from the {@code /releases/latest} redirect without following
   * it. GitHub answers 302 with {@code Location: https://github.com/WaraGe/PadRemote/releases/tag/v1.1.2}.
   */
  static String fetchLatestTag(String webLatestUrl) throws IOException {
    return fetchLatestTag(webLatestUrl, UpdateCheck.deadline(System.nanoTime()));
  }

  /** v0.1.30: reads the tag only while the shared check deadline has budget left. */
  static String fetchLatestTag(String webLatestUrl, long deadlineNanos) throws IOException {
    HttpURLConnection c = null;
    try {
      int hopTimeout =
          UpdateCheck.hopTimeoutMs(TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()));
      if (hopTimeout <= 0) throw new IOException("timeout");
      c = (HttpURLConnection) new URL(webLatestUrl).openConnection();
      c.setConnectTimeout(hopTimeout);
      c.setReadTimeout(hopTimeout);
      c.setRequestMethod("GET");
      c.setInstanceFollowRedirects(false);
      c.setRequestProperty("User-Agent", USER_AGENT);
      int code = c.getResponseCode();
      String location = c.getHeaderField("Location");
      if (location == null) location = c.getHeaderField("location");
      // v0.1.19 audit (PadCTS v1.2.8 parity): a redirect to another host/scheme is not a GitHub
      // release tag location (the old code pulled a tag out of https://evil.example/…/releases/tag/v…).
      String tag =
          location != null && isAllowedTagLocation(location)
              ? tagFromReleaseLocation(location)
              : null;
      if (tag != null && (code == 301 || code == 302 || code == 303 || code == 307 || code == 308)) {
        return tag;
      }
      if (code == HttpURLConnection.HTTP_OK) {
        // Some networks/proxies already resolve the redirect: look for /releases/tag/<tag> in the
        // body. v0.0.6: scan incrementally with readHtmlTag so a 200 HTML release page larger
        // than 512 KB still yields the tag (the canonical link sits in <head>), without buffering
        // the whole page first.
        // v0.1.30: re-fit the read limit to the remaining budget and check the deadline between
        // reads so a slow drip page cannot run past the 16 s total check budget.
        int bodyTimeout =
            UpdateCheck.hopTimeoutMs(TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()));
        if (bodyTimeout <= 0) throw new IOException("timeout");
        c.setReadTimeout(bodyTimeout);
        InputStream in = c.getInputStream();
        String t;
        try {
          t = readHtmlTagWithin(in, MAX_HTML_BYTES, deadlineNanos);
        } finally {
          in.close();
        }
        if (t != null) return t;
        throw new IOException("latest release tag not found in page");
      }
      throw new IOException("redirect HTTP " + code);
    } finally {
      if (c != null) c.disconnect();
    }
  }

  /**
   * v0.1.30 (SmoothOS v0.4.8 · PayCal v0.5.4 cross-patch): {@link #readHtmlTag(InputStream, int)}
   * with the check deadline enforced between reads — a drip response that keeps trickling bytes
   * is cut with {@code IOException("timeout")} once the budget is gone.
   */
  static String readHtmlTagWithin(InputStream in, int maxBytes, long deadlineNanos)
      throws IOException {
    if (in == null) return null;
    return readHtmlTag(new DeadlineInputStream(in, deadlineNanos), maxBytes);
  }

  /** Wraps a response stream and throws {@code IOException("timeout")} once the deadline passed. */
  private static final class DeadlineInputStream extends InputStream {
    private final InputStream in;
    private final long deadlineNanos;

    DeadlineInputStream(InputStream in, long deadlineNanos) {
      this.in = in;
      this.deadlineNanos = deadlineNanos;
    }

    private void check() throws IOException {
      if (UpdateCheck.expired(deadlineNanos, System.nanoTime())) {
        throw new IOException("timeout");
      }
    }

    @Override
    public int read() throws IOException {
      check();
      return in.read();
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
      check();
      return in.read(b, off, len);
    }

    @Override
    public int available() throws IOException {
      return in.available();
    }

    @Override
    public void close() throws IOException {
      in.close();
    }
  }

  /**
   * v0.1.19 audit (PadCTS v1.2.8 parity): release metadata and API redirect targets may only use
   * https on GitHub's two API/web hosts (api.github.com, github.com) — no user-info, unusual
   * port, other host/scheme, backslash, whitespace or invisible format character.
   *
   * <p>v0.1.20 (PadFont v1.3.0 parity): the path must also belong to THIS repository —
   * {@code /repos/WaraGe/PadRemote/...} on api.github.com and {@code /WaraGe/PadRemote/...} on
   * github.com — with no dot segments and only plain path characters. Before, an API redirect or
   * html_url could point at any other repository on GitHub.
   */
  public static boolean isAllowedCheckUrl(String url) {
    if (url == null) return false;
    String s = url.trim();
    if (s.isEmpty() || s.length() > DOWNLOAD_URL_MAX || !s.equals(url) || !hasUrlSafeChars(s)) return false;
    try {
      URL u = new URL(s);
      if (!"https".equalsIgnoreCase(u.getProtocol())) return false;
      if (u.getUserInfo() != null) return false;
      int port = u.getPort();
      if (port != -1 && port != 443) return false;
      String host = u.getHost();
      if (host == null || host.isEmpty()) return false;
      host = host.toLowerCase(Locale.ROOT);
      String path = u.getPath();
      if (!hasSafePath(path)) return false;
      if (host.equals("api.github.com")) return path.startsWith("/repos/" + REPO + "/") || path.equals("/repos/" + REPO);
      if (host.equals("github.com")) return path.startsWith("/" + REPO + "/") || path.equals("/" + REPO);
      return false;
    } catch (Exception e) {
      return false;
    }
  }

  /**
   * v0.1.20 (PadFont v1.3.0 parity): path segments must stay literal — no "." or ".." dot
   * segments, and only plain URL path characters (letters, digits, '-', '_', '.', '~', '/').
   */
  static boolean hasSafePath(String path) {
    if (path == null || path.isEmpty() || !path.startsWith("/")) return false;
    for (int i = 0; i < path.length(); i++) {
      char ch = path.charAt(i);
      boolean ok =
          (ch >= 'a' && ch <= 'z')
              || (ch >= 'A' && ch <= 'Z')
              || (ch >= '0' && ch <= '9')
              || ch == '/'
              || ch == '-'
              || ch == '_'
              || ch == '.'
              || ch == '~';
      if (!ok) return false;
    }
    for (String seg : path.split("/", -1)) {
      if (seg.equals(".") || seg.equals("..")) return false;
    }
    return true;
  }

  /**
   * v0.1.19 audit: a {@code /releases/latest} redirect Location must be a root-relative path
   * (single leading slash, no protocol-relative {@code //host}) or an https GitHub URL, and it must
   * really point at {@code /releases/tag/<tag>}.
   *
   * <p>v0.1.20: the path must be THIS repository's tag path ({@code /WaraGe/PadRemote/releases/
   * tag/<tag>}) — before, {@code /Other/Repo/releases/tag/v9} or a protocol-relative
   * {@code //evil/...} host path could pass and its tag be trusted as the latest release.
   */
  static boolean isAllowedTagLocation(String location) {
    if (location == null) return false;
    String l = location.trim();
    if (l.isEmpty() || l.length() > DOWNLOAD_URL_MAX || !l.equals(location) || !hasUrlSafeChars(l)) return false;
    String prefix = "/" + REPO + "/releases/tag/";
    if (l.startsWith("/")) {
      if (l.startsWith("//")) return false;
      String path = l;
      int cut = path.length();
      for (char stop : new char[] {'?', '#'}) {
        int k = path.indexOf(stop);
        if (k >= 0 && k < cut) cut = k;
      }
      path = path.substring(0, cut);
      return hasSafePath(path) && path.startsWith(prefix) && tagFromReleaseLocation(path) != null;
    }
    try {
      URL u = new URL(l);
      if (!"https".equalsIgnoreCase(u.getProtocol())) return false;
      if (u.getUserInfo() != null) return false;
      int port = u.getPort();
      if (port != -1 && port != 443) return false;
      String host = u.getHost();
      if (host == null) return false;
      if (!host.toLowerCase(Locale.ROOT).equals("github.com")) return false;
      String path = u.getPath();
      return path != null && hasSafePath(path) && path.startsWith(prefix)
          && tagFromReleaseLocation(path) != null;
    } catch (Exception e) {
      return false;
    }
  }

  /**
   * v0.1.30 (SmoothOS v0.4.5 · PayCal v0.5.0 cross-patch): the github.com release-download path
   * after {@code /WaraGe/PadRemote/releases/download/} must be exactly {@code tag/asset} for one
   * of this project's own release assets: {@code v<ver>/PadRemote-<ver>.apk},
   * {@code v<ver>/PadRemote-<ver>.apk.sha256} or {@code v<ver>/PadRemote-pc-server.zip}
   * (ver = the same version token as the tag, lowercase {@code v} only). Any other tag, asset
   * name, version mismatch, extra path segment, upper-case {@code V} or dot segment is false.
   */
  static boolean releaseDownloadPath(String path) {
    String prefix = "/" + REPO + "/releases/download/";
    if (path == null || !path.startsWith(prefix)) return false;
    String rest = path.substring(prefix.length());
    int slash = rest.indexOf('/');
    if (slash <= 0 || slash == rest.length() - 1 || rest.indexOf('/', slash + 1) >= 0) return false;
    String tag = rest.substring(0, slash);
    String asset = rest.substring(slash + 1);
    // v0.1.30: same canonical v<ver> rule as fallbackRelease (no "V0.1.30", no stray spaces).
    if (!canonicalReleaseTag(tag)) return false;
    String ver = normalizeVersion(tag);
    return asset.equals(APK_PREFIX + ver + APK_SUFFIX)
        || asset.equals(APK_PREFIX + ver + SHA_SUFFIX)
        || asset.equals(PC_SERVER_ZIP);
  }

  /**
   * v0.1.19 audit (PadCTS v1.2.7 / PadFont v1.2.8 parity): update downloads (and every redirect
   * hop) must be https on GitHub's release hosts only: github.com, api.github.com,
   * objects.githubusercontent.com and release-assets.githubusercontent.com — no user-info,
   * unusual port, other scheme or host. The loopback seam stays open only for the desktop JVM
   * tests (the same exception downloadBytes always had).
   *
   * <p>v0.1.21 (PadCTS v1.3.2 / PadGuard v0.2.7 cross-patch): the URL is also held to the same
   * literal-path and character rules as the check API — {@link #hasUrlSafeChars}, a
   * {@link #DOWNLOAD_URL_MAX} (2,048-character) cap, no surrounding whitespace and
   * {@link #hasSafePath} (no dot segments, no percent / backslash / space escapes) — and the
   * github.com / api.github.com paths must belong to THIS repository
   * ({@code /WaraGe/PadRemote/releases/download/...}, {@code /repos/WaraGe/PadRemote/...}). The
   * {@code .apk.sha256} companion asset goes through the same check. Signed githubusercontent
   * asset URLs keep their query string (not part of the path) and a literal path only.
   *
   * <p>v0.1.22 (PadCTS v1.3.3 / PayCal v0.4.8 cross-patch): the {@code *.githubusercontent.com}
   * wildcard is gone. Only the two hosts GitHub actually redirects release assets to —
   * {@code objects.githubusercontent.com} and {@code release-assets.githubusercontent.com} —
   * are accepted exactly; raw/user-images/GitHub Pages style hosts (raw.githubusercontent.com,
   * camo.githubusercontent.com, ...) are refused.
   */
  public static boolean isAllowedDownloadUrl(String url) {
    if (url == null) return false;
    String s = url.trim();
    if (s.isEmpty() || s.length() > DOWNLOAD_URL_MAX || !s.equals(url) || !hasUrlSafeChars(s)) return false;
    try {
      URL u = new URL(s);
      if (u.getUserInfo() != null) return false;
      String host = u.getHost();
      if (host == null || host.isEmpty()) return false;
      host = host.toLowerCase(Locale.ROOT);
      String proto = u.getProtocol();
      String path = u.getPath();
      if (!hasSafePath(path)) return false;
      if (isLoopbackHost(host)) {
        return "http".equalsIgnoreCase(proto) || "https".equalsIgnoreCase(proto);
      }
      if (!"https".equalsIgnoreCase(proto)) return false;
      int port = u.getPort();
      if (port != -1 && port != 443) return false;
      if (host.equals("github.com")) {
        // v0.1.30 (SmoothOS v0.4.5 · PayCal v0.5.0 cross-patch): bind the release path to exactly
        // <tag>/<asset> for this project's own assets — PadRemote-<ver>.apk, its .apk.sha256 and
        // PadRemote-pc-server.zip. The old prefix-only check admitted any file of any release.
        return releaseDownloadPath(path);
      }
      if (host.equals("api.github.com")) {
        // v0.1.30 audit: only this repository's releases endpoints (e.g. releases/assets/<id>) —
        // issues / other API paths are not update downloads.
        return (path.equals("/repos/" + REPO) || path.startsWith("/repos/" + REPO + "/"))
            && (path.equals("/repos/" + REPO + "/releases") || path.startsWith("/repos/" + REPO + "/releases/"));
      }
      return host.equals("objects.githubusercontent.com")
          || host.equals("release-assets.githubusercontent.com");
    } catch (Exception e) {
      return false;
    }
  }

  /**
   * v0.1.21 (PadCTS v1.3.1 cross-patch): the release page the update card's [릴리스 페이지 열기]
   * button opens. The checked release's {@code html_url} is used only when it passes the same
   * validation as the update metadata ({@link #isAllowedCheckUrl}) and is this repository's
   * https release page ({@link #isAllowedReleasePageUrl}); otherwise the fixed https latest
   * releases page of this repository. Never returns a non-https or off-GitHub URL.
   */
  public static String releasePageUrl(String checkedHtmlUrl) {
    if (checkedHtmlUrl != null && isAllowedReleasePageUrl(checkedHtmlUrl)) return checkedHtmlUrl;
    return RELEASES_LATEST;
  }

  /**
   * v0.1.21: the release page must be an https github.com page of THIS repository's releases
   * ({@code /WaraGe/PadRemote/releases/...}) — not an API URL, another repository or a path with
   * dot segments.
   */
  public static boolean isAllowedReleasePageUrl(String url) {
    if (url == null) return false;
    String u = url.trim();
    if (u.isEmpty() || u.length() > DOWNLOAD_URL_MAX || !u.equals(url) || !hasUrlSafeChars(u)) return false;
    if (!u.startsWith("https://github.com/" + REPO + "/releases/")) return false;
    return isAllowedCheckUrl(u);
  }

  /** Rejects whitespace, C0/C1 controls, invisible FORMAT characters and backslashes in a URL. */
  private static boolean hasUrlSafeChars(String s) {
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c <= 0x20 || c == 0x7F || c == '\\' || (c >= 0x80 && c <= 0x9F)
          || Character.getType(c) == Character.FORMAT) {
        return false;
      }
    }
    return true;
  }

  /**
   * Downloads a URL into memory (manual redirects up to {@link #MAX_REDIRECT_HOPS}, timeout, size
   * cap), validating the default GitHub release-host policy on every hop. Never throws.
   */
  public static byte[] downloadBytes(String url) {
    return downloadBytes(url, new java.util.function.Predicate<String>() {
      @Override
      public boolean test(String target) {
        return isAllowedDownloadUrl(target);
      }
    });
  }

  /**
   * v0.1.21 test seam (PadCTS v1.3.2 cross-patch): {@link #downloadBytes(String)} with an
   * injectable hop policy (the desktop tests run a local HTTP server and permit only their own
   * 127.0.0.1 URLs, so every blocked hop can be observed). The policy is checked for the first URL
   * and for every resolved Location before any connection to that hop is opened.
   */
  static byte[] downloadBytes(String url, java.util.function.Predicate<String> allowed) {
    HttpURLConnection conn = null;
    try {
      String target = url;
      for (int hop = 0; hop < MAX_REDIRECT_HOPS; hop++) {
        // v0.1.19 audit: every hop (start URL and each redirect) must pass the hop policy.
        if (allowed == null || !allowed.test(target)) return null;
        URL u = new URL(target);
        conn = (HttpURLConnection) u.openConnection();
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(DOWNLOAD_TIMEOUT_MS);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setInstanceFollowRedirects(false);
        int code = conn.getResponseCode();
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
          String loc = conn.getHeaderField("Location");
          if (loc == null) loc = conn.getHeaderField("location");
          conn.disconnect();
          conn = null;
          if (loc == null || loc.isEmpty()) return null;
          target = new URL(u, loc).toString();
          continue;
        }
        if (code != HttpURLConnection.HTTP_OK) return null;
        // v0.0.5: refuse an over-sized asset before reading it (Content-Length is advisory).
        try {
          long declared = conn.getContentLengthLong();
          if (declared > MAX_APK_BYTES) return null;
        } catch (Exception ignored) {
        }
        InputStream in = conn.getInputStream();
        try {
          // v0.1.4: 0 is not end of stream. A stream that keeps answering 0 is stalled and
          // fails instead of silently returning a truncated APK.
          return readDownloadBody(in);
        } finally {
          in.close();
        }
      }
      return null;
    } catch (Exception e) {
      return null;
    } finally {
      if (conn != null) conn.disconnect();
    }
  }

  // ---------------------------------------------------------------- v0.1.10 download progress + .part

  /** Progress callback for a streaming APK download: bytes written so far, and the declared total (-1 when unknown). */
  public interface ProgressListener {
    void onProgress(long done, long total);
  }

  /** Outcome of streaming a URL into a .part file. {@code error} is null when {@code ok}. */
  public static final class DownloadOutcome {
    public final boolean ok;
    public final String error;
    public final long bytes;
    /** Declared Content-Length when known, otherwise the bytes written (never negative). */
    public final long total;
    /** Lowercase hex SHA-256 of the written bytes (null when not ok). */
    public final String sha256;
    /** v0.1.30: how many tries it took (1 = first try, 3 = all tries failed). */
    public final int attempts;

    DownloadOutcome(boolean ok, String error, long bytes, long total, String sha256) {
      this(ok, error, bytes, total, sha256, 1);
    }

    DownloadOutcome(
        boolean ok, String error, long bytes, long total, String sha256, int attempts) {
      this.ok = ok;
      this.error = error;
      this.bytes = Math.max(0L, bytes);
      this.total = Math.max(0L, total);
      this.sha256 = sha256;
      this.attempts = Math.max(1, attempts);
    }
  }

  /** v0.1.30: the pause between download tries (tests record the pauses). */
  interface Sleeper {
    void sleep(long ms) throws InterruptedException;
  }

  /** v0.1.30: opens the .part writer (tests inject an ENOSPC or failing stream). */
  interface PartOpener {
    java.io.OutputStream open(File part) throws IOException;
  }

  /**
   * v0.1.30: download retry progress — called before each retry pause with the retry number
   * (1..totalRetries) and the number of retries that will be attempted (DOWNLOAD_MAX_TRIES - 1 =
   * 2), so the update card can show "다시 시도 1/2".
   */
  interface RetryListener {
    void onRetry(int retry, int totalRetries);
  }

  /**
   * v0.1.30: true when a download failure is an interrupted (user-cancelled) download — the
   * worker thread was interrupted while pausing between tries or while reading the body.
   */
  public static boolean isInterruptError(String error) {
    if (error == null) return false;
    return error.toLowerCase(Locale.ROOT).contains("interrupted");
  }

  /**
   * v0.1.30: deadline (nanoseconds, {@code System.nanoTime} base) of the whole-download budget
   * {@link #DOWNLOAD_TOTAL_MS} after {@code startNanos}. An addition overflow saturates at
   * {@link Long#MAX_VALUE}.
   */
  public static long downloadDeadline(long startNanos) {
    final long add = DOWNLOAD_TOTAL_MS * 1_000_000L;
    return startNanos > Long.MAX_VALUE - add ? Long.MAX_VALUE : startNanos + add;
  }

  private static final Sleeper THREAD_SLEEPER = ms -> Thread.sleep(ms);
  private static final PartOpener FILE_PART_OPENER = java.io.FileOutputStream::new;

  /** v0.1.30: pause after failed attempt 1 → 800 ms, after failed attempt 2 → 1,600 ms. */
  public static long downloadRetryPauseMs(int failedAttempt) {
    if (failedAttempt < 1) return 0L;
    long pause = DOWNLOAD_RETRY_BASE_MS * failedAttempt;
    return pause > 60_000L ? 60_000L : pause;
  }

  /** v0.1.30: true for a full volume (ENOSPC / "No space left on device"). */
  public static boolean isSpaceFailure(String error) {
    if (error == null) return false;
    String lower = error.toLowerCase(Locale.ROOT);
    return lower.contains("enospc")
        || lower.contains("no space left")
        || lower.equals("space")
        || lower.startsWith("space:");
  }

  /**
   * v0.1.30: whether a failed download try is worth repeating. A full volume (ENOSPC), a refused
   * URL or unsafe .part, an oversized asset, an empty body and an interrupted try are final;
   * HTTP 5xx / 408 / 429, a truncated body (short read → size_mismatch), a stalled stream
   * (empty_read), a timeout and network errors are retried after the backoff pause.
   */
  public static boolean isRetryableDownloadError(String error) {
    if (error == null || error.isEmpty()) return false;
    if (isSpaceFailure(error)) return false;
    String lower = error.toLowerCase(Locale.ROOT);
    if (lower.equals("unsafe_part")
        || lower.equals("unsafe_url")
        || lower.equals("too_large")
        || lower.equals("empty")
        || lower.equals("interrupted")) {
      return false;
    }
    if (lower.startsWith("http_")) {
      int code = 0;
      try {
        code = Integer.parseInt(lower.substring(5));
      } catch (NumberFormatException ignored) {
      }
      return code == 408 || code == 429 || (code >= 500 && code <= 599);
    }
    return lower.equals("size_mismatch")
        || lower.equals("timeout")
        || lower.equals("refused")
        || lower.equals("unknown_host")
        || lower.equals("network")
        || lower.equals("io")
        || lower.equals("empty_read");
  }

  /**
   * v0.1.10: download progress text for the update card — {@code "42% · 0.4 / 1.0 MB"} when the
   * total is known, or an indeterminate fallback when Content-Length is unknown.
   * v0.1.39 (SmoothOS v0.5.6 · PadGuard v0.3.8 parity): without a Content-Length (a chunked
   * response) the fallback is the decimal received size — {@code "0 B"}, {@code "621 KB"},
   * {@code "1.5 MB"} ({@link UpdateProgress#size(long)}) — never a made-up percentage.
   * The percentage is clamped to 0..100 and never exceeds the declared total.
   */
  public static String progressText(long done, long total) {
    long d = Math.max(0L, done);
    if (total > 0L) {
      long t = Math.max(1L, total);
      long clamped = Math.min(d, t);
      int pct = progressPercent(clamped, t);
      // v0.1.39 (PadCTS v1.3.17 · SmoothOS v0.5.7 parity): with a known total the received and
      // total sizes are shown in the same decimal units as the chunked case (B / KB / MB / GB):
      // 45% · 621 KB / 1.4 MB — never 0.0/0.6 MB rounding and never binary-prefix units.
      return pct + "% \u00b7 " + UpdateProgress.size(clamped) + " / " + UpdateProgress.size(t);
    }
    return UpdateProgress.size(d);
  }

  /**
   * v0.1.12: download progress percentage 0..100 for a known total, or -1 when the total is
   * unknown (Content-Length missing). The old inline {@code done * 100 / total} overflowed for a
   * huge {@code done} (anything above {@code Long.MAX_VALUE / 100} wrapped negative and showed
   * 0%): the multiplication is only done when it cannot overflow, otherwise the ratio is taken
   * in double precision. A known total never reports more than 100.
   */
  public static int progressPercent(long done, long total) {
    if (total <= 0L) return -1;
    long d = Math.max(0L, done);
    if (d >= total) return 100;
    long p = d <= Long.MAX_VALUE / 100L
        ? (d * 100L) / total
        : (long) ((double) d * 100.0 / (double) total);
    return (int) Math.max(0L, Math.min(99L, p));
  }

  private static String megabytes(long bytes) {
    // v0.1.30 audit: decimal MB (1,000,000 bytes) like formatBytes — the old 1,048,576 divisor
    // printed binary-unit values under a "MB" label, against the user's decimal-only size rule.
    return String.format(Locale.ROOT, "%.1f", bytes / 1000000.0);
  }

  private static String hexOf(byte[] digest) {
    StringBuilder sb = new StringBuilder(digest.length * 2);
    for (byte b : digest) {
      sb.append(Character.forDigit((b >> 4) & 0xf, 16));
      sb.append(Character.forDigit(b & 0xf, 16));
    }
    return sb.toString();
  }

  /**
   * v0.1.10: streams the release asset into {@code partFile} (a {@code PadRemote-*.apk.part}
   * file) while hashing the bytes, instead of buffering the whole APK in memory. Nothing else in
   * the updates directory is touched, so the previously verified APK stays intact on failure.
   *
   * <p>Safety: only https (or loopback for the desktop tests) is followed across redirects, the
   * declared Content-Length must not exceed {@link #MAX_APK_BYTES}, a stream that keeps returning
   * 0 fails as stalled, the .part path is never a symbolic link or directory, and ANY failure or
   * size mismatch deletes only the .part file. The .part file is verified (size, SHA-256, APK
   * structure) BEFORE it can replace an existing APK in {@link #commitVerifiedPart}.
   *
   * <p>v0.1.30 (PadFont v1.3.8 · SmoothOS v0.4.9 cross-patch): wired to the pure-Java retry core
   * {@link #downloadToPartFile(String, File, ProgressListener, int, Sleeper, PartOpener)} — up to
   * {@link #DOWNLOAD_MAX_TRIES} tries with an 800 ms / 1,600 ms linear pause, a fresh .part per
   * try (every failed try deletes only its own .part), and an immediate stop on a full volume
   * (ENOSPC) or any non-retryable failure. A truncated body (short read) is retried.
   *
   * <p>The returned {@code error} is one of: {@code unsafe_part}, {@code http_<code>},
   * {@code too_large}, {@code empty}, {@code size_mismatch}, {@code timeout}, {@code refused},
   * {@code unknown_host}, {@code network}, {@code io}, {@code empty_read}, {@code enospc},
   * {@code interrupted}.
   */
  public static DownloadOutcome downloadToPartFile(
      String url, File partFile, ProgressListener listener) {
    return downloadToPartFile(
        url, partFile, listener, null, DOWNLOAD_MAX_TRIES, THREAD_SLEEPER, FILE_PART_OPENER,
        downloadDeadline(System.nanoTime()));
  }

  /**
   * v0.1.30: the same download with a retry-progress listener — before each retry pause the
   * listener receives (retry 1/2, 2/2) so the update card can show "다시 시도 1/2". Cancelling
   * the download interrupts the worker thread (Thread.interrupt()): the pause throws
   * InterruptedException and the core returns the final error {@code interrupted} without
   * leaving a .part file.
   */
  public static DownloadOutcome downloadToPartFile(
      String url, File partFile, ProgressListener listener, RetryListener retryListener) {
    return downloadToPartFile(
        url, partFile, listener, retryListener, DOWNLOAD_MAX_TRIES, THREAD_SLEEPER,
        FILE_PART_OPENER, downloadDeadline(System.nanoTime()));
  }

  /**
   * v0.1.30: the pure-Java download retry core. Each try calls {@link #downloadAttempt} on a
   * fresh <code>.part</code>; a failed try deletes its <code>.part</code> before the next try,
   * and the loop stops at once on ENOSPC or any non-retryable error (codes ranked by
   * {@link #isRetryableDownloadError(String)}). A successful try leaves the verified .part for
   * {@link #commitVerifiedPart}, which renames it and leaves no .part behind. The sleeper and
   * part opener are injectable so the desktop tests can record the backoff and simulate ENOSPC
   * without waiting.
   *
   * <p>v0.1.30: the core also honours the whole-download budget ({@link #downloadDeadline(long)},
   * checked in nanoseconds by {@link UpdateCheck#expired(long, long)}), reports each retry through
   * the optional {@link RetryListener} and stops at once when the worker thread was interrupted
   * ([다운로드 취소]): no further connection is opened and only a regular .part is removed.
   */
  static DownloadOutcome downloadToPartFile(
      String url,
      File partFile,
      ProgressListener listener,
      int maxTries,
      Sleeper sleeper,
      PartOpener opener) {
    return downloadToPartFile(
        url, partFile, listener, null, maxTries, sleeper, opener,
        downloadDeadline(System.nanoTime()));
  }

  /** v0.1.30: the full retry core — retry progress listener and an injectable deadline. */
  static DownloadOutcome downloadToPartFile(
      String url,
      File partFile,
      ProgressListener listener,
      RetryListener retryListener,
      int maxTries,
      Sleeper sleeper,
      PartOpener opener,
      long deadlineNanos) {
    final int tries = Math.max(1, maxTries);
    final int totalRetries = Math.max(0, tries - 1);
    DownloadOutcome last = new DownloadOutcome(false, "network", 0L, 0L, null, 1);
    for (int attempt = 1; attempt <= tries; attempt++) {
      // v0.1.30: a download cancelled before this try starts stops here (no new connection).
      if (Thread.currentThread().isInterrupted()) {
        deletePartFileQuietly(partFile);
        return new DownloadOutcome(false, "interrupted", 0L, 0L, null, attempt);
      }
      // v0.1.30: the whole download (all tries + pauses) shares one 3-minute budget.
      if (UpdateCheck.expired(deadlineNanos, System.nanoTime())) {
        deletePartFileQuietly(partFile);
        return new DownloadOutcome(false, "timeout", 0L, 0L, null, attempt);
      }
      if (attempt > 1 && listener != null) {
        // v0.1.30: a retry starts from zero — the progress row must not keep the last try's bytes.
        try {
          listener.onProgress(0L, -1L);
        } catch (RuntimeException ignored) {
        }
      }
      DownloadOutcome r;
      try {
        r = downloadAttempt(url, partFile, listener, opener, deadlineNanos);
      } catch (Error err) {
        // v0.1.30 audit: an unchecked Error (OOM …) must not leave a .part behind either.
        deletePartFileQuietly(partFile);
        throw err;
      }
      if (r.ok) {
        return new DownloadOutcome(true, null, r.bytes, r.total, r.sha256, attempt);
      }
      last = new DownloadOutcome(false, r.error, r.bytes, r.total, null, attempt);
      // v0.1.30: only our own regular .part is removed; the previous verified APK and any
      // symlink/directory planted at the .part path are never touched.
      deletePartFileQuietly(partFile);
      if (isSpaceFailure(r.error) || !isRetryableDownloadError(r.error) || attempt >= tries) {
        return last;
      }
      long pause = downloadRetryPauseMs(attempt);
      // v0.1.30: the budget must cover the pause — otherwise the next try is not started.
      if (UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()) <= pause) {
        return new DownloadOutcome(false, "timeout", 0L, 0L, null, attempt);
      }
      // v0.1.30: tell the UI which retry is about to run ("다시 시도 1/2") before the pause.
      if (retryListener != null) {
        try {
          retryListener.onRetry(attempt, totalRetries);
        } catch (RuntimeException ignored) {
        }
      }
      try {
        if (sleeper != null) sleeper.sleep(pause);
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
        deletePartFileQuietly(partFile);
        return new DownloadOutcome(false, "interrupted", 0L, 0L, null, attempt);
      }
      if (UpdateCheck.expired(deadlineNanos, System.nanoTime())) {
        deletePartFileQuietly(partFile);
        return new DownloadOutcome(false, "timeout", 0L, 0L, null, attempt);
      }
    }
    return last;
  }

  /**
   * v0.1.30: one download try (the previous v0.1.10 body). Validates every redirect hop, refuses
   * a declared Content-Length above {@link #MAX_APK_BYTES} before reading a byte, treats a
   * stream that keeps returning 0 as stalled ({@code empty_read}), and returns
   * {@code size_mismatch} when the body is cut short of its declared Content-Length (retried by
   * the caller). A write failure caused by a full volume becomes {@code enospc}.
   *
   * <p>v0.1.30: the try shares the whole-download budget ({@code deadlineNanos}) — the connect /
   * read timeouts shrink to the budget left ({@link UpdateCheck#hopTimeoutMs}), a spent budget
   * stops before the next connection opens (never a 0 infinite timeout), the read loop checks the
   * budget between chunks, and an interrupted worker ([다운로드 취소]) stops at the next hop or
   * chunk with {@code interrupted}. Every cleanup removes only a regular .part.
   */
  static DownloadOutcome downloadAttempt(
      String url, File partFile, ProgressListener listener, PartOpener opener, long deadlineNanos) {
    if (partFile == null || url == null || url.isEmpty()) {
      return new DownloadOutcome(false, "unsafe_part", 0L, 0L, null);
    }
    File dir = partFile.getParentFile();
    if (dir == null || isSymlink(dir) || !dir.isDirectory()) {
      return new DownloadOutcome(false, "unsafe_part", 0L, 0L, null);
    }
    if (isSymlink(partFile) || partFile.isDirectory()) {
      return new DownloadOutcome(false, "unsafe_part", 0L, 0L, null);
    }
    // v0.1.30: a download cancelled before the try starts opens no connection.
    if (Thread.currentThread().isInterrupted()) {
      return new DownloadOutcome(false, "interrupted", 0L, 0L, null);
    }
    HttpURLConnection conn = null;
    long declared = -1L;
    long written = 0L;
    // v0.1.30 audit (PadCTS v1.3.12 parity): the .part is removed in finally on EVERY non-success
    // exit — including an unchecked Error (OOM) — and only ever as a regular non-symlink file.
    boolean keepPart = false;
    try {
      // Start from a fresh regular .part file (a leftover regular file is deleted first, like
      // storeVerifiedApk: FileOutputStream truncates in place and could share an inode with a
      // hard-linked file).
      if (isSymlink(partFile) || partFile.exists()) {
        if (!partFile.delete() && partFile.exists()) {
          return new DownloadOutcome(false, "unsafe_part", 0L, 0L, null);
        }
      }
      if (isSymlink(partFile)) {
        return new DownloadOutcome(false, "unsafe_part", 0L, 0L, null);
      }
      String target = url;
      for (int hop = 0; hop < MAX_REDIRECT_HOPS; hop++) {
        // v0.1.30: a cancelled download stops between redirect hops (no further connection).
        if (Thread.currentThread().isInterrupted()) {
          return new DownloadOutcome(false, "interrupted", 0L, 0L, null);
        }
        // v0.1.30: the whole-download budget is judged in nanoseconds — no hop after it is spent.
        if (UpdateCheck.expired(deadlineNanos, System.nanoTime())) {
          return new DownloadOutcome(false, "timeout", 0L, 0L, null);
        }
        // v0.1.19 audit: every hop must stay on the GitHub release hosts (https) — or loopback for
        // the desktop tests. Other https hosts, plain http and scheme tricks are refused.
        if (!isAllowedDownloadUrl(target)) {
          return new DownloadOutcome(false, "unsafe_url", 0L, 0L, null);
        }
        URL u = new URL(target);
        // v0.1.30: each hop waits at most the budget left; 0 means the budget is gone — stop
        // before opening (setConnectTimeout(0) would wait forever).
        int hopTimeout =
            UpdateCheck.hopTimeoutMs(
                TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()));
        if (hopTimeout <= 0) return new DownloadOutcome(false, "timeout", 0L, 0L, null);
        conn = (HttpURLConnection) u.openConnection();
        conn.setConnectTimeout(hopTimeout);
        conn.setReadTimeout(
            UpdateCheck.hopTimeoutMs(
                DOWNLOAD_TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime())));
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setInstanceFollowRedirects(false);
        int code = conn.getResponseCode();
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
          String loc = conn.getHeaderField("Location");
          conn.disconnect();
          conn = null;
          if (loc == null || loc.isEmpty()) return new DownloadOutcome(false, "network", 0L, 0L, null);
          target = new URL(u, loc).toString();
          continue;
        }
        if (code != HttpURLConnection.HTTP_OK) {
          return new DownloadOutcome(false, "http_" + code, 0L, 0L, null);
        }
        try {
          declared = conn.getContentLengthLong();
        } catch (Exception ignored) {
          declared = -1L;
        }
        if (declared > MAX_APK_BYTES) return new DownloadOutcome(false, "too_large", 0L, declared, null);
        // v0.1.30: re-fit the read timeout to the budget left before the body starts.
        int bodyTimeout =
            UpdateCheck.hopTimeoutMs(
                DOWNLOAD_TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()));
        if (bodyTimeout <= 0) return new DownloadOutcome(false, "timeout", 0L, 0L, null);
        conn.setReadTimeout(bodyTimeout);
        long totalForText = declared > 0L ? declared : -1L;
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        InputStream in = conn.getInputStream();
        java.io.OutputStream out = null;
        try {
          out = opener == null ? new FileOutputStream(partFile) : opener.open(partFile);
          if (isSymlink(partFile) || !isRegularNoFollow(partFile)) {
            throw new IOException("unsafe_part");
          }
          byte[] buf = new byte[16 * 1024];
          int n;
          int zeroReads = 0;
          while ((n = in.read(buf)) >= 0) {
            // v0.1.30: [다운로드 취소] (worker interrupted) and the 3-minute budget stop the
            // body at the next chunk — a slowly dripping response cannot run forever.
            if (Thread.currentThread().isInterrupted()) throw new IOException("interrupted");
            if (UpdateCheck.expired(deadlineNanos, System.nanoTime())) {
              throw new IOException("timeout");
            }
            if (n == 0) {
              if (++zeroReads >= MAX_ZERO_READS) throw new IOException("empty_read");
              continue;
            }
            zeroReads = 0;
            if (written + n > MAX_APK_BYTES) {
              throw new IOException("too_large");
            }
            out.write(buf, 0, n);
            md.update(buf, 0, n);
            written += n;
            if (listener != null) {
              try {
                listener.onProgress(written, totalForText);
              } catch (RuntimeException ignored) {
              }
            }
          }
          if (out instanceof FileOutputStream) {
            ((FileOutputStream) out).getFD().sync();
          }
        } finally {
          try {
            if (out != null) out.close();
          } catch (IOException ignored) {
          }
          try {
            in.close();
          } catch (IOException ignored) {
          }
        }
        if (written == 0L) {
          deletePartFileQuietly(partFile);
          return new DownloadOutcome(false, "empty", 0L, Math.max(0L, declared), null);
        }
        if (declared > 0L && written != declared) {
          // v0.1.30: a body cut short of its declared Content-Length is a truncated download
          // (short read) — the retry core repeats it after the backoff.
          deletePartFileQuietly(partFile);
          return new DownloadOutcome(false, "size_mismatch", written, declared, null);
        }
        keepPart = true;
        return new DownloadOutcome(
            true, null, written, declared > 0L ? declared : written, hexOf(md.digest()));
      }
      return new DownloadOutcome(false, "network", 0L, 0L, null);
    } catch (Exception e) {
      String err;
      if (e instanceof java.net.SocketTimeoutException) err = "timeout";
      else if (e instanceof java.net.ConnectException) err = "refused";
      else if (e instanceof java.net.UnknownHostException) err = "unknown_host";
      else if (e instanceof IOException) {
        String msg = e.getMessage();
        if ("interrupted".equals(msg) || Thread.currentThread().isInterrupted()) err = "interrupted";
        else if ("timeout".equals(msg)) err = "timeout";
        // v0.1.30: a full volume (ENOSPC) is final and stops the retry loop at once.
        else if (isSpaceFailure(msg)) err = "enospc";
        else {
          err = ("too_large".equals(msg) || "empty_read".equals(msg) || "unsafe_part".equals(msg))
              ? msg
              : "io";
        }
      } else {
        err = "network";
      }
      return new DownloadOutcome(false, err, written, declared > 0L ? declared : 0L, null);
    } finally {
      if (conn != null) conn.disconnect();
      // v0.1.30: one cleanup point for every failure path (IOException, RuntimeException, Error /
      // OOM) — deletes only a regular, non-symlink .part and preserves a planted link/directory.
      if (!keepPart) deletePartFileQuietly(partFile);
    }
  }

  /**
   * v0.1.30 audit: deletes only a regular, non-symlink file at the .part path. A directory or a
   * symlink planted at the path is left alone (File.delete() would remove an empty directory).
   * v0.1.30: package-private so UpdateCenter cleans a leftover .part with the same rule, and the
   * only way AppUpdater deletes a .part anywhere (commitVerifiedPart included).
   */
  static void deletePartFileQuietly(File f) {
    if (f == null) return;
    try {
      if (isSymlink(f) || !isRegularNoFollow(f)) return;
      //noinspection ResultOfMethodCallIgnored
      f.delete();
    } catch (RuntimeException ignored) {
    }
  }

  /**
   * Streaming SHA-256 of a plain file (null for missing / linked / unreadable files).
   * v0.1.39 audit (PayCal v0.6.3 · PadCTS v1.3.19 parity): the file is opened with
   * LinkOption.NOFOLLOW_LINKS and re-checked as a regular file right after the open, so a path
   * swapped for a symbolic link between the pre-check and the open (TOCTOU) is refused instead
   * of hashing the link's target through a plain FileInputStream.
   */
  public static String sha256File(File file) {
    if (file == null || isSymlink(file) || !isRegularNoFollow(file)) return null;
    java.io.InputStream in = null;
    try {
      in = java.nio.file.Files.newInputStream(file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS);
      if (!isRegularNoFollow(file)) return null;
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] buf = new byte[16 * 1024];
      int n;
      while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
      return hexOf(md.digest());
    } catch (Exception e) {
      return null;
    } finally {
      if (in != null) {
        try {
          in.close();
        } catch (IOException ignored) {
        }
      }
    }
  }

  /**
   * v0.1.39 (PadCTS v1.3.19 · PayCal v0.6.3 parity): checks a cached pending APK on disk against
   * the SHA-256 recorded when it was verified. A missing file, a link, a special file, an empty
   * file, a file above {@link #MAX_APK_BYTES} or one whose bytes no longer match (for example a
   * different structurally valid ZIP swapped in under the same name) returns false so
   * {@code UpdateCenter.pendingApk} drops the corrupt file instead of offering an install.
   */
  public static boolean fileMatchesSha256(File file, String expectedHex) {
    if (file == null || isSymlink(file) || !isRegularNoFollow(file) || !isSha256Hex(expectedHex)) {
      return false;
    }
    long len = file.length();
    if (len <= 0L || len > MAX_APK_BYTES) return false;
    String actual = sha256File(file);
    return actual != null && !actual.isEmpty() && actual.equalsIgnoreCase(expectedHex);
  }

  /**
   * v0.1.39 (PadCTS v1.3.19 · PayCal v0.6.3 parity): remembers the pending APK's SHA-256
   * verification result keyed by path · size · modified time · expected digest, so redrawing the
   * UPDATE card (which calls pendingApk several times per render) does not hash the whole APK
   * again and again. A link, a special file or a bad digest is never cached and returns false.
   * {@link #hits} counts reused results and {@link #misses} counts real hashes (or refusals).
   */
  public static final class ShaMatchCache {
    private String key = "";
    private boolean matched;
    /** Times a stored result was reused without hashing the file again. */
    public int hits;
    /** Times the file was actually hashed (or refused before hashing). */
    public int misses;

    public synchronized boolean matches(File file, String expectedHex) {
      String k = cacheKey(file, expectedHex);
      if (k.isEmpty()) {
        key = "";
        matched = false;
        if (file == null || !isSha256Hex(expectedHex) || isSymlink(file) || !isRegularNoFollow(file)) {
          return false;
        }
        misses++;
        return fileMatchesSha256(file, expectedHex);
      }
      if (k.equals(key)) {
        hits++;
        return matched;
      }
      boolean ok = fileMatchesSha256(file, expectedHex);
      key = k;
      matched = ok;
      misses++;
      return ok;
    }

    /** Drops the remembered result (after a download completes or the pending file is deleted). */
    public synchronized void clear() {
      key = "";
      matched = false;
    }

    /** Cache key — path · size · modified time · expected digest; "" for links / bad files. */
    static String cacheKey(File file, String expectedHex) {
      if (file == null || !isSha256Hex(expectedHex)) return "";
      try {
        if (isSymlink(file) || !isRegularNoFollow(file)) return "";
        long len = file.length();
        long mtime = file.lastModified();
        if (len <= 0L || len > MAX_APK_BYTES || mtime <= 0L) return "";
        return file.getAbsolutePath()
            + "|" + len + "|" + mtime + "|" + expectedHex.toLowerCase(Locale.ROOT);
      } catch (RuntimeException e) {
        return "";
      }
    }
  }

  /**
   * v0.1.39 (PadCTS v1.3.20 · PadFont v1.3.17 · PayCal v0.6.4 parity): remembers the waiting
   * APK's short signing-key fingerprint (8…6 hex) and its match state against the installed app,
   * keyed by path · byte size · modified time, so redrawing the UPDATE card does not parse the
   * archive through PackageManager again for the same file. A different file (another path, size
   * or modified time) and an invalid path (null, link, directory, missing, zero bytes) clear the
   * remembered entry and return false, so a false answer never leaves an old fingerprint readable.
   */
  public static final class SignerCache {
    private String key = "";
    private String fingerprint = "";
    private int state = SIGNER_UNKNOWN;
    /** How many times the remembered fingerprint/state was reused without reading the archive. */
    public int hits;
    /** How many times a freshly read fingerprint/state was stored. */
    public int misses;

    /**
     * True when the remembered fingerprint/state still describe this file. A different file
     * (another path, size or modified time) and an invalid path (null, link, directory, missing,
     * zero bytes) clear the remembered entry and return false — a false answer never leaves an
     * old fingerprint readable through {@link #fingerprint()}.
     */
    public synchronized boolean matches(File file) {
      String k = cacheKey(file);
      if (k.isEmpty()) {
        key = "";
        fingerprint = "";
        state = SIGNER_UNKNOWN;
        return false;
      }
      if (k.equals(key)) {
        hits++;
        return true;
      }
      key = "";
      fingerprint = "";
      state = SIGNER_UNKNOWN;
      return false;
    }

    /** The remembered short fingerprint (8…6 hex) — "" when none matches the current file. */
    public synchronized String fingerprint() {
      return fingerprint;
    }

    /** The remembered signer state ({@link #SIGNER_UNKNOWN} · {@link #SIGNER_MATCH} · {@link #SIGNER_MISMATCH}). */
    public synchronized int state() {
      return state;
    }

    /**
     * Stores a freshly read fingerprint and signer state for {@code file}. A bad state becomes
     * {@link #SIGNER_UNKNOWN}; a fingerprint that is not the 8…6 hex shape becomes "". An invalid
     * file clears the cache instead of storing anything.
     */
    public synchronized void store(File file, String fp, int signerState) {
      String k = cacheKey(file);
      if (k.isEmpty()) {
        key = "";
        fingerprint = "";
        state = SIGNER_UNKNOWN;
        return;
      }
      misses++;
      key = k;
      fingerprint = isShortFingerprint(fp) ? fp.trim().toLowerCase(Locale.ROOT) : "";
      state =
          signerState == SIGNER_MATCH || signerState == SIGNER_MISMATCH
              ? signerState
              : SIGNER_UNKNOWN;
    }

    /** Drops the remembered result (no waiting APK, after [파일 지우기], a new download or install). */
    public synchronized void clear() {
      key = "";
      fingerprint = "";
      state = SIGNER_UNKNOWN;
    }

    /** Cache key — path · size · modified time; "" for links, directories, special or missing files. */
    static String cacheKey(File file) {
      if (file == null) return "";
      try {
        if (isSymlink(file) || !isRegularNoFollow(file)) return "";
        long len = file.length();
        long mtime = file.lastModified();
        if (len <= 0L || len > MAX_APK_BYTES || mtime <= 0L) return "";
        return file.getAbsolutePath() + "|" + len + "|" + mtime;
      } catch (RuntimeException e) {
        return "";
      }
    }
  }

  /**
   * v0.1.39 (PadFont v1.3.18 parity): manifest metadata read from the waiting APK archive —
   * version name, version code, minSdk and byte size. Fields the platform could not parse stay
   * 0 / "" instead of being guessed (the same values {@code UpdateCenter.pendingMeta} returned).
   */
  public static final class PendingMeta {
    public final int minSdk;
    public final long versionCode;
    public final String versionName;
    public final long sizeBytes;

    public PendingMeta(int minSdk, long versionCode, String versionName, long sizeBytes) {
      this.minSdk = Math.max(0, minSdk);
      this.versionCode = Math.max(0L, versionCode);
      this.versionName = versionName == null ? "" : versionName.trim();
      this.sizeBytes = Math.max(0L, sizeBytes);
    }
  }

  /**
   * v0.1.39 (v0.1.39 SignerCache · PadFont v1.3.18 PendingMetaCache parity): caches the waiting
   * APK's manifest metadata ({@link PendingMeta}) keyed by path · byte size · last-modified
   * millis so a card re-render reuses the remembered version · minSdk · size instead of parsing
   * the archive through PackageManager again. A symbolic link, directory, missing file, special
   * file or zero-byte file is never cached (and clears the remembered entry); a changed file
   * misses at once. {@link #hits} counts reused results, {@link #misses} counts fresh stores.
   */
  public static final class PendingMetaCache {
    private String key = "";
    private PendingMeta meta;
    /** How many times the remembered metadata was reused without reading the archive. */
    public int hits;
    /** How many times freshly read metadata was stored. */
    public int misses;

    /**
     * True when the remembered metadata still describes this file. A different file (another
     * path, size or modified time) and an invalid path (null, link, directory, missing, zero
     * bytes) clear the remembered entry and return false — a false answer never leaves old
     * metadata readable through {@link #meta()}.
     */
    public synchronized boolean matches(File file) {
      String k = SignerCache.cacheKey(file);
      if (k.isEmpty()) {
        key = "";
        meta = null;
        return false;
      }
      if (k.equals(key)) {
        hits++;
        return true;
      }
      key = "";
      meta = null;
      return false;
    }

    /** The remembered metadata — null when none matches the current file. */
    public synchronized PendingMeta meta() {
      return meta;
    }

    /**
     * Stores freshly read metadata for {@code file}. A null value or an invalid file (null, link,
     * directory, missing, zero bytes) clears the cache instead of storing anything.
     */
    public synchronized void store(File file, PendingMeta value) {
      String k = SignerCache.cacheKey(file);
      if (k.isEmpty() || value == null) {
        key = "";
        meta = null;
        return;
      }
      misses++;
      key = k;
      meta = value;
    }

    /** Drops the remembered metadata (no waiting APK, after [파일 지우기], a new download or install). */
    public synchronized void clear() {
      key = "";
      meta = null;
    }
  }

  /**
   * v0.1.40 (PayCal v0.6.7 · PadFont v1.3.20 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 대기 APK
   * 아카이브의 설치 호환성 필드 — 서명 캐시·메타 캐시와 같은 한 번의
   * {@code PackageManager.getPackageArchiveInfo} 읽기에서 함께 얻는다. 패키지 이름, 정규화한 서명
   * 이력 지문(콤마 결합·소문자·정렬·중복 제거), 버전 코드. 읽지 못한 항목은 "" / 0으로 두며 설치를
   * 막지 않는다({@link InstallCheck}).
   */
  public static final class InstallArchive {
    public final String packageName;
    public final String signers;
    public final long versionCode;

    public InstallArchive(String packageName, String signers, long versionCode) {
      String p = packageName == null ? "" : packageName.trim();
      this.packageName = p.length() > 255 ? p.substring(0, 255) : p;
      this.signers = signers == null ? "" : signers.trim().toLowerCase(Locale.ROOT);
      this.versionCode = Math.max(0L, versionCode);
    }
  }

  /**
   * v0.1.40 (PayCal v0.6.7 · PadFont v1.3.20 · PadCTS v1.3.22 · SmoothOS v0.6.2 패리티): 대기 APK의
   * 설치 호환성 필드({@link InstallArchive})를 경로·바이트 크기·수정 시각 키({@link
   * SignerCache#cacheKey})로 기억한다 — 설치 직전 호환성 검사가 카드가 이미 읽은 아카이브를 다시
   * {@code getPackageArchiveInfo}로 묻지 않는다. 심볼릭 링크·디렉터리·특수 파일·0바이트·없는 파일은
   * 캐시하지 않고 기억한 값도 지우며, 파일이 바뀌면 바로 미스다. {@link #hits}는 다시 읽지 않고
   * 재사용한 횟수, {@link #misses}는 새로 저장한 횟수다.
   */
  public static final class InstallArchiveCache {
    private String key = "";
    private InstallArchive value;
    /** 아카이브를 다시 읽지 않고 기억한 설치 필드를 재사용한 횟수. */
    public int hits;
    /** 새로 읽은 설치 필드를 저장한 횟수. */
    public int misses;

    /**
     * 기억한 설치 필드가 이 파일을 그대로 가리키면 참. 다른 파일(경로·크기·수정 시각)과 잘못된
     * 경로(null·링크·디렉터리·없는 파일·0바이트)는 기억한 값을 지우고 거짓 — 거짓 뒤에는
     * {@link #value()}로 옛 값이 보이지 않는다.
     */
    public synchronized boolean matches(File file) {
      String k = SignerCache.cacheKey(file);
      if (k.isEmpty()) {
        key = "";
        value = null;
        return false;
      }
      if (k.equals(key) && value != null) {
        hits++;
        return true;
      }
      key = "";
      value = null;
      return false;
    }

    /** 기억한 설치 필드 — 맞는 파일이 없으면 null. */
    public synchronized InstallArchive value() {
      return value;
    }

    /** 새로 읽은 설치 필드를 이 파일의 키로 기억한다. null 값·링크·비정상 파일이면 기억을 지운다. */
    public synchronized void store(File file, InstallArchive v) {
      String k = SignerCache.cacheKey(file);
      if (k.isEmpty() || v == null) {
        key = "";
        value = null;
        return;
      }
      misses++;
      key = k;
      value = v;
    }

    /** 기억한 설치 필드를 버린다(대기 APK 없음·[파일 지우기]·새 다운로드·설치 뒤 호출). */
    public synchronized void clear() {
      key = "";
      value = null;
    }
  }

  /** v0.1.39: true only for the 8…6 hex short-fingerprint shape (15 chars, ellipsis at 8). */
  public static boolean isShortFingerprint(String fp) {
    if (fp == null) return false;
    String s = fp.trim();
    if (s.length() != 15 || s.charAt(8) != '\u2026') return false;
    for (int i = 0; i < s.length(); i++) {
      if (i == 8) continue;
      char c = s.charAt(i);
      boolean hex =
          (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
      if (!hex) return false;
    }
    return true;
  }

  /**
   * v0.1.10: verifies a downloaded .part file BEFORE it replaces any existing APK, then commits
   * it with one atomic rename and cleans older PadRemote download files.
   *
   * <p>Order: regular .part inside a safe directory → size (expectedBytes when known, and the
   * {@link #MAX_APK_BYTES} cap) → SHA-256 recomputed from the file itself (not trusted from the
   * streaming pass) → APK structure ({@link #apkFileIntact}). Only when every check passes is
   * the destination replaced; a failed check deletes only the .part file and returns an error
   * tag so the previously verified APK stays intact and installable:
   * {@code bad_args}, {@code unsafe_dir}, {@code unsafe_part}, {@code missing_part},
   * {@code empty}, {@code too_large}, {@code size_mismatch}, {@code sha_mismatch}, {@code not_apk},
   * {@code rename_failed}.
   */
  public static String commitVerifiedPart(
      File dir, String fileName, String expectedShaHex, long expectedBytes) {
    return commitVerifiedPart(dir, fileName, expectedShaHex, expectedBytes, null);
  }

  /**
   * v0.1.39 (SmoothOS v0.5.5 parity): the same commit check, and when {@code actualShaOut} is a
   * non-empty array its first slot receives the hex SHA-256 actually computed from the .part
   * file (before a mismatched .part is deleted) — so the failed-download detail can show a short
   * expected / actual SHA prefix line. {@code null} keeps the v0.1.10 behaviour.
   */
  public static String commitVerifiedPart(
      File dir,
      String fileName,
      String expectedShaHex,
      long expectedBytes,
      String[] actualShaOut) {
    if (dir == null || !isSafeApkName(fileName) || !isSha256Hex(expectedShaHex)) return "bad_args";
    if (!updatesDirSafe(dir)) return "unsafe_dir";
    File tmp = new File(dir, fileName + ".part");
    File dest = new File(dir, fileName);
    if (!tmp.exists() || isSymlink(tmp) || !isRegularNoFollow(tmp)) return "unsafe_part";
    long size = tmp.length();
    if (size <= 0L) {
      deletePartFileQuietly(tmp);
      return "empty";
    }
    if (size > MAX_APK_BYTES) {
      deletePartFileQuietly(tmp);
      return "too_large";
    }
    if (expectedBytes > 0L && size != expectedBytes) {
      deletePartFileQuietly(tmp);
      return "size_mismatch";
    }
    String actual = sha256File(tmp);
    if (actualShaOut != null && actualShaOut.length > 0) {
      actualShaOut[0] = actual == null ? "" : actual;
    }
    if (actual == null || !actual.equalsIgnoreCase(expectedShaHex)) {
      deletePartFileQuietly(tmp);
      return "sha_mismatch";
    }
    if (!apkFileIntact(tmp)) {
      deletePartFileQuietly(tmp);
      return "not_apk";
    }
    if (isSymlink(dest)) {
      if (!dest.delete() && isSymlink(dest)) {
        deletePartFileQuietly(tmp);
        return "rename_failed";
      }
    }
    if (!tmp.renameTo(dest)) {
      if (dest.exists() && !dest.delete()) {
        deletePartFileQuietly(tmp);
        return "rename_failed";
      }
      if (!tmp.renameTo(dest)) {
        deletePartFileQuietly(tmp);
        return "rename_failed";
      }
    }
    cleanupOtherUpdateFiles(dir, fileName);
    return null;
  }

  /** Removes older PadRemote-*.apk downloads, stale .part files and orphan .idsig companions. */
  private static void cleanupOtherUpdateFiles(File dir, String keepName) {
    File[] old = dir.listFiles();
    if (old == null) return;
    for (File f : old) {
      if (f == null) continue;
      String n = f.getName();
      if (n.equals(keepName)) continue;
      boolean link = isSymlink(f);
      // v0.1.30 audit: regular files only (NOFOLLOW_LINKS); unrelated *.part files are preserved.
      if (!link && !isRegularNoFollow(f)) continue;
      boolean prefixed = n.startsWith(APK_PREFIX);
      boolean oldApk = prefixed && n.endsWith(APK_SUFFIX);
      boolean stalePart = prefixed && n.endsWith(APK_SUFFIX + ".part");
      boolean orphanIdsig = prefixed && n.endsWith(APK_SUFFIX + ".idsig");
      if (stalePart && !link
          && !isOrphanPartStale(f.lastModified(), System.currentTimeMillis(), ORPHAN_PART_MAX_AGE_MS)) {
        stalePart = false;
      }
      if (oldApk || stalePart || orphanIdsig) {
        //noinspection ResultOfMethodCallIgnored
        f.delete();
      }
    }
  }

  private static boolean isLoopbackHost(String host) {
    if (host == null) return false;
    String h = host.trim().toLowerCase(Locale.ROOT);
    return h.equals("localhost") || h.equals("127.0.0.1") || h.equals("::1") || h.equals("[::1]");
  }

  /**
   * v0.1.4: reads the downloaded APK body into memory. A stream that keeps returning 0 is
   * stalled: up to MAX_ZERO_READS consecutive empty reads are tolerated, then the download fails
   * with IOException("empty read") instead of silently returning a truncated APK. Returns null
   * when the body exceeds MAX_APK_BYTES.
   */
  static byte[] readDownloadBody(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[16 * 1024];
    int n;
    int zeroReads = 0;
    while ((n = in.read(buf)) >= 0) {
      if (n == 0) {
        if (++zeroReads >= MAX_ZERO_READS) throw new IOException("empty read");
        continue;
      }
      zeroReads = 0;
      out.write(buf, 0, n);
      if (out.size() > MAX_APK_BYTES) return null;
    }
    return out.toByteArray();
  }

  /**
   * v0.1.4: reads a response body text. A stream that keeps returning 0 is stalled (read()
   * contract: non-empty read blocks until a byte or EOF) — it is tolerated for a few reads and
   * then fails with IOException("empty read") instead of silently returning a truncated body.
   */
  static String readText(InputStream in) throws IOException {
    return readText(in, Long.MAX_VALUE);
  }

  /**
   * v0.1.30 (SmoothOS v0.4.8 · PayCal v0.5.4 cross-patch): reads a response body while checking
   * the check deadline between reads — once the budget is gone a slow drip response is cut with
   * {@code IOException("timeout")}. {@link Long#MAX_VALUE} means no limit (the old behaviour).
   */
  static String readText(InputStream in, long deadlineNanos) throws IOException {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buf = new byte[8 * 1024];
      int n;
      int zeroReads = 0;
      while (true) {
        if (UpdateCheck.expired(deadlineNanos, System.nanoTime())) throw new IOException("timeout");
        n = in.read(buf);
        if (n < 0) break;
        if (n == 0) {
          if (++zeroReads >= MAX_ZERO_READS) throw new IOException("empty read");
          continue;
        }
        zeroReads = 0;
        out.write(buf, 0, n);
        if (out.size() > 2 * 1024 * 1024) break;
      }
      return new String(out.toByteArray(), "UTF-8");
    } finally {
      in.close();
    }
  }
}
