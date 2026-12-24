#!/usr/bin/env python3
"""
Les sons de la conduite a Haven (24 dec. 2026, cahier §125) : le moteur des voitures et des motos, le vent, le turbo, la
planche et son rail, l'iris des fenetres. Composes ici, avec la matiere de weapon_sounds.py ; aucun echantillon exterieur.

Une BOUCLE se rejoint sans couture : on calcule un peu plus long, et la fin se fond dans le debut.

    python tools/ride_sounds.py            # il faut ffmpeg
"""
import json
import math
import os
from concurrent.futures import ProcessPoolExecutor

import weapon_sounds as ws
from weapon_sounds import SR, TAU, Mix, ROOT

BLEND = 0.35


def loop(m, seconds):
    """Replie ce qui depasse de « seconds » sur le debut, en fondu a puissance constante."""
    n, k = int(seconds * SR), int(BLEND * SR)
    for i in range(k):
        t = i / k
        m.d[i] = m.d[i] * math.sin(t * math.pi / 2) + m.d[n + i] * math.cos(t * math.pi / 2)
    m.d, m.n = m.d[:n], n
    m.is_loop = True
    return m


def noise(m, low, high, amp, wobble=0.0, rate=1.0):
    """Un souffle egal, entre deux coupures a un pole ; il respire si « wobble »."""
    a, b = 1 - math.exp(-TAU * high / SR), 1 - math.exp(-TAU * low / SR)
    x1 = x2 = y = 0.0
    for i in range(m.n):
        x = m.r.uniform(-1, 1)
        x1 += a * (x - x1)
        x2 += a * (x1 - x2)
        y += b * (x2 - y)
        m.d[i] += amp * (x2 - y) * (1 + wobble * math.sin(TAU * rate * i / SR))


def tone(m, f, amp, rough=0.0, ratio=0.5, beat=0.0, rate=5.0):
    """Une note de machine : une onde mordue par une autre, jamais pure."""
    for i in range(m.n):
        t = i / SR
        m.d[i] += amp * math.sin(TAU * f * t + rough * math.sin(TAU * f * ratio * t)) * (1 + beat * math.sin(TAU * rate * t))


def engine():
    m = Mix(3 + BLEND, 11)                                           # une turbine sur coussin d'air
    tone(m, 58, 0.55, 1.6, 0.5, 0.12, 6)
    tone(m, 116, 0.34, 2.1, 1.5, 0.10, 11)
    tone(m, 233, 0.13, 1.2, 0.5, 0.2, 7)
    tone(m, 700, 0.022, 0.8, 0.25, 0.3, 3)
    noise(m, 180, 900, 0.9, 0.15, 6)
    noise(m, 1400, 4200, 0.10)
    return loop(m, 3), 0.62


def wind():
    m = Mix(3 + BLEND, 12)
    noise(m, 220, 1500, 1.0, 0.18, 1 / 1.5)
    noise(m, 1800, 6500, 0.35, 0.25, 2 / 3)
    return loop(m, 3), 0.55


def turbo():
    m = Mix(1.5, 13)
    m.wind(300, 3600, 0.6, 0.16, peak=0.85)
    m.drop(130, 44, 1.2, 0.6, 0.12, 4.5, 2.4)
    m.wind(5200, 420, 1.0, 1.25, 0.13, 0.8, 0.05, 1.8)
    m.wind(900, 2400, 0.5, 1.0, 0.16, 1.4, 0.2, 1.5)
    m.room()
    return m, 0.85


def board():
    m = Mix(3 + BLEND, 14)                                           # plus petit, plus aigu
    tone(m, 141, 0.30, 1.4, 0.5, 0.18, 9)
    tone(m, 282, 0.16, 1.8, 1.5, 0.2, 13)
    noise(m, 420, 1900, 0.75, 0.2, 9)
    return loop(m, 3), 0.50


def grind():
    m = Mix(2 + BLEND, 15)                                           # le metal qui frotte : raclements, etincelles
    noise(m, 900, 3200, 1.0, 0.35, 23)
    noise(m, 3000, 7500, 0.5, 0.3, 17)
    tone(m, 418, 0.05, 2.5, 1.37, 0.5, 21)
    tone(m, 90, 0.22, 1.6, 0.5, 0.3, 14)
    m.crackle(0.35, 2 + BLEND, 0, 55)
    return loop(m, 2), 0.60


def trick():
    m = Mix(0.6, 16)
    m.wind(420, 2600, 0.8, 0.22, peak=0.6)
    m.wind(2600, 500, 0.7, 0.32, 0.16, peak=0.25)
    return m, 0.62


def iris():
    m = Mix(1.35, 17)                                                # les lames glissent, puis se verrouillent
    m.steel(0.35, 0, 520, 0.03)
    m.wind(700, 1500, 0.55, 1.05, 0.02, 1.6, 0.5, 0.9)
    for i in range(10):
        m.wind(2600, 1500, 0.16, 0.03, 0.08 + 0.10 * i, 1.4, 0.2, 1.0)
    m.steel(0.6, 1.10, 360, 0.05)
    m.drop(120, 52, 0.8, 0.16, 1.10, 6, 1.8)
    return m, 0.55


SOUNDS = [engine, wind, turbo, board, grind, trick, iris]


def make(i):
    m, level = SOUNDS[i]()
    m.write(SOUNDS[i].__name__, level, "ride", 0 if getattr(m, "is_loop", False) else 0.03)


def main():
    os.makedirs(os.path.join(ROOT, "sounds/ride"), exist_ok=True)
    with ProcessPoolExecutor(6) as pool:
        list(pool.map(make, range(len(SOUNDS))))
    ws.register({"ride." + f.__name__: {"subtitle": "subtitles.emeraldweapons.ride",
                                        "sounds": ["emeraldweapons:ride/" + f.__name__]} for f in SOUNDS})
    print("%d sons" % len(SOUNDS))


if __name__ == "__main__":
    main()
