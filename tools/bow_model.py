#!/usr/bin/env python3
"""
L'arc d'Arcencium, REFAIT (24 dec. 2026, cahier §122). Remplace tools/bow_designer.py.

« Petit [...] compare aux autres armes, il est beaucoup moins bien fait. » C'etait une branche de bois semee de
points. Il prend la matiere des trois autres : l'emeraude taillee de l'epee pour ses deux lames, l'or ouvrage
du glaive pour la poignee et les pointes, la gemme du sceptre. 48 pixels au lieu de 32, affiches plus grands :
le grain reste celui des autres armes, c'est l'arc qui grandit.

Bande, il plie pour de vrai (les pointes se rapprochent) et ses cinq gemmes s'allument une a une, de la couleur
de leur cran : rouge, orange, bleu, rose, vert.

    python tools/bow_model.py [apercu.png]
"""
import colorsys
import json
import math
import os
import sys

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    "src/main/resources/assets/emeraldweapons")
W, N = 48, 12
INK = (0x05, 0x14, 0x10)
JADE = [(0x07, 0x2B, 0x1C), (0x0C, 0x4A, 0x2E), (0x1A, 0x7D, 0x4B), (0x34, 0xB4, 0x74), (0x78, 0xE8, 0xAC), (0xE6, 0xFF, 0xF2)]
GOLD = [(0x6B, 0x45, 0x10), (0xA8, 0x74, 0x1C), (0xD9, 0xA0, 0x2E), (0xF6, 0xCF, 0x60), (0xFF, 0xF0, 0xB4)]
GRIP = [(0x1C, 0x14, 0x12), (0x33, 0x24, 0x1C), (0x4E, 0x38, 0x28)]
CRAN = [(0xFF, 0x4A, 0x4A), (0xFF, 0x9A, 0x30), (0x55, 0xB8, 0xFF), (0xFF, 0x74, 0xC8), (0x6C, 0xFF, 0xA6)]
R2 = math.sqrt(2)


def curve(pull):
    """La demi-lame, de la poignee a la pointe : u le long de la corde, v vers l'avant de l'arc."""
    pts = [(0, 9.4), (4, 9.8), (8, 10.9), (13, 10.6), (17.5, 7.9), (21.3, 3.8), (24.0, 0.0), (25.8, -2.8), (27.0, -3.8)]
    out = []
    for u, v in pts:
        k = max(0.0, (u - 6) / 21)
        out.append((u - 3.0 * pull * k * k, v - 3.6 * pull * k ** 1.6))
    fine = []                                               # Catmull-Rom : une courbe, pas une ligne brisee
    p = [out[0]] + out + [out[-1]]
    for i in range(1, len(p) - 2):
        for s in range(14):
            t = s / 14
            fine.append(tuple(0.5 * (2 * p[i][a] + (p[i + 1][a] - p[i - 1][a]) * t
                                     + (2 * p[i - 1][a] - 5 * p[i][a] + 4 * p[i + 1][a] - p[i + 2][a]) * t * t
                                     + (3 * p[i][a] - p[i - 1][a] - 3 * p[i + 1][a] + p[i + 2][a]) * t ** 3) for a in (0, 1)))
    return fine + [out[-1]]


def nearest(path, u, v):
    """(longueur parcourue, ecart signe : + vers l'avant)."""
    best, run = None, 0.0
    for (ax, ay), (bx, by) in zip(path, path[1:]):
        dx, dy = bx - ax, by - ay
        n = math.hypot(dx, dy)
        if n < 1e-6:
            continue
        t = max(0.0, min(1.0, ((u - ax) * dx + (v - ay) * dy) / (n * n)))
        px, py = u - ax - t * dx, v - ay - t * dy
        d = math.hypot(px, py)
        if best is None or d < abs(best[1]) - 1e-9:
            best = (run + t * n, d if dx * py - dy * px > 0 else -d)
        run += n
    return best


def blade(s):
    """Demi-largeur de la lame : etroite au collier, pleine au tiers, effilee a la pointe."""
    k = (s - 6.0) / 28.0
    return 1.7 + 2.5 * math.sin(math.pi * min(1, max(0, k) ** 0.62)) ** 0.9


def rainbow(h, light=0.0):
    return tuple(int(c * 255) for c in colorsys.hsv_to_rgb(h % 1.0, 0.72 - 0.6 * light, 1.0))


def gem(c, k, f, stage, tone):
    """Une gemme : eteinte, allumee a la couleur de son cran, ou au repos, prise dans l'arc-en-ciel."""
    if stage is None:
        base = rainbow(f / N + k * 0.16)
    elif k < stage:
        base = CRAN[k]
    else:
        return ((0x22, 0x2C, 0x34), (0x36, 0x44, 0x4E), (0x18, 0x20, 0x28))[tone]
    if tone == 1:
        return tuple(int(b + (255 - b) * 0.7) for b in base)
    return base if tone == 0 else tuple(int(b * 0.62) for b in base)


def draw(stage, f):
    """stage None : au repos ; sinon le nombre de gemmes allumees, de 1 a 5."""
    pull = 0.0 if stage is None else 0.30 + 0.175 * (stage - 1)
    path = curve(pull)
    px = {}
    total = nearest(path, 40, -12)[0]

    def uv(x, y):
        a, b = x - (W - 1) / 2, y - (W - 1) / 2
        return (a - b) / R2, (-a - b) / R2

    shine = (f / N * 1.6) * total                            # un reflet qui file du collier a la pointe
    for y in range(W):
        for x in range(W):
            u, v = uv(x, y)
            upper = u >= 0
            s, d = nearest(path, abs(u), v)
            if s < 5.2:                                      # la poignee : du cuir, serre de fils
                if abs(d) <= 1.9:
                    px[x, y] = GRIP[2 if d > 0.7 else 0 if d < -0.9 else 1] if int(s * 0.9 + 0.5) % 2 else GRIP[0]
                continue
            if s < 8.4:                                      # le collier d'or, evase vers l'avant
                wide = 2.7 + (1.9 if d > 0 else 0.7) * (1 - abs(s - 6.8) / 1.7)
                if abs(d) <= wide:
                    px[x, y] = GOLD[4 if d > wide - 1.2 else 3 if d > 0.6 else 2 if d > -1.4 else 1]
                continue
            if s > total - 4.6:                              # la pointe d'or, ou s'accroche la corde
                if abs(d) <= 1.55:
                    px[x, y] = GOLD[4 if d > 0.5 else 2 if d > -0.6 else 1]
                continue
            w = blade(s)
            # deux barbes sur le tranchant, tournees vers la pointe
            barb = max((2.7 * (1 - (c - s) / 4.2) if 0 <= c - s < 4.2 else 0) for c in (16.0, 22.5))
            if -w * 0.80 <= d <= w * 0.86 + barb:
                t = d / w
                if d > w * 0.86 + barb - 0.95:
                    c = JADE[5 if upper or int(s) % 5 else 4]
                elif t > 0.30:
                    c = JADE[4 if (s + d) % 6 < 3.6 else 3]
                elif t > -0.06:
                    c = JADE[1] if int(s) % 9 else JADE[0]   # la gorge, sombre comme celle de l'epee
                elif t > -0.42:
                    c = JADE[3 if (s - d) % 7 < 3 else 2]
                else:
                    c = JADE[2]
                if abs(s - shine) < 1.3 and t > -0.1:
                    c = JADE[5]
                px[x, y] = c

    def disc(u0, v0, r, k):
        for y in range(W):
            for x in range(W):
                u, v = uv(x, y)
                # en repere image la gemme est un carre droit : meme taille que le grain du reste
                a, b = u - u0, v - v0
                m = max(abs(a + b), abs(a - b)) / R2
                if m <= r + 1.05:
                    px[x, y] = GOLD[3 if (a - b) < 0.4 else 1]
                if m <= r:
                    px[x, y] = gem(None, k, f, stage, 1 if (b - a * 0.6) > r * 0.45 else 2 if (b - a * 0.6) < -r * 0.6 else 0)

    def on(s0):
        run = 0.0
        for (ax, ay), (bx, by) in zip(path, path[1:]):
            n = math.hypot(bx - ax, by - ay)
            if run + n >= s0:
                t = (s0 - run) / max(n, 1e-6)
                return ax + t * (bx - ax), ay + t * (by - ay)
            run += n
        return path[-1]

    u1, v1 = on(6.8)
    u2, v2 = on(20.5)
    disc(-u2, v2, 0.75, 0), disc(-u1, v1 + 0.3, 1.1, 1), disc(u1, v1 + 0.3, 1.1, 3), disc(u2, v2, 0.75, 4)
    disc(0, path[0][1] + 2.4, 1.6, 2)

    ink = {}                                                # le contour sombre, comme toute la famille
    for (x, y) in list(px):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = (x + dx, y + dy)
            if q not in px and 0 <= q[0] < W and 0 <= q[1] < W:
                ink[q] = INK
    px.update(ink)

    tu, tv = path[-9]                                       # la corde : de pointe en pointe, ou tiree
    nock = (0.0, tv - (0 if stage is None else 6.0 + 2.6 * stage))

    def line(a, b, colour, over=True):
        n = int(max(abs(b[0] - a[0]), abs(b[1] - a[1])) * 3) + 1
        for i in range(n + 1):
            t = i / n
            u, v = a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])
            x, y = round((u - v) / R2 + (W - 1) / 2), round((-u - v) / R2 + (W - 1) / 2)
            if 0 <= x < W and 0 <= y < W and (over or (x, y) not in px):
                px[x, y] = colour(t)

    for side in (-1, 1):
        if stage is None:
            line((side * tu, tv), nock, lambda t: rainbow(0.5 + side * (1 - t) * 0.42 - f / N, 0.35), False)
        else:
            c = CRAN[stage - 1]
            line((side * tu, tv), nock, lambda t: tuple(int(b + (255 - b) * (0.25 + 0.55 * max(0, 1 - abs((t + f / N) % 1 - 0.5) * 5)))
                                                        for b in c), False)
    if stage is not None:                                   # la fleche : hampe d'or, fer de lumiere
        c = CRAN[stage - 1]
        pale = tuple(int(b + (255 - b) * 0.65) for b in c)
        tip = path[0][1] + 9.5
        line(nock, (0, tip), lambda t: GOLD[3 if int(t * 26) % 3 else 1], False)
        for k in range(5):
            h = 1.9 * (1 - k / 5) if k else 2.1
            line((-h, tip - 3 + k), (h, tip - 3 + k), lambda t: pale if 0.3 < t < 0.7 else c)
        for k in range(9):                                  # l'empenne : deux ailerons pleins, plus pales au bord
            for side in (-1, 1):
                line((side * 2.1, nock[1] + k * 0.5 + 0.6), (side * 0.8, nock[1] + k * 0.5 + 1.6),
                     lambda t: pale if t < 0.35 else c)
    im = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    for (x, y), c in px.items():
        im.putpixel((x, y), tuple(c) + (255,))
    return im


def main():
    views = [("arcencium_bow", None)] + [("arcencium_bow_pulling_%d" % i, i + 1) for i in range(5)]
    first = []
    for name, stage in views:
        frames = [draw(stage, f) for f in range(N)]
        sheet = Image.new("RGBA", (W, W * N))
        for i, im in enumerate(frames):
            sheet.paste(im, (0, i * W))
        path = os.path.join(ROOT, "textures/item", name + ".png")
        sheet.save(path)
        with open(path + ".mcmeta", "w", newline="\n") as fh:
            json.dump({"animation": {"frametime": 3, "interpolate": True, "width": W, "height": W}}, fh)
            fh.write("\n")
        first.append(frames[3])
    path = os.path.join(ROOT, "models/item/arcencium_bow.json")
    with open(path, encoding="utf-8") as fh:
        model = json.load(fh)
    # plus grand que l'arc du jeu (0,9 et 0,68) : 48 pixels au lieu de 16 x 2, au meme grain que l'epee
    model["display"] = {
        "thirdperson_righthand": {"rotation": [-80, 260, -40], "translation": [-1, -2, 2.5], "scale": [1.4, 1.4, 1.4]},
        "thirdperson_lefthand": {"rotation": [-80, -280, 40], "translation": [-1, -2, 2.5], "scale": [1.4, 1.4, 1.4]},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.82, 0.82, 0.82]},
        "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.82, 0.82, 0.82]}}
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(model, fh, indent=2)
        fh.write("\n")
    if len(sys.argv) > 1:
        out = Image.new("RGBA", (W * 10 * 3, W * 10 * 2), (90, 94, 104, 255))
        for i, im in enumerate(first):
            out.alpha_composite(im.resize((W * 10, W * 10), 0), (i % 3 * W * 10, i // 3 * W * 10))
        out.save(sys.argv[1])


if __name__ == "__main__":
    main()
