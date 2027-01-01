#!/usr/bin/env python3
"""Draw the PNG icon set used by Fastfile. Launcher and brand icons come from artwork."""
from pathlib import Path
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}

ARTWORK_ICON = ROOT / "artwork" / "app-icon-900x900.png"
ARTWORK_BRAND = ROOT / "artwork" / "app-icon-transparent.png"
# Square crop of the 900x900 artwork around the gold mark, with a small margin.
LEGACY_ICON_CROP = (149, 148, 749, 748)

WHITE = (255, 255, 255, 255)
ICON = (51, 65, 85, 255)
DISABLED = (182, 194, 207, 255)
ACCENT = (23, 107, 91, 255)
FOLDER = (242, 180, 65, 255)
FOLDER_DARK = (217, 154, 36, 255)

FONT_CANDIDATES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    "/usr/share/fonts/liberation-sans/LiberationSans-Bold.ttf",
    "/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf",
]


def load_font(px):
    size = max(1, int(round(px)))
    for path in FONT_CANDIDATES:
        if os.path.exists(path):
            try:
                return ImageFont.truetype(path, size)
            except OSError:
                pass
    # Pillow 10+ ships a scalable default font. Older versions fall back to the bitmap font.
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


def render(name, folder, logical, target_dp, draw_fn):
    for density, scale in DENSITIES.items():
        size = int(round(target_dp * scale))
        big = size * 8
        image = Image.new("RGBA", (big, big), (0, 0, 0, 0))
        draw = ImageDraw.Draw(image)
        k = big / float(logical)
        draw_fn(draw, k)
        image = image.resize((size, size), Image.LANCZOS)
        out_dir = RES / ("%s-%s" % (folder, density))
        out_dir.mkdir(parents=True, exist_ok=True)
        image.save(out_dir / (name + ".png"))


def rounded(draw, k, box, radius, fill=None, outline=None, width=1.0):
    draw.rounded_rectangle([round(v * k) for v in box], radius=max(1, round(radius * k)),
                           fill=fill, outline=outline, width=max(1, round(width * k)))


def stroke(draw, k, points, width, fill, round_caps=True):
    w = max(1, int(round(width * k)))
    pts = [(round(x * k), round(y * k)) for x, y in points]
    for a, b in zip(pts, pts[1:]):
        draw.line([a, b], fill=fill, width=w)
    if round_caps:
        r = w / 2.0
        for x, y in pts:
            draw.ellipse([x - r, y - r, x + r, y + r], fill=fill)


def ring(draw, k, cx, cy, r, width, fill):
    w = max(1, round(width * k))
    draw.ellipse([round((cx - r) * k), round((cy - r) * k), round((cx + r) * k), round((cy + r) * k)],
                 outline=fill, width=w)


def disc(draw, k, cx, cy, r, fill):
    draw.ellipse([round((cx - r) * k), round((cy - r) * k), round((cx + r) * k), round((cy + r) * k)], fill=fill)


def centered_text(draw, k, text, logical, cy, font_units, fill):
    font = load_font(font_units * k)
    box = draw.textbbox((0, 0), text, font=font)
    w, h = box[2] - box[0], box[3] - box[1]
    x = round(logical / 2.0 * k - w / 2.0 - box[0])
    y = round(cy * k - h / 2.0 - box[1])
    draw.text((x, y), text, font=font, fill=fill)


# ---------------------------------------------------------------- action icons
def action_home(d, k):
    stroke(d, k, [(3.2, 11.2), (12, 3.6), (20.8, 11.2)], 2.0, ICON)
    stroke(d, k, [(5.6, 9.8), (5.6, 20.2), (18.4, 20.2), (18.4, 9.8)], 2.0, ICON)
    stroke(d, k, [(10, 20.2), (10, 14.2), (14, 14.2), (14, 20.2)], 2.0, ICON)


def action_up(d, k):
    stroke(d, k, [(12, 20), (12, 4.5)], 2.0, ICON)
    stroke(d, k, [(5.2, 11.3), (12, 4.5), (18.8, 11.3)], 2.0, ICON)


def action_back(d, k):
    stroke(d, k, [(20, 12), (4.5, 12)], 2.0, ICON)
    stroke(d, k, [(11.3, 5.2), (4.5, 12), (11.3, 18.8)], 2.0, ICON)


def action_more(d, k):
    for y in (5, 12, 19):
        disc(d, k, 12, y, 2.0, ICON)


def action_search(d, k):
    ring(d, k, 10.4, 10.4, 6.5, 2.0, ICON)
    stroke(d, k, [(15.3, 15.3), (20, 20)], 2.0, ICON)


def action_close(d, k):
    stroke(d, k, [(6, 6), (18, 18)], 2.0, ICON)
    stroke(d, k, [(18, 6), (6, 18)], 2.0, ICON)


def action_copy(d, k):
    rounded(d, k, (8, 8, 20, 20), 2.1, outline=ICON, width=1.9)
    stroke(d, k, [(16, 5), (4.8, 5), (4.8, 16.2)], 1.9, ICON, round_caps=False)
    stroke(d, k, [(4, 5), (16, 5)], 1.9, ICON)
    stroke(d, k, [(4, 4.5), (4, 16)], 1.9, ICON)


def action_move(d, k):
    stroke(d, k, [(3.8, 12), (19, 12)], 2.0, ICON)
    stroke(d, k, [(13.2, 6.2), (19, 12), (13.2, 17.8)], 2.0, ICON)


def action_delete(d, k):
    stroke(d, k, [(4, 6.2), (20, 6.2)], 2.0, ICON)
    stroke(d, k, [(9, 6.2), (9, 3.8), (15, 3.8), (15, 6.2)], 2.0, ICON)
    stroke(d, k, [(6.2, 6.2), (7.2, 20), (16.8, 20), (17.8, 6.2)], 2.0, ICON)
    stroke(d, k, [(10, 10), (10, 16.2)], 1.8, ICON)
    stroke(d, k, [(14, 10), (14, 16.2)], 1.8, ICON)


def action_add(d, k):
    stroke(d, k, [(12, 4.5), (12, 19.5)], 2.1, ICON)
    stroke(d, k, [(4.5, 12), (19.5, 12)], 2.1, ICON)


def action_check_circle(d, k):
    disc(d, k, 12, 12, 10.5, ACCENT)
    stroke(d, k, [(7.2, 12.3), (10.6, 15.6), (16.9, 8.6)], 2.1, WHITE)


def action_circle(d, k):
    ring(d, k, 12, 12, 9.3, 1.7, DISABLED)


# ---------------------------------------------------------------- file types
def type_folder(d, k):
    rounded(d, k, (4, 9.5, 40, 37.5), 4.4, fill=FOLDER_DARK)
    d.polygon([(round(x * k), round(y * k)) for x, y in
               [(4.8, 14.2), (16.6, 14.2), (20.4, 18.2), (4.8, 18.2)]], fill=FOLDER_DARK)
    rounded(d, k, (4, 16.4, 40, 39.2), 4.4, fill=FOLDER)
    rounded(d, k, (7, 19.8, 37, 21.0), 0.6, fill=(250, 205, 112, 255))


def type_glyph(kind):
    def draw(d, k):
        if kind == "folder":
            type_folder(d, k)
            return
        palette = {
            "file": (148, 163, 184, 255),
            "image": (14, 165, 233, 255),
            "audio": (139, 92, 246, 255),
            "video": (239, 68, 68, 255),
            "archive": (245, 158, 11, 255),
            "text": (100, 116, 139, 255),
            "pdf": (220, 38, 38, 255),
            "apk": (22, 163, 74, 255),
        }
        rounded(d, k, (3.5, 3.5, 40.5, 40.5), 9.5, fill=palette[kind])
        if kind == "file":
            rounded(d, k, (14.5, 11, 29.5, 33), 2.0, outline=WHITE, width=2.0)
            stroke(d, k, [(25, 11), (25, 15.5), (29.5, 15.5)], 2.0, WHITE, round_caps=False)
        elif kind == "image":
            rounded(d, k, (11.5, 13, 32.5, 31), 2.5, outline=WHITE, width=2.0)
            disc(d, k, 17.6, 19.2, 2.0, WHITE)
            stroke(d, k, [(13.2, 28.6), (19.2, 22.8), (23.0, 26.4), (27.0, 22.0), (31.2, 26.6)], 2.0, WHITE)
        elif kind == "audio":
            disc(d, k, 17.2, 29.2, 3.1, WHITE)
            disc(d, k, 28.2, 27.2, 3.1, WHITE)
            stroke(d, k, [(20.3, 29.0), (20.3, 16.2)], 2.3, WHITE, round_caps=False)
            stroke(d, k, [(31.3, 27.0), (31.3, 14.2)], 2.3, WHITE, round_caps=False)
            stroke(d, k, [(20.3, 16.2), (31.3, 14.2)], 2.6, WHITE, round_caps=False)
        elif kind == "video":
            d.polygon([(round(x * k), round(y * k)) for x, y in
                       [(17.2, 12.6), (31.2, 22), (17.2, 31.4)]], fill=WHITE)
        elif kind == "archive":
            stroke(d, k, [(22, 9.6), (22, 32.6)], 2.2, WHITE, round_caps=False)
            for y in (13.5, 17.5, 21.5, 25.5, 29.5):
                stroke(d, k, [(19.3, y), (24.7, y)], 1.9, WHITE, round_caps=False)
            rounded(d, k, (19.4, 31.0, 24.6, 36.2), 2.2, outline=WHITE, width=1.9)
        elif kind == "text":
            for y, end in ((15, 32.0), (21, 32.0), (27, 27.0), (33, 22.0)):
                stroke(d, k, [(12, y), (end, y)], 2.5, WHITE)
        elif kind == "pdf":
            centered_text(d, k, "PDF", 44, 22.4, 10.2, WHITE)
        elif kind == "apk":
            centered_text(d, k, "APK", 44, 22.4, 9.6, WHITE)
    return draw


# ---------------------------------------------------------------- launcher / brand
def render_brand_icon():
    source = Image.open(ARTWORK_BRAND).convert("RGBA")
    for density, scale in DENSITIES.items():
        out_dir = RES / ("drawable-%s" % density)
        out_dir.mkdir(parents=True, exist_ok=True)
        size = int(round(28 * scale))
        factor = min(size / float(source.width), size / float(source.height))
        width = max(1, int(round(source.width * factor)))
        height = max(1, int(round(source.height * factor)))
        canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        canvas.alpha_composite(source.resize((width, height), Image.LANCZOS),
                               ((size - width) // 2, (size - height) // 2))
        canvas.save(out_dir / "ic_brand.png")


def render_launcher_icons():
    source = Image.open(ARTWORK_ICON).convert("RGB")
    legacy = source.crop(LEGACY_ICON_CROP).convert("RGBA")
    for density, scale in DENSITIES.items():
        out_dir = RES / ("mipmap-%s" % density)
        out_dir.mkdir(parents=True, exist_ok=True)
        legacy_px = int(round(48 * scale))
        legacy.resize((legacy_px, legacy_px), Image.LANCZOS).save(out_dir / "ic_launcher.png")
        adaptive_px = int(round(108 * scale))
        source.resize((adaptive_px, adaptive_px), Image.LANCZOS).save(out_dir / "ic_launcher_foreground.png")


def render_action(name, fn):
    render(name, "drawable", 24, 24, fn)


for action_name, action_fn in [
    ("ic_home", action_home),
    ("ic_up", action_up),
    ("ic_back", action_back),
    ("ic_more", action_more),
    ("ic_search", action_search),
    ("ic_close", action_close),
    ("ic_copy", action_copy),
    ("ic_move", action_move),
    ("ic_delete", action_delete),
    ("ic_add", action_add),
    ("ic_check_circle", action_check_circle),
    ("ic_circle", action_circle),
]:
    render_action(action_name, action_fn)

for type_name in ("folder", "file", "image", "audio", "video", "archive", "text", "pdf", "apk"):
    render("ic_type_" + type_name, "drawable", 44, 44, type_glyph(type_name))

render_launcher_icons()
render_brand_icon()

print("Fastfile icons generated in", RES)
