#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
#include <singularity:light.glsl>
// vBaked: occlusion, inner light, metal, polish. vParams: occlusion, sun, strength of the inner light, material.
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

void main() {
    vec3 n = normalize(vNormal);
    vec3 V = normalize(Cam.xyz - vPos);
    vec3 w = abs(vLocalNormal);
    vec2 uv = w.x > w.z ? (w.x > w.y ? vLocal.zy : vLocal.xz) : (w.z > w.y ? vLocal.xy : vLocal.xz);
    float metal = smoothstep(0.35, 0.65, vBaked.z), polish = vBaked.w;
#ifdef HERO
    vec3 wear = vec3(texture(NoiseTex, uv * 1.4).r, texture(NoiseTex, uv * 5.3).g, texture(NoiseTex, uv * 2.6).b);
    // Waxed canvas and leather, brass and blued steel, all of it well used.
    float weave = sin(uv.x * 720.0) * sin(uv.y * 720.0) * 0.12;
    vec3 soft = mix(vec3(0.060, 0.040, 0.028), vec3(0.105, 0.088, 0.070), smoothstep(0.12, 0.3, polish)) * (0.75 + 0.5 * wear.r + weave);
    // The hood and collar are unbleached linen, greyer where it has been handled.
    soft = mix(mix(vec3(0.140, 0.098, 0.062), vec3(0.290, 0.210, 0.130), wear.r) * (0.8 + 0.35 * wear.g + weave), soft, smoothstep(0.104, 0.118, polish));
    vec3 hard = mix(vec3(0.20, 0.13, 0.065), vec3(0.10, 0.095, 0.092), smoothstep(0.55, 0.75, polish));
    hard = mix(hard, hard * 1.9, smoothstep(0.62, 0.8, wear.g * 0.5 + (1.0 - vBaked.x) * 0.2 + wear.r * 0.35));
    float bump = 0.10;
#else
    vec3 wear = vec3(texture(NoiseTex, uv * 0.055).r, texture(NoiseTex, uv * 0.31).g, texture(NoiseTex, uv * 0.9).b);
    vec3 soft, hard;
    float kind = vParams.w, bump = 0.22;
    if (kind < 0.5) { // hide and horn
        soft = mix(vec3(0.060, 0.050, 0.047), vec3(0.150, 0.118, 0.095), wear.r) * (0.7 + 0.6 * wear.g);
        hard = mix(vec3(0.20, 0.17, 0.135), vec3(0.34, 0.29, 0.22), wear.g) * (0.55 + 0.6 * wear.r);
        metal *= 0.0;
        soft = mix(soft, hard, smoothstep(0.35, 0.65, vBaked.z));
        hard = soft;
    } else if (kind < 1.5) { // bronze left out in the weather
        soft = vec3(0.10, 0.17, 0.14) * (0.7 + 0.5 * wear.g);
        hard = mix(vec3(0.34, 0.20, 0.085), vec3(0.17, 0.115, 0.06), wear.r);
        float green = smoothstep(0.42, 0.68, wear.g * 0.55 + wear.r * 0.35 + (1.0 - vBaked.x) * 0.5);
        metal *= 1.0 - 0.85 * green;
        polish *= 1.0 - 0.6 * green;
    } else { // timber and iron straps
        float grain = texture(NoiseTex, vec2(uv.x * 1.7, uv.y * 0.09)).g;
        soft = mix(vec3(0.045, 0.034, 0.027), vec3(0.155, 0.118, 0.086), grain) * (0.7 + 0.5 * wear.r);
        hard = mix(vec3(0.10, 0.085, 0.075), vec3(0.16, 0.075, 0.035), smoothstep(0.4, 0.7, wear.g));
        polish *= 1.0 - 0.5 * wear.g;
    }
#endif
#ifndef HERO
    // Skin and resin: darker cords run through it where the two noises cross.
    float cords = smoothstep(0.80, 0.98, 1.0 - abs(wear.b + wear.g - 1.0) * 2.2);
    if (kind < 0.5) soft *= 1.0 - 0.35 * cords;
#endif
    n = normalize(n + (wear.gbr - 0.5) * bump);
    float rough = clamp(1.0 - polish + (wear.g - 0.5) * 0.4, 0.2, 1.0);
    vec3 F0 = mix(vec3(0.035), hard * 2.2, metal);
    vec3 base = mix(soft, hard * 0.35, metal);
    float ao = vBaked.x * vParams.x, sun = vParams.y;
    float nl = max(dot(n, Sun.xyz), 0.0);
    if (nl * sun > 0.004) sun *= castShadow(vPos, normalize(vNormal), dither(gl_FragCoord.xy));
    vec3 light = SUN_COLOUR * Sun.w * nl * sun;
    vec3 col = base * (light + ambient(n) * ao * 1.1);
    float edge = pow(1.0 - sat(dot(n, V)), 5.0);
    vec3 R = reflect(-V, n);
    col += skyColour(vec3(R.x, abs(R.y) + 0.02, R.z), mix(2.5, 7.0, rough)) * smoothstep(-0.7, 0.3, R.y) * (F0 * mix(smoothstep(0.1, 0.4, polish), 1.0, metal) + (1.0 - F0) * edge * (1.0 - rough) * 0.8) * ao;
    col += light * specular(n, V, Sun.xyz, max(rough, 0.28)) * F0 * 2.5;
#ifdef HERO
    // The bright horizon wraps a little light round the figure.
    col += SUN_COLOUR * edge * sat(dot(-V, Sun.xyz) + 0.3) * (0.15 + sun) * ao * 0.35;
#endif
    if (Count.y > 0.5) col += pointLights(vPos, n, V, base + 0.02, 1.0 - rough);
    // Resin, eyes and embers: warm, brighter where the skin is thin.
#ifdef HERO
    col += vec3(1.0, 0.36, 0.07) * vBaked.y * vParams.z * (0.5 + 0.8 * sat(dot(n, V)) + wear.r * 0.5);
#else
    float thin = sat(dot(n, V)) * (0.55 + 0.9 * wear.g);
    col += mix(vec3(0.20, 0.022, 0.006), vec3(0.95, 0.33, 0.05), thin) * vBaked.y * vBaked.y * vParams.z * (0.25 + 0.75 * thin) * (1.0 - 0.75 * cords);
#endif
    fragColor = vec4(col * vAir.a + vAir.rgb, 1.0);
}
