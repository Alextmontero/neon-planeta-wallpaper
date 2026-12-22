#version 300 es
precision highp float;
precision highp int;
precision highp sampler3D;
precision highp sampler2DShadow;
#define PI 3.14159265
// The room in metres: x right, y away from us, z up. The eye is high up, looking straight at the wall; the picture
// is taken with a shifted lens, so uprights stay upright while the floor opens towards us.
const float WALL = 6.0;       // distance to the wall
const float EYE = 2.45;       // height of the eye
const float FOC = 5760.0;     // design pixels per metre at one metre
const float HOR = -792.0;     // design y of the horizon
vec2 toScreen(vec3 w){ return vec2(720.0 + FOC*w.x/w.y, HOR + FOC*(EYE - w.z)/w.y); }
float hash(vec2 p){ vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
vec3 hash3(vec3 p){ p = fract(p * vec3(0.1031, 0.1030, 0.0973)); p += dot(p, p.yxz + 33.33); return fract((p.xxy + p.yxx) * p.zyx); }
float vnoise(vec2 p){ vec2 i = floor(p), f = fract(p); f = f*f*(3.0 - 2.0*f);
  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y); }
float noise3(vec3 p){ vec3 i = floor(p), f = fract(p); f = f*f*(3.0 - 2.0*f);
  return mix(mix(mix(hash3(i + vec3(0.0, 0.0, 0.0)).x, hash3(i + vec3(1.0, 0.0, 0.0)).x, f.x), mix(hash3(i + vec3(0.0, 1.0, 0.0)).x, hash3(i + vec3(1.0, 1.0, 0.0)).x, f.x), f.y),
             mix(mix(hash3(i + vec3(0.0, 0.0, 1.0)).x, hash3(i + vec3(1.0, 0.0, 1.0)).x, f.x), mix(hash3(i + vec3(0.0, 1.0, 1.0)).x, hash3(i + vec3(1.0, 1.0, 1.0)).x, f.x), f.y), f.z); }
// smoothstep whose edges may come in either order (the built-in one leaves that undefined)
float ss(float a, float b, float x){ float t = clamp((x - a)/(b - a), 0.0, 1.0); return t*t*(3.0 - 2.0*t); }
vec3 unlog(vec3 v){ return max(exp2(v * 13.0 - 11.0) - 0.00048828, 0.0); }
vec3 srgb2lin(vec3 c){ return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(0.04045, c)); }
vec3 look(sampler3D lut, vec3 lin){ vec3 u = clamp((log2(max(lin, 1e-5)) + 10.0) / 15.0, 0.0, 1.0); return texture(lut, u * (31.0/32.0) + 0.5/32.0).rgb; }
