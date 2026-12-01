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
	TANGENT = normalize(vec3(2.0 * cell, hr - hl, 0.0));
	BINORMAL = normalize(vec3(0.0, hu - hd, 2.0 * cell));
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
	uv /= fry_scale * 1.8;
	float fw = length(fwidth(uv));
	vec3 avg = lin(vec3(0.9, 0.66, 0.22)) * 0.74;
	float far = smoothstep(0.45, 1.0, fw);
	vec3 col = lin(vec3(0.42, 0.26, 0.07));
	float ao = 0.55;
	vec2 nrm = vec2(0.0);
	float gap = 1.0;
	if (far < 0.999) {
		vec2 cid = floor(uv);
		float best = -1.0;
		// 3×3 Zellen × 3 Lagen; jede Pommes ist kürzer als eine Zelle
		for (int y = -1; y <= 1; y++) {
			for (int x = -1; x <= 1; x++) {
				vec2 c = cid + vec2(float(x), float(y));
				for (int l = 0; l < 3; l++) {
					float fl = float(l);
					vec2 ctr = c + h22(c + fl * 17.3);
					float a = h12(c * 1.7 + fl * 3.1) * 3.14159;
					float ca = cos(a);
					float sa = sin(a);
					vec2 d = uv - ctr;
					vec2 q = vec2(ca * d.x + sa * d.y, -sa * d.x + ca * d.y);
					float hl = 0.55 + 0.4 * h12(c + 5.0 + fl);
					float hw = 0.11 + 0.03 * h12(c + 9.0 + fl);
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
							// Pommes sind rund: Normal kippt quer zur Pommes, Enden kippen nach außen
							vec2 across = vec2(-sa, ca);
							vec2 along = vec2(ca, sa);
							nrm = across * sy * 0.85 + along * sign(q.x) * smoothstep(0.75, 1.0, sx) * 0.6;
							gap = 0.0;
						}
					}
				}
			}
		}
	}
	// gegen Flimmern in der Ferne: Muster zur Durchschnittsfarbe ausblenden
	ALBEDO = mix(col * ao, avg, far);
	// Lücken zwischen den Pommes etwas zurückgesetzt
	nrm *= 1.0 - far;
	NORMAL_MAP = vec3(nrm * 0.5 + 0.5, 1.0);
	NORMAL_MAP_DEPTH = 1.2;
	AO = mix(mix(0.35, 1.0, 1.0 - gap * (1.0 - far)), 1.0, far);
	AO_LIGHT_AFFECT = 0.6;
	ROUGHNESS = 0.5;
	SPECULAR = 0.4;
}
