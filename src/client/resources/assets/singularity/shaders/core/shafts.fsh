#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
uniform sampler2D SourceTex;
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec2 d = (SunScreen.xy - vUv) / 22.0 * 0.85;
    vec2 p = vUv + d * hash12(gl_FragCoord.xy);
    float sum = 0.0, w = 1.0;
    for (int i = 0; i < 22; i++) {
        sum += texture(SourceTex, p).a * w;
        w *= 0.945;
        p += d;
    }
    fragColor = vec4(vec3(sum / 12.0) * SunScreen.z, 1.0);
}
