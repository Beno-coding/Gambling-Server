#!/usr/bin/env python3
"""
Erzeugt das Resourcepack des Gambling-Servers komplett aus Code:
  - 52 Spielkarten + Rückseite
  - Casino-Chips
  - Roulette-Rad + Kugel
  - GUI-Hintergründe (über eine Font-Glyphe im Inventar-Titel)
Alle Items hängen an minecraft:paper über custom_model_data-Strings ("gc_..."), d.h. ohne Pack
sieht man einfach Papier – nichts geht kaputt.

Aufruf:  python3 tools/resourcepack/build.py
Ausgabe: plugin/src/main/resources/resourcepack.zip  (+ tools/resourcepack/out/ zum Ansehen)
"""
import hashlib, io, json, math, os, shutil, zipfile
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(ROOT, "..", ".."))
OUT = os.path.join(ROOT, "out")
ZIP = os.path.join(REPO, "plugin", "src", "main", "resources", "resourcepack.zip")
FONT_B = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FONT_R = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FONT_SERIF = "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"
PACK_FORMAT = 75  # Minecraft 1.21.11

SS = 4  # Supersampling-Faktor

files = {}      # Pfad im Pack -> bytes
cmd_models = {} # custom_model_data-String -> Modellpfad


def font(path, size):
    return ImageFont.truetype(path, size)


def save_png(path, img):
    b = io.BytesIO()
    img.save(b, "PNG", optimize=True)
    files[path] = b.getvalue()


def item(name, img, model=None):
    """Registriert eine flache Item-Textur gambling:item/<name> für CMD 'gc_<name>'."""
    save_png(f"assets/gambling/textures/item/{name}.png", img)
    m = model or {"parent": "minecraft:item/generated", "textures": {"layer0": f"gambling:item/{name}"}}
    files[f"assets/gambling/models/item/{name}.json"] = json.dumps(m, indent=1).encode()
    cmd_models["gc_" + name.replace("/", "_")] = f"gambling:item/{name}"


def down(img, size):
    return img.resize(size, Image.LANCZOS)


# --------------------------------------------------------------------------- Karten
SUITS = {"s": ("♠", (25, 25, 30)), "h": ("♥", (200, 20, 35)), "d": ("♦", (205, 25, 40)), "c": ("♣", (25, 25, 30))}
RANKS = {1: "A", 11: "J", 12: "Q", 13: "K"}

# Pip-Positionen (relativ 0..1 innerhalb der Karte)
PIPS = {
    2: [(.5, .2), (.5, .8)],
    3: [(.5, .2), (.5, .5), (.5, .8)],
    4: [(.3, .2), (.7, .2), (.3, .8), (.7, .8)],
    5: [(.3, .2), (.7, .2), (.5, .5), (.3, .8), (.7, .8)],
    6: [(.3, .2), (.7, .2), (.3, .5), (.7, .5), (.3, .8), (.7, .8)],
    7: [(.3, .2), (.7, .2), (.5, .35), (.3, .5), (.7, .5), (.3, .8), (.7, .8)],
    8: [(.3, .2), (.7, .2), (.5, .35), (.3, .5), (.7, .5), (.5, .65), (.3, .8), (.7, .8)],
    9: [(.3, .18), (.7, .18), (.3, .39), (.7, .39), (.5, .5), (.3, .61), (.7, .61), (.3, .82), (.7, .82)],
    10: [(.3, .18), (.7, .18), (.5, .29), (.3, .39), (.7, .39), (.3, .61), (.7, .61), (.5, .71), (.3, .82), (.7, .82)],
}

W, H = 128, 128          # Texturgröße
CW, CH = 90, 126         # Kartengröße innerhalb der Textur
CX0 = (W - CW) // 2


def card_base(fill=(250, 250, 246)):
    big = Image.new("RGBA", (W * SS, H * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    x0, y0, x1, y1 = CX0 * SS, 1 * SS, (CX0 + CW) * SS, (1 + CH) * SS
    d.rounded_rectangle((x0, y0, x1, y1), radius=9 * SS, fill=fill, outline=(150, 150, 150), width=2 * SS)
    return big, d, (x0, y0, x1, y1)


def text_center(d, xy, s, f, fill):
    bb = d.textbbox((0, 0), s, font=f)
    d.text((xy[0] - (bb[0] + bb[2]) / 2, xy[1] - (bb[1] + bb[3]) / 2), s, font=f, fill=fill)


def card(rank, suit):
    sym, col = SUITS[suit]
    big, d, (x0, y0, x1, y1) = card_base()
    cw, ch = x1 - x0, y1 - y0
    label = RANKS.get(rank, str(rank))
    fr = font(FONT_B, (17 if label == "10" else 21) * SS)
    fs = font(FONT_R, 17 * SS)
    # Ecken
    text_center(d, (x0 + 12 * SS, y0 + 14 * SS), label, fr, col)
    text_center(d, (x0 + 12 * SS, y0 + 32 * SS), sym, fs, col)
    corner = Image.new("RGBA", big.size, (0, 0, 0, 0))
    cd = ImageDraw.Draw(corner)
    text_center(cd, (x0 + 12 * SS, y0 + 14 * SS), label, fr, col)
    text_center(cd, (x0 + 12 * SS, y0 + 32 * SS), sym, fs, col)
    big.alpha_composite(corner.rotate(180, center=((x0 + x1) / 2, (y0 + y1) / 2)))
    # Mitte
    if rank in PIPS:
        fp = font(FONT_R, (24 if rank <= 6 else 20 if rank <= 8 else 17) * SS)
        for (px, py) in PIPS[rank]:
            cx = x0 + 22 * SS + px * (cw - 44 * SS)
            cy = y0 + 8 * SS + py * (ch - 16 * SS)
            if py > .5:
                pip = Image.new("RGBA", big.size, (0, 0, 0, 0))
                text_center(ImageDraw.Draw(pip), (cx, cy), sym, fp, col)
                big.alpha_composite(pip.rotate(180, center=(cx, cy)))
            else:
                text_center(d, (cx, cy), sym, fp, col)
    elif rank == 1:
        text_center(d, ((x0 + x1) / 2, (y0 + y1) / 2), sym, font(FONT_R, 62 * SS), col)
    else:
        # Bildkarte: farbiger Rahmen + großer Buchstabe + Krone
        fx0, fy0, fx1, fy1 = x0 + 22 * SS, y0 + 22 * SS, x1 - 22 * SS, y1 - 22 * SS
        frame = (236, 196, 70) if suit in "hd" else (70, 110, 200)
        d.rounded_rectangle((fx0, fy0, fx1, fy1), radius=5 * SS, fill=(252, 246, 225), outline=frame, width=3 * SS)
        crown = [(fx0 + 10 * SS, fy0 + 30 * SS), (fx0 + 14 * SS, fy0 + 12 * SS), ((fx0 + fx1) / 2 - 8 * SS, fy0 + 24 * SS),
                 ((fx0 + fx1) / 2, fy0 + 8 * SS), ((fx0 + fx1) / 2 + 8 * SS, fy0 + 24 * SS), (fx1 - 14 * SS, fy0 + 12 * SS),
                 (fx1 - 10 * SS, fy0 + 30 * SS)]
        if rank != 11:
            d.polygon(crown, fill=frame)
        text_center(d, ((fx0 + fx1) / 2, (fy0 + fy1) / 2 + 9 * SS), label, font(FONT_SERIF, 40 * SS), col)
        text_center(d, ((fx0 + fx1) / 2, fy1 - 13 * SS), sym, font(FONT_R, 16 * SS), col)
    return down(big, (W, H))


def card_back():
    big, d, (x0, y0, x1, y1) = card_base((250, 250, 246))
    m = 6 * SS
    d.rounded_rectangle((x0 + m, y0 + m, x1 - m, y1 - m), radius=6 * SS, fill=(150, 18, 30))
    # Rautenmuster
    step = 10 * SS
    for yy in range(int(y0 + m), int(y1 - m), step):
        for xx in range(int(x0 + m), int(x1 - m), step):
            d.polygon([(xx + step / 2, yy), (xx + step, yy + step / 2), (xx + step / 2, yy + step), (xx, yy + step / 2)],
                      outline=(215, 170, 60), width=SS)
    d.rounded_rectangle((x0 + m, y0 + m, x1 - m, y1 - m), radius=6 * SS, outline=(235, 200, 90), width=2 * SS)
    text_center(d, ((x0 + x1) / 2, (y0 + y1) / 2), "♦", font(FONT_R, 40 * SS), (240, 205, 95))
    return down(big, (W, H))


for s in SUITS:
    for r in range(1, 14):
        item(f"card_{s}{r}", card(r, s))
item("card_back", card_back())

# --------------------------------------------------------------------------- Chips
CHIPS = [(10, (240, 240, 240), (40, 40, 40)), (100, (200, 30, 40), (255, 255, 255)), (1000, (30, 80, 200), (255, 255, 255)),
         (10000, (25, 25, 25), (240, 200, 80)), (100000, (130, 40, 170), (255, 230, 120))]


def chip_label(v):
    return f"{v // 1000}K" if v >= 1000 else str(v)


def chip(value, base, txt):
    S = 64
    big = Image.new("RGBA", (S * SS, S * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    c, r = S * SS / 2, S * SS / 2 - 2 * SS
    d.ellipse((c - r, c - r, c + r, c + r), fill=base, outline=(0, 0, 0, 120), width=SS)
    for i in range(8):  # Randstreifen
        a0 = i * 45 - 9
        d.pieslice((c - r, c - r, c + r, c + r), a0, a0 + 18, fill=(255, 255, 255) if base != (240, 240, 240) else (200, 30, 40))
    ri = r * 0.72
    d.ellipse((c - ri, c - ri, c + ri, c + ri), fill=base, outline=(255, 255, 255, 200), width=2 * SS)
    lab = chip_label(value)
    text_center(d, (c, c), lab, font(FONT_B, (24 if len(lab) <= 2 else 18 if len(lab) <= 3 else 14) * SS), txt)
    return down(big, (S, S))


for v, b, t in CHIPS:
    item(f"chip_{v}", chip(v, b, t))

# --------------------------------------------------------------------------- Roulette
WHEEL = [0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29,
         7, 28, 12, 35, 3, 26]
RED = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}


def roulette_wheel():
    """Draufsicht. Fach i liegt bei Winkel i*360/37 im Uhrzeigersinn, Fach 0 (die Null) oben."""
    S = 256
    big = Image.new("RGBA", (S * SS, S * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    c = S * SS / 2
    R = c - 2 * SS
    d.ellipse((c - R, c - R, c + R, c + R), fill=(92, 52, 22), outline=(50, 25, 10), width=3 * SS)  # Holzrand
    r1 = R * 0.88
    seg = 360 / len(WHEEL)
    fnum = font(FONT_B, 13 * SS)
    for i, n in enumerate(WHEEL):
        # PIL: 0° = rechts (Osten), im Uhrzeigersinn. Wir wollen Fach 0 oben -> -90°
        a0 = -90 + i * seg - seg / 2
        col = (20, 140, 50) if n == 0 else (195, 25, 35) if n in RED else (22, 22, 22)
        d.pieslice((c - r1, c - r1, c + r1, c + r1), a0, a0 + seg, fill=col, outline=(215, 180, 80), width=SS)
        am = math.radians(-90 + i * seg)
        tx, ty = c + math.cos(am) * r1 * 0.86, c + math.sin(am) * r1 * 0.86
        t = Image.new("RGBA", big.size, (0, 0, 0, 0))
        text_center(ImageDraw.Draw(t), (tx, ty), str(n), fnum, (255, 255, 255))
        big.alpha_composite(t.rotate(-(i * seg), center=(tx, ty)))
    r2 = R * 0.62
    d.ellipse((c - r2, c - r2, c + r2, c + r2), fill=(120, 72, 32), outline=(215, 180, 80), width=2 * SS)
    r3 = R * 0.30
    d.ellipse((c - r3, c - r3, c + r3, c + r3), fill=(200, 160, 60), outline=(120, 90, 20), width=2 * SS)
    for k in range(4):  # Kreuz in der Mitte
        a = math.radians(k * 90 + 45)
        d.line((c, c, c + math.cos(a) * r3 * 1.6, c + math.sin(a) * r3 * 1.6), fill=(220, 190, 90), width=4 * SS)
    d.ellipse((c - 10 * SS, c - 10 * SS, c + 10 * SS, c + 10 * SS), fill=(240, 215, 120))
    return down(big, (S, S))


item("roulette_wheel", roulette_wheel())

# --------------------------------------------------------------------------- Glücksrad
FORTUNE = [24, 2, 4, 2, 8, 2, 4, 2, 12, 2, 0, 2, 4, 2, 8, 2, 4, 2, 12, 2, 0, 2, 4, 2, 8, 4]  # 0 = Haus
FCOL = {2: (235, 190, 40), 4: (40, 110, 220), 8: (40, 170, 70), 12: (150, 60, 200), 24: (210, 30, 40), 0: (25, 25, 25)}


def fortune_wheel():
    """Glücksrad von vorne. Segment i liegt bei i*360/26 im Uhrzeigersinn, Segment 0 oben."""
    S = 256
    big = Image.new("RGBA", (S * SS, S * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    c = S * SS / 2
    R = c - 2 * SS
    d.ellipse((c - R, c - R, c + R, c + R), fill=(120, 80, 20), outline=(240, 200, 80), width=4 * SS)
    r1 = R * 0.93
    seg = 360 / len(FORTUNE)
    f = font(FONT_B, 22 * SS)
    for i, v in enumerate(FORTUNE):
        a0 = -90 + i * seg - seg / 2
        d.pieslice((c - r1, c - r1, c + r1, c + r1), a0, a0 + seg, fill=FCOL[v], outline=(250, 230, 160), width=SS)
        am = math.radians(-90 + i * seg)
        tx, ty = c + math.cos(am) * r1 * 0.72, c + math.sin(am) * r1 * 0.72
        t = Image.new("RGBA", big.size, (0, 0, 0, 0))
        text_center(ImageDraw.Draw(t), (tx, ty), "★" if v == 0 else str(v), f if v else font(FONT_R, 20 * SS), (255, 255, 255))
        big.alpha_composite(t.rotate(90 - i * seg, center=(tx, ty)))
    # Lichterkranz
    for k in range(26):
        a = math.radians(k * seg - 90 + seg / 2)
        x, y = c + math.cos(a) * R * 0.965, c + math.sin(a) * R * 0.965
        d.ellipse((x - 3 * SS, y - 3 * SS, x + 3 * SS, y + 3 * SS), fill=(255, 245, 190))
    r3 = R * 0.22
    d.ellipse((c - r3, c - r3, c + r3, c + r3), fill=(240, 200, 80), outline=(120, 80, 20), width=3 * SS)
    text_center(d, (c, c), "$", font(FONT_B, 34 * SS), (120, 70, 10))
    return down(big, (S, S))


item("fortune_wheel", fortune_wheel())
ptr = Image.new("RGBA", (32 * SS, 32 * SS), (0, 0, 0, 0))
ImageDraw.Draw(ptr).polygon([(4 * SS, 2 * SS), (28 * SS, 2 * SS), (16 * SS, 30 * SS)], fill=(220, 30, 30), outline=(255, 230, 120))
item("fortune_pointer", down(ptr, (32, 32)))

ball = Image.new("RGBA", (16 * SS, 16 * SS), (0, 0, 0, 0))
ImageDraw.Draw(ball).ellipse((2 * SS, 2 * SS, 14 * SS, 14 * SS), fill=(250, 250, 250), outline=(170, 170, 170), width=SS)
item("roulette_ball", down(ball, (16, 16)))
item("blank", Image.new("RGBA", (16, 16), (0, 0, 0, 0)))

# --------------------------------------------------------------------------- GUI-Hintergründe
GUI_W, GUI_H = 176, 222  # 6-Reihen-Kiste
FELT = (24, 98, 52)


def felt_bg(title_strip=(60, 32, 14), labels=()):
    """Filz-Hintergrund für die oberen 6 Reihen. Slots bleiben dezent als Kreise sichtbar."""
    img = Image.new("RGBA", (GUI_W * SS, GUI_H * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    top_h = 17 + 6 * 18 + 4
    # Holzrahmen + Filz
    d.rounded_rectangle((0, 0, GUI_W * SS - 1, top_h * SS), radius=5 * SS, fill=title_strip)
    d.rounded_rectangle((4 * SS, 15 * SS, (GUI_W - 4) * SS, (top_h - 3) * SS), radius=4 * SS, fill=FELT,
                        outline=(212, 175, 70), width=SS)
    # leichte Filz-Struktur
    import random
    rnd = random.Random(7)
    for _ in range(2500):
        x, y = rnd.randrange(5 * SS, (GUI_W - 5) * SS), rnd.randrange(16 * SS, (top_h - 4) * SS)
        d.point((x, y), fill=(FELT[0] + rnd.randint(-6, 6), FELT[1] + rnd.randint(-8, 8), FELT[2] + rnd.randint(-6, 6)))
    # Slot-Mulden
    for row in range(6):
        for col in range(9):
            x, y = (8 + col * 18) * SS, (18 + row * 18) * SS
            d.rounded_rectangle((x, y, x + 16 * SS, y + 16 * SS), radius=3 * SS, fill=(18, 78, 40), outline=(40, 120, 70), width=SS)
    out = down(img, (GUI_W, GUI_H))
    return out


GUIS = ["menu", "roulette", "blackjack", "baccarat", "slots", "coinflip", "bank"]
STRIPS = {"menu": (70, 40, 16), "roulette": (90, 20, 20), "blackjack": (40, 40, 40), "baccarat": (20, 35, 90),
          "slots": (80, 25, 90), "coinflip": (120, 90, 20), "bank": (25, 75, 40)}
font_providers = [{"type": "space", "advances": {"": -1, "": -8, "": -169, "": -177}}]
for i, g in enumerate(GUIS):
    save_png(f"assets/gambling/textures/gui/{g}.png", felt_bg(STRIPS[g]))
    font_providers.append({"type": "bitmap", "file": f"gambling:gui/{g}.png", "ascent": 13, "height": GUI_H,
                           "chars": [chr(0xE000 + i)]})
files["assets/gambling/font/gui.json"] = json.dumps({"providers": font_providers}, indent=1).encode()

# --------------------------------------------------------------------------- Gunfight-Waffen, Karambit, Bombe, Sounds
import sys
sys.path.insert(0, ROOT)
import weapons
weapons.add(files, cmd_models, save_png)

# --------------------------------------------------------------------------- Item-Definition für minecraft:paper
cases = [{"when": k, "model": {"type": "minecraft:model", "model": v}} for k, v in sorted(cmd_models.items())]
files["assets/minecraft/items/paper.json"] = json.dumps({
    "model": {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
              "cases": cases, "fallback": {"type": "minecraft:model", "model": "minecraft:item/paper"}}
}, indent=1).encode()

# --------------------------------------------------------------------------- Meta
files["pack.mcmeta"] = json.dumps({"pack": {
    "description": "§6§lGambling-Server §7– Casino, Karten & Waffen",
    "pack_format": PACK_FORMAT, "min_format": 46, "max_format": 99,
    "supported_formats": [46, 99]}}, indent=1, ensure_ascii=False).encode()
icon = down(card(1, "s"), (64, 64))
bg = Image.new("RGBA", (64, 64), (24, 98, 52, 255))
bg.alpha_composite(icon)
save_png("pack.png", bg)

# --------------------------------------------------------------------------- Schreiben
if os.path.isdir(OUT):
    shutil.rmtree(OUT)
for p, b in files.items():
    fp = os.path.join(OUT, p)
    os.makedirs(os.path.dirname(fp), exist_ok=True)
    with open(fp, "wb") as f:
        f.write(b)

buf = io.BytesIO()
with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
    for p in sorted(files):
        zi = zipfile.ZipInfo(p, date_time=(2026, 1, 1, 0, 0, 0))  # deterministisch -> gleicher Hash
        zi.compress_type = zipfile.ZIP_DEFLATED
        z.writestr(zi, files[p])
os.makedirs(os.path.dirname(ZIP), exist_ok=True)
with open(ZIP, "wb") as f:
    f.write(buf.getvalue())
print(f"{len(files)} Dateien, {len(cmd_models)} Item-Modelle, {len(buf.getvalue()) // 1024} KB, sha1={hashlib.sha1(buf.getvalue()).hexdigest()}")
