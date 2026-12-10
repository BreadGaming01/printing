#!/usr/bin/env python3
"""Install a supplied logo image as the BOARDIFIED app icon.

Usage:
    python3 tools/set_logo.py path/to/logo.png

The image is centre-cropped to a square, masked to a circle, and written to every
launcher density plus the in-app badge. Adaptive-icon foregrounds keep a 25% safe margin.
"""
from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
BRANDING = ROOT / "branding"

DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
FOREGROUNDS = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}


def square(image: Image.Image) -> Image.Image:
    side = min(image.size)
    left = (image.width - side) // 2
    top = (image.height - side) // 2
    return image.crop((left, top, left + side, top + side))


def circular(image: Image.Image, size: int) -> Image.Image:
    art = square(image).convert("RGBA").resize((size, size), Image.LANCZOS)
    mask = Image.new("L", (size * 4, size * 4), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
    mask = mask.resize((size, size), Image.LANCZOS)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(art, (0, 0), mask)
    return out


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 1
    source = Path(sys.argv[1]).expanduser()
    if not source.exists():
        print(f"Not found: {source}")
        return 1
    image = Image.open(source)

    BRANDING.mkdir(exist_ok=True)
    circular(image, 1024).save(BRANDING / "boardified-badge.png")
    circular(image, 1024).save(BRANDING / "boardified-mark.png")
    circular(image, 512).convert("RGB").save(BRANDING / "play-store-icon-512.png")
    circular(image, 1024).save(RES / "drawable-nodpi" / "boardified_badge.png")
    circular(image, 1024).save(RES / "drawable-nodpi" / "boardified_mark.png")

    for density, size in DENSITIES.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(exist_ok=True)
        icon = circular(image, size)
        icon.save(folder / "ic_launcher.png")
        icon.save(folder / "ic_launcher_round.png")

    for density, size in FOREGROUNDS.items():
        folder = RES / f"mipmap-{density}"
        inner = int(size * 0.5)
        foreground = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        art = circular(image, inner)
        offset = (size - inner) // 2
        foreground.paste(art, (offset, offset), art)
        foreground.save(folder / "ic_launcher_foreground.png")

    print("Launcher artwork updated. Rebuild to package the new icon.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
