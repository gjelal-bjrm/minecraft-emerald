#!/usr/bin/env python3
"""
Les dessins des effets d'armes (24 dec. 2026, cahier §120) : une planche de 1024 x 512, en blanc, que le
rendu teinte (client/ArcFx.java). Dessines par la formule, au pixel, en quatre ou cinq forces franches :
la famille est celle des lueurs d'amelioration. Aucune image du jeu ni d'un autre mod.

    python tools/weapon_fx.py [apercu.png]
"""
import math
import os
import random
import sys

from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                   "src/main/resources/assets/emeraldweapons/textures/fx/weapons.png")
sheet = Image.new("RGBA", (1024, 512), (255, 255, 255, 0))
rnd = random.Random(11)


def draw(x0, y0, w, h, f, levels=5):
    for y in range(h):
        for x in range(w):
            a = max(0.0, min(1.0, f(x + 0.5, y + 0.5)))
            a = round(a * levels) / levels
            if a > 0:
                sheet.putpixel((x0 + x, y0 + y), (255, 255, 255, int(a * 255)))


def polar(x, y, c=64.0):
    dx, dy = x - c, y - c
    return math.hypot(dx, dy), math.atan2(dy, dx)


def segment(x, y, a, b):
    ax, ay, bx, by = *a, *b
    t = max(0, min(1, ((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / ((bx - ax) ** 2 + (by - ay) ** 2)))
    return math.hypot(x - ax - t * (bx - ax), y - ay - t * (by - ay))


STAR = [(64 + 45 * math.cos(2 * math.pi * k / 7 - math.pi / 2), 64 + 45 * math.sin(2 * math.pi * k / 7 - math.pi / 2))
        for k in range(7)]


def glyph():
    """Un signe : quatre ou cinq traits entre les points d'une grille de trois sur quatre."""
    out, at = [], (rnd.randrange(3), 0)
    for _ in range(rnd.randrange(4, 6)):
        to = (max(0, min(2, at[0] + rnd.choice((-1, 0, 1)))), max(0, min(3, at[1] + rnd.choice((-1, 1, 1, 0)))))
        if to != at:
            out.append((at, to))
        at = to
    return out or [((1, 0), (1, 3))]


GLYPHS = [glyph() for _ in range(21)]


def sigil(x, y):
    """Le cercle exterieur : trois filets, vingt et un signes traces au trait, sept attaches."""
    r, t = polar(x, y)
    if abs(r - 62.6) < 0.6 or abs(r - 49.5) < 0.5 or abs(r - 47.6) < 0.25:
        return 1.0
    k = (t / (2 * math.pi) * 21) % 21
    u, v = ((k % 1.0) - 0.5) * 2 * math.pi * 56 / 21, r - 56
    if any(segment(u, v, ((a - 1) * 3.0, b * 2.9 - 4.35), ((c - 1) * 3.0, d * 2.9 - 4.35)) < 0.55
           for (a, b), (c, d) in GLYPHS[int(k)]):
        return 0.9
    if int(k) % 3 == 0 and abs(u - 8.4) + abs(v) < 1.6:
        return 1.0
    return 0.0


def star(x, y):
    """L'etoile a sept branches (une par couleur), qui tourne a l'envers du cercle."""
    r, _ = polar(x, y)
    a = 1.0 if abs(r - 46) < 0.9 or abs(r - 18) < 0.8 else 0.0
    for k in range(7):
        if r > 18 and segment(x, y, STAR[k], STAR[(k + 3) % 7]) < 0.75:
            a = max(a, 0.8)
        if abs(math.hypot(x - STAR[k][0], y - STAR[k][1])) < 3.2:
            a = 1.0
    return a


GRAIN = [rnd.random() for _ in range(256)]


def grain(t, n):
    k = (t / (2 * math.pi) % 1.0) * n
    i, f = int(k), k % 1.0
    return GRAIN[i % n] * (1 - f) + GRAIN[(i + 1) % n] * f


def ring(x, y):
    """L'onde : un front net, et derriere lui des stries de longueurs inegales."""
    r, t = polar(x, y)
    if r > 63:
        return 0
    if r > 61.6:
        return 1.0
    reach = 4 + 20 * grain(t, 84) ** 1.6
    return max(0, 1 - (61.6 - r) / reach) ** 1.5 * 0.6


def slash(x, y, edge=False):
    """Le croissant d'une lame, ouvert vers la gauche ; edge : son seul fil, plus clair."""
    r, t = polar(x, y)
    s = t / 1.45
    if abs(s) >= 1:
        return 0
    thick = 30 * (1 - abs(s) ** 1.7)
    out = 62 - 5 * s * s
    if r > out or r < out - thick:
        return 0
    d = (out - r) / max(1.0, thick)
    if edge:
        return 1.0 if out - r < 1.0 + 3.2 * (1 - abs(s)) else 0
    n = GRAIN[int(r * 0.9) % 256]
    return (1 - d) ** 0.8 * (0.45 + 0.55 * n) * (1 - 0.5 * max(0, s))


def flare(x, y):
    dx, dy = abs(x - 32), abs(y - 32)
    r = math.hypot(dx, dy)
    long = max(0, 1 - max(dx, dy) / 31) * (1.0 if min(dx, dy) < 1.6 * (1 - max(dx, dy) / 32) + 0.3 else 0)
    diag = max(0, 1 - r / 20) * (1.0 if abs(dx - dy) < 1.3 else 0)
    return max(long, diag, 1.3 - r / 6.5)


DUST = random.Random(129)                     # a part : les autres dessins gardent leur tirage
WAVE = [(k, 0.05 / k ** 0.5, DUST.random() * 6.3) for k in (2, 3, 5, 7)]


def glow(x, y):
    """Une lueur sans contour : bord ondule, puis grains epars. En paliers et bien ronde, elle montrait des
    anneaux nets autour des tirs (le shader jette tout ce qui est sous un dixieme d'opacite)."""
    ang = math.atan2(y - 32, x - 32)
    wide = 31 * (0.86 + sum(a * math.sin(k * ang + p) for k, a, p in WAVE))
    v = max(0, 1 - math.hypot(x - 32, y - 32) / wide) ** 1.6
    v *= 0.94 + 0.12 * DUST.random()
    if v < 0.16:
        return 0.16 if DUST.random() < (v / 0.16) ** 1.3 else 0
    return min(1, v)


RAY = [(rnd.random(), rnd.random()) for _ in range(64)]


def curtain(x, y):
    """Le rideau d'aurore : des rayons verticaux, pleins en bas, de hauteurs inegales. Boucle en largeur."""
    h, b = RAY[int(x) % 64]
    h2, _ = RAY[(int(x) // 4 * 4) % 64]
    top = 0.25 + 0.45 * h2 + 0.3 * h
    v = 1 - y / 64
    return (0.35 + 0.65 * b) * max(0, 1 - v / top) ** 0.9 + (0.6 if y > 61 else 0)


def streak(x, y):
    """Un ruban : plein au milieu, effile vers la queue (a gauche)."""
    v = abs(y - 8) / 8
    return max(0, 1 - v ** 1.6) * (x / 64) ** 1.3 * (1.0 if v < 0.35 else 0.7)


def petal(x, y):
    """Une flamme qui monte."""
    v = 1 - y / 48
    half = 15 * math.sin(math.pi * min(1, (1 - v) * 0.86 + 0.02)) ** 0.8 * (1 - v * 0.25)
    c = 32 + 6 * math.sin(v * 5)
    d = abs(x - c) / max(0.5, half)
    return 0 if d > 1 else 1.0 if d < 0.45 and v < 0.6 else 0.65 - 0.3 * v


def bolt(x, y):
    """Le sol fendu : sept fentes droites qui se brisent en marches, pour le pied de la foudre."""
    r, t = polar(x, y)
    a = 0.0
    for k in range(7):
        base = 2 * math.pi * k / 7
        px, py = 64, 64
        for i in range(1, 7):
            ang = base + (GRAIN[k * 9 + i] - 0.5) * 1.1
            nx, ny = px + 10 * math.cos(ang), py + 10 * math.sin(ang)
            w = 2.6 - 0.36 * i
            if segment(x, y, (px, py), (nx, ny)) < w:
                a = max(a, 1.0 - 0.1 * i)
            px, py = nx, ny
    return a


def fine(f):
    return lambda x, y: f(x / 2, y / 2)


draw(0, 0, 256, 256, fine(sigil))
draw(256, 0, 256, 256, fine(star))
draw(512, 0, 256, 256, fine(ring))
draw(768, 0, 256, 256, fine(slash))
draw(0, 256, 256, 256, fine(lambda x, y: slash(x, y, True)))
draw(256, 256, 256, 256, fine(bolt))
draw(512, 256, 64, 64, flare, 8)
draw(576, 256, 64, 64, glow, 255)
draw(640, 256, 64, 64, curtain)
draw(704, 256, 64, 16, streak)
draw(704, 272, 64, 48, petal)
draw(768, 256, 8, 32, lambda x, y: max(0, 1 - abs(y - 16) / 16) ** 1.7, 16)
draw(784, 256, 8, 8, lambda x, y: 1.0)
os.makedirs(os.path.dirname(OUT), exist_ok=True)
sheet.save(OUT)
if len(sys.argv) > 1:
    bg = Image.new("RGBA", sheet.size, (24, 26, 40, 255))
    bg.alpha_composite(sheet)
    bg.resize((2048, 1024), 0).convert("RGB").save(sys.argv[1])
