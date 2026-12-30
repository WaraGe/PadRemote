// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.43 — cache/updates 저장 공간 정리 안내(받아 둔 업데이트 파일 + 오래된 .idsig/.part 잔존 용량을
// 십진 KB·MB로 보여 주고 원탭 정리) — NOFOLLOW·디렉터리 안전 — 순수 Java(Android 의존 없음).
// NextStop v0.1.42 · PadFont v1.3.23 · PadGuard v0.3.16 · PadCTS v1.3.26 · SmoothOS v0.6.5 패리티.
package dev.warage.padremote;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * v0.1.43 (NextStop v0.1.42 · PadFont v1.3.23 · PadGuard v0.3.16 · PadCTS v1.3.26 · SmoothOS
 * v0.6.5 parity): finds leftover {@code .idsig}/{@code .part} files in the app's
 * {@code cache/updates} directory, reports their size in decimal KB/MB and cleans them in one
 * tap. Pure Java, no Android imports.
 *
 * <ul>
 *   <li>{@link #scan(File, String, long)} — returns the leftovers ordered by name. Only
 *       {@code PadRemote-*.apk.idsig} and {@code PadRemote-*.apk.part} are targets. The
 *       companions of the waiting APK ({@code <pending>.idsig} · {@code <pending>.part}) and a
 *       recent (younger than six hours, {@link AppUpdater#ORPHAN_PART_MAX_AGE_MS})
 *       {@code .part} are left alone so a running download or a pending install never races the
 *       cleanup.</li>
 *   <li>Symbolic links are never followed (NOFOLLOW) — a link counts as 0 bytes and only the link
 *       itself is removed. Real directories and special files are neither counted nor deleted
 *       (directory safe). A directory that is itself a link or not a directory is never
 *       touched.</li>
 *   <li>{@link #clean(File, String, long)} — removes only what a fresh {@link #scan} still
 *       finds, and only when the entry is a link or a regular file (NOFOLLOW): the link/file
 *       itself is unlinked. Returns the removed count, freed bytes and failure count.</li>
 *   <li>{@link #spaceLine(boolean, long, int, long)} — the one caption line on the card,
 *       {@code 저장 공간 정리 · 받아 둔 업데이트 파일 695.45 KB · 오래된 .idsig/.part 2건 3.15 KB}.
 *       Decimal units only ({@link AppUpdater#formatBytes(long)}).</li>
 * </ul>
 */
final class UpdateStorage {
  private UpdateStorage() {}

  /** Upper bound of directory entries inspected in one scan — a huge directory never stalls a render. */
  static final int MAX_SCAN_FILES = 512;

  /** One leftover entry. {@code symlink} means the link itself (size 0); {@code part} marks `.part`. */
  static final class Leftover {
    final String name;
    final long sizeBytes;
    final boolean symlink;
    final boolean part;

    Leftover(String name, long sizeBytes, boolean symlink, boolean part) {
      this.name = name == null ? "" : name;
      this.sizeBytes = Math.max(0L, sizeBytes);
      this.symlink = symlink;
      this.part = part;
    }
  }

  /** Result of a one-tap cleanup — removed count · freed bytes · failed count. */
  static final class CleanResult {
    final int removedCount;
    final long freedBytes;
    final int failedCount;

    CleanResult(int removedCount, long freedBytes, int failedCount) {
      this.removedCount = Math.max(0, removedCount);
      this.freedBytes = Math.max(0L, freedBytes);
      this.failedCount = Math.max(0, failedCount);
    }
  }

  /** True for a plain PadRemote APK file name — the only shape a pending name may protect. */
  static boolean safePendingName(String name) {
    if (!AppUpdater.isSafeApkName(name)) return false;
    return name.startsWith(AppUpdater.APK_PREFIX) && name.endsWith(AppUpdater.APK_SUFFIX);
  }

  /**
   * Leftover {@code .idsig}/{@code .part} entries (ordered by name). A directory that is a link
   * or not a directory gives an empty list. Only a safe pending name protects its companions.
   */
  static List<Leftover> scan(File dir, String pendingFileName, long nowMs) {
    List<Leftover> out = new ArrayList<>();
    if (dir == null || AppUpdater.isSymlink(dir) || !dir.isDirectory()) {
      return Collections.unmodifiableList(out);
    }
    File[] files = dir.listFiles();
    if (files == null) return Collections.unmodifiableList(out);
    String keep = safePendingName(pendingFileName) ? pendingFileName : "";
    int seen = 0;
    for (File f : files) {
      if (f == null) continue;
      if (++seen > MAX_SCAN_FILES) break;
      boolean link = AppUpdater.isSymlink(f);
      // Directories and special files (FIFO etc.) are neither counted nor deleted. A link is
      // seen only as the link itself (NOFOLLOW).
      if (!link && !AppUpdater.isRegularNoFollow(f)) continue;
      String n = f.getName();
      if (!n.startsWith(AppUpdater.APK_PREFIX)) continue;
      boolean idsig = n.endsWith(AppUpdater.APK_SUFFIX + ".idsig");
      boolean part = n.endsWith(AppUpdater.APK_SUFFIX + ".part");
      if (!idsig && !part) continue;
      // A waiting APK's companion may be used by the pending install right now — keep it.
      if (!keep.isEmpty() && (n.equals(keep + ".idsig") || n.equals(keep + ".part"))) continue;
      if (part && !link) {
        // Leave a recent .part alone so the cleanup never races an in-flight download.
        long modified = f.lastModified();
        if (modified <= 0L || nowMs - modified < AppUpdater.ORPHAN_PART_MAX_AGE_MS) continue;
      }
      long size = link ? 0L : regularFileSizeNoFollow(f);
      out.add(new Leftover(n, size, link, part));
    }
    Collections.sort(
        out,
        new Comparator<Leftover>() {
          @Override
          public int compare(Leftover a, Leftover b) {
            return a.name.compareTo(b.name);
          }
        });
    return Collections.unmodifiableList(out);
  }

  /** Total bytes of the leftover list (for the decimal size label). Null counts as 0. */
  static long totalBytes(List<Leftover> leftovers) {
    if (leftovers == null) return 0L;
    long sum = 0L;
    for (Leftover l : leftovers) {
      if (l == null) continue;
      sum += Math.max(0L, l.sizeBytes);
    }
    return sum;
  }

  /**
   * One-tap cleanup — deletes only what a fresh scan still finds. A directory that is a link or
   * not a directory is untouched and returns 0 removed. A link is unlinked alone, a regular file
   * (NOFOLLOW) is deleted, and anything that became a directory/special file after the scan
   * counts as a failure.
   */
  static CleanResult clean(File dir, String pendingFileName, long nowMs) {
    if (dir == null || AppUpdater.isSymlink(dir) || !dir.isDirectory()) {
      return new CleanResult(0, 0L, 0);
    }
    List<Leftover> found = scan(dir, pendingFileName, nowMs);
    int removed = 0;
    int failed = 0;
    long freed = 0L;
    for (Leftover l : found) {
      if (l == null) continue;
      File f = new File(dir, l.name);
      boolean link = AppUpdater.isSymlink(f);
      if (!link && !AppUpdater.isRegularNoFollow(f)) {
        failed++;
        continue;
      }
      if (deleteEntry(f)) {
        removed++;
        freed += Math.max(0L, l.sizeBytes);
      } else {
        failed++;
      }
    }
    return new CleanResult(removed, freed, failed);
  }

  /** Byte size of a regular file read without following links — 0 for a link/directory/special. */
  static long regularFileSizeNoFollow(File f) {
    try {
      if (f == null) return 0L;
      BasicFileAttributes a =
          Files.readAttributes(
              f.toPath(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
      return a.isRegularFile() ? Math.max(0L, a.size()) : 0L;
    } catch (IOException | RuntimeException e) {
      return 0L;
    }
  }

  /** Deletes the link itself or a regular file without ever following a symbolic link. */
  private static boolean deleteEntry(File f) {
    try {
      if (AppUpdater.isSymlink(f)) return f.delete();
      if (AppUpdater.isRegularNoFollow(f)) return f.delete();
      return false;
    } catch (RuntimeException e) {
      return false;
    }
  }

  /**
   * The storage cleanup caption line — {@code 저장 공간 정리 · 받아 둔 업데이트 파일 695.45 KB ·
   * 오래된 .idsig/.part 2건 3.15 KB}. Empty when neither a waiting file nor a leftover exists.
   * With only a waiting file it ends with {@code · 오래된 .idsig/.part 없음}; with only
   * leftovers it omits the waiting-file part.
   */
  static String spaceLine(
      boolean hasPending, long pendingBytes, int leftoverCount, long leftoverBytes) {
    if (!hasPending && leftoverCount <= 0) return "";
    StringBuilder sb = new StringBuilder(Lang.t("update_storage_title"));
    if (hasPending) {
      sb.append(" \u00b7 ")
          .append(
              Lang.f(
                  "update_storage_pending",
                  pendingBytes > 0L ? AppUpdater.formatBytes(pendingBytes) : "0 B"));
    }
    if (leftoverCount > 0) {
      sb.append(" \u00b7 ")
          .append(
              Lang.f(
                  "update_storage_leftovers",
                  leftoverCount,
                  AppUpdater.formatBytes(Math.max(0L, leftoverBytes))));
    } else if (hasPending) {
      sb.append(" \u00b7 ").append(Lang.t("update_storage_none_left"));
    }
    return sb.toString();
  }

  /** TalkBack description of the cleanup button — {@code 오래된 .idsig·.part 파일 2건 (3.15 KB) 정리}. */
  static String cleanButtonA11y(int leftoverCount, long leftoverBytes) {
    if (leftoverCount <= 0) return "";
    return Lang.f(
        "update_storage_clean_a11y",
        leftoverCount,
        AppUpdater.formatBytes(Math.max(0L, leftoverBytes)));
  }

  /** Toast after a one-tap cleanup — honest nothing-to-clean · all cleaned · partial failure. */
  static String cleanToast(int removedCount, long freedBytes, int failedCount) {
    if (removedCount <= 0 && failedCount <= 0) return Lang.t("update_storage_toast_none");
    if (removedCount <= 0) return Lang.t("update_storage_toast_failed");
    if (failedCount > 0) {
      return Lang.f("update_storage_toast_partial", removedCount, failedCount);
    }
    return Lang.f(
        "update_storage_toast_cleaned",
        removedCount,
        AppUpdater.formatBytes(Math.max(0L, freedBytes)));
  }
}
