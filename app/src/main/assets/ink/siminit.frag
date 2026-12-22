// State: r height, g speed, b damping (0 = land), a curvature. Built once from the shoreline mask.
in vec2 vUv; out vec4 o;
uniform sampler2D uMask;
void main() {
    vec2 p = toScreen(W0 + vUv * WS);
    vec3 m = texture(uMask, clamp((p - vec2(0.0, 1960.0)) / vec2(1440.0, 1128.0), 0.001, 0.999)).rgb;
    bool wet = m.g > 0.505 && m.r < 0.5;
    vec2 e = min(vUv, 1.0 - vUv);                        // the lake goes on past the picture: waves leave there
    float sponge = max(1.0 - smoothstep(0.0, 0.07, min(e.x, e.y)), 1.0 - smoothstep(0.0, 240.0, min(p.x + 260.0, 3360.0 - p.y)));
    o = vec4(0.0, 0.0, wet ? 1.0 + sponge * 26.0 : 0.0, 0.0);
}
