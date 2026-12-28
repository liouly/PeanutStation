#version 300 es
precision highp float;
precision highp int;
uniform float t;
uniform vec2 size;
const vec3 gold = vec3(1.,.57,.205), blue = vec3(.098,.44,1.);
const vec3 silk = vec3(.54,.84,1.), amber = vec3(1.,.775,.44);
float sq(float v) { return v*v; }
float gauss(float v) { return exp(-v*v); }
float wave(float v) { return .5+.5*cos(v); }
float crest(float x) {
    return .63-.31*(x-.48)+.104*sin(6.4*x-.82*sin(t)-1.32)
        +.042*sin(9.*x+.9*cos(t)+.28*sin(2.*t+.4))+.043*cos(t);
}
float foldAt(float x,float z) {
    return crest(x)+z*(.154*cos(5.*x-1.2+1.04*cos(t))+.054*sin(7.*x+z*2.+.74*sin(t)))
        +.078*z*z*sin(x*5.+z*2.3-.88*sin(t))+.03*z*z*z;
}
float streamAt(float x) {
    return foldAt(x,.41+.22*sin(5.*x-t))+.064*cos(6.*x+.6*cos(t));
}
float distant(float x) { return .58+.20*cos(4.6*x+.7*cos(t)+.4)-.085*sin(t); }
float focusAt(float x) { return .19+.81*gauss((x-.76)*2.65); }
float paneAt(float x) { return gauss((x-.73-.12*sin(t-.45))*3.6); }
// Keep the central part of the stream in portrait. Landscape fills the window.
float span() { return min(1.,size.x/size.y); }
float world(float u) { return (u-.5)*span()+.5+.13*(1.-span()); }
vec2 clipAt(float x,float y) { return vec2((x-world(.5))*2./span(),1.-2.*y); }
uint hash32(uint x) {
    x^=x>>16; x*=0x7feb352du; x^=x>>15; x*=0x846ca68bu; return x^(x>>16);
}
