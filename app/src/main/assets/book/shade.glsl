uniform sampler2D uShade; uniform sampler3D uLut;
uniform vec3 uKey, uAmb; uniform vec2 uLight;      // lamp, room; how even the light is, exposure
// daylight is even and takes the edge off the colours: this gives it back
vec3 vivid(vec3 c){ return max(mix(vec3(dot(c, vec3(0.2126, 0.7152, 0.0722))), c, 1.0 + 0.24*uLight.x), vec3(0.0)); }
// how much of the lamp gets here (x) and how open to the room the place is (y)
vec2 seen(vec3 w, vec3 n){
  vec3 p = fromLamp(w + n*0.010); vec2 c = p.xy/p.z*0.5 + 0.5; float z = p.z - 0.009;
  if (p.z < 1.0 || c.x < 0.01 || c.y < 0.01 || c.x > 0.99 || c.y > 0.99 || p.z > 7.6) return vec2(1.0);
  float r = fract(52.9829189*fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))))*6.2832, near = 0.0, hits = 0.0; vec2 k = vec2(cos(r), sin(r));
  for (int i = 0; i < 8; i++) { float t = float(i)*2.4; vec2 q = vec2(cos(t), sin(t))*sqrt((float(i) + 0.5)/8.0)*0.030; q = vec2(q.x*k.x - q.y*k.y, q.x*k.y + q.y*k.x);
    float d = lampZ(textureLod(uShade, c + q, 0.0).r); if (d < z) { near += d; hits += 1.0; } }
  if (hits < 0.5) return vec2(1.0);
  float gap = clamp(z - near/hits, 0.0, 1.6), soft = 0.0012 + gap*0.0125, a = 0.0;
  for (int i = 0; i < 12; i++) { float t = float(i)*2.4 + 0.7; vec2 q = vec2(cos(t), sin(t))*sqrt((float(i) + 0.5)/12.0)*soft; q = vec2(q.x*k.x - q.y*k.y, q.x*k.y + q.y*k.x);
    a += lampZ(textureLod(uShade, c + q, 0.0).r) < z ? 0.0 : 1.0; }
  return vec2(0.17 + 0.83*a/12.0, 1.0 - 0.42*hits/8.0*(1.0 - 0.6*gap)); }
vec3 lampAt(vec3 w){ vec3 d = LAMP - w; return uKey*mix(29.2/dot(d, d), 1.0, uLight.x); }
