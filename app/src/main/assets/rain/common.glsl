#version 300 es
precision highp float;
precision highp int;
precision highp sampler3D;
#define PI 3.14159265
float hash(vec2 p){ vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
vec2 hash2(vec2 p){ vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973)); q += dot(q, q.yzx + 33.33); return fract((q.xx + q.yz) * q.zy); }
float vnoise(vec2 p){ vec2 i = floor(p), f = fract(p); f = f*f*(3.0 - 2.0*f);
  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y); }
// smoothstep whose edges may come in either order
float ss(float a, float b, float x){ float t = clamp((x - a)/(b - a), 0.0, 1.0); return t*t*(3.0 - 2.0*t); }
vec3 unlog(vec3 v){ return max(exp2(v * 13.0 - 11.0) - 0.00048828, 0.0); }
vec3 look(sampler3D lut, vec3 lin){ vec3 u = clamp((log2(max(lin, 1e-5)) + 10.0) / 15.0, 0.0, 1.0); return texture(lut, u * (31.0/32.0) + 0.5/32.0).rgb; }
