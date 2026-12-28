out vec3 color;
out float radius;
float seed(uint n) {
    return float(hash32(uint(gl_VertexID)*10u+n+3422u)>>8)/16777216.;
}
void main() {
    int i=gl_VertexID+1;
    float b=seed(1u)-.5, z=seed(2u)*2.-1.;
    float p=seed(3u)*6.2831853, q=seed(4u)*6.2831853, e=seed(5u), r=seed(6u), v=seed(7u), s=seed(8u);
    float a=t+q;
    float x=(seed(0u)-.5)*1.38+.5+.08*sin(t+seed(2u))+.038*cos(a)+.02*sin(t*2.+p);
    float f=wave(p+t*(1.+floor(seed(9u)*3.))+.9*sin(a));
    float strength=(.05+.95*f*f)*(.08+1.5*e*e);
    float w=.32+.68*gauss((x-.73)*2.55);
    color=mix(silk,amber,clamp((v-.57)*4.+.35*sin(x*8.+t),0.,1.));
    radius=.95+1.1*r;
    float y;
    if (i<38500) {
        y=foldAt(x,z)+.021*sin(2.*a+x*14.+z)+(.008+.13*s*s)*b;
        strength*=w*.78;
        color=mix(blue,color,.36+.64*e);
    } else if (i<48700) {
        y=foldAt(x,z)+.11*sin(a+x*8.)+.48*b+.09*sin(t+p);
        strength*=w*.95;
        radius+=s*s*1.6;
    } else if (i<53700) {
        y=b*1.5+.5+.16*sin(a)+.043*cos(2.*t+p);
        strength*=.54;
        radius+=s*s*1.4;
    } else if (i<54000) {
        x+=.12*sin(t+.7*q);
        y=b*1.44+.5+.16*sin(a+x*6.)+.078*cos(2.*t+p);
        radius=2.+r*r*11.;
        strength*=(.7+2.*e)/(1.+.024*radius*radius);
        color=mix(amber,gold,v)*1.8;
    } else {
        float scatter=.015+.22*s*s+.034*wave(13.*x-2.*t);
        y=streamAt(x)+b*scatter+.18*scatter*sin(a+4.*x);
        radius=.98+r*r*2.56;
        color=mix(gold,amber,v);
        strength*=w*(.42+2.7*sq(wave(10.*x-2.*t-.3)));
    }
    color*=strength;
    float scale=size.y/1080.;
    float pixels=radius*scale;
    radius=max(1.05,pixels);
    color*=sq(pixels/radius);
    gl_Position=vec4(clipAt(x,y),0.,1.);
    gl_PointSize=2.*radius*(i>=53700 && r<.68 ? 6. : (radius>2.1 || e>.97 ? 3.8 : 1.));
    radius=gl_PointSize/(2.*radius);
}
