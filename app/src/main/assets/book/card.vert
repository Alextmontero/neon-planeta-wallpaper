uniform vec4 uView, uBox, uMove, uUv; uniform vec3 uS; uniform vec4 uHow; uniform vec2 uPin; uniform float uDark, uAir;
// uHow: distance from the spine, angle from the page, extra bend towards the tip, 1 on the far page / -1 on the near one
out vec3 vW, vN, vUp; out vec2 vUv; out float vZ;
void main(){
  float k = float(gl_VertexID/2)/8.0; vec2 q = vec2(gl_VertexID % 2 == 0 ? 0.0 : 1.0, k);
  vec2 p = uBox.xy + q*uBox.zw; vUv = uUv.xy + vec2(q.x, 1.0 - q.y)*uUv.zw;
  vec2 r = (p - uPin)*uMove.w; float c = cos(uMove.z), s = sin(uMove.z); p = uPin + vec2(r.x*c - r.y*s, r.x*s + r.y*c) + uMove.xy;
  vec3 b = sheet(uS, clamp(p.x, -1.0, 1.0), uHow.x);
  float t0 = b.z - uHow.w*uHow.y, h = max(uBox.y + uBox.w, 0.05), bend = uHow.z*p.y/h, t = t0 + bend*0.5;
  vec2 d = vec2(-cos(t), sin(t)); vW = vec3(p.x, b.xy + d*p.y); t = t0 + bend; vUp = vec3(0.0, -cos(t), sin(t)); vN = vec3(0.0, -sin(t), -cos(t)); vZ = p.y;
  vW += vN*uAir; vW.z = max(vW.z, 0.002);
  if (uDark > 0.5) gl_Position = lampClip(vW); else gl_Position = clip(vW, uView); }
