in vec3 color;
in float offset;
out vec4 frag;
void main() {
    float f=sq(1.-.15*offset*offset);
    frag=vec4(color*sq(sq(f)),1.);
}
