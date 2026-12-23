#!/usr/bin/env python3
"""
Buche de Prisme (prism_log, prism_log_top) : 64x64, 8 images, en plusieurs variantes.

Remplace la version tiree des images de reference (log_from_refs.py), rejetee : ses
eclairs se repetaient a chaque bloc. Meme parti que les planches de cristal
(planks_texture.py) : la couleur vit dans les CREUX -- les fissures de l'ecorce,
quelques cernes et fentes de la coupe --, et le jeu tire une variante par position.

LE RACCORD DE L'ECORCE : les plaques sont les cellules d'un pavage (Voronoi) etire en
hauteur et periodique. Les germes du bord du bloc sont communs a toutes les variantes,
ceux de l'interieur leur sont propres : tout se suit, a cote comme au-dessus.

LA LUEUR suit deux longues fissures qui montent d'un bloc a l'autre. Presque droites, comme
les rainures des planches : dans toutes les fentes, ou trop sinueuses, elle redevenait un filet d'eclairs.

Usage :
    python tools/log_texture.py              # apercus seulement (tools/preview/blocks)
    python tools/log_texture.py --install    # ecrit les textures dans le mod
"""

import colorsys
import math
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from planks_texture import BLOCK_DIR, FRAMETIME, N, NFRAMES, PV_DIR, h, shade as wood_shade

VARIANTS = 6
COLS, ROWS = 6, 3                     # les plaques de l'ecorce
STEPS = 12
SEAMS = [(18, 0.60, 0.05), (47, 0.20, 0.50)]   # x, lueur au bord, teinte
BARK = [(17, 11, 9), (52, 36, 27), (84, 61, 46), (118, 91, 70)]


def noise2(x, y, seed, cx, cy):
    """Bruit lisse, periodique sur N pixels dans les deux sens."""
    x, y = x / N * cx, y / N * cy
    x0, y0 = math.floor(x), math.floor(y)
    tx, ty = x - x0, y - y0
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)

    def c(i, j):
        return h(i % cx, j % cy, seed)
    a = c(x0, y0) * (1 - tx) + c(x0 + 1, y0) * tx
    b = c(x0, y0 + 1) * (1 - tx) + c(x0 + 1, y0 + 1) * tx
    return a * (1 - ty) + b * ty


def smooth(a, b, v):
    t = max(0.0, min(1.0, (v - a) / (b - a)))
    return t * t * (3 - 2 * t)


def inner(x, y):
    return smooth(1, 14, min(x, N - 1 - x, y, N - 1 - y))


def blend(x, y, seed, var, cx, cy):
    """Un bruit commun aux bords, propre a la variante au milieu."""
    w = inner(x, y)
    a = noise2(x, y, seed, cx, cy)
    return a if w == 0 else a * (1 - w) + noise2(x, y, seed + 500 + var * 31, cx, cy) * w


def ramp(stops, s):
    s = round(max(0.0, min(1.0, s)) * (STEPS - 1)) / (STEPS - 1) * (len(stops) - 1)
    i = min(len(stops) - 2, int(s))
    return tuple(stops[i][k] + (stops[i + 1][k] - stops[i][k]) * (s - i) for k in range(3))


def color(hue):
    return tuple(255 * v for v in colorsys.hsv_to_rgb(hue % 1.0, 0.58, 0.84))


def bark(var):
    """Par pixel : (ton 0..1, force de la lueur, teinte)."""
    def germ(c, r):
        cc, rr = c % COLS, r % ROWS
        edge = cc in (0, COLS - 1) or rr in (0, ROWS - 1)
        s = 60 if edge else 700 + var * 41
        return (c + 0.5 + 0.62 * (h(cc, rr, s) - 0.5) + 0.0,
                r + 0.5 + (0.5 if cc % 2 else 0.0) + 0.55 * (h(cc, rr, s + 1) - 0.5), cc, rr, s)

    def seam(i, y):
        """L'abscisse d'une longue fissure : meme entree en haut et en bas pour toutes."""
        w = smooth(1, 16, min(y, N - 1 - y))
        return (SEAMS[i][0] + 2.0 * (noise2(3, y, 40 + i, 1, 7) - 0.5)
                + 6.0 * w * (noise2(3, y, 800 + var * 37 + i, 1, 3) - 0.5))

    height, tone = {}, {}
    for y in range(N):
        for x in range(N):
            wx = x + 5.0 * (blend(x, y, 10, var, 4, 5) - 0.5) + 2.0 * (blend(x, y, 11, var, 9, 11) - 0.5)
            gx, gy = wx / N * COLS, y / N * ROWS
            near = []
            for c in range(math.floor(gx) - 2, math.floor(gx) + 3):
                for r in range(math.floor(gy) - 2, math.floor(gy) + 2):
                    px, py, cc, rr, s = germ(c, r)
                    # distance presque « en losange » : les plaques finissent en pointe
                    near.append((abs(gx - px) + 0.60 * abs(gy - py), h(cc, rr, s + 2), c))
            near.sort()
            # entre deux plaques l'une sur l'autre, la fente se resserre : sinon une tache noire
            g = min((q[0] - near[0][0]) * (1.6 if q[2] == near[0][2] else 1.0) for q in near[1:])
            g = min(g, 0.16 * max(0.0, min(abs(x - seam(i, y)) for i in range(2)) - 0.45))
            dome = smooth(-0.04, 0.62, g)
            # la fibre file en hauteur et suit la courbe des plaques
            fibre = 0.6 * noise2(wx % N, y, 20, 32, 5) + 0.4 * noise2(wx % N, y, 22, 16, 3) - 0.5
            crack = blend(x, y, 21, var, 6, 26)
            height[x, y] = dome + 0.62 * fibre * (0.25 + 0.75 * dome) - 0.22 * smooth(0.74, 0.86, crack) * dome
            tone[x, y] = near[0][1]
    out = {}
    for (x, y), v in height.items():
        light = v - height[(x + 1) % N, y] + 0.6 * (v - height[x, (y + 1) % N])
        left = height[(x - 1) % N, y] - v
        s = 0.10 + 0.50 * v - 0.42 * max(-0.4, min(0.4, left)) + 0.16 * light
        s += 0.16 * (tone[x, y] - 0.5) * v
        i = min(range(2), key=lambda q: abs(x - seam(q, y)))
        d = abs(x - seam(i, y))
        w = smooth(1, 14, min(y, N - 1 - y))
        own = smooth(0.40, 0.72, noise2(3, y, 900 + var * 29 + i, 1, 2))
        lit = SEAMS[i][1] * (1 - w) + own * w
        k = 0.66 * (1 - smooth(0.45, 1.05, d)) + 0.15 * (1 - smooth(0.8, 2.6, d))
        hue = SEAMS[i][2] + y / N + 0.3 * w * (h(var, i, 78) - 0.5)
        out[x, y] = (ramp(BARK, s), lit * k, hue)
    return out


def end(var):
    """La coupe : un liseré d'ecorce, puis le bois des planches, cerne par cerne."""
    s0 = 2000 + var * 53
    cx, cy = 31.5 + 5 * (h(1, 0, s0) - 0.5), 31.5 + 5 * (h(2, 0, s0) - 0.5)
    # une ou deux fentes de sechage, fines, qui partent du coeur
    checks = [(2.4 * i + 6 * h(i, 3, s0), 0.10, 0.42 + 0.3 * h(i, 5, s0)) for i in range(1 + var % 2)]
    glows = [2 + int(2 * h(6, 0, s0)), 5 + int(2 * h(7, 0, s0))]
    out = {}
    for y in range(N):
        for x in range(N):
            edge = min(x, y, N - 1 - x, N - 1 - y)
            rim = 4.6 + 2.2 * (noise2(x, y, s0 + 1, 9, 9) - 0.5)
            # du coeur (0) au bord (1) : ronds au centre, epousant le carre au bord
            dx, dy = x - cx, y - cy
            box = max(abs(x - 31.5), abs(y - 31.5)) / 31.5
            rnd = math.hypot(dx, dy) / 33.0
            m = smooth(0.35, 1.0, box)
            p = 4.0
            sq = (abs(dx / 31.5) ** p + abs(dy / 31.5) ** p) ** (1 / p)
            rad = rnd * (1 - m) + sq * m
            wob = rad * 27 + 2.4 * (noise2(x, y, s0 + 2, 4, 4) - 0.5) + 0.9 * (noise2(x, y, s0 + 3, 9, 9) - 0.5)
            pos = wob / 2.75
            ring = math.floor(pos)
            f = pos - ring
            ang = math.atan2(dy, dx)
            if edge < rim:
                v = noise2(x, y, s0 + 4, 16, 16)
                s = 0.24 + 0.40 * v - (0.16 if edge < 1 else 0)
                if rim - edge < 1.2:
                    s = 0.10
                out[x, y] = (ramp(BARK, s), 0.0, 0.0)
                continue
            s = 0.62 + 0.16 * (h(ring, 0, s0 + 5) - 0.5) + 0.10 * (noise2(x, y, s0 + 6, 7, 7) - 0.5)
            s += 0.05 * (noise2(x, y, s0 + 7, 30, 30) - 0.5)
            s -= 0.24 * smooth(0.60, 0.95, f) * (0.5 + 0.6 * h(ring, 1, s0 + 5))
            s -= 0.20 * (1 - smooth(0.06, 0.34, rad))              # le bois de coeur
            if rad < 0.045:
                s = 0.10
            s -= 0.13 * (1 - smooth(0, 3.5, edge - rim))
            k = 0.0
            if ring in glows and f > 0.62:
                arc = noise2((ang / (2 * math.pi) + 0.5) * N, ring * 9, s0 + 8, 5, 8)
                k = 0.58 * smooth(0.50, 0.76, arc)
            for a0, r0, r1 in checks:                               # les fentes de sechage
                d = abs(math.remainder(ang - a0 - 0.25 * (noise2(x, y, s0 + 9, 6, 6) - 0.5), 2 * math.pi)) * rad * 31
                if r0 < rad < r1 and d < 0.62:
                    s = min(s, 0.20)
            out[x, y] = (wood_shade(s), k, ang / (2 * math.pi) + 0.6 * rad)
    return out


def frames(field):
    res = []
    for fr in range(NFRAMES):
        im = Image.new("RGBA", (N, N))
        px = im.load()
        for (x, y), (c, k, hue) in field.items():
            if k > 0.004:
                g = color(hue + fr / NFRAMES)
                c = tuple(c[i] + (g[i] - c[i]) * k for i in range(3))
            px[x, y] = tuple(int(round(v)) for v in c) + (255,)
        res.append(im)
    return res


def main():
    os.makedirs(PV_DIR, exist_ok=True)
    firsts = {}
    for base, draw in (("prism_log", bark), ("prism_log_top", end)):
        for var in range(VARIANTS):
            fr = frames(draw(var))
            firsts.setdefault(base, []).append(fr[0])
            sheet = Image.new("RGBA", (N, N * NFRAMES))
            for i, im in enumerate(fr):
                sheet.paste(im, (0, i * N))
            name = base + ("_%d" % var if var else "") + ".png"
            sheet.save(os.path.join(PV_DIR, name))
            if "--install" in sys.argv:
                sheet.save(os.path.join(BLOCK_DIR, name))
                with open(os.path.join(BLOCK_DIR, name + ".mcmeta"), "w", newline="\n") as fh:
                    fh.write('{"animation": {"frametime": %d, "interpolate": true}}\n' % FRAMETIME)
    # a gauche un mur d'ecorce, a droite les six coupes, dessous une ecorce de pres
    rnd = random.Random(4)
    out = Image.new("RGBA", (1600, 1300), (120, 160, 220, 255))
    wall = Image.new("RGBA", (N * 5, N * 4))
    for a in range(5):
        for b in range(4):
            wall.paste(rnd.choice(firsts["prism_log"]), (a * N, b * N))
    out.paste(wall.resize((960, 768), Image.NEAREST), (0, 0))
    for i, im in enumerate(firsts["prism_log_top"]):
        out.paste(im.resize((300, 300), Image.NEAREST), (980 + i % 2 * 310, i // 2 * 310))
    out.paste(firsts["prism_log"][0].resize((512, 512), Image.NEAREST), (0, 780))
    out.paste(firsts["prism_log"][1].resize((440, 440), Image.NEAREST), (520, 780))
    out.save(os.path.join(PV_DIR, "prism_log_apercu.png"))


if __name__ == "__main__":
    main()
