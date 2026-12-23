// The rug: a sheet on the floor. A new one is woven into it row by row, and now and then something walks underneath.
layout(location=0) in vec2 aP;        // 0..1 across, 0..1 from the wall to us; fringe outside
uniform vec4 uView; uniform float uWeave, uLag, uYarn, uUnder; uniform float uPath[33];
uniform vec4 uBall[16];               // the cat, when it is under the rug
uniform float uCurtain;               // 1: the dark opening under the near edge
out vec2 vT; out vec3 vN; out vec3 vW; out float vLate; out float vShade;
const float X = 0.46, FAR = 5.60, NEAR = 4.02;
float across(float v){ float k = clamp(v, 0.0, 1.0)*32.0; int i = min(int(k), 31); return mix(uPath[i], uPath[i + 1], k - float(i)); }
// the cloth over the cat: as high as whatever is below, and down to the floor in a slope around it
float over(vec2 p){
  if (uUnder < 0.5) return 0.0;
  float s = 0.0;
  for (int i = 0; i < 15; i++) {
    if (i > 5 && i < 10) continue;
    vec4 b = uBall[i]; float top = b.z + b.w*0.70, d = length((p - b.xy)*vec2(1.0, 0.92));
    float h = top*(1.0 - ss(b.w*0.45, b.w*0.9 + top*0.80, d)); h *= h; h *= h; s += h*h;
  }
  return pow(s + 1e-12, 0.125) - 0.0317;
}
float high(vec2 p){
  float h = max(over(p), 0.0);
  // it is pulled into folds that run down from the bulge
  h += h*0.10*sin(p.x*70.0 + p.y*22.0 + sin(p.y*31.0)*1.6)*ss(0.0, 0.05, h)*ss(0.20, 0.08, h);
  float v = (FAR - p.y)/(FAR - NEAR), a = uWeave - v - uLag*abs(p.x/X*0.5 + 0.5 - across(v));
  if (uWeave >= 0.0) h += mix(0.010, 0.0065, uYarn)*exp(-a*a/(uYarn > 0.5 ? 0.0004 : 0.0016));
  return h + 0.0085 + 0.0022*sin(p.x*9.8 + 6.5)*sin(v*7.0 + 0.6);
}
void main(){
  float Y = mix(FAR, NEAR, aP.y); vec2 p = vec2((aP.x*2.0 - 1.0)*X, Y);
  if (uCurtain > 0.5) { p.y = NEAR + 0.004; float z = max(high(p) - 0.004, 0.0)*(1.0 - aP.y); vT = aP; vN = vec3(0.0); vLate = 0.0; vShade = z; vW = vec3(p, z); gl_Position = vec4(vec2(720.0 + FOC*p.x/p.y, HOR + FOC*(EYE - z)/p.y)*uView.xy + uView.zw, 0.0, 1.0); return; }
  float z = high(p), e = 0.012, zx = high(p + vec2(e, 0.0)), zy = high(p + vec2(0.0, e));
  // the bulge takes the light away from what lies behind it
  vShade = 1.0;
  if (uUnder > 0.5) { vec2 l = normalize(vec2(-0.80, -0.45)); float o = 0.0; for (int i = 1; i < 6; i++) { float t = float(i)*0.045; o = max(o, (max(over(p + l*t), 0.0) - max(z - 0.01, 0.0) - t*0.80)/0.045); } vShade = 1.0 - 0.55*clamp(o, 0.0, 1.0); }
  vN = normalize(vec3(-(zx - z)/e, -(zy - z)/e, 1.0)); vT = aP; vW = vec3(p, max(z, 0.004));
  vLate = aP.y;
  gl_Position = vec4(vec2(720.0 + FOC*vW.x/vW.y, HOR + FOC*(EYE - vW.z)/vW.y)*uView.xy + uView.zw, 0.0, 1.0);
}
