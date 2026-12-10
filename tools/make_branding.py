#!/usr/bin/env python3
"""Generates BOARDIFIED brand assets (badge, wordmark, launcher icons, splash logo)."""
import math, os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SS = 3

MAGENTA = (240, 30, 130)
PURPLE = (135, 45, 220)
BLUE = (36, 78, 220)
SKIN = (232, 180, 140)
SKIN_SHADE = (206, 150, 112)
HAIR = (52, 36, 28)
SHIRT = (150, 40, 55)
LINE = (38, 26, 22)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def gradient(size, stops):
    w, h = size
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            t = (x / w * 0.30 + (1 - y / h) * 0.70)
            px[x, y] = lerp(stops[0], stops[1], t / 0.42) if t < 0.42 else lerp(stops[1], stops[2], (t - 0.42) / 0.58)
    return img


def mask_circle(size, cx, cy, r):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).ellipse([cx - r, cy - r, cx + r, cy + r], fill=255)
    return m


def draw_circuit(d, cx, cy, r, color):
    w = max(2, int(r * 0.035))
    traces = [
        [(-0.98, -0.34), (-0.72, -0.34), (-0.60, -0.46), (-0.60, -0.66)],
        [(-0.94, 0.02), (-0.66, 0.02), (-0.52, 0.16), (-0.52, 0.34)],
        [(-0.90, 0.36), (-0.70, 0.36), (-0.62, 0.44), (-0.62, 0.60)],
        [(-0.80, -0.62), (-0.62, -0.62), (-0.54, -0.70)],
        [(-0.62, 0.72), (-0.48, 0.72)],
    ]
    for t in traces:
        pts = [(cx + x * r, cy + y * r) for x, y in t]
        d.line(pts, fill=color, width=w, joint="curve")
        for p in (pts[0], pts[-1]):
            d.ellipse([p[0] - w * 1.5, p[1] - w * 1.5, p[0] + w * 1.5, p[1] + w * 1.5], fill=color)
    for x, y in [(-0.70, 0.18), (-0.56, -0.52), (-0.86, 0.14)]:
        px, py = cx + x * r, cy + y * r
        d.ellipse([px - w * 2.2, py - w * 2.2, px + w * 2.2, py + w * 2.2], outline=color, width=max(2, w // 2))


def draw_feather(cx, cy, r):
    fw, fh = int(r * 0.42), int(r * 0.80)
    layer = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    top = (fw * 0.52, fh * 0.03)
    bottom = (fw * 0.34, fh * 0.98)
    left, right = [], []
    n = 90
    for i in range(n + 1):
        t = i / n
        x = top[0] + (bottom[0] - top[0]) * t
        y = top[1] + (bottom[1] - top[1]) * t
        width = math.sin(math.pi * (t ** 0.72)) * fw * 0.40
        notch = (1 - 0.07 * (0.5 + 0.5 * math.sin(t * math.pi * 9))) if t < 0.94 else 1
        left.append((x - width * 0.98 * notch, y))
        right.append((x + width * 0.34, y - width * 0.10))
    d.polygon(left + list(reversed(right)), fill=(255, 255, 255, 255))
    grad = gradient((fw, fh), [MAGENTA, PURPLE, BLUE]).convert("RGBA")
    grad.putalpha(layer.split()[3])
    gd = ImageDraw.Draw(grad)
    gd.line([top, bottom], fill=(255, 255, 255, 230), width=max(2, int(fw * 0.024)))
    rot = grad.rotate(-24, expand=True, resample=Image.BICUBIC)
    return rot, (int(cx + r * 0.38), int(cy - rot.height * 0.54))


def draw_portrait(d, cx, cy, r):
    d.rounded_rectangle([cx - r * 0.52, cy + r * 0.46, cx + r * 0.52, cy + r * 0.95], radius=r * 0.26, fill=SHIRT)
    d.polygon([(cx - r * 0.20, cy + r * 0.50), (cx, cy + r * 0.72), (cx + r * 0.20, cy + r * 0.50),
               (cx + r * 0.12, cy + r * 0.47), (cx, cy + r * 0.62), (cx - r * 0.12, cy + r * 0.47)],
              fill=(214, 214, 220))
    d.rounded_rectangle([cx - r * 0.17, cy + r * 0.20, cx + r * 0.17, cy + r * 0.58], radius=r * 0.10, fill=SKIN_SHADE)
    for s in (-1, 1):
        d.ellipse([cx + s * r * 0.335 - r * 0.055, cy - r * 0.06,
                   cx + s * r * 0.335 + r * 0.055, cy + r * 0.12], fill=SKIN_SHADE)
    d.ellipse([cx - r * 0.33, cy - r * 0.42, cx + r * 0.33, cy + r * 0.30], fill=SKIN)
    d.polygon([(cx - r * 0.28, cy + r * 0.02), (cx + r * 0.28, cy + r * 0.02),
               (cx + r * 0.16, cy + r * 0.30), (cx - r * 0.16, cy + r * 0.30)], fill=SKIN)
    d.pieslice([cx - r * 0.345, cy - r * 0.50, cx + r * 0.345, cy + r * 0.10], 180, 360, fill=HAIR)
    d.polygon([(cx - r * 0.345, cy - r * 0.20), (cx - r * 0.345, cy - r * 0.02),
               (cx - r * 0.30, cy - r * 0.10), (cx - r * 0.26, cy - r * 0.22)], fill=HAIR)
    d.polygon([(cx + r * 0.345, cy - r * 0.20), (cx + r * 0.345, cy - r * 0.02),
               (cx + r * 0.30, cy - r * 0.10), (cx + r * 0.26, cy - r * 0.22)], fill=HAIR)
    d.polygon([(cx - r * 0.19, cy - r * 0.44), (cx - r * 0.12, cy - r * 0.55), (cx - r * 0.03, cy - r * 0.45),
               (cx + r * 0.05, cy - r * 0.57), (cx + r * 0.13, cy - r * 0.45), (cx + r * 0.20, cy - r * 0.52),
               (cx + r * 0.20, cy - r * 0.40)], fill=HAIR)
    d.line([(cx - r * 0.22, cy - r * 0.13), (cx - r * 0.09, cy - r * 0.16)], fill=HAIR, width=int(r * 0.028))
    d.line([(cx + r * 0.09, cy - r * 0.16), (cx + r * 0.22, cy - r * 0.13)], fill=HAIR, width=int(r * 0.028))
    for s in (-1, 1):
        ex = cx + s * r * 0.155
        d.ellipse([ex - r * 0.075, cy - r * 0.075, ex + r * 0.075, cy + r * 0.035], fill=(255, 255, 255))
        d.ellipse([ex - r * 0.032, cy - r * 0.055, ex + r * 0.032, cy + r * 0.015], fill=(70, 52, 40))
        d.ellipse([ex - r * 0.013, cy - r * 0.040, ex + r * 0.013, cy - r * 0.014], fill=(20, 16, 14))
        d.line([(ex - r * 0.075, cy - r * 0.075), (ex + r * 0.075, cy - r * 0.075)], fill=LINE, width=int(r * 0.012))
    d.line([(cx - r * 0.012, cy + r * 0.02), (cx - r * 0.035, cy + r * 0.105)], fill=SKIN_SHADE, width=int(r * 0.022))
    d.line([(cx - r * 0.035, cy + r * 0.105), (cx + r * 0.012, cy + r * 0.115)], fill=SKIN_SHADE, width=int(r * 0.018))
    d.line([(cx - r * 0.085, cy + r * 0.175), (cx, cy + r * 0.19), (cx + r * 0.085, cy + r * 0.175)],
           fill=(150, 92, 76), width=int(r * 0.022), joint="curve")
    d.arc([cx - r * 0.20, cy + r * 0.10, cx + r * 0.20, cy + r * 0.32], 20, 160, fill=SKIN_SHADE, width=int(r * 0.012))


def make_badge(size=1024):
    S = size * SS
    canvas = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    c, r = S / 2, S * 0.47
    ring = gradient((S, S), [MAGENTA, PURPLE, BLUE]).convert("RGBA")
    ring.putalpha(mask_circle((S, S), c, c, r))
    canvas.alpha_composite(ring)
    inner = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(inner).ellipse([c - r * 0.90, c - r * 0.90, c + r * 0.90, c + r * 0.90], fill=(255, 255, 255, 255))
    canvas.alpha_composite(inner)
    circ = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    draw_circuit(ImageDraw.Draw(circ), c, c, r * 0.86, (*PURPLE, 255))
    circ.putalpha(Image.composite(circ.split()[3], Image.new("L", (S, S), 0), mask_circle((S, S), c, c, r * 0.90)))
    canvas.alpha_composite(circ)
    feather, pos = draw_feather(c, c, r * 0.98)
    canvas.alpha_composite(feather, pos)
    por = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    draw_portrait(ImageDraw.Draw(por), c, c, r * 0.78)
    por.putalpha(Image.composite(por.split()[3], Image.new("L", (S, S), 0), mask_circle((S, S), c, c, r * 0.90)))
    canvas.alpha_composite(por)
    final = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    final.paste(canvas, (0, 0), mask_circle((S, S), c, c, r))
    return final.resize((size, size), Image.LANCZOS)


def wordmark(text="boardified", width=1400, height=340):
    S = 3
    W, H = width * S, height * S
    layer = Image.new("L", (W, H), 0)
    d = ImageDraw.Draw(layer)
    font = None
    for path in ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
                 "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"]:
        if os.path.exists(path):
            font = ImageFont.truetype(path, int(H * 0.60))
            break
    spacing = H * 0.02
    widths = [d.textlength(ch, font=font) for ch in text]
    total = sum(widths) + spacing * (len(text) - 1)
    x = (W - total) / 2
    for ch, cw in zip(text, widths):
        d.text((x, H * 0.16), ch, font=font, fill=255)
        x += cw + spacing
    grad = gradient((W, H), [MAGENTA, PURPLE, BLUE]).convert("RGBA")
    grad.putalpha(layer)
    return grad.resize((width, height), Image.LANCZOS)


def rounded_icon(size=512):
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(make_badge(size))
    return canvas


def adaptive_foreground(size=432):
    S = size * 3
    canvas = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    badge = make_badge(int(S * 0.68))
    canvas.alpha_composite(badge, ((S - badge.width) // 2, (S - badge.height) // 2))
    return canvas.resize((size, size), Image.LANCZOS)


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    print("wrote", path, img.size)


if __name__ == "__main__":
    res = os.path.join(OUT, "app/src/main/res")
    branding = os.path.join(OUT, "branding")
    badge = make_badge(1024)
    save(badge, os.path.join(branding, "boardified-badge.png"))
    wm = wordmark()
    save(wm, os.path.join(branding, "boardified-wordmark.png"))
    full = Image.new("RGBA", (1400, 1500), (0, 0, 0, 0))
    full.alpha_composite(badge.resize((900, 900), Image.LANCZOS), (250, 40))
    full.alpha_composite(wm.resize((1100, 267), Image.LANCZOS), (150, 1010))
    save(full, os.path.join(branding, "boardified-logo.png"))
    save(badge.resize((512, 512), Image.LANCZOS), os.path.join(branding, "play-store-icon-512.png"))

    for dpi, s in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
        icon = rounded_icon(s)
        save(icon, os.path.join(res, f"mipmap-{dpi}/ic_launcher.png"))
        save(icon, os.path.join(res, f"mipmap-{dpi}/ic_launcher_round.png"))
        save(adaptive_foreground(int(s * 108 / 48)), os.path.join(res, f"mipmap-{dpi}/ic_launcher_foreground.png"))

    save(badge.resize((640, 640), Image.LANCZOS), os.path.join(res, "drawable-nodpi/boardified_badge.png"))
    save(badge.resize((256, 256), Image.LANCZOS), os.path.join(res, "drawable-nodpi/boardified_mark.png"))
    save(wm.resize((960, 233), Image.LANCZOS), os.path.join(res, "drawable-nodpi/boardified_wordmark.png"))
