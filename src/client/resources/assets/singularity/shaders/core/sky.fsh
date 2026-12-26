#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
#include <singularity:hole.glsl>
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec4 far = InvViewProj * vec4(vUv * 2.0 - 1.0, 0.5, 1.0);
    vec3 dir = normalize(far.xyz / far.w - Cam.xyz);
#ifdef SPACE
    vec4 h = traceHole(dir, 90);
    vec3 neb = vec3(0.0);
    float n1 = texture(NoiseTex, dir.xy * 0.35 + dir.z * 0.21).r, n2 = texture(NoiseTex, dir.zy * 0.8 + 0.3).g;
    neb += vec3(0.05, 0.035, 0.11) * smoothstep(0.35, 1.0, n1) + vec3(0.16, 0.05, 0.03) * pow(sat(n1 * n2 * 1.7), 3.0);
    vec3 col = h.rgb + h.a * (stars(dir) + neb);
#else
    vec3 view = dir;
    vec4 h = vec4(0.0, 0.0, 0.0, 1.0);
    float near = dot(dir, Hole.xyz);
    float cone = cos(min(1.4, 12.0 / max(Hole.w, 1.0)));
    if (Hole.w > 0.0 && near > cone) h = traceHole(dir, 44);
    float edge = Hole.w > 0.0 ? smoothstep(cone, mix(cone, 1.0, 0.25), near) : 0.0;
    dir = normalize(mix(view, dir, edge));
    vec3 col = skyColour(dir, 0.0);
    // The storm thins around the hole and its glow bleeds into the clouds.
    float g = Hole.w > 0.0 ? sat((near - cos(1.0)) / (1.0 - cos(1.0))) : 0.0;
    col = mix(col, col * vec3(0.42, 0.34, 0.42), g * g * 0.9);
    col += stars(dir) * smoothstep(0.55, 0.95, g) * 0.6;
    col += vec3(1.0, 0.42, 0.16) * pow(g, 7.0) * 0.55 * HoleUp.w;
    col = mix(col, h.rgb + col * h.a, edge);
    col = mix(col, stormColour(view), storm());
#endif
    fragColor = vec4(col, 9000.0);
}
