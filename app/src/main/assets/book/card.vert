uniform vec4 uView, uBox, uMove, uUv; uniform vec3 uO, uD, uC; uniform vec2 uPin; uniform float uFlex, uDark, uAir;
// a flat piece of card: where it is glued, its way to the right and its way up; uFlex bends it back towards its tip
out vec3 vW, vN, vUp, vSide; out vec2 vUv; out float vZ;
void main(){
  float k = float(gl_VertexID/2)/8.0; vec2 q = vec2(gl_VertexID % 2 == 0 ? 0.0 : 1.0, k);
  vec2 p = uBox.xy + q*uBox.zw; vUv = uUv.xy + vec2(q.x, 1.0 - q.y)*uUv.zw;
  vec2 r = (p - uPin)*uMove.w; float c = cos(uMove.z), s = sin(uMove.z); p = uPin + vec2(r.x*c - r.y*s, r.x*s + r.y*c) + uMove.xy;
  vec3 n = normalize(cross(uD, uC)); float h = max(uBox.y + uBox.w, 0.05), b = uFlex*p.y/h;
  vW = uO + uD*p.x + uC*p.y - n*b*p.y*0.5; vN = normalize(n + normalize(uC)*b);
  vUp = normalize(uC)*c - normalize(uD)*s; vSide = normalize(uD)*c + normalize(uC)*s; vZ = vW.z;
  vW += vN*uAir; vW.z = max(vW.z, 0.002);
  if (uDark > 0.5) gl_Position = lampClip(vW); else gl_Position = clip(vW, uView); }
