out vec3 color;
out float offset;
void main() {
    int row=gl_InstanceID;
    float u=float(gl_VertexID/2)/256.;
    float x=world(u);
    float z=(float(row)+.5)/160.-1.;
    float y, width;
    if(row<320) {
        y=foldAt(x,z);
        float f=wave(z*11.+4.*x+t), g=wave(z*29.-9.*x-2.*t);
        float l=(.18+.82*sq(f))*(1.-z*z)*focusAt(x);
        color=mix(blue,silk,.63*sq(g)*paneAt(x))*l*(.059+(row%5==0 ? .105*g : 0.));
        width=1.18+z*z*3.;
    } else if(row<480) {
        float r=(float(row-320)+.25)/160.;
        y=distant(x)+r*(.17*sin(x*5.+.88*sin(2.*t+.4))-.055)+.18*r*r;
        width=2.+r*6.;
        color=blue*(.026*sq(1.-r)*(.2+wave(x*8.+r*9.+t)));
    } else {
        float core=focusAt(x)*(.18+1.35*sq(wave(10.*x-2.*t-.3)));
        y=row<483 ? streamAt(x) : crest(x);
        if(row==480) { width=36.; color=gold*4.7*core; }
        else if(row==481) { width=7.; color=amber*1.1*core; }
        else if(row==482) { width=1.1; color=amber*.37*core; }
        else if(row==483) { width=13.; color=silk*1.08*focusAt(x); }
        else { width=1.3; color=silk*.063*focusAt(x)*wave(9.*x-2.*t); }
    }
    width=max(width,1080./size.y);
    color/=width;
    offset=(gl_VertexID%2==0 ? -1.8 : 1.8);
    gl_Position=vec4(clipAt(x,y+offset*width/1080.),0.,1.);
}
