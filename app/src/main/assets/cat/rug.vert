// The rug: a sheet on the floor that a wave can run along, away from the wall and towards us.
layout(location=0) in vec2 aP;        // 0..1 across, 0..1 from the wall to us; fringe outside
uniform vec4 uView; uniform float uWave; uniform float uT;
out vec2 vT; out vec3 vN; out vec3 vW; out float vCrest;
const float X = 0.46, FAR = 5.60, NEAR = 4.02;
float lift(vec2 p, out float dv){
  float c = uWave*1.30 - 0.15, w = 0.060 + 0.018*uWave, d = (p.y - c - 0.018*sin(p.x*5.0 + 1.0))/w, a = 0.085*smoothstep(-0.02, 0.10, uWave)*smoothstep(1.02, 0.86, uWave);
  float g = a*exp(-d*d); dv = -2.0*d/w*g;
  // it settles with a few smaller ripples behind
  float q = (c - p.y)/0.10; if (q > 0.0) { float r = a*0.16*exp(-q*0.8)*sin(q*4.2)*smoothstep(0.0, 1.0, q); g += r; dv += -a*0.16*exp(-q*0.8)*cos(q*4.2)*42.0*smoothstep(0.0, 1.0, q); }
  return g;
}
void main(){
  float dv = 0.0, z = uWave >= 0.0 ? lift(aP, dv) : 0.0;
  float Y = mix(FAR, NEAR, aP.y);
  float x = (aP.x*2.0 - 1.0)*X*(1.0 - 0.02*min(z*20.0, 1.0));
  // never quite flat
  z += 0.0085 + 0.0022*sin(aP.x*9.0 + 2.0)*sin(aP.y*7.0 + 0.6);
  vec3 w = vec3(x, Y, max(z, 0.004));
  vN = normalize(vec3(0.0, dv/(FAR - NEAR), 1.0)); vT = aP; vW = w; vCrest = uWave*1.30 - 0.15;
  gl_Position = vec4(vec2(720.0 + FOC*w.x/w.y, HOR + FOC*(EYE - w.z)/w.y)*uView.xy + uView.zw, 0.0, 1.0);
}
