// A drop is a lens: through it the whole street is seen upside down, small and sharp.
in vec2 vQ; in vec4 vI; in vec2 vS; in vec2 vP; out vec4 o;
uniform sampler2D uLights, uSky; uniform sampler3D uLut; uniform vec4 uMix; uniform vec3 uTint;
void main(){
  float L = clamp(vI.w, 0.0, 1.0), R = vI.z;
  // no two alike: a wavering outline, narrower at the top when it runs
  float an = atan(vQ.y, vQ.x); vec2 q = vQ; q.x /= 1.0 - 0.42*L*ss(0.35, -1.0, q.y); 
  float wav = 1.0 + (0.055*sin(an*2.0 + vS.y*40.0) + 0.040*sin(an*3.0 + vS.y*91.0) + 0.02*sin(an*5.0 + vS.y*17.0))*(1.0 - 0.6*L);
  float d = length(q)/wav, px = 1.4/R; float a = ss(1.0 + px, 1.0 - px, d); if (a < 0.004) discard;
  d = min(d, 1.0);
  // flat on top and steep at the edge, as water stands on glass
  float z = pow(1.0 - pow(d, 2.6), 0.5); vec2 n = q/max(length(q), 0.001)*pow(d, 1.7);
  vec2 uv = vec2(vP.x/1440.0*0.35 + 0.325, 0.50) - n*vec2(0.62, 0.46); uv.y += 0.06;
  vec3 b = unlog(texture(uSky, uv).rgb), c = unlog(texture(uLights, uv).rgb)*uMix.x*1.25 + b*uTint*uMix.y*1.3 + b*uMix.z*1.4;
  c *= mix(1.0, 0.10, pow(d, 5.0))*mix(0.72, 1.15, ss(-0.9, 0.9, q.y));
  vec3 s = look(uLut, c);
  // light from the room on its shoulder, and light gathered at the foot
  float hl = ss(0.30, 0.05, length((q - vec2(-0.34, -0.46))*vec2(1.0, 1.35)))*(0.35 + 0.35*uMix.y), ft = ss(0.55, 0.95, d)*ss(0.25, 0.95, q.y)*ss(1.0, 0.90, d);
  s += hl*vec3(0.80, 0.88, 1.0)*0.75 + ft*(s*0.8 + 0.16);
  o = vec4(clamp(s, 0.0, 1.0)*a, a);
}
