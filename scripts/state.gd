class_name GameState
extends RefCounted
## Spielstand. Format ändern nur mit Migration in from_dict()!

const DEF_LV := {"suck": 0, "tank": 0, "reach": 0, "pack": 0, "bag": 0, "shoes": 0, "bots": 0}
const DEF_C := {"day": 1, "clock": 0.0, "pan": 0, "ketchup": 0, "mg": 0, "armor": 0, "tune": 0, "drinks": 0, "kos": 0, "warned": 0, "redo_kos": 0}

var money := 0.0
var lv := {}
var berg := 1
var bags := 0
var earned := 0.0
var time := 0.0
var ms := 0
var done := false
var c := {}
var h := ""          # Höhenfeld (zstd + base64)
var tank := 0.0      # Tankinhalt wird mitgespeichert
var queue := 0.0     # Pommes in der Packmaschine


func _init(b: int = 1) -> void:
	berg = b
	lv = DEF_LV.duplicate()
	c = DEF_C.duplicate()


func to_dict() -> Dictionary:
	return {
		"version": Cfg.SAVE_VERSION, "money": money, "lv": lv, "berg": berg, "bags": bags,
		"earned": earned, "time": time, "ms": ms, "done": done, "c": c, "h": h,
		"tank": tank, "queue": queue,
	}


static func from_dict(d: Dictionary) -> GameState:
	var s := GameState.new(int(d.get("berg", 1)))
	# v1 (Web-Version) hatte kein "version"-Feld; Felder sind kompatibel, Höhenfeld nicht.
	var ver := int(d.get("version", 1))
	s.money = float(d.get("money", 0.0))
	s.bags = int(d.get("bags", 0))
	s.earned = float(d.get("earned", 0.0))
	s.time = float(d.get("time", 0.0))
	s.ms = int(d.get("ms", 0))
	s.done = bool(d.get("done", false))
	var l: Dictionary = d.get("lv", {})
	for k in DEF_LV: s.lv[k] = int(l.get(k, 0))
	var cc: Dictionary = d.get("c", {})
	for k in DEF_C:
		s.c[k] = float(cc.get(k, DEF_C[k])) if k == "clock" else int(cc.get(k, DEF_C[k]))
	if ver >= 2:
		s.h = str(d.get("h", ""))
		s.tank = float(d.get("tank", 0.0))
		s.queue = float(d.get("queue", 0.0))
	return s


func save_to_disk() -> void:
	var f := FileAccess.open(Cfg.SAVE_PATH + ".tmp", FileAccess.WRITE)
	if f == null: return
	f.store_string(JSON.stringify(to_dict()))
	f.close()
	DirAccess.rename_absolute(Cfg.SAVE_PATH + ".tmp", Cfg.SAVE_PATH)


static func load_from_disk() -> GameState:
	if not FileAccess.file_exists(Cfg.SAVE_PATH): return null
	var txt := FileAccess.get_file_as_string(Cfg.SAVE_PATH)
	var d = JSON.parse_string(txt)
	if typeof(d) != TYPE_DICTIONARY or not d.has("lv"): return null
	return from_dict(d)
