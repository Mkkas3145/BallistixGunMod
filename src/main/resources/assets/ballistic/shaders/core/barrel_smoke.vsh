#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Smoke {
    mat4 viewProjection;
    vec4 screen;
    vec4 puffs[128];
};
layout(location=0) out vec2 local;
layout(location=1) out vec4 density;
layout(location=2) out vec3 center;
const vec2 corners[6] = vec2[6](vec2(-1,-1),vec2(1,-1),vec2(1,1),vec2(-1,-1),vec2(1,1),vec2(-1,1));

void main() {
    int i = 2*(gl_VertexIndex/6);
    vec4 birth = puffs[i];
    vec4 state = puffs[i+1];
    float age = birth.w;
    float heat = state.x;
    float seed = state.z;
    float spin = seed + 4.2*age;
    // World up, with a small coherent drift shared by neighbouring emissions.
    vec3 pos = birth.xyz;
    pos.y += age*(.32+.21*heat+.023*sin(seed+age*2.));
    pos.xz += age*(vec2(.035,.014) + .062*vec2(sin(spin),cos(spin))
                   + .018*vec2(sin(3.*seed+age*5.),cos(2.*seed-age*3.)));
    float radius = .016 + .041*age + .074*age*age;
    vec4 clip = viewProjection * vec4(pos,1.);
    float size = radius*screen.x;
    if (clip.w < .08 || abs(clip.x)>clip.w+size || abs(clip.y)>clip.w+size) {
        gl_Position=vec4(2.,2.,0.,1.);
        return;
    }
    local = corners[gl_VertexIndex%6];
    center = vec3(clip.xy/clip.w*.5+.5, 1.+(clip.z/clip.w-1.)*screen.z);
    float fade = (1.-smoothstep(.35,1.,age))*smoothstep(.08,.38,clip.w);
    float mass = heat*fade*screen.w*(.19/(1.+5.*age))*(.9+.1*cos(seed*2.));
    density = vec4(mass, state.y, spin, age);
    gl_Position = vec4(clip.xy+local*size*vec2(screen.y,1.),0.,clip.w);
}
