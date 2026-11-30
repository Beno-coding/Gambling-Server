shader_type spatial;
// Pommesberg: Höhenfeld aus Textur, prozedurale Pommes-Oberfläche.

uniform sampler2D hmap : filter_nearest, repeat_disable;
uniform float cell = 0.267857;
uniform float grid = 112.0;
uniform float fry_scale = 0.065;

varying vec3 wpos;

float hgt(ivec2 p) {
	p = clamp(p, ivec2(0), ivec2(int(grid)));
	float h = texelFetch(hmap, p, 0).r;
	return h > 0.0 ? h : -0.08;
}

void vertex() {
	ivec2 p = ivec2(round(UV * grid));
	VERTEX.y = hgt(p);
	float hl = hgt(p - ivec2(1, 0));
	float hr = hgt(p + ivec2(1, 0));
	float hd = hgt(p - ivec2(0, 1));
	float hu = hgt(p + ivec2(0, 1));
	NORMAL = normalize(vec3(hl - hr, 2.0 * cell, hd - hu));
	wpos = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz;
}

float h12(vec2 p) {
	vec3 p3 = fract(vec3(p.xyx) * 0.1031);
	p3 += dot(p3, p3.yzx + 33.33);
	return fract((p3.x + p3.y) * p3.z);
}
vec2 h22(vec2 p) {
	vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
	p3 += dot(p3, p3.yzx + 33.33);
	return fract((p3.xx + p3.yz) * p3.zy);
}
vec3 lin(vec3 c) { return pow(c, vec3(2.2)); }

void fragment() {
	// Projektion je nach Hangneigung wählen, damit Pommes am Hang nicht verzerren
	vec3 n = abs(normalize((INV_VIEW_MATRIX * vec4(NORMAL, 0.0)).xyz));
	vec2 uv = n.y > 0.7 ? wpos.xz : (n.x > n.z ? wpos.zy : wpos.xy);
	uv /= fry_scale;
	vec2 cid = floor(uv);
	float best = -1.0;
	vec3 col = lin(vec3(0.42, 0.26, 0.07));
	float ao = 0.55;
	for (int y = -2; y <= 2; y++) {
		for (int x = -2; x <= 2; x++) {
			for (int l = 0; l < 2; l++) {
				vec2 c = cid + vec2(float(x), float(y));
				float fl = float(l);
				vec2 ctr = c + h22(c + fl * 17.3);
				float a = h12(c * 1.7 + fl * 3.1) * 3.14159;
				vec2 d = uv - ctr;
				vec2 q = vec2(cos(a) * d.x + sin(a) * d.y, -sin(a) * d.x + cos(a) * d.y);
				float hl = 1.0 + 0.9 * h12(c + 5.0 + fl);
				float hw = 0.2 + 0.05 * h12(c + 9.0 + fl);
				if (abs(q.x) < hl && abs(q.y) < hw) {
					float z = h12(c * 3.3 + fl * 7.7);
					if (z > best) {
						best = z;
						float pick = h12(c * 2.1 + fl);
						vec3 base = vec3(0.85, 0.584, 0.165);
						if (pick < 0.2) base = vec3(0.965, 0.765, 0.263);
						else if (pick < 0.4) base = vec3(0.933, 0.71, 0.227);
						else if (pick < 0.6) base = vec3(0.973, 0.824, 0.4);
						else if (pick < 0.75) base = vec3(0.878, 0.647, 0.18);
						else if (pick < 0.9) base = vec3(0.949, 0.753, 0.29);
						float sy = q.y / hw;
						float sx = abs(q.x) / hl;
						base *= 1.0 + 0.22 * smoothstep(0.2, -0.9, sy);    // Glanzkante
						base *= 1.0 - 0.28 * smoothstep(0.82, 1.0, sx);    // dunkle Enden
						base *= 1.0 - 0.25 * smoothstep(0.55, 1.0, abs(sy));
						col = lin(base);
						ao = 0.7 + 0.3 * z;
					}
				}
			}
		}
	}
	// gegen Flimmern in der Ferne: Muster zur Durchschnittsfarbe ausblenden
	float fw = length(fwidth(uv));
	vec3 avg = lin(vec3(0.95, 0.76, 0.3)) * 0.78;
	ALBEDO = mix(col * ao, avg, smoothstep(0.7, 1.8, fw));
	ROUGHNESS = 0.58;
	SPECULAR = 0.45;
}
