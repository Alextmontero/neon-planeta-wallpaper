// Where the colours go, in the standing pose (cm). Returns linear colour.
uniform vec3 uCoat[4];                // base, stripes, light parts, skin
uniform vec4 uMark;                   // stripes, white, dark points (face, ears, legs, tail), patches
const vec3 HEAD = vec3(18.7, 0.0, 29.3);
vec3 coat(vec3 p, vec4 fur, out float white){
  float ay = abs(p.y);
  float w1 = noise3(p*0.42)*2.0 - 1.0, w2 = noise3(p*1.3 + 7.0)*2.0 - 1.0;
  vec3 h = (p - HEAD)/1.30;
  float head = ss(13.5, 16.5, p.x)*ss(22.5, 25.0, p.z);
  // mackerel stripes: narrow bands down the flanks, a dark line along the back
  float band = sin(p.x*1.42 + w1*1.6 + (p.z - 20.0)*0.10*sign(p.x + 3.0));
  float s = ss(0.15, 0.85, band + w2*0.35)*ss(11.5, 15.0, p.z + w1);
  s *= 1.0 - ss(24.0, 25.0, p.z)*0.0;
  s = max(s, ss(1.35, 0.55, ay + w2*0.35)*ss(22.5, 24.0, p.z)*(1.0 - head));
  float leg = (p.x > 4.0 || p.x < -8.0) ? ss(14.5, 11.5, p.z) : 0.0;
  s = mix(s, ss(0.30, 0.8, sin(p.z*1.75 + w1*0.8) + w2*0.2)*0.9, leg);
  float tail = ss(-19.5, -21.5, p.x);
  s = mix(s, max(ss(0.1, 0.6, sin(p.x*1.28 + w1*0.4)), ss(-44.5, -46.0, p.x)), tail);
  // the M on the forehead, lines from the eyes
  float fm = ss(0.5, 0.0, abs(abs(h.y) - 0.62 - 0.22*sin(h.x*2.2)) - 0.10)*ss(1.6, 2.6, h.z);
  fm = max(fm, ss(0.35, 0.0, abs(ay/1.30 - 1.9 - (h.z - 1.6)*0.35) - 0.12)*ss(1.7, 2.3, h.z)*0.9);
  float ck = ss(0.34, 0.05, abs(h.z - 0.05 + (h.x - 1.6)*0.42)) + ss(0.32, 0.05, abs(h.z + 1.05 + (h.x - 1.4)*0.30));
  fm = max(fm, ck*ss(2.1, 1.0, h.x)*ss(-2.4, -0.6, h.x)*ss(1.6, 2.3, ay/1.30)*0.85);
  s = mix(s, fm, head);
  // light: muzzle, chin, breast, belly, socks
  float mz = 1.0 - ss(1.35, 2.05, length((h - vec3(3.3, 0.0, -1.35))*vec3(0.85, 0.85, 1.0)) + w2*0.12);
  float bib = ss(2.9, 1.7, ay + w1*0.5)*ss(8.5, 11.0, p.x + (24.0 - p.z)*0.30)*ss(29.0, 25.5, p.z)*ss(18.4, 16.4, p.z - 0.6*p.x)*(1.0 - head*0.6);
  float belly = ss(16.8, 15.2, p.z + w1*0.7)*ss(-9.0, -6.5, p.x)*ss(6.5, 4.0, p.x)*ss(4.2, 3.0, ay);
  float sock = (p.x > 0.0 ? ss(3.9, 3.0, p.z + w1*0.6) : ss(3.4, 2.5, p.z + w1*0.6));
  float eyeRing = ss(0.50, 0.12, abs(length(vec3(h.x - 2.20, abs(h.y) - 1.64, h.z - 0.42)) - 1.36))*0.30;
  white = clamp(max(max(mz, bib), max(belly*0.8, sock))*uMark.y, 0.0, 1.0);
  vec3 c = mix(uCoat[0]*(1.0 + 0.16*w2 + 0.10*w1), uCoat[1], clamp(s*uMark.x, 0.0, 1.0));
  // points: the cold parts of the body are dark
  float pt = max(ss(-0.9, 1.5, h.x + w2*0.3)*ss(2.6, 1.3, h.z)*head, max(ss(15.0, 7.0, p.z + w1)*float(p.x > 4.0 || p.x < -8.0), max(ss(-18.5, -23.0, p.x + w1), fur.w)));
  c = mix(c, uCoat[1]*(1.0 + 0.2*w2), clamp(pt*uMark.z, 0.0, 1.0));
  // patches of two colours over white
  if (uMark.w > 0.0) {
    float n1 = noise3(p*0.155 + vec3(3.0, 11.0, 1.0)), n2 = noise3(p*0.17 + vec3(23.0, 4.0, 9.0));
    c = mix(c, vec3(0.52, 0.205, 0.055)*(1.0 + 0.2*w2), ss(0.50, 0.53, n1 + w2*0.02)*uMark.w); c = mix(c, vec3(0.022, 0.018, 0.017), ss(0.54, 0.57, n2 + w2*0.02)*uMark.w);
  }
  c = mix(c, uCoat[2], max(white, eyeRing*uMark.x));
  c = mix(c, uCoat[3], fur.z*0.85);
  return c;
}
