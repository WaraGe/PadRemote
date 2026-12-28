# SPDX-License-Identifier: GPL-3.0-only
"""Windows input backend for PadRemote (ctypes + Win32 user32, zero third-party packages).

The ctypes ``INPUT`` structures use fixed-width integer types (``c_int32`` / ``c_uint32`` /
``c_uint16`` / ``c_size_t``) instead of ``ctypes.wintypes`` so the exact memory layout is the same
on every platform and is verified by the tests: on 64-bit Windows CPython ``sizeof(INPUT)`` must be
40 bytes (4-byte ``type`` + 4 bytes padding + 32-byte union with 8-byte alignment, because
``MOUSEINPUT.dwExtraInfo`` is ``ULONG_PTR``), and 28 bytes on 32-bit Windows. ``SendInput``
silently rejects a buffer whose ``cbSize`` is wrong, so the module refuses to load if the layout
does not match the pointer size.

The actual Win32 DLL calls are bound only on Windows. Off Windows the module still imports (the
HTTP server runs with the unsupported backend) and the tests drive ``WindowsBackend`` against
recording fake user32/kernel32/powrprof objects to verify the marshalling, key combos, UTF-16
surrogate pairs, clipboard ownership and zoom.
"""

import ctypes
import ipaddress
import json
import os
import socket
import subprocess
import sys
import threading
import time
import webbrowser

from padremote_core import (
    BackendError,
    BackendUnavailable,
    is_ipv6_host,
    is_valid_open_url,
    is_virtual_adapter,
    parse_combo_action,
)

IS_WINDOWS = sys.platform == "win32"

# Virtual-key codes (WinUser.h).
VK = {
    "backspace": 0x08,
    "tab": 0x09,
    "enter": 0x0D,
    "shift": 0x10,
    "control": 0x11,
    "alt": 0x12,
    "esc": 0x1B,
    "space": 0x20,
    "pageup": 0x21,
    "pagedown": 0x22,
    "end": 0x23,
    "home": 0x24,
    "left": 0x25,
    "up": 0x26,
    "right": 0x27,
    "down": 0x28,
    "delete": 0x2E,
    "win": 0x5B,
    **{chr(c): 0x41 + (c - ord("a")) for c in range(ord("a"), ord("z") + 1)},
    **{str(d): 0x30 + d for d in range(10)},
    "f4": 0x73, "f5": 0x74, "f11": 0x7A, "f12": 0x7B,
    "mute": 0xAD, "vol_down": 0xAE, "vol_up": 0xAF,
    "next": 0xB0, "prev": 0xB1, "stop": 0xB2, "play_pause": 0xB3,
}

# v0.0.4: modifier key names released by the "release_modifiers" action (stuck-modifier cleanup).
MODIFIER_NAMES = ("shift", "control", "alt", "win")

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
    # v0.0.2 quick shortcuts for watching movies / webtoons on the PC
    "f11": ["f11"],
    "ctrl_w": ["control", "w"],
    "ctrl_shift_t": ["control", "shift", "t"],
    "alt_f4": ["alt", "f4"],
    # v0.0.3 playback preset: YouTube/Netflix M toggles mute (Space and arrows already mapped)
    "m": ["m"],
    # v0.0.4: release every modifier key on the PC (clears Ctrl/Alt/Shift/Win left down)
    "release_modifiers": list(MODIFIER_NAMES),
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
WHEEL_DELTA = 120
MAX_ZOOM_STEPS = 10
MAX_INPUTS_PER_SEND = 64
# Upper bound for one clipboard read (code units): the core layer caps replies at 200000 chars
# anyway; this guard only stops a malformed (non-NUL-terminated) clipboard block from running
# off the end of its memory.
MAX_CLIPBOARD_UNITS = 400000

CF_UNICODETEXT = 13
GMEM_MOVEABLE = 0x0002
HWND_BROADCAST = 0xFFFF
WM_SYSCOMMAND = 0x0112
SC_MONITORPOWER = 0xF170
SMTO_ABORTIFHUNG = 0x0002


# ---- Win32 INPUT layout (identical on Windows and in the Linux unit tests) -------------------

ULONG_PTR = ctypes.c_size_t


class MOUSEINPUT(ctypes.Structure):
    _fields_ = [
        ("dx", ctypes.c_int32),
        ("dy", ctypes.c_int32),
        ("mouseData", ctypes.c_uint32),
        ("dwFlags", ctypes.c_uint32),
        ("time", ctypes.c_uint32),
        ("dwExtraInfo", ULONG_PTR),
    ]


class KEYBDINPUT(ctypes.Structure):
    _fields_ = [
        ("wVk", ctypes.c_uint16),
        ("wScan", ctypes.c_uint16),
        ("dwFlags", ctypes.c_uint32),
        ("time", ctypes.c_uint32),
        ("dwExtraInfo", ULONG_PTR),
    ]


class HARDWAREINPUT(ctypes.Structure):
    _fields_ = [
        ("uMsg", ctypes.c_uint32),
        ("wParamL", ctypes.c_uint16),
        ("wParamH", ctypes.c_uint16),
    ]


class _INPUTUNION(ctypes.Union):
    _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT), ("hi", HARDWAREINPUT)]


class INPUT(ctypes.Structure):
    _fields_ = [("type", ctypes.c_uint32), ("union", _INPUTUNION)]


# x64: type(4) + pad(4) + union(32, aligned 8) = 40. x86: type(4) + union(24, aligned 4) = 28.
EXPECTED_INPUT_SIZE = 40 if ctypes.sizeof(ctypes.c_void_p) == 8 else 28
if ctypes.sizeof(INPUT) != EXPECTED_INPUT_SIZE:
    raise ImportError(
        "PadRemote: INPUT size is %d, expected %d for this platform"
        % (ctypes.sizeof(INPUT), EXPECTED_INPUT_SIZE)
    )
if ctypes.sizeof(MOUSEINPUT) != (32 if ctypes.sizeof(ctypes.c_void_p) == 8 else 24):
    raise ImportError("PadRemote: MOUSEINPUT layout mismatch")
if ctypes.sizeof(KEYBDINPUT) != (24 if ctypes.sizeof(ctypes.c_void_p) == 8 else 16):
    raise ImportError("PadRemote: KEYBDINPUT layout mismatch")


# Win32 DLL handles: bound only on Windows; tests replace them with recording fakes.
_user32 = None
_kernel32 = None
_powrprof = None


def _bind_win32():
    """Declares argtypes/restypes for every Win32 call so 64-bit pointers are never truncated."""
    global _user32, _kernel32, _powrprof
    from ctypes import wintypes

    user32 = ctypes.WinDLL("user32", use_last_error=True)
    kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
    powrprof = ctypes.WinDLL("powrprof", use_last_error=True)

    user32.SendInput.argtypes = [wintypes.UINT, ctypes.POINTER(INPUT), ctypes.c_int]
    user32.SendInput.restype = wintypes.UINT
    user32.keybd_event.argtypes = [wintypes.BYTE, wintypes.BYTE, wintypes.DWORD, ULONG_PTR]
    user32.keybd_event.restype = None

    kernel32.GlobalAlloc.argtypes = [wintypes.UINT, ctypes.c_size_t]
    kernel32.GlobalAlloc.restype = ctypes.c_void_p
    kernel32.GlobalLock.argtypes = [ctypes.c_void_p]
    kernel32.GlobalLock.restype = ctypes.c_void_p
    kernel32.GlobalUnlock.argtypes = [ctypes.c_void_p]
    kernel32.GlobalUnlock.restype = wintypes.BOOL
    kernel32.GlobalFree.argtypes = [ctypes.c_void_p]
    kernel32.GlobalFree.restype = ctypes.c_void_p
    kernel32.GlobalSize.argtypes = [ctypes.c_void_p]
    kernel32.GlobalSize.restype = ctypes.c_size_t

    user32.OpenClipboard.argtypes = [ctypes.c_void_p]
    user32.OpenClipboard.restype = wintypes.BOOL
    user32.CloseClipboard.argtypes = []
    user32.CloseClipboard.restype = wintypes.BOOL
    user32.EmptyClipboard.argtypes = []
    user32.EmptyClipboard.restype = wintypes.BOOL
    user32.GetClipboardData.argtypes = [wintypes.UINT]
    user32.GetClipboardData.restype = ctypes.c_void_p
    user32.SetClipboardData.argtypes = [wintypes.UINT, ctypes.c_void_p]
    user32.SetClipboardData.restype = ctypes.c_void_p

    user32.SendMessageTimeoutW.argtypes = [
        ctypes.c_void_p,
        wintypes.UINT,
        ctypes.c_size_t,
        ctypes.c_ssize_t,
        wintypes.UINT,
        wintypes.UINT,
        ctypes.POINTER(ctypes.c_size_t),
    ]
    user32.SendMessageTimeoutW.restype = ctypes.c_ssize_t
    user32.LockWorkStation.argtypes = []
    user32.LockWorkStation.restype = wintypes.BOOL

    powrprof.SetSuspendState.argtypes = [wintypes.BOOLEAN, wintypes.BOOLEAN, wintypes.BOOLEAN]
    powrprof.SetSuspendState.restype = wintypes.BOOLEAN

    _user32 = user32
    _kernel32 = kernel32
    _powrprof = powrprof


if IS_WINDOWS:
    _bind_win32()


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
    zoom = _unsupported
    key = _unsupported
    type_text = _unsupported
    media = _unsupported
    volume = _unsupported
    clipboard_set = _unsupported
    clipboard_get = _unsupported
    open_url = _unsupported
    power = _unsupported


def utf16_units(text):
    """UTF-16 code units of ``text`` (Korean syllable = 1 unit, emoji = a surrogate pair).

    v0.0.5: lone surrogates (e.g. a JSON ``\\ud800`` escape) are replaced with U+FFFD instead
    of being sent as an invalid UTF-16 code unit to ``SendInput``.
    """
    raw = (text or "").encode("utf-16-le", "replace")
    return [raw[i] | (raw[i + 1] << 8) for i in range(0, len(raw), 2)]


def read_utf16z(ptr, max_units=None):
    """Reads a NUL-terminated UTF-16LE string from the raw address ``ptr`` (GlobalLock memory).

    Reads 16-bit code units explicitly instead of ``ctypes.wstring_at`` so it does not depend on
    the host's ``wchar_t`` width (2 bytes on Windows, 4 bytes on Linux) and handles surrogate
    pairs (emoji) exactly as the Windows clipboard stores them.

    v0.0.4: ``max_units`` bounds the scan. A handle whose text was not NUL-terminated (another
    app writing a malformed CF_UNICODETEXT) used to make this loop walk past the end of the
    block until it hit an unmapped page and crashed the server.
    """
    units = []
    i = 0
    cap = MAX_CLIPBOARD_UNITS if max_units is None else max(0, int(max_units))
    while i < cap:
        unit = ctypes.c_uint16.from_address(ptr + i * 2).value
        if unit == 0:
            break
        units.append(unit)
        i += 1
    raw = bytearray()
    for u in units:
        raw.append(u & 0xFF)
        raw.append((u >> 8) & 0xFF)
    return raw.decode("utf-16-le", "replace")


def wheel_data(delta):
    """MOUSEINPUT.mouseData for a signed wheel delta (two's-complement DWORD)."""
    return int(delta) & 0xFFFFFFFF


class WindowsBackend(UnsupportedBackend):
    """Real mouse / keyboard / clipboard / media / power control with Win32 ctypes."""

    platform_name = "windows"

    def __init__(self):
        super().__init__()
        self._frac_x = 0.0
        self._frac_y = 0.0
        self._volume = 50
        # v0.0.6: the HTTP server is threaded, so a combo: key sequence and a concurrent
        # release_modifiers() (or another combo / click / zoom hold) used to interleave their
        # SendInput calls: release_modifiers could lift Ctrl while a combo still had it held,
        # and the combo's release loop could lift a key another request just pressed. One
        # re-entrant lock serializes every multi-event input sequence (and the fractional
        # move / volume state) across request threads.
        # v0.0.7 deadlock audit: _input_lock is an RLock and the only lock this backend takes
        # (clipboard calls use the OS clipboard lock outside it), so there is no lock-order
        # cycle; key("release_modifiers") re-enters it from release_modifiers() on the same
        # thread, which the RLock allows. The real hazard was holding it too long: type_text()
        # covered the whole text (up to 200,000 chars + a sleep per newline) and volume() up to
        # 50 taps (~1 s) under the lock, so other requests waited past the phone's 3.5 s read
        # timeout and looked deadlocked. Both now take the lock per SendInput batch / per tap.
        self._input_lock = threading.RLock()
        # v0.0.9: volume changes are serialized per call so two concurrent requests (e.g. 90 and
        # 10) cannot interleave their up/down taps and leave _volume disagreeing with what the
        # PC actually received. Only volume() takes this lock, always before _input_lock, so
        # there is no lock-order cycle and other input still takes _input_lock per tap.
        self._volume_lock = threading.Lock()
        # v0.1.4: the Windows clipboard is one global resource (OpenClipboard fails while another
        # thread has it open). Clipboard reads/writes from concurrent HTTP request threads are
        # serialized here so one thread never closes the clipboard while another is reading or
        # writing it (and a failed access never leaves it open).
        self._clipboard_lock = threading.Lock()
        try:
            self.name = os.environ.get("COMPUTERNAME") or socket.gethostname() or "PC"
        except Exception:
            self.name = "PC"

    # ---- low level SendInput ------------------------------------------------

    @staticmethod
    def _user32():
        if _user32 is None:
            raise BackendUnavailable("Win32 user32 is not available on this host")
        return _user32

    @staticmethod
    def _kernel32():
        if _kernel32 is None:
            raise BackendUnavailable("Win32 kernel32 is not available on this host")
        return _kernel32

    def _send(self, inputs):
        n = len(inputs)
        if n == 0:
            return
        arr = (INPUT * n)(*inputs)
        sent = self._user32().SendInput(n, arr, ctypes.sizeof(INPUT))
        if sent != n:
            # v0.0.5: include the Win32 error code when available (UIPI=5 means an elevated
            # foreground window refused the input, 87=ERROR_INVALID_PARAMETER).
            try:
                err = int(ctypes.get_last_error())
            except Exception:
                err = 0
            raise BackendError("SendInput sent %d of %d (error %d)" % (sent, n, err))

    @staticmethod
    def _mouse_input(flags, dx=0, dy=0, data=0):
        inp = INPUT(INPUT_MOUSE)
        inp.union.mi = MOUSEINPUT(int(dx), int(dy), wheel_data(data), flags, 0, 0)
        return inp

    @staticmethod
    def _key_input(vk, scan, flags):
        inp = INPUT(INPUT_KEYBOARD)
        inp.union.ki = KEYBDINPUT(int(vk), int(scan), flags, 0, 0)
        return inp

    def _mouse(self, flags, dx=0, dy=0, data=0):
        self._send([self._mouse_input(flags, dx, dy, data)])

    def _vk(self, vk, up=False):
        self._send([self._key_input(vk, 0, KEYEVENTF_KEYUP if up else 0)])

    def _try_keyup(self, vk):
        """Best-effort key-up that never raises (used while unwinding a failed combo).

        v0.1.5: catches BaseException (not only Exception) so an interrupt arriving during the
        unwind cannot skip the remaining key / mouse releases of the same cleanup sweep.
        """
        try:
            self._vk(vk, True)
        except BaseException:
            pass

    def _try_mouse_up(self, up_flag):
        """Best-effort mouse button-up that never raises (v0.1.4, failed click recovery)."""
        try:
            self._mouse(up_flag)
        except BaseException:
            pass

    def _tap(self, vk):
        """Press + release one key; a failed release is retried once so the key is not left down."""
        self._vk(vk, False)
        try:
            time.sleep(0.01)
        except BaseException:
            self._try_keyup(vk)
            raise
        try:
            self._vk(vk, True)
        except Exception:
            # The key-up itself failed (SendInput came back short or the call raised): retry
            # once with the never-raising helper, then re-raise (v0.1.1: any Exception, not
            # only BackendError, so an OSError / ctypes error cannot leave the key down).
            self._try_keyup(vk)
            raise

    def _press(self, vk):
        self._tap(vk)

    def _combo(self, names):
        """Presses every key in order, taps the last one and releases everything again.

        v0.0.4: the release loop runs in ``finally``. Before, a short SendInput mid-combo (e.g. a
        foreground window that refuses input) raised before the reversed release loop, leaving
        Ctrl / Alt / Shift held down on the PC until the user pressed and released them by hand.
        v0.1.1: every key-up is attempted even when one of them raises something other than
        BackendError (an OSError from ctypes, a BackendUnavailable, …). The old loop caught only
        BackendError, so such an exception escaped the finally and skipped the release of the
        modifiers still held.
        """
        vks = [VK[n] for n in names]
        pressed = []
        release_failed = False
        try:
            for vk in vks:
                self._vk(vk, False)
                pressed.append(vk)
            time.sleep(0.01)
        finally:
            while pressed:
                vk = pressed.pop()
                try:
                    self._vk(vk, True)
                except Exception:
                    release_failed = True
                    self._try_keyup(vk)
            if release_failed:
                # A release failed: sweep every key of the combo once more, best effort.
                for vk in reversed(vks):
                    self._try_keyup(vk)

    def _hold(self, vk, body):
        """Runs ``body`` with ``vk`` held down and always releases it afterwards."""
        self._vk(vk, False)
        try:
            body()
        finally:
            try:
                self._vk(vk, True)
            except Exception:
                # v0.1.1: any Exception (not only BackendError) still gets the best-effort retry.
                self._try_keyup(vk)

    def release_modifiers(self):
        """Sends key-up for Shift, Ctrl, Alt and Win (the PC-side stuck-modifier cleanup).

        v0.0.5: every modifier gets its key-up attempt (with one retry) even when an earlier
        release fails; the first failure used to abort the loop and leave the remaining
        modifiers held down. v0.1.1: a failure is any Exception (not only BackendError), so an
        OSError / ctypes error on Shift no longer skips Ctrl, Alt and Win; the first error text
        is included in the BackendError raised after all four have been tried.
        """
        failed = []
        first_error = None
        with self._input_lock:
            for name in MODIFIER_NAMES:
                vk = VK[name]
                try:
                    self._vk(vk, True)
                except Exception as exc:
                    if first_error is None:
                        first_error = exc
                    try:
                        self._vk(vk, True)
                    except Exception:
                        failed.append(name)
        if failed:
            detail = ": %s" % first_error if first_error is not None else ""
            raise BackendError("release_modifiers failed: " + ",".join(failed) + detail)

    # ---- mouse --------------------------------------------------------------

    def move(self, dx, dy):
        # Relative MOUSE_MOVE through SendInput is in raw mouse counts: it is independent of the
        # display DPI setting and works on negative multi-monitor coordinates without clamping.
        with self._input_lock:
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
        """Presses and releases the button ``count`` times; a failed click still lifts it.

        v0.1.4: a short SendInput or an OSError on the button-up (or an interrupt during the
        hold) used to leave the mouse button held down on the PC — a stuck drag. The button-up
        is now attempted in the unwind (with one best-effort retry) before the error propagates,
        like the keyboard's _tap keeps key-up paired.
        """
        down = MOUSE_LEFT_DOWN if button == "left" else MOUSE_RIGHT_DOWN
        up = MOUSE_LEFT_UP if button == "left" else MOUSE_RIGHT_UP
        with self._input_lock:
            for _ in range(count):
                self._mouse(down)
                try:
                    time.sleep(0.01)
                    self._mouse(up)
                except BaseException:
                    self._try_mouse_up(up)
                    raise
                time.sleep(0.06)

    def button(self, button, state):
        with self._input_lock:
            if button == "left":
                self._mouse(MOUSE_LEFT_DOWN if state == "down" else MOUSE_LEFT_UP)
            else:
                self._mouse(MOUSE_RIGHT_DOWN if state == "down" else MOUSE_RIGHT_UP)

    def scroll(self, dx, dy):
        wheel = int(round(dy))
        horiz = int(round(dx))
        with self._input_lock:
            if wheel:
                self._mouse(MOUSE_WHEEL, 0, 0, wheel)
            if horiz:
                self._mouse(MOUSE_HWHEEL, 0, 0, horiz)

    def zoom(self, delta):
        """Pinch zoom: hold Ctrl, turn the wheel ``delta`` notches (positive = zoom in)."""
        steps = int(delta)
        if steps == 0:
            return
        steps = max(-MAX_ZOOM_STEPS, min(MAX_ZOOM_STEPS, steps))
        # Ctrl is always released, even when the wheel call raises (v0.0.4: retried + swallowed).
        with self._input_lock:
            self._hold(VK["control"], lambda: self._mouse(MOUSE_WHEEL, 0, 0, WHEEL_DELTA * steps))

    # ---- keyboard -----------------------------------------------------------

    def key(self, action):
        with self._input_lock:
            if action == "release_modifiers":
                self.release_modifiers()
                return
            names = None
            if isinstance(action, str) and action.startswith("combo:"):
                # v0.0.4 modifier combos: "combo:ctrl+shift+t" → ["control", "shift", "t"].
                names = parse_combo_action(action)
                if not names:
                    raise BackendError("unknown key action")
            if names is None:
                names = KEY_ACTIONS.get(action)
            if not names:
                raise BackendError("unknown key action")
            if len(names) == 1:
                self._press(VK[names[0]])
            else:
                self._combo(names)

    def type_text(self, text):
        # Unicode SendInput: each UTF-16 code unit is sent as KEYEVENTF_UNICODE down/up (a surrogate
        # pair is two consecutive units, which Windows composes into one emoji), batched into
        # SendInput calls of at most MAX_INPUTS_PER_SEND events. Newlines become VK_RETURN; tabs
        # become VK_TAB; CR of a CRLF pair is dropped.
        # v0.0.7: the lock is taken per SendInput batch (and per Enter/Tab tap) rather than for
        # the whole text, so a long paste cannot block mouse / keyboard / release_modifiers
        # requests from other threads for seconds. Every batch is still sent atomically.
        pending = []

        def flush():
            if pending:
                with self._input_lock:
                    self._send(pending)
                del pending[:]

        for unit in utf16_units(text):
            if unit == 0x0D:
                continue
            if unit == 0x0A or unit == 0x09:
                flush()
                with self._input_lock:
                    self._press(VK["enter"] if unit == 0x0A else VK["tab"])
                continue
            pending.append(self._key_input(0, unit, KEYEVENTF_UNICODE))
            pending.append(self._key_input(0, unit, KEYEVENTF_UNICODE | KEYEVENTF_KEYUP))
            if len(pending) >= MAX_INPUTS_PER_SEND:
                flush()
        flush()

    # ---- media / volume -----------------------------------------------------

    def media(self, action):
        vk = VK.get(action)
        if not vk:
            raise BackendError("unknown media action")
        with self._input_lock:
            self._press(vk)

    def volume(self, value):
        v = max(0, min(100, int(value)))
        # v0.0.9: one volume change at a time (see _volume_lock); the state read is still under
        # _input_lock and each tap holds _input_lock only for that tap.
        with self._volume_lock:
            self._adjust_volume(v)

    def _adjust_volume(self, v):
        with self._input_lock:
            diff = v - self._volume
            if diff == 0:
                return
            presses = int(round(abs(diff) / 2.0))
            if presses < 1:
                presses = 1
            presses = min(presses, 50)
            step = 2 if diff > 0 else -2
            vk = VK["vol_up"] if diff > 0 else VK["vol_down"]
        done = 0
        try:
            for _ in range(presses):
                # v0.0.7: lock per tap (not for all 50 taps ~1 s); _tap keeps key-up paired.
                with self._input_lock:
                    self._tap(vk)
                done += 1
                time.sleep(0.01)
        finally:
            # v0.0.9: count only the taps actually sent, so a mid-way SendInput failure does not
            # leave _volume claiming a value the PC never reached.
            with self._input_lock:
                if done >= presses:
                    self._volume = v
                else:
                    self._volume = max(0, min(100, self._volume + step * done))

    # ---- clipboard ----------------------------------------------------------

    def _open_clipboard(self):
        """Opens the PC clipboard, retrying briefly while another app holds it (v0.1.4).

        An exception from OpenClipboard itself (a ctypes/OS error) is retried like a False
        return instead of aborting on the first attempt, and reported as BackendError.
        """
        user32 = self._user32()
        last_error = None
        for _ in range(10):
            try:
                if user32.OpenClipboard(None):
                    return
            except Exception as exc:
                last_error = exc
            time.sleep(0.03)
        detail = ": %s" % last_error if last_error is not None else ""
        raise BackendError("OpenClipboard failed" + detail)

    @staticmethod
    def _close_clipboard(user32):
        """Closes the clipboard without masking a pending error and never raises (v0.1.4)."""
        try:
            user32.CloseClipboard()
        except Exception:
            pass

    def clipboard_get(self):
        user32 = self._user32()
        kernel32 = self._kernel32()
        with self._clipboard_lock:
            self._open_clipboard()
            try:
                try:
                    handle = user32.GetClipboardData(CF_UNICODETEXT)
                except Exception as exc:
                    raise BackendError("GetClipboardData failed: %s" % exc)
                if not handle:
                    return ""
                try:
                    ptr = kernel32.GlobalLock(handle)
                except Exception as exc:
                    raise BackendError("GlobalLock failed: %s" % exc)
                if not ptr:
                    return ""
                try:
                    max_units = MAX_CLIPBOARD_UNITS
                    # v0.0.4: bound the NUL scan by the block size when the OS can report it.
                    size_fn = getattr(kernel32, "GlobalSize", None)
                    if size_fn is not None:
                        try:
                            size = int(size_fn(handle) or 0)
                        except Exception:
                            size = 0
                        if size > 0:
                            max_units = min(max_units, size // 2)
                    try:
                        return read_utf16z(ptr, max_units)
                    except Exception as exc:
                        raise BackendError("clipboard read failed: %s" % exc)
                finally:
                    try:
                        kernel32.GlobalUnlock(handle)
                    except Exception:
                        pass
            finally:
                self._close_clipboard(user32)

    def clipboard_set(self, text):
        user32 = self._user32()
        kernel32 = self._kernel32()
        # v0.0.4: "replace" instead of "surrogatepass": a lone surrogate (e.g. from a JSON \\ud800
        # escape) must not be written as invalid UTF-16 into the PC clipboard.
        data = (text or "").encode("utf-16-le", "replace") + b"\x00\x00"
        with self._clipboard_lock:
            try:
                handle = kernel32.GlobalAlloc(GMEM_MOVEABLE, len(data))
            except Exception as exc:
                raise BackendError("GlobalAlloc failed: %s" % exc)
            if not handle:
                raise BackendError("GlobalAlloc failed")
            owned = True  # we must GlobalFree the HGLOBAL unless SetClipboardData takes ownership
            try:
                try:
                    ptr = kernel32.GlobalLock(handle)
                except Exception as exc:
                    raise BackendError("GlobalLock failed: %s" % exc)
                if not ptr:
                    raise BackendError("GlobalLock failed")
                try:
                    ctypes.memmove(ptr, data, len(data))
                except Exception as exc:
                    raise BackendError("clipboard write failed: %s" % exc)
                finally:
                    try:
                        kernel32.GlobalUnlock(handle)
                    except Exception:
                        pass
                self._open_clipboard()
                try:
                    try:
                        if not user32.EmptyClipboard():
                            raise BackendError("EmptyClipboard failed")
                        if not user32.SetClipboardData(CF_UNICODETEXT, handle):
                            raise BackendError("SetClipboardData failed")
                    except BackendError:
                        raise
                    except Exception as exc:
                        raise BackendError("clipboard write failed: %s" % exc)
                    owned = False  # ownership transferred to the clipboard
                finally:
                    self._close_clipboard(user32)
            finally:
                if owned:
                    try:
                        kernel32.GlobalFree(handle)
                    except Exception:
                        pass

    # ---- open URL / power ---------------------------------------------------

    def open_url(self, url):
        # Defense in depth: the core layer already whitelists http/https, re-check before opening.
        if not is_valid_open_url(url):
            raise BackendError("refused non-http(s) URL")
        try:
            opened = webbrowser.open(url, new=2)
        except Exception as exc:
            raise BackendError("could not open the default browser: %s" % exc)
        if not opened:
            raise BackendError("could not open the default browser")

    def power(self, action):
        """Power action with exception-safe error mapping (v0.1.4).

        A ctypes / OSError from the Win32 calls or a missing shutdown tool is reported as a
        BackendError (500 backend_error) instead of a generic server_error, and a sleep or
        screen-off call that raised leaves no partial state behind — the next request is served
        normally.
        """
        if action == "lock":
            try:
                ok = self._user32().LockWorkStation()
            except BackendError:
                raise
            except Exception as exc:
                raise BackendError("LockWorkStation failed: %s" % exc)
            if not ok:
                raise BackendError("LockWorkStation failed")
        elif action == "screen_off":
            try:
                sent = self._user32().SendMessageTimeoutW(
                    HWND_BROADCAST, WM_SYSCOMMAND, SC_MONITORPOWER, 2, SMTO_ABORTIFHUNG, 1000, None
                )
            except BackendError:
                raise
            except Exception as exc:
                raise BackendError("screen_off failed: %s" % exc)
            if not sent:
                raise BackendError("screen_off failed")
        elif action == "sleep":
            powrprof = _powrprof
            if powrprof is None:
                raise BackendUnavailable("Win32 powrprof is not available on this host")
            # SetSuspendState(bHibernate=False, bForce=False, bWakeupEventsDisabled=False):
            # never force — apps that veto sleep (unsaved work, recordings) stay safe.
            try:
                ok = powrprof.SetSuspendState(False, False, False)
            except BackendError:
                raise
            except Exception as exc:
                raise BackendError("SetSuspendState failed: %s" % exc)
            if not ok:
                raise BackendError("SetSuspendState failed")
        elif action == "restart" or action == "shutdown":
            flag = "/r" if action == "restart" else "/s"
            try:
                subprocess.Popen(["shutdown", flag, "/t", "0"], shell=False)
            except (OSError, ValueError) as exc:
                raise BackendError("could not run shutdown: %s" % exc)
        else:
            raise BackendError("unknown power action")


def make_backend():
    """Returns the real Windows backend on Windows, otherwise the unsupported stub."""
    if IS_WINDOWS:
        return WindowsBackend()
    return UnsupportedBackend()


def _route_preferred_ipv4():
    """The IPv4 address the routing table would use for off-host traffic (no packets sent)."""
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
    return ""


def local_ip():
    """Best-effort LAN IPv4 address of this machine (no packets are sent by this UDP connect)."""
    preferred = _route_preferred_ipv4()
    if preferred:
        return preferred
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if ip and not ip.startswith("127."):
                return ip
    except OSError:
        pass
    return "127.0.0.1"


def _windows_adapter_addresses():
    """Windows: Get-NetIPAddress gives every adapter's friendly name and address (v0.1.16)."""
    script = (
        "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8;"
        "$ErrorActionPreference='SilentlyContinue';"
        # v0.1.18 audit: the AddressFamily parameter takes a single value — passing the list
        # "IPv4,IPv6" made Get-NetIPAddress fail every time, so Windows adapter enumeration
        # silently fell back to the host name only. Enumerate all families instead (the parser
        # below accepts IPv4 and IPv6 rows).
        "Get-NetIPAddress | "
        "Select-Object InterfaceAlias,IPAddress,AddressState | ConvertTo-Json -Compress"
    )
    try:
        flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
        proc = subprocess.run(
            ["powershell", "-NoProfile", "-NonInteractive", "-Command", script],
            stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=4,
            creationflags=flags,
        )
        raw = proc.stdout.decode("utf-8", "replace").strip() if proc.stdout else ""
        if not raw:
            return []
        data = json.loads(raw)
    except Exception:
        return []
    if isinstance(data, dict):
        data = [data]
    out = []
    for row in data if isinstance(data, list) else []:
        if not isinstance(row, dict):
            continue
        ip = str(row.get("IPAddress") or "").strip()
        name = str(row.get("InterfaceAlias") or "").strip()
        state = str(row.get("AddressState") or "").strip().lower()
        if state and state not in ("preferred", "deprecated"):
            continue
        out.append({"ip": ip, "adapter": name})
    return out


def _unix_adapter_addresses():
    """Linux/macOS: interface names from if_nameindex + ioctl IPv4 + /proc/net/if_inet6."""
    out = []
    try:
        interfaces = socket.if_nameindex()
    except OSError:
        interfaces = []
    try:
        import fcntl
        import struct
    except ImportError:
        fcntl = None
        struct = None
    if fcntl is not None:
        for _index, name in interfaces:
            try:
                sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
                try:
                    packed = struct.pack("256s", name.encode("utf-8", "replace")[:15])
                    res = fcntl.ioctl(sock.fileno(), 0x8915, packed)  # SIOCGIFADDR
                    ip = socket.inet_ntoa(res[20:24])
                finally:
                    sock.close()
                if ip:
                    out.append({"ip": ip, "adapter": name})
            except OSError:
                continue
    try:
        with open("/proc/net/if_inet6", "r", encoding="ascii") as handle:
            for line in handle:
                parts = line.split()
                if len(parts) < 6:
                    continue
                hex_addr, scope, dev = parts[0], parts[3], parts[5]
                if scope == "10" or hex_addr.lower().startswith("fe80"):
                    continue  # loopback / link-local (needs a zone id)
                try:
                    full = ":".join(hex_addr[i:i + 4] for i in range(0, 32, 4))
                    ip = str(ipaddress.IPv6Address(full))
                except ValueError:
                    continue
                out.append({"ip": ip, "adapter": dev})
    except OSError:
        pass
    return out


def _hostname_addresses():
    out = []
    try:
        infos = socket.getaddrinfo(socket.gethostname(), None)
    except OSError:
        return out
    for info in infos:
        try:
            ip = str(info[4][0])
        except (IndexError, TypeError):
            continue
        out.append({"ip": ip, "adapter": "이 PC"})
    return out


def lan_addresses():
    """Every non-loopback address of this PC with its adapter name, best effort (v0.1.16).

    Returns ``[{"ip": ..., "adapter": ...}, ...]`` with the route-preferred address first so
    the console banner and /setup page can show a user with several adapters (Wi-Fi, Ethernet,
    VPN, WSL/vEthernet) which address to use. Never raises; falls back to the hostname lookup.

    v0.1.17: physical adapters are ordered before virtual / VPN adapters (Docker, vEthernet /
    WSL, VMware, VirtualBox, Tailscale, WireGuard, tun/tap …) and a route-preferred address on
    a virtual adapter is not put first — the phone on the same Wi-Fi can rarely reach those.
    """
    raw = []
    try:
        raw = _windows_adapter_addresses() if IS_WINDOWS else _unix_adapter_addresses()
    except Exception:
        raw = []
    if not raw:
        try:
            raw = _hostname_addresses()
        except Exception:
            raw = []
    out = []
    seen = set()
    for item in raw:
        if isinstance(item, dict):
            ip = str(item.get("ip") or "").strip()
            adapter = str(item.get("adapter") or "").strip()[:80]
        else:
            ip = str(item or "").strip()
            adapter = ""
        if "%" in ip:
            ip = ip.split("%", 1)[0]
        try:
            parsed = ipaddress.ip_address(ip)
        except ValueError:
            continue
        if isinstance(parsed, ipaddress.IPv6Address) and parsed.ipv4_mapped is not None:
            parsed = parsed.ipv4_mapped
        if parsed.is_loopback or parsed.is_unspecified or parsed.is_multicast or parsed.is_link_local:
            continue
        key = str(parsed)
        if key in seen:
            continue
        seen.add(key)
        out.append({"ip": key, "adapter": adapter})
    # v0.1.17: physical adapters first (stable), virtual/VPN adapters after them.
    out.sort(key=lambda row: 1 if is_virtual_adapter(row.get("adapter")) else 0)
    try:
        preferred = _route_preferred_ipv4()
    except Exception:
        preferred = ""
    if preferred:
        try:
            preferred = str(ipaddress.ip_address(preferred))
        except ValueError:
            preferred = ""
    if preferred:
        for i, item in enumerate(out):
            if item["ip"] == preferred:
                if is_virtual_adapter(item.get("adapter")):
                    # A virtual/VPN route address is listed, but a physical IPv4 address (when
                    # there is one) takes the preferred slot instead.
                    for j, cand in enumerate(out):
                        if not is_virtual_adapter(cand.get("adapter")) and not is_ipv6_host(cand["ip"]):
                            out.insert(0, out.pop(j))
                            break
                else:
                    out.insert(0, out.pop(i))
                break
        else:
            out.insert(0, {"ip": preferred, "adapter": "기본 어댑터"})
    return out
