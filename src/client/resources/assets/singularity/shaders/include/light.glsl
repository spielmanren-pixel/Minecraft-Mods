#ifndef SINGULARITY_LIGHT
#define SINGULARITY_LIGHT
// Soft sun shadow and contact occlusion from moving things.
vec2 occluders(vec3 p, vec3 n) {
    float sun = 1.0, ao = 1.0;
    for (int i = 0; i < 12; i++) {
        vec4 o = Occ[i];
        if (o.w <= 0.0) continue;
        vec3 v = o.xyz - p;
        float d2 = dot(v, v);
        if (d2 > 900.0) continue;
        float along = dot(v, Sun.xyz);
        if (along > 0.0) {
            float miss = sqrt(max(d2 - along * along, 0.0));
            float soft = 0.12 * o.w + along * 0.05;
            sun *= smoothstep(o.w - soft, o.w + soft, miss);
        }
        float d = sqrt(d2);
        ao *= 1.0 - sat(dot(n, v / d) * 0.5 + 0.5) * sat(o.w * o.w / d2) * 0.75;
    }
    return vec2(sun, ao);
}

vec3 pointLights(vec3 p, vec3 n, vec3 view, vec3 albedo, float gloss) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        float r = Light[i].w;
        if (r <= 0.0) continue;
        vec3 v = Light[i].xyz - p;
        float d2 = dot(v, v);
        if (d2 > r * r) continue;
        float fall = 1.0 - d2 / (r * r);
        vec3 l = v / sqrt(d2 + 1e-4);
        float diff = sat(dot(n, l) * 0.8 + 0.2);
        float spec = pow(sat(dot(n, normalize(l + view))), mix(8.0, 90.0, gloss)) * gloss * 2.0;
        sum += LightCol[i].rgb * fall * fall / (1.0 + d2 * 0.05) * (albedo * diff + spec * 0.4);
    }
    return sum;
}

float specular(vec3 n, vec3 v, vec3 l, float rough) {
    vec3 h = normalize(v + l);
    float a = rough * rough, a2 = a * a, nh = sat(dot(n, h)), d = nh * nh * (a2 - 1.0) + 1.0;
    float lh = sat(dot(l, h));
    return a2 / (4.0 * d * d * max(0.1, lh * lh) * (rough * 4.0 + 2.0));
}

// Expanding ring of energy that runs over surfaces.
vec3 shockGlow(vec3 p) {
    vec3 g = vec3(0.0);
    for (int i = 0; i < 2; i++) {
        if (Shock[i].w <= 0.0) continue;
        float d = abs(distance(p, Shock[i].xyz) - Shock[i].w);
        g += vec3(0.35, 0.65, 1.0) * exp(-d * 1.6) * 5.0 * exp(-Shock[i].w * 0.045);
    }
    return g;
}
#endif
