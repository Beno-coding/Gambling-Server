class_name World
extends Node3D
## Restaurant BensoXXL: Raum, Möbel, Licht, Packstation, Förderband, Abholregal.
## Texturen und Modelle: Poly Haven (CC0), siehe assets/CREDITS.md.

const RX := 23.0
const RZ0 := -20.0
const RZ1 := 24.0
const RH := 9.0
const ST := Vector3(0, 0, 20)          # Packstation
const ZONE := Vector3(0, 0, 17.4)      # Abladezone
const HOP := Vector3(0, 2.6, 20)       # Trichter

var obs: Array = []                    # Hindernisse [x0, x1, z0, z1]
var lamps: Array[OmniLight3D] = []
var win_mats: Array[ShaderMaterial] = []
var sun: DirectionalLight3D
var env: Environment
var machine: Node3D
var lamp_mat: StandardMaterial3D
var belt_mat: StandardMaterial3D
var zone_mat: ShaderMaterial
var title_font: Font
var body_font: Font
var rng := RandomNumberGenerator.new()

var M := {}
var _scenes := {}


## PBR-Material aus assets/textures/<name>/ (diff, nor, rough, ao). tile = Meter pro Kachel (Weltkoordinaten).
static func tex_mat(name: String, tint := Color.WHITE, tile := 2.0, metal := 0.0, rough_mul := 1.0) -> StandardMaterial3D:
	var base := "res://assets/textures/%s/" % name
	var m := StandardMaterial3D.new()
	m.albedo_texture = load(base + "diff.jpg")
	m.albedo_color = tint
	if ResourceLoader.exists(base + "nor.jpg"):
		m.normal_enabled = true
		m.normal_texture = load(base + "nor.jpg")
		m.normal_scale = 1.0
	if ResourceLoader.exists(base + "rough.jpg"):
		m.roughness_texture = load(base + "rough.jpg")
		m.roughness = rough_mul
	if ResourceLoader.exists(base + "ao.jpg"):
		m.ao_enabled = true
		m.ao_texture = load(base + "ao.jpg")
	m.metallic = metal
	m.uv1_triplanar = true
	m.uv1_world_triplanar = true
	m.uv1_scale = Vector3.ONE / tile
	m.texture_filter = BaseMaterial3D.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS_ANISOTROPIC
	return m


## Helle Fläche, nur das Relief (Normal-Map) kommt aus der Textur.
static func relief_mat(name: String, col: Color, tile := 2.0, rough := 0.85) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = col
	m.roughness = rough
	m.normal_enabled = true
	m.disable_receive_shadows = true   # Wände/Decke: keine streifigen Sonnenschatten
	m.normal_texture = load("res://assets/textures/%s/nor.jpg" % name)
	m.normal_scale = 0.8
	m.uv1_triplanar = true
	m.uv1_world_triplanar = true
	m.uv1_scale = Vector3.ONE / tile
	return m


## Modell aus assets/models/<name>/ einsetzen.
func model(name: String, pos: Vector3, ry := 0.0, s := 1.0, parent: Node3D = null, shadow := true) -> Node3D:
	if not _scenes.has(name):
		var f := ""
		for fn in DirAccess.get_files_at("res://assets/models/" + name):
			if fn.ends_with(".gltf"): f = fn
		_scenes[name] = load("res://assets/models/%s/%s" % [name, f])
	var n: Node3D = (_scenes[name] as PackedScene).instantiate()
	n.position = pos
	n.rotation.y = ry
	n.scale = Vector3.ONE * s
	if not shadow:
		for mi in n.find_children("*", "MeshInstance3D", true, false):
			(mi as MeshInstance3D).cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	(parent if parent else self).add_child(n)
	return n


static func mat(c, rough := 0.6, metal := 0.0, emis = null, emis_e := 1.0) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = Color(c) if c is String else c
	m.roughness = rough
	m.metallic = metal
	if emis != null:
		m.emission_enabled = true
		m.emission = Color(emis) if emis is String else emis
		m.emission_energy_multiplier = emis_e
	return m


func box(size: Vector3, m: Material, pos: Vector3, parent: Node3D = null, shadow := true) -> MeshInstance3D:
	var bm := BoxMesh.new()
	bm.size = size
	return _inst(bm, m, pos, parent, shadow)


func cyl(rt: float, rb: float, h: float, m: Material, pos: Vector3, parent: Node3D = null, shadow := true, segs := 16) -> MeshInstance3D:
	var cm := CylinderMesh.new()
	cm.top_radius = rt
	cm.bottom_radius = rb
	cm.height = h
	cm.radial_segments = segs
	cm.rings = 1
	return _inst(cm, m, pos, parent, shadow)


func sphere(r: float, m: Material, pos: Vector3, parent: Node3D = null, shadow := true) -> MeshInstance3D:
	var sm := SphereMesh.new()
	sm.radius = r
	sm.height = r * 2.0
	sm.radial_segments = 16
	sm.rings = 10
	return _inst(sm, m, pos, parent, shadow)


func _inst(mesh: Mesh, m: Material, pos: Vector3, parent: Node3D, shadow: bool) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	mi.mesh = mesh
	mi.material_override = m
	mi.position = pos
	mi.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_ON if shadow else GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	(parent if parent else self).add_child(mi)
	return mi


func label(text: String, px: int, col: Color, pos: Vector3, parent: Node3D = null, font: Font = null, align := HORIZONTAL_ALIGNMENT_CENTER, outline := 0, ocol := Color.BLACK) -> Label3D:
	var l := Label3D.new()
	l.text = text
	l.font = font if font else title_font
	l.font_size = px
	l.pixel_size = 0.005
	l.modulate = col
	l.outline_size = outline
	l.outline_modulate = ocol
	l.horizontal_alignment = align
	l.position = pos
	l.double_sided = false
	(parent if parent else self).add_child(l)
	return l


func group(pos: Vector3, ry := 0.0, parent: Node3D = null) -> Node3D:
	var g := Node3D.new()
	g.position = pos
	g.rotation.y = ry
	(parent if parent else self).add_child(g)
	return g


func build() -> void:
	rng.seed = 4711
	title_font = load("res://fonts/LilitaOne-Regular.ttf")
	body_font = load("res://fonts/Inter-SemiBold.otf")
	M = {
		"teal": mat("#1d5a4d", 0.45), "orange": mat("#ff7a1a", 0.5), "wood": mat("#b0814f", 0.5),
		"dark": mat("#26292c", 0.5), "stone": mat("#34302d", 0.22, 0.1), "cream": mat("#efe8dc", 0.8),
		"seat": mat("#c8541c", 0.75), "steel": mat("#d8dcdf", 0.3, 0.85), "leaf": mat("#4f8a3c", 0.8),
		"wall": mat("#efe7da", 0.85), "panel": mat("#a0764a", 0.55),
	}
	# Echte Oberflächen
	M.wall = relief_mat("plastered_wall_04", Color("#f6f1e8"), 3.0)
	M.panel = tex_mat("wood_table_001", Color("#f0d2ac"), 1.6)
	M.wood = tex_mat("wood_table_001", Color("#e8c9a0"), 1.2)
	M.seat = mat("#e8602a", 0.55)
	M.steel = tex_mat("metal_plate_02", Color("#e6e9ec"), 1.0, 0.85, 0.7)
	M.stone = tex_mat("terrazzo_tiles", Color("#5a524c"), 1.2, 0.0, 0.6)
	M.tiles = tex_mat("long_white_tiles", Color("#f4f1ea"), 1.2)
	_environment()
	_room()
	_windows()
	_signs()
	_counter()
	_furniture()
	_props()
	_station()


func _environment() -> void:
	env = Environment.new()
	env.background_mode = Environment.BG_COLOR
	env.background_color = Color("#1d1a17")
	# HDRI einer echten Cafeteria für Umgebungslicht und Spiegelungen
	var sky := Sky.new()
	var pano := PanoramaSkyMaterial.new()
	pano.panorama = load("res://assets/hdri/newman_cafeteria_1k.hdr")
	sky.sky_material = pano
	env.sky = sky
	env.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
	env.ambient_light_sky_contribution = 0.75
	env.ambient_light_color = Color("#fff3e4")
	env.ambient_light_energy = 0.9
	env.reflected_light_source = Environment.REFLECTION_SOURCE_SKY
	env.tonemap_mode = Environment.TONE_MAPPER_FILMIC
	env.tonemap_exposure = 1.25
	env.tonemap_white = 6.0
	# Forward+ (Grafikkarte): globale Beleuchtung, Spiegelungen, Kontaktschatten, Dunst
	env.sdfgi_enabled = true
	env.sdfgi_use_occlusion = true
	env.sdfgi_energy = 1.15
	env.sdfgi_cascades = 4
	env.sdfgi_min_cell_size = 0.15
	env.ssr_enabled = true
	env.ssr_max_steps = 56
	env.ssr_fade_in = 0.1
	env.ssr_depth_tolerance = 0.3
	env.ssil_enabled = true
	env.ssil_intensity = 0.8
	env.ssao_enabled = true
	env.ssao_radius = 1.0
	env.ssao_intensity = 1.8
	env.ssao_detail = 0.6
	env.volumetric_fog_enabled = true
	env.volumetric_fog_density = 0.008
	env.volumetric_fog_albedo = Color("#ffe8cc")
	env.volumetric_fog_anisotropy = 0.5
	env.volumetric_fog_length = 40.0
	env.glow_enabled = true
	env.glow_intensity = 0.6
	env.glow_strength = 1.1
	env.glow_bloom = 0.06
	env.glow_hdr_threshold = 1.0
	env.glow_blend_mode = Environment.GLOW_BLEND_MODE_SOFTLIGHT
	env.adjustment_enabled = true
	env.adjustment_contrast = 1.06
	env.adjustment_saturation = 1.12
	var we := WorldEnvironment.new()
	we.environment = env
	add_child(we)

	sun = DirectionalLight3D.new()
	sun.light_color = Color("#fff3e0")
	sun.light_energy = 0.75
	sun.shadow_enabled = true
	sun.shadow_bias = 0.08
	sun.shadow_normal_bias = 1.0
	sun.directional_shadow_max_distance = 70.0
	sun.directional_shadow_mode = DirectionalLight3D.SHADOW_PARALLEL_2_SPLITS
	add_child(sun)
	sun.look_at_from_position(Vector3(6, 26, 10), Vector3.ZERO, Vector3.UP)

	for p in [Vector2(-13, -11), Vector2(13, -11), Vector2(-13, 12), Vector2(13, 12), Vector2(0, 19), Vector2(0, 0)]:
		var l := OmniLight3D.new()
		l.light_color = Color("#ffd7a0")
		l.light_energy = 1.1
		l.omni_range = 22.0
		l.omni_attenuation = 1.2
		l.shadow_enabled = false
		l.light_volumetric_fog_energy = 0.6
		l.position = Vector3(p.x, 7.6, p.y)
		add_child(l)
		lamps.append(l)


func _room() -> void:
	# Boden
	var fl := PlaneMesh.new()
	fl.size = Vector2(46, 44)
	var fm := tex_mat("floor_tiles_06", Color("#fffaf2"), 2.4, 0.0, 0.45)
	var floor_mi := _inst(fl, fm, Vector3(0, 0, 2), null, false)
	floor_mi.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	# Wände: Putz, Holzverkleidung unten, oranger Streifen, grüner Abschluss oben
	for w in [[46.0, Vector3(0, 0, RZ1), PI], [46.0, Vector3(0, 0, RZ0), 0.0], [44.0, Vector3(-RX, 0, 2), PI / 2], [44.0, Vector3(RX, 0, 2), -PI / 2]]:
		var g := group(w[1], w[2])
		var len: float = w[0]
		box(Vector3(len, RH, 0.1), M.wall, Vector3(0, RH / 2, -0.05), g, false)
		box(Vector3(len, 1.3, 0.06), M.panel, Vector3(0, 0.65, 0.03), g, false)
		box(Vector3(len, 0.16, 0.08), M.orange, Vector3(0, 1.38, 0.04), g, false)
		box(Vector3(len, 0.12, 0.09), mat("#4a3020"), Vector3(0, 0.06, 0.05), g, false)
		box(Vector3(len, 0.7, 0.04), M.teal, Vector3(0, RH - 0.35, 0.02), g, false)
		# Fugen der Holzverkleidung
		var n := int(len / 0.6)
		var mm := MultiMesh.new()
		mm.transform_format = MultiMesh.TRANSFORM_3D
		var bm := BoxMesh.new()
		bm.size = Vector3(0.02, 1.3, 0.02)
		bm.material = mat("#5a3a20")
		mm.mesh = bm
		mm.instance_count = n
		for k in n: mm.set_instance_transform(k, Transform3D(Basis(), Vector3(-len / 2 + k * 0.6, 0.65, 0.065)))
		var mmi := MultiMeshInstance3D.new()
		mmi.multimesh = mm
		mmi.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		g.add_child(mmi)
	# Decke
	var ce := PlaneMesh.new()
	ce.size = Vector2(46, 44)
	ce.flip_faces = true
	_inst(ce, relief_mat("ceiling_interior", Color("#f4f2ee"), 2.4, 0.9), Vector3(0, RH, 2), null, false)
	# Leuchtpaneele an der Decke
	var dl := BoxMesh.new()
	dl.size = Vector3(1.6, 0.05, 0.7)
	dl.material = mat("#ffffff", 1.0, 0.0, "#fff6e8", 5.0)
	var mm2 := MultiMesh.new()
	mm2.transform_format = MultiMesh.TRANSFORM_3D
	mm2.mesh = dl
	var pts := []
	for x in range(-20, 21, 5):
		for z in range(-17, 23, 5): pts.append(Vector3(x, RH - 0.03, z))
	# Zusätzliches Raumlicht unter den Paneelen (ohne Schatten, günstig)
	for x in range(-18, 19, 9):
		for z in range(-15, 22, 9):
			var l := OmniLight3D.new()
			l.light_color = Color("#fff4e6")
			l.light_energy = 0.9
			l.omni_range = 13.0
			l.omni_attenuation = 1.0
			l.light_specular = 0.6
			l.position = Vector3(x, RH - 0.6, z)
			add_child(l)
	mm2.instance_count = pts.size()
	for k in pts.size(): mm2.set_instance_transform(k, Transform3D(Basis(), pts[k]))
	var dmi := MultiMeshInstance3D.new()
	dmi.multimesh = mm2
	dmi.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	add_child(dmi)


func _window(x: float, z: float, ry: float, w: float, h: float, y: float, door := false) -> void:
	var g := group(Vector3(x, y, z), ry)
	var q := QuadMesh.new()
	q.size = Vector2(w, h)
	var sm := ShaderMaterial.new()
	sm.shader = load("res://shaders/outside.gdshader")
	sm.set_shader_parameter("day_tex", load("res://assets/hdri/crosswalk.jpg"))
	sm.set_shader_parameter("night_tex", load("res://assets/hdri/cobblestone_street_night.jpg"))
	_inst(q, sm, Vector3(0, 0, 0.03), g, false)
	win_mats.append(sm)
	var fm: Material = M.dark
	for f in [[0.0, h / 2, w + 0.2, 0.14], [0.0, -h / 2, w + 0.2, 0.14], [w / 2, 0.0, 0.14, h + 0.2], [-w / 2, 0.0, 0.14, h + 0.2]]:
		box(Vector3(f[2], f[3], 0.16), fm, Vector3(f[0], f[1], 0.06), g, false)
	if door:
		box(Vector3(0.1, h, 0.16), fm, Vector3(0, 0, 0.06), g, false)
		for s in [-1, 1]: box(Vector3(0.05, 0.8, 0.06), M.steel, Vector3(s * 0.35, 0, 0.18), g, false)
	else:
		var n := roundi(w / 2.5)
		for k in range(1, n): box(Vector3(0.08, h, 0.12), fm, Vector3(-w / 2 + k * w / n, 0, 0.06), g, false)


func _windows() -> void:
	for x in [-15.5, -8.0, 8.0, 15.5]: _window(x, RZ0 + 0.01, 0, 5.5, 3.4, 2.6)
	_window(0, RZ0 + 0.01, 0, 3.2, 3, 1.5, true)
	for z in [-13.0, -5.0, 3.0, 11.0]:
		_window(-RX + 0.01, z, PI / 2, 5, 3.2, 2.7)
		_window(RX - 0.01, z, -PI / 2, 5, 3.2, 2.7)


## Logo "BensoXXL" mit Pommes-Tüte. Basisbreite 9 m, Höhe 2,25 m.
func logo(pos: Vector3, ry: float, s: float, parent: Node3D = null, back := true) -> Node3D:
	var g := group(pos, ry, parent)
	g.scale = Vector3(s, s, s)
	if back: box(Vector3(9, 2.25, 0.06), M.teal, Vector3(0, 0, -0.03), g, false)
	for k in 5:
		var f := box(Vector3(0.14, 0.9, 0.04), mat("#f6c343" if k % 2 else "#ffd76a", 0.5), Vector3(-3.4 + k * 0.14, 0.15, 0.02), g, false)
		f.rotation.z = 0.25 - k * 0.12
	var cone := box(Vector3(1.0, 0.8, 0.05), M.orange, Vector3(-3.13, -0.42, 0.05), g, false)
	cone.scale = Vector3(1, 1, 1)
	var t1 := label("Benso", 230, Cfg.CREAM, Vector3(0.9, 0.05, 0.06), g, title_font, HORIZONTAL_ALIGNMENT_RIGHT)
	t1.pixel_size = 0.005
	label("XXL", 230, Cfg.ORANGE, Vector3(1.0, 0.05, 0.06), g, title_font, HORIZONTAL_ALIGNMENT_LEFT)
	return g


func _signs() -> void:
	logo(Vector3(0, 7.2, RZ1 - 0.06), PI, 1.0)
	logo(Vector3(-RX + 0.06, 6.6, 2), PI / 2, 0.78)
	logo(Vector3(RX - 0.06, 6.6, 2), -PI / 2, 0.78)
	var menus := [
		["Pommes", [["XXL Pommes", "2,99 €"], ["Pommes Spezial", "3,49 €"], ["Süßkartoffel", "3,29 €"], ["Chili-Cheese", "3,99 €"]], "fries"],
		["Burger", [["Benso Burger", "5,49 €"], ["Double XXL", "7,99 €"], ["Veggie Benso", "5,29 €"], ["Chicken Crunch", "5,79 €"]], "burger"],
		["Snacks", [["Nuggets 6 Stk.", "3,49 €"], ["Onion Rings", "2,99 €"], ["Mozzarella Sticks", "3,79 €"], ["Wrap", "4,49 €"]], "nugget"],
		["Getränke", [["Softdrink", "2,29 €"], ["Milchshake", "2,99 €"], ["Eistee", "2,19 €"], ["Kaffee", "1,89 €"]], "cup"],
	]
	for i in menus.size():
		var m: Array = menus[i]
		var g := group(Vector3(9.3 - i * 6.2, 4.4, RZ1 - 0.06), PI)
		box(Vector3(5.8, 3.0, 0.08), M.dark, Vector3(0, 0, -0.02), g, false)
		box(Vector3(5.6, 2.8, 0.02), mat("#1f1c19", 0.7), Vector3(0, 0, 0.03), g, false)
		box(Vector3(5.6, 0.5, 0.02), M.orange, Vector3(0, 1.15, 0.045), g, false)
		label(m[0], 70, Cfg.CREAM, Vector3(-2.6, 1.15, 0.06), g, title_font, HORIZONTAL_ALIGNMENT_LEFT).offset = Vector2(0, 0)
		var items: Array = m[1]
		for k in items.size():
			var y := 0.58 - k * 0.47
			label(items[k][0], 42, Color("#f3ebdd"), Vector3(-2.6, y, 0.06), g, body_font, HORIZONTAL_ALIGNMENT_LEFT)
			label(items[k][1], 42, Cfg.GOLD, Vector3(0.75, y, 0.06), g, body_font, HORIZONTAL_ALIGNMENT_RIGHT)
		_menu_icon(m[2], g)


func _menu_icon(kind: String, g: Node3D) -> void:
	var c := Vector3(1.75, -0.15, 0.06)
	match kind:
		"fries":
			for k in 7:
				var f := box(Vector3(0.1, 0.65, 0.03), mat("#f6c343" if k % 2 else "#ffd76a"), c + Vector3(-0.33 + k * 0.11, 0.3, 0), g, false)
				f.rotation.z = 0.2 - k * 0.06
			box(Vector3(0.95, 0.85, 0.04), M.orange, c + Vector3(0, -0.25, 0.01), g, false)
		"burger":
			var layers := [["#e3a24f", 0.45, 0.35, 0.22], ["#6aa84f", 0.52, 0.12, 0.06], ["#5a2f1d", 0.5, 0.0, 0.12], ["#f6c343", 0.53, -0.1, 0.05], ["#e3a24f", 0.48, -0.25, 0.14]]
			for L in layers:
				var e := cyl(L[1], L[1], L[3], mat(L[0]), c + Vector3(0, L[2], 0.1), g, false, 24)
				e.rotation.x = PI / 2
				e.scale = Vector3(1, 0.1, 0.3)
		"nugget":
			for k in 5:
				var n := sphere(0.2, mat("#d99a3e" if k % 2 else "#e8b057"), c + Vector3(-0.42 + k * 0.21, 0.1 - (k % 2) * 0.25, 0.05), g, false)
				n.scale = Vector3(1.2, 0.8, 0.3)
		"cup":
			cyl(0.36, 0.26, 1.1, mat("#f3ebdd"), c + Vector3(0, 0, 0.1), g, false)
			cyl(0.34, 0.3, 0.2, M.orange, c + Vector3(0, 0.05, 0.12), g, false)
			box(Vector3(0.8, 0.12, 0.2), M.teal, c + Vector3(0, 0.6, 0.1), g, false)
			box(Vector3(0.06, 0.45, 0.06), M.teal, c + Vector3(0.08, 0.85, 0.1), g, false)


func _counter() -> void:
	box(Vector3(28.4, 1.1, 1.2), M.teal, Vector3(0, 0.55, 21.8))
	box(Vector3(28.7, 0.08, 1.4), M.stone, Vector3(0, 1.14, 21.8))
	box(Vector3(28.4, 0.1, 0.02), M.orange, Vector3(0, 0.95, 21.19), null, false)
	# Kassen und Brötchen auf der Theke
	for x in [-11.0, -6.5, 6.5]: model("CashRegister_01", Vector3(x, 1.18, 21.8), PI)
	for x in [-3.6, 3.3, 9.4]: model("hamburger_buns", Vector3(x, 1.18, 22.0), rng.randf_range(-0.4, 0.4), 1.3)
	# Küche: Fliesenwand, Fritteusen, Herde, Regale, Kisten
	box(Vector3(28.4, 1.9, 0.04), M.tiles, Vector3(0, 2.15, RZ1 - 0.08), null, false)
	var oil := mat("#c98a1e", 0.1, 0.0, "#7a3d00", 0.5)
	for x in [-12.5, -10.8, -9.1]:
		box(Vector3(1.5, 1, 1), M.steel, Vector3(x, 0.5, 23.3))
		box(Vector3(1.2, 0.02, 0.7), oil, Vector3(x, 1.01, 23.3), null, false)
	for x in [-6.8, -6.2]: model("electric_stove", Vector3(x, 0, 23.45), PI, 1.15)
	for x in [9.4, 12.0]:
		var sh := model("steel_frame_shelves_03", Vector3(x, 0, 23.5), PI, 1.0)
		for k in 3:
			model("cardboard_box_01" if k % 2 == 0 else "plastic_crate_01", Vector3(x - 0.7 + k * 0.7, 0.86 + (k % 2) * 0.75, 23.45), rng.randf_range(-0.3, 0.3), 1.0, null, false)
	for k in 3: model("cardboard_box_01", Vector3(-2.5 + k * 0.45, k * 0.34, 23.4), rng.randf_range(-0.4, 0.4))
	box(Vector3(14, 0.08, 0.3), mat("#ffb36b", 0.6, 0.0, "#ff7a1a", 1.6), Vector3(0, 2.7, 22.6), null, false)
	obs.append([-14.4, 14.4, 21.1, 24.0])


func _pendant(x: float, z: float) -> void:
	cyl(0.006, 0.006, RH - 3.4, M.dark, Vector3(x, (RH + 3.4) / 2, z), null, false, 6)
	model("modern_ceiling_lamp_01", Vector3(x, 3.4 - 1.17, z), 0.0, 1.0, null, false)
	sphere(0.09, mat("#fff1c9", 1.0, 0.0, "#ffe2b0", 6.0), Vector3(x, 2.5, z), null, false)


func _chair(parent: Node3D, x: float, z: float, ry: float) -> void:
	var c := group(Vector3(x, 0, z), ry, parent)
	box(Vector3(0.46, 0.06, 0.46), M.seat, Vector3(0, 0.46, 0), c)
	box(Vector3(0.46, 0.48, 0.05), M.seat, Vector3(0, 0.72, -0.21), c)
	for p in [Vector2(-0.19, -0.19), Vector2(0.19, -0.19), Vector2(-0.19, 0.19), Vector2(0.19, 0.19)]:
		cyl(0.02, 0.02, 0.46, M.dark, Vector3(p.x, 0.23, p.y), c, false, 6)


func _table(x: float, z: float, rot: float) -> void:
	var g := group(Vector3(x, 0, z), rot + rng.randf_range(-0.3, 0.3))
	model("round_wooden_table_01", Vector3.ZERO, 0.0, 0.85, g)
	for k in 3:
		var a := k * TAU / 3.0 + rng.randf_range(-0.2, 0.2)
		model("bar_chair_round_01", Vector3(cos(a) * 0.82, 0, sin(a) * 0.82), -a + PI / 2 + rng.randf_range(-0.3, 0.3), 1.0, g)
	if rng.randf() < 0.6: box(Vector3(0.36, 0.03, 0.28), M.orange, Vector3(rng.randf_range(-0.2, 0.2), 0.875, rng.randf_range(-0.15, 0.15)), g)
	_pendant(x, z)
	obs.append([x - 1.05, x + 1.05, z - 1.15, z + 1.15])


func _booth(side: int, z: float) -> void:
	var x := side * (RX - 0.9)
	var g := group(Vector3(x, 0, z))
	model("round_wooden_table_01", Vector3(-side * 0.1, 0, 0), rng.randf() * TAU, 0.75, g)
	for s in [-1, 1]:
		model("dining_chair_02", Vector3(-side * 0.1, 0, s * 0.85), (0.0 if s < 0 else PI) + rng.randf_range(-0.25, 0.25), 1.0, g)
	_pendant(x, z)
	obs.append([x - 1.1, x + 1.1, z - 1.5, z + 1.5])


func _furniture() -> void:
	for z in [-16.0, -10.0, -4.0, 2.0, 8.0]:
		for sd in [-1, 1]: _booth(sd, z)
	for x in [-15.5, -10.0, 10.0, 15.5]: _table(x, -16.6, 0)
	for z in [-6.0, 0.0, 6.0, 12.0]:
		for sd in [-1, 1]: _table(sd * 17.6, z, PI / 2)
	for sd in [-1, 1]: _table(sd * 16, 16.5, 0)


func _props() -> void:
	# Getränkestation
	var g := group(Vector3(-19, 0, 20.6))
	box(Vector3(3, 1.1, 0.9), M.cream, Vector3(0, 0.55, 0), g)
	box(Vector3(3.1, 0.06, 1), M.stone, Vector3(0, 1.13, 0), g)
	box(Vector3(2.6, 1.1, 0.5), M.steel, Vector3(0, 1.7, 0.15), g)
	var cols := ["#c0392b", "#2e6da4", "#f6c343", "#6aa84f"]
	for k in 4: box(Vector3(0.4, 0.5, 0.04), mat(cols[k], 0.5, 0.0, cols[k], 0.5), Vector3(-0.9 + k * 0.6, 1.85, -0.12), g, false)
	for k in 3: cyl(0.06, 0.05, 0.45, M.cream, Vector3(1.25, 1.4, -0.25 + k * 0.14), g, false, 12)
	obs.append([-20.6, -17.4, 19.9, 21.3])
	# Bestell-Terminals
	for x in [-4.5, 4.5]:
		box(Vector3(0.5, 1, 0.4), M.dark, Vector3(x, 0.5, -18.6))
		box(Vector3(0.8, 1.3, 0.06), mat("#112233", 0.2, 0.0, "#ff9a4a", 0.7), Vector3(x, 1.6, -18.55)).rotation.x = 0.12
		obs.append([x - 0.5, x + 0.5, -19.0, -18.2])
	# Mülleimer "Danke!"
	box(Vector3(2.2, 1.15, 0.75), mat("#6b4a30", 0.6), Vector3(19, 0.58, -18.9))
	box(Vector3(1.0, 0.5, 0.02), M.teal, Vector3(19, 0.85, -18.51), null, false)
	label("Danke!", 64, Cfg.CREAM, Vector3(19, 0.85, -18.49))
	for x in [18.4, 19.6]: box(Vector3(0.4, 0.25, 0.02), M.dark, Vector3(x, 1.05, -18.51), null, false)
	obs.append([17.8, 20.2, -19.4, -18.4])
	# Pflanzen
	for p in [Vector2(-21.8, -18.8), Vector2(21.8, 16), Vector2(-21.8, 16.5), Vector2(11, -18.8), Vector2(-11, -18.8)]:
		model("potted_plant_02", Vector3(p.x, 0, p.y), rng.randf() * TAU, 1.5)
		obs.append([p.x - 0.5, p.x + 0.5, p.y - 0.5, p.y + 0.5])
	# Kleinkram, der den Laden lebendig macht
	model("standing_chalkboard_01", Vector3(2.6, 0, -17.4), PI + 0.3)
	var chalk := label("HEUTE:\nPOMMES.\nSEHR VIELE.", 34, Color(0.95, 0.95, 0.92), Vector3(2.6, 1.05, -17.4))
	chalk.rotation.y = PI + 0.3
	chalk.position += Vector3(sin(PI + 0.3), 0, cos(PI + 0.3)) * 0.17
	chalk.font = body_font
	obs.append([2.0, 3.2, -17.9, -16.9])
	model("WetFloorSign_01", Vector3(-3.2, 0, 15.2), 0.4, 1.4)
	model("WetFloorSign_01", Vector3(13.6, 0, -6.0), -1.2, 1.4)
	model("metal_trash_can", Vector3(-19.5, 0, -19.3), 0.0, 1.0)
	obs.append([-20.6, -18.4, -19.7, -18.9])
	for p in [Vector3(-RX + 0.25, 0, -1.0), Vector3(RX - 0.25, 0, 14.5), Vector3(-14.5, 0, RZ0 + 0.25)]:
		model("korean_fire_extinguisher_01", p, 0.0)
	model("wall_clock", Vector3(-RX + 0.04, 5.0, 5.0), PI / 2, 2.2)
	model("wall_clock", Vector3(RX - 0.04, 5.0, -9.0), -PI / 2, 2.2)
	model("security_camera_01", Vector3(RX - 0.35, 8.3, RZ0 + 0.35), -PI * 0.75)
	model("security_camera_01", Vector3(-RX + 0.35, 8.3, RZ1 - 0.35), PI * 0.25)
	# Fußmatte mit Logo
	var mt := logo(Vector3(0, 0.02, -18.6), 0, 0.4, null, true)
	mt.rotation.x = -PI / 2


func _station() -> void:
	machine = group(ST)
	var teal := mat("#1d5a4d", 0.45, 0.2)
	box(Vector3(2.6, 1.7, 2.2), teal, Vector3(0, 0.85, 0), machine)
	box(Vector3(2.7, 0.12, 2.3), M.orange, Vector3(0, 1.72, 0), machine)
	var fun_m := mat("#d8dcdf", 0.3, 0.85)
	fun_m.cull_mode = BaseMaterial3D.CULL_DISABLED
	var fun := cyl(1.25, 0.45, 1.1, fun_m, Vector3(0, 2.35, 0), machine, true, 24)
	(fun.mesh as CylinderMesh).cap_top = false
	(fun.mesh as CylinderMesh).cap_bottom = false
	var tor := TorusMesh.new()
	tor.inner_radius = 1.2
	tor.outer_radius = 1.3
	_inst(tor, M.orange, Vector3(0, 2.9, 0), machine, true)
	lamp_mat = mat("#3cff9a", 0.4, 0.0, "#3cff9a", 2.0)
	sphere(0.13, lamp_mat, Vector3(-0.9, 1.95, 1), machine)
	box(Vector3(0.9, 0.5, 0.06), mat("#2b2f33"), Vector3(0.5, 1.1, 1.12), machine)
	box(Vector3(1.4, 0.36, 0.02), M.orange, Vector3(-0.55, 1.35, 1.11), machine, false)
	label("PACKSTATION", 52, Cfg.CREAM, Vector3(-0.55, 1.35, 1.125), machine)
	# Förderband
	var belt_img := Image.create(64, 8, false, Image.FORMAT_RGBA8)
	belt_img.fill(Color("#2b2f33"))
	belt_img.fill_rect(Rect2i(0, 0, 32, 8), Color("#3d4348"))
	belt_mat = StandardMaterial3D.new()
	belt_mat.albedo_texture = ImageTexture.create_from_image(belt_img)
	belt_mat.uv1_scale = Vector3(14, 1, 1)
	belt_mat.roughness = 0.8
	belt_mat.texture_filter = BaseMaterial3D.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS
	box(Vector3(8, 0.12, 1), mat("#2b2f33", 0.8), Vector3(6, 1, 20))
	var bp := PlaneMesh.new()
	bp.size = Vector2(8, 1)
	_inst(bp, belt_mat, Vector3(6, 1.065, 20), null, false)
	box(Vector3(8.1, 0.25, 0.08), M.steel, Vector3(6, 1, 20.52))
	box(Vector3(8.1, 0.25, 0.08), M.steel, Vector3(6, 1, 19.48))
	for x in [2.6, 6.0, 9.4]:
		for z in [19.55, 20.45]: cyl(0.05, 0.05, 1, M.steel, Vector3(x, 0.5, z), null, true, 8)
	# Abholregal
	var g := group(Vector3(11.9, 0, 20))
	for p in [Vector2(-0.85, -0.65), Vector2(0.85, -0.65), Vector2(-0.85, 0.65), Vector2(0.85, 0.65)]:
		box(Vector3(0.06, 2.2, 0.06), M.steel, Vector3(p.x, 1.1, p.y), g)
	for y in [0.9, 1.5, 2.1]: box(Vector3(1.8, 0.04, 1.4), M.steel, Vector3(0, y, 0), g)
	box(Vector3(1.8, 0.08, 1.4), mat("#ffb36b", 0.6, 0.0, "#ff7a1a", 1.8), Vector3(0, 2.3, 0), g, false)
	for s in [-1, 1]:
		var sg := group(Vector3(0, 2.65, s * 0.71), 0.0 if s > 0 else PI, g)
		box(Vector3(1.8, 0.45, 0.02), M.orange, Vector3(0, 0, -0.01), sg, false)
		label("ABHOLUNG", 62, Cfg.CREAM, Vector3(0, 0, 0.01), sg)
	# Zone
	var zp := PlaneMesh.new()
	zp.size = Vector2(3.3, 3.3)
	zone_mat = ShaderMaterial.new()
	zone_mat.shader = load("res://shaders/ring.gdshader")
	zone_mat.set_shader_parameter("color", Color("#ff7a1a"))
	zone_mat.set_shader_parameter("inner", 0.88)
	_inst(zp, zone_mat, Vector3(ZONE.x, 0.03, ZONE.z), null, false)
	obs.append_array([[-1.4, 1.4, 18.9, 21.1], [1.9, 10.1, 19.4, 20.6], [10.9, 12.9, 19.2, 20.8]])


## Kollision mit Möbeln und Wänden (Kreis gegen Rechtecke)
func push_out(p: Vector3, r: float) -> Vector3:
	for o in obs:
		var x0: float = o[0]
		var x1: float = o[1]
		var z0: float = o[2]
		var z1: float = o[3]
		if p.x > x0 - r and p.x < x1 + r and p.z > z0 - r and p.z < z1 + r:
			var dl := p.x - (x0 - r)
			var dr := (x1 + r) - p.x
			var db := p.z - (z0 - r)
			var df := (z1 + r) - p.z
			var m := minf(minf(dl, dr), minf(db, df))
			if m == dl: p.x = x0 - r
			elif m == dr: p.x = x1 + r
			elif m == db: p.z = z0 - r
			else: p.z = z1 + r
	p.x = clampf(p.x, -RX + 0.5, RX - 0.5)
	p.z = clampf(p.z, RZ0 + 0.5, RZ1 - 0.5)
	return p


## 0 = Tag, 1 = Nacht
func apply_night(f: float) -> void:
	env.ambient_light_energy = 0.55 - 0.32 * f
	sun.light_energy = 0.75 - 0.55 * f
	for l in lamps:
		l.light_energy = 1.1 + 0.3 * f
		l.light_color = Color(1, 0.84 - 0.2 * f, 0.63 - 0.25 * f)
	for m in win_mats: m.set_shader_parameter("night", f)
