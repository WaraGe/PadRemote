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
  /** Result of {@link #sendResult}: at least one datagram left the socket. */
  public static final int SEND_OK = 1;
  /** Invalid MAC address (no magic packet could be built). */
  public static final int SEND_BAD_MAC = 0;
  /** The UDP socket could not be opened or no datagram could be sent. */
  public static final int SEND_SOCKET_FAILED = -1;
  /** Datagrams sent per target (v0.0.4): a single UDP broadcast can be dropped on Wi-Fi. */
  public static final int SEND_REPEATS = 3;

  private WakeOnLan() {}

  /**
   * Broadcast targets for the magic packet: always the limited broadcast, plus the /24 directed
   * broadcast derived from the PC's LAN IP hint ({@code 192.168.0.12 → 192.168.0.255}).
   * v0.0.5: 224.0.0.0/3 (multicast / reserved) and octets with leading zeros are not turned
   * into a directed broadcast.
   */
  public static List<String> broadcastTargets(String hostHint) {
    List<String> out = new ArrayList<>();
    out.add(LIMITED_BROADCAST);
    String h = hostHint == null ? "" : hostHint.trim();
    String[] p = h.split("\\.", -1);
    if (p.length == 4 && isByte(p[0]) && isByte(p[1]) && isByte(p[2]) && isByte(p[3])) {
      int first = Integer.parseInt(p[0]);
      // v0.0.4: 0.0.0.0/8 and 127.0.0.0/8 hints have no usable /24 broadcast.
      // v0.0.5: 224.0.0.0/3 is multicast / reserved (no host there to wake).
      if (first == 0 || first == 127 || first >= 224) return out;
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
    return sendResult(mac, hostHint) == SEND_OK;
  }

  /**
   * One datagram send, injectable so the delivery loop is testable without a real UDP socket
   * (v0.0.5).
   */
  public interface PacketSender {
    void send(byte[] packet, InetAddress address, int port) throws Exception;
  }

  /**
   * Sends the magic packet ({@link #SEND_REPEATS} datagrams per target so one lost UDP
   * broadcast on Wi-Fi does not fail the wake) and returns a reason code: {@link #SEND_OK},
   * {@link #SEND_BAD_MAC} or {@link #SEND_SOCKET_FAILED}. Never throws.
   */
  public static int sendResult(String mac, String hostHint) {
    byte[] packet = PcProfiles.magicPacket(mac);
    if (packet == null) return SEND_BAD_MAC;
    DatagramSocket socket = null;
    try {
      socket = new DatagramSocket();
      socket.setBroadcast(true);
      final DatagramSocket open = socket;
      return sendWith(
          packet,
          hostHint,
          new PacketSender() {
            @Override
            public void send(byte[] data, InetAddress address, int port) throws Exception {
              open.send(new DatagramPacket(data, data.length, address, port));
            }
          });
    } catch (Exception ignored) {
      return SEND_SOCKET_FAILED;
    } finally {
      if (socket != null) socket.close();
    }
  }

  /**
   * Delivery loop shared by {@link #sendResult}: tries every target and every repeat even when
   * one datagram fails (e.g. the limited broadcast is rejected by the network but the directed
   * broadcast works, or the reverse). Returns SEND_OK when at least one datagram was sent.
   */
  static int sendWith(byte[] packet, String hostHint, PacketSender sender) {
    if (packet == null || sender == null) return SEND_BAD_MAC;
    int delivered = 0;
    for (String target : broadcastTargets(hostHint)) {
      InetAddress addr;
      try {
        addr = InetAddress.getByName(target);
      } catch (Exception ignored) {
        continue;
      }
      for (int i = 0; i < SEND_REPEATS; i++) {
        try {
          sender.send(packet, addr, WOL_PORT);
          delivered++;
        } catch (Exception ignored) {
          // keep trying the remaining repeats / targets
        }
      }
    }
    return delivered > 0 ? SEND_OK : SEND_SOCKET_FAILED;
  }

  /**
   * Lang key of the cause-specific advice shown after a wake attempt (v0.0.4). A sent packet is
   * not a guarantee (BIOS WOL, wired LAN, Fast Startup), so success explains the next checks;
   * a socket failure tells the user to check Wi-Fi instead of just saying "failed".
   */
  public static String guidanceKey(int result, boolean onWifi) {
    if (result == SEND_OK) return "wol_guide_sent";
    if (result == SEND_BAD_MAC) return "mac_invalid_toast";
    return onWifi ? "wol_guide_socket" : "wol_guide_not_wifi";
  }

  private static boolean isByte(String s) {
    if (s == null || s.isEmpty() || s.length() > 3) return false;
    if (s.length() > 1 && s.charAt(0) == '0') return false; // no leading-zero (octal-looking) octet
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c < '0' || c > '9') return false;
    }
    return Integer.parseInt(s) <= 255;
  }
}
