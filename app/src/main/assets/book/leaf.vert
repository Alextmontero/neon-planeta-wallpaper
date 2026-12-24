uniform vec4 uView; uniform vec3 uS; uniform float uDark; out vec3 vW, vN; out vec2 vQ;
void main(){
  float d = float(gl_VertexID/2)/40.0, v = gl_VertexID % 2 == 0 ? 0.0 : 1.0; vec3 s = sheet(uS, v, d);
  vW = vec3(s.x, mix(Y0, Y1, v), s.y); vN = vec3(-sin(s.z), 0.0, cos(s.z)); vQ = vec2(d, vW.y); vW.z += 0.004;
  if (uDark > 0.5) gl_Position = lampClip(vW); else gl_Position = clip(vW, uView); }
