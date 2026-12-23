layout(location=0) in vec2 aP;
uniform vec4 uView, uRect; uniform float uDepth; out vec2 vP; out vec2 vQ;
void main(){ vQ = aP; vP = uRect.xy + aP*uRect.zw; gl_Position = vec4(vP*uView.xy + uView.zw, uDepth, 1.0); }
