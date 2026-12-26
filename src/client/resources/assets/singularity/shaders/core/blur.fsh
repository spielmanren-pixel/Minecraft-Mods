#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
uniform sampler2D SourceTex;
#ifdef FIRST
uniform sampler2D DepthTex;
#endif
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec2 t = 1.0 / vec2(textureSize(SourceTex, 0));
#ifdef DOWN
#ifdef FIRST
    t *= 1.35; // straight to a quarter of the size
#endif
    vec4 c = texture(SourceTex, vUv + t * vec2(-0.75, -0.75)) + texture(SourceTex, vUv + t * vec2(0.75, -0.75))
        + texture(SourceTex, vUv + t * vec2(-0.75, 0.75)) + texture(SourceTex, vUv + t * vec2(0.75, 0.75));
    c *= 0.25;
#ifdef FIRST
    // rgb = light for bloom, a = open sky toward the sun for the light shafts.
    vec3 h = min(c.rgb, 24.0);
    float l = max(h.r, max(h.g, h.b));
    float sky = step(texture(DepthTex, vUv).r, 1e-6);
    vec2 d = (vUv - SunScreen.xy) * vec2(SunScreen.w, 1.0);
    c = vec4(h * smoothstep(0.8, 3.0, l), sky * exp(-dot(d, d) * 7.0));
#endif
    fragColor = c;
#else
    vec3 c = texture(SourceTex, vUv).rgb * 4.0;
    c += (texture(SourceTex, vUv + t * vec2(-1.0, 0.0)).rgb + texture(SourceTex, vUv + t * vec2(1.0, 0.0)).rgb
        + texture(SourceTex, vUv + t * vec2(0.0, -1.0)).rgb + texture(SourceTex, vUv + t * vec2(0.0, 1.0)).rgb) * 2.0;
    c += texture(SourceTex, vUv + t).rgb + texture(SourceTex, vUv - t).rgb
        + texture(SourceTex, vUv + t * vec2(-1.0, 1.0)).rgb + texture(SourceTex, vUv + t * vec2(1.0, -1.0)).rgb;
    fragColor = vec4(c / 16.0, 0.0);
#endif
}
