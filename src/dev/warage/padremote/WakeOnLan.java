// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — Wake-on-LAN over UDP broadcast (pure Java, no extra permission: uses INTERNET).
package dev.warage.padremote;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

/**
 * Sends the Wake-on-LAN magic packet ({@link PcProfiles#magicPacket(String)}) to the standard
 * WOL port by UDP broadcast. Android's existing {@code INTERNET} permission covers UDP
 * broadcasts, so no new permission is added.
 *
 * <p>The packet bytes and the broadcast targets are pure functions (covered by the JVM tests);
 * {@link #send(String, String)} is the only part that touches a socket and runs on the app's
 * worker thread.
 */
public final class WakeOnLan {
  /** Standard Wake-on-LAN UDP port (discard). */
  public static final int WOL_PORT = 9;
  /** Limited broadcast address (works on the current Wi-Fi subnet). */
  public static final String LIMITED_BROADCAST = "255.255.255.255";

  private WakeOnLan() {}

  /**
   * Broadcast targets for the magic packet: always the limited broadcast, plus the /24 directed
   * broadcast derived from the PC's LAN IP hint ({@code 192.168.0.12 → 192.168.0.255}).
   */
  public static List<String> broadcastTargets(String hostHint) {
    List<String> out = new ArrayList<>();
    out.add(LIMITED_BROADCAST);
    String h = hostHint == null ? "" : hostHint.trim();
    String[] p = h.split("\\.", -1);
    if (p.length == 4 && isByte(p[0]) && isByte(p[1]) && isByte(p[2]) && isByte(p[3])) {
      String directed = p[0] + "." + p[1] + "." + p[2] + ".255";
      if (!out.contains(directed)) out.add(directed);
    }
    return out;
  }

  /** True while the MAC is a valid unicast address the app can build a magic packet for. */
  public static boolean canWake(String mac) {
    return PcProfiles.magicPacket(mac) != null;
  }

  /**
   * Sends the magic packet to every target on UDP {@link #WOL_PORT}. Never throws: returns true
   * when at least one datagram left the socket.
   */
  public static boolean send(String mac, String hostHint) {
    byte[] packet = PcProfiles.magicPacket(mac);
    if (packet == null) return false;
    boolean sent = false;
    DatagramSocket socket = null;
    try {
      socket = new DatagramSocket();
      socket.setBroadcast(true);
      for (String target : broadcastTargets(hostHint)) {
        try {
          DatagramPacket datagram =
              new DatagramPacket(packet, packet.length, InetAddress.getByName(target), WOL_PORT);
          socket.send(datagram);
          sent = true;
        } catch (Exception ignored) {
        }
      }
    } catch (Exception ignored) {
    } finally {
      if (socket != null) socket.close();
    }
    return sent;
  }

  private static boolean isByte(String s) {
    if (s == null || s.isEmpty() || s.length() > 3) return false;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c < '0' || c > '9') return false;
    }
    return Integer.parseInt(s) <= 255;
  }
}
