in vec2 vQ; in float vAl; out vec4 o;
void main() {
    float r = length(vQ), a = 1.0 - smoothstep(0.86, 1.0, r);
    vec3 c = mix(vec3(0.97, 0.95, 0.91), vec3(0.56, 0.50, 0.45), smoothstep(0.15, 0.95, vQ.y * 0.55 + r * 0.55));
    c = mix(c, vec3(0.27, 0.235, 0.205), smoothstep(0.74, 0.96, r) * 0.55);
    c = mix(c, vec3(1.0, 0.99, 0.96), 1.0 - smoothstep(0.08, 0.36, length(vQ - vec2(-0.25, -0.35))));
    a *= vAl; o = vec4(c * a, a);
}
