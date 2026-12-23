// The thread: a strip that lies on the floor.
layout(location=0) in vec4 aP;        // x, y, z (metres), side
layout(location=1) in float aS;       // length along it
uniform vec4 uView; out vec4 vP; out float vS;
void main(){ vP = aP; vS = aS; gl_Position = vec4(vec2(720.0 + FOC*aP.x/aP.y, HOR + FOC*(EYE - aP.z)/aP.y)*uView.xy + uView.zw, 0.0, 1.0); }
