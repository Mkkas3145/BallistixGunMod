#version 330
#extension GL_ARB_separate_shader_objects : require

// 총구 불빛이 닿는 범위가 화면에서 차지하는 사각형만 그린다.
layout(std140) uniform LightUniforms {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 ViewportDepth;
    vec4 LightSphere;
    vec4 LightLook;
};

layout(location = 0) out vec2 screenNdc;

const vec2 CORNERS[6] = vec2[6](
    vec2(0.0, 0.0), vec2(1.0, 0.0), vec2(1.0, 1.0),
    vec2(0.0, 0.0), vec2(1.0, 1.0), vec2(0.0, 1.0)
);

void main() {
    screenNdc = mix(ClipBounds.xy, ClipBounds.zw, CORNERS[gl_VertexIndex]);
    gl_Position = vec4(screenNdc, 0.0, 1.0);
}
