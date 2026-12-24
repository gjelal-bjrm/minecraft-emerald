#!/usr/bin/env python3
"""
Le bouclier d'Arcencium, REFAIT (24 dec. 2026, cahier §118). Remplace tools/shield_texture.py.

Le premier etait la plaque du bouclier du jeu, plate, couverte de fissures en zigzag ; le joueur l'a
juge « vraiment rate ». Celui-ci est un ECU EN RELIEF de la meme famille que l'epee et le glaive :
monture d'or, champ d'acier vert sombre bombe, et UN SEUL trait d'arc-en-ciel, dans une rainure qui
suit le contour, autour d'une gemme en saillie. La rainure et la gemme eclairent (pleine lumiere).

On peint une carte : pour chaque pixel, sa couleur et sa hauteur. Le modele JSON en est tire (les
pixels voisins de meme hauteur forment une boite), donc le dessin et le relief ne peuvent pas diverger.

    python tools/shield_model.py [apercu.png]
"""
import colorsys
import json
import math
import os
import sys

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "emeraldweapons")
TEXTURE = os.path.join(ASSETS, "textures", "item", "arcencium_shield.png")
MODELS = os.path.join(ASSETS, "models", "item")

W, H = 28, 44               # deux pixels par unite de modele, comme nos lames
FRAME, NFRAMES, FRAMETIME = 64, 16, 3
GROOVE = 1.75               # la hauteur de la rainure d'arc-en-ciel
CX = (W - 1) / 2.0
GEM = (CX, 17.5)

OUTLINE = (44, 28, 14)
GOLD = [(74, 46, 16), (128, 84, 26), (186, 132, 42), (232, 184, 74), (255, 228, 140)]
STEEL = [(10, 20, 24), (15, 30, 34), (21, 42, 46), (29, 57, 60), (40, 76, 77)]
LEATHER = [(38, 24, 16), (58, 38, 24), (80, 54, 34)]


def inside(x, y):
    """La silhouette : une couronne a trois pointes, des flancs droits, une pointe franche."""
    if not (0 <= x < W and 0 <= y < H):
        return False
    d = abs(x - CX)
    top = 0 if d < 1 else 1 if d < 2 else 2 if d < 4 else 3 if d < 9 else 2 if d < 11 else 1 if d < 13 else 0
    if y < top:
        return False
    half = 14.0
    if y < 7:
        half = 14.0 - (1.0 if 4 <= y else 0.0)
    elif y < 24:
        half = 13.0
    else:
        half = 13.0 * (1.0 - ((y - 23.0) / 20.8) ** 1.9)
    return d < max(half, 1.0 if y < H else 0)


def paint():
    """Rend front[(x, y)] = (couleur ou ('arc', teinte, valeur), hauteur)."""
    cells = {(x, y) for x in range(W) for y in range(H) if inside(x, y)}
    dist = {}
    ring = {c for c in cells if any((c[0] + a, c[1] + b) not in cells for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))}
    left, n = set(cells), 0
    while left:
        for c in ring:
            dist[c] = n
        left -= ring
        ring = {c for c in left if any((c[0] + a, c[1] + b) not in left for a in (-1, 0, 1) for b in (-1, 0, 1))}
        n += 1
    out = {}
    for (x, y), d in dist.items():
        dx = x - CX
        light = (-dx / 14.0) * 0.5 + (1 - y / 22.0) * 0.5            # le jour vient d'en haut a gauche
        if d == 0:
            out[x, y] = (OUTLINE, 2.5)
        elif d == 1:
            out[x, y] = (GOLD[4 if light > 0.45 else 3 if light > -0.1 else 2], 3.0)
        elif d == 2:
            out[x, y] = (GOLD[2 if light > 0.0 else 1], 3.0)
        elif d == 3:
            out[x, y] = (STEEL[0], 2.0)
        elif d == 4:
            hue = (math.atan2(y - GEM[1] - 3, dx) / (2 * math.pi)) % 1.0
            out[x, y] = (("arc", hue, 1.0), GROOVE)
        elif d == 5:
            out[x, y] = (STEEL[0], 2.0)
        else:
            # le champ : deux pans de part et d'autre d'une arete, le gauche au jour
            tone = 3 if dx < 0 else 1
            if abs(dx) < 1:
                tone = 4 if dx < 0 else 2
            elif y > 28:
                tone -= 1
            out[x, y] = (STEEL[max(0, tone)], 3.0 if abs(dx) < 1 else 2.75 if abs(dx) < 4 else 2.5)
    # les quatre griffes d'or, droites, de la gemme au cadre
    for (x, y), d in dist.items():
        dx, dy = x - CX, y - GEM[1]
        if d >= 3 and (abs(dx) < 1 and abs(dy) > 7 or abs(dy) < 1 and abs(dx) > 5):
            # la rainure passe dessous : on la laisse libre
            if d == 4:
                continue
            out[x, y] = (GOLD[3 if dx < 0 and abs(dx) < 1 or dy < 0 and abs(dy) < 1 else 1], 3.5)
    # la gemme et son chaton : un losange taille
    for (x, y) in dist:
        dx, dy = x - CX, y - GEM[1]
        r = abs(dx) / 5.6 + abs(dy) / 7.6
        if r <= 0.40:
            out[x, y] = (("arc", 0.52 + 0.10 * (dy / 7.0), 1.25 if dx < 0 and dy < 0 else 1.1), 5.0)
        elif r <= 0.78:
            hue = (math.atan2(dy, dx) / (2 * math.pi)) % 1.0
            out[x, y] = (("arc", hue, 1.0 if dx + dy < 0 else 0.72), 4.5)
        elif r <= 1.02:
            out[x, y] = (GOLD[4 if dx + dy < -2 else 3 if dx + dy < 2 else 1], 4.0)
        elif r <= 1.24:
            out[x, y] = (OUTLINE, 3.5)
    return out, dist


def rainbow(spec, t):
    _, hue, value = spec
    s = 0.80 if value <= 1.0 else 0.45
    r, g, b = colorsys.hsv_to_rgb((hue + t) % 1.0, s, min(1.0, value))
    return int(r * 255), int(g * 255), int(b * 255)


BACK_AT = (28, 0)
HANDLE = {"side": (0, 48, 12, 60), "face": (12, 48, 16, 60), "cap": (16, 48, 20, 60)}


def frames(front, dist):
    base = Image.new("RGBA", (FRAME, FRAME), (0, 0, 0, 0))
    px = base.load()
    # LE DOS : c'est lui que le porteur voit toute la journee, a la premiere personne. Meme cadre d'or,
    # meme trait d'arc-en-ciel, acier sombre, et deux sangles de cuir cloutees
    for (x, y), d in dist.items():
        if d <= 3:
            c = (GOLD[0], GOLD[3], GOLD[1], STEEL[0])[d]
        elif y in (11, 12, 13, 14, 26, 27, 28, 29):
            c = LEATHER[0 if y in (11, 14, 26, 29) else 2]
            if y in (12, 27) and x % 6 == 3:
                c = GOLD[4]
        else:
            c = STEEL[2 if (x + (y // 11) * 3) % 7 else 0]
        px[BACK_AT[0] + W - 1 - x, y] = c + (255,)
    for name, (x0, y0, x1, y1) in HANDLE.items():
        for x in range(x0, x1):
            for y in range(y0, y1):
                edge = x in (x0, x1 - 1) or y in (y0, y1 - 1)
                px[x, y] = (LEATHER[0] if edge else LEATHER[1 + (x + y // 2) % 2]) + (255,)
    sheet = Image.new("RGBA", (FRAME, FRAME * NFRAMES), (0, 0, 0, 0))
    for i in range(NFRAMES):
        img = base.copy()
        p = img.load()
        for (x, y), (c, _) in front.items():
            p[x, y] = (rainbow(c, i / NFRAMES) if c[0] == "arc" else c) + (255,)
            if dist[x, y] == 4 and c[0] == "arc":
                p[BACK_AT[0] + W - 1 - x, y] = rainbow(c, i / NFRAMES) + (255,)
        sheet.paste(img, (0, i * FRAME))
    return sheet


def boxes(front):
    """Les pixels voisins de meme hauteur et de meme eclat, en rectangles."""
    key = {c: (h, col[0] == "arc") for c, (col, h) in front.items()}
    left, out = set(key), []
    while left:
        x, y = min(left, key=lambda c: (c[1], c[0]))
        k = key[x, y]
        w = 1
        while (x + w, y) in left and key[x + w, y] == k:
            w += 1
        h = 1
        while all((x + i, y + h) in left and key[x + i, y + h] == k for i in range(w)):
            h += 1
        left -= {(x + i, y + j) for i in range(w) for j in range(h)}
        out.append((x, y, w, h) + k)
    return out


def uv(x0, y0, x1, y1):
    s = 16.0 / FRAME
    return [round(v * s, 4) for v in (x0, y0, x1, y1)]


def elements(front):
    t, out = "#shield", []
    height = {c: h for c, (_, h) in front.items()}
    for x, y, w, h, z, lit in boxes(front):
        def lower(cells):
            return any(height.get(c, -9) < z for c in cells)
        faces = {"south": uv(x, y, x + w, y + h)}
        if lower([(x - 1, y + j) for j in range(h)]):
            faces["west"] = uv(x, y, x + 1, y + h)
        if lower([(x + w, y + j) for j in range(h)]):
            faces["east"] = uv(x + w - 1, y, x + w, y + h)
        if lower([(x + i, y - 1) for i in range(w)]):
            faces["up"] = uv(x, y, x + w, y + 1)
        if lower([(x + i, y + h) for i in range(w)]):
            faces["down"] = uv(x, y + h - 1, x + w, y + h)
        bx = BACK_AT[0] + W - x - w
        faces["north"] = uv(bx, y, bx + w, y + h)
        el = {"from": [x / 2 - W / 4, H / 4 - (y + h) / 2, 1], "to": [(x + w) / 2 - W / 4, H / 4 - y / 2, z],
              "faces": {k: {"uv": v, "texture": t} for k, v in faces.items()}}
        if lit:                                       # la rainure et la gemme : pleine lumiere
            for k, f in el["faces"].items():
                if k != "north" or z == GROOVE:
                    f["neoforge_data"] = {"block_light": 15, "sky_light": 15}
        out.append(el)
    side, face, cap = (uv(*HANDLE[k]) for k in ("side", "face", "cap"))
    out.append({"from": [-1, -3, -5], "to": [1, 3, 1], "faces": {
        k: {"uv": v, "texture": t} for k, v in
        dict(west=side, east=side, north=face, south=face, up=cap, down=cap).items()}})
    return out


def main():
    front, dist = paint()
    sheet = frames(front, dist)
    sheet.save(TEXTURE)
    with open(TEXTURE + ".mcmeta", "w", encoding="utf-8", newline="\n") as fh:
        fh.write('{"animation": {"frametime": %d, "interpolate": true}}\n' % FRAMETIME)
    els = elements(front)
    # la prise en main ne change pas : celle du bouclier du jeu, deja dans les deux modeles
    for name in ("arcencium_shield", "arcencium_shield_blocking"):
        path = os.path.join(MODELS, name + ".json")
        with open(path, encoding="utf-8") as fh:
            body = json.load(fh)
        body["elements"] = els
        with open(path, "w", encoding="utf-8", newline="\n") as fh:
            json.dump(body, fh, separators=(",", ":"))
            fh.write("\n")
    print("%d boites" % len(els))
    if len(sys.argv) > 1:
        s = 16
        board = Image.new("RGB", (3 * (W + 2) * s, (H + 2) * s), (120, 124, 130))
        for i, box in enumerate(((0, 0, W, H), (0, FRAME * 6, W, FRAME * 6 + H), (W, 0, 2 * W, H))):
            im = sheet.crop(box).resize((W * s, H * s), 0)
            board.paste(im, (s + i * (W + 2) * s, s), im)
        board.save(sys.argv[1])


if __name__ == "__main__":
    main()
