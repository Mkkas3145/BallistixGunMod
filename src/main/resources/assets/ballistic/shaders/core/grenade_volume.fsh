#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Gas {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 OriginDepth;
    vec4 TimeKindLightSeed;
    vec4 Params;
    vec4 Channels[32];
    vec4 Density[972];
};

uniform sampler2D SceneDepth;
layout(location=0) in vec2 screenNdc;
layout(location=0) out vec4 fragColor;
#define age TimeKindLightSeed.x
#define ambient TimeKindLightSeed.z
#define seed TimeKindLightSeed.w

float hash(vec3 p) {
    p=fract(p*vec3(.1031,.11369,.13787));
    p+=dot(p,p.yzx+19.19);
    return fract((p.x+p.y)*p.z);
}
float noise3(vec3 p) {
    vec3 q=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    vec3 u=vec3(1,0,0),v=u.yxz,w=u.yzx;
    return mix(mix(mix(hash(q),hash(q+u),f.x),mix(hash(q+v),hash(q+v+u),f.x),f.y),
               mix(mix(hash(q+w),hash(q+w+u),f.x),mix(hash(q+w+v),hash(q+1.),f.x),f.y),f.z);
}
float cell(int i) { return Density[i>>2][i&3]; }
float row(int i,float x) { return mix(cell(i),cell(i+1),x); }
vec4 patchSample(int i) {
    float y=cell(i);
    return y< -3.?vec4(0.):vec4(y,cell(i+324),cell(i+648),1.);
}
float field(vec3 p) {
    vec3 q=clamp(p*2.+vec3(8.5,2.5,8.5),vec3(0.),vec3(16.999,10.999,16.999));
    ivec3 b=ivec3(q);
    int i=b.x+18*b.y+216*b.z;
    vec3 f=fract(q);
    return mix(mix(row(i,f.x),row(i+18,f.x),f.y),
               mix(row(i+216,f.x),row(i+234,f.x),f.y),f.z);
}
float cutDensity(vec3 p,float turbulence) {
    float result=1.;
    for (int i=0;i<int(Params.x);i++) {
        vec4 a=Channels[2*i], v=Channels[2*i+1];
        vec3 r=p-a.xyz;
        vec3 perp=r-v.xyz*clamp(dot(r,v.xyz)*v.w,0.,1.);
        float progress=clamp(a.w,0.,1.);
        float width=.34*(1.-progress*progress)+.065*turbulence;
        float r2=dot(perp,perp);
        float hole=smoothstep(width*width*.32,width*width*1.65,r2);
        result*=mix(hole,1.,smoothstep(.48,1.,progress));
    }
    return result;
}

void main() {
    float depth=1.-texelFetch(SceneDepth,ivec2(gl_FragCoord.xy),0).r;
    vec4 point=InverseViewProjection*vec4(screenNdc,1.+depth*OriginDepth.w,1.);
    vec3 ray=normalize(point.xyz);
    float limit=depth>=.9999999?10000.:length(point.xyz)/max(abs(point.w),.000001);
    vec3 origin=-OriginDepth.xyz;
    vec3 inv=1./(ray+vec3(1e-8));
    bool fire=TimeKindLightSeed.y>2.5;
    bool smoke=TimeKindLightSeed.y>1.5 && !fire;
    vec3 bmin=smoke?vec3(-4.25,-1.25,-4.25):vec3(-4.);
    vec3 bmax=smoke?vec3(4.25,4.25,4.25):vec3(4.);
    vec3 a=(bmin-origin)*inv,b=(bmax-origin)*inv;
    vec3 lo=min(a,b),hi=max(a,b);
    float start=max(0.,max(lo.x,max(lo.y,lo.z)));
    float end=min(limit,min(hi.x,min(hi.y,hi.z)));
    if (end<=start) discard;

    float ds=max(smoke?.205:.12,(end-start)/52.);
    float t=start+ds*(.35+.3*hash(vec3(gl_FragCoord.xy,13.)));
    vec4 sum=vec4(0.);
    float light=.24+.76*ambient;
    for (int k=0;k<53 && t<end && sum.a<.996;k++,t+=ds) {
        vec3 p=origin+ray*t;
        float rho;
        vec3 color;
        if (fire) {
            float r=length(p.xz);
            if (r>3.1) continue;
            vec2 patchUV=p.xz*2.+8.+.23*sin(p.zx*5.+seed+p.y*3.);
            ivec2 ij=ivec2(floor(patchUV));
            int id=ij.x+18*ij.y;
            vec2 f=fract(patchUV);
            vec4 terrain=mix(mix(patchSample(id),patchSample(id+1),f.x),
                             mix(patchSample(id+18),patchSample(id+19),f.x),f.y);
            if (terrain.w<.14) continue;
            float y=p.y-terrain.x/terrain.w;
            if (y<0. || y>3.25) continue;
            float ignition=terrain.y/terrain.w;
            float life=terrain.z/terrain.w;
            float localTime=age-ignition;
            float fade=smoothstep(.14,.93,terrain.w)*smoothstep(-.5,3.7,localTime)*(1.-smoothstep(life-21.,life,age));
            if (fade<.003) continue;
            float sway=sin(p.x*2.2+seed+age*.24)*.24+sin(p.z*3.-age*.16)*.18;
            vec3 q=p*vec3(2.7,1.18,2.7)+vec3(seed+y*(sway+.36),-age*.163,age*.019+sway*y);
            float n=noise3(q)*.69+noise3(q*2.31)*.22+noise3(q*4.85)*.09;
            float surge=.61*exp(-.013*(localTime-4.)*(localTime-4.));
            float heat=(n-.25)*2.14+.27-y*.95-.14*r-.56*(1.-fade)+sway+surge;
            float soot=smoothstep(.34,.77,n)*smoothstep(.68,1.8,y)*(1.-smoothstep(1.85,3.25,y));
            float flame=smoothstep(.0,.58,heat);
            color=mix(vec3(.11,.095,.09)*light,vec3(1.,.19,.014),flame);
            color=mix(color,vec3(1.,.89,.32),smoothstep(.3,.98,heat));
            rho=(flame*4.9+soot*.53)*fade*(1.-smoothstep(2.2,3.05,r+sway*.53));
        } else if (smoke) {
            float base=field(p);
            if (base<.003) continue;
            vec3 q=p*1.36+vec3(seed*.31,-age*.035,age*.009);
            float n=noise3(q)+.53*noise3(q*2.78+age*.017)+.24*noise3(q*6.1)-.885;
            float radial=length(vec3(p.x,(p.y-.85)*1.42,p.z));
            float envelope=1.-smoothstep(2.35,4.13,radial-.93*n);
            base*=envelope;
            rho=base*max(.08,1.+n*2.12)*5.65*cutDensity(p,n);
            rho*=1.-smoothstep(Params.y-51.,Params.y,age);
            float illumination=clamp(.59+.068*p.y+.32*n-.24*base,.25,.94);
            color=vec3(.96,.985,1.)*light*illumination;
        } else {
            float d=length(p);
            rho=6.*(1.-smoothstep(.08,1.26,d))*(1.-smoothstep(.35,5.,age));
            color=vec3(1.,.985,.93);
        }
        float alpha=(1.-sum.a)*(1.-exp(-ds*rho));
        sum+=vec4(color,1.)*alpha;
    }
    if (sum.a<.002) discard;
    fragColor=vec4(sum.rgb/sum.a,sum.a>.992?1.:sum.a);
}
