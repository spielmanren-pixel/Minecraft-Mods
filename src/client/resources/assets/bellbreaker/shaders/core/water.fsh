#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bellbreaker:frame.glsl>
#include <bellbreaker:sky.glsl>
#include <bellbreaker:light.glsl>
layout(location = 0) in vec3 vPos;
layout(location = 1) in vec3 vNormal;
layout(location = 2) in vec4 vBaked;   // depth, sun
layout(location = 3) in vec3 vLocal;
layout(location = 4) in vec4 vParams;
layout(location = 5) in vec3 vLocalNormal;
layout(location = 6) flat in vec3 vR0;
layout(location = 7) flat in vec3 vR1;
layout(location = 8) flat in vec3 vR2;
layout(location = 9) in vec4 vAir;
layout(location = 0) out vec4 fragColor;
void main() {
    vec3 V = Cam.xyz - vPos;
    float dist = length(V);
    V /= dist;
    vec2 flow = vec2(TIME * 0.055, 0.0);
    vec2 a = texture(NoiseTex, vPos.xz * 0.045 - flow).rg - 0.5;
    vec2 b = texture(NoiseTex, vPos.zx * 0.13 + flow.yx * 1.7 - flow * 0.6).gr - 0.5;
    vec2 c = texture(NoiseTex, vPos.xz * 0.41 - flow * 3.1).rg - 0.5;
    vec2 s = (a * 0.55 + b * 0.35 + c * 0.22 * exp(-dist * 0.03)) * 0.42;
    for (int i = 0; i < int(Count.z); i++) {
        vec2 d = vPos.xz - Shock[i].xz;
        float r = length(d);
        s += d / max(r, 0.1) * sin((r - Shock[i].w) * 2.2) * exp(-abs(r - Shock[i].w) * 0.5) * 0.35;
    }
    vec3 n = normalize(vec3(s.x, 1.0, s.y));
    vec3 R = reflect(-V, n);
    R.y = abs(R.y);
    // Reflected canyon walls: where the ray leaves the canyon below the rim it sees rock instead of sky.
    float wall = 34.0 / max(abs(R.z), 0.02);
    float rim = 60.0 + 34.0 * texture(NoiseTex, vec2((vPos.x + R.x * wall) * 0.004, 0.2)).r * 2.0;
    float hit = smoothstep(-8.0, 8.0, rim - (vPos.y + R.y * wall)) * smoothstep(900.0, 250.0, wall);
    vec3 rock = mix(vec3(0.105, 0.066, 0.055), vec3(0.46, 0.20, 0.09) * sat(0.25 - R.z * 1.8), smoothstep(20.0, 50.0, R.y * wall));
    vec3 refl = mix(skyColour(R, 1.5), rock, hit);
    float fres = 0.09 + 0.91 * pow(1.0 - max(dot(n, V), 0.0), 5.0);
    float depth = vBaked.x * 6.0;
    // Silt and green shallows, lit by whatever sky there is.
    vec3 deep = ambient(vec3(0.0, 1.0, 0.0)) * mix(vec3(0.060, 0.052, 0.034), vec3(0.012, 0.030, 0.030), sat(depth * 0.7));
    vec3 col = deep + refl * fres;
    col += SUN_COLOUR * Sun.w * vBaked.y * castShadow(vPos, vec3(0.0, 1.0, 0.0), 0.4) * pow(max(dot(R, Sun.xyz), 0.0), 420.0) * 6.0;
    if (Count.y > 0.5) col += pointLights(vPos, n, V, vec3(0.02), 0.95);
    float foam = smoothstep(0.55, 0.0, depth) * smoothstep(0.45, 0.8, texture(NoiseTex, vPos.xz * 0.22 - flow * 2.0).g + 0.15);
    col = mix(col, ambient(vec3(0.0, 1.0, 0.0)) * 0.55, foam * 0.6);
    float alpha = sat(max(fres, 1.0 - exp(-depth * 1.1)) + foam * 0.4) * smoothstep(0.0, 0.5, depth);
    fragColor = vec4(col * vAir.a + vAir.rgb, alpha);
}
