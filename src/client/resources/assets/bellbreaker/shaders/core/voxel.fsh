#version 330
#extension GL_ARB_separate_shader_objects : require

// The old world: plain cubes, lit by the thing that is swallowing them.
#include <bellbreaker:frame.glsl>
#include <bellbreaker:sky.glsl>
layout(location = 0) in vec3 vPos;
layout(location = 1) in vec3 vNormal;
layout(location = 2) in vec4 vBaked;
layout(location = 3) in vec3 vLocal;
layout(location = 4) in vec4 vParams;  // occlusion, heat, seed, material
layout(location = 5) in vec3 vLocalNormal;
layout(location = 6) flat in vec3 vR0;
layout(location = 7) flat in vec3 vR1;
layout(location = 8) flat in vec3 vR2;
layout(location = 9) in vec4 vAir;
layout(location = 0) out vec4 fragColor;
void main() {
    vec2 px = floor(vBaked.xy * 15.999);
    float n = hash12(px + vParams.z * 91.0 + vLocalNormal.xz * 17.0);
    float m = vParams.w;
    vec3 dirt = mix(vec3(0.22, 0.13, 0.07), vec3(0.34, 0.22, 0.13), n), grass = mix(vec3(0.12, 0.26, 0.06), vec3(0.24, 0.42, 0.11), n);
    vec3 c = dirt;
    if (m < 0.5) c = vLocalNormal.y > 0.5 || (abs(vLocalNormal.y) < 0.5 && px.y > 11.5 + 2.0 * hash12(vec2(px.x, vParams.z))) ? grass : dirt;
    else if (m > 9.5) c = mix(vec3(0.075, 0.045, 0.03), vec3(0.13, 0.075, 0.045), n);
    else if (m > 8.5) c = vec3(mix(0.42, 0.62, n));
    else if (m > 7.5) c = vec3(mix(0.62, 0.78, n));
    else if (m > 6.5) c = mix(vec3(0.95, 0.42, 0.08), vec3(1.0, 0.78, 0.30), n);
    else if (m > 5.5) c = mix(vec3(0.42, 0.04, 0.035), vec3(0.58, 0.075, 0.06), n);
    else if (m > 4.5) c = mix(vec3(0.33, 0.21, 0.10), vec3(0.47, 0.32, 0.17), hash12(vec2(floor(px.y / 4.0), vParams.z))) * (0.85 + 0.15 * n) * (mod(px.y, 4.0) < 0.5 ? 0.6 : 1.0);
    else if (m > 3.5) c = mix(vec3(0.07, 0.20, 0.05), vec3(0.15, 0.32, 0.09), n);
    else if (m > 2.5) c = mix(vec3(0.20, 0.13, 0.07), vec3(0.32, 0.22, 0.12), hash12(vec2(px.x, 3.0)));
    else if (m > 1.5) c = vec3(mix(0.20, 0.32, n));
    vec3 l = Hole.xyz;
    vec3 V = normalize(Cam.xyz - vPos);
    float d = max(dot(vNormal, l), 0.0);
    vec3 col = c * (vec3(1.0, 0.55, 0.27) * (d * 3.4 + 0.10) + vec3(0.05, 0.07, 0.14) * (0.6 + 0.4 * vNormal.y) * 1.6) * vParams.x;
    col += vec3(1.0, 0.5, 0.2) * pow(1.0 - max(dot(vNormal, V), 0.0), 4.0) * 0.35 * d;
    col = mix(col, vec3(1.0, 0.36, 0.08) * (1.0 + 5.0 * n), vParams.y * vParams.y);
    col += c * vec3(0.30, 0.21, 0.17) * max(vParams.x - 1.2, 0.0) * (0.7 + 0.3 * vNormal.y); // the put-together island, seen from its dark side
    if (m > 6.5 && m < 7.5) col += c * 2.4;
    if (Sky.w > 0.0) col = (col + c * ambient(vNormal) * 0.8) * vAir.a + vAir.rgb;
    fragColor = vec4(col, 1.0);
}
