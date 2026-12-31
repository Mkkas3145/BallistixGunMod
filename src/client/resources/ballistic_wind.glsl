
// Shared by the terrain colour and depth passes. 4 weather vectors, 9 sprites, 24 player samples.


bool bxInside(vec2 uv, vec4 bounds) {
    return all(greaterThanEqual(uv, bounds.xy)) && all(lessThanEqual(uv, bounds.zw));
}

vec3 bxBend(vec3 p, vec2 uv) {
    float d2 = dot(p,p);
    if (bxWind[0].x == 0.0 || d2 >= 9216.0) return p;
    float flex;
    float height;
    bool ivy = false;
    bool canopy = false;
    if (bxInside(uv, bxWind[4]) || bxInside(uv, bxWind[5])) {
        bool tall = bxInside(uv, bxWind[5]);
        vec4 tile = tall ? bxWind[5] : bxWind[4];
        // The two halves of tall blades share one continuous atlas coordinate.
        float t = 1.0 - fract(2.0 * (uv.y - tile.y) / (tile.w - tile.y));
        flex = smoothstep(.09, .98, t);
        height = tall ? 1.48 : .82;
    } else if (bxInside(uv, bxWind[6])) {
        flex = step(fract(4.0 * (uv.y - bxWind[6].y) / (bxWind[6].w - bxWind[6].y)), .5);
        height = .37;
    } else if (bxInside(uv, bxWind[7])) {
        vec2 tile = 8.0 * (uv - bxWind[7].xy) / (bxWind[7].zw - bxWind[7].xy);
        float rows = tile.y >= 5.0 ? 3.0 : (tile.x < 6.0 && tile.y >= 2.0 && tile.y < 4.0 ? 2.0 : 1.0);
        float t = rows == 3.0 ? (8.0 - tile.y)/3.0 : (rows == 2.0 ? (4.0 - tile.y)/2.0 : 1.0 - fract(tile.y));
        flex = smoothstep(.04, .96, t);
        height = .45 * rows;
    } else if (bxInside(uv, bxWind[8])) {
        // The ivy backing stays on the facade. Only the protruding folds move.
        flex = mod(round(16.0 * (uv.y - bxWind[8].y) / (bxWind[8].w - bxWind[8].y)), 2.0);
        height = .42;
        ivy = true;
    } else if (bxInside(uv,bxWind[9]) || bxInside(uv,bxWind[10]) ||
               bxInside(uv,bxWind[11]) || bxInside(uv,bxWind[12])) {
        bool oak = bxInside(uv,bxWind[9]);
        bool pine = bxInside(uv,bxWind[11]);
        flex = .55;
        if (oak || pine) {
            // CanopyModel branches run from the tip to the root in each of four atlas rows.
            vec4 tile = oak ? bxWind[9] : bxWind[11];
            float tip = 1.0 - fract(4.0 * (uv.y - tile.y) / (tile.w - tile.y));
            flex = .32 + .83 * tip;
            // Wall sprigs reuse the oak card in reverse, anchored at y=.93.
            if (oak && abs(fract(p.y + bxWind[3].x) - .93) < .001) flex = 0.0;
        }
        height = (pine || bxInside(uv,bxWind[12])) ? .46 : .64;
        canopy = true;
    } else return p;
    if (flex == 0.0) return p;

    vec2 axis = bxWind[2].xy;
    vec2 local = vec2(dot(p.xz,axis), dot(p.xz, vec2(-axis.y,axis.x)));
    float front = .5 + .5 * sin(bxWind[1].x - dot(local,vec2(.112,.035)));
    float ripple = sin(bxWind[1].y - dot(local,vec2(.27,-.12)));
    float force = clamp(bxWind[0].w + .30*front*front + .065*ripple, .025, 1.0);
    vec2 world = p.xz + bxWind[2].zw;
    float flutter = sin(bxWind[1].z + dot(world,vec2(39.0,-26.0) * .0245436926) + (p.y+bxWind[3].x)*.71);
    vec2 dir = bxWind[0].yz;
    vec2 push = force * (dir * (.21 + .081*ripple + .041*flutter) + vec2(-dir.y,dir.x)*.049*flutter);
    if (!ivy && !canopy && d2 < 2500.0) {
        // Use the strongest contact instead of adding impulses on every network sample.
        float strongest = 0.0;
        vec2 away = vec2(0.0);
        for (int i=0; i<int(bxWind[1].w); ++i) {
            vec4 mark = bxWind[13+i];
            vec3 delta = p - mark.xyz;
            float r2 = dot(delta.xz,delta.xz);
            float pressure = mark.w * (1.0 - smoothstep(.01,1.15,r2))
                * (1.0 - smoothstep(.93,1.48,abs(delta.y-.81)));
            if (pressure > strongest) {
                strongest = pressure;
                away = delta.xz * inversesqrt(r2 + .035);
            }
        }
        push = mix(push, .66*away, strongest);
    }
    vec3 bend = vec3(push.x, -.48 * dot(push,push), push.y);
    if (canopy) {
        float sway = sin(bxWind[1].x - dot(local,vec2(.112,.035)) - .65);
        bend.xz += dir * force * .115 * sway;
        bend.y = .084 * force * flutter;
    }
    if (ivy) bend.y = .058*force*flutter;
    if (ivy) bend.xz = clamp(bend.xz,vec2(-.21),vec2(.21));
    return p + bend * flex * height * (1.0 - smoothstep(3600.0,9216.0,d2));
}
