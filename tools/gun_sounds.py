#!/usr/bin/env python3
"""
Les sons du Morph Gun (24 dec. 2026, cahier §125) : chaque arme a sa detonation, composee ici avec les
outils de weapon_sounds.py. Avant, elles empruntaient au jeu un coup d'enclume, une note de bloc, un feu
d'artifice. Des bruits d'arme, jamais un instrument.

    python tools/gun_sounds.py               # il faut ffmpeg
"""
import os
from concurrent.futures import ProcessPoolExecutor

import weapon_sounds as ws
from weapon_sounds import Mix


def scatter(s):
    m = Mix(0.75, s)
    m.click(1.5, 0, 0.014)
    m.drop(170, 42, 1.5, 0.34, curve=7, drive=3.0)
    m.wind(4800, 300, 1.3, 0.5, 0.002, 0.7, 0.02, 2.2)
    m.wind(2600, 1400, 0.35, 0.06, 0.30, 1.2, 0.1, 1.2)               # la culasse revient
    m.room()
    return m, 0.92


def blaster(s):
    m = Mix(0.42, s)
    m.click(1.0, 0, 0.006)
    m.zap(2600, 260, 0.80, 0.22, 0, 8, 2.0)
    m.drop(260, 70, 0.8, 0.13, curve=8, drive=2.0)
    m.wind(6000, 1200, 0.45, 0.25, 0.004, 0.9, 0.04, 1.8)
    m.room()
    return m, 0.80


def vulcan(s):
    m = Mix(0.20, s)
    m.click(1.3, 0, 0.007)
    m.drop(310, 90, 0.9, 0.08, curve=8, drive=2.6)
    m.zap(3200, 700, 0.40, 0.07, 0, 7, 1.8)
    m.wind(7000, 1800, 0.55, 0.12, 0.002, 0.9, 0.03, 1.8)
    return m, 0.72


def wave_charge(s):
    m = Mix(1.3, s)
    m.wind(180, 1500, 0.8, 1.25, 0, 1.6, 0.92, 1.3)
    m.wind(90, 420, 1.0, 1.25, 0, 1.2, 0.92, 1.1)
    m.crackle(0.22, 1.0, 0.2, 40)
    return m, 0.55


def wave(s):
    m = Mix(1.5, s)
    m.click(1.2, 0, 0.012)
    m.drop(120, 26, 1.7, 0.95, curve=4, drive=2.8)
    m.wind(2600, 110, 1.3, 1.2, 0.004, 0.7, 0.04, 2.0)
    m.zap(700, 50, 0.45, 0.45, 0, 6, 3.0)
    m.room()
    return m, 0.94


def plasmite(s):
    m = Mix(0.85, s)
    m.click(0.9, 0, 0.010)
    m.drop(200, 50, 1.4, 0.30, curve=6, drive=2.4)
    m.wind(900, 3400, 0.75, 0.65, 0.02, 0.9, 0.18, 1.8)               # la grenade part en soufflant
    m.zap(900, 120, 0.35, 0.25, 0, 7, 2.6)
    m.room()
    return m, 0.86


def reflexor(s):
    m = Mix(0.45, s)
    m.click(0.9, 0, 0.005)
    m.zap(3600, 520, 0.75, 0.28, 0, 6, 1.4, 1.93)
    m.wind(7500, 2600, 0.40, 0.25, 0.002, 1.2, 0.05, 1.7)
    m.drop(330, 120, 0.55, 0.10, curve=8, drive=1.8)
    m.room()
    return m, 0.76


def gyro(s):
    m = Mix(0.8, s)
    m.drop(240, 70, 1.0, 0.18, curve=7, drive=2.2)
    m.steel(0.6, 0.0, 700, 0.05)
    for k in range(7):                                               # le disque se met a tourner, de plus en plus vite
        m.wind(1500 + 420 * k, 900 + 300 * k, 0.6, 0.08, 0.05 + 0.60 * (1 - (1 - k / 7) ** 1.6), 1.4, 0.3, 1.2)
    m.room()
    return m, 0.78


def arc(s):
    m = Mix(0.30, s)
    m.crackle(1.0, 0.24, 0, 190)
    m.zap(1500, 380, 0.35, 0.20, 0, 5, 3.4)
    return m, 0.60


def needle(s):
    m = Mix(0.50, s)
    for k in range(5):
        t = 0.028 * k
        m.click(0.6, t, 0.004)
        m.wind(5200 + 500 * k, 2600, 0.8, 0.13, t, 1.6, 0.06, 1.7)
        m.zap(2400 + 250 * k, 900, 0.22, 0.07, t, 7, 1.6)
    m.room()
    return m, 0.74


def peace_charge(s):
    m = Mix(1.1, s)
    m.wind(260, 2400, 0.7, 1.05, 0, 1.8, 0.9, 1.4)
    m.crackle(0.40, 0.95, 0.10, 60)
    m.wind(70, 160, 0.9, 1.05, 0, 1.2, 0.85, 1.1)
    return m, 0.58


def peace(s):
    m = Mix(1.0, s)
    m.click(1.1, 0, 0.010)
    m.drop(150, 34, 1.4, 0.50, curve=5, drive=2.8)
    m.zap(1700, 80, 0.75, 0.45, 0, 7, 3.2)
    m.crackle(0.65, 0.5, 0.04, 90)
    m.room()
    return m, 0.90


def inverter(s):
    m = Mix(1.4, s)
    m.drop(40, 130, 1.2, 1.1, curve=-1.2, drive=2.0)                 # le grave remonte : la pesanteur se retourne
    m.wind(140, 1900, 0.9, 1.3, 0, 1.0, 0.75, 1.5)
    m.click(0.6, 0, 0.010)
    m.room()
    return m, 0.80


def nova(s):
    m = Mix(1.6, s)
    m.click(1.4, 0, 0.016)
    m.drop(140, 24, 1.7, 0.80, curve=5, drive=3.0)
    m.wind(500, 4200, 1.0, 1.4, 0.03, 0.8, 0.14, 1.7)
    m.zap(1100, 60, 0.55, 0.50, 0, 6, 3.4)
    m.room()
    return m, 0.95


def hit(s):
    m = Mix(0.28, s)
    m.click(1.0, 0, 0.005)
    m.wind(5200, 900, 0.8, 0.16, 0.001, 1.0, 0.03, 2.0)
    m.drop(300, 90, 0.7, 0.09, curve=8, drive=2.2)
    return m, 0.62


def blast(s):
    m = Mix(1.7, s)
    m.click(1.5, 0, 0.018)
    m.drop(125, 24, 1.8, 1.0, curve=4.5, drive=3.2)
    m.wind(4200, 120, 1.5, 1.4, 0.003, 0.6, 0.02, 2.4)
    m.crackle(0.45, 0.8, 0.10, 70)
    m.room()
    return m, 0.95


def tick(s):
    m = Mix(0.10, s)
    m.click(1.0, 0, 0.004)
    m.steel(0.5, 0, 1500, 0.02)
    return m, 0.60


SOUNDS = [scatter, blaster, vulcan, wave_charge, wave, plasmite, reflexor, gyro, arc, needle, peace_charge, peace,
          inverter, nova, hit, blast, tick]
VARIANTS = {"blaster": 3, "vulcan": 4, "scatter": 2, "arc": 3, "hit": 3, "reflexor": 2, "blast": 2}


def make(job):
    index, seed = job
    f = SOUNDS[index]
    mix, level = f(7000 + 100 * index + seed)
    mix.write(f.__name__ + ("_%d" % seed if seed else ""), level, "gun", 0.02)


def main():
    os.makedirs(os.path.join(ws.ROOT, "sounds/gun"), exist_ok=True)
    jobs = [(i, v) for i, f in enumerate(SOUNDS) for v in range(VARIANTS.get(f.__name__, 1))]
    with ProcessPoolExecutor(6) as pool:
        list(pool.map(make, jobs))
    ws.register({"gun." + f.__name__: {"subtitle": "subtitles.emeraldweapons.gun", "sounds": [
        "emeraldweapons:gun/" + f.__name__ + ("_%d" % v if v else "") for v in range(VARIANTS.get(f.__name__, 1))]} for f in SOUNDS})
    print("%d sons, %d fichiers" % (len(SOUNDS), len(jobs)))


if __name__ == "__main__":
    main()
