#ifndef SINGULARITY_LIGHT
#define SINGULARITY_LIGHT
uniform sampler2D ShadowNearTex;
uniform sampler2D ShadowFarTex;

// 1 lit, 0 shaded by something that moves. The canyon's own shadows are baked.
float castShadow(vec3 p, vec3 n, float noise) {
    float lit = 1.0;
    vec3 s = (ShadowNear * vec4(p + n * 0.035, 1.0)).xyz;
    vec2 e = abs(s.xy - 0.5);
    if (max(e.x, e.y) < 0.495) {
        float a = noise * 6.2831853, c = cos(a), d = sin(a);
        mat2 turn = mat2(c, d, -d, c) * 0.0011;
        lit = step(textureLod(ShadowNearTex, s.xy + turn * vec2(-0.35, 0.2), 0.0).r, s.z)
            + step(textureLod(ShadowNearTex, s.xy + turn * vec2(0.9, 0.35), 0.0).r, s.z)
            + step(textureLod(ShadowNearTex, s.xy + turn * vec2(-0.4, -1.0), 0.0).r, s.z)
            + step(textureLod(ShadowNearTex, s.xy + turn * vec2(-0.3, 1.15), 0.0).r, s.z);
        lit *= 0.25;
        lit = mix(lit, 1.0, smoothstep(0.42, 0.495, max(e.x, e.y)));
    }
    if (Count.w > 0.5) {
        vec3 f = (ShadowFar * vec4(p, 1.0)).xyz;
        e = abs(f.xy - 0.5);
        if (max(e.x, e.y) < 0.495) {
            float a = noise * 6.2831853;
            vec2 o = vec2(cos(a), sin(a)) * 0.0022;
            lit *= 0.5 * (step(textureLod(ShadowFarTex, f.xy + o, 0.0).r, f.z) + step(textureLod(ShadowFarTex, f.xy - o * 0.5, 0.0).r, f.z));
        }
    }
    return lit;
}

// Things standing on the ground darken it where they touch.
float contact(vec3 p, vec3 n) {
    float ao = 1.0;
    for (int i = 0; i < int(Count.x); i++) {
        vec4 o = Occ[i];
        vec3 v = o.xyz - p;
        float d2 = dot(v, v);
        if (d2 < o.w * o.w * 16.0) ao *= 1.0 - sat(dot(n, v) / sqrt(d2) * 0.5 + 0.5) * sat(o.w * o.w / d2 - 0.0625) * 0.75;
    }
    return ao;
}

vec3 pointLights(vec3 p, vec3 n, vec3 view, vec3 albedo, float gloss) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < int(Count.y); i++) {
        float r = Light[i].w;
        vec3 v = Light[i].xyz - p;
        float d2 = dot(v, v);
        if (d2 > r * r) continue;
        float fall = 1.0 - d2 / (r * r);
        vec3 l = v / sqrt(d2 + 1e-4);
        float spec = pow(sat(dot(n, normalize(l + view))), mix(8.0, 90.0, gloss)) * gloss * 0.8;
        sum += LightCol[i].rgb * fall * fall / (1.0 + d2 * 0.05) * (albedo * sat(dot(n, l) * 0.8 + 0.2) + spec);
    }
    return sum;
}

float specular(vec3 n, vec3 v, vec3 l, float rough) {
    vec3 h = normalize(v + l);
    float a = rough * rough, a2 = a * a, nh = sat(dot(n, h)), d = nh * nh * (a2 - 1.0) + 1.0;
    float lh = sat(dot(l, h));
    return a2 / (4.0 * d * d * max(0.1, lh * lh) * (rough * 4.0 + 2.0));
}
#endif
