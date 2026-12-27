#version 330
#extension GL_ARB_separate_shader_objects : require

// The old world: plain cubes, lit by the thing that is swallowing them.
#include <bellbreaker:frame.glsl>
#include <bellbreaker:sky.glsl>
uniform sampler2D OldTex;
layout(location = 0) in vec3 vPos;
layout(location = 1) in vec3 vNormal;
layout(location = 2) in vec4 vBaked;
layout(location = 3) in vec3 vLocal;
layout(location = 4) in vec4 vParams;  // occlusion, heat, seed, material
layout(location = 5) in vec3 vLocalNormal;
layout(location = 6) flat in vec3 vR0;
layout(location = 7) flat in vec3 vR1;
layout(location = 8) flat in vec3 vR2;
layout(location = 9) in vec4 vAir;
layout(location = 0) out vec4 fragColor;
void main() {
    float m = vParams.w, n = hash12(floor(vBaked.xy * 15.999) + vParams.z * 91.0);
    vec3 c;
    float even = 0.0;
    if (m > 10.5) { // a lost piece: its colours come with it, and the light on each side is the old, flat kind
        c = pow(vBaked.rgb, vec3(2.2));
        vec3 a = abs(vLocalNormal);
        even = vBaked.a < 0.5 ? 1.0 : a.y > 0.5 ? (vLocalNormal.y > 0.0 ? 1.0 : 0.5) : a.z > 0.5 ? 0.8 : 0.6;
    } else {
        int tile = m < 0.5 ? (vLocalNormal.y > 0.5 ? 0 : vLocalNormal.y < -0.5 ? 2 : 1) : m < 1.5 ? 2 : m < 2.5 ? 3 : m < 3.5 ? (abs(vLocalNormal.y) > 0.5 ? 5 : 4) : 6;
        ivec2 px = ivec2(clamp(vBaked.xy, 0.0, 0.999) * 16.0);
        vec4 t = texelFetch(OldTex, ivec2(tile * 16 + px.x, 15 - px.y), 0);
        c = pow(t.rgb, vec3(2.2)) * (t.a < 0.5 ? 0.0 : 1.0);
    }
    vec3 l = Hole.xyz;
    vec3 V = normalize(Cam.xyz - vPos);
    float d = max(dot(vNormal, l), 0.0);
    vec3 col = c * (vec3(1.0, 0.55, 0.27) * (d * 3.4 + 0.10) + vec3(0.05, 0.07, 0.14) * (0.6 + 0.4 * vNormal.y) * 1.6) * vParams.x;
    col += vec3(1.0, 0.5, 0.2) * pow(1.0 - max(dot(vNormal, V), 0.0), 4.0) * 0.35 * d;
    col = mix(col, vec3(1.0, 0.36, 0.08) * (1.0 + 5.0 * n), vParams.y * vParams.y);
    col += c * vec3(0.30, 0.21, 0.17) * max(vParams.x - 1.2, 0.0) * (0.7 + 0.3 * vNormal.y); // the put-together island, seen from its dark side
    if (even > 0.0) col = mix(c * even * 1.15 * max(vParams.x, 1.0), col, 0.12);
    if (Sky.w > 0.0) col = (col + c * ambient(vNormal) * (even > 0.0 ? 0.1 : 0.8)) * vAir.a + vAir.rgb;
    fragColor = vec4(col, 1.0);
}
