in vec3 vR; in vec3 vN; in vec3 vT; in vec3 vW; in vec4 vF; in float vH; in vec3 vC; out vec4 o;
uniform sampler3D uLut; uniform sampler2DShadow uShade;
uniform float uShells; uniform float uShut; uniform mat4 uSun; uniform int uDepthOnly;
uniform vec3 uKeyDir, uKey, uSky, uGround, uRim, uRimDir;
//COAT
float lit(vec3 w, vec3 n){
  vec4 s = uSun*vec4(w + n*0.006, 1.0); vec3 p = s.xyz*0.5 + 0.5; float a = 0.0;
  for (int i = 0; i < 6; i++) { float t = float(i)*2.4 + 0.6; a += texture(uShade, vec3(p.xy + vec2(cos(t), sin(t))*sqrt((float(i) + 0.5)/6.0)*0.011, min(p.z - 0.010, 0.999))); }
  return a/6.0;
}
void main(){
  if (uDepthOnly == 1) { o = vec4(1.0); return; }
  vec3 N = normalize(vN), T = normalize(vT), V = normalize(vec3(0.0, 0.0, 2.45) - vW);
  float a = 1.0, tip = vH, len = vF.x;
  if (uShells > 0.5) {
    if (len < 0.012) discard;
    vec3 c = normalize(vC + 1e-4);
    vec3 g = vR*4.6; g -= c*dot(g, c)*0.62;
    vec3 i = floor(g), f = fract(g), k = hash3(i);
    float d = length(f - 0.5 - (k - 0.5)*0.42);
    float clump = noise3(vR*1.5);
    float top = 0.50 + 0.50*k.y*(0.65 + 0.5*clump);
    float r = 0.60*(1.0 - 0.72*vH/top);
    a = smoothstep(r, r*0.45, d)*smoothstep(top + 0.05, top - 0.05, vH);
    // seen edge on, the outline is made of single hairs
    float fres = 1.0 - abs(dot(N, V));
    a *= mix(1.0, 0.62, fres*vH);
    if (a < 0.03) discard;
    tip = clamp(vH/top, 0.0, 1.0);
  }
  float white; vec3 col = coat(vR, vF, white);
  // agouti: light tips over a darker root
  float var = hash3(floor(vR*4.6)).z;
  col *= mix(0.50, 1.18, tip)*(0.86 + 0.28*var);
  vec3 h = (vR - HEAD)/1.15;
  // nose leather, lips, eyelids
  float nose = 1.0 - smoothstep(0.34, 0.46, length((h - vec3(4.45, 0.0, -0.34))*vec3(0.8, 0.92, 1.35)));
  float mouth = (smoothstep(0.10, 0.03, abs(h.y))*smoothstep(-0.75, -0.95, h.z)*smoothstep(-1.62, -1.45, h.z) + smoothstep(0.10, 0.02, abs(h.z + 1.62 + 0.24*cos(abs(h.y)*2.5)))*smoothstep(1.35, 1.0, abs(h.y)))*smoothstep(3.0, 3.5, h.x);
  float lid = 1.0 - smoothstep(1.00, 1.12, length(vec3(h.x - 2.35, abs(h.y) - 1.56, h.z - 0.50)));
  col = mix(col, uCoat[3]*vec3(0.95, 0.80, 0.80), nose); col = mix(col, vec3(0.030, 0.014, 0.012), clamp(mouth*0.85 + lid*0.92*(1.0 - 0.9*uShut), 0.0, 1.0)*(1.0 - vH*0.7));
  float ao = vF.y*vF.y*mix(0.55, 1.0, tip), sh = lit(vW, N);
  float nl = dot(N, uKeyDir), wrap = clamp((nl + 0.35)/1.35, 0.0, 1.0);
  float tl = dot(T, uKeyDir), tv = dot(T, V), sl = sqrt(max(1.0 - tl*tl, 0.0));
  float dif = mix(wrap, wrap*sl, 0.45);
  vec3 L = uKey*dif*mix(0.12, 1.0, sh);
  L += mix(uGround, uSky, N.z*0.5 + 0.5)*ao;
  float spec = pow(max(sl*sqrt(max(1.0 - tv*tv, 0.0)) - tl*tv, 0.0), 26.0)*sh*smoothstep(0.0, 0.3, nl);
  vec3 c = col*L + (uKey*spec*0.050 + uKey*spec*col*0.25)*tip;
  float rim = pow(1.0 - max(dot(N, V), 0.0), 2.6)*clamp(dot(N, uRimDir)*0.7 + 0.45, 0.0, 1.0);
  c += uRim*(col*0.8 + 0.06)*rim*(0.35 + 0.65*tip)*ao;
  if (uShells < 0.5) { float wet = nose*pow(max(dot(N, normalize(uKeyDir + V)), 0.0), 40.0); c += uKey*wet*0.10; }
  o = vec4(look(uLut, c)*a, a);
}
