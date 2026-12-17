#!/usr/bin/env python3
"""Gera os icones 16x16 das colecoes de criadores (fan-made). Desenhos originais, feitos so com formas simples e a paleta
de cada colecao: nenhum logotipo, skin ou arte oficial de criador e usado ou imitado."""
import json, math, os, sys
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
OUT = os.path.join(ROOT, "src/main/resources/assets/celularcraft/textures/gui/cosmetic")
CAT = os.path.join(ROOT, "common/src/main/resources/data/celularcraft/cosmetics/catalog.json")

PAL = {  # (principal, destaque, escuro, brilho)
    "judelow":   ((0x5B, 0x7C, 0xFF), (0x7C, 0xE8, 0xFF), (0x1E, 0x24, 0x66), (0xFF, 0xFF, 0xFF)),
    "wemmbu":    ((0xF2, 0x9B, 0x1D), (0xE0, 0x50, 0x1A), (0x6B, 0x2A, 0x08), (0xFF, 0xE9, 0x8A)),
    "sharpness": ((0xC9, 0xD1, 0xD9), (0xD1, 0x24, 0x3A), (0x3A, 0x40, 0x4A), (0xFF, 0xFF, 0xFF)),
}

class Cv:
    def __init__(s): s.im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    def p(s, x, y, c, a=255):
        x, y = int(round(x)), int(round(y))
        if 0 <= x < 16 and 0 <= y < 16: s.im.putpixel((x, y), c + (a,))
    def line(s, x0, y0, x1, y1, c):
        n = int(max(abs(x1 - x0), abs(y1 - y0))) * 2 + 1
        for i in range(n + 1):
            t = i / n; s.p(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, c)
    def ring(s, cx, cy, rx, ry, c, steps=48, a0=0, a1=2 * math.pi):
        for i in range(steps + 1):
            a = a0 + (a1 - a0) * i / steps; s.p(cx + math.cos(a) * rx, cy + math.sin(a) * ry, c)
    def rect(s, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1): s.p(x, y, c)

def outline(cv, dark):
    src = cv.im.copy()
    for y in range(16):
        for x in range(16):
            if src.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and src.getpixel((nx, ny))[3] > 0:
                        cv.im.putpixel((x, y), dark + (255,)); break

def star(cv, cx, cy, r, c):
    for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)): cv.p(cx + dx * r // 1 * 0 + dx, cy + dy, c)
    cv.p(cx + 2, cy, c); cv.p(cx - 2, cy, c); cv.p(cx, cy + 2, c); cv.p(cx, cy - 2, c)

def draw(col, slot, shape):
    m, a, d, b = PAL[col]
    cv = Cv()
    if slot == "trail":
        if shape == "stars":
            for (x, y, c) in ((3, 12, m), (6, 8, a), (9, 11, b), (11, 5, m), (13, 8, a), (7, 3, b)): cv.p(x, y, c); cv.p(x + 1, y, c); cv.p(x, y + 1, c); cv.p(x - 1, y, c); cv.p(x, y - 1, c)
        elif shape == "ribbon":
            for x in range(1, 15):
                y = 8 + 3 * math.sin(x * 0.7); cv.p(x, y, m); cv.p(x, y + 1, a); cv.p(x, y - 1, b if x % 3 == 0 else m)
        else:  # zigzag
            pts = [(1, 12), (4, 5), (7, 12), (10, 5), (14, 11)]
            for (x0, y0), (x1, y1) in zip(pts, pts[1:]): cv.line(x0, y0, x1, y1, m); cv.line(x0, y0 + 1, x1, y1 + 1, a)
    elif slot == "aura":
        if shape == "pillar":
            for y in range(1, 15):
                cv.p(7, y, m); cv.p(8, y, a)
                if y % 3 == 0: cv.p(5, y, a); cv.p(10, y, m)
                if y % 4 == 1: cv.p(4, y, b); cv.p(11, y, b)
        elif shape == "pulse":
            cv.ring(8, 8, 2, 2, b); cv.ring(8, 8, 4.5, 4.5, m); cv.ring(8, 8, 6.8, 6.8, a)
        else:  # embers / cocoon
            for (x, y, c) in ((4, 12, m), (6, 7, a), (10, 10, m), (11, 4, a), (8, 14, b), (3, 5, b), (13, 8, b)): cv.p(x, y, c); cv.p(x, y - 1, c)
    elif slot == "halo":
        if shape == "star":
            cv.ring(8, 8, 6, 3, a)
            for k in range(6):
                ang = k * math.pi / 3; cv.line(8, 8, 8 + math.cos(ang) * 6, 8 + math.sin(ang) * 6 * 0.5, m)
            cv.p(8, 8, b)
        elif shape == "crown":
            cv.rect(3, 9, 12, 11, m); cv.rect(3, 11, 12, 11, a)
            for x in (3, 6, 9, 12): cv.p(x, 8, m); cv.p(x, 7, b); cv.p(x, 6, b) if x in (6, 9) else None
        else:  # double
            cv.ring(8, 8, 6, 3, m); cv.ring(8, 8, 3.5, 1.8, a); cv.p(8, 8, b)
    elif slot == "wings":
        sides = (-1, 1)
        for sd in sides:
            def X(v): return 8 + sd * v
            if shape == "angel":
                for t in range(0, 8):
                    cv.line(X(1), 9, X(2 + t * 0.6), 2 + t * 0.4 - (t > 4) * 0, m)
                for y in range(3, 10): cv.p(X(2 + (y - 3)), y + 2, a); cv.p(X(1.5 + (y - 3) * 0.6), y, b if y % 2 else m)
            elif shape == "shard":
                for tx, ty in ((7, 1), (7, 4), (6, 7), (4, 10)):
                    cv.line(X(1), 11, X(tx), ty, m); cv.p(X(tx), ty, b)
                cv.line(X(1), 11, X(5), 3, a)
            elif shape == "flame":
                for k in range(0, 7):
                    y = 11 - k * 1.2; cv.p(X(1 + k), y, m); cv.p(X(1 + k), y + 1, a); cv.p(X(1 + k), y - 1, b if k % 2 else a)
                cv.p(X(7), 3, b)
            else:
                cv.line(X(1), 9, X(7), 4, m); cv.line(X(1), 10, X(6), 12, a)
        cv.p(7, 9, d); cv.p(8, 9, d); cv.p(7, 10, d); cv.p(8, 10, d)
    elif slot == "orbit":
        if shape == "comet":
            cv.ring(8, 8, 6, 6, a, a0=0.2, a1=2.2); cv.ring(8, 8, 6, 6, m, a0=2.2, a1=3.4)
            for x, y in ((13, 11), (12, 12), (14, 10)): cv.p(x, y, b)
            cv.p(13, 11, b)
        elif shape == "figure8":
            for i in range(60):
                t = i / 60 * 2 * math.pi
                dd = 1 + math.sin(t) ** 2
                cv.p(8 + 6.5 * math.cos(t) / dd, 8 + 5.5 * math.sin(t) * math.cos(t) / dd * 1.5, m if i % 3 else a)
            cv.p(8, 8, b)
        else:  # helix
            for i in range(40):
                t = i / 40 * 2 * math.pi * 1.5
                cv.p(2 + i * 0.3, 8 + 4.5 * math.sin(t), m); cv.p(2 + i * 0.3, 8 + 4.5 * math.sin(t + math.pi), a)
            cv.p(8, 8, b)
    elif slot == "special":
        if shape == "meteor":
            cv.line(2, 2, 12, 12, a)
            cv.line(1, 4, 10, 13, m)
            cv.rect(11, 11, 13, 13, b); cv.p(10, 10, m)
            for x, y in ((6, 3), (13, 4), (3, 9)): cv.p(x, y, b)
        elif shape == "vortex":
            for i in range(50):
                t = i / 50; ang = t * math.pi * 5
                cv.p(8 + math.cos(ang) * (1 + 6 * t), 3 + t * 10, m if i % 2 else a)
            cv.p(8, 13, b)
        else:  # nova
            for k in range(8):
                ang = k * math.pi / 4; cv.line(8 + math.cos(ang) * 2, 8 + math.sin(ang) * 2, 8 + math.cos(ang) * 6.5, 8 + math.sin(ang) * 6.5, m if k % 2 else a)
            cv.rect(7, 7, 8, 8, b)
    outline(cv, d)
    return cv.im

def main():
    cat = json.load(open(CAT, encoding="utf-8"))
    n = 0
    for it in cat["items"]:
        if it["collection"] in PAL:
            draw(it["collection"], it["slot"], it["shape"]).save(os.path.join(OUT, it["id"] + ".png")); n += 1
    print("icones gerados:", n)

if __name__ == "__main__":
    main()
