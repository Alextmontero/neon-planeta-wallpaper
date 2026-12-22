// The pine: held at the trunk (off the left edge); branches ride the gusts, needles shiver.
in vec2 vUv; in vec2 vP; out vec4 o;
uniform sampler2D uTex;
uniform vec4 uRect;
uniform float uT, uWind;
void main() {
    float r = pow(clamp(vP.x / 430.0, 0.0, 1.0), 1.35);
    float g = gust(vP.x, uT), row = vP.y * 0.0065;
    float b = (g - 0.45) * 20.0 + 3.0 * sin(uT * 1.15 + row) * (0.5 + g);
    float s = 1.5 * sin(uT * 3.7 + vP.x * 0.045 + vP.y * 0.031) * g;
    vec2 d = vec2(b * 0.28 + s * 0.5, b + s) * r * uWind;
    vec4 c = texture(uTex, vUv - d / uRect.zw);
    o = vec4(c.rgb * c.a, c.a);
}
