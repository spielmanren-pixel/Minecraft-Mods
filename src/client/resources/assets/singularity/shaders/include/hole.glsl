#ifndef SINGULARITY_HOLE
#define SINGULARITY_HOLE
// Light bending around a black hole of horizon radius 1, camera at distance Hole.w.
// Returns disc light in rgb and how much background survives in a. dir is bent in place.
vec4 traceHole(inout vec3 dir, int steps) {
    vec3 up = HoleUp.xyz;
    vec3 p = -Hole.xyz * Hole.w;
    // Skip the empty space before the interesting part.
    float reach = 13.0;
    float b = dot(p, dir), c = dot(p, p) - reach * reach, disc = b * b - c;
    if (disc < 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    if (c > 0.0) {
        float t = -b - sqrt(disc);
        if (t < 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
        p += dir * t;
    }
    vec3 start = dir, v = dir;
    vec3 L = cross(p, v);
    float h2 = dot(L, L);
    vec3 light = vec3(0.0);
    float through = 1.0;
    vec3 side = normalize(cross(up, vec3(0.31, 0.2, 0.93))), fwd = cross(up, side);
    float jitter = hash12(gl_FragCoord.xy + fract(TIME) * 61.0);
    for (int i = 0; i < steps; i++) {
        float r2 = dot(p, p), r = sqrt(r2);
        if (r < 1.0) { through = 0.0; break; }
        if (r > reach + 1.0 && dot(p, v) > 0.0) break;
        float dt = clamp(r * 0.17, 0.06, 1.4) * (i == 0 ? 0.4 + 0.6 * jitter : 1.0);
        vec3 a = -1.5 * h2 * p / (r2 * r2 * r);
        v += a * dt;
        vec3 q = p + v * dt;
        float h0 = dot(p, up), h1 = dot(q, up);
        if (h0 * h1 < 0.0) {
            vec3 m = mix(p, q, h0 / (h0 - h1));
            float R = length(m);
            if (R > 2.4 && R < 11.5) {
                float ang = atan(dot(m, fwd), dot(m, side));
                float spin = TIME * 2.2 * pow(R, -1.5);
                float n1 = textureLod(NoiseTex, vec2((ang + spin * 6.0) / 6.2831853 * 2.0, R * 0.09), 0.0).r;
                float n2 = textureLod(NoiseTex, vec2((ang + spin * 6.0) / 6.2831853 * 5.0, R * 0.42), 0.0).g;
                float n = smoothstep(0.15, 0.95, n1 * 0.55 + n2 * 0.6);
                float edge = smoothstep(2.4, 3.1, R) * smoothstep(11.5, 6.0, R);
                vec3 orbit = normalize(cross(up, m));
                float doppler = 1.0 + 0.55 * dot(orbit, -normalize(v)) * inversesqrt(R * 0.36);
                float heat = pow(3.0 / R, 1.6) * doppler * doppler;
                vec3 col = mix(vec3(1.0, 0.27, 0.07), vec3(1.0, 0.78, 0.52), sat(heat * 0.9));
                float dens = edge * (0.16 + 0.95 * n);
                light += through * col * dens * heat * doppler * 9.0 * HoleUp.w;
                through *= 1.0 - sat(dens * 0.85);
                if (through < 0.02) break;
            }
        }
        p = q;
    }
    dir = normalize(v);
    return vec4(light, through);
}

vec3 stars(vec3 d) {
    vec3 a = abs(d);
    vec2 uv = a.x > a.y && a.x > a.z ? d.yz / d.x : a.y > a.z ? d.xz / d.y : d.xy / d.z;
    uv = uv * 90.0 + 17.0 * floor(a.x > a.y && a.x > a.z ? d.x : a.y > a.z ? d.y + 3.0 : d.z + 7.0);
    vec2 id = floor(uv);
    float h = hash12(id);
    vec2 c = vec2(hash12(id + 3.1), hash12(id + 7.7)) * 0.7 + 0.15;
    float s = smoothstep(0.13, 0.0, length(fract(uv) - c)) * step(0.9, h);
    return s * mix(vec3(0.6, 0.75, 1.0), vec3(1.0, 0.8, 0.6), hash12(id + 1.3)) * (h - 0.9) * 40.0;
}
#endif
