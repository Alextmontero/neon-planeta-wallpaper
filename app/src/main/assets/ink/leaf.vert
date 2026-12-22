// A leaf floating on the pond: it rides the waves and leans with the slope under it.
layout(location = 0) in vec2 aUnit;
uniform vec4 uView; uniform vec4 uLeaf;  // world x, z, angle, size
uniform sampler2D uSim; uniform float uT, uLift;
out vec2 vUv;
void main() {
    vec2 q = (uLeaf.xy - W0) / WS, px = 2.5 / vec2(textureSize(uSim, 0));
    float h = textureLod(uSim, q, 0.0).r, gx = textureLod(uSim, q + vec2(px.x, 0), 0.0).r - textureLod(uSim, q - vec2(px.x, 0), 0.0).r;
    vec2 c = toScreen(uLeaf.xy); float s = persp(c.y);
    float a = uLeaf.z + clamp(gx * 0.10, -0.25, 0.25) + 0.035 * sin(uT * 0.9 + uLeaf.x);
    vec2 d = (aUnit - 0.5) * vec2(1.0, 0.667) * uLeaf.w * s; d = vec2(d.x * cos(a) - d.y * sin(a), d.x * sin(a) + d.y * cos(a));
    float bob = clamp(h * 2.4, -14.0, 14.0) * s * 0.6 + 1.6 * sin(uT * 1.1 + uLeaf.x * 0.01) * s;
    vUv = aUnit;
    gl_Position = vec4((c + d + vec2(0.0, uLift - bob)) * uView.xy + uView.zw, 0.0, 1.0);
}
