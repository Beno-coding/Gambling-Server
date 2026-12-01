extends Node
## Entwickler-Werkzeug: automatische Screenshots.
## godot --path . -- --shot=user://a.png --pose=x,y,z,yaw,pitch [--night] [--start] [--slot=1] [--redo] [--suck]

var main: Node
var args := {}
var frames := 0


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	main.no_save = true
	for a in OS.get_cmdline_user_args():
		var kv := a.trim_prefix("--").split("=", true, 1)
		args[kv[0]] = kv[1] if kv.size() > 1 else "1"


func _process(_dt: float) -> void:
	frames += 1
	if frames == 1:
		if args.has("nogi"): main.world.env.sdfgi_enabled = false
		if args.has("nossr"): main.world.env.ssr_enabled = false
		if args.has("nofog"): main.world.env.volumetric_fog_enabled = false
		if args.has("noprobe"):
			for n in main.world.find_children("*", "ReflectionProbe", true, false): n.queue_free()
		if args.has("nomsaa"): get_viewport().msaa_3d = Viewport.MSAA_DISABLED
		if args.has("nossil"):
			main.world.env.ssil_enabled = false
			main.world.env.ssao_enabled = false
	if frames == 2:
		if args.has("start"): main._start()
		if args.has("night"): main.S.c.clock = Cfg.DAYLEN - 2
		if args.has("redo"):
			main.S.c.clock = Cfg.DAYLEN
			main._redo_start()
		if args.has("slot"):
			main.S.c.pan = 1
			main.S.c.ketchup = 1
			main.S.c.mg = 1
			main._sel_slot(int(args.slot))
		if args.has("money"): main.S.money = float(args.money)
		if args.has("shop"):
			main.shop_mode = true
			main._update_mouse()
		if args.has("bots"):
			main.S.lv.bots = int(args.bots)
			main._sync_bots()
	if args.has("pose") and frames >= 2:
		var p: PackedStringArray = args.pose.split(",")
		main.ppos = Vector3(float(p[0]), float(p[1]), float(p[2]))
		main.yaw = float(p[3])
		main.pitch = float(p[4])
		main.cam_y = main.ppos.y + 1.65
	if args.has("suck") and frames > 10: main.sucking_input = true
	if args.has("redo") and frames > 5 and main.RD.state == "walk":
		main.RD.g.position = main.ppos + Vector3(-sin(main.yaw), 0, -cos(main.yaw)) * 4.0
	if frames == int(args.get("frames", "40")):
		var img := get_viewport().get_texture().get_image()
		img.save_png(args.shot)
		print("Screenshot: ", ProjectSettings.globalize_path(args.shot))
		get_tree().quit()
