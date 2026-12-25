# SPDX-License-Identifier: GPL-3.0-only
"""Windows input backend for PadRemote (ctypes + Win32 user32, zero third-party packages).

Only imported for its classes; the ctypes declarations are created lazily on Windows so the
module can be imported (and the HTTP server exercised with the unsupported backend) on any OS.
Every call is best-effort: a failed Win32 call raises BackendError and the API answers 500.
"""

import os
import socket
import subprocess
import sys
import time
import webbrowser

from padremote_core import BackendError, BackendUnavailable, is_valid_open_url

IS_WINDOWS = sys.platform == "win32"

# Virtual-key codes (WinUser.h).
VK = {
    "backspace": 0x08,
    "tab": 0x09,
    "enter": 0x0D,
    "esc": 0x1B,
    "space": 0x20,
    "left": 0x25,
    "up": 0x26,
    "right": 0x27,
    "down": 0x28,
    "delete": 0x2E,
    "win": 0x5B,
    "control": 0x11,
    "alt": 0x12,
    "a": 0x41, "c": 0x43, "d": 0x44, "s": 0x53, "v": 0x56, "z": 0x5A,
    "mute": 0xAD, "vol_down": 0xAE, "vol_up": 0xAF,
    "next": 0xB0, "prev": 0xB1, "stop": 0xB2, "play_pause": 0xB3,
}

KEY_ACTIONS = {
    "enter": ["enter"],
    "esc": ["esc"],
    "backspace": ["backspace"],
    "delete": ["delete"],
    "tab": ["tab"],
    "space": ["space"],
    "win": ["win"],
    "alt_tab": ["alt", "tab"],
    "ctrl_c": ["control", "c"],
    "ctrl_v": ["control", "v"],
    "ctrl_a": ["control", "a"],
    "ctrl_z": ["control", "z"],
    "ctrl_s": ["control", "s"],
    "arrow_up": ["up"],
    "arrow_down": ["down"],
    "arrow_left": ["left"],
    "arrow_right": ["right"],
    "show_desktop": ["win", "d"],
    "copy": ["control", "c"],
    "paste": ["control", "v"],
}

MOUSE_LEFT_DOWN = 0x0002
MOUSE_LEFT_UP = 0x0004
MOUSE_RIGHT_DOWN = 0x0008
MOUSE_RIGHT_UP = 0x0010
MOUSE_WHEEL = 0x0800
MOUSE_HWHEEL = 0x01000
MOUSE_MOVE = 0x0001
KEYEVENTF_KEYUP = 0x0002
KEYEVENTF_UNICODE = 0x0004
INPUT_MOUSE = 0
INPUT_KEYBOARD = 1

CF_UNICODETEXT = 13
GMEM_MOVEABLE = 0x0002
HWND_BROADCAST = 0xFFFF
WM_SYSCOMMAND = 0x0112
SC_MONITORPOWER = 0xF170
SMTO_ABORTIFHUNG = 0x0002


class UnsupportedBackend:
    """Used off Windows (tests / trying the PWA UI on a dev machine): control calls answer 501."""

    platform_name = "windows" if IS_WINDOWS else ("darwin" if sys.platform == "darwin" else "linux")

    def __init__(self):
        self.name = socket.gethostname() or "PC"
        self._volume = 50

    def _unsupported(self, *_args, **_kwargs):
        raise BackendUnavailable("this host is not Windows; input control is unavailable")

    move = _unsupported
    click = _unsupported
    button = _unsupported
    scroll = _unsupported
    key = _unsupported
    type_text = _unsupported
    media = _unsupported
    volume = _unsupported
    clipboard_set = _unsupported
    clipboard_get = _unsupported
    open_url = _unsupported
    power = _unsupported


if IS_WINDOWS:
    import ctypes
    from ctypes import wintypes

    ULONG_PTR = ctypes.c_size_t

    class MOUSEINPUT(ctypes.Structure):
        _fields_ = [
            ("dx", wintypes.LONG),
            ("dy", wintypes.LONG),
            ("mouseData", wintypes.DWORD),
            ("dwFlags", wintypes.DWORD),
            ("time", wintypes.DWORD),
            ("dwExtraInfo", ULONG_PTR),
        ]

    class KEYBDINPUT(ctypes.Structure):
        _fields_ = [
            ("wVk", wintypes.WORD),
            ("wScan", wintypes.WORD),
            ("dwFlags", wintypes.DWORD),
            ("time", wintypes.DWORD),
            ("dwExtraInfo", ULONG_PTR),
        ]

    class HARDWAREINPUT(ctypes.Structure):
        _fields_ = [
            ("uMsg", wintypes.DWORD),
            ("wParamL", wintypes.WORD),
            ("wParamH", wintypes.WORD),
        ]

    class _INPUTUNION(ctypes.Union):
        _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT), ("hi", HARDWAREINPUT)]

    class INPUT(ctypes.Structure):
        _fields_ = [("type", wintypes.DWORD), ("union", _INPUTUNION)]

    _user32 = ctypes.windll.user32
    _kernel32 = ctypes.windll.kernel32
    _user32.SendInput.argtypes = [wintypes.UINT, ctypes.POINTER(INPUT), ctypes.c_int]
    _user32.SendInput.restype = wintypes.UINT
    _kernel32.GlobalAlloc.argtypes = [wintypes.UINT, ctypes.c_size_t]
    _kernel32.GlobalAlloc.restype = wintypes.HGLOBAL
    _kernel32.GlobalLock.argtypes = [wintypes.HGLOBAL]
    _kernel32.GlobalLock.restype = wintypes.LPVOID
    _kernel32.GlobalUnlock.argtypes = [wintypes.HGLOBAL]
    _user32.GetClipboardData.argtypes = [wintypes.UINT]
    _user32.GetClipboardData.restype = wintypes.HANDLE
    _user32.SetClipboardData.argtypes = [wintypes.UINT, wintypes.HANDLE]
    _user32.SetClipboardData.restype = wintypes.HANDLE
    _user32.keybd_event.argtypes = [wintypes.BYTE, wintypes.BYTE, wintypes.DWORD, ULONG_PTR]


class WindowsBackend(UnsupportedBackend):
    """Real mouse / keyboard / clipboard / media / power control with Win32 ctypes."""

    platform_name = "windows"

    def __init__(self):
        super().__init__()
        self._frac_x = 0.0
        self._frac_y = 0.0
        self._volume = 50
        try:
            self.name = os.environ.get("COMPUTERNAME") or socket.gethostname() or "PC"
        except Exception:
            self.name = "PC"

    # ---- low level SendInput ------------------------------------------------

    def _send(self, inputs):
        n = len(inputs)
        if n == 0:
            return
        arr = (INPUT * n)(*inputs)
        sent = _user32.SendInput(n, arr, ctypes.sizeof(INPUT))
        if sent != n:
            raise BackendError("SendInput sent %d of %d" % (sent, n))

    def _mouse(self, flags, dx=0, dy=0, data=0):
        mi = MOUSEINPUT(int(dx), int(dy), int(data) & 0xFFFFFFFF, flags, 0, 0)
        inp = INPUT(INPUT_MOUSE)
        inp.union.mi = mi
        self._send([inp])

    def _vk(self, vk, up=False):
        ki = KEYBDINPUT(vk, 0, KEYEVENTF_KEYUP if up else 0, 0, 0)
        inp = INPUT(INPUT_KEYBOARD)
        inp.union.ki = ki
        self._send([inp])

    def _press(self, vk):
        self._vk(vk, False)
        time.sleep(0.01)
        self._vk(vk, True)

    def _combo(self, names):
        vks = [VK[n] for n in names]
        for vk in vks:
            self._vk(vk, False)
        time.sleep(0.01)
        for vk in reversed(vks):
            self._vk(vk, True)

    # ---- mouse --------------------------------------------------------------

    def move(self, dx, dy):
        self._frac_x += float(dx)
        self._frac_y += float(dy)
        ix = int(round(self._frac_x))
        iy = int(round(self._frac_y))
        if ix == 0 and iy == 0:
            return
        self._frac_x -= ix
        self._frac_y -= iy
        self._mouse(MOUSE_MOVE, ix, iy)

    def click(self, button, count):
        down = MOUSE_LEFT_DOWN if button == "left" else MOUSE_RIGHT_DOWN
        up = MOUSE_LEFT_UP if button == "left" else MOUSE_RIGHT_UP
        for _ in range(count):
            self._mouse(down)
            time.sleep(0.01)
            self._mouse(up)
            time.sleep(0.06)

    def button(self, button, state):
        if button == "left":
            self._mouse(MOUSE_LEFT_DOWN if state == "down" else MOUSE_LEFT_UP)
        else:
            self._mouse(MOUSE_RIGHT_DOWN if state == "down" else MOUSE_RIGHT_UP)

    def scroll(self, dx, dy):
        wheel = int(round(dy))
        if wheel:
            self._mouse(MOUSE_WHEEL, 0, 0, wheel)
        horiz = int(round(dx))
        if horiz:
            self._mouse(MOUSE_HWHEEL, 0, 0, horiz)

    # ---- keyboard -----------------------------------------------------------

    def key(self, action):
        names = KEY_ACTIONS.get(action)
        if not names:
            raise BackendError("unknown key action")
        if len(names) == 1:
            self._press(VK[names[0]])
        else:
            self._combo(names)

    def type_text(self, text):
        # Unicode SendInput: each UTF-16 code unit is sent as KEYEVENTF_UNICODE down/up.
        # Newlines become VK_RETURN; tabs become VK_TAB.
        units = text.encode("utf-16-le")
        for i in range(0, len(units), 2):
            unit = units[i] | (units[i + 1] << 8)
            if unit == 0x0A:
                self._press(VK["enter"])
                continue
            if unit == 0x0D:
                continue
            if unit == 0x09:
                self._press(VK["tab"])
                continue
            down = KEYBDINPUT(0, unit, KEYEVENTF_UNICODE, 0, 0)
            up = KEYBDINPUT(0, unit, KEYEVENTF_UNICODE | KEYEVENTF_KEYUP, 0, 0)
            a = INPUT(INPUT_KEYBOARD)
            a.union.ki = down
            b = INPUT(INPUT_KEYBOARD)
            b.union.ki = up
            self._send([a, b])

    # ---- media / volume -----------------------------------------------------

    def media(self, action):
        vk = VK.get(action)
        if not vk:
            raise BackendError("unknown media action")
        self._press(vk)

    def volume(self, value):
        v = max(0, min(100, int(value)))
        diff = v - self._volume
        if diff != 0:
            presses = int(round(abs(diff) / 2.0))
            if presses < 1:
                presses = 1
            vk = VK["vol_up"] if diff > 0 else VK["vol_down"]
            for _ in range(min(presses, 50)):
                self._vk(vk, False)
                self._vk(vk, True)
                time.sleep(0.01)
        self._volume = v

    # ---- clipboard ----------------------------------------------------------

    def _open_clipboard(self):
        for _ in range(10):
            if _user32.OpenClipboard(None):
                return
            time.sleep(0.03)
        raise BackendError("OpenClipboard failed")

    def clipboard_get(self):
        self._open_clipboard()
        try:
            handle = _user32.GetClipboardData(CF_UNICODETEXT)
            if not handle:
                return ""
            ptr = _kernel32.GlobalLock(handle)
            if not ptr:
                return ""
            try:
                text = ctypes.wstring_at(ptr)
            finally:
                _kernel32.GlobalUnlock(handle)
            return text
        finally:
            _user32.CloseClipboard()

    def clipboard_set(self, text):
        data = (text or "").encode("utf-16-le") + b"\x00\x00"
        handle = _kernel32.GlobalAlloc(GMEM_MOVEABLE, len(data))
        if not handle:
            raise BackendError("GlobalAlloc failed")
        ptr = _kernel32.GlobalLock(handle)
        if not ptr:
            raise BackendError("GlobalLock failed")
        try:
            ctypes.memmove(ptr, data, len(data))
        finally:
            _kernel32.GlobalUnlock(handle)
        self._open_clipboard()
        try:
            if not _user32.EmptyClipboard():
                raise BackendError("EmptyClipboard failed")
            if not _user32.SetClipboardData(CF_UNICODETEXT, handle):
                raise BackendError("SetClipboardData failed")
            handle = None  # ownership transferred to the clipboard
        finally:
            _user32.CloseClipboard()
            if handle:
                _kernel32.GlobalFree(handle)

    # ---- open URL / power ---------------------------------------------------

    def open_url(self, url):
        # Defense in depth: the core layer already whitelists http/https, re-check before opening.
        if not is_valid_open_url(url):
            raise BackendError("refused non-http(s) URL")
        if not webbrowser.open(url, new=2):
            raise BackendError("could not open the default browser")

    def power(self, action):
        if action == "lock":
            if not _user32.LockWorkStation():
                raise BackendError("LockWorkStation failed")
        elif action == "screen_off":
            _user32.SendMessageTimeoutW(
                HWND_BROADCAST, WM_SYSCOMMAND, SC_MONITORPOWER, 2, SMTO_ABORTIFHUNG, 1000, None
            )
        elif action == "sleep":
            if not ctypes.windll.powrprof.SetSuspendState(False, True, False):
                raise BackendError("SetSuspendState failed")
        elif action == "restart":
            subprocess.Popen(["shutdown", "/r", "/t", "0"], shell=False)
        elif action == "shutdown":
            subprocess.Popen(["shutdown", "/s", "/t", "0"], shell=False)
        else:
            raise BackendError("unknown power action")


def make_backend():
    """Returns the real Windows backend on Windows, otherwise the unsupported stub."""
    if IS_WINDOWS:
        return WindowsBackend()
    return UnsupportedBackend()


def local_ip():
    """Best-effort LAN IPv4 address of this machine (no packets are sent by this UDP connect)."""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        sock.connect(("192.168.0.1", 80))
        ip = sock.getsockname()[0]
        if ip and not ip.startswith("127."):
            return ip
    except OSError:
        pass
    finally:
        sock.close()
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if ip and not ip.startswith("127."):
                return ip
    except OSError:
        pass
    return "127.0.0.1"
