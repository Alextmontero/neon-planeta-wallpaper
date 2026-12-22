layout(location=0) in vec2 aP;
layout(location=1) in vec4 aI;        // x, y, radius, how long
layout(location=2) in vec2 aS;        // lean, seed
uniform vec4 uView;
out vec2 vQ; out vec4 vI; out vec2 vS; out vec2 vP;
void main(){
  vec2 q = aP*2.0 - 1.0; float L = aI.w; vec2 r = aI.z*vec2(1.0 - 0.22*L, 1.0 + 0.85*max(L, 0.0) + 0.45*min(L, 0.0))*1.12;
  vec2 d = q*r; d.y -= aI.z*0.55*max(L, 0.0); d.x += -aS.x*d.y*0.9;       // the tail stays behind
  vQ = q*1.12; vI = aI; vS = aS; vP = aI.xy + d; gl_Position = vec4(vP*uView.xy + uView.zw, 0.0, 1.0);
}
