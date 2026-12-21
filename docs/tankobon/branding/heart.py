"""Tankobon mark, Hendroid style: four book spines whose backs form a heart, white on purple
with a flat long shadow. Units: a 24 x 24 grid."""
import math

BG = (0x47, 0x00, 0x47)      # Hendroid purple
SHADOW = (0x2B, 0x00, 0x2B)  # long shadow
FG = (0xFF, 0xFF, 0xFF)      # books
ACCENT = (0x74, 0x34, 0x74)  # spine bands

N_BOOKS = 4
GAP = 0.7          # between spines, in grid units
CENTER = (12.31, 12.49)
SIZE = 17.0         # heart width
TILT = -12.0        # degrees, like Hendroid's tilted card
SHADOW_LEN = 40.0

def heart(n=240):
    pts = []
    for i in range(n):
        t = 2 * math.pi * i / n
        x = 16 * math.sin(t) ** 3
        y = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
        pts.append((x, y))
    return pts  # x in [-16, 16], y in about [-12, 17] (y down)

def clip(poly, x0, x1):
    """Sutherland-Hodgman against the strip x0 <= x <= x1"""
    def cut(pts, inside, inter):
        out = []
        for i in range(len(pts)):
            a, b = pts[i - 1], pts[i]
            if inside(b):
                if not inside(a): out.append(inter(a, b))
                out.append(b)
            elif inside(a):
                out.append(inter(a, b))
        return out
    def ix(xc):
        return lambda a, b: (xc, a[1] + (b[1] - a[1]) * (xc - a[0]) / (b[0] - a[0]))
    p = cut(poly, lambda q: q[0] >= x0, ix(x0))
    return cut(p, lambda q: q[0] <= x1, ix(x1))

def clip_y(poly, y0, y1):
    sw = [(y, x) for x, y in poly]
    return [(x, y) for y, x in clip(sw, y0, y1)]

def transform(pts):
    k = SIZE / 32.0
    a = math.radians(TILT); c, s = math.cos(a), math.sin(a)
    out = []
    for x, y in pts:
        x, y = x * k, (y - 2.5) * k
        out.append((CENTER[0] + x * c - y * s, CENTER[1] + x * s + y * c))
    return out

def books():
    """[(spine polygon, [band polygons])] in grid units"""
    h = heart()
    w = 32.0 / N_BOOKS
    g = GAP * 32.0 / SIZE
    res = []
    for i in range(N_BOOKS):
        x0 = -16 + i * w + (g / 2 if i else -1)
        x1 = -16 + (i + 1) * w - (g / 2 if i < N_BOOKS - 1 else -1)
        spine = clip(h, x0, x1)
        ys = [y for _, y in spine]
        top, bot = min(ys), max(ys)
        span = bot - top
        bands = []
        line = 0.42 * 32.0 / SIZE      # rule thickness
        step = 0.95 * 32.0 / SIZE      # rule spacing
        for f in (0.12, 0.70):
            for j in range(2):
                y0 = top + span * f + j * step
                band = clip_y(spine, y0, y0 + line)
                if len(band) >= 3: bands.append(band)
        res.append((transform(spine), [transform(b) for b in bands]))
    return res
