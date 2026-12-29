// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — pure-Java HTTP transport for the PC companion server (HttpURLConnection, JVM-safe).
package dev.warage.padremote;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Sends one {@link RemoteProtocol.Request} to the PC server over the local Wi-Fi. The pairing
 * token always travels in the {@link RemoteProtocol#TOKEN_HEADER} header (never in the URL, so
 * it does not end up in the server's request log line). No Android imports: the desktop JVM
 * tests point it at a loopback HTTP server and verify the 401/200 paths and JSON bodies.
 */
public final class RemoteClient {
  public static final int CONNECT_TIMEOUT_MS = 2500;
  public static final int READ_TIMEOUT_MS = 3500;
  public static final String USER_AGENT = "PadRemote/" + RemoteProtocol.VERSION + " (Android)";
  /** Largest reply body read (clipboard text can be 200k chars → ~800 KB UTF-8). */
  private static final int MAX_REPLY_BYTES = 2 * 1024 * 1024;

  private final String host;
  private final int port;
  private final String token;

  public RemoteClient(String host, int port, String token) {
    this.host = host == null ? "" : host.trim();
    this.port = port;
    this.token = token == null ? "" : token.trim();
  }

  public RemoteClient(RemoteLink.Target target) {
    this(target.host, target.port, target.token);
  }

  /** True when host and token are present and the port is valid (a request can be attempted). */
  public boolean isConfigured() {
    return RemoteLink.isValidHost(host) && RemoteLink.isValidPort(port) && !token.isEmpty();
  }

  /** Executes {@code req}. Never throws: transport failures come back as a transportError Reply. */
  public RemoteProtocol.Reply execute(RemoteProtocol.Request req) {
    if (req == null) {
      return new RemoteProtocol.Reply(0, "", "invalid_request", true);
    }
    HttpURLConnection conn = null;
    try {
      URL url = new URL("http://" + formatHost(host) + ":" + port + req.path);
      conn = (HttpURLConnection) url.openConnection();
      conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
      conn.setReadTimeout(READ_TIMEOUT_MS);
      conn.setUseCaches(false);
      conn.setInstanceFollowRedirects(false);
      conn.setRequestMethod(req.method);
      conn.setRequestProperty("User-Agent", USER_AGENT);
      conn.setRequestProperty("Accept", "application/json");
      conn.setRequestProperty(RemoteProtocol.TOKEN_HEADER, token);
      if (req.body != null) {
        byte[] bytes = req.body.getBytes(StandardCharsets.UTF_8);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setFixedLengthStreamingMode(bytes.length);
        OutputStream out = conn.getOutputStream();
        try {
          out.write(bytes);
          out.flush();
        } finally {
          out.close();
        }
      }
      int code = conn.getResponseCode();
      InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
      String body = in == null ? "" : readLimited(in, MAX_REPLY_BYTES);
      return new RemoteProtocol.Reply(code, body, null, false);
    } catch (IOException e) {
      return new RemoteProtocol.Reply(0, "", networkError(e), true);
    } catch (RuntimeException e) {
      return new RemoteProtocol.Reply(0, "", e.getClass().getSimpleName(), true);
    } finally {
      if (conn != null) conn.disconnect();
    }
  }

  /** GET /api/status — also the connection test. */
  public RemoteProtocol.Reply status() {
    return execute(RemoteProtocol.status());
  }

  /** GET /api/ping — v0.0.6 version / capability probe (a 0.0.5 server answers 405). */
  public RemoteProtocol.Reply ping() {
    return execute(RemoteProtocol.ping());
  }

  /**
   * v0.1.22: exchanges a one-time 6-digit pairing code for the pairing token
   * ({@code POST /api/pair}). No token header is needed for this call; the code goes in the JSON
   * body as text so a leading zero is kept. Invalid code text is refused before any connection.
   */
  public RemoteProtocol.Reply pair(String code) {
    RemoteProtocol.Request req = RemoteProtocol.pair(code);
    if (req == null) return new RemoteProtocol.Reply(0, "", "invalid_code_format", true);
    return execute(req);
  }

  private static String formatHost(String host) {
    String h = host.trim();
    if (h.indexOf(':') >= 0 && !h.startsWith("[")) return "[" + h + "]"; // raw IPv6
    return h;
  }

  private static String readLimited(InputStream in, int limit) throws IOException {
    try {
      ByteArrayOutputStream buf = new ByteArrayOutputStream();
      byte[] chunk = new byte[8192];
      int n;
      while ((n = in.read(chunk)) > 0) {
        if (buf.size() + n > limit) {
          buf.write(chunk, 0, limit - buf.size());
          break;
        }
        buf.write(chunk, 0, n);
      }
      return new String(buf.toByteArray(), StandardCharsets.UTF_8);
    } finally {
      in.close();
    }
  }

  /** Short, localized-friendly network failure tag: timeout / refused / unreachable / network. */
  static String networkError(IOException e) {
    String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase(java.util.Locale.ROOT);
    if (e instanceof java.net.SocketTimeoutException || msg.contains("timed out")) return "timeout";
    if (e instanceof java.net.ConnectException) return "refused";
    if (e instanceof java.net.UnknownHostException) return "unknown_host";
    if (msg.contains("econnrefused") || msg.contains("connection refused")) return "refused";
    return "network";
  }
}
