#version 300 es
precision highp float;
precision highp int;
// Design space: 1440 x 3088 px, y down. The pond is a real plane in perspective: horizon at HY, focal length FL.
const float HY = 1786.0;
const float FL = 1700.0;
const float DY = 2109.0;                 // where the water lands; one world unit is one pixel there
const vec2  W0 = vec2(-1050.0, -820.0);  // simulated patch of the plane
const vec2  WS = vec2(2100.0, 2140.0);

float persp(float y) { return max(y - HY, 60.0) / (DY - HY); }
vec2 toWorld(vec2 p) { float s = persp(p.y); return vec2((p.x - 720.0) / s, FL * (1.0 - 1.0 / s)); }
vec2 toScreen(vec2 w) { float s = 1.0 / (1.0 - w.y / FL); return vec2(720.0 + w.x * s, HY + (DY - HY) * s); }

float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
float fbm(vec2 p) { return noise(p) * 0.55 + noise(p * 2.03 + 17.1) * 0.29 + noise(p * 4.1 + 5.3) * 0.16; }

// Wind: slow gusts that travel across the scene from left to right, so everything answers in turn.
float gust(float x, float t) {
    float a = t * 0.55 - x * 0.0016;
    return 0.5 + 0.28 * sin(a) + 0.17 * sin(a * 2.17 + 1.3) + 0.12 * sin(a * 0.43 + 4.0);
}
