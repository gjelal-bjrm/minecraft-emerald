#!/usr/bin/env python3
"""
Avant / apres d'une texture de bloc : la version d'un commit contre celle du dossier de
travail. Chaque colonne montre le bloc agrandi, puis un mur de 4x4 qui trahit les
raccords et les motifs repetes.

Si le bloc a des variantes (nom_1, nom_2...), le mur les tire au hasard, comme le jeu.

Usage :
    python tools/texture_compare.py crystal_planks [commit]     # HEAD par defaut
"""

import io
import os
import random
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REL = "src/main/resources/assets/emeraldweapons/textures/block/%s.png"
SIDE = 768


def first(im):
    im = im.convert("RGBA")
    return im.crop((0, 0, im.width, im.width))


def wall(ims, n):
    rnd = random.Random(7)
    im = ims[0]
    out = Image.new("RGBA", (im.width * n, im.width * n))
    for a in range(n):
        for b in range(n):
            out.paste(im if n == 1 else rnd.choice(ims), (a * im.width, b * im.width))
    return out.resize((SIDE, SIDE), Image.NEAREST)


def main():
    name, rev = sys.argv[1], (sys.argv[2] if len(sys.argv) > 2 else "HEAD")
    old = Image.open(io.BytesIO(subprocess.check_output(
        ["git", "show", "%s:%s" % (rev, REL % name)], cwd=ROOT)))
    new = [first(Image.open(os.path.join(ROOT, REL % name)))]
    while os.path.exists(os.path.join(ROOT, REL % ("%s_%d" % (name, len(new))))):
        new.append(first(Image.open(os.path.join(ROOT, REL % ("%s_%d" % (name, len(new)))))))
    out = Image.new("RGB", (SIDE * 2 + 30, SIDE * 2 + 60), (28, 28, 30))
    d = ImageDraw.Draw(out)
    try:                                     # la police integree n'a pas les accents
        font = ImageFont.truetype("arial.ttf", 24)
    except OSError:
        font = ImageFont.load_default(24)
    for k, (label, im) in enumerate((("AVANT", [first(old)]), ("APRÈS", new))):
        x = 10 + k * (SIDE + 10)
        d.text((x, 8), label, fill=(240, 240, 240), font=font)
        for j, n in enumerate((1, 4)):
            w = wall(im, n)
            out.paste(w, (x, 44 + j * (SIDE + 8)), w)
    dest = os.path.join(ROOT, "tools", "preview", "blocks", "compare_%s.png" % name)
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    out.save(dest)
    print(dest)


if __name__ == "__main__":
    main()
