// A rectangle in design space, optionally turned around a pivot.
layout(location = 0) in vec2 aUnit;
uniform vec4 uView;                      // clip = p * xy + zw
uniform vec4 uRect;                      // x, y, w, h
uniform vec4 uTurn;                      // pivot x, y, cos, sin
out vec2 vUv; out vec2 vP;
void main() {
    vec2 p = uRect.xy + aUnit * uRect.zw, d = p - uTurn.xy;
    p = uTurn.xy + vec2(d.x * uTurn.z - d.y * uTurn.w, d.x * uTurn.w + d.y * uTurn.z);
    vUv = aUnit; vP = p;
    gl_Position = vec4(p * uView.xy + uView.zw, 0.0, 1.0);
}
