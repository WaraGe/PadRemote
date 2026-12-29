#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""PadRemote PC companion server (Windows-first, Python standard library only).

Runs a tiny HTTP server on the local Wi-Fi that serves the iPhone PWA (this folder's ``web/``)
and a token-protected JSON API for the PadRemote Android app:

    python padremote_server.py [--port 8765] [--host 0.0.0.0] [--no-browser] [--no-qr]

The per-install pairing token is created once and kept in ``%APPDATA%\\PadRemote\\config.json``
(``~/.config/PadRemote/config.json`` on macOS/Linux). Every ``/api/*`` call needs the
``X-PadRemote-Token`` header; the token is compared in constant time, cross-site Origin /
Sec-Fetch-Site headers and non-LAN Host names (DNS rebinding) are refused with 403, and no
CORS headers are ever sent. v0.0.4 adds per-client failed-token rate limiting (HTTP 429 with
Retry-After after repeated wrong tokens), refuses chunked request bodies, bounds idle
keep-alive connections with a 30 s timeout, and supports IPv6 listen addresses (``--host ::``).
v0.1.16: the banner, /setup page, pairing QR and browser auto-open all read one AccessPlan —
a loopback-only bind (127.0.0.1 / ::1) says this PC only and hides the remote QR, a specified
--host address wins over the auto-detected LAN IP, and 0.0.0.0 / :: lists every adapter.
Bind to the LAN only — never forward the port on your router.
"""

import argparse
import html
import http.server
import ipaddress
import json
import os
import re
import select
import socket
import socketserver
import sys
import threading
import time
import urllib.parse
import webbrowser

HERE = os.path.dirname(os.path.abspath(__file__))
if HERE not in sys.path:
    sys.path.insert(0, HERE)

import padremote_core as core  # noqa: E402
import padremote_qr as qr  # noqa: E402
import padremote_win as win  # noqa: E402

WEB_DIR = os.path.join(HERE, "web")
STATIC_NAME = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]*$")
MIME = {
    ".html": "text/html; charset=utf-8",
    ".js": "text/javascript; charset=utf-8",
    ".css": "text/css; charset=utf-8",
    ".webmanifest": "application/manifest+json; charset=utf-8",
    ".json": "application/json; charset=utf-8",
    ".png": "image/png",
    ".svg": "image/svg+xml",
    ".ico": "image/x-icon",
    ".txt": "text/plain; charset=utf-8",
}
CSP = (
    "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; "
    "manifest-src 'self'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'"
)
SECURITY_HEADERS = {
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    "X-Frame-Options": "DENY",
}

# v0.0.4: an idle keep-alive connection used to hold its worker thread forever (HTTP/1.1 keeps
# the socket open after every reply). A 30 s socket timeout closes abandoned connections.
CONNECTION_TIMEOUT_S = 30
MAX_LOGGED_PATH = 160
# v0.1.3: when a connection is closed while the client already sent more bytes than this server
# read (a body it never consumes), at most this much is drained quietly so closing the socket
# does not answer with a TCP RST that can discard the reply the client has not read yet.
DRAIN_MAX_BYTES = 64 * 1024
DRAIN_TIMEOUT_S = 0.25
# v0.1.4: slowloris defense. A client dribbling one byte of the request line / headers every few
# seconds used to hold a worker thread forever (the 30 s socket timeout resets with every byte).
# The whole request (request line + headers + body) must arrive within this many seconds of its
# first byte. Idle keep-alive connections still use CONNECTION_TIMEOUT_S.
REQUEST_DEADLINE_S = 5.0
# v0.1.4: hard cap on concurrent connections (one worker thread each). A connection beyond the
# cap is answered "503 server_busy" on the accept thread and closed at once — no thread is
# spawned, so an accepted-connection flood cannot exhaust threads or memory.
MAX_CONCURRENT_CONNECTIONS = 64
BUSY_BODY = b'{"ok": false, "error": "server_busy"}'


def _header_values(headers, name):
    """Every value of header ``name`` (ASCII case-insensitive) as raw strings; [] when absent.

    Works for http.server's ``HTTPMessage`` (``get_all`` sees duplicate lines too) and for a
    plain dict used by unit tests. v0.1.3: duplicate / empty header lines are a classic request
    smuggling vector, so callers need to know *how many* lines were sent, not just the first.
    """
    if headers is None:
        return []
    out = []
    try:
        values = headers.get_all(name)
    except Exception:
        values = None
    if values is not None:
        return [("" if v is None else str(v)) for v in values]
    lname = name.lower()
    try:
        for key, val in headers.items():
            if str(key).lower() == lname:
                out.append("" if val is None else str(val))
    except Exception:
        pass
    return out


def _has_header(headers, name):
    """True when at least one header line named ``name`` exists, even with an empty value."""
    lname = name.lower()
    if _header_values(headers, name):
        return True
    try:
        for key in headers.keys():
            if str(key).lower() == lname:
                return True
    except Exception:
        pass
    return False


def console_write(text):
    """Writes ``text`` to stdout without ever raising UnicodeEncodeError (v0.0.6).

    The first-run banner and QR contain an em dash, an arrow and Korean words. On a console
    whose encoding cannot represent them (an English Windows cp1252 console with redirected
    stdout, a POSIX pipe with ASCII) plain print() raised UnicodeEncodeError right after the
    socket was bound and the server exited. Unencodable characters are replaced instead.
    """
    stream = sys.stdout
    try:
        stream.write(text)
    except UnicodeEncodeError:
        enc = getattr(stream, "encoding", None) or "utf-8"
        try:
            stream.write(text.encode(enc, "replace").decode(enc, "replace"))
        except Exception:
            stream.write(text.encode("ascii", "replace").decode("ascii"))
    except Exception:
        pass


def console_print(text=""):
    console_write(str(text) + "\n")
    try:
        sys.stdout.flush()
    except Exception:
        pass


def console_error_write(text):
    """Writes ``text`` to stderr without raising UnicodeEncodeError (v0.0.7).

    Error lines can quote what the user typed (``--host '우리집'``). On a cp1252 / ASCII
    stderr that print used to die with UnicodeEncodeError instead of showing the usage hint.
    """
    stream = sys.stderr
    try:
        stream.write(text)
    except UnicodeEncodeError:
        enc = getattr(stream, "encoding", None) or "utf-8"
        try:
            stream.write(text.encode(enc, "replace").decode(enc, "replace"))
        except Exception:
            stream.write(text.encode("ascii", "replace").decode("ascii"))
    except Exception:
        pass


def console_error_print(text=""):
    console_error_write(str(text) + "\n")
    try:
        sys.stderr.flush()
    except Exception:
        pass


def parse_port_arg(text):
    """Strict CLI / env port: plain ASCII digits, value 1..65535, else None (v0.0.7).

    ``int()`` (argparse ``type=int``) also accepted '+80', '8_765', ' 80' and full-width
    digits ('８０' == 80), silently binding a different port than the user typed. Only
    ASCII digits are accepted now.
    """
    # v0.1.8: strip HTTP OWS (space / tab) only — str.strip() also removes Unicode spaces
    # (U+00A0, U+3000, U+0085…), so "\u00a08765" used to pass as 8765.
    raw = "" if text is None else str(text).strip(" \t")
    if not raw or len(raw) > 5 or not (raw.isascii() and raw.isdigit()):
        return None
    port = int(raw, 10)
    return port if core.is_valid_port(port) else None


def sanitize_log_path(path):
    """Path as it may appear in the console log: control characters (ESC, CR, NUL…) removed.

    A request target can carry raw control bytes inside one request line; printing them
    verbatim would let a client rewrite the previous log line or inject terminal escapes.
    v0.1.5: U+2028 / U+2029 (Unicode line/paragraph separators) are line breaks too — they are
    replaced just like C0/C1 controls so a log line cannot be split into a forged extra line.
    """
    text = str(path or "")
    out = []
    for ch in text:
        code = ord(ch)
        if code < 0x20 or code == 0x7F or 0x80 <= code <= 0x9F or ch in ("\u2028", "\u2029"):
            out.append("?")
        else:
            out.append(ch)
    clean = "".join(out)
    if len(clean) > MAX_LOGGED_PATH:
        clean = clean[:MAX_LOGGED_PATH] + "…"
    return clean


def client_key(address):
    """Normalized client address used as the brute-force limiter key (v0.0.5: one key per peer).

    Delegates to :func:`padremote_core.normalize_client_address`, so IPv4-mapped IPv6 forms
    (``::ffff:127.0.0.1`` / ``::ffff:7f00:1``), expanded forms (``0:0:0:0:0:0:0:1``), zone ids
    and uppercase hex all collapse to the same key as the plain address.
    """
    return core.normalize_client_address(address)


def _busy_response():
    """The complete HTTP/1.1 503 reply sent to a connection over the concurrency cap (v0.1.4)."""
    head = (
        "HTTP/1.1 503 Service Unavailable\r\n"
        "Content-Type: application/json; charset=utf-8\r\n"
        "Content-Length: %d\r\n"
        "Retry-After: 1\r\n"
        "Cache-Control: no-store\r\n"
        "X-Content-Type-Options: nosniff\r\n"
        "Connection: close\r\n"
        "\r\n" % len(BUSY_BODY)
    )
    return head.encode("ascii") + BUSY_BODY


class _RequestDeadlineReader(object):
    """Buffered socket reader that enforces one absolute deadline per request (v0.1.4).

    Replaces the plain socket file StreamRequestHandler.setup() creates; implements the subset
    BaseHTTPRequestHandler uses (``readline(limit)``, ``read(n)``, ``read1(n)``). Until the
    first byte of a request arrives the socket keeps its idle timeout (30 s keep-alive). When
    the first byte arrives the request's whole clock (``deadline_s``) starts and every recv is
    armed with only the time left, so a slowloris client that dribbles a header byte every few
    seconds cannot stretch one request past the budget: the read raises TimeoutError and
    BaseHTTPRequestHandler closes the connection.
    """

    def __init__(self, conn, deadline_s, idle_timeout_s):
        self._conn = conn
        self._deadline_s = deadline_s
        self._idle_timeout_s = idle_timeout_s
        self._buf = bytearray()
        self._eof = False
        self._active = False
        self._deadline = None

    def begin_request(self):
        """Called before each request is read: the deadline starts at its first byte.

        v0.1.5: a pipelined request whose first bytes are already in the buffer has effectively
        received its first byte already (the previous request's read pulled them in together).
        Its clock therefore starts now, at request begin, instead of waiting for the next recv —
        otherwise a client could send one request plus a single byte of the next and hold the
        connection for the full 30 s idle timeout before the 5 s deadline even started.
        """
        self._deadline = None
        self._active = True
        if self._buf:
            now = time.monotonic()
            self._deadline = now + self._deadline_s
            try:
                self._conn.settimeout(max(0.001, self._deadline_s))
            except OSError:
                pass

    def end_request(self):
        """Called once a request was read/handled: idle timeout for the next keep-alive wait."""
        self._active = False
        self._deadline = None
        try:
            self._conn.settimeout(self._idle_timeout_s)
        except OSError:
            pass

    def close(self):
        try:
            self._conn.settimeout(self._idle_timeout_s)
        except OSError:
            pass

    def _recv_more(self):
        if self._eof:
            return False
        if self._active and self._deadline is not None:
            remaining = self._deadline - time.monotonic()
            if remaining <= 0:
                raise TimeoutError("request deadline exceeded")
            try:
                self._conn.settimeout(max(0.001, remaining))
            except OSError:
                raise TimeoutError("request deadline exceeded")
        try:
            chunk = self._conn.recv(65536)
        except TimeoutError:
            if self._active and self._deadline is not None and time.monotonic() >= self._deadline:
                raise TimeoutError("request deadline exceeded")
            raise
        except OSError:
            # v0.1.5: a peer that resets the connection (tab closed, Wi-Fi dropped) is an ordinary
            # disconnect, not a server fault. Treat it like EOF so the handler closes quietly
            # instead of letting socketserver print a traceback for every dropped phone.
            self._eof = True
            return False
        if not chunk:
            self._eof = True
            return False
        now = time.monotonic()
        if self._active:
            if self._deadline is None:
                self._deadline = now + self._deadline_s
            elif now > self._deadline:
                raise TimeoutError("request deadline exceeded")
        self._buf.extend(chunk)
        return True

    def readline(self, limit=-1):
        if limit is None:
            limit = -1
        while True:
            idx = self._buf.find(b"\n")
            if idx >= 0 and (limit < 0 or idx + 1 <= limit):
                line = bytes(self._buf[: idx + 1])
                del self._buf[: idx + 1]
                return line
            if limit > 0 and len(self._buf) >= limit:
                line = bytes(self._buf[:limit])
                del self._buf[:limit]
                return line
            if not self._recv_more():
                line = bytes(self._buf)
                self._buf.clear()
                return line

    def read(self, n=-1):
        if n is None or n < 0:
            while self._recv_more():
                pass
            data = bytes(self._buf)
            self._buf.clear()
            return data
        while len(self._buf) < n:
            if not self._recv_more():
                break
        data = bytes(self._buf[:n])
        del self._buf[:n]
        return data

    def read1(self, n=-1):
        if n is None or n < 0:
            n = 8192
        if not self._buf and not self._recv_more():
            return b""
        data = bytes(self._buf[:n])
        del self._buf[:n]
        return data


class PadRemoteServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True
    # Trackpad drags can arrive in short bursts after a stall: queue a few more than the 5 default.
    request_queue_size = 64

    def __init__(self, addr, handler, token, backend, web_dir, port, access, throttle=None):
        super().__init__(addr, handler)
        self.token = token
        self.backend = backend
        self.web_dir = web_dir
        self.port = port
        # v0.1.16: the single AccessPlan every address display reads (banner, /setup, QR,
        # browser auto-open). A plain host string is accepted for older callers.
        self.access = access if isinstance(access, core.AccessPlan) else core.plan_for_target(access)
        self.bind_host = self.access.bind_host
        # legacy attribute: the resolved LAN address (or the local address in loopback mode)
        self.lan_ip = self.access.remote_host or self.access.local_host
        self.started = time.time()
        # v0.0.4: per-client failed-token limiter (10 wrong tokens / 60 s → 429 + lockout).
        self.auth_throttle = throttle if throttle is not None else core.AuthThrottle()
        # v0.1.22: one-time 6-digit pairing codes (120 s · single use · 5 attempts), issued only
        # from this PC's /setup page and redeemed at POST /api/pair.
        self.pairing = core.PairingCodes()
        # v0.1.4: bounded concurrency (see process_request / shutdown_request below).
        self.max_connections = MAX_CONCURRENT_CONNECTIONS
        self._conn_lock = threading.Lock()
        self._active_connections = 0
        self.busy_rejections = 0

    def _reject_busy(self, request):
        """Non-blocking 503: write the busy reply without blocking the accept thread, then close.

        v0.1.7: the reply is written on a non-blocking socket first (the small reply fits the
        send buffer, so it normally completes at once); only if that could not send it all does
        it fall back to a 0.1 s blocking attempt. No thread is spawned and the accept loop is
        never held by a stalled client.
        """
        try:
            try:
                request.setblocking(False)
            except OSError:
                pass
            try:
                request.sendall(_busy_response())
            except OSError:
                try:
                    request.settimeout(0.1)
                    request.sendall(_busy_response())
                except OSError:
                    pass
        finally:
            try:
                request.shutdown(socket.SHUT_WR)
            except OSError:
                pass
            try:
                request.close()
            except OSError:
                pass

    def process_request(self, request, client_address):
        """Over the concurrent-connection cap: answer 503 at once instead of spawning a thread.

        v0.1.5: a slot taken here is released in exactly one place, {@link #shutdown_request}.
        When starting the worker thread raised (e.g. the OS refused a new thread),
        socketserver's _handle_request_noblock calls shutdown_request for the failed request, so
        decrementing here as well released someone else's slot and let the cap be exceeded by
        one. Now the exception simply propagates to that single release point.
        """
        cap = max(1, int(self.max_connections))
        with self._conn_lock:
            if self._active_connections >= cap:
                self.busy_rejections += 1
                over = True
            else:
                self._active_connections += 1
                over = False
        if over:
            self._reject_busy(request)
            return
        super().process_request(request, client_address)

    def shutdown_request(self, request):
        """Closes the connection and returns its slot (the only place the count goes down)."""
        try:
            super().shutdown_request(request)
        finally:
            with self._conn_lock:
                if self._active_connections > 0:
                    self._active_connections -= 1


class PadRemoteServerV6(PadRemoteServer):
    """IPv6 listener (``--host ::`` / ``--host ::1``): same handler, AF_INET6 socket."""

    address_family = socket.AF_INET6


def server_class_for(host):
    """PadRemoteServer (IPv4) or PadRemoteServerV6 when the bind host is an IPv6 literal."""
    return PadRemoteServerV6 if core.is_ipv6_host(host) else PadRemoteServer


def _strip_ows(value):
    """HTTP optional whitespace (SP / HTAB) only (v0.1.8).

    str.strip() removes every Unicode whitespace character, so a Host or Origin header with a
    trailing U+00A0 / U+0085 / U+3000 / vertical tab was silently trimmed and accepted. RFC 9110
    field values are only trimmed of SP and HTAB around the value.
    """
    return str(value if value is not None else "").strip(" \t")


def _ascii_lower(text):
    """Lower-case A-Z only (v0.1.8): str.lower() folds U+212A KELVIN SIGN to 'k', which could
    make a non-ASCII Host/Origin compare equal to an ASCII one."""
    return "".join(chr(ord(ch) + 32) if "A" <= ch <= "Z" else ch for ch in text)


def _valid_port_text(port):
    """Host/Origin port text: 1-5 ASCII digits with value 1..65535 (v0.1.8).

    Rejects non-ASCII digits ('８７６５' — str.isdigit() accepts them), fullwidth punctuation,
    signs, tabs and absurdly long digit runs ('99999999999999999999999').
    """
    if not (1 <= len(port) <= 5 and port.isascii() and port.isdigit()):
        return False
    return 1 <= int(port, 10) <= 65535


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "PadRemote/" + core.VERSION
    sys_version = ""
    timeout = CONNECTION_TIMEOUT_S

    def setup(self):
        """Wraps the connection reader with the whole-request deadline (v0.1.4, slowloris)."""
        super().setup()
        old = getattr(self, "rfile", None)
        idle = self.timeout if self.timeout is not None else CONNECTION_TIMEOUT_S
        self.rfile = _RequestDeadlineReader(self.connection, REQUEST_DEADLINE_S, idle)
        if old is not None:
            try:
                old.close()
            except Exception:
                pass

    def handle_one_request(self):
        # v0.1.4: the request deadline starts when its first byte arrives (idle keep-alive waits
        # keep the 30 s socket timeout). TimeoutError is caught by BaseHTTPRequestHandler, which
        # logs "Request timed out" and closes the connection.
        reader = getattr(self, "rfile", None)
        if isinstance(reader, _RequestDeadlineReader):
            reader.begin_request()
        try:
            super().handle_one_request()
        finally:
            if isinstance(reader, _RequestDeadlineReader):
                reader.end_request()

    # ---- logging: never write the query string (it can carry ?token= for the page URL) ----
    def log_message(self, fmt, *args):
        try:
            path = sanitize_log_path(urllib.parse.urlsplit(self.path).path)
            cmd = sanitize_log_path(getattr(self, "command", None) or "-")
            console_write("%s %s %s\n" % (time.strftime("%H:%M:%S"), cmd, path))
            sys.stdout.flush()
        except Exception:
            pass

    def log_request(self, code="-", size="-"):
        pass

    # ---- helpers ------------------------------------------------------------

    def _send(self, code, body=b"", content_type="application/json; charset=utf-8", extra=None, head=False):
        # v0.0.6: RFC 9110 — a HEAD response carries the same headers (including Content-Length)
        # but never a body. Every HEAD path (static, /setup, /api/*, 404/403/429...) goes through
        # here, so forcing the flag from self.command covers all of them.
        if not head and getattr(self, "command", None) == "HEAD":
            head = True
        if isinstance(body, str):
            try:
                body = body.encode("utf-8")
            except UnicodeEncodeError:
                # A lone surrogate (e.g. from a malformed clipboard block) must never crash the
                # response thread; replace it with U+FFFD so the reply is valid UTF-8.
                body = body.encode("utf-8", "replace")
        self.send_response(code)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        for key, value in SECURITY_HEADERS.items():
            self.send_header(key, value)
        if content_type.startswith("text/html"):
            self.send_header("Content-Security-Policy", CSP)
        if extra:
            for key, value in extra.items():
                self.send_header(key, value)
        if self.close_connection:
            self.send_header("Connection", "close")
        # Never emit Access-Control-Allow-Origin: the PWA is same-origin and no other web page
        # may read these responses.
        self.end_headers()
        if not head:
            try:
                self.wfile.write(body)
            except (BrokenPipeError, ConnectionResetError):
                pass

    def _json(self, code, obj, head=False):
        self._send(code, json.dumps(obj, ensure_ascii=False), head=head)

    def _is_loopback(self):
        # v0.0.3: ipaddress-based (handles ::1, 0:0:0:0:0:0:0:1, ::ffff:127.0.0.1, ::ffff:7f00:1,
        # 127.0.0.0/8 and zone ids) instead of a three-string comparison.
        host = self.client_address[0] if self.client_address else ""
        return core.is_loopback_address(host)

    def _is_setup_allowed(self):
        """v0.1.16: /setup is for this PC only — loopback peers and this PC's own addresses.

        A browser on the PC opening http://<LAN IP>:port/setup (--host <LAN IP> or 0.0.0.0)
        connects from the PC's own LAN address, not 127.0.0.1; any other device is refused.

        v0.1.17: the same CSRF / DNS-rebinding Host·Origin·Sec-Fetch-Site guard as /api/*
        applies here too. Without it, a DNS-rebinding page (its own domain pointed at 127.0.0.1)
        or a local reverse proxy / tunnel running on this PC connected from a loopback peer and
        could read the token printed on this page. A browser on this PC typing
        http://127.0.0.1:<port>/setup (or its own LAN IP) still passes.
        """
        if self._api_guard() is not None:
            return False
        host = self.client_address[0] if self.client_address else ""
        return _server_plan(self.server).is_same_pc(host)

    def _split(self):
        parts = urllib.parse.urlsplit(self.path)
        return parts.path, urllib.parse.parse_qs(parts.query)

    def _read_body(self):
        """Returns (data, error_code): error_code is None, 400 (bad Content-Length / chunked) or 413."""
        # v0.0.4: a chunked body has no Content-Length, so it used to be read as 0 bytes while the
        # chunk data stayed in the socket and was parsed as the NEXT request (keep-alive desync
        # / request smuggling). This server only accepts a plain Content-Length body.
        # v0.1.3: the header's *presence* is refused, not its truthiness. "Transfer-Encoding: "
        # with an empty value read as falsy and slipped past this check together with a
        # Content-Length, so the request was accepted with both framings present.
        if _has_header(self.headers, "Transfer-Encoding"):
            return b"", 400
        # v0.0.5: conflicting / duplicate Content-Length headers are a classic request-smuggling
        # vector (a proxy may pick the other value). Accept exactly one all-ASCII-digits header.
        lengths = []
        try:
            lengths = list(self.headers.get_all("Content-Length") or [])
        except Exception:
            lengths = []
        if len(lengths) > 1 or len(set(str(v).strip() for v in lengths)) > 1:
            return b"", 400
        raw = str(lengths[0]).strip() if lengths else str(self.headers.get("Content-Length", "0")).strip()
        if raw == "":
            length = 0
        else:
            if not (raw.isascii() and raw.isdigit()):
                return b"", 400
            # v0.0.6: compare magnitude by digit count before int(). A 31+ digit Content-Length
            # (or a 4,300+ digit one that Python's int() refuses outright) is a payload over
            # MAX_BODY_BYTES and must answer 413 payload_too_large, not 400 bad_request.
            digits = raw.lstrip("0") or "0"
            limit = str(core.MAX_BODY_BYTES)
            if len(digits) > len(limit) or (len(digits) == len(limit) and digits > limit):
                return b"", 413
            try:
                length = int(digits, 10)
            except ValueError:
                return b"", 400
        if length < 0:
            return b"", 400
        if length > core.MAX_BODY_BYTES:
            return b"", 413
        try:
            data = self.rfile.read(length) if length else b""
        except (TimeoutError, OSError):
            # A client that stalls mid-body (keep-alive socket timeout above) is answered 400
            # and disconnected instead of letting the timeout escape into a server traceback.
            return b"", 400
        if len(data) != length:
            return b"", 400
        return data, None

    # ---- v0.0.3 CSRF / DNS-rebinding guard for /api/* -----------------------------

    def _request_has_body(self):
        """True when the request carries a body we are not going to read (v0.1.1).

        Used on GET/HEAD/OPTIONS: those replies never consume a body, so a connection that
        still has one queued on it must not be kept alive (the leftover bytes would be parsed
        as the next request line on this keep-alive socket — request smuggling).

        v0.1.3: every Content-Length line is inspected, not only the first. A request with
        ``Content-Length: 0`` followed by ``Content-Length: N`` used to read as "no body"
        (the first line) and kept the connection alive, so the N bytes — a smuggled second
        request — were answered as the next request. Any Transfer-Encoding line (even an empty
        one), more than one Content-Length line, or a value other than 0 means "has a body".
        """
        try:
            if _has_header(self.headers, "Transfer-Encoding"):
                return True
            lengths = _header_values(self.headers, "Content-Length")
            if not lengths:
                return False
            if len(lengths) > 1:
                return True
            raw = lengths[0].strip()
            return raw not in ("", "0")
        except Exception:
            return True

    @staticmethod
    def _host_name(host_header):
        """Host header → hostname without its port (IPv6 brackets stripped), or "" if malformed."""
        h = _strip_ows(host_header)
        if h.startswith("["):
            end = h.find("]")
            if end <= 1:
                return ""
            rest = h[end + 1:]
            # v0.0.4: only "" or ":port" may follow the closing bracket ([::1]junk is refused).
            # v0.1.1: the port digits must be ASCII (str.isdigit() also accepts '８７６５').
            # v0.1.8: a port is 1-5 ASCII digits in 1..65535 (no fullwidth, no 0, no 20+ digits).
            if rest and not (rest.startswith(":") and _valid_port_text(rest[1:])):
                return ""
            return h[1:end]
        if h.count(":") == 1:
            name, port = h.split(":", 1)
            return name if _valid_port_text(port) else ""
        if ":" in h:
            return ""
        return h

    @staticmethod
    def _is_allowed_host_name(name):
        """IP literal, localhost, .local/.lan/.home.arpa, or a dotless LAN hostname.

        A dotted public domain is rejected: an evil page doing DNS rebinding would send its own
        domain as Host while resolving to this LAN address.
        """
        if not name:
            return False
        try:
            ipaddress.ip_address(name)
            return True
        except ValueError:
            pass
        # v0.1.8: ASCII-only host name. str.lower() folds the Kelvin sign to 'k' and
        # str.isalnum() accepts fullwidth / Unicode letters, and rstrip(".") removed any number
        # of trailing dots ("localhost.." passed as "localhost"). One trailing dot is the DNS
        # root form; everything else is judged on ASCII A-Z, a-z, 0-9 and '-'.
        n = _ascii_lower(name)
        if n.endswith("."):
            n = n[:-1]
        if not n or not all(("a" <= c <= "z") or ("0" <= c <= "9") or c in ".-" for c in n):
            return False
        if n.startswith(".") or ".." in n:
            return False  # empty DNS label ("pc..local" / ".local")
        if n == "localhost" or n.endswith(".local") or n.endswith(".lan") or n.endswith(".home.arpa"):
            return True
        return "." not in n and all(("a" <= c <= "z") or ("0" <= c <= "9") or c == "-" for c in n)

    def _api_guard(self):
        """Blocks cross-site browser requests and DNS-rebinding Host headers on /api/*.

        Returns None when the request may proceed, else (status, error). The pairing token is
        still required by core.dispatch after this check; no CORS headers are ever sent, so a
        random web page cannot read a response and cannot send the custom token header without
        a preflight (OPTIONS is answered 405).
        """
        host_values = _header_values(self.headers, "Host")
        if len(host_values) > 1:
            # v0.1.3: two Host lines let a proxy and this server disagree on the authority.
            return 403, "forbidden_host"
        host_header = _strip_ows(host_values[0] if host_values else "")
        if not self._is_allowed_host_name(self._host_name(host_header)):
            return 403, "forbidden_host"
        origin_values = _header_values(self.headers, "Origin")
        if len(origin_values) > 1:
            return 403, "forbidden_origin"
        origin = _strip_ows(origin_values[0] if origin_values else "")
        if origin:
            # v0.1.8: ASCII-only lower-casing and at most ONE trailing slash ("Origin: …//"
            # is not a valid origin and no longer equals "http://host").
            expected = "http://" + _ascii_lower(host_header)
            o = _ascii_lower(origin)
            if o.endswith("/"):
                o = o[:-1]
            if o != expected:
                return 403, "forbidden_origin"
        fetch_site = _ascii_lower(_strip_ows(self.headers.get("Sec-Fetch-Site")))
        if fetch_site == "cross-site":
            return 403, "forbidden_origin"
        return None

    # ---- static files -------------------------------------------------------

    def _serve_static(self, name, head=False):
        if name in ("", "/"):
            name = "index.html"
        name = name.lstrip("/")
        if not STATIC_NAME.match(name) or ".." in name:
            self._send(404, "not found", "text/plain; charset=utf-8")
            return
        full = os.path.realpath(os.path.join(self.server.web_dir, name))
        root = os.path.realpath(self.server.web_dir)
        if not (full == root or full.startswith(root + os.sep)) or not os.path.isfile(full):
            self._send(404, "not found", "text/plain; charset=utf-8")
            return
        ext = os.path.splitext(name)[1].lower()
        content_type = MIME.get(ext, "application/octet-stream")
        try:
            with open(full, "rb") as f:
                data = f.read()
        except OSError:
            self._send(500, "read error", "text/plain; charset=utf-8")
            return
        self._send(200, data, content_type, head=head)

    # ---- /setup (PC screen only) -------------------------------------------

    def _setup_html(self, issue_code=True):
        srv = self.server
        plan = _server_plan(srv)
        port = srv.port
        token = srv.token
        esc = html.escape

        remote_url = plan.remote_url(port, token)
        local_url = plan.local_url(port, token)
        pairing = remote_url or local_url
        host_hint = plan.remote_host or plan.local_host
        # v0.1.2: an IPv6 LAN address is bracketed in the pairing URL / Host value
        # (http://[fe80::1]:8765/?token=… — the old %s:port form was not a valid URL).
        host_for_url = core.format_host_for_url(host_hint)
        loopback_only = plan.loopback_only
        no_lan = plan.no_lan_address

        # v0.1.16: the QR is only rendered when a phone can actually reach the pairing URL.
        # v0.1.17: a very long host name / hand-written token can push the pairing URL past the
        # QR capacity (213 bytes, version 10-M). That used to raise ValueError and break the
        # whole /setup page with a 500 — show the URL and hide only the QR now.
        qr_block = ""
        if remote_url:
            try:
                qr_block = '<div class="setup-qr">%s</div>' % qr.qr_svg(pairing)
            except ValueError:
                qr_block = (
                    '<p class="setup-warn" id="qrTooLong">주소가 너무 길어 QR 코드를 만들지 '
                    "못했어요 — 위 PAIRING URL을 직접 입력하세요.</p>"
                )

        # v0.1.22: a phone that can reach this server also gets a short one-time 6-digit pairing
        # code (120 s, single use, 5 wrong attempts burn it). The GET of /setup issues a fresh
        # code; HEAD (and servers without a code store) keep the same layout with a placeholder
        # (same length, no state change) so Content-Length still matches the GET response.
        pair_block = ""
        pairing_codes = getattr(srv, "pairing", None)
        if remote_url and pairing_codes is not None:
            code = pairing_codes.issue() if issue_code else "000000"
            pair_block = """<section class="setup-pair" id="pairCodePanel">
    <p class="setup-label">6자리 페어링 코드 · 2분·1회용</p>
    <p class="setup-code" id="pairCode" aria-label="6자리 페어링 코드">%(code)s</p>
    <p class="setup-note">Android 앱 <b>연결 · 설정 → PC 연결</b>의 토큰 칸에 이 6자리 코드를 입력하고 <b>연결</b>을 누르면 자동으로 페어링돼요. iPhone Safari PWA의 PC 연결 카드에서도 같은 6자리 코드를 넣거나(QR 스캔을 지원하는 브라우저는 위 QR을 스캔) 페어링할 수 있어요. 평문 http:// LAN 주소에서는 브라우저가 카메라를 막으므로 PWA에서도 같은 6자리 코드를 입력해요. 2분이 지나거나 한 번 쓰면 만료되고, 5회 틀리면 새 코드가 필요해요.</p>
    <p class="setup-note" id="pairTimer" role="timer" aria-live="off">남은 시간 2:00</p>
    <button class="setup-copy" type="button" id="pairNew">새 6자리 코드 받기</button>
  </section>""" % {"code": esc(code)}

        backend_note = ""
        if srv.backend.platform_name != "windows":
            backend_note = (
                '<p class="setup-warn">This computer is not Windows, so mouse/keyboard/clipboard '
                "control is unavailable here (the HTTP API is running for development).</p>"
            )

        if loopback_only:
            subtitle = (
                "이 PC에서만 접속 가능합니다 — 루프백 주소에만 바인딩되어 있어 이 PC의 브라우저에서만 "
                "열 수 있어요."
            )
            url_label = "LOCAL URL (이 PC 전용)"
            copy_label = "로컬 URL 복사"
            usage_note = "이 PC의 브라우저에서 위 주소를 열면 리모컨 화면이 열려요."
            backend_note = (
                backend_note
                + '<p class="setup-warn" id="loopbackOnly">이 PC에서만 접속 가능 '
                "(loopback only: <code>%s</code>) — 원격 페어링 QR을 숨겼어요. "
                "휴대폰에서는 이 서버에 접속할 수 없습니다.</p>" % esc(plan.bind_host or plan.local_host)
            )
            help_block = (
                '<section class="setup-help" id="localOnlyHelp">'
                "<h2>휴대폰에서 접속하려면</h2><ol>"
                "<li>이 창에서 Ctrl+C로 서버를 멈춘 뒤 <code>python padremote_server.py --host 0.0.0.0</code>"
                " 또는 PC의 Wi-Fi IP 주소로 다시 실행하세요.</li>"
                "<li>PC와 휴대폰이 <b>같은 Wi-Fi</b>에 있을 때 그때 표시되는 주소와 QR을 사용하세요.</li>"
                "</ol></section>"
            )
        elif no_lan:
            subtitle = "LAN 주소를 찾지 못해 이 PC에서만 열 수 있어요."
            url_label = "LOCAL URL (LAN 주소 없음)"
            copy_label = "로컬 URL 복사"
            usage_note = "이 PC의 브라우저에서 위 주소를 열면 리모컨 화면이 열려요."
            backend_note = (
                backend_note
                + '<p class="setup-warn" id="noLanAddress">LAN IP를 찾지 못했어요 — 위 주소는 '
                "%s라서 휴대폰에서 열 수 없습니다. 원격 페어링 QR을 숨겼어요. PC를 휴대폰과 같은 "
                "Wi-Fi(공유기)에 연결한 뒤 서버를 다시 시작하세요.</p>"
                % esc(core.format_host_for_url(plan.local_host))
            )
            help_block = (
                '<section class="setup-help" id="noLanHelp">'
                "<h2>연결이 안 될 때 확인하세요</h2><ol>"
                "<li>PC와 휴대폰이 <b>같은 Wi-Fi</b>에 있어야 해요. 게스트 Wi-Fi·회사 Wi-Fi는 "
                "기기끼리 통신을 막는 경우가 많아요.</li>"
                "<li>Windows Defender 방화벽이 물으면 Python을 <b>개인 네트워크(Private)</b>에서 "
                "허용하세요. 관리자 PowerShell에서 "
                "<code>powershell -ExecutionPolicy Bypass -File setup-windows.ps1 -Firewall</code> 로 "
                "TCP %d 규칙을 추가할 수 있어요.</li>" % port
                + "<li>네트워크에 연결한 뒤 서버를 다시 시작하면 LAN 주소가 잡히고 QR·페어링 URL이 "
                "표시됩니다.</li></ol></section>"
            )
        else:
            subtitle = "iPhone·태블릿에서 아래 QR을 스캔하거나 주소를 입력하세요."
            url_label = "PAIRING URL"
            copy_label = "페어링 URL 복사"
            usage_note = (
                "Android 앱 <b>연결 · 설정 → PC 연결</b>에 주소(페어링 URL 통째로 가능)와 토큰을 입력하거나,\n"
                "      위 6자리 코드를 토큰 칸에 넣고 <b>연결</b>을 누르세요(2분·1회용).\n"
                "      iPhone은 Safari로 위 QR/URL을 열고 <b>공유 → 홈 화면에 추가</b>하면 앱처럼 열립니다."
            )
            if plan.mode == "specific":
                backend_note = (
                    backend_note
                    + '<p class="setup-warn" id="specifiedBind">지정한 주소 '
                    "(<code>%s</code>)로만 접속을 받아요 — QR과 페어링 URL도 이 주소를 사용합니다.</p>"
                    % esc(plan.bind_host)
                )
            help_block = """<section class="setup-help">
    <h2>연결이 안 될 때 확인하세요</h2>
    <ol>
      <li>PC와 휴대폰이 <b>같은 Wi-Fi</b>에 있어야 해요. 게스트 Wi-Fi·회사 Wi-Fi는 기기끼리 통신을 막는 경우가 많아요.</li>
      <li>Windows Defender 방화벽이 물으면 Python을 <b>개인 네트워크(Private)</b>에서 허용하세요. 묻지 않았다면 관리자 PowerShell에서
        <code>powershell -ExecutionPolicy Bypass -File setup-windows.ps1 -Firewall</code> 로 TCP %(port)d 규칙을 추가할 수 있어요.</li>
      <li>Android: <b>PadRemote-%(ver)s.apk</b>를 설치하고 <b>연결 · 설정 → PC 연결</b>의 IP 칸에 위 PAIRING URL을 통째로 붙여넣은 뒤 <b>연결</b>을 누르세요.</li>
      <li>iPhone: 위 QR을 Safari 카메라로 열고 <b>공유 → 홈 화면에 추가</b>. 열리지 않으면 Safari 주소창에 위 PAIRING URL을 직접 입력하세요.</li>
    </ol>
  </section>""" % {"port": port, "ver": esc(core.VERSION)}

        # v0.1.16: with several adapters (Wi-Fi, Ethernet, VPN, vEthernet) list every address
        # with its adapter name so the user can tell which one the phone should use.
        # v0.1.17: virtual/VPN adapters are marked so they are not mistaken for the home Wi-Fi.
        address_html = ""
        if not loopback_only and plan.addresses:
            rows = []
            for item in plan.addresses:
                url_txt = plan.url_for(item.ip, port, token)
                is_primary = item.ip == plan.remote_host
                adapter = esc(item.adapter) if item.adapter else "어댑터 이름 없음"
                role = "기본 주소 · 위 QR/페어링 URL" if is_primary else "다른 주소"
                if core.is_virtual_adapter(item.adapter):
                    role = role + " · 가상 어댑터"
                rows.append(
                    '<li><span class="setup-value">%s</span>'
                    '<span class="setup-addr-note">%s · %s</span></li>'
                    % (esc(url_txt), adapter, role)
                )
            address_html = (
                '<section class="setup-addresses">'
                '<p class="setup-label">이 PC의 네트워크 주소 (%d개)</p>'
                "<ul>%s</ul>"
                '<p class="setup-note">휴대폰과 같은 Wi-Fi에 연결된 어댑터의 주소를 쓰세요. '
                "여러 개가 보이면 위 PAIRING URL(기본 주소)부터 시도해 보세요.</p>"
                "</section>" % (len(plan.addresses), "".join(rows))
            )

        return """<!doctype html>
<html lang="ko"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>PadRemote PC server</title>
<link rel="stylesheet" href="/setup.css">
</head><body>
<main class="setup">
  <p class="setup-overline">PADREMOTE PC SERVER v%(ver)s</p>
  <h1>%(name)s</h1>
  <p class="setup-sub">%(subtitle)s</p>
  <section class="setup-card">
    %(qr_block)s
    <div class="setup-info">
      <p class="setup-label">%(url_label)s</p>
      <p class="setup-value" id="pairingUrl">%(pairing)s</p>
      <button class="setup-copy" type="button" data-copy="pairingUrl">%(copy_label)s</button>
      <p class="setup-label">HOST / PORT</p>
      <p class="setup-value" id="hostPort">%(host)s : %(port)d</p>
      <p class="setup-label">TOKEN</p>
      <p class="setup-value" id="pairingToken">%(token)s</p>
      <button class="setup-copy" type="button" data-copy="pairingToken">토큰 복사</button>
      <p class="setup-note">%(usage_note)s</p>
      <p><a class="setup-link" href="/?token=%(token)s">이 PC에서 리모컨 화면 열기</a></p>
    </div>
  </section>
  %(address_html)s
  %(pair_block)s
  %(backend_note)s
  %(help_block)s
  <p class="setup-warn">신뢰하는 집 Wi-Fi에서만 쓰세요. 공유기 포트 포워딩 등으로 인터넷에 열지 마세요.
  이 페이지는 이 PC에서만 열립니다.</p>
</main>
<script src="/setup.js"></script>
</body></html>""" % {
            "ver": esc(core.VERSION),
            "name": esc(srv.backend.name),
            "subtitle": esc(subtitle),
            "qr_block": qr_block,
            "url_label": esc(url_label),
            "pairing": esc(pairing),
            "copy_label": esc(copy_label),
            "host": esc(host_for_url),
            "port": port,
            "token": esc(token),
            "usage_note": usage_note,
            "address_html": address_html,
            "pair_block": pair_block,
            "backend_note": backend_note,
            "help_block": help_block,
        }

    # ---- dispatch -----------------------------------------------------------

    def do_GET(self):
        self._handle("GET")

    def do_HEAD(self):
        self._handle("HEAD")

    def do_POST(self):
        self._handle("POST")

    def do_OPTIONS(self):
        # v0.1.1: OPTIONS is refused with 405 and no CORS headers. Its body is never read, so a
        # request that carries one closes the connection instead of leaving the body on the
        # keep-alive socket to be parsed as the next request.
        if self._request_has_body():
            self.close_connection = True
        self._send(405, json.dumps({"ok": False, "error": "method_not_allowed"}))

    def finish(self):
        """Runs once when the connection is closing (v0.1.3).

        A reply that never consumed the request body (GET/HEAD/OPTIONS with a body, POST to a
        non-API path, 400/413 body errors) closes the socket with those bytes still queued. The
        kernel answers such a close with a TCP RST, which can throw away the reply the client
        has not read yet; a bounded drain of the pending bytes avoids that and guarantees the
        leftover can never sit on a socket that is reused.
        """
        try:
            if self.close_connection:
                self._drain_leftover()
        finally:
            super().finish()

    def _drain_leftover(self):
        """Discards at most DRAIN_MAX_BYTES of left-over bytes within ONE 0.25 s deadline (v0.1.7).

        The old loop only set a per-recv 0.25 s timeout, so a client dribbling bytes could stretch
        the drain to (64 KiB / 8 KiB) × 0.25 s. The whole drain now shares a single
        DRAIN_TIMEOUT_S deadline: each read is armed with only the time left and the loop stops
        at the deadline. An idle socket (nothing pending) is detected with a zero select and does
        not wait.
        """
        try:
            conn = getattr(self, "connection", None)
            if conn is None:
                return
            reader = getattr(self, "rfile", None)
            buffered = getattr(reader, "_buf", None)
            if not buffered:
                try:
                    readable, _, _ = select.select([conn], [], [], 0)
                except (OSError, ValueError):
                    return
                if not readable:
                    return  # nothing left on the wire: a normal close, no delay
            deadline = time.monotonic() + DRAIN_TIMEOUT_S
            remaining = DRAIN_MAX_BYTES
            while remaining > 0:
                left = deadline - time.monotonic()
                if left <= 0:
                    break
                try:
                    conn.settimeout(max(0.001, left))
                except OSError:
                    break
                try:
                    chunk = reader.read1(min(8192, remaining))
                except Exception:
                    break
                if not chunk:
                    break
                remaining -= len(chunk)
        except Exception:
            pass

    def _api_respond(self, method, path, body=None, head=False):
        """Guards, throttles and dispatches one /api/* request (v0.0.4 adds the 429 gate;

        v0.0.6 reserves the attempt slot atomically with AuthThrottle.begin()/finish() so a burst
        of concurrent wrong-token requests cannot all pass the gate before the lockout lands).
        """
        denied = self._api_guard()
        if denied is not None:
            self._json(denied[0], {"ok": False, "error": denied[1]}, head=head)
            return
        throttle = self.server.auth_throttle
        who = client_key(self.client_address[0] if self.client_address else "")
        retry = throttle.begin(who)
        if retry > 0:
            # Brute-force gate: neither the token nor any backend action is reached while a
            # client is locked out after repeated wrong tokens.
            self._send(
                429,
                json.dumps({"ok": False, "error": "too_many_attempts"}),
                extra={"Retry-After": str(max(1, int(retry + 0.999)))},
                head=head,
            )
            return
        try:
            code, obj = core.dispatch(
                self.server.backend,
                method,
                path,
                self.headers,
                body,
                self.server.token,
                pairing=getattr(self.server, "pairing", None),
            )
        except Exception:
            # An unexpected error is neither a wrong token nor a success: free the slot only.
            throttle.cancel(who)
            raise
        # v0.1.22: a refused 6-digit pairing attempt (/api/pair → 403) is a failed auth as well,
        # so the 10-failures / 60 s lockout also stops code guessing across re-issued codes.
        failed_auth = code == 401 or (path == "/api/pair" and code == 403)
        throttle.finish(who, failed_auth)
        self._json(code, obj, head=head)

    def _handle(self, method):
        path, _query = self._split()
        head = method == "HEAD"
        if method == "GET" or head:
            # v0.1.1: GET/HEAD never read a body; a request that sent one closes the connection
            # after this reply so its leftover bytes cannot pose as the next request.
            if self._request_has_body():
                self.close_connection = True
            if path == "/setup" or path == "/setup.html":
                if not self._is_setup_allowed():
                    self._send(403, "loopback only", "text/plain; charset=utf-8", head=head)
                    return
                # A GET issues a fresh 6-digit pairing code; HEAD does not change state.
                self._send(200, self._setup_html(issue_code=not head), "text/html; charset=utf-8", head=head)
                return
            if path == "/setup.css":
                self._serve_static("setup.css", head=head)
                return
            if path.startswith("/api/"):
                self._api_respond("GET", path, head=head)
                return
            self._serve_static(path, head=head)
            return
        if method == "POST":
            path_only = path
            if not path_only.startswith("/api/"):
                # v0.1.1: this 404 does not read the POST body, so the connection cannot be
                # reused — otherwise the unread body becomes the "next request" on the
                # keep-alive socket (request smuggling). _send adds Connection: close.
                self.close_connection = True
                self._send(404, json.dumps({"ok": False, "error": "not_found"}))
                return
            body, error = self._read_body()
            if error is not None:
                # The body was not (fully) read: do not reuse this connection.
                self.close_connection = True
                self._json(
                    error,
                    {"ok": False, "error": "payload_too_large" if error == 413 else "bad_request"},
                )
                return
            self._api_respond("POST", path_only, body)
            return
        self._send(405, json.dumps({"ok": False, "error": "method_not_allowed"}))


def pairing_url(ip, port, token):
    return "http://%s:%d/?token=%s" % (core.format_host_for_url(ip), port, token)


def _server_plan(srv):
    """The AccessPlan for a running server (v0.1.16). Falls back to its legacy lan_ip."""
    plan = getattr(srv, "access", None)
    if isinstance(plan, core.AccessPlan):
        return plan
    return core.plan_for_target(getattr(srv, "lan_ip", None) or "127.0.0.1")


def print_banner(target, port, token, backend, show_qr=True):
    """Console banner built from the same AccessPlan as /setup, the QR and browser open.

    ``target`` may be an AccessPlan (main passes srv.access) or a host string (a loopback
    string becomes a loopback-only plan; anything else is a specified-address plan).
    """
    plan = target if isinstance(target, core.AccessPlan) else core.plan_for_target(target)
    remote_url = plan.remote_url(port, token)
    local_url = plan.local_url(port, token)
    qr_allowed = plan.remote_available

    lines = ["", "  PadRemote PC server v%s" % core.VERSION, "  PC name : %s" % backend.name]

    if plan.loopback_only:
        # v0.1.16: honest loopback banner. No LAN-access wording, no LAN IP, no phone QR.
        host_for_url = core.format_host_for_url(plan.local_host)
        lines += [
            "  Listening: http://%s:%d  (이 PC에서만 접속 가능 · loopback only)" % (host_for_url, port),
            "",
            "  이 PC에서만 접속 가능 — bound to loopback %s only; a phone cannot reach this server."
            % (plan.bind_host or plan.local_host),
            "  Remote pairing QR is hidden (no LAN address is advertised).",
            "  Local URL (open on this PC's browser only):",
            "    %s" % local_url,
            "  Host / Port / Token:",
            "    %s  /  %d  /  %s" % (host_for_url, port, token),
            "",
            "  To let a phone connect, stop this server and restart with  --host 0.0.0.0",
            "  (all interfaces) or  --host <this PC's Wi-Fi IP>.",
            "",
            "  This PC's setup page: %s" % plan.setup_url(port),
            "",
        ]
        console_print("\n".join(lines))
        if show_qr:
            console_print("  Remote pairing QR hidden — 이 PC에서만 접속 가능 (loopback only).\n")
        console_print("\n  Keep this window open while using PadRemote. Press Ctrl+C to stop.\n")
        return

    host_for_url = core.format_host_for_url(plan.remote_host or plan.local_host)
    extra = []
    if plan.no_lan_address:
        lines.append(
            "  Listening: http://%s:%d  (no LAN address found — this PC only)" % (host_for_url, port)
        )
        extra = [
            "",
            "  WARNING: no LAN (Wi-Fi/Ethernet) address was found — the Pairing URL above is %s,"
            % core.format_host_for_url(plan.local_host),
            "  which the phone cannot open. Connect this PC to the same Wi-Fi as the phone and restart.",
            "  Remote pairing QR is hidden.",
        ]
    else:
        lines.append(
            "  Listening: http://%s:%d  (LAN only — trusted Wi-Fi, never port-forward)" % (host_for_url, port)
        )
        if plan.mode == "specific":
            lines.append(
                "  Bind     : %s (specified address — QR and Pairing URL use this address)" % plan.bind_host
            )
        elif plan.mode == "any":
            lines.append(
                "  Bind     : %s (all interfaces — route-preferred adapter address shown below)"
                % plan.bind_host
            )
    lines.append("")
    lines.append(
        "  Pairing URL (open on iPhone Safari, or type host/port/token in the Android app):"
        if remote_url
        else "  Local URL (this PC only — a phone cannot open it):"
    )
    lines.append("    %s" % (remote_url or local_url))
    lines.append("  Host / Port / Token:")
    lines.append("    %s  /  %d  /  %s" % (host_for_url, port, token))
    if plan.addresses:
        lines.append("  Network addresses (pick the adapter connected to the same Wi-Fi as the phone):")
        for item in plan.addresses:
            mark = "  <- QR / Pairing URL" if item.ip == plan.remote_host else ""
            adapter = item.adapter or "unknown adapter"
            if core.is_virtual_adapter(item.adapter):
                adapter = adapter + " (virtual adapter)"
            lines.append("    %s  — %s%s" % (core.format_host_for_url(item.ip), adapter, mark))
    lines.extend(extra)
    lines += [
        "",
        "  First-run check (v0.0.6):",
        "    1. If Windows Firewall asks, allow Python on Private networks (home Wi-Fi).",
        "       If the phone cannot connect, allow TCP %d in Windows Defender Firewall for Private." % port,
        "       (or run  powershell -ExecutionPolicy Bypass -File setup-windows.ps1 -Firewall  as admin).",
        "    2. This PC's setup page: %s  (QR, 6-digit pairing code, token and this URL again)" % plan.setup_url(port),
        "    3. Phone and PC must be on the same Wi-Fi; guest Wi-Fi often blocks device-to-device traffic.",
        "    4. Android app: 연결 · 설정 → PC 연결 (paste the Pairing URL, or enter the 6-digit code",
        "       from the setup page — valid 2 min, single use) / iPhone: scan the QR",
        "       or open the Pairing URL in Safari, then 공유 → 홈 화면에 추가.",
        "",
    ]
    console_print("\n".join(lines))
    if show_qr and qr_allowed:
        try:
            # v0.1.17: build the QR first so a too-long URL does not print a dangling
            # "Scan to pair" header with nothing under it.
            block = qr.qr_console(remote_url, border=2)
            console_print("  Scan to pair (iPhone camera / QR scanner):\n")
            console_print(block)
        except Exception:
            console_print(
                "  Pairing URL is too long for a QR code — type the Pairing URL above manually.\n"
            )
    elif show_qr and not qr_allowed:
        console_print("  Remote pairing QR hidden — no reachable LAN address (this PC only).\n")
    console_print("\n  Keep this window open while using PadRemote. Press Ctrl+C to stop.\n")


def resolve_for_bind(host):
    """Builds the AccessPlan for a --host value using this PC's adapters (v0.1.16).

    Loopback binds skip adapter enumeration entirely. Any/specific binds collect every LAN
    address with its adapter name and prefer the route-selected IPv4 address.
    """
    if core.classify_bind_host(host) == "loopback":
        return core.resolve_access(host)
    addresses = []
    primary = None
    try:
        addresses = win.lan_addresses()
    except Exception:
        addresses = []
    try:
        primary = win.local_ip()
    except Exception:
        primary = None
    return core.resolve_access(host, addresses=addresses, primary_ip=primary)


def make_server(host, port, token, backend=None, web_dir=WEB_DIR):
    if backend is None:
        backend = win.make_backend()
    plan = resolve_for_bind(host)
    # v0.1.21 audit: --host accepts bracketed IPv6 such as "[::1]" (is_valid_bind_host strips
    # the brackets), but socket.getaddrinfo("[::1]", …) fails with "Name or service not known".
    # Bind the canonical host (brackets stripped, IPv6 compressed) that the AccessPlan already
    # advertises — resolve_for_bind still receives the raw value so a host name is kept as typed.
    bind_host = core.canonical_bind_host(host)
    cls = server_class_for(bind_host)
    srv = cls((bind_host, port), Handler, token, backend, web_dir, port, plan)
    return srv


def _env_port():
    """PADREMOTE_PORT default: strict ASCII digits 1..65535, else DEFAULT_PORT (v0.0.7)."""
    port = parse_port_arg(os.environ.get("PADREMOTE_PORT") or "")
    return port if port is not None else core.DEFAULT_PORT


# v0.1.20: explicit guidance for a rejected --token override (see core.token_problem).
TOKEN_ERROR_TEXT = {
    "empty": "--token is empty: %(token)r. Pass the 32-character pairing token, or omit --token to use the saved one.",
    "short_code": "Short numeric pairing codes are not accepted as --token (%(token)r): a 6-digit code is issued on the PC /setup page and exchanged at POST /api/pair. Use the 32-character pairing token from the PC server screen / config.json, or omit --token.",
    "too_short": "Pairing token is too short: %(token)r (use 16-128 characters; generated tokens are 32 hex characters).",
    "too_long": "Pairing token is too long (max 128 characters).",
    "chars": "Pairing token may only use letters, digits and - _ . ~ (no spaces or symbols).",
}


def main(argv=None):
    parser = argparse.ArgumentParser(description="PadRemote PC companion server")
    # v0.0.7: keep the raw text so parse_port_arg can reject '+80', '8_765' and unicode digits
    # (type=int accepted all of those) while still returning exit code 2 for a bad value.
    parser.add_argument("--port", default=str(_env_port()))
    parser.add_argument("--host", default=os.environ.get("PADREMOTE_HOST", "0.0.0.0"))
    parser.add_argument("--token", default=None, help="override the saved per-install token (development only)")
    parser.add_argument("--config", default=core.default_config_path(), help="token config file path")
    parser.add_argument("--no-browser", action="store_true", help="do not open the setup page")
    parser.add_argument("--no-qr", action="store_true", help="do not print the QR in the console")
    parser.add_argument("--version", action="store_true")
    args = parser.parse_args(argv)
    if args.version:
        print(core.VERSION)
        return 0
    port = parse_port_arg(args.port)
    if port is None:
        console_error_print("Invalid port: %s (expected 1-65535)" % args.port)
        return 2
    args.port = port
    if args.token is not None:
        # v0.1.20: validate the development-only --token override with the same rule as the saved
        # token (16..128 URL/header-safe characters). A short numeric code such as a 6-digit
        # pairing code is named explicitly — a short-code pairing exchange is not part of the
        # protocol yet. The token is text only: "012345" keeps its leading zero.
        problem = core.token_problem(args.token)
        if problem:
            console_error_print(TOKEN_ERROR_TEXT[problem] % {"token": args.token})
            return 2
    if not core.is_valid_bind_host(args.host):
        console_error_print(
            "Invalid --host value: %r (use an IP such as 0.0.0.0 / :: or a host name, without :port)"
            % args.host
        )
        return 2
    try:
        token = (args.token or "").strip() or core.load_or_create_token(args.config)
    except OSError as exc:
        # v0.1.2: an unwritable token folder is reported instead of ending in a traceback.
        console_error_print("Could not save the pairing token to %s: %s" % (args.config, exc))
        console_error_print("Make sure that folder is writable, or pass --config with a writable path.")
        return 1
    backend = win.make_backend()
    try:
        srv = make_server(args.host, args.port, token, backend)
    except OSError as exc:
        console_error_print("Could not start the server on %s port %d: %s" % (args.host, args.port, exc))
        console_error_print("Is another PadRemote server already running, or is the port in use?")
        return 1
    plan = srv.access
    print_banner(plan, args.port, token, backend, show_qr=not args.no_qr)
    if not args.no_browser:
        setup_url = plan.setup_url(args.port)
        threading.Thread(
            target=lambda: (time.sleep(0.6), webbrowser.open(setup_url)),
            daemon=True,
        ).start()
    try:
        srv.serve_forever(poll_interval=0.3)
    except KeyboardInterrupt:
        print("\nStopping PadRemote server.")
    finally:
        srv.server_close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
