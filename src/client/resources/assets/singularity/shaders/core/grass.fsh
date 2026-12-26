#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
#include <singularity:light.glsl>
layout(location = 0) in vec3 vPos;
layout(location = 1) in vec4 vLit;
layout(location = 2) in vec3 vNormal;
layout(location = 0) out vec4 fragColor;
void main() {
    vec3 V = normalize(Cam.xyz - vPos);
    vec3 n = normalize(vNormal * (gl_FrontFacing ? 1.0 : -1.0) + vec3(0.0, 1.2, 0.0));
    vec3 alb = mix(vec3(0.045, 0.055, 0.018), vec3(0.17, 0.115, 0.045), vLit.w) * mix(0.35, 1.5, vLit.x);
    vec2 occ = occluders(vPos, n);
    float sun = vLit.z * occ.x;
    float through = pow(max(dot(-V, Sun.xyz), 0.0), 3.0);
    vec3 col = alb * (ambient(n) * vLit.y * mix(0.45, 1.0, vLit.x) * occ.y
        + SUN_COLOUR * Sun.w * sun * (0.35 * max(dot(n, Sun.xyz), 0.0) + 0.25 + 1.4 * through * vLit.x));
    col += alb * SUN_COLOUR * through * vLit.x * 0.9;
    col += pointLights(vPos, n, V, alb, 0.1) + alb * shockGlow(vPos) * 3.0;
    fragColor = vec4(fogged(col, vPos), distance(vPos, Cam.xyz));
}
