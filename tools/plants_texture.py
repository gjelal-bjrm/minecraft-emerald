#!/usr/bin/env python3
"""
L'herbe et les plantes de Prisme, et les bouteilles, la vitre et le bois du bar : 32x32.

« De base ca devait briller avec des couleurs arc-en-ciel. » Chaque plante a donc DEUX
textures : la verte, et une couche « _glow » (huit images) que le modele rend emissive,
c'est-a-dire a pleine lumiere meme dans le noir (ModBlockStateProvider). La teinte suit la
position : une houle de couleur traverse les touffes.

La couche est decoupee (cutout) : un pixel y est plein ou absent. Pour s'eteindre, il
s'assombrit donc vers le vert au lieu de devenir transparent.

Usage :
    python tools/plants_texture.py              # apercus seulement (tools/preview/blocks)
    python tools/plants_texture.py --install    # ecrit les textures dans le mod
"""

import colorsys
import math
import os
import random
import sys

from PIL import Image

from planks_texture import BLOCK_DIR, NFRAMES, PV_DIR, h
from world_textures import write

N = 32
GRASS = ((24, 58, 40), (58, 116, 66), (128, 186, 104))
LEAF = ((16, 50, 44), (44, 110, 86), (118, 190, 142))
BARK = ((30, 19, 14), (84, 57, 40), (140, 102, 72))


def ramp(cs, s):
    s = max(0.0, min(1.0, s))
    s = round(s * 9) / 9
    a, b, t = (cs[0], cs[1], s * 2) if s < 0.5 else (cs[1], cs[2], s * 2 - 1)
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def glow_frames(spots, green=GRASS, floor=0.30, turns=1):
    """spots : {(x, y): (teinte, eclat 0..1)} -> huit images decoupees."""
    res = []
    for fr in range(NFRAMES):
        im = Image.new("RGBA", (N, N), (0, 0, 0, 0))
        px = im.load()
        t = fr / NFRAMES
        for (x, y), (hu, v) in spots.items():
            k = floor + (1 - floor) * (0.5 + 0.5 * math.sin(2 * math.pi * (hu * 2 + turns * t)))
            col = colorsys.hsv_to_rgb((hu + t) % 1.0, 0.66 - 0.20 * v, 0.62 + 0.38 * v)
            g = ramp(green, 0.35 + 0.3 * v)
            px[x, y] = tuple(int(round(g[i] + (col[i] * 255 - g[i]) * k)) for i in range(3)) + (255,)
        res.append(im)
    return res


def solid(tones, cs):
    im = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    px = im.load()
    for (x, y), s in tones.items():
        px[x, y] = ramp(cs, s) + (255,)
    return im


def grass_top(var):
    """Des brins serres, vus du dessus ; un brin sur trois porte une pointe de lumiere."""
    rnd = random.Random(60 + var)
    tones = {(x, y): 0.24 + 0.16 * h(x // 2, y // 2, 61) + 0.08 * h(x, y, 62) for x in range(N) for y in range(N)}
    spots = {}
    for i in range(210):
        x, y, n = rnd.randrange(N), rnd.randrange(N), rnd.choice((2, 3, 3, 4, 5))
        shade = rnd.uniform(-0.08, 0.14)
        lean = rnd.choice((0, 0, 0, 1, -1))
        lit = i % 3 == 0
        for j in range(n):
            px = ((x + (lean if j == n - 1 else 0)) % N, (y - j) % N)
            tones[px] = 0.36 + shade + 0.32 * j / (n - 1)
            spots.pop(px, None)
            if lit and j >= n - 2:
                spots[px] = ((px[0] + px[1]) / N + 0.10 * h(i, 0, 63), 1.0 if j == n - 1 else 0.35)
    return solid(tones, GRASS), glow_frames(spots)


def grass_side(var):
    """La frange qui retombe sur la terre (la terre est celle du jeu)."""
    rnd = random.Random(80 + var)
    tones, spots = {}, {}
    drop = 7
    for x in range(N):
        if x % 2 == 0 or rnd.random() < 0.45:            # des meches de un ou deux pixels
            drop = rnd.choice((5, 6, 7, 8, 9, 11, 13))
        for y in range(drop):
            tones[x, y] = 0.62 - 0.40 * y / drop + 0.16 * (h(x, y // 2, 81 + var) - 0.5) + (0.10 if y == 0 else 0)
        if h(x // 2, var, 82) < 0.55:
            for j in range(1, 3 if drop < 9 else 5):
                spots[x, drop - j] = ((x + drop) / N, 1.0 if j == 1 else 0.6 - 0.1 * j)
    return solid(tones, GRASS), glow_frames(spots)


def leaves(var):
    """Des feuilles carrees qui se chevauchent, des trous sombres, une feuille sur six qui luit."""
    rnd = random.Random(100 + var)
    tones, owner = {}, {}
    count = 215
    for i in range(count):
        x, y = rnd.randrange(N), rnd.randrange(N)
        w, hh = rnd.choice(((3, 3), (4, 3), (3, 4), (4, 4), (2, 3)))
        light = 0.18 + 0.46 * i / count + rnd.uniform(-0.06, 0.06)     # les dernieres sont devant
        for a in range(w):
            for b in range(hh):
                if (a, b) in ((0, 0), (w - 1, hh - 1)) and w * hh > 6:
                    continue                                          # deux coins rognes
                p = ((x + a) % N, (y + b) % N)
                tones[p] = light + (0.16 if b == 0 or a == 0 else 0) - (0.14 if b == hh - 1 or a == w - 1 else 0)
                owner[p] = i
    spots = {}
    for (x, y), i in owner.items():
        if i % 5 == 0 and i > 40:
            spots[x, y] = ((x + y) / N + 0.12 * h(i, var, 101), max(0.0, min(1.0, (tones[x, y] - 0.2) * 1.7)))
    im = solid(tones, LEAF)
    px = im.load()
    for x in range(N):                                    # les trous gardent un vert sombre (mipmaps)
        for y in range(N):
            if (x, y) not in tones:
                px[x, y] = LEAF[0] + (0,)
    return im, glow_frames(spots, LEAF, floor=0.40)


def blade(tones, x, top, lean, shade=0.0, wide=1):
    """Un brin d'herbe : du pied (y = 31) a la pointe ; rend ses points, de la pointe au pied."""
    pts = []
    n = N - top
    for y in range(top, N):
        t = (N - 1 - y) / max(1, n - 1)
        cx = x + int(round(lean * t * t))
        for w in range(wide if t < 0.6 else 1):
            if 0 <= cx + w < N:
                tones[cx + w, y] = 0.28 + shade + 0.40 * t - 0.12 * w
                pts.append((cx + w, y))
    return pts


def tuft():
    tones, spots = {}, {}
    for i, (x, top, lean, wide) in enumerate(((3, 21, -2, 1), (6, 13, -2, 2), (10, 18, 1, 1), (12, 7, -1, 2),
                                              (16, 14, 2, 2), (19, 4, 1, 2), (22, 17, -1, 1), (24, 10, 3, 2),
                                              (28, 19, 2, 1), (14, 22, -2, 1), (26, 23, -1, 1))):
        pts = blade(tones, x, top, lean, 0.06 * (i % 3) - 0.04, wide)
        reach = max(3, (N - top) // 2)
        for a, b in pts:
            if b - top < reach:
                spots[a, b] = (i * 0.137 + (b - top) / 40.0, 1.0 - 0.8 * (b - top) / reach)
    return solid(tones, GRASS), glow_frames(spots, floor=0.55)


def bloom():
    """Une fleur carree : quatre petales, quatre petits entre eux, un coeur blanc."""
    tones, spots = {}, {}
    for y in range(13, N):
        tones[15, y], tones[16, y] = 0.52, 0.30
    for side, y0 in ((-1, 25), (1, 21)):                  # deux feuilles en marches
        for k in range(6):
            x = (15 if side < 0 else 16) + side * (k + 1)
            y = y0 - k // 2 - (1 if k > 3 else 0)
            tones[x, y], tones[x, y + 1] = 0.66, 0.38
    im = solid(tones, GRASS)
    cx, cy = 13, 7                                        # le coeur : six pixels de cote
    petals = [(0, -6, 6, 6, 0.0), (6, 0, 6, 6, 0.25), (0, 6, 6, 6, 0.5), (-6, 0, 6, 6, 0.75),
              (6, -3, 3, 3, 0.125), (6, 6, 3, 3, 0.375), (-3, 6, 3, 3, 0.625), (-3, -3, 3, 3, 0.875)]
    for a, b, w, hh, hu in petals:
        for i in range(w):
            for j in range(hh):
                if w == 6 and (i in (0, 5)) and (j in (0, 5)) and ((b < 0 and j == 0) or (b > 0 and j == 5)
                                                                    or (a < 0 and i == 0) or (a > 0 and i == 5)):
                    continue
                v = 0.92 if j == 0 or i == 0 else 0.30 if j == hh - 1 or i == w - 1 else 0.62
                x, y = cx + a + i, cy + b + j
                if 0 <= y < N:
                    spots[x, y] = (hu, v)
    glow = glow_frames(spots, floor=0.80)
    for im2 in glow:
        px = im2.load()
        for i in range(6):
            for j in range(6):
                rim = i in (0, 5) or j in (0, 5)
                px[cx + i, cy + j] = (255, 226, 150, 255) if rim else (255, 252, 236, 255)
    base = im.load()
    first = glow[0].load()
    for x in range(N):                                    # l'image verte porte aussi la fleur (l'objet, le lointain)
        for y in range(N):
            if first[x, y][3]:
                base[x, y] = first[x, y]
    return im, glow


def sapling():
    tones, spots = {}, {}
    trunk = {}
    for y in range(18, N):
        trunk[15, y], trunk[16, y] = 0.55, 0.30
    trunk[14, 31] = trunk[17, 31] = 0.35
    trunk[17, 22] = trunk[18, 21] = trunk[14, 24] = trunk[13, 23] = 0.42
    for i, (x, y, w, hh) in enumerate(((10, 11, 6, 5), (16, 12, 6, 5), (12, 14, 8, 6), (7, 16, 5, 4), (20, 17, 5, 4),
                                       (12, 7, 5, 5), (15, 5, 5, 5), (13, 2, 4, 4), (17, 9, 4, 4), (11, 20, 4, 3),
                                       (18, 20, 3, 3))):
        for a in range(w):
            for b in range(hh):
                p = (x + a, y + b)
                tones[p] = 0.46 + 0.16 * h(i, 0, 120) + (0.18 if a == 0 or b == 0 else 0) \
                    - (0.20 if a == w - 1 or b == hh - 1 else 0) + 0.12 * (h(*p, 121) - 0.5)
                if i in (0, 4, 7, 8, 9) and 0 < a < w - 1 and 0 < b < hh - 1:
                    spots[p] = (i * 0.21, 0.9 if a == 1 or b == 1 else 0.4)
                else:
                    spots.pop(p, None)
    im = solid(trunk, BARK)
    im.alpha_composite(solid(tones, LEAF))
    return im, glow_frames(spots, LEAF, floor=0.60)


# ------------------------------------------------------------------ le bar Hip Hog

def wood_bar():
    """Le bois du bar, memes teintes qu'avant (tirees de Jak 3) : trois lames debout."""
    im = Image.new("RGBA", (N, N))
    px = im.load()
    for x in range(N):
        board = 0 if x < 11 else 1 if x < 21 else 2
        first = x in (0, 11, 21)
        for y in range(N):
            wob = math.sin(2 * math.pi * y / N + board * 2) * 1.2
            v = 0.5 + 0.20 * math.sin((x + wob) * 1.9 + board) + 0.16 * (h(x, y // 8 % 4, 130 + board) - 0.5)
            v += (h(board, 0, 131) - 0.5) * 0.25 + 0.06 * (h(x, y, 132) - 0.5)
            v = 0.0 if first else min(1.0, v + 0.15) if x in (1, 12, 22) else v
            px[x, y] = ramp(((44, 33, 18), (88, 67, 35), (120, 88, 50)), v) + (255,)
    return im


def glass_bar(old):
    """La vitre du bar : le meme verre et la meme transparence, un biseau et deux reflets en marches."""
    src = old.convert("RGBA").load()
    im = Image.new("RGBA", (N, N))
    px = im.load()
    frame, pane = src[0, 0], src[2, 13]
    for x in range(N):
        for y in range(N):
            d = min(x, y, N - 1 - x, N - 1 - y)
            if d < 2:
                k = (1.18 if d == 0 else 0.94) if x + y < N - 1 else (0.72 if d == 0 else 0.90)
                c = tuple(min(255, int(frame[i] * k)) for i in range(3)) + (frame[3],)
            else:
                c = pane
                s = (x // 2 + y // 2)
                if 4 <= x < 28 and 4 <= y < 28 and s in (11, 12, 15):
                    c = tuple(min(255, pane[i] + (46 if s != 15 else 26)) for i in range(3)) + (min(255, pane[3] + 24),)
            px[x, y] = c
    return im


BOTTLES = (((52, 128, 124), (24, 84, 82), (140, 214, 204)), ((192, 94, 48), (134, 60, 30), (250, 170, 116)),
           ((54, 128, 170), (30, 84, 122), (142, 204, 236)), ((222, 204, 92), (164, 144, 54), (255, 248, 186)))


def shelf_bar():
    """L'etagere a bouteilles : les couleurs de celles du jeu, sur le mur jaune du bar."""
    im = Image.new("RGBA", (N, N))
    px = im.load()
    for x in range(N):
        for y in range(N):
            v = 0.45 + 0.30 * (h(x // 2, y // 2, 140) - 0.5) + 0.12 * (h(x, y, 141) - 0.5)
            px[x, y] = ramp(((62, 50, 26), (104, 86, 48), (134, 114, 66)), v) + (255,)
    for row in (0, 16):
        for x in range(N):                                # la tablette, et son ombre
            for y, c in ((13, (132, 138, 138)), (14, (92, 98, 100)), (15, (48, 52, 54))):
                k = 0.92 + 0.16 * h(x // 3, y, 142)
                px[x, row + y] = tuple(int(v * k) for v in c) + (255,)
            for y in (0, 1):
                px[x, row + y] = tuple(int(v * (0.62 + 0.16 * y)) for v in px[x, row + y][:3]) + (255,)
        for i, bx in enumerate((1, 7, 13, 19, 25)):
            mid, low, high = BOTTLES[(i * 3 + row // 16 * 2 + i // 3) % 4]
            tall = (7, 8, 6, 8, 7)[(i + row // 16 * 2) % 5]
            top = row + 13 - tall
            for y in range(top, row + 13):
                for w in range(5):
                    if y == top and w in (0, 4):
                        continue                          # les epaules
                    c = high if w == 1 and y < row + 11 else low if w == 4 or y == row + 12 else mid
                    px[bx + w, y] = c + (255,)
            for w in range(1, 4):                         # l'etiquette
                for y in (row + 9, row + 10):
                    px[bx + w, y] = ((214, 202, 170) if y == row + 9 else (176, 162, 128)) + (255,)
            for y in range(top - 3, top):                 # le goulot, le bouchon
                for w in (2, 3):
                    px[bx + w - (1 if w == 3 else 0) + (1 if w == 3 else 0), max(row, y)] = \
                        ((46, 38, 30) if y == top - 3 else (mid if w == 2 else low)) + (255,)
            for y in range(top + 1, row + 13):            # l'ombre portee sur le mur
                if bx + 5 < N and px[bx + 5, y][0] > 60:
                    px[bx + 5, y] = tuple(int(v * 0.66) for v in px[bx + 5, y][:3]) + (255,)
    return im


def everything():
    out = {}
    for k in range(3):
        s = "_%d" % k if k else ""
        for name, fn in (("prismatic_grass_block_top", grass_top), ("prismatic_grass_block_side", grass_side),
                         ("prism_leaves", leaves)):
            im, glow = fn(k)
            out[name + s], out[name + "_glow" + s] = [im], glow
    for name, fn in (("prism_tuft", tuft), ("prism_bloom", bloom), ("prism_sapling", sapling)):
        im, glow = fn()
        out[name], out[name + "_glow"] = [im], glow
    out["hiphog_wood"], out["hiphog_bottle_shelf"] = [wood_bar()], [shelf_bar()]
    path = os.path.join(BLOCK_DIR, "hiphog_glass.png")
    old = Image.open(path)
    if old.width == 16:                                   # une fois refaite, la vitre ne se redessine plus
        out["hiphog_glass"] = [glass_bar(old)]
    return out


def main():
    tex = everything()
    write(tex, "--install" in sys.argv)
    shown = ["prismatic_grass_block_top", "prismatic_grass_block_side", "prism_leaves", "prism_tuft", "prism_bloom",
             "prism_sapling", "hiphog_bottle_shelf", "hiphog_wood", "hiphog_glass"]
    out = Image.new("RGBA", (5 * 390, 3 * 390), (96, 96, 100, 255))
    cells = []
    for n in shown:
        if n in tex:
            im = tex[n][0].copy()
            if n + "_glow" in tex:
                im.alpha_composite(tex[n + "_glow"][0])
            cells.append(im)
    for n in ("prismatic_grass_block_top_glow", "prism_tuft_glow", "prism_bloom_glow", "prism_leaves_glow"):
        cells.append(tex[n][3])
    for i, im in enumerate(cells):
        big = im.resize((384, 384), Image.NEAREST)
        out.alpha_composite(big, (i % 5 * 390, i // 5 * 390))
    out.convert("RGB").save(os.path.join(PV_DIR, "plantes_apres.png"))


if __name__ == "__main__":
    main()
