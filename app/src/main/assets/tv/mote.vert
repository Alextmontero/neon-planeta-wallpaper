// Dust in the lamp light: x, y, size, brightness per speck
layout(location=0) in vec2 aP;
layout(location=1) in vec4 aI;
uniform vec4 uView;
out vec2 vQ; out float vA;
void main(){ vQ = aP*2.0 - 1.0; vA = aI.w; gl_Position = vec4((aI.xy + vQ*aI.z)*uView.xy + uView.zw, 0.0, 1.0); }
