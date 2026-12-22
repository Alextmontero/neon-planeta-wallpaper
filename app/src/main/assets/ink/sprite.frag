in vec2 vUv; out vec4 o;
uniform sampler2D uTex; uniform vec4 uCell; uniform float uAlpha;
void main() { vec4 c = texture(uTex, uCell.xy + vUv * uCell.zw); float a = c.a * uAlpha; o = vec4(c.rgb * a, a); }
