shader_type canvas_item;
// Trailer-Nachbearbeitung auf dem fertigen Bild: Zoom-/Richtungsunschärfe, Farbversatz, Zoom-Puls.

uniform sampler2D screen_tex : hint_screen_texture, filter_linear_mipmap, repeat_disable;
uniform float zoom = 1.0;          // > 1 = reinzoomen (Beat-Puls)
uniform float zoom_blur = 0.0;     // radiale Unschärfe
uniform vec2 dir_blur = vec2(0.0); // Richtungsunschärfe (Whip-Pan), in Bildbreiten
uniform float chroma = 0.0;        // Farbversatz

vec3 tap(vec2 u) {
	vec2 c = (u - 0.5) * chroma;
	return vec3(texture(screen_tex, u + c).r, texture(screen_tex, u).g, texture(screen_tex, u - c).b);
}

void fragment() {
	vec2 uv = (SCREEN_UV - 0.5) / zoom + 0.5;
	float amt = length(dir_blur) + zoom_blur;
	vec3 col;
	if (amt < 0.0005) {
		col = tap(uv);
	} else {
		col = vec3(0.0);
		for (int i = 0; i < 14; i++) {
			float k = float(i) / 13.0 - 0.5;
			col += tap(uv + dir_blur * k - (uv - 0.5) * zoom_blur * (k + 0.5));
		}
		col /= 14.0;
	}
	COLOR = vec4(col, 1.0);
}
