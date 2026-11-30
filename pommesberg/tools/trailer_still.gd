extends Node
## Hilfsknoten: macht während --trailer bei bestimmten Sekunden Screenshots.
var times := []
var out := ""
var tr: Node
func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	process_priority = 200
func _process(_dt: float) -> void:
	if tr == null: return
	for tm in times.duplicate():
		if tr.T >= tm:
			times.erase(tm)
			await RenderingServer.frame_post_draw
			get_viewport().get_texture().get_image().save_png("%s/t_%05.1f.png" % [out, tm])
