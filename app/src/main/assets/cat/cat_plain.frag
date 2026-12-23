// The cat for a graphics chip that does not take the full coat: same fur, simpler markings, no shadow on itself.
in vec3 vR; in vec3 vN; in vec3 vT; in vec3 vW; in vec4 vF; in float vH; in vec3 vC; out vec4 o;
uniform sampler3D uLut; uniform float uShells; uniform int uDepthOnly;
uniform vec2 uCut; uniform vec3 uKeyDir, uKey, uSky, uGround; uniform vec3 uCoat[4]; uniform vec4 uMark;
void main(){
  if (uDepthOnly == 1) { o = vec4(1.0); return; }
  if (vW.y < uCut.x && vW.y > uCut.y) discard;      // that part is under the rug
  vec3 N = normalize(vN); float a = 1.0;
  if (uShells > 0.5) {
    if (vF.x < 0.012) discard;
    vec3 g = vR*4.6, f = fract(g), k = hash3(floor(g));
    float top = 0.5 + 0.5*k.y, r = 0.60*(1.0 - 0.72*vH/top);
    a = ss(r, r*0.45, length(f - 0.5 - (k - 0.5)*0.42))*ss(top + 0.05, top - 0.05, vH);
    if (a < 0.03) discard;
  }
  float s = ss(0.1, 0.8, sin(vR.x*1.42 + vR.z*0.2))*ss(11.5, 15.0, vR.z)*uMark.x;
  float w = max(ss(3.9, 3.0, vR.z), ss(2.9, 1.7, abs(vR.y))*ss(12.5, 14.5, vR.x)*ss(28.5, 26.5, vR.z))*uMark.y;
  vec3 c = mix(mix(uCoat[0], uCoat[1], clamp(s, 0.0, 1.0)), uCoat[2], clamp(w, 0.0, 1.0)); c = mix(c, uCoat[3], vF.z*0.85);
  float d = clamp((dot(N, uKeyDir) + 0.35)/1.35, 0.0, 1.0);
  c *= mix(0.55, 1.15, vH)*(uKey*d*0.85 + mix(uGround, uSky, N.z*0.5 + 0.5)*vF.y);
  o = vec4(look(uLut, c)*a, a);
}
