layout(location = 0) in vec2 aUnit;
layout(location = 1) in vec4 aDrop;      // x, y, vx, vy
layout(location = 2) in vec2 aSize;      // radius, alpha
uniform vec4 uView;
out vec2 vQ; out float vAl;
void main() {
    float sp = length(aDrop.zw); vec2 d = sp > 1.0 ? aDrop.zw / sp : vec2(0, 1), n = vec2(-d.y, d.x);
    float st = 1.0 + min(sp / 1100.0, 1.6);
    vQ = aUnit * 2.0 - 1.0; vAl = aSize.y;
    vec2 p = aDrop.xy + d * vQ.y * aSize.x * st + n * vQ.x * aSize.x / sqrt(st);
    gl_Position = vec4(p * uView.xy + uView.zw, 0.0, 1.0);
}
