#!/usr/bin/env python3
"""Gera (de forma reproduzivel) o catalogo de looks e as texturas dos modelos 3D do celular.

Saidas:
  common/src/main/resources/data/celularcraft/looks/looks.json            (catalogo; lido por PhoneLooks)
  src/main/resources/assets/celularcraft/textures/entity/phone/<capa>.png  (atlas 256x256 de cada capa)

Toda a arte e ORIGINAL (formas e paletas geradas aqui). As colecoes Judelow / Wemmbu / Sharpness sao fan-made e nao
oficiais: usam apenas paletas e temas genericos (ceu estrelado, brasas e forja, aco e cristal); nada de logos, fotos,
skins ou artes dos criadores.  Rodar na raiz do projeto:  python3 tools/gen_assets.py
"""
import json, os, random, math
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JSON_OUT = os.path.join(ROOT, "common/src/main/resources/data/celularcraft/looks/looks.json")
TEX_DIR = os.path.join(ROOT, "src/main/resources/assets/celularcraft/textures/entity/phone")

def hexc(s):
    s = s.lstrip("#"); return tuple(int(s[i:i+2], 16) for i in (0, 2, 4))

def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))

COLL = [
    # id, nome, criador (vazio = original), fan, cor
    ("classico", "Classico", "", False, "#8E8E93"),
    ("judelow", "Ceu Estrelado", "Judelow", True, "#5B4BD6"),
    ("wemmbu", "Brasa Dourada", "Wemmbu", True, "#F28C28"),
    ("sharpness", "Aco Cristalino", "Sharpness", True, "#7FA6C9"),
]

L = []  # looks
def add(i, cat, coll, name, cols, motif="", model="standard", unlock="free"):
    L.append(dict(id=i, cat=cat, coll=coll, name=name, colors=cols, motif=motif, model=model, unlock=unlock))

# ---- colecao base (original, sem criador)
add("classico_preto", "case", "classico", "Preto Classico", ["#15161A", "#3A3D46", "#8E8E93"], "plain")
add("classico_branco", "case", "classico", "Branco Gelo", ["#ECEDEF", "#B9BDC6", "#7A7F89"], "plain")
add("classico_azul", "case", "classico", "Azul Profundo", ["#1F4FA8", "#3B82F6", "#BFD9FF"], "plain", unlock="photos:3")
add("classico_vermelho", "case", "classico", "Vermelho Rubi", ["#8E1B26", "#FF453A", "#FFC9C4"], "plain", unlock="messages:5")
add("classico_menta", "case", "classico", "Menta", ["#1E6B5E", "#34D1B2", "#C8FFF1"], "plain", unlock="calls:1")
add("classico_robusta", "case", "classico", "Robusta Verde", ["#2B3A2B", "#5C7F4A", "#D2C46B"], "grid", "rugged", "photos:20")
add("classico_fina", "case", "classico", "Fina Grafite", ["#24262C", "#4C505C", "#C3C7D1"], "plain", "slim", "days:3")
add("classico_mini", "case", "classico", "Mini Coral", ["#B8453A", "#FF8A7A", "#FFE3DC"], "plain", "mini", "photos:8")
add("classico_maxi", "case", "classico", "Maxi Ciano", ["#0E5A6B", "#2BC4DE", "#D2F6FF"], "plain", "maxi", "messages:15")
add("classico_retro", "case", "classico", "Tijolao Retro", ["#3A3A32", "#A39E83", "#E8E2C0"], "grid", "retro", "calls:3")
add("classico_pro", "case", "classico", "Pro Titanio", ["#2C2E33", "#9AA0AD", "#E8EAEE"], "plain", "pro", "days:5")
add("classico_icons_vidro", "icons", "classico", "Icones Vidro", ["#FFFFFF", "#FFFFFF", "#FFFFFF"], "glass")
add("classico_icons_bolha", "icons", "classico", "Icones Bolha", ["#FFFFFF", "#FFFFFF", "#FFFFFF"], "circle", unlock="messages:3")
add("classico_frame_anel", "frame", "classico", "Anel Simples", ["#FFFFFF", "#8E8E93", "#FFFFFF"], "ring")
add("classico_frame_duplo", "frame", "classico", "Anel Duplo", ["#FFD166", "#FF9F0A", "#FFFFFF"], "double", unlock="messages:10")
add("classico_st_coracao", "sticker", "classico", "Coracao", ["#FF4D6D", "#FF8FA3", "#FFFFFF"], "heart")
add("classico_st_estrela", "sticker", "classico", "Estrela", ["#FFD166", "#FF9F0A", "#FFFFFF"], "star", unlock="messages:3")
add("classico_st_sorriso", "sticker", "classico", "Sorriso", ["#FFD166", "#8A5A00", "#FFFFFF"], "smile", unlock="photos:2")

# ---- colecoes fan-made (paletas e temas genericos; nenhuma arte dos criadores)
PAL = {
    "judelow":   dict(c1="#1B1F4B", c2="#5B4BD6", c3="#F5D76E", mot="stars"),
    "wemmbu":    dict(c1="#3A1405", c2="#F28C28", c3="#FFD166", mot="embers"),
    "sharpness": dict(c1="#1D2530", c2="#7FA6C9", c3="#D1243A", mot="crystals"),
}
N = {
    "judelow": dict(case1="Noite Clara", case2="Constelacao", special="Lua Minguante", w1="Ceu Estrelado", w2="Chuva de Meteoros",
                    icons="Icones Cometa", frame="Moldura Constelacao", s1=("Estrela Cadente", "star"), s2=("Lua Sorridente", "moon"),
                    s3=("Cometa", "comet"), extra=[("Lua Mini", "mini", "photos:15"), ("Cometa Pro", "pro", "messages:40")], theme="Tema Meia-noite", fx="Estrelas Cadentes", special_model="slim", icon_shape="circle"),
    "wemmbu":    dict(case1="Brasa", case2="Ferreiro", special="Forja Dourada", w1="Forja Acesa", w2="Cinzas e Brasas",
                    icons="Icones Brasa", frame="Moldura Chama", s1=("Chama", "flame"), s2=("Bigorna", "anvil"),
                    s3=("Pepita de Ouro", "nugget"), extra=[("Tijolo de Forja", "retro", "photos:15"), ("Maxi Brasa", "maxi", "messages:40")], theme="Tema Forja", fx="Brasas Subindo", special_model="rugged", icon_shape="diamond"),
    "sharpness": dict(case1="Aco", case2="Cristal", special="Lamina", w1="Cristais", w2="Fio da Lamina",
                    icons="Icones Facetados", frame="Moldura Facetada", s1=("Cristal", "crystal"), s2=("Lamina", "blade"),
                    s3=("Brilho", "sparkle"), extra=[("Mini Lamina", "mini", "photos:15"), ("Cristal Pro", "pro", "messages:40")], theme="Tema Aco", fx="Brilho de Lamina", special_model="blade", icon_shape="diamond"),
}
for c, p in PAL.items():
    n = N[c]; cols = [p["c1"], p["c2"], p["c3"]]
    add(f"{c}_case_1", "case", c, "Capa " + n["case1"], cols, p["mot"])
    add(f"{c}_case_2", "case", c, "Capa " + n["case2"], [p["c2"], p["c1"], p["c3"]], p["mot"], "standard", "photos:10")
    add(f"{c}_case_special", "case", c, "Capa " + n["special"], [p["c1"], p["c3"], p["c2"]], p["mot"] + "+", n["special_model"], "photos:30")
    for k, (xn, xm, xu) in enumerate(n["extra"], 1):
        add(f"{c}_model_{k}", "case", c, "Modelo " + xn, [p["c1"] if k == 1 else p["c2"], p["c3"], p["c2"] if k == 1 else p["c1"]], p["mot"] + "+", xm, xu)
    add(f"{c}_wall_1", "wallpaper", c, n["w1"], cols, p["mot"])
    add(f"{c}_wall_2", "wallpaper", c, n["w2"], [p["c1"], p["c3"], p["c2"]], p["mot"] + "+", unlock="messages:20")
    add(f"{c}_icons", "icons", c, n["icons"], cols, n["icon_shape"], unlock="photos:5")
    add(f"{c}_frame", "frame", c, n["frame"], cols, p["mot"], unlock="messages:10")
    add(f"{c}_st_1", "sticker", c, n["s1"][0], cols, n["s1"][1])
    add(f"{c}_st_2", "sticker", c, n["s2"][0], cols, n["s2"][1], unlock="messages:5")
    add(f"{c}_st_3", "sticker", c, n["s3"][0], cols, n["s3"][1], unlock="calls:2")
    add(f"{c}_theme", "theme", c, n["theme"], cols, p["mot"], unlock="days:2")
    add(f"{c}_fx", "effect", c, n["fx"], cols, p["mot"], unlock="calls:3")

# ------------------------------------------------------------------ textura 256x256 por capa
W, H = 104, 186
def gradient(draw, box, top, bot, horizontal=False):
    x0, y0, x1, y1 = box
    n = (x1 - x0) if horizontal else (y1 - y0)
    for i in range(n):
        c = mix(top, bot, i / max(1, n - 1))
        if horizontal: draw.line([(x0 + i, y0), (x0 + i, y1 - 1)], fill=c)
        else: draw.line([(x0, y0 + i), (x1 - 1, y0 + i)], fill=c)

def make_texture(look):
    c1, c2, c3 = (hexc(x) for x in look["colors"])
    rnd = random.Random(look["id"])
    im = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # FRONT (0,0)-(104,186): aro metalico + vidro preto (a tela dinamica cobre a area interna)
    rim = mix(c2, (255, 255, 255), 0.25)
    d.rectangle([0, 0, W - 1, H - 1], fill=rim)
    d.rectangle([1, 1, W - 2, H - 2], fill=(10, 10, 14))
    d.rectangle([4, 9, W - 5, H - 7], fill=(4, 6, 9))
    d.rectangle([20, 3, 32, 4], fill=(40, 42, 50))          # alto-falante de chamada (fenda)
    d.rectangle([34, 3, 69, 4], fill=(30, 31, 38))
    d.ellipse([76, 2, 81, 7], fill=(14, 20, 40)); d.point((78, 4), fill=(70, 90, 160))   # camera frontal
    # BACK (104,0)-(208,186)
    bx = 104
    gradient(d, (bx, 0, bx + W, H), mix(c1, (255, 255, 255), 0.10), mix(c1, (0, 0, 0), 0.35))
    m = look["motif"].rstrip("+"); rich = look["motif"].endswith("+")
    if m == "stars":
        for _ in range(44 if rich else 26):
            x, y = bx + rnd.randint(4, W - 5), rnd.randint(30, H - 6)
            s = rnd.choice([0, 0, 1])
            d.point((x, y), fill=c3)
            if s: d.point((x + 1, y), fill=mix(c3, c1, .5)); d.point((x, y + 1), fill=mix(c3, c1, .5)); d.point((x - 1, y), fill=mix(c3, c1, .5)); d.point((x, y - 1), fill=mix(c3, c1, .5))
        d.ellipse([bx + 62, 120, bx + 90, 148], fill=mix(c3, c1, .15)); d.ellipse([bx + 70, 116, bx + 98, 144], fill=mix(c1, (0, 0, 0), .1))
    elif m == "embers":
        for _ in range(40 if rich else 24):
            x, y = bx + rnd.randint(4, W - 5), rnd.randint(40, H - 6)
            d.rectangle([x, y, x + rnd.randint(0, 1), y + rnd.randint(0, 1)], fill=mix(c2, c3, rnd.random()))
        gradient(d, (bx, H - 50, bx + W, H), mix(c1, c2, 0.0), mix(c2, c3, 0.35))
    elif m == "crystals":
        for k in range(7 if rich else 4):
            cx, cy = bx + rnd.randint(14, W - 14), rnd.randint(70, H - 20)
            r = rnd.randint(8, 18)
            d.polygon([(cx, cy - r), (cx + r // 2, cy), (cx, cy + r), (cx - r // 2, cy)], fill=mix(c2, c1, 0.55), outline=mix(c2, (255, 255, 255), 0.35))
            d.line([(cx, cy - r), (cx, cy + r)], fill=mix(c2, (255, 255, 255), 0.2))
        d.line([(bx + 8, H - 8), (bx + W - 8, H - 70)], fill=c3, width=1)
    elif m == "grid":
        for gx in range(bx + 6, bx + W, 8): d.line([(gx, 50), (gx, H - 6)], fill=mix(c1, c2, .35))
        for gy in range(50, H - 4, 8): d.line([(bx + 4, gy), (bx + W - 5, gy)], fill=mix(c1, c2, .35))
    # reflexo de vidro discreto (faixa diagonal translucida)
    ov = Image.new("RGBA", (256, 256), (0, 0, 0, 0)); od = ImageDraw.Draw(ov)
    od.polygon([(bx + 60, 0), (bx + 82, 0), (bx + 20, H), (bx, H), (bx, H - 22)], fill=(255, 255, 255, 22))
    im = Image.alpha_composite(im, ov); d = ImageDraw.Draw(im)
    d.rectangle([bx, 0, bx + W - 1, H - 1], outline=mix(c2, (255, 255, 255), 0.3))
    # BORDAS
    gradient(d, (208, 0, 232, 24), mix(c2, (255, 255, 255), .35), mix(c2, (0, 0, 0), .35), True)   # lateral
    gradient(d, (232, 0, 256, 24), mix(c2, (255, 255, 255), .25), mix(c2, (0, 0, 0), .25), True)   # topo
    gradient(d, (208, 24, 256, 48), mix(c2, (255, 255, 255), .2), mix(c2, (0, 0, 0), .3), True)    # base
    d.rectangle([226, 33, 237, 38], fill=(8, 8, 10))                                               # porta USB-C
    for i in range(6): d.rectangle([211 + i * 2, 34, 211 + i * 2, 37], fill=(10, 10, 12))           # alto-falante
    for i in range(6): d.rectangle([241 + i * 2, 34, 241 + i * 2, 37], fill=(10, 10, 12))
    # LENTE, PLACA, BOTAO, FLASH
    d.rectangle([208, 48, 231, 71], fill=(6, 8, 12)); d.ellipse([209, 49, 230, 70], fill=(14, 18, 30), outline=(46, 52, 70))
    d.ellipse([213, 53, 218, 58], fill=(70, 80, 140)); d.point((222, 64), fill=(120, 60, 160))
    gradient(d, (232, 48, 256, 72), (52, 54, 62), (28, 29, 34)); d.rectangle([232, 48, 255, 71], outline=(70, 72, 82))
    gradient(d, (208, 72, 232, 96), mix(c2, (255, 255, 255), .3), mix(c2, (0, 0, 0), .3), True)
    d.rectangle([232, 72, 255, 95], fill=(250, 238, 190)); d.rectangle([236, 76, 251, 91], fill=(255, 250, 225))
    return im

def main():
    os.makedirs(TEX_DIR, exist_ok=True)
    os.makedirs(os.path.dirname(JSON_OUT), exist_ok=True)
    data = dict(version=1, note="Catalogo de looks do celular (capas, papeis de parede, icones, molduras, adesivos, temas, efeitos). Gerado por tools/gen_assets.py. Colecoes com criador sao fan-made / nao oficiais.",
                collections=[dict(id=i, name=n, creator=cr, fan=f, color=c) for i, n, cr, f, c in COLL], looks=L)
    with open(JSON_OUT, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, indent=1); fh.write("\n")
    ids = set()
    for lk in L:
        assert lk["id"] not in ids, lk["id"]; ids.add(lk["id"])
        if lk["cat"] == "case":
            make_texture(lk).save(os.path.join(TEX_DIR, lk["id"] + ".png"))
    print("looks:", len(L), "capas:", sum(1 for l in L if l["cat"] == "case"))
main()
