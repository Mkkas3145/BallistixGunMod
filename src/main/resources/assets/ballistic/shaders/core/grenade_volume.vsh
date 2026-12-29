#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Gas {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 OriginDepth;
    vec4 TimeKindLightSeed;
    vec4 Params;
#ifndef BLAST_VOLUME
    vec4 Channels[32];
    vec4 Density[972];
#endif
};

layout(location=0) out vec2 screenNdc;
const vec2 Corners[6]=vec2[6](vec2(0,0),vec2(1,0),vec2(1,1),vec2(0,0),vec2(1,1),vec2(0,1));
void main() {
    screenNdc=mix(ClipBounds.xy,ClipBounds.zw,Corners[gl_VertexIndex]);
    gl_Position=vec4(screenNdc,0.,1.);
}
