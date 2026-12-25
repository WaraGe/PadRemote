# SPDX-License-Identifier: GPL-3.0-only
"""Python unit tests for the PadRemote PC companion server (core, HTTP, PWA assets, QR)."""

import http.client
import json
import os
import shutil
import socket
import stat
import sys
import tempfile
import threading
import types
import unittest

import ctypes

HERE = os.path.dirname(os.path.abspath(__file__))
SERVER_DIR = os.path.abspath(os.path.join(HERE, "..", "..", "pc-server"))
if SERVER_DIR not in sys.path:
    sys.path.insert(0, SERVER_DIR)

import padremote_core as core  # noqa: E402
import padremote_qr as qr  # noqa: E402
import padremote_server as server  # noqa: E402
import padremote_win as win  # noqa: E402

TOKEN = "0123456789abcdef0123456789abcdef"


class FakeBackend:
    name = "TEST-PC"
    platform_name = "windows"

    def __init__(self):
        self.calls = []
        self.clipboard = ""

    def move(self, dx, dy):
        self.calls.append(("move", dx, dy))

    def click(self, button, count):
        self.calls.append(("click", button, count))

    def button(self, button, state):
        self.calls.append(("button", button, state))

    def scroll(self, dx, dy):
        self.calls.append(("scroll", dx, dy))

    def zoom(self, steps):
        self.calls.append(("zoom", steps))

    def key(self, action):
        self.calls.append(("key", action))

    def type_text(self, text):
        self.calls.append(("type", text))

    def media(self, action):
        self.calls.append(("media", action))

    def volume(self, value):
        self.calls.append(("volume", value))

    def clipboard_set(self, text):
        self.clipboard = text
        self.calls.append(("clipboard_set", text))

    def clipboard_get(self):
        self.calls.append(("clipboard_get",))
        return self.clipboard

    def open_url(self, url):
        self.calls.append(("open_url", url))

    def power(self, action):
        self.calls.append(("power", action))


def post(path, token=TOKEN, body=None):
    headers = {core.TOKEN_HEADER: token} if token is not None else {}
    raw = "{}" if body is None else json.dumps(body)
    return core.dispatch(BACKEND, "POST", path, headers, raw, TOKEN)


BACKEND = FakeBackend()


class CoreTests(unittest.TestCase):
    def setUp(self):
        global BACKEND
        BACKEND = FakeBackend()
        self.b = BACKEND

    # ---- token ----
    def test_token_constant_time_match(self):
        self.assertTrue(core.token_matches(TOKEN, TOKEN))
        self.assertFalse(core.token_matches(TOKEN, TOKEN[:-1]))
        self.assertFalse(core.token_matches(TOKEN, ""))
        self.assertFalse(core.token_matches("", ""))
        self.assertFalse(core.token_matches(TOKEN, None))
        self.assertTrue(core.token_matches(TOKEN, TOKEN.encode()))

    def test_all_api_requires_token(self):
        for path, method in (("/api/status", "GET"), ("/api/mouse/move", "POST")):
            code, obj = core.dispatch(self.b, method, path, {}, None, TOKEN)
            self.assertEqual(code, 401, path)
            self.assertEqual(obj["error"], "unauthorized")
            code, obj = core.dispatch(self.b, method, path, {core.TOKEN_HEADER: "wrong"}, None, TOKEN)
            self.assertEqual(code, 401)
            code, obj = core.dispatch(self.b, method, path, {"x-padremote-token": "wrong"}, None, TOKEN)
            self.assertEqual(code, 401)
        # header lookup is case-insensitive
        code, obj = core.dispatch(
            self.b, "GET", "/api/status", {"x-padremote-token": TOKEN}, None, TOKEN
        )
        self.assertEqual(code, 200)
        self.assertTrue(obj["ok"])
        self.assertEqual(obj["name"], "TEST-PC")
        self.assertEqual(obj["version"], "0.0.3")
        self.assertEqual(self.b.calls, [])

    # ---- mouse ----
    def test_mouse_move_click_button_scroll(self):
        self.assertEqual(post("/api/mouse/move", body={"dx": 12.5, "dy": -3})[0], 200)
        self.assertEqual(post("/api/mouse/click", body={"button": "left", "count": 2})[0], 200)
        self.assertEqual(post("/api/mouse/click", body={"button": "right"})[0], 200)
        self.assertEqual(post("/api/mouse/button", body={"button": "left", "state": "down"})[0], 200)
        self.assertEqual(post("/api/mouse/scroll", body={"dx": 0, "dy": 240})[0], 200)
        self.assertEqual(
            self.b.calls,
            [
                ("move", 12.5, -3.0),
                ("click", "left", 2),
                ("click", "right", 1),
                ("button", "left", "down"),
                ("scroll", 0.0, 240.0),
            ],
        )

    def test_mouse_validation(self):
        self.assertEqual(post("/api/mouse/move", body={"dx": "abc", "dy": 1})[0], 400)
        self.assertEqual(post("/api/mouse/move", body={"dx": True, "dy": 1})[0], 400)
        self.assertEqual(post("/api/mouse/click", body={"button": "middle"})[0], 400)
        self.assertEqual(post("/api/mouse/click", body={"count": 4})[0], 400)
        self.assertEqual(post("/api/mouse/click", body={"count": 0})[0], 400)
        self.assertEqual(post("/api/mouse/button", body={"state": "sideways"})[0], 400)
        self.assertEqual(post("/api/mouse/move", body={"dx": 1e9, "dy": 0})[1]["ok"], True)
        self.assertEqual(self.b.calls[-1], ("move", 10000.0, 0.0))

    # ---- v0.0.2 zoom + quick shortcuts ----
    def test_zoom_validation_and_clamp(self):
        self.assertEqual(post("/api/mouse/zoom", body={"delta": 2})[0], 200)
        self.assertEqual(self.b.calls[-1], ("zoom", 2))
        self.assertEqual(post("/api/mouse/zoom", body={"delta": -3})[0], 200)
        self.assertEqual(self.b.calls[-1], ("zoom", -3))
        self.assertEqual(post("/api/mouse/zoom", body={"delta": 0.6})[0], 200)
        self.assertEqual(self.b.calls[-1], ("zoom", 1))
        self.assertEqual(post("/api/mouse/zoom", body={"delta": 99})[0], 200)
        self.assertEqual(self.b.calls[-1], ("zoom", core.MAX_ZOOM_STEPS))
        self.assertEqual(post("/api/mouse/zoom", body={"delta": -99})[0], 200)
        self.assertEqual(self.b.calls[-1], ("zoom", -core.MAX_ZOOM_STEPS))
        for bad in (0, 0.4, -0.2, "2", None, True, [1]):
            code, obj = post("/api/mouse/zoom", body={"delta": bad})
            self.assertEqual(code, 400, bad)
            self.assertEqual(obj["error"], "bad_delta")
        code, obj = core.dispatch(
            self.b, "POST", "/api/mouse/zoom", {core.TOKEN_HEADER: TOKEN}, '{"delta":NaN}', TOKEN
        )
        self.assertEqual(code, 400)
        self.assertEqual(obj["error"], "bad_delta")

    def test_shortcut_actions_and_status_features(self):
        for action in ("show_desktop", "f11", "ctrl_w", "ctrl_shift_t", "alt_f4"):
            self.assertEqual(post("/api/key", body={"action": action})[0], 200, action)
            self.assertEqual(self.b.calls[-1], ("key", action))
        code, obj = core.dispatch(self.b, "GET", "/api/status", {core.TOKEN_HEADER: TOKEN}, None, TOKEN)
        self.assertEqual(code, 200)
        for feature in ("mouse", "keyboard", "zoom", "shortcuts"):
            self.assertIn(feature, obj["features"])
        stub = win.UnsupportedBackend()
        code, obj = core.dispatch(
            stub, "POST", "/api/mouse/zoom", {core.TOKEN_HEADER: TOKEN}, '{"delta":1}', TOKEN
        )
        self.assertEqual(code, 501)
        self.assertEqual(obj["error"], "unsupported_platform")

    def test_bad_json_and_unknown_path(self):
        code, obj = core.dispatch(self.b, "POST", "/api/mouse/move", {core.TOKEN_HEADER: TOKEN}, "not json", TOKEN)
        self.assertEqual(code, 400)
        self.assertEqual(obj["error"], "invalid_json")
        self.assertEqual(post("/api/nope", body={})[0], 404)
        self.assertEqual(core.dispatch(self.b, "GET", "/api/mouse/move", {core.TOKEN_HEADER: TOKEN}, None, TOKEN)[0], 405)
        self.assertEqual(core.dispatch(self.b, "GET", "/nope", {}, None, TOKEN)[0], 404)

    # ---- keyboard / media / volume ----
    def test_key_whitelist_and_text(self):
        for action in ("enter", "esc", "backspace", "win", "alt_tab", "ctrl_c", "ctrl_v", "arrow_up"):
            self.assertEqual(post("/api/key", body={"action": action})[0], 200, action)
        self.assertEqual(post("/api/key", body={"action": "format_disk"})[0], 400)
        self.assertEqual(post("/api/key", body={"action": "type", "text": "hello 안녕\n"})[0], 200)
        self.assertIn(("type", "hello 안녕\n"), self.b.calls)
        self.assertEqual(post("/api/key", body={"action": "type", "text": ""})[0], 400)
        self.assertEqual(post("/api/key", body={"action": "type", "text": "x" * (core.MAX_TEXT_CHARS + 1)})[0], 400)

    def test_media_and_volume(self):
        for action in ("play_pause", "next", "prev", "mute", "vol_up", "vol_down"):
            self.assertEqual(post("/api/media", body={"action": action})[0], 200)
        self.assertEqual(post("/api/media", body={"action": "eject"})[0], 400)
        self.assertEqual(post("/api/volume", body={"value": 0})[0], 200)
        self.assertEqual(post("/api/volume", body={"value": 100})[0], 200)
        self.assertEqual(post("/api/volume", body={"value": 101})[0], 400)
        self.assertEqual(post("/api/volume", body={"value": -1})[0], 400)
        self.assertEqual(post("/api/volume", body={"value": "50"})[0], 400)

    # ---- clipboard ----
    def test_clipboard_set_get(self):
        code, obj = post("/api/clipboard", body={"op": "set", "text": "https://naver.com"})
        self.assertEqual(code, 200)
        self.assertEqual(obj["length"], len("https://naver.com"))
        code, obj = post("/api/clipboard", body={"op": "get"})
        self.assertEqual(code, 200)
        self.assertEqual(obj["text"], "https://naver.com")
        self.assertEqual(post("/api/clipboard", body={"op": "clear"})[0], 400)
        self.assertEqual(post("/api/clipboard", body={"op": "set", "text": 5})[0], 400)
        self.assertEqual(post("/api/clipboard", body={"op": "set", "text": "x" * (core.MAX_TEXT_CHARS + 1)})[0], 400)

    # ---- URL whitelist ----
    def test_open_url_scheme_whitelist(self):
        good = [
            "https://example.com",
            "http://192.168.0.10:8080/path?q=1",
            "example.com/page",
            "www.naver.com",
        ]
        for raw in good:
            code, obj = post("/api/openurl", body={"url": raw})
            self.assertEqual(code, 200, raw)
        opened = [c[1] for c in self.b.calls if c[0] == "open_url"]
        self.assertEqual(opened, [
            "https://example.com",
            "http://192.168.0.10:8080/path?q=1",
            "https://example.com/page",
            "https://www.naver.com",
        ])
        bad = [
            "file:///C:/Windows/System32/calc.exe",
            "cmd://calc",
            "javascript:alert(1)",
            "data:text/html,<script>alert(1)</script>",
            "ftp://example.com/file",
            "smb://server/share",
            "http://user:pass@example.com",
            "https://example.com/a b",
            "",
            "   ",
            "http://",
            "https://exa mple.com",
            "tel:1234",
            "mailto:a@b.com",
            "bitcoin:abc",
        ]
        for raw in bad:
            code, obj = post("/api/openurl", body={"url": raw})
            self.assertEqual(code, 400, raw)
            self.assertEqual(obj["error"], "invalid_url_scheme", raw)
        self.assertEqual(len(opened), len([c for c in self.b.calls if c[0] == "open_url"]))
        # an explicit host:port without scheme is normalized to https, not rejected
        code, _ = post("/api/openurl", body={"url": "example.com:8080/x"})
        self.assertEqual(code, 200)
        self.assertEqual(self.b.calls[-1], ("open_url", "https://example.com:8080/x"))
        self.assertFalse(core.is_valid_open_url("file:///etc/passwd"))
        self.assertTrue(core.is_valid_open_url("https://example.com/x"))

    # ---- power ----
    def test_power_confirmation_rule(self):
        for action in ("lock", "screen_off", "sleep"):
            self.assertEqual(post("/api/power", body={"action": action})[0], 200, action)
        for action in ("restart", "shutdown"):
            code, obj = post("/api/power", body={"action": action})
            self.assertEqual(code, 400, action)
            self.assertEqual(obj["error"], "confirmation_required")
            code, obj = post("/api/power", body={"action": action, "confirm": False})
            self.assertEqual(code, 400)
            # a truthy string is not an explicit confirmation
            code, obj = post("/api/power", body={"action": action, "confirm": "true"})
            self.assertEqual(code, 400)
            code, obj = post("/api/power", body={"action": action, "confirm": True})
            self.assertEqual(code, 200, action)
        self.assertEqual(post("/api/power", body={"action": "format"})[0], 400)
        self.assertIn(("power", "shutdown"), self.b.calls)
        self.assertTrue(core.DESTRUCTIVE_POWER == {"restart", "shutdown"})

    # ---- unsupported backend ----
    def test_unsupported_backend_returns_501(self):
        stub = win.UnsupportedBackend()
        code, obj = core.dispatch(stub, "GET", "/api/status", {core.TOKEN_HEADER: TOKEN}, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertIn("name", obj)
        code, obj = core.dispatch(stub, "POST", "/api/mouse/move", {core.TOKEN_HEADER: TOKEN}, '{"dx":1,"dy":1}', TOKEN)
        self.assertEqual(code, 501)
        self.assertEqual(obj["error"], "unsupported_platform")
        self.assertIsInstance(win.make_backend(), win.UnsupportedBackend)

    def test_backend_error_is_500_without_traceback(self):
        class Broken(FakeBackend):
            def click(self, button, count):
                raise core.BackendError("boom")
        code, obj = core.dispatch(Broken(), "POST", "/api/mouse/click", {core.TOKEN_HEADER: TOKEN}, "{}", TOKEN)
        self.assertEqual(code, 500)
        self.assertEqual(obj["error"], "backend_error")

    # ---- token file ----
    def test_token_file_created_and_persisted(self):
        folder = tempfile.mkdtemp()
        try:
            path = os.path.join(folder, "config.json")
            token = core.load_or_create_token(path)
            self.assertEqual(len(token), 32)
            int(token, 16)
            self.assertEqual(core.load_or_create_token(path), token)
            with open(path, "r", encoding="utf-8") as f:
                self.assertEqual(json.load(f)["token"], token)
            if os.name == "posix":
                mode = stat.S_IMODE(os.stat(path).st_mode)
                self.assertEqual(mode & 0o077, 0)
        finally:
            shutil.rmtree(folder)

    # ---- LAN check ----
    def test_lan_host_detection(self):
        for host in ("192.168.0.5", "10.1.2.3", "172.16.0.1", "172.31.255.1", "127.0.0.1", "localhost", "169.254.1.1"):
            self.assertTrue(core.is_lan_host(host), host)
        for host in ("8.8.8.8", "172.32.0.1", "example.com", "", "1.2.3"):
            self.assertFalse(core.is_lan_host(host), host)


class V003CoreTests(unittest.TestCase):
    def setUp(self):
        global BACKEND
        BACKEND = FakeBackend()
        self.b = BACKEND

    def test_token_non_string_provided_never_matches(self):
        self.assertFalse(core.token_matches(TOKEN, 123))
        self.assertFalse(core.token_matches(TOKEN, ["x"]))
        self.assertFalse(core.token_matches(12345, TOKEN))
        self.assertTrue(core.token_matches(TOKEN, TOKEN.encode()))

    def test_loopback_address_forms(self):
        for host in ("127.0.0.1", "127.0.0.2", "::1", "0:0:0:0:0:0:0:1", "::ffff:127.0.0.1",
                     "::ffff:7f00:1", "::1%lo"):
            self.assertTrue(core.is_loopback_address(host), host)
        for host in ("192.168.0.5", "::ffff:192.168.0.5", "8.8.8.8", "", None, "localhost", "fe80::1"):
            self.assertFalse(core.is_loopback_address(host), host)

    def test_open_url_hardening(self):
        bad = [
            "http://example.com\\@evil.com/x",        # backslash userinfo confusion
            "https://example.com\u200b/x",             # zero-width space
            "https://exa\u00admple.com/",              # soft hyphen
            "http://example.com:99999/x",               # port out of range
            "https://example.com:abc/",                 # non-numeric port
            "https://example.com/\u0085x",             # C1 control
            "http://example.com:0/",                    # port 0
        ]
        for raw in bad:
            self.assertIsNone(core.normalize_open_url(raw), repr(raw))
            self.assertFalse(core.is_valid_open_url(raw), repr(raw))
        self.assertEqual("https://example.com/x", core.normalize_open_url("https://example.com/x"))
        self.assertEqual("http://example.com:8080/x", core.normalize_open_url("http://example.com:8080/x"))

    def test_power_confirm_is_strict_boolean(self):
        for action in ("restart", "shutdown"):
            for falsy in (1, 0, "true", "True", [True], {"confirm": True}, None):
                code, obj = post("/api/power", body={"action": action, "confirm": falsy})
                self.assertEqual(code, 400, (action, falsy))
                self.assertEqual(obj["error"], "confirmation_required")
            code, _ = post("/api/power", body={"action": action, "confirm": True})
            self.assertEqual(code, 200, action)
        self.assertIn(("power", "shutdown"), self.b.calls)

    def test_volume_rejects_nan_and_infinity(self):
        for raw in ('{"value":NaN}', '{"value":Infinity}', '{"value":-Infinity}'):
            code, obj = core.dispatch(
                self.b, "POST", "/api/volume", {core.TOKEN_HEADER: TOKEN}, raw, TOKEN
            )
            self.assertEqual(code, 400, raw)
            self.assertEqual(obj["error"], "bad_value", raw)
        self.assertNotIn(("volume", 0), self.b.calls)

    def test_deeply_nested_and_bad_utf8_json_return_400(self):
        deep = "[" * 60000 + "]" * 60000
        code, obj = core.dispatch(
            self.b, "POST", "/api/mouse/move", {core.TOKEN_HEADER: TOKEN}, deep, TOKEN
        )
        self.assertEqual(code, 400)
        self.assertEqual(obj["error"], "invalid_json")
        code, obj = core.dispatch(
            self.b, "POST", "/api/mouse/move", {core.TOKEN_HEADER: TOKEN}, b'{"dx":1,"dy":\xff}', TOKEN
        )
        self.assertEqual(code, 400)
        self.assertEqual(obj["error"], "invalid_json")

    def test_playback_preset_keys(self):
        for action in ("m", "space", "arrow_left", "arrow_right"):
            code, _ = post("/api/key", body={"action": action})
            self.assertEqual(code, 200, action)
            self.assertEqual(self.b.calls[-1], ("key", action))
        self.assertIn("m", core.KEY_ACTIONS)
        self.assertIn("m", win.KEY_ACTIONS)
        code, obj = core.dispatch(self.b, "GET", "/api/status", {core.TOKEN_HEADER: TOKEN}, None, TOKEN)
        self.assertEqual(obj["version"], "0.0.3")


class QrTests(unittest.TestCase):
    def test_structure_and_determinism(self):
        url = "http://192.168.0.12:8765/?token=" + TOKEN
        size, mod = qr.qr_matrix(url)
        self.assertIn(size, [21, 25, 29, 33, 37, 41, 45, 49, 53])
        self.assertEqual(qr.qr_matrix(url), (size, mod))
        # Finder patterns: 7x7 dark ring at three corners, dark centre 3x3.
        for ox, oy in ((0, 0), (size - 7, 0), (0, size - 7)):
            self.assertEqual(mod[oy][ox], 1)
            self.assertEqual(mod[oy + 1][ox + 1], 0)
            self.assertEqual(mod[oy + 3][ox + 3], 1)
        # Timing pattern alternates on row 6.
        for x in range(8, size - 8):
            self.assertEqual(mod[6][x], 1 if x % 2 == 0 else 0)
        # Dark module below the top-left format area.
        self.assertEqual(mod[size - 8][8], 1)

    def test_svg_and_console_rendering(self):
        svg = qr.qr_svg("https://example.com")
        self.assertTrue(svg.startswith("<svg"))
        self.assertIn("<path d=\"M", svg)
        self.assertIn("</svg>", svg)
        console = qr.qr_console("https://example.com")
        self.assertIn("\u2588", console)

    def test_too_long_raises(self):
        with self.assertRaises(ValueError):
            qr.qr_matrix("x" * 300)

    def test_decodes_with_independent_decoder_when_available(self):
        try:
            from PIL import Image
            import zxingcpp
        except Exception:
            self.skipTest("PIL/zxingcpp not installed (development-only verifier)")
        for text in (
            "http://192.168.0.12:8765/?token=" + TOKEN,
            "http://10.0.0.5:8765/?token=abc",
            "https://example.com/" + "a" * 80,
        ):
            size, mod = qr.qr_matrix(text)
            scale, border = 5, 4
            img = Image.new("L", ((size + 2 * border) * scale,) * 2, 255)
            px = img.load()
            for y in range(size):
                for x in range(size):
                    if mod[y][x]:
                        for dy in range(scale):
                            for dx in range(scale):
                                px[(x + border) * scale + dx, (y + border) * scale + dy] = 0
            res = zxingcpp.read_barcodes(img)
            self.assertTrue(res, "no barcode found")
            self.assertEqual(res[0].text, text)


class ServerHttpTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.backend = FakeBackend()
        cls.srv = server.make_server("127.0.0.1", 0, TOKEN, cls.backend)
        cls.port = cls.srv.server_address[1]
        cls.srv.port = cls.port
        cls.thread = threading.Thread(target=cls.srv.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.srv.shutdown()
        cls.srv.server_close()

    def request(self, method, path, body=None, token=None, headers=None):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        hdrs = dict(headers or {})
        if token is not None:
            hdrs[core.TOKEN_HEADER] = token
        data = None
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            hdrs["Content-Type"] = "application/json"
        conn.request(method, path, body=data, headers=hdrs)
        res = conn.getresponse()
        raw = res.read()
        out_headers = {k.lower(): v for k, v in res.getheaders()}
        conn.close()
        return res.status, out_headers, raw

    def test_pwa_static_assets(self):
        code, headers, raw = self.request("GET", "/")
        self.assertEqual(code, 200)
        html = raw.decode("utf-8")
        self.assertIn("PadRemote", html)
        self.assertIn('rel="manifest"', html)
        self.assertIn("apple-touch-icon", html)
        self.assertIn("script-src 'self'", headers.get("content-security-policy", ""))
        self.assertEqual(headers.get("x-content-type-options"), "nosniff")
        self.assertNotIn(TOKEN, html)

        code, headers, raw = self.request("GET", "/manifest.webmanifest")
        self.assertEqual(code, 200)
        manifest = json.loads(raw)
        self.assertEqual(manifest["name"], "PadRemote")
        self.assertEqual(manifest["display"], "standalone")
        sizes = {i["sizes"] for i in manifest["icons"]}
        self.assertIn("192x192", sizes)
        self.assertIn("512x512", sizes)
        self.assertTrue(any(i.get("purpose") == "maskable" for i in manifest["icons"]))

        for path, ctype in (
            ("/app.js", "text/javascript"),
            ("/style.css", "text/css"),
            ("/sw.js", "text/javascript"),
            ("/icon-192.png", "image/png"),
            ("/apple-touch-icon.png", "image/png"),
        ):
            code, headers, raw = self.request("GET", path)
            self.assertEqual(code, 200, path)
            self.assertTrue(headers.get("content-type", "").startswith(ctype), path)
            self.assertGreater(len(raw), 100, path)

    def test_neutral_palette_and_opaque_dialog_invariants(self):
        _, _, css_raw = self.request("GET", "/style.css")
        css = css_raw.decode("utf-8")
        self.assertIn("#F5F6F8", css)
        self.assertIn("#0E1014", css)
        self.assertNotIn("radial-gradient", css)  # no ambient orbs / colored radial gradients
        # dialogs are opaque: modal background is a solid variable, never var(--card-alpha)/--dock-alpha
        modal_block = css.split(".modal {", 1)[1].split("}", 1)[0]
        self.assertNotIn("--card-alpha", modal_block)
        self.assertNotIn("--dock-alpha", modal_block)
        self.assertIn("opacity: 1", modal_block)

    def test_three_tabs_and_sections_in_pwa(self):
        _, _, raw = self.request("GET", "/")
        html = raw.decode("utf-8")
        for tab in ("트랙패드", "미디어 · 전송", "연결 · 설정"):
            self.assertIn(tab, html)
        for label in (
            "좌클릭", "스크롤", "우클릭", "드래그 잠금", "감도 조절",
            "미디어 제어", "볼륨", "클립보드 · 링크 전송", "PC로 보내기", "PC에서 바로 열기(URL)",
            "PC 클립보드 가져오기", "키보드 · 단축키", "PC 전원", "화면 잠금", "재시작", "종료",
            "PC 연결", "트랙패드 동작", "화면 · 테마", "리퀴드 글래스", "하단 바 투명도", "카드 투명도",
        ):
            self.assertIn(label, html, label)

    def test_static_path_traversal_rejected(self):
        for path in ("/../padremote_server.py", "/..%2Fpadremote_server.py", "/%2e%2e/secret", "/nope.html"):
            code, _, _ = self.request("GET", path)
            self.assertIn(code, (400, 404), path)

    def test_setup_page_loopback_only_and_has_qr(self):
        code, headers, raw = self.request("GET", "/setup")
        self.assertEqual(code, 200)
        page = raw.decode("utf-8")
        self.assertIn("<svg", page)
        self.assertIn(TOKEN, page)  # this PC-only page shows the token so the user can type it
        self.assertIn("PAIRING URL", page)
        code, _, _ = self.request("GET", "/setup.css")
        self.assertEqual(code, 200)

    def test_api_auth_paths(self):
        code, headers, raw = self.request("GET", "/api/status")
        self.assertEqual(code, 401)
        self.assertEqual(headers.get("content-type"), "application/json; charset=utf-8")
        self.assertFalse(json.loads(raw)["ok"])
        code, _, raw = self.request("GET", "/api/status", headers={core.TOKEN_HEADER: "nope"})
        self.assertEqual(code, 401)
        code, _, raw = self.request("GET", "/api/status", token=TOKEN)
        self.assertEqual(code, 200)
        obj = json.loads(raw)
        self.assertTrue(obj["ok"])
        self.assertEqual(obj["name"], "TEST-PC")
        code, _, _ = self.request("GET", "/api/mouse/move", token=TOKEN)
        self.assertEqual(code, 405)

    def test_api_post_round_trip(self):
        self.backend.calls.clear()
        code, _, raw = self.request("POST", "/api/mouse/move", {"dx": 4, "dy": 5}, token=TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(json.loads(raw), {"ok": True})
        self.assertEqual(self.backend.calls[-1], ("move", 4.0, 5.0))
        code, _, raw = self.request("POST", "/api/clipboard", {"op": "set", "text": "hi"}, token=TOKEN)
        self.assertEqual(code, 200)
        code, _, raw = self.request("POST", "/api/clipboard", {"op": "get"}, token=TOKEN)
        self.assertEqual(json.loads(raw)["text"], "hi")
        code, _, raw = self.request("POST", "/api/openurl", {"url": "file:///C:/Windows/calc.exe"}, token=TOKEN)
        self.assertEqual(code, 400)
        code, _, raw = self.request("POST", "/api/power", {"action": "shutdown"}, token=TOKEN)
        self.assertEqual(code, 400)
        code, _, raw = self.request("POST", "/api/mouse/move", {"dx": 1, "dy": 1})
        self.assertEqual(code, 401)
        code, _, raw = self.request("POST", "/notapi", {"a": 1}, token=TOKEN)
        self.assertEqual(code, 404)

    def test_oversized_body_rejected(self):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        big = b"x" * (core.MAX_BODY_BYTES + 10)
        conn.putrequest("POST", "/api/clipboard")
        conn.putheader(core.TOKEN_HEADER, TOKEN)
        conn.putheader("Content-Type", "application/json")
        conn.putheader("Content-Length", str(len(big)))
        conn.endheaders()
        try:
            conn.send(big[:1024])
            res = conn.getresponse()
            res.read()
            self.assertEqual(res.status, 413)
        finally:
            conn.close()

    def test_server_startup_and_pairing_url(self):
        self.assertEqual(server.pairing_url("192.168.0.2", 8765, TOKEN), "http://192.168.0.2:8765/?token=" + TOKEN)
        code = os.system(
            "%s %s --version >/dev/null 2>&1" % (sys.executable, os.path.join(SERVER_DIR, "padremote_server.py"))
        )
        self.assertEqual(code, 0)
        self.assertEqual(server.PadRemoteServer.request_queue_size, 64)
        self.assertTrue(server.PadRemoteServer.allow_reuse_address)
        self.assertTrue(server.PadRemoteServer.daemon_threads)

    def test_v002_http_zoom_shortcuts_and_pwa_assets(self):
        self.backend.calls.clear()
        code, _, raw = self.request("POST", "/api/mouse/zoom", {"delta": 2}, token=TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(self.backend.calls[-1], ("zoom", 2))
        code, _, raw = self.request("POST", "/api/mouse/zoom", {"delta": 0}, token=TOKEN)
        self.assertEqual(code, 400)
        code, _, raw = self.request("POST", "/api/key", {"action": "ctrl_shift_t"}, token=TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(self.backend.calls[-1], ("key", "ctrl_shift_t"))
        code, _, raw = self.request("POST", "/api/key", {"action": "alt_f4"}, token=TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(self.backend.calls[-1], ("key", "alt_f4"))
        code, _, raw = self.request("GET", "/api/status", token=TOKEN)
        self.assertEqual(json.loads(raw)["version"], "0.0.3")

        _, _, raw = self.request("GET", "/app.js")
        js = raw.decode("utf-8")
        for s in ("/api/mouse/zoom", "sendZoom(steps)", "copyTextCompat", "copyWithTextarea",
                  'document.execCommand("copy")', "다시 연결 시도 중", "ZOOM_LOG_STEP", "visibilitychange",
                  "location.hostname"):
            self.assertIn(s, js)
        _, _, raw = self.request("GET", "/")
        html = raw.decode("utf-8")
        for k in ("show_desktop", "f11", "ctrl_w", "ctrl_shift_t", "alt_f4"):
            self.assertIn('data-key="%s"' % k, html)
        _, _, raw = self.request("GET", "/style.css")
        css = raw.decode("utf-8")
        for s in ("100dvh", "safe-area-inset-left", "safe-area-inset-right", "-webkit-touch-callout",
                  "touch-action: manipulation"):
            self.assertIn(s, css)
        _, _, raw = self.request("GET", "/sw.js")
        self.assertIn("padremote-v0.0.3", raw.decode("utf-8"))



    # ---- v0.0.3 CSRF / DNS-rebinding guard + body edge cases + PWA invariants ---------------

    def test_v003_csrf_origin_and_host_guard(self):
        port = self.port
        good_origin = "http://127.0.0.1:%d" % port
        # Same-origin browser request (the PWA itself) is allowed.
        code, _, _ = self.request(
            "POST", "/api/mouse/move", {"dx": 1, "dy": 1}, token=TOKEN, headers={"Origin": good_origin}
        )
        self.assertEqual(code, 200)
        # A random web page on the LAN (cross-origin Origin) is refused even with the token.
        for origin in (
            "http://evil.example",
            "http://192.168.0.50:8765",
            "null",
            "https://127.0.0.1:%d" % port,
        ):
            code, headers, raw = self.request(
                "POST", "/api/mouse/move", {"dx": 1, "dy": 1}, token=TOKEN, headers={"Origin": origin}
            )
            self.assertEqual(code, 403, origin)
            self.assertEqual(json.loads(raw)["error"], "forbidden_origin")
            self.assertNotIn("access-control-allow-origin", headers)
        code, headers, raw = self.request(
            "GET", "/api/status", token=TOKEN, headers={"Origin": "http://evil.example"}
        )
        self.assertEqual(code, 403)
        code, _, raw = self.request(
            "POST", "/api/mouse/move", {"dx": 1, "dy": 1}, token=TOKEN, headers={"Sec-Fetch-Site": "cross-site"}
        )
        self.assertEqual(code, 403)
        self.assertEqual(json.loads(raw)["error"], "forbidden_origin")
        # DNS rebinding: a dotted public domain in Host is refused.
        code, headers, raw = self.request(
            "GET", "/api/status", token=TOKEN, headers={"Host": "evil.example:8765"}
        )
        self.assertEqual(code, 403)
        self.assertEqual(json.loads(raw)["error"], "forbidden_host")
        self.assertNotIn("access-control-allow-origin", headers)
        # LAN IP literal, .local name and a dotless hostname are accepted.
        for host in ("192.168.0.12:8765", "my-pc.local:8765", "my-pc:8765", "[::1]:8765"):
            code, _, _ = self.request("GET", "/api/status", token=TOKEN, headers={"Host": host})
            self.assertEqual(code, 200, host)
        # No token → still 401 on an allowed origin, and never a CORS header.
        code, headers, _ = self.request(
            "POST", "/api/mouse/move", {"dx": 1, "dy": 1}, headers={"Origin": good_origin}
        )
        self.assertEqual(code, 401)
        self.assertNotIn("access-control-allow-origin", headers)
        # OPTIONS preflight is refused without CORS approval.
        code, headers, _ = self.request("OPTIONS", "/api/status", headers={"Origin": "http://evil.example"})
        self.assertEqual(code, 405)
        self.assertNotIn("access-control-allow-origin", headers)
        # The guard is only on /api/*: the PWA shell still loads.
        code, _, _ = self.request("GET", "/")
        self.assertEqual(code, 200)

    def _raw_request(self, payload):
        # Error responses set Connection: close, so read until the server closes the socket.
        sock = socket.create_connection(("127.0.0.1", self.port), timeout=5)
        try:
            sock.sendall(payload)
            chunks = []
            while True:
                try:
                    part = sock.recv(4096)
                except socket.timeout:
                    break
                if not part:
                    break
                chunks.append(part)
            return b"".join(chunks)
        finally:
            sock.close()

    def test_v003_body_edge_cases_over_http(self):
        head = (
            "POST /api/mouse/move HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Content-Type: application/json\r\nConnection: close\r\n" % (self.port, TOKEN)
        )
        # Negative Content-Length → 400 bad_request (used to be misreported as 413).
        raw = self._raw_request((head + "Content-Length: -5\r\n\r\n").encode("ascii"))
        self.assertTrue(raw.startswith(b"HTTP/1.1 400"), raw[:60])
        self.assertIn(b"bad_request", raw)
        # Non-numeric Content-Length → 400 bad_request.
        raw = self._raw_request((head + "Content-Length: abc\r\n\r\n").encode("ascii"))
        self.assertTrue(raw.startswith(b"HTTP/1.1 400"), raw[:60])
        self.assertIn(b"bad_request", raw)
        # Malformed UTF-8 body → 400 invalid_json, connection answered normally.
        body = b'{"dx":1,"dy":\xff}'
        raw = self._raw_request((head + "Content-Length: %d\r\n\r\n" % len(body)).encode("ascii") + body)
        self.assertTrue(raw.startswith(b"HTTP/1.1 400"), raw[:60])
        self.assertIn(b"invalid_json", raw)
        # Deeply nested JSON → 400 invalid_json (RecursionError used to drop the connection).
        deep = ("[" * 60000 + "]" * 60000).encode("ascii")
        raw = self._raw_request((head + "Content-Length: %d\r\n\r\n" % len(deep)).encode("ascii") + deep)
        self.assertTrue(raw.startswith(b"HTTP/1.1 400"), raw[:60])
        self.assertIn(b"invalid_json", raw)

    def test_v003_pwa_assets_and_playback_keys(self):
        _, _, raw = self.request("GET", "/sw.js")
        sw = raw.decode("utf-8")
        self.assertIn("padremote-v0.0.3", sw)
        self.assertIn("Network-first", sw)
        self.assertNotIn("padremote-v0.0.2", sw)
        _, _, raw = self.request("GET", "/app.js")
        js = raw.decode("utf-8")
        for s in ("PING_MAX_MS", "scheduleNextPing(", "document.hidden) { stopPing()",
                  "[data-key]", r's.indexOf("\\") >= 0', "u.password"):
            self.assertIn(s, js)
        self.assertNotIn("setInterval(pingNow", js)
        _, _, raw = self.request("GET", "/")
        html = raw.decode("utf-8")
        for s in ('id="playbackGrid"', 'data-key="space"', 'data-key="m"', 'data-key="arrow_left"',
                  'data-key="arrow_right"'):
            self.assertIn(s, html)
        _, _, raw = self.request("GET", "/style.css")
        css = raw.decode("utf-8")
        self.assertIn("touch-action: pan-y", css)
        # Playback preset keys round-trip over HTTP (M was new in v0.0.3).
        self.backend.calls.clear()
        for action in ("space", "arrow_left", "arrow_right", "m"):
            code, _, _ = self.request("POST", "/api/key", {"action": action}, token=TOKEN)
            self.assertEqual(code, 200, action)
            self.assertEqual(self.backend.calls[-1], ("key", action))

# ------------------------------------------------------------------ Windows backend marshalling


class FakeUser32:
    def __init__(self):
        self.calls = []
        self.send_ok = True
        self.clipboard = None
        self.empty_ok = True
        self.set_ok = True

    def SendInput(self, n, arr, size):
        events = []
        for i in range(n):
            inp = arr[i]
            if inp.type == win.INPUT_MOUSE:
                mi = inp.union.mi
                events.append(("mouse", mi.dwFlags, mi.dx, mi.dy, mi.mouseData, size))
            else:
                ki = inp.union.ki
                events.append(("key", ki.wVk, ki.wScan, ki.dwFlags, size))
        self.calls.append(("send", n, size, events))
        return n if self.send_ok else max(0, n - 1)

    def OpenClipboard(self, hwnd):
        self.calls.append(("open",))
        return True

    def CloseClipboard(self):
        self.calls.append(("close",))
        return True

    def EmptyClipboard(self):
        self.calls.append(("empty",))
        self.clipboard = None
        return self.empty_ok

    def SetClipboardData(self, fmt, handle):
        self.calls.append(("set", fmt, handle))
        if not self.set_ok:
            return 0
        self.clipboard = handle
        return handle

    def GetClipboardData(self, fmt):
        self.calls.append(("get", fmt))
        return self.clipboard or 0

    def SendMessageTimeoutW(self, *args):
        self.calls.append(("smt",) + args)
        return 1

    def LockWorkStation(self):
        self.calls.append(("lock",))
        return True


class FakeKernel32:
    def __init__(self):
        self.next = 0x1000
        self.handles = {}
        self.freed = []
        self.fail_lock = False

    def GlobalAlloc(self, flags, size):
        handle = self.next
        self.next += 0x1000
        self.handles[handle] = ctypes.create_string_buffer(size)
        return handle

    def GlobalLock(self, handle):
        if self.fail_lock or handle not in self.handles:
            return 0
        return ctypes.addressof(self.handles[handle])

    def GlobalUnlock(self, handle):
        return 1

    def GlobalFree(self, handle):
        self.freed.append(handle)
        self.handles.pop(handle, None)
        return 0


class FakePowrprof:
    def __init__(self):
        self.calls = []

    def SetSuspendState(self, hibernate, force, disable_wake):
        self.calls.append((hibernate, force, disable_wake))
        return 1


class Win32MarshallingTests(unittest.TestCase):
    """Drives WindowsBackend on Linux against recording fake Win32 DLLs."""

    def setUp(self):
        self._saved = (win._user32, win._kernel32, win._powrprof, win.time)
        self.u = FakeUser32()
        self.k = FakeKernel32()
        self.p = FakePowrprof()
        win._user32, win._kernel32, win._powrprof = self.u, self.k, self.p
        win.time = types.SimpleNamespace(sleep=lambda _s: None)
        self.backend = win.WindowsBackend()

    def tearDown(self):
        win._user32, win._kernel32, win._powrprof, win.time = self._saved

    @staticmethod
    def ptr_size():
        return ctypes.sizeof(ctypes.c_void_p)

    def input_size(self):
        return 40 if self.ptr_size() == 8 else 28

    def events(self):
        out = []
        for call in self.u.calls:
            if call[0] == "send":
                out.extend(call[3])
        return out

    def test_input_struct_layout_matches_pointer_size(self):
        x64 = self.ptr_size() == 8
        self.assertEqual(ctypes.sizeof(win.INPUT), 40 if x64 else 28)
        self.assertEqual(ctypes.sizeof(win.MOUSEINPUT), 32 if x64 else 24)
        self.assertEqual(ctypes.sizeof(win.KEYBDINPUT), 24 if x64 else 16)
        self.assertEqual(win.INPUT.union.offset, 8 if x64 else 4)
        self.assertEqual(win.MOUSEINPUT.dwExtraInfo.offset, 24 if x64 else 20)
        self.assertEqual(win.KEYBDINPUT.dwExtraInfo.offset, 16 if x64 else 12)
        self.assertEqual(win.EXPECTED_INPUT_SIZE, 40 if x64 else 28)

    def test_utf16_units_and_wheel_data(self):
        self.assertEqual(win.utf16_units("A안😀"), [0x41, 0xC548, 0xD83D, 0xDE00])
        self.assertEqual(win.utf16_units(""), [])
        self.assertEqual(win.wheel_data(-120), 0xFFFFFF88)
        self.assertEqual(win.wheel_data(120), 120)

    def test_move_sends_relative_move_and_accumulates_fraction(self):
        self.backend.move(10, -20)
        self.assertEqual(self.events(), [("mouse", win.MOUSE_MOVE, 10, -20, 0, self.input_size())])
        self.u.calls.clear()
        self.backend.move(0.4, 0.4)
        self.assertEqual(self.u.calls, [])
        self.backend.move(0.4, 0.4)
        self.assertEqual(self.events(), [("mouse", win.MOUSE_MOVE, 1, 1, 0, self.input_size())])

    def test_scroll_vertical_and_horizontal_wheel(self):
        self.backend.scroll(0, 240)
        self.backend.scroll(-120, 0)
        self.backend.scroll(15, -240)
        ev = self.events()
        self.assertEqual(
            ev,
            [
                ("mouse", win.MOUSE_WHEEL, 0, 0, 240, self.input_size()),
                ("mouse", win.MOUSE_HWHEEL, 0, 0, 0xFFFFFF88, self.input_size()),
                ("mouse", win.MOUSE_WHEEL, 0, 0, 0xFFFFFF10, self.input_size()),
                ("mouse", win.MOUSE_HWHEEL, 0, 0, 15, self.input_size()),
            ],
        )

    def test_zoom_holds_ctrl_around_wheel(self):
        self.backend.zoom(2)
        ev = self.events()
        self.assertEqual(ev[0], ("key", 0x11, 0, 0, self.input_size()))
        self.assertEqual(ev[1], ("mouse", win.MOUSE_WHEEL, 0, 0, 240, self.input_size()))
        self.assertEqual(ev[2], ("key", 0x11, 0, win.KEYEVENTF_KEYUP, self.input_size()))
        self.u.calls.clear()
        self.backend.zoom(-1)
        self.assertEqual(self.events()[1], ("mouse", win.MOUSE_WHEEL, 0, 0, 0xFFFFFF88, self.input_size()))
        self.u.calls.clear()
        self.backend.zoom(0)
        self.assertEqual(self.u.calls, [])
        self.backend.zoom(99)
        self.assertEqual(self.events()[1][4], 1200)  # clamped to +10 notches

    def test_shortcut_combos(self):
        self.backend.key("ctrl_shift_t")
        self.assertEqual(
            [(e[1], e[3]) for e in self.events()],
            [(0x11, 0), (0x10, 0), (0x54, 0), (0x54, 2), (0x10, 2), (0x11, 2)],
        )
        self.u.calls.clear()
        self.backend.key("alt_f4")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x12, 0), (0x73, 0), (0x73, 2), (0x12, 2)])
        self.u.calls.clear()
        self.backend.key("f11")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x7A, 0), (0x7A, 2)])
        self.u.calls.clear()
        self.backend.key("show_desktop")
        self.assertEqual([e[1] for e in self.events()], [0x5B, 0x44, 0x44, 0x5B])
        self.u.calls.clear()
        self.backend.key("ctrl_w")
        self.assertEqual([e[1] for e in self.events()], [0x11, 0x57, 0x57, 0x11])
        with self.assertRaises(core.BackendError):
            self.backend.key("format_disk")

    def test_type_text_unicode_emoji_newline_tab(self):
        self.backend.type_text("A😀\n\rB\tC")
        ev = self.events()
        chars = [e for e in ev if e[0] == "key" and (e[3] & win.KEYEVENTF_UNICODE)]
        self.assertEqual(
            [e[2] for e in chars],
            [0x41, 0x41, 0xD83D, 0xD83D, 0xDE00, 0xDE00, 0x42, 0x42, 0x43, 0x43],
        )
        vks = [(e[1], e[3]) for e in ev if e[0] == "key" and not (e[3] & win.KEYEVENTF_UNICODE)]
        self.assertEqual(vks, [(0x0D, 0), (0x0D, 2), (0x09, 0), (0x09, 2)])
        for call in self.u.calls:
            if call[0] == "send":
                self.assertEqual(call[2], self.input_size())

    def test_type_text_batches_into_bounded_sendinput_calls(self):
        self.backend.type_text("가" * 100)
        sends = [c for c in self.u.calls if c[0] == "send"]
        self.assertTrue(all(c[1] <= win.MAX_INPUTS_PER_SEND for c in sends))
        self.assertGreater(len(sends), 1)
        self.assertEqual(len(self.events()), 200)
        self.assertEqual([e[2] for e in self.events()][:2], [0xAC00, 0xAC00])

    def test_sendinput_short_count_raises_backend_error(self):
        self.u.send_ok = False
        with self.assertRaises(core.BackendError):
            self.backend.move(10, 0)
        code, obj = core.dispatch(
            self.backend, "POST", "/api/mouse/move", {core.TOKEN_HEADER: TOKEN}, '{"dx":10,"dy":0}', TOKEN
        )
        self.assertEqual(code, 500)
        self.assertEqual(obj["error"], "backend_error")

    def test_clipboard_roundtrip_utf16_emoji_closes_and_transfers(self):
        self.backend.clipboard_set("안녕 😀\n")
        self.assertEqual(self.k.freed, [])
        self.assertEqual(self.u.calls[-1], ("close",))
        self.assertEqual(self.backend.clipboard_get(), "안녕 😀\n")
        self.assertEqual(self.u.calls[-1], ("close",))
        self.assertEqual(self.k.freed, [])
        # GetClipboardData on an empty clipboard returns "" and still closes.
        self.u.clipboard = None
        self.assertEqual(self.backend.clipboard_get(), "")
        self.assertEqual(self.u.calls[-1], ("close",))

    def test_clipboard_errors_free_the_global_and_close(self):
        self.u.empty_ok = False
        with self.assertRaises(core.BackendError):
            self.backend.clipboard_set("text")
        self.assertEqual(len(self.k.freed), 1)
        self.assertEqual(self.u.calls[-1], ("close",))

        self.u.empty_ok = True
        self.u.set_ok = False
        with self.assertRaises(core.BackendError):
            self.backend.clipboard_set("text")
        self.assertEqual(len(self.k.freed), 2)
        self.assertEqual(self.u.calls[-1], ("close",))

        self.k.fail_lock = True
        before = len(self.u.calls)
        with self.assertRaises(core.BackendError):
            self.backend.clipboard_set("text")
        self.assertEqual(len(self.k.freed), 3)
        self.assertEqual(len(self.u.calls), before)  # never opened the clipboard

    def test_v003_playback_keys_m_and_space(self):
        self.backend.key("m")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x4D, 0), (0x4D, 2)])
        self.u.calls.clear()
        self.backend.key("space")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x20, 0), (0x20, 2)])
        self.u.calls.clear()
        self.backend.key("arrow_left")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x25, 0), (0x25, 2)])
        self.u.calls.clear()
        self.backend.key("arrow_right")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x27, 0), (0x27, 2)])

    def test_power_sleep_is_never_forced(self):
        self.backend.power("sleep")
        self.assertEqual(self.p.calls, [(False, False, False)])
        self.backend.power("lock")
        self.assertIn(("lock",), self.u.calls)
        self.backend.power("screen_off")
        smt = [c for c in self.u.calls if c[0] == "smt"]
        self.assertEqual(
            smt[-1],
            ("smt", win.HWND_BROADCAST, win.WM_SYSCOMMAND, win.SC_MONITORPOWER, 2, win.SMTO_ABORTIFHUNG, 1000, None),
        )
        with self.assertRaises(core.BackendError):
            self.backend.power("format")


if __name__ == "__main__":
    unittest.main()
