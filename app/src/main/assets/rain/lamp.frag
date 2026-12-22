in vec2 vQ; in vec4 vC; out vec4 o;
void main(){
  float d = length(vQ), a = atan(vQ.y, vQ.x), e = 1.0 - 0.018*(1.0 - cos(9.0*a));
  float disc = ss(e, e - 0.07, d)*(0.80 + 0.30*pow(clamp(d, 0.0, 1.0), 5.0));
  float smear = exp(-vQ.x*vQ.x*4.5)*exp(-vQ.y*vQ.y*3.2)*ss(1.0, 0.8, abs(vQ.x))*ss(1.0, 0.7, abs(vQ.y));
  o = vec4(vC.rgb*mix(disc, smear, vC.a), 0.0);
}
