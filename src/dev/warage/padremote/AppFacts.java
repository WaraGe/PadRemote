// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java app facts for the "앱 정보" card (v0.1.0): the exact permissions the
// manifest declares, the minimum PC server version and the saved-PC capacity.
package dev.warage.padremote;

/**
 * v0.1.0: the small, verifiable facts the SETTINGS tab's app-info card shows — app version,
 * the four permissions the manifest requests (and nothing else), the minimum compatible PC
 * server version and the saved-PC limit. Pure Java (no Android imports) so the desktop JVM tests
 * can compare {@link #PERMISSIONS} with the manifest and check the 6-language labels.
 */
public final class AppFacts {
  private AppFacts() {}

  /** The exactly four permissions AndroidManifest.xml declares (no storage / notification). */
  public static final String[] PERMISSIONS = {
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.VIBRATE",
    "android.permission.REQUEST_INSTALL_PACKAGES"
  };

  /** Short name of a permission as the info-card chips show it ("INTERNET", "VIBRATE"…). */
  public static String shortPermission(String permission) {
    if (permission == null) return "";
    String p = permission.trim();
    int dot = p.lastIndexOf('.');
    return dot >= 0 && dot + 1 < p.length() ? p.substring(dot + 1) : p;
  }

  /** Number of permissions the manifest asks for (4). */
  public static int permissionCount() {
    return PERMISSIONS.length;
  }

  /** Minimum PC server version this app is compatible with ("0.0.6"). */
  public static String minServerCompat() {
    return RemoteProtocol.MIN_SERVER_COMPAT;
  }

  /** How many PC profiles can be saved (PcProfiles.MAX_PROFILES = 12). */
  public static int maxProfiles() {
    return PcProfiles.MAX_PROFILES;
  }
}
