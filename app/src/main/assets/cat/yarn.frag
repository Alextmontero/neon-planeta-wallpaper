// The ball of yarn and what it takes from the light on the floor. Drawn twice: first the shadow, then the ball.
in vec2 vP; in vec2 vQ; out vec4 o;
uniform vec4 uAt;                     // centre and radius, metres
uniform vec4 uRot;                    // how it has rolled (w x y z)
uniform float uFloor, uShadow;        // height of what it lies on; 1: only the shadow
uniform sampler2D uLampOn, uSunOn; uniform sampler3D uLut;
uniform vec4 uLight; uniform vec3 uKeyDir;
const vec3 AXIS[6] = vec3[6](vec3(0.36, 0.48, 0.80), vec3(-0.80, 0.60, 0.0), vec3(0.60, -0.64, 0.48), vec3(0.0, 0.28, -0.96), vec3(0.96, 0.20, -0.196), vec3(-0.48, -0.60, 0.64));
vec3 back(vec3 v){ vec3 u = -uRot.yzw; return v + 2.0*cross(u, cross(u, v) + uRot.x*v); }
void main(){
  vec3 e = vec3(0.0, 0.0, EYE), d = vec3((vP.x - 720.0)/FOC, 1.0, -(vP.y - HOR)/FOC);
  if (uShadow > 0.5) {
    vec3 w = e + d*((uFloor - EYE)/d.z), q = uAt.xyz - w; float t = dot(q, uKeyDir), far = length(q - uKeyDir*t), pen = 0.004 + 0.05*max(t, 0.0) + 0.10*uLight.x*max(t - 0.02, 0.0);
    float s = ss(uAt.w + pen, uAt.w - pen, far)*0.62, h = uAt.z - uAt.w - uFloor, c = ss(uAt.w*1.25, uAt.w*0.1, length(q.xy))*0.60*ss(0.03, 0.0, h);
    float a = 1.0 - (1.0 - s)*(1.0 - c); o = vec4(vec3(0.050, 0.062, 0.095)*a, a); return;
  }
  vec3 m = e - uAt.xyz; float A = dot(d, d), B = dot(m, d), C = dot(m, m) - uAt.w*uAt.w, D = B*B - A*C;
  if (D < 0.0) discard;
  vec3 n = normalize(m + d*(-B - sqrt(D))/A), q = back(n);
  // wound in bundles, each across the last one
  float best = -9.0, who = 0.0, la = 0.0;
  for (int i = 0; i < 6; i++) { vec3 a = AXIS[i]; float l = dot(q, a), k = sin(dot(q, a.yzx)*4.3 + float(i)*2.4) - 2.0*ss(0.35, 0.80, abs(l)); if (k > best) { best = k; who = float(i); la = l; } }
  float r = asin(clamp(la, -1.0, 1.0))*7.0 + who*0.37, f = fract(r), id = floor(r);
  float cord = sqrt(max(1.0 - pow(abs(f - 0.5)*2.0, 2.0), 0.0));
  float dab = 0.5 + 0.5*sin(q.x*9.0 + 2.0*sin(q.y*7.0 + who) + q.z*6.0);
  vec3 c = mix(vec3(0.60, 0.040, 0.040), vec3(0.86, 0.120, 0.075), 0.65*hash(vec2(id, who)) + 0.35*dab)*(0.50 + 0.62*cord);
  vec2 li = vec2(clamp(uAt.x/0.92 + 0.5, 0.03, 0.97), clamp((5.60 - uAt.y)/1.58, 0.03, 0.97));
  vec3 L = unlog(texture(uLampOn, li).rgb)*uLight.x + unlog(texture(uSunOn, li).rgb)*uLight.y; L /= 1.0 + 1.1*dot(L, vec3(0.3, 0.6, 0.1));      // in full sun it stays red
  vec3 bent = normalize(n + (vec3(hash(vec2(id, 1.0 + who)), hash(vec2(id, 2.0 + who)), dab) - 0.5)*0.55);
  float x = clamp((dot(bent, uKeyDir) + 0.35)/1.35, 0.0, 1.0); x = mix(x, 0.55*ss(0.10, 0.36, x) + 0.45*ss(0.50, 0.80, x), 0.6);
  vec3 p = c*L*(0.30 + 1.30*x)*mix(0.55, 1.0, ss(-1.0, 0.0, n.z)) + c*0.05*ss(0.5, 0.95, 1.0 - abs(dot(n, normalize(d))));
  float edge = ss(0.0, 0.10, D/(uAt.w*uAt.w*A));
  o = vec4(look(uLut, p)*edge, edge);
}
