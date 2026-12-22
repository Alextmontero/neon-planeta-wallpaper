in vec3 vS; in vec3 vN; in vec3 vW; out vec4 o;
uniform sampler3D uLut; uniform vec3 uKeyDir, uKey, uSky, uGround;
uniform vec4 uGaze;       // direction of the look (head axes), pupil 0 slit .. 1 round
uniform vec4 uLid;        // upper, lower lid (0 open .. 1 shut), side (+1 left), glow in the dark
uniform vec3 uIris, uLidCol;
void main(){
  vec3 s = normalize(vS), N = normalize(vN), V = normalize(vec3(0.0, 0.0, 2.45) - vW);
  float side = uLid.z;
  // almond opening, tilted up towards the ear
  float u = (s.y*side - 0.05)/0.80, tilt = s.z - 0.13*u;
  float arch = sqrt(max(1.0 - u*u, 0.0));
  float up = mix(0.76*arch + 0.02, -0.34*arch, uLid.x), lo = mix(-0.50*arch, -0.36*arch, uLid.y);
  float open = min(up - tilt, tilt - lo);
  float e = fwidth(open) + 0.004;
  float in_ = smoothstep(-e, e, open)*step(0.0, s.x);
  vec3 g = normalize(uGaze.xyz), rt = normalize(cross(vec3(0,0,1), g)), uv_ = cross(g, rt);
  vec2 p = vec2(dot(s, rt), dot(s, uv_));
  float r = length(p), an = atan(p.y, p.x);
  float fib = 0.5 + 0.5*sin(an*37.0 + sin(an*11.0)*2.0)*0.6 + 0.2*sin(an*71.0);
  vec3 iris = uIris*mix(0.75, 1.35, fib*smoothstep(0.15, 0.6, r))*mix(1.25, 0.40, smoothstep(0.52, 0.80, r));
  iris = mix(iris, uIris*vec3(1.5, 1.1, 0.5), smoothstep(0.42, 0.18, r)*0.6);
  vec2 k = vec2(mix(0.085, 0.50, uGaze.w), mix(0.56, 0.53, uGaze.w));
  float pup = length(p/k); iris = mix(vec3(0.004), iris, smoothstep(0.90, 1.05, pup));
  iris = mix(iris, vec3(0.02, 0.012, 0.01), smoothstep(0.78, 0.86, r));
  float key = clamp(dot(N, uKeyDir)*0.5 + 0.55, 0.0, 1.0);
  // shade under the upper lid
  float shade = mix(0.35, 1.0, smoothstep(0.0, 0.30, up - tilt));
  vec3 c = iris*(uKey*key*0.55 + uSky*0.75)*shade*1.2;
  vec3 H = normalize(uKeyDir + V); float hl = pow(max(dot(N, H), 0.0), 420.0)*3.5 + pow(max(dot(N, H), 0.0), 60.0)*0.07;
  vec3 R = reflect(-V, N); float win = smoothstep(0.0, 0.5, R.z)*0.05;
  c += (uKey*hl + uSky*win)*in_*shade;
  c += vec3(0.55, 0.75, 0.30)*uLid.w*(1.0 - smoothstep(0.75, 1.0, pup));
  // the lid has short hair too, combed outwards
  float hair = 0.6*noise3(vec3(s.y*30.0 + s.z*9.0*side, s.z*9.0 - s.y*3.0*side, 3.0)) + 0.4*noise3(vec3(s.y*55.0, s.z*16.0, 9.0));
  vec3 lidc = uLidCol*mix(0.42, 1.10, hair)*mix(0.8, 0.62, uLid.x)*(uKey*key*0.75 + mix(uGround, uSky, N.z*0.5 + 0.5))*0.8;
  lidc = mix(vec3(0.015, 0.008, 0.007), lidc, smoothstep(0.0, mix(0.13, 0.10, uLid.x), -open));
  o = vec4(look(uLut, mix(lidc, c, in_)), 1.0);
}
