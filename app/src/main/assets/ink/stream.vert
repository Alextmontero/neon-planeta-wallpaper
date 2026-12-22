layout(location = 0) in vec4 aPos;       // x, y, across (-1..1), age
layout(location = 1) in vec3 aMat;       // birth time, flow, speed
uniform vec4 uView;
out vec4 vA; out vec3 vM;
void main() { vA = aPos; vM = aMat; gl_Position = vec4(aPos.xy * uView.xy + uView.zw, 0.0, 1.0); }
