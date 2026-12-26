#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
#include <singularity:sky.glsl>
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Normal;
layout(location = 2) in vec4 Baked;
layout(location = 3) in vec4 Tuft;     // xyz, scale
layout(location = 4) in vec4 TuftB;    // yaw, occlusion, sun, dry
layout(location = 0) out vec3 vPos;
layout(location = 1) out vec4 vLit;    // height, occlusion, sun, dry
layout(location = 2) out vec3 vNormal;
void main() {
    float c = cos(TuftB.x), s = sin(TuftB.x), h = Position.y;
    float d = distance(Tuft.xyz, Cam.xyz);
    float size = Tuft.w * smoothstep(70.0, 48.0, d);
    vec3 p = vec3(Position.x * c - Position.z * s, h, Position.x * s + Position.z * c) * size;
    vNormal = normalize(vec3(Normal.x * c - Normal.z * s, Normal.y, Normal.x * s + Normal.z * c));
    p += Tuft.xyz;
    float gust = textureLod(NoiseTex, Tuft.xz * 0.011 - TIME * vec2(0.055, 0.012), 0.0).r;
    float flutter = sin(TIME * 5.0 + Tuft.x * 2.1 + Tuft.z * 1.7) * 0.06;
    vec2 bend = vec2(-0.85, -0.2) * (gust * gust * 0.9 + 0.08 + flutter);
    for (int i = 0; i < 4; i++) if (Occ[i].w > 0.0) {
        vec2 away = p.xz - Occ[i].xz;
        float r = length(vec3(away, (p.y - Occ[i].y) * 0.5));
        bend += away / max(r, 0.1) * smoothstep(1.3, 0.2, r) * 1.2;
    }
    for (int i = 0; i < 2; i++) if (Shock[i].w > 0.0) {
        vec2 away = p.xz - Shock[i].xz;
        float r = length(away);
        bend += away / max(r, 0.1) * exp(-abs(r - Shock[i].w) * 0.35) * 1.6;
    }
    p.xz += bend * h * h * size;
    p.y -= dot(bend, bend) * h * h * size * 0.28;
    vPos = p;
    vLit = vec4(h, TuftB.yzw);
    gl_Position = ViewProj * vec4(p, 1.0);
}
