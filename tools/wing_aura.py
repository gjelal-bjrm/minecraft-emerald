#!/usr/bin/env python3
"""
LA MATIERE VIVANTE DES AILES (cahier §123) : la planche des formes que WingAura fait bouger -- flammes, soie,
eclairs, flocons, feuilles -- et les couleurs du papillon.

    python tools/wing_aura.py            la planche (textures/wings/aura.png)
    python tools/wing_aura.py papillon   recolore la peinture du papillon (une seule fois)
"""
import colorsys
import math
import os
import random
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    "src/main/resources/assets/emeraldweapons/textures/wings")
T = 256


def smooth(a, b, x):
    t = max(0.0, min(1.0, (x - a) / (b - a)))
    return t * t * (3 - 2 * t)


def field(fn):
    im = Image.new("RGBA", (T, T))
    im.putdata([tuple(int(255 * max(0, min(1, c))) for c in fn((i % T + .5) / T, (i // T + .5) / T)) for i in range(T * T)])
    return im


def silk(u, v):
    y = v * 2 - 1
    a = (1 - abs(y) ** 2.2) * smooth(0, .12, u) * (1 - smooth(.45, 1, u))
    fold = .5 + .5 * math.sin(y * 7 + 2.4 * math.sin(u * 5) + 1.2 * math.sin(u * 11))
    line = max(0, math.sin(y * 15 + 3 * math.sin(u * 4))) ** 6
    w = .62 + .38 * fold
    return w, w, w, a * (.38 + .42 * fold + .5 * line)


def flame(hot):
    def fn(u, v):
        y = (v * 2 - 1) - .20 * math.sin(u * 7) * u
        half = .80 * (smooth(-.12, .22, u)) * (1 - u) ** .62 + .02
        lick = 1 + .22 * math.sin(u * 17 + (3 if y > 0 else 0)) * u
        d = abs(y) / max(.01, half * lick)
        body = 1 - smooth(.55, 1.0, d)
        core = 1 - smooth(0, .75, d + u * .55)
        a = body * smooth(0, .10, u) * (1 - smooth(.9, 1, u))
        if hot:
            return 1, .16 + .80 * core + .30 * (1 - u) * (1 - d if d < 1 else 0), .02 + .62 * core ** 2, a
        return .45 + .55 * core, .45 + .55 * core, .45 + .55 * core, a
    return fn


def dot(u, v):
    d = math.hypot(u * 2 - 1, v * 2 - 1)
    a = max(0, 1 - d) ** 2.2
    return 1, 1, 1, a


def star(u, v):
    x, y = abs(u * 2 - 1), abs(v * 2 - 1)
    arm = max(0, 1 - x) ** 2 * math.exp(-(y * 26) ** 2 / (1 + 6 * (1 - x))) + max(0, 1 - y) ** 2 * math.exp(-(x * 26) ** 2 / (1 + 6 * (1 - y)))
    glow = max(0, 1 - math.hypot(x, y) * 1.6) ** 3
    return 1, 1, 1, min(1, arm + glow)


def ray(u, v):
    y = abs(v * 2 - 1)
    return 1, 1, 1, (1 - y) ** 1.6 * smooth(0, .06, u) * (1 - u) ** 1.3


def bolt(u, v):
    y = abs(v * 2 - 1)
    core = 1 - smooth(.10, .24, y)
    halo = (1 - y) ** 2.4 * .55
    return .45 + .55 * core, .68 + .32 * core, 1, min(1, core + halo)


def facet(u, v):
    k = .72 + .28 * smooth(.2, .8, (u + v) / 2)
    if min(u, v, 1 - u, 1 - v) < .03:
        k = 1
    return k, k, k, 1


def eclipse(u, v):
    x, y = u * 2 - 1, v * 2 - 1
    d, a = math.hypot(x, y), math.atan2(y, x)
    if d < .50:
        return 0, 0, 0, 1
    ragged = .5 + .22 * math.sin(a * 5 + 1) + .16 * math.sin(a * 11 + 2) + .12 * math.sin(a * 23)
    reach = .60 + .34 * max(0, ragged)
    k = max(0, 1 - (d - .5) / (reach - .5))
    hot = max(0, 1 - (d - .5) / .07)
    return 1, .25 + .75 * hot, .32 + .6 * hot, min(1, k ** 1.5 + hot)


def smoke(rng):
    blobs = [(rng.gauss(0, .30), rng.gauss(0, .26), rng.uniform(.22, .45)) for _ in range(16)]

    def fn(u, v):
        x, y = u * 2 - 1, v * 2 - 1
        k = sum(max(0, 1 - math.hypot(x - a, y - b) / r) ** 1.6 for a, b, r in blobs)
        edge = max(0, 1 - math.hypot(x, y)) ** .5
        light = .55 + .45 * smooth(.5, -.6, y)
        return light, light, light, min(.85, k * .55) * edge
    return fn


def drawn(paint, glow=6):
    """Un dessin au trait, a quatre fois la taille, pose sur son propre halo."""
    im = Image.new("RGBA", (T * 4, T * 4), (255, 255, 255, 0))
    paint(ImageDraw.Draw(im), T * 4)
    im = im.resize((T, T), Image.LANCZOS)
    if not glow:
        return im
    halo = im.filter(ImageFilter.GaussianBlur(glow))
    halo.putalpha(halo.getchannel("A").point(lambda a: int(a * .7)))
    halo.alpha_composite(im)
    return halo


def flake(branches, thick):
    def paint(d, n):
        c = n / 2
        for k in range(6):
            a = k * math.pi / 3
            ux, uy = math.cos(a), math.sin(a)
            d.line((c, c, c + ux * n * .44, c + uy * n * .44), fill=(255, 255, 255, 255), width=thick)
            for at, size in branches:
                for s in (-1, 1):
                    b = a + s * math.pi / 3
                    x, y = c + ux * n * at, c + uy * n * at
                    d.line((x, y, x + math.cos(b) * n * size, y + math.sin(b) * n * size), fill=(235, 248, 255, 255), width=max(3, int(thick * .7)))
        r = n * .05
        d.regular_polygon((c, c, r * 1.6), 6, fill=(255, 255, 255, 255))
    return paint


def band(u, v):
    """Un anneau d'astrolabe : or, deux filets et des graduations."""
    y = abs(v * 2 - 1)
    edge = 1 if .62 < y < .92 else 0
    tick = y <= .62 and (u * 16) % 1 < (.30 if int(u * 16) % 4 == 0 else .12)
    a = 1 if edge or tick else .16 if y <= .62 else 0
    k = .80 + .20 * math.cos(u * math.tau * 2)
    return 1 * k, .80 * k, .38 * k, a


def leaf(d, n):
    pts = []
    for s in (1, -1):
        rng = range(0, 41) if s == 1 else range(40, -1, -1)
        for i in rng:
            t = i / 40
            pts.append((n * (.04 + .92 * t), n * (.5 + s * .27 * math.sin(math.pi * t ** .8) * (1 - .25 * t))))
    d.polygon(pts, fill=(36, 196, 92, 255))
    half = pts[:41] + [(n * .96, n * .5), (n * .04, n * .5)]
    d.polygon(half, fill=(98, 240, 138, 255))
    d.line((n * .02, n * .5, n * .95, n * .5), fill=(255, 236, 150, 255), width=n // 60)
    for i in range(1, 7):
        x = n * (.10 + .12 * i)
        for s in (1, -1):
            d.line((x, n * .5, x + n * .09, n * (.5 + s * .15)), fill=(190, 255, 190, 255), width=n // 130)


def flower(d, n):
    c = n / 2
    for ring, (reach, col) in enumerate(((.47, (28, 190, 110)), (.36, (120, 246, 160)), (.24, (232, 255, 214)))):
        for k in range(7):
            a = (k + ring * .5) * math.tau / 7
            pts = []
            for i in range(25):
                t = i / 24 * 2 - 1
                rad = n * reach * (1 - abs(t) ** 2.4 * .72)
                b = a + t * math.tau / 15
                pts.append((c + math.cos(b) * rad, c + math.sin(b) * rad))
            d.polygon([(c, c)] + pts, fill=col + (255,), outline=(16, 110, 70, 255), width=n // 160)
    d.ellipse((c - n * .07, c - n * .07, c + n * .07, c + n * .07), fill=(255, 214, 96, 255))


def recolour():
    """« Trop fades comparees a toutes les autres » : la nacre prend un degrade, du turquoise a l'or ; le noir reste."""
    path = os.path.join(ROOT, "papillon.png")
    im = Image.open(path).convert("RGBA")
    w, h = im.size
    stops = [(0.0, (255, 196, 60)), (.22, (255, 104, 150)), (.42, (196, 84, 255)), (.62, (72, 110, 255)), (.82, (24, 208, 255)), (1.0, (70, 255, 200))]
    out = []
    for i, (r, g, b, a) in enumerate(im.get_flattened_data()):
        l = (r * .3 + g * .59 + b * .11) / 255
        x, y = (i % w) / w - .16, .72 - (i // w) / h
        if a == 0 or l < .12:
            out.append((r, g, b, a))
            continue
        t = math.hypot(x, y) / .98 + .05 * math.sin(math.atan2(y, x) * 9)
        if y < .055:
            t = max(0, min(1, (t * 3.2) if t < .28 else 1.0 - (t - .28) * 1.75))
        t = max(0, min(.9999, t))
        for (p, c), (q, e) in zip(stops, stops[1:]):
            if p <= t <= q:
                f = (t - p) / (q - p)
                tint = [c[k] + (e[k] - c[k]) * f for k in range(3)]
        # l'ombre et les veines d'origine restent ; les reflets les plus clairs, presque blancs
        k = l ** 1.5 * 1.18
        shine = smooth(.86, 1.0, l) * .55
        keep = smooth(.12, .40, l) * .92
        col = [min(255, tint[j] * k + (255 - tint[j] * k) * shine) for j in range(3)]
        out.append(tuple(int(o + (n - o) * keep) for o, n in zip((r, g, b), col)) + (a,))
    im.putdata(out)
    im.save(path, optimize=True)


def main():
    if "papillon" in sys.argv:
        recolour()
    rng = random.Random(7)
    paint = Image.open(os.path.join(ROOT, "papillon.png")).convert("RGBA").resize((T, T), Image.LANCZOS)
    tiles = [field(silk), field(flame(True)), field(flame(False)), field(dot),
             field(star), drawn(flake([(.18, .10), (.30, .08)], 34)), drawn(flake([(.10, .07), (.17, .13), (.25, .15), (.33, .09), (.39, .05)], 20), 4), field(band),
             field(smoke(rng)), drawn(leaf, 0), paint, field(ray),
             field(bolt), field(eclipse), drawn(flower, 0), field(facet)]
    sheet = Image.new("RGBA", (T * 4, T * 4), (0, 0, 0, 0))
    for i, t in enumerate(tiles):
        sheet.paste(t, (i % 4 * T, i // 4 * T))
    sheet.save(os.path.join(ROOT, "aura.png"), optimize=True)


if __name__ == "__main__":
    main()
