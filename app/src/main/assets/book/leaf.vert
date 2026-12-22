uniform vec4 uView; uniform vec3 uS; uniform float uDark; out vec3 vW, vN; out vec2 vQ;
void main(){
  float d = float(gl_VertexID/2)/40.0*1.6, x = gl_VertexID % 2 == 0 ? -1.0 : 1.0; vec3 s = sheet(uS, x, d);
  vW = vec3(x, s.xy); vN = vec3(0.0, sin(s.z), cos(s.z)); vQ = vec2(x, d); vW.z += 0.004;
  if (uDark > 0.5) gl_Position = lampClip(vW); else gl_Position = clip(vW, uView); }
