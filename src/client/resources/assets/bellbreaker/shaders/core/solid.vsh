#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bellbreaker:frame.glsl>
#include <bellbreaker:sky.glsl>
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Normal;
layout(location = 2) in vec4 Baked;
#ifdef INSTANCED
layout(location = 3) in vec4 Row0;
layout(location = 4) in vec4 Row1;
layout(location = 5) in vec4 Row2;
layout(location = 6) in vec4 Params;
#endif
layout(location = 0) out vec3 vPos;
layout(location = 1) out vec3 vNormal;
layout(location = 2) out vec4 vBaked;
layout(location = 3) out vec3 vLocal;
layout(location = 4) out vec4 vParams;
layout(location = 5) out vec3 vLocalNormal;
layout(location = 6) flat out vec3 vR0;
layout(location = 7) flat out vec3 vR1;
layout(location = 8) flat out vec3 vR2;
layout(location = 9) out vec4 vAir;
void main() {
    vBaked = Baked;
#ifdef INSTANCED
    vec4 p = vec4(Position, 1.0);
    vPos = vec3(dot(Row0, p), dot(Row1, p), dot(Row2, p));
    vNormal = normalize(vec3(dot(Row0.xyz, Normal.xyz), dot(Row1.xyz, Normal.xyz), dot(Row2.xyz, Normal.xyz)));
    vLocal = Position * length(vec3(Row0.x, Row1.x, Row2.x));
    vParams = Params;
    vR0 = normalize(Row0.xyz); vR1 = normalize(Row1.xyz); vR2 = normalize(Row2.xyz);
#else
    vPos = Position;
    vNormal = Normal.xyz;
    vLocal = Position;
    vParams = vec4(1.0, 1.0, 0.0, 0.0);
    // Rain darkens stone and lies wherever it is level.
    vBaked.z = max(Baked.z, Weather.y * Baked.x * (0.42 + 0.50 * smoothstep(0.5, 0.85, Normal.y)));
#ifdef CLOTH
    vParams = vec4(Baked.xy, floor(Baked.w * 255.0 / 60.0 + 0.5), 0.0);
    vLocal = vec3(Normal.w, Baked.z, 0.0);
#endif
    vR0 = vec3(1.0, 0.0, 0.0); vR1 = vec3(0.0, 1.0, 0.0); vR2 = vec3(0.0, 0.0, 1.0);
#endif
    vParams.y *= cloudShade(vPos);
    vLocalNormal = Normal.xyz;
    vAir = air(vPos);
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
