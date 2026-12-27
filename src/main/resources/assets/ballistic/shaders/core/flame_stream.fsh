#version 330
#extension GL_ARB_separate_shader_objects : require

// 화염 방사기의 불줄기. 마디(Nodes)를 이은 굵어지는 관 속을 시선 방향으로 조금씩 나아가며, 그 자리의 불과 연기를 더해 간다.
// 불의 무늬는 "그 불이 분사구를 떠난 시각"에 묶여 있다: 한번 생긴 불덩이는 제 모양을 지닌 채 줄기를 따라 흘러가며 부풀고,
// 식으면서 붉어지다가 검은 연기가 된다. 장면의 깊이를 읽어서 벽 뒤는 그리지 않는다.
layout(std140) uniform FlameUniforms {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 ViewportDepth;
    vec4 StreamInfo;    // 마디 수, 가장 가까운 거리, 가장 먼 거리, 주변의 밝기 (0~1)
    vec4 StreamLook;    // 시각 (초), 쓰지 않음 x3
    vec4 Nodes[40];     // 마디마다 둘: (자리 xyz, 굵기), (나이 0~1, 떠난 시각, 다음 마디와 이어졌는가 + 2 x 면에 붙었는가, 씨앗)
};

uniform sampler2D SceneDepth;

layout(location = 0) in vec2 screenNdc;
layout(location = 0) out vec4 fragColor;

// 무늬가 굵기의 이 배수까지 번져 나온다 (가장자리의 혀)
const float REACH = 1.55;
const int MAX_STEPS = 120;

vec3 unproject(vec2 ndc, float depth) {
    float clipDepth = depth * ViewportDepth.z + ViewportDepth.w;
    vec4 point = InverseViewProjection * vec4(ndc, clipDepth, 1.0);
    return point.xyz / point.w;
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

// 줄기에서 가장 가까운 자리. 돌려주는 값: 겉면까지의 거리 (안쪽이 -).
// off = 줄기의 축에서 벗어난 벡터, info = (굵기, 나이, 떠난 시각, 면에 붙은 정도), seed = 씨앗
float nearest(vec3 p, out vec3 off, out vec4 info, out float seed) {
    int count = int(StreamInfo.x);
    float best = 1.0e9;
    float bestDistance = 1.0e9;
    off = vec3(0.0);
    info = vec4(1.0, 1.0, 0.0, 0.0);
    seed = 0.0;
    for (int i = 0; i < count; ++i) {
        vec4 a = Nodes[2 * i];
        vec4 am = Nodes[2 * i + 1];
        float flags = am.z;
        bool linked = mod(flags, 2.0) > 0.5 && i + 1 < count;
        vec4 b = linked ? Nodes[2 * i + 2] : a;
        vec4 bm = linked ? Nodes[2 * i + 3] : am;
        vec3 ab = b.xyz - a.xyz;
        float h = linked ? clamp(dot(p - a.xyz, ab) / max(dot(ab, ab), 1.0e-6), 0.0, 1.0) : 0.0;
        vec3 away = p - (a.xyz + ab * h);
        float radius = mix(a.w, b.w, h);
        float d = length(away);
        float rho = d / radius;
        bestDistance = min(bestDistance, d - radius * REACH);
        // 겹친 곳에서는 젊은 불이 앞선다 (오래된 큰 연기 덩이가 그 속의 새 불을 덮지 않게)
        float score = rho * (0.7 + 0.6 * mix(am.x, bm.x, h));
        if (score < best) {
            best = score;
            off = away;
            info = vec4(radius, mix(am.x, bm.x, h), mix(am.y, bm.y, h), mix(step(1.5, flags), step(1.5, bm.z), h));
            seed = mix(am.w, bm.w, h);
        }
    }
    return bestDistance;
}

void main() {
    vec3 origin = unproject(screenNdc, 0.0);
    vec3 ray = normalize(unproject(screenNdc, 0.98) - origin);
    float end = StreamInfo.z;
    float depth = 1.0 - texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    if (depth < 1.0) end = min(end, dot(unproject(screenNdc, depth) - origin, ray));

    // 걸음의 시작을 픽셀마다 조금씩 달리해서 층이 진 무늬를 흩는다
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float t = max(StreamInfo.y, 0.0) + 0.02;
    float time = StreamLook.x;
    float light = StreamInfo.w;

    float transmittance = 1.0;
    vec3 color = vec3(0.0);
    vec3 glow = vec3(0.0);
    bool first = true;
    for (int i = 0; i < MAX_STEPS; ++i) {
        if (t >= end) break;
        vec3 p = origin + ray * t;
        vec3 off;
        vec4 info;
        float seed;
        float outside = nearest(p, off, info, seed);
        if (outside > 0.0) {
            t += max(outside * 0.95, 0.05);
            continue;
        }
        float radius = info.x;
        float age = info.y;
        float tau = info.z;
        float landed = info.w;
        float stepSize = clamp(radius * 0.34, 0.035, 0.34);
        if (first) {
            // 줄기에 처음 들어선 자리에서만 흩는다 (빈 곳을 건너뛰는 걸음까지 흩으면 가장자리가 거칠어진다)
            t += stepSize * jitter;
            first = false;
            continue;
        }
        stepSize = min(stepSize, end - t);

        // ---- 무늬: 단면에서의 자리(굵기로 나눈 것)와 떠난 시각으로 읽는다. 그래서 불덩이가 줄기를 따라 흘러가며 같이 부푼다
        vec3 q = off / radius;
        float rho = length(q);
        // 타오를수록 불꽃의 혀가 위로 핥아 올라간다
        vec3 lick = vec3(0.0, -(age * 3.2 + time * 0.9), 0.0);
        // (떠난 시각을 따라 무늬가 바뀌는 빠르기는 단면에서의 굵기와 비슷하게 맞춘다. 훨씬 빠르면 줄기가 원판을 겹쳐 놓은 것처럼 보인다)
        float billow = noise(q * 1.25 + lick + vec3(0.37, 0.21, 0.91) * tau * 2.6);
        float curl = noise(q * 2.9 + lick * 1.7 + vec3(-0.62, 0.33, 0.55) * tau * 6.5);
        float fine = noise(q * 6.3 + lick * 2.6 + vec3(0.48, -0.71, 0.29) * tau * 13.0);
        float turbulence = 0.56 * billow + 0.30 * curl + 0.14 * fine;
        // 분사구 가까이는 불이 훨씬 빠르게 지나가므로 같은 빠르기의 무늬는 길게 늘어져 밋밋한 띠가 된다.
        // 그래서 젊은 쪽에는 떠난 시각을 따라 훨씬 촘촘히 바뀌는 무늬를 쓰고, 나이가 들면서 위의 느린 무늬로 넘어간다
        float young = 1.0 - smoothstep(0.04, 0.34, age);
        if (young > 0.0) {
            float gust = noise(q * 1.5 + vec3(0.37, 0.21, 0.91) * tau * 30.0);
            float streak = noise(q * 3.4 + vec3(-0.62, 0.33, 0.55) * tau * 64.0);
            fine = mix(fine, noise(q * 6.0 + vec3(0.48, -0.71, 0.29) * tau * 120.0), young);
            turbulence = mix(turbulence, 0.5 * gust + 0.32 * streak + 0.18 * fine, young);
        }

        // 가장자리는 나이가 들수록 깊게 파이고 멀리 뻗는다 (분사구 앞은 곧은 줄기, 멀리서는 뭉게뭉게)
        float ragged = mix(0.5, 1.2, smoothstep(0.0, 0.5, age));
        float edge = rho + (turbulence - 0.5) * ragged * 2.0;
        float density = (1.0 - smoothstep(0.62, 1.08, edge)) * (1.0 - smoothstep(1.2, REACH, rho));
        if (density <= 0.001) {
            // 불이 없는 겉 테두리: 성큼 지나간다 (줄기를 따라 비스듬히 보는 시선은 여기를 오래 지난다)
            t += stepSize * 2.5;
            continue;
        }

        // ---- 타고 있는 정도: 가운데와 젊은 쪽이 오래 탄다. 다 타면 연기가 된다
        float burnt = age + (turbulence - 0.5) * 0.7 + rho * 0.10 - landed * 0.16;
        float burning = 1.0 - smoothstep(0.46, 0.78, burnt);
        // 온도: 가운데가 뜨겁고, 나이가 들수록 식는다. 분사구 바로 앞은 온통 뜨겁다
        float heat = clamp(1.0 - 0.62 * edge + 0.7 * (fine - 0.5) + 0.6 * (turbulence - 0.5) - 0.28 * smoothstep(0.08, 0.7, age) + 0.22 * landed, 0.0, 1.0);
        heat = max(heat, (1.0 - smoothstep(0.0, 0.09, age)) * (1.0 - 0.6 * rho)) * burning;

        vec3 fire = mix(vec3(0.96, 0.22, 0.02), vec3(1.0, 0.48, 0.06), smoothstep(0.06, 0.36, heat));
        fire = mix(fire, vec3(1.0, 0.72, 0.20), smoothstep(0.36, 0.68, heat));
        fire = mix(fire, vec3(1.0, 0.93, 0.62), smoothstep(0.68, 1.0, heat));
        float brightness = burning * (0.9 + 1.9 * heat * heat);

        // 연기: 다 탄 자리. 끝으로 갈수록 흩어져 사라진다. 그 자리의 밝기만큼만 보인다 (불 가까이에서는 불빛을 받는다)
        // 연기는 불보다 성기다: 무늬의 짙은 곳에만 남아서 덩어리가 아니라 가닥으로 흩어진다
        float fading = (1.0 - smoothstep(0.78, 1.0, age)) * smoothstep(0.38, 0.62, turbulence);
        vec3 smoke = vec3(0.075, 0.068, 0.062) * (0.35 + 0.65 * light) + vec3(0.30, 0.10, 0.02) * (1.0 - smoothstep(0.5, 0.8, burnt));

        // 불빛을 가리는 정도: 굵기에 맞춰서, 굵은 불덩이나 가는 줄기나 가운데를 지나면 비슷하게 짙다
        float thickness = density * (burning * 1.5 + (1.0 - burning) * 0.9 * fading) / radius;
        float alpha = 1.0 - exp(-thickness * stepSize);
        color += transmittance * alpha * mix(smoke, fire * brightness, burning);
        // 번지는 빛: 가리지 않고 더해지는 몫 (뜨거운 속이 겉을 뚫고 비친다)
        glow += transmittance * fire * (density * burning * heat * heat) * (stepSize / radius) * 0.6;
        transmittance *= 1.0 - alpha;
        if (transmittance < 0.02) break;
        t += stepSize;
    }

    float alpha = 1.0 - transmittance;
    vec3 lit = color + glow;
    if (alpha < 0.002 && max(lit.r, max(lit.g, lit.b)) < 0.002) discard;
    // 밝은 속은 흰빛으로 타 들어가게 눌러 담는다 (그냥 자르면 넓은 면이 한 색으로 뭉친다)
    lit = 1.0 - exp(-lit * 1.75);
    // 결과 = 불빛 + 원래 색 x (1 - 가린 정도)
    fragColor = vec4(lit, alpha);
}
