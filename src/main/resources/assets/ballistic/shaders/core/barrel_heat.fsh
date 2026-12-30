#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Plume {
    vec4 origin; // UV of muzzle, projected size
    vec4 barrel; // end of heating region, depth, local light
    vec4 flow;   // thermal load, time, unused, visibility
};
uniform sampler2D Scene;
uniform sampler2D SceneDepth;
layout(location=0) in vec2 uv;
layout(location=1) in vec2 p;
layout(location=0) out vec4 fragColor;

float hash(vec2 q) {
    vec3 a = fract(q.xyx*vec3(.1031,.1030,.0973));
    a += dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}

float noise(vec2 q) {
    vec2 i = floor(q), f = fract(q);
    f = f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y)-.5;
}

void main() {
    // Reversed depth. A nearer wall must also occlude the heat source.
    if (barrel.z >= 0. && max(texture(SceneDepth,origin.xy).r,texture(SceneDepth,uv).r) > barrel.z*1.025) discard;

    if (barrel.z < 0. && texture(SceneDepth, uv).r > -barrel.z) discard;
    float h = flow.x;
    float t = flow.y;
    float lift = smoothstep(.12,1.22,h);
    vec2 q = p;
    float along = clamp(dot(q-vec2(0,.10),barrel.xy)/max(dot(barrel.xy,barrel.xy),.0001),0.,1.);
    vec2 hot = q-barrel.xy*along;
    float air = smoothstep(.015,.085,hot.y)*(1.-smoothstep(.09,.46,hot.y))
              * (1.-smoothstep(.015,.18,abs(hot.x)));
    if (air < .001) discard;

    vec2 a = vec2(q.x*7.,q.y*5.-t*1.68);
    float curl = noise(a+vec2(t*.32,0.));
    float fold = noise(a.yx*2.13+vec2(-t*.63,curl*1.7));
    vec2 eddy = a*4.7+vec2(2.6*fold,1.7*curl-t*1.1);
    float n = noise(eddy);
    float m = noise(eddy.yx*1.68+vec2(8.,t*.46));
    // Screen refraction samples the actual background. Cap the shift at six pixels.
    vec2 warp = vec2(n+.62*fold,m*.61+curl*.5)*air*lift*flow.w;
    vec2 shift = min(origin.zw*.018,6./vec2(textureSize(Scene,0)))*warp;
    if (barrel.z < 0. && texture(SceneDepth, uv+shift).r > -barrel.z) shift = vec2(0.);
    vec3 background = texture(Scene,uv+shift).rgb;
    fragColor = vec4(background,1.);
}
