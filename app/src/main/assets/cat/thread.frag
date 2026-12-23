in vec4 vP; in float vS; out vec4 o;
uniform sampler2D uLampOn, uSunOn; uniform sampler3D uLut; uniform vec4 uLight; uniform vec3 uKeyDir;
void main(){
  float u = vP.w*2.2, e = fwidth(u), in_ = ss(1.0 + e*0.6, 1.0 - e*0.6, abs(u));
  float round_ = sqrt(max(1.0 - u*u, 0.0)), ply = 0.5 + 0.5*sin(vS*620.0 + u*2.2);
  vec3 c = mix(vec3(0.60, 0.040, 0.040), vec3(0.86, 0.120, 0.075), 0.3*ply + 0.7*vnoise(vec2(vS*38.0, 3.0)))*(0.62 + 0.40*ply);
  vec2 li = vec2(clamp(vP.x/0.92 + 0.5, 0.03, 0.97), clamp((5.60 - vP.y)/1.58, 0.03, 0.97));
  vec3 L = unlog(texture(uLampOn, li).rgb)*uLight.x + unlog(texture(uSunOn, li).rgb)*uLight.y; L /= 1.0 + 1.1*dot(L, vec3(0.3, 0.6, 0.1));      // in full sun it stays red
  float dark = 0.42*ss(2.2, 0.9, abs(u - 0.5));
  vec3 p = look(uLut, c*L*(0.60 + 0.70*round_));
  float a = in_ + dark*(1.0 - in_); o = vec4(p*in_ + vec3(0.05, 0.06, 0.09)*dark*(1.0 - in_), a);
}
