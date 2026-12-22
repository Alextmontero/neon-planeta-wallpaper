// A soft dark edge under something that lies on the floor.
in vec2 vP; in vec2 vQ; out vec4 o; uniform vec4 uEdge;   // half width, far, near, spread (metres)
void main(){
  float Y = FOC*EYE/(vP.y - HOR), X = (vP.x - 720.0)*Y/FOC;
  vec2 d = vec2(abs(X) - uEdge.x, max(uEdge.z - Y, Y - uEdge.y));
  float r = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0);
  o = vec4(0.0, 0.0, 0.0, 0.55*exp(-max(r, 0.0)/uEdge.w));
}
