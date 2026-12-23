#!/usr/bin/env python3
"""
Le reste des blocs, refaits d'un coup (23 dec.) : bloc et minerai d'Arcencium, gangue polie,
pierre veinee, briques corrompues, forge, autel, etabli de sertissage, sceau de tombeau.
L'herbe et les plantes sont dans tools/plants_texture.py.

Les regles du joueur : des carres et des rectangles, jamais d'eclairs ni de cercles ; la
couleur au fond des creux ; plusieurs variantes la ou le bloc se repete.

LE MOTEUR : un motif est une carte (u, v) -> (hauteur, matiere, lueur) sur une grille de
cases de deux pixels. Les aretes claires, les bords sombres et les ombres s'en deduisent.

Usage :
    python tools/world_textures.py              # apercus seulement (tools/preview/blocks)
    python tools/world_textures.py --install    # ecrit les textures dans le mod
"""

import colorsys
import math
import os
import random
import sys

from PIL import Image

import bricks_texture
from bricks_texture import clamp, shade
from planks_texture import BLOCK_DIR, FRAMETIME, N, NFRAMES, PV_DIR, h, wood
from planks_texture import shade as plank_shade

G = N // 2
RAMPS = {
    "arc": (bricks_texture.LOW, bricks_texture.MID, bricks_texture.HIGH),
    "iron": ((17, 19, 23), (58, 63, 71), (134, 142, 150)),
    "gangue": ((60, 53, 44), (124, 112, 95), (172, 157, 136)),
    "veined": ((40, 34, 28), (92, 81, 67), (142, 127, 107)),
    "deep": ((22, 22, 26), (66, 66, 72), (118, 118, 126)),
    "corrupt": ((13, 8, 22), (47, 30, 72), (106, 76, 146)),
    "altar": ((20, 13, 38), (62, 45, 104), (142, 118, 200)),
    "gold": ((74, 45, 14), (170, 120, 36), (244, 210, 112)),
    "wood": ((34, 21, 15), (92, 62, 42), (150, 110, 77)),
}


def pnoise(x, y, seed, cx, cy):
    """Bruit lisse, periodique dans les deux sens (cx et cy mailles par bloc)."""
    x, y = x / N * cx, y / N * cy
    x0, y0 = math.floor(x), math.floor(y)
    tx, ty = x - x0, y - y0
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    a = h(x0 % cx, y0 % cy, seed) * (1 - tx) + h((x0 + 1) % cx, y0 % cy, seed) * tx
    b = h(x0 % cx, (y0 + 1) % cy, seed) * (1 - tx) + h((x0 + 1) % cx, (y0 + 1) % cy, seed) * tx
    return a * (1 - ty) + b * ty


def deep_inside(x, y):
    """0 au bord du bloc (le commun a toutes les variantes), 1 au milieu."""
    t = clamp((min(x, y, N - 1 - x, N - 1 - y) - 1) / 11.0)
    return t * t * (3 - 2 * t)


def grain(x, y, seed):
    s = 0.22 * (pnoise(x, y, seed, 5, 8) - 0.5) + 0.16 * (pnoise(x, y, seed + 1, 24, 28) - 0.5)
    s += 0.14 * (pnoise(x, y, seed + 2, 12, 16) - 0.5) + 0.07 * (h(x % N, y % N, seed + 3) - 0.5)
    pit, below = pnoise(x, y, seed + 4, 20, 36), pnoise(x, y - 1, seed + 4, 20, 36)
    return s - 0.12 if pit > 0.87 else s + 0.07 if below > 0.87 else s


def half(u):
    return u - G // 2 if u >= G // 2 else G // 2 - 1 - u


def edge(u, v):
    return min(u, v, G - 1 - u, G - 1 - v)


# ------------------------------------------------------------------ les lueurs

def hsv(hu, s, v):
    return tuple(c * 255 for c in colorsys.hsv_to_rgb(hu % 1.0, s, v))


def wave(x, y, t, seed, turns=1):
    """Une houle lente, 0..1, qui boucle avec l'animation."""
    p = pnoise(x, y, seed, 4, 4)
    return 0.5 + 0.5 * math.sin(2 * math.pi * (p * 2 + turns * t))


def rain(x, y, t):
    return hsv((x + y) / N + t, 0.58, 0.88), 0.45 + 0.40 * wave(x, y, t, 31)


def faint(x, y, t):
    return hsv((x + y) / N + t, 0.50, 0.78), 0.20 + 0.45 * wave(x, y, t, 32)


def ember(x, y, t):
    k = clamp(0.62 * wave(x, y, t, 33) + 0.55 * pnoise(x, y, 34, 14, 14))
    col = (150 + 105 * k, 38 + 160 * k * k, 10 + 90 * k ** 4)
    return col, 0.94


def violet(x, y, t):
    return hsv(0.745 + 0.03 * wave(x, y, t, 35), 0.50, 0.95), 0.45 + 0.42 * wave(x, y, t, 36)


def core(x, y, t):
    k = clamp(1.05 - max(abs(x - 31.5), abs(y - 31.5)) / 13.0 + 0.25 * wave(x, y, t, 37))
    return (150 + 100 * k, 116 + 126 * k, 236 + 19 * k), 0.92


def asleep(x, y, t):
    return (96, 78, 150), 0.42


def awake(x, y, t):
    return hsv((x + y) / N + t, 0.60, 0.97), 0.90


def gem(hu):
    def at(x, y, t):
        lit = (x // 2 + y // 2) % 2
        return hsv(hu + 0.05 * math.sin(2 * math.pi * t), 0.52 - 0.12 * lit, 0.86 + 0.12 * lit), 0.92
    return at


# ------------------------------------------------------------------ le moteur

def render(fn, ramp, seed, grit=0.8, background=None, z_step=0.09, base=0.22, bevel=1.0):
    """fn(u, v) -> (hauteur, matiere ou None, lueur ou None). Rend les huit images."""
    def at(x, y):
        return fn((x % N) // 2, (y % N) // 2)

    still = {}
    for y in range(N):
        for x in range(N):
            z, mat, glow = at(x, y)
            w = deep_inside(x, y)
            g = grain(x, y, 500) * (1 - w) + grain(x, y, 520 + seed * 17) * w
            s = base + z_step * z + g * grit * (0.45 if z == 0 else 1.0)
            worn = 0.65 + 0.7 * pnoise(x, y, 540 + seed, 14, 14)
            up, left, down, right = at(x, y - 1)[0], at(x - 1, y)[0], at(x, y + 1)[0], at(x + 1, y)[0]
            rel = 0.0
            if z:
                if up < z:
                    rel += 0.22 * worn
                elif left < z:
                    rel += 0.14 * worn
                if down < z:
                    rel -= 0.21
                elif right < z:
                    rel -= 0.16
            else:
                rel -= 0.12
            if up > z or left > z:
                rel -= 0.08
            rel *= bevel
            if mat == "rainbow":
                still[x, y] = (("rainbow", s + rel), glow)
            elif mat is None and background:
                b = background[x, y]
                f = 1.0 + 1.5 * rel
                still[x, y] = (tuple(max(0, min(255, c * f)) for c in b[:3]), glow)
            else:
                still[x, y] = (shade(s + rel, RAMPS[mat or ramp]), glow)
    res = []
    for fr in range(NFRAMES):
        im = Image.new("RGBA", (N, N))
        px = im.load()
        t = fr / NFRAMES
        for (x, y), (c, glow) in still.items():
            if c[0] == "rainbow":
                v = clamp(c[1])
                # un metal : pale et presque blanc sur l'arete, profond dans l'ombre
                c = hsv((x + y) / N + t + 0.02 * pnoise(x, y, 41, 6, 6),
                        0.80 - 0.50 * v, 0.24 + 0.84 * v if v < 0.9 else 1.0)
            if glow:
                col, k = glow(x, y, t)
                c = tuple(c[i] + (col[i] - c[i]) * k for i in range(3))
            px[x, y] = tuple(max(0, min(255, int(round(v)))) for v in c) + (255,)
        res.append(im)
    return res


# ------------------------------------------------------------------ les motifs

def block(u, v):
    """Le bloc d'Arcencium : huit lingots ranges dans un cadre de metal sombre."""
    d = edge(u, v)
    if d < 3:
        return (3 if d else 2), "arc", None
    if d == 3:
        return 0, "arc", None
    a, b = (u - 4) % 12, (v - 4) % 6
    m = min(a, 11 - a, b, 5 - b)
    if a == 11 or b == 5:
        return 0, "arc", None
    m = min(a, 10 - a, b, 4 - b)
    return (4 if m else 2), "rainbow", None


CRYSTALS = [
    [(5, 5, 4, 4), (9, 7, 3, 3), (6, 9, 2, 2), (20, 4, 3, 3), (22, 7, 4, 3), (12, 16, 4, 4), (16, 18, 3, 4),
     (10, 19, 2, 2), (23, 21, 4, 4), (21, 24, 2, 2), (5, 24, 3, 3)],
    [(14, 4, 4, 3), (18, 5, 3, 4), (4, 12, 3, 4), (7, 14, 3, 3), (22, 13, 4, 4), (20, 16, 2, 3), (12, 21, 3, 3),
     (15, 22, 4, 4), (25, 24, 2, 2)],
    [(7, 4, 3, 3), (4, 7, 3, 3), (22, 6, 4, 4), (19, 9, 3, 2), (14, 13, 3, 3), (6, 18, 4, 4), (10, 20, 3, 3),
     (8, 22, 2, 2), (20, 21, 4, 3), (23, 24, 3, 3)],
    [(10, 6, 4, 4), (14, 5, 2, 3), (24, 4, 3, 3), (4, 15, 3, 3), (17, 15, 4, 4), (21, 17, 3, 3), (15, 19, 2, 2),
     (7, 24, 4, 3), (11, 23, 2, 2), (24, 24, 3, 3)],
]


def ore(var):
    """Des cristaux carres au fond de poches taillees dans la roche."""
    cells = {}
    for a, b, w, hh in CRYSTALS[var]:
        for i in range(-1, w + 1):
            for j in range(-1, hh + 1):
                cells.setdefault((a + i, b + j), (0, "deep", None))
    for a, b, w, hh in CRYSTALS[var]:
        for i in range(w):
            for j in range(hh):
                rim = i in (0, w - 1) or j in (0, hh - 1)
                cells[a + i, b + j] = (2 if rim and min(w, hh) > 2 else 4, "rainbow", None)
    return lambda u, v: cells.get((u, v), (2, "deep", None))


def polished(u, v):
    d = edge(u, v)
    return (1 if d == 0 else 3), "gangue", None


def veined(var):
    """Une roche en couches : deux lits presque droits, a une marche pres, qui filent d'un
    bloc a l'autre (memes hauteurs aux bords). Des traits courts et tortilles ont ete essayes :
    trop proches des eclairs rejetes."""
    rnd = random.Random(300 + var)
    path = {}
    for home, amp in ((8, 1), (22, 2)):
        a, b = sorted(rnd.sample(range(5, 27, 3), 2))
        off = rnd.choice((-1, 1)) * rnd.randint(1, amp)
        for u in range(G):
            v = home + (off if a <= u < b else 0)
            path[u, v] = True
            if u in (a, b):                              # la marche
                for w in range(min(home, home + off), max(home, home + off) + 1):
                    path[u, w] = True
    return lambda u, v: (0, "veined", faint) if (u, v) in path else (3 if 8 < v < 22 else 2, "veined", None)


def forge_side(u, v):
    if v < 4:
        return (4 if v < 3 else 3), "iron", None
    if v == 4:
        return 0, "arc", rain
    if v > 27:
        return 3, "iron", None
    if v == 27:
        return 0, "arc", None
    x = half(u)
    if x <= 9 and 8 <= v <= 24:                      # la bouche : un chassis, une grille, la braise
        if x >= 8 or v <= 9 or v >= 23:
            return 4, "iron", None
        if x in (1, 5):
            return 2, "iron", None
        return (0, "arc", ember) if v >= 15 else (0, "arc", None)
    if x in (12, 13) and v in (7, 8, 23, 24):
        return 4, "iron", None                       # les rivets
    return 2, "arc", None


def forge_top(u, v):
    d = edge(u, v)
    if d < 3:
        return (4 if edge(u, v) else 3), "iron", None
    if d == 3:
        return 0, "arc", rain
    if d < 7:
        return 2, "arc", None
    if d == 7:
        return 0, "arc", None
    if d < 10:
        return 4, "iron", None
    return 0, "arc", ember


def altar_side(u, v):
    x = half(u)
    if v < 4:
        return 4, "altar", None
    if v == 4:
        return 0, "altar", violet
    if v > 26:
        return 4, "altar", None
    if v == 26:
        return 0, "altar", None
    if x > 11:
        return 3, "altar", None                      # les pilastres
    if x == 11:
        return 0, "altar", None
    m = max(x, abs(v - 15) if v <= 15 else v - 15)
    if m == 7:
        return 0, "altar", violet
    if m > 7:
        return 1, "altar", None
    if m == 3:
        return 0, "altar", None
    if m < 3:
        return 4, "altar", (violet if m < 2 else None)
    return 3, "altar", None


def altar_top(u, v):
    d = edge(u, v)
    if d < 4:
        return 4, "altar", None
    if d == 4:
        return 0, "altar", violet
    if d < 8:
        return 3, "altar", None
    if d == 8:
        return 0, "altar", None
    if d == 9:
        return 2, "altar", None
    return 0, "altar", core


def bench_side(u, v):
    x = half(u)
    if v < 4:
        return 4, "iron", None
    if v == 4:
        return 0, "arc", rain
    if x > 12:
        return 3, None, None                         # les pieds
    if x == 12 or v == 5:
        return 0, "wood", None
    for top in (7, 18):                              # deux tiroirs, une poignee doree
        j = v - top
        if 0 <= j < 9 and x <= 10:
            if x == 10 or j in (0, 8):
                return 0, "wood", None
            if j in (3, 4) and x <= 2:
                return 4, "gold", None
            return 2, None, None
    return 1, None, None


def bench_top(u, v):
    x, y = half(u), half(v)
    d = edge(u, v)
    if x > 11 and y > 11:
        return (4 if d else 3), "iron", None         # les coins ferres
    m = max(x, y)
    if m in (9, 10):
        return 4, "gold", None
    if m > 10:
        return 2, None, None
    if m == 8:
        return 0, "iron", None
    if 3 <= x <= 6 and 3 <= y <= 6:                  # quatre logements, quatre gemmes
        if x in (3, 6) or y in (3, 6):
            return 0, "iron", None
        k = (1 if u >= G // 2 else 0) + (2 if v >= G // 2 else 0)
        return 2, "iron", GEMS[k]
    return 2, "iron", None


GEMS = [gem(0.98), gem(0.12), gem(0.55), gem(0.38)]


def seal(glow):
    def at(u, v):
        d = edge(u, v)
        if d < 3:
            return 4, "arc", None
        if d == 3:
            return 0, "arc", None
        if d < 8:
            x, y = half(u), half(v)                  # des marques carrees, trois par cote
            if d in (5, 6) and (min(x, y) <= 1 or min(x, y) in (6, 7)):
                return 0, "arc", glow
            return 3, "arc", None
        if d == 8:
            return 0, "arc", glow
        if d < 11:
            return 4, "arc", None
        return 0, "arc", glow
    return at


# ------------------------------------------------------------------ l'ecriture

def corrupted(hu):
    """Violet, avec des passages d'un vert malade."""
    k = 0.5 + 0.5 * math.sin(2 * math.pi * hu)
    return colorsys.hsv_to_rgb(0.80 - 0.05 * k, 0.62, 0.85) if k < 0.80 else colorsys.hsv_to_rgb(0.23, 0.55, 0.66)


def everything():
    """nom -> images (une seule : texture fixe)"""
    out = {}
    names = lambda n, k: n + ("_%d" % k if k else "")
    planks = {k: plank_shade(v) for k, v in wood(0).items()}       # sans leurs traits de couleur
    for k in range(8):
        out[names("corrupted_bricks", k)] = bricks_texture.frames(k, RAMPS["corrupt"], corrupted)
    for k in range(4):
        out[names("arcencium_ore", k)] = render(ore(k), "deep", 20 + k, grit=1.5)
        out[names("polished_gangue", k)] = render(polished, "gangue", 30 + k, grit=0.55, bevel=0.75, base=0.33)[:1]
        out[names("veined_stone", k)] = render(veined(k), "veined", 40 + k, grit=1.45, base=0.29)
    out["arcencium_block"] = render(block, "arc", 1)
    out["arcencium_forge_side"] = render(forge_side, "arc", 2)
    out["arcencium_forge_top"] = render(forge_top, "arc", 3)
    out["specialization_altar_side"] = render(altar_side, "altar", 4)
    out["specialization_altar_top"] = render(altar_top, "altar", 5)
    out["socket_bench_side"] = render(bench_side, "wood", 6, background=planks)
    out["socket_bench_top"] = render(bench_top, "wood", 7, background=planks)
    out["tomb_seal"] = render(seal(asleep), "arc", 8)[:1]
    out["tomb_seal_lit"] = render(seal(awake), "arc", 8)
    return out


def write(textures, install, frametime=FRAMETIME):
    os.makedirs(PV_DIR, exist_ok=True)
    for name, ims in textures.items():
        n = ims[0].width
        sheet = Image.new("RGBA", (n, n * len(ims)))
        for i, im in enumerate(ims):
            sheet.paste(im, (0, i * n))
        sheet.save(os.path.join(PV_DIR, name + ".png"))
        if install:
            sheet.save(os.path.join(BLOCK_DIR, name + ".png"))
            meta = os.path.join(BLOCK_DIR, name + ".png.mcmeta")
            if len(ims) > 1:
                with open(meta, "w", newline="\n") as fh:
                    fh.write('{"animation": {"frametime": %d, "interpolate": true}}\n' % frametime)


def main():
    tex = everything()
    write(tex, "--install" in sys.argv)
    base = [n for n in tex if not (n[-1].isdigit() and n[-2] == "_")]
    out = Image.new("RGB", (4 * 460, ((len(base) + 3) // 4) * 460), (28, 28, 30))
    for i, n in enumerate(base):
        out.paste(tex[n][0].resize((448, 448), Image.NEAREST).convert("RGB"), (i % 4 * 460, i // 4 * 460))
    out.save(os.path.join(PV_DIR, "reste_apres.png"))
    walls = Image.new("RGB", (5 * 390, 390), (28, 28, 30))
    rnd = random.Random(3)
    for i, n in enumerate(("arcencium_ore", "polished_gangue", "veined_stone", "corrupted_bricks", "arcencium_block")):
        pool = [tex[m][0] for m in tex if m == n or (m.startswith(n + "_") and m[-1].isdigit())]
        w = Image.new("RGBA", (N * 4, N * 4))
        for a in range(4):
            for b in range(4):
                w.paste(rnd.choice(pool), (a * N, b * N))
        walls.paste(w.resize((384, 384), Image.NEAREST).convert("RGB"), (i * 390, 0))
    walls.save(os.path.join(PV_DIR, "reste_murs.png"))


if __name__ == "__main__":
    main()
