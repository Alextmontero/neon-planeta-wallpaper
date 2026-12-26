//SHADE
in vec3 vW, vN; in vec2 vQ; out vec4 o; uniform sampler2D uCur, uNext;
void main(){
  vec3 V = normalize(EYE - vW), n = normalize(vN); bool top = dot(n, V) > 0.0; if (!top) n = -n;
  // the front is the right page of the spread that goes, the back the left page of the one that comes
  vec3 a = texture(uCur, print(vec2(vQ.x, vQ.y)), -0.5).rgb, b = texture(uNext, print(vec2(-vQ.x, vQ.y)), -0.5).rgb;
  vec3 c = lin(top ? a : b)*vec3(0.92, 0.90, 0.86); c *= 1.0 + (vnoise(vQ*190.0) - 0.5)*0.05;
  vec3 L = normalize(LAMP - vW); float nl = dot(n, L); vec2 l = seen(vW, nl > 0.0 ? n : -n);
  vec3 e = lampAt(vW)*(max(nl, 0.0)*l.x + max(-nl, 0.0)*0.12*vec3(1.0, 0.82, 0.60)) + uAmb*(0.72 + 0.28*n.z)*l.y;
  c *= 1.0 - 0.45*exp(-vQ.x*42.0);
  o = vec4(look(uLut, vivid(c*e*uLight.y)), 1.0); }
