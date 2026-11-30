class_name Juice
extends Node3D
## Partikel-Effekte: Konfetti, Münzen, Pommes-Krümel, Ketchup, Rauch.

var _confetti_mesh: QuadMesh
var _coin_mesh: CylinderMesh
var _crumb_mesh: BoxMesh
var _blob_mesh: SphereMesh
var _smoke_mesh: SphereMesh
var crumbs: CPUParticles3D        # dauerhaft beim Saugen


func _ready() -> void:
	_confetti_mesh = QuadMesh.new()
	_confetti_mesh.size = Vector2(0.09, 0.05)
	_confetti_mesh.material = _vc_mat(true)
	_coin_mesh = CylinderMesh.new()
	_coin_mesh.top_radius = 0.09
	_coin_mesh.bottom_radius = 0.09
	_coin_mesh.height = 0.02
	_coin_mesh.radial_segments = 14
	var cm := StandardMaterial3D.new()
	cm.albedo_color = Color("#ffcf3a")
	cm.metallic = 0.9
	cm.roughness = 0.25
	cm.emission_enabled = true
	cm.emission = Color("#a86a00")
	cm.emission_energy_multiplier = 0.6
	_coin_mesh.material = cm
	_crumb_mesh = BoxMesh.new()
	_crumb_mesh.size = Vector3(0.035, 0.035, 0.16)
	var fm := StandardMaterial3D.new()
	fm.albedo_color = Color("#f2b93b")
	fm.roughness = 0.5
	_crumb_mesh.material = fm
	_blob_mesh = SphereMesh.new()
	_blob_mesh.radius = 0.06
	_blob_mesh.height = 0.12
	_blob_mesh.radial_segments = 8
	_blob_mesh.rings = 4
	var km := StandardMaterial3D.new()
	km.albedo_color = Color("#c8150c")
	km.roughness = 0.2
	_blob_mesh.material = km
	_smoke_mesh = SphereMesh.new()
	_smoke_mesh.radius = 0.5
	_smoke_mesh.height = 1.0
	_smoke_mesh.radial_segments = 10
	_smoke_mesh.rings = 6
	var sm := _vc_mat(false)
	sm.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	_smoke_mesh.material = sm

	crumbs = CPUParticles3D.new()
	crumbs.mesh = _crumb_mesh
	crumbs.amount = 70
	crumbs.lifetime = 0.55
	crumbs.emitting = false
	crumbs.local_coords = false
	crumbs.emission_shape = CPUParticles3D.EMISSION_SHAPE_SPHERE
	crumbs.emission_sphere_radius = 0.45
	crumbs.direction = Vector3.UP
	crumbs.spread = 40
	crumbs.initial_velocity_min = 2.0
	crumbs.initial_velocity_max = 4.5
	crumbs.gravity = Vector3(0, -9, 0)
	crumbs.angular_velocity_min = -720
	crumbs.angular_velocity_max = 720
	crumbs.particle_flag_rotate_y = true
	crumbs.scale_amount_min = 0.6
	crumbs.scale_amount_max = 1.3
	add_child(crumbs)


func _vc_mat(unshaded: bool) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.vertex_color_use_as_albedo = true
	m.cull_mode = BaseMaterial3D.CULL_DISABLED
	if unshaded: m.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	m.billboard_mode = BaseMaterial3D.BILLBOARD_PARTICLES if not unshaded else BaseMaterial3D.BILLBOARD_DISABLED
	return m


func _burst(mesh: Mesh, pos: Vector3, amount: int, life: float, vel: Vector2, spread: float, grav: float, dir := Vector3.UP) -> CPUParticles3D:
	var p := CPUParticles3D.new()
	p.mesh = mesh
	p.amount = amount
	p.lifetime = life
	p.one_shot = true
	p.explosiveness = 0.95
	p.local_coords = false
	p.direction = dir
	p.spread = spread
	p.initial_velocity_min = vel.x
	p.initial_velocity_max = vel.y
	p.gravity = Vector3(0, grav, 0)
	p.angular_velocity_min = -600
	p.angular_velocity_max = 600
	p.particle_flag_rotate_y = true
	p.position = pos
	add_child(p)
	p.emitting = true
	get_tree().create_timer(life + 0.5, true, false, false).timeout.connect(p.queue_free)
	return p


func confetti(pos: Vector3, amount := 160, power := 1.0) -> void:
	var p := _burst(_confetti_mesh, pos, amount, 3.2, Vector2(4, 9) * power, 70, -4.5)
	p.damping_min = 2.0
	p.damping_max = 3.5
	var g := Gradient.new()
	g.offsets = PackedFloat32Array([0.0, 0.2, 0.4, 0.6, 0.8, 1.0])
	g.colors = PackedColorArray([Color("#ff7a1a"), Color("#f6c343"), Color("#1d5a4d"), Color("#ff3b6b"), Color("#3cc8ff"), Color("#ffffff")])
	g.interpolation_mode = Gradient.GRADIENT_INTERPOLATE_CONSTANT
	p.color_initial_ramp = g
	p.angular_velocity_min = -900
	p.angular_velocity_max = 900
	p.particle_flag_rotate_y = false
	p.particle_flag_align_y = false
	p.scale_amount_min = 0.8
	p.scale_amount_max = 1.6


func coins(pos: Vector3, amount := 12) -> void:
	_burst(_coin_mesh, pos, amount, 1.1, Vector2(3, 6), 35, -14)


func fries(pos: Vector3, amount := 30, power := 1.0) -> void:
	_burst(_crumb_mesh, pos, amount, 1.2, Vector2(3, 7) * power, 60, -12)


func ketchup(pos: Vector3, dir := Vector3.UP, amount := 18) -> void:
	var p := _burst(_blob_mesh, pos, amount, 0.7, Vector2(2, 5), 55, -12, dir)
	p.scale_amount_min = 0.5
	p.scale_amount_max = 1.4


func smoke(pos: Vector3, amount := 14, col := Color(0.6, 0.58, 0.55, 0.55)) -> void:
	var p := _burst(_smoke_mesh, pos, amount, 1.4, Vector2(0.6, 2.0), 80, 0.6)
	p.explosiveness = 0.9
	var c := Curve.new()
	c.add_point(Vector2(0, 0.4))
	c.add_point(Vector2(1, 1.6))
	p.scale_amount_curve = c
	var g := Gradient.new()
	g.colors = PackedColorArray([col, Color(col.r, col.g, col.b, 0.0)])
	p.color_ramp = g
	p.angular_velocity_min = 0
	p.angular_velocity_max = 0
