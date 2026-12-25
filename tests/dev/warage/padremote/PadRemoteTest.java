// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — desktop JVM tests for the pure-Java core (no Android runtime needed).
package dev.warage.padremote;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Runs with: java -cp build/test-classes dev.warage.padremote.PadRemoteTest (from the repo root). */
public final class PadRemoteTest {
  private static int checks = 0;
  private static int failures = 0;

  private static void check(boolean ok, String name) {
    checks++;
    if (!ok) {
      failures++;
      System.out.println("FAIL: " + name);
    }
  }

  private static void eq(Object expected, Object actual, String name) {
    boolean ok = expected == null ? actual == null : expected.equals(actual);
    if (!ok) {
      System.out.println("  expected: " + expected + "\n  actual:   " + actual);
    }
    check(ok, name);
  }

  private static String read(String path) {
    try {
      return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8);
    } catch (IOException e) {
      return "";
    }
  }

  private static String rep(String s, int n) {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < n; i++) b.append(s);
    return b.toString();
  }

  private static byte[] readAll(java.io.InputStream in) throws IOException {
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    byte[] buf = new byte[4096];
    int n;
    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    return out.toByteArray();
  }

  private static boolean exists(String path) {
    return new File(path).exists();
  }

  public static void main(String[] args) throws Exception {
    protocolRequests();
    jsonParsing();
    remoteLink();
    trackpadMath();
    clipHistory();
    remoteClientHttp();
    glassOpacity();
    neutralBackgroundInvariant();
    themeMode();
    iconConsistency();
    languageCoverage();
    manifestAndSources();
    appUpdater();
    singleFlightAndUpdatePopup();
    glassSliderTrack();
    narrowLayout();
    releaseV002Invariants();
    releaseV003Invariants();
    releaseV004Invariants();
    System.out.println("checks=" + checks + " failures=" + failures);
    if (failures > 0) System.exit(1);
  }

  // ------------------------------------------------------------------ protocol

  private static void protocolRequests() {
    RemoteProtocol.Request r = RemoteProtocol.status();
    eq("GET", r.method, "status is GET");
    eq("/api/status", r.path, "status path");
    check(r.body == null, "status has no body");

    r = RemoteProtocol.move(12.5, -3.0);
    eq("POST", r.method, "move POST");
    eq("/api/mouse/move", r.path, "move path");
    eq("{\"dx\":12.5,\"dy\":-3}", r.body, "move body");

    eq("{\"dx\":0,\"dy\":0}", RemoteProtocol.move(0, -0.0).body, "move zero body");
    eq("{\"dx\":1.25,\"dy\":2.5}", RemoteProtocol.move(1.2504, 2.5).body, "move rounds to 2 decimals");

    eq("{\"button\":\"left\",\"count\":1}", RemoteProtocol.click("left", 1).body, "left click");
    eq("{\"button\":\"right\",\"count\":2}", RemoteProtocol.click("right", 2).body, "right double click");
    eq("{\"button\":\"left\",\"count\":1}", RemoteProtocol.click("bogus", 0).body, "bogus button normalizes to left, count>=1");
    eq("{\"button\":\"right\",\"count\":3}", RemoteProtocol.click("RIGHT", 99).body, "count capped at 3");

    eq("{\"button\":\"left\",\"state\":\"down\"}", RemoteProtocol.button("left", true).body, "button down");
    eq("{\"button\":\"left\",\"state\":\"up\"}", RemoteProtocol.button("left", false).body, "button up");

    eq("/api/mouse/scroll", RemoteProtocol.scroll(0, 120).path, "scroll path");
    eq("{\"dx\":0,\"dy\":120}", RemoteProtocol.scroll(0, 120).body, "scroll body");

    for (String k : new String[] {"enter", "esc", "backspace", "win", "alt_tab", "ctrl_c", "ctrl_v", "arrow_up"}) {
      RemoteProtocol.Request kr = RemoteProtocol.key(k);
      check(kr != null && kr.path.equals("/api/key") && kr.body.contains("\"action\":\"" + k + "\""), "key " + k);
    }
    check(RemoteProtocol.key("format_disk") == null, "unknown key rejected client-side");
    check(RemoteProtocol.key(null) == null, "null key rejected");

    for (String k : new String[] {"show_desktop", "f11", "ctrl_w", "ctrl_shift_t", "alt_f4"}) {
      RemoteProtocol.Request kr = RemoteProtocol.key(k);
      check(kr != null && kr.path.equals("/api/key") && kr.body.equals("{\"action\":\"" + k + "\"}"),
          "quick shortcut " + k);
    }
    check(RemoteProtocol.KEY_ACTIONS.containsAll(
            Arrays.asList("f11", "ctrl_w", "ctrl_shift_t", "alt_f4", "show_desktop")),
        "v0.0.2 shortcut whitelist");

    eq("/api/mouse/zoom", RemoteProtocol.zoom(2).path, "zoom path");
    eq("{\"delta\":2}", RemoteProtocol.zoom(2).body, "zoom in body");
    eq("{\"delta\":-3}", RemoteProtocol.zoom(-3).body, "zoom out body");
    eq("{\"delta\":10}", RemoteProtocol.zoom(99).body, "zoom clamped to +10");
    eq("{\"delta\":-10}", RemoteProtocol.zoom(-99).body, "zoom clamped to -10");
    check(RemoteProtocol.zoom(0) == null, "zero zoom not sent");

    eq(
        "{\"action\":\"type\",\"text\":\"hi \\\"there\\\"\\n\"}",
        RemoteProtocol.typeText("hi \"there\"\n").body,
        "type text escapes quotes and newlines");
    check(RemoteProtocol.typeText(rep("x", 200001)).body.length() < 200100, "type text capped");
    check(RemoteProtocol.typeText(null) == null, "null text rejected");

    eq("{\"action\":\"play_pause\"}", RemoteProtocol.media("play_pause").body, "media play_pause");
    check(RemoteProtocol.media("eject") == null, "unknown media rejected");
    eq("{\"value\":55}", RemoteProtocol.volume(55).body, "volume body");
    eq("{\"value\":100}", RemoteProtocol.volume(500).body, "volume clamped high");
    eq("{\"value\":0}", RemoteProtocol.volume(-5).body, "volume clamped low");

    eq("/api/clipboard", RemoteProtocol.clipboardSet("abc").path, "clipboard set path");
    eq("{\"op\":\"set\",\"text\":\"abc\"}", RemoteProtocol.clipboardSet("abc").body, "clipboard set body");
    eq("{\"op\":\"get\"}", RemoteProtocol.clipboardGet().body, "clipboard get body");

    eq("/api/openurl", RemoteProtocol.openUrl("naver.com").path, "openurl path");
    eq("{\"url\":\"https://naver.com\"}", RemoteProtocol.openUrl("naver.com").body, "openurl adds https");
    check(RemoteProtocol.openUrl("file:///C:/Windows/calc.exe") == null, "openurl rejects file://");
    check(RemoteProtocol.openUrl("javascript:alert(1)") == null, "openurl rejects javascript:");
    check(RemoteProtocol.openUrl("cmd://calc") == null, "openurl rejects cmd://");

    eq(
        "{\"action\":\"shutdown\",\"confirm\":true}",
        RemoteProtocol.power("shutdown", true).body,
        "power shutdown confirm true");
    eq(
        "{\"action\":\"lock\",\"confirm\":false}",
        RemoteProtocol.power("lock", false).body,
        "power lock");
    check(RemoteProtocol.power("format", true) == null, "unknown power rejected");
    check(RemoteProtocol.requiresConfirmation("restart"), "restart requires confirm");
    check(RemoteProtocol.requiresConfirmation("shutdown"), "shutdown requires confirm");
    check(!RemoteProtocol.requiresConfirmation("lock"), "lock does not need confirm");
    check(!RemoteProtocol.requiresConfirmation("screen_off"), "screen_off does not need confirm");
    check(!RemoteProtocol.requiresConfirmation("sleep"), "sleep does not need confirm");

    eq("X-PadRemote-Token", RemoteProtocol.TOKEN_HEADER, "token header name");
    eq(8765, RemoteProtocol.DEFAULT_PORT, "default port");
    eq("0.0.4", RemoteProtocol.VERSION, "protocol version");
  }

  private static void jsonParsing() {
    Map<String, Object> m =
        RemoteProtocol.parseObject("{\"ok\":true,\"name\":\"MY-PC\",\"version\":\"0.0.1\",\"n\":3}");
    check(RemoteProtocol.bool(m, "ok"), "parse ok true");
    eq("MY-PC", RemoteProtocol.str(m, "name"), "parse name");
    eq("3.0", String.valueOf(m.get("n")), "parse number");
    check(RemoteProtocol.bool(RemoteProtocol.parseObject("{\"ok\":1}"), "ok"), "ok numeric 1 is truthy");
    check(!RemoteProtocol.bool(RemoteProtocol.parseObject("{\"ok\":false}"), "ok"), "ok false");

    Map<String, Object> text = RemoteProtocol.parseObject("{\"ok\":true,\"text\":\"line1\\nline2 \\\"q\\\" \\u2713\"}");
    eq("line1\nline2 \"q\" \u2713", RemoteProtocol.str(text, "text"), "parse escaped text");

    check(RemoteProtocol.parseObject("not json").isEmpty(), "malformed json -> empty map");
    check(RemoteProtocol.parseObject(null).isEmpty(), "null json -> empty map");
    check(RemoteProtocol.parseObject("").isEmpty(), "empty json -> empty map");

    RemoteProtocol.Reply ok = new RemoteProtocol.Reply(200, "{\"ok\":true,\"name\":\"PC\"}", null, false);
    check(ok.ok(), "reply 200 ok");
    RemoteProtocol.Reply denied = new RemoteProtocol.Reply(401, "{\"ok\":false,\"error\":\"unauthorized\"}", null, false);
    check(!denied.ok(), "reply 401 not ok");
    eq("unauthorized", denied.errorText(), "reply error field");
    RemoteProtocol.Reply transport = new RemoteProtocol.Reply(0, "", "timeout", true);
    check(!transport.ok(), "transport error not ok");
    eq("timeout", transport.errorText(), "transport error text");
    eq("HTTP 500", new RemoteProtocol.Reply(500, "", null, false).errorText(), "plain http error text");

    // quote/escape round trip through the parser
    String tricky = "a\"b\\c\nd\te\rf\u0001g 안녕";
    String quoted = RemoteProtocol.quote(tricky);
    Map<String, Object> back = RemoteProtocol.parseObject("{\"v\":" + quoted + "}");
    eq(tricky, RemoteProtocol.str(back, "v"), "quote/parse round trip");
  }

  // ------------------------------------------------------------------ link / address rules

  private static void remoteLink() {
    RemoteLink.Target t =
        RemoteLink.parsePairingLink("http://192.168.0.12:8765/?token=0123456789abcdef0123456789abcdef");
    eq("192.168.0.12", t.host, "pairing url host");
    eq(8765, t.port, "pairing url port");
    eq("0123456789abcdef0123456789abcdef", t.token, "pairing url token");
    eq("http://192.168.0.12:8765/?token=0123456789abcdef0123456789abcdef", t.pairingUrl(), "pairing url round trip");

    t = RemoteLink.parsePairingLink("192.168.0.5");
    eq("192.168.0.5", t.host, "bare host");
    eq(8765, t.port, "bare host default port");
    eq("", t.token, "bare host no token");

    t = RemoteLink.parsePairingLink("10.0.0.7:9000");
    eq("10.0.0.7", t.host, "host:port host");
    eq(9000, t.port, "host:port port");

    t = RemoteLink.parsePairingLink("http://my-pc.local:8765/?token=abc#frag");
    eq("my-pc.local", t.host, ".local host");
    eq("abc", t.token, "token before #frag");

    t = RemoteLink.parsePairingLink("https://192.168.1.9/?token=tok&x=1");
    eq("192.168.1.9", t.host, "https url host");
    eq(8765, t.port, "url without port uses default");
    eq("tok", t.token, "first token param");

    t = RemoteLink.parsePairingLink("bad host!!");
    check(!t.hasHost(), "invalid host rejected");
    eq(8765, t.port, "invalid host default port");

    eq("192.168.0.12", RemoteLink.cleanHost(" http://192.168.0.12:8765/x "), "cleanHost strips scheme/port/path");
    eq(9000, RemoteLink.portInHostInput("10.0.0.7:9000"), "portInHostInput");
    eq(-1, RemoteLink.portInHostInput("10.0.0.7"), "portInHostInput none");
    eq(8765, RemoteLink.parsePort("", 8765), "parsePort empty -> fallback");
    eq(8765, RemoteLink.parsePort("99999", 8765), "parsePort out of range -> fallback");
    eq(1234, RemoteLink.parsePort(" 1234 ", 8765), "parsePort trims");

    check(RemoteLink.isValidPort(1) && RemoteLink.isValidPort(65535), "port bounds");
    check(!RemoteLink.isValidPort(0) && !RemoteLink.isValidPort(65536), "port out of bounds");
    check(RemoteLink.isValidHost("192.168.0.2"), "valid ipv4 host");
    check(RemoteLink.isValidHost("my-pc.local"), "valid hostname");
    check(!RemoteLink.isValidHost("a b"), "host with space rejected");
    check(!RemoteLink.isValidHost("a/b"), "host with slash rejected");
    check(RemoteLink.isValidToken("abcDEF123-_"), "valid token charset");
    check(!RemoteLink.isValidToken(""), "empty token rejected");
    check(!RemoteLink.isValidToken("has space"), "token with space rejected");
    check(!RemoteLink.isValidToken("한글"), "non-ascii token rejected");

    check(RemoteLink.isLanHost("192.168.0.5"), "lan 192.168");
    check(RemoteLink.isLanHost("10.1.2.3"), "lan 10/8");
    check(RemoteLink.isLanHost("172.16.0.1") && RemoteLink.isLanHost("172.31.9.9"), "lan 172.16/12");
    check(RemoteLink.isLanHost("localhost") && RemoteLink.isLanHost("pc.local"), "lan localhost/.local");
    check(!RemoteLink.isLanHost("8.8.8.8"), "public ip not lan");
    check(!RemoteLink.isLanHost("172.32.0.1"), "172.32 not lan");
    check(!RemoteLink.isLanHost("example.com"), "public domain not lan");

    // open-URL policy (client side mirror of the server whitelist)
    eq("https://naver.com", RemoteLink.normalizeOpenUrl("naver.com"), "bare domain gets https");
    eq("https://www.naver.com/a?b=1", RemoteLink.normalizeOpenUrl("www.naver.com/a?b=1"), "bare path domain");
    eq("http://192.168.0.2:8080/x", RemoteLink.normalizeOpenUrl("http://192.168.0.2:8080/x"), "http url kept");
    eq("https://example.com/", RemoteLink.normalizeOpenUrl("https://example.com/"), "https url kept");
    eq("https://example.com", RemoteLink.normalizeOpenUrl("//example.com"), "protocol-relative becomes https");
    String[] bad = {
      "file:///C:/Windows/System32/calc.exe", "file:///etc/passwd", "cmd://calc", "javascript:alert(1)",
      "data:text/html,<script>alert(1)</script>", "ftp://example.com/file", "smb://server/share",
      "http://user:pass@example.com", "https://example.com/a b", "", "   ", "http://", "https://",
      "https://exa mple.com", "mailto:a@b.com", "tel:1234", "bitcoin:abc"
    };
    for (String b : bad) {
      check(RemoteLink.normalizeOpenUrl(b) == null, "open url rejected: " + b);
    }
    eq("py -3 padremote_server.py --port 8765", RemoteLink.serverCommand(8765), "server command");
    eq("py -3 padremote_server.py --port 8765", RemoteLink.serverCommand(-1), "server command fallback port");
  }

  private static void trackpadMath() {
    eq(100, TrackpadMath.clampSensitivity(100), "sens clamp 100");
    eq(20, TrackpadMath.clampSensitivity(1), "sens clamp low");
    eq(300, TrackpadMath.clampSensitivity(1000), "sens clamp high");
    eq(1.5, TrackpadMath.cursorGain(100), "cursor gain 100%");
    eq(0.3, TrackpadMath.cursorGain(20), "cursor gain 20%");
    eq(4.5, TrackpadMath.cursorGain(300), "cursor gain 300%");

    double[] mv = TrackpadMath.move(10, 0, 100);
    check(mv[0] > 15.0 && mv[0] < 16.0 && mv[1] == 0, "move scales by gain (+mild boost)");
    double[] slow = TrackpadMath.move(10, 0, 20);
    check(slow[0] < mv[0], "lower sensitivity moves less");
    double[] clamped = TrackpadMath.move(10000, -10000, 300);
    eq(TrackpadMath.MAX_MOVE, clamped[0], "move clamped x");
    eq(-TrackpadMath.MAX_MOVE, clamped[1], "move clamped y");

    // Finger moves down (dy>0): natural scroll => content follows => wheel negative (scroll up).
    double nat = TrackpadMath.scrollWheel(0, 100, 100, true);
    double classic = TrackpadMath.scrollWheel(0, 100, 100, false);
    check(nat > 0, "natural scroll: finger down -> content follows (positive wheel)");
    check(classic < 0, "classic scroll: finger down -> negative wheel");
    eq(-nat, classic, "classic is the inverse of natural");
    eq(45.0, nat, "scroll factor 0.45 at 100%");
    check(Math.abs(TrackpadMath.scrollWheel(0, 100, 200, true)) == 90.0, "scroll sens 200%");
    check(TrackpadMath.scrollWheel(0, 100000, 300, true) == TrackpadMath.MAX_WHEEL, "wheel clamped");
    check(TrackpadMath.scrollWheelX(10, 100, true) == 4.5, "horizontal wheel");

    // v0.0.2 pinch-to-zoom (Ctrl+wheel notches from finger distance change).
    double acc = TrackpadMath.pinchAccumulate(0.0, 100.0, 115.0);
    check(Math.abs(acc - Math.log(1.15)) < 1e-9, "pinch accumulates log distance ratio");
    eq(1, TrackpadMath.pinchSteps(acc), "15% apart is one zoom-in notch");
    double rem = TrackpadMath.pinchRemainder(acc, 1);
    check(rem > 0 && rem < TrackpadMath.PINCH_LOG_STEP, "pinch remainder keeps sub-step delta");
    eq(0, TrackpadMath.pinchSteps(rem), "tiny remainder is not a notch");
    eq(-1, TrackpadMath.pinchSteps(TrackpadMath.pinchAccumulate(0.0, 115.0, 100.0)), "pinch in zooms out");
    eq(0, TrackpadMath.pinchSteps(TrackpadMath.pinchAccumulate(0.0, 100.0, 105.0)), "small wobble is not a zoom");
    eq(2, TrackpadMath.pinchSteps(TrackpadMath.pinchAccumulate(0.0, 100.0, 130.0)), "30% apart is two notches");
    eq(0.0, TrackpadMath.pinchAccumulate(0.0, 0.0, 100.0), "zero base distance ignored");
    eq(0.0, TrackpadMath.pinchAccumulate(0.0, 10.0, 20.0), "fingers too close ignored");
    eq(0, TrackpadMath.pinchSteps(Double.NaN), "NaN accumulator yields no zoom");
    check(Math.abs(TrackpadMath.pinchRemainder(0.2399, 0) - 0.2399) < 1e-9, "zero steps keep remainder");

    check(TrackpadMath.isTap(1, 5f, 120, 0f), "short still touch is a tap");
    check(!TrackpadMath.isTap(1, 40f, 120, TrackpadMath.TAP_SLOP_DP), "travel beyond slop is not a tap");
    check(!TrackpadMath.isTap(1, 5f, 500, TrackpadMath.TAP_SLOP_DP), "long press is not a tap");
    check(!TrackpadMath.isTap(2, 1f, 100, TrackpadMath.TAP_SLOP_DP), "two-finger tap is not a left tap");
    check(TrackpadMath.isTwoFingerTap(6f, 150, 0f), "two-finger tap");
    check(!TrackpadMath.isTwoFingerTap(40f, 150, 0f), "two-finger drag is not a tap");
    check(TrackpadMath.isDoubleTap(150, 10f), "double tap within window/slop");
    check(!TrackpadMath.isDoubleTap(500, 10f), "double tap too late");
    check(!TrackpadMath.isDoubleTap(100, 80f), "double tap too far");
    check(!TrackpadMath.isDoubleTap(-1, 0), "no previous tap");

    eq(0, TrackpadMath.volumePresses(50, 50), "volume no change");
    eq(5, TrackpadMath.volumePresses(50, 60), "volume +10 is 5 presses");
    eq(-5, TrackpadMath.volumePresses(50, 40), "volume -10 is -5 presses");
    eq(1, TrackpadMath.volumePresses(50, 51), "tiny change still presses once");
  }

  private static void clipHistory() {
    List<String> h = ClipHistory.add((String) null, "https://naver.com");
    eq(1, h.size(), "history add first");
    h = ClipHistory.add(h, "안녕\n여러 줄");
    eq(2, h.size(), "history add second");
    eq("안녕\n여러 줄", h.get(0), "newest first");
    String enc = ClipHistory.encode(h);
    List<String> back = ClipHistory.decode(enc);
    eq(2, back.size(), "history encode/decode size");
    eq("안녕\n여러 줄", back.get(0), "history keeps newline");
    eq("https://naver.com", back.get(1), "history keeps link");
    h = ClipHistory.add(h, "https://naver.com");
    eq(2, h.size(), "duplicate moves to front, not added twice");
    eq("https://naver.com", h.get(0), "duplicate is now first");
    for (int i = 0; i < 30; i++) h = ClipHistory.add(h, "item" + i);
    eq(ClipHistory.MAX, h.size(), "history capped");
    eq("item29", h.get(0), "history newest at front after cap");
    check(ClipHistory.decode(null).isEmpty() && ClipHistory.decode("").isEmpty(), "empty history decode");
    check(ClipHistory.encode(new ArrayList<>()).isEmpty(), "empty history encode");
    eq(400, ClipHistory.add((String) null, rep("x", 1000)).get(0).length(), "entry capped at 400");
  }

  // ------------------------------------------------------------------ RemoteClient against a local HTTP server

  private static void remoteClientHttp() throws Exception {
    final int[] seen = new int[3]; // requests, last content length, last auth flag
    final String[] lastBody = new String[1];
    final String[] lastToken = new String[1];
    final String validToken = "0123456789abcdef0123456789abcdef";
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/api/",
        new HttpHandler() {
          @Override
          public void handle(HttpExchange ex) throws IOException {
            seen[0]++;
            String tok = ex.getRequestHeaders().getFirst(RemoteProtocol.TOKEN_HEADER);
            lastToken[0] = tok;
            if (!validToken.equals(tok)) {
              respond(ex, 401, "{\"ok\":false,\"error\":\"unauthorized\"}");
              return;
            }
            if (ex.getRequestURI().getPath().equals("/api/status")) {
              respond(ex, 200, "{\"ok\":true,\"name\":\"DESKTOP-TEST\",\"version\":\"0.0.1\",\"platform\":\"windows\"}");
              return;
            }
            byte[] body = readAll(ex.getRequestBody());
            lastBody[0] = new String(body, StandardCharsets.UTF_8);
            seen[1] = body.length;
            if (ex.getRequestURI().getPath().equals("/api/openurl")) {
              respond(ex, 400, "{\"ok\":false,\"error\":\"invalid_url_scheme\"}");
              return;
            }
            respond(ex, 200, "{\"ok\":true}");
          }
        });
    server.start();
    int port = server.getAddress().getPort();
    try {
      RemoteClient wrong = new RemoteClient("127.0.0.1", port, "wrong-token");
      RemoteProtocol.Reply denied = wrong.status();
      eq(401, denied.code, "401 for wrong token");
      check(!denied.ok(), "wrong token not ok");
      eq("unauthorized", denied.errorText(), "401 error text unauthorized");
      eq("wrong-token", lastToken[0], "token travels in header");

      RemoteClient client = new RemoteClient("127.0.0.1", port, validToken);
      check(client.isConfigured(), "client configured");
      RemoteProtocol.Reply st = client.status();
      check(st.ok(), "status ok with token");
      eq("DESKTOP-TEST", RemoteProtocol.str(st.json(), "name"), "status pc name");
      eq("0.0.1", RemoteProtocol.str(st.json(), "version"), "status version");

      RemoteProtocol.Reply mv = client.execute(RemoteProtocol.move(12.5, -3));
      check(mv.ok(), "move ok");
      eq("{\"dx\":12.5,\"dy\":-3}", lastBody[0], "move JSON reached server");
      eq(validToken, lastToken[0], "token on post");
      check(seen[0] >= 3, "server saw requests");

      RemoteProtocol.Reply bad = client.execute(RemoteProtocol.openUrl("https://example.com"));
      eq(400, bad.code, "400 propagated");
      eq("invalid_url_scheme", bad.errorText(), "400 error text");

      // nothing listening on this port → transport error, not an exception
      RemoteClient dead = new RemoteClient("127.0.0.1", 1, validToken);
      RemoteProtocol.Reply refused = dead.status();
      check(refused.transportError && !refused.ok(), "closed port -> transport error");
      check(refused.errorText() != null && !refused.errorText().isEmpty(), "transport error text present");

      check(!new RemoteClient("", 8765, validToken).isConfigured(), "empty host not configured");
      check(!new RemoteClient("127.0.0.1", 8765, "").isConfigured(), "empty token not configured");
      check(new RemoteClient(RemoteLink.parsePairingLink("http://127.0.0.1:" + port + "/?token=" + validToken)).isConfigured(),
          "constructed from parsed pairing link");
    } finally {
      server.stop(0);
    }
  }

  private static void respond(HttpExchange ex, int code, String json) throws IOException {
    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
    ex.sendResponseHeaders(code, bytes.length);
    OutputStream out = ex.getResponseBody();
    out.write(bytes);
    out.close();
  }

  // ------------------------------------------------------------------ Liquid Glass / opaque dialog invariants

  private static void glassOpacity() {
    eq(0, GlassOpacity.DIALOG_PERCENT, "DIALOG_PERCENT is 0 (opaque)");
    eq(0, GlassOpacity.dialogPercent(0), "dialog percent ignores card 0");
    eq(0, GlassOpacity.dialogPercent(100), "dialog percent ignores card 100");
    eq(0, GlassOpacity.dialogPercent(37), "dialog percent fixed");
    for (int p = 0; p <= 100; p += 7) {
      eq(255, GlassOpacity.fillAlpha(GlassOpacity.STYLE_DIALOG, p), "dialog fill alpha 255 at " + p);
      check(Math.abs(GlassOpacity.highlightScale(GlassOpacity.STYLE_DIALOG, p) - GlassOpacity.DIALOG_GLOSS) < 1e-9,
          "dialog gloss fixed at " + p);
      check(!GlassOpacity.previewTargets(false, GlassOpacity.STYLE_DIALOG, false), "card slider never repaints dialog");
      check(!GlassOpacity.previewTargets(true, GlassOpacity.STYLE_DIALOG, true), "dock slider never repaints dialog");
    }
    check(!GlassOpacity.followsSlider(GlassOpacity.STYLE_DIALOG), "dialog does not follow sliders");
    check(GlassOpacity.followsSlider(GlassOpacity.STYLE_CARD), "card follows slider");
    check(GlassOpacity.followsSlider(GlassOpacity.STYLE_CAPSULE), "capsule follows slider");

    eq(255, GlassOpacity.fillAlpha(GlassOpacity.STYLE_CARD, 0), "card 0% fully opaque");
    eq(0, GlassOpacity.fillAlpha(GlassOpacity.STYLE_CARD, 100), "card 100% truly clear");
    eq(0, GlassOpacity.fillAlpha(GlassOpacity.STYLE_CAPSULE, 100), "dock 100% truly clear");
    check(GlassOpacity.fillAlpha(GlassOpacity.STYLE_CARD, 20) < 255 && GlassOpacity.fillAlpha(GlassOpacity.STYLE_CARD, 20) > 180,
        "card 20% mostly opaque");
    eq(0.0, GlassOpacity.highlightScale(100), "100% no sheen");
    eq(1.0, GlassOpacity.highlightScale(0), "0% full sheen");
    eq(0.0f, GlassOpacity.backdropAlpha(100), "100% no backdrop blur");
    eq(1.0f, GlassOpacity.backdropAlpha(0), "0% full blur");
    check(GlassOpacity.indicatorFillScale(50) >= 0.75 && GlassOpacity.indicatorFillScale(500) >= 0.75,
        "selected pill stays visible");

    // two separate channels: dock key / card key, defaults 50 / 20
    eq(GlassOpacity.DEFAULT_DOCK, GlassOpacity.dockFromStored(null, null, null), "dock default 50");
    eq(GlassOpacity.DEFAULT_CARD, GlassOpacity.cardFromStored(null), "card default 20");
    eq(50, GlassOpacity.DEFAULT_DOCK, "DEFAULT_DOCK 50");
    eq(20, GlassOpacity.DEFAULT_CARD, "DEFAULT_CARD 20");
    eq(87, GlassOpacity.dockFromStored("87", "100", "clear"), "dock key wins");
    eq(100, GlassOpacity.dockFromStored(null, "100", "dense"), "legacy single slider migrates to dock");
    eq(20, GlassOpacity.cardFromStored(null), "legacy slider never leaks into card");
    eq(0, GlassOpacity.dockFromStored("-5", null, null), "dock clamped low");
    eq(100, GlassOpacity.cardFromStored("199"), "card clamped high");
    eq("45%", GlassOpacity.label(45), "label");
    check(GlassOpacity.previewTargets(true, GlassOpacity.STYLE_CAPSULE, true), "dock slider repaints capsule");
    check(!GlassOpacity.previewTargets(false, GlassOpacity.STYLE_CARD, true), "dock slider leaves card");
    check(GlassOpacity.previewTargets(false, GlassOpacity.STYLE_CARD, false), "card slider repaints card");
    check(!GlassOpacity.previewTargets(true, GlassOpacity.STYLE_CAPSULE, false), "card slider leaves capsule");
  }

  private static void neutralBackgroundInvariant() {
    String ambient = read("src/dev/warage/padremote/AmbientBackground.java");
    check(ambient.contains("LIGHT_TOP = 0xFFF7F8FA"), "light top neutral F7F8FA");
    check(ambient.contains("LIGHT_BOTTOM = 0xFFF5F6F8"), "light bottom neutral F5F6F8");
    check(ambient.contains("DARK_TOP = 0xFF101216"), "dark top neutral 101216");
    check(ambient.contains("DARK_BOTTOM = 0xFF0C0E12"), "dark bottom neutral 0C0E12");
    check(!ambient.contains("RadialGradient") && !ambient.contains("SweepGradient"), "no radial gradient / orbs in background");
    check(!ambient.contains("RadialGradient") && !ambient.contains("SweepGradient"), "no ambient orb drawables");
    // only the two vertical gradient endpoints: no hue-shifted third colour.
    Pattern colors = Pattern.compile("0x[0-9A-Fa-f]{8}");
    Matcher m = colors.matcher(ambient);
    Set<String> found = new HashSet<>();
    while (m.find()) found.add(m.group().toUpperCase().replace("0X", "0x"));
    eq(new HashSet<>(Arrays.asList("0xFFF7F8FA", "0xFFF5F6F8", "0xFF101216", "0xFF0C0E12")), found,
        "AmbientBackground uses only the four neutral colours");

    String css = read("pc-server/web/style.css");
    check(css.contains("--bg: #F5F6F8"), "PWA light background #F5F6F8");
    check(css.contains("--bg: #0E1014"), "PWA dark background #0E1014");
    check(!css.contains("radial-gradient"), "PWA has no radial gradient / orbs");
    String pwaBg = css.substring(css.indexOf(".app {"), css.indexOf("}", css.indexOf(".app {")));
    check(pwaBg.contains("background: var(--bg)"), "PWA app background is the solid neutral bg");
    String modal = css.substring(css.indexOf(".modal {"), css.indexOf("}", css.indexOf(".modal {")));
    check(!modal.contains("--card-alpha") && !modal.contains("--dock-alpha"), "PWA dialog ignores glass sliders");
    check(modal.contains("opacity: 1"), "PWA dialog opaque");
    check(modal.contains("background: var(--dialog-bg)"), "PWA dialog solid surface");

    // Android + PWA dialogs both use the opaque dialog drawable / var, never the slider values.
    String liquid = read("src/dev/warage/padremote/LiquidGlassDrawable.java");
    check(liquid.contains("STYLE_DIALOG, density(c), GlassOpacity.DIALOG_PERCENT"),
        "Android dialog drawable built with DIALOG_PERCENT");
    String main = read("src/dev/warage/padremote/MainActivity.java");
    check(main.contains("LiquidGlassDrawable.dialog(this)"), "MainActivity dialogs use the opaque dialog surface");
  }

  private static void themeMode() {
    eq(ThemeMode.DARK, ThemeMode.normalize(null), "theme default dark");
    eq(ThemeMode.LIGHT, ThemeMode.normalize("light"), "theme light");
    eq(ThemeMode.SYSTEM, ThemeMode.normalize("system"), "theme system");
    eq(ThemeMode.DARK, ThemeMode.normalize("weird"), "theme unknown -> dark");
    check(ThemeMode.isDark(ThemeMode.DARK, 0), "dark mode is dark");
    check(!ThemeMode.isDark(ThemeMode.LIGHT, ThemeMode.NIGHT_YES), "light mode stays light at night");
    check(ThemeMode.isDark(ThemeMode.SYSTEM, ThemeMode.NIGHT_YES), "system follows night");
    check(!ThemeMode.isDark(ThemeMode.SYSTEM, ThemeMode.NIGHT_NO), "system follows day");
    eq(0, ThemeMode.overrideUiMode(ThemeMode.SYSTEM, ThemeMode.NIGHT_YES), "system leaves uiMode undefined");
    check((ThemeMode.overrideUiMode(ThemeMode.DARK, ThemeMode.NIGHT_NO) & ThemeMode.NIGHT_MASK) == ThemeMode.NIGHT_YES,
        "explicit dark overrides day");
  }

  // ------------------------------------------------------------------ icons

  private static void iconConsistency() {
    List<IconChoice.Option> options = IconChoice.options();
    eq(5, options.size(), "five icon options");
    List<String> ids = new ArrayList<>();
    for (IconChoice.Option o : options) ids.add(o.id);
    eq(Arrays.asList("classic", "dark", "light", "cursor", "media"), ids, "icon ids and order");
    eq("classic", IconChoice.DEFAULT_ID, "default icon id");
    eq("classic", IconChoice.normalize(null), "null id falls back to classic");
    eq("classic", IconChoice.normalize("amber"), "legacy padcts id falls back to classic");
    check(IconChoice.isValid("cursor") && !IconChoice.isValid("violet"), "validity");

    String manifest = read("AndroidManifest.xml");
    for (IconChoice.Option o : options) {
      eq("dev.warage.padremote.Launcher" + cap(o.id), o.aliasClassName, "alias class for " + o.id);
      check(manifest.contains("android:name=\".Launcher" + cap(o.id) + "\""), "manifest alias " + o.id);
      check(manifest.contains("android:icon=\"@mipmap/ic_launcher_" + o.id + "\""), "manifest icon " + o.id);
      check(manifest.contains("android:roundIcon=\"@mipmap/ic_launcher_" + o.id + "_round\""),
          "manifest round icon " + o.id);
      check(exists("res/mipmap-xxxhdpi/ic_launcher_" + o.id + ".png"), "legacy png " + o.id);
      check(exists("res/mipmap-xxxhdpi/ic_launcher_" + o.id + "_round.png"), "round png " + o.id);
      check(exists("res/mipmap-xxxhdpi/ic_launcher_" + o.id + "_foreground.png"), "foreground png " + o.id);
      check(exists("res/mipmap-xxxhdpi/ic_launcher_" + o.id + "_monochrome.png"), "monochrome png " + o.id);
      check(exists("res/mipmap-anydpi-v26/ic_launcher_" + o.id + ".xml"), "adaptive xml " + o.id);
      check(exists("res/drawable-nodpi/ic_icon_preview_" + o.id + ".png"), "preview png " + o.id);
      eq("ic_launcher_" + o.id + "_round", o.logoResName(), "in-app logo res " + o.id);
      for (String lang : Lang.SUPPORTED) {
        String label = Lang.t(lang, "icon_" + o.id);
        check(label != null && !label.isEmpty() && !label.startsWith("icon_"), "icon label " + o.id + " in " + lang);
      }
    }
    // exactly one enabled alias (classic) and four disabled
    eq(1, count(manifest, "android:enabled=\"true\""), "exactly one alias enabled in manifest");
    eq(4, count(manifest, "android:enabled=\"false\""), "four aliases disabled in manifest");
    String classicBlock = manifest.substring(manifest.indexOf(".LauncherClassic"));
    check(classicBlock.contains("android:enabled=\"true\""), "classic alias is the enabled one");

    Map<String, Boolean> states = IconChoice.statesFor("media");
    int enabled = 0;
    for (Map.Entry<String, Boolean> e : states.entrySet()) if (e.getValue()) enabled++;
    eq(1, enabled, "statesFor enables exactly one");
    eq("dev.warage.padremote.LauncherMedia", IconChoice.enableOrder("media").get(0), "chosen alias enabled first");
    eq(5, IconChoice.enableOrder("dark").size(), "enableOrder covers 5 aliases (chosen + 4)");
    check(IconChoice.switchNotice("cursor").contains(Lang.t("icon_cursor")), "switch notice names the icon");

    // In-app logo + preview mapping in MainActivity covers all five ids.
    String main = read("src/dev/warage/padremote/MainActivity.java");
    for (IconChoice.Option o : options) {
      check(main.contains("R.mipmap.ic_launcher_" + o.id + "_round"), "MainActivity logo mapping " + o.id);
      check(main.contains("R.drawable.ic_icon_preview_" + o.id), "MainActivity preview mapping " + o.id);
    }
  }

  private static int count(String haystack, String needle) {
    int n = 0, i = 0;
    while ((i = haystack.indexOf(needle, i)) >= 0) {
      n++;
      i += needle.length();
    }
    return n;
  }

  private static String cap(String s) {
    return s.substring(0, 1).toUpperCase() + s.substring(1);
  }

  // ------------------------------------------------------------------ language coverage

  private static void languageCoverage() {
    eq(Arrays.asList("ko", "en", "zh", "ja", "ru", "th"), Lang.SUPPORTED, "six languages");
    int missing = 0;
    for (String key : Lang.keys()) {
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        if (v == null || v.trim().isEmpty() || v.equals(key)) {
          missing++;
          System.out.println("  missing translation: " + key + " [" + lang + "]");
        }
      }
    }
    eq(0, missing, "every key translated in all six languages");
    check(Lang.keys().size() > 500, "translation table populated (" + Lang.keys().size() + " keys)");

    // Keys referenced by the UI sources must exist in the table (catches typos and dangling keys).
    String[] sources = {
      "src/dev/warage/padremote/MainActivity.java",
      "src/dev/warage/padremote/Views.java",
      "src/dev/warage/padremote/UpdateCenter.java",
      "src/dev/warage/padremote/IconChoice.java",
      "src/dev/warage/padremote/LiquidGlassDrawable.java"
    };
    Pattern literal = Pattern.compile("Lang\\.[tf]\\(\\s*\"([a-z0-9_]+)\"\\s*[,)]");
    Set<String> referenced = new HashSet<>();
    for (String src : sources) {
      Matcher m = literal.matcher(read(src));
      while (m.find()) referenced.add(m.group(1));
    }
    int dangling = 0;
    for (String key : referenced) {
      if (!Lang.keys().contains(key)) {
        dangling++;
        System.out.println("  dangling key: " + key);
      }
    }
    eq(0, dangling, "all literal Lang keys exist (" + referenced.size() + " referenced)");

    String[] dynamic = {
      "tab_pad", "tab_media", "tab_settings", "a11y_tab_selected", "a11y_tab_unselected",
      "a11y_icon_selected", "a11y_icon_unselected", "a11y_lang_selected", "a11y_lang_unselected",
      "a11y_expanded", "a11y_collapsed", "a11y_refresh",
      "icon_classic", "icon_dark", "icon_light", "icon_cursor", "icon_media",
      "icon_switch_notice", "icon_current_caption", "icon_launcher_delay",
      "theme_dark", "theme_light", "theme_auto", "theme_auto_hint",
      "theme_to_light", "theme_to_dark", "lang_auto"
    };
    for (String key : dynamic) {
      check(Lang.keys().contains(key), "dynamic key exists: " + key);
    }
    check(Lang.t("ko", "tab_media").equals("미디어 · 전송"), "Korean tab label");
    check(Lang.t("en", "tab_settings").equals("Connect · Settings"), "English tab label");
    check(Lang.t("ja", "tab_pad").equals("トラックパッド"), "Japanese tab label");
    check(Lang.t("zh", "tab_pad").equals("触控板"), "Chinese tab label");
    check(Lang.t("ru", "tab_pad").equals("Трекпад"), "Russian tab label");
    check(Lang.t("th", "tab_pad").equals("แทร็กแพด"), "Thai tab label");
    check(!Lang.t("ko", "app_tagline").contains("PadCTS"), "tagline has no PadCTS leftovers");
    check(Lang.t("ko", "icon_summary").contains("5"), "icon summary mentions five icons");
    // App-specific strings follow the language actually requested.
    eq("Connected", Lang.t("en", "conn_status_on"), "conn status en");
    eq("연결됨", Lang.t("ko", "conn_status_on"), "conn status ko");
    check(Lang.f("conn_connected_toast", "MY-PC").contains("MY-PC"), "conn connected format");
    // Placeholders survive formatting.
    check(Lang.t("ko", "conn_test_ok").contains("{1}") && Lang.t("ko", "conn_test_ok").contains("{2}"),
        "conn_test_ok placeholders");
  }

  // ------------------------------------------------------------------ manifest / source invariants

  private static void manifestAndSources() {
    String manifest = read("AndroidManifest.xml");
    String[] perms = {
      "android.permission.INTERNET",
      "android.permission.ACCESS_NETWORK_STATE",
      "android.permission.VIBRATE",
      "android.permission.REQUEST_INSTALL_PACKAGES"
    };
    eq(4, count(manifest, "<uses-permission"), "exactly four permissions");
    for (String p : perms) check(manifest.contains("android:name=\"" + p + "\""), "permission " + p);
    for (String bad : new String[] {"READ_LOGS", "WRITE_SECURE_SETTINGS", "ACCESS_FINE_LOCATION", "READ_EXTERNAL_STORAGE",
        "FOREGROUND_SERVICE", "POST_NOTIFICATIONS", "BIND_ACCESSIBILITY_SERVICE", "SYSTEM_ALERT_WINDOW"}) {
      check(!manifest.contains(bad), "no forbidden permission " + bad);
    }
    check(manifest.contains("package=\"dev.warage.padremote\""), "package name");
    check(manifest.contains("android:versionCode=\"4\""), "versionCode 4");
    check(manifest.contains("android:versionName=\"0.0.4\""), "versionName 0.0.4");
    check(manifest.contains("android:minSdkVersion=\"28\""), "minSdk 28");
    check(manifest.contains("android:targetSdkVersion=\"35\""), "targetSdk 35");
    check(manifest.contains("android:usesCleartextTraffic=\"true\""), "cleartext allowed for LAN HTTP");
    check(manifest.contains("android:authorities=\"dev.warage.padremote.updates\""), "update provider authority");
    check(manifest.contains("android:name=\".UpdateProvider\""), "UpdateProvider declared");
    check(manifest.contains("android:allowBackup=\"false\""), "allowBackup false");
    check(!manifest.contains("android:name=\".WatcherService\""), "no watcher service carried over");

    String main = read("src/dev/warage/padremote/MainActivity.java");
    check(main.contains("TAB_PAD = \"pad\"") && main.contains("TAB_MEDIA = \"media\"") && main.contains("TAB_SETTINGS = \"settings\""),
        "three tabs");
    eq(3, main.split("TABS = \\{", 2)[1].split("\\}", 2)[0].split(",").length, "TABS has three entries");
    check(main.contains("TrackpadView"), "MainActivity uses TrackpadView");
    check(main.contains("RemoteProtocol.power(action, true)") || main.contains("RemoteProtocol.power(action, true)"),
        "confirmed power sends confirm=true");
    check(main.contains("confirmPower(\"restart\"") && main.contains("confirmPower(\"shutdown\""),
        "restart/shutdown go through the confirmation dialog");
    check(main.contains("Lang.t(\"pad_btn_left\")") && main.contains("Lang.t(\"pad_btn_scroll\")") && main.contains("Lang.t(\"pad_btn_right\")"),
        "좌클릭/스크롤/우클릭 bar present");
    for (String m : new String[] {"buildMediaCard", "buildVolumeCard", "buildClipboardCard", "buildKeyboardCard",
        "buildPowerCard", "buildConnCard", "buildPadSettingsCard", "buildThemeCard", "buildGlassCard",
        "buildLanguageCard", "buildIconCard", "buildUpdateCard"}) {
      check(main.contains("void " + m + "("), "section builder " + m);
    }
    for (String s : new String[] {"padset_cursor_label", "padset_scroll_label", "padset_tap_title", "padset_natural_title",
        "padset_haptics_title", "clip_send_btn", "clip_open_btn", "clip_get_btn", "conn_copy_cmd", "conn_test",
        "power_restart", "power_shutdown"}) {
      check(main.contains("\"" + s + "\""), "MainActivity references " + s);
    }

    String view = read("src/dev/warage/padremote/TrackpadView.java");
    check(view.contains("requestDisallowInterceptTouchEvent"), "trackpad stops page scroll from stealing drags");
    check(view.contains("isTwoFingerTap") && view.contains("isDoubleTap"), "trackpad uses gesture rules");
    check(view.contains("ACTION_POINTER_DOWN") && view.contains("ACTION_POINTER_UP"), "multi-touch pointer handling");

    String prefs = read("src/dev/warage/padremote/RemotePrefs.java");
    for (String k : new String[] {"cursor_sens", "scroll_sens", "tap_click", "natural_scroll", "haptics", "history"}) {
      check(prefs.contains("\"" + k + "\""), "prefs key " + k);
    }

    // No leftover PadCTS-specific classes / strings in the shipped sources.
    String[] stale = {"Breeno", "WatcherService", "RootRunner", "TriggerActivity", "CtsTileService", "padcts"};
    for (String s : stale) {
      check(!main.contains(s), "MainActivity has no stale " + s);
      check(!view.contains(s), "TrackpadView has no stale " + s);
    }
  }

  // ------------------------------------------------------------------ updater

  private static void appUpdater() throws Exception {
    eq("WaraGe/PadRemote", AppUpdater.REPO, "updater repo");
    eq("https://api.github.com/repos/WaraGe/PadRemote/releases/latest", AppUpdater.API_LATEST, "api latest url");
    eq("https://github.com/WaraGe/PadRemote/releases/latest", AppUpdater.RELEASES_LATEST, "web latest url");
    eq("PadRemote/0.0.4", AppUpdater.USER_AGENT, "user agent");
    eq("PadRemote-0.0.1.apk", AppUpdater.apkFileName("0.0.1"), "apk file name");
    eq("PadRemote-0.0.1.apk", AppUpdater.apkFileName("v0.0.1"), "apk file name strips v");
    eq("dev.warage.padremote.updates", AppUpdater.PROVIDER_AUTHORITY, "provider authority");

    check(AppUpdater.isNewer("0.0.1", "0.0.2"), "0.0.2 newer than 0.0.1");
    check(!AppUpdater.isNewer("0.0.1", "0.0.1"), "same version not newer");
    check(AppUpdater.isNewer("0.0.9", "0.0.10"), "numeric not lexical compare");
    check(AppUpdater.isNewer("0.0.1", "0.1.0"), "0.1.0 newer");
    check(!AppUpdater.isNewer("1.0.0", "0.9.9"), "older is not newer");

    check(AppUpdater.isSafeApkName("PadRemote-0.0.2.apk"), "safe apk name");
    check(!AppUpdater.isSafeApkName("../PadRemote-0.0.2.apk"), "path traversal apk name rejected");
    check(!AppUpdater.isSafeApkName("Other-0.0.2.apk"), "foreign apk name rejected");

    byte[] data = "padremote-test-apk-bytes".getBytes(StandardCharsets.UTF_8);
    String sha = AppUpdater.sha256Hex(data);
    eq(64, sha.length(), "sha256 hex length");
    eq(sha, AppUpdater.sha256Hex(data), "sha256 deterministic");
    check(AppUpdater.verifySha256(data, sha), "sha256 verifies");
    check(AppUpdater.verifySha256(data, sha.toUpperCase()), "sha256 verifies uppercase");
    check(!AppUpdater.verifySha256(data, sha.replace('0', '1')), "wrong sha rejected");
    check(AppUpdater.isSha256Hex(sha) && !AppUpdater.isSha256Hex("abc"), "isSha256Hex");

    String releaseJson =
        "{"
            + "\"tag_name\":\"v0.0.2\",\"name\":\"PadRemote v0.0.2\",\"body\":\"notes\",\"html_url\":\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.2\",\"prerelease\":false,"
            + "\"assets\":["
            + "{\"name\":\"PadRemote-0.0.2.apk\",\"browser_download_url\":\"https://github.com/WaraGe/PadRemote/releases/download/v0.0.2/PadRemote-0.0.2.apk\",\"size\":100,\"digest\":\"sha256:" + sha + "\"},"
            + "{\"name\":\"PadRemote-0.0.2.apk.sha256\",\"browser_download_url\":\"https://github.com/WaraGe/PadRemote/releases/download/v0.0.2/PadRemote-0.0.2.apk.sha256\",\"size\":80}"
            + "]}";
    AppUpdater.ReleaseInfo rel = AppUpdater.parseReleaseJson(releaseJson);
    check(rel != null, "release json parsed");
    eq("0.0.2", rel.version, "release version");
    eq("v0.0.2", rel.tag, "release tag");
    AppUpdater.Asset apk = AppUpdater.pickApkAsset(rel, "0.0.2");
    check(apk != null && apk.name.equals("PadRemote-0.0.2.apk"), "apk asset picked");
    AppUpdater.Asset shaAsset = AppUpdater.pickShaAsset(rel, apk);
    check(shaAsset != null && shaAsset.name.equals("PadRemote-0.0.2.apk.sha256"), "sha asset picked");
    eq(sha, AppUpdater.expectedSha(apk, null), "api digest used");
    eq(sha, AppUpdater.expectedSha(apk, sha + "  PadRemote-0.0.2.apk\n"), "sha file agrees");
    check(AppUpdater.reconcileSha(sha, rep("f", 64)) == null, "mismatched sha file not accepted");
    eq(sha, AppUpdater.reconcileSha(sha, sha + "  PadRemote-0.0.2.apk\n"), "matching sources reconcile");
    eq(sha, AppUpdater.reconcileSha(null, sha), "sha file alone works");
    eq("v0.0.2", AppUpdater.tagFromReleaseLocation("https://github.com/WaraGe/PadRemote/releases/tag/v0.0.2"), "tag from location");
    check(AppUpdater.tagFromReleaseLocation("https://github.com/WaraGe/PadRemote/releases") == null, "not a tag location");
    AppUpdater.ReleaseInfo fb = AppUpdater.fallbackRelease("v0.0.2");
    check(fb != null && fb.version.equals("0.0.2"), "fallback release built from tag");
    check(fb.assets.size() == 2 && fb.assets.get(0).url.endsWith("/v0.0.2/PadRemote-0.0.2.apk"), "fallback apk url");
    check(fb.assets.get(1).url.endsWith("/PadRemote-0.0.2.apk.sha256"), "fallback sha url");
    check(AppUpdater.summarizeBody("a\n\n\n\nb", 700).length() <= 700, "summarizeBody cap");

    // 403 from the REST API → 302 Location fallback via the plain github.com URL (local server).
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/api", new HttpHandler() {
      @Override public void handle(HttpExchange ex) throws IOException {
        respond(ex, 403, "{\"message\":\"API rate limit exceeded\"}");
      }
    });
    server.createContext("/web", new HttpHandler() {
      @Override public void handle(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Location", "https://github.com/WaraGe/PadRemote/releases/tag/v0.0.2");
        ex.sendResponseHeaders(302, -1);
        ex.close();
      }
    });
    server.start();
    int port = server.getAddress().getPort();
    try {
      String base = "http://127.0.0.1:" + port;
      AppUpdater.CheckResult res = AppUpdater.fetchLatestFromUrls(base + "/api/latest", base + "/web/latest");
      check(res.ok, "403 API falls back to 302 location");
      eq("0.0.2", res.release.version, "fallback version from Location");
      eq("v0.0.2", res.release.tag, "fallback tag");
      AppUpdater.Asset a = AppUpdater.pickApkAsset(res.release, res.release.version);
      check(a != null && a.url.equals("https://github.com/WaraGe/PadRemote/releases/download/v0.0.2/PadRemote-0.0.2.apk"),
          "fallback apk download URL");

      // Both fail → an error result, never an exception.
      AppUpdater.CheckResult err = AppUpdater.fetchLatestFromUrls(base + "/api/latest", base + "/nope");
      check(!err.ok && err.error != null && !err.error.isEmpty(), "API 403 + bad fallback -> error result");
    } finally {
      server.stop(0);
    }

    // storeVerifiedApk writes atomically and keeps the old APK when a write fails.
    File dir = Files.createTempDirectory("padremote-update-test").toFile();
    try {
      File stored = AppUpdater.storeVerifiedApk(dir, "PadRemote-0.0.2.apk", data);
      check(stored != null && stored.isFile() && stored.length() == data.length, "storeVerifiedApk writes");
      boolean rejected = false;
      try {
        AppUpdater.storeVerifiedApk(dir, "../evil.apk", data);
      } catch (IOException expected) {
        rejected = true;
      }
      check(rejected, "storeVerifiedApk rejects unsafe name");
      check(stored.isFile(), "old apk preserved after rejected write");
      File again = AppUpdater.storeVerifiedApk(dir, "PadRemote-0.0.3.apk", data);
      check(again != null && again.isFile(), "new version stored");
      check(!stored.exists(), "older PadRemote-*.apk swept after a new verified one lands");
    } finally {
      for (File f : dir.listFiles()) f.delete();
      dir.delete();
    }

    check(AppUpdater.pendingState("PadRemote-0.0.2.apk", true, true, "0.0.1") == AppUpdater.PENDING_USE,
        "pending state use");
    check(AppUpdater.pendingState("PadRemote-0.0.1.apk", true, true, "0.0.1") == AppUpdater.PENDING_CLEAR,
        "pending state clear when not newer");
    check(AppUpdater.pendingState("", true, true, "0.0.1") == AppUpdater.PENDING_NONE, "pending state none");
    check(AppUpdater.pendingState("../x.apk", true, true, "0.0.1") == AppUpdater.PENDING_CLEAR, "pending unsafe name clear");

    String[] same = {sha};
    check(AppUpdater.sameSignerSets(same, new String[] {sha.toUpperCase()}), "same signer sets");
    check(!AppUpdater.sameSignerSets(same, new String[] {rep("aa", 32)}), "different signer sets");
    check(AppUpdater.signerSetCoveredBy(same, new String[] {sha, rep("bb", 32)}), "rotated signer covers installed");
  }

  private static void singleFlightAndUpdatePopup() {
    SingleFlight<String> flight = new SingleFlight<>();
    check(flight.begin("first"), "flight begin");
    check(!flight.begin("second"), "flight single");
    check(flight.adopt("adopted"), "flight adopt while running");
    check(flight.complete(), "flight complete");
    check(flight.isDelivering() && flight.isBusy(), "flight delivering");
    check(flight.adopt("late"), "adopt in delivering window");
    eq("late", flight.take(), "take returns latest callback");
    check(!flight.isBusy(), "idle after take");
    check(flight.take() == null, "second take null");
    check(flight.begin("again"), "can begin again");

    // Launch popup policy: ON + no recent check -> check; OFF -> never; cooldown holds; snooze holds.
    long now = 10_000_000_000L;
    check(UpdatePopup.shouldCheckOnLaunch(true, 0L, true, now), "launch check when never checked");
    check(!UpdatePopup.shouldCheckOnLaunch(false, 0L, true, now), "launch check off");
    check(!UpdatePopup.shouldCheckOnLaunch(true, now - 1000L, true, now), "launch cooldown holds");
    check(UpdatePopup.shouldCheckOnLaunch(true, now - AppUpdater.FAILED_RETRY_MS - 1, false, now), "failed retry window");
    check(UpdatePopup.shouldShowDialog(true, true, false), "show dialog newer not snoozed");
    check(!UpdatePopup.shouldShowDialog(true, false, false), "no dialog when up to date");
    check(!UpdatePopup.shouldShowDialog(false, true, false), "no dialog on failure");
    check(!UpdatePopup.shouldShowDialog(true, true, true), "no dialog when snoozed");
  }

  private static void glassSliderTrack() {
    eq(0f, GlassSliderTrack.thickness(0f, 8f), "zero bounds thickness");
    eq(8f, GlassSliderTrack.thickness(26f, 8f), "8dp design thickness inside 26px bounds");
    eq(6f, GlassSliderTrack.thickness(6f, 8f), "clamped to bounds");
    eq(0f, GlassSliderTrack.top(0f, 6f, 8f), "clamped track has no offset");
    eq(9f, GlassSliderTrack.top(0f, 26f, 8f), "vertically centred top");
    eq(4f, GlassSliderTrack.radius(26f, 8f), "radius is half thickness");
    eq(100f, GlassSliderTrack.fillRight(0f, 1000f, 1000, 26f, 8f), "fill right 10%");
    eq(0f, GlassSliderTrack.fillRight(0f, 1000f, 0, 26f, 8f), "no fill at 0");
    eq(8f, GlassSliderTrack.fillRight(0f, 1000f, 60, 26f, 8f), "minimum stub is one thickness");
    eq(1000f, GlassSliderTrack.fillRight(0f, 1000f, 10000, 26f, 8f), "full fill");
  }

  private static void narrowLayout() {
    eq(5, NarrowLayout.iconColumns(900), "wide icon 5 columns");
    eq(3, NarrowLayout.iconColumns(360), "narrow icon 3 columns");
    eq(3, NarrowLayout.iconColumns(600), "600dp icon 3 columns (needs 620)");
    eq(5, NarrowLayout.iconColumns(620), "620dp icon 5 columns");
    eq(3, NarrowLayout.languageColumns(600), "wide language 3 columns");
    eq(2, NarrowLayout.languageColumns(360), "narrow language 2 columns");
    check(NarrowLayout.stackCheckPill(360), "narrow stacks pill");
    check(!NarrowLayout.stackCheckPill(700), "wide keeps pill inline");
  }

  // ------------------------------------------------------------------ v0.0.2 regression guards

  private static void releaseV002Invariants() {
    // Android: drag-lock cleanup on pause / destroy / restore, sliders, pinch zoom, RTT ping.
    String main = read("src/dev/warage/padremote/MainActivity.java");
    check(main.contains("void onZoom(int steps)") && main.contains("trackpadZoom(steps)"),
        "MainActivity wires TrackpadView.onZoom");
    check(main.contains("padView.cancelGesture()"), "pause cancels in-progress trackpad gesture");
    check(main.contains("private void releaseButtonAsync()"), "dedicated button-up release helper");
    check(count(main, "releaseButtonAsync();") >= 2, "release helper used for pause and destroy");
    check(!main.contains("dragLock = state.getBoolean(\"dragLock\", false)"),
        "restored drag lock never stays enabled");
    check(main.contains("if (state.getBoolean(\"dragLock\", false)) releaseButtonAsync();"),
        "restored drag lock releases the PC button once");
    int pauseAt = main.indexOf("protected void onPause()");
    int destroyAt = main.indexOf("protected void onDestroy()");
    check(pauseAt > 0 && destroyAt > pauseAt, "onPause precedes onDestroy");
    if (pauseAt > 0 && destroyAt > pauseAt) {
      String pauseBlock = main.substring(pauseAt, destroyAt);
      check(pauseBlock.contains("dragLock") && pauseBlock.contains("releaseButtonAsync();")
          && pauseBlock.contains("padView.cancelGesture();") && pauseBlock.contains("removeCallbacks(pingTask)"),
          "onPause releases drag lock, cancels gesture and stops ping");
    }
    check(count(main, "disallowScrollWhileDragging(seekBar, true)") == 3,
        "all three sliders keep the ScrollView from stealing the drag");
    check(count(main, "disallowScrollWhileDragging(seekBar, false)") == 3,
        "all three sliders re-enable page scrolling on release");
    check(main.contains("private void sendPing()") && main.contains("scheduleNextPing()")
        && main.contains("refreshStatusLabels()"), "RTT ping loop + in-place badge refresh");
    for (String s : new String[] {"conn_status_on_ms", "pad_ping_ms", "pad_auto_reconnecting",
        "conn_reconnected_toast", "key_show_desktop", "key_f11", "key_ctrl_w", "key_ctrl_shift_t",
        "key_alt_f4"}) {
      check(main.contains("\"" + s + "\""), "MainActivity uses new key " + s);
    }
    check(main.contains("gridButton(r4, Lang.t(\"key_f11\")") && main.contains("gridButton(r5, Lang.t(\"key_alt_f4\")"),
        "quick shortcut buttons in keyboard card");

    String view = read("src/dev/warage/padremote/TrackpadView.java");
    for (String s : new String[] {"onZoom", "pinchAccumulate", "pinchSteps", "pinchRemainder", "cancelGesture()"}) {
      check(view.contains(s), "TrackpadView v0.0.2: " + s);
    }
    check(view.contains("if (!zoomed && listener != null) listener.onScroll(dx, dy);"),
        "pinch notch suppresses scroll for that move");

    // Localized strings for the new UI exist in all six languages.
    for (String key : new String[] {"conn_status_on_ms", "pad_ping_ms", "pad_auto_reconnecting",
        "conn_reconnected_toast", "key_show_desktop", "key_f11", "key_ctrl_w", "key_ctrl_shift_t",
        "key_alt_f4"}) {
      check(Lang.keys().contains(key), "new lang key exists: " + key);
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "new lang " + key + " [" + lang + "]");
      }
    }
    check(Lang.f("conn_status_on_ms", "12").contains("12"), "conn_status_on_ms formats ms");
    check(Lang.f("pad_ping_ms", "7").contains("7"), "pad_ping_ms formats ms");
    eq("Connected · 12ms", Lang.t("en", "conn_status_on_ms").replace("{1}", "12"), "en connected-with-ms label");
    eq("연결됨 · 12ms", Lang.t("ko", "conn_status_on_ms").replace("{1}", "12"), "ko connected-with-ms label");

    // PWA: pinch zoom, plain-HTTP clipboard fallback, RTT badge / auto-reconnect, iOS safe areas.
    String js = read("pc-server/web/app.js");
    for (String s : new String[] {"/api/mouse/zoom", "sendZoom(steps)", "ZOOM_LOG_STEP", "fingerDistance",
        "copyTextCompat", "copyWithTextarea", "document.execCommand(\"copy\")", "visibilitychange",
        "다시 연결 시도 중", "연결됨 · ", "location.hostname", "padremote"}) {
      check(js.contains(s), "PWA app.js v0.0.2: " + s);
    }
    check(!js.contains("if (navigator.clipboard && window.isSecureContext) navigator.clipboard.writeText(text);"),
        "clipGet no longer drops the copy silently");
    String html = read("pc-server/web/index.html");
    for (String k : new String[] {"show_desktop", "f11", "ctrl_w", "ctrl_shift_t", "alt_f4"}) {
      check(html.contains("data-key=\"" + k + "\""), "PWA keygrid has " + k);
    }
    check(html.contains("확대·축소"), "PWA pad hint mentions pinch zoom");
    String css = read("pc-server/web/style.css");
    for (String s : new String[] {"100dvh", "safe-area-inset-left", "safe-area-inset-right", "-webkit-touch-callout",
        "touch-action: manipulation"}) {
      check(css.contains(s), "PWA style.css v0.0.2: " + s);
    }
    check(read("pc-server/web/sw.js").contains("padremote-v0.0.4"), "service worker cache bumped");

    // PC server v0.0.2 Python invariants (also covered by the Python tests).
    String core = read("pc-server/padremote_core.py");
    check(core.contains("VERSION = \"0.0.4\""), "core VERSION 0.0.4");
    for (String s : new String[] {"/api/mouse/zoom", "\"ctrl_shift_t\"", "\"alt_f4\"", "\"f11\"", "\"zoom\""}) {
      check(core.contains(s), "core v0.0.2: " + s);
    }
    String win = read("pc-server/padremote_win.py");
    for (String s : new String[] {"EXPECTED_INPUT_SIZE = 40", "SetSuspendState(False, False, False)",
        "MAX_INPUTS_PER_SEND", "kernel32.GlobalFree(handle)", "def zoom(self, delta)", "def utf16_units(text)",
        "def read_utf16z(ptr,", "def _bind_win32()"}) {
      check(win.contains(s), "padremote_win.py v0.0.2: " + s);
    }
    check(read("pc-server/padremote_server.py").contains("request_queue_size = 64"), "server listen backlog bumped");
  }
  // ------------------------------------------------------------------ v0.0.3 regression guards

  private static void pcProfilesAndWakeOnLan() {
    // MAC validation: colon or dash, upper/lower accepted; everything else refused.
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("aa:bb:cc:dd:ee:ff"), "mac lower colon → canonical");
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("AA-BB-CC-DD-EE-FF"), "mac dash form");
    eq("02:23:45:67:89:AB", PcProfiles.normalizeMac(" 02-23-45-67-89-ab "), "mac trims + dash lower");
    for (String bad : new String[] {
      "", "  ", null, "AA:BB:CC:DD:EE", "AA:BB:CC:DD:EE:FF:00", "AABBCCDDEEFF", "AA:BB:CC:DD:EE-GG",
      "AA:BB-CC:DD:EE:FF", "GG:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:F", "00:00:00:00:00:00",
      "FF:FF:FF:FF:FF:FF", "AA:BB:CC:DD:EE:FF:EE", "AA.BB.CC.DD.EE.FF"
    }) {
      check(PcProfiles.normalizeMac(bad) == null, "mac rejected: " + bad);
    }

    // Magic packet: 102 bytes = 6 × 0xFF + 16 × MAC.
    byte[] packet = PcProfiles.magicPacket("02-23-45-67-89-ab");
    check(packet != null && packet.length == 102, "magic packet is 102 bytes");
    check(packet != null && PcProfiles.MAGIC_PACKET_BYTES == 102 && PcProfiles.MAGIC_REPEATS == 16,
        "magic packet constants");
    if (packet != null) {
      boolean syncOk = true;
      for (int i = 0; i < 6; i++) if ((packet[i] & 0xFF) != 0xFF) syncOk = false;
      check(syncOk, "magic packet starts with six 0xFF");
      int[] mac = {0x02, 0x23, 0x45, 0x67, 0x89, 0xAB};
      boolean repOk = true;
      for (int r = 0; r < 16; r++) {
        for (int i = 0; i < 6; i++) {
          if ((packet[6 + r * 6 + i] & 0xFF) != mac[i]) repOk = false;
        }
      }
      check(repOk, "magic packet repeats the MAC 16 times");
    }
    check(PcProfiles.magicPacket("nope") == null, "no magic packet for invalid mac");
    check(WakeOnLan.canWake("AA:BB:CC:DD:EE:01") && !WakeOnLan.canWake("AA:BB:CC"), "canWake");
    eq(9, WakeOnLan.WOL_PORT, "WOL UDP port 9");

    // Broadcast targets: limited broadcast + /24 directed broadcast from the host hint.
    List<String> targets = WakeOnLan.broadcastTargets("192.168.0.12");
    eq(Arrays.asList("255.255.255.255", "192.168.0.255"), targets, "wol targets include /24 directed");
    eq(1, WakeOnLan.broadcastTargets("my-pc.local").size(), "non-IPv4 hint → limited broadcast only");
    eq(1, WakeOnLan.broadcastTargets(null).size(), "null hint → limited broadcast only");
    eq(1, WakeOnLan.broadcastTargets("999.1.1.1").size(), "out-of-range hint ignored");

    // Profile list operations + encoding round trip.
    PcProfiles.Profile home =
        new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "0123456789abcdef0123456789abcdef",
            "AA:BB:CC:DD:EE:FF");
    PcProfiles.Profile shop =
        new PcProfiles.Profile("pc2", "매장\tPC\\1", "10.0.0.7", 9000, "tok", "02-23-45-67-89-ab");
    List<PcProfiles.Profile> list = new ArrayList<>();
    list = PcProfiles.upsert(list, home);
    list = PcProfiles.upsert(list, shop);
    eq(2, list.size(), "two profiles stored");
    eq("AA:BB:CC:DD:EE:FF", list.get(0).mac, "profile mac canonical");
    eq("02:23:45:67:89:AB", list.get(1).mac, "dash mac normalized on profile");
    eq("집 PC", list.get(0).displayLabel(), "display label uses label");
    eq("192.168.0.9", new PcProfiles.Profile("x", "", "192.168.0.9", 8765, "", "").displayLabel(),
        "empty label shows host");
    String encoded = PcProfiles.encode(list);
    List<PcProfiles.Profile> back = PcProfiles.decode(encoded);
    eq(2, back.size(), "encode/decode round trip size");
    eq("집 PC", back.get(0).label, "round trip korean label");
    eq("192.168.0.12", back.get(0).host, "round trip host");
    eq(8765, back.get(0).port, "round trip port");
    eq("0123456789abcdef0123456789abcdef", back.get(0).token, "round trip token");
    eq("AA:BB:CC:DD:EE:FF", back.get(0).mac, "round trip mac");
    eq("매장 PC\\1", back.get(1).label, "tab/newline sanitized, backslash escaped");
    eq("tok", back.get(1).token, "no-token profile keeps short token");

    // upsert updates in place, remove deletes, findByEndpoint matches host+port.
    list = PcProfiles.upsert(list, new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "newtok", ""));
    eq(2, list.size(), "upsert replaces in place");
    eq("newtok", list.get(0).token, "upsert updates token");
    eq("pc1", PcProfiles.findByEndpoint(list, "192.168.0.12", 8765).id, "findByEndpoint");
    check(PcProfiles.findByEndpoint(list, "192.168.0.12", 9999) == null, "findByEndpoint port matters");
    eq(1, PcProfiles.remove(list, "pc1").size(), "remove profile");
    eq(2, PcProfiles.remove(list, "missing").size(), "remove missing is a no-op");
    eq("pc1", PcProfiles.newId(new ArrayList<>()), "first id pc1");
    eq("pc3", PcProfiles.newId(list), "newId skips used ids");
    List<PcProfiles.Profile> capped = new ArrayList<>();
    for (int i = 0; i < PcProfiles.MAX_PROFILES + 4; i++) {
      capped = PcProfiles.upsert(capped,
          new PcProfiles.Profile("p" + i, "PC " + i, "192.168.0." + (i + 1), 8765, "t", ""));
    }
    eq(PcProfiles.MAX_PROFILES, capped.size(), "profiles capped at 12");
    eq(PcProfiles.MAX_PROFILES, PcProfiles.decode(PcProfiles.encode(capped)).size(), "decoded list capped");

    // Malformed storage lines are skipped, invalid entries dropped, duplicate ids keep first.
    String messy = "bad line without tabs\n"
        + "pc1\tA\t192.168.0.5\tport\t123\tabc\n"
        + "pc2\tB\t192.168.0.6\t8765\ttok\t\n"
        + "pc2\tC\t192.168.0.7\t8765\ttok\t\n"
        + "pc3\tD\tbad host!\t8765\ttok\t\n"
        + "pc4\tE\t192.168.0.8\t8765\ttok\tAA:BB:CC:DD:EE:FF\n";
    List<PcProfiles.Profile> parsed = PcProfiles.decode(messy);
    eq(2, parsed.size(), "decode keeps only valid lines");
    eq("pc2", parsed.get(0).id, "decode duplicate id keeps first");
    eq("192.168.0.6", parsed.get(0).host, "decode first duplicate wins");
    eq("AA:BB:CC:DD:EE:FF", parsed.get(1).mac, "decode valid mac");
    eq("", parsed.get(1).token == null ? "" : new PcProfiles.Profile("x", "", "1.1.1.1", 8765, "", "").token,
        "empty token allowed");
    check(PcProfiles.decode(null).isEmpty() && PcProfiles.decode("").isEmpty(), "empty decode");

    // v0.0.2 single-PC settings migrate into the first profile once.
    List<PcProfiles.Profile> migrated = PcProfiles.migrate(
        new ArrayList<>(), "192.168.0.12", 8765, "0123456789abcdef0123456789abcdef", "aa-bb-cc-dd-ee-ff");
    eq(1, migrated.size(), "legacy connection migrated");
    eq("pc1", migrated.get(0).id, "migrated id");
    eq("192.168.0.12", migrated.get(0).host, "migrated host");
    eq("", migrated.get(0).label, "migrated label empty (chip shows host)");
    eq("AA:BB:CC:DD:EE:FF", migrated.get(0).mac, "migrated mac normalized");
    eq(1, PcProfiles.migrate(migrated, "10.0.0.1", 8765, "tok", "").size(), "migrate never duplicates");
    eq("192.168.0.12", PcProfiles.migrate(migrated, "10.0.0.1", 8765, "tok", "").get(0).host,
        "migrate keeps existing list");
    check(PcProfiles.migrate(new ArrayList<>(), "", 8765, "tok", "").isEmpty(), "no host → no migration");
    check(PcProfiles.migrate(new ArrayList<>(), "192.168.0.12", 8765, "", "").isEmpty(), "no token → no migration");
    check(PcProfiles.migrate(new ArrayList<>(), "bad host!", 8765, "tok", "").isEmpty(), "bad host → no migration");
  }

  private static void releaseV003Invariants() {
    pcProfilesAndWakeOnLan();

    // ---- protocol: v0.0.3 playback key M (Space / arrows were already whitelisted)
    check(RemoteProtocol.KEY_ACTIONS.contains("m"), "KEY_ACTIONS has m");
    eq("{\"action\":\"m\"}", RemoteProtocol.key("m").body, "key m body");
    eq("{\"action\":\"space\"}", RemoteProtocol.key("space").body, "key space body");
    eq(0x4D, (int) 'M', "M code point sanity");
    eq("{\"action\":\"arrow_left\"}", RemoteProtocol.key("arrow_left").body, "seek back key");

    // ---- URL hardening mirrored in Java (server + PWA do the same)
    String[] unsafe = {
      "http://example.com\\@evil.com/x", "https://example.com\u200b/x", "https://exa\u00admple.com/",
      "http://example.com:99999/x", "https://example.com:abc/", "https://example.com/\u0085x"
    };
    for (String u : unsafe) {
      check(RemoteLink.normalizeOpenUrl(u) == null, "hardened open url rejects: " + u);
    }
    eq("https://example.com/x", RemoteLink.normalizeOpenUrl("https://example.com/x"), "normal url still allowed");
    eq("https://example.com:8080/x", RemoteLink.normalizeOpenUrl("http://example.com:8080/x").replace("http://", "https://"),
        "host:port still allowed");

    // ---- Android sources: profiles, WOL, playback row, config-change safety, header comment
    String main = read("src/dev/warage/padremote/MainActivity.java");
    check(main.contains("PadRemote v0.0.4"), "MainActivity header is v0.0.4");
    check(!main.contains("PadRemote v0.0.1"), "MainActivity header no longer says v0.0.1");
    for (String s : new String[] {
      "private void applyProfile(final PcProfiles.Profile p)", "private void saveCurrentProfile()",
      "private void confirmDeleteProfile(final PcProfiles.Profile p)", "private void wakePc()",
      "private void showProfileNameDialog(", "profile_sec", "profile_save_btn", "profile_delete_btn",
      "mac_label", "wol_btn", "WakeOnLan.sendResult(mac, hint)", "PcProfiles.normalizeMac(macText)",
      "PcProfiles.findByEndpoint(", "RemotePrefs.saveProfiles(this, profiles)", "RemotePrefs.mac(this)",
      "RemotePrefs.profiles(this)", "keyTap(\"space\"", "keyTap(\"m\"", "keyTap(\"arrow_left\"",
      "keyTap(\"arrow_right\"", "pb_sec_label", "clipField = input;", "keyField = input;"
    }) {
      check(main.contains(s), "MainActivity v0.0.3: " + s);
    }
    int configAt = main.indexOf("public void onConfigurationChanged(Configuration newConfig)");
    int configEnd = main.indexOf("private String configSignature", configAt);
    check(configAt > 0 && configEnd > configAt, "onConfigurationChanged block found");
    if (configAt > 0 && configEnd > configAt) {
      String block = main.substring(configAt, configEnd);
      check(block.contains("if (signature.equals(renderedSignature)) return;"),
          "config change skips rebuild when nothing visible changed");
      check(block.contains("padView.cancelGesture()"), "config change cancels an active trackpad gesture");
      check(block.contains("restoreFocus(focusTag)"), "config change restores the focused field");
    }
    check(main.contains("private void restoreFocus(String tag)") && main.contains("private String focusedFieldTag()"),
        "focus save/restore helpers exist");
    String prefs = read("src/dev/warage/padremote/RemotePrefs.java");
    for (String s : new String[] {"KEY_PROFILES", "KEY_MAC", "PcProfiles.migrate(", "PcProfiles.decode(",
        "PcProfiles.encode(", "static List<PcProfiles.Profile> profiles(", "static void saveProfiles(",
        "static String mac(", "static void saveMac("}) {
      check(prefs.contains(s), "RemotePrefs v0.0.3: " + s);
    }

    // ---- new localized strings in all six languages + format placeholders
    String[] keys = {
      "profile_sec", "profile_empty", "profile_caption", "profile_save_btn", "profile_save_title",
      "profile_save_hint", "profile_save_ok", "profile_saved_toast", "profile_updated_toast",
      "profile_switch_toast", "profile_delete_btn", "profile_delete_title", "profile_delete_body",
      "profile_delete_ok", "profile_deleted_toast", "profile_full_toast", "a11y_profile_selected",
      "a11y_profile_unselected", "mac_label", "mac_hint", "wol_btn", "wol_caption", "wol_sent_toast",
      "wol_failed_toast", "mac_invalid_toast", "pb_sec_label", "pb_back", "pb_play", "pb_fwd",
      "pb_mute", "pb_caption"
    };
    for (String key : keys) {
      check(Lang.keys().contains(key), "v0.0.3 lang key exists: " + key);
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.0.3 lang " + key + " [" + lang + "]");
      }
    }
    eq("저장된 PC", Lang.t("ko", "profile_sec"), "ko profile section label");
    eq("Saved PCs", Lang.t("en", "profile_sec"), "en profile section label");
    check(Lang.f("profile_saved_toast", "집 PC").contains("집 PC"), "profile_saved_toast formats name");
    check(Lang.f("profile_delete_body", "집 PC").contains("집 PC"), "profile_delete_body formats name");
    eq("12", Lang.t("ko", "profile_full_toast").replaceAll("[^0-9]", ""), "profile_full_toast mentions 12");

    // ---- web PWA: backoff ping, playback presets, network-first SW, touch-action edges
    String js = read("pc-server/web/app.js");
    for (String s : new String[] {
      "PING_MAX_MS = 60000", "pingDelay = Math.min(PING_MAX_MS, pingDelay * 2);", "scheduleNextPing(",
      "if (document.hidden) {", "releaseDragLock(true);", "pingDelay = PING_MS;", "[data-key]",
      "s.indexOf(\"\\\\\") >= 0", "u.password", "Playback presets"
    }) {
      check(js.contains(s), "PWA app.js v0.0.3: " + s);
    }
    check(!js.contains("setInterval(pingNow"), "PWA no longer polls with a fixed setInterval");
    String html = read("pc-server/web/index.html");
    for (String s : new String[] {"id=\"playbackGrid\"", "data-key=\"space\"", "data-key=\"m\"",
        "data-key=\"arrow_left\"", "data-key=\"arrow_right\"", "M 음소거"}) {
      check(html.contains(s), "PWA index.html v0.0.3: " + s);
    }
    String sw = read("pc-server/web/sw.js");
    check(sw.contains("padremote-v0.0.4") && !sw.contains("padremote-v0.0.3"), "SW cache bumped to v0.0.4");
    check(sw.contains("Network-first"), "SW is network-first so a new server release is picked up");
    check(!sw.contains("caches.match(event.request).then((hit) => hit || fetch(event.request)"),
        "SW no longer serves cache-first");
    String css = read("pc-server/web/style.css");
    check(css.contains("touch-action: pan-y"), "slider touch-action edge case handled");
    check(count(css, "overscroll-behavior: contain") >= 2, "trackpad + modal contain overscroll");

    // ---- PC server sources (also exercised by the Python tests)
    String core = read("pc-server/padremote_core.py");
    for (String s : new String[] {"def is_loopback_address(", "def _has_unsafe_url_char(",
        "except (ValueError, RecursionError)", "\"m\",", "isinstance(confirm, bool)", "math.isnan(f)",
        "unicodedata"}) {
      check(core.contains(s), "padremote_core.py v0.0.3: " + s);
    }
    String server = read("pc-server/padremote_server.py");
    for (String s : new String[] {"def _api_guard(", "forbidden_origin", "forbidden_host",
        "core.is_loopback_address(", "payload_too_large", "bad_request", "Sec-Fetch-Site"}) {
      check(server.contains(s), "padremote_server.py v0.0.3: " + s);
    }
    check(!server.contains("send_header(\"Access-Control-Allow-Origin"),
        "server never sends Access-Control-Allow-Origin");
    String win = read("pc-server/padremote_win.py");
    check(win.contains("\"m\": [\"m\"]") && win.contains("release_modifiers"), "Windows backend maps M and release_modifiers keys");
  }

  // ------------------------------------------------------------------ v0.0.4 regression guards

  private static void releaseV004Invariants() {
    // ---- modifier lock (KeyLock) ----
    eq("ctrl", KeyLock.toggle("", "ctrl"), "keylock toggle on");
    eq("ctrl+shift", KeyLock.toggle("ctrl", "shift"), "keylock toggle adds in canonical order");
    eq("ctrl+shift+alt", KeyLock.toggle("shift+ctrl", "alt"), "keylock toggle appends in canonical order");
    eq("ctrl+shift", KeyLock.normalize("shift+ctrl"), "keylock normalize order");
    eq("ctrl", KeyLock.normalize("ctrl+ctrl+bogus"), "keylock normalize drops dups and unknown");
    eq("ctrl", KeyLock.toggle("ctrl+shift", "shift"), "keylock toggle removes");
    eq("", KeyLock.toggle("ctrl", "ctrl"), "keylock toggle off");
    eq("ctrl", KeyLock.toggle("ctrl", "bogus"), "keylock ignores unknown modifier");
    check(KeyLock.isEmpty("") && KeyLock.isEmpty(null) && KeyLock.isEmpty("bogus"), "keylock empty checks");
    check(!KeyLock.isEmpty("win"), "keylock non-empty");
    eq("Ctrl+Shift", KeyLock.label("shift+ctrl"), "keylock label");
    eq("Ctrl+Shift+Alt+Win", KeyLock.label("win alt shift ctrl".replace(' ', '+')), "keylock label all four");
    eq("combo:ctrl+shift+t", KeyLock.actionFor("shift+ctrl", "t"), "keylock combo action");
    eq("combo:ctrl+shift+t", KeyLock.actionFor("shift+ctrl", "T"), "keylock combo lowercases the key");
    eq("combo:alt+left", KeyLock.actionFor("alt", KeyLock.baseKeyForAction("arrow_left")), "arrow_left maps to left");
    eq("combo:shift+tab", KeyLock.actionFor("shift", KeyLock.baseKeyForAction("tab")), "tab maps to tab");
    eq("combo:ctrl+space", KeyLock.actionFor("ctrl", KeyLock.baseKeyForAction("space")), "space maps to space");
    eq(null, KeyLock.baseKeyForAction("ctrl_c"), "combo action has no single base key");
    eq(null, KeyLock.baseKeyForAction("show_desktop"), "show_desktop has no base key");
    eq(null, KeyLock.actionFor("", "a"), "no modifier → no combo");
    eq(null, KeyLock.actionFor("ctrl", "ctrl"), "modifier is not a base key");
    eq(null, KeyLock.actionFor("ctrl", "hyper"), "unknown base key refused");
    for (String k : new String[] {"a", "z", "0", "9", "tab", "enter", "esc", "backspace", "delete", "space",
        "left", "right", "up", "down", "home", "end", "pageup", "pagedown", "f4", "f5", "f11", "f12"}) {
      check(KeyLock.isBaseKey(k), "keylock base key " + k);
    }
    check(!KeyLock.isBaseKey("shift") && !KeyLock.isBaseKey(null), "modifier / null not a base key");

    // ---- protocol: combo + release_modifiers ----
    check(RemoteProtocol.KEY_ACTIONS.contains("release_modifiers"), "KEY_ACTIONS has release_modifiers");
    eq("{\"action\":\"release_modifiers\"}", RemoteProtocol.releaseModifiers().body, "release_modifiers body");
    eq("{\"action\":\"combo:ctrl+shift+t\"}", RemoteProtocol.keyCombo("shift+ctrl", "t").body, "keyCombo body");
    eq("/api/key", RemoteProtocol.keyCombo("ctrl", "a").path, "keyCombo path");
    check(RemoteProtocol.keyCombo("", "a") == null, "keyCombo needs a modifier");
    check(RemoteProtocol.keyCombo("ctrl", "hyper") == null, "keyCombo rejects unknown key");
    eq("{\"action\":\"release_modifiers\"}", RemoteProtocol.key("release_modifiers").body, "key(release_modifiers)");

    // ---- quick chips ----
    QuickChips.Chip yt = QuickChips.urlChip("유튜브", "youtube.com");
    check(yt != null && yt.url && yt.value.equals("https://youtube.com") && yt.displayLabel().equals("유튜브"),
        "url chip normalizes bare domain");
    check(QuickChips.urlChip("", "https://mail.example.com/inbox").displayLabel().equals("mail.example.com"),
        "url chip default label is the host");
    check(QuickChips.urlChip("x", "file:///C:/Windows/calc.exe") == null, "url chip rejects file://");
    check(QuickChips.urlChip("x", "javascript:alert(1)") == null, "url chip rejects javascript:");
    check(QuickChips.urlChip("x", "cmd://calc") == null, "url chip rejects cmd://");
    check(QuickChips.urlChip("x", "http://user:pw@example.com") == null, "url chip rejects user-info");
    check(QuickChips.urlChip("x", "https://example.com\\@evil") == null, "url chip rejects backslash");
    check(QuickChips.keyChip("저장", "ctrl_s") != null && !QuickChips.keyChip("저장", "ctrl_s").url, "key chip valid");
    check(QuickChips.keyChip("x", "ctrl_shift_t") != null, "key chip existing combo");
    check(QuickChips.keyChip("x", "release_modifiers") != null, "key chip release_modifiers");
    check(QuickChips.keyChip("x", "format_disk") == null, "key chip rejects unknown action");
    check(QuickChips.keyChip("x", "combo:ctrl+a") == null, "key chip rejects raw combo string");
    check(QuickChips.keyChip("x", null) == null && QuickChips.keyChip(null, "ctrl_c") != null, "key chip null handling");
    List<QuickChips.Chip> chips = new ArrayList<>();
    chips = QuickChips.add(chips, yt);
    chips = QuickChips.add(chips, QuickChips.keyChip("복사", "ctrl_c"));
    chips = QuickChips.add(chips, QuickChips.keyChip("붙", "ctrl_v"));
    eq(3, chips.size(), "chips added");
    eq(1, QuickChips.urls(chips).size(), "url filter");
    eq(2, QuickChips.keys(chips).size(), "key filter");
    check(QuickChips.contains(chips, QuickChips.urlChip("다른이름", "https://youtube.com")), "chip dupe by value");
    chips = QuickChips.add(chips, QuickChips.urlChip("다른이름", "https://youtube.com"));
    eq(3, chips.size(), "adding same value replaces instead of duplicating");
    String enc = QuickChips.encode(chips);
    List<QuickChips.Chip> back = QuickChips.decode(enc);
    eq(3, back.size(), "chips decode roundtrip size");
    eq("ctrl_c", back.get(0).value, "chips decode first key value");
    check(back.get(2).url && back.get(2).value.equals("https://youtube.com") && back.get(2).label.equals("다른이름"),
        "chips decode url value (replaced chip moved last)");
    check(QuickChips.decode("u\tbad\tfile:///etc/passwd").isEmpty(), "decode re-validates url chips");
    check(QuickChips.decode("k\tbad\tformat_disk").isEmpty(), "decode re-validates key chips");
    check(QuickChips.decode("junk").isEmpty() && QuickChips.decode(null).isEmpty() && QuickChips.decode("").isEmpty(),
        "decode ignores junk");
    chips = QuickChips.remove(chips, QuickChips.urlChip("x", "https://youtube.com"));
    eq(2, chips.size(), "chip removed by value");
    List<QuickChips.Chip> capped = new ArrayList<>();
    for (int i = 0; i < QuickChips.MAX + 4; i++) {
      capped = QuickChips.add(capped, QuickChips.urlChip("c" + i, "https://example.com/" + i));
    }
    eq(QuickChips.MAX, capped.size(), "chips capped at MAX");
    eq(QuickChips.MAX, QuickChips.decode(QuickChips.encode(capped)).size(), "encoded chips capped");
    eq(QuickChips.MAX_LABEL, QuickChips.keyChip(rep("가", 60), "ctrl_c").label.length(), "chip label truncated");

    // ---- per-PC last status ----
    long now = 1_000_000_000L;
    List<ProfileStatus.Entry> st = new ArrayList<>();
    st = ProfileStatus.record(st, "192.168.0.12", 8765, true, null, now - 180_000L);
    st = ProfileStatus.record(st, "192.168.0.30", 8765, false, "timeout", now - 60_000L);
    ProfileStatus.Entry home = ProfileStatus.find(st, "192.168.0.12", 8765);
    check(home != null && home.isOk() && home.everConnected() && home.lastOkMs == now - 180_000L, "status ok record");
    eq(2, st.size(), "status has two records");
    ProfileStatus.Entry office = ProfileStatus.find(st, "192.168.0.30", 8765);
    check(office != null && !office.isOk() && !office.everConnected() && office.tag.equals("timeout"), "status fail record");
    eq(0, ProfileStatus.ageCount(now, now - 30_000L), "ageCount just is 0");
    eq(Lang.TIME_JUST, ProfileStatus.ageKey(now, now - 30_000L), "age just");
    eq(Lang.TIME_MIN, ProfileStatus.ageKey(now, now - 180_000L), "age min");
    eq(3, ProfileStatus.ageCount(now, now - 180_000L), "age min count");
    eq(Lang.TIME_HOUR, ProfileStatus.ageKey(now, now - 7_200_000L), "age hour");
    eq(2, ProfileStatus.ageCount(now, now - 7_200_000L), "age hour count");
    eq(Lang.TIME_DAY, ProfileStatus.ageKey(now, now - 3L * 86_400_000L), "age day");
    eq(3, ProfileStatus.ageCount(now, now - 3L * 86_400_000L), "age day count");
    Lang.setLanguage("ko");
    eq("방금 전", ProfileStatus.ageText(now, now - 30_000L), "ageText ko just");
    eq("3분 전", ProfileStatus.ageText(now, now - 180_000L), "ageText ko minutes");
    eq("2시간 전", ProfileStatus.ageText(now, now - 7_200_000L), "ageText ko hours");
    eq("3일 전", ProfileStatus.ageText(now, now - 3L * 86_400_000L), "ageText ko days");
    Lang.setLanguage("en");
    eq("just now", ProfileStatus.ageText(now, now - 30_000L), "ageText en just");
    String sealed = ProfileStatus.encode(st);
    List<ProfileStatus.Entry> stBack = ProfileStatus.decode(sealed);
    eq(2, stBack.size(), "status decode roundtrip");
    check(stBack.get(0).tag.equals("timeout") && !stBack.get(0).isOk() && stBack.get(1).isOk(), "status decode fields");
    eq("too_many", ProfileStatus.cleanTag(" Too_Many \n"), "status tag cleaned");
    st = ProfileStatus.record(st, "192.168.0.12", 8765, false, "refused", now);
    ProfileStatus.Entry home2 = ProfileStatus.find(st, "192.168.0.12", 8765);
    check(home2.lastOkMs == now - 180_000L && !home2.isOk() && home2.tag.equals("refused"),
        "failure keeps the last success time");
    eq(2, st.size(), "record replaces same endpoint");
    List<ProfileStatus.Entry> unchanged = ProfileStatus.record(st, "bad host!", 0, true, null, now);
    eq(2, unchanged.size(), "invalid endpoint ignored");
    check(ProfileStatus.find(null, "1.2.3.4", 1) == null, "find null list");
    List<ProfileStatus.Entry> many = new ArrayList<>();
    for (int i = 0; i < ProfileStatus.MAX + 5; i++) {
      many = ProfileStatus.record(many, "10.0.0." + (i % 250 + 1), 8000 + i, true, null, now + i);
    }
    eq(ProfileStatus.MAX, many.size(), "status records capped");

    // ---- IPv6 address handling (Android side) ----
    eq("[::1]", RemoteLink.bracketedHost("::1"), "bracketedHost raw ipv6");
    eq("[::1]", RemoteLink.bracketedHost("[::1]"), "bracketedHost keeps brackets");
    eq("192.168.0.5", RemoteLink.bracketedHost("192.168.0.5"), "bracketedHost ipv4 untouched");
    eq("http://[::1]:9000", new RemoteLink.Target("::1", 9000, "tok").baseUrl(), "ipv6 baseUrl bracketed");
    eq("http://[::1]:9000/?token=tok", new RemoteLink.Target("::1", 9000, "tok").pairingUrl(), "ipv6 pairingUrl");
    eq("http://192.168.0.12:8765", new RemoteLink.Target("192.168.0.12", 8765, "tok").baseUrl(), "ipv4 baseUrl");
    eq(9000, RemoteLink.portInHostInput("[::1]:9000"), "portInHostInput bracketed ipv6");
    eq(9000, RemoteLink.portInHostInput("http://[fe80::1]:9000/?token=x"), "portInHostInput ipv6 url");
    eq(-1, RemoteLink.portInHostInput("[::1]"), "portInHostInput ipv6 without port");
    eq(-1, RemoteLink.portInHostInput("[::1]:99999"), "portInHostInput ipv6 out of range");
    eq(8765, RemoteLink.portInHostInput("192.168.0.12:8765"), "portInHostInput ipv4 still works");
    eq("[::1]", RemoteLink.cleanHost("http://[::1]:9000/"), "cleanHost strips ipv6 port");
    eq("[fd00::5]", RemoteLink.cleanHost(" [fd00::5] "), "cleanHost keeps ipv6 host");
    RemoteLink.Target parsedV6 = RemoteLink.parsePairingLink("http://[::1]:9000/?token=abc");
    check(parsedV6.host.equals("[::1]") && parsedV6.port == 9000 && parsedV6.token.equals("abc"),
        "parsePairingLink ipv6 url");
    check(RemoteLink.isValidHost("[::1]") && RemoteLink.isValidHost("::1"), "isValidHost ipv6");

    // ---- WOL edge cases ----
    check(PcProfiles.normalizeMac("01:23:45:67:89:AB") == null, "multicast mac rejected");
    check(PcProfiles.normalizeMac("33:33:00:00:00:01") == null, "ipv6 multicast mac rejected");
    check(PcProfiles.normalizeMac("02:23:45:67:89:AB") != null, "locally-administered unicast mac accepted");
    check(PcProfiles.magicPacket("01:00:5E:00:00:01") == null, "no magic packet for multicast");
    eq(1, WakeOnLan.broadcastTargets("0.0.0.0").size(), "0.x hint → limited broadcast only");
    eq(1, WakeOnLan.broadcastTargets("127.0.0.1").size(), "loopback hint → limited broadcast only");
    eq(Arrays.asList("255.255.255.255", "10.20.30.255"), WakeOnLan.broadcastTargets("10.20.30.5"), "directed broadcast kept");
    eq("wol_guide_sent", WakeOnLan.guidanceKey(WakeOnLan.SEND_OK, true), "wol guidance sent");
    eq("wol_guide_sent", WakeOnLan.guidanceKey(WakeOnLan.SEND_OK, false), "wol guidance sent even off wifi");
    eq("wol_guide_not_wifi", WakeOnLan.guidanceKey(WakeOnLan.SEND_SOCKET_FAILED, false), "wol guidance off wifi");
    eq("wol_guide_socket", WakeOnLan.guidanceKey(WakeOnLan.SEND_SOCKET_FAILED, true), "wol guidance socket");
    eq("mac_invalid_toast", WakeOnLan.guidanceKey(WakeOnLan.SEND_BAD_MAC, true), "wol guidance bad mac");
    check(WakeOnLan.SEND_REPEATS >= 3, "WOL repeats each target");
    eq(WakeOnLan.SEND_BAD_MAC, WakeOnLan.sendResult("nope", "192.168.0.12"), "sendResult bad mac");

    // ---- updater: corrupt / foreign APK ----
    byte[] zip = new byte[30];
    zip[0] = 'P'; zip[1] = 'K'; zip[2] = 3; zip[3] = 4;
    zip[8] = 'P'; zip[9] = 'K'; zip[10] = 5; zip[11] = 6;
    byte[] cutZip = new byte[40];
    cutZip[0] = 'P'; cutZip[1] = 'K'; cutZip[2] = 3; cutZip[3] = 4;
    AppUpdater.Asset sized = new AppUpdater.Asset("PadRemote-0.0.4.apk", "https://github.com/x/y", 30L, null);
    AppUpdater.Asset unsized = new AppUpdater.Asset("PadRemote-0.0.4.apk", "https://github.com/x/y", 0L, null);
    check(AppUpdater.apkProblem(sized, zip) == null, "apkProblem accepts a complete zip");
    check(AppUpdater.apkProblem(unsized, zip) == null, "apkProblem without reported size");
    eq("empty", AppUpdater.apkProblem(sized, new byte[0]), "apkProblem empty");
    eq("empty", AppUpdater.apkProblem(sized, null), "apkProblem null");
    eq("size_mismatch", AppUpdater.apkProblem(sized, new byte[31]), "apkProblem size mismatch");
    eq("not_apk", AppUpdater.apkProblem(unsized, "<html>rate limited</html>".getBytes(StandardCharsets.UTF_8)),
        "apkProblem html page");
    eq("truncated", AppUpdater.apkProblem(unsized, cutZip), "apkProblem truncated zip");
    String foreignRelease = "{\"tag_name\":\"v0.0.4\",\"name\":\"PadRemote v0.0.4\",\"assets\":[" +
        "{\"name\":\"PadRemote-0.0.3.apk\",\"browser_download_url\":\"https://github.com/WaraGe/PadRemote/releases/download/v0.0.4/PadRemote-0.0.3.apk\",\"size\":10}]}";
    AppUpdater.ReleaseInfo foreign = AppUpdater.parseReleaseJson(foreignRelease);
    check(foreign != null && AppUpdater.pickApkAsset(foreign, "0.0.4") == null,
        "pickApkAsset ignores a foreign-version APK");
    AppUpdater.ReleaseInfo fbRel = AppUpdater.fallbackRelease("v0.0.4");
    AppUpdater.Asset fbAsset = AppUpdater.pickApkAsset(fbRel, fbRel.version);
    check(fbAsset != null && fbAsset.name.equals("PadRemote-0.0.4.apk"), "fallback release still picks its own apk");

    // ---- PWA v0.0.4 assets ----
    String js = read("pc-server/web/app.js");
    for (String s : new String[] {"COMBO_MODIFIERS", "combo:", "release_modifiers", "sendComboKey", "data-combo-key",
        "urlChips", "keyChips", "connLast", "releaseDragLock", "too_many_attempts", "keepalive = true", "pagehide",
        "renderMods", "sendKeyAction", "window.prompt"}) {
      check(js.contains(s), "PWA app.js v0.0.4: " + s);
    }
    String html = read("pc-server/web/index.html");
    for (String s : new String[] {"id=\"modRow\"", "data-mod=\"ctrl\"", "data-mod=\"shift\"", "data-mod=\"alt\"", "data-mod=\"win\"",
        "id=\"modHint\"", "id=\"letterGrid\"", "id=\"keyChips\"", "id=\"keyChipSelect\"", "id=\"keyChipAdd\"",
        "id=\"urlChips\"", "id=\"urlChipAdd\"", "id=\"connLast\""}) {
      check(html.contains(s), "PWA index.html v0.0.4: " + s);
    }
    String css4 = read("pc-server/web/style.css");
    for (String s : new String[] {".mod-row", ".chip-row", ".chip-main", "font-size: 16px"}) {
      check(css4.contains(s), "PWA style.css v0.0.4: " + s);
    }
    String sw4 = read("pc-server/web/sw.js");
    check(sw4.contains("padremote-v0.0.4") && !sw4.contains("padremote-v0.0.3"), "SW cache bumped to v0.0.4");

    // ---- PC server v0.0.4 sources ----
    String core4 = read("pc-server/padremote_core.py");
    for (String s : new String[] {"class AuthThrottle", "def parse_combo_action", "def is_valid_combo_action",
        "def is_valid_bind_host", "def format_host_for_url", "def is_ipv6_host", "\"truncated\": truncated",
        "\"release_modifiers\",", "\"combos\""}) {
      check(core4.contains(s), "padremote_core.py v0.0.4: " + s);
    }
    String server4 = read("pc-server/padremote_server.py");
    for (String s : new String[] {"class PadRemoteServerV6", "def server_class_for", "too_many_attempts",
        "Retry-After", "def sanitize_log_path", "CONNECTION_TIMEOUT_S = 30", "def _api_respond",
        "Transfer-Encoding", "def _env_port"}) {
      check(server4.contains(s), "padremote_server.py v0.0.4: " + s);
    }
    String win4 = read("pc-server/padremote_win.py");
    for (String s : new String[] {"def release_modifiers", "def _combo", "def _hold", "def _tap", "MODIFIER_NAMES",
        "parse_combo_action(action)", "MAX_CLIPBOARD_UNITS", "GlobalSize"}) {
      check(win4.contains(s), "padremote_win.py v0.0.4: " + s);
    }

    // ---- Android sources: v0.0.4 wiring ----
    String main = read("src/dev/warage/padremote/MainActivity.java");
    check(main.contains("PadRemote v0.0.4"), "MainActivity header is v0.0.4");
    for (String s : new String[] {"modifierLock", "KeyLock.toggle(", "RemoteProtocol.keyCombo(", "RemoteProtocol.releaseModifiers()",
        "QuickChips.keyChip(", "QuickChips.urlChip(", "ProfileStatus.record(", "WakeOnLan.sendResult(", "onWifi()",
        "recordProfileStatus(", "sweepModifiersAsync()", "keylock_caption", "chips_url_sec", "chips_key_sec",
        "wol_guide_title", "connLastText()", "showNameDialog(", "pinKeyChip(", "confirmDeleteChip(",
        "private void comboKeyTap(String key)", "private void clearModifierLock(boolean sweep)", "letterKeys()"}) {
      check(main.contains(s), "MainActivity v0.0.4: " + s);
    }
    int pauseAt = main.indexOf("protected void onPause()");
    int pauseEnd = main.indexOf("private void sweepModifiersAsync()", pauseAt);
    check(pauseAt > 0 && pauseEnd > pauseAt, "onPause block found");
    if (pauseAt > 0 && pauseEnd > pauseAt) {
      String block = main.substring(pauseAt, pauseEnd);
      check(block.contains("sweepModifiersAsync();") && block.contains("KeyLock.isEmpty(modifierLock)"),
          "onPause disarms the modifier lock and sweeps the PC");
    }
    String prefs4 = read("src/dev/warage/padremote/RemotePrefs.java");
    for (String s : new String[] {"KEY_CHIPS", "KEY_PROFILE_STATUS", "QuickChips.decode(", "QuickChips.encode(",
        "ProfileStatus.decode(", "ProfileStatus.encode("}) {
      check(prefs4.contains(s), "RemotePrefs v0.0.4: " + s);
    }
    String uc4 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(uc4.contains("AppUpdater.apkProblem(apk, bytes)") && uc4.contains("update_apk_corrupt"),
        "UpdateCenter blocks corrupt APKs");
    check(!read("src/dev/warage/padremote/UpdateProvider.java").contains("exported=\"true\""),
        "UpdateProvider stays app-private");
    check(main.contains("CONNECTIVITY_SERVICE") && main.contains("TRANSPORT_WIFI"),
        "WOL guidance checks the Wi-Fi transport with ACCESS_NETWORK_STATE");

    // ---- new localized strings in all six languages ----
    String[] keys4 = {
        "time_just", "time_min", "time_hour", "time_day", "conn_last_ok", "conn_last_never", "conn_last_fail",
        "profile_status_ok", "profile_status_fail", "err_too_many", "keylock_caption", "keylock_none",
        "keylock_active", "keylock_clear", "keylock_released_toast", "keylock_mod_a11y", "keylock_letters",
        "keylock_letters_caption", "key_ctrl_s", "a11y_chip_url", "a11y_chip_key", "chips_key_dup_toast",
        "chips_url_sec", "chips_url_empty", "chips_url_add_btn", "chips_url_label_title", "chips_url_label_hint",
        "chips_url_added_toast", "chips_url_invalid_toast", "chips_url_dup_toast", "chips_full_toast",
        "chips_deleted_toast", "chips_delete_title", "chips_delete_body", "chips_key_sec", "chips_key_empty",
        "chips_key_added_toast", "chips_key_hint", "chips_url_hint", "wol_guide_title", "wol_guide_sent",
        "wol_guide_not_wifi", "wol_guide_socket", "update_apk_corrupt"
    };
    for (String key : keys4) {
      check(Lang.keys().contains(key), "v0.0.4 lang key exists: " + key);
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.0.4 lang " + key + " [" + lang + "]");
      }
    }
    eq("방금 전", Lang.t("ko", "time_just"), "ko time_just");
    eq("3 min ago", Lang.f("time_min", 3), "en time_min formats");
    check(Lang.f("keylock_active", "Ctrl+Shift").contains("Ctrl+Shift"), "keylock_active formats combo");
    check(Lang.f("profile_status_ok", "3분 전").contains("3분 전"), "profile_status_ok formats age");
    eq("8", Lang.t("ko", "chips_full_toast").replaceAll("[^0-9]", ""), "chips_full_toast mentions 8");
  }
}
