#!/usr/bin/env python3
"""
DECOUPER UNE AILE PEINTE LE LONG DE SES PROPRES PLUMES (cahier §123).

« Il faut quelque chose de vivant et pas juste une image statique [...] mais pas plume par plume comme avant,
c'etait catastrophique. » En octobre, des plumes GENERIQUES etaient assemblees : elles ne s'emboitaient pas. Ici
rien n'est ajoute : la peinture est coupee la ou elle dessine deja ses plumes, et les morceaux, au repos, la
recomposent exactement.

L'axe de chaque plume (de sa base a sa pointe, en pour cent de l'image) est releve a l'oeil, ci-dessous. Une
inondation part de tous les axes a la fois et s'arrete aux contours peints (ligne de partage des eaux). Les
eclats detaches de l'aile sont trouves tout seuls.

    python tools/wing_pieces.py [--apercu DOSSIER] [apparence...]
"""
import heapq
import json
import math
import os
import sys

from PIL import Image, ImageFilter

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    "src/main/resources/assets/emeraldweapons/textures/wings")
SIZE = 512
STATIONS = 8

# la racine de chaque peinture (WingSkin.rootU / rootV)
ROOTS = {
    'prismatiques': (0.14, 0.85), 'rubis': (0.15, 0.85), 'aurore': (0.15, 0.87),
    'pierres_precieuses': (0.12, 0.80), 'braise': (0.16, 0.85), 'tempete': (0.16, 0.84),
    'emeraude': (0.17, 0.85), 'obscures': (0.12, 0.85), 'givre': (0.16, 0.83),
    'papillon': (0.21, 0.79), 'souverain_astral': (0.18, 0.87),
}

# l'ornement de l'omoplate, qui ne bouge pas, puis les plumes
PIECES = {
    "braise": ([[(5, 93), (8, 85), (15, 77), (19.5, 66), (22.5, 59)], [(10, 84), (16, 79)]], [
        (68, 33, 92, 9), (54, 38, 66, 22), (36, 50, 52, 26), (25, 57, 30, 47), (48, 54, 65, 40), (63, 45, 91, 38),
        (56, 60, 79, 57.5), (32, 63, 45, 52), (32, 55, 38, 51.5), (26.5, 60, 30.5, 55), (27, 70, 39, 64.5),
        (22.5, 65, 24.5, 61), (42, 62.5, 49, 59), (39, 69.5, 48, 67.5), (50, 68.5, 61, 70), (32, 74.5, 41, 72),
        (42, 76, 52.5, 82.5), (33, 80, 44, 87.5), (30, 85, 39.5, 96), (23.5, 87, 27.5, 94.5), (18, 87, 21.5, 93),
        (15.5, 87, 16.3, 92), (21.5, 70, 24.5, 66.5), (23.5, 74, 25.5, 71), (26, 76, 31, 74.5), (19, 77, 21.5, 73),
        (21, 78.5, 24.5, 77), (22, 81, 27, 79.5), (25, 83, 29, 86.5), (28, 79, 34.5, 79.5), (20, 83, 23, 85),
        (44, 48, 53, 43)]),
    "prismatiques": ([[(5, 90), (8, 82), (12, 75), (16, 66), (17, 59)], [(8, 82), (15, 80)]], [
        (62, 32, 94, 6), (48, 37, 71, 13), (33, 45, 50, 21), (21, 52, 29, 36), (37, 51, 56, 35), (58, 43, 70, 34),
        (56, 48, 90, 33), (45, 60, 63, 50), (54, 62, 80, 54), (24, 60, 33, 50), (32, 64, 39, 56.5), (23, 70, 30, 66),
        (33, 69, 45.5, 64), (45, 72, 58, 69.3), (25, 75, 32, 73), (32, 76, 42, 74.5), (42, 78, 52, 78.7),
        (24, 79, 30.5, 81), (35, 80, 42.5, 82.5), (29, 83, 35, 86), (25, 86, 33.5, 95), (19, 81, 26.5, 88),
        (17, 84, 22, 90), (15, 86, 19, 94), (12.5, 86, 12.5, 91), (10, 86, 9.7, 90), (19, 69, 22.5, 66.5),
        (17.5, 72.5, 22, 71), (18, 76, 22.5, 75.2), (29, 86, 32, 88)]),
    "rubis": ([[(5, 90), (8, 82), (14, 74), (16, 66), (18, 57)], [(9, 81), (15, 78)]], [
        (66, 28, 96, 3), (47, 40, 73, 10), (33, 45, 52, 19), (21, 54, 31, 34), (37, 52, 55, 37), (55, 46, 75, 34),
        (56, 48, 92, 31), (44, 60, 62, 50.5), (53, 63, 80, 54.5), (23, 62, 34.5, 49.5), (32, 64, 40, 57), (33, 69, 46, 63),
        (45, 72, 57, 69.3), (24, 70, 29.5, 66.5), (25, 75, 31, 72), (32, 76, 44, 74.5), (40, 78, 48.5, 79.5),
        (21, 79, 30.5, 79), (28, 80, 34.5, 82), (34, 81, 41.5, 84.5), (20, 81, 27, 88), (26, 85, 37, 97),
        (17, 82, 22, 90), (14.5, 86, 21, 94.5), (13, 82, 18, 83.5), (10, 85, 12.3, 90.5), (17, 69, 20.5, 62),
        (20, 68.5, 24.5, 65), (19, 73, 23.5, 71)]),
    "aurore": ([[(6, 93), (8, 85), (14, 78), (18.5, 70), (19, 63), (21.5, 56)], [(12, 83), (17, 78), (15, 71)]], [
        (56, 38, 96, 6), (36, 46, 58, 22), (24, 58, 45, 45), (30, 55, 54, 45), (24, 68, 52, 55), (54, 58, 80, 44),
        (45, 64, 68, 60), (42, 67, 60, 67), (28, 71, 42, 68), (48, 77, 59, 72), (24, 75, 44, 77), (24, 79, 34, 81),
        (31, 83, 40, 91), (34, 82, 46, 84), (22, 84, 32, 96), (16, 85, 22, 96), (13, 87, 13, 95), (10, 88, 9.5, 93),
        (19, 73, 24, 65), (19, 83, 22.5, 88)]),
    "pierres_precieuses": ([[(4, 91), (7, 83), (12, 77), (18, 72), (24, 70)], [(10, 74), (12, 63), (18, 56)], [(20, 60), (28, 50), (28, 43), (33, 34)], [(29, 72), (28, 80)]], [
        (80, 27, 95.5, 5), (62, 33, 81, 16), (54, 27, 71, 13), (60, 16, 76, 6), (72, 17, 81, 10.5), (45, 34, 59, 15),
        (37, 39, 46.5, 20), (30, 47, 34.5, 34), (42, 46, 63, 26), (75, 41, 90, 24), (53, 48, 78, 31), (31, 54, 43, 38),
        (36, 57, 55, 43), (66, 53, 88, 38.5), (48, 56, 71, 46), (54, 58, 75, 57), (31, 59, 37, 53), (22, 60, 28, 51),
        (21, 68, 28, 62), (11, 74, 17, 61), (17, 74, 23, 83.5), (22, 71, 28.5, 77), (18, 83, 29, 94),
        (33, 63, 43, 69), (36, 62, 53, 67.5), (50, 63.5, 70, 76), (34, 70, 47, 84), (43, 67, 61, 81.5), (58, 75, 85, 82.5),
        (35, 76, 41.5, 90), (42, 82, 52.5, 94), (47, 77, 78, 97), (4.5, 88, 8, 81), (6, 77, 8, 71)]),
    "tempete": ([[(5, 91), (6, 86), (11, 80), (17, 75), (19, 68), (18, 62)], [(10, 84), (17, 78)]], [
        (74, 26, 98, 2), (64, 33, 88, 19), (57, 33, 73, 9), (41, 42, 51, 24), (31, 48, 50, 27), (21, 57, 29, 39),
        (51, 40, 60, 23), (41, 47, 54, 37), (52, 53, 71, 35.5), (62, 46, 94, 31.5), (34, 60, 50, 45.5), (28, 58, 37, 49),
        (58, 62, 81, 54), (50, 58, 65, 54), (28, 68, 38, 58), (41, 66, 54, 58), (28, 73, 40.5, 67), (43, 70, 55, 66.5),
        (42, 76, 60, 73.5), (28, 77, 39, 74), (22, 66, 26.5, 60), (20, 76, 26.5, 69.5), (21, 79, 31, 78), (17, 80.5, 28.5, 80),
        (30, 80, 50.5, 86.5), (24, 83, 37, 94), (18, 85, 24.5, 96), (14.5, 85, 18, 91), (17, 82, 24, 86.5)]),
    "emeraude": ([[(6, 92), (9, 85), (12, 78), (18, 73), (24, 66), (24, 58)], [(12, 82), (19, 79)], [(23, 62), (27, 50), (30, 46)]], [
        (68, 33, 98, 4), (53, 41, 67.5, 21), (41, 48, 51, 30), (31, 52, 39, 36), (45, 59, 60, 44), (62, 48, 94, 30.5),
        (33, 64, 43, 52), (51, 64, 81, 53.5), (31, 56, 36, 50), (45, 48, 66, 34), (41, 68, 55, 65), (30, 71, 38, 67),
        (48, 71, 61, 74.5), (28, 77, 37, 74.5), (37, 72, 45, 75), (36, 78, 49, 85), (30, 80, 41, 90), (27, 77, 32, 80),
        (24, 82, 33, 93.5), (20, 84, 24.5, 95), (19, 81, 26.5, 88), (16, 85, 18.5, 89), (14, 86, 15, 89.5),
        (26, 65, 29, 58), (28, 67, 32, 62), (21, 77, 24.5, 73)]),
    "obscures": ([[(3, 95), (5, 88), (9, 83), (14, 79), (26, 69), (30, 62), (34, 46), (37, 42)], [(37, 42), (48, 32), (58, 19), (70, 13), (83, 6), (92, 3), (99, 12)],
            [(37, 42), (49, 36), (60, 32), (73, 30.5), (84, 32), (92, 35), (98, 45)], [(37, 42), (44, 44), (56, 47), (67, 50), (79, 58), (82, 65), (82, 71)],
            [(37, 42), (42, 51), (49, 64), (52, 75), (54, 83), (53, 90), (49, 95)], [(8, 89), (11, 92)]], [
        (52, 31, 82, 20), (48, 39, 80, 43), (43, 47, 64, 58), (36, 52, 45, 73), (20, 78, 34, 75), (16, 83, 28, 92)]),
    "givre": ([[(2, 94), (6, 87), (10, 80), (14, 80), (22, 73), (27, 65)], [(35, 67), (38, 60), (44, 53)], [(39, 67), (43, 65)], [(20, 57), (24, 53)], [(17, 82), (19, 79)]], [
        (68, 41, 98, 4), (68, 48, 88, 34), (52, 48, 66, 33), (48, 55, 64, 43), (47, 59, 62, 52), (56, 58, 79, 58), (50, 63, 64, 59.5),
        (57, 37, 65, 21), (47, 48, 55, 32), (30, 62, 45, 43), (28, 68, 37, 60), (32, 71, 39, 65), (48, 66, 62, 71.5), (41, 70, 47, 74),
        (39, 37, 51, 20), (49, 24, 59.5, 9), (31, 45, 38.5, 28), (29, 49, 37, 36), (39, 39, 47, 33.5), (30, 51, 37, 47), (25, 53, 30, 55),
        (25, 76, 42, 78), (28, 79, 45, 87), (24, 80, 36, 90), (22, 82, 30, 88), (18, 84, 21, 93), (15, 85, 17, 92), (45, 80, 59, 94),
        (16, 74, 27, 58), (25, 74, 34.5, 73), (12, 82, 19, 75), (69, 31, 71, 25), (90, 28, 95, 20), (71, 55, 76, 53)]),
    "papillon": ([[(10, 73), (14, 70), (18, 67), (16, 64)], [(12, 74), (18, 76), (18, 81)], [(16, 72), (20, 72)]], [
        (16, 70, 95, 4), (16, 72, 48, 90)]),
    "souverain_astral": ([[(8, 96), (11, 88), (16, 84), (21, 80), (24, 74)], [(14, 84), (18, 78)], [(16, 88), (21, 86), (25, 83)]], [
        (62, 32, 75.5, 6), (66, 34, 77.5, 16), (57, 40, 74, 28), (55, 32, 66.5, 14), (46, 44, 58, 28), (40, 46, 47.5, 33),
        (50, 46, 64, 31), (47, 50, 59, 39), (76, 36, 93.5, 14), (62, 44, 84, 24), (80, 40, 95.5, 27), (72, 48, 90, 39), (56, 50, 76, 40),
        (62, 56, 84, 51), (58, 60, 70, 61), (42, 58, 53, 49), (43, 63, 55, 57), (37, 53, 42, 47.5), (34, 58, 36, 49), (32, 70, 38, 60),
        (42, 71, 59, 66), (58, 70, 69, 66), (62, 73, 89, 65), (60, 78, 82, 76), (44, 73, 64, 81), (41, 78, 49, 83), (38, 80, 46, 87),
        (46, 84, 62, 93), (33, 83, 45, 96), (26, 85, 33, 95), (22, 88, 25.5, 97), (30, 75, 39, 71), (23, 73, 28, 65), (26, 72, 31, 67),
        (29, 80, 36.5, 78), (28, 82, 36.5, 81), (58, 64, 54, 63), (31, 82, 36, 92)]),
}


def segment(name):
    """(grille des morceaux, nombre de plumes) : 0 le vide, 1 l'ornement, 2.. les plumes, puis les eclats."""
    im = Image.open(os.path.join(ROOT, name + ".png")).convert("RGBA").resize((SIZE, SIZE), Image.LANCZOS)
    n = SIZE
    alpha = list(im.getchannel("A").get_flattened_data())
    # le contour : la plus forte variation des trois couleurs, plus un peu de la noirceur des creux
    soft = im.convert("RGB").filter(ImageFilter.GaussianBlur(1.0))
    bands = [list(b.get_flattened_data()) for b in soft.split()]
    edge = [0.0] * (n * n)
    for y in range(1, n - 1):
        for x in range(1, n - 1):
            i = y * n + x
            g = max(math.hypot(b[i + 1] - b[i - 1], b[i + n] - b[i - n]) for b in bands)
            edge[i] = g
    # la matiere d'un seul tenant : la plus grande est l'aile, les autres sont des eclats
    comp = [0] * (n * n)
    sizes = [0]
    for s in range(n * n):
        if alpha[s] > 40 and not comp[s]:
            comp[s] = len(sizes)
            todo, count = [s], 0
            while todo:
                i = todo.pop()
                count += 1
                x, y = i % n, i // n
                for j, ok in ((i - 1, x > 0), (i + 1, x < n - 1), (i - n, y > 0), (i + n, y < n - 1)):
                    if ok and alpha[j] > 40 and not comp[j]:
                        comp[j] = comp[s]
                        todo.append(j)
            sizes.append(count)
    body = max(range(1, len(sizes)), key=lambda k: sizes[k])
    label = [0] * (n * n)
    far = [0.0] * (n * n)                                  # la distance a l'axe d'ou vient l'inondation
    heap, order = [], 0

    def seed(x0, y0, x1, y1, k):
        nonlocal order
        steps = int(max(abs(x1 - x0), abs(y1 - y0)) / 100 * n * 2) + 1
        for t in range(steps + 1):
            x = int((x0 + (x1 - x0) * t / steps) / 100 * n)
            y = int((y0 + (y1 - y0) * t / steps) / 100 * n)
            i = min(n - 1, y) * n + min(n - 1, x)
            if comp[i] == body and not label[i]:
                label[i] = k
                heapq.heappush(heap, (0.0, order, i))
                order += 1

    root, spines = PIECES[name]
    for line in root:
        for a, b in zip(line, line[1:]):
            seed(*a, *b, 1)
    for k, sp in enumerate(spines):
        seed(*sp, k + 2)
    while heap:
        h, _, i = heapq.heappop(heap)
        x, y = i % n, i // n
        for j, ok in ((i - 1, x > 0), (i + 1, x < n - 1), (i - n, y > 0), (i + n, y < n - 1)):
            if ok and comp[j] == body and not label[j]:
                label[j] = label[i]
                far[j] = far[i] + 1
                # le contour d'abord ; a contour egal, l'axe le plus proche
                heapq.heappush(heap, (max(h, edge[j] + far[j] * 0.35), order, j))
                order += 1
    feathers = len(spines)
    if name == "papillon":
        # deux ailes par cote, et la touffe de l'omoplate : la coupe suit le jour peint entre elles
        for i in range(n * n):
            if comp[i] == body:
                x, y = i % n / n, i // n / n
                split = 0.70 - 0.045 * min(1, max(0, (x - 0.18) / 0.12))
                label[i] = 1 if math.hypot(x - 0.15, y - 0.72) < 0.085 else 2 if y < split else 3
    k = feathers + 2
    for c in range(1, len(sizes)):
        if c != body and sizes[c] >= 14:
            for i in range(n * n):
                if comp[i] == c:
                    label[i] = k
            k += 1
    return im, label, feathers, k - feathers - 2


MATERIAL = {"braise": "flamme", "prismatiques": "cristal", "rubis": "cristal", "emeraude": "cristal", "pierres_precieuses": "cristal",
            "aurore": "voile", "tempete": "plume", "givre": "plume", "souverain_astral": "plume", "obscures": "membrane", "papillon": "lobe"}


def trim(name, label, feathers):
    """
    COUPER LES FILAMENTS (le joueur : « on dirait des pattes de sauterelle »). Une boucle de flamme ou une vrille
    peinte au bout d'une plume devenait, une fois la plume animee, une longue patte. On retire de chaque plume ce qui
    est mince ET loin de son axe ; la pointe, elle, est sur l'axe : elle reste.
    """
    n = SIZE
    # le corps de l'aile entiere, sans rien de mince : dedans, on ne touche a rien (sinon on y ouvrirait des trous)
    body = Image.new("L", (n, n), 0)
    body.putdata([255 if 0 < v < feathers + 2 else 0 for v in label])
    core = body.filter(ImageFilter.GaussianBlur(6)).point(lambda a: 255 if a > 170 else 0).filter(ImageFilter.MaxFilter(13)).get_flattened_data()
    for k in range(2, feathers + 2):
        x0, y0, x1, y1 = [v / 100 * n for v in PIECES[name][1][k - 2]]
        dx, dy = x1 - x0, y1 - y0
        long2 = dx * dx + dy * dy
        size = math.sqrt(long2)
        for i, v in enumerate(label):
            if v == k and not core[i]:
                x, y = i % n - x0, i // n - y0
                t = (x * dx + y * dy) / long2
                off = abs(x * dy - y * dx) / size
                if t < 0.2 or t > 1.14 or off > max(5.0, 0.16 * size * (1.25 - t)):
                    label[i] = 0
    # ce qui s'est detache tombe aussi
    seen = bytearray(n * n)
    parts = []
    for s in range(n * n):
        if 0 < label[s] < feathers + 2 and not seen[s]:
            part, todo = [], [s]
            seen[s] = 1
            while todo:
                a = todo.pop()
                part.append(a)
                for q in (a - 1, a + 1, a - n, a + n):
                    if 0 <= q < n * n and not seen[q] and 0 < label[q] < feathers + 2:
                        seen[q] = 1
                        todo.append(q)
            parts.append(part)
    parts.sort(key=len)
    for part in parts[:-1]:
        for a in part:
            label[a] = 0
    return label


def pieces(name, label, feathers, shards):
    """Les morceaux : base, axe, longueur, et largeur de part et d'autre de l'axe a chaque station."""
    n = SIZE
    pixels = {}
    for i, k in enumerate(label):
        if k:
            pixels.setdefault(k, []).append((i % n + 0.5, i // n + 0.5))
    out = []
    root_u, root_v = ROOTS[name]
    for k in sorted(pixels):
        pts = pixels[k]
        if len(pts) < 24:
            continue
        kind = 0 if k == 1 else 1 if k < feathers + 2 else 2
        if kind == 1:
            x0, y0, x1, y1 = [v / 100 * n for v in PIECES[name][1][k - 2]]
            dx, dy = x1 - x0, y1 - y0
        elif kind == 0:
            x0, y0 = root_u * n, root_v * n
            dx, dy = 1, -1.6
        else:                                              # un eclat : son grand axe, depuis son milieu
            x0 = sum(p[0] for p in pts) / len(pts)
            y0 = sum(p[1] for p in pts) / len(pts)
            xx = sum((p[0] - x0) ** 2 for p in pts)
            yy = sum((p[1] - y0) ** 2 for p in pts)
            xy = sum((p[0] - x0) * (p[1] - y0) for p in pts)
            a = 0.5 * math.atan2(2 * xy, xx - yy)
            dx, dy = math.cos(a), math.sin(a)
            if dy > 0:
                dx, dy = -dx, -dy
        norm = math.hypot(dx, dy)
        dx, dy = dx / norm, dy / norm
        loc = [((x - x0) * dx + (y - y0) * dy, -(x - x0) * dy + (y - y0) * dx) for x, y in pts]
        s0, s1 = min(p[0] for p in loc) - 1, max(p[0] for p in loc) + 1
        lo, hi = [1e9] * (STATIONS + 1), [-1e9] * (STATIONS + 1)
        for a, b in loc:                                   # chaque pixel elargit les deux stations qui l'encadrent
            f = (a - s0) / (s1 - s0) * STATIONS
            for q in (int(f), min(STATIONS, int(f) + 1)):
                lo[q], hi[q] = min(lo[q], b - 1), max(hi[q], b + 1)
        for q in range(STATIONS + 1):
            if lo[q] > hi[q]:
                lo[q] = hi[q] = 0
        out.append(dict(k=k, kind=kind, x0=x0, y0=y0, dx=dx, dy=dy, s0=s0, s1=s1, lo=lo, hi=hi, c0=min(lo), c1=max(hi)))
    return out


def billow(label, feathers):
    """Une membrane tendue entre des os (29 x 29) : de combien chaque point peut gonfler, et son panneau."""
    n = SIZE
    far = [0 if 2 <= k < feathers + 2 else None for k in label]
    todo = [i for i, k in enumerate(label) if not 2 <= k < feathers + 2]
    seen = bytearray(n * n)
    for i in todo:
        seen[i] = 1
        far[i] = 0
    # une nappe s'accroche aux os (l'ornement), pas a son bord libre
    todo = [i for i in todo if label[i] == 1]
    seen = bytearray(1 if 2 > k or k >= feathers + 2 else 0 for k in label)
    step = 0
    while todo:
        step += 1
        nxt = []
        for i in todo:
            for j in (i - 1, i + 1, i - n, i + n):
                if 0 <= j < n * n and not seen[j]:
                    seen[j] = 1
                    far[j] = step
                    nxt.append(j)
        todo = nxt
    best = {}
    for i, k in enumerate(label):
        best[k] = max(best.get(k, 1), far[i] or 0)
    out = []
    for a in range(29):
        for b in range(29):
            i = min(n - 1, b * n // 28) * n + min(n - 1, a * n // 28)
            k = label[i]
            out.append([round((far[i] or 0) / best[k], 3), k] if 2 <= k < feathers + 2 else [0, 0])
    return out


def bake(name, label, parts, folder, feathers):
    """La planche : chaque morceau redresse, seul dans son rectangle ; son lisere ; et la sous-couche assombrie."""
    n = SIZE
    paint = Image.open(os.path.join(ROOT, name + ".png")).convert("RGBA")
    up = 1024
    full = paint.resize((up, up), Image.LANCZOS)
    f = up / n
    solid = Image.new("L", (n, n), 0)
    solid.putdata([255 if k else 0 for k in label])
    inner = solid.filter(ImageFilter.GaussianBlur(n / 130)).point(lambda a: max(0, min(255, int((250 - a) * 2.2))))
    rim = Image.new("RGBA", (n, n), (255, 255, 255, 0))
    rim.putalpha(Image.composite(inner, Image.new("L", (n, n), 0), solid))
    edge = rim.getchannel("A").get_flattened_data()
    count = {}
    for k, a in zip(label, edge):
        if a > 90:
            count[k] = count.get(k, 0) + 1
    boxes = sorted(((math.ceil((p["s1"] - p["s0"]) * f) + 6, math.ceil((p["c1"] - p["c0"]) * f) + 6, i) for i, p in enumerate(parts)),
                   key=lambda b: -b[1])
    side = 1024
    while True:                                            # des etageres : les plus hauts d'abord
        x = y = row = 0
        ok = True
        for w, h, i in boxes:
            if x + w > side:
                x, y, row = 0, y + row, 0
            parts[i]["at"] = (x + 3, y + 3)
            x, row = x + w, max(row, h)
            ok &= y + h <= side and w <= side
        if ok:
            break
        side += 256
    atlas = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    rims = Image.new("RGBA", (side, side), (255, 255, 255, 0))
    masks = {}
    for i, k in enumerate(label):
        if k:
            masks.setdefault(k, Image.new("L", (n, n), 0)).putpixel((i % n, i // n), 255)
    for p in parts:
        # deux pixels de debord, pour qu'aucun jour ne passe entre deux plumes au repos ; dans la peinture seulement
        mask = masks[p["k"]].filter(ImageFilter.MaxFilter(3)).resize((up, up), Image.BICUBIC)
        w, h = math.ceil((p["s1"] - p["s0"]) * f), math.ceil((p["c1"] - p["c0"]) * f)
        ox = p["x0"] + p["s0"] * p["dx"] - p["c0"] * p["dy"]
        oy = p["y0"] + p["s0"] * p["dy"] + p["c0"] * p["dx"]
        turn = (p["dx"], -p["dy"], ox * f, p["dy"], p["dx"], oy * f)
        cut = full.transform((w, h), Image.AFFINE, turn, Image.BICUBIC)
        cut.putalpha(Image.composite(cut.getchannel("A"), Image.new("L", (w, h), 0), mask.transform((w, h), Image.AFFINE, turn, Image.BICUBIC)))
        atlas.paste(cut, p["at"])
        rims.paste(rim.resize((up, up), Image.BICUBIC).transform((w, h), Image.AFFINE, turn, Image.BICUBIC), p["at"])
    # la sous-couche : la peinture en retrait du bord, dans l'ombre ; on la voit entre deux plumes qui s'ecartent
    shrunk = solid.filter(ImageFilter.GaussianBlur(n / 45)).point(lambda a: 255 if a > 225 else 0)
    base = paint.resize((n, n), Image.LANCZOS)
    dark = Image.merge("RGB", [c.point(lambda v: int(v * 0.55)) for c in base.convert("RGB").split()]).convert("RGBA")
    dark.putalpha(shrunk)
    if name == "obscures":                                 # d'un seul tenant : la peinture, moins ses eclats
        dark = paint.copy()
        keep = Image.new("L", (n, n), 0)
        keep.putdata([255 if k < feathers + 2 else 0 for k in label])
        keep = keep.filter(ImageFilter.MinFilter(3)).resize(paint.size, Image.BICUBIC)
        dark.putalpha(Image.composite(dark.getchannel("A"), Image.new("L", paint.size, 0), keep))
    os.makedirs(folder, exist_ok=True)
    atlas.save(os.path.join(folder, name + ".png"), optimize=True)
    rims.resize((side // 2, side // 2), Image.LANCZOS).save(os.path.join(folder, name + "_rim.png"), optimize=True)
    dark.save(os.path.join(folder, name + "_base.png"), optimize=True)
    data = [dict(kind=p["kind"], rim=int(count.get(p["k"], 0) > 25), base=[round(p["x0"] / n, 5), round(p["y0"] / n, 5)], axis=[round(p["dx"], 5), round(p["dy"], 5)],
                 along=[round(p["s0"] / n, 5), round(p["s1"] / n, 5)], lo=[round(v / n, 5) for v in p["lo"]],
                 hi=[round(v / n, 5) for v in p["hi"]], across=round(p["c0"] / n, 5),
                 at=[round(p["at"][0] / side, 6), round(p["at"][1] / side, 6)]) for p in parts]
    with open(os.path.join(folder, name + ".json"), "w", newline="\n") as fh:
        json.dump({"material": MATERIAL[name], "scale": up / side, "pieces": data,
                   **({"billow": billow(label, feathers)} if name == "obscures" else {})}, fh, separators=(",", ":"))
        fh.write("\n")
    print("   planche", side)


def main():
    args = sys.argv[1:]
    out = args.pop(args.index("--apercu") + 1) if "--apercu" in args else None
    names = [a for a in args if not a.startswith("--")] or list(PIECES)
    for name in names:
        im, label, feathers, shards = segment(name)
        if MATERIAL[name] not in ("membrane", "lobe"):
            label = trim(name, label, feathers)
        print(name, feathers, "plumes,", shards, "eclats")
        parts = pieces(name, label, feathers, shards)
        if name == "obscures":
            parts = [p for p in parts if p["kind"] == 2]
        bake(name, label, parts, os.path.join(ROOT, "pieces"), feathers)
        if out:
            import colorsys
            view = Image.new("RGB", (SIZE * 2, SIZE), (60, 64, 72))
            view.paste(im, (0, 0), im)
            for i, k in enumerate(label):
                if k:
                    x, y = i % SIZE, i // SIZE
                    side = any(0 <= x + a < SIZE and 0 <= y + b < SIZE and label[(y + b) * SIZE + x + a] != k for a, b in ((1, 0), (0, 1)))
                    r, g, b = colorsys.hsv_to_rgb(k * 0.381966 % 1, 0.65, 0.95)
                    view.putpixel((SIZE + x, y), (0, 0, 0) if side else (90, 90, 90) if k == 1 else (int(r * 255), int(g * 255), int(b * 255)))
            view.resize((1600, 800), Image.LANCZOS).save(os.path.join(out, "seg_%s.png" % name))


if __name__ == "__main__":
    main()
