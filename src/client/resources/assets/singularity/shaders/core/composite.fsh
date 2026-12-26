#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
uniform sampler2D SceneTex;
uniform sampler2D BloomTex;
uniform sampler2D WideTex;
uniform sampler2D ShaftTex;
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;

vec3 tonemap(vec3 x) { // ACES fit
    x = mat3(0.59719, 0.07600, 0.02840, 0.35458, 0.90834, 0.13383, 0.04823, 0.01566, 0.83777) * x;
    x = (x * (x + 0.0245786) - 0.000090537) / (x * (0.983729 * x + 0.4329510) + 0.238081);
    return clamp(mat3(1.60475, -0.10208, -0.00327, -0.53108, 1.10813, -0.07276, -0.07367, -0.00605, 1.07602) * x, 0.0, 1.0);
}

void main() {
    vec2 uv = vUv;
    float dark = 1.0;
    vec3 ring = vec3(0.0);
    for (int i = 0; i < 4; i++) { // gravity lenses from thrown singularities
        vec4 l = Lens[i];
        if (l.z <= 0.0) continue;
        vec2 d = (uv - l.xy) * vec2(SunScreen.w, 1.0);
        float r = length(d) / l.z;
        float bend = l.w * l.z / max(r, 0.35) * exp(-r * 0.55);
        uv -= d / max(length(d), 1e-4) * bend / vec2(SunScreen.w, 1.0);
        dark *= l.w >= 0.0 ? smoothstep(0.42, 0.5, r) : 1.0;
        ring += (vec3(1.0, 0.55, 0.25) * exp(-abs(r - 0.56) * 26.0) * 5.0 + vec3(0.3, 0.5, 1.0) * exp(-abs(r - 0.8) * 7.0) * 0.5) * max(l.w, 0.0) * 1.6;
    }
    uv = clamp(uv, 0.001, 0.999);
    vec2 centre = uv - 0.5;
    float edge = dot(centre, centre);
    vec2 ab = centre * edge * (0.006 + 0.05 * Grade2.y);
    vec3 col;
    // Smooth edges along the local contrast direction, then sharpen.
    vec2 t = 1.0 / vec2(textureSize(SceneTex, 0));
    vec3 m = texture(SceneTex, uv).rgb;
    vec3 nw = texture(SceneTex, uv + t * vec2(-0.5, -0.5)).rgb, se = texture(SceneTex, uv + t * vec2(0.5, 0.5)).rgb;
    vec3 ne = texture(SceneTex, uv + t * vec2(0.5, -0.5)).rgb, sw = texture(SceneTex, uv + t * vec2(-0.5, 0.5)).rgb;
    const vec3 W = vec3(0.3, 0.59, 0.11);
    float ln = dot(nw, W), lm = dot(m, W), le = dot(ne, W), lw = dot(sw, W), ls = dot(se, W);
    vec2 g = vec2((ln + le) - (lw + ls), (ln + lw) - (le + ls));
    float lo = min(lm, min(min(ln, le), min(lw, ls))), hi = max(lm, max(max(ln, le), max(lw, ls)));
    if (hi - lo > 0.12 * hi + 0.01) {
        g = clamp(g / (min(abs(g.x), abs(g.y)) + 0.05 * hi + 1e-4), -4.0, 4.0) * t;
        col = 0.5 * (texture(SceneTex, uv + g * 0.17).rgb + texture(SceneTex, uv - g * 0.17).rgb);
    } else {
        col = max(m + (m - (nw + se + ne + sw) * 0.25) * Grade2.w, 0.0);
    }
    if (Grade2.y > 0.01 || edge > 0.12) {
        col.r = mix(col.r, texture(SceneTex, uv + ab).r, 0.8);
        col.b = mix(col.b, texture(SceneTex, uv - ab).b, 0.8);
    }
    if (Grade2.z > 0.01) { // speed
        vec3 s = col;
        for (int i = 1; i < 7; i++) s += texture(SceneTex, uv - centre * edge * Grade2.z * float(i) * 0.05).rgb;
        col = s / 7.0;
    }
    col = col * dark + ring;
    vec3 bloom = texture(BloomTex, uv).rgb, wide = texture(WideTex, uv).rgb;
    col += bloom * 0.11 + wide * vec3(0.12, 0.10, 0.13);
    col += vec3(1.0, 0.52, 0.26) * texture(ShaftTex, uv).r * 0.42;

    col *= Screen.w;
    float vig = 1.0 - edge * (1.05 + 0.6 * Grade2.x);
    col *= vig * vig;
    float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));
    col = max(mix(vec3(lum), col, Grade.z * (1.0 - 0.75 * Grade2.x)), 0.0);
    col = mix(col, lum * vec3(0.55, 0.85, 1.35), 0.45 * Grade2.x);
    col = tonemap(col * 1.25);
    // Teal shadows, warm highlights.
    float l2 = dot(col, vec3(0.33));
    col += mix(vec3(-0.004, 0.006, 0.018), vec3(0.018, 0.004, -0.014), smoothstep(0.1, 0.65, l2)) * (1.0 - Grade2.x) * min(1.0, l2 * 9.0);
    col = pow(max(col, 0.0), vec3(1.0 / 2.2));
    col = mix(col, vec3(1.0, 0.985, 0.96), Grade.w);
    col *= 1.0 - Grade.x;
    col += (hash12(gl_FragCoord.xy + fract(TIME * 7.13) * 219.0) - 0.5) * 0.022 * (1.0 - Grade.x);
    float bar = 0.5 - 0.5 * min(1.0, SunScreen.w / 2.39);
    if (abs(vUv.y - 0.5) > 0.5 - bar * Grade.y) col = vec3(0.0);
    fragColor = vec4(col, 1.0);
}
