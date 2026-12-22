// The room, lit by the lamp and by the window.
in vec2 vP; in vec2 vQ; out vec4 o;
uniform sampler2D uNight, uDay; uniform sampler3D uLut; uniform float uT; uniform vec4 uLight;   // lamp, daylight, leaves, unused
void main(){
  vec2 uv = vP/vec2(1440.0, 3088.0);
  vec3 N = unlog(texture(uNight, uv).rgb), D = unlog(texture(uDay, uv).rgb);
  float lf = vnoise(vP*0.0050 + vec2(sin(uT*0.31)*0.35 + uT*0.02, cos(uT*0.23)*0.25))*0.6 + vnoise(vP*0.012 + vec2(sin(uT*0.57)*0.5, uT*0.05))*0.4;
  // leaves outside the window move in the patches of sun, not in the shade
  float sun = smoothstep(0.13, 0.30, D.r);
  D *= mix(1.0, 0.80 + 0.30*smoothstep(0.22, 0.74, lf), uLight.z*sun);
  o = vec4(look(uLut, N*uLight.x + D*uLight.y) + (hash(vP + fract(uT)*91.0) - 0.5)*0.010, 1.0);
}
