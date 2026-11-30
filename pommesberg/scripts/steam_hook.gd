class_name SteamHook
extends Node
## Dünne Schicht über GodotSteam. Ohne Plugin (oder ohne laufenden Steam-Client)
## passiert einfach nichts, das Spiel läuft trotzdem.
##
## Einrichten: GodotSteam-GDExtension aus der Asset Library nach addons/ legen,
## APP_ID unten eintragen und die Achievements in Steamworks mit genau diesen
## API-Namen anlegen (siehe docs/STEAM.md).

const APP_ID := 480   # 480 = Valves Testspiel "Spacewar". Durch eigene App-ID ersetzen!

const ACH := {
	"FIRST_BAG": "ACH_FIRST_BAG",       # erste Tüte verkauft
	"PCT_25": "ACH_PCT_25",
	"PCT_50": "ACH_PCT_50",
	"PCT_75": "ACH_PCT_75",
	"BERG_DONE": "ACH_BERG_DONE",       # ersten Berg geschafft
	"BERG_3": "ACH_BERG_3",             # dritten Berg geschafft
	"REDO_KO": "ACH_REDO_KO",           # Redo zum ersten Mal besiegt
	"REDO_5": "ACH_REDO_5",             # Redo fünfmal besiegt
	"ALL_BOTS": "ACH_ALL_BOTS",         # alle 8 Mini-Sauger
	"MILLIONAIRE": "ACH_MILLIONAIRE",   # 1.000.000 € Umsatz
}

var steam: Object = null
var ok := false
var _unlocked := {}


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	if not Engine.has_singleton("Steam"): return
	steam = Engine.get_singleton("Steam")
	if steam.has_method("steamInitEx"):
		var r = steam.steamInitEx(true, APP_ID)
		ok = typeof(r) == TYPE_DICTIONARY and int(r.get("status", 1)) == 0
	elif steam.has_method("steamInit"):
		var r = steam.steamInit(true, APP_ID)
		ok = typeof(r) == TYPE_DICTIONARY and int(r.get("status", 0)) == 1
	if ok: print("Steam verbunden")


func _process(_dt: float) -> void:
	if ok: steam.run_callbacks()


func unlock(key: String) -> void:
	if _unlocked.has(key): return
	_unlocked[key] = true
	if not ok or not ACH.has(key): return
	steam.setAchievement(ACH[key])
	steam.storeStats()
