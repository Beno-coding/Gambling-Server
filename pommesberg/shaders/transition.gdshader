shader_type canvas_item;
// Übergang: das alte Bild (eingefroren) verschwindet über dem neuen, live laufenden Bild.
// mode: 0 Whip links, 1 Whip rechts, 2 Zoom-Punch, 3 Streifen-Wischer, 4 Glitch, 5 Kreisblende

uniform sampler2D old_tex : filter_linear, repeat_disable;
uniform float p : hint_range(0.0, 1.0) = 0.0;
uniform int mode = 0;
uniform float aspect = 1.777;
uniform vec4 c1 : source_color = vec4(1.0, 0.478, 0.102, 1.0);
uniform vec4 c2 : source_color = vec4(0.114, 0.353, 0.302, 1.0);
uniform vec4 c3 : source_color = vec4(0.965, 0.765, 0.263, 1.0);

float h(float x) { return fract(sin(x * 91.7) * 43758.5); }

vec4 blur_dir(vec2 uv, vec2 d) {
	vec4 c = vec4(0.0);
	for (int i = 0; i < 12; i++) {
		float k = float(i) / 11.0 - 0.5;
		c += texture(old_tex, uv + d * k);
	}
	return c / 12.0;
}

void fragment() {
	vec2 uv = UV;
	vec4 col = vec4(0.0);
	float e = p * p * (3.0 - 2.0 * p);
	if (mode == 0 || mode == 1) {
		float s = mode == 0 ? -1.0 : 1.0;
		float off = s * pow(p, 1.6) * 1.3;
		vec2 u = uv - vec2(off, 0.0);
		col = blur_dir(u, vec2(s * 0.35 * sin(p * 3.14159), 0.0));
		if (u.x < 0.0 || u.x > 1.0) col.a = 0.0;
		col.a *= 1.0 - smoothstep(0.55, 1.0, p);
	} else if (mode == 2) {
		float z = 1.0 + e * 2.2;
		vec2 u = (uv - 0.5) / z + 0.5;
		vec4 c = vec4(0.0);
		for (int i = 0; i < 12; i++) {
			float k = float(i) / 11.0;
			c += texture(old_tex, (u - 0.5) * (1.0 - k * 0.25 * e) + 0.5);
		}
		col = c / 12.0;
		col.a = 1.0 - smoothstep(0.15, 0.85, p);
	} else if (mode == 3) {
		float d = uv.x + (1.0 - uv.y) * 0.55;
		float edge = p * 2.3 - 0.35;
		float w = 0.35;
		if (d < edge - w) {
			col = vec4(0.0);
		} else if (d < edge) {
			float s = fract((d - edge) * 9.0);
			col = s < 0.33 ? c1 : (s < 0.66 ? c3 : c2);
		} else {
			col = texture(old_tex, uv);
		}
	} else if (mode == 4) {
		float rows = 24.0;
		float r = floor(uv.y * rows);
		float t = floor(p * 14.0);
		float sh = (h(r + t * 7.0) - 0.5) * 0.25 * sin(p * 3.14159) * step(0.5, h(r * 3.0 + t));
		vec2 u = uv + vec2(sh, 0.0);
		float ca = 0.02 * sin(p * 3.14159);
		col = vec4(texture(old_tex, u + vec2(ca, 0.0)).r, texture(old_tex, u).g, texture(old_tex, u - vec2(ca, 0.0)).b, 1.0);
		float blocky = step(p, h(r + t * 3.1) * 0.8 + 0.1);
		col.a = blocky * (1.0 - smoothstep(0.7, 1.0, p));
	} else {
		vec2 q = (uv - 0.5) * vec2(aspect, 1.0);
		float rad = e * 1.25 * max(aspect, 1.0);
		float dd = length(q);
		if (dd < rad) col = vec4(0.0);
		else if (dd < rad + 0.04) col = c1;
		else if (dd < rad + 0.07) col = c3;
		else col = texture(old_tex, uv);
	}
	COLOR = col;
}
