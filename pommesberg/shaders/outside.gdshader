shader_type spatial;
render_mode unshaded, cull_back;
// Blick aus dem Fenster: echtes Straßen-Panorama (Poly Haven), abhängig von der Blickrichtung -> echte Parallaxe.

uniform sampler2D day_tex : source_color, filter_linear_mipmap, repeat_enable;
uniform sampler2D night_tex : source_color, filter_linear_mipmap, repeat_enable;
uniform float night : hint_range(0.0, 1.0) = 0.0;
uniform float yaw_off = 0.0;
uniform float bright = 1.35;
// Ungenutzt, nur für Kompatibilität mit world.gd
uniform float seed = 0.0;
uniform float width = 5.0;

varying vec3 wpos;

void vertex() { wpos = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz; }

void fragment() {
	vec3 d = normalize(wpos - CAMERA_POSITION_WORLD);
	d.y = d.y * 0.85 - 0.04;   // Horizont etwas anheben, damit man die Straße sieht
	d = normalize(d);
	float u = atan(d.x, -d.z) / 6.2831853 + 0.5 + yaw_off;
	float v = acos(clamp(d.y, -1.0, 1.0)) / 3.14159265;
	vec2 uv = vec2(u, v);
	vec3 a = texture(day_tex, uv).rgb * bright;
	vec3 b = texture(night_tex, uv).rgb * 1.2;
	ALBEDO = mix(a, b, night);
}
