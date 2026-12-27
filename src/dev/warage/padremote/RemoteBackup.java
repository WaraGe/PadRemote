// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java JSON backup for PC profiles, quick chips and trackpad settings (v0.0.5).
package dev.warage.padremote;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One small JSON document that carries a user's PadRemote setup between phones or as a personal
 * backup: saved PC profiles (host / port / MAC and — only when the user opts in — the pairing
 * token), quick URL chips, shortcut chips and the trackpad settings (cursor / scroll sensitivity,
 * tap click, natural scroll, haptics).
 *
 * <p>No Android imports: the desktop JVM tests drive the exact exporter, parser and merge rules.
 * Security rules:
 * <ul>
 *   <li>Tokens are <b>excluded by default</b>: {@link Backup#includeTokens} defaults to false and
 *       {@link #exportJson(Backup)} writes an empty {@code "token"} string unless it is true.
 *       On import an empty token keeps the token already stored for that host:port (or id), so a
 *       token-free backup never wipes a working connection.
 *   <li>Every imported value is re-validated by the same code the UI uses ({@link PcProfiles},
 *       {@link QuickChips}, {@link RemoteLink}, {@link TrackpadMath}); unknown schemes/actions
 *       and malformed hosts are skipped, never trusted.
 *   <li>Input is capped at {@link #MAX_BYTES} and nesting at {@link #MAX_DEPTH}, so a corrupt or
 *       hostile file cannot exhaust memory or overflow the parser stack.
 * </ul>
 */
public final class RemoteBackup {
  /** Marker written as "app" so a random JSON file is not imported as a backup. */
  public static final String APP_ID = "PadRemote";
  /** Current backup format version (refuse anything newer). */
  public static final int FORMAT_VERSION = 1;
  /**
   * v0.0.9: schema identifier written next to the version ({@code "PadRemote.backup.v1"}).
   * Older v1 backups written before v0.0.9 have no {@code schema} member and still import; a
   * document whose top-level {@code schema} carries any other value is refused instead of being
   * guessed at.
   */
  public static final String SCHEMA = "PadRemote.backup.v1";
  /** Maximum size of a backup file read or written. */
  public static final int MAX_BYTES = 262144;
  /**
   * Maximum JSON nesting depth accepted while parsing (a backup document is only 3 levels deep;
   * v0.0.8 regression tests pin that 17+ levels — including 64-level and 100,000-level input —
   * are refused cleanly as null without a StackOverflowError). v0.0.9 re-confirms that any nesting
   * deeper than 64 levels (65, 100,000) is refused as well; the 16-level limit is stricter
   * because a real backup never nests more than 3 levels (root → profiles → profile).
   */
  public static final int MAX_DEPTH = 16;
  /**
   * v0.1.7: the latest timestamp (ms) a backup file may carry — 9999-12-31 23:59 in UTC+14:00,
   * so the local date {@code yyyy-MM-dd HH:mm} is always 16 characters with a four-digit year in
   * EVERY time zone (UTC, KST, UTC+14, UTC−12, New York). A 16+ digit stamp (e.g.
   * 9999999999999999) used to be accepted and formatted as a 5–8 digit year; parse() now treats
   * anything above this bound as corrupt, and exportJson()/exportedAtLabel() clamp to it.
   */
  public static final long MAX_AT_MS = 253402300799999L - 14L * 60L * 60L * 1000L; // 9999-12-31 23:59 UTC+14

  private RemoteBackup() {}

  /** Parsed / built backup content. Mutable while the UI fills it before export. */
  public static final class Backup {
    public List<PcProfiles.Profile> profiles = new ArrayList<>();
    public List<QuickChips.Chip> urlChips = new ArrayList<>();
    public List<QuickChips.Chip> keyChips = new ArrayList<>();
    public int cursorSens = TrackpadMath.SENS_DEFAULT;
    public int scrollSens = TrackpadMath.SENS_DEFAULT;
    public boolean tapClick = true;
    public boolean naturalScroll = true;
    public boolean haptics = true;
    /** False by default: the pairing token is never written unless the user explicitly opts in. */
    public boolean includeTokens = false;
    /** v0.0.9: the document's top-level {@code exportedAt} (ms since epoch), 0 when absent. */
    public long exportedAtMs = 0L;
    /** v0.0.6: entries skipped while parsing (invalid / duplicate / over the cap). */
    public RestoreSummary parseSummary = new RestoreSummary();
  }

  /**
   * v0.0.6: what a backup restore actually did, for the result card. Counts every imported entry
   * as added, updated or skipped, and gives the skip reasons separately (invalid/duplicate
   * entries vs. entries dropped because a limit — 12 PCs, 8 URL chips, 8 shortcut chips — was
   * reached). {@code skippedInvalid + skippedDuplicate + skippedCap} always equals
   * {@code profilesSkipped + urlChipsSkipped + keyChipsSkipped}.
   */
  public static final class RestoreSummary {
    public int profilesAdded;
    public int profilesUpdated;
    public int profilesSkipped;
    public int urlChipsAdded;
    public int urlChipsUpdated;
    public int urlChipsSkipped;
    public int keyChipsAdded;
    public int keyChipsUpdated;
    public int keyChipsSkipped;
    /** Skipped because the value was malformed (bad host/port/url/action, wrong JSON type). */
    public int skippedInvalid;
    /** Skipped because the same chip value was already present (or repeated in the file). */
    public int skippedDuplicate;
    /** Skipped because the profile / chip limit was already full. */
    public int skippedCap;
    /** True when the five trackpad settings were applied from the backup. */
    public boolean settingsApplied;

    public int added() {
      return profilesAdded + urlChipsAdded + keyChipsAdded;
    }

    public int updated() {
      return profilesUpdated + urlChipsUpdated + keyChipsUpdated;
    }

    public int skipped() {
      return profilesSkipped + urlChipsSkipped + keyChipsSkipped;
    }

    public boolean changed() {
      return added() + updated() > 0;
    }

    public void add(RestoreSummary other) {
      if (other == null) return;
      profilesAdded += other.profilesAdded;
      profilesUpdated += other.profilesUpdated;
      profilesSkipped += other.profilesSkipped;
      urlChipsAdded += other.urlChipsAdded;
      urlChipsUpdated += other.urlChipsUpdated;
      urlChipsSkipped += other.urlChipsSkipped;
      keyChipsAdded += other.keyChipsAdded;
      keyChipsUpdated += other.keyChipsUpdated;
      keyChipsSkipped += other.keyChipsSkipped;
      skippedInvalid += other.skippedInvalid;
      skippedDuplicate += other.skippedDuplicate;
      skippedCap += other.skippedCap;
      settingsApplied = settingsApplied || other.settingsApplied;
    }
  }

  /**
   * v0.1.0: how many entries {@link #exportJson} actually wrote (invalid entries and entries over
   * the per-list caps are skipped there, so the plain input sizes can differ). Used by the export
   * result toast / notice ("PC 프로필 N개 · 칩 M개").
   */
  public static final class ExportCounts {
    public int profiles;
    public int urlChips;
    public int keyChips;

    public int chips() {
      return urlChips + keyChips;
    }
  }

  /** v0.1.0: counts the profiles and chips {@link #exportJson(Backup)} writes for {@code backup}. */
  public static ExportCounts countExport(Backup backup) {
    Backup b = backup == null ? new Backup() : backup;
    ExportCounts c = new ExportCounts();
    for (PcProfiles.Profile p : b.profiles) {
      if (p == null || c.profiles >= PcProfiles.MAX_PROFILES) continue;
      if (!RemoteLink.isValidHost(p.host) || !RemoteLink.isValidPort(p.port)) continue;
      c.profiles++;
    }
    if (b.urlChips != null) {
      for (QuickChips.Chip raw : b.urlChips) {
        if (raw == null || c.urlChips >= QuickChips.MAX) continue;
        if (raw.url != true) continue;
        if (QuickChips.urlChip(raw.label, raw.value) == null) continue;
        c.urlChips++;
      }
    }
    if (b.keyChips != null) {
      for (QuickChips.Chip raw : b.keyChips) {
        if (raw == null || c.keyChips >= QuickChips.MAX) continue;
        if (raw.url) continue;
        if (QuickChips.keyChip(raw.label, raw.value) == null) continue;
        c.keyChips++;
      }
    }
    return c;
  }

  /** Suggested file name ("PadRemote-backup-20261226-0452.json"). */
  public static String fileName(long nowMs) {
    String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(new Date(nowMs));
    return "PadRemote-backup-" + stamp + ".json";
  }

  /**
   * v0.1.5: one-line status for the backup card — when the last JSON backup was exported and
   * how many PCs are saved ("마지막 JSON 백업: 12월 26일 16:05 (방금 전) · 저장된 PC 2대"). An
   * install that never exported shows "아직 없음" instead of a date. The clock is a parameter so
   * the desktop JVM tests can pin it.
   *
   * <p>v0.1.6: with a change state the line also says whether the saved setup still matches the
   * backup ("지금과 같음") or has changed since ("이후 변경됨"). The two-argument change hint
   * constants below are what {@link #backupChangeState} returns; {@link #BACKUP_CHANGE_UNKNOWN}
   * (no fingerprint stored yet, e.g. a backup exported before v0.1.6) adds nothing.
   */
  public static final int BACKUP_CHANGE_UNKNOWN = 0;
  public static final int BACKUP_CHANGE_SAME = 1;
  public static final int BACKUP_CHANGE_CHANGED = 2;

  public static String lastBackupLine(long lastBackupMs, int profileCount, long nowMs) {
    return lastBackupLine(lastBackupMs, profileCount, nowMs, BACKUP_CHANGE_UNKNOWN);
  }

  /** Same line with the v0.1.6 "지금과 같음" / "이후 변경됨" suffix when a backup was exported. */
  public static String lastBackupLine(
      long lastBackupMs, int profileCount, long nowMs, int changeState) {
    String when;
    if (lastBackupMs <= 0L) {
      when = Lang.t("backup_last_never");
    } else {
      when = localStamp(lastBackupMs) + " (" + ProfileStatus.ageText(nowMs, lastBackupMs) + ")";
    }
    String line = Lang.f("backup_last_line", when, String.valueOf(Math.max(0, profileCount)));
    if (lastBackupMs > 0L) {
      if (changeState == BACKUP_CHANGE_SAME) line += " · " + Lang.t("backup_same_now");
      else if (changeState == BACKUP_CHANGE_CHANGED) line += " · " + Lang.t("backup_changed_since");
    }
    return line;
  }

  /**
   * v0.1.6: a SHA-256 fingerprint of everything {@link #exportJson} writes for this device — the
   * profiles and chips that pass the same validation and per-list caps (invalid entries and
   * extras over the cap are skipped), and the five trackpad settings. The pairing token is not
   * part of it (a backup leaves tokens out by default) and neither is the export time, so the
   * fingerprint stored at export can be compared with the device's current setup: any change to
   * a PC profile (count, label, host, port, MAC), a URL / shortcut chip, or a trackpad setting
   * moves it.
   */
  public static String backupSignature(Backup backup) {
    Backup b = backup == null ? new Backup() : backup;
    StringBuilder sb = new StringBuilder(256);
    sb.append("v1\n");
    int written = 0;
    for (PcProfiles.Profile p : b.profiles) {
      if (p == null || written >= PcProfiles.MAX_PROFILES) continue;
      if (!RemoteLink.isValidHost(p.host) || !RemoteLink.isValidPort(p.port)) continue;
      appendField(sb, "P");
      appendField(sb, profileId(p));
      appendField(sb, p.label);
      appendField(sb, p.host);
      appendField(sb, String.valueOf(p.port));
      appendField(sb, p.mac);
      sb.append('\n');
      written++;
    }
    appendChipSignature(sb, "U", b.urlChips, true);
    appendChipSignature(sb, "K", b.keyChips, false);
    appendField(sb, "S");
    appendField(sb, String.valueOf(TrackpadMath.clampSensitivity(b.cursorSens)));
    appendField(sb, String.valueOf(TrackpadMath.clampSensitivity(b.scrollSens)));
    appendField(sb, String.valueOf(b.tapClick));
    appendField(sb, String.valueOf(b.naturalScroll));
    appendField(sb, String.valueOf(b.haptics));
    sb.append('\n');
    return AppUpdater.sha256Hex(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  /** Length-prefixed field so arbitrary labels can never run into the next value. */
  private static void appendField(StringBuilder sb, String value) {
    String v = value == null ? "" : value;
    sb.append(v.length()).append(':').append(v).append('|');
  }

  private static void appendChipSignature(
      StringBuilder sb, String tag, List<QuickChips.Chip> list, boolean wantUrl) {
    int written = 0;
    if (list == null) return;
    for (QuickChips.Chip raw : list) {
      if (raw == null || written >= QuickChips.MAX) continue;
      if (raw.url != wantUrl) continue;
      QuickChips.Chip c =
          wantUrl ? QuickChips.urlChip(raw.label, raw.value) : QuickChips.keyChip(raw.label, raw.value);
      if (c == null) continue;
      appendField(sb, tag);
      appendField(sb, c.label);
      appendField(sb, c.value);
      sb.append('\n');
      written++;
    }
  }

  /**
   * v0.1.6: compares the fingerprint saved at the last export with the current setup. Returns
   * {@link #BACKUP_CHANGE_UNKNOWN} when no fingerprint was ever saved (never exported, or an
   * export from before v0.1.6), {@link #BACKUP_CHANGE_SAME} when the setup still matches the
   * backup, otherwise {@link #BACKUP_CHANGE_CHANGED}.
   */
  public static int backupChangeState(String savedSignature, Backup current) {
    if (savedSignature == null || savedSignature.isEmpty()) return BACKUP_CHANGE_UNKNOWN;
    String now = backupSignature(current);
    if (now.isEmpty()) return BACKUP_CHANGE_UNKNOWN;
    return savedSignature.equals(now) ? BACKUP_CHANGE_SAME : BACKUP_CHANGE_CHANGED;
  }

  /** Local month/day + 24h time stamp in the active language ("12월 26일 16:05"). */
  public static String localStamp(long ms) {
    String lang = Lang.language();
    String pattern;
    Locale locale;
    if ("ko".equals(lang)) {
      pattern = "M월 d일 HH:mm";
      locale = Locale.KOREAN;
    } else if ("ja".equals(lang)) {
      pattern = "M月d日 HH:mm";
      locale = Locale.JAPANESE;
    } else if ("zh".equals(lang)) {
      pattern = "M月d日 HH:mm";
      locale = Locale.SIMPLIFIED_CHINESE;
    } else if ("ru".equals(lang)) {
      pattern = "d MMM HH:mm";
      locale = new Locale("ru");
    } else if ("th".equals(lang)) {
      pattern = "d MMM HH:mm";
      locale = new Locale("th", "TH");
    } else {
      pattern = "MMM d, HH:mm";
      locale = Locale.ENGLISH;
    }
    try {
      return new SimpleDateFormat(pattern, locale).format(new Date(ms));
    } catch (RuntimeException e) {
      return "";
    }
  }

  /** v0.1.7: clamps a stamp to 0..{@link #MAX_AT_MS} (only four-digit-year dates are formatted). */
  public static long clampAtMs(long atMs) {
    if (atMs < 0L) return 0L;
    return Math.min(atMs, MAX_AT_MS);
  }

  /**
   * v0.1.7: the stamp of a backup in {@code zone} as "yyyy-MM-dd HH:mm" (always 16 characters
   * with a four-digit year for 0..MAX_AT_MS, even at UTC+14). Returns "" for 0 (no stamp). The
   * zone is a parameter (null = device zone) so the desktop tests pin UTC / KST / UTC+14 /
   * UTC−12 / New York.
   */
  public static String exportedAtLabel(long atMs, java.time.ZoneId zone) {
    long clamped = clampAtMs(atMs);
    if (clamped <= 0L) return "";
    try {
      java.time.ZoneId z = zone == null ? java.time.ZoneId.systemDefault() : zone;
      java.time.LocalDateTime t =
          java.time.LocalDateTime.ofInstant(
              java.time.Instant.ofEpochMilli(clamped), z == null ? java.time.ZoneId.systemDefault() : z);
      if (t.getYear() < 1000 || t.getYear() > 9999) return "";
      return String.format(
          Locale.ROOT,
          "%04d-%02d-%02d %02d:%02d",
          t.getYear(),
          t.getMonthValue(),
          t.getDayOfMonth(),
          t.getHour(),
          t.getMinute());
    } catch (RuntimeException e) {
      return "";
    }
  }

  /** Device-time-zone label of a backup stamp ("" when 0/unknown). */
  public static String exportedAtLabel(long atMs) {
    return exportedAtLabel(atMs, null);
  }

  // ---------------------------------------------------------------- counts

  /** Number of PCs / URL chips / shortcut chips a backup actually carries (valid, capped). */
  public static ExportCounts counts(Backup backup) {
    return countExport(backup);
  }

  // ---------------------------------------------------------------- export

  /** Serializes the backup as pretty-printed JSON (UTF-8 text; tokens only when opted in). */
  public static String exportJson(Backup backup) {
    return exportJson(backup, System.currentTimeMillis());
  }

  /**
   * v0.0.9: same export with an explicit {@code exportedAt} stamp (ms since epoch), so the
   * desktop JVM tests can pin the meta field without a moving clock.
   */
  public static String exportJson(Backup backup, long exportedAtMs) {
    Backup b = backup == null ? new Backup() : backup;
    long stamp = exportedAtMs > 0L ? clampAtMs(exportedAtMs) : clampAtMs(System.currentTimeMillis());
    StringBuilder sb = new StringBuilder(1024);
    sb.append("{\n");
    sb.append("  \"app\": ").append(quote(APP_ID)).append(",\n");
    sb.append("  \"schema\": ").append(quote(SCHEMA)).append(",\n");
    sb.append("  \"version\": ").append(FORMAT_VERSION).append(",\n");
    sb.append("  \"exportedAt\": ").append(stamp).append(",\n");
    sb.append("  \"includeTokens\": ").append(b.includeTokens).append(",\n");

    sb.append("  \"profiles\": [");
    boolean first = true;
    int written = 0;
    for (PcProfiles.Profile raw : b.profiles) {
      if (raw == null || written >= PcProfiles.MAX_PROFILES) continue;
      PcProfiles.Profile p =
          new PcProfiles.Profile(raw.id, raw.label, raw.host, raw.port, raw.token, raw.mac);
      if (!RemoteLink.isValidHost(p.host) || !RemoteLink.isValidPort(p.port)) continue;
      if (!first) sb.append(',');
      first = false;
      sb.append("\n    {\"id\": ").append(quote(profileId(p)))
          .append(", \"label\": ").append(quote(p.label))
          .append(", \"host\": ").append(quote(p.host))
          .append(", \"port\": ").append(p.port)
          .append(", \"token\": ").append(quote(b.includeTokens ? p.token : ""))
          .append(", \"mac\": ").append(quote(p.mac))
          .append('}');
      written++;
    }
    if (!first) sb.append("\n  ");
    sb.append("],\n");

    appendChips(sb, "urlChips", b.urlChips, true);
    appendChips(sb, "keyChips", b.keyChips, false);

    sb.append("  \"settings\": {");
    sb.append("\"cursorSens\": ").append(TrackpadMath.clampSensitivity(b.cursorSens));
    sb.append(", \"scrollSens\": ").append(TrackpadMath.clampSensitivity(b.scrollSens));
    sb.append(", \"tapClick\": ").append(b.tapClick);
    sb.append(", \"naturalScroll\": ").append(b.naturalScroll);
    sb.append(", \"haptics\": ").append(b.haptics);
    sb.append("}\n}\n");
    return sb.toString();
  }

  private static String profileId(PcProfiles.Profile p) {
    return p.id == null ? "" : p.id;
  }

  private static void appendChips(
      StringBuilder sb, String field, List<QuickChips.Chip> list, boolean wantUrl) {
    sb.append("  \"").append(field).append("\": [");
    boolean first = true;
    int written = 0;
    if (list != null) {
      for (QuickChips.Chip raw : list) {
        if (raw == null || written >= QuickChips.MAX) continue;
        if (raw.url != wantUrl) continue;
        QuickChips.Chip c =
            wantUrl ? QuickChips.urlChip(raw.label, raw.value) : QuickChips.keyChip(raw.label, raw.value);
        if (c == null) continue;
        if (!first) sb.append(',');
        first = false;
        sb.append("\n    {\"label\": ").append(quote(c.label)).append(", ")
            .append(wantUrl ? "\"url\": " : "\"action\": ")
            .append(quote(c.value)).append('}');
        written++;
      }
    }
    if (!first) sb.append("\n  ");
    sb.append("],\n");
  }

  // ---------------------------------------------------------------- parse

  /**
   * v0.1.10: outcome of {@link #validate(String)}. On rejection {@code backup} is null, so the
   * caller can refuse the file before writing anything (zero partial overwrite); {@code field}
   * names the exact invalid member and {@code reason} is the localized human-readable reason.
   */
  public static final class Validation {
    public final boolean ok;
    public final Backup backup;
    /** Stable machine code: too_large, too_deep, empty, not_object, invalid_json, wrong_app,
     * bad_version, version_too_new, bad_schema, invalid_type, out_of_range, invalid_value. */
    public final String code;
    /** Exact invalid member path (e.g. "settings.tapClick"), or "document" for the whole file. */
    public final String field;
    /** Localized human-readable reason. */
    public final String reason;

    Validation(boolean ok, Backup backup, String code, String field, String reason) {
      this.ok = ok;
      this.backup = backup;
      this.code = code == null ? "" : code;
      this.field = field == null || field.isEmpty() ? "document" : field;
      this.reason = reason == null ? "" : reason;
    }

    /** Localized display name of the invalid field (JSON member path, or "문서 전체"). */
    public String fieldLabel() {
      return "document".equals(field) ? Lang.t("backup_field_document") : field;
    }

    /** Two-line human-readable rejection text: invalid field + reason. */
    public String detail() {
      return Lang.f("backup_reject_body", fieldLabel(), reason);
    }
  }

  private static Validation reject(String code, String field, String reasonKey, Object... args) {
    String reason = args != null && args.length > 0
        ? Lang.f(reasonKey, args)
        : Lang.t(reasonKey);
    return new Validation(false, null, code, field, reason);
  }

  /**
   * v0.1.10: strict validation before any imported JSON is applied. Checks the explicit schema
   * version ({@code schema}, when present, must be {@link #SCHEMA}; {@code version} must be an
   * integer 1..{@link #FORMAT_VERSION}), the strict JSON type of every structural member
   * ({@code app}, {@code exportedAt}, {@code includeTokens}, {@code profiles}, {@code urlChips},
   * {@code keyChips}, {@code settings} and each settings member), the 256 KiB UTF-8 size cap and
   * the nesting-depth cap. Settings values are clamped by the underlying {@link #parse(String)}.
   * Returns a {@link Validation} with the exact invalid field and a human-readable reason on
   * rejection; never throws.
   */
  public static Validation validate(String json) {
    if (json == null) return reject("empty", "document", "backup_err_empty");
    String text = json.trim();
    if (text.isEmpty()) return reject("empty", "document", "backup_err_empty");
    if (text.length() > MAX_BYTES || utf8Length(text) > MAX_BYTES) {
      return reject("too_large", "document", "backup_err_too_large");
    }
    if (text.startsWith("\uFEFF")) text = text.substring(1).trim();
    if (text.isEmpty()) return reject("empty", "document", "backup_err_empty");
    if (text.charAt(0) != '{') return reject("not_object", "root", "backup_err_not_object");
    Object root;
    try {
      root = new Parser(text, MAX_DEPTH).parse();
    } catch (RuntimeException | StackOverflowError e) {
      String msg = e instanceof RuntimeException ? ((RuntimeException) e).getMessage() : null;
      if ("deep".equals(msg)) return reject("too_deep", "root", "backup_err_too_deep");
      return reject("invalid_json", "document", "backup_err_invalid_json");
    }
    if (!(root instanceof Map)) return reject("not_object", "root", "backup_err_not_object");
    Map<?, ?> map = (Map<?, ?>) root;
    if (!APP_ID.equals(map.get("app"))) return reject("wrong_app", "app", "backup_err_wrong_app");

    Object ver = map.get("version");
    if (!(ver instanceof Number)) return reject("bad_version", "version", "backup_err_bad_version");
    double v = ((Number) ver).doubleValue();
    if (Double.isNaN(v) || Double.isInfinite(v) || v != Math.rint(v) || v < 1) {
      return reject("bad_version", "version", "backup_err_bad_version");
    }
    if (v > FORMAT_VERSION) {
      String shown = v == Math.rint(v) && Math.abs(v) < 1e15
          ? String.valueOf((long) v)
          : String.valueOf(v);
      return reject("version_too_new", "version", "backup_err_version_newer", shown);
    }

    if (map.containsKey("schema")) {
      Object schema = map.get("schema");
      if (!(schema instanceof String)) return reject("invalid_type", "schema", "backup_err_invalid_type", "schema");
      if (!SCHEMA.equals(schema)) return reject("bad_schema", "schema", "backup_err_bad_schema");
    }

    if (map.containsKey("exportedAt")) {
      Object exportedAt = map.get("exportedAt");
      if (!(exportedAt instanceof Number)) {
        return reject("invalid_type", "exportedAt", "backup_err_invalid_type", "exportedAt");
      }
      double e = ((Number) exportedAt).doubleValue();
      if (Double.isNaN(e) || Double.isInfinite(e) || e != Math.rint(e)) {
        return reject("invalid_type", "exportedAt", "backup_err_invalid_type", "exportedAt");
      }
      if (e < 0 || e > (double) MAX_AT_MS) {
        return reject("out_of_range", "exportedAt", "backup_err_out_of_range", "exportedAt");
      }
    }

    if (map.containsKey("includeTokens") && !(map.get("includeTokens") instanceof Boolean)) {
      return reject("invalid_type", "includeTokens", "backup_err_invalid_type", "includeTokens");
    }
    if (map.containsKey("profiles") && !(map.get("profiles") instanceof List)) {
      return reject("invalid_type", "profiles", "backup_err_invalid_type", "profiles");
    }
    if (map.containsKey("urlChips") && !(map.get("urlChips") instanceof List)) {
      return reject("invalid_type", "urlChips", "backup_err_invalid_type", "urlChips");
    }
    if (map.containsKey("keyChips") && !(map.get("keyChips") instanceof List)) {
      return reject("invalid_type", "keyChips", "backup_err_invalid_type", "keyChips");
    }
    if (map.containsKey("settings")) {
      Object settings = map.get("settings");
      if (!(settings instanceof Map)) {
        return reject("invalid_type", "settings", "backup_err_invalid_type", "settings");
      }
      Map<?, ?> sm = (Map<?, ?>) settings;
      for (String key : new String[] {"cursorSens", "scrollSens"}) {
        if (!sm.containsKey(key)) continue;
        Object value = sm.get(key);
        if (!(value instanceof Number)) {
          return reject("invalid_type", "settings." + key, "backup_err_invalid_type", "settings." + key);
        }
        double n = ((Number) value).doubleValue();
        if (Double.isNaN(n) || Double.isInfinite(n)) {
          return reject("invalid_type", "settings." + key, "backup_err_invalid_type", "settings." + key);
        }
      }
      for (String key : new String[] {"tapClick", "naturalScroll", "haptics"}) {
        if (sm.containsKey(key) && !(sm.get(key) instanceof Boolean)) {
          return reject("invalid_type", "settings." + key, "backup_err_invalid_type", "settings." + key);
        }
      }
    }

    Backup parsed;
    try {
      parsed = parse(json);
    } catch (RuntimeException | StackOverflowError e) {
      parsed = null;
    }
    if (parsed == null) return reject("invalid_value", "document", "backup_err_invalid_json");
    return new Validation(true, parsed, "ok", "", "");
  }

  /**
   * Parses a backup JSON text. Returns null when the text is not a PadRemote backup of a
   * supported format version (wrong app marker, newer version, malformed JSON, over the size or
   * depth limit, or an unknown top-level {@code schema}). Individual invalid profiles / chips
   * are skipped; settings are clamped.
   *
   * <p>v0.0.9: only the document's <b>top-level</b> members are read. {@code app}, {@code schema},
   * {@code version}, {@code exportedAt}, {@code includeTokens}, {@code profiles}, {@code urlChips},
   * {@code keyChips} and {@code settings} are looked up on the root object alone, so a nested
   * object such as {@code {"meta":{"app":"OtherApp","profiles":[…]}}} is never mistaken for the
   * backup itself (it has no top-level {@code app} → null), and a nested {@code profiles} array
   * inside another member is never imported.
   */
  public static Backup parse(String json) {
    if (json == null) return null;
    String text = json.trim();
    if (text.length() > MAX_BYTES) return null;
    // v0.0.8: MAX_BYTES is a byte cap (the SAF/PWA readers cap the file bytes). Counting only
    // Java chars let a multi-byte document several times over 256 KiB pass the in-memory parse.
    if (utf8Length(text) > MAX_BYTES) return null;
    if (text.startsWith("\uFEFF")) text = text.substring(1).trim();
    if (text.isEmpty() || text.charAt(0) != '{') return null;
    Object root;
    try {
      root = new Parser(text, MAX_DEPTH).parse();
    } catch (RuntimeException | StackOverflowError e) {
      return null;
    }
    if (!(root instanceof Map)) return null;
    Map<?, ?> map = (Map<?, ?>) root;
    if (!APP_ID.equals(map.get("app"))) return null;
    Object ver = map.get("version");
    if (!(ver instanceof Number)) return null;
    double v = ((Number) ver).doubleValue();
    if (v != Math.rint(v) || v < 1 || v > FORMAT_VERSION) return null;
    // v0.0.9: optional schema marker. Pre-v0.0.9 v1 backups omit it and still import; any other
    // top-level schema value (other app/format) is refused.
    if (map.containsKey("schema")) {
      Object schema = map.get("schema");
      if (!(schema instanceof String) || !SCHEMA.equals(schema)) return null;
    }

    Backup b = new Backup();
    b.includeTokens = boolOf(map.get("includeTokens"), false);
    Object exportedAt = map.get("exportedAt");
    if (exportedAt instanceof Number) {
      double e = ((Number) exportedAt).doubleValue();
      // v0.1.7: 0 .. MAX_AT_MS only (finite, whole number). A 16+ digit stamp or one that would
      // format as a 5+ digit year in UTC+14 is ignored (kept as 0 = unknown).
      if (e == Math.rint(e) && !Double.isInfinite(e) && e >= 0 && e <= (double) MAX_AT_MS) {
        b.exportedAtMs = (long) e;
      }
    }

    RestoreSummary parsed = b.parseSummary;
    Object profiles = map.get("profiles");
    if (profiles instanceof List) {
      List<?> arr = (List<?>) profiles;
      for (Object item : arr) {
        if (b.profiles.size() >= PcProfiles.MAX_PROFILES) {
          parsed.profilesSkipped++;
          parsed.skippedCap++;
          continue;
        }
        if (!(item instanceof Map)) {
          parsed.profilesSkipped++;
          parsed.skippedInvalid++;
          continue;
        }
        Map<?, ?> pm = (Map<?, ?>) item;
        String host = RemoteLink.cleanHost(strOf(pm.get("host"), ""));
        if (!RemoteLink.isValidHost(host)) {
          parsed.profilesSkipped++;
          parsed.skippedInvalid++;
          continue;
        }
        // v0.0.5: a profile with a missing / non-numeric / out-of-range port is corrupt and
        // skipped instead of being silently pointed at the default port.
        int port = intOf(pm.get("port"), -1);
        if (!RemoteLink.isValidPort(port)) {
          parsed.profilesSkipped++;
          parsed.skippedInvalid++;
          continue;
        }
        String token = strOf(pm.get("token"), "").trim();
        if (!token.isEmpty() && !RemoteLink.isValidToken(token)) token = "";
        String id = strOf(pm.get("id"), "").replaceAll("[^A-Za-z0-9_-]", "");
        String label = strOf(pm.get("label"), "");
        String mac = strOf(pm.get("mac"), "");
        PcProfiles.Profile p =
            new PcProfiles.Profile(
                id.isEmpty() ? PcProfiles.newId(b.profiles) : id, label, host, port, token, mac);
        b.profiles = upsertList(b.profiles, p);
      }
    }

    Object urlChips = map.get("urlChips");
    if (urlChips instanceof List) {
      for (Object item : (List<?>) urlChips) {
        if (b.urlChips.size() >= QuickChips.MAX) {
          parsed.urlChipsSkipped++;
          parsed.skippedCap++;
          continue;
        }
        if (!(item instanceof Map)) {
          parsed.urlChipsSkipped++;
          parsed.skippedInvalid++;
          continue;
        }
        Map<?, ?> cm = (Map<?, ?>) item;
        QuickChips.Chip c = QuickChips.urlChip(strOf(cm.get("label"), ""), strOf(cm.get("url"), ""));
        if (c == null) {
          parsed.urlChipsSkipped++;
          parsed.skippedInvalid++;
          continue;
        }
        if (QuickChips.contains(b.urlChips, c)) {
          parsed.urlChipsSkipped++;
          parsed.skippedDuplicate++;
          continue;
        }
        b.urlChips.add(c);
      }
    }
    Object keyChips = map.get("keyChips");
    if (keyChips instanceof List) {
      for (Object item : (List<?>) keyChips) {
        if (b.keyChips.size() >= QuickChips.MAX) {
          parsed.keyChipsSkipped++;
          parsed.skippedCap++;
          continue;
        }
        if (!(item instanceof Map)) {
          parsed.keyChipsSkipped++;
          parsed.skippedInvalid++;
          continue;
        }
        Map<?, ?> cm = (Map<?, ?>) item;
        QuickChips.Chip c =
            QuickChips.keyChip(strOf(cm.get("label"), ""), strOf(cm.get("action"), ""));
        if (c == null) {
          parsed.keyChipsSkipped++;
          parsed.skippedInvalid++;
          continue;
        }
        if (QuickChips.contains(b.keyChips, c)) {
          parsed.keyChipsSkipped++;
          parsed.skippedDuplicate++;
          continue;
        }
        b.keyChips.add(c);
      }
    }

    Object settings = map.get("settings");
    if (settings instanceof Map) {
      Map<?, ?> sm = (Map<?, ?>) settings;
      b.cursorSens = TrackpadMath.clampSensitivity(intOf(sm.get("cursorSens"), TrackpadMath.SENS_DEFAULT));
      b.scrollSens = TrackpadMath.clampSensitivity(intOf(sm.get("scrollSens"), TrackpadMath.SENS_DEFAULT));
      b.tapClick = boolOf(sm.get("tapClick"), true);
      b.naturalScroll = boolOf(sm.get("naturalScroll"), true);
      b.haptics = boolOf(sm.get("haptics"), true);
    }
    return b;
  }

  private static List<PcProfiles.Profile> upsertList(List<PcProfiles.Profile> list, PcProfiles.Profile p) {
    List<PcProfiles.Profile> out = new ArrayList<>();
    if (list != null) out.addAll(list);
    for (int i = 0; i < out.size(); i++) {
      PcProfiles.Profile q = out.get(i);
      if (q != null && q.id.equals(p.id)) {
        out.set(i, p);
        return out;
      }
    }
    if (out.size() < PcProfiles.MAX_PROFILES) out.add(p);
    return out;
  }

  // ---------------------------------------------------------------- merge on import

  /**
   * Merges imported profiles into the existing list. An imported profile replaces the existing
   * one with the same host:port (keeping its id) or id; an empty imported token keeps the
   * existing token for that PC, so importing a token-free backup never breaks a working login.
   * The result is capped at {@link PcProfiles#MAX_PROFILES}.
   */
  public static List<PcProfiles.Profile> mergeProfiles(
      List<PcProfiles.Profile> existing, List<PcProfiles.Profile> imported) {
    return mergeProfiles(existing, imported, null);
  }

  /**
   * Same as {@link #mergeProfiles(List, List)} and, when {@code summary} is not null, records
   * each imported profile as added / updated / skipped (with the reason) for the result card.
   */
  public static List<PcProfiles.Profile> mergeProfiles(
      List<PcProfiles.Profile> existing,
      List<PcProfiles.Profile> imported,
      RestoreSummary summary) {
    List<PcProfiles.Profile> out = new ArrayList<>();
    if (existing != null) {
      for (PcProfiles.Profile p : existing) if (p != null) out.add(p);
    }
    if (imported == null) return out;
    for (PcProfiles.Profile p : imported) {
      if (p == null) continue;
      PcProfiles.Profile sameEndpoint = PcProfiles.findByEndpoint(out, p.host, p.port);
      PcProfiles.Profile sameId = null;
      for (PcProfiles.Profile q : out) {
        if (q != null && q.id.equals(p.id)) {
          sameId = q;
          break;
        }
      }
      String token = p.token;
      if (token.isEmpty()) {
        if (sameEndpoint != null && !sameEndpoint.token.isEmpty()) token = sameEndpoint.token;
        else if (sameId != null && !sameId.token.isEmpty()) token = sameId.token;
      }
      String id;
      if (sameEndpoint != null) {
        id = sameEndpoint.id;
      } else if (sameId == null) {
        id = p.id;
      } else {
        id = PcProfiles.newId(out);
      }
      PcProfiles.Profile candidate =
          new PcProfiles.Profile(id, p.label, p.host, p.port, token, p.mac);
      boolean knownEndpoint = PcProfiles.findByEndpoint(out, candidate.host, candidate.port) != null;
      boolean knownId = findProfileById(out, candidate.id) != null;
      int before = out.size();
      out = PcProfiles.upsert(out, candidate);
      if (summary != null) {
        if (out.size() > before) {
          summary.profilesAdded++;
        } else if (knownEndpoint || knownId) {
          summary.profilesUpdated++;
        } else {
          summary.profilesSkipped++;
          summary.skippedCap++;
        }
      }
    }
    return out;
  }

  private static PcProfiles.Profile findProfileById(List<PcProfiles.Profile> list, String id) {
    if (list == null || id == null) return null;
    for (PcProfiles.Profile q : list) {
      if (q != null && q.id.equals(id)) return q;
    }
    return null;
  }

  /** Merges imported chips of one kind into the existing list (same value replaces, cap MAX). */
  public static List<QuickChips.Chip> mergeChips(
      List<QuickChips.Chip> existing, List<QuickChips.Chip> imported, boolean wantUrl) {
    return mergeChips(existing, imported, wantUrl, null);
  }

  /**
   * Same as {@link #mergeChips(List, List, boolean)} and, when {@code summary} is not null,
   * records each imported chip as added / updated / skipped (duplicate within the file was
   * already counted at parse time; here a full list is {@code skippedCap}).
   */
  public static List<QuickChips.Chip> mergeChips(
      List<QuickChips.Chip> existing,
      List<QuickChips.Chip> imported,
      boolean wantUrl,
      RestoreSummary summary) {
    List<QuickChips.Chip> out = new ArrayList<>();
    if (existing != null) {
      for (QuickChips.Chip c : existing) if (c != null) out.add(c);
    }
    if (imported == null) return out;
    for (QuickChips.Chip c : imported) {
      if (c == null || c.url != wantUrl) continue;
      boolean existed = QuickChips.contains(out, c);
      int before = out.size();
      out = QuickChips.add(out, c);
      if (summary == null) continue;
      if (existed) {
        if (wantUrl) summary.urlChipsUpdated++;
        else summary.keyChipsUpdated++;
      } else if (out.size() > before) {
        if (wantUrl) summary.urlChipsAdded++;
        else summary.keyChipsAdded++;
      } else {
        if (wantUrl) summary.urlChipsSkipped++;
        else summary.keyChipsSkipped++;
        summary.skippedCap++;
      }
    }
    return out;
  }

  // ---------------------------------------------------------------- tiny JSON writer/parser

  /**
   * v0.0.8: UTF-8 encoded length of a Java string (surrogate pairs 4 bytes, unpaired surrogate 3
   * bytes like the encoder's replacement character). Stops early once over {@link #MAX_BYTES}.
   */
  static int utf8Length(String s) {
    int bytes = 0;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c < 0x80) bytes += 1;
      else if (c < 0x800) bytes += 2;
      else if (Character.isHighSurrogate(c) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
        bytes += 4;
        i++;
      } else bytes += 3;
      if (bytes > MAX_BYTES) return bytes;
    }
    return bytes;
  }

  /**
   * JSON string literal with every control character escaped (safe to store U+0000–U+001F).
   * v0.0.8: an unpaired surrogate (escaped in from a parsed file, or from any label/URL text)
   * is written as a {@code \\uXXXX} escape instead of a raw char, so the exported text is valid
   * UTF-8 that survives a UTF-8 encode/decode roundtrip byte-for-byte (the encoder used to turn
   * a lone surrogate into '?' and silently change the value). Valid surrogate pairs stay raw.
   */
  public static String quote(String s) {
    if (s == null) return "\"\"";
    StringBuilder out = new StringBuilder(s.length() + 16);
    out.append('"');
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      if (Character.isHighSurrogate(ch)) {
        if (i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
          out.append(ch).append(s.charAt(i + 1));
          i++;
        } else {
          out.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
        }
        continue;
      }
      if (Character.isLowSurrogate(ch)) {
        out.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
        continue;
      }
      switch (ch) {
        case '"':
          out.append("\\\"");
          break;
        case '\\':
          out.append("\\\\");
          break;
        case '\n':
          out.append("\\n");
          break;
        case '\r':
          out.append("\\r");
          break;
        case '\t':
          out.append("\\t");
          break;
        case '\b':
          out.append("\\b");
          break;
        case '\f':
          out.append("\\f");
          break;
        default:
          if (ch < 0x20 || ch == 0x7F || (ch >= 0x80 && ch <= 0x9F) || ch == '\u2028' || ch == '\u2029') {
            out.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
          } else {
            out.append(ch);
          }
      }
    }
    out.append('"');
    return out.toString();
  }

  private static String strOf(Object v, String def) {
    return v instanceof String ? (String) v : def;
  }

  private static boolean boolOf(Object v, boolean def) {
    if (v instanceof Boolean) return (Boolean) v;
    return def;
  }

  private static int intOf(Object v, int def) {
    if (v instanceof Number) {
      double d = ((Number) v).doubleValue();
      if (d == Math.rint(d) && !Double.isInfinite(d) && Math.abs(d) < 1e9) return (int) d;
    }
    return def;
  }

  /** v0.1.0: ASCII hex digit value 0..15, or -1 (same rule as AppUpdater). */
  static int hexDigit(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
  }

  /** Minimal recursive-descent JSON parser with a depth limit (objects → Map, arrays → List). */
  private static final class Parser {
    private final String s;
    private final int maxDepth;
    private int i;
    private int depth;

    Parser(String s, int maxDepth) {
      this.s = s;
      this.maxDepth = maxDepth;
    }

    Object parse() {
      ws();
      Object v = value();
      ws();
      if (i != s.length()) throw new IllegalArgumentException("trailing data");
      return v;
    }

    private void ws() {
      while (i < s.length()) {
        char c = s.charAt(i);
        if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++;
        else break;
      }
    }

    private Object value() {
      ws();
      if (i >= s.length()) throw new IllegalArgumentException("eof");
      char c = s.charAt(i);
      if (c == '{') return object();
      if (c == '[') return array();
      if (c == '"') return string();
      if (s.startsWith("true", i)) {
        i += 4;
        return Boolean.TRUE;
      }
      if (s.startsWith("false", i)) {
        i += 5;
        return Boolean.FALSE;
      }
      if (s.startsWith("null", i)) {
        i += 4;
        return null;
      }
      return number();
    }

    private Map<String, Object> object() {
      if (++depth > maxDepth) throw new IllegalArgumentException("deep");
      Map<String, Object> m = new LinkedHashMap<>();
      i++; // {
      ws();
      if (i < s.length() && s.charAt(i) == '}') {
        i++;
        depth--;
        return m;
      }
      while (true) {
        ws();
        if (i >= s.length() || s.charAt(i) != '"') throw new IllegalArgumentException("key");
        String key = string();
        ws();
        expect(':');
        m.put(key, value());
        ws();
        if (i >= s.length()) throw new IllegalArgumentException("eof");
        char c = s.charAt(i++);
        if (c == '}') break;
        if (c != ',') throw new IllegalArgumentException("comma");
      }
      depth--;
      return m;
    }

    private List<Object> array() {
      if (++depth > maxDepth) throw new IllegalArgumentException("deep");
      List<Object> a = new ArrayList<>();
      i++; // [
      ws();
      if (i < s.length() && s.charAt(i) == ']') {
        i++;
        depth--;
        return a;
      }
      while (true) {
        a.add(value());
        ws();
        if (i >= s.length()) throw new IllegalArgumentException("eof");
        char c = s.charAt(i++);
        if (c == ']') break;
        if (c != ',') throw new IllegalArgumentException("comma");
      }
      depth--;
      return a;
    }

    private String string() {
      expect('"');
      StringBuilder out = new StringBuilder();
      while (i < s.length()) {
        char c = s.charAt(i++);
        if (c == '"') return out.toString();
        if (c != '\\') {
          if (c < 0x20) throw new IllegalArgumentException("control");
          out.append(c);
          continue;
        }
        if (i >= s.length()) throw new IllegalArgumentException("escape");
        char e = s.charAt(i++);
        switch (e) {
          case '"':
            out.append('"');
            break;
          case '\\':
            out.append('\\');
            break;
          case '/':
            out.append('/');
            break;
          case 'n':
            out.append('\n');
            break;
          case 'r':
            out.append('\r');
            break;
          case 't':
            out.append('\t');
            break;
          case 'b':
            out.append('\b');
            break;
          case 'f':
            out.append('\f');
            break;
          case 'u':
            if (i + 4 > s.length()) throw new IllegalArgumentException("unicode");
            // v0.0.8: exactly four hex digits (Integer.parseInt alone also accepted a sign).
            // v0.1.0: ASCII hex only (Character.digit also accepted full-width digits).
            int code = 0;
            for (int k = 0; k < 4; k++) {
              int d = hexDigit(s.charAt(i + k));
              if (d < 0) throw new IllegalArgumentException("unicode");
              code = (code << 4) | d;
            }
            out.append((char) code);
            i += 4;
            break;
          default:
            // v0.1.13: RFC 8259 §7 — only the escapes above exist. The old default silently
            // turned an unknown escape (\q, \x) into its bare letter instead of rejecting it.
            throw new IllegalArgumentException("bad escape");
        }
      }
      throw new IllegalArgumentException("unterminated");
    }

    private Number number() {
      // v0.1.13: RFC 8259 §6 number grammar — ["-"] ("0" | [1-9][0-9]*) ("." [0-9]+)?
      // ([eE] [+-]? [0-9]+)?. The old scanner accepted 01, -01, 1., .5 and +1 because
      // Long.parseLong / Double.parseDouble tolerate them; none of them is valid JSON.
      int start = i;
      if (i < s.length() && s.charAt(i) == '-') i++;
      if (i >= s.length()) throw new IllegalArgumentException("number");
      char first = s.charAt(i);
      if (first == '0') {
        i++;
      } else if (first >= '1' && first <= '9') {
        i++;
        while (i < s.length() && AppUpdater.asciiDigit(s.charAt(i))) i++;
      } else {
        throw new IllegalArgumentException("number");
      }
      boolean decimal = false;
      if (i < s.length() && s.charAt(i) == '.') {
        decimal = true;
        i++;
        int frac = i;
        while (i < s.length() && AppUpdater.asciiDigit(s.charAt(i))) i++;
        if (i == frac) throw new IllegalArgumentException("bad number");
      }
      if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
        decimal = true;
        i++;
        if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
        int exp = i;
        while (i < s.length() && AppUpdater.asciiDigit(s.charAt(i))) i++;
        if (i == exp) throw new IllegalArgumentException("bad number");
      }
      String n = s.substring(start, i);
      if (!decimal) {
        try {
          return Long.valueOf(Long.parseLong(n));
        } catch (NumberFormatException overflow) {
          double d = Double.parseDouble(n);
          // v0.1.14: an integer wider than a double's range becomes Infinity — reject it.
          if (Double.isNaN(d) || Double.isInfinite(d)) {
            throw new IllegalArgumentException("bad number");
          }
          return Double.valueOf(d);
        }
      }
      try {
        double d = Double.parseDouble(n);
        // v0.1.14: 1e999 (Infinity) is a valid RFC 8259 token but not a finite number — reject,
        // like AppUpdater / RemoteProtocol.
        if (Double.isNaN(d) || Double.isInfinite(d)) {
          throw new IllegalArgumentException("bad number");
        }
        return Double.valueOf(d);
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException("bad number");
      }
    }

    private void expect(char ch) {
      if (i >= s.length() || s.charAt(i) != ch) throw new IllegalArgumentException("expected " + ch);
      i++;
    }
  }
}
