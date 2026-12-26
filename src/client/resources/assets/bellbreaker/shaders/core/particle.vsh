#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bellbreaker:frame.glsl>
layout(location = 0) in vec4 PosSize;
layout(location = 1) in vec4 Streak;   // velocity stretch xyz, kind
layout(location = 2) in vec4 Colour;   // premultiplied by the shader; a = coverage, 0 = pure light
layout(location = 0) out vec2 vUv;
layout(location = 1) out vec4 vColour;
layout(location = 2) flat out float vKind;
layout(location = 3) out float vDist;
void main() {
    vec2 c = vec2(gl_VertexIndex == 1 || gl_VertexIndex == 2 || gl_VertexIndex == 4 ? 1.0 : -1.0, gl_VertexIndex == 2 || gl_VertexIndex >= 4 ? 1.0 : -1.0);
    vec3 view = normalize(PosSize.xyz - Cam.xyz);
    float len = length(Streak.xyz);
    vec3 right, up;
    if (len > 0.001) {
        up = Streak.xyz * 0.5;
        right = normalize(cross(up, view) + 1e-5) * PosSize.w;
        up += normalize(up) * PosSize.w;
    } else {
        float a = fract(Streak.w) * 13.96; // its own angle, wherever it drifts
        right = normalize(cross(view, vec3(0.0, 1.0, 0.001)));
        up = cross(right, view);
        vec3 r2 = right * cos(a) + up * sin(a);
        up = (up * cos(a) - right * sin(a)) * PosSize.w;
        right = r2 * PosSize.w;
    }
    vec3 p = PosSize.xyz + right * c.x + up * c.y;
    vUv = c;
    vColour = Colour;
    vKind = Streak.w;
    vDist = distance(p, Cam.xyz);
    gl_Position = ViewProj * vec4(p, 1.0);
}
