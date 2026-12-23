// Skinned cat. Drawn once as skin and then as shells of fur, each a little further out and further along the lie of the coat.
layout(location=0) in vec3 aPos;      // centimetres, standing pose
layout(location=1) in vec4 aNor;
layout(location=2) in vec4 aComb;
layout(location=3) in vec4 aIdx;
layout(location=4) in vec4 aWgt;
layout(location=5) in vec4 aFur;      // length, occlusion, inside of the ear, ear
uniform vec4 uView;
uniform vec4 uBone[96];               // three rows per bone: standing pose (cm) -> room (m)
uniform float uShells;                // 0: skin only
uniform float uLen;
uniform mat4 uSun; uniform int uDepthOnly;
uniform vec3 uGust;
out vec3 vR; out vec3 vN; out vec3 vT; out vec3 vW; out vec4 vF; out float vH; out vec3 vC;
void main(){
  ivec4 b = ivec4(aIdx + 0.5)*3;
  vec4 r0 = uBone[b.x]*aWgt.x + uBone[b.y]*aWgt.y + uBone[b.z]*aWgt.z + uBone[b.w]*aWgt.w;
  vec4 r1 = uBone[b.x+1]*aWgt.x + uBone[b.y+1]*aWgt.y + uBone[b.z+1]*aWgt.z + uBone[b.w+1]*aWgt.w;
  vec4 r2 = uBone[b.x+2]*aWgt.x + uBone[b.y+2]*aWgt.y + uBone[b.z+2]*aWgt.z + uBone[b.w+2]*aWgt.w;
  float h = uShells > 0.5 ? (float(gl_InstanceID) + 1.0)/uShells : 0.0;
  float L = min(aFur.x*1.8, 1.1)*0.62*uLen;
  vec4 p = vec4(aPos, 1.0);
  vec3 w = vec3(dot(r0, p), dot(r1, p), dot(r2, p));
  vec3 n = normalize(vec3(dot(r0.xyz, aNor.xyz), dot(r1.xyz, aNor.xyz), dot(r2.xyz, aNor.xyz)));
  vec3 t = vec3(dot(r0.xyz, aComb.xyz), dot(r1.xyz, aComb.xyz), dot(r2.xyz, aComb.xyz)); t = normalize(t - n*dot(t, n) + 1e-5);
  float s = length(r0.xyz);            // metres per centimetre
  // hairs start upright and lie down towards the tip
  float lay = 0.95*h*h + 0.25*h;
  vec3 g = vec3(0.0, 0.0, -0.22)*h*h + uGust*h*h;
  w += (n*(h*(1.0 - 0.30*h)) + t*lay + g)*L*s*0.80;
  vR = aPos; vN = n; vT = normalize(t*(0.5 + h) + n*(1.0 - 0.6*h)); vW = w; vF = aFur; vH = h; vC = aComb.xyz;
  if (uDepthOnly == 1) { gl_Position = uSun*vec4(w + n*L*s*0.35, 1.0); return; }
  vec2 q = vec2(720.0 + FOC*w.x/w.y, HOR + FOC*(EYE - w.z)/w.y)*uView.xy + uView.zw;
  gl_Position = vec4(q, clamp((w.y - 4.4)/1.8*2.0 - 1.0, -1.0, 1.0), 1.0);
}
