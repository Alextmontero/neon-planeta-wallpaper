// only what stands between the lamp and the rest
in vec2 vUv; out vec4 o; uniform sampler2D uTex;
void main(){ if (texture(uTex, vUv).a < 0.5) discard; o = vec4(1.0); }
