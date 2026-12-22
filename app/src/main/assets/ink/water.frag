// The pond, per pixel: the scene above mirrored in moving water, clearer the closer it is to you, with the
// widget floating on it as ink. Banks are lapped by the water; the icon side stays dry.
in vec2 vP; out vec4 o;
uniform sampler2D uMask, uSim, uMirror, uLine, uGrain, uPlate, uCur, uNext;
uniform float uT, uLife, uSimOn;         // swell 0..1
uniform vec4 uMir;                       // mirror texture: y0, y1
uniform vec4 uWid;                       // widget rect
uniform vec4 uMix;                       // front radius, old amount kept, seconds since impact, reveal on
uniform vec3 uHit;                       // impact x, z, foam

vec2 swell(vec2 w, float t, float far, out vec2 slow) {
    vec2 g = vec2(0.0);
    float paw = 0.35 + 0.9 * smoothstep(0.35, 0.75, noise(w * 0.0021 + vec2(-t * 0.05, t * 0.02)));     // cat's paws
    vec2 k; float a;
    k = vec2( 0.0105, 0.0190); g += k * cos(dot(k, w) - t * 0.95) * 3.0;
    k = vec2(-0.0170, 0.0150); g += k * cos(dot(k, w) - t * 1.10 + 1.7) * 1.9; slow = g;
    k = vec2( 0.0060, 0.0410); g += k * cos(dot(k, w) - t * 1.45 + 0.6) * 1.15 * paw;
    k = vec2( 0.0330, 0.0440); g += k * cos(dot(k, w) - t * 1.75 + 3.1) * 0.62 * paw;
    k = vec2(-0.0410, 0.0520); g += k * cos(dot(k, w) - t * 1.95 + 5.0) * 0.48 * paw;
    k = vec2( 0.0150, 0.0950); g += k * cos(dot(k, w) - t * 2.40 + 2.2) * 0.26 * paw * far;
    k = vec2(-0.0270, 0.1130); g += k * cos(dot(k, w) - t * 2.70 + 0.9) * 0.20 * paw * far;
    return g;
}
vec4 ink(sampler2D s, vec2 p, float lod) {
    vec2 q = (p - uWid.xy) / uWid.zw;
    if (q.x < 0.0 || q.y < 0.0 || q.x > 1.0 || q.y > 1.0) return vec4(0.0);
    return textureLod(s, q, lod);
}
// a quiet, paler patch of water under the widget, with a soft, uneven border
float calm(vec2 p, vec2 w) {
    vec2 q = abs(p - uWid.xy - uWid.zw * 0.5) - uWid.zw * 0.5 + vec2(70.0, 50.0);
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) + (fbm(w * vec2(0.007, 0.020) + vec2(uT * 0.02, 0.0)) - 0.5) * 90.0;
    return 1.0 - smoothstep(-20.0, 190.0, d);
}
void main() {
    vec2 muv = (vP - vec2(0.0, 1960.0)) / vec2(1440.0, 1128.0);
    vec3 m = texture(uMask, muv).rgb;
    float sd = m.g * 255.0 - 127.0;                      // px to the bank, > 0 in the water
    vec2 w = toWorld(vP); float s = persp(vP.y);
    vec2 slow; vec2 g = swell(w, uT, clamp(1.6 - s * 0.35, 0.0, 1.0), slow) * uLife; slow *= uLife;
    float h = 0.0;
    if (uSimOn > 0.5) {                                  // the simulated ripples
        vec2 q = (w - W0) / WS, px = 1.1 / vec2(textureSize(uSim, 0));
        float a = texture(uSim, q + vec2(px.x, 0.0)).r, b = texture(uSim, q - vec2(px.x, 0.0)).r, c = texture(uSim, q + vec2(0.0, px.y)).r, d = texture(uSim, q - vec2(0.0, px.y)).r;
        h = (a + b + c + d) * 0.25; vec2 v = vec2(a - b, c - d) / (2.2 * WS / vec2(textureSize(uSim, 0))); g += v; slow = slow * 0.7 + v;
    }
    float deep = smoothstep(-4.0, 110.0, sd + (fbm(vP * 0.011) - 0.5) * 70.0);
    g *= mix(0.35, 1.0, smoothstep(0.0, 60.0, sd));

    // the water's edge breathes a little on the bank
    float lap = (3.5 * sin(uT * 0.62 + vP.y * 0.006) + 2.2 * sin(uT * 0.97 + vP.y * 0.017 + 1.0)) * uLife + clamp(h * 2.2, -9.0, 9.0) + (noise(vP * 0.045) - 0.5) * 7.0;
    float e = sd + lap, wet = smoothstep(-1.2, 1.6, e);
    vec3 land = texture(uPlate, vP / vec2(1440.0, 3088.0)).rgb;
    float damp = noise(vP * 0.016) * 0.7 + noise(vP * 0.05) * 0.3;
    land *= vec3(1.0, 0.99, 0.972) - vec3(0.13, 0.14, 0.15) * smoothstep(-26.0 - 46.0 * damp, -1.0, e) - 0.035 * smoothstep(-150.0, -20.0, e) * damp;

    // mirror image: straight below the shore, farther things farther down
    float wl = mix(1960.0 + texture(uLine, vec2(vP.x / 1440.0, 0.5)).r * 255.0, 2022.0, smoothstep(2035.0, 2230.0, vP.y));
    float dist = max(vP.y - wl, 0.0);
    float up = dist < 150.0 ? dist : 150.0 + (dist - 150.0) * 1.34;
    vec2 k = vec2(150.0, 520.0) * mix(0.35, 1.0, smoothstep(0.0, 160.0, dist));
    vec2 r = vec2(vP.x + g.x * k.x, wl - up + g.y * k.y);
    float my = clamp((r.y - uMir.x) / (uMir.y - uMir.x), 0.001, 0.999);
    float bl = 0.5 + dist * 0.0022;
    vec3 R = textureLod(uMirror, vec2(r.x / 1440.0, my), bl).rgb * 0.5 + textureLod(uMirror, vec2(r.x / 1440.0, clamp(my + 0.006, 0.0, 0.999)), bl).rgb * 0.25 + textureLod(uMirror, vec2(r.x / 1440.0, clamp(my - 0.006, 0.0, 0.999)), bl).rgb * 0.25;

    R = mix(R, smoothstep(vec3(0.10), vec3(0.90), R), 0.55);
    float far = 1.0 - smoothstep(40.0, 520.0, dist);
    float dash = noise(vec2(vP.x * 0.011 + g.x * 6.0, w.y * 0.115 - uT * 0.10 + g.y * 9.0)), dash2 = noise(vec2(vP.x * 0.017 + 31.0, w.y * 0.19 + uT * 0.07 + g.y * 9.0));

    // looking down you see into the water, looking across you see the reflection
    float F = mix(0.86, 0.26, smoothstep(0.0, 760.0, dist)) + clamp(g.y * 2.2, -0.16, 0.22);
    float wash = fbm(w * vec2(0.0034, 0.0062) + 9.0);
    vec3 body = mix(vec3(0.775, 0.725, 0.650), vec3(0.885, 0.838, 0.762), smoothstep(0.15, 0.85, wash + dist * 0.0006));

    // which widget is where: the first wave carries the change
    float front = 0.0;
    if (uMix.w > 0.5) {
        float d = length(w - uHit.xy) + (fbm(w * 0.012 + 3.0) - 0.5) * 170.0;
        front = smoothstep(0.0, 260.0, uMix.x - d);
    }
    float still = calm(vP, w);
    F *= 1.0 - 0.84 * still; body = mix(body, vec3(0.930, 0.892, 0.824), still * 0.88);
    F *= mix(0.25, 1.0, deep);
    vec3 c = mix(mix(land, body, 0.30 + 0.70 * deep), R, clamp(F, 0.0, 0.95));

    // brush-like light and dark on the slopes
    float l = -(g.y * 0.94 + g.x * 0.34);
    float hi = smoothstep(0.075, 0.24, l), lo = smoothstep(0.075, 0.26, -l);
    c = mix(c, vec3(0.972, 0.950, 0.905), hi * 0.80 * mix(1.0, 0.55, still));
    c = mix(c, vec3(0.255, 0.220, 0.192), lo * 0.52 * mix(1.0, 0.45, still));

    c = mix(c, vec3(0.965, 0.942, 0.895), smoothstep(0.80, 0.90, dash) * far * 0.62 * (1.0 - 0.7 * still));
    c = mix(c, vec3(0.30, 0.262, 0.23), smoothstep(0.81, 0.91, dash2) * far * 0.42 * (1.0 - still));

    // the ink itself
    vec2 b = slow * vec2(44.0, 52.0); b *= 1.0 / (1.0 + length(b) / 14.0);
    vec4 A = vec4(0.0);
    if (uMix.w > 0.5) {
        float turm = 1.0 - abs(front * 2.0 - 1.0);
        vec2 cur = vec2(fbm(w * 0.016 + uT * 0.35) - 0.5, fbm(w * 0.016 + 40.0 - uT * 0.3) - 0.5) * 110.0;
        vec4 a = ink(uCur, vP + b + cur * front, front * 4.2), n = ink(uNext, vP + b + cur * (1.0 - front) * 0.8, (1.0 - front) * 3.6);
        A = a * pow(1.0 - front, 1.4) + n * smoothstep(0.15, 1.0, front);
    } else A = ink(uCur, vP + b, 0.0);
    A *= smoothstep(6.0, 40.0, sd);
    c = c * (1.0 - A.a) + A.rgb;
    c = mix(c, vec3(0.972, 0.950, 0.905), smoothstep(0.17, 0.34, l) * A.a * 0.45);

    // churned water where the jet lands
    if (uHit.z > 0.002) {
        vec2 q = w - uHit.xy; float rr = length(q), n = fbm(q * 0.075 + vec2(uT * 2.3, -uT * 3.1));
        float f = smoothstep(0.30, 0.62, n + 0.38 * uHit.z - rr / (190.0 + 50.0 * uHit.z)) * uHit.z;
        c = mix(c, vec3(0.965, 0.945, 0.90), f * 0.92);
        c = mix(c, vec3(0.24, 0.205, 0.18), smoothstep(0.06, 0.0, abs(n + 0.38 * uHit.z - rr / (190.0 + 50.0 * uHit.z) - 0.33)) * uHit.z * 0.45);
    }
    // a fine line of light and ink where the water meets the bank
    float br = smoothstep(0.38, 0.66, noise(vP * 0.021 + 5.0)), br2 = smoothstep(0.42, 0.70, noise(vP * 0.017 + vec2(uT * 0.09, 40.0)));
    c = mix(c, vec3(0.30, 0.26, 0.23), (1.0 - smoothstep(0.0, 2.2, abs(e - 2.0))) * 0.40 * br);
    c = mix(c, vec3(0.972, 0.952, 0.91), (1.0 - smoothstep(0.0, 3.4, abs(e - 8.0 - 5.0 * br))) * 0.70 * br2);
    c *= 1.0 - 0.07 * (1.0 - smoothstep(0.0, 60.0, e));

    c *= 1.0 + (texture(uGrain, vP / 420.0).r - 0.5) * 0.30;
    c = mix(land, c, wet);
    o = vec4(c, 1.0) * (1.0 - m.r);
}
