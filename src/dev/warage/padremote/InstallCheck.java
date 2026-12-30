// SPDX-License-Identifier: GPL-3.0-only
// PadRemote v0.1.40 — 설치 직전 호환성 검사 (PayCal v0.6.7 · PadFont v1.3.20 · PadCTS v1.3.22 ·
// SmoothOS v0.6.2 패리티, 순수 Java, Android 의존 없음).
// 안드로이드 패키지 설치기는 서명 키가 다르거나 · 버전 코드가 설치본보다 낮거나 · 패키지 이름이
// 다르면 "앱이 설치되지 않았습니다"만 보여 준다. 그래서 설치 화면을 열기 전에 같은 규칙으로 미리
// 판별해 이유를 분명히 설명한다.
package dev.warage.padremote;

import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** 설치 호환성 규칙 — 패키지 불일치 · 서명 불일치(v3 키 회전 계보 허용) · 다운그레이드. */
public final class InstallCheck {
  /** 받아 둔 APK를 설치된 앱 위에 설치할 수 있다. */
  public static final String OK = "ok";
  /** 설치된 앱과 받아 둔 APK의 서명 키가 다르다. */
  public static final String SIGNER_MISMATCH = "signer_mismatch";
  /** 받아 둔 APK의 버전 코드가 설치된 앱보다 낮다(다운그레이드). */
  public static final String DOWNGRADE = "downgrade";
  /** 받아 둔 APK가 다른 패키지다. */
  public static final String PACKAGE_MISMATCH = "package_mismatch";
  /**
   * v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): 받아 둔 APK의 minSdk가 이 기기 Android API보다
   * 높아 시스템 설치기가 설치할 수 없다.
   */
  public static final String MIN_SDK = "minsdk";
  /**
   * v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): 받아 둔 APK의 versionCode가 설치된 앱과 같아
   * 설치해도 바뀌는 것이 없다.
   */
  public static final String SAME_VERSION = "same";

  private InstallCheck() {}

  /**
   * 지문 배열(대소문자 섞인 SHA-256 hex)을 하나의 정규형 문자열로 만든다 — trim · 소문자 · 정렬 ·
   * 중복 제거를 해 서명 순서와 무관하게 같으면 같은 값이 된다. 쓸 값이 없으면 빈 문자열.
   */
  public static String normalizeFingerprints(String[] sha256Hexes) {
    if (sha256Hexes == null) return "";
    TreeSet<String> set = new TreeSet<>();
    for (String h : sha256Hexes) {
      if (h == null) continue;
      String t = h.trim().toLowerCase(Locale.ROOT);
      if (!t.isEmpty()) set.add(t);
    }
    StringBuilder sb = new StringBuilder();
    for (String h : set) {
      if (sb.length() > 0) sb.append(',');
      sb.append(h);
    }
    return sb.toString();
  }

  /** 두 정규형 서명 집합이 모두 알려져 있고 같은지. */
  public static boolean sameSigners(String installedSigners, String archiveSigners) {
    if (installedSigners == null || archiveSigners == null) return false;
    String a = installedSigners.trim().toLowerCase(Locale.ROOT);
    String b = archiveSigners.trim().toLowerCase(Locale.ROOT);
    if (a.isEmpty() || b.isEmpty()) return false;
    return a.equals(b);
  }

  /**
   * 설치된 앱의 서명 지문이 모두 받아 둔 APK의 서명 목록 안에 있는지. 보통의 재서명은 두 집합이
   * 같아 {@link #sameSigners}가 이미 받아 준다. APK Signature Scheme v3 키 회전이면 새 APK의 서명
   * 이력({@code getSigningCertificateHistory()})이 새 키 다음에 설치된 앱을 서명한 이전 키를
   * 담으므로 설치본 집합이 진부분집합이 되고, 안드로이드는 계보 증명으로 업데이트를 받아 준다.
   */
  public static boolean signersCoverInstalled(String installedSigners, String archiveSigners) {
    if (installedSigners == null || archiveSigners == null) return false;
    String a = installedSigners.trim().toLowerCase(Locale.ROOT);
    String b = archiveSigners.trim().toLowerCase(Locale.ROOT);
    if (a.isEmpty() || b.isEmpty()) return false;
    Set<String> archive = new TreeSet<>();
    for (String s : b.split(",")) {
      String t = s.trim();
      if (!t.isEmpty()) archive.add(t);
    }
    if (archive.isEmpty()) return false;
    int count = 0;
    for (String s : a.split(",")) {
      String t = s.trim();
      if (t.isEmpty()) continue;
      count++;
      if (!archive.contains(t)) return false;
    }
    return count > 0;
  }

  /** 버전 코드가 더 낮은 덮어쓰기(INSTALL_FAILED_VERSION_DOWNGRADE)인지. 한쪽이 모르면(0 이하) 거짓. */
  public static boolean isDowngrade(long installedVersionCode, long archiveVersionCode) {
    return installedVersionCode > 0
        && archiveVersionCode > 0
        && archiveVersionCode < installedVersionCode;
  }

  /**
   * {@link #OK} · {@link #PACKAGE_MISMATCH} · {@link #SIGNER_MISMATCH} · {@link #DOWNGRADE} 가운데
   * 하나를 돌려준다. 아카이브 값을 모르면(null·빈 서명·버전 코드 0) 막지 않고 시스템 설치기를 최종
   * 판정으로 둔다.
   */
  public static String check(
      String installedPackage,
      String archivePackage,
      String installedSigners,
      String archiveSigners,
      long installedVersionCode,
      long archiveVersionCode) {
    if (installedPackage != null
        && archivePackage != null
        && !archivePackage.trim().isEmpty()
        && !installedPackage.equals(archivePackage.trim())) {
      return PACKAGE_MISMATCH;
    }
    if (archiveSigners != null
        && !archiveSigners.trim().isEmpty()
        && installedSigners != null
        && !installedSigners.trim().isEmpty()
        && !sameSigners(installedSigners, archiveSigners)
        && !signersCoverInstalled(installedSigners, archiveSigners)) {
      return SIGNER_MISMATCH;
    }
    if (isDowngrade(installedVersionCode, archiveVersionCode)) return DOWNGRADE;
    return OK;
  }

  /**
   * v0.1.42 (SmoothOS v0.6.4 · PadCTS v1.3.25 parity): one decision for whether the waiting APK
   * can be installed at all. An install-check block ({@link #SIGNER_MISMATCH} ·
   * {@link #DOWNGRADE} · {@link #PACKAGE_MISMATCH}) comes first, then a minSdk newer than the
   * device SDK ({@link #MIN_SDK}) and finally a versionCode equal to the installed app's
   * ({@link #SAME_VERSION}); unknown values (0) never raise a false block and minSdk is checked
   * before the same versionCode. Returns {@link #OK} when the install may proceed.
   */
  public static String pendingBlock(
      String blockReason,
      int minSdk,
      long archiveVersionCode,
      int deviceSdk,
      long installedVersionCode) {
    if (blockReason != null
        && !blockReason.trim().isEmpty()
        && !OK.equals(blockReason.trim())) {
      return blockReason.trim();
    }
    if (minSdk > 0 && deviceSdk > 0 && minSdk > deviceSdk) return MIN_SDK;
    if (archiveVersionCode > 0L
        && installedVersionCode > 0L
        && archiveVersionCode == installedVersionCode) {
      return SAME_VERSION;
    }
    return OK;
  }

  /** v0.1.42: true when {@code block} is any blocking reason (not null, not blank, not OK). */
  public static boolean isBlocked(String block) {
    return block != null && !block.trim().isEmpty() && !OK.equals(block.trim());
  }

  /** 설치를 막는 이유를 설명하는 Lang 키(막는 이유가 아니면 빈 문자열). */
  public static String messageKey(String reason) {
    if (SIGNER_MISMATCH.equals(reason)) return "update_install_block_signer";
    if (DOWNGRADE.equals(reason)) return "update_install_block_downgrade";
    if (PACKAGE_MISMATCH.equals(reason)) return "update_install_block_package";
    return "";
  }

  /** UPDATE 카드에 보여 줄 짧은 한 줄 상태의 Lang 키(막는 이유가 아니면 빈 문자열). */
  public static String statusKey(String reason) {
    if (SIGNER_MISMATCH.equals(reason)) return "update_install_short_signer";
    if (DOWNGRADE.equals(reason)) return "update_install_short_downgrade";
    if (PACKAGE_MISMATCH.equals(reason)) return "update_install_short_package";
    return "";
  }

  /** 설치를 막는 이유의 다이얼로그 제목 Lang 키(막는 이유가 아니면 빈 문자열). */
  public static String titleKey(String reason) {
    return OK.equals(normalizeReason(reason)) ? "" : "update_install_block_title";
  }

  /** 설치를 막는 이유를 설명하는 다이얼로그 본문(막는 이유가 아니면 빈 문자열). */
  public static String messageText(String reason) {
    String key = messageKey(reason);
    return key.isEmpty() ? "" : Lang.t(key);
  }

  /** UPDATE 카드에 보여 줄 짧은 한 줄 상태(막는 이유가 아니면 빈 문자열). */
  public static String statusText(String reason) {
    String key = statusKey(reason);
    return key.isEmpty() ? "" : Lang.t(key);
  }

  /** 설치를 막는 이유의 다이얼로그 제목(막는 이유가 아니면 빈 문자열). */
  public static String titleText(String reason) {
    String key = titleKey(reason);
    return key.isEmpty() ? "" : Lang.t(key);
  }

  private static String normalizeReason(String reason) {
    if (SIGNER_MISMATCH.equals(reason) || DOWNGRADE.equals(reason) || PACKAGE_MISMATCH.equals(reason)) {
      return reason;
    }
    return OK;
  }

  /**
   * v0.1.43 (SmoothOS v0.6.5 parity — 설치 상태 캐시 수명주기): stamp of the installed package
   * state the in-memory caches were filled from — "versionCode|lastUpdateTime" (negative or
   * unknown parts clamp to 0). "" when both are unknown (0), so a failed read never looks like
   * a new package.
   */
  public static String installedStamp(long versionCode, long lastUpdateTime) {
    if (versionCode <= 0L && lastUpdateTime <= 0L) return "";
    return Math.max(0L, versionCode) + "|" + Math.max(0L, lastUpdateTime);
  }

  /**
   * v0.1.43 (SmoothOS v0.6.5 parity): true when the installed-state caches filled under
   * {@code cachedStamp} must be dropped because the installed package changed. A cold cache
   * (no stamp yet) or an unreadable current stamp ("") never drops anything — only a known,
   * different stamp does.
   */
  public static boolean installedStateStale(String cachedStamp, String currentStamp) {
    String c = cachedStamp == null ? "" : cachedStamp;
    String n = currentStamp == null ? "" : currentStamp;
    if (c.isEmpty() || n.isEmpty()) return false;
    return !c.equals(n);
  }
}
