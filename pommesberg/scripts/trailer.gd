extends Node
## Trailer-Regie. Zwei Fassungen mit festem Drehbuch:
##   --trailer          16:9, 50 s (sounds/trailer_music.ogg)
##   --trailer=tiktok   9:16, 22 s (sounds/tiktok_music.ogg), mit Untertiteln
## Optional --fps=60 (Standard). Sprecher: sounds/vo/*.ogg + cues.json (tools/make_voice.py).
##
## Rendern: tools/render_trailer.bat (Windows) bzw. tools/render_trailer.sh

var main: Node
var variant := "trailer"
var FPS := 60.0
var LENGTH := 50.0
var frame := 0
var T := 0.0
var dt := 1.0 / 60.0
var _done := {}
var _shot := ""
var ko_center := Vector3.ZERO

var music: AudioStreamPlayer
var music_gain := 1.0
var vo: Array = []                  # {t, dur, text, player, played}
var black: ColorRect
var type1: Label
var type2: Label
var endcard: Control
var caption: RichTextLabel

# Nachbearbeitung + Übergänge
var post: ColorRect
var pz := 0.0
var pzb := 0.0
var pdir := Vector2.ZERO
var pchroma := 0.0
var tr_rect: TextureRect
var tr_t := -1.0
var tr_dur := 0.4
var beats: Array = []
var _last_beat := -1


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	process_priority = 100
	for a in OS.get_cmdline_user_args():
		if a == "--trailer=tiktok": variant = "tiktok"
		if a.begins_with("--fps="): FPS = float(a.split("=")[1])
	dt = 1.0 / FPS
	LENGTH = 22.0 if variant == "tiktok" else 50.0
	beats = [[0.0, 9.0], [11.0, 17.0], [17.0, 19.0]] if variant == "tiktok" else [[4.0, 24.0], [26.0, 40.0], [40.0, 44.0]]
	if variant == "tiktok":
		get_window().content_scale_size = Vector2i(900, 1600)
		main.cam.keep_aspect = Camera3D.KEEP_WIDTH

	main.sfx.music_volume = 0.0
	main.sfx.volume = 0.5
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
	S.lv.suck = 12
	S.lv.tank = 14
	S.lv.reach = 4
	S.lv.pack = 8
	S.lv.bag = 10
	S.money = 1234.0
	main.hp = main._max_hp()
	main.hud.refresh_shop(S)
	main.hud.show_game_ui(false)
	main.hud.set_bars(0, 0.01)

	music = AudioStreamPlayer.new()
	music.stream = load("res://sounds/%s_music.ogg" % ("tiktok" if variant == "tiktok" else "trailer"))
	add_child(music)
	music.play()
	_load_vo()
	_build_layers()
	for a in OS.get_cmdline_user_args():
		if a.begins_with("--stills="):
			var st = load("res://tools/trailer_still.gd").new()
			st.tr = self
			st.out = a.split("=")[1].split(":")[0]
			for x in a.split("=")[1].split(":")[1].split(","): st.times.append(float(x))
			add_child(st)


func _load_vo() -> void:
	var path := "res://sounds/vo/cues.json"
	if not FileAccess.file_exists(path): return
	var d = JSON.parse_string(FileAccess.get_file_as_string(path))
	if typeof(d) != TYPE_DICTIONARY or not d.has(variant): return
	for c in d[variant]:
		var st = load("res://sounds/vo/" + str(c.file))
		if st == null: continue
		var p := AudioStreamPlayer.new()
		p.stream = st
		p.volume_db = 2.0
		add_child(p)
		vo.append({"t": float(c.t), "dur": float(c.dur), "text": str(c.text), "player": p, "played": false})


func _layer(n: int) -> CanvasLayer:
	var l := CanvasLayer.new()
	l.layer = n
	add_child(l)
	return l


func _full(c: Control) -> Control:
	c.set_anchors_preset(Control.PRESET_FULL_RECT)
	c.mouse_filter = Control.MOUSE_FILTER_IGNORE
	return c


func _build_layers() -> void:
	# 6: Endkarte, 7: Nachbearbeitung, 8: Schwarzbild/Schreibmaschine, 9: Übergänge, 10: Untertitel
	var el := _layer(6)
	endcard = _full(Control.new())
	endcard.visible = false
	el.add_child(endcard)
	_build_endcard_bg()

	var pl := _layer(7)
	post = _full(ColorRect.new()) as ColorRect
	var pm := ShaderMaterial.new()
	pm.shader = load("res://shaders/post.gdshader")
	post.material = pm
	post.visible = false
	pl.add_child(post)

	var bl := _layer(8)
	black = _full(ColorRect.new()) as ColorRect
	black.color = Color.BLACK
	bl.add_child(black)
	var c := _full(CenterContainer.new())
	black.add_child(c)
	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 14)
	c.add_child(v)
	type1 = _label("", 64, Cfg.ORANGE, main.hud.title_font)
	type2 = _label("", 30, Color(0.9, 0.88, 0.84), main.hud.semi_font)
	v.add_child(type1)
	v.add_child(type2)
	black.visible = variant == "trailer"

	var tl := _layer(9)
	tr_rect = _full(TextureRect.new()) as TextureRect
	tr_rect.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	tr_rect.stretch_mode = TextureRect.STRETCH_SCALE
	var tm := ShaderMaterial.new()
	tm.shader = load("res://shaders/transition.gdshader")
	tr_rect.material = tm
	tr_rect.visible = false
	tl.add_child(tr_rect)

	var cl := _layer(10)
	var anchor := Control.new()
	anchor.set_anchors_preset(Control.PRESET_CENTER)
	anchor.mouse_filter = Control.MOUSE_FILTER_IGNORE
	cl.add_child(anchor)
	caption = RichTextLabel.new()
	caption.bbcode_enabled = true
	caption.fit_content = true
	caption.scroll_active = false
	caption.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	caption.custom_minimum_size = Vector2(800, 0)
	caption.size = Vector2(800, 10)
	caption.position = Vector2(-400, 330)
	caption.mouse_filter = Control.MOUSE_FILTER_IGNORE
	caption.add_theme_font_override("normal_font", main.hud.title_font)
	caption.add_theme_font_size_override("normal_font_size", 68)
	caption.add_theme_constant_override("outline_size", 16)
	caption.add_theme_color_override("font_outline_color", Color(0.05, 0.03, 0.02))
	caption.visible = false
	anchor.add_child(caption)


func _label(txt: String, size: int, col: Color, font: Font) -> Label:
	var l := Label.new()
	l.text = txt
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", size)
	l.add_theme_color_override("font_color", col)
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	return l


func _build_endcard_bg() -> void:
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
	_full(bg)
	bg.stretch_mode = TextureRect.STRETCH_SCALE
	bg.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	endcard.add_child(bg)
	var img := Image.create(10, 56, false, Image.FORMAT_RGBA8)
	img.fill(Color("#f6c343"))
	img.fill_rect(Rect2i(0, 0, 10, 8), Color("#ffe08a"))
	img.fill_rect(Rect2i(7, 0, 3, 56), Color("#d9952a"))
	var rain := CPUParticles2D.new()
	rain.texture = ImageTexture.create_from_image(img)
	rain.amount = 180
	rain.lifetime = 3.0
	rain.preprocess = 3.0
	rain.emission_shape = CPUParticles2D.EMISSION_SHAPE_RECTANGLE
	var w := 900.0 if variant == "tiktok" else 1600.0
	rain.emission_rect_extents = Vector2(w * 0.6, 10)
	rain.position = Vector2(w / 2, -60)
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
func at(sec: float, key: String) -> bool:
	if T < sec or _done.has(key): return false
	_done[key] = true
	return true


func ease_io(x: float) -> float:
	x = clampf(x, 0, 1)
	return x * x * (3 - 2 * x)


func ease_out(x: float) -> float:
	x = clampf(x, 0, 1)
	return 1.0 - pow(1.0 - x, 3.0)


## Szenenwechsel. mode: -1 kein Übergang, sonst siehe shaders/transition.gdshader
func shot(name: String, cinematic: bool, bars := 0.0, ui := false, mode := -1, dur := 0.42) -> bool:
	if _shot == name: return false
	_shot = name
	if mode >= 0: transition(mode, dur)
	main.cinematic = cinematic
	main.hide_vm = cinematic
	if variant == "tiktok":
		bars = 0.0
		ui = false
	main.hud.set_bars(bars, 0.12)
	main.hud.show_game_ui(ui)
	main.hud.cross.visible = ui
	main.auto_suck = false
	return true


func transition(mode: int, dur := 0.42) -> void:
	var img := get_viewport().get_texture().get_image()
	if img == null or img.is_empty(): return
	var m := tr_rect.material as ShaderMaterial
	m.set_shader_parameter("old_tex", ImageTexture.create_from_image(img))
	m.set_shader_parameter("mode", mode)
	m.set_shader_parameter("p", 0.0)
	m.set_shader_parameter("aspect", float(img.get_width()) / img.get_height())
	tr_t = 0.0
	tr_dur = dur
	tr_rect.visible = true
	match mode:
		0: pdir = Vector2(-0.22, 0)
		1: pdir = Vector2(0.22, 0)
		2:
			pzb = 0.22
			pz = 0.12
		4: pchroma = 0.03
	main.sfx.play("whoosh")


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


func redo_walk(z0: float, z1: float, k: float) -> void:
	main.RD.g.position = Vector3(0.2, 0, lerpf(z0, z1, ease_io(k)))
	main.RD.g.rotation.y = 0.0
	main.RD.phase += dt * 7.0
	var sw := sin(main.RD.phase) * 0.6
	main.RD.legs[0].rotation.x = sw
	main.RD.legs[1].rotation.x = -sw
	main.RD.arms[0].rotation.x = -sw * 0.7
	main.RD.arms[1].rotation.x = sw * 0.7
	main.RD.cd = 10.0
	main.RD.tcd = 10.0


func shrink(per_sec: float) -> void:
	var m: Mountain = main.mtn
	for k in 6:
		var a := randf() * TAU
		var r := sqrt(randf()) * 12.0
		var x := cos(a) * r
		var z := sin(a) * r
		if m.height_at(x, z) > 0.2: m.dig(x, z, 2.2, per_sec * dt / 6.0)


func typewrite(l: Label, full: String, t0: float, cps := 26.0) -> void:
	l.text = full.substr(0, clampi(int((T - t0) * cps), 0, full.length()))


func fight_setup(slot: int) -> void:
	var S: GameState = main.S
	S.c.pan = 1
	S.c.ketchup = 1
	S.c.mg = 1
	S.tank = 3000
	main._sel_slot(slot)
	main.trauma = 0.3


func fight_tick(dist: float) -> void:
	redo_in_front(dist)
	main.auto_suck = true
	main.RD.cd = 10.0
	main.RD.tcd = 10.0
	main.RD.hp = maxf(main.RD.hp, 300)


func ko_orbit(k: float, r: float) -> void:
	ko_center = ko_center.lerp(main.RD.g.position, 0.05)
	var a := 1.2 + 1.4 * k
	cam_look(ko_center + Vector3(cos(a) * r, 1.8 + 0.5 * k, sin(a) * r), ko_center + Vector3(0, 1.0, 0), 55 if variant == "trailer" else 68)
	main.apply_shake(dt)
	if main.RD.state == "ko": main.RD.ko = minf(main.RD.ko, 2.0)


# ---------------- Ablauf ----------------
func _process(_d: float) -> void:
	T = frame / FPS
	frame += 1
	if variant == "tiktok": _tiktok()
	else: _trailer()
	_fx()
	_voice()
	if T >= LENGTH:
		print("Trailer fertig: %d Bilder" % frame)
		get_tree().quit()


func _fx() -> void:
	# Beat-Pulse
	for b in beats:
		if T >= b[0] and T < b[1]:
			var i := int((T - b[0]) / 0.5)
			var key := int(b[0] * 100) * 1000 + i
			if key != _last_beat:
				_last_beat = key
				var down := i % 4 == 0
				pz = maxf(pz, 0.035 if down else 0.016)
				pchroma = maxf(pchroma, 0.006 if down else 0.0025)
	# Abklingen
	var f := exp(-dt * 9.0)
	pz *= f
	pzb *= exp(-dt * 7.0)
	pdir *= exp(-dt * 7.0)
	pchroma *= exp(-dt * 8.0)
	var on := pz > 0.0008 or pzb > 0.002 or pdir.length() > 0.002 or pchroma > 0.0005
	post.visible = on
	if on:
		var m := post.material as ShaderMaterial
		m.set_shader_parameter("zoom", 1.0 + pz)
		m.set_shader_parameter("zoom_blur", pzb)
		m.set_shader_parameter("dir_blur", pdir)
		m.set_shader_parameter("chroma", pchroma)
	if tr_t >= 0.0:
		tr_t += dt
		var p := tr_t / tr_dur
		(tr_rect.material as ShaderMaterial).set_shader_parameter("p", clampf(p, 0, 1))
		if p >= 1.0:
			tr_t = -1.0
			tr_rect.visible = false
	if variant == "tiktok" and not main.cinematic:
		main.cam.fov = 66.0 + (3.0 if main.was_sucking else 0.0)


func _voice() -> void:
	var active := false
	var cur: Dictionary = {}
	for v in vo:
		if not v.played and T >= v.t:
			v.played = true
			v.player.play()
		if T >= v.t - 0.05 and T < v.t + v.dur + 0.15:
			active = true
			cur = v
	music_gain = lerpf(music_gain, 0.42 if active else 1.0, minf(1.0, dt * 10.0))
	music.volume_db = linear_to_db(music_gain)
	if variant != "tiktok": return
	if cur.is_empty() or T > cur.t + cur.dur + 0.1:
		caption.visible = false
		return
	var text: String = cur.text
	for k in {"Pommes Em Ge": "Pommes-MG", "zweiundzwanzig Uhr": "22 Uhr"}:
		text = text.replace(k, {"Pommes Em Ge": "Pommes-MG", "zweiundzwanzig Uhr": "22 Uhr"}[k])
	var words := text.split(" ")
	var n := clampi(int((T - cur.t) / maxf(0.3, cur.dur) * words.size() * 1.1) + 1, 1, words.size())
	var bb := "[center]"
	for i in n:
		var w := words[i].to_upper()
		bb += ("[color=#f6c343]%s[/color] " % w) if i == n - 1 else ("[color=#ffffff]%s[/color] " % w)
	caption.text = bb + "[/center]"
	caption.visible = true


# ---------------- 16:9-Trailer (50 s) ----------------
func _trailer() -> void:
	var S: GameState = main.S

	if T < 4.0:
		shot("intro", true)
		cam_look(Vector3(0, 1.6, -18.5), Vector3(0, 4, 0), 62)
		typewrite(type1, "BensoXXL · 23:58 Uhr", 0.3, 22)
		if T > 1.7: typewrite(type2, "Die Fritteuse macht komische Geräusche …", 1.7, 30)
		if T > 3.3: type1.position.x = randf_range(-6, 6)
	if at(4.0, "boom"):
		black.visible = false
		main.hud.flash(Color.WHITE, 0.5, 1.0)
		main.add_trauma(1.0)
		pzb = 0.3
		pz = 0.15

	if T >= 4.0 and T < 8.0:
		shot("dolly", true, 118.0)
		var k := ease_io((T - 4.0) / 4.0)
		cam_look(Vector3(0, 1.4 + 1.6 * k, -18.0 + 7.5 * k), Vector3(0, 3.0 + 3.0 * k, 0), 66 - 8 * k)
		main.apply_shake(dt)
	if at(4.5, "s1"): main.hud.slam("1.000.000 POMMES", Cfg.GOLD, 150, 2.4, 40, "MITTEN IM LADEN.")

	if T >= 8.0 and T < 10.0:
		shot("orbit", true, 118.0, false, 1)
		var k := (T - 8.0) / 2.0
		var a := 0.6 + 1.3 * ease_out(k)
		cam_look(Vector3(cos(a) * (14.0 - 3 * k), 9.0 - 2.0 * k, sin(a) * (14.0 - 3 * k)), Vector3(0, 3.5, 0), 60)

	if T >= 10.0 and T < 13.0:
		if shot("suck", false, 0.0, true, 2):
			main.combo_t = 6.0
			S.tank = 0
			main._sel_slot(0)
		var k := (T - 10.0) / 3.0
		fp(Vector3(-2.0 + 1.6 * k, 0, 12.2 - 0.4 * k), -0.18 + 0.3 * ease_io(k), -0.2)
		main.auto_suck = true
		main.combo_t += dt * 1.5
	if at(10.3, "s3"): main.hud.slam("SAUG ALLES WEG!", Cfg.ORANGE, 120, 1.6, -250)

	if T >= 13.0 and T < 15.0:
		shot("dump", false, 0.0, true, 0)
		fp(World.ZONE + Vector3(0.3, 0, -0.3), PI + 0.12 - 0.08 * ease_io((T - 13.0) / 2.0), 0.1)
		S.tank = maxf(S.tank, 4000.0)
	if at(13.2, "s4"): main.hud.slam("PACKEN!", Cfg.GOLD, 130, 1.2, -250)

	if T >= 15.0 and T < 17.0:
		if shot("sell", true, 118.0, false, 3): S.queue = 3000
		var k := ease_io((T - 15.0) / 2.0)
		cam_look(Vector3(7.0 + 1.5 * k, 2.3, 16.2 - 0.6 * k), Vector3(10.5, 1.4, 20), 58)
		main.apply_shake(dt)
		if frame % int(FPS * 0.3) == 0:
			main.juice.coins(Vector3(11.9, 2.5, 20), 10)
			main.sfx.play("coin")
	if at(15.2, "s5"): main.hud.slam("VERKAUFEN!", Color("#3cd27a"), 130, 1.2, -140, "KA-CHING!")

	if T >= 17.0 and T < 20.0:
		if shot("bots", true, 118.0, false, 2):
			S.lv.bots = 8
			main._sync_bots()
		var k := (T - 17.0) / 3.0
		var a := -0.4 + 0.9 * ease_io(k)
		cam_look(Vector3(cos(a) * 15.0, 13.0 - 2.0 * k, sin(a) * 15.0), Vector3(0, 1.0, 0), 58)
		main.apply_shake(dt)
	for e in [[17.0, "SAUGKRAFT MAX!", Cfg.GOLD], [18.0, "MINI-SAUGER ×8!", Color("#3cc8ff")], [19.0, "TURBO-TANK!", Color("#ff5a2a")]]:
		if at(e[0] + 0.05, "up%d" % int(e[0])):
			main.hud.slam(e[1], e[2], 110, 0.6, 0)
			main.sfx.play("pop")
			main.add_trauma(0.35)
			pz = 0.06
	if T >= 17.0 and T < 24.0: shrink(114000.0)

	if T >= 20.0 and T < 24.0:
		if shot("timelapse", true, 0.0, true, 5, 0.6): main.hud.cross.visible = false
		var k := (T - 20.0) / 4.0
		S.c.clock = lerpf(60.0, Cfg.DAYLEN - 3.0, k)
		S.money += 800.0 * dt * (1 + 6 * k)
		cam_look(Vector3(19.0 - 2 * k, 11.0 - 2 * k, -17.0 + 2 * k), Vector3(0, 1.0, 2), 62)
	if at(20.4, "s7"): main.hud.slam("JEDEN TAG …", Color.WHITE, 110, 1.6, 180)

	if T >= 24.0 and T < 26.0:
		if shot("22", true, 118.0, false, 4, 0.5):
			S.lv.bots = 0
			main._sync_bots()
			main.flicker_lights(1.6)
		S.c.clock = Cfg.DAYLEN - 0.5
		var k := (T - 24.0) / 2.0
		cam_look(Vector3(-3.0 + 1.0 * k, 1.5, -17.6), Vector3(0, 1.2, 0), 58 - 6 * k)
		main.apply_shake(dt)
	if at(24.2, "s8"):
		main.hud.slam("… BIS 22 UHR.", Color("#ff3b2f"), 140, 1.4, 0)
		main.hud.flash(Color.BLACK, 0.3, 0.9)

	if T >= 26.0 and T < 30.0:
		if shot("redo", true, 118.0, false, 2, 0.35):
			S.c.clock = Cfg.DAYLEN
			main._redo_start()
			main.RD.max = 900.0
			main.RD.hp = 900.0
		var k := (T - 26.0) / 4.0
		main.ppos = Vector3(0, 0, -11.0)
		redo_walk(-19.0, -14.6, k)
		cam_look(Vector3(0.9, 0.35 + 0.25 * k, -11.6 - 0.4 * k), main.RD.g.position + Vector3(0, 1.9, 0), 50 - 8 * k)
		main.apply_shake(dt)

	if T >= 30.0 and T < 36.0:
		var part := int((T - 30.0) / 2.0)
		var nm: String = ["pan", "ketchup", "mg"][part]
		if shot(nm, false, 0.0, true, [1, 4, 0][part], 0.38): fight_setup(part + 1)
		var k := fmod(T - 30.0, 2.0) / 2.0
		fp(Vector3(-5.0 + part * 0.8, 0, -15.8 + part * 0.4), -PI / 2 + 0.15 - part * 0.1 + 0.08 * k, [0.05, 0.08, 0.02][part])
		fight_tick([1.45, 5.0, 6.0][part])
	if at(30.2, "f1"): main.hud.slam("WEHR DICH!", Color("#ff3b2f"), 120, 1.2, -260)
	if at(32.1, "f2"): main.hud.slam("KETCHUP-BLASTER!", Color("#ff3b2f"), 100, 1.2, -260)
	if at(34.1, "f3"): main.hud.slam("POMMES-MG!", Cfg.GOLD, 120, 1.2, -260)

	if T >= 36.0 and T < 36.4:
		if shot("ko_hit", false, 0.0, false, 1, 0.3): main._sel_slot(1)
		fp(Vector3(-4.0, 0, -15.0), -PI / 2, 0.05)
		redo_in_front(1.4)
		main.RD.hp = 1.0
		main.auto_suck = true
		main.RD.cd = 10.0
		ko_center = main.RD.g.position
	if T >= 36.4 and T < 40.0:
		shot("ko", true, 118.0, false, 2, 0.3)
		ko_orbit((T - 36.4) / 3.6, 3.8)

	if T >= 40.0 and T < 44.0:
		if shot("clear", true, 118.0, false, 3, 0.5): _clear()
		var k := (T - 40.0) / 4.0
		var a := 0.3 + 0.5 * ease_io(k)
		cam_look(Vector3(cos(a) * 17.0, 7.5 + 2 * k, sin(a) * 17.0 + 2.0), Vector3(0, 2.0 + 2.0 * k, 0), 60)
		main.apply_shake(dt)
	if at(40.1, "clear_txt"): main.hud.slam("BERG GESCHAFFT!", Cfg.GOLD, 140, 1.4, -40)
	if at(42.0, "next"):
		_grow_next()
		main.hud.slam("DER NÄCHSTE IST", Color.WHITE, 90, 1.5, -60, "DOPPELT SO GROSS.")

	if at(44.0, "end"):
		shot("end", true, 0.0, false, 5, 0.55)
		endcard.visible = true
		pz = 0.12
		_endcard_anim(200, 64, "BALD AUF STEAM", "Jetzt auf die Wunschliste!")
	if T >= 49.2:
		black.visible = true
		type1.text = ""
		type2.text = ""
		black.color.a = clampf((T - 49.2) / 0.7, 0, 1)


# ---------------- TikTok (9:16, 22 s) ----------------
func _tiktok() -> void:
	var S: GameState = main.S

	if T < 2.0:
		shot("hook", true)
		var k := ease_io(T / 2.0)
		cam_look(Vector3(0, 0.5 + 1.2 * k, -16.5 + 3.5 * k), Vector3(0, 4.6 - 0.8 * k, 0), 74 - 6 * k)
		main.apply_shake(dt)
	if at(0.0, "boom"):
		main.add_trauma(0.8)
		pz = 0.12
		pzb = 0.2
	if at(0.1, "h1"): main.hud.slam("1.000.000\nPOMMES", Cfg.GOLD, 140, 1.5, -420)

	if T >= 2.0 and T < 4.0:
		if shot("suck", false, 0.0, false, 1, 0.35):
			main.combo_t = 7.5
			S.tank = 0
			main._sel_slot(0)
		var k := (T - 2.0) / 2.0
		fp(Vector3(-1.2 + 0.8 * k, 0, 12.4 - 0.3 * k), -0.1 + 0.2 * ease_io(k), -0.22)
		main.auto_suck = true
		main.combo_t += dt * 3.0
	if at(2.2, "h2"): main.hud.slam("ALLES\nWEGSAUGEN!", Cfg.ORANGE, 120, 1.2, -420)

	if T >= 4.0 and T < 6.0:
		if shot("sell", true, 0.0, false, 3, 0.45): S.queue = 3000
		var k := ease_io((T - 4.0) / 2.0)
		cam_look(Vector3(9.8 - 1.2 * k, 2.1, 16.0 - 0.3 * k), Vector3(11.6, 1.5, 20), 62)
		main.apply_shake(dt)
		if frame % int(FPS * 0.2) == 0:
			main.juice.coins(Vector3(11.9, 2.5, 20), 12)
			main.sfx.play("coin")
	if at(4.2, "h3"): main.hud.slam("KA-CHING!", Color("#3cd27a"), 130, 1.2, -420)

	if T >= 6.0 and T < 9.0:
		if shot("bots", true, 0.0, false, 2, 0.35):
			S.lv.bots = 8
			main._sync_bots()
		var k := (T - 6.0) / 3.0
		var a := -0.3 + 1.0 * ease_io(k)
		cam_look(Vector3(cos(a) * 12.0, 15.0 - 2.5 * k, sin(a) * 12.0), Vector3(0, 0.5, 0), 72)
		main.apply_shake(dt)
		shrink(280000.0)
	for e in [[6.2, Cfg.GOLD], [6.9, Color("#3cc8ff")], [7.6, Color("#ff5a2a")]]:
		if at(e[0], "u%d" % int(e[0] * 10)):
			main.hud.slam("UPGRADE!", e[1], 130, 0.45, -420)
			main.sfx.play("pop")
			main.add_trauma(0.35)
			pz = 0.06

	if T >= 9.0 and T < 11.0:
		if shot("22", true, 0.0, false, 4, 0.5):
			S.lv.bots = 0
			main._sync_bots()
			main.flicker_lights(1.7)
		S.c.clock = Cfg.DAYLEN - 0.5
		var k := (T - 9.0) / 2.0
		cam_look(Vector3(-2.0 + 1.0 * k, 1.5, -17.6), Vector3(0, 1.4, 0), 66 - 6 * k)
		main.apply_shake(dt)
	if at(9.1, "h5"):
		main.hud.slam("22:00", Color("#ff3b2f"), 170, 1.4, -420, "UHR")
		main.hud.flash(Color.BLACK, 0.3, 0.9)

	if T >= 11.0 and T < 13.0:
		if shot("redo", true, 0.0, false, 2, 0.3):
			S.c.clock = Cfg.DAYLEN
			main._redo_start()
			main.RD.max = 900.0
			main.RD.hp = 900.0
		var k := (T - 11.0) / 2.0
		main.ppos = Vector3(0, 0, -11.0)
		redo_walk(-19.0, -15.4, k)
		cam_look(Vector3(0.7, 0.35 + 0.3 * k, -11.8 - 0.3 * k), main.RD.g.position + Vector3(0, 1.7, 0), 64 - 8 * k)
		main.apply_shake(dt)

	if T >= 13.0 and T < 16.0:
		var part := 0 if T < 14.5 else 1
		if shot(["pan", "mg"][part], false, 0.0, false, [0, 1][part], 0.32): fight_setup([1, 3][part])
		var k := fmod(T - 13.0, 1.5) / 1.5
		fp(Vector3(-5.0 + part * 0.8, 0, -15.6), -PI / 2 + 0.1 - 0.05 * part + 0.06 * k, [0.05, 0.02][part])
		fight_tick([1.45, 5.5][part])
	if at(13.15, "h7"): main.hud.slam("BRATPFANNE!", Color("#ff3b2f"), 110, 1.0, -420)
	if at(14.6, "h8"): main.hud.slam("POMMES-MG!", Cfg.GOLD, 120, 1.0, -420)

	if T >= 16.0 and T < 16.25:
		if shot("ko_hit", false, 0.0, false, 0, 0.25): main._sel_slot(1)
		fp(Vector3(-4.0, 0, -15.0), -PI / 2, 0.05)
		redo_in_front(1.4)
		main.RD.hp = 1.0
		main.auto_suck = true
		main.RD.cd = 10.0
		ko_center = main.RD.g.position
	if T >= 16.25 and T < 17.0:
		shot("ko", true, 0.0, false, 2, 0.25)
		ko_orbit((T - 16.25) / 0.75, 3.4)

	if T >= 17.0 and T < 19.0:
		if shot("clear", true, 0.0, false, 3, 0.45): _clear()
		var k := (T - 17.0) / 2.0
		var a := 0.4 + 0.5 * ease_io(k)
		cam_look(Vector3(cos(a) * 17.0, 8.0 + 2 * k, sin(a) * 17.0 + 2.0), Vector3(0, 2.5 + 2.0 * k, 0), 74)
		main.apply_shake(dt)
	if at(17.5, "next"):
		_grow_next()
		main.hud.slam("DOPPELT\nSO GROSS!", Color.WHITE, 120, 1.2, -420)

	if at(19.0, "end"):
		shot("end", true, 0.0, false, 5, 0.5)
		endcard.visible = true
		pz = 0.12
		_endcard_anim(118, 58, "BALD AUF STEAM", "Wunschliste · Link in Bio")
	if T >= 21.3:
		black.visible = true
		black.color.a = clampf((T - 21.3) / 0.6, 0, 1)


func _clear() -> void:
	var S: GameState = main.S
	Engine.time_scale = 1.0
	main.RD.state = "off"
	main.RD.g.visible = false
	main.hud.boss.visible = false
	S.c.clock = 0.0
	main.mtn.clear()
	main.hud.clear_slams()
	main.hud.flash(Color.WHITE, 0.4, 0.8)
	for i in 4: main.juice.confetti(Vector3(randf_range(-8, 8), 2.5, randf_range(-6, 6)), 160, 1.3)


func _grow_next() -> void:
	main.mtn.generate(2, Cfg.total(2))
	main.mtn.scale = Vector3(1, 0.01, 1)
	var tw: Tween = main.mtn.create_tween()
	tw.tween_property(main.mtn, "scale", Vector3.ONE, 1.6).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	main.add_trauma(0.8)
	main.sfx.play("boom")
	pz = 0.1


func _endcard_anim(title_size: int, brand_size: int, sub_txt: String, pill_txt: String) -> void:
	var c := CenterContainer.new()
	_full(c)
	endcard.add_child(c)
	var v := VBoxContainer.new()
	v.alignment = BoxContainer.ALIGNMENT_CENTER
	v.add_theme_constant_override("separation", -10)
	c.add_child(v)
	var brand := _label("BensoXXL", brand_size, Cfg.ORANGE, main.hud.title_font)
	brand.add_theme_constant_override("outline_size", 12)
	brand.add_theme_color_override("font_outline_color", Color("#0b231d"))
	var title := _label("POMMESBERG", title_size, Cfg.GOLD, main.hud.title_font)
	title.add_theme_constant_override("outline_size", int(title_size * 0.17))
	title.add_theme_color_override("font_outline_color", Color("#0b231d"))
	title.add_theme_constant_override("shadow_offset_y", 14)
	title.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.5))
	var sub := _label(sub_txt, 56, Color.WHITE, main.hud.title_font)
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
	pill.add_child(_label(pill_txt, 40, Color.WHITE, main.hud.title_font))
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
	pc.pivot_offset = pc.size / 2
	title.scale = Vector2(3, 3)
	pc.scale = Vector2(0.4, 0.4)
	var short := variant == "tiktok"
	var tw := create_tween()
	tw.set_parallel(true)
	tw.tween_property(title, "modulate:a", 1.0, 0.1)
	tw.tween_property(title, "scale", Vector2.ONE, 0.35).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	tw.tween_property(brand, "modulate:a", 1.0, 0.4).set_delay(0.3)
	tw.tween_property(title, "scale", Vector2(1.05, 1.05), 4.5).set_delay(0.35).set_trans(Tween.TRANS_SINE)
	tw.tween_property(sub, "modulate:a", 1.0, 0.4).set_delay(0.8 if short else 2.0)
	tw.tween_property(pc, "modulate:a", 1.0, 0.2).set_delay(1.2 if short else 3.0)
	tw.tween_property(pc, "scale", Vector2.ONE, 0.35).set_delay(1.2 if short else 3.0).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
