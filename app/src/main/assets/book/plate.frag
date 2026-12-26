//SHADE
in vec2 vP; out vec4 o;
uniform sampler2D uNight, uDay, uRoom, uLeft, uRight; uniform float uMix;
void main(){
  vec2 uv = vP/vec2(1440.0, 3088.0);
  vec3 a = unlog(texture(uNight, uv).rgb), b = unlog(texture(uDay, uv).rgb), s = texture(uRoom, uv).rgb;
  // what stays when something stands in the way of the lamp
  vec3 ra = a*s.r*vec3(0.62, 0.95, 1.85), rb = b*s.g*vec3(1.0, 1.0, 1.05);
  vec3 all = mix(a, b, uMix), room = min(mix(ra, rb, uMix), all);
  float q = (MID - vP.y)/FOC; vec3 ray = vec3((vP.x - 720.0)/FOC, CE + q*SE, -SE + q*CE);
  vec3 w = EYE + ray*(-EYE.z/ray.z), ink = vec3(1.0); float page = 0.0;
  vec2 u = vec2((w.x*0.5 + 0.5)*1440.0, (Y1 - w.y)/(Y1 - Y0)*900.0)/2048.0, nx = dFdx(u)*0.62, ny = dFdy(u)*0.62;
  if (abs(w.x) < 1.0 && w.y > Y0 && w.y < Y1) {
    u = print(w.xy); ink = w.x < 0.0 ? textureGrad(uLeft, u, nx, ny).rgb : textureGrad(uRight, u, nx, ny).rgb;
    ink = lin(ink)/vec3(0.80, 0.745, 0.64)*vec3(0.92, 0.90, 0.86); page = 1.0;
    ink = mix(ink, vec3(1.0), ss(3.0, 5.0, b.r/max(b.g, 1e-4)));      // the ribbon is not printed on
    ink *= 1.0 - 0.40*exp(-abs(w.x)*42.0);
  } else { w = EYE + ray*((-0.21 - EYE.z)/ray.z); }
  vec2 l = seen(w, vec3(0.0, 0.0, 1.0));
  vec3 c = (room*l.y + (all - room)*l.x)*ink;
  c *= 1.0 + page*(vnoise(w.xy*190.0) - 0.5)*0.05;
  o = vec4(look(uLut, mix(c, vivid(c), max(page, 0.3))*uLight.y), 1.0); }
