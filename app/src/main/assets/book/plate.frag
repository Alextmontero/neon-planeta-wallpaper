//SHADE
in vec2 vP; out vec4 o;
uniform sampler2D uNight, uDay, uRoom, uNear, uFar; uniform float uMix;
void main(){
  vec2 uv = vP/vec2(1440.0, 3088.0);
  vec3 a = unlog(texture(uNight, uv).rgb), b = unlog(texture(uDay, uv).rgb), s = texture(uRoom, uv).rgb;
  // what stays when something stands in the way of the lamp
  vec3 ra = a*s.r*vec3(0.62, 0.95, 1.85), rb = b*s.g*vec3(0.95, 1.0, 1.12);
  vec3 all = mix(a, b, uMix), room = min(mix(ra, rb, uMix), all);
  vec3 ray = vec3((vP.x - 720.0)/FOC, CE + (SPINE - vP.y)/FOC*SE, -SE + (SPINE - vP.y)/FOC*CE);
  vec3 w = EYE + ray*(-EYE.z/ray.z); float page = 0.0; vec3 ink = vec3(1.0);
  if (abs(w.x) < 1.0 && abs(w.y) < 1.6) {
    if (w.y < 0.0) ink = texture(uNear, vec2(w.x*0.5 + 0.5, -w.y/1.6*820.0/2304.0), -0.7).rgb;
    else ink = texture(uFar, vec2(clamp((w.x*0.5 + 0.5)*0.5, 0.002, 0.498), (820.0 + clamp(1.0 - w.y/1.6, 0.004, 0.996)*300.0)/2304.0)).rgb;
    ink = lin(ink)/vec3(0.80, 0.745, 0.64)*vec3(0.92, 0.90, 0.86); page = 1.0;
    ink *= 1.0 - 0.45*exp(-abs(w.y)*42.0);
  } else { w = EYE + ray*((-0.21 - EYE.z)/ray.z); }
  vec2 l = seen(w, vec3(0.0, 0.0, 1.0));
  vec3 c = (room*l.y + (all - room)*l.x)*ink;
  c *= 1.0 + page*(vnoise(w.xy*190.0) - 0.5)*0.05;
  o = vec4(look(uLut, c*uLight.y), 1.0); }
