# SPDX-License-Identifier: GPL-3.0-only
"""Dependency-free QR Code encoder for PadRemote's pairing URL (byte mode, ECC level M).

Supports QR versions 1–10 (up to 213 bytes at level M — plenty for
``http://192.168.123.234:8765/?token=<32 hex>``). Pure standard library: no third-party package
is needed on the user's Windows PC. Verification lives in ``tests/test_qr.py`` (decoded with an
independent decoder during development) and in the structural self-tests.
"""

# Version: (ec codewords per block, [(block count, data codewords per block), ...]) for level M.
_TABLE_M = {
    1: (10, [(1, 16)]),
    2: (16, [(1, 28)]),
    3: (26, [(1, 44)]),
    4: (18, [(2, 32)]),
    5: (24, [(2, 43)]),
    6: (16, [(4, 27)]),
    7: (18, [(4, 31)]),
    8: (22, [(2, 38), (2, 39)]),
    9: (22, [(3, 36), (2, 37)]),
    10: (26, [(4, 43), (1, 44)]),
}
_ALIGN = {
    1: [],
    2: [6, 18],
    3: [6, 22],
    4: [6, 26],
    5: [6, 30],
    6: [6, 34],
    7: [6, 22, 38],
    8: [6, 24, 42],
    9: [6, 26, 46],
    10: [6, 28, 50],
}
# Format-information level indicator: L=01, M=00, Q=11, H=10.
_LEVEL_M_BITS = 0

_GF_EXP, _GF_LOG = [], []


def _init_gf():
    if _GF_EXP:
        return
    log = [0] * 256
    exp = [0] * 512
    x = 1
    for i in range(255):
        exp[i] = x
        log[x] = i
        x <<= 1
        if x & 0x100:
            x ^= 0x11D
    for i in range(255, 512):
        exp[i] = exp[i - 255]
    _GF_LOG.extend(log)
    _GF_EXP.extend(exp)


def _gf_mul(a, b):
    if a == 0 or b == 0:
        return 0
    return _GF_EXP[_GF_LOG[a] + _GF_LOG[b]]


def _rs_generator(degree):
    g = [1]
    for i in range(degree):
        root = _GF_EXP[i]
        nxt = [0] * (len(g) + 1)
        for j, c in enumerate(g):
            nxt[j] ^= c
            nxt[j + 1] ^= _gf_mul(c, root)
        g = nxt
    return g


def _rs_remainder(data, ec_len):
    gen = _rs_generator(ec_len)
    rem = [0] * ec_len
    for b in data:
        factor = b ^ rem[0]
        rem = rem[1:] + [0]
        if factor:
            for i in range(ec_len):
                rem[i] ^= _gf_mul(gen[i + 1], factor)
    return rem


def _data_capacity_bits(version):
    ec, groups = _TABLE_M[version]
    total = sum(n * d for n, d in groups)
    return total * 8


def _pick_version(data_len):
    for v in range(1, 11):
        count_bits = 8 if v <= 9 else 16
        need = 4 + count_bits + data_len * 8
        if need <= _data_capacity_bits(v):
            return v
    raise ValueError("data too long for QR versions 1-10 (max 213 bytes)")


def _encode_data_codewords(payload, version):
    bits = []

    def put(value, length):
        for i in range(length - 1, -1, -1):
            bits.append((value >> i) & 1)

    put(0b0100, 4)  # byte mode
    put(len(payload), 8 if version <= 9 else 16)
    for b in payload:
        put(b, 8)
    capacity = _data_capacity_bits(version)
    # Terminator (up to 4 zero bits), byte alignment, then pad codewords.
    term = min(4, capacity - len(bits))
    put(0, term)
    while len(bits) % 8 != 0:
        bits.append(0)
    pad = 0xEC
    while len(bits) < capacity:
        put(pad, 8)
        pad = 0x11 if pad == 0xEC else 0xEC
    codewords = []
    for i in range(0, len(bits), 8):
        b = 0
        for j in range(8):
            b = (b << 1) | bits[i + j]
        codewords.append(b)
    return codewords


def _interleave(codewords, version):
    ec_len, groups = _TABLE_M[version]
    blocks = []
    k = 0
    for count, dc in groups:
        for _ in range(count):
            blocks.append(codewords[k : k + dc])
            k += dc
    eccs = [_rs_remainder(b, ec_len) for b in blocks]
    out = []
    max_dc = max(len(b) for b in blocks)
    for i in range(max_dc):
        for b in blocks:
            if i < len(b):
                out.append(b[i])
    for i in range(ec_len):
        for e in eccs:
            out.append(e[i])
    return out


def _format_bits(mask):
    data = (_LEVEL_M_BITS << 3) | mask
    rem = data
    for _ in range(10):
        rem = (rem << 1) ^ ((rem >> 9) * 0x537)
    return ((data << 10) | rem) ^ 0x5412


def _version_bits(version):
    rem = version
    for _ in range(12):
        rem = (rem << 1) ^ ((rem >> 11) * 0x1F25)
    return (version << 12) | rem


class _Matrix:
    def __init__(self, version):
        self.version = version
        self.size = 17 + 4 * version
        self.mod = [[0] * self.size for _ in range(self.size)]
        self.func = [[False] * self.size for _ in range(self.size)]

    def set_func(self, x, y, dark):
        self.mod[y][x] = 1 if dark else 0
        self.func[y][x] = True

    def draw_function_patterns(self):
        size = self.size
        # Finder patterns + separators.
        for cx, cy in ((3, 3), (size - 4, 3), (3, size - 4)):
            for dy in range(-4, 5):
                for dx in range(-4, 5):
                    x, y = cx + dx, cy + dy
                    if 0 <= x < size and 0 <= y < size:
                        dist = max(abs(dx), abs(dy))
                        self.set_func(x, y, dist != 2 and dist != 4)
        # Alignment patterns.
        pos = _ALIGN[self.version]
        for i, ax in enumerate(pos):
            for j, ay in enumerate(pos):
                if (i == 0 and j == 0) or (i == 0 and j == len(pos) - 1) or (i == len(pos) - 1 and j == 0):
                    continue
                for dy in range(-2, 3):
                    for dx in range(-2, 3):
                        self.set_func(ax + dx, ay + dy, max(abs(dx), abs(dy)) != 1)
        # Timing patterns.
        for i in range(size):
            if not self.func[6][i]:
                self.set_func(i, 6, i % 2 == 0)
            if not self.func[i][6]:
                self.set_func(6, i, i % 2 == 0)
        # Reserve format-information modules (values written per mask later).
        for i in range(0, 6):
            self.set_func(8, i, False)
        self.set_func(8, 7, False)
        self.set_func(8, 8, False)
        self.set_func(7, 8, False)
        for i in range(9, 15):
            self.set_func(14 - i, 8, False)
        for i in range(0, 8):
            self.set_func(size - 1 - i, 8, False)
        for i in range(8, 15):
            self.set_func(8, size - 15 + i, False)
        self.set_func(8, size - 8, True)  # dark module
        if self.version >= 7:
            for i in range(18):
                a = size - 11 + i % 3
                b = i // 3
                self.set_func(a, b, False)
                self.set_func(b, a, False)

    def draw_format(self, mask):
        bits = _format_bits(mask)
        size = self.size
        for i in range(0, 6):
            self.set_func(8, i, (bits >> i) & 1)
        self.set_func(8, 7, (bits >> 6) & 1)
        self.set_func(8, 8, (bits >> 7) & 1)
        self.set_func(7, 8, (bits >> 8) & 1)
        for i in range(9, 15):
            self.set_func(14 - i, 8, (bits >> i) & 1)
        for i in range(0, 8):
            self.set_func(size - 1 - i, 8, (bits >> i) & 1)
        for i in range(8, 15):
            self.set_func(8, size - 15 + i, (bits >> i) & 1)
        self.set_func(8, size - 8, True)

    def draw_version(self):
        if self.version < 7:
            return
        bits = _version_bits(self.version)
        size = self.size
        for i in range(18):
            bit = (bits >> i) & 1
            a = size - 11 + i % 3
            b = i // 3
            self.set_func(a, b, bit)
            self.set_func(b, a, bit)

    def place_data(self, codewords):
        bits = []
        for c in codewords:
            for i in range(7, -1, -1):
                bits.append((c >> i) & 1)
        size = self.size
        idx = 0
        right = size - 1
        while right >= 1:
            if right == 6:
                right = 5
            for vert in range(size):
                for j in range(2):
                    x = right - j
                    upward = ((right + 1) & 2) == 0
                    y = (size - 1 - vert) if upward else vert
                    if not self.func[y][x]:
                        bit = bits[idx] if idx < len(bits) else 0
                        self.mod[y][x] = bit
                        idx += 1
            right -= 2
        return idx


def _mask_condition(mask, x, y):
    if mask == 0:
        return (x + y) % 2 == 0
    if mask == 1:
        return y % 2 == 0
    if mask == 2:
        return x % 3 == 0
    if mask == 3:
        return (x + y) % 3 == 0
    if mask == 4:
        return (x // 3 + y // 2) % 2 == 0
    if mask == 5:
        return (x * y) % 2 + (x * y) % 3 == 0
    if mask == 6:
        return ((x * y) % 2 + (x * y) % 3) % 2 == 0
    return (((x + y) % 2) + (x * y) % 3) % 2 == 0


def apply_mask(matrix, mask):
    """Returns a masked copy of the module grid (function modules are left untouched)."""
    m = _Matrix(matrix.version)
    m.mod = [row[:] for row in matrix.mod]
    m.func = matrix.func
    size = m.size
    for y in range(size):
        for x in range(size):
            if not m.func[y][x] and _mask_condition(mask, x, y):
                m.mod[y][x] ^= 1
    return m


def _penalty(mod):
    size = len(mod)
    score = 0
    # Rule 1: runs of 5+ same-colour modules in a row or column.
    for y in range(size):
        run_color = mod[y][0]
        run_len = 1
        for x in range(1, size):
            if mod[y][x] == run_color:
                run_len += 1
                if run_len == 5:
                    score += 3
                elif run_len > 5:
                    score += 1
            else:
                run_color = mod[y][x]
                run_len = 1
    for x in range(size):
        run_color = mod[0][x]
        run_len = 1
        for y in range(1, size):
            if mod[y][x] == run_color:
                run_len += 1
                if run_len == 5:
                    score += 3
                elif run_len > 5:
                    score += 1
            else:
                run_color = mod[y][x]
                run_len = 1
    # Rule 2: 2x2 blocks of one colour.
    for y in range(size - 1):
        for x in range(size - 1):
            c = mod[y][x]
            if c == mod[y][x + 1] == mod[y + 1][x] == mod[y + 1][x + 1]:
                score += 3
    # Rule 3: finder-like 1:1:3:1:1 pattern with 4 light modules on one side.
    pat1 = [1, 0, 1, 1, 1, 0, 1, 0, 0, 0, 0]
    pat2 = [0, 0, 0, 0, 1, 0, 1, 1, 1, 0, 1]
    for y in range(size):
        row = mod[y]
        for x in range(size - 10):
            seg = row[x : x + 11]
            if seg == pat1 or seg == pat2:
                score += 40
    for x in range(size):
        col = [mod[y][x] for y in range(size)]
        for y in range(size - 10):
            seg = col[y : y + 11]
            if seg == pat1 or seg == pat2:
                score += 40
    # Rule 4: dark/light balance.
    dark = sum(sum(row) for row in mod)
    total = size * size
    percent = dark * 100.0 / total
    score += int(abs(percent - 50.0) // 5) * 10
    return score


def qr_matrix(text):
    """Encodes ``text`` (UTF-8) into a QR module grid. Returns (size, rows of 0/1 ints)."""
    _init_gf()
    if isinstance(text, str):
        payload = text.encode("utf-8")
    else:
        payload = bytes(text)
    version = _pick_version(len(payload))
    codewords = _encode_data_codewords(payload, version)
    interleaved = _interleave(codewords, version)
    base = _Matrix(version)
    base.draw_function_patterns()
    base.draw_version()
    base.place_data(interleaved)
    best = None
    best_score = None
    for mask in range(8):
        cand = apply_mask(base, mask)
        cand.draw_format(mask)
        s = _penalty(cand.mod)
        if best_score is None or s < best_score:
            best_score = s
            best = cand
    return best.size, best.mod


def qr_svg(text, border=4, dark="#0E1014", light="#FFFFFF"):
    """Returns a standalone SVG document (string) drawing the QR code."""
    size, mod = qr_matrix(text)
    full = size + border * 2
    parts = []
    for y in range(size):
        row = mod[y]
        x = 0
        while x < size:
            if row[x]:
                start = x
                while x < size and row[x]:
                    x += 1
                parts.append("M%d %dh%dv1h-%dz" % (start + border, y + border, x - start, x - start))
            else:
                x += 1
    path = "".join(parts)
    return (
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d" width="%d" height="%d" '
        'shape-rendering="crispEdges" role="img" aria-label="PadRemote pairing QR code">'
        '<rect width="%d" height="%d" fill="%s"/><path d="%s" fill="%s"/></svg>'
    ) % (full, full, full * 8, full * 8, full, full, light, path, dark)


def qr_console(text, border=2):
    """Half-block Unicode rendering for a terminal (two module rows per text row)."""
    size, mod = qr_matrix(text)
    full = size + border * 2

    def cell(x, y):
        if x < border or y < border or x >= border + size or y >= border + size:
            return 0
        return mod[y - border][x - border]

    lines = []
    y = 0
    while y < full:
        line = []
        for x in range(full):
            top = cell(x, y)
            bottom = cell(x, y + 1) if y + 1 < full else 0
            if top and bottom:
                line.append("\u2588")
            elif top:
                line.append("\u2580")
            elif bottom:
                line.append("\u2584")
            else:
                line.append(" ")
        lines.append("".join(line))
        y += 2
    return "\n".join(lines)
