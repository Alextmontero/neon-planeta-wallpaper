// Cars going by: each lamp is a disc of the lens; its reflection, a long smear on the wet road.
layout(location=0) in vec2 aP;
layout(location=1) in vec4 aI;        // centre, half width, half height
layout(location=2) in vec4 aC;        // colour, softness
uniform vec4 uView;
out vec2 vQ; out vec4 vC;
void main(){ vQ = aP*2.0 - 1.0; vC = aC; gl_Position = vec4((aI.xy + vQ*aI.zw)*uView.xy + uView.zw, 0.0, 1.0); }
