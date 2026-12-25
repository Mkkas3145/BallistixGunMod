#version 330
#extension GL_ARB_separate_shader_objects : require

// 총구 불빛: 이미 그려진 장면에서, 불빛 가까이 있는 면을 밝게 한다.
// 장면의 깊이로 각 픽셀의 위치를 되찾고, 이웃 픽셀과의 차이로 면의 방향을 구한다.
// 결과는 "원래 색 x 배율" 로 섞인다. 한 번에 2배까지만 밝힐 수 있어서 같은 것을 세 번 겹쳐 그린다.
layout(std140) uniform LightUniforms {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 ViewportDepth;
    vec4 LightSphere;
    vec4 LightLook;
};

uniform sampler2D SceneDepth;

layout(location = 0) in vec2 screenNdc;
layout(location = 0) out vec4 fragColor;

#define LightCenter LightSphere.xyz
#define LightRadius LightSphere.w
#define LightStrength LightLook.x
#define LightTint LightLook.yzw

vec3 unproject(vec2 ndc, float depth) {
    float clipDepth = depth * ViewportDepth.z + ViewportDepth.w;
    vec4 point = InverseViewProjection * vec4(ndc, clipDepth, 1.0);
    return point.xyz / point.w;
}

void main() {
    float depth = 1.0 - texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    vec3 point = unproject(screenNdc, depth);
    // 면의 방향은 버리기 전에 구해야 한다 (버린 픽셀 옆에서는 이웃과의 차이를 믿을 수 없다)
    vec3 normal = cross(dFdx(point), dFdy(point));
    if (depth >= 1.0) discard; // 하늘

    vec3 toLight = LightCenter - point;
    float distance = length(toLight);
    float falloff = clamp(1.0 - distance / LightRadius, 0.0, 1.0);
    if (falloff <= 0.0) discard;
    falloff *= falloff;

    float facing = 1.0;
    float normalLength = length(normal);
    if (normalLength > 1.0e-12 && distance > 1.0e-4) {
        normal /= normalLength;
        if (dot(normal, point) > 0.0) normal = -normal; // 카메라(원점)를 보는 쪽
        // 등진 면도 조금은 밝힌다 (잎·풀처럼 방향이 들쭉날쭉한 곳이 얼룩지지 않게)
        facing = 0.4 + 0.6 * max(dot(normal, toLight / distance), 0.0);
    }

    vec3 gain = 1.0 + LightStrength * falloff * facing * LightTint;
    fragColor = vec4(pow(gain, vec3(1.0 / 3.0)) - 1.0, 1.0);
}
