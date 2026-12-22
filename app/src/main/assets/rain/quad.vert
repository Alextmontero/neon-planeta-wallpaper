layout(location=0) in vec2 aP;
uniform vec4 uView;   // scale.xy, offset.zw : design units -> clip
uniform vec4 uRect;   // x, y, w, h in design units
out vec2 vP;          // design position
out vec2 vQ;          // 0..1 inside the rectangle
void main(){ vQ = aP; vP = uRect.xy + aP * uRect.zw; gl_Position = vec4(vP * uView.xy + uView.zw, 0.0, 1.0); }
