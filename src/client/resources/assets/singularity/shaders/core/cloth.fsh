#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
#include <singularity:light.glsl>
// vLocal.xy: across and down the cloak, 0 to 1. vParams: occlusion, sun, dye.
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

vec3 dye(float d) {
    return d < 0.5 ? vec3(0.235, 0.050, 0.030) : d < 1.5 ? vec3(0.045, 0.075, 0.150) : d < 2.5 ? vec3(0.250, 0.150, 0.035) : vec3(0.060, 0.100, 0.055);
}

void main() {
    vec2 uv = vec2(vLocal.x * 0.62, vLocal.y * 1.16);
    vec4 fade = texture(NoiseTex, uv * 0.55 + vParams.z * 0.3), fray = texture(NoiseTex, vec2(uv.x * 2.3, 0.21 + vParams.z * 0.17));
    // A torn hem, and a couple of old holes near it.
    if (vLocal.y > 0.955 + 0.045 * fray.g - 0.05 * smoothstep(0.72, 0.9, fray.r)) discard;
    vec3 N = normalize(vNormal), n = gl_FrontFacing ? N : -N;
    vec3 V = normalize(Cam.xyz - vPos);
    vec2 thread = sin(uv * vec2(1500.0, 1500.0));
    float near = smoothstep(9.0, 2.0, distance(vPos, Cam.xyz));
    vec3 crease = (texture(NoiseTex, vec2(uv.x * 3.1, uv.y * 0.55)).rgb - 0.5);
    n = normalize(n + crease * 0.32);
    float band = smoothstep(0.004, 0.0, abs(abs(vLocal.y - 0.905) - 0.013) - 0.002);
    vec3 alb = dye(vParams.z) * mix(0.62, 1.35, fade.r) * (1.0 + thread.x * thread.y * 0.16 * near);
    alb = mix(alb, vec3(dot(alb, vec3(0.4))) * vec3(1.25, 1.1, 0.95), 0.25 + 0.35 * smoothstep(0.6, 1.0, vLocal.y)); // sun-bleached, dusty at the bottom
    alb = mix(alb, vec3(0.30, 0.25, 0.17), band * 0.75);
    float ao = vParams.x * mix(0.7, 1.0, smoothstep(0.0, 0.18, vLocal.y)), sun = vParams.y;
    if (!gl_FrontFacing) ao *= 0.6;
    float facing = dot(n, Sun.xyz);
    if (sun > 0.004) sun *= castShadow(vPos, facing > 0.0 ? n : -n, dither(gl_FragCoord.xy));
    vec3 light = SUN_COLOUR * Sun.w * sun;
    vec3 col = alb * (light * (max(facing, 0.0) + 0.38 * max(-facing, 0.0)) + ambient(n) * ao * 1.1);
    float sheen = pow(1.0 - sat(dot(n, V)), 3.0);
    col += (alb * 0.8 + 0.012) * sheen * (ambient(n) * ao + light * 0.35);
    if (Count.y > 0.5) col += pointLights(vPos, n, V, alb, 0.0);
    fragColor = vec4(col * vAir.a + vAir.rgb, 1.0);
}
