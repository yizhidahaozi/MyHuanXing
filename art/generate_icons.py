#!/usr/bin/env python3
"""Generate the OpenLocus launcher icon set.

Brand: OpenLocus / "开源坐标"
Concept: an open coordinate ring with a beacon at its centre -- open source,
coordinate systems and a controllable location, deliberately distinct from the
upstream project's photographic map + pink map-pin artwork.

Outputs, for every density:
  mipmap-*/ic_launcher_background.png   adaptive background layer (108dp)
  mipmap-*/ic_launcher_foreground.png   adaptive foreground layer (108dp)
  mipmap-*/ic_launcher_monochrome.png   Android 13+ themed icon layer (108dp)
  mipmap-*/ic_launcher.png              legacy round launcher icon
  art/icon-preview.png                  512px brand preview

Requires Pillow. Run from anywhere:  python art/generate_icons.py
"""
from pathlib import Path
import math

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
ART = ROOT / "art"

# Palette
INK = (11, 47, 58, 255)        # #0B2F3A deep ink teal
INK_LIGHT = (17, 82, 94, 255)  # radial highlight
GRID = (19, 71, 82, 255)       # faint coordinate grid
SIGNAL = (31, 209, 176, 255)   # #1FD1B0 signal teal
SIGNAL_SOFT = (127, 233, 216, 255)
BEACON = (255, 194, 75, 255)   # #FFC24B amber beacon
PAPER = (233, 250, 247, 255)
MONO = (0, 0, 0, 255)
CLEAR = (0, 0, 0, 0)

# mdpi = 1x. Adaptive layers are 108dp, legacy icon is 48dp.
DENSITIES = {
    "mdpi": 1,
    "hdpi": 1.5,
    "xhdpi": 2,
    "xxhdpi": 3,
    "xxxhdpi": 4,
}
SS = 4  # supersampling factor for smooth edges
GLYPH_SCALE = 0.82  # keeps the whole glyph inside the 66dp adaptive safe zone
SAFE_ZONE = 66.0 / 108.0  # fraction of the 108dp layer visible as a round icon


def px(value, s):
    return value * s


def width(value, s):
    return max(1, int(round(value * s)))


def box(cx, cy, radius, s):
    return (px(cx - radius, s), px(cy - radius, s),
            px(cx + radius, s), px(cy + radius, s))


def lerp(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


def point(cx, cy, radius, angle_deg, s):
    a = math.radians(angle_deg)
    return (px(cx + radius * math.cos(a), s), px(cy + radius * math.sin(a), s))


def render_background(size):
    """Deep ink canvas with a soft radial lift and a faint coordinate grid."""
    s = size * SS / 108.0
    dim = int(size * SS)
    img = Image.new("RGBA", (dim, dim), INK)
    d = ImageDraw.Draw(img)
    cx = cy = 54.0

    # Radial lift, drawn as concentric discs from the outside in.
    steps = 64
    for i in range(steps, 0, -1):
        t = 1.0 - i / steps
        d.ellipse(box(cx, cy, 76.5 * i / steps, s), fill=lerp(INK, INK_LIGHT, t * 0.9))

    # Coordinate grid: 9dp spacing, faint enough to stay behind the glyph.
    lw = width(0.32, s)
    for v in range(0, 109, 9):
        d.line([(px(v, s), 0), (px(v, s), dim)], fill=GRID, width=lw)
        d.line([(0, px(v, s)), (dim, px(v, s))], fill=GRID, width=lw)

    return img.resize((size, size), Image.LANCZOS)


def render_foreground(size, monochrome=False):
    """Transparent layer: open ring, compass ticks, dashed inner ring, beacon."""
    s = size * SS / 108.0
    dim = int(size * SS)
    img = Image.new("RGBA", (dim, dim), CLEAR)
    d = ImageDraw.Draw(img)
    cx = cy = 54.0
    main = MONO if monochrome else SIGNAL
    soft = MONO if monochrome else SIGNAL_SOFT
    beacon = MONO if monochrome else BEACON

    # Four compass ticks on the outer edge of the safe zone.
    for angle in (0, 90, 180, 270):
        p1 = point(cx, cy, 28.5, angle, s)
        p2 = point(cx, cy, 32.0, angle, s)
        d.line([p1, p2], fill=main, width=width(3.0, s))
        r = px(1.5, s)
        for p in (p1, p2):
            d.ellipse((p[0] - r, p[1] - r, p[0] + r, p[1] + r), fill=main)

    # Main open ring.
    d.ellipse(box(cx, cy, 26.0, s), outline=main, width=width(4.4, s))

    # Dashed inner ring (12 segments).
    for i in range(12):
        start = i * 30 + 4
        d.arc(box(cx, cy, 18.0, s), start, start + 20,
              fill=soft, width=width(2.1, s))

    # Crosshair stubs between the inner ring and the beacon.
    for angle in (45, 135, 225, 315):
        d.line([point(cx, cy, 11.5, angle, s), point(cx, cy, 15.5, angle, s)],
               fill=soft, width=width(1.7, s))

    # Amber beacon with a dark core; monochrome keeps it as a clean black ring.
    d.ellipse(box(cx, cy, 9.4, s), fill=beacon)
    d.ellipse(box(cx, cy, 4.0, s), fill=(CLEAR if monochrome else INK))
    if not monochrome:
        d.ellipse(box(cx, cy, 1.5, s), fill=PAPER)

    # Scale the whole glyph down so compass ticks never touch the circular
    # safe-zone boundary of an adaptive icon mask.
    inner = int(dim * GLYPH_SCALE)
    glyph = img.resize((inner, inner), Image.LANCZOS)
    layer = Image.new("RGBA", (dim, dim), CLEAR)
    layer.paste(glyph, ((dim - inner) // 2, (dim - inner) // 2))
    return layer.resize((size, size), Image.LANCZOS)


def compose(size):
    bg = render_background(size)
    fg = render_foreground(size)
    return Image.alpha_composite(bg, fg)


def round_crop(img, size):
    """Emulate the round adaptive mask: enlarge the central 66dp to the target size."""
    crop = img.width * SAFE_ZONE
    left = (img.width - crop) / 2
    centre = img.crop((left, left, left + crop, left + crop)).resize((size, size), Image.LANCZOS)
    dim = size * SS
    out = Image.new("RGBA", (dim, dim), CLEAR)
    mask = Image.new("L", (dim, dim), 0)
    ImageDraw.Draw(mask).ellipse((2 * SS, 2 * SS, dim - 2 * SS - 1, dim - 2 * SS - 1), fill=255)
    out.paste(centre.resize((dim, dim), Image.LANCZOS), (0, 0), mask)
    ImageDraw.Draw(out).ellipse((2 * SS, 2 * SS, dim - 2 * SS - 1, dim - 2 * SS - 1),
                                outline=(233, 250, 247, 70), width=max(1, SS))
    return out.resize((size, size), Image.LANCZOS)


def save_legacy(size, path):
    """Legacy icon matches the round adaptive appearance exactly."""
    round_crop(compose(size * SS), size).save(path)


def main():
    ART.mkdir(parents=True, exist_ok=True)
    for density, scale in DENSITIES.items():
        out = RES / f"mipmap-{density}"
        out.mkdir(parents=True, exist_ok=True)
        layer = int(108 * scale)
        legacy = int(48 * scale)
        render_background(layer).save(out / "ic_launcher_background.png")
        render_foreground(layer).save(out / "ic_launcher_foreground.png")
        render_foreground(layer, monochrome=True).save(out / "ic_launcher_monochrome.png")
        save_legacy(legacy, out / "ic_launcher.png")
        print(f"{density:9s} layers {layer}x{layer}, legacy {legacy}x{legacy}")

    round_crop(compose(1024), 512).save(ART / "icon-preview.png")
    print("art/icon-preview.png 512x512")


if __name__ == "__main__":
    main()
