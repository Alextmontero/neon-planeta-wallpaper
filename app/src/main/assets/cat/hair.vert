// Whiskers: thin curved strips that follow the head.
layout(location=0) in vec2 aP;        // which side of the strip, how far along
layout(location=1) in vec4 aI;        // root (cm, standing pose) and thickness
layout(location=2) in vec3 aD;        // direction and length
uniform vec4 uView; uniform vec4 uBone[96]; uniform float uT;
out float vA; out float vY;
void main(){
  float k = aP.y; vec3 d = normalize(aD); float L = length(aD);
  vec3 p = aI.xyz + d*L*k + vec3(-0.55, 0.0, -0.50)*k*k*L*0.35;
  p += vec3(0.0, 0.0, 1.0)*sin(uT*1.9 + aI.y*3.0 + aI.z)*0.03*k*k*L*0.2;
  vec4 a = uBone[18], b = uBone[19], c = uBone[20]; vec4 q = vec4(p, 1.0); vec3 w = vec3(dot(a, q), dot(b, q), dot(c, q));
  vec4 q2 = vec4(p + d*0.2, 1.0); vec3 w2 = vec3(dot(a, q2), dot(b, q2), dot(c, q2));
  vec2 s = vec2(720.0 + FOC*w.x/w.y, HOR + FOC*(EYE - w.z)/w.y), s2 = vec2(720.0 + FOC*w2.x/w2.y, HOR + FOC*(EYE - w2.z)/w2.y);
  vec2 n = s2 - s; n = length(n) > 1e-4 ? normalize(vec2(-n.y, n.x)) : vec2(0.0, 1.0);
  s += n*(aP.x - 0.5)*aI.w*(1.0 - 0.75*k); vA = 1.0 - 0.6*k; vY = w.y;
  gl_Position = vec4(s*uView.xy + uView.zw, clamp((w.y - 3.1)/3.1*2.0 - 1.0, -1.0, 1.0), 1.0);
}
