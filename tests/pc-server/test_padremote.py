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
import unittest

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
        self.assertEqual(obj["version"], "0.0.1")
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


if __name__ == "__main__":
    unittest.main()
