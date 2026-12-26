// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.7 — JSON backup restore summary: what changed compared with this device before
// the restore (pure Java, no Android imports).
package dev.warage.padremote;

/**
 * v0.1.7: the restore result card already counts added / updated / skipped entries. This helper
 * adds a short <b>difference summary against this device before the restore</b>:
 *
 * <pre>
 * 복원 전 이 기기: PC 1대 · URL 칩 2개 · 단축키 칩 1개
 * 달라진 점: PC 1 → 2대 (+1) · URL 칩 2 → 3개 (+1)
 *
 * 이번에 복원한 백업: 2026-12-26 15:40 · PC 2대 · URL 칩 1개 · 단축키 칩 1개
 * </pre>
 *
 * <ul>
 *   <li>{@link #beforeSection} compares the valid, capped counts a backup would have written
 *       before the restore with the counts after it (only the items that changed are listed).</li>
 *   <li>When the counts are all equal the content fingerprint
 *       ({@link RemoteBackup#backupSignature}) decides: equal → "nothing changed", different
 *       (a label, host, chip URL or trackpad setting changed) → the content-changed line.</li>
 *   <li>{@link #backupSection} shows the restored file's own export stamp when it carries one —
 *       formatted by {@link RemoteBackup#exportedAtLabel(long)}, always 16 characters
 *       {@code yyyy-MM-dd HH:mm} for 0..{@link RemoteBackup#MAX_AT_MS} even at UTC+14.</li>
 * </ul>
 *
 * <p>Every string comes from {@link Lang} so the six in-app languages stay in sync; the PWA
 * ({@code pc-server/web/app.js}) renders the same Korean lines with its own
 * {@code restoreDeltaText}.
 */
public final class RestoreDelta {
  private RestoreDelta() {}

  /** Counts line: "PC 2대 · URL 칩 1개 · 단축키 칩 1개" (negative numbers are read as 0). */
  public static String counts(int profiles, int urlChips, int keyChips) {
    return Lang.f(
        "backup_delta_counts",
        String.valueOf(nz(profiles)),
        String.valueOf(nz(urlChips)),
        String.valueOf(nz(keyChips)));
  }

  /** Counts line for a snapshot (the same validation and caps exportJson applies). */
  public static String counts(RemoteBackup.Backup backup) {
    RemoteBackup.ExportCounts c = RemoteBackup.counts(backup);
    return counts(c.profiles, c.urlChips, c.keyChips);
  }

  /** Signed delta: "+3" · "-2" · "0". */
  public static String signed(int delta) {
    if (delta > 0) return "+" + delta;
    if (delta < 0) return "-" + (-delta);
    return "0";
  }

  /**
   * Only the items whose count changed: "PC 1 → 2대 (+1) · URL 칩 2 → 3개 (+1)". Empty when all
   * three counts are equal.
   */
  public static String changedItems(
      int p0, int u0, int k0, int p1, int u1, int k1) {
    StringBuilder sb = new StringBuilder();
    appendChange(sb, "backup_delta_pc", p0, p1);
    appendChange(sb, "backup_delta_url", u0, u1);
    appendChange(sb, "backup_delta_key", k0, k1);
    return sb.toString();
  }

  private static void appendChange(StringBuilder sb, String key, int before, int after) {
    int b = nz(before);
    int a = nz(after);
    if (b == a) return;
    if (sb.length() > 0) sb.append(" · ");
    sb.append(Lang.f(key, String.valueOf(b), String.valueOf(a), signed(a - b)));
  }

  /**
   * The two lines against this device before the restore:
   * "복원 전 이 기기: …" and "달라진 점: …". When the counts are all equal, the content
   * fingerprints of {@code before} and {@code after} decide between the "nothing changed" line
   * and the content-changed line.
   */
  public static String beforeSection(
      RemoteBackup.Backup before, RemoteBackup.Backup after) {
    RemoteBackup.ExportCounts b = RemoteBackup.counts(before);
    RemoteBackup.ExportCounts a = RemoteBackup.counts(after);
    String changed = changedItems(b.profiles, b.urlChips, b.keyChips, a.profiles, a.urlChips, a.keyChips);
    String detail;
    if (!changed.isEmpty()) {
      detail = changed;
    } else {
      String sig0 = RemoteBackup.backupSignature(before);
      String sig1 = RemoteBackup.backupSignature(after);
      if (!sig0.isEmpty() && sig0.equals(sig1)) detail = Lang.t("backup_delta_none");
      else detail = Lang.t("backup_delta_content");
    }
    return Lang.f("backup_delta_before", counts(b.profiles, b.urlChips, b.keyChips))
        + "\n"
        + Lang.f("backup_delta_changed", detail);
  }

  /**
   * One line naming the restored backup's own export time and counts, or "" when the file has no
   * usable {@code exportedAt} stamp.
   */
  public static String backupSection(RemoteBackup.Backup restored) {
    if (restored == null) return "";
    String when = RemoteBackup.exportedAtLabel(restored.exportedAtMs);
    if (when.isEmpty()) return "";
    return Lang.f("backup_delta_restored", when, counts(restored));
  }

  /**
   * The whole block appended to the restore result: the before-restore comparison and, when the
   * restored file carries an export stamp, the restored-backup line.
   */
  public static String summaryBlock(
      RemoteBackup.Backup before, RemoteBackup.Backup restored, RemoteBackup.Backup after) {
    StringBuilder sb = new StringBuilder(beforeSection(before, after));
    String backup = backupSection(restored);
    if (!backup.isEmpty()) sb.append("\n\n").append(backup);
    return sb.toString();
  }

  private static int nz(int n) {
    return Math.max(0, n);
  }
}
