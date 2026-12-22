// Where the colours go, in the standing pose (cm). Returns linear colour.
uniform vec3 uCoat[4];                // base, stripes, light parts, skin
uniform vec4 uMark;                   // stripes, white, mask of the face, unused
const vec3 HEAD = vec3(18.7, 0.0, 29.3);
vec3 coat(vec3 p, vec4 fur, out float white){
  float ay = abs(p.y);
  float w1 = noise3(p*0.42)*2.0 - 1.0, w2 = noise3(p*1.3 + 7.0)*2.0 - 1.0;
  vec3 h = (p - HEAD)/1.15;
  float head = smoothstep(13.5, 16.5, p.x)*smoothstep(22.5, 25.0, p.z);
  // mackerel stripes: narrow bands down the flanks, a dark line along the back
  float band = sin(p.x*1.42 + w1*1.6 + (p.z - 20.0)*0.10*sign(p.x + 3.0));
  float s = smoothstep(0.15, 0.85, band + w2*0.35)*smoothstep(11.5, 15.0, p.z + w1);
  s *= 1.0 - smoothstep(24.0, 25.0, p.z)*0.0;
  s = max(s, smoothstep(1.35, 0.55, ay + w2*0.35)*smoothstep(22.5, 24.0, p.z)*(1.0 - head));
  float leg = (p.x > 4.0 || p.x < -8.0) ? smoothstep(14.5, 11.5, p.z) : 0.0;
  s = mix(s, smoothstep(0.30, 0.8, sin(p.z*1.75 + w1*0.8) + w2*0.2)*0.9, leg);
  float tail = smoothstep(-19.5, -21.5, p.x);
  s = mix(s, max(smoothstep(0.1, 0.6, sin(p.x*1.28 + w1*0.4)), smoothstep(-44.5, -46.0, p.x)), tail);
  // the M on the forehead, lines from the eyes
  float fm = smoothstep(0.5, 0.0, abs(abs(h.y) - 0.62 - 0.22*sin(h.x*2.2)) - 0.10)*smoothstep(1.6, 2.6, h.z);
  fm = max(fm, smoothstep(0.35, 0.0, abs(ay/1.15 - 1.9 - (h.z - 1.6)*0.35) - 0.12)*smoothstep(1.7, 2.3, h.z)*0.9);
  float ck = smoothstep(0.34, 0.05, abs(h.z - 0.05 + (h.x - 1.6)*0.42)) + smoothstep(0.32, 0.05, abs(h.z + 1.05 + (h.x - 1.4)*0.30));
  fm = max(fm, ck*smoothstep(2.1, 1.0, h.x)*smoothstep(-2.4, -0.6, h.x)*smoothstep(1.6, 2.3, ay/1.15)*0.85);
  s = mix(s, fm, head);
  // light: muzzle, chin, breast, belly, socks
  float mz = 1.0 - smoothstep(1.35, 2.05, length((h - vec3(3.6, 0.0, -1.35))*vec3(0.85, 0.85, 1.0)) + w2*0.12);
  float bib = smoothstep(2.9, 1.7, ay + w1*0.5)*smoothstep(8.5, 11.0, p.x + (24.0 - p.z)*0.30)*smoothstep(29.0, 25.5, p.z)*(1.0 - head*0.6);
  float belly = smoothstep(16.8, 15.2, p.z + w1*0.7)*smoothstep(-9.0, -6.5, p.x)*smoothstep(6.5, 4.0, p.x)*smoothstep(4.2, 3.0, ay);
  float sock = (p.x > 0.0 ? smoothstep(3.9, 3.0, p.z + w1*0.6) : smoothstep(3.4, 2.5, p.z + w1*0.6));
  float eyeRing = smoothstep(0.50, 0.12, abs(length(vec3(h.x - 2.35, abs(h.y) - 1.56, h.z - 0.50)) - 1.22))*0.85;
  white = clamp(max(max(mz, bib), max(belly*0.8, sock))*uMark.y, 0.0, 1.0);
  vec3 c = mix(uCoat[0]*(1.0 + 0.16*w2 + 0.10*w1), uCoat[1], clamp(s*uMark.x, 0.0, 1.0));
  c = mix(c, uCoat[2], max(white, eyeRing*uMark.x));
  c = mix(c, uCoat[3], fur.z*0.85);
  return c;
}
