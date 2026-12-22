// The pane: the street behind it, the mist on it, and what a finger has written in the mist.
in vec2 vP; in vec2 vQ; out vec4 o;
uniform sampler2D uCity;      // the street out of focus, with its smaller copies
uniform sampler2D uMist;      // r: cleared, g: the small beads have been carried away
uniform sampler2D uCur, uNext;
uniform vec4 uBox;            // where the writing is: x, y, 1/w, 1/h
uniform vec4 uPen;            // how much of the next page is written, front of the breath, its centre
uniform vec4 uFog;            // density, light of the room on the mist (rgb)
uniform float uDeep;          // how dark the wet strokes are
uniform float uPuff;          // how much of the last breath is still there
uniform float uT;
vec3 soft(vec2 uv, float lod){
  vec2 s = exp2(lod)*0.55/vec2(720.0, 1544.0);
  return 0.25*(textureLod(uCity, uv + s*vec2(1.0, 0.4), lod).rgb + textureLod(uCity, uv + s*vec2(-0.4, 1.0), lod).rgb + textureLod(uCity, uv + s*vec2(-1.0, -0.4), lod).rgb + textureLod(uCity, uv + s*vec2(0.4, -1.0), lod).rgb);
}
float sharp = 0.0;
float ink(sampler2D s, vec2 uv, float upto){
  if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) return 0.0;
  vec4 c = textureLod(s, uv, sharp); float when = c.g/max(c.a, 0.02);
  return c.a*ss(upto + 0.004, upto - 0.012, when);
}
float breathAt(vec2 p){ return length((p - uPen.zw)*vec2(1.0, 0.62)) + 130.0*(vnoise(p*0.006) - 0.5); }
float page(vec2 p, float front){
  vec2 uv = (p - uBox.xy)*uBox.zw;
  if (uPen.y < 0.0) return ink(uCur, uv, 2.0);
  float gone = ss(front - 20.0, front + 190.0, breathAt(p));       // the breath covers the old page
  return max(ink(uCur, uv, 2.0)*gone, uPen.x > 0.0 ? ink(uNext, uv, uPen.x) : 0.0);
}
void main(){
  sharp = max(0.0, log2(max(abs(dFdx(vP.x)), 1.0)) - 0.2);
  // a finger never draws a perfect edge
  vec2 wob = vec2(vnoise(vP*0.055), vnoise(vP*0.055 + 40.0)) - 0.5, p = vP + wob*4.0 + (vec2(vnoise(vP*0.21), vnoise(vP*0.21 + 9.0)) - 0.5)*2.0;
  float f = uPen.y;
  float m = page(p, f);
  float dn = page(p + vec2(0.0, 5.0), f), up = page(p - vec2(0.0, 5.0), f), lf = page(p - vec2(4.0, 0.0), f), rt = page(p + vec2(4.0, 0.0), f);
  vec4 w = texture(uMist, vQ);
  float cleared = clamp(max(m, w.r*(1.0 + 0.25*(vnoise(vP*0.09) - 0.5))), 0.0, 1.0);

  // mist: thicker in some places, made of tiny drops that scatter the light behind them
  float body = uFog.x*(0.93 + 0.13*vnoise(vP*0.0035) - 0.10*vnoise(vP*0.012 + 7.0));
  body = min(1.0, body*(1.0 + 0.09*uPuff*(f >= 0.0 ? ss(f + 60.0, f - 260.0, breathAt(vP)) : 1.0)));
  float a = body*(1.0 - 0.955*cleared);

  // beads: little lenses all over the mist, none where water has just run
  vec2 bend = vec2(0.0); float spark = 0.0, edge = 0.0;
  for (int k = 0; k < 2; k++) {
    float c = k == 0 ? 19.0 : 34.0; vec2 g = vP/c + float(k)*7.7, id = floor(g), q = fract(g) - 0.5; vec2 h = hash2(id + float(k)*31.0);
    float big = hash(id*1.37 + 5.0), life = 0.5 + 0.5*sin(uT*0.05*(0.5 + big) + h.x*40.0), r = (0.10 + 0.24*big*big)*(k == 0 ? 1.0 : 0.72)*(0.55 + 0.45*life)*(1.0 - 0.9*w.g)*(1.0 - m);
    vec2 d = q - (h - 0.5)*0.55; float l = length(d)/max(r, 0.01);
    if (r > 0.05 && l < 1.0) { bend += d/r*(k == 0 ? 0.012 : 0.02); float rim = l*l*l; edge = max(edge, rim*0.55); spark += ss(0.35, 0.0, length(d/r - vec2(-0.35, -0.42)))*0.35; a *= 0.60 + 0.40*rim; }
  }
  vec2 uv = vQ - bend;
  vec3 clear_ = textureLod(uCity, uv, 0.0).rgb, near = soft(vQ, 4.2), far = soft(vQ, 6.0);
  // inside the strokes the glass is wet: a touch darker, so that they read against the mist
  clear_ *= mix(1.0, uDeep, m);
  // the lamp of the room is up here with us: the mist is brightest where the writing is
  float glow = mix(0.36, 1.0, ss(2150.0, 1250.0, vP.y + 160.0*vnoise(vP*0.0021)))*ss(-700.0, 420.0, vP.y);
  vec3 wide = (near + far)*0.45; wide = max(mix(vec3(dot(wide, vec3(0.30, 0.55, 0.15))), wide, 1.45), 0.0);
  vec3 mist = wide*0.92 + uFog.yzw*glow*(0.92 + 0.16*vnoise(vP*0.0022 + 3.0));
  vec3 c = mix(clear_, mist, a);
  // the water pushed aside stands along the strokes, thicker below
  float below = clamp(up - m, 0.0, 1.0), above = clamp(dn - m, 0.0, 1.0), sides = clamp(max(lf, rt) - m, 0.0, 1.0);
  c = mix(c, c*0.72, (above*0.55 + sides*0.35)*(1.0 - m)); c += (near*0.5 + 0.10)*below*(1.0 - m)*0.45;
  float inTop = clamp(m - up, 0.0, 1.0); c *= 1.0 - 0.35*inTop*m;
  c = mix(c, c*0.62, edge*(1.0 - cleared)*0.8); c += (near*0.8 + 0.12)*spark*(1.0 - m)*0.5;
  // the corners of the pane are darker
  vec2 v = vQ - 0.5; c *= 1.0 - 0.34*dot(v, v)*1.3;
  o = vec4(c + (hash(vP + 3.0) - 0.5)*0.010, 1.0);
}
