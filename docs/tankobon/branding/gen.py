"""Tankobon mark: three book spines, the right one leaning on the middle one. 24x24 units."""
import math, sys, os
from PIL import Image, ImageDraw

INK = (0x1F, 0x2A, 0x44)      # launcher background
PAPER = (0xF3, 0xE9, 0xD2)    # books

def rrect(x0, y0, x1, y1, r, n=6):
    pts = []
    for cx, cy, a0 in ((x1-r, y0+r, -90), (x1-r, y1-r, 0), (x0+r, y1-r, 90), (x0+r, y0+r, 180)):
        for i in range(n+1):
            a = math.radians(a0 + 90*i/n)
            pts.append((cx + r*math.cos(a), cy + r*math.sin(a)))
    return pts

def rot(pts, px, py, deg):
    a = math.radians(deg); c, s = math.cos(a), math.sin(a)
    return [(px + (x-px)*c - (y-py)*s, py + (x-px)*s + (y-py)*c) for x, y in pts]

def book(x0, y0, x1, y1):
    """outer shape + two band holes"""
    holes = [rrect(x0+0.8, y0+1.6, x1-0.8, y0+2.4, 0.3, 3),
             rrect(x0+0.8, y1-3.0, x1-0.8, y1-2.2, 0.3, 3)]
    return [rrect(x0, y0, x1, y1, 0.6)] + holes

def shapes():
    a = book(3.9, 4.0, 8.4, 20.0)
    b = book(9.4, 6.5, 13.4, 20.0)
    c = [rot(p, 16.27, 20.0, -12) for p in book(16.27, 5.0, 20.27, 20.0)]
    return [a, b, c]

def path_data(scale=1.0, dx=0.0, dy=0.0):
    out = []
    for bk in shapes():
        for poly in bk:
            pts = [(x*scale+dx, y*scale+dy) for x, y in poly]
            out.append("M" + " L".join(f"{x:.3f},{y:.3f}" for x, y in pts) + " Z")
    return " ".join(out)

def png(size, bg=INK, fg=PAPER, round_=False, pad=0.0, ss=8):
    S = size*ss
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if bg is not None:
        if round_: d.ellipse((0, 0, S-1, S-1), fill=bg)
        else: d.rounded_rectangle((0, 0, S-1, S-1), radius=S*0.18, fill=bg)
    k = S*(1-2*pad)/24; off = S*pad
    for bk in shapes():
        d.polygon([(x*k+off, y*k+off) for x, y in bk[0]], fill=fg)
        for h in bk[1:]:
            d.polygon([(x*k+off, y*k+off) for x, y in h], fill=bg if bg else (0, 0, 0, 0))
    return im.resize((size, size), Image.LANCZOS)

if __name__ == "__main__":
    out = sys.argv[1]
    png(512, pad=0.12).save(os.path.join(out, "preview_512.png"))
    png(96, pad=0.12, round_=True).save(os.path.join(out, "preview_round_96.png"))
    png(48, bg=None, fg=(255,255,255)).save(os.path.join(out, "preview_notif_48.png"))
