extends Node3D
## BensoXXL – Pommesberg: Hauptlogik (Spieler, Sauger, Packstation, Bots, Kampf, Tag/Nacht).

const SLOTN := ["Sauger", "Fäuste", "Ketchup", "Pommes-MG"]
const ATTACK_NAMES := ["Saugen", "Hauen", "Spritzen", "Feuer"]

var S: GameState
var world: World
var mtn: Mountain
var sfx: Sfx
var hud: Hud
var steam: SteamHook
var cam: Camera3D

# Spieler
var ppos := Vector3(0, 0, 14)
var pvy := 0.0
var ground := true
var phase := 0.0
var hp := 100.0
var yaw := 0.0
var pitch := 0.05
var cam_y := 1.65

# Zustand
var started := false
var paused := false       # Pause-Menü
var finished := false     # Berg-geschafft-Bildschirm
var shop_mode := false    # Maus frei für den Shop
var sucking_input := false
var slot := 0
var last_w := 1
var wcd := 0.0
var swing := 0.0
var bag_acc := 0.0
var rem := 0.0
var rate_ema := 0.0
var ui_acc := 0.0
var save_acc := 0.0
var rem_acc := 0.0
var part_acc := 0.0
var full_warn := 0.0
var hurt_fx := 0.0
var shake := 0.0
var trauma := 0.0          # Screenshake 0..1
var combo_t := 0.0
var combo_gap := 0.0
var combo_lvl := 0
var was_sucking := false
var coin_t := 0.0
var money_t := 0.0
var whoosh_t := 0.0
var dumped := 0.0
var slowmo_t := 0.0
var juice: Juice
var cinematic := false     # Trailer steuert die Kamera
var hide_vm := false       # Ego-Modelle ausblenden
var auto_suck := false     # Trailer: saugen ohne Eingabe
var no_save := false       # Trailer/Tests: nie speichern
var ko_t := 0.0
var sens := 1.0
var t := 0.0

# Ego-Modelle
var gun: Node3D
var tip: Node3D
var can_fill: MeshInstance3D
var fist_g: Node3D
var pan_g: Node3D
var k_g: Node3D
var mg_g: Node3D
var barrels: Node3D
var mg_fill: MeshInstance3D
var marker: MeshInstance3D

# Effekte
var parts: Array = []
var p_idx := 0
var fry_mat: StandardMaterial3D
var fry_mesh: BoxMesh
var bags: Array = []
var bag_mesh: BoxMesh
var bag_mat: StandardMaterial3D
var band_mesh: BoxMesh
var shots: Array = []
var eshots: Array = []
var splats: Array = []
var ket_mesh: SphereMesh
var ket_mat: StandardMaterial3D
var pick_mesh: CylinderMesh
var pick_mat: StandardMaterial3D
var splat_mesh: CylinderMesh

# Bots + Redo
var bots: Array = []
var RD := {}


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	randomize()
	S = GameState.load_from_disk()
	if S == null: S = GameState.new()

	world = World.new()
	add_child(world)
	world.build()
	mtn = Mountain.new()
	add_child(mtn)
	mtn.generate(S.berg, Cfg.total(S.berg))
	if not mtn.load_heights(S.h) and S.h != "":
		push_warning("Höhenfeld im Spielstand defekt, Berg neu erzeugt.")
	sfx = Sfx.new()
	add_child(sfx)
	juice = Juice.new()
	add_child(juice)
	steam = SteamHook.new()
	add_child(steam)

	cam = Camera3D.new()
	cam.fov = 72
	cam.near = 0.05
	cam.far = 600
	add_child(cam)
	cam.make_current()

	_build_shared_meshes()
	_build_viewmodels()
	_build_particles()
	_sync_bots()
	RD = _make_redo()

	hud = Hud.new()
	add_child(hud)
	hud.buy_upgrade.connect(_buy_upgrade)
	hud.buy_weapon.connect(_buy_weapon)
	hud.select_slot.connect(_sel_slot)
	hud.drink_pressed.connect(_drink)
	hud.start_pressed.connect(_start)
	hud.next_berg_pressed.connect(_next_berg)
	hud.reset_confirmed.connect(func():
		_new_berg(1, false)
		_set_paused(false))
	hud.resume_pressed.connect(func(): _set_paused(false))
	hud.quit_pressed.connect(func():
		_save()
		get_tree().quit())
	hud.settings_changed.connect(_settings_changed)
	hud.set_start_count(Cfg.total(S.berg))
	_load_settings()

	ppos.x = 0
	ppos.z = 14
	hp = _max_hp()
	rem = mtn.remaining()
	_render_slots()
	hud.refresh_shop(S)
	_update_mouse()
	sfx.set_music("day")
	if OS.get_cmdline_user_args().size() > 0 and "--trailer" in " ".join(OS.get_cmdline_user_args()):
		var tr = load("res://scripts/trailer.gd").new()
		tr.main = self
		add_child(tr)
	elif OS.get_cmdline_user_args().size() > 0 and "--shot" in " ".join(OS.get_cmdline_user_args()):
		var d = load("res://scripts/devshot.gd").new()
		d.main = self
		add_child(d)


# ---------- Einstellungen ----------
func _load_settings() -> void:
	var cf := ConfigFile.new()
	if cf.load(Cfg.SETTINGS_PATH) == OK:
		hud.sens_slider.set_value_no_signal(cf.get_value("steuerung", "maus", 1.0))
		hud.vol_slider.set_value_no_signal(cf.get_value("ton", "lautstaerke", 0.8))
		hud.full_check.set_pressed_no_signal(cf.get_value("grafik", "vollbild", true))
	else:
		hud.full_check.set_pressed_no_signal(not OS.has_feature("editor"))
	_apply_settings()


func _settings_changed() -> void:
	_apply_settings()
	var cf := ConfigFile.new()
	cf.set_value("steuerung", "maus", hud.sens_slider.value)
	cf.set_value("ton", "lautstaerke", hud.vol_slider.value)
	cf.set_value("grafik", "vollbild", hud.full_check.button_pressed)
	cf.save(Cfg.SETTINGS_PATH)


func _apply_settings() -> void:
	sens = hud.sens_slider.value
	sfx.volume = hud.vol_slider.value
	var want_full := hud.full_check.button_pressed
	if DisplayServer.get_name() != "headless":
		var is_full := DisplayServer.window_get_mode() in [DisplayServer.WINDOW_MODE_FULLSCREEN, DisplayServer.WINDOW_MODE_EXCLUSIVE_FULLSCREEN]
		if want_full != is_full:
			DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_FULLSCREEN if want_full else DisplayServer.WINDOW_MODE_WINDOWED)


# ---------- Modelle ----------
func _m(c, rough := 0.6, metal := 0.0, emis = null, ee := 1.0) -> StandardMaterial3D:
	return World.mat(c, rough, metal, emis, ee)


func _build_shared_meshes() -> void:
	fry_mat = _m("#e9a93a", 0.5)
	fry_mesh = BoxMesh.new()
	fry_mesh.size = Vector3(0.05, 0.05, 0.3)
	bag_mesh = BoxMesh.new()
	bag_mesh.size = Vector3(0.36, 0.46, 0.24)
	bag_mat = _m("#f2e6cc", 0.8)
	band_mesh = BoxMesh.new()
	band_mesh.size = Vector3(0.37, 0.12, 0.25)
	band_mesh.material = _m("#1d5a4d", 0.6)
	ket_mesh = SphereMesh.new()
	ket_mesh.radius = 0.08
	ket_mesh.height = 0.16
	ket_mat = _m("#c8150c", 0.25)
	pick_mesh = CylinderMesh.new()
	pick_mesh.top_radius = 0.08
	pick_mesh.bottom_radius = 0.08
	pick_mesh.height = 0.32
	pick_mat = _m("#5f8f2f", 0.5)
	splat_mesh = CylinderMesh.new()
	splat_mesh.top_radius = 0.35
	splat_mesh.bottom_radius = 0.35
	splat_mesh.height = 0.004
	splat_mesh.radial_segments = 18
	# Deko-Tüten im Regal
	for y in [1.17, 1.77]:
		for k in 3:
			var b := _bag_node()
			b.position = Vector3(11.35 + k * 0.55, y, 20 + randf_range(-0.3, 0.3))
			b.rotation.y = randf_range(-0.4, 0.4)
			add_child(b)


func _bag_node() -> MeshInstance3D:
	var b := MeshInstance3D.new()
	b.mesh = bag_mesh
	b.material_override = bag_mat
	var band := MeshInstance3D.new()
	band.mesh = band_mesh
	b.add_child(band)
	return b


func _build_viewmodels() -> void:
	var W := world
	var teal := _m("#1d5a4d", 0.45, 0.2)
	var orange := _m("#ff7a1a", 0.5)
	var steel := _m("#d8dcdf", 0.3, 0.85)
	var dark := _m("#2b2f33", 0.6)
	var skin := _m("#f1c39b", 0.7)

	gun = Node3D.new()
	gun.scale = Vector3.ONE * 0.62
	cam.add_child(gun)
	var paint := _m("#1d6a5a", 0.32, 0.35)
	paint.clearcoat_enabled = true
	paint.clearcoat = 0.8
	paint.clearcoat_roughness = 0.15
	var chrome := World.tex_mat("metal_plate_02", Color("#eef1f4"), 0.25, 0.95, 0.45)
	var rubber := _m("#1b1c1f", 0.85)
	var accent := _m("#ff7a1a", 0.35, 0.2)
	var glow := _m("#ff9a3a", 0.3, 0.0, "#ff7a1a", 3.5)
	# Korpus
	var body := MeshInstance3D.new()
	var cap := CapsuleMesh.new()
	cap.radius = 0.078
	cap.height = 0.46
	body.mesh = cap
	body.material_override = paint
	body.rotation.x = PI / 2
	body.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	gun.add_child(body)
	W.cyl(0.081, 0.081, 0.03, accent, Vector3(0, 0, -0.12), gun, false, 24).rotation.x = PI / 2
	W.cyl(0.081, 0.081, 0.03, accent, Vector3(0, 0, 0.1), gun, false, 24).rotation.x = PI / 2
	# Motorgehäuse hinten mit Lüftungsrippen
	W.cyl(0.07, 0.085, 0.12, rubber, Vector3(0, 0, 0.26), gun, false, 24).rotation.x = PI / 2
	for k in 4:
		var rib := TorusMesh.new()
		rib.inner_radius = 0.07
		rib.outer_radius = 0.088
		var rmi := W._inst(rib, chrome, Vector3(0, 0, 0.215 + k * 0.026), gun, false)
		rmi.rotation.x = PI / 2
	W.cyl(0.05, 0.05, 0.02, glow, Vector3(0, 0, 0.325), gun, false, 20).rotation.x = PI / 2
	# Düse: Edelstahlrohr mit Trichter und Leuchtring
	W.cyl(0.036, 0.05, 0.5, chrome, Vector3(0, 0.005, -0.44), gun, false, 20).rotation.x = PI / 2
	var mouth := W.cyl(0.075, 0.04, 0.09, chrome, Vector3(0, 0.005, -0.72), gun, false, 24)
	mouth.rotation.x = PI / 2
	(mouth.mesh as CylinderMesh).cap_top = false
	(mouth.mesh as CylinderMesh).cap_bottom = false
	(mouth.material_override as StandardMaterial3D).cull_mode = BaseMaterial3D.CULL_DISABLED
	var tor := TorusMesh.new()
	tor.inner_radius = 0.068
	tor.outer_radius = 0.082
	var tmi := W._inst(tor, glow, Vector3(0, 0.005, -0.765), gun, false)
	tmi.rotation.x = PI / 2
	for z in [-0.3, -0.55]:
		var cl := TorusMesh.new()
		cl.inner_radius = 0.04
		cl.outer_radius = 0.055
		W._inst(cl, accent, Vector3(0, 0.005, z), gun, false).rotation.x = PI / 2
	# Glastank mit Pommes
	var glass := _m("#d8f0ff", 0.04, 0.0)
	glass.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	glass.albedo_color.a = 0.22
	glass.cull_mode = BaseMaterial3D.CULL_DISABLED
	glass.rim_enabled = true
	glass.rim = 0.6
	glass.metallic_specular = 1.0
	var cm := W.cyl(0.068, 0.068, 0.22, glass, Vector3(0, 0.15, 0.03), gun, false, 28)
	(cm.mesh as CylinderMesh).cap_top = false
	(cm.mesh as CylinderMesh).cap_bottom = false
	can_fill = W.cyl(0.062, 0.062, 0.21, _m("#f2b93b", 0.55, 0.0, "#6a3d00", 0.25), Vector3(0, 0.055, 0.03), gun, false, 24)
	W.cyl(0.074, 0.074, 0.025, chrome, Vector3(0, 0.265, 0.03), gun, false, 28)
	W.cyl(0.074, 0.074, 0.02, chrome, Vector3(0, 0.04, 0.03), gun, false, 28)
	W.cyl(0.02, 0.02, 0.05, accent, Vector3(0, 0.29, 0.03), gun, false, 12)
	var lbl := Label3D.new()
	lbl.text = "BensoXXL"
	lbl.font = W.title_font
	lbl.font_size = 64
	lbl.pixel_size = 0.0006
	lbl.modulate = Cfg.CREAM
	lbl.position = Vector3(0.08, 0.0, -0.02)
	lbl.rotation.y = PI / 2
	gun.add_child(lbl)
	tip = Node3D.new()
	tip.position = Vector3(0, 0.005, -0.77)
	gun.add_child(tip)
	# Griff, Abzug, Schlauch, Handschuh
	W.cyl(0.032, 0.038, 0.2, rubber, Vector3(0, -0.13, 0.12), gun, false, 16).rotation.x = 0.35
	W.box(Vector3(0.02, 0.05, 0.03), accent, Vector3(0, -0.085, 0.04), gun, false)
	var hose := TorusMesh.new()
	hose.inner_radius = 0.17
	hose.outer_radius = 0.215
	hose.rings = 32
	var hmi := W._inst(hose, _m("#2c3236", 0.6), Vector3(0, -0.17, 0.32), gun, false)
	hmi.rotation = Vector3(0, PI / 2, 0)
	var glove := _m("#ff7a1a", 0.7)
	var hand := MeshInstance3D.new()
	var hc := CapsuleMesh.new()
	hc.radius = 0.055
	hc.height = 0.17
	hand.mesh = hc
	hand.material_override = glove
	hand.position = Vector3(0.0, -0.16, 0.13)
	hand.rotation.x = 0.35
	gun.add_child(hand)
	W.cyl(0.065, 0.08, 0.4, _m("#1d5a4d", 0.8), Vector3(0.02, -0.27, 0.36), gun, false, 18).rotation.x = 1.15

	fist_g = Node3D.new()
	cam.add_child(fist_g)
	for x in [-0.2, 0.2]:
		W.sphere(0.07, skin, Vector3(x, -0.22, -0.42), fist_g, false).scale = Vector3(1, 0.85, 1.1)
		W.cyl(0.06, 0.07, 0.3, orange, Vector3(x * 1.1, -0.27, -0.25), fist_g, false).rotation.x = 1.2

	pan_g = Node3D.new()
	cam.add_child(pan_g)
	var pm := _m("#2b2f33", 0.35, 0.6)
	W.cyl(0.02, 0.025, 0.34, _m("#3a2418"), Vector3(0, 0, 0.12), pan_g, false).rotation.x = PI / 2
	W.cyl(0.17, 0.15, 0.035, pm, Vector3(0, 0, -0.16), pan_g, false, 24)
	var pt := TorusMesh.new()
	pt.inner_radius = 0.158
	pt.outer_radius = 0.182
	W._inst(pt, pm, Vector3(0, 0.02, -0.16), pan_g, false)
	W.sphere(0.07, skin, Vector3(0, -0.02, 0.22), pan_g, false)

	k_g = Node3D.new()
	cam.add_child(k_g)
	W.cyl(0.06, 0.065, 0.26, _m("#c8150c", 0.3), Vector3.ZERO, k_g, false).rotation.x = PI / 2
	W.cyl(0.035, 0.06, 0.06, _m("#ffffff"), Vector3(0, 0, -0.16), k_g, false).rotation.x = PI / 2
	W.cyl(0.01, 0.02, 0.06, _m("#ffffff"), Vector3(0, 0, -0.21), k_g, false).rotation.x = PI / 2
	W.box(Vector3(0.13, 0.05, 0.1), _m("#f6c343"), Vector3(0, 0, 0.02), k_g, false)
	W.sphere(0.07, skin, Vector3(0, -0.08, 0.08), k_g, false)

	mg_g = Node3D.new()
	cam.add_child(mg_g)
	barrels = Node3D.new()
	barrels.position.z = -0.3
	mg_g.add_child(barrels)
	W.box(Vector3(0.16, 0.14, 0.34), teal, Vector3.ZERO, mg_g, false)
	for k in 3:
		var a := k / 3.0 * TAU
		W.cyl(0.018, 0.018, 0.32, steel, Vector3(cos(a) * 0.035, sin(a) * 0.035, 0), barrels, false, 8).rotation.x = PI / 2
	var g2 := glass.duplicate() as StandardMaterial3D
	g2.albedo_color.a = 0.4
	W.box(Vector3(0.1, 0.1, 0.12), g2, Vector3(0, 0.12, 0.04), mg_g, false)
	W.box(Vector3(0.08, 0.16, 0.08), dark, Vector3(0, -0.14, 0.08), mg_g, false)
	W.sphere(0.07, skin, Vector3(0, -0.2, 0.1), mg_g, false)
	mg_fill = W.box(Vector3(0.085, 0.085, 0.1), _m("#f6c343"), Vector3(0, 0.12, 0.04), mg_g, false)

	var mp := PlaneMesh.new()
	mp.size = Vector2(2, 2)
	var mm := ShaderMaterial.new()
	mm.shader = load("res://shaders/ring.gdshader")
	mm.set_shader_parameter("color", Color(1, 1, 1, 0.6))
	mm.set_shader_parameter("inner", 0.85)
	mm.set_shader_parameter("fill_alpha", 0.0)
	mm.set_shader_parameter("ring_alpha", 1.0)
	marker = MeshInstance3D.new()
	marker.mesh = mp
	marker.material_override = mm
	marker.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	marker.visible = false
	add_child(marker)


func _build_particles() -> void:
	for i in 240:
		var m := MeshInstance3D.new()
		m.mesh = fry_mesh
		m.material_override = fry_mat
		m.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		m.visible = false
		add_child(m)
		parts.append({"m": m, "t": 1.0, "from": Vector3.ZERO, "to": Vector3.ZERO, "dur": 0.3, "kind": 0, "a": Vector3.RIGHT, "b": Vector3.UP, "ph": 0.0, "r": 0.3})


func _emit(from: Vector3, to: Vector3, dur: float, kind: int) -> void:
	var p: Dictionary = parts[p_idx % parts.size()]
	p_idx += 1
	p.m.visible = true
	p.t = 0.0
	p.from = from
	p.to = to
	p.dur = dur
	p.kind = kind
	p.m.rotation = Vector3(randf() * 6, randf() * 6, 0)
	var ax := (to - from).normalized()
	var a := ax.cross(Vector3.UP)
	if a.length() < 0.1: a = ax.cross(Vector3.RIGHT)
	a = a.normalized()
	p.a = a
	p.b = ax.cross(a).normalized()
	p.ph = randf() * TAU
	p.r = randf_range(0.15, 0.45)


func _pop(txt: String, pos: Vector3, col := Color.WHITE, size := 1.0) -> void:
	var l := Label3D.new()
	l.text = txt
	l.font = world.title_font
	l.font_size = 64
	l.pixel_size = 0.004 * size
	l.modulate = col
	l.outline_size = 14
	l.outline_modulate = Color(0, 0, 0, 0.6)
	l.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	l.no_depth_test = true
	l.fixed_size = false
	l.position = pos
	add_child(l)
	var tw := create_tween()
	tw.set_parallel(true)
	l.scale = Vector3.ONE * 0.3
	tw.tween_property(l, "scale", Vector3.ONE, 0.18).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	tw.tween_property(l, "position:y", pos.y + 0.9, 1.1)
	tw.tween_property(l, "modulate:a", 0.0, 1.1).set_ease(Tween.EASE_IN)
	tw.chain().tween_callback(l.queue_free)


# ---------- Mini-Sauger ----------
func _sync_bots() -> void:
	var W := world
	while bots.size() < S.lv.bots:
		var g := Node3D.new()
		W.cyl(0.45, 0.5, 0.25, _m("#1d5a4d", 0.45, 0.2), Vector3(0, 0.15, 0), g, true, 24)
		W.cyl(0.2, 0.25, 0.3, _m("#d8dcdf", 0.3, 0.85), Vector3(0, 0.4, 0), g)
		W.sphere(0.07, _m("#3cff9a", 0.4, 0.0, "#3cff9a", 2.0), Vector3(0, 0.58, 0), g)
		W.cyl(0.06, 0.08, 0.6, _m("#ff7a1a", 0.5), Vector3(0, 0.25, -0.5), g, true, 10).rotation.x = PI / 2
		var a := randf() * TAU
		g.position = Vector3(cos(a) * 16, 0, sin(a) * 16)
		add_child(g)
		bots.append({"g": g, "tx": 0.0, "tz": 0.0, "state": "pick", "t": 0.0, "ang": a})
	while bots.size() > S.lv.bots:
		var b: Dictionary = bots.pop_back()
		b.g.queue_free()


func _bot_target(b: Dictionary) -> void:
	b.ang += randf_range(-0.9, 0.9)
	var r := 14.0
	while r > 0.5 and mtn.height_at(cos(b.ang) * r, sin(b.ang) * r) < 0.25: r -= 0.25
	r = maxf(r + 0.55, 1.0)
	b.tx = cos(b.ang) * r
	b.tz = sin(b.ang) * r
	b.state = "go"


# ---------- Redo ----------
func _make_redo() -> Dictionary:
	var W := world
	var g := Node3D.new()
	var purple := _m("#6a2fa0", 0.55)
	purple.clearcoat_enabled = true
	purple.clearcoat = 0.4
	purple.clearcoat_roughness = 0.35
	var white := _m("#f6f6f6", 0.5)
	var sk := _m("#e7b28a", 0.55)
	sk.rim_enabled = true
	sk.rim = 0.3
	var blk := _m("#151417", 0.4)
	var gold := _m("#ffc83a", 0.2, 1.0)
	var shades := _m("#ff7a1a", 0.08, 0.6)
	var legs: Array = []
	var arms: Array = []
	var cap := func(r: float, h: float, m: Material, pos: Vector3, parent: Node3D, rot := Vector3.ZERO) -> MeshInstance3D:
		var mi := MeshInstance3D.new()
		var c := CapsuleMesh.new()
		c.radius = r
		c.height = h
		c.radial_segments = 20
		c.rings = 6
		mi.mesh = c
		mi.material_override = m
		mi.position = pos
		mi.rotation = rot
		parent.add_child(mi)
		return mi
	# Beine mit Sneakern
	for x in [-0.15, 0.15]:
		var l := Node3D.new()
		l.position = Vector3(x, 0.92, 0)
		g.add_child(l)
		cap.call(0.12, 0.86, purple, Vector3(0, -0.4, 0), l)
		W.box(Vector3(0.025, 0.72, 0.02), white, Vector3(0.115 if x > 0 else -0.115, -0.4, 0), l)
		var shoe: MeshInstance3D = cap.call(0.085, 0.32, white, Vector3(0, -0.84, 0.06), l, Vector3(PI / 2, 0, 0))
		shoe.scale = Vector3(1.15, 1, 0.8)
		W.box(Vector3(0.17, 0.035, 0.3), _m("#ff7a1a", 0.5), Vector3(0, -0.9, 0.06), l)
		legs.append(l)
	# Rumpf: Trainingsjacke mit Reißverschluss und Streifen
	var torso: MeshInstance3D = cap.call(0.32, 1.0, purple, Vector3(0, 1.35, 0), g)
	torso.scale = Vector3(1.0, 1.0, 0.78)
	W.box(Vector3(0.025, 0.62, 0.02), white, Vector3(0, 1.32, 0.255), g)
	W.box(Vector3(0.5, 0.05, 0.02), white, Vector3(0, 1.62, 0.23), g)
	var chain := TorusMesh.new()
	chain.inner_radius = 0.16
	chain.outer_radius = 0.19
	var ch := W._inst(chain, gold, Vector3(0, 1.73, 0.06), g, false)
	ch.rotation.x = 0.5
	W.sphere(0.05, gold, Vector3(0, 1.58, 0.26), g, false)
	# Kopf
	var head := W.sphere(0.27, sk, Vector3(0, 2.02, 0), g)
	head.scale = Vector3(1.0, 1.05, 0.95)
	for x in [-0.27, 0.27]: W.sphere(0.06, sk, Vector3(x, 2.0, 0.0), g).scale = Vector3(0.5, 1, 0.8)
	# Augen (über den Rand der Brille gucken), Brauen, Nase, Grinsen
	for x in [-0.1, 0.1]:
		W.sphere(0.055, white, Vector3(x, 2.07, 0.225), g, false)
		W.sphere(0.028, blk, Vector3(x * 0.9, 2.065, 0.27), g, false)
		var brow := W.box(Vector3(0.12, 0.03, 0.03), blk, Vector3(x, 2.15, 0.24), g, false)
		brow.rotation.z = -0.4 if x > 0 else 0.4
	var shade_bar := W.box(Vector3(0.36, 0.06, 0.03), shades, Vector3(0, 1.98, 0.255), g, false)
	shade_bar.rotation.x = -0.1
	W.sphere(0.04, sk, Vector3(0, 1.93, 0.27), g, false)
	var grin: MeshInstance3D = cap.call(0.025, 0.2, _m("#3a1414", 0.6), Vector3(0, 1.86, 0.24), g, Vector3(0, 0, PI / 2))
	grin.rotation.y = 0.0
	W.box(Vector3(0.12, 0.025, 0.01), white, Vector3(0.01, 1.868, 0.262), g, false)
	# Kappe verkehrt herum
	var hat := W.sphere(0.285, blk, Vector3(0, 2.07, -0.01), g)
	(hat.mesh as SphereMesh).is_hemisphere = true
	(hat.mesh as SphereMesh).height = 0.285
	hat.scale.y = 0.75
	var brim := W.cyl(0.17, 0.17, 0.025, blk, Vector3(0, 2.09, -0.3), g, true, 20)
	brim.scale = Vector3(1.0, 1.0, 0.75)
	W.box(Vector3(0.12, 0.06, 0.01), _m("#ff7a1a", 0.4), Vector3(0, 2.2, 0.26), g, false)
	# Arme mit Handschuh-Fäusten
	for x in [-0.42, 0.42]:
		var a := Node3D.new()
		a.position = Vector3(x, 1.7, 0)
		g.add_child(a)
		cap.call(0.095, 0.74, purple, Vector3(0, -0.33, 0), a)
		W.box(Vector3(0.02, 0.6, 0.02), white, Vector3(0.09 if x > 0 else -0.09, -0.33, 0), a)
		W.cyl(0.1, 0.1, 0.06, white, Vector3(0, -0.66, 0), a, true, 16)
		W.sphere(0.12, sk, Vector3(0, -0.76, 0), a).scale = Vector3(1, 0.9, 1.1)
		arms.append(a)
	var blob_m := _m("#000000")
	blob_m.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	blob_m.albedo_color.a = 0.3
	blob_m.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	W.cyl(0.7, 0.7, 0.005, blob_m, Vector3(0, 0.02, 0), g, false, 24)
	var tag := Label3D.new()
	tag.text = "REDO"
	tag.font = W.title_font
	tag.font_size = 90
	tag.pixel_size = 0.005
	tag.modulate = Color("#ff3b2f")
	tag.outline_size = 18
	tag.outline_modulate = Color("#1a0d1f")
	tag.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	tag.no_depth_test = true
	tag.position.y = 2.6
	g.add_child(tag)
	g.scale = Vector3.ONE * 1.15
	g.visible = false
	add_child(g)
	var mats := [purple, white, sk, blk, gold]
	for m in mats: m.emission_enabled = true
	return {"g": g, "legs": legs, "arms": arms, "mats": mats, "hp": 0.0, "max": 0.0, "state": "off", "cd": 0.0, "tcd": 3.0,
		"flash": 0.0, "phase": 0.0, "ko": 0.0, "vel": Vector3.ZERO, "stuck": 0.0, "detour": 0.0, "dside": 1}


func add_trauma(v: float) -> void:
	trauma = minf(1.0, trauma + v)


func apply_shake(dt: float) -> void:
	trauma = maxf(0.0, trauma - dt * 1.3)
	var k := trauma * trauma
	if k <= 0.0: return
	var n := t * 37.0
	cam.rotation.x += (sin(n * 1.13) + sin(n * 2.71) * 0.5) * k * 0.05
	cam.rotation.y += (sin(n * 1.37 + 2.0) + sin(n * 3.1) * 0.5) * k * 0.05
	cam.rotation.z += sin(n * 1.7 + 4.0) * k * 0.04
	cam.position += Vector3(sin(n * 2.3), sin(n * 2.9 + 1.0), 0) * k * 0.06


func hitstop(d := 0.06) -> void:
	if slowmo_t > 0.0: return
	Engine.time_scale = 0.05
	get_tree().create_timer(d, true, false, true).timeout.connect(func():
		if slowmo_t <= 0.0: Engine.time_scale = 1.0)


func slowmo(d := 1.4, scale := 0.28) -> void:
	slowmo_t = d
	Engine.time_scale = scale
	get_tree().create_timer(d, true, false, true).timeout.connect(func():
		slowmo_t = 0.0
		Engine.time_scale = 1.0)


func flicker_lights(d := 1.4) -> void:
	var tw := create_tween()
	var steps := int(d / 0.08)
	for i in steps:
		tw.tween_callback(func():
			for l in world.lamps: l.visible = randf() < 0.45 or i == steps - 1)
		tw.tween_interval(0.08)
	tw.tween_callback(func():
		for l in world.lamps: l.visible = true)


func _front(dist := 3.0, up := 0.5) -> Vector3:
	return cam.global_position + _cam_dir() * dist + Vector3(0, up, 0)


func _night_n() -> int: return S.c.day


func _redo_start() -> void:
	var n := _night_n()
	RD.max = round(120 * pow(1.45, n - 1))
	RD.hp = RD.max
	RD.state = "walk"
	RD.g.visible = true
	RD.g.position = Vector3(0, 0, -19)
	RD.g.rotation = Vector3.ZERO
	RD.cd = 1.0
	RD.tcd = 4.0
	RD.ko = 0.0
	hud.boss.visible = true
	hud.toast("Redo ist da! Nacht %d. Verteidige dich!" % n, true)
	hud.slam("REDO KOMMT!", Color("#ff3b2f"), 130, 1.2, -60, "NACHT %d" % n)
	hud.flash(Color(1, 0.1, 0.05), 0.6, 0.55)
	add_trauma(0.8)
	flicker_lights(1.4)
	juice.smoke(Vector3(0, 1.0, -19), 22)
	sfx.set_music("night")
	sfx.play("door")
	sfx.play("boom")
	sfx.play("alarm")
	sfx.play("laugh")


func _morning() -> void:
	S.c.day += 1
	S.c.clock = 0.0
	S.c.warned = 0
	RD.state = "off"
	RD.g.visible = false
	hud.boss.visible = false
	hp = _max_hp()
	for sh in eshots: sh.m.queue_free()
	eshots.clear()
	hud.toast("Tag %d beginnt. Heute um 22 Uhr kommt Redo wieder, stärker als gestern." % S.c.day)
	hud.slam("TAG %d" % S.c.day, Cfg.GOLD, 96, 0.8, -80)
	sfx.set_music("day")
	RD.g.rotation = Vector3.ZERO
	_render_slots()
	_save()


func _hurt_player(d: float) -> void:
	hp -= d
	hurt_fx = 1.0
	add_trauma(0.5)
	sfx.play("hurt")
	sfx.play("hit")
	if hp <= 0 and RD.state != "ko": _player_ko()


func _player_ko() -> void:
	hp = 0
	var loss := S.money * 0.25
	S.money -= loss
	S.c.kos += 1
	ko_t = 3.0
	hud.ko.visible = true
	hud.ko_txt.text = ("Redo hat dich erwischt und %s mitgenommen. Morgen früh geht's weiter." % Cfg.fmt(loss)) if loss > 0.005 else "Redo hat dich erwischt. Zum Glück hattest du kein Geld dabei."
	sfx.play("laugh")
	RD.state = "off"
	RD.g.visible = false
	hud.boss.visible = false


func _hit_redo(d: float, at: Vector3) -> void:
	if RD.state != "walk": return
	d *= _dmg_mul()
	RD.hp -= d
	RD.flash = 0.15
	sfx.play("hit")
	sfx.play("punch")
	hitstop(0.05 if d < 15 else 0.08)
	add_trauma(0.22)
	juice.ketchup(at, (at - cam.global_position).normalized() * -1.0 + Vector3.UP, 10)
	_pop("-%d" % round(d), at, Color("#ffd1c4"), 1.6)
	if RD.hp <= 0:
		RD.hp = 0.0
		RD.state = "ko"
		RD.ko = 0.0
		S.c.redo_kos += 1
		var rew := 25 * pow(1.7, _night_n() - 1)
		_earn(rew)
		_pop("+" + Cfg.fmt(rew), RD.g.position + Vector3(0, 2.6, 0), Cfg.GOLD, 2.0)
		sfx.play("fanfare")
		sfx.play("kaching")
		sfx.play("boom")
		hud.slam("K.O.!", Cfg.GOLD, 170, 1.2, -40, "+ " + Cfg.fmt(rew))
		hud.flash(Color.WHITE, 0.4, 0.7)
		add_trauma(0.7)
		slowmo(1.5, 0.25)
		var away: Vector3 = (RD.g.position - ppos)
		away.y = 0
		away = away.normalized() if away.length() > 0.01 else Vector3.FORWARD
		RD.vel = away * 7.0 + Vector3(0, 8.5, 0)
		juice.confetti(RD.g.position + Vector3(0, 2, 0), 220, 1.2)
		juice.coins(RD.g.position + Vector3(0, 2, 0), 24)
		hud.toast("Redo ist K.O.! Belohnung: %s" % Cfg.fmt(rew))
		steam.unlock("REDO_KO")
		if S.c.redo_kos >= 5: steam.unlock("REDO_5")


# ---------- Waffen ----------
func _max_hp() -> float: return 100.0 + 50 * S.c.armor
func _dmg_mul() -> float: return 1.0 + 0.25 * S.c.tune


func _owned(i: int) -> bool:
	return i < 2 or (i == 2 and S.c.ketchup > 0) or (i == 3 and S.c.mg > 0)


func _slot_name(i: int) -> String:
	return "Pfanne" if i == 1 and S.c.pan > 0 else SLOTN[i]


func _sel_slot(i: int) -> void:
	if not _owned(i): return
	slot = i
	if i > 0: last_w = i
	_render_slots()


func _cycle_slot(d: int) -> void:
	var i := slot
	for k in 4:
		i = (i + d + 4) % 4
		if _owned(i):
			_sel_slot(i)
			return


func _render_slots() -> void:
	var owned := []
	var names := []
	var subs := []
	for i in 4:
		owned.append(_owned(i))
		names.append(_slot_name(i))
		subs.append("Munition: Tank" if i == 3 else ("Pommes saugen" if i == 0 else ("bereit" if _owned(i) else "im Shop")))
	hud.render_slots(slot, owned, names, subs, S.c.drinks)


func _drink() -> void:
	if S.c.drinks <= 0 or hp >= _max_hp(): return
	S.c.drinks -= 1
	hp = minf(_max_hp(), hp + 60)
	sfx.play("drink")
	hud.toast("Energydrink! +60 Leben")
	_render_slots()
	hud.refresh_shop(S)


func _buy_upgrade(id: String) -> void:
	var u: Dictionary = {}
	for x in Cfg.UP:
		if x.id == id: u = x
	var l: int = S.lv[id]
	if l >= u.max: return
	var c: float = u.base * pow(u.g, l)
	if S.money < c: return
	S.money -= c
	S.lv[id] = l + 1
	sfx.play("buy")
	sfx.play("pop")
	hud.slam(u.name.to_upper() + "!", Cfg.GOLD, 70, 0.5, 140, "STUFE %d" % (l + 1))
	juice.coins(_front(1.6, -0.3), 10)
	_sync_bots()
	if S.lv.bots >= 8: steam.unlock("ALL_BOTS")
	hud.refresh_shop(S)
	_save()


func _buy_weapon(id: String) -> void:
	var w: Dictionary = {}
	for x in Cfg.WEAP:
		if x.id == id: w = x
	var v: int = S.c[id]
	var c: float = w.base * pow(w.g, v) if w.type == "lvl" else w.price
	if S.money < c: return
	if w.type == "own":
		if v > 0: return
		S.c[id] = 1
		S.money -= c
		var s := 1 if id == "pan" else (2 if id == "ketchup" else 3)
		hud.toast("%s gekauft! Taste %d" % [w.name, s + 1])
		hud.slam(w.name.to_upper() + "!", Color("#ff5a2a"), 76, 0.7, 140, "TASTE %d" % (s + 1))
		_sel_slot(s)
	else:
		if v >= w.max: return
		S.c[id] = v + 1
		S.money -= c
		if id == "armor": hp += 50
	sfx.play("buy")
	_render_slots()
	hud.refresh_shop(S)
	_save()


func _cam_dir() -> Vector3:
	return -cam.global_transform.basis.z


func _fire_shot(kind: int) -> void:
	var sp := 30.0 if kind == 1 else 24.0
	var dir := _cam_dir()
	var m := MeshInstance3D.new()
	m.mesh = fry_mesh if kind == 1 else ket_mesh
	m.material_override = fry_mat if kind == 1 else ket_mat
	add_child(m)
	var from := (k_g if slot == 2 else mg_g).global_position + dir * 0.35
	m.global_position = from
	m.look_at(from + dir, Vector3.UP)
	shots.append({"m": m, "v": dir * sp, "dmg": 4.0 if kind == 1 else 12.0, "kind": kind, "life": 2.0})


func _attack() -> void:
	if slot == 1:
		swing = 1.0
		sfx.play("swing")
		var rp: Vector3 = RD.g.position
		var dx := rp.x - ppos.x
		var dz := rp.z - ppos.z
		var dd := maxf(0.001, sqrt(dx * dx + dz * dz))
		var fx := -sin(yaw)
		var fz := -cos(yaw)
		var rng := 2.4 if S.c.pan > 0 else 1.9
		if RD.state == "walk" and dd < rng and (dx * fx + dz * fz) / dd > 0.45:
			_hit_redo(20.0 if S.c.pan > 0 else 6.0, rp + Vector3(0, 2, 0))
			RD.g.position.x += dx / dd * 0.5
			RD.g.position.z += dz / dd * 0.5
		wcd = 0.55 if S.c.pan > 0 else 0.42
	elif slot == 2:
		_fire_shot(0)
		sfx.play("squirt")
		swing = 0.6
		wcd = 0.3
	elif slot == 3:
		if S.tank < 1:
			if wcd <= 0:
				hud.toast("Pommes-MG leer! Erst Pommes saugen.", true)
				wcd = 1.0
			return
		S.tank -= 1
		_fire_shot(1)
		sfx.play("mg", 0.05)
		swing = 0.35
		wcd = 0.07


func _splat(x: float, y: float, z: float) -> void:
	if splats.size() > 40:
		splats[0].m.queue_free()
		splats.pop_front()
	var m := MeshInstance3D.new()
	m.mesh = splat_mesh
	var sm := _m("#a8120a", 0.2)
	sm.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	sm.albedo_color.a = 0.85
	m.material_override = sm
	m.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	m.position = Vector3(x, y + 0.03, z)
	m.scale = Vector3.ONE * randf_range(0.6, 1.3)
	add_child(m)
	splats.append({"m": m, "t": 0.0, "mat": sm})


# ---------- Spielablauf ----------
func _start() -> void:
	if started: return
	started = true
	hud.start_ov.visible = false
	_update_mouse()


func _set_paused(on: bool) -> void:
	if not started or finished: return
	paused = on
	hud.pause_ov.visible = on
	if on: _save()
	_update_mouse()


func _update_mouse() -> void:
	var free := not started or paused or finished or shop_mode
	Input.mouse_mode = Input.MOUSE_MODE_VISIBLE if free else Input.MOUSE_MODE_CAPTURED
	hud.shop.visible = shop_mode and started and not paused and not finished
	hud.shop_hint.visible = started and not shop_mode and not paused and not finished
	hud.cross.visible = not free


func _earn(g: float) -> void:
	S.money += g
	S.earned += g
	if S.earned >= 1e6: steam.unlock("MILLIONAIRE")


func _finish() -> void:
	S.done = true
	finished = true
	sfx.set_hum(false, 0)
	var m := int(S.time / 60)
	var s := int(fmod(S.time, 60))
	hud.show_done([["Pommes verpackt", Cfg.fmt_n(Cfg.total(S.berg))], ["Tüten verkauft", Cfg.fmt_n(S.bags)],
		["Umsatz", Cfg.fmt(S.earned)], ["Spielzeit", "%d min %d s" % [m, s]]])
	sfx.play("fanfare")
	sfx.play("boom")
	juice.confetti(_front(4.0, 2.0), 400, 1.5)
	add_trauma(0.6)
	steam.unlock("BERG_DONE")
	if S.berg >= 3: steam.unlock("BERG_3")
	_update_mouse()
	_save()


func _next_berg() -> void:
	_new_berg(S.berg + 1, true)
	hud.done_ov.visible = false
	finished = false
	ppos = Vector3(0, 0, 14)
	hud.set_start_count(Cfg.total(S.berg))
	hud.toast("Berg %d: %s Pommes. Viel Spaß!" % [S.berg, Cfg.fmt_n(Cfg.total(S.berg))])
	_update_mouse()


func _new_berg(b: int, keep: bool) -> void:
	var c: Dictionary = S.c if keep else {}
	S = GameState.new(b)
	if keep: S.c = c
	mtn.generate(S.berg, Cfg.total(S.berg))
	_sync_bots()
	for x in bags: x.m.queue_free()
	bags.clear()
	rem = mtn.remaining()
	hp = _max_hp()
	if RD.state != "off":
		RD.state = "off"
		RD.g.visible = false
		hud.boss.visible = false
	slot = 0
	_render_slots()
	hud.refresh_shop(S)
	_save()


func _save() -> void:
	if no_save: return
	S.h = mtn.pack_heights()
	S.save_to_disk()


func _notification(what: int) -> void:
	if what == NOTIFICATION_WM_CLOSE_REQUEST:
		_save()
	elif what == NOTIFICATION_APPLICATION_FOCUS_OUT:
		if started and not paused and not finished: _set_paused(true)


# ---------- Eingabe ----------
func _unhandled_input(e: InputEvent) -> void:
	if e is InputEventMouseMotion and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED:
		var k := 0.0022 * sens
		yaw -= e.relative.x * k
		pitch = clampf(pitch - e.relative.y * k, -1.4, 1.3)
	elif e is InputEventMouseButton:
		if e.pressed and not started: return
		if e.button_index == MOUSE_BUTTON_LEFT:
			if e.pressed and Input.mouse_mode != Input.MOUSE_MODE_CAPTURED and started and not paused and not finished:
				if not shop_mode: _update_mouse()
				return
			sucking_input = e.pressed and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED
		elif e.button_index == MOUSE_BUTTON_RIGHT and e.pressed and shop_mode:
			shop_mode = false
			_update_mouse()
		elif e.pressed and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED:
			if e.button_index == MOUSE_BUTTON_WHEEL_DOWN: _cycle_slot(1)
			elif e.button_index == MOUSE_BUTTON_WHEEL_UP: _cycle_slot(-1)


func _input(e: InputEvent) -> void:
	if e is InputEventKey and e.pressed and not e.echo:
		var kc: int = e.physical_keycode
		match kc:
			KEY_ESCAPE:
				if shop_mode:
					shop_mode = false
					_update_mouse()
				elif started and not finished: _set_paused(not paused)
			KEY_F11:
				hud.full_check.button_pressed = not hud.full_check.button_pressed
			KEY_ENTER, KEY_KP_ENTER:
				if not started: _start()
			KEY_M:
				sfx.muted = not sfx.muted
				hud.toast("Ton aus" if sfx.muted else "Ton an")
		if not started or paused or finished: return
		match kc:
			KEY_TAB:
				get_viewport().set_input_as_handled()
				shop_mode = not shop_mode
				sucking_input = false
				_update_mouse()
			KEY_1: _sel_slot(0)
			KEY_2: _sel_slot(1)
			KEY_3: _sel_slot(2)
			KEY_4: _sel_slot(3)
			KEY_Q: _sel_slot(last_w if slot == 0 else 0)
			KEY_H: _drink()
			KEY_SPACE: _jump()


func _jump() -> void:
	if started and not paused and ground:
		pvy = 6.0 + 0.35 * S.lv.shoes
		ground = false


func _move_input() -> Vector2:
	var v := Vector2.ZERO
	if Input.is_physical_key_pressed(KEY_W) or Input.is_physical_key_pressed(KEY_UP): v.y += 1
	if Input.is_physical_key_pressed(KEY_S) or Input.is_physical_key_pressed(KEY_DOWN): v.y -= 1
	if Input.is_physical_key_pressed(KEY_A) or Input.is_physical_key_pressed(KEY_LEFT): v.x -= 1
	if Input.is_physical_key_pressed(KEY_D) or Input.is_physical_key_pressed(KEY_RIGHT): v.x += 1
	# Gamepad (linker Stick)
	var jx := Input.get_joy_axis(0, JOY_AXIS_LEFT_X)
	var jy := Input.get_joy_axis(0, JOY_AXIS_LEFT_Y)
	if absf(jx) > 0.15 or absf(jy) > 0.15: v += Vector2(jx, -jy)
	return v


# ---------- Hauptschleife ----------
func _process(delta: float) -> void:
	var dt := minf(delta, 0.05)
	t += dt
	var run := started and not paused and not finished
	var earned := 0.0
	if run: S.time += dt

	# Gamepad-Umsehen
	var rx := Input.get_joy_axis(0, JOY_AXIS_RIGHT_X)
	var ry := Input.get_joy_axis(0, JOY_AXIS_RIGHT_Y)
	if run and (absf(rx) > 0.15 or absf(ry) > 0.15):
		yaw -= rx * dt * 2.6 * sens
		pitch = clampf(pitch - ry * dt * 2.0 * sens, -1.4, 1.3)

	# Bewegung
	var mv := _move_input() if run and not shop_mode else Vector2.ZERO
	var ml := mv.length()
	var spd := 0.0
	if ml > 0.08:
		var sp := Cfg.speed(S.lv.shoes) * minf(1.0, ml)
		mv /= ml
		spd = sp
		var fx := -sin(yaw)
		var fz := -cos(yaw)
		var rxx := cos(yaw)
		var rzz := -sin(yaw)
		ppos.x += (fx * mv.y + rxx * mv.x) * sp * dt
		ppos.z += (fz * mv.y + rzz * mv.x) * sp * dt
	ppos = world.push_out(ppos, 0.35)
	var gh := mtn.height_at(ppos.x, ppos.z)
	pvy -= 20 * dt
	ppos.y += pvy * dt
	if ppos.y <= gh:
		ppos.y = gh
		pvy = 0
		ground = true
	elif ppos.y - gh > 0.15:
		ground = false
	phase += spd * dt * 2.2
	var bob := sin(phase * 2) * 0.04 * minf(1.0, spd / 3.0) if ground else 0.0
	cam_y += (ppos.y + 1.65 - cam_y) * minf(1.0, dt * 16)
	if not cinematic:
		cam.position = Vector3(ppos.x, cam_y + bob, ppos.z)
		cam.rotation = Vector3(pitch, yaw, 0)
		cam.fov = lerpf(cam.fov, 72.0 + (3.0 + combo_lvl * 0.8 if was_sucking else 0.0), minf(1.0, dt * 5.0))

	# Saugen / Angreifen
	var cap := Cfg.tank(S.lv.tank)
	var pad_fire := Input.get_joy_axis(0, JOY_AXIS_TRIGGER_RIGHT) > 0.4
	var act := run and ko_t <= 0 and not shop_mode and (sucking_input or auto_suck or Input.is_physical_key_pressed(KEY_E) or pad_fire)
	var want := act and slot == 0
	wcd -= dt
	if act and slot > 0 and wcd <= 0: _attack()
	var o := cam.global_position
	var dir := _cam_dir()
	var hit = mtn.ray_hit(o, dir, Cfg.reach(S.lv.reach))
	var can := hit != null
	if slot > 0: hud.set_cross(0)
	elif can: hud.set_cross(1)
	elif mtn.ray_hit(o, dir, 40.0) != null: hud.set_cross(2)
	else: hud.set_cross(0)
	marker.visible = can and slot == 0 and run
	var rad := Cfg.radius(S.lv.suck)
	if can:
		marker.position = hit + Vector3(0, 0.05, 0)
		marker.scale = Vector3.ONE * rad * ((0.9 + sin(t * 30) * 0.08) if want else 1.0)
	var sucking := false
	if want and can:
		if S.tank < cap - 0.5:
			var got := mtn.dig(hit.x, hit.z, rad, minf(Cfg.suck(S.lv.suck) * (1.0 + 0.2 * combo_lvl) * dt, cap - S.tank))
			S.tank += got
			sucking = got > 0
			if sucking: sfx.play("tick", 0.07)
		elif t > full_warn:
			full_warn = t + 2.5
			sfx.play("full")
			hud.toast("Tank voll! Ab zur Packstation.", true)
	sfx.set_hum(sucking, S.tank / cap)
	# Combo: wer dranbleibt, saugt schneller
	if sucking:
		combo_t += dt
		combo_gap = 0.0
	else:
		combo_gap += dt
		if combo_gap > 0.8: combo_t = 0.0
	var nl := mini(5, int(combo_t / 2.5))
	if nl != combo_lvl:
		if nl > combo_lvl:
			sfx.play("pop")
			add_trauma(0.12)
		combo_lvl = nl
		hud.set_combo(combo_lvl, 1.0 + 0.2 * combo_lvl)
	was_sucking = sucking
	juice.crumbs.emitting = sucking
	if sucking:
		juice.crumbs.global_position = hit + Vector3(0, 0.1, 0)
		juice.crumbs.emission_sphere_radius = rad * 0.7
		trauma = maxf(trauma, 0.16 + 0.05 * combo_lvl)
	var tip_w := tip.global_position
	if sucking:
		part_acc += dt * minf(110, Cfg.suck(S.lv.suck) * 1.5 + 25)
		while part_acc > 1:
			part_acc -= 1
			_emit(Vector3(hit.x + randf_range(-0.5, 0.5) * rad, hit.y + 0.05, hit.z + randf_range(-0.5, 0.5) * rad), tip_w, randf_range(0.15, 0.3), 0)
		var jit := 0.004 + 0.002 * combo_lvl
		gun.position = Vector3(0.22 + randf_range(-jit, jit), -0.2 + randf_range(-jit, jit), -0.38 + 0.02)
	else:
		gun.position = Vector3(0.22 + sin(phase) * 0.008, -0.2 + absf(bob) * 0.3, -0.38)
	gun.visible = slot == 0 and not hide_vm
	k_g.visible = slot == 2 and not hide_vm
	mg_g.visible = slot == 3 and not hide_vm
	pan_g.visible = slot == 1 and S.c.pan > 0 and not hide_vm
	fist_g.visible = slot == 1 and S.c.pan == 0 and not hide_vm
	swing = maxf(0, swing - dt * 4)
	var sw := sin(swing * PI)
	var wb := sin(phase) * 0.008
	var wy := absf(bob) * 0.3
	fist_g.position = Vector3(0, wy, -sw * 0.18)
	fist_g.get_child(0).position.z = -0.42 - sw * 0.05
	pan_g.position = Vector3(0.24 + wb - sw * 0.18, -0.22 + wy + sw * 0.08, -0.42 - sw * 0.1)
	pan_g.rotation = Vector3(-0.3 + sw * 0.9, 0.35 - sw * 0.6, -0.2 + sw * 0.5)
	k_g.position = Vector3(0.22 + wb, -0.2 + wy, -0.42 + sw * 0.05)
	k_g.rotation = Vector3(sw * 0.2, 0, 0)
	mg_g.position = Vector3(0.22 + wb + (randf_range(-0.004, 0.004) if slot == 3 and wcd > 0 else 0.0), -0.2 + wy, -0.42 + sw * 0.04)
	barrels.rotation.z += dt * (30.0 if act and slot == 3 else 1.0)
	mg_fill.scale.y = maxf(0.05, S.tank / cap)
	can_fill.scale.y = maxf(0.02, S.tank / cap)
	can_fill.position.y = 0.045 + 0.105 * can_fill.scale.y

	# Tank leeren
	var zone := World.ZONE
	var in_zone := Vector2(ppos.x - zone.x, ppos.z - zone.z).length() < 1.6 and ppos.y < 0.5
	world.zone_mat.set_shader_parameter("fill_alpha", 0.4 if in_zone else 0.15 + sin(t * 4) * 0.06)
	if run and in_zone and S.tank > 0:
		var n := minf(S.tank, dt * maxf(120, cap * 0.9))
		S.tank -= n
		S.queue += n
		dumped += n
		trauma = maxf(trauma, 0.12)
		if t > whoosh_t:
			whoosh_t = t + 0.45
			sfx.play("whoosh")
		part_acc += dt * 60
		while part_acc > 1:
			part_acc -= 1
			_emit(ppos + Vector3(0, 1.2, 0), World.HOP + Vector3(randf_range(-0.5, 0.5), 0, randf_range(-0.5, 0.5)), 0.45, 1)

	if dumped > 0 and (not in_zone or S.tank <= 0):
		_pop("+%s Pommes" % Cfg.fmt_n(dumped), World.HOP + Vector3(0, 1.0, 0), Cfg.GOLD, 1.5)
		sfx.play("pop")
		juice.fries(World.HOP + Vector3(0, 0.4, 0), 24)
		dumped = 0.0

	# Mini-Sauger
	for b in bots:
		if not run: break
		var p: Vector3 = b.g.position
		if b.state == "pick": _bot_target(b)
		if b.state == "go":
			var dx: float = b.tx - p.x
			var dz: float = b.tz - p.z
			var dd := sqrt(dx * dx + dz * dz)
			if dd < 0.15:
				b.state = "suck"
				b.t = randf_range(3, 6)
			else:
				var s := minf(dd, 3 * dt)
				p.x += dx / dd * s
				p.z += dz / dd * s
				b.g.rotation.y = atan2(-dx, -dz)
		if b.state == "suck":
			b.t -= dt
			var ix: float = p.x - cos(b.ang) * 0.8
			var iz: float = p.z - sin(b.ang) * 0.8
			b.g.rotation.y = atan2(cos(b.ang), sin(b.ang))
			var got := mtn.dig(ix, iz, 0.6, Cfg.bot(S.lv.suck) * dt)
			S.queue += got
			if got > 0 and randf() < dt * 10: _emit(Vector3(ix, mtn.height_at(ix, iz), iz), Vector3(p.x, 0.5, p.z), 0.25, 0)
			if b.t <= 0 or got <= 0: b.state = "pick"
			if mtn.height_at(p.x, p.z) > 0.3: b.state = "pick"
		p.y = mtn.height_at(p.x, p.z)
		b.g.position = p

	# Packmaschine
	if run:
		bag_acc += dt * Cfg.pack(S.lv.pack)
		var made := 0
		while bag_acc >= 1 and S.queue >= Cfg.BAG:
			bag_acc -= 1
			S.queue -= Cfg.BAG
			var g := Cfg.price(S.lv.bag, S.berg)
			_earn(g)
			earned += g
			S.bags += 1
			made += 1
			if bags.size() <= 28:
				var bn := _bag_node()
				bn.position = Vector3(1.5, 1.3, 20 + randf_range(-0.2, 0.2))
				bn.rotation.y = randf_range(-0.3, 0.3)
				add_child(bn)
				bags.append({"m": bn})
		if S.queue < Cfg.BAG: bag_acc = minf(bag_acc, 1)
		if made > 0:
			sfx.play("bag", 0.05)
			sfx.play("coin", 0.12)
			steam.unlock("FIRST_BAG")
			if t > coin_t:
				coin_t = t + 0.6
				juice.coins(Vector3(11.9, 2.5, 20), 6 + mini(14, made * 2))
				sfx.play("kaching", 0.5)
				_pop("+" + Cfg.fmt(Cfg.price(S.lv.bag, S.berg) * made), Vector3(11.9, 2.9, 20), Cfg.GOLD, 1.3)
			if t > money_t:
				money_t = t + 0.35
				hud.punch_money()
	var busy := S.queue >= Cfg.BAG
	var lc := Color("#ffb000") if busy else Color("#3cff9a")
	world.lamp_mat.albedo_color = lc
	world.lamp_mat.emission = lc
	world.machine.position.x = randf_range(-0.015, 0.015) if busy else 0.0
	world.belt_mat.uv1_offset.x -= dt * 2.8
	for i in range(bags.size() - 1, -1, -1):
		var bm: MeshInstance3D = bags[i].m
		bm.position.x += dt * 2.8
		if bm.position.x > 10.2:
			bm.position.y += dt * 1.5
			bm.scale *= 1 - dt * 4
		if bm.position.x > 10.9:
			bm.queue_free()
			bags.remove_at(i)

	# Partikel
	for p in parts:
		if p.t >= 1: continue
		p.t += dt / p.dur
		var k := minf(1.0, p.t)
		var e := k * k
		var pos: Vector3 = p.from.lerp(p.to, e)
		if p.kind == 1: pos.y += sin(PI * k) * 1.2
		else:
			var w: float = p.ph + k * 9.0
			pos += (p.a * cos(w) + p.b * sin(w)) * p.r * (1.0 - k)
		p.m.position = pos
		p.m.rotation.x += dt * 14
		p.m.scale = Vector3.ONE * ((1 - e * 0.7) if p.kind == 0 else 1.0)
		if p.t >= 1: p.m.visible = false

	# Berg-Physik
	mtn.tick(dt)
	rem_acc += dt
	if rem_acc > 0.25:
		rem_acc = 0
		rem = mtn.remaining()
		var pct := 1 - rem / Cfg.total(S.berg)
		var ms := int(floor(pct * 20))
		if run and ms > S.ms and ms < 20:
			S.ms = ms
			hud.slam("%d %%" % (ms * 5), Cfg.GOLD, 150, 1.0, -40, "GESCHAFFT!")
			juice.confetti(_front(3.0, 1.5), 200)
			add_trauma(0.35)
			sfx.play("fanfare")
			sfx.play("kaching")
			if ms >= 5: steam.unlock("PCT_25")
			if ms >= 10: steam.unlock("PCT_50")
			if ms >= 15: steam.unlock("PCT_75")
		if run and not S.done and rem < Cfg.total(S.berg) * 0.002: _finish()

	# Tag/Nacht & Redo
	if run:
		if S.c.clock < Cfg.DAYLEN:
			S.c.clock += dt
			if S.c.clock >= Cfg.DAYLEN - 20 and S.c.warned == 0:
				S.c.warned = 1
				hud.toast("Gleich 22 Uhr! Redo kommt. Rüste dich im Shop aus.", true)
				hud.slam("GLEICH 22 UHR!", Color("#ff5a2a"), 80, 0.9, -80, "Rüste dich aus!")
				sfx.play("alarm")
		elif RD.state == "off" and ko_t <= 0:
			_redo_start()
	var nf := clampf((S.c.clock - (Cfg.DAYLEN - 30)) / 30.0, 0, 1)
	world.apply_night(nf)
	if RD.state == "walk":
		var pulse := 0.5 + 0.5 * sin(t * 4.0)
		for l in world.lamps: l.light_color = Color(1, 0.84 - 0.2 * nf, 0.63 - 0.25 * nf).lerp(Color(1, 0.15, 0.1), 0.35 + 0.35 * pulse)
	if ko_t > 0:
		ko_t -= dt
		if ko_t <= 0:
			hud.ko.visible = false
			_morning()
	if RD.state != "off": _update_redo(dt, run)
	_update_shots(dt)
	hurt_fx = maxf(0, hurt_fx - dt * 2)
	hud.set_fx(hurt_fx, nf)
	if not cinematic: apply_shake(dt)

	# HUD
	rate_ema += (earned - rate_ema * dt) / 4.0
	hud.money.text = Cfg.fmt(S.money)
	hud.tank_txt.text = "%s / %s" % [Cfg.fmt_n(S.tank), Cfg.fmt_n(cap)]
	hud.tank_bar.value = minf(1.0, S.tank / cap)
	(hud.tank_bar.get_theme_stylebox("fill") as StyleBoxFlat).bg_color = Color("#e8401a") if S.tank >= cap - 0.5 else Cfg.GOLD
	var mh := _max_hp()
	hud.hp_txt.text = "%d / %d" % [ceili(maxf(0, hp)), int(mh)]
	hud.hp_bar.value = maxf(0, hp / mh)
	hud.hp_bar.modulate.a = (0.55 + 0.45 * absf(sin(t * 6))) if hp < mh * 0.3 else 1.0
	ui_acc += dt
	if ui_acc > 0.2:
		ui_acc = 0
		hud.refresh_shop(S)
		var h := 10.0 + minf(S.c.clock, Cfg.DAYLEN) / 20.0
		var hh := int(h)
		var mm := int((h - hh) * 12) * 5
		hud.clock.text = "Tag %d · %02d:%02d Uhr%s" % [S.c.day, hh, mm, " · Redo ist da!" if RD.state == "walk" else ""]
		var pct := minf(100.0, (1 - rem / Cfg.total(S.berg)) * 100)
		hud.pct_txt.text = "%s %% verpackt%s" % [Cfg.fmt_d(pct, 1), (" · Berg %d" % S.berg) if S.berg > 1 else ""]
		hud.pct_bar.value = pct / 100.0
		hud.left_txt.text = "Noch %s Pommes" % Cfg.fmt_n(maxf(0, rem))
		hud.rate.text = "%s pro Sekunde" % Cfg.fmt(maxf(0, rate_ema))
		hud.queue_txt.text = ("%s warten" % Cfg.fmt_n(S.queue)) if S.queue >= 1 else "leer"
		hud.bags_txt.text = Cfg.fmt_n(S.bags)
	save_acc += dt
	if save_acc > 5:
		save_acc = 0
		if started: _save()


func _update_redo(dt: float, run: bool) -> void:
	var g: Node3D = RD.g
	var p := g.position
	var n := _night_n()
	if RD.state == "walk" and run:
		var dx := ppos.x - p.x
		var dz := ppos.z - p.z
		var dd := maxf(0.001, sqrt(dx * dx + dz * dz))
		var mx := dx / dd
		var mz := dz / dd
		if RD.detour > 0:
			RD.detour -= dt
			var ox := mx
			mx = -mz * RD.dside
			mz = ox * RD.dside
		var sp := minf(5.3, 3.1 + 0.25 * n)
		var moved := 0.0
		if dd > 1.25:
			var ox := p.x
			var oz := p.z
			p.x += mx * sp * dt
			p.z += mz * sp * dt
			p = world.push_out(p, 0.45)
			moved = Vector2(p.x - ox, p.z - oz).length()
			RD.stuck = RD.stuck + dt if moved < sp * dt * 0.35 else 0.0
			if RD.stuck > 0.4 and RD.detour <= 0:
				RD.detour = 0.8
				RD.dside = 1 if randf() < 0.5 else -1
				RD.stuck = 0.0
		g.rotation.y = atan2(dx, dz)
		RD.phase += moved * 3.2
		var s := sin(RD.phase) * 0.6
		RD.legs[0].rotation.x = s
		RD.legs[1].rotation.x = -s
		RD.arms[0].rotation.x = -s * 0.7
		RD.arms[1].rotation.x = s * 0.7
		RD.cd -= dt
		RD.tcd -= dt
		if dd < 1.8 and RD.cd <= 0 and absf(ppos.y - p.y) < 1.6:
			RD.cd = 1.1
			RD.arms[1].rotation.x = -1.6
			_hurt_player(10 * pow(1.22, n - 1))
		if n >= 2 and dd > 5 and RD.tcd <= 0:
			RD.tcd = maxf(1.8, 3.6 - 0.2 * n)
			var m := MeshInstance3D.new()
			m.mesh = pick_mesh
			m.material_override = pick_mat
			m.position = Vector3(p.x, p.y + 2.2, p.z)
			add_child(m)
			var tv := Vector3(ppos.x - p.x, (ppos.y + 1.3) - (p.y + 2.2), ppos.z - p.z)
			var tl := tv.length()
			var v := tv / tl * 14.0
			v.y += tl * 0.25
			eshots.append({"m": m, "v": v, "life": 3.0, "dmg": 7 * pow(1.15, n - 1)})
			sfx.play("swing")
		RD.flash = maxf(0, RD.flash - dt)
		for m in RD.mats: m.emission = Color(0.9, 0, 0) if RD.flash > 0 else Color.BLACK
	if RD.state == "ko":
		RD.ko += dt
		var v: Vector3 = RD.vel
		if v.length() > 0.01:
			p += v * dt
			v.y -= 18 * dt
			g.rotation.x -= dt * 11.0
			g.rotation.z += dt * 4.0
			if p.y < mtn.height_at(p.x, p.z) and v.y < 0:
				p.y = mtn.height_at(p.x, p.z)
				juice.smoke(p + Vector3(0, 0.3, 0), 12)
				sfx.play("hit")
				add_trauma(0.3)
				v = Vector3.ZERO
				g.rotation = Vector3(-PI / 2, g.rotation.y, 0)
			p = world.push_out(p, 0.45)
			RD.vel = v
		for m in RD.mats: m.emission = Color.BLACK
		if RD.ko > 3.5:
			RD.state = "off"
			g.visible = false
			hud.boss.visible = false
			_morning()
	if RD.state != "ko" or (RD.vel as Vector3).length() < 0.01: p.y = maxf(p.y if RD.state == "ko" else 0.0, mtn.height_at(p.x, p.z))
	g.position = p
	hud.boss_bar.value = RD.hp / RD.max if RD.max > 0 else 0.0
	hud.boss_txt.text = "REDO · Nacht %d · %d / %d" % [n, ceili(RD.hp), int(RD.max)]


func _update_shots(dt: float) -> void:
	for i in range(shots.size() - 1, -1, -1):
		var sh: Dictionary = shots[i]
		var m: MeshInstance3D = sh.m
		if sh.kind == 0: sh.v.y -= 6 * dt
		m.position += sh.v * dt
		sh.life -= dt
		var q := m.position
		var dead: bool = sh.life <= 0
		if RD.state == "walk":
			var rp: Vector3 = RD.g.position
			if Vector2(q.x - rp.x, q.z - rp.z).length() < 0.6 and q.y > rp.y and q.y < rp.y + 2.5:
				_hit_redo(sh.dmg, q)
				dead = true
		var gh2 := mtn.height_at(q.x, q.z)
		if q.y < gh2 or q.y < 0:
			if sh.kind == 0: _splat(q.x, maxf(0, gh2), q.z)
			dead = true
		if absf(q.x) > World.RX or q.z < World.RZ0 or q.z > World.RZ1 or q.y > World.RH: dead = true
		if dead:
			m.queue_free()
			shots.remove_at(i)
	for i in range(eshots.size() - 1, -1, -1):
		var sh: Dictionary = eshots[i]
		var m: MeshInstance3D = sh.m
		sh.v.y -= 9 * dt
		m.position += sh.v * dt
		m.rotation.x += dt * 10
		sh.life -= dt
		var q := m.position
		var dead: bool = sh.life <= 0
		if Vector2(q.x - ppos.x, q.z - ppos.z).length() < 0.55 and q.y > ppos.y and q.y < ppos.y + 1.9:
			_hurt_player(sh.dmg)
			dead = true
		if q.y < maxf(0, mtn.height_at(q.x, q.z)): dead = true
		if dead:
			m.queue_free()
			eshots.remove_at(i)
	for i in range(splats.size() - 1, -1, -1):
		var sp: Dictionary = splats[i]
		sp.t += dt
		if sp.t > 12:
			sp.mat.albedo_color.a -= dt * 0.5
			if sp.mat.albedo_color.a <= 0:
				sp.m.queue_free()
				splats.remove_at(i)
