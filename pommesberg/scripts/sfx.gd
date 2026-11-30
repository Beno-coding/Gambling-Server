class_name Sfx
extends Node
## Synthetische Soundeffekte (wie in der Web-Version), beim Start als WAV vorberechnet.
## Später einfach durch echte Sounds in res://sounds ersetzen.

const RATE := 22050
var volume := 0.8
var muted := false
var _streams := {}
var _pool: Array[AudioStreamPlayer] = []
var _next := 0
var _last := {}
var _hum: AudioStreamPlayer
var _hum_vol := 0.0
var _hum_target := 0.0
var _hum_pitch := 1.0
var music: AudioStreamPlayer


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	for i in 16:
		var p := AudioStreamPlayer.new()
		add_child(p)
		_pool.append(p)
	# [f1, f2, dauer, welle, lautstärke, verzögerung]
	_streams.tick = [_render([[1150, 1100, 0.04, "sine", 0.035, 0.0]]), _render([[850, 1100, 0.04, "sine", 0.035, 0.0]]), _render([[950, 1100, 0.04, "sine", 0.035, 0.0]])]
	_streams.bag = [_render([[520, 330, 0.07, "triangle", 0.05, 0.0]])]
	_streams.cash = [_render([[1320, 1320, 0.06, "triangle", 0.05, 0.0], [1760, 1760, 0.1, "triangle", 0.05, 0.06]])]
	_streams.buy = [_render([[660, 990, 0.1, "sine", 0.09, 0.0], [990, 1320, 0.12, "sine", 0.09, 0.09]])]
	_streams.full = [_render([[220, 200, 0.15, "square", 0.04, 0.0], [220, 200, 0.15, "square", 0.04, 0.2]])]
	_streams.fanfare = [_render([[523, 523, 0.22, "triangle", 0.08, 0.0], [659, 659, 0.22, "triangle", 0.08, 0.12], [784, 784, 0.22, "triangle", 0.08, 0.24], [1046, 1046, 0.3, "triangle", 0.08, 0.36]])]
	_streams.punch = [_render([[180, 60, 0.12, "square", 0.07, 0.0], [90, 40, 0.15, "sine", 0.12, 0.0]])]
	_streams.swing = [_render([[900, 250, 0.12, "sine", 0.04, 0.0]])]
	_streams.squirt = [_render([[300, 120, 0.08, "saw", 0.04, 0.0]])]
	_streams.mg = [_render([[260, 120, 0.04, "square", 0.035, 0.0]])]
	_streams.hurt = [_render([[320, 140, 0.22, "saw", 0.07, 0.0]])]
	_streams.drink = [_render([[400, 900, 0.25, "sine", 0.07, 0.0]])]
	var al := []
	for i in 6: al.append([620 if i % 2 else 880, 620 if i % 2 else 880, 0.16, "square", 0.05, i * 0.18])
	_streams.alarm = [_render(al)]
	var la := []
	var lf := [260, 230, 250, 215, 235, 195]
	for i in 6: la.append([lf[i], lf[i] * 0.85, 0.12, "saw", 0.06, 0.1 + i * 0.14])
	_streams.laugh = [_render(la)]
	_streams.click = [_render([[700, 500, 0.03, "sine", 0.05, 0.0]])]

	for n in ["kaching", "coin", "whoosh", "slam", "door", "pop", "hit", "splat", "boom"]:
		var st = load("res://sounds/%s.wav" % n)
		if st: _streams[n] = [st]

	_hum = AudioStreamPlayer.new()
	var vac = load("res://sounds/vacuum.wav")
	if vac is AudioStreamWAV:
		vac = vac.duplicate()
		vac.loop_mode = AudioStreamWAV.LOOP_FORWARD
		vac.loop_begin = 0
		vac.loop_end = int(vac.get_length() * vac.mix_rate)
		_hum.stream = vac
	else:
		_hum.stream = _render_hum()
	_hum.volume_db = -80
	add_child(_hum)
	_hum.play()


# ---------- Musik ----------
var music_volume := 0.55
var _music := {}
var _music_vol := {}
var _music_target := ""


func _setup_music() -> void:
	for n in ["day", "night"]:
		var st = load("res://sounds/music_%s.ogg" % n)
		if st == null: continue
		st = st.duplicate()
		st.loop = true
		var p := AudioStreamPlayer.new()
		p.stream = st
		p.volume_db = -80
		add_child(p)
		_music[n] = p
		_music_vol[n] = 0.0


## "day", "night" oder "" (Stille). Blendet weich über.
func set_music(name: String) -> void:
	if _music.is_empty(): _setup_music()
	_music_target = name
	if _music.has(name) and not _music[name].playing: _music[name].play()


func _process_music(dt: float) -> void:
	for n in _music:
		var target := music_volume if n == _music_target and not muted else 0.0
		_music_vol[n] = move_toward(_music_vol[n], target, dt * 0.6)
		var p: AudioStreamPlayer = _music[n]
		p.volume_db = linear_to_db(maxf(_music_vol[n] * volume, 0.0001))
		if _music_vol[n] <= 0.0 and n != _music_target and p.playing: p.stop()


func play(name: String, min_gap := 0.0) -> void:
	if muted or not _streams.has(name): return
	var now := Time.get_ticks_msec() / 1000.0
	if min_gap > 0.0:
		if now - float(_last.get(name, -10.0)) < min_gap: return
		_last[name] = now
	var arr: Array = _streams[name]
	var p := _pool[_next]
	_next = (_next + 1) % _pool.size()
	p.stream = arr[randi() % arr.size()]
	p.volume_db = linear_to_db(maxf(volume, 0.0001))
	p.play()


## Saugbrummen: an/aus und Tonhöhe je nach Tankfüllung
func set_hum(on: bool, fill: float) -> void:
	_hum_target = 0.75 if on and not muted else 0.0
	_hum_pitch = 0.9 + fill * 0.45


func _process(dt: float) -> void:
	_process_music(dt)
	_hum_vol = move_toward(_hum_vol, _hum_target, dt * 8.0)
	_hum.volume_db = linear_to_db(maxf(_hum_vol * volume, 0.0001))
	_hum.pitch_scale = lerpf(_hum.pitch_scale, _hum_pitch, minf(1.0, dt * 6.0))


func _wave(kind: String, ph: float) -> float:
	var x := fposmod(ph, 1.0)
	match kind:
		"square": return 1.0 if x < 0.5 else -1.0
		"saw": return 2.0 * x - 1.0
		"triangle": return 4.0 * absf(x - 0.5) - 1.0
	return sin(TAU * x)


func _render(tones: Array) -> AudioStreamWAV:
	var total := 0.0
	for t in tones: total = maxf(total, t[2] + t[5] + 0.04)
	var n := int(total * RATE)
	var buf := PackedFloat32Array()
	buf.resize(n)
	for t in tones:
		var f1: float = t[0]
		var f2: float = t[1]
		var dur: float = t[2]
		var kind: String = t[3]
		var vol: float = t[4] * 2.2
		var s0 := int(t[5] * RATE)
		var len := int(dur * RATE)
		var ph := 0.0
		for i in len:
			var k := float(i) / len
			var f := f1 * pow(f2 / f1, k)
			ph += f / RATE
			var g := vol * pow(0.001 / 1.0, k) * minf(1.0, i / 40.0)
			if s0 + i < n: buf[s0 + i] += _wave(kind, ph) * g
	return _to_wav(buf, false)


func _render_hum() -> AudioStreamWAV:
	var n := RATE * 2
	var buf := PackedFloat32Array()
	buf.resize(n)
	var last := 0.0
	var bp_lo := 0.0
	var ph := 0.0
	for i in n:
		last = last * 0.97 + randf_range(-1, 1) * 0.03
		bp_lo += (last * 6.0 - bp_lo) * 0.12
		ph += 95.0 / RATE
		buf[i] = (last * 6.0 - bp_lo * 0.6) * 0.35 + (2.0 * fposmod(ph, 1.0) - 1.0) * 0.05
	# Übergang glätten, damit die Schleife nicht knackt
	for i in 400:
		var a := float(i) / 400.0
		buf[n - 400 + i] = lerpf(buf[n - 400 + i], buf[i], a)
	return _to_wav(buf, true)


func _to_wav(buf: PackedFloat32Array, loop: bool) -> AudioStreamWAV:
	var bytes := PackedByteArray()
	bytes.resize(buf.size() * 2)
	for i in buf.size():
		bytes.encode_s16(i * 2, int(clampf(buf[i], -1.0, 1.0) * 32767.0))
	var w := AudioStreamWAV.new()
	w.format = AudioStreamWAV.FORMAT_16_BITS
	w.mix_rate = RATE
	w.stereo = false
	w.data = bytes
	if loop:
		w.loop_mode = AudioStreamWAV.LOOP_FORWARD
		w.loop_begin = 0
		w.loop_end = buf.size()
	return w
