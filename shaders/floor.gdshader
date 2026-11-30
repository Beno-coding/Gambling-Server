shader_type spatial;
// Terrazzo-Fliesen 2,4 m mit Fugen und Sprenkeln

uniform float tile = 2.4;
varying vec3 wpos;

void vertex() { wpos = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz; }

float h12(vec2 p) {
	vec3 p3 = fract(vec3(p.xyx) * 0.1031);
	p3 += dot(p3, p3.yzx + 33.33);
	return fract((p3.x + p3.y) * p3.z);
}
vec3 lin(vec3 c) { return pow(c, vec3(2.2)); }

void fragment() {
	vec2 p = wpos.xz / tile;
	vec2 id = floor(p);
	vec2 f = fract(p);
	float v = (h12(id) - 0.5) * 0.07;
	vec3 col = vec3(0.56, 0.53, 0.48) + v;
	// Sprenkel
	vec2 sp = wpos.xz * 38.0;
	vec2 sid = floor(sp);
	float r = h12(sid);
	vec2 sc = fract(sp) - 0.5;
	if (r > 0.86 && dot(sc, sc) < 0.05) col = mix(col, vec3(0.86, 0.82, 0.75), 0.3);
	else if (r < 0.1 && dot(sc, sc) < 0.05) col = mix(col, vec3(0.3, 0.26, 0.22), 0.3);
	// Fugen
	float e = min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y));
	float g = smoothstep(0.004, 0.008, e);
	col = mix(vec3(0.42, 0.39, 0.35), col, g);
	ALBEDO = lin(col);
	ROUGHNESS = mix(0.6, 0.28, g);
	SPECULAR = 0.5;
}
