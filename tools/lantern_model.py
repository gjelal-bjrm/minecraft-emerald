#!/usr/bin/env python3
"""
La lanterne d'Arcencium, REFAITE (24 dec. 2026, cahier §121). Remplace tools/lantern_texture.py.

« Moches, et on dirait qu'elles sont coupees a la moitie. » L'ancienne reprenait la planche de la lanterne du
jeu, 16 x 48, en croyant y voir un corps, une chaine et un dessus : ce sont TROIS IMAGES D'ANIMATION de
16 x 16. Declaree haute de 48, chaque face etait lue trois fois trop bas, d'ou les deux moities et le vide.

Elle a maintenant son modele : socle et toit d'acier sombre cercles d'or, quatre montants, et au milieu un
cristal arc-en-ciel en pleine lumiere. Memes dimensions que celle du jeu.

    python tools/lantern_model.py [apercu.png]
"""
import colorsys
import json
import os
import sys

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    "src/main/resources/assets/emeraldweapons")
N, SIZE = 16, 32
GOLD = [(0x6E, 0x47, 0x14), (0xB4, 0x7F, 0x26), (0xE6, 0xB6, 0x48), (0xFF, 0xE2, 0x8A)]
STEEL = [(0x12, 0x16, 0x1E), (0x1E, 0x26, 0x30), (0x2E, 0x3A, 0x46), (0x46, 0x56, 0x64)]


def frame(f):
    im = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    put = lambda x, y, c: im.putpixel((x, y), tuple(c) + (255,))
    for y in range(10):                                    # le cristal : deux pans, l'arete claire au milieu
        for x in range(8):
            hue = (f / N + (y + (x if x < 4 else 7 - x)) / 20.0) % 1.0
            edge = x in (3, 4)
            light = 0.0 if x in (0, 7) else 0.62 if edge else 0.30 if x < 4 else 0.12
            if y in (0, 9):
                light *= 0.4
            r, g, b = colorsys.hsv_to_rgb(hue, 1.0 - light, 1.0 if x < 5 else 0.92)
            put(x, y, (int(r * 255), int(g * 255), int(b * 255)))
    for y in range(12):                                    # le socle et le toit, vus de dessus
        for x in range(12):
            d = min(x, y, 11 - x, 11 - y)
            put(8 + x, y, GOLD[3 if x + y < 9 else 2] if d == 0 else GOLD[0] if d == 1 else STEEL[2 if x + y < 11 else 1])
    for x in range(12):                                    # leur tranche
        put(20 + x, 0, GOLD[3 if x < 4 else 2])
        put(20 + x, 1, GOLD[0 if x in (0, 11) else 1])
    for y in range(10):                                    # un montant
        put(20, 2 + y, STEEL[3])
        put(21, 2 + y, STEEL[1])
    put(20, 2, GOLD[2]), put(21, 2, GOLD[1]), put(20, 11, GOLD[2]), put(21, 11, GOLD[1])
    for y in range(8):                                     # la coiffe, vue de dessus
        for x in range(8):
            d = min(x, y, 7 - x, 7 - y)
            put(22 + x, 2 + y, STEEL[3 if x + y < 6 else 2] if d == 0 else STEEL[1])
    for x in range(8):                                     # sa tranche
        put(x, 12, STEEL[3])
        put(x, 13, STEEL[1])
    for y in range(4):                                     # la boule, un maillon
        for x in range(4):
            put(x, 16 + y, GOLD[3 if x + y < 2 else 2 if x + y < 4 else 1])
            if x in (0, 3) or y in (0, 3):
                put(4 + x, 16 + y, STEEL[3 if x + y < 3 else 2])
    return im


def box(a, b, faces, glow=False):
    """Une boite ; faces : cote -> (x, y, w, h) en pixels de la planche."""
    out = {}
    for side, (x, y, w, h) in faces.items():
        out[side] = {"uv": [x / 2, y / 2, (x + w) / 2, (y + h) / 2], "texture": "#lantern"}
    e = {"from": a, "to": b, "faces": out}
    if glow:
        e["shade"] = False
        e["neoforge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
    return e


SIDES = ("north", "south", "east", "west")


def elements(up):
    plate = lambda y: box([5, y, 5], [11, y + 1, 11],
                          {**{s: (20, 0, 12, 2) for s in SIDES}, "up": (8, 0, 12, 12), "down": (8, 0, 12, 12)})
    out = [plate(up), box([6, up + 1, 6], [10, up + 6, 10], {s: (0, 0, 8, 10) for s in SIDES}, True)]
    for x in (5, 10):
        for z in (5, 10):
            out.append(box([x, up + 1, z], [x + 1, up + 6, z + 1], {s: (20, 2, 2, 10) for s in SIDES}))
    out.append(plate(up + 6))
    out.append(box([6, up + 7, 6], [10, up + 8, 10], {**{s: (0, 12, 8, 2) for s in SIDES}, "up": (22, 2, 8, 8)}))
    out.append(box([7, up + 8, 7], [9, up + 9, 9], {**{s: (0, 16, 4, 2) for s in SIDES}, "up": (0, 16, 4, 4)}))
    if up:                                                 # la chaine, maillon sur maillon, un sur deux tourne
        for i, y in enumerate((10, 12, 14)):
            a, b = ([7, y, 7.75], [9, y + 2, 8.25]) if i % 2 == 0 else ([7.75, y, 7], [8.25, y + 2, 9])
            faces = ("north", "south") if i % 2 == 0 else ("east", "west")
            thin = [s for s in SIDES if s not in faces]    # la tranche aussi : sans elle, un maillon sur deux manquait
            out.append(box(a, b, {**{s: (4, 16, 4, 4) for s in faces}, **{s: (20, 4, 1, 4) for s in thin}}))
    return out


def write(path, data):
    with open(os.path.join(ROOT, path), "w", encoding="utf-8", newline="\n") as fh:
        json.dump(data, fh, indent=2)
        fh.write("\n")


def main():
    frames = [frame(f) for f in range(N)]
    sheet = Image.new("RGBA", (SIZE, SIZE * N))
    for i, im in enumerate(frames):
        sheet.paste(im, (0, i * SIZE))
    sheet.save(os.path.join(ROOT, "textures/block/arcencium_lantern.png"))
    write("textures/block/arcencium_lantern.png.mcmeta",
          {"animation": {"frametime": 5, "interpolate": True, "width": SIZE, "height": SIZE}})
    tex = "emeraldweapons:block/arcencium_lantern"
    for name, up in (("arcencium_lantern", 0), ("arcencium_lantern_hanging", 1)):
        write("models/block/%s.json" % name, {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
                                              "ambientocclusion": False, "textures": {"lantern": tex, "particle": tex},
                                              "elements": elements(up)})
    write("models/item/arcencium_lantern.json", {
        "parent": "emeraldweapons:block/arcencium_lantern",
        "display": {
            "gui": {"rotation": [25, 225, 0], "translation": [0, 4.6, 0], "scale": [1.3, 1.3, 1.3]},
            "ground": {"translation": [0, 4, 0], "scale": [0.6, 0.6, 0.6]},
            "fixed": {"translation": [0, 4, 0], "scale": [1, 1, 1]},
            "thirdperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 3, 1], "scale": [0.7, 0.7, 0.7]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 3, 0], "scale": [0.8, 0.8, 0.8]}}})
    if len(sys.argv) > 1:
        front(frames[2]).save(sys.argv[1])


def front(sheet):
    """La suspendue et la posee, vues de face, pour juger avant le jeu."""
    s = 28
    out = Image.new("RGBA", (16 * s * 2, 16 * s), (70, 74, 84, 255))
    for n, up in enumerate((1, 0)):
        for e in sorted(elements(up), key=lambda e: -e["from"][2]):
            f = e["faces"].get("north")
            if f:
                u = [int(v * 2) for v in f["uv"]]
                (x0, y0, _), (x1, y1, _) = e["from"], e["to"]
                im = sheet.crop(u).resize((max(1, int((x1 - x0) * s)), int((y1 - y0) * s)), 0)
                out.alpha_composite(im, (int(n * 16 * s + x0 * s), int((16 - y1) * s)))
    return out


if __name__ == "__main__":
    main()
