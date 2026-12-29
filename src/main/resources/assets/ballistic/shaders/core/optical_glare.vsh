#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Glare {
    vec4 source;
    vec4 screen;
    vec4 energy;
};
uniform sampler2D SceneDepth;
layout(location=0) out vec2 offset;
layout(location=1) out float gain;

const vec2 corners[6] = vec2[6](vec2(-1,-1),vec2(1,-1),vec2(1,1),
                                vec2(-1,-1),vec2(1,1),vec2(-1,1));
float visibleAt(vec2 delta) {
    vec2 uv = source.xy*.5+.5+delta*screen.w/screen.xy;
    float depth = textureLod(SceneDepth,uv,0.0).r;
    return step(depth, source.z * (1.0 + .024/source.w));
}
void main() {
    float vis = 4.0*visibleAt(vec2(0));
    vis += visibleAt(vec2(1,0)) + visibleAt(vec2(-1,0));
    vis += visibleAt(vec2(0,1)) + visibleAt(vec2(0,-1));
    gain = energy.x * vis * .125;
    offset = 12.0*corners[gl_VertexIndex];
    gl_Position = vec4(source.xy + offset*2.0*screen.z/screen.xy,0,1);
}
