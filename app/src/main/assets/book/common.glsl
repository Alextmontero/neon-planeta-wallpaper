#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp sampler3D;
#define PI 3.14159265
// The book in its own units: x along the spine, y away from the reader, z up. The pages lie at z = 0.
const float CE = 0.76604444, SE = 0.64278761;       // the eye looks down at forty degrees
const float DIST = 7.0, FOC = 4250.0, SPINE = 1220.0;
const vec3 LAMP = vec3(-2.6, -1.9, 3.4);
const vec3 EYE = vec3(0.0, -DIST*CE, DIST*SE);
// design x, y and distance to the eye
vec3 project(vec3 w){ float z = DIST + w.y*CE - w.z*SE; return vec3(720.0 + FOC*w.x/z, SPINE - FOC*(w.y*SE + w.z*CE)/z, z); }
vec4 clip(vec3 w, vec4 view){ vec3 s = project(w); return vec4((s.xy*view.xy + view.zw)*s.z, 1.75*s.z - 8.25, s.z); }
// the lamp's own view of the book
vec3 fromLamp(vec3 w){ vec3 f = vec3(0.56041, 0.45256, -0.69364), r = vec3(0.62827, -0.77800, 0.0), u = vec3(0.53965, 0.43579, 0.72032);
  vec3 d = w - LAMP; float z = dot(d, f); return vec3(dot(d, r)*1.75, dot(d, u)*1.75, z); }
vec4 lampClip(vec3 w){ vec3 p = fromLamp(w); return vec4(p.xy, 1.84615*p.z - 6.26154, p.z); }
float lampZ(float d){ return 6.26154/(2.84615 - 2.0*d); }
float hash(vec2 p){ vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float vnoise(vec2 p){ vec2 i = floor(p), f = fract(p); f = f*f*(3.0 - 2.0*f);
  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y); }
// smoothstep whose edges may come in either order
float ss(float a, float b, float x){ float t = clamp((x - a)/(b - a), 0.0, 1.0); return t*t*(3.0 - 2.0*t); }
vec3 unlog(vec3 v){ return max(exp2(v * 13.0 - 11.0) - 0.00048828, 0.0); }
vec3 lin(vec3 c){ c = max(c, 0.0); return c*(c*(c*0.305306011 + 0.682171111) + 0.012522878); }
vec3 look(sampler3D lut, vec3 l){ vec3 u = clamp((log2(max(l, 1e-5)) + 10.0) / 15.0, 0.0, 1.0); return texture(lut, u * (31.0/32.0) + 0.5/32.0).rgb; }
// a page: angle at the spine, then at its free edge on the left and on the right. Gives y, z and the way it points
vec3 sheet(vec3 s, float x, float d){ float b = (mix(s.y, s.z, x*0.5 + 0.5) - s.x)/1.6, a = s.x + b*d;
  if (abs(b) < 0.002) return vec3(-cos(s.x)*d, sin(s.x)*d, a);
  return vec3(-(sin(a) - sin(s.x))/b, (cos(s.x) - cos(a))/b, a); }
