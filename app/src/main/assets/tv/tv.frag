// Room, set and picture tube. The room is three photographs of light (lamp, daylight, the tube's own glow)
// added together, so the tube really lights the room with whatever colour it is showing.
in vec2 vP; in vec2 vQ; out vec4 o;
uniform sampler2D uNight, uDay, uGlow, uKnobs, uCur, uNext;
uniform sampler3D uLut;
uniform float uT;
uniform vec4 uLight;      // lamp, daylight, leaf movement, master
uniform vec4 uTube;       // open (0 off .. 1 on), heat (extra brightness), noise, which (0 cur .. 1 next)
uniform vec4 uWob;        // sync tear, vertical roll, knock, hum
uniform vec4 uTurn;       // right knob angle, left knob angle, right phase 0..1, left phase 0..1
uniform vec3 uTint;       // mean colour of the picture (linear)
uniform vec2 uBarsOn;     // equaliser on cur / next
uniform float uBars[15];

const vec3 CAM = vec3(0.0, -7.6, 1.05);
const float FOC = 127.0/36.0;

/** Where the ray through a pixel meets the curved glass, in -1..1 across the tube. */
vec2 onTube(vec2 p){
  vec3 f = normalize(vec3(0.0, 7.6, -0.71)), up = vec3(0.0, -f.z, f.y);
  vec3 d = f*FOC + vec3(1,0,0)*((p.x - 720.0)/1440.0) + up*((1544.0 - p.y)/1440.0);
  vec2 q = vec2(0.0);
  for (int i = 0; i < 3; i++) {
    float y = -0.509 - 0.062*(1.0 - dot(q, q)/1.75);
    vec3 h = CAM + d*((y - CAM.y)/d.y);
    q = vec2(h.x/0.71, (h.z - 1.12)/0.54);
  }
  return q;
}

vec3 bars(vec3 c, vec2 uv, float on){
  if (on < 0.5) return c;
  vec2 b = (uv - vec2(0.115, 0.17)) / vec2(0.77, 0.335);
  if (b.x < 0.0 || b.x > 1.0 || b.y < 0.0 || b.y > 1.0) return c;
  float k = floor(b.x*15.0), x = fract(b.x*15.0); int i = int(k);
  float h = 1.0 - b.y, seg = step(0.16, fract(h*17.0));
  float lit = step(h, uBars[i]) * seg * smoothstep(0.10, 0.14, x) * smoothstep(0.90, 0.86, x);
  vec3 g = mix(vec3(1.0,0.90,0.38), mix(vec3(1.0,0.66,0.28), vec3(1.0,0.36,0.62), smoothstep(0.45,0.95,h)), smoothstep(0.1,0.5,h));
  return mix(c + vec3(0.10,0.05,0.10)*seg*step(0.12,x)*step(x,0.88), g, lit);
}

vec3 page(vec2 uv, float lod){
  vec3 a = bars(textureLod(uCur, uv, lod).rgb, uv, uBarsOn.x);
  if (uTube.w <= 0.0) return a;
  return mix(a, bars(textureLod(uNext, uv, lod).rgb, uv, uBarsOn.y), step(uv.y, uTube.w*1.2 - 0.1));
}

vec3 picture(vec2 uv, vec2 q){
  float open = uTube.x;
  if (open <= 0.001) return vec3(0.0);
  // switching on and off: a dot, a line, then the whole picture
  float vy = smoothstep(0.35, 1.0, open), vx = smoothstep(0.0, 0.45, open);
  vec2 c = (uv - 0.5) / vec2(max(vx, 0.02), max(vy*vy, 0.006));
  if (abs(c.x) > 0.5 || abs(c.y) > 0.5) return vec3(0.0);
  uv = c + 0.5;
  float line = uv.y*285.0;
  // the picture loses its footing while the tuner is between stations
  float tear = (vnoise(vec2(uv.y*9.0, uT*17.0)) - 0.5)*0.35 + (vnoise(vec2(uv.y*70.0, uT*31.0)) - 0.5)*0.10;
  uv.x += tear*uWob.x + sin(uv.y*3.0 + uT*0.7)*0.0009 + (hash(vec2(floor(line), floor(uT*24.0))) - 0.5)*0.0011;
  uv.y = fract(uv.y + uWob.y);
  float kn = exp(-pow((uv.y - fract(uT*1.7))*7.0, 2.0))*uWob.z; uv.x += kn*0.10*sin(uT*90.0);
  float sh = 0.0014 + 0.010*uWob.x + 0.006*uWob.z;
  vec3 col = vec3(page(uv + vec2(sh,0.0), 0.6).r, page(uv, 0.6).g, page(uv - vec2(sh,0.0), 0.6).b);
  vec3 gl = page(uv, 3.6)*0.55 + page(uv, 5.2)*0.45;
  col = col*0.90 + gl*0.34;
  // beam lines, only when the screen is sharp enough to carry them
  float w = fwidth(line);
  float beam = 0.5 + 0.5*cos(line*2.0*PI);
  col *= mix(1.0, 0.70 + 0.42*beam, clamp(1.6 - w*2.4, 0.0, 1.0));
  // a slow band of hum crawling down
  col *= 1.0 + 0.055*uWob.w*exp(-pow((fract(uv.y - uT*0.063) - 0.5)*5.0, 2.0));
  float n = hash(floor(uv*vec2(400.0, 285.0)) + floor(uT*30.0)*vec2(13.7, 7.3));
  float n2 = hash(floor(uv*vec2(150.0, 285.0)) + floor(uT*30.0)*vec2(3.1, 17.9));
  col = mix(col, vec3(0.86,0.93,1.0)*(pow(n, 2.2)*0.80 + step(0.975, n2)*0.55 + 0.03), uTube.z);
  col += (n - 0.5)*0.028;
  float v = 1.0 - 0.30*pow(length(q)*0.78, 3.0);
  float heat = 1.0 + uTube.y + (1.0 - vy)*3.5;
  return srgb2lin(clamp(col, 0.0, 1.0))*v*heat;
}

vec3 knob(vec2 p, float light, float phase){
  float f = phase*6.0, a = floor(f), k = f - a;
  vec2 q = vec2((p.x - 700.0)/630.0, (p.y - 1450.0)/270.0);
  q = clamp(q, vec2(0.002), vec2(0.998));
  vec2 u0 = vec2((q.x + light)/3.0, (q.y + mod(a, 6.0))/6.0), u1 = vec2(u0.x, (q.y + mod(a + 1.0, 6.0))/6.0);
  return mix(unlog(textureLod(uKnobs, u0, 0.0).rgb), unlog(textureLod(uKnobs, u1, 0.0).rgb), k);
}

float pointer(vec2 p, vec2 c, float ang){
  vec2 d = p - c, r = vec2(d.x*cos(ang) + d.y*sin(ang), -(-d.x*sin(ang) + d.y*cos(ang)));   // r.y grows towards the tip
  vec2 b = abs(r - vec2(0.0, 37.0)) - vec2(2.6, 15.5);
  return 1.0 - smoothstep(0.2, 2.2, length(max(b, 0.0)) + min(max(b.x, b.y), 0.0));
}

void main(){
  vec2 uv = vP/vec2(1440.0, 3088.0);
  vec3 N = unlog(texture(uNight, uv).rgb), D = unlog(texture(uDay, uv).rgb), G = unlog(texture(uGlow, uv).rgb);
  if (vP.x > 702.0 && vP.x < 1328.0 && vP.y > 1452.0 && vP.y < 1718.0) {
    float ph = vP.x > 1031.0 ? uTurn.z : uTurn.w;
    N = knob(vP, 0.0, ph); D = knob(vP, 1.0, ph); G = knob(vP, 2.0, ph);
    float m = max(pointer(vP, vec2(1154.4, 1589.4), uTurn.x), pointer(vP, vec2(908.2, 1589.4), uTurn.y));
    N = mix(N, vec3(0.42,0.12,0.035), m); D = mix(D, vec3(0.75,0.20,0.05), m); G = mix(G, vec3(0.02,0.006,0.002), m);
  }
  // leaves outside the window stir the daylight
  float lf = vnoise(vP*0.0042 + vec2(sin(uT*0.31)*0.35 + uT*0.02, cos(uT*0.23)*0.25))*0.6 + vnoise(vP*0.011 + vec2(sin(uT*0.57)*0.5, uT*0.05))*0.4;
  D *= mix(1.0, 0.84 + 0.30*smoothstep(0.22, 0.74, lf), uLight.z);
  vec2 q = onTube(vP);
  float m5 = pow(pow(abs(q.x), 5.0) + pow(abs(q.y), 5.0), 0.2);
  float edge = fwidth(m5);
  float inside = 1.0 - smoothstep(1.0 - edge*1.5, 1.0, m5);
  vec3 c = N*uLight.x + D*uLight.y + G*uTint*(1.5*smoothstep(1.0, 1.012, m5));
  if (inside > 0.0) {
    c += picture(vec2(q.x, -q.y)*0.5 + 0.5, q)*2.0*inside;
  }
  // light spilling over the glass in the lens
  float halo = exp(-max(m5 - 1.0, 0.0)*5.0)*0.030*uTube.x;
  c += uTint*halo*(1.0 - inside);
  o = vec4(look(uLut, c*uLight.w) + (hash(vP + fract(uT)*91.0) - 0.5)*0.012, 1.0);
}
