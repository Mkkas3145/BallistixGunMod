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
    vec4 GlassUp;       // 모델 좌표의 하늘 방향, 코팅 반사의 세기
    vec4 GlassSun;      // 모델 좌표의 태양 방향, 눈과 렌즈 평면 사이의 거리
    vec4 GlassEast;     // 모델 좌표의 동쪽 방향, 직사광 노출도
    vec4 GlassSky[12];  // 방위별로 4개 고도에서 측정한 개방도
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
