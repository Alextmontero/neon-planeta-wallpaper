// The rug: a sheet on the floor, into which a new one is woven row by row.
layout(location=0) in vec2 aP;        // 0..1 across, 0..1 from the wall to us; fringe outside
uniform vec4 uView; uniform float uWeave, uLag, uYarn; uniform float uPath[33];
out vec2 vT; out vec3 vN; out vec3 vW; out float vCross; out float vShade;
const float X = 0.46, FAR = 5.60, NEAR = 4.02;
void main(){
  float k = clamp(aP.y, 0.0, 1.0)*32.0; int i = min(int(k), 31); vCross = mix(uPath[i], uPath[i + 1], k - float(i));
  vec2 p = vec2((aP.x*2.0 - 1.0)*X, mix(FAR, NEAR, aP.y));
  float a = uWeave - aP.y - uLag*abs(aP.x - vCross), w = uWeave < 0.0 ? 0.0 : mix(0.010, 0.0065, uYarn)*exp(-a*a/(uYarn > 0.5 ? 0.0004 : 0.0016));
  // never quite flat
  float z = w + 0.0085 + 0.0022*sin(p.x*9.8 + 6.5)*sin(aP.y*7.0 + 0.6);
  vN = normalize(vec3(0.0, -2.0*a*w/(uYarn > 0.5 ? 0.0004 : 0.0016)/(FAR - NEAR), 1.0)); vT = aP; vW = vec3(p, z); vShade = 1.0;
  gl_Position = vec4(vec2(720.0 + FOC*p.x/p.y, HOR + FOC*(EYE - z)/p.y)*uView.xy + uView.zw, 0.0, 1.0);
}
