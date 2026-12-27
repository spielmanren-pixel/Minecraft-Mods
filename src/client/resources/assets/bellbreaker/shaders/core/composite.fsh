#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bellbreaker:frame.glsl>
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
    if (Lens[0].z > 0.0) for (int i = 0; i < 4; i++) { // gravity lenses from pits
        vec4 l = Lens[i];
        if (l.z <= 0.0) continue;
        vec2 d = (uv - l.xy) * vec2(SunScreen.w, 1.0);
        float r = length(d) / l.z;
        float bend = l.w * l.z / max(r, 0.35) * exp(-r * 0.55);
        uv -= d / max(length(d), 1e-4) * bend / vec2(SunScreen.w, 1.0);
        dark *= l.w >= 0.0 ? smoothstep(0.42, 0.5, r) : 1.0;
        ring += (vec3(1.0, 0.62, 0.34) * exp(-abs(r - 0.56) * 26.0) * 3.5) * max(l.w, 0.0) * 1.6;
    }
    uv = clamp(uv, 0.001, 0.999);
    vec2 centre = uv - 0.5;
    float edge = dot(centre, centre);
    vec2 t = 1.0 / vec2(textureSize(SceneTex, 0));
    vec3 col = texture(SceneTex, uv).rgb;
    vec3 a = texture(SceneTex, uv + vec2(t.x, 0.0)).rgb, b = texture(SceneTex, uv - vec2(t.x, 0.0)).rgb;
    vec3 c = texture(SceneTex, uv + vec2(0.0, t.y)).rgb, d = texture(SceneTex, uv - vec2(0.0, t.y)).rgb;
    // Sharpen, but never past what the neighbours already show.
    vec3 lo = min(col, min(min(a, b), min(c, d))), hi = max(col, max(max(a, b), max(c, d)));
    col = clamp(col + (col - (a + b + c + d) * 0.25) * 0.55, lo, hi);
    if (Grade2.y > 0.01) {
        vec2 ab = centre * edge * 0.05 * Grade2.y;
        col.r = mix(col.r, texture(SceneTex, uv + ab).r, 0.8);
        col.b = mix(col.b, texture(SceneTex, uv - ab).b, 0.8);
    }
    if (Grade2.z > 0.01) { // speed
        vec3 s = col;
        for (int i = 1; i < 7; i++) s += texture(SceneTex, uv - centre * edge * Grade2.z * float(i) * 0.05).rgb;
        col = s / 7.0;
    }
    col = col * dark + ring;
    // Haze lies in front of a hole, and hardly any of it is lit.
    vec2 haze = mix(vUv, uv, dark);
    float lit = 0.12 + 0.88 * dark;
    // The middle of the great hole stays black: glow gathers around it, not in it.
    vec2 off = (vUv - SunScreen.xy) * vec2(SunScreen.w, 1.0);
    lit *= 1.0 - 0.9 * exp(-dot(off, off) * 12.0) * SunScreen.z * smoothstep(0.40, 0.05, dot(col, vec3(0.3, 0.55, 0.15)));
    col += (texture(BloomTex, haze).rgb * 0.05 + texture(WideTex, haze).rgb * 0.055) * lit;
    col += vec3(1.0, 0.62, 0.36) * texture(ShaftTex, haze).r * 0.15 * lit;

    col *= Screen.w;
    float vig = 1.0 - edge * (0.36 + 0.5 * Grade2.x);
    col *= vig * vig;
    float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));
    col = max(mix(vec3(lum), col, Grade.z * (1.0 - 0.6 * Grade2.x)), 0.0);
    col = mix(col, lum * vec3(0.80, 0.92, 1.12), 0.35 * Grade2.x);
    // Hurt: colour drains and the edges close in.
    col = mix(col, lum * vec3(1.0, 0.86, 0.80), 0.55 * Grade2.w) * (1.0 - Grade2.w * smoothstep(0.05, 0.5, edge) * 0.85);
    col = tonemap(col * 1.42);
    col = pow(max(col, 0.0), vec3(1.0 / 2.2));
    // Print: a gentle curve, teal in the shadows and amber in the lights.
    float y = dot(col, vec3(0.3, 0.6, 0.1));
    col = mix(col, col * col * (3.0 - 2.0 * col), 0.30);
    col *= mix(vec3(0.93, 1.0, 1.09), vec3(1.05, 1.0, 0.93), smoothstep(0.08, 0.62, y));
    col = mix(vec3(dot(col, vec3(0.3, 0.6, 0.1))), col, 1.12);
    col = mix(col, vec3(0.97, 0.95, 0.91), Grade.w);
    col *= 1.0 - Grade.x;
    col += (hash12(gl_FragCoord.xy + fract(TIME * 7.13) * 219.0) - 0.5) * 0.012 * (1.0 - Grade.x);
    float bar = 0.5 - 0.5 * min(1.0, SunScreen.w / 2.39);
    if (abs(vUv.y - 0.5) > 0.5 - bar * Grade.y) col = vec3(0.0);
    fragColor = vec4(col, 1.0);
}
