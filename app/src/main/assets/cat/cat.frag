// The cat as a painter would do it: broad dabs of the brush that follow the lie of the coat, each with its own tone
// and its own idea of where the light comes from. A few thin layers further out break the outline into brush ends.
in vec3 vR; in vec3 vN; in vec3 vT; in vec3 vW; in vec4 vF; in float vH; in vec3 vC; out vec4 o;
uniform sampler3D uLut; uniform sampler2DShadow uShade;
uniform float uShells; uniform float uShut; uniform mat4 uSun; uniform int uDepthOnly;
uniform vec2 uCut; uniform vec3 uKeyDir, uKey, uSky, uGround, uRim, uRimDir;
//COAT
float lit(vec3 w, vec3 n){
  vec4 s = uSun*vec4(w + n*0.006, 1.0); vec3 p = s.xyz*0.5 + 0.5; float a = 0.0;
  for (int i = 0; i < 6; i++) { float t = float(i)*2.4 + 0.6; a += texture(uShade, vec3(p.xy + vec2(cos(t), sin(t))*sqrt((float(i) + 0.5)/6.0)*0.013, min(p.z - 0.012, 0.999))); }
  return a/6.0;
}
// strokes: cells drawn out along the coat, each with three numbers of its own; they run into each other at the edges
vec3 dabs(vec3 p, vec3 c, float f, float along, float sharp){
  vec3 g = p*f; g -= c*dot(g, c)*along;
  vec3 i = floor(g - 0.5), q = g - i, sum = vec3(0.0); float w = 0.0;
  for (int k = 0; k < 8; k++) {
    vec3 e = vec3(float(k & 1), float((k >> 1) & 1), float(k >> 2)), h = hash3(i + e), d = q - e - 0.15 - h.zxy*0.70;
    float a = exp(-dot(d, d)*sharp); sum += hash3(i + e + 17.0)*a; w += a; }
  return sum/max(w, 1e-5);
}
void main(){
  if (uDepthOnly == 1) { o = vec4(1.0); return; }
  if (vW.y < uCut.x && vW.y > uCut.y) discard;      // that part is under the rug
  vec3 N = normalize(vN), V = normalize(vec3(0.0, 0.0, 2.45) - vW), c = normalize(vC + 1e-4);
  float a = 1.0, len = vF.x, face = ss(17.5, 20.0, vR.x)*ss(24.0, 26.0, vR.z), fres = 1.0 - abs(dot(N, V));
  if (uShells > 0.5) {
    if (len < 0.10 || fres < 0.30) discard;      // only the outline needs them
    vec3 r = dabs(vR, c, 1.9, 0.80, 9.0);
    a = ss(vH - 0.10, vH + 0.22, r.x*1.35 - 0.05)*ss(0.30, 0.55, fres)*ss(0.10, 0.25, len); if (a < 0.03) discard;
  }
  vec3 big = dabs(vR, c, mix(0.50, 0.90, face), 0.62, 9.0), fine = dabs(vR + 5.0, c, mix(1.25, 2.1, face), 0.76, 9.0);
  vec3 lean = (big - 0.5)*0.80 + (fine - 0.5)*0.55;
  vec3 h = (vR - HEAD)/1.30;
  float white; vec3 col = coat(vR + (fine - 0.5)*mix(0.95, 0.45, face) + (big - 0.5)*mix(0.7, 0.25, face), vF, white);
  // no two strokes come out of the same pot
  col *= 1.0 + (big.x - 0.5)*0.34 + (fine.y - 0.5)*0.24;
  col = max(mix(vec3(dot(col, vec3(0.3, 0.6, 0.1))), col, 1.12 + (big.y - 0.5)*0.5), 0.0); col *= 1.0 + (fine.z - 0.5)*vec3(0.10, 0.0, -0.22);
  float nose = 1.0 - ss(0.33, 0.42, length((h - vec3(4.02, 0.0, -0.42))*vec3(0.70, 0.82, 1.25)));
  float mouth = (ss(0.12, 0.03, abs(h.y))*ss(-0.72, -0.92, h.z)*ss(-1.55, -1.40, h.z) + ss(0.11, 0.02, abs(h.z + 1.55 + 0.24*cos(abs(h.y)*2.6)))*ss(1.25, 0.9, abs(h.y)))*ss(2.7, 3.1, h.x);
  float lid = 1.0 - ss(1.12, 1.21, length(vec3(h.x - 2.20, abs(h.y) - 1.64, h.z - 0.42)));
  col = mix(col, uCoat[3]*vec3(1.25, 0.95, 0.92), nose); col = mix(col, vec3(0.045, 0.020, 0.018), clamp(mouth*0.80 + lid*0.92*(1.0 - 0.9*uShut), 0.0, 1.0));
  vec3 M = normalize(N + lean*(1.0 - 0.75*max(nose, lid))*mix(0.62, 0.40, face));
  float sh = lit(vW, N), nl = dot(M, uKeyDir), ao = mix(vF.y, 1.0, 0.25);
  // the light is laid on in few, clear tones that melt into each other
  float x = clamp((nl + 0.28)/1.28, 0.0, 1.0); x = mix(x, 0.55*ss(0.10, 0.34, x) + 0.45*ss(0.48, 0.78, x), 0.62);
  float key = x*mix(0.04, 1.0, sh);
  vec3 L = uKey*key*1.10 + mix(uGround, uSky*vec3(0.92, 1.0, 1.22), M.z*0.5 + 0.5)*ao*1.02;
  // where light turns to shade the colour glows
  float turn_ = ss(0.02, 0.26, key)*ss(0.72, 0.34, key);
  vec3 p = col*L*mix(vec3(1.0), vec3(1.22, 0.96, 0.78), turn_*0.75);
  float rim = ss(0.52, 0.86, 1.0 - dot(M, V))*clamp(dot(N, uRimDir)*0.8 + 0.40, 0.0, 1.0);
  p += uRim*(col*1.1 + 0.05)*rim*ao*1.15;
  p += uKey*nose*ss(0.90, 0.97, dot(N, normalize(uKeyDir + V)))*0.16;
  o = vec4(look(uLut, p)*a, a);
}
