#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
#include <singularity:light.glsl>
uniform sampler2D CliffTex;
uniform sampler2D CliffNormal;
uniform sampler2D GravelTex;
uniform sampler2D GravelNormal;
uniform sampler2D TurfTex;
uniform sampler2D TurfNormal;
// vBaked: occlusion, sun, wet, green. vParams: occlusion, sun, lifted, seed.
layout(location = 0) in vec3 vPos;
layout(location = 1) in vec3 vNormal;
layout(location = 2) in vec4 vBaked;
layout(location = 3) in vec3 vLocal;
layout(location = 4) in vec4 vParams;
layout(location = 5) in vec3 vLocalNormal;
layout(location = 6) flat in vec3 vR0;
layout(location = 7) flat in vec3 vR1;
layout(location = 8) flat in vec3 vR2;
layout(location = 9) in vec4 vAir;
layout(location = 0) out vec4 fragColor;

// Colour and bent normal of one layer seen along one axis; b of the normal map is roughness and cavity.
void layer(sampler2D tex, sampler2D bump, vec2 uv, vec2 dx, vec2 dy, float w, inout vec3 alb, inout vec3 nrm) {
    vec3 a = textureGrad(tex, uv, dx, dy).rgb, n = textureGrad(bump, uv, dx, dy).rgb;
    alb += a * a * w;
    nrm += vec3(n.xy * 2.0 - 1.0, n.z) * w;
}

void main() {
    vec3 N = normalize(vLocalNormal);
    float dist = distance(vPos, Cam.xyz), noise = dither(gl_FragCoord.xy);
#ifdef INSTANCED
    vec3 q = vLocal + vParams.w * 3.7;
    float scale = 0.21;
#elif defined(FAR)
    vec3 q = vLocal;
    float scale = 0.0125;
#else
    vec3 q = vLocal;
    float scale = 0.082;
    // Two sizes of the same rock, traded over with distance: strata far away, chips and cracks up close.
    float away = smoothstep(26.0, 90.0, dist + noise * 14.0);
    scale = mix(scale, 0.021, step(0.5, away));
#endif
    vec4 macro = texture(NoiseTex, vec2(vPos.x + vPos.y * 0.6, vPos.z - vPos.y * 0.4) * 0.0105);
    vec3 dqx = dFdx(q) * Screen.z, dqy = dFdy(q) * Screen.z;
    // Cliffs are painted from the side only, whichever side they face; the strata always run level.
    vec2 w = N.xz * N.xz;
    w = max(w / (w.x + w.y + 1e-4) - 0.18, 0.0);
    w /= w.x + w.y;
    vec3 alb = vec3(0.0), tx = vec3(0.0), tz = vec3(0.0), pert;
    float lift = (macro.r - 0.5) * 1.6;
    if (w.x > 0.0) layer(CliffTex, CliffNormal, q.zy * scale + vec2(0.0, lift * scale), dqx.zy * scale, dqy.zy * scale, w.x, alb, tx);
    if (w.y > 0.0) layer(CliffTex, CliffNormal, q.xy * scale + vec2(0.37, lift * scale), dqx.xy * scale, dqy.xy * scale, w.y, alb, tz);
    pert = vec3(tz.x, tx.y + tz.y, tx.x) * 1.25;
    float surf = tx.z + tz.z;
#ifndef INSTANCED
    // Bleached and stained beds.
    float band = texture(NoiseTex, vec2((vPos.y + macro.r * 9.0) * 0.019, 0.37)).g;
    alb *= mix(vec3(0.66, 0.68, 0.76), vec3(1.55, 1.36, 1.16), smoothstep(0.22, 0.8, band)) * mix(0.75, 1.2, macro.g);
    // Gravel wherever it can lie, breaking up along the cavities of the rock.
    float flatness = smoothstep(0.56, 0.80, N.y + (macro.g - 0.5) * 0.16 - (surf - 0.6) * 0.3);
    if (flatness > 0.01) {
#ifdef FAR
        float g = 0.03;
#else
        float g = 0.31;
#endif
        vec3 a = vec3(0.0), t = vec3(0.0);
        layer(GravelTex, GravelNormal, q.xz * g, dqx.xz * g, dqy.xz * g, 1.0, a, t);
        a *= mix(vec3(0.62, 0.55, 0.52), vec3(0.92, 0.84, 0.76), macro.r);
        float green = smoothstep(0.30, 0.72, vBaked.w * 0.95 + (macro.g - 0.5) * 0.5 + (t.z - 0.6) * 0.5);
        if (green > 0.01) {
            vec3 b = vec3(0.0), u = vec3(0.0);
            layer(TurfTex, TurfNormal, q.xz * g * 0.8 + 0.3, dqx.xz * g * 0.8, dqy.xz * g * 0.8, 1.0, b, u);
            a = mix(a, b * mix(vec3(0.72, 0.86, 0.75), vec3(1.25, 1.05, 0.8), macro.r), green);
            t = mix(t, u, green);
        }
        alb = mix(alb, a, flatness);
        pert = mix(pert, vec3(t.x, 0.0, -t.y), flatness);
        surf = mix(surf, t.z, flatness);
    }
#endif
    vec3 ln = normalize(N + pert);
    vec3 n = normalize(vec3(dot(vR0, ln), dot(vR1, ln), dot(vR2, ln)));
    vec3 V = (Cam.xyz - vPos) / dist;

#ifdef INSTANCED
    float ao = vBaked.x * vParams.x, sun = vParams.y, wet = 0.0;
    ao *= mix(0.55, 1.0, smoothstep(-0.7, 0.3, vNormal.y));
#else
    float ao = vBaked.x, sun = vBaked.y, wet = vBaked.z;
#endif
    alb *= mix(1.0, 0.45, wet);
    float cavity = mix(0.5, 1.15, surf);
    float nl = max(dot(n, Sun.xyz), 0.0) * smoothstep(-0.12, 0.12, dot(vNormal, Sun.xyz));
#ifndef FAR
    if (nl * sun > 0.004) sun *= castShadow(vPos, vNormal, noise);
    ao *= contact(vPos, vNormal);
#endif
    vec3 light = SUN_COLOUR * Sun.w * nl * sun;
    // Light thrown back from the burning wall.
    vec3 bounce = vec3(0.17, 0.085, 0.045) * sat(-n.x * 0.4 + n.z * -0.5 + 0.5) * ao;
    vec3 col = alb * (light + (ambient(n) * ao + bounce) * cavity);
    if (wet > 0.02) {
        float fres = 0.03 + 0.6 * pow(1.0 - sat(dot(n, V)), 5.0);
        col += (light * specular(n, V, Sun.xyz, 0.3) + ambient(reflect(-V, n)) * fres * ao) * wet;
    }
    if (Count.y > 0.5) col += pointLights(vPos, n, V, alb, 0.6 * wet);
    fragColor = vec4(col * vAir.a + vAir.rgb, 1.0);
}
