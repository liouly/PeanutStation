uniform highp sampler2D field;
out vec4 frag;
void main() {
    vec2 uv=gl_FragCoord.xy/size;
    float u=world(uv.x), v=1.-uv.y;
    float peak=crest(u), pane=paneAt(u);
    float ray=.12*wave(u*54.+t)+.04*wave(u*134.-2.*t);
    vec3 c=vec3(.0011,.0018,.0054);
    c+=vec3(.003,.014,.045)*gauss((u-.45)*1.6)*gauss((v-.38)*2.5);
    c+=vec3(.021,.064,.15)*gauss((v-peak)*4.2)*focusAt(u);
    c+=vec3(.012,.024,.076)*gauss((v-distant(u))*7.8)*(.45+pane);
    c+=vec3(.147,.107,.059)*gauss((u+v*.34-.94-.11*sin(t))*4.3)*gauss((v-.14)*2.8)*(.75+ray);
    c+=vec3(.075,.049,.025)*gauss((v-peak)*7.)*pane;
    c+=vec3(.013,.025,.083)*gauss((u-.92)*3.7)*gauss((v-.85)*4.);
    c+=texture(field,uv).rgb;
    c*=(.98-.55*sq(u-.6)-.94*sq(v-.45))*(.30+.70*clamp((u-.14)*1.8+v*.15,0.,1.));
    float noise=float(hash32(uint(gl_FragCoord.x)+1920u*uint(gl_FragCoord.y))>>8)/16777216.-.5;
    frag=vec4(sqrt(c/(.91+c))+noise*(1.76/255.),1.);
}
