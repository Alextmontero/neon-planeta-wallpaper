// Light standing in the air: slanting shafts from the window by day, the warm breath of the lamp by night.
in vec2 vP; in vec2 vQ; out vec4 o; uniform float uT; uniform vec4 uLight;   // lamp, daylight, life, unused
void main(){
  vec2 d = vec2(0.729, 0.684); float along = dot(vP, d), across = dot(vP, vec2(-d.y, d.x));
  float t = uT*uLight.z;
  float s = vnoise(vec2(across*0.0050 + t*0.012, 3.0 + t*0.02))*0.65 + vnoise(vec2(across*0.0135 - t*0.017, 9.0 + t*0.03))*0.35;
  s = ss(0.38, 0.78, s)*ss(-760.0, -200.0, across)*ss(1500.0, 700.0, across)*ss(3000.0, 500.0, along)*(0.80 + 0.40*vnoise(vP*0.0032 + vec2(t*0.05, -t*0.03)));
  float g = exp(-dot((vP - vec2(-120.0, 760.0))*vec2(0.00135, 0.00100), (vP - vec2(-120.0, 760.0))*vec2(0.00135, 0.00100)));
  vec3 c = vec3(1.0, 0.80, 0.50)*s*0.145*uLight.y + vec3(1.0, 0.56, 0.24)*g*0.130*uLight.x;
  o = vec4(c + (hash(vP) - 0.5)*0.006*step(0.004, c.r), 0.0);
}
