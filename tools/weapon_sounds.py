#!/usr/bin/env python3
"""
Les sons des armes d'Arcencium (24 dec. 2026, cahier §120), composes ici : aucun echantillon exterieur.

Des bruits d'ARMES, pas d'instrument : une premiere version, en cristal et en gamme, etait hors sujet. Quatre
matieres : le CLAQUEMENT (l'attaque, quelques millisecondes), la DECHARGE (une onde rapeuse dont la hauteur
s'effondre), le SOUFFLE (du bruit dans une bande qui glisse) et le CORPS (un grave qui tombe). Aucune note tenue.

    python tools/weapon_sounds.py            # il faut ffmpeg
"""
import json
import math
import os
import random
import struct
import subprocess
import sys
import tempfile
import wave
from concurrent.futures import ProcessPoolExecutor

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    "src/main/resources/assets/emeraldweapons")
SR = 32000
TAU = 2 * math.pi


class Mix:
    def __init__(self, seconds, seed):
        self.n = int(SR * seconds)
        self.d = [0.0] * self.n
        self.r = random.Random(seed)

    def bell(self, f, amp, decay, at=0.0, partials=((1, 1.0),), attack=0.002):
        """Un partiel qui s'eteint : chaque partiel s'eteint d'autant plus vite qu'il est aigu."""
        i0 = int(at * SR)
        for ratio, level in partials:
            w = TAU * f * ratio * (1 + self.r.uniform(-0.002, 0.002)) / SR
            if w > math.pi * 0.92:
                continue
            k = decay / (1 + 0.55 * (ratio - 1))
            end = min(self.n, i0 + int(SR * k * 6))
            ph = self.r.random() * 0.2
            step, g = math.exp(-1 / (SR * k)), amp * level
            for i in range(i0, end):
                t = i - i0
                a = min(1.0, t / (attack * SR + 1))
                self.d[i] += g * a * math.sin(w * t + ph)
                g *= step

    def wind(self, f0, f1, amp, length, at=0.0, q=2.2, peak=0.35, shape=1.6):
        """Un souffle : du bruit dans un filtre dont la note glisse de f0 a f1."""
        i0, m = int(at * SR), int(length * SR)
        lo = band = 0.0
        for i in range(m):
            if i0 + i >= self.n:
                break
            t = i / m
            f = f0 * (f1 / f0) ** t
            c = math.sin(math.pi * min(f, SR * 0.3) / (2 * SR)) * 2
            x = self.r.uniform(-1, 1)
            for _ in (0, 1):                     # deux pas par echantillon : au-dessus de 6 kHz, un seul s'emballe
                hi = x - lo - band / q
                band += c * hi
                lo += c * band
            e = (t / peak) ** shape if t < peak else ((1 - t) / (1 - peak)) ** shape
            self.d[i0 + i] += amp * band * e

    def drop(self, f0, f1, amp, length, at=0.0, curve=5.0, drive=1.0):
        """Le corps : un grave qui tombe."""
        i0, m, ph = int(at * SR), int(length * SR), 0.0
        for i in range(m):
            if i0 + i >= self.n:
                break
            t = i / m
            ph += TAU * (f1 + (f0 - f1) * math.exp(-curve * t)) / SR
            self.d[i0 + i] += amp * math.tanh(drive * math.sin(ph)) * (1 - t) ** 1.7 * min(1, i / 60)

    def zap(self, f0, f1, amp, length, at=0.0, curve=9.0, rough=2.2, ratio=1.41):
        """La decharge : une onde rapeuse (deux frequences qui se mordent) qui s'effondre."""
        i0, m, ph, mod = int(at * SR), int(length * SR), 0.0, 0.0
        for i in range(m):
            if i0 + i >= self.n:
                break
            t = i / m
            f = f1 + (f0 - f1) * math.exp(-curve * t)
            mod += TAU * f * ratio / SR
            ph += TAU * f / SR
            v = math.tanh(1.8 * math.sin(ph + rough * (1 - 0.6 * t) * math.sin(mod)))
            self.d[i0 + i] += amp * v * (1 - t) ** 2.0 * min(1, i / 24)

    def click(self, amp, at=0.0, length=0.006):
        """Le claquement de l'attaque."""
        self.wind(9000, 3000, amp, length, at, 0.8, 0.03, 0.8)

    def steel(self, amp, at=0.0, base=900, decay=0.045):
        """L'acier qui mord : des partiels serres et faux, etouffes aussitot -- un choc, pas une cloche."""
        for r in (1, 1.34, 1.79, 2.33, 2.87, 3.61, 4.4, 5.3):
            f = base * r * self.r.uniform(0.97, 1.03)
            self.bell(f, amp * 0.2, decay * self.r.uniform(0.3, 0.6) / (r ** 0.4), at, [(1, 1.0)], 0.0004)
        self.wind(6500, 2500, amp * 0.9, 0.05, at, 1.0, 0.04, 1.2)

    def crackle(self, amp, length, at=0.0, rate=90):
        """La foudre : des claquements serres, de moins en moins."""
        t = 0.0
        while t < length:
            self.wind(5200 * self.r.uniform(0.5, 1.2), 900, amp * (1 - t / length) * self.r.uniform(0.4, 1.0),
                      self.r.uniform(0.004, 0.02), at + t, 1.2, 0.05, 1.0)
            t += self.r.expovariate(rate * (1.1 - t / length))

    def room(self):
        """Un peu d'espace : quatre retards courts, premiers entre eux."""
        for ms, g in ((19, 0.14), (31, 0.11), (47, 0.08), (67, 0.06)):
            k = int(ms * SR / 1000)
            for i in range(k, self.n):
                self.d[i] += self.d[i - k] * g * 0.6

    def write(self, name, level, folder="weapon", fade=0.03):
        fade = int(fade * SR)
        for i in range(fade):
            self.d[self.n - 1 - i] *= i / fade
        top = max(abs(v) for v in self.d)
        g = level / top
        raw = b"".join(struct.pack("<h", int(32767 * math.tanh(1.15 * v * g) / math.tanh(1.15))) for v in self.d)
        tmp = os.path.join(tempfile.gettempdir(), "arc_%s.wav" % name)
        with wave.open(tmp, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes(raw)
        out = os.path.join(ROOT, "sounds", folder, name + ".ogg")
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", "-q:a", "5", out], check=True)
        os.remove(tmp)


def scepter_cast(s):
    m = Mix(0.42, s)
    m.click(0.9)
    m.zap(2600 - 180 * s, 150, 0.75, 0.17, curve=7.5)
    m.zap(5200, 420, 0.22, 0.09, curve=9, rough=3.0, ratio=0.71)
    m.drop(190, 52, 0.85, 0.16, curve=7, drive=1.8)
    m.wind(5200, 700, 0.45, 0.26, 0.004, 0.9, 0.04, 1.8)
    m.room()
    return m, 0.80


def scepter_heavy(s):
    m = Mix(0.95, s)
    m.wind(700, 4200, 0.35, 0.06, peak=0.9)                          # l'aspiration
    m.click(1.1, 0.05, 0.010)
    m.zap(3100, 85, 0.85, 0.36, 0.05, 8.0, 3.0)
    m.zap(1500, 60, 0.45, 0.42, 0.055, 6.0, 2.2, 0.5)
    m.drop(150, 32, 1.1, 0.50, 0.05, 5.5, 2.4)
    m.wind(6000, 260, 0.75, 0.60, 0.055, 0.8, 0.03, 2.2)
    m.room()
    return m, 0.95


def scepter_hit(s):
    m = Mix(0.55, s)
    m.click(1.0, 0, 0.008)
    m.drop(210, 42, 1.0, 0.20, curve=7, drive=2.4)
    m.zap(1500, 110, 0.45, 0.13, curve=8, rough=3.4)
    m.wind(4200, 300, 0.85, 0.32, 0.002, 0.8, 0.03, 2.4)
    m.crackle(0.30, 0.18, 0.02, 90)
    m.room()
    return m, 0.82


def scepter_heal(s):
    m = Mix(0.9, s)                                                  # un souffle chaud qui remonte
    m.wind(260, 1900, 0.75, 0.62, 0, 1.6, 0.55, 1.4)
    m.wind(520, 3600, 0.35, 0.55, 0.10, 2.2, 0.6, 1.4)
    m.drop(70, 120, 0.55, 0.55, 0, 1.5, 1.1)
    m.room()
    return m, 0.58


def scepter_wave(s):
    m = Mix(2.4, s)
    m.wind(200, 3800, 0.55, 0.22, peak=0.92, shape=2.0)              # tout est aspire
    m.click(1.3, 0.20, 0.014)
    m.drop(125, 26, 1.4, 1.5, 0.20, 4.0, 2.8)                        # puis la detonation
    m.zap(1900, 48, 0.75, 0.75, 0.20, 6.0, 3.2)
    m.wind(5200, 170, 1.10, 1.7, 0.205, 0.7, 0.02, 2.6)
    m.wind(400, 2600, 0.40, 1.1, 0.35, 1.8, 0.35, 1.6)               # l'onde qui s'eloigne
    m.room()
    return m, 0.97


def sword_hit(s):
    m = Mix(0.40, s)
    m.wind(1500, 5600, 0.50, 0.075, peak=0.75)
    m.steel(0.75, 0.050, 820 + 90 * (s % 3))
    m.drop(200, 58, 0.95, 0.13, 0.050, 7, 2.2)
    m.room()
    return m, 0.74


def sword_element(s):
    m = Mix(0.85, s)
    m.steel(0.5, 0, 700)
    m.zap(1300, 95, 0.50, 0.26, 0.01, 7, 3.0)
    m.drop(170, 40, 1.0, 0.32, 0.0, 6, 2.4)
    m.wind(700, 3000, 0.55, 0.16, 0.0, 1.0, 0.5)
    m.wind(3600, 320, 0.80, 0.55, 0.06, 0.8, 0.06, 2.0)
    m.crackle(0.40, 0.35, 0.05, 80)
    m.room()
    return m, 0.84


def sword_thunder(s):
    m = Mix(2.8, s)
    m.click(1.4, 0, 0.012)
    m.crackle(1.2, 0.34, 0.0, 150)
    m.zap(3400, 60, 0.60, 0.40, 0.0, 9, 3.5)
    m.drop(115, 25, 1.4, 1.7, 0.02, 3.6, 2.8)
    m.wind(2400, 80, 1.25, 2.4, 0.02, 0.8, 0.02, 2.2)
    m.crackle(0.40, 0.9, 0.35, 40)
    m.room()
    return m, 0.98


def glaive_hit(s):
    m = Mix(0.55, s)
    m.wind(330, 1900, 0.75, 0.12, peak=0.75)
    m.steel(0.70, 0.085, 430 + 50 * (s % 3), 0.06)
    m.drop(150, 38, 1.25, 0.24, 0.085, 6, 2.8)
    m.wind(2600, 260, 0.55, 0.22, 0.085, 0.9, 0.04, 2.0)
    m.room()
    return m, 0.84


def glaive_cull(s):
    m = Mix(1.6, s)
    for i in range(3):
        m.wind(260 + 90 * i, 2300, 0.75, 0.17, 0.085 * i, 1.2, 0.7)
    m.steel(0.75, 0.26, 330, 0.09)
    m.drop(120, 26, 1.4, 0.95, 0.26, 4.5, 3.0)
    m.wind(3400, 150, 1.05, 1.1, 0.26, 0.7, 0.02, 2.4)
    m.crackle(0.55, 0.45, 0.27, 90)
    m.room()
    return m, 0.96


def glaive_dash(s):
    m = Mix(0.75, s)
    m.drop(170, 45, 0.9, 0.28, curve=6, drive=2.2)
    m.wind(240, 3200, 1.0, 0.20, peak=0.6, q=1.2)
    m.wind(3200, 260, 0.75, 0.45, 0.14, 1.0, 0.08, 1.8)
    m.crackle(0.35, 0.26, 0.05, 70)
    m.room()
    return m, 0.84


def bow_charge(s):
    m = Mix(0.42, s)                                                 # un cran d'arme, puis l'energie qui monte
    m.steel(0.35, 0, 1500, 0.02)
    m.drop(95, 165, 0.60, 0.30, 0.01, 1.2, 1.8)
    m.wind(500, 3400, 0.40, 0.28, 0.01, 1.8, 0.7, 1.4)
    return m, 0.56


def bow_release(s):
    m = Mix(0.60, s)
    m.click(1.0, 0, 0.007)
    m.drop(230, 78, 1.1, 0.16, curve=9, drive=2.4)                   # la corde claque
    m.zap(1900, 190, 0.32, 0.15, 0.004, 7, 2.4)
    m.wind(6800, 900, 0.85, 0.40, 0.006, 0.9, 0.05, 1.8)             # la fleche file
    m.room()
    return m, 0.84


def bow_burst(s):
    m = Mix(1.4, s)
    m.click(1.3, 0, 0.012)
    m.drop(145, 30, 1.4, 0.75, curve=5, drive=2.8)
    m.zap(2300, 70, 0.60, 0.35, 0, 8, 3.4)
    m.wind(5600, 200, 1.15, 0.95, 0.004, 0.7, 0.02, 2.4)
    m.crackle(0.55, 0.55, 0.06, 110)                                 # les eclats retombent
    m.room()
    return m, 0.94


SOUNDS = [scepter_cast, scepter_heavy, scepter_hit, scepter_heal, scepter_wave, sword_hit, sword_element,
          sword_thunder, glaive_hit, glaive_cull, glaive_dash, bow_charge, bow_release, bow_burst]
VARIANTS = {"scepter_cast": 4, "scepter_hit": 3, "bow_release": 2, "sword_hit": 3, "glaive_hit": 3, "sword_thunder": 2, "bow_burst": 2}


def make(job):
    index, seed = job
    f = SOUNDS[index]
    mix, level = f(100 * index + seed)
    mix.write(f.__name__ + ("_%d" % seed if seed else ""), level)


def register(table):
    """Inscrit ces sons dans sounds.json, sans toucher aux autres."""
    path = os.path.join(ROOT, "sounds.json")
    with open(path, encoding="utf-8") as fh:
        known = json.load(fh)
    known.update(table)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(known, fh, indent=2)
        fh.write("\n")


def main():
    os.makedirs(os.path.join(ROOT, "sounds/weapon"), exist_ok=True)
    jobs = [(i, v) for i, f in enumerate(SOUNDS) for v in range(VARIANTS.get(f.__name__, 1))]
    with ProcessPoolExecutor(6) as pool:
        list(pool.map(make, jobs))
    table = {}
    for f in SOUNDS:
        name = f.__name__
        table["weapon." + name] = {"subtitle": "subtitles.emeraldweapons.weapon", "sounds": [
            "emeraldweapons:weapon/" + name + ("_%d" % v if v else "") for v in range(VARIANTS.get(name, 1))]}
    register(table)
    print("%d sons, %d fichiers" % (len(SOUNDS), len(jobs)))


if __name__ == "__main__":
    main()
