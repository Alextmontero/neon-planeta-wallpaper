// The room, lit by the lamp and by the window.
in vec2 vP; in vec2 vQ; out vec4 o;
uniform sampler2D uNight, uDay, uMask;      // mask: wall, floor, shelves; the skirting is wall and floor at once
uniform vec3 uWall, uFloor, uWood;            // how the paint of each differs from the one in the picture
 uniform sampler3D uLut; uniform float uT; uniform vec4 uLight;   // lamp, daylight, leaves, unused
void main(){
  vec2 uv = vP/vec2(1440.0, 3088.0);
  vec3 N = unlog(texture(uNight, uv).rgb), D = unlog(texture(uDay, uv).rgb);
  vec3 m = texture(uMask, uv).rgb, tint = mix(vec3(1.0), uWall, m.r*(1.0 - m.g))*mix(vec3(1.0), uFloor, m.g*(1.0 - m.r))*mix(vec3(1.0), uWood, m.b);
  float lf = vnoise(vP*0.0050 + vec2(sin(uT*0.31)*0.35 + uT*0.02, cos(uT*0.23)*0.25))*0.6 + vnoise(vP*0.012 + vec2(sin(uT*0.57)*0.5, uT*0.05))*0.4;
  // leaves outside the window move in the patches of sun, not in the shade
  float sun = ss(0.13, 0.30, D.r);
  D *= mix(1.0, 0.80 + 0.30*ss(0.22, 0.74, lf), uLight.z*sun);
  o = vec4(look(uLut, (N*uLight.x + D*uLight.y)*tint) + (hash(vP + fract(uT)*91.0) - 0.5)*0.010, 1.0);
}
