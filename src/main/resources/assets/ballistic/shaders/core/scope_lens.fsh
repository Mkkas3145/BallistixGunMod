#version 330
#extension GL_ARB_separate_shader_objects : require

// 스코프 렌즈: 총을 다 그린 뒤, 렌즈 안의 상과 바깥의 초점 흐림을 합성한다.
// 장면은 총까지 다 그린 화면을 복사한 것(Scene)이다. 스코프를 들여다보는 동안에는 렌즈 너머의 총 부품을
// 아예 그리지 않으므로(ScopeView) 그 자리에는 월드만 찍혀 있다.
// 렌즈 원판은 모델 좌표의 평면 z = Lens.z 위에 있고, 픽셀마다 그 평면과 만나는 점을 구해서 원 안인지 판단한다.
layout(std140) uniform LensUniforms {
    mat4 ClipToModel;   // 화면(클립) 좌표 -> 총 모델 좌표
    vec4 ClipBounds;
    vec4 ViewportDepth; // 조준선: 가로선 위 좌우 눈금의 간격, 그 높이, 위쪽 눈금이 끝나는 거리 (0 이면 다른 방향과 같다), 세로선이 시작하는 거리
    vec4 Lens;          // 렌즈 중심 (x, y), 평면의 z, 반지름
    vec4 Axis;          // 조준축이 렌즈 평면과 만나는 점 (x, y), 그 점의 화면 좌표 (x, y)
    vec4 Look;          // 배율, 상이 보이는 범위의 반지름, 상이 보이는 정도 (0~1), 렌즈 왜곡의 세기
    vec4 ReticleA;      // 조준선: 점의 반지름, 원의 반지름, 원의 선 굵기, 눈금이 시작하는 거리
    vec4 ReticleB;      // 조준선: 눈금이 끝나는 거리, 눈금의 굵기, 원의 아래쪽이 트인 각도의 절반 (라디안), 거리 보정 눈금의 개수
    vec4 ReticleC;      // 조준선: 거리 보정 눈금의 간격, 맨 위 눈금의 폭, 굵기, 첫 눈금까지의 거리
    vec4 Aperture;      // 렌즈를 들여다보는 구멍의 입구: 반지름 (0 이면 없음), 평면의 z / 조준선: 눈금 간격이 늘어나는 양, 세로선의 굵기
    vec4 ReticleD;      // 조준선: 셰브론의 높이, 아래쪽 반폭, 선 굵기, 가로선 위 좌우 눈금의 개수 (한쪽)
    vec4 ReticleE;      // 조준선: 바깥쪽 굵은 기둥이 시작하는 거리 (0 이면 없음), 기둥의 굵기, 아래 눈금이 좁아지는 비율, 밀닷의 점 반지름 (0 이면 좌우 눈금)
    vec4 ReticleColor;  // 조준선의 색 (검정이면 유리에 새긴 조준선), 가운데 빛나는 부분의 반지름 (0 이면 없음)
    vec4 ReticleLit;    // 가운데 빛나는 부분의 색 / 1 이면 렌즈 없이 조준선만 그린다 (배율이 없는 조준기)
    vec4 Focus;         // 주변 흐림의 UV 간격, 아이박스 폭의 역수, 가변 스코프의 외곽선 연장 여부
    vec4 GlassUp;       // 모델 좌표의 하늘 방향, 코팅 반사의 세기
    vec4 GlassSun;      // 모델 좌표의 태양 방향, 눈과 렌즈 평면 사이의 거리
    vec4 GlassEast;     // 모델 좌표의 동쪽 방향, 직사광 노출도
    vec4 GlassSky[12];  // 방위별로 4개 고도에서 측정한 개방도
};

uniform sampler2D Scene;

layout(location = 0) in vec2 screenNdc;
layout(location = 0) out vec4 fragColor;

vec3 toModel(vec2 ndc, float clipDepth) {
    vec4 point = ClipToModel * vec4(ndc, clipDepth, 1.0);
    return point.xyz / point.w;
}

// 세 원에 방향을 엇갈려 배치한 표본을 중심 대칭으로 읽는다.
// 축마다 표준편차가 약 1이므로 Focus.xy가 화면에서의 흐림 폭이 된다.
const vec2 BLUR_OFFSETS[12] = vec2[12](
    vec2(0.55000, 0.00000),
    vec2(0.00000, 0.55000),
    vec2(1.12713, 0.46687),
    vec2(0.46687, 1.12713),
    vec2(-0.46687, 1.12713),
    vec2(-1.12713, 0.46687),
    vec2(1.69327, 0.45371),
    vec2(1.23956, 1.23956),
    vec2(0.45371, 1.69327),
    vec2(-0.45371, 1.69327),
    vec2(-1.23956, 1.23956),
    vec2(-1.69327, 0.45371)
);

vec3 peripheralBlur(vec2 uv) {
    vec3 sum = texture(Scene, uv).rgb;
    for (int i = 0; i < 12; ++i) {
        vec2 d = BLUR_OFFSETS[i] * Focus.xy;
        sum += texture(Scene, uv + d).rgb + texture(Scene, uv - d).rgb;
    }
    return sum / 25.0;
}

// 가변 스코프의 선은 조준축이 중심에서 벗어나도 렌즈와 접안부의 경계(inside)까지 이어진다.
float lineEnd(float along, float limit, float pixel) {
    return Focus.w > 0.5 ? 1.0 : clamp((limit - along) / pixel + 0.5, 0.0, 1.0);
}

// 굴곡진 접안렌즈의 하늘 반사와 내부 유리면에 맺히는 작은 2차 반사상.
float glint(vec2 d, float radius) {
    float q = dot(d, d) / (radius * radius);
    return exp2(-q) + 0.12 * exp2(-0.13 * q);
}

// 고정된 월드 방향을 유리면에 투영한다. 방위각은 마지막 표본에서 처음으로 이어진다.
float openness(vec3 ray, float altitude) {
    vec2 xz = vec2(dot(ray, GlassEast.xyz), dot(ray, cross(GlassEast.xyz, GlassUp.xyz)));
    float sector = (dot(xz, xz) < 1e-8 ? 0.0 : atan(xz.y, xz.x)) * (12.0 / 6.2831853) + 12.0;
    int index = int(sector) % 12;
    vec4 column = mix(GlassSky[index], GlassSky[(index + 1) % 12], smoothstep(0.0, 1.0, fract(sector)));
    float row = clamp((altitude + 0.24) / 0.36, 0.0, 3.0);
    int lower = min(int(row), 2);
    return mix(column[lower], column[lower + 1], smoothstep(0.0, 1.0, row - float(lower)));
}

vec3 coatedLens(vec2 p, vec3 base) {
    // 구면 접안렌즈의 각 점에서 눈으로 향하는 광선을 반사한다.
    float r2 = dot(p, p);
    vec3 eye = vec3(Axis.xy - Lens.xy, GlassSun.w) / Lens.w;
    vec3 view = normalize(eye - vec3(p, 0.0));
    vec3 normal = vec3(0.59 * p, sqrt(max(0.0, 1.0 - 0.59 * 0.59 * r2)));
    vec3 ray = reflect(-view, normal);
    float altitude = dot(ray, GlassUp.xyz);
    float openSky = openness(ray, altitude);
    float sky = openSky * smoothstep(-0.10, 0.18, altitude);
    float horizon = exp2(-85.0 * altitude * altitude) * openSky;
    float rim = 1.0 - smoothstep(0.62, 1.0, r2);
    float grazing = 1.0 - clamp(dot(view, normal), 0.0, 1.0);
    vec3 tint = mix(vec3(0.008, 0.021, 0.030), vec3(0.027, 0.071, 0.127), sky);
    tint += vec3(0.040, 0.084, 0.105) * horizon;
    tint += vec3(0.051, 0.098, 0.132) * sky * exp2(-5.0 * (altitude - 0.24) * (altitude - 0.24));
    // 안쪽의 오목한 면에서는 밝은 부분이 앞면과 반대 방향으로 지나간다.
    vec3 innerRay = reflect(-view, normalize(vec3(-0.40 * p, 1.0)));
    float innerHeight = dot(innerRay, GlassUp.xyz);
    float innerSky = openness(innerRay, innerHeight) * smoothstep(-0.23, 0.54, innerHeight);
    tint += vec3(0.012, 0.053, 0.063) * innerSky * (0.36 + 0.64 * r2);
    tint *= 0.76 + 0.45 * r2 + 2.1 * grazing * grazing;

    // 각 유리면에 맺히는 태양상. 반사 방향이 렌즈를 벗어나면 빛점도 함께 사라진다.
    vec3 sun = GlassSun.xyz;
    float width = max(fwidth(p.x), fwidth(p.y));
    float incidence = smoothstep(-0.08, 0.32, sun.z) * GlassEast.w;
    vec3 delta = ray - sun;
    float glare = exp2(-10.0 * dot(delta, delta));
    tint += vec3(0.07, 0.094, 0.12) * sky * GlassEast.w * exp2(-2.4 * dot(delta, delta));
    float size = 0.030 + width * 0.68;
    float core = exp2(-dot(delta, delta) / (size * size));
    vec3 bisector = normalize(normalize(eye) + sun + vec3(0.0, 0.0, 1e-6));
    vec2 spot = bisector.xy / (0.59 + 0.5 / length(eye));
    float ghosts = 0.64 * glint(p + spot * 0.64, 0.017 + 0.35 * width)
                 + 0.39 * glint(p - spot * 0.52, 0.013 + 0.34 * width)
                 + 0.24 * glint(p + spot * 0.29, 0.011 + 0.30 * width);
    float transmission = incidence * (1.0 - smoothstep(0.85, 1.35, length(spot)));
    tint += vec3(0.09, 0.16, 0.26) * transmission * glint(p + spot * 0.17, 0.083);
    tint += vec3(0.69, 0.80, 0.88) * (incidence * (core + 0.16 * glare) + transmission * ghosts);
    return base + rim * tint * GlassUp.w;
}

void main() {
    // 이 픽셀을 지나는 시선이 렌즈 평면과 만나는 점
    vec3 near = toModel(screenNdc, 0.25);
    vec3 far = toModel(screenNdc, 0.75);
    float t = (Lens.z - near.z) / (far.z - near.z);
    vec2 onLens = mix(near.xy, far.xy, t);
    float fromCenter = length(onLens - Lens.xy);
    // 배율이 없는 조준기(레드도트·홀로그램): 렌즈가 없다. 창은 원이 아니라 모서리가 둥근 네모이고,
    // 그 모양은 Aperture.xy (반폭, 위·아래 모서리의 둥글기)와 Look.yw (아랫변, 윗변의 높이; 조준선 기준)에 실려 온다
    bool plain = ReticleLit.w > 0.5;
    bool windowed = plain && Aperture.x > 0.0;
    float inside;
    float toEdge = 0.0;     // 창 가장자리까지의 거리 (안쪽이 양수). 창이 있을 때만 쓴다
    if (windowed) {
        vec2 halfSize = vec2(Aperture.x, (Look.w - Look.y) * 0.5);
        // 모서리의 둥글기는 위와 아래가 다를 수 있다 (창틀의 아래가 각진 조준기). 한 칸에 같이 실려 온다:
        // 2 미만의 부분이 위 모서리, 2 의 배수 부분을 4096 으로 나눈 것이 아래 모서리
        vec2 rel = onLens - Lens.xy - vec2(0.0, (Look.w + Look.y) * 0.5);
        float corner = rel.y < 0.0 ? floor(Aperture.y * 0.5) / 4096.0 : mod(Aperture.y, 2.0);
        vec2 fromMiddle = abs(rel) - halfSize + corner;
        toEdge = -(length(max(fromMiddle, 0.0)) + min(max(fromMiddle.x, fromMiddle.y), 0.0) - corner);
        inside = clamp(toEdge / max(fwidth(toEdge), 1.0e-6), 0.0, 1.0);
    } else {
        // 가장자리 한 픽셀은 부드럽게 끊는다
        float edge = fwidth(fromCenter);
        inside = clamp((Lens.w - fromCenter) / max(edge, 1.0e-6), 0.0, 1.0);
        // 렌즈는 접안부 구멍 안쪽에 있고, 그 구멍의 입구를 통해 보이는 부분만 그린다. 입구 밖으로 나가는 시선에는
        // 구멍의 벽이 보여야 한다. 총을 그린 깊이에 기대지 않고 계산으로 잘라서, 렌즈가 벽을 덮어 그리지 않게 한다
        if (!plain && Aperture.x > 0.0) {
            float tA = (Aperture.y - near.z) / (far.z - near.z);
            float fromOpening = length(mix(near.xy, far.xy, tA) - Lens.xy);
            inside *= clamp((Aperture.x - fromOpening) / max(fwidth(fromOpening), 1.0e-6), 0.0, 1.0);
        }
    }
    if (inside <= 0.0) {
        if (Focus.x <= 0.0) discard;
        fragColor = vec4(peripheralBlur(screenNdc * 0.5 + 0.5), 1.0);
        return;
    }

    vec3 glass = vec3(0.012, 0.014, 0.018) + vec3(0.02, 0.026, 0.034) * (1.0 - fromCenter / Lens.w);
    if (!plain && GlassUp.w > 0.0) {
        glass = coatedLens((onLens - Lens.xy) / Lens.w, glass);
    }
    if (!plain && Look.z <= 0.0) {
        fragColor = vec4(glass, inside);
        return;
    }

    // 확대: 조준축이 가리키는 곳을 중심으로 화면을 배율만큼 당겨 본다
    vec2 fromAim = (screenNdc - Axis.zw) / Look.x;
    // 렌즈 왜곡: 가운데는 그대로이고 가장자리로 갈수록 상이 늘어난다 (실패형 왜곡). 세기가 음수면 가장자리의 시선이
    // 안쪽으로 당겨져 상이 커 보인다. 바깥으로 미는 쪽(양수)은 렌즈 밖의 화면, 즉 스코프 자신의 테를 끌어오므로 쓰지 않는다.
    // 색마다 왜곡을 아주 조금 다르게 줘서 가장자리에 옅은 색 번짐이 생긴다
    float fromCenter01 = clamp(fromCenter / Lens.w, 0.0, 1.0);
    float bend = plain ? 0.0 : Look.w * fromCenter01 * fromCenter01;
    vec3 color = vec3(
            texture(Scene, (Axis.zw + fromAim * (1.0 + bend * 1.06)) * 0.5 + 0.5).r,
            texture(Scene, (Axis.zw + fromAim * (1.0 + bend)) * 0.5 + 0.5).g,
            texture(Scene, (Axis.zw + fromAim * (1.0 + bend * 0.94)) * 0.5 + 0.5).b);

    // 눈이 조준축에서 벗어나면 상이 한쪽부터 가려진다 (스코프 그림자)
    float fromAxis = length(onLens - Axis.xy);
    // 고배율일수록 그림자만 더 빨리 이동한다. 조준선과 상의 위치는 그대로 둔다.
    vec2 pupil = Lens.xy + (Axis.xy - Lens.xy) * Focus.z;
    float shadow = smoothstep(Look.y * 0.82, Look.y, length(onLens - pupil));
    // 렌즈 가장자리는 조금 어둡다
    float rim = smoothstep(Lens.w * 0.8, Lens.w, fromCenter);
    if (!plain) color *= 1.0 - 0.7 * rim * rim;
    // 눈이 조준축에서 멀면 렌즈 전체가 고르게 어두워진다. 한쪽에만 상이 남으면 렌즈에 틈이 벌어진 것처럼 보인다
    float visible = Look.z * (1.0 - shadow);
    if (plain) {
        // 창 가장자리의 그림자도 유리의 어두움도 없다. visible 은 조준선이 보이는 정도로만 쓴다
        visible = Look.z;
    } else {
        color = mix(glass, color, visible);
    }

    // 조준선: 조준축이 지나는 자리에 도형으로 직접 그린다 (그림을 쓰지 않아 해상도와 상관없이 또렷하다).
    // 총을 그리는 단계에서 그리면 이 렌즈가 덮어 버리므로 여기서 함께 그린다
    vec2 mark = onLens - Axis.xy;
    float along = max(abs(mark.x), abs(mark.y));
    float across = min(abs(mark.x), abs(mark.y));
    float pixel = max(fwidth(fromAxis), 1.0e-7);
    float reticle = ReticleA.x > 0.0 ? clamp((ReticleA.x - fromAxis) / pixel + 0.5, 0.0, 1.0) : 0.0;
    if (ReticleA.z > 0.0) {
        float ring = clamp((ReticleA.z * 0.5 - abs(fromAxis - ReticleA.y)) / pixel + 0.5, 0.0, 1.0);
        // 말굽형: 아래쪽을 일정 각도만큼 틔운다 (각도는 곧게 아래를 0 으로 잰다)
        if (ReticleB.z > 0.0) {
            float fromBottom = atan(abs(mark.x), -mark.y);
            ring *= clamp((fromBottom - ReticleB.z) * fromAxis / pixel + 0.5, 0.0, 1.0);
        }
        reticle = max(reticle, ring);
    }
    // 거리 보정 눈금: 가운데 아래로 내려가는 짧은 가로선. 아래로 갈수록 좁고, 간격은 조금씩 벌어진다
    int drops = int(ReticleB.w + 0.5);
    float lastDrop = 0.0;
    for (int i = 1; i <= drops; i++) {
        float n = float(i - 1);
        float below = ReticleC.w + ReticleC.x * n + Aperture.z * n * (n - 1.0) * 0.5;
        lastDrop = below;
        float halfWidth = ReticleC.y * 0.5 * max(1.0 - ReticleE.z * n, 0.3);
        float dash = clamp((ReticleC.z * 0.5 - abs(mark.y + below)) / pixel + 0.5, 0.0, 1.0)
                * clamp((halfWidth - abs(mark.x)) / pixel + 0.5, 0.0, 1.0);
        reticle = max(reticle, dash);
    }
    // 눈금들을 잇는 세로선
    if (Aperture.w > 0.0 && drops > 0) {
        float stem = clamp((Aperture.w * 0.5 - abs(mark.x)) / pixel + 0.5, 0.0, 1.0)
                * clamp((-mark.y - ViewportDepth.w) / pixel + 0.5, 0.0, 1.0) * lineEnd(-mark.y, lastDrop, pixel);
        reticle = max(reticle, stem);
    }
    // 가로선 위의 좌우 눈금: 일정한 간격의 짧은 세로 막대 (바람 보정·거리 측정용)
    // 밀닷이면 막대 대신 둥근 점을 네 방향 모두에 찍는다 (along / across 는 가까운 축을 따라 잰 거리라 네 방향이 한 번에 된다)
    for (int i = 1; i <= int(ReticleD.w + 0.5); i++) {
        if (ReticleE.w > 0.0) {
            float toDot = length(vec2(along - ViewportDepth.x * float(i), across));
            reticle = max(reticle, clamp((ReticleE.w - toDot) / pixel + 0.5, 0.0, 1.0));
        } else {
            float hash = clamp((ReticleB.y * 0.5 - abs(abs(mark.x) - ViewportDepth.x * float(i))) / pixel + 0.5, 0.0, 1.0)
                    * clamp((ViewportDepth.y * 0.5 - abs(mark.y)) / pixel + 0.5, 0.0, 1.0);
            reticle = max(reticle, hash);
        }
    }
    // 바깥쪽의 굵은 기둥: 좌·우·아래. 밀닷이면 위쪽에도 있다 (가는 가운데 선이 어디 있는지 한눈에 보이게 한다)
    if (ReticleE.x > 0.0) {
        bool down = abs(mark.y) > abs(mark.x) && mark.y < 0.0;
        bool sideways = abs(mark.x) >= abs(mark.y);
        if (down || sideways || ReticleE.w > 0.0) {
            float post = clamp((ReticleE.y * 0.5 - across) / pixel + 0.5, 0.0, 1.0)
                    * clamp((along - ReticleE.x) / pixel + 0.5, 0.0, 1.0) * lineEnd(along, ReticleB.x, pixel);
            reticle = max(reticle, post);
        }
    }
    // 셰브론: 꼭짓점이 조준축에 있고 아래로 벌어지는 ∧. 좌우가 같으므로 한쪽 다리까지의 거리만 잰다
    if (ReticleD.x > 0.0) {
        vec2 leg = vec2(ReticleD.y, -ReticleD.x);
        vec2 at = vec2(abs(mark.x), mark.y);
        float onLeg = clamp(dot(at, leg) / dot(leg, leg), 0.0, 1.0);
        float toLeg = length(at - leg * onLeg);
        reticle = max(reticle, clamp((ReticleD.z * 0.5 - toLeg) / pixel + 0.5, 0.0, 1.0));
    }
    if (ReticleB.y > 0.0) {
        // 네 방향의 눈금. 위쪽은 길이를 따로 줄 수 있고, 아래쪽은 세로선(거리 보정 눈금을 잇는 선)이 있으면 그것이 대신한다
        bool vertical = abs(mark.y) > abs(mark.x);
        float reach = vertical && mark.y > 0.0 && ViewportDepth.z > 0.0 ? ViewportDepth.z : ReticleB.x;
        float tick = clamp((ReticleB.y * 0.5 - across) / pixel + 0.5, 0.0, 1.0)
                * clamp((along - ReticleA.w) / pixel + 0.5, 0.0, 1.0) * lineEnd(along, reach, pixel);
        if (vertical && mark.y < 0.0 && Aperture.w > 0.0) tick = 0.0;
        reticle = max(reticle, tick);
    }
    // 색: 빛을 내는 조준선은 빨강, 유리에 새긴 조준선은 검정. 새긴 조준선의 한가운데만 불이 들어오는 것도 있다
    vec3 ink = fromAxis < ReticleColor.w ? ReticleLit.rgb : ReticleColor.rgb;
    if (plain) {
        if (windowed) {
            // 유리의 느낌: 창 가장자리로 갈수록 조금 어두워지고(틀의 그림자), 전체에 옅은 푸른 기가 돈다.
            // 눈이 조준축에서 벗어나면(visible 이 줄면) 함께 사라진다: 비스듬히 볼 때는 창 앞의 부품을 덮어 그리면 안 된다
            float reach = min(Aperture.x, (Look.w - Look.y) * 0.5);
            float nearEdge = 1.0 - smoothstep(0.0, reach * 0.55, toEdge);
            vec3 glass = color * (1.0 - 0.42 * nearEdge * nearEdge) * vec3(0.95, 0.985, 1.0);
            color = mix(color, glass, visible);
            fragColor = vec4(mix(color, ink, reticle * visible), inside * visible + reticle * visible * inside * (1.0 - visible));
            return;
        }
        // 창 모양을 모르면 조준선이 있는 픽셀만 칠한다. 그 밖의 픽셀은 손대지 않는다 (투명)
        fragColor = vec4(ink, reticle * visible * inside);
        return;
    }
    color = mix(color, ink, reticle * visible);
    fragColor = vec4(color, inside);
}
