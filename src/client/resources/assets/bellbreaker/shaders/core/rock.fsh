#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bellbreaker:frame.glsl>
#include <bellbreaker:sky.glsl>
#include <bellbreaker:light.glsl>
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
    vec2 ground = vec2(vPos.x + vPos.y * 0.6, vPos.z - vPos.y * 0.4);
#ifdef FAR
    // From the air anything that repeats shows as a grid, so every pattern out here is two, turned against each other.
    const mat2 turn = mat2(0.788, 0.616, -0.616, 0.788);
    float close = smoothstep(420.0, 90.0, dist);
    vec4 macro = texture(NoiseTex, turn * ground * 0.0011) * 0.5 + texture(NoiseTex, ground.yx * 0.0029 + 0.4) * 0.3 + texture(NoiseTex, turn * ground.yx * 0.0083) * 0.2;
    macro = mix(clamp((macro - 0.5) * 1.5 + 0.5, 0.0, 1.0), texture(NoiseTex, ground * 0.0105), close);
#else
    vec4 macro = texture(NoiseTex, ground * 0.0105);
#endif
    vec3 dqx = dFdx(q) * Screen.z, dqy = dFdy(q) * Screen.z;
    // Cliffs are painted from the side only, whichever side they face; the strata always run level.
    vec2 w = N.xz * N.xz;
    w = max(w / (w.x + w.y + 1e-4) - 0.18, 0.0);
    w /= w.x + w.y;
    // Undersides and steep slabs would smear when painted from the side.
    float slab = smoothstep(0.45, 0.72, abs(N.y));
    w *= 1.0 - slab;
    vec3 alb = vec3(0.0), tx = vec3(0.0), ty = vec3(0.0), tz = vec3(0.0), pert;
    float lift = (macro.r - 0.5) * 1.6;
    if (w.x > 0.0) layer(CliffTex, CliffNormal, q.zy * scale + vec2(0.0, lift * scale), dqx.zy * scale, dqy.zy * scale, w.x, alb, tx);
    if (w.y > 0.0) layer(CliffTex, CliffNormal, q.xy * scale + vec2(0.37, lift * scale), dqx.xy * scale, dqy.xy * scale, w.y, alb, tz);
    if (slab > 0.0) layer(CliffTex, CliffNormal, q.xz * scale, dqx.xz * scale, dqy.xz * scale, slab, alb, ty);
    pert = vec3(tz.x + ty.x, tx.y + tz.y, tx.x + ty.y) * 1.25;
    float surf = tx.z + ty.z + tz.z;
#ifndef INSTANCED
    // Bleached and stained beds.
    float band = textureLod(NoiseTex, vec2((vPos.y + macro.r * 2.5) * 0.019, 0.37), 2.5).g;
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
#ifdef FAR
        layer(GravelTex, GravelNormal, q.xz * g, dqx.xz * g, dqy.xz * g, 0.5, a, t);
        layer(GravelTex, GravelNormal, turn * q.xz * 0.0173, turn * dqx.xz * 0.0173, turn * dqy.xz * 0.0173, 0.5, a, t);
        vec3 plain = textureLod(GravelTex, vec2(0.5), 12.0).rgb;
        a = mix(plain * plain, a, 0.15 + 0.6 * close);
        t = mix(vec3(0.0, 0.0, 0.6), t, 0.12 + 0.6 * close);
#else
        layer(GravelTex, GravelNormal, q.xz * g, dqx.xz * g, dqy.xz * g, 1.0, a, t);
#endif
        a *= mix(vec3(0.74, 0.55, 0.42), vec3(1.16, 0.88, 0.63), macro.r);
#ifndef FAR
        // Blown sand between the stones, combed into ripples by the wind.
        float sandy = smoothstep(0.48, 0.66, macro.b + (0.62 - t.z) * 0.55) * (1.0 - sat(vBaked.z * 2.0)) * smoothstep(0.80, 0.93, N.y);
        if (sandy > 0.01) {
            float bendy = macro.g * 34.0 + macro.r * 9.0, ph = dot(q.xz, vec2(6.6, 2.3)) + bendy, fade = smoothstep(34.0, 8.0, dist);
            float rip = cos(ph), tall = 0.17 * fade;
            a = mix(a, vec3(0.42, 0.235, 0.125) * (0.84 + 0.13 * fade * sin(ph) + 0.35 * (macro.g - 0.5)) * (0.86 + 0.28 * a.g / 0.2), sandy * 0.88);
            t = mix(t, vec3(0.945 * rip * tall + t.x * 0.35, -0.33 * rip * tall + t.y * 0.35, 0.72), sandy * 0.88);
        }
#endif
        float green = smoothstep(0.30, 0.72, vBaked.w * 0.95 + (macro.g - 0.5) * 0.5 + (t.z - 0.6) * 0.5);
        if (green > 0.01) {
            vec3 b = vec3(0.0), u = vec3(0.0);
#ifdef FAR
            layer(TurfTex, TurfNormal, turn * q.xz * 0.0211, turn * dqx.xz * 0.0211, turn * dqy.xz * 0.0211, 1.0, b, u);
            vec3 even = textureLod(TurfTex, vec2(0.5), 12.0).rgb;
            b = mix(even * even, b, 0.15 + 0.5 * close) * (0.75 + 0.5 * macro.b);
            u = mix(vec3(0.0, 0.0, 0.6), u, 0.1 + 0.4 * close);
#else
            layer(TurfTex, TurfNormal, q.xz * g * 0.8 + 0.3, dqx.xz * g * 0.8, dqy.xz * g * 0.8, 1.0, b, u);
#endif
            a = mix(a, b * mix(vec3(0.72, 0.86, 0.75), vec3(1.25, 1.05, 0.8), macro.r), green);
            t = mix(t, u, green);
        }
        alb = mix(alb, a, flatness);
        pert = mix(pert, vec3(t.x, 0.0, -t.y), flatness);
        surf = mix(surf, t.z, flatness);
    }
#endif
#ifndef FAR
    // Right up close the same stone again, much finer, or it would look out of focus.
    float fine = smoothstep(13.0, 3.0, dist);
    if (fine > 0.0) {
        vec3 side = step(vec3(0.6), abs(N));
        vec2 fu = mix(mix(q.xy, q.zy, step(abs(N.z), abs(N.x))), q.xz, side.y);
        vec3 f = textureLod(CliffNormal, fu * 0.43, log2(dist * 0.9 * Screen.z + 1.0)).rgb;
        vec2 fb = (f.xy * 1.1 - 0.55) * fine;
        pert.xz += fb;
        pert.y += fb.y * (1.0 - side.y);
        surf = mix(surf, surf * mix(0.55, 1.4, f.z), fine);
        alb *= mix(1.0, 0.72 + 0.45 * f.z, fine);
    }
#endif
    vec3 ln = normalize(N + pert);
    vec3 n = normalize(vec3(dot(vR0, ln), dot(vR1, ln), dot(vR2, ln)));
    vec3 V = (Cam.xyz - vPos) / dist;

#ifdef INSTANCED
    float ao = vBaked.x * vParams.x, sun = vParams.y, wet = 0.0;
    ao *= mix(0.55, 1.0, smoothstep(-0.7, 0.3, vNormal.y));
#else
    float ao = vBaked.x, sun = vBaked.y * vParams.y, wet = sat(vBaked.z + Weather.y * (macro.b - 0.62));
#endif
#ifdef INSTANCED
    alb *= 1.0 - 0.35 * Weather.y * sat(vNormal.y + 0.4);
#else
    alb *= mix(1.0, 0.45, wet);
#endif
    float cavity = mix(0.5, 1.15, surf);
    float nl = max(dot(n, Sun.xyz), 0.0) * smoothstep(-0.12, 0.12, dot(vNormal, Sun.xyz));
#ifndef FAR
    if (nl * sun > 0.004) sun *= castShadow(vPos, vNormal, noise);
    ao *= contact(vPos, vNormal);
#endif
    vec3 light = SUN_COLOUR * Sun.w * nl * sun;
    // Light thrown back from the burning wall.
    vec3 bounce = vec3(0.17, 0.085, 0.045) * sat(-n.x * 0.4 + n.z * -0.5 + 0.5) * ao;
    // And up from sunlit ground into everything that overhangs it.
    bounce += vec3(0.20, 0.088, 0.036) * Sun.w * 0.13 * sat(0.45 - n.y * 0.75) * ao;
    // Light that reaches into a red crack has bounced off red stone a few times.
    vec3 deep = pow(vec3(max(ao * cavity, 1e-3)), vec3(0.86, 1.06, 1.16));
    vec3 col = alb * (light + ambient(n) * deep * 1.08 + bounce * cavity);
    // Dry stone still catches a low sun along its edges.
    if (nl * sun > 0.004) col += light * specular(n, V, Sun.xyz, 0.62) * 0.22 * cavity;
#ifndef INSTANCED
    if (wet > 0.02) {
        float fres = 0.03 + 0.6 * pow(1.0 - sat(dot(n, V)), 5.0);
        col += (light * specular(n, V, Sun.xyz, 0.3) + ambient(reflect(-V, n)) * fres * ao) * wet;
    }
#endif
    if (Count.y > 0.5) col += pointLights(vPos, n, V, alb, 0.6 * wet);
    fragColor = vec4(col * vAir.a + vAir.rgb, 1.0);
}
