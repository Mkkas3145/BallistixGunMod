#version 330
#extension GL_ARB_separate_shader_objects : require

// 주변 흐림이 켜지면 화면 전체, 그 밖에는 렌즈가 차지하는 사각형만 그린다.
layout(std140) uniform LensUniforms {
    mat4 ClipToModel;
    vec4 ClipBounds;
    vec4 ViewportDepth;
    vec4 Lens;
    vec4 Axis;
    vec4 Look;
    vec4 ReticleA;
    vec4 ReticleB;
    vec4 ReticleC;
    vec4 Aperture;
    vec4 ReticleD;
    vec4 ReticleE;
    vec4 ReticleColor;
    vec4 ReticleLit;
    vec4 Focus;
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
