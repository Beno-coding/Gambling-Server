shader_type spatial;
render_mode unshaded, blend_mix, depth_draw_never, cull_disabled, shadows_disabled;
// Bodenmarkierung: gefüllter Kreis + Ring (Packstation-Zone, Ziel-Marker, Spritzer)

uniform vec4 color : source_color = vec4(1.0, 0.478, 0.102, 1.0);
uniform float inner = 0.88;
uniform float ring_alpha = 0.9;
uniform float fill_alpha = 0.18;

void fragment() {
	float r = length(UV - 0.5) * 2.0;
	float a = 0.0;
	if (r < inner) a = fill_alpha;
	else if (r < 1.0) a = ring_alpha;
	a *= 1.0 - smoothstep(0.97, 1.0, r);
	ALBEDO = color.rgb;
	ALPHA = a * color.a;
}
