in vec3 vS; in vec3 vN; in vec3 vW; out vec4 o;
uniform sampler3D uLut; uniform vec2 uCut; uniform vec3 uKeyDir, uKey, uSky, uGround;
uniform vec4 uGaze;       // direction of the look (head axes), pupil 0 slit .. 1 round
uniform vec4 uLid;        // upper, lower lid (0 open .. 1 shut), side (+1 left), glow in the dark
uniform vec3 uIris, uLidCol;
void main(){
  if (vW.y < uCut.x && vW.y > uCut.y) discard;
  vec3 s = normalize(vS), N = normalize(vN), V = normalize(vec3(0.0, 0.0, 2.45) - vW);
  float side = uLid.z;
  // a wide, round opening, tilted up a little towards the ear
  float u = (s.y*side - 0.05)/0.92, tilt = s.z - 0.12*u;
  float arch = sqrt(max(1.0 - u*u, 0.0));
  float up = mix(0.98*arch + 0.02, -0.34*arch, uLid.x), lo = mix(-0.74*arch, -0.36*arch, uLid.y);
  float open = min(up - tilt, tilt - lo);
  float e = fwidth(open) + 0.004;
  float in_ = ss(-e, e, open)*step(0.0, s.x);
  vec3 g = normalize(uGaze.xyz), rt = normalize(cross(vec3(0.0, 0.0, 1.0), g)), uv_ = cross(g, rt);
  vec2 p = vec2(dot(s, rt), dot(s, uv_));
  float r = length(p), an = atan(p.y, p.x);
  // two or three clear tones: deep at the top, lit from below, a few strokes towards the pupil
  float strokes = noise3(vec3(cos(an)*3.2, sin(an)*3.2, r*1.6));
  vec3 iris = uIris*1.75*mix(0.50, 1.55, ss(0.55, -0.60, p.y + (strokes - 0.5)*0.30));
  iris = mix(iris, uIris*vec3(2.5, 1.8, 0.8), ss(0.55, 0.40, r + (strokes - 0.5)*0.22)*0.55);
  vec2 k = vec2(mix(0.24, 0.60, uGaze.w), mix(0.60, 0.61, uGaze.w));
  float pup = length(p/k), w = fwidth(pup) + 0.02; iris = mix(vec3(0.006, 0.006, 0.010), iris, ss(1.0 - w, 1.0 + w, pup));
  iris = mix(iris, uIris*vec3(0.42, 0.34, 0.30), ss(0.82, 0.92, r));
  float key = clamp(dot(N, uKeyDir)*0.5 + 0.60, 0.0, 1.0);
  float shade = mix(0.42, 1.0, ss(0.02, 0.26, up - tilt));
  vec3 c = iris*(uKey*key*0.60 + uSky*0.95)*shade*1.2;
  // one big light and a small one across from it
  vec3 q = s - normalize(vec3(0.74, -0.34, 0.50)), q2 = s - normalize(vec3(0.86, 0.36, -0.30));
  float d1 = length(q*vec3(1.0, 1.15, 0.95)), d2 = length(q2), f1 = fwidth(d1) + 0.012;
  c += (uKey*0.75 + uSky*1.5)*(ss(0.185 + f1, 0.185 - f1, d1)*0.95 + ss(0.13, 0.04, d2)*0.22)*in_;
  c += vec3(0.55, 0.75, 0.30)*uLid.w*(1.0 - ss(0.75, 1.0, pup));
  float hair = noise3(vec3(s.y*13.0 + s.z*4.0*side, s.z*5.0 - s.y*2.0*side, 3.0));
  vec3 lidc = uLidCol*mix(1.02, 1.42, hair)*vec3(1.06, 1.0, 0.95)*(uKey*key*0.80 + mix(uGround, uSky, N.z*0.5 + 0.5));
  lidc = mix(vec3(0.022, 0.012, 0.011), lidc, ss(0.02, mix(0.10, 0.07, uLid.x), -open));
  o = vec4(look(uLut, mix(lidc, c, in_)), 1.0);
}
