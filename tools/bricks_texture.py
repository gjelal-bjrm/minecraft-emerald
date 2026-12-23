#!/usr/bin/env python3
"""
Briques d'Arcencium (arcencium_bricks) : 64x64, 8 images, en PLUSIEURS VARIANTES.

Une pierre sombre taillee a la main, quatre assises de seize pixels. La COULEUR vit dans
les joints, entre les briques : un filet arc-en-ciel qui glisse, s'eteint et revient, et
teinte a peine l'arete des briques. Jamais d'eclairs sur la pierre (rejetes par le joueur).

LE RACCORD : meme regle que les planches (tools/planks_texture.py). Pres des bords gauche
et droit, toutes les variantes partagent la meme pierre, le meme ton et la meme lueur ;
elles ne divergent qu'au milieu. Chaque assise finit par son joint, donc rien ne traverse
le haut ni le bas.

Usage :
    python tools/bricks_texture.py              # apercus seulement (tools/preview/blocks)
    python tools/bricks_texture.py --install    # ecrit les textures dans le mod
"""

import colorsys
import math
import os
import random
import sys

from PIL import Image

from planks_texture import BLOCK_DIR, FRAMETIME, N, NFRAMES, PV_DIR, h, inner, noise

PH = 16
NAME = "arcencium_bricks"
LOW, MID, HIGH = (13, 17, 18), (49, 60, 59), (112, 128, 122)
STEPS = 14

# Par variante et par assise : la colonne de gauche de chaque joint vertical (deux pixels).
# 63 = le joint a cheval sur le bord, commun a toutes les variantes des assises 1 et 3.
JOINTS = [
    [[17, 47], [31, 63], [14, 45], [33, 63]],
    [[14, 49], [35, 63], [18, 48], [28, 63]],
    [[19, 44], [22, 44, 63], [15, 49], [31, 63]],
    [[16, 46], [29, 63], [19, 44], [36, 63]],
    [[15, 48], [33, 63], [17, 46], [20, 42, 63]],
    [[18, 45], [27, 63], [14, 48], [34, 63]],
    [[14, 32, 49], [32, 63], [16, 47], [30, 63]],
    [[17, 49], [36, 63], [16, 33, 49], [29, 63]],
]

ROW_TONE = [0.01, -0.02, 0.02, 0.00]      # la brique qui passe d'un bloc a l'autre
ROW_GLOW = [0.70, 0.25, 0.50, 0.35]       # la lueur aux bords, commune a toutes


def clamp(v):
    return max(0.0, min(1.0, v))


def bricks(var, row):
    """[(debut, fin exclue, propre)] ; une brique a cheval deborde de 0..N."""
    js = JOINTS[var][row]
    if js[-1] == N - 1:
        starts = [1] + [j + 2 for j in js[:-1]]
        return [(s, e, True) for s, e in zip(starts, js)]
    res = [(js[-1] + 2 - N, js[0], False)]
    res += [(a + 2, b, True) for a, b in zip(js, js[1:])]
    return res + [(js[-1] + 2, js[0] + N, False)]


def stone(x, y, seed):
    """La pierre taillee : larges nuances, grain, et coups d'outil en biais."""
    broad = noise(x, y / 7.0, seed, 5) - 0.5
    grain = noise(x, y / 2.2, seed + 1, 26) - 0.5
    tool = noise(x + y * 0.8, y / 5.0, seed + 2, 16) - 0.5
    fine = h(x % N, y, seed + 3) - 0.5
    s = 0.20 * broad + 0.16 * grain + 0.17 * tool + 0.09 * fine
    pit, below = noise(x, y / 1.6, seed + 4, 21), noise(x, (y - 1) / 1.6, seed + 4, 21)
    if pit > 0.86:                        # un petit creux, et la levre claire dessous
        s -= 0.13
    elif below > 0.86:
        s += 0.08
    return s


def surface(var):
    """{(x, y): (ton 0..1, dans un joint ?)}"""
    lv = {}
    for row in range(4):
        bs = bricks(var, row)
        for x in range(N):
            hit = next((b for b in bs if b[0] <= x < b[1]), None)
            for j in range(PH):
                y = row * PH + j
                if hit is None or j >= PH - 2:
                    lv[x, y] = (0.05 + 0.10 * h(x, y, 9), True)
                    continue
                a, b, own = hit
                w = inner(x)
                s = 0.47 + stone(x, y, 60) * (1 - w) + stone(x, y, 900 + var * 41) * w
                s += ROW_TONE[row]
                if own:
                    s += (h(a, row, var + 31) - 0.5) * 0.17
                # l'arete : claire en haut et a gauche, sombre en bas et a droite,
                # et mangee par endroits
                worn = 0.5 + 0.8 * (noise(x, y / 4.0, 77 + (var * 5 if 14 < x < 50 else 0), 13))
                l, r, t, d = x - a, b - 1 - x, j, PH - 3 - j
                if t == 0:
                    s += 0.21 * worn
                elif l == 0:
                    s += 0.12 * worn
                elif t == 1:
                    s += 0.05 * worn
                if d == 0:
                    s -= 0.20 * worn
                elif r == 0:
                    s -= 0.15 * worn
                elif d == 1:
                    s -= 0.06 * worn
                # les coins sont arrondis, un sur trois est ebreche
                cx, cy = min(l, r), min(t, d)
                corner = h(a % N if l < r else b % N, row * 2 + (t < d), 5)
                big = 3 if corner > 0.68 else 1
                if cx + cy < big:
                    s = 0.17 + 0.07 * (cx + cy)
                lv[x, y] = (s, False)
    return lv


def shade(s, ramp=(LOW, MID, HIGH)):
    low, mid, high = ramp
    s = round(clamp(s) * (STEPS - 1)) / (STEPS - 1)
    a, b, t = (low, mid, s * 2) if s < 0.5 else (mid, high, s * 2 - 1)
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def glow(var, x, y):
    """La force du filet dans les joints, 0..1."""
    row = min(3, y // PH)
    w = inner(x)
    own = clamp((noise(x, y / 13.0 + var * 9, 400, 4) - 0.33) / 0.36)
    return ROW_GLOW[row] * (1 - w) + own * w


def hue(var, x, y, phase):
    drift = 0.35 * (h(var, y // PH, 78) - 0.5) * inner(x)
    return x / N + (y // PH) * 0.25 + (y % PH) / 64.0 + drift + phase


def rainbow(hu):
    return colorsys.hsv_to_rgb(hu % 1.0, 0.58, 0.86)


def frames(var, ramp=(LOW, MID, HIGH), tint=rainbow):
    """ramp, tint : une autre pierre et une autre lueur (les briques corrompues)."""
    lv = surface(var)
    # le filet n'occupe que le fond du joint : sa premiere ligne ; l'autre reste dans l'ombre
    line = set()
    for row in range(4):
        for x in range(N):
            line.add((x, row * PH + PH - 2))
        for q in JOINTS[var][row]:
            for j in range(PH - 2):
                line.add((q, row * PH + j))
    res = []
    for fr in range(NFRAMES):
        im = Image.new("RGBA", (N, N))
        px = im.load()
        for (x, y), (s, joint) in lv.items():
            c = shade(s, ramp)
            near = sum(((x + dx) % N, y + dy) in line for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            k = (0.74 if y % PH == PH - 2 else 0.50) if (x, y) in line else (0.24 if joint else 0.17) if near else 0.0
            if k:
                k *= glow(var, x, y)
                col = tint(hue(var, x, y, fr / NFRAMES))
                c = tuple(c[i] + (col[i] * 255 - c[i]) * k for i in range(3))
            px[x, y] = tuple(int(round(v)) for v in c) + (255,)
        res.append(im)
    return res


def name(var):
    return NAME + ("_%d" % var if var else "")


def main():
    os.makedirs(PV_DIR, exist_ok=True)
    firsts = []
    for var in range(len(JOINTS)):
        fr = frames(var)
        firsts.append(fr[0])
        sheet = Image.new("RGBA", (N, N * NFRAMES))
        for i, im in enumerate(fr):
            sheet.paste(im, (0, i * N))
        sheet.save(os.path.join(PV_DIR, name(var) + ".png"))
        if "--install" in sys.argv:
            sheet.save(os.path.join(BLOCK_DIR, name(var) + ".png"))
            with open(os.path.join(BLOCK_DIR, name(var) + ".png.mcmeta"), "w", newline="\n") as fh:
                fh.write('{"animation": {"frametime": %d, "interpolate": true}}\n' % FRAMETIME)
    # le mur tire au hasard, comme en jeu
    rnd = random.Random(4)
    wall = Image.new("RGBA", (N * 8, N * 5))
    for a in range(8):
        for b in range(5):
            wall.paste(rnd.choice(firsts), (a * N, b * N))
    wall.resize((N * 24, N * 15), Image.NEAREST).save(os.path.join(PV_DIR, NAME + "_mur.png"))
    pair = Image.new("RGBA", (N * 2, N))
    pair.paste(firsts[0], (0, 0))
    pair.paste(firsts[2], (N, 0))
    pair.resize((N * 20, N * 10), Image.NEAREST).save(os.path.join(PV_DIR, NAME + "_gros.png"))


if __name__ == "__main__":
    main()
