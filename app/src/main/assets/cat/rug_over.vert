// The same rug when the cat walks underneath: it lies over whatever is there and slopes down to the floor around it.
layout(location=0) in vec2 aP;
uniform vec4 uView; uniform float uWeave, uLag, uYarn, uCurtain; uniform float uPath[33];
uniform vec4 uLump[11];               // the parts of the cat that lift it: x, y, height, how far the slope reaches
out vec2 vT; out vec3 vN; out vec3 vW; out float vCross; out float vShade;
const float X = 0.46, FAR = 5.60, NEAR = 4.02;
// height and slope of the cloth
vec3 over(vec2 p){
  float s = 0.0; vec2 g = vec2(0.0);
  for (int i = 0; i < 11; i++) {
    vec4 b = uLump[i]; vec2 d = (p - b.xy)*vec2(1.0, 0.92); float l = length(d) + 1e-4, u = clamp((l - b.w*0.10)/(b.w*0.90), 0.0, 1.0);
    float h = b.z*(1.0 - u*u*(3.0 - 2.0*u)), dh = -b.z*6.0*u*(1.0 - u)/(b.w*0.90), h3 = h*h*h, h7 = h3*h3*h;
    s += h7*h; g += h7*dh*d/l;
  }
  float r = pow(s + 1e-12, 0.125); g /= max(r*r*r*r*r*r*r, 1e-9);
  return r > 0.036 ? vec3(r - 0.0317, g) : vec3(max(r - 0.0317, 0.0), g*0.5);
}
void main(){
  float k = clamp(aP.y, 0.0, 1.0)*32.0; int i = min(int(k), 31); vCross = mix(uPath[i], uPath[i + 1], k - float(i));
  vec2 p = vec2((aP.x*2.0 - 1.0)*X, mix(FAR, NEAR, aP.y)); if (uCurtain > 0.5) p.y = NEAR + 0.004;
  vec3 h = over(p); vT = aP;
  if (uCurtain > 0.5) {
    // the dark opening under the near edge
    float z = h.x*(1.0 - aP.y); vN = vec3(0.0, 0.0, 1.0); vShade = h.x; vW = vec3(p, z); vCross = -1.0;
    gl_Position = vec4(vec2(720.0 + FOC*p.x/p.y, HOR + FOC*(EYE - z)/p.y)*uView.xy + uView.zw, 0.0, 1.0); return;
  }
  // it is pulled into folds that run down from the bulge
  float q = p.x*70.0 + p.y*22.0, f = 0.10*ss(0.0, 0.05, h.x)*ss(0.20, 0.08, h.x), z = h.x*(1.0 + f*sin(q));
  vec2 g = h.yz + h.x*f*cos(q)*vec2(70.0, 22.0);
  float a = uWeave - aP.y - uLag*abs(aP.x - vCross); if (uWeave >= 0.0) z += 0.010*exp(-a*a/0.0016);
  z += 0.0085 + 0.0022*sin(p.x*9.8 + 6.5)*sin(aP.y*7.0 + 0.6);
  // the bulge takes the light away from what lies behind it
  vec2 l = vec2(-0.871, -0.490); float o = max(over(p + l*0.07).x - h.x - 0.056, over(p + l*0.16).x - h.x - 0.128);
  vShade = 1.0 - 0.55*clamp(o/0.045, 0.0, 1.0);
  vN = normalize(vec3(-g, 1.0)); vW = vec3(p, z);
  gl_Position = vec4(vec2(720.0 + FOC*p.x/p.y, HOR + FOC*(EYE - z)/p.y)*uView.xy + uView.zw, 0.0, 1.0);
}
