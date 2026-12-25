#version 330
#extension GL_ARB_separate_shader_objects : require

// 피 안개: 구 안의 연기 밀도를 시선 방향으로 조금씩 더해 가며 그린다.
// 장면의 깊이를 읽어서, 벽이나 몸 뒤에 있는 부분은 그리지 않는다.
layout(std140) uniform VolumeUniforms {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 ViewportDepth;
    vec4 CloudSphere;
    vec4 CloudMotion;
    vec4 CloudLook;
};

uniform sampler2D SceneDepth;

layout(location = 0) in vec2 screenNdc;
layout(location = 0) out vec4 fragColor;

#define CloudCenter CloudSphere.xyz
#define CloudRadius CloudSphere.w
#define CloudDirection CloudMotion.xyz
#define CloudAge CloudMotion.w
#define CloudStrength CloudLook.x
#define CloudSeed CloudLook.y
#define CloudLight CloudLook.z

vec3 unproject(vec2 ndc, float depth) {
    float clipDepth = depth * ViewportDepth.z + ViewportDepth.w;
    vec4 point = InverseViewProjection * vec4(ndc, clipDepth, 1.0);
    return point.xyz / point.w;
}

float forwardDepth() {
    return 1.0 - texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
}

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.11369, 0.13787));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float z0 = mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
                   mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y);
    float z1 = mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                   mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y);
    return mix(z0, z1, f.z);
}

float density(vec3 p) {
    float along = dot(p, CloudDirection);
    float envelope = 1.0 - smoothstep(0.18, 1.0, length(p - 0.26 * along * CloudDirection));
    envelope *= 1.0 - smoothstep(0.78, 1.0, length(p));
    vec3 q = p * (3.8 - 0.8 * CloudAge) + vec3(19.0, 37.0, 71.0) * CloudSeed;
    q -= CloudAge * (0.8 * CloudDirection + vec3(0.0, 1.15, 0.0));
    float wisps = 0.73 * noise(q) + 0.27 * noise(q * 2.1 + 5.7);
    return envelope * smoothstep(0.22, 0.80, wisps);
}

void main() {
    vec3 origin = unproject(screenNdc, 0.0);
    vec3 ray = normalize(unproject(screenNdc, 0.98) - origin);
    vec3 toCenter = CloudCenter - origin;
    float middle = dot(toCenter, ray);
    vec3 lateral = toCenter - middle * ray;
    float chordSquared = CloudRadius * CloudRadius - dot(lateral, lateral);
    if (chordSquared <= 0.0) discard;

    float halfChord = sqrt(chordSquared);
    float start = max(0.0, middle - halfChord);
    float end = middle + halfChord;
    float depth = forwardDepth();
    if (depth < 1.0) end = min(end, dot(unproject(screenNdc, depth) - origin, ray));
    if (end <= start) discard;

    const int steps = 14;
    float stepSize = (end - start) / float(steps);
    vec3 point = (origin + ray * (start + 0.5 * stepSize) - CloudCenter) / CloudRadius;
    vec3 stepVector = ray * (stepSize / CloudRadius);
    float extinction = 6.2 * CloudStrength * stepSize / CloudRadius;
    float transmittance = 1.0;
    vec3 color = vec3(0.0);
    for (int i = 0; i < steps; ++i) {
        float amount = density(point);
        float alpha = 1.0 - exp(-amount * extinction);
        vec3 tint = mix(vec3(0.87, 0.075, 0.084), vec3(0.52, 0.018, 0.032), amount);
        color += transmittance * alpha * tint;
        transmittance *= 1.0 - alpha;
        if (transmittance < 0.02) break;
        point += stepVector;
    }

    float alpha = 1.0 - transmittance;
    if (alpha < 0.002) discard;
    // 그 자리의 밝기만큼만 보인다 (어두운 곳에서 안개가 빛나지 않게)
    fragColor = vec4(color / alpha * CloudLight, alpha);
}
