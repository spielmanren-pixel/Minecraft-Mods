#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
#include <singularity:light.glsl>
layout(location = 0) in vec3 vPos;
layout(location = 1) in vec3 vNormal;
layout(location = 2) in vec4 vBaked;   // occlusion, emissive, metal, gloss
layout(location = 3) in vec3 vLocal;
layout(location = 4) in vec4 vParams;  // occlusion, sun, energy, palette
layout(location = 5) in vec3 vLocalNormal;
layout(location = 6) flat in vec3 vR0;
layout(location = 7) flat in vec3 vR1;
layout(location = 8) flat in vec3 vR2;
layout(location = 0) out vec4 fragColor;

vec3 energyColour(float p) {
    return p < 0.5 ? vec3(0.22, 0.55, 1.0) : p < 1.5 ? vec3(1.0, 0.42, 0.12) : p < 2.5 ? vec3(0.45, 1.0, 0.75) : vec3(0.85, 0.4, 1.0);
}

void main() {
    vec3 n = normalize(vNormal);
    if (!gl_FrontFacing) n = -n;
    vec3 V = normalize(Cam.xyz - vPos);
    vec3 l = vLocal;
    vec3 w = abs(vLocalNormal);
    vec2 uv = w.x > w.z ? (w.x > w.y ? l.zy : l.xz) : (w.z > w.y ? l.xy : l.xz);
#ifdef HERO
    float scratch = texture(NoiseTex, uv * 3.1).b, grime = texture(NoiseTex, uv * 1.3).g;
    float weave = 0.75 + 0.25 * sin(uv.x * 900.0) * sin(uv.y * 900.0);
#else
    float scratch = texture(NoiseTex, uv * 0.4).b, grime = texture(NoiseTex, uv * 0.07).g;
    float weave = 1.0;
#endif
    n = normalize(n + (vec3(scratch, texture(NoiseTex, uv.yx * 2.3).g, grime) - 0.5) * 0.12);
    float metal = vBaked.z;
    float rough = clamp(1.0 - vBaked.w + (grime - 0.5) * 0.35, 0.16, 1.0);
    vec3 cloth = vec3(0.030, 0.026, 0.030) * weave;
    vec3 steel = vec3(0.24, 0.235, 0.25) * mix(0.55, 1.15, grime);
    vec3 base = mix(cloth, steel, smoothstep(0.2, 0.7, metal));
    float ao = vBaked.x * vParams.x, sun = vParams.y;
#ifndef HERO
    sun *= occluders(vPos, n).x;
#endif
    float nl = max(dot(n, Sun.xyz), 0.0);
    vec3 F0 = mix(vec3(0.04), steel * 1.6, smoothstep(0.2, 0.7, metal));
    float fr = pow(1.0 - sat(dot(n, V)), 5.0);
    vec3 F = F0 + (1.0 - F0) * fr * (1.0 - rough * 0.6);
    vec3 diffuse = base * (1.0 - metal * 0.75);
    vec3 col = diffuse * (SUN_COLOUR * Sun.w * nl * sun + ambient(n) * ao * 1.15);
    vec3 R = reflect(-V, n);
    vec3 env = skyColour(vec3(R.x, abs(R.y) + 0.02, R.z), mix(2.0, 7.0, rough)) * smoothstep(-0.6, 0.25, R.y + 0.2);
    col += env * F * ao * 1.2;
    col += SUN_COLOUR * Sun.w * nl * sun * specular(n, V, Sun.xyz, max(rough, 0.25)) * mix(vec3(0.3), F0 * 3.0, metal);
    // Rim from the bright horizon behind the figure.
    col += SUN_COLOUR * pow(1.0 - sat(dot(n, V)), 3.0) * sat(dot(-V, Sun.xyz) + 0.35) * (0.25 + sun) * ao * 0.55;
    col += pointLights(vPos, n, V, base + 0.02, 1.0 - rough);
    col += shockGlow(vPos) * 0.4;
    float pulse = 0.85 + 0.15 * sin(TIME * 2.4 + vPos.y * 1.5);
    col += energyColour(vParams.w) * vBaked.y * vParams.z * pulse * 6.0;
    fragColor = vec4(fogged(col, vPos), distance(vPos, Cam.xyz));
}
