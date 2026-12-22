// The cane (straightened texture, turned by the vertex shader). While it pours, water shows inside the mouth.
in vec2 vUv; out vec4 o;
uniform sampler2D uTex;
uniform float uT, uFill, uTiltRad;       // water in the mouth 0..1; how far it leans from level texture space
void main() {
    vec4 c = texture(uTex, vUv);
    vec3 k = c.rgb;
    vec2 q = (vUv * vec2(1500.0, 340.0) - vec2(103.0, 192.0)) / vec2(79.0, 90.0);
    float in1 = 1.0 - smoothstep(0.93, 1.0, length(q));
    if (uFill > 0.003 && in1 > 0.0) {
        float cs = cos(uTiltRad), sn = sin(uTiltRad);
        float down = q.x * sn + q.y * cs, side = q.x * cs - q.y * sn;     // gravity, in the mouth's own frame
        float level = 1.0 - 1.15 * uFill + 0.05 * sin(side * 5.0 + uT * 11.0) + 0.03 * sin(side * 11.0 - uT * 17.0);
        float w = smoothstep(level - 0.03, level + 0.03, down) * in1;
        float st = noise(vec2(side * 7.0, down * 2.0 - uT * 5.0));
        vec3 wc = mix(vec3(0.36, 0.32, 0.28), vec3(0.93, 0.90, 0.84), smoothstep(0.35, 0.75, st));
        wc = mix(wc, vec3(0.97, 0.95, 0.90), smoothstep(0.05, 0.0, abs(down - level - 0.03)));
        k = mix(k, wc, w * 0.92);
    }
    o = vec4(k * c.a, c.a);
}
