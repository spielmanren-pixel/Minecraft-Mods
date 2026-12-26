#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
layout(location = 0) in vec2 vUv;
layout(location = 1) in vec4 vColour;
layout(location = 2) flat in float vKind;
layout(location = 3) in float vDist;
layout(location = 0) out vec4 fragColor;
void main() {
    float r = length(vUv);
    if (r > 1.0) discard;
    float a;
    if (vKind > 1.5) a = exp(-abs(r - 0.8) * 16.0) * smoothstep(1.0, 0.9, r);              // ring
    else if (vKind > 0.5) {                                                                // smoke
        float n = texture(NoiseTex, vUv * 0.22 + vec2(vDist * 0.013, vColour.r * 3.0)).r;
        a = smoothstep(1.0, 0.1, r + (n - 0.5) * 0.9);
    } else { a = 1.0 - r; a = a * a * (1.0 + 3.0 * smoothstep(0.35, 0.0, r)); }            // spark
    a *= smoothstep(0.15, 1.2, vDist);
    fragColor = vec4(vColour.rgb * a, vColour.a * a);
}
