shader_type spatial;
render_mode unshaded, cull_back;
// Blick aus dem Fenster: Himmel, Häuser, Straße. Nachts dunkel mit erleuchteten Fenstern.

uniform float seed = 0.0;
uniform float width = 5.0;
uniform float night : hint_range(0.0, 1.0) = 0.0;

float h11(float p) { p = fract(p * 0.1031); p *= p + 33.33; p *= p + p; return fract(p); }
vec3 lin(vec3 c) { return pow(c, vec3(2.2)); }

void fragment() {
	vec2 uv = UV;
	float x = uv.x * width * 0.9 + seed * 40.0;
	vec3 day_sky = mix(vec3(0.56, 0.77, 0.93), vec3(0.9, 0.95, 0.96), clamp(uv.y / 0.6, 0.0, 1.0));
	vec3 night_sky = mix(vec3(0.02, 0.03, 0.09), vec3(0.12, 0.1, 0.2), clamp(uv.y / 0.6, 0.0, 1.0));
	vec3 col = mix(day_sky, night_sky, night);
	float b = floor(x);
	float bh = 0.27 + 0.32 * h11(b + 3.0);
	float top = 0.72 - bh;
	if (uv.y > top && uv.y < 0.72) {
		float pick = h11(b * 7.1);
		vec3 bc = vec3(0.82, 0.78, 0.72);
		if (pick < 0.2) bc = vec3(0.73, 0.64, 0.55);
		else if (pick < 0.4) bc = vec3(0.6, 0.64, 0.66);
		else if (pick < 0.6) bc = vec3(0.78, 0.73, 0.65);
		else if (pick < 0.8) bc = vec3(0.55, 0.5, 0.45);
		bc *= 1.0 - 0.82 * night;
		vec2 w = vec2(fract(x) * 6.0, (uv.y - top) * 40.0);
		vec2 wf = fract(w);
		bool win = wf.x > 0.25 && wf.x < 0.75 && wf.y > 0.2 && wf.y < 0.8 && fract(x) > 0.08 && fract(x) < 0.92 && uv.y < 0.69;
		if (win) {
			float lit = step(0.55, h11(floor(w.x) * 13.0 + floor(w.y) * 7.0 + b));
			vec3 wd = vec3(0.24, 0.31, 0.39);
			vec3 wn = mix(vec3(0.05, 0.05, 0.08), vec3(1.0, 0.82, 0.45), lit);
			bc = mix(wd, wn, night);
		}
		col = bc;
	}
	if (uv.y >= 0.72) col = vec3(0.74, 0.72, 0.68) * (1.0 - 0.8 * night);
	if (uv.y >= 0.78) {
		col = vec3(0.33, 0.33, 0.35) * (1.0 - 0.75 * night);
		if (uv.y > 0.875 && uv.y < 0.885 && fract(x * 2.0) < 0.55) col = vec3(0.91, 0.89, 0.78) * (1.0 - 0.6 * night);
	}
	ALBEDO = lin(col);
}
