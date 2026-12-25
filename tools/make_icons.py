#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Generates PadRemote's five launcher icons and in-app previews (no external assets).

Usage: python3 tools/make_icons.py
Writes res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_<id>[_round|_foreground|_monochrome].png,
res/drawable-nodpi/ic_icon_preview_<id>.png and docs/icon.png.
Requires Pillow (build-time only; the app itself has no dependency).
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
LAYER = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}
S = 2048  # supersampled master


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def vgrad(size, top, bottom):
    im = Image.new("RGB", (1, size))
    px = im.load()
    for y in range(size):
        px[0, y] = lerp(top, bottom, y / max(1, size - 1))
    return im.resize((size, size))


def rounded_trackpad(d, box, color, width, radius):
    d.rounded_rectangle(box, radius=radius, outline=color, width=width)


def draw_classic(size):
    im = vgrad(size, (28, 44, 66), (12, 19, 30)).convert("RGBA")
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    k = size / 1024.0
    rounded_trackpad(d, (232 * k, 212 * k, 792 * k, 812 * k), (245, 249, 255, 255), int(30 * k), int(150 * k))
    d.ellipse((432 * k, 452 * k, 592 * k, 612 * k), fill=(122, 179, 255, 255))
    d.ellipse((478 * k, 498 * k, 546 * k, 566 * k), fill=(12, 22, 38, 255))
    d.rounded_rectangle((330 * k, 690 * k, 694 * k, 724 * k), radius=int(17 * k), fill=(245, 249, 255, 170))
    return Image.alpha_composite(im, layer)


def draw_dark(size):
    im = Image.new("RGBA", (size, size), (11, 12, 14, 255))
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    k = size / 1024.0
    rounded_trackpad(d, (252 * k, 202 * k, 772 * k, 822 * k), (226, 232, 240, 255), int(26 * k), int(150 * k))
    # Pointer arrow inside.
    d.polygon(
        [(452 * k, 392 * k), (452 * k, 648 * k), (520 * k, 588 * k), (574 * k, 690 * k), (624 * k, 664 * k), (568 * k, 562 * k), (654 * k, 556 * k)],
        fill=(226, 232, 240, 255),
    )
    return Image.alpha_composite(im, layer)


def draw_light(size):
    im = Image.new("RGBA", (size, size), (243, 245, 248, 255))
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    k = size / 1024.0
    rounded_trackpad(d, (232 * k, 212 * k, 792 * k, 812 * k), (24, 38, 56, 255), int(30 * k), int(150 * k))
    d.ellipse((432 * k, 452 * k, 592 * k, 612 * k), fill=(27, 95, 168, 255))
    d.rounded_rectangle((330 * k, 690 * k, 694 * k, 724 * k), radius=int(17 * k), fill=(24, 38, 56, 150))
    return Image.alpha_composite(im, layer)


def draw_cursor(size):
    im = vgrad(size, (24, 74, 122), (10, 34, 62)).convert("RGBA")
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    k = size / 1024.0
    d.ellipse((170 * k, 170 * k, 854 * k, 854 * k), outline=(255, 255, 255, 90), width=int(18 * k))
    d.polygon(
        [(372 * k, 248 * k), (372 * k, 762 * k), (484 * k, 654 * k), (576 * k, 846 * k), (668 * k, 802 * k), (574 * k, 612 * k), (722 * k, 600 * k)],
        fill=(255, 255, 255, 255),
    )
    return Image.alpha_composite(im, layer)


def draw_media(size):
    im = vgrad(size, (34, 48, 84), (14, 22, 44)).convert("RGBA")
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    k = size / 1024.0
    # Previous bar + play triangle + next bar.
    d.rounded_rectangle((268 * k, 378 * k, 318 * k, 646 * k), radius=int(16 * k), fill=(180, 206, 255, 255))
    d.polygon([(352 * k, 512 * k), (352 * k, 330 * k), (520 * k, 512 * k), (352 * k, 694 * k)], fill=(255, 255, 255, 255))
    d.polygon([(540 * k, 512 * k), (540 * k, 330 * k), (708 * k, 512 * k), (540 * k, 694 * k)], fill=(255, 255, 255, 255))
    d.rounded_rectangle((736 * k, 378 * k, 786 * k, 646 * k), radius=int(16 * k), fill=(180, 206, 255, 255))
    d.arc((250 * k, 220 * k, 774 * k, 800 * k), start=300, end=60, fill=(122, 179, 255, 220), width=int(20 * k))
    return Image.alpha_composite(im, layer)


DRAW = {
    "classic": draw_classic,
    "dark": draw_dark,
    "light": draw_light,
    "cursor": draw_cursor,
    "media": draw_media,
}


def rounded_mask(size, radius_ratio=0.22):
    m = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(m)
    r = int(size * radius_ratio)
    d.rounded_rectangle((0, 0, size - 1, size - 1), radius=r, fill=255)
    return m


def circle_mask(size):
    m = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(m)
    d.ellipse((0, 0, size - 1, size - 1), fill=255)
    return m


def legacy(master, size, mask):
    im = master.resize((size, size), Image.LANCZOS)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(im, (0, 0), mask)
    return out


def foreground(master, size):
    # Adaptive foreground: the 1024 master covers 78% of the 108 dp layer so the 72 dp visible
    # mask never clips the glyph. The master's own background is trimmed to the glyph by using
    # the same artwork scaled down inside a transparent canvas.
    inner = round(size * 0.80)
    im = master.resize((inner, inner), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    off = (size - inner) // 2
    canvas.paste(im, (off, off), im)
    return canvas


def monochrome(master, size):
    alpha = master.convert("L").point(lambda v: max(0, min(255, int((v - 120) * 255 / 115))))
    white = Image.new("RGBA", master.size, (255, 255, 255, 255))
    white.putalpha(alpha.filter(ImageFilter.GaussianBlur(0.4)))
    inner = round(size * 0.80)
    im = white.resize((inner, inner), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    off = (size - inner) // 2
    canvas.paste(im, (off, off), im)
    return canvas


def main():
    preview_dir = ROOT / "res" / "drawable-nodpi"
    preview_dir.mkdir(parents=True, exist_ok=True)
    for ident, fn in DRAW.items():
        big = fn(S)
        master = big.resize((1024, 1024), Image.LANCZOS)
        master.save(ROOT / "docs" / f"icon-{ident}.png")
        master.resize((192, 192), Image.LANCZOS).save(preview_dir / f"ic_icon_preview_{ident}.png")
        for bucket, size in LEGACY.items():
            folder = ROOT / "res" / f"mipmap-{bucket}"
            folder.mkdir(parents=True, exist_ok=True)
            legacy(master, size, rounded_mask(size)).save(folder / f"ic_launcher_{ident}.png")
            legacy(master, size, circle_mask(size)).save(folder / f"ic_launcher_{ident}_round.png")
            foreground(master, LAYER[bucket]).save(folder / f"ic_launcher_{ident}_foreground.png")
            monochrome(master, LAYER[bucket]).save(folder / f"ic_launcher_{ident}_monochrome.png")
    classic = Image.open(ROOT / "docs" / "icon-classic.png")
    classic.save(ROOT / "docs" / "icon.png")
    print("icons written for:", ", ".join(DRAW))


if __name__ == "__main__":
    main()
