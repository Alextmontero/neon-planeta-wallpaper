// What the cat takes away from the light on a flat surface: its shadow, soft with distance, and the dark of contact.
in vec2 vP; in vec2 vQ; out vec4 o;
uniform vec4 uPlane;                  // normal, offset (n.p = d), metres
uniform vec4 uBox0, uBox1;            // the surface ends here: min xyz, max xyz
uniform sampler2DShadow uShade; uniform mat4 uSun; uniform vec3 uKeyDir;
uniform vec4 uBall[16];
uniform float uDark, uPen;            // depth of the shadow, size of the lamp
uniform sampler2D uMask;              // what of the picture is wall, floor, shelf
uniform vec4 uShelf[2];               // height, left and right end of each, and how far out it stops the light
void main(){
  vec3 d = vec3((vP.x - 720.0)/FOC, 1.0, -(vP.y - HOR)/FOC), e = vec3(0.0, 0.0, EYE);
  float t = (uPlane.w - dot(uPlane.xyz, e))/dot(uPlane.xyz, d); vec3 w = e + d*t;
  if (t < 0.0 || any(lessThan(w, uBox0.xyz)) || any(greaterThan(w, uBox1.xyz))) discard;
  float there = 1.0;
  if (uPlane.y < -0.5) {
    // things in front of the wall do not take its shadow, and no light gets to the wall through a shelf
    there = texture(uMask, vP/vec2(1440.0, 3088.0)).r;
    for (int i = 0; i < 2; i++) { float h = (uShelf[i].x - w.z)/uKeyDir.z, x = w.x + uKeyDir.x*h, y = WALL - w.y - uKeyDir.y*h, b = 0.004 + 0.035*max(h, 0.0);
      there *= 1.0 - ss(-0.012, 0.004, h)*ss(uShelf[i].w + b, uShelf[i].w - b, y)*ss(uShelf[i].y - b, uShelf[i].y + b, x)*ss(uShelf[i].z + b, uShelf[i].z - b, x); }
  } else if (uPlane.w > 0.1) there = texture(uMask, vP/vec2(1440.0, 3088.0)).b;
  if (there < 0.004) discard;
  float nl = dot(uPlane.xyz, uKeyDir), s = 0.0;
  vec4 c = uSun*vec4(w + uPlane.xyz*0.004, 1.0); vec3 p = c.xyz*0.5 + 0.5;
  float near = 1e3; for (int i = 0; i < 16; i++) near = min(near, length(w - uBall[i].xyz) - uBall[i].w);
  float r = uPen*(0.10 + clamp(near, 0.0, 0.6)*1.9), a0 = hash(vP)*6.28;
  if (nl > 0.0) { for (int i = 0; i < 20; i++) { float a = float(i)*2.39996 + a0; vec2 q = p.xy + vec2(cos(a), sin(a))*sqrt((float(i) + 0.5)/20.0)*r; s += texture(uShade, vec3(q, min(p.z - 0.004, 0.999))); } s = 1.0 - s/20.0; }
  float ao = 1.0;
  for (int i = 0; i < 16; i++) { vec3 v = uBall[i].xyz - w; float l = length(v), q = clamp(dot(v, uPlane.xyz)/l, 0.0, 1.0)*min(uBall[i].w*uBall[i].w/(l*l), 1.0); ao *= 1.0 - 0.80*q; }
  float k = (1.0 - uDark*s*clamp(nl*3.0, 0.0, 1.0))*mix(1.0, ao, 0.85); k = mix(1.0, k, there);
  o = vec4(vec3(0.050, 0.062, 0.095)*(1.0 - k), 1.0 - k);
}
