#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp sampler3D;
#define PI 3.14159265
// The book lies open sideways: x across it, y away from the reader, z up. The spine is x = 0 and the pages lie at z = 0.
const float CE = 0.69465837, SE = 0.71933980;       // the eye looks down at forty-six degrees
const float DIST = 5.0, FOC = 3030.0, MID = 1560.0, Y0 = -0.85, Y1 = 0.70;
const vec3 LAMP = vec3(-2.4, -2.4, 4.2);
const vec3 EYE = vec3(0.0, -DIST*CE, DIST*SE);
// design x, y and distance to the eye
vec3 project(vec3 w){ float z = DIST + w.y*CE - w.z*SE; return vec3(720.0 + FOC*w.x/z, MID - FOC*(w.y*SE + w.z*CE)/z, z); }
vec4 clip(vec3 w, vec4 view){ vec3 s = project(w); return vec4((s.xy*view.xy + view.zw)*s.z, 1.66667*s.z - 5.33333, s.z); }
// the lamp's own view of the book
vec3 fromLamp(vec3 w){ vec3 f = vec3(0.48152, 0.48152, -0.73231), r = vec3(0.70711, -0.70711, 0.0), u = vec3(0.51782, 0.51782, 0.68097);
  vec3 d = w - LAMP; float z = dot(d, f); return vec3(dot(d, r)*2.7, dot(d, u)*2.7, z); }
vec4 lampClip(vec3 w){ vec3 p = fromLamp(w); return vec4(p.xy, 1.90909*p.z - 7.27273, p.z); }
float lampZ(float d){ return 7.27273/(2.90909 - 2.0*d); }
// where the print of a place on the page is in the sheet
vec2 print(vec2 p){ return vec2(clamp(p.x*0.5 + 0.5, 0.0008, 0.9992)*1440.0, clamp((Y1 - p.y)/(Y1 - Y0), 0.001, 0.999)*900.0)/2048.0; }
float hash(vec2 p){ vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float vnoise(vec2 p){ vec2 i = floor(p), f = fract(p); f = f*f*(3.0 - 2.0*f);
  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y); }
// smoothstep whose edges may come in either order
float ss(float a, float b, float x){ float t = clamp((x - a)/(b - a), 0.0, 1.0); return t*t*(3.0 - 2.0*t); }
vec3 unlog(vec3 v){ return max(exp2(v * 13.0 - 11.0) - 0.00048828, 0.0); }
vec3 lin(vec3 c){ c = max(c, 0.0); return c*(c*(c*0.305306011 + 0.682171111) + 0.012522878); }
vec3 look(sampler3D lut, vec3 l){ vec3 u = clamp((log2(max(l, 1e-5)) + 10.0) / 15.0, 0.0, 1.0); return texture(lut, u * (31.0/32.0) + 0.5/32.0).rgb; }
// the leaf that is turned: angle at the spine, then at its outer edge near the reader and far away. Gives x, z and the way it points
vec3 sheet(vec3 s, float v, float d){ float b = mix(s.y, s.z, v) - s.x, a = s.x + b*d;
  if (abs(b) < 0.002) return vec3(cos(s.x)*d, sin(s.x)*d, a);
  return vec3((sin(a) - sin(s.x))/b, (cos(s.x) - cos(a))/b, a); }
