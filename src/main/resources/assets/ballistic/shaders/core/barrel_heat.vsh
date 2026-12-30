#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Plume {
    vec4 origin; // UV of muzzle, projected size
    vec4 barrel; // end of heating region, depth, local light
    vec4 flow;   // thermal load, time, unused, visibility
};
layout(location=0) out vec2 uv;
layout(location=1) out vec2 p;

const vec2 corners[6] = vec2[6](vec2(0,0),vec2(1,0),vec2(1,1),vec2(0,0),vec2(1,1),vec2(0,1));
void main() {
    vec2 lo = min(vec2(-.19,0.), barrel.xy-vec2(.19,0.));
    vec2 hi = max(vec2(.19,.47), barrel.xy+vec2(.19,.47));
    p = mix(lo,hi,corners[gl_VertexIndex]);
    uv = origin.xy+p*origin.zw;
    gl_Position = vec4(uv*2.-1.,0.,1.);
}
