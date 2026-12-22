layout(location = 0) in vec2 aUnit; out vec2 vUv;
void main() { vUv = aUnit; gl_Position = vec4(aUnit * 2.0 - 1.0, 0.0, 1.0); }
