#!/usr/bin/env python3
"""Lädt CC0-Assets von Poly Haven (offizielle API, https://polyhaven.com/license).

    python3 tools/fetch_assets.py

Texturen -> assets/textures/<name>/, Modelle -> assets/models/<name>/, HDRI -> assets/hdri/.
Bereits vorhandene Dateien werden übersprungen. Quellen stehen in assets/CREDITS.md.
"""
import json
import os
import sys
import urllib.request

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets")
API = "https://api.polyhaven.com/files/"

TEXTURES = {  # Name: Auflösung
    "terrazzo_tiles": "2k",          # Boden
    "painted_plaster_wall": "2k",    # Wände
    "wood_table_001": "2k",          # Tische, Holzverkleidung
    "ceiling_interior": "1k",        # Decke
    "metal_plate_02": "1k",          # Edelstahl (Theke, Packstation)
    "leather_red_02": "1k",          # Sitzbänke
    "long_white_tiles": "1k",        # Küchenwand
    "floor_tiles_06": "2k",          # Schachbrett-Boden
    "plastered_wall_04": "2k",       # glatte weiße Wand
}
MAPS = {"Diffuse": "diff", "nor_gl": "nor", "Rough": "rough", "AO": "ao", "arm": "arm"}

MODELS = [
    "bar_chair_round_01", "round_wooden_table_01", "modern_ceiling_lamp_01", "potted_plant_01", "potted_plant_02",
    "CashRegister_01", "WetFloorSign_01", "metal_trash_can", "steel_frame_shelves_03", "hamburger_buns",
    "wall_clock", "korean_fire_extinguisher_01", "cardboard_box_01", "plastic_crate_01", "standing_chalkboard_01",
    "security_camera_01", "dining_chair_02", "electric_stove",
]
HDRI = ["newman_cafeteria"]
VIEWS = ["crosswalk", "cobblestone_street_night"]   # Blick aus dem Fenster (tonemapped JPG)


def get(url, path):
    if os.path.exists(path) and os.path.getsize(path) > 0:
        return
    os.makedirs(os.path.dirname(path), exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": "pommesberg-asset-fetch"})
    with urllib.request.urlopen(req, timeout=300) as r, open(path, "wb") as f:
        f.write(r.read())


def files(asset):
    req = urllib.request.Request(API + asset, headers={"User-Agent": "pommesberg-asset-fetch"})
    return json.load(urllib.request.urlopen(req, timeout=60))


def main():
    only = sys.argv[1:]
    credits = ["# Asset-Quellen\n", "Alle Assets: Poly Haven (https://polyhaven.com), Lizenz CC0. Abgerufen mit tools/fetch_assets.py.\n"]
    for name, res in TEXTURES.items():
        credits.append(f"- Textur `{name}`: https://polyhaven.com/a/{name}")
        if only and name not in only:
            continue
        d = files(name)
        for key, short in MAPS.items():
            if key in d and res in d[key] and "jpg" in d[key][res]:
                get(d[key][res]["jpg"]["url"], os.path.join(ROOT, "textures", name, f"{short}.jpg"))
        print("Textur", name)
    for name in MODELS:
        credits.append(f"- Modell `{name}`: https://polyhaven.com/a/{name}")
        if only and name not in only:
            continue
        d = files(name)
        g = d["gltf"]["1k"]["gltf"]
        base = os.path.join(ROOT, "models", name)
        get(g["url"], os.path.join(base, os.path.basename(g["url"])))
        for rel, info in g.get("include", {}).items():
            get(info["url"], os.path.join(base, rel))
        print("Modell", name)
    for name in HDRI:
        credits.append(f"- HDRI `{name}`: https://polyhaven.com/a/{name}")
        if only and name not in only:
            continue
        d = files(name)
        get(d["hdri"]["1k"]["hdr"]["url"], os.path.join(ROOT, "hdri", f"{name}_1k.hdr"))
        print("HDRI", name)
    for name in VIEWS:
        credits.append(f"- Fensterblick `{name}`: https://polyhaven.com/a/{name}")
        if only and name not in only:
            continue
        d = files(name)
        out = os.path.join(ROOT, "hdri", f"{name}.jpg")
        if not os.path.exists(out):
            get(d["tonemapped"]["url"], out + ".orig.jpg")
            import subprocess  # auf 4096×2048 verkleinern (Fensterblick braucht nicht mehr)
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", out + ".orig.jpg", "-vf", "scale=4096:2048", "-pix_fmt", "yuvj420p", "-q:v", "3", out], check=True)
            os.remove(out + ".orig.jpg")
        print("Fensterblick", name)
    with open(os.path.join(ROOT, "CREDITS.md"), "w", encoding="utf-8") as f:
        f.write("\n".join(credits) + "\n")


if __name__ == "__main__":
    main()
