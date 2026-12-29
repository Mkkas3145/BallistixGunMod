#version 330
#extension GL_ARB_separate_shader_objects : require

// 피 안개: 탄도를 따라 갈라지는 물방울의 밀도를 시선 방향으로 조금씩 더해 가며 그린다.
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

// The sphere only bounds the march. The two sprays originate at the hit,
// have different widths and travel distances, and break up under drag.
vec2 density(vec3 p) {
    float t = CloudAge;
    float axial = dot(p, CloudDirection);
    vec3 side = p - axial * CloudDirection;
    float radial = length(side);
    float r = length(p);
    vec3 offset = vec3(19.0, 37.0, 71.0) * CloudSeed;
    float spread = smoothstep(.0, .68, t);
    float front = (axial - .40 - .10 * spread) / .55;
    float back = (axial + .22 + .09 * spread) / .39;
    float width = .24 + .34 * max(axial, .0) + .14 * spread;
    float fan = .38 + .53 * max(-axial, .0) + .15 * spread;
    float jet = front * front + radial * radial / (width * width);
    float recoil = back * back + radial * radial / (fan * fan);
    float core = dot(p, p) / (.15 + .09 * spread) + .75 * spread;
    float envelope = min(core, min(jet, recoil));
    if (envelope > 1.65) return vec2(0.0);

    // Stretch the noise along the spray. The smallest droplets shear away
    // from the coherent sheets, then settle instead of rising like smoke.
    vec3 stream = p / (.25 + r);
    vec3 q = (side * (5.7 - 1.4 * spread) + CloudDirection * (axial * 3.4 - t * clamp(axial * 4.0, -1.0, 1.0) * .36))
           + offset + vec3(.0, .65 * t * t, .0);
    float flow = noise(q);
    float fingers = noise(4.7 * stream + offset + 2.8);
    float detail = noise(q * 2.35 + stream * .8 + 5.7);
    float turbulence = .34 * flow + .36 * fingers + .30 * detail;
    float edge = 1.0 - smoothstep(.79, 1.0, r);
    float coverage = 1.0 - smoothstep(.04, 1.05, envelope - 1.25 * (turbulence - .5));
    float wisps = noise(stream * 10.5 + q * 1.3);
    float fog = coverage * edge * smoothstep(.24 + .30 * t, .72, turbulence + .24 * (wisps - .5));
    fog *= .60 + .65 * smoothstep(.25, .77, wisps);
    if (t >= .56) return vec2(fog, 0.0);
    float breakup = smoothstep(.035, .53, t);
    float liquid = .54 * fingers + .24 * flow + .22 * detail;
    liquid += .22 * (wisps - .5);
    liquid += .15 * (1.0 - smoothstep(.0, .45, r)) + .06 * axial;
    liquid -= .24 * envelope + .12 * r * r + .31 * breakup;
    return vec2(fog, liquid * edge);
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
    // The target can hide the entire forward jet. Keep the short back spray
    // visible on its own and use the shared lifetime fade only once.
    float extinction = 6.65 * CloudStrength * stepSize / CloudRadius;
    float peak = 0.0;
    vec3 wetPoint = vec3(0.0);
    float transmittance = 1.0;
    vec3 color = vec3(0.0);
    for (int i = 0; i < steps; ++i) {
        vec2 sampleField = density(point);
        float amount = sampleField.x;
        if (sampleField.y > peak) {
            peak = sampleField.y;
            wetPoint = point;
        }
        float alpha = 1.0 - exp(-amount * extinction);
        vec3 tint = mix(vec3(0.87, 0.075, 0.084), vec3(0.52, 0.018, 0.032), amount);
        color += transmittance * alpha * tint;
        transmittance *= 1.0 - alpha;
        if (transmittance < 0.02) break;
        point += stepVector;
    }

    float wet = smoothstep(.533, .624, peak) * (1.0 - smoothstep(.17, .56, CloudAge));
    if (wet > 0.0) {
        vec3 film = wetPoint * 19.0 + 11.0 * CloudSeed;
        float crease = noise(film + film.yzx * .67);
        float gleam = smoothstep(.77, .93, crease) * smoothstep(.55, .66, peak);
        vec3 liquid = mix(vec3(.39, .012, .024), vec3(.72, .039, .055), smoothstep(.0, .79, crease));
        liquid += gleam * vec3(.40, .30, .25);
        color = mix(color, liquid, wet);
        transmittance *= 1.0 - wet;
    }
    float alpha = 1.0 - transmittance;
    if (alpha < 0.002) discard;
    // 그 자리의 밝기만큼만 보인다 (어두운 곳에서 안개가 빛나지 않게)
    fragColor = vec4(color / alpha * CloudLight, alpha);
}
