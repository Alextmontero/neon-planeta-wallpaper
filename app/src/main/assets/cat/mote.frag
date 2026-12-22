in vec2 vQ; in float vA; out vec4 o; uniform vec3 uCol;
void main(){ float d = dot(vQ, vQ); float a = exp(-d*3.2)*(1.0 - smoothstep(0.7, 1.0, d))*vA; o = vec4(uCol*a, 0.0); }
