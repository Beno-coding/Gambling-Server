class_name Mountain
extends Node3D
## Der Pommesberg als Höhenfeld (113×113 Punkte über 30×30 m).
## Die Höhen liegen in einer Float-Textur, der Shader verschiebt die Vertices.

const N := 112
const SIZE := 30.0
const HS := SIZE / 2.0
const C := SIZE / N
const V := N + 1
const DECO := 900

var H := PackedFloat32Array()
var dens := 1.0
var dirty := false
var _rect := Rect2i()   # Bereich, in dem das Nachrutschen läuft
var _img: Image
var _tex: ImageTexture
var _mesh: MeshInstance3D
var _deco: MultiMeshInstance3D
var _deco_p: Array = []
var _deco_acc := 0.0


func _ready() -> void:
	H.resize(V * V)
	_img = Image.create_from_data(V, V, false, Image.FORMAT_RF, H.to_byte_array())
	_tex = ImageTexture.create_from_image(_img)

	var pm := PlaneMesh.new()
	pm.size = Vector2(SIZE, SIZE)
	pm.subdivide_width = N - 1
	pm.subdivide_depth = N - 1
	var sm := ShaderMaterial.new()
	sm.shader = load("res://shaders/mountain.gdshader")
	sm.set_shader_parameter("hmap", _tex)
	sm.set_shader_parameter("cell", C)
	sm.set_shader_parameter("grid", float(N))
	_mesh = MeshInstance3D.new()
	_mesh.mesh = pm
	_mesh.material_override = sm
	_mesh.custom_aabb = AABB(Vector3(-HS, -1, -HS), Vector3(SIZE, 14, SIZE))
	add_child(_mesh)

	# echte 3D-Pommes auf der Oberfläche
	var fry := BoxMesh.new()
	fry.size = Vector3(0.06, 0.06, 0.42)
	var fm := StandardMaterial3D.new()
	fm.albedo_color = Color("#e9a93a")
	fm.roughness = 0.5
	fry.material = fm
	var mm := MultiMesh.new()
	mm.transform_format = MultiMesh.TRANSFORM_3D
	mm.mesh = fry
	mm.instance_count = DECO
	_deco = MultiMeshInstance3D.new()
	_deco.multimesh = mm
	add_child(_deco)
	for k in DECO:
		var a := randf() * TAU
		var r := sqrt(randf()) * 11.0
		_deco_p.append([cos(a) * r, sin(a) * r, randf() * TAU, randf_range(-0.3, 0.3)])


## Erzeugt einen neuen Berg mit "total" Pommes.
func generate(berg: int, total: float) -> void:
	var sc := 1.0 + 0.22 * (berg - 1)
	var hm: float = min(8.3, 7.4 * sc)
	var sig: float = min(5.4, 4.4 * sc)
	for j in V:
		for i in V:
			var x := -HS + i * C
			var z := -HS + j * C
			var r := sqrt(x * x + z * z)
			var lump := (sin(x * 0.71 + 1.3) + sin(z * 0.93 + 0.4) + sin((x + z) * 0.47) + sin((x - z) * 1.3) * 0.5) * 0.28
			var base := hm * exp(-r * r / (2.0 * sig * sig))
			var edge := clampf((HS - 1.5 - r) / 2.5, 0.0, 1.0)
			H[j * V + i] = max(0.0, base + lump * min(1.0, base / 2.0) - 0.35) * edge
	talus(40, 0.25, Rect2i(0, 0, N, N))
	var vol := 0.0
	for k in H.size(): vol += H[k]
	dens = total / (vol * C * C)
	dirty = false
	upload()
	update_deco()


## Dichte neu bestimmen, wenn ein gespeichertes Höhenfeld geladen wird
## (die Dichte hängt nur vom Ausgangsberg ab, daher erst generieren, dann laden).
func load_heights(packed: String) -> bool:
	if packed.is_empty(): return false
	var raw := Marshalls.base64_to_raw(packed)
	if raw.is_empty(): return false
	var bytes := raw.decompress(V * V * 4, FileAccess.COMPRESSION_ZSTD)
	if bytes.size() != V * V * 4: return false
	H = bytes.to_float32_array()
	upload()
	update_deco()
	return true


func clear() -> void:
	H.fill(0.0)
	dirty = false
	upload()
	update_deco()


func pack_heights() -> String:
	return Marshalls.raw_to_base64(H.to_byte_array().compress(FileAccess.COMPRESSION_ZSTD))


## Nachrutschen: zu steile Kanten geben Material an den Nachbarn ab.
func talus(iter: int, f: float, rect: Rect2i) -> Rect2i:
	var m := C * 1.05
	var i0 := maxi(0, rect.position.x)
	var j0 := maxi(0, rect.position.y)
	var i1 := mini(N - 1, rect.end.x)
	var j1 := mini(N - 1, rect.end.y)
	var ci0 := N
	var cj0 := N
	var ci1 := -1
	var cj1 := -1
	for it in iter:
		for j in range(j0, j1 + 1):
			for i in range(i0, i1 + 1):
				var k := j * V + i
				var hk := H[k]
				var changed := false
				var n := k + 1
				var d := hk - H[n]
				if d > m:
					var t := (d - m) * f
					hk -= t
					H[n] += t
					changed = true
				elif d < -m:
					var t := (-d - m) * f
					H[n] -= t
					hk += t
					changed = true
				n = k + V
				d = hk - H[n]
				if d > m:
					var t := (d - m) * f
					hk -= t
					H[n] += t
					changed = true
				elif d < -m:
					var t := (-d - m) * f
					H[n] -= t
					hk += t
					changed = true
				if changed:
					H[k] = hk
					if i < ci0: ci0 = i
					if i > ci1: ci1 = i
					if j < cj0: cj0 = j
					if j > cj1: cj1 = j
	if ci1 < 0: return Rect2i()
	return Rect2i(ci0, cj0, ci1 - ci0 + 1, cj1 - cj0 + 1)


func _mark(i0: int, j0: int, i1: int, j1: int) -> void:
	var r := Rect2i(i0, j0, i1 - i0 + 1, j1 - j0 + 1)
	_rect = r if not dirty else _rect.merge(r)
	dirty = true


func height_at(x: float, z: float) -> float:
	var fx := (x + HS) / C
	var fz := (z + HS) / C
	if fx < 0 or fz < 0 or fx >= N or fz >= N: return 0.0
	var i := int(fx)
	var j := int(fz)
	var u := fx - i
	var v := fz - j
	var k := j * V + i
	return H[k] * (1 - u) * (1 - v) + H[k + 1] * u * (1 - v) + H[k + V] * (1 - u) * v + H[k + V + 1] * u * v


## Saugt bis zu "want" Pommes in einem Kreis ab, gibt die echte Menge zurück.
func dig(cx: float, cz: float, r: float, want: float) -> float:
	var vol := want / dens
	var i0 := maxi(0, floori((cx - r + HS) / C))
	var i1 := mini(N, ceili((cx + r + HS) / C))
	var j0 := maxi(0, floori((cz - r + HS) / C))
	var j1 := mini(N, ceili((cz + r + HS) / C))
	var r2 := r * r
	var sw := 0.0
	for j in range(j0, j1 + 1):
		for i in range(i0, i1 + 1):
			var k := j * V + i
			if H[k] <= 0: continue
			var x := -HS + i * C - cx
			var z := -HS + j * C - cz
			var d2 := x * x + z * z
			if d2 < r2: sw += 1.0 - d2 / r2
	if sw == 0.0: return 0.0
	var per := vol / (C * C) / sw
	var rem := 0.0
	for j in range(j0, j1 + 1):
		for i in range(i0, i1 + 1):
			var k := j * V + i
			if H[k] <= 0: continue
			var x := -HS + i * C - cx
			var z := -HS + j * C - cz
			var d2 := x * x + z * z
			if d2 >= r2: continue
			var dh: float = min(H[k], per * (1.0 - d2 / r2))
			H[k] -= dh
			rem += dh
	_mark(i0, j0, i1, j1)
	return rem * C * C * dens


func remaining() -> float:
	var v := 0.0
	for k in H.size(): v += H[k]
	return v * C * C * dens


## Raycast vom Auge aus auf das Höhenfeld. Gibt Trefferpunkt oder null zurück.
func ray_hit(o: Vector3, dir: Vector3, max_d: float):
	var d := 0.25
	while d < max_d:
		var p := o + dir * d
		if p.y < 0: return null
		var h := height_at(p.x, p.z)
		if h > 0.02 and p.y <= h: return Vector3(p.x, h, p.z)
		d += 0.05
	return null


func upload() -> void:
	_img.set_data(V, V, false, Image.FORMAT_RF, H.to_byte_array())
	_tex.update(_img)


func update_deco() -> void:
	var mm := _deco.multimesh
	for k in DECO:
		var p: Array = _deco_p[k]
		var h := height_at(p[0], p[1])
		var b := Basis.from_euler(Vector3(p[3], p[2], 0.0))
		if h <= 0.12: b = b.scaled(Vector3(0.001, 0.001, 0.001))
		mm.set_instance_transform(k, Transform3D(b, Vector3(p[0], h + 0.02, p[1])))


func tick(dt: float) -> void:
	if dirty:
		var r := talus(1, 0.25, _rect.grow(2))
		if r.size == Vector2i.ZERO:
			dirty = false
		else:
			_rect = r
		upload()
	_deco_acc += dt
	if _deco_acc > 0.25:
		_deco_acc = 0.0
		update_deco()
