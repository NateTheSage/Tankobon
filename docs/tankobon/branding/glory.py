"""Tankobon : promotional pictures, made from the store screenshots.

    python3 -I docs/tankobon/branding/glory.py <screenshots dir> <store icon> <output dir>

<screenshots dir> holds StoreScreenshotTest's PNGs (app/build/store-screenshots, or
fastlane/metadata/android/en-US/images/phoneScreenshots); <store icon> is the 512 px icon
(fastlane/metadata/android/en-US/images/icon.png). Writes:

    hero.png             README banner (2000 x 1000)
    featureGraphic.png   F-Droid's listing banner (1024 x 500)
    feature-*.png        one feature each, a phone and a caption (1000 x 1500)

The screenshots show a made-up library drawn by StoreScreenshotTest, so these pictures hold
nothing explicit and nobody else's work. Fonts: Caladea and Carlito (fonts-crosextra-caladea,
fonts-crosextra-carlito), found through fontconfig; DejaVu if they're missing.
Needs Pillow.
"""
import os
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

PURPLE = (0x47, 0x00, 0x47)
PURPLE_DEEP = (0x1C, 0x00, 0x1C)
SHADOW = (0x2B, 0x00, 0x2B)
ACCENT = (0x74, 0x34, 0x74)
INK = (0xFF, 0xFF, 0xFF)
SOFT = (0xE8, 0xD6, 0xE8)
STATUS_BAR = (0x3C, 0x1B, 0x1B)  # the app's dark toolbar

SLOGAN = "Every page, bound and kept."


def font(pattern, fallback, size):
    try:
        path = subprocess.run(["fc-match", "-f", "%{file}", pattern],
                              capture_output=True, text=True, check=True).stdout
        if os.path.basename(path).lower().startswith(pattern.split(":")[0].lower()):
            return ImageFont.truetype(path, size)
    except (OSError, subprocess.CalledProcessError):
        pass
    return ImageFont.truetype(fallback, size)


def serif(size):
    return font("Caladea:bold", "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf", size)


def sans(size, bold=False):
    return font("Carlito:bold" if bold else "Carlito",
                "/usr/share/fonts/truetype/dejavu/DejaVuSans%s.ttf" % ("-Bold" if bold else ""), size)


def background(w, h):
    """Hendroid's purple, darker towards the bottom right, with the icon's long-shadow stripe"""
    img = Image.new("RGB", (w, h), PURPLE)
    px = img.load()
    for y in range(h):
        for x in range(0, w):
            t = min(1.0, (x / w) * 0.45 + (y / h) * 0.75)
            px[x, y] = tuple(int(a + (b - a) * t) for a, b in zip(PURPLE, PURPLE_DEEP))
    stripe = Image.new("L", (w, h), 0)
    d = ImageDraw.Draw(stripe)
    d.polygon([(int(w * 0.30), 0), (int(w * 0.62), 0), (w, int(h * 0.62)), (w, h),
               (int(w * 0.30) + h, h)], fill=38)
    img.paste(SHADOW, (0, 0), stripe)
    return img


def rounded(img, radius):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, img.width - 1, img.height - 1), radius, fill=255)
    out = img.convert("RGBA")
    out.putalpha(mask)
    return out


def phone(screen, width):
    """A plain phone frame around a screenshot, with the status bar Robolectric doesn't draw"""
    scale = width / screen.width
    sw, sh = width, int(screen.height * scale)
    bar = int(sw * 0.065)
    border = int(sw * 0.035)
    body = Image.new("RGBA", (sw + 2 * border, sh + bar + 2 * border), (0, 0, 0, 0))
    d = ImageDraw.Draw(body)
    d.rounded_rectangle((0, 0, body.width - 1, body.height - 1), int(sw * 0.12), fill=(18, 12, 18, 255))
    inner = Image.new("RGB", (sw, sh + bar), STATUS_BAR)
    inner.paste(screen.convert("RGB").resize((sw, sh), Image.LANCZOS), (0, bar))
    di = ImageDraw.Draw(inner)
    f = sans(int(bar * 0.5), bold=True)
    di.text((int(sw * 0.07), bar // 2), "12:30", font=f, fill=SOFT, anchor="lm")
    # Battery and signal, drawn simply
    bx = sw - int(sw * 0.07)
    di.rounded_rectangle((bx - int(bar * 0.75), int(bar * 0.33), bx, int(bar * 0.67)), 3, outline=SOFT, width=2)
    di.rectangle((bx - int(bar * 0.68), int(bar * 0.4), bx - int(bar * 0.2), int(bar * 0.6)), fill=SOFT)
    for i in range(4):
        x = bx - int(bar * 1.0) - (3 - i) * int(bar * 0.16)
        di.rectangle((x, int(bar * (0.62 - 0.08 * i)), x + int(bar * 0.09), int(bar * 0.67)), fill=SOFT)
    # Camera hole
    cx = sw // 2
    di.ellipse((cx - bar // 5, bar // 2 - bar // 5, cx + bar // 5, bar // 2 + bar // 5), fill=(10, 8, 10))
    body.alpha_composite(rounded(inner, int(sw * 0.09)), (border, border))
    return body


def drop_shadow(img, offset, blur, opacity=150):
    pad = blur * 3
    sh = Image.new("RGBA", (img.width + 2 * pad, img.height + 2 * pad), (0, 0, 0, 0))
    alpha = img.split()[3].point(lambda a: a * opacity // 255)
    sh.paste((10, 0, 10, 255), (pad, pad), alpha)
    sh = sh.filter(ImageFilter.GaussianBlur(blur))
    out = Image.new("RGBA", sh.size, (0, 0, 0, 0))
    out.alpha_composite(sh, (offset[0], offset[1]) if offset[0] >= 0 else (0, 0))
    out.alpha_composite(img, (pad, pad))
    return out, pad


def place(canvas, img, xy, shadow=True, angle=0.0):
    if angle:
        img = img.rotate(angle, resample=Image.BICUBIC, expand=True)
    if shadow:
        img, pad = drop_shadow(img, (0, max(8, img.width // 40)), max(10, img.width // 30))
        xy = (xy[0] - pad, xy[1] - pad)
    canvas.alpha_composite(img, (int(xy[0]), int(xy[1])))


def wrap(d, text, f, width):
    lines, cur = [], ""
    for word in text.split():
        cand = (cur + " " + word).strip()
        if d.textlength(cand, font=f) <= width or not cur:
            cur = cand
        else:
            lines.append(cur)
            cur = word
    return "\n".join(lines + [cur])


def chip(d, xy, text, f):
    x, y = xy
    w = d.textlength(text, font=f)
    h = f.size * 1.7
    d.rounded_rectangle((x, y, x + w + f.size * 1.4, y + h), h / 2, fill=ACCENT)
    d.text((x + f.size * 0.7, y + h / 2), text, font=f, fill=INK, anchor="lm")
    return x + w + f.size * 1.4 + f.size * 0.6


def hero(shots, icon, out):
    w, h = 2000, 1000
    c = background(w, h).convert("RGBA")
    place(c, rounded(icon.resize((170, 170), Image.LANCZOS), 38), (132, 110))
    d = ImageDraw.Draw(c)
    d.text((126, 450), "Tankobon", font=serif(150), fill=INK, anchor="ls")
    d.text((132, 520), SLOGAN, font=serif(56), fill=SOFT, anchor="ls")
    d.multiline_text((132, 570), "A private, offline library for manga and doujinshi.\nFree software, built for F-Droid.",
                     font=sans(40), fill=SOFT, spacing=14)
    x = 132
    for t in ("No tracking", "Works offline", "Your folder, your files"):
        x = chip(d, (x, 720), t, sans(30, bold=True))
    # Three phones: reader behind, grid in front, list behind
    pw = 380
    place(c, phone(shots["3_reader"], pw), (1060, 150), angle=6)
    place(c, phone(shots["2_library_list"], pw), (1560, 170), angle=-6)
    place(c, phone(shots["1_library_grid"], pw + 40), (1290, 90))
    c.convert("RGB").save(os.path.join(out, "hero.png"), optimize=True)


def feature_graphic(shots, icon, out):
    w, h = 1024, 500
    c = background(w, h).convert("RGBA")
    place(c, rounded(icon.resize((128, 128), Image.LANCZOS), 28), (70, 92))
    d = ImageDraw.Draw(c)
    d.text((66, 330), "Tankobon", font=serif(96), fill=INK, anchor="ls")
    d.text((70, 386), SLOGAN, font=serif(36), fill=SOFT, anchor="ls")
    # One phone, cut off by the bottom edge
    place(c, phone(shots["1_library_grid"], 300), (650, 70), angle=-4)
    c.convert("RGB").save(os.path.join(out, "featureGraphic.png"), optimize=True)


FEATURES = [
    ("library", "1_library_grid", "Your shelf, bound",
     "Every book in one library: covers, artists, tags, groups."),
    ("reader", "3_reader", "Read anywhere",
     "Page by page or as one long strip, entirely offline."),
    ("details", "2_library_list", "Everything in its place",
     "Sort, search and filter, rate and favourite."),
    ("lock", "5_app_lock", "Yours alone",
     "A PIN or your fingerprint, and no tracking of any kind."),
]


def features(shots, out):
    w, h = 1000, 1500
    for key, shot, title, line in FEATURES:
        if shot not in shots:
            continue
        c = background(w, h).convert("RGBA")
        d = ImageDraw.Draw(c)
        d.text((w // 2, 150), title, font=serif(84), fill=INK, anchor="ms")
        d.multiline_text((w // 2, 200), wrap(d, line, sans(38), w - 160), font=sans(38), fill=SOFT,
                         anchor="ma", align="center", spacing=10)
        place(c, phone(shots[shot], 560), ((w - 560 * 1.07) / 2, 330))
        c.convert("RGB").save(os.path.join(out, "feature-%s.png" % key), optimize=True)


def main():
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    src, icon_path, out = sys.argv[1:]
    os.makedirs(out, exist_ok=True)
    shots = {os.path.splitext(f)[0]: Image.open(os.path.join(src, f))
             for f in sorted(os.listdir(src)) if f.endswith(".png")}
    for needed in ("1_library_grid", "2_library_list", "3_reader"):
        if needed not in shots:
            sys.exit("missing %s.png in %s" % (needed, src))
    icon = Image.open(icon_path).convert("RGBA")
    hero(shots, icon, out)
    feature_graphic(shots, icon, out)
    features(shots, out)
    print("Wrote", ", ".join(sorted(f for f in os.listdir(out) if f.endswith(".png"))))


if __name__ == "__main__":
    main()
