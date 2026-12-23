#!/usr/bin/env python3
"""
Planches de cristal (crystal_planks) : 64x64, 8 images, en PLUSIEURS VARIANTES.

Une image unique se repete a chaque bloc, et tout accent y devient un tampon (les
filons en eclairs, rejetes par le joueur). Le jeu tire donc une variante au hasard
par position (blockstate a plusieurs modeles, ModBlockStateProvider).

LE RACCORD : n'importe quelle variante doit suivre n'importe quelle autre. Pres des
bords gauche et droit, toutes partagent donc le meme bois et la meme lueur (un bruit
commun, periodique sur 64 pixels) ; elles ne divergent que vers le milieu. Les rangees
finissent par une rainure, donc rien ne traverse le haut ni le bas.

LA COULEUR vit dans les rainures, entre les lames : un trait arc-en-ciel qui glisse,
s'eteint et revient, et teinte a peine le bord du bois.

Usage :
    python tools/planks_texture.py              # apercus seulement (tools/preview/blocks)
    python tools/planks_texture.py --install    # ecrit les textures dans le mod
"""

import colorsys
import math
import os
import random
import sys

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BLOCK_DIR = os.path.join(ROOT, "src", "main", "resources", "assets",
                         "emeraldweapons", "textures", "block")
PV_DIR = os.path.join(ROOT, "tools", "preview", "blocks")
N = 64
PH = 16
NFRAMES = 8
FRAMETIME = 12                            # un tour de couleurs en cinq secondes

# Du creux au reflet. Douze tons serres : le fil se fond au lieu de faire des tirets.
LOW, MID, HIGH = (34, 21, 15), (92, 62, 42), (150, 110, 77)
STEPS = 12

# Par variante et par rangee : les bouts de lame (aucun, un ou deux). Loin des bords.
JOINTS = [
    [[38], [], [22], []],
    [[], [27], [], [41]],
    [[20], [44], [], []],
    [[], [], [19, 46], [30]],
    [[45], [18], [], [24]],
    [[], [], [35], []],
    [[29], [], [], [17]],
    [[], [36], [25], [47]],
]
# Par variante : un noeud (rangee, x, y, rayon), ou rien -- un noeud partout se remarque.
KNOTS = [None, (2, 40, 6, 2.8), None, (0, 29, 7, 2.3), None, (3, 34, 8, 2.6), None, None]
# Le poids de chaque variante au tirage (a recopier dans ModBlockStateProvider)
WEIGHTS = [3, 1, 3, 1, 3, 1, 3, 3]

ROW_TONE = [0.02, -0.05, 0.05, -0.02]     # la lame qui passe d'un bloc a l'autre
ROW_GLOW = [0.75, 0.15, 0.55, 0.30]       # la lueur aux bords, commune a toutes
ROW_HUE = [0.00, 0.38, 0.62, 0.20]


def h(x, y, seed):
    n = (int(x) * 374761393 + int(y) * 668265263 + int(seed) * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def noise(x, y, seed, cells):
    """Bruit lisse, periodique sur N pixels en x (cells mailles), libre en y."""
    x = x / N * cells
    x0, y0 = math.floor(x), math.floor(y)
    tx, ty = x - x0, y - y0
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    a = h(x0 % cells, y0, seed) * (1 - tx) + h((x0 + 1) % cells, y0, seed) * tx
    b = h(x0 % cells, y0 + 1, seed) * (1 - tx) + h((x0 + 1) % cells, y0 + 1, seed) * tx
    return a * (1 - ty) + b * ty


def inner(x):
    """0 aux bords du bloc (le commun), 1 au milieu (le propre de la variante)."""
    t = max(0.0, min(1.0, (min(x, N - 1 - x) - 1) / 13.0))
    return t * t * (3 - 2 * t)


def tone_at(x, j, row, seed, knot):
    """Le bois en un point d'une lame, 0..1."""
    warp = (noise(x, j / 9.0, seed, 3) - 0.5) * 9.0 + (noise(x, j / 5.0, seed + 1, 8) - 0.5) * 2.4
    v = j + warp
    ring = 9.0
    if knot:
        kx, ky, r = knot
        dx, dy = (x - kx) / 2.0, j - ky
        ring = math.hypot(dx, dy) / r
        v += (1 if dy >= 0 else -1) * -r * 1.5 * math.exp(-(ring / 1.5) ** 2)
    # le fil : larges bandes douces, puis cernes fins qui s'effacent par endroits
    broad = noise(x, v / 5.5, seed + 2, 3) - 0.5
    fine = math.sin(v * 2 * math.pi / 3.1 + 2.5 * noise(x, v / 7.0, seed + 3, 4))
    keep = noise(x, v / 3.1, seed + 4, 5)
    s = 0.50 + 0.30 * broad + 0.085 * fine * (0.35 + keep)
    pore = noise(x, j, seed + 5, 11)                       # pores couches dans le fil
    if pore > 0.84:
        s -= 0.09
    if ring < 1.35:
        s = 0.16 + 0.05 * ring if ring < 0.5 else 0.34 + 0.09 * math.sin(ring * 7.5)
    return s


def wood(var):
    """{(x, y): 0..1} et la liste des bouts de lame."""
    lv = {}
    for row in range(4):
        joints = JOINTS[var][row]
        kn = KNOTS[var]
        knot = kn[1:] if kn and kn[0] == row else None
        for x in range(N):
            piece = sum(1 for q in joints if x >= q)
            free = len(joints) == 2 and piece == 1          # lame entiere dans le bloc
            for j in range(PH):
                own = 1000 + var * 97 + row * 13 + piece * 7
                a = tone_at(x, j, row, 50 + row * 11, None)
                b = tone_at(x, j, row, own, knot)
                w = 1.0 if free else inner(x)
                s = a * (1 - w) + b * w + ROW_TONE[row]
                s += (h(piece, row, var + 7) - 0.5) * (0.26 if free else 0.16 * w)
                if j == 0:
                    s += 0.10
                elif j == 1:
                    s += 0.03
                elif j == PH - 3:
                    s -= 0.05
                elif j == PH - 2:
                    s -= 0.15
                elif j == PH - 1:
                    s = 0.0
                if j < PH - 1:
                    if x in joints:
                        s = 0.04
                    elif x - 1 in joints:
                        s += 0.07
                    elif x + 1 in joints:
                        s -= 0.09
                lv[x, row * PH + j] = s
    return lv


def glow(var, row, x):
    """La force du trait dans la rainure, 0..1."""
    w = inner(x)
    own = noise(x, 0.5 + var, 400 + row * 5, 4)
    own = max(0.0, min(1.0, (own - 0.36) / 0.34))
    return ROW_GLOW[row] * (1 - w) + own * w


def hue(var, row, x, phase):
    drift = 0.30 * (h(var, row, 77) - 0.5) * inner(x)
    return ROW_HUE[row] + x / N + drift + phase


def shade(s):
    s = round(max(0.0, min(1.0, s)) * (STEPS - 1)) / (STEPS - 1)
    a, b, t = (LOW, MID, s * 2) if s < 0.5 else (MID, HIGH, s * 2 - 1)
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def frames(var):
    lv = wood(var)
    joints = JOINTS[var]
    res = []
    for fr in range(NFRAMES):
        im = Image.new("RGBA", (N, N))
        px = im.load()
        for (x, y), s in lv.items():
            row, j = y // PH, y % PH
            c = shade(s)
            # la rainure du dessous, et celle du dessus (la rangee precedente) qui deborde
            k, src = 0.0, row
            if j == PH - 1:
                k = 0.72
            elif j == PH - 2:
                k = 0.16
            elif j == 0 and row > 0:
                k, src = 0.13, row - 1
            elif x in joints[row] and j >= PH - 5:
                k = 0.42 * (j - (PH - 6)) / 4.0            # la lueur remonte dans le bout de lame
            if k:
                k *= glow(var, src, x)
                col = colorsys.hsv_to_rgb(hue(var, src, x, fr / NFRAMES) % 1.0, 0.60, 0.84)
                c = tuple(c[i] + (col[i] * 255 - c[i]) * k for i in range(3))
            px[x, y] = tuple(int(round(v)) for v in c) + (255,)
        res.append(im)
    return res


def name(var):
    return "crystal_planks" + ("_%d" % var if var else "")


def main():
    os.makedirs(PV_DIR, exist_ok=True)
    firsts = []
    for var in range(len(JOINTS)):
        fr = frames(var)
        firsts.append(fr[0])
        sheet = Image.new("RGBA", (N, N * NFRAMES))
        for i, im in enumerate(fr):
            sheet.paste(im, (0, i * N))
        dirs = [PV_DIR] + ([BLOCK_DIR] if "--install" in sys.argv else [])
        for d in dirs:
            sheet.save(os.path.join(d, name(var) + ".png"))
        if BLOCK_DIR in dirs:
            with open(os.path.join(BLOCK_DIR, name(var) + ".png.mcmeta"), "w", newline="\n") as fh:
                fh.write('{"animation": {"frametime": %d, "interpolate": true}}\n' % FRAMETIME)
    # le mur tire au hasard, comme en jeu
    rnd = random.Random(4)
    wall = Image.new("RGBA", (N * 8, N * 5))
    for a in range(8):
        for b in range(5):
            wall.paste(rnd.choices(firsts, WEIGHTS)[0], (a * N, b * N))
    wall.resize((N * 8 * 3, N * 5 * 3), Image.NEAREST).save(os.path.join(PV_DIR, "crystal_planks_mur.png"))
    six = Image.new("RGBA", (N * 4, N * 2))
    for i, im in enumerate(firsts):
        six.paste(im, (i % 4 * N, i // 4 * N))
    six.resize((N * 24, N * 12), Image.NEAREST).save(os.path.join(PV_DIR, "crystal_planks_variantes.png"))


if __name__ == "__main__":
    main()
