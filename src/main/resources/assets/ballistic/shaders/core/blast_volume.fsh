#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Gas {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 OriginDepth;
    vec4 TimeKindLightSeed;
    vec4 Params; // radius, loft, soot fade, dust radius
};

uniform sampler2D SceneDepth;
uniform sampler2D Lattice;
layout(location=0) in vec2 screenNdc;
layout(location=0) out vec4 fragColor;
#define age TimeKindLightSeed.x
#define ambient TimeKindLightSeed.z
#define seed TimeKindLightSeed.w

// The two channels contain consecutive Z slices of the same wrapped lattice.
// One bilinear read and a Z interpolation replace eight hashes per octave.
float noise3(vec3 p) {
    vec3 q=floor(p), f=p-q;
    f=f*f*(3.-2.*f);
    vec2 uv=q.xy+q.z*vec2(37.,17.)+f.xy;
    vec2 pair=textureLod(Lattice,(uv+.5)/vec2(textureSize(Lattice,0)),0.).rg;
    return mix(pair.r,pair.g,f.z);
}

void main() {
    float depth=1.-texelFetch(SceneDepth,ivec2(gl_FragCoord.xy),0).r;
    vec4 point=InverseViewProjection*vec4(screenNdc,1.+depth*OriginDepth.w,1.);
    vec3 ray=normalize(point.xyz), origin=-OriginDepth.xyz;
    float limit=depth>=.9999999?10000.:length(point.xyz)/max(abs(point.w),.000001);
    vec3 inv=1./(ray+vec3(1e-8));
    vec3 a=(-4.-origin)*inv,b=(4.-origin)*inv;
    vec3 lo=min(a,b),hi=max(a,b);
    float start=max(0.,max(lo.x,max(lo.y,lo.z)));
    float end=min(limit,min(hi.x,min(hi.y,hi.z)));
    if (end<=start) discard;
    float ds=max(.12,(end-start)/52.);
    float jitter=textureLod(Lattice,gl_FragCoord.xy/vec2(textureSize(Lattice,0)),0.).r;
    float t=start+ds*(.35+.3*jitter);
    float radius=Params.x, loft=Params.y, fade=Params.z, ring=Params.w;
    vec3 center=vec3(.41*loft,.17+1.65*loft,.16*loft);
    float dustGain=smoothstep(.35,2.3,age)*(1.-smoothstep(5.,23.,age))*2.7;
    float shockGain=.45*(1.-smoothstep(1.2,5.,age));
    float light=.24+.76*ambient;

    // After the dust settles only the rising plume can contribute. Intersect
    // its support and keep the original ray sample positions inside it.
    if (dustGain==0.) {
        vec3 v=origin-center;
        float h=dot(v,ray);
        float rMax=radius*(1.765+.913*(1.-loft));
        float det=h*h-dot(v,v)+rMax*rMax;
        if (det<=0.) discard;
        float span=sqrt(det);
        t+=max(0.,ceil((-h-span-t)/ds))*ds;
        end=min(end,-h+span);
    }
    vec4 sum=vec4(0.);
    for (int k=0;k<53 && t<end && sum.a<.996;k++,t+=ds) {
        vec3 p=origin+ray*t;
        vec3 r=p-center;
        float len=length(r);
        float d=len/radius;
        bool core=d<=1.92 || abs(p.y)<=.83;
        bool skirt=dustGain>0. && abs(p.y)<.99;
        if (!core && !skirt && shockGain==0.) continue;

        vec3 q=r*(2.8/radius)+vec3(seed,-age*.092,0);
        float eddy=noise3(q*1.7+age*.063);
        float n=noise3(q+eddy*.77)*.55+eddy*.23+noise3(q*4.3)*.15+noise3(q*9.)*.07;
        float jet=noise3(r*(4.5/max(.01,len))+seed);
        float j=max(0.,jet-.36)*1.6;
        float shell=.85-d+(n-.5)*1.39+j*j*j*(1.-loft)*.85;
        float soot=smoothstep(-.22,.2,shell)*fade*4.5;
        float dust=0.;
        if (skirt) {
            float crest=abs(length(p.xz)-ring+.65*(n-.5));
            dust=(1.-smoothstep(.0,.4+.76*loft,crest))*(1.-smoothstep(.0,.33+n*.66,abs(p.y)))*dustGain;
        }
        float rho=soot+dust;
        if (shockGain>0.) rho+=shockGain*(1.-smoothstep(0.,.12,abs(length(p)-age*.79)));
        if (rho<=0.) continue;

        vec3 color=vec3(.23,.217,.20)*light*(.4+.85*n+.13*r.y);
        if (age<14. || .41*shell-.23*d>.08) {
            float hot=1.-smoothstep(.7,8.3,age+2.5*d-5.1*n);
            vec3 ember=mix(vec3(.96,.12,.009),vec3(1.,.66,.13),smoothstep(.15,.68,hot));
            ember=mix(ember,vec3(1.,.992,.84),smoothstep(.64,1.,hot+.4*shell));
            color=mix(color,ember,smoothstep(.08,.71,hot+.41*shell-.23*d));
        }
        if (skirt) color=mix(color,vec3(.59,.49,.36)*light*(.76+.62*n),dust/(dust+soot+.001));
        float alpha=(1.-sum.a)*(1.-exp(-ds*rho));
        sum+=vec4(color,1.)*alpha;
    }
    if (sum.a<.002) discard;
    fragColor=vec4(sum.rgb/sum.a,sum.a>.992?1.:sum.a);
}
