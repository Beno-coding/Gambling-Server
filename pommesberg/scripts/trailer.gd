extends Node
## Trailer-Regie: spielt ein festes Drehbuch ab (50 s, synchron zu sounds/trailer_music.ogg).
##
## Vorschau:  godot --path . -- --trailer
## Rendern:   godot --path . --write-movie build/trailer.avi --fixed-fps 30 --resolution 1920x1080 -- --trailer
##            (siehe tools/render_trailer.sh, macht daraus eine MP4)

const FPS := 30.0
const LENGTH := 50.0

var main: Node
var frame := 0
var T := 0.0
var _done := {}           # einmalige Ereignisse
var _shot := ""
var music: AudioStreamPlayer
var layer: CanvasLayer
var black: ColorRect
var type1: Label
var type2: Label
var endcard: Control
var rain: CPUParticles2D
var ko_center := Vector3.ZERO


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	process_priority = 100
	main.sfx.music_volume = 0.0
	main.sfx.volume = 0.55
	main.sfx.set_music("")
	main.no_save = true
	main.S = GameState.new()
	main.mtn.generate(1, Cfg.total(1))
	main._sync_bots()
	main._start()
	var S: GameState = main.S
	S.c.warned = 1
	S.ms = 19
	S.done = true
	S.c.clock = 30.0
	S.c.day = 1
	S.lv.suck = 12
	S.lv.tank = 14
	S.lv.reach = 4
	S.lv.pack = 8
	S.lv.bag = 10
	S.money = 1234.0
	main.hud.refresh_shop(S)
	main.hud.show_game_ui(false)
	main.hud.set_bars(0, 0.01)

	music = AudioStreamPlayer.new()
	music.stream = load("res://sounds/trailer_music.ogg")
	music.volume_db = 0
	add_child(music)
	music.play()

	layer = CanvasLayer.new()
	layer.layer = 8
	add_child(layer)
	black = ColorRect.new()
	black.color = Color.BLACK
	black.set_anchors_preset(Control.PRESET_FULL_RECT)
	black.mouse_filter = Control.MOUSE_FILTER_IGNORE
	layer.add_child(black)
	var c := CenterContainer.new()
	c.set_anchors_preset(Control.PRESET_FULL_RECT)
	black.add_child(c)
	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 14)
	c.add_child(v)
	type1 = _label("", 64, Cfg.ORANGE, main.hud.title_font)
	type2 = _label("", 30, Color(0.9, 0.88, 0.84), main.hud.semi_font)
	v.add_child(type1)
	v.add_child(type2)
	_build_endcard()
	for a in OS.get_cmdline_user_args():
		if a.begins_with("--stills="):
			var st = load("res://tools/trailer_still.gd").new()
			st.tr = self
			st.out = a.split("=")[1].split(":")[0]
			for x in a.split("=")[1].split(":")[1].split(","): st.times.append(float(x))
			add_child(st)


func _label(txt: String, size: int, col: Color, font: Font) -> Label:
	var l := Label.new()
	l.text = txt
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", size)
	l.add_theme_color_override("font_color", col)
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	return l


func _build_endcard() -> void:
	endcard = Control.new()
	endcard.set_anchors_preset(Control.PRESET_FULL_RECT)
	endcard.mouse_filter = Control.MOUSE_FILTER_IGNORE
	endcard.visible = false
	var el := CanvasLayer.new()
	el.layer = 7
	add_child(el)
	el.add_child(endcard)
	var bg := TextureRect.new()
	var g := Gradient.new()
	g.colors = PackedColorArray([Color("#2a7a68"), Color("#0e2e27")])
	var gt := GradientTexture2D.new()
	gt.gradient = g
	gt.fill = GradientTexture2D.FILL_RADIAL
	gt.fill_from = Vector2(0.5, 0.45)
	gt.fill_to = Vector2(1.1, 1.1)
	gt.width = 512
	gt.height = 512
	bg.texture = gt
	bg.set_anchors_preset(Control.PRESET_FULL_RECT)
	bg.stretch_mode = TextureRect.STRETCH_SCALE
	endcard.add_child(bg)
	# Pommes-Regen
	var img := Image.create(10, 56, false, Image.FORMAT_RGBA8)
	img.fill(Color("#f6c343"))
	img.fill_rect(Rect2i(0, 0, 10, 8), Color("#ffe08a"))
	img.fill_rect(Rect2i(7, 0, 3, 56), Color("#d9952a"))
	rain = CPUParticles2D.new()
	rain.texture = ImageTexture.create_from_image(img)
	rain.amount = 160
	rain.lifetime = 3.0
	rain.preprocess = 3.0
	rain.emission_shape = CPUParticles2D.EMISSION_SHAPE_RECTANGLE
	rain.emission_rect_extents = Vector2(1000, 10)
	rain.position = Vector2(800, -60)
	rain.direction = Vector2(0, 1)
	rain.spread = 10
	rain.gravity = Vector2(0, 500)
	rain.initial_velocity_min = 150
	rain.initial_velocity_max = 400
	rain.angle_min = -180
	rain.angle_max = 180
	rain.angular_velocity_min = -200
	rain.angular_velocity_max = 200
	rain.scale_amount_min = 0.6
	rain.scale_amount_max = 1.2
	rain.modulate = Color(1, 1, 1, 0.55)
	endcard.add_child(rain)


# ---------------- Hilfen ----------------
func once(key: String) -> bool:
	if _done.has(key): return false
	_done[key] = true
	return true


func at(sec: float, key: String) -> bool:
	return T >= sec and once(key)


func ease_io(x: float) -> float:
	x = clampf(x, 0, 1)
	return x * x * (3 - 2 * x)


func shot(name: String, cinematic: bool, bars := 0.0, ui := false) -> void:
	if _shot == name: return
	_shot = name
	main.cinematic = cinematic
	main.hide_vm = cinematic
	main.hud.set_bars(bars, 0.12)
	main.hud.show_game_ui(ui)
	main.hud.cross.visible = ui
	main.auto_suck = false


func cam_look(pos: Vector3, target: Vector3, fov := 60.0) -> void:
	var cam: Camera3D = main.cam
	cam.global_position = pos
	cam.look_at(target, Vector3.UP)
	cam.fov = fov


func fp(pos: Vector3, yaw: float, pitch: float) -> void:
	main.ppos = pos
	main.yaw = yaw
	main.pitch = pitch
	main.cam_y = pos.y + 1.65
	main.pvy = 0.0


func redo_in_front(dist: float) -> void:
	var f := Vector3(-sin(main.yaw), 0, -cos(main.yaw))
	var p: Vector3 = main.ppos + f * dist
	p.y = main.mtn.height_at(p.x, p.z)
	main.RD.g.position = p


func shrink(amount: float) -> void:
	var m: Mountain = main.mtn
	for k in 6:
		var a := randf() * TAU
		var r := sqrt(randf()) * 12.0
		var x := cos(a) * r
		var z := sin(a) * r
		if m.height_at(x, z) > 0.2: m.dig(x, z, 2.2, amount / 6.0)


func typewrite(l: Label, full: String, t0: float, cps := 26.0) -> void:
	var n := clampi(int((T - t0) * cps), 0, full.length())
	l.text = full.substr(0, n)


# ---------------- Drehbuch ----------------
func _process(_dt: float) -> void:
	T = frame / FPS
	frame += 1
	var dt := 1.0 / FPS
	var S: GameState = main.S

	# 0–4 s: Schwarzbild, Schreibmaschine
	if T < 4.0:
		shot("intro", true, 0.0)
		cam_look(Vector3(0, 1.6, -18.5), Vector3(0, 4, 0), 62)
		typewrite(type1, "BensoXXL · 23:58 Uhr", 0.3, 22)
		if T > 1.7: typewrite(type2, "Die Fritteuse macht komische Geräusche …", 1.7, 30)
		if T > 3.3: type1.position.x = randf_range(-6, 6)
	if at(4.0, "boom"):
		black.visible = false
		main.hud.flash(Color.WHITE, 0.5, 1.0)
		main.add_trauma(1.0)

	# 4–8 s: Kamerafahrt auf den Berg
	if T >= 4.0 and T < 8.0:
		shot("dolly", true, 118.0)
		var k := ease_io((T - 4.0) / 4.0)
		cam_look(Vector3(0, 1.4 + 1.6 * k, -18.0 + 7.5 * k), Vector3(0, 3.0 + 3.0 * k, 0), 66 - 8 * k)
		main.apply_shake(dt)
	if at(4.5, "s1"): main.hud.slam("1.000.000 POMMES", Cfg.GOLD, 150, 2.4, 40, "MITTEN IM LADEN.")

	# 8–10 s: schneller Orbit
	if T >= 8.0 and T < 10.0:
		shot("orbit", true, 118.0)
		var k := (T - 8.0) / 2.0
		var a := 0.6 + 1.3 * ease_io(k)
		cam_look(Vector3(cos(a) * (14.0 - 3 * k), 9.0 - 2.0 * k, sin(a) * (14.0 - 3 * k)), Vector3(0, 3.5, 0), 60)
	if at(8.0, "whoosh1"): main.sfx.play("whoosh")

	# 10–13 s: Saugen aus Ego-Sicht
	if T >= 10.0 and T < 13.0:
		if _shot != "suck":
			shot("suck", false, 0.0, true)
			main.combo_t = 6.0
			S.tank = 0
			main.slot = 0
			main._render_slots()
		var k := (T - 10.0) / 3.0
		fp(Vector3(-2.0 + 1.6 * k, 0, 12.2 - 0.4 * k), -0.18 + 0.3 * k, -0.2)
		main.auto_suck = true
		main.combo_t += dt * 1.5
	if at(10.3, "s3"): main.hud.slam("SAUG ALLES WEG!", Cfg.ORANGE, 120, 1.6, -250)

	# 13–15 s: Abladen an der Packstation
	if T >= 13.0 and T < 15.0:
		if _shot != "dump":
			shot("dump", false, 0.0, true)
			S.tank = 4000
		fp(World.ZONE + Vector3(0.3, 0, -0.3), PI + 0.12, 0.1)
		S.tank = maxf(S.tank, 4000.0)
	if at(13.2, "s4"): main.hud.slam("PACKEN!", Cfg.GOLD, 130, 1.2, -250)

	# 15–17 s: Tüten, Münzen, Geld
	if T >= 15.0 and T < 17.0:
		if _shot != "sell":
			shot("sell", true, 118.0)
			S.queue = 3000
		var k := (T - 15.0) / 2.0
		cam_look(Vector3(7.0 + 1.5 * k, 2.3, 16.2 - 0.6 * k), Vector3(10.5, 1.4, 20), 58)
		main.apply_shake(dt)
	if at(15.2, "s5"): main.hud.slam("VERKAUFEN!", Color("#3cd27a"), 130, 1.2, -140, "KA-CHING!")
	if T >= 15.0 and T < 17.0 and frame % 9 == 0:
		main.juice.coins(Vector3(11.9, 2.5, 20), 10)
		main.sfx.play("coin")

	# 17–20 s: Upgrade-Montage, Mini-Sauger, Berg schrumpft
	if T >= 17.0 and T < 20.0:
		if _shot != "bots":
			shot("bots", true, 118.0)
			S.lv.bots = 8
			main._sync_bots()
		var k := (T - 17.0) / 3.0
		var a := -0.4 + 0.9 * k
		cam_look(Vector3(cos(a) * 15.0, 13.0 - 2.0 * k, sin(a) * 15.0), Vector3(0, 1.0, 0), 58)
		main.apply_shake(dt)
	for e in [[17.0, "SAUGKRAFT MAX!", Cfg.GOLD], [18.0, "MINI-SAUGER ×8!", Color("#3cc8ff")], [19.0, "TURBO-TANK!", Color("#ff5a2a")]]:
		if at(e[0], "up%d" % int(e[0])):
			main.hud.slam(e[1], e[2], 110, 0.6, 0)
			main.hud.flash(Color.WHITE, 0.2, 0.35)
			main.sfx.play("pop")
			main.add_trauma(0.35)
	if T >= 17.0 and T < 24.0: shrink(3800.0)

	# 20–24 s: Zeitraffer bis zum Abend
	if T >= 20.0 and T < 24.0:
		if _shot != "timelapse":
			shot("timelapse", true, 0.0, true)
			main.hud.cross.visible = false
		var k := (T - 20.0) / 4.0
		S.c.clock = lerpf(60.0, Cfg.DAYLEN - 3.0, k)
		S.money += 800.0 * dt * (1 + 6 * k)
		cam_look(Vector3(19.0 - 2 * k, 11.0 - 2 * k, -17.0 + 2 * k), Vector3(0, 1.0, 2), 62)
	if at(20.4, "s7"): main.hud.slam("JEDEN TAG …", Color.WHITE, 110, 1.6, 180)

	# 24–26 s: Stille, 22 Uhr
	if T >= 24.0 and T < 26.0:
		if _shot != "22":
			shot("22", true, 118.0)
			S.lv.bots = 0
			main._sync_bots()
			main.flicker_lights(1.6)
		S.c.clock = Cfg.DAYLEN - 0.5
		var k22 := (T - 24.0) / 2.0
		cam_look(Vector3(-3.0 + 1.0 * k22, 1.5, -17.6), Vector3(0, 1.2, 0), 58 - 6 * k22)
		main.apply_shake(dt)
	if at(24.2, "s8"):
		main.hud.slam("… BIS 22 UHR.", Color("#ff3b2f"), 140, 1.4, 0)
		main.hud.flash(Color.BLACK, 0.3, 0.9)

	# 26–30 s: Redo kommt
	if at(26.0, "redo"):
		S.c.clock = Cfg.DAYLEN
		main._redo_start()
		main.RD.max = 900.0
		main.RD.hp = 900.0
	if T >= 26.0 and T < 30.0:
		shot("redo", true, 118.0)
		var k := (T - 26.0) / 4.0
		main.ppos = Vector3(0, 0, -11.0)
		main.RD.g.position = Vector3(0.2, 0, lerpf(-19.0, -14.6, ease_io(k)))
		main.RD.g.rotation.y = 0.0
		main.RD.phase += dt * 7.0
		var sw := sin(main.RD.phase) * 0.6
		main.RD.legs[0].rotation.x = sw
		main.RD.legs[1].rotation.x = -sw
		main.RD.arms[0].rotation.x = -sw * 0.7
		main.RD.arms[1].rotation.x = sw * 0.7
		cam_look(Vector3(0.9, 0.35 + 0.25 * k, -11.6 - 0.4 * k), main.RD.g.position + Vector3(0, 1.9, 0), 50 - 8 * k)
		main.apply_shake(dt)
		main.RD.cd = 10.0
		main.RD.tcd = 10.0

	# 30–36 s: Kampf-Montage
	if T >= 30.0 and T < 36.0:
		var part := int((T - 30.0) / 2.0)
		var name: String = ["pan", "ketchup", "mg"][part]
		if _shot != name:
			shot(name, false, 0.0, true)
			S.c.pan = 1
			S.c.ketchup = 1
			S.c.mg = 1
			S.tank = 3000
			main._sel_slot(part + 1)
			main.trauma = 0.3
		var k := fmod(T - 30.0, 2.0) / 2.0
		fp(Vector3(-5.0 + part * 0.8, 0, -15.8 + part * 0.4), -PI / 2 + 0.15 - part * 0.1 + 0.08 * k, [0.05, 0.08, 0.02][part])
		redo_in_front([1.45, 5.0, 6.0][part])
		main.auto_suck = true
		main.RD.cd = 10.0
		main.RD.tcd = 10.0
		main.RD.hp = maxf(main.RD.hp, 300)
	if at(30.2, "f1"): main.hud.slam("WEHR DICH!", Color("#ff3b2f"), 120, 1.2, -260)
	if at(32.1, "f2"): main.hud.slam("KETCHUP-BLASTER!", Color("#ff3b2f"), 100, 1.2, -260)
	if at(34.1, "f3"): main.hud.slam("POMMES-MG!", Cfg.GOLD, 120, 1.2, -260)

	# 36–40 s: K.O. in Zeitlupe
	if T >= 36.0 and T < 36.4:
		shot("ko_hit", false, 0.0, false)
		main._sel_slot(1)
		fp(Vector3(-4.0, 0, -15.0), -PI / 2, 0.05)
		redo_in_front(1.4)
		main.RD.hp = 1.0
		main.auto_suck = true
		main.RD.cd = 10.0
		ko_center = main.RD.g.position
	if T >= 36.4 and T < 40.0:
		shot("ko", true, 118.0)
		var k := (T - 36.4) / 3.6
		var c: Vector3 = main.RD.g.position
		ko_center = ko_center.lerp(c, 0.08)
		var a := 1.2 + 1.4 * k
		cam_look(ko_center + Vector3(cos(a) * 3.8, 1.8 + 0.5 * k, sin(a) * 3.8), ko_center + Vector3(0, 1.0, 0), 55)
		main.apply_shake(dt)
		if main.RD.state == "ko": main.RD.ko = minf(main.RD.ko, 2.0)

	# 40–44 s: Berg geschafft, nächster Berg wächst
	if at(40.0, "clear"):
		Engine.time_scale = 1.0
		main.RD.state = "off"
		main.RD.g.visible = false
		main.hud.boss.visible = false
		S.c.clock = 0.0
		main.mtn.clear()
		main.hud.slam("BERG GESCHAFFT!", Cfg.GOLD, 140, 1.4, -40)
		main.hud.flash(Color.WHITE, 0.4, 0.8)
		for i in 4: main.juice.confetti(Vector3(randf_range(-8, 8), 2.5, randf_range(-6, 6)), 160, 1.3)
	if T >= 40.0 and T < 44.0:
		shot("clear", true, 118.0)
		var k := (T - 40.0) / 4.0
		var a := 0.3 + 0.5 * k
		cam_look(Vector3(cos(a) * 17.0, 7.5 + 2 * k, sin(a) * 17.0 + 2.0), Vector3(0, 2.0 + 2.0 * k, 0), 60)
		main.apply_shake(dt)
	if at(42.0, "next"):
		main.mtn.generate(2, Cfg.total(2))
		main.mtn.scale = Vector3(1, 0.01, 1)
		var tw: Tween = main.mtn.create_tween()
		tw.tween_property(main.mtn, "scale", Vector3.ONE, 1.6).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
		main.hud.slam("DER NÄCHSTE IST", Color.WHITE, 90, 1.5, -60, "DOPPELT SO GROSS.")
		main.add_trauma(0.8)
		main.sfx.play("boom")

	# 44–50 s: Endkarte
	if at(44.0, "end"):
		endcard.visible = true
		main.hud.set_bars(0, 0.01)
		main.hud.flash(Color.WHITE, 0.5, 1.0)
		_endcard_anim()
	if T >= 49.2:
		black.visible = true
		type1.text = ""
		type2.text = ""
		black.color.a = clampf((T - 49.2) / 0.7, 0, 1)
	if T >= LENGTH:
		print("Trailer fertig: %d Bilder" % frame)
		get_tree().quit()


func _endcard_anim() -> void:
	var c := CenterContainer.new()
	c.set_anchors_preset(Control.PRESET_FULL_RECT)
	endcard.add_child(c)
	var v := VBoxContainer.new()
	v.alignment = BoxContainer.ALIGNMENT_CENTER
	v.add_theme_constant_override("separation", -10)
	c.add_child(v)
	var brand := _label("BensoXXL", 64, Cfg.ORANGE, main.hud.title_font)
	brand.add_theme_constant_override("outline_size", 12)
	brand.add_theme_color_override("font_outline_color", Color("#0b231d"))
	var title := _label("POMMESBERG", 200, Cfg.GOLD, main.hud.title_font)
	title.add_theme_constant_override("outline_size", 34)
	title.add_theme_color_override("font_outline_color", Color("#0b231d"))
	title.add_theme_constant_override("shadow_offset_y", 14)
	title.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.5))
	var sub := _label("BALD AUF STEAM", 56, Color.WHITE, main.hud.title_font)
	sub.add_theme_constant_override("outline_size", 10)
	sub.add_theme_color_override("font_outline_color", Color("#0b231d"))
	var pill := PanelContainer.new()
	var sb := StyleBoxFlat.new()
	sb.bg_color = Cfg.ORANGE
	sb.set_corner_radius_all(40)
	sb.content_margin_left = 40
	sb.content_margin_right = 40
	sb.content_margin_top = 12
	sb.content_margin_bottom = 12
	pill.add_theme_stylebox_override("panel", sb)
	var pl := _label("Jetzt auf die Wunschliste!", 40, Color.WHITE, main.hud.title_font)
	pill.add_child(pl)
	var pc := CenterContainer.new()
	pc.add_child(pill)
	v.add_child(brand)
	v.add_child(title)
	var gap := Control.new()
	gap.custom_minimum_size = Vector2(0, 40)
	v.add_child(gap)
	v.add_child(sub)
	var gap2 := Control.new()
	gap2.custom_minimum_size = Vector2(0, 26)
	v.add_child(gap2)
	v.add_child(pc)
	for n in [brand, title, sub, pc]: n.modulate.a = 0.0
	await get_tree().process_frame
	title.pivot_offset = title.size / 2
	brand.pivot_offset = brand.size / 2
	pc.pivot_offset = pc.size / 2
	title.scale = Vector2(3, 3)
	var tw := create_tween()
	tw.set_parallel(true)
	tw.tween_property(title, "modulate:a", 1.0, 0.1)
	tw.tween_property(title, "scale", Vector2.ONE, 0.35).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	tw.tween_property(brand, "modulate:a", 1.0, 0.4).set_delay(0.4)
	tw.tween_property(title, "scale", Vector2(1.05, 1.05), 4.5).set_delay(0.35).set_trans(Tween.TRANS_SINE)
	tw.tween_property(sub, "modulate:a", 1.0, 0.4).set_delay(2.0)
	pc.scale = Vector2(0.4, 0.4)
	tw.tween_property(pc, "modulate:a", 1.0, 0.2).set_delay(3.0)
	tw.tween_property(pc, "scale", Vector2.ONE, 0.35).set_delay(3.0).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
