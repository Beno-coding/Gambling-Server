extends SceneTree
## Selbsttest: godot --headless --path . --script res://tools/selftest.gd
## Prüft Saugen, Packen, Speichern/Laden und Migration eines alten Web-Spielstands.

var fails := 0

func check(ok: bool, what: String) -> void:
	print(("OK    " if ok else "FEHLER ") + what)
	if not ok: fails += 1

func _initialize() -> void:
	var m := Mountain.new()
	root.add_child(m)
	var m2 := Mountain.new()
	root.add_child(m2)
	await process_frame
	m.generate(1, Cfg.total(1))
	var r0 := m.remaining()
	check(absf(r0 - 1e6) < 1.0, "Berg hat 1.000.000 Pommes (%.1f)" % r0)
	var got := m.dig(0, 0, 0.6, 500)
	check(absf(got - 500) < 1.0, "dig liefert 500 Pommes (%.2f)" % got)
	for i in 50: m.tick(0.016)
	var r1 := m.remaining()
	check(absf(r0 - got - r1) < 1.0, "Nachrutschen erhält die Menge (%.2f)" % (r0 - got - r1))
	var packed := m.pack_heights()
	m2.generate(1, Cfg.total(1))
	check(m2.load_heights(packed), "Höhenfeld lädt")
	check(absf(m2.remaining() - r1) < 0.5, "Geladener Berg gleich groß (%.1f / %.1f)" % [m2.remaining(), r1])
	var hit = m.ray_hit(Vector3(0, 1.65, 12), Vector3(0, -0.1, -1).normalized(), 40.0)
	check(hit != null, "Raycast trifft den Berg")

	var s := GameState.new()
	s.money = 12.5
	s.lv.suck = 3
	s.c.day = 4
	s.h = packed
	s.save_to_disk()
	var s2 := GameState.load_from_disk()
	check(s2 != null and s2.money == 12.5 and s2.lv.suck == 3 and s2.c.day == 4 and s2.h == packed, "Spielstand Speichern/Laden")
	var old := {"money": 3.0, "lv": {"suck": 2}, "berg": 1, "c": {"pan": 1}, "h": "irgendwas"}
	var s3 := GameState.from_dict(old)
	check(s3.lv.tank == 0 and s3.lv.suck == 2 and s3.c.pan == 1 and s3.c.day == 1 and s3.h == "", "Migration v1 → v2")
	check(Cfg.fmt(1234.5) == "1.234,50 €" and Cfg.fmt_n(1000000) == "1.000.000" and Cfg.fmt_d(3.56, 1) == "3,6", "Deutsche Zahlen (%s, %s)" % [Cfg.fmt(1234.5), Cfg.fmt_d(3.56, 1)])
	DirAccess.remove_absolute(ProjectSettings.globalize_path(Cfg.SAVE_PATH))
	print("Fehler: %d" % fails)
	quit(1 if fails else 0)
