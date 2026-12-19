#!/usr/bin/env python3
"""Gera src/client/java/com/celularcraft/client/PixFontData.java (fonte de pixels 6x9 para a tela do celular 3D).
Rasteriza DejaVu Sans Mono Bold sem suavizacao (licenca livre) e grava os bits. Rodar: python3 tools/gen_font.py"""
import sys, os
from PIL import Image, ImageDraw, ImageFont
FONT = None
for p in ["/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf"]:
    if os.path.exists(p): FONT = p; break
if not FONT: sys.exit("DejaVu Sans Mono nao encontrada")
CW, CH, ASC = 6, 9, 7
f = ImageFont.truetype(FONT, 10)
rows = []
chars = list(range(32, 127)) + list(range(160, 256))
for c in chars:
    im = Image.new("1", (CW, CH), 0)
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    d.text((0, -1), chr(c), font=f, fill=1)
    px = im.load()
    bits = []
    for y in range(CH):
        v = 0
        for x in range(CW):
            if px[x, y]: v |= 1 << (CW - 1 - x)
        bits.append(v)
    rows.append(bits)
out = "src/client/java/com/celularcraft/client/PixFontData.java"
with open(out, "w") as fh:
    fh.write("package com.celularcraft.client;\n\n/** GERADO por tools/gen_font.py - nao editar a mao. Fonte de pixels 6x9 (ASCII 32-126 e Latin-1 160-255). */\n")
    fh.write("final class PixFontData {\n\tprivate PixFontData() {}\n\n\tstatic final int W = %d, H = %d;\n\tstatic final String CHARS = \"%s\";\n" % (CW, CH, ",".join(str(c) for c in chars)))
    fh.write("\t/** Para cada caractere, H bytes (um por linha, 6 bits) em hexadecimal. */\n\tstatic final String BITS =\n")
    parts = ["".join("%02x" % b for b in r) for r in rows]
    for i in range(0, len(parts), 6):
        fh.write("\t\t\"" + "".join(parts[i:i+6]) + "\"" + (" +\n" if i + 6 < len(parts) else ";\n"))
    fh.write("}\n")
print("ok", len(chars), "glifos ->", out)
# previa
for s in ["Olá, mundo! 12:34 ção", "Mensagens"]:
    for y in range(CH):
        line = ""
        for ch in s:
            r = rows[chars.index(ord(ch))] if ord(ch) in chars else rows[0]
            line += "".join("#" if r[y] & (1 << (CW-1-x)) else "." for x in range(CW))
        print(line)
    print()
