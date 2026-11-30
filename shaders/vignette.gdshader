shader_type canvas_item;
// Vignette + rotes Schadens-Leuchten + Nachtschleier

uniform float hurt : hint_range(0.0, 1.0) = 0.0;
uniform float night : hint_range(0.0, 1.0) = 0.0;

void fragment() {
	vec2 d = UV - 0.5;
	float r = length(d * vec2(1.0, 0.8)) * 1.6;
	float vig = smoothstep(0.6, 1.25, r) * 0.32;
	vec4 col = vec4(0.0, 0.0, 0.0, vig);
	vec4 nightc = vec4(0.03, 0.06, 0.16, night * 0.22);
	col = mix(col, vec4(nightc.rgb, 1.0), nightc.a);
	col.a = max(col.a, nightc.a);
	float h = smoothstep(0.45, 1.1, r) * hurt * 0.75;
	col = mix(col, vec4(0.78, 0.0, 0.0, 1.0), h);
	col.a = max(col.a, h);
	COLOR = col;
}
