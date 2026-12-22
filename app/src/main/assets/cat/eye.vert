layout(location=0) in vec3 aPos;      // unit sphere, head axes (x forward, y left, z up)
uniform vec4 uView; uniform vec4 uBone[96]; uniform vec4 uAt;   // centre in the standing pose, radius
out vec3 vS; out vec3 vN; out vec3 vW;
void main(){
  vec4 p = vec4(uAt.xyz + aPos*uAt.w, 1.0); vec4 a = uBone[18], b = uBone[19], c = uBone[20];
  vec3 w = vec3(dot(a, p), dot(b, p), dot(c, p)); vN = normalize(vec3(dot(a.xyz, aPos), dot(b.xyz, aPos), dot(c.xyz, aPos))); vS = aPos; vW = w;
  vec2 q = vec2(720.0 + FOC*w.x/w.y, HOR + FOC*(EYE - w.z)/w.y)*uView.xy + uView.zw;
  gl_Position = vec4(q, clamp((w.y - 4.4)/1.8*2.0 - 1.0, -1.0, 1.0), 1.0);
}
