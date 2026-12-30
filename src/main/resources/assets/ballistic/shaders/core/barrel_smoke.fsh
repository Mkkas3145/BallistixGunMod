#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Smoke {
    mat4 viewProjection;
    vec4 screen;
    vec4 puffs[128];
};
uniform sampler2D SceneDepth;
layout(location=0) in vec2 local;
layout(location=1) in vec4 density;
layout(location=2) in vec3 center;
layout(location=0) out vec4 fragColor;

void main() {
    if (dot(local,local)>1.) discard;
    // Reversed scene depth also contains the opaque hand pixels under Iris.
    float depth = texelFetch(SceneDepth,ivec2(gl_FragCoord.xy),0).r;
    if (depth > center.z*1.006) discard;
    float spin = density.z;
    float age = density.w;
    vec2 q = local;
    q.x += (.05+.16*age)*sin(4.*q.y+spin);
    q.y += (.04+.12*age)*cos(5.*q.x-spin*2.);
    float eddy = sin(q.x*8.+spin+sin(q.y*6.+spin));
    float detail = cos(q.y*11.-spin+2.*eddy);
    float falloff = exp(-4.6*dot(q,q))*(1.-smoothstep(.55,1.,dot(local,local)));
    float alpha = density.x*falloff*(1.+.28*eddy+.18*detail);
    vec3 tint = vec3(.68,.72,.76)*(.21+.79*density.y);
    fragColor = vec4(tint,alpha);
}
