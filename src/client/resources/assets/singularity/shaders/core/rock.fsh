#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
#include <singularity:light.glsl>
uniform sampler2D RockTex;
uniform sampler2D RockNormal;
uniform sampler2D GroundTex;
uniform sampler2D GroundNormal;
layout(location = 0) in vec3 vPos;
layout(location = 1) in vec3 vNormal;
layout(location = 2) in vec4 vBaked;   // occlusion, sun, wet, green
layout(location = 3) in vec3 vLocal;
layout(location = 4) in vec4 vParams;  // occlusion, sun, glow, seed
layout(location = 5) in vec3 vLocalNormal;
layout(location = 6) flat in vec3 vR0;
layout(location = 7) flat in vec3 vR1;
layout(location = 8) flat in vec3 vR2;
layout(location = 0) out vec4 fragColor;

vec3 nx, ny, nz;
void side(vec2 uv, float w, inout vec3 alb, inout vec3 nrm, vec2 dx, vec2 dy) {
    vec3 a = textureGrad(RockTex, uv, dx, dy).rgb;
    vec3 n = textureGrad(RockNormal, uv, dx, dy).rgb;
    alb += a * a * w;
    nrm += vec3(n.xy * 2.0 - 1.0, n.z) * w;
}

void main() {
    vec3 N = normalize(vLocalNormal);
    float dist = distance(vPos, Cam.xyz);
    vec3 w = pow(abs(N), vec3(5.0));
    w = max(w - 0.03, 0.0);
    w /= w.x + w.y + w.z;
#ifdef FAR
    float scale = 0.012;
#elif defined(INSTANCED)
    float scale = 0.33;
#else
    float scale = 0.115;
#endif
    vec3 q = vLocal * scale;
    vec3 qx = dFdx(q), qy = dFdy(q);
    vec3 alb = vec3(0.0), nrm = vec3(0.0);
    vec3 pert = vec3(0.0);
    vec3 t;
    if (w.x > 0.0) { t = vec3(0.0); side(q.zy, w.x, alb, t, qx.zy, qy.zy); pert += vec3(0.0, t.y, t.x); nrm.z += t.z; }
    if (w.y > 0.0) { t = vec3(0.0); side(q.xz, w.y, alb, t, qx.xz, qy.xz); pert += vec3(t.x, 0.0, -t.y); nrm.z += t.z; }
    if (w.z > 0.0) { t = vec3(0.0); side(q.xy, w.z, alb, t, qx.xy, qy.xy); pert += vec3(t.x, t.y, 0.0); nrm.z += t.z; }
    float surf = nrm.z; // roughness and cavity
#if !defined(FAR) && !defined(INSTANCED)
    // A second, larger octave hides the tiling and keeps distant cliffs detailed.
    vec2 big = (w.x > w.z ? vLocal.zy : vLocal.xy) * 0.021;
    vec3 a2 = texture(RockTex, big).rgb;
    vec3 n2 = texture(RockNormal, big).rgb;
    alb *= mix(0.55, 1.75, sat(dot(a2, vec3(0.9))));
    vec2 b2 = (n2.xy * 2.0 - 1.0) * 1.1 * (1.0 - w.y);
    pert += w.x > w.z ? vec3(0.0, b2.y, b2.x) : vec3(b2.x, b2.y, 0.0);
#endif
    // Sediment bands.
    float warp = texture(NoiseTex, vPos.xz * 0.004).r * 9.0;
    float band = texture(NoiseTex, vec2((vPos.y + warp) * 0.021, 0.37)).g;
    vec3 tint = mix(vec3(0.62, 0.60, 0.70), vec3(1.30, 0.98, 0.80), smoothstep(0.25, 0.75, band));
    alb *= tint;
    float gloss = 0.25;

    float green = vBaked.w;
#ifndef INSTANCED
    float gn = texture(NoiseTex, vPos.xz * 0.045).g;
    green = smoothstep(0.35, 0.75, green * 0.9 + (gn - 0.5) * 0.7);
    if (green > 0.01) {
#ifdef FAR
        vec2 guv = vPos.xz * 0.02;
#else
        vec2 guv = vPos.xz * 0.19;
#endif
        vec3 g = texture(GroundTex, guv).rgb;
        vec3 gN = texture(GroundNormal, guv).rgb;
        alb = mix(alb, g * g * vec3(1.05, 0.95, 0.8), green);
        pert = mix(pert, vec3(gN.x * 2.0 - 1.0, 0.0, -(gN.y * 2.0 - 1.0)), green);
        surf = mix(surf, gN.z, green);
    }
#endif
    vec3 ln = normalize(N + pert * 1.15);
    vec3 n = normalize(vec3(dot(vR0, ln), dot(vR1, ln), dot(vR2, ln)));
    vec3 V = normalize(Cam.xyz - vPos);

#ifdef INSTANCED
    float ao = vBaked.x * vParams.x, sun = vParams.y;
    vec2 occ = vec2(1.0);
    float wet = 0.0;
#else
    float ao = vBaked.x, sun = vBaked.y;
    float wet = vBaked.z;
#ifdef FAR
    vec2 occ = vec2(1.0);
#else
    vec2 occ = occluders(vPos, vNormal);
#endif
#endif
    // Damp seams on shaded rock, puddles near the river.
    wet = max(wet, 0.55 * smoothstep(0.62, 0.8, texture(NoiseTex, vPos.xz * 0.013 + 0.4).r) * (1.0 - green));
    alb *= mix(1.0, 0.42, wet);
    float rough = mix(mix(0.95, 0.6, surf * 0.0 + (1.0 - surf)), 0.22, wet);
    float cavity = mix(0.55, 1.15, surf);

    float nl = max(dot(n, Sun.xyz), 0.0) * smoothstep(-0.12, 0.12, dot(vNormal, Sun.xyz));
    vec3 sunLight = SUN_COLOUR * Sun.w * nl * sun * occ.x;
    // Light thrown back from the burning wall.
    vec3 bounce = vec3(0.16, 0.07, 0.035) * sat(-n.x * 0.4 + n.z * -0.5 + 0.5) * ao;
    vec3 col = alb * (sunLight + (ambient(n) * ao + bounce) * occ.y * cavity);
    float fres = 0.04 + 0.96 * pow(1.0 - sat(dot(n, V)), 5.0);
    vec3 R = reflect(-V, n);
    col += SUN_COLOUR * Sun.w * nl * sun * occ.x * specular(n, V, Sun.xyz, rough) * mix(0.25, 1.0, wet);
    col += skyColour(vec3(R.x, abs(R.y) + 0.05, R.z), 6.0) * fres * ao * ao * mix(0.12, 0.75, wet) * occ.y;
    col += pointLights(vPos, n, V, alb, mix(0.1, 0.8, wet));
    col += alb * shockGlow(vPos) * 1.8;
#ifdef INSTANCED
    // Seams glow while held by gravity.
    float seam = smoothstep(0.5, 0.2, surf) + 0.25 * pow(1.0 - sat(dot(n, V)), 2.0);
    col += vec3(0.25, 0.55, 1.0) * seam * vParams.z * 3.5;
#endif
    fragColor = vec4(fogged(col, vPos), dist);
}
