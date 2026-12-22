// What a running drop or a finger clears: a capsule from one point to the next.
layout(location=0) in vec2 aP;
layout(location=1) in vec4 aI;        // from, to
layout(location=2) in vec2 aR;        // half width, strength
uniform vec4 uView;
out vec2 vP; out vec4 vI; out vec2 vR;
void main(){
  vec2 d = aI.zw - aI.xy; float l = length(d); vec2 t = l > 0.001 ? d/l : vec2(0.0, 1.0), n = vec2(-t.y, t.x);
  float R = aR.x*1.35; vec2 p = mix(aI.xy - t*R, aI.zw + t*R, aP.y) + n*(aP.x*2.0 - 1.0)*R;
  vP = p; vI = aI; vR = aR; gl_Position = vec4(p*uView.xy + uView.zw, 0.0, 1.0);
}
