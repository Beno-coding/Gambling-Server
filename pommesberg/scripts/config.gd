class_name Cfg
extends RefCounted
## Alle Balancing-Werte und Formeln an einem Ort.

const BAG := 20                     # Pommes pro Tüte
const DAYLEN := 240.0               # 10–22 Uhr in Sekunden
const SAVE_PATH := "user://pommesberg_save.json"
const SETTINGS_PATH := "user://einstellungen.cfg"
const SAVE_VERSION := 2

# Farben (BensoXXL)
const TEAL := Color("#1d5a4d")
const ORANGE := Color("#ff7a1a")
const GOLD := Color("#f6c343")
const CREAM := Color("#fff8ea")
const INK := Color("#2a1d10")
const MUTED := Color("#7a6450")

static func total(berg: int) -> float: return 1e6 * pow(2.0, berg - 1)
static func berg_mult(berg: int) -> float: return 1.0 + 0.5 * (berg - 1)
static func suck(l: int) -> float: return 12.0 * pow(1.45, l)
static func radius(l: int) -> float: return 0.55 + 0.05 * min(l, 14)
static func tank(l: int) -> float: return round(50.0 * pow(1.6, l))
static func reach(l: int) -> float: return 3.6 + 0.6 * l
static func pack(l: int) -> float: return 0.7 * pow(1.42, l)
static func price(l: int, berg: int) -> float: return 0.3 * pow(1.3, l) * berg_mult(berg)
static func speed(l: int) -> float: return 4.4 * (1.0 + 0.1 * l)
static func bot(suck_l: int) -> float: return suck(suck_l) * 0.45

const UP := [
	{"id": "suck", "name": "Saugkraft", "max": 30, "base": 1.0, "g": 1.55},
	{"id": "tank", "name": "Größerer Tank", "max": 30, "base": 1.5, "g": 1.62},
	{"id": "reach", "name": "Längeres Rohr", "max": 10, "base": 3.0, "g": 1.9},
	{"id": "pack", "name": "Schnellere Packmaschine", "max": 30, "base": 2.0, "g": 1.62},
	{"id": "bag", "name": "Premium-Tüten", "max": 30, "base": 4.0, "g": 1.8},
	{"id": "shoes", "name": "Turnschuhe", "max": 8, "base": 2.0, "g": 1.85},
	{"id": "bots", "name": "Mini-Sauger", "max": 8, "base": 20.0, "g": 2.3},
]

static func up_info(id: String, l: int, berg: int) -> String:
	match id:
		"suck": return "%s Pommes pro Sekunde" % fmt_n(suck(l))
		"tank": return "%s Pommes passen rein" % fmt_n(tank(l))
		"reach": return "Reichweite %s m" % fmt_d(reach(l), 1)
		"pack": return "%s Tüten pro Sekunde" % fmt_d(pack(l), 1)
		"bag": return "%s pro Tüte (%d Pommes)" % [fmt(price(l, berg)), BAG]
		"shoes": return "Tempo %s m/s, höher springen" % fmt_d(speed(l), 1)
		"bots": return ("%d Roboter saugen am Fuß des Bergs" % l) if l > 0 else "Saugt selbstständig und liefert direkt"
	return ""

const WEAP := [
	{"id": "pan", "name": "Bratpfanne", "type": "own", "price": 15.0},
	{"id": "ketchup", "name": "Ketchup-Blaster", "type": "own", "price": 60.0},
	{"id": "mg", "name": "Pommes-MG", "type": "own", "price": 220.0},
	{"id": "armor", "name": "Kevlar-Schürze", "type": "lvl", "max": 4, "base": 25.0, "g": 2.6},
	{"id": "tune", "name": "Waffen-Tuning", "type": "lvl", "max": 10, "base": 30.0, "g": 1.9},
	{"id": "drinks", "name": "Energydrink", "type": "cons", "max": 5, "price": 6.0},
]

static func weap_info(id: String, l: int) -> String:
	match id:
		"pan": return "Nahkampf, 20 Schaden"
		"ketchup": return "Fernkampf, 12 Schaden pro Spritzer"
		"mg": return "Dauerfeuer, Munition = Pommes aus dem Tank"
		"armor": return "%d Lebenspunkte" % (100 + 50 * l)
		"tune": return "+%d %% Schaden" % (l * 25)
		"drinks": return "Heilt 60 LP (Taste H) · %d/5 dabei" % l
	return ""

# ---------- Formatierung (deutsch) ----------
static func fmt_n(n: float) -> String:
	var v := int(round(n))
	var neg := v < 0
	var s := str(absi(v))
	var out := ""
	while s.length() > 3:
		out = "." + s.substr(s.length() - 3) + out
		s = s.substr(0, s.length() - 3)
	return ("-" if neg else "") + s + out

static func fmt(n: float) -> String:
	var cents := int(round(absf(n) * 100.0))
	var s := fmt_n(cents / 100) + "," + ("%02d" % (cents % 100)) + " €"
	return ("-" + s) if (n < 0 and cents > 0) else s

static func fmt_d(n: float, digits: int) -> String:
	var f := "%." + str(digits) + "f"
	var s: String = f % n
	var parts := s.split(".")
	return fmt_n(float(parts[0])) + ("," + parts[1] if parts.size() > 1 else "")
