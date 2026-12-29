#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Exposure { vec4 State; };
uniform sampler2D Live;
uniform sampler2D Imprint;
layout(location=0) in vec2 uv;
layout(location=0) out vec4 fragColor;
float luma(vec3 c) { return dot(c,vec3(.2126,.7152,.0722)); }
void main() {
    float t=max(0.,State.y);
    vec2 d=uv-State.zw;
    d.x*=float(textureSize(Live,0).x)/float(textureSize(Live,0).y);
    float local=exp(-4.6*dot(d,d));
    float recover=smoothstep(.0,.72+.28*local,t);
    float k=State.x*(1.-recover);
    float lens=k*(.007+.004*sin(t*11.));
    vec2 drift=vec2(.011*cos(t*8.),.006*sin(t*13.))*k;
    vec3 focus=texture(Live,uv).rgb;
    vec3 ghost=texture(Imprint,uv).rgb;
    for (int i=0;i<12;i++) {
        float a=float(i)*2.39996;
        vec2 r=vec2(cos(a),sin(a))*sqrt(float(i+1)/12.);
        focus+=texture(Live,uv+r*lens+drift).rgb;
        ghost+=texture(Imprint,uv+r*.0027).rgb;
    }
    focus/=13.;
    ghost/=13.;
    float light=luma(focus);
    float memory=luma(ghost);
    vec3 scene=mix(focus,vec3(light)*vec3(.91,.96,1.06),k*.92);
    vec3 negative=vec3(.75,.87,1.)*(1.-memory)+vec3(.17,.11,.03);
    float retention=State.x*(1.-smoothstep(.09,1.,t));
    scene=mix(scene,negative,retention*(.38+.36*local));
    scene+=retention*local*vec3(.42,.36,.23)+k*k*.52;
    fragColor=vec4(scene,smoothstep(0.,.26,retention));
}
