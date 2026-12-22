layout(location=0) in vec2 aP; uniform vec4 uView; out vec2 vP;
void main(){ vP = aP*vec2(1440.0, 3088.0); gl_Position = vec4(vP*uView.xy + uView.zw, 0.0, 1.0); }
