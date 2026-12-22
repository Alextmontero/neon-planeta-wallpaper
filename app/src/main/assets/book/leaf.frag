//SHADE
in vec3 vW, vN; in vec2 vQ; out vec4 o; uniform sampler2D uNear, uFar;
void main(){
  vec3 V = normalize(EYE - vW), n = normalize(vN); bool top = dot(n, V) > 0.0; if (!top) n = -n;
  vec2 un = vec2(vQ.x*0.5 + 0.5, vQ.y/1.6*820.0/2304.0), uf = vec2(clamp((vQ.x*0.5 + 0.5)*0.5, 0.002, 0.498), (820.0 + clamp(1.0 - vQ.y/1.6, 0.004, 0.996)*300.0)/2304.0);
  vec3 a = texture(uNear, un, -0.7).rgb, b = texture(uFar, uf, -0.7).rgb, ink = top ? a : b;
  vec3 c = lin(ink)*vec3(0.92, 0.90, 0.86); c *= 1.0 + (vnoise(vQ*190.0) - 0.5)*0.05;
  vec3 L = normalize(LAMP - vW); float nl = dot(n, L); vec2 l = seen(vW, nl > 0.0 ? n : -n);
  // thin paper lets some of the lamp through
  vec3 e = lampAt(vW)*(max(nl, 0.0)*l.x + max(-nl, 0.0)*0.22*vec3(1.0, 0.82, 0.60)) + uAmb*(0.72 + 0.28*n.z)*l.y;
  c *= 1.0 - 0.45*exp(-vQ.y*42.0);
  o = vec4(look(uLut, c*e*uLight.y), 1.0); }
