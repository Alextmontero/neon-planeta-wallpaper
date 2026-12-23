in float vA; in float vY; uniform vec2 uCut; out vec4 o; uniform vec3 uCol; void main(){ if (vY < uCut.x && vY > uCut.y) discard; o = vec4(uCol*vA, vA)*0.75; }
