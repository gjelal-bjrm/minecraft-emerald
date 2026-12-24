#!/usr/bin/env python3
"""
La Foret d'Arcencium (cahier §124) : trois essences de plus, leurs feuilles, et le sous-bois.

Memes regles que plants_texture.py et log_texture.py : 32x32 pour les plantes et 64x64 pour les
troncs, des carres et des rectangles, et pour chaque plante une couche « _glow » animee.
Chaque essence a SON dessin de feuille, pas la meme feuille d'une autre couleur :
    prism   feuilles larges qui se chevauchent, arc-en-ciel      (prism_leaves, refaites ici)
    violet  aiguilles en eventail, serrees comme un sapin
    amber   bouquets de fleurs, petales clairs sur coeur sombre
    azure   longues meches qui pendent

Usage :
    python tools/forest_texture.py              # apercus seulement (tools/preview/blocks)
    python tools/forest_texture.py --install    # ecrit les textures dans le mod
"""

import colorsys
import math
import os
import random
import sys

from PIL import Image

import log_texture as wood
from planks_texture import NFRAMES, PV_DIR, h
from plants_texture import GRASS, N, blade, glow_frames, ramp, solid
from world_textures import write

# les trois tons d'une essence, et l'arc de teintes de sa lueur (debut, largeur)
ESSENCES = {
    "prism": (((14, 46, 44), (38, 104, 84), (124, 196, 146)), (0.0, 1.0)),
    "violet": (((34, 16, 62), (92, 48, 142), (176, 130, 226)), (0.68, 0.26)),
    "amber": (((122, 34, 44), (240, 104, 72), (255, 200, 130)), (0.92, 0.24)),
    "azure": (((10, 42, 74), (30, 112, 150), (128, 222, 226)), (0.44, 0.22)),
}
BARKS = {
    "violet": [(16, 10, 24), (44, 30, 58), (76, 56, 92), (118, 96, 134)],
    "amber": [(34, 14, 12), (84, 40, 32), (132, 74, 54), (186, 122, 88)],
    "azure": [(12, 20, 26), (40, 58, 66), (78, 100, 106), (142, 160, 160)],
}


def arc(name, t):
    """Une teinte de l'essence ; t va et vient, sans couture."""
    a, w = ESSENCES[name][1]
    return (a + t) % 1.0 if w >= 1 else (a + w * (0.5 - 0.5 * math.cos(2 * math.pi * t))) % 1.0


def glow(spots, name, floor=0.5):
    """spots : {(x, y): (phase, eclat)} -> huit images, dans les teintes de l'essence."""
    res = []
    cs = ESSENCES[name][0] if name in ESSENCES else GRASS
    for fr in range(NFRAMES):
        im = Image.new("RGBA", (N, N), (0, 0, 0, 0))
        px = im.load()
        t = fr / NFRAMES
        for (x, y), (ph, v) in spots.items():
            k = floor + (1 - floor) * (0.5 + 0.5 * math.sin(2 * math.pi * (ph * 2 + t)))
            col = colorsys.hsv_to_rgb(arc(name, ph + t), 0.62 - 0.24 * v, 0.60 + 0.40 * v)
            g = ramp(cs, 0.40 + 0.3 * v)
            px[x, y] = tuple(int(round(g[i] + (col[i] * 255 - g[i]) * k)) for i in range(3)) + (255,)
        res.append(im)
    return res


def holes(im, tones, dark):
    px = im.load()
    for x in range(N):                                    # un trou garde un ton sombre (mipmaps)
        for y in range(N):
            if (x, y) not in tones:
                px[x, y] = tuple(dark) + (0,)
    return im


def foliage(name, var):
    """Le feuillage d'une essence : des touches posees du fond vers l'avant, les dernieres plus claires."""
    rnd = random.Random(900 + var * 17 + sum(map(ord, name)))
    cs = ESSENCES[name][0]
    tones, owner, tip = {}, {}, {}

    def put(x, y, s, i, t=0.0):
        p = (x % N, y % N)
        tones[p], owner[p], tip[p] = s, i, t

    if name == "prism":                                   # une grande feuille : nervure claire, bord sombre
        count = 60
        for i in range(count):
            x, y, d = rnd.randrange(N), rnd.randrange(N), rnd.choice(((1, 1), (-1, 1), (1, -1), (-1, -1)))
            base = 0.14 + 0.44 * i / count + rnd.uniform(-0.05, 0.05)
            for a in range(7):
                w = (1, 2, 3, 3, 3, 2, 1)[a]
                for b in range(-w // 2, w // 2 + 1):
                    edge = abs(b) >= w // 2
                    s = base + (0.24 if b == 0 else 0) - (0.10 if edge else 0) + 0.02 * a
                    put(x + d[0] * (a + b), y + d[1] * (a - b), s, i, a / 6)
                    if b < w // 2:                        # en biais, une case sur deux resterait vide
                        put(x + d[0] * (a + b + 1), y + d[1] * (a - b), s - 0.05, i, a / 6)
        lit, most = 4, 0.35
    elif name == "violet":                                # un eventail d'aiguilles
        count = 60
        for i in range(count):
            x, y = rnd.randrange(N), rnd.randrange(N)
            base = 0.06 + 0.46 * i / count + rnd.uniform(-0.05, 0.05)
            for k, (dx, dy) in enumerate(((-1, 0.45), (-0.8, 0.9), (0, 1), (0.8, 0.9), (1, 0.45))):
                for a in range(6 if k in (1, 2, 3) else 5):
                    put(int(round(x + dx * a)), int(round(y + dy * a)), base + (0.10 if k == 2 else 0) + 0.07 * a, i, a / 5)
        lit, most = 3, 0.55
    elif name == "amber":                                 # des bouquets : quatre petales, un coeur
        count = 104
        for i in range(count):
            x, y = rnd.randrange(N), rnd.randrange(N)
            base = 0.22 + 0.46 * i / count + rnd.uniform(-0.06, 0.06)
            big = i % 3 == 0
            for a in range(-2 if big else -1, 3 if big else 2):
                for b in range(-2 if big else -1, 3 if big else 2):
                    if big and abs(a) == 2 and abs(b) == 2:
                        continue
                    core = a == 0 and b == 0
                    gap = big and abs(a) == abs(b) == 1
                    put(x + a, y + b, base - 0.24 if core else base - 0.08 if gap else base + 0.16 - 0.06 * (a + b > 0), i, 0 if core else 1)
        lit, most = 4, 0.5
    else:                                                 # azure : des meches de deux pixels, qui pendent
        count = 58
        for i in range(count):
            x, y, n = rnd.randrange(N), rnd.randrange(N), rnd.randrange(7, 15)
            base = 0.12 + 0.44 * i / count
            for a in range(n):
                s = base + 0.20 * a / n
                put(x, y + a, s + 0.12, i, a / n)
                if a % 4 != 3:
                    put(x + 1, y + a, s - 0.06, i, a / n)
                if a % 4 == 1:
                    put(x - 1, y + a, s + 0.04, i, a / n)
        lit, most = 3, 0.6
    spots = {}
    for p, i in owner.items():
        if i % lit == 0 and i > count * 0.3 and tip[p] >= most:
            spots[p] = ((p[0] + p[1]) / N * 0.5 + 0.2 * h(i, var, 101), max(0.0, min(1.0, tones[p] * 1.25)))
    return holes(solid(tones, cs), tones, cs[0]), glow(spots, name, 0.45)


# ------------------------------------------------------------------ le sous-bois

GREEN = GRASS
TEAL = ((14, 52, 58), (36, 116, 108), (134, 210, 172))


class Plant:
    """Une plante sur une toile de 32 de large et 32 ou 64 de haut : du vert, puis ce qui luit."""

    def __init__(self, tall=False, green=GREEN):
        self.h, self.green = (64 if tall else 32), green
        self.tones, self.spots, self.flat = {}, {}, {}

    def dot(self, x, y, s):
        if 0 <= x < N and 0 <= y < self.h:
            self.tones[x, y] = s
            self.spots.pop((x, y), None)

    def light(self, x, y, hue, v, sat=0.6):
        if 0 <= x < N and 0 <= y < self.h:
            self.spots[x, y] = (hue, v, sat)

    def stem(self, x, top, lean=0, wide=2):
        """De la terre au sommet ; rend l'abscisse du sommet."""
        n = self.h - top
        for y in range(top, self.h):
            t = (self.h - 1 - y) / max(1, n - 1)
            cx = x + int(round(lean * t * t))
            for w in range(wide):
                self.dot(cx + w, y, 0.54 - 0.24 * w)
        return x + lean

    def leaf(self, x, y, side, n, rise=2):
        for k in range(n):
            yy = y - k // rise - (1 if k > n - 3 else 0)
            for w in range(3 if 1 <= k <= n - 3 else 2):
                self.dot(x + side * (k + 1), yy + w, 0.70 - 0.18 * w)

    def blade(self, x, top, lean, shade=0.0, wide=1, hue=None, reach=0.5):
        n = self.h - top
        for y in range(top, self.h):
            t = (self.h - 1 - y) / max(1, n - 1)
            cx = x + int(round(lean * t * t))
            for w in range(wide if t < 0.6 else 1):
                self.dot(cx + w, y, 0.26 + shade + 0.42 * t - 0.12 * w)
                if hue is not None and t > reach:
                    self.light(cx + w, y, hue + (y - top) / 60.0, (t - reach) / (1 - reach))

    def box(self, x, y, w, hh, hue, sat=0.6, lo=0.30, hi=0.95):
        """Un petale : clair en haut a gauche, sombre en bas a droite."""
        for a in range(w):
            for b in range(hh):
                v = hi if a == 0 or b == 0 else lo if a == w - 1 or b == hh - 1 else (lo + hi) / 2
                self.light(x + a, y + b, hue, v, sat)

    def heart(self, x, y, w, hh, col=(255, 240, 190)):
        for a in range(w):
            for b in range(hh):
                rim = a in (0, w - 1) or b in (0, hh - 1)
                self.flat[x + a, y + b] = tuple(int(c * (0.86 if rim and w > 2 else 1)) for c in col)

    def bake(self, swing=0.06, name=None):
        base = Image.new("RGBA", (N, self.h), (0, 0, 0, 0))
        px = base.load()
        for (x, y), s in self.tones.items():
            px[x, y] = ramp(self.green, s) + (255,)
        frames = []
        for fr in range(NFRAMES):
            im = Image.new("RGBA", (N, self.h), (0, 0, 0, 0))
            q = im.load()
            t = fr / NFRAMES
            for (x, y), (hu, v, sat) in self.spots.items():
                k = 0.5 + 0.5 * math.sin(2 * math.pi * (t + y / 40.0))
                hh = hu + swing * math.sin(2 * math.pi * (t + (x + y) / 48.0)) if swing < 1 else hu + t
                c = colorsys.hsv_to_rgb(hh % 1.0, sat * (1.12 - 0.42 * v), min(1.0, (0.52 + 0.48 * v) * (0.86 + 0.14 * k)))
                q[x, y] = tuple(int(255 * i) for i in c) + (255,)
            for (x, y), c in self.flat.items():
                if 0 <= x < N and 0 <= y < self.h:
                    q[x, y] = c + (255,)
            frames.append(im)
        first = frames[0].load()                           # le vert porte aussi la fleur (l'objet, le lointain)
        for x in range(N):
            for y in range(self.h):
                if first[x, y][3]:
                    px[x, y] = first[x, y]
        return base, frames


def short_grass(var):
    p, rnd = Plant(green=(GREEN, TEAL, GREEN)[var]), random.Random(300 + var)
    n = (17, 14, 19)[var]
    for i in range(n):
        x = 2 + int(28 * (i + 0.5) / n) + rnd.randrange(-1, 2)
        p.blade(x, rnd.randrange(12, 25), rnd.choice((-3, -2, -1, 1, 2, 3)), rnd.uniform(-0.06, 0.08), 1 + i % 2,
                h(i, var, 301) if i % 3 == 0 else None, 0.62)
    return p.bake(1)


def fern():
    """Trois crosses : une nervure, des folioles qui raccourcissent."""
    p = Plant(green=TEAL)
    for x, top, lean in ((9, 9, -6), (21, 12, 6), (15, 3, 1)):
        n = 32 - top
        for y in range(top, 32):
            t = (31 - y) / (n - 1)
            cx = x + int(round(lean * t * t))
            p.dot(cx, y, 0.36 + 0.3 * t)
            if y % 3 == 0 and 0.15 < t < 0.98:
                w = max(1, int(round(6 * math.sin(math.pi * min(1, t * 0.9 + 0.18)))))
                for s in (-1, 1):
                    for a in range(1, w + 1):
                        p.dot(cx + s * a, y - a // 3, 0.72 - 0.05 * a)
                        p.dot(cx + s * a, y - a // 3 + 1, 0.40)
                    p.light(cx + s * w, y - w // 3, 0.42 + 0.12 * t, 0.9, 0.5)
    return p.bake(0.08)


def bell():
    """Clochette d'aurore : une hampe courbe, quatre cloches qui pendent."""
    p = Plant(green=TEAL)
    p.stem(12, 5, 5)
    p.leaf(12, 27, -1, 6)
    p.leaf(13, 24, 1, 6)
    for x, y, s, hu in ((17, 6, 1, 0.52), (11, 9, -1, 0.56), (16, 14, 1, 0.60), (8, 16, -1, 0.64)):
        for a in range(3):
            p.dot(x + s * a, y - 1, 0.6)
        x0 = x + (2 if s > 0 else -6)
        p.box(x0 + 1, y, 4, 3, hu, 0.55)
        p.box(x0, y + 3, 6, 4, hu, 0.62)
        for a in (0, 2, 3, 5):
            p.light(x0 + a, y + 7, hu, 0.95, 0.35)
        p.heart(x0 + 2, y + 6, 2, 3, (255, 250, 214))
    return p.bake()


def tulip():
    """Tulipe de braise : trois calices, du jaune au pied au rouge en haut."""
    p = Plant()
    for x, top, lean, big in ((7, 15, -2, 0), (23, 17, 2, 0), (15, 10, 0, 1)):
        x1 = p.stem(x, top, lean)
        w = 8 if big else 6
        hh = 10 if big else 8
        x0 = x1 - w // 2 + 1
        for b in range(hh):
            t = b / (hh - 1)
            for a in range(w):
                if b < 2 and a % 3 == 2 or b == hh - 1 and a in (0, w - 1):
                    continue
                side = 0.95 if a < 2 else 0.35 if a > w - 3 else 0.7
                p.light(x0 + a, top - hh + 1 + b, 0.0 + 0.12 * t, side, 0.80 - 0.15 * t)
    p.leaf(14, 28, -1, 8, 1)
    p.leaf(16, 26, 1, 8, 1)
    return p.bake(0.03)


def daisy():
    """Marguerites de lune : un bouquet bas, blanc bleute, coeurs dores."""
    p = Plant()
    for x, y in ((6, 17), (15, 11), (25, 15), (11, 23), (21, 22)):
        p.stem(x, y, 0, 1)
        for dx, dy, w, hh in ((-1, -4, 3, 3), (-1, 2, 3, 3), (-4, -1, 3, 3), (2, -1, 3, 3)):
            p.box(x + dx, y + dy, w, hh, 0.60, 0.16, 0.62, 1.0)
        p.heart(x - 1, y - 1, 3, 3, (255, 206, 92))
    for x, s in ((6, -1), (15, 1), (25, 1), (15, -1)):
        p.leaf(x, 30, s, 4)
    return p.bake(0.10)


def spire():
    """Epi violet : des etages de petites fleurs carrees, de plus en plus serres."""
    p = Plant()
    for x0, top in ((9, 8), (21, 13), (15, 2)):
        p.stem(x0, top, 0, 1)
        y, k = top, 0
        while y < 25:
            w = min(3, 1 + (y - top) // 6)
            for s in (-1, 1):
                p.box(x0 + (1 if s > 0 else -w), y + (k + (s > 0)) % 2, w, 2, 0.74 + 0.10 * (y - top) / 20, 0.62)
            p.light(x0, y, 0.80, 1.0, 0.3)
            y += 3
            k += 1
        p.leaf(x0, 30, -1 if x0 < 15 else 1, 5)
    return p.bake()


def cap():
    """Champignons-lueur : trois chapeaux plats, des pastilles carrees, un pied pale."""
    p = Plant()
    for x, y, w, hu in ((4, 20, 9, 0.47), (18, 23, 8, 0.52), (10, 10, 13, 0.44)):
        cx = x + w // 2
        for yy in range(y + 4, 32):
            for a in range(3 if w > 9 else 2):
                p.flat[cx - 1 + a, yy] = ((206, 226, 214), (172, 200, 192), (128, 160, 158))[a]
        for b in range(5):
            inset = (3, 1, 0, 0, 1)[b] if w > 9 else (2, 1, 0, 0, 1)[b]
            for a in range(inset, w - inset):
                v = 0.28 if b == 4 else 0.95 if b == 0 else 0.72 - 0.35 * a / w
                p.light(x + a, y + b, hu, v, 0.70)
        for a, b in ((2, 1), (w - 4, 2), (w // 2, 0)):
            for i in range(2):
                p.flat[x + a + i, y + b + 1] = (240, 255, 236)
    return p.bake(0.05)


def tall_grass():
    p, rnd = Plant(True), random.Random(77)
    for i in range(15):
        x = 1 + 2 * i
        p.blade(x, rnd.choice((4, 9, 14, 20, 26, 33)), rnd.choice((-5, -3, -2, 2, 3, 5)), rnd.uniform(-0.06, 0.06), 2,
                h(i, 1, 78) if i % 3 == 0 else None, 0.70)
    for x, top in ((8, 6), (20, 2), (26, 12)):              # des epis carres
        p.stem(x, top, 0, 1)
        for k in range(6):
            p.box(x - 1 + (k % 2), top + k * 2, 2, 2, 0.10 + 0.03 * k, 0.45)
    return p.bake(1)


def lily():
    """Grand lys solaire : une grande fleur ouverte, deux boutons."""
    p = Plant(True)
    p.stem(15, 16)
    for y, s, n in ((54, -1, 9), (48, 1, 9), (40, -1, 7), (34, 1, 6)):
        p.leaf(15 if s < 0 else 16, y, s, n)
    cx, cy = 12, 8
    for dx, dy, w, hh, hu in ((0, -8, 8, 8, 0.12), (0, 8, 8, 8, 0.05), (-8, 0, 8, 8, 0.10), (8, 0, 8, 8, 0.07),
                              (-5, -5, 5, 5, 0.13), (8, -5, 5, 5, 0.13), (-5, 8, 5, 5, 0.04), (8, 8, 5, 5, 0.04)):
        p.box(cx + dx, cy + dy, w, hh, hu, 0.72, 0.42)
    p.heart(cx, cy, 8, 8, (255, 244, 196))
    p.heart(cx + 2, cy + 2, 4, 4, (255, 186, 76))
    for x, y, s in ((5, 30, -1), (24, 26, 1)):
        for k in range(8):
            p.dot(15 + s * k, 38 - k + (0 if s < 0 else -4), 0.5)
        p.box(x, y, 5, 6, 0.09, 0.7)
    return p.bake(0.03)


def orchid():
    """Orchidee azur : une hampe qui se courbe, six fleurs en cascade."""
    p = Plant(True, TEAL)
    p.stem(9, 8, 9)
    for y, s, n in ((58, -1, 8), (56, 1, 11), (50, 1, 8)):
        p.leaf(9, y, s, n, 3)
    for i, (x, y) in enumerate(((15, 5), (20, 13), (10, 15), (18, 23), (7, 25), (14, 33))):
        hu = 0.50 + 0.035 * i
        p.box(x + 2, y, 4, 4, hu, 0.55)
        p.box(x - 1, y + 3, 4, 4, hu, 0.62)
        p.box(x + 5, y + 3, 4, 4, hu, 0.62)
        p.box(x + 2, y + 6, 4, 5, hu + 0.28, 0.45)
        p.heart(x + 3, y + 4, 2, 2, (255, 246, 204))
    return p.bake()


def petals():
    """Quatre groupes de petales vus du dessus (meme decoupe que les petales roses du jeu)."""
    p, rnd = Plant(), random.Random(12)
    for q, (ox, oy) in enumerate(((0, 0), (16, 0), (0, 16), (16, 16))):
        for x, y, hu in ((ox + 2, oy + 2, 0.90), (ox + 8, oy + 7, 0.12), (ox + 2, oy + 10, 0.50)):
            hu += 0.06 * q
            for a, b in ((1, 0), (0, 1), (3, 1), (1, 3)):
                p.box(x + a, y + b, 2, 2, hu, 0.42, 0.6)
            p.flat[x + 2, y + 2] = p.flat[x + 1, y + 2] = (255, 242, 180)
    return p.bake()


def vine(end):
    """Liane de lumiere : un cordon, des feuilles par paires, des perles qui luisent."""
    p = Plant(green=TEAL)
    bottom = 24 if end else 32
    for i, (x, stop) in enumerate(((7, bottom - 6), (16, bottom), (25, bottom - 3))):
        stop = stop if end else 32
        for y in range(stop):
            p.dot(x, y, 0.46 if (y // 4 + i) % 2 else 0.60)
        for y in range(2 + 3 * i, stop - 2, 8):
            for s in (-1, 1):
                for a in range(1, 4):
                    p.dot(x + s * a, y + a // 2 + (s > 0) * 3, 0.78 - 0.12 * a)
                    p.dot(x + s * a, y + a // 2 + 1 + (s > 0) * 3, 0.42)
            p.box(x - 1, y + 5, 3, 3, 0.14 + 0.36 * i, 0.5, 0.6)
        if end:
            p.box(x - 2, stop - 1, 5, 5, 0.14 + 0.36 * i, 0.55, 0.55)
            p.heart(x - 1, stop, 3, 3, (255, 252, 226))
    return p.bake()


def crystal():
    """La matiere des pousses de cristal : des facettes en marches, lisses."""
    p = Plant()
    for x in range(N):
        for y in range(N):
            f = (x + (y // 8) * 5) // 8
            v = 0.42 + 0.34 * h(f, y // 8, 55) + (0.22 if x % 8 == 0 else 0) - (0.14 if x % 8 == 7 else 0)
            p.light(x, y, 0.5 + 0.4 * y / N + 0.08 * h(f, 0, 56), min(1.0, v), 0.50)
    return p.bake(0.12)


def sapling(name):
    """La pousse d'une essence : le port de l'arbre, en petit."""
    p, rnd = Plant(green=ESSENCES[name][0]), random.Random(5)
    trunk = {}
    for y in range(12 if name != "azure" else 9, N):
        trunk[15, y], trunk[16, y] = 0.62, 0.36
    hu = ESSENCES[name][1][0]
    if name == "violet":                                  # un petit sapin
        for k, (y, w) in enumerate(((2, 2), (6, 5), (11, 8), (17, 11))):
            for b in range(5):
                ww = max(1, w - (4 - b) * w // 6)
                for a in range(-ww, ww + 1):
                    p.dot(15 + a, y + b, 0.34 + 0.10 * b + 0.12 * (h(a, y + b, 9) - 0.5))
                    if b == 4 and a % 2 == 0:
                        p.light(15 + a, y + b, hu + 0.08 * h(a, k, 3), 0.9, 0.5)
    elif name == "amber":                                 # un parasol en fleurs
        for i in range(46):
            a, r = rnd.uniform(math.pi, 2 * math.pi), rnd.random() ** 0.5
            x, y = int(15 + 12 * r * math.cos(a)), int(15 + 11 * r * math.sin(a) + rnd.randrange(0, 4))
            if i % 3 == 0:
                p.box(x - 1, y - 1, 3, 3, hu + 0.12 * h(i, 0, 4), 0.42, 0.55)
            else:
                for q in range(9):
                    p.dot(x - 1 + q % 3, y - 1 + q // 3, 0.44 + 0.34 * h(i, q, 5))
    else:                                                 # un saule
        for x in range(4, 28):
            top = 4 + abs(x - 15) ** 2 // 26
            n = 9 + int(9 * h(x, 0, 6))
            for y in range(top, min(28, top + n)):
                p.dot(x, y, 0.70 - 0.02 * (y - top) - 0.16 * (x % 2))
            p.light(x, min(27, top + n - 1), hu + 0.10 * h(x, 0, 7), 0.95, 0.45)
            p.light(x, min(27, top + n - 2), hu + 0.10 * h(x, 0, 7), 0.6, 0.5)
    im, frames = p.bake(0.05)
    under = solid(trunk, tuple(BARKS[name][1:]))
    under.alpha_composite(im)
    return under, frames


def logs(name):
    """Le tronc de Prisme, dans l'ecorce et les teintes de l'essence (log_texture.py)."""
    keep = wood.BARK, wood.color
    wood.BARK = BARKS[name]
    wood.color = lambda hue: tuple(255 * v for v in colorsys.hsv_to_rgb(arc(name, hue), 0.56, 0.92))
    try:
        out = {}
        for var in range(3):
            s = "_%d" % var if var else ""
            out[name + "_prism_log" + s] = wood.frames(wood.bark(var))
            out[name + "_prism_log_top" + s] = wood.frames(wood.end(var))
        return out
    finally:
        wood.BARK, wood.color = keep


def everything(trunks=True):
    out = {}

    def add(name, pair, tall=False):
        im, glows = pair
        if tall:
            for part, y in (("_top", 0), ("_bottom", 32)):
                out[name + part] = [im.crop((0, y, N, y + 32))]
                out[name + "_glow" + part] = [g.crop((0, y, N, y + 32)) for g in glows]
        else:
            out[name], out[name + "_glow"] = [im], glows

    for e in ESSENCES:
        base = "prism_leaves" if e == "prism" else e + "_prism_leaves"
        for v in range(3):
            s = "_%d" % v if v else ""
            im, g = foliage(e, v)
            out[base + s], out[base + "_glow" + s] = [im], g
        if e != "prism":
            add(e + "_prism_sapling", sapling(e))
            if trunks:
                out.update(logs(e))
    for v in range(3):
        s = "_%d" % v if v else ""
        im, g = short_grass(v)
        out["prism_grass" + s], out["prism_grass_glow" + s] = [im], g
    for name, fn in (("prism_fern", fern), ("dawn_bell", bell), ("ember_tulip", tulip), ("moon_daisy", daisy), ("violet_spire", spire),
                     ("glowcap", cap), ("prism_petals", petals), ("crystal_sprout", crystal)):
        add(name, fn())
    add("light_vine", vine(False))
    add("light_vine_tip", vine(True))
    for name, fn in (("tall_prism_grass", tall_grass), ("sun_lily", lily), ("azure_orchid", orchid)):
        add(name, fn(), True)
    return out


def main():
    install = "--install" in sys.argv
    tex = everything("--sans-tronc" not in sys.argv)
    write(tex, install)
    names = [n for n in tex if "_glow" not in n]
    cols = 9
    sheet = Image.new("RGBA", (cols * 204, (len(names) + cols - 1) // cols * 204), (74, 86, 78, 255))
    for i, n in enumerate(names):
        im = tex[n][0].copy()
        g = n.replace("_top", "_glow_top").replace("_bottom", "_glow_bottom")
        for cand in (g, n + "_glow", n[:-2] + "_glow" + n[-2:]):
            if cand != n and cand in tex:
                im.alpha_composite(tex[cand][2])
                break
        sheet.alpha_composite(im.resize((200, 200), Image.NEAREST), (i % cols * 204, i // cols * 204))
    sheet.convert("RGB").save(os.path.join(PV_DIR, "foret.png"))


if __name__ == "__main__":
    main()
