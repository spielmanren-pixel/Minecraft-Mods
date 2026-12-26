#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
layout(location = 0) out vec2 vUv;
void main() {
    vec2 p = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2) * 2.0 - 1.0;
    // Reversed depth: the far plane is 0, or -1 when clip space runs -1..1.
#ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_Position = vec4(p, 0.0, 1.0);
#else
    gl_Position = vec4(p, -1.0, 1.0);
#endif
    vUv = p * 0.5 + 0.5;
}
