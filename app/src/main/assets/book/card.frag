//SHADE
in vec3 vW, vN, vUp, vSide; in vec2 vUv; in float vZ; out vec4 o;
uniform sampler2D uTex; uniform float uGlow, uBoth, uThick; uniform vec4 uAll, uUv, uBox;
vec2 gx, gy;
vec4 at(vec2 u){ return u.x < uAll.x || u.y < uAll.y || u.x > uAll.x + uAll.z || u.y > uAll.y + uAll.w ? vec4(0.0) : textureGrad(uTex, u, gx, gy); }
void main(){
  gx = dFdx(vUv)*0.75; gy = dFdy(vUv)*0.75; vec4 c = textureGrad(uTex, vUv, gx, gy);
  if (uGlow > 0.0) { if (c.a < 0.02) discard; o = vec4(look(uLut, lin(c.rgb/c.a)*uGlow*uLight.y)*c.a, c.a); return; }
  vec3 V = normalize(vW - EYE), n = normalize(vN); float f = dot(V, n); bool back = f > 0.0;
  // the card has a thickness: where the front is missing, the ray may still meet the cut edge behind it
  float dep = uThick/max(abs(f), 0.25);
  vec2 go = vec2(dot(V, normalize(vSide)), -dot(V, normalize(vUp)))*dep, k = uUv.zw/uBox.zw; float edge = 0.0;
  if (c.a < 0.99) for (int i = 1; i <= 3; i++) edge = max(edge, at(vUv + go*k*float(i)/3.0).a);
  float a = max(c.a, edge); if (a < 0.02) discard;
  vec3 col = back && uBoth < 0.5 ? vec3(0.80, 0.77, 0.70)*c.a : lin(c.rgb/max(c.a, 0.01))*c.a; col += vec3(0.86, 0.82, 0.73)*(a - c.a); col /= a; if (back) n = -n;
  vec2 g = vUv*2048.0; col *= 1.0 + (vnoise(g*0.42) - 0.5)*0.07 + (vnoise(g*0.09) - 0.5)*0.04;
  vec3 L = normalize(LAMP - vW); float nl = dot(n, L); vec2 l = seen(vW, nl > 0.0 ? n : -n);
  vec3 e = lampAt(vW)*(max(nl, 0.0)*l.x + max(-nl, 0.0)*0.10) + uAmb*(0.80 + 0.20*n.z)*l.y*mix(0.62, 1.0, ss(0.0, 0.30, vZ));
  o = vec4(look(uLut, vivid(col*e*uLight.y))*a, a); }
