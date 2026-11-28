"""
Gunfight-Waffen fürs Resourcepack (wird von build.py eingebunden):
  - 3D-Modelle aus Quadern: Pistole, Revolver, Maschinenpistole, Schrotflinte, Sturmgewehr,
    Scharfschützengewehr, Karambit, Bombe
  - Textur-Atlas mit Materialfarben (Metall, Kunststoff, Holz, Klinge ...)
  - Eigene Sounds (synthetisch erzeugt): Schüsse je Waffe, Nachladen, Leer-Klick, Ziehen, Treffer, Kopfschuss,
    Bomben-Piepen/-Legen/-Entschärfen
Die Items hängen über custom_model_data-Strings ("gc_gun_...") an Vanilla-Items: ohne Pack sieht man einfach
Hacke/Schwert/TNT, mit Pack die Waffe.
"""
import io, json, math, os, subprocess, tempfile
import numpy as np
from PIL import Image

# --------------------------------------------------------------------------- Atlas
SWATCH = {  # Name -> (Index, Farbe)
    "dark": (0, (38, 40, 44)), "mid": (1, (72, 76, 82)), "light": (2, (140, 145, 150)), "poly": (3, (24, 24, 26)),
    "wood": (4, (124, 78, 42)), "wood2": (5, (92, 56, 30)), "tan": (6, (160, 134, 96)), "orange": (7, (232, 118, 28)),
    "steel": (8, (186, 192, 198)), "edge": (9, (238, 240, 243)), "grip": (10, (36, 92, 150)), "red": (11, (225, 40, 40)),
    "lens": (12, (70, 150, 210)), "brass": (13, (196, 154, 62)), "green": (14, (64, 82, 52)), "black": (15, (12, 12, 12)),
}


# Eigene Skin-Bundles (Farbschema je Material, leuchtende Teile, Adern-Muster)
SKINS = {
    "_glut": {"name": "Glutkern", "veins": (255, 110, 25), "swoosh": (255, 140, 40, 120),
              "colors": {"dark": (20, 17, 19), "mid": (42, 32, 32), "light": (74, 62, 62), "poly": (14, 11, 13), "wood": (34, 24, 24),
                         "wood2": (24, 17, 17), "tan": (58, 38, 34), "orange": (255, 112, 22), "steel": (44, 38, 40), "edge": (255, 146, 44),
                         "grip": (28, 22, 24), "red": (255, 64, 22), "lens": (255, 126, 40), "brass": (255, 160, 60), "green": (36, 28, 28), "black": (8, 6, 6)},
              "glow": {"orange", "edge", "red", "lens", "brass"}},
    "_frost": {"name": "Frostbiss", "veins": (110, 210, 255), "swoosh": (150, 225, 255, 120),
               "colors": {"dark": (226, 229, 236), "mid": (192, 202, 216), "light": (242, 245, 250), "poly": (210, 214, 223), "wood": (200, 206, 216),
                          "wood2": (172, 182, 197), "tan": (220, 226, 233), "orange": (84, 200, 255), "steel": (172, 226, 255), "edge": (222, 250, 255),
                          "grip": (122, 190, 240), "red": (92, 210, 255), "lens": (140, 230, 255), "brass": (172, 222, 255), "green": (206, 213, 223), "black": (62, 72, 92)},
               "glow": {"orange", "edge", "red", "lens", "brass", "steel"}},
}


def atlas(skin=None):
    rng = np.random.default_rng(7)
    img = Image.new("RGBA", (64, 64))
    px = img.load()
    for name, (i, c) in SWATCH.items():
        if skin:
            c = SKINS[skin]["colors"][name]
        x0, y0 = (i % 4) * 16, (i // 4) * 16
        for x in range(16):
            for y in range(16):
                n = int(rng.integers(-9, 10))
                if name in ("wood", "wood2"):
                    n += int(10 * np.sin(y * 1.3 + x * 0.15))
                if name in ("edge", "steel", "lens") and (x + y) % 7 == 0:
                    n += 14
                px[x0 + x, y0 + y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)
        # Adern (Lava bzw. Eis) auf den großen Flächen
        if skin and name in ("dark", "poly", "mid", "wood", "wood2", "tan", "green", "grip"):
            vr = SKINS[skin]["veins"]
            y = int(rng.integers(2, 14))
            for x in range(16):
                y = max(0, min(15, y + int(rng.integers(-1, 2))))
                if rng.random() < 0.85:
                    px[x0 + x, y0 + y] = vr + (255,)
    return img


def uv(name):
    i = SWATCH[name][0]
    u, v = (i % 4) * 4, (i // 4) * 4
    return [u + 0.5, v + 0.5, u + 3.5, v + 3.5]


def box(frm, to, mat, rot=None):
    """Quader von frm bis to (Modellkoordinaten), alle Seiten im Material mat. rot = (Winkel, Achse, Ursprung)."""
    e = {"from": list(frm), "to": list(to),
         "faces": {d: {"uv": uv(mat), "texture": "#0"} for d in ("north", "south", "east", "west", "up", "down")}}
    if rot:
        e["rotation"] = {"angle": rot[0], "axis": rot[1], "origin": list(rot[2])}
    return e


def guard(x0, x1):
    """Abzugsbügel + Abzug."""
    return [box((x0, 6.0, 7.6), (x1, 6.5, 8.4), "poly"), box((x1 - 0.5, 6.0, 7.6), (x1, 7.2, 8.4), "poly"),
            box((x0 + 0.8, 6.4, 7.8), (x0 + 1.2, 7.2, 8.2), "mid")]


def blade():
    """Karambit-Klinge: Segmente hängen aneinander und biegen sich wie eine Kralle nach unten."""
    import math
    out, x, y, h = [], 7.6, 8.8, 1.6
    for ang, length in ((0, 3.2), (-22.5, 3.0), (-45, 2.6), (-45, 1.8)):
        rot = (ang, "z", (x, y, 8)) if ang else None
        out.append(box((x, y - h, 7.6), (x + length, y, 8.4), "steel", rot))
        out.append(box((x, y - h, 7.7), (x + length, y - h + 0.35, 8.3), "edge", rot))
        a = math.radians(ang)
        x, y = x + length * math.cos(a) - 0.25, y + length * math.sin(a)
        h = max(0.7, h - 0.3)
    return out


# Lauf zeigt nach +X, Griff nach unten (-Y). Breite in Z um 8 zentriert.
MODELS = {
    "pistol": [
        box((4, 8, 7.0), (14, 10.5, 9.0), "dark"), box((4.5, 7, 7.2), (13, 8, 8.8), "poly"),
        box((14, 8.6, 7.6), (14.6, 9.6, 8.4), "black"), box((4.5, 2.5, 7.2), (7, 7.2, 8.8), "poly", (-22.5, "z", (6, 7, 8))),
        box((4.6, 2.2, 7.1), (7.1, 2.9, 8.9), "mid", (-22.5, "z", (6, 7, 8))),
        box((13, 10.5, 7.8), (13.6, 11, 8.2), "mid"), box((4.4, 10.5, 7.4), (5.4, 11, 8.6), "mid"),
        box((5, 8.6, 6.9), (7.2, 10, 7.0), "mid"), box((5, 8.6, 9.0), (7.2, 10, 9.1), "mid"),
        box((9, 9.4, 6.95), (12.5, 9.7, 7.0), "orange"), box((9, 9.4, 9.0), (12.5, 9.7, 9.05), "orange"),
    ] + guard(7.5, 10),
    "revolver": [
        box((9, 8.8, 7.5), (16, 10, 8.5), "light"), box((9, 8.2, 7.6), (15, 8.8, 8.4), "light"),
        box((6, 7.6, 6.8), (9.5, 10.4, 9.2), "mid"), box((5, 7, 7.3), (10, 10.6, 8.7), "mid"),
        box((3.4, 2.4, 7.1), (6, 7.4, 8.9), "wood", (-22.5, "z", (5, 7, 8))), box((4.5, 10.4, 7.7), (5.6, 11.2, 8.3), "dark"),
        box((15, 10, 7.8), (15.6, 10.6, 8.2), "dark"), box((16, 9.0, 7.7), (16.2, 9.8, 8.3), "black"),
        box((6.3, 8, 6.7), (9.2, 8.4, 6.8), "light"), box((6.3, 9.6, 9.2), (9.2, 10.0, 9.3), "light"),
    ] + guard(7, 9.6),
    "smg": [
        box((3, 7.5, 7.0), (14, 10.5, 9.0), "dark"), box((14, 8.2, 7.4), (19, 9.8, 8.6), "mid"),
        box((19, 8.5, 7.6), (20, 9.5, 8.4), "black"), box((9, 2.0, 7.4), (11, 7.5, 8.6), "poly"),
        box((4.5, 3.4, 7.3), (6.5, 7.5, 8.7), "poly", (-22.5, "z", (5.5, 7.5, 8))),
        box((-3, 8, 7.6), (3, 8.6, 8.4), "mid"), box((-3, 5.8, 7.6), (-2.2, 8.6, 8.4), "mid"), box((-3, 5.8, 7.6), (1, 6.4, 8.4), "mid"),
        box((4, 10.5, 7.5), (13, 10.9, 8.5), "mid"), box((5.5, 10.9, 7.4), (8, 12.2, 8.6), "dark"), box((7.9, 11.2, 7.6), (8.05, 12.0, 8.4), "red"),
        box((6, 9.0, 6.95), (12, 9.4, 7.0), "orange"), box((6, 9.0, 9.0), (12, 9.4, 9.05), "orange"),
    ] + guard(7, 9.2),
    "shotgun": [
        box((2, 7.5, 7.0), (10, 10.5, 9.0), "dark"), box((10, 9.2, 7.4), (24, 10.4, 8.6), "dark"),
        box((10, 7.9, 7.5), (21, 9.1, 8.5), "mid"), box((13, 7.3, 7.1), (18, 9.4, 8.9), "wood"),
        box((-6, 6.0, 7.2), (2, 9.5, 8.8), "wood"), box((-4, 4.6, 7.2), (0, 6.0, 8.8), "wood2"), box((-6.5, 4.6, 7.1), (-6, 9.8, 8.9), "poly"),
        box((23, 10.4, 7.8), (23.5, 10.8, 8.2), "brass"), box((24, 9.4, 7.6), (24.2, 10.2, 8.4), "black"),
        box((14, 7.6, 7.05), (17, 8.0, 7.1), "wood2"), box((14, 8.6, 8.9), (17, 9.0, 8.95), "wood2"),
    ] + guard(4.5, 7),
    "rifle": [
        box((2, 8.5, 7.0), (13, 11, 9.0), "dark"), box((3, 7, 7.2), (11, 8.5, 8.8), "dark"),
        box((13, 8, 7.1), (21, 10.8, 8.9), "tan"), box((21, 8.9, 7.6), (25, 9.9, 8.4), "dark"),
        box((25, 8.7, 7.4), (26.5, 10.1, 8.6), "black"), box((8, 2.5, 7.4), (10.6, 7.2, 8.6), "poly", (22.5, "z", (9, 7, 8))),
        box((4, 3.4, 7.3), (6, 7, 8.7), "poly", (-22.5, "z", (5, 7, 8))),
        box((-6, 6.4, 7.2), (2, 10, 8.8), "poly"), box((-5, 10, 7.4), (0, 10.6, 8.6), "tan"), box((-6.4, 5.8, 7.1), (-6, 10.2, 8.9), "black"),
        box((3, 11, 7.5), (13, 11.4, 8.5), "mid"), box((6, 11.4, 7.3), (10, 13, 8.7), "dark"), box((9.95, 11.8, 7.6), (10.1, 12.6, 8.4), "lens"),
        box((13.5, 9.0, 7.0), (20.5, 9.6, 7.1), "dark"), box((13.5, 9.0, 8.9), (20.5, 9.6, 9.0), "dark"),
    ] + guard(6, 8.4),
    "sniper": [
        box((0, 8, 7.0), (11, 10.6, 9.0), "dark"), box((11, 8.8, 7.5), (29, 9.8, 8.5), "dark"),
        box((29, 8.5, 7.3), (31, 10.1, 8.7), "black"), box((-9, 5.5, 7.1), (0, 10, 8.9), "green"),
        box((-9.5, 5, 7.0), (-9, 10.4, 9.0), "black"), box((-7, 6.5, 7.0), (-3, 8, 9.0), "black"),
        box((1, 11.4, 7.4), (13, 12.8, 8.6), "dark"), box((11, 11, 7.1), (14, 13.2, 8.9), "dark"),
        box((0, 11.1, 7.2), (2.5, 13.1, 8.8), "dark"), box((3, 10.6, 7.6), (4, 11.4, 8.4), "mid"), box((9, 10.6, 7.6), (10, 11.4, 8.4), "mid"),
        box((14, 11.4, 7.4), (14.1, 12.8, 8.6), "lens"), box((4, 9.5, 9), (4.6, 10.1, 10.2), "light"), box((4, 9.3, 10.2), (5, 10.3, 11), "dark"),
        box((5, 6.5, 7.4), (8, 8, 8.6), "poly"), box((17, 7.2, 7.6), (24, 7.8, 8.4), "mid"),
        box((1.5, 3.5, 7.3), (3.5, 7.5, 8.7), "green", (-22.5, "z", (2.5, 7.5, 8))),
    ] + guard(3.5, 6),
    "karambit": [
        # Griff mit Fingerring hinten, Klinge biegt sich nach vorne unten
        box((2, 7, 7.3), (8, 9, 8.7), "grip"), box((2.5, 7.4, 7.2), (7.5, 8.6, 7.3), "dark"), box((2.5, 7.4, 8.7), (7.5, 8.6, 8.8), "dark"),
        box((-1, 9, 7.5), (2, 9.6, 8.5), "light"), box((-1, 6.4, 7.5), (2, 7, 8.5), "light"),
        box((-1.6, 6.4, 7.5), (-1, 9.6, 8.5), "light"), box((1.6, 6.4, 7.5), (2.2, 9.6, 8.5), "light"),
    ] + blade(),
    "bomb": [
        box((4, 0, 4), (12, 7, 12), "dark"), box((5, 7, 5), (11, 9, 11), "mid"), box((3.5, 0, 3.5), (12.5, 1, 12.5), "black"),
        box((6, 9, 6), (10, 10, 10), "dark"), box((7, 10, 7), (9, 11.5, 9), "red"), box((3.9, 2, 6), (4, 5, 10), "orange"),
        box((12, 2, 6), (12.1, 5, 10), "orange"), box((6, 2, 3.9), (10, 5, 4), "orange"), box((6, 2, 12), (10, 5, 12.1), "orange"),
        box((5.5, 5.5, 3.95), (7.5, 6.5, 4.0), "lens"),
    ],
}

# Wie lang ist die Waffe? (für Skalierung in der Hand/GUI)
SCALE = {"pistol": 1.0, "revolver": 0.95, "smg": 0.8, "shotgun": 0.6, "rifle": 0.58, "sniper": 0.5, "karambit": 1.0}


SPIN_FRAMES = 32  # 4 hoch, 24 drehen (2 Umdrehungen), 4 runter


# --------------------------------------------------------------------------- Karambit-Inspect (Mathe)
def _rx(a):
    c, s_ = math.cos(a), math.sin(a)
    return [[1, 0, 0], [0, c, -s_], [0, s_, c]]


def _ry(a):
    c, s_ = math.cos(a), math.sin(a)
    return [[c, 0, s_], [0, 1, 0], [-s_, 0, c]]


def _rz(a):
    c, s_ = math.cos(a), math.sin(a)
    return [[c, -s_, 0], [s_, c, 0], [0, 0, 1]]


def _mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def _vec(m, v):
    return [sum(m[i][k] * v[k] for k in range(3)) for i in range(3)]


def _euler_xyz(m):
    """Zerlegt M = Rx(a)*Ry(b)*Rz(c) (Minecraft/JOML rotationXYZ) in Grad – auch im Gimbal-Lock (b = ±90°)."""
    b = math.asin(max(-1, min(1, m[0][2])))
    if abs(math.cos(b)) > 1e-6:
        a = math.atan2(-m[1][2], m[2][2])
        c = math.atan2(-m[0][1], m[0][0])
    else:
        c = 0.0
        a = math.atan2(m[2][1], m[1][1])
    e = [round(math.degrees(a), 3), round(math.degrees(b), 3), round(math.degrees(c), 3)]
    chk = _mul(_rx(math.radians(e[0])), _mul(_ry(math.radians(e[1])), _rz(math.radians(e[2]))))
    assert all(abs(chk[i][j] - m[i][j]) < 1e-3 for i in range(3) for j in range(3)), (m, e)
    return e


RING = (0.5, 8.0, 8.0)   # Mitte des Fingerrings im Modell
# Griff am Ring: Griff (Modell +X) zeigt nach unten, Klinge (Modell -Y) biegt sich nach vorne, Breite (Z) seitlich
POSE = [[0, 0, -1], [-1, 0, 0], [0, 1, 0]]
REST_T = (3.2, 5.6, -1.0)      # Ring-Position in der Hand (Pixel)
INSPECT_T = (-0.6, 7.6, -3.5)   # weiter oben und mittiger beim Angucken
KNIFE_SCALE = 1.0


def _hand_display(var_yaw, spin_deg, ring_t, shifted):
    """Transform für firstperson_righthand: Ring bleibt bei ring_t, Messer dreht um den Ring."""
    var = _ry(math.radians(var_yaw - 90))           # Ausrichtungs-Varianten wie bei den Waffen
    m = _mul(var, _mul(POSE, _rz(math.radians(spin_deg))))
    sc = KNIFE_SCALE
    rp = [RING[0] - 8, RING[1] - 8, RING[2] - 8]
    if shifted:
        t = list(ring_t)   # Ring liegt im verschobenen Modell genau in der Mitte -> Drehpunkt
    else:
        off = _vec(m, [rp[0] * sc, rp[1] * sc, rp[2] * sc])
        t = [ring_t[i] - off[i] for i in range(3)]
    return {"rotation": _euler_xyz(m), "translation": [round(v, 3) for v in t], "scale": [sc] * 3}


def karambit_frames(var_yaw):
    d = 8 - RING[0]
    shifted = json.loads(json.dumps(MODELS["karambit"]))
    for e in shifted:
        e["from"][0] += d
        e["to"][0] += d
        if "rotation" in e:
            e["rotation"]["origin"][0] += d
    # Wusch-Spur: halbtransparente Punkte auf einem Bogen hinter der Klingenspitze
    trail = []
    tip = (15.4 - RING[0], 4.4 - RING[1])
    r0, a0 = math.hypot(*tip), math.atan2(tip[1], tip[0])
    for k in range(1, 6):
        for rr in (r0 - 4.5, r0 - 2.2, r0):
            a = a0 + math.radians(13 * k)
            x, y = 8 + rr * math.cos(a), RING[1] + rr * math.sin(a)
            sz = 1.3 - k * 0.15
            trail.append({"from": [round(x - sz / 2, 3), round(y - sz / 2, 3), 7.9], "to": [round(x + sz / 2, 3), round(y + sz / 2, 3), 8.1],
                          "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#1"} for f in ("north", "south", "east", "west", "up", "down")}})
    def lerp(a, b, f):
        return tuple(a[i] + (b[i] - a[i]) * f for i in range(3))
    frames = []
    for i in range(SPIN_FRAMES):
        if i < 4:
            f = (i + 1) / 4
            t, spin, use_trail = lerp(REST_T, INSPECT_T, f), 0, False
        elif i < 28:
            t, spin, use_trail = INSPECT_T, -30 * (i - 4 + 1), True
        else:
            f = (i - 27) / 4
            t, spin, use_trail = lerp(INSPECT_T, REST_T, f), 0, False
        fp = _hand_display(var_yaw, spin, t, True)
        lh = json.loads(json.dumps(fp))
        lh["rotation"][1] = -lh["rotation"][1]
        lh["translation"][0] = -lh["translation"][0]
        disp = dict(display("karambit", var_yaw))
        # dritte Person: normal halten (Modell verschoben -> Ring als Bezugspunkt)
        for key in ("thirdperson_righthand", "thirdperson_lefthand"):
            tr = json.loads(json.dumps(disp[key]))
            yw = math.radians(tr["rotation"][1])
            sc = tr["scale"][0]
            tr["translation"] = [round(tr["translation"][0] - d * sc * math.cos(yw), 3), tr["translation"][1], round(tr["translation"][2] + d * sc * math.sin(yw), 3)]
            disp[key] = tr
        disp["firstperson_righthand"] = fp
        disp["firstperson_lefthand"] = lh
        frames.append({"textures": {"0": "gambling:item/weapons", "1": "gambling:item/swoosh", "particle": "gambling:item/weapons"},
                       "elements": shifted + (trail if use_trail else []), "display": disp})
    base_fp = _hand_display(var_yaw, 0, REST_T, False)
    base_lh = json.loads(json.dumps(base_fp))
    base_lh["rotation"][1] = -base_lh["rotation"][1]
    base_lh["translation"][0] = -base_lh["translation"][0]
    return {"firstperson_righthand": base_fp, "firstperson_lefthand": base_lh}, frames

# Ausrichtungs-Varianten in der Hand (Drehung um die Hochachse). In-game umschaltbar mit /gf ausrichtung.
VARIANTS = {"": 90, "_v1": -90, "_v2": 0, "_v3": 180}


def display(name, yaw=90):
    if name == "bomb":
        return {"gui": {"rotation": [30, 225, 0], "scale": [0.6] * 3}, "ground": {"scale": [0.5] * 3, "translation": [0, 3, 0]},
                "fixed": {"scale": [0.8] * 3}, "head": {"translation": [0, 8, 0]},
                "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3},
                "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4] * 3}}
    s = SCALE[name]
    hand = 0.68 * s * (1.25 if name == "karambit" else 1.0)
    return {
        # Lauf (+X im Modell) zeigt vom Spieler weg nach vorne
        "firstperson_righthand": {"rotation": [0, yaw, 0], "translation": [1.5, 2.6, 0.5], "scale": [hand] * 3},
        "firstperson_lefthand": {"rotation": [0, -yaw, 0], "translation": [1.5, 2.6, 0.5], "scale": [hand] * 3},
        "thirdperson_righthand": {"rotation": [0, yaw, 0], "translation": [0, 2.5, 1.5], "scale": [0.75 * s] * 3},
        "thirdperson_lefthand": {"rotation": [0, -yaw, 0], "translation": [0, 2.5, 1.5], "scale": [0.75 * s] * 3},
        "gui": {"rotation": [0, 0, -30 if name == "karambit" else 0], "translation": [0, 0, 0], "scale": [0.9 * s] * 3},
        "ground": {"translation": [0, 2, 0], "scale": [0.4 * s] * 3},
        "fixed": {"rotation": [0, 0, 0], "scale": [0.9 * s] * 3},
    }


# --------------------------------------------------------------------------- Sounds
SR = 44100


def env(n, attack, decay):
    t = np.arange(n) / SR
    a = np.clip(t / max(attack, 1e-4), 0, 1)
    return a * np.exp(-t / decay)


def lowpass(x, alpha):
    y = np.empty_like(x)
    acc = 0.0
    for i in range(len(x)):
        acc += alpha * (x[i] - acc)
        y[i] = acc
    return y


def gunshot(seed, body_hz, crack, decay, tail, length=0.9, low=0.18):
    rng = np.random.default_rng(seed)
    n = int(SR * length)
    t = np.arange(n) / SR
    noise = rng.standard_normal(n)
    crack_s = noise * env(n, 0.0005, crack)                                # scharfer Knall
    body = lowpass(noise, low) * env(n, 0.001, decay) * 3.0                 # Druck
    thump = np.sin(2 * np.pi * body_hz * t * (1 - 0.4 * t)) * env(n, 0.001, decay * 1.4) * 0.9
    tail_s = lowpass(rng.standard_normal(n), 0.05) * env(n, 0.02, tail) * 2.2  # Hall
    s = 0.55 * crack_s + body + thump + tail_s
    return s / np.max(np.abs(s)) * 0.95


def click(seed, freq, length=0.06, noise_amt=0.6):
    rng = np.random.default_rng(seed)
    n = int(SR * length)
    t = np.arange(n) / SR
    s = (np.sin(2 * np.pi * freq * t) + noise_amt * rng.standard_normal(n)) * env(n, 0.0003, length / 5)
    return s


def seq(parts):
    """[(Startzeit, Signal)] zu einem Signal mischen."""
    end = max(int(st * SR) + len(sig) for st, sig in parts)
    out = np.zeros(end)
    for st, sig in parts:
        i = int(st * SR)
        out[i:i + len(sig)] += sig
    return out / max(1e-9, np.max(np.abs(out))) * 0.9


def tone(freqs, length, decay, attack=0.002):
    n = int(SR * length)
    t = np.arange(n) / SR
    return sum(np.sin(2 * np.pi * f * t) for f in freqs) * env(n, attack, decay) / len(freqs)


def to_ogg(sig):
    pcm = (np.clip(sig, -1, 1) * 32767).astype("<i2").tobytes()
    with tempfile.TemporaryDirectory() as d:
        raw, ogg = os.path.join(d, "a.raw"), os.path.join(d, "a.ogg")
        with open(raw, "wb") as f:
            f.write(pcm)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", raw,
                        "-c:a", "libvorbis", "-q:a", "4", "-fflags", "+bitexact", "-flags:a", "+bitexact", ogg], check=True)
        with open(ogg, "rb") as f:
            return f.read()


def sounds():
    s = {
        "pistol": gunshot(1, 140, 0.012, 0.05, 0.25, 0.7, 0.22),
        "revolver": gunshot(2, 90, 0.02, 0.09, 0.45, 1.1, 0.15),
        "smg": gunshot(3, 160, 0.008, 0.035, 0.18, 0.5, 0.25),
        "shotgun": gunshot(4, 70, 0.025, 0.12, 0.5, 1.2, 0.1),
        "rifle": gunshot(5, 110, 0.012, 0.06, 0.35, 0.9, 0.18),
        "sniper": gunshot(6, 60, 0.03, 0.14, 0.9, 1.6, 0.09),
        "reload": seq([(0, click(10, 1800)), (0.25, click(11, 900, 0.09)), (0.55, click(12, 2400)), (0.62, click(13, 1500, 0.05))]),
        "empty": click(14, 3200, 0.04, 0.3),
        "equip": seq([(0, click(15, 1200, 0.08)), (0.12, click(16, 2600, 0.05))]),
        "hit": tone([1400], 0.07, 0.02),
        "headshot": tone([1900, 2850], 0.35, 0.08),
        "kill": seq([(0, tone([660, 990], 0.12, 0.05)), (0.08, tone([990, 1480], 0.25, 0.08))]),
        "beep": tone([1650], 0.09, 0.04),
        "plant": seq([(0, tone([880], 0.1, 0.05)), (0.12, tone([1320], 0.1, 0.05)), (0.24, tone([1760], 0.25, 0.1))]),
        "defuse": seq([(0, tone([1760], 0.1, 0.05)), (0.12, tone([1320], 0.1, 0.05)), (0.24, tone([660], 0.35, 0.12))]),
        "defuse_start": seq([(0, tone([520], 0.12, 0.06)), (0.1, tone([780], 0.12, 0.06)), (0.2, click(30, 2200, 0.06))]),
        "defuse_tick": seq([(0, click(31, 2600, 0.03, 0.4)), (0.05, click(32, 1900, 0.03, 0.4))]),
        "plant_tick": seq([(0, tone([1250], 0.05, 0.02)), (0.07, click(33, 900, 0.04))]),
        "flash_pop": gunshot(34, 300, 0.004, 0.02, 0.12, 0.4, 0.4),
        "knife": lowpass(np.random.default_rng(20).standard_normal(int(SR * 0.18)), 0.5) * env(int(SR * 0.18), 0.03, 0.05),
    }
    return s


def scope():
    """Zielfernrohr-Einblendung (wie die Kürbis-Einblendung): schwarz mit rundem Sichtfeld und Fadenkreuz."""
    from PIL import ImageDraw
    W, H = 512, 256
    img = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    d = ImageDraw.Draw(img)
    cx, cy, r = W // 2, H // 2, 118
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(0, 0, 0, 0))
    d.ellipse((cx - r, cy - r, cx + r, cy + r), outline=(0, 0, 0, 255), width=6)
    d.line((cx - r, cy, cx - 6, cy), fill=(0, 0, 0, 230), width=1)
    d.line((cx + 6, cy, cx + r, cy), fill=(0, 0, 0, 230), width=1)
    d.line((cx, cy - r, cx, cy - 6), fill=(0, 0, 0, 230), width=1)
    d.line((cx, cy + 6, cx, cy + r), fill=(0, 0, 0, 230), width=1)
    for k in (20, 40, 60):
        d.line((cx - 3, cy + k, cx + 3, cy + k), fill=(0, 0, 0, 230), width=1)
    d.point((cx, cy), fill=(220, 30, 30, 255))
    return img


def flash_glyph():
    """Weiße Blendung über den ganzen Bildschirm (als Title-Glyphe, sehr breit)."""
    return Image.new("RGBA", (64, 32), (255, 255, 255, 255))


def _skin_elements(elements, skin):
    """Kopie der Elemente: leuchtende Materialien bekommen echtes Leuchten."""
    out = json.loads(json.dumps(elements))
    glow = SKINS[skin]["glow"]
    for e in out:
        u = e["faces"]["north"]["uv"]
        mat = next((n for n in SWATCH if uv(n) == u), None)
        if mat in glow:
            e["light_emission"] = 14
    return out


def _skin_stripes(name):
    """Leuchtende Zierstreifen auf beiden Seiten von Gehäuse und Lauf (nur bei Skins)."""
    if name not in ("pistol", "revolver", "smg", "shotgun", "rifle", "sniper"):
        return []
    out = []
    for e in MODELS[name][:2]:
        (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
        if x1 - x0 < 3:
            continue
        ym = (y0 + y1) / 2
        for zz in ((z0 - 0.06, z0), (z1, z1 + 0.06)):
            b = box((x0 + 0.6, ym - 0.18, zz[0]), (x1 - 0.6, ym + 0.18, zz[1]), "orange")
            b["light_emission"] = 15
            out.append(b)
        b = box((x0 + 0.6, y1, 7.85), (x1 - 0.6, y1 + 0.06, 8.15), "orange")
        b["light_emission"] = 15
        out.append(b)
    return out


def add_skins(files, save_png, names):
    for skin, sd in SKINS.items():
        save_png(f"assets/gambling/textures/item/weapons{skin}.png", atlas(skin))
        save_png(f"assets/gambling/textures/item/swoosh{skin}.png", Image.new("RGBA", (16, 16), sd["swoosh"]))
        tex = {"0": f"gambling:item/weapons{skin}", "1": f"gambling:item/swoosh{skin}", "particle": f"gambling:item/weapons{skin}"}
        for name in MODELS:
            if name == "bomb":
                continue
            for suf in VARIANTS:
                base = json.loads(files[f"assets/gambling/models/item/weapon/{name}{suf}.json"])
                base["textures"] = tex
                base["elements"] = _skin_elements(base["elements"], skin) + _skin_stripes(name)
                files[f"assets/gambling/models/item/weapon/{name}{skin}{suf}.json"] = json.dumps(base).encode()
                names.append(f"{name}{skin}{suf}")
                if name == "karambit":
                    for i in range(SPIN_FRAMES):
                        fr = json.loads(files[f"assets/gambling/models/item/weapon/karambit{suf}_s{i}.json"])
                        fr["textures"] = tex
                        fr["elements"] = _skin_elements(fr["elements"], skin)
                        files[f"assets/gambling/models/item/weapon/karambit{skin}{suf}_s{i}.json"] = json.dumps(fr).encode()
                        names.append(f"karambit{skin}{suf}_s{i}")


def add(files, cmd_models, save_png):
    save_png("assets/gambling/textures/item/weapons.png", atlas())
    save_png("assets/gambling/textures/item/swoosh.png", Image.new("RGBA", (16, 16), (235, 240, 255, 105)))
    save_png("assets/gambling/textures/misc/flash.png", flash_glyph())
    files["assets/gambling/font/flash.json"] = json.dumps({"providers": [
        {"type": "bitmap", "file": "gambling:misc/flash.png", "ascent": 160, "height": 320, "chars": ["\ue100"]}]}).encode()
    save_png("assets/gambling/textures/misc/scope.png", scope())
    names = []
    for name, elements in MODELS.items():
        for suf, yaw in (VARIANTS.items() if name != "bomb" else [("", 90)]):
            m = {"textures": {"0": "gambling:item/weapons", "particle": "gambling:item/weapons"},
                 "elements": elements, "display": display(name, yaw)}
            files[f"assets/gambling/models/item/weapon/{name}{suf}.json"] = json.dumps(m).encode()
            names.append(name + suf)
    # Karambit: Griff am Ring + Inspect-Animation (Frames werden vom Server Tick für Tick umgeschaltet)
    for suf, yaw in VARIANTS.items():
        base, frames = karambit_frames(yaw)
        mm = json.loads(files[f"assets/gambling/models/item/weapon/karambit{suf}.json"])
        mm["display"].update(base)
        files[f"assets/gambling/models/item/weapon/karambit{suf}.json"] = json.dumps(mm).encode()
        for i, m in enumerate(frames):
            files[f"assets/gambling/models/item/weapon/karambit{suf}_s{i}.json"] = json.dumps(m).encode()
            names.append(f"karambit{suf}_s{i}")
    add_skins(files, save_png, names)
    # Vanilla-Items, an denen die Waffen hängen: mit Pack Waffe, ohne Pack normales Item
    simple = {"iron_hoe": "minecraft:item/iron_hoe", "golden_hoe": "minecraft:item/golden_hoe", "stone_hoe": "minecraft:item/stone_hoe",
              "iron_shovel": "minecraft:item/iron_shovel", "diamond_hoe": "minecraft:item/diamond_hoe", "netherite_hoe": "minecraft:item/netherite_hoe", "iron_sword": "minecraft:item/iron_sword",
              "tnt": "minecraft:block/tnt"}
    cases = [{"when": f"gc_gun_{n}", "model": {"type": "minecraft:model", "model": f"gambling:item/weapon/{n}"}} for n in names]
    for item, vanilla in simple.items():
        files[f"assets/minecraft/items/{item}.json"] = json.dumps({"model": {
            "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0, "cases": cases,
            "fallback": {"type": "minecraft:model", "model": vanilla}},
            # kein Senken/Heben der Hand, wenn der Server das Modell wechselt (flüssiger Karambit-Spin)
            "hand_animation_on_swap": False}).encode()
    # Sounds
    sj = {}
    for name, sig in sounds().items():
        files[f"assets/gambling/sounds/gun/{name}.ogg"] = to_ogg(sig)
        sj[f"gun.{name}"] = {"sounds": [{"name": f"gambling:gun/{name}"}]}
    files["assets/gambling/sounds.json"] = json.dumps(sj, indent=1).encode()
    return len(MODELS)
