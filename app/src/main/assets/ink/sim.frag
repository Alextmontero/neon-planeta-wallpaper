// Second half: gravity pulls the surface level, tension makes short ripples run ahead of the long ones as on
// real water, viscosity rubs the finest ones out. Stable for uDt < 2 / (c * sqrt(5.4 + 28.5 * tension)).
in vec2 vUv; out vec4 o;
uniform sampler2D uS;
uniform float uDt, uC2, uB, uNu;
uniform int uN; uniform vec4 uHit[12];   // cell x, cell y, radius, push
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy), top = textureSize(uS, 0) - 1; vec4 s = texelFetch(uS, p, 0);
    if (s.b <= 0.0) { o = vec4(0.0); return; }
    float bi = 0.0, vis = 0.0;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        if (i == 0 && j == 0) continue;
        vec4 n = texelFetch(uS, clamp(p + ivec2(i, j), ivec2(0), top), 0);
        if (n.b > 0.0) { float k = (i == 0 || j == 0) ? 0.66667 : 0.16667; bi += (n.a - s.a) * k; vis += (n.g - s.g) * k; }
    }
    float v = s.g + uDt * (uC2 * s.a - uB * bi + uNu * vis);
    for (int i = 0; i < uN; i++) {
        vec2 q = (vec2(p) + 0.5 - uHit[i].xy) / uHit[i].z; float r = dot(q, q);
        if (r < 9.0) v += uHit[i].w * (1.0 - r) * exp(-r);                 // pushes down in the middle, up around it
    }
    v = clamp(v * exp(-uDt * s.b), -6000.0, 6000.0);
    o = vec4(clamp(s.r + uDt * v, -60.0, 60.0), v, s.b, 0.0);
}
