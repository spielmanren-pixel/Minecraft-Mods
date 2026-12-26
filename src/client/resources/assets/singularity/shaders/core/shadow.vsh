#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Normal;
layout(location = 2) in vec4 Baked;
#ifdef INSTANCED
layout(location = 3) in vec4 Row0;
layout(location = 4) in vec4 Row1;
layout(location = 5) in vec4 Row2;
layout(location = 6) in vec4 Params;
#endif
void main() {
    vec4 p = vec4(Position, 1.0);
#ifdef INSTANCED
    p.xyz = vec3(dot(Row0, p), dot(Row1, p), dot(Row2, p));
#endif
#ifdef WIDE
    vec4 s = ShadowFar * p;
#else
    vec4 s = ShadowNear * p;
#endif
#ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_Position = vec4(s.xy * 2.0 - 1.0, s.z, 1.0);
#else
    gl_Position = vec4(s.xyz * 2.0 - 1.0, 1.0);
#endif
}
