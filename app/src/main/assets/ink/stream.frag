// The falling water: strands that travel with it, the scene bent through it, tearing into drops as it thins.
in vec4 vA; in vec3 vM; out vec4 o;
uniform sampler2D uPlate;
void main() {
    float u = vA.z, age = vA.w, b = vM.x * 9.0, flow = vM.y;
    if (flow < 0.004) discard;
    float wob = (noise(vec2(b * 1.3, 2.0)) - 0.5) * 0.5 * smoothstep(0.02, 0.3, age);
    float x = u + wob * 0.6;
    float body = sqrt(max(0.0, 1.0 - x * x));
    float tear = fbm(vec2(x * 1.6 + 7.0, b * 2.3));
    float thin = (0.10 + 1.25 * smoothstep(0.10, 0.46, age)) * mix(1.25, 0.42, clamp(flow, 0.0, 1.0));
    float a = smoothstep(0.0, 0.16, body - tear * thin * 0.95);
    if (a < 0.01) discard;
    float st = noise(vec2(x * 3.6 + 3.0, b * 1.5)), fine = noise(vec2(x * 9.0, b * 2.6 + 5.0));
    vec2 uv = (vA.xy + vec2(x * 30.0 + (st - 0.5) * 26.0, 14.0)) / vec2(1440.0, 3088.0);
    vec3 c = mix(texture(uPlate, uv).rgb, vec3(0.90, 0.865, 0.80), 0.42);
    c = mix(c, vec3(0.965, 0.945, 0.90), smoothstep(0.50, 0.72, st) * 0.95);
    c = mix(c, vec3(0.27, 0.235, 0.205), smoothstep(0.60, 0.78, fine) * (1.0 - smoothstep(0.45, 0.65, st)) * 0.75);
    float rim = smoothstep(0.62, 0.95, abs(x));
    c = mix(c, vec3(0.20, 0.17, 0.15), rim * 0.72);
    a *= 0.95; o = vec4(c * a, a);
}
