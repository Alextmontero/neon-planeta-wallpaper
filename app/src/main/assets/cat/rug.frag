in vec2 vT; in vec3 vN; in vec3 vW; in float vCrest; out vec4 o;
uniform sampler2D uCur, uNext, uLampOn, uSunOn; uniform sampler3D uLut;
uniform float uWave; uniform vec4 uLight; uniform vec3 uKeyDir; uniform float uFade;
const vec2 KNOTS = vec2(190.0, 300.0);
void main(){
  vec2 t = vT; float alpha = 1.0;
  float fr = max(-t.y, t.y - 1.0);       // fringe
  vec2 k = t*KNOTS, f = fract(k), id = floor(k);
  vec2 wob = (vec2(hash(id.yy), hash(id.xx + 3.1)) - 0.5)/KNOTS*0.9;
  vec2 u = clamp(t + wob*vec2(0.55, 0.35), 0.0, 1.0); 
  // drawn half way between a real rug, squat in the distance, and a page: that is what reads best from here
  float yy = mix(5.60, 4.02, u.y); u.y = mix(u.y, (1.0/yy - 1.0/5.60)/(1.0/4.02 - 1.0/5.60), 0.6);
  bool nw = uWave >= 0.0 && t.y < vCrest;
  vec3 c = srgb2lin(nw ? texture(uNext, u).rgb : texture(uCur, u).rgb);
  float px = max(fwidth(k.x), fwidth(k.y)), det = clamp(1.35 - px*0.75, 0.0, 1.0);
  // every knot is a small slanted stitch
  float st = abs(f.x - 0.5)*0.9 + f.y; float knot = 0.5 + 0.5*cos((f.y + abs(f.x - 0.5)*0.9)*6.2832);
  float gap = ss(0.0, 0.22, f.x)*ss(1.0, 0.78, f.x);
  float yarn = 0.93 + 0.10*hash(id) + 0.10*(vnoise(k*vec2(0.10, 0.025)) - 0.5);
  float tex_ = mix(1.0, (0.80 + 0.24*knot)*(0.88 + 0.14*gap), det)*yarn;
  // and the brush that painted it: long dabs across, a little lighter, a little darker
  vec2 b = t*vec2(16.0, 60.0) + vec2(vnoise(t*30.0), vnoise(t*30.0 + 9.0))*1.6; float dab = vnoise(b) + 0.5*vnoise(b*2.3 + 4.0) - 0.75; c *= 1.0 + dab*0.34; c += c.gbr*max(dab, 0.0)*0.06;
  c *= tex_;
  if (fr > 0.0) {
    float n = 46.0, q = t.x*n, i = floor(q), m = fract(q) - 0.5, L = fr/0.030; m += (hash(vec2(i, 2.0)) - 0.5)*0.7*L;
    alpha = ss(0.30, 0.16, abs(m)*(1.0 - 0.15*L))*step(L, 0.72 + 0.28*hash(vec2(i, 7.0)));
    c = vec3(0.62, 0.52, 0.36)*(0.55 + 0.45*ss(0.35, 0.0, abs(m)))*(0.8 + 0.3*hash(vec2(i, 5.0)));
    if (alpha < 0.05) discard;
  }
  vec2 li = vec2(0.03 + 0.94*clamp(t.x, 0.0, 1.0), 0.03 + 0.94*clamp(t.y, 0.0, 1.0));
  vec3 L = unlog(texture(uLampOn, li).rgb)*uLight.x + unlog(texture(uSunOn, li).rgb)*uLight.y;
  float nl = max(dot(normalize(vN), uKeyDir), 0.0)/uKeyDir.z; L *= mix(1.0, nl, 0.75);
  // the crest hides the light from what is just behind it
  float behind = (t.y - vCrest - 0.085)/0.05;
  if (uWave >= 0.0) L *= 1.0 - 0.45*exp(-behind*behind)*ss(0.02, 0.1, uWave)*ss(1.0, 0.85, uWave);
  o = vec4(look(uLut, c*L)*alpha, alpha);
}
