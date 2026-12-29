# SPDX-License-Identifier: GPL-3.0-only
"""PadRemote PC companion server — protocol, auth and validation core (no Win32 imports).

This module is what the unit tests drive directly: constant-time token check, JSON API dispatch,
URL scheme whitelist, destructive-power confirmation rule, clipboard command validation and the
per-install token file. The actual Windows mouse/keyboard/clipboard calls live in
``padremote_win.WindowsBackend``; the tests use a recording fake backend.
"""

import hmac
import ipaddress
import json
import math
import os
import secrets
import sys
import threading
import time
import unicodedata
import urllib.parse

VERSION = "0.1.22"
# v0.0.6: wire API level reported by GET /api/ping and GET /api/status. An older PC server
# (0.0.5 and earlier) answers /api/ping with 405 and has no serverVersion/capabilities fields,
# so the Android app and the PWA can tell the user to update the PC server.
API_VERSION = 1
DEFAULT_PORT = 8765
TOKEN_HEADER = "X-PadRemote-Token"
MAX_BODY_BYTES = 1024 * 1024
MAX_TEXT_CHARS = 200000
MAX_URL_CHARS = 4096
# v0.1.3: config.json is a tiny JSON object; anything larger is corrupt and re-issued without
# being loaded into memory. Tokens are 32 hex characters (a hand-written one may use the
# unreserved URL set up to 128 characters).
MAX_CONFIG_BYTES = 65536
MAX_TOKEN_CHARS = 128

KEY_ACTIONS = {
    "enter", "esc", "backspace", "delete", "tab", "space",
    "win", "alt_tab", "ctrl_c", "ctrl_v", "ctrl_a", "ctrl_z", "ctrl_s",
    "arrow_up", "arrow_down", "arrow_left", "arrow_right",
    "show_desktop", "copy", "paste",
    # v0.0.2 quick PC shortcuts for movie / webtoon watching
    "f11", "ctrl_w", "ctrl_shift_t", "alt_f4",
    # v0.0.3 playback presets: M toggles mute in YouTube/Netflix (Space + arrows were already here)
    "m",
    # v0.0.4: releases Ctrl/Shift/Alt/Win on the PC (clears a modifier left down by a failed combo)
    "release_modifiers",
}
MEDIA_ACTIONS = {"play_pause", "next", "prev", "stop", "mute", "vol_up", "vol_down"}
POWER_ACTIONS = {"lock", "screen_off", "sleep", "restart", "shutdown"}
DESTRUCTIVE_POWER = {"restart", "shutdown"}
FEATURES = [
    "mouse", "keyboard", "media", "volume", "clipboard", "openurl", "power", "zoom",
    "shortcuts", "combos", "release_modifiers", "pair_code",
]
# v0.0.6 capability flags for GET /api/ping (and /api/status). The Android client requires
# "ping" + serverVersion >= 0.0.6; a 0.0.5 server has neither.
CAPABILITIES = [
    "ping", "server_version", "status", "mouse", "keyboard", "media", "volume", "clipboard",
    "openurl", "power", "zoom", "shortcuts", "combos", "release_modifiers", "backup_v1",
    "pair_code",
]
# A capability that an older Android/PWA client can require before offering a feature.
REQUIRED_CAPABILITY_PING = "ping"
MAX_ZOOM_STEPS = 10

# ---- v0.0.4 modifier combos (Remote Mouse "Shortcut Bar" benchmark) -------------------------
# A combo is one self-contained request: the PC presses every modifier, taps the key and
# releases everything again, so the phone never leaves a key held down between requests. The
# action name is "combo:<mod>+<mod>+<key>", e.g. "combo:ctrl+shift+t" or "combo:alt+left".
COMBO_MODIFIERS = ("ctrl", "shift", "alt", "win")
COMBO_KEYS = {
    **{chr(c): chr(c) for c in range(ord("a"), ord("z") + 1)},
    **{str(d): str(d) for d in range(10)},
    "tab": "tab", "enter": "enter", "esc": "esc", "backspace": "backspace", "delete": "delete",
    "space": "space", "left": "left", "right": "right", "up": "up", "down": "down",
    "home": "home", "end": "end", "pageup": "pageup", "pagedown": "pagedown",
    "f4": "f4", "f5": "f5", "f11": "f11", "f12": "f12",
}
MAX_COMBO_LEN = 48


class BackendUnavailable(RuntimeError):
    """Raised by a backend that cannot perform an action (e.g. non-Windows development host)."""


class BackendError(RuntimeError):
    """Raised when a Win32 call failed."""


def combo_action(modifiers, key):
    """Canonical combo action name for modifiers + a base key, or None when invalid.

    ``modifiers`` is an iterable of ``ctrl``/``shift``/``alt``/``win`` (any order, duplicates
    ignored); ``key`` is one of :data:`COMBO_KEYS`. At least one modifier is required, so a
    plain key press can never be smuggled through the combo path.
    """
    if not isinstance(modifiers, str):
        return None
    mods = [m.strip().lower() for m in modifiers.replace("+", " ").split() if m.strip()]
    ordered = []
    for name in COMBO_MODIFIERS:
        if name in mods:
            ordered.append(name)
    if not ordered or any(m not in COMBO_MODIFIERS for m in mods):
        return None
    k = str(key).lower() if isinstance(key, str) else ""
    if k not in COMBO_KEYS:
        return None
    action = "combo:" + "+".join(ordered) + "+" + k
    return action if len(action) <= MAX_COMBO_LEN else None


def parse_combo_action(action):
    """Validated key names for a combo action (e.g. ["control", "shift", "t"]), or None.

    Mirrors :func:`combo_action`: lowercase only, unique modifiers from :data:`COMBO_MODIFIERS`,
    one trailing key from :data:`COMBO_KEYS`, no empty parts and nothing before/after.
    """
    if not isinstance(action, str) or len(action) > MAX_COMBO_LEN or not action.startswith("combo:"):
        return None
    parts = action[6:].split("+")
    if len(parts) < 2 or len(parts) > len(COMBO_MODIFIERS) + 1:
        return None
    mods, key = parts[:-1], parts[-1]
    if len(set(mods)) != len(mods):
        return None
    if any(m not in COMBO_MODIFIERS for m in mods):
        return None
    if key not in COMBO_KEYS:
        return None
    names = ["control" if m == "ctrl" else m for m in mods]
    names.append(COMBO_KEYS[key])
    return names


def is_valid_combo_action(action):
    return parse_combo_action(action) is not None


def token_matches(expected, provided):
    """Constant-time token comparison (bytes or str). Empty/None/other types never match."""
    if not expected or provided is None:
        return False
    if isinstance(expected, str):
        expected = expected.encode("utf-8")
    if isinstance(provided, str):
        provided = provided.encode("utf-8")
    if not isinstance(expected, (bytes, bytearray)) or not isinstance(provided, (bytes, bytearray)):
        return False
    return hmac.compare_digest(bytes(expected), bytes(provided))


def is_loopback_address(host):
    """True only for a real loopback peer address (IPv4 127.0.0.0/8, IPv6 ::1, IPv4-mapped).

    Handles every textual form a dual-stack listener can report, e.g. ``::1``,
    ``0:0:0:0:0:0:0:1``, ``::ffff:127.0.0.1`` and ``::ffff:7f00:1``; zone ids are stripped and
    brackets, upper-case hex and surrounding whitespace are tolerated (v0.1.17).
    """
    if not host:
        return False
    text = _strip_host_brackets(host).strip()
    if "%" in text:
        text = text.split("%", 1)[0]
    try:
        ip = ipaddress.ip_address(text)
    except ValueError:
        return False
    if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped is not None:
        ip = ip.ipv4_mapped
    return ip.is_loopback


def is_valid_port(port):
    return isinstance(port, int) and 1 <= port <= 65535


def _strip_host_brackets(host):
    h = (host or "").strip()
    if h.startswith("[") and h.endswith("]"):
        return h[1:-1]
    return h


def is_ipv6_host(host):
    """True when ``host`` is an IPv6 literal (brackets and a zone id are allowed)."""
    h = _strip_host_brackets(host)
    if "%" in h:
        h = h.split("%", 1)[0]
    try:
        return isinstance(ipaddress.ip_address(h), ipaddress.IPv6Address)
    except ValueError:
        return False


def format_host_for_url(host):
    """Host as it must appear in a URL: IPv6 literals get [brackets] (``::1`` → ``[::1]``)."""
    h = (host or "").strip()
    if h.startswith("[") and h.endswith("]"):
        return h
    return "[" + h + "]" if is_ipv6_host(h) else h


def _valid_zone_id(zone):
    """True for an RFC 4007 / 6874 IPv6 zone id suffix (``12``, ``eth0``, ``Wi-Fi`` …) (v0.1.17).

    The zone is copied into URLs, QR payloads and the banner, so it must stay a bare interface
    name/index: 1..64 ASCII letters/digits/``. _ ~ -`` only. A ``/``, ``]``, ``%``, whitespace or
    control character (e.g. ``fe80::1%12/../../x`` or ``fe80::1%``) used to pass simply because
    only the part before ``%`` was parsed as an IP address.
    """
    if not zone or len(zone) > 64:
        return False
    return all(
        ("a" <= ch <= "z") or ("A" <= ch <= "Z") or ("0" <= ch <= "9") or ch in "._~-"
        for ch in zone
    )


def _split_ipv6_zone(text):
    """(base, zone) for an IPv6 literal with an optional ``%zone`` suffix, or (text, None)."""
    if "%" not in text:
        return text, None
    base, zone = text.split("%", 1)
    return base, zone


def canonical_bind_host(host):
    """Canonical text of a --host listen address for URLs/QR (v0.1.17).

    IPv6 literals are compressed and lower-cased (``0:0:0:0:0:0:0:1`` → ``::1``,
    ``FE80:0::1%12`` → ``fe80::1%12``) and brackets are removed; IPv4 literals are canonicalised;
    host names are kept as typed. Input that is not an IP literal is returned stripped.
    """
    text = _strip_host_brackets(host).strip()
    if not text:
        return ""
    base, zone = _split_ipv6_zone(text)
    try:
        ip = ipaddress.ip_address(base)
    except ValueError:
        return text
    if zone is not None:
        if not isinstance(ip, ipaddress.IPv6Address) or not _valid_zone_id(zone):
            return text
        return "%s%%%s" % (ip, zone)
    return str(ip)


def is_valid_bind_host(host):
    """True for a listen address: IPv4/IPv6 literal, ``localhost`` or a plain host name.

    Refuses what a user might type by mistake — ``192.168.0.5:8765`` (a port glued to the
    host), a URL with a scheme, a path or whitespace — so ``--host`` fails with a clear message
    instead of an obscure gaierror. v0.1.17: an IPv6 zone id must be a bare interface name or
    index (``fe80::1%12`` / ``fe80::1%Wi-Fi``) — empty zones, zones on IPv4 and zones holding
    path/bracket/control characters are refused.
    """
    if not isinstance(host, str):
        return False
    h = host.strip()
    if not h or len(h) > 253 or any(ch.isspace() for ch in h):
        return False
    if h.startswith("[") and h.endswith("]"):
        h = h[1:-1]
    base, zone = _split_ipv6_zone(h)
    try:
        ip = ipaddress.ip_address(base)
    except ValueError:
        ip = None
    if ip is not None:
        if zone is None:
            return True
        return isinstance(ip, ipaddress.IPv6Address) and _valid_zone_id(zone)
    if zone is not None:
        return False  # a zone suffix only belongs to an IPv6 literal
    if h.lower() == "localhost":
        return True
    if any(ch in h for ch in ":/@\\"):
        return False
    # v0.1.18 audit: host-name labels are ASCII only (A-Z a-z 0-9 -), matching the /setup Host
    # guard (_is_allowed_host_name). Python's str.isalnum() accepted Unicode letters such as
    # "한글" and fullwidth digits "１２７.０.０.１", which passed --host validation, printed a
    # non-ASCII QR payload and then got every /setup request answered with 403. IDN hosts must
    # be given in punycode (xn--...).
    if not h.isascii():
        return False
    labels = h.rstrip(".").split(".")
    return all(
        label
        and len(label) <= 63
        and all(("a" <= ch <= "z") or ("A" <= ch <= "Z") or ("0" <= ch <= "9") or ch == "-" for ch in label)
        for label in labels
    )


def normalize_client_address(address):
    """Canonical client key for per-client limits (throttle, logs).

    v0.0.5: IPv6 is parsed with :mod:`ipaddress`, so every textual form of the same peer maps
    to one key: ``::ffff:127.0.0.1`` / ``::ffff:7f00:1`` / ``0:0:0:0:0:0:0:1`` / ``::1%lo`` all
    become ``127.0.0.1`` or ``::1`` (uppercase, zone id and leading zeros normalised). Before,
    a dual-stack listener reporting ``::ffff:7f00:1`` and an IPv4 listener reporting
    ``127.0.0.1`` counted as two separate clients, so an attacker could double the attempt
    budget (and bypass an active lockout) by reaching the server on the other address family.
    """
    host = str(address or "").strip()
    if not host:
        return ""
    if "%" in host:
        host = host.split("%", 1)[0]
    try:
        ip = ipaddress.ip_address(host)
    except ValueError:
        return host.lower()[:64]
    if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped is not None:
        ip = ip.ipv4_mapped
    return str(ip)


# ---- v0.1.16: one access-address plan for banner, /setup, QR and browser auto-open ---------
#
# Issue #1: a loopback-only bind (--host 127.0.0.1 / ::1) used to print a different LAN IP in
# the console banner and /setup, so the phone was told to open an address the server did not
# accept. Every place that shows an address now reads the same AccessPlan built here.


def classify_bind_host(host):
    """Classifies a --host listen address (v0.1.16).

    Returns ``"loopback"`` for 127.0.0.0/8, ::1 and localhost, ``"any"`` for the unspecified
    addresses 0.0.0.0 and ::, and ``"specific"`` for every other listen address (a chosen LAN
    address, link-local address or host name). Brackets, zone ids and IPv4-mapped forms are
    understood.
    """
    text = _strip_host_brackets(host).strip()
    if not text:
        return "specific"
    if text.lower().rstrip(".") == "localhost":
        return "loopback"
    base, zone = _split_ipv6_zone(text)
    if zone is not None and not _valid_zone_id(zone):
        return "specific"  # malformed zone id is never a loopback/any bind
    try:
        ip = ipaddress.ip_address(base)
    except ValueError:
        return "specific"
    if zone is not None and not isinstance(ip, ipaddress.IPv6Address):
        return "specific"
    if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped is not None:
        ip = ip.ipv4_mapped
    if ip.is_loopback:
        return "loopback"
    if ip.is_unspecified:
        return "any"
    return "specific"


def _clean_lan_ip(value):
    """Canonical text of an address that a phone could use, or "" for loopback / link-local."""
    text = _strip_host_brackets(value).strip()
    if not text:
        return ""
    base = text.split("%", 1)[0] if "%" in text else text
    try:
        ip = ipaddress.ip_address(base)
    except ValueError:
        return ""
    if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped is not None:
        ip = ip.ipv4_mapped
    if ip.is_loopback or ip.is_unspecified or ip.is_multicast or ip.is_link_local:
        return ""
    return str(ip)


def is_virtual_adapter(name):
    """True for a virtual / VPN / loopback-pseudo adapter name (v0.1.17).

    Adapter friendly names differ by OS and language, so this matches well-known virtual
    interface names case-insensitively (Docker ``docker0``/``br-…``, ``veth…``, Hyper-V
    ``vEthernet (WSL)``/``Default Switch``, VMware ``VMnet1/8``, VirtualBox ``VirtualBox
    Host-Only Network``, Tailscale/ZeroTier/WireGuard/OpenVPN ``tun0``/``utun3``, ``wg0``,
    ``ppp0``, Windows ``Teredo``/``ISATAP``/``Loopback Pseudo-Interface``, Android USB tethering
    ``rndis0`` …). Such addresses are still listed as "other addresses" but are never chosen as
    the route-preferred pairing address when a physical adapter exists.
    """
    text = str(name or "").strip().lower()
    if not text:
        return False
    for hint in (
        "docker", "veth", "br-", "virbr", "vmware", "vmnet", "virtualbox", "vbox",
        "hyper-v", "vethernet", "wsl", "default switch", "tailscale", "zerotier",
        "wireguard", "openvpn", "ppp", "utun", "awdl", "llw", "bridge", "podman",
        "loopback", "pseudo", "bluetooth", "teredo", "isatap", "tunnel", "tap-",
        "tun", "wg", "vpn", "hamachi", "radmin", "npcap", "virtual", "가상", "host-only",
        "rndis", "meta", "clash", "sing-box", "mihomo", "wintun", "l2tp", "pptp",
        "docker_gwbridge", "br0", "vnic", "npcap loopback", "mobile hotspot", "mh-",
    ):
        if hint in text:
            return True
    if text.startswith(("tap", "tun", "wg", "utun", "ppp", "br", "veth", "docker")):
        return True
    return False


class LanAddress:
    """One non-loopback address of this PC plus the adapter it belongs to (v0.1.16)."""

    __slots__ = ("ip", "adapter")

    def __init__(self, ip, adapter=""):
        self.ip = str(ip or "").strip()
        self.adapter = str(adapter or "").strip()[:80]

    def __iter__(self):
        yield self.ip
        yield self.adapter

    def __eq__(self, other):
        if isinstance(other, LanAddress):
            return self.ip == other.ip and self.adapter == other.adapter
        return NotImplemented

    def __repr__(self):
        return "LanAddress(%r, %r)" % (self.ip, self.adapter)


def _clean_lan_addresses(addresses):
    out = []
    seen = set()
    for item in addresses or ():
        if isinstance(item, LanAddress):
            ip, adapter = item.ip, item.adapter
        elif isinstance(item, dict):
            ip, adapter = item.get("ip"), item.get("adapter", "")
        elif isinstance(item, (tuple, list)) and item:
            ip = item[0]
            adapter = item[1] if len(item) > 1 else ""
        else:
            ip, adapter = item, ""
        clean = _clean_lan_ip(ip)
        if not clean:
            continue
        key = normalize_client_address(clean)
        if key in seen:
            continue
        seen.add(key)
        out.append(LanAddress(clean, adapter))
    return out


def _loopback_local_host(bind_host):
    text = _strip_host_brackets(bind_host).strip()
    if text.lower().rstrip(".") == "localhost":
        return "127.0.0.1"
    base, _zone = _split_ipv6_zone(text)
    try:
        ip = ipaddress.ip_address(base)
    except ValueError:
        return "127.0.0.1"
    if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped is not None:
        return str(ip.ipv4_mapped)
    return str(ip)


def _is_ipv6_unspecified(host):
    text = _strip_host_brackets(host).strip()
    text = text.split("%", 1)[0] if "%" in text else text
    try:
        ip = ipaddress.ip_address(text)
    except ValueError:
        return False
    if not isinstance(ip, ipaddress.IPv6Address) or ip.ipv4_mapped is not None:
        return False
    return ip.is_unspecified


class AccessPlan:
    """v0.1.16: the single source of truth for every address PadRemote shows.

    The console banner, /setup page, pairing QR and browser auto-open URL all read this object,
    so a loopback-only bind never advertises a LAN address or a phone QR, a specified --host
    address is used instead of a different auto-detected LAN IP, and an all-interfaces bind
    (0.0.0.0 / ::) picks one route-preferred LAN address while listing the other adapters.
    """

    def __init__(self, bind_host, mode, local_host, remote_host=None, addresses=(), reason=""):
        self.bind_host = str(bind_host or "").strip()
        self.mode = mode
        self.local_host = local_host
        self.remote_host = remote_host or None
        self.addresses = tuple(addresses)
        self.reason = reason

    @property
    def loopback_only(self):
        return self.mode == "loopback"

    @property
    def remote_available(self):
        return bool(self.remote_host)

    @property
    def no_lan_address(self):
        return self.mode == "any" and not self.remote_host

    @property
    def display_host(self):
        return self.remote_host or self.local_host

    def url_for(self, host, port, token):
        return "http://%s:%d/?token=%s" % (format_host_for_url(host), port, token)

    def local_url(self, port, token):
        return self.url_for(self.local_host, port, token)

    def remote_url(self, port, token):
        if not self.remote_host:
            return None
        return self.url_for(self.remote_host, port, token)

    def setup_url(self, port):
        """The /setup page over the address this binding actually accepts from this PC."""
        return "http://%s:%d/setup" % (format_host_for_url(self.local_host), port)

    def is_same_pc(self, address):
        """True when a client address belongs to this PC (for the PC-only /setup page).

        A browser on this PC opening http://<LAN IP>:port/setup connects from the PC's own LAN
        address rather than 127.0.0.1, so that address must be accepted too; any other address
        (a phone on the same Wi-Fi) stays refused.
        """
        if not address:
            return False
        # v0.1.17: a peer is judged only on a real IP address. A non-IP string (a forged
        # "localhost", a host name or junk text) is never a same-PC peer — normalize_client_
        # address() keeps unparseable text as lower-case, which must not match an own-name.
        text = _strip_host_brackets(address).strip()
        if not text:
            return False
        if is_loopback_address(text):
            return True
        norm = normalize_client_address(text)
        if not norm:
            return False
        hosts = [self.local_host, self.remote_host] + [a.ip for a in self.addresses]
        for host in hosts:
            if host and normalize_client_address(host) == norm:
                return True
        return False

    def __repr__(self):
        return "AccessPlan(mode=%r, local=%r, remote=%r)" % (self.mode, self.local_host, self.remote_host)


def resolve_access(bind_host, addresses=None, primary_ip=None):
    """Builds the one AccessPlan from the --host value and this PC's adapters (v0.1.16).

    loopback bind  -> no remote address at all (QR and LAN guidance are hidden).
    specific bind  -> the specified address is the pairing address, even when the auto-detected
                      LAN IP is different.
    any bind       -> the route-preferred LAN address (primary_ip) if usable, else the first
                      IPv4 adapter address, else any adapter address; without any LAN
                      address the plan reports no_lan_address and callers hide the QR.
    """
    raw = (bind_host or "").strip()
    mode = classify_bind_host(raw)
    entries = _clean_lan_addresses(addresses)

    if mode == "loopback":
        return AccessPlan(raw, "loopback", _loopback_local_host(raw), None, (), "loopback_bind")

    preferred = _clean_lan_ip(primary_ip) if primary_ip else ""

    if mode == "specific":
        # v0.1.17: canonical IPv6 (compressed/lower-case, brackets & zone kept clean) so the
        # banner, /setup URL and QR all show the same address text the server actually bound.
        host = canonical_bind_host(raw)
        host_key = normalize_client_address(host)
        adapter = ""
        for item in entries:
            if normalize_client_address(item.ip) == host_key:
                adapter = item.adapter
                break
        rest = [item for item in entries if normalize_client_address(item.ip) != host_key]
        return AccessPlan(raw, "specific", host, host, [LanAddress(host, adapter)] + rest, "")

    # Any-address bind (0.0.0.0 or ::).
    local = "::1" if _is_ipv6_unspecified(raw) else "127.0.0.1"
    ordered = list(entries)
    chosen = None
    if preferred:
        pref_key = normalize_client_address(preferred)
        for i, item in enumerate(ordered):
            if normalize_client_address(item.ip) == pref_key:
                item = ordered[i]
                # v0.1.17: a route-preferred address on a virtual/VPN adapter (Docker, WSL,
                # Hyper-V, Tailscale/ZeroTier, VPN tunnel …) is usually unreachable from the
                # phone, so it must not become the QR / pairing address while a physical
                # Wi-Fi/Ethernet IPv4 address exists. It stays listed as another address.
                if not is_virtual_adapter(item.adapter):
                    chosen = ordered.pop(i)
                break
        if chosen is None and not any(
            normalize_client_address(item.ip) == pref_key for item in entries
        ):
            chosen = LanAddress(preferred, "")
    if chosen is None:
        # Physical IPv4 first, then any IPv4, then a physical IPv6 ULA, then the first entry.
        for want in (
            lambda it: not is_virtual_adapter(it.adapter) and not is_ipv6_host(it.ip),
            lambda it: not is_ipv6_host(it.ip),
            lambda it: not is_virtual_adapter(it.adapter),
            lambda it: True,
        ):
            for i, item in enumerate(ordered):
                if want(item):
                    chosen = ordered.pop(i)
                    break
            if chosen is not None:
                break
        if chosen is None:
            return AccessPlan(raw, "any", local, None, (), "no_lan_address")
    return AccessPlan(raw, "any", local, chosen.ip, [chosen] + ordered, "")


def plan_for_target(target):
    """AccessPlan for an already-chosen address string (banner / setup callers).

    A loopback string becomes a loopback-only plan (no QR, no LAN claim); anything else is a
    specified-address plan that uses exactly that host. An AccessPlan is returned unchanged.
    """
    if isinstance(target, AccessPlan):
        return target
    return resolve_access(str(target or "").strip())


class AuthThrottle:
    """Per-client failed-auth rate limiter for ``/api/*`` (v0.0.4 brute-force defence).

    Every wrong pairing token counts as one failure. :meth:`max_failures` failures inside
    :meth:`window_s` lock that client out for :meth:`lockout_s` seconds (doubling on every
    further lockout up to :meth:`max_lockout_s`); the server then answers HTTP 429 with
    ``Retry-After`` and never even compares the token. A good token clears the client's state.
    The tables are bounded to :meth:`max_entries` distinct clients so a flood of fake addresses
    cannot grow memory without limit (v0.0.5 counts distinct clients, not dictionary entries,
    and keeps an expired lockout's escalation level across a full table).
    """

    def __init__(
        self,
        max_failures=10,
        window_s=60.0,
        lockout_s=30.0,
        max_lockout_s=300.0,
        max_entries=512,
        clock=None,
    ):
        self.max_failures = max(1, int(max_failures))
        self.window_s = float(window_s)
        self.lockout_s = float(lockout_s)
        self.max_lockout_s = float(max_lockout_s)
        self.max_entries = max(1, int(max_entries))
        self._clock = clock or time.monotonic
        self._lock = threading.Lock()
        self._failures = {}
        self._locked = {}
        # v0.0.6: requests that passed begin() and are still being dispatched. They count against
        # max_failures so a burst of concurrent wrong-token requests cannot all pass check()
        # before the first failure is recorded (the old check()+failure() pair was two separate
        # lock acquisitions).
        self._inflight = {}
        # v0.0.7: logical time offset that absorbs backwards steps of the injected clock.
        self._offset = 0.0
        self._last = None

    def _size(self):
        """Number of distinct clients currently tracked (failures, lockouts and in-flight)."""
        return len(set(self._failures) | set(self._locked) | set(self._inflight))

    def _now(self):
        """Logical time for throttle bookkeeping (v0.0.7; call while holding ``self._lock``).

        The clock may be wall-clock based and step backwards (NTP correction, a test clock).
        Without compensation a backwards step made every recorded failure timestamp lie in the
        future (``now - t`` negative, so it still counted as inside the window), kept stale
        lockouts alive for the length of the jump, and could lock a client out for an hour
        after a one-hour correction. ``_offset`` absorbs the backwards step so elapsed time
        keeps counting from the high-water mark; stored timestamps are never rewritten.
        """
        raw = float(self._clock())
        # v0.1.8: a non-finite clock reading (NaN / +inf) cannot be allowed to poison the
        # monotonic high-water mark. NaN made every ``now - t < window_s`` comparison false,
        # so failures were pruned on each call and the client was never locked out; +inf made
        # ``until - now`` NaN so check()/begin() reported 0.0 forever. Keep the last good time.
        if not math.isfinite(raw):
            raw = self._last if self._last is not None else 0.0
        t = raw + self._offset
        if not math.isfinite(t):
            t = self._last if self._last is not None else 0.0
            self._offset = t - raw
        if self._last is not None and t < self._last:
            self._offset += self._last - t
            t = self._last
        if not math.isfinite(self._offset):
            self._offset = 0.0
        self._last = t
        return t

    def _lockout_for_level(self, level):
        """Lockout seconds for an escalation level (capped; no huge exponent for old levels)."""
        if level <= 0:
            return 0.0
        if level - 1 >= 32:
            return self.max_lockout_s
        return min(self.max_lockout_s, self.lockout_s * (2 ** (level - 1)))

    def check(self, client):
        """Seconds ``client`` must still wait (0.0 means the request may proceed)."""
        with self._lock:
            now = self._now()
            until, _level = self._locked.get(client, (0.0, 0))
            return until - now if until > now else 0.0

    def begin(self, client):
        """Atomically gates one request attempt (v0.0.6).

        Returns 0.0 when the request may be dispatched (one in-flight slot is reserved for
        ``client``) or the seconds the client must wait. Unlike a separate ``check()`` and
        ``failure()`` call, the slot is reserved under the same lock and counts against
        :attr:`max_failures`, so N concurrent wrong-token requests are limited to
        ``max_failures`` attempts instead of all passing the gate before the first failure lands.
        The caller must call :meth:`finish` with the outcome of the dispatch.
        """
        with self._lock:
            now = self._now()
            until, _level = self._locked.get(client, (0.0, 0))
            if until > now:
                return until - now
            times = [t for t in self._failures.get(client, ()) if now - t < self.window_s]
            if times:
                self._failures[client] = times
            elif client in self._failures:
                self._failures.pop(client, None)
            inflight = self._inflight.get(client)
            n = int(inflight[0]) if inflight else 0
            if len(times) + n >= self.max_failures:
                # No slot left: recent failures plus requests already in flight fill the budget.
                return max(0.001, self.lockout_s if times else 1.0)
            if (
                client not in self._failures
                and client not in self._locked
                and inflight is None
                and self._size() >= self.max_entries
            ):
                self._evict_locked(now, keep=client)
            if inflight is None:
                self._inflight[client] = [1, now]
            else:
                inflight[0] = n + 1
            return 0.0

    def finish(self, client, failed):
        """Completes the attempt reserved by :meth:`begin` (v0.0.6).

        Releases the in-flight slot and records the outcome in the same lock acquisition: a
        failed attempt counts toward the lockout; a successful one clears the client's state.
        """
        with self._lock:
            now = self._now()
            self._release_slot(client)
            if failed:
                return self._failure_locked(client, now)
            self._success_locked(client)
            return 0.0

    def cancel(self, client):
        """Releases the slot reserved by :meth:`begin` without recording a success or failure."""
        with self._lock:
            self._release_slot(client)

    def _release_slot(self, client):
        slot = self._inflight.get(client)
        if slot is None:
            return
        if slot[0] <= 1:
            self._inflight.pop(client, None)
        else:
            slot[0] -= 1

    def _success_locked(self, client):
        self._failures.pop(client, None)
        self._locked.pop(client, None)

    def _failure_locked(self, client, now):
        locked = self._locked.get(client)
        if locked is not None and locked[0] > now:
            # Already locked (a concurrent request raced past the gate): keep the lockout.
            return locked[0] - now
        if client not in self._failures and client not in self._locked and client not in self._inflight:
            if self._size() >= self.max_entries:
                self._evict_locked(now, keep=client)
        times = [t for t in self._failures.get(client, ()) if now - t < self.window_s]
        times.append(now)
        if len(times) >= self.max_failures:
            _until, prev_level = self._locked.get(client, (0.0, 0))
            level = prev_level + 1
            lockout = self._lockout_for_level(level)
            self._locked[client] = (now + lockout, level)
            self._failures.pop(client, None)
            return lockout
        self._failures[client] = times
        return 0.0

    def failure(self, client):
        """Records one failed auth for ``client``; returns the lockout seconds now in effect."""
        with self._lock:
            now = self._now()
            return self._failure_locked(client, now)

    def success(self, client):
        """A good token: forget the client's failures and lockout level."""
        with self._lock:
            self._success_locked(client)

    def reset(self):
        with self._lock:
            self._failures.clear()
            self._locked.clear()
            self._inflight.clear()
            self._offset = 0.0
            self._last = None

    def _recency(self, client):
        """Sort key for eviction: last failure time, lockout start, or in-flight start."""
        times = self._failures.get(client)
        if times:
            return max(times)
        locked = self._locked.get(client)
        if locked is not None and locked[0] > 0.0:
            until, level = locked
            return until - self._lockout_for_level(level)
        slot = self._inflight.get(client)
        if slot is not None:
            return slot[1]
        return 0.0

    def _evict_locked(self, now, keep=None):
        """Drops expired lockouts and stale failure windows first, then the least recently
        active client (never ``keep``).

        v0.0.5: the client currently being recorded is never evicted, so a full table cannot
        wipe its own expired lockout level (which would reset the lockout doubling). The table
        is bounded by distinct clients (a client with both an expired lockout level and new
        failures still counts once). v0.0.6: expired failure timestamps are pruned before any
        live client is evicted and an active lockout's recency uses its real lockout start
        (was ``until - max_lockout_s``, which made a freshly locked client look older than a
        stale failure entry and let it be evicted first).
        """
        for key in [k for k, (until, _lvl) in self._locked.items() if until <= now and k != keep]:
            self._locked.pop(key, None)
        for key in [k for k in self._failures if k != keep]:
            times = [t for t in self._failures.get(key, ()) if now - t < self.window_s]
            if times:
                self._failures[key] = times
            else:
                self._failures.pop(key, None)
        while self._size() >= self.max_entries:
            candidates = [
                k
                for k in (set(self._failures) | set(self._locked) | set(self._inflight))
                if k != keep
            ]
            if not candidates:
                break
            victim = min(candidates, key=self._recency)
            self._failures.pop(victim, None)
            self._locked.pop(victim, None)
            self._inflight.pop(victim, None)


# ---- v0.1.22 short 6-digit one-time pairing code -------------------------------------------

PAIR_CODE_LEN = 6
PAIR_CODE_TTL_S = 120.0
PAIR_CODE_MAX_ATTEMPTS = 5
PAIR_OK = "ok"
PAIR_INVALID = "invalid_code"
PAIR_EXPIRED = "code_expired"
PAIR_USED = "code_used"
PAIR_TOO_MANY = "code_attempts_exceeded"
PAIR_BAD_FORMAT = "invalid_code_format"


def is_pair_code(code):
    """True only for a 6-character ASCII-digit string (``"012345"`` keeps its leading zero).

    Anything else — None, a JSON number (which cannot carry a leading zero), fullwidth digits, a
    longer/shorter code or a 32-character token — is not a pairing code.
    """
    return (
        isinstance(code, str)
        and len(code) == PAIR_CODE_LEN
        and all("0" <= ch <= "9" for ch in code)
    )


def _pair_code_text(value):
    return "%0*d" % (PAIR_CODE_LEN, value)


class PairingCodes:
    """v0.1.22: one-time 6-digit pairing codes issued from the PC-only ``/setup`` page.

    A code is valid for :data:`PAIR_CODE_TTL_S` (120 s), can be redeemed exactly once and is
    burned after :data:`PAIR_CODE_MAX_ATTEMPTS` (5) wrong guesses. Issuing a new code replaces
    the previous one, so at most one code is ever live. Codes are handled strictly as text: the
    leading zeros of ``"012345"`` are part of the code and are never parsed as a number.

    State changes happen under one lock (two concurrent redemptions of the correct code cannot
    both succeed — the second sees ``code_used``) and the clock is injectable for the tests.
    """

    def __init__(
        self,
        ttl_s=PAIR_CODE_TTL_S,
        max_attempts=PAIR_CODE_MAX_ATTEMPTS,
        clock=None,
        randbelow=None,
    ):
        self.ttl_s = float(ttl_s)
        self.max_attempts = max(1, int(max_attempts))
        self._clock = clock or time.monotonic
        self._randbelow = randbelow or secrets.randbelow
        self._lock = threading.Lock()
        self._code = ""
        self._issued_at = 0.0
        self._attempts = 0
        self._used = False

    def _now(self, now=None):
        if now is not None:
            value = float(now)
        else:
            value = float(self._clock())
        return value if math.isfinite(value) else 0.0

    def issue(self, now=None):
        """Issues a new 6-digit code (replacing any previous one) and returns it as text."""
        with self._lock:
            t = self._now(now)
            code = self._generate_locked()
            self._code = code
            self._issued_at = t
            self._attempts = 0
            self._used = False
            return code

    def _generate_locked(self):
        limit = 10 ** PAIR_CODE_LEN
        prev = self._code
        code = ""
        for _ in range(8):
            value = int(self._randbelow(limit))
            if value < 0 or value >= limit:
                value = abs(value) % limit
            code = _pair_code_text(value)
            # Never hand out the code that was just used / burned again.
            if code != prev:
                break
        return code

    def _elapsed_locked(self, t):
        elapsed = t - self._issued_at
        if not math.isfinite(elapsed) or elapsed < 0.0:
            return 0.0
        return elapsed

    def _usable_locked(self, t):
        return (
            bool(self._code)
            and not self._used
            and self._attempts < self.max_attempts
            and self._elapsed_locked(t) < self.ttl_s
        )

    def active(self, now=None):
        """The live code, or "" when none is issued / it is expired, used or burned."""
        with self._lock:
            return self._code if self._usable_locked(self._now(now)) else ""

    def remaining_s(self, now=None):
        """Seconds left on the live code (0.0 when there is none)."""
        with self._lock:
            t = self._now(now)
            if not self._usable_locked(t):
                return 0.0
            return max(0.0, self.ttl_s - self._elapsed_locked(t))

    def attempts_left(self, now=None):
        """Wrong guesses still allowed for the live code (0 when there is none)."""
        with self._lock:
            t = self._now(now)
            if not self._usable_locked(t):
                return 0
            return self.max_attempts - self._attempts

    def redeem(self, code, now=None):
        """Redeems one code guess. Returns ``(result, attempts_left)``.

        ``result`` is ``PAIR_OK`` (code consumed), ``PAIR_INVALID`` (wrong code;
        ``attempts_left`` remaining), ``PAIR_TOO_MANY`` (the 5th miss burned the code),
        ``PAIR_EXPIRED`` (past 120 s, or no code was issued), ``PAIR_USED`` (already redeemed)
        or ``PAIR_BAD_FORMAT`` (not a 6-digit text code — no attempt is spent).
        """
        if not is_pair_code(code):
            return PAIR_BAD_FORMAT, 0
        with self._lock:
            t = self._now(now)
            if not self._code:
                return PAIR_EXPIRED, 0
            if self._used:
                return PAIR_USED, 0
            if self._attempts >= self.max_attempts:
                return PAIR_TOO_MANY, 0
            if self._elapsed_locked(t) >= self.ttl_s:
                return PAIR_EXPIRED, 0
            if hmac.compare_digest(self._code, code):
                self._used = True
                self._attempts = 0
                return PAIR_OK, 0
            self._attempts += 1
            left = max(0, self.max_attempts - self._attempts)
            if left == 0:
                return PAIR_TOO_MANY, 0
            return PAIR_INVALID, left

    def reset(self):
        with self._lock:
            self._code = ""
            self._issued_at = 0.0
            self._attempts = 0
            self._used = False


def token_problem(value):
    """v0.1.20: validation code for a user-supplied / configured pairing token.

    Returns "" when the token is usable: 16..128 characters from the URL/header-safe set
    ``A-Za-z0-9-._~`` (generated tokens are 32 lowercase hex). Otherwise one of:
    ``"empty"`` (missing), ``"short_code"`` (a short numeric value such as a 6-digit pairing code
    — v0.1.22 issues short codes only from the PC-only /setup page and exchanges them at
    /api/pair, so a short numeric string is still never accepted as the saved token),
    ``"too_short"`` / ``"too_long"`` (length outside 16..128) or ``"chars"`` (anything outside
    the safe set).

    The value is handled strictly as text: a token like ``"012345"`` keeps its leading zero and
    is never parsed as a number.
    """
    if not isinstance(value, str):
        return "empty"
    token = value.strip()
    if not token:
        return "empty"
    if all("0" <= ch <= "9" for ch in token) and len(token) <= 8:
        return "short_code"
    for ch in token:
        if not (ch.isascii() and (ch.isalnum() or ch in "-_.~")):
            return "chars"
    if len(token) < 16:
        return "too_short"
    if len(token) > MAX_TOKEN_CHARS:
        return "too_long"
    return ""


def _usable_config_token(value):
    """The pairing token reused from ``config.json``: 16..128 URL/header-safe characters, or None.

    v0.1.3: a corrupt config file could carry a token holding a newline, a space, an ``&`` or a
    non-ASCII character. Such a token was accepted and then inserted verbatim into the pairing
    URL and the terminal QR code (``?token=...`` split the query, a control character forged
    console lines) and into the ``X-PadRemote-Token`` header. Generated tokens are 32 lowercase
    hex characters; hand-written tokens only need the unreserved URL set ``A-Za-z0-9-._~``.
    Anything else counts as corrupt and is re-issued.
    """
    if not isinstance(value, str):
        return None
    token = value.strip()
    if token_problem(token) != "":
        return None
    return token


def _read_config_text(config_path, max_bytes):
    """Reads at most ``max_bytes + 1`` characters of the token file without following a link.

    v0.1.4: a symbolic link planted at ``config.json`` is never followed to read its target
    (that target may be another user's or another app's file); the link counts as a corrupt
    config and a fresh token is issued, atomically replacing the link itself. ``O_NOFOLLOW``
    closes the check-then-open race where supported (Linux/macOS); elsewhere the ``islink``
    check is the guard.
    """
    if os.path.islink(config_path):
        return None
    flags = os.O_RDONLY | getattr(os, "O_NOFOLLOW", 0)
    fd = os.open(config_path, flags)
    try:
        with os.fdopen(fd, "r", encoding="utf-8") as f:
            fd = -1
            return f.read(max_bytes + 1)
    finally:
        if fd >= 0:
            try:
                os.close(fd)
            except OSError:
                pass


def _write_config_atomic(config_path, token):
    """Writes ``config.json`` through a private temp file and atomically replaces it (v0.1.4).

    The temp file is created exclusively (``O_CREAT | O_EXCL``, owner-only 0600, never through
    an existing file or link), flushed and fsynced, then moved over ``config_path`` with
    ``os.replace`` — replacing a symbolic link planted at ``config_path`` itself, never its
    target. A failure removes the temp file and re-raises the OSError for the caller.
    """
    folder = os.path.dirname(os.path.abspath(config_path))
    if folder:
        os.makedirs(folder, exist_ok=True)
    tmp = "%s.%d.%s.tmp" % (config_path, os.getpid(), secrets.token_hex(4))
    flags = os.O_WRONLY | os.O_CREAT | os.O_EXCL | getattr(os, "O_NOFOLLOW", 0)
    fd = os.open(tmp, flags, 0o600)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            fd = -1
            json.dump({"token": token, "version": VERSION}, f)
            f.flush()
            try:
                os.fsync(f.fileno())
            except OSError:
                pass
        try:
            os.chmod(tmp, 0o600)
        except OSError:
            pass
        os.replace(tmp, config_path)
    except OSError:
        # Never leave a half-written temp file behind; the OSError itself propagates so the
        # server can tell the user why it could not save the token.
        try:
            os.remove(tmp)
        except OSError:
            pass
        raise
    finally:
        if fd >= 0:
            try:
                os.close(fd)
            except OSError:
                pass


def load_or_create_token(config_path):
    """Reads the per-install token from ``config_path`` or creates one (documents dir only).

    The token is 32 lowercase hex characters from ``secrets.token_hex(16)``. The file is written
    with owner-only permissions where the OS supports it. This function never prints the token.

    v0.1.2 (token re-issue boundary): only a JSON object whose ``token`` is a string of 16+
    characters is reused. A config file that holds valid JSON of another shape (``[]``, a bare
    string/number, ``null``) used to raise AttributeError and stop the server from starting, and
    a numeric token was accepted as-is; both now count as "no usable token" and a fresh one is
    issued. The new file is written to a per-process temporary name and then atomically moved
    into place, so two servers starting at once cannot interleave writes in one shared ``.tmp``.

    v0.1.3 (corrupt config recovery): the file is read at most :data:`MAX_CONFIG_BYTES` bytes so
    a runaway/garbage file cannot be loaded whole into memory, a leading UTF-8 BOM is tolerated,
    and a token outside the URL/header-safe set above (control characters, spaces, ``&``/``#``,
    non-ASCII, over-long) is re-issued exactly like a non-object file.

    v0.1.4 (symlink defense + atomic write): ``config.json`` is never followed through a
    symbolic link — a link is treated as corrupt and a fresh token atomically replaces the link
    itself (never its target). The new file is created exclusively (owner-only 0600, fsynced)
    and moved into place with ``os.replace``.
    """
    data = None
    try:
        raw = _read_config_text(config_path, MAX_CONFIG_BYTES)
        if raw is not None:
            if len(raw) > MAX_CONFIG_BYTES:
                raw = None
            elif raw.startswith("\ufeff"):
                raw = raw[1:]
        if raw is not None:
            data = json.loads(raw)
    except (OSError, ValueError, TypeError):
        data = None
    if isinstance(data, dict):
        token = _usable_config_token(data.get("token"))
        if token is not None:
            return token
    token = secrets.token_hex(16)
    _write_config_atomic(config_path, token)
    return token


def has_control_or_space(text):
    for ch in text:
        code = ord(ch)
        if code < 0x20 or code == 0x7F or ch == " ":
            return True
    return False


def has_scheme_colon(text):
    colon = text.find(":")
    if colon <= 0:
        return False
    head = text[:colon]
    for ch in head:
        if not (ch.isascii() and (ch.isalnum() or ch in "+-.")):
            return False
    rest = text[colon + 1 :]
    host_part = rest.split("/", 1)[0]
    head = text[:colon]
    host_like = "." in head or head.lower() == "localhost" or head.startswith("[")
    if host_like and host_part.isdigit():
        return False  # host:port, not a scheme
    return True


def _has_unsafe_url_char(text):
    """Whitespace, controls (C0/C1), invisible format chars (zero-width, bidi) or backslash."""
    for ch in text:
        if ch == "\\":
            return True
        cat = unicodedata.category(ch)
        if cat[0] in ("C", "Z") or ch in ("\u2028", "\u2029"):
            return True
    return False


MAX_DECODE_ROUNDS = 8


def _decodes_to_control(url):
    """True when one or more rounds of percent-decoding reveal a control char, format char
    or backslash (v0.0.5; v0.1.1 fail-closed on very deep chains).

    Catches encoded and double/triple-encoded bypass sequences such as ``%0a``, ``%0d%0a``,
    ``%09``, ``%00``, ``%5c``, ``%e2%80%8b`` and ``%250a`` / ``%25250a`` without rejecting a
    legitimate ``%20`` space in a path or query. The loop stops when decoding no longer
    changes the text so a long chain cannot spin.

    v0.1.1: the old cap of 4 rounds returned False when the cap was reached even though the
    text was still changing, so ``%252525250a`` (a 4x-encoded newline: round 4 leaves ``%0a``)
    and anything deeper passed as "safe". Now up to :data:`MAX_DECODE_ROUNDS` rounds are
    decoded, and a URL that is STILL changing after the cap (9+ layers of percent-encoding,
    which no legitimate link needs) is reported unsafe instead of being waved through.
    """
    current = url
    for _ in range(MAX_DECODE_ROUNDS):
        try:
            decoded = urllib.parse.unquote(current, errors="replace")
        except Exception:
            return True
        for ch in decoded:
            code = ord(ch)
            if code < 0x20 or code == 0x7F or 0x80 <= code <= 0x9F or ch == "\\":
                return True
            if unicodedata.category(ch) == "Cf":
                return True
        if decoded == current:
            return False
        current = decoded
    return True


def _valid_url_host(hostname):
    """Hostname of a URL that is safe to hand to the browser/ShellExecute (v0.0.5).

    Rejects percent-encoded hosts (``evil.com%0a.example``), any control/space/format char
    and characters that never appear in an IP literal / DNS name / IDN label.
    """
    if not hostname or len(hostname) > 253:
        return False
    if "%" in hostname or "\\" in hostname:
        return False
    for ch in hostname:
        code = ord(ch)
        if code <= 0x20 or code == 0x7F:
            return False
        if unicodedata.category(ch)[0] in ("C", "Z"):
            return False
        if ch in "<>\"'`^{}|@/?#[]":
            return False
    return True


def is_valid_open_url(url):
    """True only for an absolute http:// or https:// URL with a host and no spaces/controls.

    v0.0.3 hardening: rejects backslashes (``http://host\\@evil`` userinfo confusion), invisible
    Unicode format characters (zero-width / bidi), C1 controls, user-info, and a port outside
    1..65535 (``parsed.port`` raises ValueError for garbage or out-of-range ports).
    v0.0.5: also refuses encoded / double-encoded control or backslash sequences anywhere in
    the URL, percent-encoded or malformed hostnames, and non-ASCII port digits (``:８０``).
    """
    if not isinstance(url, str):
        return False
    if not url or len(url) > MAX_URL_CHARS or has_control_or_space(url):
        return False
    if _has_unsafe_url_char(url):
        return False
    if _decodes_to_control(url):
        return False
    try:
        parsed = urllib.parse.urlsplit(url)
        port = parsed.port
    except ValueError:
        return False
    if parsed.scheme.lower() not in ("http", "https"):
        return False
    if not parsed.netloc or not parsed.hostname:
        return False
    if parsed.username is not None or parsed.password is not None:
        return False
    if not _valid_url_host(parsed.hostname):
        return False
    if port is not None:
        if not 1 <= port <= 65535:
            return False
        # Reject non-ASCII digits in the port (int("８０") == 80 in Python, but a browser
        # and ShellExecute will not agree on a full-width port).
        hostport = parsed.netloc.rsplit("@", 1)[-1]
        if hostport.startswith("["):
            after = hostport.split("]", 1)[1] if "]" in hostport else ""
            port_text = after[1:] if after.startswith(":") else ""
        else:
            port_text = hostport.rsplit(":", 1)[1] if ":" in hostport else ""
        if port_text and not (port_text.isascii() and port_text.isdigit()):
            return False
    return True


def normalize_open_url(raw):
    """Mirror of the Android client's rule: http/https only, bare domains get https://."""
    if not isinstance(raw, str):
        return None
    text = raw.strip()
    if not text or len(text) > MAX_URL_CHARS or has_control_or_space(text):
        return None
    lower = text.lower()
    if lower.startswith("http://") or lower.startswith("https://"):
        candidate = text
    elif "://" in text or has_scheme_colon(text):
        return None
    elif text.startswith("//"):
        candidate = "https:" + text
    else:
        candidate = "https://" + text
    return candidate if is_valid_open_url(candidate) else None


def _drop_lone_surrogates(text):
    """Drops unpaired UTF-16 surrogates from a Python string (v0.1.12).

    Python strings hold code points, but text read from a Windows UTF-16 clipboard (or a JSON
    payload with a half-escaped ``\\ud83d``) can contain a lone surrogate code point in
    U+D800..U+DFFF. ``json.dumps(..., ensure_ascii=False)`` turns it into invalid UTF-8 bytes
    that the HTTP layer had to replace with U+FFFD. Dropping the lone halves keeps the reply
    valid and matches Android TextLimits.stripLoneSurrogates / the PWA stripLoneSurrogates.
    """
    if not isinstance(text, str):
        return ""
    out = []
    for ch in text:
        if 0xD800 <= ord(ch) <= 0xDFFF:
            continue
        out.append(ch)
    return "".join(out)


def _num(value, limit=10000.0):
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise ValueError("bad_number")
    f = float(value)
    if math.isnan(f) or math.isinf(f):
        raise ValueError("bad_number")
    return max(-limit, min(limit, f))


def _text(value, limit=MAX_TEXT_CHARS):
    if not isinstance(value, str):
        raise ValueError("bad_text")
    if len(value) > limit:
        raise ValueError("too_long")
    return value


def _error(code, error):
    return code, {"ok": False, "error": error}


def dispatch(backend, method, path, headers, body, token, query=None, pairing=None):
    """Handles one API request.

    ``headers`` is a mapping with case-insensitive lookup helpers provided by the caller via
    ``header_value(headers, name)``; here it may be a plain dict (case-insensitive handled below).
    Returns ``(http_status, response_dict)``.

    v0.1.22: ``/api/pair`` exchanges a short one-time 6-digit code (issued on the PC-only /setup
    page, held in ``pairing``) for the pairing token, so it is the one route that does not carry
    the token header. Every other /api/* route still requires the pairing token.
    """
    route = path
    if route != "/api/status" and not route.startswith("/api/"):
        return _error(404, "not_found")

    if route == "/api/pair":
        try:
            return _dispatch_pair(backend, method, body, token, pairing)
        except Exception:  # never leak a traceback to the client
            return _error(500, "server_error")

    # ---- auth: every API endpoint, including /api/status, requires the pairing token.
    provided = header_get(headers, TOKEN_HEADER)
    if not token_matches(token, provided):
        return _error(401, "unauthorized")

    if route == "/api/status":
        if method != "GET":
            return _error(405, "method_not_allowed")
        return 200, {
            "ok": True,
            "name": getattr(backend, "name", "PC"),
            "version": VERSION,
            "serverVersion": VERSION,
            "apiVersion": API_VERSION,
            "capabilities": list(CAPABILITIES),
            "platform": getattr(backend, "platform_name", "unknown"),
            "features": list(FEATURES),
        }

    if route == "/api/ping":
        # v0.0.6 compatibility probe: GET, token-protected like every other /api/* route.
        # Reports the server version and capability flags so a newer Android app / PWA can tell
        # the user when the PC server is an older release (0.0.5 answers 405 here).
        if method != "GET":
            return _error(405, "method_not_allowed")
        return 200, {
            "ok": True,
            "pong": True,
            "name": getattr(backend, "name", "PC"),
            "platform": getattr(backend, "platform_name", "unknown"),
            "version": VERSION,
            "serverVersion": VERSION,
            "apiVersion": API_VERSION,
            "capabilities": list(CAPABILITIES),
            "features": list(FEATURES),
        }

    if not route.startswith("/api/"):
        return _error(404, "not_found")
    if method != "POST":
        return _error(405, "method_not_allowed")

    data = parse_json_body(body)
    if data is None:
        return _error(400, "invalid_json")
    if not isinstance(data, dict):
        return _error(400, "invalid_json")

    try:
        return _dispatch_post(backend, route, data)
    except ValueError as exc:
        return _error(400, str(exc))
    except BackendUnavailable:
        return _error(501, "unsupported_platform")
    except BackendError:
        return _error(500, "backend_error")
    except Exception:  # never leak a traceback to the client
        return _error(500, "server_error")


def _dispatch_pair(backend, method, body, token, pairing):
    """v0.1.22: exchanges a one-time 6-digit pairing code for the pairing token.

    The code is issued only on the PC-only /setup page; knowing the live code is the credential,
    so no token header is required here. A refused code answers 403 (not 401): the desktop JVM
    HttpURLConnection drops the body of a 401 reply to a POST, so the app could not read which
    error it was; the server's AuthThrottle counts a /api/pair 403 as a failed auth too, so a
    client that keeps guessing is locked out with 429. A malformed code (not a 6-digit text
    string) answers 400 and spends no attempt on the live code. On success the code is consumed
    (single use) and the reply carries the pairing token.
    """
    if method != "POST":
        return _error(405, "method_not_allowed")
    if pairing is None:
        return _error(404, "pairing_unavailable")
    data = parse_json_body(body)
    if not isinstance(data, dict):
        return _error(400, "invalid_json")
    code = data.get("code")
    if not is_pair_code(code):
        return _error(400, PAIR_BAD_FORMAT)
    result, left = pairing.redeem(code)
    if result == PAIR_OK:
        if not token:
            return _error(500, "server_error")
        return 200, {
            "ok": True,
            "token": token,
            "version": VERSION,
            "server": getattr(backend, "name", "PC"),
        }
    obj = {"ok": False, "error": result}
    if result == PAIR_INVALID:
        obj["attemptsLeft"] = left
    return 403, obj


def _dispatch_post(backend, route, data):
    if route == "/api/mouse/move":
        dx = _num(data.get("dx"))
        dy = _num(data.get("dy"))
        backend.move(dx, dy)
        return 200, {"ok": True}
    if route == "/api/mouse/click":
        button = data.get("button", "left")
        if button not in ("left", "right"):
            raise ValueError("bad_button")
        count = data.get("count", 1)
        if isinstance(count, bool) or not isinstance(count, int) or not 1 <= count <= 3:
            raise ValueError("bad_count")
        backend.click(button, count)
        return 200, {"ok": True}
    if route == "/api/mouse/button":
        button = data.get("button", "left")
        if button not in ("left", "right"):
            raise ValueError("bad_button")
        state = data.get("state")
        if state not in ("down", "up"):
            raise ValueError("bad_state")
        backend.button(button, state)
        return 200, {"ok": True}
    if route == "/api/mouse/scroll":
        dx = _num(data.get("dx"))
        dy = _num(data.get("dy"))
        backend.scroll(dx, dy)
        return 200, {"ok": True}
    if route == "/api/mouse/zoom":
        # Pinch-to-zoom on the phone → Ctrl + mouse wheel on the PC (one notch per step).
        raw = data.get("delta")
        if isinstance(raw, bool) or not isinstance(raw, (int, float)):
            raise ValueError("bad_delta")
        value = float(raw)
        if math.isnan(value) or math.isinf(value):
            raise ValueError("bad_delta")
        steps = int(max(-MAX_ZOOM_STEPS, min(MAX_ZOOM_STEPS, round(value))))
        if steps == 0:
            raise ValueError("bad_delta")
        backend.zoom(steps)
        return 200, {"ok": True}
    if route == "/api/key":
        action = data.get("action")
        if action == "type":
            text = _text(data.get("text"))
            if not text:
                return _error(400, "bad_text")
            backend.type_text(text)
            return 200, {"ok": True}
        # v0.0.4: modifier combos ("combo:ctrl+shift+t") are validated part by part instead of
        # being listed one by one; anything outside the modifier / key tables is refused. A
        # non-string action (e.g. a JSON array) is refused before the set membership test,
        # which used to raise TypeError and answer 500 instead of 400 bad_action.
        if not isinstance(action, str) or (
            action not in KEY_ACTIONS and not is_valid_combo_action(action)
        ):
            raise ValueError("bad_action")
        backend.key(action)
        return 200, {"ok": True}
    if route == "/api/media":
        action = data.get("action")
        if not isinstance(action, str) or action not in MEDIA_ACTIONS:
            raise ValueError("bad_action")
        backend.media(action)
        return 200, {"ok": True}
    if route == "/api/volume":
        value = data.get("value")
        if isinstance(value, bool) or not isinstance(value, (int, float)):
            raise ValueError("bad_value")
        f = float(value)
        if math.isnan(f) or math.isinf(f):
            raise ValueError("bad_value")
        v = int(round(f))
        if not 0 <= v <= 100:
            raise ValueError("bad_value")
        backend.volume(v)
        return 200, {"ok": True}
    if route == "/api/clipboard":
        op = data.get("op")
        if op == "set":
            text = _text(data.get("text"))
            backend.clipboard_set(text)
            return 200, {"ok": True, "length": len(text)}
        if op == "get":
            # v0.0.4: a PC clipboard can hold megabytes (a copied log, a whole document). Cap the
            # reply at MAX_TEXT_CHARS so one tap cannot push a huge JSON body at the phone, and
            # tell the caller it was cut instead of silently returning a half-read reply.
            text = backend.clipboard_get()
            if not isinstance(text, str):
                text = ""
            # v0.1.12: a Windows clipboard read can carry a lone UTF-16 surrogate (an unpaired
            # half of an emoji). json.dumps(ensure_ascii=False) would encode it to invalid UTF-8,
            # which the server replaces with U+FFFD — drop the lone half here instead so the
            # phone gets clean text.
            text = _drop_lone_surrogates(text)
            truncated = len(text) > MAX_TEXT_CHARS
            if truncated:
                text = text[:MAX_TEXT_CHARS]
            return 200, {"ok": True, "text": text, "truncated": truncated}
        raise ValueError("bad_op")
    if route == "/api/openurl":
        raw = data.get("url")
        url = normalize_open_url(raw)
        if url is None:
            return _error(400, "invalid_url_scheme")
        backend.open_url(url)
        return 200, {"ok": True}
    if route == "/api/power":
        action = data.get("action")
        if not isinstance(action, str) or action not in POWER_ACTIONS:
            raise ValueError("bad_action")
        # Strict boolean: only JSON true confirms. "true", 1, [1] and friends are all refused.
        confirm = data.get("confirm")
        if action in DESTRUCTIVE_POWER and not (isinstance(confirm, bool) and confirm is True):
            return _error(400, "confirmation_required")
        backend.power(action)
        return 200, {"ok": True}
    return _error(404, "not_found")


def parse_json_body(body):
    if body is None:
        return None
    if isinstance(body, (bytes, bytearray)):
        if len(body) > MAX_BODY_BYTES:
            return None
        try:
            # v0.0.6: accept UTF-8 with or without a charset label in Content-Type (the PWA
            # sends plain "application/json") and tolerate a leading UTF-8 BOM as well.
            body = body.decode("utf-8")
        except UnicodeDecodeError:
            return None
    if not isinstance(body, str):
        return None
    if body.startswith("\ufeff"):
        body = body[1:]
    try:
        return json.loads(body)
    except (ValueError, RecursionError):
        # Deeply nested arrays/objects raise RecursionError, which is not a ValueError; without
        # this the request thread died and the client saw a dropped connection instead of 400.
        return None


def header_get(headers, name):
    """Case-insensitive header lookup for plain dicts and BaseHTTPRequestHandler headers."""
    if headers is None:
        return None
    value = headers.get(name)
    if value is not None:
        return value
    lower = name.lower()
    try:
        for key, val in headers.items():
            if key.lower() == lower:
                return val
    except Exception:
        pass
    return None


def is_lan_host(host):
    """True for loopback, private (RFC 1918 / IPv6 ULA), link-local or mDNS LAN names.

    v0.0.4: uses :mod:`ipaddress` so IPv6 forms are classified too (``::1``, ``fe80::…``,
    ``fd00::…``/``fc00::…`` ULA, IPv4-mapped ``::ffff:192.168.0.5``) instead of the four-octet
    string split that answered False for every IPv6 address.
    """
    if not host:
        return False
    h = str(host).strip().lower()
    if not h:
        return False
    if h == "localhost" or h.endswith(".local") or h.endswith(".lan"):
        return True
    text = h[1:-1] if h.startswith("[") and h.endswith("]") else h
    if "%" in text:
        text = text.split("%", 1)[0]
    try:
        ip = ipaddress.ip_address(text)
    except ValueError:
        return False
    if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped is not None:
        ip = ip.ipv4_mapped
    return bool(ip.is_loopback or ip.is_private or ip.is_link_local)


def default_config_path():
    """Per-user config file (token) for the server."""
    if sys.platform == "win32":
        base = os.environ.get("APPDATA") or os.path.expanduser("~")
        return os.path.join(base, "PadRemote", "config.json")
    base = os.environ.get("XDG_CONFIG_HOME") or os.path.join(os.path.expanduser("~"), ".config")
    return os.path.join(base, "PadRemote", "config.json")
