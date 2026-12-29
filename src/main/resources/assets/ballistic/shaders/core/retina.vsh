#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) out vec2 uv;
const vec2 Corners[6]=vec2[6](vec2(0,0),vec2(1,0),vec2(1,1),vec2(0,0),vec2(1,1),vec2(0,1));
void main() {
    uv=Corners[gl_VertexIndex];
    gl_Position=vec4(uv*2.-1.,0.,1.);
}
