in vec2 vUv; out vec4 o;
uniform sampler2D uTex; uniform vec4 uCell; uniform float uShade;
void main() {
    vec2 uv = uShade > 0.5 ? vec2(vUv.x, 1.0 - vUv.y) : vUv;
    vec4 c = textureLod(uTex, uCell.xy + uv * uCell.zw, uShade * 1.6);
    vec3 k = mix(c.rgb, vec3(0.20, 0.17, 0.15), uShade); float a = c.a * mix(1.0, 0.40, uShade); o = vec4(k * a, a);
}
