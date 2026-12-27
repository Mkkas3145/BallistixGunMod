#version 330
#extension GL_ARB_separate_shader_objects : require

// 월드에 남는 연기를 먼저 그리고 그 위에 흐르는 불줄기를 합성한다.
// 두 볼륨 모두 장면 깊이에서 멈춘다. 불의 난류는 프레임마다 보간한 이동량을 따라 흐른다.
layout(std140) uniform FlameUniforms {
    mat4 InverseViewProjection;
    vec4 ClipBounds;
    vec4 ViewportDepth;
    vec4 StreamInfo;    // 마디 수, 가장 가까운 거리, 가장 먼 거리, 주변의 밝기 (0~1)
    vec4 StreamLook;    // 시각 (초), 월드 무늬를 위한 카메라 상대 위치
    vec4 Nodes[40];     // 마디마다 둘: (자리 xyz, 굵기), (나이 0~1, 떠난 시각, 다음 마디와 이어졌는가 + 2 x 면에 붙었는가, 씨앗). 연기는 플래그 4.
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
// off = 줄기의 축에서 벗어난 벡터, info = (굵기, 나이, 면에 붙은 정도)
float nearest(vec3 p, out vec3 off, out vec3 info) {
    int count = int(StreamInfo.x);
    float best = 1.0e9;
    float bestDistance = 1.0e9;
    off = vec3(0.0);
    info = vec3(1.0, 1.0, 0.0);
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
        if (rho < best) {
            best = rho;
            off = away;
            info = vec3(radius, mix(am.x, bm.x, h), mix(step(1.5, flags), step(1.5, bm.z), h));
        }
    }
    return bestDistance;
}

// 구름 사이의 겹침은 부드럽게 합치고, 밀도 무늬는 모든 구름이 공유한다.
vec4 smokeColumn(vec3 origin, vec3 ray, float t, float end, float jitter) {
    vec3 sum = vec3(0.0);
    float through = 1.0;
    float time = StreamLook.x;
    for (int k = 0; k < 64 && t < end && through > 0.015; ++k) {
        vec3 p = origin + ray * t;
        float gap = 1000.0, fill = 0.0, warm = 0.0;
        for (int j = 0; j < int(StreamInfo.x); ++j) {
            vec4 ball = Nodes[j * 2];
            float age = Nodes[j * 2 + 1].x;
            float d = length(p - ball.xyz);
            gap = min(gap, d - 1.45 * ball.w);
            float fade = smoothstep(0.0, 0.18, age) * (1.0 - smoothstep(0.56, 1.0, age));
            float weight = fade * (1.0 - smoothstep(0.12, 1.45, d / ball.w));
            fill += weight;
            warm = max(warm, weight * (1.0 - smoothstep(0.08, 0.45, age)));
        }
        if (gap > 0.0) {
            t += max(0.08, gap * 0.96);
            continue;
        }
        float stride = min(0.19, end - t);
        if (fill > 0.005) {
            vec3 q = p + StreamLook.yzw + ray * (stride * (0.3 + jitter * 0.4)) - vec3(0.0, time * 3.1, 0.0);
            float swell = noise(q * 1.15);
            float roll = noise(q * 2.6 + swell * 1.8 + vec3(0, time * 0.57, 0));
            float grain = noise(q * 6.8 + roll);
            float cloud = swell * 0.51 + roll * 0.33 + grain * 0.16;
            float density = smoothstep(0.40, 0.86, cloud + min(fill, 1.4) * 0.34) * min(1.0, fill * 2.5);
            float a = 1.0 - exp(-density * stride * 2.45);
            vec3 ash = mix(vec3(0.205, 0.21, 0.23), vec3(0.052, 0.046, 0.05), cloud);
            ash *= (0.27 + 0.73 * StreamInfo.w) * (1.0 - 0.45 * density);
            ash += vec3(0.59, 0.13, 0.024) * warm * (1.15 - cloud);
            sum += through * a * ash;
            through *= 1.0 - a;
        }
        t += stride;
    }
    return vec4(sum, 1.0 - through);
}

// 가는 심지는 볼륨 표본 사이에 놓이거나 한 픽셀보다 작아도 이어져야 한다.
// 실제로 연결된 마디만 시선에 수직인 평면에 투영해서 가장 가까운 점을 찾는다.
float wickCoverage(vec3 origin, vec3 ray, float end, float pixelAngle) {
    float coverage = 0.0;
    for (int i = 0; i + 1 < int(StreamInfo.x); ++i) {
        vec4 meta = Nodes[2 * i + 1];
        if (meta.x >= 0.64) break;
        if (mod(meta.z, 2.0) < 0.5) continue;
        vec4 a = Nodes[2 * i];
        vec4 b = Nodes[2 * i + 2];
        vec3 delta = b.xyz - a.xyz;
        vec3 side = delta - ray * dot(delta, ray);
        float h = clamp(dot(origin - a.xyz, side) / max(dot(side, side), 1.0e-9), 0.0, 1.0);
        vec3 point = a.xyz - origin + delta * h;
        float along = dot(point, ray);
        if (along <= 0.0 || along >= end) continue;
        float age = mix(meta.x, Nodes[2 * i + 3].x, h);
        float pixel = max(pixelAngle * along, 0.0001);
        float halfWidth = max(0.15 * mix(a.w, b.w, h), 0.70 * pixel);
        float dist = length(point - ray * along);
        float line = 1.0 - smoothstep(halfWidth - 0.55 * pixel, halfWidth + 0.55 * pixel, dist);
        coverage = max(coverage, line * (1.0 - smoothstep(0.27, 0.64, age)));
    }
    return coverage;
}

void main() {
    vec3 origin = unproject(screenNdc, 0.0);
    vec3 ray = normalize(unproject(screenNdc, 0.98) - origin);
    float pixelAngle = max(length(dFdx(ray)), length(dFdy(ray)));
    float end = StreamInfo.z;
    float depth = 1.0 - texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    if (depth < 1.0) end = min(end, dot(unproject(screenNdc, depth) - origin, ray));

    // 걸음의 시작을 픽셀마다 조금씩 달리해서 층이 진 무늬를 흩는다
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float t = max(StreamInfo.y, 0.0) + 0.02;
    float time = StreamLook.x;
    if (Nodes[1].z > 3.5) {
        fragColor = smokeColumn(origin, ray, t, end, jitter);
        return;
    }
    float transmittance = 1.0;
    vec3 color = vec3(0.0);
    vec3 glow = vec3(0.0);
    bool first = true;
    for (int i = 0; i < MAX_STEPS; ++i) {
        if (t >= end) break;
        vec3 p = origin + ray * t;
        vec3 off;
        vec3 info;
        float outside = nearest(p, off, info);
        if (outside > 0.0) {
            t += max(outside * 0.95, 0.05);
            continue;
        }
        float radius = info.x;
        float age = info.y;
        float landed = info.z;
        float stepSize = clamp(radius * 0.20, 0.016, 0.19);
        if (first) {
            // 줄기에 처음 들어선 자리에서만 흩는다 (빈 곳을 건너뛰는 걸음까지 흩으면 가장자리가 거칠어진다)
            t += stepSize * (0.3 + jitter * 0.4);
            first = false;
            continue;
        }
        stepSize = min(stepSize, end - t);

        // 중심은 가늘게 유지하고 외곽은 위쪽으로 더 길게 말려 올라간다.
        vec3 q = off / radius;
        float expansion = smoothstep(0.035, 0.34, age);
        float rho = length(q);
        vec3 shape = q;
        shape.y *= q.y > 0.0 ? 0.76 : 1.29;
        float width = mix(0.29, 0.88, expansion) + 0.13 * landed;

        // 축을 따라 이동하는 큰 소용돌이와 그 표면을 타는 작은 불꽃.
        vec3 world = p + StreamLook.yzw;
        vec3 drift = vec3(0, 1.35, 0);
        vec3 flow = world - drift * time;
        float roll = noise(flow * 1.85);
        float fold = noise(flow * 4.2 + vec3(roll * 2.0, -time, -roll));
        float lace = noise(flow * 10.8 + fold * 1.6 - vec3(0.0, time * 1.8, 0.0));
        float detail = noise(flow * 24.0 + lace * 1.3);
        float turbulence = 0.51 * roll + 0.27 * fold + 0.15 * lace + 0.07 * detail;
        float edge = length(shape) / width + (turbulence - 0.5) * 2.65;
        float envelope = 1.0 - smoothstep(1.21, REACH, rho);
        float fuel = 1.0 - smoothstep(0.54, 0.84, age + (fold - 0.5) * 0.20 - landed * 0.09);
        float flame = (1.0 - smoothstep(0.78, 1.07, edge)) * envelope * fuel;
        float core = (1.0 - smoothstep(0.055, 0.24, rho)) * (1.0 - smoothstep(0.24, 0.61, age));
        float density = max(core, flame);
        if (density < 0.001) {
            t += stepSize * 1.4;
            continue;
        }
        float heat = clamp(1.05 - 0.73 * edge - 0.30 * max(q.y, 0.0)
                + 0.57 * (lace - 0.5) + 0.38 * (detail - 0.5) - 0.28 * age, 0.0, 1.0);
        heat = max(heat, core);
        vec3 fire = mix(vec3(0.76, 0.044, 0.005), vec3(1.0, 0.36, 0.008), smoothstep(0.02, 0.36, heat));
        fire = mix(fire, vec3(1.0, 0.83, 0.055), smoothstep(0.32, 0.66, heat));
        fire = mix(fire, vec3(1.0, 0.98, 0.83), smoothstep(0.60, 0.96, heat));
        float mass = density * stepSize / radius;
        float alpha = 1.0 - exp(-mass * (1.8 + core * 4.0));
        color += transmittance * alpha * fire * (0.86 + 1.35 * heat);
        glow += transmittance * fire * mass * (heat * heat * 2.2 + 3.2 * core);
        transmittance *= 1.0 - alpha;
        if (transmittance < 0.012) break;
        t += stepSize;
    }
    float alpha = 1.0 - transmittance;
    float wick = transmittance > 0.02 ? wickCoverage(origin, ray, end, pixelAngle) : 0.0;
    if (alpha + wick < 0.002) discard;
    vec3 lit = color + glow;
    vec3 flameColor = 1.0 - exp(-lit * 1.72);
    // 빈 부분만 채워 기존 불꽃의 밝기와 색을 보존한다.
    float fill = max(wick - alpha, 0.0);
    fragColor = vec4(min(flameColor + fill * vec3(1.0, 0.95, 0.72), vec3(1.0)), alpha + fill);
}
