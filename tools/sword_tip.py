#!/usr/bin/env python3
"""
LA POINTE DE L'EPEE D'EMERAUDE (cahier §117).

La lame gardait toute sa largeur presque jusqu'au bout, s'arrondissait, puis un petit bouton
depassait. On retaille la moitie haute : les deux tranchants convergent en ligne droite jusqu'a un
seul pixel. Les couleurs viennent de l'image d'origine, image par image : la vague de lumiere et les
etincelles qui tombent sont gardees.

Usage : python tools/sword_tip.py <source.png> <sortie.png>
"""
import sys
from PIL import Image

AXIS = 31            # x + y sur l'axe de la lame
START = 9            # x - y ou les tranchants commencent a converger
END = 28.0           # x - y de la pointe
HALF = 6.0           # demi-largeur au depart, contour compris (en x + y)
OUTLINE = (4, 24, 16, 255)


def lum(c):
    return 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2] if c[3] else -1


def half(u):
    """Presque droit, un rien bombe : une dague, pas une aiguille."""
    t = min(1.0, max(0.0, (u - START) / (END - START)))
    return HALF * (1.0 - t ** 1.25) + 0.9 * t


def old_blade(im, x, y):
    """Vrai pour un pixel de l'ancienne lame (pas une etincelle isolee)."""
    return im.getpixel((x, y))[3] > 0 and abs(x + y - AXIS) <= 7


def retouch(im):
    out = im.copy()
    cells = [(x, y) for x in range(32) for y in range(32) if x - y >= START]
    for x, y in cells:
        if abs(x + y - AXIS) <= 7:
            out.putpixel((x, y), (0, 0, 0, 0))

    def pick(u, side, lo, hi, best):
        u = min(u, 22)
        found = [im.getpixel((x, y)) for x, y in cells + [(x, y) for x in range(32) for y in range(32) if x - y == START - 1]
                 if abs(x - y - u) <= 1 and lo <= abs(x + y - AXIS) <= hi and (side == 0 or (x + y - AXIS) * side > 0)
                 and im.getpixel((x, y))[3]]
        return best(found, key=lum)

    for x, y in cells:
        u, v = x - y, x + y - AXIS
        h = half(u)
        a = abs(v)
        if a > h + 0.01 or u > END:
            continue
        side = 1 if v > 0 else -1
        if a > h - 1.35 and u < END - 1:
            c = OUTLINE
        elif a > h - 3.0 or h < 3.2:
            c = pick(u, side, 2, 5, max)                 # le tranchant : le fil clair
            if h < 2.2:
                c = (231, 255, 244, 255)                 # le bout, blanc
        elif a <= 0.5:
            c = pick(u, 0, 0, 1, max)                    # l'arete centrale
        else:
            c = pick(u, side, 1, 3, min)                 # le creux, sombre
        out.putpixel((x, y), c)
    return out


def main():
    src = Image.open(sys.argv[1]).convert('RGBA')
    sheet = Image.new('RGBA', src.size, (0, 0, 0, 0))
    for f in range(src.size[1] // 32):
        sheet.paste(retouch(src.crop((0, 32 * f, 32, 32 * f + 32))), (0, 32 * f))
    sheet.save(sys.argv[2])


if __name__ == '__main__':
    main()
