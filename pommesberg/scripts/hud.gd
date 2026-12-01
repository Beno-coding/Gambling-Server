class_name Hud
extends CanvasLayer
## Alle Bildschirm-Elemente: Anzeigen, Shop, Menüs.

signal buy_upgrade(id: String)
signal buy_weapon(id: String)
signal select_slot(i: int)
signal drink_pressed
signal start_pressed
signal next_berg_pressed
signal reset_confirmed
signal resume_pressed
signal quit_pressed
signal settings_changed

const PANEL_BG := Color(1.0, 0.98, 0.94, 0.94)
const CARD_BG := Color(1, 1, 1)
const LINE := Color(0.165, 0.114, 0.063, 0.13)

var title_font: Font
var bold_font: Font
var semi_font: Font

var money: Label
var clock: Label
var rate: Label
var pct_txt: Label
var pct_bar: ProgressBar
var left_txt: Label
var boss: PanelContainer
var boss_txt: Label
var boss_bar: ProgressBar
var hp_txt: Label
var hp_bar: ProgressBar
var tank_txt: Label
var tank_bar: ProgressBar
var queue_txt: Label
var bags_txt: Label
var slots_box: HBoxContainer
var shop: PanelContainer
var shop_hint: PanelContainer
var shop_hint_lbl: Label
var up_btns := {}
var weap_btns := {}
var cross: Control
var cross_state := 0      # 0 normal, 1 auf Ziel, 2 zu weit
var hint: Label
var toast_panel: PanelContainer
var toast_lbl: Label
var toast_t := 0.0
var fx: ColorRect
var ko: Control
var ko_txt: Label
var start_ov: Control
var start_count: Label
var done_ov: Control
var done_grid: GridContainer
var pause_ov: Control
var sens_slider: HSlider
var vol_slider: HSlider
var full_check: CheckBox
var reset_btn: Button
var _reset_armed := 0.0
var fx_layer: CanvasLayer
var flash_rect: ColorRect
var bars_top: ColorRect
var bars_bot: ColorRect
var combo_lbl: Label
var combo_shown := 0
var game_ui: Array[CanvasItem] = []


func _ready() -> void:
	layer = 1
	process_mode = Node.PROCESS_MODE_ALWAYS
	title_font = load("res://fonts/LilitaOne-Regular.ttf")
	bold_font = load("res://fonts/Inter-Bold.otf")
	semi_font = load("res://fonts/Inter-SemiBold.otf")

	fx = ColorRect.new()
	fx.set_anchors_preset(Control.PRESET_FULL_RECT)
	fx.mouse_filter = Control.MOUSE_FILTER_IGNORE
	var sm := ShaderMaterial.new()
	sm.shader = load("res://shaders/vignette.gdshader")
	fx.material = sm
	add_child(fx)

	_build_top()
	_build_progress()
	_build_status()
	_build_shop()
	_build_shop_hint()
	_build_cross()
	_build_toast()
	_build_ko()
	_build_start()
	_build_done()
	_build_pause()
	_build_fx()


# ---------- Bausteine ----------
func _panel(radius := 18, bg := PANEL_BG) -> PanelContainer:
	var p := PanelContainer.new()
	var sb := StyleBoxFlat.new()
	sb.bg_color = bg
	sb.set_corner_radius_all(radius)
	sb.shadow_color = Color(0, 0, 0, 0.25)
	sb.shadow_size = 14
	sb.shadow_offset = Vector2(0, 6)
	sb.content_margin_left = 16
	sb.content_margin_right = 16
	sb.content_margin_top = 12
	sb.content_margin_bottom = 12
	p.add_theme_stylebox_override("panel", sb)
	p.mouse_filter = Control.MOUSE_FILTER_IGNORE
	return p


func _lbl(text: String, size := 15, col := Cfg.INK, font: Font = null) -> Label:
	var l := Label.new()
	l.text = text
	l.add_theme_font_size_override("font_size", size)
	l.add_theme_color_override("font_color", col)
	if font: l.add_theme_font_override("font", font)
	l.mouse_filter = Control.MOUSE_FILTER_IGNORE
	return l


func _bar(col: Color, h := 10) -> ProgressBar:
	var b := ProgressBar.new()
	b.show_percentage = false
	b.custom_minimum_size = Vector2(0, h)
	b.max_value = 1.0
	b.step = 0.0
	var bg := StyleBoxFlat.new()
	bg.bg_color = LINE
	bg.set_corner_radius_all(h / 2)
	var fg := StyleBoxFlat.new()
	fg.bg_color = col
	fg.set_corner_radius_all(h / 2)
	b.add_theme_stylebox_override("background", bg)
	b.add_theme_stylebox_override("fill", fg)
	b.mouse_filter = Control.MOUSE_FILTER_IGNORE
	return b


func _row(a: Label, b: Label) -> HBoxContainer:
	var r := HBoxContainer.new()
	a.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	r.add_child(a)
	r.add_child(b)
	r.mouse_filter = Control.MOUSE_FILTER_IGNORE
	return r


func _solid_button(text: String) -> Button:
	var b := Button.new()
	b.text = text
	b.custom_minimum_size = Vector2(0, 50)
	b.add_theme_font_override("font", title_font)
	b.add_theme_font_size_override("font_size", 20)
	for st in ["normal", "hover", "pressed", "focus"]:
		var sb := StyleBoxFlat.new()
		sb.bg_color = Cfg.ORANGE if st != "hover" else Cfg.ORANGE.lightened(0.12)
		if st == "pressed": sb.bg_color = Cfg.ORANGE.darkened(0.15)
		sb.set_corner_radius_all(12)
		if st == "focus":
			sb.draw_center = false
			sb.border_color = Cfg.TEAL
			sb.set_border_width_all(3)
		b.add_theme_stylebox_override(st, sb)
	for c in ["font_color", "font_hover_color", "font_pressed_color", "font_focus_color"]:
		b.add_theme_color_override(c, Color.WHITE)
	return b


func _ghost_button(text: String) -> Button:
	var b := Button.new()
	b.text = text
	b.flat = true
	b.add_theme_font_size_override("font_size", 14)
	b.add_theme_color_override("font_color", Cfg.MUTED)
	b.add_theme_color_override("font_hover_color", Cfg.ORANGE)
	b.alignment = HORIZONTAL_ALIGNMENT_LEFT
	return b


func _overlay() -> Control:
	var o := ColorRect.new()
	o.color = Color(0.106, 0.082, 0.067, 0.72)
	o.set_anchors_preset(Control.PRESET_FULL_RECT)
	add_child(o)
	var cc := CenterContainer.new()
	cc.set_anchors_preset(Control.PRESET_FULL_RECT)
	o.add_child(cc)
	return o


func _card(o: Control, width := 500) -> VBoxContainer:
	var p := _panel(24)
	p.mouse_filter = Control.MOUSE_FILTER_STOP
	(p.get_theme_stylebox("panel") as StyleBoxFlat).content_margin_left = 30
	(p.get_theme_stylebox("panel") as StyleBoxFlat).content_margin_right = 30
	(p.get_theme_stylebox("panel") as StyleBoxFlat).content_margin_top = 26
	(p.get_theme_stylebox("panel") as StyleBoxFlat).content_margin_bottom = 26
	p.custom_minimum_size = Vector2(width, 0)
	o.get_child(0).add_child(p)
	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 12)
	p.add_child(v)
	return v


func _wrap(text: String, size := 15, col := Cfg.INK) -> Label:
	var l := _lbl(text, size, col)
	l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	l.custom_minimum_size = Vector2(400, 0)
	return l


# ---------- HUD ----------
func _build_top() -> void:
	var p := _panel()
	p.position = Vector2(16, 14)
	add_child(p)
	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 0)
	p.add_child(v)
	v.add_child(_lbl("BensoXXL", 22, Cfg.ORANGE, title_font))
	money = _lbl("0,00 €", 40, Cfg.INK, title_font)
	v.add_child(money)
	clock = _lbl("Tag 1 · 10:00 Uhr", 13, Cfg.INK, bold_font)
	v.add_child(clock)
	rate = _lbl("0,00 € pro Sekunde", 13, Cfg.MUTED)
	v.add_child(rate)


func _build_progress() -> void:
	var anchor := Control.new()
	anchor.set_anchors_preset(Control.PRESET_CENTER_TOP)
	anchor.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(anchor)
	var p := _panel()
	p.custom_minimum_size = Vector2(440, 0)
	p.position = Vector2(-220, 14)
	anchor.add_child(p)
	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 4)
	p.add_child(v)
	pct_txt = _lbl("0,0 % verpackt", 22, Cfg.INK, title_font)
	pct_txt.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	v.add_child(pct_txt)
	pct_bar = _bar(Cfg.ORANGE, 14)
	var fg := StyleBoxTexture.new()
	var grad := Gradient.new()
	grad.set_color(0, Cfg.GOLD)
	grad.set_color(1, Cfg.ORANGE)
	var gt := GradientTexture2D.new()
	gt.gradient = grad
	gt.width = 256
	gt.height = 4
	var fsb := StyleBoxFlat.new()
	fsb.bg_color = Cfg.ORANGE
	fsb.set_corner_radius_all(7)
	pct_bar.add_theme_stylebox_override("fill", fsb)
	v.add_child(pct_bar)
	left_txt = _lbl("", 13, Cfg.MUTED)
	left_txt.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	v.add_child(left_txt)

	boss = _panel(18, Color(0.165, 0.082, 0.188, 0.94))
	boss.custom_minimum_size = Vector2(420, 0)
	boss.position = Vector2(-210, 128)
	anchor.add_child(boss)
	var bv := VBoxContainer.new()
	boss.add_child(bv)
	boss_txt = _lbl("REDO · Nacht 1", 20, Color("#ff9a4a"), title_font)
	boss_txt.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	bv.add_child(boss_txt)
	boss_bar = _bar(Color("#ff3b2f"), 14)
	(boss_bar.get_theme_stylebox("background") as StyleBoxFlat).bg_color = Color(1, 1, 1, 0.14)
	bv.add_child(boss_bar)
	boss.visible = false


func _build_status() -> void:
	var anchor := Control.new()
	anchor.set_anchors_preset(Control.PRESET_BOTTOM_LEFT)
	anchor.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(anchor)
	var p := _panel()
	p.custom_minimum_size = Vector2(290, 0)
	p.position = Vector2(16, -180)
	anchor.add_child(p)
	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 3)
	p.add_child(v)
	hp_txt = _lbl("100 / 100", 14, Cfg.INK, bold_font)
	v.add_child(_row(_lbl("Leben", 14), hp_txt))
	hp_bar = _bar(Color("#e8401a"))
	v.add_child(hp_bar)
	tank_txt = _lbl("0 / 50", 14, Cfg.INK, bold_font)
	v.add_child(_row(_lbl("Tank", 14), tank_txt))
	tank_bar = _bar(Cfg.GOLD)
	v.add_child(tank_bar)
	queue_txt = _lbl("leer", 14, Cfg.INK, bold_font)
	v.add_child(_row(_lbl("Packmaschine", 14), queue_txt))
	bags_txt = _lbl("0", 13, Cfg.MUTED, bold_font)
	v.add_child(_row(_lbl("Tüten verkauft", 13, Cfg.MUTED), bags_txt))

	var sp := _panel(14)
	(sp.get_theme_stylebox("panel") as StyleBoxFlat).content_margin_left = 6
	(sp.get_theme_stylebox("panel") as StyleBoxFlat).content_margin_right = 6
	(sp.get_theme_stylebox("panel") as StyleBoxFlat).content_margin_top = 6
	(sp.get_theme_stylebox("panel") as StyleBoxFlat).content_margin_bottom = 6
	sp.position = Vector2(16, -262)
	anchor.add_child(sp)
	slots_box = HBoxContainer.new()
	slots_box.add_theme_constant_override("separation", 6)
	sp.add_child(slots_box)


func render_slots(slot: int, owned: Array, names: Array, subs: Array, drinks: int) -> void:
	for c in slots_box.get_children(): c.queue_free()
	for i in 5:
		var b := Button.new()
		b.custom_minimum_size = Vector2(92, 44)
		b.focus_mode = Control.FOCUS_NONE
		var sel := i == slot
		var sb := StyleBoxFlat.new()
		sb.bg_color = Color("#fff1e4") if sel else CARD_BG
		sb.border_color = Cfg.ORANGE if sel else LINE
		sb.set_border_width_all(2)
		sb.set_corner_radius_all(12)
		sb.content_margin_left = 8
		sb.content_margin_right = 8
		for st in ["normal", "hover", "pressed", "disabled"]: b.add_theme_stylebox_override(st, sb)
		var v := VBoxContainer.new()
		v.mouse_filter = Control.MOUSE_FILTER_IGNORE
		v.add_theme_constant_override("separation", -2)
		v.alignment = BoxContainer.ALIGNMENT_CENTER
		v.set_anchors_preset(Control.PRESET_FULL_RECT)
		b.add_child(v)
		if i < 4:
			v.add_child(_lbl("%d · %s" % [i + 1, names[i]], 13, Cfg.INK, bold_font))
			v.add_child(_lbl(subs[i], 11, Cfg.MUTED))
			b.disabled = not owned[i]
			if not owned[i]: b.modulate = Color(1, 1, 1, 0.4)
			b.pressed.connect(func(): select_slot.emit(i))
		else:
			v.add_child(_lbl("H · Drink", 13, Cfg.INK, bold_font))
			v.add_child(_lbl("%d dabei" % drinks, 11, Cfg.MUTED))
			b.pressed.connect(func(): drink_pressed.emit())
		for l in v.get_children(): (l as Label).horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
		slots_box.add_child(b)


func _shop_button(parent: Node, name: String, id: String, is_weap: bool) -> void:
	var b := Button.new()
	b.custom_minimum_size = Vector2(0, 60)
	b.focus_mode = Control.FOCUS_NONE
	for st in ["normal", "hover", "pressed", "disabled"]:
		var sb := StyleBoxFlat.new()
		sb.bg_color = CARD_BG
		sb.border_color = Cfg.ORANGE if st == "hover" else LINE
		sb.set_border_width_all(2)
		sb.set_corner_radius_all(14)
		b.add_theme_stylebox_override(st, sb)
	var g := GridContainer.new()
	g.columns = 2
	g.mouse_filter = Control.MOUSE_FILTER_IGNORE
	g.set_anchors_preset(Control.PRESET_FULL_RECT)
	g.offset_left = 12
	g.offset_right = -12
	g.offset_top = 8
	g.offset_bottom = -8
	g.add_theme_constant_override("v_separation", 0)
	b.add_child(g)
	var n := _lbl(name, 15, Cfg.INK, bold_font)
	n.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	var lv := _lbl("", 12, Cfg.MUTED)
	lv.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	var info := _lbl("", 13, Cfg.MUTED)
	info.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	info.clip_text = true
	var cost := _lbl("", 14, Cfg.ORANGE, bold_font)
	cost.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	g.add_child(n)
	g.add_child(lv)
	g.add_child(info)
	g.add_child(cost)
	parent.add_child(b)
	var rec := {"btn": b, "lv": lv, "info": info, "cost": cost}
	if is_weap:
		weap_btns[id] = rec
		b.pressed.connect(func(): buy_weapon.emit(id))
	else:
		up_btns[id] = rec
		b.pressed.connect(func(): buy_upgrade.emit(id))


func _build_shop() -> void:
	shop = _panel()
	shop.set_anchors_preset(Control.PRESET_RIGHT_WIDE)
	shop.offset_left = -380
	shop.offset_right = -14
	shop.offset_top = 14
	shop.offset_bottom = -14
	shop.mouse_filter = Control.MOUSE_FILTER_STOP
	add_child(shop)
	shop.visible = false
	var sc := ScrollContainer.new()
	sc.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	shop.add_child(sc)
	var v := VBoxContainer.new()
	v.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	v.add_theme_constant_override("separation", 8)
	sc.add_child(v)
	var head := _lbl("Upgrades", 22, Cfg.INK, title_font)
	v.add_child(head)
	v.add_child(_lbl("Tab, Esc oder Rechtsklick: zurück ins Spiel", 12, Cfg.MUTED))
	for u in Cfg.UP: _shop_button(v, u.name, u.id, false)
	var h2 := _lbl("Waffen & Schutz", 18, Cfg.INK, title_font)
	v.add_child(h2)
	for w in Cfg.WEAP: _shop_button(v, w.name, w.id, true)
	var note := _lbl("Saug Pommes in deinen Tank. An der Packstation (oranger Kreis) leerst du ihn, die Maschine packt Tüten und verkauft sie.", 13, Cfg.MUTED)
	note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	v.add_child(note)


func refresh_shop(s: GameState) -> int:
	var n := 0
	for u in Cfg.UP:
		var r: Dictionary = up_btns[u.id]
		var l: int = s.lv[u.id]
		var mx: bool = l >= u.max
		var c: float = u.base * pow(u.g, l)
		r.btn.disabled = mx or s.money < c
		if not r.btn.disabled: n += 1
		r.btn.modulate = Color(1, 1, 1, 0.5) if r.btn.disabled else Color.WHITE
		r.lv.text = "Max" if mx else "Stufe %d" % l
		r.info.text = Cfg.up_info(u.id, l, s.berg)
		r.cost.text = "" if mx else Cfg.fmt(c)
	for w in Cfg.WEAP:
		var r: Dictionary = weap_btns[w.id]
		var v: int = s.c[w.id]
		var mx: bool = v >= 1 if w.type == "own" else v >= w.max
		var c: float = w.base * pow(w.g, v) if w.type == "lvl" else w.price
		r.btn.disabled = mx or s.money < c
		if not r.btn.disabled and w.id != "drinks": n += 1
		r.btn.modulate = Color(1, 1, 1, 0.5) if r.btn.disabled else Color.WHITE
		if w.type == "own": r.lv.text = "Gekauft" if v else ""
		elif w.type == "lvl": r.lv.text = "Max" if mx else "Stufe %d" % v
		else: r.lv.text = "%d/%d" % [v, w.max]
		r.info.text = Cfg.weap_info(w.id, v)
		r.cost.text = "" if mx else Cfg.fmt(c)
	set_shop_hint(n)
	return n


func _build_cross() -> void:
	var anchor := Control.new()
	anchor.set_anchors_preset(Control.PRESET_CENTER)
	anchor.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(anchor)
	cross = Control.new()
	cross.mouse_filter = Control.MOUSE_FILTER_IGNORE
	anchor.add_child(cross)
	cross.draw.connect(func():
		var col := Color(1, 1, 1, 0.6)
		var r := 13.0
		if cross_state == 1:
			col = Cfg.ORANGE
			r = 15.0
		elif cross_state == 2:
			col = Color(1, 1, 1, 0.2)
		cross.draw_arc(Vector2.ZERO, r, 0, TAU, 40, col, 2.0, true)
		cross.draw_circle(Vector2.ZERO, 4.5, Color(0, 0, 0, 0.3))
		cross.draw_circle(Vector2.ZERO, 3.0, Color.WHITE))
	hint = _lbl("", 15, Color.WHITE, bold_font)
	var hs := StyleBoxFlat.new()
	hs.bg_color = Color(0, 0, 0, 0.7)
	hs.set_corner_radius_all(10)
	hs.content_margin_left = 14
	hs.content_margin_right = 14
	hs.content_margin_top = 8
	hs.content_margin_bottom = 8
	hint.add_theme_stylebox_override("normal", hs)
	hint.position = Vector2(-150, 80)
	hint.visible = false
	anchor.add_child(hint)


func _build_shop_hint() -> void:
	var anchor := Control.new()
	anchor.set_anchors_preset(Control.PRESET_CENTER_BOTTOM)
	anchor.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(anchor)
	shop_hint = _panel(14)
	anchor.add_child(shop_hint)
	shop_hint_lbl = _lbl("Tab: Shop", 15, Cfg.INK, bold_font)
	shop_hint.add_child(shop_hint_lbl)


func set_shop_hint(affordable: int) -> void:
	var txt := "Tab: Shop" + (("  ·  %d bezahlbar" % affordable) if affordable > 0 else "")
	if shop_hint_lbl.text != txt:
		shop_hint_lbl.text = txt
		shop_hint_lbl.add_theme_color_override("font_color", Cfg.ORANGE if affordable > 0 else Cfg.INK)
		shop_hint.reset_size()
	shop_hint.position = Vector2(-shop_hint.size.x / 2, -shop_hint.size.y - 16)


func set_cross(state: int) -> void:
	if state != cross_state:
		cross_state = state
		cross.queue_redraw()


func _build_toast() -> void:
	var anchor := Control.new()
	anchor.set_anchors_preset(Control.PRESET_CENTER_TOP)
	anchor.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(anchor)
	toast_panel = _panel(14, Color("#1f8a5b"))
	toast_panel.position = Vector2(0, 210)
	anchor.add_child(toast_panel)
	toast_lbl = _lbl("", 16, Color.WHITE, bold_font)
	toast_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	toast_panel.add_child(toast_lbl)
	toast_panel.visible = false


func toast(msg: String, warn := false) -> void:
	toast_lbl.text = msg
	(toast_panel.get_theme_stylebox("panel") as StyleBoxFlat).bg_color = Color("#b3261e") if warn else Color("#1f8a5b")
	toast_panel.visible = true
	toast_panel.reset_size()
	toast_panel.position.x = -toast_panel.size.x / 2
	toast_t = 3.5


func _build_ko() -> void:
	ko = ColorRect.new()
	(ko as ColorRect).color = Color(0, 0, 0, 0.8)
	ko.set_anchors_preset(Control.PRESET_FULL_RECT)
	ko.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(ko)
	var cc := CenterContainer.new()
	cc.set_anchors_preset(Control.PRESET_FULL_RECT)
	ko.add_child(cc)
	var v := VBoxContainer.new()
	cc.add_child(v)
	var t := _lbl("Ausgeknockt!", 56, Color.WHITE, title_font)
	t.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	v.add_child(t)
	ko_txt = _lbl("", 18, Color("#dddddd"), semi_font)
	ko_txt.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	v.add_child(ko_txt)
	ko.visible = false


func _build_start() -> void:
	start_ov = _overlay()
	var v := _card(start_ov)
	v.add_child(_lbl("Pommesberg", 54, Cfg.ORANGE, title_font))
	var p := _wrap("")
	start_count = p
	v.add_child(p)
	var ctrl := ["Maus: umsehen, WASD: laufen, Leertaste: springen",
		"Linke Maustaste halten: saugen bzw. angreifen",
		"Oranger Kreis an der Packstation: Tank leeren",
		"1–4 oder Mausrad: Waffe wählen, Q: Sauger ↔ Waffe, H: Energydrink",
		"Um 22 Uhr kommt Redo. Kauf dir rechtzeitig Waffen!",
		"Tab: Maus frei für den Shop, Esc: Pause & Einstellungen"]
	for c in ctrl: v.add_child(_wrap("•  " + c, 14, Cfg.MUTED))
	var b := _solid_button("Los geht's")
	b.pressed.connect(func(): start_pressed.emit())
	v.add_child(b)


func set_start_count(total: float) -> void:
	start_count.text = "Im BensoXXL ist über Nacht die Fritteuse durchgedreht. Jetzt liegt ein Berg aus %s Pommes mitten im Gastraum. Saug alles weg, pack es in Tüten und verkauf es." % Cfg.fmt_n(total)


func _build_done() -> void:
	done_ov = _overlay()
	var v := _card(done_ov)
	v.add_child(_lbl("Berg geschafft!", 50, Cfg.ORANGE, title_font))
	done_grid = GridContainer.new()
	done_grid.columns = 2
	done_grid.add_theme_constant_override("h_separation", 18)
	v.add_child(done_grid)
	v.add_child(_wrap("Der nächste Berg ist doppelt so groß. Geld und Upgrades starten neu, aber jede Tüte bringt dauerhaft 50 % mehr."))
	var b := _solid_button("Nächster Berg")
	b.pressed.connect(func(): next_berg_pressed.emit())
	v.add_child(b)
	done_ov.visible = false


func show_done(rows: Array) -> void:
	for c in done_grid.get_children(): c.queue_free()
	for r in rows:
		var a := _lbl(r[0], 16)
		a.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		done_grid.add_child(a)
		var b := _lbl(r[1], 16, Cfg.INK, bold_font)
		b.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
		done_grid.add_child(b)
	done_ov.visible = true


func _build_pause() -> void:
	pause_ov = _overlay()
	var v := _card(pause_ov, 460)
	v.add_child(_lbl("Pause", 46, Cfg.ORANGE, title_font))
	var b := _solid_button("Weiterspielen")
	b.pressed.connect(func(): resume_pressed.emit())
	v.add_child(b)
	v.add_child(_lbl("Einstellungen", 20, Cfg.INK, title_font))
	v.add_child(_lbl("Maus-Empfindlichkeit", 14, Cfg.MUTED))
	sens_slider = HSlider.new()
	sens_slider.min_value = 0.2
	sens_slider.max_value = 3.0
	sens_slider.step = 0.05
	sens_slider.value = 1.0
	sens_slider.value_changed.connect(func(_v): settings_changed.emit())
	v.add_child(sens_slider)
	v.add_child(_lbl("Lautstärke", 14, Cfg.MUTED))
	vol_slider = HSlider.new()
	vol_slider.min_value = 0.0
	vol_slider.max_value = 1.0
	vol_slider.step = 0.05
	vol_slider.value = 0.8
	vol_slider.value_changed.connect(func(_v): settings_changed.emit())
	v.add_child(vol_slider)
	full_check = CheckBox.new()
	full_check.text = "Vollbild (F11)"
	full_check.add_theme_color_override("font_color", Cfg.INK)
	full_check.add_theme_color_override("font_hover_color", Cfg.ORANGE)
	full_check.add_theme_color_override("font_pressed_color", Cfg.INK)
	full_check.toggled.connect(func(_on): settings_changed.emit())
	v.add_child(full_check)
	reset_btn = _ghost_button("Spielstand zurücksetzen")
	reset_btn.pressed.connect(_on_reset)
	v.add_child(reset_btn)
	var q := _ghost_button("Spiel beenden")
	q.pressed.connect(func(): quit_pressed.emit())
	v.add_child(q)
	pause_ov.visible = false


func _on_reset() -> void:
	if _reset_armed <= 0.0:
		_reset_armed = 3.0
		reset_btn.text = "Wirklich alles löschen? Nochmal klicken"
		return
	_reset_armed = 0.0
	reset_btn.text = "Spielstand zurücksetzen"
	reset_confirmed.emit()


func _process(dt: float) -> void:
	if toast_t > 0.0:
		toast_t -= dt
		if toast_t <= 0.0: toast_panel.visible = false
	if _reset_armed > 0.0:
		_reset_armed -= dt
		if _reset_armed <= 0.0: reset_btn.text = "Spielstand zurücksetzen"


func set_fx(hurt: float, night: float) -> void:
	(fx.material as ShaderMaterial).set_shader_parameter("hurt", hurt)
	(fx.material as ShaderMaterial).set_shader_parameter("night", night)


# ---------- Effekte ----------
func _build_fx() -> void:
	fx_layer = CanvasLayer.new()
	fx_layer.layer = 5
	add_child(fx_layer)
	bars_top = ColorRect.new()
	bars_top.color = Color.BLACK
	bars_top.set_anchors_preset(Control.PRESET_TOP_WIDE)
	bars_top.offset_bottom = 0
	bars_top.mouse_filter = Control.MOUSE_FILTER_IGNORE
	fx_layer.add_child(bars_top)
	bars_bot = ColorRect.new()
	bars_bot.color = Color.BLACK
	bars_bot.set_anchors_preset(Control.PRESET_BOTTOM_WIDE)
	bars_bot.offset_top = 0
	bars_bot.mouse_filter = Control.MOUSE_FILTER_IGNORE
	fx_layer.add_child(bars_bot)
	flash_rect = ColorRect.new()
	flash_rect.set_anchors_preset(Control.PRESET_FULL_RECT)
	flash_rect.color = Color(1, 1, 1, 0)
	flash_rect.mouse_filter = Control.MOUSE_FILTER_IGNORE
	fx_layer.add_child(flash_rect)
	var anchor := Control.new()
	anchor.set_anchors_preset(Control.PRESET_CENTER)
	anchor.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(anchor)
	combo_lbl = _lbl("", 34, Cfg.ORANGE, title_font)
	combo_lbl.add_theme_constant_override("outline_size", 10)
	combo_lbl.add_theme_color_override("font_outline_color", Color(0.1, 0.05, 0.02, 0.85))
	combo_lbl.position = Vector2(48, 18)
	combo_lbl.visible = false
	anchor.add_child(combo_lbl)


## Großer, animierter Text in der Bildmitte.
func slam(text: String, col := Cfg.ORANGE, size := 120, hold := 1.0, y := 0.0, sub := "") -> void:
	var anchor := Control.new()
	anchor.set_anchors_preset(Control.PRESET_CENTER)
	anchor.mouse_filter = Control.MOUSE_FILTER_IGNORE
	fx_layer.add_child(anchor)
	fx_layer.move_child(anchor, fx_layer.get_child_count() - 2)
	var v := VBoxContainer.new()
	v.alignment = BoxContainer.ALIGNMENT_CENTER
	v.mouse_filter = Control.MOUSE_FILTER_IGNORE
	v.add_theme_constant_override("separation", -8)
	anchor.add_child(v)
	var l := _lbl(text, size, col, title_font)
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	l.add_theme_constant_override("outline_size", int(size * 0.16))
	l.add_theme_color_override("font_outline_color", Color(0.09, 0.04, 0.02))
	l.add_theme_constant_override("shadow_offset_y", int(size * 0.07))
	l.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.45))
	v.add_child(l)
	if sub != "":
		var s2 := _lbl(sub, int(size * 0.36), Color.WHITE, title_font)
		s2.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
		s2.add_theme_constant_override("outline_size", int(size * 0.08))
		s2.add_theme_color_override("font_outline_color", Color(0.09, 0.04, 0.02))
		v.add_child(s2)
	v.reset_size()
	v.position = Vector2(-v.size.x / 2, -v.size.y / 2 + y)
	v.pivot_offset = v.size / 2
	v.scale = Vector2(2.6, 2.6)
	v.rotation = deg_to_rad(randf_range(-7, 7))
	v.modulate.a = 0.0
	var tw := v.create_tween()
	tw.set_parallel(true)
	tw.tween_property(v, "scale", Vector2.ONE, 0.22).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	tw.tween_property(v, "modulate:a", 1.0, 0.08)
	tw.tween_property(v, "rotation", deg_to_rad(randf_range(-3, 3)), 0.22)
	tw.chain().tween_property(v, "scale", Vector2(1.06, 1.06), hold).set_trans(Tween.TRANS_SINE)
	tw.chain().tween_property(v, "modulate:a", 0.0, 0.25)
	tw.parallel().tween_property(v, "scale", Vector2(1.4, 1.4), 0.25)
	tw.chain().tween_callback(anchor.queue_free)


func clear_slams() -> void:
	for c in fx_layer.get_children():
		if c != bars_top and c != bars_bot and c != flash_rect: c.queue_free()


func flash(col := Color.WHITE, dur := 0.35, peak := 0.9) -> void:
	flash_rect.color = Color(col.r, col.g, col.b, peak)
	var tw := flash_rect.create_tween()
	tw.tween_property(flash_rect, "color:a", 0.0, dur)


func set_bars(h: float, dur := 0.4) -> void:
	var tw := create_tween().set_parallel(true)
	tw.tween_property(bars_top, "offset_bottom", h, dur).set_trans(Tween.TRANS_CUBIC)
	tw.tween_property(bars_bot, "offset_top", -h, dur).set_trans(Tween.TRANS_CUBIC)


func punch_money() -> void:
	money.pivot_offset = Vector2(0, money.size.y / 2)
	var tw := money.create_tween()
	money.scale = Vector2(1.18, 1.18)
	money.add_theme_color_override("font_color", Color("#1f8a5b"))
	tw.tween_property(money, "scale", Vector2.ONE, 0.25).set_trans(Tween.TRANS_BACK)
	tw.tween_callback(func(): money.add_theme_color_override("font_color", Cfg.INK))


func set_combo(lvl: int, mult: float) -> void:
	if lvl <= 0:
		if combo_lbl.visible:
			var tw := combo_lbl.create_tween()
			tw.tween_property(combo_lbl, "modulate:a", 0.0, 0.25)
			tw.tween_callback(func(): combo_lbl.visible = false)
		combo_shown = 0
		return
	combo_lbl.visible = true
	combo_lbl.modulate.a = 1.0
	combo_lbl.text = "COMBO ×%s" % Cfg.fmt_d(mult, 1)
	var cols := [Cfg.GOLD, Cfg.ORANGE, Color("#ff5a2a"), Color("#ff2f5a"), Color("#c23bff")]
	combo_lbl.add_theme_color_override("font_color", cols[clampi(lvl - 1, 0, 4)])
	combo_lbl.add_theme_font_size_override("font_size", 30 + lvl * 5)
	if lvl != combo_shown:
		combo_shown = lvl
		combo_lbl.reset_size()
		combo_lbl.pivot_offset = combo_lbl.size / 2
		combo_lbl.scale = Vector2(1.8, 1.8)
		combo_lbl.create_tween().tween_property(combo_lbl, "scale", Vector2.ONE, 0.25).set_trans(Tween.TRANS_BACK)


## Für Trailer: Spiel-Oberfläche aus-/einblenden
func show_game_ui(on: bool) -> void:
	for c in get_children():
		if c is CanvasItem and c != fx: (c as CanvasItem).visible = on and c not in [start_ov, done_ov, pause_ov, ko] and not (c == shop)
