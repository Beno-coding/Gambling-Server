extends SceneTree
## Gibt Größe und Ursprung aller Modelle in assets/models aus.
func _aabb(n: Node, xf: Transform3D, acc: Array) -> void:
	var x := xf
	if n is Node3D: x = xf * (n as Node3D).transform
	if n is MeshInstance3D and (n as MeshInstance3D).mesh:
		var a := x * (n as MeshInstance3D).mesh.get_aabb()
		acc[0] = a if acc[0] == null else (acc[0] as AABB).merge(a)
		acc[1] += (n as MeshInstance3D).mesh.get_faces().size() / 3
	for c in n.get_children(): _aabb(c, x, acc)
func _initialize() -> void:
	var d := DirAccess.open("res://assets/models")
	for name in d.get_directories():
		var f := ""
		for fn in DirAccess.get_files_at("res://assets/models/" + name):
			if fn.ends_with(".gltf"): f = fn
		var ps: PackedScene = load("res://assets/models/%s/%s" % [name, f])
		var inst := ps.instantiate()
		var acc := [null, 0]
		_aabb(inst, Transform3D(), acc)
		var a: AABB = acc[0]
		print("%-28s size=(%.2f, %.2f, %.2f) pos=(%.2f, %.2f, %.2f) tris=%d" % [name, a.size.x, a.size.y, a.size.z, a.position.x, a.position.y, a.position.z, acc[1]])
	quit()
