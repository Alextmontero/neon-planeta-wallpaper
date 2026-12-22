// The street out of focus: its lights and the sky, each with its own strength.
in vec2 vP; in vec2 vQ; out vec4 o;
uniform sampler2D uLights, uSky; uniform sampler3D uLut;
uniform vec4 uMix;      // lights, sky, lightning, beat of the music
uniform vec3 uTint;     // colour of the sky
uniform float uT;
void main(){
  vec3 a = unlog(texture(uLights, vQ).rgb), b = unlog(texture(uSky, vQ).rgb);
  // wet air: each stretch of the street wavers a little on its own
  float w = 1.0 + 0.05*sin(uT*1.7 + vQ.x*21.0) * sin(uT*0.9 + vQ.y*17.0);
  vec3 c = a*uMix.x*w*(1.0 + uMix.w*0.35*ss(0.50, 0.75, vQ.y)) + b*uTint*uMix.y + b*vec3(0.75, 0.85, 1.15)*uMix.z;
  o = vec4(look(uLut, c) + (hash(vP + fract(uT)*91.0) - 0.5)*0.008, 1.0);
}
