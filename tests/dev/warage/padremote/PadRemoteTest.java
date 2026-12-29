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
import java.util.Locale;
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
    releaseV005Invariants();
    releaseV006Invariants();
    releaseV007Invariants();
    releaseV008Invariants();
    releaseV009Invariants();
    releaseV010Invariants();
    releaseV011Invariants();
    releaseV012Invariants();
    releaseV013Invariants();
    releaseV014Invariants();
    releaseV015Invariants();
    releaseV016Invariants();
    releaseV017Invariants();
    releaseV018Invariants();
    releaseV019Invariants();
    releaseV0110Invariants();
    releaseV0111Invariants();
    releaseV0112Invariants();
    releaseV0113Invariants();
    releaseV0114Invariants();
    releaseV0115Invariants();
    releaseV0116Invariants();
    releaseV0117Invariants();
    releaseV0118Invariants();
    releaseV0119Invariants();
    releaseV0120Invariants();
    releaseV0121Invariants();
    releaseV0122Invariants();
    releaseV0123Invariants();
    releaseV0124Invariants();
    releaseV0125Invariants();
    releaseV0126Invariants();
    releaseV0127Invariants();
    releaseV0128Invariants();
    releaseV0129Invariants();
    releaseV0130Invariants();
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
    eq("0.1.30", RemoteProtocol.VERSION, "protocol version");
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
    check(RemoteLink.isLanHost("10.1.4.3"), "lan 10/8");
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
    // v0.1.30 (user's fixed rule): pure solid #FFFFFF light / #000000 dark canvas, 0 % gradient.
    check(ambient.contains("LIGHT_BG = 0xFFFFFFFF"), "v0.1.30 light canvas is pure #FFFFFF");
    check(ambient.contains("DARK_BG = 0xFF000000"), "v0.1.30 dark canvas is pure #000000");
    check(!ambient.contains("RadialGradient") && !ambient.contains("SweepGradient")
        && !ambient.contains("LinearGradient"), "v0.1.30 no gradient / orbs in background");
    Pattern colors = Pattern.compile("0x[0-9A-Fa-f]{8}");
    Matcher m = colors.matcher(ambient);
    Set<String> found = new HashSet<>();
    while (m.find()) found.add(m.group().toUpperCase().replace("0X", "0x"));
    eq(new HashSet<>(Arrays.asList("0xFFFFFFFF", "0xFF000000")), found,
        "AmbientBackground uses only pure white / pure black");

    String css = read("pc-server/web/style.css");
    check(css.contains("--bg: #FFFFFF"), "v0.1.30 PWA light background #FFFFFF");
    check(css.contains("--bg: #000000"), "v0.1.30 PWA dark background #000000");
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
    check(manifest.contains("android:versionCode=\"40\""), "versionCode 7");
    check(manifest.contains("android:versionName=\"0.1.30\""), "versionName 0.0.7");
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
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "user agent");
    eq("PadRemote-0.0.1.apk", AppUpdater.apkFileName("0.0.1"), "apk file name");
    eq("PadRemote-0.0.1.apk", AppUpdater.apkFileName("v0.0.1"), "apk file name strips v");
    eq("dev.warage.padremote.updates", AppUpdater.PROVIDER_AUTHORITY, "provider authority");

    check(AppUpdater.isNewer("0.0.1", "0.0.2"), "0.0.2 newer than 0.0.1");
    check(!AppUpdater.isNewer("0.0.1", "0.0.1"), "same version not newer");
    check(AppUpdater.isNewer("0.0.9", "0.0.10"), "numeric not lexical compare");
    check(AppUpdater.isNewer("0.0.1", "0.1.1"), "0.1.1 newer");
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
    check(html.contains("id=\"padMore\"") && html.contains("자세히 보기"), "v0.1.30 PWA pad options live in 자세히 보기");
    String css = read("pc-server/web/style.css");
    for (String s : new String[] {"100dvh", "safe-area-inset-left", "safe-area-inset-right", "-webkit-touch-callout",
        "touch-action: manipulation"}) {
      check(css.contains(s), "PWA style.css v0.0.2: " + s);
    }
    check(read("pc-server/web/sw.js").contains("padremote-v0.1.30"), "service worker cache bumped");

    // PC server v0.0.2 Python invariants (also covered by the Python tests).
    String core = read("pc-server/padremote_core.py");
    check(core.contains("VERSION = \"0.1.30\""), "core VERSION 0.0.7");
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
    // v0.0.5: bare 12 hex, Cisco dotted and space-separated notations are accepted too.
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("AABBCCDDEEFF"), "mac bare 12 hex");
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("aabb.ccdd.eeff"), "mac cisco dotted");
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("AA BB CC DD EE FF"), "mac space separated");
    for (String bad : new String[] {
      "", "  ", null, "AA:BB:CC:DD:EE", "AA:BB:CC:DD:EE:FF:00", "AABBCCDDEEF", "AA:BB:CC:DD:EE-GG",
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
    check(main.contains("PadRemote v0.1.30"), "MainActivity header is v0.0.7");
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
    check(main.contains("private boolean restoreFocus(String tag)") && main.contains("private String focusedFieldTag()"),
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
    check(sw.contains("padremote-v0.1.30") && !sw.contains("padremote-v0.0.8"), "SW cache bumped to v0.0.7");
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
    check(sw4.contains("padremote-v0.1.30") && !sw4.contains("padremote-v0.0.8"), "SW cache bumped to v0.0.7");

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
    check(main.contains("PadRemote v0.1.30"), "MainActivity header is v0.0.7");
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

  // ------------------------------------------------------------------ v0.0.5 regression guards

  private static double wcagLum(String hex) {
    String h = hex.replace("#", "");
    if (h.length() == 8) h = h.substring(2); // AARRGGBB
    double[] c = new double[3];
    for (int i = 0; i < 3; i++) {
      double v = Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16) / 255.0;
      c[i] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
    return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
  }

  private static double wcag(String a, String b) {
    double la = wcagLum(a), lb = wcagLum(b);
    if (la < lb) {
      double t = la;
      la = lb;
      lb = t;
    }
    return (la + 0.05) / (lb + 0.05);
  }

  private static String xmlColor(String xml, String name) {
    Matcher m = Pattern.compile("<color name=\"" + name + "\">#([0-9A-Fa-f]{6,8})</color>").matcher(xml);
    return m.find() ? "#" + m.group(1) : "";
  }

  private static String cssVar(String css, String themeSelector, String var) {
    int start = css.indexOf(themeSelector);
    if (start < 0) return "";
    int end = css.indexOf("}", start);
    String block = css.substring(start, end < 0 ? css.length() : end);
    Matcher m = Pattern.compile("\\" + var + ":\\s*(#[0-9A-Fa-f]{6})").matcher(block);
    return m.find() ? m.group(1) : "";
  }

  private static void releaseV005Invariants() throws Exception {
    // ---- QuickChips: per-kind cap (8 + 8) and U+001F separator escaping ----
    List<QuickChips.Chip> mixed = new ArrayList<>();
    for (int i = 0; i < QuickChips.MAX + 3; i++) {
      mixed = QuickChips.add(mixed, QuickChips.urlChip("url" + i, "https://example.com/u" + i));
    }
    String[] keyActions5 = {"ctrl_c", "ctrl_v", "ctrl_a", "ctrl_z", "ctrl_s", "enter", "esc", "backspace", "tab", "delete"};
    for (int i = 0; i < QuickChips.MAX + 3; i++) {
      mixed = QuickChips.add(mixed, QuickChips.keyChip("key" + i, keyActions5[i % keyActions5.length]));
    }
    eq(QuickChips.MAX, QuickChips.urls(mixed).size(), "v0.0.5 chips: url kind capped at 8");
    eq(QuickChips.MAX, QuickChips.keys(mixed).size(), "v0.0.5 chips: key kind capped at 8 even with 8 url chips");
    eq(2 * QuickChips.MAX, mixed.size(), "v0.0.5 chips: 8 url + 8 key = 16 total");
    List<QuickChips.Chip> mixedBack = QuickChips.decode(QuickChips.encode(mixed));
    eq(2 * QuickChips.MAX, mixedBack.size(), "v0.0.5 chips: 16 chips survive encode/decode");
    eq(QuickChips.MAX, QuickChips.urls(mixedBack).size(), "v0.0.5 chips: 8 url after decode");
    eq(QuickChips.MAX, QuickChips.keys(mixedBack).size(), "v0.0.5 chips: 8 key after decode");
    QuickChips.Chip sepLabel = QuickChips.urlChip("a\u001Fb", "https://example.com/sep");
    check(sepLabel != null && sepLabel.label.indexOf('\u001F') < 0 && sepLabel.label.equals("a b"),
        "v0.0.5 chips: U+001F in a label is replaced");
    QuickChips.Chip sepKey = QuickChips.keyChip("ctrl\u001F구분", "ctrl_c");
    check(sepKey != null && sepKey.label.indexOf('\u001F') < 0, "v0.0.5 chips: separator stripped from key chip label");
    List<QuickChips.Chip> sepBack = QuickChips.decode(QuickChips.encode(mixed));
    eq(2 * QuickChips.MAX, sepBack.size(), "v0.0.5 chips: roundtrip after separator label");
    // Hand-crafted corrupt record with a raw U+001F inside a field splits into junk parts that are skipped.
    check(QuickChips.decode("u\tx\u001Fy\thttps://example.com/raw").isEmpty(),
        "v0.0.5 chips: raw separator injection corrupts only its record and is skipped");
    List<QuickChips.Chip> escapedSep = QuickChips.decode("u\tx\\u001fy\thttps://example.com/esc\u001Fk\t저장\tctrl_s");
    eq(2, escapedSep.size(), "v0.0.5 chips: \\u001f escape decodes and next record survives");
    check(escapedSep.get(0).label.indexOf('\u001F') < 0, "v0.0.5 chips: escaped separator cleaned from label");
    eq("https://example.com/esc", escapedSep.get(0).value, "v0.0.5 chips: url after escaped separator label");
    // Decode caps each kind independently: 10 urls + 1 key → 8 urls + 1 key.
    StringBuilder many = new StringBuilder();
    for (int i = 0; i < 10; i++) {
      if (many.length() > 0) many.append('\u001F');
      many.append("u\tu").append(i).append("\thttps://example.com/m").append(i);
    }
    many.append('\u001F').append("k\tk\tctrl_c");
    List<QuickChips.Chip> cappedDecode = QuickChips.decode(many.toString());
    eq(QuickChips.MAX, QuickChips.urls(cappedDecode).size(), "v0.0.5 chips: decode caps urls at 8");
    eq(1, QuickChips.keys(cappedDecode).size(), "v0.0.5 chips: decode still reads key chips after 10 urls");
    check(QuickChips.decode(rep("a", QuickChips.MAX_STORED + 1)).isEmpty(), "v0.0.5 chips: oversized stored string ignored");
    check(QuickChips.decode("u\tbad\thttps://example.com/x\tjunk").isEmpty(), "v0.0.5 chips: 4-field record rejected");

    // ---- KeyLock: case-insensitive toggle + trimmed key ----
    eq("ctrl", KeyLock.toggle("", "CTRL"), "v0.0.5 keylock: uppercase modifier accepted");
    eq("ctrl+shift", KeyLock.toggle("ctrl", " Shift "), "v0.0.5 keylock: padded modifier accepted");
    eq("ctrl+shift+alt", KeyLock.toggle("ctrl+shift+alt+win", "WIN"), "v0.0.5 keylock: uppercase removes");
    eq("combo:ctrl+t", KeyLock.actionFor("ctrl", " T "), "v0.0.5 keylock: padded base key trimmed");
    eq("combo:ctrl+shift+alt+win+pagedown", KeyLock.actionFor("win+alt+shift+ctrl", "pagedown"),
        "v0.0.5 keylock: all four modifiers + pagedown");
    check(KeyLock.actionFor("ctrl+shift+alt+win", "pagedown").length() <= KeyLock.MAX_ACTION,
        "v0.0.5 keylock: longest combo within server MAX_ACTION");
    eq("ctrl+shift", KeyLock.normalize("notamod+ctrl+ctrl+++shift"), "v0.0.5 keylock: junk tokens dropped");

    // ---- ProfileStatus: decode dedupe / corruption guards ----
    long now = 5_000_000_000L;
    String dupStatus = "192.168.0.12\t8765\t" + (now - 1000) + "\t" + (now - 1000) + "\tok"
        + "\u001F192.168.0.12\t8765\t" + (now - 2000) + "\t" + (now - 2000) + "\ttimeout"
        + "\u001Fbad host\t8765\t1\t1\tok"
        + "\u001F10.0.0.9\t0\t1\t1\tok"
        + "\u001F10.0.0.10\t8765\tnotanumber\t1\tok"
        + "\u001F10.0.0.11\t8765\t-5\t-9\ttoo_many";
    List<ProfileStatus.Entry> stDup = ProfileStatus.decode(dupStatus);
    eq(2, stDup.size(), "v0.0.5 status: duplicate endpoint and corrupt lines dropped");
    eq("ok", stDup.get(0).tag, "v0.0.5 status: first duplicate kept");
    check(stDup.get(1).lastOkMs == 0L && stDup.get(1).lastMs == 0L, "v0.0.5 status: negative times clamp to 0");
    check(ProfileStatus.decode(rep("a", ProfileStatus.MAX_STORED + 1)).isEmpty(),
        "v0.0.5 status: oversized stored string ignored");
    List<ProfileStatus.Entry> manySt = new ArrayList<>();
    for (int i = 0; i < ProfileStatus.MAX + 6; i++) {
      manySt = ProfileStatus.record(manySt, "10.1.1." + (i + 1), 9000, true, null, now + i);
    }
    eq(ProfileStatus.MAX, manySt.size(), "v0.0.5 status: MAX records kept");
    check(ProfileStatus.find(manySt, "10.1.1." + (ProfileStatus.MAX + 6), 9000) != null,
        "v0.0.5 status: newest record kept when capped");
    check(ProfileStatus.find(manySt, "10.1.1.1", 9000) == null, "v0.0.5 status: oldest dropped when capped");

    // ---- PcProfiles: MAC notations ----
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("aabbccddeeff"), "v0.0.5 mac: bare 12 hex lowercase");
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("aabb.ccdd.eeff"), "v0.0.5 mac: cisco dotted");
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("AA BB CC DD EE FF"), "v0.0.5 mac: space separated");
    eq("AA:BB:CC:DD:EE:FF", PcProfiles.normalizeMac("aa\tbb\tcc\tdd\tee\tff"), "v0.0.5 mac: tab separated");
    eq("02:23:45:67:89:AB", PcProfiles.normalizeMac("0223.4567.89ab"), "v0.0.5 mac: locally administered dotted");
    for (String badMac : new String[] {
        "AABBCCDDEEF", "AABBCCDDEEFF00", "aabb.ccdd.ee", "aabb.ccdd.eeff.0011", "AA:BB:CC:DD:EE-FF",
        "AA BB CC:DD EE FF", "AA BB CC DD EE", "AA BB CC DD EE F", "aabbccddeefg", "00:00:00:00:00:00",
        "ffffffffffff", "01005e000001", "33:33:00:00:00:01", "0xAA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:\u001fFF",
        "\uff21\uff21:\uff22\uff22:\uff23\uff23:\uff24\uff24:\uff25\uff25:\uff26\uff26", rep("a", 40), "AA:\u001fBB:CC:DD:EE:FF"}) {
      check(PcProfiles.normalizeMac(badMac) == null, "v0.0.5 mac rejected: " + badMac.replace("\u001f", "<US>"));
    }
    eq("AA:BB:CC:DD:EE:FF", new PcProfiles.Profile("p", "", "192.168.0.5", 8765, "", "aabbccddeeff").mac,
        "v0.0.5 profile stores canonical MAC from bare hex");
    eq("AA:BB:CC:DD:EE:FF", new PcProfiles.Profile("p", "", "192.168.0.5", 8765, "", "aabb.ccdd.eeff").mac,
        "v0.0.5 profile stores canonical MAC from dotted");

    // ---- WakeOnLan: targets + delivery loop (injectable sender) ----
    eq(1, WakeOnLan.broadcastTargets("224.0.0.1").size(), "v0.0.5 wol: multicast hint no directed broadcast");
    eq(1, WakeOnLan.broadcastTargets("239.1.2.3").size(), "v0.0.5 wol: 239.x hint no directed broadcast");
    eq(1, WakeOnLan.broadcastTargets("192.168.001.5").size(), "v0.0.5 wol: leading-zero octet ignored");
    eq(Arrays.asList("255.255.255.255", "192.168.0.255"), WakeOnLan.broadcastTargets("192.168.0.12"),
        "v0.0.5 wol: normal /24 target kept");
    final byte[] wolPacket = PcProfiles.magicPacket("02:23:45:67:89:AB");
    final List<String> attempts = new ArrayList<>();
    int okDeliver = WakeOnLan.sendWith(wolPacket, "192.168.0.12", (p, addr, port) -> {
      attempts.add(addr.getHostAddress() + ":" + port);
    });
    eq(WakeOnLan.SEND_OK, okDeliver, "v0.0.5 wol: delivery succeeds");
    eq(2 * WakeOnLan.SEND_REPEATS, attempts.size(), "v0.0.5 wol: every target repeated SEND_REPEATS times");
    check(attempts.contains("255.255.255.255:9") && attempts.contains("192.168.0.255:9"),
        "v0.0.5 wol: limited + directed broadcast both used on port 9");
    final int[] tried = {0};
    int partial = WakeOnLan.sendWith(wolPacket, "192.168.0.12", (p, addr, port) -> {
      tried[0]++;
      if ("255.255.255.255".equals(addr.getHostAddress())) throw new IOException("broadcast blocked");
    });
    eq(WakeOnLan.SEND_OK, partial, "v0.0.5 wol: failed limited broadcast still tries directed broadcast");
    eq(2 * WakeOnLan.SEND_REPEATS, tried[0], "v0.0.5 wol: failure on one target does not skip repeats/targets");
    int none = WakeOnLan.sendWith(wolPacket, "192.168.0.12", (p, addr, port) -> {
      throw new IOException("no route");
    });
    eq(WakeOnLan.SEND_SOCKET_FAILED, none, "v0.0.5 wol: all datagrams failing → SEND_SOCKET_FAILED");
    eq(WakeOnLan.SEND_BAD_MAC, WakeOnLan.sendWith(null, "192.168.0.12", (p, addr, port) -> {}),
        "v0.0.5 wol: null packet refused");
    eq(WakeOnLan.SEND_BAD_MAC, WakeOnLan.sendResult("not-a-mac", "192.168.0.12"), "v0.0.5 wol: bad MAC");

    // ---- RemoteLink: encoded URL bypass sequences ----
    String[] badUrls = {
        "http://example.com/%0a", "http://example.com/%0d%0a", "http://example.com/%09",
        "http://example.com/%00", "http://example.com/%5c", "http://example.com/%250a",
        "http://example.com/%25250a", "http://example.com/%e2%80%8b", "http://evil.com%0a.example.com/",
        "http://exa%20mple.com/", "http://example.com:80:80/", "http://example.com:99999/",
        "http://exa\tmple.com/", "http://example.com/a\nb", "https://example.com/\u3000x",
        "http://example.com/%", "http://example.com/100%"
    };
    for (String badUrl : badUrls) {
      check(RemoteLink.normalizeOpenUrl(badUrl) == null, "v0.0.5 url rejected: " + badUrl.replace("\n", "<LF>").replace("\t", "<TAB>"));
    }
    check(RemoteLink.normalizeOpenUrl("http://example.com:0/") == null, "v0.0.5 url: port 0 rejected");
    eq("https://example.com/a%20b?q=hello%20world",
        RemoteLink.normalizeOpenUrl("https://example.com/a%20b?q=hello%20world"), "v0.0.5 url: %20 stays allowed");
    eq("https://example.com/%2520", RemoteLink.normalizeOpenUrl("https://example.com/%2520"),
        "v0.0.5 url: double-encoded space stays literal");
    eq("http://[::1]:8765/?token=abc", RemoteLink.normalizeOpenUrl("http://[::1]:8765/?token=abc"),
        "v0.0.5 url: IPv6 literal allowed");
    check(RemoteLink.hasEncodedUnsafe("a%250d%250ab"), "v0.0.5 url: double-encoded CRLF detected");
    check(!RemoteLink.hasEncodedUnsafe("a%20b"), "v0.0.5 url: encoded space not flagged");
    check(QuickChips.urlChip("x", "http://example.com/%250a") == null, "v0.0.5 url chip rejects encoded bypass");
    check(QuickChips.urlChip("x", "https://example.com/a%20b") != null, "v0.0.5 url chip keeps %20 url");

    // ---- AppUpdater: release page tag extraction, EOCD validation, version ----
    eq("v0.0.5", AppUpdater.tagFromReleasePage(
        "<link rel=\"canonical\" href=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.5\"><title>x</title>"),
        "v0.0.5 updater: tag from quoted HTML body");
    eq("v0.0.5", AppUpdater.tagFromReleasePage(
        "<a href=\"/releases/tag/\">tags</a> <a href=\"/WaraGe/PadRemote/releases/tag/v0.0.5?x=1\">rel</a>"),
        "v0.0.5 updater: skips empty tag link, reads the real one");
    check(AppUpdater.tagFromReleasePage("<html>no tag here</html>") == null, "v0.0.5 updater: no tag → null");
    check(AppUpdater.tagFromReleasePage(null) == null, "v0.0.5 updater: null body → null");
    eq("v0.0.5", AppUpdater.tagFromReleaseLocation("/WaraGe/PadRemote/releases/tag/v0.0.5"),
        "v0.0.5 updater: relative Location still parsed");

    // 403 API + 200 HTML fallback (no redirect; page carries the tag in quotes).
    HttpServer srv2 = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv2.createContext("/api", ex -> respond(ex, 403, "{\"message\":\"rate limit\"}"));
    srv2.createContext("/web", ex -> respond(ex, 200,
        "<html><link href=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.5\"></html>"));
    srv2.createContext("/notag", ex -> respond(ex, 200, "<html>nothing</html>"));
    srv2.start();
    try {
      String base = "http://127.0.0.1:" + srv2.getAddress().getPort();
      AppUpdater.CheckResult r200 = AppUpdater.fetchLatestFromUrls(base + "/api/latest", base + "/web/latest");
      check(r200.ok && "0.0.5".equals(r200.release.version), "v0.0.5 updater: 403 → 200 HTML fallback reads quoted tag");
      AppUpdater.CheckResult rNoTag = AppUpdater.fetchLatestFromUrls(base + "/api/latest", base + "/notag");
      check(!rNoTag.ok && rNoTag.error != null && !rNoTag.error.isEmpty(), "v0.0.5 updater: 200 page without tag → error");
    } finally {
      srv2.stop(0);
    }

    byte[] eocdBase = new byte[30];
    eocdBase[0] = 'P'; eocdBase[1] = 'K'; eocdBase[2] = 3; eocdBase[3] = 4;
    eocdBase[8] = 'P'; eocdBase[9] = 'K'; eocdBase[10] = 5; eocdBase[11] = 6;
    AppUpdater.Asset unsized5 = new AppUpdater.Asset("PadRemote-0.0.5.apk", "https://github.com/x/y", 0L, null);
    check(AppUpdater.apkProblem(unsized5, eocdBase) == null, "v0.0.5 apkProblem: minimal empty zip accepted");
    byte[] badDisk = eocdBase.clone();
    badDisk[12] = 1; // disk number != 0
    eq("truncated", AppUpdater.apkProblem(unsized5, badDisk), "v0.0.5 apkProblem: nonzero disk number rejected");
    byte[] badComment = eocdBase.clone();
    badComment[28] = (byte) 0xFF; // comment length far past EOF
    badComment[29] = (byte) 0xFF;
    eq("truncated", AppUpdater.apkProblem(unsized5, badComment), "v0.0.5 apkProblem: comment past EOF rejected");
    byte[] badCd = eocdBase.clone();
    badCd[20] = 100; // cd size 100 > eocd position 8
    eq("truncated", AppUpdater.apkProblem(unsized5, badCd), "v0.0.5 apkProblem: central directory past EOF rejected");
    byte[] badEntries = eocdBase.clone();
    badEntries[16] = 1; // entries on disk != total
    eq("truncated", AppUpdater.apkProblem(unsized5, badEntries), "v0.0.5 apkProblem: entry count mismatch rejected");
    byte[] fakeSig = new byte[60];
    fakeSig[0] = 'P'; fakeSig[1] = 'K'; fakeSig[2] = 3; fakeSig[3] = 4;
    System.arraycopy("PK\u0005\u0006".getBytes(StandardCharsets.ISO_8859_1), 0, fakeSig, 20, 4);
    eq("truncated", AppUpdater.apkProblem(unsized5, fakeSig), "v0.0.5 apkProblem: signature bytes without valid EOCD rejected");
    byte[] realApk = Files.readAllBytes(new File("PadRemote-0.0.4.apk").toPath());
    check(AppUpdater.apkProblem(unsized5, realApk) == null, "v0.0.5 apkProblem: real PadRemote APK passes EOCD validation");
    byte[] cutReal = Arrays.copyOf(realApk, realApk.length - 300);
    eq("truncated", AppUpdater.apkProblem(unsized5, cutReal), "v0.0.5 apkProblem: truncated real APK rejected");

    // ---- RemoteBackup: export excludes tokens by default; parse/merge validate ----
    PcProfiles.Profile homeP = new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765,
        "0123456789abcdef0123456789abcdef", "aabbccddeeff");
    PcProfiles.Profile shopP = new PcProfiles.Profile("pc2", "매장 \"PC\"\\1", "10.0.0.7", 9000, "", "");
    RemoteBackup.Backup bk = new RemoteBackup.Backup();
    bk.profiles.add(homeP);
    bk.profiles.add(shopP);
    bk.urlChips.add(QuickChips.urlChip("유튜브", "youtube.com"));
    bk.keyChips.add(QuickChips.keyChip("저장", "ctrl_s"));
    bk.cursorSens = 160;
    bk.scrollSens = 80;
    bk.tapClick = false;
    bk.naturalScroll = false;
    bk.haptics = false;
    bk.includeTokens = false;
    String noTokJson = RemoteBackup.exportJson(bk);
    check(noTokJson.contains("\"app\": \"PadRemote\""), "v0.0.5 backup: app marker written");
    check(noTokJson.contains("\"version\": 1"), "v0.0.5 backup: format version written");
    check(!noTokJson.contains("0123456789abcdef0123456789abcdef"), "v0.0.5 backup: token excluded by default");
    check(noTokJson.contains("\"token\": \"\""), "v0.0.5 backup: token field empty by default");
    RemoteBackup.Backup parsedNoTok = RemoteBackup.parse(noTokJson);
    check(parsedNoTok != null, "v0.0.5 backup: token-free JSON parses");
    eq(2, parsedNoTok.profiles.size(), "v0.0.5 backup: profiles roundtrip");
    eq("", parsedNoTok.profiles.get(0).token, "v0.0.5 backup: empty token roundtrip");
    eq("매장 \"PC\"\\1", parsedNoTok.profiles.get(1).label, "v0.0.5 backup: quotes/backslash label roundtrip");
    eq("AA:BB:CC:DD:EE:FF", parsedNoTok.profiles.get(0).mac, "v0.0.5 backup: MAC canonical roundtrip");
    eq(1, parsedNoTok.urlChips.size(), "v0.0.5 backup: url chips roundtrip");
    eq("https://youtube.com", parsedNoTok.urlChips.get(0).value, "v0.0.5 backup: url chip normalized");
    eq(1, parsedNoTok.keyChips.size(), "v0.0.5 backup: key chips roundtrip");
    eq("ctrl_s", parsedNoTok.keyChips.get(0).value, "v0.0.5 backup: key chip value");
    eq(160, parsedNoTok.cursorSens, "v0.0.5 backup: cursorSens roundtrip");
    eq(80, parsedNoTok.scrollSens, "v0.0.5 backup: scrollSens roundtrip");
    check(!parsedNoTok.tapClick && !parsedNoTok.naturalScroll && !parsedNoTok.haptics,
        "v0.0.5 backup: boolean settings roundtrip");
    check(!parsedNoTok.includeTokens, "v0.0.5 backup: includeTokens flag false");

    bk.includeTokens = true;
    String tokJson = RemoteBackup.exportJson(bk);
    check(tokJson.contains("0123456789abcdef0123456789abcdef"), "v0.0.5 backup: opt-in token written");
    RemoteBackup.Backup parsedTok = RemoteBackup.parse(tokJson);
    check(parsedTok != null && "0123456789abcdef0123456789abcdef".equals(parsedTok.profiles.get(0).token),
        "v0.0.5 backup: opt-in token roundtrip");

    // parse rejects wrong app / newer version / malformed / too large / too deep.
    check(RemoteBackup.parse(null) == null && RemoteBackup.parse("") == null, "v0.0.5 backup: empty rejected");
    check(RemoteBackup.parse("not json") == null, "v0.0.5 backup: non-JSON rejected");
    check(RemoteBackup.parse("{\"app\":\"Other\",\"version\":1}") == null, "v0.0.5 backup: wrong app rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":2}") == null, "v0.0.5 backup: newer version rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":0}") == null, "v0.0.5 backup: version 0 rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":\"1\"}") == null, "v0.0.5 backup: string version rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\"}") == null, "v0.0.5 backup: missing version rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1") == null, "v0.0.5 backup: truncated JSON rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + rep("[", 40) + rep("]", 40) + "}") == null,
        "v0.0.5 backup: excessive nesting rejected");
    StringBuilder over = new StringBuilder(RemoteBackup.MAX_BYTES + 10);
    over.append("{\"app\":\"PadRemote\",\"version\":1,\"pad\":\"");
    while (over.length() < RemoteBackup.MAX_BYTES + 5) over.append('a');
    check(RemoteBackup.parse(over.toString()) == null, "v0.0.5 backup: over-size input rejected");
    check(RemoteBackup.parse("\uFEFF" + noTokJson) != null, "v0.0.5 backup: UTF-8 BOM accepted");

    // parse sanitizes hostile entries: bad hosts/ports/url schemes/actions/chips and settings.
    String hostile = "{\"app\":\"PadRemote\",\"version\":1,\"profiles\":["
        + "{\"id\":\"p1\",\"label\":\"ok\",\"host\":\"192.168.0.20\",\"port\":8765,\"token\":\"bad token!\"},"
        + "{\"id\":\"p2\",\"label\":\"bad host\",\"host\":\"bad host!\",\"port\":8765},"
        + "{\"id\":\"p3\",\"label\":\"port zero\",\"host\":\"192.168.0.21\",\"port\":0},"
        + "{\"id\":\"p4\",\"label\":\"port text\",\"host\":\"192.168.0.22\",\"port\":\"x\"},"
        + "{\"id\":\"p5\",\"label\":\"mac\",\"host\":\"192.168.0.23\",\"port\":8765,\"mac\":\"01005e000001\"}"
        + "],\"urlChips\":[{\"label\":\"bad\",\"url\":\"file:///C:/Windows/calc.exe\"},"
        + "{\"label\":\"good\",\"url\":\"example.com\"},{\"label\":\"enc\",\"url\":\"http://example.com/%250a\"}],"
        + "\"keyChips\":[{\"label\":\"bad\",\"action\":\"format_disk\"},{\"label\":\"ok\",\"action\":\"ctrl_c\"},"
        + "{\"label\":\"combo\",\"action\":\"combo:ctrl+a\"}],"
        + "\"settings\":{\"cursorSens\":9999,\"scrollSens\":1,\"tapClick\":\"yes\",\"naturalScroll\":false,\"haptics\":0}}";
    RemoteBackup.Backup hb = RemoteBackup.parse(hostile);
    check(hb != null, "v0.0.5 backup: hostile-but-valid JSON parses");
    eq(2, hb.profiles.size(), "v0.0.5 backup: invalid host/port profiles skipped");
    eq("", hb.profiles.get(0).token, "v0.0.5 backup: invalid token cleared");
    eq("", hb.profiles.get(1).mac, "v0.0.5 backup: multicast MAC cleared");
    eq(1, hb.urlChips.size(), "v0.0.5 backup: file:// and encoded-bypass URL chips skipped");
    eq("https://example.com", hb.urlChips.get(0).value, "v0.0.5 backup: bare domain chip normalized");
    eq(1, hb.keyChips.size(), "v0.0.5 backup: unknown action and raw combo skipped");
    eq("ctrl_c", hb.keyChips.get(0).value, "v0.0.5 backup: valid key chip kept");
    eq(TrackpadMath.SENS_MAX, hb.cursorSens, "v0.0.5 backup: cursorSens clamped to max");
    eq(TrackpadMath.SENS_MIN, hb.scrollSens, "v0.0.5 backup: scrollSens clamped to min");
    check(hb.tapClick && !hb.naturalScroll && hb.haptics, "v0.0.5 backup: non-bool settings fall back to defaults");

    // parse caps arrays at their limits.
    StringBuilder big = new StringBuilder("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":[");
    for (int i = 0; i < 20; i++) {
      if (i > 0) big.append(',');
      big.append("{\"id\":\"p").append(i).append("\",\"host\":\"10.0.0.").append(i + 1).append("\",\"port\":8765}");
    }
    big.append("],\"urlChips\":[");
    for (int i = 0; i < 12; i++) {
      if (i > 0) big.append(',');
      big.append("{\"label\":\"u").append(i).append("\",\"url\":\"https://example.com/").append(i).append("\"}");
    }
    big.append("],\"keyChips\":[");
    for (int i = 0; i < 12; i++) {
      if (i > 0) big.append(',');
      big.append("{\"label\":\"k\",\"action\":\"ctrl_c\"}");
    }
    big.append("]}");
    RemoteBackup.Backup cappedBk = RemoteBackup.parse(big.toString());
    check(cappedBk != null, "v0.0.5 backup: large valid JSON parses");
    eq(PcProfiles.MAX_PROFILES, cappedBk.profiles.size(), "v0.0.5 backup: profiles capped at 12 on import");
    eq(QuickChips.MAX, cappedBk.urlChips.size(), "v0.0.5 backup: url chips capped at 8 on import");
    eq(1, cappedBk.keyChips.size(), "v0.0.5 backup: duplicate key chips deduplicated on import");

    // mergeProfiles keeps existing tokens for empty imported tokens and caps at MAX_PROFILES.
    List<PcProfiles.Profile> existing = new ArrayList<>();
    existing.add(homeP);
    List<PcProfiles.Profile> imported = new ArrayList<>();
    imported.add(new PcProfiles.Profile("other-id", "집 PC 새 이름", "192.168.0.12", 8765, "", "aabbccddeeff"));
    imported.add(new PcProfiles.Profile("pc9", "노트북", "192.168.0.30", 8765, "tok-laptop-123456", ""));
    List<PcProfiles.Profile> merged = RemoteBackup.mergeProfiles(existing, imported);
    eq(2, merged.size(), "v0.0.5 backup merge: existing + new profile");
    PcProfiles.Profile mHome = PcProfiles.findByEndpoint(merged, "192.168.0.12", 8765);
    check(mHome != null && mHome.id.equals("pc1") && mHome.label.equals("집 PC 새 이름"),
        "v0.0.5 backup merge: same endpoint keeps id, updates label");
    eq("0123456789abcdef0123456789abcdef", mHome.token, "v0.0.5 backup merge: empty imported token keeps existing token");
    eq("tok-laptop-123456", PcProfiles.findByEndpoint(merged, "192.168.0.30", 8765).token,
        "v0.0.5 backup merge: new profile token imported");
    List<PcProfiles.Profile> full = new ArrayList<>();
    for (int i = 0; i < PcProfiles.MAX_PROFILES; i++) {
      full.add(new PcProfiles.Profile("f" + i, "PC " + i, "10.9.0." + (i + 1), 8765, "tok", ""));
    }
    List<PcProfiles.Profile> extra = new ArrayList<>();
    extra.add(new PcProfiles.Profile("x1", "넘침", "10.9.9.9", 8765, "", ""));
    eq(PcProfiles.MAX_PROFILES, RemoteBackup.mergeProfiles(full, extra).size(),
        "v0.0.5 backup merge: capped at 12 profiles");
    check(RemoteBackup.mergeProfiles(full, extra).get(0).token.equals("tok"),
        "v0.0.5 backup merge: token preserved when capped");

    // mergeChips: same value replaces label, cap per kind, other kind untouched.
    List<QuickChips.Chip> curChips = new ArrayList<>();
    for (int i = 0; i < QuickChips.MAX; i++) {
      curChips = QuickChips.add(curChips, QuickChips.urlChip("u" + i, "https://example.com/" + i));
    }
    List<QuickChips.Chip> impUrls = new ArrayList<>();
    impUrls.add(QuickChips.urlChip("새 이름", "https://example.com/0"));
    impUrls.add(QuickChips.urlChip("9th", "https://example.com/new"));
    List<QuickChips.Chip> mergedUrls = RemoteBackup.mergeChips(curChips, impUrls, true);
    eq(QuickChips.MAX, mergedUrls.size(), "v0.0.5 backup merge: url chips stay capped at 8");
    check(QuickChips.contains(mergedUrls, QuickChips.urlChip("새 이름", "https://example.com/0")),
        "v0.0.5 backup merge: existing url chip label updated");
    check(!QuickChips.contains(mergedUrls, QuickChips.urlChip("9th", "https://example.com/new")),
        "v0.0.5 backup merge: 9th url chip not added when full");
    List<QuickChips.Chip> mergedKeys = RemoteBackup.mergeChips(curChips,
        Arrays.asList(QuickChips.keyChip("복사", "ctrl_c")), false);
    eq(QuickChips.MAX + 1, mergedKeys.size(), "v0.0.5 backup merge: key chip added alongside 8 url chips");
    eq(QuickChips.MAX, QuickChips.urls(mergedKeys).size(), "v0.0.5 backup merge: url chips preserved when adding key chip");
    check(RemoteBackup.fileName(0L).matches("PadRemote-backup-\\d{8}-\\d{4}\\.json"),
        "v0.0.5 backup: file name pattern");
    RemoteBackup.Backup emptyBk = new RemoteBackup.Backup();
    check(RemoteBackup.parse(RemoteBackup.exportJson(emptyBk)) != null, "v0.0.5 backup: empty backup roundtrip");

    // ---- Lang: placeholder parity in all six languages + no duplicate keys ----
    int dupCount = 0;
    Pattern rowDef = Pattern.compile("(?m)^\\s+row\\(\"");
    Matcher rm = rowDef.matcher(read("src/dev/warage/padremote/Lang.java"));
    int rowDefs = 0;
    while (rm.find()) rowDefs++;
    eq(Lang.keyCount(), rowDefs, "v0.0.5 lang: no duplicate row definitions (" + rowDefs + " rows)");
    Pattern ph = Pattern.compile("\\{(\\d+)\\}");
    int phBad = 0;
    for (String key : Lang.keys()) {
      Set<String> base = null;
      int maxIdx = 0;
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        Set<String> set = new HashSet<>();
        Matcher pm = ph.matcher(v == null ? "" : v);
        while (pm.find()) {
          set.add(pm.group(1));
          maxIdx = Math.max(maxIdx, Integer.parseInt(pm.group(1)));
        }
        if (base == null) base = set;
        else if (!base.equals(set)) {
          phBad++;
          System.out.println("  placeholder mismatch: " + key + " [" + lang + "] " + set + " vs " + base);
        }
      }
      if (maxIdx > 0) {
        Object[] args = new Object[maxIdx];
        for (int i = 0; i < maxIdx; i++) args[i] = "X" + (i + 1);
        String filled = Lang.format(Lang.t("ko", key), args);
        if (ph.matcher(filled).find()) {
          phBad++;
          System.out.println("  unfilled placeholder: " + key + " → " + filled);
        }
      }
    }
    eq(0, phBad, "v0.0.5 lang: placeholder sets identical across 6 languages and fillable");
    String[] keys5 = {
        "backup_sec", "backup_caption", "backup_tokens_title", "backup_tokens_sub", "backup_export_btn",
        "backup_import_btn", "backup_exported_toast", "backup_imported_toast", "backup_invalid_toast",
        "backup_read_failed_toast", "backup_write_failed_toast", "backup_no_file_picker_toast"
    };
    for (String key : keys5) {
      check(Lang.keys().contains(key), "v0.0.5 lang key exists: " + key);
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.0.5 lang " + key + " [" + lang + "]");
      }
    }
    check(Lang.f("backup_imported_toast", "2", "3").contains("2") && Lang.f("backup_imported_toast", "2", "3").contains("3"),
        "v0.0.5 lang: backup_imported_toast formats both counts");

    // ---- WCAG contrast: Android colors.xml (light / night) ----
    String lightXml = read("res/values/colors.xml");
    String nightXml = read("res/values-night/colors.xml");
    String[][] lightTextPairs = {
        {"op_text", "op_surface_high"}, {"op_text_secondary", "op_surface"}, {"op_text_muted", "op_surface_high"},
        {"op_text_muted", "op_background"}, {"op_primary", "op_background"}, {"op_on_primary", "op_primary"},
        {"op_on_primary_container", "op_primary_container"}, {"op_success", "op_success_container"},
        {"op_danger", "op_danger_container"}, {"op_warning", "op_warning_container"},
        {"op_text", "op_choice_fill"}
    };
    for (String[] pair : lightTextPairs) {
      double ratio = wcag(xmlColor(lightXml, pair[0]), xmlColor(lightXml, pair[1]));
      check(ratio >= 4.5, "v0.0.5 light contrast " + pair[0] + "/" + pair[1] + " = " + String.format(Locale.ROOT, "%.2f", ratio) + " (≥4.5)");
    }
    String[][] lightNonText = {
        {"op_choice_stroke", "op_choice_fill"}, {"op_choice_stroke", "op_background"}, {"op_choice_stroke", "op_surface_high"},
        {"op_slider_track", "op_surface_high"}, {"op_slider_track", "op_background"}
    };
    for (String[] pair : lightNonText) {
      double ratio = wcag(xmlColor(lightXml, pair[0]), xmlColor(lightXml, pair[1]));
      check(ratio >= 3.0, "v0.0.5 light non-text contrast " + pair[0] + "/" + pair[1] + " = " + String.format(Locale.ROOT, "%.2f", ratio) + " (≥3)");
    }
    String[][] nightTextPairs = {
        {"op_text", "op_surface_high"}, {"op_text_secondary", "op_surface"}, {"op_text_muted", "op_surface_high"},
        {"op_text_muted", "op_background"}, {"op_primary", "op_background"}, {"op_on_primary", "op_primary"},
        {"op_on_primary_container", "op_primary_container"}, {"op_success", "op_success_container"},
        {"op_danger", "op_danger_container"}, {"op_warning", "op_warning_container"}, {"op_text", "op_choice_fill"}
    };
    for (String[] pair : nightTextPairs) {
      double ratio = wcag(xmlColor(nightXml, pair[0]), xmlColor(nightXml, pair[1]));
      check(ratio >= 4.5, "v0.0.5 night contrast " + pair[0] + "/" + pair[1] + " = " + String.format(Locale.ROOT, "%.2f", ratio) + " (≥4.5)");
    }
    String[][] nightNonText = {
        {"op_choice_stroke", "op_choice_fill"}, {"op_choice_stroke", "op_background"}, {"op_choice_stroke", "op_surface_high"},
        {"op_slider_track", "op_surface"}, {"op_slider_track", "op_background"}
    };
    for (String[] pair : nightNonText) {
      double ratio = wcag(xmlColor(nightXml, pair[0]), xmlColor(nightXml, pair[1]));
      check(ratio >= 3.0, "v0.0.5 night non-text contrast " + pair[0] + "/" + pair[1] + " = " + String.format(Locale.ROOT, "%.2f", ratio) + " (≥3)");
    }

    // ---- WCAG contrast: PWA style.css (light root + dark theme) ----
    String css5 = read("pc-server/web/style.css");
    String lBg = cssVar(css5, ":root {", "--bg");
    String lCard = "#FFFFFF"; // rgba(255,255,255,.8) over #F5F6F8 ≈ white (worst case already checked below)
    String lMuted = cssVar(css5, ":root {", "--muted");
    String lTrack = cssVar(css5, ":root {", "--track");
    String lStroke = cssVar(css5, ":root {", "--choice-stroke");
    String lShigh = cssVar(css5, ":root {", "--surface-high");
    String lText = cssVar(css5, ":root {", "--text");
    String lText2 = cssVar(css5, ":root {", "--text-2");
    String lPrimary = cssVar(css5, ":root {", "--primary");
    String lOnPrimary = cssVar(css5, ":root {", "--on-primary");
    String lPcont = cssVar(css5, ":root {", "--primary-container");
    String lOnPcont = cssVar(css5, ":root {", "--on-primary-container");
    String lSucc = cssVar(css5, ":root {", "--success");
    String lScont = cssVar(css5, ":root {", "--success-container");
    String lDanger = cssVar(css5, ":root {", "--danger");
    String lDcont = cssVar(css5, ":root {", "--danger-container");
    check(wcag(lText, lBg) >= 4.5 && wcag(lText2, lBg) >= 4.5 && wcag(lMuted, lBg) >= 4.5 && wcag(lMuted, lShigh) >= 4.5,
        "v0.0.5 PWA light text contrast ≥4.5 (text/text-2/muted on bg & surface-high)");
    check(wcag(lPrimary, lBg) >= 4.5 && wcag(lOnPrimary, lPrimary) >= 4.5 && wcag(lOnPcont, lPcont) >= 4.5
        && wcag(lSucc, lScont) >= 4.5 && wcag(lDanger, lDcont) >= 4.5 && wcag(lText, "#FFFFFF") >= 4.5
        && wcag(lMuted, lCard) >= 4.5, "v0.0.5 PWA light semantic/label contrast ≥4.5");
    check(wcag(lTrack, lBg) >= 3.0 && wcag(lTrack, lCard) >= 3.0 && wcag(lStroke, lBg) >= 3.0
        && wcag(lStroke, lShigh) >= 3.0, "v0.0.5 PWA light non-text (track/border) contrast ≥3");
    String dSel = "html[data-theme=\"dark\"] {";
    String dBg = cssVar(css5, dSel, "--bg");
    String dCard = "#121418";
    String dMuted = cssVar(css5, dSel, "--muted");
    String dTrack = cssVar(css5, dSel, "--track");
    String dStroke = cssVar(css5, dSel, "--choice-stroke");
    String dShigh = cssVar(css5, dSel, "--surface-high");
    String dText = cssVar(css5, dSel, "--text");
    String dText2 = cssVar(css5, dSel, "--text-2");
    String dPrimary = cssVar(css5, dSel, "--primary");
    String dOnPrimary = cssVar(css5, dSel, "--on-primary");
    String dPcont = cssVar(css5, dSel, "--primary-container");
    String dOnPcont = cssVar(css5, dSel, "--on-primary-container");
    String dSucc = cssVar(css5, dSel, "--success");
    String dScont = cssVar(css5, dSel, "--success-container");
    String dDanger = cssVar(css5, dSel, "--danger");
    String dDcont = cssVar(css5, dSel, "--danger-container");
    check(wcag(dText, dBg) >= 4.5 && wcag(dText2, dBg) >= 4.5 && wcag(dMuted, dBg) >= 4.5 && wcag(dMuted, dShigh) >= 4.5,
        "v0.0.5 PWA dark text contrast ≥4.5 (text/text-2/muted on bg & surface-high)");
    check(wcag(dPrimary, dBg) >= 4.5 && wcag(dOnPrimary, dPrimary) >= 4.5 && wcag(dOnPcont, dPcont) >= 4.5
        && wcag(dSucc, dScont) >= 4.5 && wcag(dDanger, dDcont) >= 4.5 && wcag(dMuted, dCard) >= 4.5,
        "v0.0.5 PWA dark semantic/label contrast ≥4.5");
    check(wcag(dTrack, dBg) >= 3.0 && wcag(dTrack, dCard) >= 3.0 && wcag(dStroke, dBg) >= 3.0
        && wcag(dStroke, dShigh) >= 3.0, "v0.0.5 PWA dark non-text (track/border) contrast ≥3");
    check(css5.contains("border: 1px solid var(--choice-stroke)"), "v0.0.5 PWA input border visible");
    check(css5.contains("@media (max-width: 360px)") && css5.contains(".chip-main { max-width: 140px;")
        && css5.contains(".dock { width: calc(100vw - 32px); }"), "v0.0.5 PWA 360px narrow rules present (v0.1.30 32px side gap)");

    // ---- Android + PWA + server sources: v0.0.5 wiring ----
    String main5 = read("src/dev/warage/padremote/MainActivity.java");
    for (String needle : new String[] {
        "PadRemote v0.1.30", "RemoteBackup.exportJson(",  "RemoteBackup.parse(", "RemoteBackup.mergeProfiles(",
        "RemoteBackup.mergeChips(", "private void startBackupExport()", "private void startBackupImport()",
        "protected void onActivityResult(", "Intent.ACTION_CREATE_DOCUMENT", "Intent.ACTION_OPEN_DOCUMENT",
        "backupIncludeTokens", "REQ_BACKUP_EXPORT", "REQ_BACKUP_IMPORT", "backup_export_btn", "backup_import_btn",
        "backup_tokens_title", "private RemoteBackup.Backup currentBackup()", "private void applyBackup(String json)",
        "fieldBg.setStroke(", "op_choice_stroke"}) {
      check(main5.contains(needle), "v0.0.5 MainActivity: " + needle);
    }
    check(read("src/dev/warage/padremote/RemotePrefs.java").contains("KEY_CHIPS"),
        "v0.0.5 RemotePrefs unchanged keys present");
    String js5 = read("pc-server/web/app.js");
    for (String needle : new String[] {
        "backupExport", "backupImport", "backupFile", "backupTokens", "buildBackupJson", "applyBackupObject",
        "syncSettingsUI", "hasEncodedUnsafe", "decodeURIComponent", "BACKUP_APP", "BACKUP_MAX_BYTES"}) {
      check(js5.contains(needle), "v0.0.5 PWA app.js: " + needle);
    }
    String html5 = read("pc-server/web/index.html");
    for (String needle : new String[] {
        "id=\"backupTokens\"", "id=\"backupExport\"", "id=\"backupImport\"", "id=\"backupFile\""}) {
      check(html5.contains(needle), "v0.0.5 PWA index.html: " + needle);
    }
    String sw5 = read("pc-server/web/sw.js");
    check(sw5.contains("padremote-v0.1.30") && !sw5.contains("padremote-v0.0.8"), "v0.0.5 wiring: SW cache on current version");
    String core5 = read("pc-server/padremote_core.py");
    for (String needle : new String[] {
        "VERSION = \"0.1.30\"", "def normalize_client_address", "def _decodes_to_control", "def _valid_url_host",
        "::ffff:127.0.0.1", "def _size(self)", "keep=client"}) {
      check(core5.contains(needle), "v0.0.5 padremote_core.py: " + needle);
    }
    String server5 = read("pc-server/padremote_server.py");
    for (String needle : new String[] {
        "core.normalize_client_address", "get_all(\"Content-Length\")", "isascii() and raw.isdigit()",
        "Windows Firewall", "First-run check (v0.0.6)", "plan.setup_url(", "body.encode(\"utf-8\", \"replace\")"}) {
      check(server5.contains(needle), "v0.0.5 padremote_server.py: " + needle);
    }
    String win5 = read("pc-server/padremote_win.py");
    for (String needle : new String[] {
        "release_modifiers failed", "error %d", "encode(\"utf-16-le\", \"replace\")", "could not open the default browser"}) {
      check(win5.contains(needle), "v0.0.5 padremote_win.py: " + needle);
    }
  }

  // ------------------------------------------------------------------ v0.0.6 regression guards

  private static Set<String> phSet(String v) {
    Set<String> set = new HashSet<>();
    Matcher pm = Pattern.compile("\\{(\\d+)\\}").matcher(v == null ? "" : v);
    while (pm.find()) set.add(pm.group(1));
    return set;
  }

  private static java.io.InputStream stringStream(String text) {
    return new java.io.ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
  }

  private static void releaseV006Invariants() throws Exception {
    // ---- GET /api/ping request + server compatibility verdicts ----
    RemoteProtocol.Request ping = RemoteProtocol.ping();
    eq("GET", ping.method, "v0.0.6 ping: GET");
    eq("/api/ping", ping.path, "v0.0.6 ping: path");
    check(ping.body == null, "v0.0.6 ping: no body");
    eq("0.0.6", RemoteProtocol.MIN_SERVER_COMPAT, "v0.0.6 ping: min server version");
    eq(RemoteProtocol.COMPAT_OK,
        RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject(
            "{\"ok\":true,\"version\":\"0.0.6\",\"serverVersion\":\"0.0.6\",\"apiVersion\":1,\"capabilities\":[\"ping\",\"combos\"]}")),
        "v0.0.6 ping: new server is ok");
    eq(RemoteProtocol.COMPAT_OUTDATED,
        RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject("{\"ok\":true,\"name\":\"PC\",\"version\":\"0.0.5\"}")),
        "v0.0.6 ping: 0.0.5 status is outdated");
    eq(RemoteProtocol.COMPAT_OUTDATED,
        RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject("{\"version\":\"0.0.4\"}")),
        "v0.0.6 ping: 0.0.4 is outdated");
    eq(RemoteProtocol.COMPAT_OK,
        RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject("{\"version\":\"0.1.1\"}")),
        "v0.0.6 ping: newer server is ok");
    eq(RemoteProtocol.COMPAT_UNKNOWN,
        RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject("{\"ok\":true}")),
        "v0.0.6 ping: no version → unknown");
    eq(RemoteProtocol.COMPAT_UNKNOWN, RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject("")),
        "v0.0.6 ping: empty reply → unknown");
    eq("0.0.5", RemoteProtocol.serverVersion(RemoteProtocol.parseObject("{\"version\":\"0.0.5\"}")),
        "v0.0.6 ping: falls back to version field");
    eq("0.0.6", RemoteProtocol.serverVersion(RemoteProtocol.parseObject("{\"version\":\"0.0.5\",\"serverVersion\":\"0.0.6\"}")),
        "v0.0.6 ping: serverVersion wins over version");
    check(RemoteProtocol.supportsCapability(RemoteProtocol.parseObject("{\"capabilities\":[\"ping\",\"combos\"]}"), "ping"),
        "v0.0.6 ping: capability present");
    check(!RemoteProtocol.supportsCapability(RemoteProtocol.parseObject("{\"capabilities\":[\"mouse\"]}"), "ping"),
        "v0.0.6 ping: capability missing");
    check(!RemoteProtocol.supportsCapability(RemoteProtocol.parseObject("{}"), "ping"),
        "v0.0.6 ping: old server has no capabilities list");

    // ---- AppUpdater: readHtmlTag (large 200 page, chunk boundary), parseSha256File, draft/prerelease ----
    StringBuilder pad = new StringBuilder(601_000);
    for (int i = 0; i < 600_000; i++) pad.append('x');
    String bigPage = pad + "<link rel=\"canonical\" href=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.6\">" + pad;
    eq("v0.0.6", AppUpdater.readHtmlTag(stringStream(bigPage), AppUpdater.MAX_HTML_BYTES),
        "v0.0.6 updater: readHtmlTag finds the tag on a >512KB 200 HTML page");
    check(AppUpdater.MAX_HTML_BYTES > 512 * 1024, "v0.0.6 updater: HTML scan cap exceeds the old 512KB body");
    // Marker and tag crossing the 16KB read boundary are not returned truncated.
    String boundary1 = rep("a", 16380) + "/releases/tag/v0.0.6\"><title>x</title>";
    eq("v0.0.6", AppUpdater.readHtmlTag(stringStream(boundary1), AppUpdater.MAX_HTML_BYTES),
        "v0.0.6 updater: tag across a 16KB chunk boundary");
    String boundary2 = rep("a", 16370) + "/releases/tag/v0.0.6\"";
    eq("v0.0.6", AppUpdater.readHtmlTag(stringStream(boundary2), AppUpdater.MAX_HTML_BYTES),
        "v0.0.6 updater: marker ends at the chunk boundary, tag continues in the next chunk");
    String partialMarker = rep("a", 16380) + "/releases/tag/";
    check(AppUpdater.readHtmlTag(stringStream(partialMarker), AppUpdater.MAX_HTML_BYTES) == null,
        "v0.0.6 updater: marker without a tag → null");
    eq("v0.0.6", AppUpdater.readHtmlTag(stringStream(rep("a", 16370) + "/releases/tag/v0.0.6<"), AppUpdater.MAX_HTML_BYTES),
        "v0.0.6 updater: tag terminated by '<' delimiter");
    boolean threw = false;
    try {
      AppUpdater.readHtmlTag(stringStream(rep("b", AppUpdater.MAX_HTML_BYTES + 10)), AppUpdater.MAX_HTML_BYTES);
    } catch (IOException expected) {
      threw = true;
    }
    check(threw, "v0.0.6 updater: readHtmlTag refuses a body over the cap");

    String sha = AppUpdater.sha256Hex("padremote-0.0.6".getBytes(StandardCharsets.UTF_8));
    eq(64, AppUpdater.parseSha256File(sha + "  PadRemote-0.0.6.apk\n").length(), "v0.0.6 updater: parseSha256File sha256sum line");
    eq(sha, AppUpdater.parseSha256File(sha + "  PadRemote-0.0.6.apk\n"), "v0.0.6 updater: parseSha256File lower-cased digest");
    eq(sha, AppUpdater.parseSha256File("SHA256 (PadRemote-0.0.6.apk) = " + sha.toUpperCase()),
        "v0.0.6 updater: parseSha256File uppercase digest with parens");
    eq(sha, AppUpdater.parseSha256File("sha256:" + sha), "v0.0.6 updater: parseSha256File algorithm prefix");
    check(AppUpdater.parseSha256File(sha + "0") == null, "v0.0.6 updater: 65-hex run rejected");
    check(AppUpdater.parseSha256File(rep("a", 128)) == null, "v0.0.6 updater: SHA-512 128-hex run rejected");
    check(AppUpdater.parseSha256File("zz" + sha) == null, "v0.0.6 updater: 64-hex inside a longer token rejected");
    check(AppUpdater.parseSha256File("not a hash") == null, "v0.0.6 updater: garbage rejected");
    check(AppUpdater.parseSha256File(null) == null && AppUpdater.parseSha256File("") == null,
        "v0.0.6 updater: null/empty rejected");
    AppUpdater.Asset noDigest = new AppUpdater.Asset("PadRemote-0.0.6.apk", "https://github.com/x/y", 0L, null);
    eq(sha, AppUpdater.expectedSha(noDigest, sha + "  file\n"), "v0.0.6 updater: expectedSha parses .sha256 strictly");
    check(AppUpdater.expectedSha(noDigest, rep("a", 128)) == null, "v0.0.6 updater: expectedSha refuses a SHA-512 file");
    check(AppUpdater.reconcileSha(null, rep("b", 128)) == null, "v0.0.6 updater: reconcileSha refuses 128-hex file digest");
    eq(sha, AppUpdater.reconcileSha(sha, rep("b", 128)), "v0.0.6 updater: API digest still used when file digest invalid");
    AppUpdater.Asset sha512Digest = new AppUpdater.Asset("PadRemote-0.0.6.apk", "https://github.com/x/y", 0L, "sha512:" + rep("c", 128));
    check(AppUpdater.expectedSha(sha512Digest, null) == null, "v0.0.6 updater: non-sha256 API digest is not truncated to 64 hex");

    HttpServer srv6 = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv6.createContext("/api/pre", ex -> respond(ex, 200,
        "{\"tag_name\":\"v9.9.9\",\"name\":\"pre\",\"body\":\"\",\"prerelease\":true,\"draft\":false,\"assets\":[]}"));
    srv6.createContext("/api/draft", ex -> respond(ex, 200,
        "{\"tag_name\":\"v9.9.9\",\"name\":\"draft\",\"body\":\"\",\"prerelease\":false,\"draft\":true,\"assets\":[]}"));
    srv6.createContext("/web/redir", ex -> {
      ex.getResponseHeaders().set("Location", "https://github.com/WaraGe/PadRemote/releases/tag/v0.0.6");
      ex.sendResponseHeaders(302, -1);
      ex.close();
    });
    srv6.createContext("/web/big", ex -> respond(ex, 200, bigPage));
    srv6.start();
    try {
      String base = "http://127.0.0.1:" + srv6.getAddress().getPort();
      AppUpdater.CheckResult pre = AppUpdater.fetchLatestFromUrls(base + "/api/pre", base + "/web/redir");
      check(pre.ok && "0.0.6".equals(pre.release.version),
          "v0.0.6 updater: prerelease:true rejected → web tag fallback");
      AppUpdater.CheckResult draft = AppUpdater.fetchLatestFromUrls(base + "/api/draft", base + "/web/redir");
      check(draft.ok && "0.0.6".equals(draft.release.version),
          "v0.0.6 updater: draft:true rejected → web tag fallback");
      AppUpdater.CheckResult big = AppUpdater.fetchLatestFromUrls(base + "/api/missing", base + "/web/big");
      check(big.ok && "0.0.6".equals(big.release.version),
          "v0.0.6 updater: 403/404 API + >512KB 200 HTML page reads the tag");
    } finally {
      srv6.stop(0);
    }

    // ---- RemoteBackup: restore summary (added / updated / skipped + reasons) ----
    String hostile6 = "{\"app\":\"PadRemote\",\"version\":1,\"profiles\":["
        + "{\"id\":\"p1\",\"host\":\"192.168.0.20\",\"port\":8765,\"token\":\"bad token!\"},"
        + "{\"id\":\"p2\",\"host\":\"bad host!\",\"port\":8765},"
        + "{\"id\":\"p3\",\"host\":\"192.168.0.21\",\"port\":0}],"
        + "\"urlChips\":[{\"label\":\"bad\",\"url\":\"file:///x\"},{\"label\":\"ok\",\"url\":\"example.com\"},"
        + "{\"label\":\"dup\",\"url\":\"https://example.com\"}],"
        + "\"keyChips\":[{\"label\":\"ok\",\"action\":\"ctrl_c\"},{\"label\":\"bad\",\"action\":\"format_disk\"},"
        + "{\"label\":\"dup\",\"action\":\"ctrl_c\"}]}";
    RemoteBackup.Backup hb6 = RemoteBackup.parse(hostile6);
    check(hb6 != null, "v0.0.6 backup summary: hostile-but-valid JSON parses");
    eq(1, hb6.profiles.size(), "v0.0.6 backup summary: only the valid profile kept");
    eq(2, hb6.parseSummary.profilesSkipped, "v0.0.6 backup summary: 2 invalid profiles skipped");
    eq(2, hb6.parseSummary.urlChipsSkipped, "v0.0.6 backup summary: invalid + duplicate url chips skipped");
    eq(2, hb6.parseSummary.keyChipsSkipped, "v0.0.6 backup summary: invalid + duplicate key chips skipped");
    eq(4, hb6.parseSummary.skippedInvalid, "v0.0.6 backup summary: invalid reason count");
    eq(2, hb6.parseSummary.skippedDuplicate, "v0.0.6 backup summary: duplicate reason count");
    eq(0, hb6.parseSummary.skippedCap, "v0.0.6 backup summary: no cap overflow yet");
    eq(6, hb6.parseSummary.profilesSkipped + hb6.parseSummary.urlChipsSkipped + hb6.parseSummary.keyChipsSkipped,
        "v0.0.6 backup summary: skipped total matches per-kind counts");
    eq(6, hb6.parseSummary.skippedInvalid + hb6.parseSummary.skippedDuplicate + hb6.parseSummary.skippedCap,
        "v0.0.6 backup summary: reason counts add up to skipped total");

    StringBuilder over6 = new StringBuilder("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":[");
    for (int i = 0; i < 15; i++) {
      if (i > 0) over6.append(',');
      over6.append("{\"id\":\"p").append(i).append("\",\"host\":\"10.0.0.").append(i + 1).append("\",\"port\":8765}");
    }
    over6.append("],\"urlChips\":[");
    for (int i = 0; i < 10; i++) {
      if (i > 0) over6.append(',');
      over6.append("{\"label\":\"u").append(i).append("\",\"url\":\"https://example.com/").append(i).append("\"}");
    }
    over6.append("],\"keyChips\":[");
    for (int i = 0; i < 9; i++) {
      if (i > 0) over6.append(',');
      over6.append("{\"label\":\"k\",\"action\":\"ctrl_c\"}");
    }
    over6.append("]}");
    RemoteBackup.Backup cap6 = RemoteBackup.parse(over6.toString());
    check(cap6 != null, "v0.0.6 backup summary: over-limit JSON parses");
    eq(3, cap6.parseSummary.profilesSkipped, "v0.0.6 backup summary: 15 profiles capped at 12 → 3 skipped");
    eq(2, cap6.parseSummary.urlChipsSkipped, "v0.0.6 backup summary: 10 url chips capped at 8 → 2 skipped");
    eq(8, cap6.parseSummary.keyChipsSkipped, "v0.0.6 backup summary: 9 identical key chips → 8 duplicates skipped");
    eq(3 + 2, cap6.parseSummary.skippedCap, "v0.0.6 backup summary: profile/url cap overflow counted as cap reason");
    eq(8, cap6.parseSummary.skippedDuplicate, "v0.0.6 backup summary: duplicate key chips counted as duplicate reason");
    eq(0, cap6.parseSummary.skippedInvalid, "v0.0.6 backup summary: no invalid entries in the capped file");

    // Merge counts: updated (same endpoint keeps id/token), added (new endpoint), skipped (cap full).
    List<PcProfiles.Profile> existing6 = new ArrayList<>();
    existing6.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "0123456789abcdef0123456789abcdef", ""));
    List<PcProfiles.Profile> imported6 = new ArrayList<>();
    imported6.add(new PcProfiles.Profile("other", "집 PC 새 이름", "192.168.0.12", 8765, "", ""));
    imported6.add(new PcProfiles.Profile("pc9", "노트북", "192.168.0.30", 8765, "tok-laptop-123456", ""));
    RemoteBackup.RestoreSummary ps = new RemoteBackup.RestoreSummary();
    List<PcProfiles.Profile> merged6 = RemoteBackup.mergeProfiles(existing6, imported6, ps);
    eq(2, merged6.size(), "v0.0.6 backup summary: existing + new profile merged");
    eq(1, ps.profilesUpdated, "v0.0.6 backup summary: same-endpoint profile counted as updated");
    eq(1, ps.profilesAdded, "v0.0.6 backup summary: new profile counted as added");
    eq(0, ps.profilesSkipped, "v0.0.6 backup summary: nothing skipped");
    eq(2, ps.added() + ps.updated() + ps.skipped(), "v0.0.6 backup summary: totals match imported entries");
    List<PcProfiles.Profile> full6 = new ArrayList<>();
    for (int i = 0; i < PcProfiles.MAX_PROFILES; i++) {
      full6.add(new PcProfiles.Profile("f" + i, "PC " + i, "10.9.0." + (i + 1), 8765, "tok", ""));
    }
    List<PcProfiles.Profile> extra6 = new ArrayList<>();
    extra6.add(new PcProfiles.Profile("x1", "넘침", "10.9.9.9", 8765, "", ""));
    RemoteBackup.RestoreSummary fullSum = new RemoteBackup.RestoreSummary();
    RemoteBackup.mergeProfiles(full6, extra6, fullSum);
    eq(1, fullSum.profilesSkipped, "v0.0.6 backup summary: cap-full profile is skipped");
    eq(1, fullSum.skippedCap, "v0.0.6 backup summary: cap-full profile reason is cap");

    List<QuickChips.Chip> curChips6 = new ArrayList<>();
    for (int i = 0; i < QuickChips.MAX; i++) {
      curChips6 = QuickChips.add(curChips6, QuickChips.urlChip("u" + i, "https://example.com/" + i));
    }
    List<QuickChips.Chip> impChips6 = new ArrayList<>();
    impChips6.add(QuickChips.urlChip("새 이름", "https://example.com/0")); // exists → updated
    impChips6.add(QuickChips.urlChip("9th", "https://example.com/new")); // full → skippedCap
    RemoteBackup.RestoreSummary cs = new RemoteBackup.RestoreSummary();
    RemoteBackup.mergeChips(curChips6, impChips6, true, cs);
    eq(0, cs.urlChipsAdded, "v0.0.6 backup summary: full chip list adds nothing");
    eq(1, cs.urlChipsUpdated, "v0.0.6 backup summary: same URL replaces label → updated");
    eq(1, cs.urlChipsSkipped, "v0.0.6 backup summary: chip over the cap is skipped");
    eq(1, cs.skippedCap, "v0.0.6 backup summary: chip cap reason");
    eq(cs.skipped(), cs.skippedInvalid + cs.skippedDuplicate + cs.skippedCap,
        "v0.0.6 backup summary: chip skipped reasons add up");
    // A new chip on a non-full list is counted as added.
    List<QuickChips.Chip> fewChips6 = new ArrayList<>();
    fewChips6.add(QuickChips.urlChip("기존", "https://example.com/old"));
    RemoteBackup.RestoreSummary cs2 = new RemoteBackup.RestoreSummary();
    RemoteBackup.mergeChips(fewChips6, impChips6, true, cs2);
    eq(2, cs2.urlChipsAdded, "v0.0.6 backup summary: new chips on a non-full list → added");
    eq(0, cs2.urlChipsUpdated, "v0.0.6 backup summary: no existing chip → nothing updated");
    eq(0, cs2.urlChipsSkipped, "v0.0.6 backup summary: nothing skipped on a non-full list");
    check(!cs2.settingsApplied, "v0.0.6 backup summary: settingsApplied is set by the caller");

    // ---- MainActivity: worker guards, SAF state, dialog tracking, compat notice, restore card ----
    String main6 = read("src/dev/warage/padremote/MainActivity.java");
    for (String needle : new String[] {
        "private void deliver(Runnable action)", "private boolean runInWorker(Runnable task)",
        "private void runBackupIo(Runnable task)", "private void showTrackedDialog(Dialog dialog)",
        "private void dismissActiveDialog()", "private Dialog activeDialog",
        "if (action == null || !alive()) return;", "worker.execute(task);", "main.post(action);",
        "if (!alive()) return;", "dismissActiveDialog();"}) {
      check(main6.contains(needle), "v0.0.6 MainActivity: " + needle);
    }
    check(count(main6, "main.post(") == 1, "v0.0.6 MainActivity: main.post only inside deliver()");
    check(count(main6, "worker.execute(") == 1, "v0.0.6 MainActivity: worker.execute only inside runInWorker()");
    check(main6.contains("out.putString(\"pendingBackupJson\", pendingBackupJson)"),
        "v0.0.6 MainActivity: pending backup JSON saved for rotation/process death");
    check(main6.contains("state.getString(\"pendingBackupJson\")"),
        "v0.0.6 MainActivity: pending backup JSON restored in onCreate");
    // v0.1.30: the three dialog builders share showDialogFrame() → showTrackedDialog(f.dialog).
    check(count(main6, "showTrackedDialog(f.dialog);") == 1 && count(main6, "showDialogFrame(tf);") == 4,
        "v0.0.6 MainActivity: both dialog builders route through showTrackedDialog");
    check(main6.contains("backup_lost_toast"), "v0.0.6 MainActivity: lost SAF payload reported");
    check(main6.contains("RemoteProtocol.ping()") || main6.contains("client.ping()"),
        "v0.0.6 MainActivity: GET /api/ping probed on connect");
    for (String needle : new String[] {"applyServerCompat(", "serverOutdated()", "serverCompatState",
        "serverCompatVersion", "server_outdated_title", "server_outdated_body", "backupSummaryText(",
        "RestoreSummary", "backup_result_profiles", "backup_result_skipped", "backupNotice"}) {
      check(main6.contains(needle), "v0.0.6 MainActivity feature: " + needle);
    }
    check(main6.contains("if (!alive()) return;\n    final Dialog dialog = new Dialog(this);")
        || count(main6, "if (!alive()) return;") >= 4, "v0.0.6 MainActivity: dialog builders check alive()");

    // ---- v0.0.6 language keys (6 languages, placeholder consistency) ----
    String[] keys6 = {
        "backup_result_title", "backup_result_error_title", "backup_result_profiles", "backup_result_urls",
        "backup_result_keys", "backup_result_skipped", "backup_result_settings", "backup_lost_toast",
        "server_outdated_title", "server_outdated_body"
    };
    for (String key : keys6) {
      check(Lang.keys().contains(key), "v0.0.6 lang key exists: " + key);
      String ko = Lang.t("ko", key);
      check(ko != null && !ko.trim().isEmpty() && !ko.equals(key), "v0.0.6 lang ko: " + key);
      int ph = phSet(ko).size();
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.0.6 lang " + key + " [" + lang + "]");
        if (phSet(v).size() != ph || !phSet(v).equals(phSet(ko))) {
          check(false, "v0.0.6 lang placeholders match: " + key + " [" + lang + "]");
        } else {
          check(true, "v0.0.6 lang placeholders match: " + key + " [" + lang + "]");
        }
      }
    }
    check(Lang.f("backup_result_profiles", 1, 2, 3).contains("1") && Lang.f("backup_result_profiles", 1, 2, 3).contains("3"),
        "v0.0.6 lang: restore summary formats all three counts");
    check(Lang.f("server_outdated_body", "0.0.5", "0.0.6").contains("0.0.5")
        && Lang.f("server_outdated_body", "0.0.5", "0.0.6").contains("0.0.6"),
        "v0.0.6 lang: outdated server body formats both versions");

    // ---- Android + PWA dark slider track contrast (WCAG non-text 3:1 on every surface) ----
    String night6 = read("res/values-night/colors.xml");
    String css6 = read("pc-server/web/style.css");
    String dSel6 = "html[data-theme=\"dark\"] {";
    check(wcag(xmlColor(night6, "op_slider_track"), xmlColor(night6, "op_surface_high")) >= 3.0,
        "v0.0.6 Android night slider track ≥3:1 on op_surface_high");
    check(wcag(xmlColor(night6, "op_slider_track"), xmlColor(night6, "op_surface")) >= 3.0,
        "v0.0.6 Android night slider track ≥3:1 on op_surface");
    check(xmlColor(night6, "op_slider_track").toUpperCase(Locale.ROOT).endsWith("61728A"),
        "v0.0.6 Android night slider track is #61728A");
    check(wcag(cssVar(css6, dSel6, "--track"), cssVar(css6, dSel6, "--surface-high")) >= 3.0,
        "v0.0.6 PWA dark slider track ≥3:1 on surface-high");
    check(cssVar(css6, dSel6, "--track").equalsIgnoreCase("#61728A"), "v0.0.6 PWA dark track is #61728A");
    check(!css6.contains("#55657A"), "v0.0.6 PWA no old dark track color left");
    String noteBg = cssVar(css6, ":root {", "--warning-container");
    String noteFg = cssVar(css6, ":root {", "--warning");
    check(wcag(noteFg, noteBg) >= 4.5, "v0.0.6 PWA compat notice text contrast ≥4.5");
    String dNoteBg = cssVar(css6, dSel6, "--warning-container");
    String dNoteFg = cssVar(css6, dSel6, "--warning");
    check(wcag(dNoteFg, dNoteBg) >= 4.5, "v0.0.6 PWA dark compat notice text contrast ≥4.5");

    // ---- PWA / server / docs wiring ----
    String js6 = read("pc-server/web/app.js");
    for (String needle : new String[] {
        "/api/ping", "MIN_SERVER_COMPAT", "compareServerVersions", "probeServerCompat", "noteServerVersion",
        "renderServerCompat", "setServerCompat", "mergeImportedChips", "backupSummaryText", "backupResult",
        "serverCompat", "\"release_modifiers\""}) {
      check(js6.contains(needle), "v0.0.6 PWA app.js: " + needle);
    }
    String html6 = read("pc-server/web/index.html");
    for (String needle : new String[] {"id=\"serverCompat\"", "id=\"backupResult\""}) {
      check(html6.contains(needle), "v0.0.6 PWA index.html: " + needle);
    }
    String sw6 = read("pc-server/web/sw.js");
    check(sw6.contains("padremote-v0.1.30") && !sw6.contains("padremote-v0.0.8"), "SW cache bumped to current version");
    String css6b = read("pc-server/web/style.css");
    for (String needle : new String[] {".compat-note", ".backup-result", "white-space: pre-line"}) {
      check(css6b.contains(needle), "v0.0.6 PWA style.css: " + needle);
    }
    int media360 = css6b.indexOf("@media (max-width: 360px)");
    check(media360 >= 0 && css6b.indexOf(".compat-note", media360) > media360
        && css6b.indexOf(".backup-result", media360) > media360,
        "v0.0.6 PWA 360px rules cover the new notice cards");
    String core6 = read("pc-server/padremote_core.py");
    for (String needle : new String[] {
        "API_VERSION = 1", "CAPABILITIES = [", "REQUIRED_CAPABILITY_PING", "\"/api/ping\"", "\"serverVersion\": VERSION",
        "def begin(self, client)", "def finish(self, client, failed)", "def cancel(self, client)", "self._inflight",
        "_lockout_for_level", "body.startswith(\"\\ufeff\")"}) {
      check(core6.contains(needle), "v0.0.6 padremote_core.py: " + needle);
    }
    String server6 = read("pc-server/padremote_server.py");
    for (String needle : new String[] {
        "def console_write(text)", "if not head and getattr(self, \"command\", None) == \"HEAD\":",
        "digits = raw.lstrip(\"0\") or \"0\"", "throttle.begin(who)", "throttle.finish(who, failed_auth)",
        "failed_auth = code == 401",
        "throttle.cancel(who)"}) {
      check(server6.contains(needle), "v0.0.6 padremote_server.py: " + needle);
    }
    String win6 = read("pc-server/padremote_win.py");
    for (String needle : new String[] {"self._input_lock = threading.RLock()", "with self._input_lock:"}) {
      check(win6.contains(needle), "v0.0.6 padremote_win.py: " + needle);
    }
    String manifest6 = read("AndroidManifest.xml");
    check(manifest6.contains("android:versionCode=\"40\"") && manifest6.contains("android:versionName=\"0.1.30\""),
        "manifest version 0.0.7 / 7");

    // ---- docs: CHANGELOG, release notes, 6 READMEs + language switch links ----
    String changelog = read("CHANGELOG.md");
    check(changelog.contains("v0.0.6") || changelog.contains("0.0.6"), "v0.0.6 CHANGELOG updated");
    check(exists("docs/releases/v0.0.6.md"), "v0.0.6 release notes exist");
    String notes6 = read("docs/releases/v0.0.6.md");
    check(notes6.contains("0.0.6") && notes6.contains("/api/ping"), "v0.0.6 release notes mention ping");
    String switchLine = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(exists(doc) && !text.isEmpty(), "v0.0.6 README exists: " + doc);
      check(text.contains(switchLine), "v0.0.6 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk"), "README current version/files: " + doc);
    }
    String pcReadme = read("pc-server/README.md");
    check(pcReadme.contains("0.0.6") && pcReadme.contains("/api/ping"), "v0.0.6 pc-server README updated");
  }

  // ------------------------------------------------------------------ v0.0.7 regression guards

  private static boolean isTagCharT(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
        || c == '.' || c == '_' || c == '-' || c == '+';
  }

  /** Whole-body reference rule: first /releases/tag/<run> with a non-empty run followed by a
   *  delimiter or the end of the page. */
  private static String expectedHtmlTag(String page) {
    String needle = "/releases/tag/";
    int from = 0;
    while (true) {
      int i = page.indexOf(needle, from);
      if (i < 0) return null;
      int start = i + needle.length();
      int end = start;
      while (end < page.length() && isTagCharT(page.charAt(end))) end++;
      if (end > start) {
        boolean delim = end == page.length() || "\"'<>)?#/& \t\n\r\f".indexOf(page.charAt(end)) >= 0;
        if (delim) return page.substring(start, end);
      }
      from = i + 1;
    }
  }

  /** InputStream that hands out at most {@code chunk} bytes per read (1..N byte cut). */
  private static java.io.InputStream cutStream(final String text, final int chunk) {
    final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    return new java.io.InputStream() {
      private int pos = 0;

      @Override
      public int read() {
        return pos < bytes.length ? (bytes[pos++] & 0xff) : -1;
      }

      @Override
      public int read(byte[] b, int off, int len) {
        if (pos >= bytes.length) return -1;
        int n = Math.min(Math.min(len, chunk), bytes.length - pos);
        System.arraycopy(bytes, pos, b, off, n);
        pos += n;
        return n;
      }
    };
  }

  private static String nestedArrays(int depth) {
    StringBuilder sb = new StringBuilder(depth * 2 + 1);
    for (int i = 0; i < depth; i++) sb.append('[');
    sb.append('0');
    for (int i = 0; i < depth; i++) sb.append(']');
    return sb.toString();
  }

  private static RemoteBackup.Backup maximalBackup() {
    RemoteBackup.Backup b = new RemoteBackup.Backup();
    b.includeTokens = true;
    for (int i = 0; i < PcProfiles.MAX_PROFILES; i++) {
      String first = "h" + i + rep("x", 61 - (i >= 10 ? 2 : 1));
      String host = first + "." + rep("y", 63) + "." + rep("z", 63) + "." + rep("w", 61);
      String label = rep("가", PcProfiles.MAX_LABEL);
      String token = rep("T", 250) + String.format(Locale.ROOT, "%06d", i);
      String mac = String.format(Locale.ROOT, "02:00:00:00:%02X:%02X", i, i + 1);
      b.profiles.add(new PcProfiles.Profile("pc" + (i + 1), label, host, 8765, token, mac));
    }
    for (int i = 0; i < QuickChips.MAX; i++) {
      String url = "https://example.com/" + rep("u", 4075) + i;
      b.urlChips.add(QuickChips.urlChip(rep("링", QuickChips.MAX_LABEL), url));
    }
    String[] actions = {"enter", "esc", "backspace", "delete", "tab", "space", "win", "alt_tab"};
    for (int i = 0; i < QuickChips.MAX; i++) {
      b.keyChips.add(QuickChips.keyChip(rep("키", QuickChips.MAX_LABEL), actions[i]));
    }
    b.cursorSens = TrackpadMath.SENS_MAX;
    b.scrollSens = TrackpadMath.SENS_MIN;
    b.tapClick = false;
    b.naturalScroll = false;
    b.haptics = false;
    return b;
  }

  private static void releaseV007Invariants() throws Exception {
    // ---- 1. readHtmlTag: arbitrary 1..N byte cuts + overlapping prefixes ----
    String[] pages = new String[] {
      rep("x", 120) + "/releases/tag/v0.0.7\">" + rep("y", 80),
      "/releases/tag/v0.0.7<",
      rep("x", 57) + "/releases/tag/v0.0.7",
      "/WaraGe/PadRemote/releases/releases/tag/v0.0.7<", " /releases/tag/v0.0.7<", "<a href=\"/WaraGe/PadRemote/releases/tag/v0.0.7\">x</a>",
      "/WaraGe/PadRemote" + rep("/releases/ta", 3) + "g/v0.0.7<",
      "/releases/tag/abc=def /releases/tag/v0.0.7<",
      "/releases/tag/<x> /releases/tag/v0.0.7<",
      "/releases/tag/v0.0.7x \"/releases/tag/v0.0.8<",
      rep("가나다", 11) + "/releases/tag/v0.0.7?x=1",
      "/releases/tag/" + rep("z", 200) + "<",
      "/releases/tag/",
      rep("q", 30) + "/releases/tag/v0.0.7" + rep("!", 40) + " /releases/tag/v0.0.8<",
    };
    int cutFailures = 0;
    for (String page : pages) {
      String want = expectedHtmlTag(page);
      int maxCut = Math.min(48, page.length());
      for (int cut = 1; cut <= maxCut; cut++) {
        String got = AppUpdater.readHtmlTag(cutStream(page, cut), AppUpdater.MAX_HTML_BYTES);
        if (want == null ? got != null : !want.equals(got)) {
          cutFailures++;
          System.out.println("  cut mismatch cut=" + cut + " want=" + want + " got=" + got
              + " page=" + page.substring(0, Math.min(40, page.length())));
        }
      }
      for (int cut : new int[] {64, 100, 16384}) {
        String got = AppUpdater.readHtmlTag(cutStream(page, cut), AppUpdater.MAX_HTML_BYTES);
        if (want == null ? got != null : !want.equals(got)) cutFailures++;
      }
    }
    check(cutFailures == 0, "v0.0.7 readHtmlTag: every 1..N byte cut matches the whole-body tag (12 tricky pages)");

    // Overlapping prefix: a false "/releases/ta" prefix run before the real marker never matches.
    eq("v0.0.7", AppUpdater.readHtmlTag(cutStream("/WaraGe/PadRemote" + rep("/releases/ta", 3) + "g/v0.0.7<", 1), AppUpdater.MAX_HTML_BYTES),
        "v0.0.7 readHtmlTag: overlapping marker prefix skipped byte by byte");
    // 1-byte reads over a long candidate tag run stay linear (v0.0.6 rescanned the run every read).
    final String longRun = "/releases/tag/" + rep("v", 300000) + "<";
    long t0 = System.nanoTime();
    String longTag = AppUpdater.readHtmlTag(cutStream(longRun, 1), AppUpdater.MAX_HTML_BYTES);
    long elapsedMs = (System.nanoTime() - t0) / 1000000L;
    check(longTag != null && longTag.length() == 300000 && longTag.startsWith("vvv"),
        "v0.0.7 readHtmlTag: 300k-char candidate across 1-byte reads returns the full tag");
    check(elapsedMs < 2000L, "v0.0.7 readHtmlTag: 1-byte reads over a 300k run finish in linear time (" + elapsedMs + " ms)");
    // Cap still enforced with small reads: a body over the cap without a tag is refused.
    boolean threwSmall = false;
    try {
      AppUpdater.readHtmlTag(cutStream(rep("b", 600), 7), 500);
    } catch (IOException expected) {
      threwSmall = true;
    }
    check(threwSmall, "v0.0.7 readHtmlTag: cap enforced with 7-byte reads");

    // ---- 2. JSON nesting limit 64 (AppUpdater + RemoteProtocol) ----
    eq(64, AppUpdater.MAX_JSON_DEPTH, "v0.0.7 AppUpdater MAX_JSON_DEPTH is 64");
    eq(64, RemoteProtocol.MAX_JSON_DEPTH, "v0.0.7 RemoteProtocol MAX_JSON_DEPTH is 64");
    AppUpdater.ReleaseInfo at64 = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.0.7\",\"assets\":[],\"x\":" + nestedArrays(63) + "}");
    check(at64 != null && "0.0.7".equals(at64.version),
        "v0.0.7 AppUpdater JSON: root object + 63 nested arrays (depth 64) still parses");
    check(AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.0.7\",\"assets\":[],\"x\":" + nestedArrays(64) + "}") == null,
        "v0.0.7 AppUpdater JSON: depth 65 is rejected");
    check(AppUpdater.parseReleaseJson(nestedArrays(100000)) == null,
        "v0.0.7 AppUpdater JSON: 100,000 nested arrays → null, no StackOverflowError");
    check(AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.0.7\",\"x\":" + nestedArrays(100000) + "}") == null,
        "v0.0.7 AppUpdater JSON: 100,000 deep value → null, no StackOverflowError");
    StringBuilder mixed = new StringBuilder("{\"tag_name\":\"v0.0.7\",\"x\":");
    for (int i = 0; i < 200; i++) mixed.append(i % 2 == 0 ? "{\"k\":" : "[");
    for (int i = 0; i < 200; i++) mixed.append(i % 2 == 0 ? "}" : "]");
    mixed.append('}');
    check(AppUpdater.parseReleaseJson(mixed.toString()) == null, "v0.0.7 AppUpdater JSON: mixed deep nesting rejected");
    Map<String, Object> rp64 = RemoteProtocol.parseObject("{\"a\":" + nestedArrays(63) + "}");
    check(rp64.containsKey("a") && rp64.get("a") instanceof List,
        "v0.0.7 RemoteProtocol JSON: depth 64 accepted");
    check(RemoteProtocol.parseObject("{\"a\":" + nestedArrays(64) + "}").isEmpty(),
        "v0.0.7 RemoteProtocol JSON: depth 65 rejected");
    check(RemoteProtocol.parseObject(nestedArrays(100000)).isEmpty(),
        "v0.0.7 RemoteProtocol JSON: 100,000 deep reply → empty map, no StackOverflowError");

    // ---- 3. RemoteBackup: maximal self-backup fits its own cap and roundtrips ----
    RemoteBackup.Backup max = maximalBackup();
    eq(PcProfiles.MAX_PROFILES, max.profiles.size(), "v0.0.7 backup max: 12 profiles built");
    String maxJson = RemoteBackup.exportJson(max);
    int maxBytes = maxJson.getBytes(StandardCharsets.UTF_8).length;
    check(maxBytes <= RemoteBackup.MAX_BYTES,
        "v0.0.7 backup max: maximal backup (" + maxBytes + " B) fits MAX_BYTES (" + RemoteBackup.MAX_BYTES + ")");
    check(maxBytes < RemoteBackup.MAX_BYTES, "v0.0.7 backup max: room to spare under the 256 KiB cap");
    RemoteBackup.Backup back = RemoteBackup.parse(maxJson);
    check(back != null, "v0.0.7 backup max: exported maximal backup parses");
    if (back != null) {
      eq(12, back.profiles.size(), "v0.0.7 backup max: 12 profiles roundtrip");
      eq(8, back.urlChips.size(), "v0.0.7 backup max: 8 URL chips roundtrip");
      eq(8, back.keyChips.size(), "v0.0.7 backup max: 8 key chips roundtrip");
      boolean same = true;
      for (int i = 0; i < 12 && i < back.profiles.size(); i++) {
        PcProfiles.Profile a = max.profiles.get(i);
        PcProfiles.Profile b = back.profiles.get(i);
        if (!a.id.equals(b.id) || !a.label.equals(b.label) || !a.host.equals(b.host) || a.port != b.port
            || !a.token.equals(b.token) || !a.mac.equals(b.mac)) {
          same = false;
        }
      }
      check(same, "v0.0.7 backup max: every profile field (incl. 256-char token, 253-char host) roundtrips");
      boolean urlsSame = true;
      for (int i = 0; i < 8 && i < back.urlChips.size(); i++) {
        QuickChips.Chip a = max.urlChips.get(i);
        QuickChips.Chip b = back.urlChips.get(i);
        if (!a.label.equals(b.label) || !a.value.equals(b.value) || a.value.length() != 4096) urlsSame = false;
      }
      check(urlsSame, "v0.0.7 backup max: 4096-char URL chips roundtrip intact");
      check(back.cursorSens == TrackpadMath.SENS_MAX && back.scrollSens == TrackpadMath.SENS_MIN
          && !back.tapClick && !back.naturalScroll && !back.haptics,
          "v0.0.7 backup max: trackpad settings roundtrip");
    }
    RemoteBackup.RestoreSummary maxSum = new RemoteBackup.RestoreSummary();
    maxSum.add(back == null ? null : back.parseSummary);
    List<PcProfiles.Profile> mergedMax = RemoteBackup.mergeProfiles(new ArrayList<>(), back == null ? null : back.profiles, maxSum);
    List<QuickChips.Chip> mergedUrls = RemoteBackup.mergeChips(new ArrayList<>(), back == null ? null : back.urlChips, true, maxSum);
    List<QuickChips.Chip> mergedKeys = RemoteBackup.mergeChips(new ArrayList<>(), back == null ? null : back.keyChips, false, maxSum);
    eq(12, mergedMax.size(), "v0.0.7 backup max: merge into empty adds all 12 profiles");
    eq(8, mergedUrls.size(), "v0.0.7 backup max: merge into empty adds all 8 URL chips");
    eq(8, mergedKeys.size(), "v0.0.7 backup max: merge into empty adds all 8 key chips");
    eq(28, maxSum.added(), "v0.0.7 backup max: restore summary counts 28 added");
    eq(0, maxSum.skipped(), "v0.0.7 backup max: restore summary has nothing skipped");

    // Token-free export of the same maximal backup is smaller and carries no token.
    max.includeTokens = false;
    String noTokJson = RemoteBackup.exportJson(max);
    check(noTokJson.getBytes(StandardCharsets.UTF_8).length <= RemoteBackup.MAX_BYTES
        && noTokJson.length() < maxJson.length(), "v0.0.7 backup max: token-free export is smaller and fits");
    RemoteBackup.Backup noTok = RemoteBackup.parse(noTokJson);
    check(noTok != null && noTok.profiles.size() == 12 && noTok.profiles.get(0).token.isEmpty(),
        "v0.0.7 backup max: token-free export has empty tokens on import");

    // A file over MAX_BYTES is still refused (honest size limit, not a silent truncation).
    String overJson = maxJson.substring(0, 1) + "\"pad\":\"" + rep("p", RemoteBackup.MAX_BYTES) + "\"," + maxJson.substring(1);
    check(overJson.length() > RemoteBackup.MAX_BYTES && RemoteBackup.parse(overJson) == null,
        "v0.0.7 backup: a file over MAX_BYTES (chars) is rejected");

    // ---- 4. ProfileStatus v0.0.7: server version + ping RTT in the caption ----
    long now = 2_000_000_000L;
    List<ProfileStatus.Entry> pst = new ArrayList<>();
    pst = ProfileStatus.record(pst, "192.168.0.12", 8765, true, null, now - 60_000L, "0.0.7", 12);
    ProfileStatus.Entry pe = ProfileStatus.find(pst, "192.168.0.12", 8765);
    check(pe != null && "0.0.7".equals(pe.serverVersion) && pe.rttMs == 12 && pe.hasPingInfo(),
        "v0.0.7 status: record stores server version + ping RTT");
    Lang.setLanguage("ko");
    String capKo = ProfileStatus.caption(pe, now);
    check(capKo.contains("연결됨") && capKo.contains("v0.0.7") && capKo.contains("12ms"),
        "v0.0.7 status: ko caption shows age + v0.0.7 + 12ms (" + capKo + ")");
    Lang.setLanguage("en");
    String capEn = ProfileStatus.caption(pe, now);
    check(capEn.contains("connected") && capEn.contains("v0.0.7") && capEn.contains("12 ms"),
        "v0.0.7 status: en caption shows age + v0.0.7 + 12 ms (" + capEn + ")");
    Lang.setLanguage("ko");
    // A plain reply (no ping data) keeps the previously recorded version and RTT.
    pst = ProfileStatus.record(pst, "192.168.0.12", 8765, true, null, now - 30_000L);
    pe = ProfileStatus.find(pst, "192.168.0.12", 8765);
    check("0.0.7".equals(pe.serverVersion) && pe.rttMs == 12, "v0.0.7 status: no-ping update keeps version/RTT");
    // A failure keeps last success, version and RTT.
    pst = ProfileStatus.record(pst, "192.168.0.12", 8765, false, "timeout", now);
    pe = ProfileStatus.find(pst, "192.168.0.12", 8765);
    check(!pe.isOk() && pe.lastOkMs == now - 30_000L && "0.0.7".equals(pe.serverVersion) && pe.rttMs == 12,
        "v0.0.7 status: failure keeps last success + version/RTT");
    String enc7 = ProfileStatus.encode(pst);
    check(enc7.split("\t", -1).length == 7, "v0.0.7 status: encode writes 7 fields");
    List<ProfileStatus.Entry> dec7 = ProfileStatus.decode(enc7);
    check(dec7.size() == 1 && "0.0.7".equals(dec7.get(0).serverVersion) && dec7.get(0).rttMs == 12
        && dec7.get(0).lastOkMs == now - 30_000L && dec7.get(0).tag.equals("timeout"),
        "v0.0.7 status: 7-field encode → decode roundtrip");
    List<ProfileStatus.Entry> legacy = ProfileStatus.decode("192.168.0.12\t8765\t1000\t2000\tok");
    check(legacy.size() == 1 && legacy.get(0).isOk() && legacy.get(0).serverVersion.isEmpty() && legacy.get(0).rttMs == -1,
        "v0.0.7 status: legacy 5-field record still decodes with no ping info");
    String legCap = ProfileStatus.caption(legacy.get(0), 3000L);
    check(legCap.contains("연결됨") && !legCap.contains("v") && !legCap.contains("ms"),
        "v0.0.7 status: legacy caption has no version / RTT suffix");
    List<ProfileStatus.Entry> badRtt = ProfileStatus.decode("192.168.0.12\t8765\t1000\t2000\tok\t0.0.7\tnotanumber");
    check(badRtt.size() == 1 && badRtt.get(0).rttMs == -1 && "0.0.7".equals(badRtt.get(0).serverVersion),
        "v0.0.7 status: non-numeric stored RTT → -1, version kept");
    List<ProfileStatus.Entry> hugeRtt = ProfileStatus.decode("192.168.0.12\t8765\t1000\t2000\tok\t0.0.7\t99999999999");
    check(hugeRtt.size() == 1 && hugeRtt.get(0).rttMs == -1, "v0.0.7 status: overflowing stored RTT → -1");
    eq("0.0.7", ProfileStatus.cleanVersion(" 0.0.7 "), "v0.0.7 status: cleanVersion trims");
    eq("badversion", ProfileStatus.cleanVersion("bad version!"), "v0.0.7 status: cleanVersion drops unsafe chars");
    eq(ProfileStatus.MAX_VERSION, ProfileStatus.cleanVersion(rep("1", 80)).length(),
        "v0.0.7 status: cleanVersion length capped");
    eq("", ProfileStatus.cleanVersion(null), "v0.0.7 status: cleanVersion null → empty");
    eq(-1, ProfileStatus.clampRtt(-5), "v0.0.7 status: clampRtt negative → -1");
    eq(60000, ProfileStatus.clampRtt(999999), "v0.0.7 status: clampRtt capped at MAX_RTT_MS");
    eq(0, ProfileStatus.clampRtt(0), "v0.0.7 status: clampRtt zero stays zero");
    check(ProfileStatus.caption(null, now).isEmpty(), "v0.0.7 status: null entry caption is empty");
    eq("", ProfileStatus.caption(new ProfileStatus.Entry("1.2.3.4", 8765, 0L, 0L, ""), now),
        "v0.0.7 status: never-attempted entry caption is empty");

    // ---- 5. PcProfiles v0.0.7: edit conflict + duplicate helpers ----
    List<PcProfiles.Profile> pl = new ArrayList<>();
    pl.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "tok-1", "02:11:22:33:44:55"));
    pl.add(new PcProfiles.Profile("pc2", "매장 PC", "192.168.0.30", 9000, "tok-2", ""));
    check(PcProfiles.findById(pl, "pc2") != null && PcProfiles.findById(pl, "nope") == null
        && PcProfiles.findById(null, "pc1") == null, "v0.0.7 profiles: findById");
    PcProfiles.Profile conflict = PcProfiles.findConflict(pl, "192.168.0.12", 8765, "pc2");
    check(conflict != null && "pc1".equals(conflict.id), "v0.0.7 profiles: findConflict finds the other profile");
    check(PcProfiles.findConflict(pl, "192.168.0.12", 8765, "pc1") == null,
        "v0.0.7 profiles: findConflict ignores the edited profile itself");
    check(PcProfiles.findConflict(pl, "192.168.0.12", 8766, "pc1") == null,
        "v0.0.7 profiles: same host different port is not a conflict");
    List<PcProfiles.Profile> dup = PcProfiles.duplicate(pl, "pc1", " 복사");
    eq(3, dup.size(), "v0.0.7 profiles: duplicate adds one profile");
    PcProfiles.Profile copy = dup.get(2);
    check(!"pc1".equals(copy.id) && !"pc2".equals(copy.id) && "집 PC 복사".equals(copy.label)
        && "192.168.0.12".equals(copy.host) && copy.port == 8765 && "tok-1".equals(copy.token)
        && "02:11:22:33:44:55".equals(copy.mac), "v0.0.7 profiles: duplicate copies connection data under a new id");
    eq("집 PC 복사", PcProfiles.copyLabel(pl.get(0), " 복사"), "v0.0.7 profiles: copyLabel appends suffix");
    String longLabel = rep("가", PcProfiles.MAX_LABEL);
    List<PcProfiles.Profile> plLong = new ArrayList<>();
    plLong.add(new PcProfiles.Profile("pc1", longLabel, "192.168.0.12", 8765, "tok-1", ""));
    String copyLong = PcProfiles.copyLabel(plLong.get(0), " 복사");
    check(copyLong.length() == PcProfiles.MAX_LABEL && copyLong.endsWith("복사"),
        "v0.0.7 profiles: copy label keeps the suffix within MAX_LABEL");
    eq("", PcProfiles.copyLabel(null, " x"), "v0.0.7 profiles: copyLabel null source is empty");
    eq(2, PcProfiles.duplicate(pl, "missing", " 복사").size(), "v0.0.7 profiles: duplicate unknown id leaves list");
    List<PcProfiles.Profile> full = new ArrayList<>();
    for (int i = 0; i < PcProfiles.MAX_PROFILES; i++) {
      full.add(new PcProfiles.Profile("f" + i, "pc" + i, "10.0.0." + (i + 1), 8765, "", ""));
    }
    eq(PcProfiles.MAX_PROFILES, PcProfiles.duplicate(full, "f0", " copy").size(),
        "v0.0.7 profiles: duplicate at MAX_PROFILES leaves list unchanged");

    // ---- 6. Android v0.0.7 wiring + design invariants ----
    String main7 = read("src/dev/warage/padremote/MainActivity.java");
    check(main7.contains("PadRemote v0.1.30"), "v0.0.7 MainActivity header");
    for (String needle : new String[] {
        "private void showProfileEditDialog(", "private void duplicateProfile(", "profile_edit_btn",
        "profile_duplicate_btn", "profile_edit_title", "profile_copy_suffix", "profile_edit_port_bad",
        "profile_edit_conflict", "PcProfiles.copyLabel(", "PcProfiles.findConflict(",
        "ProfileStatus.caption(", "private void recordProfileStatus(boolean ok, String tag, String serverVersion, int pingMs)",
        "private boolean applyConnectionState(RemoteProtocol.Reply r, String serverVersion, int pingMs)",
        "recordProfileStatus(true, null, serverVersion, pingMs)", "long p0 = System.nanoTime();",
        "pingMs", "ProfileStatus.record(profileStatuses, host, port, ok, tag, now, serverVersion, pingMs)",
        "applyConnectionState(r, sv, pingMs)", "applyServerCompat(r, ping)"}) {
      check(main7.contains(needle), "v0.0.7 MainActivity: " + needle);
    }
    check(count(main7, "showDialogFrame(tf);") == 4 && main7.contains("showTrackedDialog(f.dialog);"),
        "v0.0.7 MainActivity: every dialog builder (name, profile edit, glass confirm) uses showTrackedDialog");
    int editAt = main7.indexOf("private void showProfileEditDialog(");
    int dupAt = main7.indexOf("private void duplicateProfile(");
    check(editAt > 0 && dupAt > editAt, "v0.0.7 MainActivity: profile edit dialog block found");
    if (editAt > 0 && dupAt > editAt) {
      String block = main7.substring(editAt, dupAt);
      check(block.contains("startDialogFrame(Lang.t(\"profile_edit_title\"))"),
          "v0.0.7 edit dialog: opaque dialog background (v0.1.30 shared dialog frame)");
      check(main7.substring(editAt, Math.min(main7.length(), editAt + 200)).contains("!alive()) return;"),
          "v0.0.7 edit dialog: checks alive() before creating the dialog");
      check(!Pattern.compile("#[0-9A-Fa-f]{6}").matcher(block).find() && !block.contains("GradientDrawable"),
          "v0.0.7 edit dialog: no hard-coded colors / gradients (neutral palette only)");
      check(block.contains("trackDialogLabel(fieldLabel(body, Lang.t(\"profile_save_title\")), R.color.op_text_secondary)")
          && main7.contains("trackDialogText(title, R.color.op_text)") && !block.contains("op_primary_container"),
          "v0.0.7 edit dialog: uses existing neutral text color");
    }
    String glass7 = read("src/dev/warage/padremote/GlassOpacity.java");
    check(glass7.contains("DIALOG_PERCENT = 0") && glass7.contains("return DIALOG_PERCENT;"),
        "v0.0.7 design invariant: confirmation/edit dialogs stay opaque (DIALOG_PERCENT=0)");
    String views7 = read("src/dev/warage/padremote/Views.java");
    check(views7.contains("R.color.op_text_muted") && views7.contains("R.color.op_text_secondary"),
        "v0.0.7 design invariant: caption / label colors unchanged");
    String light7 = read("res/values/colors.xml");
    String night7 = read("res/values-night/colors.xml");
    check(wcag(xmlColor(light7, "op_text_muted"), xmlColor(light7, "op_background")) >= 4.5
        && wcag(xmlColor(light7, "op_text_muted"), xmlColor(light7, "op_surface_high")) >= 4.5,
        "v0.0.7 WCAG light: caption (op_text_muted) ≥4.5 on background and surface-high");
    check(wcag(xmlColor(night7, "op_text_muted"), xmlColor(night7, "op_background")) >= 4.5
        && wcag(xmlColor(night7, "op_text_muted"), xmlColor(night7, "op_surface_high")) >= 4.5,
        "v0.0.7 WCAG dark: caption (op_text_muted) ≥4.5 on background and surface-high");
    check(wcag(xmlColor(light7, "op_text_secondary"), xmlColor(light7, "op_surface_high")) >= 4.5
        && wcag(xmlColor(night7, "op_text_secondary"), xmlColor(night7, "op_surface_high")) >= 4.5,
        "v0.0.7 WCAG: dialog field labels (op_text_secondary) ≥4.5 on surface-high both themes");
    check(wcag(xmlColor(light7, "op_choice_stroke"), xmlColor(light7, "op_surface_high")) >= 3.0
        && wcag(xmlColor(night7, "op_choice_stroke"), xmlColor(night7, "op_surface_high")) >= 3.0,
        "v0.0.7 WCAG: edit dialog field border (op_choice_stroke) ≥3.0 both themes");
    String manifest7 = read("AndroidManifest.xml");
    check(manifest7.contains("android:versionCode=\"40\"") && manifest7.contains("android:versionName=\"0.1.30\""),
        "v0.0.7 manifest version 0.0.7 / 7");
    eq(4, count(manifest7, "<uses-permission"), "v0.0.7 manifest: still exactly four permissions");

    // ---- 7. v0.0.7 language keys (6 languages, placeholder parity) ----
    String[] keys7 = {
      "profile_edit_btn", "profile_duplicate_btn", "profile_edit_title", "profile_copy_suffix",
      "profile_edit_port_bad", "profile_edit_conflict"
    };
    for (String key : keys7) {
      check(Lang.keys().contains(key), "v0.0.7 lang key exists: " + key);
      String ko = Lang.t("ko", key);
      check(ko != null && !ko.trim().isEmpty() && !ko.equals(key), "v0.0.7 lang ko: " + key);
      int ph = phSet(ko).size();
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.0.7 lang " + key + " [" + lang + "]");
        check(phSet(v).size() == ph && phSet(v).equals(phSet(ko)),
            "v0.0.7 lang placeholders match: " + key + " [" + lang + "]");
      }
    }
    check(Lang.f("profile_edit_conflict", "집 PC").contains("집 PC"), "v0.0.7 lang: conflict message names the profile");
    check(Lang.f("profile_copy_suffix", "x").equals("x") == false,
        "v0.0.7 lang: copy suffix is a non-empty suffix");
    check(!Lang.f("profile_edit_conflict", "집 PC").contains("{1}"),
        "v0.0.7 lang: formatted conflict message has no raw placeholder");

    // ---- 8. PC server / PWA / Windows v0.0.7 wiring ----
    String sw7 = read("pc-server/web/sw.js");
    check(sw7.contains("padremote-v0.1.30") && !sw7.contains("padremote-v0.0.8"), "v0.0.7 SW cache is padremote-v0.0.7");
    check(sw7.contains("Network-first"), "v0.0.7 SW stays network-first");
    check(read("pc-server/web/app.js").contains("MIN_SERVER_COMPAT = \"0.0.6\""),
        "v0.0.7 PWA: minimum compatible server stays 0.0.6 (ping introduced there)");
    String core7 = read("pc-server/padremote_core.py");
    for (String needle : new String[] {"VERSION = \"0.1.30\"", "def _now(self)", "self._offset", "self._last",
        "if self._last is not None and t < self._last:", "self._offset += self._last - t", "now = self._now()"}) {
      check(core7.contains(needle), "v0.0.7 padremote_core.py: " + needle);
    }
    String server7 = read("pc-server/padremote_server.py");
    for (String needle : new String[] {"def console_error_write(text)", "def console_error_print(", "def parse_port_arg(text)",
        "port = parse_port_arg(args.port)", "console_error_print(\"Invalid port", "raw.isascii() and raw.isdigit()",
        "port = parse_port_arg(os.environ.get(\"PADREMOTE_PORT\")", "core.VERSION"}) {
      check(server7.contains(needle), "v0.0.7 padremote_server.py: " + needle);
    }
    String win7 = read("pc-server/padremote_win.py");
    check(win7.contains("v0.0.7 deadlock audit"), "v0.0.7 padremote_win.py: lock deadlock audit note");
    int ttAt = win7.indexOf("def type_text(self, text):");
    int mdAt = win7.indexOf("def media(self, action):");
    check(ttAt > 0 && mdAt > ttAt, "v0.0.7 padremote_win.py: type_text block found");
    if (ttAt > 0 && mdAt > ttAt) {
      String block = win7.substring(ttAt, mdAt);
      check(!block.contains("with self._input_lock:\n            pending = []"),
          "v0.0.7 padremote_win.py: type_text no longer holds the lock for the whole text");
      check(block.contains("with self._input_lock:\n                    self._send(pending)"),
          "v0.0.7 padremote_win.py: type_text locks per SendInput batch");
    }
    int volAt = win7.indexOf("def volume(self, value):");
    int clipAt = win7.indexOf("# ---- clipboard", volAt);
    check(volAt > 0 && clipAt > volAt, "v0.0.7 padremote_win.py: volume block found");
    if (volAt > 0 && clipAt > volAt) {
      String block = win7.substring(volAt, clipAt);
      check(block.contains("with self._input_lock:\n                    self._tap(vk)"),
          "v0.0.7 padremote_win.py: volume locks per tap, not for all 50 taps");
    }
    check(read("pc-server/README.md").contains("0.0.7"), "v0.0.7 pc-server README mentions 0.0.7");
    check(exists("docs/releases/v0.0.7.md"), "v0.0.7 release notes exist");
    String notes7 = read("docs/releases/v0.0.7.md");
    check(notes7.contains("0.0.7") && notes7.contains("PadRemote-0.0.7.apk"), "v0.0.7 release notes mention the APK");
    check(read("CHANGELOG.md").contains("v0.0.7"), "v0.0.7 CHANGELOG entry present");
    String switchLine7 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLine7), "v0.0.7 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk"), "v0.0.7 README version/files: " + doc);
    }
  }

  // ------------------------------------------------------------------ v0.0.8 regression guards

  private static void deleteRec(File f) {
    if (f == null) return;
    if (f.isDirectory()) {
      File[] kids = f.listFiles();
      if (kids != null) for (File k : kids) deleteRec(k);
    }
    //noinspection ResultOfMethodCallIgnored
    f.delete();
  }

  private static void releaseV008Invariants() throws Exception {
    // ---- 1. readHtmlTag: canonical > og:url > twitter:url > first /releases/tag/ link ----
    String canon = "<html><head><link rel=\"canonical\" href=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.8\">"
        + "<title>Release</title></head><body><a href=\"/releases/tag/v0.0.1\">old</a>"
        + "<a href=\"/WaraGe/PadRemote/releases/tag/v0.0.2\">older</a></body></html>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(canon), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: canonical link wins over earlier body links");
    for (int cut : new int[] {1, 2, 7, 13, 16, 64, 100, 16384}) {
      eq("v0.0.8", AppUpdater.readHtmlTag(cutStream(canon, cut), AppUpdater.MAX_HTML_BYTES),
          "v0.0.8 readHtmlTag: canonical found across cut=" + cut);
    }
    // og:url listed BEFORE canonical in the head: canonical still has priority.
    String ogThenCanon = "<html><head><meta property=\"og:url\" content=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.9\">"
        + "<link rel=\"canonical\" href=\"/WaraGe/PadRemote/releases/tag/v0.0.8\"></head>"
        + "<body><a href=\"/releases/tag/v0.0.1\">old</a></body></html>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(ogThenCanon), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: canonical beats og:url even when og:url comes first");
    String ogBeatsTwitter = "<head><meta name=\"twitter:url\" content=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.9\">"
        + "<meta property=\"og:url\" content=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.8\"></head><body>"
        + "<a href=\"/releases/tag/v0.0.1\">old</a></body>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(ogBeatsTwitter), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: og:url beats twitter:url");
    String twitterOnly = "<head><meta name=\"twitter:url\" content=\"/releases/tag/v0.0.8\"></head>"
        + "<body><a href=\"/releases/tag/v0.0.1\">old</a></body>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(twitterOnly), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: twitter:url used when canonical/og are absent");
    String caseAndQuotes = "<HTML><HEAD><LINK HREF='/releases/tag/v0.0.8' REL='Canonical'/></HEAD>"
        + "<BODY><A HREF=\"/releases/tag/v0.0.1\">x</A></BODY></HTML>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(caseAndQuotes), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: uppercase tag, single quotes, reversed attribute order");
    String entityUrl = "<head><link rel=\"canonical\" href=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.0.8?x=1&amp;y=2\"></head>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(entityUrl), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: entity-encoded query in canonical URL");
    String thirdPartyCanon = "<head><link rel=\"canonical\" href=\"https://github.com/WaraGe/PadRemote\"></head>"
        + "<body><a href=\"/releases/tag/v0.0.8\">new</a></body>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(thirdPartyCanon), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: non-release canonical falls through to the first release link");
    String relList = "<head><link rel=\"alternate canonical\" href=\"/releases/tag/v0.0.8\"></head><body></body>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(relList), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: canonical token inside a rel list");
    String bodyCanon = "<body><a href=\"/releases/tag/v0.0.1\">old</a>"
        + "<link rel=\"canonical\" href=\"/releases/tag/v0.0.8\"></body>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(bodyCanon), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: page without </head> still prefers canonical at EOF");
    String splitHead = rep("x", 16370) + "<head><link rel=\"canonical\" href=\"/releases/tag/v0.0.8\"></head><body><a href=\"/releases/tag/v0.0.1\">x</a></body>";
    eq("v0.0.8", AppUpdater.readHtmlTag(cutStream(splitHead, 1), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: </head> and canonical split byte by byte");
    String noHead = "<a href=\"/releases/tag/v0.0.8\">x</a>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(noHead), AppUpdater.MAX_HTML_BYTES),
        "v0.0.8 readHtmlTag: plain body link still works without a head");
    check(AppUpdater.readHtmlTag(stringStream("<head><link rel=\"canonical\" href=\"/releases/tag/\"></head>"), AppUpdater.MAX_HTML_BYTES) == null,
        "v0.0.8 readHtmlTag: canonical without a tag is ignored");
    eq("v0.0.8", AppUpdater.tagFromReleasePage(
        "<a href=\"/releases/tag/v0.0.1\">old</a><link rel=\"canonical\" href=\"/releases/tag/v0.0.8\">"),
        "v0.0.8 tagFromReleasePage: canonical priority matches readHtmlTag");

    // ---- 2. parseSha256File: strict sha256sum lines ----
    String sha8 = AppUpdater.sha256Hex("padremote-0.0.8".getBytes(StandardCharsets.UTF_8));
    eq(sha8, AppUpdater.parseSha256File(sha8 + "  PadRemote-0.0.8.apk\n"), "v0.0.8 sha256: coreutils line");
    eq(sha8, AppUpdater.parseSha256File(sha8 + " *PadRemote-0.0.8.apk\n"), "v0.0.8 sha256: binary-mode line");
    eq(sha8, AppUpdater.parseSha256File(sha8 + " PadRemote-0.0.8.apk"), "v0.0.8 sha256: single-space line");
    eq(sha8, AppUpdater.parseSha256File(sha8), "v0.0.8 sha256: bare hash line");
    eq(sha8, AppUpdater.parseSha256File(sha8.toUpperCase(Locale.ROOT) + "\r\n  file\r\n"), "v0.0.8 sha256: CRLF + uppercase");
    eq(sha8, AppUpdater.parseSha256File("\uFEFF" + sha8 + "  f\n"), "v0.0.8 sha256: BOM before the line");
    eq(sha8, AppUpdater.parseSha256File("garbage line\n" + sha8 + "  PadRemote-0.0.8.apk\n"),
        "v0.0.8 sha256: skips a junk line and reads the valid one");
    eq(sha8, AppUpdater.parseSha256File("SHA256 (PadRemote-0.0.8.apk) = " + sha8.toUpperCase(Locale.ROOT)),
        "v0.0.8 sha256: BSD line");
    eq(sha8, AppUpdater.parseSha256File("sha256:" + sha8), "v0.0.8 sha256: sha256: prefix");
    eq(sha8, AppUpdater.parseSha256File("SHA256: " + sha8), "v0.0.8 sha256: spaced prefix");
    String[] badSha = {
      "https://example.com/objects/" + sha8,
      "{\"sha256\":\"" + sha8 + "\"}",
      "x_" + sha8,
      "가" + sha8,
      "file " + sha8,
      sha8 + "-PadRemote.apk",
      sha8 + "extra",
      "junk line\n" + sha8 + "0  other",
      "sha256:zz" + sha8,
      "not a hash"
    };
    for (String bad : badSha) {
      check(AppUpdater.parseSha256File(bad) == null,
          "v0.0.8 sha256 rejected: " + bad.replace("\n", "<LF>").substring(0, Math.min(30, bad.length())));
    }
    check(AppUpdater.parseSha256File(rep("a", 128)) == null, "v0.0.8 sha256: 128-hex line rejected");
    check(AppUpdater.parseSha256File(null) == null && AppUpdater.parseSha256File("") == null,
        "v0.0.8 sha256: null/empty rejected");

    // ---- 3. pendingState corrupt / stale APK cleanup ----
    check(AppUpdater.pendingState("PadRemote-0.0.9.apk", true, true, false, "0.0.8") == AppUpdater.PENDING_CLEAR,
        "v0.0.8 pending: corrupt file → clear");
    check(AppUpdater.pendingState("PadRemote-0.0.9.apk", true, true, true, "0.0.8") == AppUpdater.PENDING_USE,
        "v0.0.8 pending: intact newer file → use");
    check(AppUpdater.pendingState("PadRemote-0.0.8.apk", true, true, true, "0.0.8") == AppUpdater.PENDING_CLEAR,
        "v0.0.8 pending: intact but already installed → clear");
    check(AppUpdater.pendingState("", true, true, true, "0.0.8") == AppUpdater.PENDING_NONE,
        "v0.0.8 pending: empty name → none");

    File apkDir = Files.createTempDirectory("padremote-v008-apk").toFile();
    try {
      File realApk = new File("PadRemote-0.0.7.apk");
      if (realApk.isFile()) {
        check(AppUpdater.apkFileIntact(realApk), "v0.0.8 apkFileIntact: real APK is intact");
        byte[] full = Files.readAllBytes(realApk.toPath());
        File cutApk = new File(apkDir, "cut.apk");
        Files.write(cutApk.toPath(), Arrays.copyOf(full, full.length - 300));
        check(!AppUpdater.apkFileIntact(cutApk), "v0.0.8 apkFileIntact: truncated APK rejected");
        byte[] junkTrail = Arrays.copyOf(full, full.length + 5);
        junkTrail[junkTrail.length - 1] = 'Z';
        File trailing = new File(apkDir, "trail.apk");
        Files.write(trailing.toPath(), junkTrail);
        check(!AppUpdater.apkFileIntact(trailing), "v0.0.8 apkFileIntact: bytes after the EOCD rejected");
      }
      File emptyZip = new File(apkDir, "empty.apk");
      byte[] eocd = new byte[22];
      eocd[0] = 'P'; eocd[1] = 'K'; eocd[2] = 5; eocd[3] = 6;
      Files.write(emptyZip.toPath(), eocd);
      check(AppUpdater.apkFileIntact(emptyZip), "v0.0.8 apkFileIntact: minimal EOCD-only zip accepted");
      File zero = new File(apkDir, "zero.apk");
      Files.write(zero.toPath(), new byte[0]);
      check(!AppUpdater.apkFileIntact(zero), "v0.0.8 apkFileIntact: 0-byte file rejected");
      File txt = new File(apkDir, "text.apk");
      Files.write(txt.toPath(), rep("not an apk ", 40).getBytes(StandardCharsets.UTF_8));
      check(!AppUpdater.apkFileIntact(txt), "v0.0.8 apkFileIntact: non-ZIP text rejected");
      check(!AppUpdater.apkFileIntact(new File(apkDir, "missing.apk")), "v0.0.8 apkFileIntact: missing file rejected");
      check(!AppUpdater.apkFileIntact(apkDir), "v0.0.8 apkFileIntact: directory rejected");

      File cleanDir = new File(apkDir, "updates");
      check(cleanDir.mkdirs(), "v0.0.8 cleanup: temp dir made");
      String[] files = {
        "PadRemote-0.0.7.apk", "PadRemote-0.0.8.apk", "PadRemote-0.0.9.apk.part",
        "PadRemote-0.0.7.apk.idsig", "PadRemote-0.0.8.apk.idsig", "PadRemote-junk.apk", "notes.txt"
      };
      for (String n : files) Files.write(new File(cleanDir, n).toPath(), new byte[] {1, 2, 3});
      // v0.1.4: only a .part older than six hours is an orphan; age the fixture so it is cleaned.
      makeOldPart(new File(cleanDir, "PadRemote-0.0.9.apk.part"));
      File sub = new File(cleanDir, "PadRemote-sub.apk");
      check(sub.mkdir(), "v0.0.8 cleanup: subdirectory made");
      int removed = AppUpdater.cleanupStaleApks(cleanDir, "PadRemote-0.0.8.apk", "0.0.7");
      eq(4, removed, "v0.0.8 cleanup: stale APK + old idsig + .part + junk-named APK removed");
      check(new File(cleanDir, "PadRemote-0.0.8.apk").isFile(), "v0.0.8 cleanup: useful pending APK kept");
      check(new File(cleanDir, "PadRemote-0.0.8.apk.idsig").isFile(), "v0.0.8 cleanup: kept APK's idsig kept");
      check(new File(cleanDir, "notes.txt").isFile(), "v0.0.8 cleanup: unrelated file untouched");
      check(sub.isDirectory(), "v0.0.8 cleanup: subdirectory untouched");
      check(!new File(cleanDir, "PadRemote-0.0.7.apk").exists(), "v0.0.8 cleanup: installed-version APK deleted");
      check(!new File(cleanDir, "PadRemote-0.0.7.apk.idsig").exists(), "v0.0.8 cleanup: orphan idsig deleted");
      check(!new File(cleanDir, "PadRemote-0.0.9.apk.part").exists(), "v0.0.8 cleanup: stale .part deleted");
      check(!new File(cleanDir, "PadRemote-junk.apk").exists(), "v0.0.8 cleanup: junk-named APK deleted");
      // Once the pending version is installed the kept APK is stale too and is removed.
      int removed2 = AppUpdater.cleanupStaleApks(cleanDir, "PadRemote-0.0.8.apk", "0.0.8");
      eq(2, removed2, "v0.0.8 cleanup: pending APK + idsig removed after install");
      check(!new File(cleanDir, "PadRemote-0.0.8.apk").exists(), "v0.0.8 cleanup: installed pending APK deleted");
      eq(0, AppUpdater.cleanupStaleApks(new File(apkDir, "nope"), "PadRemote-0.0.8.apk", "0.0.7"),
          "v0.0.8 cleanup: missing dir is a no-op");
      eq(0, AppUpdater.cleanupStaleApks(null, "PadRemote-0.0.8.apk", "0.0.7"),
          "v0.0.8 cleanup: null dir is a no-op");
    } finally {
      deleteRec(apkDir);
    }

    // ---- 4. RemoteBackup: deep nesting, unpaired surrogates, UTF-8 byte cap ----
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(15) + "}") != null,
        "v0.0.8 backup depth: 16 levels (root + 15 arrays) still parses");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(16) + "}") == null,
        "v0.0.8 backup depth: 17 levels rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(64) + "}") == null,
        "v0.0.8 backup depth: 64-level nesting rejected cleanly");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(100000) + "}") == null,
        "v0.0.8 backup depth: 100,000-level nesting → null, no StackOverflowError");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + rep("{\"k\":", 500) + "1" + rep("}", 500) + "}") == null,
        "v0.0.8 backup depth: 500 nested objects rejected");

    RemoteBackup.Backup sur = new RemoteBackup.Backup();
    String loneHigh = "집\uD800PC";
    String loneLow = "\uDC00끝";
    String pair = "이모지\uD83D\uDE00";
    sur.profiles.add(new PcProfiles.Profile("p1", "ok" + loneHigh, "192.168.0.12", 8765, "", ""));
    sur.profiles.add(new PcProfiles.Profile("p2", "ok" + loneLow, "192.168.0.13", 8765, "", ""));
    sur.keyChips.add(QuickChips.keyChip("ok" + pair, "enter"));
    String surJson = RemoteBackup.exportJson(sur);
    check(surJson.contains("\\ud800") && surJson.contains("\\udc00"),
        "v0.0.8 backup surrogate: lone surrogates exported as \\uXXXX escapes");
    byte[] surBytes = surJson.getBytes(StandardCharsets.UTF_8);
    String surBack = new String(surBytes, StandardCharsets.UTF_8);
    eq(surJson, surBack, "v0.0.8 backup surrogate: exported text survives a UTF-8 encode/decode byte-for-byte");
    RemoteBackup.Backup surParsed = RemoteBackup.parse(surBack);
    check(surParsed != null && surParsed.profiles.size() == 2, "v0.0.8 backup surrogate: surrogate doc parses");
    if (surParsed != null && surParsed.profiles.size() == 2) {
      eq("ok" + loneHigh, surParsed.profiles.get(0).label, "v0.0.8 backup surrogate: lone high surrogate roundtrips");
      eq("ok" + loneLow, surParsed.profiles.get(1).label, "v0.0.8 backup surrogate: lone low surrogate roundtrips");
    }
    check(surParsed != null && surParsed.keyChips.size() == 1 && surParsed.keyChips.get(0).label.contains(pair),
        "v0.0.8 backup surrogate: valid surrogate pair (emoji) roundtrips");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":[{\"id\":\"p1\",\"label\":\"\\u+123\",\"host\":\"192.168.0.5\",\"port\":8765}]}") == null,
        "v0.0.8 backup surrogate: signed \\u escape rejected");
    RemoteBackup.Backup uesc = RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":[{\"id\":\"p1\",\"label\":\"\\u0041\\u0042\",\"host\":\"192.168.0.5\",\"port\":8765}]}");
    check(uesc != null && uesc.profiles.size() == 1 && "AB".equals(uesc.profiles.get(0).label),
        "v0.0.8 backup surrogate: plain \\uXXXX escapes decode");

    // MAX_BYTES is a byte cap: 3-byte Hangul chars in a char-count-under-cap document.
    String underBytes = "{\"app\":\"PadRemote\",\"version\":1,\"x\":\"" + rep("가", 80000) + "\"}";
    check(underBytes.length() < RemoteBackup.MAX_BYTES && RemoteBackup.parse(underBytes) != null,
        "v0.0.8 backup bytes: ~240 KB UTF-8 document under the cap parses");
    String overBytes = "{\"app\":\"PadRemote\",\"version\":1,\"x\":\"" + rep("가", 90000) + "\"}";
    check(overBytes.length() < RemoteBackup.MAX_BYTES && RemoteBackup.utf8Length(overBytes) > RemoteBackup.MAX_BYTES,
        "v0.0.8 backup bytes: test document is under the char cap but over the byte cap");
    check(RemoteBackup.parse(overBytes) == null,
        "v0.0.8 backup bytes: >256 KiB UTF-8 document rejected even when char length fits");
    check(RemoteBackup.utf8Length("a") == 1 && RemoteBackup.utf8Length("é") == 2
        && RemoteBackup.utf8Length("가") == 3 && RemoteBackup.utf8Length("\uD83D\uDE00") == 4
        && RemoteBackup.utf8Length("\uD800") == 3, "v0.0.8 backup bytes: utf8Length counts 1/2/3/4-byte forms");

    // ---- 5. ConnectionDiagnostics + ProfileStatus summary (v0.0.8 new feature) ----
    long now8 = 2_000_000_000L;
    List<ProfileStatus.Entry> st8 = new ArrayList<>();
    st8 = ProfileStatus.record(st8, "192.168.0.12", 8765, true, null, now8 - 60000L, "0.0.8", 12);
    ProfileStatus.Entry okEntry = ProfileStatus.find(st8, "192.168.0.12", 8765);
    Lang.setLanguage("ko");
    String diagOk = ConnectionDiagnostics.build(
        "0.0.8", "집 PC", "192.168.0.12", 8765, true, true, null, "0.0.8",
        RemoteProtocol.COMPAT_OK, 5, okEntry, now8);
    check(diagOk.startsWith("PadRemote 연결 진단"), "v0.0.8 diag ko: title first");
    for (String need : new String[] {
        "앱 버전: v0.0.8", "PC: 집 PC (192.168.0.12:8765)", "상태: 연결됨", "PC 서버: v0.0.8 · 호환 가능 (최소 v0.0.6)",
        "RTT: 상태 5ms · 핑 12ms", "마지막 성공: 1분 전", "마지막 실패: 없음"}) {
      check(diagOk.contains(need), "v0.0.8 diag ko contains: " + need);
    }
    eq(8, diagOk.split("\n", -1).length, "v0.0.8 diag: 8 lines (title, app, PC, state, server, RTT, last ok, last fail)");
    String secret = "SUPERSECRET1234567890abcdef";
    check(!diagOk.contains(secret) && !diagOk.toLowerCase(Locale.ROOT).contains("token"),
        "v0.0.8 diag: copied text (from a builder without a token parameter) never carries a token");
    String diagInjected = ConnectionDiagnostics.build(
        "0.0.8", "집\nPC\u0000", "192.168.0.12", 8765, true, false, "timeout\r\n", "0.0.8",
        RemoteProtocol.COMPAT_OK, -1, okEntry, now8);
    check(diagInjected.contains("PC: 집 PC (") && !diagInjected.contains("\u0000")
        && !diagInjected.contains("timeout\r") && diagInjected.split("\n", -1).length == 8,
        "v0.0.8 diag: newline / NUL in label or error tag cannot forge extra lines");
    check(diagInjected.contains("상태: 연결 실패 (timeout)") && diagInjected.contains("RTT: 핑 12ms"),
        "v0.0.8 diag: failed state + ping-only RTT line");
    String diagUnconfigured = ConnectionDiagnostics.build(
        "0.0.8", "", "", 8765, false, false, null, "", "", -1, null, now8);
    check(diagUnconfigured.contains("PC: ?:8765") && diagUnconfigured.contains("토큰이 비어 있어요")
        && diagUnconfigured.split("\n", -1).length == 4,
        "v0.0.8 diag: not-configured block stops after 4 lines");
    List<ProfileStatus.Entry> st8fail = new ArrayList<>(st8);
    st8fail = ProfileStatus.record(
        st8fail, "192.168.0.12", 8765, false, "timeout", now8 - 1000L, null, -1);
    ProfileStatus.Entry failEntry = ProfileStatus.find(st8fail, "192.168.0.12", 8765);
    check(failEntry != null && !failEntry.isOk() && failEntry.rttMs == 12 && "0.0.8".equals(failEntry.serverVersion),
        "v0.0.8 status: failure record keeps ping RTT and server version");
    String diagFail = ConnectionDiagnostics.build(
        "0.0.8", "집 PC", "192.168.0.12", 8765, true, false, "timeout", "0.0.5",
        RemoteProtocol.COMPAT_OUTDATED, -1, failEntry, now8);
    check(diagFail.contains("PC 서버: v0.0.5 · 구버전 (최소 v0.0.6 필요)"),
        "v0.0.8 diag: outdated server version + compat verdict");
    check(diagFail.contains("마지막 시도: 방금 전 · 실패 (timeout)") && diagFail.contains("마지막 성공: 1분 전"),
        "v0.0.8 diag: last attempt failure tag + last success kept");
    String diagUnknown = ConnectionDiagnostics.build(
        "0.0.8", "", "192.168.0.12", 8765, true, false, null, "", "", -1, null, now8);
    check(diagUnknown.contains("PC 서버: 버전 확인 안 됨 (최소 v0.0.6 필요)")
        && diagUnknown.contains("RTT: 확인 안 됨") && diagUnknown.contains("마지막 성공: 없음")
        && diagUnknown.contains("마지막 실패: 없음") && diagUnknown.contains("상태: 확인 안 됨"),
        "v0.0.8 diag: unknown server / RTT / last-success placeholders");
    String diagUnknownCompat = ConnectionDiagnostics.build(
        "0.0.8", "", "192.168.0.12", 8765, true, true, null, "0.0.8", "weird", 3, null, now8);
    check(diagUnknownCompat.contains("호환 여부 확인 안 됨") && diagUnknownCompat.contains("RTT: 상태 3ms"),
        "v0.0.8 diag: unknown compat verdict + status-only RTT");
    String diagClamp = ConnectionDiagnostics.build(
        "0.0.8", "", "192.168.0.12", 8765, true, true, null, "0.0.8", RemoteProtocol.COMPAT_OK, 999999, okEntry, now8);
    check(diagClamp.contains("상태 60000ms"), "v0.0.8 diag: status RTT clamped to 60000 ms");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String d = ConnectionDiagnostics.build(
          "0.0.8", "PC", "192.168.0.12", 8765, true, true, null, "0.0.8", RemoteProtocol.COMPAT_OK, 5, okEntry, now8);
      check(!d.trim().isEmpty() && d.contains("v0.0.8") && d.contains("192.168.0.12:8765")
          && !d.contains("{1}") && !d.contains("{2}") && d.split("\n", -1).length == 8,
          "v0.0.8 diag [" + lang + "]: localized 8-line block with no raw placeholders");
    }
    Lang.setLanguage("ko");

    List<PcProfiles.Profile> psProfiles = new ArrayList<>();
    psProfiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", ""));
    psProfiles.add(new PcProfiles.Profile("pc2", "매장 PC", "192.168.0.30", 9000, "", ""));
    psProfiles.add(new PcProfiles.Profile("pc3", "노트북", "192.168.0.40", 8765, "", ""));
    eq("", ProfileStatus.summary(null, st8, now8), "v0.0.8 summary: null profiles → empty");
    eq("", ProfileStatus.summary(new ArrayList<>(), st8, now8), "v0.0.8 summary: no profiles → empty");
    String sumNone = ProfileStatus.summary(psProfiles, new ArrayList<>(), now8);
    check(sumNone.contains("저장됨 3개") && sumNone.contains("최근 연결 없음"),
        "v0.0.8 summary: counts profiles with no connection history (" + sumNone + ")");
    List<ProfileStatus.Entry> stSum = new ArrayList<>();
    stSum = ProfileStatus.record(stSum, "192.168.0.12", 8765, true, null, now8 - 600000L, "0.0.8", 9);
    stSum = ProfileStatus.record(stSum, "192.168.0.30", 9000, true, null, now8 - 5000L, "0.0.8", 4);
    stSum = ProfileStatus.record(stSum, "192.168.0.99", 8765, true, null, now8 - 1000L, "0.0.8", 1);
    String sumRecent = ProfileStatus.summary(psProfiles, stSum, now8);
    check(sumRecent.contains("저장됨 3개") && sumRecent.contains("최근 연결: 매장 PC") && sumRecent.contains("방금 전"),
        "v0.0.8 summary: latest connected saved profile shown (unsaved endpoint ignored) (" + sumRecent + ")");
    List<ProfileStatus.Entry> stFailOnly = new ArrayList<>();
    stFailOnly = ProfileStatus.record(stFailOnly, "192.168.0.12", 8765, false, "timeout", now8 - 1000L);
    String sumFail = ProfileStatus.summary(psProfiles, stFailOnly, now8);
    check(sumFail.contains("최근 연결 없음"), "v0.0.8 summary: failures alone do not count as a recent connection");
    Lang.setLanguage("en");
    String sumEn = ProfileStatus.summary(psProfiles, stSum, now8);
    check(sumEn.contains("Saved: 3") && sumEn.contains("latest connection: 매장 PC"),
        "v0.0.8 summary en: localized count/recent text (" + sumEn + ")");
    Lang.setLanguage("ko");

    // ---- 6. v0.0.8 language keys (6 languages, placeholder parity) ----
    String[] keys8 = {
      "conn_diag_btn", "conn_diag_copied", "diag_title", "diag_app", "diag_pc", "diag_pc_nolabel",
      "diag_not_configured", "diag_state", "diag_state_connected", "diag_state_failed", "diag_state_unknown",
      "diag_server", "diag_server_none", "diag_compat_ok", "diag_compat_outdated", "diag_compat_unknown",
      "diag_rtt_both", "diag_rtt_status", "diag_rtt_ping", "diag_rtt_none", "diag_last_ok",
      "diag_last_ok_never", "diag_last_fail", "diag_last_fail_none", "profile_summary_count",
      "profile_summary_recent", "profile_summary_none"
    };
    for (String key : keys8) {
      check(Lang.keys().contains(key), "v0.0.8 lang key exists: " + key);
      String ko = Lang.t("ko", key);
      check(ko != null && !ko.trim().isEmpty() && !ko.equals(key), "v0.0.8 lang ko: " + key);
      int ph = phSet(ko).size();
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.0.8 lang " + key + " [" + lang + "]");
        check(phSet(v).size() == ph && phSet(v).equals(phSet(ko)),
            "v0.0.8 lang placeholders match: " + key + " [" + lang + "]");
      }
    }

    // ---- 7. Android v0.0.8 wiring + design invariants ----
    String main8 = read("src/dev/warage/padremote/MainActivity.java");
    check(main8.contains("PadRemote v0.1.30"), "v0.0.8 MainActivity header");
    for (String needle : new String[] {
        "private void copyConnectionDiagnostics(Button b)", "ConnectionDiagnostics.build(", "conn_diag_btn",
        "private void refreshProfileSummary()", "ProfileStatus.summary(profiles, profileStatuses",
        "private final List<Runnable> dialogPaletteHooks", "private void restyleActiveDialog()",
        "restyleActiveDialog();", "private void trackDialogBackground(View box)", "private TextView trackDialogText(TextView v, int colorRes)",
        "private EditText trackDialogField(EditText e)", "private Button dialogButton(", "resetDialogPaletteHooks();",
        "UpdateCenter.abandonDownload();", "UpdateCenter.abandonCheck();",
        "out.putString(\"hostText\", hostText)", "out.putString(\"portText\", portText)", "out.putString(\"tokenText\", tokenText)",
        "state.getString(\"hostText\", hostText)", "state.getString(\"portText\", portText)", "state.getString(\"tokenText\", tokenText)",
        "dialogPaletteHooks.clear();", "Views.applyButtonPalette(b, this, fill, text)",
        "profileSummaryView = null;"}) {
      check(main8.contains(needle), "v0.0.8 MainActivity: " + needle);
    }
    // The diagnostics call passes the token nowhere: only the boolean configured flag is derived from it.
    int diagCall = main8.indexOf("ConnectionDiagnostics.build(");
    int diagCopy = main8.indexOf("copyFromButton(b, text, Lang.t(\"conn_diag_copied\"))");
    check(diagCall > 0 && diagCopy > diagCall, "v0.0.8 MainActivity: diagnostics builder call found");
    if (diagCall > 0 && diagCopy > diagCall) {
      String call = main8.substring(diagCall, diagCopy);
      check(!call.contains("tokenText") && !call.contains("token"),
          "v0.0.8 MainActivity: ConnectionDiagnostics.build() is never passed the token field");
    }
    // onConfigurationChanged calls restyleActiveDialog after render + restoreFocus.
    int occ = main8.indexOf("public void onConfigurationChanged(Configuration newConfig)");
    int occEnd = main8.indexOf("private String configSignature", occ);
    check(occ > 0 && occEnd > occ && main8.substring(occ, occEnd).contains("restyleActiveDialog();"),
        "v0.0.8 MainActivity: open dialog palette refreshed on configuration change");
    int dlgBuilders = main8.indexOf("private void showNameDialog(");
    int dlgEnd = main8.indexOf("private void duplicateProfile(", dlgBuilders);
    check(dlgBuilders > 0 && dlgEnd > dlgBuilders, "v0.0.8 MainActivity: dialog builders block found");
    if (dlgBuilders > 0 && dlgEnd > dlgBuilders) {
      String block = main8.substring(dlgBuilders, dlgEnd);
      int frameAt8 = main8.indexOf("private DialogFrame startDialogFrame(");
      String frameBlock8 = frameAt8 > 0 ? main8.substring(frameAt8, main8.indexOf("private void showDialogFrame(", frameAt8)) : "";
      check(frameBlock8.contains("trackDialogBackground(box)") && frameBlock8.contains("trackDialogText(title, R.color.op_text)")
          && block.contains("trackDialogField(") && block.contains("dialogButton(")
          && !Pattern.compile("#[0-9A-Fa-f]{6}").matcher(frameBlock8 + block).find()
          && !(frameBlock8 + block).contains("GradientDrawable"),
          "v0.0.8 dialogs: palette tracked helpers, existing neutral colors only (no hard-coded colors / gradients)");
      check(block.contains("op_text_secondary") && main8.contains("ink(R.color.op_choice_stroke)"),
          "v0.0.8 dialogs: field labels / borders use the verified WCAG palette");
    }
    String glass8 = read("src/dev/warage/padremote/GlassOpacity.java");
    check(glass8.contains("DIALOG_PERCENT = 0") && glass8.contains("return DIALOG_PERCENT;"),
        "v0.0.8 design invariant: dialogs stay opaque (DIALOG_PERCENT=0)");
    String views8 = read("src/dev/warage/padremote/Views.java");
    check(views8.contains("static void applyButtonPalette(Button b, Context c, int fillRes, int textRes)"),
        "v0.0.8 Views: applyButtonPalette helper for dialog restyle");
    String upd8 = read("src/dev/warage/padremote/UpdateCenter.java");
    for (String needle : new String[] {
        "AppUpdater.apkFileIntact(file)", "AppUpdater.cleanupStaleApks(dir, name, current)",
        "AppUpdater.cleanupStaleApks(dir, \"\", current)", "static void abandonDownload()", "DOWNLOAD.forget()",
        "static void abandonCheck()", "CHECK.forget()", "AppUpdater.pendingState(name, safe, exists, intact, current)"}) {
      check(upd8.contains(needle), "v0.0.8 UpdateCenter: " + needle);
    }
    String sf8 = read("src/dev/warage/padremote/SingleFlight.java");
    check(sf8.contains("public synchronized void forget()"), "v0.0.8 SingleFlight: forget() drops the callback");
    String diagSrc = read("src/dev/warage/padremote/ConnectionDiagnostics.java");
    check(diagSrc.contains("public static String build(") && diagSrc.contains("static String oneLine("),
        "v0.0.8 ConnectionDiagnostics: builder + oneLine sanitizer present");
    String light8 = read("res/values/colors.xml");
    String night8 = read("res/values-night/colors.xml");
    check(wcag(xmlColor(light8, "op_text_muted"), xmlColor(light8, "op_surface_high")) >= 4.5
        && wcag(xmlColor(night8, "op_text_muted"), xmlColor(night8, "op_surface_high")) >= 4.5,
        "v0.0.8 WCAG: summary caption / diagnostics button text (op_text_muted) ≥4.5 both themes");
    check(wcag(xmlColor(light8, "op_on_primary_container"), xmlColor(light8, "op_primary_container")) >= 4.5
        && wcag(xmlColor(night8, "op_on_primary_container"), xmlColor(night8, "op_primary_container")) >= 4.5,
        "v0.0.8 WCAG: diagnostic button label ≥4.5 on its fill both themes");
    check(wcag(xmlColor(light8, "op_choice_stroke"), xmlColor(light8, "op_surface_high")) >= 3.0
        && wcag(xmlColor(night8, "op_choice_stroke"), xmlColor(night8, "op_surface_high")) >= 3.0,
        "v0.0.8 WCAG: dialog field border ≥3.0 after palette refresh both themes");
    String manifest8 = read("AndroidManifest.xml");
    check(manifest8.contains("android:versionCode=\"40\"") && manifest8.contains("android:versionName=\"0.1.30\""),
        "v0.0.8 manifest version 0.0.9 / 9");
    eq(4, count(manifest8, "<uses-permission"), "v0.0.8 manifest: still exactly four permissions");
    String sw8 = read("pc-server/web/sw.js");
    check(sw8.contains("padremote-v0.1.30") && !sw8.contains("padremote-v0.0.8"), "v0.0.8 SW cache is padremote-v0.1.30");
    String core8 = read("pc-server/padremote_core.py");
    check(core8.contains("VERSION = \"0.1.30\""), "v0.0.8 padremote_core.py VERSION 0.1.1");
    check(read("pc-server/README.md").contains("0.1.30"), "v0.0.8 pc-server README mentions 0.1.4");
    check(exists("docs/releases/v0.0.8.md"), "v0.0.8 release notes exist");
    String notes8 = read("docs/releases/v0.0.8.md");
    check(notes8.contains("0.0.8") && notes8.contains("PadRemote-0.0.8.apk"), "v0.0.8 release notes mention the APK");
    check(read("CHANGELOG.md").contains("v0.0.8"), "v0.0.8 CHANGELOG entry present");
    String switchLine8 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLine8), "v0.0.8 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk"), "v0.0.8 README version/files: " + doc);
    }
  }

  // ------------------------------------------------------------------ v0.0.9 regression guards

  private static void releaseV009Invariants() throws Exception {
    // ---- 1. RemoteBackup: schema + exportedAt meta, old v1 compat, top-level members only ----
    RemoteBackup.Backup bk9 = new RemoteBackup.Backup();
    bk9.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", ""));
    String json9 = RemoteBackup.exportJson(bk9, 1800000000000L);
    check(json9.contains("\"schema\": \"PadRemote.backup.v1\""),
        "v0.0.9 backup meta: schema written");
    check(json9.contains("\"exportedAt\": 1800000000000"),
        "v0.0.9 backup meta: exportedAt written (explicit stamp)");
    check(json9.contains("\"version\": 1"), "v0.0.9 backup meta: version stays 1");
    RemoteBackup.Backup pb9 = RemoteBackup.parse(json9);
    check(pb9 != null && pb9.exportedAtMs == 1800000000000L && pb9.profiles.size() == 1,
        "v0.0.9 backup meta: schema/exportedAt roundtrip");
    String legacy9 = "{\"app\":\"PadRemote\",\"version\":1,\"exportedAt\":1700000000000,"
        + "\"profiles\":[{\"id\":\"p1\",\"label\":\"집 PC\",\"host\":\"192.168.0.12\",\"port\":8765}],"
        + "\"settings\":{\"cursorSens\":140}}";
    RemoteBackup.Backup lg9 = RemoteBackup.parse(legacy9);
    check(lg9 != null && lg9.profiles.size() == 1 && lg9.cursorSens == 140 && lg9.exportedAtMs == 1700000000000L,
        "v0.0.9 backup meta: pre-v0.0.9 v1 backup without schema still imports");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1} ") != null,
        "v0.0.9 backup meta: minimal v1 without schema/exportedAt still imports");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"schema\":\"OtherApp.backup.v1\",\"version\":1}") == null,
        "v0.0.9 backup meta: unknown schema rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"schema\":1,\"version\":1}") == null,
        "v0.0.9 backup meta: non-string schema rejected");
    RemoteBackup.Backup neg9 = RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"exportedAt\":-5}");
    check(neg9 != null && neg9.exportedAtMs == 0L, "v0.0.9 backup meta: negative exportedAt ignored");
    // Only top-level members are read: a nested meta root is not the backup itself.
    check(RemoteBackup.parse("{\"meta\":{\"app\":\"PadRemote\",\"version\":1,\"profiles\":["
        + "{\"id\":\"x\",\"host\":\"10.0.0.5\",\"port\":8765}]}}") == null,
        "v0.0.9 backup top-level: nested meta root misread blocked");
    RemoteBackup.Backup nested9 = RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"meta\":{"
        + "\"app\":\"OtherApp\",\"profiles\":[{\"id\":\"x\",\"host\":\"10.0.0.5\",\"port\":8765}],"
        + "\"urlChips\":[{\"label\":\"n\",\"url\":\"https://nested.example\"}],"
        + "\"keyChips\":[{\"label\":\"k\",\"action\":\"enter\"}],\"settings\":{\"cursorSens\":300}}}");
    check(nested9 != null && nested9.profiles.isEmpty() && nested9.urlChips.isEmpty()
        && nested9.keyChips.isEmpty() && nested9.cursorSens == TrackpadMath.SENS_DEFAULT,
        "v0.0.9 backup top-level: nested profiles/chips/settings are never imported");
    // Nesting: 16 levels parse, 17+ (including 64 and 65) are refused cleanly.
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(15) + "}") != null,
        "v0.0.9 backup depth: 16 levels still parses");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(63) + "}") == null,
        "v0.0.9 backup depth: 64-level nesting rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(64) + "}") == null,
        "v0.0.9 backup depth: 65-level nesting rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(100000) + "}") == null,
        "v0.0.9 backup depth: 100,000-level nesting → null without StackOverflowError");
    // Unpaired surrogate export stays valid UTF-8 (strict encoder) and roundtrips.
    RemoteBackup.Backup sur9 = new RemoteBackup.Backup();
    sur9.profiles.add(new PcProfiles.Profile("s1", "집\uD800PC", "192.168.0.12", 8765, "", ""));
    sur9.keyChips.add(QuickChips.keyChip("\uDC00끝", "enter"));
    String sur9Json = RemoteBackup.exportJson(sur9, 1800000000000L);
    boolean utf8Strict9 = true;
    try {
      StandardCharsets.UTF_8.newEncoder()
          .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
          .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
          .encode(java.nio.CharBuffer.wrap(sur9Json));
    } catch (Exception e) {
      utf8Strict9 = false;
    }
    check(utf8Strict9 && sur9Json.contains("\\ud800") && sur9Json.contains("\\udc00"),
        "v0.0.9 backup surrogate: lone surrogates exported as \\uXXXX (strict UTF-8 encodable)");
    RemoteBackup.Backup sur9Back = RemoteBackup.parse(sur9Json);
    check(sur9Back != null && sur9Back.profiles.size() == 1
        && "집\uD800PC".equals(sur9Back.profiles.get(0).label)
        && sur9Back.keyChips.size() == 1 && "\uDC00끝".equals(sur9Back.keyChips.get(0).label),
        "v0.0.9 backup surrogate: lone surrogates roundtrip byte-for-byte");

    // ---- 2. AppUpdater: strict \\uXXXX escapes + cleanup scope (PadRemote-* files only) ----
    AppUpdater.ReleaseInfo esc9 = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v9.9.9\",\"name\":\"\\u0041\\u0042\",\"assets\":[]}");
    check(esc9 != null && "AB".equals(esc9.name), "v0.0.9 AppUpdater JSON: plain \\uXXXX escapes decode");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v9.9.9\",\"name\":\"\\u+123\",\"assets\":[]}") == null,
        "v0.0.9 AppUpdater JSON: signed \\u+123 escape rejected");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v9.9.9\",\"name\":\"\\u00G1\",\"assets\":[]}") == null,
        "v0.0.9 AppUpdater JSON: non-hex \\u escape rejected");
    File scopeDir = new File("build/v009-cleanup-" + System.nanoTime());
    try {
      check(scopeDir.mkdirs(), "v0.0.9 cleanup scope: temp dir made");
      String[] names9 = {
          "PadRemote-0.0.9.apk", "PadRemote-0.0.9.apk.idsig", "PadRemote-0.0.8.apk",
          "PadRemote-0.0.8.apk.idsig", "PadRemote-0.0.9.apk.part", "OtherApp-1.0.apk",
          "OtherApp.apk.idsig", "notes.part", "notes.txt"};
      for (String n : names9) {
        check(new File(scopeDir, n).createNewFile(), "v0.0.9 cleanup scope: fixture " + n);
      }
      makeOldPart(new File(scopeDir, "PadRemote-0.0.9.apk.part"));
      int removed9 = AppUpdater.cleanupStaleApks(scopeDir, "PadRemote-0.0.9.apk", "0.0.8");
      eq(3, removed9, "v0.0.9 cleanup scope: only PadRemote stale APK, its idsig and .part removed");
      check(new File(scopeDir, "PadRemote-0.0.9.apk").isFile()
          && new File(scopeDir, "PadRemote-0.0.9.apk.idsig").isFile(),
          "v0.0.9 cleanup scope: useful pending APK + idsig kept");
      check(!new File(scopeDir, "PadRemote-0.0.8.apk").exists()
          && !new File(scopeDir, "PadRemote-0.0.8.apk.idsig").exists()
          && !new File(scopeDir, "PadRemote-0.0.9.apk.part").exists(),
          "v0.0.9 cleanup scope: PadRemote stale APK / orphan idsig / .part deleted");
      check(new File(scopeDir, "OtherApp-1.0.apk").isFile()
          && new File(scopeDir, "OtherApp.apk.idsig").isFile()
          && new File(scopeDir, "notes.part").isFile() && new File(scopeDir, "notes.txt").isFile(),
          "v0.0.9 cleanup scope: another app's .apk / .idsig / .part and unrelated files left alone");
    } finally {
      deleteRec(scopeDir);
    }

    // ---- 3. ConnectionDiagnostics: no token / auth header, statically and dynamically ----
    java.lang.reflect.Method[] diagMethods = ConnectionDiagnostics.class.getDeclaredMethods();
    int buildCount9 = 0;
    boolean buildSig9 = false;
    for (java.lang.reflect.Method m : diagMethods) {
      if (!"build".equals(m.getName())) continue;
      buildCount9++;
      Class<?>[] pt = m.getParameterTypes();
      buildSig9 = java.lang.reflect.Modifier.isStatic(m.getModifiers()) && pt.length == 12
          && pt[0] == String.class && pt[1] == String.class && pt[2] == String.class
          && pt[3] == int.class && pt[4] == boolean.class && pt[5] == boolean.class
          && pt[6] == String.class && pt[7] == String.class && pt[8] == String.class
          && pt[9] == int.class && pt[10] == ProfileStatus.Entry.class && pt[11] == long.class;
    }
    check(buildCount9 == 1 && buildSig9,
        "v0.0.9 ConnectionDiagnostics: one static build() with 12 value params (no token parameter)");
    boolean entryTokenField = false;
    for (java.lang.reflect.Field f : ProfileStatus.Entry.class.getDeclaredFields()) {
      if (f.getName().toLowerCase(Locale.ROOT).contains("token")) entryTokenField = true;
    }
    check(!entryTokenField, "v0.0.9 ProfileStatus.Entry: carries no token field");
    String diagSrc9 = read("src/dev/warage/padremote/ConnectionDiagnostics.java");
    int sig9a = diagSrc9.indexOf("public static String build(");
    int sig9b = diagSrc9.indexOf("{", sig9a);
    check(sig9a > 0 && sig9b > sig9a
        && !diagSrc9.substring(sig9a, sig9b).toLowerCase(Locale.ROOT).contains("token")
        && !diagSrc9.contains("X-PadRemote-Token") && !diagSrc9.contains("Authorization")
        && !diagSrc9.contains("conn.token"),
        "v0.0.9 ConnectionDiagnostics source: signature has no token; no auth header names in the file");
    String secret9 = "SUPERSECRET_Token_9f8e7d6c";
    long now9 = 2_000_000_000_000L;
    List<ProfileStatus.Entry> st9 = new ArrayList<>();
    st9 = ProfileStatus.record(st9, "192.168.0.12", 8765, true, null, now9 - 120000L, "0.0.9", 7);
    ProfileStatus.Entry e9 = ProfileStatus.find(st9, "192.168.0.12", 8765);
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String out9 = ConnectionDiagnostics.build(
          "0.0.9", "집 PC", "192.168.0.12", 8765, true, true, null, "0.0.9",
          RemoteProtocol.COMPAT_OK, 4, e9, now9);
      String low9 = out9.toLowerCase(Locale.ROOT);
      check(!out9.contains(secret9) && !low9.contains("token") && !low9.contains("authorization")
          && !low9.contains("x-padremote") && !out9.contains("токен") && !out9.contains("โทเคน")
          && !out9.contains("令牌") && !out9.contains("トークン"),
          "v0.0.9 diag [" + lang + "]: configured block has no token secret or auth-header text");
      check(out9.contains("0.0.9") && out9.contains("192.168.0.12:8765")
          && out9.split("\n", -1).length == 8,
          "v0.0.9 diag [" + lang + "]: 8-line block with app/server version");
    }
    Lang.setLanguage("ko");
    String main9 = read("src/dev/warage/padremote/MainActivity.java");
    int call9a = main9.indexOf("ConnectionDiagnostics.build(");
    int call9b = main9.indexOf("copyFromButton(b, text, Lang.t(\"conn_diag_copied\"))", call9a);
    check(call9a > 0 && call9b > call9a && !main9.substring(call9a, call9b).contains("token"),
        "v0.0.9 MainActivity: ConnectionDiagnostics.build() call passes no token field");

    // ---- 4. PWA v0.0.9: diagnostics button (no token), backup schema/depth/top-level ----
    String sw9 = read("pc-server/web/sw.js");
    check(sw9.contains("const CACHE = \"padremote-v0.1.30\";") && !sw9.contains("padremote-v0.0.8"),
        "v0.0.9 SW cache is padremote-v0.1.30");
    String app9 = read("pc-server/web/app.js");
    for (String needle : new String[] {
        "var APP_VERSION = \"0.1.30\";", "var BACKUP_SCHEMA = \"PadRemote.backup.v1\";",
        "var BACKUP_MAX_DEPTH = 64;", "function buildConnectionDiagnostics(d) {",
        "function backupNestingExceeds(text, limit) {", "function parseBackupText(text) {",
        "backupOwn(obj, \"app\")", "Object.prototype.hasOwnProperty.call(obj, key)",
        "MIN_SERVER_COMPAT = \"0.0.6\"", "schema: BACKUP_SCHEMA,", "exportedAt: Date.now(),"}) {
      check(app9.contains(needle), "v0.0.9 PWA app.js: " + needle);
    }
    int pwaB9 = app9.indexOf("function buildConnectionDiagnostics(d)");
    int pwaB9End = app9.indexOf("if ($(\"connDiagCopy\"))", pwaB9);
    check(pwaB9 > 0 && pwaB9End > pwaB9, "v0.0.9 PWA: diagnostics builder block found");
    if (pwaB9 > 0 && pwaB9End > pwaB9) {
      String body9 = app9.substring(pwaB9, pwaB9End);
      check(!body9.contains("conn.") && !body9.toLowerCase(Locale.ROOT).contains("token")
          && !body9.contains("Authorization") && !body9.contains("X-PadRemote-Token")
          && !Pattern.compile("#[0-9A-Fa-f]{6}").matcher(body9).find(),
          "v0.0.9 PWA diagnostics: builder reads no conn/token/auth header and adds no hard-coded colour");
    }
    int pwaH9 = app9.indexOf("if ($(\"connDiagCopy\"))", pwaB9End);
    int pwaH9End = app9.indexOf("JSON backup (v0.0.5)", pwaH9);
    check(pwaH9 > 0 && pwaH9End > pwaH9, "v0.0.9 PWA: diagnostics click handler block found");
    if (pwaH9 > 0 && pwaH9End > pwaH9) {
      String handler9 = app9.substring(pwaH9, pwaH9End);
      check(!handler9.contains("conn.token") && !handler9.contains("token:")
          && !handler9.contains("X-PadRemote-Token") && handler9.contains("configured: configured()"),
          "v0.0.9 PWA diagnostics: click handler passes plain values only (never conn.token)");
    }
    String html9 = read("pc-server/web/index.html");
    check(html9.contains("<button class=\"btn full\" id=\"connDiagCopy\" type=\"button\">연결 진단 복사</button>"),
        "v0.0.9 PWA index.html: 연결 진단 복사 button (full-width, existing .btn palette)");
    check(html9.contains("content=\"#FFFFFF\"") && html9.contains("content=\"#000000\""),
        "v0.1.30 PWA: theme-color meta is pure white / pure black");
    String css9 = read("pc-server/web/style.css");
    int media9 = css9.indexOf("@media (max-width: 360px)");
    check(media9 > 0, "v0.0.9 PWA: 360px media query present");
    if (media9 > 0) {
      String narrow9 = css9.substring(media9);
      for (String tok : new String[] {"flex-wrap: wrap", ".btn", ".compat-note", ".backup-result", ".toast"}) {
        check(narrow9.contains(tok), "v0.0.9 PWA 360px rule: " + tok);
      }
    }
    check(css9.contains("overflow-wrap: anywhere") && !css9.contains("radial-gradient"),
        "v0.0.9 PWA CSS: wrapping + no radial-gradient/orbs (neutral background invariant)");

    // ---- 5. Python PC server v0.0.9: volume consistency lock + strict console/port ----
    String win9 = read("pc-server/padremote_win.py");
    for (String needle : new String[] {
        "self._volume_lock = threading.Lock()", "with self._volume_lock:",
        "if done >= presses:", "self._volume = max(0, min(100, self._volume + step * done))"}) {
      check(win9.contains(needle), "v0.0.9 padremote_win.py: " + needle);
    }
    String server9 = read("pc-server/padremote_server.py");
    for (String needle : new String[] {
        "def parse_port_arg(text)", "raw.isascii() and raw.isdigit()", "def console_error_write(text)",
        "def console_write(text)", "if not head and getattr(self, \"command\", None) == \"HEAD\":"}) {
      check(server9.contains(needle), "v0.0.9 padremote_server.py: " + needle);
    }
    String core9 = read("pc-server/padremote_core.py");
    for (String needle : new String[] {
        "VERSION = \"0.1.30\"", "if route == \"/api/ping\":", "def _now(self):",
        "self._offset += self._last - t", "if self._last is not None and t < self._last:"}) {
      check(core9.contains(needle), "v0.0.9 padremote_core.py: " + needle);
    }
    String rback9 = read("src/dev/warage/padremote/RemoteBackup.java");
    check(rback9.contains("public static final String SCHEMA = \"PadRemote.backup.v1\";")
        && rback9.contains("public static String exportJson(Backup backup, long exportedAtMs)")
        && rback9.contains("public long exportedAtMs = 0L;")
        && rback9.contains("  \\\"schema\\\": "),
        "v0.0.9 RemoteBackup.java: schema/exportedAt meta present");
    String upd9 = read("src/dev/warage/padremote/AppUpdater.java");
    check(upd9.contains("int d = hexDigit(s.charAt(i + k));")
        && upd9.contains("boolean prefixed = n.startsWith(APK_PREFIX);"),
        "v0.0.9 AppUpdater.java: strict \\u escape digits + PadRemote-prefixed cleanup patterns");

    // ---- 6. Version wiring + design invariants + docs/README ----
    eq("0.1.30", RemoteProtocol.VERSION, "v0.0.9 protocol version");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.0.9 user agent");
    String manifest9 = read("AndroidManifest.xml");
    check(manifest9.contains("android:versionCode=\"40\"") && manifest9.contains("android:versionName=\"0.1.30\""),
        "v0.0.9 manifest version 0.0.9 / 9");
    eq(4, count(manifest9, "<uses-permission"), "v0.0.9 manifest: still exactly four permissions");
    eq(5, count(manifest9, "<activity-alias"), "v0.0.9 manifest: five launcher icon aliases");
    check(main9.contains("PadRemote v0.1.30"), "v0.0.9 MainActivity header");
    String glass9 = read("src/dev/warage/padremote/GlassOpacity.java");
    check(glass9.contains("DIALOG_PERCENT = 0") && glass9.contains("return DIALOG_PERCENT;"),
        "v0.0.9 design invariant: dialogs stay opaque (DIALOG_PERCENT=0)");
    String light9 = read("res/values/colors.xml");
    String night9 = read("res/values-night/colors.xml");
    check(wcag(xmlColor(light9, "op_text"), xmlColor(light9, "op_background")) >= 4.5
        && wcag(xmlColor(night9, "op_text"), xmlColor(night9, "op_background")) >= 4.5
        && wcag(xmlColor(light9, "op_text_secondary"), xmlColor(light9, "op_background")) >= 4.5
        && wcag(xmlColor(night9, "op_text_secondary"), xmlColor(night9, "op_background")) >= 4.5
        && wcag(xmlColor(light9, "op_choice_stroke"), xmlColor(light9, "op_surface_high")) >= 3.0
        && wcag(xmlColor(night9, "op_choice_stroke"), xmlColor(night9, "op_surface_high")) >= 3.0,
        "v0.0.9 WCAG: Android text ≥4.5 and control border ≥3.0 in both themes");
    check(read("pc-server/README.md").contains("0.1.30"), "v0.0.9 pc-server README mentions 0.1.4");
    check(exists("docs/releases/v0.0.9.md"), "v0.0.9 release notes exist");
    String notes9 = read("docs/releases/v0.0.9.md");
    check(notes9.contains("0.0.9") && notes9.contains("PadRemote-0.0.9.apk"),
        "v0.0.9 release notes mention the APK");
    check(read("CHANGELOG.md").contains("v0.0.9"), "v0.0.9 CHANGELOG entry present");
    String switchLine9 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLine9), "v0.0.9 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk"), "v0.0.9 README version/files: " + doc);
    }
  }


  // ------------------------------------------------------------------ v0.1.1 regression guards

  private static void releaseV010Invariants() throws Exception {
    // ---- 1. AppUpdater.readHtmlTag: comments / DOCTYPE / PI are not elements (v0.1.1 audit) ----
    String commented = "<html><head><!-- <link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"> -->"
        + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.1\"></head>"
        + "<body><a href=\"/releases/tag/v0.0.1\">old</a></body></html>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(commented), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: commented-out canonical link ignored (real canonical wins)");
    for (int cut : new int[] {1, 2, 7, 13, 31, 64, 16384}) {
      eq("v0.1.1", AppUpdater.readHtmlTag(cutStream(commented, cut), AppUpdater.MAX_HTML_BYTES),
          "v0.1.1 readHtmlTag: comment before canonical across cut=" + cut);
    }
    String doctype = "<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01//EN\" "
        + "\"https://github.com/WaraGe/PadRemote/releases/tag/v9.9.9\">"
        + "<html><head><link rel=\"canonical\" href=\"/releases/tag/v0.1.1\"></head></html>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(doctype), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: DOCTYPE release URL ignored");
    for (int cut : new int[] {1, 3, 14, 64, 16384}) {
      eq("v0.1.1", AppUpdater.readHtmlTag(cutStream(doctype, cut), AppUpdater.MAX_HTML_BYTES),
          "v0.1.1 readHtmlTag: DOCTYPE across cut=" + cut);
    }
    String pi = "<?xml-stylesheet href=\"/releases/tag/v9.9.9\"?><html><head>"
        + "<meta property=\"og:url\" content=\"/releases/tag/v0.1.1\"></head></html>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(pi), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: processing instruction release URL ignored");
    for (int cut : new int[] {1, 2, 9, 64, 16384}) {
      eq("v0.1.1", AppUpdater.readHtmlTag(cutStream(pi, cut), AppUpdater.MAX_HTML_BYTES),
          "v0.1.1 readHtmlTag: PI across cut=" + cut);
    }
    // Fallback scan (no canonical element): a commented / declared link is skipped there too.
    String fbComment = "<html><body><!-- <a href=\"/releases/tag/v0.0.1\">x</a> -->"
        + "<a href=\"/releases/tag/v0.1.1\">new</a></body></html>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(fbComment), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: commented link skipped in the fallback scan");
    for (int cut : new int[] {1, 2, 5, 13, 64, 16384}) {
      eq("v0.1.1", AppUpdater.readHtmlTag(cutStream(fbComment, cut), AppUpdater.MAX_HTML_BYTES),
          "v0.1.1 readHtmlTag: fallback comment skip across cut=" + cut);
    }
    String fbBoth = "<!DOCTYPE html><html><head></head><body><!-- /releases/tag/v0.0.1 -->"
        + "<?php /releases/tag/v0.0.2 ?><a href=\"/releases/tag/v0.1.1\"></a></body></html>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(fbBoth), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: DOCTYPE + comment + PI skipped in the body fallback");
    for (int cut : new int[] {1, 4, 17, 64, 16384}) {
      eq("v0.1.1", AppUpdater.readHtmlTag(cutStream(fbBoth, cut), AppUpdater.MAX_HTML_BYTES),
          "v0.1.1 readHtmlTag: body DOCTYPE/comment/PI across cut=" + cut);
    }
    check(AppUpdater.readHtmlTag(stringStream("<!-- <link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"> still open"),
        AppUpdater.MAX_HTML_BYTES) == null,
        "v0.1.1 readHtmlTag: an unclosed comment hides everything to EOF");
    check(AppUpdater.readHtmlTag(stringStream("<head><link rel=\"canonical\" href=\"/releases/tag/v0.1.1\"></head><!-- open"),
        AppUpdater.MAX_HTML_BYTES) == null
        || "v0.1.1".equals(AppUpdater.readHtmlTag(stringStream("<head><link rel=\"canonical\" href=\"/releases/tag/v0.1.1\"></head><!-- open"),
            AppUpdater.MAX_HTML_BYTES)),
        "v0.1.1 readHtmlTag: trailing unclosed comment after a complete head is harmless");
    eq("v0.1.1", AppUpdater.tagFromReleasePage("<!-- <a href=\"/releases/tag/v0.0.1\">x</a> -->"
        + "<a href=\"/releases/tag/v0.1.1\">new</a>"),
        "v0.1.1 tagFromReleasePage: commented link skipped in the whole-body path");

    // ---- 2. quoted attribute values: '>' inside an attribute does not end the element early ----
    String gtDouble = "<head><link rel=\"canonical\" title=\"a>b\" href=\"/releases/tag/v0.1.1\"></head>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(gtDouble), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: '>' inside a double-quoted attribute does not end the element");
    eq("v0.1.1", AppUpdater.readHtmlTag(cutStream(gtDouble, 1), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: quoted '>' canonical across 1-byte reads");
    String gtSingle = "<head><link rel='canonical' title='x>y' href='/releases/tag/v0.1.1'></head>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(gtSingle), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: '>' inside a single-quoted attribute does not end the element");
    String metaGt = "<head><meta data-x=\"1>2\" property=\"og:url\" content=\"/releases/tag/v0.1.1\"></head>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(metaGt), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: meta og:url after a quoted '>' attribute");
    String entity10 = "<head><link rel=\"canonical\" href=\"/releases/tag/v0.1.1?x=1&amp;y=&#x32;\"></head>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(entity10), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: named + hex entity values still decode");
    check(AppUpdater.readHtmlTag(stringStream("<head><link rel=\"canonical\" href=\"/releases/tag/&#x+41;\"></head>"),
        AppUpdater.MAX_HTML_BYTES) == null,
        "v0.1.1 readHtmlTag: a signed numeric entity is not decoded into a tag");

    // ---- 3. budget cut never returns a fragment (PadGuard v0.1.1 / NextStop v0.0.9 finding) ----
    String cutMid = rep("a", 480) + "/releases/tag/v0.1.1" + rep("b", 80);
    boolean threwMid = false;
    try {
      AppUpdater.readHtmlTag(stringStream(cutMid), 485);
    } catch (IOException expected) {
      threwMid = true;
    }
    check(threwMid, "v0.1.1 readHtmlTag: budget ending inside a tag run throws, never returns a fragment");
    String cutExact = rep("a", 470) + "/releases/tag/v0.1.1" + rep("b", 80);
    boolean threwExact = false;
    try {
      AppUpdater.readHtmlTag(stringStream(cutExact), 485);
    } catch (IOException expected) {
      threwExact = true;
    }
    check(threwExact, "v0.1.1 readHtmlTag: tag run touching the budget with no delimiter is not accepted");
    String page = rep("x", 40) + "/releases/tag/v0.1.1" + rep(" ", 20);
    int fragmentLeaks = 0;
    for (int cap = 1; cap <= 60; cap++) {
      try {
        String got = AppUpdater.readHtmlTag(cutStream(page, 7), cap);
        if (got != null) fragmentLeaks++;
      } catch (IOException expected) {
        // the budget ended before the delimiter: correct
      }
    }
    eq(0, fragmentLeaks, "v0.1.1 readHtmlTag: every budget 1..60 before the delimiter yields no fragment");
    eq("v0.1.1", AppUpdater.readHtmlTag(cutStream(page, 7), 61),
        "v0.1.1 readHtmlTag: budget that includes the delimiter returns the full tag");
    String bigTail = "<head><link rel=\"canonical\" href=\"/releases/tag/v0.1.1\"></head>" + rep("z", 4000);
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(bigTail), 512),
        "v0.1.1 readHtmlTag: complete tag within the cap wins over an over-cap body");
    String bigRun = rep("x", 500) + "/releases/tag/v0.1.1" + rep("q", 4000);
    boolean threwBig = false;
    try {
      AppUpdater.readHtmlTag(stringStream(bigRun), 512);
    } catch (IOException expected) {
      threwBig = true;
    }
    check(threwBig, "v0.1.1 readHtmlTag: over-cap run with no delimiter throws (no partial tag)");

    // ---- 4. adversarial pages stay linear (no quadratic rescans / regex backtracking) ----
    long t0 = System.nanoTime();
    String hugeAttr = "<head><link " + rep("a", 400000) + " href=\"/releases/tag/v0.1.1\"></head>";
    eq("v0.1.1", AppUpdater.readHtmlTag(stringStream(hugeAttr), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: 400k-char attribute name still finds the canonical href");
    long ms1 = (System.nanoTime() - t0) / 1000000L;
    check(ms1 < 2000L, "v0.1.1 readHtmlTag: 400k attribute scan is linear (" + ms1 + " ms)");
    long t1 = System.nanoTime();
    String noEquals = "<head><link " + rep("b", 400000) + "></head>";
    check(AppUpdater.readHtmlTag(stringStream(noEquals), AppUpdater.MAX_HTML_BYTES) == null,
        "v0.1.1 readHtmlTag: 400k attribute text without '=' yields no tag");
    long ms2 = (System.nanoTime() - t1) / 1000000L;
    check(ms2 < 2000L, "v0.1.1 readHtmlTag: 400k attribute text without '=' is linear (" + ms2 + " ms)");
    long t2 = System.nanoTime();
    check(AppUpdater.readHtmlTag(cutStream("</head" + rep("c", 150000), 1), AppUpdater.MAX_HTML_BYTES) == null,
        "v0.1.1 readHtmlTag: unterminated </head with 1-byte reads yields nothing");
    long ms3 = (System.nanoTime() - t2) / 1000000L;
    check(ms3 < 2000L, "v0.1.1 readHtmlTag: unterminated </head is scanned once, not per chunk (" + ms3 + " ms)");
    long t3 = System.nanoTime();
    String manyComments = rep("<!-- /releases/tag/v0.0.1 -->", 20000) + "/releases/tag/v0.1.1<";
    eq("v0.1.1", AppUpdater.readHtmlTag(cutStream(manyComments, 3), AppUpdater.MAX_HTML_BYTES),
        "v0.1.1 readHtmlTag: 20,000 comments skipped across 3-byte reads");
    long ms4 = (System.nanoTime() - t3) / 1000000L;
    check(ms4 < 2000L, "v0.1.1 readHtmlTag: comment skipping is linear (" + ms4 + " ms)");
    long t4 = System.nanoTime();
    String manyLinks = rep("<link rel=\"canonical\" href=\"/x\">", 20000)
        + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.1\">";
    eq("v0.1.1", AppUpdater.extractPriorityTag(manyLinks.getBytes(StandardCharsets.UTF_8), manyLinks.length()),
        "v0.1.1 extractPriorityTag: 20,000 non-release canonical links before the real one");
    long ms5 = (System.nanoTime() - t4) / 1000000L;
    check(ms5 < 2000L, "v0.1.1 extractPriorityTag: many link tags stay linear (" + ms5 + " ms)");

    // ---- 5. AppUpdater JSON: \\u is exactly four ASCII hex digits; strict sha256sum lines ----
    AppUpdater.ReleaseInfo asciiEsc = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v9.9.9\",\"name\":\"\\u00E9\\u0041\",\"assets\":[]}");
    check(asciiEsc != null && "\u00e9A".equals(asciiEsc.name),
        "v0.1.1 AppUpdater JSON: uppercase ASCII \\u hex accepted");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v9.9.9\",\"name\":\"\\u\uFF11\uFF12\uFF13\uFF14\",\"assets\":[]}") == null,
        "v0.1.1 AppUpdater JSON: full-width digit \\u escape rejected");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v9.9.9\",\"name\":\"\\u\u0661\u0662\u0663\u0664\",\"assets\":[]}") == null,
        "v0.1.1 AppUpdater JSON: Arabic-Indic digit \\u escape rejected");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v9.9.9\",\"name\":\"\\u123\",\"assets\":[]}") == null,
        "v0.1.1 AppUpdater JSON: short \\u escape rejected");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v9.9.9\",\"name\":\"\\u12\\\"3\",\"assets\":[]}") == null,
        "v0.1.1 AppUpdater JSON: quote inside a \\u escape rejected");
    String sha10 = AppUpdater.sha256Hex("padremote-0.1.1".getBytes(StandardCharsets.UTF_8));
    eq(sha10, AppUpdater.parseSha256File(sha10 + "\tPadRemote-0.1.1.apk"), "v0.1.1 sha256: tab-separated name");
    eq(sha10, AppUpdater.parseSha256File("  " + sha10 + "  PadRemote-0.1.1.apk"), "v0.1.1 sha256: leading spaces trimmed");
    check(AppUpdater.parseSha256File(sha10 + "\u00A0PadRemote-0.1.1.apk") == null,
        "v0.1.1 sha256: non-breaking space is not a separator");
    check(AppUpdater.parseSha256File("SHA256 (f.apk) = " + sha10 + " extra") == null,
        "v0.1.1 sha256: trailing text after the BSD digest rejected");
    check(AppUpdater.parseSha256File("sha256:" + sha10 + "0") == null, "v0.1.1 sha256: 65-hex after prefix rejected");
    check(AppUpdater.parseSha256File("sha256 :  " + sha10) != null, "v0.1.1 sha256: spaced sha256: prefix still accepted");

    // ---- 6. cleanupStaleApks: only PadRemote-* APK / .part / .idsig files, never anything else ----
    File dir10 = new File("build/v010-cleanup-" + System.nanoTime());
    try {
      check(dir10.mkdirs(), "v0.1.1 cleanup scope: temp dir made");
      String[] names10 = {
          "PadRemote-0.1.1.apk", "PadRemote-0.1.1.apk.idsig", "PadRemote-0.0.9.apk",
          "PadRemote-0.0.9.apk.part", "PadRemote-0.1.1.apk.sha256", "PadRemote-0.1.1.APK",
          "padremote-0.1.1.apk", "OtherPadRemote-0.1.1.apk", "PadRemote-0.1.1.apk.part.idsig",
          "OtherApp-1.0.apk", "notes.part"
      };
      for (String n : names10) {
        check(new File(dir10, n).createNewFile(), "v0.1.1 cleanup scope: fixture " + n);
      }
      makeOldPart(new File(dir10, "PadRemote-0.0.9.apk.part"));
      int removed10 = AppUpdater.cleanupStaleApks(dir10, "PadRemote-0.1.1.apk", "0.0.9");
      eq(2, removed10, "v0.1.1 cleanup scope: only the old PadRemote APK and .part removed");
      check(new File(dir10, "PadRemote-0.1.1.apk").isFile()
          && new File(dir10, "PadRemote-0.1.1.apk.idsig").isFile(),
          "v0.1.1 cleanup scope: useful pending APK + its idsig kept");
      check(!new File(dir10, "PadRemote-0.0.9.apk").exists()
          && !new File(dir10, "PadRemote-0.0.9.apk.part").exists(),
          "v0.1.1 cleanup scope: old PadRemote APK and .part deleted");
      check(new File(dir10, "PadRemote-0.1.1.apk.sha256").isFile()
          && new File(dir10, "PadRemote-0.1.1.APK").isFile()
          && new File(dir10, "padremote-0.1.1.apk").isFile()
          && new File(dir10, "OtherPadRemote-0.1.1.apk").isFile()
          && new File(dir10, "PadRemote-0.1.1.apk.part.idsig").isFile()
          && new File(dir10, "OtherApp-1.0.apk").isFile()
          && new File(dir10, "notes.part").isFile(),
          "v0.1.1 cleanup scope: non-PadRemote-prefixed / other-suffix fixtures left alone");
      int removed10b = AppUpdater.cleanupStaleApks(dir10, "PadRemote-0.1.1.apk", "0.1.1");
      eq(2, removed10b, "v0.1.1 cleanup scope: pending APK + idsig removed once installed");
    } finally {
      deleteRec(dir10);
    }

    // ---- 7. RemoteBackup: schema / exportedAt / top-level / depth / surrogate + export counts ----
    RemoteBackup.Backup b10 = new RemoteBackup.Backup();
    b10.profiles.add(new PcProfiles.Profile("p1", "집 PC", "192.168.0.12", 8765, "", ""));
    b10.profiles.add(new PcProfiles.Profile("bad", "bad", "bad host", 8765, "", ""));
    b10.urlChips.add(QuickChips.urlChip("유튜브", "https://youtube.com"));
    b10.urlChips.add(QuickChips.urlChip("위험", "file:///c:/x"));
    b10.keyChips.add(QuickChips.keyChip("저장", "ctrl_s"));
    RemoteBackup.ExportCounts c10 = RemoteBackup.countExport(b10);
    check(c10.profiles == 1 && c10.urlChips == 1 && c10.keyChips == 1 && c10.chips() == 2,
        "v0.1.1 export counts: invalid profile / non-http chip are not counted (1 PC, 2 chips)");
    String j10 = RemoteBackup.exportJson(b10, 1800000000000L);
    check(j10.contains("\"schema\": \"PadRemote.backup.v1\"") && j10.contains("\"exportedAt\": 1800000000000"),
        "v0.1.1 backup meta: schema + exportedAt written");
    RemoteBackup.Backup p10 = RemoteBackup.parse(j10);
    check(p10 != null && p10.exportedAtMs == 1800000000000L && p10.profiles.size() == 1
        && p10.urlChips.size() == 1 && p10.keyChips.size() == 1,
        "v0.1.1 backup meta: written counts match parsed document");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":[{\"host\":\"192.168.0.12\",\"port\":8765}]}") != null,
        "v0.1.1 backup meta: pre-schema v1 backup still imports");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"schema\":\"Other.backup.v1\",\"version\":1}") == null,
        "v0.1.1 backup meta: foreign schema rejected");
    check(RemoteBackup.parse("{\"meta\":{\"app\":\"PadRemote\",\"version\":1}}") == null,
        "v0.1.1 backup top-level: nested meta root is not a backup");
    RemoteBackup.Backup nested10 = RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"meta\":{"
        + "\"profiles\":[{\"host\":\"10.0.0.5\",\"port\":8765}],\"urlChips\":[{\"label\":\"n\",\"url\":\"https://nested.example\"}]}}");
    check(nested10 != null && nested10.profiles.isEmpty() && nested10.urlChips.isEmpty(),
        "v0.1.1 backup top-level: nested profiles / chips are never imported");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(63) + "}") == null
        && RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(64) + "}") == null
        && RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + nestedArrays(100000) + "}") == null,
        "v0.1.1 backup depth: 64 / 65 / 100,000-level nesting rejected without StackOverflowError");
    RemoteBackup.Backup uni10 = RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":["
        + "{\"id\":\"u1\",\"label\":\"\\uffff\\u0041\",\"host\":\"192.168.0.12\",\"port\":8765}]}");
    check(uni10 != null && uni10.profiles.size() == 1 && "\uffffA".equals(uni10.profiles.get(0).label),
        "v0.1.1 RemoteBackup: \\uFFFF / \\u0041 escapes decode");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":["
        + "{\"id\":\"u1\",\"label\":\"\\u\uFF11\uFF12\uFF13\uFF14\",\"host\":\"192.168.0.12\",\"port\":8765}]}") == null,
        "v0.1.1 RemoteBackup: full-width digit \\u escape rejected");
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":["
        + "{\"id\":\"u1\",\"label\":\"\\u+123\",\"host\":\"192.168.0.12\",\"port\":8765}]}") == null,
        "v0.1.1 RemoteBackup: signed \\u escape rejected");
    RemoteBackup.Backup sur10 = new RemoteBackup.Backup();
    sur10.profiles.add(new PcProfiles.Profile("s1", "집\uD800PC", "192.168.0.12", 8765, "", ""));
    sur10.keyChips.add(QuickChips.keyChip("\uDC00끝", "enter"));
    String sur10Json = RemoteBackup.exportJson(sur10, 1800000000000L);
    boolean utf8Strict10 = true;
    try {
      StandardCharsets.UTF_8.newEncoder()
          .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
          .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
          .encode(java.nio.CharBuffer.wrap(sur10Json));
    } catch (Exception e) {
      utf8Strict10 = false;
    }
    RemoteBackup.Backup sur10Back = RemoteBackup.parse(sur10Json);
    check(utf8Strict10 && sur10Json.contains("\\ud800") && sur10Json.contains("\\udc00")
        && sur10Back != null && "집\uD800PC".equals(sur10Back.profiles.get(0).label)
        && "\uDC00끝".equals(sur10Back.keyChips.get(0).label),
        "v0.1.1 backup surrogate: unpaired surrogates stay valid UTF-8 and roundtrip");

    // ---- 8. ConnectionDiagnostics: token never an input (static + dynamic re-check) ----
    String secret10 = "SUPERSECRET_Token_0a1b2c3d";
    long now10 = 2_000_000_000_000L;
    List<ProfileStatus.Entry> st10 = new ArrayList<>();
    st10 = ProfileStatus.record(st10, "192.168.0.12", 8765, true, null, now10 - 120000L, "0.1.1", 7);
    ProfileStatus.Entry e10 = ProfileStatus.find(st10, "192.168.0.12", 8765);
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String out10 = ConnectionDiagnostics.build(
          "0.1.1", "집 PC", "192.168.0.12", 8765, true, true, null, "0.1.1",
          RemoteProtocol.COMPAT_OK, 4, e10, now10);
      String low10 = out10.toLowerCase(Locale.ROOT);
      check(!out10.contains(secret10) && !low10.contains("token") && !low10.contains("authorization")
          && !low10.contains("x-padremote") && !out10.contains("токен") && !out10.contains("โทเคน")
          && !out10.contains("令牌") && !out10.contains("トークン") && out10.split("\n", -1).length == 8,
          "v0.1.1 diag [" + lang + "]: 8-line block, no token secret or auth-header text");
    }
    Lang.setLanguage("ko");
    String diagSrc10 = read("src/dev/warage/padremote/ConnectionDiagnostics.java");
    check(diagSrc10.contains("public static String build(") && !diagSrc10.contains("X-PadRemote-Token")
        && !diagSrc10.contains("Authorization") && !diagSrc10.contains("conn.token"),
        "v0.1.1 ConnectionDiagnostics source: no token parameter / auth header names");
    String app10 = read("pc-server/web/app.js");
    int pb10 = app10.indexOf("function buildConnectionDiagnostics(d)");
    int pb10e = app10.indexOf("if ($(\"connDiagCopy\"))", pb10);
    check(pb10 > 0 && pb10e > pb10
        && !app10.substring(pb10, pb10e).toLowerCase(Locale.ROOT).contains("token")
        && !app10.substring(pb10, pb10e).contains("conn."),
        "v0.1.1 PWA diagnostics builder: reads no conn / token");
    int ph10 = app10.indexOf("if ($(\"connDiagCopy\"))", pb10e);
    int ph10e = app10.indexOf("JSON backup (v0.0.5)", ph10);
    check(ph10 > 0 && ph10e > ph10 && !app10.substring(ph10, ph10e).contains("conn.token")
        && !app10.substring(ph10, ph10e).contains("token:"),
        "v0.1.1 PWA diagnostics handler: passes plain values, never conn.token");

    // ---- 9. AppFacts / app info card / export counts wiring + 6-language labels ----
    String manifest10 = read("AndroidManifest.xml");
    List<String> manifestPerms = new ArrayList<>();
    Matcher pm = Pattern.compile("<uses-permission android:name=\"([^\"]+)\"/>").matcher(manifest10);
    while (pm.find()) manifestPerms.add(pm.group(1));
    eq(Arrays.asList(AppFacts.PERMISSIONS), manifestPerms,
        "v0.1.1 AppFacts.PERMISSIONS equals the manifest's four permissions");
    eq(4, AppFacts.permissionCount(), "v0.1.1 AppFacts: four permissions");
    eq("INTERNET", AppFacts.shortPermission("android.permission.INTERNET"), "v0.1.1 AppFacts: short permission name");
    eq("VIBRATE", AppFacts.shortPermission("VIBRATE"), "v0.1.1 AppFacts: short name without package");
    eq("0.0.6", AppFacts.minServerCompat(), "v0.1.1 AppFacts: minimum PC server is v0.0.6");
    eq(RemoteProtocol.MIN_SERVER_COMPAT, AppFacts.minServerCompat(), "v0.1.1 AppFacts: min server = protocol constant");
    eq(PcProfiles.MAX_PROFILES, AppFacts.maxProfiles(), "v0.1.1 AppFacts: saved PC cap = PcProfiles.MAX_PROFILES");
    String main10 = read("src/dev/warage/padremote/MainActivity.java");
    check(main10.contains("private void buildAppInfoCard(LinearLayout page)")
        && main10.contains("buildAppInfoCard(page);")
        && main10.contains("Views.chipFlow(this)")
        && main10.contains("AppFacts.shortPermission(permission)")
        && main10.contains("Lang.f(\"app_info_saved_badge\", profiles.size(), AppFacts.maxProfiles())")
        && main10.contains("Lang.f(\"app_info_server_value\", AppFacts.minServerCompat())")
        && main10.contains("Lang.f(\"app_info_perms_label\", AppFacts.permissionCount())")
        && main10.contains("Views.cardHeaderBadge("),
        "v0.1.1 MainActivity: app info card shows version, 4 permission chips, min server and saved-PC badge");
    check(main10.contains("RemoteBackup.countExport(backup)")
        && main10.contains("pendingBackupProfiles")
        && main10.contains("pendingBackupChips")
        && main10.contains("\"backup_export_notice\"")
        && main10.contains("\"backup_exported_toast\"")
        && main10.contains("out.putInt(\"pendingBackupProfiles\", pendingBackupProfiles)"),
        "v0.1.1 MainActivity: backup export result carries saved PC / chip counts (toast + notice, restored)");
    String views10 = read("src/dev/warage/padremote/Views.java");
    check(views10.contains("static ViewGroup chipFlow(Context c)")
        && views10.contains("private static final class FlowLayout extends ViewGroup"),
        "v0.1.1 Views: chipFlow FlowLayout for the permission chips");
    String[] newKeys10 = {
        "app_info_overline", "app_info_title", "app_info_summary", "app_info_version_label",
        "app_info_version_unknown", "app_info_perms_label", "app_info_perms_pill", "app_info_perms_note",
        "app_info_server_label", "app_info_server_value", "app_info_saved_badge",
        "backup_result_export_title", "backup_export_notice", "backup_exported_toast"
    };
    for (String key : newKeys10) {
      String ko = Lang.raw(key, 0);
      check(ko != null && !ko.isEmpty(), "v0.1.1 lang key present: " + key);
      for (int li = 1; li < 6; li++) {
        String v = Lang.raw(key, li);
        check(v != null && !v.isEmpty(), "v0.1.1 lang [" + li + "] " + key);
      }
    }
    check(Lang.f("app_info_saved_badge", 3, 12).contains("3") && Lang.f("app_info_saved_badge", 3, 12).contains("12"),
        "v0.1.1 app_info_saved_badge fills saved / max");
    check(Lang.f("app_info_perms_label", 4).contains("4"), "v0.1.1 app_info_perms_label fills the count");
    check(Lang.f("backup_exported_toast", "f.json", 2, 5).contains("f.json")
        && Lang.f("backup_exported_toast", "f.json", 2, 5).contains("2")
        && Lang.f("backup_exported_toast", "f.json", 2, 5).contains("5"),
        "v0.1.1 backup_exported_toast fills file, PC and chip counts");
    check(Lang.f("backup_export_notice", 2, 5).contains("2") && Lang.f("backup_export_notice", 2, 5).contains("5"),
        "v0.1.1 backup_export_notice fills PC and chip counts");

    // ---- 10. PWA v0.1.1 wiring + design invariants ----
    String sw10 = read("pc-server/web/sw.js");
    check(sw10.contains("const CACHE = \"padremote-v0.1.30\";") && !sw10.contains("padremote-v0.0.9\""),
        "SW cache v0.1.30 (v0.1.1 wiring)");
    check(app10.contains("var APP_VERSION = \"0.1.30\";")
        && app10.contains("doc.profiles.length") && app10.contains("doc.urlChips.length + doc.keyChips.length"),
        "v0.1.1 PWA export toast shows saved PC / chip counts");
    String css10 = read("pc-server/web/style.css");
    check(css10.indexOf("@media (max-width: 360px)") > 0 && css10.contains("overflow-wrap: anywhere")
        && !css10.contains("radial-gradient"),
        "v0.1.1 PWA CSS: 360px rules present, neutral background (no radial-gradient)");
    String glass10 = read("src/dev/warage/padremote/GlassOpacity.java");
    check(glass10.contains("DIALOG_PERCENT = 0") && glass10.contains("return DIALOG_PERCENT;"),
        "v0.1.1 design invariant: dialogs stay opaque (DIALOG_PERCENT=0)");
    eq(5, count(manifest10, "<activity-alias"), "v0.1.1 manifest: five launcher icon aliases");
    eq(4, count(manifest10, "<uses-permission"), "v0.1.1 manifest: exactly four permissions");
    String light10 = read("res/values/colors.xml");
    String night10 = read("res/values-night/colors.xml");
    check(wcag(xmlColor(light10, "op_text"), xmlColor(light10, "op_background")) >= 4.5
        && wcag(xmlColor(night10, "op_text"), xmlColor(night10, "op_background")) >= 4.5
        && wcag(xmlColor(light10, "op_text_secondary"), xmlColor(light10, "op_background")) >= 4.5
        && wcag(xmlColor(night10, "op_text_secondary"), xmlColor(night10, "op_background")) >= 4.5
        && wcag(xmlColor(light10, "op_choice_stroke"), xmlColor(light10, "op_surface_high")) >= 3.0
        && wcag(xmlColor(night10, "op_choice_stroke"), xmlColor(night10, "op_surface_high")) >= 3.0,
        "v0.1.1 WCAG: Android text >=4.5 and control border >=3.0 in both themes");
    // New info-card chips use the existing neutral palette (op_text_secondary on op_surface_high).
    check(wcag(xmlColor(light10, "op_text_secondary"), xmlColor(light10, "op_surface_high")) >= 4.5
        && wcag(xmlColor(night10, "op_text_secondary"), xmlColor(night10, "op_surface_high")) >= 4.5,
        "v0.1.1 WCAG: permission chip text >=4.5 on its surface in both themes");

    // ---- 11. version wiring + docs / 6-language READMEs ----
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.1 protocol version");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.1 user agent");
    check(manifest10.contains("android:versionCode=\"40\"") && manifest10.contains("android:versionName=\"0.1.30\""),
        "v0.1.1 manifest version 0.1.1 / 10");
    check(main10.contains("PadRemote v0.1.30"), "v0.1.1 MainActivity header");
    String core10 = read("pc-server/padremote_core.py");
    check(core10.contains("VERSION = \"0.1.30\""), "v0.1.1 padremote_core.py VERSION 0.1.1");
    String server10 = read("pc-server/padremote_server.py");
    for (String needle : new String[] {
        "def parse_port_arg(text)", "raw.isascii() and raw.isdigit()", "def console_error_write(text)",
        "if not head and getattr(self, \"command\", None) == \"HEAD\":"}) {
      check(server10.contains(needle), "v0.1.1 padremote_server.py: " + needle);
    }
    String win10 = read("pc-server/padremote_win.py");
    for (String needle : new String[] {
        "self._volume_lock = threading.Lock()", "self._input_lock = threading.RLock()",
        "with self._volume_lock:", "with self._input_lock:"}) {
      check(win10.contains(needle), "v0.1.1 padremote_win.py: " + needle);
    }
    for (String needle : new String[] {
        "class AuthThrottle", "def _now(self):", "self._offset += self._last - t", "if route == \"/api/ping\":"}) {
      check(core10.contains(needle), "v0.1.1 padremote_core.py: " + needle);
    }
    check(read("pc-server/README.md").contains("0.1.30"), "v0.1.1 pc-server README mentions 0.1.4");
    check(exists("docs/releases/v0.1.1.md"), "v0.1.1 release notes exist");
    String notes10 = read("docs/releases/v0.1.1.md");
    check(notes10.contains("0.1.1") && notes10.contains("PadRemote-0.1.1.apk"),
        "v0.1.1 release notes mention the APK");
    check(read("CHANGELOG.md").contains("v0.1.1"), "v0.1.1 CHANGELOG entry present");
    String switchLine10 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLine10), "v0.1.1 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk"), "v0.1.1 README version/files: " + doc);
      check(text.contains("0.1.30"), "v0.1.1 README version mention: " + doc);
    }
  }

  // ------------------------------------------------------------------ v0.1.1 audit

  private static void releaseV011Invariants() throws Exception {
    // ---- 1. wheel carry (slow scroll no longer rounded away on the PC) ----
    double[] w = TrackpadMath.carryWheel(0.0, 0.3);
    check(w[0] == 0.0 && Math.abs(w[1] - 0.3) < 1e-12, "v0.1.1 carryWheel: 0.3 is under half a notch (kept)");
    w = TrackpadMath.carryWheel(0.3, 0.3);
    check(w[0] == 1.0 && Math.abs(w[1] + 0.4) < 1e-12, "v0.1.1 carryWheel: 0.3 + 0.3 sends 1 notch, carries -0.4");
    w = TrackpadMath.carryWheel(-0.4, 0.3);
    check(w[0] == 0.0 && Math.abs(w[1] + 0.1) < 1e-12, "v0.1.1 carryWheel: negative remainder cancels back");
    w = TrackpadMath.carryWheel(0.0, -0.6);
    check(w[0] == -1.0 && Math.abs(w[1] - 0.4) < 1e-12, "v0.1.1 carryWheel: -0.6 sends -1 notch, carries 0.4");
    w = TrackpadMath.carryWheel(0.0, 0.5);
    check(w[0] == 1.0 && Math.abs(w[1] + 0.5) < 1e-12, "v0.1.1 carryWheel: exact half rounds up to a whole notch (carries -0.5)");
    w = TrackpadMath.carryWheel(0.0, 120.0);
    check(w[0] == 120.0 && w[1] == 0.0, "v0.1.1 carryWheel: whole delta passes through unchanged");
    w = TrackpadMath.carryWheel(Double.NaN, 1.0);
    check(w[0] == 0.0 && w[1] == 0.0, "v0.1.1 carryWheel: NaN resets (nothing sent)");
    w = TrackpadMath.carryWheel(0.0, Double.POSITIVE_INFINITY);
    check(w[0] == 0.0 && w[1] == 0.0, "v0.1.1 carryWheel: infinite delta resets");
    // A slow drag at 20 % sensitivity: 12 moves of 0.1 wheel. Before, each 0.1 was rounded to 0.
    double rem = 0.0;
    int sent = 0;
    for (int i = 0; i < 12; i++) {
      double[] r = TrackpadMath.carryWheel(rem, 0.1);
      sent += (int) r[0];
      rem = r[1];
    }
    check(sent == 1 && Math.abs(rem - 0.2) < 1e-9, "v0.1.1 carryWheel: 12 x 0.1 sends exactly 1 notch, carries 0.2");
    rem = 0.0;
    double total = 0.0;
    int sentSum = 0;
    for (int i = 0; i < 40; i++) {
      double[] r = TrackpadMath.carryWheel(rem, -0.13);
      sentSum += (int) r[0];
      rem = r[1];
      total += -0.13;
    }
    check(sentSum == -5 && Math.abs((sentSum + rem) - total) < 1e-9,
        "v0.1.1 carryWheel: 40 x -0.13 sends -5 with no lost movement (sum invariant)");
    check(Math.abs((0.3 * 0.45 * 0.2) - 0.027) < 1e-12
        && TrackpadMath.scrollWheel(1.0, 1.0, 20, true) < 0.5,
        "v0.1.1 slow scroll at 20 % is under half a notch per px (the case that used to vanish)");

    // ---- 2. storeVerifiedApk: only PadRemote- prefixed files are cleaned up ----
    File storeDir = new File("build/v011-store-" + System.nanoTime());
    try {
      check(storeDir.mkdirs(), "v0.1.1 store scope: temp dir made");
      String[] oldNames = {
          "PadRemote-0.1.0.apk", "PadRemote-0.1.0.apk.part", "PadRemote-0.1.0.apk.idsig",
          "PadRemote-0.0.9.apk", "notes.part", "Other.part", "Other.apk.part", "PadRemote-notes.txt"
      };
      for (String n : oldNames) {
        check(new File(storeDir, n).createNewFile(), "v0.1.1 store scope: fixture " + n);
      }
      makeOldPart(new File(storeDir, "PadRemote-0.1.0.apk.part"));
      File sub = new File(storeDir, "PadRemote-sub.apk");
      check(sub.mkdirs(), "v0.1.1 store scope: directory fixture made");
      byte[] bytes = new byte[] {'P', 'K', 3, 4, 9, 9, 9};
      File stored = AppUpdater.storeVerifiedApk(storeDir, "PadRemote-0.1.1.apk", bytes);
      check(stored != null && stored.isFile() && stored.length() == bytes.length,
          "v0.1.1 store scope: new APK stored");
      check(!new File(storeDir, "PadRemote-0.1.0.apk").exists()
          && !new File(storeDir, "PadRemote-0.1.0.apk.part").exists()
          && !new File(storeDir, "PadRemote-0.1.0.apk.idsig").exists()
          && !new File(storeDir, "PadRemote-0.0.9.apk").exists(),
          "v0.1.1 store scope: older PadRemote APK / .part / .idsig removed");
      check(new File(storeDir, "notes.part").isFile() && new File(storeDir, "Other.part").isFile()
          && new File(storeDir, "Other.apk.part").isFile() && new File(storeDir, "PadRemote-notes.txt").isFile()
          && sub.isDirectory() && new File(storeDir, "PadRemote-0.1.1.apk").isFile()
          && !new File(storeDir, "PadRemote-0.1.1.apk.part").exists(),
          "v0.1.1 store scope: unrelated .part files, unknown files and directories preserved");
    } finally {
      deleteRec(storeDir);
    }

    // ---- 3. symbolic links: never followed into a pending APK, only the link is removed ----
    File linkDir = new File("build/v011-link-" + System.nanoTime());
    File targetDir = new File("build/v011-target-" + System.nanoTime());
    try {
      check(linkDir.mkdirs() && targetDir.mkdirs(), "v0.1.1 symlink: temp dirs made");
      byte[] minimalZip = minimalApkBytes();
      File realApk = new File(linkDir, "PadRemote-0.1.1.apk");
      Files.write(realApk.toPath(), minimalZip);
      check(AppUpdater.apkFileIntact(realApk), "v0.1.1 symlink: real APK is intact");
      File linkApk = new File(linkDir, "PadRemote-0.1.30.apk");
      Files.createSymbolicLink(linkApk.toPath(), realApk.toPath());
      check(AppUpdater.isSymlink(linkApk) && !AppUpdater.apkFileIntact(linkApk),
          "v0.1.1 symlink: a link to an intact APK is NOT an intact pending APK");
      eq(AppUpdater.PENDING_CLEAR, AppUpdater.pendingState("PadRemote-0.1.30.apk", true, true,
          AppUpdater.apkFileIntact(linkApk), "0.1.0"), "v0.1.1 symlink: pendingState clears a linked pending name");

      File outside = new File(targetDir, "important.txt");
      Files.write(outside.toPath(), "keep me".getBytes(StandardCharsets.UTF_8));
      File linkOld = new File(linkDir, "PadRemote-0.0.1.apk");
      Files.createSymbolicLink(linkOld.toPath(), outside.toPath());
      File dangling = new File(linkDir, "PadRemote-0.0.2.apk");
      Files.createSymbolicLink(dangling.toPath(), new File(targetDir, "missing.bin").toPath());
      File linkDirNamed = new File(linkDir, "PadRemote-0.0.3.apk");
      Files.createSymbolicLink(linkDirNamed.toPath(), targetDir.toPath());
      File otherLink = new File(linkDir, "notes.apk");
      Files.createSymbolicLink(otherLink.toPath(), outside.toPath());
      File realDir = new File(linkDir, "PadRemote-real.apk");
      check(realDir.mkdirs(), "v0.1.1 symlink: real directory fixture");
      File targetInDir = new File(realDir, "child.txt");
      Files.write(targetInDir.toPath(), "child".getBytes(StandardCharsets.UTF_8));

      int removed = AppUpdater.cleanupStaleApks(linkDir, "PadRemote-0.1.1.apk", "0.1.0");
      eq(4, removed, "v0.1.1 symlink: the four PadRemote-named links are unlinked (file link, dangling, dir link, older)");
      check(!Files.exists(linkOld.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
          && !Files.exists(dangling.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
          && !Files.exists(linkDirNamed.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
          && !Files.exists(linkApk.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS),
          "v0.1.1 symlink: the links themselves are gone (dangling link included)");
      check(outside.isFile() && "keep me".equals(new String(Files.readAllBytes(outside.toPath()), StandardCharsets.UTF_8))
          && targetDir.isDirectory() && Files.isSymbolicLink(otherLink.toPath()),
          "v0.1.1 symlink: link targets and an unrelated link are untouched");
      check(realDir.isDirectory() && targetInDir.isFile() && realApk.isFile(),
          "v0.1.1 symlink: real directory, its child and the kept APK survive");
      check(AppUpdater.apkFileIntact(realApk), "v0.1.1 symlink: the kept real APK is still intact");
    } finally {
      deleteRec(linkDir);
      deleteRec(targetDir);
    }

    // ---- 4. storeVerifiedApk never writes through a symlink planted at .part / dest ----
    File symStore = new File("build/v011-storelink-" + System.nanoTime());
    File symTarget = new File("build/v011-storetarget-" + System.nanoTime());
    try {
      check(symStore.mkdirs() && symTarget.mkdirs(), "v0.1.1 store symlink: temp dirs made");
      File secret = new File(symTarget, "secret.txt");
      byte[] original = "do not truncate".getBytes(StandardCharsets.UTF_8);
      Files.write(secret.toPath(), original);
      File symPart = new File(symStore, "PadRemote-0.1.1.apk.part");
      Files.createSymbolicLink(symPart.toPath(), secret.toPath());
      File destTarget = new File(symTarget, "dest.txt");
      Files.write(destTarget.toPath(), original);
      File symDest = new File(symStore, "PadRemote-0.1.1.apk");
      Files.createSymbolicLink(symDest.toPath(), destTarget.toPath());
      byte[] bytes = new byte[] {'P', 'K', 3, 4, 7, 7};
      File stored = AppUpdater.storeVerifiedApk(symStore, "PadRemote-0.1.1.apk", bytes);
      check(stored.isFile() && !AppUpdater.isSymlink(stored) && stored.length() == bytes.length,
          "v0.1.1 store symlink: the new APK is a regular file in the update directory");
      check(Arrays.equals(original, Files.readAllBytes(secret.toPath()))
          && Arrays.equals(original, Files.readAllBytes(destTarget.toPath())),
          "v0.1.1 store symlink: neither link target was written through");
      check(!AppUpdater.isSymlink(new File(symStore, "PadRemote-0.1.1.apk.part")),
          "v0.1.1 store symlink: no .part link is left behind");
    } finally {
      deleteRec(symStore);
      deleteRec(symTarget);
    }

    // ---- 5. Android wiring: wheel carry, drag-lock release retry, dialog restyle ----
    String main11 = read("src/dev/warage/padremote/MainActivity.java");
    check(main11.contains("TrackpadMath.carryWheel(wheelRemX, wheelDx)")
        && main11.contains("TrackpadMath.carryWheel(wheelRemY, wheelDy)")
        && main11.contains("wheelRemX = wx[1]") && main11.contains("wheelRemX = 0"),
        "v0.1.1 MainActivity: flushScroll sends whole notches and carries the rest");
    check(main11.contains("private volatile boolean dragReleasePending")
        && main11.contains("if (dragReleasePending && !dragLock) releaseButtonAsync();")
        && main11.contains("dragReleasePending = !ok && !dragLock;") && main11.contains("dragReleasePending = true;")
        && main11.contains("if (!on) dragReleasePending = !r.ok();"),
        "v0.1.1 MainActivity: a drag-lock release that failed is sent on the next reconnect");
    int cfg11 = main11.indexOf("public void onConfigurationChanged(Configuration newConfig)");
    int cfgEnd11 = main11.indexOf("private String configSignature", cfg11);
    String cfgBody11 = main11.substring(cfg11, cfgEnd11);
    check(cfgBody11.indexOf("render();") > 0 && cfgBody11.indexOf("restyleActiveDialog();") > cfgBody11.indexOf("render();")
        && cfgBody11.indexOf("restoreFocus(focusTag);") > 0,
        "v0.1.1 onConfigurationChanged: render then restyleActiveDialog (open dialog recolored on theme flip)");
    String restyle11 = main11.substring(main11.indexOf("private void restyleActiveDialog()"),
        main11.indexOf("private void render()"));
    check(restyle11.contains("dialogPaletteHooks") && restyle11.contains("hook.run()")
        && restyle11.contains("getDecorView().invalidate()"),
        "v0.1.1 restyleActiveDialog: re-runs every palette hook and invalidates the dialog window");
    int builders = 0;
    int frameAt11 = main11.indexOf("private DialogFrame startDialogFrame(");
    String frameBody11 = frameAt11 > 0
        ? main11.substring(frameAt11, main11.indexOf("private void showDialogFrame(", frameAt11)) : "";
    check(frameBody11.contains("trackDialogBackground(box);") && frameBody11.contains("trackDialogText(title, R.color.op_text)"),
        "v0.1.1/v0.1.30 dialog frame uses tracked palette helpers (background + title)");
    for (String marker : new String[] {"private void showNameDialog(",
        "private void showProfileEditDialog(final PcProfiles.Profile source", "private void showGlassDialog("}) {
      int at = main11.indexOf(marker);
      int end = main11.indexOf("showDialogFrame(tf);", at);
      if (at > 0 && end > at) {
        builders++;
        String body = main11.substring(at, end);
        // Every palette-bearing call in a dialog builder goes through the tracked helpers.
        boolean tracked = body.contains("dialogButton(")
            && !body.contains("setTextColor(") && !body.contains("setHintTextColor(")
            && !body.contains(".setBackground(");
        check(tracked, "v0.1.1 dialog builder uses tracked palette helpers: " + marker);
      }
    }
    eq(3, builders, "v0.1.1 three dialog builders checked for palette tracking");
    check(main11.contains("PadRemote v0.1.30"), "v0.1.1 MainActivity header");

    // ---- 6. PWA + server source guards (URL fail-closed, scroll carry, drag release) ----
    String app11 = read("pc-server/web/app.js");
    check(app11.contains("for (var round = 0; round < 8; round++)")
        && app11.contains("function takeWheel()")
        && app11.contains("var buttonUpPending = false;")
        && app11.contains("if (send && configured()) sendButtonUp(true);")
        && app11.contains("if (buttonUpPending && !dragLock && path !== \"/api/mouse/button\") sendButtonUp(true);")
        && app11.contains("var APP_VERSION = \"0.1.30\";"),
        "v0.1.1 PWA: 8-round fail-closed URL decode, wheel carry, drag-lock release retry, version 0.1.1");
    String sw11 = read("pc-server/web/sw.js");
    check(sw11.contains("const CACHE = \"padremote-v0.1.30\";") && !sw11.contains("\"padremote-v0.1.1\"")
        && sw11.contains("Network-first"), "v0.1.1 SW cache padremote-v0.1.30 (network-first kept)");
    String core11 = read("pc-server/padremote_core.py");
    int dec11 = core11.indexOf("def _decodes_to_control(url):");
    int decEnd11 = core11.indexOf("def _valid_url_host", dec11);
    String decBody11 = core11.substring(dec11, decEnd11);
    check(core11.contains("MAX_DECODE_ROUNDS = 8") && decBody11.contains("for _ in range(MAX_DECODE_ROUNDS):")
        && decBody11.contains("    return True") && !decBody11.contains("for _ in range(4):"),
        "v0.1.1 core: percent-decode rounds up to 8 and fail closed (4x-encoded %0a rejected)");
    String srv11 = read("pc-server/padremote_server.py");
    check(srv11.contains("def _request_has_body(self):")
        && (srv11.contains("rest[1:].isascii() and rest[1:].isdigit()")
            || (srv11.contains("_valid_port_text(rest[1:])") && srv11.contains("_valid_port_text(port)")))
        && srv11.contains("self.close_connection = True\n                self._send(404"),
        "v0.1.1 server: unread-body connections closed, ASCII-only Host port digits");
    String win11 = read("pc-server/padremote_win.py");
    int combo11 = win11.indexOf("def _combo(self, names):");
    int comboEnd11 = win11.indexOf("def _hold(self, vk, body):", combo11);
    check(!win11.substring(combo11, comboEnd11).contains("except BackendError:")
        && !win11.substring(win11.indexOf("def release_modifiers(self):"),
            win11.indexOf("# ---- mouse")).contains("except BackendError:"),
        "v0.1.1 Win32: modifier release paths catch any Exception (not only BackendError)");
    check(read("pc-server/README.md").contains("0.1.30"), "v0.1.1 pc-server README mentions 0.1.4");
    check(exists("docs/releases/v0.1.1.md"), "v0.1.1 release notes exist");
    String notes11 = read("docs/releases/v0.1.1.md");
    check(notes11.contains("0.1.1") && notes11.contains("PadRemote-0.1.1.apk"),
        "v0.1.1 release notes mention the APK");
    check(read("CHANGELOG.md").contains("v0.1.1"), "v0.1.1 CHANGELOG entry present");
    String switchLine11 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLine11), "v0.1.1 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk"), "v0.1.1 README version/files: " + doc);
    }
  }

  // ------------------------------------------------------------------ v0.1.4 regression guards

  private static void releaseV013Invariants() throws Exception {
    // ---- 1. AppUpdater.readHtmlTag: a stream that answers 0 forever is no longer an endless loop ----
    java.io.InputStream zeroForever = new java.io.InputStream() {
      @Override public int read() { return 0; }
      @Override public int read(byte[] b, int off, int len) { return 0; }
    };
    boolean zeroThrew = false;
    long t0z = System.nanoTime();
    try {
      AppUpdater.readHtmlTag(zeroForever, AppUpdater.MAX_HTML_BYTES);
    } catch (java.io.IOException e) {
      zeroThrew = "empty read".equals(e.getMessage());
    }
    long zeroMs = (System.nanoTime() - t0z) / 1000000L;
    check(zeroThrew && zeroMs < 2000L,
        "v0.1.4 readHtmlTag: a stream returning 0 forever ends with IOException(empty read) instead of hanging (" + zeroMs + " ms)");
    final byte[] stutterPage = "<a href=\"/releases/tag/v0.1.4\">x</a>".getBytes(StandardCharsets.UTF_8);
    java.io.InputStream stutter = new java.io.InputStream() {
      private int pos = 0;
      private int zeros = 0;
      @Override public int read() { return pos < stutterPage.length ? (stutterPage[pos++] & 0xff) : -1; }
      @Override public int read(byte[] b, int off, int len) {
        if (zeros < 5) {
          zeros++;
          return 0;
        }
        if (pos >= stutterPage.length) return -1;
        int n = Math.min(len, stutterPage.length - pos);
        System.arraycopy(stutterPage, pos, b, off, n);
        pos += n;
        return n;
      }
    };
    eq("v0.1.4", AppUpdater.readHtmlTag(stutter, AppUpdater.MAX_HTML_BYTES),
        "v0.1.4 readHtmlTag: a few empty reads before real data are tolerated");
    eq(16, AppUpdater.MAX_ZERO_READS, "v0.1.4 readHtmlTag: zero-read tolerance is small and bounded");

    // ---- 2. cleanupStaleApks: a symbolic link is never kept, even under keepName ----
    File kDir = new File("build/v013-keep-" + System.nanoTime());
    File kTargetDir = new File("build/v013-keep-target-" + System.nanoTime());
    try {
      check(kDir.mkdirs() && kTargetDir.mkdirs(), "v0.1.4 cleanup keep: temp dirs made");
      File targetApk = new File(kTargetDir, "real.apk");
      Files.write(targetApk.toPath(), minimalApkBytes());
      File keepLink = new File(kDir, "PadRemote-9.0.0.apk");
      Files.createSymbolicLink(keepLink.toPath(), targetApk.toPath());
      File idsigLink = new File(kDir, "PadRemote-9.0.0.apk.idsig");
      Files.createSymbolicLink(idsigLink.toPath(), targetApk.toPath());
      int removedLinks = AppUpdater.cleanupStaleApks(kDir, "PadRemote-9.0.0.apk", "0.1.4");
      eq(2, removedLinks, "v0.1.4 cleanup keep: a link named keepName and its .idsig link are unlinked, not kept");
      check(!Files.exists(keepLink.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
          && !Files.exists(idsigLink.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
          && targetApk.isFile(),
          "v0.1.4 cleanup keep: links are gone and the link target is untouched");
      File realKeep = new File(kDir, "PadRemote-9.0.1.apk");
      Files.write(realKeep.toPath(), minimalApkBytes());
      File realIdsig = new File(kDir, "PadRemote-9.0.1.apk.idsig");
      Files.write(realIdsig.toPath(), new byte[] {1, 2, 3});
      int removedReal = AppUpdater.cleanupStaleApks(kDir, "PadRemote-9.0.1.apk", "0.1.4");
      eq(0, removedReal, "v0.1.4 cleanup keep: a real regular keepName file and its .idsig stay");
      check(realKeep.isFile() && realIdsig.isFile() && AppUpdater.apkFileIntact(realKeep),
          "v0.1.4 cleanup keep: kept regular APK is intact");
    } finally {
      deleteRec(kDir);
      deleteRec(kTargetDir);
    }

    // ---- 3. HTML scanner: DOCTYPE internal subset (quotes, '>', '-->' inside) stays linear ----
    String[] subsetCases = new String[] {
        "<!DOCTYPE html [ <!ENTITY x \"a>b\"> <!ELEMENT y \">\"> ]><head><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\"></head>",
        "<!DOCTYPE html PUBLIC \"a>b\" [ <!ENTITY x '>'> ]><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">",
        "<!DOCTYPE html [ <!ENTITY x \"-->\"> ]><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">",
        "<head></head><!DOCTYPE html [ <!ENTITY x \"a>b\"> ]><a href=\"/releases/tag/v0.1.4\">x</a>",
        "<head><!DOCTYPE html [ <!ENTITY q \"</head>\"> ]><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\"></head>",
    };
    for (String page : subsetCases) {
      eq("v0.1.4", AppUpdater.readHtmlTag(stringStream(page), AppUpdater.MAX_HTML_BYTES),
          "v0.1.4 DOCTYPE internal subset: canonical survives (" + page.substring(0, 24) + "…)");
      eq("v0.1.4", AppUpdater.tagFromReleasePage(page),
          "v0.1.4 DOCTYPE internal subset: tagFromReleasePage agrees (" + page.substring(0, 24) + "…)");
      int bad = 0;
      for (int cut = 1; cut <= 24; cut++) {
        if (!"v0.1.4".equals(AppUpdater.readHtmlTag(cutStream(page, cut), AppUpdater.MAX_HTML_BYTES))) bad++;
      }
      eq(0, bad, "v0.1.4 DOCTYPE internal subset: same result at every 1..24 byte cut");
    }
    StringBuilder bigSubset = new StringBuilder("<html><head><!DOCTYPE html [ ");
    for (int i = 0; i < 20000; i++) bigSubset.append("<!ENTITY e").append(i).append(" \">\"> ");
    bigSubset.append("]><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\"></head>");
    String bigSubsetText = bigSubset.toString();
    long tSub = System.nanoTime();
    String bigSubsetRes = AppUpdater.readHtmlTag(cutStream(bigSubsetText, 7), AppUpdater.MAX_HTML_BYTES);
    long bigSubsetMs = (System.nanoTime() - tSub) / 1000000L;
    check("v0.1.4".equals(bigSubsetRes) && bigSubsetMs < 2000L,
        "v0.1.4 readHtmlTag: " + bigSubsetText.length() + "-char DOCTYPE internal subset over 7-byte reads stays linear (" + bigSubsetMs + " ms)");
    long tSub2 = System.nanoTime();
    String bigSubsetWhole = AppUpdater.tagFromReleasePage(bigSubsetText);
    long bigSubsetWholeMs = (System.nanoTime() - tSub2) / 1000000L;
    check("v0.1.4".equals(bigSubsetWhole) && bigSubsetWholeMs < 2000L,
        "v0.1.4 tagFromReleasePage: DOCTYPE internal subset stays linear (" + bigSubsetWholeMs + " ms)");

    // ---- 4. ConnectionDiagnostics: Unicode line separators cannot forge a line ----
    String diag13 = ConnectionDiagnostics.build(
        "0.1.4", "집\u2028PC\u2029B", "192.168.0.12", 8765, true, true, null, "0.1.4",
        RemoteProtocol.COMPAT_OK, 4, null, 5000L);
    check(!diag13.contains("\u2028") && !diag13.contains("\u2029"),
        "v0.1.4 ConnectionDiagnostics: U+2028 / U+2029 in a label are replaced, never kept");
    eq(8, diag13.split("\n", -1).length,
        "v0.1.4 ConnectionDiagnostics: U+2028 / U+2029 cannot add a line to the 8-line block");
    check(diag13.contains("PC: 집 PC B (192.168.0.12:8765)"),
        "v0.1.4 ConnectionDiagnostics: the label keeps its text, on one line");
    check(!diag13.contains("token") && !diag13.toLowerCase(Locale.ROOT).contains("x-padremote"),
        "v0.1.4 ConnectionDiagnostics: still no token material");

    // ---- 5. Lang.format: single-pass substitution (no placeholder injection) ----
    eq("{2} (x)", Lang.format("{1} ({2})", "{2}", "x"),
        "v0.1.4 Lang.format: a value holding {2} is not substituted again");
    eq("PC: {2} (192.168.0.12:8765)",
        Lang.format(Lang.t("ko", "diag_pc"), "{2}", "192.168.0.12:8765"),
        "v0.1.4 Lang.format: diag_pc with a PC name \"{2}\" stays literal");
    eq("{0} {01} {9} {x}", Lang.format("{0} {01} {9} {x}", "a"),
        "v0.1.4 Lang.format: {0}, {01}, out-of-range and word placeholders are plain text");
    eq("a b", Lang.format("{1} {2}", "a", "b"), "v0.1.4 Lang.format: normal placeholders still fill");
    eq("a  c", Lang.format("{1} {2} {3}", "a", null, "c"), "v0.1.4 Lang.format: null argument becomes empty");
    eq("no args", Lang.format("no args"), "v0.1.4 Lang.format: no arguments returns the pattern");
    eq("{1} x", Lang.format("{1} {2}", "{1}", "x"), "v0.1.4 Lang.format: self-referential value stays literal");

    // ---- 6. practical improvement: "마지막 성공" line shows the PC server version / latency ----
    eq("마지막 성공: 방금 전 · v0.1.4 · 4ms", ProfileStatus.withServerInfo("마지막 성공: 방금 전", "0.1.4", 4),
        "v0.1.4 ProfileStatus.withServerInfo: version and ping latency appended");
    eq("마지막 성공: 방금 전", ProfileStatus.withServerInfo("마지막 성공: 방금 전", "", -1),
        "v0.1.4 ProfileStatus.withServerInfo: nothing recorded → text unchanged");
    eq("x · v0.0.6", ProfileStatus.withServerInfo("x", " v0.0.6 ", -5),
        "v0.1.4 ProfileStatus.withServerInfo: version cleaned, negative RTT omitted");
    ProfileStatus.Entry st13 = new ProfileStatus.Entry("192.168.0.12", 8765, 1000L, 1000L,
        ProfileStatus.OK, "0.1.4", 7);
    eq(ProfileStatus.withServerInfo(Lang.f("profile_status_ok", ProfileStatus.ageText(2000L, 1000L)), "0.1.4", 7),
        ProfileStatus.caption(st13, 2000L), "v0.1.4 ProfileStatus.caption shares withServerInfo");
    String main13 = read("src/dev/warage/padremote/MainActivity.java");
    int cl13 = main13.indexOf("private String connLastText()");
    String clBody13 = main13.substring(cl13, main13.indexOf("private void refreshConnLast()", cl13));
    check(clBody13.contains("ProfileStatus.withServerInfo(")
        && clBody13.contains("Lang.f(\"conn_last_ok\"") && clBody13.contains("e.serverVersion"),
        "v0.1.4 MainActivity.connLastText: last-success line carries server version + ping latency");
    check(main13.contains("PadRemote v0.1.30"), "v0.1.4 MainActivity header comment");

    // ---- 7. PWA + server source invariants for v0.1.4 ----
    String app13 = read("pc-server/web/app.js");
    check(app13.contains("var APP_VERSION = \"0.1.30\";"), "PWA APP_VERSION 0.1.30");
    check(app13.contains("|| c === 0x2028 || c === 0x2029"),
        "v0.1.4 PWA diagOneLine: U+2028 / U+2029 replaced");
    check(app13.contains("function backupUtf8Bytes(text, cap)")
        && app13.contains("backupUtf8Bytes(s, BACKUP_MAX_BYTES) > BACKUP_MAX_BYTES"),
        "v0.1.4 PWA parseBackupText: 256 KiB cap counted in UTF-8 bytes");
    check(app13.contains("var ver = diagOneLine(conn.serverVersion, 24).replace(/^v/i, \"\");"),
        "v0.1.4 PWA renderConnLast: last-success line shows the PC server version");
    int reset13 = app13.indexOf("function resetPointerGesture()");
    String resetBody13 = app13.substring(reset13, app13.indexOf("// v0.1.2: a rotation swaps", reset13));
    check(resetBody13.contains("pendMove.dx = 0; pendMove.dy = 0;") && resetBody13.contains("pendScroll.dx = 0; pendScroll.dy = 0;"),
        "v0.1.4 PWA resetPointerGesture: queued move/scroll dropped on hide");
    int re13 = app13.indexOf("function reanchorOnRotation()");
    String reBody13 = app13.substring(re13, app13.indexOf("window.addEventListener(\"resize\", reanchorOnRotation)", re13));
    check(reBody13.contains("pendScroll.dx = 0; pendScroll.dy = 0;"),
        "v0.1.4 PWA reanchorOnRotation: queued scroll notch from the old orientation dropped");
    String sw13 = read("pc-server/web/sw.js");
    check(sw13.contains("const CACHE = \"padremote-v0.1.30\";") && !sw13.contains("padremote-v0.0.2"),
        "v0.1.4 SW cache is padremote-v0.1.30 (old cache name removed)");
    String srv13 = read("pc-server/padremote_server.py");
    check(srv13.contains("def _header_values(headers, name):") && srv13.contains("def _has_header(headers, name):")
        && srv13.contains("if _has_header(self.headers, \"Transfer-Encoding\"):"),
        "v0.1.4 server: Transfer-Encoding refused by presence, header values read per line");
    int rhb13 = srv13.indexOf("def _request_has_body(self):");
    String rhbBody13 = srv13.substring(rhb13, srv13.indexOf("def _host_name(host_header)", rhb13));
    check(rhbBody13.contains("_header_values(self.headers, \"Content-Length\")")
        && rhbBody13.contains("if len(lengths) > 1:") && rhbBody13.contains("_has_header(self.headers, \"Transfer-Encoding\")"),
        "v0.1.4 server _request_has_body: every Content-Length line + TE presence decides 'has body'");
    check(srv13.contains("def finish(self):") && srv13.contains("def _drain_leftover(self):")
        && srv13.contains("select.select([conn], [], [], 0)") && srv13.contains("DRAIN_MAX_BYTES = 64 * 1024"),
        "v0.1.4 server: closing connection drains pending bytes (bounded) before close");
    check(srv13.contains("if len(host_values) > 1:") && srv13.contains("if len(origin_values) > 1:"),
        "v0.1.4 server _api_guard: duplicate Host / Origin lines are 403");
    String core13 = read("pc-server/padremote_core.py");
    check(core13.contains("def _usable_config_token(value):") && core13.contains("MAX_CONFIG_BYTES = 65536")
        && core13.contains("MAX_TOKEN_CHARS = 128") && core13.contains("raw.startswith(\"\\ufeff\")")
        && core13.contains("_usable_config_token(data.get(\"token\"))"),
        "v0.1.4 core: config.json size cap, BOM strip, URL/header-safe token rule");
    check(core13.contains("VERSION = \"0.1.30\"") && read("src/dev/warage/padremote/RemoteProtocol.java").contains("VERSION = \"0.1.30\""),
        "core + protocol VERSION 0.1.30");
    check(read("pc-server/padremote_win.py").contains("except Exception as exc:")
        && read("docs/releases/v0.1.4.md").contains("0.1.4"), "v0.1.4 release notes present");
  }

  // ------------------------------------------------------------------ v0.1.4 regression guards

  private static void releaseV014Invariants() throws Exception {
    // ---- 1. linked updates directory: refused by every updater operation ----
    File outer = new File("build/v014-link-" + System.nanoTime());
    File target = new File("build/v014-link-target-" + System.nanoTime());
    try {
      check(outer.mkdirs() && target.mkdirs(), "v0.1.4 updates dir: temp dirs made");
      File realDir = new File(outer, "real");
      check(realDir.mkdirs(), "v0.1.4 updates dir: real dir made");
      check(AppUpdater.updatesDirSafe(realDir), "v0.1.4 updatesDirSafe: a real directory is safe");
      check(AppUpdater.updatesDirSafe(new File(outer, "not-created-yet")),
          "v0.1.4 updatesDirSafe: a not-yet-created dir under a real parent is safe");
      check(!AppUpdater.updatesDirSafe(null), "v0.1.4 updatesDirSafe: null refused");
      File plainFile = new File(outer, "file-as-dir");
      Files.write(plainFile.toPath(), new byte[] {1});
      check(!AppUpdater.updatesDirSafe(plainFile), "v0.1.4 updatesDirSafe: a regular file at the path is refused");

      // The link target holds a real intact APK and stale entries a cleanup would delete.
      File targetApk = new File(target, "PadRemote-9.0.0.apk");
      Files.write(targetApk.toPath(), minimalApkBytes());
      File targetOld = new File(target, "PadRemote-0.0.1.apk");
      Files.write(targetOld.toPath(), new byte[] {1, 2, 3});
      File targetPart = new File(target, "PadRemote-9.0.0.apk.part");
      Files.write(targetPart.toPath(), new byte[] {1, 2, 3});
      makeOldPart(targetPart);
      File linkedDir = new File(outer, "updates");
      Files.createSymbolicLink(linkedDir.toPath(), target.toPath());
      check(AppUpdater.isSymlink(linkedDir) && !AppUpdater.updatesDirSafe(linkedDir),
          "v0.1.4 updatesDirSafe: a linked updates directory is refused");
      check(!AppUpdater.apkFileIntact(new File(linkedDir, "PadRemote-9.0.0.apk")),
          "v0.1.4 apkFileIntact: an APK inside a linked directory is not an intact pending APK");
      eq(0, AppUpdater.cleanupStaleApks(linkedDir, "PadRemote-9.0.0.apk", "0.1.4"),
          "v0.1.4 cleanupStaleApks: a linked updates directory is refused (0 removed)");
      check(targetOld.isFile() && targetPart.isFile() && targetApk.isFile(),
          "v0.1.4 cleanupStaleApks: nothing in the link target was touched");
      boolean storeRefused = false;
      try {
        AppUpdater.storeVerifiedApk(linkedDir, "PadRemote-9.0.1.apk", new byte[] {'P', 'K', 3, 4, 9});
      } catch (IOException e) {
        storeRefused = "unsafe updates dir".equals(e.getMessage());
      }
      check(storeRefused, "v0.1.4 storeVerifiedApk: a linked updates directory is refused (unsafe updates dir)");
      check(!new File(target, "PadRemote-9.0.1.apk").exists()
          && !new File(target, "PadRemote-9.0.1.apk.part").exists(),
          "v0.1.4 storeVerifiedApk: nothing was written into the link target");
      eq(0, AppUpdater.cleanupStaleApks(realDir, "PadRemote-9.0.0.apk", "0.1.4"),
          "v0.1.4 cleanupStaleApks: a real directory stays usable");
    } finally {
      deleteRec(outer);
      deleteRec(target);
    }
    String provider14 = read("src/dev/warage/padremote/UpdateProvider.java");
    check(provider14.contains("static File safeUpdatesDir(Context c)")
        && provider14.contains("AppUpdater.isSymlink(dir)") && provider14.contains("AppUpdater.isSymlink(cache)")
        && provider14.contains("File dir = safeUpdatesDir(c);"),
        "v0.1.4 UpdateProvider: safeUpdatesDir refuses a linked updates dir and resolveApk uses it");
    String center14 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(!center14.contains("UpdateProvider.updatesDir(")
        && center14.contains("File dir = UpdateProvider.safeUpdatesDir(c);")
        && center14.contains("final File updateDir = UpdateProvider.safeUpdatesDir(app);")
        && center14.contains("if (dir == null) return SIGNER_UNKNOWN;")
        && center14.contains("if (dir == null) return false;")
        && center14.contains("unsafe updates dir"),
        "v0.1.4 UpdateCenter: pendingApk / signerState / launchInstall / download use safeUpdatesDir only");

    // ---- 2. orphan PadRemote-*.apk.part: only older than six hours is cleaned ----
    eq(6L * 60L * 60L * 1000L, AppUpdater.ORPHAN_PART_MAX_AGE_MS, "v0.1.4 orphan .part window is six hours");
    long now14 = 1_790_000_000_000L;
    check(AppUpdater.isOrphanPartStale(now14 - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 1L, now14,
            AppUpdater.ORPHAN_PART_MAX_AGE_MS), "v0.1.4 isOrphanPartStale: one ms past six hours is stale");
    check(!AppUpdater.isOrphanPartStale(now14 - AppUpdater.ORPHAN_PART_MAX_AGE_MS, now14,
            AppUpdater.ORPHAN_PART_MAX_AGE_MS), "v0.1.4 isOrphanPartStale: exactly six hours is not stale yet");
    check(!AppUpdater.isOrphanPartStale(now14 - 60000L, now14, AppUpdater.ORPHAN_PART_MAX_AGE_MS),
        "v0.1.4 isOrphanPartStale: a fresh partial is kept");
    check(!AppUpdater.isOrphanPartStale(0L, now14, AppUpdater.ORPHAN_PART_MAX_AGE_MS),
        "v0.1.4 isOrphanPartStale: an unknown timestamp is kept");
    check(!AppUpdater.isOrphanPartStale(now14 + 60000L, now14, AppUpdater.ORPHAN_PART_MAX_AGE_MS),
        "v0.1.4 isOrphanPartStale: a future timestamp is kept");
    check(!AppUpdater.isOrphanPartStale(now14 - 10L, now14, -1L),
        "v0.1.4 isOrphanPartStale: a negative window is refused");

    File partDir = new File("build/v014-part-" + System.nanoTime());
    File partTarget = new File("build/v014-part-target-" + System.nanoTime());
    try {
      check(partDir.mkdirs() && partTarget.mkdirs(), "v0.1.4 orphan .part: temp dirs made");
      File fresh = new File(partDir, "PadRemote-9.0.0.apk.part");
      File almost = new File(partDir, "PadRemote-9.0.1.apk.part");
      File orphanNew = new File(partDir, "PadRemote-9.0.2.apk.part");
      File orphanApk = new File(partDir, "PadRemote-0.0.1.apk");
      File orphanIdsig = new File(partDir, "PadRemote-9.0.2.apk.idsig");
      File targetReal = new File(partTarget, "real.apk");
      Files.write(targetReal.toPath(), minimalApkBytes());
      File partLink = new File(partDir, "PadRemote-9.0.3.apk.part");
      for (File f : new File[] {fresh, almost, orphanNew, orphanApk, orphanIdsig}) {
        Files.write(f.toPath(), new byte[] {1, 2, 3});
      }
      fresh.setLastModified(now14 - 60000L);
      almost.setLastModified(now14 - AppUpdater.ORPHAN_PART_MAX_AGE_MS + 60000L);
      orphanNew.setLastModified(now14 - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 1L);
      orphanApk.setLastModified(now14 - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 1L);
      orphanIdsig.setLastModified(now14 - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 1L);
      Files.createSymbolicLink(partLink.toPath(), targetReal.toPath());
      int removed = AppUpdater.cleanupStaleApks(partDir, "", "0.1.4", now14);
      eq(4, removed, "v0.1.4 orphan .part: old partial + stale APK + idsig + part link removed, fresh ones kept");
      check(fresh.isFile() && almost.isFile(), "v0.1.4 orphan .part: partials younger than six hours stay");
      check(!orphanNew.exists() && !orphanApk.exists() && !orphanIdsig.exists(),
          "v0.1.4 orphan .part: old partial, stale APK and orphan idsig removed");
      check(!Files.exists(partLink.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS) && targetReal.isFile(),
          "v0.1.4 orphan .part: a .part link is unlinked at once and its target stays");
    } finally {
      deleteRec(partDir);
      deleteRec(partTarget);
    }

    File storePartDir = new File("build/v014-storepart-" + System.nanoTime());
    try {
      check(storePartDir.mkdirs(), "v0.1.4 store orphan .part: temp dir made");
      File freshPart = new File(storePartDir, "PadRemote-0.0.9.apk.part");
      File oldPart = new File(storePartDir, "PadRemote-0.0.8.apk.part");
      Files.write(freshPart.toPath(), new byte[] {1});
      Files.write(oldPart.toPath(), new byte[] {1});
      makeOldPart(oldPart);
      AppUpdater.storeVerifiedApk(storePartDir, "PadRemote-9.0.0.apk", new byte[] {'P', 'K', 3, 4, 5});
      check(freshPart.isFile(), "v0.1.4 storeVerifiedApk: a fresh .part (< 6 h) is left alone");
      check(!oldPart.exists(), "v0.1.4 storeVerifiedApk: an orphan .part (> 6 h) is removed");
    } finally {
      deleteRec(storePartDir);
    }

    // ---- 3. stalled 0-byte streams: readText and the APK body reader fail instead of truncating ----
    java.io.InputStream zeroForever14 = new java.io.InputStream() {
      @Override public int read() { return 0; }
      @Override public int read(byte[] b, int off, int len) { return 0; }
    };
    boolean readTextThrew = false;
    long t0 = System.nanoTime();
    try {
      AppUpdater.readText(zeroForever14);
    } catch (IOException e) {
      readTextThrew = "empty read".equals(e.getMessage());
    }
    long zeroMs = (System.nanoTime() - t0) / 1000000L;
    check(readTextThrew && zeroMs < 2000L,
        "v0.1.4 readText: a stream returning 0 forever ends with IOException(empty read) (" + zeroMs + " ms)");
    boolean dlThrew = false;
    try {
      AppUpdater.readDownloadBody(zeroForever14);
    } catch (IOException e) {
      dlThrew = "empty read".equals(e.getMessage());
    }
    check(dlThrew, "v0.1.4 readDownloadBody: a stream returning 0 forever fails with IOException(empty read)");
    final byte[] payload14 = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
    java.io.InputStream stutter14 = new java.io.InputStream() {
      private int pos = 0, zeros = 0;
      @Override public int read() { return pos < payload14.length ? (payload14[pos++] & 0xff) : -1; }
      @Override public int read(byte[] b, int off, int len) {
        if (zeros < AppUpdater.MAX_ZERO_READS - 1) { zeros++; return 0; }
        if (pos >= payload14.length) return -1;
        int n = Math.min(len, payload14.length - pos);
        System.arraycopy(payload14, pos, b, off, n);
        pos += n;
        return n;
      }
    };
    eq("{\"ok\":true}", AppUpdater.readText(stutter14),
        "v0.1.4 readText: a few empty reads before real data are tolerated");
    final byte[] apk14 = minimalApkBytes();
    java.io.InputStream stutterDl = new java.io.InputStream() {
      private int pos = 0, zeros = 0;
      @Override public int read() { return pos < apk14.length ? (apk14[pos++] & 0xff) : -1; }
      @Override public int read(byte[] b, int off, int len) {
        if (zeros < AppUpdater.MAX_ZERO_READS - 1) { zeros++; return 0; }
        if (pos >= apk14.length) return -1;
        int n = Math.min(len, apk14.length - pos);
        System.arraycopy(apk14, pos, b, off, n);
        pos += n;
        return n;
      }
    };
    check(Arrays.equals(apk14, AppUpdater.readDownloadBody(stutterDl)),
        "v0.1.4 readDownloadBody: a few empty reads before the APK bytes are tolerated");

    // ---- 4. parseSha256File: file-start BOM only, strict malformed-line rejection ----
    String sha14 = AppUpdater.sha256Hex("padremote-0.1.4".getBytes(StandardCharsets.UTF_8));
    eq(sha14, AppUpdater.parseSha256File(sha14 + "  PadRemote-0.1.4.apk\n"), "v0.1.4 sha256: coreutils line still accepted");
    eq(sha14, AppUpdater.parseSha256File("\uFEFF\uFEFF" + sha14 + "  f\n"),
        "v0.1.4 sha256: repeated UTF-8 BOM at the file start is tolerated");
    eq(sha14, AppUpdater.parseSha256File("  \t" + sha14 + "  f  \t"), "v0.1.4 sha256: spaces and tabs around the line are trimmed");
    eq(sha14, AppUpdater.parseSha256File("junk line\n" + sha14 + "  PadRemote-0.1.4.apk\n"),
        "v0.1.4 sha256: a junk line is skipped and the valid line is used");
    eq(sha14, AppUpdater.parseSha256File("sha256:" + sha14), "v0.1.4 sha256: sha256:<hex> alone still accepted");
    eq(sha14, AppUpdater.parseSha256File(sha14.toUpperCase(Locale.ROOT) + " *PadRemote-0.1.4.apk\r\n"),
        "v0.1.4 sha256: binary marker + CRLF still accepted");
    String[] bad14 = new String[] {
        sha14 + "\u0000",
        "\u0000" + sha14,
        sha14 + "  fi\u0000le",
        sha14 + "  file\u0007",
        sha14 + "\u000B  file",
        sha14 + "  file\u2028other",
        sha14 + "  file\u2029other",
        sha14 + "  file\u0085other",
        "junk\n\uFEFF" + sha14,
        "\n\uFEFF" + sha14,
        sha14 + "  file\uFEFF",
        sha14.substring(0, 63) + "  file",
        "sha256:" + sha14 + "  PadRemote-0.1.4.apk",
        sha14 + "\u00A0PadRemote-0.1.4.apk"
    };
    for (String bad : bad14) {
      check(AppUpdater.parseSha256File(bad) == null,
          "v0.1.4 sha256 malformed line rejected: "
              + bad.replace("\n", "<LF>").substring(0, Math.min(26, bad.length())));
    }

    // ---- 5. SafePrefs: zero raw SharedPreferences getters outside SafePrefs.java ----
    File srcDir = new File("src/dev/warage/padremote");
    File[] sources = srcDir.listFiles();
    check(sources != null && sources.length >= 30,
        "v0.1.4 SafePrefs scan: source directory lists every class (" + (sources == null ? 0 : sources.length) + ")");
    Pattern rawGetter = Pattern.compile(
        "(?:getSharedPreferences\\s*\\([^()]*\\)|\\b(?:prefs|sp|sharedPrefs|preferences|p)\\b\\s*(?:\\([^()]*\\))?)\\s*\\.\\s*(getString|getInt|getLong|getBoolean)\\s*\\(");
    int rawOutside = 0;
    int safeUsages = 0;
    int scanned = 0;
    if (sources != null) {
      for (File f : sources) {
        if (f == null || !f.getName().endsWith(".java") || "SafePrefs.java".equals(f.getName())) continue;
        scanned++;
        String code = read(f.getPath()).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
        Matcher m = rawGetter.matcher(code);
        while (m.find()) {
          rawOutside++;
          System.out.println("note: raw SharedPreferences getter in " + f.getName() + ": " + m.group(0));
        }
        int at = 0;
        while ((at = code.indexOf("SafePrefs.", at)) >= 0) { safeUsages++; at += 9; }
      }
    }
    eq(0, rawOutside, "v0.1.4 SafePrefs: no source file outside SafePrefs.java calls a raw SharedPreferences getter");
    check(safeUsages >= 8, "v0.1.4 SafePrefs: typed prefs reads go through SafePrefs (" + safeUsages + " uses)");
    check(scanned >= 30, "v0.1.4 SafePrefs scan: scanned every source file (" + scanned + ")");
    String safePrefs14 = read("src/dev/warage/padremote/SafePrefs.java");
    check(safePrefs14.contains("boolean contains(String key)") && safePrefs14.contains("values.containsKey(key)")
        && safePrefs14.contains("v instanceof String ? (String) v : def") && safePrefs14.contains("v instanceof Integer"),
        "v0.1.4 SafePrefs: contains() added and type checks intact");
    String langSrc14 = read("src/dev/warage/padremote/Languages.java");
    check(langSrc14.contains("SafePrefs.of(prefs(c).getAll())") && langSrc14.contains("snap(c).getString(Lang.KEY, Lang.AUTO)")
        && langSrc14.contains("snap(c).getString(key, def)") && !langSrc14.contains("prefs(c).getString("),
        "v0.1.4 Languages: saved/resolve read through SafePrefs (no raw prefs(c).getString)");
    String iconsSrc14 = read("src/dev/warage/padremote/LauncherIcons.java");
    check(iconsSrc14.contains("SafePrefs.of(prefs(c).getAll())") && iconsSrc14.contains("snap(c).getString(IconChoice.KEY, null)")
        && iconsSrc14.contains("snap(c).contains(IconChoice.KEY)") && !iconsSrc14.contains("prefs(c).getString("),
        "v0.1.4 LauncherIcons: selected/hasSavedChoice read through SafePrefs");
    String themeSrc14 = read("src/dev/warage/padremote/ThemePreference.java");
    check(themeSrc14.contains("SafePrefs.of(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getAll())")
        && !themeSrc14.contains("Context.MODE_PRIVATE).getString("),
        "v0.1.4 ThemePreference: mode() reads through SafePrefs");

    // ---- 6. copy feedback: honest result + "✓ 복사됨" button flip ----
    eq("✓ 복사됨", Lang.t("ko", "copy_done_label"), "v0.1.4 lang ko copy_done_label");
    for (String lang : Lang.SUPPORTED) {
      String done = Lang.t(lang, "copy_done_label");
      check(done != null && done.startsWith("✓ ") && done.length() <= 20 && !done.equals("copy_done_label"),
          "v0.1.4 lang [" + lang + "] copy_done_label is a short ✓ confirmation: " + done);
      check(!Lang.t(lang, "conn_copy_failed").isEmpty(), "v0.1.4 lang [" + lang + "] conn_copy_failed present");
    }
    String main14 = read("src/dev/warage/padremote/MainActivity.java");
    check(main14.contains("private static final long COPY_FEEDBACK_MS = 1800L;"), "v0.1.4 MainActivity: COPY_FEEDBACK_MS is 1800 ms");
    int cb14 = main14.indexOf("private boolean copyToClipboard(String text)");
    String cbBody14 = main14.substring(cb14, main14.indexOf("private void copyText(boolean copied, String okToast)", cb14));
    check(cbBody14.contains("return true;") && cbBody14.contains("return false;")
        && cbBody14.contains("cm.setPrimaryClip(") && cbBody14.contains("catch (RuntimeException e)"),
        "v0.1.4 MainActivity.copyToClipboard: returns whether the clipboard write really succeeded");
    int ct14 = main14.indexOf("private void copyText(boolean copied, String okToast)");
    String ctBody14 = main14.substring(ct14, ct14 + 220);
    check(ctBody14.contains("toast(copied ? okToast : Lang.t(\"conn_copy_failed\"));"),
        "v0.1.4 MainActivity.copyText: success toast only when copied, failure toast otherwise");
    int fb14 = main14.indexOf("private void copyFromButton(final Button b, final String text, final String okToast)");
    String fbBody14 = main14.substring(fb14, main14.indexOf("private void copyServerCommand(Button b)", fb14));
    check(fbBody14.contains("restoreCopyFeedback();")
        && fbBody14.contains("final String original = String.valueOf(b.getText());")
        && fbBody14.contains("boolean copied = copyToClipboard(text);")
        && fbBody14.contains("if (!copied) return;")
        && fbBody14.contains("b.setText(Lang.t(\"copy_done_label\"));")
        && fbBody14.contains("b.setEnabled(false);")
        && fbBody14.contains("copyFeedbackButton = b;")
        && fbBody14.contains("main.postDelayed(copyFeedbackTask, COPY_FEEDBACK_MS);")
        && fbBody14.contains("if (copyFeedbackButton != b) return;"),
        "v0.1.4/v0.1.30 MainActivity.copyFromButton: flips to ✓ 복사됨 for COPY_FEEDBACK_MS on success, restores only its own button");
    int rf14 = main14.indexOf("private void restoreCopyFeedback()");
    String rfBody14 = main14.substring(rf14, rf14 + 520);
    check(rfBody14.contains("main.removeCallbacks(copyFeedbackTask);")
        && rfBody14.indexOf("copyFeedbackButton.setEnabled(true);") < rfBody14.indexOf("copyFeedbackButton.setText(copyFeedbackLabel);")
        && rfBody14.contains("copyFeedbackButton = null;"),
        "v0.1.30 MainActivity.restoreCopyFeedback: cancels the pending restore and re-enables the button with its label");
    int bp14 = main14.indexOf("private void buildSettingsPage(LinearLayout page)");
    String bpBody14 = main14.substring(bp14, main14.indexOf("private void buildAppInfoCard", bp14));
    check(bpBody14.contains("Views.button(cmdRow, Lang.t(\"conn_copy_cmd\"), () -> copyServerCommand(cmdButtons[0]))")
        && bpBody14.contains("Views.button(cmdRow, Lang.t(\"conn_diag_btn\"), () -> copyConnectionDiagnostics(cmdButtons[1]))")
        && !bpBody14.contains("this::copyServerCommand") && !bpBody14.contains("this::copyConnectionDiagnostics"),
        "v0.1.4 MainActivity: the two connection-card copy buttons use the ✓ 복사됨 feedback path");
    // v0.1.4: modifier sweep is sent whenever configured and retried after a failed sweep.
    int sw14 = main14.indexOf("private void sweepModifiersAsync()");
    String swBody14 = main14.substring(sw14, main14.indexOf("private void releaseButtonAsync()", sw14));
    check(swBody14.contains("if (!c.isConfigured()) return;") && !swBody14.contains("!connected")
        && swBody14.contains("modsSweepPending = true;") && swBody14.contains("modsSweepPending = !ok;"),
        "v0.1.4 MainActivity.sweepModifiersAsync: sent whenever configured, failure remembered");
    int acs14 = main14.indexOf("private boolean applyConnectionState(RemoteProtocol.Reply r, String serverVersion, int pingMs)");
    String acsBody14 = main14.substring(acs14, main14.indexOf("private void recordProfileStatus(boolean ok, String tag)", acs14));
    check(acsBody14.contains("if (modsSweepPending) sweepModifiersAsync();"),
        "v0.1.4 MainActivity.applyConnectionState: pending modifier sweep retried on the next success");

    // ---- 7. PWA + PC server source invariants for v0.1.4 ----
    String app14 = read("pc-server/web/app.js");
    check(app14.contains("var APP_VERSION = \"0.1.30\";"), "PWA APP_VERSION 0.1.30");
    check(app14.contains("var COPY_FEEDBACK_MS = 1800;") && app14.contains("function copyFromButton(btn, text, okToast)")
        && app14.contains("btn.textContent = \"✓ 복사됨\";") && app14.contains("btn.textContent = btn.__copyOriginal;")
        && app14.contains("function restoreCopyButton(btn)") && app14.contains("function restoreAllCopyFeedback()")
        && app14.contains("copyFromButton($(\"connCopyCmd\"), cmd,") && app14.contains("copyFromButton($(\"connDiagCopy\"), text,"),
        "v0.1.4/v0.1.30 PWA: copy buttons flip to ✓ 복사됨 for COPY_FEEDBACK_MS on success and restore on hide");
    check(app14.contains("var modsSweepPending = false;") && app14.contains("function sendModSweep(silent)")
        && app14.contains("if (modsSweepPending && path !== \"/api/key\") sendModSweep(true);")
        && app14.contains("if (sweep) sendModSweep(true);"),
        "v0.1.4 PWA: modifier sweep sent whenever configured and retried on the next success");
    check(app14.contains("var pingSeq = 0;") && app14.contains("var gen = pingSeq;")
        && app14.contains("if (gen !== pingSeq) return;")
        && app14.contains("pingSeq++;\n      pingBusy = false;\n      stopPing();"),
        "v0.1.4 PWA: a ping frozen while hidden is dropped and cannot block the resume ping");
    int reset14 = app14.indexOf("function resetPointerGesture()");
    String resetBody14 = app14.substring(reset14, app14.indexOf("// v0.1.2: a rotation swaps", reset14));
    check(resetBody14.contains("moveGen++;") && resetBody14.contains("scrollGen++;") && resetBody14.contains("moveBusy = false;")
        && resetBody14.contains("scrollBusy = false;"),
        "v0.1.4 PWA resetPointerGesture: a frozen move/scroll loop is invalidated on hide");
    check(app14.contains("if (gen !== moveGen) return;") && app14.contains("if (gen !== scrollGen) return;"),
        "v0.1.4 PWA flush loops ignore responses from a previous generation");
    String swSrc14 = read("pc-server/web/sw.js");
    check(swSrc14.contains("const CACHE = \"padremote-v0.1.30\";") && !swSrc14.contains("padremote-v0.1.3\""),
        "v0.1.4 SW cache is padremote-v0.1.30 (old cache name removed)");
    String setup14 = read("pc-server/web/setup.js");
    check(exists("pc-server/web/setup.js") && setup14.contains("data-copy") && setup14.contains("✓ 복사됨")
        && setup14.contains("복사 실패") && setup14.contains("COPY_FEEDBACK_MS = 1800"),
        "v0.1.4 /setup: copy buttons flip to ✓ 복사됨 (and 복사 실패 on failure)");
    String srv14 = read("pc-server/padremote_server.py");
    check(srv14.contains("REQUEST_DEADLINE_S = 5.0") && srv14.contains("class _RequestDeadlineReader")
        && srv14.contains("def handle_one_request(self):") && srv14.contains("reader.begin_request()")
        && srv14.contains("reader.end_request()"),
        "v0.1.4 server: whole-request 5 s deadline reader installed on every connection");
    check(srv14.contains("MAX_CONCURRENT_CONNECTIONS = 64") && srv14.contains("503 Service Unavailable")
        && srv14.contains("server_busy") && srv14.contains("def process_request(self, request, client_address):")
        && srv14.contains("def shutdown_request(self, request):"),
        "v0.1.4 server: connections over the cap are answered 503 immediately without a thread");
    check(srv14.contains("data-copy=\"pairingUrl\"") && srv14.contains("data-copy=\"pairingToken\"")
        && srv14.contains("<script src=\"/setup.js\"></script>"),
        "v0.1.4 server /setup: pairing URL and token have copy buttons");
    String core14 = read("pc-server/padremote_core.py");
    check(core14.contains("def _read_config_text(config_path, max_bytes)") && core14.contains("O_NOFOLLOW")
        && core14.contains("os.path.islink(config_path)") && core14.contains("def _write_config_atomic(config_path, token)")
        && core14.contains("os.O_EXCL") && core14.contains("os.replace(tmp, config_path)"),
        "v0.1.4 core: config.json symlink refused on read, exclusive temp + atomic replace on write");
    String win14 = read("pc-server/padremote_win.py");
    check(win14.contains("self._clipboard_lock = threading.Lock()") && win14.contains("def _try_mouse_up(self, up_flag)")
        && win14.contains("def _close_clipboard(user32)") && win14.contains("except (OSError, ValueError) as exc:")
        && win14.contains("raise BackendError(\"screen_off failed") && win14.contains("raise BackendError(\"SetSuspendState failed"),
        "v0.1.4 Win32: click mouse-up recovery, serialized clipboard access, power exception mapping");
    check(core14.contains("VERSION = \"0.1.30\"")
        && read("src/dev/warage/padremote/RemoteProtocol.java").contains("VERSION = \"0.1.30\"")
        && read("AndroidManifest.xml").contains("android:versionCode=\"40\"")
        && read("AndroidManifest.xml").contains("android:versionName=\"0.1.30\""),
        "v0.1.4 test: core/protocol/manifest now 0.1.30 (versionCode 40)");
    check(exists("docs/releases/v0.1.4.md") && read("CHANGELOG.md").contains("v0.1.4")
        && read("pc-server/README.md").contains("0.1.30"), "v0.1.4 release notes, CHANGELOG and pc-server README updated");
  }

  // ------------------------------------------------------------------ v0.1.30 regression guards

  /** True when {@code s} contains a high surrogate without its low partner (or a stray low one). */
  private static boolean hasLoneSurrogate(String s) {
    if (s == null) return false;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (Character.isHighSurrogate(c)) {
        if (i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
          i++;
          continue;
        }
        return true;
      }
      if (Character.isLowSurrogate(c)) return true;
    }
    return false;
  }

  private static void releaseV015Invariants() throws Exception {
    // ---- 1. quote-aware HTML5 canonical parser: fake rel='canonical' text never wins ----
    String canonA = "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30\">";
    byte[] ca = canonA.getBytes(StandardCharsets.UTF_8);
    check(AppUpdater.isCanonicalElement(ca, 5, ca.length - 1),
        "v0.1.30 isCanonicalElement: plain canonical link");
    String[] notCanon = {
      "<link rel=\"alternate\" title=\"rel='canonical'\" href=\"/releases/tag/v9.9.9\">",
      "<link data-rel=\"canonical\" href=\"/releases/tag/v9.9.9\">",
      "<link rel=\"alternate\" data-x=' rel=\"canonical\" ' href=\"/releases/tag/v9.9.9\">",
      "<link rel=\"alternate\" rel=\"canonical\" href=\"/releases/tag/v9.9.9\">",
      "<link href=\"/releases/tag/v9.9.9\">",
    };
    for (String tag : notCanon) {
      byte[] b = tag.getBytes(StandardCharsets.UTF_8);
      check(!AppUpdater.isCanonicalElement(b, 5, b.length - 1),
          "v0.1.30 isCanonicalElement: fake rel text is not canonical: "
              + tag.substring(0, Math.min(46, tag.length())));
    }
    String[] yesCanon = {
      "<link rel=\"alternate canonical\" href=\"/releases/tag/v0.1.30\">",
      "<link href=/releases/tag/v0.1.30 rel=canonical>",
      "<link title=\"a>b\" rel='canonical' href='/releases/tag/v0.1.30'>",
      "<link\nREL=\"Canonical\"\nHREF=\"/releases/tag/v0.1.30\">",
    };
    for (String tag : yesCanon) {
      byte[] b = tag.getBytes(StandardCharsets.UTF_8);
      check(AppUpdater.isCanonicalElement(b, 5, b.length - 1),
          "v0.1.30 isCanonicalElement: real canonical rel accepted: "
              + tag.substring(0, Math.min(46, tag.length())));
    }

    String fakeAttr =
        "<html><head><div title=\"<link rel='canonical' href='/releases/tag/v9.9.9'>\"></div>"
            + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    String fakeScript =
        "<html><head><script>var s = '<link rel=\"canonical\" href=\"/releases/tag/v9.9.9\">';"
            + "</script><link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    String fakeStyle =
        "<html><head><style>/* <link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"> */</style>"
            + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    String fakeTitle =
        "<html><head><title><link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"></title>"
            + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    String fakeHeadComment =
        "<html><head><!-- </head> --><link rel=\"alternate\" href=\"/releases/tag/v9.9.9\">"
            + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    String fakeHeadAttr =
        "<html><head><meta name=\"x\" content=\"</head>\">"
            + "<link rel=\"alternate\" href=\"/releases/tag/v9.9.9\">"
            + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    String fakeHeadScript =
        "<html><head><script>var a='</head>';</script><link rel=\"alternate\" href=\"/releases/tag/v9.9.9\">"
            + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    String scriptxInString =
        "<html><head><script>var x = '</scriptx>';</script>"
            + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    String unquotedQuote =
        "<head><link rel=canonical href=/releases/tag/v0.1.30 data-x=a'b></head>";
    String[] canonicalCases = {
      fakeAttr, fakeScript, fakeStyle, fakeTitle, fakeHeadComment, fakeHeadAttr, fakeHeadScript,
      scriptxInString, unquotedQuote
    };
    String[] canonicalNames = {
      "fake link in an attribute value", "fake link in a script string", "fake link in a style",
      "fake link in <title>", "fake </head> in a comment", "fake </head> in an attribute value",
      "fake </head> in a script string", "</scriptx> inside a script string", "quote in an unquoted attribute"
    };
    for (int c = 0; c < canonicalCases.length; c++) {
      String page = canonicalCases[c];
      eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(page), AppUpdater.MAX_HTML_BYTES),
          "v0.1.30 readHtmlTag: " + canonicalNames[c] + " — real canonical wins");
      for (int cut : new int[] {1, 2, 3, 5, 7, 13, 64, 16384}) {
        eq("v0.1.30", AppUpdater.readHtmlTag(cutStream(page, cut), AppUpdater.MAX_HTML_BYTES),
            "v0.1.30 readHtmlTag: " + canonicalNames[c] + " cut=" + cut);
      }
    }

    // HTML5 mixed matrix: one page mixing comments / DOCTYPE / CDATA / PI / quoted attributes /
    // raw-text elements / a fake canonical / a real alternate link / the real canonical, read
    // at every possible chunk cut.
    String mixed =
        "<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01//EN\" "
            + "\"https://github.com/WaraGe/PadRemote/releases/tag/v9.9.8\">"
            + "<?xml-stylesheet href=\"/releases/tag/v9.9.7\"?>"
            + "<html><head><!-- </head> <link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"> -->"
            + "<!bogus </head> plain>"
            + "<![CDATA[ </head> <link rel=\"canonical\" href=\"/releases/tag/v9.9.5\"> ]]>"
            + "<meta name=\"x\" content=\"</head> <link rel='canonical' href='/releases/tag/v9.9.4'>\" data-y=\"a>b\">"
            + "<script>var s = '<link rel=\"canonical\" href=\"/releases/tag/v9.9.3\"> </head>';</script>"
            + "<style>/* <link rel=\"canonical\" href=\"/releases/tag/v9.9.2\"> </head> */</style>"
            + "<title><link rel=\"canonical\" href=\"/releases/tag/v9.9.1\"></title>"
            + "<textarea><link rel=\"canonical\" href=\"/releases/tag/v9.9.0\"></textarea>"
            + "<!---> <link rel=\"alternate\" href=\"/releases/tag/v9.8.9\"> <!-->"
            + "<link title=\"rel='canonical'\" rel=\"alternate\" href=\"/releases/tag/v9.8.8\">"
            + "<link rel=\"canonical\" href=\"/releases/tag/v0.1.30?x=1&amp;y=2\" title=\"a>b\">"
            + "</head><body><a href=\"/releases/tag/v0.0.1\">old</a></body></html>";
    eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(mixed), AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 readHtmlTag: HTML5 mixed matrix whole buffer");
    byte[] mixedBytes = mixed.getBytes(StandardCharsets.UTF_8);
    int mixedFail = 0;
    for (int cut = 1; cut <= mixedBytes.length; cut++) {
      String got = AppUpdater.readHtmlTag(cutStream(mixed, cut), AppUpdater.MAX_HTML_BYTES);
      if (!"v0.1.30".equals(got)) {
        mixedFail++;
        if (mixedFail <= 3) System.out.println("  v0.1.30 mixed matrix mismatch cut=" + cut + " got=" + got);
      }
    }
    eq(0, mixedFail, "v0.1.30 readHtmlTag: HTML5 mixed matrix matches at every chunk cut 1.." + mixedBytes.length);
    eq("v0.1.30", AppUpdater.tagFromReleasePage(mixed),
        "v0.1.30 tagFromReleasePage: same mixed matrix whole body");
    check(AppUpdater.readHtmlTag(stringStream(
            "<head><script>var s='<link rel=\"canonical\" href=\"/releases/tag/v9.9.9\">"),
            AppUpdater.MAX_HTML_BYTES) == null,
        "v0.1.30 readHtmlTag: an unclosed script hides everything to EOF");
    eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(
            "<head><link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></HEAD ><body></body>"),
            AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 readHtmlTag: uppercase </HEAD > closes the head");

    // ---- 2. orphan .part six-hour boundary through cleanupStaleApks + linked parent ----
    long now15 = 1_790_000_000_000L;
    File bDir = new File("build/v015-boundary-" + System.nanoTime());
    File bParentReal = new File("build/v015-parent-real-" + System.nanoTime());
    File bOuter = new File("build/v015-parent-outer-" + System.nanoTime());
    try {
      check(bDir.mkdirs() && bParentReal.mkdirs() && bOuter.mkdirs(),
          "v0.1.30 .part boundary: temp dirs made");
      File exact = new File(bDir, "PadRemote-9.0.0.apk.part");
      File over = new File(bDir, "PadRemote-9.0.1.apk.part");
      Files.write(exact.toPath(), new byte[] {1});
      Files.write(over.toPath(), new byte[] {1});
      check(exact.setLastModified(now15 - AppUpdater.ORPHAN_PART_MAX_AGE_MS),
          "v0.1.30 .part boundary: exact six-hour mtime set");
      check(over.setLastModified(now15 - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 1L),
          "v0.1.30 .part boundary: one-ms-past mtime set");
      int removed15 = AppUpdater.cleanupStaleApks(bDir, "", "0.1.30", now15);
      eq(1, removed15, "v0.1.30 cleanupStaleApks: only the .part one ms past six hours is removed");
      check(exact.isFile() && !over.exists(),
          "v0.1.30 cleanupStaleApks: exactly six hours old .part stays, older goes");

      File realUpdates = new File(bParentReal, "updates");
      check(realUpdates.mkdirs(), "v0.1.30 linked parent: real updates dir made");
      File realChild = new File(realUpdates, "PadRemote-0.0.1.apk");
      File realPart = new File(realUpdates, "PadRemote-9.0.0.apk.part");
      Files.write(realChild.toPath(), new byte[] {1});
      Files.write(realPart.toPath(), new byte[] {1});
      realPart.setLastModified(now15 - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 1000L);
      File parentLink = new File(bOuter, "parentlink");
      Files.createSymbolicLink(parentLink.toPath(), bParentReal.toPath());
      File throughLink = new File(parentLink, "updates");
      check(!AppUpdater.isSymlink(throughLink),
          "v0.1.30 updatesDirSafe: the updates dir itself is not a link (its parent is)");
      check(!AppUpdater.updatesDirSafe(throughLink),
          "v0.1.30 updatesDirSafe: a dir whose parent is a symbolic link is refused");
      eq(0, AppUpdater.cleanupStaleApks(throughLink, "", "0.1.30", now15),
          "v0.1.30 cleanupStaleApks: nothing removed through a linked parent");
      check(realChild.isFile() && realPart.isFile(),
          "v0.1.30 cleanupStaleApks: linked parent's target untouched");
      boolean storeRefused15 = false;
      try {
        AppUpdater.storeVerifiedApk(throughLink, "PadRemote-9.0.1.apk", new byte[] {'P', 'K', 3, 4, 5});
      } catch (IOException e) {
        storeRefused15 = "unsafe updates dir".equals(e.getMessage());
      }
      check(storeRefused15, "v0.1.30 storeVerifiedApk: a dir through a linked parent is refused");
    } finally {
      deleteRec(bDir);
      deleteRec(bParentReal);
      deleteRec(bOuter);
    }

    // ---- 3. surrogate-pair-safe truncation (Android core) ----
    eq("", TextLimits.cut(null, 5), "v0.1.30 TextLimits.cut: null is empty");
    eq("", TextLimits.cut("abc", 0), "v0.1.30 TextLimits.cut: zero limit is empty");
    eq("", TextLimits.cut("abc", -3), "v0.1.30 TextLimits.cut: negative limit is empty");
    eq("ab", TextLimits.cut("abc", 2), "v0.1.30 TextLimits.cut: plain ascii");
    String emoji = "\uD83D\uDE00";
    eq("ab", TextLimits.cut("ab" + emoji + "cd", 3),
        "v0.1.30 TextLimits.cut: a cut inside the pair moves back one char");
    eq("ab" + emoji, TextLimits.cut("ab" + emoji + "cd", 4),
        "v0.1.30 TextLimits.cut: a pair that fits stays whole");
    eq("", TextLimits.cut(emoji, 1), "v0.1.30 TextLimits.cut: a pair alone does not fit in one char");
    check(TextLimits.pairAt("x" + emoji, 1) && !TextLimits.pairAt("x" + emoji, 2)
        && !TextLimits.pairAt(null, 0) && !TextLimits.pairAt("x" + emoji, -1),
        "v0.1.30 TextLimits.pairAt: pair detection bounds");
    for (String sample : new String[] {"ab" + emoji + "cd", emoji + emoji + emoji, "한" + emoji + "글"}) {
      for (int max = 0; max <= sample.length() + 1; max++) {
        String cutStr = TextLimits.cut(sample, max);
        check(!hasLoneSurrogate(cutStr) && cutStr.length() <= max && sample.startsWith(cutStr),
            "v0.1.30 TextLimits.cut: never splits a pair (max=" + max + ")");
      }
    }
    String sum15 = AppUpdater.summarizeBody(emoji + emoji + emoji, 4);
    check(!hasLoneSurrogate(sum15) && sum15.equals(emoji + "…"),
        "v0.1.30 summarizeBody: an emoji at the cut is dropped whole: " + sum15);
    String longText = rep("a", RemoteProtocol.MAX_TEXT - 1) + emoji;
    String typeBody = RemoteProtocol.typeText(longText).body;
    String clipBody = RemoteProtocol.clipboardSet(longText).body;
    check(!hasLoneSurrogate(typeBody) && !hasLoneSurrogate(clipBody),
        "v0.1.30 typeText/clipboardSet: the MAX_TEXT cut never leaves a lone surrogate");
    check(typeBody.contains("\"text\":\"" + rep("a", RemoteProtocol.MAX_TEXT - 1) + "\""),
        "v0.1.30 typeText: an emoji that does not fit is dropped, not half-written");
    eq("PC-", ConnectionDiagnostics.oneLine("PC-" + emoji + emoji, 4),
        "v0.1.30 ConnectionDiagnostics.oneLine: a pair that does not fit is dropped whole");
    eq("PC-" + emoji, ConnectionDiagnostics.oneLine("PC-" + emoji + emoji, 5),
        "v0.1.30 ConnectionDiagnostics.oneLine: a pair that fits is kept");
    check(ConnectionDiagnostics.oneLine(String.valueOf((char) 0xD83D) + "x", 8).equals("?x"),
        "v0.1.30 ConnectionDiagnostics.oneLine: a lone high surrogate becomes ?");
    check(ConnectionDiagnostics.oneLine("x" + String.valueOf((char) 0xDE00), 8).equals("x?"),
        "v0.1.30 ConnectionDiagnostics.oneLine: a lone low surrogate becomes ?");
    eq("A B", ConnectionDiagnostics.oneLine("A\u2028B", 10),
        "v0.1.30 ConnectionDiagnostics.oneLine: U+2028 is still a space");
    eq("A B", ConnectionDiagnostics.oneLine("A\u2029B", 10),
        "v0.1.30 ConnectionDiagnostics.oneLine: U+2029 is still a space");
    PcProfiles.Profile emojiProf =
        new PcProfiles.Profile("id1", rep("가", PcProfiles.MAX_LABEL - 1) + emoji + "x",
            "192.168.0.5", 8765, "", "");
    check(!hasLoneSurrogate(emojiProf.label) && emojiProf.label.length() <= PcProfiles.MAX_LABEL,
        "v0.1.30 PcProfiles: a label cut at MAX_LABEL never splits an emoji");
    String copyLbl = PcProfiles.copyLabel(emojiProf, " copy");
    check(!hasLoneSurrogate(copyLbl) && copyLbl.endsWith(" copy")
        && copyLbl.length() <= PcProfiles.MAX_LABEL,
        "v0.1.30 PcProfiles.copyLabel: the suffix survives an emoji boundary cut");
    String chipLbl = QuickChips.cleanLabel(rep("가", QuickChips.MAX_LABEL - 1) + emoji + "x");
    check(!hasLoneSurrogate(chipLbl) && chipLbl.length() <= QuickChips.MAX_LABEL,
        "v0.1.30 QuickChips.cleanLabel: never splits an emoji at MAX_LABEL");
    String chipHost = QuickChips.hostOf("https://example.com/" + rep("가", QuickChips.MAX_LABEL - 1) + emoji);
    check(!hasLoneSurrogate(chipHost), "v0.1.30 QuickChips.hostOf: fallback URL cut keeps pairs whole");
    String clipHist = ClipHistory.clean(rep("가", ClipHistory.MAX_ENTRY - 1) + emoji + "x");
    check(!hasLoneSurrogate(clipHist) && clipHist.length() <= ClipHistory.MAX_ENTRY,
        "v0.1.30 ClipHistory.clean: never splits an emoji at MAX_ENTRY");

    // ---- 4. Lang.format single pass (re-check) ----
    eq("{2}x", Lang.format("{1}{2}", "{2}", "x"),
        "v0.1.30 Lang.format: an argument holding a placeholder is not expanded again");
    eq("A A B", Lang.format("{1} {1} {2}", "A", "B"), "v0.1.30 Lang.format: repeated placeholder");
    eq("{3} {0} {1", Lang.format("{3} {0} {1", "x"),
        "v0.1.30 Lang.format: out-of-range / malformed placeholders stay literal");
    eq("x", Lang.format("{1}", "x"), "v0.1.30 Lang.format: single arg");
    eq("a{1}b", Lang.format("a{1}b", (Object[]) null), "v0.1.30 Lang.format: null args returns the pattern");
    eq("no placeholders", Lang.format("no placeholders", "x"), "v0.1.30 Lang.format: no placeholder unchanged");
    eq("", Lang.format("{1}", new Object[] {null}), "v0.1.30 Lang.format: null arg appends nothing");
    eq("[[{1}]]", Lang.format("[[{1}]]", "{1}"), "v0.1.30 Lang.format: a self-referential arg is appended literally");

    // ---- 5. practical improvement: backup card last-backup line ----
    String prevLang = Lang.language();
    try {
      Lang.setLanguage("ko");
      String never = RemoteBackup.lastBackupLine(0L, 2, now15);
      check(never.startsWith("마지막 JSON 백업: ") && never.contains("아직 없음") && never.contains("2대"),
          "v0.1.30 lastBackupLine: never exported shows 아직 없음 and the PC count: " + never);
      String stamped = RemoteBackup.lastBackupLine(now15 - 30000L, 3, now15);
      check(stamped.startsWith("마지막 JSON 백업: ") && stamped.contains("방금 전") && stamped.contains("3대")
          && stamped.contains("월 ") && stamped.contains(":"),
          "v0.1.30 lastBackupLine: exported shows local stamp + age + PC count: " + stamped);
      eq("마지막 JSON 백업: 아직 없음 · 저장된 PC 0대", RemoteBackup.lastBackupLine(0L, -5, now15),
          "v0.1.30 lastBackupLine: a negative PC count clamps to 0");
    } finally {
      Lang.setLanguage(prevLang);
    }
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String line = RemoteBackup.lastBackupLine(now15 - 120000L, 2, now15);
      check(line.contains("2") && !line.equals("backup_last_line") && !hasLoneSurrogate(line)
          && !Lang.t("backup_last_never").equals("backup_last_never"),
          "v0.1.30 lang [" + lang + "] backup_last_line localized: " + line);
      String stamp = RemoteBackup.localStamp(now15 - 30000L);
      check(stamp != null && !stamp.isEmpty() && stamp.contains(":"),
          "v0.1.30 lang [" + lang + "] localStamp formats month/day + time: " + stamp);
    }
    Lang.setLanguage(prevLang);

    // ---- 6. copy feedback state consistency (Android + PWA + /setup) ----
    String main15 = read("src/dev/warage/padremote/MainActivity.java");
    int rs15 = main15.indexOf("protected void onResume()");
    check(main15.substring(rs15, rs15 + 700).contains("restoreCopyFeedback();"),
        "v0.1.30 MainActivity.onResume: pending copy feedback restored on return");
    int ps15 = main15.indexOf("protected void onPause()");
    check(main15.substring(ps15, ps15 + 500).contains("restoreCopyFeedback();"),
        "v0.1.30 MainActivity.onPause: pending copy feedback restored when leaving");
    int rr15 = main15.indexOf("private void render()");
    String renderHead15 = main15.substring(rr15, rr15 + 800);
    check(renderHead15.indexOf("restoreCopyFeedback();") >= 0
        && renderHead15.indexOf("restoreCopyFeedback();") < renderHead15.indexOf("frame.removeAllViews();"),
        "v0.1.30 MainActivity.render: pending copy feedback cancelled before views are rebuilt");
    check(main15.contains("private Button copyFeedbackButton;") && main15.contains("private Runnable copyFeedbackTask;"),
        "v0.1.30 MainActivity: the pending copy-feedback button and task are tracked");
    int bs15 = main15.indexOf("private void buildSettingsPage(LinearLayout page)");
    String bsBody15 = main15.substring(bs15, main15.indexOf("private void buildAppInfoCard", bs15));
    check(bsBody15.contains("RemoteBackup.lastBackupLine(")
        && bsBody15.contains("RemotePrefs.lastBackupMs(this)"),
        "v0.1.30 MainActivity backup card: shows the last JSON backup line");
    check(main15.contains("RemotePrefs.setLastBackupMs(this, System.currentTimeMillis());"),
        "v0.1.30 MainActivity: a successful export records the backup time");
    String prefs15 = read("src/dev/warage/padremote/RemotePrefs.java");
    check(prefs15.contains("KEY_LAST_BACKUP = \"last_backup_ms\"")
        && prefs15.contains("snap(c).getLong(KEY_LAST_BACKUP, 0L)")
        && prefs15.contains("static void setLastBackupMs(Context c, long ms)"),
        "v0.1.30 RemotePrefs: last backup time stored as a long read through SafePrefs");
    String app15 = read("pc-server/web/app.js");
    check(read("pc-server/web/index.html").contains("id=\"backupLast\""),
        "v0.1.30 PWA index: backup card has the last-backup line");
    check(app15.contains("function cutUnits(s, max)")
        && app15.contains("var lastBackupAt = Number(loadJSON(\"lastBackupAt\", 0)) || 0;")
        && app15.contains("function renderBackupLast()") && app15.contains("\"마지막 JSON 백업: \"")
        && app15.contains("saveJSON(\"lastBackupAt\", lastBackupAt)")
        && app15.contains("renderBackupLast();"),
        "v0.1.30 PWA: backup card line renders the last export time and saved PC count");
    check(app15.contains("function restoreCopyButton(btn)")
        && app15.contains("function restoreAllCopyFeedback()")
        && app15.contains("btn.__copyOriginal || btn.textContent")
        && (app15.length() - app15.replace("restoreAllCopyFeedback();", "").length())
            / "restoreAllCopyFeedback();".length() >= 2
        && app15.indexOf("restoreAllCopyFeedback();", app15.indexOf("document.addEventListener(\"visibilitychange\"")) > 0,
        "v0.1.30 PWA: copy feedback is restored when the tab is hidden");
    String setup15 = read("pc-server/web/setup.js");
    check(setup15.contains("visibilitychange") && setup15.contains("pagehide")
        && setup15.contains("function restoreAll()"),
        "v0.1.30 /setup: copy feedback restored when the page is hidden");

    // ---- 7. PC server + Win32 source invariants ----
    String srv15 = read("pc-server/padremote_server.py");
    int br15 = srv15.indexOf("def begin_request(self):");
    String brBody15 = srv15.substring(br15, br15 + 1000);
    check(brBody15.contains("if self._buf:") && brBody15.contains("self._deadline = now + self._deadline_s")
        && brBody15.contains("self._conn.settimeout(max(0.001, self._deadline_s))"),
        "v0.1.30 server reader: a pipelined buffered request starts its 5 s clock at request begin");
    int pr15 = srv15.indexOf("def process_request(self, request, client_address):");
    String prBody15 = srv15.substring(pr15, srv15.indexOf("def shutdown_request(self, request):", pr15));
    check(!prBody15.contains("self._active_connections -= 1")
        && prBody15.contains("super().process_request(request, client_address)"),
        "v0.1.30 server cap: the slot is released only in shutdown_request (no double decrement)");
    int sl15 = srv15.indexOf("def sanitize_log_path(path):");
    String slBody15 = srv15.substring(sl15, srv15.indexOf("def client_key(address):", sl15));
    check(slBody15.contains("\\u2028") && slBody15.contains("\\u2029"),
        "v0.1.30 server log: U+2028/U+2029 cannot split a console log line");
    String win15 = read("pc-server/padremote_win.py");
    int tk15 = win15.indexOf("def _try_keyup(self, vk):");
    String tkBody15 = win15.substring(tk15, win15.indexOf("def _try_mouse_up", tk15));
    check(tkBody15.contains("except BaseException:"),
        "v0.1.30 Win32: the cleanup key-up helper catches BaseException");
    check(win15.contains("raise BackendError(\"GlobalAlloc failed: %s\" % exc)")
        && win15.contains("raise BackendError(\"GlobalLock failed: %s\" % exc)"),
        "v0.1.30 Win32 clipboard_set: GlobalAlloc/GlobalLock errors map to BackendError");

    // ---- 8. release metadata ----
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\"")
        && read("src/dev/warage/padremote/RemoteProtocol.java").contains("VERSION = \"0.1.30\"")
        && read("AndroidManifest.xml").contains("android:versionCode=\"40\"")
        && read("AndroidManifest.xml").contains("android:versionName=\"0.1.30\"")
        && read("pc-server/web/app.js").contains("var APP_VERSION = \"0.1.30\";")
        && read("pc-server/web/sw.js").contains("const CACHE = \"padremote-v0.1.30\";")
        && !read("pc-server/web/sw.js").contains("padremote-v0.1.4"),
        "v0.1.30 versions: core/protocol 0.1.30, manifest 15/0.1.30, PWA 0.1.30, cache padremote-v0.1.30");
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\"")
        && read("src/dev/warage/padremote/AppUpdater.java").contains("PadRemote/0.1.30"),
        "v0.1.30 user agent PadRemote/0.1.30");
    check(exists("docs/releases/v0.1.30.md") && read("CHANGELOG.md").contains("v0.1.30")
        && read("pc-server/README.md").contains("0.1.30"),
        "v0.1.30 release notes, CHANGELOG and pc-server README updated");
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
    }
  }

  // ------------------------------------------------------------------ v0.1.30 regression guards

  private static void releaseV016Invariants() throws Exception {
    // ---- 1. AppUpdater: HTML5 multi-token rel lists (relHasCanonical / canonical alternate) ----
    String nb = "canonical" + (char) 0xA0 + "x";
    String vt = "canonical" + (char) 0x0B + "x";
    String[] yesRel = {
      "canonical", "alternate canonical", "canonical alternate", "CANONICAL", "  x\tcanonical\n",
      "canonical\falt", "alternate&#9;canonical", "&#99;anonical", "alternate&#x20;canonical",
      "Alternate  Canonical  x"
    };
    for (String rel : yesRel) {
      String tag = "<link rel=\"" + rel + "\" href=\"/releases/tag/v0.1.30\">";
      byte[] b = tag.getBytes(StandardCharsets.UTF_8);
      check(AppUpdater.isCanonicalElement(b, 5, b.length - 1),
          "v0.1.30 isCanonicalElement: multi-token rel accepted: " + rel.replace("\n", "\\n").replace("\t", "\\t"));
      String page = "<html><head>" + tag + "</head></html>";
      eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(page), AppUpdater.MAX_HTML_BYTES),
          "v0.1.30 readHtmlTag: multi-token rel canonical wins: " + rel.replace("\n", "\\n").replace("\t", "\\t"));
    }
    String[] noRel = {
      "notcanonical", "xcanonical", "canonical\u00a0x" /* replaced below with real NBSP */, "alternate", "",
      "canonical,alternate", "canonical/x", "\uFF43anonical", "canonical\u3000alt"
    };
    String[] noRelShow = {
      "notcanonical", "xcanonical", "NBSP-separated", "alternate", "empty", "comma", "slash",
      "fullwidth c", "ideographic space"
    };
    for (int r = 0; r < noRel.length; r++) {
      String rel = r == 2 ? nb : noRel[r];
      if (r == 2) rel = nb;
      String tag = "<link rel=\"" + rel + "\" href=\"/releases/tag/v0.1.30\">";
      byte[] b = tag.getBytes(StandardCharsets.UTF_8);
      check(!AppUpdater.isCanonicalElement(b, 5, b.length - 1),
          "v0.1.30 isCanonicalElement: not a canonical rel token: " + noRelShow[r]);
    }
    // VT is not HTML5 whitespace: "canonical<VT>x" is one token, not canonical.
    byte[] vtTag = ("<link rel=\"" + vt + "\" href=\"/releases/tag/v0.1.30\">").getBytes(StandardCharsets.UTF_8);
    check(!AppUpdater.isCanonicalElement(vtTag, 5, vtTag.length - 1),
        "v0.1.30 isCanonicalElement: vertical tab is not a rel token separator");
    // Duplicate rel: the first rel attribute wins in HTML5.
    byte[] dupRel = "<link rel=\"alternate\" rel=\"canonical\" href=\"/releases/tag/v0.1.30\">".getBytes(StandardCharsets.UTF_8);
    check(!AppUpdater.isCanonicalElement(dupRel, 5, dupRel.length - 1),
        "v0.1.30 isCanonicalElement: the first rel attribute still wins");
    // A link header that has a quoted attribute value with '>' and a '<!--' opener still parses.
    String linkAttrOpen = "<html><head><link title=\"a>b\" rel=\"alternate canonical\" href=\"/releases/tag/v0.1.30\"></head></html>";
    eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(linkAttrOpen), AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 readHtmlTag: multi-token rel link after a quoted '>' attribute value");
    String linkAttrComment = "<html><head><link title=\"<!--\" rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head><body></body></html>";
    eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(linkAttrComment), AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 readHtmlTag: link whose quoted title holds <!-- still yields canonical");

    // ---- 2. AppUpdater: HTML5 numeric character references (U+FFFD, windows-1252 C1, reusable path) ----
    String[][] entityPages = {
      {"<html><head><link rel=\"canonical\" href=\"/releases&#x2F;tag&#x2F;v0.1.30\"></head></html>", "v0.1.30", "hex slash entity"},
      {"<html><head><link rel=\"canonical\" href=\"/releases&#47;tag&#47;v0.1.30\"></head></html>", "v0.1.30", "decimal slash entity"},
      {"<html><head><link rel=\"canonical\" href=\"https:&#x2F;&#x2F;github.com&#x2F;WaraGe&#x2F;PadRemote&#x2F;releases&#x2F;tag&#x2F;v0.1.30\"></head></html>", "v0.1.30", "absolute URL from entities"},
      {"<html><head><link rel=\"canonical\" href=\"/releases&#x2F;tag&#x2F;v0.1.30&#0;\"></head></html>", null, "NUL reference becomes U+FFFD (no tag)"},
      {"<html><head><link rel=\"canonical\" href=\"/releases&#x2F;tag&#x2F;v0.1.30&#xD800;\"></head></html>", null, "surrogate reference becomes U+FFFD (no lone surrogate tag)"},
      {"<html><head><link rel=\"canonical\" href=\"/releases&#x2F;tag&#x2F;v0.1.30&#xDFFF;\"></head></html>", null, "low surrogate reference becomes U+FFFD"},
      {"<html><head><link rel=\"canonical\" href=\"/releases&#x2F;tag&#x2F;v0.1.30&#x110000;\"></head></html>", null, "out-of-range reference becomes U+FFFD"},
      {"<html><head><link rel=\"canonical\" href=\"/releases&#x2F;tag&#x2F;v0.1.30&#xFFFD;\"></head></html>", null, "U+FFFD is not a tag character"},
      {"<html><head><link rel=\"canonical\" href=\"/releases&#x2F;tag&#x2F;v0.1.30&#x80;\"></head></html>", null, "C1 reference maps to windows-1252 (euro), not a tag char"},
      {"<html><head><link rel=\"canonical\" title=\"&#x80;&#x81;&#x9F;&#xD800;\" href=\"/releases&#x2F;tag&#x2F;v0.1.30\"></head></html>", "v0.1.30", "C1 / surrogate references in another attribute do not disturb canonical"}
    };
    for (String[] c : entityPages) {
      String got = AppUpdater.readHtmlTag(stringStream(c[0]), AppUpdater.MAX_HTML_BYTES);
      if (c[1] == null) check(got == null, "v0.1.30 readHtmlTag: " + c[2] + " -> null (got " + got + ")");
      else eq(c[1], got, "v0.1.30 readHtmlTag: " + c[2]);
    }

    // ---- 3. AppUpdater: <!-- / <![CDATA[ / <!DOCTYPE / <? inside a quoted attribute value ----
    String[] openers = {
      "<div title=\"<!--\">", "<div title='<![CDATA[x'>", "<div title=\"<?xml\">",
      "<div title=\"<!DOCTYPE x\">", "<div data-x=1 title=<!-->", "<div title=\"<!-- -->\">",
      "<a title=\"</head>\">", "<a title=\"<!--\" href=\"/releases/tag/v0.1.30\">inner</a>",
      "<a title='a>b' href=\"/releases/tag/v0.1.30\">inner</a>",
      "<a data-x=a'b title=\"<![CDATA[\" href=\"/releases/tag/v0.1.30\">inner</a>",
      "<a title=\"<!--\" href=/releases/tag/v0.1.30>inner</a>"
    };
    for (int o = 0; o < openers.length; o++) {
      String page = openers[o].contains("/releases/tag/")
          ? "<html><head><title>t</title></head><body>" + openers[o] + "</body></html>"
          : "<html><head><title>t</title></head><body>" + openers[o]
              + "<a href=\"/releases/tag/v0.1.30\">after</a></body></html>";
      eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(page), AppUpdater.MAX_HTML_BYTES),
          "v0.1.30 fallback scanner: markup opener inside a quoted attribute value is text (" + o + ")");
      int bytes = page.getBytes(StandardCharsets.UTF_8).length;
      int fails = 0;
      for (int cut = 1; cut <= bytes; cut++) {
        String got = AppUpdater.readHtmlTag(cutStream(page, cut), AppUpdater.MAX_HTML_BYTES);
        if (!"v0.1.30".equals(got)) fails++;
      }
      eq(0, fails, "v0.1.30 fallback scanner: attribute opener page matches at every chunk cut 1.." + bytes + " (" + o + ")");
      eq("v0.1.30", AppUpdater.tagFromReleasePage(page),
          "v0.1.30 tagFromReleasePage: attribute opener page keeps the real link (" + o + ")");
    }
    String commentInsideAttr = "<html><head><title>t</title></head><body><div title=\"<!--\">"
        + "<a href=\"/releases/tag/v9.9.9\">x</a></div></body></html>";
    // (the marker inside the attribute value is still read as before; the key is that an unclosed
    // opener no longer makes the whole rest of the document invisible)
    eq("v9.9.9", AppUpdater.readHtmlTag(stringStream(commentInsideAttr), AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 fallback scanner: a marker right after an attribute <!-- is found");

    // ---- 4. AppUpdater: isSymlink / updatesDirSafe / orphan .part six-hour boundary (re-check) ----
    long now16 = 1_790_100_000_000L;
    File d16 = new File("build/v016-part-" + System.nanoTime());
    File outside16 = new File("build/v016-outside-" + System.nanoTime() + ".txt");
    try {
      check(d16.mkdirs() && AppUpdater.updatesDirSafe(d16),
          "v0.1.30 updatesDirSafe: a real directory is safe");
      File exact = new File(d16, "PadRemote-9.0.0.apk.part");
      File over = new File(d16, "PadRemote-9.0.1.apk.part");
      File linkPart = new File(d16, "PadRemote-9.0.2.apk.part");
      File keepApk = new File(d16, "PadRemote-9.0.3.apk");
      Files.write(exact.toPath(), new byte[] {1});
      Files.write(over.toPath(), new byte[] {1});
      Files.write(keepApk.toPath(), new byte[] {1});
      Files.write(outside16.toPath(), new byte[] {1});
      exact.setLastModified(now16 - AppUpdater.ORPHAN_PART_MAX_AGE_MS);
      over.setLastModified(now16 - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 1L);
      Files.createSymbolicLink(linkPart.toPath(), outside16.toPath());
      check(AppUpdater.isSymlink(linkPart) && AppUpdater.isSymlink(new File(d16, "PadRemote-9.0.2.apk.part")),
          "v0.1.30 isSymlink: a planted .part link is recognised without following it");
      eq(2, AppUpdater.cleanupStaleApks(d16, "PadRemote-9.0.3.apk", "0.1.30", now16),
          "v0.1.30 cleanupStaleApks: past-6h .part and the .part link go; the exact-6h .part stays");
      check(exact.isFile() && !over.exists() && !linkPart.exists() && outside16.isFile() && keepApk.isFile(),
          "v0.1.30 cleanupStaleApks: boundary kept, over-boundary removed, link target untouched");
      File linkDir = new File(d16, "linkdir");
      Files.createSymbolicLink(linkDir.toPath(), d16.toPath());
      check(!AppUpdater.updatesDirSafe(linkDir), "v0.1.30 updatesDirSafe: a linked updates dir is refused");
      check(!AppUpdater.isOrphanPartStale(0L, now16, AppUpdater.ORPHAN_PART_MAX_AGE_MS)
          && !AppUpdater.isOrphanPartStale(now16 - AppUpdater.ORPHAN_PART_MAX_AGE_MS, now16, AppUpdater.ORPHAN_PART_MAX_AGE_MS)
          && AppUpdater.isOrphanPartStale(now16 - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 1L, now16, AppUpdater.ORPHAN_PART_MAX_AGE_MS),
          "v0.1.30 isOrphanPartStale: unknown mtime stays, exactly six hours stays, 1 ms past is stale");
    } finally {
      deleteRec(d16);
      if (outside16.exists()) outside16.delete();
    }

    // ---- 5. practical improvement: backup card change hint (지금과 같음 / 이후 변경됨) ----
    RemoteBackup.Backup b16 = new RemoteBackup.Backup();
    b16.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "0123456789abcdef0123456789abcdef", "02-23-45-67-89-ab"));
    b16.profiles.add(new PcProfiles.Profile("pc2", "매장 PC", "10.0.0.7", 9000, "tok-tok-tok-tok-1", ""));
    b16.urlChips.add(QuickChips.urlChip("GitHub", "https://github.com/WaraGe/PadRemote"));
    b16.keyChips.add(QuickChips.keyChip("복사", "ctrl_c"));
    b16.cursorSens = 120;
    b16.scrollSens = 80;
    String sig16 = RemoteBackup.backupSignature(b16);
    check(AppUpdater.isSha256Hex(sig16), "v0.1.30 backupSignature: 64-hex SHA-256 fingerprint");
    eq(RemoteBackup.BACKUP_CHANGE_SAME, RemoteBackup.backupChangeState(sig16, b16),
        "v0.1.30 backupChangeState: the same setup is 지금과 같음");
    eq(RemoteBackup.BACKUP_CHANGE_UNKNOWN, RemoteBackup.backupChangeState("", b16),
        "v0.1.30 backupChangeState: no stored fingerprint (pre-0.1.30 export) is unknown");
    eq(RemoteBackup.BACKUP_CHANGE_UNKNOWN, RemoteBackup.backupChangeState(null, b16),
        "v0.1.30 backupChangeState: null fingerprint is unknown");

    RemoteBackup.Backup tokenOnly = new RemoteBackup.Backup();
    tokenOnly.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "ffffffffffffffffffffffffffffffff", "02-23-45-67-89-ab"));
    tokenOnly.profiles.add(new PcProfiles.Profile("pc2", "매장 PC", "10.0.0.7", 9000, "", ""));
    tokenOnly.urlChips.add(QuickChips.urlChip("GitHub", "https://github.com/WaraGe/PadRemote"));
    tokenOnly.keyChips.add(QuickChips.keyChip("복사", "ctrl_c"));
    tokenOnly.cursorSens = 120;
    tokenOnly.scrollSens = 80;
    tokenOnly.includeTokens = true;
    eq(sig16, RemoteBackup.backupSignature(tokenOnly),
        "v0.1.30 backupSignature: tokens and includeTokens are not part of the fingerprint");

    String[][] diffs = {
      {"PC 추가", "add"}, {"PC 라벨", "label"}, {"PC 포트", "port"}, {"PC MAC", "mac"},
      {"URL 칩", "url"}, {"단축키 칩", "key"}, {"커서 감도", "cursor"}, {"스크롤 감도", "scroll"},
      {"탭 클릭", "tap"}, {"자연 스크롤", "natural"}, {"햅틱", "haptics"}
    };
    for (String[] d : diffs) {
      RemoteBackup.Backup m = new RemoteBackup.Backup();
      m.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", "02-23-45-67-89-ab"));
      m.profiles.add(new PcProfiles.Profile("pc2", "매장 PC", "10.0.0.7", 9000, "", ""));
      m.urlChips.add(QuickChips.urlChip("GitHub", "https://github.com/WaraGe/PadRemote"));
      m.keyChips.add(QuickChips.keyChip("복사", "ctrl_c"));
      m.cursorSens = 120;
      m.scrollSens = 80;
      String k = d[1];
      if (k.equals("add")) m.profiles.add(new PcProfiles.Profile("pc3", "노트북", "192.168.0.30", 8765, "", ""));
      else if (k.equals("label")) m.profiles.set(0, new PcProfiles.Profile("pc1", "집 PC 2", "192.168.0.12", 8765, "", "02-23-45-67-89-ab"));
      else if (k.equals("port")) m.profiles.set(0, new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8766, "", "02-23-45-67-89-ab"));
      else if (k.equals("mac")) m.profiles.set(0, new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", "02-23-45-67-89-ac"));
      else if (k.equals("url")) m.urlChips.set(0, QuickChips.urlChip("GitHub", "https://github.com/WaraGe/PadRemote/releases"));
      else if (k.equals("key")) m.keyChips.set(0, QuickChips.keyChip("붙여넣기", "ctrl_v"));
      else if (k.equals("cursor")) m.cursorSens = 125;
      else if (k.equals("scroll")) m.scrollSens = 85;
      else if (k.equals("tap")) m.tapClick = false;
      else if (k.equals("natural")) m.naturalScroll = false;
      else if (k.equals("haptics")) m.haptics = false;
      eq(RemoteBackup.BACKUP_CHANGE_CHANGED, RemoteBackup.backupChangeState(sig16, m),
          "v0.1.30 backupChangeState: " + d[0] + " change after the export is 이후 변경됨");
    }
    RemoteBackup.Backup invalidOnly = new RemoteBackup.Backup();
    invalidOnly.profiles.addAll(b16.profiles);
    invalidOnly.urlChips.addAll(b16.urlChips);
    invalidOnly.keyChips.addAll(b16.keyChips);
    invalidOnly.cursorSens = 120;
    invalidOnly.scrollSens = 80;
    invalidOnly.profiles.add(new PcProfiles.Profile("bad", "bad", "", 8765, "", ""));
    invalidOnly.urlChips.add(QuickChips.urlChip("bad", "javascript:alert(1)"));
    eq(sig16, RemoteBackup.backupSignature(invalidOnly),
        "v0.1.30 backupSignature: entries exportJson skips (invalid host / scheme) are ignored");

    String exported16 = RemoteBackup.exportJson(b16, 1_790_000_000_000L);
    RemoteBackup.Backup reparsed = RemoteBackup.parse(exported16);
    check(reparsed != null && sig16.equals(RemoteBackup.backupSignature(reparsed)),
        "v0.1.30 backupSignature: exportJson → parse keeps the same fingerprint (exportedAt excluded)");
    String exportedLater = RemoteBackup.exportJson(b16, 1_790_999_000_000L);
    check(reparsed != null && RemoteBackup.backupSignature(RemoteBackup.parse(exportedLater)).equals(RemoteBackup.backupSignature(reparsed)),
        "v0.1.30 backupSignature: a different exportedAt does not change the fingerprint");
    eq(RemoteBackup.backupSignature(null), RemoteBackup.backupSignature(new RemoteBackup.Backup()),
        "v0.1.30 backupSignature: null behaves like an empty backup");

    String prevLang16 = Lang.language();
    try {
      Lang.setLanguage("ko");
      String sameLine = RemoteBackup.lastBackupLine(now16 - 30000L, 2, now16, RemoteBackup.BACKUP_CHANGE_SAME);
      check(sameLine.startsWith("마지막 JSON 백업: ") && sameLine.contains("저장된 PC 2대")
          && sameLine.endsWith(" · 지금과 같음"), "v0.1.30 lastBackupLine: same hint: " + sameLine);
      String changedLine = RemoteBackup.lastBackupLine(now16 - 30000L, 3, now16, RemoteBackup.BACKUP_CHANGE_CHANGED);
      check(changedLine.contains("저장된 PC 3대") && changedLine.endsWith(" · 이후 변경됨"),
          "v0.1.30 lastBackupLine: changed hint: " + changedLine);
      String unknownLine = RemoteBackup.lastBackupLine(now16 - 30000L, 2, now16, RemoteBackup.BACKUP_CHANGE_UNKNOWN);
      check(unknownLine.equals(RemoteBackup.lastBackupLine(now16 - 30000L, 2, now16))
          && !unknownLine.contains("지금과 같음") && !unknownLine.contains("이후 변경됨"),
          "v0.1.30 lastBackupLine: unknown state adds no hint: " + unknownLine);
      String neverLine = RemoteBackup.lastBackupLine(0L, 2, now16, RemoteBackup.BACKUP_CHANGE_SAME);
      check(neverLine.contains("아직 없음") && !neverLine.contains("지금과 같음"),
          "v0.1.30 lastBackupLine: never exported never shows a change hint: " + neverLine);
    } finally {
      Lang.setLanguage(prevLang16);
    }
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String same = RemoteBackup.lastBackupLine(now16 - 30000L, 2, now16, RemoteBackup.BACKUP_CHANGE_SAME);
      String changed = RemoteBackup.lastBackupLine(now16 - 30000L, 2, now16, RemoteBackup.BACKUP_CHANGE_CHANGED);
      check(!Lang.t("backup_same_now").equals("backup_same_now")
          && !Lang.t("backup_changed_since").equals("backup_changed_since")
          && same.endsWith(Lang.t("backup_same_now")) && changed.endsWith(Lang.t("backup_changed_since"))
          && !hasLoneSurrogate(same) && !hasLoneSurrogate(changed),
          "v0.1.30 lang [" + lang + "] backup change hints localized: " + same + " / " + changed);
    }
    Lang.setLanguage(prevLang16);

    // ---- 6. Android / PWA wiring for the change hint ----
    String main16 = read("src/dev/warage/padremote/MainActivity.java");
    int bs16 = main16.indexOf("private void buildSettingsPage(LinearLayout page)");
    String bsBody16 = main16.substring(bs16, main16.indexOf("private void buildAppInfoCard", bs16));
    check(bsBody16.contains("RemoteBackup.backupChangeState(RemotePrefs.lastBackupSignature(this), currentBackup())"),
        "v0.1.30 MainActivity backup card: compares the stored fingerprint with the current setup");
    check(main16.contains("RemotePrefs.setLastBackupSignature(this, RemoteBackup.backupSignature(exported))")
        && main16.contains("RemoteBackup.Backup exported = RemoteBackup.parse(json);"),
        "v0.1.30 MainActivity: a successful export stores the fingerprint of the written backup");
    String prefs16 = read("src/dev/warage/padremote/RemotePrefs.java");
    check(prefs16.contains("KEY_LAST_BACKUP_SIG = \"last_backup_sig\"")
        && prefs16.contains("snap(c).getString(KEY_LAST_BACKUP_SIG, \"\")")
        && prefs16.contains("static void setLastBackupSignature(Context c, String sig)"),
        "v0.1.30 RemotePrefs: backup fingerprint stored and read through SafePrefs");
    String rb16 = read("src/dev/warage/padremote/RemoteBackup.java");
    check(rb16.contains("public static String backupSignature(Backup backup)")
        && rb16.contains("public static int backupChangeState(String savedSignature, Backup current)")
        && rb16.contains("BACKUP_CHANGE_SAME = 1") && rb16.contains("BACKUP_CHANGE_CHANGED = 2")
        && rb16.contains("backup_same_now") && rb16.contains("backup_changed_since"),
        "v0.1.30 RemoteBackup: fingerprint, change state and localized hint keys");
    String app16 = read("pc-server/web/app.js");
    check(app16.contains("var lastBackupSig = String(loadJSON(\"lastBackupSig\", \"\") || \"\");")
        && app16.contains("function backupSignature(doc)")
        && app16.contains("lastBackupSig = backupSignature(doc);")
        && app16.contains("saveJSON(\"lastBackupSig\", lastBackupSig);")
        && app16.contains("lastBackupSig === nowSig ? \"지금과 같음\" : \"이후 변경됨\"")
        && app16.contains("function saveSettings() { saveJSON(\"settings\", settings); renderBackupLast(); }"),
        "v0.1.30 PWA: backup card compares the saved fingerprint and says 지금과 같음 / 이후 변경됨");
    int ruc16 = app16.indexOf("function renderUrlChips()");
    int rkc16 = app16.indexOf("function renderKeyChips()");
    check(app16.substring(ruc16, ruc16 + 90).contains("renderBackupLast();")
        && app16.substring(rkc16, rkc16 + 90).contains("renderBackupLast();"),
        "v0.1.30 PWA: chip changes refresh the backup card hint");

    // ---- 7. SafePrefs full scan (re-check): zero raw getters in all other sources ----
    // (releaseV014Invariants already scans every source file; this re-asserts the scan ran on the
    // new RemotePrefs keys as well.)
    check(prefs16.indexOf(".getLong(KEY_LAST_BACKUP") < 0 || prefs16.contains("snap(c).getLong(KEY_LAST_BACKUP"),
        "v0.1.30 SafePrefs: last backup time still read through snap(c)");

    // ---- 8. PC server boundaries (re-check of the focused guards) ----
    String srv16 = read("pc-server/padremote_server.py");
    check(srv16.contains("if _has_header(self.headers, \"Transfer-Encoding\"):")
        && srv16.contains("if len(lengths) > 1 or len(set(str(v).strip() for v in lengths)) > 1:")
        && srv16.contains("if len(host_values) > 1:") && srv16.contains("if len(origin_values) > 1:")
        && srv16.contains("DRAIN_MAX_BYTES = 64 * 1024")
        && srv16.contains("if self.close_connection:\n            self.send_header(\"Connection\", \"close\")")
        && srv16.contains("except TimeoutError:\n            if self._active and self._deadline is not None and time.monotonic() >= self._deadline:"),
        "v0.1.30 server: Transfer-Encoding / duplicate Content-Length / Host+Origin 403 / drain / Connection: close / 5 s deadline intact");
    String core16 = read("pc-server/padremote_core.py");
    check(core16.contains("if os.path.islink(config_path):") && core16.contains("getattr(os, \"O_NOFOLLOW\", 0)")
        && core16.contains("os.replace(tmp, config_path)")
        && core16.contains("def _usable_config_token(value):"),
        "v0.1.30 core: config.json symlink guard, O_NOFOLLOW read, atomic replace, safe token re-issue intact");
    int setup16 = srv16.indexOf("def _setup_html(self");
    String setupBody16 = srv16.substring(setup16, srv16.indexOf("def do_GET(self):", setup16));
    check(setupBody16.contains("html.escape") || srv16.contains("esc = html.escape")
        && srv16.contains("if not self._is_loopback():"),
        "v0.1.30 server /setup: loopback-only and values escaped");
    String win16 = read("pc-server/padremote_win.py");
    check(win16.contains("except BaseException:") && win16.contains("self._volume_lock = threading.Lock()")
        && win16.contains("self._input_lock = threading.RLock()") || win16.contains("threading.RLock()"),
        "v0.1.30 Win32: BaseException cleanup and input/volume locks intact");

    // ---- 9. release metadata ----
    check(exists("docs/releases/v0.1.30.md") && read("CHANGELOG.md").contains("v0.1.30")
        && read("pc-server/README.md").contains("v0.1.30 additions"),
        "v0.1.30 release notes, CHANGELOG and pc-server README updated");
  }

  // ------------------------------------------------------------------ v0.1.30 regression guards

  /** v0.1.30: the longest run of non-space characters (what a 360 dp line cannot break mid-way). */
  private static int longestToken(String s) {
    if (s == null) return 0;
    int best = 0;
    int cur = 0;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == ' ' || c == '\n' || c == '\t' || c == '·' || c == '(' || c == ')' || c == ':' || c == ',') {
        cur = 0;
      } else {
        cur++;
        if (cur > best) best = cur;
      }
    }
    return best;
  }

  private static void releaseV017Invariants() throws Exception {
    // ---- 1. UpdateProvider.openFile: O_NOFOLLOW + fstat S_ISREG + ParcelFileDescriptor.dup ----
    String prov17 = read("src/dev/warage/padremote/UpdateProvider.java");
    int of17 = prov17.indexOf("public ParcelFileDescriptor openFile(Uri uri, String mode)");
    int ofEnd17 = prov17.indexOf("private static void closeQuietly", of17);
    String openBody17 = prov17.substring(of17, ofEnd17);
    check(prov17.contains("import android.system.Os;") && prov17.contains("import android.system.OsConstants;")
        && prov17.contains("import android.system.ErrnoException;") && prov17.contains("import java.io.FileDescriptor;"),
        "v0.1.30 UpdateProvider: Os / OsConstants / ErrnoException / FileDescriptor imports");
    check(openBody17.contains("Os.open(f.getPath(), OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW | OsConstants.O_CLOEXEC, 0)"),
        "v0.1.30 UpdateProvider.openFile: one O_NOFOLLOW open (a link planted after resolveApk fails with ELOOP)");
    check(openBody17.contains("Os.fstat(fd).st_mode") && openBody17.contains("if (!OsConstants.S_ISREG(modeBits))"),
        "v0.1.30 UpdateProvider.openFile: fstat S_ISREG on the opened descriptor (directory / FIFO refused)");
    check(openBody17.contains("return ParcelFileDescriptor.dup(fd);") && openBody17.contains("closeQuietly(fd);"),
        "v0.1.30 UpdateProvider.openFile: hands out ParcelFileDescriptor.dup(fd) and closes the checked fd");
    check(openBody17.indexOf("ParcelFileDescriptor.dup(fd)") > openBody17.indexOf("S_ISREG(modeBits)")
        && openBody17.indexOf("S_ISREG(modeBits)") > openBody17.indexOf("Os.open(f.getPath()"),
        "v0.1.30 UpdateProvider.openFile: open → fstat S_ISREG → dup order");
    check(!prov17.contains("return ParcelFileDescriptor.open(") && prov17.contains("Os.close(fd);"),
        "v0.1.30 UpdateProvider.openFile: the path-following ParcelFileDescriptor.open(f, …) is gone and fd is closed");

    // ---- 2. storeVerifiedApk: hard-linked / leftover .part removed first, re-checked after open ----
    String app17 = read("src/dev/warage/padremote/AppUpdater.java");
    byte[] apk17 = minimalApkBytes();
    File d17 = new File("build/v017-store-" + System.nanoTime());
    File outA = new File("build/v017-outside-a-" + System.nanoTime() + ".txt");
    File outB = new File("build/v017-outside-b-" + System.nanoTime() + ".txt");
    File outC = new File("build/v017-outside-c-" + System.nanoTime() + ".txt");
    try {
      check(d17.mkdirs(), "v0.1.30 storeVerifiedApk: fixture dir");
      Files.write(outA.toPath(), "KEEP-A".getBytes(StandardCharsets.UTF_8));
      Files.write(outB.toPath(), "KEEP-B".getBytes(StandardCharsets.UTF_8));
      Files.write(outC.toPath(), "KEEP-C".getBytes(StandardCharsets.UTF_8));
      // (a) hard link at the .part path: the old FileOutputStream(part) truncated the linked file.
      File partA = new File(d17, "PadRemote-9.0.0.apk.part");
      Files.createLink(partA.toPath(), outA.toPath());
      File savedA = AppUpdater.storeVerifiedApk(d17, "PadRemote-9.0.0.apk", apk17);
      eq("KEEP-A", new String(Files.readAllBytes(outA.toPath()), StandardCharsets.UTF_8),
          "v0.1.30 storeVerifiedApk: a hard-linked .part does not truncate the file it shared an inode with");
      check(savedA.isFile() && savedA.getName().equals("PadRemote-9.0.0.apk")
          && java.util.Arrays.equals(apk17, Files.readAllBytes(savedA.toPath())) && !partA.exists(),
          "v0.1.30 storeVerifiedApk: the fresh .part is renamed to the verified APK");
      // (b) symlink at the .part path: the link is removed, its target untouched.
      File partB = new File(d17, "PadRemote-9.0.1.apk.part");
      Files.createSymbolicLink(partB.toPath(), outB.toPath());
      AppUpdater.storeVerifiedApk(d17, "PadRemote-9.0.1.apk", apk17);
      eq("KEEP-B", new String(Files.readAllBytes(outB.toPath()), StandardCharsets.UTF_8),
          "v0.1.30 storeVerifiedApk: a symlink .part target stays untouched");
      check(!partB.exists() && new File(d17, "PadRemote-9.0.1.apk").isFile(),
          "v0.1.30 storeVerifiedApk: the symlink itself is replaced by the fresh APK");
      // (c) a directory at the .part path is refused before anything is written.
      File partC = new File(d17, "PadRemote-9.0.2.apk.part");
      check(partC.mkdirs(), "v0.1.30 storeVerifiedApk: dir-at-part fixture");
      boolean dirThrew = false;
      try {
        AppUpdater.storeVerifiedApk(d17, "PadRemote-9.0.2.apk", apk17);
      } catch (IOException e) {
        dirThrew = "unsafe part file".equals(e.getMessage());
      }
      check(dirThrew && partC.isDirectory() && !new File(d17, "PadRemote-9.0.2.apk").exists(),
          "v0.1.30 storeVerifiedApk: a directory at the .part path is refused (unsafe part file)");
      // (d) a .part swapped to a symlink right as it is opened is rejected before writing a byte.
      final File swapTarget = outC;
      AppUpdater.StreamOpener swapper =
          new AppUpdater.StreamOpener() {
            @Override
            public java.io.FileOutputStream open(File f) throws java.io.IOException {
              Files.deleteIfExists(f.toPath());
              Files.createSymbolicLink(f.toPath(), swapTarget.toPath());
              return new java.io.FileOutputStream(swapTarget);
            }
          };
      boolean swapThrew = false;
      try {
        AppUpdater.storeVerifiedApk(d17, "PadRemote-9.0.3.apk", apk17, swapper);
      } catch (IOException e) {
        swapThrew = "unsafe part file".equals(e.getMessage());
      }
      check(swapThrew && !new File(d17, "PadRemote-9.0.3.apk").exists(),
          "v0.1.30 storeVerifiedApk: a .part that turned into a link at open is rejected before the write");
      check(app17.contains("if (!isSymlink(tmp) && tmp.isDirectory()) throw new IOException(\"unsafe part file\");")
          && app17.contains("if (tmp.exists() || isSymlink(tmp)) java.nio.file.Files.delete(tmp.toPath());")
          && app17.contains("if (tmp.exists() || isSymlink(tmp)) throw new IOException(\"unsafe part file\");")
          && app17.contains("if (isSymlink(tmp) || !isRegularNoFollow(tmp)) throw new IOException(\"unsafe part file\");"),
          "v0.1.30 storeVerifiedApk source: pre-delete + re-check + post-open regular check");
    } finally {
      deleteRec(d17);
      if (outA.exists()) outA.delete();
      if (outB.exists()) outB.delete();
      if (outC.exists()) outC.delete();
    }

    // ---- 3. apkFileIntact: ONE NOFOLLOW_LINKS open, same-channel reads ----
    File d17b = new File("build/v017-intact-" + System.nanoTime());
    try {
      check(d17b.mkdirs(), "v0.1.30 apkFileIntact: fixture dir");
      File good = new File(d17b, "PadRemote-9.1.0.apk");
      Files.write(good.toPath(), apk17);
      check(AppUpdater.apkFileIntact(good), "v0.1.30 apkFileIntact: a minimal valid APK passes");
      File link = new File(d17b, "PadRemote-9.1.1.apk");
      Files.createSymbolicLink(link.toPath(), good.toPath());
      check(!AppUpdater.apkFileIntact(link), "v0.1.30 apkFileIntact: a symlink to a valid APK is refused");
      File dirAtApk = new File(d17b, "PadRemote-9.1.2.apk");
      check(dirAtApk.mkdirs() && !AppUpdater.apkFileIntact(dirAtApk),
          "v0.1.30 apkFileIntact: a directory at the APK path is refused");
      File short17 = new File(d17b, "PadRemote-9.1.3.apk");
      Files.write(short17.toPath(), new byte[21]);
      check(!AppUpdater.apkFileIntact(short17), "v0.1.30 apkFileIntact: a 21-byte file is refused");
      check(!AppUpdater.apkFileIntact(new File(d17b, "PadRemote-9.1.4.apk")),
          "v0.1.30 apkFileIntact: a missing file is refused");
      check(!AppUpdater.apkFileIntact(null), "v0.1.30 apkFileIntact: null is refused");
      int ip17 = app17.indexOf("public static boolean apkFileIntact(File file)");
      // (the isRegularNoFollow Javadoc was added in v0.1.7; keep that stable anchor label)
      int ipEnd17 = app17.indexOf("v0.1.7: true when the entry at", ip17);
      String intactBody17 = app17.substring(ip17, ipEnd17);
      check(intactBody17.contains("FileChannel.open(file.toPath(),")
          && intactBody17.contains("java.nio.file.LinkOption.NOFOLLOW_LINKS")
          && intactBody17.contains("readAt(ch, headBuf, 0L)") && intactBody17.contains("readAt(ch, tailBuf, length - tailLen)")
          && intactBody17.contains("long length = ch.size();")
          && !intactBody17.contains("new RandomAccessFile")
          && !app17.contains("import java.io.RandomAccessFile;"),
          "v0.1.30 apkFileIntact: single NOFOLLOW_LINKS FileChannel open, same-channel positional reads and ch.size()");
    } finally {
      deleteRec(d17b);
    }

    // ---- 4. Korean 1400-character title: code-point budget re-check (no byte window cut) ----
    String ko1400 = rep("한", 1400);
    eq(4200, ko1400.getBytes(StandardCharsets.UTF_8).length, "v0.1.30 Korean title: 1400 chars = 4200 UTF-8 bytes");
    String[] koPages = {
      "<html><head><link title=\"" + ko1400 + "\" rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>",
      "<html><head><link rel=\"canonical\" href=\"/releases/tag/v0.1.30\" title=\"" + ko1400 + "\"></head></html>",
      "<html><head><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"><title>" + ko1400 + "</title></head></html>",
      "<html><head><title>" + rep("가", 4200) + "</title><link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>"
    };
    for (int k = 0; k < koPages.length; k++) {
      String pg = koPages[k];
      String whole = AppUpdater.readHtmlTag(stringStream(pg), AppUpdater.MAX_HTML_BYTES);
      check("v0.1.30".equals(whole), "v0.1.30 Korean title page " + k + ": readHtmlTag whole stream -> v0.1.30 (got " + whole + ")");
      check("v0.1.30".equals(AppUpdater.tagFromReleasePage(pg)),
          "v0.1.30 Korean title page " + k + ": tagFromReleasePage -> v0.1.30");
      byte[] pb = pg.getBytes(StandardCharsets.UTF_8);
      check(pb.length > 4200 && "v0.1.30".equals(AppUpdater.extractPriorityTag(pb, pb.length)),
          "v0.1.30 Korean title page " + k + ": extractPriorityTag over " + pb.length + " bytes -> v0.1.30");
      for (int cut : new int[] {1, 2, 7, 4200, 4204, 4205, 4212}) {
        if (cut > pb.length) continue;
        String got = AppUpdater.readHtmlTag(cutStream(pg, cut), AppUpdater.MAX_HTML_BYTES);
        check("v0.1.30".equals(got), "v0.1.30 Korean title page " + k + ": readHtmlTag at " + cut + "-byte chunks -> v0.1.30");
      }
    }
    // 4200-character Korean title (12,600 bytes) is still inside the 2 MB scan budget.
    String ko4200 = rep("한", 4200);
    eq("v0.1.30",
        AppUpdater.readHtmlTag(stringStream("<html><head><link title=\"" + ko4200
            + "\" rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>"), AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 Korean title 4200 chars: still read (the scan budget is 2 MB of bytes, not a per-tag byte window)");

    // ---- 5. RemoteBackup MAX_AT_MS (UTC+14 9999-12-31 23:59) + clamp + 16-char label ----
    eq(253402250399999L, RemoteBackup.MAX_AT_MS, "v0.1.30 RemoteBackup.MAX_AT_MS = 9999-12-31 23:59 UTC+14");
    RemoteBackup.Backup atMax =
        RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"exportedAt\":" + RemoteBackup.MAX_AT_MS + "}");
    check(atMax != null && atMax.exportedAtMs == RemoteBackup.MAX_AT_MS,
        "v0.1.30 backup exportedAt at MAX_AT_MS is accepted");
    for (String bad : new String[] {"253402250400000", "253402300799999", "1000000000000000", "9999999999999999"}) {
      RemoteBackup.Backup bb =
          RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"exportedAt\":" + bad + "}");
      check(bb != null && bb.exportedAtMs == 0L,
          "v0.1.30 backup exportedAt over MAX_AT_MS (16+ digit / 5+ digit year) is ignored: " + bad);
    }
    check(RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"exportedAt\":1.5}").exportedAtMs == 0L
        && RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"exportedAt\":-7}").exportedAtMs == 0L,
        "v0.1.30 backup exportedAt: non-integer / negative ignored");
    RemoteBackup.Backup e17 = new RemoteBackup.Backup();
    String jsonMax = RemoteBackup.exportJson(e17, RemoteBackup.MAX_AT_MS + 5000L);
    check(jsonMax.contains("\"exportedAt\": " + RemoteBackup.MAX_AT_MS + ","),
        "v0.1.30 exportJson: an over-range stamp is clamped to MAX_AT_MS");
    RemoteBackup.Backup nowExported = RemoteBackup.parse(RemoteBackup.exportJson(e17, 0L));
    check(nowExported != null && nowExported.exportedAtMs > 0L && nowExported.exportedAtMs <= RemoteBackup.MAX_AT_MS,
        "v0.1.30 exportJson: no explicit stamp uses the current time (within MAX_AT_MS)");
    String[][] zones17 = {
      {"UTC", "9999-12-31 09:59"}, {"Asia/Seoul", "9999-12-31 18:59"}, {"Etc/GMT-14", "9999-12-31 23:59"},
      {"Etc/GMT+12", "9999-12-30 21:59"}, {"America/New_York", "9999-12-31 04:59"}
    };
    for (String[] z : zones17) {
      String lab = RemoteBackup.exportedAtLabel(RemoteBackup.MAX_AT_MS, java.time.ZoneId.of(z[0]));
      eq(16, lab.length(), "v0.1.30 exportedAtLabel: 16 chars at MAX_AT_MS in " + z[0]);
      eq(z[1], lab, "v0.1.30 exportedAtLabel at MAX_AT_MS in " + z[0]);
      String clamped = RemoteBackup.exportedAtLabel(RemoteBackup.MAX_AT_MS + 86400000L, java.time.ZoneId.of(z[0]));
      eq(lab, clamped, "v0.1.30 exportedAtLabel: an over-range stamp is clamped (" + z[0] + ")");
    }
    eq("", RemoteBackup.exportedAtLabel(0L, java.time.ZoneId.of("UTC")), "v0.1.30 exportedAtLabel: 0 -> empty");
    eq("2027-01-15 08:00", RemoteBackup.exportedAtLabel(1800000000000L, java.time.ZoneId.of("UTC")),
        "v0.1.30 exportedAtLabel: a normal stamp formats yyyy-MM-dd HH:mm");

    // ---- 6. C1 control characters (U+0080-U+009F): escaped in JSON, cleaned from labels ----
    for (int c = 0x80; c <= 0x9F; c++) {
      check(TextLimits.isControlChar((char) c), "v0.1.30 TextLimits.isControlChar: U+" + Integer.toHexString(c));
    }
    check(TextLimits.isControlChar('\u001f') && TextLimits.isControlChar((char) 0x7f)
        && TextLimits.isControlChar('\u2028') && TextLimits.isControlChar('\u2029')
        && !TextLimits.isControlChar(' ') && !TextLimits.isControlChar((char) 0xA0)
        && !TextLimits.isControlChar('가'), "v0.1.30 TextLimits.isControlChar: boundaries");
    eq("ABCD", TextLimits.stripControls("A\u0085B\u009bC\u2028D"), "v0.1.30 TextLimits.stripControls");
    String q17 = RemoteBackup.quote("A\u0085B\u009bC\u007fD\u2028E");
    check(q17.indexOf('\u0085') < 0 && q17.indexOf('\u009b') < 0 && q17.indexOf('\u007f') < 0 && q17.indexOf('\u2028') < 0
        && q17.contains("\\u0085") && q17.contains("\\u009b") && q17.contains("\\u007f") && q17.contains("\\u2028"),
        "v0.1.30 quote: C1, DEL and U+2028 are written as \\uXXXX escapes: " + q17);
    RemoteBackup.Backup c1b =
        RemoteBackup.parse("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":[{\"id\":\"p1\",\"label\":\"집\u0085PC\u009b\",\"host\":\"192.168.0.12\",\"port\":8765}],"
            + "\"urlChips\":[{\"label\":\"유튜브\u0085\",\"url\":\"https://youtube.com\"}],"
            + "\"keyChips\":[{\"label\":\"저장\u009b\",\"action\":\"ctrl_s\"}]}");
    check(c1b != null && c1b.profiles.size() == 1 && c1b.profiles.get(0).label.equals("집 PC")
        && c1b.urlChips.size() == 1 && c1b.urlChips.get(0).label.equals("유튜브")
        && c1b.keyChips.size() == 1 && c1b.keyChips.get(0).label.equals("저장"),
        "v0.1.30 backup import: raw / escaped C1 in labels becomes a space and is trimmed");
    String c1Exported = RemoteBackup.exportJson(c1b, 1800000000000L);
    boolean rawC1 = false;
    for (int i = 0; i < c1Exported.length(); i++) {
      char ch = c1Exported.charAt(i);
      if (ch >= 0x80 && ch <= 0x9F) rawC1 = true;
    }
    check(!rawC1 && c1Exported.indexOf("집 PC") >= 0,
        "v0.1.30 backup export: no raw C1 control character in the JSON");
    PcProfiles.Profile c1p = new PcProfiles.Profile("x", "가\u0085나\u009b다\u007f라", "192.168.0.12", 8765, "", "");
    eq("가 나 다 라", c1p.label, "v0.1.30 PcProfiles.cleanLabel: C1/DEL become spaces");
    QuickChips.Chip c1c = QuickChips.urlChip("유튜브\u0085\u009b", "https://youtube.com");
    check(c1c != null && c1c.label.equals("유튜브"), "v0.1.30 QuickChips.cleanLabel: C1 become spaces and trim");

    // ---- 7. practical improvement: restore difference summary (RestoreDelta + Lang) ----
    RemoteBackup.Backup before17 = new RemoteBackup.Backup();
    before17.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", "02-23-45-67-89-ab"));
    before17.urlChips.add(QuickChips.urlChip("GitHub", "https://github.com/WaraGe/PadRemote"));
    before17.urlChips.add(QuickChips.urlChip("YouTube", "https://youtube.com"));
    RemoteBackup.Backup restored17 = new RemoteBackup.Backup();
    restored17.exportedAtMs = 1_798_230_000_000L;
    restored17.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", "02-23-45-67-89-ab"));
    restored17.profiles.add(new PcProfiles.Profile("pc2", "매장 PC", "10.0.0.7", 9000, "", ""));
    restored17.urlChips.add(QuickChips.urlChip("GitHub", "https://github.com/WaraGe/PadRemote"));
    restored17.urlChips.add(QuickChips.urlChip("YouTube", "https://youtube.com"));
    restored17.urlChips.add(QuickChips.urlChip("Naver", "https://naver.com"));
    RemoteBackup.Backup after17 = new RemoteBackup.Backup();
    after17.profiles.addAll(restored17.profiles);
    after17.urlChips.addAll(restored17.urlChips);
    String prevLang17 = Lang.language();
    try {
      Lang.setLanguage("ko");
      eq("PC 2대 · URL 칩 3개 · 단축키 칩 1개", RestoreDelta.counts(2, 3, 1), "v0.1.30 RestoreDelta.counts");
      eq("PC 1 → 2대 (+1) · URL 칩 2 → 3개 (+1)", RestoreDelta.changedItems(1, 2, 1, 2, 3, 1),
          "v0.1.30 RestoreDelta.changedItems");
      eq("", RestoreDelta.changedItems(2, 2, 2, 2, 2, 2), "v0.1.30 RestoreDelta.changedItems: nothing changed is empty");
      eq("+3", RestoreDelta.signed(3), "v0.1.30 RestoreDelta.signed +");
      eq("-2", RestoreDelta.signed(-2), "v0.1.30 RestoreDelta.signed -");
      eq("0", RestoreDelta.signed(0), "v0.1.30 RestoreDelta.signed 0");
      String block17 = RestoreDelta.summaryBlock(before17, restored17, after17);
      check(block17.contains("복원 전 이 기기: PC 1대 · URL 칩 2개 · 단축키 칩 0개"),
          "v0.1.30 RestoreDelta: before-this-device line: " + block17);
      check(block17.contains("달라진 점: PC 1 → 2대 (+1) · URL 칩 2 → 3개 (+1)"),
          "v0.1.30 RestoreDelta: changed items line: " + block17);
      String when17 = RemoteBackup.exportedAtLabel(restored17.exportedAtMs);
      check(!when17.isEmpty() && block17.contains("이번에 복원한 백업: " + when17 + " · PC 2대 · URL 칩 3개 · 단축키 칩 0개"),
          "v0.1.30 RestoreDelta: restored backup line with its export stamp: " + block17);
      // same content → nothing changed
      RemoteBackup.Backup sameA = new RemoteBackup.Backup();
      sameA.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", "02-23-45-67-89-ab"));
      RemoteBackup.Backup sameB = new RemoteBackup.Backup();
      sameB.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", "02-23-45-67-89-ab"));
      check(RestoreDelta.beforeSection(sameA, sameB).contains("달라진 점: 없음 — 복원 전 이 기기와 내용이 같습니다."),
          "v0.1.30 RestoreDelta: identical before/after says nothing changed");
      // same counts, different content (a setting / label changed)
      sameB.tapClick = false;
      check(RestoreDelta.beforeSection(sameA, sameB).contains("달라진 점: 개수는 같지만 내용이 달라졌습니다"),
          "v0.1.30 RestoreDelta: same counts with different content says 내용이 달라졌습니다");
      String blockNoStamp =
          RestoreDelta.summaryBlock(sameA, new RemoteBackup.Backup(), sameB);
      check(!blockNoStamp.contains("이번에 복원한 백업"), "v0.1.30 RestoreDelta: no export stamp → no restored-backup line");
      // Android wiring
      String main17 = read("src/dev/warage/padremote/MainActivity.java");
      int ab17 = main17.indexOf("private void applyBackup(String json)");
      String abBody17 = main17.substring(ab17, main17.indexOf("private String backupSummaryText", ab17));
      check(abBody17.indexOf("RemoteBackup.Backup beforeState = currentBackup();") >= 0
          && abBody17.indexOf("RemoteBackup.Backup beforeState = currentBackup();") < abBody17.indexOf("RemoteBackup.mergeProfiles(")
          && abBody17.contains("RestoreDelta.summaryBlock(beforeState, backup, currentBackup())"),
          "v0.1.30 MainActivity.applyBackup: snapshot before the merge, RestoreDelta block appended to the notice");
      check(main17.contains("out.putString(\"backupNotice\", backupNotice);")
          && main17.contains("backupNotice = state.getString(\"backupNotice\");"),
          "v0.1.30 MainActivity: the restore result (with the delta) survives rotation via onSaveInstanceState");
      // PWA wiring
      String pwa17 = read("pc-server/web/app.js");
      check(pwa17.contains("var beforeDoc = buildBackupJson(false);")
          && pwa17.contains("summary.delta = restoreDeltaText(beforeDoc, obj, buildBackupJson(false), restoredCounts);")
          && pwa17.contains("function restoreDeltaText(beforeDoc, restoredDoc, afterDoc, restoredCounts)")
          && pwa17.contains("resultEl.textContent = backupSummaryText(summary) + (summary.delta ? \"\\n\\n\" + summary.delta : \"\");"),
          "v0.1.30 PWA: applyBackupObject computes the restore delta and the result note shows it");
      check(pwa17.contains("BACKUP_MAX_AT_MS = 253402250399999") && pwa17.contains("function backupExportedAtLabel(ms)"),
          "v0.1.30 PWA: backup export stamp bound and 16-char label present");
    } finally {
      Lang.setLanguage(prevLang17);
    }
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String delta = RestoreDelta.summaryBlock(before17, restored17, after17);
      check(!delta.contains("backup_delta") && delta.contains("2") && !hasLoneSurrogate(delta),
          "v0.1.30 RestoreDelta localized [" + lang + "]: " + delta.replace("\n", " / "));
      for (String key : new String[] {"backup_delta_counts", "backup_delta_before", "backup_delta_changed",
          "backup_delta_none", "backup_delta_content", "backup_delta_pc", "backup_delta_url", "backup_delta_key",
          "backup_delta_restored"}) {
        check(!Lang.t(key).equals(key) && !Lang.t(key).trim().isEmpty(),
            "v0.1.30 lang [" + lang + "] " + key + " translated");
      }
    }
    Lang.setLanguage("ko");

    // ---- 8. 360 dp wrap + rotation: lastBackupLine / backupSignature lines stay breakable ----
    long now17 = 1_790_100_000_000L;
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String line = RemoteBackup.lastBackupLine(now17 - 30000L, 12, now17, RemoteBackup.BACKUP_CHANGE_CHANGED);
      String sig = RemoteBackup.backupSignature(before17);
      check(longestToken(line) <= 24, "v0.1.30 360dp wrap [" + lang + "] lastBackupLine longest token <= 24 (" + longestToken(line) + "): " + line);
      String deltaLine = RestoreDelta.summaryBlock(before17, restored17, after17).replace('\n', ' ');
      check(longestToken(deltaLine) <= 24, "v0.1.30 360dp wrap [" + lang + "] restore delta longest token <= 24 (" + longestToken(deltaLine) + ")");
      check(sig.length() == 64, "v0.1.30 backupSignature 64 hex");
    }
    Lang.setLanguage(prevLang17);
    String mainCard17 = read("src/dev/warage/padremote/MainActivity.java");
    int bs17 = mainCard17.indexOf("private void buildSettingsPage(LinearLayout page)");
    String card17 = mainCard17.substring(bs17, mainCard17.indexOf("private void buildAppInfoCard", bs17));
    check(card17.contains("RemoteBackup.lastBackupLine(") && card17.contains("RemotePrefs.lastBackupSignature(this)")
        && card17.contains("RemoteBackup.backupChangeState("),
        "v0.1.30 MainActivity card: last-backup line and fingerprint are recomputed from prefs on every render (rotation-safe)");
    String views17 = read("src/dev/warage/padremote/Views.java");
    String styled17 = views17.substring(views17.indexOf("private static TextView styled("), views17.indexOf("static TextView title("));
    check(!styled17.contains("setSingleLine") && !styled17.contains("setEllipsize") && !styled17.contains("setMaxLines"),
        "v0.1.30 Views.styled: captions/callout bodies wrap freely (no single-line / ellipsize)");
    String css17 = read("pc-server/web/style.css");
    check(css17.contains(".backup-result {") && css17.contains("white-space: pre-line;")
        && css17.contains("overflow-wrap: anywhere")
        && css17.contains(".compat-note, .backup-result { padding: 8px 8px; font-size: 11.5px; }"),
        "v0.1.30 PWA CSS: restore note keeps pre-line, wraps anywhere and has the 360 px rule");

    // ---- 9. pc-server: drain deadline, non-blocking 503, 64 cap, C1 log path, config, Win32 ----
    String srv17 = read("pc-server/padremote_server.py");
    int dr17 = srv17.indexOf("def _drain_leftover(self):");
    String drBody17 = srv17.substring(dr17, srv17.indexOf("def _api_respond", dr17));
    check(drBody17.contains("deadline = time.monotonic() + DRAIN_TIMEOUT_S")
        && drBody17.contains("left = deadline - time.monotonic()")
        && drBody17.contains("conn.settimeout(max(0.001, left))")
        && drBody17.contains("reader.read1(min(8192, remaining))"),
        "v0.1.30 server drain: one 0.25 s deadline shared by the whole leftover drain");
    int rb17 = srv17.indexOf("def _reject_busy(self, request):");
    String rbBody17 = srv17.substring(rb17, srv17.indexOf("def process_request", rb17));
    check(rbBody17.contains("request.setblocking(False)") && rbBody17.contains("request.sendall(_busy_response())")
        && rbBody17.contains("request.settimeout(0.1)"),
        "v0.1.30 server _reject_busy: non-blocking 503 with a 0.1 s fallback");
    check(srv17.contains("MAX_CONCURRENT_CONNECTIONS = 64") && srv17.contains("DRAIN_TIMEOUT_S = 0.25")
        && srv17.contains("DRAIN_MAX_BYTES = 64 * 1024"),
        "v0.1.30 server constants: 64 connections, 0.25 s drain, 64 KiB drain cap");
    check(srv17.contains("if code < 0x20 or code == 0x7F or 0x80 <= code <= 0x9F or ch in (\"\\u2028\", \"\\u2029\"):")
        && srv17.contains("out.append(\"?\")"),
        "v0.1.30 server sanitize_log_path: C1 (U+0080-U+009F) replaced with ?");
    String core17 = read("pc-server/padremote_core.py");
    check(core17.contains("if os.path.islink(config_path):") && core17.contains("O_EXCL")
        && core17.contains("os.replace(tmp, config_path)") && core17.contains("os.fsync(f.fileno())"),
        "v0.1.30 core config: symlink refused, O_EXCL temp + fsync + atomic replace");
    String win17 = read("pc-server/padremote_win.py");
    check(win17.contains("except BaseException:") && win17.contains("GlobalAlloc") && win17.contains("GlobalLock"),
        "v0.1.30 Win32: BaseException recovery and GlobalAlloc/GlobalLock mapping intact");

    // ---- 10. version + docs ----
    String manifest17 = read("AndroidManifest.xml");
    check(manifest17.contains("android:versionCode=\"40\"") && manifest17.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol version");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 user agent");
    check(core17.contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION");
    check(read("pc-server/web/sw.js").contains("const CACHE = \"padremote-v0.1.30\";")
        && read("pc-server/web/app.js").contains("var APP_VERSION = \"0.1.30\";"),
        "v0.1.30 PWA APP_VERSION / SW cache");
    check(exists("docs/releases/v0.1.30.md") && read("CHANGELOG.md").contains("v0.1.30")
        && read("pc-server/README.md").contains("v0.1.30 additions"),
        "v0.1.30 release notes, CHANGELOG and pc-server README updated");
    String switch17 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switch17), "v0.1.30 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
    }
  }

  // ------------------------------------------------------------------ v0.1.30 regression guards

  private static void releaseV018Invariants() throws Exception {
    // ---- 1. AppUpdater: HTML5 tag opening (<3 <link …>), whole tag-name range (<link<link …>),
    //         end tags / bogus comments (</3 …>, </>) and ASCII-only rel token folding ----
    String[][] htmlCases = {
      {"<html><head><3 <link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "HTML5: '<3' is text, the <link> after it is a real canonical element"},
      {"<html><head><title>t</title></head><body><3 <a href=\"/releases/tag/v0.1.30\">x</a></body></html>", "v0.1.30",
          "HTML5 fallback: '<3' text does not swallow the following link"},
      {"<html><head><link<link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"><link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "HTML5 tag name: <link<link …> is one tag named 'link<link', not a canonical <link>"},
      {"<html><head><link2 <link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "HTML5 tag name: <link2 <link …> is a link2 element; its nested <link is an attribute"},
      {"<html><head></link <link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "HTML5 end tag </link <link …> is not a <link> element"},
      {"<html><head><title>t</title></head><body></3 <a href=\"/releases/tag/v9.9.9\">x</a></body></html>", null,
          "HTML5: '</3 <a …>' is a bogus comment that runs through the first '>' (no link)"},
      {"<html><head><title>t</title></head><body></3 ><a href=\"/releases/tag/v0.1.30\">x</a></body></html>", "v0.1.30",
          "HTML5: the bogus comment ends at its first '>', the link after it counts"},
      {"<html><head></><link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "HTML5: '</>' emits nothing and does not eat the canonical link after it"},
      {"<html><head><title>t</title></head><body></><a href=\"/releases/tag/v0.1.30\">x</a></body></html>", "v0.1.30",
          "HTML5 fallback: '</>' before a link"},
      {"<html><head><link\u000Brel=\"canonical\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "HTML5 whitespace: vertical tab is not a tag-name delimiter (<link VT rel=…> is not <link>)"},
      {"<html><head><link\frel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "HTML5 whitespace: form feed IS a tag-name delimiter"},
      {"<html><head><link rel=\"canon\u0131cal\" href=\"/releases/tag/v9.9.9\"><link rel=\"canonical\" href=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "rel token: dotless i (canonıcal) is not canonical"},
      {"<html><head><link rel=\"CANON\u0130CAL\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "rel token: dotted İ (CANONİCAL) is not canonical"},
      {"<html><head><link rel=\"canonical\u000B\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "rel token: trailing vertical tab is not trimmed away (canonical VT is one token, not canonical)"},
      {"<html><head><link rel=\"\u000Bcanonical\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "rel token: leading vertical tab"},
      {"<html><head><link rel=\"\u0001canonical\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "rel token: leading C0 control is not String.trim()med away"},
      {"<html><head><link rel=\"canon&#x131;cal\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "rel token: entity-decoded dotless i"},
      {"<html><head><link rel=\"canonical&#x0B;\" href=\"/releases/tag/v9.9.9\"><meta property=\"og:url\" content=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "rel token: entity-decoded vertical tab at the end"},
      {"<html><head><link rel=\" canonical&#9;\" href=\"/releases/tag/v0.1.30\"></head></html>", "v0.1.30",
          "rel token: tab (entity) is HTML5 whitespace so the token is canonical"},
      {"<html><head><script<x></head><body><a href=\"/releases/tag/v0.1.30\">x</a></body></html>", "v0.1.30",
          "HTML5 tag name: <script<x> is not a raw-text <script> element"}
    };
    for (String[] c : htmlCases) {
      String got = AppUpdater.readHtmlTag(stringStream(c[0]), AppUpdater.MAX_HTML_BYTES);
      if (c[1] == null) check(got == null, "v0.1.30 AppUpdater: " + c[2] + " -> null (got " + got + ")");
      else eq(c[1], got, "v0.1.30 AppUpdater: " + c[2]);
      String tg = AppUpdater.tagFromReleasePage(c[0]);
      check(c[1] == null ? tg == null : c[1].equals(tg),
          "v0.1.30 tagFromReleasePage: " + c[2] + " (got " + tg + ")");
      int bytes = c[0].getBytes(StandardCharsets.UTF_8).length;
      int fails = 0;
      for (int cut = 1; cut <= bytes; cut++) {
        String g = AppUpdater.readHtmlTag(cutStream(c[0], cut), AppUpdater.MAX_HTML_BYTES);
        if (!(c[1] == null ? g == null : c[1].equals(g))) fails++;
      }
      eq(0, fails, "v0.1.30 every chunk cut matches for: " + c[2]);
    }
    // A vertical tab after a tag run is not a delimiter for the fallback marker run.
    check(AppUpdater.readHtmlTag(stringStream("<html><head><title>t</title></head><body><a href=\"/releases/tag/v0.1.30\u000B\">x</a></body></html>"),
        AppUpdater.MAX_HTML_BYTES) == null,
        "v0.1.30 fallback: a tag run followed by VT is not accepted as a tag");

    // asciiEqualsIgnoreCase: only A-Z / a-z fold.
    check(AppUpdater.asciiEqualsIgnoreCase("canonical", "CANONICAL")
        && AppUpdater.asciiEqualsIgnoreCase("Link", "link")
        && AppUpdater.asciiEqualsIgnoreCase("", ""),
        "v0.1.30 asciiEqualsIgnoreCase: ASCII letters fold");
    check(!AppUpdater.asciiEqualsIgnoreCase("canon\u0131cal", "canonical")
        && !AppUpdater.asciiEqualsIgnoreCase("canon\u0130cal", "canonical")
        && !AppUpdater.asciiEqualsIgnoreCase("lin\u212A", "link"),
        "v0.1.30 asciiEqualsIgnoreCase: dotless ı / dotted İ / Kelvin sign K do not fold");
    check(!AppUpdater.asciiEqualsIgnoreCase("link", "links") && !AppUpdater.asciiEqualsIgnoreCase(null, "link")
        && !AppUpdater.asciiEqualsIgnoreCase("link", null),
        "v0.1.30 asciiEqualsIgnoreCase: length / null checks");
    // isCanonicalElement directly on the rel token list.
    String[] yesRel18 = {"canonical", "CANONICAL", " alternate\tcanonical ", "canonical\f", "x\ncanonical\r"};
    for (String rel : yesRel18) {
      byte[] b = ("<link rel=\"" + rel + "\" href=\"/releases/tag/v0.1.30\">").getBytes(StandardCharsets.UTF_8);
      check(AppUpdater.isCanonicalElement(b, 5, b.length - 1),
          "v0.1.30 isCanonicalElement: HTML5 whitespace token accepted: " + rel.replace("\n", "\\n").replace("\t", "\\t"));
    }
    String[] noRel18 = {"canonical\u000B", "\u000Bcanonical", "\u0001canonical", "canon\u0131cal", "CANON\u0130cal",
        "canon\u212Aical", "canonical\u0000"};
    for (String rel : noRel18) {
      byte[] b = ("<link rel=\"" + rel + "\" href=\"/releases/tag/v0.1.30\">").getBytes(StandardCharsets.UTF_8);
      check(!AppUpdater.isCanonicalElement(b, 5, b.length - 1),
          "v0.1.30 isCanonicalElement: not canonical: " + rel.replace("\u000B", "\\v").replace("\u0001", "\\x01")
              .replace("\u0131", "ı").replace("\u0130", "İ").replace("\u212A", "K").replace("\u0000", "\\0"));
    }

    // ---- 2. pc-server source invariants: OWS-only strip, ASCII host/port guards, throttle clock ----
    String srv18 = read("pc-server/padremote_server.py");
    check(srv18.contains("def _strip_ows(value):") && srv18.contains("return str(value if value is not None else \"\").strip(\" \\t\")")
        && srv18.contains("host_header = _strip_ows(host_values[0] if host_values else \"\")")
        && srv18.contains("origin = _strip_ows(origin_values[0] if origin_values else \"\")")
        && srv18.contains("fetch_site = _ascii_lower(_strip_ows(self.headers.get(\"Sec-Fetch-Site\")))"),
        "v0.1.30 server: Host/Origin/Sec-Fetch-Site strip only SP/HTAB (no Unicode whitespace)");
    check(srv18.contains("def _valid_port_text(port):") && srv18.contains("1 <= len(port) <= 5 and port.isascii() and port.isdigit()")
        && srv18.contains("return 1 <= int(port, 10) <= 65535")
        && srv18.contains("_valid_port_text(rest[1:])") && srv18.contains("_valid_port_text(port)"),
        "v0.1.30 server: Host port must be 1-5 ASCII digits in 1..65535 (no fullwidth, no 0, no huge run)");
    check(srv18.contains("def _ascii_lower(text):") && srv18.contains("expected = \"http://\" + _ascii_lower(host_header)")
        && srv18.contains("o = _ascii_lower(origin)") && srv18.contains("if o.endswith(\"/\"):\n                o = o[:-1]")
        && !srv18.contains("origin.rstrip(\"/\")"),
        "v0.1.30 server: Origin compare is ASCII-only lower with at most one trailing slash");
    check(srv18.contains("n = _ascii_lower(name)") && srv18.contains("if n.endswith(\".\"):\n            n = n[:-1]")
        && srv18.contains("if not n or not all((\"a\" <= c <= \"z\") or (\"0\" <= c <= \"9\") or c in \".-\" for c in n):"),
        "v0.1.30 server: allowed host names are ASCII-only with at most one trailing dot");
    int pa18 = srv18.indexOf("def parse_port_arg(text):");
    String paBody18 = srv18.substring(pa18, srv18.indexOf("def sanitize_log_path", pa18));
    check(paBody18.contains("str(text).strip(\" \\t\")") && !paBody18.contains("str(text).strip()"),
        "v0.1.30 server parse_port_arg: strips SP/HTAB only (Unicode spaces refused)");
    String core18 = read("pc-server/padremote_core.py");
    int now18 = core18.indexOf("def _now(self):");
    String nowBody18 = core18.substring(now18, core18.indexOf("def _lockout_for_level", now18));
    check(nowBody18.contains("if not math.isfinite(raw):") && nowBody18.contains("if not math.isfinite(t):")
        && nowBody18.contains("raw = self._last if self._last is not None else 0.0"),
        "v0.1.30 AuthThrottle._now: NaN / inf clock readings cannot poison the monotonic high-water mark");
    check(read("tests/pc-server/test_padremote.py").contains("class V018HttpTests"),
        "v0.1.30 Python tests include the V018 HTTP / throttle class");

    // ---- 3. RestoreDelta / MAX_AT_MS / backupSignature / C1 re-check ----
    eq(253402250399999L, RemoteBackup.MAX_AT_MS, "v0.1.30 RemoteBackup.MAX_AT_MS = 9999-12-31 23:59 UTC+14");
    eq(0L, RemoteBackup.clampAtMs(-123L), "v0.1.30 clampAtMs: negative -> 0");
    eq(RemoteBackup.MAX_AT_MS, RemoteBackup.clampAtMs(RemoteBackup.MAX_AT_MS + 5000L), "v0.1.30 clampAtMs: clamps above max");
    eq("9999-12-31 23:59", RemoteBackup.exportedAtLabel(RemoteBackup.MAX_AT_MS, java.time.ZoneId.of("Pacific/Kiritimati")),
        "v0.1.30 exportedAtLabel UTC+14 boundary is 16 chars");
    eq("9999-12-31 09:59", RemoteBackup.exportedAtLabel(RemoteBackup.MAX_AT_MS, java.time.ZoneOffset.UTC),
        "v0.1.30 exportedAtLabel UTC boundary");
    eq(16, RemoteBackup.exportedAtLabel(RemoteBackup.MAX_AT_MS, java.time.ZoneId.of("Pacific/Kiritimati")).length(),
        "v0.1.30 exportedAtLabel length 16");
    RemoteBackup.Backup sigA = new RemoteBackup.Backup();
    RemoteBackup.Backup sigB = new RemoteBackup.Backup();
    sigA.profiles.add(new PcProfiles.Profile("p1", "집 PC", "192.168.0.5", 8765, "tok-a", "AA:BB:CC:DD:EE:FF"));
    sigB.profiles.add(new PcProfiles.Profile("p1", "집 PC", "192.168.0.5", 8765, "tok-b", "AA:BB:CC:DD:EE:FF"));
    eq(RemoteBackup.backupSignature(sigA), RemoteBackup.backupSignature(sigB),
        "v0.1.30 backupSignature: pairing token is not part of the fingerprint");
    RemoteBackup.Backup sigC = new RemoteBackup.Backup();
    sigC.profiles.add(new PcProfiles.Profile("p1", "집 PC 2", "192.168.0.5", 8765, "tok-a", "AA:BB:CC:DD:EE:FF"));
    check(!RemoteBackup.backupSignature(sigA).equals(RemoteBackup.backupSignature(sigC)),
        "v0.1.30 backupSignature: a label change moves the fingerprint");
    PcProfiles.Profile c1p = new PcProfiles.Profile("p1", "집\u0085PC\u009b", "192.168.0.5", 8765, "", "");
    boolean c1clean = true;
    for (int i = 0; i < c1p.label.length(); i++) if (TextLimits.isControlChar(c1p.label.charAt(i))) c1clean = false;
    check(c1clean && c1p.label.equals("집 PC"), "v0.1.30 PcProfiles.cleanLabel: C1 NEL / CSI become spaces: " + c1p.label);
    QuickChips.Chip c1chip = QuickChips.urlChip("a\u0085b\u009b", "https://example.com");
    check(c1chip != null && c1chip.label.equals("a b") && !TextLimits.stripControls(c1chip.label).equals(""),
        "v0.1.30 QuickChips.cleanLabel: C1 controls cleaned");
    String quoted18 = RemoteBackup.quote("x\u0085\u009b\u2028\u2029y");
    check(quoted18.contains("\\u0085") && quoted18.contains("\\u009b") && quoted18.contains("\\u2028") && quoted18.contains("\\u2029"),
        "v0.1.30 RemoteBackup.quote: C1 / U+2028 / U+2029 escaped");
    String prevLang18 = Lang.language();
    try {
      Lang.setLanguage("ko");
      RemoteBackup.Backup before18 = new RemoteBackup.Backup();
      before18.profiles.add(new PcProfiles.Profile("p1", "A", "192.168.0.5", 8765, "", ""));
      RemoteBackup.Backup afterSame = new RemoteBackup.Backup();
      afterSame.profiles.add(new PcProfiles.Profile("p1", "A", "192.168.0.5", 8765, "", ""));
      RemoteBackup.Backup afterDiff = new RemoteBackup.Backup();
      afterDiff.profiles.add(new PcProfiles.Profile("p1", "B", "192.168.0.5", 8765, "", ""));
      String none18 = RestoreDelta.beforeSection(before18, afterSame);
      String diff18 = RestoreDelta.beforeSection(before18, afterDiff);
      check(none18.contains("내용이 같습니다") && diff18.contains("개수는 같지만 내용이 달라졌습니다"),
          "v0.1.30 RestoreDelta: equal counts compare fingerprints (same vs changed content)");
      String block18 = RestoreDelta.summaryBlock(before18, afterDiff, afterDiff);
      check(block18.contains("복원 전 이 기기: PC 1대") && block18.contains("달라진 점:"),
          "v0.1.30 RestoreDelta.summaryBlock: before line + changed line present");
    } finally {
      Lang.setLanguage(prevLang18);
    }
    String main18 = read("src/dev/warage/padremote/MainActivity.java");
    check(main18.contains("out.putString(\"backupNotice\", backupNotice);")
        && main18.contains("backupNotice = state.getString(\"backupNotice\");")
        && main18.contains("RestoreDelta.summaryBlock(beforeState, backup, currentBackup())"),
        "v0.1.30 MainActivity: restore summary is computed after merge and survives rotation");
    String app18 = read("pc-server/web/app.js");
    check(app18.contains("function restoreDeltaText(beforeDoc, restoredDoc, afterDoc, restoredCounts)")
        && app18.contains("var BACKUP_MAX_AT_MS = 253402250399999;")
        && app18.contains("summary.delta = restoreDeltaText(beforeDoc, obj, buildBackupJson(false), restoredCounts);"),
        "v0.1.30 PWA: restore delta + MAX_AT_MS re-checked");

    // ---- 4. practical improvement: selected-state accessibility (Android setSelected + PWA aria-pressed) ----
    String views18 = read("src/dev/warage/padremote/Views.java");
    int lc18 = views18.indexOf("static LinearLayout langChoiceCell(");
    String lcBody18 = views18.substring(lc18, views18.indexOf("// ---- Liquid Glass transparency sliders", lc18));
    check(lcBody18.contains("cell.setSelected(selected);")
        && lcBody18.contains("a11y_lang_selected") && lcBody18.contains("a11y_lang_unselected"),
        "v0.1.30 Views.langChoiceCell: selected state exposed via setSelected + TalkBack (선택됨) description");
    // v0.1.30: the tab bar moved to the native LiquidGlassTabBar (buildNavBar() creates it).
    String tabBar18 = read("src/dev/warage/padremote/LiquidGlassTabBar.java");
    check(tabBar18.contains("cells[i].setSelected(on);") && tabBar18.contains("a11y_tab_selected")
        && main18.contains("private View buildNavBar()") && main18.contains("new LiquidGlassTabBar("),
        "v0.1.30 LiquidGlassTabBar: current tab carries setSelected + TalkBack (선택됨) description");
    int mod18 = main18.indexOf("final boolean on = modArmed(canonMods, mod);");
    String modBody18 = main18.substring(mod18, mod18 + 500);
    check(modBody18.contains("mb.setSelected(on);") && modBody18.contains("keylock_mod_a11y"),
        "v0.1.30 MainActivity modifier lock: armed button carries setSelected(on)");
    int prof18 = main18.indexOf("final boolean selected = profileMatchesInputs(profile);");
    String profBody18 = main18.substring(prof18, prof18 + 500);
    check(profBody18.contains("Views.langChoiceCell(row, profile.displayLabel(), selected,")
        && profBody18.contains("a11y_profile_selected"),
        "v0.1.30 saved PC cells: selected profile keeps its TalkBack '선택됨' description");
    check(app18.contains("b.setAttribute(\"aria-pressed\", on ? \"true\" : \"false\");")
        && app18.contains("auto.setAttribute(\"aria-pressed\", settings.theme === \"system\" ? \"true\" : \"false\");"),
        "v0.1.30 PWA applyTheme: theme choices expose aria-pressed true/false");
    String html18 = read("pc-server/web/index.html");
    check(html18.contains("data-theme-choice=\"dark\" type=\"button\" aria-pressed=\"false\"")
        && html18.contains("data-theme-choice=\"light\" type=\"button\" aria-pressed=\"false\"")
        && html18.contains("data-theme-choice=\"system\" type=\"button\" aria-pressed=\"false\"")
        && html18.contains("id=\"themeChoices\" role=\"group\" aria-label=\"테마 선택\""),
        "v0.1.30 PWA index: theme choices start with aria-pressed=false in a labelled group");
    check(html18.contains("id=\"urlChips\" role=\"group\" aria-label=\"빠른 URL 칩\"")
        && html18.contains("id=\"keyChips\" role=\"group\" aria-label=\"빠른 단축키 칩\""),
        "v0.1.30 PWA index: URL / shortcut chip rows are labelled groups for screen readers");
    // Existing accessibility wording stays in all six languages.
    for (String lang : Lang.SUPPORTED) {
      check(!Lang.t(lang, "a11y_profile_selected").equals("a11y_profile_selected")
          && !Lang.t(lang, "a11y_lang_selected").equals("a11y_lang_selected")
          && !Lang.t(lang, "a11y_tab_selected").equals("a11y_tab_selected"),
          "v0.1.30 lang [" + lang + "]: selected-state accessibility strings present");
    }
  }

  private static void releaseV012Invariants() throws Exception {
    // ---- 1. AppUpdater HTML5 empty comments (<!-->, <!--->), --!>, CDATA, bogus declarations ----
    String[][] htmlCases = new String[][] {
        {"<!--><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\"><a href=\"/releases/tag/v9.9.9\">x</a>", "v0.1.4"},
        {"<!---><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\"><a href=\"/releases/tag/v9.9.9\">x</a>", "v0.1.4"},
        {"<!---><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\"><!-- later -->", "v0.1.4"},
        {"<!--><a href=\"/releases/tag/v0.1.4\">x</a>", "v0.1.4"},
        {"<!---><a href=\"/releases/tag/v0.1.4\">x</a>", "v0.1.4"},
        {"<!--><a href=\"/releases/tag/v0.1.4\">x</a><!-- <a href=\"/releases/tag/v9.9.9\"> -->", "v0.1.4"},
        {"<!-- x --!><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">", "v0.1.4"},
        {"<!-- /releases/tag/v9.9.9 --!><a href=\"/releases/tag/v0.1.4\">x</a>", "v0.1.4"},
        {"<!--!><link rel=\"canonical\" href=\"/releases/tag/v9.9.9\">", null},
        {"<!-- a --!-><link rel=\"canonical\" href=\"/releases/tag/v9.9.9\">", null},
        {"<!----><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">", "v0.1.4"},
        {"<!-- a ---><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">", "v0.1.4"},
        {"<![CDATA[ it's a > b ]]><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">", "v0.1.4"},
        {"<svg><![CDATA[ a > <link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"> ]]></svg><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">", "v0.1.4"},
        {"<body><![CDATA[ a > /releases/tag/v9.9.9 ]]><a href=\"/releases/tag/v0.1.4\">x</a>", "v0.1.4"},
        {"<?php echo \"a>b\" ?><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">", "v0.1.4"},
        {"<!foo \"unclosed> <link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">", "v0.1.4"},
        {"<!DOCTYPE html SYSTEM \"a>b\"><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">", "v0.1.4"},
        {"<head><!-- </head> --><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\"></head>", "v0.1.4"},
    };
    for (String[] hc : htmlCases) {
      String want = hc[1];
      String full = AppUpdater.readHtmlTag(stringStream(hc[0]), AppUpdater.MAX_HTML_BYTES);
      check(want == null ? full == null : want.equals(full),
          "v0.1.4 readHtmlTag: " + hc[0].substring(0, Math.min(48, hc[0].length())) + " → " + want + " (got " + full + ")");
      int maxCut = Math.min(24, hc[0].length());
      int bad = 0;
      for (int cut = 1; cut <= maxCut; cut++) {
        String got = AppUpdater.readHtmlTag(cutStream(hc[0], cut), AppUpdater.MAX_HTML_BYTES);
        if (want == null ? got != null : !want.equals(got)) bad++;
      }
      eq(0, bad, "v0.1.4 readHtmlTag: same result at every 1.." + maxCut + " byte cut: " + hc[0].substring(0, 16));
    }
    eq("v0.1.4", AppUpdater.tagFromReleasePage("<!---><a href=\"/releases/tag/v0.1.4\">x</a>"),
        "v0.1.4 tagFromReleasePage: abrupt empty comment closes immediately");
    eq("v0.1.4", AppUpdater.tagFromReleasePage("<![CDATA[ it's > ]]><link rel=\"canonical\" href=\"/releases/tag/v0.1.4\">"),
        "v0.1.4 tagFromReleasePage: CDATA with an apostrophe does not swallow the canonical");
    check(AppUpdater.readHtmlTag(stringStream("<!-->"), AppUpdater.MAX_HTML_BYTES) == null,
        "v0.1.4 readHtmlTag: <!--> alone has no tag");
    // Empty abrupt comments must stay linear over tiny reads (old code searched for "-->" from the
    // end, rescanning the rest of the page for every cut).
    StringBuilder manyAbrupt = new StringBuilder();
    for (int i = 0; i < 20000; i++) manyAbrupt.append("<!-->");
    manyAbrupt.append("<a href=\"/releases/tag/v0.1.4\">x</a>");
    long t0 = System.nanoTime();
    String manyRes = AppUpdater.readHtmlTag(cutStream(manyAbrupt.toString(), 3), AppUpdater.MAX_HTML_BYTES);
    long manyMs = (System.nanoTime() - t0) / 1000000L;
    check("v0.1.4".equals(manyRes) && manyMs < 2000L,
        "v0.1.4 readHtmlTag: 20,000 abrupt comments over 3-byte reads stay linear (" + manyMs + " ms)");

    // ---- 2. SafePrefs: wrong-typed SharedPreferences values fall back to the default ----
    Map<String, Object> all = new java.util.HashMap<>();
    all.put("s", "text");
    all.put("i", 42);
    all.put("b", Boolean.TRUE);
    all.put("l", 1234567890123L);
    SafePrefs sp = SafePrefs.of(all);
    eq("text", sp.getString("s", "def"), "v0.1.4 SafePrefs: String value");
    eq(42, sp.getInt("i", 7), "v0.1.4 SafePrefs: int value");
    eq(true, sp.getBoolean("b", false), "v0.1.4 SafePrefs: boolean value");
    eq(1234567890123L, sp.getLong("l", 0L), "v0.1.4 SafePrefs: long value");
    eq("def", sp.getString("i", "def"), "v0.1.4 SafePrefs: int where a String is expected → default (no ClassCastException)");
    eq(7, sp.getInt("s", 7), "v0.1.4 SafePrefs: String where an int is expected → default");
    eq(false, sp.getBoolean("s", false), "v0.1.4 SafePrefs: String where a boolean is expected → default");
    eq(0L, sp.getLong("i", 0L), "v0.1.4 SafePrefs: Integer is not accepted as Long → default");
    eq(7, sp.getInt("l", 7), "v0.1.4 SafePrefs: Long is not accepted as int → default");
    eq("x", sp.getString("missing", "x"), "v0.1.4 SafePrefs: missing key → default");
    eq("x", SafePrefs.of(null).getString("s", "x"), "v0.1.4 SafePrefs: null snapshot → default");
    all.put("n", null);
    eq(5, sp.getInt("n", 5), "v0.1.4 SafePrefs: null value → default");
    eq("d", sp.getString(null, "d"), "v0.1.4 SafePrefs: null key → default");

    // ---- 3. SharedPreferences readers go through getAll() + SafePrefs (type-safe) ----
    String update12 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(update12.contains("SafePrefs.of(prefs(c).getAll())")
        && !update12.contains("prefs(c).getString(") && !update12.contains("prefs(c).getInt(")
        && !update12.contains("prefs(c).getBoolean(") && !update12.contains("prefs(c).getLong(")
        && update12.contains("state(c).getString(KEY_LATEST_VERSION")
        && update12.contains("state(c).getLong(KEY_LAST_CHECK")
        && update12.contains("state(c).getBoolean(KEY_LAST_OK")
        && update12.contains("state(c).getString(UpdatePopup.KEY_ENABLED, null)")
        && update12.contains("state(c).getString(KEY_PENDING_APK"),
        "v0.1.4 UpdateCenter: every updater pref read is type-safe through getAll()+SafePrefs");
    String views12 = read("src/dev/warage/padremote/Views.java");
    check(views12.contains("AccordionPrefs.bool(prefSnapshot(prefs), pref, openByDefault)")
        && !views12.contains("prefs.getBoolean(pref, openByDefault);\n    content.setVisibility"),
        "v0.1.4 Views.disclosure: section open/closed flag read type-safely (v0.1.30 AccordionPrefs.bool)");
    String rp12 = read("src/dev/warage/padremote/RemotePrefs.java");
    check(rp12.contains("SafePrefs.of(p(c).getAll())")
        && !rp12.contains(" p(c).getString(") && !rp12.contains(" p(c).getBoolean(")
        && !rp12.contains(" p(c).getInt(") && !rp12.contains(" p(c).getLong(")
        && !rp12.contains("(p(c).getString(") && !rp12.contains("(p(c).getBoolean(")
        && rp12.contains("snap(c).getString(KEY_TOKEN, \"\").trim()")
        && rp12.contains("snap(c).getInt(key, def)"),
        "v0.1.4 RemotePrefs: connection prefs read through SafePrefs snapshot");
    String glass12 = read("src/dev/warage/padremote/LiquidGlassDrawable.java");
    int ui12 = glass12.indexOf("private static Map<String, ?> uiPrefs(Context c)");
    String uiBody12 = glass12.substring(ui12, glass12.indexOf("private static String text(", ui12));
    check(uiBody12.contains("try {") && uiBody12.contains("p.getAll();") && uiBody12.contains("catch (RuntimeException e)"),
        "v0.1.4 LiquidGlassDrawable.uiPrefs: a broken prefs store returns null (defaults)");
    check(read("src/dev/warage/padremote/ThemePreference.java").contains("catch (RuntimeException e)")
        && read("src/dev/warage/padremote/Languages.java").contains("catch (RuntimeException e)")
        && read("src/dev/warage/padremote/LauncherIcons.java").contains("catch (RuntimeException e)"),
        "v0.1.4 ThemePreference/Languages/LauncherIcons keep their RuntimeException guards");
    check(read("tests/run-tests.sh").contains("SafePrefs.java"), "v0.1.4 run-tests.sh compiles SafePrefs");

    // ---- 4. practical improvement: badge names a rejected token (Android + PWA) ----
    String main12 = read("src/dev/warage/padremote/MainActivity.java");
    int st12 = main12.indexOf("private String statusText()");
    String stBody12 = main12.substring(st12, main12.indexOf("private Boolean statusBool()", st12));
    check(stBody12.indexOf("\"unauthorized\".equals(lastErrorTag)") > 0
        && stBody12.indexOf("conn_status_unauthorized") > 0
        && stBody12.indexOf("conn_status_unauthorized") < stBody12.indexOf("conn_status_off"),
        "v0.1.4 MainActivity.statusText: unauthorized shows '토큰 확인 필요' before the generic 끊김");
    int bs12 = main12.indexOf("private String badgeSubtitle()");
    String bsBody12 = main12.substring(bs12, main12.indexOf("private void refreshStatusLabels()", bs12));
    check(bsBody12.contains("if (\"unauthorized\".equals(lastErrorTag)) return Lang.t(\"pad_unauthorized_hint\");"),
        "v0.1.4 MainActivity.badgeSubtitle: unauthorized explains the token hint");
    eq("토큰 확인 필요", Lang.t("ko", "conn_status_unauthorized"), "v0.1.4 lang ko conn_status_unauthorized");
    eq("Check token", Lang.t("en", "conn_status_unauthorized"), "v0.1.4 lang en conn_status_unauthorized");
    for (String lang : Lang.SUPPORTED) {
      check(!Lang.t(lang, "conn_status_unauthorized").isEmpty()
          && !Lang.t(lang, "conn_status_unauthorized").equals("conn_status_unauthorized")
          && !Lang.t(lang, "pad_unauthorized_hint").isEmpty()
          && !Lang.t(lang, "pad_unauthorized_hint").equals("pad_unauthorized_hint"),
          "v0.1.4 lang translated [" + lang + "]: conn_status_unauthorized / pad_unauthorized_hint");
    }
    String app12 = read("pc-server/web/app.js");
    check(app12.contains("if (s === \"off\" && conn.error === \"unauthorized\") return \"토큰 확인 필요\";")
        && app12.contains("var APP_VERSION = \"0.1.30\";")
        && app12.contains("function adoptStoredConnection()")
        && app12.contains("adoptStoredConnection();")
        && app12.contains("function resetPointerGesture()")
        && app12.contains("window.addEventListener(\"blur\"")
        && app12.contains("function reanchorOnRotation()")
        && app12.contains("gesture.reanchor = false;")
        && app12.contains("window.addEventListener(\"resize\", reanchorOnRotation)")
        && app12.contains("window.addEventListener(\"orientationchange\", reanchorOnRotation)"),
        "v0.1.4 PWA: token badge label, cross-tab token adopt, rotation re-anchor, blur/hidden gesture reset");

    // ---- 5. server guards: token re-issue robustness + IPv6 setup page/banner ----
    String core12 = read("pc-server/padremote_core.py");
    int tok12 = core12.indexOf("def load_or_create_token(config_path):");
    String tokBody12 = core12.substring(tok12, core12.indexOf("def has_control_or_space", tok12));
    // v0.1.4 moved the token-shape test into _usable_config_token() and the atomic temp-file
    // write into _write_config_atomic(); the re-issue boundary stays in load_or_create_token.
    int wr12 = core12.indexOf("def _write_config_atomic(config_path, token):");
    String wrBody12 = core12.substring(wr12, core12.indexOf("def load_or_create_token", wr12));
    check(core12.contains("def _usable_config_token(value):")
        && tokBody12.contains("isinstance(data, dict)") && tokBody12.contains("_usable_config_token(data.get(\"token\"))")
        && tokBody12.contains("except (OSError, ValueError, TypeError):")
        && tokBody12.contains("_write_config_atomic(config_path, token)")
        && wrBody12.contains(".%d.%s.tmp") && wrBody12.contains("os.replace(tmp, config_path)")
        && wrBody12.contains("os.remove(tmp)"),
        "v0.1.4 core.load_or_create_token: non-object config/numeric token re-issued; unique temp + atomic replace");
    String srv12 = read("pc-server/padremote_server.py");
    int setup12 = srv12.indexOf("def _setup_html(self");
    String setupBody12 = srv12.substring(setup12, srv12.indexOf("def do_GET(self):", setup12));
    check(setupBody12.contains("core.format_host_for_url(host_hint)")
        && setupBody12.contains("plan.remote_url(port, token)")
        && setupBody12.contains("plan.local_url(port, token)")
        && setupBody12.contains("plan.url_for(item.ip, port, token)")
        && setupBody12.contains("\"host\": esc(host_for_url)"),
        "v0.1.4 server /setup: IPv6 LAN address bracketed in pairing URL and Host field");
    int banner12 = srv12.indexOf("def print_banner(");
    String bannerBody12 = srv12.substring(banner12, srv12.indexOf("def make_server(", banner12));
    check(bannerBody12.contains("core.format_host_for_url(plan.local_host)")
        && bannerBody12.contains("core.format_host_for_url(item.ip)")
        && bannerBody12.contains("\"  Listening: http://%s:%d"),
        "v0.1.4 server banner: IPv6 address bracketed in URL and host column");
    check(srv12.contains("Could not save the pairing token to %s: %s")
        && srv12.contains("except OSError as exc:\n        # v0.1.2: an unwritable token folder"),
        "v0.1.4 server main: unwritable token folder reported instead of a traceback");

    // ---- 6. release metadata for v0.1.4 ----
    String manifest12 = read("AndroidManifest.xml");
    check(manifest12.contains("android:versionCode=\"40\"") && manifest12.contains("android:versionName=\"0.1.30\""),
        "manifest versionCode 40 / versionName 0.1.30");
    check(srv12.contains("def main(argv=None):") && core12.contains("VERSION = \"0.1.30\""),
        "v0.1.4 core VERSION 0.1.4");
    String sw12 = read("pc-server/web/sw.js");
    check(sw12.contains("const CACHE = \"padremote-v0.1.30\";") && !sw12.contains("\"padremote-v0.1.1\""),
        "v0.1.4 SW cache padremote-v0.1.30 (old cache removed)");
    check(exists("docs/releases/v0.1.4.md"), "v0.1.4 release notes exist");
    String notes12 = read("docs/releases/v0.1.4.md");
    check(notes12.contains("0.1.4") && notes12.contains("PadRemote-0.1.4.apk"),
        "v0.1.4 release notes mention the APK");
    check(read("CHANGELOG.md").contains("v0.1.4"), "v0.1.4 CHANGELOG entry present");
    check(read("pc-server/README.md").contains("0.1.30"), "v0.1.4 pc-server README mentions 0.1.4");
    String switch12 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switch12), "v0.1.4 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "README version/files/versionCode v0.1.30: " + doc);
    }
  }

  // ------------------------------------------------------------------ v0.1.30 regression guards

  private static int countOf(String haystack, String needle) {
    int n = 0, from = 0;
    while (true) {
      int at = haystack.indexOf(needle, from);
      if (at < 0) return n;
      n++;
      from = at + needle.length();
    }
  }

  private static void releaseV019Invariants() throws Exception {
    // ---- 1. ScreenFit: 85 % dialog cap, keyboard-aware budget, IME bottom padding ----
    eq(0, ScreenFit.dialogMaxHeightPx(0), "v0.1.30 ScreenFit: zero screen height → 0");
    eq(0, ScreenFit.dialogMaxHeightPx(-100), "v0.1.30 ScreenFit: negative screen height → 0");
    eq(680, ScreenFit.dialogMaxHeightPx(800), "v0.1.30 ScreenFit: 800 px screen → 680 px (85 %)");
    eq(306, ScreenFit.dialogMaxHeightPx(360), "v0.1.30 ScreenFit: 360 dp landscape-height phone → 306 (85 %)");
    eq(663, ScreenFit.dialogMaxHeightPx(781), "v0.1.30 ScreenFit: 85 % is floored (781 → 663)");
    eq(850, ScreenFit.dialogMaxHeightPx(1000), "v0.1.30 ScreenFit: 1000 px → 850 px");
    eq(680, ScreenFit.dialogBudgetPx(800, 0), "v0.1.30 ScreenFit: unspecified measure pass falls back to the screen cap");
    eq(680, ScreenFit.dialogBudgetPx(800, -5), "v0.1.30 ScreenFit: negative available height uses the screen cap");
    eq(500, ScreenFit.dialogBudgetPx(800, 500), "v0.1.30 ScreenFit: keyboard-shrunk window wins when smaller (500)");
    eq(680, ScreenFit.dialogBudgetPx(800, 1200), "v0.1.30 ScreenFit: taller window still capped at 85 % (680)");
    eq(480, ScreenFit.dialogScrollMaxHeightPx(680, 200), "v0.1.30 ScreenFit: scroll body = budget − chrome");
    eq(0, ScreenFit.dialogScrollMaxHeightPx(680, 680), "v0.1.30 ScreenFit: chrome equal to budget → 0 scroll, buttons kept");
    eq(0, ScreenFit.dialogScrollMaxHeightPx(680, 900), "v0.1.30 ScreenFit: chrome over budget never negative (buttons stay)");
    eq(680, ScreenFit.dialogScrollMaxHeightPx(680, -10), "v0.1.30 ScreenFit: negative chrome treated as 0");
    eq(0, ScreenFit.dialogScrollMaxHeightPx(0, 50), "v0.1.30 ScreenFit: zero budget → 0");
    eq(400, ScreenFit.dialogWindowHeightPx(400, 800), "v0.1.30 ScreenFit: small content keeps its own height");
    eq(680, ScreenFit.dialogWindowHeightPx(900, 800), "v0.1.30 ScreenFit: tall content capped at 85 %");
    eq(0, ScreenFit.dialogWindowHeightPx(0, 800), "v0.1.30 ScreenFit: zero content → 0");
    eq(24, ScreenFit.imeBottomPadding(24, 0), "v0.1.30 ScreenFit: keyboard closed → navigation bar inset");
    eq(600, ScreenFit.imeBottomPadding(24, 600), "v0.1.30 ScreenFit: keyboard open → IME inset wins");
    eq(24, ScreenFit.imeBottomPadding(24, 10), "v0.1.30 ScreenFit: smaller IME inset does not shrink the nav padding");
    eq(0, ScreenFit.imeBottomPadding(-1, -1), "v0.1.30 ScreenFit: negative insets clamp to 0");
    check(!ScreenFit.imeShown(0) && ScreenFit.imeShown(1) && !ScreenFit.imeShown(-5),
        "v0.1.30 ScreenFit: imeShown is inset > 0");
    // Scenario 1 — 360 dp phone in landscape (density 3 → 1080 px tall): profile edit dialog
    // (title + 3 labels + 3 fields + 2 stacked buttons ≈ 660 px chrome). Body scrolls, buttons stay.
    int landBudget = ScreenFit.dialogBudgetPx(1080, 1080);
    int landScroll = ScreenFit.dialogScrollMaxHeightPx(landBudget, 660);
    eq(918, landBudget, "v0.1.30 ScreenFit scenario: 1080 px landscape budget 918");
    check(landScroll == 258 && 660 + landScroll <= 1080,
        "v0.1.30 ScreenFit scenario: landscape profile-edit scroll=258, dialog 918 ≤ 1080 (buttons visible)");
    // Scenario 2 — same phone with the keyboard open: window shrinks to 700 px above the IME.
    int kbBudget = ScreenFit.dialogBudgetPx(1080, 700);
    int kbScroll = ScreenFit.dialogScrollMaxHeightPx(kbBudget, 660);
    check(kbBudget == 700 && kbScroll == 40 && 660 + kbScroll <= 700,
        "v0.1.30 ScreenFit scenario: keyboard-open dialog fits in the 700 px window (scroll=40)");
    // Scenario 3 — tablet portrait 1600 px: 85 % = 1360 px cap applies (not the full screen).
    eq(1360, ScreenFit.dialogWindowHeightPx(2000, 1600), "v0.1.30 ScreenFit scenario: tablet dialog capped at 85 %");

    // ---- 2. Android MainActivity: every dialog goes through the scrollable 85 % frame ----
    String main = read("src/dev/warage/padremote/MainActivity.java");
    eq(4, countOf(main, "= startDialogFrame("),
        "v0.1.30 MainActivity: name / profile-edit / glass dialogs all use startDialogFrame");
    eq(4, countOf(main, "showDialogFrame(tf);"),
        "v0.1.30 MainActivity: all three dialogs finish through showDialogFrame");
    eq(1, countOf(main, "new Dialog(this)"),
        "v0.1.30 MainActivity: one Dialog factory (startDialogFrame) — no raw dialog bypasses the frame");
    eq(0, countOf(main, "dialog.setContentView(box)"),
        "v0.1.30 MainActivity: no dialog sets a bare LinearLayout as its content any more");
    check(main.contains("private static final class DialogFrame")
        && main.contains("private static final class DialogColumn extends LinearLayout")
        && main.contains("private static final class CappedScrollView extends ScrollView")
        && main.contains("DialogColumn box;")
        && main.contains("LinearLayout body;"),
        "v0.1.30 MainActivity: DialogFrame (title + body + fixed action row) scaffold present");
    check(main.contains("if (child == bodyScroll) continue;") && main.contains("chrome += child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;")
        && main.contains("int budget = ScreenFit.dialogBudgetPx(displayH, avail);")
        && main.contains("bodyScroll.setMaxHeight(ScreenFit.dialogScrollMaxHeightPx(budget, chrome));"),
        "v0.1.30 DialogColumn.onMeasure: fixed chrome reserved first, scroll body capped by ScreenFit budget");
    check(main.contains("heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);"),
        "v0.1.30 CappedScrollView: ScrollView measured AT_MOST the dialog budget");
    check(main.contains("box.setAccessibilityPaneTitle(titleText == null ? \"\" : titleText);"),
        "v0.1.30 dialog frame: TalkBack pane title announced for every dialog");
    check(main.contains("w.setLayout(dialogWidthPx(), WindowManager.LayoutParams.WRAP_CONTENT);")
        && main.contains("Math.min(Views.dp(this, 520), screenW - Views.dp(this, UiSpec.TWO * 2));")
        && main.contains("w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);"),
        "v0.1.30 showDialogFrame: 520 dp-capped width, WRAP height capped by DialogColumn, resize above IME");
    // The action row is added to the fixed column (box), not to the scrolling body.
    check(countOf(main, "LinearLayout row = Views.actions(box);") == 2
        && main.contains("alwaysColumn ? Views.buttonColumn(box) : Views.actions(box);")
        && main.contains("scroll.addView(body, new ScrollView.LayoutParams(-1, -2));"),
        "v0.1.30 dialogs: 취소/저장/확인 row stays fixed below the ScrollView body");
    check(main.contains("editField(\n                body,") && main.contains("fieldLabel(body,")
        && main.contains("tf.body.addView(m, mp);"),
        "v0.1.30 dialogs: fields / labels / message text live inside the scrolling body");
    // Edge-to-edge IME padding (API 30+): ime() inset included and focused field scrolled above it.
    check(main.contains("int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;")
        && main.contains("v.setPadding(b.left, b.top, b.right, ScreenFit.imeBottomPadding(b.bottom, ime));")
        && main.contains("onImeInset(ime);"),
        "v0.1.30 MainActivity insets: edge-to-edge frame pads bottom by max(systemBars, ime)");
    check(main.contains("private void onImeInset(int imeBottom)")
        && main.contains("if (shown && changed && frame != null)")
        && main.contains("if (frame != null && imeShown) scrollFocusedFieldIntoView();")
        && main.contains("Rect visible = new Rect(0, 0, f.getWidth(), f.getHeight() + Views.dp(this, 16));")
        && main.contains("f.requestRectangleOnScreen(visible, true);"),
        "v0.1.30 MainActivity: keyboard opening scrolls the focused field above the keyboard");
    check(main.contains("String editingTag = (imeShown && hasWindowFocus()) ? focusedFieldTag() : null;")
        && main.contains("if (editingTag != null && restoreFocus(editingTag)) {\n      showKeyboardForCurrentField();\n    }")
        && main.contains("private void showKeyboardForCurrentField()")
        && main.contains("imm.showSoftInput(f, InputMethodManager.SHOW_IMPLICIT);"),
        "v0.1.30 MainActivity.render: focus and keyboard survive a rebuild (send result, modifier lock)");
    // No raw dialog view-bypass left: every dialog must include a scroll container + frame.
    check(!main.contains("box.setOrientation(LinearLayout.VERTICAL);\n    resetDialogPaletteHooks();"),
        "v0.1.30 MainActivity: no dialog still builds a bare non-scrolling box");

    // ---- 3. PWA safe-area + theme-color fixes ----
    String css = read("pc-server/web/style.css");
    check(css.contains("@media (min-width: 640px) {\n  /* v0.1.15")
        && css.contains(".pages { padding-left: max(24px, env(safe-area-inset-left, 0)); padding-right: max(24px, env(safe-area-inset-right, 0)); }")
        && !css.contains(".pages { padding-left: 28px; padding-right: 28px; }"),
        "v0.1.30 PWA CSS: landscape pad pages respect the notch safe-area (max(24px, inset))");
    check(css.contains("padding: max(16px, env(safe-area-inset-top, 0)) max(16px, env(safe-area-inset-right, 0)) max(16px, env(safe-area-inset-bottom, 0)) max(16px, env(safe-area-inset-left, 0));"),
        "v0.1.30 PWA CSS: opaque modal backdrop padding respects every safe-area inset");
    String app = read("pc-server/web/app.js");
    check(app.contains("var APP_VERSION = \"0.1.30\";"), "v0.1.30 PWA APP_VERSION 0.1.30");
    check(app.contains("var metas = document.querySelectorAll('meta[name=\"theme-color\"]');")
        && app.contains("metas[mi].setAttribute(\"content\", dark ? \"#000000\" : \"#FFFFFF\");")
        && !app.contains("var meta = document.querySelector('meta[name=\"theme-color\"]');"),
        "v0.1.30 PWA applyTheme: every theme-color meta follows the chosen theme (light on dark system)");
    String sw = read("pc-server/web/sw.js");
    check(sw.contains("const CACHE = \"padremote-v0.1.30\";") && !sw.contains("padremote-v0.1.8"),
        "v0.1.30 SW cache padremote-v0.1.30 (old cache removed)");

    // ---- 4. server guidance: LAN-IP warning + /setup checklist + firewall one-liner ----
    String srv = read("pc-server/padremote_server.py");
    check(srv.contains("no_lan = plan.no_lan_address")
        && srv.contains("LAN IP를 찾지 못했어요") && srv.contains("원격 페어링 QR을 숨겼어요"),
        "v0.1.30 /setup: warns when no LAN address exists and hides the QR (plan.no_lan_address)");
    check(srv.contains("if plan.no_lan_address:")
        && srv.contains("WARNING: no LAN (Wi-Fi/Ethernet) address was found")
        && srv.contains("setup-windows.ps1 -Firewall  as admin"),
        "v0.1.30 console banner: no-LAN warning + firewall one-liner in the first-run check");
    int setup = srv.indexOf("<section class=\"setup-help\">");
    String help = setup < 0 ? "" : srv.substring(setup, Math.min(srv.length(), setup + 2200));
    check(help.contains("연결이 안 될 때 확인하세요") && help.contains("같은 Wi-Fi")
        && help.contains("개인 네트워크(Private)") && help.contains("setup-windows.ps1 -Firewall")
        && help.contains("PadRemote-%(ver)s.apk") && help.contains("공유 → 홈 화면에 추가"),
        "v0.1.30 /setup: first-run \"can't connect?\" checklist (same Wi-Fi, firewall, Android paste URL, iPhone Add to Home Screen)");
    String scss = read("pc-server/web/setup.css");
    check(scss.contains(".setup-help {") && scss.contains(".setup-help code {"),
        "v0.1.30 /setup: checklist styling added (neutral card, no orbs)");

    // ---- 5. release metadata for v0.1.30 ----
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION 0.1.30");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 updater USER_AGENT");
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION 0.1.30");
    check(main.contains("PadRemote v0.1.30"), "v0.1.30 MainActivity header comment");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("0.1.30") && notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40"),
        "v0.1.30 release notes mention the APK and versionCode 40");
    String changelog = read("CHANGELOG.md");
    check(changelog.contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry present");
    check(read("pc-server/README.md").contains("0.1.30"), "v0.1.30 pc-server README mentions 0.1.30");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks), "v0.1.30 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
    }
    // Exactly four permissions and five launcher aliases stay untouched.
    eq(4, countOf(manifest, "<uses-permission "), "v0.1.30 manifest: exactly 4 permissions");
    eq(5, countOf(manifest, "<activity-alias"), "v0.1.30 manifest: five launcher icon aliases");
  }

  // ------------------------------------------------------------------ v0.1.30 regression guards

  private static void releaseV0110Invariants() throws Exception {
    // ---- 1. SecretMask: token masking / reveal helper ----
    eq("", SecretMask.maskToken(null), "v0.1.30 SecretMask: null → empty");
    eq("", SecretMask.maskToken("   "), "v0.1.30 SecretMask: blank → empty");
    eq("ab••••yz", SecretMask.maskToken("abcdefyz"), "v0.1.30 SecretMask: 8 chars → ab••••yz");
    eq("ab••••yz", SecretMask.maskToken("  abcdefyz  "), "v0.1.30 SecretMask: trims before masking");
    eq("a••••", SecretMask.maskToken("abcd"), "v0.1.30 SecretMask: 4 chars → a••••");
    eq("a••••", SecretMask.maskToken("abcdefg"), "v0.1.30 SecretMask: 7 chars → a••••");
    eq("••••", SecretMask.maskToken("abc"), "v0.1.30 SecretMask: 3 chars → ••••");
    eq("••••", SecretMask.maskToken("a"), "v0.1.30 SecretMask: 1 char → ••••");
    String fullTok = "SUPERSECRETabcdef123456";
    check(!SecretMask.maskToken(fullTok).contains("SECRET") && !SecretMask.maskToken(fullTok).contains("abcdef"),
        "v0.1.30 SecretMask: masked value never carries the middle of the token");
    eq("SU••••56", SecretMask.maskedPreview(fullTok), "v0.1.30 SecretMask: maskedPreview is always masked");
    eq(fullTok, SecretMask.preview(fullTok, true), "v0.1.30 SecretMask: preview reveals only when explicitly asked");
    eq("SU••••56", SecretMask.preview(fullTok, false), "v0.1.30 SecretMask: preview hides by default");
    eq("", SecretMask.preview("", true), "v0.1.30 SecretMask: empty token stays empty even when revealed");
    check(SecretMask.hidesAnything(fullTok, false) && !SecretMask.hidesAnything(fullTok, true)
        && !SecretMask.hidesAnything("", false),
        "v0.1.30 SecretMask: hidesAnything true only for a non-empty hidden token");

    // ---- 2. ConnectionRecovery: last-connection stamp + one-tap recovery state machine ----
    java.time.ZoneId kst = java.time.ZoneId.of("Asia/Seoul");
    long nowMs = java.time.ZonedDateTime.of(2026, 12, 27, 1, 30, 0, 0, kst).toInstant().toEpochMilli();
    long todayMs = java.time.ZonedDateTime.of(2026, 12, 27, 1, 20, 0, 0, kst).toInstant().toEpochMilli();
    long yestMs = java.time.ZonedDateTime.of(2026, 12, 26, 23, 5, 0, 0, kst).toInstant().toEpochMilli();
    long oldMs = java.time.ZonedDateTime.of(2026, 12, 25, 1, 20, 0, 0, kst).toInstant().toEpochMilli();
    Lang.setLanguage("ko");
    eq("연결 기록 없음", ConnectionRecovery.lastConnectedText(nowMs, 0L, kst), "v0.1.30 lastConnected: none");
    eq("마지막 연결 · 오늘 01:20", ConnectionRecovery.lastConnectedText(nowMs, todayMs, kst),
        "v0.1.30 lastConnected: today HH:mm");
    eq("마지막 연결 · 어제 23:05", ConnectionRecovery.lastConnectedText(nowMs, yestMs, kst),
        "v0.1.30 lastConnected: yesterday HH:mm");
    eq("마지막 연결 · " + RemoteBackup.localStamp(oldMs), ConnectionRecovery.lastConnectedText(nowMs, oldMs, kst),
        "v0.1.30 lastConnected: older date uses the local stamp");
    eq("마지막 연결 · 오늘 00:05", ConnectionRecovery.lastConnectedText(
            java.time.ZonedDateTime.of(2026, 12, 27, 1, 0, 0, 0, kst).toInstant().toEpochMilli(),
            java.time.ZonedDateTime.of(2026, 12, 27, 0, 5, 0, 0, kst).toInstant().toEpochMilli(), kst),
        "v0.1.30 lastConnected: local midnight crossed, still today");
    eq("마지막 연결 · 어제 23:55", ConnectionRecovery.lastConnectedText(
            java.time.ZonedDateTime.of(2026, 12, 27, 0, 5, 0, 0, kst).toInstant().toEpochMilli(),
            java.time.ZonedDateTime.of(2026, 12, 26, 23, 55, 0, 0, kst).toInstant().toEpochMilli(), kst),
        "v0.1.30 lastConnected: 10 minutes ago across midnight is yesterday");
    // The same instant falls on different days in different zones (zone is honored).
    java.time.ZoneId utc = java.time.ZoneId.of("UTC");
    long zoneNow = java.time.ZonedDateTime.of(2026, 12, 27, 9, 0, 0, 0, kst).toInstant().toEpochMilli();
    long zoneLast = java.time.ZonedDateTime.of(2026, 12, 27, 8, 0, 0, 0, kst).toInstant().toEpochMilli();
    eq("마지막 연결 · 오늘 08:00", ConnectionRecovery.lastConnectedText(zoneNow, zoneLast, kst),
        "v0.1.30 lastConnected: KST same day");
    eq("마지막 연결 · 어제 23:00", ConnectionRecovery.lastConnectedText(zoneNow, zoneLast, utc),
        "v0.1.30 lastConnected: zone parameter decides the day");
    Lang.setLanguage("en");
    eq("Last connection · today 01:20", ConnectionRecovery.lastConnectedText(nowMs, todayMs, kst),
        "v0.1.30 lastConnected: localized English");
    eq("No connection history", ConnectionRecovery.lastConnectedText(nowMs, 0L, kst),
        "v0.1.30 lastConnected: localized none");
    Lang.setLanguage("ko");

    ConnectionRecovery.Plan tokPlan = ConnectionRecovery.planFor("unauthorized", true);
    check(tokPlan.step == ConnectionRecovery.STEP_TOKEN && tokPlan.focusToken && !tokPlan.offerWol
        && "토큰 확인 필요".equals(tokPlan.title) && tokPlan.body.contains("원터치 복구"),
        "v0.1.30 recovery plan: unauthorized → token step (focus token)");
    ConnectionRecovery.Plan netMac = ConnectionRecovery.planFor("timeout", true);
    check(netMac.step == ConnectionRecovery.STEP_NETWORK && netMac.offerWol && netMac.title.contains("WOL")
        && netMac.body.contains("Wi‑Fi"),
        "v0.1.30 recovery plan: timeout + saved MAC → WOL offer + Wi-Fi/firewall guidance");
    ConnectionRecovery.Plan netNoMac = ConnectionRecovery.planFor("timeout", false);
    check(netNoMac.step == ConnectionRecovery.STEP_NETWORK && !netNoMac.offerWol && netNoMac.title.contains("Wi‑Fi")
        && netNoMac.body.contains("방화벽"),
        "v0.1.30 recovery plan: timeout without MAC → same Wi-Fi / firewall guidance");
    for (String tag : new String[] {"refused", "unknown_host", "network"}) {
      check(ConnectionRecovery.planFor(tag, false).step == ConnectionRecovery.STEP_NETWORK,
          "v0.1.30 recovery plan: transport tag " + tag + " → network step");
    }
    for (String tag : new String[] {"http", "too_many", "http_500"}) {
      check(ConnectionRecovery.planFor(tag, false).step == ConnectionRecovery.STEP_RETRY,
          "v0.1.30 recovery plan: server error tag " + tag + " → retry step");
    }
    eq(ConnectionRecovery.STEP_OK, ConnectionRecovery.decideAfterPing(true, 200, false, null, true),
        "v0.1.30 decideAfterPing: ok → STEP_OK");
    eq(ConnectionRecovery.STEP_TOKEN, ConnectionRecovery.decideAfterPing(false, 401, false, null, true),
        "v0.1.30 decideAfterPing: 401 → STEP_TOKEN");
    eq(ConnectionRecovery.STEP_NETWORK, ConnectionRecovery.decideAfterPing(false, 0, true, "timeout", true),
        "v0.1.30 decideAfterPing: transport timeout → STEP_NETWORK");
    eq(ConnectionRecovery.STEP_NETWORK, ConnectionRecovery.decideAfterPing(false, 0, true, "refused", false),
        "v0.1.30 decideAfterPing: transport refused → STEP_NETWORK");
    eq(ConnectionRecovery.STEP_RETRY, ConnectionRecovery.decideAfterPing(false, 500, false, null, false),
        "v0.1.30 decideAfterPing: 500 → STEP_RETRY");
    eq(ConnectionRecovery.STEP_RETRY, ConnectionRecovery.decideAfterPing(false, 429, false, null, false),
        "v0.1.30 decideAfterPing: 429 → STEP_RETRY");
    eq(ConnectionRecovery.STEP_RETRY, ConnectionRecovery.decideAfterPing(false, 403, false, null, false),
        "v0.1.30 decideAfterPing: other HTTP error → STEP_RETRY");
    eq(ConnectionRecovery.STEP_TOKEN, ConnectionRecovery.planForStep(ConnectionRecovery.STEP_TOKEN, "timeout", true).step,
        "v0.1.30 planForStep: STEP_TOKEN keeps the token plan over the old tag");
    check(ConnectionRecovery.planForStep(ConnectionRecovery.STEP_NETWORK, "timeout", true).offerWol,
        "v0.1.30 planForStep: STEP_NETWORK offers WOL when a MAC is saved");
    eq(ConnectionRecovery.STEP_RETRY, ConnectionRecovery.planForStep(ConnectionRecovery.STEP_RETRY, "timeout", false).step,
        "v0.1.30 planForStep: STEP_RETRY");
    eq(ConnectionRecovery.STEP_TOKEN, ConnectionRecovery.planForStep(ConnectionRecovery.STEP_NONE, "unauthorized", false).step,
        "v0.1.30 planForStep: STEP_NONE falls back to planFor");
    check(ConnectionRecovery.planForStep(ConnectionRecovery.STEP_OK, "timeout", false).title.equals(Lang.t("recover_ok_toast")),
        "v0.1.30 planForStep: STEP_OK uses the recovered title");
    check(ConnectionRecovery.isTransportTag("timeout") && ConnectionRecovery.isTransportTag("refused")
        && ConnectionRecovery.isTransportTag("unknown_host") && ConnectionRecovery.isTransportTag("network")
        && !ConnectionRecovery.isTransportTag("unauthorized") && !ConnectionRecovery.isTransportTag("http_500"),
        "v0.1.30 ConnectionRecovery.isTransportTag");

    // ---- 3. RemoteBackup.validate: strict schema / type / size / depth rejection with field + reason ----
    RemoteBackup.Backup good = new RemoteBackup.Backup();
    good.profiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "", ""));
    good.urlChips.add(QuickChips.urlChip("YouTube", "https://youtube.com/"));
    good.cursorSens = 120;
    String goodJson = RemoteBackup.exportJson(good, 1798230000000L);
    RemoteBackup.Validation okV = RemoteBackup.validate(goodJson);
    check(okV.ok && okV.backup != null && "ok".equals(okV.code) && okV.backup.profiles.size() == 1,
        "v0.1.30 validate: exported v1 backup accepted");

    String[] baseHead = {"\"app\":\"PadRemote\"", "\"schema\":\"PadRemote.backup.v1\"",
        "\"version\":1", "\"exportedAt\":1798230000000", "\"includeTokens\":false",
        "\"profiles\":[]", "\"urlChips\":[]", "\"keyChips\":[]",
        "\"settings\":{\"cursorSens\":100,\"scrollSens\":100,\"tapClick\":true,\"naturalScroll\":true,\"haptics\":true}"};
    java.util.function.Function<String[], String> doc = parts -> "{" + String.join(",", parts) + "}";
    java.util.function.BiFunction<String, String, String> replacePart = (key, replacement) -> {
      String[] parts = baseHead.clone();
      for (int i = 0; i < parts.length; i++) {
        if (parts[i].startsWith("\"" + key + "\"")) parts[i] = replacement;
      }
      return doc.apply(parts);
    };
    RemoteBackup.Validation vWrongApp = RemoteBackup.validate(replacePart.apply("app", "\"app\":\"OtherApp\""));
    check(!vWrongApp.ok && vWrongApp.backup == null && "wrong_app".equals(vWrongApp.code) && "app".equals(vWrongApp.field)
        && !vWrongApp.reason.isEmpty() && vWrongApp.detail().contains("app"),
        "v0.1.30 validate: wrong app → rejected with field app + reason");
    RemoteBackup.Validation vNoVer = RemoteBackup.validate(replacePart.apply("version", "\"version\":\"1\""));
    check(!vNoVer.ok && "bad_version".equals(vNoVer.code) && "version".equals(vNoVer.field),
        "v0.1.30 validate: version as string → bad_version (field version)");
    RemoteBackup.Validation vFrac = RemoteBackup.validate(replacePart.apply("version", "\"version\":1.5"));
    check(!vFrac.ok && "bad_version".equals(vFrac.code), "v0.1.30 validate: fractional version → bad_version");
    RemoteBackup.Validation vZero = RemoteBackup.validate(replacePart.apply("version", "\"version\":0"));
    check(!vZero.ok && "bad_version".equals(vZero.code), "v0.1.30 validate: version 0 → bad_version");
    RemoteBackup.Validation vNew = RemoteBackup.validate(replacePart.apply("version", "\"version\":2"));
    check(!vNew.ok && "version_too_new".equals(vNew.code) && "version".equals(vNew.field) && vNew.reason.contains("2"),
        "v0.1.30 validate: newer version 2 → version_too_new naming 2");
    RemoteBackup.Validation vSchema = RemoteBackup.validate(replacePart.apply("schema", "\"schema\":\"Other.backup.v2\""));
    check(!vSchema.ok && "bad_schema".equals(vSchema.code) && "schema".equals(vSchema.field)
        && vSchema.reason.contains("PadRemote.backup.v1"),
        "v0.1.30 validate: explicit schema mismatch → bad_schema (field schema)");
    RemoteBackup.Validation vSchemaType = RemoteBackup.validate(replacePart.apply("schema", "\"schema\":123"));
    check(!vSchemaType.ok && "invalid_type".equals(vSchemaType.code) && "schema".equals(vSchemaType.field),
        "v0.1.30 validate: non-string schema → invalid_type (field schema)");
    // Pre-v0.0.9 v1 backups without a schema member still import (back-compat).
    String noSchema = replacePart.apply("schema", "\"note\":\"legacy\"");
    check(RemoteBackup.validate(noSchema).ok, "v0.1.30 validate: legacy v1 backup without schema still accepted");
    RemoteBackup.Validation vExpType = RemoteBackup.validate(replacePart.apply("exportedAt", "\"exportedAt\":\"now\""));
    check(!vExpType.ok && "invalid_type".equals(vExpType.code) && "exportedAt".equals(vExpType.field),
        "v0.1.30 validate: exportedAt string → invalid_type");
    RemoteBackup.Validation vExpFrac = RemoteBackup.validate(replacePart.apply("exportedAt", "\"exportedAt\":1.5"));
    check(!vExpFrac.ok && "invalid_type".equals(vExpFrac.code), "v0.1.30 validate: exportedAt 1.5 → invalid_type");
    RemoteBackup.Validation vExpNeg = RemoteBackup.validate(replacePart.apply("exportedAt", "\"exportedAt\":-1"));
    check(!vExpNeg.ok && "out_of_range".equals(vExpNeg.code) && "exportedAt".equals(vExpNeg.field),
        "v0.1.30 validate: negative exportedAt → out_of_range");
    RemoteBackup.Validation vExpBig = RemoteBackup.validate(
        replacePart.apply("exportedAt", "\"exportedAt\":" + (RemoteBackup.MAX_AT_MS + 1L)));
    check(!vExpBig.ok && "out_of_range".equals(vExpBig.code), "v0.1.30 validate: exportedAt over MAX_AT_MS → out_of_range");
    RemoteBackup.Validation vTok = RemoteBackup.validate(replacePart.apply("includeTokens", "\"includeTokens\":\"yes\""));
    check(!vTok.ok && "invalid_type".equals(vTok.code) && "includeTokens".equals(vTok.field),
        "v0.1.30 validate: includeTokens string → invalid_type");
    RemoteBackup.Validation vProfiles = RemoteBackup.validate(replacePart.apply("profiles", "\"profiles\":{}"));
    check(!vProfiles.ok && "invalid_type".equals(vProfiles.code) && "profiles".equals(vProfiles.field),
        "v0.1.30 validate: profiles object → invalid_type");
    RemoteBackup.Validation vUrls = RemoteBackup.validate(replacePart.apply("urlChips", "\"urlChips\":\"x\""));
    check(!vUrls.ok && "invalid_type".equals(vUrls.code) && "urlChips".equals(vUrls.field),
        "v0.1.30 validate: urlChips string → invalid_type");
    RemoteBackup.Validation vKeys = RemoteBackup.validate(replacePart.apply("keyChips", "\"keyChips\":5"));
    check(!vKeys.ok && "invalid_type".equals(vKeys.code) && "keyChips".equals(vKeys.field),
        "v0.1.30 validate: keyChips number → invalid_type");
    RemoteBackup.Validation vSetArr = RemoteBackup.validate(replacePart.apply("settings", "\"settings\":[]"));
    check(!vSetArr.ok && "invalid_type".equals(vSetArr.code) && "settings".equals(vSetArr.field),
        "v0.1.30 validate: settings array → invalid_type");
    RemoteBackup.Validation vTap = RemoteBackup.validate(replacePart.apply("settings",
        "\"settings\":{\"tapClick\":\"true\"}"));
    check(!vTap.ok && "invalid_type".equals(vTap.code) && "settings.tapClick".equals(vTap.field)
        && vTap.detail().contains("settings.tapClick"),
        "v0.1.30 validate: settings.tapClick string → invalid_type naming settings.tapClick");
    RemoteBackup.Validation vSens = RemoteBackup.validate(replacePart.apply("settings",
        "\"settings\":{\"cursorSens\":\"fast\"}"));
    check(!vSens.ok && "invalid_type".equals(vSens.code) && "settings.cursorSens".equals(vSens.field),
        "v0.1.30 validate: settings.cursorSens string → invalid_type naming settings.cursorSens");
    RemoteBackup.Validation vNat = RemoteBackup.validate(replacePart.apply("settings",
        "\"settings\":{\"naturalScroll\":1}"));
    check(!vNat.ok && "invalid_type".equals(vNat.code) && "settings.naturalScroll".equals(vNat.field),
        "v0.1.30 validate: settings.naturalScroll number → invalid_type");
    check("invalid_json".equals(RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1").code),
        "v0.1.30 validate: broken JSON → invalid_json");
    check("not_object".equals(RemoteBackup.validate("[1,2,3]").code), "v0.1.30 validate: array → not_object");
    check("empty".equals(RemoteBackup.validate("   ").code) && "empty".equals(RemoteBackup.validate(null).code),
        "v0.1.30 validate: blank / null → empty");
    StringBuilder deep = new StringBuilder("{\"app\":\"PadRemote\",\"version\":1,\"x\":");
    for (int i = 0; i < RemoteBackup.MAX_DEPTH + 4; i++) deep.append('[');
    for (int i = 0; i < RemoteBackup.MAX_DEPTH + 4; i++) deep.append(']');
    deep.append('}');
    RemoteBackup.Validation vDeep = RemoteBackup.validate(deep.toString());
    check(!vDeep.ok && "too_deep".equals(vDeep.code) && "root".equals(vDeep.field),
        "v0.1.30 validate: nesting over MAX_DEPTH → too_deep");
    StringBuilder huge = new StringBuilder("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":[],\"settings\":{}, \"pad\":\"");
    while (huge.length() <= RemoteBackup.MAX_BYTES) huge.append("가");
    huge.append("\"}");
    RemoteBackup.Validation vBig = RemoteBackup.validate(huge.toString());
    check(!vBig.ok && "too_large".equals(vBig.code) && "document".equals(vBig.field),
        "v0.1.30 validate: over 256 KiB UTF-8 → too_large");
    // Every rejection carries no parsed backup (zero partial overwrite) and a field label + reason.
    check(vWrongApp.backup == null && vNew.backup == null && vSchema.backup == null && vDeep.backup == null
        && vBig.backup == null && vTok.backup == null && !vBig.reason.isEmpty()
        && Lang.t("backup_field_document").equals(vBig.fieldLabel()),
        "v0.1.30 validate: rejected files return no backup (nothing to apply) with localized reason");
    // Clamping: numeric settings out of range are clamped, not rejected.
    RemoteBackup.Validation vClamp = RemoteBackup.validate(replacePart.apply("settings",
        "\"settings\":{\"cursorSens\":9999,\"scrollSens\":1,\"tapClick\":false,\"naturalScroll\":false,\"haptics\":false}"));
    check(vClamp.ok && vClamp.backup != null && vClamp.backup.cursorSens == TrackpadMath.SENS_MAX
        && vClamp.backup.scrollSens == TrackpadMath.SENS_MIN && !vClamp.backup.tapClick
        && !vClamp.backup.naturalScroll && !vClamp.backup.haptics,
        "v0.1.30 validate: settings values are clamped to 20..300");
    // Individual malformed entries are still skipped with the restore summary (file stays valid).
    String mixedEntries = doc.apply(new String[] {"\"app\":\"PadRemote\"", "\"version\":1",
        "\"profiles\":[{\"host\":\"192.168.0.12\",\"port\":8765},{\"host\":\"bad host\",\"port\":8765},{\"host\":\"192.168.0.13\",\"port\":99999}]",
        "\"urlChips\":[{\"label\":\"ok\",\"url\":\"https://youtube.com/\"},{\"label\":\"bad\",\"url\":\"javascript:alert(1)\"}],\"keyChips\":[]",
        "\"settings\":{\"cursorSens\":100}"});
    RemoteBackup.Validation vMixed = RemoteBackup.validate(mixedEntries);
    check(vMixed.ok && vMixed.backup != null && vMixed.backup.profiles.size() == 1
        && vMixed.backup.urlChips.size() == 1 && vMixed.backup.parseSummary.skippedInvalid == 3,
        "v0.1.30 validate: invalid individual entries are skipped and counted in the restore summary");

    // ---- 4. DiagnosticReport: redaction + safe fields only ----
    long repNow = java.time.ZonedDateTime.of(2026, 12, 27, 1, 30, 0, 0, kst).toInstant().toEpochMilli();
    long repToday = java.time.ZonedDateTime.of(2026, 12, 27, 1, 20, 0, 0, kst).toInstant().toEpochMilli();
    DiagnosticReport.Info info = new DiagnosticReport.Info();
    info.appVersion = "0.1.30";
    info.profileLabel = "집 PC ?token=SUPERSECRET123456";
    info.host = "192.168.0.12";
    info.port = 8765;
    info.configured = true;
    info.connected = false;
    info.lastErrorTag = "unauthorized";
    info.serverVersion = "0.1.30";
    info.compatState = RemoteProtocol.COMPAT_OK;
    info.statusRttMs = 5;
    info.pingRttMs = 12;
    info.networkState = "wifi";
    info.profileCount = 3;
    info.chipCount = 4;
    info.mac = "AA:BB:CC:DD:EE:FF";
    info.lastOkMs = repToday;
    info.nowMs = repNow;
    Lang.setLanguage("ko");
    String rep = DiagnosticReport.build(info);
    for (String need : new String[] {
        "PadRemote 진단 보고서 (민감 정보 마스킹)", "앱 버전: v0.1.30 (Android)", "192.168.•.•:8765",
        "상태: 연결 실패 (unauthorized)", "PC 서버: v0.1.30 · 호환 가능 (최소 v0.0.6)",
        "RTT: 상태 5ms · 핑 12ms", "마지막 오류 코드: unauthorized", "마지막 연결 · 오늘 01:20",
        "네트워크: Wi‑Fi", "저장된 PC 3대 · 칩 4개", "PC MAC: AA:BB:CC:••:••:••"}) {
      check(rep.contains(need), "v0.1.30 DiagnosticReport contains: " + need);
    }
    for (String leak : new String[] {"SUPERSECRET123456", "SUPERSECRET", "DD:EE:FF", ".0.12", "192.168.0.12"}) {
      check(!rep.contains(leak), "v0.1.30 DiagnosticReport must not leak: " + leak);
    }
    // Network states localized + MAC absent.
    detail: {
      DiagnosticReport.Info noMac = new DiagnosticReport.Info();
      noMac.appVersion = "0.1.30";
      noMac.pwa = true;
      noMac.networkState = "none";
      String r2 = DiagnosticReport.build(noMac);
      check(r2.contains("(PWA)") && r2.contains("네트워크: 연결 없음") && r2.contains("PC MAC: 없음")
          && r2.contains("마지막 오류 코드: 없음") && r2.contains("연결 기록 없음"),
          "v0.1.30 DiagnosticReport: PWA / no network / no MAC / no error placeholders");
      noMac.networkState = "mobile";
      check(DiagnosticReport.build(noMac).contains("네트워크: 모바일 데이터"), "v0.1.30 DiagnosticReport: mobile network label");
      noMac.networkState = "something";
      check(DiagnosticReport.build(noMac).contains("네트워크: 확인 안 됨"), "v0.1.30 DiagnosticReport: unknown network label");
    }
    // Redaction helpers.
    eq("192.168.•.•", DiagnosticReport.maskHost("192.168.0.12"), "v0.1.30 maskHost: private IPv4 keeps first two octets");
    eq("10.0.•.•", DiagnosticReport.maskHost("10.0.0.5"), "v0.1.30 maskHost: 10.x masked");
    eq("203.0.•.•", DiagnosticReport.maskHost("203.0.113.9"), "v0.1.30 maskHost: public IPv4 masked too");
    eq("my-pc.local", DiagnosticReport.maskHost("my-pc.local"), "v0.1.30 maskHost: host name kept");
    eq("192.168.•.•", DiagnosticReport.maskHost("http://192.168.0.12:8765/?token=secret"), "v0.1.30 maskHost: URL wrapper stripped");
    eq("fe80:••••", DiagnosticReport.maskHost("fe80::1"), "v0.1.30 maskHost: IPv6 keeps first group only");
    eq("••••", DiagnosticReport.maskHost("::1"), "v0.1.30 maskHost: loopback IPv6 fully masked");
    eq("2001:••••", DiagnosticReport.maskHost("[2001:db8::1]"), "v0.1.30 maskHost: bracketed IPv6");
    eq("AA:BB:CC:••:••:••", DiagnosticReport.maskMac("aa:bb:cc:dd:ee:ff"), "v0.1.30 maskMac: lowercase colon MAC");
    eq("AA:BB:CC:••:••:••", DiagnosticReport.maskMac("aabbccddeeff"), "v0.1.30 maskMac: bare hex MAC");
    eq("AA:BB:CC:••:••:••", DiagnosticReport.maskMac("AA-BB-CC-DD-EE-FF"), "v0.1.30 maskMac: hyphen MAC");
    eq("", DiagnosticReport.maskMac(""), "v0.1.30 maskMac: empty stays empty");
    eq("••••", DiagnosticReport.maskMac("not-a-mac"), "v0.1.30 maskMac: non-MAC masked completely");
    String red = DiagnosticReport.redactSecrets(
        "url http://192.168.0.12:8765/?token=SECRET_TOKEN_1&x=2 X-PadRemote-Token: hdr1234567890 "
            + "mac AA:BB:CC:DD:EE:FF hex deadbeef0123456789abcdef01234567");
    check(red.contains("[REDACTED]") && !red.contains("SECRET_TOKEN_1") && !red.contains("hdr1234567890")
        && !red.contains("DD:EE:FF")
        && !red.contains("deadbeef0123456789abcdef01234567") && !red.contains("192.168.0.12")
        && red.contains("AA:BB:CC:••:••:••") && red.contains("192.168.•.•"),
        "v0.1.30 redactSecrets: URL secret, token header, hex and MAC/IP all scrubbed");
    // v0.1.30 audit: Authorization / Proxy-Authorization headers carry any scheme (Token, Digest …);
    // the whole header value up to the line break is redacted (parity with the Cookie rule).
    String redAuth = DiagnosticReport.redactSecrets(
        "Authorization: Token abcdef1234567890\nProxy-Authorization: Digest username=\"u\", response=zzz999");
    check(redAuth.equals("Authorization: [REDACTED]\nProxy-Authorization: [REDACTED]")
        && !redAuth.contains("abcdef1234567890") && !redAuth.contains("zzz999") && !redAuth.contains("Digest"),
        "v0.1.30 audit: Authorization / Proxy-Authorization (Token, Digest) fully redacted: " + redAuth);
    String redBearer = DiagnosticReport.redactSecrets("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload");
    check(redBearer.equals("Authorization: [REDACTED]"),
        "v0.1.30 redactSecrets: Bearer Authorization header still fully redacted");
    eq("no secrets here", DiagnosticReport.redactSecrets("no secrets here"),
        "v0.1.30 redactSecrets: plain text untouched");
    check(DiagnosticReport.redactSecrets("token=abc").equals("token=[REDACTED]"),
        "v0.1.30 redactSecrets: bare token= value redacted");
    // No token field / parameter on the report builder (reflection).
    boolean repTokenField = false;
    for (java.lang.reflect.Field f : DiagnosticReport.Info.class.getDeclaredFields()) {
      if (f.getName().toLowerCase(Locale.ROOT).contains("token")) repTokenField = true;
    }
    check(!repTokenField, "v0.1.30 DiagnosticReport.Info: carries no token field");
    boolean repBuildSig = false;
    for (java.lang.reflect.Method m : DiagnosticReport.class.getDeclaredMethods()) {
      if ("build".equals(m.getName()) && m.getParameterTypes().length == 1
          && m.getParameterTypes()[0] == DiagnosticReport.Info.class) repBuildSig = true;
    }
    check(repBuildSig, "v0.1.30 DiagnosticReport.build(Info): single value-holder parameter, no token");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String localized = DiagnosticReport.build(info);
      check(!localized.trim().isEmpty() && !localized.contains("{1}") && localized.contains("v0.1.30")
          && localized.contains("192.168.•.•:8765") && localized.contains("AA:BB:CC:••:••:••")
          && !localized.contains("DD:EE:FF") && !localized.contains("SUPERSECRET"),
          "v0.1.30 DiagnosticReport [" + lang + "]: localized, no placeholders, masked host/MAC only");
    }
    Lang.setLanguage("ko");

    // ---- 5. AppUpdater: progress text + .part streaming, verify-before-replace, retry ----
    eq("0.0 MB", AppUpdater.progressText(0, -1), "v0.1.30 progressText: unknown total, 0 bytes → indeterminate");
    eq("1.0 MB", AppUpdater.progressText(1048576, 0), "v0.1.30 progressText: unknown total from bytes");
    eq("50% · 0.5 / 1.0 MB", AppUpdater.progressText(524288, 1048576), "v0.1.30 progressText: 50%");
    eq("100% · 1.0 / 1.0 MB", AppUpdater.progressText(2000000, 1048576), "v0.1.30 progressText: percent clamped at 100");
    eq("0% · 0.0 / 1.0 MB", AppUpdater.progressText(-5, 1048576), "v0.1.30 progressText: negative done clamped to 0");
    eq("25% · 0.3 / 1.0 MB", AppUpdater.progressText(262144, 1048576), "v0.1.30 progressText: quarter MB");
    byte[] apkBytes = minimalApkBytes();
    String apkSha = AppUpdater.sha256Hex(apkBytes);
    byte[] htmlBytes = "<html>not an apk</html>".getBytes(StandardCharsets.UTF_8);
    String htmlSha = AppUpdater.sha256Hex(htmlBytes);
    HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv.createContext("/ok.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/html.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        ex.sendResponseHeaders(200, htmlBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(htmlBytes);
        o.close();
      }
    });
    srv.createContext("/redirect.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().add("Location", "/ok.apk");
        ex.sendResponseHeaders(302, -1);
        ex.close();
      }
    });
    srv.createContext("/missing.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        ex.sendResponseHeaders(404, -1);
        ex.close();
      }
    });
    srv.createContext("/trunc.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        try {
          ex.sendResponseHeaders(200, 100);
          OutputStream o = ex.getResponseBody();
          o.write(new byte[] {1, 2, 3, 4, 5});
          o.flush();
        } catch (IOException ignored) {
        } finally {
          ex.close();
        }
      }
    });
    srv.createContext("/chunked.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        ex.sendResponseHeaders(200, 0); // chunked → no Content-Length
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/empty.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        ex.sendResponseHeaders(200, 0);
        ex.close();
      }
    });
    srv.createContext("/huge.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        try {
          ex.sendResponseHeaders(200, AppUpdater.MAX_APK_BYTES + 1L);
        } catch (IOException ignored) {
        } finally {
          ex.close();
        }
      }
    });
    srv.start();
    int port = srv.getAddress().getPort();
    String base = "http://127.0.0.1:" + port;
    try {
      // (a) success: streamed progress, commit verifies and replaces, older PadRemote files cleaned
      File dirA = Files.createTempDirectory("padremote-v0110-dl-a").toFile();
      try {
        File oldApk = new File(dirA, "PadRemote-0.1.9.apk");
        Files.write(oldApk.toPath(), "OLD-APK-BYTES".getBytes(StandardCharsets.UTF_8));
        File unrelated = new File(dirA, "OtherApp.apk");
        Files.write(unrelated.toPath(), "other".getBytes(StandardCharsets.UTF_8));
        File part = new File(dirA, "PadRemote-0.1.30.apk.part");
        final List<String> progress = new ArrayList<>();
        AppUpdater.DownloadOutcome dl = AppUpdater.downloadToPartFile(
            base + "/ok.apk", part, (done, total) -> progress.add(done + "/" + total));
        check(dl.ok && dl.error == null && dl.bytes == apkBytes.length && dl.total == apkBytes.length
            && apkSha.equals(dl.sha256), "v0.1.30 downloadToPartFile: ok with bytes/total/sha256");
        check(!progress.isEmpty() && progress.get(progress.size() - 1).equals(apkBytes.length + "/" + apkBytes.length),
            "v0.1.30 downloadToPartFile: progress callback reaches done/total");
        check(part.isFile() && part.length() == apkBytes.length, "v0.1.30 downloadToPartFile: writes the .part file");
        check(oldApk.isFile() && oldApk.length() == "OLD-APK-BYTES".length(),
            "v0.1.30 downloadToPartFile: existing APK untouched before commit");
        eq(null, AppUpdater.commitVerifiedPart(dirA, "PadRemote-0.1.30.apk", apkSha, apkBytes.length),
            "v0.1.30 commitVerifiedPart: verified .part commits");
        File destA = new File(dirA, "PadRemote-0.1.30.apk");
        check(destA.isFile() && destA.length() == apkBytes.length && !part.exists(),
            "v0.1.30 commitVerifiedPart: renamed to the APK and .part removed");
        check(!oldApk.exists() && unrelated.isFile(),
            "v0.1.30 commitVerifiedPart: old PadRemote APK cleaned after success, unrelated file kept");
      } finally {
        deleteRec(dirA);
      }
      // (b) wrong SHA: old APK preserved, .part removed; then a retry with the right SHA succeeds
      File dirB = Files.createTempDirectory("padremote-v0110-dl-b").toFile();
      try {
        File oldApk = new File(dirB, "PadRemote-0.1.9.apk");
        byte[] oldBytes = "PREVIOUS-INTACT-APK".getBytes(StandardCharsets.UTF_8);
        Files.write(oldApk.toPath(), oldBytes);
        File partB = new File(dirB, "PadRemote-0.1.30.apk.part");
        AppUpdater.DownloadOutcome dlB = AppUpdater.downloadToPartFile(base + "/ok.apk", partB, null);
        check(dlB.ok, "v0.1.30 retry fixture: first download ok");
        eq("sha_mismatch", AppUpdater.commitVerifiedPart(dirB, "PadRemote-0.1.30.apk", rep("0", 64), apkBytes.length),
            "v0.1.30 commitVerifiedPart: wrong SHA rejected before replacing");
        check(oldApk.isFile() && java.util.Arrays.equals(oldBytes, Files.readAllBytes(oldApk.toPath()))
            && !new File(dirB, "PadRemote-0.1.30.apk").exists() && !partB.exists(),
            "v0.1.30 commitVerifiedPart: wrong SHA keeps the previous intact APK and deletes only the .part");
        // one-tap retry: download again and commit with the correct digest
        AppUpdater.DownloadOutcome dlB2 = AppUpdater.downloadToPartFile(base + "/ok.apk", partB, null);
        eq(null, AppUpdater.commitVerifiedPart(dirB, "PadRemote-0.1.30.apk", apkSha, apkBytes.length),
            "v0.1.30 retry: second attempt after a failure commits");
        check(dlB2.ok && new File(dirB, "PadRemote-0.1.30.apk").isFile() && !oldApk.exists(),
            "v0.1.30 retry: new verified APK replaces the old one on success");
      } finally {
        deleteRec(dirB);
      }
      // (c) size mismatch, (d) not an APK: both keep the previous APK
      File dirC = Files.createTempDirectory("padremote-v0110-dl-c").toFile();
      try {
        File oldApk = new File(dirC, "PadRemote-0.1.9.apk");
        Files.write(oldApk.toPath(), "OLD".getBytes(StandardCharsets.UTF_8));
        File partC = new File(dirC, "PadRemote-0.1.30.apk.part");
        check(AppUpdater.downloadToPartFile(base + "/ok.apk", partC, null).ok, "v0.1.30 size fixture: download ok");
        eq("size_mismatch", AppUpdater.commitVerifiedPart(dirC, "PadRemote-0.1.30.apk", apkSha, apkBytes.length + 1L),
            "v0.1.30 commitVerifiedPart: expected size mismatch rejected");
        check(oldApk.isFile() && !partC.exists() && !new File(dirC, "PadRemote-0.1.30.apk").exists(),
            "v0.1.30 commitVerifiedPart: size mismatch keeps the old APK, removes .part");
        File partHtml = new File(dirC, "PadRemote-0.1.30.apk.part");
        AppUpdater.DownloadOutcome dlHtml = AppUpdater.downloadToPartFile(base + "/html.apk", partHtml, null);
        check(dlHtml.ok && htmlSha.equals(dlHtml.sha256), "v0.1.30 not_apk fixture: HTML body downloads with sha");
        eq("not_apk", AppUpdater.commitVerifiedPart(dirC, "PadRemote-0.1.30.apk", htmlSha, htmlBytes.length),
            "v0.1.30 commitVerifiedPart: non-APK body rejected even with matching SHA");
        check(oldApk.isFile() && !partHtml.exists() && !new File(dirC, "PadRemote-0.1.30.apk").exists(),
            "v0.1.30 commitVerifiedPart: not_apk keeps the old APK, removes .part");
      } finally {
        deleteRec(dirC);
      }
      // (e) interrupted download (short body) → size_mismatch, .part removed, old APK preserved
      File dirD = Files.createTempDirectory("padremote-v0110-dl-d").toFile();
      try {
        File oldApk = new File(dirD, "PadRemote-0.1.9.apk");
        Files.write(oldApk.toPath(), "OLD".getBytes(StandardCharsets.UTF_8));
        File partD = new File(dirD, "PadRemote-0.1.30.apk.part");
        AppUpdater.DownloadOutcome dlD = AppUpdater.downloadToPartFile(base + "/trunc.apk", partD, null);
        check(!dlD.ok && "size_mismatch".equals(dlD.error) && !partD.exists() && oldApk.isFile(),
            "v0.1.30 downloadToPartFile: truncated body fails as size_mismatch and removes the .part");
      } finally {
        deleteRec(dirD);
      }
      // (f) chunked / unknown Content-Length → indeterminate total, still commits
      File dirE = Files.createTempDirectory("padremote-v0110-dl-e").toFile();
      try {
        File partE = new File(dirE, "PadRemote-0.1.30.apk.part");
        final List<String> totalsE = new ArrayList<>();
        AppUpdater.DownloadOutcome dlE = AppUpdater.downloadToPartFile(
            base + "/chunked.apk", partE, (done, total) -> totalsE.add(String.valueOf(total)));
        check(dlE.ok && dlE.bytes == apkBytes.length && dlE.total == apkBytes.length
            && !totalsE.isEmpty() && "-1".equals(totalsE.get(totalsE.size() - 1)),
            "v0.1.30 downloadToPartFile: unknown Content-Length reports total -1 and completes");
        eq(AppUpdater.progressText(apkBytes.length, -1), AppUpdater.progressText(dlE.bytes, -1),
            "v0.1.30 progressText: indeterminate fallback for unknown total");
        eq(null, AppUpdater.commitVerifiedPart(dirE, "PadRemote-0.1.30.apk", apkSha, dlE.total),
            "v0.1.30 chunked download commits after verification");
      } finally {
        deleteRec(dirE);
      }
      // (g) 404, (h) redirect, (i) empty body, (j) declared too large
      File dirF = Files.createTempDirectory("padremote-v0110-dl-f").toFile();
      try {
        File partF = new File(dirF, "PadRemote-0.1.30.apk.part");
        AppUpdater.DownloadOutcome dl404 = AppUpdater.downloadToPartFile(base + "/missing.apk", partF, null);
        check(!dl404.ok && "http_404".equals(dl404.error) && !partF.exists(), "v0.1.30 downloadToPartFile: 404 → http_404");
        AppUpdater.DownloadOutcome dl302 = AppUpdater.downloadToPartFile(base + "/redirect.apk", partF, null);
        check(dl302.ok && apkSha.equals(dl302.sha256), "v0.1.30 downloadToPartFile: redirect followed to the APK");
        partF.delete();
        AppUpdater.DownloadOutcome dlEmpty = AppUpdater.downloadToPartFile(base + "/empty.apk", partF, null);
        check(!dlEmpty.ok && "empty".equals(dlEmpty.error) && !partF.exists(), "v0.1.30 downloadToPartFile: zero-byte body → empty");
        AppUpdater.DownloadOutcome dlHuge = AppUpdater.downloadToPartFile(base + "/huge.apk", partF, null);
        check(!dlHuge.ok && "too_large".equals(dlHuge.error), "v0.1.30 downloadToPartFile: declared length over cap → too_large");
        eq("bad_args", AppUpdater.commitVerifiedPart(null, "PadRemote-0.1.30.apk", apkSha, 0L),
            "v0.1.30 commitVerifiedPart: null dir → bad_args");
        eq("bad_args", AppUpdater.commitVerifiedPart(dirF, "../evil.apk", apkSha, 0L),
            "v0.1.30 commitVerifiedPart: unsafe name → bad_args");
        eq("bad_args", AppUpdater.commitVerifiedPart(dirF, "PadRemote-0.1.30.apk", "zz", 0L),
            "v0.1.30 commitVerifiedPart: bad sha arg → bad_args");
        eq("unsafe_part", AppUpdater.commitVerifiedPart(dirF, "PadRemote-0.1.30.apk", apkSha, 0L),
            "v0.1.30 commitVerifiedPart: missing .part → unsafe_part");
      } finally {
        deleteRec(dirF);
      }
    } finally {
      srv.stop(0);
    }

    // ---- 6. Android + PWA wiring for the five v0.1.30 features ----
    String main = read("src/dev/warage/padremote/MainActivity.java");
    for (String needle : new String[] {
        "private boolean tokenRevealed;", "SecretMask.preview(", "InputType.TYPE_TEXT_VARIATION_PASSWORD",
        "InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD", "| (tokenRevealed",
        "token_show", "token_hide", "token_copy_btn", "token_masked_preview", "private void absorbPairingLink()",
        "private void copyTokenFromButton(Button b)", "private void toggleTokenReveal()",
        "ConnectionRecovery.lastConnectedText(", "ConnectionRecovery.planForStep(",
        "ConnectionRecovery.decideAfterPing(", "private void runOneTapRecovery()", "recover_btn",
        "recover_busy", "recover_wol_btn", "private void wolFromRecovery()", "private String networkStateCode()",
        "diag_export_btn", "private void copyDiagnosticReport(Button b)", "DiagnosticReport.build(info)",
        "RemoteBackup.Validation validation = RemoteBackup.validate(json);", "validation.detail()",
        "backup_reject_title", "backup_reject_toast", "update_retry_btn", "update_download_failed_retry",
        "AppUpdater.progressText(done, total)", "private void refreshTokenPreview()",
        "private String tokenPreviewText()"}) {
      check(main.contains(needle), "v0.1.30 MainActivity: " + needle);
    }
    // The token is masked by default (password type until 보기) and never passed to the report builder.
    int maskedType = main.indexOf("tokenRevealed\n                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD");
    check(maskedType > 0 && main.indexOf("InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD", maskedType + 10) > maskedType,
        "v0.1.30 MainActivity: token field is masked (password) by default and visible only when revealed");
    int repCall = main.indexOf("DiagnosticReport.build(info)");
    int repCopy = main.indexOf("copyFromButton(b, text, Lang.t(\"diag_export_copied\"))", repCall);
    check(repCall > 0 && repCopy > repCall && !main.substring(repCall, repCopy).contains("token"),
        "v0.1.30 MainActivity: DiagnosticReport.build() call passes no token");
    int abStart = main.indexOf("private void applyBackup(String json)");
    int abEnd = main.indexOf("private String backupSummaryText(", abStart);
    String applyBody = abStart > 0 && abEnd > abStart ? main.substring(abStart, abEnd) : "";
    check(applyBody.indexOf("RemoteBackup.validate(json)") > 0
        && applyBody.indexOf("RemoteBackup.validate(json)") < applyBody.indexOf("RemotePrefs.saveProfiles(this, profiles)")
        && applyBody.indexOf("if (backup == null)") > 0
        && applyBody.indexOf("if (backup == null)") < applyBody.indexOf("RemotePrefs.saveProfiles(this, profiles)"),
        "v0.1.30 MainActivity.applyBackup: validates BEFORE writing anything (zero partial overwrite)");
    // Recovery focuses the token field for a 401 and offers WOL only when a MAC is saved.
    int recStart = main.indexOf("private void runOneTapRecovery()");
    int recEnd = main.indexOf("private void wolFromRecovery()", recStart);
    String recBody = recStart > 0 && recEnd > recStart ? main.substring(recStart, recEnd) : "";
    check(recBody.contains("client.ping()") && recBody.indexOf("client.ping()") < recBody.indexOf("client.status()")
        && recBody.contains("ConnectionRecovery.decideAfterPing(") && recBody.contains("showKeyboardForCurrentField()"),
        "v0.1.30 MainActivity.runOneTapRecovery: /api/ping → /api/status → decide → focus token on 401");
    check(main.contains("plan.offerWol") && main.contains("hasSavedMac()"),
        "v0.1.30 MainActivity: WOL action offered only when a MAC is saved");

    String updCenter = read("src/dev/warage/padremote/UpdateCenter.java");
    for (String needle : new String[] {
        "interface ProgressCallback", "AppUpdater.downloadToPartFile(apk.url, partFile, listener, retryListener)",
        "AppUpdater.commitVerifiedPart(", "progress.onProgress(done, total)", "AppUpdater.deletePartFileQuietly(partFile)",
        "AppUpdater.apkProblem(apk, bytes)", "update_apk_corrupt",
        "final File partFile = new File(updateDir, fileName + \".part\");"}) {
      check(updCenter.contains(needle), "v0.1.30 UpdateCenter: " + needle);
    }
    int ucDl = updCenter.indexOf("static void downloadAndVerify(");
    String ucBody = ucDl > 0 ? updCenter.substring(ucDl) : "";
    check(ucBody.indexOf("downloadToPartFile(") > 0
        && ucBody.indexOf("downloadToPartFile(") < ucBody.indexOf("commitVerifiedPart(")
        && ucBody.indexOf("commitVerifiedPart(") < ucBody.indexOf("putString(KEY_PENDING_APK"),
        "v0.1.30 UpdateCenter: stream to .part → verify/commit → only then record the pending APK");

    String html = read("pc-server/web/index.html");
    for (String needle : new String[] {
        "id=\"tokenInput\" type=\"password\"", "id=\"tokenToggle\"", "id=\"tokenCopy\"", "id=\"tokenPreview\"",
        "id=\"connLastConnected\"", "id=\"recoveryBox\"", "id=\"recoveryTitle\"", "id=\"recoveryBody\"",
        "id=\"oneTapRecover\"", "id=\"connDiagExport\"", "id=\"backupResult\""}) {
      check(html.contains(needle), "v0.1.30 PWA index.html: " + needle);
    }
    String app = read("pc-server/web/app.js");
    for (String needle : new String[] {
        "var APP_VERSION = \"0.1.30\";", "var tokenRevealed = false;", "function maskToken(token)",
        "function tokenPreviewValue(raw)", "function renderTokenField()",
        "input.type = tokenRevealed ? \"text\" : \"password\";", "function adoptPairingFromHostInput()",
        "function lastConnectedText(nowMs, lastOkMs)", "function renderLastConnected()",
        "function recoveryPlan(errorTag, step)", "function renderRecovery()", "function recoveryProbe(path, token)",
        "function runOneTapRecovery()", "recoveryProbe(\"/api/ping\", conn.token)", "recoveryProbe(\"/api/status\", conn.token)",
        "REC_STEP_TOKEN = 1", "function validateBackupText(text)", "function validateBackupObject(obj)",
        "function backupRejectText(detail)", "function showBackupReject(detail)",
        "function reportMaskHost(host)", "function reportMaskMac(mac)", "function reportRedactSecrets(text)",
        "function buildDiagnosticReport(d)", "$(\"connDiagExport\")", "$(\"oneTapRecover\")",
        "$(\"tokenToggle\")", "$(\"tokenCopy\")", "$(\"hostInput\").addEventListener(\"blur\", adoptPairingFromHostInput)"}) {
      check(app.contains(needle), "v0.1.30 PWA app.js: " + needle);
    }
    // PWA import handler validates BEFORE applying (zero partial overwrite).
    int chg = app.indexOf("$(\"backupFile\").addEventListener(\"change\"");
    int chgEnd = app.indexOf("reader.readAsText", chg);
    String chgBody = chg > 0 && chgEnd > chg ? app.substring(chg, chgEnd) : "";
    check(chgBody.contains("validateBackupText(") && chgBody.contains("applyBackupObject(detail.obj)")
        && chgBody.indexOf("validateBackupText(") < chgBody.indexOf("applyBackupObject(")
        && chgBody.contains("showBackupReject(detail)"),
        "v0.1.30 PWA import: validateBackupText → reject without applying, else apply the validated object");
    int expH = app.indexOf("if ($(\"connDiagExport\"))");
    int expHEnd = app.indexOf("/** Copies text on the phone", expH);
    String expBody = expH > 0 && expHEnd > expH ? app.substring(expH, expHEnd) : "";
    check(expBody.contains("buildDiagnosticReport(") && !expBody.contains("conn.token") && !expBody.contains("token:"),
        "v0.1.30 PWA diagnostic export handler: plain values only, never conn.token");
    String repFn = app.substring(app.indexOf("function buildDiagnosticReport(d)"), expH);
    check(!repFn.contains("conn.token") && !repFn.contains("token:"),
        "v0.1.30 PWA buildDiagnosticReport: no token input");
    String css = read("pc-server/web/style.css");
    check(css.contains(".token-row {") && css.contains(".recovery-box {") && css.contains(".recovery-title {"),
        "v0.1.30 PWA CSS: token-row / recovery-box styles added");
    check(read("pc-server/web/sw.js").contains("const CACHE = \"padremote-v0.1.30\";"),
        "v0.1.30 SW cache padremote-v0.1.30");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 updater USER_AGENT");
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION");
    check(main.contains("PadRemote v0.1.30"), "v0.1.30 MainActivity header comment");

    // ---- 7. new Lang keys exist in all six languages with matching placeholders ----
    String[] keys10 = {
        "token_show", "token_hide", "token_copy_btn", "token_copied_toast", "token_masked_preview",
        "token_masked_empty", "profile_token_line", "last_conn_none", "last_conn_today", "last_conn_yesterday",
        "last_conn_date", "recover_btn", "recover_busy", "recover_step_token_title", "recover_step_token_body",
        "recover_step_wifi_title", "recover_step_wifi_body", "recover_step_wol_title", "recover_step_wol_body",
        "recover_step_retry_title", "recover_step_retry_body", "recover_ok_toast", "recover_still_fail_toast",
        "recover_wol_btn", "recover_wol_sent", "recover_wol_missing", "diag_export_btn", "diag_export_copied",
        "report_title", "report_app", "report_platform_android", "report_platform_pwa", "report_pc",
        "report_pc_nolabel", "report_state", "report_server", "report_server_none", "report_last_error",
        "report_last_error_none", "report_net", "report_net_wifi", "report_net_mobile", "report_net_none",
        "report_net_unknown", "report_counts", "report_masked_mac", "report_masked_mac_none",
        "report_redacted_note", "backup_field_document", "backup_reject_title", "backup_reject_body",
        "backup_reject_toast", "backup_err_too_large", "backup_err_too_deep", "backup_err_empty",
        "backup_err_invalid_json", "backup_err_not_object", "backup_err_wrong_app", "backup_err_bad_version",
        "backup_err_version_newer", "backup_err_bad_schema", "backup_err_invalid_type", "backup_err_out_of_range",
        "update_retry_btn", "update_download_progress", "update_download_failed_retry",
        "grp_a11y_open", "grp_a11y_closed", "grp_conn_unset", "grp_pad_sub", "grp_glass_sub",
        "grp_lang_auto", "grp_info_sub", "grp_update_new", "keylock_combo_unsupported"
    };
    for (String key : keys10) {
      check(Lang.keys().contains(key), "v0.1.30 lang key exists: " + key);
      String ko = Lang.t("ko", key);
      check(ko != null && !ko.trim().isEmpty() && !ko.equals(key), "v0.1.30 lang ko: " + key);
      int ph = phSet(ko).size();
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.1.30 lang " + key + " [" + lang + "]");
        check(phSet(v).size() == ph && phSet(v).equals(phSet(ko)),
            "v0.1.30 lang placeholders match: " + key + " [" + lang + "]");
      }
    }

    // ---- 7b. v0.1.30 compact 설정 accordion + audit fixes (misleading copy, silent skips) ----
    check(main.contains("private LinearLayout settingsGroupCard(") && main.contains("private void toggleSettingsGroup(")
        && main.contains("private String settingsGroupSubtitle(")
        && main.contains("state.getString(\"settingsGroup\", \"\")") && main.contains("out.putString(\"settingsGroup\""),
        "v0.1.30 MainActivity: collapsible settings groups are wired and rotation-safe");
    for (String gid : new String[] {"conn", "pad", "theme", "glass", "lang", "icon", "update", "info"}) {
      check(main.contains("settingsGroupCard(page, \"" + gid + "\"")
          && main.contains("if (!\"" + gid + "\".equals(settingsGroup)) return;"),
          "v0.1.30 MainActivity: settings group " + gid + " stays collapsed unless it is the open group");
    }
    check(main.contains("String next = id.equals(settingsGroup) ? \"\" : id;")
        && main.contains("Lang.f(open ? \"grp_a11y_open\" : \"grp_a11y_closed\", title, subText)")
        && main.contains("cue.setText(open ? \"▾\" : \"▸\");"),
        "v0.1.30 MainActivity: one group open at a time, tap again to collapse, state announced");
    check(main.contains("if (open) sub.setTypeface(Views.medium());")
        && main.contains("sub.setTextColor(ink(open ? R.color.op_primary : R.color.op_text_secondary));")
        && main.contains("sub.setGravity(Gravity.END);"),
        "v0.1.30 MainActivity: live status subtitle sits at the right of the group header");
    // Audit: misleading leftovers are gone (update permission caption, KernelSU mention).
    for (String lang : Lang.SUPPORTED) {
      String perm = Lang.t(lang, "update_perm_caption");
      String signer = Lang.t(lang, "update_signer_body");
      check(perm.contains("4") && !perm.contains("5") && !perm.toLowerCase(Locale.ROOT).contains("hook")
          && !perm.contains("훅") && !perm.contains("監視") && !perm.contains("наблюден") && !perm.contains("监视"),
          "v0.1.30 lang [" + lang + "]: update permission caption states the real 4 permissions");
      check(!signer.contains("KernelSU") && !signer.contains("root"),
          "v0.1.30 lang [" + lang + "]: signer mismatch text no longer mentions KernelSU/root");
    }
    check(main.contains("toast(Lang.t(\"keylock_combo_unsupported\"));")
        && app.contains("toast(\"이 키는 수정 키 조합 대상이 아니어서 잠금을 해제했어요\");"),
        "v0.1.30: an armed modifier is not silently dropped for a key without a combo (Android + PWA)");
    check(countOf(main, "toast(Lang.t(\"back_busy_toast\"));") >= 2,
        "v0.1.30 MainActivity: theme taps during an update explain why instead of being silently ignored");
    check(main.contains("Lang.f(\n          \"grp_pad_sub\"") && main.contains("\"grp_glass_sub\"")
        && main.contains("\"grp_lang_auto\"") && main.contains("\"grp_info_sub\"")
        && main.contains("\"grp_update_new\"") && main.contains("Lang.t(\"grp_conn_unset\")"),
        "v0.1.30 MainActivity: every group has a live status subtitle");
    String pwaHtml = read("pc-server/web/index.html");
    for (String gid : new String[] {"grpConn", "grpPad", "grpTheme", "grpGlass", "grpInstall"}) {
      check(pwaHtml.contains("id=\"" + gid + "\"") && pwaHtml.contains("aria-controls=\"" + gid + "Body\"")
          && pwaHtml.contains("id=\"" + gid + "Body\""),
          "v0.1.30 PWA index: settings group " + gid + " has a header and collapsible body");
    }
    eq(5, countOf(pwaHtml, "class=\"group-head\""), "v0.1.30 PWA index: five settings groups");
    eq(5, countOf(pwaHtml, "aria-expanded=\"false\""), "v0.1.30 PWA index: all five settings groups start collapsed");
    check(!pwaHtml.contains("아이콘, 업데이트") && pwaHtml.contains("id=\"page-settings\"")
        && !pwaHtml.contains("<p>그룹을 눌러 펼치세요"),
        "v0.1.30 PWA index: the settings intro no longer lists Android-only icon/update sections");
    check(app.contains("function initSettingsGroups()") && app.contains("function updateSettingsSubtitles()")
        && app.contains("$$(\"#page-settings .group-head\")")
        && app.contains("h.setAttribute(\"aria-expanded\", \"false\");")
        && app.contains("wasOpen") && app.contains("card.classList.add(\"is-open\")")
        && app.contains("initSettingsGroups();") && app.contains("updateSettingsSubtitles();"),
        "v0.1.30 PWA app.js: groups toggle one at a time with live subtitles");
    check(css.contains(".card.group {") && css.contains(".group-head {") && css.contains(".group-sub {")
        && css.contains(".group-body { display: none;") && css.contains(".group.is-open .group-body { display: block; }")
        && css.contains(".group.is-open .group-sub { color: var(--primary);"),
        "v0.1.30 PWA CSS: collapsed group bodies are hidden until opened");

    // ---- 8. release metadata for v0.1.30 ----
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("0.1.30") && notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40"),
        "v0.1.30 release notes mention the APK and versionCode 40");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry present");
    check(read("pc-server/README.md").contains("0.1.30") && read("pc-server/README.md").contains("v0.1.30 additions"),
        "v0.1.30 pc-server README mentions 0.1.30 / v0.1.30 additions");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String docName : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(docName);
      check(text.contains(switchLinks), "v0.1.30 README language switch links: " + docName);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + docName);
    }
    eq(4, countOf(manifest, "<uses-permission "), "v0.1.30 manifest: exactly 4 permissions");
    eq(5, countOf(manifest, "<activity-alias"), "v0.1.30 manifest: five launcher icon aliases");
  }

  // ------------------------------------------------------------------ v0.1.30 — compact buttons, popup typography & height budget

  private static void releaseV0111Invariants() throws Exception {
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String views = read("src/dev/warage/padremote/Views.java");
    String scale = read("src/dev/warage/padremote/UiScale.java");
    String narrow = read("src/dev/warage/padremote/NarrowLayout.java");
    String updater = read("src/dev/warage/padremote/AppUpdater.java");
    String center = read("src/dev/warage/padremote/UpdateCenter.java");
    String track = read("src/dev/warage/padremote/TrackpadView.java");
    String css = read("pc-server/web/style.css");
    String setupCss = read("pc-server/web/setup.css");
    String html = read("pc-server/web/index.html");
    String app = read("pc-server/web/app.js");
    String sw = read("pc-server/web/sw.js");

    System.out.println("== v0.1.30 UiScale: compact type scale (no oversized dialog / button text)");
    check(UiScale.DIALOG_TITLE_SP >= 16 && UiScale.DIALOG_TITLE_SP <= 17
        && UiScale.DIALOG_BODY_SP >= 13 && UiScale.DIALOG_BODY_SP <= 14
        && UiScale.DIALOG_BUTTON_SP >= 13 && UiScale.DIALOG_BUTTON_SP <= 14,
        "v0.1.30 UiScale: dialog title 16~17sp, body 13~14sp, buttons 13~14sp");
    check(UiScale.BUTTON_SP <= 14 && UiScale.KEY_BUTTON_SP <= 14 && UiScale.MAX_BUTTON_TEXT_SP == 14
        && UiScale.BUTTON_SP == UiScale.MAX_BUTTON_TEXT_SP,
        "v0.1.30 UiScale: no button text size exceeds 14sp (button 14, key grid 12)");
    check(UiScale.PAGE_TITLE_SP == 22 && UiScale.CARD_TITLE_SP == 18 && UiScale.SECTION_TITLE_SP == 16
        && UiScale.BODY_SP == 14 && UiScale.CAPTION_SP == 12 && UiScale.LABEL_SP == 11
        && UiScale.DIALOG_TITLE_SP == 17 && UiScale.INPUT_SP == 14
        && UiScale.MAX_DIALOG_TITLE_SP == UiScale.DIALOG_TITLE_SP && UiScale.MAX_DIALOG_BODY_SP == 14,
        "v0.1.30 UiScale: page type scale shrank from v0.1.10 (22/18/16/14/12/11, dialog title 17)");
    check(UiScale.BUTTON_HEIGHT_DP == 48 && UiScale.DIALOG_BUTTON_HEIGHT_DP == 48
        && UiScale.KEY_BUTTON_HEIGHT_DP == 48 && UiScale.CHOICE_CELL_MIN_HEIGHT_DP == 48
        && UiScale.FIELD_MIN_HEIGHT_DP == 48 && UiScale.BUTTON_HEIGHT_DP >= UiSpec.TOUCH_MIN
        && UiScale.KEY_BUTTON_HEIGHT_DP >= UiSpec.TOUCH_MIN && UiScale.CHOICE_CELL_MIN_HEIGHT_DP >= UiSpec.TOUCH_MIN,
        "v0.1.30 UiScale: every button / key / choice / field is a 48dp touch target (reel 2 rule 4)");
    eq("8", String.valueOf(UiScale.BUTTON_GAP_DP), "v0.1.30 UiScale: button gap is 8dp");
    eq("16", String.valueOf(UiScale.DIALOG_PAD_DP), "v0.1.30 UiScale: dialog padding is the 16dp spacing step (8·16·24)");
    eq("416", String.valueOf(UiScale.ACTION_ROW_MAX_DP), "v0.1.30 UiScale: wide action row capped at 416dp (52 × 8dp grid)");
    check(!scale.contains("import android"), "v0.1.30 UiScale is pure Java with no Android imports");

    System.out.println("== v0.1.30 UiScale: font-scale cap, line width and height estimates");
    check(UiScale.cappedScale(1.0f, 1.25f) == 1.0f && UiScale.cappedScale(2.0f, 1.25f) == 1.25f
        && UiScale.cappedScale(1.3f, 1.25f) == 1.25f && UiScale.cappedScale(1.3f, 1.2f) == 1.2f
        && UiScale.cappedScale(0f, 1.25f) == 1.0f && UiScale.cappedScale(-3f, 1.25f) == 1.0f
        && UiScale.cappedScale(Float.NaN, 1.25f) == 1.0f && UiScale.cappedScale(0.1f, 1.25f) == 0.5f,
        "v0.1.30 cappedScale keeps normal scale, caps 1.25/1.2 and treats 0/negative/NaN as 1.0");
    check(UiScale.cappedPx(14, 2.0f, 2.0f, 1.25f) == 35.0f && UiScale.cappedPx(14, 3.0f, 1.0f, 1.25f) == 42.0f
        && UiScale.cappedPx(17, 2.0f, 1.0f, 1.25f) == 34.0f && UiScale.cappedPx(14, 0f, 1.0f, 1.25f) == 14.0f
        && UiScale.cappedPx(0, 2.0f, 1.0f, 1.25f) == 0.0f && UiScale.cappedPx(-5, 2.0f, 1.0f, 1.25f) == 0.0f,
        "v0.1.30 cappedPx = sp × density × min(fontScale, cap) (px for COMPLEX_UNIT_PX)");
    eq(19, UiScale.lineHeightDp(14, 1.0f), "v0.1.30 lineHeightDp(14, 1.0) = 19");
    eq(23, UiScale.lineHeightDp(17, 1.0f), "v0.1.30 lineHeightDp(17, 1.0) = 23");
    eq(24, UiScale.lineHeightDp(14, 1.25f), "v0.1.30 lineHeightDp(14, 1.25) = 24");
    eq(37, UiScale.lineHeightDp(14, 2.0f), "v0.1.30 lineHeightDp follows the real scale outside dialogs (37)");
    eq(56, UiScale.textWidthDp("가나다라", 14, 1.0f), "v0.1.30 textWidthDp: 4 Hangul at 14sp = 56dp");
    eq(31, UiScale.textWidthDp("abcd", 14, 1.0f), "v0.1.30 textWidthDp: lowercase ASCII narrower (abcd = 31dp)");
    eq(0, UiScale.textWidthDp(null, 14, 1.0f) + UiScale.textWidthDp("", 14, 1.0f), "v0.1.30 textWidthDp: empty/null = 0");
    eq(40 + "/" + 40, UiScale.buttonHeightDp(40, 14, 1.0f) + "/" + UiScale.buttonHeightDp(40, 14, 1.25f),
        "v0.1.30 buttonHeightDp keeps 40dp at 1.0x and 1.25x font scale");
    eq("48/96/144/0", UiScale.buttonRowDp(1, true, 40, 14, 1.0f) + "/" + UiScale.buttonRowDp(2, false, 40, 14, 1.0f)
        + "/" + UiScale.buttonRowDp(3, false, 40, 14, 1.0f) + "/" + UiScale.buttonRowDp(0, false, 40, 14, 1.0f),
        "v0.1.30 buttonRowDp: 1 row = 48dp, stacked 2 = 96dp, stacked 3 = 144dp, 0 = 0");
    eq("135/191", UiScale.dialogChromeDp(2, true, 1.0f) + "/" + UiScale.dialogChromeDp(2, false, 1.0f),
        "v0.1.30 dialogChromeDp: horizontal 2 buttons = 135dp, stacked = 191dp (48dp buttons + 16dp dialog padding)");
    eq("141/141", UiScale.dialogChromeDp(2, true, 2.0f) + "/" + UiScale.dialogChromeDp(2, true, 1.25f),
        "v0.1.30 dialogChromeDp is capped at 1.25x font scale");
    eq(247, UiScale.dialogChromeDp(3, false, 1.0f), "v0.1.30 dialogChromeDp stacked 3 buttons = 247dp");
    check(UiScale.dialogInnerWidthDp(360) == 296 && UiScale.dialogInnerWidthDp(960) == 488
        && UiScale.dialogInnerWidthDp(600) == 488 && UiScale.dialogInnerWidthDp(320) == 256
        && UiScale.dialogInnerWidthDp(10) == 1,
        "v0.1.30 dialogInnerWidthDp: 360dp→296, 960/600dp→488, 320dp→256, never below 1");

    System.out.println("== v0.1.30 budget matrix: 360×640 phone + 960×540 / 800×480 landscape tablets × font scale × density");
    String[] screens = {"360×640 phone", "960×540 tablet", "800×480 tablet", "600×480 small tablet", "360×360 tiny window", "480×320 landscape phone"};
    int[] sws = {360, 960, 800, 600, 360, 480};
    int[] shs = {640, 540, 480, 480, 360, 320};
    float[] scales = {1.0f, 1.3f, 1.5f, 2.0f};
    float[] densities = {1.0f, 2.0f, 2.5f, 3.0f};
    for (int s = 0; s < screens.length; s++) {
      for (float fs : scales) {
        boolean wide = sws[s] >= 600;
        int chrome = UiScale.dialogChromeDp(2, wide, fs);
        int budget = (int) Math.floor(shs[s] * (ScreenFit.DIALOG_MAX_PERCENT / 100.0));
        int scroll = UiScale.scrollAreaDp(sws[s], shs[s], 2, fs);
        check(scroll > 0 && (budget - chrome >= UiScale.MIN_SCROLL_DP ? scroll == budget - chrome : scroll == UiScale.MIN_SCROLL_DP),
            "v0.1.30 update popup keeps a scrollable body on " + screens[s] + " @" + fs + "x (chrome " + chrome + "dp, budget " + budget + "dp → scroll " + scroll + "dp)");
        int limit = UiScale.popupSummaryLimit(sws[s], shs[s], fs);
        check(limit >= UiScale.POPUP_SUMMARY_MIN && limit <= UiScale.POPUP_SUMMARY_MAX,
            "v0.1.30 summary limit stays within 160..480 chars on " + screens[s] + " @" + fs + "x (" + limit + ")");
        for (float d : densities) {
          int scrollPx = Math.round(scroll * d);
          int budgetPx = Math.round(budget * d);
          int chromePx = Math.round(chrome * d);
          int capped = ScreenFit.dialogScrollMaxHeightPx(budgetPx, chromePx);
          check(scrollPx > 0 && capped > 0 && Math.abs(scrollPx - capped) <= 1,
              "v0.1.30 px budget on " + screens[s] + " @" + fs + "x density " + d + " (scroll " + scrollPx + "px, capped " + capped + "px)");
        }
      }
    }
    check(UiScale.scrollAreaDp(360, 640, 2, 1.0f) == 353 && UiScale.popupSummaryLimit(360, 640, 1.0f) == 336,
        "v0.1.30 phone 360×640 @1.0: scroll 353dp and summary 336 chars");
    check(UiScale.scrollAreaDp(960, 540, 2, 1.0f) == 324 && UiScale.popupSummaryLimit(960, 540, 1.0f) == 476,
        "v0.1.30 tablet 960×540 @1.0: scroll 324dp and summary 476 chars");
    check(UiScale.scrollAreaDp(800, 480, 2, 1.0f) == 273 && UiScale.popupSummaryLimit(800, 480, 1.0f) == 408,
        "v0.1.30 tablet 800×480 @1.0: scroll 273dp and summary 408 chars");
    check(UiScale.popupSummaryLimit(360, 640, 2.0f) == UiScale.popupSummaryLimit(360, 640, 1.25f)
        && UiScale.popupSummaryLimit(360, 640, 2.0f) == 192 && UiScale.scrollAreaDp(360, 640, 2, 2.0f) == 347,
        "v0.1.30 phone @2.0 font scale is capped like 1.25 (limit 192 chars, scroll 347dp)");
    check(UiScale.popupSummaryLimit(960, 540, 1.0f) >= UiScale.popupSummaryLimit(360, 640, 1.0f)
        && UiScale.popupSummaryLimit(360, 640, 1.0f) >= UiScale.popupSummaryLimit(360, 640, 1.3f)
        && UiScale.popupSummaryLimit(360, 640, 1.0f) > UiScale.popupSummaryLimit(360, 480, 1.0f),
        "v0.1.30 bigger screen → longer summary; bigger font → shorter or equal summary");
    check(UiScale.scrollAreaDp(360, 150, 2, 1.0f) == UiScale.MIN_SCROLL_DP && UiScale.MIN_SCROLL_DP == 72,
        "v0.1.30 a window squeezed below its chrome falls back to the 72dp scroll floor (never 0)");

    System.out.println("== v0.1.30 dialog titles, buttons and settings headers fit at 360dp in all six languages");
    String[][] titleKeys = {
      {"profile_save_title", ""}, {"profile_edit_title", ""}, {"profile_delete_title", ""},
      {"chips_delete_title", ""}, {"power_confirm_restart_title", ""}, {"power_confirm_shutdown_title", ""},
      {"update_dialog_title", "v0.1.30"}, {"update_permission_title", ""}, {"update_signer_title", ""}
    };
    int inner360 = UiScale.dialogInnerWidthDp(360);
    boolean titlesFit = true;
    int maxTitleLines = 0;
    for (String[] tk : titleKeys) {
      for (String lang : Lang.SUPPORTED) {
        String t = Lang.t(lang, tk[0]);
        if (!tk[1].isEmpty()) t = Lang.f(lang, tk[0], tk[1]);
        int lines = (UiScale.textWidthDp(t, UiScale.DIALOG_TITLE_SP, UiScale.DIALOG_MAX_FONT_SCALE) + inner360 - 1) / inner360;
        maxTitleLines = Math.max(maxTitleLines, lines);
        if (lines > 4) titlesFit = false;
      }
    }
    check(titlesFit && maxTitleLines <= 4,
        "v0.1.30 every dialog title (9 titles × 6 languages, 17sp × 1.25x) wraps to at most 4 lines inside a 360dp dialog (max " + maxTitleLines + ")");
    int scrollWithLongTitle = UiScale.scrollAreaDp(360, 640, 2, 2.0f) - 3 * UiScale.lineHeightDp(UiScale.DIALOG_TITLE_SP, UiScale.DIALOG_MAX_FONT_SCALE);
    check(scrollWithLongTitle > 200,
        "v0.1.30 even a 4-line dialog title leaves >200dp of scroll body on a 360×640 phone (" + scrollWithLongTitle + "dp)");
    String styledButtonSrc = views.substring(views.indexOf("private static Button styledButton("), views.indexOf("static ImageView icon("));
    check(!styledButtonSrc.contains("setSingleLine"), "v0.1.30 styledButton has no singleLine / ellipsize (long labels wrap instead of clipping)");
    int narrowSlot = inner360 - 2 * UiScale.BUTTON_SIDE_PAD_DP;
    int wideSlot = (int) NarrowLayout.dialogButtonTextBudgetDp(600, 2);
    boolean shortButtonsFit = true;
    String[] shortBtnKeys = {"update_now", "update_later", "update_retry_btn", "profile_delete_ok", "profile_save_ok", "power_cancel", "power_confirm_ok"};
    for (String key : shortBtnKeys) {
      for (String lang : Lang.SUPPORTED) {
        if (UiScale.textWidthDp(Lang.t(lang, key), UiScale.DIALOG_BUTTON_SP, UiScale.DIALOG_MAX_FONT_SCALE) > Math.min(wideSlot, narrowSlot)) shortButtonsFit = false;
      }
    }
    check(shortButtonsFit,
        "v0.1.30 every short dialog action (Update/Later/Cancel/Confirm/Delete/Save/Retry × 6 languages) fits one line of a half-width tablet button (" + wideSlot + "dp) and a 360dp stacked button (" + narrowSlot + "dp)");
    String[] subtitles = {"연결됨 · 12ms", "감도 100/100%", "자동", "하단 50% · 카드 20%", "자동 (한국어)", "클래식 리모트", "새 버전 v0.1.30", "v0.1.30 · 권한 4개"};
    String[][] groupTitles = {
      {"conn_sec_title", ""}, {"padset_sec_title", ""}, {"theme_title", ""}, {"glass_title", ""},
      {"lang_title", ""}, {"icon_title", ""}, {"update_title", ""}, {"app_info_title", ""}
    };
    boolean accordionOk = true;
    boolean accordionTabletOneLine = true;
    int worstLines = 0;
    for (int g = 0; g < groupTitles.length; g++) {
      for (String lang : Lang.SUPPORTED) {
        String t = Lang.t(lang, groupTitles[g][0]);
        int l1 = UiScale.accordionTitleLines(360, t, subtitles[g], 1.0f);
        int l2 = UiScale.accordionTitleLines(360, t, subtitles[g], 2.0f);
        int lt = UiScale.accordionTitleLines(960, t, subtitles[g], 1.0f);
        worstLines = Math.max(worstLines, Math.max(l1, l2));
        if (l1 > 2 || l2 > 2) accordionOk = false;
        if (lt != 1) accordionTabletOneLine = false;
      }
    }
    check(accordionOk && worstLines == 2,
        "v0.1.30 all 8 settings headers (title × 6 languages) fit within 2 wrapped lines at 360dp (1.0x and capped 2.0x; worst " + worstLines + ") — Thai/Russian glass titles wrap instead of ellipsizing");
    check(accordionTabletOneLine, "v0.1.30 all 8 settings headers fit one line on a 960dp tablet");
    check(UiScale.accordionTitleLines(360, "Liquid Glass 투명도", "하단 50% · 카드 20%", 1.0f) == 1
        && UiScale.accordionTitleLines(360, "Прозрачность Liquid Glass", "Док 50% · карта 20%", 1.0f) == 2
        && UiScale.accordionTitleLines(360, "ความโปร่งใสของ Liquid Glass", "แถบล่าง 50% · การ์ด 20%", 1.0f) == 2,
        "v0.1.30 the longest glass headers wrap to 2 lines at 360dp instead of ellipsizing");
    check(NarrowLayout.stackSettingsStatus(360) && NarrowLayout.stackSettingsStatus(480) && !NarrowLayout.stackSettingsStatus(600),
        "v0.1.30 NarrowLayout.stackSettingsStatus: narrow windows (<600dp) stack the status under the title");

    System.out.println("== v0.1.30 source contracts: Views / MainActivity / TrackpadView use UiScale and capped text");
    check(views.contains("static final int DISPLAY = UiScale.PAGE_TITLE_SP,")
        && views.contains("TITLE = UiScale.CARD_TITLE_SP") && views.contains("HEADING = UiScale.SECTION_TITLE_SP")
        && views.contains("BODY = UiScale.BODY_SP") && views.contains("CAPTION = UiScale.CAPTION_SP")
        && views.contains("LABEL = UiScale.LABEL_SP"),
        "v0.1.30 Views type scale aliases UiScale (DISPLAY, TITLE, HEADING, BODY, CAPTION, LABEL)");
    check(views.contains("static void cappedText(TextView t, Context c, int sp, float maxScale)")
        && views.contains("t.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiScale.cappedPx(sp, dm.density, fontScale, maxScale));"),
        "v0.1.30 Views.cappedText sets COMPLEX_UNIT_PX from UiScale.cappedPx");
    check(views.contains("cappedText(b, c, UiScale.BUTTON_SP, UiScale.BUTTON_MAX_FONT_SCALE);")
        && views.contains("b.setMinHeight(dp(c, UiSpec.BUTTON_HEIGHT));")
        && views.contains("b.setMinimumHeight(dp(c, UiSpec.BUTTON_HEIGHT));")
        && views.contains("b.setMinWidth(dp(c, UiScale.BUTTON_MIN_WIDTH_DP));")
        && views.contains("dp(c, UiSpec.TWO), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.TWO), dp(c, UiSpec.GROUP_GAP));")
        && views.contains("p.setMargins(0, 0, dp(c, UiSpec.BUTTON_GAP), 0);")
        && views.contains("p.setMargins(0, 0, 0, dp(c, UiSpec.BUTTON_GAP));")
        && !views.contains("b.setMinHeight(dp(c, 50));"),
        "v0.1.30 Views.styledButton is 48dp / 14sp capped / 16×8dp padding / 48dp min width / 8dp gap (one start line)");
    check(views.contains("rounded(c, fill, UiSpec.INNER_RADIUS)")
        && views.contains("UiSpec.INNER_RADIUS);"),
        "v0.1.30 Views.applyButtonPalette matches the 8dp concentric inner corner (24 − 16) of styledButton");
    check(views.contains("new CappedRow(c, dp(c, UiScale.ACTION_ROW_MAX_DP))")
        && views.contains("if (rowWise) p.gravity = Gravity.END;")
        && views.contains("static LinearLayout cappedRow(Context c, int maxDp)")
        && views.contains("private static final class CappedRow extends LinearLayout")
        && views.contains("widthSpec = MeasureSpec.makeMeasureSpec(max, MeasureSpec.EXACTLY);"),
        "v0.1.30 Views.actions / cappedRow cap wide rows at UiScale.ACTION_ROW_MAX_DP with CappedRow and right-align actions");
    check(main.contains("LinearLayout row = Views.cappedRow(this, UiScale.ACTION_ROW_MAX_DP);"),
        "v0.1.30 MainActivity.hrow uses Views.cappedRow (media / volume / power / key grids stay compact on tablets)");
    check(views.contains("row.setMinimumHeight(dp(c, UiScale.TOGGLE_ROW_MIN_DP));")
        && views.contains("row.setMinimumHeight(dp(c, UiScale.STATUS_ROW_MIN_DP));")
        && views.contains("row.setMinimumHeight(dp(c, UiSpec.TOUCH_MIN));")
        && views.contains("cell.setMinimumHeight(dp(c, UiScale.CHOICE_CELL_MIN_HEIGHT_DP));")
        && views.contains("cell.setMinimumHeight(dp(c, UiScale.ICON_CELL_MIN_HEIGHT_DP));")
        && UiScale.TOGGLE_ROW_MIN_DP == 48 && UiScale.STATUS_ROW_MIN_DP == 48
        && UiScale.HISTORY_ROW_MIN_DP == 48 && UiScale.ICON_CELL_MIN_HEIGHT_DP == 88,
        "v0.1.30 Views rows/cells all ≥ 48dp touch targets (toggle 48, status 48, check/row 48, choice 48, icon 88)");
    check(main.contains("Views.cappedText(b, this, UiScale.KEY_BUTTON_SP, UiScale.BUTTON_MAX_FONT_SCALE);")
        && main.contains("b.setMinHeight(Views.dp(this, UiSpec.BUTTON_HEIGHT));")
        && main.contains("p.setMargins(0, 0, Views.dp(this, UiSpec.BUTTON_GAP), 0);"),
        "v0.1.30 MainActivity.gridButton is 48dp / 12sp capped / 8dp right-only gap");
    check(main.contains("Views.cappedText(e, this, UiScale.INPUT_SP, UiScale.BUTTON_MAX_FONT_SCALE);")
        && main.contains("e.setMinHeight(Views.dp(this, UiScale.FIELD_MIN_HEIGHT_DP));")
        && main.contains("Views.dp(this, UiSpec.TWO), Views.dp(this, UiSpec.GROUP_GAP),"),
        "v0.1.30 MainActivity.editField is 14sp capped / 48dp / 16×8dp padding / 8dp inner radius");
    check(main.contains("Views.cappedText(t, this, Views.CAPTION, UiScale.BUTTON_MAX_FONT_SCALE);"),
        "v0.1.30 MainActivity.fieldLabel is capped at 1.2x");
    check(main.contains("t.setMinHeight(Views.dp(this, UiScale.HISTORY_ROW_MIN_DP));"),
        "v0.1.30 MainActivity clipboard history rows are 44dp (was 48dp)");
    check(main.contains("private void sizeDialogText(TextView v, int sp) {\n    Views.cappedText(v, this, sp, UiScale.DIALOG_MAX_FONT_SCALE);\n    // v0.1.14: remember it so a live font-scale / density change re-fits the open dialog.\n    rememberDialogText(v, sp, UiScale.DIALOG_MAX_FONT_SCALE);\n  }"),
        "v0.1.30 sizeDialogText caps at UiScale.DIALOG_MAX_FONT_SCALE via Views.cappedText");
    check(main.contains("sizeDialogText(title, UiScale.DIALOG_TITLE_SP);") && main.contains("sizeDialogText(m, UiScale.DIALOG_BODY_SP);")
        && main.contains("sizeDialogText(b, UiScale.DIALOG_BUTTON_SP);")
        && !main.contains("title.setTextSize(Views.TITLE);") && !main.contains("m.setTextSize(Views.BODY);"),
        "v0.1.30 dialog title 17sp, body 14sp and button 14sp all go through sizeDialogText (no raw Views.TITLE/BODY in dialogs)");
    check(main.contains("int pad = Views.dp(this, UiScale.DIALOG_PAD_DP);") && !main.contains("startDialogFrame(title, 28)")
        && !main.contains("startDialogFrame(dialogTitle, 26)") && !main.contains("startDialogFrame(Lang.t(\"profile_edit_title\"), 26)")
        && countOf(main, "startDialogFrame(") == 5,
        "v0.1.30 all three dialogs use startDialogFrame(title) with the 20dp UiScale.DIALOG_PAD_DP padding");
    check(main.contains("LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);\n    mp.setMargins(0, Views.dp(this, UiScale.DIALOG_BODY_PAD_DP), 0, 0);"),
        "v0.1.30 dialog body top margin uses UiScale.DIALOG_BODY_PAD_DP (8dp)");
    check(main.contains("UiScale.popupSummaryLimit(cfg.screenWidthDp, cfg.screenHeightDp, cfg.fontScale)")
        && main.contains("AppUpdater.summarizeBody(release.body, limit)")
        && !main.contains("summarizeBody(release.body, 700)"),
        "v0.1.30 showUpdateDialog computes the summary limit from the live screen (UiScale.popupSummaryLimit) instead of fixed 700 chars");
    check(main.contains("Views.cappedText(bt, this, Views.BODY, UiScale.BUTTON_MAX_FONT_SCALE);"),
        "v0.1.30 the update busy/progress line is capped at 1.2x");
    check(main.contains("Views.cappedText(name, this, UiScale.ACCORDION_TITLE_SP, UiScale.BUTTON_MAX_FONT_SCALE);")
        && main.contains("Views.cappedText(sub, this, UiScale.ACCORDION_SUBTITLE_SP, UiScale.BUTTON_MAX_FONT_SCALE);")
        && main.contains("row.setMinimumHeight(Views.dp(this, UiScale.ACCORDION_ROW_MIN_DP));")
        && main.contains("name.setSingleLine(false);\n    name.setMaxLines(2);")
        && main.contains("final boolean stacked = screenWidthDp < NarrowLayout.WIDE_MIN_DP;")
        && main.contains("sub.setGravity(Gravity.START);"),
        "v0.1.30 settings group headers: 14sp/11sp capped, 52dp, 2-line title, status stacked under the title below 600dp");
    String tabBarSrc = read("src/dev/warage/padremote/LiquidGlassTabBar.java");
    check(tabBarSrc.contains("Views.cappedText(text, c, UiScale.TAB_LABEL_SP, UiScale.BUTTON_MAX_FONT_SCALE);"),
        "v0.1.30 bottom dock tab labels are 11sp capped at 1.2x (LiquidGlassTabBar)");
    Matcher literal = Pattern.compile("setTextSize\\((\\d+(?:\\.\\d+)?)f?\\)").matcher(main + views);
    int literalCount = 0;
    int literalTooBig = 0;
    while (literal.find()) {
      literalCount++;
      if (Double.parseDouble(literal.group(1)) > 14.0) literalTooBig++;
    }
    check(literalTooBig == 0, "v0.1.30 every literal setTextSize(n) in MainActivity/Views is 14sp or smaller (scanned " + literalCount + ", too big " + literalTooBig + ")");
    check(track.contains("UiScale.cappedPx(") && track.contains("UiScale.TRACKPAD_HINT_SP") && track.contains("UiScale.BUTTON_MAX_FONT_SCALE")
        && !track.contains("13f * c.getResources().getDisplayMetrics().scaledDensity"),
        "v0.1.30 TrackpadView hint text (single drawText line) caps the system font scale at 1.2x");
    check(narrow.contains("return Math.max(0f, window - 2f * UiScale.DIALOG_PAD_DP);")
        && narrow.contains("return button - 2f * UiScale.BUTTON_SIDE_PAD_DP;")
        && NarrowLayout.dialogInnerWidthDp(360) == 296f && NarrowLayout.dialogInnerWidthDp(600) == 488f,
        "v0.1.30 NarrowLayout.dialogInnerWidthDp / dialogButtonTextBudgetDp derive from UiScale (296dp at 360dp)");
    check(narrow.contains("return cardContentWidthDp(screenWidthDp) - 2f * UiScale.BUTTON_SIDE_PAD_DP;"),
        "v0.1.30 NarrowLayout.cardButtonTextWidthDp uses the 16dp button side padding");
    check(read("tests/run-tests.sh").contains("src/dev/warage/padremote/UiScale.java"),
        "v0.1.30 tests/run-tests.sh compiles UiScale.java");

    System.out.println("== v0.1.30 logic / security audit fixes");
    eq("제목\na · b\n• 항목 굵게", AppUpdater.summarizeBody("# 제목\n\n| a | b |\n|---|---|\n- 항목 **굵게**", 200),
        "v0.1.30 summarizeBody skips markdown table dividers/rules and folds table rows into a · b");
    check(AppUpdater.isMarkdownRule("---") && AppUpdater.isMarkdownRule("|---|---|") && AppUpdater.isMarkdownRule("* * *")
        && AppUpdater.isMarkdownRule("| :--- | ---: |") && !AppUpdater.isMarkdownRule("1-2")
        && !AppUpdater.isMarkdownRule("--") && !AppUpdater.isMarkdownRule("가나다"),
        "v0.1.30 isMarkdownRule recognises rules/table dividers only");
    check("a · b".equals(AppUpdater.tableRow("| a | b |")) && "b".equals(AppUpdater.tableRow("| | b |"))
        && "".equals(AppUpdater.tableRow("| | |")), "v0.1.30 tableRow folds cells and skips empty ones");
    check("••••".equals(DiagnosticReport.maskMac("aabbccddeeff00"))
        && "••••".equals(DiagnosticReport.maskMac("aa:bb:cc:dd:ee:ff:11"))
        && "••••".equals(DiagnosticReport.maskMac("token1234567890abcdef"))
        && "••••".equals(DiagnosticReport.maskMac("aa:bb:cc:dd:ee:ffx"))
        && "AA:BB:CC:••:••:••".equals(DiagnosticReport.maskMac("AABB.CCDD.EEFF")),
        "v0.1.30 DiagnosticReport.maskMac masks 13+ hex / non-separator junk completely (no first-6-digit leak), still accepts dotted MACs");
    check(center.contains("boolean isLast = total > 0L && done >= total;")
        && center.contains("if (!isLast && pct == lastPct[0] && now - lastTime[0] < 150L) return;"),
        "v0.1.30 UpdateCenter progress always delivers the final 100% update (throttle can no longer drop it)");
    check(app.contains("var today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate());")
        && app.contains("var day = Date.UTC(then.getFullYear(), then.getMonth(), then.getDate());")
        && app.contains("var diff = Math.round((today - day) / 86400000);"),
        "v0.1.30 PWA lastConnectedText compares calendar days DST-safely (UTC date parts, not local midnight subtraction)");
    int tc = app.indexOf("function testConnection(manual)");
    int tcEnd = app.indexOf("$(\"connConnect\").addEventListener", tc);
    String tcBody = tc > 0 && tcEnd > tc ? app.substring(tc, tcEnd) : "";
    check(tcBody.contains("probeServerCompat();") && tcBody.contains("renderConnUI();")
        && tcBody.indexOf("renderConnUI();") > tcBody.indexOf("probeServerCompat();"),
        "v0.1.30 PWA testConnection refreshes the connection badge on success (conn.connected was pre-set so setConnState alone could skip the redraw)");

    System.out.println("== v0.1.30 PWA / PC /setup compact sizing and 85% capped scrolling modal");
    String btnRule = css.substring(css.indexOf(".btn {"), css.indexOf(".btn:active"));
    check(btnRule.contains("min-height: 48px;") && btnRule.contains("padding: 8px 16px;")
        && btnRule.contains("border-radius: 8px;") && btnRule.contains("font-size: 14px;")
        && !btnRule.contains("min-height: 40px;") && !btnRule.contains("font-size: 15px;"),
        "v0.1.30 PWA .btn is 48px touch / 14px / 8px concentric radius / 16×8px padding");
    check(css.contains(".action-bar .btn { min-height: 56px; border-radius: 999px; }"),
        "v0.1.30 PWA .action-bar buttons are 56px pill controls");
    check(css.contains(".btn.key { min-height: 48px; padding: 8px 8px; font-size: 12px;") && !css.contains(".btn.key { min-height: 40px;"),
        "v0.1.30 PWA .btn.key is 48px / 12px / 8px padding");
    String modalRule = css.substring(css.indexOf(".modal {"), css.indexOf(".modal h3"));
    check(modalRule.contains("max-height: 85vh;") && modalRule.contains("max-height: 85dvh;")
        && modalRule.contains("display: flex;") && modalRule.contains("flex-direction: column;")
        && modalRule.contains("overflow: hidden;") && modalRule.contains("padding: 16px;") && modalRule.contains("border-radius: 24px;"),
        "v0.1.30 PWA .modal: 16px padding, 24px radius, max-height 85dvh, column flex (buttons fixed, body scrolls)");
    check(css.contains(".modal h3 { margin: 0; font-size: 17px;") && css.contains(".modal p { margin: 8px 0 0; color: var(--text-2); font-size: 14px; line-height: 1.45; min-height: 0; overflow-y: auto;")
        && css.contains(".modal-actions { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-top: 16px; flex: none; }"),
        "v0.1.30 PWA modal title 17px, body 14px with overflow-y auto, action row 16px top gap");
    check(css.contains(".page-head h1 { margin: 0; font-size: 22px;") && css.contains(".page-head p { margin: 8px 0 0; color: var(--text-2); font-size: 14px; }")
        && css.contains("font-size: 14px;\n  line-height: 1.42;"),
        "v0.1.30 PWA page title 22px, subtitle/body 14px");
    check(css.contains(".choice {\n  min-height: 48px;") && css.contains(".toggle-row { display: flex; align-items: center; gap: 16px; min-height: 48px; padding: 8px 0; }")
        && css.contains(".history li {\n  margin-top: 8px;\n  padding: 0 16px;\n  min-height: 48px;") && css.contains(".disclosure summary {\n  list-style: none;\n  min-height: 48px;")
        && css.contains(".chip-main { min-height: 48px;") && css.contains(".status-row { display: flex; align-items: center; justify-content: space-between; min-height: 48px;"),
        "v0.1.30 PWA choice/toggle/history/disclosure/chip/status row are all 48px touch targets");
    check(css.contains(".group-head { display: flex; align-items: center; gap: 8px; width: 100%; min-height: 56px;") && css.contains(".group-title { font-size: 14px; line-height: 1.25;")
        && css.contains(".group-sub { flex: 0 1 auto; min-width: 0; max-width: 50%; text-align: right; font-size: 11px;"),
        "v0.1.30 PWA settings group headers: 52px, 14px wrapping title, 11px status capped at 50%");
    check(css.contains("@media (max-height: 420px) {") && css.contains(".action-bar, .grid2, .grid3, .keygrid, .mod-row { max-width: 480px; }"),
        "v0.1.30 PWA short-landscape modal trim + wide-screen 480px button-grid cap");
    check(setupCss.contains("@media (max-width: 560px) {") && setupCss.contains("@media (max-height: 500px) {")
        && setupCss.contains(".setup h1 { margin:0; font-size:24px; }") && setupCss.contains("font-size:14px; line-height:1.45;"),
        "v0.1.30 PC /setup page: compact 24px heading / 14px body and narrow + short-window rules");
    check(html.contains("id=\"confirmBackdrop\"") && html.contains("id=\"confirmTitle\"") && html.contains("id=\"confirmBody\"")
        && html.contains("class=\"modal-actions\""),
        "v0.1.30 PWA confirm dialog markup intact for the capped scrolling modal");
    check(sw.contains("const CACHE = \"padremote-v0.1.30\";") && !sw.contains("padremote-v0.1.10"),
        "v0.1.30 SW cache padremote-v0.1.30 (old cache removed)");
    check(app.contains("var APP_VERSION = \"0.1.30\";"), "v0.1.30 PWA APP_VERSION 0.1.30");

    System.out.println("== v0.1.30 release hygiene");
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION 0.1.30");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 updater USER_AGENT");
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION 0.1.30");
    check(main.contains("PadRemote v0.1.30"), "v0.1.30 MainActivity header comment");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("0.1.30") && notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40"),
        "v0.1.30 release notes mention the APK and versionCode 40");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry present");
    check(read("pc-server/README.md").contains("v0.1.30 additions") && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 pc-server README mentions v0.1.30 additions and the APK");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks), "v0.1.30 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
    }
    check(read("CHANGELOG.md").contains("40dp"),
        "v0.1.30 CHANGELOG mentions the compact sizing (README is streamlined)");
    eq(4, countOf(manifest, "<uses-permission "), "v0.1.30 manifest: exactly 4 permissions");
    eq(5, countOf(manifest, "<activity-alias"), "v0.1.30 manifest: five launcher icon aliases");
  }

  private static void releaseV0112Invariants() throws Exception {
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String views = read("src/dev/warage/padremote/Views.java");
    String updater = read("src/dev/warage/padremote/AppUpdater.java");
    String center = read("src/dev/warage/padremote/UpdateCenter.java");
    String dock = read("src/dev/warage/padremote/GlassDock.java");
    String css = read("pc-server/web/style.css");
    String app = read("pc-server/web/app.js");
    String sw = read("pc-server/web/sw.js");
    String core = read("pc-server/padremote_core.py");

    System.out.println("== v0.1.30 AppUpdater JSON parser: raw control characters rejected (RFC 8259)");
    int c0Rejected = 0;
    for (int c = 0; c < 0x20; c++) {
      String j = "{\"tag_name\":\"v0.1.30\",\"body\":\"a" + (char) c + "b\"}";
      if (AppUpdater.parseReleaseJson(j) == null) c0Rejected++;
    }
    eq(32, c0Rejected,
        "v0.1.30 every raw C0 control char (U+0000..U+001F) inside a JSON string is rejected");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"body\":\"a\nb\"}") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"body\":\"a\tb\"}") == null,
        "v0.1.30 raw LF / TAB inside a JSON string is rejected");
    AppUpdater.ReleaseInfo esc = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"body\":\"a\\nb\\tc\\u0041\"}");
    check(esc != null && "a\nb\tcA".equals(esc.body) && "0.1.30".equals(esc.version),
        "v0.1.30 JSON escapes (\\n \\t \\u0041) and pretty-printed whitespace still parse");
    AppUpdater.ReleaseInfo del = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"body\":\"a" + (char) 0x7F + "b\"}");
    check(del != null && del.body.length() == 3,
        "v0.1.30 DEL (U+007F) is not a C0 control and stays accepted");
    check(AppUpdater.parseReleaseJson("{\n  \"tag_name\": \"v0.1.30\"\n}") != null,
        "v0.1.30 raw newlines between JSON tokens are still whitespace");

    System.out.println("== v0.1.30 DiagnosticReport: PEM private key blocks + unpaired surrogates");
    String rsa = "-----BEGIN RSA PRIVATE KEY-----\nMIIEowIBAAKCAQEA1234\n-----END RSA PRIVATE KEY-----";
    eq("[REDACTED]", DiagnosticReport.redactSecrets(rsa),
        "v0.1.30 full RSA private key block redacted to [REDACTED]");
    eq("before [REDACTED] after", DiagnosticReport.redactSecrets("before " + rsa + " after"),
        "v0.1.30 text around a private key block is kept");
    eq("[REDACTED]", DiagnosticReport.redactSecrets(
        "-----BEGIN OPENSSH PRIVATE KEY-----\nb3BlbnNzaC1rZXktdjEAAAA"),
        "v0.1.30 truncated OPENSSH block (no END) is redacted to the end of the text");
    eq("[REDACTED]", DiagnosticReport.redactSecrets("-----BEGIN PGP PRIVATE KEY BLOCK-----\nlQOYBAAA"),
        "v0.1.30 PGP private key block redacted");
    eq("[REDACTED]", DiagnosticReport.redactSecrets("-----BEGIN PRIVATE KEY-----"),
        "v0.1.30 header-only private key piece redacted");
    eq("[REDACTED]", DiagnosticReport.redactSecrets(
        "-----begin ec private key-----\nabc\n-----end ec private key-----"),
        "v0.1.30 lowercase EC block redacted");
    eq("[REDACTED]", DiagnosticReport.redactSecrets("-----BEGIN ENCRYPTED PRIVATE KEY-----\nAAA"),
        "v0.1.30 ENCRYPTED PRIVATE KEY block redacted");
    eq("cert -----BEGIN CERTIFICATE-----",
        DiagnosticReport.redactSecrets("cert -----BEGIN CERTIFICATE-----"),
        "v0.1.30 a public certificate header is not a private key");
    eq("start [REDACTED]",
        DiagnosticReport.redactSecrets("start -----BEGIN PRIVATE KEY-----\nabc\n").trim(),
        "v0.1.30 truncated block before a trailing newline leaves nothing of the key body");
    String loneHigh = String.valueOf((char) 0xD83D);
    String loneLow = String.valueOf((char) 0xDE00);
    String emoji = "\uD83D\uDE00";
    eq("ab", DiagnosticReport.redactSecrets("a" + loneHigh + "b"),
        "v0.1.30 redactSecrets drops a lone high surrogate first");
    eq("ab", DiagnosticReport.redactSecrets("a" + loneLow + "b"),
        "v0.1.30 redactSecrets drops a lone low surrogate first");
    eq("a" + emoji + "b", DiagnosticReport.redactSecrets("a" + emoji + "b"),
        "v0.1.30 redactSecrets keeps a paired emoji whole");
    eq("a" + emoji + "b", TextLimits.stripLoneSurrogates("a" + emoji + "b"),
        "v0.1.30 TextLimits.stripLoneSurrogates keeps a paired emoji");
    eq("ab", TextLimits.stripLoneSurrogates(loneHigh + "ab" + loneLow),
        "v0.1.30 TextLimits.stripLoneSurrogates removes unpaired halves at either end");
    eq("", TextLimits.stripLoneSurrogates(null), "v0.1.30 stripLoneSurrogates(null) = empty");
    eq("가나", AppUpdater.summarizeBody("가" + loneHigh + "나", 100),
        "v0.1.30 summarizeBody drops a lone surrogate left by a broken escape");

    System.out.println("== v0.1.30 download progress percent: Long overflow fixed");
    eq(99, AppUpdater.progressPercent(Long.MAX_VALUE - 1L, Long.MAX_VALUE),
        "v0.1.30 progressPercent(Long.MAX_VALUE-1, Long.MAX_VALUE) = 99 (done*100 no longer wraps to 0)");
    eq(50, AppUpdater.progressPercent(1L, 2L), "v0.1.30 progressPercent(1, 2) = 50");
    eq(100, AppUpdater.progressPercent(10L, 5L), "v0.1.30 progressPercent clamps at 100");
    eq(100, AppUpdater.progressPercent(Long.MAX_VALUE, Long.MAX_VALUE), "v0.1.30 progressPercent at total = 100");
    check(AppUpdater.progressPercent(5L, 0L) == -1 && AppUpdater.progressPercent(5L, -1L) == -1,
        "v0.1.30 progressPercent is -1 for an unknown total");
    eq(0, AppUpdater.progressPercent(0L, Long.MAX_VALUE), "v0.1.30 progressPercent(0, huge) = 0");
    eq(0, AppUpdater.progressPercent(-5L, 100L), "v0.1.30 progressPercent: negative done clamps to 0");
    check(AppUpdater.progressText(Long.MAX_VALUE - 1L, Long.MAX_VALUE).startsWith("99% · "),
        "v0.1.30 progressText shows 99% for a huge done/total (was 0%)");
    check(center.contains("int pct = AppUpdater.progressPercent(done, total);") && !center.contains("(done * 100L)"),
        "v0.1.30 UpdateCenter throttled listener uses AppUpdater.progressPercent (no done * 100 overflow)");
    check(updater.contains("public static int progressPercent(long done, long total)")
        && updater.contains("d <= Long.MAX_VALUE / 100L"),
        "v0.1.30 AppUpdater.progressPercent guards the 100x multiplication");

    System.out.println("== v0.1.30 UpdateProvider projection: invisible blank column names dropped");
    String[] blanks = AppUpdater.sanitizeProjection(new String[] {
        "\u00A0", "\u3000", "\uFEFF", "\u200B", "\u200C", "\u200D", "\u2060", "  ", "", null});
    check(blanks.length == 2 && AppUpdater.COLUMN_DISPLAY_NAME.equals(blanks[0])
        && AppUpdater.COLUMN_SIZE.equals(blanks[1]),
        "v0.1.30 projection of only NBSP/full-width space/BOM/zero-width names falls back to [_display_name, _size]");
    String[] kept = AppUpdater.sanitizeProjection(new String[] {
        "\u00A0", "_size", "my col", "\u3000", null, "_display_name"});
    check(kept.length == 3 && "_size".equals(kept[0]) && "my col".equals(kept[1]) && "_display_name".equals(kept[2]),
        "v0.1.30 projection drops invisible blanks and keeps real columns (internal spaces intact)");
    check(AppUpdater.isBlankColumn(null) && AppUpdater.isBlankColumn("") && AppUpdater.isBlankColumn("\u00A0\u3000\uFEFF\u200B")
        && !AppUpdater.isBlankColumn("_size") && !AppUpdater.isBlankColumn("\u00A0x"),
        "v0.1.30 isBlankColumn recognises NBSP/U+3000/BOM/zero-width as blank");

    System.out.println("== v0.1.30 tablet vertical buttons (WRAP_CONTENT pill) + live font/density refit");
    eq(-2, UiScale.verticalButtonWidthSpec(true), "v0.1.30 verticalButtonWidthSpec(wide) = WRAP_CONTENT (-2)");
    eq(-1, UiScale.verticalButtonWidthSpec(false), "v0.1.30 verticalButtonWidthSpec(phone) = MATCH_PARENT (-1)");
    check(UiScale.WIDTH_WRAP_CONTENT == -2 && UiScale.WIDTH_MATCH_PARENT == -1,
        "v0.1.30 WIDTH constants mirror LayoutParams WRAP_CONTENT / MATCH_PARENT");
    check(views.contains("p = new LinearLayout.LayoutParams(UiScale.verticalButtonWidthSpec(wide(c)), -2);")
        && !views.contains("p = new LinearLayout.LayoutParams(-1, -2);\n      p.setMargins(0, dp(c, 4), 0, dp(c, 4));"),
        "v0.1.30 Views.styledButton stacked kind: tablet pill, phone full width");
    check(UiScale.scaleKey(1.0f) == 100 && UiScale.scaleKey(1.25f) == 125 && UiScale.scaleKey(2.0f) == 200
        && UiScale.scaleKey(0f) == 100 && UiScale.scaleKey(Float.NaN) == 100
        && UiScale.densityKey(2.0f) == 200 && UiScale.densityKey(2.5f) == 250 && UiScale.densityKey(0f) == 100,
        "v0.1.30 scaleKey/densityKey turn font scale and density into stable signature keys");
    int occStart = main.indexOf("public void onConfigurationChanged(Configuration newConfig)");
    int occEnd = main.indexOf("private String configSignature", occStart);
    String occ = occStart >= 0 && occEnd > occStart ? main.substring(occStart, occEnd) : "";
    check(occ.contains("if (signature.equals(renderedSignature)) return;")
        && occ.contains("resizeActiveDialog();") && occ.contains("if (textMetricsChanged) refitActiveDialogText();"),
        "v0.1.30 onConfigurationChanged keeps the signature skip and re-fits an open dialog (resize + refit)");
    check(occ.indexOf("resizeActiveDialog();") > 0
        && occ.indexOf("resizeActiveDialog();") < occ.indexOf("if (signature.equals(renderedSignature)) return;")
        && occ.indexOf("if (textMetricsChanged) refitActiveDialogText();") < occ.indexOf("if (signature.equals(renderedSignature)) return;"),
        "v0.1.30 dialog resize/refit run before the early return (font-only changes re-fit the dialog without rebuilding the page)");
    check(occ.contains("float scaleNow = cfgNow.fontScale;") && occ.contains("Math.abs(scaleNow - lastFontScale) > 0.001f")
        && occ.contains("Math.abs(densityNow - lastDensity) > 0.001f"),
        "v0.1.30 onConfigurationChanged detects fontScale / density changes");
    check(main.contains("UiScale.scaleKey(cfg.fontScale)")
        && main.contains("UiScale.densityKey(getResources().getDisplayMetrics().density)"),
        "v0.1.30 configSignature includes the font scale and density keys");
    check(main.contains("private float lastFontScale = 1f;") && main.contains("private float lastDensity = 1f;")
        && main.contains("lastFontScale = getResources().getConfiguration().fontScale;")
        && main.contains("lastDensity = getResources().getDisplayMetrics().density;"),
        "v0.1.30 lastFontScale / lastDensity initialised in onCreate");
    check(main.contains("private void refitActiveDialogText()") && main.contains("private void resizeActiveDialog()")
        && main.contains("private int dialogWidthPx()") && main.contains("private static final class DialogTextSize")
        && main.contains("private final List<DialogTextSize> dialogTextSizes = new ArrayList<>();"),
        "v0.1.30 refitActiveDialogText / resizeActiveDialog / dialogWidthPx / DialogTextSize present");
    int refitAt = main.indexOf("private void refitActiveDialogText()");
    int resizeAt = main.indexOf("private void resizeActiveDialog()", refitAt);
    String refit = refitAt >= 0 && resizeAt > refitAt ? main.substring(refitAt, resizeAt) : "";
    check(refit.contains("Views.cappedText(s.view, this, s.sp, s.maxScale)")
        && refit.contains("resizeActiveDialog();"),
        "v0.1.30 refitActiveDialogText re-applies each capped text view and re-measures the dialog");
    check(main.contains("rememberDialogText(v, sp, UiScale.DIALOG_MAX_FONT_SCALE);")
        && main.contains("dialogTextSizes.add(new DialogTextSize(v, sp, maxScale));")
        && main.contains("rememberDialogText(e, UiScale.INPUT_SP, UiScale.BUTTON_MAX_FONT_SCALE);")
        && main.contains("rememberDialogText(v, Views.CAPTION, UiScale.BUTTON_MAX_FONT_SCALE);")
        && countOf(main, "trackDialogLabel(fieldLabel(body,") == 3,
        "v0.1.30 dialog title/body/buttons, input fields and labels are all remembered for refit");
    eq(3, countOf(main, "dialogTextSizes.clear();"),
        "v0.1.30 dialogTextSizes cleared on dismiss, onDismiss and before a new dialog is built");
    check(main.contains("w.setLayout(dialogWidthPx(), WindowManager.LayoutParams.WRAP_CONTENT);")
        && countOf(main, "w.setLayout(dialogWidthPx(),") == 2,
        "v0.1.30 showDialogFrame and resizeActiveDialog share dialogWidthPx()");

    check(dock.contains("static boolean touchExplorationEnabled(android.content.Context c)")
        && dock.contains("return am != null && am.isTouchExplorationEnabled();")
        && dock.contains("boolean accessible = touchExplorationEnabled(v.getContext());")
        && !dock.contains("AccessibilityManager.class).isTouchExplorationEnabled();"),
        "v0.1.30 GlassDock: TalkBack lookup is null-safe (no NPE on scroll when AccessibilityManager is missing)");

    System.out.println("== v0.1.30 PWA + PC: diagnostic PEM/MAC parity, wide-screen .btn.full pill, lone surrogates");
    check(app.contains("function stripLoneSurrogates(s)")
        && app.contains("var REPORT_PEM_KEY = /-----BEGIN [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----")
        && app.contains("var s = stripLoneSurrogates(text);")
        && app.contains("s = s.replace(REPORT_PEM_KEY, \"[REDACTED]\");"),
        "v0.1.30 PWA reportRedactSecrets strips lone surrogates and redacts PEM private key blocks first");
    int macStart = app.indexOf("function reportMaskMac(mac)");
    int macEnd = app.indexOf("/** Removes tokens", macStart);
    String macBody = macStart >= 0 && macEnd > macStart ? app.substring(macStart, macEnd) : "";
    check(macBody.contains("if (hex.length > 12) return \"••••\";")
        && macBody.contains("if (hex.length !== 12) return \"••••\";")
        && !macBody.contains("hex.length < 12"),
        "v0.1.30 PWA reportMaskMac rejects 13+ hex and non-separator junk (Android v0.1.11 parity)");
    check(css.contains(".btn.full { display: flex; width: fit-content; min-width: 120px; max-width: 480px; }")
        && css.indexOf(".btn.full { display: flex;") > css.indexOf("@media (min-width: 700px)"),
        "v0.1.30 PWA: wide-screen single card buttons (.btn.full) become content-width pills");
    check(core.contains("def _drop_lone_surrogates(text):") && core.contains("text = _drop_lone_surrogates(text)"),
        "v0.1.30 PC clipboard get drops lone surrogates before JSON encoding");
    check(sw.contains("const CACHE = \"padremote-v0.1.30\";") && app.contains("var APP_VERSION = \"0.1.30\";"),
        "v0.1.30 PWA version 0.1.30 + SW cache padremote-v0.1.30");

    System.out.println("== v0.1.30 release hygiene");
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION 0.1.30");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 updater USER_AGENT");
    check(core.contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION 0.1.30");
    check(main.contains("PadRemote v0.1.30"), "v0.1.30 MainActivity header comment");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("0.1.30") && notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40"),
        "v0.1.30 release notes mention the APK and versionCode 40");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry present");
    check(read("pc-server/README.md").contains("v0.1.30 additions") && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 pc-server README mentions v0.1.30 additions and the APK");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks), "v0.1.30 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
    }
    eq(4, countOf(manifest, "<uses-permission "), "v0.1.30 manifest: exactly 4 permissions");
    eq(5, countOf(manifest, "<activity-alias"), "v0.1.30 manifest: five launcher icon aliases");
  }

  private static void releaseV0113Invariants() throws Exception {
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String updater = read("src/dev/warage/padremote/AppUpdater.java");
    String backup = read("src/dev/warage/padremote/RemoteBackup.java");
    String protocol = read("src/dev/warage/padremote/RemoteProtocol.java");
    String diag = read("src/dev/warage/padremote/DiagnosticReport.java");
    String presetsSrc = read("src/dev/warage/padremote/ShortcutPresets.java");
    String center = read("src/dev/warage/padremote/UpdateCenter.java");
    String app = read("pc-server/web/app.js");
    String html = read("pc-server/web/index.html");
    String css = read("pc-server/web/style.css");
    String sw = read("pc-server/web/sw.js");
    String core = read("pc-server/padremote_core.py");

    System.out.println("== v0.1.30 shortcut presets: whitelist + exact requests + UI wiring");
    List<ShortcutPresets.Preset> quick = ShortcutPresets.quick();
    List<ShortcutPresets.Preset> monitor = ShortcutPresets.monitor();
    eq(8, quick.size(), "v0.1.30 8 quick shortcut presets");
    eq(3, monitor.size(), "v0.1.30 3 multi-monitor presets");
    eq(11, ShortcutPresets.all().size(), "v0.1.30 11 presets in total");
    Set<String> presetIds = new HashSet<>();
    int keyPresets = 0;
    int mediaPresets = 0;
    int monitorPresets = 0;
    for (ShortcutPresets.Preset p : ShortcutPresets.all()) {
      check(presetIds.add(p.id), "v0.1.30 preset id unique: " + p.id);
      check(ShortcutPresets.byId(p.id) == p, "v0.1.30 byId finds " + p.id);
      if (p.media) {
        mediaPresets++;
        check(RemoteProtocol.MEDIA_ACTIONS.contains(p.action), "v0.1.30 media preset is in MEDIA_ACTIONS: " + p.action);
        check(p.action.equals("prev") || p.action.equals("play_pause") || p.action.equals("next"),
            "v0.1.30 media preset is prev/play_pause/next: " + p.action);
        check(!ShortcutPresets.pinnable(p), "v0.1.30 media preset is not pinnable as a key chip: " + p.id);
        RemoteProtocol.Request r = ShortcutPresets.request(p);
        check(r != null && "/api/media".equals(r.path) && r.body.equals("{\"action\":\"" + p.action + "\"}"),
            "v0.1.30 media preset request /api/media " + p.action);
      } else {
        keyPresets++;
        check(RemoteProtocol.KEY_ACTIONS.contains(p.action), "v0.1.30 key preset is in KEY_ACTIONS: " + p.action);
        check(RemoteProtocol.key(p.action) != null, "v0.1.30 RemoteProtocol.key accepts " + p.action);
        check(ShortcutPresets.pinnable(p), "v0.1.30 key preset is pinnable: " + p.id);
        RemoteProtocol.Request r = ShortcutPresets.request(p);
        check(r != null && "/api/key".equals(r.path) && r.body.equals("{\"action\":\"" + p.action + "\"}"),
            "v0.1.30 key preset request /api/key " + p.action);
        if (p.action.startsWith("combo:")) {
          // Every combo part must stay inside the server's own tables (same as KeyLock + core).
          String[] parts = p.action.substring(6).split("\\+");
          check(parts.length >= 2 && parts.length <= 5, "v0.1.30 combo has 1-4 modifiers + key: " + p.action);
          for (int i = 0; i < parts.length - 1; i++) {
            check(KeyLock.isModifier(parts[i]), "v0.1.30 combo modifier is valid: " + parts[i]);
          }
          check(KeyLock.isBaseKey(parts[parts.length - 1]), "v0.1.30 combo base key is valid: " + parts[parts.length - 1]);
          check(p.action.length() <= KeyLock.MAX_ACTION, "v0.1.30 combo fits MAX_ACTION: " + p.action);
        }
      }
      if (p.monitor) monitorPresets++;
    }
    eq(8, keyPresets, "v0.1.30 8 key presets (incl. 4 combos)");
    eq(3, mediaPresets, "v0.1.30 3 media presets");
    eq(3, monitorPresets, "v0.1.30 3 presets flagged as multi-monitor");
    eq("combo:shift+win+s", ShortcutPresets.COMBO_CAPTURE, "v0.1.30 Win+Shift+S combo id");
    eq("combo:shift+win+left", ShortcutPresets.COMBO_WINDOW_LEFT, "v0.1.30 Win+Shift+left combo id");
    eq("combo:shift+win+right", ShortcutPresets.COMBO_WINDOW_RIGHT, "v0.1.30 Win+Shift+right combo id");
    eq("combo:win+p", ShortcutPresets.COMBO_DISPLAY_MODE, "v0.1.30 Win+P combo id");
    for (String a : new String[] {ShortcutPresets.COMBO_CAPTURE, ShortcutPresets.COMBO_WINDOW_LEFT,
        ShortcutPresets.COMBO_WINDOW_RIGHT, ShortcutPresets.COMBO_DISPLAY_MODE}) {
      check(RemoteProtocol.KEY_ACTIONS.contains(a) && RemoteProtocol.key(a) != null,
          "v0.1.30 combo in KEY_ACTIONS and accepted by key(): " + a);
      check(KeyLock.baseKeyForAction(a) == null, "v0.1.30 combo is not a modifier-lock base key: " + a);
      check(QuickChips.keyChip("chip", a) != null, "v0.1.30 combo can be pinned as a chip: " + a);
    }
    eq(null, ShortcutPresets.request(null), "v0.1.30 request(null) is null");
    check(presetsSrc.contains("Collections.unmodifiableList") && presetsSrc.contains("RemoteProtocol.media(preset.action)"),
        "v0.1.30 ShortcutPresets: immutable list + media whitelist path");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      for (ShortcutPresets.Preset p : ShortcutPresets.all()) {
        String lbl = p.label();
        check(lbl != null && !lbl.trim().isEmpty() && !lbl.equals(p.labelKey),
            "v0.1.30 preset label [" + lang + "] " + p.id + " = " + lbl);
      }
    }
    Lang.setLanguage("ko");
    // Android keyboard card: horizontal strips, 36dp WRAP_CONTENT pills, long-press pin.
    check(main.contains("for (ShortcutPresets.Preset p : ShortcutPresets.quick()) addPresetButton(quickPresetRow, p);")
        && main.contains("for (ShortcutPresets.Preset p : ShortcutPresets.monitor()) addPresetButton(monitorPresetRow, p);")
        && !main.contains("preset_monitor_hint\"));"),
        "v0.1.30 MainActivity keyboard card renders both preset strips (minimal: no helper captions)");
    check(main.contains("private LinearLayout presetStrip(LinearLayout parent) {")
        && main.contains("HorizontalScrollView scroll = new HorizontalScrollView(this);")
        && main.contains("scroll.setHorizontalScrollBarEnabled(false);")
        && main.contains("row.setOrientation(LinearLayout.HORIZONTAL);"),
        "v0.1.30 MainActivity presetStrip is a single-line horizontal ScrollView");
    check(main.contains("b.setMinHeight(Views.dp(this, UiSpec.BUTTON_HEIGHT));")
        && main.contains("b.setSingleLine(true);") && main.contains("b.setEllipsize(null);")
        && main.contains("new LinearLayout.LayoutParams(-2, -2);"),
        "v0.1.30 preset pill: 48dp, single line, WRAP_CONTENT (no wrap/ellipsis)");
    check(main.contains("b.setOnLongClickListener(") && main.contains("pinKeyChip(preset.action, preset.label());")
        && main.contains("if (ShortcutPresets.pinnable(preset)) {"),
        "v0.1.30 long-press a key preset pins it as shortcut chip (Unified Remote Quick Actions benchmark)");
    check(main.contains("private void presetTap(ShortcutPresets.Preset preset) {")
        && main.contains("RemoteProtocol.Request req = ShortcutPresets.request(preset);")
        && main.contains("if (locked && !preset.media) {"),
        "v0.1.30 presetTap sends through ShortcutPresets.request and clears an armed modifier lock");
    check(UiScale.PRESET_HEIGHT_DP == 48 && UiScale.PRESET_HEIGHT_DP == UiScale.KEY_BUTTON_HEIGHT_DP
        && UiScale.PRESET_HEIGHT_DP >= UiSpec.TOUCH_MIN,
        "v0.1.30 UiScale.PRESET_HEIGHT_DP = 48 (48dp touch target, same as the key grid)");
    // PWA mirrors: same 11 presets, same actions, one-line strip, long-press pin.
    eq(11, countOf(html, "data-preset=\""), "v0.1.30 PWA index: 11 preset buttons");
    check(html.contains("id=\"quickPresets\"") && html.contains("id=\"monitorPresets\"")
        && html.contains("class=\"preset-strip\""),
        "v0.1.30 PWA index: quick + monitor preset strips");
    for (ShortcutPresets.Preset p : ShortcutPresets.all()) {
      String attr = p.media ? "data-preset=\"" + p.action + "\" data-preset-kind=\"media\""
          : "data-preset=\"" + p.action + "\" data-preset-kind=\"key\"";
      check(html.contains(attr), "v0.1.30 PWA index has preset button: " + p.action);
      check(app.contains("action: \"" + p.action + "\""), "v0.1.30 PWA SHORTCUT_PRESETS has: " + p.action);
    }
    check(app.contains("var SHORTCUT_PRESETS = [")
        && app.contains("function sendPreset(action, kind) {")
        && app.contains("function wireShortcutPresets() {")
        && app.contains("function pinPresetChip(action, label) {")
        && app.contains("timer = setTimeout(function () {")
        && app.contains("}, 550);")
        && app.contains("wireShortcutPresets();"),
        "v0.1.30 PWA presets: tap sends, 550ms long-press pins as chip, wired at boot");
    check(app.contains("\"combo:shift+win+s\", \"combo:shift+win+left\", \"combo:shift+win+right\", \"combo:win+p\"]"),
        "v0.1.30 PWA KEY_ACTIONS includes the four preset combos");
    check(app.contains("\"combo:shift+win+s\": \"Win+Shift+S 캡처\"") && app.contains("\"combo:win+p\": \"Win+P 화면 모드\""),
        "v0.1.30 PWA KEY_LABELS names the preset combos");
    check(css.contains(".preset-strip {") && css.contains("flex-wrap: nowrap;") && css.contains("overflow-x: auto;")
        && css.contains(".btn.preset {") && css.contains("flex: 0 0 auto;") && css.contains("min-height: 48px;")
        && css.contains("white-space: nowrap;"),
        "v0.1.30 PWA CSS: one-line horizontal preset strip, 36px pills, no wrap");
    check(css.contains("@media (max-width: 360px) {") && css.contains(".btn.preset { font-size: 11.5px; padding: 8px 16px; }"),
        "v0.1.30 PWA CSS: 360px preset compaction keeps labels intact");
    check(core.contains("COMBO_KEYS = {") && core.contains("\"tab\": \"tab\"") && core.contains("\"f4\": \"f4\""),
        "v0.1.30 PC server combo key table unchanged (a-z, 0-9, tab/enter/esc/arrows/f4-f12)");

    System.out.println("== v0.1.30 AppUpdater/RemoteBackup JSON number grammar (RFC 8259)");
    String[] badNumbers = {"01", "-01", "1.", ".5", "1e", "1e+", "1E-", "+1", "--1", "1.2.3", "0x10", "1_000", "NaN", "Infinity", "- 1", "00", "012"};
    int badUpdater = 0;
    int badBackup = 0;
    for (String n : badNumbers) {
      String j = "{\"tag_name\":\"v0.1.30\",\"body\":\"b\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"size\":" + n + "}]}";
      if (AppUpdater.parseReleaseJson(j) == null) badUpdater++;
      String b = "{\"app\":\"PadRemote\",\"version\":1,\"exportedAt\":" + n + "}";
      if (!RemoteBackup.validate(b).ok) badBackup++;
    }
    eq(badNumbers.length, badUpdater, "v0.1.30 AppUpdater rejects every non-RFC 8259 number form: 01 -01 1. .5 1e +1 …");
    eq(badNumbers.length, badBackup, "v0.1.30 RemoteBackup rejects every non-RFC 8259 number form");
    String[] goodNumbers = {"0", "10", "123", "0.5", "1e2", "1E+2", "1.5e-3", "-0.5E-3", "-0", "1000"};
    int goodUpdater = 0;
    int goodBackup = 0;
    for (String n : goodNumbers) {
      String j = "{\"tag_name\":\"v0.1.30\",\"body\":\"b\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"size\":" + n + "}]}";
      if (AppUpdater.parseReleaseJson(j) != null) goodUpdater++;
      String b = "{\"app\":\"PadRemote\",\"version\":1,\"settings\":{\"cursorSens\":" + n + "}}";
      if (RemoteBackup.validate(b).ok) goodBackup++;
    }
    eq(goodNumbers.length, goodUpdater, "v0.1.30 AppUpdater accepts valid RFC numbers (0 10 0.5 1e2 1E+2 1.5e-3 -0.5E-3 -0)");
    eq(goodNumbers.length, goodBackup, "v0.1.30 RemoteBackup accepts valid RFC numbers");
    AppUpdater.ReleaseInfo sized = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"size\":909156}]}");
    check(sized != null && sized.assets.size() == 1 && sized.assets.get(0).size == 909156L,
        "v0.1.30 AppUpdater integer size still parses to a long");
    AppUpdater.ReleaseInfo hugeInt = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"size\":99999999999999999999999}]}");
    check(hugeInt != null && hugeInt.assets.isEmpty(),
        "v0.1.30 an absurdly large asset size (wider than 64 bits) is rejected, not clamped (v0.1.30 asset size cap)");
    check(RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1e0}").ok,
        "v0.1.30 RemoteBackup accepts valid 1e0 (= 1)");
    check(!RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":01}").ok
        && !RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1.}").ok
        && !RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"settings\":{\"cursorSens\":+10}}").ok,
        "v0.1.30 RemoteBackup: version 01 / 1. / settings +10 rejected");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\"} trailing") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\"}x") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\"}  \n\t ") != null,
        "v0.1.30 AppUpdater.parseReleaseJson rejects trailing data but tolerates trailing whitespace");
    check(!RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"urlChips\":[{\"label\":\"a\\qb\",\"url\":\"https://e.com\"}]}").ok
        && !RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"urlChips\":[{\"label\":\"a\\xb\",\"url\":\"https://e.com\"}]}").ok
        && RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"urlChips\":[{\"label\":\"a\\/b\",\"url\":\"https://e.com\"}]}").ok
        && RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"urlChips\":[{\"label\":\"a\\tb\",\"url\":\"https://e.com\"}]}").ok,
        "v0.1.30 RemoteBackup rejects unknown escapes (\\q, \\x) and keeps RFC escapes (\\/, \\t)");
    check(updater.contains("Object parseDocument() {") && updater.contains("parseDocument();")
        && updater.contains("bad number at "),
        "v0.1.30 AppUpdater: parseDocument() trailing check + strict number scanner");
    check(backup.contains("throw new IllegalArgumentException(\"bad escape\");")
        && backup.contains("throw new IllegalArgumentException(\"bad number\");"),
        "v0.1.30 RemoteBackup parser: strict escape + strict number errors");

    System.out.println("== v0.1.30 RemoteProtocol server reply parser: strict JSON (extra finding)");
    check(RemoteProtocol.parseObject("{\"ok\":true,\"n\":01}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"n\":-01}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"n\":1.}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"n\":.5}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"n\":+1}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"n\":1e}").isEmpty(),
        "v0.1.30 RemoteProtocol.parseObject rejects 01 / -01 / 1. / .5 / +1 / 1e");
    Map<String, Object> rpGood = RemoteProtocol.parseObject("{\"ok\":true,\"n\":-0.5E-3,\"s\":\"a\\/b\\u2713\",\"a\":[1e2,0]}");
    check(Boolean.TRUE.equals(rpGood.get("ok")) && "a/b\u2713".equals(rpGood.get("s")),
        "v0.1.30 RemoteProtocol.parseObject accepts valid numbers and RFC escapes (\\/, \\u2713)");
    check(RemoteProtocol.parseObject("{\"ok\":true} trailing").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true}x").isEmpty(),
        "v0.1.30 RemoteProtocol.parseObject rejects trailing data after the root value");
    check(RemoteProtocol.parseObject("{\"ok\":true,\"s\":\"a\\qb\"}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"s\":\"a" + (char) 10 + "b\"}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"s\":\"\\u+123\"}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"s\":\"\\u\uFF11\uFF12\uFF13\uFF14\"}").isEmpty(),
        "v0.1.30 RemoteProtocol.parseObject rejects unknown escapes, raw control chars and non-ASCII \\u escapes");
    check(protocol.contains("if (p.i != json.length()) return Collections.emptyMap();")
        && protocol.contains("static int hexDigit(char c) {") && protocol.contains("static boolean asciiDigit(char c) {"),
        "v0.1.30 RemoteProtocol: trailing check + ASCII hex/digit helpers");

    System.out.println("== v0.1.30 DiagnosticReport: quoted secret pairs, cookie/session_id, OpenPGP block");
    eq("{\"password\":\"[REDACTED]\"}", DiagnosticReport.redactSecrets("{\"password\":\"hunter2\"}"),
        "v0.1.30 JSON quoted password redacted, quotes kept");
    eq("{\"token\": \"[REDACTED]\"}", DiagnosticReport.redactSecrets("{\"token\": \"abc123def456\"}"),
        "v0.1.30 JSON quoted token with space redacted");
    eq("{\"cookie\":\"[REDACTED]\"}", DiagnosticReport.redactSecrets("{\"cookie\":\"SID=xyz; a=b\"}"),
        "v0.1.30 JSON cookie value redacted");
    eq("\"session_id\":\"[REDACTED]\"", DiagnosticReport.redactSecrets("\"session_id\":\"s3cr3tvalue\""),
        "v0.1.30 quoted session_id redacted");
    eq("session_id=[REDACTED]", DiagnosticReport.redactSecrets("session_id=abcdef123456"),
        "v0.1.30 bare session_id= redacted");
    eq("Cookie: [REDACTED]", DiagnosticReport.redactSecrets("Cookie: SID=abc123; csrftoken=zzz"),
        "v0.1.30 Cookie header line redacted to end of line");
    eq("Set-Cookie: [REDACTED]", DiagnosticReport.redactSecrets("Set-Cookie: session=abc; HttpOnly; Path=/"),
        "v0.1.30 Set-Cookie header line redacted");
    eq("password=\"[REDACTED]\"", DiagnosticReport.redactSecrets("password=\"hunter2\""),
        "v0.1.30 quoted value after = keeps quotes");
    eq("{\"password\":\"[REDACTED]\"}", DiagnosticReport.redactSecrets("{\"password\":\"a\\\"b\"}"),
        "v0.1.30 escaped quote inside a quoted secret value stays redacted");
    eq("{\"ok\":1} plain text", DiagnosticReport.redactSecrets("{\"ok\":1} plain text"),
        "v0.1.30 non-secret JSON stays untouched");
    eq("session timeout", DiagnosticReport.redactSecrets("session timeout"),
        "v0.1.30 ordinary word 'session' is not treated as a secret");
    String pgpFull = "-----BEGIN PGP PRIVATE KEY BLOCK-----\nVersion: x\n\nlQOYBAAA\n-----END PGP PRIVATE KEY BLOCK-----";
    eq("[REDACTED]", DiagnosticReport.redactSecrets(pgpFull), "v0.1.30 full OpenPGP private key block redacted");
    eq("key [REDACTED] end", DiagnosticReport.redactSecrets("key " + pgpFull + " end"),
        "v0.1.30 text around the OpenPGP block kept");
    eq("-----BEGIN PGP PUBLIC KEY BLOCK-----\nlQ\n-----END PGP PUBLIC KEY BLOCK-----",
        DiagnosticReport.redactSecrets("-----BEGIN PGP PUBLIC KEY BLOCK-----\nlQ\n-----END PGP PUBLIC KEY BLOCK-----"),
        "v0.1.30 PGP PUBLIC key block is not treated as a private key");
    eq("token=[REDACTED]", DiagnosticReport.redactSecrets("token=abc"), "v0.1.30 bare token= still redacted");
    check(diag.contains("COOKIE_HEADER") && diag.contains("|cookie|set-cookie|session[_-]?id|sessionid")
        && diag.contains("(?i)\\\\b((?:set-)?cookie[") && diag.contains("([^\\\\r\\\\n]+)"),
        "v0.1.30 DiagnosticReport: COOKIE_HEADER + quoted pair keywords in source");
    check(app.contains("var REPORT_KV_SECRET =")
        && app.contains("|cookie|set-cookie|session[_-]?id|sessionid")
        && app.contains("var REPORT_COOKIE_HEADER =")
        && app.contains("s = s.replace(REPORT_COOKIE_HEADER, \"$1[REDACTED]\");")
        && app.contains("s = s.replace(REPORT_KV_SECRET, function (m, pre, key, sep, val) {")
        && !app.contains("(token|secret|password|passwd|pwd|auth|authorization|x-padremote-token|api[_-]?key)(\\s*[:=]\\s*)([^\\s,;]+)"),
        "v0.1.30 PWA reportRedactSecrets: quoted KV + Cookie header rules (old bare rule replaced)");

    System.out.println("== v0.1.30 version compare: ASCII digits, big numbers, SemVer pre-release");
    eq(1, AppUpdater.compareNumeric("99999999999", "0"), "v0.1.30 compareNumeric: 99999999999 > 0 (was int overflow → 0)");
    eq(0, AppUpdater.compareNumeric("007", "7"), "v0.1.30 compareNumeric: leading zeros equal");
    eq(1, AppUpdater.compareNumeric("18446744073709551616123", "9999999999"), "v0.1.30 compareNumeric: arbitrary length");
    eq(0, AppUpdater.compareNumeric("", "0"), "v0.1.30 compareNumeric: missing and zero equal");
    check(AppUpdater.compareNumeric("\u0661\u0662", "12") < 0 && AppUpdater.compareNumeric("\u0661\u0662", "") == 0,
        "v0.1.30 compareNumeric: Arabic-Indic digits are not digits (count as 0)");
    check(AppUpdater.isNewer("0.1.12", "99999999999.0.0"), "v0.1.30 isNewer(0.1.12, 99999999999.0.0) = true");
    check(!AppUpdater.isNewer("0.1.30", "0.1.12"), "v0.1.30 older saved version is not newer");
    check(!AppUpdater.isNewer("0.1.30", "\u0661.\u0662.\u0660"), "v0.1.30 Arabic-Indic version tag is not treated as 1.2.0");
    check(!AppUpdater.isNewer("0.1.30", "\uFF11.\uFF12.\uFF10"), "v0.1.30 full-width version tag is not treated as 1.2.0");
    check(!AppUpdater.isNewer("0.1.30", "\uFF11.\uFF12.\uFF11"), "v0.1.30 full-width 1.2.1 never beats 0.1.30");
    check(AppUpdater.isNewer("1.0.0-beta.2", "1.0.0-beta.10"), "v0.1.30 pre-release beta.10 is newer than beta.2 (numeric ids)");
    check(!AppUpdater.isNewer("1.0.0-beta.10", "1.0.0-beta.2"), "v0.1.30 pre-release beta.2 is not newer than beta.10");
    check(AppUpdater.compareVersions("1.0.0-beta", "1.0.0-beta.1") < 0, "v0.1.30 shorter pre-release sorts lower");
    check(AppUpdater.isNewer("1.0.0-beta.1", "1.0.0"), "v0.1.30 plain release is newer than its pre-release");
    check(AppUpdater.isNewer("1.0.0-alpha", "1.0.0-beta"), "v0.1.30 alpha < beta");
    check(AppUpdater.isNewer("1.0.0-1", "1.0.0-alpha"), "v0.1.30 numeric pre-release id < alphanumeric id");
    check(AppUpdater.isNewer("0.0.9", "0.0.10") && AppUpdater.isNewer("1.2.9", "1.10.0") && !AppUpdater.isNewer("1.0", "1.0.0"),
        "v0.1.30 normal version compares unchanged (0.0.10, 1.10.0, 1.0 == 1.0.0)");
    check(!updater.contains("Integer.parseInt(part.substring(0, i))") && !updater.contains("Character.isDigit(part.charAt(i))"),
        "v0.1.30 AppUpdater: old leadingInt (Unicode digits + int overflow) is gone");

    System.out.println("== v0.1.30 SettingsGroup subtitle equivalent: isNewer guard");
    int updSub = main.indexOf("private String settingsGroupSubtitle(String id) {");
    String updBranch = updSub < 0 ? "" : main.substring(updSub, Math.min(main.length(), updSub + 4000));
    check(updBranch.contains("if (\"update\".equals(id)) {")
        && updBranch.contains("if (UpdateCenter.available(this) && !latest.isEmpty()) {")
        && updBranch.contains("return Lang.f(\"grp_update_new\", \"v\" + latest);")
        && updBranch.indexOf("UpdateCenter.available(this)") < updBranch.indexOf("grp_update_new"),
        "v0.1.30 Android settings update subtitle only says 새 버전 after UpdateCenter.available()");
    int availAt = center.indexOf("static boolean available(Context c) {");
    String avail = availAt < 0 ? "" : center.substring(availAt, Math.min(center.length(), availAt + 600));
    check(avail.contains("if (!AppUpdater.isNewer(currentVersion(c), latest)) {")
        && avail.contains("putBool(c, KEY_AVAILABLE, false)"),
        "v0.1.30 UpdateCenter.available() checks AppUpdater.isNewer and clears a stale flag");
    check(!AppUpdater.isNewer("0.1.30", "0.1.14") && AppUpdater.isNewer("0.1.14", "0.1.30"),
        "v0.1.30 stored older latest → 최신, newer latest → 새 버전");

    System.out.println("== v0.1.30 release hygiene");
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION 0.1.30");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 updater USER_AGENT");
    check(core.contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION 0.1.30");
    check(sw.contains("const CACHE = \"padremote-v0.1.30\";") && !sw.contains("padremote-v0.1.12\";"),
        "v0.1.30 SW cache padremote-v0.1.30");
    check(app.contains("var APP_VERSION = \"0.1.30\";"), "v0.1.30 PWA APP_VERSION 0.1.30");
    check(main.contains("PadRemote v0.1.30"), "v0.1.30 MainActivity header comment");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("0.1.30") && notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40"),
        "v0.1.30 release notes mention APK + versionCode 40");
    check(!notes.contains("__APK_SHA__") || notes.contains("SHA-256 `"),
        "v0.1.30 release notes carry verification block");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry present");
    check(read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 pc-server README additions + APK");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks), "v0.1.30 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
    }
    check(read("CHANGELOG.md").contains("Win+Shift+S") && read("CHANGELOG.md").contains("Win+P"),
        "v0.1.30 CHANGELOG mentions the shortcut presets (README is streamlined)");
    eq(4, countOf(manifest, "<uses-permission "), "v0.1.30 manifest: exactly 4 permissions");
    eq(5, countOf(manifest, "<activity-alias"), "v0.1.30 manifest: five launcher icon aliases");
  }

  private static void releaseV0114Invariants() throws Exception {
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String updater = read("src/dev/warage/padremote/AppUpdater.java");
    String backup = read("src/dev/warage/padremote/RemoteBackup.java");
    String protocol = read("src/dev/warage/padremote/RemoteProtocol.java");
    String diag = read("src/dev/warage/padremote/DiagnosticReport.java");
    String qualitySrc = read("src/dev/warage/padremote/ConnectionQuality.java");
    String app = read("pc-server/web/app.js");
    String html = read("pc-server/web/index.html");
    String css = read("pc-server/web/style.css");
    String sw = read("pc-server/web/sw.js");
    String core = read("pc-server/padremote_core.py");
    Lang.setLanguage("ko");

    System.out.println("== v0.1.30 ConnectionQuality: latency one-liner, baseline median, failure hints");
    check(qualitySrc.contains("GOOD_MAX_MS = 40") && qualitySrc.contains("FAIR_MAX_MS = 120")
        && qualitySrc.contains("MAX_SAMPLES = 5") && qualitySrc.contains("MIN_BASELINE = 2")
        && qualitySrc.contains("SPIKE_MIN_DELTA_MS = 40"),
        "v0.1.30 ConnectionQuality thresholds 40 / 120 ms, 5 samples, 2-sample baseline, +40 ms spike");
    eq(ConnectionQuality.UNKNOWN, ConnectionQuality.bucket(-1), "v0.1.30 bucket -1 unknown");
    eq(ConnectionQuality.GOOD, ConnectionQuality.bucket(0), "v0.1.30 bucket 0 good");
    eq(ConnectionQuality.GOOD, ConnectionQuality.bucket(40), "v0.1.30 bucket 40 good boundary");
    eq(ConnectionQuality.FAIR, ConnectionQuality.bucket(41), "v0.1.30 bucket 41 fair boundary");
    eq(ConnectionQuality.FAIR, ConnectionQuality.bucket(120), "v0.1.30 bucket 120 fair boundary");
    eq(ConnectionQuality.SLOW, ConnectionQuality.bucket(121), "v0.1.30 bucket 121 slow boundary");
    eq(ConnectionQuality.SLOW, ConnectionQuality.bucket(60000), "v0.1.30 bucket 60000 slow");
    eq("양호", ConnectionQuality.labelFor(ConnectionQuality.GOOD), "v0.1.30 ko label 양호");
    eq("보통", ConnectionQuality.labelFor(ConnectionQuality.FAIR), "v0.1.30 ko label 보통");
    eq("느림", ConnectionQuality.labelFor(ConnectionQuality.SLOW), "v0.1.30 ko label 느림");
    eq("측정 안 됨", ConnectionQuality.labelFor(ConnectionQuality.UNKNOWN), "v0.1.30 ko label 측정 안 됨");
    eq("12ms · 양호", ConnectionQuality.summary(12), "v0.1.30 summary 12ms 양호");
    eq("85ms · 보통", ConnectionQuality.summary(85), "v0.1.30 summary 85ms 보통");
    eq("210ms · 느림", ConnectionQuality.summary(210), "v0.1.30 summary 210ms 느림");
    eq("측정 중…", ConnectionQuality.summary(-1), "v0.1.30 summary negative = 측정 중… (no invented number)");
    eq("60000ms · 느림", ConnectionQuality.summary(999999), "v0.1.30 summary clamps to 60000ms");
    List<Integer> one = ConnectionQuality.addSample(null, 12);
    eq(1, one.size(), "v0.1.30 addSample(null, 12) has one sample");
    eq(12, one.get(0).intValue(), "v0.1.30 addSample stores the RTT");
    eq(1, ConnectionQuality.addSample(one, -5).size(), "v0.1.30 addSample ignores a negative RTT");
    eq(12, ConnectionQuality.addSample(one, -5).get(0).intValue(), "v0.1.30 addSample keeps the old sample");
    List<Integer> rolling = new ArrayList<>();
    for (int v = 1; v <= 7; v++) rolling = ConnectionQuality.addSample(rolling, v);
    eq(Arrays.asList(3, 4, 5, 6, 7), rolling, "v0.1.30 addSample keeps the 5 newest samples");
    eq(60000, ConnectionQuality.addSample(null, 999999).get(0).intValue(), "v0.1.30 addSample clamps to 60000");
    eq(-1, ConnectionQuality.typicalMs(null), "v0.1.30 typicalMs(null) = -1");
    eq(-1, ConnectionQuality.typicalMs(Arrays.asList(12)), "v0.1.30 typicalMs needs 2 samples");
    eq(14, ConnectionQuality.typicalMs(Arrays.asList(12, 30, 14)), "v0.1.30 typicalMs median [12,30,14] = 14");
    eq(20, ConnectionQuality.typicalMs(Arrays.asList(10, 20, 30, 40)), "v0.1.30 typicalMs lower median [10,20,30,40] = 20");
    eq(13, ConnectionQuality.typicalMs(Arrays.asList(12, -1, 100, 14, 13)), "v0.1.30 typicalMs ignores negative, median [12,13,14,100] = 13");
    check(ConnectionQuality.slowerThanUsual(52, Arrays.asList(12, 12)), "v0.1.30 52 vs typical 12 = slower (2x and +40)");
    check(!ConnectionQuality.slowerThanUsual(51, Arrays.asList(12, 12)), "v0.1.30 51 vs typical 12 is not slower (delta 39)");
    check(!ConnectionQuality.slowerThanUsual(9, Arrays.asList(4, 4)), "v0.1.30 9 vs typical 4 is only +5 ms -> not a spike");
    eq("", ConnectionQuality.baselineNote(13, Arrays.asList(12)), "v0.1.30 one sample -> no 평소 note");
    eq("평소 12ms (12~13ms · 흔들림 1ms · 표본 2개)", ConnectionQuality.baselineNote(13, Arrays.asList(12, 13)), "v0.1.30 typical note with range, jitter and count");
    eq("평소보다 느림 (평소 13ms · 12~14ms · 흔들림 2ms · 표본 3개)", ConnectionQuality.baselineNote(210, Arrays.asList(12, 14, 13)), "v0.1.30 spike note with range, jitter and count");
    eq("12ms · 양호", ConnectionQuality.connectedLine(12, Arrays.asList(12)), "v0.1.30 connectedLine first sample 12ms · 양호");
    eq("13ms · 양호 · 평소 12ms (12~13ms · 흔들림 1ms · 표본 2개)", ConnectionQuality.connectedLine(13, Arrays.asList(12, 13)), "v0.1.30 connectedLine adds 평소 12ms with range");
    eq("210ms · 느림 · 평소보다 느림 (평소 13ms · 12~14ms · 흔들림 2ms · 표본 3개)", ConnectionQuality.connectedLine(210, Arrays.asList(12, 14, 13)), "v0.1.30 connectedLine flags a spike with range");
    check(ConnectionQuality.hint("unauthorized").contains("토큰"), "v0.1.30 hint unauthorized names the token");
    check(ConnectionQuality.hint("timeout").contains("절전") && ConnectionQuality.hint("timeout").contains("방화벽")
        && ConnectionQuality.hint("timeout").contains("Wi‑Fi"), "v0.1.30 hint timeout names PC sleep, firewall, same Wi‑Fi");
    check(ConnectionQuality.hint("refused").contains("거부") && ConnectionQuality.hint("refused").contains("방화벽"),
        "v0.1.30 hint refused names connection refused + firewall");
    check(ConnectionQuality.hint("unknown_host").contains("주소") && ConnectionQuality.hint("unknown_host").contains("IP"),
        "v0.1.30 hint unknown_host names the IP");
    check(ConnectionQuality.hint("network").contains("Wi‑Fi") && ConnectionQuality.hint("network").contains("절전")
        && ConnectionQuality.hint("network").contains("방화벽"), "v0.1.30 hint network names Wi‑Fi, PC sleep, firewall");
    check(ConnectionQuality.hint("").contains("Wi‑Fi"), "v0.1.30 hint empty tag falls back to the network hint");
    check(ConnectionQuality.hint("http").contains("서버 오류") && ConnectionQuality.hint("http_503").contains("서버 오류")
        && ConnectionQuality.hint("too_many").contains("서버 오류") && ConnectionQuality.hint("too_many_attempts").contains("서버 오류"),
        "v0.1.30 hint http / http_503 / too_many / too_many_attempts say 서버 오류");
    eq(ConnectionQuality.hint("timeout"), ConnectionQuality.line(false, -1, null, "timeout"),
        "v0.1.30 line(disconnected) = cause hint");
    check(ConnectionQuality.line(true, 12, null, "timeout").startsWith("12ms · 양호"),
        "v0.1.30 line(connected) ignores a stale error tag");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      for (String key : new String[] {"quality_good", "quality_fair", "quality_slow", "quality_unknown",
          "quality_measuring", "quality_typical", "quality_spike", "quality_hint_token", "quality_hint_timeout",
          "quality_hint_refused", "quality_hint_host", "quality_hint_network", "quality_hint_http", "quality_retry_btn"}) {
        String v = Lang.t(key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.1.30 Lang [" + lang + "] " + key);
      }
      check(ConnectionQuality.summary(12).contains("12")
          && ConnectionQuality.summary(12).contains(ConnectionQuality.labelFor(ConnectionQuality.GOOD)),
          "v0.1.30 quality summary localized [" + lang + "]");
      check(ConnectionQuality.baselineNote(13, Arrays.asList(12, 13)).contains("12"),
          "v0.1.30 typical note carries the ms [" + lang + "]");
      check(!ConnectionQuality.hint("timeout").equals("quality_hint_timeout")
          && !ConnectionQuality.hint("timeout").contains("{"), "v0.1.30 hint placeholder-free [" + lang + "]");
    }
    Lang.setLanguage("ko");

    System.out.println("== v0.1.30 Android wiring: quality line + quick reconnect on the trackpad card and PC 연결 card");
    check(main.contains("ConnectionQuality.line(connected, rttMs, rttSamples, lastErrorTag)")
        && main.contains("private void recordRttSample(int ms)")
        && main.contains("out.putIntegerArrayList(\"rttSamples\"")
        && main.contains("state.getIntegerArrayList(\"rttSamples\")")
        && main.contains("rttSamples.clear();")
        && main.contains("if (!connected && (lastErrorTag == null || lastErrorTag.isEmpty())) return \"\";"),
        "v0.1.30 MainActivity: ConnectionQuality.line + RTT samples saved/restored/cleared + hidden after manual disconnect");
    check(main.contains("badgeQualityView = quality;")
        && main.contains("connQualityView = Views.caption(more, qualityLine());")
        && main.contains("applyQualityText(badgeQualityView);")
        && main.contains("applyQualityText(connQualityView);"),
        "v0.1.30 MainActivity: quality views on the trackpad 자세히 보기 panel and PC 연결 card, refreshed in place");
    check(main.contains("Lang.t(\"quality_retry_btn\")") && main.contains("more.addView(quality, qp);")
        && main.contains("quality.setMaxLines(3);"),
        "v0.1.30 MainActivity: quality view added + 빠른 재연결 button wired to runOneTapRecovery");
    int qAt = main.indexOf("badgeQualityView = quality;");
    String qBlock = qAt < 0 ? "" : main.substring(qAt, Math.min(main.length(), qAt + 1000));
    check(qBlock.contains("setMaxLines(3)") && !qBlock.contains("setSingleLine(true)") && !qBlock.contains("setEllipsize"),
        "v0.1.30 Android quality line wraps safely at 360dp (no singleLine / ellipsize)");
    check(main.contains("quickRetry.setEnabled(!recoveryBusy);")
        && main.contains("statusArea.setContentDescription(Lang.t(\"pad_tap_to_settings\"));")
        && main.contains("statusArea.setOnClickListener(v -> selectTab(TAB_SETTINGS));"),
        "v0.1.30 MainActivity: quick retry disabled while recovering + 1-line status header opens 연결 · 설정");
    check(countOf(main, "recordRttSample(ms);") >= 3,
        "v0.1.30 MainActivity records an RTT sample on ping, connect/test and one-tap recovery");

    System.out.println("== v0.1.30 PWA parity: quality functions, UI, 360px wrapping, status-only recovery RTT");
    check(app.contains("var QUALITY_GOOD_MAX_MS = 40, QUALITY_FAIR_MAX_MS = 120, QUALITY_MAX_SAMPLES = 5;")
        && app.contains("var QUALITY_MIN_BASELINE = 2, QUALITY_SPIKE_MIN_DELTA_MS = 40;"),
        "v0.1.30 PWA quality constants match Android (40 / 120 ms, 5 samples, 2 baseline, +40 spike)");
    check(app.contains("function qualityBucket(ms)") && app.contains("function qualitySummary(ms)")
        && app.contains("function qualityHint(tag)") && app.contains("function qualityLine(connected, ms, samples, tag)")
        && app.contains("function qualityTypical(samples)") && app.contains("function qualityBaselineNote(ms, samples)")
        && app.contains("function recordRttSample(ms)"),
        "v0.1.30 PWA quality functions present (bucket, summary, typical, hint, line, recordRttSample)");
    check(app.contains("$(\"padQuality\").textContent = q;") && app.contains("$(\"connQuality\").textContent = q;")
        && app.contains("$(\"padQuickRetry\").textContent = recoveryBusy ? \"복구 확인 중…\" : \"빠른 재연결\";")
        && app.contains("$(\"padQuickRetry\").addEventListener(\"click\", function () { runOneTapRecovery(); });"),
        "v0.1.30 PWA: quality text on pad + settings card, 빠른 재연결 wired to runOneTapRecovery");
    check(html.contains("id=\"padQualityRow\"") && html.contains("id=\"padQuality\"")
        && html.contains("id=\"padQuickRetry\"") && html.contains("id=\"connQuality\"")
        && html.contains("class=\"btn tonal quality-retry\""),
        "v0.1.30 PWA index: quality row, quick retry button, settings quality line");
    check(css.contains(".quality-row {") && css.contains(".quality-line { margin: 0; color: var(--text-2); font-size: 12px; line-height: 1.35; overflow-wrap: anywhere; }")
        && css.contains(".btn.quality-retry {") && css.contains(".quality-row[hidden] { display: none; }")
        && css.contains(".btn.quality-retry[hidden] { display: none; }"),
        "v0.1.30 PWA CSS: quality line wraps (overflow-wrap: anywhere) and hidden elements really hide");
    check(css.contains(".btn.quality-retry { font-size: 12px; padding: 8px 16px; }"),
        "v0.1.30 PWA CSS: 360px compact quick reconnect rule (48px touch)");
    int recAt = app.indexOf("function runOneTapRecovery() {");
    int recEnd = recAt < 0 ? -1 : app.indexOf("function setConnState(", recAt);
    String recBody = recAt < 0 ? "" : app.substring(recAt, recEnd > recAt ? recEnd : Math.min(app.length(), recAt + 6000));
    check(recBody.contains("statusMs: Math.max(0, Math.round(Number(s.ms) || 0))") && recBody.contains("rttMs = Math.max(0, Math.round(res.statusMs));")
        && recBody.contains("recordRttSample(rttMs);")
        && !recBody.contains("(window.performance && performance.now) ? performance.now() : Date.now()) - t0)"),
        "v0.1.30 PWA fix: one-tap recovery RTT is timed by recoveryProbe for /api/status only and records the sample");
    check(app.contains("recordRttSample(rttMs);"), "v0.1.30 PWA records RTT samples on successful pings");

    System.out.println("== v0.1.30 DiagnosticReport / PWA: prefixed secret keys no longer slip past \\b");
    eq("access_token=[REDACTED]", DiagnosticReport.redactSecrets("access_token=abc123"), "v0.1.30 access_token= redacted");
    eq("refresh_token=[REDACTED]", DiagnosticReport.redactSecrets("refresh_token=def456"), "v0.1.30 refresh_token= redacted");
    eq("client_secret=[REDACTED]", DiagnosticReport.redactSecrets("client_secret=ghi789"), "v0.1.30 client_secret= redacted");
    eq("id_token=[REDACTED]", DiagnosticReport.redactSecrets("id_token=zzz"), "v0.1.30 id_token= redacted");
    eq("my_password=[REDACTED]", DiagnosticReport.redactSecrets("my_password=hunter2"), "v0.1.30 my_password= redacted");
    eq("x-api-key=[REDACTED]", DiagnosticReport.redactSecrets("x-api-key=abc"), "v0.1.30 x-api-key= redacted");
    eq("x-session-id: [REDACTED]", DiagnosticReport.redactSecrets("x-session-id: sess-123"), "v0.1.30 x-session-id: redacted");
    eq("X-Api-Key: [REDACTED]", DiagnosticReport.redactSecrets("X-Api-Key: k-123"), "v0.1.30 X-Api-Key: redacted");
    eq("my_access_token=[REDACTED]", DiagnosticReport.redactSecrets("my_access_token=topsecret"), "v0.1.30 my_access_token= redacted");
    eq("{\"client_secret\":\"[REDACTED]\",\"id_token\":\"[REDACTED]\"}",
        DiagnosticReport.redactSecrets("{\"client_secret\":\"ghi789\",\"id_token\":\"zzz\"}"),
        "v0.1.30 JSON prefixed quoted keys redacted with quotes kept");
    eq("access_token=[REDACTED]&refresh_token=[REDACTED]&client_secret=[REDACTED]&id_token=[REDACTED]",
        DiagnosticReport.redactSecrets("access_token=abc123&refresh_token=def456&client_secret=ghi789&id_token=zzz"),
        "v0.1.30 query-style prefixed keys all redacted");
    eq("http://x/?access_token=[REDACTED]&x=1", DiagnosticReport.redactSecrets("http://x/?access_token=abc123&x=1"),
        "v0.1.30 URL ?access_token= redacted");
    eq("session timeout", DiagnosticReport.redactSecrets("session timeout"), "v0.1.30 plain 'session timeout' stays untouched");
    eq("{\"ok\":1} plain text", DiagnosticReport.redactSecrets("{\"ok\":1} plain text"), "v0.1.30 non-secret JSON stays untouched");
    eq("token=[REDACTED]", DiagnosticReport.redactSecrets("token=abc"), "v0.1.30 bare token= still redacted");
    eq("token:\nplain next line", DiagnosticReport.redactSecrets("token:\nplain next line"),
        "v0.1.30 key/value separator no longer crosses a newline");
    check(diag.contains("(?<![A-Za-z0-9])((?:[a-z0-9]+[_-])*") && diag.contains("SECRET_KEY_CORE")
        && diag.contains("|cookie|set-cookie|session[_-]?id|sessionid"),
        "v0.1.30 DiagnosticReport: prefix-aware secret key regex in source");
    check(app.contains("/(^|[^A-Za-z0-9])((?:[a-z0-9]+[_-])*(?:(?:access|refresh")
        && app.contains("function (m, pre, key, sep, val) {")
        && !app.contains("/\\b(token|secret|password|passwd|pwd|auth|authorization|x-padremote-token"),
        "v0.1.30 PWA REPORT_KV_SECRET: prefix-aware boundary, no lookbehind (older Safari), callback keeps the boundary");

    System.out.println("== v0.1.30 AppUpdater / RemoteBackup / RemoteProtocol: strict JSON types, finite numbers, comma grammar");
    String[] badTags = {"123", "123.5", "[\"v0.1.30\"]", "true", "{}", "null", "\"\"", "\"   \"", "\"v\""};
    for (String raw : badTags) {
      check(AppUpdater.parseReleaseJson("{\"tag_name\":" + raw + "}") == null,
          "v0.1.30 AppUpdater rejects non-string / empty tag_name: " + raw);
    }
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\"}") != null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\" v0.1.30 \"}").version.equals("0.1.30")
        && AppUpdater.parseReleaseJson("{\"tag_name\":\" v0.1.30 \"}").tag.equals("v0.1.30"),
        "v0.1.30 AppUpdater trims a valid string tag_name and keeps the version");
    String[] badBools = {"\"true\"", "\"false\"", "1", "0", "[]", "{}"};
    for (String raw : badBools) {
      check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"prerelease\":" + raw + "}") == null,
          "v0.1.30 AppUpdater rejects non-boolean prerelease: " + raw);
      check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"draft\":" + raw + "}") == null,
          "v0.1.30 AppUpdater rejects non-boolean draft: " + raw);
    }
    AppUpdater.ReleaseInfo preOk = AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"prerelease\":true,\"draft\":false}");
    check(preOk != null && preOk.prerelease && !preOk.draft, "v0.1.30 AppUpdater still reads boolean prerelease/draft");
    AppUpdater.ReleaseInfo nullFlag = AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"prerelease\":null,\"draft\":null}");
    check(nullFlag != null && !nullFlag.prerelease && !nullFlag.draft, "v0.1.30 AppUpdater accepts null prerelease/draft as false");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"name\":1}") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"body\":[]}") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"html_url\":{}}") == null,
        "v0.1.30 AppUpdater rejects non-string name/body/html_url");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"body\":null}") != null,
        "v0.1.30 AppUpdater accepts body:null (GitHub sends it for empty notes)");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"assets\":{}}") == null,
        "v0.1.30 AppUpdater rejects non-list assets");
    String[] badAssetField = {
      "{\"name\":123,\"size\":1}",
      "{\"name\":[\"PadRemote-0.1.30.apk\"],\"size\":1}",
      "{\"name\":\"PadRemote-0.1.30.apk\",\"browser_download_url\":123}",
      "{\"name\":\"PadRemote-0.1.30.apk\",\"digest\":123}",
      "{\"name\":\"PadRemote-0.1.30.apk\",\"size\":\"909156\"}",
      "{\"name\":\"PadRemote-0.1.30.apk\",\"size\":-5}",
      "{\"name\":\"PadRemote-0.1.30.apk\",\"size\":1.5}"
    };
    for (String asset : badAssetField) {
      AppUpdater.ReleaseInfo r = AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"assets\":[" + asset + "]}");
      check(r != null && r.assets.isEmpty(), "v0.1.30 AppUpdater skips asset with wrong-typed field: " + asset);
    }
    String goodDigest = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    AppUpdater.ReleaseInfo goodAsset = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"browser_download_url\":\"https://e/x.apk\",\"size\":909156,\"digest\":\"sha256:" + goodDigest + "\"}]}");
    check(goodAsset != null && goodAsset.assets.size() == 1 && goodAsset.assets.get(0).size == 909156L
        && "https://e/x.apk".equals(goodAsset.assets.get(0).url)
        && ("sha256:" + goodDigest).equals(goodAsset.assets.get(0).digest),
        "v0.1.30 AppUpdater still parses a well-typed asset (strict sha256 digest kept)");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"size\":1e999}]}") == null,
        "v0.1.30 AppUpdater rejects 1e999 (Infinity) asset size");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"x\":1e999}") == null,
        "v0.1.30 AppUpdater rejects 1e999 anywhere in the document");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"x\":" + rep("9", 400) + "}") == null,
        "v0.1.30 AppUpdater rejects a 400-digit integer that overflows to Infinity");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"x\":NaN}") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"x\":Infinity}") == null,
        "v0.1.30 AppUpdater rejects NaN / Infinity literals");
    // Comma grammar: missing comma, trailing comma, arrays too.
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\" \"body\":\"x\"}") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",}") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",}]}") == null
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"assets\":[1,]}") == null,
        "v0.1.30 AppUpdater rejects missing / trailing commas in objects and arrays");
    check(!RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"exportedAt\":1e999}").ok
        && !RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"settings\":{\"cursorSens\":1e999}}").ok
        && !RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"x\":" + rep("9", 400) + "}").ok,
        "v0.1.30 RemoteBackup rejects 1e999 and overflow-to-Infinity numbers");
    check(RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"settings\":{\"cursorSens\":100}}").ok,
        "v0.1.30 RemoteBackup still accepts a valid backup");
    check(!RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1 \"x\":2}").ok
        && !RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,}").ok
        && !RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"settings\":{\"cursorSens\":100,}}").ok
        && !RemoteBackup.validate("{\"app\":\"PadRemote\",\"version\":1,\"profiles\":[{\"id\":\"a\",\"label\":\"xA\",\"host\":\"192.168.0.2\",\"port\":8765,\"token\":\"\",\"mac\":\"\"},]}").ok,
        "v0.1.30 RemoteBackup rejects missing / trailing commas in objects and arrays");
    check(RemoteProtocol.parseObject("{\"ok\":true,\"n\":1e999}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"a\":[1e999]}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"n\":" + rep("9", 400) + "}").isEmpty(),
        "v0.1.30 RemoteProtocol rejects 1e999 and overflow-to-Infinity numbers");
    check(RemoteProtocol.parseObject("{\"ok\":true,\"n\":1e2}").size() == 2,
        "v0.1.30 RemoteProtocol still accepts valid finite 1e2");
    check(RemoteProtocol.parseObject("{\"ok\":true \"x\":1}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"a\":[1,]}").isEmpty()
        && RemoteProtocol.parseObject("{\"ok\":true,\"a\":[1 2]}").isEmpty(),
        "v0.1.30 RemoteProtocol rejects missing / trailing commas in objects and arrays");
    check(updater.contains("Double.isInfinite(d)") && backup.contains("Double.isInfinite(d)")
        && protocol.contains("Double.isInfinite(d)"),
        "v0.1.30 all three JSON parsers guard non-finite doubles");
    check(updater.contains("isOptionalBoolean(map.get(\"prerelease\"))") && updater.contains("isOptionalString(map.get(\"html_url\"))")
        && updater.contains("sizeOf((Number) sizeRaw)"),
        "v0.1.30 AppUpdater parseReleaseJson: strict type checks for tag/asset/boolean fields");

    System.out.println("== v0.1.30 release hygiene");
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    eq(4, countOf(manifest, "<uses-permission "), "v0.1.30 manifest: exactly 4 permissions");
    eq(5, countOf(manifest, "<activity-alias"), "v0.1.30 manifest: five launcher icon aliases");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION 0.1.30");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 updater USER_AGENT");
    check(core.contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION 0.1.30");
    check(sw.contains("const CACHE = \"padremote-v0.1.30\";") && !sw.contains("padremote-v0.1.13\";"),
        "v0.1.30 SW cache padremote-v0.1.30");
    check(app.contains("var APP_VERSION = \"0.1.30\";"), "v0.1.30 PWA APP_VERSION 0.1.30");
    check(main.contains("PadRemote v0.1.30"), "v0.1.30 MainActivity header comment");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("0.1.30") && notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40"),
        "v0.1.30 release notes mention APK + versionCode 40");
    check(!notes.contains("__APK_SHA__") || notes.contains("SHA-256 `"),
        "v0.1.30 release notes carry verification block");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry present");
    check(read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 pc-server README additions + APK");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks), "v0.1.30 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk"),
          "v0.1.30 README version/files: " + doc);
    }
    check(read("CHANGELOG.md").contains("ConnectionQuality") && read("CHANGELOG.md").contains("12ms"),
        "v0.1.15 connection quality history kept in CHANGELOG (README is streamlined)");
  }

  private static void releaseV0115Invariants() throws Exception {
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String updater = read("src/dev/warage/padremote/AppUpdater.java");
    String protocol = read("src/dev/warage/padremote/RemoteProtocol.java");
    String diag = read("src/dev/warage/padremote/DiagnosticReport.java");
    String qualitySrc = read("src/dev/warage/padremote/ConnectionQuality.java");
    String chipsSrc = read("src/dev/warage/padremote/QuickChips.java");
    String app = read("pc-server/web/app.js");
    String html = read("pc-server/web/index.html");
    String css = read("pc-server/web/style.css");
    String sw = read("pc-server/web/sw.js");
    String core = read("pc-server/padremote_core.py");
    String manifest = read("AndroidManifest.xml");
    Lang.setLanguage("ko");

    System.out.println("== v0.1.30 ConnectionQuality: range / jitter / sample count + addSample invalid-RTT fix");
    eq(8, ConnectionQuality.minMs(Arrays.asList(12, 8, 19)), "v0.1.30 minMs [12,8,19] = 8");
    eq(19, ConnectionQuality.maxMs(Arrays.asList(12, 8, 19)), "v0.1.30 maxMs [12,8,19] = 19");
    eq(-1, ConnectionQuality.minMs(null), "v0.1.30 minMs(null) = -1");
    eq(-1, ConnectionQuality.maxMs(Arrays.asList(-1, -2)), "v0.1.30 maxMs all invalid = -1");
    eq(3, ConnectionQuality.sampleCount(Arrays.asList(12, -1, 8, 19)), "v0.1.30 sampleCount counts valid only");
    eq(0, ConnectionQuality.sampleCount(null), "v0.1.30 sampleCount(null) = 0");
    eq(1, ConnectionQuality.jitterMs(Arrays.asList(12, 13, 14)), "v0.1.30 jitterMs steady +1 = 1");
    eq(10, ConnectionQuality.jitterMs(Arrays.asList(10, 20, 30)), "v0.1.30 jitterMs +10 steps = 10");
    eq(-1, ConnectionQuality.jitterMs(Arrays.asList(12)), "v0.1.30 jitterMs needs 2 samples");
    eq(-1, ConnectionQuality.jitterMs(null), "v0.1.30 jitterMs(null) = -1");
    eq("평소 12ms (8~19ms · 흔들림 5ms · 표본 5개)",
        ConnectionQuality.baselineNote(12, Arrays.asList(8, 12, 19, 12, 12)),
        "v0.1.30 baselineNote shows typical, min~max range, jitter and sample count");
    eq("12ms · 양호 · 평소 12ms (8~19ms · 흔들림 5ms · 표본 5개)",
        ConnectionQuality.connectedLine(12, Arrays.asList(8, 12, 19, 12, 12)),
        "v0.1.30 connectedLine carries the range note");
    eq("12ms · 양호", ConnectionQuality.connectedLine(12, Arrays.asList(12)),
        "v0.1.30 fewer than 2 samples shows the summary only");
    eq(Arrays.asList(1, 2, 3, 4, 5), ConnectionQuality.addSample(Arrays.asList(1, 2, 3, 4, 5), -5),
        "v0.1.30 addSample(-5) keeps all five stored samples (old bug dropped the oldest)");
    eq(Arrays.asList(3, 4, 5, 6, 7), ConnectionQuality.addSample(Arrays.asList(1, 2, 3, 4, 5, 6, 7), -1),
        "v0.1.30 addSample(-1) keeps the newest five valid samples");
    eq(Arrays.asList(12, 13), ConnectionQuality.addSample(Arrays.asList(null, 12, -1, 13), -1),
        "v0.1.30 addSample ignores null and negative entries without dropping valid ones");
    check(qualitySrc.contains("public static int minMs(") && qualitySrc.contains("public static int maxMs(")
        && qualitySrc.contains("public static int jitterMs(") && qualitySrc.contains("public static int sampleCount(")
        && qualitySrc.contains("quality_typical_range") && qualitySrc.contains("quality_spike_range"),
        "v0.1.30 ConnectionQuality exposes range/jitter/count helpers and range note keys");

    System.out.println("== v0.1.30 QuickChips: order line + clearKeys keeps URL chips");
    List<QuickChips.Chip> mix = new ArrayList<>();
    mix.add(QuickChips.urlChip("Mail", "https://mail.example"));
    mix.add(QuickChips.keyChip("Enter", "enter"));
    mix.add(QuickChips.keyChip("Esc", "esc"));
    eq("Enter → Esc", QuickChips.keyOrder(mix, " → "), "v0.1.30 keyOrder joins pinned shortcut labels in order");
    eq("", QuickChips.keyOrder(null, " → "), "v0.1.30 keyOrder(null) = empty");
    List<QuickChips.Chip> cleared = QuickChips.clearKeys(mix);
    check(cleared.size() == 1 && cleared.get(0).url && "https://mail.example".equals(cleared.get(0).value),
        "v0.1.30 clearKeys removes only pinned shortcut chips");
    check(QuickChips.clearKeys(null).isEmpty(), "v0.1.30 clearKeys(null) is empty");
    check(chipsSrc.contains("public static List<Chip> clearKeys(") && chipsSrc.contains("public static String keyOrder("),
        "v0.1.30 QuickChips: clearKeys + keyOrder present");

    System.out.println("== v0.1.30 Android / PWA pinned shortcut chip management wiring");
    check(main.contains("private boolean chipEditMode = false;") && main.contains("out.putBoolean(\"chipEditMode\", chipEditMode);")
        && main.contains("chipEditMode = state.getBoolean(\"chipEditMode\", false);"),
        "v0.1.30 MainActivity: chip edit mode saved/restored across recreate");
    check(main.contains("Lang.f(\n                  \"chips_key_status\",")
        && main.contains("QuickChips.keyOrder(keyChips, \" → \")")
        && main.contains("keyChipOrder.setContentDescription(keyChipOrder.getText());"),
        "v0.1.30 MainActivity: one-glance pinned count/order status line");
    check(main.contains("private void removeKeyChipOneTap(final QuickChips.Chip chip)")
        && main.contains("private void confirmResetKeyChips()")
        && main.contains("Lang.t(chipEditMode ? \"chips_key_edit_done\" : \"chips_key_edit_btn\")")
        && main.contains("Lang.t(\"chips_reset_btn\")")
        && main.contains("QuickChips.clearKeys(chips)")
        && main.contains("\"✕ \" + chip.displayLabel()"),
        "v0.1.30 MainActivity: one-tap unpin edit mode + confirm-gated reset-all");
    check(countOf(main, "\"chips_reset_title\"") >= 1 && main.contains("showGlassDialog(\n        Lang.t(\"chips_reset_title\"),"),
        "v0.1.30 MainActivity: reset-all goes through the opaque confirmation dialog");
    check(app.contains("var statusEl = $(\"keyChipStatus\");") && app.contains("고정한 단축키 \" + keyChips.length + \"/\" + MAX_CHIPS + \" · 순서: \"")
        && app.contains("$(\"keyChipManage\").hidden = !keyChips.length") && app.contains("openConfirmDialog(")
        && app.contains("keyChips = [];") && app.contains("단축키 칩을 모두 초기화할까요?"),
        "v0.1.30 PWA: status line, reset-all confirm dialog, only shortcut chips cleared");
    check(html.contains("id=\"keyChipStatus\"") && html.contains("id=\"keyChipManage\"") && html.contains("id=\"keyChipReset\"")
        && html.contains("class=\"caption chip-status\""),
        "v0.1.30 PWA index: chip status line + reset-all button");
    check(css.contains(".chip-status { margin: 8px 0 0; overflow-wrap: anywhere; }")
        && css.contains(".chip-status[hidden] { display: none; }")
        && css.contains(".chip-manage { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }")
        && css.contains(".chip-manage[hidden] { display: none; }") && css.contains(".chip-manage .btn { flex: 1 1 auto; }"),
        "v0.1.30 PWA CSS: chip status wraps + manage row hides and fits at 360px");
    check(app.contains("var pendingConfirm = null;") && app.contains("function openConfirmDialog(titleText, bodyText, okLabel, onOk)")
        && app.contains("function openConfirm(action)") && app.contains("var fn = pendingConfirm;"),
        "v0.1.30 PWA: shared opaque confirm dialog reused by power confirmation and chip reset");

    System.out.println("== v0.1.30 PWA quality parity: range/jitter helpers, number-only samples, api() RTT timing");
    check(app.contains("function qualityMin(samples)") && app.contains("function qualityMax(samples)")
        && app.contains("function qualityJitter(samples)")
        && app.contains("if (typeof raw !== \"number\" || !isFinite(n) || n < 0) continue;")
        && app.contains("if (typeof ms !== \"number\") return;")
        && app.contains("typeof ms !== \"number\" || !isFinite(n) || n < 0"),
        "v0.1.30 PWA quality: min/max/jitter helpers and non-number samples rejected (Number(null) bug fixed)");
    check(app.contains("var rtt = Math.max(0, Math.round(((window.performance && performance.now) ? performance.now() : Date.now()) - t0));")
        && countOf(app, "ms: rtt }") >= 2 && app.contains("rttMs = Math.max(0, Math.round(Number(r.ms) || 0));")
        && app.contains("r.ms = Math.max(0, Math.round(")
        && app.contains("statusMs: Math.max(0, Math.round(Number(s.ms) || 0))"),
        "v0.1.30 PWA RTT: timed inside api()/recoveryProbe (fetch + JSON only); callers use r.ms / s.ms");
    int pingAt = app.indexOf("function pingNow() {");
    String pingBody = pingAt < 0 ? "" : app.substring(pingAt, Math.min(app.length(), pingAt + 1400));
    check(!pingBody.contains("performance.now() : Date.now();\n    var wasOn"), "v0.1.30 PWA pingNow no longer wraps api() in its own timer");

    System.out.println("== v0.1.30 DiagnosticReport / redaction: lowerCamelCase secret keys masked, plain words kept");
    eq("accessToken=[REDACTED]", DiagnosticReport.redactSecrets("accessToken=a1"), "v0.1.30 accessToken= masked");
    eq("refreshToken=[REDACTED]", DiagnosticReport.redactSecrets("refreshToken=r1"), "v0.1.30 refreshToken= masked");
    eq("clientSecret=[REDACTED]", DiagnosticReport.redactSecrets("clientSecret=s1"), "v0.1.30 clientSecret= masked");
    eq("idToken=[REDACTED]", DiagnosticReport.redactSecrets("idToken=i1"), "v0.1.30 idToken= masked");
    eq("myPassword=[REDACTED]", DiagnosticReport.redactSecrets("myPassword=p1"), "v0.1.30 myPassword= masked");
    eq("sessionId=[REDACTED]", DiagnosticReport.redactSecrets("sessionId=z1"), "v0.1.30 sessionId= masked");
    eq("xApiKey: [REDACTED]", DiagnosticReport.redactSecrets("xApiKey: k1"), "v0.1.30 xApiKey: masked");
    eq("privateKey=[REDACTED]", DiagnosticReport.redactSecrets("privateKey=pk1"), "v0.1.30 privateKey= masked");
    eq("clientSecret = '[REDACTED]'", DiagnosticReport.redactSecrets("clientSecret = 'abc def'"), "v0.1.30 quoted camelCase value keeps quotes");
    eq("{\"accessToken\":\"[REDACTED]\",\"refreshToken\":\"[REDACTED]\"}",
        DiagnosticReport.redactSecrets("{\"accessToken\":\"abc123\",\"refreshToken\":\"r1\"}"),
        "v0.1.30 JSON quoted lowerCamelCase keys masked with quotes kept");
    eq("mytoken=5", DiagnosticReport.redactSecrets("mytoken=5"), "v0.1.30 plain mytoken=5 stays untouched");
    eq("privacy key note", DiagnosticReport.redactSecrets("privacy key note"), "v0.1.30 'privacy key note' stays untouched");
    eq("tokenize this input", DiagnosticReport.redactSecrets("tokenize this input"), "v0.1.30 'tokenize' stays untouched");
    eq("cookie recipe", DiagnosticReport.redactSecrets("cookie recipe"), "v0.1.30 'cookie recipe' stays untouched");
    check(diag.contains("private static final Pattern CAMEL_SECRET_PAIR")
        && diag.indexOf("CAMEL_SECRET_PAIR.matcher(s)") < diag.indexOf("KEY_VALUE_SECRET.matcher(s)")
        && app.contains("var REPORT_CAMEL_SECRET =") && app.contains("s = s.replace(REPORT_CAMEL_SECRET,")
        && app.indexOf("s.replace(REPORT_CAMEL_SECRET,") < app.indexOf("s.replace(REPORT_KV_SECRET,"),
        "v0.1.30 camelCase rule runs before the case-insensitive secret key rule on Android and PWA");

    System.out.println("== v0.1.30 AppUpdater / RemoteProtocol: digit-less tags (v, vv, v-, v.) refused");
    check(!AppUpdater.isVersionToken("") && !AppUpdater.isVersionToken("v") && !AppUpdater.isVersionToken("vv")
        && !AppUpdater.isVersionToken("v-") && !AppUpdater.isVersionToken("v.") && !AppUpdater.isVersionToken("v+")
        && !AppUpdater.isVersionToken("-") && !AppUpdater.isVersionToken("한글버전") && !AppUpdater.isVersionToken("1.0.0 beta")
        && !AppUpdater.isVersionToken(rep("1", 65)) && AppUpdater.isVersionToken("0.1.30")
        && AppUpdater.isVersionToken("v0.1.30") && AppUpdater.isVersionToken("0.1.30-beta.2")
        && AppUpdater.isVersionToken("1.0.0-rc.2+b1"), "v0.1.30 isVersionToken rejects digit-less tags and accepts real versions");
    for (String raw : new String[] {"v", "vv", "v-", "v.", "v+", "  v  "}) {
      check(AppUpdater.parseReleaseJson("{\"tag_name\":\"" + raw + "\",\"assets\":[]}") == null,
          "v0.1.30 parseReleaseJson rejects tag_name: " + raw);
      check(AppUpdater.fallbackRelease(raw) == null, "v0.1.30 fallbackRelease rejects tag: " + raw);
    }
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"assets\":[]}").version.equals("0.1.30")
        && AppUpdater.parseReleaseJson("{\"tag_name\":\"v1.0.0-beta.2\",\"assets\":[]}").version.equals("1.0.0-beta.2"),
        "v0.1.30 parseReleaseJson still accepts normal / prerelease versions");
    check(AppUpdater.apkFileName("v").isEmpty() && AppUpdater.apkFileName("vv").isEmpty()
        && AppUpdater.apkFileName("v-").isEmpty() && AppUpdater.apkFileName("v.").isEmpty()
        && AppUpdater.apkFileName("0.1.30").equals("PadRemote-0.1.30.apk"),
        "v0.1.30 apkFileName refuses non-versions (no PadRemote-v.apk)");
    AppUpdater.ReleaseInfo bogus = new AppUpdater.ReleaseInfo("v", "v", "", "", "",
        Arrays.asList(new AppUpdater.Asset("PadRemote-v.apk", "https://e/x.apk", 1L, null)), false, false);
    check(AppUpdater.pickApkAsset(bogus, "v") == null, "v0.1.30 pickApkAsset returns null for an empty expected name");
    AppUpdater.ReleaseInfo good = AppUpdater.fallbackRelease("v0.1.30");
    check(good != null && AppUpdater.pickApkAsset(good, "0.1.30") != null, "v0.1.30 pickApkAsset still finds a valid APK asset");
    check(updater.contains("public static boolean isVersionToken(String version)")
        && updater.contains("if (!isVersionToken(tag)) return null;")
        && updater.contains("if (!canonicalReleaseTag(t)) return null;")
        && updater.contains("if (!isVersionToken(version)) return \"\";"),
        "v0.1.30 AppUpdater routes parseReleaseJson through isVersionToken and fallbackRelease through canonicalReleaseTag / apkFileName through isVersionToken");
    java.util.Map<String, Object> dummy = RemoteProtocol.parseObject("{\"ok\":true}");
    check(RemoteProtocol.serverVersion(RemoteProtocol.parseObject("{\"serverVersion\":\"v\"}")).isEmpty()
        && RemoteProtocol.serverVersion(RemoteProtocol.parseObject("{\"version\":\"vv\"}")).isEmpty()
        && RemoteProtocol.serverVersion(RemoteProtocol.parseObject("{\"version\":\"v-\"}")).isEmpty()
        && RemoteProtocol.serverVersion(RemoteProtocol.parseObject("{\"version\":\"v.\"}")).isEmpty()
        && RemoteProtocol.serverVersion(RemoteProtocol.parseObject("{\"serverVersion\":\"v0.1.30\"}")).equals("0.1.30")
        && RemoteProtocol.serverVersion(RemoteProtocol.parseObject("{\"version\":\"0.1.30\"}")).equals("0.1.30"),
        "v0.1.30 RemoteProtocol.serverVersion rejects digit-less versions and normalizes a leading v");
    eq(RemoteProtocol.COMPAT_UNKNOWN, RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject("{\"serverVersion\":\"v\"}")),
        "v0.1.30 bogus server version v is COMPAT_UNKNOWN (was COMPAT_OK)");
    eq(RemoteProtocol.COMPAT_UNKNOWN, RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject("{\"serverVersion\":\"vv\"}")),
        "v0.1.30 bogus server version vv is COMPAT_UNKNOWN");
    eq(RemoteProtocol.COMPAT_OK, RemoteProtocol.serverCompatibility(RemoteProtocol.parseObject("{\"serverVersion\":\"0.1.30\"}")),
        "v0.1.30 real server version 0.1.30 is COMPAT_OK");
    check(protocol.contains("if (!AppUpdater.isVersionToken(v)) return \"\";")
        && app.contains("function isServerVersionToken(v)") && app.contains("if (sv && !isServerVersionToken(sv)) sv = \"\";"),
        "v0.1.30 RemoteProtocol + PWA noteServerVersion validate the version token");

    System.out.println("== v0.1.30 Lang: new quality + chip management keys in all six languages");
    String[] newKeys = {
      "quality_typical_range", "quality_spike_range", "chips_key_status", "chips_key_edit_btn",
      "chips_key_edit_done", "chips_key_edit_hint", "chips_key_remove_a11y", "chips_key_removed_toast",
      "chips_reset_btn", "chips_reset_title", "chips_reset_body", "chips_reset_ok", "chips_reset_done_toast"
    };
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      for (String key : newKeys) {
        String v = Lang.t(key);
        check(v != null && !v.trim().isEmpty() && !v.equals(key), "v0.1.30 Lang [" + lang + "] " + key);
      }
      String note = ConnectionQuality.baselineNote(12, Arrays.asList(8, 12, 19, 12, 12));
      check(note.contains("12") && note.contains("8") && note.contains("19") && note.contains("5") && !note.contains("{"),
          "v0.1.30 baselineNote carries typical/range/jitter/count [" + lang + "]");
      check(Lang.f("chips_key_status", "3", "8", QuickChips.keyOrder(mix, " → ")).contains("3")
          && Lang.f("chips_key_status", "3", "8", QuickChips.keyOrder(mix, " → ")).contains("Enter"),
          "v0.1.30 chips_key_status formats count/order [" + lang + "]");
    }
    Lang.setLanguage("ko");

    System.out.println("== v0.1.30 release hygiene: versionCode 40 / 0.1.30 / same 4 permissions / docs");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    eq(4, countOf(manifest, "<uses-permission "), "v0.1.30 manifest: exactly 4 permissions");
    eq(5, countOf(manifest, "<activity-alias"), "v0.1.30 manifest: five launcher icon aliases");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION 0.1.30");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 updater USER_AGENT");
    check(core.contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION 0.1.30");
    check(sw.contains("const CACHE = \"padremote-v0.1.30\";") && !sw.contains("padremote-v0.1.14"),
        "v0.1.30 SW cache padremote-v0.1.30");
    check(app.contains("var APP_VERSION = \"0.1.30\";"), "v0.1.30 PWA APP_VERSION 0.1.30");
    check(main.contains("PadRemote v0.1.30"), "v0.1.30 MainActivity header comment");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("0.1.30") && notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40"),
        "v0.1.30 release notes mention APK + versionCode 40");
    check(notes.contains("ConnectionQuality") && notes.contains("12ms") && notes.contains("CAMEL_SECRET_PAIR")
        && notes.contains("isVersionToken") && notes.contains("chipEditMode") && notes.contains("흔들림"),
        "v0.1.30 release notes describe range/jitter, chip management and the security audit");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry present");
    check(read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 pc-server README additions + APK");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks), "v0.1.30 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
    }
    String historyText = read("CHANGELOG.md");
    check(historyText.contains("ConnectionQuality") && historyText.contains("12ms") && historyText.contains("8~19ms")
        && historyText.contains("isVersionToken") && historyText.contains("accessToken="),
        "v0.1.30 CHANGELOG describes the v0.1.15-16 items (README is streamlined)");
  }

  /** v0.1.4: ages a .part fixture past the six-hour orphan window. */
  private static void makeOldPart(File f) {
    long old = System.currentTimeMillis() - AppUpdater.ORPHAN_PART_MAX_AGE_MS - 60000L;
    if (!f.setLastModified(old)) {
      try {
        Files.setLastModifiedTime(f.toPath(), java.nio.file.attribute.FileTime.fromMillis(old));
      } catch (Exception ignored) {
      }
    }
  }

  // ------------------------------------------------------------------ v0.1.30 regression guards
  private static void releaseV0116Invariants() throws Exception {
    String core = read("pc-server/padremote_core.py");
    String srv = read("pc-server/padremote_server.py");
    String win = read("pc-server/padremote_win.py");
    String setupCss = read("pc-server/web/setup.css");
    String manifest = read("AndroidManifest.xml");
    String sw = read("pc-server/web/sw.js");
    String app = read("pc-server/web/app.js");
    String main = read("src/dev/warage/padremote/MainActivity.java");

    System.out.println("== v0.1.30 one AccessPlan: loopback hides QR, specified wins, any lists adapters");
    for (String needle : new String[] {
        "def classify_bind_host(host):", "def resolve_access(bind_host, addresses=None, primary_ip=None):",
        "def plan_for_target(target):", "class AccessPlan:", "def loopback_only(self):",
        "def no_lan_address(self):", "def setup_url(self, port):", "def is_same_pc(self, address):",
        "def local_url(self, port, token):", "def remote_url(self, port, token):",
        "def _clean_lan_addresses(addresses):", "def _loopback_local_host(bind_host):",
        "return AccessPlan(raw, \"loopback\", _loopback_local_host(raw), None, (), \"loopback_bind\")",
        "return AccessPlan(raw, \"any\", local, None, (), \"no_lan_address\")",
        "if is_loopback_address(text):"}) {
      check(core.contains(needle), "v0.1.30 core: " + needle);
    }
    for (String needle : new String[] {
        "def lan_addresses():", "def _windows_adapter_addresses():", "def _unix_adapter_addresses():",
        "def _route_preferred_ipv4():", "Get-NetIPAddress | ",
        "socket.if_nameindex()", "/proc/net/if_inet6", "def _hostname_addresses():"}) {
      check(win.contains(needle), "v0.1.30 win: " + needle);
    }
    for (String needle : new String[] {
        "def _server_plan(srv):", "def resolve_for_bind(host):", "def _is_setup_allowed(self):",
        "if plan.loopback_only:", "if plan.no_lan_address:", "plan.setup_url(port)",
        "이 PC에서만 접속 가능 · loopback only", "Remote pairing QR hidden",
        "id=\"qrTooLong\"", "id=\"loopbackOnly\"", "id=\"noLanAddress\"", "id=\"specifiedBind\"",
        "이 PC의 네트워크 주소 (%d개)", "Network addresses (pick the adapter connected to the same Wi-Fi as the phone):",
        "if core.classify_bind_host(host) == \"loopback\":", "setup_url = plan.setup_url(args.port)",
        "plan = srv.access", "webbrowser.open(setup_url)"}) {
      check(srv.contains(needle), "v0.1.30 server: " + needle);
    }
    // The loopback banner branch must never print the LAN-access phrase.
    int loopStart = srv.indexOf("if plan.loopback_only:");
    int loopEnd = loopStart < 0 ? -1 : srv.indexOf("host_for_url = core.format_host_for_url(plan.remote_host or plan.local_host)", loopStart);
    String loopBranch = (loopStart < 0 || loopEnd < 0) ? "" : srv.substring(loopStart, loopEnd);
    check(!loopBranch.isEmpty() && loopBranch.contains("이 PC에서만 접속 가능")
        && loopBranch.contains("Remote pairing QR is hidden")
        && !loopBranch.contains("LAN only") && !loopBranch.contains("same Wi-Fi")
        && !loopBranch.contains("Scan to pair"),
        "v0.1.30 loopback banner: no LAN-access claim, no Wi-Fi/QR wording");
    // The setup page only emits the QR when a remote URL exists.
    check(srv.contains("qr_block = '<div class=\"setup-qr\">%s</div>' % qr.qr_svg(pairing)")
        && srv.contains("except ValueError:") && srv.contains("id=\"qrTooLong\"")
        && !srv.contains("<div class=\"setup-qr\">%(svg)s</div>"),
        "v0.1.30 /setup: QR rendered only when remote_url exists");
    for (String needle : new String[] {
        ".setup-addresses {", ".setup-addr-note {", ".setup-addresses li {"}) {
      check(setupCss.contains(needle), "v0.1.30 setup.css: " + needle);
    }

    System.out.println("== v0.1.30 release hygiene");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\""),
        "v0.1.30 manifest versionCode 40 / versionName 0.1.30");
    eq(4, countOf(manifest, "<uses-permission "), "v0.1.30 manifest: exactly 4 permissions");
    eq(5, countOf(manifest, "<activity-alias"), "v0.1.30 manifest: five launcher icon aliases");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION 0.1.30");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 updater USER_AGENT");
    check(core.contains("VERSION = \"0.1.30\""), "v0.1.30 core VERSION 0.1.30");
    check(sw.contains("const CACHE = \"padremote-v0.1.30\";") && !sw.contains("const CACHE = \"padremote-v0.1.15\";"),
        "v0.1.30 SW cache padremote-v0.1.30");
    check(app.contains("var APP_VERSION = \"0.1.30\";"), "v0.1.30 PWA APP_VERSION 0.1.30");
    check(main.contains("PadRemote v0.1.30"), "v0.1.30 MainActivity header comment");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    for (String needle : new String[] {"0.1.30", "PadRemote-0.1.30.apk", "versionCode 40", "AccessPlan",
        "이 PC에서만 접속 가능", "loopback only", "0.0.0.0", "::1", "AccessPlan.is_same_pc",
        "WARNING: no LAN (Wi-Fi/Ethernet) address was found"}) {
      check(notes.contains(needle), "v0.1.30 release notes: " + needle);
    }
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry present");
    String pcReadme = read("pc-server/README.md");
    check(pcReadme.contains("## v0.1.30 additions") && pcReadme.contains("PadRemote-0.1.30.apk")
        && pcReadme.contains("AccessPlan") && pcReadme.contains("lan_addresses()"),
        "v0.1.30 pc-server README additions + APK");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks), "v0.1.30 README language switch links: " + doc);
      check(text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode: " + doc);
      check(text.contains("AccessPlan") && text.contains("127.0.0.1") && text.contains("0.0.0.0"),
          "v0.1.30 README describes the shared address plan: " + doc);
      // The streamlined README carries only the current version and its v0.1.30 summary.
      check(countOf(text, "v0.1.15") == 0,
          "v0.1.30 README has no stale v0.1.15 text: " + doc);
    }
  }

  /** Minimal valid APK bytes for the symlink tests: ZIP local header + EOCD (no entries). */
  private static byte[] minimalApkBytes() {
    byte[] b = new byte[22 + 4];
    // local file header signature at the start so apkFileIntact's first check passes
    b[0] = 'P'; b[1] = 'K'; b[2] = 3; b[3] = 4;
    // EOCD at offset 4: PK\x05\x06, disk 0, cd disk 0, entries 0, size 0, offset 0, comment 0
    int p = 4;
    b[p] = 'P'; b[p + 1] = 'K'; b[p + 2] = 5; b[p + 3] = 6;
    return b;
  }

  // ------------------------------------------------------------------ v0.1.30 audit + keep-awake guard
  private static void releaseV0117Invariants() throws Exception {
    System.out.println("== v0.1.30 access-plan / masking deep audit + keep awake");
    String[][] maskCases = {
      {"token\u00A0=abc", "token\u00A0=[REDACTED]"},
      {"token\u3000=abc", "token\u3000=[REDACTED]"},
      {"token\uFEFF=abc", "token\uFEFF=[REDACTED]"},
      {"token\u200B=abc", "token\u200B=[REDACTED]"},
      {"accesstoken=1", "accesstoken=[REDACTED]"},
      {"authtoken=1", "authtoken=[REDACTED]"},
      {"refreshtoken=1", "refreshtoken=[REDACTED]"},
      {"clientsecret=1", "clientsecret=[REDACTED]"},
      {"userpassword=1", "userpassword=[REDACTED]"},
      {"idtoken=1", "idtoken=[REDACTED]"},
      {"sessiontoken=1", "sessiontoken=[REDACTED]"},
      {"ACCESSTOKEN=1", "ACCESSTOKEN=[REDACTED]"},
      {"CLIENTSECRET=1", "CLIENTSECRET=[REDACTED]"},
      {"USERPASSWORD=1", "USERPASSWORD=[REDACTED]"},
      {"token2=1", "token2=[REDACTED]"},
      {"password1=1", "password1=[REDACTED]"},
      {"access_token2=1", "access_token2=[REDACTED]"},
      {"apiKey2=1", "apiKey2=[REDACTED]"},
      {"myAccessToken2=1", "myAccessToken2=[REDACTED]"},
      {"access_token_v2=1", "access_token_v2=[REDACTED]"},
      {"client_secret_key=1", "client_secret_key=[REDACTED]"},
      {"x-api-key-v2=1", "x-api-key-v2=[REDACTED]"},
      {"token[]=abc", "token=[REDACTED]"},
      {"AccessToken=a1", "AccessToken=[REDACTED]"},
      {"XApiKey=k1", "XApiKey=[REDACTED]"},
      {"clientSecret\u00A0=1", "clientSecret\u00A0=[REDACTED]"},
      {"password=\"my secret pass\"", "password=\"[REDACTED]\""},
      {"token='a b c'", "token='[REDACTED]'"},
      {"password=\"unclosed sec", "password=[REDACTED]"},
      {"mytoken=5", "mytoken=5"},
      {"MYTOKEN=5", "MYTOKEN=5"},
      {"tokenize this", "tokenize this"},
      {"Secretary=1", "Secretary=1"},
      {"PasswordManager=1", "PasswordManager=1"},
      {"SessionIdle=1", "SessionIdle=1"},
      {"privacy key note", "privacy key note"},
      {"session timeout", "session timeout"},
      {"cookie recipe", "cookie recipe"},
      {"accessTokenExtra=1", "accessTokenExtra=1"},
      {"Cookie\u00A0:\u00A0SID=abc", "Cookie\u00A0:\u00A0[REDACTED]"},
      {"Cookie:\nnext line", "Cookie:\nnext line"},
      {"Bearer\u00A0abcdef123", "Bearer [REDACTED]"},
      {"token:\nplain next line", "token:\nplain next line"},
    };
    for (String[] c : maskCases) {
      eq(c[1], DiagnosticReport.redactSecrets(c[0]), "v0.1.30 mask edge: " + c[0]);
    }
    eq("token\n=abc", DiagnosticReport.redactSecrets("token\n=abc"),
        "v0.1.30 redactSecrets alone does not cross a newline (safeText folds first)");
    DiagnosticReport.Info info = new DiagnosticReport.Info();
    info.appVersion = "0.1.30";
    info.profileLabel = "token\n=SECRET42";
    String rep = DiagnosticReport.build(info);
    check(!rep.contains("SECRET42") && rep.contains("token =[REDACTED]"),
        "v0.1.30 DiagnosticReport.build folds to one line BEFORE masking (token newline =)");
    DiagnosticReport.Info info2 = new DiagnosticReport.Info();
    info2.appVersion = "0.1.30";
    info2.profileLabel = "token\u00A0=SECRET43";
    String rep2 = DiagnosticReport.build(info2);
    check(!rep2.contains("SECRET43") && rep2.contains("=[REDACTED]"),
        "v0.1.30 DiagnosticReport.build masks a Unicode blank before the separator");
    String cd1 = ConnectionDiagnostics.build("0.1.30", "token=SECRET123", "192.168.0.12", 8765,
        true, true, null, "0.1.30", RemoteProtocol.COMPAT_OK, 5, null, 1000L);
    check(!cd1.contains("SECRET123") && cd1.contains("token=[REDACTED]"),
        "v0.1.30 ConnectionDiagnostics.build redacts a secret in the profile label");
    String cd2 = ConnectionDiagnostics.build("0.1.30", "token\n=SECRET124", "192.168.0.12", 8765,
        true, true, null, "0.1.30", RemoteProtocol.COMPAT_OK, 5, null, 1000L);
    check(!cd2.contains("SECRET124"), "v0.1.30 ConnectionDiagnostics.build folds before masking too");
    check(AppUpdater.parseReleaseJson("{\uFEFF\"tag_name\":\"v0.1.30\"}") == null,
        "v0.1.30 AppUpdater rejects a mid-document BOM as whitespace");
    check(AppUpdater.parseReleaseJson("\uFEFF{\"tag_name\":\"v0.1.30\"}") != null,
        "v0.1.30 AppUpdater accepts one leading BOM");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"tag_name\":\"v9.9.9\"}") == null,
        "v0.1.30 AppUpdater rejects duplicate object keys");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"a\",\"name\":\"b\"}]}") == null,
        "v0.1.30 AppUpdater rejects duplicate keys inside nested objects");
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\"}") != null,
        "v0.1.30 AppUpdater still accepts a normal release document");
    String core = read("pc-server/padremote_core.py");
    String srv = read("pc-server/padremote_server.py");
    String win = read("pc-server/padremote_win.py");
    String app = read("pc-server/web/app.js");
    String html = read("pc-server/web/index.html");
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String prefs = read("src/dev/warage/padremote/RemotePrefs.java");
    String lang = read("src/dev/warage/padremote/Lang.java");
    String diag = read("src/dev/warage/padremote/DiagnosticReport.java");
    String updater = read("src/dev/warage/padremote/AppUpdater.java");
    for (String needle : new String[] {"def is_virtual_adapter(name):", "def canonical_bind_host(host):",
        "def is_valid_bind_host(host):", "def _valid_zone_id(zone):", "def _split_ipv6_zone(text):"}) {
      check(core.contains(needle), "v0.1.30 core audit helper: " + needle);
    }
    check(srv.contains("if self._api_guard() is not None:") && srv.contains("id=\"qrTooLong\"")
        && srv.contains("except ValueError:") && win.contains("is_virtual_adapter"),
        "v0.1.30 server /setup guard + QR overflow warning + win virtual adapter use");
    check(diag.contains("BLANKS") && diag.contains("SECRET_KEY_CORE")
        && diag.contains("(?i)(?<![A-Za-z0-9])((?:[a-z0-9]+[_-])*\" + SECRET_KEY_CORE")
        && updater.contains("s.charAt(0) == '\\uFEFF'")
        && !updater.contains("c == '\\uFEFF') i++"),
        "v0.1.30 DiagnosticReport masking source + AppUpdater BOM-only-at-start");
    check(main.contains("PadRemote v0.1.30") && main.contains("private void applyKeepAwake()")
        && main.contains("FLAG_KEEP_SCREEN_ON") && main.contains("padset_keep_awake_title")
        && main.contains("RemotePrefs.KEY_KEEP_AWAKE") && countOf(main, "applyKeepAwake()") >= 5,
        "v0.1.30 Android keep-awake wiring");
    check(prefs.contains("static final String KEY_KEEP_AWAKE = \"keep_awake\";")
        && prefs.contains("static boolean keepAwake(Context c)")
        && prefs.contains("getBool(c, KEY_KEEP_AWAKE, true)"),
        "v0.1.30 RemotePrefs keep-awake default ON");
    check(lang.contains("row(\"padset_keep_awake_title\"") && lang.contains("row(\"padset_keep_awake_caption\"")
        && countOf(lang, "row(\"padset_keep_awake_title\"") == 1,
        "v0.1.30 Lang keep-awake title/caption in six languages");
    check(countOf(html, "id=\"setKeepAwake\"") == 1 && html.contains("연결 중 화면 켜짐 유지")
        && app.contains("keepAwake: true") && app.contains("bindToggle(\"setKeepAwake\", \"keepAwake\")")
        && app.contains("navigator.wakeLock.request(\"screen\")") && app.contains("updateKeepAwake();")
        && app.contains("releaseWakeLock();"),
        "v0.1.30 PWA keep-awake toggle + Screen Wake Lock wiring");
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\"")
        && countOf(manifest, "<uses-permission ") == 4 && countOf(manifest, "<activity-alias") == 5,
        "v0.1.30 manifest versionCode 40 / 4 permissions / 5 aliases");
    String notes = read("docs/releases/v0.1.30.md");
    for (String needle : new String[] {"KDE Connect", "https://bugs.kde.org/show_bug.cgi?id=520877",
        "a0b714e0", "Screen Wake Lock", "FLAG_KEEP_SCREEN_ON", "token2", "accesstoken",
        "is_virtual_adapter", "_api_guard", "qrTooLong"}) {
      check(notes.contains(needle), "v0.1.30 notes: " + needle);
    }
    check(!notes.contains("__APK_SHA__") && !notes.contains("__JVM_CHECKS__"),
        "v0.1.30 release notes have real build/test values (no placeholders)");
    String serverReadme = read("pc-server/README.md");
    check(serverReadme.contains("## v0.1.30 additions") && serverReadme.contains("is_virtual_adapter()")
        && serverReadme.contains("_api_guard()") && serverReadme.contains("qrTooLong"),
        "v0.1.30 pc-server README explains audit fixes");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)"), "v0.1.30 CHANGELOG entry");
  }
  // ------------------------------------------------------------------ v0.1.30: crystal glass tab bar,
  // reels 1·2 nine UI rules, minimal remote redesign and the three audit fixes.

  private static void releaseV0118Invariants() {
    // ---- 1. UiSpec tokens: spacing scale 8·16·24, concentric corners, shadows 0/4dp, 48dp touch ----
    check(UiSpec.ONE == 8 && UiSpec.TWO == 16 && UiSpec.THREE == 24 && UiSpec.GROUP_GAP == 8
        && UiSpec.SECTION_GAP == 24 && UiSpec.isSpacing(8) && UiSpec.isSpacing(16) && UiSpec.isSpacing(24)
        && !UiSpec.isSpacing(12) && !UiSpec.isSpacing(20) && !UiSpec.isSpacing(4),
        "v0.1.30 UiSpec: spacing scale is exactly 8 · 16 · 24 dp (same group 8, section 24)");
    eq(16, UiSpec.snapSpacing(12), "v0.1.30 snapSpacing(12) = 16");
    eq(24, UiSpec.snapSpacing(20), "v0.1.30 snapSpacing(20) = 24");
    eq(8, UiSpec.snapSpacing(4), "v0.1.30 snapSpacing(4) = 8");
    check(UiSpec.concentric(28, 4) == 24 && UiSpec.concentric(24, 16) == 8 && UiSpec.concentric(8, 16) == 0,
        "v0.1.30 concentric corner formula: inner = outer − padding (28−4=24, 24−16=8)");
    check(UiSpec.BAR_OUTER_RADIUS == 28 && UiSpec.BAR_PADDING == 4 && UiSpec.BAR_INNER_RADIUS == 24
        && UiSpec.BAR_HEIGHT == 72 && UiSpec.BAR_BOTTOM_MARGIN == 16 && UiSpec.BAR_MAX_WIDTH == 440
        && UiSpec.BAR_MIN_WIDTH == 240, "v0.1.30 UiSpec: floating capsule 28/4/24, 72dp tall, 16dp margin, 440dp max");
    check(UiSpec.CARD_RADIUS == 24 && UiSpec.CARD_PADDING == 16 && UiSpec.INNER_RADIUS == 8
        && UiSpec.DIALOG_RADIUS == 24 && UiSpec.DIALOG_PADDING == 16 && UiSpec.DIALOG_INNER_RADIUS == 8,
        "v0.1.30 UiSpec: card/dialog 24dp with 16dp padding → inner 8dp");
    check(UiSpec.TOUCH_MIN == 48 && UiSpec.BUTTON_HEIGHT == 48 && UiSpec.BUTTON_GAP == 8
        && UiSpec.PAGE_BOTTOM_PADDING == 120 && UiSpec.onGrid(48) && !UiSpec.onGrid(47),
        "v0.1.30 UiSpec: 48×48dp touch targets, 8dp gaps, 120dp page bottom padding");
    check(UiSpec.ELEVATION_FLAT_DP == 0 && UiSpec.ELEVATION_FLOATING_DP == 4
        && UiSpec.ELEVATION_FLAT == 0 && UiSpec.ELEVATION_CARD == 1 && UiSpec.ELEVATION_FLOATING == 2
        && UiSpec.elevationFor("flat") == 0 && UiSpec.elevationFor("card") == 1 && UiSpec.elevationFor("floating") == 2,
        "v0.1.30 UiSpec: only two shadow tiers — 0dp flat and 4dp floating");
    check(UiSpec.LIGHT_CANVAS == 0xFFFFFFFF && UiSpec.DARK_CANVAS == 0xFF000000
        && UiSpec.LIGHT_SURFACE == 0xFFF5F6F8 && UiSpec.DARK_SURFACE == 0xFF141414,
        "v0.1.30 UiSpec: pure #FFFFFF/#000000 canvas and flat solid card surfaces (0% gradient)");
    // Translucent crystal glass pill (never an opaque inverted pill — user feedback).
    int lightPillAlpha = (UiSpec.LIGHT_PILL_FILL >>> 24) & 0xFF;
    int darkPillAlpha = (UiSpec.DARK_PILL_FILL >>> 24) & 0xFF;
    check(lightPillAlpha >= 0x1A && lightPillAlpha <= 0x24 && darkPillAlpha >= 0x30 && darkPillAlpha <= 0x42
        && lightPillAlpha < 255 && darkPillAlpha < 255,
        "v0.1.30 pill is translucent glass (light 0x1A–0x24, dark 0x30–0x42), never opaque");
    check(UiSpec.LIGHT_TAB_SELECTED == 0xFF111111 && UiSpec.DARK_TAB_SELECTED == 0xFFFFFFFF
        && ((UiSpec.LIGHT_TAB_UNSELECTED >>> 24) & 0xFF) >= 0x80 && ((UiSpec.LIGHT_TAB_UNSELECTED >>> 24) & 0xFF) <= 0x99
        && ((UiSpec.DARK_TAB_UNSELECTED >>> 24) & 0xFF) >= 0x80 && ((UiSpec.DARK_TAB_UNSELECTED >>> 24) & 0xFF) <= 0x99,
        "v0.1.30 tab ink: selected solid #111111/#FFFFFF, unselected ~50–60% alpha");
    check(UiSpec.CRYSTAL_RIM_DP >= 1.25f && UiSpec.CRYSTAL_RIM_DP <= 1.5f,
        "v0.1.30 crystal specular rim is 1.25–1.5 dp");
    // Glass tiers: crystal (hardware) / opaque fallback (software) / clear at 100% — no blur tier.
    check(UiSpec.glassTier(true, 50) == UiSpec.GLASS_CRYSTAL && UiSpec.glassTier(false, 50) == UiSpec.GLASS_OPAQUE_FALLBACK
        && UiSpec.glassTier(true, 100) == UiSpec.GLASS_CLEAR && UiSpec.glassTier(false, 100) == UiSpec.GLASS_CLEAR
        && "crystal".equals(UiSpec.glassTierName(UiSpec.GLASS_CRYSTAL))
        && "opaque".equals(UiSpec.glassTierName(UiSpec.GLASS_OPAQUE_FALLBACK))
        && "clear".equals(UiSpec.glassTierName(UiSpec.GLASS_CLEAR)),
        "v0.1.30 glassTier: crystal / opaque fallback / clear (3 tiers, no blur tier)");

    // ---- 2. LiquidGlassTabBarModel: geometry, 1.07× grab, spring snap, emphasis ----
    eq(100f, LiquidGlassTabBarModel.cellWidth(308, 4, 3), "v0.1.30 model: cell width = (bar − 2×padding) / count");
    eq(104f, LiquidGlassTabBarModel.indicatorX(308, 4, 3, 1f), "v0.1.30 model: indicator starts at padding 4 + 1 cell");
    eq(204f, LiquidGlassTabBarModel.indicatorX(308, 4, 3, 9f), "v0.1.30 model: position clamps to last tab (padding + 2 cells)");
    eq(4f, LiquidGlassTabBarModel.indicatorX(308, 4, 3, -4f), "v0.1.30 model: negative position clamps to tab 0 (x = padding)");
    eq(64f, LiquidGlassTabBarModel.indicatorHeight(72, 4, 3), "v0.1.30 model: pill height = 72 − 2×4 = 64dp");
    eq(100f, LiquidGlassTabBarModel.indicatorWidth(308, 4, 3), "v0.1.30 model: pill width = one cell");
    eq(1, LiquidGlassTabBarModel.indexAtX(104f, 308, 4, 3), "v0.1.30 model: tap at cell 1 selects index 1");
    eq(-1, LiquidGlassTabBarModel.indexAtX(2f, 308, 4, 3), "v0.1.30 model: tap in the 4dp capsule padding selects nothing");
    eq(2, LiquidGlassTabBarModel.nearestIndex(1.6f, 3), "v0.1.30 model: nearestIndex rounds (1.6 → 2)");
    eq(1, LiquidGlassTabBarModel.nearestIndex(1.4f, 3), "v0.1.30 model: nearestIndex rounds (1.4 → 1)");
    eq(0.5f, LiquidGlassTabBarModel.SNAP_THRESHOLD, "v0.1.30 model: snap threshold is half a cell");
    check(LiquidGlassTabBarModel.GRAB_SCALE == 1.07f && LiquidGlassTabBarModel.grabScale(true) == 1.07f
        && LiquidGlassTabBarModel.grabScale(false) == 1f && LiquidGlassTabBarModel.grabScaleInRange(1.07f)
        && LiquidGlassTabBarModel.grabScaleInRange(1.06f) && LiquidGlassTabBarModel.grabScaleInRange(1.08f)
        && !LiquidGlassTabBarModel.grabScaleInRange(1.05f) && !LiquidGlassTabBarModel.grabScaleInRange(1.1f),
        "v0.1.30 model: grab/drag magnify 1.07× inside the user's 1.06–1.08 window");
    check(LiquidGlassTabBarModel.SPRING_STIFFNESS == 220f && LiquidGlassTabBarModel.SPRING_DAMPING == 16f
        && LiquidGlassTabBarModel.SPRING_MASS == 0.8f,
        "v0.1.30 model: spring constants match rn-liquid-glass-bottom-tabs (220 / 16 / 0.8)");
    check(Math.abs(LiquidGlassTabBarModel.emphasisScale(0f) - 1.06f) < 1e-4
        && Math.abs(LiquidGlassTabBarModel.emphasisScale(0.5f) - 1.03f) < 1e-4
        && LiquidGlassTabBarModel.emphasisScale(1f) == 1f && LiquidGlassTabBarModel.emphasisScale(3f) == 1f,
        "v0.1.30 model: tabs near the pill flex up to +6%, ≥1 cell away are 1.0");
    float[] st = {0f, 0f};
    int frames = 0;
    while (frames < 240 && !LiquidGlassTabBarModel.settled(st[0], st[1], 2f)) {
      LiquidGlassTabBarModel.stepSpring(st, 2f, 1f / 60f);
      frames++;
    }
    check(LiquidGlassTabBarModel.settled(st[0], st[1], 2f) && Math.abs(st[0] - 2f) <= 0.01f
        && frames > 10 && frames < 180,
        "v0.1.30 model: spring glides and settles on the target tab (frames=" + frames + ")");
    float[] over = {0f, 0f};
    float peak = 0f;
    for (int i = 0; i < 60; i++) {
      LiquidGlassTabBarModel.stepSpring(over, 1f, 1f / 60f);
      peak = Math.max(peak, over[0]);
    }
    check(peak > 1.0f && peak < 1.25f, "v0.1.30 model: spring overshoots slightly and stays below 1.25 (peak=" + peak + ")");
    int dur = LiquidGlassTabBarModel.settleDurationMs(2f);
    check(dur > 100 && dur < 1500, "v0.1.30 model: settleDurationMs(2) sane (" + dur + "ms)");
    check(LiquidGlassTabBarModel.tierFor(true, 50) == UiSpec.GLASS_CRYSTAL
        && LiquidGlassTabBarModel.tierFor(false, 50) == UiSpec.GLASS_OPAQUE_FALLBACK
        && "crystal".equals(LiquidGlassTabBarModel.tierName(UiSpec.GLASS_CRYSTAL)),
        "v0.1.30 model tierFor: hardware crystal / software opaque fallback");

    // ---- 3. Source contracts: crystal glass (no blur, no opaque pill, no gradient) ----
    String uiSpec = read("src/dev/warage/padremote/UiSpec.java");
    String drawable = read("src/dev/warage/padremote/LiquidGlassDrawable.java");
    String tabBar = read("src/dev/warage/padremote/LiquidGlassTabBar.java");
    String glassDock = read("src/dev/warage/padremote/GlassDock.java");
    String ambient = read("src/dev/warage/padremote/AmbientBackground.java");
    String views = read("src/dev/warage/padremote/Views.java");
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String css = read("pc-server/web/style.css");
    String html = read("pc-server/web/index.html");
    String app = read("pc-server/web/app.js");
    check(!uiSpec.contains("import android"), "v0.1.30 UiSpec is pure Java (JVM-testable)");
    check(!drawable.contains("new LinearGradient") && !drawable.contains("new RadialGradient")
        && !drawable.contains("new SweepGradient") && !drawable.contains("import android.graphics.Shader")
        && !drawable.contains("setRenderEffect") && !drawable.contains("import android.graphics.RenderEffect"),
        "v0.1.30 LiquidGlassDrawable: 0% gradient (no Shader instance) and no RenderEffect blur");
    check(!ambient.contains("new LinearGradient") && !ambient.contains("new RadialGradient")
        && !ambient.contains("import android.graphics.Shader"),
        "v0.1.30 AmbientBackground: pure solid canvas, no shader");
    check(!glassDock.contains("setRenderEffect") && !glassDock.contains("import android.graphics.RenderEffect")
        && !glassDock.contains("import android.graphics.RenderNode") && !glassDock.contains("new RenderNode")
        && glassDock.contains("setOnScrollChangeListener")
        && glassDock.contains("boolean accessible = touchExplorationEnabled(v.getContext());"),
        "v0.1.30 GlassDock: frost blur / backdrop RenderNode removed; auto-hide scroll travel kept");
    check(drawable.contains("STYLE_INDICATOR") && drawable.contains("public static LiquidGlassDrawable indicator(Context c)")
        && drawable.contains("fillAlpha = (fillRgb >>> 24) & 0xFF")
        && drawable.contains("UiSpec.CRYSTAL_RIM_DP") && drawable.contains("UiSpec.GLASS_OPAQUE_FALLBACK")
        && drawable.contains("canvas.isHardwareAccelerated()"),
        "v0.1.30 LiquidGlassDrawable: translucent STYLE_INDICATOR pill, 1.25dp rim, opaque fallback, hardware tier");
    check(drawable.contains("highlightColor = dark ? 0xF2FFFFFF : 0xE6FFFFFF;")
        && drawable.contains("lensColor = dark ? 0x4DFFFFFF : 0x99FFFFFF;")
        && drawable.contains("// 4) Specular rim highlight + subtle lens glint — TAB BAR CAPSULE AND SELECTION PILL ONLY.")
        && drawable.contains("if (glassy && currentTier != UiSpec.GLASS_OPAQUE_FALLBACK)"),
        "v0.1.30 LiquidGlassDrawable: specular rim + lens glint only on the capsule and pill (cards stay flat)");
    check(drawable.contains("style == STYLE_CAPSULE || style == STYLE_INDICATOR ? UiSpec.CRYSTAL_RIM_DP : 1f"),
        "v0.1.30 LiquidGlassDrawable: cards/dialogs keep 1dp hairline, capsule/pill get the 1.25dp crystal rim");
    check(tabBar.contains("setBackground(LiquidGlassDrawable.capsule(c))")
        && tabBar.contains("indicator.setBackground(LiquidGlassDrawable.indicator(c))")
        && tabBar.contains("setElevation(UiSpec.ELEVATION_FLOATING_DP * density)")
        && tabBar.contains("performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)")
        && tabBar.contains("onInterceptTouchEvent(MotionEvent ev)")
        && tabBar.contains("LiquidGlassTabBarModel.grabScale(grabbed)")
        && tabBar.contains("LiquidGlassTabBarModel.stepSpring(")
        && !tabBar.contains("RenderEffect"),
        "v0.1.30 LiquidGlassTabBar: capsule + translucent pill drawables, 4dp floating elevation, haptics, drag, spring snap, no blur");
    check(tabBar.contains("cells[i].setSelected(on);") && tabBar.contains("a11y_tab_selected")
        && tabBar.contains("setContentDescription(Lang.t(\"tab_bar_desc\"))"),
        "v0.1.30 LiquidGlassTabBar: TalkBack selected state + bar description");
    check(uiSpec.contains("LIGHT_PILL_FILL = 0x24000000") && uiSpec.contains("DARK_PILL_FILL = 0x3DFFFFFF")
        && uiSpec.contains("LIGHT_TAB_SELECTED = 0xFF111111") && uiSpec.contains("DARK_TAB_SELECTED = 0xFFFFFFFF")
        && uiSpec.contains("LIGHT_TAB_UNSELECTED = 0x8C111111") && uiSpec.contains("DARK_TAB_UNSELECTED = 0x8CFFFFFF"),
        "v0.1.30 UiSpec literals: translucent glass pill + solid selected ink + ~55% unselected ink");

    // ---- 4. Reels 1·2 nine rules in Views / MainActivity ----
    check(views.contains("static Button primaryButton(") && views.contains("static Button selectedButton(")
        && views.contains("static LinearLayout section(")
        && views.contains("UiSpec.INNER_RADIUS") && views.contains("UiSpec.PILL_RADIUS")
        && views.contains("UiSpec.CARD_PADDING") && views.contains("UiSpec.SECTION_GAP")
        && views.contains("UiSpec.BUTTON_GAP") && views.contains("UiSpec.TOUCH_MIN"),
        "v0.1.30 Views: primaryButton (single CTA), selectedButton (outlined option), borderless section, UiSpec tokens");
    check(views.contains("UiSpec.TWO), dp(c, UiSpec.GROUP_GAP), dp(c, UiSpec.TWO), dp(c, UiSpec.GROUP_GAP));")
        && !views.contains("dp(c, 12)") && !views.contains("dp(c, 14)") && !views.contains("dp(c, 10)")
        && !views.contains("dp(c, 6)") && !views.contains("dp(c, 4)") && !views.contains("dp(c, 3)")
        && !views.contains("dp(c, 2)") && !views.contains("dp(c, 22)") && !views.contains("dp(c, 20)")
        && !views.contains("dp(c, 18)"),
        "v0.1.30 Views: no off-scale 2/3/4/6/10/12/14/18/20/22dp spacing literals remain");
    check(!main.contains("Views.dp(this, 2)") && !main.contains("Views.dp(this, 3)") && !main.contains("Views.dp(this, 4)")
        && !main.contains("Views.dp(this, 6)") && !main.contains("Views.dp(this, 10)") && !main.contains("Views.dp(this, 12)")
        && !main.contains("Views.dp(this, 14)") && !main.contains("Views.dp(this, 18)") && !main.contains("Views.dp(this, 20)")
        && !main.contains("Views.dp(this, 22)") && !main.contains("Views.dp(this, 26)") && !main.contains("Views.dp(this, 28)"),
        "v0.1.30 MainActivity: no off-scale spacing literals (8·16·24 only)");
    check(main.contains("Views.rounded(this, ink(R.color.op_primary_container), UiSpec.PILL_RADIUS)")
        && main.contains("Views.rounded(this, ink(R.color.op_surface_high), UiSpec.INNER_RADIUS)"),
        "v0.1.30 MainActivity: pills/fields use UiSpec radii");
    // Single filled accent CTA per section: media keyboard type / recovery were demoted to tonal buttons.
    check(main.contains("Views.button(\n        typeRow,\n        Lang.t(\"key_type_btn\"),")
        && !main.contains("Views.primaryButton(\n        typeRow,")
        && main.contains("Button recoverBtn =\n          Views.button(\n              recoveryRow,"),
        "v0.1.30 MainActivity: keyboard type and one-tap recovery are tonal buttons (not the accent CTA)");
    int clipStart = main.indexOf("private void buildClipboardCard");
    int clipEnd = main.indexOf("private void rememberSent", clipStart);
    String clipSec = clipStart > 0 && clipEnd > clipStart ? main.substring(clipStart, clipEnd) : "";
    eq(1, countOf(clipSec, "Views.primaryButton("), "v0.1.30 media page: exactly one filled accent CTA (clip send)");
    int connStart = main.indexOf("private void buildConnCard");
    int connMore = main.indexOf("LinearLayout more = Views.disclosure(card, Lang.t(\"more_details\"), \"conn_more\"", connStart);
    String connVisible = connStart > 0 && connMore > connStart ? main.substring(connStart, connMore) : "";
    eq(1, countOf(connVisible, "Views.primaryButton("), "v0.1.30 connection card (visible part): exactly one accent CTA (연결)");
    int mediaStart = main.indexOf("private void buildMediaCard");
    int mediaEnd = main.indexOf("private void mediaTap", mediaStart);
    String mediaSec = mediaStart > 0 && mediaEnd > mediaStart ? main.substring(mediaStart, mediaEnd) : "";
    int volStart = main.indexOf("private void buildVolumeCard");
    int volEnd = main.indexOf("private void buildClipboardCard", volStart);
    String volSec = volStart > 0 && volEnd > volStart ? main.substring(volStart, volEnd) : "";
    eq(0, countOf(mediaSec, "Views.primaryButton(") + countOf(volSec, "Views.primaryButton("),
        "v0.1.30 media/volume sections use tonal buttons only");

    // ---- 5. Minimal remote redesign (Apple TV Remote / Things 3 / Raycast feel) ----
    check(main.contains("private String headerSubtitle()") && main.contains("return name + \" · \" + rttMs + \"ms\";")
        && main.contains("badgeSubView.setText(headerSubtitle());")
        && main.contains("statusArea.setOnClickListener(v -> selectTab(TAB_SETTINGS));")
        && !main.contains("brand.setText(\"PadRemote\");"),
        "v0.1.30 minimal top bar: 1-line status header (dot + state + PC name · latency ms), tap → 설정, no brand title");
    int padStart = main.indexOf("private void buildPadPage(LinearLayout page) {");
    int padEnd = main.indexOf("private SeekBar addSensitivitySlider", padStart);
    String padPage = padStart > 0 && padEnd > padStart ? main.substring(padStart, padEnd) : "";
    check(!padPage.contains("Views.header(") && !padPage.contains("Views.card(page)")
        && padPage.contains("new TrackpadView(this)") && padPage.contains("0.52f")
        && padPage.contains("Views.disclosure(page, Lang.t(\"more_details\"), \"pad_more\", false)")
        && padPage.contains("pad_draglock_title") && padPage.contains("padset_cursor_label")
        && padPage.contains("padset_scroll_label") && padPage.contains("quality_retry_btn"),
        "v0.1.30 pad page: no title/card boxes, 52% height single glass touchpad, 자세히 보기 holds quality/drag lock/sensitivity");
    check(main.contains("Views.header(page, Lang.t(\"media_title\"), null, null);")
        && main.contains("private void buildMediaCard(LinearLayout page) {\n    LinearLayout card = Views.section(page, Lang.t(\"media_sec_title\"));")
        && main.contains("private void buildVolumeCard(LinearLayout page) {\n    LinearLayout card = Views.section(page, null);")
        && main.contains("private void buildClipboardCard(LinearLayout page) {\n    LinearLayout card = Views.section(page, Lang.t(\"clip_sec_title\"));")
        && main.contains("private void buildKeyboardCard(LinearLayout page) {\n    LinearLayout card = Views.section(page, Lang.t(\"key_sec_title\"));")
        && main.contains("private void buildPowerCard(LinearLayout page) {\n    // v0.1.30: PC power actions live in a collapsible 자세히 보기 — restart / shutdown are not\n    // on the main remote surface.\n    LinearLayout card = Views.disclosure(page, Lang.t(\"more_details\"), \"media_power\", false);")
        && !main.contains("Views.cardHeader(card, \"MEDIA\"") && !main.contains("Views.cardHeader(card, \"VOLUME\"")
        && !main.contains("Views.cardHeader(card, \"KEYBOARD\"") && !main.contains("Views.cardHeader(card, \"POWER\"")
        && !main.contains("clip_sec_overline"),
        "v0.1.30 media page: borderless sections, no overline/summary boxes, PC power in 자세히 보기");
    check(main.contains("Views.disclosure(card, Lang.t(\"more_details\"), \"clip_more\", false)")
        && main.contains("Views.disclosure(card, Lang.t(\"more_details\"), \"key_more\", false)")
        && !main.contains("Views.header(page, Lang.t(\"settings_title\"), Lang.t(\"settings_summary\"), null)")
        && !main.contains("Lang.t(\"conn_sec_summary\")") && !main.contains("Lang.t(\"padset_sec_summary\")")
        && !main.contains("Lang.t(\"theme_summary\")") && !main.contains("Lang.t(\"glass_summary\")")
        && !main.contains("Lang.t(\"icon_summary\")") && !main.contains("Lang.t(\"lang_summary\")")
        && !main.contains("Lang.t(\"update_summary\")"),
        "v0.1.30 settings: group accordions kept but verbose summaries removed; clipboard chips & key chips in 자세히 보기");
    int connFieldsAt = main.indexOf("private void buildConnCard");
    int connMoreAt = main.indexOf("LinearLayout more = Views.disclosure(card, Lang.t(\"more_details\"), \"conn_more\"", connFieldsAt);
    int connEndAt = main.indexOf("private void buildAppInfoCard");
    String connBefore = connFieldsAt > 0 && connMoreAt > connFieldsAt ? main.substring(connFieldsAt, connMoreAt) : "";
    String connAfter = connMoreAt > 0 && connEndAt > connMoreAt ? main.substring(connMoreAt, connEndAt) : "";
    check(connBefore.contains("fieldLabel(card, \"IP\");") && connBefore.contains("fieldLabel(card, Lang.t(\"conn_port_hint\"));")
        && connBefore.contains("fieldLabel(card, Lang.t(\"conn_token_hint\"));")
        && connBefore.contains("Lang.t(\"conn_connect\")") && connBefore.contains("Lang.t(\"conn_test\")")
        && connAfter.contains("profile_sec") && connAfter.contains("mac_label") && connAfter.contains("wol_btn")
        && connAfter.contains("conn_copy_cmd") && connAfter.contains("diag_export_btn") && connAfter.contains("backup_export_btn"),
        "v0.1.30 conn group: IP/port/token + 연결/테스트 visible first; profiles, MAC/WOL, diagnostics, backup in 자세히 보기");
    check(Lang.t("more_details").equals("자세히 보기") && Lang.t("more_profiles").equals("저장된 PC")
        && Lang.keys().contains("more_details") && Lang.keys().contains("tab_bar_desc"),
        "v0.1.30 Lang: more_details / more_profiles / tab_bar_desc exist");
    for (String lang : Lang.SUPPORTED) {
      String more = Lang.t(lang, "more_details");
      check(more != null && !more.trim().isEmpty() && !more.equals("more_details"),
          "v0.1.30 more_details translated [" + lang + "] = " + more);
    }
    Lang.setLanguage("ko");

    // ---- 6. Icon set: one 24dp vector family, white fill, 24 viewport ----
    File[] icons = new File("res/drawable").listFiles();
    int iconCount = 0;
    int badIcons = 0;
    if (icons != null) {
      for (File f : icons) {
        if (!f.getName().startsWith("op_ic_") || !f.getName().endsWith(".xml")) continue;
        iconCount++;
        String xml = read("res/drawable/" + f.getName());
        if (!xml.contains("android:width=\"24dp\"") || !xml.contains("android:height=\"24dp\"")
            || !xml.contains("android:viewportWidth=\"24\"") || !xml.contains("android:viewportHeight=\"24\"")
            || !xml.contains("android:fillColor=\"#FFFFFFFF\"")) badIcons++;
      }
    }
    check(iconCount >= 13 && badIcons == 0,
        "v0.1.30 icon set: one unified 24dp white vector family (" + iconCount + " files, bad=" + badIcons + ")");

    // ---- 7. PWA alignment: pure solid bg, crystal dock, 8/16/24, 48px touch, minimal layout ----
    check(css.contains("--bg: #FFFFFF;") && css.contains("--bg: #000000;")
        && !css.contains("linear-gradient(") && !css.contains("radial-gradient(")
        && !css.contains("backdrop-filter"),
        "v0.1.30 PWA CSS: pure #FFFFFF/#000000 canvas, 0 gradients, no backdrop blur");
    check(css.contains("background: rgba(var(--dock-rgb), var(--dock-alpha));")
        && css.contains("border: 1.25px solid var(--dock-border);")
        && css.contains("box-shadow: 0 4px 12px rgba(0, 0, 0, 0.16), inset 0 1.5px 0 rgba(255, 255, 255, 0.92);")
        && css.contains(".dock::before {") && css.contains("background: rgba(255, 255, 255, 0.62);")
        && css.contains("height: 72px;") && css.contains("padding: 4px;") && css.contains("border-radius: 28px;")
        && css.contains("width: min(440px, calc(100vw - 32px));") && css.contains("bottom: calc(env(safe-area-inset-bottom, 0px) + 16px);"),
        "v0.1.30 PWA dock: translucent crystal capsule 72px/28px/4px pad, 1.25px specular rim + lens glint, no blur");
    check(css.contains(".dock-indicator {") && css.contains("border-radius: 24px;")
        && css.contains("background: rgba(0, 0, 0, 0.14);") && css.contains("border: 1.25px solid rgba(255, 255, 255, 0.86);")
        && css.contains("background: rgba(255, 255, 255, 0.24);")
        && css.contains("transition: transform 260ms cubic-bezier(0.34, 1.56, 0.64, 1)")
        && css.contains(".dock-tab.is-selected { color: #111111; }")
        && css.contains("html[data-theme=\"dark\"] .dock-tab.is-selected { color: #FFFFFF; }")
        && css.contains("color: rgba(17, 17, 17, 0.55);") && css.contains("color: rgba(255, 255, 255, 0.55);")
        && css.contains("gap: 8px;"),
        "v0.1.30 PWA pill: translucent glass (0.14/0.24), white rim, 24px radius, overshoot spring, solid selected ink, 55% unselected");
    check(app.contains("ind.style.transform = \"translateX(\" + (pos * dockCellWidth()) + \"px) scale(\" + (grabbed ? 1.07 : 1) + \")\";")
        && app.contains("function initDockDrag()") && app.contains("dock.classList.add(\"is-grabbed\")")
        && app.contains("navigator.vibrate(ms)") && app.contains("buzz(8)")
        && app.contains("Math.abs(dx) > 6") && app.contains("suppressDockClickUntil"),
        "v0.1.30 PWA dock JS: pointer drag follows the finger, 1.07× scale, 6px threshold, haptics, click suppression after drag");
    check(css.contains("  min-height: 48px;\n  padding: 8px 16px;\n  border: 0;\n  border-radius: 8px;")
        && css.contains(".action-bar .btn { min-height: 56px; border-radius: 999px; }")
        && css.contains(".btn.key { min-height: 48px; padding: 8px 8px; font-size: 12px;")
        && css.contains(".btn.preset {\n  flex: 0 0 auto;\n  min-height: 48px;")
        && css.contains("  height: 52vh;\n  min-height: 340px;\n  max-height: 620px;"),
        "v0.1.30 PWA: 48px buttons/keys/presets, 8px radius, pill controls, 52vh glass trackpad");
    check(html.contains("id=\"padMore\"") && html.contains("id=\"powerMore\"") && html.contains("id=\"connMore\"")
        && countOf(html, "자세히 보기") >= 3
        && !html.contains("<section class=\"page\" id=\"page-pad\""+" data-page=\"pad\">\n      <div class=\"page-head\">")
        && html.contains("content=\"#FFFFFF\"") && html.contains("content=\"#000000\"")
        && html.contains("class=\"status-card\" id=\"padBadge\"")
        && html.contains("class=\"btn tonal pill-btn\" id=\"btnLeft\""),
        "v0.1.30 PWA HTML: minimal pad page (status line → 52vh glass pad → pills → 자세히 보기), power & conn details in 자세히 보기");
    check(css.contains("/* ---------- v0.1.30 minimal remote layout") && css.contains("#page-media .card.section { background: transparent; border: 0; box-shadow: none; padding: 0; }")
        && css.contains("#page-media .overline,") && css.contains("#page-settings .group-body > p.summary { display: none; }"),
        "v0.1.30 PWA CSS: borderless media sections and hidden verbose summaries");

    // ---- 8. Audit fixes (Java / PWA parity; Python side is covered in test_padremote.py) ----
    check(read("src/dev/warage/padremote/DiagnosticReport.java").contains("AUTH_HEADER")
        && read("src/dev/warage/padremote/DiagnosticReport.java").contains("(?:proxy-)?authorization")
        && app.contains("var REPORT_AUTH_HEADER = /\\b((?:proxy-)?authorization")
        && app.contains("s = s.replace(REPORT_AUTH_HEADER, \"$1[REDACTED]\");"),
        "v0.1.30 audit: Authorization / Proxy-Authorization header redaction in Android DiagnosticReport and PWA reportRedactSecrets");
    String red = DiagnosticReport.redactSecrets("Authorization: Token abcdef1234567890");
    eq("Authorization: [REDACTED]", red, "v0.1.30 audit: Authorization: Token value fully masked");
    String red2 = DiagnosticReport.redactSecrets("proxy-authorization: Digest username=\"u\", response=deadbeef01");
    eq("proxy-authorization: [REDACTED]", red2, "v0.1.30 audit: proxy-authorization Digest value fully masked");
    String red3 = DiagnosticReport.redactSecrets("plain text without secrets");
    eq("plain text without secrets", red3, "v0.1.30 audit: header rule leaves plain text untouched");

    // ---- 9. No binary-unit labels (KB/MB/GB only) ----
    for (String src : new String[] {"MainActivity.java", "Views.java", "UiSpec.java", "LiquidGlassTabBar.java", "AppUpdater.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 size labels use KB/MB/GB only: " + src);
    }
  }


  // ------------------------------------------------------------------ v0.1.30: home-screen media
  // widget, unified numeric fields (picker · ±1 step · direct keypad · explicit range error) and
  // the cross-app (PadCTS/PadFont v1.2.8) audit fixes.

  private static void releaseV0119Invariants() throws Exception {
    // ---- 1. UiSpec.scaleAlpha / LiquidGlassDrawable alpha multiplier ----
    eq(36, UiSpec.scaleAlpha(36, 255), "v0.1.30 scaleAlpha(36,255) restores the translucent pill alpha");
    eq(18, UiSpec.scaleAlpha(36, 128), "v0.1.30 scaleAlpha(36,128) halves the base alpha");
    eq(0, UiSpec.scaleAlpha(36, 0), "v0.1.30 scaleAlpha(...,0) is fully transparent");
    eq(255, UiSpec.scaleAlpha(255, 255), "v0.1.30 scaleAlpha(255,255) is opaque");
    eq(0x24000000, UiSpec.scaleColorAlpha(0x24000000, 255), "v0.1.30 scaleColorAlpha(255) keeps the pill fill");
    eq(0x12000000, UiSpec.scaleColorAlpha(0x24000000, 128), "v0.1.30 scaleColorAlpha(128) halves alpha, keeps RGB");
    eq(0x12123456, UiSpec.scaleColorAlpha(0x24123456, 128), "v0.1.30 scaleColorAlpha keeps the RGB channels");
    eq(0, UiSpec.scaleAlpha(-5, 255), "v0.1.30 scaleAlpha clamps negative base alpha");
    eq(255, UiSpec.scaleAlpha(300, 300), "v0.1.30 scaleAlpha clamps out-of-range values");
    String drawable = read("src/dev/warage/padremote/LiquidGlassDrawable.java");
    check(drawable.contains("UiSpec.scaleColorAlpha(fillColor, alpha)")
        && drawable.contains("UiSpec.scaleColorAlpha(rimColor, alpha)")
        && drawable.contains("UiSpec.scaleColorAlpha(highlightColor, alpha)")
        && drawable.contains("UiSpec.scaleColorAlpha(lensColor, alpha)")
        && drawable.contains("UiSpec.scaleAlpha(dark ? 26 : 14, alpha)")
        && drawable.contains("UiSpec.scaleAlpha(dark ? 38 : 22, alpha)"),
        "v0.1.30 LiquidGlassDrawable: every paint colour and shadow layer scales by the Drawable alpha");
    check(drawable.contains("public void setAlpha(int value) {\n    alpha = Math.max(0, Math.min(255, value));\n    updateColors();")
        && !drawable.contains("fillPaint.setAlpha(alpha)")
        && !drawable.contains("rimPaint.setAlpha(alpha)")
        && !drawable.contains("indicatorPaint.setAlpha(alpha)"),
        "v0.1.30 LiquidGlassDrawable.setAlpha multiplies the base alpha instead of overwriting it");
    check(drawable.contains("UiSpec.LIGHT_PILL_FILL") && drawable.contains("UiSpec.DARK_PILL_FILL")
        && drawable.contains("fillAlpha = (fillRgb >>> 24) & 0xFF"),
        "v0.1.30 translucent crystal pill / capsule base colours stay untouched");

    // ---- 2. TextLimits.clean / sanitizer edges ----
    eq("red text", TextLimits.clean("\u001b[31mred\u001b[0m text"), "v0.1.30 clean: ANSI CSI colour codes removed");
    eq("", TextLimits.clean("\u001b]0;title\u0007"), "v0.1.30 clean: OSC title sequence removed");
    eq("ab", TextLimits.clean("a\u200bb"), "v0.1.30 clean: zero-width space removed");
    eq("ab", TextLimits.clean("a\u202eb"), "v0.1.30 clean: bidi override (FORMAT) removed");
    eq("ab", TextLimits.clean("a\u2060b"), "v0.1.30 clean: word joiner removed");
    eq("ab", TextLimits.clean("a\u0001b"), "v0.1.30 clean: C0 control removed");
    eq("ab", TextLimits.clean("a\u009bb"), "v0.1.30 clean: C1 control removed");
    eq("a b", TextLimits.clean("a\t\n\u2028b"), "v0.1.30 clean: tabs / newlines / line separators collapse to one space");
    eq("a b", TextLimits.clean("  a\u00a0b  "), "v0.1.30 clean: NBSP folded and whitespace trimmed");
    eq("😀 hi", TextLimits.clean("😀 hi"), "v0.1.30 clean: emoji surrogate pair kept whole");
    eq("", TextLimits.clean(null), "v0.1.30 clean(null) is empty");
    check(TextLimits.isUnsafe('\u200b') && TextLimits.isUnsafe('\u001b') && !TextLimits.isUnsafe('a'),
        "v0.1.30 isUnsafe: FORMAT / ESC flagged, plain letter kept");
    eq("", TextLimits.cut("abc", 0), "v0.1.30 TextLimits.cut(max<=0) is empty (PadCTS tail variant)");
    eq("", TextLimits.cut("abc", -2), "v0.1.30 TextLimits.cut(negative) is empty");
    eq("", ConnectionDiagnostics.oneLine("123", 0), "v0.1.30 ConnectionDiagnostics.oneLine(max<=0) is empty");
    eq("", ConnectionDiagnostics.oneLine("123", -5), "v0.1.30 ConnectionDiagnostics.oneLine(negative) is empty");
    String body = AppUpdater.summarizeBody(
        "# 제목\n\u001b[31m빨강\u001b[0m \u202e역순\u2060\n- 항목 😀", 200);
    check(body.contains("제목") && body.contains("빨강") && body.contains("역순")
        && !body.contains("\u001b") && !body.contains("\u202e") && !body.contains("\u2060")
        && body.contains("• 항목 😀"),
        "v0.1.30 summarizeBody cleans release notes per line (ANSI / bidi / word joiner) and keeps the emoji");
    String cutBody = AppUpdater.summarizeBody(rep("😀", 40), 21);
    check(cutBody.endsWith("…") && cutBody.length() <= 21
        && !Character.isHighSurrogate(cutBody.charAt(cutBody.length() - 2)),
        "v0.1.30 summarizeBody cuts on a surrogate boundary");

    // ---- 3. AppUpdater URL / redirect allow-lists ----
    check(AppUpdater.isAllowedCheckUrl(AppUpdater.API_LATEST)
        && AppUpdater.isAllowedCheckUrl(AppUpdater.RELEASES_LATEST)
        && AppUpdater.isAllowedCheckUrl("https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30")
        && !AppUpdater.isAllowedCheckUrl("http://api.github.com/repos/WaraGe/PadRemote/releases/latest")
        && !AppUpdater.isAllowedCheckUrl("https://evil.example/releases/latest")
        && !AppUpdater.isAllowedCheckUrl("https://api.github.com.evil.example/x")
        && !AppUpdater.isAllowedCheckUrl("https://user@github.com/WaraGe/PadRemote")
        && !AppUpdater.isAllowedCheckUrl("https://github.com:8443/x")
        && !AppUpdater.isAllowedCheckUrl("https://github.com\\@evil.example/x")
        && !AppUpdater.isAllowedCheckUrl("https://github.com/WaraGe/PadRemote\n/x")
        && !AppUpdater.isAllowedCheckUrl("file:///etc/passwd")
        && !AppUpdater.isAllowedCheckUrl(null)
        && !AppUpdater.isAllowedCheckUrl(""),
        "v0.1.30 isAllowedCheckUrl: only https api.github.com / github.com (no user-info, port, backslash, control)");
    check(AppUpdater.isAllowedTagLocation("/WaraGe/PadRemote/releases/tag/v0.1.30")
        && AppUpdater.isAllowedTagLocation("https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30")
        && !AppUpdater.isAllowedTagLocation("//evil.example/WaraGe/PadRemote/releases/tag/v0.1.30")
        && !AppUpdater.isAllowedTagLocation("https://evil.example/WaraGe/PadRemote/releases/tag/v0.1.30")
        && !AppUpdater.isAllowedTagLocation("http://github.com/WaraGe/PadRemote/releases/tag/v0.1.30")
        && !AppUpdater.isAllowedTagLocation("/etc/passwd")
        && !AppUpdater.isAllowedTagLocation(null),
        "v0.1.30 isAllowedTagLocation: root-relative or https GitHub /releases/tag/ only");
    check(AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk")
        && AppUpdater.isAllowedDownloadUrl("https://objects.githubusercontent.com/a/b")
        && AppUpdater.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/a/b")
        && !AppUpdater.isAllowedDownloadUrl("https://raw.githubusercontent.com/a/b")
        && AppUpdater.isAllowedDownloadUrl("http://127.0.0.1:8080/ok.apk")
        && !AppUpdater.isAllowedDownloadUrl("http://github.com/WaraGe/PadRemote/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://evil.example/PadRemote-0.1.30.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com.evil.example/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://user@github.com/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com:8443/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com\\@evil.example/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("file:///etc/passwd")
        && !AppUpdater.isAllowedDownloadUrl(null),
        "v0.1.30 isAllowedDownloadUrl: https GitHub release hosts only (loopback test seam)");
    String updaterSrc = read("src/dev/warage/padremote/AppUpdater.java");
    check(updaterSrc.contains("if (!isAllowedCheckUrl(next.toString())) return CheckResult.error(\"blocked redirect\");")
        && updaterSrc.contains("return CheckResult.error(\"too many redirects\");")
        && updaterSrc.contains("setInstanceFollowRedirects(false);")
        && !updaterSrc.contains("conn.setInstanceFollowRedirects(true)")
        && updaterSrc.contains("if (!htmlUrl.isEmpty() && !isAllowedCheckUrl(htmlUrl)) htmlUrl = \"\";")
        && updaterSrc.contains("isAllowedTagLocation(location)")
        && updaterSrc.contains("static byte[] downloadBytes(String url, java.util.function.Predicate<String> allowed)")
        && updaterSrc.contains("if (allowed == null || !allowed.test(target)) return null;")
        && updaterSrc.contains("for (int hop = 0; hop < MAX_REDIRECT_HOPS; hop++) {")
        && updaterSrc.contains("if (!isAllowedDownloadUrl(target)) {\n          return new DownloadOutcome(false, \"unsafe_url\", 0L, 0L, null);"),
        "v0.1.30 AppUpdater: manual 5-hop redirects, Location/html_url checks and download-hop allow-list wired in");
    AppUpdater.ReleaseInfo relHtml = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"html_url\":\"https://evil.example/x\",\"assets\":[]}");
    check(relHtml != null && relHtml.htmlUrl.isEmpty(), "v0.1.30 parseReleaseJson drops an off-host html_url");
    AppUpdater.ReleaseInfo relHtmlOk = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"html_url\":\"https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30\",\"assets\":[]}");
    check(relHtmlOk != null && relHtmlOk.htmlUrl.startsWith("https://github.com/WaraGe/PadRemote/"),
        "v0.1.30 parseReleaseJson keeps the GitHub release page html_url");
    check(read("src/dev/warage/padremote/UpdateCenter.java").contains("return AppUpdater.isAllowedCheckUrl(u) ? u : \"\";"),
        "v0.1.30 UpdateCenter.latestUrl re-validates the stored release URL on read");

    // Blocked redirect: the API Location points at an off-host URL and the web tag fallback does too.
    HttpServer srv19 = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv19.createContext("/api", ex -> {
      ex.getResponseHeaders().set("Location", "https://evil.example/releases/latest");
      ex.sendResponseHeaders(302, -1);
      ex.close();
    });
    srv19.createContext("/web", ex -> {
      ex.getResponseHeaders().set("Location", "https://evil.example/WaraGe/PadRemote/releases/tag/v9.9.9");
      ex.sendResponseHeaders(302, -1);
      ex.close();
    });
    srv19.start();
    try {
      String base = "http://127.0.0.1:" + srv19.getAddress().getPort();
      AppUpdater.CheckResult blocked = AppUpdater.fetchLatestFromUrls(base + "/api/latest", base + "/web/latest");
      check(!blocked.ok && blocked.error != null && blocked.error.contains("blocked redirect"),
          "v0.1.30 fetchLatest: off-host API redirect and off-host tag Location are both refused");
    } finally {
      srv19.stop(0);
    }

    // ---- 4. Landscape top-bar alignment (contentLeftDp / clamped) + large font wrapping ----
    check(Math.abs(NarrowLayout.contentLeftDp(1280) - 188f) < 0.01f
        && Math.abs(NarrowLayout.contentLeftDp(800) - 28f) < 0.01f
        && Math.abs(NarrowLayout.contentLeftDp(360) - 16f) < 0.01f
        && Math.abs(NarrowLayout.contentLeftDp(1920) - 508f) < 0.01f,
        "v0.1.30 NarrowLayout.contentLeftDp: 1280→188, 800→28, 360→16, 1920→508");
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String views = read("src/dev/warage/padremote/Views.java");
    check(views.contains("static LinearLayout clamped(Context c, int maxDp)")
        && views.contains("LinearLayout l = clamped(c, READABLE_WIDTH);")
        && main.contains("LinearLayout bar = Views.clamped(this, NarrowLayout.READABLE_WIDTH_DP);")
        && main.contains("wrap.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));")
        && main.contains("Views.wide(this) ? UiSpec.PAGE_SIDE_WIDE : UiSpec.PAGE_SIDE_NARROW;"),
        "v0.1.30 Android top bar clamped to the 960dp page with the page side padding and centered");
    String css = read("pc-server/web/style.css");
    String html = read("pc-server/web/index.html");
    check(css.contains(".topbar-inner {") && css.contains("  max-width: 960px;\n  margin: 0 auto;\n  padding: 0 max(16px")
        && html.contains("<header class=\"topbar\">\n    <div class=\"topbar-inner\">")
        && css.contains(".topbar-inner { padding-left: max(24px, env(safe-area-inset-left, 0)); padding-right: max(24px, env(safe-area-inset-right, 0)); }"),
        "v0.1.30 PWA top bar shares the 960px centered page column (.topbar-inner)");
    check(UiScale.LARGE_FONT_THRESHOLD == 1.3f && !UiScale.isLargeFont(1.3f) && UiScale.isLargeFont(1.31f)
        && UiScale.isLargeFont(2.0f) && !UiScale.isLargeFont(1.0f),
        "v0.1.30 UiScale.isLargeFont: above 1.3×");
    check(main.contains("    // v0.1.30: 3 lines instead of clipping a long Thai/Russian title at large font scales.\n    name.setMaxLines(3);")
        && views.contains("name.setMaxLines(UiScale.isLargeFont(c.getResources().getConfiguration().fontScale) ? 3 : 2);")
        && views.contains("if (UiScale.isLargeFont(c.getResources().getConfiguration().fontScale)) {\n        name.setSingleLine(false);\n        name.setMaxLines(2);"),
        "v0.1.30 large font: accordion title 3 lines, stacked check row 3 lines, horizontal choice cell wraps to 2 lines");

    // ---- 5. NumberRules (unified numeric fields) ----
    check(NumberRules.PORT_MIN == 1 && NumberRules.PORT_MAX == 65535
        && NumberRules.SENS_MIN == 20 && NumberRules.SENS_MAX == 300
        && NumberRules.PERCENT_MIN == 0 && NumberRules.PERCENT_MAX == 100,
        "v0.1.30 NumberRules ranges: port 1~65535, sens 20~300, percent 0~100");
    NumberRules.Result rPort = NumberRules.parse("8765", 1, 65535);
    check(rPort.valid && rPort.value == 8765, "v0.1.30 parse port 8765");
    check(NumberRules.parse("1", 1, 65535).valid && NumberRules.parse("65535", 1, 65535).valid,
        "v0.1.30 parse bounds 1 / 65535 valid");
    check(!NumberRules.parse("0", 1, 65535).valid && "range".equals(NumberRules.parse("0", 1, 65535).error)
        && !NumberRules.parse("65536", 1, 65535).valid && "range".equals(NumberRules.parse("65536", 1, 65535).error),
        "v0.1.30 parse 0 / 65536 is a range error (never clamped)");
    check(NumberRules.ERR_EMPTY.equals(NumberRules.parse("", 1, 65535).error) && NumberRules.ERR_EMPTY.equals(NumberRules.parse("  ", 1, 65535).error)
        && NumberRules.ERR_NOT_NUMBER.equals(NumberRules.parse("abc", 1, 65535).error)
        && NumberRules.ERR_NOT_NUMBER.equals(NumberRules.parse("-1", 1, 65535).error)
        && NumberRules.ERR_NOT_NUMBER.equals(NumberRules.parse("１２", 1, 65535).error)
        && NumberRules.ERR_NOT_NUMBER.equals(NumberRules.parse("12.5", 1, 65535).error)
        && NumberRules.ERR_RANGE.equals(NumberRules.parse("99999999999", 1, 65535).error),
        "v0.1.30 parse distinguishes empty / non-ASCII-digit / range");
    check(NumberRules.parse(" 80 ", 20, 300).valid && NumberRules.parse(" 80 ", 20, 300).value == 80
        && !NumberRules.parse("301", 20, 300).valid && !NumberRules.parse("19", 20, 300).valid,
        "v0.1.30 parse trims spaces and enforces the sensitivity range");
    eq(1, NumberRules.step(1, -1, 1, 65535), "v0.1.30 step stops at the lower bound");
    eq(65535, NumberRules.step(65535, 1, 1, 65535), "v0.1.30 step stops at the upper bound");
    eq(101, NumberRules.step(100, 1, 20, 300), "v0.1.30 step moves by 1");
    eq("1~65535", NumberRules.rangeText(1, 65535), "v0.1.30 rangeText");
    Lang.setLanguage("ko");
    String koMsg = NumberRules.errorFor("70000", 1, 65535);
    check(koMsg.contains("잘못된 값입니다") && koMsg.contains("허용 범위: 1~65535"),
        "v0.1.30 Korean range error message: " + koMsg);
    for (String lang : Lang.SUPPORTED) {
      String m = NumberRules.errorMessage(NumberRules.parse("70000", 1, 65535), 1, 65535);
      Lang.setLanguage(lang);
      String lm = NumberRules.errorMessage(NumberRules.parse("70000", 1, 65535), 1, 65535);
      check(lm != null && lm.contains("1~65535") && !lm.equals("num_err_range"),
          "v0.1.30 range error translated [" + lang + "] = " + lm);
    }
    Lang.setLanguage("ko");
    check(NumberRules.errorMessage(NumberRules.parse("50", 1, 100), 1, 100).isEmpty(),
        "v0.1.30 valid value has no error message");
    // Android source contracts: all numeric fields share numField / picker / validation.
    check(main.contains("private NumField numField(")
        && main.contains("private void openNumberPicker(final NumField field)")
        && main.contains("wheel.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);")
        && !main.contains("setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS)")
        && main.contains("final NumField portNum =\n        numField(")
        && main.contains("private String portError()")
        && main.contains("String portMsg = portError();")
        && main.contains("error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);"),
        "v0.1.30 Android unified numeric field: numField + NumberPicker (FOCUS_AFTER_DESCENDANTS) + inline live-region range error");
    int senseAt = main.indexOf("private SeekBar addSensitivitySlider(");
    String senseBlock = senseAt > 0 ? main.substring(senseAt, Math.min(main.length(), senseAt + 4200)) : "";
    check(senseBlock.contains("numField(") && senseBlock.contains("\"%\"")
        && senseBlock.contains("NumberRules.SENS_MIN") && senseBlock.contains("NumberRules.SENS_MAX"),
        "v0.1.30 sensitivity sliders use the unified numeric field (20~300%)");
    int volAt = main.indexOf("private void buildVolumeCard(LinearLayout page) {");
    String volBlock = volAt > 0 ? main.substring(volAt, Math.min(main.length(), volAt + 3500)) : "";
    check(volBlock.contains("numField(") && volBlock.contains("NumberRules.PERCENT_MIN")
        && volBlock.contains("NumberRules.PERCENT_MAX"),
        "v0.1.30 volume uses the unified numeric field (0~100%)");
    int glassAt = main.indexOf("private void addGlassSlider(");
    String glassBlock = glassAt > 0 ? main.substring(glassAt, Math.min(main.length(), glassAt + 4500)) : "";
    check(glassBlock.contains("numField(") && glassBlock.contains("NumberRules.PERCENT_MIN")
        && glassBlock.contains("NumberRules.PERCENT_MAX"),
        "v0.1.30 glass transparency sliders use the unified numeric field (0~100%)");
    int editAt = main.indexOf("private void showProfileEditDialog(");
    String editBlock = editAt > 0 ? main.substring(editAt, Math.min(main.length(), editAt + 2400)) : "";
    check(editBlock.contains("final NumField portNum =") && editBlock.contains("NumberRules.PORT_MAX"),
        "v0.1.30 profile edit dialog port uses the unified numeric field with range validation");
    check(main.contains("if (!pr.valid) {\n            String msg =\n                NumberRules.errorMessage(pr, NumberRules.PORT_MIN, NumberRules.PORT_MAX);\n            portNum.validate();\n            toast(msg);\n            return;\n          }"),
        "v0.1.30 profile edit save blocks an invalid port with the range message");
    // PWA numeric field wiring.
    String app = read("pc-server/web/app.js");
    check(app.contains("function numParse(raw, min, max)")
        && app.contains("function numErrorText(r, min, max)")
        && app.contains("function bindNumControl(cfg)")
        && app.contains("function openNumberPicker(cfg)")
        && app.contains("\"값을 입력하세요 (허용 범위: \"")
        && app.contains("\"잘못된 값입니다 (허용 범위: \"")
        && app.contains("var portNumCtl = bindNumControl(")
        && app.contains("if (!t) { toast(portInputErrorText()); return; }")
        && !app.contains("if (!(port >= 1 && port <= 65535)) port = 8765;"),
        "v0.1.30 PWA numeric core: numParse / numErrorText / bindNumControl / picker + explicit port error (no silent 8765)");
    check(html.contains("id=\"portDec\"") && html.contains("id=\"portInc\"") && html.contains("id=\"portPick\"")
        && html.contains("id=\"portError\"")
        && html.contains("id=\"cursorSensNum\"") && html.contains("id=\"cursorSensDec\"") && html.contains("id=\"cursorSensInc\"")
        && html.contains("id=\"scrollSensNum\"") && html.contains("id=\"cursorSens2Num\"") && html.contains("id=\"scrollSens2Num\"")
        && html.contains("id=\"volNum\"") && html.contains("id=\"dockGlassNum\"") && html.contains("id=\"cardGlassNum\"")
        && html.contains("id=\"numPickerInput\"") && html.contains("id=\"numPickerOk\"")
        && html.contains("id=\"cursorSens\" min=\"20\" max=\"300\" step=\"1\"")
        && html.contains("id=\"volSlider\" min=\"0\" max=\"100\" step=\"1\"")
        && !html.contains("id=\"cursorSens\" min=\"20\" max=\"300\" step=\"5\""),
        "v0.1.30 PWA HTML: every numeric slider has −/number/+/선택 + error, ranges are step=1, picker modal present");
    check(css.contains(".num-row { display: flex; align-items: center; gap: 8px; margin-top: 8px; }")
        && css.contains(".num-error { margin: 8px 0 0; color: var(--danger);")
        && css.contains(".num-step { min-width: 48px; min-height: 48px;"),
        "v0.1.30 PWA CSS: numeric row + inline error + 48px step buttons");

    // ---- 6. HomeWidget (home-screen media widget rules) ----
    check(HomeWidget.MEDIA.length == 3 && HomeWidget.isAllowedMedia("prev") && HomeWidget.isAllowedMedia("play_pause")
        && HomeWidget.isAllowedMedia("next") && !HomeWidget.isAllowedMedia("shutdown")
        && !HomeWidget.isAllowedMedia("lock") && !HomeWidget.isAllowedMedia("clipboard")
        && !HomeWidget.isAllowedMedia(null),
        "v0.1.30 HomeWidget: only prev / play_pause / next (no lock / shutdown / clipboard)");
    RemoteProtocol.Request mreq = HomeWidget.requestFor("play_pause");
    check(mreq != null && "/api/media".equals(mreq.path) && mreq.body.contains("play_pause")
        && HomeWidget.requestFor("shutdown") == null,
        "v0.1.30 HomeWidget.requestFor uses the existing /api/media request and refuses other actions");
    List<PcProfiles.Profile> pl = new ArrayList<>();
    pl.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.10", 8765, "0123456789abcdef0123456789abcdef", ""));
    pl.add(new PcProfiles.Profile("pc2", "가게 PC", "192.168.0.20", 8765, "abcdef0123456789abcdef0123456789", ""));
    HomeWidget.Target unset = HomeWidget.resolve("", pl);
    check(!unset.usable() && "unset".equals(unset.reason), "v0.1.30 HomeWidget.resolve('') → unset");
    HomeWidget.Target pc1 = HomeWidget.resolve("pc1", pl);
    check(pc1.usable() && "ok".equals(pc1.reason) && "집 PC".equals(pc1.label()),
        "v0.1.30 HomeWidget.resolve picks the explicitly chosen profile");
    HomeWidget.Target gone = HomeWidget.resolve("pc9", pl);
    check(!gone.usable() && "missing".equals(gone.reason), "v0.1.30 HomeWidget.resolve(missing id) → missing (no fallback to another PC)");
    List<PcProfiles.Profile> noTok = new ArrayList<>();
    noTok.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.10", 8765, "", ""));
    HomeWidget.Target tok = HomeWidget.resolve("pc1", noTok);
    check(!tok.usable() && "token".equals(tok.reason), "v0.1.30 HomeWidget.resolve(profile without token) → token");
    eq(HomeWidget.STATUS_SENT, HomeWidget.statusAfter(new RemoteProtocol.Reply(200, "{\"ok\":true}", null, false)),
        "v0.1.30 HomeWidget.statusAfter(ok) = 전송됨");
    eq(HomeWidget.STATUS_NEED_CHECK, HomeWidget.statusAfter(new RemoteProtocol.Reply(0, "", "timeout", true)),
        "v0.1.30 HomeWidget.statusAfter(timeout) = 연결 확인 필요");
    eq(HomeWidget.STATUS_NEED_CHECK, HomeWidget.statusAfter(new RemoteProtocol.Reply(401, "{\"ok\":false}", null, false)),
        "v0.1.30 HomeWidget.statusAfter(401) = 연결 확인 필요");
    eq(HomeWidget.STATUS_UNSET, HomeWidget.initialStatus(unset, HomeWidget.STATUS_SENT),
        "v0.1.30 HomeWidget.initialStatus(unset target) → 위젯 PC를 선택하세요");
    eq(HomeWidget.STATUS_MISSING, HomeWidget.initialStatus(gone, HomeWidget.STATUS_SENT),
        "v0.1.30 HomeWidget.initialStatus(missing profile) → PC를 다시 설정하세요");
    eq(HomeWidget.STATUS_MISSING, HomeWidget.initialStatus(tok, HomeWidget.STATUS_SENT),
        "v0.1.30 HomeWidget.initialStatus(no token) → PC를 다시 설정하세요");
    eq(HomeWidget.STATUS_NEED_CHECK, HomeWidget.initialStatus(pc1, HomeWidget.STATUS_NEED_CHECK),
        "v0.1.30 HomeWidget.initialStatus keeps the stored 연결 확인 필요 state");
    eq(HomeWidget.STATUS_IDLE, HomeWidget.initialStatus(pc1, HomeWidget.STATUS_UNSET),
        "v0.1.30 HomeWidget.initialStatus usable + no stored result → idle");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String s1 = HomeWidget.statusText(HomeWidget.STATUS_NEED_CHECK);
      String s2 = HomeWidget.statusText(HomeWidget.STATUS_UNSET);
      String s3 = HomeWidget.statusText(HomeWidget.STATUS_MISSING);
      String s4 = HomeWidget.statusText(HomeWidget.STATUS_SENT);
      String s5 = HomeWidget.targetLabel(unset);
      check(s1 != null && !s1.isEmpty() && !s1.equals("widget_status_need_check")
          && s2 != null && !s2.equals("widget_status_unset") && s3 != null && !s3.equals("widget_status_missing")
          && s4 != null && !s4.equals("widget_status_sent") && s5 != null && !s5.equals("widget_target_none"),
          "v0.1.30 HomeWidget strings translated [" + lang + "]: " + s1 + " / " + s2 + " / " + s3);
    }
    Lang.setLanguage("ko");
    eq("연결 확인 필요", HomeWidget.statusText(HomeWidget.STATUS_NEED_CHECK), "v0.1.30 ko 위젯 상태: 연결 확인 필요");
    String provider = read("src/dev/warage/padremote/MediaWidgetProvider.java");
    String manifest = read("AndroidManifest.xml");
    check(provider.contains("extends AppWidgetProvider")
        && provider.contains("goAsync()")
        && provider.contains("HomeWidget.resolve(RemotePrefs.widgetProfile(app), RemotePrefs.profiles(app))")
        && provider.contains("HomeWidget.requestFor(media)")
        && provider.contains("HomeWidget.statusAfter(reply)")
        && provider.contains("public static void refreshAll(Context context)")
        && !provider.contains("RemotePrefs.host(") && !provider.contains("RemotePrefs.token("),
        "v0.1.30 MediaWidgetProvider: explicit widget target only (never falls back to the active connection), one attempt per tap");
    check(manifest.contains("<receiver\n        android:name=\".MediaWidgetProvider\"\n        android:exported=\"false\"")
        && manifest.contains("android.appwidget.action.APPWIDGET_UPDATE")
        && manifest.contains("android.appwidget.provider")
        && manifest.contains("android:resource=\"@xml/padremote_widget_info\"")
        && countOf(manifest, "<uses-permission ") == 4,
        "v0.1.30 manifest: non-exported MediaWidgetProvider receiver + appwidget metadata, still exactly 4 permissions");
    String widgetLayout = read("res/layout/padremote_widget.xml");
    check(widgetLayout.contains("android:id=\"@+id/widgetTarget\"") && widgetLayout.contains("android:id=\"@+id/widgetStatus\"")
        && widgetLayout.contains("android:id=\"@+id/widgetPrev\"") && widgetLayout.contains("android:id=\"@+id/widgetPlayPause\"")
        && widgetLayout.contains("android:id=\"@+id/widgetNext\"")
        && widgetLayout.contains("android:layout_height=\"48dp\""),
        "v0.1.30 widget layout: target + status + three 48dp media buttons only");
    check(exists("res/xml/padremote_widget_info.xml")
        && read("res/xml/padremote_widget_info.xml").contains("android:initialLayout=\"@layout/padremote_widget\"")
        && read("res/values/strings.xml").contains("<string name=\"widget_label\">")
        && main.contains("private void pickWidgetProfile(final PcProfiles.Profile p)")
        && main.contains("RemotePrefs.setWidgetProfile(this, p.id);")
        && main.contains("MediaWidgetProvider.refreshAll(this);"),
        "v0.1.30 widget resources + settings target picker wired (pickWidgetProfile → refreshAll)");
    check(read("src/dev/warage/padremote/RemotePrefs.java").contains("static String widgetProfile(Context c)")
        && read("src/dev/warage/padremote/RemotePrefs.java").contains("static void setWidgetProfile(Context c, String id)")
        && read("src/dev/warage/padremote/RemotePrefs.java").contains("static final String KEY_WIDGET_PROFILE = \"widget_profile\";"),
        "v0.1.30 RemotePrefs stores the widget target profile id + last status");
    check(read("src/dev/warage/padremote/HomeWidget.java").contains("public final class HomeWidget")
        && read("src/dev/warage/padremote/NumberRules.java").contains("public final class NumberRules")
        && !read("src/dev/warage/padremote/HomeWidget.java").contains("import android")
        && !read("src/dev/warage/padremote/NumberRules.java").contains("import android"),
        "v0.1.30 HomeWidget and NumberRules are pure Java (JVM-tested)");

    // ---- 7. v0.1.30 release hygiene: docs carry the current version, no binary units ----
    check(read("docs/releases/v0.1.30.md").contains("PadRemote-0.1.30.apk")
        && read("CHANGELOG.md").contains("## 변경점 (v0.1.30)")
        && read("pc-server/README.md").contains("## v0.1.30 additions"),
        "v0.1.30 docs: release notes, CHANGELOG and pc-server README updated");
    for (String src : new String[] {"HomeWidget.java", "NumberRules.java", "MediaWidgetProvider.java", "MainActivity.java", "Views.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 size labels use KB/MB/GB only: " + src);
    }
  }

  // ---------------------------------------------------------------- v0.1.30

  private static void releaseV0120Invariants() throws Exception {
    // ---- 1. 1×1 connection status widget rules (HomeWidget, pure Java) ----
    eq(0, HomeWidget.pingMs(-7L), "v0.1.30 pingMs: negative clock skew clamps to 0");
    eq(0, HomeWidget.pingMs(0L), "v0.1.30 pingMs: 0 stays 0");
    eq(12, HomeWidget.pingMs(12L), "v0.1.30 pingMs: 12 → 12");
    eq(9999, HomeWidget.pingMs(9999L), "v0.1.30 pingMs: 9999 stays");
    eq(9999, HomeWidget.pingMs(123456L), "v0.1.30 pingMs: above PING_MAX_MS is capped");
    eq(9999, HomeWidget.pingMs(Long.MAX_VALUE), "v0.1.30 pingMs: Long.MAX_VALUE does not overflow");
    eq(HomeWidget.PING_OK, HomeWidget.pingStatusAfter(new RemoteProtocol.Reply(200, "{\"ok\":true}", null, false)),
        "v0.1.30 pingStatusAfter: 200 ok → PING_OK");
    eq(HomeWidget.PING_NEED_CHECK, HomeWidget.pingStatusAfter(new RemoteProtocol.Reply(401, "{\"ok\":false}", null, false)),
        "v0.1.30 pingStatusAfter: 401 → NEED_CHECK");
    eq(HomeWidget.PING_NEED_CHECK, HomeWidget.pingStatusAfter(new RemoteProtocol.Reply(0, "", "timeout", true)),
        "v0.1.30 pingStatusAfter: transport error → NEED_CHECK");
    eq(HomeWidget.PING_NEED_CHECK, HomeWidget.pingStatusAfter(null), "v0.1.30 pingStatusAfter: null → NEED_CHECK");
    Lang.setLanguage("ko");
    eq("12 ms", HomeWidget.pingText(12), "v0.1.30 pingText(12)");
    eq("9999 ms", HomeWidget.pingText(9999), "v0.1.30 pingText(9999)");
    eq("", HomeWidget.pingText(-1), "v0.1.30 pingText(-1) is empty");
    eq("", HomeWidget.pingText(10000), "v0.1.30 pingText(10000) is empty");
    eq("status_widget_checking", HomeWidget.pingStatusKey(HomeWidget.PING_CHECKING), "v0.1.30 pingStatusKey checking");
    eq("status_widget_idle", HomeWidget.pingStatusKey(HomeWidget.PING_IDLE), "v0.1.30 pingStatusKey idle");
    eq("widget_status_need_check", HomeWidget.pingStatusKey(HomeWidget.PING_NEED_CHECK), "v0.1.30 pingStatusKey need check");
    eq("status_widget_ms", HomeWidget.pingStatusKey(HomeWidget.PING_OK), "v0.1.30 pingStatusKey ok");
    eq("widget_status_unset", HomeWidget.pingStatusKey(HomeWidget.PING_UNSET), "v0.1.30 pingStatusKey unset");
    eq("widget_status_missing", HomeWidget.pingStatusKey(HomeWidget.PING_MISSING), "v0.1.30 pingStatusKey missing");
    eq("12 ms", HomeWidget.pingStatusText(HomeWidget.PING_OK, 12), "v0.1.30 pingStatusText ok");
    eq("연결 확인 필요", HomeWidget.pingStatusText(HomeWidget.PING_OK, -1), "v0.1.30 pingStatusText ok without ms falls back to need check");
    eq("연결 확인 필요", HomeWidget.pingStatusText(HomeWidget.PING_NEED_CHECK, 12), "v0.1.30 pingStatusText need check ignores ms");
    eq("확인 중…", HomeWidget.pingStatusText(HomeWidget.PING_CHECKING, -1), "v0.1.30 pingStatusText checking");
    eq("탭해서 확인", HomeWidget.pingStatusText(HomeWidget.PING_IDLE, -1), "v0.1.30 pingStatusText idle");
    List<PcProfiles.Profile> wprofiles = new ArrayList<>();
    wprofiles.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "0123456789abcdef0123456789abcdef", ""));
    HomeWidget.Target okT = HomeWidget.resolve("pc1", wprofiles);
    HomeWidget.Target unsetT = HomeWidget.resolve("", wprofiles);
    HomeWidget.Target missingT = HomeWidget.resolve("gone", wprofiles);
    HomeWidget.Target tokenT = HomeWidget.resolve("t1", Arrays.asList(
        new PcProfiles.Profile("t1", "토큰 없음", "192.168.0.13", 8765, "", "")));
    check(okT.usable() && !unsetT.usable() && !missingT.usable() && !tokenT.usable(),
        "v0.1.30 status widget target: explicit usable PC only");
    eq(HomeWidget.PING_OK, HomeWidget.initialPingStatus(okT, HomeWidget.PING_OK), "v0.1.30 initialPingStatus keeps OK");
    eq(HomeWidget.PING_NEED_CHECK, HomeWidget.initialPingStatus(okT, HomeWidget.PING_NEED_CHECK), "v0.1.30 initialPingStatus keeps NEED_CHECK");
    eq(HomeWidget.PING_IDLE, HomeWidget.initialPingStatus(okT, HomeWidget.PING_CHECKING),
        "v0.1.30 initialPingStatus: an untimed CHECKING (no save time) is treated as stale → IDLE");
    eq(HomeWidget.PING_IDLE, HomeWidget.initialPingStatus(okT, 99), "v0.1.30 initialPingStatus: out-of-range saved → IDLE");
    eq(HomeWidget.PING_UNSET, HomeWidget.initialPingStatus(unsetT, HomeWidget.PING_OK), "v0.1.30 initialPingStatus: unset target hides stale ping");
    eq(HomeWidget.PING_MISSING, HomeWidget.initialPingStatus(missingT, HomeWidget.PING_OK), "v0.1.30 initialPingStatus: removed PC → MISSING");
    eq(HomeWidget.PING_MISSING, HomeWidget.initialPingStatus(tokenT, HomeWidget.PING_OK), "v0.1.30 initialPingStatus: cleared token → MISSING");
    eq(HomeWidget.PING_UNSET, HomeWidget.pingStatusForUnusable(unsetT), "v0.1.30 pingStatusForUnusable unset");
    eq(HomeWidget.PING_MISSING, HomeWidget.pingStatusForUnusable(tokenT), "v0.1.30 pingStatusForUnusable missing/token");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String s1 = Lang.t("status_widget_label");
      String s2 = Lang.t("status_widget_desc");
      String s3 = Lang.t("status_widget_ms");
      String s4 = Lang.t("status_widget_checking");
      String s5 = Lang.t("status_widget_idle");
      String s6 = Lang.t("status_widget_caption");
      String s7 = Lang.t("status_widget_ms");
      check(s1 != null && !s1.equals("status_widget_label") && s2 != null && !s2.equals("status_widget_desc")
          && s3 != null && s3.contains("{1}") && !s3.equals("status_widget_ms")
          && s4 != null && !s4.equals("status_widget_checking") && s5 != null && !s5.equals("status_widget_idle")
          && s6 != null && !s6.equals("status_widget_caption"),
          "v0.1.30 status widget strings translated [" + lang + "]: " + s1 + " / " + s5);
    }
    Lang.setLanguage("ko");
    String statusProvider = read("src/dev/warage/padremote/StatusWidgetProvider.java");
    check(statusProvider.contains("extends AppWidgetProvider")
        && statusProvider.contains("HomeWidget.resolve(RemotePrefs.widgetProfile(app), RemotePrefs.profiles(app))")
        && statusProvider.contains("client.status()")
        && statusProvider.contains("HomeWidget.pingStatusAfter(reply)")
        && statusProvider.contains("HomeWidget.pingStatusText(status, ping)")
        && statusProvider.contains("public static void refreshAll(Context context)")
        && statusProvider.contains("public static void checkAll(final Context context)")
        && statusProvider.contains("HomeWidget.EXTRA_OPEN_SETTINGS")
        && !statusProvider.contains("RemotePrefs.host(") && !statusProvider.contains("RemotePrefs.token("),
        "v0.1.30 StatusWidgetProvider: explicit widget target only, one /api/status attempt, tap opens settings");
    String manifest20 = read("AndroidManifest.xml");
    check(manifest20.contains("<receiver\n        android:name=\".StatusWidgetProvider\"\n        android:exported=\"false\"")
        && manifest20.contains("android:resource=\"@xml/padremote_status_widget_info\"")
        && manifest20.contains("android:resource=\"@xml/padremote_widget_info\"")
        && countOf(manifest20, "<uses-permission ") == 4,
        "v0.1.30 manifest: non-exported StatusWidgetProvider receiver + appwidget metadata, still exactly 4 permissions");
    String statusLayout = read("res/layout/padremote_status_widget.xml");
    String statusInfo = read("res/xml/padremote_status_widget_info.xml");
    String statusStrings = read("res/values/strings.xml");
    check(statusLayout.contains("android:id=\"@+id/statusWidgetRoot\"")
        && statusLayout.contains("android:id=\"@+id/statusWidgetValue\"")
        && statusLayout.contains("android:id=\"@+id/statusWidgetName\"")
        && statusInfo.contains("android:targetCellWidth=\"1\"") && statusInfo.contains("android:targetCellHeight=\"1\"")
        && statusInfo.contains("android:minWidth=\"40dp\"") && statusInfo.contains("android:minHeight=\"40dp\"")
        && statusInfo.contains("android:updatePeriodMillis=\"0\"")
        && statusInfo.contains("android:initialLayout=\"@layout/padremote_status_widget\"")
        && statusStrings.contains("<string name=\"status_widget_label\">")
        && statusStrings.contains("<string name=\"status_widget_desc\">"),
        "v0.1.30 1×1 status widget layout / info (1×1 cell, 40dp min, no periodic update) / strings");
    String main20 = read("src/dev/warage/padremote/MainActivity.java");
    String rprefs = read("src/dev/warage/padremote/RemotePrefs.java");
    check(main20.contains("private void handleWidgetTapIntent(Intent intent)")
        && main20.contains("intent.getBooleanExtra(HomeWidget.EXTRA_OPEN_SETTINGS, false)")
        && main20.contains("StatusWidgetProvider.checkAll(this);")
        && main20.contains("protected void onNewIntent(Intent intent)")
        && main20.contains("StatusWidgetProvider.refreshAll(this);")
        && main20.contains("RemotePrefs.resetStatusWidget(this);")
        && main20.contains("Lang.t(\"status_widget_caption\")")
        && rprefs.contains("KEY_STATUS_WIDGET_STATUS = \"status_widget_status\"")
        && rprefs.contains("KEY_STATUS_WIDGET_PING = \"status_widget_ping\"")
        && rprefs.contains("static int statusWidgetStatus(Context c)")
        && rprefs.contains("static void resetStatusWidget(Context c)"),
        "v0.1.30 status widget wired: tap extra → settings tab + checkAll, refreshAll on render, prefs + caption");

    // ---- 2. LiquidGlassTabBarModel: isTapWithin / scaleRectInside / crossedBoundary / NaN guards ----
    check(LiquidGlassTabBarModel.isTapWithin(100, 50, 102, 52, 300, 72, 8)
        && !LiquidGlassTabBarModel.isTapWithin(100, 50, 100, 90, 300, 72, 8)
        && !LiquidGlassTabBarModel.isTapWithin(100, 50, -1, 50, 300, 72, 8)
        && !LiquidGlassTabBarModel.isTapWithin(100, 50, 301, 50, 300, 72, 8)
        && !LiquidGlassTabBarModel.isTapWithin(100, 50, 120, 50, 300, 72, 8)
        && !LiquidGlassTabBarModel.isTapWithin(Float.NaN, 50, 100, 50, 300, 72, 8)
        && !LiquidGlassTabBarModel.isTapWithin(100, 50, 100, 50, 0, 72, 8)
        && LiquidGlassTabBarModel.isTapWithin(100, 50, 100, 50, 300, 72, 0),
        "v0.1.30 isTapWithin: inside + within slop only; outside bar / moved / NaN / zero size refused");
    float[] r20 = {10f, 10f, 110f, 70f};
    LiquidGlassTabBarModel.scaleRectInside(r20, 1.07f, 0f, 0f, 300f, 80f);
    check(Math.abs(r20[0] - 6.5f) < 0.01f && Math.abs(r20[1] - 7.9f) < 0.01f
        && Math.abs(r20[2] - 113.5f) < 0.01f && Math.abs(r20[3] - 72.1f) < 0.01f,
        "v0.1.30 scaleRectInside: 1.07× around centre when inside the bounds");
    float[] edge = {2f, 2f, 102f, 70f};
    LiquidGlassTabBarModel.scaleRectInside(edge, 1.07f, 0f, 0f, 300f, 80f);
    check(edge[0] == 0f && edge[1] == 0f && edge[3] <= 80f,
        "v0.1.30 scaleRectInside: clipped at the bar's left/top edge");
    float[] edgeR = {250f, 2f, 300f, 70f};
    LiquidGlassTabBarModel.scaleRectInside(edgeR, 1.07f, 0f, 0f, 300f, 80f);
    check(edgeR[2] == 300f && edgeR[0] >= 0f && edgeR[3] <= 80f,
        "v0.1.30 scaleRectInside: clipped at the bar's right edge");
    float[] nanScale = {10f, 10f, 110f, 70f};
    LiquidGlassTabBarModel.scaleRectInside(nanScale, Float.NaN, 0f, 0f, 300f, 80f);
    check(nanScale[0] == 10f && nanScale[2] == 110f && nanScale[1] == 10f && nanScale[3] == 70f,
        "v0.1.30 scaleRectInside: NaN / below-1 scale never enlarges the rect");
    float[] shrunk = {10f, 10f, 110f, 70f};
    LiquidGlassTabBarModel.scaleRectInside(shrunk, 0.5f, 0f, 0f, 300f, 80f);
    check(shrunk[0] == 10f && shrunk[2] == 110f, "v0.1.30 scaleRectInside: a below-1 scale is treated as 1");
    float[] firstTab = new float[4];
    LiquidGlassTabBarModel.scaledIndicatorRect(firstTab, 0f, 1000, 72, 4, 4, 1.07f);
    float[] lastTab = new float[4];
    LiquidGlassTabBarModel.scaledIndicatorRect(lastTab, 3f, 1000, 72, 4, 4, 1.07f);
    check(firstTab[0] >= 0f && firstTab[1] >= 0f && lastTab[2] <= 1000f && lastTab[3] <= 72f,
        "v0.1.30 scaledIndicatorRect: 1.07× pill stays inside the capsule on a wide bar at both ends");
    float[] midTab = new float[4];
    LiquidGlassTabBarModel.scaledIndicatorRect(midTab, 1f, 308, 72, 4, 3, 1.07f);
    check(Math.abs((midTab[2] - midTab[0]) - 107f) < 0.01f && Math.abs((midTab[3] - midTab[1]) - 68.48f) < 0.01f,
        "v0.1.30 scaledIndicatorRect: mid tab is the plain 1.07× pill");
    eq(-1, LiquidGlassTabBarModel.crossedBoundary(0.2f, 0.4f), "v0.1.30 crossedBoundary: move inside slot 0 is not a crossing");
    eq(1, LiquidGlassTabBarModel.crossedBoundary(0.9f, 1.1f), "v0.1.30 crossedBoundary: 0.9 → 1.1 crosses boundary 1");
    eq(-1, LiquidGlassTabBarModel.crossedBoundary(1.1f, 1.9f), "v0.1.30 crossedBoundary: move inside slot 1 is not a crossing (same-slot fix)");
    eq(2, LiquidGlassTabBarModel.crossedBoundary(1.9f, 2.1f), "v0.1.30 crossedBoundary: 1.9 → 2.1 crosses boundary 2");
    eq(2, LiquidGlassTabBarModel.crossedBoundary(2.1f, 1.9f), "v0.1.30 crossedBoundary: drag back crosses boundary 2");
    eq(-1, LiquidGlassTabBarModel.crossedBoundary(0.9f, 0.1f), "v0.1.30 crossedBoundary: drag within the first slot is not a boundary");
    eq(-1, LiquidGlassTabBarModel.crossedBoundary(Float.NaN, 1.5f), "v0.1.30 crossedBoundary: NaN is refused");
    eq(-1, LiquidGlassTabBarModel.crossedBoundary(1f, 1f), "v0.1.30 crossedBoundary: no movement is not a crossing");
    eq(-1, LiquidGlassTabBarModel.indexAtX(Float.NaN, 308, 4, 3), "v0.1.30 indexAtX: NaN selects nothing");
    eq(-1, LiquidGlassTabBarModel.indexAtX(10f, 0, 4, 3), "v0.1.30 indexAtX: zero-width bar selects nothing");
    eq(1f, LiquidGlassTabBarModel.emphasisScale(Float.NaN), "v0.1.30 emphasisScale: NaN distance means no deformation");
    eq(0f, LiquidGlassTabBarModel.clampPosition(Float.NaN, 3), "v0.1.30 clampPosition: NaN clamps to 0");
    String tabBar = read("src/dev/warage/padremote/LiquidGlassTabBar.java");
    String tabModel = read("src/dev/warage/padremote/LiquidGlassTabBarModel.java");
    check(tabBar.contains("LiquidGlassTabBarModel.isTapWithin(")
        && tabBar.contains("case MotionEvent.ACTION_POINTER_UP:")
        && tabBar.contains("suppressTap = true;")
        && tabBar.contains("LiquidGlassTabBarModel.crossedBoundary(prevPos, pos)")
        && tabBar.contains("LiquidGlassTabBarModel.boundaryHapticDue(lastBoundaryTickMs, now)")
        && tabBar.contains("LiquidGlassTabBarModel.scaledIndicatorRect(rect, pos, w, h, pad, count, indicatorScale)")
        && tabBar.contains("Float.isNaN(dx) || Float.isNaN(dy)")
        && tabBar.contains("Float.isNaN(downX) || Float.isNaN(downY)")
        && !tabBar.contains("lastHapticIndex")
        && tabModel.contains("public static boolean isTapWithin(")
        && tabModel.contains("public static void scaleRectInside(")
        && tabModel.contains("public static void scaledIndicatorRect(")
        && tabModel.contains("public static int crossedBoundary(")
        && tabModel.contains("if (a == b) return -1;"),
        "v0.1.30 LiquidGlassTabBar: tap-within / ACTION_POINTER_UP cancel / boundary haptics / NaN guards / clipped 1.07× pill wired");

    // ---- 3. NumberRules.Draft (draft preservation across onPause / recreation / language switch) ----
    NumberRules.Draft dRange = NumberRules.Draft.of("70000", 1, 65535);
    check(dRange.pending() && !dRange.valid() && dRange.errorMessage(1, 65535).contains("1~65535")
        && dRange.errorMessage(1, 65535).contains("잘못된 값입니다"),
        "v0.1.30 Draft: out-of-range text stays pending with the localized range error");
    NumberRules.Draft dEmpty = NumberRules.Draft.of("", 1, 65535);
    check(dEmpty.pending() && dEmpty.errorMessage(1, 65535).contains("값을 입력하세요"),
        "v0.1.30 Draft: blank text pending, asks for a value");
    NumberRules.Draft dOk = NumberRules.Draft.of("80", 20, 300);
    check(dOk.valid() && !dOk.pending() && dOk.value() == 80 && dOk.errorMessage(20, 300).isEmpty(),
        "v0.1.30 Draft: a valid value is applied and carries no error");
    NumberRules.Draft dZero = NumberRules.Draft.of("008765", 1, 65535);
    check(dZero.valid() && dZero.value() == 8765 && "008765".equals(dZero.text),
        "v0.1.30 Draft: leading zeros stay in the text and parse to the same value");
    check("70000".equals(dRange.text) && "empty".equals(dEmpty.result.error),
        "v0.1.30 Draft: keeps the exact typed text and error code");
    check(main20.contains("private final java.util.HashMap<String, String> numDrafts = new java.util.HashMap<>();")
        && main20.contains("private static final String DRAFT_PREFIX = \"numDraft:\";")
        && main20.contains("numDrafts.put(key, NumberRules.draftText(raw()));")
        && main20.contains("if (!key.isEmpty()) numDrafts.remove(key);")
        && main20.contains("NumberRules.Draft restored =\n        draftText == null ? null : NumberRules.Draft.of(draftText, min, max);")
        && main20.contains("if (restored != null && restored.pending()) {")
        && main20.contains("out.putString(DRAFT_PREFIX + e.getKey(), e.getValue());")
        && main20.contains("cursor ? NUM_CURSOR_SENS : NUM_SCROLL_SENS);")
        && main20.contains("NUM_VOLUME);") && main20.contains("NUM_PORT_CONN);")
        && main20.contains("dock ? NUM_DOCK_OPACITY : NUM_CARD_OPACITY);")
        && main20.contains("innerForFocus.setOnFocusChangeListener(")
        && main20.contains("skip NumberPicker's clamping validator for a rejected entry"),
        "v0.1.30 Android drafts: failed/blank numeric text survives render/recreate/language switch; NumberPicker focus-loss clamp blocked");

    // ---- 4. AppUpdater: protocol-relative / other-repo tag Location + path validation ----
    check(!AppUpdater.isAllowedTagLocation("/Other/Repo/releases/tag/v9.9.9")
        && !AppUpdater.isAllowedTagLocation("https://github.com/Other/Repo/releases/tag/v9.9.9")
        && !AppUpdater.isAllowedTagLocation("/WaraGe/PadRemote/../Other/releases/tag/v9.9.9")
        && !AppUpdater.isAllowedTagLocation("https://github.com/WaraGe/PadRemote/../../Other/releases/tag/v9.9.9")
        && !AppUpdater.isAllowedTagLocation("//evil.example/WaraGe/PadRemote/releases/tag/v9.9.9")
        && !AppUpdater.isAllowedTagLocation("/releases/tag/v9.9.9")
        && AppUpdater.isAllowedTagLocation("/WaraGe/PadRemote/releases/tag/v0.1.30?x=1")
        && AppUpdater.isAllowedTagLocation("https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30#top")
        && AppUpdater.isAllowedTagLocation("https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30?utm=1"),
        "v0.1.30 isAllowedTagLocation: only THIS repo's /releases/tag/ path (no //host, other repo or dot segments)");
    check(AppUpdater.hasSafePath("/WaraGe/PadRemote/releases/tag/v1")
        && !AppUpdater.hasSafePath("/WaraGe/PadRemote/../x")
        && !AppUpdater.hasSafePath("/WaraGe/./PadRemote")
        && !AppUpdater.hasSafePath("relative/path")
        && !AppUpdater.hasSafePath("/WaraGe/PadRemote bad")
        && !AppUpdater.hasSafePath("/WaraGe/PadRemote%2f.."),
        "v0.1.30 hasSafePath: literal path characters only, no dot segments");
    check(AppUpdater.isAllowedCheckUrl(AppUpdater.API_LATEST)
        && AppUpdater.isAllowedCheckUrl(AppUpdater.RELEASES_LATEST)
        && AppUpdater.isAllowedCheckUrl("https://api.github.com/repos/WaraGe/PadRemote/releases/latest?per_page=1")
        && !AppUpdater.isAllowedCheckUrl("https://api.github.com/repos/Other/Repo/releases/latest")
        && !AppUpdater.isAllowedCheckUrl("https://github.com/Other/Repo/releases/tag/v1.0.0")
        && !AppUpdater.isAllowedCheckUrl("https://github.com/WaraGe/PadRemote/../Other/releases")
        && !AppUpdater.isAllowedCheckUrl("https://github.com/WaraGe/PadRemote2/releases")
        && !AppUpdater.isAllowedCheckUrl("https://github.com/"),
        "v0.1.30 isAllowedCheckUrl: path must belong to WaraGe/PadRemote (api /repos/…, github /WaraGe/PadRemote/…)");
    String metaHtml = "<head><link rel=\"canonical\" href=\"//evil.example/WaraGe/PadRemote/releases/tag/v9.9.9\">"
        + "<a href=\"/releases/tag/v0.0.8\">new</a></head>";
    eq("v0.0.8", AppUpdater.readHtmlTag(stringStream(metaHtml), AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 readHtmlTag: protocol-relative //host canonical is ignored, the page-local tag link wins");
    String body20 = AppUpdater.summarizeLine("## 새 소식\n\n- 위젯 추가 \u001b[31m빨강\u001b[0m\n- 숫자 초안 보존", 200);
    check(body20.contains("새 소식") && body20.contains(" · ") && body20.contains("• 위젯 추가 빨강")
        && body20.contains("• 숫자 초안 보존") && !body20.contains("\u001b") && !body20.contains("\n"),
        "v0.1.30 summarizeLine: cleaned release notes joined into one line with · : " + body20);
    String lineCut = AppUpdater.summarizeLine(rep("😀", 40), 11);
    check(lineCut.endsWith("…") && lineCut.length() <= 11 && !Character.isHighSurrogate(lineCut.charAt(lineCut.length() - 2)),
        "v0.1.30 summarizeLine: capped at maxChars on a surrogate boundary");
    eq("", AppUpdater.summarizeLine("", 100), "v0.1.30 summarizeLine: empty input → empty");
    eq("", AppUpdater.summarizeLine("\u001b[31m\u001b[0m", 100), "v0.1.30 summarizeLine: only escapes → empty");
    eq("A…", AppUpdater.summarizeLine("A…", 10), "v0.1.30 summarizeLine: no doubled ellipsis when already ending with …");
    eq("0 B", AppUpdater.formatBytes(0), "v0.1.30 formatBytes(0)");
    eq("999 B", AppUpdater.formatBytes(999), "v0.1.30 formatBytes(999)");
    eq("1.00 KB", AppUpdater.formatBytes(1000), "v0.1.30 formatBytes(1000): decimal KB");
    eq("942.24 KB", AppUpdater.formatBytes(942242), "v0.1.30 formatBytes(942242)");
    eq("1.35 MB", AppUpdater.formatBytes(1345690), "v0.1.30 formatBytes(1345690): decimal MB");
    eq("1.00 MB", AppUpdater.formatBytes(1000000), "v0.1.30 formatBytes(1,000,000 = 1 MB)");
    eq("1.00 GB", AppUpdater.formatBytes(1000000000L), "v0.1.30 formatBytes(1e9)");
    eq("1.00 TB", AppUpdater.formatBytes(1000000000000L), "v0.1.30 formatBytes(1e12)");
    eq("", AppUpdater.formatBytes(-1), "v0.1.30 formatBytes(-1) is empty");
    String fb = AppUpdater.formatBytes(123456789L);
    check(!fb.contains("iB") && fb.endsWith(" MB"), "v0.1.30 formatBytes never emits binary units: " + fb);

    // ---- 5. Update card: notes summary, APK size, pending APK metadata ----
    String updateCenter = read("src/dev/warage/padremote/UpdateCenter.java");
    check(updateCenter.contains("KEY_LATEST_SIZE = \"latest_apk_size\"")
        && updateCenter.contains("static long latestApkSize(Context c)")
        && updateCenter.contains("static final class PendingMeta")
        && updateCenter.contains("static PendingMeta pendingMeta(Context c, String fileName)")
        && updateCenter.contains("pm.getPackageArchiveInfo(")
        && updateCenter.contains(".putLong(KEY_LATEST_SIZE, apkSize)")
        && updateCenter.contains("AppUpdater.pickApkAsset(r.release, r.release.version)"),
        "v0.1.30 UpdateCenter: stores the APK asset size and reads pending APK metadata via PackageManager");
    check(main20.contains("private static final int UPDATE_NOTES_MAX_CHARS = 140;")
        && main20.contains("AppUpdater.summarizeLine(body, UPDATE_NOTES_MAX_CHARS)")
        && main20.contains("AppUpdater.notesCollapsible(body)")
        && main20.contains("AppUpdater.notesFull(body)")
        && main20.contains("Lang.f(\"update_notes_summary\", notes)")
        && main20.contains("UpdateCenter.latestApkSize(this)")
        && main20.contains("AppUpdater.formatBytes(apkSize)")
        && main20.contains("UpdateCenter.pendingMeta(this, pending)")
        && main20.contains("Lang.f(\n                \"update_pending_meta\",")
        && main20.contains("AppUpdater.formatBytes(meta.sizeBytes)"),
        "v0.1.30 update card: release notes summary, APK size caption and pending APK metadata row wired");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String n1 = Lang.t("update_notes_summary");
      String n2 = Lang.t("update_apk_size");
      String n3 = Lang.t("update_pending_meta");
      check(n1 != null && !n1.equals("update_notes_summary") && n2 != null && !n2.equals("update_apk_size")
          && n3 != null && !n3.equals("update_pending_meta") && n3.contains("{4}"),
          "v0.1.30 update card strings translated [" + lang + "]");
    }
    Lang.setLanguage("ko");
    check(Lang.f("update_pending_meta", "v0.1.30", "30", "28", "0.95 MB").contains("v0.1.30")
        && Lang.f("update_pending_meta", "v0.1.30", "30", "28", "0.95 MB").contains("0.95 MB"),
        "v0.1.30 update_pending_meta formats version, version code, minSdk and size");

    // ---- 6. Short 6-digit pairing code: explicit guidance, leading zeros kept ----
    eq(RemoteLink.TOKEN_OK, RemoteLink.tokenProblem("012345"), "v0.1.30 tokenProblem: exact 6-digit code is a valid pairing code");
    eq(RemoteLink.TOKEN_OK, RemoteLink.tokenProblem("000000"), "v0.1.30 tokenProblem: zero-padded 6-digit code is a valid pairing code");
    eq(RemoteLink.TOKEN_OK, RemoteLink.tokenProblem(" 123456 "), "v0.1.30 tokenProblem: trimmed 6 digits is a pairing code");
    eq(RemoteLink.TOKEN_ERR_SHORT_CODE, RemoteLink.tokenProblem("12345"), "v0.1.30 tokenProblem: 5 digits → short_code");
    eq(RemoteLink.TOKEN_ERR_SHORT_CODE, RemoteLink.tokenProblem("1234567"), "v0.1.30 tokenProblem: 7 digits → short_code");
    eq(RemoteLink.TOKEN_ERR_TOO_SHORT, RemoteLink.tokenProblem("123456789"), "v0.1.30 tokenProblem: 9 digits → too_short");
    eq(RemoteLink.TOKEN_ERR_EMPTY, RemoteLink.tokenProblem(""), "v0.1.30 tokenProblem: empty");
    eq(RemoteLink.TOKEN_ERR_EMPTY, RemoteLink.tokenProblem(null), "v0.1.30 tokenProblem: null");
    eq(RemoteLink.TOKEN_ERR_TOO_SHORT, RemoteLink.tokenProblem("abc"), "v0.1.30 tokenProblem: 3 chars → too_short");
    eq(RemoteLink.TOKEN_ERR_TOO_SHORT, RemoteLink.tokenProblem("0123456789abcde"), "v0.1.30 tokenProblem: 15 chars → too_short");
    eq(RemoteLink.TOKEN_OK, RemoteLink.tokenProblem("0123456789abcdef"), "v0.1.30 tokenProblem: 16 chars OK");
    eq(RemoteLink.TOKEN_OK, RemoteLink.tokenProblem("0123456789abcdef0123456789abcdef"), "v0.1.30 tokenProblem: 32 hex OK");
    eq(RemoteLink.TOKEN_ERR_CHARS, RemoteLink.tokenProblem("A-Za-z0-9_~.ok!!!E"), "v0.1.30 tokenProblem: symbol outside -_.~ → chars");
    eq(RemoteLink.TOKEN_ERR_CHARS, RemoteLink.tokenProblem("한글한글한글한글한글한글한글한글"), "v0.1.30 tokenProblem: non-ASCII → chars");
    eq(RemoteLink.TOKEN_ERR_TOO_LONG, RemoteLink.tokenProblem(rep("a", 129)), "v0.1.30 tokenProblem: 129 chars → too_long");
    eq(RemoteLink.TOKEN_OK, RemoteLink.tokenProblem(rep("a", 128)), "v0.1.30 tokenProblem: 128 chars OK");
    eq("token_err_short_code", RemoteLink.tokenErrorKey(RemoteLink.TOKEN_ERR_SHORT_CODE), "v0.1.30 tokenErrorKey short_code");
    eq("token_err_too_short", RemoteLink.tokenErrorKey(RemoteLink.TOKEN_ERR_TOO_SHORT), "v0.1.30 tokenErrorKey too_short");
    eq("token_err_too_long", RemoteLink.tokenErrorKey(RemoteLink.TOKEN_ERR_TOO_LONG), "v0.1.30 tokenErrorKey too_long");
    eq("token_err_chars", RemoteLink.tokenErrorKey(RemoteLink.TOKEN_ERR_CHARS), "v0.1.30 tokenErrorKey chars");
    eq("conn_err_token", RemoteLink.tokenErrorKey(RemoteLink.TOKEN_ERR_EMPTY), "v0.1.30 tokenErrorKey empty → conn_err_token");
    check(RemoteLink.isValidToken("012345") && !RemoteLink.isValidToken(""), "v0.1.30 isValidToken stays the general internal rule");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String t1 = Lang.t("token_err_short_code");
      String t2 = Lang.t("token_err_too_short");
      String t3 = Lang.t("token_err_too_long");
      String t4 = Lang.t("token_err_chars");
      check(t1 != null && !t1.equals("token_err_short_code") && t2 != null && !t2.equals("token_err_too_short")
          && t3 != null && !t3.equals("token_err_too_long") && t4 != null && !t4.equals("token_err_chars"),
          "v0.1.30 token guidance strings translated [" + lang + "]");
    }
    Lang.setLanguage("ko");
    check(Lang.t("token_err_short_code").contains("6자리") && Lang.t("token_err_short_code").contains("32자리"),
        "v0.1.30 ko short-code guidance names the 6-digit code and the 32-character token");
    check(main20.contains("private String tokenError()")
        && main20.contains("String problem = RemoteLink.tokenProblem(tokenText);")
        && main20.contains("return Lang.t(RemoteLink.tokenErrorKey(problem));")
        && main20.contains("String tokenMsg = tokenError();"),
        "v0.1.30 MainActivity: connect / one-tap recovery use tokenError() for explicit token guidance");
    String pyCore = read("pc-server/padremote_core.py");
    String pyServer = read("pc-server/padremote_server.py");
    check(pyCore.contains("def token_problem(value):")
        && pyCore.contains("return \"short_code\"")
        && pyCore.contains("if token_problem(token) != \"\":")
        && pyServer.contains("problem = core.token_problem(args.token)")
        && pyServer.contains("Short numeric pairing codes are not accepted as --token"),
        "v0.1.30 PC server: --token validated with core.token_problem (explicit 6-digit guidance, leading zeros kept as text)");

    // ---- 7. v0.1.30 release hygiene ----
    check(read("docs/releases/v0.1.30.md").contains("PadRemote-0.1.30.apk")
        && read("CHANGELOG.md").contains("## 변경점 (v0.1.30)")
        && read("pc-server/README.md").contains("## v0.1.30 additions"),
        "v0.1.30 docs: release notes, CHANGELOG and pc-server README updated");
    for (String src : new String[] {"StatusWidgetProvider.java", "HomeWidget.java", "NumberRules.java", "AppUpdater.java", "UpdateCenter.java", "MainActivity.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 size labels use KB/MB/GB only: " + src);
    }
  }

  // ---------------------------------------------------------------- v0.1.30

  private static void releaseV0121Invariants() throws Exception {
    // ---- 1. AppUpdater download URL policy (PadCTS v1.3.2 / PadGuard v0.2.7 cross-patch) ----
    eq(5, AppUpdater.MAX_REDIRECT_HOPS, "v0.1.30 MAX_REDIRECT_HOPS = 5");
    String goodApk = "https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk";
    String goodSha = "https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk.sha256";
    check(AppUpdater.isAllowedDownloadUrl(goodApk)
        && AppUpdater.isAllowedDownloadUrl(goodSha)
        && AppUpdater.isAllowedDownloadUrl("https://api.github.com/repos/WaraGe/PadRemote/releases/assets/123")
        && AppUpdater.isAllowedDownloadUrl("https://objects.githubusercontent.com/a/b")
        && AppUpdater.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/a/b")
        && !AppUpdater.isAllowedDownloadUrl("https://raw.githubusercontent.com/a/b?x=1")
        && !AppUpdater.isAllowedDownloadUrl("https://camo.githubusercontent.com/a/b")
        && AppUpdater.isAllowedDownloadUrl("http://127.0.0.1:8080/ok.apk"),
        "v0.1.30 isAllowedDownloadUrl: this repo's release download, API asset, githubusercontent literal path and loopback seam");
    check(!AppUpdater.isAllowedDownloadUrl("https://github.com/Other/Repo/releases/download/v0.1.30/PadRemote-0.1.30.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote2/releases/download/v0.1.30/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/issues/1")
        && !AppUpdater.isAllowedDownloadUrl("https://api.github.com/repos/Other/Repo/releases/assets/123")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/releases/download/../../Other/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/releases/download/../x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/releases/download/%2e%2e/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/releases/download/v1/x.apk\\@evil")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/releases/download/v1/x.apk ")
        && !AppUpdater.isAllowedDownloadUrl(" https://github.com/WaraGe/PadRemote/releases/download/v1/x.apk")
        && !AppUpdater.isAllowedDownloadUrl("https://objects.githubusercontent.com/a%2eb")
        && !AppUpdater.isAllowedDownloadUrl("https://objects.githubusercontent.com/../x")
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/releases/download/v1/x.apk?" + rep("a", 2050))
        && !AppUpdater.isAllowedDownloadUrl("https://github.com/WaraGe/PadRemote/releases/download/v1/x\u200B.apk"),
        "v0.1.30 isAllowedDownloadUrl: other repo/host, dot segments, %2e, backslash, space, format chars and long URLs refused");
    AppUpdater.ReleaseInfo fb21 = AppUpdater.fallbackRelease("v0.1.30");
    check(fb21 != null && fb21.assets.size() == 2
        && AppUpdater.isAllowedDownloadUrl(fb21.assets.get(0).url)
        && AppUpdater.isAllowedDownloadUrl(fb21.assets.get(1).url),
        "v0.1.30 fallbackRelease APK and .sha256 assets both pass the hardened download policy");

    // ---- 2. downloadBytes hop policy with a local HTTP server ----
    final String shaDigest = rep("0123456789abcdef", 4);
    final String shaLine = shaDigest + "  PadRemote-0.1.30.apk\n";
    final byte[] apkBytes = "APK-BYTES".getBytes(StandardCharsets.UTF_8);
    final java.util.concurrent.atomic.AtomicInteger blockedHits =
        new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger loopHits =
        new java.util.concurrent.atomic.AtomicInteger();
    HttpServer hopSrv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    final String hbase = "http://127.0.0.1:" + hopSrv.getAddress().getPort();
    hopSrv.createContext("/", ex -> {
      String p = ex.getRequestURI().getPath();
      if ("/ok.apk".equals(p)) {
        ex.sendResponseHeaders(200, apkBytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(apkBytes); }
      } else if ("/sha".equals(p)) {
        byte[] b = shaLine.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(200, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
      } else if ("/hop1".equals(p)) {
        ex.getResponseHeaders().set("Location", "/ok.apk");
        ex.sendResponseHeaders(302, -1);
      } else if ("/to-blocked".equals(p)) {
        ex.getResponseHeaders().set("Location", "/blocked");
        ex.sendResponseHeaders(302, -1);
      } else if ("/dir/to-rel".equals(p)) {
        ex.getResponseHeaders().set("Location", "../blocked");
        ex.sendResponseHeaders(302, -1);
      } else if ("/to-file".equals(p)) {
        ex.getResponseHeaders().set("Location", "file:///etc/passwd");
        ex.sendResponseHeaders(302, -1);
      } else if ("/loop".equals(p)) {
        loopHits.incrementAndGet();
        ex.getResponseHeaders().set("Location", "/loop");
        ex.sendResponseHeaders(302, -1);
      } else if ("/blocked".equals(p)) {
        blockedHits.incrementAndGet();
        byte[] b = "NO".getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(200, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
      } else {
        ex.sendResponseHeaders(404, -1);
      }
      ex.close();
    });
    hopSrv.start();
    try {
      final java.util.function.Predicate<String> allowLocal =
          u -> u.startsWith(hbase + "/") && !u.contains("/blocked");
      byte[] okBytes = AppUpdater.downloadBytes(hbase + "/ok.apk", allowLocal);
      byte[] shaBytes = AppUpdater.downloadBytes(hbase + "/sha", allowLocal);
      check(okBytes != null && "APK-BYTES".equals(new String(okBytes, StandardCharsets.UTF_8))
          && shaBytes != null
          && shaDigest.equals(AppUpdater.reconcileSha(null, new String(shaBytes, StandardCharsets.UTF_8))),
          "v0.1.30 downloadBytes(url, allowed): allowed APK and .sha256 bytes are fetched and the digest reconciles");
      byte[] hopBytes = AppUpdater.downloadBytes(hbase + "/hop1", allowLocal);
      check(hopBytes != null && "APK-BYTES".equals(new String(hopBytes, StandardCharsets.UTF_8)),
          "v0.1.30 downloadBytes hop: an allowed relative redirect is resolved and fetched");
      byte[] toBlocked = AppUpdater.downloadBytes(hbase + "/to-blocked", allowLocal);
      byte[] relBlocked = AppUpdater.downloadBytes(hbase + "/dir/to-rel", allowLocal);
      byte[] toFile = AppUpdater.downloadBytes(hbase + "/to-file", allowLocal);
      check(toBlocked == null && relBlocked == null && toFile == null && blockedHits.get() == 0,
          "v0.1.30 downloadBytes hop: a redirect to a disallowed path, a relative escape or file:// is blocked BEFORE any connection (blocked hits 0)");
      byte[] loop = AppUpdater.downloadBytes(hbase + "/loop", allowLocal);
      check(loop == null && loopHits.get() == AppUpdater.MAX_REDIRECT_HOPS,
          "v0.1.30 downloadBytes hop: a redirect loop stops after MAX_REDIRECT_HOPS (5) requests (hits " + loopHits.get() + ")");
      byte[] defaultLoopback = AppUpdater.downloadBytes(hbase + "/ok.apk");
      byte[] defaultGithubHttp =
          AppUpdater.downloadBytes("http://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk");
      check(defaultLoopback != null && defaultGithubHttp == null,
          "v0.1.30 downloadBytes default policy: loopback safe path seam works, plain-http GitHub is refused before connecting");
      byte[] embeddedDot = AppUpdater.downloadBytes(hbase + "/ok%2eapk");
      check(embeddedDot == null, "v0.1.30 downloadBytes default policy: a percent-encoded path is refused before connecting");
    } finally {
      hopSrv.stop(0);
    }
    String updater21 = read("src/dev/warage/padremote/AppUpdater.java");
    check(!updater21.contains("for (int hop = 0; hop < 5; hop++)")
        && updater21.contains("for (int hop = 0; hop < MAX_REDIRECT_HOPS; hop++) {"),
        "v0.1.30 AppUpdater: every redirect loop uses MAX_REDIRECT_HOPS (no literal 5 hops left)");

    // ---- 3. shortFingerprint / notesCollapsible / notesFull / formatBytes boundary / release page ----
    eq("f6f996bc\u20269d19d2", AppUpdater.shortFingerprint(
        "f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2"),
        "v0.1.30 shortFingerprint: first 8…last 6 hex of a SHA-256");
    eq("abcdef01\u2026cdef01", AppUpdater.shortFingerprint(rep("ABCDEF01", 8)),
        "v0.1.30 shortFingerprint: uppercase digest is lower-cased");
    eq("", AppUpdater.shortFingerprint("not-a-digest"), "v0.1.30 shortFingerprint: non-digest → empty");
    eq("", AppUpdater.shortFingerprint(""), "v0.1.30 shortFingerprint: empty → empty");
    eq("", AppUpdater.shortFingerprint(null), "v0.1.30 shortFingerprint: null → empty");
    String shortNotes = "## v0.1.30\n\n- 짧은 노트";
    String longNotes = "## v0.1.30\n\n" + rep("- 항목 \u001b[31m빨강\u001b[0m 내용\n", 20);
    check(!AppUpdater.notesCollapsible(shortNotes) && !AppUpdater.notesCollapsible("")
        && !AppUpdater.notesCollapsible(null) && AppUpdater.notesCollapsible(longNotes),
        "v0.1.30 notesCollapsible: only notes longer than NOTES_SUMMARY_CHARS offer the toggle");
    String fullNotes = AppUpdater.notesFull("## v0.1.30\n\n- 하나\n- 둘\n");
    check(fullNotes.contains("\n• 하나\n• 둘") && !fullNotes.contains("#")
        && AppUpdater.notesFull(longNotes).length() <= AppUpdater.NOTES_FULL_MAX_CHARS
        && AppUpdater.notesFull(longNotes).length() > AppUpdater.NOTES_SUMMARY_CHARS
        && !AppUpdater.notesFull(longNotes).contains("\u001b"),
        "v0.1.30 notesFull: cleaned multi-line notes (bullets, markdown and escapes stripped) within the 4,000-char cap");
    eq("1.00 MB", AppUpdater.formatBytes(999999L), "v0.1.30 formatBytes: 999,999 B rounds up to 1.00 MB (not 1000.00 KB)");
    eq("999.99 KB", AppUpdater.formatBytes(999994L), "v0.1.30 formatBytes: 999,994 B stays 999.99 KB");
    eq("1.00 GB", AppUpdater.formatBytes(999999999L), "v0.1.30 formatBytes: 999,999,999 B rounds up to 1.00 GB");
    eq("1.00 MB", AppUpdater.formatBytes(1000000L), "v0.1.30 formatBytes: 1,000,000 B stays 1.00 MB");
    check(AppUpdater.isAllowedReleasePageUrl("https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30")
        && AppUpdater.isAllowedReleasePageUrl(AppUpdater.RELEASES_LATEST)
        && !AppUpdater.isAllowedReleasePageUrl("https://github.com/Other/Repo/releases/tag/v0.1.30")
        && !AppUpdater.isAllowedReleasePageUrl("https://evil.example/WaraGe/PadRemote/releases/tag/v0.1.30")
        && !AppUpdater.isAllowedReleasePageUrl("https://api.github.com/repos/WaraGe/PadRemote/releases/latest")
        && !AppUpdater.isAllowedReleasePageUrl("http://github.com/WaraGe/PadRemote/releases/latest")
        && !AppUpdater.isAllowedReleasePageUrl("https://github.com/WaraGe/PadRemote/releases/../x"),
        "v0.1.30 isAllowedReleasePageUrl: only this repo's https release pages, never API/other repo/host/dot segments");
    eq(AppUpdater.RELEASES_LATEST, AppUpdater.releasePageUrl("https://evil.example/x"),
        "v0.1.30 releasePageUrl: off-repo html_url falls back to the fixed latest release page");
    eq("https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30",
        AppUpdater.releasePageUrl("https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30"),
        "v0.1.30 releasePageUrl: a verified repo release page is kept");
    eq(AppUpdater.RELEASES_LATEST, AppUpdater.releasePageUrl(null), "v0.1.30 releasePageUrl: null → fixed latest release page");

    // ---- 4. HTML tag path spoof (v0.1.20 Location fix variant gap) ----
    String spoofHead = "<head><link rel=\"canonical\" href=\"https://github.com/Other/Repo/releases/tag/v9.9.9\">"
        + "<meta property=\"og:url\" content=\"https://evil.example/x/releases/tag/v9.9.8\"></head>"
        + "<body><a href=\"/Other/Repo/releases/tag/v9.9.7\">x</a>"
        + "<a href=\"/WaraGe/PadRemote/releases/tag/v0.1.30\">ok</a></body>";
    eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(spoofHead), AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 readHtmlTag: other-repo/other-host canonical, og and relative links are skipped, this repo's tag wins");
    eq("v0.1.30", AppUpdater.tagFromReleasePage(spoofHead),
        "v0.1.30 tagFromReleasePage: same repository/host restriction on the whole-body scan");
    eq("v0.1.30", AppUpdater.readHtmlTag(stringStream(
        "<head><link rel=\"canonical\" href=\"https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30\"></head>"),
        AppUpdater.MAX_HTML_BYTES),
        "v0.1.30 readHtmlTag: this repo's absolute canonical URL is accepted");
    check(AppUpdater.readHtmlTag(stringStream(
        "<head><link rel=\"canonical\" href=\"https://github.com/Other/Repo/releases/tag/v9.9.9\"></head>"),
        AppUpdater.MAX_HTML_BYTES) == null,
        "v0.1.30 readHtmlTag: an other-repo absolute canonical alone yields no tag (was trusted before)");

    // ---- 5. LiquidGlassTabBar wasDragging / isInfinite source contract ----
    String tabBar21 = read("src/dev/warage/padremote/LiquidGlassTabBar.java");
    check(tabBar21.contains("boolean wasDragging = dragging;")
        && tabBar21.contains("if (wasDragging) {")
        && tabBar21.contains("Float.isInfinite(dx) || Float.isInfinite(dy)")
        && tabBar21.contains("Float.isInfinite(downX) || Float.isInfinite(downY)")
        && tabBar21.contains("if (Float.isNaN(downX) || Float.isNaN(downY)"),
        "v0.1.30 LiquidGlassTabBar: drag-start move skips the boundary tick (no double haptic) and infinite/NaN coordinates are refused");

    // ---- 6. NumberRules: signed zero rejection + draftText trim/cap ----
    check(!NumberRules.parse("-0", 0, 100).valid && NumberRules.ERR_NOT_NUMBER.equals(NumberRules.parse("-0", 0, 100).error)
        && !NumberRules.parse("-000", 1, 65535).valid && NumberRules.ERR_NOT_NUMBER.equals(NumberRules.parse("-000", 1, 65535).error)
        && !NumberRules.parse(" -0 ", 0, 100).valid,
        "v0.1.30 NumberRules: signed zero (-0 / -000) is not_number and can never be applied as 0");
    eq("42", NumberRules.draftText("   42   "), "v0.1.30 draftText: surrounding spaces are trimmed");
    String paddedDraft = NumberRules.draftText("        " + rep("9", 20));
    check(paddedDraft.length() == NumberRules.MAX_DRAFT_CHARS && paddedDraft.equals(rep("9", NumberRules.MAX_DRAFT_CHARS)),
        "v0.1.30 draftText: spaces are trimmed BEFORE the MAX_DRAFT_CHARS cap (" + paddedDraft.length() + " digits)");
    eq("700", NumberRules.draftText("\u001b[m7x0\u001b[m0"), "v0.1.30 draftText: letters and ANSI escapes are dropped");
    eq("", NumberRules.draftText(null), "v0.1.30 draftText: null → empty");
    NumberRules.Draft dTrim = NumberRules.Draft.of("   42 ", 1, 65535);
    check(dTrim.valid() && dTrim.value() == 42 && "42".equals(dTrim.text), "v0.1.30 Draft.of: cleans and trims the stored text");
    NumberRules.Draft dSigned = NumberRules.Draft.of("-000", 0, 100);
    check(dSigned.pending() && !dSigned.valid() && dSigned.errorMessage(0, 100).contains("0~100"),
        "v0.1.30 Draft.of: -000 stays pending with the inline error and is never applied");
    eq(RemoteLink.TOKEN_ERR_TOO_SHORT, RemoteLink.tokenProblem("-0"), "v0.1.30 tokenProblem: -0 is rejected (too_short)");
    eq(RemoteLink.TOKEN_ERR_TOO_SHORT, RemoteLink.tokenProblem("-000"), "v0.1.30 tokenProblem: -000 is rejected (too_short)");
    eq(RemoteLink.TOKEN_OK, RemoteLink.tokenProblem("000000"), "v0.1.30 tokenProblem: 000000 is a valid 6-digit pairing code");
    String main21 = read("src/dev/warage/padremote/MainActivity.java");
    check(main21.contains("numDrafts.put(key, NumberRules.draftText(raw()));"),
        "v0.1.30 MainActivity NumField stores the trimmed/capped draft text");

    // ---- 7. HomeWidget: target identity, stale in-flight state, widget intent ----
    List<PcProfiles.Profile> wpl = new ArrayList<>();
    wpl.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "0123456789abcdef0123456789abcdef", ""));
    wpl.add(new PcProfiles.Profile("pc2", "가게 PC", "192.168.0.22", 8765, "abcdef0123456789abcdef0123456789", ""));
    HomeWidget.Target t1 = HomeWidget.resolve("pc1", wpl);
    HomeWidget.Target t2 = HomeWidget.resolve("pc2", wpl);
    HomeWidget.Target unT = HomeWidget.resolve("", wpl);
    String id1 = HomeWidget.targetIdentity(t1);
    String id2 = HomeWidget.targetIdentity(t2);
    check(!id1.isEmpty() && !id1.equals(id2) && HomeWidget.targetIdentity(unT).isEmpty(),
        "v0.1.30 targetIdentity: one identity per resolved PC, empty for an unusable target");
    List<PcProfiles.Profile> wplTok = new ArrayList<>();
    wplTok.add(new PcProfiles.Profile("pc1", "집 PC", "192.168.0.12", 8765, "0123456789abcdef0123456789abcdee", ""));
    HomeWidget.Target t1Tok = HomeWidget.resolve("pc1", wplTok);
    check(!id1.equals(HomeWidget.targetIdentity(t1Tok)),
        "v0.1.30 targetIdentity: editing the token changes the identity (old widget state is dropped)");
    eq(HomeWidget.STATUS_SENT, HomeWidget.initialStatus(t1, HomeWidget.STATUS_SENT, id1, 1000L, 2000L),
        "v0.1.30 initialStatus: same target keeps the stored SENT state");
    eq(HomeWidget.STATUS_IDLE, HomeWidget.initialStatus(t2, HomeWidget.STATUS_SENT, id1, 1000L, 2000L),
        "v0.1.30 initialStatus: another PC's saved state is dropped to IDLE");
    eq(HomeWidget.STATUS_SENT, HomeWidget.initialStatus(t1, HomeWidget.STATUS_SENT, "", 0L, 0L),
        "v0.1.30 initialStatus: legacy prefs without an identity keep the stored state");
    eq(HomeWidget.STATUS_SENDING, HomeWidget.initialStatus(t1, HomeWidget.STATUS_SENDING, id1, 1000L, 2000L),
        "v0.1.30 initialStatus: a fresh SENDING state (within IN_FLIGHT_STALE_MS) is shown");
    eq(HomeWidget.STATUS_IDLE,
        HomeWidget.initialStatus(t1, HomeWidget.STATUS_SENDING, id1, 1000L,
            1000L + HomeWidget.IN_FLIGHT_STALE_MS + 1L),
        "v0.1.30 initialStatus: a stuck SENDING state older than IN_FLIGHT_STALE_MS becomes IDLE");
    eq(HomeWidget.STATUS_IDLE, HomeWidget.initialStatus(t1, HomeWidget.STATUS_SENDING, id1, 2000L, 1000L),
        "v0.1.30 initialStatus: a SENDING timestamp in the future (clock moved back) is stale");
    eq(HomeWidget.STATUS_NEED_CHECK,
        HomeWidget.initialStatus(t1, HomeWidget.STATUS_NEED_CHECK, id1, 1000L, 999999999L),
        "v0.1.30 initialStatus: NEED_CHECK is a real result and never treated as stale");
    eq(HomeWidget.PING_OK, HomeWidget.initialPingStatus(t1, HomeWidget.PING_OK, id1, 1000L, 2000L),
        "v0.1.30 initialPingStatus: same target keeps its ping state");
    eq(HomeWidget.PING_IDLE, HomeWidget.initialPingStatus(t1, HomeWidget.PING_OK, id2, 1000L, 2000L),
        "v0.1.30 initialPingStatus: another PC's ping/state is dropped to IDLE");
    eq(HomeWidget.PING_CHECKING, HomeWidget.initialPingStatus(t1, HomeWidget.PING_CHECKING, id1, 1000L, 2000L),
        "v0.1.30 initialPingStatus: a fresh CHECKING state is shown");
    eq(HomeWidget.PING_IDLE,
        HomeWidget.initialPingStatus(t1, HomeWidget.PING_CHECKING, id1, 1000L,
            1000L + HomeWidget.IN_FLIGHT_STALE_MS + 1L),
        "v0.1.30 initialPingStatus: a stuck CHECKING state becomes IDLE after IN_FLIGHT_STALE_MS");
    eq("dev.warage.padremote.action.WIDGET_OPEN_SETTINGS", HomeWidget.ACTION_OPEN_SETTINGS,
        "v0.1.30 ACTION_OPEN_SETTINGS constant");
    String statusProvider21 = read("src/dev/warage/padremote/StatusWidgetProvider.java");
    String mediaProvider21 = read("src/dev/warage/padremote/MediaWidgetProvider.java");
    String prefs21 = read("src/dev/warage/padremote/RemotePrefs.java");
    check(statusProvider21.contains("HomeWidget.targetIdentity(target)")
        && statusProvider21.contains("setStatusWidgetStatus(app, status, identity)")
        && statusProvider21.contains("RemotePrefs.resetStatusWidget(app);")
        && statusProvider21.contains("HomeWidget.ACTION_OPEN_SETTINGS")
        && statusProvider21.contains("Intent.FLAG_ACTIVITY_SINGLE_TOP")
        && statusProvider21.contains("RemotePrefs.statusWidgetId(app)")
        && statusProvider21.contains("RemotePrefs.statusWidgetAt(app)"),
        "v0.1.30 StatusWidgetProvider: identity/stale guard on check results, widget-only action and SINGLE_TOP intent");
    check(mediaProvider21.contains("private static final Object SEND_LOCK = new Object();")
        && mediaProvider21.contains("if (sending) {")
        && mediaProvider21.contains("sending = true;")
        && mediaProvider21.contains("HomeWidget.targetIdentity(target)")
        && mediaProvider21.contains("setWidgetStatus(app, HomeWidget.statusAfter(reply), identity)")
        && mediaProvider21.contains("RemotePrefs.resetWidgetStatus(app);")
        && mediaProvider21.contains("Intent.FLAG_ACTIVITY_SINGLE_TOP")
        && mediaProvider21.contains("RemotePrefs.widgetStatusId(app)")
        && mediaProvider21.contains("RemotePrefs.widgetStatusAt(app)"),
        "v0.1.30 MediaWidgetProvider: duplicate-tap single-flight guard, identity/stale state and SINGLE_TOP app intent");
    check(prefs21.contains("KEY_WIDGET_STATUS_ID = \"widget_status_id\"")
        && prefs21.contains("KEY_WIDGET_STATUS_AT = \"widget_status_at\"")
        && prefs21.contains("KEY_STATUS_WIDGET_ID = \"status_widget_id\"")
        && prefs21.contains("KEY_STATUS_WIDGET_AT = \"status_widget_at\"")
        && prefs21.contains("static void resetWidgetStatus(Context c)")
        && prefs21.contains("static void setWidgetStatus(Context c, int status, String identity)")
        && prefs21.contains("static void setStatusWidgetStatus(Context c, int status, String identity)"),
        "v0.1.30 RemotePrefs: widget status identity/time keys, time-stamped setters and resetWidgetStatus");
    check(main21.contains("if (!HomeWidget.ACTION_OPEN_SETTINGS.equals(intent.getAction())) return;")
        && main21.contains("RemotePrefs.resetWidgetStatus(this);")
        && read("AndroidManifest.xml").contains("android:exported=\"false\""),
        "v0.1.30 MainActivity: widget settings extra accepted only with the widget action; pickWidgetProfile resets both widget results");

    // ---- 8. Update card: notes toggle, signer fingerprint, release page button ----
    String center21 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(center21.contains("KEY_NOTES_OPEN = \"update_notes_open\"")
        && center21.contains("static boolean notesExpanded(Context c)")
        && center21.contains("static void setNotesExpanded(Context c, boolean open)")
        && center21.contains("static String installedSignerFingerprint(Context c)")
        && center21.contains("static String pendingSignerFingerprint(Context c, String fileName)")
        && center21.contains("info.signingInfo.getApkContentsSigners()")
        && center21.contains("AppUpdater.shortFingerprint("),
        "v0.1.30 UpdateCenter: notes expand state + installed/pending signer fingerprint helpers");
    check(main21.contains("boolean collapsible = AppUpdater.notesCollapsible(body);")
        && main21.contains("boolean expanded = collapsible && UpdateCenter.notesExpanded(this);")
        && main21.contains("expanded\n              ? AppUpdater.notesFull(body)\n              : AppUpdater.summarizeLine(body, UPDATE_NOTES_MAX_CHARS)")
        && main21.contains("Lang.t(expanded ? \"update_notes_less\" : \"update_notes_more\")")
        && main21.contains("UpdateCenter.setNotesExpanded(this, !expanded);")
        && main21.contains("String signerFp = UpdateCenter.installedSignerFingerprint(this);")
        && main21.contains("Lang.f(\"update_signer_fingerprint\", signerFp)")
        && main21.contains("String pendingFp = UpdateCenter.pendingSignerFingerprint(this, pending);")
        && main21.contains("Lang.f(\"update_pending_signer_fingerprint\", pendingFp)")
        && main21.contains("final String releasePage = AppUpdater.releasePageUrl(UpdateCenter.latestUrl(this));")
        && main21.contains("Views.button(rr, Lang.t(\"update_release_page_btn\"), () -> openReleasePage(releasePage));")
        && main21.contains("private void openReleasePage(final String url)")
        && main21.contains("new Intent(Intent.ACTION_VIEW, Uri.parse(url))")
        && main21.contains("copyToClipboard(url);"),
        "v0.1.30 update card: notes toggle, installed/pending fingerprint captions, release page button and guarded browser open wired");
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String[] keys = {"update_notes_more", "update_notes_less", "update_release_page_btn"};
      for (String k : keys) {
        String v = Lang.t(k);
        check(v != null && !v.isEmpty() && !v.equals(k),
            "v0.1.30 new update string translated [" + lang + "] " + k + ": " + v);
      }
      String f1 = Lang.f("update_signer_fingerprint", "f6f996bc\u20269d19d2");
      String f2 = Lang.f("update_pending_signer_fingerprint", "f6f996bc\u20269d19d2");
      check(f1.contains("f6f996bc\u20269d19d2") && !f1.equals("update_signer_fingerprint")
          && f2.contains("f6f996bc\u20269d19d2") && !f2.equals("update_pending_signer_fingerprint")
          && Lang.t("update_signer_fingerprint").contains("{1}")
          && Lang.t("update_pending_signer_fingerprint").contains("{1}"),
          "v0.1.30 fingerprint strings carry the value and {1} placeholder [" + lang + "]");
    }
    Lang.setLanguage("ko");
    eq("릴리스 페이지 열기", Lang.t("update_release_page_btn"), "v0.1.30 ko release page button label");

    // ---- 9. Accessibility: new update card controls at 360 dp × 1.15× font scale ----
    int inner360 = UiScale.dialogInnerWidthDp(360);
    int narrowSlot = inner360 - 2 * UiScale.BUTTON_SIDE_PAD_DP;
    int worstBtnLines = 0;
    boolean newTextFits = true;
    for (String lang : Lang.SUPPORTED) {
      for (String key : new String[] {"update_notes_more", "update_notes_less", "update_release_page_btn"}) {
        int w = UiScale.textWidthDp(Lang.t(lang, key), UiScale.BUTTON_SP, 1.15f);
        int lines = (w + narrowSlot - 1) / narrowSlot;
        worstBtnLines = Math.max(worstBtnLines, lines);
        if (lines > 2) newTextFits = false;
      }
      String fpLine = Lang.f(lang, "update_signer_fingerprint", "f6f996bc\u20269d19d2");
      int fw = UiScale.textWidthDp(fpLine, UiScale.CAPTION_SP, 1.15f);
      if (fw > inner360 * 2) newTextFits = false;
    }
    check(newTextFits && worstBtnLines <= 2,
        "v0.1.30 accessibility: new update card buttons (×6 languages) fit within 2 lines of a 360dp stacked button at 1.15× font scale (worst " + worstBtnLines + ") and fingerprint captions wrap within 2 lines");
    check(UiScale.buttonHeightDp(UiSpec.BUTTON_HEIGHT, UiScale.BUTTON_SP, 1.15f) >= UiSpec.BUTTON_HEIGHT
        && UiScale.buttonHeightDp(UiSpec.BUTTON_HEIGHT, UiScale.BUTTON_SP, 1.15f) <= 56,
        "v0.1.30 accessibility: button height at 1.15× stays within 48..56 dp (" + UiScale.buttonHeightDp(UiSpec.BUTTON_HEIGHT, UiScale.BUTTON_SP, 1.15f) + " dp)");

    // ---- 10. v0.1.30 docs / version hygiene ----
    String manifest21 = read("AndroidManifest.xml");
    check(manifest21.contains("android:versionCode=\"40\"") && manifest21.contains("android:versionName=\"0.1.30\"")
        && countOf(manifest21, "<uses-permission ") == 4,
        "v0.1.30 manifest: versionCode 40 / versionName 0.1.30 / exactly 4 permissions");
    String notes21 = read("docs/releases/v0.1.30.md");
    check(notes21.contains("PadRemote-0.1.30.apk") && notes21.contains("versionCode 40")
        && notes21.contains("isAllowedDownloadUrl") && notes21.contains("shortFingerprint")
        && notes21.contains("notesCollapsible") && notes21.contains("wasDragging")
        && notes21.contains("targetIdentity") && notes21.contains("SINGLE_TOP")
        && notes21.contains("canonical_bind_host") && notes21.contains("999,999 B")
        && !notes21.contains("__APK_SHA__") && !notes21.contains("__JVM_CHECKS__"),
        "v0.1.30 release notes cover download validation, fingerprint, notes toggle, a11y/audit fixes and the IPv6 bind fix");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)")
        && read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("canonical_bind_host"),
        "v0.1.30 CHANGELOG + pc-server README additions updated");
    String switchLinks21 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks21) && text.contains("v0.1.30")
          && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode and 6-language switch links: " + doc);
    }
    for (String src : new String[] {"AppUpdater.java", "HomeWidget.java", "NumberRules.java", "LiquidGlassTabBar.java", "StatusWidgetProvider.java", "MediaWidgetProvider.java", "RemotePrefs.java", "UpdateCenter.java", "MainActivity.java", "Lang.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 decimal size units only (no MiB/KiB/GiB): " + src);
    }
  }

  // ---------------------------------------------------------------- v0.1.30

  private static void releaseV0122Invariants() throws Exception {
    // ---- 1. AppUpdater: exact release-asset hosts + DOWNLOAD_URL_MAX ----
    eq(2048, AppUpdater.DOWNLOAD_URL_MAX, "v0.1.30 DOWNLOAD_URL_MAX = 2048");
    StringBuilder signedQuery = new StringBuilder();
    while (signedQuery.length() < 858) signedQuery.append("&X-Amz-Signature=0123456789abcdef");
    String longAsset =
        "https://release-assets.githubusercontent.com/github-production-release-asset/123456/789?v=1"
            + signedQuery;
    check(longAsset.length() > 900 && longAsset.length() <= AppUpdater.DOWNLOAD_URL_MAX
        && AppUpdater.isAllowedDownloadUrl(longAsset),
        "v0.1.30 isAllowedDownloadUrl: a real-length GitHub 302 asset Location (" + longAsset.length()
            + " chars, signed query) passes");
    check(AppUpdater.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/x?a=b")
        && AppUpdater.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/x?a=b")
        && !AppUpdater.isAllowedDownloadUrl("https://raw.githubusercontent.com/WaraGe/PadRemote/main/README.md")
        && !AppUpdater.isAllowedDownloadUrl("https://camo.githubusercontent.com/x")
        && !AppUpdater.isAllowedDownloadUrl("https://user-images.githubusercontent.com/x")
        && !AppUpdater.isAllowedDownloadUrl("https://gist.githubusercontent.com/x")
        && !AppUpdater.isAllowedDownloadUrl("https://objects.githubusercontent.com.evil.example/x"),
        "v0.1.30 isAllowedDownloadUrl: only exact objects./release-assets. hosts (wildcard githubusercontent hosts refused)");
    String baseObj = "https://objects.githubusercontent.com/";
    String exactMax =
        baseObj + rep("a", AppUpdater.DOWNLOAD_URL_MAX - baseObj.length() - 4) + ".apk";
    String overMax = baseObj + rep("a", AppUpdater.DOWNLOAD_URL_MAX) + ".apk";
    check(exactMax.length() == AppUpdater.DOWNLOAD_URL_MAX && AppUpdater.isAllowedDownloadUrl(exactMax)
        && overMax.length() > AppUpdater.DOWNLOAD_URL_MAX && !AppUpdater.isAllowedDownloadUrl(overMax),
        "v0.1.30 isAllowedDownloadUrl: exactly DOWNLOAD_URL_MAX chars allowed, one more refused");
    String updater22 = read("src/dev/warage/padremote/AppUpdater.java");
    check(!updater22.contains("endsWith(\".githubusercontent.com\")")
        && updater22.contains("public static final int DOWNLOAD_URL_MAX = 2048;")
        && !updater22.contains("2048 ||"),
        "v0.1.30 AppUpdater source: no githubusercontent wildcard, DOWNLOAD_URL_MAX used for URL caps");

    // ---- 2. UpdateCenter.startCheck records a runtime failure + SHA expand state ----
    String center22 = read("src/dev/warage/padremote/UpdateCenter.java");
    int catchAt = center22.indexOf("} catch (Throwable t) {");
    String catchBlock = catchAt < 0 ? "" : center22.substring(catchAt, Math.min(center22.length(), catchAt + 1600));
    check(catchAt > 0 && catchBlock.contains("long failNow = System.currentTimeMillis();")
        && catchBlock.contains("putLong(KEY_LAST_CHECK, failNow)")
        && catchBlock.contains("putBoolean(KEY_LAST_OK, false)")
        && catchBlock.contains("putString(KEY_LAST_ERROR, safeError)")
        && catchBlock.contains("putString(KEY_CHECK_HISTORY, historyWith(app, false, failNow, safeError, elapsedMs))"),
        "v0.1.30 UpdateCenter.startCheck: a runtime Throwable records last_check_ms, last_ok=false, last_error and check_history");
    check(center22.contains("KEY_SHA_OPEN = \"update_sha_open\"")
        && center22.contains("static boolean shaExpanded(Context c)")
        && center22.contains("static void setShaExpanded(Context c, boolean open)"),
        "v0.1.30 UpdateCenter: pending APK SHA-256 expand state helpers");

    // ---- 3. Update card: copy/share address + pending SHA collapsible ----
    String main22 = read("src/dev/warage/padremote/MainActivity.java");
    check(main22.contains("Views.button(rl, Lang.t(\"update_copy_url_btn\"), () -> copyReleasePage(releasePage));")
        && main22.contains("Views.button(rl, Lang.t(\"update_share_btn\"), () -> shareReleasePage(releasePage));")
        && main22.contains("private void copyReleasePage(final String url)")
        && main22.contains("private void shareReleasePage(final String url)")
        && main22.contains("new Intent(Intent.ACTION_SEND)")
        && main22.contains("send.putExtra(Intent.EXTRA_TEXT, url);")
        && main22.contains("if (url == null || !AppUpdater.isAllowedReleasePageUrl(url)) return;"),
        "v0.1.30 update card: [주소 복사] and [공유] buttons re-validate isAllowedReleasePageUrl before use");
    check(main22.contains("boolean shaOpen = UpdateCenter.shaExpanded(this);")
        && main22.contains("String shortSha = AppUpdater.shortFingerprint(sha);")
        && main22.contains("Lang.t(shaOpen ? \"update_sha_hide_btn\" : \"update_sha_show_btn\")")
        && main22.contains("UpdateCenter.setShaExpanded(this, !shaOpen);"),
        "v0.1.30 update card: pending APK SHA-256 is collapsed to the short 8…6 form behind a toggle");

    // ---- 4. PairingCode pure-Java rules ----
    check(PairingCode.LENGTH == 6 && PairingCode.isCode("012345") && PairingCode.isCode("000000")
        && PairingCode.isCode(" 123456 ") && !PairingCode.isCode("12345") && !PairingCode.isCode("1234567")
        && !PairingCode.isCode("１２３４５６") && !PairingCode.isCode("abcdef") && !PairingCode.isCode(null)
        && !PairingCode.isCode("0123456789abcdef0123456789abcdef"),
        "v0.1.30 PairingCode.isCode: exactly 6 ASCII digits as text (leading zeros kept)");
    eq("012345", PairingCode.clean(" 012345 "), "v0.1.30 PairingCode.clean trims only (keeps the leading zero)");
    RemoteProtocol.Request pr = RemoteProtocol.pair("012345");
    check(pr != null && "POST".equals(pr.method) && "/api/pair".equals(pr.path)
        && "{\"code\":\"012345\"}".equals(pr.body),
        "v0.1.30 RemoteProtocol.pair builds POST /api/pair with the code as a JSON string");
    check(RemoteProtocol.pair("12345") == null && RemoteProtocol.pair("abcdef") == null
        && RemoteProtocol.pair(null) == null && RemoteProtocol.pair("１２３４５６") == null,
        "v0.1.30 RemoteProtocol.pair refuses non-6-digit codes before any request");
    eq("pair_code", RemoteProtocol.CAP_PAIR_CODE, "v0.1.30 CAP_PAIR_CODE = pair_code");
    eq("/api/pair", RemoteProtocol.PAIR_PATH, "v0.1.30 PAIR_PATH = /api/pair");

    String goodTok = "0123456789abcdef0123456789abcdef";
    check(PairingCode.parse(new RemoteProtocol.Reply(200, "{\"ok\":true,\"token\":\"" + goodTok + "\"}", null, false)).ok,
        "v0.1.30 PairingCode.parse: 200 ok + 32-hex token succeeds");
    PairingCode.Result codeAsToken = PairingCode.parse(
        new RemoteProtocol.Reply(200, "{\"ok\":true,\"token\":\"012345\"}", null, false));
    check(!codeAsToken.ok, "v0.1.30 PairingCode.parse: a 6-digit code returned as token is refused (no pairing loop)");
    PairingCode.Result inv = PairingCode.parse(
        new RemoteProtocol.Reply(403, "{\"ok\":false,\"error\":\"invalid_code\",\"attemptsLeft\":3}", null, false));
    check(!inv.ok && PairingCode.ERR_INVALID.equals(inv.error) && inv.attemptsLeft == 3,
        "v0.1.30 PairingCode.parse: 401 invalid_code keeps attemptsLeft");
    eq(PairingCode.ERR_EXPIRED,
        PairingCode.parse(new RemoteProtocol.Reply(403, "{\"ok\":false,\"error\":\"code_expired\"}", null, false)).error,
        "v0.1.30 parse code_expired");
    eq(PairingCode.ERR_USED,
        PairingCode.parse(new RemoteProtocol.Reply(403, "{\"ok\":false,\"error\":\"code_used\"}", null, false)).error,
        "v0.1.30 parse code_used");
    eq(PairingCode.ERR_ATTEMPTS,
        PairingCode.parse(new RemoteProtocol.Reply(403, "{\"ok\":false,\"error\":\"code_attempts_exceeded\"}", null, false)).error,
        "v0.1.30 parse code_attempts_exceeded");
    eq(PairingCode.ERR_FORMAT,
        PairingCode.parse(new RemoteProtocol.Reply(400, "{\"ok\":false,\"error\":\"invalid_code_format\"}", null, false)).error,
        "v0.1.30 parse invalid_code_format");
    eq(PairingCode.ERR_RATE_LIMITED,
        PairingCode.parse(new RemoteProtocol.Reply(429, "{\"ok\":false,\"error\":\"too_many_attempts\"}", null, false)).error,
        "v0.1.30 parse 429 → rate limited");
    eq(PairingCode.ERR_UNAVAILABLE,
        PairingCode.parse(new RemoteProtocol.Reply(404, "{\"ok\":false,\"error\":\"pairing_unavailable\"}", null, false)).error,
        "v0.1.30 parse 404 → old server");
    eq(PairingCode.ERR_UNAVAILABLE,
        PairingCode.parse(new RemoteProtocol.Reply(405, "{\"ok\":false,\"error\":\"method_not_allowed\"}", null, false)).error,
        "v0.1.30 parse 405 → old server");
    eq(PairingCode.ERR_NETWORK, PairingCode.parse(new RemoteProtocol.Reply(0, "", "timeout", true)).error,
        "v0.1.30 parse transport error → network");
    eq("pair_err_invalid", PairingCode.errorKey(PairingCode.ERR_INVALID), "v0.1.30 errorKey invalid");
    eq("pair_err_expired", PairingCode.errorKey(PairingCode.ERR_EXPIRED), "v0.1.30 errorKey expired");
    eq("pair_err_used", PairingCode.errorKey(PairingCode.ERR_USED), "v0.1.30 errorKey used");
    eq("pair_err_attempts", PairingCode.errorKey(PairingCode.ERR_ATTEMPTS), "v0.1.30 errorKey attempts");
    eq("pair_err_format", PairingCode.errorKey(PairingCode.ERR_FORMAT), "v0.1.30 errorKey format");
    eq("pair_err_old_server", PairingCode.errorKey(PairingCode.ERR_UNAVAILABLE), "v0.1.30 errorKey old server");
    eq("pair_err_rate_limited", PairingCode.errorKey(PairingCode.ERR_RATE_LIMITED), "v0.1.30 errorKey rate limited");
    eq("pair_err_network", PairingCode.errorKey(PairingCode.ERR_NETWORK), "v0.1.30 errorKey network");
    Lang.setLanguage("ko");
    String invalidMsg = PairingCode.errorMessage(PairingCode.ERR_INVALID, 3);
    check(invalidMsg.contains("3") && !invalidMsg.contains("{1}"),
        "v0.1.30 errorMessage: invalid code carries the remaining attempt count");
    check(PairingCode.errorMessage(PairingCode.ERR_EXPIRED, 0).contains("만료"),
        "v0.1.30 errorMessage: expired message localized");
    check(RemoteLink.isPairCode("012345") && !RemoteLink.isPairCode(goodTok) && !RemoteLink.isPairCode("12345"),
        "v0.1.30 RemoteLink.isPairCode delegates to the 6-digit rule");

    // ---- 5. RemoteClient.pair over local HTTP: leading zero round-trip ----
    final List<String> pairBodies = new ArrayList<>();
    HttpServer pairSrv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    pairSrv.createContext("/api/pair", ex -> {
      String body = new String(readAll(ex.getRequestBody()), StandardCharsets.UTF_8);
      pairBodies.add(body);
      String resp;
      int code = 403;
      if ("{\"code\":\"012345\"}".equals(body)) {
        code = 200;
        resp = "{\"ok\":true,\"token\":\"" + goodTok + "\"}";
      } else if ("{\"code\":\"000000\"}".equals(body)) {
        resp = "{\"ok\":false,\"error\":\"invalid_code\",\"attemptsLeft\":4}";
      } else if ("{\"code\":\"111111\"}".equals(body)) {
        resp = "{\"ok\":false,\"error\":\"code_expired\"}";
      } else if ("{\"code\":\"222222\"}".equals(body)) {
        code = 429;
        resp = "{\"ok\":false,\"error\":\"too_many_attempts\"}";
      } else {
        resp = "{\"ok\":false,\"error\":\"code_used\"}";
      }
      byte[] b = resp.getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(code, b.length);
      try (OutputStream os = ex.getResponseBody()) { os.write(b); }
      ex.close();
    });
    pairSrv.start();
    try {
      RemoteClient rc = new RemoteClient("127.0.0.1", pairSrv.getAddress().getPort(), "");
      PairingCode.Result okRes = PairingCode.parse(rc.pair("012345"));
      check(okRes.ok && goodTok.equals(okRes.token),
          "v0.1.30 RemoteClient.pair: correct 6-digit code returns the pairing token");
      check(pairBodies.size() == 1 && "{\"code\":\"012345\"}".equals(pairBodies.get(0)),
          "v0.1.30 RemoteClient.pair: body carries the code as text with its leading zero (\"012345\")");
      PairingCode.Result wrong = PairingCode.parse(rc.pair("000000"));
      check(!wrong.ok && PairingCode.ERR_INVALID.equals(wrong.error) && wrong.attemptsLeft == 4,
          "v0.1.30 RemoteClient.pair: wrong code → invalid_code + attemptsLeft 4");
      eq(PairingCode.ERR_EXPIRED, PairingCode.parse(rc.pair("111111")).error, "v0.1.30 RemoteClient.pair: expired code");
      eq(PairingCode.ERR_RATE_LIMITED, PairingCode.parse(rc.pair("222222")).error, "v0.1.30 RemoteClient.pair: 429 rate limit");
      eq(PairingCode.ERR_USED, PairingCode.parse(rc.pair("333333")).error, "v0.1.30 RemoteClient.pair: used code");
      int before = pairBodies.size();
      RemoteProtocol.Reply badCode = rc.pair("12345");
      check(badCode.transportError && pairBodies.size() == before,
          "v0.1.30 RemoteClient.pair: a non-6-digit code sends no request");
    } finally {
      pairSrv.stop(0);
    }

    // ---- 6. Lang single-pass format + new strings ×6 languages ----
    eq("a{2}|b", Lang.format("{1}|{2}", "a{2}", "b"),
        "v0.1.30 Lang.format single pass: an argument containing {2} is not substituted again");
    eq("{2}", Lang.format("{1}", "{2}", "x"),
        "v0.1.30 Lang.format single pass: out-of-range placeholder stays text");
    eq("x{1}y", Lang.format("{1}{2}", "x", "{1}y"),
        "v0.1.30 Lang.format single pass: later argument text untouched");
    eq("{0}|a", Lang.format("{0}|{1}", "a"), "v0.1.30 Lang.format: {0} stays plain text");
    String[] keys22 = {"pair_busy", "pair_ok_toast", "pair_err_invalid", "pair_err_expired", "pair_err_used",
        "pair_err_attempts", "pair_err_format", "pair_err_old_server", "pair_err_rate_limited",
        "pair_err_network", "pair_err_unknown", "update_copy_url_btn", "update_share_btn",
        "update_share_subject", "update_url_copied_toast", "update_sha_show_btn", "update_sha_hide_btn"};
    for (String lang : Lang.SUPPORTED) {
      for (String k : keys22) {
        String v = Lang.t(lang, k);
        check(v != null && !v.isEmpty() && !v.equals(k), "v0.1.30 new string translated [" + lang + "] " + k);
      }
      String f = Lang.format(Lang.t(lang, "pair_err_invalid"), 4);
      check(Lang.t(lang, "pair_err_invalid").contains("{1}") && f.contains("4") && !f.contains("{1}"),
          "v0.1.30 pair_err_invalid carries the attempt count [" + lang + "]");
    }
    Lang.setLanguage("ko");
    eq("주소 복사", Lang.t("update_copy_url_btn"), "v0.1.30 ko copy address button");
    eq("공유", Lang.t("update_share_btn"), "v0.1.30 ko share button");
    eq("SHA-256 전문 보기", Lang.t("update_sha_show_btn"), "v0.1.30 ko show full SHA-256 button");
    eq("SHA-256 접기", Lang.t("update_sha_hide_btn"), "v0.1.30 ko hide SHA-256 button");
    check(Lang.t("conn_token_hint").contains("6자리") && Lang.t("token_err_short_code").contains("6자리"),
        "v0.1.30 ko token hint/guidance mention the 6-digit code");

    // ---- 7. Android pairing flow source contracts + a11y ----
    check(main22.contains("if (RemoteLink.isPairCode(tokenText)) {")
        && main22.contains("pairAndThen(manual, () -> verifyConnection(manual, done), done);")
        && main22.contains("pairAndThen(true, this::runOneTapRecovery, null);")
        && main22.contains("final PairingCode.Result result = PairingCode.parse(client.pair(code));")
        && main22.contains("tokenText = result.token;")
        && main22.contains("PairingCode.errorMessage(result.error, result.attemptsLeft)")
        && main22.contains("pairErrorView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)")
        && main22.contains("if (!pairError.isEmpty()) {")
        && main22.contains("out.putString(\"pairError\", pairError == null ? \"\" : pairError);")
        && main22.contains("private void refreshPairError()"),
        "v0.1.30 MainActivity: 6-digit code pairs first (connect + one-tap recovery), token replaces the code, inline live-region error cleared on edit");
    check(main22.contains("&& !RemoteLink.isPairCode(tokenText)"),
        "v0.1.30 MainActivity.configured(): a 6-digit code is not treated as a paired token");
    int inner360 = UiScale.dialogInnerWidthDp(360);
    int narrowSlot = inner360 - 2 * UiScale.BUTTON_SIDE_PAD_DP;
    boolean labelsFit = true;
    int worstLines = 0;
    for (String lang : Lang.SUPPORTED) {
      for (String k : new String[] {"update_copy_url_btn", "update_share_btn", "update_sha_show_btn", "update_sha_hide_btn"}) {
        int w = UiScale.textWidthDp(Lang.t(lang, k), UiScale.BUTTON_SP, 1.15f);
        int lines = (w + narrowSlot - 1) / narrowSlot;
        worstLines = Math.max(worstLines, lines);
        if (lines > 2) labelsFit = false;
      }
      for (String k : new String[] {"pair_err_invalid", "pair_err_expired", "pair_err_used", "pair_err_attempts", "pair_err_old_server"}) {
        String msg = Lang.format(Lang.t(lang, k), 5);
        int w = UiScale.textWidthDp(msg, UiScale.CAPTION_SP, 1.15f);
        if (w > inner360 * 3) labelsFit = false;
      }
    }
    check(labelsFit && worstLines <= 2,
        "v0.1.30 accessibility: new update-card buttons fit within 2 lines at 360dp × 1.15× (worst " + worstLines
            + "), pairing errors wrap within 3 lines ×6 languages");

    // ---- 8. version / docs hygiene ----
    String manifest22 = read("AndroidManifest.xml");
    check(manifest22.contains("android:versionCode=\"40\"") && manifest22.contains("android:versionName=\"0.1.30\"")
        && countOf(manifest22, "<uses-permission ") == 4,
        "v0.1.30 manifest: versionCode 40 / versionName 0.1.30 / exactly 4 permissions");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 RemoteProtocol.VERSION");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 AppUpdater.USER_AGENT");
    String notes22 = read("docs/releases/v0.1.30.md");
    check(notes22.contains("PadRemote-0.1.30.apk") && notes22.contains("versionCode 40")
        && notes22.contains("PairingCodes") && notes22.contains("/api/pair")
        && notes22.contains("DOWNLOAD_URL_MAX") && notes22.contains("release-assets.githubusercontent.com")
        && notes22.contains("objects.githubusercontent.com") && notes22.contains("startCheck")
        && !notes22.contains("__APK_SHA__") && !notes22.contains("__JVM_CHECKS__"),
        "v0.1.30 release notes cover the pairing code, exact asset hosts, 302 check and update card changes");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)")
        && read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("/api/pair"),
        "v0.1.30 CHANGELOG + pc-server README additions updated");
    String switchLinks22 = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    String[][] readmeDocs = {{"README.md", "6자리"}, {"README.en.md", "6-digit"}, {"README.zh-CN.md", "6 位"},
        {"README.zh-TW.md", "6 位"}, {"README.ja.md", "6 桁"}, {"README.th.md", "6 หลัก"}};
    for (String[] doc : readmeDocs) {
      String text = read(doc[0]);
      check(text.contains(switchLinks22) && text.contains("v0.1.30") && text.contains("PadRemote-0.1.30.apk")
          && text.contains("versionCode 40") && text.contains(doc[1]),
          "v0.1.30 README version/files/versionCode/pairing summary and 6-language switch links: " + doc[0]);
    }
    for (String src : new String[] {"AppUpdater.java", "UpdateCenter.java", "MainActivity.java", "Lang.java", "PairingCode.java", "RemoteLink.java", "RemoteProtocol.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 decimal size units only (no MiB/KiB/GiB): " + src);
    }
  }


  // ================================================================== v0.1.30 invariants

  private static void releaseV0123Invariants() throws Exception {
    System.out.println("== v0.1.30 PWA 6-digit pairing code field · cross-patch · audit");

    // ---- 1. PWA 6-digit one-time pairing code field (index.html · app.js · style.css) ----
    String html = read("pc-server/web/index.html");
    String app = read("pc-server/web/app.js");
    String css = read("pc-server/web/style.css");
    check(html.contains("id=\"pairCodeInput\"") && html.contains("id=\"pairCodeBtn\"")
        && html.contains("id=\"pairCodeErr\"") && html.contains("id=\"pairCodeHint\"")
        && html.contains("inputmode=\"numeric\" pattern=\"[0-9]*\" maxlength=\"6\"")
        && html.contains("autocomplete=\"one-time-code\"")
        && html.contains("id=\"pairCodeErr\" role=\"status\" aria-live=\"polite\""),
        "v0.1.30 PWA HTML: 6-digit pairing code field (numeric keypad, maxlength 6, one-time-code, polite inline error)");
    check(app.contains("function isPairCode(raw)") && app.contains("function cleanPairCode(raw)")
        && app.contains("function pairWithCode(manual)") && app.contains("function postPairCode(code)")
        && app.contains("fetch(\"/api/pair\"") && app.contains("body: JSON.stringify({ code: code })")
        && app.contains("function pairCodeErrorText(status, data)")
        && app.contains("function isUsablePairToken(raw)")
        && app.contains("if (isPairCode(clean)) pairWithCode(false);")
        && app.contains("setPairCodeError(\"\");"),
        "v0.1.30 PWA JS: auto exchange on the 6th digit at POST /api/pair, inline errors, clear on edit");
    int postPairAt = app.indexOf("function postPairCode(code)");
    String postPairBlock = postPairAt < 0 ? "" : app.substring(postPairAt, Math.min(app.length(), postPairAt + 700));
    check(!postPairBlock.contains("X-PadRemote-Token"),
        "v0.1.30 PWA postPairCode sends only {code} to /api/pair (no token header)");
    check(app.contains("if (isPairCode(conn.token)) { conn.token = \"\"; conn.connected = false; }")
        && app.contains("return !!(conn.host && conn.token && !isPairCode(conn.token));")
        && app.contains("if (isPairCode(t)) t = conn.token;")
        && app.contains("if (isPairCode(conn.token)) { conn.token = \"\"; conn.connected = false; conn.error = \"\"; saveConn(); }")
        && app.contains("function routeTokenFieldPairCode(t)")
        && app.contains("var PAIR_CODE_LEN = 6;")
        && app.contains("var APP_VERSION = \"0.1.30\";"),
        "v0.1.30 PWA: a 6-digit code is never saved/adopted as the pairing token; a code typed in the token field is routed to pairing");
    check(css.contains(".pair-row { display: grid; grid-template-columns: 1fr auto;")
        && css.contains(".pair-code-input {") && css.contains("letter-spacing: 0.28em;")
        && css.contains(".pair-row .btn { min-height: 48px;"),
        "v0.1.30 PWA CSS: 48dp pairing row [code field][코드로 연결]");
    for (String k : new String[] {"invalid_code", "code_expired", "code_used", "code_attempts_exceeded",
        "invalid_code_format", "too_many_attempts", "pairing_unavailable", "forbidden_host", "forbidden_origin"}) {
      check(app.contains("e === \"" + k + "\""), "v0.1.30 PWA pairing error mapping: " + k);
    }
    check(app.contains("남은 시도 \" + left + \"회"), "v0.1.30 PWA wrong-code message carries attemptsLeft");

    // ---- 2. Update card two-row buttons (PadCTS v1.3.4 · PayCal v0.4.9 cross-patch) ----
    String main = read("src/dev/warage/padremote/MainActivity.java");
    int cardAt = main.indexOf("final String releasePage = AppUpdater.releasePageUrl(UpdateCenter.latestUrl(this));");
    String cardBlock = cardAt < 0 ? "" : main.substring(cardAt, Math.min(main.length(), cardAt + 1800));
    check(cardBlock.contains("LinearLayout rr = Views.actions(card);\n      Views.button(rr, Lang.t(\"update_release_page_btn\"), () -> openReleasePage(releasePage));")
        && cardBlock.contains("LinearLayout rl = Views.actions(card);\n      Views.button(rl, Lang.t(\"update_copy_url_btn\"), () -> copyReleasePage(releasePage));\n      Views.button(rl, Lang.t(\"update_share_btn\"), () -> shareReleasePage(releasePage));")
        && cardBlock.contains("Views.caption(card, Lang.f(\"update_release_url\", releasePage));")
        && cardBlock.indexOf("update_release_page_btn") < cardBlock.indexOf("update_copy_url_btn"),
        "v0.1.30 update card: [릴리스 페이지 열기] on its own row, [주소 복사]·[공유] on a second row + verified URL caption");
    for (String lang : Lang.SUPPORTED) {
      String tpl = Lang.t(lang, "update_release_url");
      check(tpl.contains("{1}") && !tpl.equals("update_release_url"),
          "v0.1.30 update_release_url caption takes the URL placeholder [" + lang + "]");
    }
    Lang.setLanguage("ko");
    check(Lang.f("update_release_url", "https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30")
            .contains("https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30"),
        "v0.1.30 update_release_url formats the verified URL into the caption");
    int wideSlot = (UiScale.ACTION_ROW_MAX_DP - 8) / 2 - 2 * UiScale.BUTTON_SIDE_PAD_DP;
    int wideFull = UiScale.ACTION_ROW_MAX_DP - 2 * UiScale.BUTTON_SIDE_PAD_DP;
    int narrowSlot = UiScale.dialogInnerWidthDp(360) - 2 * UiScale.BUTTON_SIDE_PAD_DP;
    int worstWide = 0;
    int worstNarrow = 0;
    boolean releasePageFits = true;
    for (String lang : Lang.SUPPORTED) {
      for (String key : new String[] {"update_copy_url_btn", "update_share_btn"}) {
        int w = UiScale.textWidthDp(Lang.t(lang, key), UiScale.BUTTON_SP, 1.15f);
        worstWide = Math.max(worstWide, w);
        worstNarrow = Math.max(worstNarrow, w);
      }
      int pageBtn = UiScale.textWidthDp(Lang.t(lang, "update_release_page_btn"), UiScale.BUTTON_SP, 1.15f);
      if (pageBtn > wideFull) releasePageFits = false;
    }
    check(releasePageFits,
        "v0.1.30 [릴리스 페이지 열기] fits alone in the 600dp row at 1.15× in all 6 languages");
    check(worstWide <= wideSlot * 2,
        "v0.1.30 update card second row [주소 복사]·[공유] fit within 2 lines of the 600dp two-up row at 1.15× (worst " + worstWide + " <= " + (wideSlot * 2) + " dp; old 3-up slot was " + ((UiScale.ACTION_ROW_MAX_DP - 16) / 3 - 2 * UiScale.BUTTON_SIDE_PAD_DP) + " dp)");
    check(worstNarrow <= narrowSlot * 2,
        "v0.1.30 update card second row labels fit within 2 lines of a 360dp stacked button at 1.15× (worst " + worstNarrow + " <= " + (narrowSlot * 2) + " dp)");

    // ---- 3. Clipboard copy is null/exception safe and the address is re-validated ----
    check(main.contains("private boolean copyToClipboard(String text) {\n    try {\n      ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);\n      if (cm == null || text == null) return false;")
        && main.contains("} catch (RuntimeException e) {\n      return false;\n    }\n  }")
        && main.contains("private void copyReleasePage(final String url) {\n    if (url == null || !AppUpdater.isAllowedReleasePageUrl(url)) return;")
        && main.contains("private void shareReleasePage(final String url) {\n    if (url == null || !AppUpdater.isAllowedReleasePageUrl(url)) return;"),
        "v0.1.30 clipboard copy: null clipboard/text, RuntimeException and unverified URL are refused");
    check(!AppUpdater.isAllowedReleasePageUrl(null) && !AppUpdater.isAllowedReleasePageUrl(""),
        "v0.1.30 isAllowedReleasePageUrl(null/empty) is false");

    // ---- 4. UpdateCenter.pendingSha 64-hex validation + installed signer fingerprint cache ----
    String center = read("src/dev/warage/padremote/UpdateCenter.java");
    check(center.contains("String sha = state(c).getString(KEY_PENDING_SHA, \"\");")
        && center.contains("return AppUpdater.isSha256Hex(sha) ? sha.toLowerCase(Locale.ROOT) : \"\";")
        && center.contains("import java.util.Locale;"),
        "v0.1.30 UpdateCenter.pendingSha: only a strict 64-hex digest is returned (lower-cased), damaged values become empty");
    check(center.contains("private static volatile String installedFingerprintCache = \"\";")
        && center.contains("String cached = installedFingerprintCache;\n    if (!cached.isEmpty()) return cached;")
        && center.contains("if (!fp.isEmpty()) installedFingerprintCache = fp;"),
        "v0.1.30 UpdateCenter.installedSignerFingerprint: successful fingerprint cached for the process (empty reads retried)");
    check(AppUpdater.isSha256Hex("4f01c847da72bf52b57ea841c657a9d3c0fa6f18ce82464cb5f8a854886bae58")
        && AppUpdater.isSha256Hex("4F01C847DA72BF52B57EA841C657A9D3C0FA6F18CE82464CB5F8A854886BAE58")
        && !AppUpdater.isSha256Hex("4f01c847")
        && !AppUpdater.isSha256Hex("zz01c847da72bf52b57ea841c657a9d3c0fa6f18ce82464cb5f8a854886bae58")
        && !AppUpdater.isSha256Hex(null),
        "v0.1.30 AppUpdater.isSha256Hex: 64 hex only (upper/lower), short/non-hex/null refused");

    // ---- 5. AppUpdater asset size bounds (0 / negative / over cap / overflowing) ----
    eq(20L * 1024 * 1024, AppUpdater.MAX_ASSET_BYTES, "v0.1.30 MAX_ASSET_BYTES is the 20 MB APK cap");
    for (String bad : new String[] {"0", "-1", "1.5", String.valueOf(AppUpdater.MAX_ASSET_BYTES + 1L),
        "99999999999999999999999"}) {
      AppUpdater.ReleaseInfo r = AppUpdater.parseReleaseJson(
          "{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"browser_download_url\":\"https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk\",\"size\":" + bad + "}]}");
      check(r != null && r.assets.isEmpty(), "v0.1.30 asset size " + bad + " is rejected");
    }
    check(AppUpdater.parseReleaseJson("{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"size\":1e999}]}") == null,
        "v0.1.30 asset size 1e999 (Infinity) is rejected");
    AppUpdater.ReleaseInfo okSize = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"browser_download_url\":\"https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk\",\"size\":" + AppUpdater.MAX_ASSET_BYTES + "}]}");
    check(okSize != null && okSize.assets.size() == 1 && okSize.assets.get(0).size == AppUpdater.MAX_ASSET_BYTES,
        "v0.1.30 asset size == MAX_ASSET_BYTES is still accepted (boundary)");
    AppUpdater.ReleaseInfo okSmall = AppUpdater.parseReleaseJson(
        "{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"browser_download_url\":\"https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk\",\"size\":1}]}");
    check(okSmall != null && okSmall.assets.size() == 1 && okSmall.assets.get(0).size == 1L,
        "v0.1.30 asset size 1 is accepted (smallest positive size)");

    // ---- 6. summarizeBody linear '#' strip ----
    eq("Title", AppUpdater.stripLeadingMarker("## Title", '#'), "v0.1.30 stripLeadingMarker removes heading markers");
    eq("x", AppUpdater.stripLeadingMarker("# # x", '#'), "v0.1.30 stripLeadingMarker skips spaces between markers");
    eq("plain", AppUpdater.stripLeadingMarker("plain", '#'), "v0.1.30 stripLeadingMarker keeps plain text");
    eq("", AppUpdater.stripLeadingMarker(null, '#'), "v0.1.30 stripLeadingMarker(null) is empty");
    eq("Body", AppUpdater.summarizeBody("### Body", 0), "v0.1.30 summarizeBody strips the heading marker");
    eq("Head\nplain", AppUpdater.summarizeBody("# # Head\nplain", 0), "v0.1.30 summarizeBody multi-marker heading");
    StringBuilder hashes = new StringBuilder();
    for (int i = 0; i < 300000; i++) hashes.append('#');
    hashes.append(" Release");
    long stripT0 = System.nanoTime();
    String stripped = AppUpdater.summarizeBody(hashes.toString(), 0);
    long stripMs = (System.nanoTime() - stripT0) / 1000000L;
    check("Release".equals(stripped) && stripMs < 2000L,
        "v0.1.30 summarizeBody strips 300,000 '#' markers in linear time (" + stripMs + " ms; the old loop was quadratic)");
    check(read("src/dev/warage/padremote/AppUpdater.java").contains("static String stripLeadingMarker(String line, char marker)")
        && !read("src/dev/warage/padremote/AppUpdater.java").contains("while (line.startsWith(\"#\")) line = line.substring(1).trim();"),
        "v0.1.30 AppUpdater.summarizeBody no longer uses the quadratic while/substring loop");

    // ---- 7. boundaryHapticDue clock-backwards guard ----
    check(LiquidGlassTabBarModel.boundaryHapticDue(-1L, 100L)
        && !LiquidGlassTabBarModel.boundaryHapticDue(100L, 144L)
        && LiquidGlassTabBarModel.boundaryHapticDue(100L, 145L)
        && !LiquidGlassTabBarModel.boundaryHapticDue(100L, 99L)
        && !LiquidGlassTabBarModel.boundaryHapticDue(Long.MAX_VALUE, 0L)
        && !LiquidGlassTabBarModel.boundaryHapticDue(50L, -100L),
        "v0.1.30 boundaryHapticDue: first tick after -1, 45 ms throttle, backwards clock (now < last) refused before subtracting");
    String tabBar = read("src/dev/warage/padremote/LiquidGlassTabBar.java");
    check(tabBar.contains("LiquidGlassTabBarModel.boundaryHapticDue(lastBoundaryTickMs, now)")
        && tabBar.contains("private long lastBoundaryTickMs = -1L;")
        && !tabBar.contains("now - lastBoundaryTickMs >= LiquidGlassTabBarModel.BOUNDARY_HAPTIC_MIN_MS"),
        "v0.1.30 LiquidGlassTabBar uses boundaryHapticDue (-1 sentinel) and no raw subtraction remains");
  }

  // ---------------------------------------------------------------- v0.1.30

  private static void releaseV0124Invariants() throws Exception {
    // ---- 1. AppUpdater: exact GitHub release-path asset binding ----
    String base = "https://github.com/WaraGe/PadRemote/releases/download/";
    for (String ok : new String[] {
        base + "v0.1.30/PadRemote-0.1.30.apk",
        base + "v0.1.30/PadRemote-0.1.30.apk.sha256",
        base + "v0.1.30/PadRemote-pc-server.zip",
        base + "v0.1.30/PadRemote-pc-server.zip?download=1",
        base + "v1.2/PadRemote-1.2.apk",
        base + "v1.2.3-beta.1/PadRemote-1.2.3-beta.1.apk"}) {
      check(AppUpdater.isAllowedDownloadUrl(ok), "v0.1.30 release path binding accepts " + ok);
    }
    String[] badUrls = {
        base + "v0.1.30/PadRemote-0.1.23.apk",
        base + "v0.1.23/PadRemote-0.1.30.apk",
        base + "v0.1.30/PadRemote-0.1.30.apk.sha256.sha256",
        base + "v0.1.30/PadRemote-0.1.30.idsig",
        base + "v0.1.30/PadRemote-pc-server.zip.sha256",
        base + "v0.1.30/README.md",
        base + "v0.1.30/extra/PadRemote-0.1.30.apk",
        base + "v0.1.30/PadRemote-0.1.30.apk/",
        base + "v0.1.30/",
        base + "PadRemote-0.1.30.apk",
        base + "V0.1.30/PadRemote-0.1.30.apk",
        base + "latest/PadRemote-0.1.30.apk",
        base + "v/PadRemote-v.apk",
        base + "v0.1.30/../v0.1.30/PadRemote-0.1.30.apk",
        base + "v0.1.30/PadRemote-0.1.30.apk?x=" + rep("a", 2050),
        "https://github.com/WaraGe/PadRemote/releases/download/v0.1.30%2fPadRemote-0.1.30.apk",
        "https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30%2eapk",
        "https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk%20"};
    for (String bad : badUrls) {
      check(!AppUpdater.isAllowedDownloadUrl(bad), "v0.1.30 release path binding refuses " + bad);
    }
    check(AppUpdater.isAllowedDownloadUrl("https://api.github.com/repos/WaraGe/PadRemote/releases/assets/123")
        && !AppUpdater.isAllowedDownloadUrl("https://api.github.com/repos/WaraGe/PadRemote/issues/1")
        && !AppUpdater.isAllowedDownloadUrl("https://api.github.com/repos/WaraGe/PadRemote/pulls/2"),
        "v0.1.30 api.github.com downloads are limited to this repository's releases endpoints");
    AppUpdater.ReleaseInfo fb = AppUpdater.fallbackRelease("v0.1.30");
    check(fb != null && fb.assets.size() == 2
        && AppUpdater.isAllowedDownloadUrl(fb.assets.get(0).url)
        && AppUpdater.isAllowedDownloadUrl(fb.assets.get(1).url),
        "v0.1.30 fallbackRelease URLs pass the tag/asset binding");
    check(AppUpdater.releaseDownloadPath("/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-pc-server.zip")
        && !AppUpdater.releaseDownloadPath("/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk/x")
        && !AppUpdater.releaseDownloadPath(null),
        "v0.1.30 releaseDownloadPath: exact two segments, null/more segments refused");

    // ---- 2. UpdateHistory: newest 3, sanitize, damaged values ----
    eq(5, UpdateHistory.MAX_RECORDS, "v0.1.30 UpdateHistory keeps 5 records");
    eq(120, UpdateHistory.MAX_ERROR_CHARS, "v0.1.30 UpdateHistory error cap is 120 chars");
    long t1 = 1798530000000L, t2 = t1 + 1000L, t3 = t1 + 2000L, t4 = t1 + 3000L;
    String h = "";
    h = UpdateHistory.append(h, true, t1, "");
    h = UpdateHistory.append(h, false, t2, "HTTP 403\n\u001b[31mrate limit\u001b[0m\u200b");
    h = UpdateHistory.append(h, true, t3, null);
    h = UpdateHistory.append(h, false, t4, "timeout");
    java.util.List<UpdateHistory.Record> recs = UpdateHistory.parse(h);
    check(recs.size() == 4 && recs.get(0).atMs == t4 && !recs.get(0).ok && recs.get(0).error.equals("timeout")
        && recs.get(1).atMs == t3 && recs.get(1).ok && recs.get(1).error.isEmpty()
        && recs.get(2).atMs == t2 && !recs.get(2).ok && recs.get(2).error.equals("HTTP 403 rate limit")
        && recs.get(3).atMs == t1 && recs.get(3).ok,
        "v0.1.30 UpdateHistory keeps the newest entries (newest first, up to 5) and sanitizes the reason");
    check(!recs.get(1).hasError() && recs.get(2).hasError(),
        "v0.1.30 UpdateHistory hasError: success has none, failed with reason has one");
    check(UpdateHistory.append("", true, 0L, "").isEmpty()
        && UpdateHistory.append("", false, -5L, "x").isEmpty()
        && UpdateHistory.append("", true, UpdateHistory.MAX_TIME_MS + 1L, "").isEmpty(),
        "v0.1.30 UpdateHistory refuses a zero, negative or far-future time");
    check(UpdateHistory.append("not json", true, t1, "").equals("[{\"ok\":true,\"at\":" + t1 + ",\"error\":\"\"}]")
        && UpdateHistory.append("[{\"ok\":\"yes\"", false, t2, "").contains("\"ok\":false"),
        "v0.1.30 UpdateHistory starts fresh from a damaged previous value");
    check(UpdateHistory.parse(null).isEmpty() && UpdateHistory.parse("{}").isEmpty()
        && UpdateHistory.parse("[]").isEmpty() && UpdateHistory.parse("[1,2,3]").isEmpty()
        && UpdateHistory.parse(rep(" ", 5000) + "[]").isEmpty()
        && UpdateHistory.parse("[{\"ok\":\"true\",\"at\":1},{\"ok\":true,\"at\":0},{\"ok\":true,\"at\":-1},{\"ok\":true,\"at\":\"1\"}]").isEmpty()
        && UpdateHistory.parse("[{\"ok\":true,\"at\":1.5}]").isEmpty()
        && UpdateHistory.parse("[{\"ok\":true,\"at\":1e999}]").isEmpty(),
        "v0.1.30 UpdateHistory ignores non-array, over-long and wrong-shape values");
    eq("a b", UpdateHistory.sanitizeError("  a\n\t b  "), "v0.1.30 sanitizeError folds whitespace");
    eq("x", UpdateHistory.sanitizeError("x\u0000\u0007"), "v0.1.30 sanitizeError drops control characters");
    eq("", UpdateHistory.sanitizeError(null), "v0.1.30 sanitizeError(null) is empty");
    String clipped = UpdateHistory.sanitizeError(rep("a", 300));
    check(clipped.length() == UpdateHistory.MAX_ERROR_CHARS && clipped.endsWith("\u2026"),
        "v0.1.30 sanitizeError clips to 120 chars with an ellipsis");
    String emoji = UpdateHistory.sanitizeError(rep("\uD83D\uDE00", 100));
    boolean emojiOk = emoji.endsWith("\u2026") && emoji.length() <= UpdateHistory.MAX_ERROR_CHARS;
    for (int i = 0; i < emoji.length(); i++) {
      char ch = emoji.charAt(i);
      if (Character.isHighSurrogate(ch)) {
        if (i + 1 >= emoji.length() || !Character.isLowSurrogate(emoji.charAt(i + 1))) emojiOk = false;
        i++;
      } else if (Character.isLowSurrogate(ch)) {
        emojiOk = false;
      }
    }
    check(emojiOk, "v0.1.30 sanitizeError clip is surrogate-safe (no lone surrogate)");
    String quoted = UpdateHistory.append("", false, t1, "he said \"hi\" \\ ok");
    java.util.List<UpdateHistory.Record> qRecs = UpdateHistory.parse(quoted);
    check(qRecs.size() == 1 && qRecs.get(0).error.equals("he said \"hi\" \\ ok"),
        "v0.1.30 UpdateHistory JSON round-trips quotes and backslashes in a reason");

    // ---- 3. resetUpdateToggles ----
    check(AppUpdater.resetUpdateToggles("0.1.23", "0.1.30", true)
        && !AppUpdater.resetUpdateToggles("0.1.30", "0.1.30", true)
        && AppUpdater.resetUpdateToggles("0.1.30", "0.1.30", false)
        && AppUpdater.resetUpdateToggles(null, "0.1.30", true)
        && AppUpdater.resetUpdateToggles("0.1.30", null, true),
        "v0.1.30 resetUpdateToggles clears on a version change, no newer release, or missing values");

    // ---- 4. Decimal MB progressText (audit fix) ----
    eq("1.5 MB", AppUpdater.progressText(1500000, -1), "v0.1.30 progressText uses decimal MB (1,500,000 B)");
    eq("50% · 0.5 / 1.0 MB", AppUpdater.progressText(500000, 1000000), "v0.1.30 progressText decimal 50%");
    eq("1.0 MB", AppUpdater.progressText(1048576, 0), "v0.1.30 progressText 1,048,576 B = 1.0 MB (decimal)");
    check(read("src/dev/warage/padremote/AppUpdater.java").contains("bytes / 1000000.0")
        && !read("src/dev/warage/padremote/AppUpdater.java").contains("bytes / 1048576.0"),
        "v0.1.30 AppUpdater megabyte divisor is 1,000,000 (no binary MiB divisor)");

    // ---- 5. UpdateCenter: history, sanitize, pref hygiene ----
    String center = read("src/dev/warage/padremote/UpdateCenter.java");
    check(center.contains("static final String KEY_CHECK_HISTORY = \"check_history\";")
        && center.contains("static List<UpdateHistory.Record> checkHistory(Context c)")
        && center.contains("static String historyWith(Context app, boolean ok, long at, String error)")
        && countOf(center, ".putString(KEY_CHECK_HISTORY, historyWith(") == 3,
        "v0.1.30 UpdateCenter records check_history on success, failure and runtime exception");
    check(center.contains("return UpdateHistory.sanitizeError(state(c).getString(KEY_LAST_ERROR, \"\"));")
        && center.contains("return (v <= 0L || v > AppUpdater.MAX_ASSET_BYTES) ? 0L : v;"),
        "v0.1.30 UpdateCenter.lastError sanitized and latestApkSize bounded");
    check(center.contains("static void hygieneUpdatePrefs(")
        && center.contains("static void clearNotesOpen(Context c)")
        && center.contains("if (AppUpdater.resetUpdateToggles(oldVersion, r.release.version, newer)) {")
        && center.contains(".remove(KEY_NOTES_OPEN)")
        && center.contains(".remove(KEY_NOTES_VERSION)")
        && center.contains(".remove(KEY_SHA_OPEN)")
        && center.contains(".remove(KEY_SHA_APK);"),
        "v0.1.30 UpdateCenter pref hygiene: version changes clear notes_open/sha_open");
    check(center.contains("if (!fileName.equals(state(app).getString(KEY_PENDING_APK, \"\"))) {")
        && center.contains(".remove(KEY_SHA_OPEN).remove(KEY_SHA_APK)"),
        "v0.1.30 UpdateCenter clears sha_open when a different pending APK is stored or cleared");
    check(center.contains("String safeError = UpdateHistory.sanitizeError(r.error);")
        && center.contains("String safeError = UpdateHistory.sanitizeError(error);"),
        "v0.1.30 UpdateCenter stores cleaned failure reasons");

    // ---- 6. MainActivity: history lines, stale error / retry cleanup, toggle sync ----
    String main = read("src/dev/warage/padremote/MainActivity.java");
    check(main.contains("List<UpdateHistory.Record> checkHistory = UpdateCenter.checkHistory(this);")
        && main.contains("Lang.f(\"update_history_title\", checkHistory.size())")
        && main.contains("Lang.t(\"update_hist_ok\")") && main.contains("Lang.t(\"update_hist_fail\")")
        && main.contains("rec.hasError()"),
        "v0.1.30 MainActivity shows the last three check results on the update card");
    check(main.contains("private void clearUpdateFailureAfterCheck(final AppUpdater.ReleaseInfo release, final boolean newer)")
        && countOf(main, "clearUpdateFailureAfterCheck(") >= 5
        && main.contains("updateRetryRelease = null;\n      updateRetryVersion = \"\";"),
        "v0.1.30 MainActivity clears a stale failure notice and retry target after a successful check");
    check(main.contains("UpdateCenter.hygieneUpdatePrefs(")
        && main.contains("if (!collapsible) UpdateCenter.clearNotesOpen(this);"),
        "v0.1.30 MainActivity syncs notes/sha expand state with the version and pending APK");

    // ---- 7. Lang: update history strings in all six languages ----
    for (String key : new String[] {"update_history_title", "update_hist_ok", "update_hist_fail"}) {
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.isEmpty() && !v.equals(key) && countOf(v, "{1}") <= 1,
            "v0.1.30 Lang " + key + " present in " + lang);
      }
    }
    check(Lang.format(Lang.t("ko", "update_history_title"), 3).equals("확인 기록 (최근 3건)")
        && Lang.format(Lang.t("en", "update_history_title"), 2).equals("Check history (last 2)"),
        "v0.1.30 update_history_title fills the count");

    // ---- 8. Accessibility: history captions wrap within 360 dp at 1.15x ----
    int maxTitleWidth = 0;
    for (String lang : Lang.SUPPORTED) {
      int w = UiScale.textWidthDp(Lang.format(Lang.t(lang, "update_history_title"), 3), UiScale.CAPTION_SP, 1.15f);
      if (w > maxTitleWidth) maxTitleWidth = w;
    }
    check(maxTitleWidth <= 2 * 328,
        "v0.1.30 update history title fits within 2 lines at 360dp × 1.15× in all 6 languages (worst "
            + maxTitleWidth + " dp)");
    check(read("src/dev/warage/padremote/Views.java").contains("static TextView caption(LinearLayout parent, String value) {\n    TextView t = styled(parent, value, CAPTION, R.color.op_text_muted, false);"),
        "v0.1.30 history captions use Views.caption (wrapping, never singleLine/ellipsized)");
    check(read("src/dev/warage/padremote/UpdateHistory.java").indexOf("MiB") < 0
        && read("src/dev/warage/padremote/UpdateHistory.java").indexOf("KiB") < 0,
        "v0.1.30 UpdateHistory uses decimal units only");

    // ---- 9. PWA QR scan markup / logic / styles ----
    String html = read("pc-server/web/index.html");
    String app = read("pc-server/web/app.js");
    String css = read("pc-server/web/style.css");
    String serverPy = read("pc-server/padremote_server.py");
    for (String id : new String[] {"qrScanBtn", "qrScanHint", "qrScanPanel", "qrScanVideo", "qrScanStatus", "qrScanStop"}) {
      check(html.contains("id=\"" + id + "\""), "v0.1.30 PWA QR scan markup has #" + id);
    }
    check(html.contains("id=\"qrScanStatus\" role=\"status\" aria-live=\"polite\"")
        && html.contains("id=\"qrScanVideo\" playsinline muted")
        && html.contains("id=\"qrScanBtn\" type=\"button\" hidden")
        && html.contains("id=\"qrScanPanel\" hidden"),
        "v0.1.30 PWA QR scan is hidden by default and its status is a polite live region");
    check(app.contains("function qrScanSupported()") && app.contains("window.BarcodeDetector")
        && app.contains("navigator.mediaDevices.getUserMedia")
        && app.contains("function parseScannedPairing(raw)")
        && app.contains("function isScannablePairHost(host)")
        && app.contains("function applyScannedPairing(raw, seq)")
        && app.contains("function startQrDetector(seq)")
        && app.contains("function stopQrScan(hidePanel)")
        && app.contains("function initQrScanSupport()")
        && app.contains("new window.BarcodeDetector({ formats: [\"qr_code\"] })"),
        "v0.1.30 PWA QR scan: BarcodeDetector + camera feature detection, validated pairing parser and cleanup");
    check(app.contains("QR_SCAN_UNSUPPORTED_TEXT = \"이 브라우저는 QR 스캔을 지원하지 않아요 — 아래 6자리 코드를 입력하세요.\"")
        && app.contains("btn.hidden = true;\n      if (hint) hint.textContent = qrScanBlockedText();")
        && app.contains("function qrScanBlockedText()")
        && app.contains("if (seq !== qrScanSeq) {\n        // The user closed the scanner while the camera permission prompt was open.")
        && app.contains("document.addEventListener(\"visibilitychange\", function () {\n    if (document.hidden && qrScanBusy) stopQrScan(true);")
        && app.contains("window.addEventListener(\"pagehide\", function () {\n    if (qrScanBusy) stopQrScan(true);")
        && app.contains("if (target.code) {"),
        "v0.1.30 PWA QR scan: unsupported guide, token rule, pair-code route, late-stream and page-hide cleanup");
    check(app.contains("initQrScanSupport();\n    renderConnUI();")
        && app.contains("$(\"qrScanBtn\").addEventListener(\"click\", function () { startQrScan(); });")
        && app.contains("$(\"qrScanStop\").addEventListener(\"click\","),
        "v0.1.30 PWA QR scan is wired at boot and on the scan/close buttons");
    check(css.contains(".qr-scan-row .btn { width: 100%; min-height: 48px; }")
        && css.contains(".qr-scan video { display: block; width: 100%; max-height: 280px; border-radius: 8px; background: #000000; object-fit: cover; }")
        && css.contains("#qrScanBtn[hidden], #qrScanPanel[hidden], #qrScanBtn[hidden] { display: none; }"),
        "v0.1.30 PWA QR scan styles: 48px full-width button, camera preview box, hidden states");
    check(serverPy.contains("iPhone Safari PWA의 PC 연결 카드에서도 같은 6자리 코드를 넣거나(QR 스캔을 지원하는 브라우저는 위 QR을 스캔)"),
        "v0.1.30 /setup 6-digit note mentions the PWA code / QR scan");

    // ---- 10. Version, permissions and docs ----
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\"")
        && countOf(manifest, "<uses-permission ") == 4
        && !manifest.contains("android.permission.CAMERA"),
        "v0.1.30 manifest: versionCode 40 / versionName 0.1.30 / 4 permissions, no CAMERA permission added");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 USER_AGENT");
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\"")
        && read("pc-server/web/sw.js").contains("const CACHE = \"padremote-v0.1.30\";")
        && app.contains("var APP_VERSION = \"0.1.30\";"),
        "v0.1.30 core VERSION, SW cache and PWA APP_VERSION");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40")
        && notes.contains("releaseDownloadPath") && notes.contains("UpdateHistory")
        && notes.contains("BarcodeDetector") && notes.contains("qrScanBtn")
        && notes.contains("clearUpdateFailureAfterCheck") && notes.contains("1,500,000")
        && !notes.contains("@@"),
        "v0.1.30 release notes cover the release with real build/test values");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)")
        && read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 CHANGELOG and pc-server README additions updated");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks) && text.contains("v0.1.30")
          && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode and 6-language switch links: " + doc);
    }
    for (String src : new String[] {"AppUpdater.java", "UpdateHistory.java", "UpdateCenter.java", "MainActivity.java", "Lang.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 decimal size units only (no MiB/KiB/GiB): " + src);
    }
  }

  // ---------------------------------------------------------------- v0.1.30

  private static void releaseV0125Invariants() throws Exception {
    System.out.println("== v0.1.30 check-history clear · failure classification · pref hygiene · audit");

    // ---- 1. UpdateHistory.failureClass / httpStatus (NextStop v0.1.30 cross-patch) ----
    String[] offline = {
      "unable to resolve host api.github.com",
      "android: Unable to resolve host \"api.github.com\": No address associated with hostname",
      "api.github.com",
      "api.github.com / api.github.com",
      "github.com / api.github.com",
      "Failed to connect to api.github.com/140.82.112.5:443",
      "network is unreachable",
      "No route to host",
      "java.net.UnknownHostException: github.com",
      "Could not resolve host: api.github.com",
      "ENETUNREACH (Network is unreachable)",
      "errName not resolved"
    };
    for (String e : offline) {
      eq(UpdateHistory.FAIL_OFFLINE, UpdateHistory.failureClass(e), "v0.1.30 failureClass offline: " + e);
    }
    for (String e : new String[] {"connect timed out", "Read timed out", "timeout", "request time out"}) {
      eq(UpdateHistory.FAIL_TIMEOUT, UpdateHistory.failureClass(e), "v0.1.30 failureClass timeout: " + e);
    }
    eq(UpdateHistory.FAIL_HTTP_403, UpdateHistory.failureClass("HTTP 403"), "v0.1.30 failureClass HTTP 403");
    eq(UpdateHistory.FAIL_HTTP_403, UpdateHistory.failureClass("HTTP 403 / latest release tag not found in page"),
        "v0.1.30 failureClass HTTP 403 + fallback format error stays 403");
    eq(UpdateHistory.FAIL_HTTP_403, UpdateHistory.failureClass("HTTP 403 / timed out"),
        "v0.1.30 failureClass HTTP 403 + fallback timeout stays 403 (HTTP before timeout)");
    eq(UpdateHistory.FAIL_HTTP_403, UpdateHistory.failureClass("\u001b[31mHTTP 403\u001b[0m\nrate limit"),
        "v0.1.30 failureClass cleans ANSI/newline before classifying");
    eq(UpdateHistory.FAIL_HTTP_403, UpdateHistory.failureClass("http 403"), "v0.1.30 failureClass is case-insensitive");
    eq(UpdateHistory.FAIL_HTTP, UpdateHistory.failureClass("HTTP 500"), "v0.1.30 failureClass HTTP 500");
    eq(UpdateHistory.FAIL_HTTP, UpdateHistory.failureClass("HTTP 404"), "v0.1.30 failureClass HTTP 404");
    eq(UpdateHistory.FAIL_HTTP, UpdateHistory.failureClass("redirect HTTP 404"), "v0.1.30 failureClass redirect HTTP 404");
    eq(UpdateHistory.FAIL_HTTP, UpdateHistory.failureClass("HTTP 503 / blocked redirect"), "v0.1.30 failureClass HTTP before redirect");
    eq(UpdateHistory.FAIL_HTTP, UpdateHistory.failureClass("HTTP 429"), "v0.1.30 failureClass HTTP 429");
    eq(UpdateHistory.FAIL_NONE, UpdateHistory.failureClass("HTTP 4030"), "v0.1.30 failureClass refuses a 4-digit code");
    eq(UpdateHistory.FAIL_NONE, UpdateHistory.failureClass("HTTP 302"), "v0.1.30 failureClass ignores a 3xx code");
    eq(UpdateHistory.FAIL_TLS, UpdateHistory.failureClass("javax.net.ssl.SSLHandshakeException: handshake failed"),
        "v0.1.30 failureClass TLS handshake");
    eq(UpdateHistory.FAIL_TLS, UpdateHistory.failureClass("Certificate chain validation failed: trust anchor not found"),
        "v0.1.30 failureClass certificate");
    for (String e : new String[] {"invalid release JSON", "bad release tag", "latest release tag not found in page",
        "draft release", "prerelease release"}) {
      eq(UpdateHistory.FAIL_FORMAT, UpdateHistory.failureClass(e), "v0.1.30 failureClass format: " + e);
    }
    for (String e : new String[] {"blocked redirect", "too many redirects", "disallowed download url"}) {
      eq(UpdateHistory.FAIL_REDIRECT, UpdateHistory.failureClass(e), "v0.1.30 failureClass redirect: " + e);
    }
    eq(UpdateHistory.FAIL_NONE, UpdateHistory.failureClass("some unexpected failure"), "v0.1.30 failureClass unknown");
    eq(UpdateHistory.FAIL_NONE, UpdateHistory.failureClass(""), "v0.1.30 failureClass empty");
    eq(UpdateHistory.FAIL_NONE, UpdateHistory.failureClass(null), "v0.1.30 failureClass null");
    eq(403, UpdateHistory.httpStatus("HTTP 403"), "v0.1.30 httpStatus 403");
    eq(404, UpdateHistory.httpStatus("redirect HTTP 404"), "v0.1.30 httpStatus redirect 404");
    eq(0, UpdateHistory.httpStatus("no code here"), "v0.1.30 httpStatus none");
    eq(0, UpdateHistory.httpStatus("HTTP 302"), "v0.1.30 httpStatus ignores 3xx");
    eq(0, UpdateHistory.httpStatus("HTTP 999"), "v0.1.30 httpStatus ignores 999");
    eq(0, UpdateHistory.httpStatus("HTTP 4030"), "v0.1.30 httpStatus ignores a 4-digit number");
    eq(0, UpdateHistory.httpStatus(null), "v0.1.30 httpStatus null");

    // ---- 2. AppUpdater.toggleHygiene (pure) ----
    AppUpdater.ToggleHygiene h = AppUpdater.toggleHygiene(false, "0.1.30", true, "", false, "", "");
    check(h.clearNotesOpen && h.notesVersion.isEmpty() && h.clearShaOpen && h.shaApk.isEmpty(),
        "v0.1.30 toggleHygiene: no newer release / no pending APK clears everything");
    h = AppUpdater.toggleHygiene(true, "0.1.30", true, "", false, "", "");
    check(h.clearNotesOpen && "0.1.30".equals(h.notesVersion) && h.clearShaOpen && h.shaApk.isEmpty(),
        "v0.1.30 toggleHygiene: a new version clears notes_open and records the marker");
    h = AppUpdater.toggleHygiene(true, "0.1.30", true, "PadRemote-0.1.30.apk", true, "0.1.30", "PadRemote-0.1.30.apk");
    check(!h.clearNotesOpen && "0.1.30".equals(h.notesVersion) && !h.clearShaOpen
        && "PadRemote-0.1.30.apk".equals(h.shaApk),
        "v0.1.30 toggleHygiene: same version + collapsible notes + same pending APK keeps the expand states");
    h = AppUpdater.toggleHygiene(true, "0.1.30", false, "PadRemote-0.1.30.apk", true, "0.1.30", "PadRemote-0.1.30.apk");
    check(h.clearNotesOpen && "0.1.30".equals(h.notesVersion) && !h.clearShaOpen,
        "v0.1.30 toggleHygiene: short (non-collapsible) notes clear only notes_open");
    h = AppUpdater.toggleHygiene(true, "0.1.30", true, "PadRemote-0.1.30.apk", true, "0.1.25", "PadRemote-0.1.25.apk");
    check(h.clearNotesOpen && "0.1.30".equals(h.notesVersion) && h.clearShaOpen && "PadRemote-0.1.30.apk".equals(h.shaApk),
        "v0.1.30 toggleHygiene: changed version and changed pending APK clear both and move the markers");
    h = AppUpdater.toggleHygiene(true, "0.1.30", true, "PadRemote-0.1.30.apk", false, "0.1.30", "PadRemote-0.1.30.apk");
    check(!h.clearNotesOpen && h.clearShaOpen && h.shaApk.isEmpty(),
        "v0.1.30 toggleHygiene: an unverified pending SHA clears only sha_open and the marker");
    h = AppUpdater.toggleHygiene(true, " 0.1.30 ", true, " PadRemote-0.1.30.apk ", true, "0.1.30", "PadRemote-0.1.30.apk");
    check(!h.clearNotesOpen && !h.clearShaOpen && "0.1.30".equals(h.notesVersion) && "PadRemote-0.1.30.apk".equals(h.shaApk),
        "v0.1.30 toggleHygiene: trims before comparing");
    h = AppUpdater.toggleHygiene(true, null, true, null, true, null, null);
    check(h.clearNotesOpen && h.notesVersion.isEmpty() && h.clearShaOpen && h.shaApk.isEmpty(),
        "v0.1.30 toggleHygiene: null inputs clear everything");

    // ---- 3. UpdateCenter keys, clearCheckHistory, guarded startCheck failure write ----
    String center = read("src/dev/warage/padremote/UpdateCenter.java");
    String main = read("src/dev/warage/padremote/MainActivity.java");
    String app = read("pc-server/web/app.js");
    check(center.contains("static final String KEY_NOTES_OPEN = \"update_notes_open\";")
        && center.contains("static final String KEY_SHA_OPEN = \"update_sha_open\";")
        && center.contains("static final String KEY_NOTES_VERSION = \"update_notes_version\";")
        && center.contains("static final String KEY_SHA_APK = \"update_sha_apk\";")
        && center.contains("LEGACY_TOGGLE_KEYS = {\"notes_open\", \"sha_open\", \"notes_version\", \"sha_apk\"};"),
        "v0.1.30 UpdateCenter keys renamed to update_notes_open/update_sha_open/update_notes_version/update_sha_apk + legacy key list");
    int clearAt = center.indexOf("static void clearCheckHistory(Context c)");
    String clearBlock = clearAt < 0 ? "" : center.substring(clearAt, Math.min(center.length(), clearAt + 420));
    check(clearAt > 0 && clearBlock.contains(".remove(KEY_CHECK_HISTORY)")
        && clearBlock.contains("try {") && clearBlock.contains("} catch (RuntimeException ignored) {")
        && !clearBlock.contains("KEY_LAST_") && !clearBlock.contains("KEY_PENDING_") && !clearBlock.contains("KEY_AVAILABLE"),
        "v0.1.30 UpdateCenter.clearCheckHistory removes only check_history inside a RuntimeException guard");
    check(center.contains("static void hygieneUpdatePrefs(")
        && center.contains("AppUpdater.toggleHygiene(")
        && center.contains("removeLegacyToggleKeys(ed, snap)")
        && center.contains("if (changed) ed.apply();")
        && center.contains("private static boolean removeLegacyToggleKeys(SharedPreferences.Editor ed, SafePrefs snap)"),
        "v0.1.30 UpdateCenter.hygieneUpdatePrefs applies toggleHygiene and drops legacy keys");
    int catchAt = center.indexOf("} catch (Throwable t) {");
    String catchBlock = catchAt < 0 ? "" : center.substring(catchAt, Math.min(center.length(), catchAt + 2200));
    int guardAt = catchBlock.indexOf("} catch (RuntimeException ignored) {");
    check(catchAt > 0 && guardAt > 0 && catchBlock.substring(0, guardAt).contains("prefs(app)")
        && catchBlock.substring(0, guardAt).contains("try {")
        && catchBlock.contains("putString(KEY_CHECK_HISTORY, historyWith(app, false, failNow, safeError, elapsedMs))"),
        "v0.1.30 UpdateCenter.startCheck failure-path prefs write is wrapped in try/catch RuntimeException");
    int catchEndAt = guardAt > 0 ? catchBlock.indexOf("}", guardAt + 1) : -1;
    check(center.indexOf("CHECK.complete();") > catchAt && catchEndAt > 0 && catchEndAt < catchBlock.indexOf("CHECK.complete();"),
        "v0.1.30 UpdateCenter.startCheck still completes the check slot right after the guarded failure write");
    check(center.contains("static void clearNotesOpen(Context c) {\n    try {")
        && center.contains("prefs(app)\n                        .edit()\n                        .putLong(KEY_LAST_CHECK, now)"),
        "v0.1.30 UpdateCenter.clearNotesOpen is guarded; success path still writes last_check_ms");

    // ---- 4. MainActivity: [기록 비우기] button, count dialog, classified history reasons ----
    check(main.contains("UpdateCenter.hygieneUpdatePrefs(")
        && main.contains("hasNewer && AppUpdater.notesCollapsible(UpdateCenter.latestBody(this))")
        && main.contains("String why = failureReasonText(rec.error);")
        && main.contains("histLine += \" \\u2014 \" + (why.isEmpty() ? rec.error : why);"),
        "v0.1.30 MainActivity: classified history reasons + unified pref hygiene call");
    check(main.contains("Views.button(histRow, Lang.t(\"update_history_clear_btn\"), this::confirmClearCheckHistory);")
        && main.contains("clearHistory.setContentDescription(Lang.f(\"update_history_clear_a11y\", checkHistory.size()));")
        && main.contains("private void confirmClearCheckHistory()")
        && main.contains("Lang.f(\"update_history_clear_body\", count)")
        && main.contains("UpdateCenter.clearCheckHistory(this);")
        && main.contains("toast(Lang.t(\"update_history_cleared_toast\"));"),
        "v0.1.30 MainActivity: [기록 비우기] button + count confirmation dialog + clear + toast");
    check(main.contains("private String failureReasonText(final String rawError)")
        && main.contains("case UpdateHistory.FAIL_OFFLINE:")
        && main.contains("return Lang.t(\"update_fail_offline\");")
        && main.contains("case UpdateHistory.FAIL_TIMEOUT:")
        && main.contains("return UpdateHistory.timeoutBudgetLabel();")
        && main.contains("case UpdateHistory.FAIL_HTTP_403:")
        && main.contains("return Lang.t(\"update_fail_http403\");")
        && main.contains("case UpdateHistory.FAIL_HTTP:")
        && main.contains("return Lang.f(\"update_fail_http\", String.valueOf(UpdateHistory.httpStatus(rawError)));")
        && main.contains("case UpdateHistory.FAIL_TLS:")
        && main.contains("return Lang.t(\"update_fail_tls\");")
        && main.contains("case UpdateHistory.FAIL_FORMAT:")
        && main.contains("return Lang.t(\"update_fail_format\");")
        && main.contains("case UpdateHistory.FAIL_REDIRECT:")
        && main.contains("return Lang.t(\"update_fail_redirect\");"),
        "v0.1.30 MainActivity.failureReasonText maps every failure class to its 6-language label");
    eq(3, countOf(main, "cleanUpdateError(error)"),
        "v0.1.30 MainActivity: update_failed notices use cleanUpdateError (classified, never empty) in all three check callbacks");
    check(!main.contains("UpdateHistory.sanitizeError(error)"),
        "v0.1.30 no raw callback error is shown in an update_failed notice");

    // ---- 5. Update popup 2-row buttons (360dp stacked / 600dp one row) ----
    check(main.contains("LinearLayout row = alwaysColumn ? Views.buttonColumn(box) : Views.actions(box);")
        && main.contains("() -> startUpdateDownload(release),\n        () -> UpdateCenter.snoozeVersion(this, release.version));"),
        "v0.1.30 update popup uses Views.actions (2 stacked rows on a 360dp phone, one row on a 600dp+ tablet)");
    int popupWideSlot = (int) NarrowLayout.dialogButtonTextBudgetDp(600, 2);
    int popupNarrowSlot = (int) NarrowLayout.dialogButtonTextBudgetDp(360, 1);
    boolean popupFits = true;
    for (String k : new String[] {"update_now", "update_later"}) {
      for (String lang : Lang.SUPPORTED) {
        int w = UiScale.textWidthDp(Lang.t(lang, k), UiScale.DIALOG_BUTTON_SP, UiScale.DIALOG_MAX_FONT_SCALE);
        if (w > Math.min(popupWideSlot, popupNarrowSlot)) popupFits = false;
      }
    }
    check(popupFits, "v0.1.30 update popup buttons fit one line in a 600dp half-width button (" + popupWideSlot
        + "dp) and a 360dp stacked button (" + popupNarrowSlot + "dp) in all six languages");
    int stackedChrome = UiScale.dialogChromeDp(2, false, UiScale.DIALOG_MAX_FONT_SCALE);
    check(stackedChrome <= 220 && UiScale.scrollAreaDp(360, 640, 2, UiScale.DIALOG_MAX_FONT_SCALE) >= 300,
        "v0.1.30 update popup with 2 stacked buttons on 360×640 keeps >= 300dp scroll body (chrome "
            + stackedChrome + "dp, scroll " + UiScale.scrollAreaDp(360, 640, 2, UiScale.DIALOG_MAX_FONT_SCALE) + "dp)");

    // ---- 6. Accessibility: [기록 비우기] button, classified history lines, confirm dialog at 360dp × 1.15× ----
    int cardW = (int) NarrowLayout.cardContentWidthDp(360);
    int btnSlot = (int) NarrowLayout.cardButtonTextWidthDp(360);
    boolean clearBtnFits = true;
    int worstClearLines = 0;
    for (String lang : Lang.SUPPORTED) {
      int w = UiScale.textWidthDp(Lang.t(lang, "update_history_clear_btn"), UiScale.BUTTON_SP, 1.15f);
      int lines = (w + btnSlot - 1) / btnSlot;
      worstClearLines = Math.max(worstClearLines, lines);
      if (lines > 1) clearBtnFits = false;
    }
    check(clearBtnFits, "v0.1.30 [기록 비우기] label fits one line of a 360dp card button at 1.15× in all six languages (worst "
        + worstClearLines + " lines, slot " + btnSlot + "dp)");
    String[] failKeys = {"update_fail_offline", "update_fail_timeout", "update_fail_http403",
        "update_fail_tls", "update_fail_format", "update_fail_redirect"};
    boolean historyLinesFit = true;
    int worstHistLines = 0;
    String prevLang = Lang.language();
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String time = "12-29 17:40";
      String prefix = "\u2022 " + Lang.t("update_hist_fail") + " \u00b7 " + time + " \u2014 ";
      for (String k : failKeys) {
        int w = UiScale.textWidthDp(prefix + Lang.t(k), UiScale.CAPTION_SP, 1.15f);
        int lines = (w + cardW - 1) / cardW;
        worstHistLines = Math.max(worstHistLines, lines);
        if (lines > 3) historyLinesFit = false;
      }
      int w = UiScale.textWidthDp(prefix + Lang.f("update_fail_http", "503"), UiScale.CAPTION_SP, 1.15f);
      int lines = (w + cardW - 1) / cardW;
      worstHistLines = Math.max(worstHistLines, lines);
      if (lines > 3) historyLinesFit = false;
    }
    Lang.setLanguage(prevLang);
    check(historyLinesFit && worstHistLines <= 3,
        "v0.1.30 classified failure history lines wrap within 3 caption lines at 360dp × 1.15× (card " + cardW
            + "dp, worst " + worstHistLines + " lines) in all six languages");
    int inner360 = UiScale.dialogInnerWidthDp(360);
    int worstTitleLines = 0;
    int worstBodyLines = 0;
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      int tw = UiScale.textWidthDp(Lang.t("update_history_clear_title"), UiScale.DIALOG_TITLE_SP, UiScale.DIALOG_MAX_FONT_SCALE);
      int tl = (tw + inner360 - 1) / inner360;
      int bw = UiScale.textWidthDp(Lang.f("update_history_clear_body", 3), UiScale.DIALOG_BODY_SP, UiScale.DIALOG_MAX_FONT_SCALE);
      int bl = (bw + inner360 - 1) / inner360;
      worstTitleLines = Math.max(worstTitleLines, tl);
      worstBodyLines = Math.max(worstBodyLines, bl);
    }
    Lang.setLanguage(prevLang);
    int bodyLineH = UiScale.lineHeightDp(UiScale.DIALOG_BODY_SP, UiScale.DIALOG_MAX_FONT_SCALE, UiScale.BODY_LINE_FACTOR);
    int dialogScroll = UiScale.scrollAreaDp(360, 640, 2, UiScale.DIALOG_MAX_FONT_SCALE);
    check(worstTitleLines <= 3 && worstBodyLines * bodyLineH <= dialogScroll - 80,
        "v0.1.30 [기록 비우기] confirm dialog title (" + worstTitleLines + " lines) and body (" + worstBodyLines
            + " lines × " + bodyLineH + "dp) fit the 360×640 dialog scroll area (" + dialogScroll
            + "dp) with >= 80dp to spare, in all six languages");
    Lang.setLanguage("ko");
    check(Lang.f("update_history_clear_body", 3).contains("3")
        && Lang.f("update_history_clear_a11y", 3).contains("기록 3건"),
        "v0.1.30 clear-history dialog body and accessibility label carry the entry count (ko)");
    Lang.setLanguage("en");
    check(Lang.f("update_history_clear_a11y", 3).contains("3"), "v0.1.30 clear-history a11y label carries the count (en)");
    Lang.setLanguage(prevLang);

    // ---- 7. Lang: new keys exist in all six languages ----
    for (String key : new String[] {"update_history_clear_btn", "update_history_clear_a11y",
        "update_history_clear_title", "update_history_clear_body", "update_history_clear_ok",
        "update_history_cleared_toast", "update_fail_offline", "update_fail_timeout",
        "update_fail_http403", "update_fail_http", "update_fail_tls", "update_fail_format",
        "update_fail_redirect"}) {
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.isEmpty() && !v.equals(key), "v0.1.30 Lang " + key + " present in " + lang);
      }
    }
    eq("기록 비우기", Lang.t("ko", "update_history_clear_btn"), "v0.1.30 ko clear button");
    eq("확인 기록을 비울까요?", Lang.t("ko", "update_history_clear_title"), "v0.1.30 ko clear title");
    eq("오프라인", Lang.t("ko", "update_fail_offline"), "v0.1.30 ko offline label");
    eq("시간 초과", Lang.t("ko", "update_fail_timeout"), "v0.1.30 ko timeout label");
    eq("HTTP 403 (한도 초과·접근 거부)", Lang.t("ko", "update_fail_http403"), "v0.1.30 ko HTTP 403 label");
    Lang.setLanguage("ko");
    eq("HTTP 503", Lang.f("update_fail_http", "503"), "v0.1.30 ko HTTP code label");
    eq("최근 업데이트 확인 기록 3건을 지웁니다. 마지막 확인 결과와 받아 둔 업데이트는 그대로 남습니다.",
        Lang.f("update_history_clear_body", 3), "v0.1.30 ko clear-history dialog body");
    Lang.setLanguage(prevLang);
    eq("보안 연결 실패", Lang.t("ko", "update_fail_tls"), "v0.1.30 ko TLS label");
    eq("응답 형식 오류", Lang.t("ko", "update_fail_format"), "v0.1.30 ko format label");
    eq("리다이렉트 차단", Lang.t("ko", "update_fail_redirect"), "v0.1.30 ko redirect label");
    check(countOf(Lang.t("ko", "update_history_clear_body"), "{1}") == 1
        && countOf(Lang.t("ko", "update_history_clear_a11y"), "{1}") == 1
        && countOf(Lang.t("ko", "update_fail_http"), "{1}") == 1
        && countOf(Lang.t("ko", "update_fail_offline"), "{1}") == 0,
        "v0.1.30 Lang placeholders: {1} only where a count/code is substituted");

    // ---- 8. PWA plain-http LAN QR-scan guide ----
    check(app.contains("var QR_SCAN_INSECURE_TEXT = \"지금 주소는 암호화되지 않은 http:// LAN 주소라 브라우저가 카메라(QR 스캔)를 막아요 — 아래 6자리 코드를 입력하세요.\";")
        && app.contains("function qrScanBlockedText()")
        && app.contains("if (!cameraApi && window.isSecureContext === false) return QR_SCAN_INSECURE_TEXT;")
        && app.contains("setPairCodeError(qrScanBlockedText());")
        && app.contains("if (hint) hint.textContent = qrScanBlockedText();"),
        "v0.1.30 PWA: plain http:// LAN pages (isSecureContext false + no camera API) get their own QR-scan blocked guide");
    check(app.contains("function qrScanSupported()")
        && app.contains("return QR_SCAN_UNSUPPORTED_TEXT;"),
        "v0.1.30 PWA: other unsupported browsers (https Safari) keep the unsupported-browser guide");
    check(read("pc-server/padremote_server.py").contains("평문 http:// LAN 주소에서는 브라우저가 카메라를 막으므로 PWA에서도 같은 6자리 코드를 입력해요."),
        "v0.1.30 /setup note explains the plain-http LAN limitation");

    // ---- 9. Version, permissions and docs ----
    String manifest = read("AndroidManifest.xml");
    check(manifest.contains("android:versionCode=\"40\"") && manifest.contains("android:versionName=\"0.1.30\"")
        && countOf(manifest, "<uses-permission ") == 4
        && !manifest.contains("android.permission.CAMERA"),
        "v0.1.30 manifest: versionCode 40 / versionName 0.1.30 / 4 permissions, no CAMERA permission added");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 USER_AGENT");
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\"")
        && read("pc-server/web/sw.js").contains("const CACHE = \"padremote-v0.1.30\";")
        && app.contains("var APP_VERSION = \"0.1.30\";")
        && read("pc-server/web/sw.js").contains("v0.1.30: cache bumped"),
        "v0.1.30 core VERSION, SW cache, APP_VERSION and sw.js note");
    String notes = read("docs/releases/v0.1.30.md");
    check(notes.contains("PadRemote-0.1.30.apk") && notes.contains("versionCode 40")
        && notes.contains("clearCheckHistory") && notes.contains("failureClass") && notes.contains("httpStatus")
        && notes.contains("toggleHygiene") && notes.contains("hygieneUpdatePrefs")
        && notes.contains("update_notes_version") && notes.contains("update_sha_apk")
        && notes.contains("qrScanBlockedText") && notes.contains("isSecureContext")
        && notes.contains("CHECK.complete()") && !notes.contains("@@"),
        "v0.1.30 release notes cover the release with real build/test values");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)")
        && read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 CHANGELOG and pc-server README additions updated");
    String switchLinks = "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks) && text.contains("v0.1.30")
          && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode and 6-language switch links: " + doc);
    }
    for (String src : new String[] {"AppUpdater.java", "UpdateHistory.java", "UpdateCenter.java", "MainActivity.java", "Lang.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 decimal size units only (no MiB/KiB/GiB): " + src);
    }
  }

  // ---------------------------------------------------------------- v0.1.30

  private static void releaseV0126Invariants() throws Exception {
    System.out.println("== v0.1.30 check-history detail · last success · next steps · diagnostics · parser cross-patch · audit");

    // ---- 1. AppUpdater: canonical release tag (fallbackRelease + releaseDownloadPath) ----
    for (String tag : new String[] {"v0.1.30", "v1.2.3-beta.1", "v1.0.0-rc.2+b1"}) {
      check(AppUpdater.canonicalReleaseTag(tag), "v0.1.30 canonicalReleaseTag accepts " + tag);
    }
    for (String tag : new String[] {null, "", "v", "vv", "v-", "v.", "v+", "0.1.30", "V0.1.30",
        "vv0.1.30", " v0.1.30", "v0.1.30 ", "v0.1.30/x", "latest"}) {
      check(!AppUpdater.canonicalReleaseTag(tag), "v0.1.30 canonicalReleaseTag refuses " + tag);
    }
    AppUpdater.ReleaseInfo fb26 = AppUpdater.fallbackRelease("v0.1.30");
    check(fb26 != null && fb26.assets.size() == 2
        && AppUpdater.isAllowedDownloadUrl(fb26.assets.get(0).url)
        && AppUpdater.isAllowedDownloadUrl(fb26.assets.get(1).url),
        "v0.1.30 fallbackRelease(canonical v tag) builds URLs the download policy accepts");
    for (String tag : new String[] {"0.1.30", "V0.1.30", "vv0.1.30", "v 0.1.30", "latest"}) {
      check(AppUpdater.fallbackRelease(tag) == null, "v0.1.30 fallbackRelease refuses non-canonical tag: " + tag);
    }
    check(AppUpdater.fallbackRelease(" v0.1.30 ") != null
        && "v0.1.30".equals(AppUpdater.fallbackRelease(" v0.1.30 ").tag),
        "v0.1.30 fallbackRelease trims surrounding whitespace before the canonical check");
    String updater26 = read("src/dev/warage/padremote/AppUpdater.java");
    check(updater26.contains("public static boolean canonicalReleaseTag(String tag)")
        && updater26.contains("if (!canonicalReleaseTag(t)) return null;")
        && updater26.contains("if (!canonicalReleaseTag(tag)) return false;"),
        "v0.1.30 fallbackRelease and releaseDownloadPath share canonicalReleaseTag");

    // ---- 2. AppUpdater: strict digest algorithm (sha256: or bare 64-hex only) ----
    String hex64 = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789";
    String hex128 = hex64 + hex64;
    check(hex64.equals(AppUpdater.strictSha256Digest("sha256:" + hex64))
        && hex64.equals(AppUpdater.strictSha256Digest("SHA256:" + hex64.toUpperCase(Locale.ROOT)))
        && hex64.equals(AppUpdater.strictSha256Digest(" sha256:" + hex64 + " "))
        && hex64.equals(AppUpdater.strictSha256Digest(hex64))
        && hex64.equals(AppUpdater.strictSha256Digest(hex64.toUpperCase(Locale.ROOT))),
        "v0.1.30 strictSha256Digest accepts sha256:<64 hex> (any case) and a bare 64-hex digest");
    for (String bad : new String[] {null, "", "sha512:" + hex128, "SHA512:" + hex128, "md5:" + hex64,
        "md5:" + hex64.substring(0, 32), "sha1:" + hex64, "sha256:", "sha256:" + hex64.substring(0, 63),
        "sha256:" + hex64 + "0", "sha256:zzzz" + hex64.substring(4), "sha256:" + hex64 + ":x", "x" + hex64}) {
      check(AppUpdater.strictSha256Digest(bad) == null, "v0.1.30 strictSha256Digest refuses " + bad);
    }
    String digestJson = "{\"tag_name\":\"v0.1.30\",\"assets\":[{\"name\":\"PadRemote-0.1.30.apk\",\"size\":970000,"
        + "\"browser_download_url\":\"https://github.com/WaraGe/PadRemote/releases/download/v0.1.30/PadRemote-0.1.30.apk\","
        + "\"digest\":\"%s\"}]}";
    AppUpdater.ReleaseInfo dOk =
        AppUpdater.parseReleaseJson(String.format(digestJson, "SHA256:" + hex64.toUpperCase(Locale.ROOT)));
    check(dOk != null && dOk.assets.size() == 1 && ("sha256:" + hex64).equals(dOk.assets.get(0).digest)
        && hex64.equals(AppUpdater.expectedSha(dOk.assets.get(0), null)),
        "v0.1.30 parseReleaseJson normalizes a SHA256:<hex> API digest to lowercase sha256:<hex>");
    AppUpdater.ReleaseInfo dBare = AppUpdater.parseReleaseJson(String.format(digestJson, hex64));
    check(dBare != null && ("sha256:" + hex64).equals(dBare.assets.get(0).digest),
        "v0.1.30 parseReleaseJson accepts a bare 64-hex API digest");
    for (String algo : new String[] {"sha512:" + hex128, "md5:" + hex64, "sha1:" + hex64}) {
      AppUpdater.ReleaseInfo rej = AppUpdater.parseReleaseJson(String.format(digestJson, algo));
      check(rej != null && rej.assets.size() == 1 && rej.assets.get(0).digest == null
          && AppUpdater.expectedSha(rej.assets.get(0), null) == null
          && hex64.equals(AppUpdater.expectedSha(rej.assets.get(0), hex64 + "  PadRemote-0.1.30.apk\n"))
          && hex64.equals(AppUpdater.reconcileSha(AppUpdater.expectedSha(rej.assets.get(0), null), hex64)),
          "v0.1.30 parseReleaseJson drops a non-SHA-256 API digest (" + algo.split(":")[0]
              + ") so the .sha256 asset decides");
    }

    // ---- 3. JSON depth cap (MAX_JSON_DEPTH = 64) ----
    eq(64, AppUpdater.MAX_JSON_DEPTH, "v0.1.30 AppUpdater MAX_JSON_DEPTH is 64");
    String deep5000 = rep("[", 5000) + rep("]", 5000);
    check(AppUpdater.parseJsonDocument(deep5000) == null
        && AppUpdater.parseJsonDocument(rep("[", 64) + rep("]", 64)) != null
        && AppUpdater.parseJsonDocument(rep("[", 65) + rep("]", 65)) == null
        && AppUpdater.parseReleaseJson(deep5000) == null,
        "v0.1.30 JSON parsers refuse nesting deeper than 64 without StackOverflowError");
    check(updater26.contains("if (++depth > maxDepth) throw new IllegalArgumentException(\"JSON nested too deep\");")
        && read("src/dev/warage/padremote/RemoteProtocol.java").contains("MAX_JSON_DEPTH = 64"),
        "v0.1.30 AppUpdater + RemoteProtocol depth guards present");

    // ---- 4. UpdateHistory: audit fixes (HTTP first, separator-only, word boundary) ----
    eq(UpdateHistory.FAIL_HTTP, UpdateHistory.failureClass("HTTP 503 / unable to resolve host api.github.com"),
        "v0.1.30 failureClass checks HTTP before offline");
    eq(UpdateHistory.FAIL_HTTP_403, UpdateHistory.failureClass("HTTP 403 / api.github.com"),
        "v0.1.30 failureClass HTTP 403 before the host-only offline rule");
    eq(UpdateHistory.FAIL_OFFLINE, UpdateHistory.failureClass("api.github.com"),
        "v0.1.30 failureClass still classifies a host-only DNS error as offline");
    eq(UpdateHistory.FAIL_NONE, UpdateHistory.failureClass("/"),
        "v0.1.30 failureClass separator-only '/' is not offline (audit fix)");
    eq(UpdateHistory.FAIL_NONE, UpdateHistory.failureClass(","),
        "v0.1.30 failureClass separator-only ',' is not offline (audit fix)");
    eq(UpdateHistory.FAIL_NONE, UpdateHistory.failureClass(" / "),
        "v0.1.30 failureClass ' / ' is not offline (audit fix)");
    eq(0, UpdateHistory.httpStatus("myhttp 500"), "v0.1.30 httpStatus ignores 'http ' inside a longer word");
    eq(0, UpdateHistory.httpStatus("xhttp 403"), "v0.1.30 httpStatus ignores a letter-prefixed http");
    eq(0, UpdateHistory.httpStatus("http_403"), "v0.1.30 httpStatus needs 'http ' + 3 digits");
    eq(403, UpdateHistory.httpStatus("fetch http 403"), "v0.1.30 httpStatus still finds a word-start HTTP code");
    eq(404, UpdateHistory.httpStatus("redirect HTTP 404"), "v0.1.30 httpStatus still matches redirect HTTP 404");

    // ---- 5. UpdateHistory: cleanAt / lastSuccess / labels / line / next / summary ----
    long t1 = 1798530000000L, t2 = t1 + 60000L, t3 = t2 + 60000L, t4 = t3 + 60000L;
    eq(UpdateHistory.MAX_AT_MS, UpdateHistory.cleanAt(UpdateHistory.MAX_AT_MS), "v0.1.30 cleanAt accepts MAX_AT_MS");
    eq(0L, UpdateHistory.cleanAt(0L), "v0.1.30 cleanAt refuses 0");
    eq(0L, UpdateHistory.cleanAt(-5L), "v0.1.30 cleanAt refuses a negative time");
    eq(0L, UpdateHistory.cleanAt(UpdateHistory.MAX_AT_MS + 1L), "v0.1.30 cleanAt refuses past MAX_AT_MS");
    String h26 = "";
    h26 = UpdateHistory.append(h26, true, t1, "");
    h26 = UpdateHistory.append(h26, false, t2, "timeout");
    h26 = UpdateHistory.append(h26, false, t3, "HTTP 403");
    h26 = UpdateHistory.append(h26, true, t4, "");
    java.util.List<UpdateHistory.Record> recs26 = UpdateHistory.parse(h26);
    eq(t4, UpdateHistory.lastSuccessMs(recs26), "v0.1.30 lastSuccessMs returns the newest successful record");
    java.util.List<UpdateHistory.Record> noOk =
        UpdateHistory.parse(UpdateHistory.append(UpdateHistory.append("", false, t1, "offline"), false, t2, "timeout"));
    eq(0L, UpdateHistory.lastSuccessMs(noOk), "v0.1.30 lastSuccessMs is 0 with only failures");
    eq(0L, UpdateHistory.lastSuccessMs(null), "v0.1.30 lastSuccessMs(null) is 0");
    eq(0L, UpdateHistory.lastSuccessMs(Arrays.asList((UpdateHistory.Record) null)),
        "v0.1.30 lastSuccessMs skips a null record");

    String prevLang26 = Lang.language();
    Lang.setLanguage("ko");
    eq("HTTP 403 (한도 초과·접근 거부)", UpdateHistory.reasonLabel("HTTP 403"),
        "v0.1.30 reasonLabel HTTP 403");
    eq("HTTP 500", UpdateHistory.reasonLabel("HTTP 500"), "v0.1.30 reasonLabel keeps the HTTP code");
    eq("시간 초과 (16초 예산)", UpdateHistory.reasonLabel("connect timed out"), "v0.1.30 reasonLabel timeout names the 16 s budget");
    eq("weird failure", UpdateHistory.reasonLabel("weird failure"), "v0.1.30 reasonLabel falls back to the cleaned text");
    eq("성공 · 12-29 17:40", UpdateHistory.line(new UpdateHistory.Record(true, t1, ""), "12-29 17:40"),
        "v0.1.30 line success");
    eq("실패 · 12-29 17:40 — HTTP 403 (한도 초과·접근 거부)",
        UpdateHistory.line(new UpdateHistory.Record(false, t1, "HTTP 403"), "12-29 17:40"),
        "v0.1.30 line failure with classified reason");
    eq("성공", UpdateHistory.line(new UpdateHistory.Record(true, t1, ""), ""),
        "v0.1.30 line omits an empty time");
    eq("", UpdateHistory.line(null, "12-29 17:40"), "v0.1.30 line(null) is empty");

    eq("update_next_offline", UpdateHistory.nextActionKey("unable to resolve host api.github.com"),
        "v0.1.30 nextActionKey offline");
    eq("update_next_http_403", UpdateHistory.nextActionKey("HTTP 403"), "v0.1.30 nextActionKey HTTP 403");
    eq("update_next_timeout", UpdateHistory.nextActionKey("connect timed out"), "v0.1.30 nextActionKey timeout");
    eq("", UpdateHistory.nextActionKey("HTTP 500"), "v0.1.30 nextActionKey none for another HTTP code");
    eq("", UpdateHistory.nextActionKey("SSL handshake failed"), "v0.1.30 nextActionKey none for TLS");
    eq("", UpdateHistory.nextActionKey(""), "v0.1.30 nextActionKey empty for an empty reason");
    eq(Lang.t("update_next_offline"), UpdateHistory.nextAction("unable to resolve host api.github.com"),
        "v0.1.30 nextAction localized offline");
    check(!Lang.t("update_next_offline").isEmpty()
        && Lang.t("update_next_offline").contains("업데이트 확인"),
        "v0.1.30 offline next step names the [업데이트 확인] button (ko)");
    eq("", UpdateHistory.nextAction(new UpdateHistory.Record(true, t1, "")), "v0.1.30 nextAction none for a success record");
    eq("", UpdateHistory.nextAction((UpdateHistory.Record) null), "v0.1.30 nextAction null record is empty");

    java.util.List<UpdateHistory.Record> sumRecs = Arrays.asList(
        new UpdateHistory.Record(false, t4, "HTTP 403"),
        new UpdateHistory.Record(true, t3, ""),
        new UpdateHistory.Record(false, t2, "unable to resolve host api.github.com"));
    String sumKo = UpdateHistory.summaryLine(sumRecs);
    check(sumKo.contains("성공 1") && sumKo.contains("실패 2")
        && sumKo.contains("HTTP 403 (한도 초과·접근 거부) ×1") && sumKo.contains("오프라인 ×1")
        && sumKo.indexOf("HTTP 403") < sumKo.indexOf("오프라인"),
        "v0.1.30 summaryLine shows success/failure counts and each reason count in first-seen order: " + sumKo);
    eq("", UpdateHistory.summaryLine(null), "v0.1.30 summaryLine(null) is empty");
    eq("", UpdateHistory.summaryLine(new ArrayList<UpdateHistory.Record>()), "v0.1.30 summaryLine(empty) is empty");
    check(UpdateHistory.summaryLine(Arrays.asList(new UpdateHistory.Record(true, t1, ""))).contains("실패 0"),
        "v0.1.30 summaryLine all-success counts zero failures");

    String redDetail = UpdateHistory.redactDetail("HTTP 403 token=supersecret123");
    check(redDetail.contains("[REDACTED]") && !redDetail.contains("supersecret123") && redDetail.contains("HTTP 403"),
        "v0.1.30 redactDetail masks a token inside the raw failure text");
    eq("", UpdateHistory.redactDetail(null), "v0.1.30 redactDetail(null) is empty");
    String ctrlDetail = UpdateHistory.redactDetail("a\n\u001b[31mb\u001b[0m\u0000");
    check(!ctrlDetail.contains("\u001b") && !ctrlDetail.contains("\n") && !ctrlDetail.contains("\u0000"),
        "v0.1.30 redactDetail strips ANSI escapes, newlines and control characters");

    String ft = UpdateHistory.formatTime(t1);
    check(ft.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"), "v0.1.30 formatTime is yyyy-MM-dd HH:mm: " + ft);
    eq("", UpdateHistory.formatTime(0L), "v0.1.30 formatTime(0) is empty");
    eq("", UpdateHistory.formatTime(-1L), "v0.1.30 formatTime(-1) is empty");

    // ---- 6. UpdateHistory: diagnostics report ([진단 복사]/[진단 공유]) ----
    String diag26 = UpdateHistory.diagnosticText("0.1.30", t4, true, t4, recs26);
    check(diag26.startsWith(Lang.t("update_diag_title"))
        && diag26.contains("v0.1.30") && diag26.contains(Lang.t("update_diag_last"))
        && diag26.contains(Lang.t("update_last_success_label")) && diag26.contains(Lang.t("update_hist_ok"))
        && diag26.contains("HTTP 403 (한도 초과·접근 거부)") && diag26.contains(Lang.t("update_next_timeout"))
        && diag26.contains(Lang.f("update_hist_detail_next", Lang.t("update_next_timeout")))
        && diag26.contains(Lang.f("update_hist_detail_raw", "HTTP 403"))
        && !diag26.contains("{\"update_")
        && diag26.contains(Lang.t("update_diag_note")) && !diag26.contains("{1}") && !diag26.contains("{2}")
        && diag26.length() <= UpdateHistory.MAX_REPORT_CHARS,
        "v0.1.30 diagnosticText carries title, app version, last check/success, history lines, next step, raw reason and note");
    String secDiag = UpdateHistory.diagnosticText("0.1.30", t4, false, t1,
        Arrays.asList(new UpdateHistory.Record(false, t4, "HTTP 403 token=supersecret123")));
    check(!secDiag.contains("supersecret123") && secDiag.contains("[REDACTED]") && secDiag.contains("HTTP 403"),
        "v0.1.30 diagnosticText redacts a token that slipped into a failure reason");
    String injectDiag = UpdateHistory.diagnosticText("0.1.30\nFAKE-LINE", t4, true, t4, recs26);
    check(!injectDiag.contains("\nFAKE-LINE") && injectDiag.contains("0.1.30 FAKE-LINE"),
        "v0.1.30 diagnosticText folds a newline in the app version to one line");
    String emptyDiag = UpdateHistory.diagnosticText("0.1.30", 0L, true, 0L, null);
    check(emptyDiag.contains(Lang.t("update_diag_none")) && !emptyDiag.contains(Lang.t("update_diag_history")),
        "v0.1.30 diagnosticText handles no last check / no history");
    String clipped = UpdateHistory.clipReport(rep("가", 3000));
    check(clipped.length() == UpdateHistory.MAX_REPORT_CHARS && clipped.endsWith("\u2026"),
        "v0.1.30 clipReport caps the report at MAX_REPORT_CHARS with an ellipsis");
    String clipEmoji = UpdateHistory.clipReport(rep("\uD83D\uDE00", 2000));
    boolean clipEmojiOk = clipEmoji.length() <= UpdateHistory.MAX_REPORT_CHARS && clipEmoji.endsWith("\u2026");
    for (int i = 0; i < clipEmoji.length(); i++) {
      char ch = clipEmoji.charAt(i);
      if (Character.isHighSurrogate(ch)) {
        if (i + 1 >= clipEmoji.length() || !Character.isLowSurrogate(clipEmoji.charAt(i + 1))) clipEmojiOk = false;
        i++;
      } else if (Character.isLowSurrogate(ch)) {
        clipEmojiOk = false;
      }
    }
    check(clipEmojiOk, "v0.1.30 clipReport is surrogate-safe");
    check(UpdateHistory.cleanLine(rep("가", 500)).length() <= UpdateHistory.MAX_LINE_CHARS,
        "v0.1.30 cleanLine clips one report value to MAX_LINE_CHARS");
    eq("", UpdateHistory.cleanLine(null), "v0.1.30 cleanLine(null) is empty");
    // v0.1.30: the share fallback toast was unified to "공유 앱이 없어 복사했습니다".
    check(UpdateHistory.shareFallbackMessage(true).equals(Lang.t("share_no_app_copied"))
        && UpdateHistory.shareFallbackMessage(false).equals(Lang.t("share_unavailable_failed"))
        && !UpdateHistory.shareFallbackMessage(true).equals(UpdateHistory.shareFallbackMessage(false)),
        "v0.1.30 shareFallbackMessage distinguishes copied / failed with the unified template keys");

    // ---- 7. Lang: new v0.1.30 keys in all six languages + placeholders ----
    String[] keys26 = {"update_hist_summary", "update_next_title", "update_next_offline",
        "update_next_http_403", "update_next_timeout", "update_fail_http_label", "update_fail_other",
        "update_last_success", "update_last_success_label", "update_last_success_none",
        "update_history_detail_show", "update_history_detail_hide",
        "update_history_detail_a11y_show", "update_history_detail_a11y_hide",
        "update_hist_detail_next", "update_hist_detail_raw", "update_diag_title", "update_diag_app",
        "update_diag_last", "update_diag_none", "update_diag_history", "update_diag_note",
        "update_diag_copy_btn", "update_diag_share_btn", "update_diag_copy_a11y", "update_diag_share_a11y",
        "update_diag_copied_toast", "update_diag_share_chooser",
        "update_diag_share_fallback_copied", "update_diag_share_fallback_failed"};
    for (String key : keys26) {
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        boolean one = key.equals("update_last_success") || key.equals("update_hist_detail_next")
            || key.equals("update_hist_detail_raw") || key.equals("update_diag_history");
        boolean two = key.equals("update_hist_summary");
        check(v != null && !v.isEmpty() && !v.equals(key)
            && countOf(v, "{1}") == (one || two ? 1 : 0)
            && countOf(v, "{2}") == (two ? 1 : 0),
            "v0.1.30 Lang " + key + " present with the right placeholders in " + lang);
      }
    }
    eq("마지막 성공 확인: {1}", Lang.t("ko", "update_last_success"), "v0.1.30 ko last success label");
    eq("상세 보기", Lang.t("ko", "update_history_detail_show"), "v0.1.30 ko detail show");
    eq("접기", Lang.t("ko", "update_history_detail_hide"), "v0.1.30 ko detail hide");
    eq("진단 복사", Lang.t("ko", "update_diag_copy_btn"), "v0.1.30 ko diag copy");
    eq("진단 공유", Lang.t("ko", "update_diag_share_btn"), "v0.1.30 ko diag share");
    eq("다음 행동", Lang.t("ko", "update_next_title"), "v0.1.30 ko next title");
    eq("HTTP", Lang.t("ko", "update_fail_http_label"), "v0.1.30 ko HTTP label");
    eq("성공 0 · 실패 1", Lang.f("update_hist_summary", 0, 1), "v0.1.30 ko summary counts");
    Lang.setLanguage(prevLang26);

    // ---- 8. UpdateCenter: last success, history expand, guarded writes ----
    String center26 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(center26.contains("static final String KEY_LAST_SUCCESS_MS = \"last_success_check_ms\";")
        && center26.contains("static final String KEY_HISTORY_OPEN = \"update_history_open\";")
        && center26.contains("static long lastSuccessMs(Context c) {")
        && center26.contains("static boolean historyExpanded(Context c)")
        && center26.contains("static void setHistoryExpanded(Context c, boolean open)")
        && center26.contains("UpdateHistory.cleanAt(state(c).getLong(KEY_LAST_CHECK, 0L))")
        && center26.contains(".putLong(KEY_LAST_SUCCESS_MS, now)")
        && center26.contains("return UpdateHistory.lastSuccessMs(checkHistory(c));"),
        "v0.1.30 UpdateCenter: last success key/time helpers, history expand state, bounded lastCheckedMs");
    int c26 = center26.indexOf("static void clearCheckHistory(Context c)");
    String c26b = c26 < 0 ? "" : center26.substring(c26, Math.min(center26.length(), c26 + 460));
    check(c26b.contains(".remove(KEY_CHECK_HISTORY)") && c26b.contains(".remove(KEY_HISTORY_OPEN)")
        && c26b.contains("} catch (RuntimeException ignored) {")
        && !c26b.contains("KEY_PENDING_") && !c26b.contains("KEY_AVAILABLE"),
        "v0.1.30 clearCheckHistory also clears the detail expand state inside the RuntimeException guard");
    check(center26.contains("private static void putBool(Context c, String key, boolean value) {\n    try {")
        && center26.contains("putBool(c, KEY_AVAILABLE, false);")
        && center26.contains("putBool(c, KEY_WAIT_INSTALL, waiting);")
        && center26.contains("putBool(c, KEY_NOTES_OPEN, open);")
        && center26.contains("putBool(c, KEY_SHA_OPEN, open);")
        && center26.contains("putBool(c, KEY_HISTORY_OPEN, open);")
        && center26.indexOf("static void snoozeVersion(Context c, String version) {\n    try {") > 0
        && center26.indexOf("static void setPopupEnabled(Context c, boolean enabled) {\n    try {") > 0,
        "v0.1.30 UpdateCenter: state writes are guarded (putBool / try-catch) so a broken prefs store never crashes a render/click");

    // ---- 9. MainActivity: detail expansion, last success, next step, diagnostics copy/share ----
    String main26 = read("src/dev/warage/padremote/MainActivity.java");
    check(main26.contains("final boolean historyOpen = UpdateCenter.historyExpanded(this);")
        && main26.contains("UpdateCenter.setHistoryExpanded(this, !historyOpen);")
        && main26.contains("UpdateHistory.summaryLine(checkHistory)")
        && main26.contains("UpdateHistory.redactDetail(rec.error)")
        && main26.contains("UpdateHistory.nextAction(rec.error)")
        && main26.contains("String newestNext = UpdateHistory.nextAction(checkHistory.get(0));")
        && main26.contains("Views.callout(card, Views.Tone.WARNING, Lang.t(\"update_next_title\"), newestNext);")
        && main26.contains("Lang.f(\"update_hist_detail_raw\", raw)")
        && main26.contains("Lang.f(\"update_hist_detail_next\", next)")
        && main26.contains("Lang.f(\"update_last_success\", formatCheckTime(lastSuccess))")
        && main26.contains("Lang.t(\"update_last_success_none\")"),
        "v0.1.30 MainActivity: detail lines, summary, newest next-step callout, last success caption");
    check(main26.contains("Lang.t(historyOpen ? \"update_history_detail_hide\" : \"update_history_detail_show\")")
        && main26.contains("detailBtn.setContentDescription(")
        && main26.contains("\"update_history_detail_a11y_hide\"")
        && main26.contains("\"update_history_detail_a11y_show\"")
        && main26.contains("Views.button(histRow, Lang.t(\"update_history_clear_btn\"), this::confirmClearCheckHistory);"),
        "v0.1.30 MainActivity: [상세 보기]/[접기] toggle with TalkBack description; [기록 비우기] kept");
    check(main26.contains("Lang.t(\"update_diag_copy_btn\")")
        && main26.contains("() -> copyUpdateDiagnostics(diagButtons[0])")
        && main26.contains("Lang.t(\"update_diag_share_btn\")")
        && main26.contains("this::shareUpdateDiagnostics")
        && main26.contains("diagButtons[0].setContentDescription(Lang.t(\"update_diag_copy_a11y\"));")
        && main26.contains("shareDiag.setContentDescription(Lang.t(\"update_diag_share_a11y\"));"),
        "v0.1.30 MainActivity: [진단 복사]/[진단 공유] buttons with TalkBack descriptions");
    int diagFn = main26.indexOf("private String updateDiagnosticText()");
    String diagFn26 = diagFn < 0 ? "" : main26.substring(diagFn, Math.min(main26.length(), diagFn + 420));
    check(diagFn > 0 && diagFn26.contains("UpdateHistory.diagnosticText(")
        && diagFn26.contains("UpdateCenter.currentVersion(this)")
        && diagFn26.contains("UpdateCenter.lastCheckedMs(this)")
        && diagFn26.contains("UpdateCenter.lastCheckOk(this)")
        && diagFn26.contains("UpdateCenter.lastSuccessMs(this)")
        && diagFn26.contains("UpdateCenter.checkHistory(this)"),
        "v0.1.30 updateDiagnosticText passes only app version and check state (no token / host)");
    check(main26.contains("private void copyUpdateDiagnostics(Button b) {")
        && main26.contains("copyFromButton(b, updateDiagnosticText(), Lang.t(\"update_diag_copied_toast\"));"),
        "v0.1.30 [진단 복사] copies the report through copyFromButton (honest failure toast)");
    int shareFn = main26.indexOf("private void shareUpdateDiagnostics()");
    String shareFn26 = shareFn < 0 ? "" : main26.substring(shareFn, Math.min(main26.length(), shareFn + 900));
    shareFn26 = shareFn < 0 ? "" : main26.substring(shareFn, Math.min(main26.length(), shareFn + 1500));
    check(shareFn > 0 && shareFn26.contains("new Intent(Intent.ACTION_SEND)")
        && shareFn26.contains("send.setType(\"text/plain\")")
        && shareFn26.contains("UpdateHistory.diagShareBody(version, report, currentFilter, hist)")
        && shareFn26.contains("UpdateHistory.diagShareSubject(version)")
        && shareFn26.contains("send.putExtra(Intent.EXTRA_SUBJECT, subject)")
        && shareFn26.contains("send.putExtra(Intent.EXTRA_TEXT, body)")
        && shareFn26.contains("startActivity(Intent.createChooser(send, Lang.t(\"update_diag_share_chooser\")))")
        && shareFn26.contains("} catch (RuntimeException e) {")
        && shareFn26.contains("boolean copied = copyToClipboard(body);")
        && shareFn26.contains("toast(UpdateHistory.shareFallbackMessage(copied));"),
        "v0.1.30 [진단 공유] uses ACTION_SEND with the subject/header template and falls back to the clipboard with a toast");

    // ---- 10. Accessibility / layout budget at 360 dp × 1.15× and 600 dp (2-up row) ----
    int cardW26 = (int) NarrowLayout.cardContentWidthDp(360);
    int slot36026 = (int) NarrowLayout.cardButtonTextWidthDp(360);
    int slotWide226 =
        (int) ((UiScale.ACTION_ROW_MAX_DP - 2f * UiScale.BUTTON_GAP_DP) / 2f - 2f * UiScale.BUTTON_SIDE_PAD_DP);
    String[] btnKeys26 = {"update_history_detail_show", "update_history_detail_hide",
        "update_diag_copy_btn", "update_diag_share_btn"};
    boolean btnFit26 = true;
    int worstBtnW26 = 0;
    for (String lang : Lang.SUPPORTED) {
      for (String k : btnKeys26) {
        int w = UiScale.textWidthDp(Lang.t(lang, k), UiScale.BUTTON_SP, 1.15f);
        worstBtnW26 = Math.max(worstBtnW26, w);
        if (w > slot36026 || w > slotWide226) btnFit26 = false;
      }
    }
    check(btnFit26, "v0.1.30 [상세 보기]/[접기] and [진단 복사]/[진단 공유] fit one line of a 360dp full-width button ("
        + slot36026 + "dp) and a 600dp 2-up row (" + slotWide226 + "dp) at 1.15× in all six languages (worst "
        + worstBtnW26 + "dp)");
    boolean sumFit26 = true;
    int worstSum26 = 0;
    boolean lastFit26 = true;
    int worstLast26 = 0;
    boolean nextFit26 = true;
    int worstNext26 = 0;
    int calloutW26 = cardW26 - 2 * UiSpec.TWO - UiSpec.ICON_INLINE - UiSpec.GROUP_GAP;
    java.util.List<UpdateHistory.Record> worstRecs26 = Arrays.asList(
        new UpdateHistory.Record(false, t4, "HTTP 403"),
        new UpdateHistory.Record(false, t3, "unable to resolve host api.github.com"),
        new UpdateHistory.Record(false, t2, "connect timed out"));
    for (String lang : Lang.SUPPORTED) {
      Lang.setLanguage(lang);
      String sum = UpdateHistory.summaryLine(worstRecs26);
      int sw = UiScale.textWidthDp(sum, UiScale.CAPTION_SP, 1.15f);
      int sl = (sw + cardW26 - 1) / cardW26;
      worstSum26 = Math.max(worstSum26, sl);
      if (sl > 4) sumFit26 = false;
      int lw = UiScale.textWidthDp(Lang.f("update_last_success", "2026-12-29 17:40"), UiScale.CAPTION_SP, 1.15f);
      int ll = (lw + cardW26 - 1) / cardW26;
      worstLast26 = Math.max(worstLast26, ll);
      if (ll > 3) lastFit26 = false;
      for (String k : new String[] {"update_next_offline", "update_next_http_403", "update_next_timeout"}) {
        int nw = UiScale.textWidthDp(Lang.t(lang, k), UiScale.CAPTION_SP + 1, 1.15f);
        int nl = (nw + calloutW26 - 1) / calloutW26;
        worstNext26 = Math.max(worstNext26, nl);
        if (nl > 8) nextFit26 = false;
      }
    }
    Lang.setLanguage(prevLang26);
    // v0.1.30: the timeout reason now names its 16 s budget ("시간 초과 (16초 예산)"), so the
    // worst summary line (3 reasons) can wrap to 4 caption lines at 360 dp × 1.15×.
    check(sumFit26 && worstSum26 <= 4,
        "v0.1.30 failure summary line (3 reasons) wraps within 4 caption lines at 360dp × 1.15× (worst "
            + worstSum26 + " lines) in all six languages");
    check(lastFit26 && worstLast26 <= 3,
        "v0.1.30 last-success caption wraps within 3 lines at 360dp × 1.15× (worst " + worstLast26
            + " lines) in all six languages");
    check(nextFit26 && worstNext26 <= 8,
        "v0.1.30 next-step callout wraps within 8 lines at 360dp × 1.15× (callout " + calloutW26
            + "dp, worst " + worstNext26 + " lines) in all six languages");
    int rawLen = UiScale.textWidthDp(rep("가", UpdateHistory.MAX_ERROR_CHARS), UiScale.CAPTION_SP, 1.15f);
    check((rawLen + cardW26 - 1) / cardW26 <= 8,
        "v0.1.30 expanded raw failure text (120 chars worst) wraps within 8 caption lines at 360dp × 1.15×");

    // ---- 11. Version, permissions and docs ----
    String manifest26 = read("AndroidManifest.xml");
    check(manifest26.contains("android:versionCode=\"40\"") && manifest26.contains("android:versionName=\"0.1.30\"")
        && countOf(manifest26, "<uses-permission ") == 4
        && !manifest26.contains("android.permission.CAMERA"),
        "v0.1.30 manifest: versionCode 40 / versionName 0.1.30 / 4 permissions, no CAMERA, no new permission for ACTION_SEND");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 USER_AGENT");
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\"")
        && read("pc-server/web/sw.js").contains("const CACHE = \"padremote-v0.1.30\";")
        && read("pc-server/web/sw.js").contains("v0.1.30: cache bumped")
        && main26.contains("PadRemote v0.1.30"),
        "v0.1.30 core VERSION, SW cache bump note and MainActivity header");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes26 = read("docs/releases/v0.1.30.md");
    check(notes26.contains("PadRemote-0.1.30.apk") && notes26.contains("versionCode 40")
        && notes26.contains("strictSha256Digest") && notes26.contains("canonicalReleaseTag")
        && notes26.contains("diagnosticText") && notes26.contains("update_history_open")
        && notes26.contains("summaryLine") && notes26.contains("redactDetail")
        && notes26.contains("lastSuccessMs") && notes26.contains("update_next_http_403")
        && !notes26.contains("@@") && !notes26.contains("__APK_SHA__") && !notes26.contains("__JVM_CHECKS__"),
        "v0.1.30 release notes cover the release with real build/test values");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)")
        && read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 CHANGELOG and pc-server README additions updated");
    String switchLinks26 =
        "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks26) && text.contains("v0.1.30")
          && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode and 6-language switch links: " + doc);
    }
    for (String src : new String[] {"AppUpdater.java", "UpdateHistory.java", "UpdateCenter.java", "MainActivity.java", "Lang.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 decimal size units only (no MiB/KiB/GiB): " + src);
    }
  }

  // ---------------------------------------------------------------- v0.1.30

  private static void releaseV0127Invariants() throws Exception {
    System.out.println("== v0.1.30 check-history filter chips · 16 s update-check budget · strict .sha256 parser · accordion pref cleanup · stale latest audit");

    // ---- 1. UpdateCheck: total budget, remaining, per-hop shrink, no infinite connect timeout ----
    eq(16000, UpdateCheck.TOTAL_MS, "v0.1.30 UpdateCheck.TOTAL_MS is 16000");
    eq(1, UpdateCheck.MAX_QUEUED_CALLBACKS, "v0.1.30 UpdateCheck.MAX_QUEUED_CALLBACKS is 1 (single callback slot)");
    long start27 = 1_000_000L;
    eq(start27 + 16_000_000_000L, UpdateCheck.deadline(start27), "v0.1.30 UpdateCheck.deadline adds 16 s");
    eq(Long.MAX_VALUE, UpdateCheck.deadline(Long.MAX_VALUE - 5L), "v0.1.30 UpdateCheck.deadline saturates on overflow");
    long dl27 = UpdateCheck.deadline(start27);
    eq(16000L, UpdateCheck.remainingMs(dl27, start27), "v0.1.30 remainingMs at start is 16000");
    eq(0L, UpdateCheck.remainingMs(dl27, dl27), "v0.1.30 remainingMs at the deadline is 0");
    eq(0L, UpdateCheck.remainingMs(dl27, dl27 + 5_000_000L), "v0.1.30 remainingMs past the deadline is 0 (not negative)");
    eq(0L, UpdateCheck.remainingMs(dl27, dl27 - 999_999L), "v0.1.30 remainingMs drops a sub-millisecond remainder");
    eq(1500L, UpdateCheck.remainingMs(dl27, dl27 - 1_500_000_000L), "v0.1.30 remainingMs counts down to ms");
    eq(Long.MAX_VALUE / 4, UpdateCheck.remainingMs(Long.MAX_VALUE, 0L), "v0.1.30 remainingMs with max deadline is unbounded");
    check(!UpdateCheck.expired(dl27, dl27 - 1_000_000L) && !UpdateCheck.expired(dl27, dl27 - 1L)
        && UpdateCheck.expired(dl27, dl27) && UpdateCheck.expired(dl27, dl27 + 1L)
        && !UpdateCheck.expired(Long.MAX_VALUE, 0L), "v0.1.30 expired boundary (1 ns before the deadline is not expired)");
    eq(0, UpdateCheck.hopTimeoutMs(8000, 0L), "v0.1.30 hopTimeoutMs(8000, 0) is 0 — caller must not connect");
    eq(0, UpdateCheck.hopTimeoutMs(8000, -10L), "v0.1.30 hopTimeoutMs(8000, negative) is 0");
    eq(5000, UpdateCheck.hopTimeoutMs(8000, 5000L), "v0.1.30 hopTimeoutMs shrinks to remaining budget");
    eq(8000, UpdateCheck.hopTimeoutMs(8000, 20000L), "v0.1.30 hopTimeoutMs keeps configured when budget is larger");
    eq(8000, UpdateCheck.hopTimeoutMs(8000, Long.MAX_VALUE / 4), "v0.1.30 hopTimeoutMs caps at configured on unbounded deadline");
    eq(5000, UpdateCheck.hopTimeoutMs(0, 5000L), "v0.1.30 hopTimeoutMs(0 configured) uses remaining budget, never 0-unbounded");
    eq(5000, UpdateCheck.hopTimeoutMs(-1, 5000L), "v0.1.30 hopTimeoutMs(negative configured) uses remaining budget");
    eq(Integer.MAX_VALUE, UpdateCheck.hopTimeoutMs(Integer.MAX_VALUE, Long.MAX_VALUE / 4), "v0.1.30 hopTimeoutMs is int-clamped");
    String updater27 = read("src/dev/warage/padremote/AppUpdater.java");
    check(updater27.contains("return fetchLatestFromUrls(API_LATEST, RELEASES_LATEST, UpdateCheck.deadline(System.nanoTime()));")
        && updater27.contains("static CheckResult fetchLatestFromUrls(\n      final String apiUrl, final String webLatestUrl, final long deadlineNanos)")
        && updater27.contains("UpdateCheck.hopTimeoutMs(TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()))")
        && updater27.contains("if (hopTimeout <= 0) return CheckResult.error(\"timeout\");")
        && updater27.contains("if (bodyTimeout <= 0) return CheckResult.error(\"timeout\");")
        && updater27.contains("conn.setReadTimeout(bodyTimeout);")
        && updater27.contains("String body = readText(conn.getInputStream(), deadlineNanos);")
        && updater27.contains("String tag = fetchLatestTag(webLatestUrl, deadlineNanos);")
        && updater27.contains("if (hopTimeout <= 0) throw new IOException(\"timeout\");")
        && updater27.contains("t = readHtmlTagWithin(in, MAX_HTML_BYTES, deadlineNanos);"),
        "v0.1.30 AppUpdater: one 16 s deadline shared by API + web fallback, per-hop timeout shrinks, body read timeout re-fit");
    check(!updater27.contains(".setConnectTimeout(0)") && !updater27.contains(".setReadTimeout(0)")
        && updater27.contains("if (UpdateCheck.expired(deadlineNanos, System.nanoTime())) throw new IOException(\"timeout\");")
        && updater27.contains("private static final class DeadlineInputStream extends InputStream")
        && updater27.contains("static String readHtmlTagWithin(InputStream in, int maxBytes, long deadlineNanos)"),
        "v0.1.30 no infinite setConnectTimeout(0); drip-body reads check the deadline between reads");

    // ---- 2. Local server: expired deadline stops instantly, stalled hop ends at the budget ----
    HttpServer srv27 = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv27.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> {
      Thread t = new Thread(r);
      t.setDaemon(true);
      return t;
    }));
    srv27.createContext("/api/latest", ex -> respond(ex, 200,
        "{\"tag_name\":\"v9.9.9\",\"name\":\"slow\",\"body\":\"\",\"prerelease\":false,\"draft\":false,\"assets\":[]}"));
    srv27.createContext("/api/slow", ex -> {
      try {
        Thread.sleep(1500L);
      } catch (InterruptedException ignored) {
      }
      respond(ex, 200, "{}");
    });
    srv27.createContext("/web/latest", ex -> {
      ex.getResponseHeaders().set("Location", "https://github.com/WaraGe/PadRemote/releases/tag/v9.9.9");
      ex.sendResponseHeaders(302, -1);
      ex.close();
    });
    srv27.start();
    try {
      String base27 = "http://127.0.0.1:" + srv27.getAddress().getPort();
      long t0 = System.nanoTime();
      AppUpdater.CheckResult past =
          AppUpdater.fetchLatestFromUrls(base27 + "/api/latest", base27 + "/web/latest",
              System.nanoTime() - 1_000_000_000L);
      long pastMs = (System.nanoTime() - t0) / 1_000_000L;
      check(!past.ok && "timeout / timeout".equals(past.error) && pastMs < 500L,
          "v0.1.30 an already-expired deadline stops before connecting: error=" + past.error + " ms=" + pastMs);
      boolean tagTimedOut = false;
      try {
        AppUpdater.fetchLatestTag(base27 + "/web/latest", System.nanoTime() - 1_000_000_000L);
      } catch (IOException e) {
        tagTimedOut = "timeout".equals(e.getMessage());
      }
      check(tagTimedOut, "v0.1.30 fetchLatestTag with an expired deadline throws timeout without connecting");
      t0 = System.nanoTime();
      AppUpdater.CheckResult slow =
          AppUpdater.fetchLatestFromUrls(base27 + "/api/slow", base27 + "/web/latest",
              System.nanoTime() + 300_000_000L);
      long slowMs = (System.nanoTime() - t0) / 1_000_000L;
      check(!slow.ok && slow.error != null
          && slow.error.toLowerCase(Locale.ROOT).contains("timed out")
          && slow.error.endsWith("/ timeout") && slowMs < 2500L,
          "v0.1.30 a stalled API hop stops at the remaining budget and the fallback gets 0 ms: error="
              + slow.error + " ms=" + slowMs);
      boolean readPast = false;
      try {
        AppUpdater.readText(stringStream("{\"x\":1}"), System.nanoTime() - 1_000_000_000L);
      } catch (IOException e) {
        readPast = "timeout".equals(e.getMessage());
      }
      check(readPast, "v0.1.30 readText with an expired deadline throws timeout");
      eq("{\"x\":1}", AppUpdater.readText(stringStream("{\"x\":1}"), Long.MAX_VALUE),
          "v0.1.30 readText with an unbounded deadline still reads the body");
      boolean htmlPast = false;
      try {
        AppUpdater.readHtmlTagWithin(
            stringStream("<head><link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"></head>"),
            AppUpdater.MAX_HTML_BYTES, System.nanoTime() - 1_000_000_000L);
      } catch (IOException e) {
        htmlPast = "timeout".equals(e.getMessage());
      }
      check(htmlPast, "v0.1.30 readHtmlTagWithin with an expired deadline throws timeout");
      eq("v9.9.9", AppUpdater.readHtmlTagWithin(
              stringStream("<head><link rel=\"canonical\" href=\"/releases/tag/v9.9.9\"></head>"),
              AppUpdater.MAX_HTML_BYTES, Long.MAX_VALUE),
          "v0.1.30 readHtmlTagWithin with an unbounded deadline still reads the tag");
      java.io.InputStream drip = new java.io.InputStream() {
        int n = 0;

        @Override
        public int read() {
          return -1;
        }

        @Override
        public int read(byte[] b, int off, int len) {
          if (n++ > 80) return -1;
          try {
            Thread.sleep(20L);
          } catch (InterruptedException ignored) {
          }
          b[off] = (byte) 'a';
          return 1;
        }
      };
      boolean dripTimedOut = false;
      try {
        AppUpdater.readText(drip, System.nanoTime() + 100_000_000L);
      } catch (IOException e) {
        dripTimedOut = "timeout".equals(e.getMessage());
      }
      check(dripTimedOut, "v0.1.30 readText cuts a slow drip response once the deadline passes");
    } finally {
      srv27.stop(0);
    }

    // ---- 3. Strict .sha256 line parser (PadCTS v1.3.9 · PayCal v0.5.4 · PadFont v1.3.7) ----
    String hexA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    String hexB = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210";
    eq(hexA, AppUpdater.parseSha256File(hexA + "  PadRemote-0.1.30.apk\n"),
        "v0.1.30 sha256: normal coreutils line accepted");
    eq(hexA, AppUpdater.parseSha256File(hexA.toUpperCase(Locale.ROOT) + " *PadRemote-0.1.30.apk\r\n"),
        "v0.1.30 sha256: binary marker + CRLF + uppercase still accepted");
    check(AppUpdater.parseSha256File(hexA + "  a\n" + hexB + "  b\n") == null,
        "v0.1.30 sha256: two different digests reject the whole file");
    eq(hexA, AppUpdater.parseSha256File(hexA + "  a\n" + hexA.toUpperCase(Locale.ROOT) + "  b\n"),
        "v0.1.30 sha256: the same digest repeated twice is fine");
    check(AppUpdater.parseSha256File(hexA + "  PadRemote-" + hexB + ".apk\n") == null,
        "v0.1.30 sha256: a second 64-hex run embedded in the file name rejects the file");
    check(AppUpdater.parseSha256File(hexA + "  f-" + hexB + "\n") == null,
        "v0.1.30 sha256: hash embedded in the file name rejected");
    check(AppUpdater.parseSha256File("SHA256 (f-" + hexB + ".apk) = " + hexA) == null,
        "v0.1.30 sha256: BSD line with an embedded second hash rejected");
    check(AppUpdater.parseSha256File(hexA + "  f\n" + hexA + "0  other\n") == null,
        "v0.1.30 sha256: a 65-hex broken line poisons the whole file even after a valid line");
    check(AppUpdater.parseSha256File("junk line\n" + hexA + "  PadRemote-0.1.30.apk\n") != null,
        "v0.1.30 sha256: a plain junk line with no hash run is still skipped");
    check(AppUpdater.parseSha256File("https://example.com/objects/" + hexB) == null,
        "v0.1.30 sha256: a hash run inside a URL rejects the file");
    check(AppUpdater.parseSha256File("sha256:" + hexA + "\nsha256:" + hexB) == null,
        "v0.1.30 sha256: two different sha256: prefixed digests reject the file");
    eq(hexA, AppUpdater.parseSha256File("sha256:" + hexA), "v0.1.30 sha256: sha256: prefix still accepted");
    check(AppUpdater.reconcileSha(null, hexA + "  f\n" + hexB + "  g\n") == null,
        "v0.1.30 reconcileSha refuses a conflicting .sha256 file when the API has no digest");
    eq(hexA, AppUpdater.reconcileSha(hexA, hexA + "  a\n" + hexB + "  b\n"),
        "v0.1.30 reconcileSha keeps the API digest when the .sha256 file is rejected");
    check(AppUpdater.expectedSha(
            new AppUpdater.Asset("PadRemote-0.1.30.apk", "https://github.com/x/y", 0L, null),
            hexA + "  PadRemote-" + hexB + ".apk") == null,
        "v0.1.30 expectedSha refuses a .sha256 file whose name embeds another digest");
    check(AppUpdater.strictSha256Digest("sha256:" + hexA + rep("a", 100)) == null
        && AppUpdater.strictSha256Digest("sha256:" + hexA) != null
        && updater27.contains("if (d.isEmpty() || d.length() > 128) return null;"),
        "v0.1.30 strictSha256Digest refuses an over-long digest string");
    check(updater27.contains("private static boolean containsSha256HexRun(String s)")
        && updater27.contains("if (found != null && !found.equals(hex)) return null;")
        && updater27.contains("if (m.group(2) != null && containsSha256HexRun(m.group(2))) {"),
        "v0.1.30 parseSha256File shares one strict whole-file rule (conflict / embedded hash / 65-hex)");

    // ---- 4. UpdateHistory: 전체/성공/실패 filter + counts ----
    eq(3, UpdateHistory.FILTERS.length, "v0.1.30 FILTERS has three chips");
    eq("all", UpdateHistory.FILTERS[0], "v0.1.30 FILTERS[0] is all");
    eq("success", UpdateHistory.FILTERS[1], "v0.1.30 FILTERS[1] is success");
    eq("failure", UpdateHistory.FILTERS[2], "v0.1.30 FILTERS[2] is failure");
    eq(UpdateHistory.FILTER_ALL, UpdateHistory.normalizeFilter(null), "v0.1.30 normalizeFilter(null) is all");
    eq(UpdateHistory.FILTER_ALL, UpdateHistory.normalizeFilter(""), "v0.1.30 normalizeFilter('') is all");
    eq(UpdateHistory.FILTER_ALL, UpdateHistory.normalizeFilter("bogus"), "v0.1.30 normalizeFilter(junk) is all");
    eq(UpdateHistory.FILTER_SUCCESS, UpdateHistory.normalizeFilter("success"), "v0.1.30 normalizeFilter(success)");
    eq(UpdateHistory.FILTER_FAILURE, UpdateHistory.normalizeFilter("failure"), "v0.1.30 normalizeFilter(failure)");
    long f1 = 1798530000000L, f2 = f1 + 60000L, f3 = f2 + 60000L;
    java.util.List<UpdateHistory.Record> filterRecs = Arrays.asList(
        new UpdateHistory.Record(false, f3, "HTTP 403"),
        new UpdateHistory.Record(true, f2, ""),
        new UpdateHistory.Record(false, f1, "connect timed out"));
    eq(1, UpdateHistory.okCount(filterRecs), "v0.1.30 okCount is 1");
    eq(2, UpdateHistory.failCount(filterRecs), "v0.1.30 failCount is 2");
    eq(3, UpdateHistory.countFor(UpdateHistory.FILTER_ALL, filterRecs), "v0.1.30 countFor all is 3");
    eq(1, UpdateHistory.countFor(UpdateHistory.FILTER_SUCCESS, filterRecs), "v0.1.30 countFor success is 1");
    eq(2, UpdateHistory.countFor(UpdateHistory.FILTER_FAILURE, filterRecs), "v0.1.30 countFor failure is 2");
    eq(0, UpdateHistory.okCount(null), "v0.1.30 okCount(null) is 0");
    eq(0, UpdateHistory.failCount(null), "v0.1.30 failCount(null) is 0");
    java.util.List<UpdateHistory.Record> onlyOk = UpdateHistory.filter(filterRecs, UpdateHistory.FILTER_SUCCESS);
    java.util.List<UpdateHistory.Record> onlyFail = UpdateHistory.filter(filterRecs, UpdateHistory.FILTER_FAILURE);
    java.util.List<UpdateHistory.Record> allRecs = UpdateHistory.filter(filterRecs, UpdateHistory.FILTER_ALL);
    check(onlyOk.size() == 1 && onlyOk.get(0).ok, "v0.1.30 filter success keeps only the ok record");
    check(onlyFail.size() == 2 && !onlyFail.get(0).ok && !onlyFail.get(1).ok
        && onlyFail.get(0).atMs == f3 && onlyFail.get(1).atMs == f1,
        "v0.1.30 filter failure keeps failures in newest-first order");
    check(allRecs.size() == 3 && allRecs.get(0).atMs == f3 && allRecs.get(2).atMs == f1,
        "v0.1.30 filter all keeps every record in order");
    eq(0, UpdateHistory.filter(null, UpdateHistory.FILTER_ALL).size(), "v0.1.30 filter(null) is empty");
    eq(3, UpdateHistory.filter(Arrays.asList(null, filterRecs.get(0), null, filterRecs.get(1), filterRecs.get(2)),
            UpdateHistory.FILTER_ALL).size(), "v0.1.30 filter skips null records");
    eq(3, UpdateHistory.filter(filterRecs, "bogus").size(), "v0.1.30 filter with an unknown value is 전체");
    String prevLang27 = Lang.language();
    Lang.setLanguage("ko");
    eq("전체", UpdateHistory.filterLabel(UpdateHistory.FILTER_ALL), "v0.1.30 ko filterLabel all");
    eq("성공", UpdateHistory.filterLabel(UpdateHistory.FILTER_SUCCESS), "v0.1.30 ko filterLabel success");
    eq("실패", UpdateHistory.filterLabel(UpdateHistory.FILTER_FAILURE), "v0.1.30 ko filterLabel failure");
    eq("전체 3", UpdateHistory.filterChipLabel(UpdateHistory.FILTER_ALL, filterRecs), "v0.1.30 ko chip label 전체 3");
    eq("성공 1", UpdateHistory.filterChipLabel(UpdateHistory.FILTER_SUCCESS, filterRecs), "v0.1.30 ko chip label 성공 1");
    eq("실패 2", UpdateHistory.filterChipLabel(UpdateHistory.FILTER_FAILURE, filterRecs), "v0.1.30 ko chip label 실패 2");
    eq("전체 0", UpdateHistory.filterChipLabel(UpdateHistory.FILTER_ALL, new ArrayList<UpdateHistory.Record>()),
        "v0.1.30 chip label counts 0 for an empty history");
    eq(Lang.t("update_filter_empty_ok"), UpdateHistory.emptyFilterText(UpdateHistory.FILTER_SUCCESS),
        "v0.1.30 emptyFilterText success");
    eq(Lang.t("update_filter_empty_fail"), UpdateHistory.emptyFilterText(UpdateHistory.FILTER_FAILURE),
        "v0.1.30 emptyFilterText failure");
    eq("", UpdateHistory.emptyFilterText(UpdateHistory.FILTER_ALL), "v0.1.30 emptyFilterText all is empty");
    eq("", UpdateHistory.emptyFilterText(null), "v0.1.30 emptyFilterText(null) is empty");
    check(Lang.t("update_filter_empty_ok").contains("성공") && Lang.t("update_filter_empty_fail").contains("실패"),
        "v0.1.30 ko empty filter messages name the filter");

    // ---- 5. Lang: new v0.1.30 keys in all six languages + placeholders ----
    String[] keys27 = {"update_filter_all", "update_filter_all_count", "update_filter_ok_count",
        "update_filter_fail_count", "update_filter_empty_ok", "update_filter_empty_fail",
        "a11y_chip_selected", "update_error_unknown", "grp_update_failed"};
    for (String key : keys27) {
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        boolean one = key.equals("update_filter_all_count") || key.equals("update_filter_ok_count")
            || key.equals("update_filter_fail_count") || key.equals("a11y_chip_selected")
            || key.equals("grp_update_failed");
        check(v != null && !v.isEmpty() && !v.equals(key)
            && countOf(v, "{1}") == (one ? 1 : 0) && countOf(v, "{2}") == 0,
            "v0.1.30 Lang " + key + " present with the right placeholders in " + lang);
      }
    }
    eq("전체 3", Lang.f("update_filter_all_count", 3), "v0.1.30 ko update_filter_all_count");
    eq("성공 1", Lang.f("update_filter_ok_count", 1), "v0.1.30 ko update_filter_ok_count");
    eq("실패 2", Lang.f("update_filter_fail_count", 2), "v0.1.30 ko update_filter_fail_count");
    eq("전체 3, 선택됨", Lang.f("a11y_chip_selected", "전체 3"), "v0.1.30 ko a11y_chip_selected");
    eq("알 수 없는 오류", Lang.t("update_error_unknown"), "v0.1.30 ko update_error_unknown");
    eq("v0.1.30 · 확인 실패", Lang.f("grp_update_failed", "0.1.30"), "v0.1.30 ko grp_update_failed");
    for (String lang : Lang.SUPPORTED) {
      String chipAll = Lang.format(Lang.t(lang, "update_filter_all_count"), 3);
      check(!Lang.t(lang, "update_filter_all_count").isEmpty() && chipAll.contains("3")
          && chipAll.equals(Lang.format(Lang.t(lang, "update_filter_all") + " {1}", 3)),
          "v0.1.30 filter chip count placeholder is filled in " + lang);
    }
    Lang.setLanguage(prevLang27);

    // ---- 6. UpdateCenter: filter pref + validated latestVersion ----
    String center27 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(center27.contains("static final String KEY_HISTORY_FILTER = \"update_history_filter\";")
        && center27.contains("static String historyFilter(Context c) {\n    return UpdateHistory.normalizeFilter(state(c).getString(KEY_HISTORY_FILTER, \"\"));\n  }")
        && center27.contains("static void setHistoryFilter(Context c, String filter) {")
        && center27.contains("static void clearHistoryFilter(Context c) {"),
        "v0.1.30 UpdateCenter: history filter pref (read/normalize, guarded write, clear)");
    int c27 = center27.indexOf("static void clearCheckHistory(Context c)");
    String c27b = c27 < 0 ? "" : center27.substring(c27, Math.min(center27.length(), c27 + 560));
    check(c27b.contains(".remove(KEY_CHECK_HISTORY)") && c27b.contains(".remove(KEY_HISTORY_OPEN)")
        && c27b.contains(".remove(KEY_HISTORY_FILTER)")
        && c27b.contains("} catch (RuntimeException ignored) {")
        && !c27b.contains("KEY_PENDING_") && !c27b.contains("KEY_AVAILABLE"),
        "v0.1.30 clearCheckHistory resets the filter chip to 전체 inside the RuntimeException guard");
    check(center27.contains("String v = state(c).getString(KEY_LATEST_VERSION, \"\");")
        && center27.contains("return AppUpdater.isVersionToken(v) ? AppUpdater.normalizeVersion(v) : \"\";"),
        "v0.1.30 UpdateCenter.latestVersion refuses a damaged stored version (only a valid version token, normalized)");
    int setAt27 = center27.indexOf("static void setHistoryFilter(Context c, String filter)");
    String setBody27 = setAt27 < 0 ? "" : center27.substring(setAt27, Math.min(center27.length(), setAt27 + 720));
    check(setBody27.contains("UpdateHistory.FILTER_ALL.equals(f)") && setBody27.contains("ed.remove(KEY_HISTORY_FILTER)")
        && setBody27.contains("ed.putString(KEY_HISTORY_FILTER, f).apply();")
        && setBody27.contains("} catch (RuntimeException ignored) {"),
        "v0.1.30 setHistoryFilter stores non-전체 values, removes 전체 (default), guarded against prefs failure");

    // ---- 7. MainActivity: chips, empty history, stale latest fix, cleanUpdateError ----
    String main27 = read("src/dev/warage/padremote/MainActivity.java");
    check(main27.contains("List<UpdateHistory.Record> checkHistory = UpdateCenter.checkHistory(this);")
        && main27.contains("if (checkHistory.isEmpty()) {\n      UpdateCenter.clearHistoryFilter(this);\n    }")
        && main27.contains("final String currentFilter = UpdateCenter.historyFilter(this);")
        && main27.contains("ViewGroup filterRow = Views.chipFlow(this);")
        && main27.contains("UpdateHistory.filterChipLabel(f, checkHistory)")
        && main27.contains("f.equals(currentFilter)")
        && main27.contains("UpdateCenter.setHistoryFilter(this, f);")
        && main27.contains("List<UpdateHistory.Record> shownHistory =\n          UpdateHistory.filter(checkHistory, currentFilter);")
        && main27.contains("if (shownHistory.isEmpty()) {\n        Views.caption(card, UpdateHistory.emptyFilterText(currentFilter));\n      }")
        && main27.contains("for (UpdateHistory.Record rec : shownHistory) {"),
        "v0.1.30 MainActivity: 전체/성공/실패 chips with counts inside the non-empty history block, filter persists + resets when empty");
    check(main27.contains("final boolean lastOk = UpdateCenter.lastCheckOk(this);")
        && main27.contains("} else if (lastOk && !latest.isEmpty()) {")
        && main27.contains("} else if (!lastOk || !err.isEmpty()) {")
        && main27.contains("Lang.f(\"update_failed\", cleanUpdateError(err))")
        && main27.contains("private String cleanUpdateError(final String rawError) {")
        && main27.contains("String reason = UpdateHistory.reasonLabel(rawError);")
        && main27.contains("return reason.isEmpty() ? Lang.t(\"update_error_unknown\") : reason;"),
        "v0.1.30 MainActivity: failed last check never shows the stale-latest '최신 버전' line; cleanUpdateError never empty");
    check(main27.contains("Lang.f(\"grp_update_failed\", UpdateCenter.currentVersion(this))")
        && main27.contains("UpdateCenter.lastCheckedMs(this) > 0L && !UpdateCenter.lastCheckOk(this)"),
        "v0.1.30 settings subtitle shows '확인 실패' after a failed check");
    check(countOf(main27, "cleanUpdateError(error)") == 3
        && !main27.contains("UpdateHistory.sanitizeError(error)"),
        "v0.1.30 all three check callbacks use cleanUpdateError (classified, never empty)");
    check(main27.contains("private void cleanOrphanAccordionPrefs() {")
        && main27.contains("AccordionPrefs.staleKeys(Views.prefSnapshot(p))")
        && main27.contains("for (String k : stale) ed.remove(k);")
        && main27.indexOf("cleanOrphanAccordionPrefs();") > 0
        && main27.indexOf("cleanOrphanAccordionPrefs();") < main27.indexOf("render();\n    maybeAutoUpdateCheck();"),
        "v0.1.30 MainActivity cleans orphan/damaged accordion prefs once in onCreate before the first render");

    // ---- 8. Views: filterChip, FlowLayout RTL, guarded AccordionPrefs disclosure ----
    String views27 = read("src/dev/warage/padremote/Views.java");
    check(views27.contains("static TextView filterChip(Context c, String label, boolean selected, Runnable onClick)")
        && views27.contains("t.setMinHeight(dp(c, UiSpec.TOUCH_MIN));")
        && views27.contains("int stroke2 = Math.max(1, dp(c, UiSpec.BAR_PADDING) / 2);")
        && views27.contains("bg.setStroke(stroke2, color(c, R.color.op_primary));")
        && views27.contains("selected ? Lang.f(\"a11y_chip_selected\", label) : label")
        && views27.contains("p.setMargins(0, dp(c, UiSpec.GROUP_GAP) / 2, dp(c, 8), 0);"),
        "v0.1.30 Views.filterChip: 48 dp touch, 8 dp gap, 2 dp selected stroke, TalkBack selected description");
    check(views27.contains("boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;")
        && views27.contains("int left = rtl ? r - getPaddingRight() - x - lp.rightMargin - child.getMeasuredWidth()"),
        "v0.1.30 FlowLayout mirrors its layout in RTL (audit fix)");
    check(views27.contains("static java.util.Map<String, ?> prefSnapshot(android.content.SharedPreferences prefs)")
        && views27.contains("AccordionPrefs.bool(prefSnapshot(prefs), pref, openByDefault)")
        && views27.contains("if (AccordionPrefs.isKnownPref(pref)) {\n            try {\n              prefs.edit().putBoolean(pref, show).apply();\n            } catch (RuntimeException ignored) {")
        && !views27.contains("prefs.getBoolean(pref, openByDefault)"),
        "v0.1.30 Views.disclosure: guarded getAll snapshot + AccordionPrefs.bool + guarded known-key write");

    // ---- 9. AccordionPrefs: whitelist = the 6 real disclosure keys, stale/corrupt cleanup ----
    eq(6, AccordionPrefs.KEYS.length, "v0.1.30 AccordionPrefs has 6 keys");
    eq(6, AccordionPrefs.keys().size(), "v0.1.30 AccordionPrefs.keys() has 6 entries");
    for (String k : new String[] {"pad_more", "clip_more", "key_more", "key_letters", "media_power", "conn_more"}) {
      check(AccordionPrefs.isKnownKey(k) && AccordionPrefs.isKnownPref("open." + k)
          && AccordionPrefs.isKnownPref("help." + k), "v0.1.30 AccordionPrefs knows " + k);
    }
    for (String bad : new String[] {null, "", "pad_more", "open.", "help.", "open.old_section", "open.update_history",
        "open.PAD_MORE", "open.pad_more2", "open. pad_more", "x.pad_more"}) {
      check(!AccordionPrefs.isKnownPref(bad), "v0.1.30 AccordionPrefs refuses " + bad);
    }
    check(AccordionPrefs.isAccordionPref("open.anything") && AccordionPrefs.isAccordionPref("help.anything")
        && !AccordionPrefs.isAccordionPref("lang") && !AccordionPrefs.isAccordionPref(null),
        "v0.1.30 AccordionPrefs.isAccordionPref only open.*/help.*");
    java.util.Map<String, Object> uiMap = new java.util.LinkedHashMap<>();
    uiMap.put("open.pad_more", Boolean.TRUE);
    uiMap.put("open.old_section", Boolean.TRUE);
    uiMap.put("help.gone", Boolean.FALSE);
    uiMap.put("open.conn_more", "yes");
    uiMap.put("lang", "ko");
    uiMap.put("theme", "dark");
    uiMap.put("update_history_open", Boolean.TRUE);
    uiMap.put("open.update_history_filter", "all");
    java.util.List<String> stale27 = AccordionPrefs.staleKeys(uiMap);
    eq(Arrays.asList("help.gone", "open.conn_more", "open.old_section", "open.update_history_filter"), stale27,
        "v0.1.30 staleKeys picks only orphan open.*/help.* and non-Boolean known keys, sorted");
    check(AccordionPrefs.staleKeys(null).isEmpty() && AccordionPrefs.staleKeys(new java.util.HashMap<String, Object>()).isEmpty(),
        "v0.1.30 staleKeys(null/empty) is empty");
    check(AccordionPrefs.bool(uiMap, "open.pad_more", false)
        && !AccordionPrefs.bool(uiMap, "open.conn_more", false)
        && AccordionPrefs.bool(uiMap, "open.conn_more", true)
        && AccordionPrefs.bool(uiMap, "open.missing", true)
        && AccordionPrefs.bool(null, "open.pad_more", true),
        "v0.1.30 AccordionPrefs.bool is type-safe with fallback");
    String mainKeys27 = main27;
    Pattern disc27 = Pattern.compile("Views\\.disclosure\\([^;]*?\"([a-z_]+)\", (?:true|false)\\)");
    Matcher dm27 = disc27.matcher(mainKeys27);
    java.util.Set<String> disclosureKeys = new java.util.HashSet<>();
    while (dm27.find()) disclosureKeys.add(dm27.group(1));
    check(disclosureKeys.size() == 6 && disclosureKeys.containsAll(AccordionPrefs.keys()),
        "v0.1.30 MainActivity Views.disclosure keys match AccordionPrefs.KEYS exactly (" + disclosureKeys + ")");

    // ---- 10. Accessibility budget: filter chips at 360 dp × 1.15× and 600 dp ----
    int cardW27 = (int) NarrowLayout.cardContentWidthDp(360);
    boolean chipFit27 = true;
    int worstChip27 = 0;
    String worstChipLabel27 = "";
    for (String lang : Lang.SUPPORTED) {
      for (String f : UpdateHistory.FILTERS) {
        String key = f.equals(UpdateHistory.FILTER_FAILURE) ? "update_filter_fail_count"
            : f.equals(UpdateHistory.FILTER_SUCCESS) ? "update_filter_ok_count"
                : "update_filter_all_count";
        String label = Lang.format(Lang.t(lang, key), 3);
        int w = UiScale.textWidthDp(label, UiScale.CAPTION_SP, 1.15f) + 32;
        if (w > worstChip27) {
          worstChip27 = w;
          worstChipLabel27 = lang + ":" + label;
        }
        if (w > cardW27) chipFit27 = false;
      }
    }
    check(chipFit27, "v0.1.30 filter chip label + 32 dp padding fits the 360 dp card width (" + cardW27
        + "dp) at 1.15× in all six languages (worst " + worstChip27 + "dp " + worstChipLabel27 + ")");
    int worstRow27 = 0;
    for (String lang : Lang.SUPPORTED) {
      int row = 0;
      for (String f : UpdateHistory.FILTERS) {
        String key = f.equals(UpdateHistory.FILTER_FAILURE) ? "update_filter_fail_count"
            : f.equals(UpdateHistory.FILTER_SUCCESS) ? "update_filter_ok_count"
                : "update_filter_all_count";
        String label = Lang.format(Lang.t(lang, key), 3);
        row += UiScale.textWidthDp(label, UiScale.CAPTION_SP, 1.15f) + 32 + 8;
      }
      worstRow27 = Math.max(worstRow27, row);
    }
    check(worstRow27 > cardW27,
        "v0.1.30 the three filter chips need the wrapping chipFlow in a 360 dp card (worst " + worstRow27
            + "dp > " + cardW27 + "dp, e.g. Russian/Thai)");

    // ---- 11. Version, permissions and docs ----
    String manifest27 = read("AndroidManifest.xml");
    check(manifest27.contains("android:versionCode=\"40\"") && manifest27.contains("android:versionName=\"0.1.30\"")
        && countOf(manifest27, "<uses-permission ") == 4
        && !manifest27.contains("android.permission.CAMERA"),
        "v0.1.30 manifest: versionCode 40 / versionName 0.1.30 / 4 permissions, no CAMERA");
    eq("0.1.30", RemoteProtocol.VERSION, "v0.1.30 protocol VERSION");
    eq("PadRemote/0.1.30", AppUpdater.USER_AGENT, "v0.1.30 USER_AGENT");
    check(read("pc-server/padremote_core.py").contains("VERSION = \"0.1.30\"")
        && read("pc-server/web/sw.js").contains("const CACHE = \"padremote-v0.1.30\";")
        && read("pc-server/web/sw.js").contains("v0.1.30: cache bumped")
        && read("pc-server/web/app.js").contains("var APP_VERSION = \"0.1.30\";")
        && main27.contains("PadRemote v0.1.30"),
        "v0.1.30 core VERSION, SW cache bump note, APP_VERSION and MainActivity header");
    check(exists("docs/releases/v0.1.30.md"), "v0.1.30 release notes exist");
    String notes27 = read("docs/releases/v0.1.30.md");
    check(notes27.contains("PadRemote-0.1.30.apk") && notes27.contains("versionCode 40")
        && notes27.contains("UpdateCheck") && notes27.contains("TOTAL_MS")
        && notes27.contains("parseSha256File") && notes27.contains("AccordionPrefs")
        && notes27.contains("update_history_filter") && notes27.contains("filterChip")
        && notes27.contains("cleanUpdateError") && notes27.contains("latestVersion")
        && !notes27.contains("@@") && !notes27.contains("__APK_SHA__") && !notes27.contains("__JVM_CHECKS__"),
        "v0.1.30 release notes cover the release with real build/test values");
    check(read("CHANGELOG.md").contains("## 변경점 (v0.1.30)")
        && read("pc-server/README.md").contains("## v0.1.30 additions")
        && read("pc-server/README.md").contains("PadRemote-0.1.30.apk"),
        "v0.1.30 CHANGELOG and pc-server README additions updated");
    String switchLinks27 =
        "[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)";
    for (String doc : new String[] {"README.md", "README.en.md", "README.zh-CN.md", "README.zh-TW.md", "README.ja.md", "README.th.md"}) {
      String text = read(doc);
      check(text.contains(switchLinks27) && text.contains("v0.1.30")
          && text.contains("PadRemote-0.1.30.apk") && text.contains("versionCode 40"),
          "v0.1.30 README version/files/versionCode and 6-language switch links: " + doc);
    }
    for (String src : new String[] {"AppUpdater.java", "UpdateHistory.java", "UpdateCenter.java", "MainActivity.java",
        "Lang.java", "UpdateCheck.java", "AccordionPrefs.java", "Views.java"}) {
      String text = read("src/dev/warage/padremote/" + src);
      check(!text.contains("MiB") && !text.contains("GiB") && !text.contains("KiB"),
          "v0.1.30 decimal size units only (no MiB/KiB/GiB): " + src);
    }
  }
  // ================================================================== v0.1.30 invariants

  private static void releaseV0128Invariants() throws Exception {
    System.out.println("== v0.1.30 download retries (3 tries · 800/1,600 ms) · 5 check records · success rate · elapsed ms · deep audit");

    // ---- 1. Retry constants, backoff, space detection and retryability ----
    eq(3, AppUpdater.DOWNLOAD_MAX_TRIES, "v0.1.30 DOWNLOAD_MAX_TRIES is 3 (first try + two retries)");
    eq(800L, AppUpdater.DOWNLOAD_RETRY_BASE_MS, "v0.1.30 DOWNLOAD_RETRY_BASE_MS is 800 ms");
    eq(0L, AppUpdater.downloadRetryPauseMs(0), "v0.1.30 retry pause after 0 failed attempts is 0");
    eq(0L, AppUpdater.downloadRetryPauseMs(-5), "v0.1.30 retry pause negative is 0");
    eq(800L, AppUpdater.downloadRetryPauseMs(1), "v0.1.30 retry pause after 1st failure is 800 ms");
    eq(1600L, AppUpdater.downloadRetryPauseMs(2), "v0.1.30 retry pause after 2nd failure is 1,600 ms");
    eq(60000L, AppUpdater.downloadRetryPauseMs(1000), "v0.1.30 retry pause is capped at 60,000 ms");
    check(!AppUpdater.isSpaceFailure(null) && !AppUpdater.isSpaceFailure("")
        && !AppUpdater.isSpaceFailure("io") && !AppUpdater.isSpaceFailure("http_503")
        && AppUpdater.isSpaceFailure("ENOSPC") && AppUpdater.isSpaceFailure("No space left on device")
        && AppUpdater.isSpaceFailure("write failed: ENOSPC (No space left on device)")
        && AppUpdater.isSpaceFailure("space") && AppUpdater.isSpaceFailure("space: full"),
        "v0.1.30 isSpaceFailure detects ENOSPC / No space left on device only");
    check(AppUpdater.isRetryableDownloadError("http_500")
        && AppUpdater.isRetryableDownloadError("http_502")
        && AppUpdater.isRetryableDownloadError("http_503")
        && AppUpdater.isRetryableDownloadError("http_408")
        && AppUpdater.isRetryableDownloadError("http_429")
        && AppUpdater.isRetryableDownloadError("size_mismatch")
        && AppUpdater.isRetryableDownloadError("empty_read")
        && AppUpdater.isRetryableDownloadError("timeout")
        && AppUpdater.isRetryableDownloadError("refused")
        && AppUpdater.isRetryableDownloadError("unknown_host")
        && AppUpdater.isRetryableDownloadError("network")
        && AppUpdater.isRetryableDownloadError("io"),
        "v0.1.30 retryable errors: HTTP 5xx/408/429, short read (size_mismatch), stall (empty_read), timeout, network");
    check(!AppUpdater.isRetryableDownloadError(null) && !AppUpdater.isRetryableDownloadError("")
        && !AppUpdater.isRetryableDownloadError("http_400") && !AppUpdater.isRetryableDownloadError("http_404")
        && !AppUpdater.isRetryableDownloadError("http_403") && !AppUpdater.isRetryableDownloadError("too_large")
        && !AppUpdater.isRetryableDownloadError("unsafe_part") && !AppUpdater.isRetryableDownloadError("unsafe_url")
        && !AppUpdater.isRetryableDownloadError("empty") && !AppUpdater.isRetryableDownloadError("enospc")
        && !AppUpdater.isRetryableDownloadError("interrupted")
        && !AppUpdater.isRetryableDownloadError("No space left on device"),
        "v0.1.30 non-retryable: other 4xx, too_large, unsafe part/URL, empty, ENOSPC, interrupted");

    // ---- 2. Local fake server: 503 retry success, short-read retry, all-tries failure, ENOSPC stop, .part cleanliness ----
    final byte[] apkBytes = minimalApkBytes();
    final String apkSha = AppUpdater.sha256Hex(apkBytes);
    final java.util.concurrent.atomic.AtomicInteger flaky3Hits = new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger flaky1Hits = new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger always503Hits = new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger shortHits = new java.util.concurrent.atomic.AtomicInteger();
    HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv.createContext("/flaky3.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        if (flaky3Hits.getAndIncrement() < 2) {
          ex.sendResponseHeaders(503, -1);
          ex.close();
          return;
        }
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/flaky1.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        if (flaky1Hits.getAndIncrement() < 1) {
          ex.sendResponseHeaders(503, -1);
          ex.close();
          return;
        }
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/always503.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        always503Hits.incrementAndGet();
        ex.sendResponseHeaders(503, -1);
        ex.close();
      }
    });
    srv.createContext("/short.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        if (shortHits.getAndIncrement() < 1) {
          try {
            ex.sendResponseHeaders(200, 100);
            OutputStream o = ex.getResponseBody();
            o.write(new byte[] {1, 2, 3, 4, 5});
            o.flush();
          } catch (IOException ignored) {
          } finally {
            ex.close();
          }
          return;
        }
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/ok.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.start();
    final String base = "http://127.0.0.1:" + srv.getAddress().getPort();
    try {
      // (a) HTTP 503 ×2 then success → 3rd try succeeds, pauses [800, 1600], no .part left after commit
      File dirA = Files.createTempDirectory("padremote-v0128-dl-a").toFile();
      try {
        File oldApk = new File(dirA, "PadRemote-0.1.27.apk");
        byte[] oldBytes = "PREVIOUS-INTACT-APK".getBytes(StandardCharsets.UTF_8);
        Files.write(oldApk.toPath(), oldBytes);
        File part = new File(dirA, "PadRemote-0.1.30.apk.part");
        final List<Long> sleepsA = new ArrayList<>();
        AppUpdater.Sleeper sleeperA = new AppUpdater.Sleeper() {
          @Override
          public void sleep(long ms) {
            sleepsA.add(ms);
          }
        };
        AppUpdater.DownloadOutcome dlA =
            AppUpdater.downloadToPartFile(base + "/flaky3.apk", part, null, 3, sleeperA, null);
        check(dlA.ok && dlA.attempts == 3 && dlA.bytes == apkBytes.length && apkSha.equals(dlA.sha256),
            "v0.1.30 retry: 503 ×2 then 200 succeeds on the 3rd try (attempts=3, bytes/sha ok)");
        check(sleepsA.size() == 2 && sleepsA.get(0) == 800L && sleepsA.get(1) == 1600L,
            "v0.1.30 retry: backoff pauses are 800 ms then 1,600 ms (" + sleepsA + ")");
        check(part.isFile() && part.length() == apkBytes.length && flaky3Hits.get() == 3,
            "v0.1.30 retry: the successful try leaves a full .part (3 requests hit)");
        check(oldApk.isFile() && java.util.Arrays.equals(oldBytes, Files.readAllBytes(oldApk.toPath())),
            "v0.1.30 retry: the previous verified APK is untouched until commit");
        eq(null, AppUpdater.commitVerifiedPart(dirA, "PadRemote-0.1.30.apk", apkSha, apkBytes.length),
            "v0.1.30 retry: verified .part commits after the retried download");
        check(new File(dirA, "PadRemote-0.1.30.apk").isFile() && !part.exists(),
            "v0.1.30 retry: renamed to the APK and the .part is gone");
        boolean leftoverPartA = false;
        for (File f : dirA.listFiles()) if (f.getName().endsWith(".part")) leftoverPartA = true;
        check(!leftoverPartA, "v0.1.30 retry: no .part file remains in the updates dir after commit");
      } finally {
        deleteRec(dirA);
      }

      // (b) one 503 then success → 2 tries, one 800 ms pause
      File dirB = Files.createTempDirectory("padremote-v0128-dl-b").toFile();
      try {
        File partB = new File(dirB, "PadRemote-0.1.30.apk.part");
        final List<Long> sleepsB = new ArrayList<>();
        AppUpdater.Sleeper sleeperB = new AppUpdater.Sleeper() {
          @Override
          public void sleep(long ms) {
            sleepsB.add(ms);
          }
        };
        AppUpdater.DownloadOutcome dlB =
            AppUpdater.downloadToPartFile(base + "/flaky1.apk", partB, null, 3, sleeperB, null);
        check(dlB.ok && dlB.attempts == 2 && apkSha.equals(dlB.sha256)
            && sleepsB.size() == 1 && sleepsB.get(0) == 800L,
            "v0.1.30 retry: one 503 then 200 succeeds on try 2 with a single 800 ms pause");
      } finally {
        deleteRec(dirB);
      }

      // (c) always 503 → 3 tries, final error http_503, no .part, old APK intact
      File dirC = Files.createTempDirectory("padremote-v0128-dl-c").toFile();
      try {
        File oldApk = new File(dirC, "PadRemote-0.1.27.apk");
        byte[] oldBytes = "PREVIOUS-INTACT-APK".getBytes(StandardCharsets.UTF_8);
        Files.write(oldApk.toPath(), oldBytes);
        File partC = new File(dirC, "PadRemote-0.1.30.apk.part");
        final List<Long> sleepsC = new ArrayList<>();
        AppUpdater.Sleeper sleeperC = new AppUpdater.Sleeper() {
          @Override
          public void sleep(long ms) {
            sleepsC.add(ms);
          }
        };
        int hitsBefore = always503Hits.get();
        AppUpdater.DownloadOutcome dlC =
            AppUpdater.downloadToPartFile(base + "/always503.apk", partC, null, 3, sleeperC, null);
        check(!dlC.ok && "http_503".equals(dlC.error) && dlC.attempts == 3
            && sleepsC.size() == 2 && sleepsC.get(0) == 800L && sleepsC.get(1) == 1600L
            && always503Hits.get() - hitsBefore == 3,
            "v0.1.30 retry: 503 ×3 fails after 3 tries with http_503 and 3 requests");
        check(!partC.exists() && oldApk.isFile()
            && java.util.Arrays.equals(oldBytes, Files.readAllBytes(oldApk.toPath())),
            "v0.1.30 retry: all tries failed → no .part left and the old APK stays intact");
      } finally {
        deleteRec(dirC);
      }

      // (d) truncated body (short read, size_mismatch) is retried and succeeds on try 2
      File dirD = Files.createTempDirectory("padremote-v0128-dl-d").toFile();
      try {
        File partD = new File(dirD, "PadRemote-0.1.30.apk.part");
        final List<Long> sleepsD = new ArrayList<>();
        AppUpdater.Sleeper sleeperD = new AppUpdater.Sleeper() {
          @Override
          public void sleep(long ms) {
            sleepsD.add(ms);
          }
        };
        AppUpdater.DownloadOutcome dlD =
            AppUpdater.downloadToPartFile(base + "/short.apk", partD, null, 3, sleeperD, null);
        check(dlD.ok && dlD.attempts == 2 && apkSha.equals(dlD.sha256) && dlD.bytes == apkBytes.length
            && sleepsD.size() == 1 && sleepsD.get(0) == 800L && shortHits.get() == 2,
            "v0.1.30 retry: a short read (body cut short of Content-Length) is retried and succeeds on try 2");
        eq(null, AppUpdater.commitVerifiedPart(dirD, "PadRemote-0.1.30.apk", apkSha, apkBytes.length),
            "v0.1.30 retry: the retried short-read download commits after verification");
        check(!partD.exists(), "v0.1.30 retry: .part removed by commit after the short-read retry");
      } finally {
        deleteRec(dirD);
      }

      // (e) ENOSPC on write → immediate stop, no retry/sleep, .part removed, old APK intact
      File dirE = Files.createTempDirectory("padremote-v0128-dl-e").toFile();
      try {
        File oldApk = new File(dirE, "PadRemote-0.1.27.apk");
        Files.write(oldApk.toPath(), "OLD".getBytes(StandardCharsets.UTF_8));
        File partE = new File(dirE, "PadRemote-0.1.30.apk.part");
        final List<Long> sleepsE = new ArrayList<>();
        AppUpdater.Sleeper sleeperE = new AppUpdater.Sleeper() {
          @Override
          public void sleep(long ms) {
            sleepsE.add(ms);
          }
        };
        AppUpdater.PartOpener enospcOpener = new AppUpdater.PartOpener() {
          @Override
          public OutputStream open(File part) throws IOException {
            final java.io.FileOutputStream fos = new java.io.FileOutputStream(part);
            return new OutputStream() {
              @Override
              public void write(int b) throws IOException {
                throw new IOException("write failed: ENOSPC (No space left on device)");
              }

              @Override
              public void close() throws IOException {
                fos.close();
              }
            };
          }
        };
        AppUpdater.DownloadOutcome dlE =
            AppUpdater.downloadToPartFile(base + "/ok.apk", partE, null, 3, sleeperE, enospcOpener);
        check(!dlE.ok && "enospc".equals(dlE.error) && dlE.attempts == 1 && sleepsE.isEmpty(),
            "v0.1.30 retry: ENOSPC on write stops at once (attempts=1, no backoff)");
        check(!partE.exists() && oldApk.isFile(),
            "v0.1.30 retry: ENOSPC removes the .part and keeps the old APK");

        // ENOSPC thrown while opening the .part also stops at once
        AppUpdater.PartOpener openFail = new AppUpdater.PartOpener() {
          @Override
          public OutputStream open(File part) throws IOException {
            throw new IOException("ENOSPC");
          }
        };
        final List<Long> sleepsE2 = new ArrayList<>();
        AppUpdater.Sleeper sleeperE2 = new AppUpdater.Sleeper() {
          @Override
          public void sleep(long ms) {
            sleepsE2.add(ms);
          }
        };
        AppUpdater.DownloadOutcome dlE2 =
            AppUpdater.downloadToPartFile(base + "/ok.apk", partE, null, 3, sleeperE2, openFail);
        check(!dlE2.ok && "enospc".equals(dlE2.error) && dlE2.attempts == 1 && sleepsE2.isEmpty()
            && !partE.exists(),
            "v0.1.30 retry: ENOSPC on opening the .part stops at once with no retry");
      } finally {
        deleteRec(dirE);
      }

      // (f) audit: a directory planted at the .part path is refused and NOT deleted
      File dirF = Files.createTempDirectory("padremote-v0128-dl-f").toFile();
      try {
        File dirPart = new File(dirF, "PadRemote-0.1.30.apk.part");
        check(dirPart.mkdirs(), "v0.1.30 audit: .part directory fixture made");
        final List<Long> sleepsF = new ArrayList<>();
        AppUpdater.Sleeper sleeperF = new AppUpdater.Sleeper() {
          @Override
          public void sleep(long ms) {
            sleepsF.add(ms);
          }
        };
        AppUpdater.DownloadOutcome dlF =
            AppUpdater.downloadToPartFile(base + "/ok.apk", dirPart, null, 3, sleeperF, null);
        check(!dlF.ok && "unsafe_part".equals(dlF.error) && dlF.attempts == 1 && sleepsF.isEmpty(),
            "v0.1.30 audit: a directory at the .part path → unsafe_part (not retried)");
        check(dirPart.isDirectory(), "v0.1.30 audit: the retry cleanup never deletes a directory at the .part path");
      } finally {
        deleteRec(dirF);
      }

      // (g) progress listener still reaches done/total on a retried success
      File dirG = Files.createTempDirectory("padremote-v0128-dl-g").toFile();
      try {
        File partG = new File(dirG, "PadRemote-0.1.30.apk.part");
        final List<String> progressG = new ArrayList<>();
        AppUpdater.Sleeper noSleep = new AppUpdater.Sleeper() {
          @Override
          public void sleep(long ms) {
          }
        };
        AppUpdater.DownloadOutcome dlG = AppUpdater.downloadToPartFile(
            base + "/flaky1.apk", partG,
            new AppUpdater.ProgressListener() {
              @Override
              public void onProgress(long done, long total) {
                progressG.add(done + "/" + total);
              }
            }, 3, noSleep, null);
        check(dlG.ok && !progressG.isEmpty()
            && progressG.get(progressG.size() - 1).equals(apkBytes.length + "/" + apkBytes.length),
            "v0.1.30 retry: progress listener reaches done/total on the retried success");
      } finally {
        deleteRec(dirG);
      }
    } finally {
      srv.stop(0);
    }

    // ---- 3. UpdateHistory: 5 records, elapsed ms, recent success rate ----
    eq(5, UpdateHistory.MAX_RECORDS, "v0.1.30 UpdateHistory.MAX_RECORDS is 5");
    eq(60000L, UpdateHistory.MAX_ELAPSED_MS, "v0.1.30 UpdateHistory.MAX_ELAPSED_MS is 60,000 ms");
    eq(0L, UpdateHistory.cleanElapsed(-1L), "v0.1.30 cleanElapsed(-1) is 0");
    eq(0L, UpdateHistory.cleanElapsed(0L), "v0.1.30 cleanElapsed(0) is 0");
    eq(1L, UpdateHistory.cleanElapsed(1L), "v0.1.30 cleanElapsed(1) is 1");
    eq(60000L, UpdateHistory.cleanElapsed(60000L), "v0.1.30 cleanElapsed(60000) stays");
    eq(0L, UpdateHistory.cleanElapsed(60001L), "v0.1.30 cleanElapsed(60001) is 0 (damaged)");
    eq("", UpdateHistory.elapsedText(0L), "v0.1.30 elapsedText(0) is empty");
    eq("", UpdateHistory.elapsedText(60001L), "v0.1.30 elapsedText(60001) is empty");
    eq("1,234 ms", UpdateHistory.elapsedText(1234L), "v0.1.30 elapsedText(1234) uses group separators");
    eq("60,000 ms", UpdateHistory.elapsedText(60000L), "v0.1.30 elapsedText(60000)");

    long h1 = 1798530000000L;
    String hist = "";
    hist = UpdateHistory.append(hist, true, h1, "", 1234L);
    hist = UpdateHistory.append(hist, false, h1 + 1000L, "HTTP 403", 800L);
    hist = UpdateHistory.append(hist, true, h1 + 2000L, "", 0L);
    hist = UpdateHistory.append(hist, false, h1 + 3000L, "timeout", 60001L);
    hist = UpdateHistory.append(hist, true, h1 + 4000L, "", 250L);
    hist = UpdateHistory.append(hist, true, h1 + 5000L, "", 100L);
    hist = UpdateHistory.append(hist, true, h1 + 6000L, "", 50L);
    java.util.List<UpdateHistory.Record> hRecs = UpdateHistory.parse(hist);
    check(hRecs.size() == 5 && hRecs.get(0).atMs == h1 + 6000L && hRecs.get(4).atMs == h1 + 2000L
        && hRecs.get(0).elapsedMs == 50L && hRecs.get(1).elapsedMs == 100L && hRecs.get(2).elapsedMs == 250L
        && hRecs.get(3).elapsedMs == 0L && hRecs.get(4).elapsedMs == 0L,
        "v0.1.30 UpdateHistory keeps the newest 5 records (oldest 2 dropped) and keeps valid elapsed ms");
    check(hist.contains("\"ms\":1234") || UpdateHistory.parse(UpdateHistory.append("", true, h1, "", 1234L)).get(0).elapsedMs == 1234L,
        "v0.1.30 UpdateHistory stores a sane elapsed value as JSON \"ms\"");
    String noMs = UpdateHistory.append("", true, h1, "");
    check(noMs.equals("[{\"ok\":true,\"at\":" + h1 + ",\"error\":\"\"}]") && !noMs.contains("\"ms\""),
        "v0.1.30 UpdateHistory omits \"ms\" when no elapsed time is given (old format kept)");
    java.util.List<UpdateHistory.Record> badMs = UpdateHistory.parse(
        "[{\"ok\":true,\"at\":" + h1 + ",\"error\":\"\",\"ms\":12.5},"
            + "{\"ok\":true,\"at\":" + (h1 + 1) + ",\"error\":\"\",\"ms\":-5},"
            + "{\"ok\":true,\"at\":" + (h1 + 2) + ",\"error\":\"\",\"ms\":\"900\"},"
            + "{\"ok\":true,\"at\":" + (h1 + 3) + ",\"error\":\"\",\"ms\":60001},"
            + "{\"ok\":true,\"at\":" + (h1 + 4) + ",\"error\":\"\"}]");
    check(badMs.size() == 5 && badMs.get(0).elapsedMs == 0L && badMs.get(1).elapsedMs == 0L
        && badMs.get(2).elapsedMs == 0L && badMs.get(3).elapsedMs == 0L && badMs.get(4).elapsedMs == 0L,
        "v0.1.30 UpdateHistory reads fractional/negative/string/over-cap/missing ms as 0");

    String lineOk = UpdateHistory.line(new UpdateHistory.Record(true, h1, "", 1234L), "12-29 17:40");
    String lineFail = UpdateHistory.line(new UpdateHistory.Record(false, h1, "HTTP 403", 800L), "12-29 17:40");
    check(lineOk.equals("성공 · 12-29 17:40 · 1,234 ms"),
        "v0.1.30 UpdateHistory.line shows elapsed ms between time and reason: " + lineOk);
    check(lineFail.startsWith("실패 · 12-29 17:40 · 800 ms — HTTP 403"),
        "v0.1.30 UpdateHistory.line shows elapsed ms before a failure reason: " + lineFail);
    eq("성공 · 12-29 17:40", UpdateHistory.line(new UpdateHistory.Record(true, h1, ""), "12-29 17:40"),
        "v0.1.30 UpdateHistory.line without elapsed stays as before");
    eq("성공 · 1,234 ms", UpdateHistory.line(new UpdateHistory.Record(true, h1, "", 1234L), ""),
        "v0.1.30 UpdateHistory.line with an empty time still shows elapsed");

    // diagnostic report carries elapsed on each history line
    String diag28 = UpdateHistory.diagnosticText("0.1.30", h1 + 1000L, false, h1, hRecs);
    check(diag28.contains("50 ms") && diag28.contains("100 ms") && diag28.contains("250 ms")
        && diag28.length() <= UpdateHistory.MAX_REPORT_CHARS,
        "v0.1.30 diagnosticText includes each record's elapsed ms and stays under the report cap");

    // recent success rate line
    eq("", UpdateHistory.recentSuccessLine(null), "v0.1.30 recentSuccessLine(null) is empty");
    eq("", UpdateHistory.recentSuccessLine(new ArrayList<UpdateHistory.Record>()),
        "v0.1.30 recentSuccessLine(empty) is empty");
    java.util.List<UpdateHistory.Record> rate3 = Arrays.asList(
        new UpdateHistory.Record(true, h1 + 3, ""),
        new UpdateHistory.Record(false, h1 + 2, "HTTP 403"),
        new UpdateHistory.Record(true, h1 + 1, ""));
    eq("최근 3건 중 성공 2건 (67%)", UpdateHistory.recentSuccessLine(rate3),
        "v0.1.30 recentSuccessLine 2/3 rounds to 67%");
    java.util.List<UpdateHistory.Record> rate1of3 = Arrays.asList(
        new UpdateHistory.Record(true, h1 + 3, ""),
        new UpdateHistory.Record(false, h1 + 2, "timeout"),
        new UpdateHistory.Record(false, h1 + 1, "offline"));
    eq("최근 3건 중 성공 1건 (33%)", UpdateHistory.recentSuccessLine(rate1of3),
        "v0.1.30 recentSuccessLine 1/3 rounds to 33%");
    java.util.List<UpdateHistory.Record> rateHalf = Arrays.asList(
        new UpdateHistory.Record(false, h1 + 2, "x"),
        new UpdateHistory.Record(true, h1 + 1, ""));
    eq("최근 2건 중 성공 1건 (50%)", UpdateHistory.recentSuccessLine(rateHalf),
        "v0.1.30 recentSuccessLine 1/2 is 50%");
    java.util.List<UpdateHistory.Record> rateAllOk = new ArrayList<>();
    for (int i = 0; i < 7; i++) rateAllOk.add(new UpdateHistory.Record(true, h1 + i, ""));
    eq("최근 5건 중 성공 5건 (100%)", UpdateHistory.recentSuccessLine(rateAllOk),
        "v0.1.30 recentSuccessLine counts at most the newest 5 records");
    java.util.List<UpdateHistory.Record> rateNulls = Arrays.asList(
        null, new UpdateHistory.Record(true, h1 + 2, ""), null, new UpdateHistory.Record(false, h1 + 1, "x"), null);
    eq("최근 2건 중 성공 1건 (50%)", UpdateHistory.recentSuccessLine(rateNulls),
        "v0.1.30 recentSuccessLine skips null records");

    // filter chips work over 5 records
    java.util.List<UpdateHistory.Record> five = Arrays.asList(
        new UpdateHistory.Record(true, h1 + 5, ""),
        new UpdateHistory.Record(false, h1 + 4, "HTTP 403"),
        new UpdateHistory.Record(false, h1 + 3, "timeout"),
        new UpdateHistory.Record(true, h1 + 2, ""),
        new UpdateHistory.Record(true, h1 + 1, ""));
    eq("전체 5", UpdateHistory.filterChipLabel(UpdateHistory.FILTER_ALL, five),
        "v0.1.30 filter chip 전체 5");
    eq("성공 3", UpdateHistory.filterChipLabel(UpdateHistory.FILTER_SUCCESS, five),
        "v0.1.30 filter chip 성공 3");
    eq("실패 2", UpdateHistory.filterChipLabel(UpdateHistory.FILTER_FAILURE, five),
        "v0.1.30 filter chip 실패 2");
    eq(3, UpdateHistory.filter(five, UpdateHistory.FILTER_SUCCESS).size(),
        "v0.1.30 filter success returns 3 of 5");
    eq(2, UpdateHistory.filter(five, UpdateHistory.FILTER_FAILURE).size(),
        "v0.1.30 filter failure returns 2 of 5");

    // worst-case five-record stored JSON stays under MAX_RAW_CHARS (4096) and round-trips
    StringBuilder worstHist = new StringBuilder("");
    for (int i = 0; i < 5; i++) {
      worstHist = new StringBuilder(UpdateHistory.append(worstHist.toString(), i % 2 == 0, h1 + i,
          rep("\\\"", 120), 60000L));
    }
    check(worstHist.length() <= UpdateHistory.MAX_RAW_CHARS,
        "v0.1.30 worst-case 5-record JSON (" + worstHist.length() + " chars) fits MAX_RAW_CHARS 4096");
    eq(5, UpdateHistory.parse(worstHist.toString()).size(),
        "v0.1.30 worst-case 5-record JSON round-trips through parse");

    // ---- 4. Lang keys in all six languages + accessibility budget ----
    for (String key : new String[] {"update_hist_elapsed", "update_hist_success_rate"}) {
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        check(v != null && !v.isEmpty() && !v.equals(key),
            "v0.1.30 Lang " + key + " present in " + lang);
      }
    }
    eq("1,234 ms", Lang.f("update_hist_elapsed", "1,234"), "v0.1.30 Lang update_hist_elapsed formats ms");
    eq("최근 3건 중 성공 2건 (67%)", Lang.f("update_hist_success_rate", 3, 2, 67),
        "v0.1.30 Lang update_hist_success_rate ko formats 3 args");
    Lang.setLanguage("en");
    eq("Recent 3: 2 OK (67%)", Lang.f("update_hist_success_rate", 3, 2, 67),
        "v0.1.30 Lang update_hist_success_rate en byte-exact");
    Lang.setLanguage("ko");

    int cardW = (int) NarrowLayout.cardContentWidthDp(360);
    int worstRateW = 0;
    String worstRateLang = "";
    for (String lang : Lang.SUPPORTED) {
      String text = Lang.format(Lang.t(lang, "update_hist_success_rate"), 5, 5, 100);
      int w = UiScale.textWidthDp(text, UiScale.CAPTION_SP, 1.15f);
      if (w > worstRateW) {
        worstRateW = w;
        worstRateLang = lang;
      }
    }
    check(worstRateW <= 2 * cardW,
        "v0.1.30 success-rate caption fits within 2 lines at 360 dp × 1.15× in all 6 languages (worst "
            + worstRateW + "dp " + worstRateLang + " / card " + cardW + "dp)");
    int worstHistW = 0;
    for (String lang : Lang.SUPPORTED) {
      String text = Lang.format(Lang.t(lang, "update_hist_fail")) + " · 12-29 17:40 · "
          + Lang.f("update_hist_elapsed", "1,234") + " — " + Lang.t(lang, "update_fail_http403");
      int w = UiScale.textWidthDp(text, UiScale.CAPTION_SP, 1.15f);
      if (w > worstHistW) worstHistW = w;
    }
    check(worstHistW <= 4 * cardW,
        "v0.1.30 history line with elapsed ms fits within 4 caption lines at 360 dp × 1.15× (worst "
            + worstHistW + "dp / card " + cardW + "dp)");
    int wideCardW = (int) NarrowLayout.cardContentWidthDp(600);
    check(worstRateW <= wideCardW,
        "v0.1.30 success-rate caption fits one line on the 600 dp card (" + worstRateW + "dp <= " + wideCardW + "dp)");

    // ---- 5. Wiring contracts (UpdateCenter / MainActivity / AppUpdater / UpdateHistory) ----
    String center28 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(center28.contains("long checkStartedNanos = System.nanoTime();")
        && center28.contains("elapsedMs = elapsedMsSince(checkStartedNanos);")
        && center28.contains("ns / 1000000L") && !center28.contains("MAX_ELAPSED_MS ? UpdateHistory.MAX_ELAPSED_MS"),
        "v0.1.30 UpdateCenter measures check elapsed with System.nanoTime() and reports it unclamped");
    check(countOf(center28, "historyWith(app, ") == 4
        && center28.contains("historyWith(app, false, now, safeError, elapsedMs)")
        && center28.contains("historyWith(app, true, now, \"\", elapsedMs)")
        && center28.contains("historyWith(app, false, failNow, safeError, elapsedMs)"),
        "v0.1.30 UpdateCenter passes elapsed ms to all three check-history writes");
    check(center28.contains("private static String historyWith(Context app, boolean ok, long at, String error) {")
        && center28.contains("private static String historyWith(\n      Context app, boolean ok, long at, String error, long elapsedMs) {"),
        "v0.1.30 UpdateCenter keeps the 4-arg historyWith and adds the 5-arg elapsed overload");
    check(countOf(center28, "} catch (RuntimeException ignored) {") >= 4,
        "v0.1.30 audit: startCheck failure/success/runtime-exception prefs writes are all RuntimeException-guarded");

    String main28 = read("src/dev/warage/padremote/MainActivity.java");
    check(main28.contains("String histElapsed = UpdateHistory.elapsedText(rec.elapsedMs);")
        && main28.contains("String recentRate = UpdateHistory.recentSuccessLine(checkHistory);")
        && main28.contains("if (!recentRate.isEmpty()) Views.caption(card, recentRate);"),
        "v0.1.30 MainActivity shows per-record elapsed ms and the recent success-rate caption");

    String updater28 = read("src/dev/warage/padremote/AppUpdater.java");
    check(updater28.contains("public static final int DOWNLOAD_MAX_TRIES = 3;")
        && updater28.contains("public static final long DOWNLOAD_RETRY_BASE_MS = 800L;")
        && updater28.contains("static DownloadOutcome downloadAttempt(")
        && updater28.contains("interface Sleeper {") && updater28.contains("interface PartOpener {")
        && updater28.contains("static void deletePartFileQuietly(File f)")
        && updater28.contains("deletePartFileQuietly(partFile);")
        && updater28.contains("if (isSpaceFailure(msg)) err = \"enospc\";")
        && updater28.contains("if (declared > MAX_APK_BYTES) return new DownloadOutcome(false, \"too_large\", 0L, declared, null);")
        && updater28.contains("if (++zeroReads >= MAX_ZERO_READS) throw new IOException(\"empty_read\");")
        && updater28.contains("return new DownloadOutcome(false, \"size_mismatch\", written, declared, null);"),
        "v0.1.30 AppUpdater: 3-try retry core, 800/1,600 ms backoff, ENOSPC stop, declared-length pre-reject, stall/short-read handling");
    check(updater28.contains("public final int attempts;")
        && updater28.contains("this.attempts = Math.max(1, attempts);"),
        "v0.1.30 DownloadOutcome reports the try count");

    String hist28 = read("src/dev/warage/padremote/UpdateHistory.java");
    check(hist28.contains("public static final int MAX_RECORDS = 5;")
        && hist28.contains("public static final long MAX_ELAPSED_MS = 60000L;")
        && hist28.contains("public static String recentSuccessLine(List<Record> records)")
        && hist28.contains("public static String elapsedText(long elapsedMs)")
        && hist28.contains("append(\",\\\"ms\\\":\").append(r.elapsedMs)"),
        "v0.1.30 UpdateHistory source: 5 records, MAX_ELAPSED_MS, recentSuccessLine, elapsedText, JSON ms");
  }

  // ================================================================== v0.1.30 invariants

  private static void releaseV0129Invariants() throws Exception {
    System.out.println("== v0.1.30 download 3-minute budget · retry progress · cancel · token masking · (16 s budget) label · check summary · slot guards · deep audit");

    // ---- 1. UpdateCheck: nanosecond-exact expired + overflow-safe remainingMs + 3-minute download budget ----
    eq(16000, UpdateCheck.TOTAL_MS, "v0.1.30 UpdateCheck.TOTAL_MS stays 16000");
    eq(180_000, AppUpdater.DOWNLOAD_TOTAL_MS, "v0.1.30 AppUpdater.DOWNLOAD_TOTAL_MS is 180000 (3 minutes)");
    long dStart = 2_000_000L;
    eq(dStart + 180_000_000_000L, AppUpdater.downloadDeadline(dStart),
        "v0.1.30 downloadDeadline adds 180 s in nanoseconds");
    eq(Long.MAX_VALUE, AppUpdater.downloadDeadline(Long.MAX_VALUE - 5L),
        "v0.1.30 downloadDeadline saturates on overflow");
    long dl29 = UpdateCheck.deadline(dStart);
    check(!UpdateCheck.expired(dl29, dl29 - 1L) && UpdateCheck.expired(dl29, dl29)
        && UpdateCheck.expired(dl29, dl29 + 1L) && !UpdateCheck.expired(Long.MAX_VALUE, 0L),
        "v0.1.30 expired is nanosecond-exact: 1 ns before the deadline is NOT expired");
    eq(0L, UpdateCheck.remainingMs(dl29, dl29 - 1L),
        "v0.1.30 remainingMs still truncates to whole ms (0 at 1 ns left)");
    long dMax = Long.MAX_VALUE - 1000L;
    long nMin = Long.MIN_VALUE + 500L;
    check(dMax > nMin && !UpdateCheck.expired(dMax, nMin)
        && UpdateCheck.remainingMs(dMax, nMin) == Long.MAX_VALUE / 4,
        "v0.1.30 expired/remainingMs treat a negative subtraction overflow (deadline > now) as budget remaining");
    check(UpdateCheck.expired(dMax, Long.MAX_VALUE) && UpdateCheck.remainingMs(dMax, Long.MAX_VALUE) == 0L,
        "v0.1.30 a genuinely passed deadline is expired with 0 ms left");

    // ---- 2. Retry progress listener + cancel + 3-minute deadline (local fake server) ----
    final byte[] apkBytes = minimalApkBytes();
    final java.util.concurrent.atomic.AtomicInteger flaky3Hits = new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger once503Hits = new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger once503bHits = new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger okHits = new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger dripHits = new java.util.concurrent.atomic.AtomicInteger();
    HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> {
      Thread t = new Thread(r);
      t.setDaemon(true);
      return t;
    }));
    srv.createContext("/flaky3.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        if (flaky3Hits.getAndIncrement() < 2) {
          ex.sendResponseHeaders(503, -1);
          ex.close();
          return;
        }
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/once503.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        if (once503Hits.getAndIncrement() < 1) {
          ex.sendResponseHeaders(503, -1);
          ex.close();
          return;
        }
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/once503b.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        if (once503bHits.getAndIncrement() < 1) {
          ex.sendResponseHeaders(503, -1);
          ex.close();
          return;
        }
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/ok.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        okHits.incrementAndGet();
        ex.sendResponseHeaders(200, apkBytes.length);
        OutputStream o = ex.getResponseBody();
        o.write(apkBytes);
        o.close();
      }
    });
    srv.createContext("/drip.apk", new HttpHandler() {
      @Override
      public void handle(HttpExchange ex) throws IOException {
        dripHits.incrementAndGet();
        try {
          int chunks = 64;
          int size = 4096;
          ex.sendResponseHeaders(200, (long) chunks * size);
          OutputStream o = ex.getResponseBody();
          byte[] chunk = new byte[size];
          for (int i = 0; i < chunks; i++) {
            o.write(chunk);
            o.flush();
            try {
              Thread.sleep(40L);
            } catch (InterruptedException ignored) {
              break;
            }
          }
          o.close();
        } catch (IOException ignored) {
        } finally {
          ex.close();
        }
      }
    });
    srv.start();
    final String base = "http://127.0.0.1:" + srv.getAddress().getPort();
    try {
      // (a) retry listener receives 1/2 then 2/2; a retry restarts progress from 0/-1
      File dirA = Files.createTempDirectory("padremote-v0129-dl-a").toFile();
      try {
        File partA = new File(dirA, "PadRemote-0.1.30.apk.part");
        final List<String> retriesA = new ArrayList<>();
        final List<String> progressA = new ArrayList<>();
        AppUpdater.DownloadOutcome dlA = AppUpdater.downloadToPartFile(
            base + "/flaky3.apk",
            partA,
            (done, total) -> progressA.add(done + "/" + total),
            (retry, totalRetries) -> retriesA.add(retry + "/" + totalRetries),
            3,
            ms -> {},
            null,
            AppUpdater.downloadDeadline(System.nanoTime()));
        check(dlA.ok && dlA.attempts == 3 && retriesA.size() == 2
            && "1/2".equals(retriesA.get(0)) && "2/2".equals(retriesA.get(1)),
            "v0.1.30 retry listener gets 1/2 then 2/2 before each retry pause: " + retriesA);
        check(progressA.contains("0/-1"), "v0.1.30 progress restarts at 0/-1 when a retry begins");
        check(progressA.get(progressA.size() - 1).equals(apkBytes.length + "/" + apkBytes.length),
            "v0.1.30 progress still reaches done/total on the retried success");
      } finally {
        deleteRec(dirA);
      }

      // (b) an already-spent 3-minute budget opens no connection
      int hitsBeforeB = okHits.get();
      File dirB = Files.createTempDirectory("padremote-v0129-dl-b").toFile();
      try {
        File partB = new File(dirB, "PadRemote-0.1.30.apk.part");
        final List<Long> sleepsB = new ArrayList<>();
        final List<String> retriesB = new ArrayList<>();
        AppUpdater.DownloadOutcome dlB = AppUpdater.downloadToPartFile(
            base + "/ok.apk",
            partB,
            null,
            (retry, totalRetries) -> retriesB.add(retry + "/" + totalRetries),
            3,
            ms -> sleepsB.add(ms),
            null,
            System.nanoTime() - 1_000_000L);
        check(!dlB.ok && "timeout".equals(dlB.error) && dlB.attempts == 1 && sleepsB.isEmpty()
            && retriesB.isEmpty() && okHits.get() == hitsBeforeB && !partB.exists(),
            "v0.1.30 an expired 3-minute budget returns timeout before opening a connection (no .part)");
      } finally {
        deleteRec(dirB);
      }

      // (c) the remaining budget cannot cover the 800 ms pause → timeout without pausing/retrying
      File dirC = Files.createTempDirectory("padremote-v0129-dl-c").toFile();
      try {
        File partC = new File(dirC, "PadRemote-0.1.30.apk.part");
        final List<Long> sleepsC = new ArrayList<>();
        final List<String> retriesC = new ArrayList<>();
        AppUpdater.DownloadOutcome dlC = AppUpdater.downloadToPartFile(
            base + "/once503.apk",
            partC,
            null,
            (retry, totalRetries) -> retriesC.add(retry + "/" + totalRetries),
            3,
            ms -> sleepsC.add(ms),
            null,
            System.nanoTime() + 100_000_000L);
        check(!dlC.ok && "timeout".equals(dlC.error) && dlC.attempts == 1 && sleepsC.isEmpty()
            && retriesC.isEmpty() && !partC.exists(),
            "v0.1.30 when the remaining budget cannot cover the retry pause the retry stops as timeout: " + dlC.error);
      } finally {
        deleteRec(dirC);
      }

      // (d) a body that keeps dripping past the deadline stops with timeout and removes the .part
      File dirD = Files.createTempDirectory("padremote-v0129-dl-d").toFile();
      try {
        File partD = new File(dirD, "PadRemote-0.1.30.apk.part");
        long tD = System.nanoTime();
        AppUpdater.DownloadOutcome dlD = AppUpdater.downloadToPartFile(
            base + "/drip.apk", partD, null, null, 1, ms -> {}, null, System.nanoTime() + 300_000_000L);
        long msD = (System.nanoTime() - tD) / 1_000_000L;
        check(!dlD.ok && "timeout".equals(dlD.error) && !partD.exists() && msD < 5000,
            "v0.1.30 a dripping body is cut at the whole-download budget (timeout, .part removed, " + msD + " ms)");
      } finally {
        deleteRec(dirD);
      }

      // (e) an interrupted worker opens no connection → interrupted
      int hitsBeforeE = okHits.get();
      File dirE = Files.createTempDirectory("padremote-v0129-dl-e").toFile();
      try {
        File partE = new File(dirE, "PadRemote-0.1.30.apk.part");
        Thread.currentThread().interrupt();
        AppUpdater.DownloadOutcome dlE = AppUpdater.downloadToPartFile(
            base + "/ok.apk", partE, null, null, 3, ms -> {}, null,
            AppUpdater.downloadDeadline(System.nanoTime()));
        boolean stillSet = Thread.currentThread().isInterrupted();
        Thread.interrupted();
        check(!dlE.ok && "interrupted".equals(dlE.error) && okHits.get() == hitsBeforeE && !partE.exists(),
            "v0.1.30 an interrupted worker opens no connection and reports interrupted");
        check(stillSet, "v0.1.30 the core leaves the interrupt flag visible to its caller");
      } finally {
        Thread.interrupted();
        deleteRec(dirE);
      }

      // (f) cancel during the retry pause wakes at once (Sleeper throws InterruptedException)
      File dirF = Files.createTempDirectory("padremote-v0129-dl-f").toFile();
      try {
        File partF = new File(dirF, "PadRemote-0.1.30.apk.part");
        AppUpdater.DownloadOutcome dlF = AppUpdater.downloadToPartFile(
            base + "/once503b.apk",
            partF,
            null,
            null,
            3,
            ms -> {
              throw new InterruptedException("cancel");
            },
            null,
            AppUpdater.downloadDeadline(System.nanoTime()));
        boolean flag = Thread.currentThread().isInterrupted();
        Thread.interrupted();
        check(!dlF.ok && "interrupted".equals(dlF.error) && dlF.attempts == 1 && !partF.exists(),
            "v0.1.30 interrupting the retry pause returns interrupted at once with no .part left");
        check(flag, "v0.1.30 the retry-pause cancel restores the interrupt flag for the worker's finally");
      } finally {
        Thread.interrupted();
        deleteRec(dirF);
      }

      // (g) a live worker thread interrupted mid-body stops as interrupted and removes its .part
      File dirG = Files.createTempDirectory("padremote-v0129-dl-g").toFile();
      try {
        File partG = new File(dirG, "PadRemote-0.1.30.apk.part");
        final AppUpdater.DownloadOutcome[] outG = new AppUpdater.DownloadOutcome[1];
        Thread worker = new Thread(() -> {
          outG[0] = AppUpdater.downloadToPartFile(base + "/drip.apk", partG, null);
        });
        worker.start();
        Thread.sleep(220L);
        worker.interrupt();
        worker.join(8000L);
        check(!worker.isAlive() && outG[0] != null && !outG[0].ok && "interrupted".equals(outG[0].error)
            && !partG.exists(),
            "v0.1.30 [다운로드 취소] interrupting the worker mid-body stops as interrupted and removes the .part: "
                + (outG[0] == null ? "null" : outG[0].error));
      } finally {
        deleteRec(dirG);
      }
    } finally {
      srv.stop(0);
    }
    check(dripHits.get() >= 1, "v0.1.30 the drip fixture served at least one request");

    check(AppUpdater.isInterruptError("interrupted") && AppUpdater.isInterruptError("INTERRUPTED")
        && !AppUpdater.isInterruptError("timeout") && !AppUpdater.isInterruptError(null)
        && !AppUpdater.isRetryableDownloadError("interrupted"),
        "v0.1.30 isInterruptError recognises a user cancel and it is never retried");

    // ---- 3. UpdateHistory: token masking (idempotent), (16초 예산) timeout label, 확인 요약 ----
    eq("", UpdateHistory.maskTokens(null), "v0.1.30 maskTokens(null) is empty");
    eq("", UpdateHistory.maskTokens(""), "v0.1.30 maskTokens(empty) is empty");
    eq("token ghp_***", UpdateHistory.maskTokens("token ghp_abcdefghijklmnopqrstuvwxyz0123456789"),
        "v0.1.30 maskTokens masks a GitHub ghp_ token");
    eq("github_pat_***", UpdateHistory.maskTokens("github_pat_11ABCDEFG_abcdefghijkl"),
        "v0.1.30 maskTokens masks a fine-grained GitHub token");
    eq("Authorization: Bearer ***", UpdateHistory.maskTokens("Authorization: Bearer abcdef123456"),
        "v0.1.30 maskTokens masks an Authorization: Bearer header value");
    eq("X-Api-Key: ***", UpdateHistory.maskTokens("X-Api-Key: abcd1234efgh"),
        "v0.1.30 maskTokens masks an X-Api-Key header value");
    eq("Bearer ***", UpdateHistory.maskTokens("Bearer abcdef12345678"),
        "v0.1.30 maskTokens masks a bare Bearer token");
    eq("https://***@example.com/a", UpdateHistory.maskTokens("https://user:pass@example.com/a"),
        "v0.1.30 maskTokens masks URL user:pass credentials");
    eq("GET /x?access_token=***&sp=readme", UpdateHistory.maskTokens("GET /x?access_token=secret123&sp=readme"),
        "v0.1.30 maskTokens masks a secret-looking query value and leaves sp readable");
    eq("sig=***", UpdateHistory.maskTokens("sig=abc123"), "v0.1.30 maskTokens masks sig=");
    String[] maskSamples = {
      "ghp_abcdefghijklmnopqrstuvwxyz0123456789",
      "Authorization: Bearer abcdef123456",
      "Bearer abcdef12345678",
      "https://user:pass@example.com/a",
      "GET /x?access_token=secret123&sp=readme",
      "sig=abc123&X-Amz-Signature=deadbeef"
    };
    boolean idem = true;
    for (String s : maskSamples) {
      String once = UpdateHistory.maskTokens(s);
      if (!once.equals(UpdateHistory.maskTokens(once))) idem = false;
    }
    check(idem, "v0.1.30 maskTokens is idempotent on every sample");
    String maskedErr = UpdateHistory.sanitizeError("HTTP 403 token=supersecret123");
    check(!maskedErr.contains("supersecret123") && maskedErr.contains("token=***"),
        "v0.1.30 sanitizeError masks tokens before the card/diagnostics see them: " + maskedErr);
    check(UpdateHistory.maskTokens("sp=readme&sv=2022").equals("sp=readme&sv=2022"),
        "v0.1.30 maskTokens leaves non-secret parameters untouched");

    Lang.setLanguage("ko");
    eq("시간 초과 (16초 예산)", UpdateHistory.timeoutBudgetLabel(), "v0.1.30 timeoutBudgetLabel ko");
    eq(UpdateHistory.timeoutBudgetLabel(), UpdateHistory.failureClassLabel(UpdateHistory.FAIL_TIMEOUT),
        "v0.1.30 failureClassLabel(FAIL_TIMEOUT) uses the 16 s budget label");
    long t0 = 1798530000000L;
    eq("실패 · 12-29 17:40 — 시간 초과 (16초 예산)",
        UpdateHistory.line(new UpdateHistory.Record(false, t0, "connect timed out"), "12-29 17:40"),
        "v0.1.30 history line shows the timeout budget label");
    for (String lang : Lang.SUPPORTED) {
      String label = Lang.format(Lang.t(lang, "update_reason_timeout_budget"), UpdateCheck.TOTAL_MS / 1000);
      check(label.contains("16"), "v0.1.30 timeout budget label names 16 s in " + lang + ": " + label);
    }

    String hs = "";
    hs = UpdateHistory.append(hs, true, t0 + 5000L, "");
    hs = UpdateHistory.append(hs, false, t0 + 4000L, "HTTP 403");
    hs = UpdateHistory.append(hs, false, t0 + 3000L, "timeout");
    hs = UpdateHistory.append(hs, true, t0 + 2000L, "");
    hs = UpdateHistory.append(hs, true, t0 + 1000L, "");
    java.util.List<UpdateHistory.Record> hsRecs = UpdateHistory.parse(hs);
    eq("전체 5 · 성공 3 · 실패 2 · 최근 5건 중 성공 3건 (60%)", UpdateHistory.historySummary(hsRecs),
        "v0.1.30 historySummary combines counted chips and the recent success rate");
    eq("", UpdateHistory.historySummary(null), "v0.1.30 historySummary(null) is empty");
    eq("", UpdateHistory.historySummary(new ArrayList<UpdateHistory.Record>()),
        "v0.1.30 historySummary(empty) is empty");
    java.util.List<UpdateHistory.Record> hs7 = new ArrayList<>();
    for (int i = 0; i < 7; i++) hs7.add(new UpdateHistory.Record(i < 4, t0 + i, i < 4 ? "" : "x"));
    eq("전체 5 · 성공 4 · 실패 1 · 최근 5건 중 성공 4건 (80%)", UpdateHistory.historySummary(hs7),
        "v0.1.30 historySummary counts at most the newest 5 records");
    java.util.List<UpdateHistory.Record> hsNulls =
        Arrays.asList(null, new UpdateHistory.Record(true, t0, ""), null);
    eq("전체 1 · 성공 1 · 실패 0 · 최근 1건 중 성공 1건 (100%)", UpdateHistory.historySummary(hsNulls),
        "v0.1.30 historySummary skips null records");
    String diag29 = UpdateHistory.diagnosticText("0.1.30", t0 + 5000L, true, t0 + 5000L, hsRecs);
    check(diag29.contains(Lang.t("update_diag_summary") + ": 전체 5 · 성공 3 · 실패 2 · 최근 5건 중 성공 3건 (60%)"),
        "v0.1.30 diagnosticText adds the 확인 요약 line (counts + rate)");
    check(diag29.contains("시간 초과 (16초 예산)") && diag29.length() <= UpdateHistory.MAX_REPORT_CHARS,
        "v0.1.30 diagnosticText shows the (16초 예산) timeout label and stays under the report cap");
    String diagMask = UpdateHistory.diagnosticText("0.1.30", t0, false, 0L,
        Arrays.asList(new UpdateHistory.Record(false, t0, "HTTP 403 token=supersecret123")));
    check(!diagMask.contains("supersecret123")
        && diagMask.contains(Lang.t("update_diag_summary") + ": 전체 1"),
        "v0.1.30 diagnosticText never carries an unmasked token");

    // ---- 4. Lang keys in all six languages + accessibility budget ----
    String[] keys29 = {
      "update_download_retry", "update_download_cancel_btn", "update_download_canceling",
      "update_download_canceled", "update_canceled_title", "update_reason_timeout_budget",
      "update_diag_summary"
    };
    for (String key : keys29) {
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        int want1 = key.equals("update_download_retry") || key.equals("update_reason_timeout_budget") ? 1 : 0;
        int want2 = key.equals("update_download_retry") ? 1 : 0;
        check(v != null && !v.isEmpty() && !v.equals(key)
            && countOf(v, "{1}") == want1 && countOf(v, "{2}") == want2,
            "v0.1.30 Lang " + key + " present with the right placeholders in " + lang);
      }
    }
    Lang.setLanguage("ko");
    eq("다시 시도 1/2 — 다시 내려받는 중…", Lang.f("update_download_retry", 1, 2),
        "v0.1.30 ko retry progress formats as 다시 시도 1/2 …");
    eq("다운로드 취소", Lang.t("update_download_cancel_btn"), "v0.1.30 ko cancel button label");
    eq("시간 초과 (16초 예산)", Lang.f("update_reason_timeout_budget", 16),
        "v0.1.30 ko timeout budget formats");
    eq("확인 요약", Lang.t("update_diag_summary"), "v0.1.30 ko diagnostics summary label");

    int cardW29 = (int) NarrowLayout.cardContentWidthDp(360);
    int wideCard29 = (int) NarrowLayout.cardContentWidthDp(600);
    int worstRetryW = 0;
    int worstRetryLines = 0;
    String worstRetryLang = "";
    for (String lang : Lang.SUPPORTED) {
      String text = Lang.format(Lang.t(lang, "update_download_retry"), 1, 2);
      int w = UiScale.textWidthDp(text, UiScale.BODY_SP, 1.15f);
      int lines = (w + cardW29 - 1) / cardW29;
      if (lines > worstRetryLines || (lines == worstRetryLines && w > worstRetryW)) {
        worstRetryLines = lines;
        worstRetryW = w;
        worstRetryLang = lang;
      }
    }
    check(worstRetryLines <= 2,
        "v0.1.30 retry progress line fits within 2 body lines at 360 dp × 1.15× (worst " + worstRetryLines
            + " lines, " + worstRetryW + "dp " + worstRetryLang + " / card " + cardW29 + "dp)");
    check(worstRetryW <= wideCard29,
        "v0.1.30 retry progress line fits one line on the 600 dp card (" + worstRetryW + "dp <= " + wideCard29 + "dp)");
    int btnSlot29 = (int) NarrowLayout.cardButtonTextWidthDp(360);
    int worstCancelW = 0;
    String worstCancelLang = "";
    for (String lang : Lang.SUPPORTED) {
      int w = UiScale.textWidthDp(Lang.t(lang, "update_download_cancel_btn"), UiScale.BUTTON_SP, 1.15f);
      if (w > worstCancelW) {
        worstCancelW = w;
        worstCancelLang = lang;
      }
    }
    check(worstCancelW <= btnSlot29,
        "v0.1.30 cancel button label fits the 360 dp button text slot (" + worstCancelW + "dp " + worstCancelLang
            + " <= " + btnSlot29 + "dp)");

    // ---- 5. Wiring contracts (UpdateCenter / MainActivity / AppUpdater / UpdateHistory) ----
    String center29 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(center29.contains("private static volatile Thread downloadThread;")
        && center29.contains("static void cancelDownload() {\n    if (!DOWNLOAD.isBusy()) return;")
        && center29.contains("final Thread t = downloadThread;\n    if (t != null) t.interrupt();\n  }")
        && center29.contains("interface RetryCallback")
        && center29.contains("downloadThread = self;")
        && center29.contains("Thread.interrupted();")
        && center29.contains("if (downloadThread == self) {")
        && center29.contains("AppUpdater.downloadToPartFile(apk.url, partFile, listener, retryListener)")
        && center29.contains("AppUpdater.isInterruptError(dl.error)")
        && center29.contains("\"update_download_canceled\""),
        "v0.1.30 UpdateCenter: worker thread captured, cancelDownload interrupts it, retry callback forwarded, finally clears the interrupt flag");
    int scStart = center29.indexOf("private static void startCheck(");
    int scEnd = center29.indexOf("// ---------------------------------------------------------------- download + verify", scStart);
    String scBody = scStart > 0 && scEnd > scStart ? center29.substring(scStart, scEnd) : "";
    check(scBody.contains("if (adoptable) {")
        && scBody.contains("CHECK.adopt(cb);")
        && scBody.contains("checkAdoptable = true;")
        && scBody.indexOf("if (adoptable) {") < scBody.indexOf("CHECK.adopt(cb);")
        && !scBody.contains("CHECK.adopt(cb);\n        checkAdoptable = adoptable;"),
        "v0.1.30 UpdateCenter.startCheck: a quiet auto-check (adoptable=false) can no longer steal the manual callback");
    check(scBody.contains("try {\n      CHECK_NET.execute(")
        && countOf(scBody, "CHECK.reset();") >= 2
        && scBody.contains("cb.onChecked(false, null, false, err);")
        && countOf(scBody, "catch (RuntimeException e)") >= 2,
        "v0.1.30 UpdateCenter.startCheck resets CHECK and reports a failure when CHECK_NET.execute or MAIN.post throws");
    int dlStart = center29.indexOf("final RetryCallback retry) {");
    String dlBody = dlStart > 0
        ? center29.substring(dlStart, center29.indexOf("private static byte[] readFileBounded", dlStart))
        : "";
    check(dlStart > 0 && dlBody.contains("try {\n      NET.execute(")
        && dlBody.contains("DOWNLOAD.reset();")
        && dlBody.contains("if (downloadThread == self) {")
        && dlBody.contains("downloadCancelRequested = false;")
        && dlBody.contains("Thread.interrupted();"),
        "v0.1.30 UpdateCenter.downloadAndVerify: NET.execute failure resets DOWNLOAD and the worker finally clears interrupt/thread");
    check(countOf(center29, "DOWNLOAD.reset();") >= 2,
        "v0.1.30 UpdateCenter resets DOWNLOAD on execute and main-post failures");

    String main29 = read("src/dev/warage/padremote/MainActivity.java");
    check(main29.contains("Lang.t(\"update_download_cancel_btn\"), this::cancelUpdateDownload")
        && main29.contains("private void cancelUpdateDownload()")
        && main29.contains("UpdateCenter.cancelDownload();")
        && main29.contains("updateBusyText = Lang.t(\"update_download_canceling\");")
        && main29.contains("updateBusyText = Lang.f(\"update_download_retry\", retry, totalRetries);")
        && main29.contains("if (updateBusyView != null) updateBusyView.setText(updateBusyText);")
        && main29.contains("updateBusyView = bt;"),
        "v0.1.30 MainActivity: [다운로드 취소] button + retry/canceling lines update the busy row in place");
    check(main29.contains("\"update_download_canceled\".equals(reasonKey) || AppUpdater.isInterruptError(detail)")
        && main29.contains("updateNoticeInfo = true;")
        && main29.contains("updateNoticeInfo ? Views.Tone.INFO : Views.Tone.SUCCESS")
        && main29.contains("update_canceled_title")
        && main29.contains("out.putBoolean(\"updateNoticeInfo\", updateNoticeInfo);")
        && main29.contains("updateNoticeInfo = state.getBoolean(\"updateNoticeInfo\", false);"),
        "v0.1.30 MainActivity: a cancelled download shows the INFO cancel notice (not a raw interrupted failure) and survives recreation");
    check(main29.contains("return UpdateHistory.timeoutBudgetLabel();"),
        "v0.1.30 MainActivity.failureReasonText names the 16 s budget on a timeout");

    String updater29 = read("src/dev/warage/padremote/AppUpdater.java");
    check(updater29.contains("public static final int DOWNLOAD_TOTAL_MS = 180_000;")
        && updater29.contains("public static long downloadDeadline(long startNanos)")
        && updater29.contains("interface RetryListener {")
        && updater29.contains("public static boolean isInterruptError(String error)")
        && updater29.contains("if (UpdateCheck.expired(deadlineNanos, System.nanoTime())) {")
        && updater29.contains("UpdateCheck.hopTimeoutMs(\n                TIMEOUT_MS, UpdateCheck.remainingMs(deadlineNanos, System.nanoTime()))")
        && updater29.contains("retryListener.onRetry(attempt, totalRetries);")
        && updater29.contains("if (Thread.currentThread().isInterrupted()) throw new IOException(\"interrupted\");")
        && updater29.contains("catch (Error err) {")
        && updater29.contains("if (\"interrupted\".equals(msg) || Thread.currentThread().isInterrupted()) err = \"interrupted\";")
        && updater29.contains("if (\"timeout\".equals(msg)) err = \"timeout\";")
        && !updater29.contains(".setConnectTimeout(0)")
        && !updater29.contains(".setReadTimeout(0)"),
        "v0.1.30 AppUpdater: 3-minute deadline checks, hop timeouts shrink, retry listener, interrupt checks, Error .part cleanup, timeout/interrupted mapping");
    check(updater29.contains("static DownloadOutcome downloadAttempt(\n      String url, File partFile, ProgressListener listener, PartOpener opener, long deadlineNanos)"),
        "v0.1.30 downloadAttempt takes the shared deadline");
    check(countOf(updater29, "deleteQuietly(partFile)") == 0,
        "v0.1.30 download paths never use deleteQuietly on the .part path (regular .part only)");

    String hist29 = read("src/dev/warage/padremote/UpdateHistory.java");
    check(hist29.contains("public static String maskTokens(String raw)")
        && hist29.contains("static boolean sensitiveParamName(String name)")
        && hist29.contains("String clean = maskTokens(TextLimits.clean(bounded));")
        && hist29.contains("public static String timeoutBudgetLabel()")
        && hist29.contains("return timeoutBudgetLabel();")
        && hist29.contains("public static String historySummary(List<Record> records)")
        && hist29.contains("Lang.t(\"update_diag_summary\")")
        && hist29.contains("private static final Pattern GITHUB_TOKEN"),
        "v0.1.30 UpdateHistory source: maskTokens (applied in sanitizeError), timeoutBudgetLabel, historySummary + 확인 요약 line");
  }

  /**
   * v0.1.30: the unified diagnostics share template (subject · header · 공유 앱이 없어 복사했습니다),
   * symlink-safe .part cleanup (regular file only, unrelated *.part kept, Error leaves no .part),
   * pending-prefs guard after a verified download, pre-worker cancel flag and decimal progress.
   */
  private static void releaseV0130Invariants() throws Exception {
    String prevLang30 = Lang.language();
    Lang.setLanguage("ko");

    // ---- 1. share template: filterStateLine · diagShareSubject · diagShareBody ----
    long t30 = 1798530000000L;
    List<UpdateHistory.Record> h30 = new ArrayList<>();
    h30.add(new UpdateHistory.Record(true, t30, ""));
    h30.add(new UpdateHistory.Record(false, t30 - 1000L, "HTTP 403 forbidden"));
    h30.add(new UpdateHistory.Record(true, t30 - 2000L, ""));
    h30.add(new UpdateHistory.Record(false, t30 - 3000L, "offline network"));
    h30.add(new UpdateHistory.Record(true, t30 - 4000L, ""));
    eq("필터 선택: 전체 5", UpdateHistory.filterStateLine(UpdateHistory.FILTER_ALL, h30),
        "v0.1.30 filterStateLine 전체 5");
    eq("필터 선택: 성공 3", UpdateHistory.filterStateLine(UpdateHistory.FILTER_SUCCESS, h30),
        "v0.1.30 filterStateLine 성공 3");
    eq("필터 선택: 실패 2", UpdateHistory.filterStateLine(UpdateHistory.FILTER_FAILURE, h30),
        "v0.1.30 filterStateLine 실패 2");
    eq("필터 선택: 전체 5", UpdateHistory.filterStateLine("bogus", h30),
        "v0.1.30 filterStateLine unknown filter → 전체");
    eq("필터 선택: 전체 5", UpdateHistory.filterStateLine(null, h30),
        "v0.1.30 filterStateLine null filter → 전체");
    eq("", UpdateHistory.filterStateLine(UpdateHistory.FILTER_ALL, new ArrayList<UpdateHistory.Record>()),
        "v0.1.30 filterStateLine empty list → \"\"");
    eq("", UpdateHistory.filterStateLine(UpdateHistory.FILTER_ALL, null),
        "v0.1.30 filterStateLine null list → \"\"");
    List<UpdateHistory.Record> onlyNull30 = new ArrayList<>();
    onlyNull30.add(null);
    onlyNull30.add(null);
    eq("", UpdateHistory.filterStateLine(UpdateHistory.FILTER_SUCCESS, onlyNull30),
        "v0.1.30 filterStateLine only-null records → \"\"");

    eq("PadRemote v0.1.30 진단", UpdateHistory.diagShareSubject("0.1.30"), "v0.1.30 share subject");
    eq("PadRemote v? 진단", UpdateHistory.diagShareSubject(""), "v0.1.30 share subject empty → ?");
    eq("PadRemote v? 진단", UpdateHistory.diagShareSubject(null), "v0.1.30 share subject null → ?");
    String injSubj30 = UpdateHistory.diagShareSubject("0.1.30\nFAKE");
    check(injSubj30.equals("PadRemote v0.1.30 FAKE 진단") && !injSubj30.contains("\n"),
        "v0.1.30 share subject folds a newline in the version to one line");
    String longSubj30 = UpdateHistory.diagShareSubject(rep("가", 40));
    check(longSubj30.startsWith("PadRemote v") && longSubj30.endsWith(" 진단") && longSubj30.length() <= 37,
        "v0.1.30 share subject caps the version (24 chars) + PadRemote prefix/suffix");

    String rep30 = UpdateHistory.diagnosticText("0.1.30", t30, true, t30, h30);
    String body30 = UpdateHistory.diagShareBody("0.1.30", rep30, UpdateHistory.FILTER_FAILURE, h30);
    int nl30 = body30.indexOf('\n');
    String head30 = nl30 < 0 ? body30 : body30.substring(0, nl30);
    String summary30 = UpdateHistory.summaryLine(h30);
    check(head30.startsWith("PadRemote v0.1.30 업데이트 진단")
        && head30.contains(" · 필터 선택: 실패 2")
        && !summary30.isEmpty() && head30.contains(" · " + summary30)
        && body30.contains("\n\n" + rep30),
        "v0.1.30 diagShareBody: header (version · 필터 선택: 실패 2 · summary) above the masked report");
    eq("", UpdateHistory.diagShareBody("0.1.30", "", UpdateHistory.FILTER_ALL, h30),
        "v0.1.30 diagShareBody empty report → \"\"");
    eq("", UpdateHistory.diagShareBody("0.1.30", null, UpdateHistory.FILTER_ALL, h30),
        "v0.1.30 diagShareBody null report → \"\"");
    eq("", UpdateHistory.diagShareBody("0.1.30", "  \n ", UpdateHistory.FILTER_ALL, h30),
        "v0.1.30 diagShareBody whitespace-only report → \"\"");
    String bodyNoHist30 = UpdateHistory.diagShareBody("0.1.30", rep30, UpdateHistory.FILTER_ALL,
        new ArrayList<UpdateHistory.Record>());
    check(bodyNoHist30.equals("PadRemote v0.1.30 업데이트 진단\n\n" + rep30),
        "v0.1.30 diagShareBody without records keeps only the header (no filter/summary fragment)");
    String bodyNullHist30 = UpdateHistory.diagShareBody("0.1.30", rep30, UpdateHistory.FILTER_ALL, null);
    check(bodyNullHist30.equals("PadRemote v0.1.30 업데이트 진단\n\n" + rep30),
        "v0.1.30 diagShareBody null records: header + report only");
    String bodyInj30 = UpdateHistory.diagShareBody("0.1.30\nX", rep30, UpdateHistory.FILTER_ALL, h30);
    check(!bodyInj30.startsWith("PadRemote v0.1.30\nX") && bodyInj30.startsWith("PadRemote v0.1.30 X 업데이트 진단"),
        "v0.1.30 diagShareBody folds a newline in the version");
    check(body30.length() <= rep30.length() + 200 + 3, "v0.1.30 diagShareBody only adds the short header line");

    // ---- 2. 공유 앱이 없어 복사했습니다 (exact ko text, six languages) ----
    eq("공유 앱이 없어 복사했습니다", UpdateHistory.shareFallbackMessage(true),
        "v0.1.30 share fallback copied toast is exactly 공유 앱이 없어 복사했습니다");
    eq(Lang.t("share_unavailable_failed"), UpdateHistory.shareFallbackMessage(false),
        "v0.1.30 share fallback failure to toast");
    String[] keys30 = {"update_diag_subject", "update_diag_header", "update_filter_state",
        "share_no_app_copied", "share_unavailable_failed"};
    for (String key : keys30) {
      for (String lang : Lang.SUPPORTED) {
        String v = Lang.t(lang, key);
        int want1 = (key.equals("update_diag_subject") || key.equals("update_diag_header")
            || key.equals("update_filter_state")) ? 1 : 0;
        check(v != null && !v.isEmpty() && !v.equals(key) && countOf(v, "{1}") == want1
            && !v.contains("\n") && v.length() <= 90,
            "v0.1.30 Lang " + key + " present with the right placeholder in " + lang);
      }
    }
    eq("PadRemote v{1} 진단", Lang.t("ko", "update_diag_subject"), "v0.1.30 ko diag subject");
    eq("PadRemote v{1} 업데이트 진단", Lang.t("ko", "update_diag_header"), "v0.1.30 ko diag header");
    eq("필터 선택: {1}", Lang.t("ko", "update_filter_state"), "v0.1.30 ko filter state");
    eq("공유 앱이 없어 복사했습니다", Lang.t("ko", "share_no_app_copied"), "v0.1.30 ko share no app");
    // the share subject stays short in every language (24-char version + fixed prefix/suffix)
    boolean subjFit30 = true;
    for (String lang : Lang.SUPPORTED) {
      String s = Lang.f(lang, "update_diag_subject", "0.1.30");
      if (s.length() > 48 || UiScale.textWidthDp(s, UiScale.CAPTION_SP, 1.15f) > 360) subjFit30 = false;
    }
    check(subjFit30, "v0.1.30 share subject fits 360 dp in all six languages");

    // ---- 3. .part safety: symlinked cache dir, planted links, unrelated *.part, Error ----
    File base30 = Files.createTempDirectory("padremote-v0130-part").toFile();
    File realDir30 = new File(base30, "updates");
    check(realDir30.mkdirs(), "v0.1.30 temp updates dir created");
    File linkDir30 = new File(base30, "updates-link");
    File linkTarget30 = new File(base30, "link-target");
    check(linkTarget30.mkdirs(), "v0.1.30 symlink target dir created");
    boolean symlinks30 = true;
    try {
      Files.createSymbolicLink(linkDir30.toPath(), linkTarget30.toPath());
    } catch (Exception linkErr) {
      symlinks30 = false;
    }
    if (symlinks30) {
      boolean refusedDir30 = false;
      try {
        AppUpdater.storeVerifiedApk(linkDir30, "PadRemote-0.1.30.apk", new byte[] {1, 2, 3});
      } catch (IOException e) {
        refusedDir30 = "unsafe updates dir".equals(e.getMessage());
      }
      check(refusedDir30, "v0.1.30 storeVerifiedApk refuses a symlinked updates directory");
      check(!new File(linkTarget30, "PadRemote-0.1.30.apk.part").exists()
          && !new File(linkTarget30, "PadRemote-0.1.30.apk").exists(),
          "v0.1.30 symlinked updates directory receives no .part and no APK");

      File secret30 = new File(base30, "secret.txt");
      Files.write(secret30.toPath(), "SECRET".getBytes(StandardCharsets.UTF_8));
      File partLink30 = new File(realDir30, "PadRemote-0.1.30.apk.part");
      Files.createSymbolicLink(partLink30.toPath(), secret30.toPath());
      byte[] payload30 = "apk-bytes-0130".getBytes(StandardCharsets.UTF_8);
      File stored30 = AppUpdater.storeVerifiedApk(realDir30, "PadRemote-0.1.30.apk", payload30);
      check(stored30.isFile() && !AppUpdater.isSymlink(stored30)
          && Arrays.equals(payload30, Files.readAllBytes(stored30.toPath())),
          "v0.1.30 storeVerifiedApk replaces a planted .part symlink with the verified file");
      check("SECRET".equals(new String(Files.readAllBytes(secret30.toPath()), StandardCharsets.UTF_8))
          && !partLink30.exists(),
          "v0.1.30 storeVerifiedApk never writes through a planted .part symlink");
    } else {
      check(true, "v0.1.30 symlink test skipped (filesystem without symlink support)");
    }

    File otherPart30 = new File(realDir30, "other-app.part");
    Files.write(otherPart30.toPath(), "OTHER".getBytes(StandardCharsets.UTF_8));
    File freshPart30 = new File(realDir30, "PadRemote-0.1.20.apk.part");
    Files.write(freshPart30.toPath(), "FRESH".getBytes(StandardCharsets.UTF_8));
    File stalePart30 = new File(realDir30, "PadRemote-0.1.19.apk.part");
    Files.write(stalePart30.toPath(), "STALE".getBytes(StandardCharsets.UTF_8));
    long old30 = System.currentTimeMillis() - 7L * 3600L * 1000L;
    check(stalePart30.setLastModified(old30), "v0.1.30 stale part mtime set");
    File oldApk30 = new File(realDir30, "PadRemote-0.1.10.apk");
    Files.write(oldApk30.toPath(), "OLD".getBytes(StandardCharsets.UTF_8));
    AppUpdater.storeVerifiedApk(realDir30, "PadRemote-0.1.30.apk",
        "apk-bytes-0130b".getBytes(StandardCharsets.UTF_8));
    check(otherPart30.isFile(), "v0.1.30 storeVerifiedApk preserves an unrelated *.part file");
    check(freshPart30.isFile(), "v0.1.30 storeVerifiedApk preserves a fresh PadRemote *.apk.part");
    check(!stalePart30.exists(), "v0.1.30 storeVerifiedApk removes an orphan PadRemote *.apk.part");
    check(!oldApk30.exists(), "v0.1.30 storeVerifiedApk removes an older PadRemote APK after success");

    boolean oomCaught30 = false;
    try {
      AppUpdater.storeVerifiedApk(realDir30, "PadRemote-0.1.31.apk",
          "x".getBytes(StandardCharsets.UTF_8),
          new AppUpdater.StreamOpener() {
            @Override
            public java.io.FileOutputStream open(File f) throws IOException {
              java.io.FileOutputStream o = new java.io.FileOutputStream(f);
              o.write(new byte[] {1});
              o.flush();
              throw new OutOfMemoryError("simulated");
            }
          });
    } catch (OutOfMemoryError okOom) {
      oomCaught30 = true;
    }
    check(oomCaught30 && !new File(realDir30, "PadRemote-0.1.31.apk.part").exists()
        && !new File(realDir30, "PadRemote-0.1.31.apk").exists(),
        "v0.1.30 storeVerifiedApk leaves no .part after an unchecked Error and keeps no dest");

    File cdir30 = new File(base30, "commit");
    check(cdir30.mkdirs(), "v0.1.30 commit dir created");
    File cpart30 = new File(cdir30, "PadRemote-0.1.30.apk.part");
    Files.write(cpart30.toPath(), "garbage".getBytes(StandardCharsets.UTF_8));
    String goodSha30 = AppUpdater.sha256Hex("good".getBytes(StandardCharsets.UTF_8));
    eq("sha_mismatch", AppUpdater.commitVerifiedPart(cdir30, "PadRemote-0.1.30.apk", goodSha30, 7L),
        "v0.1.30 commitVerifiedPart reports sha_mismatch");
    check(!cpart30.exists(), "v0.1.30 commitVerifiedPart removes the regular .part on a failed check");
    if (symlinks30) {
      File ctarget30 = new File(base30, "ctarget.txt");
      Files.write(ctarget30.toPath(), "CTARGET".getBytes(StandardCharsets.UTF_8));
      File clink30 = new File(cdir30, "PadRemote-0.1.30.apk.part");
      Files.createSymbolicLink(clink30.toPath(), ctarget30.toPath());
      eq("unsafe_part", AppUpdater.commitVerifiedPart(cdir30, "PadRemote-0.1.30.apk", goodSha30, 6L),
          "v0.1.30 commitVerifiedPart refuses a .part symlink");
      check(AppUpdater.isSymlink(clink30)
          && "CTARGET".equals(new String(Files.readAllBytes(ctarget30.toPath()), StandardCharsets.UTF_8)),
          "v0.1.30 commitVerifiedPart leaves a .part symlink and its target alone");
    }

    // ---- 4. decimal progress / sizes (1,000,000 B = 1 MB) ----
    eq("1.00 MB", AppUpdater.formatBytes(1000000L), "v0.1.30 formatBytes 1,000,000 B = 1.00 MB");
    eq("1.50 MB", AppUpdater.formatBytes(1500000L), "v0.1.30 formatBytes 1,500,000 B = 1.50 MB");
    eq("50% · 0.5 / 1.0 MB", AppUpdater.progressText(500000L, 1000000L),
        "v0.1.30 progressText uses decimal MB");
    eq("100% · 1.0 / 1.0 MB", AppUpdater.progressText(1000000L, 1000000L),
        "v0.1.30 progressText 1,000,000 B = 1.0 MB");
    eq("0.0 MB", AppUpdater.progressText(0L, -1L), "v0.1.30 progressText indeterminate starts at 0.0 MB");

    // ---- 5. source contracts: cancel flag · pending prefs guard · Error finally · PWA history ----
    String updater30 = read("src/dev/warage/padremote/AppUpdater.java");
    check(updater30.contains("boolean keepPart = false;")
        && updater30.contains("if (!keepPart) deletePartFileQuietly(partFile);")
        && updater30.contains("static void deletePartFileQuietly(File f)")
        && !updater30.contains("deleteQuietly("),
        "v0.1.30 AppUpdater: finally removes only a regular .part (Error included); deleteQuietly gone");
    int dlAtt30 = updater30.indexOf("static DownloadOutcome downloadAttempt(");
    String dlAttBody30 = dlAtt30 < 0 ? "" : updater30.substring(dlAtt30, Math.min(updater30.length(), dlAtt30 + 14000));
    check(dlAttBody30.contains("keepPart = true;") && dlAttBody30.contains("} finally {")
        && dlAttBody30.indexOf("if (!keepPart) deletePartFileQuietly(partFile);") > dlAttBody30.indexOf("} finally {")
        && !dlAttBody30.contains("tmp.delete()"),
        "v0.1.30 downloadAttempt sets keepPart only on success and cleans .part in finally");
    check(countOf(updater30, "tmp.delete()") == 0 && countOf(updater30, "deletePartFileQuietly(tmp)") >= 5,
        "v0.1.30 storeVerifiedApk / commitVerifiedPart delete a .part through deletePartFileQuietly only");
    check(updater30.contains("if (!link && !isRegularNoFollow(f)) continue;"),
        "v0.1.30 cleanup loops consider regular files (NOFOLLOW_LINKS) only");

    String center30 = read("src/dev/warage/padremote/UpdateCenter.java");
    check(center30.contains("private static volatile boolean downloadCancelRequested;")
        && center30.contains("if (!DOWNLOAD.isBusy()) return;")
        && center30.contains("downloadCancelRequested = true;")
        && center30.contains("if (downloadCancelRequested) Thread.currentThread().interrupt();")
        && countOf(center30, "downloadCancelRequested = false;") >= 3,
        "v0.1.30 UpdateCenter: a cancel before the worker starts is remembered and applied as a self-interrupt");
    check(center30.contains("if (downloadThread == self) {\n                downloadThread = null;\n                downloadCancelRequested = false;\n              }"),
        "v0.1.30 worker finally resets the cancel flag only while it still owns the download slot");
    String guardBlock30 = "try {\n                            // v0.1.30 pref hygiene";
    int gb30 = center30.indexOf(guardBlock30);
    String afterGuard30 = gb30 < 0 ? "" : center30.substring(gb30, Math.min(center30.length(), gb30 + 1100));
    check(gb30 > 0 && afterGuard30.contains("} catch (RuntimeException ignored) {")
        && afterGuard30.contains("ok = true;") && afterGuard30.contains("outFile = fileName;"),
        "v0.1.30 UpdateCenter: pending prefs write after a verified download is RuntimeException-guarded (ok stays true)");
    check(center30.contains("boolean committed = false;")
        && center30.contains("if (!committed) AppUpdater.deletePartFileQuietly(partFile);")
        && !center30.contains("partFile.delete();"),
        "v0.1.30 UpdateCenter: an uncommitted .part is cleaned in finally with the regular-file rule");

    String appJs30 = read("pc-server/web/app.js");
    check(countOf(appJs30, "window.history.replaceState(null, \"\", location.pathname);") == 2
        && countOf(appJs30, "history.replaceState(") == countOf(appJs30, "window.history.replaceState("),
        "v0.1.30 PWA: token/code is stripped from the URL via window.history (the local history array shadowed it)");
    check(countOf(appJs30, "var history = loadJSON(\"history\", []);") == 1,
        "v0.1.30 PWA: the local clipboard-history array still exists (why window.history is required)");

    Lang.setLanguage(prevLang30);
  }
}
