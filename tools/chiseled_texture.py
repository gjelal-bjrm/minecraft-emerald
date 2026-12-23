#!/usr/bin/env python3
"""
Arcencium cisele (chiseled_arcencium) : 64x64, 8 images, quatre variantes.

« Quatre dalles et un clou », choisi par le joueur parmi six concepts. Rien que des carres
et des rectangles : une rose des vents dans un anneau a ete rejetee (« il faut pas qu'on
denature le theme de Minecraft »). Le motif est une carte de hauteurs sur une grille de
32x32 cases de deux pixels ; les aretes claires et sombres s'en deduisent.

La pierre est celle des briques (tools/bricks_texture.py). La COULEUR reste au fond de la
croix, entre les dalles.

LE RACCORD : la croix file d'un bloc a l'autre. Aux bords, toutes les variantes ont donc
la meme teinte et la meme lueur ; elles ne divergent que vers le milieu.

Usage :
    python tools/chiseled_texture.py            # apercus seulement (tools/preview/blocks)
    python tools/chiseled_texture.py --install  # ecrit les textures dans le mod
"""

import colorsys
import os
import random
import sys

from PIL import Image

from bricks_texture import clamp, shade, stone
from planks_texture import BLOCK_DIR, FRAMETIME, N, NFRAMES, PV_DIR, h, inner, noise

NAME = "chiseled_arcencium"
COUNT = 4


def half(u):
    """Distance au milieu, 0..15, symetrique."""
    return u - 16 if u >= 16 else 15 - u


def height(px, py):
    """(hauteur 0..4, dans la croix ?) en un pixel ; hors du bloc, la croix continue."""
    x, y = half(px % N // 2), half(py % N // 2)
    if x < 4 and y < 4:
        return (4, False) if x < 3 and y < 3 else (0, False)          # le clou, dans son creux
    if x == 0 or y == 0:
        return 0, True
    if not (0 <= px < N and 0 <= py < N):
        return 1, False
    d = min(x - 1, y - 1, 15 - x, 15 - y)
    return (3 if d < 2 else 0 if d == 2 else 2), False                # le cadre, le sillon, la dalle


def surface(var):
    """{(x, y): (ton 0..1, force de la couleur 0..1)}"""
    res = {}
    for y in range(N):
        for x in range(N):
            z, cross = height(x, y)
            up, left = height(x, y - 1)[0], height(x - 1, y)[0]
            down, right = height(x, y + 1)[0], height(x + 1, y)[0]
            s = 0.22 + 0.095 * z + 0.80 * stone(x, y, 1300 + var * 57) * (0.4 if z == 0 else 1)
            worn = 0.65 + 0.7 * noise(x, y / 4.5, 1350 + var, 14)
            if z == 2:                                     # chaque dalle a son ton
                s += (h(x // 32, y // 32, 1390 + var) - 0.5) * 0.13 + 0.06
            if z:
                if up < z:
                    s += 0.24 * worn
                elif left < z:
                    s += 0.16 * worn
                if down < z:
                    s -= 0.22
                elif right < z:
                    s -= 0.17
                if (up < z or left < z) and noise(x, y / 2.5, 1370 + var, 22) > 0.84:
                    s -= 0.20                              # l'arete ebrechee
            else:
                s -= 0.12
            if up > z or left > z:
                s -= 0.07
            k = 0.0
            if cross:
                upright = half(x // 2) == 0
                along = y if upright else x
                w = inner(along)
                own = clamp((noise(along, 0.5 + var * 3 + upright * 40, 1400, 5) - 0.20) / 0.40)
                k = 0.62 * (1 - w) + (0.30 + 0.60 * own) * w
                k *= 0.80 if not (up or left or down or right) else 0.12
            res[x, y] = (s, k)
    return res


def frames(var):
    base = surface(var)
    res = []
    for fr in range(NFRAMES):
        im = Image.new("RGBA", (N, N))
        px = im.load()
        for (x, y), (s, k) in base.items():
            c = shade(s)
            if k:
                col = colorsys.hsv_to_rgb(((x + y) / N + fr / NFRAMES) % 1.0, 0.58, 0.86)
                c = tuple(c[i] + (col[i] * 255 - c[i]) * k for i in range(3))
            px[x, y] = tuple(int(round(v)) for v in c) + (255,)
        res.append(im)
    return res


def name(var):
    return NAME + ("_%d" % var if var else "")


def main():
    os.makedirs(PV_DIR, exist_ok=True)
    firsts = []
    for var in range(COUNT):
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
    # pose dans un mur de briques, a cote du bloc agrandi
    rnd = random.Random(5)
    bricks = [Image.open(os.path.join(BLOCK_DIR, "arcencium_bricks%s.png" % s)).convert("RGBA").crop((0, 0, N, N))
              for s in [""] + ["_%d" % i for i in range(1, 8)]]
    wall = Image.new("RGBA", (N * 6, N * 4))
    for a in range(6):
        for b in range(4):
            wall.paste(rnd.choice(firsts if b == 1 or (b == 2 and a in (2, 3)) else bricks), (a * N, b * N))
    out = Image.new("RGBA", (768 + 1152, 768))
    out.paste(firsts[0].resize((768, 768), Image.NEAREST), (0, 0))
    out.paste(wall.resize((1152, 768), Image.NEAREST), (768, 0))
    out.save(os.path.join(PV_DIR, NAME + "_mur.png"))


if __name__ == "__main__":
    main()
