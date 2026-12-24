#!/usr/bin/env python3
"""
Le puits d'Aurore (24 dec. 2026, cahier §119) : des rayons verticaux qui montent, du vert au violet.

C'etait un carre translucide uni, un cube par etage. Chaque colonne de pixels a son rayon, plus ou moins
clair ; des lueurs y montent. La texture boucle en hauteur (les blocs s'empilent) et dans le temps.
"""
import math
import os
import random

from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                   "src/main/resources/assets/emeraldweapons/textures/block/aurore_light.png")
STOPS = [(120, 255, 205), (96, 220, 255), (150, 150, 255), (214, 130, 255)]
N, FRAMES = 16, 16
rnd = random.Random(7)
ray = [0.25 + 0.75 * rnd.random() ** 1.6 for _ in range(N)]
sparks = [(x, rnd.randrange(N), rnd.choice((3, 4, 5, 6))) for x in rnd.sample(range(N), 8)]
sheet = Image.new("RGBA", (N, N * FRAMES))
for f in range(FRAMES):
    for x in range(N):
        t = (x / N + 0.0) * len(STOPS)
        a, b = STOPS[int(t) % 4], STOPS[(int(t) + 1) % 4]
        rgb = [a[i] + (b[i] - a[i]) * (t % 1) for i in range(3)]
        for y in range(N):
            wave = 0.5 + 0.5 * math.sin(2 * math.pi * ((y + f) / N + x * 0.19))
            alpha = 34 + 74 * ray[x] * (0.55 + 0.45 * wave)
            c = rgb
            for sx, sy, length in sparks:
                k = (y - (sy - f)) % N                    # le trait monte d'un pixel par image
                if sx == x and k < length:
                    alpha = max(alpha, 225 - 34 * k)
                    c = [v + (255 - v) * (0.75 - 0.14 * k) for v in rgb]
            sheet.putpixel((x, f * N + y), tuple(int(v) for v in c) + (int(alpha),))
sheet.save(OUT)
with open(OUT + ".mcmeta", "w", newline="\n") as fh:
    fh.write('{"animation": {"frametime": 2, "interpolate": true}}\n')
