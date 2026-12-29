#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Glare {
    vec4 source;
    vec4 screen;
    vec4 energy;
};
layout(location=0) in vec2 offset;
layout(location=1) in float gain;
layout(location=0) out vec4 fragColor;
void main() {
    vec2 p = offset;
    float r2 = dot(p,p);
    if (gain < .003 || r2 > 144.0) discard;
    float r = sqrt(r2);
    float hot = exp(-1.42*r2);
    float skirt = .48*exp(-.62*r) + .094*exp(-.046*r2);
    vec2 d = mat2(.992,.126,-.126,.992)*p;
    float flare = exp(-abs(d.y)*7.0-abs(d.x)*.28);
    float rays = exp(-abs(d.x)*9.0-abs(d.y)*.48)
               + .58*exp(-min(abs(d.x-d.y),abs(d.x+d.y))*7.0-.51*r);
    vec3 core = mix(vec3(1.0,.985,.91), vec3(1.0,.86,.52),energy.y);
    vec3 halo = mix(vec3(.63,.82,1.0),vec3(1.0,.39,.085),energy.y);
    vec3 flux = 3.2*hot*core + skirt*halo + (.93*flare+.58*rays)*mix(core,halo,.45);
    vec3 color = 1.0-exp(-flux*gain*(1.0-smoothstep(7.0,12.0,r)));
    fragColor = vec4(color,1.0);
}
