in vec3 color;
in float radius;
out vec4 frag;
void main() {
    vec2 p=(gl_PointCoord*2.-1.)*radius;
    float d=dot(p,p);
    float gain=sq(max(0.,1.-d));
    if (radius>1.1) gain+=.051*sq(max(0.,1.-d/14.44));
    if (radius>4.) gain+=.025*sq(max(0.,1.-d/36.));
    frag=vec4(color*gain,1.);
}
