#version 330
#extension GL_ARB_separate_shader_objects : require

// 피 안개 하나가 화면에서 차지하는 사각형만 그린다 (정점 버퍼 없이 정점 번호로 모서리를 만든다).
layout(std140) uniform VolumeUniforms {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 ViewportDepth;
    vec4 CloudSphere;
    vec4 CloudMotion;
    vec4 CloudLook;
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
