in vec2 vP; in vec4 vI; in vec2 vR; out vec4 o;
void main(){
  vec2 d = vI.zw - vI.xy; float k = clamp(dot(vP - vI.xy, d)/max(dot(d, d), 0.001), 0.0, 1.0), r = length(vP - vI.xy - d*k)/vR.x;
  float a = ss(1.25, 0.70, r)*vR.y; o = vec4(a, a, 0.0, 0.0);
}
