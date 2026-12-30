#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Stress {
    vec4 response; // pressure, startle, wound, lateral bias
    vec4 focus;    // diplopia, horizontal drift, inverse aspect, heartbeat
};
uniform sampler2D Scene;
layout(location=0) in vec2 uv;
layout(location=0) out vec4 fragColor;

float grain(vec2 p) {
    return fract(52.982 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

void main() {
    float stress = min(1., response.x);
    float shock = response.y;
    float hit = response.z;
    float bias = response.w;
    vec2 p = uv * 2. - 1.;
    float side = 1. + .65 * bias * p.x;
    float radius = length(p * vec2(1., 1.14));
    float peripheral = smoothstep(.36 - .22 * stress, 1.20 - .28 * stress, radius);
    float blur = peripheral * (.40 * stress + .72 * shock) * side;
    float split = focus.x * smoothstep(.08, .76, radius);
    vec3 original = texture(Scene, uv).rgb;

    // Unequal focus across the field. Stretch the scene towards the flinch,
    // with a tighter blur across the streak to soften high-contrast silhouettes.
    vec2 axis = p + vec2(.45 * bias, -.26 * hit);
    vec2 stretch = axis * blur * (.028 + .011 * focus.w);
    vec2 crossAxis = vec2(-axis.y * focus.z, axis.x) * blur * .009;
    vec2 center = uv - stretch * .40;
    vec3 scene = original;
    if (blur > .012) {
        vec3 a = texture(Scene, center + .24 * stretch + .83 * crossAxis).rgb;
        vec3 b = texture(Scene, center - .24 * stretch - .83 * crossAxis).rgb;
        vec3 c = texture(Scene, center + .48 * stretch - .58 * crossAxis).rgb;
        vec3 d = texture(Scene, center - .48 * stretch + .58 * crossAxis).rgb;
        vec3 e = texture(Scene, center - .76 * stretch - .25 * crossAxis).rgb;
        vec3 f = texture(Scene, center + .76 * stretch + .25 * crossAxis).rgb;
        vec3 soft = (.20 * (a+b) + .15 * (c+d) + .10 * (e+f) + .10 * texture(Scene, center).rgb);
        soft.rb += (f.rb - e.rb) * vec2(.085, -.085) * shock;
        scene = mix(original, soft, smoothstep(.012, .58, blur) * .94);
    }
    // The two images converge independently of the camera's return spring.
    if (split > .015) {
        vec2 separation = vec2(.054 * focus.z * focus.y, .016) * split;
        vec3 echo = texture(Scene, center + separation).rgb;
        scene = mix(scene, echo, .45 * smoothstep(.015, .56, split));
    }

    float light = dot(scene, vec3(.2126,.7152,.0722));
    float wash = stress * (.20 + .68 * peripheral) + split * .32;
    scene = mix(scene, light * vec3(.94,.99,1.03), min(.93,wash));
    scene += (light - .38) * (.12 * stress + .16 * shock);
    // Brief, asymmetric blink. The edges recover more slowly than the centre.
    float lid = abs(p.y + .085 * hit) + .26 * p.x * p.x;
    float blink = smoothstep(1.05 - .80 * hit, 1.48 - .84 * hit, lid);
    float veil = peripheral * stress * .46 * side + blink * (.18 * stress + hit);
    scene *= 1. - min(.88, veil);
    scene += hit * peripheral * side * vec3(.16,.015,.002) * (1. - light);
    scene += (grain(gl_FragCoord.xy) - .5) * .045 * stress * peripheral;
    fragColor = vec4(scene,1.);
}
