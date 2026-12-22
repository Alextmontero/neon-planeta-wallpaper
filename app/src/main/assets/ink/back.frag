// The painting: grass and shrubs bend with the wind, mist drifts between the hills.
in vec2 vP; out vec4 o;
uniform sampler2D uPlate, uLife;
uniform float uT, uWind;
void main() {
    vec2 uv = vP / vec2(1440.0, 3088.0);
    vec3 life = texture(uLife, uv).rgb;
    vec2 d = vec2(0.0);
    if (life.r > 0.004) {
        float g = gust(vP.x, uT), own = noise(vec2(vP.x * 0.021, 3.0)) * 6.28;
        float b = (g - 0.42) * 26.0 + 3.4 * sin(uT * 1.7 + own + vP.y * 0.004) * (0.4 + g) + 1.3 * sin(uT * 4.3 + own * 2.0 + vP.y * 0.013) * g;
        b *= life.r * uWind;
        d = vec2(b, -0.10 * abs(b) * life.r);
    }
    vec3 c = texture(uPlate, uv - d / vec2(1440.0, 3088.0)).rgb;
    if (life.g > 0.004) {
        vec2 q = vec2(vP.x * 0.0016 - uT * 0.016, vP.y * 0.0052);
        float m = fbm(q + vec2(fbm(q * 1.7 + vec2(uT * 0.011, 4.0)) * 0.9, uT * 0.004));
        m = smoothstep(0.40, 0.74, m) * life.g * uWind;
        c = mix(c, vec3(0.918, 0.872, 0.808), m * 0.62);
    }
    o = vec4(c, 1.0);
}
