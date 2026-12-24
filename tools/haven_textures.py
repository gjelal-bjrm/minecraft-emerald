#!/usr/bin/env python3
"""
Les matieres de Haven (le bar Hip Hog) redessinees au pixel, 32 x 32 (cahier §130).

Avant, chaque bloc etait l'image de Jak 3 reduite a 16 pixels par moyenne : les briques, les soudures, le
capiton et le tissage y fondaient en taches. Ici le dessin est refait trait par trait dans la grammaire de
Minecraft -- six tons par matiere, des aretes nettes, une lumiere qui vient d'en haut a gauche -- et seules
les COULEURS viennent du jeu : la gamme de chaque bloc est relevee sur sa texture d'origine.

Les grandes surfaces ont des variantes, tirees au hasard par le jeu, pour ne pas faire de grille.

    python tools/haven_textures.py            # la planche avant / apres seulement
    python tools/haven_textures.py --install  # ecrit textures, modeles et etats
"""

import json
import math
import os
import sys

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "emeraldweapons")
BLOCK_DIR = os.path.join(ASSETS, "textures", "block")
RANGES = os.path.join(ROOT, "tools", "refs", "haven_tones.json")
BOARD = os.path.join(ROOT, "build", "apercus", "haven_textures.png")
N = 32


# ------------------------------------------------------------------ les outils

def h(x, y, seed=0):
    n = (int(x) * 374761393 + int(y) * 668265263 + seed * 2147483647 + 1013904223) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 16)) * 2246822519) & 0xFFFFFFFF
    return ((n ^ (n >> 15)) & 0xFFFF) / 65535.0


def soft(x, y, cx, cy, seed):
    """Un bruit doux qui boucle sur le bloc : cx x cy mailles."""
    fx, fy = x * cx / N, y * cy / N
    ix, iy = int(math.floor(fx)), int(math.floor(fy))
    tx, ty = fx - ix, fy - iy
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    a, b = h(ix % cx, iy % cy, seed), h((ix + 1) % cx, iy % cy, seed)
    c, d = h(ix % cx, (iy + 1) % cy, seed), h((ix + 1) % cx, (iy + 1) % cy, seed)
    return (a + (b - a) * tx) * (1 - ty) + (c + (d - c) * tx) * ty


def tones(im, rows=None):
    """Six tons, du plus sombre au plus clair, releves sur la texture du jeu."""
    im = im.convert("RGB")
    if rows:
        im = im.crop((int(rows[0] * im.width), int(rows[1] * im.height), int(rows[2] * im.width), int(rows[3] * im.height)))
    px = sorted(im.get_flattened_data(), key=lambda p: p[0] * 3 + p[1] * 6 + p[2])
    out = []
    for q in (0.02, 0.16, 0.38, 0.62, 0.84, 0.98):
        i = int(q * (len(px) - 1))
        part = px[max(0, i - len(px) // 50):i + len(px) // 50 + 1]
        out.append([round(sum(p[k] for p in part) / len(part)) for k in range(3)])
    return out


class Tile:
    """Une toile : chaque pixel porte sa matiere et son ton ; la couleur n'arrive qu'a la fin."""

    def __init__(self, main):
        self.main = main
        self.px = {(x, y): (main, 2.5) for x in range(N) for y in range(N)}

    def set(self, x, y, tone, mat=None):
        self.px[x % N, y % N] = (mat or self.px[x % N, y % N][0], tone)

    def add(self, x, y, by):
        m, t = self.px[x % N, y % N]
        self.px[x % N, y % N] = (m, t + by)

    def fill(self, fn, mat=None, box=(0, 0, N, N)):
        for y in range(box[1], box[3]):
            for x in range(box[0], box[2]):
                v = fn(x, y)
                if v is not None:
                    self.set(x, y, v, mat)

    def rect(self, box, light=1.2, dark=1.2):
        """Une arete en relief : claire en haut et a gauche, sombre en bas et a droite."""
        x0, y0, x1, y1 = box
        for x in range(x0, x1):
            self.add(x, y0, light)
            self.add(x, y1 - 1, -dark)
        for y in range(y0 + 1, y1 - 1):
            self.add(x0, y, light)
            self.add(x1 - 1, y, -dark)

    def rivet(self, x, y, mat=None):
        self.set(x, y, 5, mat)
        self.set(x + 1, y, 3.6, mat)
        self.set(x, y + 1, 3.2, mat)
        self.set(x + 1, y + 1, 1, mat)
        self.add(x + 2, y + 1, -0.9)
        self.add(x + 1, y + 2, -0.9)

    def image(self, ranges):
        im = Image.new("RGBA", (N, N))
        for (x, y), (m, t) in self.px.items():
            r = ranges[m]
            # par demi-tons : la gamme reste courte, sans aplats grossiers
            t = max(0.0, min(5.0, round(t * 2) / 2))
            i = min(4, int(t))
            im.putpixel((x, y), tuple(int(round(r[i][k] + (r[i + 1][k] - r[i][k]) * (t - i))) for k in range(3)) + (255,))
        return im


def worn(seed, base=2.5, big=1.5, small=0.7):
    """Une tole patinee : de grandes plages, des bosses, un peu de grain."""
    return lambda x, y: base + big * (soft(x, y, 4, 4, seed) - 0.5) + 2.6 * small * relief(x, y, 8, seed + 1) \
        + 0.6 * (h(x, y, seed + 2) - 0.5)


def relief(x, y, cells, seed):
    """La pente d'un bruit eclairee d'en haut a gauche : une matiere bosselee, pas une tache."""
    return soft(x + 1, y + 1, cells, cells, seed) - soft(x, y, cells, cells, seed)


def scratches(t, count, seed, by=0.9, length=6):
    for i in range(count):
        x, y = int(h(i, 1, seed) * N), int(h(i, 2, seed) * N)
        n = 2 + int(h(i, 3, seed) * length)
        for k in range(n):
            t.add(x + k, y - k // 2, by if i % 3 else -by)


# ------------------------------------------------------------------ les matieres

def strip(t, seed, x0=6, w=8):
    """La bande d'acier soudee sur la tole : bords dechiquetes, cordon, rivets."""
    for y in range(N):
        left = x0 - (1 if h(y // 3, 0, seed) > 0.55 else 0)
        right = x0 + w + (1 if h(y // 3, 1, seed) > 0.55 else 0)
        for x in range(left, right):
            edge = x in (left, right - 1)
            v = 0.3 if edge else 2.6 + 0.9 * (h(x, y // 8, seed + 3) - 0.5) + 0.5 * (h(x, y, seed + 4) - 0.5)
            if x == left + 1:
                v += 1.3
            if x == right - 2:
                v -= 0.9
            t.set(x, y, v, "acier")
        t.add(right, y, -1.0)
    for y in (3, 19):
        t.rivet(x0 + w // 2 - 1, y, "acier")


def painted(mat, seed):
    """La tole peinte : la peinture s'ecaille et laisse voir l'acier."""
    def make(v):
        t = Tile(mat)
        t.fill(worn(seed + v * 20, 2.6, 2.2, 0.8))
        scratches(t, 7, seed + v * 20 + 5)
        for i in range(3):
            cx, cy = 17 + int(h(i, v, seed + 7) * 12), int(h(i, v, seed + 8) * N)
            for dy in range(-1, 2):
                for dx in range(-2, 3):
                    if h(cx + dx, cy + dy, seed + 9) > 0.35 + 0.18 * (abs(dx) + abs(dy)):
                        t.set(cx + dx, cy + dy, 1.4 if dy < 1 else 4.2)
        strip(t, seed + v)
        return t
    return make


def plaster(v):
    """Le crepi ocre, taloche a la main : des bosses eclairees d'en haut, quelques creux nets."""
    t = Tile("mur")
    t.fill(lambda x, y: 2.8 + 0.9 * (soft(x, y, 2, 2, 30 + v * 9) - 0.5) + 4.2 * relief(x, y, 8, 34 + v * 9)
           + 1.5 * relief(x, y, 16, 35 + v * 9) + 0.4 * (h(x, y, 36 + v) - 0.5))
    for i in range(6):
        x, y = int(h(i, v, 31) * N), int(h(i, v, 32) * N)
        w = 2 + int(h(i, v, 33) * 3)
        for k in range(w):
            t.set(x + k, y + (k > 1), 0.6)
            t.add(x + k, y + 1 + (k > 1), 1.2)
    return t


def bricks(v):
    """Les briques sombres du jeu, prises dans un joint ocre qui a bave sur leurs bords."""
    t = Tile("joint")
    t.fill(lambda x, y: 2.4 + 1.6 * relief(x, y, 16, 50 + v) + 0.8 * (h(x, y, 56 + v) - 0.5))
    for row in range(4):
        y0 = row * 8
        for b in range(2):
            x0 = b * 16 + (0 if row % 2 else 8)
            base = (0.9, 1.5, 2.0, 2.5)[int(h(b, row, 52 + v * 3) * 4)]
            for y in range(y0 + 1, y0 + 8):
                for x in range(x0 + 1, x0 + 16):
                    if x in (x0 + 1, x0 + 15) and y in (y0 + 1, y0 + 7):
                        continue
                    rim = x in (x0 + 1, x0 + 15) or y in (y0 + 1, y0 + 7)
                    if rim and h(x % N // 2, y // 2, 53 + v) > 0.86:
                        continue                              # le joint a deborde
                    e = 0.9 if y == y0 + 1 or x == x0 + 1 else -0.9 if y == y0 + 7 or x == x0 + 15 else 0
                    t.set(x, y, max(0, base + e + 2.6 * relief(x % N, y, 8, 55 + v) + 0.6 * (h(x % N, y, 57) - 0.5)), "brique")
    return t


def roof(v):
    """Le toit de tole rouge : il s'efface derriere le decor, comme dans le jeu. Sans arete : pas de grille."""
    t = Tile("toit")
    t.fill(lambda x, y: 2.2 + 1.1 * (soft(x, y, 4, 2, 70 + v) - 0.5) + 0.8 * (h(x, y // 5, 71 + v) - 0.5))
    scratches(t, 3, 72 + v, 0.6, 4)
    return t


def red_metal(v):
    """Le montant rouge : deux aretes usees jusqu'au metal clair, l'ombre de chaque cote."""
    t = Tile("rouge")
    t.fill(lambda x, y: (1.0 if x < 6 or x > 26 else 2.8) + 1.0 * (soft(x, y, 4, 4, 80 + v) - 0.5) + 2.2 * relief(x, y, 8, 81 + v)
           + 0.5 * (h(x, y, 85 + v) - 0.5))
    for x0 in (6, 22):
        for y in range(N):
            left = h(y // 3, x0, 82 + v) > 0.62
            right = h(y // 4, x0, 86 + v) > 0.55
            t.set(x0 - 1, y, 0.5)
            t.set(x0, y, 3.4 if left else 1.4, "acier" if left else "rouge")
            t.set(x0 + 1, y, 4.1 - 0.8 * h(x0, y // 2, 83), "acier")
            t.set(x0 + 2, y, 3.4 if right else 2.4, "acier")
            t.set(x0 + 3, y, 2.4 if right else 0.8, "acier" if right else "rouge")
    scratches(t, 5, 84 + v)
    return t


def red_panel(v):
    """Trois panneaux rouges enchasses dans un cadre d'acier."""
    t = Tile("cadre")
    t.fill(worn(90 + v, 2.8, 1.2, 0.8))
    for y0, y1 in ((2, 9), (12, 21), (24, 31)):
        t.rect((3, y0 - 1, 30, y1 + 1), -1.6, -1.4)             # le creux du cadre
        for y in range(y0, y1):
            for x in range(4, 29):
                e = 0.9 if y == y0 or x == 4 else -0.9 if y == y1 - 1 or x == 28 else 0
                t.set(x, y, (3.1 if y0 == 12 else 1.0) + e + 1.4 * (soft(x, y, 4, 8, 91 + v) - 0.5) + 0.5 * (h(x, y, 92) - 0.5), "rouge")
    for y in range(N):
        t.add(0, y, 1.0)
        t.add(31, y, -1.0)
    t.rivet(1, 10)
    t.rivet(1, 22)
    return t


def weave(x, y, v):
    """Le tissage : des fils par deux, dessus dessous."""
    over = (x // 2 + y // 2) % 2 == 0
    e = (0.5 if y % 2 == 0 else -0.4) if over else (0.2 if x % 2 == 0 else -0.6)
    return 2.5 + e + 1.0 * (soft(x, y, 4, 4, 100 + v) - 0.5) + 0.5 * (h(x // 2, y // 2, 101 + v) - 0.5)


def carpet(v):
    t = Tile("tapis")
    t.fill(lambda x, y: weave(x, y, v))
    return t


def step(v):
    """La marche : le tapis, son nez use, la contremarche dans l'ombre."""
    t = Tile("marche")
    t.fill(lambda x, y: weave(x, y, v) + (-0.5 + y / 22.0 if y < 21 else 0))
    for x in range(N):
        for y, n in ((21, 4.4), (22, 4.8), (23, 3.6), (24, 0.4)):
            t.set(x, y, n + 0.7 * (h(x // 2, y, 111 + v) - 0.5))
        for y in range(25, N):
            t.add(x, y, -1.3)
    return t


def metal_floor(v):
    """Le sol d'acier bleute : brosse, raye par les pas ; un joint a peine marque."""
    t = Tile("sol")
    t.fill(lambda x, y: 2.6 + 0.9 * (soft(x, y, 2, 2, 120 + v * 7) - 0.5) + 2.4 * relief(x, y, 8, 122 + v * 7) + 0.8 * (h((x + y * 2) // 4, (y * 2 - x) // 9, 121 + v) - 0.5))
    scratches(t, 9, 123 + v * 5, 0.9, 7)
    for i in range(N):
        t.add(i, 0, 0.5)
        t.add(0, i, 0.5)
        t.add(i, 31, -0.7)
        t.add(31, i, -0.7)
    return t


def floor_grate(v):
    """La tole profilee : un creux entre deux nervures."""
    t = Tile("profil")
    prof = {0: 4.6, 1: 3.6, 2: 3.4, 3: 3.4, 4: 3.5, 5: 3.4, 6: 4.5, 7: 0.3, 8: 1.0, 22: 1.4, 23: 4.8, 24: 3.4, 25: 3.0, 26: 2.8,
            27: 2.8, 28: 2.6, 29: 2.2, 30: 0.8, 31: 0.2}
    t.fill(lambda x, y: prof.get(y, 1.9) + (1.0 if 8 < y < 22 else 0.7) * (soft(x, y, 4, 8, 130 + v) - 0.5) + 0.5 * (h(x // 3, y, 131 + v) - 0.5))
    for x in (5, 21):
        t.rivet(x, 26)
        t.rivet(x, 3)
    scratches(t, 4, 132 + v, 0.7)
    return t


def pillar(v):
    """Le pilier olive : rond, la peinture craquelee."""
    t = Tile("pilier")
    t.fill(lambda x, y: 0.9 + 2.9 * math.sin(math.pi * (x + 0.5) / N) ** 0.8 + 2.8 * relief(x, y, 8, 140 + v) + 0.4 * (h(x, y, 141 + v) - 0.5))
    for i in range(10):
        x, y = 7 + int(h(i, v, 142) * 18), int(h(i, v, 143) * N)
        for k in range(3 + int(h(i, v, 144) * 4)):
            t.add(x, y, -1.0)
            t.add(x + 1, y, 0.6)
            y += 1
            x += (h(i, k, 145) > 0.6) - (h(i, k, 146) > 0.6)
    return t


def mirror(v):
    """L'acier poli : un reflet franc, deux filets, le brosse en long."""
    band = [1.0, 1.4, 1.8, 2.2, 2.2, 2.0, 1.6, 1.6, 2.0, 2.6, 3.2, 3.8, 4.4, 4.8, 5.0, 5.0,
            4.8, 4.4, 3.8, 3.2, 2.6, 2.2, 1.8, 1.6, 2.0, 2.4, 2.6, 2.4, 2.0, 1.6, 1.2, 0.8]
    t = Tile("chrome")
    t.fill(lambda x, y: 1.0 + band[x] * 0.72 + 0.5 * (h(x, y // 10, 150 + v) - 0.5))
    return t


def chrome(v):
    """La tole d'acier poli des murs : brossee en long, une arete, un reflet large et discret. En plein miroir,
    des murs entiers faisaient des rayures de rideau."""
    t = Tile("chrome")
    t.fill(lambda x, y: 2.1 + 0.55 * math.sin(math.pi * (x + 0.5) / N) + 0.7 * (h(x, y // 12, 150 + v) - 0.5)
           + 1.4 * relief(x, y, 4, 151 + v))
    t.rect((0, 0, N, N), 1.1, 1.0)
    for x in (2, 27):
        for y in (2, 27):
            t.rivet(x, y)
    scratches(t, 4, 152 + v, 0.7)
    return t


def booth(v):
    """La banquette : un capiton de cuir gris, ses boutons, un passepoil bleu au pied."""
    t = Tile("cuir")
    for y in range(N):
        for x in range(N):
            k = x % 8
            fold = [0.3, 2.2, 3.6, 4.2, 3.8, 3.0, 2.0, 1.0][k]
            if 17 <= y <= 20:
                fold -= (1.6, 2.4, 2.0, 0.9)[y - 17]
            fold += 0.5 * math.sin(math.pi * min(y, 17) / 17) if y < 17 else 0
            t.set(x, y, fold + 0.5 * (h(x, y // 3, 160) - 0.5))
    for x in range(3, N, 8):
        t.set(x, 18, 4.6)
        t.set(x + 1, 18, 3.4)
        t.set(x, 19, 2.6)
        t.set(x + 1, 19, 0.6)
    for x in range(N):
        t.set(x, 28, 0.4)
        t.set(x, 29, 4.0 if x % 4 else 2.8, "bleu")
        t.set(x, 30, 2.4 if x % 4 else 1.4, "bleu")
        t.set(x, 31, 0.3)
    return t


def grey_metal(v):
    """Le panneau gris-vert : quatre plaques tenues par une croix en relief."""
    t = Tile("gris")
    t.fill(worn(170 + v, 1.9, 1.5, 0.8))
    for y in range(N):
        for x in range(13, 20):
            t.set(x, y, {13: 0.3, 14: 4.6, 19: 0.6}.get(x, 3.4) + 0.6 * (h(x, y // 4, 171) - 0.5))
    for x in range(N):
        for y, n in ((23, 0.4), (24, 4.8), (25, 3.8), (26, 3.4), (27, 0.6)):
            t.set(x, y, n + 0.5 * (h(x // 4, y, 172) - 0.5))
    t.rivet(16, 25)
    t.rivet(16, 8)
    for x in (4, 27):
        t.rivet(x, 3)
        t.rivet(x, 19)
    scratches(t, 5, 173 + v, 0.8)
    return t


def counter(v):
    """Le comptoir : un vert presque noir, verni, et sa plinthe rouge."""
    t = Tile("vernis")
    for y in range(N):
        for x in range(N):
            s = (x + y) % 32
            shine = 1.5 if s in (9, 10, 11) else 0.9 if s in (14, 20, 21) else 0
            t.set(x, y, 1.9 + shine + 0.7 * (h((x + y) // 2, 0, 180) - 0.5) + 0.3 * (h(x, y, 181) - 0.5))
    for x in range(N):
        t.set(x, 0, 4.2)
        t.set(x, 1, 1.0)
        for y, n in ((27, 0.2), (28, 4.4), (29, 3.0), (30, 2.0), (31, 0.4)):
            t.set(x, y, n + (0.5 if x % 8 == 0 else 0), "rouge")
    return t


GLYPHS = ("##############...",
          "##############...",
          "...........##....",
          "...........##..##",
          ".#######...##..##",
          ".#######...##....",
          ".##...##...##....",
          ".##...##...##....",
          ".##...##...##..##",
          ".##...##.......##",
          ".##...###........")


def crate(v):
    """La caisse kaki : un cadre rivete, un panneau embouti ; 0, le flanc et son marquage ; 1, le couvercle."""
    t = Tile("kaki")
    t.fill(worn(190 + v, 2.9, 1.2, 0.7))
    for i in range(3):
        t.rect((i, i, N - i, N - i), 0.9 if i == 0 else 0, 1.1 if i == 0 else 0)
    t.rect((4, 4, 28, 28), -1.7, -1.3)
    t.rect((5, 5, 27, 27), 0.7, 0.8)
    for x in (1, 28):
        for y in (1, 28):
            t.rivet(x, y)
    if v == 1:
        for x in range(6, 26):
            for y, n in ((10, -1.4), (11, 0.9), (20, -1.4), (21, 0.9)):
                t.add(x, y, n)
    for y, row in enumerate(GLYPHS if v == 0 else ()):
        for x, c in enumerate(row):
            if c == "#":
                t.set(8 + x, 11 + y, 0.3 if h(x, y, 193) > 0.2 else 0.9)
    scratches(t, 5, 192 + v, 0.8)
    return t


def curtain(v):
    """Le rideau ocre : des plis debout, inegaux, et l'ourlet."""
    fold = [1.2, 2.0, 3.0, 3.9, 4.4, 4.0, 3.2, 2.2, 1.0, 0.4, 1.4, 2.6, 3.4, 3.8, 3.2, 2.2,
            1.4, 0.8, 1.8, 3.0, 4.0, 4.6, 4.2, 3.4, 2.6, 1.6, 0.6, 1.6, 2.6, 3.2, 2.8, 1.8]
    t = Tile("toile")
    t.fill(lambda x, y: fold[(x + (1 if 10 < y < 22 else 0)) % N] * 0.8 + 0.4 + 0.6 * (h(x, y // 2, 200) - 0.5) + (0.2 if y % 2 else -0.2))
    for x in range(N):
        t.add(x, 28, -1.2)
        t.add(x, 29, 0.7)
        t.add(x, 31, -0.8)
    return t


def tube_lamp(v):
    """La lampe a trois tubes : un cadre, le verre depoli, la lumiere au coeur de chaque tube."""
    t = Tile("lampe")
    for y in range(N):
        for x in range(N):
            if x < 2 or x > 29 or y < 2 or y > 29:
                edge = x in (0, 31) or y in (0, 31)
                t.set(x, y, 0.2 if edge else 1.2)
                continue
            k = (x - 2) % 28 / 28 * 3
            c = 1 - abs((k % 1) - 0.5) * 2                 # au milieu du tube : 1
            m = 1 - abs(y - 18) / 17.0                     # plus fort un peu sous le milieu
            t.set(x, y, 0.9 + 4.6 * max(0, c) ** 0.8 * (0.35 + 0.65 * max(0, m)))
    for x in range(2, 30):
        t.add(x, 2, -0.8)
    for x0 in (2, 11, 20):
        for y in range(5, 13):
            t.add(x0 + 3, y, 0.8)
    return t


def lens(v):
    """La lampe rouge : une lentille taillee, au feu orange."""
    t = Tile("feu")
    for y in range(N):
        for x in range(N):
            d = min(x, y, 31 - x, 31 - y)
            if d < 3:
                t.set(x, y, (0.2, 1.0, 0.0)[d] + (0.8 if d == 1 and x + y < 31 else 0))
                continue
            r = max(abs(x - 15.5), abs(y - 15.5)) * 0.62 + (abs(x - 15.5) + abs(y - 15.5)) * 0.30
            v = 5.2 - r * 0.30
            v += 0.6 if (x - y) % 8 == 0 or (x + y) % 8 == 7 else 0
            t.set(x, y, max(0.8, v))
    return t


def cushion(v):
    """L'assise des tabourets : cuir rouge bombe, coutures."""
    t = Tile("assise")
    for y in range(N):
        for x in range(N):
            d = min(x, y, 31 - x, 31 - y)
            t.set(x, y, min(4.6, 0.8 + d * 0.42) + (0.5 if x + y < 31 else -0.2) + 0.5 * (h(x, y, 210) - 0.5))
    for i in range(N):
        for a, b in ((i, 15), (15, i)):
            t.set(a, b, 0.9 if i % 3 else 3.4)
    return t


# ------------------------------------------------------------------ le catalogue

# bloc : (dessin, variantes, {matiere: (texture de Jak 3, zone)})
STEEL = ("hip-tgreenmetal01", (0.25, 0, 0.40, 1))
CATALOG = {
    "roof": (roof, 3, {"toit": ("hip-troofmetal01", (0.0, 0, 0.45, 1))}),
    "green_metal": (painted("tole", 10), 3, {"tole": ("hip-tgreenmetal01", (0.5, 0, 1, 1)), "acier": STEEL}),
    "yellow_wall": (plaster, 4, {"mur": ("hip-tyellwall01", None)}),
    "yellow_bricks": (bricks, 3, {"joint": ("hip-tyellwall01", None), "brique": ("hip-tyellwall02", None)}),
    "yellow_metal": (painted("tole", 20), 3, {"tole": ("hip-tyellmetal01", (0.5, 0, 0.85, 1)), "acier": STEEL}),
    "red_metal": (red_metal, 2, {"rouge": ("hip-tredmetal09", (0.3, 0, 1, 1)), "acier": ("hip-tredmetal09", (0.23, 0, 0.32, 1))}),
    "red_panel": (red_panel, 1, {"cadre": ("hip-tredmetal04", (0, 0, 0.12, 1)), "rouge": ("hip-tredmetal04", (0.2, 0.05, 0.9, 0.7))}),
    "carpet": (carpet, 3, {"tapis": ("hip-tred-check01", None)}),
    "step": (step, 1, {"marche": ("hip-tred-step01", None)}),
    "metal_floor": (metal_floor, 4, {"sol": ("hip-tmetfloor01", None)}),
    "floor_grate": (floor_grate, 2, {"profil": ("hip-tmetfloor11", None)}),
    "pillar": (pillar, 2, {"pilier": ("hip-tpillerpaint06", None)}),
    "chrome": (chrome, 3, {"chrome": ("hip-tmetring02", None)}),
    "booth": (booth, 1, {"cuir": ("hip-tbooth01", (0, 0, 1, 0.8)), "bleu": ("hip-tbluelit01", None)}),
    "grey_metal": (grey_metal, 1, {"gris": ("hip-tmetbooth01", None)}),
    "counter": (counter, 1, {"vernis": ("hip-tcounter02", (0, 0.2, 1, 0.85)), "rouge": ("hip-tred-step01", None)}),
    "crate": (crate, 2, {"kaki": ("hip-crate-body", None)}),
    "curtain": (curtain, 1, {"toile": ("hip-curtain", None)}),
    "blue_lamp": (tube_lamp, 1, {"lampe": ("hip-tbluelit01", None)}),
    "red_lamp": (lens, 1, {"feu": ("hip-tredlight01", None)}),
    "amber_lamp": (tube_lamp, 1, {"lampe": ("hip-tamblit01", None)}),
    "cushion": (cushion, 1, {"assise": ("hip-tredstool01", None)}),
}
# ------------------------------------------------------------------ les meubles du QG et des appartements

def steel_plate(v):
    """Le panneau d'acier biseaute (borne, ratelier) : un cadre clair, un creux, quatre vis."""
    t = Tile("gris")
    t.fill(worn(220, 1.7, 1.2, 0.8))
    for i, n in enumerate((3.6, 4.2, 3.4)):
        for k in range(i, N - i):
            for x, y, e in ((k, i, 0.6), (i, k, 0.3), (k, 31 - i, -1.2), (31 - i, k, -1.0)):
                t.set(x, y, n + e + 0.4 * (h(x // 3, y // 3, 221) - 0.5))
    t.rect((3, 3, 29, 29), -1.4, -1.1)
    for x in (5, 25):
        for y in (5, 25):
            t.rivet(x, y)
    scratches(t, 6, 222, 0.8)
    return t


def grille(v):
    """La grille d'aeration : des fentes noires, la levre du dessous eclairee."""
    t = Tile("gris")
    t.fill(worn(230, 2.0, 0.9, 0.6))
    for y in range(1, N, 4):
        for x in range(N):
            if x % 16 in (0, 15):
                continue
            t.set(x, y, 0.0)
            t.set(x, y + 1, 0.4 if x % 16 == 1 else 0.2)
            t.set(x, y + 2, 3.8)
    return t


def hook(v):
    """Le caoutchouc noir des montants."""
    t = Tile("noir")
    for y in range(N):
        for x in range(N):
            d = min(x, y, 31 - x, 31 - y)
            t.set(x, y, (3.6 if x + y < 31 else 2.2) - min(d, 6) * 0.4 + 0.5 * (h(x, y, 240) - 0.5) + (0.5 if y % 4 == 0 and d > 5 else 0))
    return t


def chest(face):
    def make(v):
        """Le coffre d'amenagement : la caisse kaki du bar, cerclee d'acier."""
        t = Tile("kaki")
        t.fill(worn(250, 2.7, 1.1, 0.7))
        for y0, y1 in ((4, 11), (12, 20), (21, 28)) if face != "dessus" else ((4, 16), (16, 28)):
            t.rect((4, y0, 28, y1), 1.0, 1.4)
        for i in range(4):
            for k in range(i, N - i):
                for x, y, e in ((k, i, 0.4), (i, k, 0.2), (k, 31 - i, -1.4), (31 - i, k, -1.0)):
                    t.set(x, y, (3.6, 3.0, 2.6, 0.7)[i] + e + 0.5 * (h(x // 2, y // 2, 251) - 0.5), "gris")
        for x in (1, 28):
            for y in (1, 28):
                t.rivet(x, y, "gris")
        if face == "avant":
            for y in range(11, 21):
                for x in range(11, 21):
                    e = 0.8 if y == 11 or x == 11 else -1.8 if y == 20 or x == 20 else 0
                    t.set(x, y, 3.2 + e, "gris")
            for y in range(14, 18):
                for x in range(13, 19):
                    t.set(x, y, 0.2 if y == 14 or x == 13 else 5 if y == 15 else 4, "gris" if y == 14 or x == 13 else "voyant")
        return t
    return make


def frame(v):
    """Le montant des fenetres : le chrome du bar, moins large de reflet."""
    return mirror(v)


GRIS = ("hip-tmetbooth01", None)
FURNITURE = {
    "haven_vote/ecran_socle_dessus": (steel_plate, {"gris": GRIS}),
    "haven_vote/ecran_tete": (steel_plate, {"gris": GRIS}),
    "haven_ratelier/panneau": (steel_plate, {"gris": GRIS}),
    "haven_vote/ecran_socle_cote": (grille, {"gris": GRIS}),
    "haven_ratelier/rail": (grille, {"gris": GRIS}),
    "haven_ratelier/crochet": (hook, {"noir": ("hip-tmetfloor01", None)}),
    "haven_vote/ecran_pied": (red_panel, None),
    "haven_vote/ecran_pied_avant": (red_panel, None),
    "haven_ratelier/pied": (red_panel, None),
    "haven_vote/ecran_defi": (lens, {"feu": ("hip-tredlight01", None)}),
    "haven_ratelier/voyant": (lens, {"feu": ("hip-tredlight01", None)}),
    "haven_vote/ecran_libre": (lens, {"feu": "bleu"}),
    "haven_furnish_chest_front": (chest("avant"), {"kaki": ("hip-crate-body", None), "gris": GRIS, "voyant": "bleu"}),
    "haven_furnish_chest_side": (chest("cote"), {"kaki": ("hip-crate-body", None), "gris": GRIS}),
    "haven_furnish_chest_top": (chest("dessus"), {"kaki": ("hip-crate-body", None), "gris": GRIS}),
    "haven_window_frame": (frame, {"chrome": ("hip-tmetring02", None)}),
}
BLUE = [[14, 40, 78], [26, 74, 128], [44, 116, 178], [74, 164, 222], [126, 212, 250], [206, 244, 255]]


def furniture(ranges):
    """Les meubles : memes matieres, memes gammes que les blocs."""
    out = {}
    for path, (draw, mats) in FURNITURE.items():
        if mats is None:
            r = {m: widen(t, WIDEN["red_panel"]) for m, t in ranges["red_panel"].items()}
        else:
            r = {m: BLUE if src == "bleu" else widen(ranges["_meubles"][src[0]], 1.4 if src[0] in ("hip-crate-body", "hip-tmetfloor01") else 1.1)
                 for m, src in mats.items()}
            if "noir" in r:
                r["noir"] = [[int(v * 0.52) for v in c] for c in r["noir"]]
        im = draw(0).image(r)
        if path.endswith("pied_avant"):
            # le blason du Hip Hog reste celui du jeu
            old = Image.open(avant(path)).convert("RGBA")
            im.paste(old.crop((8, 0, 24, 16)), (8, 0))
        out[path] = im
    return out


def gate():
    """La porte precurseur des tours : les images du jeu, ramenees a une grille de pixels et a douze tons."""
    out = {}
    for name, size in (("bord", (64, 32)), ("plaque", (64, 64)), ("voile", (32, 32)), ("metal", (64, 64)), ("pilier", (32, 64)), ("lumiere", (32, 32))):
        old = Image.open(avant("haven_porte/" + name)).convert("RGBA")
        small = old.resize(size, Image.BOX)
        rgb = ImageEnhance.Contrast(small.convert("RGB").filter(ImageFilter.UnsharpMask(1, 90 if name != "pilier" else 20, 0))).enhance(1.15 if name != "pilier" else 1.0)
        rgb = rgb.quantize(12, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).convert("RGB")
        a = small.getchannel("A").point(lambda v: 255 if v > 250 else round(v / 24) * 24)
        out["haven_porte/" + name] = Image.merge("RGBA", (*rgb.split(), a))
    return out


def avant(path):
    """La texture d'avant ce chantier, gardee pour comparer."""
    old = os.path.join(ROOT, "build", "apercus", "haven_avant", path.replace("/", "_") + ".png")
    if not os.path.exists(old):
        os.makedirs(os.path.dirname(old), exist_ok=True)
        Image.open(os.path.join(BLOCK_DIR, path + ".png")).save(old)
    return old


# la gamme du jeu est parfois si courte que le dessin s'y perd : on l'ecarte autour de sa moyenne
WIDEN = {"yellow_wall": 1.5, "metal_floor": 1.5, "carpet": 1.5, "roof": 1.0, "green_metal": 1.45, "yellow_metal": 1.15,
         "counter": 1.5, "crate": 1.5, "yellow_bricks": 1.25, "step": 1.15, "curtain": 1.25, "cushion": 1.1, "pillar": 1.0,
         "floor_grate": 1.1, "grey_metal": 1.1, "red_panel": 1.25, "red_metal": 1.15}


def widen(r, k):
    mean = [sum(c[i] for c in r) / 6 for i in range(3)]
    lum = [sum(c) / 3 for c in r]
    mid = sum(lum) / 6
    # la lumiere s'ecarte, la teinte reste
    return [[max(0, min(255, round(c[i] * (max(4, mid + (l - mid) * k) / max(1, l))))) for i in range(3)] for c, l in zip(r, lum)]


def ranges_of():
    """Les gammes, relevees sur le jeu si ses fichiers sont la, sinon relues."""
    try:
        import jak_bar
        images = next(x for x in jak_bar.load_bar() if isinstance(x, dict) and "hip-tmetfloor01" in x)
    except (SystemExit, OSError, StopIteration):
        with open(RANGES, encoding="utf-8") as f:
            return json.load(f), None
    out = {b: {m: tones(images[src], zone) for m, (src, zone) in mats.items()} for b, (_, _, mats) in CATALOG.items()}
    out["_meubles"] = {src[0]: tones(images[src[0]]) for _, mats in FURNITURE.values() for src in (mats or {}).values() if src != "bleu"}
    os.makedirs(os.path.dirname(RANGES), exist_ok=True)
    with open(RANGES, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f)
    return out, images


def write_json(path, data):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def install(name, images):
    base = "hiphog_" + name
    for i, im in enumerate(images):
        im.save(os.path.join(BLOCK_DIR, base + ("_%d" % i if i else "") + ".png"))
    if name == "crate":
        os.replace(os.path.join(BLOCK_DIR, base + "_1.png"), os.path.join(BLOCK_DIR, base + "_top.png"))
        write_json(os.path.join(ASSETS, "models", "block", base + ".json"),
                   {"parent": "minecraft:block/cube_column",
                    "textures": {"side": "emeraldweapons:block/" + base, "end": "emeraldweapons:block/" + base + "_top"}})
        return
    if len(images) == 1:
        return
    for i in range(1, len(images)):
        write_json(os.path.join(ASSETS, "models", "block", "%s_%d.json" % (base, i)),
                   {"parent": "minecraft:block/cube_all", "textures": {"all": "emeraldweapons:block/%s_%d" % (base, i)}})
    write_json(os.path.join(ASSETS, "blockstates", base + ".json"), {"variants": {"": [
        {"model": "emeraldweapons:block/" + base + ("_%d" % i if i else "")} for i in range(len(images))]}})


def main(write=False):
    ranges, source = ranges_of()
    made = {}
    for name, (draw, count, _) in CATALOG.items():
        r = {m: widen(t, WIDEN.get(name, 1.0)) for m, t in ranges[name].items()}
        made[name] = [draw(v).image(r) for v in range(count)]
    # la planche : le jeu, avant, apres (2 x 2 blocs, comme pose)
    c, cols = 256, 4
    rows = (len(made) + cols - 1) // cols
    board = Image.new("RGB", (cols * (c * 3 + 24), rows * (c + 22)), (28, 28, 32))
    d = ImageDraw.Draw(board)
    for i, (name, ims) in enumerate(made.items()):
        x, y = i % cols * (c * 3 + 24), i // cols * (c + 22) + 18
        d.text((x + 2, y - 14), name + "   jeu | avant | apres", fill=(255, 230, 120))
        src = next(iter(CATALOG[name][2].values()))[0]
        if name == "yellow_bricks":
            src = "hip-tyellwall02"
        if name == "red_panel":
            src = "hip-tredmetal04"
        if source:
            board.paste(source[src].convert("RGB").resize((c, c), Image.NEAREST), (x, y))
        old = os.path.join(ROOT, "build", "apercus", "haven_avant", "hiphog_%s.png" % name)
        if not os.path.exists(old):
            os.makedirs(os.path.dirname(old), exist_ok=True)
            Image.open(os.path.join(BLOCK_DIR, "hiphog_%s.png" % name)).save(old)
        for k in range(4):
            at = (k % 2 * c // 2, k // 2 * c // 2)
            board.paste(Image.open(old).convert("RGB").resize((c // 2, c // 2), 0), (x + c + 4 + at[0], y + at[1]))
            board.paste(ims[(k * 3) % len(ims)].convert("RGB").resize((c // 2, c // 2), 0), (x + 2 * c + 8 + at[0], y + at[1]))
    board.save(BOARD)
    print("planche :", BOARD)
    pieces = {**furniture(ranges), **gate()}
    plate = Image.new("RGB", (8 * 300, (len(pieces) + 7) // 8 * 172), (28, 28, 32))
    d = ImageDraw.Draw(plate)
    for i, (path, im) in enumerate(pieces.items()):
        x, y = i % 8 * 300, i // 8 * 172 + 18
        d.text((x, y - 14), path.split("/")[-1], fill=(255, 230, 120))
        plate.paste(Image.open(avant(path)).convert("RGB").resize((144, 144), 0), (x, y))
        plate.paste(im.convert("RGB").resize((144, 144), 0), (x + 148, y))
    plate.save(BOARD.replace(".png", "_meubles.png"))
    if write or "--install" in sys.argv:
        for path, im in pieces.items():
            im.save(os.path.join(BLOCK_DIR, path + ".png"))
        for name, ims in made.items():
            install(name, ims)
        print(sum(len(v) for v in made.values()), "textures ecrites")


if __name__ == "__main__":
    main()
