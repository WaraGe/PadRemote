# SPDX-License-Identifier: GPL-3.0-only
"""Python unit tests for the PadRemote PC companion server (core, HTTP, PWA assets, QR)."""

import contextlib
import http.client
import io
import json
import os
import re
import shutil
import socket
import stat
import sys
import tempfile
import threading
import time
import types
import unittest
import urllib.parse

import ctypes

HERE = os.path.dirname(os.path.abspath(__file__))

# Docs tidy: the root README.md (Korean) links translations in docs/README.<lang>.md, and every
# translation links back to ../README.md plus its sibling docs. Check the 6-language switch line.
README_SWITCH_KO = ("한국어 | [English](docs/README.en.md) | [简体中文](docs/README.zh-CN.md) | "
                    "[繁體中文](docs/README.zh-TW.md) | [日本語](docs/README.ja.md) | [ไทย](docs/README.th.md)")


def readme_switch_ok(text):
    if README_SWITCH_KO in text:
        return True
    if "[한국어](../README.md)" not in text:
        return False
    linked = sum(1 for x in ("en", "zh-CN", "zh-TW", "ja", "th") if ("](README.%s.md)" % x) in text)
    return linked == 4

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
        self.assertEqual(obj["version"], "1.0.0")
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
        for host in ("192.168.0.5", "10.1.4.3", "172.16.0.1", "172.31.255.1", "127.0.0.1", "localhost", "169.254.1.1"):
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
        self.assertEqual(obj["version"], "1.0.0")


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
        self.assertIn("#FFFFFF", css)
        self.assertIn("#000000", css)
        self.assertNotIn("radial-gradient", css)  # no ambient orbs / colored radial gradients
        self.assertNotIn("linear-gradient", css)  # v1.0.0: 0% gradient everywhere
        self.assertNotIn("backdrop-filter", css)  # v1.0.0: crystal glass, no frost blur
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
            "좌클릭", "스크롤", "우클릭", "드래그 잠금", "자세히 보기", "커서 감도", "스크롤 감도",
            "미디어 제어", "볼륨", "클립보드 · 링크 전송", "PC로 보내기", "PC에서 바로 열기(URL)",
            "PC 클립보드 가져오기", "키보드 · 단축키", "PC 전원", "화면 잠금", "재시작", "종료",
            "PC 연결", "트랙패드 동작", "화면 · 테마", "리퀴드 글래스", "하단 바 투명도", "카드 투명도",
        ):
            self.assertIn(label, html, label)

    def test_static_path_traversal_rejected(self):
        for path in ("/../padremote_server.py", "/..%2Fpadremote_server.py", "/%2e%2e/secret", "/nope.html"):
            code, _, _ = self.request("GET", path)
            self.assertIn(code, (400, 404), path)

    def test_setup_page_loopback_only_hides_qr(self):
        # v1.0.0: a server bound to 127.0.0.1 accepts this PC only, so /setup must not show a
        # phone QR or a PAIRING URL — it shows the honest loopback notice and the local URL.
        code, headers, raw = self.request("GET", "/setup")
        self.assertEqual(code, 200)
        page = raw.decode("utf-8")
        self.assertNotIn("<svg", page)
        self.assertNotIn("setup-qr", page)
        self.assertIn(TOKEN, page)  # this PC-only page shows the token so the user can type it
        self.assertIn("이 PC에서만 접속 가능", page)
        self.assertIn('id="loopbackOnly"', page)
        self.assertIn("LOCAL URL (이 PC 전용)", page)
        self.assertIn("http://127.0.0.1:%d/?token=%s" % (self.port, TOKEN), page)
        self.assertNotIn("LAN only", page)
        self.assertNotIn("LAN IP를 찾지 못했어요", page)
        self.assertNotIn("iPhone·태블릿에서 아래 QR", page)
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
        self.assertEqual(json.loads(raw)["version"], "1.0.0")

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
        self.assertIn("padremote-v1.0.0", raw.decode("utf-8"))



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
        self.assertIn("padremote-v1.0.0", sw)
        self.assertIn("Network-first", sw)
        self.assertNotIn("padremote-v0.0.4", sw)
        _, _, raw = self.request("GET", "/app.js")
        js = raw.decode("utf-8")
        for s in ("PING_MAX_MS", "scheduleNextPing(", "if (document.hidden) {",
                  "releaseDragLock(true);", "[data-key]", r's.indexOf("\\") >= 0', "u.password"):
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

# ------------------------------------------------------------------ v0.0.4 core tests


class V004CoreTests(unittest.TestCase):
    def setUp(self):
        global BACKEND
        BACKEND = FakeBackend()
        self.b = BACKEND

    # ---- modifier combos ----
    def test_combo_action_builder_and_validation(self):
        self.assertEqual(core.combo_action("shift+ctrl", "T"), "combo:ctrl+shift+t")
        self.assertEqual(core.combo_action("win", "left"), "combo:win+left")
        self.assertEqual(core.combo_action("ctrl+shift+alt+win", "f12"), "combo:ctrl+shift+alt+win+f12")
        self.assertEqual(core.combo_action("alt", "pagedown"), "combo:alt+pagedown")
        self.assertIsNone(core.combo_action("", "a"))
        self.assertIsNone(core.combo_action("hyper", "a"))
        self.assertIsNone(core.combo_action("ctrl", "a+b"))
        self.assertIsNone(core.combo_action("ctrl", "ctrl"))
        self.assertIsNone(core.combo_action("ctrl", ""))
        self.assertIsNone(core.combo_action(None, "a"))
        self.assertEqual(core.parse_combo_action("combo:ctrl+shift+t"), ["control", "shift", "t"])
        self.assertEqual(core.parse_combo_action("combo:win+d"), ["win", "d"])
        self.assertEqual(core.parse_combo_action("combo:alt+left"), ["alt", "left"])
        for bad in (
            "combo:", "combo:a", "combo:ctrl", "combo:ctrl+", "combo:+a", "combo:ctrl+ctrl+a",
            "combo:ctrl+shift+alt+win+ctrl+a", "combo:CTRL+a", "combo:ctrl+A", "combo:ctrl+altgr+a",
            "combo:ctrl+a+b", "combo:ctrl+a ", " combo:ctrl+a", "ctrl+a", None, 5,
            "combo:ctrl+home+x", "combo:ctrl+ctrl+ctrl+ctrl+ctrl+a",
        ):
            self.assertIsNone(core.parse_combo_action(bad), repr(bad))
            self.assertFalse(core.is_valid_combo_action(bad), repr(bad))

    def test_combo_keys_cover_expected_table(self):
        for key in (
            "a", "z", "0", "9", "tab", "enter", "esc", "backspace", "delete", "space",
            "left", "right", "up", "down", "home", "end", "pageup", "pagedown",
            "f4", "f5", "f11", "f12",
        ):
            self.assertIn(key, core.COMBO_KEYS)
        self.assertEqual(core.combo_action("ctrl", "home"), "combo:ctrl+home")
        self.assertEqual(core.parse_combo_action(core.combo_action("ctrl", "tab")), ["control", "tab"])

    def test_combo_key_requests_and_release_modifiers(self):
        for action in ("combo:ctrl+a", "combo:ctrl+shift+t", "combo:alt+left", "combo:win+d", "release_modifiers"):
            code, obj = post("/api/key", body={"action": action})
            self.assertEqual(code, 200, action)
            self.assertEqual(self.b.calls[-1], ("key", action))
        for bad in ("combo:ctrl+", "combo:hyper+a", "combo:ctrl+ctrl+a", "combo:a", 123, None, ["combo:ctrl+a"]):
            code, obj = post("/api/key", body={"action": bad})
            self.assertEqual(code, 400, repr(bad))
            self.assertEqual(obj["error"], "bad_action")
        self.assertIn("release_modifiers", core.KEY_ACTIONS)
        code, obj = core.dispatch(self.b, "GET", "/api/status", {core.TOKEN_HEADER: TOKEN}, None, TOKEN)
        self.assertIn("combos", obj["features"])
        self.assertIn("release_modifiers", obj["features"])
        # Non-string actions (JSON arrays/objects) used to raise TypeError and answer 500.
        for path in ("/api/key", "/api/media", "/api/power"):
            code, obj = post(path, body={"action": ["x"]})
            self.assertEqual(code, 400, path)
            self.assertEqual(obj["error"], "bad_action", path)
            code, obj = post(path, body={"action": {"a": 1}})
            self.assertEqual(code, 400, path)

    # ---- clipboard size ----
    def test_clipboard_get_truncates_large_text(self):
        self.b.clipboard = "가" * (core.MAX_TEXT_CHARS + 10)
        code, obj = post("/api/clipboard", body={"op": "get"})
        self.assertEqual(code, 200)
        self.assertEqual(len(obj["text"]), core.MAX_TEXT_CHARS)
        self.assertTrue(obj["truncated"])
        self.b.clipboard = "짧은 텍스트"
        code, obj = post("/api/clipboard", body={"op": "get"})
        self.assertEqual(obj["text"], "짧은 텍스트")
        self.assertFalse(obj["truncated"])
        self.b.clipboard = "x" * core.MAX_TEXT_CHARS
        code, obj = post("/api/clipboard", body={"op": "get"})
        self.assertFalse(obj["truncated"])
        self.b.clipboard = None
        code, obj = post("/api/clipboard", body={"op": "get"})
        self.assertEqual(obj["text"], "")
        self.assertFalse(obj["truncated"])
        # set still accepts a large (200k) text and reports its length
        code, obj = post("/api/clipboard", body={"op": "set", "text": "y" * core.MAX_TEXT_CHARS})
        self.assertEqual(code, 200)
        self.assertEqual(obj["length"], core.MAX_TEXT_CHARS)
        code, obj = post("/api/clipboard", body={"op": "set", "text": "z" * (core.MAX_TEXT_CHARS + 1)})
        self.assertEqual(code, 400)
        self.assertEqual(obj["error"], "too_long")

    # ---- IPv6 / bind host / LAN helpers ----
    def test_ipv6_host_helpers_and_pairing_url(self):
        self.assertTrue(core.is_ipv6_host("::1"))
        self.assertTrue(core.is_ipv6_host("[::1]"))
        self.assertTrue(core.is_ipv6_host("fe80::1%eth0"))
        self.assertFalse(core.is_ipv6_host("192.168.0.5"))
        self.assertFalse(core.is_ipv6_host("example.com"))
        self.assertEqual(core.format_host_for_url("::1"), "[::1]")
        self.assertEqual(core.format_host_for_url("[fd00::5]"), "[fd00::5]")
        self.assertEqual(core.format_host_for_url("192.168.0.5"), "192.168.0.5")
        self.assertEqual(server.pairing_url("::1", 8765, TOKEN), "http://[::1]:8765/?token=" + TOKEN)
        self.assertEqual(server.pairing_url("fe80::1%12", 9000, TOKEN), "http://[fe80::1%12]:9000/?token=" + TOKEN)
        self.assertEqual(server.pairing_url("192.168.0.2", 8765, TOKEN), "http://192.168.0.2:8765/?token=" + TOKEN)

    def test_bind_host_validation(self):
        for ok in ("0.0.0.0", "127.0.0.1", "::", "::1", "[::1]", "fe80::1%12", "localhost", "my-pc", "my-pc.local"):
            self.assertTrue(core.is_valid_bind_host(ok), ok)
        for bad in ("", "   ", "192.168.0.5:8765", "http://192.168.0.5", "a b", "host/path", "bad_host!", None, 7):
            self.assertFalse(core.is_valid_bind_host(bad), repr(bad))

    def test_lan_host_ipv6_forms(self):
        for host in ("::1", "[::1]", "fe80::1", "fe80::1%en0", "fd00::5", "fc00::1", "::ffff:192.168.0.5", "my-pc.local"):
            self.assertTrue(core.is_lan_host(host), host)
        for host in ("2001:4860:4860::8888", "example.com", "::2"):
            self.assertFalse(core.is_lan_host(host), host)

    def test_server_class_for_ipv6_bind_and_timeout(self):
        self.assertIs(server.server_class_for("127.0.0.1"), server.PadRemoteServer)
        self.assertIs(server.server_class_for("0.0.0.0"), server.PadRemoteServer)
        self.assertIs(server.server_class_for("::"), server.PadRemoteServerV6)
        self.assertIs(server.server_class_for("::1"), server.PadRemoteServerV6)
        self.assertEqual(server.PadRemoteServerV6.address_family, socket.AF_INET6)
        self.assertEqual(server.Handler.timeout, server.CONNECTION_TIMEOUT_S)
        self.assertEqual(server.CONNECTION_TIMEOUT_S, 30)

    def test_sanitize_log_path_and_client_key(self):
        self.assertEqual(server.sanitize_log_path("/api/status"), "/api/status")
        self.assertNotIn("\x1b", server.sanitize_log_path("/x\x1b[31mred\x07"))
        self.assertNotIn("\r", server.sanitize_log_path("/a\rb"))
        self.assertEqual(server.sanitize_log_path("/a\nb"), "/a?b")
        self.assertEqual(len(server.sanitize_log_path("/" + "a" * 500)), server.MAX_LOGGED_PATH + 1)
        self.assertEqual(server.client_key("FE80::1%12"), "fe80::1")
        self.assertEqual(server.client_key("::ffff:192.168.0.7"), "192.168.0.7")
        self.assertEqual(server.client_key(" 127.0.0.1 "), "127.0.0.1")

    def test_host_name_parsing_ipv6(self):
        hn = server.Handler._host_name
        self.assertEqual(hn("[::1]:8765"), "::1")
        self.assertEqual(hn("[::1]"), "::1")
        self.assertEqual(hn("[::1]junk"), "")
        self.assertEqual(hn("[::1]:abc"), "")
        self.assertEqual(hn("[::1]:8765x"), "")
        self.assertEqual(hn("192.168.0.5:8765"), "192.168.0.5")
        self.assertEqual(hn("192.168.0.5:abc"), "")
        self.assertEqual(hn("evil.example:8765"), "evil.example")
        self.assertEqual(hn("::1"), "")
        self.assertFalse(server.Handler._is_allowed_host_name(hn("[::1]junk")))
        self.assertTrue(server.Handler._is_allowed_host_name(hn("[::1]:8765")))

    # ---- brute-force throttle ----
    def test_auth_throttle_limits_repeated_failures(self):
        now = [100.0]
        t = core.AuthThrottle(
            max_failures=5, window_s=60.0, lockout_s=30.0, max_lockout_s=120.0, clock=lambda: now[0]
        )
        self.assertEqual(t.check("phone"), 0.0)
        for _ in range(4):
            self.assertEqual(t.failure("phone"), 0.0)
            self.assertEqual(t.check("phone"), 0.0)
        self.assertEqual(t.failure("phone"), 30.0)  # 5th failure locks
        self.assertAlmostEqual(t.check("phone"), 30.0)
        self.assertEqual(t.check("other"), 0.0)  # other clients are unaffected
        now[0] += 29.0
        self.assertAlmostEqual(t.check("phone"), 1.0)
        now[0] += 2.0
        self.assertEqual(t.check("phone"), 0.0)  # lockout expired
        for _ in range(5):
            lock = t.failure("phone")
        self.assertEqual(lock, 60.0)  # second lockout doubles
        t.success("phone")  # a good token clears everything
        self.assertEqual(t.check("phone"), 0.0)
        self.assertEqual(t.failure("phone"), 0.0)  # count restarted

    def test_auth_throttle_window_and_caps(self):
        now = [0.0]
        t = core.AuthThrottle(
            max_failures=3, window_s=10.0, lockout_s=5.0, max_lockout_s=20.0, clock=lambda: now[0]
        )
        t.failure("a")
        now[0] += 9.0
        t.failure("a")
        now[0] += 9.0
        t.failure("a")  # spread over 18 s: the first is outside the window, no lock
        self.assertEqual(t.check("a"), 0.0)
        now[0] += 1.0
        self.assertEqual(t.failure("a"), 0.0)  # [18, 19]
        now[0] += 1.0
        self.assertEqual(t.failure("a"), 5.0)  # [18, 19, 20] = 3 within 10 s → lock
        now[0] += 100.0
        self.assertEqual(t.check("a"), 0.0)
        self.assertEqual(t.failure("a"), 0.0)
        self.assertEqual(t.failure("a"), 0.0)
        self.assertEqual(t.failure("a"), 10.0)  # second lockout doubles
        now[0] += 100.0
        for _ in range(3):
            last = t.failure("a")
        self.assertEqual(last, 20.0)  # capped at max_lockout_s
        self.assertAlmostEqual(t.check("a"), 20.0)
        # Memory bound: many fake clients never grow the tables past max_entries.
        t2 = core.AuthThrottle(max_failures=2, max_entries=16, clock=lambda: 0.0)
        for i in range(100):
            t2.failure("c%d" % i)
        self.assertLessEqual(len(t2._failures) + len(t2._locked), 16)

    def test_main_rejects_bad_host_and_port(self):
        self.assertEqual(server.main(["--host", "192.168.0.5:8765", "--port", "8765"]), 2)
        self.assertEqual(server.main(["--host", "127.0.0.1", "--port", "70000"]), 2)
        env = os.environ.get("PADREMOTE_PORT")
        try:
            os.environ["PADREMOTE_PORT"] = "not-a-port"
            self.assertEqual(server._env_port(), core.DEFAULT_PORT)
            os.environ["PADREMOTE_PORT"] = "9000"
            self.assertEqual(server._env_port(), 9000)
            os.environ["PADREMOTE_PORT"] = "99999"
            self.assertEqual(server._env_port(), core.DEFAULT_PORT)
        finally:
            if env is None:
                os.environ.pop("PADREMOTE_PORT", None)
            else:
                os.environ["PADREMOTE_PORT"] = env


class V004HttpTests(unittest.TestCase):
    """Own server so the brute-force lockout test never touches the shared ServerHttpTests one."""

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

    def _raw(self, payload):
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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def test_v004_combo_keys_over_http(self):
        self.backend.calls.clear()
        code, _, raw = self.request("POST", "/api/key", {"action": "combo:ctrl+shift+t"}, token=TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(self.backend.calls[-1], ("key", "combo:ctrl+shift+t"))
        code, _, raw = self.request("POST", "/api/key", {"action": "release_modifiers"}, token=TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(self.backend.calls[-1], ("key", "release_modifiers"))
        code, _, raw = self.request("POST", "/api/key", {"action": "combo:hyper+a"}, token=TOKEN)
        self.assertEqual(code, 400)
        self.assertEqual(json.loads(raw)["error"], "bad_action")

    def test_v004_brute_force_returns_429_with_retry_after(self):
        self.backend.calls.clear()
        codes = []
        for _ in range(10):
            code, _, _ = self.request("GET", "/api/status", headers={core.TOKEN_HEADER: "wrong"})
            codes.append(code)
        self.assertEqual(codes, [401] * 10)
        code, headers, raw = self.request("GET", "/api/status", headers={core.TOKEN_HEADER: "wrong"})
        self.assertEqual(code, 429)
        self.assertEqual(json.loads(raw)["error"], "too_many_attempts")
        retry_after = int(headers.get("retry-after", "0"))
        self.assertGreaterEqual(retry_after, 1)
        self.assertLessEqual(retry_after, 30)
        # While locked out even the correct token is refused before any comparison.
        code, _, raw = self.request("GET", "/api/status", token=TOKEN)
        self.assertEqual(code, 429)
        self.assertEqual(json.loads(raw)["error"], "too_many_attempts")
        code, _, raw = self.request("POST", "/api/mouse/move", {"dx": 1, "dy": 1}, token=TOKEN)
        self.assertEqual(code, 429)
        self.assertEqual(self.backend.calls, [])
        # After the throttle is cleared a good token works and resets the state.
        self.srv.auth_throttle.reset()
        code, _, _ = self.request("GET", "/api/status", token=TOKEN)
        self.assertEqual(code, 200)

    def test_v004_chunked_request_rejected_and_connection_closed(self):
        self.backend.calls.clear()
        head = (
            "POST /api/clipboard HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Content-Type: application/json\r\nTransfer-Encoding: chunked\r\n\r\n" % (self.port, TOKEN)
        )
        body = b"\r\n".join([b"%x" % len(b'{"op":"get"}'), b'{"op":"get"}', b"0", b"", b""])
        raw = self._raw(head.encode("ascii") + body)
        self.assertTrue(raw.startswith(b"HTTP/1.1 400"), raw[:60])
        self.assertIn(b"bad_request", raw)
        # The leftover chunk data was NOT parsed as a second request: the socket is closed.
        self.assertEqual(raw.count(b"HTTP/1.1"), 1)
        self.assertEqual(self.backend.calls, [])
        # The same request without Transfer-Encoding still works.
        code, _, _ = self.request("POST", "/api/clipboard", {"op": "get"}, token=TOKEN)
        self.assertEqual(code, 200)

    def test_v004_static_path_traversal_extra_forms(self):
        for path in (
            "/web/..", "/web/../padremote_server.py", "/setup/../padremote_server.py",
            "/index.html%00", "/./index.html", "/WEB/../x", "/%2e%2e/web/index.html",
            "/..%5cweb/index.html", "/index.html/..", "/web/",
        ):
            code, _, _ = self.request("GET", path)
            self.assertIn(code, (400, 404), path)
        code, _, raw = self.request("GET", "/")
        self.assertEqual(code, 200)
        self.assertIn(b"PadRemote", raw)

    def test_v004_pwa_assets(self):
        _, _, raw = self.request("GET", "/sw.js")
        sw = raw.decode("utf-8")
        self.assertIn("padremote-v1.0.0", sw)
        self.assertNotIn("padremote-v0.0.5", sw)
        _, _, raw = self.request("GET", "/app.js")
        js = raw.decode("utf-8")
        for s in (
            "COMBO_MODIFIERS", "combo:", "release_modifiers", "sendComboKey", "data-combo-key",
            "urlChips", "keyChips", "connLast", "releaseDragLock", "too_many_attempts",
            "keepalive = true", "pagehide",
        ):
            self.assertIn(s, js)
        _, _, raw = self.request("GET", "/")
        html = raw.decode("utf-8")
        for s in (
            'id="modRow"', 'data-mod="ctrl"', 'data-mod="shift"', 'data-mod="alt"', 'data-mod="win"',
            'id="modHint"', 'id="letterGrid"', 'id="keyChips"', 'id="keyChipSelect"', 'id="keyChipAdd"',
            'id="urlChips"', 'id="urlChipAdd"', 'id="connLast"',
        ):
            self.assertIn(s, html)
        _, _, raw = self.request("GET", "/style.css")
        css = raw.decode("utf-8")
        for s in (".mod-row", ".chip-row", ".chip-main", "font-size: 16px"):
            self.assertIn(s, css)


# ------------------------------------------------------------------ Windows backend marshalling


class FakeUser32:
    def __init__(self):
        self.calls = []
        self.send_ok = True
        self.clipboard = None
        self.empty_ok = True
        self.set_ok = True
        # v0.0.4 fault injection: SendInput starts failing from call number fail_from (1-based),
        # and fail_mouse makes only mouse events come back short.
        self.fail_from = None
        self.fail_once_at = None
        self.fail_mouse = False
        self.send_count = 0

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
        self.send_count += 1
        if not self.send_ok:
            return max(0, n - 1)
        if self.fail_from is not None and self.send_count >= self.fail_from:
            return 0
        if self.fail_once_at is not None and self.send_count == self.fail_once_at:
            return 0
        if self.fail_mouse and any(e[0] == "mouse" for e in events):
            return 0
        return n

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

    def GlobalSize(self, handle):
        buf = self.handles.get(handle)
        return len(buf) if buf is not None else 0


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

    # ---- v0.0.4: combos, stuck-modifier release, bounded clipboard ----
    def test_v004_combo_key_events(self):
        self.backend.key("combo:ctrl+shift+t")
        self.assertEqual(
            [(e[1], e[3]) for e in self.events()],
            [(0x11, 0), (0x10, 0), (0x54, 0), (0x54, 2), (0x10, 2), (0x11, 2)],
        )
        self.u.calls.clear()
        self.backend.key("combo:alt+left")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x12, 0), (0x25, 0), (0x25, 2), (0x12, 2)])
        self.u.calls.clear()
        self.backend.key("combo:ctrl+a")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x11, 0), (0x41, 0), (0x41, 2), (0x11, 2)])
        self.u.calls.clear()
        self.backend.key("combo:shift+5")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x10, 0), (0x35, 0), (0x35, 2), (0x10, 2)])
        self.u.calls.clear()
        self.backend.key("combo:win+d")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x5B, 0), (0x44, 0), (0x44, 2), (0x5B, 2)])
        self.u.calls.clear()
        self.backend.key("combo:alt+f4")
        self.assertEqual([(e[1], e[3]) for e in self.events()], [(0x12, 0), (0x73, 0), (0x73, 2), (0x12, 2)])
        self.u.calls.clear()
        with self.assertRaises(core.BackendError):
            self.backend.key("combo:ctrl+ctrl+a")
        with self.assertRaises(core.BackendError):
            self.backend.key("combo:ctrl+")
        self.assertEqual(self.u.calls, [])

    def test_v004_release_modifiers_sends_only_keyups(self):
        self.backend.key("release_modifiers")
        self.assertEqual(
            [(e[1], e[3]) for e in self.events()],
            [(0x10, win.KEYEVENTF_KEYUP), (0x11, win.KEYEVENTF_KEYUP), (0x12, win.KEYEVENTF_KEYUP), (0x5B, win.KEYEVENTF_KEYUP)],
        )

    def test_v004_failed_combo_releases_pressed_modifiers(self):
        # Third SendInput (the 't' key-down) comes back short once → BackendError, but Shift and
        # Ctrl are released in the finally block instead of staying stuck on the PC.
        self.u.fail_once_at = 3
        with self.assertRaises(core.BackendError):
            self.backend.key("combo:ctrl+shift+t")
        ev = [(e[1], e[3]) for e in self.events()]
        self.assertEqual(ev[:2], [(0x11, 0), (0x10, 0)])
        self.assertEqual(ev[-2:], [(0x10, 2), (0x11, 2)])
        self.assertEqual(self.u.send_count, 5)
        # A failure at the very first modifier leaves nothing pressed behind.
        self.u.calls.clear()
        self.u.send_count = 0
        self.u.fail_once_at = 1
        with self.assertRaises(core.BackendError):
            self.backend.key("combo:ctrl+shift+t")
        self.assertEqual(self.u.send_count, 1)
        # A release that fails once is retried inside the finally block, so the combo still
        # completes and every key gets a second key-up sweep (no exception).
        self.u.calls.clear()
        self.u.send_count = 0
        self.u.fail_once_at = 4  # 3 presses ok, the first key-up fails once
        self.backend.key("combo:ctrl+shift+t")
        ev2 = [(e[1], e[3]) for e in self.events()]
        self.assertEqual(self.u.send_count, 10)
        for vk in (0x11, 0x10, 0x54):
            ups = [e for e in ev2 if e[0] == vk and e[1] == win.KEYEVENTF_KEYUP]
            self.assertGreaterEqual(len(ups), 2, hex(vk))

    def test_v004_press_releases_key_when_keyup_fails(self):
        self.u.fail_from = 2  # key-down ok, key-up fails once → one retry, then BackendError
        with self.assertRaises(core.BackendError):
            self.backend.key("enter")
        ev = [(e[1], e[3]) for e in self.events()]
        self.assertEqual(ev[0], (0x0D, 0))
        self.assertEqual(ev[1], (0x0D, win.KEYEVENTF_KEYUP))
        self.assertEqual(self.u.send_count, 3)

    def test_v004_zoom_releases_ctrl_when_wheel_fails(self):
        self.u.fail_mouse = True
        with self.assertRaises(core.BackendError):
            self.backend.zoom(2)
        ev = self.events()
        self.assertEqual(ev[0], ("key", 0x11, 0, 0, self.input_size()))
        self.assertEqual(ev[-1], ("key", 0x11, 0, win.KEYEVENTF_KEYUP, self.input_size()))

    def test_v004_volume_key_released_when_send_fails(self):
        self.u.fail_from = 2
        with self.assertRaises(core.BackendError):
            self.backend.volume(80)
        ev = [(e[1], e[3]) for e in self.events()]
        self.assertEqual(ev[0], (0xAF, 0))
        self.assertEqual(ev[1], (0xAF, win.KEYEVENTF_KEYUP))

    def test_v004_clipboard_size_bound_and_surrogates(self):
        text = "가" * core.MAX_TEXT_CHARS
        self.backend.clipboard_set(text)
        self.assertEqual(len(self.backend.clipboard_get()), core.MAX_TEXT_CHARS)
        self.assertEqual(self.k.freed, [])
        # read_utf16z stops at max_units even when no NUL is inside the scanned part.
        buf = ctypes.create_string_buffer(64)
        ctypes.memmove(buf, "ABCD".encode("utf-16-le"), 8)
        ptr = ctypes.addressof(buf)
        self.assertEqual(win.read_utf16z(ptr, 4), "ABCD")
        self.assertEqual(win.read_utf16z(ptr, 2), "AB")
        # A lone surrogate (JSON \ud800) becomes a replacement character, not invalid UTF-16.
        self.backend.clipboard_set("a\ud800b")
        got = self.backend.clipboard_get()
        self.assertTrue(got.startswith("a") and got.endswith("b"))
        self.assertNotIn("\ud800", got)

    def test_v004_vk_table_covers_combo_keys(self):
        for key in core.COMBO_KEYS.values():
            self.assertIn(key, win.VK, key)
        self.assertEqual(win.VK["m"], 0x4D)
        self.assertEqual(win.VK["a"], 0x41)
        self.assertEqual(win.VK["0"], 0x30)
        self.assertEqual(win.VK["f12"], 0x7B)
        self.assertEqual(win.VK["home"], 0x24)
        self.assertEqual(win.VK["pagedown"], 0x22)
        self.assertIn("release_modifiers", win.KEY_ACTIONS)


# ------------------------------------------------------------------ v0.0.5 security audit tests


class V005CoreTests(unittest.TestCase):
    def setUp(self):
        global BACKEND
        BACKEND = FakeBackend()
        self.b = BACKEND

    # ---- client address / throttle ----
    def test_client_key_normalizes_every_ipv6_form(self):
        same_loopback = ["127.0.0.1", "::ffff:127.0.0.1", "::ffff:7f00:1", "::FFFF:7F00:1", " 127.0.0.1 "]
        for raw in same_loopback:
            self.assertEqual(server.client_key(raw), "127.0.0.1", raw)
            self.assertEqual(core.normalize_client_address(raw), "127.0.0.1", raw)
        for raw in ("::1", "0:0:0:0:0:0:0:1", "::1%lo", "0000:0000:0000:0000:0000:0000:0000:0001"):
            self.assertEqual(server.client_key(raw), "::1", raw)
        self.assertEqual(server.client_key("FE80::1%12"), "fe80::1")
        self.assertEqual(server.client_key("::FFFF:192.168.0.7"), "192.168.0.7")
        self.assertEqual(server.client_key(""), "")
        self.assertEqual(server.client_key(None), "")
        self.assertEqual(server.client_key("Not-An-IP"), "not-an-ip")
        self.assertEqual(len(server.client_key("x" * 500)), 64)

    def test_throttle_shares_one_lockout_across_ipv6_aliases(self):
        now = [100.0]
        t = core.AuthThrottle(max_failures=3, lockout_s=30.0, clock=lambda: now[0])
        for alias in ("::ffff:7f00:1", "127.0.0.1", "::ffff:127.0.0.1"):
            t.failure(server.client_key(alias))
        self.assertEqual(t.failure(server.client_key("127.0.0.1")), 30.0)
        # An alias of the same peer is locked out too (no double budget by switching address family).
        self.assertGreater(t.check(server.client_key("::ffff:7f00:1")), 0.0)
        self.assertEqual(t.check(server.client_key("127.0.0.2")), 0.0)

    def test_throttle_full_table_keeps_backoff_level_and_size_cap(self):
        now = [0.0]
        t = core.AuthThrottle(
            max_failures=1, window_s=60.0, lockout_s=5.0, max_lockout_s=60.0, max_entries=2,
            clock=lambda: now[0])
        self.assertEqual(t.failure("a"), 5.0)  # level 1
        self.assertEqual(t.failure("b"), 5.0)  # level 1, table full
        now[0] += 10.0  # both lockouts expired
        self.assertEqual(t.failure("b"), 10.0)  # second lockout doubles even at a full table
        self.assertEqual(t._size(), 2)
        # Distinct-client cap: flooding many clients never grows the table beyond max_entries.
        t2 = core.AuthThrottle(max_failures=2, max_entries=8, clock=lambda: 0.0)
        for i in range(300):
            t2.failure("c%d" % i)
            if i % 7 == 0:
                t2.failure("c%d" % i)
        self.assertLessEqual(t2._size(), 8)
        # An already-locked client stays locked if failure() is called again concurrently.
        t3 = core.AuthThrottle(max_failures=1, lockout_s=30.0, clock=lambda: 5.0)
        self.assertEqual(t3.failure("x"), 30.0)
        self.assertEqual(t3.failure("x"), 30.0)

    # ---- combo parsing edge cases ----
    def test_combo_parsing_rejects_every_bad_shape(self):
        good = {
            "combo:ctrl+a": ["control", "a"],
            "combo:ctrl+shift+alt+win+pagedown": ["control", "shift", "alt", "win", "pagedown"],
            "combo:win+f12": ["win", "f12"],
            "combo:shift+0": ["shift", "0"],
        }
        for action, names in good.items():
            self.assertEqual(core.parse_combo_action(action), names, action)
        bad = (
            "", "combo:", "combo:+", "combo:++", "combo:+a", "combo:ctrl+", "combo:ctrl++a",
            "combo:ctrl+shift+", "combo:+ctrl+a", "combo:ctrl+shift+alt+win+ctrl+a",
            "combo:ctrl+ctrl+a", "combo:shift+shift+tab", "combo:alt+hyper+a", "combo:ctrl+A",
            "combo:ctrl+TAB", "combo:ctrl+ a", "combo:ctrl+a ", " combo:ctrl+a", "combo: ctrl+a",
            "combo:ctrl+a+b", "combo:ctrl+win", "combo:win", "combo:f1", "combo:ctrl+f1",
            "combo:ctrl+enter+esc", "COMBO:CTRL+A", "combo:ctrl+a\x00", "combo:ctrl+가",
            "combo:" + "+".join(["ctrl"] * 40) + "+a", "x" * 500, "combo:ctrl+" + "a" * 60,
            123, None, ["combo:ctrl+a"], {"action": "combo:ctrl+a"},
        )
        for action in bad:
            self.assertIsNone(core.parse_combo_action(action), repr(action))
            self.assertFalse(core.is_valid_combo_action(action), repr(action))
        # combo_action builder mirrors the same rules and de-duplicates.
        self.assertEqual(core.combo_action("ctrl+ctrl", "a"), "combo:ctrl+a")
        self.assertEqual(core.combo_action("win alt shift ctrl", "f12"), "combo:ctrl+shift+alt+win+f12")
        self.assertIsNone(core.combo_action("ctrl+a", "b"))
        self.assertIsNone(core.combo_action("", ""))
        self.assertIsNone(core.combo_action("ctrl", "a\x00"))
        self.assertIsNone(core.combo_action(7, "a"))
        self.assertEqual(core.parse_combo_action(core.combo_action("ctrl+shift", "pagedown")),
                         ["control", "shift", "pagedown"])

    # ---- clipboard / text bounds ----
    def test_clipboard_and_type_text_reject_non_strings_and_over_limit(self):
        for bad_text in (None, 5, True, 1.5, ["x"], {"a": 1}):
            code, obj = post("/api/clipboard", body={"op": "set", "text": bad_text})
            self.assertEqual(code, 400, repr(bad_text))
            self.assertEqual(obj["error"], "bad_text", repr(bad_text))
            code, obj = post("/api/key", body={"action": "type", "text": bad_text})
            self.assertEqual(code, 400, repr(bad_text))
            self.assertEqual(obj["error"], "bad_text", repr(bad_text))
        for bad_op in (None, 5, ["set"], "SET", "clear", ""):
            code, obj = post("/api/clipboard", body={"op": bad_op})
            self.assertEqual(code, 400, repr(bad_op))
            self.assertEqual(obj["error"], "bad_op", repr(bad_op))
        code, obj = post("/api/clipboard", body={"op": "set", "text": "a" * core.MAX_TEXT_CHARS})
        self.assertEqual(code, 200)
        self.assertEqual(obj["length"], core.MAX_TEXT_CHARS)
        code, obj = post("/api/clipboard", body={"op": "set", "text": "a" * (core.MAX_TEXT_CHARS + 1)})
        self.assertEqual(code, 400)
        self.assertEqual(obj["error"], "too_long")
        # A JSON body over MAX_BODY_BYTES is refused even for the clipboard endpoint.
        huge = b"x" * (core.MAX_BODY_BYTES + 1)
        code, obj = core.dispatch(self.b, "POST", "/api/clipboard", {core.TOKEN_HEADER: TOKEN}, huge, TOKEN)
        self.assertEqual(code, 400)
        self.assertEqual(obj["error"], "invalid_json")
        # Lone surrogate in JSON text is accepted as a string and never crashes the reply encoder.
        code, obj = core.dispatch(
            self.b, "POST", "/api/clipboard", {core.TOKEN_HEADER: TOKEN}, '{"op":"set","text":"\\ud800"}', TOKEN
        )
        self.assertEqual(code, 200)

    # ---- openurl bypass sequences ----
    def test_open_url_rejects_encoded_and_raw_bypass_sequences(self):
        bad = [
            "http://example.com/%0a", "http://example.com/%0d%0a", "http://example.com/%09",
            "http://example.com/%00", "http://example.com/%1f", "http://example.com/%7f",
            "http://example.com/%5c", "http://example.com/%5Cwin",
            "http://example.com/%250a", "http://example.com/%250d%250a", "http://example.com/%25250a",
            "http://example.com/%2509", "http://example.com/%255c", "http://example.com/%25250d%25250a",
            "http://example.com/%e2%80%8b", "http://example.com/%e2%80%ae",
            "http://evil.com%0a.example.com/", "http://example.com%2e.evil/",
            "http://exa%20mple.com/", "http://example.com:８０/", "http://example.com:80:80/",
            "http://exa\tmple.com/", "http://example.com/a\nb", "https://example.com/\u3000x",
            "http://example.com/a\u2028b", "http://example.com\\evil",
        ]
        for raw in bad:
            self.assertIsNone(core.normalize_open_url(raw), repr(raw))
            self.assertFalse(core.is_valid_open_url(raw), repr(raw))
            code, obj = post("/api/openurl", body={"url": raw})
            self.assertEqual(code, 400, repr(raw))
            self.assertEqual(obj["error"], "invalid_url_scheme", repr(raw))
        self.assertEqual([c for c in self.b.calls if c[0] == "open_url"], [])
        # Legitimate percent-encoded spaces and IPv6 literals still open.
        good = {
            "https://example.com/a%20b?q=hello%20world": "https://example.com/a%20b?q=hello%20world",
            "http://[::1]:8765/?token=abc": "http://[::1]:8765/?token=abc",
            "https://example.com/%2520": "https://example.com/%2520",
        }
        for raw, expected in good.items():
            self.assertEqual(core.normalize_open_url(raw), expected, raw)
            code, _ = post("/api/openurl", body={"url": raw})
            self.assertEqual(code, 200, raw)

    # ---- console banner guidance ----
    def test_print_banner_includes_first_run_guidance(self):
        import contextlib
        import io
        buf = io.StringIO()
        backend = win.UnsupportedBackend()
        with contextlib.redirect_stdout(buf):
            server.print_banner("192.168.0.12", 8765, TOKEN, backend, show_qr=False)
        out = buf.getvalue()
        self.assertIn("PadRemote PC server v1.0.0", out)
        self.assertIn("First-run check (v0.0.6)", out)
        self.assertIn("http://192.168.0.12:8765/?token=" + TOKEN, out)
        self.assertIn("Windows Firewall", out)
        self.assertIn("TCP 8765", out)
        # v1.0.0: the setup link follows the bound address (specified host = same address).
        self.assertIn("http://192.168.0.12:8765/setup", out)
        self.assertIn("same Wi-Fi", out)
        self.assertNotIn("127.0.0.1", out)


class V005HttpTests(unittest.TestCase):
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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _raw(self, payload):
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

    def _request(self, method, path, body=None, token=None, headers=None):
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

    def test_duplicate_or_malformed_content_length_rejected(self):
        base = (
            "POST /api/clipboard HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Content-Type: application/json\r\nConnection: close\r\n" % (self.port, TOKEN)
        )
        body = b'{"op":"get"}'
        for header in (
            "Content-Length: %d\r\nContent-Length: %d\r\n" % (len(body), len(body) + 5),
            "Content-Length: %d\r\nContent-Length: %d\r\n" % (len(body), len(body)),
            "Content-Length: +11\r\n",
            "Content-Length: 1_1\r\n",
            "Content-Length: ١١\r\n",  # Arabic-Indic digits: int() accepts them, the wire does not
        ):
            raw = self._raw((base + header + "\r\n").encode("utf-8") + body)
            self.assertTrue(raw.startswith(b"HTTP/1.1 400"), (header, raw[:60]))
            self.assertIn(b"bad_request", raw)
            self.assertEqual(raw.count(b"HTTP/1.1"), 1)
        self.assertEqual([c for c in self.backend.calls if c[0] == "clipboard_get"], [])
        # A normal single Content-Length still works.
        code, _, raw = self._request("POST", "/api/clipboard", {"op": "get"}, token=TOKEN)
        self.assertEqual(code, 200)

    def test_http_clipboard_nonstring_and_openurl_bypass(self):
        code, _, raw = self._request("POST", "/api/clipboard", {"op": "set", "text": 12345}, token=TOKEN)
        self.assertEqual(code, 400)
        self.assertEqual(json.loads(raw)["error"], "bad_text")
        code, _, raw = self._request("POST", "/api/openurl", {"url": "http://example.com/%250d%250a"}, token=TOKEN)
        self.assertEqual(code, 400)
        self.assertEqual(json.loads(raw)["error"], "invalid_url_scheme")
        big = b"x" * (core.MAX_BODY_BYTES + 10)
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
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

    def test_http_pwa_v005_assets(self):
        _, _, raw = self._request("GET", "/sw.js")
        sw = raw.decode("utf-8")
        self.assertIn("padremote-v1.0.0", sw)
        self.assertNotIn("padremote-v0.0.5", sw)
        _, _, raw = self._request("GET", "/app.js")
        js = raw.decode("utf-8")
        for s in ("backupExport", "backupImport", "backupFile", "backupTokens", "buildBackupJson",
                  "applyBackupObject", "normalizeOpenUrl", "%25"):
            self.assertIn(s, js)
        _, _, raw = self._request("GET", "/")
        html = raw.decode("utf-8")
        for s in ('id="backupTokens"', 'id="backupExport"', 'id="backupImport"', 'id="backupFile"'):
            self.assertIn(s, html)
        _, _, raw = self._request("GET", "/style.css")
        css = raw.decode("utf-8")
        for s in ("max-width: 360px", "--muted: #626E7B", "--track: #788A9F", "--choice-stroke: #62738A",
                  "border: 1px solid var(--choice-stroke)"):
            self.assertIn(s, css)


class V005Win32Tests(unittest.TestCase):
    """v0.0.5 Win32 recovery tests (fake user32, same harness as Win32MarshallingTests)."""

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

    def events(self):
        out = []
        for call in self.u.calls:
            if call[0] == "send":
                out.extend(call[3])
        return out

    def test_release_modifiers_tries_all_four_when_one_fails(self):
        self.u.fail_once_at = 1  # first Shift key-up fails once, retry succeeds
        self.backend.release_modifiers()
        ev = [(e[1], e[3]) for e in self.events()]
        self.assertEqual(self.u.send_count, 5)
        self.assertEqual(ev, [
            (0x10, win.KEYEVENTF_KEYUP), (0x10, win.KEYEVENTF_KEYUP),
            (0x11, win.KEYEVENTF_KEYUP), (0x12, win.KEYEVENTF_KEYUP), (0x5B, win.KEYEVENTF_KEYUP),
        ])
        # Even when every SendInput fails, all four modifiers are attempted twice before raising.
        self.u.calls.clear()
        self.u.send_count = 0
        self.u.fail_from = 1
        with self.assertRaises(core.BackendError):
            self.backend.release_modifiers()
        tried = {e[1] for e in self.events() if e[3] == win.KEYEVENTF_KEYUP}
        self.assertEqual(tried, {0x10, 0x11, 0x12, 0x5B})
        self.assertEqual(self.u.send_count, 8)

    def test_utf16_units_replaces_lone_surrogate(self):
        # Python's utf-16 "replace" encoder substitutes '?' for a lone surrogate (same as clipboard_set).
        self.assertEqual(win.utf16_units("a\ud800b"), [0x61, 0x3F, 0x62])
        self.assertEqual(win.utf16_units("A안😀"), [0x41, 0xC548, 0xD83D, 0xDE00])
        self.u.calls.clear()
        self.backend.type_text("a\ud800b")
        units = [e[2] for e in self.events() if e[0] == "key" and (e[3] & win.KEYEVENTF_UNICODE)]
        self.assertEqual(units, [0x61, 0x61, 0x3F, 0x3F, 0x62, 0x62])
        self.assertNotIn(0xD800, units)

    def test_combo_releases_keys_when_sleep_is_interrupted(self):
        class Boom(BaseException):
            pass

        def boom(_s):
            raise Boom()

        win.time = types.SimpleNamespace(sleep=boom)
        with self.assertRaises(Boom):
            self.backend.key("combo:ctrl+shift+t")
        ev = [(e[1], e[3]) for e in self.events()]
        self.assertEqual(ev[:3], [(0x11, 0), (0x10, 0), (0x54, 0)])
        self.assertEqual(ev[-3:], [(0x54, 2), (0x10, 2), (0x11, 2)])

    def test_open_url_wraps_browser_failure_as_backend_error(self):
        saved = win.webbrowser.open
        try:
            def crash(*_a, **_k):
                raise OSError("no browser")

            win.webbrowser.open = crash
            with self.assertRaises(core.BackendError):
                self.backend.open_url("https://example.com")
        finally:
            win.webbrowser.open = saved


# ------------------------------------------------------------------ v0.0.6 regression tests


class V006CoreTests(unittest.TestCase):
    """GET /api/ping, AuthThrottle begin()/finish(), and the pure core rules of v0.0.6."""

    def setUp(self):
        global BACKEND
        BACKEND = FakeBackend()
        self.b = BACKEND

    def test_ping_and_status_report_version_and_capabilities(self):
        hdr = {core.TOKEN_HEADER: TOKEN}
        code, obj = core.dispatch(self.b, "GET", "/api/ping", hdr, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertTrue(obj["ok"])
        self.assertTrue(obj["pong"])
        self.assertEqual(obj["serverVersion"], core.VERSION)
        self.assertEqual(obj["serverVersion"], "1.0.0")
        self.assertEqual(obj["version"], "1.0.0")
        self.assertEqual(obj["apiVersion"], core.API_VERSION)
        for cap in ("ping", "server_version", "status", "combos", "release_modifiers"):
            self.assertIn(cap, obj["capabilities"])
        self.assertEqual(obj["name"], "TEST-PC")
        # Same token / Origin / Host boundary as every other /api route.
        code, obj = core.dispatch(self.b, "GET", "/api/ping", {}, None, TOKEN)
        self.assertEqual(code, 401)
        self.assertEqual(obj["error"], "unauthorized")
        code, obj = core.dispatch(self.b, "POST", "/api/ping", hdr, "{}", TOKEN)
        self.assertEqual(code, 405)
        code, obj = core.dispatch(self.b, "GET", "/api/status", hdr, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(obj["serverVersion"], "1.0.0")
        self.assertIn("ping", obj["capabilities"])
        self.assertEqual(self.b.calls, [])

    def test_throttle_begin_reserves_slots_atomically(self):
        now = [100.0]
        t = core.AuthThrottle(
            max_failures=3, window_s=60.0, lockout_s=30.0, max_lockout_s=120.0, clock=lambda: now[0]
        )
        self.assertEqual(t.begin("a"), 0.0)
        self.assertEqual(t.begin("a"), 0.0)
        self.assertEqual(t.begin("a"), 0.0)
        # Fourth concurrent request sees three slots in flight and is held back.
        self.assertGreater(t.begin("a"), 0.0)
        self.assertEqual(t.begin("b"), 0.0)  # other clients are unaffected
        # A cancelled slot is released without counting as a failure or a success.
        t.cancel("a")
        self.assertEqual(t.begin("a"), 0.0)
        self.assertGreater(t.begin("a"), 0.0)
        # Finishing as failures counts them; the third failure locks the client out.
        self.assertEqual(t.finish("a", True), 0.0)
        self.assertEqual(t.finish("a", True), 0.0)
        lock = t.finish("a", True)
        self.assertEqual(lock, 30.0)
        self.assertAlmostEqual(t.begin("a"), 30.0)
        self.assertGreater(t.begin("a"), 0.0)
        self.assertEqual(t._inflight.get("a"), None)
        # A successful finish clears the client's state and frees its slot.
        t.reset()
        self.assertEqual(t.begin("c"), 0.0)
        self.assertEqual(t.finish("c", True), 0.0)
        self.assertEqual(t._failures.get("c"), [100.0])
        self.assertEqual(t.finish("c", False), 0.0)
        self.assertNotIn("c", t._failures)
        self.assertNotIn("c", t._inflight)

    def test_throttle_expired_failures_pruned_and_live_lockout_kept(self):
        now = [0.0]
        t = core.AuthThrottle(
            max_failures=2, window_s=60.0, lockout_s=30.0, max_lockout_s=300.0, max_entries=2,
            clock=lambda: now[0])
        self.assertEqual(t.failure("a"), 0.0)  # a: one failure at t=0 (expires after 60 s)
        now[0] = 100.0
        self.assertEqual(t.failure("b"), 0.0)
        self.assertEqual(t.failure("b"), 30.0)  # b: locked until t=130 (level 1)
        # A third client arrives while the table is full. The expired failure entry "a" is
        # pruned; the freshly locked "b" must not be evicted (its recency is the lockout start,
        # not until - max_lockout_s).
        self.assertEqual(t.failure("c"), 0.0)
        self.assertGreater(t.check("b"), 0.0)
        self.assertIn("b", t._locked)
        self.assertNotIn("a", t._failures)
        self.assertEqual(t._size(), 2)
        # Concurrent failures for one client lock it exactly once (level 1).
        now2 = [50.0]
        t2 = core.AuthThrottle(max_failures=10, clock=lambda: now2[0])
        results = []
        lock = threading.Lock()
        barrier = threading.Barrier(40)

        def fail():
            barrier.wait()
            r = t2.failure("peer")
            with lock:
                results.append(r)

        threads = [threading.Thread(target=fail) for _ in range(40)]
        for th in threads:
            th.start()
        for th in threads:
            th.join()
        self.assertEqual(t2._locked.get("peer", (0.0, 0))[1], 1)
        self.assertGreater(t2.check("peer"), 0.0)
        # The first 9 wrong attempts count up, the 10th locks out (returns 30), the rest are refused.
        self.assertEqual(len([r for r in results if r == 0.0]), 9)
        self.assertEqual(len([r for r in results if r > 0]), 31)
        # Distinct-client cap holds under concurrency as well.
        now3 = [1.0]
        t3 = core.AuthThrottle(max_failures=2, max_entries=16, clock=lambda: now3[0])
        barrier3 = threading.Barrier(40)

        def fake(i):
            barrier3.wait()
            for k in range(3):
                t3.failure("c%d-%d" % (i, k))

        threads = [threading.Thread(target=fake, args=(i,)) for i in range(40)]
        for th in threads:
            th.start()
        for th in threads:
            th.join()
        self.assertLessEqual(t3._size(), 16)

    def test_parse_json_body_accepts_utf8_bom_and_strips_it(self):
        self.assertEqual(core.parse_json_body(b'\xef\xbb\xbf{"op": "get"}'), {"op": "get"})
        self.assertEqual(core.parse_json_body(b'{"op": "get"}'), {"op": "get"})
        self.assertIsNone(core.parse_json_body(b'\xff\xfe'))
        self.assertEqual(core.parse_json_body('{"text": "한글"}'), {"text": "한글"})

    def test_console_write_survives_ascii_stdout(self):
        import contextlib
        import io

        raw_buf = io.BytesIO()
        ascii_out = io.TextIOWrapper(raw_buf, encoding="ascii", errors="strict", newline="")
        saved = sys.stdout
        try:
            sys.stdout = ascii_out
            server.print_banner("192.168.0.12", 8765, TOKEN, win.UnsupportedBackend(), show_qr=False)
            ascii_out.flush()
        finally:
            sys.stdout = saved
        text = raw_buf.getvalue().decode("ascii")
        self.assertIn("PadRemote PC server v1.0.0", text)
        self.assertIn("Windows Firewall", text)
        self.assertIn("?", text)  # em dash / Korean words replaced, never a crash


class V006HttpTests(unittest.TestCase):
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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _raw(self, payload, timeout=5):
        sock = socket.create_connection(("127.0.0.1", self.port), timeout=timeout)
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

    def _split_response(self, raw):
        head, _, body = raw.partition(b"\r\n\r\n")
        lines = head.split(b"\r\n")
        status = int(lines[0].split(b" ")[1])
        headers = {}
        for line in lines[1:]:
            k, _, v = line.partition(b":")
            headers[k.decode("ascii").strip().lower()] = v.decode("utf-8").strip()
        return status, headers, body

    def _request(self, method, path, body=None, token=None, headers=None, raw_body=None, content_type=None):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        hdrs = dict(headers or {})
        if token is not None:
            hdrs[core.TOKEN_HEADER] = token
        data = None
        if raw_body is not None:
            data = raw_body
            if content_type is not None:
                hdrs["Content-Type"] = content_type
        elif body is not None:
            data = json.dumps(body).encode("utf-8")
            hdrs["Content-Type"] = content_type or "application/json"
        conn.request(method, path, body=data, headers=hdrs)
        res = conn.getresponse()
        raw = res.read()
        out_headers = {k.lower(): v for k, v in res.getheaders()}
        conn.close()
        return res.status, out_headers, raw

    # ---- HEAD: same headers, never a body ----
    def test_head_requests_have_headers_but_no_body(self):
        cases = [
            ("GET", "/api/status", "HEAD", "/api/status", TOKEN),
            ("GET", "/api/ping", "HEAD", "/api/ping", TOKEN),
            ("GET", "/", "HEAD", "/", None),
            ("GET", "/nope.txt", "HEAD", "/nope.txt", None),
            ("GET", "/setup", "HEAD", "/setup", None),
        ]
        for _gm, gpath, hmethod, hpath, tok in cases:
            gcode, ghead, gbody = self._request("GET", gpath, token=tok)
            hcode, hhead, hbody = self._request(hmethod, hpath, token=tok)
            self.assertEqual(hcode, gcode, hpath)
            self.assertEqual(hbody, b"", "HEAD body must be empty: " + hpath)
            self.assertEqual(hhead.get("content-length"), ghead.get("content-length"), hpath)
            self.assertEqual(hhead.get("content-type"), ghead.get("content-type"), hpath)
            if hcode == 200 and gpath.startswith("/api/"):
                self.assertGreater(int(ghead["content-length"]), 0)

    def test_head_keepalive_connection_stays_in_sync(self):
        sock = socket.create_connection(("127.0.0.1", self.port), timeout=5)
        try:
            req = (
                "HEAD /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n\r\n"
                "GET /api/ping HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\nConnection: close\r\n\r\n"
                % (self.port, TOKEN, self.port, TOKEN)
            )
            sock.sendall(req.encode("ascii"))
            data = b""
            while True:
                part = sock.recv(4096)
                if not part:
                    break
                data += part
        finally:
            sock.close()
        # Two complete responses; the HEAD body was not written into the next response.
        self.assertEqual(data.count(b"HTTP/1.1 200"), 2, data[:200])
        first, _, rest = data.partition(b"HTTP/1.1 200")
        # After the first header block the next bytes must begin with the second status line.
        head_end = rest.find(b"\r\n\r\n")
        self.assertTrue(rest[head_end + 4:].startswith(b"HTTP/1.1 200"), rest[head_end + 4:head_end + 30])

    # ---- 31+ digit Content-Length → 413 ----
    def test_long_content_length_answers_413(self):
        self.backend.calls.clear()
        for value in (
            "9" * 31,
            "9999999999999999999999999999999999999999",
            "0" * 30 + "2000000",
            "9" * 5000,  # > Python's default int() digit limit (4300)
        ):
            base = (
                "POST /api/clipboard HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
                "Content-Type: application/json\r\nContent-Length: %s\r\nConnection: close\r\n\r\n"
                % (self.port, TOKEN, value)
            )
            raw = self._raw(base.encode("ascii") + b'{"op":"get"}')
            status, headers, body = self._split_response(raw)
            self.assertEqual(status, 413, value[:40])
            self.assertEqual(json.loads(body)["error"], "payload_too_large")
            self.assertEqual(headers.get("connection"), "close")
            self.assertEqual(raw.count(b"HTTP/1.1"), 1)
        self.assertEqual([c for c in self.backend.calls if c[0] == "clipboard_get"], [])
        # A normal single Content-Length still works.
        code, _, _ = self._request("POST", "/api/clipboard", {"op": "get"}, token=TOKEN)
        self.assertEqual(code, 200)

    # ---- UTF-8 without a charset label (and with BOM) ----
    def test_utf8_body_without_charset_label(self):
        self.backend.calls.clear()
        payload = json.dumps({"action": "type", "text": "한글 테스트 😀 café"}, ensure_ascii=False).encode("utf-8")
        code, headers, raw = self._request(
            "POST", "/api/key", token=TOKEN, raw_body=payload, content_type="application/json"
        )
        self.assertEqual(code, 200)
        self.assertEqual(self.backend.calls[-1], ("type", "한글 테스트 😀 café"))
        self.assertEqual(headers.get("content-type"), "application/json; charset=utf-8")
        # No Content-Type at all is still UTF-8.
        payload = json.dumps({"op": "set", "text": "안녕"}, ensure_ascii=False).encode("utf-8")
        code, _, _ = self._request("POST", "/api/clipboard", token=TOKEN, raw_body=payload)
        self.assertEqual(code, 200)
        self.assertEqual(self.backend.clipboard, "안녕")
        # A leading UTF-8 BOM is tolerated; invalid UTF-8 is still a clean 400.
        bom = b'\xef\xbb\xbf' + json.dumps({"op": "get"}, ensure_ascii=False).encode("utf-8")
        code, _, raw = self._request("POST", "/api/clipboard", token=TOKEN, raw_body=bom, content_type="application/json")
        self.assertEqual(code, 200)
        self.assertEqual(json.loads(raw.decode("utf-8"))["text"], "안녕")
        code, _, raw = self._request(
            "POST", "/api/clipboard", token=TOKEN, raw_body=b'{"op":"set","text":"\xff\xfe"}',
            content_type="application/json")
        self.assertEqual(code, 400)
        self.assertEqual(json.loads(raw)["error"], "invalid_json")

    # ---- /api/ping over HTTP ----
    def test_ping_over_http_and_token_guard(self):
        code, _, raw = self._request("GET", "/api/ping")
        self.assertEqual(code, 401)
        code, headers, raw = self._request("GET", "/api/ping", token=TOKEN)
        self.assertEqual(code, 200)
        obj = json.loads(raw.decode("utf-8"))
        self.assertTrue(obj["ok"] and obj["pong"])
        self.assertEqual(obj["serverVersion"], "1.0.0")
        self.assertIn("ping", obj["capabilities"])
        self.assertEqual(headers.get("content-type"), "application/json; charset=utf-8")
        # Cross-site Origin is refused with 403, like the other /api routes (no CORS relaxation).
        code, _, _ = self._request("GET", "/api/ping", token=TOKEN, headers={"Origin": "http://evil.example"})
        self.assertEqual(code, 403)


class V006ConcurrencyTests(unittest.TestCase):
    """Slow-dispatch HTTP burst: concurrent wrong tokens stay bounded by max_failures."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def test_concurrent_wrong_tokens_limited_to_max_failures(self):
        import time

        original = core.dispatch
        tried = []
        tried_lock = threading.Lock()

        def slow_dispatch(backend, method, path, headers, body, token, query=None, pairing=None):
            with tried_lock:
                tried.append(path)
            time.sleep(0.05)  # widen the old check()→failure() race window
            return original(backend, method, path, headers, body, token, query, pairing)

        core.dispatch = slow_dispatch
        try:
            n = 25
            barrier = threading.Barrier(n)
            statuses = []
            lock = threading.Lock()

            def attempt(i):
                conn = None
                try:
                    conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=10)
                    barrier.wait()
                    conn.request("GET", "/api/status", headers={core.TOKEN_HEADER: "wrong%d" % i})
                    res = conn.getresponse()
                    res.read()
                    with lock:
                        statuses.append(res.status)
                except Exception as exc:  # pragma: no cover - diagnostic
                    with lock:
                        statuses.append(type(exc).__name__)
                finally:
                    if conn:
                        conn.close()

            threads = [threading.Thread(target=attempt, args=(i,)) for i in range(n)]
            for t in threads:
                t.start()
            for t in threads:
                t.join()
        finally:
            core.dispatch = original
        self.assertEqual(statuses.count(401), 10, statuses)
        self.assertEqual(statuses.count(429), n - 10, statuses)
        self.assertEqual(len(tried), 10)  # exceeded attempts never reached dispatch/token compare
        self.assertGreater(self.srv.auth_throttle.check("127.0.0.1"), 0.0)


class V006Win32RaceTests(unittest.TestCase):
    """combo: / release_modifiers serialization across request threads (v0.0.6)."""

    def setUp(self):
        self._saved = (win._user32, win._kernel32, win._powrprof, win.time)
        self.u = FakeUser32()
        self.k = FakeKernel32()
        self.p = FakePowrprof()
        win._user32, win._kernel32, win._powrprof = self.u, self.k, self.p
        self.backend = win.WindowsBackend()

    def tearDown(self):
        win._user32, win._kernel32, win._powrprof, win.time = self._saved

    def _key_events(self):
        out = []
        for call in list(self.u.calls):
            if call[0] == "send":
                out.extend(call[3])
        return out

    def test_release_modifiers_waits_for_inflight_combo(self):
        entered = threading.Event()
        proceed = threading.Event()
        real_sleep = win.time.sleep

        def fake_sleep(_s):
            if not entered.is_set():
                entered.set()
                proceed.wait(5)

        win.time = types.SimpleNamespace(sleep=fake_sleep)
        errors = []
        del real_sleep

        def run_combo():
            try:
                self.backend.key("combo:ctrl+shift+t")
            except BaseException as exc:  # pragma: no cover
                errors.append(exc)

        def run_release():
            try:
                self.backend.release_modifiers()
            except BaseException as exc:  # pragma: no cover
                errors.append(exc)

        a = threading.Thread(target=run_combo)
        a.start()
        self.assertTrue(entered.wait(5))
        # While the combo is mid-sequence (Ctrl, Shift, T held down), release_modifiers must wait.
        before = len(self._key_events())
        b = threading.Thread(target=run_release)
        b.start()
        time.sleep(0.08)
        self.assertEqual(len(self._key_events()), before, "release_modifiers interleaved into a combo")
        self.assertEqual([(e[1], e[3]) for e in self._key_events()][:3],
                         [(0x11, 0), (0x10, 0), (0x54, 0)])
        proceed.set()
        a.join(5)
        b.join(5)
        self.assertFalse(a.is_alive() or b.is_alive())
        self.assertEqual(errors, [])
        ev = [(e[1], e[3]) for e in self._key_events()]
        # combo: Ctrl down, Shift down, T down, T up, Shift up, Ctrl up — then release_modifiers'
        # four key-ups (Shift, Ctrl, Alt, Win).
        self.assertEqual(ev[:6], [(0x11, 0), (0x10, 0), (0x54, 0), (0x54, 2), (0x10, 2), (0x11, 2)])
        self.assertEqual(ev[6:], [(0x10, 2), (0x11, 2), (0x12, 2), (0x5B, 2)])
        self.assertEqual(len(ev), 10)

    def test_two_threads_interleaving_is_serialized_for_clicks(self):
        # A button-down and button-up held by another request must not be split by a second click.
        release = threading.Event()
        first_sleep = [True]

        def fake_sleep(_s):
            if first_sleep[0]:
                first_sleep[0] = False
                release.wait(5)

        win.time = types.SimpleNamespace(sleep=fake_sleep)
        holder = threading.Thread(target=lambda: self.backend.click("left", 1))
        other = threading.Thread(target=lambda: self.backend.click("right", 1))
        try:
            holder.start()
            time.sleep(0.05)
            other.start()
            time.sleep(0.05)
            # Only the left button-down has been sent so far; the right click waits for the lock.
            events = [e for c in list(self.u.calls) if c[0] == "send" for e in c[3]]
            self.assertEqual([(e[0], e[1]) for e in events], [("mouse", win.MOUSE_LEFT_DOWN)])
        finally:
            release.set()
        holder.join(5)
        other.join(5)
        self.assertFalse(holder.is_alive() or other.is_alive())
        events = [e for c in list(self.u.calls) if c[0] == "send" for e in c[3]]
        self.assertEqual(
            [(e[0], e[1]) for e in events],
            [
                ("mouse", win.MOUSE_LEFT_DOWN),
                ("mouse", win.MOUSE_LEFT_UP),
                ("mouse", win.MOUSE_RIGHT_DOWN),
                ("mouse", win.MOUSE_RIGHT_UP),
            ],
        )


# ------------------------------------------------------------------ v0.0.6 PWA tests (quickjs)


try:
    import quickjs  # optional: PWA JavaScript runs in a quickjs sandbox when available
except Exception:  # pragma: no cover
    quickjs = None


PWA_PRELUDE = r"""
var __els = {};
var __store = {};
var __listeners = {};
var __docHidden = false;
var __blobs = [];
var __fetchQueue = [];
var __copied = "";
function makeEl(id) {
  var _value = "";
  var el = {
    id: id, textContent: "", hidden: false, checked: false, innerHTML: "", disabled: false,
    style: new Proxy({}, {get: function(){ return function(){}; }, set: function(){ return true; }}),
    classList: {toggle:function(){}, add:function(){}, remove:function(){}, contains:function(){return false;}},
    addEventListener: function(ev, fn){ (__listeners[id + ":" + ev] = __listeners[id + ":" + ev] || []).push(fn); },
    removeEventListener: function(){},
    getAttribute: function(){ return ""; }, setAttribute: function(){}, removeAttribute: function(){},
    appendChild: function(){}, removeChild: function(){}, querySelectorAll: function(){ return []; },
    querySelector: function(){ return makeEl("q"); }, focus: function(){}, select: function(){}, setSelectionRange: function(){},
    closest: function(){ return null; }, parentNode: null, click: function(){},
    files: null, dataset: {}
  };
  Object.defineProperty(el, "value", {
    get: function(){ return _value; },
    set: function(v){ _value = (v === null || v === undefined) ? "" : String(v); },
    enumerable: true, configurable: true
  });
  return el;
}
var document = new Proxy({}, {
  get: function(t, p) {
    if (p === 'getElementById') return function(id){ if (!__els[id]) __els[id] = makeEl(id); return __els[id]; };
    if (p === 'querySelectorAll') return function(){ return []; };
    if (p === 'querySelector') return function(){ return makeEl('q'); };
    if (p === 'createElement') return function(tag){ return makeEl('created-' + tag); };
    if (p === 'documentElement') return makeEl('html');
    if (p === 'body') return makeEl('body');
    if (p === 'addEventListener') return function(ev, fn){ (__listeners['document:' + ev] = __listeners['document:' + ev] || []).push(fn); };
    if (p === 'hidden') return __docHidden;
    if (p === 'visibilityState') return 'visible';
    return makeEl(String(p));
  }
});
var localStorage = {
  getItem: function(k){ return Object.prototype.hasOwnProperty.call(__store, k) ? __store[k] : null; },
  setItem: function(k,v){ __store[k] = String(v); },
  removeItem: function(k){ delete __store[k]; }
};
var __replaceStateCalls = [];
var location = { search: "", hostname: "", port: "", pathname: "/", href: "http://127.0.0.1:8765/", replaceState: function(){} };
var history = { replaceState: function(a, b, c){ __replaceStateCalls.push(String(c)); } };
var navigator = { userAgent: "test" };
var window = {
  isSecureContext: false, performance: { now: function(){ return 0; } },
  innerWidth: 390, innerHeight: 844,
  addEventListener: function(ev, fn){ (__listeners['window:' + ev] = __listeners['window:' + ev] || []).push(fn); }, matchMedia: function(){ return {matches:false, addEventListener:function(){}}; },
  scrollTo: function(){}, setTimeout: setTimeout, clearTimeout: clearTimeout,
  location: location, navigator: navigator, document: document, history: history
};
var self = window;
function URLSearchParams(s){
  this.get = function(k){
    var parts = String(s || "").replace(/^\?/, "").split("&");
    for (var i = 0; i < parts.length; i++) {
      if (!parts[i]) continue;
      var eq = parts[i].indexOf("=");
      var key = eq < 0 ? parts[i] : parts[i].slice(0, eq);
      var val = eq < 0 ? "" : parts[i].slice(eq + 1);
      try { key = decodeURIComponent(key.replace(/\+/g, " ")); val = decodeURIComponent(val.replace(/\+/g, " ")); } catch (e) {}
      if (key === k) return val;
    }
    return null;
  };
}
function Blob(parts, opts){ this.text = parts.join(""); this.type = opts && opts.type; __blobs.push(this.text); }
function URL(input) {
  var m = /^([a-zA-Z][a-zA-Z0-9+.-]*):\/\/([^\/?#]*)([^?#]*)(\?[^#]*)?(#.*)?$/.exec(String(input));
  if (!m) throw new TypeError("Invalid URL");
  this.protocol = m[1].toLowerCase() + ":";
  var authority = m[2], userinfo = "";
  var at = authority.lastIndexOf("@");
  if (at >= 0) { userinfo = authority.slice(0, at); authority = authority.slice(at + 1); }
  var username = "", password = "";
  if (userinfo) { var c = userinfo.indexOf(":"); if (c >= 0) { username = userinfo.slice(0, c); password = userinfo.slice(c + 1); } else { username = userinfo; } }
  this.username = username; this.password = password;
  var host = authority, port = "";
  var pm = /^(.*):(\d*)$/.exec(authority);
  if (pm && authority.indexOf("]") < authority.length - 1) { host = pm[1]; port = pm[2]; }
  this.hostname = host.toLowerCase(); this.port = port;
  this.host = this.hostname + (port ? ":" + port : "");
  this.pathname = m[3] || "/"; this.search = m[4] || ""; this.hash = m[5] || "";
  this.href = this.protocol + "//" + authority + this.pathname + this.search + this.hash;
}
URL.createObjectURL = function(){ return "blob:x"; };
URL.revokeObjectURL = function(){};
var fetch = function(path, opts){
  if ((path === "/api/ping" || path === "/api/status") && __fetchQueue.length) {
    var r = __fetchQueue.shift();
    return Promise.resolve({ ok: r.status < 400, status: r.status, json: function(){ return Promise.resolve(r.data || {}); } });
  }
  return Promise.resolve({ ok:true, status:200, json:function(){ return Promise.resolve({ok:true}); } });
};
var setTimeout = function(){ return 1; };
var clearTimeout = function(){};
var performance = window.performance;
function FileReader(){ this.result = null; this.onload = null; this.onerror = null; }
FileReader.prototype.readAsText = function(file){ this.result = file.text; if (this.onload) this.onload({ target: this }); };
"""


class PwaSandbox:
    """Loads the real pc-server/web/app.js in quickjs with a tiny stub DOM."""

    def __init__(self, conn=None, store=None, fetch_queue=None, secure_context=False, search="", hash_fragment="",
                 hostname=None, port=None, protocol=None):
        self.ctx = quickjs.Context()
        self.ctx.eval(PWA_PRELUDE)
        # v1.0.0: a pairing link / QR opens the PWA with ?token=... — let tests load app.js with it.
        if search:
            self.ctx.eval("location.search = %s;" % json.dumps(search))
        # v1.0.0: fragment pairs (#token=...) — let tests load app.js with a location.hash too.
        if hash_fragment:
            self.ctx.eval("location.hash = %s;" % json.dumps(hash_fragment))
        # v1.0.0: https/localhost secure context (the prelude defaults to a plain http:// LAN page).
        if secure_context:
            self.ctx.eval("window.isSecureContext = true;")
        # v1.0.0: tests can simulate the origin's hostname / port / protocol (default-port links).
        if hostname is not None:
            self.ctx.eval("location.hostname = %s;" % json.dumps(hostname))
        if port is not None:
            self.ctx.eval("location.port = %s;" % json.dumps(port))
        if protocol is not None:
            self.ctx.eval("location.protocol = %s;" % json.dumps(protocol))
        if conn is not None:
            self.ctx.eval("__store['padremote.conn'] = " + json.dumps(json.dumps(conn)) + ";")
        for key, value in (store or {}).items():
            self.ctx.eval("__store[%s] = %s;" % (json.dumps("padremote." + key), json.dumps(json.dumps(value))))
        for item in fetch_queue or []:
            self.ctx.eval("__fetchQueue.push(%s);" % json.dumps(item))
        self.ctx.eval(server_static("app.js"))

    def drain(self, rounds=100):
        for _ in range(rounds):
            if not self.ctx.execute_pending_job():
                break

    def click(self, listener):
        self.ctx.eval("__listeners[%s][0]();" % json.dumps(listener))
        self.drain()

    def import_backup(self, text):
        payload = {"target": {"files": [{"size": len(text.encode("utf-8")), "text": text}], "value": ""}}
        self.ctx.eval("__els['backupFile'].value = '';")
        self.ctx.eval(
            "__listeners['backupFile:change'][0](%s);" % json.dumps(payload)
        )
        self.drain()

    def export_backup(self, include_tokens=False):
        self.ctx.eval(
            "document.getElementById('backupTokens').checked = %s;"
            % ("true" if include_tokens else "false")
        )
        self.click("backupExport:click")
        return json.loads(self.ctx.eval("__blobs[__blobs.length - 1]"))

    def stored(self, key):
        raw = self.ctx.eval("__store[%s]" % json.dumps("padremote." + key))
        return json.loads(raw) if raw is not None else None

    def el(self, element_id):
        key = json.dumps(element_id)
        if not self.ctx.eval("!!__els[%s]" % key):
            return {"text": "", "hidden": True, "value": ""}
        return {
            "text": self.ctx.eval("__els[%s].textContent" % key),
            "hidden": self.ctx.eval("__els[%s].hidden" % key),
            "value": self.ctx.eval("__els[%s].value" % key),
        }

    def enable_clipboard(self):
        """Makes copyTextCompat() capture into __copied instead of touching a DOM textarea."""
        self.ctx.eval(
            "window.isSecureContext = true;"
            "navigator.clipboard = { writeText: function(t){ __copied = String(t); return Promise.resolve(); } };"
        )

    def copied(self):
        return self.ctx.eval("__copied")


def server_static(name):
    with open(os.path.join(SERVER_DIR, "web", name), "r", encoding="utf-8") as f:
        return f.read()


def android_style_backup():
    """The exact JSON shape RemoteBackup.exportJson writes on Android (token-free)."""
    return json.dumps({
        "app": "PadRemote",
        "version": 1,
        "exportedAt": 1798230000000,
        "includeTokens": False,
        "profiles": [
            {"id": "pc1", "label": "집 PC", "host": "192.168.0.12", "port": 8765, "token": "", "mac": "AA:BB:CC:DD:EE:FF"},
            {"id": "pc2", "label": "회사 PC", "host": "10.0.0.7", "port": 9000, "token": "", "mac": ""},
            {"id": "bad", "label": "잘못", "host": "bad host!", "port": 8765, "token": "", "mac": ""},
        ],
        "urlChips": [
            {"label": "유튜브", "url": "https://youtube.com"},
            {"label": "중복", "url": "https://youtube.com"},
            {"label": "위험", "url": "file:///C:/Windows/calc.exe"},
        ],
        "keyChips": [
            {"label": "저장", "action": "ctrl_s"},
            {"label": "수정 키 해제", "action": "release_modifiers"},
            {"label": "이상한 동작", "action": "format_disk"},
        ],
        "settings": {"cursorSens": 160, "scrollSens": 80, "tapClick": False, "naturalScroll": False, "haptics": False},
    }, ensure_ascii=False)


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V006PwaTests(unittest.TestCase):
    def test_pwa_imports_android_backup_and_reports_summary(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "existingtoken1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        box.import_backup(android_style_backup())
        # Connection: same host keeps the existing token (token-free backup never breaks login).
        stored_conn = box.stored("conn")
        self.assertEqual(stored_conn["host"], "192.168.0.12")
        self.assertEqual(stored_conn["port"], 8765)
        self.assertEqual(stored_conn["token"], "existingtoken1234567890")
        # URL chip: Android's https URL is accepted; duplicate + file:// are skipped.
        urls = box.stored("urlChips")
        self.assertEqual(len(urls), 1)
        self.assertTrue(urls[0]["url"].startswith("https://youtube.com"))
        # Key chips include release_modifiers (Android Pin menu exports it too).
        keys = box.stored("keyChips")
        self.assertEqual([c["action"] for c in keys], ["ctrl_s", "release_modifiers"])
        # Settings roundtrip.
        settings = box.stored("settings")
        self.assertEqual(settings["cursorSens"], 160)
        self.assertEqual(settings["scrollSens"], 80)
        self.assertFalse(settings["tapClick"])
        self.assertFalse(settings["naturalScroll"])
        self.assertFalse(settings["haptics"])
        # Result note + toast show added / updated / skipped with reasons.
        result = box.el("backupResult")
        self.assertFalse(result["hidden"])
        self.assertIn("PC 프로필 — 추가 0 · 갱신 1 · 건너뜀 2", result["text"])
        self.assertIn("URL 칩 — 추가 1 · 갱신 0 · 건너뜀 2", result["text"])
        self.assertIn("단축키 칩 — 추가 2 · 갱신 0 · 건너뜀 1", result["text"])
        self.assertIn("건너뜀 사유 — 잘못된 항목 3 · 중복 1 · 상한 초과 1", result["text"])
        self.assertIn("트랙패드 설정 5개", result["text"])
        self.assertIn("건너뜀 5개", box.el("toast")["text"])

    def test_pwa_export_matches_android_backup_shape_and_roundtrips(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "0.0.6", "serverCompat": "ok"}
        box2 = PwaSandbox(conn, store={
            "urlChips": [{"label": "유튜브", "url": "https://youtube.com/"}],
            "keyChips": [{"label": "저장", "action": "ctrl_s"}],
            "settings": {"theme": "system", "cursorSens": 160, "scrollSens": 80, "tapClick": False,
                         "naturalScroll": False, "haptics": False, "dockGlass": 50, "cardGlass": 20},
        })
        out = box2.export_backup(include_tokens=False)
        self.assertEqual(out["app"], "PadRemote")
        self.assertEqual(out["version"], 1)
        self.assertEqual([p["id"] for p in out["profiles"]], ["current"])
        self.assertEqual(set(out["profiles"][0].keys()), {"id", "label", "host", "port", "token", "mac"})
        self.assertEqual(out["profiles"][0]["host"], "192.168.0.12")
        self.assertEqual(out["profiles"][0]["port"], 8765)
        self.assertEqual(out["profiles"][0]["token"], "")  # token excluded by default
        self.assertEqual(out["includeTokens"], False)
        self.assertEqual(out["urlChips"], [{"label": "유튜브", "url": "https://youtube.com/"}])
        self.assertEqual(out["keyChips"], [{"label": "저장", "action": "ctrl_s"}])
        self.assertEqual(set(out["settings"].keys()), {"cursorSens", "scrollSens", "tapClick", "naturalScroll", "haptics"})
        self.assertEqual(out["settings"]["cursorSens"], 160)
        self.assertFalse(out["settings"]["tapClick"])
        # Export with tokens opt-in writes the token.
        out_tok = box2.export_backup(include_tokens=True)
        self.assertEqual(out_tok["profiles"][0]["token"], "tok-abcdef1234567890")
        self.assertTrue(out_tok["includeTokens"])
        # Roundtrip: PWA export into a fresh PWA import reproduces the same chips/settings.
        fresh = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False, "pcName": "", "serverVersion": "", "serverCompat": ""})
        fresh.import_backup(json.dumps(out, ensure_ascii=False))
        self.assertEqual(fresh.stored("conn")["host"], "192.168.0.12")
        self.assertEqual(fresh.stored("conn")["token"], "")  # token-free: unconfigured, not stolen
        self.assertEqual([c["url"] for c in fresh.stored("urlChips")], ["https://youtube.com/"])
        self.assertEqual([c["action"] for c in fresh.stored("keyChips")], ["ctrl_s"])
        self.assertEqual(fresh.stored("settings")["cursorSens"], 160)

    def test_pwa_server_compat_notice_for_old_and_new_server(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        # Old 0.0.5 server: /api/status has only "version" and /api/ping answers 405.
        old = PwaSandbox(conn)
        old.ctx.eval(
            "__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'0.0.5', features:['mouse']}});"
            "__fetchQueue.push({status:405, data:{ok:false, error:'method_not_allowed'}});"
        )
        old.click("connTest:click")
        stored = old.stored("conn")
        self.assertEqual(stored["serverVersion"], "0.0.5")
        self.assertEqual(stored["serverCompat"], "outdated")
        note = old.el("serverCompat")
        self.assertFalse(note["hidden"])
        self.assertIn("0.0.5", note["text"])
        self.assertIn("0.0.6", note["text"])
        self.assertIn("/api/ping", note["text"])
        # New 0.0.6 server: /api/ping reports serverVersion + capabilities → no warning.
        new = PwaSandbox(conn)
        new.ctx.eval(
            "__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'0.0.6', serverVersion:'0.0.6', apiVersion:1, capabilities:['ping'], features:['mouse']}});"
            "__fetchQueue.push({status:200, data:{ok:true, pong:true, name:'HOME-PC', serverVersion:'0.0.6', apiVersion:1, capabilities:['ping'], features:['mouse']}});"
        )
        new.click("connTest:click")
        stored_new = new.stored("conn")
        self.assertEqual(stored_new["serverVersion"], "0.0.6")
        self.assertEqual(stored_new["serverCompat"], "ok")
        self.assertTrue(new.el("serverCompat")["hidden"])

    def test_pwa_v006_static_assets_and_360px_rules(self):
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.0.6", sw)
        js = server_static("app.js")
        for token in ("/api/ping", "MIN_SERVER_COMPAT", "probeServerCompat", "noteServerVersion",
                      "serverCompat", "mergeImportedChips", "backupResult", "backupSummaryText",
                      "release_modifiers"):
            self.assertIn(token, js, token)
        html = server_static("index.html")
        for token in ('id="serverCompat"', 'id="backupResult"', 'id="backupTokens"'):
            self.assertIn(token, html, token)
        css = server_static("style.css")
        for token in (".compat-note", ".backup-result", "--track: #61728A", "@media (max-width: 360px)",
                      "flex-wrap: wrap", "overflow-wrap: anywhere"):
            self.assertIn(token, css, token)
        # The 360px block mentions the new cards and the toast.
        block = css[css.index("@media (max-width: 360px)"):]
        block = block[:block.index("}\n}")] if "}\n}" in block else block
        for token in (".compat-note", ".backup-result", ".toast", ".slider-head"):
            self.assertIn(token, css[css.index("@media (max-width: 360px)"):], token)


class V006ContrastTests(unittest.TestCase):
    """WCAG 2.1 contrast audit for the shipped PWA CSS and Android palette (v0.0.6)."""

    @staticmethod
    def _lum(hex_color):
        h = hex_color.lstrip("#")[-6:]
        r, g, b = [int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]

        def f(c):
            return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4

        return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)

    @classmethod
    def ratio(cls, a, b):
        la, lb = cls._lum(a), cls._lum(b)
        if la < lb:
            la, lb = lb, la
        return (la + 0.05) / (lb + 0.05)

    def _pwa_vars(self, dark):
        css = server_static("style.css")
        block = css[css.index('html[data-theme="dark"]'):] if dark else css[css.index(":root"):css.index('html[data-theme="dark"]')]
        block = block[:block.index("}")]
        out = {}
        for m in re.finditer(r"--([a-z0-9-]+):\s*(#[0-9A-Fa-f]{6})", block):
            out[m.group(1)] = m.group(2)
        return out

    def _android_vars(self, dark):
        path = os.path.join(SERVER_DIR, "..", "res", "values-night" if dark else "values", "colors.xml")
        with open(path, "r", encoding="utf-8") as f:
            text = f.read()
        out = {}
        for m in re.finditer(r'<color name="([a-z0-9_]+)">#FF([0-9A-Fa-f]{6})</color>', text):
            out[m.group(1)] = "#" + m.group(2)
        return out

    def _check_palette(self, label, c, bg_key, high_key):
        text_pairs = [
            ("text", bg_key), ("text", high_key), ("text-2", bg_key), ("muted", bg_key), ("muted", high_key),
            ("primary", bg_key), ("primary", "primary-container"), ("on-primary", "primary"),
            ("on-primary-container", "primary-container"), ("success", "success-container"),
            ("danger", "danger-container"), ("warning", "warning-container"),
        ]
        for fg, bg in text_pairs:
            if fg not in c or bg not in c:
                continue
            r = self.ratio(c[fg], c[bg])
            self.assertGreaterEqual(r, 4.5, "%s text contrast %s on %s = %.2f" % (label, fg, bg, r))
        nontext_pairs = [("choice-stroke", "choice-fill"), ("choice-stroke", bg_key), ("choice-stroke", high_key),
                         ("track", bg_key), ("track", high_key)]
        for fg, bg in nontext_pairs:
            if fg not in c or bg not in c:
                continue
            r = self.ratio(c[fg], c[bg])
            self.assertGreaterEqual(r, 3.0, "%s non-text contrast %s on %s = %.2f" % (label, fg, bg, r))

    def test_pwa_contrast_light_and_dark(self):
        self._check_palette("pwa light", self._pwa_vars(False), "bg", "surface-high")
        self._check_palette("pwa dark", self._pwa_vars(True), "bg", "surface-high")

    def test_android_contrast_light_and_dark(self):
        light = self._android_vars(False)
        dark = self._android_vars(True)
        # Android names differ slightly from the PWA CSS variables.
        def norm(c):
            return {
                "text": c.get("op_text"), "text-2": c.get("op_text_secondary"), "muted": c.get("op_text_muted"),
                "primary": c.get("op_primary"), "on-primary": c.get("op_on_primary"),
                "primary-container": c.get("op_primary_container"),
                "on-primary-container": c.get("op_on_primary_container"),
                "success": c.get("op_success"), "success-container": c.get("op_success_container"),
                "danger": c.get("op_danger"), "danger-container": c.get("op_danger_container"),
                "warning": c.get("op_warning"), "warning-container": c.get("op_warning_container"),
                "choice-stroke": c.get("op_choice_stroke"), "choice-fill": c.get("op_choice_fill"),
                "track": c.get("op_slider_track"), "bg": c.get("op_background"),
                "surface-high": c.get("op_surface_high"),
            }
        self._check_palette("android light", norm(light), "bg", "surface-high")
        self._check_palette("android dark", norm(dark), "bg", "surface-high")
        # v0.0.6: the dark slider track was #55657A (2.86:1 on #1C1C1C) → #61728A (3.48:1).
        self.assertEqual(dark.get("op_slider_track"), "#61728A")
        self.assertGreaterEqual(self.ratio("#61728A", "#1C1C1C"), 3.0)
        self.assertNotIn("#55657A", server_static("style.css"))
        self.assertEqual(self._pwa_vars(True).get("track"), "#61728A")


# ------------------------------------------------------------------ v0.0.7 regression tests


class V007CoreTests(unittest.TestCase):
    """AuthThrottle clock rollback / long expiry, strict port parsing, console encoding."""

    def test_throttle_clock_rollback_keeps_elapsed_time(self):
        now = [1000.0]
        t = core.AuthThrottle(
            max_failures=5, window_s=60.0, lockout_s=30.0, max_lockout_s=120.0, clock=lambda: now[0]
        )
        for _ in range(4):
            self.assertEqual(t.failure("a"), 0.0)
        # One hour backwards (NTP correction): the 4 failures must not become "fresh forever".
        now[0] -= 3600.0
        self.assertEqual(t.check("a"), 0.0)
        self.assertEqual(t.failure("a"), 30.0)  # 5th failure still locks
        self.assertAlmostEqual(t.check("a"), 30.0)  # NOT ~3630 s
        now[0] += 29.0  # real time passes; the logical clock follows the high-water mark
        self.assertAlmostEqual(t.check("a"), 1.0)
        now[0] += 2.0
        self.assertEqual(t.check("a"), 0.0)

    def test_throttle_rollback_does_not_extend_lockout_or_wedge_inflight(self):
        now = [5000.0]
        t = core.AuthThrottle(
            max_failures=1, window_s=60.0, lockout_s=30.0, max_lockout_s=120.0, clock=lambda: now[0]
        )
        self.assertEqual(t.failure("peer"), 30.0)
        self.assertGreater(t.check("peer"), 0.0)
        now[0] = 0.0  # huge backwards jump
        self.assertLessEqual(t.check("peer"), 30.0)
        self.assertGreater(t.check("peer"), 0.0)
        now[0] += 30.0
        self.assertEqual(t.check("peer"), 0.0)
        # An in-flight slot reserved before a rollback is still released by finish().
        self.assertEqual(t.begin("b"), 0.0)
        now[0] -= 1000.0
        self.assertEqual(t.finish("b", True), 30.0)
        self.assertIsNone(t._inflight.get("b"))
        self.assertGreater(t.check("b"), 0.0)

    def test_throttle_long_time_expiry(self):
        now = [100.0]
        t = core.AuthThrottle(
            max_failures=3, window_s=60.0, lockout_s=30.0, max_lockout_s=120.0, clock=lambda: now[0]
        )
        for _ in range(2):
            self.assertEqual(t.failure("a"), 0.0)
        # Ten years later: old failures are long outside the window.
        now[0] += 10 * 365 * 86400.0
        self.assertEqual(t.check("a"), 0.0)
        self.assertEqual(t.failure("a"), 0.0)  # first of a new window, not a lockout
        self.assertEqual(t.failure("a"), 0.0)
        self.assertEqual(t.failure("a"), 30.0)  # 3 fresh failures lock again (level persisted)
        now[0] += 10 * 365 * 86400.0
        self.assertEqual(t.check("a"), 0.0)
        for _ in range(3):
            lock = t.failure("a")
        self.assertEqual(lock, 60.0)  # escalation level survived the long idle gap
        # A huge forward jump after an active lockout expires it and releases the next attempt.
        now[0] += 1e12
        self.assertEqual(t.check("a"), 0.0)
        self.assertEqual(t.begin("a"), 0.0)
        self.assertEqual(t.finish("a", True), 0.0)

    def test_throttle_long_time_evicted_entries_stay_bounded(self):
        now = [0.0]
        t = core.AuthThrottle(max_failures=2, max_entries=8, lockout_s=10.0, clock=lambda: now[0])
        for i in range(50):
            t.failure("c%d" % i)
            now[0] += 1000.0  # every entry is stale by the time the next client arrives
        self.assertLessEqual(t._size(), 8)
        # An expired lockout does not count after a very long jump.
        t2 = core.AuthThrottle(max_failures=1, lockout_s=5.0, clock=lambda: 0.0)
        self.assertEqual(t2.failure("x"), 5.0)
        big = [1e15]
        t3 = core.AuthThrottle(max_failures=1, lockout_s=5.0, clock=lambda: big[0])
        self.assertEqual(t3.failure("x"), 5.0)
        big[0] = 0.0  # rollback from a huge value
        self.assertLessEqual(t3.check("x"), 5.0)

    def test_parse_port_arg_rejects_unicode_underscore_and_signs(self):
        self.assertEqual(server.parse_port_arg("8765"), 8765)
        self.assertEqual(server.parse_port_arg(" 8765 "), 8765)
        self.assertEqual(server.parse_port_arg("1"), 1)
        self.assertEqual(server.parse_port_arg("65535"), 65535)
        for bad in ("", None, "0", "65536", "70000", "-1", "+80", "8_765", "abc", "８０", "80.0", "0x50", "  "):
            self.assertIsNone(server.parse_port_arg(bad), repr(bad))
        self.assertEqual(server.parse_port_arg("00080"), 80)

    def test_env_port_and_main_reject_bad_ports_with_exit_2(self):
        env = os.environ.get("PADREMOTE_PORT")
        try:
            for raw in ("８０", "8_765", "+9000", "abc", "99999"):
                os.environ["PADREMOTE_PORT"] = raw
                self.assertEqual(server._env_port(), core.DEFAULT_PORT, raw)
            os.environ["PADREMOTE_PORT"] = " 8765 "
            self.assertEqual(server._env_port(), 8765)
        finally:
            if env is None:
                os.environ.pop("PADREMOTE_PORT", None)
            else:
                os.environ["PADREMOTE_PORT"] = env
        for bad in ("８０", "8_765", "+80", "70000", "-1", "abc", "0"):
            self.assertEqual(server.main(["--port", bad]), 2, bad)
        self.assertEqual(server.main(["--host", "192.168.0.5:8765", "--port", "8765"]), 2)
        self.assertEqual(server.main(["--host", "우리집:8765", "--port", "8765"]), 2)

    def test_cp1252_console_never_raises(self):
        import contextlib
        import io

        raw = io.BytesIO()
        cp_out = io.TextIOWrapper(raw, encoding="cp1252", errors="strict", newline="")
        saved = sys.stdout
        try:
            sys.stdout = cp_out
            server.print_banner("192.168.0.12", 8765, TOKEN, win.UnsupportedBackend(), show_qr=False)
            cp_out.flush()
        finally:
            sys.stdout = saved
        text = raw.getvalue().decode("cp1252")
        self.assertIn("PadRemote PC server v1.0.0", text)
        self.assertIn("First-run check (v0.0.6)", text)
        self.assertIn("?", text)  # Korean words replaced, never a crash

        # A non-ASCII --host error on a cp1252 stderr prints a hint instead of raising.
        err_raw = io.BytesIO()
        cp_err = io.TextIOWrapper(err_raw, encoding="cp1252", errors="strict", newline="")
        saved_err = sys.stderr
        try:
            sys.stderr = cp_err
            code = server.main(["--host", "우리집:8765", "--port", "8765"])
            code2 = server.main(["--port", "８０"])
            cp_err.flush()
        finally:
            sys.stderr = saved_err
        self.assertEqual(code, 2)
        self.assertEqual(code2, 2)
        err_text = err_raw.getvalue().decode("cp1252")
        self.assertIn("Invalid --host value", err_text)
        self.assertIn("Invalid port", err_text)

        # console_error_write replaces characters the stream refuses on the first write.
        class StrictStream:
            encoding = "cp1252"

            def __init__(self):
                self.parts = []
                self.flush_calls = 0

            def write(self, s):
                if any(ord(c) > 255 for c in s):
                    raise UnicodeEncodeError("cp1252", s, 0, len(s), "character not in range")
                self.parts.append(s)
                return len(s)

            def flush(self):
                self.flush_calls += 1

        fake = StrictStream()
        saved_err2 = sys.stderr
        try:
            sys.stderr = fake
            server.console_error_print("오류: 한글 메시지 — test")
        finally:
            sys.stderr = saved_err2
        joined = "".join(fake.parts)
        self.assertIn("?", joined)
        self.assertIn("test", joined)
        self.assertGreaterEqual(fake.flush_calls, 1)

    def test_console_write_survives_stream_without_encoding(self):
        class NoEnc:
            def __init__(self):
                self.parts = []

            def write(self, s):
                self.parts.append(s)
                return len(s)

            def flush(self):
                pass

        fake = NoEnc()
        saved = sys.stdout
        try:
            sys.stdout = fake
            server.console_print("plain ascii text")
        finally:
            sys.stdout = saved
        self.assertIn("plain ascii text", "".join(fake.parts))

    def test_version_is_0_0_8(self):
        self.assertEqual(core.VERSION, "1.0.0")
        self.assertEqual(core.API_VERSION, 1)
        self.assertIn("ping", core.CAPABILITIES)


class V007HttpTests(unittest.TestCase):
    """GET /api/ping through the real HTTP stack: Origin / Host / Sec-Fetch-Site / token."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _request(self, method, path, token=None, headers=None):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        hdrs = dict(headers or {})
        if token is not None:
            hdrs[core.TOKEN_HEADER] = token
        conn.request(method, path, headers=hdrs)
        res = conn.getresponse()
        raw = res.read()
        out = {k.lower(): v for k, v in res.getheaders()}
        conn.close()
        return res.status, out, raw

    def test_ping_guards_origin_host_fetch_site_and_token(self):
        host = "127.0.0.1:%d" % self.port
        # 403 guards run BEFORE the token check / throttle, so none of these count as a failure.
        cases = [
            ({"Origin": "http://evil.example", "Host": host}, "forbidden_origin"),
            ({"Origin": "http://evil.example:80", "Host": host}, "forbidden_origin"),
            ({"Origin": "null", "Host": host}, "forbidden_origin"),
            ({"Host": "evil.example:%d" % self.port}, "forbidden_host"),
            ({"Host": "127.0.0.1.evil.example:%d" % self.port}, "forbidden_host"),
            ({"Host": host, "Sec-Fetch-Site": "cross-site"}, "forbidden_origin"),
        ]
        for hdrs, err in cases:
            h = dict(hdrs)
            h.setdefault("Host", host)
            code, _, raw = self._request("GET", "/api/ping", token=TOKEN, headers=h)
            self.assertEqual(code, 403, (hdrs, raw))
            self.assertEqual(json.loads(raw)["error"], err, hdrs)
            self.assertNotIn("access-control-allow-origin", {k.lower() for k in h})
        self.assertEqual(self.srv.auth_throttle.check("127.0.0.1"), 0.0)
        # A cross-site request without a token is still refused by the guard (403, not 401).
        code, _, raw = self._request("GET", "/api/ping", headers={"Host": host, "Origin": "http://evil.example"})
        self.assertEqual(code, 403)
        self.assertEqual(json.loads(raw)["error"], "forbidden_origin")
        # Allowed: matching Origin, same-origin fetch metadata, no Origin at all.
        for hdrs in (
            {"Host": host, "Origin": "http://" + host},
            {"Host": host, "Origin": "http://" + host.upper()},
            {"Host": host, "Origin": "http://" + host + "/"},
            {"Host": host, "Sec-Fetch-Site": "same-origin"},
            {"Host": host, "Sec-Fetch-Site": "none"},
            {"Host": host},
        ):
            code, out, raw = self._request("GET", "/api/ping", token=TOKEN, headers=hdrs)
            self.assertEqual(code, 200, (hdrs, raw))
            obj = json.loads(raw)
            self.assertTrue(obj["ok"] and obj["pong"])
            self.assertEqual(obj["serverVersion"], "1.0.0")
            self.assertEqual(out.get("content-type"), "application/json; charset=utf-8")
            self.assertNotIn("access-control-allow-origin", out)
        # Token still required: missing / wrong → 401.
        code, _, raw = self._request("GET", "/api/ping", headers={"Host": host})
        self.assertEqual(code, 401)
        self.assertEqual(json.loads(raw)["error"], "unauthorized")
        code, _, raw = self._request("GET", "/api/ping", token="wrong-token", headers={"Host": host})
        self.assertEqual(code, 401)
        # OPTIONS is 405 with no CORS headers; POST is 405; HEAD is a bodyless 200.
        code, out, _ = self._request("OPTIONS", "/api/ping", headers={"Host": host})
        self.assertEqual(code, 405)
        self.assertNotIn("access-control-allow-origin", out)
        code, _, raw = self._request("POST", "/api/ping", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 405)
        self.assertEqual(json.loads(raw)["error"], "method_not_allowed")
        code, out, raw = self._request("HEAD", "/api/ping", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 200)
        self.assertEqual(raw, b"")
        self.assertGreater(int(out.get("content-length", "0")), 0)

    def test_ping_burst_still_throttled(self):
        host = "127.0.0.1:%d" % self.port
        statuses = []
        for _ in range(12):
            code, _, _ = self._request("GET", "/api/ping", token="bad", headers={"Host": host})
            statuses.append(code)
        self.assertEqual(statuses.count(401), 10)
        self.assertEqual(statuses.count(429), 2)
        # Even a correct token is gated while locked out.
        code, _, raw = self._request("GET", "/api/ping", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 429)
        self.assertEqual(json.loads(raw)["error"], "too_many_attempts")


class V007Win32LockTests(unittest.TestCase):
    """WindowsBackend._input_lock: no deadlock under mixed load, lock held per batch not per text."""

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

    def test_mixed_concurrent_calls_never_deadlock(self):
        real_sleep = time.sleep
        errors = []

        class SlowUser(FakeUser32):
            def SendInput(self, n, arr, size):
                real_sleep(0.0002)
                return super().SendInput(n, arr, size)

        slow = SlowUser()
        win._user32 = slow
        b = self.backend
        ops = [
            lambda: b.move(3.5, -1.5),
            lambda: b.click("left", 1),
            lambda: b.key("combo:ctrl+shift+t"),
            lambda: b.key("release_modifiers"),
            lambda: b.release_modifiers(),
            lambda: b.type_text("abc def\n한글"),
            lambda: b.volume(70),
            lambda: b.zoom(2),
            lambda: b.scroll(0, 120),
            lambda: b.media("play_pause"),
        ]

        def worker(i):
            try:
                for k in range(20):
                    ops[(i + k) % len(ops)]()
            except BaseException as exc:  # pragma: no cover - diagnostic
                errors.append(exc)

        threads = [threading.Thread(target=worker, args=(i,)) for i in range(8)]
        for t in threads:
            t.start()
        for t in threads:
            t.join(20)
        self.assertFalse(any(t.is_alive() for t in threads), "worker thread still blocked (possible deadlock)")
        self.assertEqual(errors, [])
        self.assertGreater(slow.send_count, 100)

    def _counting_lock(self):
        class CountingLock:
            def __init__(self):
                self._l = threading.RLock()
                self.enters = 0

            def __enter__(self):
                self._l.acquire()
                self.enters += 1
                return self

            def __exit__(self, *exc):
                self._l.release()
                return False

        c = CountingLock()
        self.backend._input_lock = c
        return c

    def test_type_text_locks_per_batch_not_whole_text(self):
        c = self._counting_lock()
        self.backend.type_text("a" * 2000)  # 4,000 events → 63 batches of MAX_INPUTS_PER_SEND
        batches = -(-4000 // win.MAX_INPUTS_PER_SEND)
        self.assertEqual(self.u.send_count, batches)
        # v0.0.6 took the lock once for the whole text; v0.0.7 takes it once per batch.
        self.assertEqual(c.enters, batches)
        c2 = self._counting_lock()
        before = self.u.send_count
        self.backend.type_text("ab\ncd")  # a batch, an Enter tap (down+up), a batch → 3 lock holds
        self.assertEqual(c2.enters, 3)
        self.assertEqual(self.u.send_count - before, 4)

    def test_volume_locks_per_tap_not_for_all_taps(self):
        c = self._counting_lock()
        self.backend.volume(0)  # 50 → 0: 25 taps, each its own lock hold + 1 state lock
        self.assertGreaterEqual(c.enters, 25)
        self.assertEqual(self.u.send_count, 50)  # key-down + key-up per tap
        c2 = self._counting_lock()
        self.backend.volume(0)  # no change → no taps
        self.assertEqual(c2.enters, 1)


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V007PwaTests(unittest.TestCase):
    def test_pwa_accepts_0_0_7_server_and_shows_version(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        box.ctx.eval(
            "__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'0.0.7', serverVersion:'0.0.7', apiVersion:1, capabilities:['ping'], features:['mouse']}});"
            "__fetchQueue.push({status:200, data:{ok:true, pong:true, name:'HOME-PC', serverVersion:'0.0.7', apiVersion:1, capabilities:['ping'], features:['mouse']}});"
        )
        box.click("connTest:click")
        stored = box.stored("conn")
        self.assertEqual(stored["serverVersion"], "0.0.7")  # fake 0.0.7 server stays accepted
        self.assertEqual(stored["serverCompat"], "ok")
        self.assertTrue(box.el("serverCompat")["hidden"])
        self.assertIn('MIN_SERVER_COMPAT = "0.0.6"', server_static("app.js"))

    def test_pwa_static_assets_v007_and_360px_rules(self):
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.0.8", sw)
        self.assertIn("Network-first", sw)
        css = server_static("style.css")
        media = css.index("@media (max-width: 360px)")
        for token in ("flex-wrap: wrap", ".compat-note", ".backup-result", ".toast"):
            self.assertIn(token, css[media:], token)
        self.assertIn("overflow-wrap: anywhere", css)
        self.assertEqual(core.VERSION, "1.0.0")


# ------------------------------------------------------------------ v0.0.8 regression tests


class V008HttpTests(unittest.TestCase):
    """HEAD error paths and GET /api/ping edges on the real HTTP stack (v0.0.8 audit)."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _request(self, method, path, token=None, headers=None):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        hdrs = dict(headers or {})
        if token is not None:
            hdrs[core.TOKEN_HEADER] = token
        conn.request(method, path, headers=hdrs)
        res = conn.getresponse()
        raw = res.read()
        out = {k.lower(): v for k, v in res.getheaders()}
        conn.close()
        return res.status, out, raw

    def test_head_error_paths_have_no_body(self):
        host = "127.0.0.1:%d" % self.port
        gcode, ghead, gbody = self._request("GET", "/api/ping", token="wrong-token")
        hcode, hhead, hbody = self._request("HEAD", "/api/ping", token="wrong-token")
        self.assertEqual((gcode, hcode), (401, 401))
        self.assertEqual(hbody, b"")
        self.assertEqual(hhead.get("content-length"), ghead.get("content-length"))
        self.assertEqual(len(gbody), int(ghead["content-length"]))
        self.srv.auth_throttle.reset()
        for hdrs, path, tok, want in (
            ({}, "/api/does-not-exist", TOKEN, 405),
            ({}, "/missing.txt", None, 404),
            ({"Host": "evil.example:%d" % self.port}, "/api/ping", TOKEN, 403),
            ({"Host": host}, "/setup", None, 200),
            ({"Host": host}, "/api/status", TOKEN, 200),
        ):
            code, hout, raw = self._request("HEAD", path, token=tok, headers=hdrs)
            self.assertEqual(code, want, (path, hdrs))
            self.assertEqual(raw, b"", path)
            self.assertNotEqual(hout.get("content-length"), None, path)

    def test_head_429_has_no_body_and_retry_after(self):
        for _ in range(10):
            code, _, _ = self._request("GET", "/api/ping", token="wrong-token")
            self.assertEqual(code, 401)
        code, headers, raw = self._request("HEAD", "/api/ping", token=TOKEN)
        self.assertEqual(code, 429)
        self.assertEqual(raw, b"")
        self.assertGreaterEqual(int(headers.get("retry-after", "0")), 1)
        expected = len(json.dumps({"ok": False, "error": "too_many_attempts"}))
        self.assertEqual(headers.get("content-length"), str(expected))
        self.assertNotIn("access-control-allow-origin", headers)

    def test_ping_query_string_methods_and_token_placement(self):
        host = "127.0.0.1:%d" % self.port
        code, headers, raw = self._request("GET", "/api/ping?x=1&y=2", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 200)
        obj = json.loads(raw)
        self.assertEqual(obj["serverVersion"], "1.0.0")
        self.assertEqual(obj["version"], core.VERSION)
        self.assertEqual(obj["apiVersion"], core.API_VERSION)
        self.assertTrue(obj["pong"])
        self.assertIn("ping", obj["capabilities"])
        self.assertEqual(obj["name"], "TEST-PC")
        self.srv.auth_throttle.reset()
        # The token is only accepted in the header, never as a query parameter.
        code, _, raw = self._request("GET", "/api/ping?token=" + TOKEN, headers={"Host": host})
        self.assertEqual(code, 401)
        self.srv.auth_throttle.reset()
        code, _, raw = self._request("POST", "/api/ping", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 405)
        self.assertEqual(json.loads(raw)["error"], "method_not_allowed")
        code, headers, raw = self._request("OPTIONS", "/api/ping", headers={"Host": host})
        self.assertEqual(code, 405)
        self.assertNotIn("access-control-allow-origin", headers)


class V008CoreTests(unittest.TestCase):
    """AuthThrottle high-water clock under repeated rollbacks + console fallbacks (v0.0.8)."""

    def test_throttle_high_water_repeated_rollbacks(self):
        now = [10000.0]
        t = core.AuthThrottle(
            max_failures=4, window_s=60.0, lockout_s=30.0, max_lockout_s=240.0, clock=lambda: now[0]
        )
        highs = []

        def step(delta):
            now[0] += delta
            v = t._now()
            highs.append(v)
            return v

        for _ in range(3):
            self.assertEqual(t.failure("p"), 0.0)
        step(-7200.0)
        self.assertEqual(t.failure("p"), 30.0)
        step(-3600.0)
        self.assertGreater(t.check("p"), 0.0)
        self.assertLessEqual(t.check("p"), 30.0)
        step(29.0)
        self.assertAlmostEqual(t.check("p"), 1.0, places=3)
        step(2.0)
        self.assertEqual(t.check("p"), 0.0)
        self.assertEqual(highs, sorted(highs))
        # Escalation level survives: four new failures double the lockout to 60 s.
        lock = 0.0
        for _ in range(4):
            lock = t.failure("p")
        self.assertEqual(lock, 60.0)
        high = t._last
        now[0] -= 99999.0
        self.assertLessEqual(t.check("p"), 60.0)
        self.assertEqual(t._now(), high)

    def test_throttle_begin_finish_slot_accounting_under_rollback(self):
        now = [500.0]
        t = core.AuthThrottle(
            max_failures=2, window_s=60.0, lockout_s=30.0, max_lockout_s=120.0, clock=lambda: now[0]
        )
        self.assertEqual(t.begin("a"), 0.0)
        now[0] -= 1e6
        self.assertEqual(t.begin("a"), 0.0)
        self.assertEqual(t.begin("a"), 1.0)  # two in-flight slots fill the budget
        t.cancel("a")
        t.cancel("a")
        self.assertIsNone(t._inflight.get("a"))
        now[0] -= 1e6
        self.assertEqual(t.begin("a"), 0.0)
        self.assertEqual(t.finish("a", False), 0.0)
        self.assertIsNone(t._inflight.get("a"))

    def test_console_helpers_work_on_strict_ascii_stream_without_encoding(self):
        class AsciiSink:
            def __init__(self):
                self.data = bytearray()

            def write(self, s):
                self.data.extend(s.encode("ascii"))  # strict: raises on any non-ASCII char

            def flush(self):
                pass

        saved_out, saved_err = sys.stdout, sys.stderr
        out_sink, err_sink = AsciiSink(), AsciiSink()
        sys.stdout, sys.stderr = out_sink, err_sink
        try:
            server.console_write("em dash — arrow → 한국어")
            server.console_print("PadRemote PC server v" + core.VERSION)
            server.console_error_write("Inval—id 호스트")
            server.console_error_print("Invalid --host value: '우리집'")
        finally:
            sys.stdout, sys.stderr = saved_out, saved_err
        out = out_sink.data.decode("ascii")
        err = err_sink.data.decode("ascii")
        self.assertIn("PadRemote PC server v1.0.0", out)
        self.assertIn("?", out)
        self.assertIn("Invalid --host value", err)


class V008Win32LockTests(unittest.TestCase):
    """WindowsBackend._input_lock under a heavier mixed concurrent load (v0.0.8)."""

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

    def test_twelve_threads_mixed_load_without_deadlock(self):
        real_sleep = time.sleep
        errors = []

        class SlowUser(FakeUser32):
            def SendInput(self, n, arr, size):
                real_sleep(0.0001)
                return super().SendInput(n, arr, size)

        slow = SlowUser()
        win._user32 = slow
        b = self.backend
        ops = [
            lambda: b.move(-4.5, 2.5),
            lambda: b.click("right", 1),
            lambda: b.button("left", True),
            lambda: b.button("left", False),
            lambda: b.key("combo:ctrl+alt+t"),
            lambda: b.key("release_modifiers"),
            lambda: b.type_text("line1\r\nline2\t😀 한글"),
            lambda: b.volume(20),
            lambda: b.volume(90),
            lambda: b.zoom(-3),
            lambda: b.scroll(10, -60),
            lambda: b.media("next"),
        ]

        def worker(i):
            try:
                for k in range(30):
                    ops[(i * 5 + k) % len(ops)]()
            except BaseException as exc:  # pragma: no cover - diagnostic
                errors.append(exc)

        threads = [threading.Thread(target=worker, args=(i,)) for i in range(12)]
        for t in threads:
            t.start()
        for t in threads:
            t.join(20)
        self.assertFalse(any(t.is_alive() for t in threads), "worker thread still blocked (possible deadlock)")
        self.assertEqual(errors, [])
        self.assertGreater(slow.send_count, 300)
        # Reset the volume state deterministically and confirm the state lock kept it consistent.
        b.volume(50)
        self.assertEqual(b._volume, 50)
        sends = slow.send_count
        b.volume(50)
        self.assertEqual(slow.send_count, sends)  # no change → no taps


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V008PwaTests(unittest.TestCase):
    def test_pwa_static_assets_v008_and_360px_rules(self):
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.0.8", sw)
        self.assertIn("Network-first", sw)
        js = server_static("app.js")
        self.assertIn('MIN_SERVER_COMPAT = "0.0.6"', js)
        css = server_static("style.css")
        media = css.index("@media (max-width: 360px)")
        for token in ("flex-wrap: wrap", ".compat-note", ".backup-result", ".toast"):
            self.assertIn(token, css[media:], token)
        self.assertIn("overflow-wrap: anywhere", css)

    def test_pwa_backup_roundtrip_unicode_and_lone_surrogate_escape(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        doc = json.loads(android_style_backup())
        doc["urlChips"][0]["label"] = "유튜브 🎵"
        doc["keyChips"][0]["label"] = "저\ud800장"  # lone surrogate escape (remote backup may carry one)
        box.import_backup(json.dumps(doc, ensure_ascii=True))
        self.assertFalse(box.el("backupResult")["hidden"])
        exported = box.export_backup(False)
        self.assertEqual(exported["app"], "PadRemote")
        self.assertEqual(exported["profiles"][0]["token"], "")
        self.assertEqual(exported["urlChips"][0]["label"], "유튜브 🎵")
        stored = box.stored("conn")
        self.assertEqual((stored["host"], stored["port"]), ("192.168.0.12", 8765))
        self.assertIn("white-space: pre-line", server_static("style.css"))


# ------------------------------------------------------------------ v0.0.9 regression tests


class V009HttpTests(unittest.TestCase):
    """v0.1.1 audit: GET /api/ping, HEAD with no body and the auth boundary on real HTTP."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _request(self, method, path, token=None, headers=None):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        hdrs = dict(headers or {})
        if token is not None:
            hdrs[core.TOKEN_HEADER] = token
        conn.request(method, path, headers=hdrs)
        res = conn.getresponse()
        raw = res.read()
        out = {k.lower(): v for k, v in res.getheaders()}
        conn.close()
        return res.status, out, raw

    def test_v009_ping_contract_and_token_placement(self):
        host = "127.0.0.1:%d" % self.port
        code, headers, raw = self._request("GET", "/api/ping?probe=1", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 200)
        obj = json.loads(raw)
        self.assertTrue(obj["ok"] and obj["pong"])
        self.assertEqual(obj["serverVersion"], "1.0.0")
        self.assertEqual(obj["version"], core.VERSION)
        self.assertEqual(obj["apiVersion"], core.API_VERSION)
        self.assertIn("ping", obj["capabilities"])
        self.assertNotIn("access-control-allow-origin", headers)
        gcode, ghead, gbody = self._request("GET", "/api/ping", token=TOKEN, headers={"Host": host})
        hcode, hhead, hbody = self._request("HEAD", "/api/ping", token=TOKEN, headers={"Host": host})
        self.assertEqual((gcode, hcode), (200, 200))
        self.assertEqual(hbody, b"")
        self.assertEqual(hhead.get("content-length"), str(len(gbody)))
        self.assertEqual(hhead.get("content-length"), ghead.get("content-length"))
        # Token is only accepted in the X-PadRemote-Token header, never in the query string.
        code, _, _ = self._request("GET", "/api/ping?token=" + TOKEN, headers={"Host": host})
        self.assertEqual(code, 401)
        self.srv.auth_throttle.reset()
        code, _, raw = self._request("POST", "/api/ping", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 405)
        self.assertEqual(json.loads(raw)["error"], "method_not_allowed")
        code, headers, raw = self._request("OPTIONS", "/api/ping", headers={"Host": host})
        self.assertEqual(code, 405)
        self.assertNotIn("access-control-allow-origin", headers)

    def test_v009_head_never_writes_a_body_anywhere(self):
        host = "127.0.0.1:%d" % self.port
        cases = [
            ("/", None, 200), ("/app.js", None, 200), ("/missing.txt", None, 404),
            ("/setup", None, 200), ("/api/status", TOKEN, 200), ("/api/ping", None, 401),
            ("/api/ping", "bad-token", 401), ("/api/nope", TOKEN, 405),
            ("/api/ping", TOKEN, 200),
        ]
        for path, tok, want in cases:
            code, out, raw = self._request("HEAD", path, token=tok, headers={"Host": host})
            self.assertEqual(code, want, (path, tok))
            self.assertEqual(raw, b"", path)
            self.assertIsNotNone(out.get("content-length"), path)
            self.srv.auth_throttle.reset()
        # A wrong Host on /api/* is still refused without a body.
        code, out, raw = self._request("HEAD", "/api/ping", token=TOKEN, headers={"Host": "evil.example:%d" % self.port})
        self.assertEqual(code, 403)
        self.assertEqual(raw, b"")


class V009CoreTests(unittest.TestCase):
    """v0.1.1 audit: AuthThrottle high-water clock, strict port parsing, cp1252 console."""

    def test_v009_throttle_high_water_and_expiry(self):
        now = [5000.0]
        t = core.AuthThrottle(max_failures=3, window_s=60.0, lockout_s=30.0, max_lockout_s=120.0, clock=lambda: now[0])
        self.assertEqual(t.failure("c"), 0.0)
        self.assertEqual(t.failure("c"), 0.0)
        now[0] -= 9000.0  # clock jumps two and a half hours backwards
        before_last = t._last
        self.assertEqual(t.failure("c"), 30.0)
        self.assertEqual(t._last, before_last)
        self.assertAlmostEqual(t.check("c"), 30.0)
        now[0] += 31.0
        self.assertEqual(t.check("c"), 0.0)
        # Long idle period: the escalated lockout expires normally after ten years.
        self.assertEqual(t.failure("c"), 0.0)
        self.assertEqual(t.failure("c"), 0.0)
        self.assertEqual(t.failure("c"), 60.0)  # level 2: lockout doubled after the first lockout
        now[0] += 10 * 365 * 24 * 3600.0
        self.assertEqual(t.check("c"), 0.0)

    def test_v009_parse_port_arg_rejects_lookalikes(self):
        self.assertEqual(server.parse_port_arg("8765"), 8765)
        self.assertEqual(server.parse_port_arg("1"), 1)
        self.assertEqual(server.parse_port_arg("65535"), 65535)
        for bad in ("", "0", "65536", "-1", "+80", "8_765", "８０", "80abc", "1e3", "0x50", None):
            self.assertIsNone(server.parse_port_arg(bad), bad)

    def test_v009_cp1252_console_never_raises(self):
        class Cp1252Sink:
            encoding = "cp1252"

            def __init__(self):
                self.buf = []

            def write(self, s):
                s.encode("cp1252")  # strict cp1252: Korean / em dash raise UnicodeEncodeError
                self.buf.append(s)

            def flush(self):
                pass

        saved_out, saved_err = sys.stdout, sys.stderr
        out_sink, err_sink = Cp1252Sink(), Cp1252Sink()
        sys.stdout, sys.stderr = out_sink, err_sink
        try:
            server.console_print("PadRemote PC server v" + core.VERSION + " — 한국어 →")
            server.console_error_print("Invalid --host value: '우리집'")
        finally:
            sys.stdout, sys.stderr = saved_out, saved_err
        out = "".join(out_sink.buf)
        err = "".join(err_sink.buf)
        self.assertIn("PadRemote PC server v1.0.0", out)
        self.assertIn("Invalid --host value", err)


class V009Win32LockTests(unittest.TestCase):
    """v0.1.1 audit: WindowsBackend._input_lock + volume consistency under concurrency."""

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

    def _volume_presses(self):
        ups = downs = 0
        for rec in self.u.calls:
            if rec[0] != "send":
                continue
            for ev in rec[3]:
                if ev[0] == "key" and ev[3] == 0:
                    if ev[1] == 0xAF:
                        ups += 1
                    elif ev[1] == 0xAE:
                        downs += 1
        return ups, downs

    def test_v009_concurrent_opposite_volume_targets_stay_consistent(self):
        real_sleep = time.sleep

        class SlowUser(FakeUser32):
            def SendInput(self, n, arr, size):
                real_sleep(0.0005)
                return super().SendInput(n, arr, size)

        self.u = SlowUser()
        win._user32 = self.u
        b = self.backend
        errors = []

        def call(v):
            try:
                b.volume(v)
            except BaseException as exc:  # pragma: no cover - diagnostic
                errors.append(exc)

        threads = [threading.Thread(target=call, args=(v,)) for v in (90, 10)]
        for t in threads:
            t.start()
        for t in threads:
            t.join(20)
        self.assertFalse(any(t.is_alive() for t in threads))
        self.assertEqual(errors, [])
        ups, downs = self._volume_presses()
        actual = max(0, min(100, 50 + 2 * (ups - downs)))
        self.assertIn(b._volume, (10, 90))
        self.assertEqual(b._volume, actual, "_volume must match the taps actually sent (up=%d down=%d)" % (ups, downs))

    def test_v009_partial_volume_failure_keeps_actual_level(self):
        self.u.fail_from = 3  # tap 1 completes; tap 2's key-down fails
        with self.assertRaises(core.BackendError):
            self.backend.volume(0)
        self.assertEqual(self.backend._volume, 48)  # 50 - one completed 2-point tap
        with self.assertRaises(core.BackendError):
            self.backend.volume(100)
        self.assertEqual(self.backend._volume, 48)

    def test_v009_mixed_load_still_has_no_deadlock(self):
        real_sleep = time.sleep
        errors = []

        class SlowUser(FakeUser32):
            def SendInput(self, n, arr, size):
                real_sleep(0.0001)
                return super().SendInput(n, arr, size)

        slow = SlowUser()
        win._user32 = slow
        self.u = slow
        b = self.backend
        ops = [
            lambda: b.volume(100), lambda: b.volume(0), lambda: b.move(-1.5, 2.5),
            lambda: b.key("combo:ctrl+shift+t"), lambda: b.key("release_modifiers"),
            lambda: b.type_text("ab\n😀"), lambda: b.click("left", 1), lambda: b.media("next"),
        ]

        def worker(i):
            try:
                for k in range(20):
                    ops[(i + k) % len(ops)]()
            except BaseException as exc:  # pragma: no cover - diagnostic
                errors.append(exc)

        threads = [threading.Thread(target=worker, args=(i,)) for i in range(10)]
        for t in threads:
            t.start()
        for t in threads:
            t.join(20)
        self.assertFalse(any(t.is_alive() for t in threads))
        self.assertEqual(errors, [])
        ups, downs = self._volume_presses()
        # After the concurrent calls finish, the tracked level equals the net taps from 50.
        actual = max(0, min(100, 50 + 2 * (ups - downs)))
        self.assertEqual(b._volume, actual, "_volume must match the taps actually sent (up=%d down=%d)" % (ups, downs))
        b.volume(50)
        self.assertEqual(b._volume, 50)


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V009PwaTests(unittest.TestCase):
    def test_pwa_static_assets_v009_and_360px_rules(self):
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.0.8", sw)
        self.assertIn("Network-first", sw)
        js = server_static("app.js")
        self.assertIn('MIN_SERVER_COMPAT = "0.0.6"', js)
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        self.assertIn('var BACKUP_SCHEMA = "PadRemote.backup.v1";', js)
        self.assertIn("var BACKUP_MAX_DEPTH = 64;", js)
        html = server_static("index.html")
        self.assertIn('id="connDiagCopy"', html)
        self.assertIn("연결 진단 복사", html)
        self.assertIn('class="btn full" id="connDiagCopy"', html)
        css = server_static("style.css")
        media = css.index("@media (max-width: 360px)")
        for token in ("flex-wrap: wrap", ".compat-note", ".backup-result", ".toast", ".btn"):
            self.assertIn(token, css[media:], token)
        self.assertIn("overflow-wrap: anywhere", css)

    def test_pwa_backup_schema_and_top_level_members_only(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        exported = box.export_backup(False)
        self.assertEqual(exported["app"], "PadRemote")
        self.assertEqual(exported["schema"], "PadRemote.backup.v1")
        self.assertEqual(exported["version"], 1)
        self.assertIsInstance(exported["exportedAt"], int)
        self.assertGreater(exported["exportedAt"], 0)
        # Old v1 backups written before v0.0.9 have no schema member and still import.
        legacy = json.loads(android_style_backup())
        self.assertNotIn("schema", legacy)
        box2 = PwaSandbox(conn)
        box2.import_backup(json.dumps(legacy, ensure_ascii=False))
        self.assertFalse(box2.el("backupResult")["hidden"])
        # A different schema value is refused outright.
        bad = dict(legacy)
        bad["schema"] = "OtherApp.backup.v1"
        box3 = PwaSandbox(conn)
        box3.import_backup(json.dumps(bad, ensure_ascii=False))
        # v1.0.0: the rejection reason is shown (exact field + reason) and nothing is applied.
        self.assertFalse(box3.el("backupResult")["hidden"])
        self.assertIn("문제 항목: schema", box3.el("backupResult")["text"])
        self.assertIn("PadRemote.backup.v1", box3.el("backupResult")["text"])
        self.assertIn("적용하지 않았어요", box3.el("toast")["text"])
        # A nested meta root is never read as the backup itself.
        nested_root = {"meta": {"app": "PadRemote", "version": 1,
                                 "profiles": [{"host": "10.0.0.5", "port": 8765, "token": "other"}]}}
        box4 = PwaSandbox(conn)
        box4.import_backup(json.dumps(nested_root))
        self.assertFalse(box4.el("backupResult")["hidden"])
        self.assertIn("문제 항목: app", box4.el("backupResult")["text"])
        self.assertEqual(box4.stored("conn")["host"], "192.168.0.12")
        # Top-level app but nested profiles / chips / settings are ignored (only top-level members).
        nested_members = {
            "app": "PadRemote", "version": 1,
            "meta": {"app": "OtherApp", "profiles": [{"label": "nested", "host": "10.0.0.9", "port": 8765}],
                     "urlChips": [{"label": "n", "url": "https://nested.example"}],
                     "keyChips": [{"label": "k", "action": "enter"}],
                     "settings": {"cursorSens": 300}},
        }
        box5 = PwaSandbox(conn)
        box5.import_backup(json.dumps(nested_members))
        self.assertFalse(box5.el("backupResult")["hidden"])
        self.assertEqual(box5.stored("conn")["host"], "192.168.0.12")
        self.assertEqual(box5.stored("urlChips"), [])
        self.assertEqual(box5.stored("keyChips"), [])
        self.assertEqual(box5.stored("settings")["cursorSens"], 100)

    def test_pwa_backup_depth_limit_64(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        ok_doc = '{"app":"PadRemote","version":1,"x":' + "[" * 63 + "]" * 63 + "}"
        box = PwaSandbox(conn)
        box.import_backup(ok_doc)  # root { + 63 arrays = depth 64
        self.assertFalse(box.el("backupResult")["hidden"])
        for depth in (64, 65, 100):
            too_deep = '{"app":"PadRemote","version":1,"x":' + "[" * depth + "]" * depth + "}"
            b = PwaSandbox(conn)
            b.import_backup(too_deep)
            # v1.0.0: rejected with the exact reason shown; nothing is applied.
            self.assertFalse(b.el("backupResult")["hidden"], depth)
            self.assertIn("JSON 중첩", b.el("backupResult")["text"], depth)
            self.assertIn("적용하지 않았어요", b.el("toast")["text"], depth)
        huge = '{"app":"PadRemote","version":1,"x":' + "[" * 100000 + "]" * 100000 + "}"
        self.assertLess(len(huge.encode("utf-8")), 262144)
        b2 = PwaSandbox(conn)
        b2.import_backup(huge)
        self.assertFalse(b2.el("backupResult")["hidden"])
        self.assertIn("JSON 중첩", b2.el("backupResult")["text"])
        self.assertIn("적용하지 않았어요", b2.el("toast")["text"])
        # Brackets inside a string literal are not nesting.
        in_string = json.dumps({"app": "PadRemote", "version": 1, "note": "[" * 200 + "]" * 200})
        b3 = PwaSandbox(conn)
        b3.import_backup(in_string)
        self.assertFalse(b3.el("backupResult")["hidden"])

    def test_pwa_backup_lone_surrogate_exports_valid_utf8(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        doc = json.loads(android_style_backup())
        doc["urlChips"] = [{"label": "A\ud800B", "url": "https://example.com"}]
        doc["keyChips"] = [{"label": "C\udc00D", "action": "enter"}]
        box.import_backup(json.dumps(doc, ensure_ascii=True))
        self.assertFalse(box.el("backupResult")["hidden"])
        box.ctx.eval("document.getElementById('backupTokens').checked = false;")
        box.click("backupExport:click")
        raw = box.ctx.eval("__blobs[__blobs.length - 1]")
        raw.encode("utf-8")  # strict: the exported text is valid UTF-8
        self.assertIn("\\ud800", raw)
        self.assertIn("\\udc00", raw)
        self.assertNotIn("\ufffd", raw)
        exported = json.loads(raw)
        self.assertEqual(exported["urlChips"][0]["label"], "A\ud800B")
        self.assertEqual(exported["keyChips"][0]["label"], "C\udc00D")
        box2 = PwaSandbox(conn)
        box2.import_backup(raw)
        self.assertFalse(box2.el("backupResult")["hidden"])
        self.assertEqual(box2.stored("urlChips")[0]["label"], "A\ud800B")

    def test_pwa_connection_diagnostics_copy_excludes_token(self):
        secret = "SUPERSECRET_TOKEN_1234567890"
        conn = {"host": "192.168.0.12", "port": 8765, "token": secret, "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok",
                "lastOkAt": 0, "lastFailAt": 0, "lastFailTag": ""}
        box = PwaSandbox(conn)
        box.drain()
        box.enable_clipboard()
        box.click("connDiagCopy:click")
        text = box.copied()
        lines = text.split("\n")
        self.assertEqual(lines[0], "PadRemote 연결 진단")
        self.assertIn("앱 버전: v1.0.0 (PWA)", text)
        self.assertIn("PC: HOME-PC (192.168.0.12:8765)", text)
        self.assertIn("상태: 연결됨", text)
        self.assertIn("PC 서버: v1.0.0 · 호환 가능 (최소 v0.0.6)", text)
        self.assertRegex(text, r"RTT: 상태 \d+ms")
        self.assertIn("마지막 성공: 방금 전", text)
        self.assertIn("마지막 실패: 없음", text)
        self.assertEqual(len(lines), 8)
        self.assertNotIn(secret, text)
        self.assertNotIn("X-PadRemote-Token", text)
        self.assertNotIn("Authorization", text)
        self.assertIn("연결 진단을 복사했어요 (토큰 제외)", box.el("toast")["text"])

        # Failed state: last success kept, failure tag shown, no token leaked.
        now_ms = int(time.time() * 1000)
        conn_fail = {"host": "192.168.0.12", "port": 8765, "token": secret, "connected": True,
                     "pcName": "HOME-PC", "serverVersion": "0.0.5", "serverCompat": "outdated",
                     "lastOkAt": now_ms - 60000, "lastFailAt": 0, "lastFailTag": ""}
        box_fail = PwaSandbox(conn_fail, fetch_queue=[{"status": 401, "data": {"ok": False, "error": "unauthorized"}}])
        box_fail.drain()
        box_fail.enable_clipboard()
        box_fail.click("connDiagCopy:click")
        fail_text = box_fail.copied()
        self.assertIn("상태: 연결 실패 (unauthorized)", fail_text)
        self.assertIn("PC 서버: v0.0.5 · 구버전 (최소 v0.0.6 필요)", fail_text)
        self.assertIn("마지막 성공: 1분 전", fail_text)
        self.assertIn("마지막 시도: 방금 전 · 실패 (unauthorized)", fail_text)
        self.assertIn("RTT: 확인 안 됨", fail_text)
        self.assertEqual(len(fail_text.split("\n")), 8)
        self.assertNotIn(secret, fail_text)

        # Not configured: 4-line block; line breaks / NUL in fields cannot forge lines.
        unconf = {"host": "", "port": 8765, "token": "", "connected": False, "pcName": "",
                  "serverVersion": "", "serverCompat": "", "lastOkAt": 0, "lastFailAt": 0, "lastFailTag": ""}
        box_un = PwaSandbox(unconf)
        box_un.enable_clipboard()
        box_un.click("connDiagCopy:click")
        un_text = box_un.copied()
        self.assertIn("PC: ?:8765", un_text)
        self.assertIn("설정: PC 주소나 토큰이 비어 있어요", un_text)
        self.assertEqual(len(un_text.split("\n")), 4)
        inj = {"host": "192.168.0.12", "port": 8765, "token": secret, "connected": True,
               "pcName": "집\nPC\u0000", "serverVersion": "1.0.0", "serverCompat": "weird",
               "lastOkAt": 0, "lastFailAt": 0, "lastFailTag": ""}
        box_inj = PwaSandbox(inj)
        box_inj.drain()
        box_inj.enable_clipboard()
        box_inj.click("connDiagCopy:click")
        inj_text = box_inj.copied()
        self.assertIn("PC: 집 PC (192.168.0.12:8765)", inj_text)
        self.assertNotIn("\u0000", inj_text)
        self.assertIn("PC 서버: v1.0.0 · 호환 여부 확인 안 됨", inj_text)
        self.assertEqual(len(inj_text.split("\n")), 8)
        # Static guard: the builder body never touches conn / token / auth headers and the
        # click handler passes plain values, never the token field.
        js = server_static("app.js")
        start = js.index("function buildConnectionDiagnostics(d)")
        end = js.index('if ($("connDiagCopy"))', start)
        body = js[start:end]
        self.assertNotIn("conn.", body)
        self.assertNotIn("token", body.lower())
        self.assertNotIn("Authorization", body)
        self.assertNotIn("X-PadRemote-Token", body)
        h_start = end
        h_end = js.index("JSON backup (v0.0.5)", h_start)
        handler = js[h_start:h_end]
        self.assertNotIn("conn.token", handler)
        self.assertNotIn("token:", handler)
        self.assertNotIn("X-PadRemote-Token", handler)


# ------------------------------------------------------------------ v0.1.1 regression tests


class V010HttpTests(unittest.TestCase):
    """v0.1.1 audit: GET /api/ping, HEAD with no body and the auth boundary on real HTTP."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _request(self, method, path, token=None, headers=None):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        hdrs = dict(headers or {})
        if token is not None:
            hdrs[core.TOKEN_HEADER] = token
        conn.request(method, path, headers=hdrs)
        res = conn.getresponse()
        raw = res.read()
        out = {k.lower(): v for k, v in res.getheaders()}
        conn.close()
        return res.status, out, raw

    def test_v010_ping_version_and_query_token_refused(self):
        host = "127.0.0.1:%d" % self.port
        code, headers, raw = self._request("GET", "/api/ping?probe=1", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 200)
        obj = json.loads(raw)
        self.assertEqual(obj["serverVersion"], "1.0.0")
        self.assertEqual(obj["serverVersion"], core.VERSION)
        self.assertTrue(obj["ok"] and obj["pong"])
        self.assertIn("ping", obj["capabilities"])
        self.assertNotIn("access-control-allow-origin", headers)
        code, _, _ = self._request("GET", "/api/ping?token=" + TOKEN, headers={"Host": host})
        self.assertEqual(code, 401)
        self.srv.auth_throttle.reset()
        code, _, raw = self._request("POST", "/api/ping", token=TOKEN, headers={"Host": host})
        self.assertEqual(code, 405)
        self.assertEqual(json.loads(raw)["error"], "method_not_allowed")
        code, headers, _ = self._request("OPTIONS", "/api/ping", headers={"Host": host})
        self.assertEqual(code, 405)
        self.assertNotIn("access-control-allow-origin", headers)

    def test_v010_head_never_writes_a_body(self):
        host = "127.0.0.1:%d" % self.port
        cases = [
            ("/", None, 200), ("/app.js", None, 200), ("/missing.txt", None, 404),
            ("/setup", None, 200), ("/api/status", TOKEN, 200), ("/api/ping", None, 401),
            ("/api/ping", "bad-token", 401), ("/api/nope", TOKEN, 405), ("/api/ping", TOKEN, 200),
        ]
        for path, tok, want in cases:
            code, out, raw = self._request("HEAD", path, token=tok, headers={"Host": host})
            self.assertEqual(code, want, (path, tok))
            self.assertEqual(raw, b"", path)
            self.assertIsNotNone(out.get("content-length"), path)
            self.srv.auth_throttle.reset()
        code, out, raw = self._request("GET", "/api/ping", token=TOKEN, headers={"Host": host})
        hcode, hout, hraw = self._request("HEAD", "/api/ping", token=TOKEN, headers={"Host": host})
        self.assertEqual((code, hcode), (200, 200))
        self.assertEqual(hraw, b"")
        self.assertEqual(hout.get("content-length"), str(len(raw)))
        code, out, raw = self._request("HEAD", "/api/ping", token=TOKEN, headers={"Host": "evil.example:%d" % self.port})
        self.assertEqual(code, 403)
        self.assertEqual(raw, b"")

    def test_v010_throttle_after_concurrent_wrong_tokens(self):
        host = "127.0.0.1:%d" % self.port
        self.srv.auth_throttle.reset()
        codes = []
        lock = threading.Lock()

        def wrong():
            c, _, _ = self._request("GET", "/api/ping", token="0" * 32, headers={"Host": host})
            with lock:
                codes.append(c)

        threads = [threading.Thread(target=wrong) for _ in range(14)]
        for t in threads:
            t.start()
        for t in threads:
            t.join(10)
        self.assertEqual(len(codes), 14)
        self.assertTrue(all(c in (401, 429) for c in codes), codes)
        self.assertGreaterEqual(codes.count(429) + codes.count(401), 14)


class V010CoreTests(unittest.TestCase):
    """v0.1.1 audit: AuthThrottle high-water clock, strict port parsing, cp1252 console."""

    def test_v010_throttle_high_water_clock(self):
        now = [10000.0]
        t = core.AuthThrottle(max_failures=3, window_s=60.0, lockout_s=30.0, max_lockout_s=120.0, clock=lambda: now[0])
        self.assertEqual(t.failure("k"), 0.0)
        now[0] -= 5000.0  # backward NTP jump: elapsed time must keep counting
        self.assertEqual(t.failure("k"), 0.0)
        before = t._last
        self.assertEqual(t.failure("k"), 30.0)
        self.assertEqual(t._last, before)
        self.assertAlmostEqual(t.check("k"), 30.0)
        now[0] += 10.0
        self.assertAlmostEqual(t.check("k"), 20.0)
        now[0] += 25.0
        self.assertEqual(t.check("k"), 0.0)
        now[0] += 10 * 365 * 24 * 3600.0
        self.assertEqual(t.failure("k"), 0.0)
        self.assertEqual(t.failure("k"), 0.0)
        self.assertEqual(t.failure("k"), 60.0)
        now[0] += 10 * 365 * 24 * 3600.0
        self.assertEqual(t.check("k"), 0.0)

    def test_v010_parse_port_arg_strict(self):
        self.assertEqual(server.parse_port_arg("8765"), 8765)
        self.assertEqual(server.parse_port_arg(" 65535 "), 65535)
        for bad in ("", "0", "65536", "-1", "+80", "8_765", "８０", "٨٠", "80abc", "1e3", "0x50", "8765\n1", None):
            self.assertIsNone(server.parse_port_arg(bad), bad)

    def test_v010_cp1252_console(self):
        class Sink:
            encoding = "cp1252"

            def __init__(self):
                self.buf = []

            def write(self, s):
                s.encode("cp1252")
                self.buf.append(s)

            def flush(self):
                pass

        saved_out, saved_err = sys.stdout, sys.stderr
        out_sink, err_sink = Sink(), Sink()
        sys.stdout, sys.stderr = out_sink, err_sink
        try:
            server.console_print("PadRemote PC server v" + core.VERSION + " — 한국어 →")
            server.console_error_print("Invalid --host value: '우리집'")
        finally:
            sys.stdout, sys.stderr = saved_out, saved_err
        self.assertIn("PadRemote PC server v1.0.0", "".join(out_sink.buf))
        self.assertIn("Invalid --host value", "".join(err_sink.buf))


class V010Win32LockTests(unittest.TestCase):
    """v0.1.1 audit: WindowsBackend._volume_lock / _input_lock consistency under concurrency."""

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

    def _volume_presses(self):
        ups = downs = 0
        for rec in self.u.calls:
            if rec[0] != "send":
                continue
            for ev in rec[3]:
                if ev[0] == "key" and ev[3] == 0:
                    if ev[1] == 0xAF:
                        ups += 1
                    elif ev[1] == 0xAE:
                        downs += 1
        return ups, downs

    def test_v010_volume_concurrency_and_partial_failure(self):
        real_sleep = time.sleep

        class SlowUser(FakeUser32):
            def SendInput(self, n, arr, size):
                real_sleep(0.0005)
                return super().SendInput(n, arr, size)

        slow = SlowUser()
        self.u = slow
        win._user32 = slow
        b = self.backend
        errors = []

        def call(v):
            try:
                b.volume(v)
            except BaseException as exc:  # pragma: no cover - diagnostic
                errors.append(exc)

        threads = [threading.Thread(target=call, args=(v,)) for v in (90, 10)]
        for t in threads:
            t.start()
        for t in threads:
            t.join(20)
        self.assertFalse(any(t.is_alive() for t in threads))
        self.assertEqual(errors, [])
        ups, downs = self._volume_presses()
        self.assertEqual(b._volume, max(0, min(100, 50 + 2 * (ups - downs))))
        self.assertIn(b._volume, (10, 90))
        self.u.fail_from = len(self.u.calls) + 2
        with self.assertRaises(core.BackendError):
            b.volume(100)
        self.assertIn(b._volume, (10, 90, 12, 92))

    def test_v010_mixed_load_no_deadlock(self):
        real_sleep = time.sleep

        class SlowUser(FakeUser32):
            def SendInput(self, n, arr, size):
                real_sleep(0.0001)
                return super().SendInput(n, arr, size)

        slow = SlowUser()
        win._user32 = slow
        self.u = slow
        b = self.backend
        ops = [
            lambda: b.volume(100), lambda: b.volume(0), lambda: b.move(-1.0, 2.0),
            lambda: b.key("combo:ctrl+shift+t"), lambda: b.key("release_modifiers"),
            lambda: b.type_text("ab\n"), lambda: b.click("left", 1), lambda: b.media("next"),
        ]

        def worker(i):
            try:
                for k in range(10):
                    ops[(i + k) % len(ops)]()
            except BaseException as exc:  # pragma: no cover - diagnostic
                errors.append(exc)

        errors = []
        threads = [threading.Thread(target=worker, args=(i,)) for i in range(8)]
        for t in threads:
            t.start()
        for t in threads:
            t.join(20)
        self.assertFalse(any(t.is_alive() for t in threads))
        self.assertEqual(errors, [])
        ups, downs = self._volume_presses()
        self.assertEqual(b._volume, max(0, min(100, 50 + 2 * (ups - downs))))


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V010PwaTests(unittest.TestCase):
    def test_pwa_static_assets_v010_360px_and_neutral(self):
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.0.9", sw)
        self.assertIn("Network-first", sw)
        js = server_static("app.js")
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        self.assertIn('MIN_SERVER_COMPAT = "0.0.6"', js)
        self.assertIn('var BACKUP_SCHEMA = "PadRemote.backup.v1";', js)
        self.assertIn("var BACKUP_MAX_DEPTH = 64;", js)
        self.assertIn("doc.profiles.length", js)
        self.assertIn("doc.urlChips.length + doc.keyChips.length", js)
        css = server_static("style.css")
        media = css.index("@media (max-width: 360px)")
        for token in ("flex-wrap: wrap", ".compat-note", ".backup-result", ".toast", ".btn"):
            self.assertIn(token, css[media:], token)
        self.assertIn("overflow-wrap: anywhere", css)
        self.assertNotIn("radial-gradient", css)
        html = server_static("index.html")
        self.assertIn('content="#FFFFFF"', html)
        self.assertIn('content="#000000"', html)

    def test_pwa_export_toast_shows_pc_and_chip_counts(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        box.import_backup(android_style_backup())
        self.assertFalse(box.el("backupResult")["hidden"])
        self.assertEqual(box.stored("conn")["host"], "192.168.0.12")
        self.assertEqual(len(box.stored("urlChips")), 1)
        self.assertEqual(len(box.stored("keyChips")), 2)
        box.ctx.eval("document.getElementById('backupTokens').checked = false;")
        box.click("backupExport:click")
        toast = box.el("toast")["text"]
        self.assertIn("백업을 저장했어요: PadRemote-backup-", toast)
        self.assertIn("— PC 1개 · 칩 3개", toast)
        raw = box.ctx.eval("__blobs[__blobs.length - 1]")
        doc = json.loads(raw)
        self.assertEqual(doc["schema"], "PadRemote.backup.v1")
        self.assertIsInstance(doc["exportedAt"], int)
        self.assertEqual(len(doc["profiles"]), 1)
        self.assertEqual(len(doc["urlChips"]), 1)
        self.assertEqual(len(doc["keyChips"]), 2)
        # Roundtrip into a fresh PWA keeps everything (v1 compatible).
        box2 = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False,
                           "pcName": "", "serverVersion": "", "serverCompat": ""})
        box2.import_backup(raw)
        self.assertFalse(box2.el("backupResult")["hidden"])
        self.assertEqual(box2.stored("conn")["host"], "192.168.0.12")
        self.assertEqual(len(box2.stored("keyChips")), 2)

    def test_pwa_backup_guards_and_diagnostics_v010(self):
        secret = "SUPERSECRET_TOKEN_0102030405"
        conn = {"host": "192.168.0.12", "port": 8765, "token": secret, "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok",
                "lastOkAt": 0, "lastFailAt": 0, "lastFailTag": ""}
        box = PwaSandbox(conn)
        box.drain()
        box.enable_clipboard()
        box.click("connDiagCopy:click")
        text = box.copied()
        self.assertEqual(len(text.split("\n")), 8)
        self.assertIn("앱 버전: v1.0.0 (PWA)", text)
        self.assertIn("PC 서버: v1.0.0 · 호환 가능 (최소 v0.0.6)", text)
        self.assertNotIn(secret, text)
        self.assertNotIn("token", text.lower())
        # Top-level members only, depth > 64 rejected, lone surrogate survives a roundtrip.
        box2 = PwaSandbox(conn)
        box2.import_backup(json.dumps({"meta": {"app": "PadRemote", "version": 1}}))
        self.assertFalse(box2.el("backupResult")["hidden"])
        self.assertIn("문제 항목: app", box2.el("backupResult")["text"])
        too_deep = '{"app":"PadRemote","version":1,"x":' + "[" * 64 + "]" * 64 + "}"
        box3 = PwaSandbox(conn)
        box3.import_backup(too_deep)
        self.assertFalse(box3.el("backupResult")["hidden"])
        self.assertIn("JSON 중첩", box3.el("backupResult")["text"])
        box4 = PwaSandbox(conn)
        doc = json.loads(android_style_backup())
        doc["urlChips"] = [{"label": "A\ud800B", "url": "https://example.com"}]
        box4.import_backup(json.dumps(doc, ensure_ascii=True))
        self.assertFalse(box4.el("backupResult")["hidden"])
        box4.ctx.eval("document.getElementById('backupTokens').checked = false;")
        box4.click("backupExport:click")
        raw = box4.ctx.eval("__blobs[__blobs.length - 1]")
        raw.encode("utf-8")
        self.assertIn("\\ud800", raw)
        self.assertEqual(json.loads(raw)["urlChips"][0]["label"], "A\ud800B")


class V010ContrastAndDocsTests(unittest.TestCase):
    """v0.1.1: WCAG contrast re-check (text 4.5 / non-text 3.0) and 6-language docs."""

    def test_v010_wcag_contrast_light_and_dark(self):
        helper = V006ContrastTests()
        helper._check_palette("pwa light v0.1.1", helper._pwa_vars(False), "bg", "surface-high")
        helper._check_palette("pwa dark v0.1.1", helper._pwa_vars(True), "bg", "surface-high")
        light = helper._android_vars(False)
        dark = helper._android_vars(True)
        # The info card's permission chips use op_text_secondary on op_surface_high.
        self.assertGreaterEqual(helper.ratio(light["op_text_secondary"], light["op_surface_high"]), 4.5)
        self.assertGreaterEqual(helper.ratio(dark["op_text_secondary"], dark["op_surface_high"]), 4.5)
        # Android's window background is AmbientBackground (v1.0.0: pure solid #FFFFFF / #000000).
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "AmbientBackground.java"),
                  "r", encoding="utf-8") as f:
            ambient = f.read()
        self.assertIn("LIGHT_BG = 0xFFFFFFFF", ambient)
        self.assertIn("DARK_BG = 0xFF000000", ambient)
        self.assertNotIn("RadialGradient", ambient)
        self.assertNotIn("LinearGradient", ambient)
        css = server_static("style.css")
        self.assertIn("--bg: #FFFFFF", css)
        self.assertIn("--bg: #000000", css)
        self.assertNotIn("radial-gradient", css)
        self.assertNotIn("linear-gradient", css)

    def test_v010_six_language_readmes_and_docs(self):
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        names = ["README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"]
        h2_counts = []
        for name in names:
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertTrue(readme_switch_ok(text), name)
            self.assertIn("v1.0.0", text, name)
            self.assertIn("PadRemote-1.0.0.apk", text, name)
            self.assertIn("versionCode 54", text, name)
            h2_counts.append(len([l for l in text.split("\n") if l.startswith("## ")]))
        # Docs tidy: every README (root Korean + docs translations) keeps the same 5 visible H2
        # sections (features / requirements / use / changelog / license); detail lives in <details>.
        self.assertTrue(all(c == 5 for c in h2_counts), h2_counts)
        self.assertGreaterEqual(h2_counts[0], max(h2_counts[1:]), h2_counts)
        with open(os.path.join(root, "CHANGELOG.md"), "r", encoding="utf-8") as f:
            self.assertIn("v0.1.1", f.read())
        with open(os.path.join(root, "docs", "releases", "v0.1.1.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("0.1.1", notes)
        self.assertIn("PadRemote-0.1.1.apk", notes)
        with open(os.path.join(root, "pc-server", "README.md"), "r", encoding="utf-8") as f:
            self.assertIn("1.0.0", f.read())


# ------------------------------------------------------------------ v0.1.1 audit tests


def _percent_encode_times(text, times):
    """Percent-encode ``text`` ``times`` times over (each '%' of the previous layer becomes %25)."""
    cur = text
    for _ in range(times):
        cur = urllib.parse.quote(cur, safe="")
    return cur


class V011CoreUrlTests(unittest.TestCase):
    """v0.1.1: the percent-decoding guard decodes up to 8 rounds and fails closed."""

    def test_deep_encoded_controls_rejected(self):
        # %0a encoded 1..12 times: every one must be refused. Before, the 4-round cap returned
        # False on exhaustion, so 4x and deeper (%252525250a) passed.
        for times in range(1, 13):
            enc = _percent_encode_times("\n", times)
            url = "http://example.com/x" + enc
            self.assertFalse(core.is_valid_open_url(url), (times, url))
            self.assertIsNone(core.normalize_open_url(url), (times, url))
        for ch in ("\r", "\x00", "\t", "\\", "\x7f", "\u200b"):
            for times in (4, 5, 6, 7, 8, 10):
                url = "https://example.com/p" + _percent_encode_times(ch, times)
                self.assertFalse(core.is_valid_open_url(url), (repr(ch), times, url))
        # The specific bypass that used to pass: a 4x-encoded newline.
        self.assertFalse(core.is_valid_open_url("http://example.com/%252525250a"))
        self.assertIsNone(core.normalize_open_url("example.com/%252525250a"))
        # A deep chain that is STILL changing at the round cap is refused (fail closed):
        # 7 layers of an encoded space settle inside the cap (allowed), 8+ do not.
        self.assertEqual(core.MAX_DECODE_ROUNDS, 8)
        self.assertTrue(core._decodes_to_control("http://example.com/" + _percent_encode_times(" ", 10)))
        self.assertTrue(core._decodes_to_control("http://example.com/" + _percent_encode_times(" ", 8)))
        self.assertFalse(core._decodes_to_control("http://example.com/" + _percent_encode_times(" ", 7)))
        self.assertTrue(core.is_valid_open_url("http://example.com/" + _percent_encode_times(" ", 7)))

    def test_legitimate_percent_encoding_still_allowed(self):
        good = {
            "https://example.com/a%20b?q=hello%20world": "https://example.com/a%20b?q=hello%20world",
            "https://example.com/%2520": "https://example.com/%2520",
            "https://example.com/%252520": "https://example.com/%252520",
            "http://[::1]:8765/?token=abc": "http://[::1]:8765/?token=abc",
            "https://example.com/%ED%95%9C%EA%B8%80": "https://example.com/%ED%95%9C%EA%B8%80",
        }
        for raw, expected in good.items():
            self.assertEqual(core.normalize_open_url(raw), expected, raw)
            self.assertTrue(core.is_valid_open_url(raw), raw)

    def test_openurl_endpoint_rejects_4x_encoded(self):
        backend = FakeBackend()
        code, obj = core.dispatch(
            backend, "POST", "/api/openurl", {core.TOKEN_HEADER: TOKEN},
            json.dumps({"url": "http://example.com/%252525250a"}), TOKEN)
        self.assertEqual(code, 400)
        self.assertEqual(obj["error"], "invalid_url_scheme")
        self.assertEqual([c for c in backend.calls if c[0] == "open_url"], [])


class V011HttpHardeningTests(unittest.TestCase):
    """v0.1.1: unread bodies close the connection, ASCII-only Host ports, deep JSON 400."""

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

    def raw_exchange(self, payload, read_timeout=3.0):
        """Sends raw bytes and returns everything the server writes before closing / timeout."""
        s = socket.create_connection(("127.0.0.1", self.port), timeout=read_timeout)
        try:
            s.sendall(payload)
            chunks = []
            while True:
                try:
                    data = s.recv(65536)
                except socket.timeout:
                    break
                if not data:
                    break
                chunks.append(data)
            return b"".join(chunks)
        finally:
            s.close()

    def test_host_header_port_must_be_ascii_digits(self):
        for host in ("localhost:\uff18\uff17\uff16\uff15", "[::1]:\uff18\uff17\uff16\uff15", "127.0.0.1:1\uff10"):
            payload = (
                "GET /api/status HTTP/1.1\r\nHost: %s\r\nX-PadRemote-Token: %s\r\nConnection: close\r\n\r\n"
                % (host, TOKEN)
            ).encode("utf-8")
            raw = self.raw_exchange(payload)
            self.assertTrue(raw.startswith(b"HTTP/1.1 403"), (host, raw[:80]))
            self.assertIn(b"forbidden_host", raw)
        # A plain ASCII Host header still works.
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\nConnection: close\r\n\r\n"
            % (self.port, TOKEN)
        ).encode("ascii")
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 200"), raw[:80])

    def test_post_to_non_api_closes_connection_without_smuggling(self):
        smuggled = "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1\r\nX-PadRemote-Token: " + TOKEN + "\r\n\r\n"
        payload = (
            "POST /not-an-api HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nContent-Length: %d\r\n\r\n%s"
            % (self.port, len(smuggled.encode("ascii")), smuggled)
        ).encode("ascii")
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 404"), raw[:80])
        low = raw.lower()
        self.assertIn(b"connection: close", low)
        # Only ONE HTTP response: the unread body was not parsed as the next request.
        self.assertEqual(low.count(b"http/1.1 "), 1, raw[:200])
        self.assertNotIn(b"\"ok\": true", low)

    def test_options_and_get_with_body_close_connection(self):
        smuggled = "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1\r\nX-PadRemote-Token: " + TOKEN + "\r\n\r\n"
        payload = (
            "OPTIONS /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nContent-Length: %d\r\n\r\n%s"
            % (self.port, len(smuggled.encode("ascii")), smuggled)
        ).encode("ascii")
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 405"), raw[:80])
        self.assertIn(b"connection: close", raw.lower())
        self.assertEqual(raw.lower().count(b"http/1.1 "), 1)
        # GET with a body: answered normally, then closed (body never becomes a request).
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Content-Length: %d\r\n\r\n%s"
            % (self.port, TOKEN, len(smuggled.encode("ascii")), smuggled)
        ).encode("ascii")
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 200"), raw[:80])
        self.assertIn(b"connection: close", raw.lower())
        self.assertEqual(raw.lower().count(b"http/1.1 "), 1)
        # A body-less OPTIONS is still answered 405 and the connection stays usable.
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request("OPTIONS", "/api/status")
            res = conn.getresponse()
            res.read()
            self.assertEqual(res.status, 405)
            conn.request("GET", "/api/status", headers={core.TOKEN_HEADER: TOKEN})
            res2 = conn.getresponse()
            res2.read()
            self.assertEqual(res2.status, 200)
        finally:
            conn.close()

    def test_keepalive_requests_without_body_still_work(self):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            for path in ("/api/status", "/api/ping", "/api/status"):
                conn.request("GET", path, headers={core.TOKEN_HEADER: TOKEN})
                res = conn.getresponse()
                body = res.read()
                self.assertEqual(res.status, 200, path)
                self.assertTrue(json.loads(body)["ok"], path)
        finally:
            conn.close()

    def test_deep_json_body_answers_400_and_stays_responsive(self):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=10)
        try:
            deep = ("[" * 200000 + "]" * 200000).encode("ascii")
            self.assertLess(len(deep), core.MAX_BODY_BYTES)
            conn.request("POST", "/api/key", body=deep, headers={
                core.TOKEN_HEADER: TOKEN, "Content-Type": "application/json"})
            res = conn.getresponse()
            raw = res.read()
            self.assertEqual(res.status, 400)
            self.assertEqual(json.loads(raw)["error"], "invalid_json")
        finally:
            conn.close()
        # Server still answers after the hostile body.
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request("GET", "/api/status", headers={core.TOKEN_HEADER: TOKEN})
            res = conn.getresponse()
            res.read()
            self.assertEqual(res.status, 200)
        finally:
            conn.close()


class RaisingUser32(FakeUser32):
    """FakeUser32 whose SendInput can raise OSError (not BackendError) on chosen calls."""

    def __init__(self, raise_on=()):
        super().__init__()
        self.raise_on = set(raise_on)
        self.attempts = 0

    def SendInput(self, n, arr, size):
        self.attempts += 1
        if self.attempts in self.raise_on:
            # Record the event like the real call would, then raise an OSError (ctypes / OS level).
            super().SendInput(n, arr, size)
            raise OSError("user32 call failed")
        return super().SendInput(n, arr, size)


def _key_events(user32):
    """(vk, is_keyup) for every keyboard event recorded by FakeUser32.SendInput."""
    out = []
    for call in user32.calls:
        if call[0] != "send":
            continue
        for ev in call[3]:
            if ev[0] == "key":
                out.append((ev[1], bool(ev[3] & win.KEYEVENTF_KEYUP)))
    return out


class V011Win32ExceptionTests(unittest.TestCase):
    """v0.1.1: a non-BackendError exception must still release every modifier key."""

    def setUp(self):
        self._saved = (win._user32, win._kernel32, win._powrprof, win.time)
        self.k = FakeKernel32()
        self.p = FakePowrprof()
        win._kernel32, win._powrprof = self.k, self.p
        win.time = types.SimpleNamespace(sleep=lambda _s: None)

    def tearDown(self):
        win._user32, win._kernel32, win._powrprof, win.time = self._saved

    def _backend(self, raise_on=()):
        u = RaisingUser32(raise_on)
        win._user32 = u
        return win.WindowsBackend(), u

    def test_combo_keyup_oserror_still_releases_all_modifiers(self):
        # calls: 1 ctrl down, 2 shift down, 3 t down, 4 t up, 5 shift up (raises), ...
        b, u = self._backend(raise_on=(5,))
        b.key("combo:ctrl+shift+t")
        events = _key_events(u)
        ctrl_ups = [i for i, (vk, up) in enumerate(events) if vk == win.VK["control"] and up]
        shift_ups = [i for i, (vk, up) in enumerate(events) if vk == win.VK["shift"] and up]
        t_ups = [i for i, (vk, up) in enumerate(events) if vk == win.VK["t"] and up]
        self.assertTrue(ctrl_ups, "control must be released even when shift's key-up raises OSError")
        self.assertTrue(shift_ups and t_ups)
        # the control key-up comes after the failing attempt (call 5): the sweep ran
        self.assertGreaterEqual(len(ctrl_ups), 1)
        self.assertTrue(any(i >= 4 for i in ctrl_ups), events)
        self.assertEqual(events[-1][1], True)

    def test_combo_keydown_oserror_releases_pressed_keys_and_propagates(self):
        # call 3 is t down: ctrl and shift are already down when it raises
        b, u = self._backend(raise_on=(3,))
        with self.assertRaises(OSError):
            b.key("combo:ctrl+shift+t")
        events = _key_events(u)
        ups = {(vk) for vk, up in events if up}
        self.assertIn(win.VK["control"], ups)
        self.assertIn(win.VK["shift"], ups)
        self.assertNotIn(win.VK["t"], ups)

    def test_zoom_wheel_oserror_releases_ctrl(self):
        # calls: 1 ctrl down, 2 wheel (raises) -> finally ctrl up
        b, u = self._backend(raise_on=(2,))
        with self.assertRaises(OSError):
            b.zoom(3)
        events = _key_events(u)
        self.assertIn((win.VK["control"], True), events)

    def test_release_modifiers_oserror_on_shift_still_releases_others(self):
        # calls 1 and 2 are Shift's two attempts (both raise) -> Ctrl, Alt, Win must follow.
        b, u = self._backend(raise_on=(1, 2))
        with self.assertRaises(core.BackendError) as ctx:
            b.release_modifiers()
        self.assertIn("shift", str(ctx.exception))
        events = _key_events(u)
        released = {vk for vk, up in events if up}
        for name in ("shift", "control", "alt", "win"):
            self.assertIn(win.VK[name], released, name)

    def test_release_modifiers_all_five_attempts_per_key(self):
        b, u = self._backend(raise_on=(1, 2, 3, 4, 5, 6, 7, 8))
        with self.assertRaises(core.BackendError):
            b.release_modifiers()
        # Every modifier was attempted twice even though every call raised.
        vks = [vk for vk, up in _key_events(u) if up]
        for name in ("shift", "control", "alt", "win"):
            self.assertGreaterEqual(vks.count(win.VK[name]), 2, name)

    def test_tap_keyup_oserror_retries_and_reraises(self):
        # calls: 1 enter down, 2 enter up (raises) -> _try_keyup retry on call 3 -> re-raise.
        b, u = self._backend(raise_on=(2,))
        with self.assertRaises(OSError):
            b.key("enter")
        events = _key_events(u)
        enter_ups = [i for i, (vk, up) in enumerate(events) if vk == win.VK["enter"] and up]
        self.assertGreaterEqual(len(enter_ups), 2)


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V011PwaTests(unittest.TestCase):
    def _record_fetch(self, box, fail_next=0):
        box.ctx.eval(
            "var __calls = []; var __failNext = %d;"
            "fetch = function(path, opts){"
            "  __calls.push({path: path, body: (opts && opts.body) ? String(opts.body) : null});"
            "  if (__failNext > 0) { __failNext--; return Promise.reject(new Error('net')); }"
            "  return Promise.resolve({ ok:true, status:200, json:function(){ return Promise.resolve({ok:true}); } });"
            "};" % fail_next
        )

    def _calls(self, box):
        return json.loads(box.ctx.eval("JSON.stringify(__calls)"))

    def test_pwa_url_guard_rejects_deep_encoded_controls(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        box = PwaSandbox(conn)
        box.drain()
        self._record_fetch(box)
        for times in (1, 2, 3, 4, 5, 6, 7, 8, 10):
            enc = _percent_encode_times("\n", times)
            bad = "http://example.com/x" + enc
            box.ctx.eval("document.getElementById('clipInput').value = %s;" % json.dumps(bad))
            box.click("clipOpen:click")
            self.assertIn("http:// 또는 https:// 주소만", box.el("toast")["text"], (times, bad))
        self.assertEqual([c for c in self._calls(box) if c["path"] == "/api/openurl"], [])
        # A legitimate encoded space still opens.
        box.ctx.eval("document.getElementById('clipInput').value = 'https://example.com/a%20b';")
        box.click("clipOpen:click")
        calls = [c for c in self._calls(box) if c["path"] == "/api/openurl"]
        self.assertEqual(len(calls), 1)
        self.assertIn("https://example.com/a%20b", calls[0]["body"])

    def test_pwa_drag_lock_release_sent_when_connection_looks_off(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        box = PwaSandbox(conn)
        box.drain()
        self._record_fetch(box)
        # Drag lock on -> left button down.
        box.ctx.eval("__els['dragLock'].checked = true;")
        box.ctx.eval("__listeners['dragLock:change'][0]({target: __els['dragLock']});")
        box.drain()
        downs = [c for c in self._calls(box) if c["path"] == "/api/mouse/button" and '"down"' in (c["body"] or "")]
        self.assertEqual(len(downs), 1)
        # The connection drops (a click request fails): connected becomes false.
        box.ctx.eval("__failNext = 1;")
        box.ctx.eval("__els['dragLock'].checked = true;")
        box.click("btnLeft:click")
        saved = box.stored("conn")
        self.assertFalse(saved["connected"])
        # The tab goes hidden: the left button-up MUST still be sent (old code checked
        # connStatus() === "on" and skipped it, leaving the PC's left button held).
        before = len(self._calls(box))
        box.ctx.eval("__docHidden = true;")
        box.ctx.eval("__listeners['document:visibilitychange'][0]();")
        box.drain()
        ups = [c for c in self._calls(box)[before:] if c["path"] == "/api/mouse/button"]
        self.assertEqual(len(ups), 1)
        self.assertIn('"up"', ups[0]["body"])

    def test_pwa_drag_lock_release_retried_after_reconnect(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        box = PwaSandbox(conn)
        box.drain()
        self._record_fetch(box)
        box.ctx.eval("__els['dragLock'].checked = true;")
        box.ctx.eval("__listeners['dragLock:change'][0]({target: __els['dragLock']});")
        box.drain()
        # Hide while the release request itself fails (PC unreachable).
        box.ctx.eval("__failNext = 1;")
        box.ctx.eval("__docHidden = true;")
        box.ctx.eval("__listeners['document:visibilitychange'][0]();")
        box.drain()
        self.assertFalse(box.stored("conn")["connected"])
        ups_before = [c for c in self._calls(box) if c["path"] == "/api/mouse/button" and '"up"' in (c["body"] or "")]
        self.assertEqual(len(ups_before), 1)  # the failed attempt
        # Tab visible again: the status ping succeeds and the pending button-up is sent.
        before = len(self._calls(box))
        box.ctx.eval("__docHidden = false;")
        box.ctx.eval("__listeners['document:visibilitychange'][0]();")
        box.drain()
        after = self._calls(box)[before:]
        self.assertTrue(any(c["path"] == "/api/status" for c in after), after)
        ups = [c for c in after if c["path"] == "/api/mouse/button" and '"up"' in (c["body"] or "")]
        self.assertEqual(len(ups), 1, after)

    def test_pwa_scroll_sends_whole_notches_and_carries_fraction(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        box = PwaSandbox(conn)
        box.drain()
        self._record_fetch(box)
        # Scroll mode ON, then ten 1-px single-finger drags (0.45 wheel each at 100 %).
        box.click("btnScroll:click")
        box.ctx.eval(
            "__listeners['pad:touchstart'][0]({preventDefault: function(){}, touches: [{clientX: 100, clientY: 100}]});"
        )
        for i in range(1, 11):
            box.ctx.eval(
                "__listeners['pad:touchmove'][0]({preventDefault: function(){}, touches: [{clientX: 100, clientY: %d}]});"
                % (100 + i)
            )
        box.drain()
        scrolls = [c for c in self._calls(box) if c["path"] == "/api/mouse/scroll"]
        self.assertTrue(scrolls, "scroll requests were sent")
        dys = [json.loads(c["body"])["dy"] for c in scrolls]
        for dy in dys:
            self.assertEqual(dy, int(dy), dys)  # whole notches only
            self.assertNotEqual(dy, 0)
        self.assertEqual(sum(dys), 5, dys)  # 10 x 0.45 = 4.5 wheel -> 5 whole with -0.5 carried
        # Old behaviour check: the per-move value 0.45 rounded to 0 on the PC (nothing scrolled).
        js = server_static("app.js")
        self.assertIn("function takeWheel()", js)
        self.assertNotIn("api(\"/api/mouse/scroll\", { dx: round2(dx), dy: round2(dy) }, true)", js)


# ------------------------------------------------------------------ v0.1.4 regression tests


class V012CoreTokenTests(unittest.TestCase):
    """v0.1.4: token file re-issue boundary (malformed config shapes, unique temp, unwritable)."""

    def setUp(self):
        self.folder = tempfile.mkdtemp()
        self.path = os.path.join(self.folder, "config.json")

    def tearDown(self):
        shutil.rmtree(self.folder, ignore_errors=True)

    def _leftover_tmp(self):
        return [n for n in os.listdir(self.folder) if n.endswith(".tmp")]

    def test_non_object_or_invalid_token_config_is_reissued(self):
        bad = [
            "[]", "\"token\"", "42", "null", "true", "{not json",
            json.dumps({"token": 1234567890123456789012345}),
            json.dumps({"token": ["abcdef0123456789abcdef0123456789"]}),
            json.dumps({"token": "short"}),
            json.dumps({"token": "                    "}),
            json.dumps({"other": "abcdef0123456789abcdef0123456789"}),
        ]
        for i, content in enumerate(bad):
            with open(self.path, "w", encoding="utf-8") as f:
                f.write(content)
            token = core.load_or_create_token(self.path)
            self.assertRegex(token, r"^[0-9a-f]{32}$", content)
            with open(self.path, "r", encoding="utf-8") as f:
                saved = json.load(f)
            self.assertEqual(saved["token"], token, content)
            self.assertEqual(saved["version"], core.VERSION)
            self.assertEqual(core.load_or_create_token(self.path), token, content)
            self.assertEqual(self._leftover_tmp(), [], content)

    def test_valid_string_token_is_reused(self):
        good = "abcdef0123456789abcdef0123456789"
        with open(self.path, "w", encoding="utf-8") as f:
            json.dump({"token": "  " + good + "  ", "version": "0.1.1"}, f)
        self.assertEqual(core.load_or_create_token(self.path), good)
        self.assertEqual(self._leftover_tmp(), [])

    def test_concurrent_first_run_never_corrupts_the_file(self):
        results = []
        errors = []

        def run():
            try:
                results.append(core.load_or_create_token(self.path))
            except Exception as exc:  # pragma: no cover
                errors.append(exc)

        threads = [threading.Thread(target=run) for _ in range(8)]
        for t in threads:
            t.start()
        for t in threads:
            t.join()
        self.assertEqual(errors, [])
        self.assertTrue(all(re.fullmatch(r"[0-9a-f]{32}", t) for t in results), results)
        with open(self.path, "r", encoding="utf-8") as f:
            saved = json.load(f)
        self.assertIn(saved["token"], results)
        self.assertEqual(self._leftover_tmp(), [])
        self.assertEqual(core.load_or_create_token(self.path), saved["token"])

    def test_unwritable_token_path_raises_oserror_and_main_reports_it(self):
        blocker = os.path.join(self.folder, "not-a-dir")
        with open(blocker, "w", encoding="utf-8") as f:
            f.write("x")
        bad_path = os.path.join(blocker, "config.json")
        with self.assertRaises(OSError):
            core.load_or_create_token(bad_path)
        self.assertEqual(self._leftover_tmp(), [])
        import contextlib
        import io
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = server.main(["--host", "127.0.0.1", "--port", "8765", "--config", bad_path, "--no-browser", "--no-qr"])
        self.assertEqual(code, 1)
        self.assertIn("Could not save the pairing token", err.getvalue())
        self.assertIn(bad_path, err.getvalue())

    def test_print_banner_brackets_ipv6(self):
        import contextlib
        import io
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            server.print_banner("fe80::1", 8765, TOKEN, win.UnsupportedBackend(), show_qr=False)
        out = buf.getvalue()
        self.assertIn("Listening: http://[fe80::1]:8765", out)
        self.assertIn("http://[fe80::1]:8765/?token=" + TOKEN, out)
        self.assertIn("    [fe80::1]  /  8765  /  " + TOKEN, out)
        self.assertNotIn("http://fe80::1:8765", out)


class V012HttpTests(unittest.TestCase):
    """v0.1.4: /setup IPv6 pairing URL + IPv6 Host/Origin boundary + re-issued token on HTTP."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _request(self, method, path, token=None, headers=None, port=None):
        conn = http.client.HTTPConnection("127.0.0.1", port or self.port, timeout=5)
        hdrs = dict(headers or {})
        if token is not None:
            hdrs[core.TOKEN_HEADER] = token
        conn.request(method, path, headers=hdrs)
        res = conn.getresponse()
        raw = res.read()
        out = {k.lower(): v for k, v in res.getheaders()}
        conn.close()
        return res.status, out, raw

    def test_setup_page_brackets_ipv6_lan_ip(self):
        old = self.srv.access
        self.srv.access = core.resolve_access("fe80::1", [{"ip": "192.168.0.12", "adapter": "Wi-Fi"}], "192.168.0.12")
        try:
            code, _, raw = self._request("GET", "/setup")
        finally:
            self.srv.access = old
        self.assertEqual(code, 200)
        body = raw.decode("utf-8")
        self.assertIn("http://[fe80::1]:%d/?token=%s" % (self.port, TOKEN), body)
        self.assertIn("[fe80::1] : %d" % self.port, body)
        self.assertNotIn("http://fe80::1:", body)
        # v1.0.0: the pairing URL keeps the specified address even though the PC also has a
        # different LAN address (the other adapter is only listed as an alternative).
        self.assertIn('id="pairingUrl">http://[fe80::1]:%d/?token=%s' % (self.port, TOKEN), body)

    def test_ipv6_host_and_origin_boundary(self):
        port = self.port
        host6 = "[::1]:%d" % port
        code, out, raw = self._request(
            "GET", "/api/status", token=TOKEN, headers={"Host": host6, "Origin": "http://" + host6})
        self.assertEqual(code, 200, raw)
        self.assertEqual(json.loads(raw)["serverVersion"], "1.0.0")
        self.assertNotIn("access-control-allow-origin", out)
        code, out, raw = self._request(
            "GET", "/api/status", token=TOKEN, headers={"Host": host6, "Origin": "http://[::1]:9999"})
        self.assertEqual(code, 403)
        self.assertEqual(json.loads(raw)["error"], "forbidden_origin")
        self.assertNotIn("access-control-allow-origin", out)
        code, _, raw = self._request(
            "GET", "/api/status", token=TOKEN, headers={"Host": host6, "Origin": "https://" + host6})
        self.assertEqual(code, 403)
        code, _, raw = self._request(
            "GET", "/api/status", token=TOKEN, headers={"Host": host6, "Sec-Fetch-Site": "cross-site"})
        self.assertEqual(code, 403)
        code, _, raw = self._request(
            "GET", "/api/status", token="wrong-token-00000000000000000000", headers={"Host": host6})
        self.assertEqual(code, 401)

    def test_reissued_token_old_refused_new_accepted(self):
        folder = tempfile.mkdtemp()
        srv2 = None
        try:
            path = os.path.join(folder, "config.json")
            with open(path, "w", encoding="utf-8") as f:
                f.write("[]")
            new_token = core.load_or_create_token(path)
            self.assertNotEqual(new_token, TOKEN)
            srv2 = server.make_server("127.0.0.1", 0, new_token, FakeBackend())
            srv2.port = srv2.server_address[1]
            t = threading.Thread(target=srv2.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
            t.start()
            code, _, _ = self._request("GET", "/api/status", token=TOKEN, port=srv2.port)
            self.assertEqual(code, 401)
            code, _, raw = self._request("GET", "/api/status", token=new_token, port=srv2.port)
            self.assertEqual(code, 200)
            self.assertEqual(json.loads(raw)["serverVersion"], "1.0.0")
            self.assertEqual(core.load_or_create_token(path), new_token)
        finally:
            if srv2 is not None:
                srv2.shutdown()
                srv2.server_close()
            shutil.rmtree(folder, ignore_errors=True)


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V012PwaTests(unittest.TestCase):
    """v0.1.4: rotation re-anchor, background gesture reset, cross-tab token adoption, badge."""

    def _record_fetch(self, box):
        box.ctx.eval(
            "var __calls = []; var __unauth = false;"
            "fetch = function(path, opts){"
            "  __calls.push({path: path, body: (opts && opts.body) ? String(opts.body) : null,"
            "    token: (opts && opts.headers) ? String(opts.headers['X-PadRemote-Token']) : null});"
            "  if (__unauth) return Promise.resolve({ ok:false, status:401,"
            "    json:function(){ return Promise.resolve({ok:false, error:'unauthorized'}); } });"
            "  return Promise.resolve({ ok:true, status:200,"
            "    json:function(){ return Promise.resolve({ok:true, name:'HOME-PC', serverVersion:'1.0.0'}); } });"
            "};"
        )

    def _calls(self, box, path=None):
        calls = json.loads(box.ctx.eval("JSON.stringify(__calls)"))
        return [c for c in calls if path is None or c["path"] == path]

    def _conn(self, token="tok-abcdef1234567890", pc="HOME-PC"):
        return {"host": "192.168.0.12", "port": 8765, "token": token, "connected": True,
                "pcName": pc, "serverVersion": "1.0.0", "serverCompat": "ok"}

    def _touch(self, box, kind, x, y, touches=None):
        pts = touches if touches is not None else [{"clientX": x, "clientY": y}]
        box.ctx.eval(
            "__listeners['pad:%s'][0]({preventDefault: function(){}, touches: %s});"
            % (kind, json.dumps(pts))
        )

    def test_rotation_reanchors_instead_of_jumping(self):
        box = PwaSandbox(self._conn())
        box.drain()
        self._record_fetch(box)
        self._touch(box, "touchstart", 100, 100)
        self._touch(box, "touchmove", 110, 100)
        box.drain()
        first = self._calls(box, "/api/mouse/move")
        self.assertTrue(first, "normal move before rotation is sent")
        # Rotate: portrait 390x844 -> landscape 844x390 while the finger is still down.
        box.ctx.eval("window.innerWidth = 844; window.innerHeight = 390; __listeners['window:resize'][0]();")
        before = len(self._calls(box, "/api/mouse/move"))
        self._touch(box, "touchmove", 600, 100)  # new coordinate space: the huge jump
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/mouse/move")), before,
            "the first move after rotation only re-anchors (no cursor jump)")
        self._touch(box, "touchmove", 610, 100)
        box.drain()
        after = self._calls(box, "/api/mouse/move")
        self.assertEqual(len(after), before + 1)
        dx = json.loads(after[-1]["body"])["dx"]
        self.assertTrue(0 < dx < 40, dx)  # 10 px * 1.5 gain, not 500 px
        # A same-aspect resize (mobile URL bar) must not swallow a move.
        box.ctx.eval("window.innerHeight = 820; __listeners['window:resize'][0]();")
        count = len(self._calls(box, "/api/mouse/move"))
        self._touch(box, "touchmove", 620, 101)
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/mouse/move")), count + 1)
        self._touch(box, "touchend", 0, 0, touches=[])

    def test_hidden_resets_gesture_and_blur_resets_mouse_drag(self):
        box = PwaSandbox(self._conn())
        box.drain()
        self._record_fetch(box)
        # Finger down, tab hidden without a touchcancel: the stale gesture is dropped, so the
        # later touchend is not mistaken for a tap.
        self._touch(box, "touchstart", 100, 100)
        box.ctx.eval("__docHidden = true; __listeners['document:visibilitychange'][0]();")
        box.ctx.eval("__docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        before = len(self._calls(box, "/api/mouse/click"))
        self._touch(box, "touchend", 0, 0, touches=[])
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/mouse/click")), before,
            "no click from a gesture that was cut off by backgrounding")
        # A fresh tap after returning still works. (Double-tap window: use a far position.)
        self._touch(box, "touchstart", 300, 400)
        self._touch(box, "touchend", 0, 0, touches=[])
        box.drain()
        clicks = self._calls(box, "/api/mouse/click")
        self.assertEqual(len(clicks), before + 1)
        # Desktop fallback: blur while the mouse is down never delivers mouseup.
        box.ctx.eval("__listeners['pad:mousedown'][0]({clientX: 10, clientY: 10});")
        box.ctx.eval("__listeners['window:blur'][0]();")
        moves = len(self._calls(box, "/api/mouse/move"))
        box.ctx.eval("__listeners['window:mousemove'][0]({clientX: 40, clientY: 10});")
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/mouse/move")), moves)
        box.ctx.eval("__listeners['pad:mousedown'][0]({clientX: 10, clientY: 10});")
        box.ctx.eval("__listeners['window:mousemove'][0]({clientX: 40, clientY: 10});")
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/mouse/move")), moves + 1)

    def test_reissued_token_badge_and_cross_tab_adoption(self):
        box = PwaSandbox(self._conn(token="old-token-0123456789"))
        box.drain()
        self._record_fetch(box)
        # The PC server was re-issued a token: the resume ping answers 401.
        box.ctx.eval("__unauth = true;")
        box.ctx.eval("__docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        self.assertEqual(box.el("padBadgeSub")["text"], "토큰이 올바르지 않음 — 눌러서 연결 설정 열기")
        self.assertFalse(box.stored("conn")["connected"])
        self.assertEqual(box.stored("conn")["error"], "unauthorized")
        # Another tab / the new pairing link saves the new token; on resume this tab adopts it.
        box.ctx.eval("__unauth = false;")
        new_conn = self._conn(token="new-token-9876543210")
        new_conn["connected"] = False
        box.ctx.eval("__store['padremote.conn'] = %s;" % json.dumps(json.dumps(new_conn)))
        before = len(self._calls(box))
        box.ctx.eval("__docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        after = self._calls(box)[before:]
        status = [c for c in after if c["path"] == "/api/status"]
        self.assertTrue(status, after)
        self.assertEqual(status[0]["token"], "new-token-9876543210")
        self.assertEqual(box.el("tokenInput")["value"], "new-token-9876543210")
        self.assertTrue(box.stored("conn")["connected"])
        self.assertEqual(box.stored("conn")["error"], "")
        js = server_static("app.js")
        self.assertIn("if (s === \"off\" && conn.error === \"unauthorized\") return \"토큰 확인 필요\";", js)
        self.assertIn("var APP_VERSION = \"1.0.0\";", js)
        sw = server_static("sw.js")
        self.assertIn("const CACHE = \"padremote-v1.0.0\";", sw)
        self.assertNotIn("\"padremote-v0.1.1\"", sw)


# ------------------------------------------------------------------ v0.1.4 regression tests


class V013ConfigRecoveryTests(unittest.TestCase):
    """v0.1.4: corrupt config.json recovery (BOM, unsafe token shapes, huge/binary files)."""

    def setUp(self):
        self.folder = tempfile.mkdtemp()
        self.path = os.path.join(self.folder, "config.json")

    def tearDown(self):
        shutil.rmtree(self.folder, ignore_errors=True)

    def _leftover_tmp(self):
        return [n for n in os.listdir(self.folder) if n.endswith(".tmp")]

    def test_bom_prefixed_config_is_recovered(self):
        good = "abcdef0123456789abcdef0123456789"
        with open(self.path, "w", encoding="utf-8") as f:
            f.write("\ufeff" + json.dumps({"token": good, "version": "0.1.2"}))
        self.assertEqual(core.load_or_create_token(self.path), good)
        self.assertEqual(self._leftover_tmp(), [])

    def test_url_unsafe_or_control_tokens_are_reissued(self):
        base = "abcdef0123456789abcdef0123456789"
        # (A trailing newline/space is trimmed before the check and the token is reused — that
        # tolerance is pinned by test_unreserved_token_shapes_are_reused.)
        bad = [
            "token&with&amp=1&0123456789",
            "token#fragment#0123456789",
            "token%2Fencoded%200123456789",
            "token?query=1&token=2",
            base[:10] + "+" + base[11:],
            "\uac00" * 16,                         # non-ASCII
            base[:20] + "\u0000" + base[20:],      # NUL
            "!" * 16,
            "a" * 129,                             # over MAX_TOKEN_CHARS
        ]
        for value in bad:
            with open(self.path, "w", encoding="utf-8") as f:
                json.dump({"token": value, "version": "0.1.2"}, f)
            token = core.load_or_create_token(self.path)
            self.assertRegex(token, r"^[0-9a-f]{32}$", repr(value))
            self.assertNotEqual(token, value, repr(value))
            with open(self.path, "r", encoding="utf-8") as f:
                saved = json.load(f)
            self.assertEqual(saved["token"], token, repr(value))
            self.assertEqual(self._leftover_tmp(), [], repr(value))

    def test_unreserved_token_shapes_are_reused(self):
        for good in ("A" * 16, "a-b_c.d~e" + "0" * 8, "a" * 128, "  " + "abc123DEF456ghi789" + "  "):
            with open(self.path, "w", encoding="utf-8") as f:
                json.dump({"token": good}, f)
            self.assertEqual(core.load_or_create_token(self.path), good.strip(), repr(good))

    def test_oversized_or_binary_config_is_reissued(self):
        big = json.dumps({"token": "a" * 32, "pad": "x" * (core.MAX_CONFIG_BYTES + 10)})
        with open(self.path, "w", encoding="utf-8") as f:
            f.write(big)
        token = core.load_or_create_token(self.path)
        self.assertRegex(token, r"^[0-9a-f]{32}$")
        self.assertNotEqual(token, "a" * 32)
        with open(self.path, "wb") as f:
            f.write(b"\xff\xfe\x00not utf-8 \x80\x81")
        self.assertRegex(core.load_or_create_token(self.path), r"^[0-9a-f]{32}$")
        open(self.path, "wb").close()
        self.assertRegex(core.load_or_create_token(self.path), r"^[0-9a-f]{32}$")
        self.assertEqual(self._leftover_tmp(), [])

    def test_generated_token_is_url_and_header_safe(self):
        token = core.load_or_create_token(self.path)
        self.assertRegex(token, r"^[0-9a-f]{32}$")
        self.assertEqual(urllib.parse.quote(token, safe=""), token)
        url = server.pairing_url("192.168.0.5", 8765, token)
        self.assertEqual(urllib.parse.parse_qs(urllib.parse.urlsplit(url).query)["token"], [token])
        self.assertEqual(server._header_values({"X": "1"}, "x"), ["1"])
        self.assertTrue(server._has_header({"Transfer-Encoding": ""}, "transfer-encoding"))
        self.assertFalse(server._has_header({"Host": "a"}, "Transfer-Encoding"))


class V013HttpTests(unittest.TestCase):
    """v0.1.4: smuggling boundaries (duplicate Content-Length, empty TE, duplicate Host/Origin)
    and the bounded leftover drain on connection close."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def raw_exchange(self, payload, wait=0.6):
        s = socket.create_connection(("127.0.0.1", self.port), timeout=3)
        try:
            s.sendall(payload)
            out = b""
            s.settimeout(wait)
            while True:
                try:
                    part = s.recv(65536)
                except socket.timeout:
                    break
                if not part:
                    break
                out += part
            return out
        finally:
            s.close()

    def _smuggled(self):
        return ("GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n\r\n"
                % (self.port, TOKEN)).encode()

    def test_duplicate_content_length_with_zero_first_closes_without_smuggling(self):
        smug = self._smuggled()
        for method, path in (("GET", "/api/status"), ("HEAD", "/api/status"), ("OPTIONS", "/api/status")):
            payload = (
                "%s %s HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
                "Content-Length: 0\r\nContent-Length: %d\r\n\r\n"
                % (method, path, self.port, TOKEN, len(smug))
            ).encode("ascii") + smug
            raw = self.raw_exchange(payload)
            low = raw.lower()
            self.assertEqual(low.count(b"http/1.1 "), 1, (method, raw[:200]))
            self.assertIn(b"connection: close", low, method)
        # Two zero-length Content-Length lines are ambiguous too: answered, then closed.
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Content-Length: 0\r\nContent-Length: 0\r\n\r\n" % (self.port, TOKEN)
        ).encode("ascii")
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 200"), raw[:80])
        self.assertIn(b"connection: close", raw.lower())
        self.assertEqual(raw.lower().count(b"http/1.1 "), 1)

    def test_empty_transfer_encoding_header_does_not_slip_past(self):
        before = len([c for c in self.backend.calls if c[0] == "clipboard_get"])
        body = b'{"op":"get"}'
        payload = (
            "POST /api/clipboard HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Transfer-Encoding: \r\nContent-Length: %d\r\nContent-Type: application/json\r\n\r\n"
            % (self.port, TOKEN, len(body))
        ).encode("ascii") + body
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 400"), raw[:120])
        self.assertIn(b"bad_request", raw)
        self.assertIn(b"connection: close", raw.lower())
        self.assertEqual(len([c for c in self.backend.calls if c[0] == "clipboard_get"]), before)
        # On GET the empty TE header alone still marks "a body may be pending" → close.
        smug = self._smuggled()
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Transfer-Encoding: \r\n\r\n" % (self.port, TOKEN)
        ).encode("ascii") + b"5\r\nhello\r\n0\r\n\r\n" + smug
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 200"), raw[:80])
        self.assertIn(b"connection: close", raw.lower())
        self.assertEqual(raw.lower().count(b"http/1.1 "), 1)

    def test_duplicate_host_or_origin_header_is_403(self):
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nHost: evil.example\r\n"
            "X-PadRemote-Token: %s\r\nConnection: close\r\n\r\n" % (self.port, TOKEN)
        ).encode("ascii")
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 403"), raw[:100])
        self.assertIn(b"forbidden_host", raw)
        self.assertNotIn(b"access-control-allow-origin", raw.lower())
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nOrigin: http://127.0.0.1:%d\r\n"
            "Origin: http://evil.example\r\nX-PadRemote-Token: %s\r\nConnection: close\r\n\r\n"
            % (self.port, self.port, TOKEN)
        ).encode("ascii")
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 403"), raw[:100])
        self.assertIn(b"forbidden_origin", raw)
        self.assertNotIn(b"access-control-allow-origin", raw.lower())
        # A single Host + matching Origin still works.
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nOrigin: http://127.0.0.1:%d\r\n"
            "X-PadRemote-Token: %s\r\nConnection: close\r\n\r\n" % (self.port, self.port, TOKEN)
        ).encode("ascii")
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 200"), raw[:100])

    def test_closing_connection_drains_unread_body_after_reply(self):
        body = b"x" * 40000
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Content-Length: %d\r\n\r\n" % (self.port, TOKEN, len(body))
        ).encode("ascii") + body
        t0 = time.time()
        raw = self.raw_exchange(payload)
        elapsed = time.time() - t0
        self.assertTrue(raw.startswith(b"HTTP/1.1 200"), raw[:80])
        self.assertIn(b"connection: close", raw.lower())
        self.assertIn(b'"ok": true', raw)
        self.assertEqual(raw.lower().count(b"http/1.1 "), 1)
        self.assertLess(elapsed, 2.0)
        # POST to a non-API path with a big body: 404 is still delivered complete, then close.
        payload = (
            "POST /not-an-api HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nContent-Length: %d\r\n\r\n"
            % (self.port, len(body))
        ).encode("ascii") + body
        raw = self.raw_exchange(payload)
        self.assertTrue(raw.startswith(b"HTTP/1.1 404"), raw[:80])
        self.assertIn(b"connection: close", raw.lower())
        self.assertIn(b"not_found", raw)
        self.assertEqual(raw.lower().count(b"http/1.1 "), 1)

    def test_keepalive_pipeline_and_zero_content_length_still_work(self):
        smug = self._smuggled()
        payload = (
            "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Content-Length: 0\r\n\r\n" % (self.port, TOKEN)
        ).encode("ascii") + smug
        raw = self.raw_exchange(payload)
        self.assertEqual(raw.lower().count(b"http/1.1 "), 2, raw[:120])
        self.assertEqual(raw.count(b'"ok": true'), 2)
        self.assertNotIn(b"connection: close", raw.lower()[:raw.find(b"\r\n\r\n")])


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V013PwaTests(unittest.TestCase):
    """v0.1.4: diagnostics line separators/bad timestamps, UTF-8 backup cap, connLast server
    version, queued scroll dropped on rotate / hide."""

    def _record_fetch(self, box):
        box.ctx.eval(
            "var __calls = [];"
            "fetch = function(path, opts){"
            "  __calls.push({path: path, body: (opts && opts.body) ? String(opts.body) : null});"
            "  return Promise.resolve({ ok:true, status:200,"
            "    json:function(){ return Promise.resolve({ok:true, name:'HOME-PC', serverVersion:'1.0.0'}); } });"
            "};"
        )

    def _calls(self, box, path=None):
        calls = json.loads(box.ctx.eval("JSON.stringify(__calls)"))
        return [c for c in calls if path is None or c["path"] == path]

    def _conn(self, **overrides):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        conn.update(overrides)
        return conn

    def _touch(self, box, kind, x, y, touches=None):
        pts = touches if touches is not None else [{"clientX": x, "clientY": y}]
        box.ctx.eval(
            "__listeners['pad:%s'][0]({preventDefault: function(){}, touches: %s});"
            % (kind, json.dumps(pts))
        )

    def test_diagnostics_line_separators_and_bad_timestamps(self):
        now_ms = int(time.time() * 1000)
        box = PwaSandbox(self._conn(pcName="\uc9d1\u2028PC\u2029B", lastOkAt=now_ms - 60000,
                                    lastFailAt=0, lastFailTag=""))
        box.drain()
        box.enable_clipboard()
        box.click("connDiagCopy:click")
        text = box.copied()
        self.assertNotIn("\u2028", text)
        self.assertNotIn("\u2029", text)
        self.assertIn("PC: \uc9d1 PC B (192.168.0.12:8765)", text)
        self.assertEqual(len(text.split("\n")), 8)
        # A stored timestamp that is not a number must not print "NaN일 전": the boot ping is
        # answered 401, so lastOkAt stays the corrupt "abc" from storage and the failed state is
        # kept for the snapshot the button builds.
        bad = PwaSandbox(self._conn(connected=False, error="timeout", lastOkAt="abc",
                                    lastFailAt="xyz", lastFailTag="timeout"),
                         fetch_queue=[{"status": 401, "data": {"ok": False, "error": "unauthorized"}}])
        bad.drain()
        bad.enable_clipboard()
        bad.click("connDiagCopy:click")
        text2 = bad.copied()
        self.assertNotIn("NaN", text2)
        self.assertIn("\uc0c1\ud0dc: \uc5f0\uacb0 \uc2e4\ud328 (unauthorized)", text2)
        self.assertIn("\ub9c8\uc9c0\ub9c9 \uc131\uacf5: \uc5c6\uc74c", text2)
        self.assertIn("\ub9c8\uc9c0\ub9c9 \uc2dc\ub3c4: \ubc29\uae08 \uc804 \u00b7 \uc2e4\ud328 (unauthorized)", text2)
        self.assertEqual(len(text2.split("\n")), 8)
        js = server_static("app.js")
        self.assertIn("var okAt = Number(d.lastOkAt);", js)
        self.assertIn("(isFinite(okAt) && okAt > 0)", js)

    def _import_with_claimed_size(self, box, text, claimed_size=1000):
        payload = {"target": {"files": [{"size": claimed_size, "text": text}], "value": ""}}
        box.ctx.eval("__els['backupFile'].value = '';")
        box.ctx.eval("__listeners['backupFile:change'][0](%s);" % json.dumps(payload))
        box.drain()

    def test_backup_cap_counts_utf8_bytes(self):
        # 90,000 Korean characters: 90k UTF-16 units (< 262,144) but 270k UTF-8 bytes.
        doc = json.dumps({"app": "PadRemote", "version": 1, "note": "\uac00" * 90000}, ensure_ascii=False)
        self.assertLess(len(doc), 262144)
        self.assertGreater(len(doc.encode("utf-8")), 262144)
        box = PwaSandbox(self._conn())
        box.drain()
        self._import_with_claimed_size(box, doc)
        self.assertFalse(box.el("backupResult")["hidden"])
        self.assertIn("\ud30c\uc77c\uc774 \ub108\ubb34 \ucee4\uc694", box.el("backupResult")["text"])
        self.assertIn("\uc801\uc6a9\ud558\uc9c0 \uc54a\uc558\uc5b4\uc694", box.el("toast")["text"])
        # The same length in ASCII stays under the cap and imports normally.
        ascii_doc = json.dumps({"app": "PadRemote", "version": 1, "note": "a" * 90000})
        box2 = PwaSandbox(self._conn())
        box2.drain()
        self._import_with_claimed_size(box2, ascii_doc)
        self.assertFalse(box2.el("backupResult")["hidden"])
        js = server_static("app.js")
        self.assertIn("function backupUtf8Bytes(text, cap)", js)
        self.assertIn("backupUtf8Bytes(s, BACKUP_MAX_BYTES) > BACKUP_MAX_BYTES", js)

    def test_conn_last_shows_server_version(self):
        now_ms = int(time.time() * 1000)
        box = PwaSandbox(self._conn(lastOkAt=now_ms, serverVersion="1.0.0"))
        box.drain()
        self.assertIn("\u00b7 v1.0.0", box.el("connLast")["text"])
        self.assertIn("\ub9c8\uc9c0\ub9c9 \uc131\uacf5:", box.el("connLast")["text"])
        box2 = PwaSandbox(self._conn(lastOkAt=now_ms, serverVersion=""))
        box2.drain()
        self.assertNotIn("\u00b7 v", box2.el("connLast")["text"])
        js = server_static("app.js")
        self.assertIn("var ver = diagOneLine(conn.serverVersion, 24).replace(/^v/i, \"\");", js)

    def test_queued_scroll_is_dropped_on_rotation_and_hide(self):
        box = PwaSandbox(self._conn())
        box.drain()
        self._record_fetch(box)
        box.click("btnScroll:click")
        self._touch(box, "touchstart", 100, 100)
        self._touch(box, "touchmove", 100, 101)  # 0.45 wheel: carried, nothing sent yet
        box.drain()
        self.assertEqual(self._calls(box, "/api/mouse/scroll"), [])
        box.ctx.eval("window.innerWidth = 844; window.innerHeight = 390; __listeners['window:resize'][0]();")
        self._touch(box, "touchmove", 400, 101)  # re-anchor only
        box.drain()
        self._touch(box, "touchmove", 401, 101)  # 0.45 again — 0.9 would round to one notch if kept
        box.drain()
        self.assertEqual(self._calls(box, "/api/mouse/scroll"), [],
            "a queued scroll notch from before the rotation was dropped")
        # Same for hiding the tab.
        self._touch(box, "touchend", 0, 0, touches=[])
        self._touch(box, "touchstart", 100, 300)
        self._touch(box, "touchmove", 100, 301)
        box.drain()
        self.assertEqual(self._calls(box, "/api/mouse/scroll"), [])
        box.ctx.eval("__docHidden = true; __listeners['document:visibilitychange'][0]();")
        box.ctx.eval("__docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        self._touch(box, "touchstart", 100, 500)
        self._touch(box, "touchmove", 100, 501)
        box.drain()
        self.assertEqual(self._calls(box, "/api/mouse/scroll"), [],
            "a queued scroll notch from before the tab was hidden was dropped")
        js = server_static("app.js")
        self.assertIn("pendScroll.dx = 0; pendScroll.dy = 0;", js)
        self.assertIn("|| c === 0x2028 || c === 0x2029", js)
        self.assertIn("var APP_VERSION = \"1.0.0\";", js)
        sw = server_static("sw.js")
        self.assertIn("const CACHE = \"padremote-v1.0.0\";", sw)
        self.assertNotIn("padremote-v0.0.2", sw)


# ------------------------------------------------------------------ v0.1.4 regression tests


class V014HttpTests(unittest.TestCase):
    """v0.1.4: 5 s whole-request deadline (slowloris), 503 over the connection cap, /setup copy UI."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()
        self._leftover = {}

    def _request(self, method, path, port=None):
        conn = http.client.HTTPConnection("127.0.0.1", port or self.port, timeout=5)
        conn.request(method, path)
        res = conn.getresponse()
        raw = res.read()
        out = {k.lower(): v for k, v in res.getheaders()}
        conn.close()
        return res.status, out, raw

    def _status_bytes(self, port, path="/api/status", close=False):
        return (
            "GET %s HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n%s\r\n"
            % (path, port, TOKEN, "Connection: close\r\n" if close else "")
        ).encode("ascii")

    def _read_response(self, sock):
        # v1.0.0: a single recv can return two pipelined responses at once. Keeping the bytes
        # after this response (per socket id) means the next read sees the second response
        # instead of b"" — the old helper dropped them and made the pipelining check flaky.
        leftover = getattr(self, "_leftover", None)
        if leftover is None:
            leftover = self._leftover = {}
        key = id(sock)
        buf = leftover.pop(key, b"")
        while b"\r\n\r\n" not in buf:
            chunk = sock.recv(65536)
            if not chunk:
                return buf
            buf += chunk
        head, rest = buf.split(b"\r\n\r\n", 1)
        m = re.search(rb"(?i)content-length:\s*(\d+)", head)
        need = int(m.group(1)) if m else 0
        while len(rest) < need:
            chunk = sock.recv(65536)
            if not chunk:
                break
            rest += chunk
        if len(rest) > need:
            leftover[key] = rest[need:]
        return head + b"\r\n\r\n" + rest[:need]

    def _dribble_closes(self, first, rest, interval=0.4, limit=9.0):
        """Sends the first bytes at once and then one byte per interval; returns (closed, elapsed)."""
        s = socket.create_connection(("127.0.0.1", self.port), timeout=0.5)
        t0 = time.monotonic()
        closed = False
        try:
            if first:
                s.sendall(first)
            idx = 0
            while time.monotonic() - t0 < limit:
                if idx < len(rest):
                    try:
                        s.sendall(rest[idx:idx + 1])
                        idx += 1
                    except OSError:
                        closed = True
                        break
                try:
                    if s.recv(1024) == b"":
                        closed = True
                        break
                except socket.timeout:
                    pass
                except OSError:
                    closed = True
                    break
                time.sleep(interval)
            if not closed:
                s.settimeout(0.5)
                try:
                    closed = s.recv(1024) == b""
                except OSError:
                    closed = True
        finally:
            s.close()
        return closed, time.monotonic() - t0

    def test_slowloris_dribbled_headers_close_at_deadline(self):
        self.assertEqual(server.REQUEST_DEADLINE_S, 5.0)
        closed, elapsed = self._dribble_closes(
            b"GET /api/status HTTP/1.1\r\nHost: 127.0.0.1\r\n",
            b"X-Dribble: " + b"a" * 40 + b"\r\n\r\n",
        )
        self.assertTrue(closed, "slowloris connection was never closed (%.1f s)" % elapsed)
        self.assertLess(elapsed, 7.5, "slowloris survived past the 5 s deadline (%.2f s)" % elapsed)
        # Normal requests still work right after.
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request("GET", "/api/status", headers={core.TOKEN_HEADER: TOKEN})
            res = conn.getresponse()
            res.read()
            self.assertEqual(res.status, 200)
        finally:
            conn.close()

    def test_dribbled_request_line_also_hits_the_deadline(self):
        closed, elapsed = self._dribble_closes(
            b"G", b"ET /api/status HTTP/1.1\r\nHost: 127.0.0.1\r\nX-PadRemote-Token: " + TOKEN.encode() + b"\r\n\r\n"
        )
        self.assertTrue(closed, "dribbled request line was never closed (%.1f s)" % elapsed)
        self.assertLess(elapsed, 7.5, elapsed)

    def test_dribbled_body_also_hits_the_deadline(self):
        body = b'{"action":"enter","pad":"' + b"x" * 15 + b'"}'
        head = (
            "POST /api/key HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n"
            "Content-Type: application/json\r\nContent-Length: %d\r\n\r\n" % (self.port, TOKEN, len(body))
        ).encode("ascii")
        closed, elapsed = self._dribble_closes(head, body)
        self.assertTrue(closed, "dribbled POST body was never closed (%.1f s)" % elapsed)
        self.assertLess(elapsed, 7.5, elapsed)

    def test_idle_keepalive_uses_30s_timeout_and_pipelining_still_works(self):
        # A complete request, then an idle gap longer than REQUEST_DEADLINE_S: the connection must
        # stay open (the 5 s deadline starts only at the first byte of the next request).
        s = socket.create_connection(("127.0.0.1", self.port), timeout=8.0)
        try:
            s.sendall(self._status_bytes(self.port))
            first = self._read_response(s)
            self.assertIn(b"HTTP/1.1 200", first)
            time.sleep(5.6)
            s.sendall(self._status_bytes(self.port, "/api/ping", close=True))
            second = self._read_response(s)
            self.assertIn(b"HTTP/1.1 200", second)
            self.assertIn(b'"pong": true', second)
        finally:
            s.close()
        # Two pipelined requests in one write are both answered in order.
        s = socket.create_connection(("127.0.0.1", self.port), timeout=5.0)
        try:
            s.sendall(self._status_bytes(self.port) + self._status_bytes(self.port, "/api/ping", close=True))
            r1 = self._read_response(s)
            r2 = self._read_response(s)
            self.assertIn(b"HTTP/1.1 200", r1)
            self.assertIn(b'"serverVersion"', r1)
            self.assertIn(b"HTTP/1.1 200", r2)
            self.assertIn(b'"pong": true', r2)
        finally:
            s.close()

    def test_over_cap_answers_503_without_blocking(self):
        srv = server.make_server("127.0.0.1", 0, TOKEN, FakeBackend())
        srv.port = srv.server_address[1]
        srv.max_connections = 2
        thread = threading.Thread(target=srv.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
        thread.start()
        idles = []
        try:
            for _ in range(2):
                idles.append(socket.create_connection(("127.0.0.1", srv.port), timeout=3))
            deadline = time.monotonic() + 3.0
            while time.monotonic() < deadline and srv._active_connections < 2:
                time.sleep(0.02)
            self.assertEqual(srv._active_connections, 2)
            t0 = time.monotonic()
            third = socket.create_connection(("127.0.0.1", srv.port), timeout=3)
            try:
                third.sendall(self._status_bytes(srv.port))
                raw = b""
                while True:
                    data = third.recv(65536)
                    if not data:
                        break
                    raw += data
            finally:
                third.close()
            elapsed = time.monotonic() - t0
            self.assertTrue(raw.startswith(b"HTTP/1.1 503"), raw[:80])
            self.assertIn(b'"error": "server_busy"', raw)
            self.assertIn(b"Retry-After: 1", raw)
            self.assertIn(b"Connection: close", raw)
            self.assertLess(elapsed, 2.0, "503 rejection blocked the accept loop (%.2f s)" % elapsed)
            self.assertGreaterEqual(srv.busy_rejections, 1)
            # Freeing a slot lets the next connection through normally.
            idles.pop().close()
            deadline = time.monotonic() + 3.0
            while time.monotonic() < deadline and srv._active_connections > 1:
                time.sleep(0.02)
            conn = http.client.HTTPConnection("127.0.0.1", srv.port, timeout=5)
            try:
                conn.request("GET", "/api/status", headers={core.TOKEN_HEADER: TOKEN})
                res = conn.getresponse()
                body = res.read()
                self.assertEqual(res.status, 200, body)
            finally:
                conn.close()
        finally:
            for s in idles:
                try:
                    s.close()
                except OSError:
                    pass
            srv.shutdown()
            srv.server_close()

    def test_setup_page_copy_buttons_and_script(self):
        code, out, raw = self._request("GET", "/setup")
        body = raw.decode("utf-8")
        self.assertEqual(code, 200)
        self.assertIn('id="pairingUrl"', body)
        self.assertIn('id="pairingToken"', body)
        self.assertIn('data-copy="pairingUrl"', body)
        self.assertIn('data-copy="pairingToken"', body)
        self.assertIn('<script src="/setup.js"></script>', body)
        self.assertNotIn("<script>", body)
        self.assertIn("script-src 'self'", out.get("content-security-policy", ""))
        code, out, raw = self._request("GET", "/setup.js")
        self.assertEqual(code, 200)
        self.assertIn("text/javascript", out.get("content-type", ""))
        js = raw.decode("utf-8")
        self.assertIn("✓ 복사됨", js)
        self.assertIn("복사 실패", js)
        self.assertIn("COPY_FEEDBACK_MS = 1800", js)
        self.assertIn("data-copy", js)
        self.assertIn("navigator.clipboard", js)
        self.assertNotIn("fetch(", js)

    def test_pwa_version_and_cache_are_v014(self):
        app = server_static("app.js")
        sw = server_static("sw.js")
        self.assertIn('var APP_VERSION = "1.0.0";', app)
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        # v1.0.0: the old-cache check matches the whole cache name — the bare prefix
        # "padremote-v0.1.3" is also a prefix of the current "padremote-v1.0.0".
        self.assertNotIn('padremote-v0.1.3"', sw)
        self.assertIn('url.pathname === "/setup.js"', sw)
        self.assertIn("var COPY_FEEDBACK_MS = 1800;", app)
        self.assertIn('btn.textContent = "✓ 복사됨";', app)
        self.assertIn("copyFromButton($(\"connCopyCmd\"), cmd,", app)
        self.assertIn("copyFromButton($(\"connDiagCopy\"), text,", app)


class V014ConfigSymlinkTests(unittest.TestCase):
    """v0.1.4: config.json symlink defense and exclusive temp + fsync + atomic replace."""

    def setUp(self):
        self.folder = tempfile.mkdtemp()
        self.path = os.path.join(self.folder, "config.json")

    def tearDown(self):
        shutil.rmtree(self.folder, ignore_errors=True)

    def _write_json(self, path, obj):
        with open(path, "w", encoding="utf-8") as f:
            json.dump(obj, f)

    def test_symlinked_config_is_never_read_and_is_replaced_atomically(self):
        target = os.path.join(self.folder, "elsewhere.json")
        target_token = "a" * 32
        self._write_json(target, {"token": target_token, "version": "0.1.3"})
        os.symlink(target, self.path)
        token = core.load_or_create_token(self.path)
        self.assertNotEqual(token, target_token, "the token in the link target was reused")
        self.assertEqual(len(token), 32)
        self.assertFalse(os.path.islink(self.path), "the link was not replaced by a real file")
        with open(self.path, encoding="utf-8") as f:
            data = json.load(f)
        self.assertEqual(data["token"], token)
        self.assertEqual(data["version"], "1.0.0")
        with open(target, encoding="utf-8") as f:
            self.assertEqual(json.load(f)["token"], target_token, "the link target was modified")
        # Second call reuses the new regular file; no temp file is left behind.
        self.assertEqual(core.load_or_create_token(self.path), token)
        leftovers = [n for n in os.listdir(self.folder) if n.endswith(".tmp")]
        self.assertEqual(leftovers, [], leftovers)
        if os.name == "posix":
            self.assertEqual(stat.S_IMODE(os.stat(self.path).st_mode), 0o600)

    def test_dangling_symlink_is_replaced_with_a_new_token(self):
        os.symlink(os.path.join(self.folder, "missing.json"), self.path)
        token = core.load_or_create_token(self.path)
        self.assertEqual(len(token), 32)
        self.assertFalse(os.path.islink(self.path))
        self.assertEqual(core.load_or_create_token(self.path), token)

    def test_directory_at_config_path_raises_oserror_and_leaves_no_tmp(self):
        os.mkdir(self.path)
        with self.assertRaises(OSError):
            core.load_or_create_token(self.path)
        self.assertEqual(os.listdir(self.folder), ["config.json"])
        self.assertTrue(os.path.isdir(self.path))


class V014FaultyUser32(FakeUser32):
    """FakeUser32 with injectable exceptions for click / clipboard / power recovery tests."""

    def __init__(self):
        super().__init__()
        self.open_fail_times = 0
        self.open_raise = False
        self.close_raise = False
        self.get_raise = False
        self.empty_raise = False
        self.set_raise = False
        self.lock_result = True
        self.lock_raise = False
        self.smt_result = 1
        self.smt_raise = False
        self.open_depth = 0
        self.max_open_depth = 0

    def OpenClipboard(self, hwnd):
        self.calls.append(("open",))
        if self.open_raise:
            raise OSError("OpenClipboard raised")
        if self.open_fail_times > 0:
            self.open_fail_times -= 1
            return False
        self.open_depth += 1
        self.max_open_depth = max(self.max_open_depth, self.open_depth)
        return True

    def CloseClipboard(self):
        self.calls.append(("close",))
        self.open_depth = max(0, self.open_depth - 1)
        if self.close_raise:
            raise OSError("CloseClipboard raised")
        return True

    def EmptyClipboard(self):
        self.calls.append(("empty",))
        if self.empty_raise:
            raise OSError("EmptyClipboard raised")
        self.clipboard = None
        return self.empty_ok

    def SetClipboardData(self, fmt, handle):
        self.calls.append(("set", fmt, handle))
        if self.set_raise:
            raise OSError("SetClipboardData raised")
        if not self.set_ok:
            return 0
        self.clipboard = handle
        return handle

    def GetClipboardData(self, fmt):
        self.calls.append(("get", fmt))
        if self.get_raise:
            raise OSError("GetClipboardData raised")
        return self.clipboard or 0

    def SendMessageTimeoutW(self, *args):
        self.calls.append(("smt",) + args)
        if self.smt_raise:
            raise OSError("SendMessageTimeoutW raised")
        return self.smt_result

    def LockWorkStation(self):
        self.calls.append(("lock",))
        if self.lock_raise:
            raise OSError("LockWorkStation raised")
        return self.lock_result


class V014FaultyKernel32(FakeKernel32):
    def __init__(self):
        super().__init__()
        self.lock_raise = False
        self.unlock_raise = False
        self.free_raise = False

    def GlobalLock(self, handle):
        if self.lock_raise:
            raise OSError("GlobalLock raised")
        return super().GlobalLock(handle)

    def GlobalUnlock(self, handle):
        if self.unlock_raise:
            raise OSError("GlobalUnlock raised")
        return 1

    def GlobalFree(self, handle):
        if self.free_raise:
            raise OSError("GlobalFree raised")
        return super().GlobalFree(handle)


class V014FaultyPowrprof(FakePowrprof):
    def __init__(self):
        super().__init__()
        self.result = 1
        self.raise_error = False

    def SetSuspendState(self, hibernate, force, disable_wake):
        self.calls.append((hibernate, force, disable_wake))
        if self.raise_error:
            raise OSError("SetSuspendState raised")
        return self.result


class V014RaisingSendUser32(FakeUser32):
    """FakeUser32 whose SendInput records the event and then raises OSError on chosen calls."""

    def __init__(self, raise_at=()):
        super().__init__()
        self.raise_at = set(raise_at)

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
        self.send_count += 1
        if self.send_count in self.raise_at:
            raise OSError("SendInput raised")
        return n


class V014Win32RecoveryTests(unittest.TestCase):
    """v0.1.4: click button-up recovery, serialized clipboard access, power exception mapping."""

    def setUp(self):
        self._saved = (win._user32, win._kernel32, win._powrprof, win.time)
        self.u = V014FaultyUser32()
        self.k = V014FaultyKernel32()
        self.p = V014FaultyPowrprof()
        win._user32, win._kernel32, win._powrprof = self.u, self.k, self.p
        win.time = types.SimpleNamespace(sleep=lambda _s: None)
        self.backend = win.WindowsBackend()

    def tearDown(self):
        win._user32, win._kernel32, win._powrprof, win.time = self._saved

    def _mouse_events(self, u):
        out = []
        for call in u.calls:
            if call[0] == "send":
                for ev in call[3]:
                    if ev[0] == "mouse":
                        out.append(ev)
        return out

    def test_click_short_button_up_still_releases_the_button(self):
        self.u.fail_once_at = 2  # the button-up of the first click comes back short
        with self.assertRaises(core.BackendError):
            self.backend.click("left", 1)
        mice = self._mouse_events(self.u)
        self.assertGreaterEqual(len(mice), 3, mice)
        self.assertEqual(mice[0][1], win.MOUSE_LEFT_DOWN)
        self.assertEqual(mice[-1][1], win.MOUSE_LEFT_UP, "the failed click left the button down")

    def test_click_oserror_on_button_up_retries_up_and_propagates(self):
        u = V014RaisingSendUser32(raise_at=(2,))
        win._user32 = u
        backend = win.WindowsBackend()
        with self.assertRaises(OSError):
            backend.click("right", 1)
        mice = self._mouse_events(u)
        self.assertEqual(u.send_count, 3, u.calls)
        self.assertEqual(mice[0][1], win.MOUSE_RIGHT_DOWN)
        self.assertEqual(mice[-1][1], win.MOUSE_RIGHT_UP)

    def test_click_failed_button_down_sends_no_button_up(self):
        u = V014RaisingSendUser32(raise_at=(1,))
        win._user32 = u
        backend = win.WindowsBackend()
        with self.assertRaises(OSError):
            backend.click("left", 1)
        self.assertEqual(u.send_count, 1)
        self.assertEqual(len(self._mouse_events(u)), 1)

    def test_clipboard_open_retries_after_failures_and_exceptions(self):
        self.u.open_fail_times = 3
        self.backend.clipboard_set("hi")
        opens_before = [c for c in self.u.calls if c[0] == "open"]
        self.assertEqual(len(opens_before), 4)
        self.assertEqual(self.backend.clipboard_get(), "hi")
        self.assertEqual(self.u.open_depth, 0)

        self.u.open_raise = True
        freed_before = len(self.k.freed)
        with self.assertRaises(core.BackendError) as ctx:
            self.backend.clipboard_set("text")
        self.assertIn("OpenClipboard failed", str(ctx.exception))
        self.assertEqual(len(self.k.freed), freed_before + 1, "the GlobalAlloc handle leaked")
        self.assertEqual(self.u.open_depth, 0)
        with self.assertRaises(core.BackendError):
            self.backend.clipboard_get()

    def test_clipboard_close_exception_never_masks_the_result(self):
        self.u.close_raise = True
        self.backend.clipboard_set("text")
        self.assertEqual(self.backend.clipboard_get(), "text")
        self.assertEqual(self.u.open_depth, 0)
        self.u.empty_ok = False
        freed_before = len(self.k.freed)
        with self.assertRaises(core.BackendError) as ctx:
            self.backend.clipboard_set("text")
        self.assertIn("EmptyClipboard failed", str(ctx.exception))
        self.assertEqual(len(self.k.freed), freed_before + 1)
        self.assertEqual(self.u.open_depth, 0)

    def test_clipboard_get_errors_close_the_clipboard(self):
        self.backend.clipboard_set("hello")
        self.u.get_raise = True
        with self.assertRaises(core.BackendError) as ctx:
            self.backend.clipboard_get()
        self.assertIn("GetClipboardData failed", str(ctx.exception))
        self.assertEqual(self.u.calls[-1], ("close",))
        self.assertEqual(self.u.open_depth, 0)

        self.u.get_raise = False
        self.k.lock_raise = True
        with self.assertRaises(core.BackendError) as ctx:
            self.backend.clipboard_get()
        self.assertIn("GlobalLock failed", str(ctx.exception))
        self.assertEqual(self.u.calls[-1], ("close",))
        self.assertEqual(self.u.open_depth, 0)

        self.k.lock_raise = False
        self.k.unlock_raise = True
        self.assertEqual(self.backend.clipboard_get(), "hello")
        self.assertEqual(self.u.calls[-1], ("close",))
        self.assertEqual(self.u.open_depth, 0)

    def test_clipboard_write_exceptions_map_to_backend_error_and_free(self):
        self.u.empty_raise = True
        freed_before = len(self.k.freed)
        with self.assertRaises(core.BackendError):
            self.backend.clipboard_set("x")
        self.assertEqual(len(self.k.freed), freed_before + 1)
        self.assertEqual(self.u.calls[-1], ("close",))

        self.u.empty_raise = False
        self.u.empty_ok = True
        self.u.set_raise = True
        with self.assertRaises(core.BackendError):
            self.backend.clipboard_set("x")
        self.assertEqual(len(self.k.freed), freed_before + 2)
        self.assertEqual(self.u.calls[-1], ("close",))

        # A GlobalFree that raises must not hide the real BackendError.
        self.u.set_raise = False
        self.u.set_ok = False
        self.k.free_raise = True
        with self.assertRaises(core.BackendError) as ctx:
            self.backend.clipboard_set("x")
        self.assertIn("SetClipboardData failed", str(ctx.exception))

    def test_clipboard_access_is_serialized_across_threads(self):
        errors = []

        def worker(i):
            try:
                for j in range(4):
                    self.backend.clipboard_set("t%d-%d" % (i, j))
                    self.backend.clipboard_get()
            except Exception as exc:  # pragma: no cover - the assertion below reports it
                errors.append(exc)

        threads = [threading.Thread(target=worker, args=(i,)) for i in range(6)]
        for t in threads:
            t.start()
        for t in threads:
            t.join()
        self.assertEqual(errors, [])
        self.assertEqual(self.u.max_open_depth, 1, "two threads held the clipboard open at once")
        self.assertEqual(self.u.open_depth, 0)

    def test_power_errors_become_backend_error_and_recover(self):
        self.u.lock_result = False
        with self.assertRaises(core.BackendError):
            self.backend.power("lock")
        self.u.lock_result = True
        self.u.lock_raise = True
        with self.assertRaises(core.BackendError) as ctx:
            self.backend.power("lock")
        self.assertIn("LockWorkStation failed", str(ctx.exception))
        self.u.lock_raise = False
        self.backend.power("lock")

        self.u.smt_result = 0
        with self.assertRaises(core.BackendError) as ctx:
            self.backend.power("screen_off")
        self.assertIn("screen_off failed", str(ctx.exception))
        self.u.smt_result = 1
        self.u.smt_raise = True
        with self.assertRaises(core.BackendError):
            self.backend.power("screen_off")
        self.u.smt_raise = False
        self.backend.power("screen_off")

        self.p.result = 0
        with self.assertRaises(core.BackendError) as ctx:
            self.backend.power("sleep")
        self.assertIn("SetSuspendState failed", str(ctx.exception))
        self.p.result = 1
        self.p.raise_error = True
        with self.assertRaises(core.BackendError):
            self.backend.power("sleep")
        self.p.raise_error = False
        self.backend.power("sleep")

        saved_popen = win.subprocess.Popen

        def boom(*args, **kwargs):
            raise OSError("shutdown tool missing")

        win.subprocess.Popen = boom
        try:
            for action in ("restart", "shutdown"):
                with self.assertRaises(core.BackendError) as ctx:
                    self.backend.power(action)
                self.assertIn("could not run shutdown", str(ctx.exception))
        finally:
            win.subprocess.Popen = saved_popen

        # The API answers 500 backend_error (not server_error), and the next request succeeds.
        self.u.lock_raise = True
        code, obj = core.dispatch(
            self.backend, "POST", "/api/power", {core.TOKEN_HEADER: TOKEN},
            json.dumps({"action": "lock"}), TOKEN)
        self.assertEqual(code, 500)
        self.assertEqual(obj["error"], "backend_error")
        self.u.lock_raise = False
        code, obj = core.dispatch(
            self.backend, "POST", "/api/power", {core.TOKEN_HEADER: TOKEN},
            json.dumps({"action": "lock"}), TOKEN)
        self.assertEqual(code, 200)
        self.assertTrue(obj["ok"])


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V014PwaTests(unittest.TestCase):
    """v0.1.4: copy ✓ feedback, frozen ping/move loop recovery on resume, modifier sweep retry."""

    def _conn(self, **overrides):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        conn.update(overrides)
        return conn

    def _record_fetch(self, box, freeze_path=None):
        box.ctx.eval(
            "var __calls = []; var __freeze = %s;"
            "fetch = function(path, opts){"
            "  __calls.push({path: path, body: (opts && opts.body) ? String(opts.body) : null});"
            "  if (__freeze && __freeze === path) return new Promise(function(){});"
            "  return Promise.resolve({ ok:true, status:200,"
            "    json:function(){ return Promise.resolve({ok:true, name:'HOME-PC', serverVersion:'1.0.0'}); } });"
            "};" % json.dumps(freeze_path)
        )

    def _calls(self, box, path=None):
        calls = json.loads(box.ctx.eval("JSON.stringify(__calls)"))
        return [c for c in calls if path is None or c["path"] == path]

    def _touch(self, box, kind, x, y, touches=None):
        pts = touches if touches is not None else [{"clientX": x, "clientY": y}]
        box.ctx.eval(
            "__listeners['pad:%s'][0]({preventDefault: function(){}, touches: %s});"
            % (kind, json.dumps(pts))
        )

    def test_copy_buttons_flip_to_copied_label(self):
        box = PwaSandbox(self._conn())
        box.drain()
        box.ctx.eval(
            "__els['connDiagCopy'].textContent = '연결 진단 복사';"
            "__els['connCopyCmd'].textContent = 'PC 서버 실행 명령 복사';"
        )
        box.enable_clipboard()
        box.ctx.eval(
            "var __timers = [];"
            "setTimeout = function(fn, ms){ __timers.push({fn: fn, ms: ms}); return __timers.length; };"
            "clearTimeout = function(){};"
        )
        box.click("connDiagCopy:click")
        self.assertTrue(box.copied().startswith("PadRemote 연결 진단"))
        self.assertEqual(box.el("connDiagCopy")["text"], "✓ 복사됨")
        self.assertTrue(box.ctx.eval("!!__els['connDiagCopy'].disabled"))
        delays = json.loads(box.ctx.eval("JSON.stringify(__timers.map(function(t){ return t.ms; }))"))
        self.assertIn(1800, delays)
        box.ctx.eval("__timers[__timers.length - 1].fn();")
        self.assertEqual(box.el("connDiagCopy")["text"], "연결 진단 복사")
        self.assertFalse(box.ctx.eval("!!__els['connDiagCopy'].disabled"))
        # The PC server command copy button gives the same feedback and toast.
        box.click("connCopyCmd:click")
        self.assertIn("명령을 복사했어요: py -3 padremote_server.py --port", box.el("toast")["text"])
        self.assertEqual(box.el("connCopyCmd")["text"], "✓ 복사됨")
        # A failed copy never claims success: the button keeps its label, failure is toasted.
        box2 = PwaSandbox(self._conn())
        box2.drain()
        box2.ctx.eval("__els['connDiagCopy'].textContent = '연결 진단 복사';")
        box2.ctx.eval(
            "window.isSecureContext = true;"
            "navigator.clipboard = { writeText: function(){ return Promise.reject(new Error('denied')); } };"
        )
        box2.click("connDiagCopy:click")
        self.assertEqual(box2.el("connDiagCopy")["text"], "연결 진단 복사")
        self.assertEqual(box2.el("toast")["text"], "복사하지 못했어요.")

    def test_hidden_resume_ping_not_blocked_by_frozen_ping(self):
        box = PwaSandbox(self._conn())
        box.drain()
        self._record_fetch(box, freeze_path="/api/status")
        # A ping starts and its fetch never settles (frozen in the background).
        box.ctx.eval("__docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/status")), 1)
        # Hide (invalidates the frozen ping), then resume with a working network.
        box.ctx.eval("__docHidden = true; __listeners['document:visibilitychange'][0]();")
        box.ctx.eval("__freeze = null; __docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/status")), 2,
                         "the resume ping did not start (pingBusy stuck from the frozen ping)")
        self.assertTrue(box.stored("conn")["connected"])
        self.assertIn("PC: HOME-PC", box.el("padBadgeSub")["text"])

    def test_hidden_resume_move_loop_not_blocked_by_frozen_move(self):
        box = PwaSandbox(self._conn())
        box.drain()
        self._record_fetch(box, freeze_path="/api/mouse/move")
        self._touch(box, "touchstart", 100, 100)
        self._touch(box, "touchmove", 110, 100)
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/mouse/move")), 1)
        # Hidden drops the in-flight loop; after resume a new drag sends moves again.
        box.ctx.eval("__docHidden = true; __listeners['document:visibilitychange'][0]();")
        box.ctx.eval("__freeze = null; __docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        self._touch(box, "touchstart", 120, 100)
        self._touch(box, "touchmove", 130, 100)
        box.drain()
        self.assertEqual(len(self._calls(box, "/api/mouse/move")), 2,
                         "a move frozen in the background kept moveBusy true after resume")

    def test_modifier_sweep_retry_source_invariants(self):
        js = server_static("app.js")
        self.assertIn("var modsSweepPending = false;", js)
        self.assertIn("function sendModSweep(silent)", js)
        self.assertIn("if (sweep) sendModSweep(true);", js)
        self.assertNotIn('if (sweep && connStatus() === "on")', js)
        self.assertIn('if (modsSweepPending && path !== "/api/key") sendModSweep(true);', js)
        self.assertIn("if (gen !== pingSeq) return;", js)
        self.assertIn("pingSeq++;", js)
        self.assertIn("moveGen++;", js)
        self.assertIn("scrollGen++;", js)
        self.assertIn("if (gen !== moveGen) return;", js)
        self.assertIn("if (gen !== scrollGen) return;", js)
        self.assertIn("renderConnUI();\n      }", js)


if __name__ == "__main__":
    unittest.main()


# ------------------------------------------------------------------ v1.0.0 regression tests


class V015HttpTests(unittest.TestCase):
    """v1.0.0: pipelined request deadline, cap slot bookkeeping, log-line and framing guards."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _req(self, port=None, path="/api/status", close=False):
        return (
            "GET %s HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\n%s\r\n"
            % (path, port or self.port, TOKEN, "Connection: close\r\n" if close else "")
        ).encode("ascii")

    def test_reader_clock_starts_at_request_begin_for_buffered_pipelined_bytes(self):
        class Conn:
            def __init__(self):
                self.timeouts = []

            def settimeout(self, t):
                self.timeouts.append(t)

        r = server._RequestDeadlineReader(Conn(), 5.0, 30.0)
        r.end_request()
        self.assertEqual(r._conn.timeouts[-1], 30.0)
        r.begin_request()
        self.assertIsNone(r._deadline, "an empty keep-alive wait must not start the request clock")
        r.end_request()
        # A pipelined request whose first byte was already pulled into the buffer.
        r._buf.extend(b"G")
        before = time.monotonic()
        r.begin_request()
        self.assertIsNotNone(r._deadline)
        self.assertGreaterEqual(r._deadline - before, 4.9)
        self.assertLessEqual(r._deadline - before, 5.2)
        self.assertEqual(r._conn.timeouts[-1], 5.0)
        r.end_request()

    def test_pipelined_request_with_buffered_first_byte_closes_at_deadline(self):
        # One complete request + 1 byte of the next in one write: the buffered byte starts the
        # second request's 5 s clock at request begin. Before v1.0.0 it waited the 30 s idle
        # timeout because the deadline only started after the next recv returned.
        s = socket.create_connection(("127.0.0.1", self.port), timeout=8.0)
        try:
            s.sendall(self._req() + b"G")
            first = b""
            while b"\r\n\r\n" not in first:
                first += s.recv(65536)
            head, rest = first.split(b"\r\n\r\n", 1)
            m = re.search(rb"(?i)content-length:\s*(\d+)", head)
            need = int(m.group(1)) if m else 0
            while len(rest) < need:
                rest += s.recv(65536)
            self.assertIn(b"HTTP/1.1 200", head)
            self.assertIn(b'"serverVersion": "1.0.0"', rest[:need])
            t1 = time.monotonic()
            closed = False
            s.settimeout(0.5)
            while time.monotonic() - t1 < 7.0:
                try:
                    if s.recv(1024) == b"":
                        closed = True
                        break
                except socket.timeout:
                    continue
            self.assertTrue(closed, "the half-sent pipelined request was not closed at the 5 s deadline")
            self.assertLess(time.monotonic() - t1, 6.5)
        finally:
            s.close()

    def test_thread_start_failure_does_not_release_another_connection_slot(self):
        srv = server.make_server("127.0.0.1", 0, TOKEN, FakeBackend())
        srv.port = srv.server_address[1]
        srv.max_connections = 2
        srv.handle_error = lambda *a: None
        thread = threading.Thread(target=srv.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
        thread.start()
        base_start = threading.Thread.start
        fail = {"on": False}

        def fake_start(self_t):
            if fail["on"]:
                raise RuntimeError("can't start new thread")
            return base_start(self_t)

        idle = None
        failing = None
        try:
            idle = socket.create_connection(("127.0.0.1", srv.port), timeout=3)
            deadline = time.monotonic() + 3.0
            while time.monotonic() < deadline and srv._active_connections < 1:
                time.sleep(0.02)
            self.assertEqual(srv._active_connections, 1)
            threading.Thread.start = fake_start
            fail["on"] = True
            failing = socket.create_connection(("127.0.0.1", srv.port), timeout=3)
            failing.settimeout(0.5)
            # The failed connection is closed by shutdown_request; wait for that to happen.
            deadline = time.monotonic() + 3.0
            while time.monotonic() < deadline:
                try:
                    if failing.recv(1024) == b"":
                        break
                except socket.timeout:
                    continue
            fail["on"] = False
            threading.Thread.start = base_start
            time.sleep(0.15)
            self.assertEqual(srv._active_connections, 1,
                             "a thread start failure double-decremented the connection count")
            self.assertEqual(srv.busy_rejections, 0)
            # The second slot is still usable: cap 2 with 1 active accepts a real request.
            second = socket.create_connection(("127.0.0.1", srv.port), timeout=3)
            try:
                second.sendall(self._req(port=srv.port, close=True))
                raw = b""
                while True:
                    chunk = second.recv(65536)
                    if not chunk:
                        break
                    raw += chunk
            finally:
                second.close()
            self.assertIn(b"HTTP/1.1 200", raw)
            self.assertEqual(srv.busy_rejections, 0)
        finally:
            fail["on"] = False
            threading.Thread.start = base_start
            for s in (idle, failing):
                if s is not None:
                    try:
                        s.close()
                    except OSError:
                        pass
            srv.shutdown()
            srv.server_close()

    def test_long_url_header_and_non_utf8_requests_stay_contained(self):
        def raw(payload):
            s = socket.create_connection(("127.0.0.1", self.port), timeout=3.0)
            try:
                s.sendall(payload)
                out = b""
                while True:
                    d = s.recv(65536)
                    if not d:
                        break
                    out += d
                return out
            finally:
                s.close()

        long_url = raw(b"GET /" + b"a" * 70000 + b" HTTP/1.1\r\nHost: 127.0.0.1:%d\r\n\r\n" % self.port)
        self.assertTrue(long_url.startswith(b"HTTP/1.1 414 Request-URI Too Long"), long_url[:60])
        self.assertIn(b"Connection: close", long_url)
        long_hdr = raw(b"GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-Big: " % self.port
                       + b"a" * 70000 + b"\r\n\r\n")
        self.assertTrue(long_hdr.startswith(b"HTTP/1.1 431"), long_hdr[:60])
        self.assertIn(b"Connection: close", long_hdr)
        bad_path = raw(b"GET /\xff\xfe HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nConnection: close\r\n\r\n" % self.port)
        self.assertIn(b"HTTP/1.1 404", bad_path)
        bad_method = raw(b"G\xffT /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nConnection: close\r\n\r\n" % self.port)
        self.assertTrue(bad_method.startswith(b"HTTP/1.1 501") or bad_method.startswith(b"HTTP/1.1 400"),
                        bad_method[:60])
        ok = raw(("GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nX-PadRemote-Token: %s\r\nX-Junk: "
                  % (self.port, TOKEN)).encode("ascii") + b"\xff\xfe\r\nConnection: close\r\n\r\n")
        self.assertIn(b"HTTP/1.1 200", ok)
        self.assertIn(b'"serverVersion": "1.0.0"', ok)
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request("GET", "/api/status", headers={core.TOKEN_HEADER: TOKEN})
            res = conn.getresponse()
            res.read()
            self.assertEqual(res.status, 200)
        finally:
            conn.close()

    def test_sanitize_log_path_flattens_unicode_line_separators(self):
        self.assertEqual(server.sanitize_log_path("a\u2028b"), "a?b")
        self.assertEqual(server.sanitize_log_path("a\u2029b"), "a?b")
        self.assertEqual(server.sanitize_log_path("/api/\r\nstatus"), "/api/?\nstatus".replace("\n", "?"))
        self.assertNotIn("\u2028", server.sanitize_log_path("x\u2028y"))


class V015Win32Tests(unittest.TestCase):
    """v1.0.0: Win32 cleanup helpers never abort the unwind; clipboard_set error mapping."""

    def test_cleanup_helpers_swallow_baseexception(self):
        b = win.WindowsBackend()
        seen = []

        def key_boom(vk, up=False):
            seen.append(("key", vk))
            raise KeyboardInterrupt()

        def mouse_boom(flag):
            seen.append(("mouse", flag))
            raise KeyboardInterrupt()

        b._vk = key_boom
        b._mouse = mouse_boom
        b._try_keyup(0x10)  # must not raise
        b._try_mouse_up(win.MOUSE_LEFT_UP)
        self.assertEqual(seen, [("key", 0x10), ("mouse", win.MOUSE_LEFT_UP)])

    def test_clipboard_set_alloc_and_lock_errors_map_to_backend_error(self):
        saved = (win._kernel32, win._user32)

        class AllocBoom:
            def GlobalAlloc(self, *a):
                raise OSError("alloc boom")

        try:
            win._user32 = object()
            win._kernel32 = AllocBoom()
            with self.assertRaises(core.BackendError) as ctx:
                win.WindowsBackend().clipboard_set("x")
            self.assertIn("GlobalAlloc failed", str(ctx.exception))

            freed = []

            class LockBoom:
                def GlobalAlloc(self, *a):
                    return 123

                def GlobalLock(self, h):
                    raise OSError("lock boom")

                def GlobalFree(self, h):
                    freed.append(h)

            win._kernel32 = LockBoom()
            with self.assertRaises(core.BackendError) as ctx2:
                win.WindowsBackend().clipboard_set("x")
            self.assertIn("GlobalLock failed", str(ctx2.exception))
            self.assertEqual(freed, [123], "the allocated HGLOBAL was not freed after GlobalLock raised")
        finally:
            win._kernel32, win._user32 = saved


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V015PwaTests(unittest.TestCase):
    """v1.0.0: surrogate-safe PWA cuts, copy feedback restore on hide, backup last-export line."""

    def _conn(self, **overrides):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        conn.update(overrides)
        return conn

    def test_diagnostics_and_backup_cuts_keep_emoji_pairs_whole(self):
        emoji = "\U0001F600"
        box = PwaSandbox(self._conn(pcName="Q" * 63 + emoji))
        box.drain()
        box.ctx.eval("__els['connDiagCopy'].textContent = '연결 진단 복사';")
        box.enable_clipboard()
        box.click("connDiagCopy:click")
        copied = box.copied()
        self.assertIn("PC: " + "Q" * 63 + " (", copied)
        self.assertNotIn("\ud83d", copied, "a lone high surrogate leaked into the copied diagnostics")
        self.assertNotIn(emoji, copied)
        # Backup export label (40 units) drops the emoji that does not fit instead of half-writing it.
        box2 = PwaSandbox(self._conn(pcName="Q" * 39 + emoji))
        box2.drain()
        blob = box2.export_backup()
        label = blob["profiles"][0]["label"]
        self.assertEqual(label, "Q" * 39)
        self.assertNotIn("\ud83d", label)
        # Imported URL chip label (24 units) and connLast / history text keep pairs whole.
        doc = {
            "app": "PadRemote", "version": 1, "profiles": [],
            "urlChips": [{"label": "B" * 23 + emoji, "url": "https://example.com/"}],
            "keyChips": [], "settings": {},
        }
        box2.import_backup(json.dumps(doc))
        chips = box2.stored("urlChips")
        self.assertEqual(chips[0]["label"], "B" * 23)
        self.assertNotIn("\ud83d", box2.stored("urlChips").__repr__())
        # Diagnostics with an emoji exactly at the 64-unit boundary is dropped whole too.
        box3 = PwaSandbox(self._conn(pcName=emoji + "G" * 63))
        box3.drain()
        box3.ctx.eval("__els['connDiagCopy'].textContent = '연결 진단 복사';")
        box3.enable_clipboard()
        box3.click("connDiagCopy:click")
        copied3 = box3.copied()
        self.assertIn("PC: " + emoji + "G" * 62 + " (", copied3)
        self.assertNotIn("\ud83d" + " ", copied3)

    def test_copy_feedback_restored_when_tab_hidden_or_page_hidden(self):
        box = PwaSandbox(self._conn())
        box.drain()
        box.ctx.eval("__els['connDiagCopy'].textContent = '연결 진단 복사';")
        box.enable_clipboard()
        box.ctx.eval(
            "var __timers = [];"
            "setTimeout = function(fn, ms){ __timers.push(fn); return __timers.length; };"
            "clearTimeout = function(){};"
        )
        box.click("connDiagCopy:click")
        self.assertEqual(box.el("connDiagCopy")["text"], "✓ 복사됨")
        self.assertTrue(box.ctx.eval("!!__els['connDiagCopy'].disabled"))
        # Hiding the tab restores the button at once (the timer never fires while frozen).
        box.ctx.eval("__docHidden = true; __listeners['document:visibilitychange'][0]();")
        self.assertEqual(box.el("connDiagCopy")["text"], "연결 진단 복사")
        self.assertFalse(box.ctx.eval("!!__els['connDiagCopy'].disabled"))
        box.ctx.eval("__docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        # Pressing again after a restore captures the real label, never "✓ 복사됨".
        box.click("connDiagCopy:click")
        self.assertEqual(box.el("connDiagCopy")["text"], "✓ 복사됨")
        box.ctx.eval("__timers[__timers.length - 1]();")
        self.assertEqual(box.el("connDiagCopy")["text"], "연결 진단 복사")
        self.assertFalse(box.ctx.eval("!!__els['connDiagCopy'].disabled"))
        # pagehide restores it as well.
        box.click("connDiagCopy:click")
        self.assertEqual(box.el("connDiagCopy")["text"], "✓ 복사됨")
        box.ctx.eval("__listeners['window:pagehide'][0]();")
        self.assertEqual(box.el("connDiagCopy")["text"], "연결 진단 복사")
        self.assertFalse(box.ctx.eval("!!__els['connDiagCopy'].disabled"))

    def test_backup_card_shows_last_export_time_and_saved_pc_count(self):
        box = PwaSandbox(self._conn())
        box.drain()
        before = box.el("backupLast")["text"]
        self.assertIn("마지막 JSON 백업: 아직 없음", before)
        self.assertIn("저장된 PC 1대", before)
        box.export_backup()
        after = box.el("backupLast")["text"]
        self.assertIn("마지막 JSON 백업: ", after)
        self.assertNotIn("아직 없음", after)
        self.assertIn("저장된 PC 1대", after)
        stored = box.stored("lastBackupAt")
        self.assertGreater(stored, 0)
        # The stored time is read back on the next load.
        box2 = PwaSandbox(self._conn(), store={"lastBackupAt": stored})
        box2.drain()
        again = box2.el("backupLast")["text"]
        self.assertIn("마지막 JSON 백업: ", again)
        self.assertNotIn("아직 없음", again)
        # No host configured: 0 saved PCs.
        box3 = PwaSandbox(self._conn(host="", connected=False), store={"lastBackupAt": stored})
        box3.drain()
        self.assertIn("저장된 PC 0대", box3.el("backupLast")["text"])


class V015DocsTests(unittest.TestCase):
    """v1.0.0 release metadata and PWA static invariants."""

    def test_release_metadata_and_version_constants(self):
        self.assertEqual(core.VERSION, "1.0.0")
        app = server_static("app.js")
        sw = server_static("sw.js")
        setup = server_static("setup.js")
        html = server_static("index.html")
        self.assertIn('var APP_VERSION = "1.0.0";', app)
        self.assertIn('var COPY_FEEDBACK_MS = 1800;', app)
        self.assertIn("const CACHE = \"padremote-v1.0.0\";", sw)
        self.assertNotIn("padremote-v0.1.39", sw)
        self.assertIn("id=\"backupLast\"", html)
        self.assertIn("function restoreAllCopyFeedback()", app)
        self.assertIn("function cutUnits(s, max)", app)
        self.assertIn("visibilitychange", setup)
        self.assertIn("pagehide", setup)
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        for name in ("CHANGELOG.md", "README.md", "docs/README.en.md", "docs/README.zh-CN.md",
                     "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("1.0.0", text, name)
        with open(os.path.join(root, "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            self.assertIn("v1.0.0 additions", f.read())


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V016PwaTests(unittest.TestCase):
    """v1.0.0: backup card change hint (지금과 같음 / 이후 변경됨) on the PWA."""

    def _conn(self, **overrides):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        conn.update(overrides)
        return conn

    def test_backup_hint_same_then_changed(self):
        box = PwaSandbox(self._conn())
        box.drain()
        before = box.el("backupLast")["text"]
        self.assertIn("아직 없음", before)
        self.assertNotIn("지금과 같음", before)
        box.export_backup()
        after = box.el("backupLast")["text"]
        self.assertIn("지금과 같음", after)
        self.assertNotIn("이후 변경됨", after)
        sig = box.stored("lastBackupSig")
        self.assertTrue(isinstance(sig, str) and sig.startswith("P|"), sig)
        stored_at = box.stored("lastBackupAt")

        # Changing a trackpad toggle flips the hint to 이후 변경됨.
        box.ctx.eval("__els['setTapClick'].checked = false; __listeners['setTapClick:change'][0]();")
        box.drain()
        self.assertIn("이후 변경됨", box.el("backupLast")["text"])

        # A reload with the stored fingerprint says 지금과 같음 again (same setup).
        box2 = PwaSandbox(self._conn(), store={"lastBackupAt": stored_at, "lastBackupSig": sig})
        box2.drain()
        self.assertIn("지금과 같음", box2.el("backupLast")["text"])

        # Changing only the pairing token is not a backup change (tokens are not written by default).
        box3 = PwaSandbox(self._conn(token="another-token-0987654321"),
                          store={"lastBackupAt": stored_at, "lastBackupSig": sig})
        box3.drain()
        self.assertIn("지금과 같음", box3.el("backupLast")["text"])

        # A stored fingerprint without an export time never adds a hint.
        box4 = PwaSandbox(self._conn(), store={"lastBackupSig": sig})
        box4.drain()
        self.assertNotIn("지금과 같음", box4.el("backupLast")["text"])
        self.assertNotIn("이후 변경됨", box4.el("backupLast")["text"])

        # Pre-1.0.0 install (export time only, no fingerprint): line shown without a hint.
        box5 = PwaSandbox(self._conn(), store={"lastBackupAt": stored_at})
        box5.drain()
        old_line = box5.el("backupLast")["text"]
        self.assertIn("마지막 JSON 백업: ", old_line)
        self.assertNotIn("지금과 같음", old_line)
        self.assertNotIn("이후 변경됨", old_line)

        # Adding a URL chip flips to 이후 변경됨; importing the exported content back returns to 지금과 같음.
        box6 = PwaSandbox(self._conn(), store={"lastBackupAt": stored_at, "lastBackupSig": sig})
        box6.drain()
        box6.ctx.eval("window.prompt = function(){ return 'YouTube'; };")
        box6.ctx.eval("document.getElementById('clipInput').value = 'https://youtube.com';")
        box6.click("urlChipAdd:click")
        self.assertEqual(len(box6.stored("urlChips")), 1)
        self.assertIn("이후 변경됨", box6.el("backupLast")["text"])
        empty_doc = json.dumps({
            "app": "PadRemote", "version": 1,
            "profiles": [{"id": "current", "label": "HOME-PC", "host": "192.168.0.12", "port": 8765,
                          "token": "", "mac": ""}],
            "urlChips": [], "keyChips": [], "settings": {},
        })
        box6.import_backup(empty_doc)
        self.assertIn("지금과 같음", box6.el("backupLast")["text"])

        # Exporting again stores the new fingerprint (with the chip), so the card says 지금과 같음.
        box6.ctx.eval("document.getElementById('clipInput').value = 'https://youtube.com';")
        box6.click("urlChipAdd:click")
        self.assertIn("이후 변경됨", box6.el("backupLast")["text"])
        box6.export_backup()
        self.assertIn("지금과 같음", box6.el("backupLast")["text"])
        self.assertNotEqual(box6.stored("lastBackupSig"), sig)


class V016HttpTests(unittest.TestCase):
    """v1.0.0: re-check of the server framing / Host / Origin / log guards over real HTTP."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _raw(self, payload, timeout=5.0):
        s = socket.create_connection(("127.0.0.1", self.port), timeout=timeout)
        try:
            s.sendall(payload)
            chunks = []
            s.settimeout(timeout)
            while True:
                try:
                    data = s.recv(65536)
                except socket.timeout:
                    break
                if not data:
                    break
                chunks.append(data)
                joined = b"".join(chunks)
                if b"\r\n\r\n" in joined:
                    head, rest = joined.split(b"\r\n\r\n", 1)
                    m = re.search(rb"(?i)content-length:\s*(\d+)", head)
                    if m and len(rest) >= int(m.group(1)):
                        break
            return b"".join(chunks)
        finally:
            s.close()

    def test_framing_host_origin_guards(self):
        host = "127.0.0.1:%d" % self.port
        te = ("POST /api/status HTTP/1.1\r\nHost: %s\r\nX-PadRemote-Token: %s\r\n"
              "Transfer-Encoding: chunked\r\n\r\n0\r\n\r\n" % (host, TOKEN)).encode("ascii")
        r = self._raw(te)
        self.assertIn(b"HTTP/1.1 400", r)
        self.assertIn(b"Connection: close", r)

        dup_cl = ("POST /api/status HTTP/1.1\r\nHost: %s\r\nX-PadRemote-Token: %s\r\n"
                  "Content-Length: 2\r\nContent-Length: 2\r\n\r\n{}" % (host, TOKEN)).encode("ascii")
        r = self._raw(dup_cl)
        self.assertIn(b"HTTP/1.1 400", r)
        self.assertIn(b"Connection: close", r)

        dup_host = ("GET /api/status HTTP/1.1\r\nHost: %s\r\nHost: %s\r\nX-PadRemote-Token: %s\r\n"
                    "Connection: close\r\n\r\n" % (host, host, TOKEN)).encode("ascii")
        r = self._raw(dup_host)
        self.assertIn(b"HTTP/1.1 403", r)
        self.assertIn(b"forbidden_host", r)

        bad_origin = ("GET /api/status HTTP/1.1\r\nHost: %s\r\nOrigin: http://evil.example\r\n"
                      "X-PadRemote-Token: %s\r\nConnection: close\r\n\r\n" % (host, TOKEN)).encode("ascii")
        r = self._raw(bad_origin)
        self.assertIn(b"HTTP/1.1 403", r)
        self.assertIn(b"forbidden_origin", r)

        cross_site = ("GET /api/status HTTP/1.1\r\nHost: %s\r\nSec-Fetch-Site: cross-site\r\n"
                      "X-PadRemote-Token: %s\r\nConnection: close\r\n\r\n" % (host, TOKEN)).encode("ascii")
        r = self._raw(cross_site)
        self.assertIn(b"HTTP/1.1 403", r)

        get_body = ("GET /api/status HTTP/1.1\r\nHost: %s\r\nX-PadRemote-Token: %s\r\n"
                    "Content-Length: 5\r\n\r\nhello" % (host, TOKEN)).encode("ascii")
        r = self._raw(get_body)
        self.assertIn(b"HTTP/1.1 200", r)
        self.assertIn(b"Connection: close", r)
        self.assertNotIn(b"Access-Control-Allow-Origin", r)

        # A normal request still works after the refused ones (server keeps serving).
        ok = ("GET /api/status HTTP/1.1\r\nHost: %s\r\nX-PadRemote-Token: %s\r\n"
              "Connection: close\r\n\r\n" % (host, TOKEN)).encode("ascii")
        r = self._raw(ok)
        self.assertIn(b"HTTP/1.1 200", r)
        self.assertIn(b'"serverVersion": "1.0.0"', r)

    def test_unicode_line_separators_cannot_split_a_log_line(self):
        self.assertEqual(server.sanitize_log_path("/api/x\u2028fake"), "/api/x?fake")
        self.assertEqual(server.sanitize_log_path("/api/x\u2029fake"), "/api/x?fake")
        self.assertEqual(server.sanitize_log_path("/api/x\r\nfake"), "/api/x??fake")

    def test_config_symlink_is_never_followed(self):
        with tempfile.TemporaryDirectory() as d:
            target = os.path.join(d, "target.txt")
            with open(target, "w", encoding="utf-8") as f:
                f.write('{"token": "0123456789abcdef0123456789abcdef"}')
            link = os.path.join(d, "config.json")
            os.symlink(target, link)
            token = core.load_or_create_token(link)
            self.assertNotEqual(token, "0123456789abcdef0123456789abcdef")
            self.assertFalse(os.path.islink(link))
            with open(target, "r", encoding="utf-8") as f:
                self.assertIn("0123456789abcdef", f.read(), "the link target must be untouched")


class V017HttpTests(unittest.TestCase):
    """v1.0.0: leftover-drain deadline (0.25 s total), non-blocking 503 over the 64 cap, C1 log
    path, config symlink/atomic write, Win32 recovery re-check over the real source."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def test_drain_deadline_is_one_025s_budget_for_a_dribbling_client(self):
        self.assertEqual(server.DRAIN_TIMEOUT_S, 0.25)
        self.assertEqual(server.DRAIN_MAX_BYTES, 64 * 1024)
        host = "127.0.0.1:%d" % self.port
        s = socket.create_connection(("127.0.0.1", self.port), timeout=5.0)
        try:
            head = ("GET /api/status HTTP/1.1\r\nHost: %s\r\nX-PadRemote-Token: %s\r\n"
                    "Content-Length: 200000\r\n\r\n" % (host, TOKEN)).encode("ascii")
            s.sendall(head + b"x")
            t0 = time.monotonic()
            s.settimeout(0.02)
            raw = b""
            eof_at = None
            next_dribble = t0
            while time.monotonic() - t0 < 3.0:
                now = time.monotonic()
                if eof_at is None and now >= next_dribble:
                    try:
                        s.sendall(b"y")
                    except OSError:
                        pass
                    next_dribble = now + 0.05
                try:
                    part = s.recv(65536)
                except socket.timeout:
                    part = None
                except OSError:
                    part = b""
                if part == b"":
                    eof_at = time.monotonic()
                    break
                if part:
                    raw += part
            self.assertIsNotNone(eof_at, "server never closed the connection")
            elapsed = eof_at - t0
            self.assertTrue(raw.startswith(b"HTTP/1.1 200"), raw[:80])
            self.assertIn(b"connection: close", raw.lower())
            self.assertLess(elapsed, 1.0, "the drain kept dribbling for %.2f s (one 0.25 s deadline)" % elapsed)
        finally:
            s.close()

    def test_over_cap_503_is_non_blocking_and_64_by_default(self):
        self.assertEqual(server.MAX_CONCURRENT_CONNECTIONS, 64)
        self.assertEqual(self.srv.max_connections, 64)
        srv = server.make_server("127.0.0.1", 0, TOKEN, FakeBackend())
        srv.port = srv.server_address[1]
        srv.max_connections = 1
        thread = threading.Thread(target=srv.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
        thread.start()
        idle = None
        try:
            idle = socket.create_connection(("127.0.0.1", srv.port), timeout=3)
            deadline = time.monotonic() + 3.0
            while time.monotonic() < deadline and srv._active_connections < 1:
                time.sleep(0.02)
            self.assertEqual(srv._active_connections, 1)
            host = "127.0.0.1:%d" % srv.port
            req = ("GET /api/status HTTP/1.1\r\nHost: %s\r\nX-PadRemote-Token: %s\r\n\r\n" % (host, TOKEN)).encode("ascii")
            t0 = time.monotonic()
            for i in range(5):
                c = socket.create_connection(("127.0.0.1", srv.port), timeout=3)
                try:
                    c.sendall(req)
                    raw = b""
                    while True:
                        data = c.recv(65536)
                        if not data:
                            break
                        raw += data
                finally:
                    c.close()
                self.assertTrue(raw.startswith(b"HTTP/1.1 503"), (i, raw[:80]))
                self.assertIn(b'"error": "server_busy"', raw)
                self.assertIn(b"Connection: close", raw)
                self.assertIn(b"Retry-After: 1", raw)
            elapsed = time.monotonic() - t0
            self.assertLess(elapsed, 1.5, "5 rejections took %.2f s" % elapsed)
            self.assertGreaterEqual(srv.busy_rejections, 5)
        finally:
            if idle is not None:
                try:
                    idle.close()
                except OSError:
                    pass
            srv.shutdown()
            srv.server_close()

    def test_sanitize_log_path_flattens_every_c1_control(self):
        for code in range(0x80, 0xA0):
            ch = chr(code)
            self.assertEqual(server.sanitize_log_path("a" + ch + "b"), "a?b", hex(code))
        self.assertEqual(server.sanitize_log_path("/x\x85fake"), "/x?fake")
        self.assertEqual(server.sanitize_log_path("/x\x9bfake"), "/x?fake")
        self.assertEqual(server.sanitize_log_path("/ok-한글/path"), "/ok-한글/path")
        self.assertEqual(server.sanitize_log_path("\x00\x07\x1b\x7f"), "????")

    def test_status_reports_017_and_framing_still_closes(self):
        host = "127.0.0.1:%d" % self.port
        s = socket.create_connection(("127.0.0.1", self.port), timeout=5.0)
        try:
            s.sendall(("GET /api/status HTTP/1.1\r\nHost: %s\r\nX-PadRemote-Token: %s\r\nConnection: close\r\n\r\n"
                       % (host, TOKEN)).encode("ascii"))
            raw = b""
            s.settimeout(2.0)
            while True:
                part = s.recv(65536)
                if not part:
                    break
                raw += part
        finally:
            s.close()
        self.assertTrue(raw.startswith(b"HTTP/1.1 200"), raw[:80])
        self.assertIn(b'"serverVersion": "1.0.0"', raw)
        self.assertIn(b"Connection: close", raw)

    def test_config_symlink_and_atomic_write_recheck(self):
        with tempfile.TemporaryDirectory() as d:
            target = os.path.join(d, "target.json")
            original = {"token": "0123456789abcdef0123456789abcdef", "version": "0.1.6"}
            with open(target, "w", encoding="utf-8") as f:
                json.dump(original, f)
            link = os.path.join(d, "config.json")
            os.symlink(target, link)
            token = core.load_or_create_token(link)
            self.assertNotEqual(token, original["token"])
            self.assertFalse(os.path.islink(link))
            with open(target, "r", encoding="utf-8") as f:
                self.assertEqual(json.load(f), original)
            with open(link, "r", encoding="utf-8") as f:
                self.assertEqual(json.load(f), {"token": token, "version": "1.0.0"})
            self.assertEqual([n for n in os.listdir(d) if n.endswith(".tmp")], [])
            src = server_core_source()
            self.assertIn("O_EXCL", src)
            self.assertIn("os.replace(tmp, config_path)", src)

    def test_win32_exception_recovery_source_intact(self):
        src = open(os.path.join(SERVER_DIR, "padremote_win.py"), "r", encoding="utf-8").read()
        self.assertGreaterEqual(src.count("except BaseException:"), 3)
        self.assertIn("GlobalAlloc", src)
        self.assertIn("GlobalLock", src)
        self.assertIn("_volume_lock", src)
        self.assertIn("_input_lock", src)
        self.assertIn("release_modifiers", src)


def server_core_source():
    with open(os.path.join(SERVER_DIR, "padremote_core.py"), "r", encoding="utf-8") as f:
        return f.read()


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V017PwaTests(unittest.TestCase):
    """v1.0.0: restore difference summary, backup export stamp bound, C1 cleanup, export escape."""

    def _conn(self, **overrides):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                "pcName": "HOME-PC", "serverVersion": "1.0.0", "serverCompat": "ok"}
        conn.update(overrides)
        return conn

    def _doc(self, **overrides):
        doc = {
            "app": "PadRemote", "schema": "PadRemote.backup.v1", "version": 1,
            "exportedAt": 1798230000000, "includeTokens": False,
            "profiles": [{"id": "current", "label": "HOME-PC", "host": "192.168.0.12", "port": 8765,
                          "token": "", "mac": ""}],
            "urlChips": [{"label": "YouTube", "url": "https://youtube.com/"},
                         {"label": "Naver", "url": "https://naver.com/"}],
            "keyChips": [{"label": "저장", "action": "ctrl_s"}],
            "settings": {"cursorSens": 100, "scrollSens": 100, "tapClick": True,
                         "naturalScroll": True, "haptics": True},
        }
        doc.update(overrides)
        return json.dumps(doc, ensure_ascii=False)

    def test_restore_delta_against_this_device(self):
        store = {"urlChips": [{"label": "GitHub", "url": "https://github.com/"}], "keyChips": []}
        box = PwaSandbox(self._conn(), store=store)
        box.drain()
        box.import_backup(self._doc())
        text = box.el("backupResult")["text"]
        self.assertIn("복원 전 이 기기: PC 1대 · URL 칩 1개 · 단축키 칩 0개", text)
        self.assertIn("달라진 점: URL 칩 1 → 2개 (+1) · 단축키 칩 0 → 1개 (+1)", text)
        self.assertRegex(text, r"이번에 복원한 백업: \d{4}-\d{2}-\d{2} \d{2}:\d{2} · PC 1대 · URL 칩 2개 · 단축키 칩 1개")
        self.assertFalse(box.el("backupResult")["hidden"])

        # Exporting the imported state and importing it back changes nothing.
        box2 = PwaSandbox(self._conn())
        box2.drain()
        box2.import_backup(self._doc())  # define the state
        exported = box2.export_backup()
        box2.import_backup(json.dumps(exported))
        t2 = box2.el("backupResult")["text"]
        self.assertIn("달라진 점: 없음 — 복원 전 이 기기와 내용이 같습니다.", t2)

        # Same counts but a different setting → content changed.
        changed = json.loads(self._doc())
        changed["settings"]["tapClick"] = False
        changed["exportedAt"] = 1798230000000
        box3 = PwaSandbox(self._conn())
        box3.drain()
        box3.import_backup(self._doc())
        box3.import_backup(json.dumps(changed))
        t3 = box3.el("backupResult")["text"]
        self.assertIn("달라진 점: 개수는 같지만 내용이 달라졌습니다", t3)

    def test_restored_backup_stamp_bound(self):
        box = PwaSandbox(self._conn())
        box.drain()
        box.import_backup(self._doc(exportedAt=9999999999999999))
        self.assertNotIn("이번에 복원한 백업", box.el("backupResult")["text"])
        box.import_backup(self._doc(exportedAt=253402250400000))
        self.assertNotIn("이번에 복원한 백업", box.el("backupResult")["text"])
        box.import_backup(self._doc(exportedAt=253402250399999))
        t = box.el("backupResult")["text"]
        self.assertIn("이번에 복원한 백업: ", t)
        self.assertRegex(t, r"이번에 복원한 백업: \d{4}-\d{2}-\d{2} \d{2}:\d{2} · ")

    def test_c1_control_characters_cleaned_and_escaped(self):
        doc = json.loads(self._doc())
        doc["urlChips"] = [
            {"label": "유튜브\u0085", "url": "https://youtube.com/"},
            {"label": "네\u009b이버", "url": "https://naver.com/"},
        ]
        doc["keyChips"] = [{"label": "저장\u007f", "action": "ctrl_s"}]
        box = PwaSandbox(self._conn(pcName="집\u0085PC\u009b"))
        box.drain()
        box.import_backup(json.dumps(doc, ensure_ascii=False))
        urls = box.stored("urlChips")
        keys = box.stored("keyChips")
        self.assertEqual([c["label"] for c in urls], ["유튜브", "네 이버"])
        self.assertEqual([c["label"] for c in keys], ["저장"])
        raw = box.ctx.eval("__blobs[__blobs.length - 1]") if box.ctx.eval("__blobs.length") else None
        box.export_backup()
        raw = box.ctx.eval("__blobs[__blobs.length - 1]")
        for ch in ["\u007f", "\u0085", "\u009b", "\u2028", "\u2029"]:
            self.assertNotIn(ch, raw)
        exported = json.loads(raw)
        self.assertEqual(exported["profiles"][0]["label"], "집 PC")
        js = server_static("app.js")
        self.assertIn("function cleanLabelText(s)", js)
        self.assertIn("function backupJsonText(doc)", js)
        self.assertIn("function backupExportedAtLabel(ms)", js)
        self.assertIn('var BACKUP_MAX_AT_MS = 253402250399999;', js)
        self.assertIn(r"/[\u007f-\u009f\u2028\u2029]/g", js)
        # The same escape expression turns a raw C1 into a \uXXXX JSON escape.
        esc = box.ctx.eval(
            '("A\\u0085B").replace(/[\\u007f-\\u009f\\u2028\\u2029]/g,'
            ' function (ch) { return "\\\\u" + ("0000" + ch.charCodeAt(0).toString(16)).slice(-4); })'
        )
        self.assertEqual(esc, "A\\u0085B")

    def test_pwa_version_cache_017(self):
        app = server_static("app.js")
        sw = server_static("sw.js")
        self.assertIn('var APP_VERSION = "1.0.0";', app)
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.1.6", sw)


class V017DocsTests(unittest.TestCase):
    """v1.0.0 release metadata."""

    def test_release_metadata(self):
        self.assertEqual(core.VERSION, "1.0.0")
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        for name in ("CHANGELOG.md", "README.md", "docs/README.en.md", "docs/README.zh-CN.md",
                     "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("1.0.0", text, name)
        with open(os.path.join(root, "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            self.assertIn("v1.0.0 additions", f.read())
        with open(os.path.join(root, "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)


class V018HttpTests(unittest.TestCase):
    """v1.0.0: Host/Origin OWS-only strip, non-ASCII / fullwidth port and host rejection,
    AuthThrottle non-finite clock guard + concurrency, strict parse_port_arg whitespace."""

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

    def tearDown(self):
        self.srv.auth_throttle.reset()

    def _raw_status(self, payload):
        s = socket.create_connection(("127.0.0.1", self.port), timeout=5.0)
        try:
            s.sendall(payload)
            data = b""
            s.settimeout(5.0)
            while True:
                try:
                    chunk = s.recv(65536)
                except socket.timeout:
                    break
                if not chunk:
                    break
                data += chunk
                if b"\r\n\r\n" in data:
                    head, rest = data.split(b"\r\n\r\n", 1)
                    m = re.search(rb"(?i)content-length:\s*(\d+)", head)
                    if m and len(rest) >= int(m.group(1)):
                        break
            return data
        finally:
            s.close()

    def _req(self, host_bytes, origin_bytes=None):
        lines = [b"GET /api/status HTTP/1.1", b"Host: " + host_bytes,
                 b"X-PadRemote-Token: " + TOKEN.encode(), b"Connection: close"]
        if origin_bytes is not None:
            lines.append(b"Origin: " + origin_bytes)
        return self._raw_status(b"\r\n".join(lines) + b"\r\n\r\n")

    def test_host_origin_ows_and_unicode_whitespace(self):
        host = ("127.0.0.1:%d" % self.port).encode()
        # SP / HTAB around the value are legal OWS.
        self.assertIn(b"HTTP/1.1 200", self._req(host + b"\t"))
        self.assertIn(b"HTTP/1.1 200", self._req(host, b"http://" + host + b"\t"))
        # Other control / Unicode whitespace (NBSP 0xA0, NEL 0x85, VT 0x0B) are NOT trimmed.
        for bad_tail in (b"\xa0", b"\x85", b"\x0b"):
            r = self._req(host + bad_tail)
            self.assertIn(b"HTTP/1.1 403", r, repr(bad_tail))
            self.assertIn(b"forbidden_host", r)
            r = self._req(host, b"http://" + host + bad_tail)
            self.assertIn(b"HTTP/1.1 403", r, repr(bad_tail))
            self.assertIn(b"forbidden_origin", r)
        self.assertIn(b"HTTP/1.1 403", self._req(b"\xa0" + host))
        self.assertIn(b"HTTP/1.1 403", self._req(b"\x0b" + host))

    def test_host_port_and_ascii_host_guards(self):
        p = self.port
        # Non-ASCII / fullwidth port digits or punctuation on the wire (UTF-8 mojibake in a
        # latin-1 header) and absurd port numbers are refused.
        for host in (
            ("127.0.0.1:" + "８７６５").encode("utf-8"),
            ("127.0.0.1：" + str(p)).encode("utf-8"),
            ("[::1]:" + "８７６５").encode("utf-8"),
            b"127.0.0.1:99999999999999999999999",
            b"127.0.0.1:65536",
            b"127.0.0.1:0",
            b"127.0.0.1:",
            b"127.0.0.1:+8765",
            b"127.0.0.1:87 65",
            b"localhost..:" + str(p).encode(),
            ("ｌｏｃａｌｈｏｓｔ").encode("utf-8"),
            "loca\u212aost".encode("utf-8"),
        ):
            r = self._req(host)
            self.assertIn(b"HTTP/1.1 403", r, host)
            self.assertIn(b"forbidden_host", r)
        # Valid forms still pass: one trailing dot, uppercase, IPv6, range edges.
        for host in (
            b"127.0.0.1:" + str(p).encode(),
            b"localhost.:" + str(p).encode(),
            b"LOCALHOST:" + str(p).encode(),
            b"[::1]:" + str(p).encode(),
            b"[::1]",
        ):
            r = self._req(host)
            self.assertIn(b"HTTP/1.1 200", r, host)
        # Origin compares ASCII-only lower and tolerates at most one trailing slash.
        self.assertIn(b"HTTP/1.1 200", self._req(host := b"127.0.0.1:" + str(p).encode(), b"http://" + host))
        self.assertIn(b"HTTP/1.1 200", self._req(host, b"HTTP://" + host))
        self.assertIn(b"HTTP/1.1 200", self._req(host, b"http://" + host + b"/"))
        self.assertIn(b"HTTP/1.1 403", self._req(host, b"http://" + host + b"//"))
        self.assertIn(b"HTTP/1.1 403", self._req(host, ("http://" + host.decode() + "：0").encode("utf-8")))

    def test_host_name_and_allowed_name_units(self):
        hn = server.Handler._host_name
        allow = server.Handler._is_allowed_host_name
        self.assertEqual(hn("127.0.0.1:65535"), "127.0.0.1")
        self.assertEqual(hn("[::1]:65535"), "::1")
        for bad in ("127.0.0.1:65536", "127.0.0.1:0", "127.0.0.1:８７６５", "[::1]:８７６５",
                    "127.0.0.1:99999999999999999999999", "127.0.0.1:+80", "127.0.0.1: 80",
                    "127.0.0.1:80\u00a0"):
            self.assertEqual(hn(bad), "", repr(bad))
        self.assertFalse(allow(hn("\u00a0127.0.0.1:80")))
        self.assertFalse(allow(hn("127.0.0.1:80\u00a0")))
        self.assertEqual(server._strip_ows("  x \t"), "x")
        self.assertEqual(server._strip_ows("x\u00a0"), "x\u00a0")
        self.assertEqual(server._strip_ows("x\u3000"), "x\u3000")
        self.assertTrue(allow("localhost."))
        self.assertTrue(allow("LOCALHOST"))
        self.assertTrue(allow("pc.local."))
        self.assertTrue(allow("DESKTOP-123"))
        self.assertTrue(allow("192.168.0.5"))
        self.assertTrue(allow("::1"))
        for bad in ("localhost..", "localhost...", "ｌｏｃａｌｈｏｓｔ", "loca\u212aost", "tést",
                    "pc..local", "", ".", "pc local", "my_pc"):
            self.assertFalse(allow(bad), repr(bad))

    def test_auth_throttle_non_finite_clock_and_concurrency(self):
        for bogus in (float("nan"), float("inf"), float("-inf")):
            t = core.AuthThrottle(max_failures=2, lockout_s=30.0, clock=lambda b=bogus: b)
            self.assertEqual(t.begin("c"), 0.0)
            t.finish("c", True)
            self.assertEqual(t.begin("c"), 0.0)
            t.finish("c", True)
            self.assertGreater(t.check("c"), 0.0, repr(bogus))
            self.assertGreater(t.begin("c"), 0.0, repr(bogus))
        # A NaN reading after a good clock keeps counting from the high-water mark.
        now = [100.0]
        t = core.AuthThrottle(max_failures=2, lockout_s=30.0, clock=lambda: now[0])
        t.finish("c", True)
        now[0] = float("nan")
        t.finish("c", True)
        self.assertAlmostEqual(t.check("c"), 30.0, places=6)
        now[0] = 110.0
        self.assertAlmostEqual(t.check("c"), 20.0, places=6)
        # Rollback still holds the lockout length (monotonic logical time).
        now[0] = 50.0
        self.assertAlmostEqual(t.check("c"), 20.0, places=6)
        # Concurrency: N simultaneous begin()+finish(True) never exceed max_failures attempts.
        t2 = core.AuthThrottle(max_failures=5, window_s=60.0, lockout_s=30.0, clock=lambda: 7.0)
        n = 64
        barrier = threading.Barrier(n)
        res = [None] * n

        def worker(i):
            barrier.wait()
            r = t2.begin("c")
            res[i] = r
            if r == 0.0:
                t2.finish("c", True)

        threads = [threading.Thread(target=worker, args=(i,)) for i in range(n)]
        for th in threads:
            th.start()
        for th in threads:
            th.join()
        self.assertEqual(res.count(0.0), 5)
        self.assertGreater(t2.check("c"), 0.0)

    def test_parse_port_arg_rejects_unicode_whitespace(self):
        self.assertEqual(server.parse_port_arg("8765"), 8765)
        self.assertEqual(server.parse_port_arg(" 8765 "), 8765)
        self.assertEqual(server.parse_port_arg("\t8765\t"), 8765)
        for bad in ("\u00a08765", "8765\u00a0", "\u30008765", "\u00858765", "\u200b8765", "\u000b8765"):
            self.assertIsNone(server.parse_port_arg(bad), repr(bad))

    def test_server_source_invariants_018(self):
        with open(os.path.join(SERVER_DIR, "padremote_server.py"), "r", encoding="utf-8") as f:
            srv = f.read()
        with open(os.path.join(SERVER_DIR, "padremote_core.py"), "r", encoding="utf-8") as f:
            core_src = f.read()
        self.assertIn("def _strip_ows(value):", srv)
        self.assertIn("def _ascii_lower(text):", srv)
        self.assertIn("def _valid_port_text(port):", srv)
        self.assertNotIn("origin.rstrip(\"/\")", srv)
        self.assertIn("if not math.isfinite(raw):", core_src)
        self.assertIn("if not math.isfinite(t):", core_src)
        self.assertIn("self._deadline = now + self._deadline_s", srv)
        self.assertIn("deadline = time.monotonic() + DRAIN_TIMEOUT_S", srv)
        self.assertIn("request.setblocking(False)", srv)


class V018PwaTests(unittest.TestCase):
    """v1.0.0: selected-state accessibility in the PWA and version/cache bump."""

    def test_theme_aria_pressed_and_chip_groups(self):
        html = server_static("index.html")
        js = server_static("app.js")
        self.assertIn('id="themeChoices" role="group" aria-label="테마 선택"', html)
        self.assertIn('data-theme-choice="dark" type="button" aria-pressed="false"', html)
        self.assertIn('data-theme-choice="light" type="button" aria-pressed="false"', html)
        self.assertIn('data-theme-choice="system" type="button" aria-pressed="false"', html)
        self.assertIn('id="urlChips" role="group" aria-label="빠른 URL 칩"', html)
        self.assertIn('id="keyChips" role="group" aria-label="빠른 단축키 칩"', html)
        self.assertIn('b.setAttribute("aria-pressed", on ? "true" : "false");', js)
        self.assertIn('auto.setAttribute("aria-pressed", settings.theme === "system" ? "true" : "false");', js)
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        self.assertIn('const CACHE = "padremote-v1.0.0";', server_static("sw.js"))


class V019WindowsAndLayoutTests(unittest.TestCase):
    """v1.0.0: Windows launcher scripts, /setup first-run guidance, PWA safe-area / theme-color."""

    def _read(self, name):
        with open(os.path.join(SERVER_DIR, name), "r", encoding="utf-8") as f:
            return f.read()

    @staticmethod
    def _unescaped_close_paren_in_echo(line):
        """True when a batch `echo` line inside an if/for block has an unescaped `)`.

        cmd.exe ends the block at the first unescaped `)` outside double quotes, so
        `echo (... PATH")` inside `if not defined PY ( ... )` broke the launcher for a PC
        without Python. `^)` (and text in quotes) is fine.
        """
        in_quote = False
        i = 0
        while i < len(line):
            ch = line[i]
            if ch == "^":
                i += 2
                continue
            if ch == '"':
                in_quote = not in_quote
            elif ch == ")" and not in_quote:
                return True
            i += 1
        return False

    def test_start_bat_python_detection_and_block_syntax(self):
        bat = self._read("start-windows.bat")
        self.assertIn("chcp 65001 >nul", bat)
        self.assertIn('cd /d "%~dp0"', bat)
        self.assertIn("%PY% padremote_server.py %*", bat)
        # v1.0.0: each launcher is tested with the version check itself, so a py launcher with
        # no Python 3 no longer stops the script before it tries python on PATH.
        self.assertIn('py -3 -c "import sys; raise SystemExit(0 if sys.version_info >= (3, 9) else 1)"', bat)
        self.assertIn('python -c "import sys; raise SystemExit(0 if sys.version_info >= (3, 9) else 1)"', bat)
        self.assertIn('if not errorlevel 1 set "PY=py -3"', bat)
        self.assertIn('if not errorlevel 1 set "PY=python"', bat)
        # The old structure set PY=py -3 as soon as `where py` succeeded; it must now sit inside
        # the version-checked block.
        first_where_py = bat.index("where py")
        first_version_py = bat.index("py -3 -c")
        self.assertLess(first_where_py, first_version_py)
        # Every echo line inside a parenthesised block must escape its parentheses.
        depth = 0
        for raw_line in bat.splitlines():
            line = raw_line.strip()
            if depth > 0 and line.lower().startswith("echo"):
                self.assertFalse(
                    self._unescaped_close_paren_in_echo(line),
                    "unescaped ) in block echo: " + line)
            if line.endswith("("):
                depth += 1
            elif line == ")":
                depth = max(0, depth - 1)
        self.assertGreater(depth, -1)
        # Positive control: the old unescaped line would have been caught.
        self.assertTrue(self._unescaped_close_paren_in_echo(
            'echo Install it from https://www.python.org/downloads/windows/ (tick "Add python.exe to PATH")'))
        self.assertFalse(self._unescaped_close_paren_in_echo(
            'echo Install it from https://www.python.org/downloads/windows/ ^(tick "Add python.exe to PATH"^)'))

    def test_setup_ps1_argument_splat_and_firewall_port(self):
        ps1 = self._read("setup-windows.ps1")
        code_lines = [ln for ln in ps1.splitlines() if not ln.lstrip().startswith("#")]
        joined = "\n".join(code_lines)
        # The reversed range `1..0` used to splat $null + 'python' when only `python` was found.
        self.assertNotIn("[1..(", joined)
        self.assertNotIn("..($python.Length - 1)]", joined)
        self.assertIn("$pyPrefix = @($python | Select-Object -Skip 1)", ps1)
        self.assertIn("& $python[0] @($pyPrefix + $argsList)", ps1)
        # Firewall: an existing rule for another port is replaced, not trusted.
        self.assertIn("Get-NetFirewallPortFilter", ps1)
        self.assertIn('@($portFilter.LocalPort) -contains "$Port"', ps1)
        self.assertIn("Remove-NetFirewallRule -DisplayName 'PadRemote PC server'", ps1)
        self.assertIn("New-NetFirewallRule -DisplayName 'PadRemote PC server' -Direction Inbound -Protocol TCP -LocalPort $Port -Profile Private -Action Allow", ps1)

    def test_banner_loopback_is_honest_and_no_lan_warns(self):
        import contextlib
        import io
        # v1.0.0: a loopback bind says "이 PC에서만 접속 가능" and prints no LAN-access claim.
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            server.print_banner("127.0.0.1", 8765, TOKEN, FakeBackend(), show_qr=False)
        out = buf.getvalue()
        self.assertIn("이 PC에서만 접속 가능", out)
        self.assertIn("loopback only", out)
        self.assertNotIn("LAN only", out)
        self.assertNotIn("WARNING: no LAN", out)
        self.assertNotIn("Phone and PC must be on the same Wi-Fi", out)
        self.assertIn("http://127.0.0.1:8765/?token=" + TOKEN, out)
        self.assertIn("http://127.0.0.1:8765/setup", out)
        # An all-interfaces bind that found no LAN address still warns and hides the QR.
        buf_lan = io.StringIO()
        plan = core.resolve_access("0.0.0.0", [], None)
        with contextlib.redirect_stdout(buf_lan):
            server.print_banner(plan, 8765, TOKEN, FakeBackend(), show_qr=False)
        out_lan = buf_lan.getvalue()
        self.assertIn("WARNING: no LAN (Wi-Fi/Ethernet) address was found", out_lan)
        self.assertIn("127.0.0.1", out_lan)
        self.assertIn("3. Phone and PC must be on the same Wi-Fi; guest Wi-Fi often blocks device-to-device traffic.", out_lan)
        self.assertIn("setup-windows.ps1 -Firewall  as admin", out_lan)
        self.assertIn("Remote pairing QR is hidden", out_lan)
        buf2 = io.StringIO()
        with contextlib.redirect_stdout(buf2):
            server.print_banner("192.168.0.5", 8765, TOKEN, FakeBackend(), show_qr=False)
        self.assertNotIn("WARNING: no LAN", buf2.getvalue())

    def test_setup_page_checklist_loopback_and_no_lan_warning(self):
        # v1.0.0: loopback bind -> honest notice, QR hidden, no "LAN IP를 찾지 못했어요" message.
        srv = server.make_server("127.0.0.1", 0, TOKEN, FakeBackend())
        try:
            html = server.Handler._setup_html(type("H", (), {"server": srv})())
        finally:
            srv.server_close()
        self.assertIn('id="localOnlyHelp"', html)
        self.assertIn("이 PC에서만 접속 가능", html)
        self.assertIn("같은 Wi-Fi", html)
        self.assertIn("loopback only", html)
        self.assertNotIn("<svg", html)
        self.assertNotIn("LAN IP를 찾지 못했어요", html)
        self.assertNotIn("LAN only", html)

        # All interfaces but no LAN address -> the v0.1.9 warning stays and the QR is hidden.
        srv_no = server.make_server("127.0.0.1", 0, TOKEN, FakeBackend())
        try:
            srv_no.access = core.resolve_access("0.0.0.0", [], None)
            html_no = server.Handler._setup_html(type("H", (), {"server": srv_no})())
        finally:
            srv_no.server_close()
        self.assertIn("LAN IP를 찾지 못했어요", html_no)
        self.assertIn('id="noLanAddress"', html_no)
        self.assertIn('id="noLanHelp"', html_no)
        self.assertNotIn("<svg", html_no)

        # A reachable LAN bind -> QR, checklist and the APK name (no loopback warning).
        srv2 = server.make_server("127.0.0.1", 0, TOKEN, FakeBackend())
        try:
            srv2.access = core.resolve_access("192.168.0.5", [{"ip": "192.168.0.5", "adapter": "Wi-Fi"}], "192.168.0.5")
            html2 = server.Handler._setup_html(type("H", (), {"server": srv2})())
        finally:
            srv2.server_close()
        self.assertNotIn("LAN IP를 찾지 못했어요", html2)
        self.assertNotIn("이 PC에서만 접속 가능", html2)
        self.assertIn("<svg", html2)
        self.assertIn("<section class=\"setup-help\">", html2)
        self.assertIn("연결이 안 될 때 확인하세요", html2)
        self.assertIn("같은 Wi-Fi", html2)
        self.assertIn("개인 네트워크(Private)", html2)
        self.assertIn("powershell -ExecutionPolicy Bypass -File setup-windows.ps1 -Firewall", html2)
        self.assertIn("PadRemote-%s.apk" % core.VERSION, html2)
        self.assertIn('id="specifiedBind"', html2)
        self.assertIn("192.168.0.5", html2)

    def test_pwa_safe_area_and_theme_color(self):
        css = self._read(os.path.join("web", "style.css"))
        self.assertIn("padding-left: max(24px, env(safe-area-inset-left, 0))", css)
        self.assertIn("padding-right: max(24px, env(safe-area-inset-right, 0))", css)
        self.assertNotIn(".pages { padding-left: 24px; padding-right: 24px; }", css)
        self.assertIn("env(safe-area-inset-top, 0)) max(16px, env(safe-area-inset-right, 0))", css)
        js = self._read(os.path.join("web", "app.js"))
        self.assertIn("document.querySelectorAll('meta[name=\"theme-color\"]')", js)
        self.assertIn('metas[mi].setAttribute("content", dark ? "#000000" : "#FFFFFF");', js)
        self.assertNotIn("var meta = document.querySelector('meta[name=\"theme-color\"]');", js)
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        self.assertIn('const CACHE = "padremote-v1.0.0";', self._read(os.path.join("web", "sw.js")))

class V0110PwaAndDocsTests(unittest.TestCase):
    """v1.0.0: token masking, last-connection/one-tap recovery, strict backup validation,
    redacted diagnostic report and update progress on the PWA side + release docs."""

    def _read(self, name):
        with open(os.path.join(SERVER_DIR, name), "r", encoding="utf-8") as f:
            return f.read()

    def test_token_masking_and_recovery_ui(self):
        html = server_static("index.html")
        self.assertIn('id="tokenInput" type="password"', html)
        self.assertIn('id="tokenToggle"', html)
        self.assertIn('id="tokenCopy"', html)
        self.assertIn('id="tokenPreview"', html)
        self.assertIn('id="connLastConnected"', html)
        self.assertIn('id="recoveryBox"', html)
        self.assertIn('id="recoveryTitle"', html)
        self.assertIn('id="recoveryBody"', html)
        self.assertIn('id="oneTapRecover"', html)
        self.assertIn('id="connDiagExport"', html)
        js = server_static("app.js")
        for needle in (
            "function maskToken(token)",
            "function tokenPreviewValue(raw)",
            "function renderTokenField()",
            "var tokenRevealed = false;",
            'input.type = tokenRevealed ? "text" : "password";',
            "function adoptPairingFromHostInput()",
            'addEventListener("blur", adoptPairingFromHostInput)',
            "function lastConnectedText(nowMs, lastOkMs)",
            "function renderLastConnected()",
            "function recoveryPlan(errorTag, step)",
            "function renderRecovery()",
            "function recoveryProbe(path, token)",
            "function runOneTapRecovery()",
            'recoveryProbe("/api/ping", conn.token)',
            'recoveryProbe("/api/status", conn.token)',
            '$("oneTapRecover").addEventListener("click"',
            "REC_STEP_TOKEN = 1",
            "마지막 연결 · 오늘 ",
            "연결 기록 없음",
            "원터치 복구",
        ):
            self.assertIn(needle, js)
        # Token masking is the same rule as Android SecretMask (ab••••yz / a•••• / ••••).
        self.assertIn('return t.slice(0, 2) + "••••" + t.slice(-2);', js)
        self.assertIn('return t.slice(0, 1) + "••••";', js)
        css = self._read(os.path.join("web", "style.css"))
        self.assertIn(".token-row {", css)
        self.assertIn(".recovery-box {", css)
        self.assertIn(".recovery-title {", css)

    def test_backup_validation_and_diagnostic_report_ui(self):
        js = server_static("app.js")
        for needle in (
            "function validateBackupText(text)",
            "function validateBackupObject(obj)",
            "function backupRejectText(detail)",
            "function showBackupReject(detail)",
            "function reportMaskHost(host)",
            "function reportMaskMac(mac)",
            "function reportRedactSecrets(text)",
            "function buildDiagnosticReport(d)",
        ):
            self.assertIn(needle, js)
        for needle in (
            "JSON 최상위가 객체가 아니에요",
            "PadRemote 백업이 아니에요",
            "version이 1이 아니에요",
            "schema 값이 PadRemote.backup.v1이 아니에요",
            "형식(타입)이 올바르지 않아요: ",
            "값이 허용 범위를 벗어났어요: ",
            "파일이 너무 커요 (최대 256 KB)",
            "JSON 중첩이 너무 깊어요 (최대 64단계)",
            "문제 항목: ",
            "PadRemote 진단 보고서 (민감 정보 마스킹)",
            "[REDACTED]",
            "AA:BB:CC:••:••:••",
            "PC MAC: 없음",
            "※ 토큰·인증 헤더·페어링 URL 비밀값은 제외했고, MAC과 IP 끝자리는 가렸어요.",
        ):
            self.assertIn(needle, js)
        # Strict top-level/settings type checks mirror RemoteBackup.validate().
        for needle in (
            'backupOwn(obj, "app")', 'backupOwn(obj, "version")', 'backupOwn(obj, "schema")',
            'backupOwn(obj, "exportedAt")', 'backupOwn(obj, "includeTokens")',
            'arrFields = ["profiles", "urlChips", "keyChips"]',
            'nums = ["cursorSens", "scrollSens"]',
            'bools = ["tapClick", "naturalScroll", "haptics"]',
            'Math.floor(obj.version) !== obj.version',
            'e > BACKUP_MAX_AT_MS',
        ):
            self.assertIn(needle, js)
        # Import validates BEFORE applying (zero partial overwrite): reject path never touches applyBackupObject.
        chg = js.index('$("backupFile").addEventListener("change"')
        end = js.index("reader.readAsText", chg)
        body = js[chg:end]
        self.assertLess(body.index("validateBackupText("), body.index("applyBackupObject("))
        self.assertIn("if (!detail.ok) { showBackupReject(detail); return; }", body)
        self.assertIn("applyBackupObject(detail.obj)", body)
        # The diagnostic export handler passes plain values only — never conn.token.
        exp = js.index('if ($("connDiagExport"))')
        exp_end = js.index("/** Copies text on the phone", exp)
        handler = js[exp:exp_end]
        self.assertIn("buildDiagnosticReport(", handler)
        self.assertNotIn("conn.token", handler)
        self.assertNotIn("token:", handler)
        rep_start = js.index("function buildDiagnosticReport(d)")
        rep_body = js[rep_start:exp]
        self.assertNotIn("conn.token", rep_body)
        self.assertIn('reportRedactSecrets(diagOneLine(d.label, 256))', rep_body)
        self.assertIn('reportMaskHost(host)', rep_body)
        # PWA copy feedback covers the new diagnostic export button.
        self.assertIn('copyFromButton($("connDiagExport"), text,', js)

    def test_compact_settings_groups(self):
        html = server_static("index.html")
        for gid in ("grpConn", "grpPad", "grpTheme", "grpGlass", "grpInstall"):
            self.assertIn('id="%s"' % gid, html)
            self.assertIn('aria-controls="%sBody"' % gid, html)
            self.assertIn('id="%sBody"' % gid, html)
        self.assertEqual(html.count('class="group-head"'), 5)
        self.assertEqual(html.count('aria-expanded="false"'), 5)
        self.assertNotIn("<p>PC 연결, 트랙패드 감도, 테마, 리퀴드 글래스, 아이콘, 업데이트.</p>", html)
        self.assertNotIn("그룹을 눌러 펼치세요", html)  # v1.0.0 minimal: no settings intro paragraph
        # Balanced markup inside the settings page.
        a = html.index('id="page-settings"')
        b = html.index("</section>", a)
        sec = html[a:b]
        self.assertEqual(sec.count("<div"), sec.count("</div>"))
        js = server_static("app.js")
        for needle in (
            "function updateSettingsSubtitles()", "function initSettingsGroups()",
            '$$("#page-settings .group-head")', 'h.setAttribute("aria-expanded", "false");',
            'card.classList.add("is-open")', 'cue2.textContent = "▾"', 'cue.textContent = "▸"',
            'connSub.textContent = configured() ? statusLabel() : "PC 미설정"',
            '"감도 " + settings.cursorSens + "/" + settings.scrollSens + "%"',
            '"하단 " + settings.dockGlass + "% · 카드 " + settings.cardGlass + "%"',
            "initSettingsGroups();", "updateSettingsSubtitles();",
        ):
            self.assertIn(needle, js)
        css = self._read(os.path.join("web", "style.css"))
        for needle in (".card.group {", ".group-head {", ".group-titles {", ".group-sub {", ".group-cue {",
                       ".group-body { display: none;", ".group.is-open .group-body { display: block; }",
                       ".group.is-open .group-sub { color: var(--primary);"):
            self.assertIn(needle, css)
        # In the quickjs sandbox every 설정 group exists, defaults collapsed and shows a live subtitle
        # computed from the persisted settings/connection state (no dead or blank headers).
        if quickjs is not None:
            conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890", "connected": True,
                    "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
            box = PwaSandbox(conn)
            box.drain()
            self.assertTrue(box.el("grpConnSub")["text"].startswith("연결됨"), box.el("grpConnSub")["text"])
            self.assertEqual(box.el("grpPadSub")["text"], "감도 100/100%")
            self.assertEqual(box.el("grpThemeSub")["text"], "자동")
            self.assertEqual(box.el("grpGlassSub")["text"], "하단 50% · 카드 20%")
            box2 = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
            box2.drain()
            self.assertEqual(box2.el("grpConnSub")["text"], "PC 미설정")

    def test_release_metadata_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        for name in ("CHANGELOG.md", "README.md", "docs/README.en.md", "docs/README.zh-CN.md",
                     "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("1.0.0", text, name)
        with open(os.path.join(root, "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        self.assertIn("v1.0.0", notes)
        with open(os.path.join(root, "CHANGELOG.md"), "r", encoding="utf-8") as f:
            self.assertIn("## 변경점 (v1.0.0)", f.read())
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            readme = f.read()
        self.assertIn("v1.0.0 additions", readme)
        self.assertIn("PadRemote-1.0.0.apk", readme)
        with open(os.path.join(root, "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        # 6-language READMEs carry the version, APK name and versionCode 54.
        for name in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md",
                     "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("PadRemote-1.0.0.apk", text, name)
            self.assertIn("versionCode 54", text, name)
            self.assertIn("v1.0.0", text, name)


# ------------------------------------------------------------------ v1.0.0 regression tests (compact sizing audit)


class V011CompactTests(unittest.TestCase):
    """v1.0.0: PWA / PC setup button & dialog sizing audit + DST-safe last-connected stamp."""

    def test_compact_pwa_css_rules(self):
        css = server_static("style.css")
        self.assertIn("font-size: 14px;\n  line-height: 1.42;", css)
        btn = css[css.index(".btn {"):css.index(".btn:active")]
        self.assertIn("min-height: 48px;", btn)
        self.assertIn("padding: 8px 16px;", btn)
        self.assertIn("border-radius: 8px;", btn)
        self.assertIn("font-size: 14px;", btn)
        self.assertNotIn("min-height: 40px;", btn)
        self.assertNotIn("font-size: 15px;", btn)
        self.assertIn(".action-bar .btn { min-height: 56px; border-radius: 999px; }", css)
        self.assertNotIn(".action-bar .btn { min-height: 54px; }", css)
        self.assertIn(".btn.key { min-height: 48px; padding: 8px 8px; font-size: 12px;", css)
        modal = css[css.index(".modal {"):css.index(".modal h3")]
        for needle in ("max-height: 85vh;", "max-height: 85dvh;", "display: flex;",
                       "flex-direction: column;", "overflow: hidden;", "padding: 16px;",
                       "border-radius: 24px;"):
            self.assertIn(needle, modal)
        self.assertIn(".modal h3 { margin: 0; font-size: 17px;", css)
        self.assertIn(".modal p { margin: 8px 0 0; color: var(--text-2); font-size: 14px; line-height: 1.45; min-height: 0; overflow-y: auto;", css)
        self.assertIn(".modal-actions { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-top: 16px; flex: none; }", css)
        for needle in (".choice {\n  min-height: 48px;",
                       ".toggle-row { display: flex; align-items: center; gap: 16px; min-height: 48px; padding: 8px 0; }",
                       ".history li {\n  margin-top: 8px;\n  padding: 0 16px;\n  min-height: 48px;",
                       ".disclosure summary {\n  list-style: none;\n  min-height: 48px;",
                       ".chip-main { min-height: 48px;",
                       ".status-row { display: flex; align-items: center; justify-content: space-between; min-height: 48px;",
                       "@media (max-height: 420px) {",
                       ".action-bar, .grid2, .grid3, .keygrid, .mod-row { max-width: 480px; }",
                       ".group-head { display: flex; align-items: center; gap: 8px; width: 100%; min-height: 56px;",
                       ".group-title { font-size: 14px; line-height: 1.25;",
                       ".group-sub { flex: 0 1 auto; min-width: 0; max-width: 50%; text-align: right; font-size: 11px;"):
            self.assertIn(needle, css)
        setup = server_static("setup.css")
        for needle in ("@media (max-width: 560px) {", "@media (max-height: 500px) {",
                       ".setup h1 { margin:0; font-size:24px; }", "font-size:14px; line-height:1.45;",
                       ".setup-qr { flex:0 0 auto; width:220px; height:220px;"):
            self.assertIn(needle, setup)

    def test_pwa_modal_and_script_invariants(self):
        html = server_static("index.html")
        for needle in ('id="confirmBackdrop"', 'id="confirmTitle"', 'id="confirmBody"', 'class="modal-actions"'):
            self.assertIn(needle, html)
        js = server_static("app.js")
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        self.assertIn("var today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate());", js)
        self.assertIn("var day = Date.UTC(then.getFullYear(), then.getMonth(), then.getDate());", js)
        self.assertIn("var diff = Math.round((today - day) / 86400000);", js)
        self.assertNotIn("var diff = Math.round((today.getTime() - day.getTime()) / 86400000);", js)
        tc = js[js.index("function testConnection(manual)"):js.index('$("connConnect").addEventListener', js.index("function testConnection(manual)"))]
        self.assertIn("probeServerCompat();", tc)
        self.assertIn("renderConnUI();", tc)
        self.assertGreater(tc.index("renderConnUI();"), tc.index("probeServerCompat();"))
        self.assertIn('const CACHE = "padremote-v1.0.0";', server_static("sw.js"))

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_last_connected_renders_today(self):
        box0 = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
        now = int(box0.ctx.eval("Date.now()"))
        box = PwaSandbox({"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890",
                          "connected": True, "pcName": "HOME-PC", "serverVersion": "1.0.0",
                          "serverCompat": "", "lastOkAt": now - 60000, "lastFailAt": 0, "lastFailTag": ""})
        box.drain()
        text = box.el("connLastConnected")["text"]
        self.assertTrue(text.startswith("마지막 연결 · 오늘 "), text)
        box2 = PwaSandbox({"host": "", "port": 8765, "token": "",
                           "connected": False, "pcName": "", "serverVersion": "", "serverCompat": "",
                           "lastOkAt": 0, "lastFailAt": 0, "lastFailTag": ""})
        box2.drain()
        self.assertEqual(box2.el("connLastConnected")["text"], "연결 기록 없음")


# ------------------------------------------------------------------ v1.0.0 regression tests (cross-app audit)


class V0112AuditTests(unittest.TestCase):
    """v1.0.0: cross-app audit — PWA PEM private-key redaction & MAC masking parity (Android v0.1.11),
    lone-surrogate stripping in the PWA report and the PC clipboard get, wide-screen .btn.full pill,
    version / docs hygiene."""

    def _report_js(self):
        js = server_static("app.js")
        start = js.index("function reportMaskHost(host) {")
        end = js.index("function reportNetText()")
        return js[start:end]

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_report_mask_mac_rejects_13_hex_and_junk(self):
        box = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
        box.ctx.eval(self._report_js())
        call = "reportMaskMac(%s)"
        self.assertEqual(box.ctx.eval(call % json.dumps("AA:BB:CC:DD:EE:FF")), "AA:BB:CC:••:••:••")
        self.assertEqual(box.ctx.eval(call % json.dumps("AABB.CCDD.EEFF")), "AA:BB:CC:••:••:••")
        self.assertEqual(box.ctx.eval(call % json.dumps("aabb-ccdd-eeff")), "AA:BB:CC:••:••:••")
        self.assertEqual(box.ctx.eval(call % json.dumps("aabbccddeeff00")), "••••")
        self.assertEqual(box.ctx.eval(call % json.dumps("aa:bb:cc:dd:ee:ff:11")), "••••")
        self.assertEqual(box.ctx.eval(call % json.dumps("token1234567890abcdef")), "••••")
        self.assertEqual(box.ctx.eval(call % json.dumps("aa:bb:cc:dd:ee:ffx")), "••••")
        self.assertEqual(box.ctx.eval(call % json.dumps("")), "")
        self.assertEqual(box.ctx.eval(call % json.dumps("aa:bb:cc:dd:ee")), "••••")

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_report_redacts_pem_blocks_and_lone_surrogates(self):
        box = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
        box.ctx.eval(self._report_js())
        call = "reportRedactSecrets(%s)"
        rsa = "-----BEGIN RSA PRIVATE KEY-----\nMIIEowIBAAKCAQEA1234\n-----END RSA PRIVATE KEY-----"
        self.assertEqual(box.ctx.eval(call % json.dumps(rsa)), "[REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("before " + rsa + " after")), "before [REDACTED] after")
        self.assertEqual(box.ctx.eval(call % json.dumps("-----BEGIN OPENSSH PRIVATE KEY-----\nb3BlbnNzaC1rZXktdjEAAAA")),
                         "[REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("-----BEGIN PGP PRIVATE KEY BLOCK-----\nlQOYBAAA")), "[REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("-----BEGIN PRIVATE KEY-----")), "[REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("-----begin ec private key-----\nabc\n-----end ec private key-----")),
                         "[REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("-----BEGIN ENCRYPTED PRIVATE KEY-----\nAAA")), "[REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("cert -----BEGIN CERTIFICATE-----")),
                         "cert -----BEGIN CERTIFICATE-----")
        # Lone surrogates are dropped first; a paired emoji is kept whole.
        self.assertEqual(box.ctx.eval(call % json.dumps("a\ud83db")), "ab")
        self.assertEqual(box.ctx.eval(call % json.dumps("a\ude00b")), "ab")
        self.assertEqual(box.ctx.eval(call % json.dumps("a\U0001F600b")), "a\U0001F600b")
        # Existing rules still apply: token= values, bearer and MAC masking.
        self.assertEqual(box.ctx.eval(call % json.dumps("?token=abcdef1234567890")), "?token=[REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("AA:BB:CC:DD:EE:FF")), "AA:BB:CC:••:••:••")
        self.assertIn("[REDACTED]", box.ctx.eval(call % json.dumps("key -----BEGIN PRIVATE KEY-----\nMIIE\n?token=abc")))

    def test_pwa_report_and_css_source_invariants(self):
        js = server_static("app.js")
        for needle in (
            "function stripLoneSurrogates(s)",
            "var REPORT_PEM_KEY = /-----BEGIN [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----[\\s\\S]*?(?:-----END [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----|$)/gi;",
            "var s = stripLoneSurrogates(text);",
            's = s.replace(REPORT_PEM_KEY, "[REDACTED]");',
            'if (hex.length > 12) return "••••";',
            'if (hex.length !== 12) return "••••";',
        ):
            self.assertIn(needle, js)
        mac = js[js.index("function reportMaskMac(mac)"):js.index("/** Removes tokens", js.index("function reportMaskMac(mac)"))]
        self.assertNotIn("hex.length < 12", mac)
        # PEM redaction happens before the bearer / URL / key-value rules.
        red = js[js.index("function reportRedactSecrets(text)"):js.index("function reportNetText()")]
        self.assertLess(red.index("REPORT_PEM_KEY"), red.index("(bearer|basic)"))
        self.assertLess(red.index("stripLoneSurrogates(text)"), red.index("REPORT_PEM_KEY"))
        css = server_static("style.css")
        rule = ".btn.full { display: flex; width: fit-content; min-width: 120px; max-width: 480px; }"
        self.assertIn(rule, css)
        self.assertGreater(css.index(rule), css.index("@media (min-width: 700px) {"))
        self.assertLess(css.index(rule), css.index("@media (max-height: 420px) {"))
        # Phones keep the full-width target.
        self.assertIn(".btn.full { width: 100%; margin-top: 8px; }", css)
        self.assertIn('const CACHE = "padremote-v1.0.0";', server_static("sw.js"))
        self.assertIn('var APP_VERSION = "1.0.0";', js)

    def test_core_clipboard_get_drops_lone_surrogates(self):
        backend = FakeBackend()
        # Python holds a real emoji as one code point; lone surrogates are separate code points.
        backend.clipboard = "ok\U0001F600bad\ud83dend\ude00"
        headers = {"X-PadRemote-Token": TOKEN}
        status, body = core.dispatch(backend, "POST", "/api/clipboard", headers,
                                     json.dumps({"op": "get"}), TOKEN)
        self.assertEqual(status, 200)
        self.assertTrue(body["ok"])
        self.assertEqual(body["text"], "ok\U0001F600badend")
        self.assertFalse(body["truncated"])
        # The reply is valid UTF-8 JSON (no lone surrogate escapes left).
        raw = json.dumps(body, ensure_ascii=False).encode("utf-8")
        self.assertIn("ok\U0001F600badend".encode("utf-8"), raw)
        self.assertTrue(core._drop_lone_surrogates("a\ud800b\udc00c") == "abc")
        self.assertTrue(core._drop_lone_surrogates(None) == "")
        # A lone surrogate from a Windows clipboard never becomes U+FFFD in the HTTP layer.
        self.assertIn("def _drop_lone_surrogates(text):", server_core_source())
        self.assertIn("text = _drop_lone_surrogates(text)", server_core_source())

    def test_status_and_ping_report_0112(self):
        backend = FakeBackend()
        headers = {"X-PadRemote-Token": TOKEN}
        code, body = core.dispatch(backend, "GET", "/api/status", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["version"], "1.0.0")
        self.assertEqual(body["serverVersion"], "1.0.0")
        code, body = core.dispatch(backend, "GET", "/api/ping", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["version"], "1.0.0")
        self.assertTrue(body["pong"])

    def test_release_metadata_and_docs_0112(self):
        self.assertEqual(core.VERSION, "1.0.0")
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn('const CACHE = "padremote-v0.1.11";', sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        for name in ("CHANGELOG.md", "README.md", "docs/README.en.md", "docs/README.zh-CN.md",
                     "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("v1.0.0", text, name)
            self.assertIn("1.0.0", text, name)
        with open(os.path.join(root, "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        self.assertIn("v1.0.0", notes)
        with open(os.path.join(root, "CHANGELOG.md"), "r", encoding="utf-8") as f:
            self.assertIn("## 변경점 (v1.0.0)", f.read())
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            readme = f.read()
        self.assertIn("v1.0.0 additions", readme)
        self.assertIn("PadRemote-1.0.0.apk", readme)
        with open(os.path.join(root, "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        for name in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md",
                     "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("PadRemote-1.0.0.apk", text, name)
            self.assertIn("versionCode 54", text, name)


class V0113AuditTests(unittest.TestCase):
    """v1.0.0: one-line shortcut presets + multi-monitor presets (Android/PWA/PC server whitelist),
    quoted secret key/value + Cookie header redaction parity with Android DiagnosticReport,
    OpenPGP private key block re-pin, and release metadata."""

    def _report_js(self):
        js = server_static("app.js")
        start = js.index("function reportMaskHost(host) {")
        end = js.index("function reportNetText()")
        return js[start:end]

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_redacts_quoted_secret_pairs_cookie_and_pgp(self):
        box = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
        box.ctx.eval(self._report_js())
        call = "reportRedactSecrets(%s)"
        cases = [
            ('{"password":"hunter2"}', '{"password":"[REDACTED]"}'),
            ('{"token": "abc123def456"}', '{"token": "[REDACTED]"}'),
            ('{"cookie":"SID=xyz; a=b"}', '{"cookie":"[REDACTED]"}'),
            ('"session_id":"s3cr3tvalue"', '"session_id":"[REDACTED]"'),
            ("session_id=abcdef123456", "session_id=[REDACTED]"),
            ("Cookie: SID=abc123; csrftoken=zzz", "Cookie: [REDACTED]"),
            ("Set-Cookie: session=abc; HttpOnly; Path=/", "Set-Cookie: [REDACTED]"),
            ('password="hunter2"', 'password="[REDACTED]"'),
            ('{"password":"a\\"b"}', '{"password":"[REDACTED]"}'),
            ('{"ok":1} plain text', '{"ok":1} plain text'),
            ("session timeout", "session timeout"),
            ("token=abc", "token=[REDACTED]"),
            ("?token=abcdef1234567890", "?token=[REDACTED]"),
            ("AA:BB:CC:DD:EE:FF", "AA:BB:CC:••:••:••"),
        ]
        for src, want in cases:
            self.assertEqual(box.ctx.eval(call % json.dumps(src)), want, src)
        pgp = "-----BEGIN PGP PRIVATE KEY BLOCK-----\nVersion: x\n\nlQOYBAAA\n-----END PGP PRIVATE KEY BLOCK-----"
        self.assertEqual(box.ctx.eval(call % json.dumps(pgp)), "[REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("key " + pgp + " end")), "key [REDACTED] end")
        self.assertEqual(box.ctx.eval(call % json.dumps("-----BEGIN PGP PUBLIC KEY BLOCK-----\nlQ\n-----END PGP PUBLIC KEY BLOCK-----")),
                         "-----BEGIN PGP PUBLIC KEY BLOCK-----\nlQ\n-----END PGP PUBLIC KEY BLOCK-----")
        # Lone surrogate still dropped first; paired emoji kept.
        self.assertEqual(box.ctx.eval(call % json.dumps("a\ud83db")), "ab")
        self.assertEqual(box.ctx.eval(call % json.dumps("a\U0001F600b")), "a\U0001F600b")

    def test_pwa_preset_and_redaction_source_invariants(self):
        js = server_static("app.js")
        html = server_static("index.html")
        css = server_static("style.css")
        sw = server_static("sw.js")
        for needle in (
            'var APP_VERSION = "1.0.0";',
            "var SHORTCUT_PRESETS = [",
            "function sendPreset(action, kind) {",
            "function wireShortcutPresets() {",
            "function pinPresetChip(action, label) {",
            "wireShortcutPresets();",
            "}, 550);",
            "var REPORT_KV_SECRET =",
            "var REPORT_COOKIE_HEADER =",
            's = s.replace(REPORT_COOKIE_HEADER, "$1[REDACTED]");',
            "s = s.replace(REPORT_KV_SECRET, function (m, pre, key, sep, val) {",
            'report_redacted_note',  # keep the report note constant referenced
        ):
            if needle == "report_redacted_note":
                continue
            self.assertIn(needle, js)
        key_actions = js.split("var KEY_ACTIONS = ")[1].split(";")[0]
        for action in ("combo:shift+win+s", "combo:shift+win+left", "combo:shift+win+right", "combo:win+p"):
            self.assertIn('"%s"' % action, key_actions)
        self.assertIn('"combo:shift+win+s": "Win+Shift+S 캡처"', js)
        self.assertIn('"combo:win+p": "Win+P 화면 모드"', js)
        # The legacy bare keyword rule was replaced by the quoted-aware REPORT_KV_SECRET.
        self.assertNotIn("(token|secret|password|passwd|pwd|auth|authorization|x-padremote-token|api[_-]?key)(\\s*[:=]\\s*)([^\\s,;]+)", js)
        # Preset buttons in index.html: 11 total, 8 key (long-press pin) + 3 media.
        self.assertEqual(html.count('data-preset="'), 11)
        self.assertIn('id="quickPresets"', html)
        self.assertIn('id="monitorPresets"', html)
        self.assertEqual(html.count("class=\"preset-strip\""), 2)
        for action in ("alt_tab", "ctrl_c", "ctrl_v", "show_desktop",
                       "combo:shift+win+s", "combo:shift+win+left", "combo:shift+win+right", "combo:win+p"):
            self.assertIn('data-preset="%s" data-preset-kind="key"' % action, html)
        for action in ("prev", "play_pause", "next"):
            self.assertIn('data-preset="%s" data-preset-kind="media"' % action, html)
        self.assertIn("Win+Shift+←/→: 현재 창을 왼쪽/오른쪽 모니터로 이동", html)
        for needle in (".preset-strip {", "flex-wrap: nowrap;", "overflow-x: auto;", ".btn.preset {",
                       "flex: 0 0 auto;", "min-height: 48px;", "white-space: nowrap;",
                       ".btn.preset { font-size: 11.5px; padding: 8px 16px; }"):
            self.assertIn(needle, css)
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.1.12", sw)

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_preset_list_parity_with_android(self):
        js = server_static("app.js")
        block = js[js.index("var SHORTCUT_PRESETS = ["):]
        block = block[:block.index("];") + 2]
        box = quickjs.Context()
        box.eval(block)
        box.eval("var KEY_ACTIONS = " + js.split("var KEY_ACTIONS = ")[1].split(";")[0] + ";")
        box.eval("var MEDIA_ACTIONS = " + js.split("var MEDIA_ACTIONS = ")[1].split(";")[0] + ";")
        self.assertEqual(box.eval("SHORTCUT_PRESETS.length"), 11)
        ids = json.loads(box.eval("JSON.stringify(SHORTCUT_PRESETS.map(function(p){return p.id;}))"))
        self.assertEqual(ids, ["alt_tab", "capture", "copy", "paste", "desktop",
                               "media_prev", "media_play", "media_next", "mon_left", "mon_right", "screen_mode"])
        actions = json.loads(box.eval("JSON.stringify(SHORTCUT_PRESETS.map(function(p){return p.action;}))"))
        self.assertEqual(actions, ["alt_tab", "combo:shift+win+s", "ctrl_c", "ctrl_v", "show_desktop",
                                   "prev", "play_pause", "next",
                                   "combo:shift+win+left", "combo:shift+win+right", "combo:win+p"])
        self.assertEqual(box.eval("SHORTCUT_PRESETS.filter(function(p){return p.kind === 'key';}).length"), 8)
        self.assertEqual(box.eval("SHORTCUT_PRESETS.filter(function(p){return p.kind === 'media';}).length"), 3)
        self.assertEqual(box.eval("SHORTCUT_PRESETS.filter(function(p){return p.kind === 'key' && KEY_ACTIONS.indexOf(p.action) < 0;}).length"), 0)
        self.assertEqual(box.eval("SHORTCUT_PRESETS.filter(function(p){return p.kind === 'media' && MEDIA_ACTIONS.indexOf(p.action) < 0;}).length"), 0)
        # The Android ShortcutPresets lists exactly the same actions (PWA/Android parity).
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "ShortcutPresets.java"),
                  "r", encoding="utf-8") as f:
            java = f.read()
        for a in actions:
            self.assertIn('"%s"' % a, java)
        for combo in ("combo:shift+win+s", "combo:shift+win+left", "combo:shift+win+right", "combo:win+p"):
            self.assertIn('public static final String', java)
            self.assertIn('"%s"' % combo, java)

    def test_pc_server_accepts_preset_combos_and_media(self):
        backend = FakeBackend()
        headers = {"X-PadRemote-Token": TOKEN}
        for action in ("alt_tab", "ctrl_c", "ctrl_v", "show_desktop",
                       "combo:shift+win+s", "combo:shift+win+left", "combo:shift+win+right", "combo:win+p"):
            code, body = core.dispatch(backend, "POST", "/api/key", headers, json.dumps({"action": action}), TOKEN)
            self.assertEqual(code, 200, action)
            self.assertTrue(body.get("ok"), action)
            self.assertEqual(backend.calls[-1], ("key", action))
        for action in ("prev", "play_pause", "next"):
            code, body = core.dispatch(backend, "POST", "/api/media", headers, json.dumps({"action": action}), TOKEN)
            self.assertEqual(code, 200, action)
            self.assertEqual(backend.calls[-1], ("media", action))
        self.assertEqual(core.parse_combo_action("combo:shift+win+s"), ["shift", "win", "s"])
        self.assertEqual(core.parse_combo_action("combo:shift+win+left"), ["shift", "win", "left"])
        self.assertEqual(core.parse_combo_action("combo:shift+win+right"), ["shift", "win", "right"])
        self.assertEqual(core.parse_combo_action("combo:win+p"), ["win", "p"])
        self.assertEqual(core.parse_combo_action("combo:win+shift+p"), ["win", "shift", "p"])
        # Anything outside the existing combo tables is still refused with 400 bad_action.
        for bad in ("combo:shift+win+printscreen", "combo:shift+win+ctrl+alt+s+1", "combo:win+shift+q+x",
                    "combo:shift+win+", "combo:shift+win+bb"):
            code, _ = core.dispatch(backend, "POST", "/api/key", headers, json.dumps({"action": bad}), TOKEN)
            self.assertEqual(code, 400, bad)
        self.assertIn("combos", core.CAPABILITIES)

    def test_win_backend_preset_combo_events(self):
        saved = (win._user32, win._kernel32, win._powrprof, win.time)
        u = FakeUser32()
        k = FakeKernel32()
        p = FakePowrprof()
        win._user32, win._kernel32, win._powrprof = u, k, p
        win.time = types.SimpleNamespace(sleep=lambda _s: None)
        try:
            b = win.WindowsBackend()

            def events():
                out = []
                for call in u.calls:
                    if call[0] == "send":
                        out.extend(call[3])
                return out

            cases = [
                ("combo:shift+win+s", [(0x10, 0), (0x5B, 0), (0x53, 0), (0x53, 2), (0x5B, 2), (0x10, 2)]),
                ("combo:shift+win+left", [(0x10, 0), (0x5B, 0), (0x25, 0), (0x25, 2), (0x5B, 2), (0x10, 2)]),
                ("combo:shift+win+right", [(0x10, 0), (0x5B, 0), (0x27, 0), (0x27, 2), (0x5B, 2), (0x10, 2)]),
                ("combo:win+p", [(0x5B, 0), (0x50, 0), (0x50, 2), (0x5B, 2)]),
            ]
            for action, want in cases:
                u.calls.clear()
                b.key(action)
                self.assertEqual([(e[1], e[3]) for e in events()], want, action)
            u.calls.clear()
            b.key("alt_tab")
            self.assertEqual([(e[1], e[3]) for e in events()], [(0x12, 0), (0x09, 0), (0x09, 2), (0x12, 2)])
            u.calls.clear()
            b.key("show_desktop")
            self.assertEqual([(e[1], e[3]) for e in events()], [(0x5B, 0), (0x44, 0), (0x44, 2), (0x5B, 2)])
            for name in ("shift", "win", "s", "p", "left", "right"):
                self.assertIn(name, win.VK)
        finally:
            win._user32, win._kernel32, win._powrprof, win.time = saved

    def test_status_and_release_metadata_0113(self):
        self.assertEqual(core.VERSION, "1.0.0")
        backend = FakeBackend()
        headers = {"X-PadRemote-Token": TOKEN}
        code, body = core.dispatch(backend, "GET", "/api/status", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["version"], "1.0.0")
        self.assertEqual(body["serverVersion"], "1.0.0")
        code, body = core.dispatch(backend, "GET", "/api/ping", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["serverVersion"], "1.0.0")
        self.assertTrue(body["pong"])
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn('const CACHE = "padremote-v0.1.12";', sw)
        js = server_static("app.js")
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        for name in ("CHANGELOG.md", "README.md", "docs/README.en.md", "docs/README.zh-CN.md",
                     "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("v1.0.0", text, name)
            if name != "CHANGELOG.md":
                self.assertIn("PadRemote-1.0.0.apk", text, name)
                self.assertIn("versionCode 54", text, name)
        with open(os.path.join(root, "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        self.assertIn("v1.0.0", notes)
        self.assertNotIn("__APK_SHA__", notes)
        with open(os.path.join(root, "CHANGELOG.md"), "r", encoding="utf-8") as f:
            self.assertIn("## 변경점 (v1.0.0)", f.read())
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            readme = f.read()
        self.assertIn("## v1.0.0 additions", readme)
        self.assertIn("PadRemote-1.0.0.apk", readme)
        with open(os.path.join(root, "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)


# ------------------------------------------------------------------ v1.0.0 regression tests


class V0114AuditTests(unittest.TestCase):
    """v1.0.0: connection quality one-liner + failure hints + quick reconnect (Android/PWA),
    typical-latency baseline note (RustDesk/Remotle benchmark), prefixed secret-key redaction,
    AppUpdater strict JSON types, finite numbers and strict comma grammar, PWA recovery RTT fix."""

    def _quality_js(self):
        js = server_static("app.js")
        start = js.index("// ------------------------------------------------------------------ connection quality (v0.1.14)")
        end = js.index("function paintPill(el, label, state)")
        return js[start:end]

    def _report_js(self):
        js = server_static("app.js")
        start = js.index("function reportMaskHost(host) {")
        end = js.index("function reportNetText()")
        return js[start:end]

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_quality_functions(self):
        ctx = quickjs.Context()
        ctx.eval("var rttSamples = [];")
        ctx.eval(self._quality_js())

        def ev(expr):
            return ctx.eval(expr)

        for ms, want in [(-1, "unknown"), (-50, "unknown"), (0, "good"), (40, "good"),
                         (41, "fair"), (120, "fair"), (121, "slow"), (300, "slow"), (60000, "slow")]:
            self.assertEqual(ev("qualityBucket(%d)" % ms), want, ms)
        self.assertEqual(ev("qualityLabel(12)"), "양호")
        self.assertEqual(ev("qualityLabel(85)"), "보통")
        self.assertEqual(ev("qualityLabel(210)"), "느림")
        self.assertEqual(ev("qualityLabel(-1)"), "측정 안 됨")
        self.assertEqual(ev("qualitySummary(12)"), "12ms · 양호")
        self.assertEqual(ev("qualitySummary(85)"), "85ms · 보통")
        self.assertEqual(ev("qualitySummary(210)"), "210ms · 느림")
        self.assertEqual(ev("qualitySummary(-1)"), "측정 중…")
        self.assertEqual(ev("qualitySummary(NaN)"), "측정 중…")
        self.assertEqual(ev("qualitySummary(999999)"), "60000ms · 느림")
        # Typical = lower median of the valid samples, needs 2 samples.
        self.assertEqual(ev("qualityTypical([])"), -1)
        self.assertEqual(ev("qualityTypical([12])"), -1)
        self.assertEqual(ev("qualityTypical([12, 30, 14])"), 14)
        self.assertEqual(ev("qualityTypical([10, 20, 30, 40])"), 20)
        self.assertEqual(ev("qualityTypical([12, -1, 100, 14, 13])"), 13)
        self.assertTrue(ev("qualitySlowerThanUsual(52, [12, 12])"))
        self.assertFalse(ev("qualitySlowerThanUsual(51, [12, 12])"))
        self.assertFalse(ev("qualitySlowerThanUsual(9, [4, 4])"))
        self.assertEqual(ev("qualityBaselineNote(13, [12])"), "")
        self.assertEqual(ev("qualityBaselineNote(13, [12, 13])"), "평소 12ms (12~13ms · 흔들림 1ms · 표본 2개)")
        self.assertEqual(ev("qualityBaselineNote(210, [12, 14, 13])"), "평소보다 느림 (평소 13ms · 12~14ms · 흔들림 2ms · 표본 3개)")
        self.assertEqual(ev("qualityConnectedLine(12, [12])"), "12ms · 양호")
        self.assertEqual(ev("qualityConnectedLine(13, [12, 13])"), "13ms · 양호 · 평소 12ms (12~13ms · 흔들림 1ms · 표본 2개)")
        self.assertEqual(ev("qualityConnectedLine(210, [12, 14, 13])"), "210ms · 느림 · 평소보다 느림 (평소 13ms · 12~14ms · 흔들림 2ms · 표본 3개)")
        # Failure hints match the Android Lang strings.
        hints = {
            "unauthorized": "토큰이 올바르지 않음 — 새 토큰 입력",
            "timeout": "응답 없음 — PC 절전·방화벽·같은 Wi‑Fi 확인",
            "refused": "연결 거부 — PC 서버 실행·방화벽 확인",
            "unknown_host": "PC 주소를 찾을 수 없음 — IP·같은 Wi‑Fi 확인",
            "http": "PC 서버 오류 — 잠시 후 재시도",
            "http_503": "PC 서버 오류 — 잠시 후 재시도",
            "too_many": "PC 서버 오류 — 잠시 후 재시도",
            "too_many_attempts": "PC 서버 오류 — 잠시 후 재시도",
            "network": "연결할 수 없음 — 같은 Wi‑Fi·PC 절전·방화벽 확인",
            "": "연결할 수 없음 — 같은 Wi‑Fi·PC 절전·방화벽 확인",
            "something_else": "연결할 수 없음 — 같은 Wi‑Fi·PC 절전·방화벽 확인",
        }
        for tag, want in hints.items():
            self.assertEqual(ev("qualityHint(%s)" % json.dumps(tag)), want, tag)
        self.assertEqual(ev("qualityLine(false, -1, [], 'timeout')"), hints["timeout"])
        self.assertEqual(ev("qualityLine(true, 12, [], 'timeout')"), "12ms · 양호")
        # Sample ring keeps the 5 newest valid samples and ignores / clamps bad input.
        ev("recordRttSample(-5); recordRttSample(NaN);")
        self.assertEqual(ev("rttSamples.length"), 0)
        ev("for (var i = 1; i <= 7; i++) recordRttSample(i);")
        self.assertEqual(json.loads(ev("JSON.stringify(rttSamples)")), [3, 4, 5, 6, 7])
        ev("recordRttSample(999999);")
        self.assertEqual(json.loads(ev("JSON.stringify(rttSamples)")), [4, 5, 6, 7, 60000])

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_quality_ui_quick_retry_and_offline_hint(self):
        now_ms = int(time.time() * 1000)
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890",
                "connected": True, "pcName": "HOME-PC", "serverVersion": "1.0.0",
                "serverCompat": "ok", "lastOkAt": now_ms - 60000, "lastFailAt": 0, "lastFailTag": ""}
        box = PwaSandbox(conn, fetch_queue=[{"status": 200, "data": {"ok": True, "name": "HOME-PC"}}])
        box.drain()
        self.assertEqual(box.el("padQuality")["text"], "0ms · 양호")
        self.assertFalse(box.el("padQuality")["hidden"])
        self.assertFalse(box.el("padQualityRow")["hidden"])
        self.assertTrue(box.el("padQuickRetry")["hidden"])
        self.assertEqual(box.el("connQuality")["text"], "0ms · 양호")
        self.assertFalse(box.el("connQuality")["hidden"])

        # Not configured: no quality line, no quick retry.
        empty = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
        empty.drain()
        self.assertTrue(empty.el("padQualityRow")["hidden"])
        self.assertEqual(empty.el("padQuality")["text"], "")
        self.assertTrue(empty.el("padQuickRetry")["hidden"])
        self.assertTrue(empty.el("connQuality")["hidden"])

        # Failure: boot ping gets 401 -> token hint + 빠른 재연결 shown on both cards; clicking the
        # quick retry runs one-tap recovery (ping + status answered 200) and reconnects.
        bad = PwaSandbox(
            {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890",
             "connected": False, "error": "timeout", "lastFailTag": "timeout", "lastOkAt": 0,
             "lastFailAt": now_ms - 5000},
            fetch_queue=[
                {"status": 401, "data": {"ok": False, "error": "unauthorized"}},
                {"status": 200, "data": {"ok": True, "pong": True, "serverVersion": "1.0.0"}},
                {"status": 200, "data": {"ok": True, "name": "HOME-PC", "version": "1.0.0"}},
            ])
        bad.drain()
        self.assertEqual(bad.el("padQuality")["text"], "토큰이 올바르지 않음 — 새 토큰 입력")
        self.assertFalse(bad.el("padQuality")["hidden"])
        self.assertFalse(bad.el("padQualityRow")["hidden"])
        self.assertFalse(bad.el("padQuickRetry")["hidden"])
        self.assertEqual(bad.el("padQuickRetry")["text"], "빠른 재연결")
        self.assertEqual(bad.el("connQuality")["text"], "토큰이 올바르지 않음 — 새 토큰 입력")
        bad.click("padQuickRetry:click")
        self.assertEqual(bad.el("padQuality")["text"], "0ms · 양호")
        self.assertTrue(bad.el("padQuickRetry")["hidden"])
        self.assertEqual(bad.el("toast")["text"], "다시 연결됐어요")
        self.assertTrue(bad.stored("conn")["connected"])
        self.assertEqual(bad.stored("conn")["error"], "")
        # The successful recovery sample is recorded (rttSamples has one "0").
        self.assertEqual(bad.stored("conn")["lastFailTag"], "")
        # Disconnect clears the typical-latency samples: after reconnecting once, the line has no
        # stale "평소" note from the previous session.
        bad.click("connDisconnect:click")
        self.assertEqual(bad.el("padQuality")["text"], "")
        self.assertTrue(bad.el("padQualityRow")["hidden"])

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_redacts_prefixed_secret_keys(self):
        box = quickjs.Context()
        box.eval(self._report_js())
        call = "reportRedactSecrets(%s)"
        cases = [
            ("access_token=abc123", "access_token=[REDACTED]"),
            ("refresh_token=def456", "refresh_token=[REDACTED]"),
            ("client_secret=ghi789", "client_secret=[REDACTED]"),
            ("id_token=zzz", "id_token=[REDACTED]"),
            ("my_password=hunter2", "my_password=[REDACTED]"),
            ("x-api-key=abc", "x-api-key=[REDACTED]"),
            ("x-session-id: sess-123", "x-session-id: [REDACTED]"),
            ("X-Api-Key: k-123", "X-Api-Key: [REDACTED]"),
            ("my_access_token=topsecret", "my_access_token=[REDACTED]"),
            ('{"client_secret":"ghi789","id_token":"zzz"}', '{"client_secret":"[REDACTED]","id_token":"[REDACTED]"}'),
            ("access_token=abc123&refresh_token=def456&client_secret=ghi789&id_token=zzz",
             "access_token=[REDACTED]&refresh_token=[REDACTED]&client_secret=[REDACTED]&id_token=[REDACTED]"),
            ("http://x/?access_token=abc123&x=1", "http://x/?access_token=[REDACTED]&x=1"),
            ("session timeout", "session timeout"),
            ('{"ok":1} plain text', '{"ok":1} plain text'),
            ("token=abc", "token=[REDACTED]"),
            ("token:\nplain next line", "token:\nplain next line"),
            ("password=hunter2", "password=[REDACTED]"),
            ('"password":"hunter2"', '"password":"[REDACTED]"'),
        ]
        for src, want in cases:
            self.assertEqual(box.eval(call % json.dumps(src)), want, src)

    def test_pwa_and_android_quality_source_parity(self):
        js = server_static("app.js")
        html = server_static("index.html")
        css = server_static("style.css")
        sw = server_static("sw.js")
        for needle in (
            'var APP_VERSION = "1.0.0";',
            "var QUALITY_GOOD_MAX_MS = 40, QUALITY_FAIR_MAX_MS = 120, QUALITY_MAX_SAMPLES = 5;",
            "var QUALITY_MIN_BASELINE = 2, QUALITY_SPIKE_MIN_DELTA_MS = 40;",
            "function qualityBucket(ms)", "function qualityLabel(ms)", "function qualitySummary(ms)",
            "function qualityValidSamples(samples)", "function qualityTypical(samples)",
            "function qualitySlowerThanUsual(ms, samples)", "function qualityBaselineNote(ms, samples)",
            "function qualityConnectedLine(ms, samples)", "function qualityHint(tag)",
            "function qualityLine(connected, ms, samples, tag)", "function recordRttSample(ms)",
            'recordRttSample(rttMs);',
            '$("padQuality").textContent = q;', '$("connQuality").textContent = q;',
            '$("padQuickRetry").hidden = !showQuickRetry;',
            'var qTag = conn.error || conn.lastFailTag || "";',
            'var showQuickRetry = configured() && state !== "on" && !!qTag;',
            'conn.lastFailTag = "";',
            '$("padQuickRetry").textContent = recoveryBusy ? "복구 확인 중…" : "빠른 재연결";',
            '$("padQuickRetry").addEventListener("click", function () { runOneTapRecovery(); });',
            'var REPORT_KV_SECRET = /(^|[^A-Za-z0-9])((?:[a-z0-9]+[_-])*(?:(?:access|refresh',
            "function (m, pre, key, sep, val) {",
        ):
            self.assertIn(needle, js, needle)
        # No lookbehind in the PWA regex (older Safari would fail to parse the whole script).
        kv_line = [ln for ln in js.split("\n") if ln.strip().startswith("var REPORT_KV_SECRET =")][0]
        self.assertNotIn("(?<!", kv_line)
        self.assertNotIn("/\\b(token|secret|password|passwd|pwd|auth|authorization|x-padremote-token", js)
        # Recovery RTT now times only /api/status.
        rec = js[js.index("function runOneTapRecovery() {"):]
        rec = rec[:rec.index("function setConnState(")]
        self.assertIn("statusMs: Math.max(0, Math.round(Number(s.ms) || 0))", rec)
        self.assertIn("rttMs = Math.max(0, Math.round(res.statusMs));", rec)
        self.assertNotIn(") - t0)", rec)
        for needle in ('id="padQualityRow"', 'id="padQuality"', 'id="padQuickRetry"', 'id="connQuality"',
                       'class="btn tonal quality-retry"', 'role="status" aria-live="polite"'):
            self.assertIn(needle, html, needle)
        for needle in (
            ".quality-row { display: flex; flex-direction: column; align-items: flex-start; gap: 8px;",
            ".quality-row[hidden] { display: none; }",
            ".quality-line { margin: 0; color: var(--text-2); font-size: 12px; line-height: 1.35; overflow-wrap: anywhere; }",
            ".quality-line[hidden] { display: none; }",
            ".btn.quality-retry { min-height: 48px; padding: 8px 16px; font-size: 12.5px; }",
            ".btn.quality-retry[hidden] { display: none; }",
            ".btn.quality-retry { font-size: 12px; padding: 8px 16px; }",
        ):
            self.assertIn(needle, css, needle)
        small = css[css.index("@media (max-width: 360px) {"):]
        self.assertIn(".btn.quality-retry { font-size: 12px; padding: 8px 16px; }", small)
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.1.13", sw)
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "ConnectionQuality.java"),
                  "r", encoding="utf-8") as f:
            java = f.read()
        for needle in ("GOOD_MAX_MS = 40", "FAIR_MAX_MS = 120", "MAX_SAMPLES = 5", "MIN_BASELINE = 2",
                       "SPIKE_MIN_DELTA_MS = 40", "public static String bucket(int rttMs)",
                       "public static String summary(int rttMs)", "public static List<Integer> addSample(",
                       "public static int typicalMs(", "public static String hint(String errorTag)",
                       "public static String line(boolean connected, int rttMs, List<Integer> samples, String errorTag)"):
            self.assertIn(needle, java, needle)
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "MainActivity.java"),
                  "r", encoding="utf-8") as f:
            main = f.read()
        for needle in (
            "ConnectionQuality.line(connected, rttMs, rttSamples, lastErrorTag)",
            "private void recordRttSample(int ms)",
            'out.putIntegerArrayList("rttSamples"',
            'state.getIntegerArrayList("rttSamples")',
            "badgeQualityView = quality;", "connQualityView = Views.caption(more, qualityLine());",
            "applyQualityText(badgeQualityView);", "applyQualityText(connQualityView);",
            'Lang.t("quality_retry_btn")', "quality.setMaxLines(3);",
            "statusArea.setContentDescription(",
        ):
            self.assertIn(needle, main, needle)
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "Lang.java"),
                  "r", encoding="utf-8") as f:
            lang = f.read()
        for key in ("quality_good", "quality_fair", "quality_slow", "quality_unknown", "quality_measuring",
                    "quality_line", "quality_typical", "quality_spike", "quality_hint_token",
                    "quality_hint_timeout", "quality_hint_refused", "quality_hint_host",
                    "quality_hint_network", "quality_hint_http", "quality_retry_btn"):
            self.assertIn('row("%s",' % key, lang, key)
        self.assertIn("ConnectionQuality.java", open(os.path.join(SERVER_DIR, "..", "tests", "run-tests.sh"),
                                                     "r", encoding="utf-8").read())

    def test_server_version_and_release_metadata_0114(self):
        self.assertEqual(core.VERSION, "1.0.0")
        backend = FakeBackend()
        headers = {"X-PadRemote-Token": TOKEN}
        code, body = core.dispatch(backend, "GET", "/api/status", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["version"], "1.0.0")
        self.assertEqual(body["serverVersion"], "1.0.0")
        code, body = core.dispatch(backend, "GET", "/api/ping", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["serverVersion"], "1.0.0")
        self.assertTrue(body["pong"])
        self.assertIn("ping", core.CAPABILITIES)
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn('const CACHE = "padremote-v0.1.13";', sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        with open(os.path.join(root, "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertEqual(manifest.count("<activity-alias"), 5)
        with open(os.path.join(root, "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        self.assertIn("ConnectionQuality", notes)
        self.assertIn("12ms", notes)
        self.assertNotIn("__APK_SHA__", notes)
        for name in ("CHANGELOG.md", "README.md", "docs/README.en.md", "docs/README.zh-CN.md",
                     "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("v1.0.0", text, name)
            if name != "CHANGELOG.md":
                self.assertIn("PadRemote-1.0.0.apk", text, name)
                self.assertIn("versionCode 54", text, name)
        # README was streamlined (doc commit) — the feature history lives in CHANGELOG.
        with open(os.path.join(root, "CHANGELOG.md"), "r", encoding="utf-8") as f:
            history = f.read()
        self.assertIn("ConnectionQuality", history)
        self.assertIn("12ms", history)
        with open(os.path.join(root, "CHANGELOG.md"), "r", encoding="utf-8") as f:
            self.assertIn("## 변경점 (v1.0.0)", f.read())
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            readme = f.read()
        self.assertIn("## v1.0.0 additions", readme)
        self.assertIn("PadRemote-1.0.0.apk", readme)


class V0115AuditTests(unittest.TestCase):
    """v1.0.0: latency range / jitter / sample count, pinned shortcut chip management,
    lowerCamelCase secret redaction, digit-less version tags, api() RTT timing."""

    def _quality_js(self):
        js = server_static("app.js")
        start = js.index("// ------------------------------------------------------------------ connection quality (v0.1.14)")
        end = js.index("function paintPill(el, label, state)")
        return js[start:end]

    def _report_js(self):
        js = server_static("app.js")
        start = js.index("function reportMaskHost(host) {")
        end = js.index("function reportNetText()")
        return js[start:end]

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_quality_range_jitter_and_number_only_samples(self):
        ctx = quickjs.Context()
        ctx.eval("var rttSamples = [];")
        ctx.eval(self._quality_js())
        ev = ctx.eval
        self.assertEqual(ev("qualityMin([12, 8, 19])"), 8)
        self.assertEqual(ev("qualityMax([12, 8, 19])"), 19)
        self.assertEqual(ev("qualityMin(null)"), -1)
        self.assertEqual(ev("qualityMax([-1, -2])"), -1)
        self.assertEqual(ev("qualityJitter([12, 13, 14])"), 1)
        self.assertEqual(ev("qualityJitter([10, 20, 30])"), 10)
        self.assertEqual(ev("qualityJitter([12])"), -1)
        self.assertEqual(ev("qualityJitter(null)"), -1)
        self.assertEqual(ev("qualityBaselineNote(12, [8, 12, 19, 12, 12])"),
                         "평소 12ms (8~19ms · 흔들림 5ms · 표본 5개)")
        self.assertEqual(ev("qualityConnectedLine(12, [8, 12, 19, 12, 12])"),
                         "12ms · 양호 · 평소 12ms (8~19ms · 흔들림 5ms · 표본 5개)")
        self.assertEqual(ev("qualityConnectedLine(12, [12])"), "12ms · 양호")
        self.assertEqual(ev("qualityBaselineNote(210, [12, 14, 13])"),
                         "평소보다 느림 (평소 13ms · 12~14ms · 흔들림 2ms · 표본 3개)")
        # v1.0.0 fix: Number(null) / Number("") / booleans are NOT samples (Android parity).
        self.assertEqual(json.loads(ev("JSON.stringify(qualityValidSamples([null, '', true, false, 12, '13', 14]))")), [12, 14])
        ev("recordRttSample(null); recordRttSample(''); recordRttSample(true); recordRttSample(undefined);")
        self.assertEqual(ev("rttSamples.length"), 0)
        ev("recordRttSample(12); recordRttSample(14);")
        self.assertEqual(json.loads(ev("JSON.stringify(rttSamples)")), [12, 14])
        ev("recordRttSample(999999);")
        self.assertEqual(json.loads(ev("JSON.stringify(rttSamples)")), [12, 14, 60000])
        before = json.loads(ev("JSON.stringify(rttSamples)"))
        ev("recordRttSample(-3); recordRttSample(NaN); recordRttSample(null);")
        self.assertEqual(json.loads(ev("JSON.stringify(rttSamples)")), before)
        self.assertEqual(ev("qualityBucket(null)"), "unknown")
        self.assertEqual(ev("qualitySummary(null)"), "측정 중…")
        self.assertEqual(ev("qualityBucket(undefined)"), "unknown")

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_rtt_is_measured_inside_api_fetch_json_only(self):
        now_ms = int(time.time() * 1000)
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890",
                "connected": True, "pcName": "HOME-PC", "serverVersion": "1.0.0",
                "serverCompat": "ok", "lastOkAt": now_ms - 60000, "lastFailAt": 0, "lastFailTag": ""}
        ctx = quickjs.Context()
        ctx.eval(PWA_PRELUDE)
        ctx.eval("__store['padremote.conn'] = " + json.dumps(json.dumps(conn)) + ";")
        # Controlled clock: fetch adds 7 ms, JSON parse adds 2 ms, UI work adds 0 ms. app.js runs
        # boot() → startPing() → pingNow() → api('/api/status') with this fetch.
        ctx.eval("var __clock = 1000;")
        ctx.eval("performance.now = function(){ return __clock; };")
        ctx.eval(
            "fetch = function(path, opts){ __clock += 7; return Promise.resolve({ok:true, status:200, "
            "json:function(){ __clock += 2; return Promise.resolve({ok:true, name:'HOME-PC', serverVersion:'1.0.0'}); }}); };")
        ctx.eval(server_static("app.js"))
        for _ in range(100):
            if not ctx.execute_pending_job():
                break
        self.assertEqual(ctx.eval("__els['padQuality'].textContent"), "9ms · 양호")
        self.assertEqual(ctx.eval("__clock"), 1009)  # exactly one fetch (7) + one JSON parse (2)
        self.assertTrue(ctx.eval("JSON.parse(__store['padremote.conn']).connected"))

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_pinned_chip_status_and_reset_all(self):
        now_ms = int(time.time() * 1000)
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890",
                "connected": True, "pcName": "HOME-PC", "serverVersion": "1.0.0",
                "serverCompat": "ok", "lastOkAt": now_ms - 60000, "lastFailAt": 0, "lastFailTag": ""}
        store = {
            "urlChips": [{"label": "메일", "url": "https://mail.example/"}],
            "keyChips": [{"label": "Enter", "action": "enter"}, {"label": "Esc", "action": "esc"},
                         {"label": "저장", "action": "ctrl_s"}],
        }
        box = PwaSandbox(conn, store=store)
        box.drain()
        self.assertEqual(box.el("keyChipStatus")["text"], "고정한 단축키 3/8 · 순서: Enter → Esc → 저장")
        self.assertFalse(box.el("keyChipStatus")["hidden"])
        self.assertFalse(box.el("keyChipManage")["hidden"])
        # Reset asks through the opaque confirm dialog; cancel keeps the chips.
        box.click("keyChipReset:click")
        self.assertFalse(box.el("confirmBackdrop")["hidden"])
        self.assertEqual(box.el("confirmTitle")["text"], "단축키 칩을 모두 초기화할까요?")
        self.assertIn("3개", box.el("confirmBody")["text"])
        self.assertEqual(box.el("confirmOk")["text"], "초기화")
        box.click("confirmCancel:click")
        self.assertTrue(box.el("confirmBackdrop")["hidden"])
        self.assertEqual(len(box.stored("keyChips")), 3)
        # Confirm clears only the shortcut chips; URL chips stay; status/manage hidden again.
        box.click("keyChipReset:click")
        box.click("confirmOk:click")
        self.assertEqual(box.stored("keyChips"), [])
        self.assertEqual(len(box.stored("urlChips")), 1)
        self.assertTrue(box.el("keyChipManage")["hidden"])
        self.assertTrue(box.el("keyChipStatus")["hidden"])
        self.assertEqual(box.el("keyChipStatus")["text"], "")
        self.assertTrue(box.el("confirmBackdrop")["hidden"])
        self.assertIn("모두 해제", box.el("toast")["text"])
        # Empty state: no status line, no manage row.
        empty = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
        empty.drain()
        self.assertTrue(empty.el("keyChipStatus")["hidden"])
        self.assertTrue(empty.el("keyChipManage")["hidden"])

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_redacts_lower_camel_case_secret_keys(self):
        box = quickjs.Context()
        box.eval(self._report_js())
        call = "reportRedactSecrets(%s)"
        cases = [
            ("accessToken=a1", "accessToken=[REDACTED]"),
            ("refreshToken=r1", "refreshToken=[REDACTED]"),
            ("clientSecret=s1", "clientSecret=[REDACTED]"),
            ("idToken=i1", "idToken=[REDACTED]"),
            ("myPassword=p1", "myPassword=[REDACTED]"),
            ("sessionId=z1", "sessionId=[REDACTED]"),
            ("xApiKey: k1", "xApiKey: [REDACTED]"),
            ("privateKey=pk1", "privateKey=[REDACTED]"),
            ("clientSecret = 'abc def'", "clientSecret = '[REDACTED]'"),
            ('{"accessToken":"abc123","refreshToken":"r1"}',
             '{"accessToken":"[REDACTED]","refreshToken":"[REDACTED]"}'),
            ('{"sessionId":"zz"}', '{"sessionId":"[REDACTED]"}'),
            ('{"clientSecret":"ghi789","idToken":"zzz"}',
             '{"clientSecret":"[REDACTED]","idToken":"[REDACTED]"}'),
            ("mytoken=5", "mytoken=5"),
            ("privacy key note", "privacy key note"),
            ("tokenize this input", "tokenize this input"),
            ("cookie recipe", "cookie recipe"),
            ("access_token=abc123", "access_token=[REDACTED]"),
            ("x-api-key=abc", "x-api-key=[REDACTED]"),
            ('"password":"hunter2"', '"password":"[REDACTED]"'),
        ]
        for src, want in cases:
            self.assertEqual(box.eval(call % json.dumps(src)), want, src)

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_server_version_token_validation(self):
        ctx = quickjs.Context()
        js = server_static("app.js")
        start = js.index("  function compareServerVersions(a, b) {")
        end = js.index("  function setServerCompat(version, state) {")
        ctx.eval("var conn = { serverVersion: '', serverCompat: '' };")
        ctx.eval("var MIN_SERVER_COMPAT = '0.0.6';")
        ctx.eval(js[start:js.index("  function noteServerVersion(data) {")])
        ctx.eval(js[js.index("  function noteServerVersion(data) {"):js.index("  /** One GET /api/ping probe:")])
        ctx.eval("var __saved = 0; function saveConn(){ __saved++; } function renderConnUI(){} function setServerCompat(a,b){ conn.serverVersion=a; conn.serverCompat=b; }")
        ctx.eval("noteServerVersion({ serverVersion: 'v' });")
        self.assertEqual(ctx.eval("conn.serverVersion"), "")
        self.assertEqual(ctx.eval("conn.serverCompat"), "unknown")
        ctx.eval("conn.serverCompat = ''; noteServerVersion({ serverVersion: 'vv' });")
        self.assertEqual(ctx.eval("conn.serverCompat"), "unknown")
        ctx.eval("conn.serverCompat = ''; noteServerVersion({ serverVersion: 'v-' });")
        self.assertEqual(ctx.eval("conn.serverCompat"), "unknown")
        ctx.eval("conn.serverCompat = ''; noteServerVersion({ serverVersion: 'v.' });")
        self.assertEqual(ctx.eval("conn.serverCompat"), "unknown")
        ctx.eval("noteServerVersion({ serverVersion: 'v1.0.0' });")
        self.assertEqual(ctx.eval("conn.serverVersion"), "1.0.0")
        self.assertEqual(ctx.eval("conn.serverCompat"), "ok")
        ctx.eval("conn.serverVersion = ''; conn.serverCompat = ''; noteServerVersion({ version: '0.0.5' });")
        self.assertEqual(ctx.eval("conn.serverCompat"), "outdated")

    def test_v0115_source_parity_and_release_metadata(self):
        js = server_static("app.js")
        html = server_static("index.html")
        css = server_static("style.css")
        sw = server_static("sw.js")
        for needle in (
            'var APP_VERSION = "1.0.0";',
            "function qualityMin(samples)", "function qualityMax(samples)", "function qualityJitter(samples)",
            'if (typeof raw !== "number" || !isFinite(n) || n < 0) continue;',
            'if (typeof ms !== "number") return;',
            'typeof ms !== "number" || !isFinite(n) || n < 0',
            "ms: rtt }", "Number(r.ms) || 0", "r.ms = Math.max(0, Math.round(",
            "statusMs: Math.max(0, Math.round(Number(s.ms) || 0))",
            "var REPORT_CAMEL_SECRET =", "s = s.replace(REPORT_CAMEL_SECRET,",
            "function isServerVersionToken(v)", 'if (sv && !isServerVersionToken(sv)) sv = "";',
            "var pendingConfirm = null;", "function openConfirmDialog(titleText, bodyText, okLabel, onOk)",
            'var statusEl = $("keyChipStatus");', '$("keyChipManage").hidden = !keyChips.length',
            'if ($("keyChipReset")) {', "openConfirmDialog(", "keyChips = [];",
            "단축키 칩을 모두 초기화할까요?", "단축키 칩을 모두 해제했어요",
        ):
            self.assertIn(needle, js, needle)
        # PWA camelCase regex has no lookbehind (older Safari) and runs before REPORT_KV_SECRET.
        camel_line = [ln for ln in js.split("\n") if ln.strip().startswith("var REPORT_CAMEL_SECRET =")][0]
        self.assertNotIn("(?<!", camel_line)
        self.assertLess(js.index("s = s.replace(REPORT_CAMEL_SECRET,"), js.index("s = s.replace(REPORT_KV_SECRET,"))
        for needle in ('id="keyChipStatus"', 'id="keyChipManage"', 'id="keyChipReset"',
                       'class="caption chip-status"'):
            self.assertIn(needle, html, needle)
        for needle in (
            ".chip-status { margin: 8px 0 0; overflow-wrap: anywhere; }",
            ".chip-status[hidden] { display: none; }",
            ".chip-manage { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }",
            ".chip-manage[hidden] { display: none; }",
            ".chip-manage .btn { min-height: 48px; }",
            ".chip-manage .btn { flex: 1 1 auto; }",
        ):
            self.assertIn(needle, css, needle)
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertNotIn("padremote-v0.1.14", sw)
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "DiagnosticReport.java"),
                  "r", encoding="utf-8") as f:
            diag = f.read()
        self.assertIn("private static final Pattern CAMEL_SECRET_PAIR", diag)
        self.assertLess(diag.index("CAMEL_SECRET_PAIR.matcher(s)"), diag.index("KEY_VALUE_SECRET.matcher(s)"))
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "AppUpdater.java"),
                  "r", encoding="utf-8") as f:
            updater = f.read()
        for needle in ("public static boolean isVersionToken(String version)",
                       "if (!isVersionToken(tag)) return null;",
                       "if (!canonicalReleaseTag(t)) return null;",
                       'if (!isVersionToken(version)) return "";'):
            self.assertIn(needle, updater, needle)
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "RemoteProtocol.java"),
                  "r", encoding="utf-8") as f:
            protocol = f.read()
        self.assertIn('if (!AppUpdater.isVersionToken(v)) return "";', protocol)
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "ConnectionQuality.java"),
                  "r", encoding="utf-8") as f:
            quality = f.read()
        for needle in ("public static int minMs(", "public static int maxMs(", "public static int jitterMs(",
                       "public static int sampleCount(", "quality_typical_range", "quality_spike_range"):
            self.assertIn(needle, quality, needle)
        with open(os.path.join(SERVER_DIR, "..", "src", "dev", "warage", "padremote", "MainActivity.java"),
                  "r", encoding="utf-8") as f:
            main = f.read()
        for needle in ("private boolean chipEditMode = false;", 'out.putBoolean("chipEditMode", chipEditMode);',
                       'chipEditMode = state.getBoolean("chipEditMode", false);',
                       "private void removeKeyChipOneTap(final QuickChips.Chip chip)",
                       "private void confirmResetKeyChips()", "QuickChips.clearKeys(chips)",
                       'QuickChips.keyOrder(keyChips, " → ")', 'chips_key_status',
                       'chips_key_edit_btn', 'chips_key_edit_done', '"✕ " + chip.displayLabel()'):
            self.assertIn(needle, main, needle)

        # Server version + release metadata 1.0.0.
        self.assertEqual(core.VERSION, "1.0.0")
        backend = FakeBackend()
        headers = {"X-PadRemote-Token": TOKEN}
        code, body = core.dispatch(backend, "GET", "/api/status", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["version"], "1.0.0")
        self.assertEqual(body["serverVersion"], "1.0.0")
        code, body = core.dispatch(backend, "GET", "/api/ping", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["serverVersion"], "1.0.0")
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        with open(os.path.join(root, "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertEqual(manifest.count("<activity-alias"), 5)
        with open(os.path.join(root, "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        self.assertIn("ConnectionQuality", notes)
        self.assertIn("12ms", notes)
        self.assertIn("CAMEL_SECRET_PAIR", notes)
        self.assertIn("isVersionToken", notes)
        self.assertNotIn("__APK_SHA__", notes)
        for name in ("CHANGELOG.md", "README.md", "docs/README.en.md", "docs/README.zh-CN.md",
                     "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                text = f.read()
            self.assertIn("v1.0.0", text, name)
            if name != "CHANGELOG.md":
                self.assertIn("PadRemote-1.0.0.apk", text, name)
                self.assertIn("versionCode 54", text, name)
        with open(os.path.join(root, "CHANGELOG.md"), "r", encoding="utf-8") as f:
            self.assertIn("## 변경점 (v1.0.0)", f.read())
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            readme = f.read()
        self.assertIn("## v1.0.0 additions", readme)
        self.assertIn("PadRemote-1.0.0.apk", readme)


# ------------------------------------------------------------------ v1.0.0: reachable addresses only
class V0116AccessAddressTests(unittest.TestCase):
    """v1.0.0: one AccessPlan for banner, /setup, QR and browser auto-open.

    Covers issue #1: a loopback-only bind (127.0.0.1 / ::1) must say \"이 PC에서만 접속 가능\" and hide
    the remote pairing QR (no LAN claim), a specified --host address must win over the auto-detected
    LAN IP, and 0.0.0.0 / :: must pick a route-preferred LAN address while listing every adapter.
    """

    ADAPTERS = [
        {"ip": "192.168.0.12", "adapter": "Wi-Fi"},
        {"ip": "10.8.0.5", "adapter": "vEthernet (WSL)"},
        {"ip": "fe80::1", "adapter": "Link-local (skipped)"},
        {"ip": "127.0.0.1", "adapter": "Loopback (skipped)"},
    ]

    def _assert_plan(self, plan, mode, local, remote, reason=""):
        self.assertEqual(plan.mode, mode)
        self.assertEqual(plan.local_host, local)
        self.assertEqual(plan.remote_host, remote)
        self.assertEqual(plan.reason, reason)

    # ---- bind host classification -------------------------------------------------
    def test_classify_bind_host(self):
        for host in ("127.0.0.1", "127.0.0.2", "127.255.255.254", "::1", "[::1]",
                     "0:0:0:0:0:0:0:1", "::ffff:127.0.0.1", "localhost", "LOCALHOST", "localhost."):
            self.assertEqual(core.classify_bind_host(host), "loopback", host)
        for host in ("0.0.0.0", "::", "[::]", "0:0:0:0:0:0:0:0", "::ffff:0.0.0.0"):
            self.assertEqual(core.classify_bind_host(host), "any", host)
        for host in ("192.168.0.5", "10.1.4.3", "fe80::1", "fe80::1%12", "192.168.0.12", "my-pc.local", ""):
            self.assertEqual(core.classify_bind_host(host), "specific", host)

    # ---- core plan: loopback binds --------------------------------------------------
    def test_resolve_loopback_127_never_advertises_lan(self):
        # Even when the PC has LAN adapters and a different route IP, a loopback-only bind has no
        # remote address: the LAN IP and any \"LAN only\" claim must stay out of the plan.
        plan = core.resolve_access("127.0.0.1", self.ADAPTERS, "192.168.0.12")
        self._assert_plan(plan, "loopback", "127.0.0.1", None, "loopback_bind")
        self.assertTrue(plan.loopback_only)
        self.assertFalse(plan.remote_available)
        self.assertEqual(plan.addresses, ())
        self.assertIsNone(plan.remote_url(8765, TOKEN))
        self.assertEqual(plan.local_url(8765, TOKEN), "http://127.0.0.1:8765/?token=" + TOKEN)
        self.assertEqual(plan.setup_url(8765), "http://127.0.0.1:8765/setup")
        # 127.x other than .1 keeps the bound host (127.0.0.1 is not actually bound then)
        plan2 = core.resolve_access("127.0.0.2", self.ADAPTERS, "192.168.0.12")
        self._assert_plan(plan2, "loopback", "127.0.0.2", None, "loopback_bind")
        self.assertEqual(plan2.local_url(8765, TOKEN), "http://127.0.0.2:8765/?token=" + TOKEN)
        self.assertEqual(plan2.setup_url(8765), "http://127.0.0.2:8765/setup")
        # localhost binds the IPv4 loopback
        plan3 = core.resolve_access("localhost", self.ADAPTERS, "192.168.0.12")
        self._assert_plan(plan3, "loopback", "127.0.0.1", None, "loopback_bind")

    def test_resolve_loopback_ipv6(self):
        plan = core.resolve_access("::1", self.ADAPTERS, "192.168.0.12")
        self._assert_plan(plan, "loopback", "::1", None, "loopback_bind")
        self.assertEqual(plan.local_url(8765, TOKEN), "http://[::1]:8765/?token=" + TOKEN)
        self.assertEqual(plan.setup_url(8765), "http://[::1]:8765/setup")
        self.assertIsNone(plan.remote_url(8765, TOKEN))
        plan2 = core.resolve_access("[0:0:0:0:0:0:0:1]", self.ADAPTERS, "192.168.0.12")
        self.assertEqual(plan2.local_host, "::1")
        self.assertIsNone(plan2.remote_host)

    # ---- core plan: specified interface wins ---------------------------------------
    def test_resolve_specified_address_wins_over_detected_lan(self):
        plan = core.resolve_access("192.168.0.50", self.ADAPTERS, "192.168.0.12")
        self._assert_plan(plan, "specific", "192.168.0.50", "192.168.0.50")
        self.assertEqual(plan.remote_url(8765, TOKEN), "http://192.168.0.50:8765/?token=" + TOKEN)
        self.assertEqual(plan.setup_url(8765), "http://192.168.0.50:8765/setup")
        self.assertEqual([a.ip for a in plan.addresses], ["192.168.0.50", "192.168.0.12", "10.8.0.5"])
        self.assertEqual(plan.addresses[0].adapter, "")
        self.assertEqual(plan.addresses[1].adapter, "Wi-Fi")
        self.assertEqual(plan.addresses[2].adapter, "vEthernet (WSL)")
        # When the specified address is one of the adapters, its adapter name is kept.
        plan2 = core.resolve_access("192.168.0.12", self.ADAPTERS, "192.168.0.12")
        self.assertEqual(plan2.remote_host, "192.168.0.12")
        self.assertEqual(plan2.addresses[0].adapter, "Wi-Fi")
        self.assertEqual([a.ip for a in plan2.addresses], ["192.168.0.12", "10.8.0.5"])
        # IPv6 link-local with a zone id is bracketed and used as given.
        plan3 = core.resolve_access("fe80::1%12", self.ADAPTERS, "192.168.0.12")
        self.assertEqual(plan3.remote_host, "fe80::1%12")
        self.assertEqual(plan3.remote_url(8765, TOKEN), "http://[fe80::1%12]:8765/?token=" + TOKEN)
        self.assertEqual(plan3.setup_url(8765), "http://[fe80::1%12]:8765/setup")

    # ---- core plan: all interfaces (0.0.0.0 / ::) ----------------------------------
    def test_resolve_any_interfaces_prefers_route_ip_and_lists_adapters(self):
        plan = core.resolve_access("0.0.0.0", self.ADAPTERS, "192.168.0.12")
        self._assert_plan(plan, "any", "127.0.0.1", "192.168.0.12")
        self.assertEqual(plan.remote_url(8765, TOKEN), "http://192.168.0.12:8765/?token=" + TOKEN)
        self.assertEqual(plan.setup_url(8765), "http://127.0.0.1:8765/setup")
        self.assertEqual([a.ip for a in plan.addresses], ["192.168.0.12", "10.8.0.5"])
        self.assertEqual([a.adapter for a in plan.addresses], ["Wi-Fi", "vEthernet (WSL)"])
        # IPv6 wildcard :: uses [::1] for the local setup page but the IPv4 LAN address for phones.
        plan6 = core.resolve_access("::", self.ADAPTERS, "192.168.0.12")
        self._assert_plan(plan6, "any", "::1", "192.168.0.12")
        self.assertEqual(plan6.setup_url(8765), "http://[::1]:8765/setup")
        self.assertEqual(plan6.remote_url(8765, TOKEN), "http://192.168.0.12:8765/?token=" + TOKEN)
        # Without a route-preferred IP the first IPv4 adapter wins (IPv6 is never picked first).
        adapters6 = [{"ip": "fd00::5", "adapter": "VPN v6"}, {"ip": "10.0.0.7", "adapter": "Ethernet"}]
        plan_no_primary = core.resolve_access("0.0.0.0", adapters6, None)
        self.assertEqual(plan_no_primary.remote_host, "10.0.0.7")
        self.assertEqual(plan_no_primary.addresses[0].adapter, "Ethernet")
        self.assertEqual(plan_no_primary.addresses[1].ip, "fd00::5")
        # Primary that is not in the enumerated list is still used first.
        plan_extra = core.resolve_access("0.0.0.0", [{"ip": "10.0.0.7", "adapter": "Ethernet"}], "192.168.1.44")
        self.assertEqual(plan_extra.remote_host, "192.168.1.44")
        self.assertEqual([a.ip for a in plan_extra.addresses], ["192.168.1.44", "10.0.0.7"])
        # Only IPv6 adapters: the first ULA is used.
        plan_v6 = core.resolve_access("0.0.0.0", [{"ip": "fd00::5", "adapter": "VPN v6"}], None)
        self.assertEqual(plan_v6.remote_host, "fd00::5")
        self.assertEqual(plan_v6.remote_url(8765, TOKEN), "http://[fd00::5]:8765/?token=" + TOKEN)

    def test_resolve_any_without_lan_address_reports_no_lan(self):
        for bind, local in (("0.0.0.0", "127.0.0.1"), ("::", "::1")):
            plan = core.resolve_access(bind, [], "127.0.0.1")
            self._assert_plan(plan, "any", local, None, "no_lan_address")
            self.assertTrue(plan.no_lan_address)
            self.assertFalse(plan.remote_available)
            self.assertIsNone(plan.remote_url(8765, TOKEN))
            self.assertEqual(plan.local_url(8765, TOKEN), "http://%s:8765/?token=%s" % (
                core.format_host_for_url(local), TOKEN))

    def test_clean_lan_addresses_filters_loopback_link_local_and_duplicates(self):
        cleaned = core._clean_lan_addresses([
            {"ip": "192.168.0.12", "adapter": "Wi-Fi"},
            ("192.168.0.12", "duplicate"),
            "127.0.0.1", "::1", "0.0.0.0", "fe80::1", "169.254.1.1", "not-an-ip",
            ["10.0.0.9", "Ethernet"], core.LanAddress("10.0.0.9", "again"),
            {"ip": "fd00::5", "adapter": "VPN"},
        ])
        self.assertEqual([(a.ip, a.adapter) for a in cleaned],
                         [("192.168.0.12", "Wi-Fi"), ("10.0.0.9", "Ethernet"), ("fd00::5", "VPN")])

    # ---- same-PC gate for /setup ----------------------------------------------------
    def test_is_same_pc_gate_for_setup_page(self):
        loop = core.resolve_access("127.0.0.1", self.ADAPTERS, "192.168.0.12")
        for addr in ("127.0.0.1", "::1", "::ffff:127.0.0.1", "0:0:0:0:0:0:0:1", "::ffff:7f00:1"):
            self.assertTrue(loop.is_same_pc(addr), addr)
        for addr in ("192.168.0.12", "10.8.0.5", "192.168.0.99", "8.8.8.8", "", None):
            self.assertFalse(loop.is_same_pc(addr), addr)
        specific = core.resolve_access("192.168.0.50", [{"ip": "10.0.0.7", "adapter": "Ethernet"}], "10.0.0.7")
        self.assertTrue(specific.is_same_pc("192.168.0.50"))
        self.assertTrue(specific.is_same_pc("10.0.0.7"))
        self.assertFalse(specific.is_same_pc("192.168.0.12"))
        self.assertFalse(specific.is_same_pc("192.168.0.51"))

    # ---- lan_addresses sampling -----------------------------------------------------
    def test_lan_addresses_filters_and_orders_adapters(self):
        target = "_windows_adapter_addresses" if win.IS_WINDOWS else "_unix_adapter_addresses"
        old_fn = getattr(win, target)
        old_route = win._route_preferred_ipv4
        try:
            setattr(win, target, lambda: [
                {"ip": "10.0.0.5", "adapter": "Wi-Fi"},
                {"ip": "127.0.0.1", "adapter": "lo"},
                {"ip": "fe80::1", "adapter": "link-local"},
                {"ip": "10.0.0.5", "adapter": "duplicate"},
                {"ip": "192.168.1.9", "adapter": "Ethernet"},
                {"ip": "fd00::7", "adapter": "VPN"},
            ])
            win._route_preferred_ipv4 = lambda: "192.168.1.9"
            got = win.lan_addresses()
        finally:
            setattr(win, target, old_fn)
            win._route_preferred_ipv4 = old_route
        self.assertEqual(got, [
            {"ip": "192.168.1.9", "adapter": "Ethernet"},
            {"ip": "10.0.0.5", "adapter": "Wi-Fi"},
            {"ip": "fd00::7", "adapter": "VPN"},
        ])
        # The real enumeration never includes loopback and never raises.
        real = win.lan_addresses()
        self.assertIsInstance(real, list)
        for item in real:
            self.assertTrue(item["ip"] and not item["ip"].startswith("127."), item)
            self.assertNotIn(item["ip"], ("::1", "0.0.0.0", "::"))
            self.assertIsInstance(item["adapter"], str)

    # ---- rendered banner and /setup page per mode ----------------------------------
    def _banner(self, target, show_qr=False):
        import contextlib
        import io
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            server.print_banner(target, 8765, TOKEN, FakeBackend(), show_qr=show_qr)
        return buf.getvalue()

    def test_loopback_banner_and_setup_hide_qr_and_never_claim_lan(self):
        plan = core.resolve_access("127.0.0.1", self.ADAPTERS, "192.168.0.12")
        out = self._banner(plan)
        self.assertIn("PadRemote PC server v%s" % core.VERSION, out)
        self.assertIn("Listening: http://127.0.0.1:8765  (이 PC에서만 접속 가능 · loopback only)", out)
        self.assertIn("이 PC에서만 접속 가능", out)
        self.assertIn("Remote pairing QR is hidden", out)
        self.assertIn("http://127.0.0.1:8765/?token=" + TOKEN, out)
        self.assertIn("http://127.0.0.1:8765/setup", out)
        self.assertNotIn("LAN only", out)
        self.assertNotIn("192.168.0.12", out)
        self.assertNotIn("10.8.0.5", out)
        self.assertNotIn("Pairing URL", out)
        self.assertNotIn("same Wi-Fi", out)
        self.assertNotIn("Scan to pair", out)
        # ::1 loopback shows the bracketed local URL.
        out6 = self._banner(core.resolve_access("::1", self.ADAPTERS, "192.168.0.12"))
        self.assertIn("http://[::1]:8765  (이 PC에서만 접속 가능 · loopback only)", out6)
        self.assertIn("http://[::1]:8765/?token=" + TOKEN, out6)
        self.assertIn("http://[::1]:8765/setup", out6)
        self.assertNotIn("192.168.0.12", out6)
        self.assertNotIn("LAN only", out6)

        # /setup page: loopback bind never renders a QR and never prints the LAN warning.
        real_srv = server.make_server("127.0.0.1", 0, TOKEN, FakeBackend())
        try:
            real_srv.port = 8765
            html = server.Handler._setup_html(type("H", (), {"server": real_srv})())
        finally:
            real_srv.server_close()
        self.assertNotIn("<svg", html)
        self.assertNotIn("setup-qr", html)
        self.assertNotIn("LAN only", html)
        self.assertNotIn("192.168.0.12", html)
        self.assertNotIn("LAN IP를 찾지 못했어요", html)
        self.assertIn('id="loopbackOnly"', html)
        self.assertIn("이 PC에서만 접속 가능", html)
        self.assertIn('id="pairingUrl">http://127.0.0.1:8765/?token=%s<' % TOKEN, html)
        self.assertIn('id="hostPort">127.0.0.1 : 8765<', html)
        self.assertIn('id="localOnlyHelp"', html)

    def test_loopback_never_generates_a_qr(self):
        # qr_svg / qr_console must not even be called for a loopback-only bind.
        old_svg, old_console = qr.qr_svg, qr.qr_console

        def boom(*_a, **_k):
            raise AssertionError("QR must not be generated for a loopback-only bind")

        qr.qr_svg, qr.qr_console = boom, boom
        try:
            srv = server.make_server("127.0.0.1", 0, TOKEN, FakeBackend())
            try:
                srv.port = 8765
                html = server.Handler._setup_html(type("H", (), {"server": srv})())
                out = self._banner(srv.access, show_qr=True)
            finally:
                srv.server_close()
        finally:
            qr.qr_svg, qr.qr_console = old_svg, old_console
        self.assertNotIn("<svg", html)
        self.assertIn("Remote pairing QR hidden — 이 PC에서만 접속 가능 (loopback only).", out)

    def test_specified_interface_banner_setup_and_qr_use_same_address(self):
        plan = core.resolve_access("192.168.0.50", self.ADAPTERS, "192.168.0.12")
        out = self._banner(plan)
        self.assertIn("Listening: http://192.168.0.50:8765  (LAN only — trusted Wi-Fi, never port-forward)", out)
        self.assertIn("Bind     : 192.168.0.50 (specified address — QR and Pairing URL use this address)", out)
        self.assertIn("    http://192.168.0.50:8765/?token=" + TOKEN, out)
        self.assertIn("    192.168.0.50  /  8765  /  " + TOKEN, out)
        self.assertIn("http://192.168.0.50:8765/setup", out)
        self.assertIn("192.168.0.50  — unknown adapter  <- QR / Pairing URL", out)
        self.assertIn("192.168.0.12  — Wi-Fi", out)
        self.assertIn("10.8.0.5  — vEthernet (WSL)", out)
        self.assertNotIn("http://192.168.0.12:8765/?token", out)
        self.assertTrue(out.index("192.168.0.50  —") < out.index("192.168.0.12  —"))

        # The QR is built from the same pairing URL the banner/setup show.
        captured = []
        old_svg = qr.qr_svg
        qr.qr_svg = lambda text: (captured.append(text), "<svg>fake</svg>")[1]
        fake_srv = type("S", (), {"access": plan, "port": 8765, "token": TOKEN, "backend": FakeBackend()})()
        try:
            html = server.Handler._setup_html(type("H", (), {"server": fake_srv})())
        finally:
            qr.qr_svg = old_svg
        self.assertEqual(captured, ["http://192.168.0.50:8765/?token=" + TOKEN])
        self.assertIn('id="pairingUrl">http://192.168.0.50:8765/?token=' + TOKEN + "<", html)
        self.assertIn('id="hostPort">192.168.0.50 : 8765<', html)
        self.assertIn('id="specifiedBind"', html)
        self.assertIn("이 PC의 네트워크 주소 (3개)", html)
        self.assertIn("Wi-Fi · 다른 주소", html)
        self.assertIn("192.168.0.12:8765/?token=" + TOKEN, html)
        self.assertNotIn("192.168.0.12 : 8765", html)

    def test_any_interface_banner_setup_and_qr_list_adapters(self):
        plan = core.resolve_access("0.0.0.0", self.ADAPTERS, "192.168.0.12")
        out = self._banner(plan)
        self.assertIn("Listening: http://192.168.0.12:8765  (LAN only — trusted Wi-Fi, never port-forward)", out)
        self.assertIn("Bind     : 0.0.0.0 (all interfaces — route-preferred adapter address shown below)", out)
        self.assertIn("  Network addresses (pick the adapter connected to the same Wi-Fi as the phone):", out)
        self.assertIn("192.168.0.12  — Wi-Fi  <- QR / Pairing URL", out)
        self.assertIn("10.8.0.5  — vEthernet (WSL)", out)
        self.assertIn("    2. This PC's setup page: http://127.0.0.1:8765/setup", out)

        plan6 = core.resolve_access("::", self.ADAPTERS, "192.168.0.12")
        out6 = self._banner(plan6)
        self.assertIn("Listening: http://192.168.0.12:8765", out6)
        self.assertIn("    2. This PC's setup page: http://[::1]:8765/setup", out6)
        self.assertIn("Bind     : :: (all interfaces", out6)

        captured = []
        old_svg = qr.qr_svg
        qr.qr_svg = lambda text: (captured.append(text), "<svg>fake</svg>")[1]
        fake_srv = type("S", (), {"access": plan, "port": 8765, "token": TOKEN, "backend": FakeBackend()})()
        try:
            html = server.Handler._setup_html(type("H", (), {"server": fake_srv})())
        finally:
            qr.qr_svg = old_svg
        self.assertEqual(captured, ["http://192.168.0.12:8765/?token=" + TOKEN])
        self.assertIn("<svg>fake</svg>", html)
        self.assertIn('id="pairingUrl">http://192.168.0.12:8765/?token=' + TOKEN + "<", html)
        self.assertIn("이 PC의 네트워크 주소 (2개)", html)
        self.assertIn("Wi-Fi · 기본 주소 · 위 QR/페어링 URL", html)
        self.assertIn("vEthernet (WSL) · 다른 주소", html)
        self.assertIn("10.8.0.5:8765/?token=" + TOKEN, html)

    def test_no_lan_banner_and_setup_warning_keep_qr_hidden(self):
        plan = core.resolve_access("0.0.0.0", [], None)
        out = self._banner(plan)
        self.assertIn("Listening: http://127.0.0.1:8765  (no LAN address found — this PC only)", out)
        self.assertIn("WARNING: no LAN (Wi-Fi/Ethernet) address was found", out)
        self.assertIn("Remote pairing QR is hidden", out)
        self.assertNotIn("LAN only", out)
        fake_srv = type("S", (), {"access": plan, "port": 8765, "token": TOKEN, "backend": FakeBackend()})()
        captured = []
        old_svg = qr.qr_svg
        qr.qr_svg = lambda text: (captured.append(text), "<svg>never</svg>")[1]
        try:
            html = server.Handler._setup_html(type("H", (), {"server": fake_srv})())
        finally:
            qr.qr_svg = old_svg
        self.assertEqual(captured, [])
        self.assertNotIn("<svg", html)
        self.assertIn('id="noLanAddress"', html)
        self.assertIn("LAN IP를 찾지 못했어요", html)

    # ---- live HTTP: 127.0.0.1, 0.0.0.0, ::1 / :: (when the OS has IPv6), own LAN IP ----
    def _serve(self, bind, adapters=None, primary=None):
        old_addrs, old_primary = win.lan_addresses, win.local_ip
        if adapters is not None:
            win.lan_addresses = lambda: list(adapters)
        if primary is not None:
            win.local_ip = lambda: primary
        try:
            srv = server.make_server(bind, 0, TOKEN, FakeBackend())
        finally:
            win.lan_addresses, win.local_ip = old_addrs, old_primary
        port = srv.server_address[1]
        srv.port = port
        thread = threading.Thread(target=srv.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
        thread.start()
        return srv, port

    def _get(self, host, port, path, timeout=3):
        conn = http.client.HTTPConnection(host, port, timeout=timeout)
        try:
            conn.request("GET", path)
            res = conn.getresponse()
            return res.status, res.read().decode("utf-8", "replace")
        finally:
            conn.close()

    def test_live_loopback_127_setup_and_api(self):
        srv, port = self._serve("127.0.0.1")
        try:
            code, body = self._get("127.0.0.1", port, "/setup")
            self.assertEqual(code, 200)
            self.assertNotIn("<svg", body)
            self.assertIn("이 PC에서만 접속 가능", body)
            self.assertIn("http://127.0.0.1:%d/?token=%s" % (port, TOKEN), body)
            self.assertIn("http://127.0.0.1:%d" % port, body)
            code, body = self._get("127.0.0.1", port, "/")
            self.assertEqual(code, 200)
        finally:
            srv.shutdown()
            srv.server_close()

    def test_live_any_interface_setup_uses_adapter_address(self):
        adapters = [{"ip": "192.168.77.12", "adapter": "Wi-Fi"}, {"ip": "10.77.0.5", "adapter": "vEthernet (WSL)"}]
        srv, port = self._serve("0.0.0.0", adapters=adapters, primary="192.168.77.12")
        try:
            self.assertEqual(srv.access.mode, "any")
            self.assertEqual(srv.access.remote_host, "192.168.77.12")
            self.assertEqual(srv.access.setup_url(port), "http://127.0.0.1:%d/setup" % port)
            code, body = self._get("127.0.0.1", port, "/setup")
            self.assertEqual(code, 200)
            self.assertIn("<svg", body)
            self.assertIn("http://192.168.77.12:%d/?token=%s" % (port, TOKEN), body)
            self.assertIn("192.168.77.12 : %d" % port, body)
            self.assertIn("Wi-Fi · 기본 주소 · 위 QR/페어링 URL", body)
            self.assertIn("vEthernet (WSL) · 다른 주소", body)
            self.assertIn("10.77.0.5:%d/?token=%s" % (port, TOKEN), body)
            self.assertNotIn("이 PC에서만 접속 가능", body)
            # token-protected API unchanged: status/ping still report the new version.
            conn = http.client.HTTPConnection("127.0.0.1", port, timeout=3)
            try:
                conn.request("GET", "/api/status", headers={core.TOKEN_HEADER: TOKEN})
                res = conn.getresponse()
                data = json.loads(res.read())
                self.assertEqual(res.status, 200)
                self.assertEqual(data["serverVersion"], core.VERSION)
            finally:
                conn.close()
        finally:
            srv.shutdown()
            srv.server_close()

    def test_live_ipv6_loopback_and_all_interfaces(self):
        try:
            probe = socket.socket(socket.AF_INET6, socket.SOCK_STREAM)
            probe.bind(("::1", 0))
            probe.close()
        except OSError as exc:
            self.skipTest("IPv6 loopback is not available here: %s" % exc)
        srv, port = self._serve("::1")
        try:
            self.assertEqual(srv.access.mode, "loopback")
            self.assertEqual(srv.access.local_host, "::1")
            code, body = self._get("::1", port, "/setup")
            self.assertEqual(code, 200)
            self.assertNotIn("<svg", body)
            self.assertIn("이 PC에서만 접속 가능", body)
            self.assertIn("http://[::1]:%d/?token=%s" % (port, TOKEN), body)
        finally:
            srv.shutdown()
            srv.server_close()
        srv6, port6 = self._serve("::", adapters=[{"ip": "192.168.77.12", "adapter": "Wi-Fi"}], primary="192.168.77.12")
        try:
            self.assertEqual(srv6.access.mode, "any")
            self.assertEqual(srv6.access.local_host, "::1")
            self.assertEqual(srv6.access.remote_host, "192.168.77.12")
            self.assertEqual(srv6.access.setup_url(port6), "http://[::1]:%d/setup" % port6)
            code, body = self._get("::1", port6, "/setup")
            self.assertEqual(code, 200)
            self.assertIn("<svg", body)
            self.assertIn("http://192.168.77.12:%d/?token=%s" % (port6, TOKEN), body)
        finally:
            srv6.shutdown()
            srv6.server_close()

    def test_live_specific_lan_address_when_environment_allows(self):
        # Bind the PC's own non-loopback IPv4 address when the sandbox permits it; the plan,
        # HTML and banner for a specified address are also pinned deterministically above.
        ip = win.local_ip()
        if not ip or ip.startswith("127."):
            self.skipTest("no non-loopback IPv4 address on this host")
        try:
            srv, port = self._serve(ip)
        except OSError as exc:
            self.skipTest("cannot bind the host LAN address here: %s" % exc)
        try:
            self.assertEqual(srv.access.mode, "specific")
            self.assertEqual(srv.access.remote_host, ip)
            self.assertEqual(srv.access.setup_url(port), "http://%s:%d/setup" % (ip, port))
            try:
                code, body = self._get(ip, port, "/setup", timeout=1.0)
            except OSError as exc:
                self.skipTest("connection to the host LAN address is blocked here: %s" % exc)
            self.assertEqual(code, 200)
            self.assertIn("<svg", body)
            self.assertIn("http://%s:%d/?token=%s" % (ip, port, TOKEN), body)
            self.assertIn("specifiedBind", body)
        finally:
            srv.shutdown()
            srv.server_close()

    def test_setup_gate_allows_own_addresses_and_refuses_other_devices(self):
        srv, port = self._serve("0.0.0.0", adapters=[{"ip": "192.168.88.5", "adapter": "Wi-Fi"}], primary="192.168.88.5")
        try:
            handler = object.__new__(server.Handler)
            handler.server = srv
            # v1.0.0: _is_setup_allowed now also runs the /api/* Host/Origin/Sec-Fetch-Site
            # guard, so a direct call needs a valid Host header like a real request.
            handler.headers = {"Host": "127.0.0.1:%d" % port}
            for addr, want in (("127.0.0.1", True), ("::1", True), ("192.168.88.5", True),
                               ("192.168.88.99", False), ("10.0.0.7", False), ("8.8.8.8", False)):
                handler.client_address = (addr, 55555)
                self.assertEqual(handler._is_setup_allowed(), want, addr)
            # The real HTTP path from loopback still works; an ordinary request is untouched.
            code, _ = self._get("127.0.0.1", port, "/setup")
            self.assertEqual(code, 200)
        finally:
            srv.shutdown()
            srv.server_close()

    # ---- main(): browser auto-open uses the same plan's setup URL -------------------
    def test_main_browser_open_url_matches_plan(self):
        opened = []
        old_make, old_open, old_banner = server.make_server, server.webbrowser.open, server.print_banner
        old_local = win.local_ip
        old_addrs = win.lan_addresses

        def fake_make(host, port, token, backend=None, web_dir=None):
            if host == "127.0.0.1":
                plan = core.resolve_access("127.0.0.1", [{"ip": "192.168.0.12", "adapter": "Wi-Fi"}], "192.168.0.12")
            else:
                plan = core.resolve_access("192.168.0.50", [{"ip": "192.168.0.12", "adapter": "Wi-Fi"}], "192.168.0.12")

            class Stub:
                access = plan
                port = 8765

                def serve_forever(self, poll_interval=0.3):
                    deadline = time.time() + 2.0
                    while not opened and time.time() < deadline:
                        time.sleep(0.05)

                def server_close(self):
                    pass

            return Stub()

        try:
            server.make_server = fake_make
            server.webbrowser.open = lambda url: opened.append(url)
            server.print_banner = lambda *a, **k: None
            self.assertEqual(server.main(["--host", "127.0.0.1", "--port", "8765", "--token", TOKEN, "--no-qr"]), 0)
            self.assertEqual(opened, ["http://127.0.0.1:8765/setup"])
            opened.clear()
            self.assertEqual(server.main(["--host", "192.168.0.50", "--port", "8765", "--token", TOKEN, "--no-qr"]), 0)
            self.assertEqual(opened, ["http://192.168.0.50:8765/setup"])
            opened.clear()
            self.assertEqual(server.main(["--host", "127.0.0.1", "--port", "8765", "--token", TOKEN,
                                          "--no-qr", "--no-browser"]), 0)
            self.assertEqual(opened, [])
        finally:
            server.make_server, server.webbrowser.open, server.print_banner = old_make, old_open, old_banner
            win.local_ip, win.lan_addresses = old_local, old_addrs

    # ---- release metadata / source parity ------------------------------------------
    def test_v0116_release_metadata_and_source_parity(self):
        self.assertEqual(core.VERSION, "1.0.0")
        backend = FakeBackend()
        headers = {core.TOKEN_HEADER: TOKEN}
        code, body = core.dispatch(backend, "GET", "/api/status", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["version"], "1.0.0")
        self.assertEqual(body["serverVersion"], "1.0.0")
        code, body = core.dispatch(backend, "GET", "/api/ping", headers, None, TOKEN)
        self.assertEqual(code, 200)
        self.assertEqual(body["serverVersion"], "1.0.0")
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        with open(os.path.join(root, "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            readme = f.read()
        self.assertIn("## v1.0.0 additions", readme)
        self.assertIn("AccessPlan", readme)
        self.assertIn("PadRemote-1.0.0.apk", readme)
        with open(os.path.join(SERVER_DIR, "web", "setup.css"), "r", encoding="utf-8") as f:
            css = f.read()
        for needle in (".setup-addresses", ".setup-addr-note", ".setup-addresses li"):
            self.assertIn(needle, css)
        with open(os.path.join(root, "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "AccessPlan", "이 PC에서만 접속 가능",
                       "loopback only", "WARNING: no LAN (Wi-Fi/Ethernet) address was found"):
            self.assertIn(needle, notes)
        self.assertNotIn("__APK_SHA__", notes)


# ------------------------------------------------------------------ v1.0.0 regression tests


class V0117AccessAuditTests(unittest.TestCase):
    """v1.0.0: AccessPlan / loopback-QR deep audit edge cases."""

    def test_classify_bind_host_ipv6_edges(self):
        for host in (" 127.0.0.1 ", "\u00a0[::1]\u3000", "0:0:0:0:0:0:0:1", "::FFFF:127.0.0.1",
                     "::ffff:7f00:1", "[0:0:0:0:0:0:0:1]", "LOCALHOST", "localhost.", " ::1%lo "):
            self.assertEqual(core.classify_bind_host(host), "loopback", repr(host))
        for host in (" 0.0.0.0 ", "\u3000[::]\u00a0", "0:0:0:0:0:0:0:0", "::FFFF:0.0.0.0"):
            self.assertEqual(core.classify_bind_host(host), "any", repr(host))
        # A malformed zone id must never be treated as loopback / any.
        for host in ("FE80::1", "FE80:0::1%12", "fe80::1%Wi-Fi", "fe80::1%", "fe80::1%12/../x",
                     "192.168.0.5%lo", "[fe80::1%12]", "my-pc.local", " 192.168.0.5 ",
                     "::1%", "::1%12/../x"):
            self.assertEqual(core.classify_bind_host(host), "specific", repr(host))

    def test_valid_bind_host_zone_rules(self):
        for ok in ("fe80::1%12", "fe80::1%Wi-Fi", "fe80::1%eth0", "fe80::1%en0.100",
                   "FE80::1%25", "::1", "[::1]", "192.168.0.5", "my-pc.local", "localhost"):
            self.assertTrue(core.is_valid_bind_host(ok), ok)
        for bad in ("fe80::1%", "fe80::1%12/../x", "fe80::1%12]x", "192.168.0.1%lo",
                    "fe80::1%a b", "fe80::1%x%y", "fe80::1%" + "a" * 65, "::1%12/../x"):
            self.assertFalse(core.is_valid_bind_host(bad), bad)

    def test_canonical_bind_host(self):
        self.assertEqual(core.canonical_bind_host("0:0:0:0:0:0:0:1"), "::1")
        self.assertEqual(core.canonical_bind_host("[0:0:0:0:0:0:0:0]"), "::")
        self.assertEqual(core.canonical_bind_host("  FE80:0:0::1%12  "), "fe80::1%12")
        self.assertEqual(core.canonical_bind_host("::FFFF:127.0.0.1"), "::ffff:127.0.0.1")
        self.assertEqual(core.canonical_bind_host(" 192.168.000.005 ".replace("000.005", "0.5")), "192.168.0.5")
        self.assertEqual(core.canonical_bind_host(" my-pc.local "), "my-pc.local")
        # An invalid zone id is left as typed (is_valid_bind_host rejects it separately).
        self.assertEqual(core.canonical_bind_host("fe80::1%12/../x"), "fe80::1%12/../x")
        plan = core.resolve_access("0:0:0:0:0:0:0:1")
        self.assertEqual(plan.local_host, "::1")
        plan2 = core.resolve_access("FE80:0::1%12")
        self.assertEqual(plan2.remote_host, "fe80::1%12")
        self.assertEqual(plan2.remote_url(8765, TOKEN), "http://[fe80::1%12]:8765/?token=" + TOKEN)

    def test_is_loopback_address_brackets_and_junk(self):
        for addr in ("::1", "[::1]", " [::1] ", "::FFFF:7F00:1", "::1%lo", "127.0.0.1", "127.1.2.3"):
            self.assertTrue(core.is_loopback_address(addr), repr(addr))
        for addr in ("", None, "localhost", "127.0.0.1.evil.com", "::1x", "192.168.0.5", "not-an-ip"):
            self.assertFalse(core.is_loopback_address(addr), repr(addr))

    def test_is_same_pc_ipv4_mapped_and_non_ip_strings(self):
        plan = core.resolve_access("0.0.0.0", [{"ip": "192.168.88.5", "adapter": "Wi-Fi"}], "192.168.88.5")
        for addr in ("127.0.0.1", "::1", "192.168.88.5", "::ffff:192.168.88.5",
                     "[::ffff:192.168.88.5]", " 192.168.88.5 "):
            self.assertTrue(plan.is_same_pc(addr), repr(addr))
        for addr in ("not-an-ip", "localhost", "", None, "192.168.88.6", "8.8.8.8",
                     "192.168.88.5.evil.com"):
            self.assertFalse(plan.is_same_pc(addr), repr(addr))

    def test_virtual_adapter_detection(self):
        for name in ("docker0", "br-1a2b3c", "veth12ab", "vEthernet (WSL)", "Default Switch",
                     "VMnet8", "VirtualBox Host-Only Network", "Tailscale", "ZeroTier One",
                     "WireGuard Tunnel", "wg0", "tun0", "utun3", "ppp0", "tap0",
                     "Teredo Tunneling Pseudo-Interface", "isatap.example", "VPN",
                     "\uac00\uc0c1 \uc5b4\ub311\ud130", "rndis0", "Loopback Pseudo-Interface 1"):
            self.assertTrue(core.is_virtual_adapter(name), name)
        for name in ("Wi-Fi", "Ethernet", "WLAN", "\uc774\ub354\ub137", "\ubb34\uc120 \ub124\ud2b8\uc6cc\ud06c",
                     "Local Area Connection", "eth0", "en0", "", None):
            self.assertFalse(core.is_virtual_adapter(name), repr(name))

    def test_resolve_any_demotes_virtual_route_preferred(self):
        adapters = [
            {"ip": "100.64.0.5", "adapter": "Tailscale"},
            {"ip": "172.17.0.1", "adapter": "docker0"},
            {"ip": "192.168.0.12", "adapter": "Wi-Fi"},
            {"ip": "10.8.0.5", "adapter": "vEthernet (WSL)"},
        ]
        # Route-preferred address is Tailscale: the phone cannot reach it, so the physical Wi-Fi
        # IPv4 becomes the pairing address while Tailscale/Docker/WSL stay listed after it.
        plan = core.resolve_access("0.0.0.0", adapters, "100.64.0.5")
        self.assertEqual(plan.remote_host, "192.168.0.12")
        self.assertEqual(plan.addresses[0].ip, "192.168.0.12")
        self.assertEqual(plan.addresses[0].adapter, "Wi-Fi")
        self.assertEqual(sorted(a.ip for a in plan.addresses),
                         sorted(["100.64.0.5", "10.8.0.5", "172.17.0.1", "192.168.0.12"]))
        self.assertEqual(len(plan.addresses), len(adapters))  # no duplicate preferred entry
        self.assertEqual(plan.remote_url(8765, TOKEN), "http://192.168.0.12:8765/?token=" + TOKEN)
        # With no physical adapter at all, the route-preferred address is still used.
        only_virt = [{"ip": "100.64.0.5", "adapter": "Tailscale"}, {"ip": "172.17.0.1", "adapter": "docker0"}]
        plan_virt = core.resolve_access("0.0.0.0", only_virt, "100.64.0.5")
        self.assertEqual(plan_virt.remote_host, "100.64.0.5")
        self.assertEqual([a.ip for a in plan_virt.addresses], ["100.64.0.5", "172.17.0.1"])
        # A physical preferred address is still promoted.
        plan_phys = core.resolve_access("0.0.0.0", adapters, "192.168.0.12")
        self.assertEqual(plan_phys.remote_host, "192.168.0.12")
        self.assertEqual(plan_phys.addresses[0].ip, "192.168.0.12")
        # A specified --host on a virtual address is respected as typed.
        plan_spec = core.resolve_access("100.64.0.5", adapters, "192.168.0.12")
        self.assertEqual(plan_spec.remote_host, "100.64.0.5")

    def test_lan_addresses_physical_before_virtual(self):
        target = "_windows_adapter_addresses" if win.IS_WINDOWS else "_unix_adapter_addresses"
        old_fn = getattr(win, target)
        old_route = win._route_preferred_ipv4
        try:
            setattr(win, target, lambda: [
                {"ip": "100.64.0.5", "adapter": "Tailscale"},
                {"ip": "192.168.1.9", "adapter": "Ethernet"},
                {"ip": "10.0.0.5", "adapter": "vEthernet (WSL)"},
                {"ip": "172.17.0.1", "adapter": "docker0"},
                {"ip": "192.168.1.10", "adapter": "Wi-Fi"},
            ])
            win._route_preferred_ipv4 = lambda: "100.64.0.5"
            got = win.lan_addresses()
        finally:
            setattr(win, target, old_fn)
            win._route_preferred_ipv4 = old_route
        self.assertEqual(got, [
            {"ip": "192.168.1.9", "adapter": "Ethernet"},
            {"ip": "192.168.1.10", "adapter": "Wi-Fi"},
            {"ip": "100.64.0.5", "adapter": "Tailscale"},
            {"ip": "10.0.0.5", "adapter": "vEthernet (WSL)"},
            {"ip": "172.17.0.1", "adapter": "docker0"},
        ])

    def test_setup_host_origin_guard_over_http(self):
        srv, port = _serve_v0117("127.0.0.1")
        try:
            def get(path, **headers):
                conn_ = http.client.HTTPConnection("127.0.0.1", port, timeout=3)
                try:
                    conn_.request("GET", path, headers=headers)
                    res = conn_.getresponse()
                    return res.status, res.read().decode("utf-8", "replace")
                finally:
                    conn_.close()
            code, body = get("/setup")
            self.assertEqual(code, 200)
            self.assertIn("id=\"pairingToken\"", body)
            # A DNS-rebinding Host header (public dotted domain) is refused even from loopback.
            code, _ = get("/setup", Host="evil.com:%d" % port)
            self.assertEqual(code, 403)
            # A local reverse proxy preserving Host 127.0.0.1 but with a foreign Origin is refused.
            code, _ = get("/setup", Origin="http://evil.com")
            self.assertEqual(code, 403)
            # cross-site fetch from a page on another site is refused.
            code, _ = get("/setup", **{"Sec-Fetch-Site": "cross-site"})
            self.assertEqual(code, 403)
            # Same-origin and same-site browser opens on this PC still work.
            code, _ = get("/setup", Origin="http://127.0.0.1:%d" % port)
            self.assertEqual(code, 200)
            code, _ = get("/setup", **{"Sec-Fetch-Site": "same-origin"})
            self.assertEqual(code, 200)
            # A .local Host name is allowed and the loopback peer is this PC.
            code, _ = get("/setup", Host="my-pc.local:%d" % port)
            self.assertEqual(code, 200)
        finally:
            srv.shutdown()
            srv.server_close()

    def test_setup_qr_too_long_keeps_page_and_limits_damage(self):
        old_addrs, old_primary = win.lan_addresses, win.local_ip
        win.lan_addresses = lambda: [{"ip": "192.168.0.12", "adapter": "Wi-Fi"}]
        win.local_ip = lambda: "192.168.0.12"
        try:
            long_token = "t" * 140
            srv = server.make_server("0.0.0.0", 0, long_token, FakeBackend())
        finally:
            win.lan_addresses, win.local_ip = old_addrs, old_primary
        try:
            port = srv.server_address[1]
            srv.port = port
            long_host = "a" * 56 + ".local"
            srv.access = core.resolve_access(long_host)
            handler = object.__new__(server.Handler)
            handler.server = srv
            html = handler._setup_html()
            self.assertNotIn("<svg", html)
            self.assertIn("id=\"qrTooLong\"", html)
            self.assertIn("http://%s:%d/?token=%s" % (long_host, port, long_token), html)
            # The console banner also tolerates the too-long URL without raising.
            import contextlib
            import io
            buf = io.StringIO()
            with contextlib.redirect_stdout(buf):
                server.print_banner(srv.access, port, long_token, FakeBackend(), show_qr=True)
            out = buf.getvalue()
            self.assertIn("too long for a QR code", out)
            self.assertNotIn("Scan to pair (iPhone camera / QR scanner):\n\n", out)
        finally:
            # No serve_forever thread was started for this direct /setup call, so shutdown()
            # would wait forever; server_close() is enough to release the socket.
            srv.server_close()

    def test_v0117_keep_awake_sources_and_docs(self):
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        def read(rel):
            with open(os.path.join(root, rel), "r", encoding="utf-8") as f:
                return f.read()
        main = read("src/dev/warage/padremote/MainActivity.java")
        prefs = read("src/dev/warage/padremote/RemotePrefs.java")
        lang = read("src/dev/warage/padremote/Lang.java")
        html = read("pc-server/web/index.html")
        app = server_static("app.js")
        manifest = read("AndroidManifest.xml")
        self.assertIn("PadRemote v1.0.0", main)
        for needle in ("applyKeepAwake", "FLAG_KEEP_SCREEN_ON", "padset_keep_awake_title",
                       "RemotePrefs.KEY_KEEP_AWAKE"):
            self.assertIn(needle, main, needle)
        self.assertIn('KEY_KEEP_AWAKE = "keep_awake"', prefs)
        self.assertIn("static boolean keepAwake(Context c)", prefs)
        self.assertIn("getBool(c, KEY_KEEP_AWAKE, true)", prefs)
        self.assertEqual(lang.count('row("padset_keep_awake_title"'), 1)
        self.assertEqual(lang.count('row("padset_keep_awake_caption"'), 1)
        self.assertEqual(html.count('id="setKeepAwake"'), 1)
        self.assertIn("연결 중 화면 켜짐 유지", html)
        self.assertIn("keepAwake: true", app)
        self.assertIn('bindToggle("setKeepAwake", "keepAwake")', app)
        self.assertIn('navigator.wakeLock.request("screen")', app)
        self.assertIn("updateKeepAwake();", app)
        self.assertIn("releaseWakeLock();", app)
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertEqual(manifest.count("<activity-alias"), 5)
        # READMEs: switch links + current version, no stale v0.1.16 text, and no keepAwake/token terms leak
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for name in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md",
                     "docs/README.ja.md", "docs/README.th.md"):
            text = read(name)
            self.assertTrue(readme_switch_ok(text), name)
            self.assertIn("v1.0.0", text, name)
            self.assertIn("PadRemote-1.0.0.apk", text, name)
            self.assertIn("versionCode 54", text, name)
            self.assertNotIn("0.1.16", text, name)
            self.assertIn("https://github.com/WaraGe/PadRemote/releases", text, name)
        notes = read("docs/releases/v1.0.0.md")
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "AccessPlan", "이 PC에서만 접속 가능",
                       "loopback only", "WARNING: no LAN (Wi-Fi/Ethernet) address was found",
                       "KDE Connect", "https://bugs.kde.org/show_bug.cgi?id=520877", "a0b714e0",
                       "Screen Wake Lock", "FLAG_KEEP_SCREEN_ON", "token2", "accesstoken"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("__APK_SHA__", notes)
        self.assertIn("## 변경점 (v1.0.0)", read("CHANGELOG.md"))
        server_readme = read("pc-server/README.md")
        self.assertIn("## v1.0.0 additions", server_readme)
        self.assertIn("is_virtual_adapter()", server_readme)
        self.assertIn("_api_guard()", server_readme)


def _serve_v0117(bind, adapters=None, primary=None):
    old_addrs, old_primary = win.lan_addresses, win.local_ip
    if adapters is not None:
        win.lan_addresses = lambda: list(adapters)
    if primary is not None:
        win.local_ip = lambda: primary
    try:
        srv = server.make_server(bind, 0, TOKEN, FakeBackend())
    finally:
        win.lan_addresses, win.local_ip = old_addrs, old_primary
    port = srv.server_address[1]
    srv.port = port
    thread = threading.Thread(target=srv.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
    thread.start()
    return srv, port


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0117PwaAuditTests(unittest.TestCase):
    """v1.0.0: PWA masking edge cases + keep-awake Wake Lock flow."""

    @staticmethod
    def _report_slice():
        js = server_static("app.js")
        return js[js.index("function reportMaskHost(host) {"):js.index("function reportNetText()")]

    def test_pwa_mask_edge_cases(self):
        box = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
        box.ctx.eval(self._report_slice())
        call = "reportRedactSecrets(%s)"
        cases = [
            ("token=abc", "token=[REDACTED]"),
            ("token\n=abc", "token\n=abc"),
            ("token\u00a0=abc", "token\u00a0=[REDACTED]"),
            ("token\u3000=abc", "token\u3000=[REDACTED]"),
            ("token\ufeff=abc", "token\ufeff=[REDACTED]"),
            ("token\u200b=abc", "token\u200b=[REDACTED]"),
            ("accesstoken=1", "accesstoken=[REDACTED]"),
            ("ACCESSTOKEN=1", "ACCESSTOKEN=[REDACTED]"),
            ("CLIENTSECRET=1", "CLIENTSECRET=[REDACTED]"),
            ("USERPASSWORD=1", "USERPASSWORD=[REDACTED]"),
            ("REFRESHTOKEN=1", "REFRESHTOKEN=[REDACTED]"),
            ("IDTOKEN=1", "IDTOKEN=[REDACTED]"),
            ("sessiontoken=1", "sessiontoken=[REDACTED]"),
            ("authtoken=1", "authtoken=[REDACTED]"),
            ("token2=1", "token2=[REDACTED]"),
            ("password1=1", "password1=[REDACTED]"),
            ("access_token2=1", "access_token2=[REDACTED]"),
            ("apiKey2=1", "apiKey2=[REDACTED]"),
            ("myAccessToken2=1", "myAccessToken2=[REDACTED]"),
            ("access_token_v2=1", "access_token_v2=[REDACTED]"),
            ("client_secret_key=1", "client_secret_key=[REDACTED]"),
            ("x-api-key-v2=1", "x-api-key-v2=[REDACTED]"),
            ("token[]=abc", "token=[REDACTED]"),
            ("clientSecret\u00a0=1", "clientSecret\u00a0=[REDACTED]"),
            ('password="my secret pass"', 'password="[REDACTED]"'),
            ("token='a b c'", "token='[REDACTED]'"),
            ('{"password":"a\\"b"}', '{"password":"[REDACTED]"}'),
            ('password="unclosed sec', "password=[REDACTED]"),
            ("mytoken=5", "mytoken=5"),
            ("MYTOKEN=5", "MYTOKEN=5"),
            ("tokenize this", "tokenize this"),
            ("Secretary=1", "Secretary=1"),
            ("PasswordManager=1", "PasswordManager=1"),
            ("SessionIdle=1", "SessionIdle=1"),
            ("privacy key note", "privacy key note"),
            ("session timeout", "session timeout"),
            ("cookie recipe", "cookie recipe"),
            ("Cookie\u00a0:\u00a0SID=abc", "Cookie\u00a0:\u00a0[REDACTED]"),
            ("Cookie: SID=abc; x=y", "Cookie: [REDACTED]"),
            ("Cookie:\nnext line", "Cookie:\nnext line"),
            ("Bearer\u00a0abcdef123", "Bearer [REDACTED]"),
            ("token:\nplain next line", "token:\nplain next line"),
            ("accessToken=a1", "accessToken=[REDACTED]"),
            ("AccessToken=a1", "AccessToken=[REDACTED]"),
            ('{"accessToken":"abc123","refreshToken":"r1"}',
             '{"accessToken":"[REDACTED]","refreshToken":"[REDACTED]"}'),
            ("access_token=abc123", "access_token=[REDACTED]"),
            ("x-api-key=abc", "x-api-key=[REDACTED]"),
            ("accessTokenExtra=1", "accessTokenExtra=1"),
            ("secret=1", "secret=[REDACTED]"),
            ("auth=1", "auth=[REDACTED]"),
        ]
        for src, want in cases:
            self.assertEqual(box.ctx.eval(call % json.dumps(src)), want, repr(src))
        # Static: no lookbehind in the new regex lines (older Safari).
        js = server_static("app.js")
        for ln in js.split("\n"):
            if ln.strip().startswith(("var REPORT_CAMEL_SECRET =", "var REPORT_KV_SECRET =", "var REPORT_COOKIE_HEADER =")):
                self.assertNotIn("(?<!", ln)
        self.assertIn("(bearer|basic)", js)
        self.assertIn("var REPORT_COOKIE_HEADER", js)

    def test_pwa_connection_diagnostics_folds_then_masks(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890",
                "connected": True, "pcName": "token\n=SECRET42", "serverVersion": "1.0.0",
                "serverCompat": "ok"}
        box = PwaSandbox(conn)
        box.drain()
        box.ctx.eval("__els['connDiagCopy'].textContent = '연결 진단 복사';")
        box.enable_clipboard()
        box.click("connDiagCopy:click")
        copied = box.copied()
        self.assertNotIn("SECRET42", copied)
        self.assertIn("token =[REDACTED]", copied)
        # Unicode blank and a joined uppercase key on the label are masked too.
        for label, secret in (("token\u00a0=SECRET43", "SECRET43"),
                              ("accesstoken=SECRET44", "SECRET44"),
                              ("token2=SECRET45", "SECRET45"),
                              ('password="my secret 46"', "secret 46"),
                              ("Cookie\u00a0:\u00a0SID=SECRET47", "SECRET47"),
                              ("Bearer\u00a0SECRET48xx", "SECRET48xx")):
            box2 = PwaSandbox(dict(conn, pcName=label))
            box2.drain()
            box2.ctx.eval("__els['connDiagCopy'].textContent = '연결 진단 복사';")
            box2.enable_clipboard()
            box2.click("connDiagCopy:click")
            out = box2.copied()
            self.assertNotIn(secret, out, label)
            self.assertIn("[REDACTED]", out, label)

    def test_pwa_keep_awake_wake_lock_flow(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "tok-abcdef1234567890",
                "connected": True, "pcName": "HOME-PC", "serverVersion": "1.0.0",
                "serverCompat": "ok", "lastOkAt": 1}
        box = PwaSandbox.__new__(PwaSandbox)
        box.ctx = quickjs.Context()
        box.ctx.eval(PWA_PRELUDE)
        box.ctx.eval("var __wl={requests:0,released:0,type:''};"
                     "navigator.wakeLock={request:function(t){__wl.requests++; __wl.type=t;"
                     "return Promise.resolve({release:function(){__wl.released++; return Promise.resolve();}});}};")
        box.ctx.eval("__store['padremote.conn'] = " + json.dumps(json.dumps(conn)) + ";")
        box.ctx.eval(server_static("app.js"))
        box.drain()
        wl = lambda expr: box.ctx.eval(expr)
        self.assertEqual(wl("__wl.requests"), 1)
        self.assertEqual(wl("__wl.type"), "screen")
        self.assertEqual(wl("__wl.released"), 0)
        self.assertEqual(wl("__els['setKeepAwake'].checked"), True)
        # Hidden tab releases the lock; visible again re-acquires it.
        box.ctx.eval("__docHidden = true; __listeners['document:visibilitychange'][0]();")
        box.drain()
        self.assertEqual(wl("__wl.released"), 1)
        box.ctx.eval("__docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        self.assertEqual(wl("__wl.requests"), 2)
        # Toggle off releases; toggle on requests again.
        box.ctx.eval("__els['setKeepAwake'].checked = false; __listeners['setKeepAwake:change'][0]();")
        box.drain()
        self.assertEqual(wl("__wl.released"), 2)
        self.assertEqual(wl("__wl.requests"), 2)
        box.ctx.eval("__els['setKeepAwake'].checked = true; __listeners['setKeepAwake:change'][0]();")
        box.drain()
        self.assertEqual(wl("__wl.requests"), 3)
        # Disconnect releases the lock.
        box.ctx.eval("__docHidden = true; __listeners['document:visibilitychange'][0]();"
                     "__docHidden = false; __listeners['document:visibilitychange'][0]();")
        box.drain()
        # keepAwake is device-local: it is not part of the JSON backup.
        blob = box.export_backup()
        self.assertNotIn("keepAwake", json.dumps(blob))


class V0118CrystalGlassAndAuditTests(unittest.TestCase):
    """v1.0.0: crystal-glass tab bar (no frost blur, translucent pill), minimal remote
    redesign and the three audit fixes (ASCII host validation, Windows adapter command,
    Authorization / Proxy-Authorization header redaction)."""

    def test_valid_bind_host_ascii_only(self):
        # v1.0.0 audit: Unicode letters / fullwidth digits used to pass str.isalnum() but then
        # got 403 from the ASCII-only /setup Host guard.
        for bad in ("한글", "１２７.０.０.１", "pc-한글.local", "my_pc.local", "exa mple.com",
                    "host_1.local", "ａｂｃ"):
            self.assertFalse(core.is_valid_bind_host(bad), repr(bad))
        for ok in ("my-pc.local", "pc1", "PC-2.lan", "xn--9d0b.com", "192.168.0.12", "::1",
                   "fe80::1%Wi-Fi", "localhost"):
            self.assertTrue(core.is_valid_bind_host(ok), repr(ok))

    def test_windows_adapter_command_and_parse(self):
        with open(os.path.join(SERVER_DIR, "padremote_win.py"), "r", encoding="utf-8") as f:
            win_src = f.read()
        self.assertIn("Get-NetIPAddress | ", win_src)
        self.assertNotIn("-AddressFamily IPv4,IPv6", win_src)
        rows = [
            {"InterfaceAlias": "Wi-Fi", "IPAddress": "192.168.0.12", "AddressState": "Preferred"},
            {"InterfaceAlias": "vEthernet (WSL)", "IPAddress": "172.20.0.1", "AddressState": "Preferred"},
            {"InterfaceAlias": "Loopback Pseudo-Interface 1", "IPAddress": "127.0.0.1", "AddressState": "Deprecated"},
        ]
        captured = {}

        class FakeProc:
            stdout = json.dumps(rows).encode("utf-8")

        def fake_run(args, **kwargs):
            captured["args"] = args
            return FakeProc()

        original = win.subprocess.run
        win.subprocess.run = fake_run
        try:
            out = win._windows_adapter_addresses()
        finally:
            win.subprocess.run = original
        self.assertIn("Get-NetIPAddress | ", " ".join(captured.get("args", [])))
        self.assertNotIn("-AddressFamily", " ".join(captured.get("args", [])))
        self.assertIn({"ip": "192.168.0.12", "adapter": "Wi-Fi"}, out)
        self.assertIn({"ip": "172.20.0.1", "adapter": "vEthernet (WSL)"}, out)

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_auth_header_redaction(self):
        box = PwaSandbox({"host": "", "port": 8765, "token": "", "connected": False})
        js = server_static("app.js")
        box.ctx.eval(js[js.index("function reportMaskHost(host) {"):js.index("function reportNetText()")])
        call = "reportRedactSecrets(%s)"
        self.assertEqual(box.ctx.eval(call % json.dumps("Authorization: Token abcdef1234567890")),
                         "Authorization: [REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps('Proxy-Authorization: Digest username="u", response=zzz999')),
                         "Proxy-Authorization: [REDACTED]")
        self.assertEqual(box.ctx.eval(call % json.dumps("authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload")),
                         "authorization: [REDACTED]")
        out = box.ctx.eval(call % json.dumps("GET /api/status HTTP/1.1\nAuthorization: Token secret123456\nHost: pc"))
        self.assertNotIn("secret123456", out)
        self.assertIn("Authorization: [REDACTED]", out)
        self.assertIn("Host: pc", out)
        self.assertEqual(box.ctx.eval(call % json.dumps("plain text no headers")), "plain text no headers")

    @unittest.skipUnless(quickjs is not None, "quickjs is not installed")
    def test_pwa_dock_drag_and_glass_pill(self):
        # Load only the dock section of app.js (inside the IIFE) against a tiny DOM stub.
        js = server_static("app.js")
        dock_js = js[js.index('var TABS = ["pad", "media", "settings"];'):js.index('  // ------------------------------------------------------------------ compact 설정')]
        stub = (
            "var __els = {}; var __w = {}; var __vib = 0;\n"
            "function $(id) {\n"
            "  if (!__els[id]) {\n"
            "    __els[id] = { id: id, style: {}, hidden: false, clientWidth: id === 'dock' ? 320 : 0,\n"
            "      classList: { add: function(){}, remove: function(){}, toggle: function(){} },\n"
            "      addEventListener: function(ev, fn){ __w[id + ':' + ev] = fn; },\n"
            "      setAttribute: function(){}, removeAttribute: function(){} };\n"
            "  }\n"
            "  return __els[id];\n"
            "}\n"
            "function $$() { return []; }\n"
            "var document = { querySelector: function(){ return { classList: { toggle: function(){}, add: function(){}, remove: function(){} },\n"
            "  setAttribute: function(){}, removeAttribute: function(){} }; }, querySelectorAll: function(){ return []; } };\n"
            "function releaseDragLock(){} function clearMods(){}\n"
            "var window = { addEventListener: function(ev, fn){ __w['window:' + ev] = fn; }, scrollTo: function(){} };\n"
            "var navigator = { vibrate: function(ms){ __vib++; } };\n"
        )
        ctx = quickjs.Context()
        ctx.eval(stub)
        ctx.eval(dock_js)
        ctx.eval("selectTab('pad');")
        self.assertEqual(ctx.eval("__els['dockIndicator'].style.transform"), "translateX(0px) scale(1)")
        ctx.eval("selectTab('media');")
        self.assertEqual(ctx.eval("__els['dockIndicator'].style.transform"), "translateX(104px) scale(1)")
        self.assertFalse(ctx.eval("__els['page-media'].hidden"))
        self.assertTrue(ctx.eval("__els['page-pad'].hidden"))
        # Pointer drag: grab at x=104 → 1.07× magnify, move one cell right → follows and snaps to settings.
        ctx.eval("__w['dock:pointerdown']({pointerType:'touch', button:0, clientX:104, clientY:700, pointerId:1});")
        self.assertEqual(ctx.eval("__els['dockIndicator'].style.transform"), "translateX(104px) scale(1.07)")
        self.assertEqual(ctx.eval("__vib"), 1)
        ctx.eval("__w['window:pointermove']({clientX:208, clientY:702, pointerId:1});")
        self.assertEqual(ctx.eval("__els['dockIndicator'].style.transform"), "translateX(208px) scale(1.07)")
        self.assertGreaterEqual(ctx.eval("__vib"), 2)
        ctx.eval("__w['window:pointerup']({clientX:208, clientY:702, pointerId:1});")
        self.assertEqual(ctx.eval("__els['dockIndicator'].style.transform"), "translateX(208px) scale(1)")
        self.assertFalse(ctx.eval("__els['page-settings'].hidden"))
        self.assertLess(ctx.eval("suppressDockClickUntil"), ctx.eval("Date.now()") + 5000)
        self.assertGreater(ctx.eval("suppressDockClickUntil"), 0)
        # A tap without dragging keeps the current tab.
        ctx.eval("__w['dock:pointerdown']({pointerType:'touch', button:0, clientX:200, clientY:700, pointerId:2});")
        ctx.eval("__w['window:pointerup']({clientX:202, clientY:701, pointerId:2});")
        self.assertFalse(ctx.eval("__els['page-settings'].hidden"))
        self.assertEqual(ctx.eval("__els['dockIndicator'].style.transform"), "translateX(208px) scale(1)")

    def test_glass_and_minimal_layout_sources(self):
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        def src(rel):
            with open(os.path.join(root, rel), "r", encoding="utf-8") as f:
                return f.read()
        spec = src("src/dev/warage/padremote/UiSpec.java")
        drawable = src("src/dev/warage/padremote/LiquidGlassDrawable.java")
        dock = src("src/dev/warage/padremote/GlassDock.java")
        tabbar = src("src/dev/warage/padremote/LiquidGlassTabBar.java")
        views = src("src/dev/warage/padremote/Views.java")
        main = src("src/dev/warage/padremote/MainActivity.java")
        css = server_static("style.css")
        html = server_static("index.html")
        js = server_static("app.js")
        # 8 · 16 · 24 spacing scale, 28 − 4 = 24 concentric pill, 48dp touch, 0/4dp shadows.
        self.assertIn("ONE = 8;", spec)
        self.assertIn("TWO = 16;", spec)
        self.assertIn("THREE = 24;", spec)
        self.assertIn("BAR_OUTER_RADIUS = 28;", spec)
        self.assertIn("BAR_PADDING = 4;", spec)
        self.assertIn("BAR_INNER_RADIUS = BAR_OUTER_RADIUS - BAR_PADDING;", spec)
        self.assertIn("TOUCH_MIN = 48;", spec)
        self.assertIn("ELEVATION_FLAT_DP = 0;", spec)
        self.assertIn("ELEVATION_FLOATING_DP = 4;", spec)
        self.assertIn("LIGHT_CANVAS = 0xFFFFFFFF;", spec)
        self.assertIn("DARK_CANVAS = 0xFF000000;", spec)
        # Crystal glass, no frost blur, translucent glass pill (never opaque).
        self.assertNotIn("setRenderEffect", dock)
        self.assertNotIn("import android.graphics.RenderEffect", dock)
        self.assertNotIn("import android.graphics.RenderNode", dock)
        self.assertIn("setOnScrollChangeListener", dock)
        self.assertNotIn("new LinearGradient", drawable)
        self.assertNotIn("setRenderEffect", drawable)
        self.assertIn("LIGHT_PILL_FILL = 0x24000000;", spec)
        self.assertIn("DARK_PILL_FILL = 0x3DFFFFFF;", spec)
        self.assertIn("CRYSTAL_RIM_DP = 1.25f;", spec)
        self.assertIn("STYLE_INDICATOR", drawable)
        self.assertIn("GLASS_OPAQUE_FALLBACK", drawable)
        self.assertIn("canvas.isHardwareAccelerated()", drawable)
        self.assertIn("indicator.setBackground(LiquidGlassDrawable.indicator(c))", tabbar)
        self.assertIn("LiquidGlassTabBarModel.grabScale(grabbed)", tabbar)
        self.assertIn("performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)", tabbar)
        # Minimal remote: 1-line status header, 52% glass pad, borderless media sections, 자세히 보기.
        self.assertIn("headerSubtitle()", main)
        self.assertIn("0.52f", main)
        self.assertIn('Views.disclosure(page, Lang.t("more_details"), "pad_more", false)', main)
        self.assertIn('Views.disclosure(card, Lang.t("more_details"), "conn_more", false)', main)
        self.assertIn('Views.disclosure(page, Lang.t("more_details"), "media_power", false)', main)
        self.assertIn("static LinearLayout section(LinearLayout parent, String title)", views)
        self.assertIn("static Button selectedButton(", views)
        self.assertNotIn('Lang.t("padset_sec_summary")', main)
        self.assertNotIn('Lang.t("theme_summary")', main)
        # PWA alignment: pure solid background, no blur/gradient, translucent glass pill + rim.
        self.assertIn("--bg: #FFFFFF;", css)
        self.assertIn("--bg: #000000;", css)
        self.assertNotIn("backdrop-filter", css)
        self.assertNotIn("linear-gradient", css)
        self.assertIn("background: rgba(0, 0, 0, 0.14);", css)
        self.assertIn("background: rgba(255, 255, 255, 0.24);", css)
        self.assertIn("border: 1.25px solid rgba(255, 255, 255, 0.86);", css)
        self.assertIn(".dock::before {", css)
        self.assertIn("height: 72px;", css)
        self.assertIn("padding: 4px;", css)
        self.assertIn("scale(\" + (grabbed ? 1.07 : 1) + \")", js)
        self.assertIn("function initDockDrag()", js)
        self.assertIn("REPORT_AUTH_HEADER", js)
        self.assertIn('id="padMore"', html)
        self.assertIn('id="powerMore"', html)
        self.assertIn('id="connMore"', html)
        self.assertGreaterEqual(html.count("자세히 보기"), 3)
        # Windows PowerShell enumeration command fixed for the adapter list.
        with open(os.path.join(SERVER_DIR, "padremote_win.py"), "r", encoding="utf-8") as f:
            win_src = f.read()
        self.assertIn("Get-NetIPAddress | ", win_src)
        self.assertNotIn("-AddressFamily IPv4,IPv6", win_src)


class V0119PwaNumericFieldsTest(unittest.TestCase):
    """v1.0.0: every PWA numeric field — −/+ 1-step, direct keypad input, picker dialog and an
    explicit range error (never a silent clamp / 8765 fallback)."""

    def _settings(self, sb):
        return json.loads(sb.ctx.eval("localStorage.getItem('padremote.settings') || '{}'"))

    def test_port_out_of_range_shows_inline_error_and_blocks_connect(self):
        sb = PwaSandbox()
        sb.ctx.eval(
            "__els['hostInput'].value = '192.168.0.10';"
            "__els['tokenInput'].value = '0123456789abcdef0123456789abcdef';"
            "__els['portInput'].value = '70000';"
        )
        sb.click("portInput:input")
        self.assertEqual(sb.ctx.eval("__els['portError'].textContent"), "잘못된 값입니다 (허용 범위: 1~65535)")
        self.assertFalse(sb.ctx.eval("__els['portError'].hidden"))
        for listener in ("connConnect:click", "connTest:click", "oneTapRecover:click", "connCopyCmd:click"):
            sb.click(listener)
            self.assertIn("잘못된 값입니다 (허용 범위: 1~65535)", sb.ctx.eval("__els['toast'].textContent"), listener)
        self.assertEqual(sb.stored("conn"), None, "an invalid port never saves / connects")
        for raw in ("0", "65536"):
            sb.ctx.eval("__els['portInput'].value = %s;" % json.dumps(raw))
            sb.click("portInput:input")
            self.assertIn("허용 범위: 1~65535", sb.ctx.eval("__els['portError'].textContent"))
            self.assertFalse(sb.ctx.eval("__els['portError'].hidden"))
        # Empty and non-numeric are explained separately.
        sb.ctx.eval("__els['portInput'].value = '';")
        sb.click("portInput:input")
        self.assertEqual(sb.ctx.eval("__els['portError'].textContent"), "값을 입력하세요 (허용 범위: 1~65535)")
        sb.ctx.eval("__els['portInput'].value = 'abc';")
        sb.click("portInput:input")
        self.assertEqual(sb.ctx.eval("__els['portError'].textContent"), "숫자만 입력하세요 (허용 범위: 1~65535)")
        sb.ctx.eval("__els['portInput'].value = '8765';")
        sb.click("portInput:input")
        self.assertTrue(sb.ctx.eval("__els['portError'].hidden"))
        self.assertFalse(sb.ctx.eval("__els['portInput'].classList.contains('is-invalid')"))

    def test_port_step_buttons_and_picker_dialog(self):
        sb = PwaSandbox()
        sb.ctx.eval("__els['portInput'].value = '8765';")
        sb.click("portInc:click")
        self.assertEqual(sb.ctx.eval("__els['portInput'].value"), "8766")
        sb.click("portDec:click")
        sb.click("portDec:click")
        self.assertEqual(sb.ctx.eval("__els['portInput'].value"), "8764")
        sb.ctx.eval("__els['portInput'].value = '1';")
        sb.click("portDec:click")
        self.assertEqual(sb.ctx.eval("__els['portInput'].value"), "1", "step stops at the lower bound")
        sb.ctx.eval("__els['portInput'].value = '65535';")
        sb.click("portInc:click")
        self.assertEqual(sb.ctx.eval("__els['portInput'].value"), "65535", "step stops at the upper bound")
        sb.click("portPick:click")
        self.assertFalse(sb.ctx.eval("__els['numPickerBackdrop'].hidden"))
        self.assertEqual(sb.ctx.eval("__els['numPickerTitle'].textContent"), "포트 선택")
        self.assertEqual(sb.ctx.eval("__els['numPickerInput'].value"), "65535")
        sb.click("numPickerDec:click")
        self.assertEqual(sb.ctx.eval("__els['numPickerInput'].value"), "65534")
        sb.ctx.eval("__els['numPickerInput'].value = '65536';")
        sb.click("numPickerInput:input")
        self.assertTrue(sb.ctx.eval("__els['numPickerOk'].disabled"))
        self.assertEqual(sb.ctx.eval("__els['numPickerError'].textContent"), "잘못된 값입니다 (허용 범위: 1~65535)")
        sb.click("numPickerOk:click")  # blocked: dialog stays open, field unchanged
        self.assertFalse(sb.ctx.eval("__els['numPickerBackdrop'].hidden"))
        self.assertEqual(sb.ctx.eval("__els['portInput'].value"), "65535")
        sb.ctx.eval("__els['numPickerInput'].value = '9000';")
        sb.click("numPickerInput:input")
        sb.click("numPickerOk:click")
        self.assertTrue(sb.ctx.eval("__els['numPickerBackdrop'].hidden"))
        self.assertEqual(sb.ctx.eval("__els['portInput'].value"), "9000")

    def test_sensitivity_range_error_blocks_apply_and_valid_syncs_both_pages(self):
        sb = PwaSandbox(store={"settings": {"cursorSens": 100, "scrollSens": 100}})
        sb.ctx.eval("__els['cursorSensNum'].value = '500';")
        sb.click("cursorSensNum:input")
        self.assertEqual(sb.ctx.eval("__els['cursorSensErr'].textContent"), "잘못된 값입니다 (허용 범위: 20~300)")
        self.assertFalse(sb.ctx.eval("__els['cursorSensErr'].hidden"))
        self.assertEqual(self._settings(sb).get("cursorSens"), 100, "an out-of-range sensitivity is not applied")
        sb.ctx.eval("__els['cursorSensNum'].value = '19';")
        sb.click("cursorSensNum:input")
        self.assertIn("20~300", sb.ctx.eval("__els['cursorSensErr'].textContent"))
        self.assertEqual(self._settings(sb).get("cursorSens"), 100)
        sb.ctx.eval("__els['cursorSensNum'].value = '150';")
        sb.click("cursorSensNum:input")
        self.assertTrue(sb.ctx.eval("__els['cursorSensErr'].hidden"))
        self.assertEqual(self._settings(sb).get("cursorSens"), 150)
        self.assertEqual(sb.ctx.eval("__els['cursorSens'].value"), "150")
        self.assertEqual(sb.ctx.eval("__els['cursorSens2'].value"), "150")
        self.assertEqual(sb.ctx.eval("__els['cursorSens2Num'].value"), "150")
        self.assertEqual(sb.ctx.eval("__els['cursorSensVal'].textContent"), "150%")
        sb.click("cursorSensDec:click")
        self.assertEqual(self._settings(sb).get("cursorSens"), 149)
        self.assertEqual(sb.ctx.eval("__els['cursorSensNum'].value"), "149")
        self.assertEqual(sb.ctx.eval("__els['scrollSensNum'].value"), "100")
        sb.click("scrollSensInc:click")
        self.assertEqual(self._settings(sb).get("scrollSens"), 101)
        # The picker applies to both slider pages.
        sb.click("scrollSensPick:click")
        self.assertEqual(sb.ctx.eval("__els['numPickerTitle'].textContent"), "스크롤 감도 선택")
        sb.ctx.eval("__els['numPickerInput'].value = '300';")
        sb.click("numPickerInput:input")
        sb.click("numPickerOk:click")
        self.assertEqual(self._settings(sb).get("scrollSens"), 300)
        self.assertEqual(sb.ctx.eval("__els['scrollSens2Num'].value"), "300")
        self.assertEqual(sb.ctx.eval("__els['scrollSens2'].value"), "300")
        sb.click("scrollSens2Inc:click")
        self.assertEqual(sb.ctx.eval("__els['scrollSens2Num'].value"), "300", "step stops at 300")

    def test_volume_glass_numeric_fields_validate_and_sync(self):
        sb = PwaSandbox()
        sb.click("volInc:click")
        self.assertEqual(sb.ctx.eval("__store['padremote.volume']"), "51")
        self.assertEqual(sb.ctx.eval("__els['volNum'].value"), "51")
        sb.ctx.eval("__els['volNum'].value = '101';")
        sb.click("volNum:input")
        self.assertEqual(sb.ctx.eval("__els['volErr'].textContent"), "잘못된 값입니다 (허용 범위: 0~100)")
        self.assertEqual(sb.ctx.eval("__store['padremote.volume']"), "51")
        sb.ctx.eval("__els['dockGlassNum'].value = '-1';")
        sb.click("dockGlassNum:input")
        self.assertEqual(sb.ctx.eval("__els['dockGlassErr'].textContent"), "숫자만 입력하세요 (허용 범위: 0~100)")
        sb.ctx.eval("__els['dockGlassNum'].value = '70';")
        sb.click("dockGlassNum:input")
        self.assertTrue(sb.ctx.eval("__els['dockGlassErr'].hidden"))
        self.assertEqual(sb.ctx.eval("__els['dockGlass'].value"), "70")
        self.assertEqual(sb.ctx.eval("__els['dockGlassVal'].textContent"), "70%")
        sb.click("cardGlassInc:click")
        self.assertEqual(sb.ctx.eval("__els['cardGlassNum'].value"), "21")
        self.assertEqual(sb.ctx.eval("__els['cardGlass'].value"), "21")

    def test_pwa_assets_carry_unified_numeric_fields(self):
        html = server_static("index.html")
        css = server_static("style.css")
        js = server_static("app.js")
        for ident in ("portDec", "portInc", "portPick", "portError", "cursorSensNum", "cursorSensDec",
                      "cursorSensInc", "cursorSensPick", "cursorSensErr", "scrollSensNum", "scrollSensErr",
                      "cursorSens2Num", "scrollSens2Num", "volNum", "volDec", "volInc", "volPick", "volErr",
                      "dockGlassNum", "cardGlassNum", "numPickerInput", "numPickerOk", "numPickerCancel",
                      "numPickerError", "numPickerBackdrop"):
            self.assertIn('id="%s"' % ident, html, ident)
        self.assertIn('id="cursorSens" min="20" max="300" step="1"', html)
        self.assertIn('id="scrollSens" min="20" max="300" step="1"', html)
        self.assertIn('id="volSlider" min="0" max="100" step="1"', html)
        self.assertNotIn('step="5"', html)
        self.assertIn(".num-row { display: flex; align-items: center; gap: 8px; margin-top: 8px; }", css)
        self.assertIn(".num-step { min-width: 48px; min-height: 48px;", css)
        self.assertIn(".num-error { margin: 8px 0 0; color: var(--danger);", css)
        for fn in ("function numParse(raw, min, max)", "function numErrorText(r, min, max)",
                   "function bindNumControl(cfg)", "function openNumberPicker(cfg)", "function numPickerValidate()"):
            self.assertIn(fn, js)
        self.assertIn("잘못된 값입니다 (허용 범위: ", js)
        self.assertNotIn("if (!(port >= 1 && port <= 65535)) port = 8765;", js)
        self.assertNotIn('|| 8765);', js.split("function readConnInputs")[1].split("function testConnection")[0])

class V0120TokenAndAuditTests(unittest.TestCase):
    """v1.0.0: short 6-digit pairing code review (explicit error, leading zeros kept) + docs."""

    def test_token_problem_rules(self):
        # A 6-digit (or other short numeric) pairing code is named explicitly, never parsed as a number.
        self.assertEqual(core.token_problem("012345"), "short_code")
        self.assertEqual(core.token_problem("000000"), "short_code")
        self.assertEqual(core.token_problem("12345678"), "short_code")
        # Leading zeros are preserved because the token is text only.
        self.assertEqual(len("012345"), 6)
        self.assertEqual(core.token_problem("123456789"), "too_short")
        self.assertEqual(core.token_problem(""), "empty")
        self.assertEqual(core.token_problem("   "), "empty")
        self.assertEqual(core.token_problem(None), "empty")
        self.assertEqual(core.token_problem("abc"), "too_short")
        self.assertEqual(core.token_problem("0123456789abcde"), "too_short")  # 15 chars
        self.assertEqual(core.token_problem("0123456789abcdef"), "")
        self.assertEqual(core.token_problem("a" * 128), "")
        self.assertEqual(core.token_problem("a" * 129), "too_long")
        self.assertEqual(core.token_problem("abcdefghijklmnop!"), "chars")
        self.assertEqual(core.token_problem("한글한글한글한글한글"), "chars")

    def test_usable_config_token_rejects_short_numeric_code(self):
        self.assertIsNone(core._usable_config_token("012345"))
        self.assertIsNone(core._usable_config_token("abc"))
        self.assertEqual(core._usable_config_token(" 0123456789abcdef "), "0123456789abcdef")
        # A saved config holding a 6-digit code is re-issued instead of being trusted.
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, "config.json")
            with open(path, "w", encoding="utf-8") as f:
                json.dump({"token": "012345", "version": "1.0.0"}, f)
            token = core.load_or_create_token(path)
            self.assertRegex(token, r"^[0-9a-f]{32}$")
            self.assertNotEqual(token, "012345")

    def test_server_rejects_short_numeric_token_override_with_message(self):
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = server.main(["--token", "012345", "--no-browser", "--no-qr"])
        self.assertEqual(code, 2)
        msg = err.getvalue()
        self.assertIn("6-digit", msg)
        self.assertIn("not accepted as --token", msg)
        self.assertIn("/api/pair", msg)
        self.assertIn("012345", msg)

    def test_server_rejects_other_bad_token_overrides(self):
        for bad, needle in (("abc", "too short"), ("a" * 129, "too long"),
                            ("abcdefghijklmnop!", "letters, digits")):
            err = io.StringIO()
            with contextlib.redirect_stderr(err):
                code = server.main(["--token", bad, "--no-browser", "--no-qr"])
            self.assertEqual(code, 2, bad)
            self.assertIn(needle, err.getvalue())

    def _repo_text(self, *parts):
        with open(os.path.join(SERVER_DIR, "..", *parts), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0120_docs_and_version(self):
        self.assertEqual(core.VERSION, "1.0.0")
        notes = self._repo_text("docs", "releases", "v1.0.0.md")
        self.assertIn("versionCode 54", notes)
        self.assertIn("PadRemote-1.0.0.apk", notes)
        readme = self._repo_text("README.md")
        self.assertIn("v1.0.0", readme)
        self.assertIn("PadRemote-1.0.0.apk", readme)
        self.assertIn("versionCode 54", readme)
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        js = server_static("app.js")
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        pc_readme = self._repo_text("pc-server", "README.md")
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("token_problem", pc_readme)



class V0121BindHostAndVersionTests(unittest.TestCase):
    """v1.0.0 audit: --host \"[::1]\" must bind the canonical host (brackets stripped)."""

    def test_canonical_bind_host_strips_brackets_and_compresses_ipv6(self):
        self.assertEqual(core.canonical_bind_host("[::1]"), "::1")
        self.assertEqual(core.canonical_bind_host("[0:0:0:0:0:0:0:1]"), "::1")
        self.assertEqual(core.canonical_bind_host("[fe80::1%12]"), "fe80::1%12")
        self.assertEqual(core.canonical_bind_host("PC.Local"), "PC.Local")
        self.assertTrue(core.is_valid_bind_host("[::1]"))

    def test_make_server_binds_canonical_host_not_the_bracketed_text(self):
        captured = {}

        class _FakeSrv(object):
            def __init__(self, addr, handler, token, backend, web_dir, port, access):
                captured["addr"] = addr
                captured["port"] = port
                captured["access"] = access

        orig6 = server.PadRemoteServerV6
        orig4 = server.PadRemoteServer
        server.PadRemoteServerV6 = _FakeSrv
        server.PadRemoteServer = _FakeSrv
        try:
            server.make_server("[::1]", 8765, TOKEN, backend=FakeBackend())
            self.assertEqual(captured["addr"], ("::1", 8765))
            self.assertEqual(captured["access"].mode, "loopback")
            server.make_server("0.0.0.0", 8765, TOKEN, backend=FakeBackend())
            self.assertEqual(captured["addr"], ("0.0.0.0", 8765))
        finally:
            server.PadRemoteServerV6 = orig6
            server.PadRemoteServer = orig4

    def test_make_server_source_uses_canonical_bind_host(self):
        with open(os.path.join(SERVER_DIR, "padremote_server.py"), "r", encoding="utf-8") as f:
            src = f.read()
        self.assertIn("bind_host = core.canonical_bind_host(host)", src)
        self.assertIn("cls((bind_host, port), Handler, token, backend, web_dir, port, plan)", src)
        self.assertNotIn("cls((host, port), Handler", src)

    def test_v0121_docs_and_version(self):
        self.assertEqual(core.VERSION, "1.0.0")
        with open(os.path.join(SERVER_DIR, "..", "docs", "releases", "v1.0.0.md"), "r", encoding="utf-8") as f:
            notes = f.read()
        self.assertIn("versionCode 54", notes)
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("canonical_bind_host", notes)
        with open(os.path.join(SERVER_DIR, "README.md"), "r", encoding="utf-8") as f:
            pc_readme = f.read()
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("canonical_bind_host", pc_readme)
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        js = server_static("app.js")
        self.assertIn('var APP_VERSION = "1.0.0";', js)


class V0122PairingCodeTests(unittest.TestCase):
    """v1.0.0: short 6-digit one-time pairing code (2 min · single use · 5 attempts · rate limit)."""

    def _store(self, values=None, clock=None):
        seq = list(values) if values is not None else None
        calls = {"n": 0}

        def randbelow(limit):
            if seq is not None:
                v = seq[min(calls["n"], len(seq) - 1)]
            else:
                v = 42
            calls["n"] += 1
            return v

        return core.PairingCodes(clock=clock, randbelow=randbelow)

    # ---- constants + format ----
    def test_constants_and_format(self):
        self.assertEqual(core.PAIR_CODE_LEN, 6)
        self.assertEqual(core.PAIR_CODE_TTL_S, 120.0)
        self.assertEqual(core.PAIR_CODE_MAX_ATTEMPTS, 5)
        store = core.PairingCodes()
        for _ in range(200):
            code = store.issue()
            self.assertRegex(code, r"^[0-9]{6}$")
            self.assertIsInstance(code, str)

    def test_leading_zero_is_kept(self):
        store = self._store([42, 42, 7])
        self.assertEqual(store.issue(now=0.0), "000042")
        self.assertEqual(store.active(now=1.0), "000042")
        self.assertEqual(store.redeem("000042", now=2.0), (core.PAIR_OK, 0))
        # a new code avoids repeating the previous one when the generator allows it
        store2 = self._store([42, 42, 7])
        self.assertEqual(store2.issue(now=0.0), "000042")
        self.assertEqual(store2.issue(now=1.0), "000007")

    def test_is_pair_code_rules(self):
        for ok in ("012345", "000000", "999999"):
            self.assertTrue(core.is_pair_code(ok), ok)
        for bad in ("12345", "1234567", "123456 ", " 123456", "abcdef", "１２３４５６",
                    123456, None, "", "0123456789abcdef0123456789abcdef", "01234\n"):
            self.assertFalse(core.is_pair_code(bad), repr(bad))

    # ---- expiry ----
    def test_expires_after_120_seconds(self):
        store = self._store([123456])
        code = store.issue(now=1000.0)
        self.assertEqual(code, "123456")
        self.assertEqual(store.active(now=1000.0 + 119.999), "123456")
        self.assertEqual(store.redeem(code, now=1000.0 + 119.999), (core.PAIR_OK, 0))
        store = self._store([123456])
        code = store.issue(now=1000.0)
        self.assertEqual(store.active(now=1000.0 + 120.0), "")
        self.assertEqual(store.redeem(code, now=1000.0 + 120.0), (core.PAIR_EXPIRED, 0))
        self.assertEqual(store.redeem(code, now=1000.0 + 121.0), (core.PAIR_EXPIRED, 0))
        self.assertEqual(store.remaining_s(now=1000.0 + 120.0), 0.0)

    def test_no_code_issued_is_expired_and_never_ok(self):
        store = self._store([123456])
        self.assertEqual(store.redeem("123456"), (core.PAIR_EXPIRED, 0))
        self.assertEqual(store.active(), "")
        self.assertEqual(store.remaining_s(), 0.0)

    # ---- single use + concurrency ----
    def test_single_use(self):
        store = self._store([123456])
        code = store.issue(now=0.0)
        self.assertEqual(store.redeem(code, now=1.0), (core.PAIR_OK, 0))
        self.assertEqual(store.redeem(code, now=2.0), (core.PAIR_USED, 0))
        self.assertEqual(store.active(now=3.0), "")
        self.assertEqual(store.remaining_s(now=3.0), 0.0)

    def test_concurrent_redeem_only_one_wins(self):
        store = self._store([654321])
        code = store.issue(now=0.0)
        n = 16
        barrier = threading.Barrier(n)
        results = []
        lock = threading.Lock()

        def worker():
            barrier.wait()
            r = store.redeem(code, now=1.0)
            with lock:
                results.append(r[0])

        threads = [threading.Thread(target=worker) for _ in range(n)]
        for t in threads:
            t.start()
        for t in threads:
            t.join()
        self.assertEqual(results.count(core.PAIR_OK), 1, results)
        self.assertEqual(results.count(core.PAIR_USED), n - 1, results)

    # ---- attempts ----
    def test_five_wrong_attempts_burn_the_code(self):
        store = self._store([123456])
        code = store.issue(now=0.0)
        self.assertEqual(store.attempts_left(now=1.0), 5)
        for left in (4, 3, 2, 1):
            res, n = store.redeem("000000", now=1.0)
            self.assertEqual((res, n), (core.PAIR_INVALID, left))
        res, n = store.redeem("000000", now=1.0)
        self.assertEqual((res, n), (core.PAIR_TOO_MANY, 0))
        # the correct code no longer works once the 5 misses burned it
        self.assertEqual(store.redeem(code, now=1.0), (core.PAIR_TOO_MANY, 0))
        self.assertEqual(store.active(now=1.0), "")
        # a fresh code is issued and works again
        store2_code = store.issue(now=2.0)
        self.assertEqual(store.redeem(store2_code, now=3.0), (core.PAIR_OK, 0))

    def test_bad_format_spends_no_attempt(self):
        store = self._store([123456])
        code = store.issue(now=0.0)
        for bad in (None, 123456, "12345", "1234567", "１２３４５６", "abcdef", ["123456"]):
            self.assertEqual(store.redeem(bad, now=1.0), (core.PAIR_BAD_FORMAT, 0), repr(bad))
        self.assertEqual(store.attempts_left(now=1.0), 5)
        self.assertEqual(store.redeem(code, now=1.0), (core.PAIR_OK, 0))

    def test_new_issue_invalidates_previous_code(self):
        store = self._store([111111, 222222])
        c1 = store.issue(now=0.0)
        c2 = store.issue(now=1.0)
        self.assertEqual((c1, c2), ("111111", "222222"))
        self.assertEqual(store.redeem(c1, now=2.0), (core.PAIR_INVALID, 4))
        self.assertEqual(store.redeem(c2, now=2.0), (core.PAIR_OK, 0))

    def test_clock_backwards_or_nan_does_not_expire(self):
        store = self._store([123456])
        code = store.issue(now=100.0)
        # a clock value below issued_at is clamped to elapsed 0 (still live, no crash)
        self.assertEqual(store.active(now=50.0), code)
        self.assertEqual(store.active(now=float("nan")), code)
        self.assertEqual(store.redeem(code, now=float("inf")), (core.PAIR_OK, 0))

    # ---- dispatch /api/pair ----
    def _dispatch_pair(self, store, body, method="POST", headers=None, token=TOKEN):
        return core.dispatch(BACKEND, method, "/api/pair", headers or {}, body, token, pairing=store)

    def test_api_pair_exchanges_code_for_token_without_token_header(self):
        store = self._store([42], clock=lambda: 0.0)
        code = store.issue()
        self.assertEqual(code, "000042")
        self.assertEqual(store.active(), "000042")
        # redeem through dispatch with the store clock advanced 1 s past issue()
        store2 = self._store([42], clock=lambda: 1.0)
        code2 = store2.issue(now=0.0)  # issued at 0.0 via explicit now; clock 1.0 → elapsed 1s
        self.assertEqual(code2, "000042")
        status, obj = self._dispatch_pair(store2, json.dumps({"code": "000042"}))
        self.assertEqual(status, 200)
        self.assertTrue(obj["ok"])
        self.assertEqual(obj["token"], TOKEN)
        self.assertEqual(obj["version"], "1.0.0")
        self.assertEqual(obj["server"], "TEST-PC")
        self.assertEqual(BACKEND.calls, [])
        # the leading zero survived the JSON string round trip
        self.assertIn('"code": "000042"', json.dumps({"code": "000042"}))

    def test_api_pair_refusals_and_attempt_count(self):
        clock = {"t": 0.0}
        store = self._store([42], clock=lambda: clock["t"])
        code = store.issue()
        # malformed codes → 400 invalid_code_format, no attempt spent
        for body in ('{"code":123456}', '{"code":"12345"}', '{"code":"abcdef"}',
                     '{"code":null}', '{"code":"０１２３４５"}', '{"code":42}'):
            status, obj = self._dispatch_pair(store, body)
            self.assertEqual(status, 400, body)
            self.assertEqual(obj["error"], "invalid_code_format", body)
        self.assertEqual(store.attempts_left(now=0.0), 5)
        # invalid JSON
        for raw in ("", "{", "[]", '"x"', "null"):
            status, obj = self._dispatch_pair(store, raw)
            self.assertIn(status, (400,), raw)
            self.assertEqual(obj["error"], "invalid_json", raw)
        # wrong code → 401 invalid_code with attemptsLeft
        status, obj = self._dispatch_pair(store, '{"code":"999999"}')
        self.assertEqual(status, 403)
        self.assertEqual(obj["error"], "invalid_code")
        self.assertEqual(obj["attemptsLeft"], 4)
        # 4 more wrong guesses burn the code
        for left in (3, 2, 1):
            status, obj = self._dispatch_pair(store, '{"code":"999999"}')
            self.assertEqual(status, 403)
            self.assertEqual(obj["attemptsLeft"], left)
        status, obj = self._dispatch_pair(store, '{"code":"999999"}')
        self.assertEqual(status, 403)
        self.assertEqual(obj["error"], "code_attempts_exceeded")
        # the real code is dead too
        status, obj = self._dispatch_pair(store, json.dumps({"code": code}))
        self.assertEqual(status, 403)
        self.assertEqual(obj["error"], "code_attempts_exceeded")

    def test_api_pair_expired_and_used(self):
        clock = {"t": 10.0}
        store = self._store([7], clock=lambda: clock["t"])
        code = store.issue()
        clock["t"] = 10.0 + 120.0
        status, obj = self._dispatch_pair(store, json.dumps({"code": code}))
        self.assertEqual(status, 403)
        self.assertEqual(obj["error"], "code_expired")
        clock["t"] = 10.0 + 121.0
        store.issue()
        clock["t"] = 130.0
        status, obj = self._dispatch_pair(store, json.dumps({"code": store.active(now=130.0)}))
        self.assertEqual(status, 200)
        status, obj = self._dispatch_pair(store, json.dumps({"code": store0(store)}))
        self.assertEqual(status, 403)
        self.assertEqual(obj["error"], "code_used")

    def test_api_pair_method_and_unavailable(self):
        store = self._store([123456])
        store.issue()
        status, obj = core.dispatch(BACKEND, "GET", "/api/pair", {}, None, TOKEN, pairing=store)
        self.assertEqual(status, 405)
        self.assertEqual(obj["error"], "method_not_allowed")
        status, obj = core.dispatch(BACKEND, "POST", "/api/pair", {}, '{"code":"123456"}', TOKEN)
        self.assertEqual(status, 404)
        self.assertEqual(obj["error"], "pairing_unavailable")
        # a store whose token is empty must never hand out an empty token
        status, obj = self._dispatch_pair(store, '{"code":"123456"}', token="")
        self.assertEqual(status, 500)

    def test_api_pair_does_not_accept_token_header_as_credential(self):
        store = self._store([123456])
        store.issue()
        status, obj = self._dispatch_pair(store, "{}", headers={core.TOKEN_HEADER: TOKEN})
        self.assertEqual(status, 400)
        # other routes still require the token header
        status, obj = core.dispatch(BACKEND, "GET", "/api/status", {}, None, TOKEN)
        self.assertEqual(status, 401)

    def test_features_and_capabilities_advertise_pair_code(self):
        self.assertIn("pair_code", core.FEATURES)
        self.assertIn("pair_code", core.CAPABILITIES)
        status, obj = core.dispatch(BACKEND, "GET", "/api/status", {core.TOKEN_HEADER: TOKEN}, None, TOKEN)
        self.assertEqual(status, 200)
        self.assertIn("pair_code", obj["features"])
        self.assertIn("pair_code", obj["capabilities"])
        status, obj = core.dispatch(BACKEND, "GET", "/api/ping", {core.TOKEN_HEADER: TOKEN}, None, TOKEN)
        self.assertEqual(status, 200)
        self.assertIn("pair_code", obj["capabilities"])


def store0(store):
    """Test helper: the code that was just consumed (kept as text by the store for code_used)."""
    with store._lock:
        return store._code if store._used else ""


class V0122PairingHttpTests(unittest.TestCase):
    """v1.0.0 over real HTTP: /setup issues the code, /api/pair exchanges it, throttle counts 401s."""

    def _serve(self, bind, adapters=None, primary=None):
        old_addrs, old_primary = win.lan_addresses, win.local_ip
        if adapters is not None:
            win.lan_addresses = lambda: list(adapters)
        if primary is not None:
            win.local_ip = lambda: primary
        try:
            srv = server.make_server(bind, 0, TOKEN, FakeBackend())
        finally:
            win.lan_addresses, win.local_ip = old_addrs, old_primary
        port = srv.server_address[1]
        srv.port = port
        thread = threading.Thread(target=srv.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
        thread.start()
        return srv, port

    def _req(self, port, method, path, body=None, headers=None):
        conn = http.client.HTTPConnection("127.0.0.1", port, timeout=5)
        try:
            data = None
            hdrs = dict(headers or {})
            if body is not None:
                data = json.dumps(body).encode("utf-8")
                hdrs.setdefault("Content-Type", "application/json")
            conn.request(method, path, body=data, headers=hdrs)
            res = conn.getresponse()
            raw = res.read()
            out = {k.lower(): v for k, v in res.getheaders()}
            return res.status, out, raw.decode("utf-8", "replace")
        finally:
            conn.close()

    ADAPTERS = [{"ip": "192.168.88.5", "adapter": "Wi-Fi"}]

    def test_setup_shows_6_digit_code_and_post_pair_returns_token(self):
        srv, port = self._serve("0.0.0.0", adapters=self.ADAPTERS, primary="192.168.88.5")
        try:
            status, headers, html = self._req(port, "GET", "/setup")
            self.assertEqual(status, 200)
            self.assertIn('id="pairCodePanel"', html)
            self.assertIn('id="pairCode"', html)
            self.assertIn('id="pairTimer"', html)
            self.assertIn('id="pairNew"', html)
            self.assertIn("2분", html)
            code = srv.pairing.active()
            self.assertRegex(code, r"^[0-9]{6}$")
            self.assertIn('>%s<' % code, html)
            # redeem the code the page showed through POST /api/pair (no token header)
            status, headers, body = self._req(port, "POST", "/api/pair", {"code": code})
            self.assertEqual(status, 200, body)
            obj = json.loads(body)
            self.assertEqual(obj["token"], TOKEN)
            self.assertNotIn("Cache-Control: public", body)
            self.assertEqual(headers.get("cache-control"), "no-store")
            # the token now opens /api/status
            status, _, body = self._req(port, "GET", "/api/status", headers={core.TOKEN_HEADER: TOKEN})
            self.assertEqual(status, 200)
            # the same code is single-use → code_used
            status, _, body = self._req(port, "POST", "/api/pair", {"code": code})
            self.assertEqual(status, 403)
            self.assertEqual(json.loads(body)["error"], "code_used")
        finally:
            srv.shutdown()
            srv.server_close()

    def test_setup_get_rotates_and_head_does_not_change_code(self):
        srv, port = self._serve("0.0.0.0", adapters=self.ADAPTERS, primary="192.168.88.5")
        try:
            status, _, html1 = self._req(port, "GET", "/setup")
            self.assertEqual(status, 200)
            first = srv.pairing.active()
            status, hhead, hbody = self._req(port, "HEAD", "/setup")
            self.assertEqual(status, 200)
            self.assertEqual(hbody, "")
            self.assertEqual(srv.pairing.active(), first, "HEAD /setup must not rotate the code")
            status, _, html2 = self._req(port, "GET", "/setup")
            second = srv.pairing.active()
            self.assertRegex(second, r"^[0-9]{6}$")
            self.assertIn('>%s<' % second, html2)
            # old code no longer works after a new GET
            status, _, body = self._req(port, "POST", "/api/pair", {"code": first})
            self.assertEqual(status, 403)
            self.assertEqual(json.loads(body)["error"], "invalid_code")
            # GET and HEAD /setup advertise the same Content-Length (placeholder has the same width)
            gcode, ghead, _ = self._req(port, "GET", "/setup")
            hcode, hhead, _ = self._req(port, "HEAD", "/setup")
            self.assertEqual(gcode, 200)
            self.assertEqual(hcode, 200)
            self.assertEqual(hhead.get("content-length"), ghead.get("content-length"))
        finally:
            srv.shutdown()
            srv.server_close()

    def test_loopback_setup_hides_pair_code_panel(self):
        srv, port = self._serve("127.0.0.1")
        try:
            status, _, html = self._req(port, "GET", "/setup")
            self.assertEqual(status, 200)
            self.assertNotIn('id="pairCodePanel"', html)
            self.assertEqual(srv.pairing.active(), "")
        finally:
            srv.shutdown()
            srv.server_close()

    def test_pair_failures_feed_the_auth_throttle_regression(self):
        srv, port = self._serve("0.0.0.0", adapters=self.ADAPTERS, primary="192.168.88.5")
        try:
            # 2 codes × 5 wrong guesses = 10 failed auths inside the 60 s window → 429 lockout
            statuses = []
            last = None
            for _ in range(2):
                srv.pairing.issue()
                for i in range(5):
                    status, headers, body = self._req(port, "POST", "/api/pair", {"code": "%06d" % (999000 + i)})
                    statuses.append(status)
                    last = json.loads(body)
            self.assertEqual(statuses, [403] * 10, statuses)
            self.assertEqual(last["error"], "code_attempts_exceeded")
            # the 11th request (even with the right code) is refused by the throttle: 429 + Retry-After
            srv.pairing.issue()
            good = srv.pairing.active()
            status, headers, body = self._req(port, "POST", "/api/pair", {"code": good})
            self.assertEqual(status, 429)
            self.assertEqual(json.loads(body)["error"], "too_many_attempts")
            self.assertGreater(int(headers.get("retry-after", "0")), 0)
            # the live code was not consumed by the throttled request
            self.assertEqual(srv.pairing.active(), good)
        finally:
            srv.shutdown()
            srv.server_close()

    def test_api_pair_keeps_origin_and_host_guards(self):
        srv, port = self._serve("0.0.0.0", adapters=self.ADAPTERS, primary="192.168.88.5")
        try:
            srv.pairing.issue()
            code = srv.pairing.active()
            status, _, body = self._req(port, "POST", "/api/pair", {"code": code},
                                        headers={"Origin": "http://evil.example"})
            self.assertEqual(status, 403)
            self.assertEqual(json.loads(body)["error"], "forbidden_origin")
            status, _, body = self._req(port, "POST", "/api/pair", {"code": code},
                                        headers={"Host": "evil.example:%d" % port})
            self.assertEqual(status, 403)
            self.assertEqual(json.loads(body)["error"], "forbidden_host")
            status, _, body = self._req(port, "POST", "/api/pair", {"code": code},
                                        headers={"Sec-Fetch-Site": "cross-site"})
            self.assertEqual(status, 403)
            # the blocked requests did not spend the code
            self.assertEqual(srv.pairing.active(), code)
        finally:
            srv.shutdown()
            srv.server_close()

    def test_v0122_version_docs_and_source_contracts(self):
        self.assertEqual(core.VERSION, "1.0.0")
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        def read(rel):
            with open(os.path.join(root, rel), "r", encoding="utf-8") as f:
                return f.read()
        notes = read(os.path.join("docs", "releases", "v1.0.0.md"))
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        self.assertIn("PairingCodes", notes)
        self.assertIn("/api/pair", notes)
        self.assertIn("DOWNLOAD_URL_MAX", notes)
        self.assertNotIn("__APK_SHA__", notes)
        self.assertIn("## 변경점 (v1.0.0)", read("CHANGELOG.md"))
        pc_readme = read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("/api/pair", pc_readme)
        self.assertIn("PairingCodes", pc_readme)
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        js = server_static("app.js")
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        css = server_static("setup.css")
        self.assertIn(".setup-code", css)
        setup_js = server_static("setup.js")
        self.assertIn("pairTimer", setup_js)
        self.assertIn("pairNew", setup_js)
        self.assertIn("120000", setup_js)
        core_src = read(os.path.join("pc-server", "padremote_core.py"))
        for needle in ("class PairingCodes", "PAIR_CODE_TTL_S = 120.0", "PAIR_CODE_MAX_ATTEMPTS = 5",
                       "def _dispatch_pair", '"/api/pair"', "hmac.compare_digest(self._code, code)",
                       "self._used = True"):
            self.assertIn(needle, core_src, needle)
        server_src = read(os.path.join("pc-server", "padremote_server.py"))
        self.assertIn("self.pairing = core.PairingCodes()", server_src)
        self.assertIn("pairing=getattr(self.server, \"pairing\", None)", server_src)
        self.assertIn("pairing_codes.issue() if issue_code else \"000000\"", server_src)
        app_java = read(os.path.join("src", "dev", "warage", "padremote", "MainActivity.java"))
        for needle in ("RemoteLink.isPairCode(tokenText)", "pairAndThen(", "client.pair(code)",
                       "PairingCode.parse(", "pairErrorView", "ACCESSIBILITY_LIVE_REGION_POLITE",
                       "&& !RemoteLink.isPairCode(tokenText)"):
            self.assertIn(needle, app_java, needle)
        self.assertIn("copyReleasePage", app_java)
        self.assertIn("shareReleasePage", app_java)
        self.assertIn("ACTION_SEND", app_java)
        self.assertIn("UpdateCenter.shaExpanded(this)", app_java)
        pairing_java = read(os.path.join("src", "dev", "warage", "padremote", "PairingCode.java"))
        self.assertIn("public static boolean isCode(String text)", pairing_java)
        self.assertIn("ERR_RATE_LIMITED", pairing_java)

@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0123PwaPairingCodeTests(unittest.TestCase):
    """v1.0.0: iPhone Safari PWA 6-digit one-time pairing code field (POST /api/pair)."""

    def _box(self, conn=None):
        sb = PwaSandbox(conn)
        sb.ctx.eval(
            "var __pairLog = [];\n"
            "fetch = function(path, opts){\n"
            "  __pairLog.push({path: path, method: (opts && opts.method) || 'GET', body: (opts && opts.body) || '', headers: (opts && opts.headers) || {}});\n"
            "  var r = __fetchQueue.shift() || {status:200, data:{ok:true}};\n"
            "  return Promise.resolve({ ok: r.status < 400, status: r.status, json: function(){ return Promise.resolve(r.data || {}); } });\n"
            "};\n"
            "__els['hostInput'].value = '192.168.0.12';\n"
            "__els['portInput'].value = '8765';\n"
        )
        return sb

    def _log(self, sb):
        return json.loads(sb.ctx.eval("JSON.stringify(__pairLog)"))

    def test_sixth_digit_exchanges_code_and_saves_only_the_token(self):
        sb = self._box()
        token = "0123456789abcdef0123456789abcdef"
        sb.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, token:'%s', version:'1.0.0', server:'HOME-PC'}});" % token)
        sb.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'1.0.0', serverVersion:'1.0.0', capabilities:['pair_code']}});")
        sb.ctx.eval("__els['pairCodeInput'].value = '012345';")
        sb.click("pairCodeInput:input")
        log = self._log(sb)
        self.assertEqual(log[0]["path"], "/api/pair")
        self.assertEqual(log[0]["method"], "POST")
        self.assertEqual(json.loads(log[0]["body"]), {"code": "012345"})
        self.assertNotIn("X-PadRemote-Token", log[0]["headers"])
        self.assertEqual(log[1]["path"], "/api/status")
        self.assertEqual(log[1]["headers"].get("X-PadRemote-Token"), token)
        self.assertEqual(sb.stored("conn")["token"], token)
        self.assertEqual(sb.stored("conn")["host"], "192.168.0.12")
        self.assertEqual(sb.stored("conn")["port"], 8765)
        self.assertEqual(sb.el("pairCodeInput")["value"], "", "the code field is cleared after pairing")
        self.assertEqual(sb.el("pairCodeErr")["text"], "")
        self.assertTrue(sb.el("pairCodeErr")["hidden"])
        self.assertIn("6자리 코드로 연결됐어요", sb.el("toast")["text"])
        self.assertEqual(sb.el("tokenInput")["value"], token)
        raw = sb.ctx.eval("__store['padremote.conn']")
        self.assertNotIn('"token":"012345"', raw)
        self.assertNotIn('"code"', raw, "the 6-digit code itself is never written to localStorage")

    def test_wrong_code_shows_attempts_left_and_edit_clears_error(self):
        sb = self._box()
        sb.ctx.eval("__fetchQueue.push({status:403, data:{ok:false, error:'invalid_code', attemptsLeft:4}});")
        sb.ctx.eval("__els['pairCodeInput'].value = '012345';")
        sb.click("pairCodeInput:input")
        self.assertEqual(sb.el("pairCodeErr")["text"], "6자리 코드가 올바르지 않아요 (남은 시도 4회).")
        self.assertFalse(sb.el("pairCodeErr")["hidden"])
        self.assertIsNone(sb.stored("conn"))
        self.assertEqual(len(self._log(sb)), 1)
        # the same failed code is not re-sent automatically (repeated input event, same value)
        sb.click("pairCodeInput:input")
        self.assertEqual(len(self._log(sb)), 1)
        # editing the field clears the error immediately (재입력)
        sb.ctx.eval("__els['pairCodeInput'].value = '01234';")
        sb.click("pairCodeInput:input")
        self.assertEqual(sb.el("pairCodeErr")["text"], "")
        self.assertTrue(sb.el("pairCodeErr")["hidden"])
        # a new 6-digit code auto-sends again; a failure is shown
        sb.ctx.eval("__fetchQueue.push({status:403, data:{ok:false, error:'code_expired'}});")
        sb.ctx.eval("__els['pairCodeInput'].value = '012346';")
        sb.click("pairCodeInput:input")
        self.assertEqual(sb.el("pairCodeErr")["text"], "코드가 만료됐어요 — PC 화면에서 새 6자리 코드를 받으세요.")
        self.assertEqual(len(self._log(sb)), 2)
        # [코드로 연결] retries the failed code manually
        sb.ctx.eval("__fetchQueue.push({status:403, data:{ok:false, error:'code_used'}});")
        sb.click("pairCodeBtn:click")
        self.assertEqual(len(self._log(sb)), 3)
        self.assertEqual(sb.el("pairCodeErr")["text"], "이미 사용한 코드예요 — PC 화면에서 새 6자리 코드를 받으세요.")

    def test_error_messages_cover_every_server_refusal(self):
        cases = [
            (403, {"ok": False, "error": "invalid_code", "attemptsLeft": 1}, "남은 시도 1회"),
            (403, {"ok": False, "error": "invalid_code"}, "올바르지 않아요"),
            (403, {"ok": False, "error": "code_expired"}, "만료됐어요"),
            (403, {"ok": False, "error": "code_used"}, "이미 사용한 코드예요"),
            (403, {"ok": False, "error": "code_attempts_exceeded"}, "시도 횟수를 초과했어요"),
            (400, {"ok": False, "error": "invalid_code_format"}, "6자리 숫자 코드를 입력하세요"),
            (429, {"ok": False, "error": "too_many_attempts"}, "시도가 너무 많아요"),
            (404, {"ok": False, "error": "pairing_unavailable"}, "지원하지 않아요"),
            (405, {"ok": False, "error": "method_not_allowed"}, "지원하지 않아요"),
            (403, {"ok": False, "error": "forbidden_host"}, "거부했어요"),
            (403, {"ok": False, "error": "forbidden_origin"}, "거부했어요"),
            (500, {"ok": False, "error": "server_error"}, "PC 서버 오류"),
        ]
        for status, data, needle in cases:
            sb = self._box()
            sb.ctx.eval("__fetchQueue.push(%s);" % json.dumps({"status": status, "data": data}))
            sb.ctx.eval("__els['pairCodeInput'].value = '012345';")
            sb.click("pairCodeInput:input")
            text = sb.el("pairCodeErr")["text"]
            self.assertIn(needle, text, (status, data))
            self.assertFalse(sb.el("pairCodeErr")["hidden"])
            self.assertIsNone(sb.stored("conn"), (status, data))

    def test_network_failure_maps_to_inline_message(self):
        sb = self._box()
        sb.ctx.eval("fetch = function(path, opts){ return Promise.reject({name: 'TypeError'}); };")
        sb.ctx.eval("__els['pairCodeInput'].value = '012345';")
        sb.click("pairCodeInput:input")
        self.assertEqual(sb.el("pairCodeErr")["text"], "PC에 연결하지 못해 6자리 코드를 확인할 수 없어요.")

    def test_code_input_is_digits_only_max_six_and_rejects_short_codes(self):
        sb = self._box()
        sb.ctx.eval("__fetchQueue.push({status:403, data:{ok:false, error:'invalid_code', attemptsLeft:3}});")
        sb.ctx.eval("__els['pairCodeInput'].value = '01a2 34567';")
        sb.click("pairCodeInput:input")
        self.assertEqual(sb.el("pairCodeInput")["value"], "012345")
        self.assertEqual(json.loads(self._log(sb)[0]["body"]), {"code": "012345"})
        sb2 = self._box()
        sb2.ctx.eval("__els['pairCodeInput'].value = '12345';")
        sb2.click("pairCodeInput:input")
        self.assertEqual(len(self._log(sb2)), 0, "a 5-digit value never posts to /api/pair")
        sb2.click("pairCodeBtn:click")
        self.assertEqual(sb2.el("pairCodeErr")["text"], "6자리 숫자 코드를 입력하세요 (앞자리 0 포함).")
        self.assertEqual(len(self._log(sb2)), 0)

    def test_missing_host_or_bad_port_shows_inline_error_without_posting(self):
        sb = PwaSandbox()
        sb.ctx.eval("var __pairLog = []; fetch = function(path, opts){ __pairLog.push(path); return Promise.resolve({ok:true, status:200, json:function(){return Promise.resolve({ok:true});}}); };")
        sb.ctx.eval("__els['portInput'].value = '8765'; __els['pairCodeInput'].value = '012345';")
        sb.click("pairCodeInput:input")
        self.assertEqual(sb.el("pairCodeErr")["text"], "PC IP 주소를 확인하세요.")
        self.assertEqual(json.loads(sb.ctx.eval("JSON.stringify(__pairLog)")), [])
        sb2 = PwaSandbox()
        sb2.ctx.eval("var __pairLog = []; fetch = function(path, opts){ __pairLog.push(path); return Promise.resolve({ok:true, status:200, json:function(){return Promise.resolve({ok:true});}}); };")
        sb2.ctx.eval("__els['hostInput'].value = '192.168.0.12'; __els['portInput'].value = '70000'; __els['pairCodeInput'].value = '012345';")
        sb2.click("pairCodeInput:input")
        self.assertIn("허용 범위: 1~65535", sb2.el("pairCodeErr")["text"])
        self.assertEqual(json.loads(sb2.ctx.eval("JSON.stringify(__pairLog)")), [])

    def test_code_is_never_saved_as_token(self):
        # a 6-digit value in the token field is routed to /api/pair, never saved
        sb = self._box()
        sb.ctx.eval("__els['tokenInput'].value = '654321';")
        sb.ctx.eval("__fetchQueue.push({status:403, data:{ok:false, error:'code_used'}});")
        sb.click("connConnect:click")
        log = self._log(sb)
        self.assertEqual(len(log), 1)
        self.assertEqual(log[0]["path"], "/api/pair")
        self.assertEqual(json.loads(log[0]["body"]), {"code": "654321"})
        self.assertIsNone(sb.stored("conn"), "a 6-digit code is never saved as the token")
        self.assertEqual(sb.el("tokenInput")["value"], "")
        self.assertEqual(sb.el("pairCodeInput")["value"], "654321")
        # the 6-digit value is described as a code, not a token
        self.assertEqual(sb.el("pairCodeErr")["text"], "이미 사용한 코드예요 — PC 화면에서 새 6자리 코드를 받으세요.")
        # a damaged saved conn holding a 6-digit token is cleaned at launch
        damaged = PwaSandbox({"host": "192.168.0.12", "port": 8765, "token": "012345", "connected": True,
                              "pcName": "", "serverVersion": "", "serverCompat": ""})
        self.assertEqual(damaged.stored("conn")["token"], "")
        self.assertEqual(damaged.el("grpConnSub")["text"], "PC 미설정")
        # a 6-digit reply token is refused (never stored)
        sb2 = self._box()
        sb2.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, token:'123456'}});")
        sb2.ctx.eval("__els['pairCodeInput'].value = '012345';")
        sb2.click("pairCodeInput:input")
        self.assertIsNone(sb2.stored("conn"))
        self.assertIn("확인하지 못했어요", sb2.el("pairCodeErr")["text"])


class V0123PwaPairingContractsTests(unittest.TestCase):
    """v1.0.0: PWA pairing field source contracts, version and docs."""

    def test_pwa_assets_and_docs(self):
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))

        def read(rel):
            with open(os.path.join(root, rel), "r", encoding="utf-8") as f:
                return f.read()

        html = server_static("index.html")
        js = server_static("app.js")
        css = server_static("style.css")
        for ident in ("pairCodeInput", "pairCodeBtn", "pairCodeErr", "pairCodeHint"):
            self.assertIn('id="%s"' % ident, html)
        self.assertIn('id="pairCodeErr" role="status" aria-live="polite"', html)
        self.assertIn('inputmode="numeric" pattern="[0-9]*" maxlength="6"', html)
        self.assertIn('autocomplete="one-time-code"', html)
        self.assertIn(".pair-row { display: grid; grid-template-columns: 1fr auto;", css)
        self.assertIn(".pair-code-input {", css)
        self.assertIn('fetch("/api/pair"', js)
        self.assertIn("function isPairCode(raw)", js)
        self.assertIn("function cleanPairCode(raw)", js)
        self.assertIn("function pairWithCode(manual)", js)
        self.assertIn("if (isPairCode(conn.token)) { conn.token = \"\"; conn.connected = false; }", js)
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        self.assertIn('const CACHE = "padremote-v1.0.0";', server_static("sw.js"))
        self.assertEqual(core.VERSION, "1.0.0")
        notes = read(os.path.join("docs", "releases", "v1.0.0.md"))
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        self.assertIn("pairCodeInput", notes)
        self.assertIn("stripLeadingMarker", notes)
        self.assertIn("## 변경점 (v1.0.0)", read("CHANGELOG.md"))
        pc_readme = read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("pairCodeInput", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)



# ------------------------------------------------------------------ v1.0.0 PWA pairing QR scan

QR_TOKEN = "tok-abcdef1234567890abcdef12345678"


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0124PwaQrScanTests(unittest.TestCase):
    """v1.0.0: PWA pairing QR scan (BarcodeDetector + camera) and the manual 6-digit fallback."""

    def _box(self, camera=True, detector=True, qr_codes=None, formats=None, fail=None,
             deferred=False, detect_deferred=False, conn=None, secure_context=True):
        box = PwaSandbox.__new__(PwaSandbox)
        box.ctx = quickjs.Context()
        box.ctx.eval(PWA_PRELUDE)
        if secure_context:
            box.ctx.eval("window.isSecureContext = true;")
        box.ctx.eval(
            "var __fetchLog = [];\n"
            "var __qrCodes = %s;\n"
            "var __cam = {requests: 0, stops: 0, resolve: null};\n"
            "var __detect = {calls: 0, resolve: null};\n"
            "fetch = function(path, opts){\n"
            "  __fetchLog.push({path: path, method: (opts && opts.method) || 'GET', body: (opts && opts.body) || '', headers: (opts && opts.headers) || {}});\n"
            "  var r = __fetchQueue.shift() || {status: 200, data: {ok: true}};\n"
            "  return Promise.resolve({ok: r.status < 400, status: r.status, json: function(){ return Promise.resolve(r.data || {}); }});\n"
            "};\n"
            % json.dumps(qr_codes or [])
        )
        if camera:
            if deferred:
                box.ctx.eval(
                    "navigator.mediaDevices = {getUserMedia: function(c){\n"
                    "  __cam.requests++;\n"
                    "  return new Promise(function(res){ __cam.resolve = function(){\n"
                    "    var t = {stop: function(){ __cam.stops++; }};\n"
                    "    res({getTracks: function(){ return [t]; }});\n"
                    "  }; });\n"
                    "}};"
                )
            elif fail is not None:
                box.ctx.eval(
                    "navigator.mediaDevices = {getUserMedia: function(c){ __cam.requests++;\n"
                    "  return Promise.reject(%s); }};" % json.dumps(fail)
                )
            else:
                box.ctx.eval(
                    "navigator.mediaDevices = {getUserMedia: function(c){ __cam.requests++;\n"
                    "  var t = {stop: function(){ __cam.stops++; }};\n"
                    "  return Promise.resolve({getTracks: function(){ return [t]; }}); }};"
                )
        if detector:
            fmt = formats if formats is not None else ["qr_code"]
            box.ctx.eval(
                "window.BarcodeDetector = function(opts){ this.opts = opts; this.detect = function(v){\n"
                "  __detect.calls++;\n"
                "  %s\n"
                "  return Promise.resolve(__qrCodes);\n"
                "}; };\n"
                "window.BarcodeDetector.getSupportedFormats = function(){ return Promise.resolve(%s); };"
                % ("if (window.__detectDeferred) { return new Promise(function(res){ __detect.resolve = res; }); }"
                   if detect_deferred else "", json.dumps(fmt))
            )
        if detect_deferred:
            box.ctx.eval("window.__detectDeferred = true;")
        if conn is not None:
            box.ctx.eval("__store['padremote.conn'] = " + json.dumps(json.dumps(conn)) + ";")
        box.ctx.eval(server_static("app.js"))
        box.drain()
        return box

    @staticmethod
    def _log(box):
        return json.loads(box.ctx.eval("JSON.stringify(__fetchLog)"))

    @staticmethod
    def _fire(box, key):
        box.ctx.eval("(__listeners[%s] || []).forEach(function(f){ f(); });" % json.dumps(key))

    @staticmethod
    def _disabled(box, element_id):
        return bool(box.ctx.eval("!!__els[%s].disabled" % json.dumps(element_id)))

    def test_unsupported_browser_hides_scan_and_keeps_manual_code_guide(self):
        # v1.0.0: an https/localhost page without BarcodeDetector (Safari) — the plain http://
        # LAN guide is covered separately (test_plain_http_lan_page_gets_insecure_guide_and_hides_scan).
        sb = PwaSandbox(secure_context=True)
        self.assertTrue(sb.el("qrScanBtn")["hidden"])
        self.assertEqual(sb.el("qrScanPanel")["hidden"], True)
        hint = sb.el("qrScanHint")["text"]
        self.assertIn("QR 스캔을 지원하지 않아요", hint)
        self.assertIn("6자리 코드", hint)
        # Clicking the hidden scan button (if it ever fires) explains why and keeps the code field.
        sb.click("qrScanBtn:click")
        self.assertIn("지원하지 않아요", sb.el("pairCodeErr")["text"])
        self.assertFalse(sb.el("pairCodeErr")["hidden"])
        # Manual 6-digit code still works on the unsupported browser.
        sb2 = PwaSandbox()
        sb2.ctx.eval(
            "var __pairLog = []; fetch = function(path, opts){\n"
            "  __pairLog.push({path: path, method: (opts && opts.method) || 'GET', body: (opts && opts.body) || ''});\n"
            "  var r = __fetchQueue.shift() || {status: 200, data: {ok: true}};\n"
            "  return Promise.resolve({ok: r.status < 400, status: r.status, json: function(){ return Promise.resolve(r.data || {}); }});\n"
            "};\n"
            "__els['hostInput'].value = '192.168.0.12'; __els['portInput'].value = '8765';"
        )
        tok = "0123456789abcdef0123456789abcdef"
        sb2.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, token:'%s'}});" % tok)
        sb2.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'1.0.0', serverVersion:'1.0.0'}});")
        sb2.ctx.eval("__els['pairCodeInput'].value = '012345';")
        sb2.click("pairCodeInput:input")
        self.assertEqual(sb2.stored("conn")["token"], tok)
        self.assertEqual(sb2.el("pairCodeInput")["value"], "")
        self.assertIn("6자리 코드로 연결됐어요", sb2.el("toast")["text"])

    def test_supported_formats_without_qr_code_hide_the_button(self):
        sb = self._box(formats=["ean_13", "code_128"])
        self.assertTrue(sb.el("qrScanBtn")["hidden"])
        self.assertIn("QR 스캔을 지원하지 않아요", sb.el("qrScanHint")["text"])

    def test_boot_shows_scan_button_and_ready_hint_when_supported(self):
        sb = self._box()
        self.assertFalse(sb.el("qrScanBtn")["hidden"])
        self.assertIn("QR을 비추거나", sb.el("qrScanHint")["text"])
        self.assertIn("6자리 코드", sb.el("qrScanHint")["text"])
        self.assertEqual(sb.el("qrScanPanel")["hidden"], True)

    def test_scan_token_qr_fills_connects_and_releases_camera(self):
        url = "http://192.168.0.12:8765/?token=" + QR_TOKEN
        sb = self._box(qr_codes=[{"rawValue": url}])
        sb.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'1.0.0', serverVersion:'1.0.0', capabilities:['pair_code']}});")
        sb.click("qrScanBtn:click")
        log = self._log(sb)
        self.assertEqual(log[0]["path"], "/api/status")
        self.assertEqual(log[0]["headers"].get("X-PadRemote-Token"), QR_TOKEN)
        stored = sb.stored("conn")
        self.assertEqual(stored["token"], QR_TOKEN)
        self.assertEqual(stored["host"], "192.168.0.12")
        self.assertEqual(stored["port"], 8765)
        self.assertEqual(sb.el("tokenInput")["value"], QR_TOKEN)
        self.assertEqual(sb.el("pairCodeInput")["value"], "")
        self.assertIn("QR로 연결됐어요", sb.el("toast")["text"])
        self.assertEqual(sb.ctx.eval("__cam.requests"), 1)
        self.assertEqual(sb.ctx.eval("__cam.stops"), 1, "camera tracks are stopped after a successful scan")
        self.assertEqual(sb.el("qrScanPanel")["hidden"], True)
        self.assertFalse(self._disabled(sb, "qrScanBtn"))

    def test_scan_six_digit_code_qr_uses_pair_exchange_and_never_saves_the_code(self):
        url = "http://192.168.0.12:8765/?token=012345"
        sb = self._box(qr_codes=[{"rawValue": url}])
        tok = "fedcba9876543210fedcba9876543210"
        sb.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, token:'%s', version:'1.0.0', server:'HOME-PC'}});" % tok)
        sb.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'1.0.0', serverVersion:'1.0.0'}});")
        sb.click("qrScanBtn:click")
        log = self._log(sb)
        self.assertEqual(log[0]["path"], "/api/pair")
        self.assertEqual(log[0]["method"], "POST")
        self.assertEqual(json.loads(log[0]["body"]), {"code": "012345"})
        self.assertEqual(log[0]["headers"].get("X-PadRemote-Token"), None)
        self.assertEqual(log[1]["path"], "/api/status")
        self.assertEqual(log[1]["headers"].get("X-PadRemote-Token"), tok)
        stored = sb.stored("conn")
        self.assertEqual(stored["token"], tok)
        self.assertEqual(stored["host"], "192.168.0.12")
        self.assertNotIn('"token":"012345"', sb.ctx.eval("__store['padremote.conn']"))
        self.assertEqual(sb.el("pairCodeInput")["value"], "")
        self.assertEqual(sb.el("pairCodeErr")["text"], "")
        self.assertIn("6자리 코드로 연결됐어요", sb.el("toast")["text"])
        self.assertEqual(sb.ctx.eval("__cam.stops"), 1)

    def test_non_pairing_qr_is_refused_and_scan_continues_to_a_valid_code(self):
        url = "http://192.168.0.12:8765/?token=" + QR_TOKEN
        sb = self._box(qr_codes=[{"rawValue": "https://www.youtube.com/watch?v=abc"}, {"rawValue": url}])
        sb.click("qrScanBtn:click")
        self.assertEqual(sb.stored("conn")["token"], QR_TOKEN)

    def test_bad_qr_values_never_store_anything(self):
        bad = [
            "https://www.youtube.com/watch?v=abc",
            "http://192.168.0.12:8765/",
            "http://192.168.0.12:8765/?token=12345",
            "http://192.168.0.12:8765/?token=01234a",
            "javascript:alert(1)//?token=" + QR_TOKEN,
            "http://evil host:8765/?token=" + QR_TOKEN,
            "http://user@192.168.0.12:8765/?token=" + QR_TOKEN,
            "ftp://192.168.0.12:8765/?token=" + QR_TOKEN,
            "http://192.168.0.12:8765/?token=!!!",
            "http://192.168.0.12:8765/?token=" + ("a" * 2050),
            "http://[fe80::1%2512/?token=" + QR_TOKEN,
            "http://192.168.0.12:8765/?token=" + ("가" * 6),
        ]
        for raw in bad:
            sb = self._box(qr_codes=[{"rawValue": raw}])
            sb.click("qrScanBtn:click")
            self.assertIsNone(sb.stored("conn"), raw[:60])
            self.assertEqual(sb.el("qrScanPanel")["hidden"], False, raw[:60])
            self.assertIn("PadRemote 페어링 QR이 아니에요", sb.el("qrScanStatus")["text"], raw[:60])
            self.assertEqual(sb.ctx.eval("__cam.stops"), 0, "an invalid QR keeps the camera running")

    def test_ipv6_literal_host_in_qr_is_accepted(self):
        url = "http://[fe80::1%2512]:8765/?token=" + QR_TOKEN
        sb = self._box(qr_codes=[{"rawValue": url}])
        sb.click("qrScanBtn:click")
        stored = sb.stored("conn")
        self.assertEqual(stored["host"], "[fe80::1%2512]")
        self.assertEqual(stored["port"], 8765)
        self.assertEqual(stored["token"], QR_TOKEN)

    def test_camera_permission_denied_shows_guide_and_reenables_button(self):
        sb = self._box(fail={"name": "NotAllowedError"})
        sb.click("qrScanBtn:click")
        self.assertIn("카메라 권한이 거부됐어요", sb.el("qrScanStatus")["text"])
        self.assertIn("6자리 코드", sb.el("qrScanStatus")["text"])
        self.assertEqual(sb.el("qrScanPanel")["hidden"], False)
        self.assertFalse(self._disabled(sb, "qrScanBtn"))
        self.assertIsNone(sb.stored("conn"))

    def test_camera_error_messages_cover_not_found_and_busy(self):
        for name, needle in (("NotFoundError", "카메라를 찾지 못했어요"),
                             ("NotReadableError", "카메라를 열 수 없어요"),
                             ("OverconstrainedError", "카메라를 찾지 못했어요")):
            sb = self._box(fail={"name": name})
            sb.click("qrScanBtn:click")
            self.assertIn(needle, sb.el("qrScanStatus")["text"], name)
            self.assertIn("6자리 코드", sb.el("qrScanStatus")["text"], name)

    def test_cancel_while_permission_prompt_is_open_stops_late_stream(self):
        sb = self._box(deferred=True)
        sb.ctx.eval("__listeners['qrScanBtn:click'][0]();")
        self.assertEqual(sb.ctx.eval("__cam.requests"), 1)
        self.assertFalse(sb.el("qrScanPanel")["hidden"])
        sb.click("qrScanStop:click")
        self.assertTrue(sb.el("qrScanPanel")["hidden"])
        self.assertFalse(self._disabled(sb, "qrScanBtn"))
        sb.ctx.eval("__cam.resolve();")
        sb.drain()
        self.assertEqual(sb.ctx.eval("__cam.stops"), 1, "a stream arriving after cancel is stopped at once")
        self.assertIsNone(sb.stored("conn"))

    def test_stop_button_and_hidden_tab_stop_the_camera_and_ignore_late_results(self):
        url = "http://192.168.0.12:8765/?token=" + QR_TOKEN
        sb = self._box(detect_deferred=True)
        sb.click("qrScanBtn:click")
        self.assertEqual(sb.ctx.eval("__cam.stops"), 0, "camera still running while waiting for a QR")
        self.assertEqual(sb.el("qrScanPanel")["hidden"], False)
        self.assertIn("QR 코드를 찾는 중", sb.el("qrScanStatus")["text"])
        sb.click("qrScanStop:click")
        self.assertEqual(sb.ctx.eval("__cam.stops"), 1)
        self.assertTrue(sb.el("qrScanPanel")["hidden"])
        # A detection result arriving after stop must be ignored (no connection saved).
        sb.ctx.eval("__detect.resolve([{rawValue: %s}]);" % json.dumps(url))
        sb.drain()
        self.assertIsNone(sb.stored("conn"))

        sb2 = self._box(detect_deferred=True)
        sb2.click("qrScanBtn:click")
        sb2.ctx.eval("__docHidden = true;"); self._fire(sb2, "document:visibilitychange")
        self.assertEqual(sb2.ctx.eval("__cam.stops"), 1)
        self.assertTrue(sb2.el("qrScanPanel")["hidden"])
        self.assertIsNone(sb2.stored("conn"))

    def test_pagehide_releases_the_camera(self):
        sb = self._box(detect_deferred=True)
        sb.click("qrScanBtn:click")
        self._fire(sb, "window:pagehide")
        self.assertEqual(sb.ctx.eval("__cam.stops"), 1)
        self.assertTrue(sb.el("qrScanPanel")["hidden"])


class V0124PwaQrScanContractsTests(unittest.TestCase):
    """v1.0.0: PWA QR scan markup / source contracts, no new Android permission, version."""

    def test_pwa_qr_scan_assets(self):
        html = server_static("index.html")
        js = server_static("app.js")
        css = server_static("style.css")
        for ident in ("qrScanBtn", "qrScanHint", "qrScanPanel", "qrScanVideo", "qrScanStatus", "qrScanStop"):
            self.assertIn('id="%s"' % ident, html)
        self.assertIn('id="qrScanStatus" role="status" aria-live="polite"', html)
        self.assertIn('id="qrScanVideo" playsinline muted', html)
        self.assertIn('id="qrScanBtn" type="button" hidden', html)
        self.assertIn('id="qrScanPanel" hidden', html)
        for needle in ("function qrScanSupported()", "window.BarcodeDetector", "navigator.mediaDevices.getUserMedia",
                       "function parseScannedPairing(raw)", "function isScannablePairHost(host)",
                       "function applyScannedPairing(raw, seq)", "function startQrDetector(seq)",
                       "function stopQrScan(hidePanel)", "function initQrScanSupport()",
                       'new window.BarcodeDetector({ formats: ["qr_code"] })',
                       "이 브라우저는 QR 스캔을 지원하지 않아요 — 아래 6자리 코드를 입력하세요.",
                       'var APP_VERSION = "1.0.0";'):
            self.assertIn(needle, js)
        self.assertIn('const CACHE = "padremote-v1.0.0";', server_static("sw.js"))
        self.assertIn(".qr-scan-row .btn { width: 100%; min-height: 48px; }", css)
        self.assertIn(".qr-scan video {", css)
        self.assertIn("#qrScanPanel[hidden]", css)
        # The PWA still never requests a camera permission from Android — the APK keeps 4 permissions.
        root = os.path.abspath(os.path.join(SERVER_DIR, ".."))
        with open(os.path.join(root, "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        # /setup now mentions the PWA code / QR scan next to the 6-digit note.
        with open(os.path.join(SERVER_DIR, "padremote_server.py"), "r", encoding="utf-8") as f:
            srv = f.read()
        self.assertIn("iPhone Safari PWA의 PC 연결 카드에서도 같은 6자리 코드를 넣거나(QR 스캔을 지원하는 브라우저는 위 QR을 스캔)", srv)


# ------------------------------------------------------------------ v1.0.0 PWA http:// LAN QR guide


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0125PwaHttpLanGuideTests(unittest.TestCase):
    """v1.0.0: a plain http:// LAN page gets its own QR-scan blocked guide; https Safari keeps the unsupported one."""

    def _box(self, **kw):
        return V0124PwaQrScanTests._box(None, **kw)

    def test_plain_http_lan_page_gets_insecure_guide_and_hides_scan(self):
        # isSecureContext false + no camera API (plain http:// LAN page): the browser blocks the
        # camera — this is not an unsupported browser, so the guide names the real reason.
        sb = self._box(camera=False, detector=False, secure_context=False)
        self.assertTrue(sb.el("qrScanBtn")["hidden"])
        self.assertEqual(sb.el("qrScanPanel")["hidden"], True)
        hint = sb.el("qrScanHint")["text"]
        self.assertIn("암호화되지 않은 http:// LAN 주소", hint)
        self.assertIn("카메라(QR 스캔)를 막아요", hint)
        self.assertIn("6자리 코드", hint)
        self.assertNotIn("지원하지 않아요", hint)
        # A click on the hidden scan button explains the http reason inline and keeps the code field.
        sb.click("qrScanBtn:click")
        self.assertIn("암호화되지 않은 http:// LAN 주소", sb.el("pairCodeErr")["text"])
        self.assertFalse(sb.el("pairCodeErr")["hidden"])
        self.assertEqual(sb.ctx.eval("__cam.requests"), 0)

    def test_https_browser_without_qr_support_keeps_unsupported_guide(self):
        sb = self._box(camera=False, detector=False, secure_context=True)
        self.assertTrue(sb.el("qrScanBtn")["hidden"])
        hint = sb.el("qrScanHint")["text"]
        self.assertIn("QR 스캔을 지원하지 않아요", hint)
        self.assertIn("6자리 코드", hint)
        self.assertNotIn("암호화되지 않은", hint)
        sb.click("qrScanBtn:click")
        self.assertIn("지원하지 않아요", sb.el("pairCodeErr")["text"])

    def test_manual_six_digit_code_still_works_on_plain_http_lan_page(self):
        # The PwaSandbox prelude is a plain http:// page (isSecureContext false, no camera API).
        sb = PwaSandbox(secure_context=False)
        sb.ctx.eval(
            "var __pairLog = []; fetch = function(path, opts){\n"
            "  __pairLog.push({path: path, method: (opts && opts.method) || 'GET', body: (opts && opts.body) || ''});\n"
            "  var r = __fetchQueue.shift() || {status: 200, data: {ok: true}};\n"
            "  return Promise.resolve({ok: r.status < 400, status: r.status, json: function(){ return Promise.resolve(r.data || {}); }});\n"
            "};\n"
            "__els['hostInput'].value = '192.168.0.12'; __els['portInput'].value = '8765';"
        )
        tok = "0123456789abcdef0123456789abcdef"
        sb.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, token:'%s'}});" % tok)
        sb.ctx.eval("__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'1.0.0', serverVersion:'1.0.0'}});")
        sb.ctx.eval("__els['pairCodeInput'].value = '012345';")
        sb.click("pairCodeInput:input")
        self.assertEqual(sb.stored("conn")["token"], tok)
        self.assertEqual(sb.stored("conn")["host"], "192.168.0.12")
        self.assertEqual(sb.el("pairCodeInput")["value"], "")
        self.assertIn("6자리 코드로 연결됐어요", sb.el("toast")["text"])

    def test_v0125_pwa_guide_assets_and_setup_note(self):
        js = server_static("app.js")
        self.assertIn(
            'var QR_SCAN_INSECURE_TEXT = "지금 주소는 암호화되지 않은 http:// LAN 주소라 브라우저가 카메라(QR 스캔)를 막아요 — 아래 6자리 코드를 입력하세요.";',
            js,
        )
        self.assertIn("function qrScanBlockedText()", js)
        self.assertIn("if (!cameraApi && window.isSecureContext === false) return QR_SCAN_INSECURE_TEXT;", js)
        self.assertIn("setPairCodeError(qrScanBlockedText());", js)
        self.assertIn("if (hint) hint.textContent = qrScanBlockedText();", js)
        self.assertIn("qrScanFail(seq, qrScanBlockedText());", js)
        self.assertIn('var APP_VERSION = "1.0.0";', js)
        self.assertIn('const CACHE = "padremote-v1.0.0";', server_static("sw.js"))
        self.assertEqual(core.VERSION, "1.0.0")
        with open(os.path.join(SERVER_DIR, "padremote_server.py"), "r", encoding="utf-8") as f:
            srv = f.read()
        self.assertIn("평문 http:// LAN 주소에서는 브라우저가 카메라를 막으므로 PWA에서도 같은 6자리 코드를 입력해요.", srv)
        self.assertIn("iPhone Safari PWA의 PC 연결 카드에서도 같은 6자리 코드를 넣거나(QR 스캔을 지원하는 브라우저는 위 QR을 스캔)", srv)

    def test_v0125_release_docs_and_version(self):
        def read(rel):
            with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
                return f.read()

        notes = read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "UpdateHistory.failureClass",
                       "clearCheckHistory", "qrScanBlockedText", "update_notes_version",
                       "update_sha_apk", "toggleHygiene"):
            self.assertIn(needle, notes)
        self.assertIn("## 변경점 (v1.0.0)", read("CHANGELOG.md"))
        pc_readme = read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
        with open(os.path.join(os.path.dirname(SERVER_DIR), "AndroidManifest.xml"), "r", encoding="utf-8") as f:
            manifest = f.read()
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)


class V0126ReleaseDocsTests(unittest.TestCase):
    """v1.0.0: check-history detail / last success / diagnostics + parser cross-patch static invariants."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0126_release_metadata_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "strictSha256Digest",
                       "canonicalReleaseTag", "diagnosticText", "update_history_open",
                       "summaryLine", "redactDetail", "lastSuccessMs", "update_next_http_403"):
            self.assertIn(needle, notes)
        self.assertNotIn("@@", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("strictSha256Digest", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md",
                    "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertTrue(readme_switch_ok(text), doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("versionCode 54", text, doc)
        for src in ("AppUpdater.java", "UpdateHistory.java", "UpdateCenter.java",
                    "MainActivity.java", "Lang.java"):
            text = self._read(os.path.join("src", "dev", "warage", "padremote", src))
            for binary in ("MiB", "KiB", "GiB"):
                self.assertNotIn(binary, text, src)

    def test_v0126_android_cross_patch_sources(self):
        updater = self._read(os.path.join("src", "dev", "warage", "padremote", "AppUpdater.java"))
        history = self._read(os.path.join("src", "dev", "warage", "padremote", "UpdateHistory.java"))
        center = self._read(os.path.join("src", "dev", "warage", "padremote", "UpdateCenter.java"))
        main = self._read(os.path.join("src", "dev", "warage", "padremote", "MainActivity.java"))
        self.assertIn("public static final int MAX_JSON_DEPTH = 64;", updater)
        self.assertIn("public static boolean canonicalReleaseTag(String tag)", updater)
        self.assertIn("if (!canonicalReleaseTag(t)) return null;", updater)
        self.assertIn("public static String strictSha256Digest(String raw)", updater)
        self.assertIn('if (!"sha256".equals(algo)) return null;', updater)
        self.assertIn('digestHex == null ? null : "sha256:" + digestHex', updater)
        self.assertIn("public static String nextActionKey(String rawError)", history)
        self.assertIn("public static String summaryLine(List<Record> records)", history)
        self.assertIn("public static String diagnosticText(", history)
        self.assertIn("public static String redactDetail(String rawError)", history)
        self.assertIn("public static long lastSuccessMs(List<Record> records)", history)
        self.assertIn("boolean anyHost = false;", history)
        self.assertIn("boolean wordStart = i == 0 || !isWordChar(lower.charAt(i - 1));", history)
        self.assertIn('static final String KEY_LAST_SUCCESS_MS = "last_success_check_ms";', center)
        # v1.0.0: the inline history-detail toggle (update_history_open) is retired; the collapse
        # state lives in ui prefs open.update_history, and the old key goes through the legacy list.
        self.assertIn('"notes_open", "sha_open", "notes_version", "sha_apk", "update_history_open"', center)
        self.assertNotIn('KEY_HISTORY_OPEN', center)
        self.assertIn(".putLong(KEY_LAST_SUCCESS_MS, now)", center)
        self.assertIn("static boolean isDownloadCancelling()", center)
        self.assertIn("private static void putBool(Context c, String key, boolean value)", center)
        self.assertIn("private void copyUpdateDiagnostics(Button b)", main)
        self.assertIn("private void shareUpdateDiagnostics()", main)
        self.assertIn("new Intent(Intent.ACTION_SEND)", main)
        self.assertIn("toast(UpdateHistory.shareFallbackMessage(copied));", main)

    def test_v0126_new_lang_keys_six_languages(self):
        lang = self._read(os.path.join("src", "dev", "warage", "padremote", "Lang.java"))
        for key in ("update_hist_summary", "update_next_offline", "update_next_http_403",
                    "update_next_timeout", "update_last_success", "update_last_success_none",
                    "update_history_detail_show", "update_history_detail_hide",
                    "update_hist_detail_next", "update_hist_detail_raw", "update_diag_copy_btn",
                    "update_diag_share_btn", "update_diag_copied_toast", "update_diag_note"):
            self.assertIn('row("%s"' % key, lang)
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)


# ------------------------------------------------------------------ v1.0.0 regression tests


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0130PwaUrlTokenTests(unittest.TestCase):
    """v1.0.0 audit: the pairing token / 6-digit code in ?token= was left in the URL because the
    local clipboard-history array (`var history`) shadowed window.history and replaceState threw
    inside the swallowed try/catch. The PWA now strips it with window.history.replaceState."""

    def test_pairing_token_url_is_stripped_after_saving(self):
        token = "pairingtoken0123456789abcdef"
        box = PwaSandbox(conn=None, search="?token=" + token)
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        self.assertEqual(box.ctx.eval("__replaceStateCalls[0]"), "/")
        stored = box.stored("conn")
        self.assertIsNotNone(stored)
        self.assertEqual(stored["token"], token)
        self.assertTrue(stored["connected"])

    def test_pairing_code_url_is_stripped_and_never_saved_as_token(self):
        box = PwaSandbox(conn=None, search="?token=012345")
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        self.assertEqual(box.ctx.eval("__replaceStateCalls[0]"), "/")
        self.assertEqual(box.el("pairCodeInput")["value"], "012345")
        stored = box.stored("conn")
        if stored:
            self.assertNotEqual(stored.get("token"), "012345")

    def test_clipboard_history_still_saved_as_local_array(self):
        # the local `var history` array (clipboard history) keeps working while window.history
        # is what clears the pairing URL.
        box = PwaSandbox(conn={"host": "192.168.0.12", "port": 8765,
                                "token": "existingtoken1234567890", "connected": True})
        box.ctx.eval("document.getElementById('clipInput').value = 'hello';")
        box.click("clipSend:click")
        self.assertEqual(box.stored("history"), ["hello"])


class V0130PwaUrlTokenContractsTests(unittest.TestCase):
    def test_app_js_uses_window_history_explicitly(self):
        js = server_static("app.js")
        self.assertEqual(js.count('window.history.replaceState(null, "", location.pathname);'), 1)
        # every replaceState call goes through window.history — the local `var history` array
        # (clipboard history) shadows the global History object in this IIFE scope.
        self.assertEqual(js.count("history.replaceState("), js.count("window.history.replaceState("))
        self.assertIn('var history = loadJSON("history", []);', js)


class V0131ReleaseDocsTests(unittest.TestCase):
    """v1.0.0: collapsible history + failure-detail dialog + cancel freeze + whole-row accordion touch."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0131_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        self.assertIn('const CACHE = "padremote-v1.0.0";', server_static("sw.js"))
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        self.assertIn("PadRemote-1.0.0.apk", notes)
        self.assertIn("versionCode 54", notes)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)

    def test_v0131_pwa_disclosure_summary_is_the_whole_touch_row(self):
        css = server_static("style.css")
        self.assertIn(".disclosure summary {\n  list-style: none;\n  min-height: 48px;\n  display: flex;", css)
        self.assertIn("  align-items: center;\n  justify-content: space-between;", css)
        self.assertIn("  cursor: pointer;\n}", css)
        # The native <details>/<summary> toggles from anywhere inside the full-width summary row,
        # and the arrow is a CSS ::after pseudo-element (no separate clickable element).
        self.assertIn('.disclosure summary::after { content: "⌄";', css)
        js = server_static("app.js")
        self.assertNotIn("summary.addEventListener", js)
        html = server_static("index.html")
        self.assertGreaterEqual(html.count("<summary"), 3)

    def test_v0131_android_cross_patch_sources(self):
        history = self._read(os.path.join("src", "dev", "warage", "padremote", "UpdateHistory.java"))
        center = self._read(os.path.join("src", "dev", "warage", "padremote", "UpdateCenter.java"))
        main = self._read(os.path.join("src", "dev", "warage", "padremote", "MainActivity.java"))
        views = self._read(os.path.join("src", "dev", "warage", "padremote", "Views.java"))
        updater = self._read(os.path.join("src", "dev", "warage", "padremote", "AppUpdater.java"))
        prefs = self._read(os.path.join("src", "dev", "warage", "padremote", "AccordionPrefs.java"))
        self.assertIn("public static final int MAX_DETAIL_CHARS = 400;", history)
        self.assertIn("public static final int MIN_COLLAPSE_RECORDS = 6;", history)
        self.assertIn("public static final int MAX_RAW_CHARS = 16384;", history)
        self.assertIn("public static String detailMessage(Record rec, String timeText)", history)
        self.assertIn("public static List<Record> visibleRecords(List<Record> shown, boolean expanded)", history)
        self.assertIn("public static String cancelLine()", history)
        self.assertIn("public static int cancelOutcome(boolean cancelRequested, boolean ok, boolean interrupted)", history)
        self.assertIn("{1,}", history)
        self.assertIn("boolean downloadCanceling", center)
        self.assertIn("static boolean cancelDownload()", center)
        self.assertIn("long now = System.nanoTime();", center)
        self.assertIn("recordCancelElapsed", center)
        self.assertNotIn("clearHistoryFilter(this)", main)
        self.assertIn("AccordionPrefs.openPref(AccordionPrefs.UPDATE_HISTORY)", main)
        self.assertIn("showHistoryDetail", main)
        self.assertIn("updateCancelRequested", main)
        self.assertIn("static final class MinHeightRow extends LinearLayout", views)
        self.assertIn("chevron.setClickable(false);", views)
        self.assertIn("chevron.setFocusable(false);", views)
        self.assertIn("chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);", views)
        self.assertIn("new Views.MinHeightRow(this, UiScale.ACCORDION_ROW_MIN_DP)", main)
        self.assertIn("cue.setClickable(false);", main)
        self.assertIn("UPDATE_HISTORY = \"update_history\"", prefs)
        self.assertIn("catch (RuntimeException | Error e) {\n      return true;", updater)

    def test_v0131_touch_target_constants(self):
        ui = self._read(os.path.join("src", "dev", "warage", "padremote", "UiSpec.java"))
        self.assertIn("public static final int TOUCH_MIN = 48;", ui)
        uiscale = self._read(os.path.join("src", "dev", "warage", "padremote", "UiScale.java"))
        self.assertIn("ACCORDION_ROW_MIN_DP = 56", uiscale)


class V0132ReleaseDocsTests(unittest.TestCase):
    """v1.0.0: immutable progress snapshot + solid horizontal bar + three-record download history
    + Bearer double-mask normalisation + deep audit."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0132_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "DownloadHistory", "UpdateProgress.barState",
                       "Views.SolidBar", "DOWNLOAD_HISTORY_LOCK", "CANCEL_LOCK", "Bearer ***",
                       "MinHeightRow", "lastDownloadLine", "update_download_retry_prefix", "취소 소요"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertNotIn("__APK_SHA__", notes)
        self.assertNotIn("PENDING_", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("DOWNLOAD_HISTORY_LOCK", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0132_android_sources_and_lang(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        progress = src("UpdateProgress.java")
        history = src("DownloadHistory.java")
        center = src("UpdateCenter.java")
        uhistory = src("UpdateHistory.java")
        main = src("MainActivity.java")
        views = src("Views.java")
        lang = src("Lang.java")
        updater = src("AppUpdater.java")
        self.assertIn("public static final int BAR_INDETERMINATE = -1;", progress)
        self.assertIn("public static final int BAR_HIDDEN = -2;", progress)
        self.assertIn("public static int barState(boolean active, boolean canceling, long done, long total)", progress)
        self.assertIn("public static String progressLine(", progress)
        self.assertIn("public static long elapsedMs(long startNanos, long endNanos)", progress)
        self.assertIn("public static final int MAX_RECORDS = 10;", history)
        self.assertIn("public static final int MAX_RAW_CHARS = 16384;", history)
        self.assertIn("public static String resultCode(boolean ok, String reasonKey, String detail)", history)
        self.assertIn("public static List<String> reportLines(List<Record> records)", history)
        self.assertIn("private static final class DownloadProgress {", center)
        self.assertIn("private static volatile DownloadProgress downloadProgress =", center)
        self.assertIn("static void noteDownloadProgress(long done, long total)", center)
        self.assertIn("static void noteDownloadRetry(int retry, int totalRetries)", center)
        self.assertIn("static int downloadProgressBarState(boolean active)", center)
        self.assertIn("static void setDownloadProgressCallbacks(ProgressCallback progress, RetryCallback retry)", center)
        self.assertIn("private static final Object DOWNLOAD_HISTORY_LOCK = new Object();", center)
        self.assertIn("private static final Object CANCEL_LOCK = new Object();", center)
        self.assertEqual(center.count("synchronized (DOWNLOAD_HISTORY_LOCK) {"), 3)
        self.assertLess(center.index("app, ok, outFile, reasonKey, detail, elapsedMs, finishedAtMs, shaWant, shaGot);"),
                        center.index("deliver(cb, ok, outFile, sha, reasonKey, detail);"))
        self.assertLess(center.index("recordCancelElapsed(app, cancelRequestedNanos, endNanos);"),
                        center.index("deliver(cb, ok, outFile, sha, reasonKey, detail);"))
        self.assertIn("private static boolean cancelLocked() {", center)
        self.assertIn("public static String lastDownloadLine(", uhistory)
        self.assertIn("List<DownloadHistory.Record> downloads", uhistory)
        self.assertIn("List<String> downloadLines = DownloadHistory.reportLines(downloads);", uhistory)
        self.assertIn("static final class SolidBar extends Drawable", views)
        self.assertIn("static final int UPDATE_BAR_DP = 8;", views)
        solid = views[views.index("static final class SolidBar extends Drawable {"):]
        solid = solid[:solid.index("static TextView chip(") if "static TextView chip(" in solid else 2500]
        self.assertNotIn("Gradient", solid)
        self.assertNotIn("Shader", solid)
        self.assertIn("private ProgressBar updateProgressBarView;", main)
        self.assertIn("new Views.SolidBar(this)", main)
        self.assertIn("UpdateCenter.setDownloadProgressCallbacks(updateProgressCallback(), updateRetryCallback());", main)
        self.assertIn("private void applyUpdateProgressBar() {", main)
        self.assertIn("private void confirmClearDownloadHistory() {", main)
        self.assertIn("UpdateCenter.downloadHistory(this));", main)
        for key in ("update_download_retry_prefix", "update_last_dl_ok", "update_last_dl_canceled",
                    "update_last_dl_space", "update_last_dl_failed", "update_dl_history_title",
                    "update_dl_history_clear_a11y", "update_dl_history_clear_title",
                    "update_dl_history_clear_body", "update_dl_history_cleared_toast"):
            self.assertIn('row("%s"' % key, lang)
        self.assertIn('public static final String USER_AGENT = "PadRemote/1.0.0";', updater)
        with open(os.path.join(os.path.dirname(SERVER_DIR), "tests", "run-tests.sh"), "r", encoding="utf-8") as f:
            runner = f.read()
        self.assertIn("src/dev/warage/padremote/UpdateProgress.java", runner)
        self.assertIn("src/dev/warage/padremote/DownloadHistory.java", runner)

    def test_v0132_deep_audit_regressions(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        uhistory = src("UpdateHistory.java")
        center = src("UpdateCenter.java")
        history = src("DownloadHistory.java")
        # Bearer double-mask normalisation consumes prefix+stars / star runs
        self.assertIn(r"[A-Za-z0-9._~+/=-]+\\*{3,}", uhistory)
        self.assertIn(r"|\\*{3,})", uhistory)
        # worker records the outcome and clears the snapshot before deliver
        self.assertIn("app, ok, outFile, reasonKey, detail, elapsedMs, finishedAtMs, shaWant, shaGot);\n              resetDownloadProgress();", center)
        # deliver clears the flags + completes under CANCEL_LOCK
        deliver = center[center.index("private static void deliver("):]
        self.assertIn("synchronized (CANCEL_LOCK) {", deliver[:1600])
        self.assertLess(deliver[:1600].index("downloadCanceling = false;"), deliver[:1600].index("DOWNLOAD.complete();"))
        # download-history parse refuses tampered values and cleans every field
        self.assertIn("Object root = AppUpdater.parseJsonDocument(text);", history)
        self.assertIn("if (!(resultVal instanceof String)) continue;", history)
        self.assertIn("raw.length() > MAX_RAW_DETAIL_CHARS ?", history)
        # v1.0.0: the ms parse moved from the loose wholeNumber to the strict wholeElapsed
        # integer-literal check (same intent: tampered ms values read as 0).
        self.assertIn("long elapsed = wholeElapsed(m.get(\"ms\"));", history)
        self.assertNotIn("cleanElapsed(UpdateHistory.wholeNumber(m.get(\"ms\")))", history)
        self.assertTrue(os.path.exists(os.path.join(root, "UpdateProgress.java")))


# ------------------------------------------------------------------ v1.0.0 failed/canceled download detail + SHA prefix + TalkBack buckets
class V0133ReleaseDocsTests(unittest.TestCase):
    """v1.0.0: failed/canceled download-row detail dialog + [다시 다운로드], SHA prefix line,
    TalkBack progress announcement buckets, single finishedAt / single record, CANCEL_LOCK hardening."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0133_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "UpdateProgress.announceBucket",
                       "detailMessage", "update_dl_detail_sha", "update_dl_retry_btn",
                       "ACCESSIBILITY_LIVE_REGION_POLITE", "startRedownload", "commitVerifiedPart",
                       "finishedAtMs", "showGlassDialog", "shaWant", "shaGot",
                       "DOWNLOAD_HISTORY_LOCK", "CANCEL_LOCK", "Bearer ***", "MinHeightRow"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertNotIn("__APK_SHA__", notes)
        self.assertNotIn("__JVM_CHECKS__", notes)
        self.assertNotIn("PENDING_", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("DOWNLOAD_HISTORY_LOCK", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0133_android_sources_and_lang(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        history = src("DownloadHistory.java")
        progress = src("UpdateProgress.java")
        center = src("UpdateCenter.java")
        main = src("MainActivity.java")
        lang = src("Lang.java")
        updater = src("AppUpdater.java")
        # DownloadHistory: detail dialog helpers + sha prefix summary
        for needle in ("public static boolean isCanceled(Record rec)",
                       "public static boolean detailOpenable(Record rec)",
                       "public static String classificationLabel(Record rec)",
                       "public static String detailTitle(Record rec)",
                       "public static String nextAction(Record rec)",
                       "public static String detailMessage(Record rec, String timeText)",
                       "public static String detailA11y(Record rec, String timeText)",
                       "public static boolean retryable(Record rec)",
                       "public static String cleanSha(String raw)",
                       "public static String shaPrefix(String raw)",
                       "public static String shaSummaryLine(String expected, String actual)",
                       "public final String shaExpected;", "public final String shaActual;",
                       "\"shaWant\"", "\"shaGot\"",
                       "if (\"update_sha_failed\".equals(reasonKey) || \"update_apk_corrupt\".equals(reasonKey)) {"):
            self.assertIn(needle, history, needle)
        # UpdateProgress: announcement bucket
        self.assertIn("public static int announceBucket(long done, long total)", progress)
        self.assertIn("return Math.min(10, p / 10);", progress)
        self.assertIn("return (int) Math.max(0L, Math.min(64L, mb));", progress)
        # UpdateCenter: bucket accessor, CANCEL_LOCK begin/worker, single finish, one record call
        self.assertIn("static int downloadAnnounceBucket()", center)
        self.assertIn("synchronized (CANCEL_LOCK) {\n      if (!DOWNLOAD.begin(cb)) {", center)
        self.assertIn("synchronized (CANCEL_LOCK) {\n              downloadThread = self;\n              if (downloadCancelRequested) {", center)
        self.assertIn("final long endNanos = System.nanoTime();\n              final long finishedAtMs = System.currentTimeMillis();", center)
        self.assertEqual(center.count("recordDownloadOutcome("), 2)
        self.assertIn("if (downloadThread == self) downloadThread = null;", center)
        self.assertNotIn("downloadThread = null;\n                downloadCancelRequested = false;", center)
        # MainActivity: row tap detail dialog, [다시 다운로드], live regions
        for needle in ("private void showDownloadHistoryDetail(",
                       "if (DownloadHistory.detailOpenable(dlRec, hasPendingApk)) {",
                       "DownloadHistory.rowA11y(dlRec, dlTime, hasPendingApk)",
                       "() -> showDownloadHistoryDetail(detailDl, dlTime, pendingNow)",
                       "private void startRedownload() {",
                       "private void checkThenDownload() {",
                       "this::startRedownload",
                       "final String extraLabel,\n      final Runnable onExtra) {",
                       "updateBusyView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);",
                       "updateProgressView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);",
                       "private void announceUpdateProgress(boolean force) {",
                       "private void announceUpdateBusy() {",
                       "announceUpdateProgress(false);",
                       "announceUpdateProgress(true);\n      announceUpdateBusy();",
                       "updateProgressView.setContentDescription(null);"):
            self.assertIn(needle, main, needle)
        self.assertEqual(main.count("setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)"), 6)
        self.assertNotIn("DownloadHistory.append(", main)
        self.assertEqual(main.count("DownloadHistory.append("), 0)
        # AppUpdater: actual SHA out parameter
        self.assertIn("String[] actualShaOut)", updater)
        self.assertIn("actualShaOut[0] = actual == null ? \"\" : actual;", updater)
        # Lang: the 17 new v1.0.0 keys
        for key in ("update_hist_canceled", "update_dl_detail_title_plain", "update_dl_detail_title_fail",
                    "update_dl_detail_title_canceled", "update_dl_reason_space", "update_dl_reason_sha",
                    "update_dl_reason_integrity", "update_dl_detail_sha", "update_dl_retry_btn",
                    "update_dl_cancel_reason", "update_dl_next_offline", "update_dl_next_timeout",
                    "update_dl_next_http", "update_dl_next_verify", "update_dl_next_failed",
                    "update_dl_next_space", "update_dl_next_canceled"):
            self.assertIn('row("%s"' % key, lang, key)
        self.assertIn('row("update_dl_retry_btn", "다시 다운로드", "Download again", "重新下载", "再ダウンロード", "Скачать снова", "ดาวน์โหลดใหม่");', lang)
        self.assertIn('public static final String USER_AGENT = "PadRemote/1.0.0";', updater)


# ------------------------------------------------------------------ v1.0.0 download stats · long-press copy · digest-disagree · chunked bytes
class V0134ReleaseDocsTests(unittest.TestCase):
    """v1.0.0: download statistics line, long-press copy of a failed/canceled row, digest-disagree
    vs sha256 mismatch labels, chunked decimal progress size, strict wholeElapsed, bucket guard."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0134_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "DownloadHistory.statsLine",
                       "wholeElapsed", "digest-disagree", "shaApiSummaryLine", "update_dl_detail_sha_api",
                       "update_dl_copy_empty", "update_dl_longpress_a11y", "UpdateProgress.size",
                       "announceBucket", "tapCaption", "detailRowA11y", "copyDownloadDetail",
                       "update_diag_dl_stats", "detailMessage", "update_dl_detail_sha",
                       "update_dl_retry_btn", "ACCESSIBILITY_LIVE_REGION_POLITE", "startRedownload",
                       "commitVerifiedPart", "finishedAtMs", "showGlassDialog", "DOWNLOAD_HISTORY_LOCK",
                       "CANCEL_LOCK", "Bearer ***", "MinHeightRow"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertNotIn("__APK_SHA__", notes)
        self.assertNotIn("__JVM_CHECKS__", notes)
        self.assertNotIn("PENDING_", notes)
        self.assertNotIn("TBD_", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("DownloadHistory.statsLine", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0134_android_sources_and_lang(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        history = src("DownloadHistory.java")
        progress = src("UpdateProgress.java")
        center = src("UpdateCenter.java")
        main = src("MainActivity.java")
        views = src("Views.java")
        lang = src("Lang.java")
        updater = src("AppUpdater.java")
        history_java = src("UpdateHistory.java")
        # DownloadHistory: statsLine, long-press a11y, digest-disagree labels, strict wholeElapsed
        for needle in ("public static String statsLine(List<Record> records)",
                       "public static String detailRowA11y(Record rec, String timeText)",
                       "public static boolean digestDisagree(String detail)",
                       "public static String shaApiSummaryLine(String apiDigest, String checksumAsset)",
                       "static long wholeElapsed(Object v)",
                       "long elapsed = wholeElapsed(m.get(\"ms\"));",
                       "v instanceof Long || v instanceof Integer || v instanceof Short || v instanceof Byte",
                       "update_dl_reason_digest", "update_dl_detail_sha_api"):
            self.assertIn(needle, history, needle)
        self.assertNotIn("cleanElapsed(UpdateHistory.wholeNumber(m.get(\"ms\")))", history)
        # UpdateProgress: decimal size + bucket guard
        for needle in ("public static String size(long bytes)",
                       "if (b < 1_000L) return b + \" B\";",
                       "return String.format(Locale.ROOT, \"%.1f %s\", v, units[u]);",
                       "if (p < 0) p = 0;", "if (p > 100) p = 100;",
                       "public static int announceBucket(long done, long total)"):
            self.assertIn(needle, progress, needle)
        # AppUpdater: chunked fallback uses the decimal size
        self.assertIn("return UpdateProgress.size(d);", updater)
        # UpdateCenter: digest-disagree vs missing reason token
        self.assertIn("detail = \"digest-disagree\";", center)
        self.assertIn("detail = \"no usable SHA-256 (missing or invalid)\";", center)
        # MainActivity: stats line, long-press copy, honest toasts
        for needle in ("String dlStats = DownloadHistory.statsLine(dlShown);",
                       "if (!dlStats.isEmpty()) Views.caption(card, dlStats);",
                       "DownloadHistory.rowA11y(dlRec, dlTime, hasPendingApk)",
                       "() -> copyDownloadDetail(downloadDetailText(detailDl, dlTime, pendingNow)));",
                       "private void copyDownloadDetail(String text) {",
                       "toast(Lang.t(\"update_dl_copy_empty\"));",
                       "toast(copied ? Lang.t(\"update_dl_detail_copied_toast\") : Lang.t(\"conn_copy_failed\"));"):
            self.assertIn(needle, main, needle)
        # Views: 5-arg tapCaption long-press overload
        for needle in ("Runnable longPressAction) {", "t.setLongClickable(true);",
                       "t.setOnLongClickListener(", "longPressAction.run();",
                       "return tapCaption(parent, value, description, onClick, null);"):
            self.assertIn(needle, views, needle)
        # UpdateHistory: stats line in diagnostics + strict ms parse
        self.assertIn("String dlStats = DownloadHistory.statsLine(downloads);", history_java)
        self.assertIn("long elapsedMs = DownloadHistory.wholeElapsed(m.get(\"ms\"));", history_java)
        # Lang: the 8 new v1.0.0 keys
        for key in ("update_dl_stats", "update_dl_stats_rate", "update_dl_longpress_a11y",
                    "update_dl_copy_empty", "update_dl_detail_copied_toast", "update_dl_reason_digest",
                    "update_dl_detail_sha_api", "update_diag_dl_stats"):
            self.assertIn('row("%s"' % key, lang, key)
        self.assertIn('row("update_dl_stats", "최근 {1}건 중 성공 {2}건 ({3}%) · 평균 {4} ms"', lang)
        self.assertIn('row("update_dl_detail_sha_api", "API 다이제스트 {1} · 체크섬 {2}"', lang)
        self.assertIn('public static final String USER_AGENT = "PadRemote/1.0.0";', updater)



# ------------------------------------------------------------------ v1.0.0 fragment token + release docs
@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0135PwaFragmentTokenTests(unittest.TestCase):
    """v1.0.0 audit: a pairing link that carries the token in the fragment (#token=…) is read
    like ?token= and stripped from the address bar / browser history with window.history."""

    def test_fragment_token_is_saved_and_stripped(self):
        token = "fragmenttoken0123456789abcd"
        box = PwaSandbox(conn=None, hash_fragment="#token=" + token)
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        self.assertEqual(box.ctx.eval("__replaceStateCalls[0]"), "/")
        stored = box.stored("conn")
        self.assertIsNotNone(stored)
        self.assertEqual(stored["token"], token)
        self.assertTrue(stored["connected"])

    def test_fragment_code_is_stripped_and_never_saved_as_token(self):
        box = PwaSandbox(conn=None, hash_fragment="#token=012345")
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        self.assertEqual(box.ctx.eval("__replaceStateCalls[0]"), "/")
        self.assertEqual(box.el("pairCodeInput")["value"], "012345")
        stored = box.stored("conn")
        if stored:
            self.assertNotEqual(stored.get("token"), "012345")

    def test_unusable_fragment_token_is_still_stripped(self):
        box = PwaSandbox(conn={"host": "192.168.0.12", "port": 8765,
                               "token": "existingtoken1234567890", "connected": True},
                         hash_fragment="#token=")
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        self.assertEqual(box.ctx.eval("__replaceStateCalls[0]"), "/")
        self.assertEqual(box.stored("conn")["token"], "existingtoken1234567890")

    def test_plain_anchor_fragment_is_not_stripped(self):
        box = PwaSandbox(conn=None, hash_fragment="#section-2")
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 0)

    def test_query_token_still_wins_over_fragment(self):
        token = "querytoken0123456789abcdef"
        box = PwaSandbox(conn=None, search="?token=" + token, hash_fragment="#token=012345")
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        self.assertEqual(box.stored("conn")["token"], token)


class V0135ReleaseDocsTests(unittest.TestCase):
    """v1.0.0: pending APK summary + [Delete file] + success detail, .sha256 asset cause
    breakdown, decimal received/total progress, empty-time line block, download filters/collapse,
    share header recent-downloads summary, PWA fragment token cleanup, deep audit NOFOLLOW."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0135_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "1020236", "1.02 MB",
                       "61721ee1cc82a001935466514272adc33cc6f2d9673ef80f8ebd2386f80932d8",
                       "236685", "96fc657cc4bc6488a6380313e122b77554eb3f496563af13b60bda5188ae401d",
                       "DownloadHistory.pendingSummary", "deletePendingUpdateFile", "parseSha256Asset",
                       "sha-asset", "len65", "update_dl_reason_sha_asset", "update_dl_detail_sha_asset",
                       "update_dl_sha_asset_len65", "update_dl_delete_btn", "update_dl_detail_title_ok",
                       "update_dl_share_summary", "open.download_history", "download_history_filter",
                       "UpdateHistory.diagShareBody", "update_dl_filter_empty_ok", "#token=", "NOFOLLOW",
                       "wholeElapsed", "releases/tag/v1.0.0", "실기기 미검증", "v1.0.0"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        self.assertIn("cbe9903d5265e65bba52048a2ba5871eafe66058e3834cefc8064bc194afc1cf",
                      self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("parseSha256Asset", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0135_android_sources_and_lang(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        history = src("DownloadHistory.java")
        progress = src("UpdateProgress.java")
        center = src("UpdateCenter.java")
        main = src("MainActivity.java")
        lang = src("Lang.java")
        updater = src("AppUpdater.java")
        history_java = src("UpdateHistory.java")
        accordion = src("AccordionPrefs.java")
        for needle in ("public static String pendingSummary(String name, long sizeBytes, String sha256)",
                       "public static String shaAssetCause(String rawError)",
                       "public static String shaAssetSummaryLine(String rawError)",
                       "public static boolean detailOpenable(Record rec, boolean hasPendingApk)",
                       "public static String rowA11y(Record rec, String timeText, boolean hasPendingApk)",
                       "public static String shareSummaryLine(String filter, List<Record> records)",
                       "public static boolean collapsible(List<Record> shown)",
                       "public static List<Record> visibleRecords(List<Record> shown, boolean expanded)",
                       "public static String toggleA11y(List<Record> shown, boolean expanded)",
                       "public static final int MIN_COLLAPSE_RECORDS = 6",
                       "if (time.trim().isEmpty()) return \"\";",
                       "update_dl_reason_sha_asset", "update_dl_detail_sha_asset"):
            self.assertIn(needle, history, needle)
        self.assertEqual(history.count("detailOpenable(Record rec, boolean hasPendingApk)"), 1)
        for needle in ("public static final class ShaAsset",
                       "public static ShaAsset parseSha256Asset(String content)",
                       "public static String shortSha(String sha)",
                       "public static boolean deletePendingUpdateFile(File dir, String name)",
                       "SHA_ASSET = \"sha-asset\"",
                       "CAUSE_LEN65", "CAUSE_NAME", "CAUSE_TWO", "CAUSE_FORMAT",
                       "UpdateProgress.size(clamped) + \" / \" + UpdateProgress.size(t)"):
            self.assertIn(needle, updater, needle)
        for needle in ("static boolean deletePendingApk(Context c)",
                       "static long pendingSizeBytes(Context c, String fileName)",
                       "KEY_DL_HISTORY_FILTER = \"download_history_filter\"",
                       "static String downloadFilter(Context c)",
                       "static void setDownloadFilter(Context c, String filter)",
                       "detail = AppUpdater.SHA_ASSET + \":\" + parsedAsset.cause;",
                       "AppUpdater.parseSha256Asset(shaFileText)",
                       "if (DOWNLOAD.isBusy()) return false;"):
            self.assertIn(needle, center, needle)
        self.assertEqual(center.count("AppUpdater.isSymlink(f) || !AppUpdater.isRegularNoFollow(f)"), 6)
        for needle in ("DownloadHistory.pendingSummary(pending, pendingBytes, pendingSha)",
                       "private void deletePendingApkNow()",
                       "private String downloadDetailText(",
                       "DownloadHistory.filterChipLabel(f, downloadHistory)",
                       "DownloadHistory.visibleRecords(dlShown, !dlCollapsible || dlOpen)",
                       "DownloadHistory.toggleA11y(dlShown, dlOpen)",
                       "KEY_DL_HISTORY_OPEN =",
                       "clearDlHistoryOpenPref();"):
            self.assertIn(needle, main, needle)
        for needle in ("public static String diagShareBody(\n      String version, String report, String filter, List<Record> records)",
                       "List<DownloadHistory.Record> downloadRecords) {",
                       "DownloadHistory.shareSummaryLine(downloadFilter, downloadRecords)"):
            self.assertIn(needle, history_java, needle)
        self.assertIn("public static final String DOWNLOAD_HISTORY = \"download_history\";", accordion)
        keys = ("update_dl_pending_file", "update_dl_delete_btn", "update_dl_delete_a11y",
                "update_dl_delete_busy_toast", "update_dl_deleted_toast", "update_dl_delete_failed_toast",
                "update_dl_detail_title_ok", "update_dl_detail_file_label", "update_dl_detail_ok_body",
                "update_dl_open_pending_a11y", "update_dl_reason_sha_asset", "update_dl_detail_sha_asset",
                "update_dl_next_sha_asset", "update_dl_sha_asset_len65", "update_dl_sha_asset_two",
                "update_dl_sha_asset_name", "update_dl_sha_asset_format", "update_dl_sha_asset_empty",
                "update_dl_filter_empty_ok", "update_dl_filter_empty_fail", "update_dl_toggle_a11y",
                "update_dl_share_summary")
        for key in keys:
            self.assertIn('row("%s"' % key, lang, key)
        for key in keys:
            line = [l for l in lang.split("\n") if ('row("%s"' % key) in l][0]
            # six language strings on each new row: exactly 7 quoted literals (key + 6 texts)
            self.assertEqual(line.count('"'), 14, key)
        self.assertIn('row("update_dl_detail_sha_asset", "체크섬 파일 손상 · 원인: {1}"', lang)
        self.assertIn('row("update_dl_sha_asset_len65", "65자 해시"', lang)
        self.assertIn('row("update_dl_share_summary", "최근 받기 요약: {1}"', lang)
        self.assertIn("public static String size(long bytes)", progress)
        self.assertIn('public static final String USER_AGENT = "PadRemote/1.0.0";', updater)

    def test_v0135_pwa_fragment_source_contract(self):
        js = server_static("app.js")
        self.assertIn("hashText.indexOf(\"#token=\") === 0", js)
        self.assertIn("var hashToken = hashText.indexOf(\"#token=\") === 0;", js)
        self.assertIn("var cleanUrl = false;", js)
        self.assertIn("if (cleanUrl && window.history && typeof window.history.replaceState === \"function\") {", js)
        self.assertEqual(js.count('window.history.replaceState(null, "", location.pathname);'), 1)
        self.assertEqual(js.count("history.replaceState("), js.count("window.history.replaceState("))


# ------------------------------------------------------------------ v1.0.0 PWA token validation
@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0136PwaTokenUrlTests(unittest.TestCase):
    """v1.0.0 audit: a pairing URL token that is not 16..128 URL/header-safe characters (a cut
    copy, a space/newline, non-ASCII) is never saved as conn.token — it would make every request
    fail after the token had already been stripped from the address bar."""

    def test_invalid_query_token_is_not_saved_but_is_stripped(self):
        existing = {"host": "192.168.0.12", "port": 8765,
                    "token": "existingtoken1234567890", "connected": True}
        box = PwaSandbox(conn=existing, search="?token=short")
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        self.assertEqual(box.ctx.eval("__replaceStateCalls[0]"), "/")
        self.assertEqual(box.stored("conn")["token"], "existingtoken1234567890")

    def test_token_with_space_or_control_is_refused(self):
        box = PwaSandbox(conn=None, search="?token=bad%20token%20with%20spaces%2012345")
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        stored = box.stored("conn")
        if stored:
            self.assertFalse(stored.get("token"))
        box2 = PwaSandbox(conn=None, search="?token=line%0Abreak0123456789abcdef")
        self.assertEqual(box2.ctx.eval("__replaceStateCalls.length"), 1)
        stored2 = box2.stored("conn")
        if stored2:
            self.assertFalse(stored2.get("token"))

    def test_invalid_fragment_token_is_not_saved_but_is_stripped(self):
        existing = {"host": "192.168.0.12", "port": 8765,
                    "token": "existingtoken1234567890", "connected": True}
        box = PwaSandbox(conn=existing, hash_fragment="#token=tiny")
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        self.assertEqual(box.stored("conn")["token"], "existingtoken1234567890")

    def test_valid_query_and_fragment_tokens_still_save(self):
        token = "validtoken0123456789abcdef"
        box = PwaSandbox(conn=None, search="?token=" + token)
        self.assertEqual(box.stored("conn")["token"], token)
        box2 = PwaSandbox(conn=None, hash_fragment="#token=" + token)
        self.assertEqual(box2.stored("conn")["token"], token)

    def test_too_long_token_is_refused(self):
        box = PwaSandbox(conn=None, search="?token=" + ("a" * 129))
        self.assertEqual(box.ctx.eval("__replaceStateCalls.length"), 1)
        stored = box.stored("conn")
        if stored:
            self.assertFalse(stored.get("token"))


class V0136ReleaseDocsTests(unittest.TestCase):
    """v1.0.0: average-speed remaining time, [파일 지우기] confirmation, record-area compression
    + unified [기록 요약] dialog, per-outcome download counts + diagnostics counts line, pending
    APK SHA-256 cache + NOFOLLOW guards, PWA pairing-URL token validation."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def _android_src(self, name):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        with open(os.path.join(root, name), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0136_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "UpdateProgress.etaSeconds",
                       "update_download_eta", "update_dl_delete_title", "update_dl_delete_body",
                       "update_dl_delete_confirm", "deleteConfirmBody", "update_dl_counts",
                       "update_diag_dl_counts", "recordsCompressible", "recordsSummary",
                       "update_records_more", "update_records_less", "summaryDialogBody",
                       "update_summary_btn", "update_detail_copy_btn", "ShaMatchCache",
                       "fileMatchesSha256", "signerLine", "update_dl_signer_line", "NOFOLLOW",
                       "resolveApk", "isUsablePairToken", "releases/tag/v1.0.0",
                       "실기기 미검증", "v1.0.0"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("isUsablePairToken", pc_readme)
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md",
                    "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0136_android_sources_and_lang(self):
        progress = self._android_src("UpdateProgress.java")
        updater = self._android_src("AppUpdater.java")
        center = self._android_src("UpdateCenter.java")
        main = self._android_src("MainActivity.java")
        history = self._android_src("DownloadHistory.java")
        history_java = self._android_src("UpdateHistory.java")
        provider = self._android_src("UpdateProvider.java")
        lang = self._android_src("Lang.java")
        for needle in ("public static long etaSeconds(long done, long total, long elapsedMs)",
                       "public static String etaText(long done, long total, long elapsedMs)",
                       "public static String progressBody(long done, long total, long elapsedMs)",
                       "public static final long ETA_MIN_ELAPSED_MS = 1_000L",
                       "public static final long ETA_MAX_SECONDS = 3_600L",
                       "long elapsed = r > 0 ? 0L : elapsedMs;",
                       "return Lang.f(\"update_download_eta\", String.valueOf(secs));"):
            self.assertIn(needle, progress, needle)
        for needle in ("public static final class ShaMatchCache",
                       "public static boolean fileMatchesSha256(File file, String expectedHex)",
                       "java.nio.file.Files.newInputStream(file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)",
                       "public static String signerSummaryKey(int signerState)",
                       "SIGNER_UNKNOWN = 0", "SIGNER_MATCH = 1", "SIGNER_MISMATCH = 2"):
            self.assertIn(needle, updater, needle)
        for needle in ("private static final AppUpdater.ShaMatchCache pendingShaCache = new AppUpdater.ShaMatchCache();",
                       "!AppUpdater.isSha256Hex(sha) || !pendingShaCache.matches(file, sha)",
                       "private static volatile long downloadStartedNanos = 0L;",
                       "UpdateProgress.progressBody(p.done, p.total, dlEtaWindow, elapsedMs)",
                       "downloadStartedNanos = System.nanoTime();\n      dlEtaWindow.reset();",
                       "pendingShaCache.clear();"):
            self.assertIn(needle, center, needle)
        for needle in ("private static final String KEY_UPDATE_RECORDS_OPEN = \"update_records_open\";",
                       "UpdateHistory.recordsCompressible(checkHistory, downloadHistory)",
                       "UpdateHistory.recordsSummary(checkHistory, downloadHistory)",
                       "UpdateHistory.recordsToggleLabel(false)",
                       "UpdateHistory.recordsToggleLabel(true)",
                       "UpdateHistory.recordsToggleA11y(checkHistory, downloadHistory, false)",
                       "UpdateHistory.recordsToggleA11y(checkHistory, downloadHistory, true)",
                       "DownloadHistory.countsLine(dlShown)",
                       "private void confirmDeletePendingApk()",
                       "DownloadHistory.deleteConfirmBody(",
                       "private void showUpdateSummaryDialog()",
                       "private void shareSummaryText(String subject, String body)",
                       "m.setTextIsSelectable(true);",
                       "DownloadHistory.detailMessage(rec, timeText, pending, size, sha, fp, signerState)",
                       "this::confirmDeletePendingApk"):
            self.assertIn(needle, main, needle)
        for needle in ("public static String countsLine(List<Record> records)",
                       "public static String deleteConfirmBody(String name, long sizeBytes, String sha256)",
                       "public static String signerLine(String fingerprint, int signerState)",
                       "public static Record newestFailure(List<Record> records)",
                       "public static String newestFailureLabel(List<Record> records)",
                       "String pendingFingerprint,", "int signerState) {"):
            self.assertIn(needle, history, needle)
        for needle in ("public static boolean recordsCompressible(",
                       "public static String recordsSummary(",
                       "public static String recordsToggleLabel(boolean expanded)",
                       "public static String recordsToggleA11y(",
                       "public static String checkStatsLine(List<Record> records)",
                       "public static String newestFailureLabel(List<Record> records)",
                       "public static String summaryDialogBody(",
                       "DownloadHistory.countsLine(downloads)",
                       "Lang.t(\"update_diag_dl_counts\")"):
            self.assertIn(needle, history_java, needle)
        self.assertIn("File raw = new File(dir, path);", provider)
        self.assertIn("if (AppUpdater.isSymlink(raw) || !AppUpdater.isRegularNoFollow(raw)) return null;", provider)
        keys = ("update_download_eta", "update_dl_counts", "update_dl_delete_title",
                "update_dl_delete_body", "update_dl_delete_confirm", "update_dl_signer_line",
                "update_signer_match", "update_signer_mismatch", "update_signer_unknown",
                "update_records_summary", "update_records_more", "update_records_less",
                "update_records_toggle_a11y", "update_summary_btn", "update_summary_btn_a11y",
                "update_summary_title", "update_summary_none", "update_summary_check_head",
                "update_summary_dl_head", "update_summary_counts", "update_summary_newest_check_fail",
                "update_summary_newest_dl_fail", "update_summary_check_stats",
                "update_summary_copied_toast", "update_summary_share_subject",
                "update_summary_share_chooser", "update_diag_dl_counts")
        for key in keys:
            self.assertIn('row("%s"' % key, lang, key)
        for key in keys:
            line = [l for l in lang.split("\n") if ('row("%s"' % key) in l][0]
            # six language strings on each new row: exactly 7 quoted literals (key + 6 texts)
            self.assertEqual(line.count('"'), 14, key)
        self.assertIn('row("update_download_eta", "남은 시간 약 {1}초"', lang)
        self.assertIn('row("update_dl_counts", "성공 {1} · 취소 {2} · 실패 {3}"', lang)
        self.assertIn('row("update_records_summary", "확인 {1}건(성공률 {2}%) · 다운로드 {3}건(성공률 {4}%)"', lang)
        self.assertIn('row("update_dl_signer_line", "대기 APK 서명 키 · {1} · {2}"', lang)
        self.assertIn('public static final String USER_AGENT = "PadRemote/1.0.0";', updater)

    def test_v0136_pwa_token_source_contract(self):
        js = server_static("app.js")
        self.assertIn("} else if (t && isUsablePairToken(t)) {", js)
        self.assertIn("if (t || hashToken) cleanUrl = true;", js)
        self.assertEqual(js.count("window.history.replaceState(null, \"\", location.pathname);"), 1)
        self.assertEqual(js.count("history.replaceState("), js.count("window.history.replaceState("))


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0136PwaConnectTokenTests(unittest.TestCase):
    """v1.0.0 audit: the connection form refuses a token that cannot be a valid pairing token
    (short, spaces, non-ASCII) with a clear toast instead of saving it and failing every call."""

    def test_connect_with_malformed_token_is_refused(self):
        sb = PwaSandbox()
        sb.ctx.eval(
            "__els['hostInput'].value = '192.168.0.12';"
            "__els['portInput'].value = '8765';"
            "__els['tokenInput'].value = 'short token';"
        )
        sb.click("connConnect:click")
        self.assertIsNone(sb.stored("conn"))
        self.assertIn("페어링 토큰 형식이 올바르지 않아요", sb.el("toast")["text"])

    def test_connect_with_valid_token_still_accepted(self):
        sb = PwaSandbox()
        sb.ctx.eval(
            "__els['hostInput'].value = '192.168.0.12';"
            "__els['portInput'].value = '8765';"
            "__els['tokenInput'].value = 'tok-abcdef1234567890';"
            "__fetchQueue.push({status:200, data:{ok:true, name:'HOME-PC', version:'1.0.0', serverVersion:'1.0.0', apiVersion:1, capabilities:['ping'], features:['mouse']}});"
        )
        sb.click("connConnect:click")
        stored = sb.stored("conn")
        self.assertIsNotNone(stored)
        self.assertEqual(stored["token"], "tok-abcdef1234567890")

    def test_empty_token_keeps_its_message(self):
        sb = PwaSandbox()
        sb.ctx.eval(
            "__els['hostInput'].value = '192.168.0.12';"
            "__els['portInput'].value = '8765';"
            "__els['tokenInput'].value = '';"
        )
        sb.click("connConnect:click")
        self.assertEqual(sb.el("toast")["text"], "페어링 토큰을 입력하세요. PC 서버 화면에서 확인할 수 있어요.")


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0137PwaFixesTests(unittest.TestCase):
    """v1.0.0 deep-audit PWA fixes: backup restore token rule + default-port pairing link."""

    def test_backup_import_rejects_malformed_token_short(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "",
                "connected": False, "pcName": "HOME-PC", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        doc = {"app": "PadRemote", "version": 1,
               "profiles": [{"host": "10.0.0.5", "port": 8765, "token": "short"}]}
        box.import_backup(json.dumps(doc))
        stored = box.stored("conn")
        self.assertEqual(stored["host"], "10.0.0.5")
        self.assertEqual(stored["token"], "")
        self.assertFalse(stored.get("connected", False))

    def test_backup_import_rejects_malformed_token_chars_and_code(self):
        for bad in ("bad token", "tok<en>1234567890", "123456", "a" * 300):
            conn = {"host": "192.168.0.12", "port": 8765, "token": "", "connected": False,
                    "pcName": "", "serverVersion": "", "serverCompat": ""}
            box = PwaSandbox(conn)
            doc = {"app": "PadRemote", "version": 1,
                   "profiles": [{"host": "10.0.0.5", "port": 8765, "token": bad}]}
            box.import_backup(json.dumps(doc))
            self.assertEqual(box.stored("conn")["token"], "", bad)

    def test_backup_import_accepts_valid_token(self):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "", "connected": False,
                "pcName": "", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        good = "0123456789abcdef0123456789abcdef"
        doc = {"app": "PadRemote", "version": 1,
               "profiles": [{"host": "10.0.0.5", "port": 8765, "token": good}]}
        box.import_backup(json.dumps(doc))
        stored = box.stored("conn")
        self.assertEqual(stored["host"], "10.0.0.5")
        self.assertEqual(stored["token"], good)

    def test_pairing_link_on_default_http_port_saves_port_80(self):
        tok = "0123456789abcdef0123456789abcdef"
        box = PwaSandbox(search="?token=" + tok, hostname="192.168.0.50", port="", protocol="http:")
        stored = box.stored("conn")
        self.assertEqual(stored["host"], "192.168.0.50")
        self.assertEqual(stored["port"], 80)
        self.assertEqual(stored["token"], tok)

    def test_pairing_link_on_https_default_port_saves_443(self):
        tok = "0123456789abcdef0123456789abcdef"
        box = PwaSandbox(search="?token=" + tok, hostname="padremote.example", port="", protocol="https:")
        stored = box.stored("conn")
        self.assertEqual(stored["host"], "padremote.example")
        self.assertEqual(stored["port"], 443)

    def test_pairing_link_with_explicit_port_is_kept(self):
        tok = "0123456789abcdef0123456789abcdef"
        box = PwaSandbox(search="?token=" + tok, hostname="192.168.0.50", port="9000", protocol="http:")
        self.assertEqual(box.stored("conn")["port"], 9000)


class V0137ReleaseDocsTests(unittest.TestCase):
    """v1.0.0 release contracts: versions, docs, six-language Lang rows, source hooks."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0137_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "failureClassOf", "visibleFilters",
                       "effectiveFilter", "filteredTitle", "isNewestFailure", "SignerCache",
                       "pendingSignerCache", "checkTrendLine", "trendLine", "update_dl_trend",
                       "update_check_trend", "update_summary_clear_checks", "update_summary_clear_downloads",
                       "setTextIsSelectable", "isUsablePairToken", "v1.0.0", "실기기 미검증",
                       "releases/tag/v1.0.0", "1024332", "1024.33 KB", "1.02 MB",
                       "61640fed595081ee6c3d88af2e2874c1bcc8f764701e080c18c9c34e6821df56",
                       "237696", "237.70 KB",
                       "10fa755a08b04a1b942d44411e08b094a5163660b4a8511db531c88ae1c1ecef"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("SignerCache", pc_readme)
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0137_lang_rows_have_six_languages(self):
        lang = self._read(os.path.join("src", "dev", "warage", "padremote", "Lang.java"))
        for key in ("update_dl_class_http_403", "update_dl_class_timeout", "update_dl_class_checksum",
                    "update_dl_class_sha_asset", "update_dl_class_space", "update_dl_filter_empty",
                    "update_dl_history_filtered", "update_trend_up", "update_trend_down", "update_trend_same",
                    "update_dl_trend", "update_check_trend", "update_summary_clear_checks",
                    "update_summary_clear_downloads"):
            line = next((ln for ln in lang.splitlines() if ('row("%s"' % key) in ln), "")
            self.assertTrue(line, key)
            self.assertEqual(line.count('"'), 14, key)

    def test_v0137_source_contracts(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        dl = src("DownloadHistory.java")
        for needle in ("public static String failureClassOf(Record rec)",
                       "public static List<String> visibleFilters(List<Record> records, String selected)",
                       "public static String effectiveFilter(String saved, List<Record> records)",
                       "public static boolean isNewestFailure(Record rec, List<Record> records)",
                       "public static String trendLine(List<Record> records)",
                       "public static String filteredTitle(String filter, List<Record> records)",
                       'FILTER_HTTP_403 = "http403"', 'FILTER_TIMEOUT = "timeout"',
                       'FILTER_CHECKSUM = "checksum"', 'FILTER_SHA_ASSET = "shaasset"',
                       'FILTER_SPACE = "space"', 'FILTER_OK = "ok"'):
            self.assertIn(needle, dl, needle)
        uh = src("UpdateHistory.java")
        for needle in ("public static String checkTrendLine(List<Record> records)",
                       "String checkTrend = cleanLine(checkTrendLine(checks));",
                       "String dlTrend = cleanLine(DownloadHistory.trendLine(downloads));"):
            self.assertIn(needle, uh, needle)
        au = src("AppUpdater.java")
        for needle in ("public static final class SignerCache", "public static boolean isShortFingerprint(String fp)",
                       "static String cacheKey(File file)"):
            self.assertIn(needle, au, needle)
        uc = src("UpdateCenter.java")
        for needle in ("private static final AppUpdater.SignerCache pendingSignerCache = new AppUpdater.SignerCache();",
                       "pendingSignerCache.clear();", "refreshPendingSignerCache(c, f)",
                       "DownloadHistory.effectiveFilter(saved, downloadHistory(c))"):
            self.assertIn(needle, uc, needle)
        self.assertGreaterEqual(uc.count("pendingSignerCache.clear();"), 5)
        main = src("MainActivity.java")
        for needle in ("for (String f : DownloadHistory.visibleFilters(downloadHistory, currentDlFilter))",
                       "DownloadHistory.isNewestFailure(rec, UpdateCenter.downloadHistory(this))",
                       "Lang.t(\"update_summary_clear_checks\")",
                       "Lang.t(\"update_summary_clear_downloads\")",
                       "final String[] extraLabels,", "extraLabels.toArray(new String[0])",
                       "private void showGlassDialogImpl("):
            self.assertIn(needle, main, needle)
        self.assertGreaterEqual(main.count("setTextIsSelectable(true)"), 1)
        app = server_static("app.js")
        self.assertIn('if (tok && !isUsablePairToken(tok)) tok = "";', app)
        self.assertIn('lp = lproto === "https:" ? 443 : (lproto === "http:" || lproto === "" ? 80 : 8765);', app)


@unittest.skipUnless(quickjs is not None, "quickjs is not installed")
class V0138PwaBackupPortTests(unittest.TestCase):
    """v1.0.0 audit: a restored backup profile port must be a real integer 1..65535."""

    def _import_port(self, port):
        conn = {"host": "192.168.0.12", "port": 8765, "token": "", "connected": False,
                "pcName": "", "serverVersion": "", "serverCompat": ""}
        box = PwaSandbox(conn)
        doc = {"app": "PadRemote", "version": 1,
               "profiles": [{"host": "10.0.0.5", "port": port, "token": ""}]}
        box.import_backup(json.dumps(doc))
        return box.stored("conn")

    def test_boolean_port_is_rejected(self):
        stored = self._import_port(True)
        self.assertEqual(stored["host"], "192.168.0.12")
        self.assertEqual(stored["port"], 8765)

    def test_fractional_port_is_rejected(self):
        stored = self._import_port(8765.5)
        self.assertEqual(stored["port"], 8765)

    def test_out_of_range_ports_are_rejected(self):
        for bad in (0, 70000, -1):
            self.assertEqual(self._import_port(bad)["port"], 8765, bad)

    def test_numeric_string_and_integer_ports_are_accepted(self):
        self.assertEqual(self._import_port("8765")["port"], 8765)
        stored = self._import_port(9000)
        self.assertEqual(stored["host"], "10.0.0.5")
        self.assertEqual(stored["port"], 9000)


class V0138ReleaseDocsTests(unittest.TestCase):
    """v1.0.0 release contracts: versions, docs, six-language Lang rows, source hooks."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0138_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "EtaWindow", "ETA_WINDOW_MS",
                       "nowElapsedMs", "progressBody", "PendingMetaCache", "PendingMeta",
                       "readPendingArchive", "FILTER_HTTP_5XX", "FILTER_OTHER",
                       "categoryCountsLine", "diagShareDownloadLine", "effectiveFilter",
                       "visibleFilters", "MAX_RECORDS", "16,384", "MAX_REPORT_CHARS",
                       "CHECK_HISTORY_LOCK", "MAX_REASON_LABEL_CHARS", "PendingMetaCache",
                       "update_dl_class_http_5xx", "update_dl_class_other", "update_diag_dl_classes",
                       "update_dl_no_failures", "CappedScrollView", "setTextIsSelectable",
                       "V0138PwaBackupPortTests", "v1.0.0", "실기기 미검증",
                       "LiveCheck38", "locationLen=955", "hits=1 misses=1", "10488", "454",
                       "releases/tag/v1.0.0", "1028428", "1028.43 KB", "1.03 MB",
                       "2a430cbba3c01a6f3f6d31bd09b40cc1c2427070fdbff7b89aa13e9746c93d75",
                       "238484", "238.48 KB",
                       "a6607934d4d52fa4abed6bd490656a584c47fa1677dd77188353a172a22bdf83"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("PendingMetaCache", pc_readme)
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0138_lang_rows_have_six_languages(self):
        lang = self._read(os.path.join("src", "dev", "warage", "padremote", "Lang.java"))
        for key in ("update_dl_class_http_5xx", "update_dl_class_other", "update_dl_no_failures",
                    "update_diag_dl_classes"):
            line = next((ln for ln in lang.splitlines() if ('row("%s"' % key) in ln), "")
            self.assertTrue(line, key)
            self.assertEqual(line.count('"'), 14, key)

    def test_v0138_source_contracts(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        dl = src("DownloadHistory.java")
        for needle in ("public static final int MAX_RECORDS = 10;",
                       "public static final int MAX_RAW_CHARS = 16384;",
                       'FILTER_HTTP_5XX = "http5xx"', 'FILTER_OTHER = "other"',
                       "public static String categoryCountsLine(List<Record> records)",
                       "public static final int MAX_REASON_LABEL_CHARS = 40;",
                       "if (validCount(records) == 0) return out;"):
            self.assertIn(needle, dl, needle)
        uh = src("UpdateHistory.java")
        for needle in ("public static final int MAX_RECORDS = 10;",
                       "public static final int MAX_RAW_CHARS = 16384;",
                       "public static final int MAX_REPORT_CHARS = 4096;",
                       "while (json.length() > MAX_RAW_CHARS && all.size() > 1) {",
                       "public static String diagShareDownloadLine(List<DownloadHistory.Record> downloads)",
                       "String dlClasses = diagShareDownloadLine(downloadRecords);"):
            self.assertIn(needle, uh, needle)
        up = src("UpdateProgress.java")
        for needle in ("public static final long ETA_WINDOW_MS = 4_000L;",
                       "public static final int ETA_WINDOW_MAX_SAMPLES = 32;",
                       "public static final class EtaWindow",
                       "public synchronized long etaSeconds(long total, long nowElapsedMs)",
                       "public static String progressBody(long done, long total, EtaWindow window, long nowElapsedMs)"):
            self.assertIn(needle, up, needle)
        au = src("AppUpdater.java")
        for needle in ("public static final class PendingMeta",
                       "public static final class PendingMetaCache",
                       "String k = SignerCache.cacheKey(file);"):
            self.assertIn(needle, au, needle)
        uc = src("UpdateCenter.java")
        for needle in ("private static final AppUpdater.PendingMetaCache pendingMetaCache =",
                       "private static final UpdateProgress.EtaWindow dlEtaWindow = new UpdateProgress.EtaWindow();",
                       "private static PendingArchive readPendingArchive(Context c, File apk)",
                       "pendingMetaCache.matches(f)", "refreshPendingMetaCache(c, f)",
                       "private static final Object CHECK_HISTORY_LOCK = new Object();",
                       "if (!archive.fingerprint.isEmpty()) {"):
            self.assertIn(needle, uc, needle)
        self.assertGreaterEqual(uc.count("pendingMetaCache.clear();"), 5)
        self.assertEqual(uc.count("synchronized (CHECK_HISTORY_LOCK) {"), 5)
        main = src("MainActivity.java")
        for needle in ("AppUpdater.PendingMeta meta = UpdateCenter.pendingMeta(this, pending);",
                       "private static final class CappedScrollView extends ScrollView",
                       "bodyScroll.setMaxHeight(scrollMax);",
                       "ScreenFit.dialogBoxCapPx(budget, chrome, scrollMax)",
                       "extraLabels.toArray(new String[0])",
                       "Lang.t(\"update_summary_clear_checks\")",
                       "Lang.t(\"update_summary_clear_downloads\")"):
            self.assertIn(needle, main, needle)
        app = server_static("app.js")
        self.assertIn("var rawPort = prof.port;", app)
        self.assertIn("if (!(port >= 1 && port <= 65535) || Math.round(port) !== port) {", app)


class V0139ReleaseDocsTests(unittest.TestCase):
    """v1.0.0 release contracts: versions, docs, six-language Lang rows, source hooks."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0139_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "FILTER_HTTP_403", "FILTER_HTTP_5XX",
                       "FILTER_TIMEOUT", "FILTER_OFFLINE", "FILTER_OTHER", "CLASS_FILTERS",
                       "failureClassOf", "visibleClassFilters", "effectiveFilter", "filteredTitle",
                       "categoryCountsLine", "diagShareCheckLine", "isHttp5xx", "update_next_5xx",
                       "update_next_tls", "update_dl_next_5xx", "update_dl_next_tls",
                       "undoClearCheckHistory", "undoClearDownloadHistory", "clearedCheckHistoryCount",
                       "clearUndoBody", "undoDoneToast", "cleanCheckFilterPref", "update_history_filter",
                       "dialogBoxCapPx", "dialogScrollHeightPx", "update_class_offline",
                       "update_hist_filtered", "update_diag_check_classes", "update_summary_check_classes",
                       "update_clear_undo_title", "update_undo_btn", "v1.0.0", "실기기 미검증",
                       "1032524", "1032.52 KB", "1.03 MB",
                       "5d18c53b05e772d1eec0734bb1c6eebebd7b2ed11220b75993fdd99f09935c65",
                       "releases/tag/v1.0.0"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("undoClearCheckHistory", pc_readme)
        self.assertIn("dialogBoxCapPx", pc_readme)
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0139_lang_rows_have_six_languages(self):
        lang = self._read(os.path.join("src", "dev", "warage", "padremote", "Lang.java"))
        keys = ("update_class_offline", "update_hist_filtered", "update_diag_check_classes",
                "update_summary_check_classes", "update_next_5xx", "update_next_tls",
                "update_dl_next_5xx", "update_dl_next_tls", "update_clear_undo_title",
                "update_clear_undo_check_body", "update_clear_undo_dl_body", "update_undo_btn",
                "update_undo_check_done_toast", "update_undo_dl_done_toast", "update_undo_missing_toast")
        for key in keys:
            line = next((ln for ln in lang.splitlines() if ('row("%s"' % key) in ln), "")
            self.assertTrue(line, key)
            self.assertEqual(line.count('"'), 14, key)

    def test_v0139_source_contracts(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        uh = src("UpdateHistory.java")
        for needle in ('FILTER_HTTP_403 = "http403"', 'FILTER_HTTP_5XX = "http5xx"',
                       'FILTER_TIMEOUT = "timeout"', 'FILTER_OFFLINE = "offline"',
                       'FILTER_OTHER = "other"',
                       "public static String failureClassOf(Record rec)",
                       "public static List<String> visibleClassFilters(List<Record> records, String selected)",
                       "public static String effectiveFilter(String saved, List<Record> records)",
                       "public static String filteredTitle(String filter, List<Record> records)",
                       "public static String categoryCountsLine(List<Record> records)",
                       "public static String diagShareCheckLine(List<Record> records)",
                       "public static boolean isHttp5xx(String rawError)",
                       "public static String clearUndoBody(int count)",
                       "public static String undoDoneToast(int count)"):
            self.assertIn(needle, uh, needle)
        dh = src("DownloadHistory.java")
        for needle in ('Lang.t("update_dl_next_5xx")', 'Lang.t("update_dl_next_tls")',
                       'Lang.t("update_dl_class_http_5xx")'):
            self.assertIn(needle, dh, needle)
        uc = src("UpdateCenter.java")
        for needle in ("private static String lastClearedCheckRaw = \"\";",
                       "private static String lastClearedDownloadRaw = \"\";",
                       "static int clearCheckHistory(Context c) {",
                       "static int clearDownloadHistory(Context c) {",
                       "static boolean undoClearCheckHistory(Context c) {",
                       "static boolean undoClearDownloadHistory(Context c) {",
                       "static int clearedCheckHistoryCount() {",
                       "static int clearedDownloadHistoryCount() {",
                       "static boolean cleanCheckFilterPref(Context c) {",
                       "String effective = UpdateHistory.effectiveFilter(saved, checkHistory(c));"):
            self.assertIn(needle, uc, needle)
        sf = src("ScreenFit.java")
        for needle in ("public static int dialogScrollHeightPx(int budgetPx, int chromePx, int minScrollPx)",
                       "public static int dialogBoxCapPx(int measureCapPx, int chromePx, int scrollMaxPx)"):
            self.assertIn(needle, sf, needle)
        main = src("MainActivity.java")
        for needle in ("UpdateHistory.visibleClassFilters(checkHistory, currentFilter)",
                       "UpdateHistory.filteredTitle(currentFilter, checkHistory)",
                       "private void showClearUndoDialog(final boolean downloads, final int count) {",
                       "showClearUndoDialog(false, cleared);",
                       "showClearUndoDialog(true, cleared);",
                       "UpdateCenter.undoClearCheckHistory(this)",
                       "UpdateCenter.undoClearDownloadHistory(this)",
                       "UpdateHistory.effectiveFilter(UpdateCenter.historyFilter(this), hist)",
                       "ScreenFit.dialogScrollHeightPx(",
                       "ScreenFit.dialogBoxCapPx(budget, chrome, scrollMax)",
                       "MeasureSpec.makeMeasureSpec(boxCap, MeasureSpec.AT_MOST)",
                       "frame.removeAllViews();"):
            self.assertIn(needle, main, needle)
        self.assertNotIn("dlRowsKey", main)
        self.assertNotIn("updCatChipKey", main)


class V0140ReleaseDocsTests(unittest.TestCase):
    """v1.0.0 release contracts: versions, docs, six-language Lang rows, source hooks."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0140_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "InstallCheck",
                       "InstallArchiveCache", "InstallArchive", "pendingInstallArchive",
                       "installedSignerFingerprints", "currentVersionCode",
                       "showInstallBlockedDialog", "installCompatibility",
                       "COLLAPSED_VISIBLE_RECORDS", "MIN_COLLAPSE_RECORDS = 6",
                       "visibleFailureClasses", "filterShortcutLabel", "filterStateLine",
                       "SUMMARY_MAX_FILTER_SHORTCUTS", "categoryNextAction", "update_next_other",
                       "HTTP 503 (HTTP 5xx)", "reasonLabel", "recordRaw", "dialogBoxCapPx",
                       "update_filter_shortcut_check", "update_filter_shortcut_dl",
                       "update_install_block_title", "update_install_short_package",
                       "1049107", "1049.11 KB", "1.05 MB",
                       "b5ebc32840fa189534b4a0bb5b785da1181981730000886d194b9d8e8632d9a4",
                       "239558", "239.56 KB",
                       "2a3cd4a678819471b5a6735c5dc35027637caa5033d2022a792997fc8e96c099",
                       "10774", "460", "v1.0.0", "실기기 미검증",
                       "releases/tag/v1.0.0"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("InstallCheck", pc_readme)
        self.assertIn("filterShortcutLabel", pc_readme)
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0140_lang_rows_have_six_languages(self):
        lang = self._read(os.path.join("src", "dev", "warage", "padremote", "Lang.java"))
        keys = ("update_next_other", "update_filter_shortcut_check", "update_filter_shortcut_dl",
                "update_install_block_title", "update_install_block_signer",
                "update_install_block_downgrade", "update_install_block_package",
                "update_install_short_signer", "update_install_short_downgrade",
                "update_install_short_package")
        for key in keys:
            line = next((ln for ln in lang.splitlines() if ('row("%s"' % key) in ln), "")
            self.assertTrue(line, key)
            self.assertEqual(line.count('"'), 14, key)

    def test_v0140_source_contracts(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        ic = src("InstallCheck.java")
        for needle in ("public final class InstallCheck",
                       "public static String normalizeFingerprints(String[] sha256Hexes)",
                       "public static boolean sameSigners(String installedSigners, String archiveSigners)",
                       "public static boolean signersCoverInstalled(String installedSigners, String archiveSigners)",
                       "public static boolean isDowngrade(long installedVersionCode, long archiveVersionCode)",
                       "public static String check(",
                       "public static String messageKey(String reason)",
                       "public static String statusKey(String reason)",
                       "public static String titleKey(String reason)"):
            self.assertIn(needle, ic, needle)
        self.assertNotIn("import android.", ic)
        au = src("AppUpdater.java")
        for needle in ("public static final class InstallArchive",
                       "public static final class InstallArchiveCache",
                       'USER_AGENT = "PadRemote/1.0.0"'):
            self.assertIn(needle, au, needle)
        uc = src("UpdateCenter.java")
        for needle in ("private static final AppUpdater.InstallArchiveCache pendingInstallCache =",
                       "static AppUpdater.InstallArchive pendingInstallArchive(Context c, String fileName)",
                       "static String installedSignerFingerprints(Context c)",
                       "static long currentVersionCode(Context c)",
                       "pendingInstallCache.store(f, archive.install);",
                       "new AppUpdater.InstallArchive("):
            self.assertIn(needle, uc, needle)
        self.assertGreaterEqual(uc.count("pendingMetaCache.clear();"), 8)
        self.assertGreaterEqual(uc.count("pendingInstallCache.clear();"),
                                uc.count("pendingMetaCache.clear();"))
        uh = src("UpdateHistory.java")
        for needle in ("public static final int COLLAPSED_VISIBLE_RECORDS = 5;",
                       "public static final int MIN_COLLAPSE_RECORDS = 6;",
                       "static String recordRaw(Record rec) {",
                       "public static String categoryNextAction(String category)",
                       "public static List<String> visibleFailureClasses(List<Record> records)",
                       "public static String filterShortcutLabel(String filter, List<Record> records)",
                       "public static String summaryDialogBody(\n      List<Record> checks,\n      List<DownloadHistory.Record> downloads,\n      String checkFilter,\n      String downloadFilter) {",
                       'Lang.t("update_dl_class_http_5xx")',
                       'if (validCount(records) == 0) return "";'):
            self.assertIn(needle, uh, needle)
        dh = src("DownloadHistory.java")
        for needle in ("public static final int COLLAPSED_VISIBLE_RECORDS = 5;",
                       "public static final int MIN_COLLAPSE_RECORDS = 6;",
                       "public static String filterStateLine(String filter, List<Record> records)",
                       "public static String filterShortcutLabel(String filter, List<Record> records)",
                       "public static List<String> visibleFailureClasses(List<Record> records)",
                       "return validCount(shown) >= MIN_COLLAPSE_RECORDS;",
                       "if (normalizeResult(r.result).isEmpty()) continue;"):
            self.assertIn(needle, dh, needle)
        main = src("MainActivity.java")
        for needle in ("private String installCompatibility(String fileName) {",
                       "UpdateCenter.pendingInstallArchive(this, fileName)",
                       "UpdateCenter.installedSignerFingerprints(this)",
                       "UpdateCenter.currentVersionCode(this)",
                       "private void showInstallBlockedDialog(final String reason) {",
                       "Lang.t(InstallCheck.messageKey(reason))",
                       'Lang.t("update_install_block_title")',
                       "final String blocked = installCompatibility(pending);",
                       "if (!InstallCheck.OK.equals(blocked)) {",
                       "private static final int SUMMARY_MAX_FILTER_SHORTCUTS = 2;",
                       "UpdateHistory.summaryDialogBody(checks, downloads, checkFilterNow, dlFilterNow)",
                       "UpdateHistory.summaryFilterShortcuts(",
                       "UpdateHistory.SummaryShortcut",
                       "UpdateHistory.filterShortcutLabel(key, checks)",
                       "DownloadHistory.filterShortcutLabel(key, downloads)",
                       "6 - (extraLabels.size() + 2)",
                       "setRecordsOpenPref(true);",
                       "UpdateHistory.categoryNextAction(currentFilter)",
                       "ScreenFit.dialogBoxCapPx(budget, chrome, scrollMax)",
                       "MeasureSpec.makeMeasureSpec(boxCap, MeasureSpec.AT_MOST)"):
            self.assertIn(needle, main, needle)
        self.assertNotIn("dlRowsKey", main)
        self.assertNotIn("updCatChipKey", main)


class V0141ReleaseDocsTests(unittest.TestCase):
    """v1.0.0 release contracts: versions, docs, six-language Lang rows, source hooks."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0141_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "cleanUpdateFilterPrefs",
                       "migrateStoredFilter", "isValidFilter", "sanitizeStoredFilter",
                       "toggleSelection", "isClassFilter", "undoDialogKind", "dialogDismissHook",
                       "restoreUndoDialogAfterRecreate", "canUndo", "pendingCompatNotice",
                       "pendingMetaLine", "withPendingMetaLine", "update_pending_warn_minsdk",
                       "update_pending_warn_same", "update_dl_meta_line", "installedVersionCodeCache",
                       "toggleA11y", "validCount", "v1.0.0", "실기기 미검증",
                       "releases/tag/v1.0.0", "v1.0.0"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        self.assertIn("cleanUpdateFilterPrefs", pc_readme)
        self.assertIn("pendingCompatNotice", pc_readme)
        self.assertIn("toggleSelection", pc_readme)
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0141_lang_rows_have_six_languages(self):
        lang = self._read(os.path.join("src", "dev", "warage", "padremote", "Lang.java"))
        keys = ("update_pending_warn_minsdk", "update_pending_warn_same", "update_dl_meta_line")
        for key in keys:
            line = next((ln for ln in lang.splitlines() if ('row("%s"' % key) in ln), "")
            self.assertTrue(line, key)
            self.assertEqual(line.count('"'), 14, key)

    def test_v0141_source_contracts(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        uh = src("UpdateHistory.java")
        for needle in ("public static final int MAX_FILTER_CHARS = 16;",
                       "public static boolean isClassFilter(String filter)",
                       "public static String toggleSelection(String current, String tapped)",
                       "public static boolean isValidFilter(String raw)",
                       "public static String sanitizeStoredFilter(String raw)",
                       "public static String migrateStoredFilter(Object raw)",
                       "public static boolean canUndo(String stashRaw, int count, String storedRaw)",
                       "public static String pendingMetaLine(long versionCode, int minSdk)",
                       "public static String pendingCompatNotice(",
                       'return Lang.f("update_history_toggle_a11y", validCount(shown), toggleLabel(expanded));'):
            self.assertIn(needle, uh, needle)
        dh = src("DownloadHistory.java")
        for needle in ("public static final String[] CLASS_FILTERS = {",
                       "public static boolean isClassFilter(String filter)",
                       "public static String toggleSelection(String current, String tapped)",
                       "public static boolean isValidFilter(String raw)",
                       "public static String migrateStoredFilter(Object raw)",
                       "public static boolean canUndo(String stashRaw, int count, String storedRaw)",
                       "public static String withPendingMetaLine(",
                       'Lang.f("update_dl_meta_line", meta)',
                       "int pendingMinSdk)"):
            self.assertIn(needle, dh, needle)
        uc = src("UpdateCenter.java")
        for needle in ("static boolean cleanUpdateFilterPrefs(Context c) {",
                       "UpdateHistory.migrateStoredFilter(raw)",
                       "DownloadHistory.migrateStoredFilter(raw)",
                       "static boolean canUndoCheckHistory(Context c) {",
                       "static boolean canUndoDownloadHistory(Context c) {",
                       "UpdateHistory.canUndo(",
                       "DownloadHistory.canUndo(",
                       "private static volatile long installedVersionCodeCache = 0L;",
                       "if (code > 0L) installedVersionCodeCache = code;"):
            self.assertIn(needle, uc, needle)
        main = src("MainActivity.java")
        for needle in ("UpdateCenter.cleanUpdateFilterPrefs(this);",
                       'private String undoDialogKind = "";',
                       "private Runnable dialogDismissHook;",
                       'out.putString("undoDialog", undoDialogKind);',
                       "if (state != null) restoreUndoDialogAfterRecreate();",
                       "private void restoreUndoDialogAfterRecreate() {",
                       "if (!UpdateCenter.canUndoCheckHistory(this)) return;",
                       "if (!UpdateCenter.canUndoDownloadHistory(this)) return;",
                       'dialogDismissHook = () -> undoDialogKind = "";',
                       'undoDialogKind = downloads ? "download" : "check";',
                       "if (onDismissed != null) onDismissed.run();",
                       "UpdateHistory.toggleSelection(now, f)",
                       "DownloadHistory.toggleSelection(now, f)",
                       "UpdateHistory.pendingCompatNotice(",
                       "UpdateCenter.currentVersionCode(this)",
                       "DownloadHistory.detailMessage(rec, timeText, pending, size, sha, fp, signerState)",
                       "DownloadHistory.withPendingMetaLine(detail, pending, size, sha, pendingCode, pendingMinSdk);"):
            self.assertIn(needle, main, needle)
        au = src("AppUpdater.java")
        self.assertIn('USER_AGENT = "PadRemote/1.0.0"', au)
        rp = src("RemoteProtocol.java")
        self.assertIn('public static final String VERSION = "1.0.0";', rp)
        self.assertNotIn("dlRowsKey", main)
        self.assertNotIn("updCatChipKey", main)


class V0142ReleaseDocsTests(unittest.TestCase):
    """v1.0.0 release contracts: versions, docs, six-language Lang rows, source hooks."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0142_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "1040716", "1040.72 KB",
                       "1.04 MB", "136ffa3ab2868affc3d879c25918eb8003734d72b4f0616a468013f7425aea3a",
                       "240677", "240.68 KB",
                       "421d5a32900e128bfdd144b2f1db907ee54cd113f5c4a82adc7a1e9a171dbef2",
                       "FILTER_TLS", "update_dl_class_tls", "summaryCategoryLine",
                       "SummaryShortcut", "summaryFilterShortcuts", "failureCount",
                       "update_summary_dl_classes", "pendingBlock", "isBlocked", "MIN_SDK",
                       "SAME_VERSION", "update_install_blocked_btn", "update_pending_delete_hint",
                       "pendingChipFocusTag", "focusChipView", "update_summary_shortcut_a11y",
                       "extraDescriptions", "launchPendingInstall", "showInstallBlockedDialog",
                       "v1.0.0", "실기기 미검증", "releases/tag/v1.0.0", "v1.0.0"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        for needle in ("FILTER_TLS", "summaryFilterShortcuts", "pendingBlock",
                       "pendingChipFocusTag", "update_summary_shortcut_a11y"):
            self.assertIn(needle, pc_readme, needle)
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0142_lang_rows_have_six_languages(self):
        lang = self._read(os.path.join("src", "dev", "warage", "padremote", "Lang.java"))
        keys = ("update_dl_class_tls", "update_summary_dl_classes", "update_install_blocked_btn",
                "update_pending_delete_hint", "update_summary_shortcut_a11y")
        for key in keys:
            line = next((ln for ln in lang.splitlines() if ('row("%s"' % key) in ln), "")
            self.assertTrue(line, key)
            self.assertEqual(line.count('"'), 14, key)

    def test_v0142_source_contracts(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        uh = src("UpdateHistory.java")
        for needle in ('public static final String FILTER_TLS = "tls";',
                       "public static String summaryCategoryLine(List<Record> records)",
                       "public static final class SummaryShortcut",
                       "public static List<SummaryShortcut> summaryFilterShortcuts(",
                       "if (cls == FAIL_TLS) return FILTER_TLS;",
                       'if (FILTER_TLS.equals(c)) return Lang.t("update_next_tls");',
                       "String checkClasses = cleanLine(summaryCategoryLine(checks));",
                       'Lang.f("update_summary_dl_classes", dlClasses)'):
            self.assertIn(needle, uh, needle)
        dh = src("DownloadHistory.java")
        for needle in ('public static final String FILTER_TLS = "tls";',
                       "FILTER_SHA_ASSET, FILTER_SPACE, FILTER_TLS, FILTER_OTHER",
                       "public static int failureCount(List<Record> records)",
                       "public static String summaryCategoryLine(List<Record> records)",
                       "if (cls == UpdateHistory.FAIL_TLS) return FILTER_TLS;"):
            self.assertIn(needle, dh, needle)
        ic = src("InstallCheck.java")
        for needle in ('public static final String MIN_SDK = "minsdk";',
                       'public static final String SAME_VERSION = "same";',
                       "public static String pendingBlock(",
                       "public static boolean isBlocked(String block)"):
            self.assertIn(needle, ic, needle)
        self.assertNotIn("import android.", ic)
        main = src("MainActivity.java")
        for needle in ('private String pendingChipFocusTag = "";',
                       "private static void focusChipView(View chip) {",
                       "chip.requestRectangleOnScreen(r, false);",
                       "View chip = chipHost.findViewWithTag(chipFocusTag);",
                       'pendingChipFocusTag = "check-chip:" + next;',
                       'pendingChipFocusTag = "dl-chip:" + next;',
                       'chip.setTag("check-chip:" + f);',
                       'chip.setTag("dl-chip:" + f);',
                       "final String pendingBlock = installCompatibility(pending);",
                       "final boolean pendingBlocked = InstallCheck.isBlocked(pendingBlock);",
                       'Lang.t("update_install_blocked_btn")',
                       "blockedBtn.setEnabled(false);",
                       'Lang.t("update_pending_delete_hint")',
                       "return InstallCheck.pendingBlock(",
                       "UpdateHistory.summaryFilterShortcuts(",
                       'Lang.f("update_summary_shortcut_a11y", shortcutLabel)',
                       "extraBtn.setContentDescription(extraDescriptions[i]);",
                       "String status = InstallCheck.statusText(blocked);"):
            self.assertIn(needle, main, needle)
        self.assertNotIn("InstallCheck.titleText(reason)", main)
        au = src("AppUpdater.java")
        self.assertIn('USER_AGENT = "PadRemote/1.0.0"', au)
        rp = src("RemoteProtocol.java")
        self.assertIn('public static final String VERSION = "1.0.0";', rp)


class V0143ReleaseDocsTests(unittest.TestCase):
    """v1.0.0 release contracts: versions, docs, six-language Lang rows, source hooks."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v0143_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "1044812", "1044.81 KB",
                       "1.04 MB", "71fe2257b58f4e9fd86469d58d0731e04910145c9f9f096a4f393d4b5cd28e0a",
                       "241199", "241.20 KB",
                       "c6234b21cdf99869b5b9c8b428a8b76e74538c5c3f84c195472bd501dfa2e543",
                       "UpdateStorage", "spaceLine", "cleanButtonA11y", "cleanToast",
                       "staleUpdateLeftovers", "cleanStaleUpdateFiles", "update_storage_clean_btn",
                       "update_storage_title", "summaryCountsLine", "pendingBlockReasonText",
                       "installedStamp", "installedStateStale", "noteInstalledState",
                       "refreshInstalledState", "canUndo", "undoClearCheckHistory",
                       "normalizeFilter", "MAX_FILTER_CHARS",
                       "v1.0.0", "실기기 미검증", "releases/tag/v1.0.0", "v0.1.44"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        for needle in ("UpdateStorage", "summaryCountsLine", "installedStamp",
                       "refreshInstalledState", "pendingBlockReasonText"):
            self.assertIn(needle, pc_readme, needle)
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)

    def test_v0143_lang_rows_have_six_languages(self):
        lang = self._read(os.path.join("src", "dev", "warage", "padremote", "Lang.java"))
        keys = ("update_storage_title", "update_storage_pending", "update_storage_leftovers",
                "update_storage_none_left", "update_storage_clean_btn", "update_storage_clean_a11y",
                "update_storage_toast_none", "update_storage_toast_failed",
                "update_storage_toast_partial", "update_storage_toast_cleaned")
        for key in keys:
            line = next((ln for ln in lang.splitlines() if ('row("%s"' % key) in ln), "")
            self.assertTrue(line, key)
            self.assertEqual(line.count('"'), 14, key)

    def test_v0143_source_contracts(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")
        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()
        us = src("UpdateStorage.java")
        for needle in ("final class UpdateStorage",
                       "static List<Leftover> scan(File dir, String pendingFileName, long nowMs)",
                       "static CleanResult clean(File dir, String pendingFileName, long nowMs)",
                       "static String spaceLine(",
                       "static String cleanButtonA11y(int leftoverCount, long leftoverBytes)",
                       "static String cleanToast(int removedCount, long freedBytes, int failedCount)",
                       "LinkOption.NOFOLLOW_LINKS",
                       "AppUpdater.ORPHAN_PART_MAX_AGE_MS"):
            self.assertIn(needle, us, needle)
        self.assertNotIn("import android.", us)
        uh = src("UpdateHistory.java")
        for needle in ("public static String summaryCountsLine(List<Record> records)",
                       "String counts = cleanLine(summaryCountsLine(checks));",
                       "String counts = cleanLine(DownloadHistory.summaryCountsLine(downloads));",
                       "return parse(storedRaw).isEmpty();",
                       "if (v.isEmpty() || v.length() > MAX_FILTER_CHARS) return FILTER_ALL;"):
            self.assertIn(needle, uh, needle)
        dh = src("DownloadHistory.java")
        for needle in ("public static String summaryCountsLine(List<Record> records)",
                       "return parse(storedRaw).isEmpty();",
                       "if (v.isEmpty() || v.length() > MAX_FILTER_CHARS) return FILTER_ALL;"):
            self.assertIn(needle, dh, needle)
        ic = src("InstallCheck.java")
        for needle in ("public static String installedStamp(long versionCode, long lastUpdateTime)",
                       "public static boolean installedStateStale(String cachedStamp, String currentStamp) {"):
            self.assertIn(needle, ic, needle)
        self.assertNotIn("import android.", ic)
        uc = src("UpdateCenter.java")
        for needle in ("static List<UpdateStorage.Leftover> staleUpdateLeftovers(Context c, String pendingFileName)",
                       "static UpdateStorage.CleanResult cleanStaleUpdateFiles(Context c, String pendingFileName)",
                       "private static volatile String installedStateStamp = \"\";",
                       "static void noteInstalledState(long versionCode, long lastUpdateTime) {",
                       "static void refreshInstalledState(Context c) {",
                       "if (!InstallCheck.installedStateStale(installedStateStamp, stamp)) return;",
                       "if (!UpdateHistory.canUndo(stash, count, state(c).getString(KEY_CHECK_HISTORY, \"\"))) {",
                       "if (!DownloadHistory.canUndo(stash, count, state(c).getString(KEY_DOWNLOAD_HISTORY, \"\"))) {"):
            self.assertIn(needle, uc, needle)
        main = src("MainActivity.java")
        for needle in ("UpdateCenter.refreshInstalledState(this);",
                       "UpdateCenter.staleUpdateLeftovers(this, pending)",
                       "UpdateStorage.spaceLine(",
                       'Lang.t("update_storage_clean_btn")',
                       "private void cleanStaleUpdateFiles() {",
                       "private String pendingBlockReasonText(String block, String pendingName) {",
                       "final String popupBlock = popupPending.isEmpty() ? \"\" : installCompatibility(popupPending);",
                       'new Runnable[] {this::confirmDeletePendingApk}',
                       'Lang.f("update_dl_delete_a11y", popupPending)'):
            self.assertIn(needle, main, needle)
        au = src("AppUpdater.java")
        self.assertIn('USER_AGENT = "PadRemote/1.0.0"', au)
        rp = src("RemoteProtocol.java")
        self.assertIn('public static final String VERSION = "1.0.0";', rp)


class V100ManifestColourTests(unittest.TestCase):
    """v1.0.0 audit: the installed PWA's manifest splash / window colours are pure #FFFFFF / #000000."""

    def _manifest(self):
        with open(os.path.join(SERVER_DIR, "web", "manifest.webmanifest"), "r", encoding="utf-8") as f:
            return f.read()

    def test_manifest_uses_pure_white_and_black(self):
        raw = self._manifest()
        data = json.loads(raw)
        self.assertEqual(data["background_color"], "#FFFFFF")
        self.assertEqual(data["theme_color"], "#000000")
        self.assertNotIn("#F5F6F8", raw)
        self.assertNotIn("#0E1014", raw)
        self.assertEqual(data["display"], "standalone")
        self.assertEqual(data["start_url"], "/")
        self.assertEqual(len(data["icons"]), 3)

    def test_manifest_served_with_manifest_mime(self):
        # The server still serves the manifest with its manifest+json type; only the colours changed.
        self.assertEqual(server.MIME.get(".webmanifest"), "application/manifest+json; charset=utf-8")

    def test_index_theme_color_meta_stays_pure(self):
        with open(os.path.join(SERVER_DIR, "web", "index.html"), "r", encoding="utf-8") as f:
            html = f.read()
        self.assertIn('<meta name="theme-color" content="#FFFFFF" media="(prefers-color-scheme: light)">', html)
        self.assertIn('<meta name="theme-color" content="#000000" media="(prefers-color-scheme: dark)">', html)


class V100ReleaseDocsTests(unittest.TestCase):
    """v1.0.0 release contracts: versions, docs, source hooks for the final audit fixes."""

    def _read(self, rel):
        with open(os.path.join(os.path.dirname(SERVER_DIR), rel), "r", encoding="utf-8") as f:
            return f.read()

    def test_v100_versions_and_docs(self):
        self.assertEqual(core.VERSION, "1.0.0")
        sw = server_static("sw.js")
        self.assertIn('const CACHE = "padremote-v1.0.0";', sw)
        self.assertIn("v1.0.0: cache bumped for the server 1.0.0 build", sw)
        self.assertIn('var APP_VERSION = "1.0.0";', server_static("app.js"))
        manifest = self._read("AndroidManifest.xml")
        self.assertIn('android:versionCode="54"', manifest)
        self.assertIn('android:versionName="1.0.0"', manifest)
        self.assertEqual(manifest.count("<uses-permission "), 4)
        self.assertNotIn("android.permission.CAMERA", manifest)
        notes = self._read(os.path.join("docs", "releases", "v1.0.0.md"))
        for needle in ("PadRemote-1.0.0.apk", "versionCode 54", "1044812", "1044.81 KB", "1.04 MB",
                       "cfb6390b100e6374a8a0015a5a83851b213105fa71f61773f6397651dec229ae",
                       "241708", "241.71 KB",
                       "4b70b0ad580fdc4875c41445a0846974e2a3527a68533dc9adc98c3d3f81fb61",
                       "portDigits", "parsePairingLink", "NumberFormatException", "pairAt",
                       "StringIndexOutOfBoundsException", "manifest.webmanifest", "background_color",
                       "theme_color", "#F5F6F8", "#0E1014", "UpdateStorage", "canUndo",
                       "v1.0.0", "최종 안정화 릴리스", "실기기 미검증", "releases/tag/v1.0.0",
                       "이전 버전 맥락 (v0.1.43", "v0.1.44"):
            self.assertIn(needle, notes, needle)
        self.assertNotIn("MiB", notes)
        self.assertNotIn("KiB", notes)
        self.assertIn("## 변경점 (v1.0.0)", self._read("CHANGELOG.md"))
        pc_readme = self._read(os.path.join("pc-server", "README.md"))
        self.assertIn("## v1.0.0 additions", pc_readme)
        self.assertIn("PadRemote-1.0.0.apk", pc_readme)
        for needle in ("portDigits", "manifest.webmanifest", "#FFFFFF", "#000000"):
            self.assertIn(needle, pc_readme, needle)
        switch = ("[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | "
                  "[繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)")
        for doc in ("README.md", "docs/README.en.md", "docs/README.zh-CN.md", "docs/README.zh-TW.md", "docs/README.ja.md", "docs/README.th.md"):
            text = self._read(doc)
            self.assertIn("v1.0.0", text, doc)
            self.assertIn("PadRemote-1.0.0.apk", text, doc)
            self.assertIn("versionCode 54", text, doc)
            self.assertTrue(readme_switch_ok(text), doc)
            self.assertNotIn("PadRemote-0.1.43.apk", text, doc)
            self.assertNotIn("versionCode 53", text, doc)

    def test_v100_final_audit_source_hooks(self):
        root = os.path.join(os.path.dirname(SERVER_DIR), "src", "dev", "warage", "padremote")

        def src(name):
            with open(os.path.join(root, name), "r", encoding="utf-8") as f:
                return f.read()

        rl = src("RemoteLink.java")
        for needle in ("private static int portDigits(String digits) {",
                       "if (digits == null || digits.isEmpty() || digits.length() > 5 || !isDigits(digits)) return -1;",
                       "int p6 = portDigits(rest.substring(1));",
                       "int p4 = portDigits(s.substring(colon + 1));"):
            self.assertIn(needle, rl, needle)
        # the old unbounded parses in parsePairingLink are gone (portInHostInput keeps its own bounds)
        self.assertNotIn("Integer.parseInt(s.substring(colon + 1))", rl)
        self.assertNotIn("Integer.parseInt(rest.substring(1))\n          if (isValidPort(p)) port = p;", rl)
        tl = src("TextLimits.java")
        self.assertIn("if (s == null || i < 0 || i >= s.length() - 1) return false;", tl)
        self.assertNotIn("i + 1 >= s.length()", tl)
        rp = src("RemoteProtocol.java")
        self.assertIn('public static final String VERSION = "1.0.0";', rp)
        au = src("AppUpdater.java")
        self.assertIn('USER_AGENT = "PadRemote/1.0.0"', au)
        main = src("MainActivity.java")
        self.assertIn("PadRemote v1.0.0", main)

    def test_v100_python_core_unchanged_contracts(self):
        # The v1.0.0 release changes no server route: the token-protected API surface stays the same.
        self.assertEqual(core.VERSION, "1.0.0")
        self.assertEqual(core.API_VERSION, 1)
        self.assertEqual(core.DEFAULT_PORT, 8765)
        self.assertEqual(core.TOKEN_HEADER, "X-PadRemote-Token")
        self.assertEqual(core.MAX_BODY_BYTES, 1024 * 1024)
        self.assertEqual(core.PAIR_CODE_LEN, 6)
        self.assertIn("ping", core.CAPABILITIES)
        self.assertIn("pair_code", core.CAPABILITIES)
        self.assertTrue(core.token_matches("a" * 32, "a" * 32))
        self.assertFalse(core.token_matches("a" * 32, "b" * 32))
        self.assertTrue(core.is_pair_code("012345"))
        self.assertFalse(core.is_pair_code(12345))
        self.assertFalse(core.is_valid_open_url("file:///C:/Windows/calc.exe"))
        self.assertTrue(core.is_valid_open_url("https://example.com/"))
