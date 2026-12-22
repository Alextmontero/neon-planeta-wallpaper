// First half of a step: curvature of the surface. Land neighbours count as level with the cell, which makes the
// operator symmetric, so applying it twice (surface tension) can only take energy out, never put it in.
in vec2 vUv; out vec4 o;
uniform sampler2D uS;
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy), top = textureSize(uS, 0) - 1; vec4 s = texelFetch(uS, p, 0);
    if (s.b <= 0.0) { o = s; return; }
    float l = 0.0;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        if (i == 0 && j == 0) continue;
        vec4 n = texelFetch(uS, clamp(p + ivec2(i, j), ivec2(0), top), 0);
        if (n.b > 0.0) l += (n.r - s.r) * (i == 0 || j == 0 ? 0.66667 : 0.16667);
    }
    o = vec4(s.rgb, l);
}
